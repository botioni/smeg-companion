package ro.smegbridge;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/** Retea: IP-ul PAN (tethering) si IP-urile locale. */
final class Net {
    private Net() { }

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

    static List<String> interfacesText() {
        List<String> out = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface ni : Collections.list(en)) {
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address) {
                        out.add(ni.getName() + (ni.isUp() ? " UP " : " DOWN ") + a.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) { }
        return out;
    }
}
