package ro.smegprobe;

import android.graphics.Color;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Tab Setari: mod simplu (pe categorii, limbaj de utilizator) si mod tehnic (toate cheile UP_Keys). */
final class SettingsTab {
    private static final String[][] ESSENTIAL = {
            {"internet", "Web_active", "Browser web"},
            {"internet", "PSA_portal_active", "Portal PSA"},
            {"internet", "Smartapps", "Aplicatii Smart"},
            {"internet", "Wifi_active", "WiFi USB"},
            {"BT_data", "m_activation", "Bluetooth"},
            {"BT_data", "m_visibility", "Vizibil la imperechere"},
            {"AAS", "AAS_Front_Present", "Camera fata"},
            {"AAS", "AAS_Rear_Present", "Camera spate"},
            {"navigation", "Diag_SpeedLimit_Activation", "Limita de viteza"},
            {"navigation", "Diag_SpeedTrap_Activation", "Alerta radare"},
            {"clock", "Clock_Display", "Ceas afisat"},
            {"map", "DRM", "Harta activata"},
            {"tuner_DAB", "DAB", "Radio DAB"},
            {"audio", "Audio_export_conf", "Ieșire audio"},
    };

    private static final String[][] CATEGORIES = {
            {"Internet & aplicatii", "internet"},
            {"Bluetooth & telefon", "BT_data", "phone", "repertory", "EC_NR_data"},
            {"Navigatie & trafic", "navigation", "map", "TMC", "TMC_Auto"},
            {"Afișaj, sunet & radio", "display", "display_configuration", "audio", "clock", "tuner", "tuner_DAB"},
            {"Vehicul, limite & parcare", "vehicle_configuration", "Air_conditioning", "AAS", "trip_computer", "general", "drive"},
            {"Sistem & telecodare", "supervisor", "VAN", "diag", "menus"},
    };

    private final MainActivity app;
    private ScrollView root;
    private LinearLayout box, content;
    private TextView sourceView, summaryView, sourceNote;
    private EditText filter;
    private TextView modeButton;
    private ProgressBar liveProgress;
    private TextView liveStatus, liveButton;
    private boolean liveReading;
    private final Map<String, Db.Setting> staged = new LinkedHashMap<>();
    private final Map<String, String> stagedRaw = new LinkedHashMap<>();
    // Valoarea din .sqlite incarcat si valoarea citita din unitate, pentru colorare.
    private final Map<String, String> baseRaw = new LinkedHashMap<>();
    private final Map<String, String> liveRaw = new LinkedHashMap<>();
    private Db.Snap baseSnap;
    private TextView saveButton;
    private Db.Snap snap;
    private boolean technical;
    private String query = "";
    private final Map<String, Boolean> expanded = new LinkedHashMap<>();

    SettingsTab(MainActivity a) { app = a; }

