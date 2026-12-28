package ro.smegprobe;

import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Tab Avansat: conectare manuala, porturi, consola, backup si acces la cheile brute. */
final class AdvancedTab {
    private final MainActivity app;
    /** Trebuie sa fie egal cu PAGE_BUILD din SMEG Bridge. */
    static final int PAGE_BUILD = 92;
    /** Trebuie sa fie egal cu UNIT_BUILD din SMEG Bridge (pagina stil unitate). */
    static final int UNIT_BUILD = 22;
    private ScrollView root;
    private LinearLayout box;
    private TextView status;
    private TextView ipsView;
    private TextView wifiText;
    private TextView portalStatus, portalToggle;
    private TextView smartStatus;
    private EditText ipEdit, input;
    private TextView logView;
    private ScrollView logScroll;
    private final StringBuilder backlog = new StringBuilder();

    AdvancedTab(MainActivity a) { app = a; }

    View view() {
        if (root != null) return root;
        root = new ScrollView(app);
        root.setFillViewport(true);
        box = Ui.box(app, true);
        Ui.pad(box, app, 14, 14, 14, 28);
        root.addView(box);

        final View focusCatcher = new View(app);
        focusCatcher.setFocusable(true);
        focusCatcher.setFocusableInTouchMode(true);
        box.addView(focusCatcher, new LinearLayout.LayoutParams(1, 1));

        LinearLayout conn = Ui.card(app);
        conn.addView(Ui.title(app, "Conexiune"));
        status = Ui.text(app, "Neconectat", 12.5f, Ui.MUTED, true);
        conn.addView(status);
        ipsView = Ui.text(app, "", 11.5f, Ui.MUTED, false);
        ipsView.setLineSpacing(0, 1.3f);
        conn.addView(ipsView);
        TextView ipBtn = Ui.buttonSoft(app, "Toate IP-urile + URL server", this::showIps);
        LinearLayout.LayoutParams iplp = new LinearLayout.LayoutParams(-1, -2);
        iplp.setMargins(0, Ui.dp(app, 6), 0, 0);
        ipBtn.setLayoutParams(iplp);
        conn.addView(ipBtn);

        LinearLayout r = Ui.row(app);
        ipEdit = new EditText(app);
        ipEdit.setHint("IP unitate");
        ipEdit.setSingleLine();
        ipEdit.setTextSize(13.5f);
        ipEdit.setTextColor(Ui.TEXT);
        ipEdit.setHintTextColor(Ui.MUTED);
        ipEdit.setBackground(Ui.round(Ui.BG, 9, app));
        Ui.pad(ipEdit, app, 10, 8, 10, 8);
        if (app.unitIp != null) ipEdit.setText(app.unitIp);
        r.addView(ipEdit, new LinearLayout.LayoutParams(0, -2, 1));
        TextView connect = Ui.button(app, "Conecteaza", () -> {
            String s = ipEdit.getText().toString().trim();
            if (s.isEmpty()) { app.toast("Introdu IP-ul unitatii."); return; }
            app.setUnitIp(s, "introdus manual");
            app.connectUnit(null);
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.setMargins(Ui.dp(app, 8), 0, 0, 0);
        connect.setLayoutParams(clp);
        r.addView(connect);
        conn.addView(r);

        LinearLayout row2 = Ui.row(app);
        TextView find = Ui.buttonSoft(app, "Cauta unitatea", () -> {
            app.selectTab(0);
            app.home.startScan(false);
        });
        TextView dis = Ui.buttonSoft(app, "Deconecteaza", () -> app.disconnectUnit());
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, -2, 1);
        a1.setMargins(0, Ui.dp(app, 8), Ui.dp(app, 4), 0);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, -2, 1);
        a2.setMargins(Ui.dp(app, 4), Ui.dp(app, 8), 0, 0);
        row2.addView(find, a1);
        row2.addView(dis, a2);
        conn.addView(row2);
        TextView forget = Ui.buttonSoft(app, "Sterge IP salvat", () -> {
            app.setUnitIp(null, "sters manual");
            app.toast("IP sters. Cauta din nou unitatea.");
        });
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
        fl.setMargins(0, Ui.dp(app, 8), 0, 0);
        forget.setLayoutParams(fl);
        conn.addView(forget);
        box.addView(conn);

        LinearLayout unit = Ui.card(app);
        unit.addView(Ui.title(app, "Unitate"));
        unit.addView(Ui.subtitle(app, "Reboot curat prin comanda vxWorks. Conexiunea telnet se va inchide."));
        TextView reboot = Ui.buttonSoft(app, "Reboot unitate (reboot())", this::confirmReboot);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        reboot.setLayoutParams(rlp);
        unit.addView(reboot);

        TextView shot = Ui.buttonSoft(app, "Screenshot ecran unitate (pe USB)", this::doScreenshot);
        LinearLayout.LayoutParams shotLp = new LinearLayout.LayoutParams(-1, -2);
        shotLp.setMargins(0, Ui.dp(app, 8), 0, 0);
        shot.setLayoutParams(shotLp);
        unit.addView(shot);
        box.addView(unit);

        LinearLayout logs = Ui.card(app);
        logs.addView(Ui.title(app, "Loguri unitate"));
        logs.addView(Ui.subtitle(app, "logShow = jurnalul din memoria vxWorks, apoi fisierele de log ale aplicatiilor."));
        TextView readLogs = Ui.buttonSoft(app, "Citeste logurile unitatii", this::readLogs);
        LinearLayout.LayoutParams rllp = new LinearLayout.LayoutParams(-1, -2);
        rllp.setMargins(0, Ui.dp(app, 8), 0, 0);
        readLogs.setLayoutParams(rllp);
        logs.addView(readLogs);
        TextView toStick = Ui.buttonSoft(app, "Copiaza logurile + traces pe stick (/bd0)", this::logsToStick);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-1, -2);
        stlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        toStick.setLayoutParams(stlp);
        logs.addView(toStick);
        logs.addView(Ui.text(app, "Cauta: /SYSTEM_TMP_DATA/Spy/log_error.txt, traces.bin, /LOG, "
                + "/bd0/pimsoft_debug.log (cand e stick USB).", 11, Ui.MUTED, false));
        box.addView(logs);

        LinearLayout svc = Ui.card(app);
        svc.addView(Ui.title(app, "Cercetare servicii"));
        svc.addView(Ui.subtitle(app, "Verifica porturile 2000 / 3333 / 20000 si ce trimit, plus netstat."));
        TextView svcBtn = Ui.buttonSoft(app, "Sonda (2000, 3333, 20000)", this::probeServices);
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(-1, -2);
        svlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        svcBtn.setLayoutParams(svlp);
        svc.addView(svcBtn);
        TextView listenBtn = Ui.buttonSoft(app, "Asculta 20000 (10 s)", () -> {
            if (app.unitIp == null) { app.toast("Nu stiu IP-ul unitatii."); return; }
            app.pool.execute(() -> {
                final String t = Net.listen(app.unitIp, 20000, 10000);
                app.ui.post(() -> { app.showText("Port 20000 — 10 s", t); app.log("[listen20000] " + t.replace('\n', ' ')); });
            });
        });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
        llp.setMargins(0, Ui.dp(app, 8), 0, 0);
        listenBtn.setLayoutParams(llp);
        svc.addView(listenBtn);
        TextView netBtn = Ui.buttonSoft(app, "netstat + lista taskuri", () -> {
            app.connectUnit(() -> app.pool.execute(() -> {
                final String t = "netstat:\n" + app.unit.request("netstat", 10000)
                        + "\n\ntaskuri (i):\n" + app.unit.request("i", 10000);
                app.ui.post(() -> { app.showText("netstat & taskuri", t); app.log("[netstat] " + t.replace('\n', ' ')); });
            }));
        });
        LinearLayout.LayoutParams nlp2 = new LinearLayout.LayoutParams(-1, -2);
        nlp2.setMargins(0, Ui.dp(app, 8), 0, 0);
        netBtn.setLayoutParams(nlp2);
        svc.addView(netBtn);
        box.addView(svc);

