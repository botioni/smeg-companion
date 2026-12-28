package ro.smegprobe;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** SMEG+ Tool: conexiune, setari, info, porturi si jurnal pentru unitatea Peugeot SMEG+. */
public class MainActivity extends Activity {
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newFixedThreadPool(64);
    final Unit unit = new Unit();
    final List<TextView> tabButtons = new ArrayList<>();

    Db db;
    Db.Snap snap;
    String unitIp;
    SharedPreferences prefs;

    private FrameLayout content;
    private TextView statusPill;
    private int currentTab;
    private File logPath;
    private FileOutputStream logFile;

    HomeTab home;
    SettingsTab settingsTab;
    InfoTab infoTab;
    AdvancedTab advanced;
    private boolean autoStarted;
    private int autoTries;
    private volatile boolean connecting;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(0xFF0C3B63);
        prefs = getSharedPreferences("smeg", MODE_PRIVATE);
        Net.init(this);
        ui.postDelayed(() -> handleShareIntent(getIntent()), 300);
        unitIp = prefs.getString("unit_ip", null);
        db = new Db(this);

        unit.setListener(new Unit.Listener() {
            @Override public void line(String s) { log(s); }
            @Override public void state(boolean connected, String message) {
                ui.post(() -> {
                    connecting = false;
                    log("[" + message + "]");
                    refreshStatus();
                    if (home != null) home.refresh();
                    if (advanced != null) advanced.refresh();
                    if (connected && infoTab != null) infoTab.onConnected();
                });
            }
        });

        buildShell();
        openLog();
        log("SMEG+ Companion pornit. Jurnal: " + logPath);
        log("Pasul 1: porneste tethering Bluetooth pe telefon. Pasul 2: cauta unitatea.");

        loadSnapshot();
        selectTab(0);

        if (Build.VERSION.SDK_INT >= 31
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        unit.disconnect();
        PortalServer.stop();
        pool.shutdownNow();
        try { if (logFile != null) logFile.close(); } catch (Exception ignored) { }
    }

    @Override protected void onResume() {
        super.onResume();
        refreshStatus();
        if (home != null) home.refresh();
        if (advanced != null) advanced.refresh();
        // Fara cautare/conectare automata: doar la apasarea butoanelor.
    }

    private void autoDiscover() {
        if (unit.isConnected()) return;
        final String pan = Net.panIp();
        String saved = unitIp;
        if (saved != null && !saved.isEmpty() && pan != null && !sameSubnet(saved, pan)) {
            log("[auto] IP salvat " + saved + " nu e in subreteaua PAN " + pan + "; il sterg.");
            clearUnitIp();
            saved = null;
        }
        if (pan == null) {
            if (autoTries < 15) {
                autoTries++;
                log("[auto] astept tetheringul (" + autoTries + "/15)...");
                ui.postDelayed(this::autoDiscover, 2000);
            } else {
                autoTries = 0;
                log("[auto] fara bt-pan; pornesc scanarea cand revine tetheringul.");
                if (home != null) home.startScan(true);
            }
            return;
        }
        if (saved == null || saved.isEmpty()) {
            log("[auto] fara IP salvat; caut unitatea in reteaua PAN.");
            if (home != null) home.startScan(true);
            return;
        }
        final String target = saved;
        connecting = true;
        refreshStatus();
        pool.execute(() -> {
            for (int i = 1; i <= 3 && !unit.isConnected(); i++) {
                try {
                    log("[auto] conectez direct " + target + ":23 (incercarea " + i + ")");
                    unit.connect(target, 23, 2500);
                    if (isSmegPeer()) return;
                    log("[auto] " + target + " nu e SMEG (alt dispozitiv). Il sterg si scanez.");
                    unit.disconnect();
                    ui.post(() -> {
                        clearUnitIp();
                        connecting = false;
                        refreshStatus();
                        if (home != null) home.startScan(true);
                    });
                    return;
                } catch (Exception e) {
                    log("[auto] " + target + " nu raspunde: " + e.getMessage());
                    try { Thread.sleep(1500); } catch (InterruptedException ignored) { }
                }
            }
            ui.post(() -> {
                connecting = false;
                refreshStatus();
                if (Net.panIp() == null && autoTries < 15) {
                    autoTries++;
                    log("[auto] astept tetheringul (" + autoTries + "/15)...");
                    ui.postDelayed(this::autoDiscover, 3000);
                } else {
                    autoTries = 0;
                    log("[auto] caut unitatea in reteaua PAN.");
                    if (home != null) home.startScan(true);
                }
            });
        });
    }

