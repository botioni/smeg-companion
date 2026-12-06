package ro.smegprobe;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/** Scanare retea (PAN/tethering), porturi si probe brute. Fara root. */
final class Net {
    static final int[] PORTS = {23, 21, 80, 3333, 20000};
    static final String[] PORT_NAMES = {"Telnet vxWorks", "FTP", "HTTP", "GPS? (de explorat)", "serviciu? (de explorat)"};

    static final class Host {
        String ip = "";
        final List<Integer> ports = new ArrayList<>();
        boolean port23;
    }

    interface Callback {
        void progress(int done, int total, String note);
        void host(Host h);
        void done(List<Host> hosts);
    }

    private Net() { }

    private static Context appCtx;

    static void init(Context c) {
        if (c != null) appCtx = c.getApplicationContext();
    }

    /**
     * Leaga socket-ul la reteaua de tethering (bt-pan), ca traficul spre unitate
     * sa nu incerce prin WiFi cand telefonul are si WLAN activ.
     */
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

    static String portName(int p) {
        for (int i = 0; i < PORTS.length; i++) if (PORTS[i] == p) return PORT_NAMES[i];
        return "port " + p;
    }

    /** Vecinul din tabela ARP de pe bt-pan = cel mai probabil unitatea. */
    static String neighbor() {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"/system/bin/sh", "-c", "ip neigh show"});
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) {
                String[] tok = line.trim().split("\\s+");
                if (tok.length < 3 || !tok[0].matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) continue;
                if (line.contains("bt-pan")) return tok[0];
            }
            p.waitFor();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    static List<String> interfacesText() {
        List<String> out = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface ni : Collections.list(en)) {
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address) {
                        boolean up = ni.isUp();
                        out.add(ni.getName() + (up ? " UP " : " DOWN ") + a.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) { }
        return out;
    }


    /** Primul IP IPv4 de retea (wlan preferat), pentru teste locale fara PAN. */
    static String localIp() {
        String best = null;
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface ni : Collections.list(en)) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName().toLowerCase(Locale.US);
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address)) continue;
                    String ip = a.getHostAddress();
                    if (ip.startsWith("127.")) continue;
                    if (n.startsWith("wlan")) return ip;
                    if (best == null) best = ip;
                }
            }
        } catch (Exception ignored) { }
        return best;
    }

    static String panIp() {
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface ni : Collections.list(en)) {
                if (!ni.getName().toLowerCase(Locale.US).startsWith("bt-pan")) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses()))
                    if (a instanceof Inet4Address) return a.getHostAddress();
            }
        } catch (Exception ignored) { }
        return null;
    }

    private static List<String> subnets() {
        Set<String> panBases = new LinkedHashSet<>();
        Set<String> otherBases = new LinkedHashSet<>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface ni : Collections.list(en)) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName().toLowerCase(Locale.US);
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address)) continue;
                    String ip = a.getHostAddress();
                    String base = ip.substring(0, ip.lastIndexOf('.') + 1);
                    boolean isPan = n.startsWith("bt-pan") || n.startsWith("pan");
                    if (isPan) {
                        panBases.add(base);
                    } else if (n.startsWith("wlan") || n.startsWith("eth") || n.startsWith("usb") || n.startsWith("rndis")) {
                        if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) otherBases.add(base);
                    }
                }
            }
        } catch (Exception ignored) { }
        if (!panBases.isEmpty()) return new ArrayList<>(panBases);
        if (!otherBases.isEmpty()) return new ArrayList<>(otherBases);
        // numele interfetei de tethering difera intre producatori; incercam subretele tipice
        List<String> fallback = new ArrayList<>();
        fallback.add("192.168.44.");
        fallback.add("192.168.43.");
        return fallback;
    }

    static void scan(final ExecutorService pool, final Callback cb) {
        final List<String> bases = subnets();
        final int total = bases.size() * 254;
        final AtomicInteger done = new AtomicInteger();
        final List<Host> found = Collections.synchronizedList(new ArrayList<>());
        final List<Future<?>> futures = new ArrayList<>();

        for (final String base : bases) {
            for (int h = 1; h < 255; h++) {
                final String ip = base + h;
                futures.add(pool.submit(() -> {
                    Host host = new Host();
                    host.ip = ip;
                    for (int p : PORTS) if (tcpOpen(ip, p, 320)) host.ports.add(p);
                    if (!host.ports.isEmpty()) {
                        host.port23 = host.ports.contains(23);
                        found.add(host);
                        cb.host(host);
                    }
                    int d = done.incrementAndGet();
                    if (d % 3 == 0 || d == total)
                        cb.progress(d, total, ip + " · " + found.size() + " gasite");
                }));
            }
        }
        for (Future<?> f : futures) {
            try { f.get(); } catch (Exception ignored) { }
        }
        Collections.sort(found, (a, b) -> score(a) - score(b));
        cb.done(found);
    }

    private static int score(Host h) {
        if (h.ports.contains(23)) return 0;
        if (h.ports.contains(3333)) return 1;
        if (h.ports.contains(20000)) return 2;
        if (h.ports.contains(80)) return 3;
        return 4;
    }

    static boolean tcpOpen(String ip, int port, int timeoutMs) {
        try (Socket s = new Socket()) {
            bindPan(s);
            s.connect(new InetSocketAddress(ip, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Citire pasiva: util pentru servicii care trimit date singure (GPS etc.). */
    static String probe(String ip, int port, int readMs) {
        return probe(ip, port, readMs, null);
    }

    static String probe(String ip, int port, int readMs, String send) {
        try (Socket s = new Socket()) {
            bindPan(s);
            s.connect(new InetSocketAddress(ip, port), 2000);
            s.setSoTimeout(300);
            if (send != null) {
                OutputStream o = s.getOutputStream();
                o.write(send.getBytes("ISO-8859-1"));
                o.flush();
            }
            InputStream in = s.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            long end = System.currentTimeMillis() + readMs;
            while (System.currentTimeMillis() < end && bo.size() < 8192) {
                try {
                    int n = in.read(buf);
                    if (n < 0) break;
                    bo.write(buf, 0, n);
                    if (bo.size() > 0) break; // prima rafala e suficienta pentru diagnostic
                } catch (SocketTimeoutException te) {
                    if (bo.size() > 0) break;
                }
            }
            if (bo.size() == 0) return "(conectat, dar nu a trimis date in " + readMs + " ms)";
            return dump(bo.toByteArray());
        } catch (Exception e) {
            return "Eroare: " + e;
        }
    }

    /** Asculta un serviciu TCP o perioada si intoarce tot ce trimite (hex + ASCII). */
    static String listen(String ip, int port, int readMs) {
        try (Socket s = new Socket()) {
            bindPan(s);
            s.connect(new InetSocketAddress(ip, port), 2000);
            s.setSoTimeout(400);
            InputStream in = s.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            long end = System.currentTimeMillis() + readMs;
            while (System.currentTimeMillis() < end && bo.size() < 65536) {
                try {
                    int n = in.read(buf);
                    if (n < 0) break;
                    if (n > 0) bo.write(buf, 0, n);
                } catch (SocketTimeoutException te) {
                    // fara date in fereastra; continuam pana la deadline
                }
            }
            if (bo.size() == 0) return "(conectat, dar nu a trimis date in " + readMs + " ms)";
            return dump(bo.toByteArray(), 4096);
        } catch (Exception e) {
            return "Eroare: " + e;
        }
    }

    private static String dump(byte[] d) {
        return dump(d, 512);
    }

    private static String dump(byte[] d, int maxBytes) {
        int n = Math.min(d.length, maxBytes);
        StringBuilder ascii = new StringBuilder();
        StringBuilder hex = new StringBuilder();
        for (int i = 0; i < n; i++) {
            int v = d[i] & 0xFF;
            ascii.append(v >= 32 && v < 127 ? (char) v : '.');
            hex.append(String.format(Locale.US, "%02X ", v));
            if ((i + 1) % 16 == 0) { ascii.append('\n'); hex.append('\n'); }
        }
        return "Text:\n" + ascii + "\nHex (" + d.length + " B):\n" + hex;
    }
}