        LinearLayout wifi = Ui.card(app);
        wifi.addView(Ui.title(app, "WiFi & Smart Apps"));
        wifiText = Ui.text(app, "Se incarca...", 12.5f, Ui.TEXT, false);
        wifiText.setLineSpacing(0, 1.25f);
        wifiText.setOnClickListener(v -> showBig("WiFi & Smart Apps", wifiText));
        wifi.addView(wifiText);
        TextView wifiTest = Ui.buttonSoft(app, "Test USB WiFi (scan)", this::testWifi);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, -2);
        wlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        wifiTest.setLayoutParams(wlp);
        wifi.addView(wifiTest);
        wifi.addView(Ui.text(app, "Driver suportat: Linksys WUSB54 / RT73, WPA/WPA2. "
                + "Testul ruleaza UsbWifiScanNetworks in shell si arata ce vede unitatea. "
                + "Smart Apps = PEUGEOT CONNECT APPS; serverul PSA pare retras.", 11, Ui.MUTED, false));
        box.addView(wifi);

        LinearLayout portal = Ui.card(app);
        portal.addView(Ui.title(app, "Portal & redirect"));
        portal.addView(Ui.text(app, "Serverul/API ruleaza in aplicatia SMEG Bridge. "
                + "Aici doar alegem ce pagina incarca unitatea.", 11.5f, Ui.MUTED, false));
        TextView orig = Ui.buttonSoft(app, "Portal: revino la original", this::restorePortal);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-1, -2);
        olp.setMargins(0, Ui.dp(app, 8), 0, 0);
        orig.setLayoutParams(olp);
        portal.addView(orig);
        final TextView styleBtn = Ui.buttonSoft(app, styleLabel(), () -> { });
        styleBtn.setOnClickListener(v -> {
            app.prefs.edit().putString("page_style", isUnitStyle() ? "classic" : "unit").apply();
            styleBtn.setText(styleLabel());
            app.toast("Stil pagina: " + (isUnitStyle() ? "Unit" : "Clasic") + ". Exporta/pune our.html din nou.");
        });
        LinearLayout.LayoutParams pstylp = new LinearLayout.LayoutParams(-1, -2);
        pstylp.setMargins(0, Ui.dp(app, 8), 0, 0);
        styleBtn.setLayoutParams(pstylp);
        portal.addView(styleBtn);
        final TextView wideBtn = Ui.buttonSoft(app, wideLabel(), () -> { });
        wideBtn.setOnClickListener(v -> {
            app.prefs.edit().putBoolean("page_wide", !isWide()).apply();
            wideBtn.setText(wideLabel());
            app.toast("Layout: " + (isWide() ? "LAT" : "NORMAL") + ". Exporta our.html din nou.");
        });
        LinearLayout.LayoutParams wdlp = new LinearLayout.LayoutParams(-1, -2);
        wdlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        wideBtn.setLayoutParams(wdlp);
        portal.addView(wideBtn);
        TextView fromStick = Ui.buttonSoft(app, "Pune our.html de pe stick (/bd0)", this::installFromStick);
        LinearLayout.LayoutParams fslp = new LinearLayout.LayoutParams(-1, -2);
        fslp.setMargins(0, Ui.dp(app, 8), 0, 0);
        fromStick.setLayoutParams(fslp);
        portal.addView(fromStick);
        TextView linkPage = Ui.buttonSoft(app, "Seteaza portalul pe pagina noastra (link)", () -> {
            app.connectUnit(() -> app.pool.execute(() -> {
                StringBuilder b = new StringBuilder();
                b.append(app.unit.request("taskSpawn(\"tPg" + (System.currentTimeMillis() % 100000)
                        + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", "
                        + "\"/USER_DATA/internet_user/our.html\", 0)", 10000)).append('\n');
                b.append("save: ").append(app.saveDbSync("up_config").replace('\n', ' '));
                final String txt = b.toString();
                app.ui.post(() -> app.showText("Portal pe pagina noastra",
                        txt + "\n\nPagina: /USER_DATA/internet_user/our.html\nRedeschide Internet."));
            }));
        });
        LinearLayout.LayoutParams lplp = new LinearLayout.LayoutParams(-1, -2);
        lplp.setMargins(0, Ui.dp(app, 8), 0, 0);
        linkPage.setLayoutParams(lplp);
        portal.addView(linkPage);
        TextView directPage = Ui.buttonSoft(app, "Portal direct la pagina servita (IP-ul ales)", this::directPortal);
        portal.addView(directPage);
        TextView exportStick = Ui.buttonSoft(app, "Exporta our.html pe USB (din telefon)", () -> {
            String ip = app.pageIp();
            if (ip == null) { app.toast("Nu am IP; porneste tethering-ul."); return; }
            app.exportToStick("our.html", localPage(ip));
            app.toast("Alege stick-ul USB in fereastra care se deschide.");
        });
        LinearLayout.LayoutParams eslp = new LinearLayout.LayoutParams(-1, -2);
        eslp.setMargins(0, Ui.dp(app, 8), 0, 0);
        exportStick.setLayoutParams(eslp);
        portal.addView(exportStick);
        TextView offBtn = Ui.buttonSoft(app, "Offset bara sus (px)", app::setTopOffset);
        LinearLayout.LayoutParams offlp = new LinearLayout.LayoutParams(-1, -2);
        offlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        offBtn.setLayoutParams(offlp);
        portal.addView(offBtn);
        TextView pickIp = Ui.buttonSoft(app, "Alege IP pagina (din IP-urile telefonului)", app::choosePageIp);
        LinearLayout.LayoutParams pilp = new LinearLayout.LayoutParams(-1, -2);
        pilp.setMargins(0, Ui.dp(app, 8), 0, 0);
        pickIp.setLayoutParams(pilp);
        portal.addView(pickIp);
        TextView usbList = Ui.buttonSoft(app, "Vezi fisierele pe USB", app::listUsb);
        LinearLayout.LayoutParams ullp = new LinearLayout.LayoutParams(-1, -2);
        ullp.setMargins(0, Ui.dp(app, 8), 0, 0);
        usbList.setLayoutParams(ullp);
        portal.addView(usbList);
        TextView chk = Ui.buttonSoft(app, "Verifica our.html", () -> {
            app.connectUnit(() -> app.pool.execute(() -> {
                final String t = dumpTextFile("/USER_DATA/internet_user/our.html", 4000);
                app.ui.post(() -> { app.showText("our.html", t); app.log("[check-portal] " + t.replace('\n', ' ')); });
            }));
        });
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(-1, -2);
        chlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        chk.setLayoutParams(chlp);
        portal.addView(chk);
        portal.addView(Ui.text(app, "Proxy = browserul unitatii trimite cererile catre telefon "
                + "(internet.URL_Proxy). Foloseste cand redirectul DNS nu ajunge la portul 8080.", 11, Ui.MUTED, false));
        portal.addView(Ui.text(app, "Serverul local serveste /2/widgetengine/... si /dashboard.html. "
                + "Redirectul hostAdd este doar in memoria unitatii (nu modifica fisiere). "
                + "Notificarile cer acces special, o singura data.", 11, Ui.MUTED, false));
        box.addView(portal);

        LinearLayout pan = Ui.card(app);
        pan.addView(Ui.title(app, "Internet unitate: PAN prioritar"));
        pan.addView(Ui.text(app, "Unitatea incearca intai Bluetooth DUN (modem) si abia apoi PAN "
                + "(internetul telefonului), de aceea trebuie sa alegi manual. Citim cu isqlite; scriem in baza live "
                + "si salvam cu doDbMgrSave, apoi citim inapoi ca sa verificam.", 11.5f, Ui.MUTED, false));
        panText = Ui.text(app, "Apasa Citeste ca sa vezi valorile din unitate.", 12.5f, Ui.TEXT, false);
        pan.addView(panText);
        TextView panRead = Ui.buttonSoft(app, "Citeste valorile din unitate", this::readPan);
        LinearLayout.LayoutParams pe = new LinearLayout.LayoutParams(-1, -2);
        pe.setMargins(0, Ui.dp(app, 8), 0, 0);
        panRead.setLayoutParams(pe);
        pan.addView(panRead);
        TextView panSet = Ui.buttonSoft(app, "Pune PAN primul (scrie + salveaza)", () -> confirmPan(true));
        LinearLayout.LayoutParams pa = new LinearLayout.LayoutParams(-1, -2);
        pa.setMargins(0, Ui.dp(app, 8), 0, 0);
        panSet.setLayoutParams(pa);
        pan.addView(panSet);
        TextView panBack = Ui.buttonSoft(app, "Revino: DUN primul (scrie + salveaza)", () -> confirmPan(false));
        LinearLayout.LayoutParams pr = new LinearLayout.LayoutParams(-1, -2);
        pr.setMargins(0, Ui.dp(app, 8), 0, 0);
        panBack.setLayoutParams(pr);
        pan.addView(panBack);
        box.addView(pan);


        LinearLayout console = Ui.card(app);
        LinearLayout chead = Ui.row(app);
        chead.addView(Ui.title(app, "Consola telnet"), new LinearLayout.LayoutParams(0, -2, 1));
        TextView big = Ui.chip(app, "Mareste", Ui.ACCENT, Ui.ACCENT_SOFT);
        big.setOnClickListener(v -> showBig("Consola telnet", logView));
        chead.addView(big);
        TextView down = Ui.chip(app, "Jos", Ui.MUTED, Ui.OFF_SOFT);
        down.setOnClickListener(v -> {
            if (logScroll != null && logView != null)
                logScroll.scrollTo(0, Math.max(0, logView.getHeight() - logScroll.getHeight()));
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.setMargins(Ui.dp(app, 6), 0, 0, 0);
        chead.addView(down, dlp);
        console.addView(chead);
        console.addView(Ui.subtitle(app, "Pentru explorare. Comenzile sunt trimise unitatii si salvate in jurnal."));
        logScroll = new ScrollView(app);
        logScroll.setBackgroundColor(0xFFFFFFFF);
        logView = Ui.text(app, "", 11.5f, 0xFF111111, false);
        logView.setTypeface(android.graphics.Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setFocusable(false);
        logView.setFocusableInTouchMode(false);
        logView.setOnClickListener(v -> showBig("Consola telnet", logView));
        Ui.pad(logView, app, 8, 8, 8, 8);
        logScroll.addView(logView);
        logScroll.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(app, 230)));
        console.addView(logScroll);

        LinearLayout cr = Ui.row(app);
        input = new EditText(app);
        input.setHint("comanda vxWorks");
        input.setSingleLine();
        input.setTextSize(13);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.MUTED);
        input.setBackground(Ui.round(Ui.BG, 9, app));
        Ui.pad(input, app, 10, 8, 10, 8);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        cr.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        TextView send = Ui.button(app, "Trimite", this::sendInput);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
        slp.setMargins(Ui.dp(app, 6), 0, 0, 0);
        send.setLayoutParams(slp);
        cr.addView(send);
        input.setOnEditorActionListener((v, a, e) -> { sendInput(); return true; });
        console.addView(cr);

        TextView quick = Ui.buttonSoft(app, "Comenzi rapide", this::quick);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-1, -2);
        qlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        quick.setLayoutParams(qlp);
        console.addView(quick);
        box.addView(console);

        LinearLayout data = Ui.card(app);
        data.addView(Ui.title(app, "Date & backup"));
        addPair(data, "Importa baza .sqlite", () -> app.pickDb(),
                "Copiaza bazele pe stick", () -> app.copyDbsToStick());
        addPair(data, "Colecteaza info", () -> app.collectInfo(),
                "Dump non-invaziv", () -> app.runDump());
        addPair(data, "Backup setari", () -> app.backupAll(),
                "Backup harta 020", () -> app.backupMap());
        box.addView(data);

        LinearLayout raw = Ui.card(app);
        raw.addView(Ui.title(app, "Setari avansate"));
        raw.addView(Ui.subtitle(app, "Setari de configurare care nu apar in documentatia oficiala. "
                + "Volumul, profilurile si starea interna nu sunt afisate."));
        TextView openRaw = Ui.buttonSoft(app, "Deschide setarile avansate ("
                + app.settingsTab.countTechnical() + ")", () -> {
            app.selectTab(1);
            app.settingsTab.setTechnical(true);
        });
        raw.addView(openRaw);
        box.addView(raw);

        LinearLayout journal = Ui.card(app);
        journal.addView(Ui.title(app, "Jurnal"));
        TextView path = Ui.text(app, app.logPath() == null ? "" : app.logPath().toString(), 11, Ui.MUTED, false);
        path.setTypeface(android.graphics.Typeface.MONOSPACE);
        journal.addView(path);
        LinearLayout jr = Ui.row(app);
        TextView copy = Ui.buttonSoft(app, "Copiaza jurnal", () -> app.copyLog());
        TextView clear = Ui.buttonSoft(app, "Goleste ecranul", () -> {
            logView.setText("");
            app.log("[ecran golit; fisierul ramane: " + app.logPath() + "]");
        });
        LinearLayout.LayoutParams j1 = new LinearLayout.LayoutParams(0, -2, 1);
        j1.setMargins(0, Ui.dp(app, 8), Ui.dp(app, 4), 0);
        LinearLayout.LayoutParams j2 = new LinearLayout.LayoutParams(0, -2, 1);
        j2.setMargins(Ui.dp(app, 4), Ui.dp(app, 8), 0, 0);
        jr.addView(copy, j1);
        jr.addView(clear, j2);
        journal.addView(jr);
        TextView share = Ui.button(app, "Distribuie fisierul jurnal", () -> app.shareLog());
        LinearLayout.LayoutParams shlp = new LinearLayout.LayoutParams(-1, -2);
        shlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        share.setLayoutParams(shlp);
        journal.addView(share);
        box.addView(journal);

        synchronized (backlog) {
            if (backlog.length() > 0) {
                logView.setText(backlog.toString());
                backlog.setLength(0);
            }
        }
        refresh();
        root.post(() -> {
            focusCatcher.requestFocus();
            root.scrollTo(0, 0);
        });
        root.postDelayed(() -> {
            if (ipEdit != null) ipEdit.clearFocus();
            root.scrollTo(0, 0);
        }, 350);
        return root;
    }

    private void showIps() {
        StringBuilder b = new StringBuilder();
        b.append("IP-uri telefon (interfete UP):\n\n");
        java.util.List<String> ips = new java.util.ArrayList<>();
        for (String l : Net.interfacesText()) {
            if (l.indexOf(" UP ") < 0) continue;
            b.append("  ").append(l).append('\n');
            String ip = l.substring(l.lastIndexOf(' ') + 1);
            if (ip.matches("\\d+\\.\\d+\\.\\d+\\.\\d+") && !ip.startsWith("127.")) ips.add(ip);
        }
        b.append("\nURL server (orice IP de mai sus):\n");
        for (String ip : ips) b.append("  http://").append(ip).append(":8080/dashboard.html\n");
        b.append("\nServer pornit: ").append(PortalServer.isRunning() ? "da" : "nu");
        if (PortalServer.isRunning()) b.append(" (").append(PortalServer.url()).append(')');
        b.append("\nUnitate: ").append(app.unitIp == null ? "(necunoscut)" : app.unitIp);
        app.showText("IP-uri & URL-uri", b.toString());
        app.log("[ips] " + b.toString().replace('\n', ' '));
    }

    private void addPair(LinearLayout card, String a, Runnable ra, String b, Runnable rb) {
        LinearLayout r = Ui.row(app);
        TextView x = Ui.buttonSoft(app, a, ra);
        TextView y = Ui.buttonSoft(app, b, rb);
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1);
        l1.setMargins(0, Ui.dp(app, 4), Ui.dp(app, 4), 0);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1);
        l2.setMargins(Ui.dp(app, 4), Ui.dp(app, 4), 0, 0);
        r.addView(x, l1);
        r.addView(y, l2);
        card.addView(r);
    }

    private void sendInput() {
        String c = input.getText().toString().trim();
        if (c.isEmpty()) return;
        if (!app.unit.isConnected()) { app.toast("Nu esti conectat."); return; }
        app.sendCmd(c);
        input.setText("");
    }

    private void showBig(String title, TextView source) {
        String t = source.getText().toString();
        if (t.trim().isEmpty()) { app.toast("Nimic de afisat."); return; }
        app.showText(title, t);
    }

    void append(final String s) {
        synchronized (backlog) {
            if (logView == null) {
                backlog.append(s).append('\n');
                if (backlog.length() > 400000) backlog.delete(0, backlog.length() - 300000);
                return;
            }
        }
        app.ui.post(() -> logView.append(s + "\n"));
    }

    String text() {
        if (logView != null) return logView.getText().toString();
        synchronized (backlog) { return backlog.toString(); }
    }

    void refresh() {
        if (ipsView != null) {
            StringBuilder sb = new StringBuilder();
            for (String l : Net.interfacesText()) if (l.indexOf(" UP ") > 0) sb.append(l).append('\n');
            String pan = Net.panIp();
            sb.append("\nServer: ").append(pan == null ? "(fara PAN)" : "http://" + pan + ":8080");
            sb.append("\nUnitate: ").append(app.unitIp == null ? "(necunoscut)" : app.unitIp);
            ipsView.setText(sb.toString());
        }
        if (status == null) return;
        if (app.unit.isConnected()) {
            status.setText("Conectat · " + app.unitIp);
            status.setTextColor(Ui.OK);
        } else {
            status.setText(app.unitIp == null ? "Neconectat" : "Neconectat · unitate " + app.unitIp);
            status.setTextColor(Ui.MUTED);
        }
        if (ipEdit != null && ipEdit.getText().toString().trim().isEmpty() && app.unitIp != null)
            ipEdit.setText(app.unitIp);
        refreshWifi();
        refreshPortal();
        refreshSmart();
    }

    void onShow() {
        refresh();
        if (root != null) {
            root.post(() -> root.scrollTo(0, 0));
            root.postDelayed(() -> {
                if (ipEdit != null) ipEdit.clearFocus();
                root.scrollTo(0, 0);
            }, 250);
        }
        if (logScroll != null) logScroll.post(() -> logScroll.scrollTo(0, Math.max(0, logView.getHeight() - logScroll.getHeight())));
    }

    private String host() {
        String h = ipEdit == null ? "" : ipEdit.getText().toString().trim();
        if (h.isEmpty()) h = app.unitIp == null ? "" : app.unitIp;
        return h;
    }

    private void refreshPortal() {
        if (portalStatus == null) return;
        boolean run = PortalServer.isRunning();
        String url = PortalServer.url();
        String ns = NotifService.isConnected() ? "active" : "fara acces";
        portalStatus.setText("Server local: " + (run ? (url == null ? "pornit (fara PAN)" : url) : "oprit")
                + "\nNotificari telefon: " + ns);
        portalToggle.setText(run ? "Opreste server local" : "Porneste server local");
    }

    private void togglePortal() {
        try {
            if (PortalServer.isRunning()) {
                PortalServer.stop();
                app.toast("Server local oprit.");
            } else {
                String url = PortalServer.start(app);
                app.toast(url == null ? "Server pornit; activeaza PAN." : "Server: " + url);
            }
        } catch (Exception e) {
            app.toast("Nu pot porni serverul: " + e);
        }
        refreshPortal();
    }

    private void redirectPortal() {
        String phone = Net.panIp();
        if (phone == null) { app.toast("Nu am IP PAN; porneste tethering-ul."); return; }
        app.connectUnit(() -> app.pool.execute(() -> {
            String start;
            try { start = PortalServer.start(app); } catch (Exception e) { start = "server error: " + e; }
            StringBuilder b = new StringBuilder();
            b.append("server: ").append(start).append("\n\n");
            b.append("lkup hostAdd:\n").append(app.unit.request("lkup(\"hostAdd\")", 8000)).append('\n');
            b.append("hostAdd:\n").append(app.unit.request("hostAdd(\"pms-onboard.mpsa.com\",\"" + phone + "\")", 10000)).append('\n');
            b.append("verificare hostGetByName:\n")
                    .append(app.unit.request("hostGetByName(\"pms-onboard.mpsa.com\")", 8000)).append('\n');
            b.append("hostShow:\n").append(app.unit.request("hostShow", 10000));
            final String t = b.toString();
            app.ui.post(() -> {
                refreshPortal();
                app.showText("Redirect Smart Apps", t);
                app.log("[portal-redirect] " + t);
            });
        }));
    }

    private void clearRedirect() {
        app.connectUnit(() -> app.pool.execute(() -> {
            StringBuilder b = new StringBuilder();
            b.append("lkup hostDelete:\n").append(app.unit.request("lkup(\"hostDelete\")", 8000)).append('\n');
            b.append("hostDelete:\n").append(app.unit.request("hostDelete(\"pms-onboard.mpsa.com\")", 10000)).append('\n');
            b.append("hostShow:\n").append(app.unit.request("hostShow", 10000));
            final String t = b.toString();
            app.ui.post(() -> { app.showText("Sterge redirect", t); app.log("[portal-clear] " + t); });
        }));
    }

    private void openNotifAccess() {
        try {
            app.startActivity(new android.content.Intent(
                    android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            app.toast("Activeaza SMEG+ Companion in lista.");
        } catch (Exception e) {
            app.toast("Nu pot deschide setarile de notificari: " + e);
        }
    }

    private void doScreenshot() {
        new android.app.AlertDialog.Builder(app)
                .setTitle("Screenshot ecran")
                .setMessage("Pune un stick USB FAT32 in unitate.\n\n"
                        + "Se ruleaza ScreenShot(\"/bd0/screen.png\") — captura framebuffer-ului real.\n"
                        + "Apoi scoti stick-ul si deschizi screen.png pe PC. Continui?")
                .setPositiveButton("Da", (d, w) -> {
                    if (!app.unit.isConnected()) { app.toast("Nu esti conectat."); return; }
                    app.pool.execute(() -> {
                        String cmd = "taskSpawn(\"tShot" + (System.currentTimeMillis() % 100000)
                                + "\", 100, 0, 60000, 0x0127efe4, \"/bd0/screen.png\", 0, 0)";
                        String out = app.unit.requestOutput(cmd, null, 1500, 15000);
                        final String o = out;
                        app.ui.post(() -> {
                            app.showText("Screenshot", cmd + "\n\n" + o);
                            app.log("[shot] " + o.replace('\n', ' '));
                        });
                    });
                })
                .setNegativeButton("Nu", null)
                .show();
    }

    private void confirmReboot() {
        new android.app.AlertDialog.Builder(app)
                .setTitle("Reboot unitate")
                .setMessage("Se trimite comanda reboot() in vxWorks. Conexiunea telnet se va inchide, "
                        + "unitatea reporneste. Continui?")
                .setPositiveButton("Reboot", (d, w) -> {
                    if (!app.unit.isConnected()) { app.toast("Nu esti conectat."); return; }
                    app.sendCmd("reboot()");
                    app.toast("Reboot trimis.");
                    app.ui.postDelayed(() -> app.unit.disconnect(), 2000);
                })
                .setNegativeButton("Nu", null)
                .show();
    }

    private void confirmSmart(final boolean on) {
        new android.app.AlertDialog.Builder(app)
                .setTitle(on ? "Porneste Smart Apps" : "Opreste Smart Apps")
                .setMessage("Se scriu prin doSetUPKeyBool (0x01114048):\n"
                        + "up_config.internet.Smartapps\n"
                        + "up_user.internet.smartapps_service_active\n"
                        + "up_user.internet.smartapps_positioning_active\n\n"
                        + "Dupa scriere: reboot / redeschide Internet. Continui?")
                .setPositiveButton("Da", (d, w) -> writeSmart(on))
                .setNegativeButton("Nu", null)
                .show();
    }

    private void writeSmart(final boolean on) {
        app.connectUnit(() -> app.pool.execute(() -> {
            String[][] keys = {
                    {"up_config", "internet", "Smartapps"},
                    {"up_user", "internet", "smartapps_service_active"},
                    {"up_user", "internet", "smartapps_positioning_active"},
            };
            StringBuilder b = new StringBuilder();
            b.append("Smart Apps = ").append(on ? "PORNIT" : "OPRIT").append("\n\n");
            for (int i = 0; i < keys.length; i++) {
                String task = "tSA" + (System.currentTimeMillis() % 100000) + i;
                String cmd = "taskSpawn(\"" + task + "\", 100, 0, 30000, 0x01114048, \""
                        + keys[i][0] + "\", \"" + keys[i][1] + "\", \"" + keys[i][2] + "\", "
                        + (on ? 1 : 0) + ", 0)";
                b.append(cmd).append('\n');
                String r = app.unit.request(cmd, 10000);
                b.append(r).append('\n');
                if (r.contains("unknown symbol") || r.contains("syntax error")) {
                    String sp = "sp(0x01114048, \"" + keys[i][0] + "\", \"" + keys[i][1]
                            + "\", \"" + keys[i][2] + "\", " + (on ? 1 : 0) + ", 0)";
                    b.append("sp: ").append(sp).append('\n')
                            .append(app.unit.request(sp, 10000)).append('\n');
                }
                try { Thread.sleep(1500); } catch (InterruptedException ignored) { }
            }
            // Persistare reala: doDbMgrSave (0x010fc454) scrie fiecare baza atinsa pe disc.
            String save = app.saveDbSync("up_config");
            save += app.saveDbSync("up_user");
            b.append("\nSalvare pe disc (doDbMgrSave up_config + up_user):\n").append(save).append('\n');
            final String text = b.toString();
            app.ui.post(() -> {
                if (smartStatus != null)
                    smartStatus.setText("Scris " + (on ? "Pornit" : "Oprit") + " + salvat pe disc; verifica dupa reboot.");
                app.showText("Smart Apps", text);
                app.log("[smartapps] " + text);
            });
        }));
    }

    private void refreshSmart() {
        if (smartStatus == null) return;
        if (app.snap == null) { smartStatus.setText("Se incarca bazele..."); return; }
        Db.Setting a = app.snap.find("internet", "Smartapps");
        Db.Setting b = app.snap.find("internet", "smartapps_service_active");
        Db.Setting c = app.snap.find("internet", "smartapps_positioning_active");
        smartStatus.setText("Acum: Smartapps " + (a == null ? "—" : Labels.value(a))
                + " · service " + (b == null ? "—" : Labels.value(b))
                + " · pozitie " + (c == null ? "—" : Labels.value(c)));
    }

    private void refreshWifi() {        if (wifiText == null) return;
        if (app.snap == null) { wifiText.setText("Se incarca bazele..."); return; }
        Db.Snap s = app.snap;
        Db.Setting wa = s.find("internet", "Wifi_active");
        Db.Setting sa = s.find("internet", "Smartapps");
        Db.Setting svc = s.find("internet", "smartapps_service_active");
        Db.Setting pos = s.find("internet", "smartapps_positioning_active");
        Db.Device wifiDev = null;
        for (Db.Device d : s.devices) if (d.type == 1) { wifiDev = d; break; }
        StringBuilder b = new StringBuilder();
        b.append("Wifi active: ").append(wa == null ? "—" : Labels.value(wa)).append('\n');
        if (wifiDev != null)
            b.append("USB WiFi: usability=").append(wifiDev.usability)
                    .append(", priority=").append(wifiDev.priority).append('\n');
        b.append("Profil WiFi: SSID=").append(s.wifi.ssid.isEmpty() ? "(gol)" : s.wifi.ssid)
                .append(", DHCP=").append(s.wifi.dhcp == 1 ? "da" : "nu").append('\n');
        b.append("Smart Apps: ").append(sa == null ? "—" : Labels.value(sa))
                .append(" · service ").append(svc == null ? "—" : Labels.value(svc))
                .append(" · pozitie ").append(pos == null ? "—" : Labels.value(pos));
        wifiText.setText(b.toString());
    }

    private void readLogs() {
        app.connectUnit(() -> app.pool.execute(() -> {
            StringBuilder b = new StringBuilder();
            b.append("== logShow (tintele jurnalului) ==\n")
                    .append(app.unit.request("logShow", 6000)).append('\n');
            b.append("== iosFdShow (fd -> fisier) ==\n")
                    .append(app.unit.request("iosFdShow", 8000)).append("\n\n");
            b.append(dumpTextFile("/SYSTEM_TMP_DATA/Spy/log_error.txt", 18000));
            b.append(dumpTextFile("/SYSTEM_TMP_DATA/Spy/reboot.txt", 12000));
            final String t = b.toString();
            app.ui.post(() -> {
                app.showText("Loguri unitate", t);
                app.log("[logs] " + t.replace('\n', ' '));
            });
        }));
    }

    private void logsToStick() {
        app.connectUnit(() -> app.pool.execute(() -> {
            StringBuilder b = new StringBuilder();
            b.append(app.unit.request("cp(\"/SYSTEM_TMP_DATA/Spy/log_error.txt\",\"/bd0/log_error.txt\")", 12000)).append('\n');
            b.append(app.unit.request("cp(\"/SYSTEM_TMP_DATA/Spy/reboot.txt\",\"/bd0/reboot.txt\")", 12000)).append('\n');
            b.append(app.unit.request("cp(\"/SYSTEM_TMP_DATA/traces.bin\",\"/bd0/traces.bin\")", 30000)).append('\n');
            b.append("ll /bd0:\n").append(app.unit.request("ll(\"/bd0\",1)", 10000));
            final String t = b.toString();
            app.ui.post(() -> {
                app.showText("Loguri pe stick", t);
                app.log("[logs-stick] " + t.replace('\n', ' '));
            });
        }));
    }

    /** Citeste un fisier text de pe unitate prin open/read/printf din interpretorul vxWorks. */
    private String dumpTextFile(String path, int max) {
        StringBuilder b = new StringBuilder();
        b.append("== ").append(path).append(" ==\n");
        try {
            String r = app.unit.request("fd=open(\"" + path + "\",0,0)", 5000);
            int fd = lastValue(r);
            if (fd < 0) {
                b.append("nu pot deschide: ").append(r.trim()).append('\n');
                return b.toString();
            }
            r = app.unit.request("pbuf=malloc(" + (max + 1) + ")", 5000);
            if (lastValue(r) == 0) {
                b.append("malloc a esuat.\n");
                app.unit.request("close(fd)", 4000);
                return b.toString();
            }
            r = app.unit.request("n=read(fd,pbuf," + max + ")", 8000);
            int n = lastValue(r);
            if (n <= 0) {
                b.append("read: ").append(r.trim()).append('\n');
                app.unit.request("close(fd)", 4000);
                return b.toString();
            }
            app.unit.request("pbuf[" + n + "]=0", 4000);
            String text = app.unit.request("printf(\"%s\",pbuf)", 15000);
            b.append(text);
            if (!text.endsWith("\n")) b.append('\n');
            app.unit.request("close(fd)", 4000);
        } catch (Exception e) {
            b.append("eroare: ").append(e).append('\n');
        }
        b.append('\n');
        return b.toString();
    }

    private static int lastValue(String s) {
        if (s == null) return -1;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("value = (-?\\d+)").matcher(s);
        int v = -1;
        while (m.find()) v = Integer.parseInt(m.group(1));
        return v;
    }

    private void confirmProxy(final boolean on) {
        final String ip = Net.panIp();
        if (on && ip == null) { app.toast("Nu ai IP PAN; porneste tethering-ul."); return; }
        final String val = on ? ip + ":8080" : "";
        new android.app.AlertDialog.Builder(app)
                .setTitle(on ? "Proxy portal pe telefon" : "Sterge proxy portal")
                .setMessage(on
                        ? "Scriu internet.URL_Proxy = " + val + " si salvez baza.\n\n"
                        + "Browserul unitatii va trimite cererile catre serverul local."
                        : "Golesc internet.URL_Proxy si salvez baza.")
                .setPositiveButton("Da", (d, w) -> writeProxy(val))
                .setNegativeButton("Nu", null)
                .show();
    }

    private void writeProxy(final String val) {
        app.connectUnit(() -> app.pool.execute(() -> {
            String cmd = "taskSpawn(\"tProxy" + (System.currentTimeMillis() % 100000)
                    + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_Proxy\", \""
                    + val + "\", 0)";
            StringBuilder b = new StringBuilder();
            b.append("URL_Proxy = ").append(val.isEmpty() ? "(gol)" : val).append('\n')
                    .append(cmd).append("\n\n")
                    .append(app.unit.requestOutput(cmd, null, 1500, 10000));
            String save = app.saveDbSync("up_config");
            b.append("\nsave: ").append(save.replace('\n', ' '));
            final String t = b.toString();
            app.ui.post(() -> {
                app.showText("Proxy portal", t);
                app.log("[proxy] " + t.replace('\n', ' '));
            });
        }));
    }


    private void probeServices() {
        final String h = app.unitIp;
        if (h == null || h.isEmpty()) { app.toast("Nu stiu IP-ul unitatii."); return; }
        app.pool.execute(() -> {
            StringBuilder b = new StringBuilder();
            b.append("Host: ").append(h).append("\n\n");
            for (int p : new int[]{2000, 3333, 20000}) {
                String r = Net.probe(h, p, 3500);
                boolean open = !r.startsWith("Eroare");
                b.append("== ").append(p).append(open ? " DESCHIS" : " inchis").append(" ==\n")
                        .append(r).append("\n\n");
            }
            final String t = b.toString();
            app.ui.post(() -> { app.showText("Servicii unitate", t); app.log("[probe-svc] " + t.replace('\n', ' ')); });
        });
    }

    private void confirmWelcome(final boolean on) {
        final String ip = Net.panIp();
        if (on && ip == null) { app.toast("Nu ai IP PAN; porneste tethering-ul."); return; }
        final String val = on ? "http://" + ip + ":8080" + pagePath() : "";
        new android.app.AlertDialog.Builder(app)
                .setTitle(on ? "Pagina de start pe telefon" : "Sterge pagina de start")
                .setMessage(on
                        ? "Scriu internet.URL_Welcome_Page = " + val + " si salvez baza.\n\n"
                        + "Deschide browserul unitatii dupa aceea."
                        : "Golesc internet.URL_Welcome_Page si salvez baza.")
                .setPositiveButton("Da", (d, w) -> writeWelcome(val))
                .setNegativeButton("Nu", null)
                .show();
    }

    private void writeWelcome(final String val) {
        app.connectUnit(() -> app.pool.execute(() -> {
            String cmd = "taskSpawn(\"tWelc" + (System.currentTimeMillis() % 100000)
                    + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_Welcome_Page\", \""
                    + val + "\", 0)";
            StringBuilder b = new StringBuilder();
            b.append("URL_Welcome_Page = ").append(val.isEmpty() ? "(gol)" : val).append('\n')
                    .append(cmd).append("\n\n")
                    .append(app.unit.requestOutput(cmd, null, 1500, 10000));
            b.append("\nsave: ").append(app.saveDbSync("up_config").replace('\n', ' '));
            final String t = b.toString();
            app.ui.post(() -> {
                app.showText("Pagina start", t);
                app.log("[welcome] " + t.replace('\n', ' '));
            });
        }));
    }

    private void directPortal() {
        final String ip = app.pageIp();
        if (ip == null) { app.toast("Nu am IP pentru pagina."); return; }
        app.connectUnit(() -> app.pool.execute(() -> {
            String url = "http://" + ip + ":8080" + pagePath() + (isWide() && isUnitStyle() ? "?wide=1" : "");
            StringBuilder b = new StringBuilder();
            b.append("URL_PSA_portal = ").append(url).append('\n');
            b.append(app.unit.request("taskSpawn(\"tDir" + (System.currentTimeMillis() % 100000)
                    + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", \""
                    + url + "\", 0)", 10000)).append('\n');
            b.append("save: ").append(app.saveDbSync("up_config").replace('\n', ' '));
            final String t = b.toString();
            app.ui.post(() -> {
                app.showText("Portal direct la server", t + "\n\nRedeschide Internet pe unitate.");
                app.log("[portal-direct] " + t.replace('\n', ' '));
            });
        }));
    }


    private void installFromStick() {
        app.connectUnit(() -> app.pool.execute(() -> {
            StringBuilder b = new StringBuilder();
            b.append(app.unit.request("mkdir(\"/USER_DATA/internet_user\")", 5000)).append('\n');
            b.append("cp: ").append(app.unit.request("cp(\"/bd0/our.html\",\"/USER_DATA/internet_user/our.html\")", 15000)).append('\n');
            b.append("ll: ").append(app.unit.request("ll(\"/USER_DATA/internet_user\",1)", 8000)).append('\n');
            b.append(app.unit.request("taskSpawn(\"tUrl" + (System.currentTimeMillis() % 100000)
                    + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", "
                    + "\"/USER_DATA/internet_user/our.html\", 0)", 10000)).append('\n');
            b.append("save: ").append(app.saveDbSync("up_config").replace('\n', ' '));
            final String t = b.toString();
            app.ui.post(() -> {
                app.showText("our.html de pe stick", t + "\n\nRedeschide Internet pe unitate.");
                app.log("[portal-stick] " + t.replace('\n', ' '));
            });
        }));
    }

    private void replacePortal() {
        final String ip = Net.panIp();
        if (ip == null) { app.toast("Nu ai IP PAN; porneste tethering-ul."); return; }
        app.connectUnit(() -> app.pool.execute(() -> {
            StringBuilder b = new StringBuilder();
            b.append("mkdir: ").append(app.unit.request("mkdir(\"/USER_DATA/internet_user\")", 5000)).append('\n');
            b.append("open: ").append(app.unit.request("f=fopen(\"/USER_DATA/internet_user/our.html\",\"w\")", 5000)).append('\n');
            String html = localPage(ip);
            int chunk = 120;
            for (int k = 0; k < html.length(); k += chunk) {
                String part = html.substring(k, Math.min(html.length(), k + chunk));
                part = part.replace("\\", "\\\\").replace("\"", "\\\"").replace("%", "%%")
                        .replace("\r", "").replace("\n", "\\n");
                app.unit.request("fprintf(f,\"" + part + "\")", 8000);
            }
            b.append("scris in ").append((html.length() + chunk - 1) / chunk).append(" bucati").append('\n');
            b.append("close: ").append(app.unit.request("fclose(f)", 5000)).append('\n');
            b.append("set: ").append(app.unit.request("taskSpawn(\"tUrl" + (System.currentTimeMillis() % 100000)
                    + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", "
                    + "\"/USER_DATA/internet_user/our.html\", 0)", 10000)).append('\n');
            b.append("save: ").append(app.saveDbSync("up_config").replace('\n', ' '));
            final String t = b.toString();
            app.ui.post(() -> {
                app.showText("Portal inlocuit", t + "\n\nRedeschide Internet pe unitate (sau reboot).");
                app.log("[portal-custom] " + t.replace('\n', ' '));
            });
        }));
    }

    private TextView panText;
    private static final String CONN_TMP = "/SYSTEM_TMP_DATA/user_data/sqlite/connectivity.sqlite";
    private static final String CONN_USER = "/USER_DATA/user_data/sqlite/connectivity.sqlite";
    private static final String[] DEV_LABELS = {"USB 3G", "USB WiFi", "Bluetooth DUN", "Bluetooth PAN", "USB CDC"};

    /** isqlite(cale, sql) prin telnet; marcatorul ZZEND arata sfarsitul. Pe thread-ul worker. */
    private String isql(String path, String sql) {
        String cmd = "taskSpawn(\"tCn" + (System.currentTimeMillis() % 100000)
                + "\", 100, 0, 30000, 0x01074ac0, \"" + path + "\", \"" + sql
                + "; SELECT 'Z'||'ZEND'\", 0)";
        return app.unit.requestUntil(cmd, "ZZEND", 12000);
    }

    /** Randuri device_type|priority|roaming|usability -> text citibil, ordonat dupa prioritate. */
    private String devicesText(String out) {
        java.util.List<int[]> rows = new java.util.ArrayList<>();
        for (String ln : out.split("\n")) {
            String[] p = ln.trim().split("\\|", -1);
            if (p.length != 4) continue;
            try {
                rows.add(new int[]{Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()),
                        Integer.parseInt(p[2].trim()), Integer.parseInt(p[3].trim())});
            } catch (NumberFormatException ignored) { }
        }
        if (rows.isEmpty()) return "(nu am primit randuri) " + out.replace('\n', ' ').trim();
        java.util.Collections.sort(rows, (a, b) -> a[1] - b[1]);
        StringBuilder b = new StringBuilder();
        for (int[] r : rows) {
            b.append("  prioritate ").append(r[1]).append("  ")
                    .append(r[0] >= 0 && r[0] < DEV_LABELS.length ? DEV_LABELS[r[0]] : "tip " + r[0])
                    .append(r[3] == 1 ? "" : "  (dezactivat)").append('\n');
        }
        return b.toString();
    }

    private static final String SEL_DEV = "SELECT device_type,priority,roaming,usability FROM devices ORDER BY priority";

    private void readPan() {
        app.connectUnit(() -> app.pool.execute(() -> {
            final String live = devicesText(isql(CONN_TMP, SEL_DEV));
            final String t = "Live (/SYSTEM_TMP_DATA):\n" + live
                    + "(baza din /USER_DATA nu se citeste: nu are tabela 'devices' si crapa ClientMgr)";
            app.log("[pan-read] " + t.replace('\n', ' '));
            app.ui.post(() -> { if (panText != null) panText.setText(t); });
        }));
    }

    private void confirmPan(final boolean panFirst) {
        new android.app.AlertDialog.Builder(app)
                .setTitle(panFirst ? "PAN primul" : "DUN primul")
                .setMessage("Scriu prioritatile in tabelul devices din baza connectivity live, apoi o salvez cu "
                        + "functia oficiala a unitatii (doDbMgrSave) si citesc inapoi ca sa verific. Dupa aceea da reboot.")
                .setPositiveButton("Scrie", (d, w) -> writePan(panFirst))
                .setNegativeButton("Anuleaza", null)
                .show();
    }

    private void writePan(final boolean panFirst) {
        final String sql = panFirst
                ? "UPDATE devices SET priority=0 WHERE device_type=3; UPDATE devices SET priority=3 WHERE device_type=2"
                : "UPDATE devices SET priority=0 WHERE device_type=2; UPDATE devices SET priority=3 WHERE device_type=3";
        app.connectUnit(() -> app.pool.execute(() -> {
            StringBuilder b = new StringBuilder();
            // scriem DOAR in copia live; salvarea in /USER_DATA o face functia oficiala doDbMgrSave
            String w = isql(CONN_TMP, sql);
            boolean bad = w.contains("SQL error") || w.contains("unknown symbol") || w.contains("cannot")
                    || w.contains("not a database");
            final String NL = System.getProperty("line.separator", "\n");
            b.append("Scriere live: ").append(bad ? w.replace(NL, " ").trim() : "ok").append(NL);
            String live = devicesText(isql(CONN_TMP, SEL_DEV));
            b.append(live);
            if (bad) {
                b.append(NL).append("Nu am salvat nimic (scrierea a esuat).");
            } else {
                String sv = app.saveDbSync("connectivity");
                b.append(NL).append("Salvare (doDbMgrSave connectivity): ")
                        .append(sv.replace(NL, " ").trim()).append(NL);
                b.append("(nu citesc /USER_DATA: lipseste tabela devices)");
            }
            final String t = b.toString();
            app.log("[pan-write] " + t.replace(NL, " "));
            app.ui.post(() -> {
                if (panText != null) panText.setText(t);
                app.showText(panFirst ? "PAN primul" : "DUN primul",
                        t + NL + "Daca valorile salvate arata ordinea dorita, da reboot unitatii.");
            });
        }));
    }

    private boolean isUnitStyle() { return "unit".equals(app.prefs.getString("page_style", "classic")); }

    private String styleLabel() {
        return "Stil pagina: " + (isUnitStyle() ? "Unit (stil unitate)" : "Clasic") + "  - apasa ca sa schimbi";
    }

    private boolean isWide() { return app.prefs.getBoolean("page_wide", false); }

    private String wideLabel() {
        return "Layout unit: " + (isWide() ? "LAT (x=8, cu butonul din stanga)" : "NORMAL (x=56)") + "  - apasa ca sa schimbi";
    }

    private String pagePath() { return isUnitStyle() ? "/unit.html" : "/dashboard.html"; }

    /** Pagina locala = aceeasi pagina servita de telefon, cu API-ul pe IP fix. */
    private String localPage(String ip) {
        try {
            java.io.InputStream in = app.getAssets().open(isUnitStyle() ? "portal/unit.html" : "portal/dashboard.html");
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            String html = bo.toString("UTF-8");
            if (ip == null || ip.trim().isEmpty()) ip = "10.165.237.41";
            String out = html.replaceAll("var B='[^']*';", "var B='http://" + ip + ":8080';");
            out = out.replaceAll("var PB=\\d+;", "var PB=" + (isUnitStyle() ? UNIT_BUILD : PAGE_BUILD) + ";");
            out = out.replaceAll("var TOPP=\\d+;", "var TOPP=" + app.topOffset() + ";");
            out = out.replaceAll("var LEFTP=\\d+;", "var LEFTP=" + app.leftOffset() + ";");
            out = out.replaceAll("var BOTP=\\d+;", "var BOTP=" + app.bottomOffset() + ";");
            out = out.replaceAll("var RIGHTP=\\d+;", "var RIGHTP=" + app.rightOffset() + ";");
            if (isUnitStyle() && isWide()) out = WideLayout.apply(out).replace("var WIDE=0;", "var WIDE=1;");
            return out;
        } catch (Exception e) {
            return "<html><body>Eroare pagina: " + e + "</body></html>";
        }
    }


    private void diagPortal() {
        final String ip = Net.panIp();
        if (ip == null) { app.toast("Nu ai IP PAN; porneste tethering-ul."); return; }
        app.connectUnit(() -> app.pool.execute(() -> {
            String url = "http://" + ip + ":8080/diag.html";
            StringBuilder b = new StringBuilder();
            b.append("URL_PSA_portal = ").append(url).append('\n');
            b.append(app.unit.request("taskSpawn(\"tDiag" + (System.currentTimeMillis() % 100000)
                    + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", \""
                    + url + "\", 0)", 10000)).append('\n');
            b.append("save: ").append(app.saveDbSync("up_config").replace('\n', ' '));
            final String t = b.toString();
            app.ui.post(() -> {
                app.showText("Portal DIAG", t + "\n\nRedeschide Internet si fa poza ecranului.");
                app.log("[portal-diag] " + t.replace('\n', ' '));
            });
        }));
    }


    private void restorePortal() {
        app.connectUnit(() -> app.pool.execute(() -> {
            StringBuilder b = new StringBuilder();
            b.append("set: ").append(app.unit.request("taskSpawn(\"tUrl" + (System.currentTimeMillis() % 100000)
                    + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", "
                    + "\"/SYSTEM/internet_default/portal/index.html\", 0)", 10000)).append('\n');
            b.append("save: ").append(app.saveDbSync("up_config").replace('\n', ' '));
            final String t = b.toString();
            app.ui.post(() -> {
                app.showText("Portal original", t + "\n\nRedeschide Internet pe unitate.");
                app.log("[portal-restore] " + t.replace('\n', ' '));
            });
        }));
    }

    private void testWifi() {
        app.connectUnit(() -> app.pool.execute(() -> {
            StringBuilder b = new StringBuilder();
            b.append("lkup UsbWifiScanNetworks:\n")
                    .append(app.unit.request("lkup(\"UsbWifiScanNetworks\")", 8000)).append('\n');
            b.append("UsbWifiScanNetworks():\n")
                    .append(app.unit.request("UsbWifiScanNetworks()", 20000)).append('\n');
            b.append("lkup UsbWifiTest:\n")
                    .append(app.unit.request("lkup(\"UsbWifiTest\")", 8000)).append('\n');
            b.append("UsbWifiTest():\n")
                    .append(app.unit.request("UsbWifiTest()", 12000));
            final String text = b.toString();
            app.ui.post(() -> {
                app.showText("Test USB WiFi", text);
                app.log("[wifi] " + text);
            });
        }));
    }

    private void quick() {        final String[][] cmds = {
                {"version", "Versiune vxWorks"},
                {"ifconfig", "Interfete retea"},
                {"devs", "Dispozitive"},
                {"ls(\"/USER_DATA/user_data/sqlite\",1)", "Baze SQLite"},
                {"ll(\"/sdhc:0\",1)", "Harti"},
                {"memShow", "Memorie"},
                {"i", "Taskuri"},
        };
        String[] labels = new String[cmds.length];
        for (int i = 0; i < cmds.length; i++) labels[i] = cmds[i][1] + "   ·   " + cmds[i][0];
        new android.app.AlertDialog.Builder(app)
                .setTitle("Comenzi rapide")
                .setItems(labels, (d, w) -> {
                    if (!app.unit.isConnected()) { app.toast("Nu esti conectat."); return; }
                    app.sendCmd(cmds[w][0]);
                }).show();
    }
}
