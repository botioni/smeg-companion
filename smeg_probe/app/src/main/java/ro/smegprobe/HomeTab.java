package ro.smegprobe;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Tab Acasa: conectare automata la unitate + rezumat prietenos. */
final class HomeTab {
    private final MainActivity app;
    private ScrollView root;
    private LinearLayout box, summaryRows, infoRows;
    private TextView statusTitle, statusSub, unitValue, panValue, btValue;
    private ProgressBar progress;
    private TextView progressText, scanButton, connectButton;
    private boolean scanning;
    private boolean autoConnect;
    private int foundCount;
    private Net.Host bestHost;
    private int panRetries;

    HomeTab(MainActivity a) { app = a; }

    View view() {
        if (root != null) return root;
        root = new ScrollView(app);
        root.setFillViewport(true);
        box = Ui.box(app, true);
        Ui.pad(box, app, 14, 16, 14, 28);
        root.addView(box);

        LinearLayout hero = Ui.card(app);
        statusTitle = Ui.text(app, "Se cauta unitatea...", 22, Ui.TEXT, true);
        hero.addView(statusTitle);
        statusSub = Ui.text(app, "Porneste tethering-ul Bluetooth pe telefon.", 12.5f, Ui.MUTED, false);
        Ui.pad(statusSub, app, 0, 2, 0, 10);
        hero.addView(statusSub);

        unitValue = value(hero, "Unitate SMEG");
        panValue = value(hero, "Telefon (PAN)");
        btValue = value(hero, "Bluetooth telefon");

        progress = new ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        if (Build.VERSION.SDK_INT >= 21)
            progress.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, Ui.dp(app, 7));
        plp.setMargins(0, Ui.dp(app, 10), 0, Ui.dp(app, 5));
        progress.setLayoutParams(plp);
        hero.addView(progress);

        progressText = Ui.text(app, "", 11.5f, Ui.MUTED, false);
        hero.addView(progressText);

