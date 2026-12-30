package ro.smegbridge;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Doar API: notificari, status telefon, comenzi. Fara HTML. */
final class PortalServer {
    private static final int PORT = 8080;
    /** Versiunea paginii servite; creste cand schimbam HTML-ul. */
    static final int PAGE_BUILD = 23;
    /** Versiunea paginii Unit (stil unitate), separata de pagina clasica. */
    static final int UNIT_BUILD = 28;
    private static ServerSocket server;
    private static Thread thread;
    private static volatile boolean running;
    private static Context ctx;

    static final class Cmd { int id; String lat, lng, label; boolean ack; long time; }
    private static final List<Cmd> CMDS = new ArrayList<>();
    private static int nextCmd = 1;
    private static volatile String LAST_VIEW = "";
    private static volatile String PAGE_HASH = "";
    private static final java.util.List<String> RECENT = new java.util.ArrayList<>();
    private static volatile String REPORT = "";
    private static volatile int ESP_FW_SEEN = -1;
    private static volatile int FW_VER_CACHE = -1;
    private static final java.util.ArrayList<String> RLOG = new java.util.ArrayList<>(); // mesaje de test (fara "pos"), ultimele 40

    private static volatile int WIFI_CMD = -1;
    private static volatile long WIFI_CMD_UNTIL = 0;
    private static volatile int USB_CMD = -1;
    private static volatile long USB_CMD_UNTIL = 0;
    private static volatile int DISP_CMD = -1;
    private static volatile long DISP_CMD_UNTIL = 0;
    private static volatile int AUTOSCR_CMD = -1;
    private static volatile long AUTOSCR_CMD_UNTIL = 0;
    private static volatile int SRC_SEQ = (int) ((System.currentTimeMillis() / 1000L) & 0x3fffffff);
    private static volatile long SRC_SEQ_UNTIL = 0;
    private static volatile int ASRC_SEQ = (int) ((System.currentTimeMillis() / 1000L) & 0x3fffffff);
    private static volatile long ASRC_SEQ_UNTIL = 0;
    private static volatile int SCR_SEQ = (int) ((System.currentTimeMillis() / 1000L) & 0x3fffffff);
    private static volatile long SCR_SEQ_UNTIL = 0;

    /** Comanda WiFi one-shot catre ESP (prin BLE, urmatoarele ~10s); starea reala e pastrata de ESP in NVS. */
    static void sendWifiCmd(int on) {
        WIFI_CMD = on != 0 ? 1 : 0;
        WIFI_CMD_UNTIL = System.currentTimeMillis() + 10000;
    }

    /** Comanda mod USB experimental (0 = cheie PSA normal, 1 = VID generic test); ESP face reboot. */
    static void sendUsbMode(int test) {
        USB_CMD = test != 0 ? 1 : 0;
        USB_CMD_UNTIL = System.currentTimeMillis() + 15000;
    }

    /** Display ESP: 1 = aprins (auto-off dupa timeout), 0 = stins definitiv (persistent). */
    static void sendDisplayCmd(boolean on) {
        DISP_CMD = on ? 1 : 0;
        DISP_CMD_UNTIL = System.currentTimeMillis() + 15000;
    }

    /** Auto ecran Internet pe ESP: 1 = pornit, 0 = oprit (persistent in NVS pe ESP). */
    static void sendAutoScreen(boolean on) {
        AUTOSCR_CMD = on ? 1 : 0;
        AUTOSCR_CMD_UNTIL = System.currentTimeMillis() + 15000;
    }

    /** Comuta sursa audio pe Bluetooth - executat de ESP prin telnet EEM (nu necesita PAN/WiFi). */
    static void sendSourceBt() {
        SRC_SEQ++;
        if (SRC_SEQ <= 0) SRC_SEQ = 1;
        SRC_SEQ_UNTIL = System.currentTimeMillis() + 20000;
    }

    /** Auto sursa BT: ESP citeste Last_Source si comuta doar daca e 8 (Bluetooth). */
    static void sendAutoSourceBt() {
        ASRC_SEQ++;
        if (ASRC_SEQ <= 0) ASRC_SEQ = 1;
        ASRC_SEQ_UNTIL = System.currentTimeMillis() + 30000;
    }

