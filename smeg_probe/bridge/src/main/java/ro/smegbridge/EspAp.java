package ro.smegbridge;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSuggestion;
import android.net.wifi.WifiNetworkSpecifier;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.net.HttpURLConnection;
import java.net.URL;

/** Conexiune directa la AP-ul ESP (SMEG-MODEM / 192.168.4.1) pentru setari si OTA. */
final class EspAp {
    static final String SSID = "SMEG-MODEM";
    static final String PASS = "Sm3g!M0dem#2026";
    static final String BASE = "http://192.168.4.1";

    interface Cb { void ok(Network net); void fail(String msg); }
    interface Progress { void onProgress(int sent, int total); }
    interface Src { InputStream open() throws Exception; long length(); }

    /** Parseaza /api/status tolerant la bug-ul v0.45-v0.49 (lipseste virgula in array-ul lcd: ["titlu""linie"). */
    static org.json.JSONObject parseStatus(String js) throws Exception {
        try {
            return new org.json.JSONObject(js);
        } catch (Exception e) {
            if (js != null && js.contains("\"lcd\":[\"") && js.contains("\"\"")) {
                String fixed = js.replaceFirst("(\"lcd\":\\[\"[^\"]*)\"\"", "$1\",\"");
                return new org.json.JSONObject(fixed);
            }
            throw e;
        }
    }

    static String ssid(Context c) { return Bt.prefs(c).getString("esp_ap_ssid", SSID); }
    static String pass(Context c) {
        String p = Bt.prefs(c).getString("esp_ap_pass", PASS);
        if ("smeg1234".equals(p)) return PASS;   // migrare parola veche implicita
        return p;
    }
    static String host(Context c) {
        String h = Bt.prefs(c).getString("esp_host", "192.168.4.1");
        if (h == null || h.trim().isEmpty()) h = "192.168.4.1";
        h = h.trim();
        if (h.startsWith("http://")) h = h.substring(7);
        if (h.startsWith("https://")) h = h.substring(8);
        while (h.endsWith("/")) h = h.substring(0, h.length() - 1);
        return h;
    }
    static String base(Context c) { return "http://" + host(c); }
    static boolean autoAp(Context c) { return Bt.prefs(c).getBoolean("esp_ap_auto", true); }

