package ro.smegbridge;

import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;

/** Citeste fluxul NMEA de pe unitate (port 3333) si extrage pozitia/altitudinea. */
final class Nmea {

    private static volatile String cache = "{\"fix\":false}";
    private static volatile long cacheTs = 0;

    static String json(String host, int readMs) {
        long now = System.currentTimeMillis();
        if (now - cacheTs < 8000) return cache;

        String raw = read(host, 3333, Math.max(readMs, 2500));
        String out = parse(raw);
        if (out.contains("\"fix\":false")) {
            try { Thread.sleep(250); } catch (Exception ignored) { }
            String raw2 = read(host, 3333, Math.max(readMs, 2500));
            String out2 = parse(raw2);
            if (!out2.contains("\"fix\":false")) out = out2;
        }
        cache = out;
        cacheTs = System.currentTimeMillis();
        return out;
    }

    private static String read(String host, int port, int readMs) {
        StringBuilder sb = new StringBuilder();
        Socket s = new Socket();
        try {
            Telnet.bindPan(s);
            s.connect(new InetSocketAddress(host, port), 2500);
            s.setSoTimeout(400);
            InputStream in = s.getInputStream();
            long end = System.currentTimeMillis() + readMs;
            byte[] buf = new byte[2048];
            while (System.currentTimeMillis() < end && sb.length() < 12000) {
                try {
                    int n = in.read(buf);
                    if (n > 0) sb.append(new String(buf, 0, n, "ISO-8859-1"));
                } catch (SocketTimeoutException te) {
                    if (hasGga(sb)) break;
                }
            }
        } catch (Exception ignored) {
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
        return sb.toString();
    }

    /** true cand avem o propozitie $..GGA completa (terminata cu newline). */
    private static boolean hasGga(StringBuilder sb) {
        int i = sb.indexOf("GGA,");
        return i >= 0 && sb.indexOf("\n", i) > 0;
    }

    private static String parse(String raw) {
        boolean fix = false;
        String lat = "", lon = "", alt = "", sats = "", utc = "";
        for (String line : raw.split("\n")) {
            line = line.trim();
            if (!line.startsWith("$")) continue;
            String[] f = line.split(",");
            String type = f[0];
            if (type.endsWith("GGA") && f.length > 9) {
                try {
                    int q = Integer.parseInt(f[6]);
                    fix = q > 0;
                    lat = dm(f[2], f[3]);
                    lon = dm(f[4], f[5]);
                    sats = f[7];
                    alt = f[9];
                    utc = f[1];
                } catch (Exception ignored) { }
            }
        }
        StringBuilder b = new StringBuilder("{");
        b.append("\"fix\":").append(fix);
        if (fix) {
            b.append(",\"lat\":").append(lat.isEmpty() ? "null" : lat);
            b.append(",\"lon\":").append(lon.isEmpty() ? "null" : lon);
            b.append(",\"alt\":").append(alt.isEmpty() ? "null" : alt);
            b.append(",\"sats\":").append(sats.isEmpty() ? "null" : sats);
            b.append(",\"utc\":\"").append(utc).append("\"");
        }
        b.append('}');
        return b.toString();
    }

    /** ddmm.mmmm + hemisphere -> grade zecimale */
    private static String dm(String v, String hemi) {
        try {
            double d = Double.parseDouble(v);
            int deg = (int) (d / 100.0);
            double min = d - deg * 100.0;
            double dec = deg + min / 60.0;
            if (hemi != null && (hemi.startsWith("S") || hemi.startsWith("W"))) dec = -dec;
            return String.format(java.util.Locale.US, "%.6f", dec);
        } catch (Exception e) {
            return "";
        }
    }
}