    View view() {
        if (root != null) return root;
        root = new ScrollView(app);
        root.setFillViewport(true);
        box = Ui.box(app, true);
        Ui.pad(box, app, 14, 14, 14, 28);
        root.addView(box);

        LinearLayout top = Ui.card(app);
        top.addView(Ui.title(app, "Setarile unitatii"));
        sourceView = Ui.text(app, "Se citeste automat din SMEG+...", 12.5f, Ui.MUTED, false);
        top.addView(sourceView);
        summaryView = Ui.text(app, "", 12.5f, Ui.TEXT, false);
        summaryView.setLineSpacing(0, 1.25f);
        Ui.pad(summaryView, app, 0, 8, 0, 0);
        top.addView(summaryView);
        top.addView(Ui.text(app, "Albastru/verde = valoarea din baza  ·  "
                + "portocaliu = modificat, nesalvat  ·  violet = diferă de baza .sqlite",
                11, Ui.MUTED, false));

        LinearLayout btns = Ui.row(app);
        TextView reload = Ui.buttonSoft(app, "Reincarca snapshot", () -> {
            app.log("[setari] reincarc snapshot-ul.");
            app.reloadSnapshot();
            app.toast("Se reincarca...");
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(-1, -2);
        l1.setMargins(0, Ui.dp(app, 10), 0, 0);
        btns.addView(reload, l1);
        top.addView(btns);

        liveButton = Ui.button(app, "Reincarca toate setarile (din baza locala)", () -> {
            app.reloadSnapshot();
            app.toast("Lista reincarcata din baza locala.");
        });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
        llp.setMargins(0, Ui.dp(app, 8), 0, 0);
        liveButton.setLayoutParams(llp);
        top.addView(liveButton);

        TextView loadDb = Ui.buttonSoft(app, "Incarca baza .sqlite (load)", () -> app.pickDb());
        LinearLayout.LayoutParams ldbp = new LinearLayout.LayoutParams(-1, -2);
        ldbp.setMargins(0, Ui.dp(app, 8), 0, 0);
        loadDb.setLayoutParams(ldbp);
        top.addView(loadDb);

        saveButton = Ui.button(app, "Salveaza pe unitate", this::saveDraft);
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(-1, -2);
        svlp.setMargins(0, Ui.dp(app, 8), 0, 0);
        saveButton.setLayoutParams(svlp);
        top.addView(saveButton);

        TextView readAll = Ui.buttonSoft(app, "Citeste setarile principale (max 20)", this::readAllLive);
        LinearLayout.LayoutParams ralp = new LinearLayout.LayoutParams(-1, -2);
        ralp.setMargins(0, Ui.dp(app, 8), 0, 0);
        readAll.setLayoutParams(ralp);
        top.addView(readAll);

        liveProgress = new ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
        liveProgress.setMax(100);
        if (Build.VERSION.SDK_INT >= 21)
            liveProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, Ui.dp(app, 7));
        plp.setMargins(0, Ui.dp(app, 8), 0, 4);
        liveProgress.setLayoutParams(plp);
        liveProgress.setVisibility(View.GONE);
        top.addView(liveProgress);

        liveStatus = Ui.text(app, "", 11.5f, Ui.MUTED, false);
        liveStatus.setVisibility(View.GONE);
        top.addView(liveStatus);

        sourceNote = Ui.text(app, "Aici vezi TOATE setarile cunoscute din baza locala. "
                + "Cand deschizi o setare, citim LIVE doar cheia aceea din unitate (o comanda mica). "
                + "Nu citim tot deodata. Doar citire.",
                11.5f, Ui.MUTED, false);
        Ui.pad(sourceNote, app, 0, 10, 0, 0);
        top.addView(sourceNote);
        box.addView(top);

        filter = new EditText(app);
        filter.setHint("Cauta o setare (ex. camera, Bluetooth, limita)");
        filter.setSingleLine();
        filter.setTextSize(14);
        filter.setTextColor(Ui.TEXT);
        filter.setHintTextColor(Ui.MUTED);
        filter.setBackground(Ui.round(Color.WHITE, 11, Ui.LINE, app));
        Ui.pad(filter, app, 12, 10, 12, 10);
        filter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.US);
                render();
            }
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, -2);
        flp.setMargins(0, 0, 0, Ui.dp(app, 10));
        filter.setLayoutParams(flp);
        box.addView(filter);

        content = Ui.box(app, true);
        box.addView(content);

        if (snap != null) setSnap(snap);
        else render();
        return root;
    }

    void setSnap(Db.Snap s) {
        snap = s;
        if (s != baseSnap) captureBase(s);
        if (sourceView == null) return;
        sourceView.setText(s.label + " · " + s.settings.size() + " chei");
        if (sourceNote != null)
            sourceNote.setText("Modul simplu: " + countLabeled() + " setari explicate din " + s.settings.size()
                    + ". Apasa pe o setare: citim LIVE doar cheia aceea si poti edita.");
        render();
    }

    private static String keyOf(Db.Setting s) {
        return s.db + "." + s.section + "." + s.name;
    }

    private static String rawOf(Db.Setting s) {
        return s.type == 2 ? (s.on ? "DA" : "NU") : (s.value == null ? "" : s.value.trim());
    }

    private void captureBase(Db.Snap s) {
        baseSnap = s;
        baseRaw.clear();
        liveRaw.clear();
        for (Db.Setting x : s.settings) baseRaw.put(keyOf(x), rawOf(x));
    }

    /** Valoarea prietenoasa pentru o valoare bruta (eticheta din combo, Pornit/Oprit). */
    private static String friendly(Db.Setting s, String raw) {
        if (raw == null) return "";
        if (s.type == 2) {
            String t = raw.trim();
            boolean on = t.equals("1") || t.equalsIgnoreCase("DA") || t.equalsIgnoreCase("Pornit")
                    || t.equalsIgnoreCase("Activat");
            return on ? "Activat" : "Dezactivat";
        }
        String[][] opts = Labels.dropdown(s.section, s.name);
        if (opts != null)
            for (String[] o : opts) if (o[1].equals(raw.trim())) return o[0];
        return Labels.friendlyRaw(s.section, s.name, raw);
    }

    /** 0 = ca in baza, 1 = difera de baza (citit live), 2 = modificat nesalvat. */
    private int stateOf(Db.Setting s) {
        String k = keyOf(s);
        if (stagedRaw.containsKey(k)) return 2;
        String live = liveRaw.get(k);
        String base = baseRaw.get(k);
        if (live != null && base != null && !live.equals(base)) return 1;
        return 0;
    }

    private String shownValue(Db.Setting s) {
        String k = keyOf(s);
        String pending = stagedRaw.get(k);
        if (pending != null) return friendly(s, pending);
        String live = liveRaw.get(k);
        if (live != null) return friendly(s, live);
        return Labels.displayValue(s);
    }

    private int countLabeled() {
        int n = 0;
        for (Db.Setting s : snap.settings) if (Labels.hasLabel(s.section, s.name)) n++;
        return n;
    }

    void setExternal(Db.Snap s) {
        snap = s;
        if (s != baseSnap) captureBase(s);
        if (sourceView == null) return;
        sourceView.setText(s.label + " · " + s.settings.size() + " setari");
        if (sourceNote != null) sourceNote.setText(s.notes.isEmpty()
                ? "Fisier incarcat manual. Doar citire." : s.notes.get(0));
        render();
    }

    void setTechnical(boolean on) {
        technical = on;
        if (root != null) {
            render();
            root.post(() -> root.smoothScrollTo(0, 0));
        }
    }

    boolean isTechnical() { return technical; }

    // ---------- randare ----------

    private void render() {
        if (content == null) return;
        final int keepY = root == null ? 0 : root.getScrollY();
        content.removeAllViews();
        if (snap == null) {
            content.addView(Ui.subtitle(app, "Se incarca bazele din aplicatie..."));
            return;
        }
        summaryView.setText(summaryText());
        if (modeButton != null) modeButton.setText(technical ? "Mod simplu" : "Mod tehnic");
        if (technical) {
            renderTechnical();
        } else {
            renderSimple();
        }
        if (root != null && keepY > 0) root.post(() -> root.scrollTo(0, keepY));
    }

    private String summaryText() {
        int on = 0, off = 0;
        for (String[] e : ESSENTIAL) {
            Db.Setting s = snap.find(e[0], e[1]);
            if (s == null) continue;
            if (Labels.isBinary(s) ? Labels.isOn(s) : isNonZero(s.value)) on++;
            else off++;
        }
        return on + " activate  ·  " + off + " dezactivate";
    }

    private static boolean isNonZero(String v) {
        try { return Integer.parseInt(v.trim()) != 0; } catch (Exception e) { return false; }
    }

    private void renderSimple() {
        if (!query.isEmpty()) {
            List<Db.Setting> results = new ArrayList<>();
            for (Db.Setting s : snap.settings)
                if (visible(s) && matches(s) && !results.contains(s)) results.add(s);
            content.addView(resultCard("Rezultate", results));
            return;
        }

        content.addView(essentialCard());
        for (String[] cat : CATEGORIES) {
            List<String> sections = new ArrayList<>();
            for (int i = 1; i < cat.length; i++) sections.add(cat[i]);
            if (countVisible(sections) == 0) continue;
            content.addView(categoryCard(cat[0], sections));
        }
    }

    private boolean visible(Db.Setting s) {
        if (technical)
            return Labels.isConfig(s.section, s.name) && !Labels.isCommercial(s.section, s.name);
        return Labels.isCommercial(s.section, s.name);
    }

    int countTechnical() {
        int n = 0;
        for (Db.Setting s : snap.settings)
            if (Labels.isConfig(s.section, s.name) && !Labels.isCommercial(s.section, s.name)) n++;
        return n;
    }

    private int countVisible(List<String> sections) {
        int n = 0;
        for (String sec : sections)
            for (Db.Setting s : snap.settings)
                if (s.section.equals(sec) && visible(s)) n++;
        return n;
    }

    private void addTechnicalLink() {
        TextView link = Ui.buttonSoft(app, "Arata setarile tehnice (" + countTechnical() + ")", () -> {
            technical = true;
            render();
            if (root != null) root.post(() -> root.smoothScrollTo(0, 0));
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, Ui.dp(app, 4), 0, Ui.dp(app, 4));
        link.setLayoutParams(lp);
        content.addView(link);
        content.addView(Ui.subtitle(app, "Modul tehnic afiseaza cheile brute UP_Keys, asa cum le foloseste unitatea."));
    }

    private LinearLayout essentialCard() {
        LinearLayout card = Ui.card(app);
        card.addView(Ui.title(app, "Functii principale"));
        for (String[] e : ESSENTIAL) {
            Db.Setting s = snap.find(e[0], e[1]);
            if (s == null || !Labels.isCommercial(s.section, s.name)) continue;
            card.addView(row(s, true));
        }
        return card;
    }

    private LinearLayout categoryCard(String title, List<String> sections) {
        final String key = "cat:" + title;
        boolean open = Boolean.TRUE.equals(expanded.get(key));
        LinearLayout card = Ui.card(app);

        LinearLayout header = Ui.row(app);
        header.setClickable(true);
        header.setFocusable(true);
        header.setBackground(Ui.round(open ? Ui.ACCENT_SOFT : Ui.BG, 9, app));
        Ui.pad(header, app, 10, 9, 10, 9);

        LinearLayout col = Ui.box(app, true);
        col.addView(Ui.text(app, title, 14.5f, Ui.TEXT, true));
        String help = Labels.sectionHelp(sections.get(0));
        int count = countVisible(sections);
        col.addView(Ui.text(app, help.isEmpty() ? count + " setari" : help, 11.5f, Ui.MUTED, false));
        header.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(Ui.chip(app, String.valueOf(count), Ui.MUTED, Ui.OFF_SOFT));
        card.addView(header);

        if (open) {
            card.addView(Ui.gap(app, 4));
            for (String sec : sections) {
                List<Db.Setting> rows = new ArrayList<>();
                for (Db.Setting s : snap.settings) if (s.section.equals(sec) && visible(s)) rows.add(s);
                if (rows.isEmpty()) continue;
                if (sections.size() > 1)
                    card.addView(Ui.sectionLabel(app, Labels.sectionTitle(sec)));
                for (Db.Setting s : rows) card.addView(row(s, false));
            }
        }
        header.setOnClickListener(v -> {
            expanded.put(key, !open);
            render();
        });
        return card;
    }

    private LinearLayout resultCard(String title, List<Db.Setting> results) {
        LinearLayout card = Ui.card(app);
        card.addView(Ui.title(app, title + " (" + results.size() + ")"));
        if (results.isEmpty()) {
            card.addView(Ui.subtitle(app, "Nicio setare explicata pentru cautarea ta. Incearca modul tehnic."));
            return card;
        }
        for (Db.Setting s : results) card.addView(row(s, false));
        return card;
    }

    private void renderTechnical() {
        LinearLayout banner = Ui.card(app);
        banner.setBackground(Ui.round(Ui.WARN_SOFT, 12, Ui.WARN, app));
        banner.addView(Ui.text(app, "Setari avansate (debug)", 15, Ui.WARN, true));
        banner.addView(Ui.text(app, "Setari de configurare care nu sunt in documentatia oficiala. "
                + "Volumul, profilurile si starea interna sunt ascunse.", 12, Ui.MUTED, false));
        TextView back = Ui.buttonSoft(app, "Înapoi la modul simplu", () -> {
            technical = false;
            render();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.setMargins(0, Ui.dp(app, 8), 0, 0);
        back.setLayoutParams(blp);
        banner.addView(back);
        content.addView(banner);

        Map<String, List<Db.Setting>> sections = new LinkedHashMap<>();
        for (Db.Setting s : snap.settings) {
            List<Db.Setting> l = sections.get(s.section);
            if (l == null) { l = new ArrayList<>(); sections.put(s.section, l); }
            l.add(s);
        }
        List<String> preferred = java.util.Arrays.asList("internet", "BT_data", "navigation", "map",
                "display", "audio", "tuner", "general", "vehicle_configuration", "clock",
                "trip_computer", "AAS", "supervisor", "diag");
        List<Map.Entry<String, List<Db.Setting>>> entries = new ArrayList<>(sections.entrySet());
        java.util.Collections.sort(entries, (a, b) -> {
            int ia = preferred.indexOf(a.getKey());
            int ib = preferred.indexOf(b.getKey());
            if (ia < 0) ia = 1000;
            if (ib < 0) ib = 1000;
            if (ia != ib) return ia - ib;
            return a.getKey().compareTo(b.getKey());
        });
        int shown = 0;
        for (Map.Entry<String, List<Db.Setting>> e : entries) {
            String sec = e.getKey();
            List<Db.Setting> rows = new ArrayList<>();
            for (Db.Setting s : e.getValue()) if (visible(s) && matches(s)) rows.add(s);
            if (rows.isEmpty()) continue;
            shown += rows.size();
            content.addView(technicalSection(sec, rows));
        }
        if (shown == 0) content.addView(Ui.subtitle(app, "Nicio setare nu corespunde filtrului."));
    }

    private LinearLayout technicalSection(final String sec, List<Db.Setting> rows) {
        final String key = "tech:" + sec;
        boolean open = !query.isEmpty() || Boolean.TRUE.equals(expanded.get(key));
        LinearLayout card = Ui.card(app);
        LinearLayout header = Ui.row(app);
        header.setClickable(true);
        header.setFocusable(true);
        header.setBackground(Ui.round(open ? Ui.ACCENT_SOFT : Ui.BG, 9, app));
        Ui.pad(header, app, 10, 8, 10, 8);
        LinearLayout col = Ui.box(app, true);
        col.addView(Ui.text(app, Labels.sectionTitle(sec), 14, Ui.TEXT, true));
        col.addView(Ui.text(app, rows.size() + " setari", 11.5f, Ui.MUTED, false));
        header.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(Ui.chip(app, open ? "−" : "+", Ui.MUTED, Ui.OFF_SOFT));
        card.addView(header);
        if (open) {
            card.addView(Ui.gap(app, 4));
            for (Db.Setting s : rows) card.addView(row(s, false));
        }
        header.setOnClickListener(v -> {
            expanded.put(key, !open);
            render();
        });
        return card;
    }

    private boolean matches(Db.Setting s) {
        if (query.isEmpty()) return true;
        String t = (s.section + " " + s.name + " " + Labels.label(s.section, s.name) + " "
                + Labels.help(s.section, s.name, s.desc) + " " + Labels.value(s) + " " + s.value)
                .toLowerCase(Locale.US);
        return t.contains(query);
    }

    private View row(final Db.Setting s, boolean essential) {
        LinearLayout row = new LinearLayout(app);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        Ui.pad(row, app, 2, 8, 2, 8);
        row.setClickable(true);
        row.setFocusable(true);
        final int stRow = stateOf(s);
        if (stRow == 2) row.setBackground(Ui.round(Ui.WARN_SOFT, 9, app));
        else if (stRow == 1) row.setBackground(Ui.round(Ui.DIFF_SOFT, 9, app));

        LinearLayout col = Ui.box(app, true);
        String label = Labels.label(s.section, s.name)
                + (technical && s.idx != 0 ? "[" + s.idx + "]" : "");
        TextView name = Ui.text(app, label, 13.5f, Ui.TEXT, true);
        name.setOnClickListener(v -> showInfo(s));
        col.addView(name);
        if (stRow == 2)
            col.addView(Ui.text(app, "Modificat, nesalvat · baza: "
                    + friendly(s, baseRaw.get(keyOf(s))), 10.5f, Ui.WARN, true));
        else if (stRow == 1)
            col.addView(Ui.text(app, "Diferă de baza .sqlite · baza: "
                    + friendly(s, baseRaw.get(keyOf(s))), 10.5f, Ui.DIFF, true));
        String help = Labels.help(s.section, s.name, s.desc);
        if (!help.isEmpty() && !technical)
            col.addView(Ui.text(app, help, 11.5f, Ui.MUTED, false));
        if (technical && !help.isEmpty())
            col.addView(Ui.text(app, help, 11, Ui.MUTED, false));
        if (!technical && !essential && !query.isEmpty())
            col.addView(Ui.text(app, Labels.sectionTitle(s.section), 10.5f, Ui.OFF, false));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

        if (technical) {
            int state = stateOf(s);
            String val = shownValue(s);
            if (val.length() > 30) val = val.substring(0, 29) + "…";
            int fg, bg;
            if (state == 2) { fg = Ui.WARN; bg = Ui.WARN_SOFT; }
            else if (state == 1) { fg = Ui.DIFF; bg = Ui.DIFF_SOFT; }
            else if (isSwitch(s)) {
                boolean on = effectiveOn(s);
                fg = on ? Ui.OK : Ui.OFF;
                bg = on ? Ui.OK_SOFT : Ui.OFF_SOFT;
            } else {
                fg = Ui.ACCENT;
                bg = Ui.ACCENT_SOFT;
            }
            TextView chip = Ui.chip(app, val, fg, bg);
            chip.setMaxWidth(Ui.dp(app, 140));
            chip.setSingleLine(true);
            chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.setMargins(Ui.dp(app, 8), 0, 0, 0);
            chip.setLayoutParams(clp);
            row.addView(chip);

            TextView info = Ui.chip(app, "i", Ui.ACCENT, Ui.ACCENT_SOFT);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-2, -2);
            ilp.setMargins(Ui.dp(app, 6), 0, 0, 0);
            info.setLayoutParams(ilp);
            info.setOnClickListener(v -> showInfo(s));
            row.addView(info);
        } else {
            if (isSwitch(s)) {
                final boolean on = effectiveOn(s);
                final int st = stateOf(s);
                final android.widget.Switch sw = new android.widget.Switch(app);
                sw.setChecked(on);
                sw.setText(stateText(s, on, st));
                if (st == 2) sw.setTextColor(Ui.WARN);
                else if (st == 1) sw.setTextColor(Ui.DIFF);
                sw.setOnCheckedChangeListener((b, checked) -> {
                    sw.setText(checked ? "Activat" : "Dezactivat");
                    stageChange(s, checked ? "1" : "0", checked ? "Activat" : "Dezactivat");
                });
                row.addView(sw);
            } else {
                int st = stateOf(s);
                String val = shownValue(s);
                if (val.length() > 26) val = val.substring(0, 25) + "…";
                int fg = st == 2 ? Ui.WARN : st == 1 ? Ui.DIFF : Ui.ACCENT;
                int bg = st == 2 ? Ui.WARN_SOFT : st == 1 ? Ui.DIFF_SOFT : Ui.ACCENT_SOFT;
                TextView chip = Ui.chip(app, val, fg, bg);
                chip.setMaxWidth(Ui.dp(app, 150));
                chip.setSingleLine(true);
                chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
                clp.setMargins(Ui.dp(app, 8), 0, 0, 0);
                chip.setLayoutParams(clp);
                row.addView(chip);
                TextView go = Ui.chip(app, "›", Ui.MUTED, Ui.OFF_SOFT);
                row.addView(go);
            }
        }

        row.setOnClickListener(v -> showInfo(s));
        return row;
    }

    /** Switch doar pentru da/nu; orice alta alegere (peste 2 valori) merge in combo. */
    private boolean isSwitch(Db.Setting s) {
        if (s.type == 2 || Labels.isBinary(s)) return true;
        String[][] opts = Labels.dropdown(s.section, s.name);
        if (opts != null && opts.length == 2) {
            String a = opts[0][1], b = opts[1][1];
            return (a.equals("0") && b.equals("1")) || (a.equals("1") && b.equals("0"));
        }
        return false;
    }

    private boolean effectiveOn(Db.Setting s) {
        String k = keyOf(s);
        String v = stagedRaw.get(k);
        if (v == null) v = liveRaw.get(k);
        if (v == null) v = rawOf(s);
        if (v == null) return false;
        v = v.trim();
        return v.equals("1") || v.equalsIgnoreCase("DA") || v.equalsIgnoreCase("Pornit")
                || v.equalsIgnoreCase("Activat")
                || v.equalsIgnoreCase("true");
    }

    private static String stateText(Db.Setting s, boolean on, int state) {
        String base = on ? "Activat" : "Dezactivat";
        if (state == 2) return base + " · nesalvat";
        if (state == 1) return base + " · diferă de bază";
        return base;
    }

    private void readLive() {
        if (liveReading) return;
        if (app.unitIp == null) { app.toast("Cauta intai unitatea (Acasa)."); return; }
        liveReading = true;
        liveButton.setAlpha(0.6f);
        liveProgress.setVisibility(View.VISIBLE);
        liveProgress.setProgress(0);
        liveStatus.setVisibility(View.VISIBLE);
        liveStatus.setText("Conectare la " + app.unitIp + "...");
        final Db.Snap prev = app.snap;
        app.connectUnit(() -> app.pool.execute(() -> {
            final String[][] dbs = {
                    {"up_config", "up_config"},
                    {"up_user", "up_user"},
                    {"up_common", "up_common"},
                    {"up_user_hmi", "up_user_hmi"},
            };
            Map<String, String> texts = new LinkedHashMap<>();
            StringBuilder logb = new StringBuilder();
            int okDbs = 0, parsedTotal = 0;
            for (int i = 0; i < dbs.length; i++) {
                final int step = i;
                app.ui.post(() -> {
                    liveProgress.setProgress(step * 100 / dbs.length);
                    liveStatus.setText("Citesc " + dbs[step][1] + " (" + (step + 1) + "/" + dbs.length + ")...");
                });
                String task = "tLive" + (System.currentTimeMillis() % 100000) + i;
                // doGetUPKey(db, "", "") = SELECT * FROM UP_Keys -> dump complet pe telnet
                String cmd = "taskSpawn(\"" + task + "\", 100, 0, 30000, 0x01114ba4, \""
                        + dbs[i][1] + "\", \"\", \"\")";
                String out = app.unit.requestOutput(cmd, "keys)", 4000, 120000);
                texts.put(dbs[i][0], out);
                int parsed = countEntries(out);
                int expected = expectedEntries(out);
                if (parsed > 0) okDbs++;
                parsedTotal += parsed;
                logb.append("[").append(dbs[i][0]).append("] ")
                        .append(out.length()).append(" B, ").append(parsed)
                        .append("/").append(expected).append(" chei\n");
                app.log("[live] " + dbs[i][0] + ": " + parsed + "/" + expected + " chei");
            }
            final int okDbsFinal = okDbs;
            final int parsedTotalFinal = parsedTotal;
            final String logs = logb.toString();
            String label = "Live din unitate · "
                    + new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date());
            Db.Snap s = app.db.parseShowStatus(texts, label);
            app.ui.post(() -> {
                liveReading = false;
                liveButton.setAlpha(1f);
                liveProgress.setVisibility(View.GONE);
                if (s.settings.isEmpty()) {
                    liveStatus.setText("Nu am putut citi setari live. "
                            + (s.notes.isEmpty() ? "" : s.notes.get(0)));
                    app.log("[live] gol\n" + logs);
                    return;
                }
                List<String> diffs = new ArrayList<>();
                for (Db.Setting ls : s.settings) {
                    Db.Setting old = prev == null ? null : prev.find(ls.section, ls.name);
                    if (old == null) {
                        diffs.add("+ " + ls.db + "." + ls.section + "." + ls.name + " = " + Db.pretty(ls));
                    } else if (!old.value.equals(ls.value)) {
                        diffs.add(ls.db + "." + ls.section + "." + ls.name + ": "
                                + old.value + " -> " + ls.value);
                    }
                }
                boolean complete = okDbsFinal == dbs.length && s.settings.size() >= 300;
                if (!complete) {
                    liveStatus.setText("Citire incompleta: " + s.settings.size() + " setari ("
                            + okDbsFinal + "/" + dbs.length + " baze, " + parsedTotalFinal
                            + " chei brute). Pastrez snapshot-ul anterior; reincearca.");
                    app.log("[live] incomplet: " + s.settings.size() + " setari, "
                            + parsedTotalFinal + " chei brute, " + okDbsFinal + "/" + dbs.length
                            + " baze\n" + logs);
                    if (!diffs.isEmpty()) {
                        liveStatus.setOnClickListener(v -> showDiffs(diffs));
                        showDiffs(diffs);
                    }
                    return;
                }
                app.snap = s;
                setSnap(s);
                if (app.infoTab != null) app.infoTab.setSnap(s);
                if (app.advanced != null) app.advanced.refresh();
                app.log("[live] " + s.settings.size() + " setari, " + diffs.size() + " diferente\n" + logs);
                if (diffs.isEmpty()) {
                    liveStatus.setText("Live: " + s.settings.size()
                            + " setari citite. Nicio diferenta fata de snapshot-ul anterior.");
                } else {
                    liveStatus.setText("Live: " + s.settings.size() + " setari, "
                            + diffs.size() + " diferente. Apasa aici pentru lista.");
                    liveStatus.setOnClickListener(v -> showDiffs(diffs));
                    showDiffs(diffs);
                }
                app.toast("Setari citite live din unitate.");
            });
        }));
    }

    private static int expectedEntries(String out) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("ShowStatus\\s*\\(\\s*(\\d+)").matcher(out);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static int countEntries(String out) {
        int n = 0;
        for (String line : out.split("\n")) {
            if (line.trim().matches("^(.*?)\\.([^.]+)\\.(\\d+) <(int|bool|float|string|array|unknown)> :.*"))
                n++;
        }
        return n;
    }

    private void showDiffs(final List<String> diffs) {
        StringBuilder b = new StringBuilder();
        int n = Math.min(diffs.size(), 200);
        for (int i = 0; i < n; i++) b.append(diffs.get(i)).append('\n');
        if (diffs.size() > n) b.append("... si alte ").append(diffs.size() - n).append(" (vezi jurnalul)");
        new android.app.AlertDialog.Builder(app)
                .setTitle("Diferente live (" + diffs.size() + ")")
                .setMessage(b.toString())
                .setPositiveButton("OK", null)
                .show();
    }

    /** Citeste toate valorile live, o cheie pe rand (fara dump mare, fara blocare). */
    private void readAllLive() {
        if (liveReading) return;
        if (app.snap == null) { app.toast("Snapshot lipsa."); return; }
        if (app.unitIp == null) { app.toast("Conecteaza intai unitatea."); return; }
        final List<Db.Setting> targets = new ArrayList<>();
        for (Db.Setting s : app.snap.settings) {
            if (Labels.isCommercial(s.section, s.name)) targets.add(s);
            if (targets.size() >= 20) break;
        }
        liveReading = true;
        liveButton.setAlpha(0.6f);
        liveProgress.setVisibility(View.VISIBLE);
        liveProgress.setProgress(0);
        liveStatus.setVisibility(View.VISIBLE);
        liveStatus.setText("Citesc " + targets.size() + " setari, una cate una...");
        app.connectUnit(() -> app.pool.execute(() -> {
            int done = 0, ok = 0;
            for (Db.Setting s : targets) {
                if (!app.unit.isConnected()) break;
                final int d = ++done;
                if (d % 10 == 0) app.ui.post(() -> {
                    liveProgress.setProgress(d * 100 / Math.max(1, targets.size()));
                    liveStatus.setText("Citesc " + d + "/" + targets.size() + " setari...");
                });
                String live = parseOneValue(s, readKeyRaw(s));
                if (live != null) {
                    ok++;
                    liveRaw.put(keyOf(s), live);
                }
                try { Thread.sleep(120); } catch (InterruptedException ignored) { }
            }
            final int okF = ok, doneF = done;
            app.ui.post(() -> {
                liveReading = false;
                liveButton.setAlpha(1f);
                liveProgress.setVisibility(View.GONE);
                liveStatus.setText("Citit live: " + okF + "/" + doneF + " setari.");
                setSnap(app.snap);
                app.log("[read-all] " + okF + "/" + doneF);
                app.toast("Citire completa: " + okF + "/" + doneF);
            });
        }));
    }

    private void refreshSaveButton() {
        if (saveButton == null) return;
        saveButton.setText(staged.isEmpty() ? "Salveaza pe unitate"
                : "Salveaza pe unitate (" + staged.size() + " modificari)");
    }

    private void stageChange(final Db.Setting s, final String raw, final String display) {
        String k = keyOf(s);
        staged.put(k, s);
        stagedRaw.put(k, raw);
        refreshSaveButton();
        render();
        app.toast("In asteptare: " + Labels.label(s.section, s.name) + " = " + display);
    }

    private void saveDraft() {
        if (staged.isEmpty()) { app.toast("Nicio modificare de salvat."); return; }
        new android.app.AlertDialog.Builder(app)
                .setTitle("Salveaza pe unitate")
                .setMessage("Se scriu " + staged.size() + " modificari si se salveaza bazele pe disc. Continui?")
                .setPositiveButton("Salveaza", (d, w) -> app.connectUnit(() -> app.pool.execute(this::doSaveDraft)))
                .setNegativeButton("Nu", null)
                .show();
    }

    private void doSaveDraft() {
        final Map<String, Db.Setting> todo = new LinkedHashMap<>(staged);
        final Map<String, String> todoRaw = new LinkedHashMap<>(stagedRaw);
        final List<String> dbs = new ArrayList<>();
        final StringBuilder pretty = new StringBuilder();
        final StringBuilder log = new StringBuilder();
        int okCount = 0;
        for (Map.Entry<String, Db.Setting> e : todo.entrySet()) {
            Db.Setting s = e.getValue();
            String raw = todoRaw.get(e.getKey());
            if (raw == null) continue;
            String addr, val;
            if (s.type == 2) { addr = "0x01114048"; val = raw; }
            else if (s.type == 3) { addr = "0x01113e10"; val = raw; }
            else if (s.type == 4) { addr = "0x01113ba0"; val = "\"" + raw.replace("\"", "'") + "\""; }
            else { addr = "0x01114280"; val = raw; }
            String task = "tSv" + (System.currentTimeMillis() % 100000);
            String cmd = "taskSpawn(\"" + task + "\", 100, 0, 30000, " + addr + ", \""
                    + s.db + "\", \"" + s.section + "\", \"" + s.name + "\", " + val + ", 0)";
            String out = app.unit.requestOutput(cmd, null, 900, 8000);
            if (!dbs.contains(s.db)) dbs.add(s.db);
            boolean ok = out.contains("OK");
            if (ok) okCount++;
            pretty.append(ok ? "OK   " : "FAIL ").append(Labels.label(s.section, s.name))
                    .append(" = ").append(friendly(s, raw)).append('\n');
            log.append(s.db).append(".").append(s.section).append(".").append(s.name)
                    .append(" = ").append(raw).append(" -> ").append(out.replace('\n', ' ')).append('\n');
            try { Thread.sleep(250); } catch (InterruptedException ignored) { }
        }
        for (String db : dbs) app.saveDbSync(db);
        final String lg = log.toString();
        final int okFinal = okCount;
        final int total = todo.size();
        final StringBuilder prettyFinal = new StringBuilder();
        prettyFinal.append(okFinal == total ? "Setarile au fost salvate pe unitate.\n\n"
                        : "Salvate " + okFinal + " din " + total + " setari.\n\n")
                .append(pretty)
                .append("\nBaze salvate pe disc: ").append(dbs.toString().replace("[", "").replace("]", ""));
        app.ui.post(() -> {
            for (Map.Entry<String, String> e : todoRaw.entrySet()) {
                baseRaw.put(e.getKey(), e.getValue());
                liveRaw.remove(e.getKey());
            }
            staged.clear();
            stagedRaw.clear();
            refreshSaveButton();
            setSnap(app.snap);
            app.showText("Salvare pe unitate", prettyFinal.toString());
            app.log("[save-draft] " + lg.replace('\n', ' '));
            app.toast(okFinal == total ? "Salvat: " + total + " setari." : "Salvat partial: " + okFinal + "/" + total);
        });
    }

    private void showInfo(final Db.Setting s) {
        final int state = stateOf(s);
        final String key = keyOf(s);
        LinearLayout box = Ui.box(app, true);
        Ui.pad(box, app, 20, 16, 20, 12);

        LinearLayout tags = Ui.row(app);
        tags.addView(Ui.chip(app, Labels.sectionTitle(s.section), Ui.ACCENT, Ui.ACCENT_SOFT));
        TextView tag2 = Ui.chip(app, Labels.isCommercial(s.section, s.name) ? "Oficial DiagBox" : "Tehnic",
                Ui.OFF, Ui.OFF_SOFT);
        LinearLayout.LayoutParams t2lp = new LinearLayout.LayoutParams(-2, -2);
        t2lp.setMargins(Ui.dp(app, 6), 0, 0, 0);
        tags.addView(tag2, t2lp);
        box.addView(tags);

        TextView title = Ui.text(app, Labels.label(s.section, s.name), 21, Ui.TEXT, true);
        Ui.pad(title, app, 0, 8, 0, 12);
        box.addView(title);

        // --- valoarea de acum, colorata dupa stare ---
        int fg = state == 2 ? Ui.WARN : state == 1 ? Ui.DIFF : Ui.ACCENT;
        int bg = state == 2 ? Ui.WARN_SOFT : state == 1 ? Ui.DIFF_SOFT : Ui.ACCENT_SOFT;
        LinearLayout valCard = Ui.box(app, true);
        valCard.setBackground(Ui.round(bg, 12, app));
        Ui.pad(valCard, app, 14, 10, 14, 12);
        valCard.addView(Ui.text(app, state == 2 ? "MODIFICAT — NESALVAT" : "VALOARE ACUM",
                10.5f, fg, true));
        final TextView liveVal = Ui.text(app, shownValue(s), 19, fg, true);
        Ui.pad(liveVal, app, 0, 4, 0, 0);
        valCard.addView(liveVal);
        String baseVal = baseRaw.get(key);
        if (baseVal != null && !baseVal.equals(rawOf(s)) && state != 2)
            valCard.addView(Ui.text(app, "Baza .sqlite: " + friendly(s, baseVal), 11, Ui.MUTED, false));
        else if (state == 2 && baseVal != null)
            valCard.addView(Ui.text(app, "Baza .sqlite: " + friendly(s, baseVal), 11, Ui.MUTED, false));
        box.addView(valCard);

        // --- descriere ---
        String help = Labels.help(s.section, s.name, s.desc);
        if (help == null || help.trim().isEmpty())
            help = "Setare de configurare citita direct din unitate. O modificare se scrie doar dupa salvare.";
        LinearLayout desc = Ui.box(app, true);
        Ui.pad(desc, app, 2, 14, 2, 4);
        desc.addView(Ui.text(app, "CE FACE", 10.5f, Ui.MUTED, true));
        TextView dtext = Ui.text(app, help, 13, Ui.TEXT, false);
        dtext.setLineSpacing(0, 1.3f);
        Ui.pad(dtext, app, 0, 4, 0, 0);
        desc.addView(dtext);
        box.addView(desc);

        String risk = Labels.risk(s);
        if (risk.startsWith("Protejat"))
            box.addView(Ui.text(app, "Protejat — nu se editează din aplicație.", 11.5f, Ui.WARN, true));
        else if (risk.startsWith("Atentie"))
            box.addView(Ui.text(app, "Configurare vehicul — schimbă doar dacă știi exact.",
                    11.5f, Ui.MUTED, false));

        final android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];

        if (vinAllowed() && s.section.equals("supervisor") && s.name.equals("VIN")) {
            TextView vinBtn = Ui.button(app, "Schimbă VIN", () -> promptVin(s, liveVal));
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-1, -2);
            vlp.setMargins(0, Ui.dp(app, 12), 0, 0);
            vinBtn.setLayoutParams(vlp);
            box.addView(vinBtn);
            box.addView(Ui.text(app, "VIN-ul poate declanșa beep anti-theft.", 10.5f, Ui.WARN, false));
        } else if (isEditable(s)) {
            box.addView(Ui.sectionLabel(app, "SCHIMBĂ"));
            if (isSwitch(s)) {
                final boolean cur = effectiveOn(s);
                final android.widget.Switch sw = new android.widget.Switch(app);
                sw.setText(cur ? "Activat" : "Dezactivat");
                sw.setChecked(cur);
                sw.setTextSize(16);
                final boolean[] guard = {false};
                sw.setOnCheckedChangeListener((b, checked) -> {
                    if (guard[0]) return;
                    sw.setText(checked ? "Activat" : "Dezactivat");
                    stageChange(s, checked ? "1" : "0", checked ? "Activat" : "Dezactivat");
                    liveVal.setText(checked ? "Activat" : "Dezactivat");
                    liveVal.setTextColor(Ui.WARN);
                });
                Ui.pad(sw, app, 0, 8, 0, 8);
                box.addView(sw);
                readInto(s, liveVal, sw, guard);
            } else {
                String[][] opts = Labels.dropdown(s.section, s.name);
                if (opts != null) {
                    String[] labels = new String[opts.length];
                    for (int i = 0; i < opts.length; i++) labels[i] = opts[i][0];
                    final android.widget.Spinner sp = new android.widget.Spinner(app);
                    sp.setAdapter(new android.widget.ArrayAdapter<>(app,
                            android.R.layout.simple_spinner_dropdown_item, labels));
                    String curRaw = stagedRaw.get(key);
                    if (curRaw == null) curRaw = liveRaw.get(key);
                    if (curRaw == null) curRaw = rawOf(s);
                    for (int i = 0; i < opts.length; i++)
                        if (opts[i][1].equals(curRaw)) { sp.setSelection(i); break; }
                    sp.setBackground(Ui.round(Ui.BG, 10, Ui.LINE, app));
                    Ui.pad(sp, app, 8, 6, 8, 6);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
                    slp.setMargins(0, Ui.dp(app, 8), 0, 0);
                    sp.setLayoutParams(slp);
                    box.addView(sp);
                    final String[][] o2 = opts;
                    TextView apply = Ui.button(app, "Aplică valoarea", () -> {
                        int pos = sp.getSelectedItemPosition();
                        if (pos >= 0 && pos < o2.length) {
                            stageChange(s, o2[pos][1], o2[pos][0]);
                            if (dlg[0] != null) dlg[0].dismiss();
                        }
                    });
                    LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
                    alp.setMargins(0, Ui.dp(app, 10), 0, 0);
                    apply.setLayoutParams(alp);
                    box.addView(apply);
                } else {
                    final EditText in = new EditText(app);
                    in.setText(rawOf(s));
                    in.setSingleLine(s.type != 4);
                    in.setTextSize(16);
                    in.setTextColor(Ui.TEXT);
                    in.setBackground(Ui.round(Ui.BG, 10, Ui.LINE, app));
                    Ui.pad(in, app, 12, 10, 12, 10);
                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
                    ilp.setMargins(0, Ui.dp(app, 8), 0, 0);
                    in.setLayoutParams(ilp);
                    box.addView(in);
                    TextView apply = Ui.button(app, "Aplică valoarea", () -> {
                        String v = in.getText().toString().trim();
                        if (!v.isEmpty()) {
                            stageChange(s, v, v);
                            if (dlg[0] != null) dlg[0].dismiss();
                        }
                    });
                    LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
                    alp.setMargins(0, Ui.dp(app, 10), 0, 0);
                    apply.setLayoutParams(alp);
                    box.addView(apply);
                }
                readInto(s, liveVal);
            }
            box.addView(Ui.text(app, "Valoarea se scrie pe unitate doar când apeși „Salveaza pe unitate”.",
                    10.5f, Ui.MUTED, false));
        }

        android.widget.ScrollView sc = new android.widget.ScrollView(app);
        sc.setBackgroundColor(Ui.CARD);
        sc.addView(box);
        dlg[0] = new android.app.AlertDialog.Builder(app)
                .setView(sc)
                .setNegativeButton("Închide", null)
                .create();
        dlg[0].show();
    }

    private LinearLayout infoRow(String k, String v, Boolean good) {
        LinearLayout r = Ui.row(app);
        r.addView(Ui.text(app, k, 12.5f, Ui.MUTED, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView val = Ui.text(app, v, 12.5f,
                good == null ? Ui.TEXT : (good ? Ui.OK : Ui.WARN), good != null);
        val.setGravity(Gravity.END);
        r.addView(val);
        Ui.pad(r, app, 0, 5, 0, 5);
        return r;
    }

    /** Citeste live o singura cheie si scrie rezultatul in dialogul setarii. */
    private void readInto(final Db.Setting s, final TextView target) {
        readInto(s, target, null, null);
    }

    private void readInto(final Db.Setting s, final TextView target,
                          final android.widget.Switch sw, final boolean[] guard) {
        if (!s.db.startsWith("up_")) { target.setText("Doar bazele up_*."); return; }
        if (app.unitIp == null) { target.setTextColor(Ui.WARN); target.setText("Neconectat."); return; }
        target.setTextColor(Ui.MUTED);
        target.setText("Se citeste...");
        app.connectUnit(() -> app.pool.execute(() -> {
            final String live = parseOneValue(s, readKeyRaw(s));
            app.ui.post(() -> {
                boolean binary = isSwitch(s);
                if (live == null) {
                    target.setTextColor(Ui.WARN);
                    target.setText("Acum: fără răspuns");
                } else {
                    liveRaw.put(keyOf(s), live);
                    boolean on = false;
                    if (s.type == 2) on = live.equals("DA");
                    else if (Labels.isBinary(s)) {
                        try { on = Integer.parseInt(live.trim()) != 0; } catch (Exception e) { on = false; }
                    }
                    if (sw != null) {
                        if (guard != null) guard[0] = true;
                        sw.setChecked(on);
                        sw.setText(on ? "Activat" : "Dezactivat");
                        if (guard != null) guard[0] = false;
                    }
                    target.setTextColor(binary ? (on ? Ui.OK : Ui.OFF) : Ui.ACCENT);
                    String friendly = Labels.friendlyRaw(s.section, s.name, live);
                    target.setText(binary ? ("Acum: " + (on ? "Activat" : "Dezactivat"))
                            : ("Acum: " + friendly));
                }
                app.log("[read1] " + s.db + "." + s.section + "." + s.name + " live=" + live);
                render();
            });
        }));
    }

    private static boolean isEditable(Db.Setting s) {
        if (s.db == null || !s.db.startsWith("up_")) return false;
        if (s.type == 5) return false; // blob
        if (s.section.equals("supervisor") && s.name.equals("VIN")) return false; // are editor dedicat
        if (s.section.equals("vehicle_configuration")) return false; // telecodare
        String risk = Labels.risk(s);
        return !risk.startsWith("Protejat");
    }

    /** Editorul de VIN exista doar in build-ul local (clasa VinLocal nu e publicata). */
    private boolean vinAllowed() {
        try { Class.forName("ro.smegprobe.VinLocal"); return true; }
        catch (Throwable ignored) { return false; }
    }

    void promptVin(final Db.Setting s, final TextView liveVal) {
        final EditText in = new EditText(app);
        in.setText(s.value);
        in.setSingleLine(true);
        in.setTextSize(16);
        new android.app.AlertDialog.Builder(app)
                .setTitle("Schimba VIN")
                .setMessage("Introdu exact 17 caractere (litere majuscule si cifre).\n\n"
                        + "ATENTIE: anti-theft compara VIN-ul cu masina; poate aparea un beep. "
                        + "Vin_crypted nu se actualizeaza automat.")
                .setView(in)
                .setPositiveButton("Continua", (d, w) -> {
                    String v = in.getText().toString().trim().toUpperCase(Locale.US);
                    if (v.length() != 17) { app.toast("VIN trebuie sa aiba exact 17 caractere."); return; }
                    new android.app.AlertDialog.Builder(app)
                            .setTitle("Confirmi schimbarea VIN?")
                            .setMessage("VIN nou: " + v + "\n\nSe scriu 17 valori + salvare pe disc. Continui?")
                            .setPositiveButton("Da, scrie", (dd, ww) -> doWriteVin(s, v, liveVal))
                            .setNegativeButton("Nu", null)
                            .show();
                })
                .setNegativeButton("Renunta", null)
                .show();
    }

    private void doWriteVin(final Db.Setting s, final String vin, final TextView liveVal) {
        liveVal.setTextColor(Ui.MUTED);
        liveVal.setText("Se scrie VIN-ul...");
        app.connectUnit(() -> app.pool.execute(() -> {
            StringBuilder log = new StringBuilder();
            for (int i = 0; i < 17; i++) {
                int code = vin.charAt(i);
                String task = "tVin" + (System.currentTimeMillis() % 100000) + i;
                String cmd = "taskSpawn(\"" + task + "\", 100, 0, 30000, 0x01114280, \""
                        + s.db + "\", \"supervisor\", \"VIN\", " + code + ", " + i + ")";
                log.append(app.unit.requestOutput(cmd, null, 400, 5000).replace('\n', ' ')).append('\n');
                try { Thread.sleep(120); } catch (InterruptedException ignored) { }
            }
            app.saveDbSync(s.db);
            try { Thread.sleep(500); } catch (InterruptedException ignored) { }
            final String live = parseOneValue(s, readKeyRaw(s));
            final String lg = log.toString();
            app.ui.post(() -> {
                if (live != null) s.value = live;
                liveVal.setTextColor(Ui.WARN);
                liveVal.setText("VIN scris + salvat. In unitate acum: " + (live == null ? "?" : live)
                        + (live != null && !live.equals(vin) ? "  (verifica!)" : ""));
                app.log("[vin] " + vin + " -> " + live + "\n" + lg);
                setSnap(app.snap);
            });
        }));
    }

    private void promptEdit(final Db.Setting s, final TextView liveVal) {
        if (s.type == 2) {
            new android.app.AlertDialog.Builder(app)
                    .setTitle("Seteaza " + Labels.label(s.section, s.name))
                    .setItems(new String[]{"Activat (1)", "Dezactivat (0)"},
                            (d, w) -> writeSetting(s, w == 0 ? "1" : "0", w == 0 ? "Activat" : "Dezactivat", liveVal))
                    .show();
            return;
        }
        final EditText in = new EditText(app);
        in.setText(s.value);
        in.setSingleLine(s.type != 4);
        in.setTextSize(15);
        new android.app.AlertDialog.Builder(app)
                .setTitle("Seteaza " + Labels.label(s.section, s.name))
                .setMessage(s.type == 4 ? "Text nou:" : "Valoare numerica noua (acum " + Db.pretty(s) + "):")
                .setView(in)
                .setPositiveButton("Continua", (d, w) -> {
                    String v = in.getText().toString().trim();
                    if (v.isEmpty()) { app.toast("Valoare goala."); return; }
                    stageChange(s, v, v);
                })
                .setNegativeButton("Nu", null)
                .show();
    }

    private void writeSetting(final Db.Setting s, final String raw, final String display, final TextView liveVal) {
        new android.app.AlertDialog.Builder(app)
                .setTitle("Scrie setarea")
                .setMessage(s.db + "." + s.section + "." + s.name
                        + "\n\nAcum: " + Db.pretty(s)
                        + "\nNou: " + display
                        + "\n\nSe scrie prin doSetUPKey*. Continui?")
                .setPositiveButton("Scrie", (d, w) -> doWrite(s, raw, liveVal))
                .setNegativeButton("Nu", null)
                .show();
    }

    private void doWrite(final Db.Setting s, final String raw, final TextView liveVal) {
        liveVal.setTextColor(Ui.MUTED);
        liveVal.setText("Se scrie...");
        app.connectUnit(() -> app.pool.execute(() -> {
            String addr;
            String val;
            if (s.type == 2) { addr = "0x01114048"; val = raw; }           // Bool
            else if (s.type == 3) { addr = "0x01113e10"; val = raw; }      // Float
            else if (s.type == 4) { addr = "0x01113ba0"; val = "\"" + raw.replace("\"", "'") + "\""; } // String
            else { addr = "0x01114280"; val = raw; }                        // Int
            String task = "tWr" + (System.currentTimeMillis() % 100000);
            String cmd = "taskSpawn(\"" + task + "\", 100, 0, 30000, " + addr
                    + ", \"" + s.db + "\", \"" + s.section + "\", \"" + s.name + "\", " + val + ", 0)";
            String w = app.unit.requestOutput(cmd, null, 1500, 8000);
            try { Thread.sleep(400); } catch (InterruptedException ignored) { }
            String save = app.saveDbSync(s.db);
            try { Thread.sleep(400); } catch (InterruptedException ignored) { }
            String live = parseOneValue(s, readKeyRaw(s));
            final String wf = w;
            final String lf = live;
            app.ui.post(() -> {
                boolean ok = wf.contains("OK") && !wf.contains("Fails");
                if (lf != null) {
                    if (s.type == 2) { s.on = lf.equals("DA"); s.value = lf; }
                    else s.value = lf;
                }
                String msg = (ok ? "Scris OK + salvat pe disc." : (wf.contains("Fails") ? "Raspuns: Fails." : "Raspuns necunoscut."))
                        + "\nIn unitate acum: " + (lf == null ? "?" : lf);
                liveVal.setTextColor(ok && lf != null ? Ui.OK : Ui.WARN);
                liveVal.setText(msg);
                app.log("[write] " + s.db + "." + s.section + "." + s.name
                        + " raw=" + raw + " -> " + wf.replace('\n', ' ') + " live=" + lf);
                setSnap(app.snap);
            });
        }));
    }

    /** Citeste O SINGURA cheie prin doGetUPKey (task mic, sigur pentru unitate). */
    private String readKeyRaw(Db.Setting s) {
        String task = "tRd" + (System.currentTimeMillis() % 100000);
        String cmd = "taskSpawn(\"" + task + "\", 100, 0, 30000, 0x01114ba4, \""
                + s.db + "\", \"" + s.section + "\", \"" + s.name + "\")";
        return app.unit.requestOutput(cmd, "keys)", 1500, 12000);
    }

    private String parseOneValue(Db.Setting s, String out) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(s.db, out);
        Db.Snap live = app.db.parseShowStatus(m, "live");
        Db.Setting found = live.find(s.section, s.name);
        return found == null ? null : Db.pretty(found);
    }

    /** Citeste pe rand doar setarile principale (14 chei mici), cu pauza intre ele. */
    private void readEssentials() {
        if (liveReading) return;
        if (app.unitIp == null) { app.toast("Cauta intai unitatea (Acasa)."); return; }
        final Db.Snap base = app.snap;
        if (base == null) { app.toast("Snapshot-ul nu e incarcat."); return; }
        liveReading = true;
        liveButton.setAlpha(0.6f);
        liveProgress.setVisibility(View.VISIBLE);
        liveProgress.setProgress(0);
        liveStatus.setVisibility(View.VISIBLE);
        liveStatus.setText("Conectare...");
        final List<Db.Setting> targets = new ArrayList<>();
        for (String[] e : ESSENTIAL) {
            Db.Setting s = base.find(e[0], e[1]);
            if (s != null) targets.add(s);
        }
        app.connectUnit(() -> app.pool.execute(() -> {
            final List<String> diffs = new ArrayList<>();
            int done = 0;
            for (Db.Setting s : targets) {
                if (!app.unit.isConnected()) { diffs.add("! conexiune inchisa; citire oprita"); break; }
                final Db.Setting fs = s;
                final int d = ++done;
                app.ui.post(() -> {
                    liveProgress.setProgress(d * 100 / Math.max(1, targets.size()));
                    liveStatus.setText("Citesc " + Labels.label(fs.section, fs.name)
                            + " (" + d + "/" + targets.size() + ")...");
                });
                String live = parseOneValue(s, readKeyRaw(s));
                String old = Db.pretty(s);
                if (live == null)
                    diffs.add("? " + s.db + "." + s.section + "." + s.name + " (fara raspuns)");
                else if (!live.equals(old))
                    diffs.add(s.db + "." + s.section + "." + s.name + ": " + old + " -> " + live);
                try { Thread.sleep(300); } catch (InterruptedException ignored) { }
            }
            final List<String> fd = diffs;
            final int total = targets.size();
            app.ui.post(() -> {
                liveReading = false;
                liveButton.setAlpha(1f);
                liveProgress.setVisibility(View.GONE);
                liveStatus.setText("Live: " + total + " setari citite, " + fd.size()
                        + " diferente. Apasa aici pentru lista.");
                liveStatus.setOnClickListener(v -> showDiffs(fd));
                app.log("[live-ess] " + total + " citite, " + fd.size() + " diferente\n"
                        + String.join("\n", fd));
                if (!fd.isEmpty()) showDiffs(fd);
                app.toast("Citire live terminata.");
            });
        }));
    }

    /** Citeste tot SQL-ul in pagini mici cu isqlite (25 randuri/comanda), fara sa blocheze unitatea. */
    private void syncAll() {
        if (liveReading) return;
        if (app.unitIp == null) { app.toast("Cauta intai unitatea (Acasa)."); return; }
        final Db.Snap prev = app.snap;
        liveReading = true;
        liveButton.setAlpha(0.6f);
        liveProgress.setVisibility(View.VISIBLE);
        liveProgress.setProgress(0);
        liveStatus.setVisibility(View.VISIBLE);
        liveStatus.setText("Sincronizez SQL-ul (pagini mici)...");
        liveStatus.setOnClickListener(null);
        app.connectUnit(() -> app.pool.execute(() -> {
            final String[][] dbs = {
                    {"up_config", "/USER_DATA/user_data/sqlite/up_config.sqlite"},
                    {"up_user", "/USER_DATA/user_data/sqlite/up_user.sqlite"},
                    {"up_common", "/USER_DATA/user_data/sqlite/up_common.sqlite"},
                    {"up_user_hmi", "/USER_DATA/user_data/sqlite/up_user_hmi.sqlite"},
            };
            final int pageSize = 25;
            Map<String, java.util.List<String>> rowsByDb = new LinkedHashMap<>();
            StringBuilder logb = new StringBuilder();
            boolean aborted = false;
            for (int i = 0; i < dbs.length && !aborted; i++) {
                final int di = i;
                java.util.List<String> rows = new ArrayList<>();
                int offset = 0;
                while (true) {
                    if (!app.unit.isConnected()) { aborted = true; break; }
                    final int offNow = offset;
                    app.ui.post(() -> {
                        liveProgress.setProgress(di * 100 / dbs.length);
                        liveStatus.setText("Citesc " + dbs[di][0] + ": " + offNow
                                + " randuri (" + (di + 1) + "/" + dbs.length + ")...");
                    });
                    String sql = "SELECT Section,Name,Idx,Type,IntValue,FloatValue,StringValue FROM UP_Keys LIMIT "
                            + pageSize + " OFFSET " + offset + "; SELECT 'Z'||'ZEND'";
                    String cmd = "taskSpawn(\"tSync" + (System.currentTimeMillis() % 100000)
                            + "\", 100, 0, 30000, 0x01074ac0, \"" + dbs[i][1] + "\", \"" + sql + "\", 0)";
                    String out = app.unit.requestUntil(cmd, "ZZEND", 12000);
                    if (out.contains("SQL error") || out.contains("unknown symbol") || out.contains("cannot")) {
                        aborted = true;
                        logb.append("[").append(dbs[di][0]).append("] eroare: ")
                                .append(out.replace('\n', ' ')).append('\n');
                        app.log("[sync] eroare " + dbs[di][0] + ": " + out);
                        break;
                    }
                    java.util.List<String> pageRows = new ArrayList<>();
                    for (String ln : out.split("\n")) {
                        String tr = ln.trim();
                        if (tr.isEmpty() || tr.startsWith("Opening") || tr.startsWith("value =")
                                || tr.startsWith("->") || tr.startsWith(">")) continue;
                        if (ln.indexOf('|') < 0) continue;
                        if (ln.split("\\|", -1).length < 7) continue;
                        pageRows.add(ln);
                    }
                    rows.addAll(pageRows);
                    if (pageRows.isEmpty()) break;
                    offset += pageRows.size();
                    try { Thread.sleep(200); } catch (InterruptedException ignored) { }
                }
                rowsByDb.put(dbs[di][0], rows);
                logb.append("[").append(dbs[di][0]).append("] ").append(rows.size())
                        .append(" randuri").append(aborted ? " (intrerupt)" : "").append('\n');
                app.log("[sync] " + dbs[di][0] + ": " + rows.size() + " randuri"
                        + (aborted ? " (intrerupt)" : ""));
            }
            final String logs = logb.toString();
            String label = "SQL sincronizat · "
                    + new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date());
            Db.Snap s = app.db.parseSqlRows(rowsByDb, label);
            app.ui.post(() -> {
                liveReading = false;
                liveButton.setAlpha(1f);
                liveProgress.setVisibility(View.GONE);
                if (s.settings.isEmpty()) {
                    liveStatus.setText("Sincronizare esuata. Verifica jurnalul.");
                    app.log("[sync] gol\n" + logs);
                    return;
                }
                int total = s.settings.size();
                if (total < 300) {
                    liveStatus.setText("Sincronizare incompleta: " + total
                            + " setari. Pastrez snapshot-ul anterior.");
                    app.log("[sync] incomplet: " + total + " setari\n" + logs);
                    return;
                }
                List<String> diffs = new ArrayList<>();
                for (Db.Setting ls : s.settings) {
                    Db.Setting old = prev == null ? null : prev.find(ls.section, ls.name);
                    if (old == null)
                        diffs.add("+ " + ls.db + "." + ls.section + "." + ls.name + " = " + Db.pretty(ls));
                    else if (!old.value.equals(ls.value))
                        diffs.add(ls.db + "." + ls.section + "." + ls.name + ": " + old.value + " -> " + ls.value);
                }
                app.snap = s;
                setSnap(s);
                if (app.infoTab != null) app.infoTab.setSnap(s);
                if (app.advanced != null) app.advanced.refresh();
                liveStatus.setText("SQL sincronizat: " + total + " setari, " + diffs.size()
                        + " diferente. Apasa aici pentru lista.");
                liveStatus.setOnClickListener(v -> showDiffs(diffs));
                app.log("[sync] " + total + " setari, " + diffs.size() + " diferente\n" + logs);
                if (!diffs.isEmpty()) showDiffs(diffs);
                app.toast("SQL sincronizat: " + total + " setari.");
            });
        }));
    }

    private void showDetail(Db.Setting s) {
        StringBuilder b = new StringBuilder();
        b.append("Ce este: ").append(Labels.label(s.section, s.name)).append('\n');
        b.append("Secțiune: ").append(Labels.sectionTitle(s.section)).append(" (").append(s.section).append(")\n");
        b.append("Cheie: ").append(s.name).append('\n');
        b.append("Valoare: ").append(Labels.value(s)).append('\n');
        b.append("Tip: ").append(typeName(s.type));
        if (s.idx != 0) b.append(" · index ").append(s.idx);
        b.append('\n');
        b.append("Reset din fabrica: ").append(s.reset != 0 ? "da" : "nu").append("\n\n");
        String help = Labels.help(s.section, s.name, s.desc);
        if (!help.isEmpty()) b.append(help).append('\n');
        b.append("\nValoare bruta: ").append(Db.pretty(s));
        app.showText(Labels.label(s.section, s.name), b.toString());
    }

    private static String typeName(int t) {
        switch (t) {
            case 1: return "numar intreg";
            case 2: return "da/nu";
            case 3: return "zecimal";
            case 4: return "text";
            case 5: return "blob";
            default: return "tip " + t;
        }
    }
}