    /** Comuta ecranul unitatii pe Internet/psakey - executat de ESP (tasta F prin KIM). */
    static void sendScreenInternet() {
        SCR_SEQ++;
        if (SCR_SEQ <= 0) SCR_SEQ = 1;
        SCR_SEQ_UNTIL = System.currentTimeMillis() + 20000;
    }

    private PortalServer() { }

    static void addCommand(String lat, String lng, String label) {
        synchronized (CMDS) {
            Cmd c = new Cmd();
            c.id = nextCmd++;
            c.lat = lat; c.lng = lng;
            c.label = label == null ? "" : label;
            c.ack = false;
            c.time = System.currentTimeMillis();
            CMDS.add(c);
            while (CMDS.size() > 20) CMDS.remove(0);
        }
    }

    static String url() {
        String ip = Net.panIp();
        if (ip == null) ip = Net.localIp();
        return "http://" + (ip == null ? "127.0.0.1" : ip) + ":" + PORT;
    }

    static void initContext(Context c) {
        if (ctx == null && c != null) ctx = c.getApplicationContext();
    }

    static synchronized String start(Context c) {
        ctx = c.getApplicationContext();
        Telnet.init(ctx);
        if (running) return url();
        try {
            server = new ServerSocket(PORT, 50);
        } catch (Exception e) {
            return "eroare: " + e;
        }
        running = true;
        thread = new Thread(() -> {
            while (running) {
                try {
                    Socket s = server.accept();
                    new Thread(() -> handle(s), "bridge-http").start();
                } catch (Exception ignored) { }
            }
        }, "bridge-server");
        thread.setDaemon(true);
        thread.start();
        return url();
    }