    /** Adauga reteaua AP-ului ESP ca sugestie WiFi (Android se conecteaza automat, ca la o retea salvata). */
    static void ensureSuggestion(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < 29) return;
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return;
            String ssid = ssid(ctx), pass = pass(ctx);
            String oldSsid = Bt.prefs(ctx).getString("esp_sug_ssid", "");
            String oldPass = Bt.prefs(ctx).getString("esp_sug_pass", "");
            if (ssid.equals(oldSsid) && pass.equals(oldPass)) return;
            if (!oldSsid.isEmpty() && oldPass.length() >= 8) {
                try {
                    WifiNetworkSuggestion old = new WifiNetworkSuggestion.Builder()
                            .setSsid(oldSsid).setWpa2Passphrase(oldPass).build();
                    wm.removeNetworkSuggestions(Collections.singletonList(old));
                } catch (Exception ignored) { }
            }
            WifiNetworkSuggestion.Builder b = new WifiNetworkSuggestion.Builder()
                    .setSsid(ssid).setWpa2Passphrase(pass);
            if (Build.VERSION.SDK_INT >= 30) b.setIsAppInteractionRequired(false);
            int r = wm.addNetworkSuggestions(Collections.singletonList(b.build()));
            Bt.prefs(ctx).edit().putString("esp_sug_ssid", ssid).putString("esp_sug_pass", pass).apply();
            android.util.Log.i("EspAp", "network suggestion " + ssid + " -> " + r);
        } catch (Exception e) {
            android.util.Log.w("EspAp", "ensureSuggestion: " + e);
        }
    }

    static String connectedSsid(Context ctx) {
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return "";
            String s = wm.getConnectionInfo().getSSID();
            if (s == null) return "";
            if (s.startsWith("\"") && s.endsWith("\"") && s.length() > 1) s = s.substring(1, s.length() - 1);
            if (s.equals("<unknown ssid>")) return "";
            return s;
        } catch (Exception e) {
            return "";
        }
    }

    private static Context appCtx;
    private static final Object BIND_LOCK = new Object();

    private EspAp() { }

    static ConnectivityManager.NetworkCallback request(Context ctx, Cb cb) {
        appCtx = ctx.getApplicationContext();
        Handler h = new Handler(Looper.getMainLooper());
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) { h.post(() -> cb.fail("Fara ConnectivityManager")); return null; }
        WifiNetworkSpecifier spec = new WifiNetworkSpecifier.Builder()
                .setSsid(ssid(ctx))
                .setWpa2Passphrase(pass(ctx))
                .build();
        NetworkRequest req = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(spec)
                .build();
        ConnectivityManager.NetworkCallback ncb = new ConnectivityManager.NetworkCallback() {
            private boolean done = false;
            @Override public void onAvailable(Network network) {
                if (done) return;
                done = true;
                h.post(() -> cb.ok(network));
            }
            @Override public void onUnavailable() {
                if (done) return;
                done = true;
                h.post(() -> cb.fail("Nu m-am putut conecta la " + ssid(ctx)));
            }
        };
        try {
            cm.requestNetwork(req, ncb, 30000);
        } catch (Exception e) {
            h.post(() -> cb.fail("Eroare WiFi: " + e));
            return null;
        }
        return ncb;
    }

    static void release(Context ctx, ConnectivityManager.NetworkCallback cb) {
        if (cb == null) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) cm.unregisterNetworkCallback(cb);
        } catch (Exception ignored) { }
    }

    private static HttpURLConnection open(Network net, String url, int readTimeout) throws Exception {
        HttpURLConnection c = (HttpURLConnection) net.openConnection(new URL(url));
        c.setConnectTimeout(5000);
        c.setReadTimeout(readTimeout);
        c.setUseCaches(false);
        return c;
    }

    private static byte[] readAll(HttpURLConnection c) throws Exception {
        InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) return new byte[0];
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[4096];
        int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        in.close();
        return bo.toByteArray();
    }

    static boolean vpnActive(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network n = cm.getActiveNetwork();
            NetworkCapabilities c = n == null ? null : cm.getNetworkCapabilities(n);
            return c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isBindError(Throwable t) {
        while (t != null) {
            String m = t.getMessage();
            if (m != null && (m.contains("Binding socket") || m.contains("EPERM") || m.contains("not permitted"))) return true;
            t = t.getCause();
        }
        return false;
    }

    private static HttpURLConnection openPlain(String url, int readTimeout) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(readTimeout);
        c.setUseCaches(false);
        return c;
    }

    private static String getBound(Network net, String url, int readTimeout) throws Exception {
        synchronized (BIND_LOCK) {
            ConnectivityManager cm = appCtx == null ? null
                    : (ConnectivityManager) appCtx.getSystemService(Context.CONNECTIVITY_SERVICE);
            boolean bound = false;
            try {
                if (cm != null) { try { bound = cm.bindProcessToNetwork(net); } catch (Exception ignored) { } }
                HttpURLConnection c = openPlain(url, readTimeout);
                c.setRequestMethod("GET");
                try { return new String(readAll(c), "UTF-8"); }
                finally { c.disconnect(); }
            } finally {
                if (cm != null) { try { cm.bindProcessToNetwork(null); } catch (Exception ignored) { } }
            }
        }
    }

    private static void streamPost(HttpURLConnection c, byte[] body, String contentType, Progress pg) throws Exception {
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", contentType);
        c.setFixedLengthStreamingMode(body.length);
        OutputStream out = c.getOutputStream();
        int sent = 0, lastPct = -1;
        final int CHUNK = 4096;
        for (int off = 0; off < body.length; off += CHUNK) {
            int n = Math.min(CHUNK, body.length - off);
            out.write(body, off, n);
            out.flush();
            sent += n;
            int pct = body.length == 0 ? 100 : (int) ((long) sent * 100 / body.length);
            if (pg != null && pct != lastPct) {
                lastPct = pct;
                pg.onProgress(sent, body.length);
            }
        }
        out.close();
        if (pg != null) pg.onProgress(body.length, body.length);
    }

    private static String postBound(Network net, String url, byte[] body, String contentType, Progress pg) throws Exception {
        synchronized (BIND_LOCK) {
            ConnectivityManager cm = appCtx == null ? null
                    : (ConnectivityManager) appCtx.getSystemService(Context.CONNECTIVITY_SERVICE);
            try {
                if (cm != null) { try { cm.bindProcessToNetwork(net); } catch (Exception ignored) { } }
                HttpURLConnection c = openPlain(url, 90000);
                streamPost(c, body, contentType, pg);
                try { return new String(readAll(c), "UTF-8"); }
                finally { c.disconnect(); }
            } finally {
                if (cm != null) { try { cm.bindProcessToNetwork(null); } catch (Exception ignored) { } }
            }
        }
    }

    private static String getPlain(String url, int readTimeout) throws Exception {
        HttpURLConnection c = openPlain(url, readTimeout);
        c.setRequestMethod("GET");
        try { return new String(readAll(c), "UTF-8"); }
        finally { c.disconnect(); }
    }

    private static String postPlain(String url, byte[] body, String contentType, Progress pg) throws Exception {
        HttpURLConnection c = openPlain(url, 90000);
        streamPost(c, body, contentType, pg);
        try { return new String(readAll(c), "UTF-8"); }
        finally { c.disconnect(); }
    }

    static String get(Network net, String url, int readTimeout) throws Exception {
        if (net == null || vpnActive(appCtx)) {
            // Cu VPN activ (Tailscale) Android blocheaza bind-ul pe WiFi, dar traficul normal
            // catre 192.168.4.1 merge daca telefonul e conectat la SMEG-MODEM (ca in browser).
            return getPlain(url, readTimeout);
        }
        try {
            HttpURLConnection c = open(net, url, readTimeout);
            c.setRequestMethod("GET");
            try { return new String(readAll(c), "UTF-8"); }
            finally { c.disconnect(); }
        } catch (Exception e) {
            if (!isBindError(e)) throw e;
            try { return getBound(net, url, readTimeout); }
            catch (Exception e2) { return getPlain(url, readTimeout); }
        }
    }

    static String post(Network net, String url, byte[] body, String contentType) throws Exception {
        return post(net, url, body, contentType, null);
    }

    static String post(Network net, String url, byte[] body, String contentType, Progress pg) throws Exception {
        if (net == null || vpnActive(appCtx)) {
            return postPlain(url, body, contentType, pg);
        }
        try {
            HttpURLConnection c = open(net, url, 90000);
            streamPost(c, body, contentType, pg);
            try { return new String(readAll(c), "UTF-8"); }
            finally { c.disconnect(); }
        } catch (Exception e) {
            if (!isBindError(e)) throw e;
            try { return postBound(net, url, body, contentType, pg); }
            catch (Exception e2) { return postPlain(url, body, contentType, pg); }
        }
    }

    private static void streamPostSrc(HttpURLConnection c, Src src, String contentType, Progress pg) throws Exception {
        long total = src.length();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", contentType);
        c.setFixedLengthStreamingMode(total);
        long sent = 0;
        int lastPct = -1;
        try (InputStream in = src.open(); OutputStream out = c.getOutputStream()) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (n == 0) continue;
                out.write(buf, 0, n);
                sent += n;
                int pct = total <= 0 ? 100 : (int) (sent * 100 / total);
                if (pg != null && pct != lastPct) {
                    lastPct = pct;
                    pg.onProgress((int) sent, (int) total);
                }
            }
            out.flush();
        }
        if (pg != null) pg.onProgress((int) sent, (int) total);
        if (sent != total) throw new Exception("trimis " + sent + " din " + total + " B");
    }

    private static String postStreamPlain(String url, Src src, String contentType, Progress pg) throws Exception {
        HttpURLConnection c = openPlain(url, 120000);
        streamPostSrc(c, src, contentType, pg);
        try { return new String(readAll(c), "UTF-8"); }
        finally { c.disconnect(); }
    }

    private static String postStreamBound(Network net, String url, Src src, String contentType, Progress pg) throws Exception {
        synchronized (BIND_LOCK) {
            ConnectivityManager cm = appCtx == null ? null
                    : (ConnectivityManager) appCtx.getSystemService(Context.CONNECTIVITY_SERVICE);
            try {
                if (cm != null) { try { cm.bindProcessToNetwork(net); } catch (Exception ignored) { } }
                return postStreamPlain(url, src, contentType, pg);
            } finally {
                if (cm != null) { try { cm.bindProcessToNetwork(null); } catch (Exception ignored) { } }
            }
        }
    }

    static String postStream(Network net, String url, Src src, String contentType, Progress pg) throws Exception {
        if (net == null || vpnActive(appCtx)) {
            return postStreamPlain(url, src, contentType, pg);
        }
        try {
            HttpURLConnection c = open(net, url, 120000);
            streamPostSrc(c, src, contentType, pg);
            try { return new String(readAll(c), "UTF-8"); }
            finally { c.disconnect(); }
        } catch (Exception e) {
            if (!isBindError(e)) throw e;
            return postStreamBound(net, url, src, contentType, pg);
        }
    }

    static byte[] assetBytes(Context ctx, String name) {
        try (InputStream in = ctx.getAssets().open(name)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    static String assetText(Context ctx, String name) {
        byte[] b = assetBytes(ctx, name);
        if (b == null) return "";
        try { return new String(b, "UTF-8"); } catch (Exception e) { return ""; }
    }

    static int assetFwVersion(Context ctx) {
        String mf = assetText(ctx, "fw/manifest.txt");
        for (String ln : mf.split("\n")) {
            ln = ln.trim();
            if (ln.startsWith("version=")) {
                try { return Integer.parseInt(ln.substring(8).trim()); } catch (Exception ignored) { }
            }
        }
        return 0;
    }
}