    /** Confirma ca peer-ul e SMEG (vxWorks), nu alt dispozitiv cu telnet. */
    private boolean isSmegPeer() {
        for (int i = 0; i < 3; i++) {
            try { Thread.sleep(400); } catch (InterruptedException ignored) { }
            try {
                String v = unit.request("version", 2500);
                if (v != null && v.toLowerCase(java.util.Locale.US).contains("vxworks"))
                    return true;
            } catch (Exception ignored) { }
        }
        return false;
    }

    private void clearUnitIp() {
        unitIp = null;
        prefs.edit().remove("unit_ip").apply();
        if (home != null) home.refresh();
    }

    private static boolean sameSubnet(String a, String b) {
        int ia = a.lastIndexOf('.');
        int ib = b.lastIndexOf('.');
        return ia > 0 && ib > 0 && a.substring(0, ia).equals(b.substring(0, ib));
    }

    // ---------- shell ----------

    private void buildShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(0xFF0C3B63);
        Ui.pad(header, this, 16, 12, 16, 12);

        LinearLayout top = Ui.row(this);
        TextView name = Ui.text(this, "SMEG+", 24, Color.WHITE, true);
        top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        statusPill = Ui.chip(this, "Neconectat", Color.WHITE, 0x33FFFFFF);
        top.addView(statusPill);
        header.addView(top);

        TextView sub = Ui.text(this, "Companion · Setari si diagnoza", 12, 0xFFB9D3EA, false);
        Ui.pad(sub, this, 0, 2, 0, 0);
        header.addView(sub);
        root.addView(header);