    static synchronized void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        server = null;
    }

    static boolean isRunning() { return running; }

    private static void handle(Socket s) {
        try (Socket sock = s) {
            sock.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            if (line == null || line.isEmpty()) return;
            String[] parts = line.split(" ");
            String method = parts.length > 0 ? parts[0] : "GET";
            int clen = 0;
            String h;
            while ((h = in.readLine()) != null && !h.isEmpty()) {
                String hl = h.toLowerCase();
                if (hl.startsWith("content-length:")) {
                    try { clen = Integer.parseInt(h.substring(15).trim()); } catch (Exception ignored) { }
                }
            }
            String target = parts.length > 1 ? parts[1] : "/";
            if (target.startsWith("http")) {
                int idx = target.indexOf('/', target.indexOf("//") + 2);
                target = idx > 0 ? target.substring(idx) : "/";
            }
            String path = target;
            String query = "";
            int q = path.indexOf('?');
            if (q >= 0) { query = path.substring(q + 1); path = path.substring(0, q); }

            synchronized (RECENT) {
                RECENT.add(new java.text.SimpleDateFormat("HH:mm:ss").format(new java.util.Date()) + " " + path
                        + (query.isEmpty() ? "" : "?" + (query.length() > 40 ? query.substring(0, 40) : query)));
                while (RECENT.size() > 25) RECENT.remove(0);
            }

            String body;
            byte[] raw = null;
            String cache = "no-store, no-cache, must-revalidate";
            String type = "application/json; charset=utf-8";
            int code = 200;
            if (path.equals("/api/notifs")) {
                body = NotifService.pageJson(ip(qp(query, "o"), 0), ip(qp(query, "n"), 5));
            }
            else if (path.equals("/api/notif")) {
                body = NotifService.itemJson(ip(qp(query, "id"), -1));
            }
            else if (path.equals("/api/notifications")) {
                String vq = qp(query, "v");
                String nj = qp(query, "c").equals("1") ? withCmds(NotifService.summaryJson(ip(qp(query, "l"), -1)))
                        : (!vq.isEmpty() && vq.equals(String.valueOf(NotifService.version())))
                        ? "{\"same\":1,\"v\":" + NotifService.version() + "}" : NotifService.json();
                String sj = statusJson();
                if (nj.endsWith("}") && sj.startsWith("{"))
                    body = nj.substring(0, nj.length() - 1) + "," + sj.substring(1);
                else body = nj;
            }
            else if (path.equals("/api/icon")) {
                String pk = query.startsWith("p=") ? query.substring(2) : "";
                try { pk = java.net.URLDecoder.decode(pk, "UTF-8"); } catch (Exception ignored) { }
                byte[] ic = pk.matches("[A-Za-z0-9._]{1,120}") ? AppIcon.png(ctx, pk) : null;
                if (ic != null && ic.length > 0) {
                    raw = ic; body = ""; type = "image/png"; cache = "max-age=86400";
                } else { code = 404; body = "no icon"; type = "text/plain; charset=utf-8"; }
            }
            else if (path.equals("/api/icon64")) {
                String pk = qp(query, "p");
                try { pk = java.net.URLDecoder.decode(pk, "UTF-8"); } catch (Exception ignored) { }
                byte[] ic = pk.matches("[A-Za-z0-9._]{1,120}") ? AppIcon.png(ctx, pk) : null;
                if (ic != null && ic.length > 0) {
                    body = "data:image/png;base64," + android.util.Base64.encodeToString(ic, android.util.Base64.NO_WRAP);
                    type = "text/plain; charset=utf-8"; cache = "max-age=86400";
                } else { code = 404; body = "no icon"; type = "text/plain; charset=utf-8"; }
            }
            else if (path.equals("/api/servepage")) {
                String on = qp(query, "on");
                if (on.equals("1") || on.equals("0")) {
                    try { Bt.prefs(ctx).edit().putBoolean("serve_page", on.equals("1")).apply(); } catch (Exception ignored) { }
                }
                boolean cur = false;
                try { cur = Bt.prefs(ctx).getBoolean("serve_page", false); } catch (Exception ignored) { }
                body = "{\"serve\":" + cur + "}";
            }
            else if (path.equals("/api/status")) body = statusJson();
            else if (path.equals("/api/commands")) body = commandsJson();
            else if (path.equals("/api/last")) body = lastJson();
            else if (path.equals("/api/ack")) {
                try { ack(Integer.parseInt(query.replace("id=", "").trim())); } catch (Exception ignored) { }
                body = "{\"ok\":true}";
            } else if (path.equals("/api/ping")) body = "{\"bridge\":true}";
            else if (path.startsWith("/api/esp/")) {
                String sub = path.substring(9);
                if (sub.equals("status") || sub.equals("logs") || sub.equals("scan") || sub.equals("phone")) {
                    try {
                        java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                                new java.net.URL(EspAp.base(ctx) + "/api/" + sub).openConnection();
                        c.setConnectTimeout(3000);
                        c.setReadTimeout(sub.equals("scan") ? 15000 : 6000);
                        c.setUseCaches(false);
                        int ec = c.getResponseCode();
                        java.io.InputStream ein = ec >= 400 ? c.getErrorStream() : c.getInputStream();
                        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                        if (ein != null) {
                            byte[] bb = new byte[4096]; int n;
                            while ((n = ein.read(bb)) > 0) bo.write(bb, 0, n);
                            ein.close();
                        }
                        c.disconnect();
                        body = new String(bo.toByteArray(), StandardCharsets.UTF_8);
                        type = sub.equals("logs") ? "text/plain; charset=utf-8" : "application/json; charset=utf-8";
                        if (ec >= 400) code = 502;
                    } catch (Exception e) {
                        code = 502;
                        body = "{\"err\":\"" + esc(e.toString()) + "\"}";
                    }
                } else {
                    code = 404; body = "not found";
                }
            }
            else if (path.equals("/api/sh")) {
                boolean allow = true;
                try { allow = Bt.prefs(ctx).getBoolean("allow_sh", true); } catch (Exception ignored) { }
                if (!allow) {
                    code = 403;
                    body = "acces shell oprit din aplicatie";
                    type = "text/plain; charset=utf-8";
                } else {
                String qq = query;
                try { qq = java.net.URLDecoder.decode(qq, "UTF-8"); } catch (Exception ignored) { }
                String cmd = "";
                int ms = 1500;
                int tport = 23;
                String ip = null;
                for (String part : qq.split("&")) {
                    if (part.startsWith("cmd=")) cmd = part.substring(4);
                    else if (part.startsWith("ms=")) { try { ms = Integer.parseInt(part.substring(3)); } catch (Exception ignored) { } }
                    else if (part.startsWith("ip=")) ip = part.substring(3);
                    else if (part.startsWith("port=")) { try { tport = Integer.parseInt(part.substring(5)); } catch (Exception ignored) { } }
                }
                if (ip == null || ip.isEmpty()) {
                    ip = "10.165.237.104";
                    try { ip = Bt.prefs(ctx).getString("unit_ip", ip); } catch (Exception ignored) { }
                    String w = EspAp.connectedSsid(ctx);
                    if (w != null && w.equalsIgnoreCase(EspAp.ssid(ctx)) && !query.contains("port=")) {
                        ip = EspAp.host(ctx);
                        tport = 2323;
                    }
                }
                body = Telnet.run(ip, tport, cmd, Math.max(300, Math.min(15000, ms)));
                type = "text/plain; charset=utf-8";
                }
            }
            else if (path.equals("/api/raw")) {
                String qq = query;
                try { qq = java.net.URLDecoder.decode(qq, "UTF-8"); } catch (Exception ignored) { }
                String cmd = ""; int ms = 3000; int tport = 20000;
                String ip = "10.165.237.104";
                for (String part : qq.split("&")) {
                    if (part.startsWith("cmd=")) cmd = part.substring(4);
                    else if (part.startsWith("ms=")) { try { ms = Integer.parseInt(part.substring(3)); } catch (Exception ignored) { } }
                    else if (part.startsWith("port=")) { try { tport = Integer.parseInt(part.substring(5)); } catch (Exception ignored) { } }
                    else if (part.startsWith("ip=")) ip = part.substring(3);
                }
                body = Telnet.hex(ip, tport, cmd, Math.max(300, Math.min(20000, ms)));
                type = "text/plain; charset=utf-8";
            }
            else if (path.equals("/api/place")) {
                String qq = query;
                try { qq = java.net.URLDecoder.decode(qq, "UTF-8"); } catch (Exception ignored) { }
                String la = "", lo = "";
                for (String part : qq.split("&")) {
                    if (part.startsWith("lat=")) la = part.substring(4);
                    else if (part.startsWith("lon=")) lo = part.substring(4);
                }
                body = (la.isEmpty() || lo.isEmpty()) ? "{\"ok\":false}" : Place.reverse(la, lo);
            }
            else if (path.equals("/api/nmea")) {
                String ip2 = "10.165.237.104";
                try { ip2 = Bt.prefs(ctx).getString("unit_ip", ip2); } catch (Exception ignored) { }
                body = Nmea.json(ip2, 1500);
            }
            else if (path.equals("/api/setpage") && method.equals("POST")) {
                StringBuilder sb = new StringBuilder();
                char[] cbuf = new char[4096];
                int left = clen, n;
                while (left > 0 && (n = in.read(cbuf, 0, Math.min(cbuf.length, left))) > 0) {
                    sb.append(cbuf, 0, n);
                    left -= n;
                }
                body = "{\"ok\":" + savePage(sb.toString()) + ",\"len\":" + sb.length() + "}";
            }
            else if (path.equals("/api/send")) {
                String qq = query;
                try { qq = java.net.URLDecoder.decode(qq, "UTF-8"); } catch (Exception ignored) { }
                String lat = "", lng = "", lbl = "";
                for (String part : qq.split("&")) {
                    if (part.startsWith("lat=")) lat = part.substring(4);
                    else if (part.startsWith("lng=")) lng = part.substring(4);
                    else if (part.startsWith("label=")) lbl = part.substring(6);
                }
                if (lat.length() > 0 && lng.length() > 0) {
                    addCommand(lat, lng, lbl);
                    body = "{\"ok\":true}";
                } else body = "{\"ok\":false,\"err\":\"lat/lng\"}";
            }
            else if (path.equals("/api/report")) {
                if (query.length() > 4) {
                    String qq = query;
                    try { qq = java.net.URLDecoder.decode(qq, "UTF-8"); } catch (Exception ignored) { }
                    REPORT = qq.startsWith("msg=") ? qq.substring(4) : qq;
                    if (!REPORT.startsWith("pos ")) {
                        String stamp = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date());
                        synchronized (RLOG) {
                            RLOG.add(stamp + " " + REPORT); while (RLOG.size() > 40) RLOG.remove(0);
                            try {
                                StringBuilder fb = new StringBuilder();
                                for (String r : RLOG) fb.append(r).append((char) 10);
                                java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(ctx.getFilesDir(), "reportlog.txt"));
                                fo.write(fb.toString().getBytes("UTF-8")); fo.close();
                            } catch (Exception ignored) { }
                        }
                    }
                }
                body = REPORT;
                type = "text/plain; charset=utf-8";
            }
            else if (path.equals("/api/reportlog")) {
                StringBuilder lb = new StringBuilder();
                synchronized (RLOG) {
                    if (RLOG.isEmpty()) {
                        try {
                            java.io.File lf = new java.io.File(ctx.getFilesDir(), "reportlog.txt");
                            java.io.FileInputStream fi = new java.io.FileInputStream(lf);
                            byte[] bb = new byte[(int) lf.length()]; int off = 0, n;
                            while (off < bb.length && (n = fi.read(bb, off, bb.length - off)) > 0) off += n;
                            fi.close();
                            for (String r : new String(bb, 0, off, "UTF-8").split(String.valueOf((char) 10))) if (r.length() > 0) RLOG.add(r);
                        } catch (Exception ignored) { }
                    }
                    for (String r : RLOG) lb.append(r).append((char) 10);
                }
                body = lb.toString();
                type = "text/plain; charset=utf-8";
            }
            else if (path.equals("/api/recent")) {
                StringBuilder rb = new StringBuilder();
                synchronized (RECENT) { for (String r : RECENT) rb.append(r).append('\n'); }
                body = rb.toString();
                type = "text/plain; charset=utf-8";
            }
            else if (path.equals("/api/pagehash")) { body = PAGE_HASH; type = "text/plain; charset=utf-8"; }
            else if (path.equals("/api/if")) { body = Telnet.interfaces(); type = "text/plain; charset=utf-8"; }
            else if (path.equals("/api/viewport")) {
                LAST_VIEW = query;
                body = "{\"ok\":true}";
            }
            else if (path.equals("/api/diag")) body = "{\"build\":" + PAGE_BUILD
                    + ",\"page\":\"" + esc(LAST_VIEW) + "\"}";
            else if (path.equals("/api/blelog")) body = EspBle.diagJson();
            else if (path.equals("/api/cmd")) {
                StringBuilder what = new StringBuilder();
                if (qp(query, "src").equals("1")) { sendSourceBt(); what.append("src "); }
                if (qp(query, "asrc").equals("1")) { sendAutoSourceBt(); what.append("asrc "); }
                if (qp(query, "scr").equals("1")) { sendScreenInternet(); what.append("scr "); }
                String ac = qp(query, "autoscr");
                if (ac.equals("0") || ac.equals("1")) { sendAutoScreen(ac.equals("1")); what.append("autoscr=").append(ac).append(" "); }
                if (qp(query, "blescan").equals("1")) { EspBle.restart(); what.append("blescan "); }
                body = "{\"ok\":" + (what.length() > 0) + ",\"sent\":\"" + esc(what.toString().trim())
                        + "\",\"ble\":\"" + esc(EspBle.statusLine()) + "\"}";
            }
            else if (path.equals("/api/fw/check")) {
                int seen = ip(qp(query, "v"), -1);
                if (seen >= 0) ESP_FW_SEEN = seen;
                body = "{\"version\":" + fwVersion()
                        + ",\"size\":" + fwManifestSize()
                        + ",\"url\":\"/fw/smeg_modem.bin\"}";
            }
            else if (path.equals("/fw/smeg_modem.bin")) {
                byte[] fw = assetBytes("fw/smeg_modem.bin");
                if (fw != null && fw.length > 0) {
                    raw = fw; body = ""; type = "application/octet-stream"; cache = "no-store";
                } else {
                    code = 404; body = "no fw"; type = "text/plain; charset=utf-8";
                }
            }
            else if (path.equals("/api/pageinfo")) {
                body = "{\"build\":" + UNIT_BUILD + ",\"url\":\"/unit.html\",\"serve\":false}";
            }
            else if (path.equals("/diag.html")) { body = asset("portal/diag.html"); type = "text/html; charset=utf-8"; }
            else if (path.equals("/dashboard.html") || path.equals("/unit.html")
                    || path.equals("/") || path.equals("/index.html")) {
                boolean wide = qp(query, "wide").equals("1");
                try { if (Bt.prefs(ctx).getBoolean("page_wide", false)) wide = true; } catch (Exception ignored) { }
                body = page(wide); type = "text/html; charset=utf-8";
            }
            else if (path.equals("/favicon.ico")) { code = 204; body = ""; }
            else { code = 404; body = "not found"; type = "text/plain; charset=utf-8"; }

            String jcb = qp(query, "cb");
            if (raw == null && jcb.matches("[A-Za-z0-9_$.]{1,80}")
                    && method.equals("GET") && path.startsWith("/api/") && body != null) {
                body = jcb + "(" + org.json.JSONObject.quote(body) + ");";
                type = "application/javascript; charset=utf-8";
                cache = "no-store";
            }
            byte[] bytes = raw != null ? raw : body.getBytes(StandardCharsets.UTF_8);
            OutputStream out = sock.getOutputStream();
            String status = code == 200 ? "OK" : code == 204 ? "No Content" : "Not Found";
            out.write(("HTTP/1.1 " + code + " " + status + "\r\n"
                    + "Content-Type: " + type + "\r\n"
                    + "Content-Length: " + bytes.length + "\r\n"
                    + "Access-Control-Allow-Origin: *\r\n"
                    + "Cache-Control: " + cache + "\r\n"
                    + (raw != null ? "" : "Pragma: no-cache\r\nExpires: 0\r\n")
                    + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.write(bytes);
            out.flush();
        } catch (Exception ignored) { }
    }

    /** Adauga comenzile de navigare in raspunsul de poll (o singura cerere in loc de doua). */
    private static String withCmds(String j) {
        return j.endsWith("}") ? j.substring(0, j.length() - 1) + ",\"cmd\":" + commandsJson() + "}" : j;
    }

    private static int ip(String v, int d) {
        try { return Integer.parseInt(v.trim()); } catch (Exception e) { return d; }
    }

    private static String qp(String q, String k) {
        if (q == null) return "";
        for (String p : q.split("&")) {
            int i = p.indexOf('=');
            if (i > 0 && p.substring(0, i).equals(k)) return p.substring(i + 1);
        }
        return "";
    }

    private static String page(boolean wide) {
        String s = asset("portal/unit.html");
        int t = 60, l = 56, bo = 32, r = 32;
        try {
            android.content.SharedPreferences p = Bt.prefs(ctx);
            t = p.getInt("top_offset", 60);
            l = p.getInt("left_offset", 56);
            bo = p.getInt("bottom_offset", 32);
            r = p.getInt("right_offset", 32);
        } catch (Exception ignored) { }
        s = s.replaceAll("var B='[^']*';", "var B='';");
        s = s.replaceAll("var TOPP=\\d+;", "var TOPP=" + t + ";");
        s = s.replaceAll("var LEFTP=\\d+;", "var LEFTP=" + l + ";");
        s = s.replaceAll("var BOTP=\\d+;", "var BOTP=" + bo + ";");
        s = s.replaceAll("var RIGHTP=\\d+;", "var RIGHTP=" + r + ";");
        s = s.replaceAll("var PB=\\d+;", "var PB=" + UNIT_BUILD + ";");
        if (wide) s = WideLayout.apply(s).replace("var WIDE=0;", "var WIDE=1;");
        PAGE_HASH = Integer.toHexString(s.hashCode());
        String hook = "<script>var PH='" + PAGE_HASH + "';setInterval(function(){"
                + "try{var x=new XMLHttpRequest();x.open('GET','/api/pagehash?t='+new Date().getTime(),true);"
                + "x.onreadystatechange=function(){if(x.readyState==4&&x.status==200&&x.responseText&&x.responseText!=PH)"
                + "{location.reload();}};x.send(null);}catch(e){}},30000);</script>";
        int i = s.lastIndexOf("</body>");
        if (i > 0) s = s.substring(0, i) + hook + s.substring(i);
        else s = s + hook;
        return s;
    }

    /** Ia pagina de la un URL (editare live de pe PC). */
    private static String fetch(String url) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(4000);
            c.setRequestProperty("Cache-Control", "no-store");
            int code = c.getResponseCode();
            if (code != 200) return null;
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            in.close();
            String s = bo.toString("UTF-8");
            return s.length() > 500 ? s : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static java.io.File pageFileObj() {
        try { return new java.io.File(ctx.getFilesDir(), "page.html"); }
        catch (Exception e) { return null; }
    }

    private static boolean savePage(String html) {
        try {
            java.io.File f = pageFileObj();
            if (f == null) return false;
            if (html == null || html.length() < 100) {
                if (f.exists()) f.delete();
                return true;
            }
            java.io.FileWriter w = new java.io.FileWriter(f, false);
            w.write(html);
            w.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String pageFile() {
        try {
            java.io.File f = pageFileObj();
            if (f == null || !f.exists() || f.length() < 500) return null;
            byte[] b = new byte[(int) f.length()];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int off = 0, n;
            while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            in.close();
            return new String(b, 0, off, "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] assetBytes(String name) {
        if (ctx == null) return null;
        try (java.io.InputStream in = ctx.getAssets().open(name)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private static String fwManifest() {
        byte[] b = assetBytes("fw/manifest.txt");
        return b == null ? "" : new String(b, StandardCharsets.UTF_8);
    }

    private static int fwVersion() {
        int v = FW_VER_CACHE;
        if (v >= 0) return v;
        v = manifestInt("version=");
        if (v > 0) FW_VER_CACHE = v;
        return v;
    }

    private static int fwManifestSize() {
        return manifestInt("size=");
    }

    private static int manifestInt(String key) {
        for (String ln : fwManifest().split("\n")) {
            ln = ln.trim();
            if (ln.startsWith(key)) {
                try { return Integer.parseInt(ln.substring(key.length()).trim()); }
                catch (Exception ignored) { return 0; }
            }
        }
        return 0;
    }

    static String fwStatusText() {
        int ver = fwVersion();
        if (ver <= 0) return "Firmware ESP: lipsa din APK";
        int seen = ESP_FW_SEEN;
        if (seen <= 0) return "Firmware ESP: v" + ver + " (ESP nu a cerut inca)";
        return "Firmware ESP: v" + ver + " (ESP are v" + seen
                + (seen < ver ? " - actualizare OTA" : " - la zi") + ")";
    }

    private static String asset(String name) {
        try (java.io.InputStream in = ctx.getAssets().open(name)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toString("UTF-8");
        } catch (Exception e) {
            return "<html><body>Lipseste " + name + "</body></html>";
        }
    }

    private static String commandsJson() {
        StringBuilder b = new StringBuilder("[");
        synchronized (CMDS) {
            boolean first = true;
            for (Cmd c : CMDS) {
                if (c.ack) continue;
                if (!first) b.append(',');
                first = false;
                b.append("{\"id\":").append(c.id)
                        .append(",\"lat\":\"").append(c.lat)
                        .append("\",\"lng\":\"").append(c.lng)
                        .append("\",\"label\":\"").append(esc(c.label)).append("\"}");
            }
        }
        return b.append(']').toString();
    }

    private static String lastJson() {
        StringBuilder b = new StringBuilder("[");
        synchronized (CMDS) {
            boolean first = true;
            for (Cmd c : CMDS) {
                if (!first) b.append(',');
                first = false;
                b.append("{\"id\":").append(c.id)
                        .append(",\"lat\":\"").append(c.lat)
                        .append("\",\"lng\":\"").append(c.lng)
                        .append("\",\"ack\":").append(c.ack)
                        .append(",\"label\":\"").append(esc(c.label)).append("\"}");
            }
        }
        return b.append(']').toString();
    }

    private static void ack(int id) {
        synchronized (CMDS) {
            for (Cmd c : CMDS) if (c.id == id) { c.ack = true; break; }
        }
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }

    /** Notificarile complete necomprimate pentru ESP: {"nfull":<payload>} (<= ~3.8KB, fara buffer mare pe ESP) */
    static String notifFullLine() {
        try {
            return "{\"tok\":\"" + EspBle.TOKEN + "\",\"nfull\":" + NotifService.fullPayloadJson() + "}";
        } catch (Exception e) {
            return null;
        }
    }

    /** Linie BLE mica doar cu comenzile active (src/asrc/scr/autoscr), trimisa imediat inaintea JSON-ului mare. */
    static String bleControlJson() {
        long nowMs = System.currentTimeMillis();
        StringBuilder b = new StringBuilder("{\"tok\":\"" + EspBle.TOKEN + "\"");
        boolean any = false;
        if (SRC_SEQ_UNTIL > 0 && nowMs < SRC_SEQ_UNTIL) {
            b.append(",\"src\":").append(SRC_SEQ); any = true;
        }
        if (ASRC_SEQ_UNTIL > 0 && nowMs < ASRC_SEQ_UNTIL) {
            b.append(",\"asrc\":").append(ASRC_SEQ); any = true;
        }
        if (SCR_SEQ_UNTIL > 0 && nowMs < SCR_SEQ_UNTIL) {
            b.append(",\"scr\":").append(SCR_SEQ); any = true;
        }
        if (AUTOSCR_CMD >= 0 && nowMs < AUTOSCR_CMD_UNTIL) {
            b.append(",\"autoscr\":").append(AUTOSCR_CMD); any = true;
        }
        return any ? b.append("}").toString() : null;
    }

    /** Payload compact trimis prin BLE la ESP (cache pentru pagina din unitate). */
    static String bleJson() {
        StringBuilder b = new StringBuilder("{\"tok\":\"" + EspBle.TOKEN + "\",");
        try {
            org.json.JSONObject st = new org.json.JSONObject(statusJson());
            b.append("\"battery\":").append(st.optInt("battery", -1))
             .append(",\"charging\":").append(st.optBoolean("charging", false))
             .append(",\"signal\":").append(st.optInt("signal", -1));
        } catch (Exception e) {
            b.append("\"battery\":-1,\"charging\":false,\"signal\":-1");
        }
        b.append(",\"notif\":").append(NotifService.summaryJson(0));   // 0 = include si ultima (nw), pt ESP
        b.append(",\"list\":").append(NotifService.pageJson(0, 5));
        b.append(",\"cmds\":").append(commandsJson());
        long nowMs = System.currentTimeMillis();
        if (WIFI_CMD >= 0) {
            if (nowMs < WIFI_CMD_UNTIL) b.append(",\"wifi\":").append(WIFI_CMD);
            else WIFI_CMD = -1;
        }
        if (USB_CMD >= 0) {
            if (nowMs < USB_CMD_UNTIL) b.append(",\"usbmode\":").append(USB_CMD);
            else USB_CMD = -1;
        }
        if (DISP_CMD >= 0) {
            if (nowMs < DISP_CMD_UNTIL) b.append(",\"disp\":").append(DISP_CMD);
            else DISP_CMD = -1;
        }
        if (AUTOSCR_CMD >= 0) {
            if (nowMs < AUTOSCR_CMD_UNTIL) b.append(",\"autoscr\":").append(AUTOSCR_CMD);
            else AUTOSCR_CMD = -1;
        }
        if (SRC_SEQ_UNTIL > 0) {
            if (nowMs < SRC_SEQ_UNTIL) b.append(",\"src\":").append(SRC_SEQ);
            else SRC_SEQ_UNTIL = 0;
        }
        if (ASRC_SEQ_UNTIL > 0) {
            if (nowMs < ASRC_SEQ_UNTIL) b.append(",\"asrc\":").append(ASRC_SEQ);
            else ASRC_SEQ_UNTIL = 0;
        }
        if (SCR_SEQ_UNTIL > 0) {
            if (nowMs < SCR_SEQ_UNTIL) b.append(",\"scr\":").append(SCR_SEQ);
            else SCR_SEQ_UNTIL = 0;
        }
        b.append(",\"ts\":").append(nowMs).append("}");
        return b.toString();
    }

    private static String statusJson() {
        StringBuilder b = new StringBuilder("{");
        try {
            android.os.BatteryManager bm = (android.os.BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
            int pct = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
            boolean chg = bm.isCharging();
            // isCharging() poate da false pe unele telefoane/incarcatoare slabe; verificam si intentul lipicios
            try {
                android.content.Intent bi = ctx.registerReceiver(null,
                        new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
                if (bi != null) {
                    int st = bi.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
                    int plug = bi.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0);
                    if (plug != 0 || st == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                            || st == android.os.BatteryManager.BATTERY_STATUS_FULL) chg = true;
                }
            } catch (Throwable ignored) { }
            b.append("\"battery\":").append(pct).append(",\"charging\":").append(chg);
        } catch (Throwable e) {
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
}
