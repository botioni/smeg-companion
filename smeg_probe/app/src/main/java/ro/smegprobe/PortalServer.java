package ro.smegprobe;

import android.content.Context;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Server HTTP minimal pentru portalul de pe telefon (pagina unit + notificari). */
final class PortalServer {
    private static final int PORT = 8080;
    private static ServerSocket server;
    private static Thread thread;
    private static volatile boolean running;
    private static Context ctx;
    private static final java.util.List<String> HITS = new java.util.ArrayList<>();


    static final class Cmd { int id; String lat, lng, label; }
    private static final java.util.List<Cmd> CMDS = new java.util.ArrayList<>();
    private static int nextCmd = 1;

    static void addCommand(String lat, String lng, String label) {
        synchronized (CMDS) {
            Cmd c = new Cmd();
            c.id = nextCmd++;
            c.lat = lat;
            c.lng = lng;
            c.label = label == null ? "" : label;
            CMDS.add(c);
            while (CMDS.size() > 10) CMDS.remove(0);
        }
    }

    private static String commandsJson() {
        StringBuilder b = new StringBuilder("[");
        synchronized (CMDS) {
            for (int i = 0; i < CMDS.size(); i++) {
                Cmd c = CMDS.get(i);
                if (i > 0) b.append(',');
                b.append("{\"id\":").append(c.id)
                        .append(",\"lat\":\"").append(c.lat)
                        .append("\",\"lng\":\"").append(c.lng)
                        .append("\",\"label\":\"").append(esc(c.label)).append("\"}");
            }
        }
        return b.append(']').toString();
    }

    private static void ack(int id) {
        synchronized (CMDS) {
            for (int i = 0; i < CMDS.size(); i++) if (CMDS.get(i).id == id) { CMDS.remove(i); break; }
        }
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }

    private static String statusJson() {
        StringBuilder b = new StringBuilder("{");
        try {
            android.os.BatteryManager bm = (android.os.BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
            int pct = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
            boolean chg = bm.isCharging();
            b.append("\"battery\":").append(pct).append(",\"charging\":").append(chg);
        } catch (Exception e) {
            b.append("\"battery\":-1,\"charging\":false");
        }
        int sig = -1;
        try {
            android.telephony.TelephonyManager tm = (android.telephony.TelephonyManager)
                    ctx.getSystemService(Context.TELEPHONY_SERVICE);
            android.telephony.SignalStrength ss = tm.getSignalStrength();
            if (ss != null) sig = ss.getLevel();
        } catch (Exception ignored) { }
        b.append(",\"signal\":").append(sig).append('}');
        return b.toString();
    }

    private PortalServer() { }

    static String hits() {
        synchronized (HITS) {
            if (HITS.isEmpty()) return "(nicio cerere primita)";
            StringBuilder b = new StringBuilder();
            for (String h : HITS) b.append(h).append('\n');
            return b.toString();
        }
    }

    static int hitCount() {
        synchronized (HITS) { return HITS.size(); }
    }

    private static void hit(String line) {
        synchronized (HITS) {
            HITS.add(line);
            while (HITS.size() > 60) HITS.remove(0);
        }
    }

    static synchronized String start(Context c) throws Exception {
        ctx = c.getApplicationContext();
        if (running) return url();
        server = new ServerSocket(PORT, 50);
        running = true;
        thread = new Thread(() -> {
            while (running) {
                try {
                    Socket s = server.accept();
                    new Thread(() -> handle(s), "portal-http").start();
                } catch (Exception e) {
                    if (running) { /* ignore */ }
                }
            }
        }, "portal-server");
        thread.setDaemon(true);
        thread.start();
        return url();
    }

    static synchronized void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        server = null;
        thread = null;
    }

    static boolean isRunning() { return running; }

    static String url() {
        String ip = Net.panIp();
        if (ip == null) ip = Net.localIp();
        if (ip == null) ip = "127.0.0.1";
        return "http://" + ip + ":" + PORT;
    }

    private static void handle(Socket s) {
        try (Socket sock = s) {
            sock.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            if (line == null || line.isEmpty()) return;
            String host = "";
            String ua = "";
            String h;
            while ((h = in.readLine()) != null && !h.isEmpty()) {
                String low = h.toLowerCase(java.util.Locale.US);
                if (low.startsWith("host:")) host = h.substring(5).trim();
                else if (low.startsWith("user-agent:")) ua = h.substring(11).trim();
            }
            String[] parts = line.split(" ");
            String target = parts.length > 1 ? parts[1] : "/";
            if (target.startsWith("http://") || target.startsWith("https://")) {
                int idx = target.indexOf('/', target.indexOf("//") + 2);
                target = idx > 0 ? target.substring(idx) : "/";
            }
            String path = target;
            String query = "";
            int q = path.indexOf('?');
            if (q >= 0) { query = path.substring(q + 1); path = path.substring(0, q); }
            hit(line + "  | Host: " + (host.isEmpty() ? "-" : host)
                    + (ua.isEmpty() ? "" : " | " + ua));
            String body;
            String type = "text/html; charset=utf-8";
            int code = 200;
            if (path.startsWith("/2/widgetengine/")) {
                body = "{\"main\":\"/unit.html\"}";
                type = "application/json; charset=utf-8";
            } else if (path.equals("/api/notifications")) {
                body = NotifService.json();
                type = "application/json; charset=utf-8";
            } else if (path.equals("/api/status")) {
                body = statusJson();
                type = "application/json; charset=utf-8";
            } else if (path.equals("/api/commands")) {
                body = commandsJson();
                type = "application/json; charset=utf-8";
            } else if (path.equals("/api/ack")) {
                try {
                    int id = Integer.parseInt(query.replace("id=", "").trim());
                    ack(id);
                } catch (Exception ignored) { }
                body = "{\"ok\":true}";
                type = "application/json; charset=utf-8";
            } else if (path.equals("/diag.html")) {
                body = asset("portal/diag.html");
            } else if (path.equals("/") || path.equals("/dashboard.html") || path.equals("/unit.html")
                    || path.equals("/index.html") || path.equals("/portal") || path.equals("/portal/")) {
                body = asset("portal/unit.html");
                if (query.contains("wide=1") || appWide()) {
                    body = WideLayout.apply(body).replace("var WIDE=0;", "var WIDE=1;");
                }
            } else if (path.equals("/favicon.ico")) {
                code = 204;
                body = "";
            } else {
                code = 404;
                body = "not found";
                type = "text/plain; charset=utf-8";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            OutputStream out = sock.getOutputStream();
            String status = code == 200 ? "OK" : code == 204 ? "No Content" : "Not Found";
            out.write(("HTTP/1.1 " + code + " " + status + "\r\n"
                    + "Content-Type: " + type + "\r\n"
                    + "Content-Length: " + bytes.length + "\r\n"
                    + "Access-Control-Allow-Origin: *\r\n"
                    + "Cache-Control: no-store\r\n"
                    + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.write(bytes);
            out.flush();
        } catch (Exception ignored) { }
    }

    private static boolean appWide() {
        try { return ctx != null && ctx.getSharedPreferences("smeg", Context.MODE_PRIVATE).getBoolean("page_wide", false); }
        catch (Exception e) { return false; }
    }

    private static String asset(String name) {
        try (InputStream in = ctx.getAssets().open(name)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toString("UTF-8");
        } catch (Exception e) {
            return "<html><body>Lipseste " + name + "</body></html>";
        }
    }
}