        HorizontalScrollView tabs = new HorizontalScrollView(this);
        tabs.setHorizontalScrollBarEnabled(false);
        tabs.setBackgroundColor(Color.WHITE);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"Acasa", "Setari", "Info", "Avansat"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = Ui.text(this, names[i], 14, Ui.MUTED, true);
            t.setGravity(Gravity.CENTER);
            Ui.pad(t, this, 18, 13, 18, 13);
            t.setOnClickListener(v -> selectTab(idx));
            tabButtons.add(t);
            bar.addView(t);
        }
        tabs.addView(bar);
        root.addView(tabs);

        View line = new View(this);
        line.setBackgroundColor(Ui.LINE);
        root.addView(line, new LinearLayout.LayoutParams(-1, Ui.dp(this, 1)));

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        setContentView(root);

        advanced = new AdvancedTab(this);
        home = new HomeTab(this);
        settingsTab = new SettingsTab(this);
        infoTab = new InfoTab(this);
    }

    void selectTab(int idx) {
        currentTab = idx;
        // Modul avansat se deschide doar din Avansat; la plecare revenim la modul simplu.
        if (idx != 1 && settingsTab != null && settingsTab.isTechnical())
            settingsTab.setTechnical(false);
        for (int i = 0; i < tabButtons.size(); i++) {
            TextView t = tabButtons.get(i);
            boolean sel = i == idx;
            t.setTextColor(sel ? Ui.ACCENT : Ui.MUTED);
            t.setBackgroundColor(sel ? Ui.ACCENT_SOFT : Color.TRANSPARENT);
        }
        View v;
        switch (idx) {
            case 1: v = settingsTab.view(); break;
            case 2: v = infoTab.view(); break;
            case 3: v = advanced.view(); break;
            default: v = home.view(); break;
        }
        content.removeAllViews();
        content.addView(v, new FrameLayout.LayoutParams(-1, -1));
        if (idx == 2) infoTab.onShow();
        if (idx == 3) advanced.onShow();
    }

    void refreshStatus() {
        if (statusPill == null) return;
        if (unit.isConnected()) {
            statusPill.setText("Conectat");
            statusPill.setTextColor(Color.WHITE);
            statusPill.setBackground(Ui.round(Ui.OK, 20, this));
        } else if (home != null && home.isScanning()) {
            statusPill.setText("Caut unitatea");
            statusPill.setTextColor(Color.WHITE);
            statusPill.setBackground(Ui.round(0x33FFFFFF, 20, this));
        } else if (connecting) {
            statusPill.setText("Se conecteaza");
            statusPill.setTextColor(Color.WHITE);
            statusPill.setBackground(Ui.round(0x33FFFFFF, 20, this));
        } else if (Net.panIp() == null) {
            statusPill.setText("Tethering oprit");
            statusPill.setTextColor(Color.WHITE);
            statusPill.setBackground(Ui.round(0x33FFFFFF, 20, this));
        } else {
            statusPill.setText("Neconectat");
            statusPill.setTextColor(Color.WHITE);
            statusPill.setBackground(Ui.round(0x33FFFFFF, 20, this));
        }
    }

    // ---------- stare / conectare ----------

    void setUnitIp(String ip, String detail) {
        unitIp = ip;
        prefs.edit().putString("unit_ip", ip).apply();
        refreshStatus();
        if (home != null) home.refresh();
        if (infoTab != null) infoTab.onUnitIp(ip);
        if (detail != null) log("[unitate] " + ip + " · " + detail);
    }

    void connectUnit(Runnable onOk) {
        if (unit.isConnected()) {
            if (onOk != null) onOk.run();
            return;
        }
        if (unitIp == null || unitIp.isEmpty()) {
            toast("Cauta intai unitatea (Acasa).");
            return;
        }
        log("[conectare] " + unitIp + ":23 ...");
        connecting = true;
        refreshStatus();
        pool.execute(() -> {
            try {
                unit.connect(unitIp, 23, 5000);
                if (!isSmegPeer()) {
                    unit.disconnect();
                    log("[conectare] " + unitIp + " nu raspunde ca SMEG (vxWorks). Sterg IP-ul.");
                    ui.post(() -> {
                        connecting = false;
                        clearUnitIp();
                        refreshStatus();
                        toast("IP-ul nu e SMEG. Sterge-l si cauta manual.");
                    });
                    return;
                }
                ui.post(() -> {
                    connecting = false;
                    refreshStatus();
                    toast("Conectat la " + unitIp);
                    if (onOk != null) onOk.run();
                });
            } catch (Exception e) {
                log("[eroare conectare: " + e + "]");
                ui.post(() -> {
                    connecting = false;
                    refreshStatus();
                    toast("Nu ma pot conecta. Verifica PAN/tethering.");
                });
            }
        });
    }

    void disconnectUnit() {
        unit.disconnect();
        refreshStatus();
        toast("Deconectat");
    }

    /** Trimite o comanda din UI fara sa scriem pe socket pe main thread. */
    void sendCmd(final String c) {
        if (!unit.isConnected()) { toast("Nu esti conectat."); return; }
        log("> " + c);
        pool.execute(() -> unit.send(c));
    }

    /** Forteaza UP_MOD sa scrie bazele pe disc (doForceUPDatabases, 0x01121400). Pe thread-ul apelant. */
    String saveDatabasesSync() {
        if (!unit.isConnected()) return "";
        String cmd = "taskSpawn(\"tSave" + (System.currentTimeMillis() % 100000)
                + "\", 100, 0, 30000, 0x01121400)";
        log("> " + cmd);
        String out = unit.requestOutput(cmd, null, 4000, 30000);
        log("[save] " + out.replace('\n', ' '));
        return out;
    }

    /** Salveaza o singura baza pe disc (doDbMgrSave 0x010fc454). Pe thread-ul apelant. */
    String saveDbSync(final String db) {
        if (!unit.isConnected()) return "";
        String cmd = "taskSpawn(\"tDbSave" + (System.currentTimeMillis() % 100000)
                + "\", 100, 0, 30000, 0x010fc454, \"" + db + "\")";
        log("> " + cmd);
        String out = unit.requestOutput(cmd, null, 2000, 12000);
        try { Thread.sleep(500); } catch (InterruptedException ignored) { }
        log("[save-db] " + db + " " + out.replace('\n', ' '));
        return out;
    }

    void toast(String s) {
        ui.post(() -> Toast.makeText(this, s, Toast.LENGTH_SHORT).show());
    }

    boolean isConnecting() { return connecting; }

    // ---------- jurnal ----------

    private void openLog() {
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) dir = getFilesDir();
            logPath = new File(dir, "smeg_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".log");
            logFile = new FileOutputStream(logPath, true);
            prefs.edit().putString("log_path", logPath.getAbsolutePath()).apply();
        } catch (Exception e) {
            logFile = null;
        }
    }

    void log(final String s) {
        if (advanced != null) advanced.append(s);
        try {
            if (logFile != null) {
                synchronized (this) {
                    logFile.write((s + "\n").getBytes("UTF-8"));
                    logFile.flush();
                }
            }
        } catch (Exception ignored) { }
    }

    File logPath() { return logPath; }

    void copyLog() {
        String t = advanced == null ? "" : advanced.text();
        if (t.length() > 200000) t = t.substring(t.length() - 200000);
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("smeg", t));
        log("[jurnal copiat in clipboard; fisier: " + logPath + "]");
        toast("Jurnal copiat");
    }

    void shareLog() {
        try {
            if (logPath == null || !logPath.exists()) { toast("Jurnalul nu exista."); return; }
            Uri uri = Uri.parse("content://" + LogProvider.AUTHORITY + "/" + logPath.getName());
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.putExtra(Intent.EXTRA_SUBJECT, "SMEG+ jurnal " + logPath.getName());
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Trimite jurnalul"));
        } catch (Exception e) {
            toast("Nu pot distribui jurnalul: " + e);
        }
    }

    // ---------- date ----------

    void loadSnapshot() {
        pool.execute(() -> {
            try {
                Db.Snap s = db.loadBundled();
                ui.post(() -> {
                    snap = s;
                    if (settingsTab != null) settingsTab.setSnap(s);
                    if (infoTab != null) infoTab.setSnap(s);
                    if (home != null) home.refresh();
                    if (advanced != null) advanced.refresh();
                    log("[baze] snapshot incarcat: " + s.settings.size() + " setari, " + s.versions.size() + " versiuni.");
                });
            } catch (Exception e) {
                log("[baze] eroare: " + e);
                ui.post(() -> toast("Nu am putut citi bazele din aplicatie."));
            }
        });
    }

    void reloadSnapshot() {
        snap = null;
        loadSnapshot();
    }


    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShareIntent(intent);
    }

    /** Primeste un link/coordonate partajate (Google Maps) si il pune in coada pentru masina. */
    private void handleShareIntent(Intent it) {
        if (it == null) return;
        String text = null;
        if (Intent.ACTION_SEND.equals(it.getAction())) text = it.getStringExtra(Intent.EXTRA_TEXT);
        else if (Intent.ACTION_VIEW.equals(it.getAction()) && it.getData() != null) text = it.getData().toString();
        if (text == null) return;
        double[] ll = parseLatLng(text);
        if (ll == null) { toast("Link fara coordonate: " + text); return; }
        PortalServer.addCommand(String.valueOf(ll[0]), String.valueOf(ll[1]), text);
        toast("Trimis la masina: " + ll[0] + ", " + ll[1]);
        log("[share] " + text);
    }

    private static double[] parseLatLng(String t) {
        String[] pats = {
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

    static final int REQ_DB = 78;
    static final int REQ_TREE = 79;
    private String pendingName, pendingContent;

    /** Scrie un fisier text pe un stick USB ales de utilizator (SAF). */
    void exportToStick(String name, String content) {
        if (content == null || content.length() < 1000) {
            toast("Pagina e goala (" + (content == null ? 0 : content.length()) + " B) - nu scriu pe stick.");
            log("[usb] refuzat: continut " + (content == null ? 0 : content.length()) + " B");
            return;
        }
        pendingName = name;
        pendingContent = content;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, REQ_TREE);
        } catch (Exception e) {
            toast("Nu pot deschide selectorul pentru USB: " + e);
        }
    }

    void pickDb() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try { startActivityForResult(i, REQ_DB); }
        catch (Exception e) { toast("Nu pot deschide selectorul de fisiere."); }
    }

    private String displayName(Uri uri) {
        String name = uri.getLastPathSegment();
        try (android.database.Cursor c = getContentResolver().query(uri,
                new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Exception ignored) { }
        return name == null ? "fisier.sqlite" : name;
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_TREE && res == RESULT_OK && data != null && data.getData() != null) {
            final Uri tree = data.getData();
            if (!android.provider.DocumentsContract.isTreeUri(tree)) {
                toast("Alege folderul radacina al stick-ului (nu un fisier).");
                return;
            }
            try {
                int fl = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                getContentResolver().takePersistableUriPermission(tree, fl);
            } catch (Exception ignored) { }
            final String name = pendingName;
            final String content = pendingContent;
            pool.execute(() -> {
                try {
                    String treeId = android.provider.DocumentsContract.getTreeDocumentId(tree);
                    Uri parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, treeId);
                    for (Uri old : findChildrenLike(tree, treeId, "our")) {
                        try { android.provider.DocumentsContract.deleteDocument(getContentResolver(), old); }
                        catch (Exception ignored) { }
                    }
                    Uri doc;
                    try {
                        doc = android.provider.DocumentsContract.createDocument(
                                getContentResolver(), parent, "text/html", name);
                    } catch (Exception e) {
                        Uri again = findChild(tree, treeId, name);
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
                            new String[]{android.provider.DocumentsContract.Document.COLUMN_SIZE},
                            null, null, null)) {
                        if (c != null && c.moveToFirst()) size = c.getLong(0);
                    } catch (Exception ignored) { }
                    final long sz = size;
                    final String uriStr = doc.toString();
                    log("[usb] scris " + uriStr + " size=" + sz);
                    ui.post(() -> showText("Scris pe USB",
                            "Fisier: " + name
                                    + "\nMarime: " + sz + " B"
                                    + "\nFolder: " + uriStr
                                    + "\n\nPoti verifica cu butonul \"Vezi fisierele pe USB\"."));
                } catch (Exception e) {
                    final String msg = e.getClass().getSimpleName() + ": " + e.getMessage();
                    log("[usb] " + msg);
                    ui.post(() -> showText("Eroare scriere USB", msg));
                }
            });
            return;
        }
        if (req == REQ_DB && res == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            loadExternalDb(uri, displayName(uri));
        }
    }

    /** Lista fisierelor din stick-ul ales ultima data (diagnostic). */
    /** IP-ul ales pentru pagina (sau PAN/local daca nu s-a ales). */
    String pageIp() {
        String v = prefs.getString("page_ip", "");
        if (v != null && !v.trim().isEmpty()) return v.trim();
        String pan = Net.panIp();
        if (pan != null) return pan;
        if ("unit".equals(prefs.getString("page_style", "classic"))) return "192.168.0.2";
        return Net.localIp();
    }


    /** Alege din IP-urile telefonului pe care se scrie pagina. */
    void choosePageIp() {
        final java.util.List<String[]> list = new java.util.ArrayList<>();
        list.add(new String[]{"ESP (dongle USB) 192.168.0.2", "192.168.0.2"});
        for (String l : Net.interfacesText()) {
            if (l.indexOf(" UP ") < 0) continue;
            String ip = l.substring(l.lastIndexOf(' ') + 1);
            if (!ip.matches("\\d+\\.\\d+\\.\\d+\\.\\d+") || ip.startsWith("127.")) continue;
            list.add(new String[]{l, ip});
        }
        if (list.isEmpty()) { toast("Nu am gasit IP-uri active."); return; }
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) labels[i] = list.get(i)[0];
        new android.app.AlertDialog.Builder(this)
                .setTitle("Alege IP pentru pagina")
                .setItems(labels, (d, w) -> {
                    String ip = list.get(w)[1];
                    prefs.edit().putString("page_ip", ip).apply();
                    toast("Pagina va folosi IP-ul " + ip);
                })
                .setNeutralButton("Automat (PAN)", (d, w) -> {
                    prefs.edit().remove("page_ip").apply();
                    toast("IP automat: " + pageIp());
                })
                .show();
    }

    int leftOffset() {
        try { return Integer.parseInt(prefs.getString("left_offset", "56")); }
        catch (Exception e) { return 56; }
    }

    int bottomOffset() {
        try { return Integer.parseInt(prefs.getString("bottom_offset", "16")); }
        catch (Exception e) { return 16; }
    }

    int rightOffset() {
        try { return Integer.parseInt(prefs.getString("right_offset", "10")); }
        catch (Exception e) { return 16; }
    }

    int topOffset() {
        try { return Integer.parseInt(prefs.getString("top_offset", "62")); }
        catch (Exception e) { return 62; }
    }

    void setTopOffset() {
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(topOffset()));
        new android.app.AlertDialog.Builder(this)
                .setTitle("Offset bara sus (px)")
                .setMessage("Cati pixeli rezervam sus pentru bara unitatii (implicit 44).")
                .setView(in)
                .setPositiveButton("Salveaza", (d, w) -> {
                    try {
                        int v = Integer.parseInt(in.getText().toString().trim());
                        prefs.edit().putString("top_offset", String.valueOf(v)).apply();
                        toast("Offset sus: " + v + " px");
                    } catch (Exception ignored) { }
                })
                .setNegativeButton("Anuleaza", null)
                .show();
    }

    void listUsb() {
        String t = prefs.getString("usb_tree", null);
        if (t == null) { toast("Alege intai stick-ul la export."); return; }
        final Uri tree = Uri.parse(t);
        pool.execute(() -> {
            StringBuilder b = new StringBuilder("Stick: " + tree + "\n\n");
            try {
                String treeId = android.provider.DocumentsContract.getTreeDocumentId(tree);
                Uri children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId);
                try (android.database.Cursor c = getContentResolver().query(children,
                        new String[]{android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                android.provider.DocumentsContract.Document.COLUMN_SIZE}, null, null, null)) {
                    int n = 0;
                    if (c != null) while (c.moveToNext()) {
                        b.append(c.getString(0)).append("  ").append(c.getLong(1)).append(" B\n");
                        n++;
                    }
                    if (n == 0) b.append("(gol)");
                }
            } catch (Exception e) {
                b.append("Eroare: ").append(e);
            }
            final String txt = b.toString();
            ui.post(() -> { showText("Fisiere pe USB", txt); log("[usb] " + txt.replace('\n', ' ')); });
        });
    }

    private java.util.List<Uri> findChildrenLike(Uri tree, String treeId, String prefix) {
        java.util.List<Uri> out = new java.util.ArrayList<>();
        try {
            Uri children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId);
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

    private Uri findChild(Uri tree, String treeId, String name) {
        try {
            Uri children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId);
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

    void loadExternalDb(Uri uri, String name) {
        pool.execute(() -> {
            Db.Snap s = db.loadExternal(uri, name);
            ui.post(() -> {
                snap = s;
                if (settingsTab != null) settingsTab.setExternal(s);
                if (infoTab != null) infoTab.setSnap(s);
                toast(s.settings.isEmpty() ? "Fisier citit, dar fara setari UP_Keys." : "Fisier incarcat.");
            });
        });
    }

    // ---------- actiuni pe unitate (telnet) ----------

    void copyDbsToStick() {
        if (!unit.isConnected()) { connectUnit(this::copyDbsToStick); return; }
        pool.execute(() -> {
            log("[baze] copiere pe stick (/bd0/SMEG_DB) ...");
            unit.request("mkdir(\"/bd0/SMEG_DB\")", 8000);
            unit.request("mkdir(\"/bd0/SMEG_DB/USER\")", 8000);
            unit.request("mkdir(\"/bd0/SMEG_DB/TMP\")", 8000);
            unit.request("cp(\"/USER_DATA/user_data/sqlite/*\",\"/bd0/SMEG_DB/USER/\")", 180000);
            unit.request("cp(\"/SYSTEM_TMP_DATA/user_data/sqlite/*\",\"/bd0/SMEG_DB/TMP/\")", 180000);
            unit.request("ll(\"/bd0/SMEG_DB/USER\",1)", 30000);
            unit.request("ll(\"/bd0/SMEG_DB/TMP\",1)", 30000);
            log("[baze] gata. Scoate stick-ul si incarca un fisier in tab-ul Setari.");
            ui.post(() -> toast("Bazele au fost copiate pe stick."));
        });
    }

    void collectInfo() {
        if (!unit.isConnected()) { connectUnit(this::collectInfo); return; }
        pool.execute(() -> {
            String[] cmds = {"version", "bootParamsShow", "ifconfig", "hostShow", "routeShow", "devs",
                    "ls(\"/SYSTEM\",1)", "ls(\"/USER_DATA\",1)", "ls(\"/SYSTEM_TMP_DATA/user_data/sqlite\",1)",
                    "ls(\"/sdhc:0\",1)", "memShow", "i"};
            log("######## COLECTARE INFO ########");
            for (String c : cmds) {
                log("======== " + c);
                unit.request(c, 30000);
            }
            log("######## GATA. Jurnal: " + logPath + " ########");
            ui.post(() -> toast("Info colectat in jurnal."));
        });
    }

    private static final String[][] DUMP = {
            {"version", "Versiune vxWorks"},
            {"bootParamsShow", "Boot line"},
            {"devs", "Dispozitive"},
            {"ifconfig", "Interfete retea"},
            {"routeShow", "Rute"},
            {"ls(\"/SYSTEM\",1)", "ls /SYSTEM"},
            {"ls(\"/USER_DATA\",1)", "ls /USER_DATA"},
            {"ls(\"/USER_DATA_BACKUP\",1)", "ls /USER_DATA_BACKUP"},
            {"ls(\"/SYSTEM_TMP_DATA\",1)", "ls /SYSTEM_TMP_DATA"},
            {"ls(\"/SYSTEM_TMP_DATA/user_data/sqlite\",1)", "ls sqlite live"},
            {"ls(\"/sdhc:0\",1)", "ls harti"},
            {"ls(\"/sdhc:0/MAPPE/020\",1)", "ls MAPPE/020"},
            {"memShow", "Memorie"},
            {"i", "Taskuri"},
            {"checkStack", "Stive"},
    };

    void runDump() {
        if (!unit.isConnected()) { connectUnit(this::runDump); return; }
        pool.execute(() -> {
            log("######## DUMP NON-INVAZIV ########");
            for (String[] q : DUMP) {
                log("======== " + q[1] + " :: " + q[0]);
                unit.request(q[0], 45000);
            }
            log("######## DUMP TERMINAT ########");
            ui.post(() -> toast("Dump gata."));
        });
    }

    void backupAll() {
        if (!unit.isConnected()) { connectUnit(this::backupAll); return; }
        pool.execute(() -> {
            log("[backup] incepe copierea in /bd0/SMEG_BACKUP ...");
            unit.request("mkdir(\"/bd0/SMEG_BACKUP\")", 8000);
            unit.request("mkdir(\"/bd0/SMEG_BACKUP/USER\")", 8000);
            unit.request("mkdir(\"/bd0/SMEG_BACKUP/TMP\")", 8000);
            unit.request("cp(\"/USER_DATA/user_data/sqlite/*\",\"/bd0/SMEG_BACKUP/USER/\")", 180000);
            unit.request("cp(\"/SYSTEM_TMP_DATA/user_data/sqlite/*\",\"/bd0/SMEG_BACKUP/TMP/\")", 180000);
            unit.request("ll(\"/bd0/SMEG_BACKUP/USER\",1)", 30000);
            log("[backup] gata.");
            ui.post(() -> toast("Backup gata pe stick."));
        });
    }

    void backupMap() {
        if (!unit.isConnected()) { connectUnit(this::backupMap); return; }
        pool.execute(() -> {
            log("[harta] copiere /sdhc:0/MAPPE/020 pe stick (poate dura) ...");
            unit.request("mkdir(\"/bd0/SMEG_BACKUP\")", 8000);
            unit.request("mkdir(\"/bd0/SMEG_BACKUP/maps\")", 8000);
            unit.request("xcopy(\"/sdhc:0/MAPPE/020\",\"/bd0/SMEG_BACKUP/maps\")", 45 * 60 * 1000L);
            unit.request("ll(\"/bd0/SMEG_BACKUP/maps\",1)", 30000);
            log("[harta] gata.");
            ui.post(() -> toast("Harta copiata pe stick."));
        });
    }

    void openTetherSettings() {
        try {
            Intent i = Build.VERSION.SDK_INT >= 29
                    ? new Intent("android.settings.TETHER_SETTINGS")
                    : new Intent(Settings.ACTION_WIRELESS_SETTINGS);
            startActivity(i);
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS)); } catch (Exception ignored) { }
        }
    }

    void openBtSettings() {
        try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); } catch (Exception ignored) { }
    }

    void showText(String title, String text) {
        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        TextView t = Ui.text(this, text, 13, Ui.TEXT, false);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        Ui.pad(t, this, 14, 14, 14, 14);
        sc.addView(t);
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setView(sc)
                .setPositiveButton("Inchide", null)
                .setNeutralButton("Copiaza", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("smeg", text));
                    toast("Copiat");
                })
                .show();
    }
}
