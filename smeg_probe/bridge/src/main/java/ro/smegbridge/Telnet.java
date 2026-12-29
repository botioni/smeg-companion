package ro.smegbridge;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;

/** Client telnet minimal pentru shell-ul vxWorks al unitatii (port 23). */
final class Telnet {

    private static Context appCtx;

    static void init(Context c) {
        if (c != null) appCtx = c.getApplicationContext();
    }

    /** Leaga socketul la reteaua bt-pan, ca sa nu iasa prin WiFi. */
    static boolean bindPan(Socket s) {
        Context c = appCtx;
        if (c == null || s == null) return false;
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network fallback = null;
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc == null) continue;
                if (nc.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) {
                    n.bindSocket(s);
                    return true;
                }
                LinkProperties lp = cm.getLinkProperties(n);
                String ifn = lp == null ? null : lp.getInterfaceName();
                if (ifn != null && (ifn.startsWith("bt-pan") || ifn.startsWith("pan")))
                    fallback = n;
            }
            if (fallback != null) {
                fallback.bindSocket(s);
                return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    /** Descrie interfetele telefonului (diagnostic). */
    static String interfaces() {
        Context c = appCtx;
        if (c == null) return "no ctx";
        StringBuilder b = new StringBuilder();
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                LinkProperties lp = cm.getLinkProperties(n);
                b.append("net=").append(n)
                 .append(" if=").append(lp == null ? "?" : lp.getInterfaceName())
                 .append(" bt=").append(nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH))
                 .append(" wifi=").append(nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                 .append(" cell=").append(nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
                 .append(" addrs=").append(lp == null ? "?" : lp.getLinkAddresses().toString())
                 .append("\n");
            }
        } catch (Exception e) {
            b.append("ERR ").append(e);
        }
        return b.toString();
    }

    static String run(String host, int port, String cmd, int readMs) {
        return runNet(null, host, port, cmd, readMs);
    }

    /** Ca run(), dar cu socketul legat explicit la reteaua data (ex. WiFi AP-ul ESP). */
    static String runNet(Network net, String host, int port, String cmd, int readMs) {
        StringBuilder out = new StringBuilder();
        Socket s = new Socket();
        try {
            boolean pan = false;
            if (net != null) {
                try { net.bindSocket(s); pan = true; } catch (Exception ignored) { }
            } else {
                String panIp = UnitAddr.panIp();
                if (host != null && !host.startsWith("127.") && !host.equals("localhost")
                        && panIp != null && UnitAddr.sameNet(host, panIp))
                    pan = bindPan(s);
            }
            s.connect(new InetSocketAddress(host, port), 3000);
            if (!pan) out.append("[fara legatura bt-pan, incerc pe ruta implicita]\n");
            s.setSoTimeout(500);
            InputStream in = s.getInputStream();
            OutputStream os = s.getOutputStream();

            // refuza orice optiune telnet (WILL/WONT/DO/DONT)
            byte[] refuse = {
                    (byte) 0xFF, (byte) 0xFB, 1,
                    (byte) 0xFF, (byte) 0xFD, 1,
                    (byte) 0xFF, (byte) 0xFC, 1,
                    (byte) 0xFF, (byte) 0xFE, 1
            };
            try { os.write(refuse); os.flush(); } catch (Exception ignored) { }

            if (cmd != null && cmd.length() > 0) {
                os.write((cmd + "\r\n").getBytes("ISO-8859-1"));
                os.flush();
            }

            long end = System.currentTimeMillis() + readMs;
            byte[] buf = new byte[4096];
            while (System.currentTimeMillis() < end) {
                try {
                    int n = in.read(buf);
                    if (n > 0) out.append(new String(buf, 0, n, "ISO-8859-1"));
                } catch (SocketTimeoutException te) {
                    if (out.length() > 0) break;
                }
            }
        } catch (Exception e) {
            out.append("ERR ").append(e.getClass().getSimpleName()).append(": ").append(e.getMessage());
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
        return clean(out.toString());
    }

    /** Citeste brut si intoarce hex + ascii (diagnostic). */
    static String hex(String host, int port, String cmd, int readMs) {
        Socket s = new Socket();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        try {
            String panIp = UnitAddr.panIp();
            if (host != null && !host.startsWith("127.") && !host.equals("localhost")
                    && panIp != null && UnitAddr.sameNet(host, panIp)) bindPan(s);
            s.connect(new InetSocketAddress(host, port), 3000);
            s.setSoTimeout(400);
            InputStream in = s.getInputStream();
            OutputStream os = s.getOutputStream();
            if (cmd != null && cmd.length() > 0) { os.write((cmd + "\r\n").getBytes("ISO-8859-1")); os.flush(); }
            long end = System.currentTimeMillis() + readMs;
            byte[] buf = new byte[2048];
            while (System.currentTimeMillis() < end && bo.size() < 4000) {
                try {
                    int n = in.read(buf);
                    if (n > 0) bo.write(buf, 0, n);
                } catch (SocketTimeoutException te) { if (bo.size() > 0) break; }
            }
        } catch (Exception e) {
            return "ERR " + e;
        } finally { try { s.close(); } catch (Exception ignored) { } }
        byte[] b = bo.toByteArray();
        StringBuilder h = new StringBuilder("len=").append(b.length).append("\nHEX: ");
        for (int i = 0; i < b.length; i++) h.append(String.format("%02x ", b[i]));
        h.append("\nASCII: ");
        for (int i = 0; i < b.length; i++) {
            int c = b[i] & 0xFF;
            h.append(c >= 32 && c < 127 ? (char) c : '.');
        }
        return h.toString();
    }

    /** Scrie un fișier mic pe unitate prin comenzile shell (fopen/fprintf/fclose), bucăți mici. */
    static boolean writeSmallFile(String host, int port, String path, String content) {
        String ep = path.replace("\\", "\\\\").replace("\"", "\\\"");
        String r0 = run(host, port, "f=fopen(\"" + ep + "\",\"w\")", 3000);
        if (r0 == null || r0.contains("ERR") || r0.contains("C interp") || r0.contains("value = 0 ")) return false;
        int chunk = 100;
        for (int off = 0; off < content.length(); off += chunk) {
            String part = content.substring(off, Math.min(content.length(), off + chunk));
            String esc = part.replace("\\", "\\\\").replace("\"", "\\\"")
                    .replace("%", "%%").replace("\r", "").replace("\n", "\\n");
            String rr = run(host, port, "fprintf(f,\"" + esc + "\")", 3000);
            if (rr == null || rr.contains("ERR") || rr.contains("C interp")) return false;
        }
        String rc = run(host, port, "fclose(f)", 3000);
        return rc != null && !rc.contains("ERR") && !rc.contains("C interp");
    }

    private static String clean(String raw) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == 0xFF) { i += 2; continue; }
            if (c == '\r') continue;
            if (c == '\n' || c == '\t' || (c >= 32 && c < 127)) b.append(c);
        }
        return b.toString();
    }
}