        scanButton = Ui.buttonSoft(app, "Cauta din nou", () -> startScan(false));
        TextView tether = Ui.buttonSoft(app, "Setari tethering", () -> app.openTetherSettings());
        LinearLayout hb = Ui.row(app);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, -2, 1);
        slp.setMargins(0, Ui.dp(app, 10), Ui.dp(app, 4), 0);
        scanButton.setLayoutParams(slp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
        tlp.setMargins(Ui.dp(app, 4), Ui.dp(app, 10), 0, 0);
        tether.setLayoutParams(tlp);
        hb.addView(scanButton);
        hb.addView(tether);
        hero.addView(hb);

        connectButton = Ui.button(app, "Conecteaza-te", this::toggleConnection);
        LinearLayout.LayoutParams cbp = new LinearLayout.LayoutParams(-1, -2);
        cbp.setMargins(0, Ui.dp(app, 8), 0, 0);
        connectButton.setLayoutParams(cbp);
        hero.addView(connectButton);
        box.addView(hero);

        LinearLayout sum = Ui.card(app);
        sum.addView(Ui.title(app, "Rezumat unitate"));
        summaryRows = Ui.box(app, true);
        sum.addView(summaryRows);
        TextView open = Ui.buttonSoft(app, "Deschide toate setarile", () -> app.selectTab(1));
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-1, -2);
        olp.setMargins(0, Ui.dp(app, 8), 0, 0);
        open.setLayoutParams(olp);
        sum.addView(open);
        box.addView(sum);

        LinearLayout info = Ui.card(app);
        info.addView(Ui.title(app, "Despre unitate"));
        infoRows = Ui.box(app, true);
        info.addView(infoRows);
        TextView openInfo = Ui.buttonSoft(app, "Vezi info & versiuni", () -> app.selectTab(2));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
        ilp.setMargins(0, Ui.dp(app, 8), 0, 0);
        openInfo.setLayoutParams(ilp);
        info.addView(openInfo);
        box.addView(info);

        LinearLayout note = Ui.card(app);
        note.addView(Ui.text(app, "Datele se citesc din bazele salvate de pe unitate.", 13, Ui.TEXT, true));
        note.addView(Ui.subtitle(app, "Conectarea se face automat prin PAN, fara setari suplimentare. "
                + "Setarile si versiunile sunt citite din snapshot; pentru date live foloseste tab-ul Avansat. "
                + "Jurnalul tehnic se salveaza in fisier."));
        box.addView(note);

        refresh();
        return root;
    }

    private TextView value(LinearLayout card, String label) {
        LinearLayout r = Ui.row(app);
        TextView k = Ui.text(app, label, 13, Ui.TEXT, false);
        r.addView(k, new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = Ui.text(app, "—", 13, Ui.MUTED, true);
        v.setGravity(Gravity.END);
        r.addView(v);
        Ui.pad(r, app, 0, 5, 0, 5);
        card.addView(r);
        return v;
    }

    boolean isScanning() { return scanning; }

    void refresh() {
        if (statusTitle == null) return;
        if (app.unit.isConnected()) {
            statusTitle.setText("Conectat");
            statusTitle.setTextColor(Ui.OK);
            statusSub.setText("Unitatea raspunde. Datele pot fi actualizate.");
        } else if (scanning) {
            statusTitle.setText("Caut unitatea...");
            statusTitle.setTextColor(Ui.ACCENT);
            statusSub.setText("Verific reteaua PAN. Dureaza cateva secunde.");
        } else if (app.isConnecting()) {
            statusTitle.setText("Unitate gasita");
            statusTitle.setTextColor(Ui.WARN);
            statusSub.setText("Incerc conectarea la " + app.unitIp + " ...");
        } else {
            statusTitle.setText("Neconectat");
            statusTitle.setTextColor(Ui.MUTED);
            statusSub.setText("Porneste tethering-ul Bluetooth pe telefon, apoi cauta din nou.");
        }
        if (connectButton != null) {
            if (app.unit.isConnected()) connectButton.setText("Deconecteaza");
            else if (app.unitIp != null && !app.unitIp.isEmpty()) connectButton.setText("Conecteaza-te la " + app.unitIp);
            else connectButton.setText("Cauta unitatea");
        }
        set(unitValue, app.unitIp == null || app.unitIp.isEmpty() ? "—" : app.unitIp, app.unit.isConnected());
        String pan = Net.panIp();
        set(panValue, pan == null ? "fara bt-pan" : pan, pan != null);
        boolean bt = false, perm = true;
        try {
            if (Build.VERSION.SDK_INT >= 31
                    && app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                perm = false;
            } else {
                BluetoothManager bm = (BluetoothManager) app.getSystemService(Context.BLUETOOTH_SERVICE);
                BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
                bt = ad != null && ad.isEnabled();
            }
        } catch (Exception ignored) { perm = false; }
        set(btValue, !perm ? "fara permisiune" : (bt ? "pornit" : "oprit"), bt);
        refreshSummary();
        refreshInfo();
    }

    private void set(TextView v, String s, boolean good) {
        v.setText(s);
        v.setTextColor(good ? Ui.OK : Ui.MUTED);
    }

    private void refreshSummary() {
        if (summaryRows == null) return;
        summaryRows.removeAllViews();
        if (app.snap == null) {
            summaryRows.addView(Ui.subtitle(app, "Se incarca setarile..."));
            return;
        }
        String[][] keys = {
                {"internet", "Web_active", "Internet / browser"},
                {"internet", "PSA_portal_active", "Portal PSA"},
                {"internet", "Smartapps", "Aplicatii Smart"},
                {"BT_data", "m_activation", "Bluetooth"},
                {"AAS", "AAS_Rear_Present", "Camera spate"},
                {"map", "DRM", "Harta activata"},
        };
        for (String[] k : keys) {
            Db.Setting s = app.snap.find(k[0], k[1]);
            if (s == null) continue;
            boolean on = s.boolValue ? s.on : isNonZero(s.value);
            summaryRows.addView(summaryRow(k[2], on));
        }
    }

    private static boolean isNonZero(String v) {
        try { return Integer.parseInt(v.trim()) != 0; } catch (Exception e) { return false; }
    }

    private View summaryRow(String label, boolean on) {
        LinearLayout r = Ui.row(app);
        r.addView(Ui.text(app, label, 13, Ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(Ui.chip(app, on ? "Pornit" : "Oprit", on ? Ui.OK : Ui.OFF,
                on ? Ui.OK_SOFT : Ui.OFF_SOFT));
        Ui.pad(r, app, 0, 5, 0, 5);
        return r;
    }

    private void refreshInfo() {
        if (infoRows == null) return;
        infoRows.removeAllViews();
        if (app.snap == null) {
            infoRows.addView(Ui.subtitle(app, "Se incarca versiunile..."));
            return;
        }
        String fw = version("TB_SW");
        String bsp = version("BR");
        String cd = version("CD");
        Db.Setting vin = app.snap.find("supervisor", "VIN");
        infoRows.addView(infoRow("Firmware", fw));
        infoRows.addView(infoRow("BSP", bsp));
        infoRows.addView(infoRow("CD raportat", cd));
        infoRows.addView(infoRow("VIN", vin == null ? "—" : vin.value));
    }

    private String version(String name) {
        if (app.snap == null) return "—";
        for (Db.Version v : app.snap.versions)
            if (v.name.equals(name)) return v.version.isEmpty() ? "—" : v.version;
        return "—";
    }

    private View infoRow(String label, String val) {
        LinearLayout r = Ui.row(app);
        r.addView(Ui.text(app, label, 13, Ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = Ui.text(app, val, 12.5f, Ui.MUTED, true);
        v.setGravity(Gravity.END);
        r.addView(v);
        Ui.pad(r, app, 0, 4, 0, 4);
        return r;
    }

    // ---------- cautare / conectare automata ----------

    void startScan(boolean auto) {
        if (scanning) return;
        if (auto && Net.panIp() == null) {
            if (panRetries < 12) {
                panRetries++;
                statusTitle.setText("Astept tetheringul...");
                statusTitle.setTextColor(Ui.WARN);
                statusSub.setText("Porneste tethering-ul Bluetooth pe telefon. Reincerc...");
                progressText.setText("Astept interfata bt-pan (" + panRetries + "/12)...");
                app.refreshStatus();
                app.ui.postDelayed(() -> startScan(true), 2000);
            } else {
                panRetries = 0;
                statusTitle.setText("Tethering oprit");
                statusTitle.setTextColor(Ui.WARN);
                statusSub.setText("Porneste tethering-ul Bluetooth pe telefon, apoi cauta din nou.");
                progressText.setText("Nu am gasit bt-pan. Nu scanez WLAN-ul.");
                app.refreshStatus();
            }
            return;
        }
        panRetries = 0;
        scanning = true;
        autoConnect = auto;
        foundCount = 0;
        bestHost = null;
        String pan = Net.panIp();
        app.log("[scan] pornesc; bt-pan=" + (pan == null ? "absent" : pan));
        progress.setProgress(0);
        progressText.setText("Verific telefonul si reteaua PAN...");
        scanButton.setAlpha(0.6f);
        app.refreshStatus();
        refresh();

        app.pool.execute(() -> {
            final String neighbor = Net.neighbor();
            if (neighbor != null) {
                app.ui.post(() -> {
                    app.setUnitIp(neighbor, "gasit automat in reteaua PAN");
                    progressText.setText("Unitate gasita: " + neighbor + ". Ma conectez...");
                    if (autoConnect && !app.unit.isConnected()) app.connectUnit(null);
                });
            }
            Net.scan(app.pool, new Net.Callback() {
                @Override public void progress(int done, int total, String note) {
                    app.ui.post(() -> {
                        progress.setProgress(total <= 0 ? 0 : done * 100 / total);
                        progressText.setText("Caut unitatea · " + done + " / " + total);
                    });
                }

                @Override public void host(Net.Host h) {
                    foundCount++;
                    app.log("[scan] gasit " + h.ip + " porturi " + h.ports);
                    if (bestHost == null || score(h) < score(bestHost)) bestHost = h;
                }

                @Override public void done(List<Net.Host> hosts) {
                    app.ui.post(() -> finishScan(neighbor));
                }
            });
        });
    }

    private void toggleConnection() {
        if (app.unit.isConnected()) {
            app.disconnectUnit();
            refresh();
        } else if (app.unitIp != null && !app.unitIp.isEmpty()) {
            app.connectUnit(null);
            refresh();
        } else {
            startScan(false);
        }
    }

    private static int score(Net.Host h) {
        if (h.ports.contains(23)) return 0;
        if (h.ports.contains(3333)) return 1;
        if (h.ports.contains(20000)) return 2;
        return 3;
    }

    private void finishScan(String neighbor) {
        scanning = false;
        app.refreshStatus();
        scanButton.setAlpha(1f);
        progress.setProgress(100);

        Net.Host best = null;
        if (bestHost != null && isUnitHost(bestHost)) best = bestHost;
        if (best == null && neighbor != null) {
            best = new Net.Host();
            best.ip = neighbor;
        }
        if (best == null) {
            progressText.setText("Gata · " + foundCount + " gazde, dar niciuna cu port 23/3333/20000. "
                    + "Nu salvez un IP care nu raspunde pe telnet.");
            app.toast("Unitatea nu a fost gasita.");
            refresh();
            return;
        }
        StringBuilder ports = new StringBuilder();
        for (int p : best.ports) { if (ports.length() > 0) ports.append(", "); ports.append(p); }
        app.setUnitIp(best.ip, ports.length() == 0 ? "unitate" : "porturi " + ports);
        progressText.setText("Unitate: " + best.ip + (ports.length() == 0 ? "" : " · porturi " + ports));
        if (autoConnect) app.connectUnit(null);
        refresh();
    }

    private static boolean isUnitHost(Net.Host h) {
        return h.ports.contains(23) || h.ports.contains(3333) || h.ports.contains(20000);
    }
}
