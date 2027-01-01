package ro.smegbridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Window;
import android.net.Network;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Bridge: API + trimitere locatie. UI simplu, comercial. */
public class MainActivity extends Activity {
    private static final int BG = 0xFF0B1622;
    private static final int CARD = 0xFF0F2234;
    private static final int LINE = 0xFF1F3B55;
    private static final int TEXT = 0xFFE8F2FB;
    private static final int MUTED = 0xFF8FB0C9;
    private static final int ACCENT = 0xFF38BDF8;
    private static final int OK = 0xFF37D67A;
    private static final int BLUE = 0xFF1D5FBF;

    private TextView pill, statusText, btText;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 1000); }
    };
    private Button toggle;
    private EditText lat, lng, label;

    private String usbModeLabel() {
        boolean test = false;
        try { test = Bt.prefs(this).getBoolean("esp_usb_test", false); } catch (Exception ignored) { }
        return test ? "USB mod: TEST VID generic (experimental) - apasa pt. normal"
                    : "USB mod: CHEIE PSA normal (243a:0001) - apasa pt. test";
    }

    private String wifiEspLabel() {
        boolean on = true;
        try { on = Bt.prefs(this).getBoolean("esp_wifi_on", true); } catch (Exception ignored) { }
        return on ? "WiFi ESP (AP): PORNIT - apasa ca sa opresti (BLE)" : "WiFi ESP (AP): OPRIT - apasa ca sa pornesti (BLE)";
    }

    private String espSsid() { return EspAp.ssid(this); }
    private String espPass() { return EspAp.pass(this); }
    private String espBase() { return EspAp.base(this); }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private GradientDrawable bg(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private GradientDrawable bgStroke(int color, int stroke, int radiusDp) {
        GradientDrawable g = bg(color, radiusDp);
        g.setStroke(dp(1), stroke);
        return g;
    }

    private TextView label(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String s, boolean primary, Runnable r) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackground(primary ? bg(BLUE, 8) : bgStroke(CARD, LINE, 8));
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setOnClickListener(v -> r.run());
        return b;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        PortalServer.initContext(this.getApplicationContext());
        EspAp.ensureSuggestion(this.getApplicationContext());

        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(18), dp(16), dp(24));
        sc.addView(root);

        TextView t = label("SMEG Bridge", 25, TEXT, true);
        root.addView(t);
        TextView sub = label("API pentru masina · notificari · locatie", 12, MUTED, false);
        sub.setPadding(0, dp(2), 0, dp(14));
        root.addView(sub);

        // status card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(bgStroke(CARD, LINE, 10));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView st = label("Stare", 12, MUTED, true);
        row.addView(st, new LinearLayout.LayoutParams(0, -2, 1));
        pill = label("oprit", 12, Color.WHITE, true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(10), dp(3), dp(10), dp(3));
        pill.setBackground(bg(0xFF3B1518, 10));
        row.addView(pill);
        card.addView(row);

        statusText = label("", 12, TEXT, false);
        statusText.setPadding(0, dp(8), 0, 0);
        statusText.setLineSpacing(0, 1.3f);
        card.addView(statusText);

        btText = label("", 11, MUTED, false);
        btText.setPadding(0, dp(4), 0, 0);
        card.addView(btText);
        root.addView(card, lp(0, 12));

        toggle = button("Porneste bridge", true, () -> {
            if (PortalServer.isRunning()) stopService(new Intent(this, BridgeService.class));
            else {
                Intent s = new Intent(this, BridgeService.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
                else startService(s);
            }
            refresh();
        });
        root.addView(toggle, lp(8, 6));

        android.widget.Switch auto = new android.widget.Switch(this);
        auto.setText("Porneste automat la conectarea Bluetooth");
        auto.setTextColor(TEXT);
        auto.setTextSize(13);
        auto.setChecked(Bt.autoStart(this));
        auto.setOnCheckedChangeListener((btn, on) -> Bt.setAutoStart(this, on));
        root.addView(auto);

        android.widget.Switch autoSrc = new android.widget.Switch(this);
        autoSrc.setText("Auto sursa Bluetooth dupa conectare (asteapta pornirea unitatii)");
        autoSrc.setTextColor(TEXT);
        autoSrc.setTextSize(13);
        autoSrc.setChecked(Bt.prefs(this).getBoolean("auto_bt_source", true));
        autoSrc.setOnCheckedChangeListener((btn, on) -> {
            Bt.prefs(this).edit().putBoolean("auto_bt_source", on).apply();
            toast(on ? "Auto sursa Bluetooth: PORNIT (dupa ~10s de la conectare)" : "Auto sursa Bluetooth: OPRIT");
        });
        root.addView(autoSrc);

        android.widget.Switch autoScr = new android.widget.Switch(this);
        autoScr.setText("Auto ecran Internet (psakey) - face ESP (dupa pornire/conectare)");
        autoScr.setTextColor(TEXT);
        autoScr.setTextSize(13);
        autoScr.setChecked(Bt.prefs(this).getBoolean("auto_bt_screen", true));
        autoScr.setOnCheckedChangeListener((btn, on) -> {
            Bt.prefs(this).edit().putBoolean("auto_bt_screen", on).apply();
            PortalServer.sendAutoScreen(on);
            toast(on ? "Auto ecran Internet (ESP): PORNIT" : "Auto ecran Internet (ESP): OPRIT");
        });
        root.addView(autoScr);

        android.widget.Switch shSw = new android.widget.Switch(this);
        shSw.setText("Acces shell prin API (/api/sh)");
        shSw.setTextColor(TEXT);
        shSw.setTextSize(13);
        shSw.setChecked(Bt.prefs(this).getBoolean("allow_sh", true));
        shSw.setOnCheckedChangeListener((btn, on) -> {
            Bt.prefs(this).edit().putBoolean("allow_sh", on).apply();
            toast(on ? "Shell activ" : "Shell oprit");
        });
        root.addView(shSw);
        root.addView(button("Unitate Bluetooth (ce declanseaza)", false, this::pickBluetooth), lp(6, 4));
        android.widget.Switch wifiSw = new android.widget.Switch(this);
        wifiSw.setText("WiFi ESP (AP)");
        wifiSw.setTextColor(TEXT);
        wifiSw.setTextSize(13);
        wifiSw.setChecked(Bt.prefs(this).getBoolean("esp_wifi_on", true));
        wifiSw.setOnCheckedChangeListener((btn, on) -> {
            Bt.prefs(this).edit().putBoolean("esp_wifi_on", on).apply();
            PortalServer.sendWifiCmd(on ? 1 : 0);
            toast(on ? "WiFi ESP: pornit - comanda prin BLE (~3s)" : "WiFi ESP: oprit - comanda prin BLE (~3s)");
        });
        root.addView(wifiSw, lp(6, 4));
        android.widget.Switch dispSw = new android.widget.Switch(this);
        dispSw.setText("Display ESP (LCD)");
        dispSw.setTextColor(TEXT);
        dispSw.setTextSize(13);
        dispSw.setChecked(Bt.prefs(this).getBoolean("esp_display_on", true));
        dispSw.setOnCheckedChangeListener((btn, on) -> {
            Bt.prefs(this).edit().putBoolean("esp_display_on", on).apply();
            PortalServer.sendDisplayCmd(on);
            toast(on ? "Display ESP: pornit" : "Display ESP: OPRIT definitiv (nu se mai aprinde)");
        });
        root.addView(dispSw, lp(0, 4));
        android.widget.Switch usbSw = new android.widget.Switch(this);
        usbSw.setText("Cheie PSA 243a:0001 (OFF = SMEG Composite)");
        usbSw.setTextColor(TEXT);
        usbSw.setTextSize(13);
        usbSw.setChecked(!Bt.prefs(this).getBoolean("esp_usb_test2", false));
        usbSw.setOnCheckedChangeListener((btn, on) -> {
            boolean test = !on;
            Bt.prefs(this).edit().putBoolean("esp_usb_test2", test).apply();
            PortalServer.sendUsbMode(test ? 1 : 0);
            toast(on ? "USB: CHEIE PSA normal - ESP reporneste (~3s)"
                     : "USB: SMEG Composite (implicit) - ESP reporneste (~3s)");
        });
        root.addView(usbSw, lp(0, 4));
        root.addView(button("Sursa audio: Bluetooth (unitate)", true, this::switchSourceBt), lp(6, 4));
        root.addView(button("Ecran unitate: Internet (psakey)", true, this::switchScreenInternet), lp(0, 4));
        root.addView(button("Muzica pe card (WiFi)", true, this::pickMusic), lp(6, 4));
        root.addView(button("Modem ESP (WiFi AP): setari / OTA", true, this::showEspDialog), lp(6, 4));
        root.addView(button("Pagina unitate: scrie in ESP + instaleaza (WiFi)", true, this::showPageDialog), lp(6, 16));
        root.addView(button("Harta 020: net -> ESP -> unitate", true, this::showMapDialog), lp(6, 4));

        // location card
        LinearLayout loc = new LinearLayout(this);
        loc.setOrientation(LinearLayout.VERTICAL);
        loc.setBackground(bgStroke(CARD, LINE, 10));
        loc.setPadding(dp(12), dp(12), dp(12), dp(12));
        loc.addView(label("TRIMITE O LOCATIE LA MASINA", 11, ACCENT, true));

        lat = input("latitudine (46.7712)");
        loc.addView(lat, lp(8, 5));
        lng = input("longitudine (23.6236)");
        loc.addView(lng, lp(0, 5));
        label = input("nume loc (optional)");
        loc.addView(label, lp(0, 8));
        loc.addView(button("Trimite la masina", true, () -> {
            String a = lat.getText().toString().trim().replace(',', '.');
            String g = lng.getText().toString().trim().replace(',', '.');
            if (a.isEmpty() || g.isEmpty()) { toast("Completeaza lat si lng."); return; }
            PortalServer.addCommand(a, g, label.getText().toString().trim());
            toast("Trimis: " + a + ", " + g);
        }), lp(0, 6));
        root.addView(loc, lp(0, 10));

        TextView hint = label("Din Google Maps: Share → SMEG Bridge. Coordonatele ajung la masina, "
                + "iar pagina de pe ecran porneste navigatia.", 11, MUTED, false);
        hint.setLineSpacing(0, 1.3f);
        root.addView(hint);

        setContentView(sc);

        String[] need = missingPermissions();
        if (need.length > 0) {
            try { requestPermissions(need, 1); } catch (Exception ignored) { }
        } else {
            ui.postDelayed(this::ensureNotificationAccessOnStart, 900);
        }

        handleShare(getIntent());
        refresh();
    }

    private LinearLayout.LayoutParams lp(int topDp, int bottomDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(topDp), 0, dp(bottomDp));
        return p;
    }

    private EditText num(LinearLayout box, String label, String key, int def) {
        box.addView(label(label, 11, MUTED, false));
        EditText e = input(String.valueOf(def));
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(Bt.prefs(this).getInt(key, def)));
        box.addView(e, lp(0, 4));
        return e;
    }

    private void editOffset() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(6), dp(18), dp(0));

        EditText et = num(box, "sus (px) - bara unitatii", "top_offset", 60);
        EditText eb = num(box, "jos (px)", "bottom_offset", 32);
        EditText el = num(box, "stanga (px) - butonul unitatii", "left_offset", 56);
        EditText er = num(box, "dreapta (px)", "right_offset", 32);

        new android.app.AlertDialog.Builder(this)
                .setTitle("Zona sigura a paginii (px)")
                .setMessage("Margini libere pentru elementele suprapuse ale unitatii. "
                        + "Le poti ajusta pana cand pagina e incadrata perfect.")
                .setView(box)
                .setPositiveButton("Salveaza", (d, w) -> {
                    android.content.SharedPreferences p = Bt.prefs(this);
                    p.edit()
                            .putInt("top_offset", parse(et, 60))
                            .putInt("bottom_offset", parse(eb, 32))
                            .putInt("left_offset", parse(el, 56))
                            .putInt("right_offset", parse(er, 32))
                            .apply();
                    toast("Zona sigura salvata. Reincarca pagina pe unitate.");
                })
                .setNegativeButton("Anuleaza", null)
                .show();
    }

    private int parse(EditText e, int def) {
        try { return Integer.parseInt(e.getText().toString().trim()); }
        catch (Exception ignored) { return def; }
    }

    private EditText input(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(14);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setBackground(bgStroke(0xFF112A40, LINE, 8));
        e.setPadding(dp(10), dp(8), dp(10), dp(8));
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        if (hint.startsWith("lat") || hint.startsWith("long"))
            e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | InputType.TYPE_NUMBER_FLAG_SIGNED);
        return e;
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShare(intent);
    }

    private void handleShare(Intent it) {
        if (it == null) return;
        String text = null;
        if (Intent.ACTION_SEND.equals(it.getAction())) text = it.getStringExtra(Intent.EXTRA_TEXT);
        else if (Intent.ACTION_VIEW.equals(it.getAction()) && it.getData() != null)
            text = it.getData().toString();
        if (text == null) return;

        double[] ll = parseLatLng(text);
        if (ll != null) { send(ll, text); return; }

        final String url = firstUrl(text);
        if (url != null) {
            final String src = text;
            toast("Citesc linkul...");
            new Thread(() -> {
                final double[] c = resolveCoords(url);
                runOnUiThread(() -> {
                    if (c == null) toast("Link fara coordonate.");
                    else send(c, src);
                });
            }).start();
            return;
        }
        toast("Link fara coordonate.");
    }

    private void send(double[] ll, String label) {
        PortalServer.addCommand(String.valueOf(ll[0]), String.valueOf(ll[1]), label);
        toast("Trimis la masina: " + ll[0] + ", " + ll[1]);
    }

    private static String firstUrl(String t) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("https?://[^\\s]+").matcher(t);
        return m.find() ? m.group() : null;
    }

    /** Rezolva linkul: redirecturi, apoi coordonate din URL, pagina sau geocodare pe numele locului. */
    private static double[] resolveCoords(String url) {
        String cur = url;
        String lastMaps = null;
        int consent = 0;
        for (int hop = 0; hop < 8; hop++) {
            double[] ll = parseLatLng(cur);
            if (ll != null) return ll;
            java.net.HttpURLConnection c = null;
            try {
                c = (java.net.HttpURLConnection) new java.net.URL(cur).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10)");
                int code = c.getResponseCode();
                String loc = c.getHeaderField("Location");
                if (code >= 300 && code < 400 && loc != null) {
                    String next = new java.net.URL(new java.net.URL(cur), loc).toString();
                    if (next.contains("consent.google")) {
                        String cont = param(next, "continue");
                        if (cont != null && consent < 2) {
                            consent++;
                            cur = cont;
                            if (cont.contains("/maps")) lastMaps = cont;
                            c.disconnect();
                            continue;
                        }
                        break;
                    }
                    if (next.contains("/maps")) lastMaps = next;
                    cur = next;
                    c.disconnect();
                    continue;
                }
                // pagina finala: cauta coordonate in continut
                java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                if (in != null) {
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n, total = 0;
                    while ((n = in.read(buf)) > 0 && total < 300000) { bo.write(buf, 0, n); total += n; }
                    in.close();
                    c.disconnect();
                    ll = parseLatLng(bo.toString("UTF-8"));
                    if (ll != null) return ll;
                } else c.disconnect();
                break;
            } catch (Exception e) {
                try { if (c != null) c.disconnect(); } catch (Exception ignored) { }
                break;
            }
        }
        // fallback: geocodeaza numele locului din URL (sau din parametrul q=)
        String place = placeName(lastMaps != null ? lastMaps : cur);
        if (place == null) place = qText(lastMaps != null ? lastMaps : cur);
        if (place != null) return geocode(place);
        return null;
    }

    private static String param(String url, String name) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("[?&]" + name + "=([^&]+)").matcher(url);
            if (!m.find()) return null;
            return java.net.URLDecoder.decode(m.group(1), "UTF-8");
        } catch (Exception e) { return null; }
    }

    private static String qText(String url) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("[?&]q=([^&]+)").matcher(url);
            if (!m.find()) return null;
            String q = java.net.URLDecoder.decode(m.group(1), "UTF-8").replace('+', ' ').trim();
            if (q.matches("^-?\\d+\\.\\d+,.*")) return null;
            return q.isEmpty() ? null : q;
        } catch (Exception e) { return null; }
    }

    private static String placeName(String url) {
        try {
            int a = url.indexOf("/maps/place/");
            if (a < 0) return null;
            a += "/maps/place/".length();
            int b = url.indexOf('/', a);
            String raw = b > 0 ? url.substring(a, b) : url.substring(a);
            raw = raw.replace('+', ' ');
            raw = java.net.URLDecoder.decode(raw, "UTF-8");
            return raw.trim().isEmpty() ? null : raw.trim();
        } catch (Exception e) { return null; }
    }

    private static double[] parseLatLng(String raw) {
        String t = raw;
        try { t = java.net.URLDecoder.decode(raw, "UTF-8"); } catch (Exception ignored) { }
        String[] pats = {
                "!3d(-?\\d+\\.\\d+)!4d(-?\\d+\\.\\d+)",
                "[?&]center=(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)",
                "loc:(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)",
                "[?&]q=(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)",
                "@(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)",
                "[?&]ll=(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)",
                "geo:(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)",
                "^\\s*(-?\\d+\\.\\d+)\\s*,\\s*(-?\\d+\\.\\d+)"
        };
        for (String p : pats) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(p).matcher(t);
            if (m.find()) {
                try { return new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))}; }
                catch (Exception ignored) { }
            }
        }
        return null;
    }

    private boolean btGranted() {
        if (Build.VERSION.SDK_INT < 31) return true;
        try {
            return checkSelfPermission("android.permission.BLUETOOTH_CONNECT")
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) { return false; }
    }

    private static double[] geocode(String place) {
        java.net.HttpURLConnection c = null;
        try {
            String q = java.net.URLEncoder.encode(place, "UTF-8");
            String u = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" + q;
            c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "SMEG-Bridge/1.0");
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            c.disconnect();
            String j = bo.toString("UTF-8");
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\"lat\":\"(-?\\d+\\.\\d+)\",\"lon\":\"(-?\\d+\\.\\d+)\"")
                    .matcher(j);
            if (m.find())
                return new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
        } catch (Exception e) {
            try { if (c != null) c.disconnect(); } catch (Exception ignored) { }
        }
        return geocode2(place);
    }

    private static double[] geocode2(String place) {
        java.net.HttpURLConnection c = null;
        try {
            String q = java.net.URLEncoder.encode(place, "UTF-8");
            String u = "https://photon.komoot.io/api/?limit=1&q=" + q;
            c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "SMEG-Bridge/1.0");
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            c.disconnect();
            String j = bo.toString("UTF-8");
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\"coordinates\":\\[(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)\\]")
                    .matcher(j);
            if (m.find())
                return new double[]{Double.parseDouble(m.group(2)), Double.parseDouble(m.group(1))};
        } catch (Exception e) {
            try { if (c != null) c.disconnect(); } catch (Exception ignored) { }
        }
        return null;
    }

    private void pickBluetooth() {
        if (!btGranted()) {
            if (Build.VERSION.SDK_INT >= 31) {
                requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 2);
                toast("Accepta permisiunea Bluetooth, apoi apasa din nou.");
            }
            return;
        }
        final java.util.List<android.bluetooth.BluetoothDevice> list = new java.util.ArrayList<>();
        try {
            android.bluetooth.BluetoothManager bm =
                    (android.bluetooth.BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            android.bluetooth.BluetoothAdapter a = bm == null ? null : bm.getAdapter();
            if (a == null || !a.isEnabled()) { toast("Bluetooth oprit."); return; }
            list.addAll(a.getBondedDevices());
        } catch (Exception e) {
            toast("Nu pot citi dispozitivele: " + e);
            return;
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(bg(CARD, 12));
        box.setPadding(dp(16), dp(14), dp(16), dp(12));

        TextView t = label("Alege unitatea Bluetooth", 17, TEXT, true);
        box.addView(t);
        TextView sub = label("Bridge-ul porneste cand se conecteaza dispozitivul ales.", 11, MUTED, false);
        sub.setPadding(0, dp(4), 0, dp(10));
        box.addView(sub);

        final android.app.Dialog[] dlg = new android.app.Dialog[1];

        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);

        TextView none = label("- fara filtru (orice dispozitiv) -", 13, ACCENT, true);
        none.setPadding(dp(8), dp(10), dp(8), dp(10));
        none.setBackground(bgStroke(0xFF112A40, LINE, 8));
        none.setOnClickListener(v -> { Bt.setTarget(this, "", ""); toast("Fara filtru."); refresh(); dlg[0].dismiss(); });
        listBox.addView(none, lp(0, 8));

        for (final android.bluetooth.BluetoothDevice d : list) {
            String n;
            try { n = d.getName(); } catch (Exception e) { n = null; }
            if (n == null || n.isEmpty()) n = "(fara nume)";
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(bgStroke(0xFF112A40, LINE, 8));
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.addView(label(n, 14, TEXT, true));
            row.addView(label(d.getAddress(), 11, MUTED, false));
            final String name = n;
            row.setOnClickListener(v -> {
                Bt.setTarget(this, d.getAddress(), name);
                toast("Ales: " + name);
                refresh();
                dlg[0].dismiss();
            });
            listBox.addView(row, lp(0, 6));
        }

        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        sc.addView(listBox);
        LinearLayout.LayoutParams scp = new LinearLayout.LayoutParams(-1, dp(300));
        box.addView(sc, scp);

        Button close = button("Inchide", false, () -> dlg[0].dismiss());
        box.addView(close, lp(10, 0));

        dlg[0] = new android.app.Dialog(this);
        dlg[0].requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dlg[0].setContentView(box);
        android.view.Window w = dlg[0].getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            w.setLayout((int) (dm.widthPixels * 0.9f), android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dlg[0].show();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void switchScreenInternet() {
        PortalServer.sendScreenInternet();
        toast("Comut ecranul pe Internet (prin ESP/BLE)...");
    }

    private void switchSourceBt() {
        PortalServer.sendSourceBt();
        toast("Comut sursa pe Bluetooth (prin ESP/BLE)...");
    }

    // ---------------- Modem ESP prin AP (SMEG-MODEM / 192.168.4.1) ----------------
    private Network espNet;
    private android.net.ConnectivityManager.NetworkCallback espCb;
    private TextView espStatus;
    private Dialog espDlg;
    private TextView pageLog;
    private Dialog pageDlg;
    private Dialog otaDlg;
    private android.widget.ProgressBar otaBar;
    private TextView otaPct, otaStep, otaLog;
    private android.widget.Button otaCloseBtn;
    private volatile boolean otaRunning = false;
    private static final int REQ_TREE = 79;
    private static final int REQ_MUSIC = 80;
    private String pendingName, pendingContent;
    private Dialog upDlg;
    private android.widget.ProgressBar upBar;
    private TextView upPct, upStep, upLog;
    private android.widget.Button upCloseBtn;
    private volatile boolean upRunning = false;
    private Dialog mapDlg, mapMenuDlg;
    private android.widget.ProgressBar mapBar;
    private TextView mapPct, mapStep, mapLog;
    private android.widget.Button mapCloseBtn;
    private volatile boolean mapRunning = false;
    private static final int REQ_MAPZIP = 81;
    private static final String MAP_PATCH_URL =
            "https://github.com/botioni/smeg-companion/releases/download/map-020-v12/MAPFILES_020_v12.zip";
    private static final String MAP_UPDATE_URL =
            "https://github.com/botioni/smeg-companion/releases/download/map-020-v12/SMEG_020_UPDATE_Toata_regiunea_020.zip";

    private void espSay(String s) {
        ui.post(() -> { if (espStatus != null) espStatus.setText(s); });
    }

    private void espRelease() {
        EspAp.release(this, espCb);
        espCb = null;
        espNet = null;
    }

    private interface EspAction { void run(Network net); }

    private void espWithNet(EspAction act) {
        if (EspAp.vpnActive(this) || !EspAp.autoAp(this)) {
            // VPN activ sau auto-connect oprit: mergem direct ca browserul
            // (telefonul trebuie sa fie deja conectat la AP-ul ESP sau in acelasi WiFi).
            act.run(null);
            return;
        }
        if (espNet != null) { act.run(espNet); return; }
        espSay("Ma conectez la " + espSsid() + "... accepta dialogul Android.");
        espCb = EspAp.request(this, new EspAp.Cb() {
            @Override public void ok(Network net) {
                espNet = net;
                act.run(net);
            }
            @Override public void fail(String msg) {
                espCb = null;
                espSay(msg + "\n\nApasa \"Deschide setarile WiFi\" si alege " + espSsid()
                        + " (parola " + espPass() + ").");
            }
        });
    }

    private Dialog darkDialog(String title, View content) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(bg(CARD, 14));
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        TextView t = label(title, 18, TEXT, true);
        root.addView(t, lp(0, 10));
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(content, new ScrollView.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int sw = getResources().getDisplayMetrics().widthPixels;
            int sh = getResources().getDisplayMetrics().heightPixels;
            w.setLayout((int) (sw * 0.94), Math.min((int) (sh * 0.86), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return d;
    }

    private void showEspDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        String curWifi = EspAp.connectedSsid(this);
        String wifiLine = "\nWiFi telefon: " + (curWifi.isEmpty() ? "(necunoscut)" :
                (curWifi.equalsIgnoreCase(espSsid()) ? curWifi + "  [conectat la ESP]" : curWifi + " (nu e AP-ul ESP)"));
        String vpnWarn = EspAp.vpnActive(this)
                ? "\nVPN activ (Tailscale): Bridge foloseste HTTP direct; reteaua " + espSsid()
                  + " e sugerata automat pentru conectare.\n" : "";
        espStatus = label("Apasa \"Conecteaza si citeste starea\" pentru a vorbi cu ESP-ul.\n"
                + "Retea dongle: " + espSsid() + "  |  parola: " + espPass() + wifiLine + vpnWarn, 12, TEXT, false);
        espStatus.setTypeface(Typeface.MONOSPACE);
        espStatus.setLineSpacing(0, 1.25f);
        espStatus.setBackground(bg(0xFF112A40, 10));
        espStatus.setPadding(dp(10), dp(10), dp(10), dp(10));
        espStatus.setTextIsSelectable(true);
        espStatus.setMinHeight(dp(120));
        box.addView(espStatus, lp(0, 12));

        box.addView(button("Pagina ESP (dashboard, WiFi, scan, loguri)", true, () -> {
            try { startActivity(new Intent(this, EspWebActivity.class)); }
            catch (Exception e) { toast("Eroare pagina: " + e); }
        }), lp(0, 8));

        box.addView(button("1. Conecteaza si citeste starea", true, () -> {
            espRelease();
            espWithNet(net -> new Thread(() -> {
                try {
                    espSay("Conectat la WiFi. Citesc /api/status...");
                    String js = EspAp.get(net, espBase() + "/api/status", 5000);
                    org.json.JSONObject o = EspAp.parseStatus(js);
                    String st = "FIRMWARE ESP : v" + o.optInt("fw") + " (" + o.optString("fw_str") + ")"
                            + "\nAP           : " + o.optString("ap") + " -> " + o.optString("ap_ip")
                            + "\nSTA          : " + (o.optBoolean("sta") ? "conectat la " + o.optString("ssid")
                                + "\n               IP " + o.optString("ip") + "  gw " + o.optString("gw")
                                : "neconectat" + (o.optString("ssid").isEmpty() ? " (fara WiFi salvat)"
                                    : " (" + o.optString("ssid") + ")"))
                            + "\nBRIDGE       : " + o.optString("bridge")
                            + "\nPPP          : " + (o.optInt("ppp") == 1 ? "RUNNING" : "oprit")
                            + "   USB: " + (o.optInt("usb") == 1 ? "CDC" : "wait")
                            + "\nBLE          : " + (o.optInt("ble") == 1 ? "conectat" : "neconectat")
                            + "  (pachete: " + o.optInt("ble_count") + ")"
                            + "\nDISPLAY      : " + o.optInt("timeout") + " s"
                            + "\nOTA          : " + o.optString("ota");
                    espSay(st);
                } catch (Exception e) {
                    espSay("Eroare citire status:\n" + e
                            + (EspAp.vpnActive(MainActivity.this) ? "\n\nEsti conectat la WiFi-ul SMEG-MODEM? Daca nu: Deschide setarile WiFi si alege " + espSsid() + "." : "")
                            + "\n\nDaca ESP-ul e pe firmware vechi (v0.3), nu are /api/status - trebuie flash v0.5 o data.");
                }
            }).start());
        }), lp(0, 8));

        box.addView(button("2. Setari ESP (WiFi telefon / bridge / display)", false, this::espSettingsDialog), lp(0, 8));
        box.addView(button("Setari conexiune AP ESP (SSID / IP / auto)", false, this::espApSettingsDialog), lp(0, 8));
        box.addView(button("3. Actualizeaza firmware ESP (OTA prin AP)", false, this::espOtaAction), lp(0, 8));
        box.addView(button("Deschide setarile WiFi ale telefonului", false, () -> {
            try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
            catch (Exception ignored) { }
        }), lp(0, 8));
        box.addView(button("Deschide setarile VPN (Tailscale)", false, () -> {
            try { startActivity(new Intent(Settings.ACTION_VPN_SETTINGS)); }
            catch (Exception e) {
                try { startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS)); }
                catch (Exception ignored) { }
            }
        }), lp(0, 8));

        TextView note = label("Android va cere confirmare pentru conectarea la " + espSsid()
                + ". Dupa setari, ESP-ul reporneste si revine in WiFi-ul telefonului (daca e salvat).",
                11, MUTED, false);
        note.setLineSpacing(0, 1.25f);
        box.addView(note, lp(0, 10));

        box.addView(button("Inchide", false, () -> { if (espDlg != null) espDlg.dismiss(); }), lp(0, 4));

        espDlg = darkDialog("Modem ESP (WiFi AP)", box);
        espDlg.setOnDismissListener(d -> espRelease());
        espDlg.show();
    }

    private void espSettingsDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        box.addView(label("WiFi telefon / router (SSID)", 11, MUTED, false));
        EditText eSsid = input("SSID hotspot / router");
        box.addView(eSsid, lp(0, 8));
        box.addView(label("Parola WiFi (gol = retea deschisa)", 11, MUTED, false));
        EditText ePass = input("parola");
        ePass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(ePass, lp(0, 8));
        box.addView(label("Bridge host (gol = gateway WiFi)", 11, MUTED, false));
        EditText eBridge = input("ex: 192.168.43.1");
        box.addView(eBridge, lp(0, 8));
        box.addView(label("Stinge display dupa (secunde, 5..3600)", 11, MUTED, false));
        EditText eTimeout = input("180");
        eTimeout.setInputType(InputType.TYPE_CLASS_NUMBER);
        eTimeout.setText(String.valueOf(Bt.prefs(this).getInt("esp_timeout", 180)));
        box.addView(eTimeout, lp(0, 12));

        Dialog[] holder = new Dialog[1];

        box.addView(button("Salveaza", true, () -> {
            String ssid = eSsid.getText().toString().trim();
            String pass = ePass.getText().toString();
            String bridge = eBridge.getText().toString().trim();
            int timeout = parse(eTimeout, 180);
            Bt.prefs(this).edit().putInt("esp_timeout", timeout).apply();
            if (ssid.isEmpty() && bridge.isEmpty()) { toast("Completeaza SSID sau bridge host."); return; }
            try {
                StringBuilder url = new StringBuilder(espBase()).append("/api/settings?");
                if (!ssid.isEmpty()) {
                    url.append("ssid=").append(java.net.URLEncoder.encode(ssid, "UTF-8"))
                       .append("&pass=").append(java.net.URLEncoder.encode(pass, "UTF-8")).append("&");
                }
                url.append("bridge=").append(java.net.URLEncoder.encode(bridge, "UTF-8"))
                   .append("&timeout=").append(timeout);
                final String u = url.toString();
                if (holder[0] != null) holder[0].dismiss();
                espWithNet(net -> new Thread(() -> {
                    try {
                        String js = EspAp.get(net, u, 6000);
                        espSay("Salvat: " + js + (js.contains("\"reboot\":true") ? "\nESP-ul reporneste..." : ""));
                        if (js.contains("\"reboot\":true")) { espRelease(); }
                    } catch (Exception e) {
                        espSay("Eroare salvare: " + e);
                    }
                }).start());
            } catch (Exception e) { toast("Eroare: " + e); }
        }), lp(0, 8));
        box.addView(button("Anuleaza", false, () -> { if (holder[0] != null) holder[0].dismiss(); }), lp(0, 4));

        Dialog d = darkDialog("Setari ESP", box);
        holder[0] = d;
        d.show();
    }

    private void espApSettingsDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        box.addView(label("SSID AP ESP", 11, MUTED, false));
        EditText eSsid = input("SMEG-MODEM");
        eSsid.setText(EspAp.ssid(this));
        box.addView(eSsid, lp(0, 8));
        box.addView(label("Parola AP ESP", 11, MUTED, false));
        EditText ePass = input("smeg1234");
        ePass.setText(EspAp.pass(this));
        box.addView(ePass, lp(0, 8));
        box.addView(label("IP / host ESP (AP sau WiFi local)", 11, MUTED, false));
        EditText eHost = input("192.168.4.1");
        eHost.setText(EspAp.host(this));
        box.addView(eHost, lp(0, 8));

        android.widget.CheckBox auto = new android.widget.CheckBox(this);
        auto.setText("Conecteaza automat la AP-ul ESP (WifiNetworkSpecifier)");
        auto.setTextColor(TEXT);
        auto.setTextSize(12);
        auto.setChecked(EspAp.autoAp(this));
        box.addView(auto, lp(0, 8));
        box.addView(label("Daca ESP-ul e conectat la un WiFi si il accesezi prin IP-ul lui din acel WiFi, "
                + "debifeaza auto-connect si pune IP-ul ESP aici. Cu VPN/Tailscale pornit, Bridge foloseste "
                + "oricum HTTP direct, ca browserul (conecteaza-te la WiFi-ul ESP).", 11, MUTED, false), lp(0, 10));

        Dialog[] holder = new Dialog[1];
        box.addView(button("Salveaza", true, () -> {
            String ssid = eSsid.getText().toString().trim();
            String pass = ePass.getText().toString();
            String host = eHost.getText().toString().trim();
            if (ssid.isEmpty()) ssid = EspAp.SSID;
            if (host.isEmpty()) host = "192.168.4.1";
            Bt.prefs(this).edit()
                    .putString("esp_ap_ssid", ssid)
                    .putString("esp_ap_pass", pass)
                    .putString("esp_host", host)
                    .putBoolean("esp_ap_auto", auto.isChecked())
                    .apply();
            EspAp.ensureSuggestion(this.getApplicationContext());
            espRelease();
            toast("Setari AP salvate: " + ssid + " @ " + host);
            if (holder[0] != null) holder[0].dismiss();
            if (espDlg != null) { espDlg.dismiss(); showEspDialog(); }
        }), lp(0, 8));
        box.addView(button("Anuleaza", false, () -> { if (holder[0] != null) holder[0].dismiss(); }), lp(0, 4));

        Dialog d = darkDialog("Conexiune AP ESP", box);
        holder[0] = d;
        d.show();
    }

    private void otaUi(int pct, String step, String logAdd, boolean fail) {
        ui.post(() -> {
            if (otaBar != null) {
                if (pct >= 0) otaBar.setProgress(Math.min(100, pct));
                otaBar.setProgressTintList(android.content.res.ColorStateList.valueOf(
                        fail ? 0xFFFF6B6B : (pct >= 100 ? 0xFF37D67A : 0xFF38BDF8)));
            }
            if (otaPct != null) {
                otaPct.setText(pct < 0 ? "--" : pct + "%");
                otaPct.setTextColor(fail ? 0xFFFF8A8A : (pct >= 100 ? 0xFF37D67A : 0xFFE8F2FB));
            }
            if (step != null && otaStep != null) otaStep.setText(step);
            if (logAdd != null && otaLog != null) {
                CharSequence cur = otaLog.getText();
                otaLog.setText((cur == null ? "" : cur.toString()) + logAdd + "\n");
            }
        });
    }

    private void otaFinish(boolean fail) {
        otaRunning = false;
        ui.post(() -> {
            if (otaDlg != null) otaDlg.setCancelable(true);
            if (otaCloseBtn != null) { otaCloseBtn.setEnabled(true); otaCloseBtn.setAlpha(1f); }
        });
    }

    private void espOtaAction() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        otaStep = label("Pregatesc actualizarea...", 14, TEXT, true);
        box.addView(otaStep, lp(0, 10));

        otaBar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        otaBar.setMax(100);
        otaBar.setProgress(0);
        otaBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF38BDF8));
        box.addView(otaBar, new LinearLayout.LayoutParams(-1, dp(12)));

        otaPct = label("0%", 26, TEXT, true);
        otaPct.setGravity(Gravity.CENTER);
        box.addView(otaPct, lp(6, 8));

        otaLog = label("", 11, TEXT, false);
        otaLog.setTypeface(Typeface.MONOSPACE);
        otaLog.setTextIsSelectable(true);
        otaLog.setBackground(bg(0xFF050D16, 10));
        otaLog.setPadding(dp(10), dp(8), dp(10), dp(8));
        otaLog.setLineSpacing(0, 1.2f);
        otaLog.setMinHeight(dp(110));
        box.addView(otaLog, lp(0, 10));

        otaCloseBtn = button("Inchide (dupa ce se termina)", false, () -> { if (otaDlg != null) otaDlg.dismiss(); });
        otaCloseBtn.setEnabled(false);
        otaCloseBtn.setAlpha(0.4f);
        box.addView(otaCloseBtn, lp(0, 4));

        otaDlg = darkDialog("Actualizare firmware ESP (OTA)", box);
        otaDlg.setCancelable(false);
        otaDlg.setOnDismissListener(d -> { otaReleaseRefs(); });
        otaDlg.show();
        otaRunning = true;

        EspAction start = net -> new Thread(() -> runOtaUpload(net), "esp-ota-ui").start();
        if (EspAp.vpnActive(this) || !EspAp.autoAp(this)) {
            start.run(null);
        } else if (espNet != null) {
            start.run(espNet);
        } else {
            otaUi(1, "Ma conectez la " + espSsid() + "...", "Accepta dialogul Android de conectare la " + espSsid(), false);
            espCb = EspAp.request(this, new EspAp.Cb() {
                @Override public void ok(Network net) { espNet = net; start.run(net); }
                @Override public void fail(String msg) { otaFail(msg + "\nDeschide setarile WiFi si alege " + espSsid() + " (parola " + espPass() + ")."); }
            });
        }
    }

    private void otaReleaseRefs() {
        otaBar = null; otaPct = null; otaStep = null; otaLog = null; otaCloseBtn = null; otaDlg = null;
    }

    private void otaFail(String msg) {
        otaUi(-1, "Eroare actualizare firmware", "Eroare: " + msg, true);
        otaFinish(true);
    }

    private void runOtaUpload(Network net) {
        try {
            otaUi(3, "Verific versiunea ESP...", "Conectat. Citesc /api/status...", false);
            String js = EspAp.get(net, espBase() + "/api/status", 5000);
            int devFw = EspAp.parseStatus(js).optInt("fw", 0);
            int assetFw = EspAp.assetFwVersion(this);
            if (assetFw <= 0) { otaFail("Lipseste manifestul firmware din APK."); return; }
            if (devFw >= assetFw) {
                otaUi(100, "Firmware ESP este deja la zi: v" + devFw,
                        "Nu e nevoie de update: ESP are v" + devFw + ", APK are v" + assetFw + ".", false);
                otaFinish(false);
                return;
            }
            byte[] fw = EspAp.assetBytes(this, "fw/smeg_modem.bin");
            if (fw == null || fw.length < 1024) { otaFail("Lipseste smeg_modem.bin din APK."); return; }
            int kb = fw.length / 1024;
            otaUi(5, "Trimit firmware v" + assetFw + " catre ESP (" + kb + " KB)...",
                    "ESP are v" + devFw + " -> actualizez la v" + assetFw + " (" + kb + " KB).", false);
            final int[] lastPct = {-1};
            final long[] lastUi = {0};
            long t0 = System.currentTimeMillis();
            String resp = EspAp.post(net, espBase() + "/api/ota", fw, "application/octet-stream", (sent, total) -> {
                int pct = 5 + (int) ((long) sent * 90 / Math.max(1, total));
                long now = System.currentTimeMillis();
                if (pct != lastPct[0] && (pct >= 100 || now - lastUi[0] >= 120 || pct - lastPct[0] >= 2)) {
                    lastPct[0] = pct;
                    lastUi[0] = now;
                    ui.post(() -> {
                        if (otaBar != null) otaBar.setProgress(pct);
                        if (otaPct != null) otaPct.setText(pct + "%");
                        if (otaStep != null) otaStep.setText("Se scrie in ESP... " + (sent / 1024) + " / " + kb + " KB");
                    });
                }
            });
            long dt = System.currentTimeMillis() - t0;
            otaUi(98, "Validez si repornesc ESP-ul...", "Raspuns ESP: " + resp, false);
            otaUi(100, "Gata! ESP reporneste cu firmware v" + assetFw,
                    "OTA trimis cu succes in " + dt + " ms (" + kb + " KB).\n"
                    + "ESP-ul reporneste; dupa ~8-10s reconecteaza-te la " + espSsid() + " daca e nevoie.", false);
            espRelease();
            otaFinish(false);
        } catch (Exception e) {
            String extra = EspAp.vpnActive(this)
                    ? "\nEsti conectat la WiFi-ul " + espSsid() + "? Daca nu: setarile WiFi -> " + espSsid() + "."
                    : "";
            otaFail(e + extra + "\n\nVerifica dongle-ul (v0.4+ are /api/ota) si WiFi-ul SMEG-MODEM.");
        }
    }

    // ---------------- Muzica telefon -> card ESP (WiFi AP) ----------------
    private void pickMusic() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(i, REQ_MUSIC); }
        catch (Exception e) { toast("Nu pot deschide selectorul de muzica: " + e); }
    }

    private static final class UpItem { android.net.Uri uri; String name; }
    private java.util.List<UpItem> pendingMusic;

    private void musicUi(int pct, String step, String logAdd, boolean fail) {
        ui.post(() -> {
            if (upBar != null) {
                if (pct >= 0) upBar.setProgress(Math.min(100, pct));
                upBar.setProgressTintList(android.content.res.ColorStateList.valueOf(
                        fail ? 0xFFFF6B6B : (pct >= 100 ? 0xFF37D67A : 0xFF38BDF8)));
            }
            if (upPct != null) {
                upPct.setText(pct < 0 ? "--" : pct + "%");
                upPct.setTextColor(fail ? 0xFFFF8A8A : (pct >= 100 ? 0xFF37D67A : 0xFFE8F2FB));
            }
            if (step != null && upStep != null) upStep.setText(step);
            if (logAdd != null && upLog != null) {
                CharSequence cur = upLog.getText();
                upLog.setText((cur == null ? "" : cur.toString()) + logAdd + "\n");
            }
        });
    }

    private void musicFinish(boolean fail) {
        upRunning = false;
        ui.post(() -> {
            if (upDlg != null) upDlg.setCancelable(true);
            if (upCloseBtn != null) { upCloseBtn.setEnabled(true); upCloseBtn.setAlpha(1f); }
        });
    }

    private void musicFail(String msg) {
        musicUi(-1, "Eroare transfer muzica", "Eroare: " + msg, true);
        musicFinish(true);
    }

    private void startMusicUpload(java.util.List<UpItem> items) {
        pendingMusic = items;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        upStep = label("Pregatesc transferul...", 14, TEXT, true);
        box.addView(upStep, lp(0, 10));
        upBar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        upBar.setMax(100);
        upBar.setProgress(0);
        upBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF38BDF8));
        box.addView(upBar, new LinearLayout.LayoutParams(-1, dp(12)));
        upPct = label("0%", 26, TEXT, true);
        upPct.setGravity(Gravity.CENTER);
        box.addView(upPct, lp(6, 8));
        upLog = label("", 11, TEXT, false);
        upLog.setTypeface(Typeface.MONOSPACE);
        upLog.setTextIsSelectable(true);
        upLog.setBackground(bg(0xFF050D16, 10));
        upLog.setPadding(dp(10), dp(8), dp(10), dp(8));
        upLog.setLineSpacing(0, 1.2f);
        upLog.setMinHeight(dp(100));
        box.addView(upLog, lp(0, 10));
        upCloseBtn = button("Inchide", false, () -> { if (upDlg != null) upDlg.dismiss(); });
        upCloseBtn.setEnabled(false);
        upCloseBtn.setAlpha(0.4f);
        box.addView(upCloseBtn, lp(0, 4));
        upDlg = darkDialog("Muzica pe card (WiFi)", box);
        upDlg.setCancelable(false);
        upDlg.setOnDismissListener(d -> {
            upBar = null; upPct = null; upStep = null; upLog = null; upCloseBtn = null; upDlg = null;
            espRelease();
        });
        upDlg.show();
        upRunning = true;

        EspAction start = net -> new Thread(() -> runMusicUpload(net, items), "music-up").start();
        if (EspAp.vpnActive(this) || !EspAp.autoAp(this)) {
            start.run(null);
        } else if (espNet != null) {
            start.run(espNet);
        } else {
            musicUi(1, "Ma conectez la " + espSsid() + "...", "Accepta dialogul Android de conectare la " + espSsid(), false);
            espRelease();
            espCb = EspAp.request(this, new EspAp.Cb() {
                @Override public void ok(Network net) { espNet = net; start.run(net); }
                @Override public void fail(String msg) {
                    espCb = null;
                    musicFail(msg + "\nDeschide setarile WiFi si alege " + espSsid() + " (parola " + espPass() + ").");
                }
            });
        }
    }

    private static String musicDisplayName(android.content.ContentResolver cr, android.net.Uri uri) {
        String name = uri.getLastPathSegment();
        try (android.database.Cursor c = cr.query(uri,
                new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String v = c.getString(0);
                if (v != null && !v.trim().isEmpty()) name = v;
            }
        } catch (Exception ignored) { }
        return name == null ? "music.mp3" : name;
    }

    private static byte[] musicReadAll(java.io.InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) {
            bo.write(b, 0, n);
            if (bo.size() > 200 * 1024 * 1024) throw new Exception("fisier prea mare (>200 MB)");
        }
        return bo.toByteArray();
    }

    private void runMusicUpload(Network net, java.util.List<UpItem> items) {
        try {
            int total = items.size();
            long doneBytes = 0;
            musicUi(2, "Conectat la ESP. Trimit " + total + " fisier(e) in /Music...", "Tinta: " + espBase() + "/api/upload?dir=Music", false);
            for (int i = 0; i < total; i++) {
                UpItem it = items.get(i);
                String name = it.name;
                byte[] data;
                try (java.io.InputStream in = getContentResolver().openInputStream(it.uri)) {
                    if (in == null) throw new Exception("nu pot citi " + name);
                    data = musicReadAll(in);
                }
                final int idx = i + 1;
                final int kb = data.length / 1024;
                musicUi((int) (5 + doneBytes * 5 / Math.max(1, total * 1024L)), "Fisier " + idx + "/" + total + ": " + name + " (" + kb + " KB)", "Trimit " + name + " (" + kb + " KB)...", false);
                String url = espBase() + "/api/upload?dir=Music&name=" + java.net.URLEncoder.encode(name, "UTF-8");
                final int[] lastPct = {-1};
                final long[] lastUi = {0};
                final long baseDone = doneBytes;
                final long totalApprox = total; // pentru text
                String resp = EspAp.post(net, url, data, "application/octet-stream", (sent, len) -> {
                    int pct = len <= 0 ? 100 : (int) ((long) sent * 100 / len);
                    long now = System.currentTimeMillis();
                    if (pct != lastPct[0] && (pct >= 100 || now - lastUi[0] >= 150 || pct - lastPct[0] >= 2)) {
                        lastPct[0] = pct;
                        lastUi[0] = now;
                        final int pp = pct;
                        ui.post(() -> {
                            if (upBar != null) upBar.setProgress(pp);
                            if (upPct != null) upPct.setText(pp + "%");
                            if (upStep != null) upStep.setText("Fisier " + idx + "/" + total + ": " + name + " - " + pp + "% (" + (sent / 1024) + " / " + kb + " KB)");
                        });
                    }
                });
                if (resp == null || !resp.contains("\"ok\":true")) throw new Exception("ESP a raspuns: " + resp);
                doneBytes += data.length;
                musicUi((int) (5 + doneBytes * 90 / Math.max(1, doneBytes)), "Scris: " + name, "OK " + name + " (" + kb + " KB)", false);
            }
            musicUi(100, "Gata! " + total + " fisier(e) scrise in /Music pe card.", "Poti selecta muzica din unitate (sursa USB).", false);
            musicFinish(false);
        } catch (Exception e) {
            String extra = EspAp.vpnActive(this) ? "\nEsti conectat la WiFi-ul " + espSsid() + "?" : "";
            musicFail(e + extra + "\n\nVerifica dongle-ul (ESP v0.36+ cu /api/upload) si WiFi-ul SMEG-MODEM.");
        }
    }

    @Override protected void onDestroy() {
        espRelease();
        super.onDestroy();
    }

    private String[] missingPermissions() {
        java.util.ArrayList<String> list = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
                list.add("android.permission.POST_NOTIFICATIONS");
            if (checkSelfPermission("android.permission.NEARBY_WIFI_DEVICES") != 0)
                list.add("android.permission.NEARBY_WIFI_DEVICES");
        }
        if (Build.VERSION.SDK_INT >= 31) {
            if (checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != 0)
                list.add("android.permission.BLUETOOTH_CONNECT");
            if (checkSelfPermission("android.permission.BLUETOOTH_SCAN") != 0)
                list.add("android.permission.BLUETOOTH_SCAN");
        }
        if (checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") != 0)
            list.add("android.permission.ACCESS_FINE_LOCATION");
        return list.toArray(new String[0]);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] grant) {
        super.onRequestPermissionsResult(code, perms, grant);
        String[] miss = missingPermissions();
        if (miss.length > 0) {
            new AlertDialog.Builder(this)
                    .setTitle("Permisiuni necesare")
                    .setMessage("Bridge are nevoie de: " + android.text.TextUtils.join(", ", miss)
                            + "\n\nActiveaza-le din setarile aplicatiei (Permisiuni -> Dispozitive din apropiere / "
                            + "Bluetooth / Locație / Notificari), apoi revino in Bridge.")
                    .setPositiveButton("Deschide setarile aplicatiei", (d, w) -> {
                        try {
                            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            i.setData(android.net.Uri.parse("package:" + getPackageName()));
                            startActivity(i);
                        } catch (Exception ignored) { }
                    })
                    .setNegativeButton("Inchide", null)
                    .show();
        } else {
            EspAp.ensureSuggestion(getApplicationContext());
            toast("Permisiuni acordate");
            refresh();
            ui.postDelayed(this::ensureNotificationAccessOnStart, 900);
        }
    }

    private boolean notificationAccessGranted() {
        try {
            String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
            if (flat != null && flat.contains(getPackageName())) return true;
        } catch (Exception ignored) { }
        return NotifService.isConnected();
    }

    /** La prima pornire / prima instalare: daca nu avem acces la notificari, deschide o singura data setarile. */
    private void ensureNotificationAccessOnStart() {
        if (isFinishing() || notificationAccessGranted()) return;
        boolean asked = false;
        try { asked = Bt.prefs(this).getBoolean("notif_access_asked", false); } catch (Exception ignored) { }
        if (asked) return;   // ulterior nu mai deranjam; statusul arata "Notificari: fara acces"
        try {
            Bt.prefs(this).edit().putBoolean("notif_access_asked", true).apply();
            toast("Activeaza SMEG Bridge in lista de acces la notificari");
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Exception e) {
            toast("Nu pot deschide setarile de notificari: " + e);
        }
    }

    // ---------------- Pagina unitate (telnet + stick) ----------------
    private void pageLogClear(String init) {
        ui.post(() -> { if (pageLog != null) pageLog.setText(init); });
    }

    private void pageLogAppend(String txt) {
        ui.post(() -> { if (pageLog != null) pageLog.setText(txt); });
    }

    private void showPageDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        String ip = PageDeploy.unitIp(this);
        String note = "Pagina unitate (doar stilul nou unit):\n"
                + "Unitate: " + (ip == null || ip.isEmpty() ? "(necunoscuta)" : ip)
                + "  |  Card ESP: 192.168.0.2:8080\n"
                + "Butonul principal: scrie our.html in cardul ESP (WiFi AP) si apoi copiaza /bd0/our.html in unitate\n"
                + "prin telnet (proxy WiFi ESP -> unitate) + backup automat + URL_PSA_portal.\n";
        pageLog = label(note, 11, TEXT, false);
        pageLog.setTypeface(Typeface.MONOSPACE);
        pageLog.setLineSpacing(0, 1.2f);
        pageLog.setBackground(bg(0xFF050D16, 10));
        pageLog.setPadding(dp(10), dp(10), dp(10), dp(10));
        pageLog.setTextIsSelectable(true);
        pageLog.setMinHeight(dp(190));
        box.addView(pageLog, lp(0, 10));

        box.addView(button("1. Cauta unitatea (telnet)", false, () -> {
            pageLogClear("Caut unitatea...\n");
            new Thread(() -> {
                StringBuilder lg = new StringBuilder();
                try { PageDeploy.checkUnit(getApplicationContext(), lg); }
                catch (Exception e) { lg.append("Eroare: ").append(e).append("\n"); }
                pageLogAppend(lg.toString());
            }, "page-check").start();
        }), lp(0, 8));

        box.addView(button("2. Scrie our.html in ESP + instaleaza in unitate (WiFi)", true, () -> {
            pageLogClear("Pregatesc pagina unit (stil unit)...\n");
            final String html = PageDeploy.localPage(getApplicationContext(), "192.168.0.2");
            if (html == null || html.length() < 1000) { toast("Pagina goala - nu scriu."); return; }
            EspAction start = net -> new Thread(() -> {
                StringBuilder lg = new StringBuilder();
                try {
                    pageLogAppend("Trimit our.html pe cardul ESP (" + html.length() + " B)...\n");
                    if (!PageDeploy.uploadPageToEsp(getApplicationContext(), net, html, lg)) {
                        pageLogAppend(lg.toString() + "\nEroare: nu am putut scrie pe card.\n");
                        return;
                    }
                    pageLogAppend(lg.toString() + "\nInstalez din card in unitate...\n");
                    int expectBytes = html.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                    PageDeploy.deployFromCard(getApplicationContext(), net, EspAp.host(getApplicationContext()), expectBytes, lg);
                    pageLogAppend(lg.toString());
                } catch (Exception e) {
                    pageLogAppend(lg.toString() + "\nEroare: " + e + "\n");
                } finally {
                    ui.post(() -> espRelease());
                }
            }, "page-card").start();
            if (EspAp.vpnActive(this) || !EspAp.autoAp(this)) {
                start.run(null);
            } else if (espNet != null) {
                start.run(espNet);
            } else {
                pageLogAppend(pageLog.getText() + "\nMa conectez la " + espSsid() + "... accepta dialogul Android.\n");
                espRelease();
                espCb = EspAp.request(this, new EspAp.Cb() {
                    @Override public void ok(Network net) {
                        espNet = net;
                        start.run(net);
                    }
                    @Override public void fail(String msg) {
                        espCb = null;
                        pageLogAppend(pageLog.getText() + "\nEroare retea ESP: " + msg + "\n");
                    }
                });
            }
        }), lp(0, 8));

        android.widget.Button wideBtn = button(PageDeploy.wideLabel(this), false, () -> { });
        wideBtn.setOnClickListener(v -> {
            PageDeploy.toggleWide(this);
            wideBtn.setText(PageDeploy.wideLabel(this));
            toast("Layout: " + PageDeploy.wideLabel(this).replace("Layout unit: ", ""));
        });
        box.addView(wideBtn, lp(0, 8));

        android.widget.Button proxyBtn = button(PageDeploy.proxyLabel(this), false, () -> { });
        proxyBtn.setOnClickListener(v -> pageProxyDialog(proxyBtn));
        box.addView(proxyBtn, lp(0, 8));
        box.addView(button("Aplica proxy pe unitate acum (URL_Proxy)", false, () -> {
            pageLogClear("Aplic proxy-ul pe unitate...\n");
            new Thread(() -> {
                StringBuilder lg = new StringBuilder();
                try {
                    lg.append("Aplic proxy-ul pe unitate...\n");
                    PageDeploy.applyProxy(getApplicationContext(), lg);
                } catch (Exception e) { lg.append("Eroare: ").append(e).append("\n"); }
                pageLogAppend(lg.toString());
            }, "page-proxy").start();
        }), lp(0, 8));

        box.addView(button("3. Revino la pagina originala (portal default)", false, () -> {
            pageLogClear("Revine la portalul original al unitatii...\n");
            new Thread(() -> {
                StringBuilder lg = new StringBuilder();
                try {
                    lg.append("Revine la portalul original al unitatii...\n");
                    PageDeploy.restoreOriginal(getApplicationContext(), lg);
                } catch (Exception e) { lg.append("Eroare: ").append(e).append("\n"); }
                pageLogAppend(lg.toString());
            }, "page-restore").start();
        }), lp(0, 8));

        box.addView(button("Consola telnet (comanda pe unitate)", false, this::pageTelnetDialog), lp(0, 8));
        box.addView(label("Nota: pagina se scrie direct pe cardul din dongle prin WiFi AP, apoi se copiaza din /bd0 in unitate prin proxy-ul telnet al ESP.", 11, MUTED, false), lp(0, 8));
        box.addView(button("Inchide", false, () -> { if (pageDlg != null) pageDlg.dismiss(); }), lp(0, 4));

        pageDlg = darkDialog("Pagina unitate", box);
        pageDlg.show();
    }

    private void pageIpDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(label("IP pentru pagina si API (var B='http://<ip>:8080')", 11, MUTED, false));
        EditText e = input("ex: 10.98.49.9 (PAN) sau 192.168.0.2 (ESP)");
        e.setText(PageDeploy.pageIp(this));
        box.addView(e, lp(0, 8));
        box.addView(label("Adresa de unde pagina cere API-ul si pagina. PAN = IP-ul telefonului (10.x); ESP = 192.168.0.2. "
                + "Gol = PAN daca exista, altfel 192.168.0.2. Fara ip.js: B se scrie direct la export.", 11, MUTED, false), lp(0, 10));
        Dialog[] holder = new Dialog[1];
        box.addView(button("ESP: 192.168.0.2", false, () -> e.setText("192.168.0.2")), lp(0, 8));
        String panNow = Net.panIp();
        if (panNow != null) box.addView(button("PAN: " + panNow, false, () -> e.setText(panNow)), lp(0, 8));
        box.addView(button("Salveaza", true, () -> {
            String ip = e.getText().toString().trim();
            Bt.prefs(this).edit().putString("page_ip", ip).apply();
            String cur = PageDeploy.pageIp(this);
            toast("IP pagina: " + cur);
            if (pageLog != null) {
                String old = pageLog.getText().toString();
                pageLog.setText(old + "\nIP pagina setat: " + cur + "\n");
            }
            if (holder[0] != null) holder[0].dismiss();
        }), lp(0, 8));
        box.addView(button("Anuleaza", false, () -> { if (holder[0] != null) holder[0].dismiss(); }), lp(0, 4));
        Dialog d = darkDialog("IP pagina unitate", box);
        holder[0] = d;
        d.show();
    }

    private void pageProxyDialog(android.widget.Button btn) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(label("Proxy internet unitate (up_config.internet.URL_Proxy)", 11, MUTED, false));
        box.addView(label("Gol = fara proxy: browserul cere direct pagina/API (recomandat pentru pagina servita de ESP/Bridge). "
                + "192.168.0.2:8080 = prin dongle (psakey). PAN = prin telefon. "
                + "Se scrie pe unitate la pasul 3, 3b sau cu butonul 'Aplica proxy acum'.", 11, MUTED, false), lp(0, 10));
        Dialog[] holder = new Dialog[1];
        Runnable refresh = () -> { if (btn != null) btn.setText(PageDeploy.proxyLabel(this)); };
        box.addView(button("Fara proxy (gol)", false, () -> {
            PageDeploy.setProxyMode(this, "none", null);
            refresh.run();
            toast("Proxy: fara (gol) - scriu pe unitate...");
            applyProxyNow();
            if (holder[0] != null) holder[0].dismiss();
        }), lp(0, 8));
        box.addView(button("ESP: 192.168.0.2:8080", false, () -> {
            PageDeploy.setProxyMode(this, "esp", null);
            refresh.run();
            toast("Proxy: 192.168.0.2:8080 - scriu pe unitate...");
            applyProxyNow();
            if (holder[0] != null) holder[0].dismiss();
        }), lp(0, 8));
        String panNow = Net.panIp();
        box.addView(button("PAN telefon: " + (panNow == null ? "(fara PAN)" : panNow + ":8080"), false, () -> {
            PageDeploy.setProxyMode(this, "pan", null);
            refresh.run();
            toast("Proxy: " + PageDeploy.proxyValue(this) + " - scriu pe unitate...");
            applyProxyNow();
            if (holder[0] != null) holder[0].dismiss();
        }), lp(0, 8));
        box.addView(label("Personalizat (IP:port sau gol):", 11, MUTED, false), lp(0, 10));
        EditText e = input("ex: 10.98.49.9:8080 sau gol");
        e.setText(Bt.prefs(this).getString("proxy_custom", ""));
        box.addView(e, lp(0, 8));
        box.addView(button("Salveaza personalizat", true, () -> {
            PageDeploy.setProxyMode(this, "custom", e.getText().toString());
            refresh.run();
            toast("Proxy: " + PageDeploy.proxyLabel(this) + " - scriu pe unitate...");
            applyProxyNow();
            if (holder[0] != null) holder[0].dismiss();
        }), lp(0, 8));
        box.addView(button("Citeste proxy de pe unitate", false, () -> {
            new Thread(() -> {
                String r;
                try { r = "Pe unitate: " + PageDeploy.readProxy(getApplicationContext()); }
                catch (Exception ex) { r = "Eroare citire: " + ex; }
                pageLogClear("Verific URL_Proxy pe unitate...\n" + r + "\n");
                final String tr = r;
                ui.post(() -> toast(tr));
            }, "page-proxy-read").start();
        }), lp(0, 8));
        box.addView(button("Anuleaza", false, () -> { if (holder[0] != null) holder[0].dismiss(); }), lp(0, 4));
        Dialog d = darkDialog("Proxy unitate", box);
        holder[0] = d;
        d.show();
    }

    private void applyProxyNow() {
        pageLogClear("Aplic proxy-ul pe unitate...\n");
        new Thread(() -> {
            StringBuilder lg = new StringBuilder();
            try {
                lg.append("Aplic proxy-ul pe unitate...\n");
                PageDeploy.applyProxy(getApplicationContext(), lg);
            } catch (Exception e) { lg.append("Eroare: ").append(e).append("\n"); }
            pageLogAppend(lg.toString());
        }, "page-proxy").start();
    }

    private void pageTelnetDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(label("Comanda vxWorks (telnet 23)", 11, MUTED, false));
        EditText e = input("ex: ll(\"/USER_DATA/internet_user\",1)");
        box.addView(e, lp(0, 10));
        Dialog[] holder = new Dialog[1];
        box.addView(button("Trimite", true, () -> {
            String cmd = e.getText().toString().trim();
            if (holder[0] != null) holder[0].dismiss();
            if (cmd.isEmpty()) return;
            pageLogClear("$ " + cmd + "\n...");
            new Thread(() -> {
                String r;
                try { r = PageDeploy.telnetCommand(getApplicationContext(), cmd); }
                catch (Exception ex) { r = "Eroare: " + ex; }
                pageLogAppend(r);
            }, "page-cmd").start();
        }), lp(0, 8));
        box.addView(button("Anuleaza", false, () -> { if (holder[0] != null) holder[0].dismiss(); }), lp(0, 4));
        Dialog d = darkDialog("Consola telnet", box);
        holder[0] = d;
        d.show();
    }

    void exportToStick(String name, String content) {
        if (content == null || content.length() < 1000) {
            toast("Pagina e goala (" + (content == null ? 0 : content.length()) + " B) - nu scriu pe stick.");
            return;
        }
        pendingName = name;
        pendingContent = content;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, REQ_TREE);
        } catch (Exception e) {
            toast("Nu pot deschide selectorul USB: " + e);
        }
    }

    private java.util.List<android.net.Uri> findChildrenLike(android.net.Uri tree, String treeId, String prefix) {
        java.util.List<android.net.Uri> out = new java.util.ArrayList<>();
        try {
            android.net.Uri children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId);
            try (android.database.Cursor c = getContentResolver().query(children,
                    new String[]{android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                    null, null, null)) {
                if (c != null) while (c.moveToNext()) {
                    String n = c.getString(1);
                    if (n != null && n.toLowerCase(java.util.Locale.US).startsWith(prefix)
                            && n.toLowerCase(java.util.Locale.US).contains("html"))
                        out.add(android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)));
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    private android.net.Uri findChild(android.net.Uri tree, String treeId, String name) {
        try {
            android.net.Uri children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId);
            try (android.database.Cursor c = getContentResolver().query(children,
                    new String[]{android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                    null, null, null)) {
                if (c != null) while (c.moveToNext()) {
                    String n = c.getString(1);
                    if (name.equals(n))
                        return android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0));
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_MAPZIP && res == RESULT_OK && data != null && data.getData() != null) {
            final android.net.Uri uri = data.getData();
            new AlertDialog.Builder(this)
                    .setTitle("Ce fel de ZIP?")
                    .setItems(new String[]{"Patch manual MAPFILES (-> /MAPFILES pe card)",
                            "Update oficial complet (-> radacina cardului)"},
                            (d, which) -> startMapUri(which == 0 ? "mapfiles" : "official", uri))
                    .setNegativeButton("Anuleaza", null).show();
            return;
        }
        if (req == REQ_MUSIC && res == RESULT_OK && data != null) {
            java.util.List<UpItem> items = new java.util.ArrayList<>();
            android.content.ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) {
                    android.net.Uri u = clip.getItemAt(i).getUri();
                    if (u == null) continue;
                    UpItem it = new UpItem();
                    it.uri = u;
                    it.name = musicDisplayName(getContentResolver(), u);
                    items.add(it);
                }
            } else if (data.getData() != null) {
                UpItem it = new UpItem();
                it.uri = data.getData();
                it.name = musicDisplayName(getContentResolver(), it.uri);
                items.add(it);
            }
            if (items.isEmpty()) { toast("Niciun fisier selectat."); return; }
            startMusicUpload(items);
            return;
        }
        if (req != REQ_TREE || res != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri tree = data.getData();
        if (!android.provider.DocumentsContract.isTreeUri(tree)) {
            toast("Alege folderul radacina al stick-ului (nu un fisier).");
            return;
        }
        try {
            int fl = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            getContentResolver().takePersistableUriPermission(tree, fl);
        } catch (Exception ignored) { }
        final String name = pendingName;
        final String content = pendingContent;
        if (name == null || content == null) return;
        new Thread(() -> {
            try {
                String treeId = android.provider.DocumentsContract.getTreeDocumentId(tree);
                android.net.Uri parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, treeId);
                for (android.net.Uri old : findChildrenLike(tree, treeId, "our")) {
                    try { android.provider.DocumentsContract.deleteDocument(getContentResolver(), old); }
                    catch (Exception ignored) { }
                }
                android.net.Uri doc;
                try {
                    doc = android.provider.DocumentsContract.createDocument(
                            getContentResolver(), parent, "text/html", name);
                } catch (Exception e) {
                    android.net.Uri again = findChild(tree, treeId, name);
                    if (again == null) throw e;
                    doc = again;
                }
                if (doc == null) throw new Exception("createDocument a returnat null");
                java.io.OutputStream os = getContentResolver().openOutputStream(doc, "w");
                if (os == null) throw new Exception("openOutputStream a returnat null");
                os.write(content.getBytes("UTF-8"));
                os.flush();
                os.close();
                long size = -1;
                try (android.database.Cursor c = getContentResolver().query(doc,
                        new String[]{android.provider.DocumentsContract.Document.COLUMN_SIZE}, null, null, null)) {
                    if (c != null && c.moveToFirst()) size = c.getLong(0);
                } catch (Exception ignored) { }
                final long sz = size;
                String old = pageLog == null ? "" : pageLog.getText().toString();
                pageLogAppend(old + "\nScris pe stick: " + name + " (" + sz + " B)\n"
                        + "Scoate stick-ul din telefon si baga-l in unitate, apoi pasul 3.\n");
                ui.post(() -> toast("Scris pe stick: " + name));
            } catch (Exception e) {
                String old = pageLog == null ? "" : pageLog.getText().toString();
                pageLogAppend(old + "\nEroare scriere stick: " + e + "\n");
                ui.post(() -> toast("Eroare stick: " + e));
            }
        }, "page-stick").start();
    }

    // ---------------- Harta 020: net -> ESP -> unitate ----------------
    private void showMapDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(label("Transfer harta 020 prin cardul ESP (WiFi AP).", 11, MUTED, false), lp(0, 4));

        box.addView(label("1. De pe net / telefon pe cardul ESP (~1.2 GB liberi)", 11, ACCENT, true), lp(0, 10));
        EditText eUrl = input(MAP_PATCH_URL);
        String lastUrl = Bt.prefs(this).getString("map_last_url", "");
        if (lastUrl.isEmpty()) lastUrl = MAP_PATCH_URL;
        eUrl.setText(lastUrl);
        box.addView(eUrl, lp(0, 4));
        box.addView(button("Pune URL GitHub: patch MAPFILES", false, () -> eUrl.setText(MAP_PATCH_URL)), lp(0, 3));
        box.addView(button("Pune URL GitHub: update oficial", false, () -> eUrl.setText(MAP_UPDATE_URL)), lp(0, 3));
        box.addView(label("Patch manual = MAPFILES_020_v12.zip -> /MAPFILES pe card.\n"
                + "Update oficial = ZIP complet -> radacina cardului (DATA/, MAPPE/, UPG/...).\n"
                + "Implicit: link GitHub (nu mai e nevoie de server pe PC).",
                10, MUTED, false), lp(0, 4));
        box.addView(button("Descarca de pe net -> ESP (patch manual /MAPFILES)", true, () -> {
            String u = eUrl.getText().toString().trim();
            if (u.isEmpty()) { toast("Pune URL-ul fisierului ZIP."); return; }
            Bt.prefs(this).edit().putString("map_last_url", u).apply();
            if (mapMenuDlg != null) mapMenuDlg.dismiss();
            startMapUrl("mapfiles", u);
        }), lp(0, 4));
        box.addView(button("Descarca de pe net -> ESP (update oficial in radacina)", false, () -> {
            String u = eUrl.getText().toString().trim();
            if (u.isEmpty()) { toast("Pune URL-ul fisierului ZIP."); return; }
            Bt.prefs(this).edit().putString("map_last_url", u).apply();
            if (mapMenuDlg != null) mapMenuDlg.dismiss();
            startMapUrl("official", u);
        }), lp(0, 4));
        box.addView(button("Alege ZIP din telefon -> ESP...", false, () -> {
            if (mapMenuDlg != null) mapMenuDlg.dismiss();
            pickMapZip();
        }), lp(0, 4));

        box.addView(label("2. Salveaza harta veche de pe unitate pe cardul ESP", 11, ACCENT, true), lp(0, 10));
        box.addView(button("Backup harta veche (unitate -> ESP)", true, () -> {
            if (mapMenuDlg != null) mapMenuDlg.dismiss();
            startMapBackup();
        }), lp(0, 4));

        box.addView(label("3. Copiaza din ESP in unitate (/sdhc:0/MAPPE/020)", 11, ACCENT, true), lp(0, 10));
        box.addView(button("Copiaza /bd0/MAPFILES in unitate (test rapid)", true, () -> {
            if (mapMenuDlg != null) mapMenuDlg.dismiss();
            confirmMapCopy();
        }), lp(0, 4));
        box.addView(button("Restaureaza un backup din ESP...", false, () -> {
            if (mapMenuDlg != null) mapMenuDlg.dismiss();
            pickMapRestore();
        }), lp(0, 4));
        box.addView(button("Reboot unitate (dupa copiere)", false, () -> {
            if (mapMenuDlg != null) mapMenuDlg.dismiss();
            confirmMapReboot();
        }), lp(0, 4));

        TextView note = label("Backup-ul este obligatoriu inainte de copiere. Dupa copiere fa reboot unitatii. "
                + "Daca backup-ul nu incape pe card, elibereaza spatiu (ex. sterge muzica).", 10, MUTED, false);
        note.setLineSpacing(0, 1.2f);
        box.addView(note, lp(0, 10));
        box.addView(button("Inchide", false, () -> { if (mapMenuDlg != null) mapMenuDlg.dismiss(); }), lp(0, 4));
        mapMenuDlg = darkDialog("Harta 020 (ESP)", box);
        mapMenuDlg.show();
    }

    private void mapUi(int pct, String step, String logAdd, boolean fail) {
        ui.post(() -> {
            if (mapBar != null) {
                if (pct < 0) {
                    mapBar.setIndeterminate(true);
                } else {
                    mapBar.setIndeterminate(false);
                    mapBar.setProgress(Math.max(0, Math.min(100, pct)));
                }
                mapBar.setProgressTintList(android.content.res.ColorStateList.valueOf(
                        fail ? 0xFFFF6B6B : (pct >= 100 ? 0xFF37D67A : 0xFF38BDF8)));
            }
            if (mapPct != null) {
                mapPct.setText(pct < 0 ? "..." : (fail ? "!" : pct + "%"));
                mapPct.setTextColor(fail ? 0xFFFF8A8A : (pct >= 100 ? 0xFF37D67A : 0xFFE8F2FB));
            }
            if (step != null && mapStep != null) mapStep.setText(step);
            if (logAdd != null && mapLog != null) {
                CharSequence cur = mapLog.getText();
                String s = (cur == null ? "" : cur.toString()) + logAdd + "\n";
                if (s.length() > 30000) s = s.substring(s.length() - 30000);
                mapLog.setText(s);
            }
        });
    }

    private void openMapProgress(String title) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        mapStep = label("Pregatesc...", 14, TEXT, true);
        box.addView(mapStep, lp(0, 10));
        mapBar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        mapBar.setIndeterminate(true);
        box.addView(mapBar, new LinearLayout.LayoutParams(-1, dp(12)));
        mapPct = label("...", 26, TEXT, true);
        mapPct.setGravity(Gravity.CENTER);
        box.addView(mapPct, lp(6, 8));
        mapLog = label("", 11, TEXT, false);
        mapLog.setTypeface(Typeface.MONOSPACE);
        mapLog.setTextIsSelectable(true);
        mapLog.setBackground(bg(0xFF050D16, 10));
        mapLog.setPadding(dp(10), dp(8), dp(10), dp(8));
        mapLog.setLineSpacing(0, 1.2f);
        mapLog.setMinHeight(dp(100));
        box.addView(mapLog, lp(0, 10));
        mapCloseBtn = button("Inchide", false, () -> { if (mapDlg != null) mapDlg.dismiss(); });
        mapCloseBtn.setEnabled(false);
        mapCloseBtn.setAlpha(0.4f);
        box.addView(mapCloseBtn, lp(0, 4));
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        mapDlg = darkDialog(title, box);
        mapDlg.setCancelable(false);
        mapDlg.setOnDismissListener(d -> {
            mapBar = null; mapPct = null; mapStep = null; mapLog = null; mapCloseBtn = null; mapDlg = null;
            mapRunning = false;
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            espRelease();
        });
        mapDlg.show();
        mapRunning = true;
    }

    private void mapFinish(boolean fail) {
        mapRunning = false;
        ui.post(() -> {
            if (mapDlg != null) mapDlg.setCancelable(true);
            if (mapCloseBtn != null) { mapCloseBtn.setEnabled(true); mapCloseBtn.setAlpha(1f); }
        });
    }

    private void mapFail(String msg) {
        mapUi(-1, "Eroare", "Eroare: " + msg, true);
        mapFinish(true);
    }

    private interface MapNetAction { void run(Network net); }

    private void mapWithNet(MapNetAction act) {
        if (EspAp.vpnActive(this) || !EspAp.autoAp(this)) { act.run(null); return; }
        if (espNet != null) { act.run(espNet); return; }
        mapUi(-1, "Ma conectez la " + espSsid() + "...", "Accepta dialogul Android de conectare la " + espSsid(), false);
        espCb = EspAp.request(this, new EspAp.Cb() {
            @Override public void ok(Network net) { espNet = net; act.run(net); }
            @Override public void fail(String msg) {
                espCb = null;
                mapFail(msg + "\nDeschide setarile WiFi si alege " + espSsid() + " (parola " + espPass() + ").");
            }
        });
    }

    private void startMapUrl(String mode, String url) {
        openMapProgress("Harta 020: descarcare");
        new Thread(() -> {
            try {
                java.io.File dst = new java.io.File(getCacheDir(), "map_src.zip");
                final long[] lastUi = {0};
                MapDeploy.downloadUrl(url, dst, (done, total) -> {
                    long now = System.currentTimeMillis();
                    if (now - lastUi[0] < 200 && (total <= 0 || done != total)) return;
                    lastUi[0] = now;
                    int pct = total > 0 ? (int) (done * 30 / total) : -1;
                    mapUi(pct, "Descarc de pe net: " + (done / 1048576) + " / "
                            + (total > 0 ? (total / 1048576) + " MB" : "? MB"), null, false);
                });
                mapUi(30, "Descarcare gata (" + (dst.length() / 1048576) + " MB). Conectez la ESP...",
                        "Fisier: " + dst.length() + " B (mod " + mode + ")", false);
                runOnUiThread(() -> mapWithNet(net ->
                        new Thread(() -> runMapUpload(net, dst, mode, true)).start()));
            } catch (Exception e) {
                mapFail("Descarcare: " + e);
            }
        }, "map-dl").start();
    }

    private void pickMapZip() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try { startActivityForResult(i, REQ_MAPZIP); }
        catch (Exception e) { toast("Nu pot deschide selectorul: " + e); }
    }

    private void startMapUri(String mode, android.net.Uri uri) {
        openMapProgress("Harta 020: copiez ZIP in cache");
        new Thread(() -> {
            try {
                java.io.File dst = new java.io.File(getCacheDir(), "map_src.zip");
                final long[] lastUi = {0};
                MapDeploy.copyUri(this, uri, dst, (done, total) -> {
                    long now = System.currentTimeMillis();
                    if (now - lastUi[0] < 200 && (total <= 0 || done != total)) return;
                    lastUi[0] = now;
                    int pct = total > 0 ? (int) (done * 30 / total) : -1;
                    mapUi(pct, "Copiez fisierul: " + (done / 1048576) + " MB", null, false);
                });
                mapUi(30, "Fisier pregatit (" + (dst.length() / 1048576) + " MB). Conectez la ESP...",
                        "ZIP local: " + dst.length() + " B (mod " + mode + ")", false);
                runOnUiThread(() -> mapWithNet(net ->
                        new Thread(() -> runMapUpload(net, dst, mode, true)).start()));
            } catch (Exception e) {
                mapFail("Copiere fisier: " + e);
            }
        }, "map-cp").start();
    }

    private void runMapUpload(Network net, java.io.File file, String mode, boolean mapped) {
        int base = mapped ? 30 : 0;
        int span = 100 - base;
        try {
            MapDeploy.uploadZip(net, this, file, mode, (pct, step, logAdd, fail) -> {
                int mp = pct < 0 ? -1 : base + pct * span / 100;
                mapUi(mp, step, logAdd, fail);
            });
            mapUi(100, "Gata! Fisierele sunt pe cardul ESP (" + mode + ")", null, false);
            mapFinish(false);
        } catch (Exception e) {
            mapFail("Transfer ESP: " + e);
        }
    }

    private void startMapBackup() {
        openMapProgress("Harta 020: backup");
        mapWithNet(net -> new Thread(() -> {
            try {
                MapDeploy.backupMap(this, net, (p, s, lg, f) -> mapUi(p, s, lg, f));
                mapFinish(false);
            } catch (Exception e) { mapFail("Backup: " + e); }
        }, "map-bkp").start());
    }

    private void confirmMapCopy() {
        new AlertDialog.Builder(this)
                .setTitle("Copiaza harta noua in unitate?")
                .setMessage("Copiaza /bd0/MAPFILES peste /sdhc:0/MAPPE/020.\n\n"
                        + "Ai facut backup-ul hartii vechi pe cardul ESP? "
                        + "Daca nu, anuleaza si ruleaza intai Backup.")
                .setPositiveButton("Copiaza", (d, w) -> startMapCopy())
                .setNegativeButton("Anuleaza", null).show();
    }

    private void startMapCopy() {
        openMapProgress("Harta 020: copiere in unitate");
        mapWithNet(net -> new Thread(() -> {
            try {
                MapDeploy.copyMapFilesToUnit(this, net, (p, s, lg, f) -> mapUi(p, s, lg, f));
                mapFinish(false);
            } catch (Exception e) { mapFail("Copiere: " + e); }
        }, "map-copy2").start());
    }

    private void pickMapRestore() {
        openMapProgress("Harta 020: caut backupuri");
        mapWithNet(net -> new Thread(() -> {
            try {
                java.util.List<String> list = MapDeploy.listBackups(this, net);
                ui.post(() -> {
                    if (mapDlg != null) { mapDlg.setCancelable(true); mapDlg.dismiss(); }
                    if (list.isEmpty()) { toast("Nu am gasit backupuri in /bd0/MAPBACKUP"); return; }
                    new AlertDialog.Builder(this).setTitle("Alege backupul de restaurat")
                            .setItems(list.toArray(new String[0]), (d, which) -> startMapRestore(list.get(which)))
                            .setNegativeButton("Anuleaza", null).show();
                });
            } catch (Exception e) { mapFail("Lista backupuri: " + e); }
        }, "map-lsb").start());
    }

    private void startMapRestore(String name) {
        openMapProgress("Harta 020: restaurez " + name);
        mapWithNet(net -> new Thread(() -> {
            try {
                MapDeploy.restoreBackup(this, net, name, (p, s, lg, f) -> mapUi(p, s, lg, f));
                mapFinish(false);
            } catch (Exception e) { mapFail("Restaurare: " + e); }
        }, "map-rst").start());
    }

    private void confirmMapReboot() {
        new AlertDialog.Builder(this).setTitle("Reboot unitate")
                .setMessage("Trimite reboot() unitatii? Conexiunea se va inchide, unitatea reporneste.")
                .setPositiveButton("Reboot", (d, w) -> {
                    openMapProgress("Harta 020: reboot");
                    mapWithNet(net -> new Thread(() -> {
                        try {
                            MapDeploy.rebootUnit(this, net, (p, s, lg, f) -> mapUi(p, s, lg, f));
                            mapFinish(false);
                        } catch (Exception e) { mapFail("Reboot: " + e); }
                    }, "map-reboot").start());
                })
                .setNegativeButton("Anuleaza", null).show();
    }

    private void refresh() {
        if (pill == null) return;
        boolean run = PortalServer.isRunning();
        pill.setText(run ? "PORNIT" : "oprit");
        pill.setBackground(bg(run ? 0xFF0F3B2A : 0xFF3B1518, 10));
        pill.setTextColor(run ? OK : 0xFFFF8A8A);
        toggle.setText(run ? "Opreste bridge" : "Porneste bridge");

        String tn = Bt.targetName(this), tm = Bt.targetMac(this);
        statusText.setText("Server: " + PortalServer.url()
                + "\nNotificari: " + (NotifService.isConnected() ? "active" : "fara acces")
                + "\n" + PortalServer.fwStatusText()
                + "\n" + EspBle.statusLine());
        btText.setText("Bluetooth: " + (btGranted() ? "" : "[permisiune lipsa] ")
                + (tm.isEmpty() ? "nesetat (auto dupa nume)" : tn + " - " + tm)
                + " - auto: " + (Bt.autoStart(this) ? "da" : "nu"));
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, 800);
    }

    @Override protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
    }
}
