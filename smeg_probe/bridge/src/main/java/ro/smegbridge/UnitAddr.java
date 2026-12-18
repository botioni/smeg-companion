package ro.smegbridge;

import android.content.Context;
import android.content.SharedPreferences;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Tine legatura telefon <-> unitate cand Android schimba subreteaua bt-pan:
 * gaseste unitatea in /24 si scrie un fisier mic ip.js in unitate cu IP-ul curent
 * al telefonului (pagina il incarca la urmatoarea deschidere).
 */
final class UnitAddr {

    static String panIp() {
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                String n = ni.getName();
                if (n == null || !(n.startsWith("bt-pan") || n.startsWith("pan"))) continue;
                Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a instanceof Inet4Address) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    static boolean sameNet(String a, String b) {
        try {
            String[] x = a.split("\\.");
            String[] y = b.split("\\.");
            if (x.length < 3 || y.length < 3) return false;
            return x[0].equals(y[0]) && x[1].equals(y[1]) && x[2].equals(y[2]);
        } catch (Exception e) {
            return false;
        }
    }

    /** scaneaza /24 pe portul 23 si intoarce primul host care accepta conexiunea */
    static String findUnit(final String panIp, final int port) {
        if (panIp == null) return null;
        String[] p = panIp.split("\\.");
        if (p.length != 4) return null;
        final String base = p[0] + "." + p[1] + "." + p[2] + ".";
        ExecutorService ex = Executors.newFixedThreadPool(32);
        final String[] hit = new String[1];
        try {
            List<Future<?>> fs = new ArrayList<>();
            for (int i = 1; i <= 254; i++) {
                final String ip = base + i;
                fs.add(ex.submit(() -> {
                    if (hit[0] != null) return;
                    Socket s = new Socket();
                    try {
                        s.connect(new InetSocketAddress(ip, port), 400);
                        if (hit[0] == null) hit[0] = ip;
                    } catch (Exception ignored) {
                    } finally {
                        try { s.close(); } catch (Exception ignored) { }
                    }
                }));
            }
            for (Future<?> f : fs) {
                if (hit[0] != null) break;
                try { f.get(500, TimeUnit.MILLISECONDS); } catch (Exception ignored) { }
            }
        } catch (Exception ignored) {
        } finally {
            ex.shutdownNow();
        }
        return hit[0];
    }

    static void sync(Context c) {
        String pan = panIp();
        if (pan == null) return;
        SharedPreferences p = Bt.prefs(c);
        String unit = p.getString("unit_ip", "");
        if (unit.isEmpty() || !sameNet(unit, pan)) {
            String f = findUnit(pan, 23);
            if (f == null) return;
            p.edit().putString("unit_ip", f).apply();
            unit = f;
        }

        String want = "var B2='http://" + pan + ":8080';";
        if (pan.equals(p.getString("ipjs_pan", "")) && want.equals(p.getString("ipjs_txt", ""))) return;

        String part = want.replace("\\", "\\\\").replace("\"", "\\\"").replace("%", "%%");
        String r1 = Telnet.run(unit, 23, "f=fopen(\"/USER_DATA/internet_user/ip.js\",\"w\")", 3000);
        String r2 = Telnet.run(unit, 23, "fprintf(f,\"" + part + "\")", 3000);
        String r3 = Telnet.run(unit, 23, "fclose(f)", 3000);
        if (r1.contains("ERR") || r2.contains("ERR") || r3.contains("ERR")
                || r1.contains("C interp") || r2.contains("C interp") || r3.contains("C interp"))
            return;
        p.edit().putString("ipjs_pan", pan).putString("ipjs_txt", want).apply();
    }
}
