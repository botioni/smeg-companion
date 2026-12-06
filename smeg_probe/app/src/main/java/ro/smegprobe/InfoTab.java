package ro.smegprobe;

import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Tab Info: identitatea unitatii, versiuni software, harti si date vehicul. */
final class InfoTab {
    private final MainActivity app;
    private ScrollView root;
    private LinearLayout box;
    private TextView identity, mapInfo, mapUnit, vehicle, snapshot;
    private TextView versionsToggle;
    private LinearLayout versionsList;
    private EditText filter;
    private Db.Snap snap;
    private String q = "";
    private boolean mapRead;

    InfoTab(MainActivity a) { app = a; }

    View view() {
        if (root != null) return root;
        root = new ScrollView(app);
        root.setFillViewport(true);
        box = Ui.box(app, true);
        Ui.pad(box, app, 14, 14, 14, 24);
        root.addView(box);

        LinearLayout id = Ui.card(app);
        id.addView(Ui.title(app, "Unitate"));
        identity = Ui.text(app, "Se incarca versiunile...", 13.5f, Ui.TEXT, false);
        identity.setLineSpacing(0, 1.3f);
        id.addView(identity);
        box.addView(id);

        LinearLayout maps = Ui.card(app);
        maps.addView(Ui.title(app, "Harti"));
        mapInfo = Ui.text(app, "—", 13, Ui.TEXT, false);
        mapInfo.setLineSpacing(0, 1.3f);
        maps.addView(mapInfo);
        TextView read = Ui.buttonSoft(app, "Actualizeaza din unitate", this::readUnit);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, Ui.dp(app, 10), 0, Ui.dp(app, 4));
        read.setLayoutParams(rlp);
        maps.addView(read);
        mapUnit = Ui.text(app, "Apasa butonul cand esti conectat la unitate. Se citesc listele "
                + "/sdhc:0 si fisierele CURR_VERS_NAVI.TXT / CD_VER.NAV.", 11.5f, Ui.MUTED, false);
        mapUnit.setTypeface(android.graphics.Typeface.MONOSPACE);
        mapUnit.setTextIsSelectable(true);
        maps.addView(mapUnit);
        box.addView(maps);

        LinearLayout veh = Ui.card(app);
        veh.addView(Ui.title(app, "Vehicul"));
        vehicle = Ui.text(app, "—", 13, Ui.TEXT, false);
        vehicle.setLineSpacing(0, 1.3f);
        veh.addView(vehicle);
        box.addView(veh);

        LinearLayout vers = Ui.card(app);
        vers.addView(Ui.title(app, "Componente software"));
        vers.addView(Ui.subtitle(app, "Versiunile raportate de unitate in versions.sqlite (snapshot)."));
        final LinearLayout verBody = Ui.box(app, true);
        verBody.setVisibility(View.GONE);
        versionsToggle = Ui.buttonSoft(app, "Arata componentele software", () -> {
            boolean show = verBody.getVisibility() != View.VISIBLE;
            verBody.setVisibility(show ? View.VISIBLE : View.GONE);
            versionsToggle.setText(show ? "Ascunde componentele software" : "Arata componentele software");
        });
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-1, -2);
        vlp.setMargins(0, Ui.dp(app, 4), 0, 0);
        versionsToggle.setLayoutParams(vlp);
        vers.addView(versionsToggle);

        filter = new EditText(app);
        filter.setHint("Filtreaza componentele");
        filter.setSingleLine();
        filter.setTextSize(13.5f);
        filter.setTextColor(Ui.TEXT);
        filter.setHintTextColor(Ui.MUTED);
        filter.setBackground(Ui.round(Ui.BG, 9, app));
        Ui.pad(filter, app, 10, 8, 10, 8);
        filter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                q = s.toString().trim().toLowerCase(Locale.US);
                renderVersions();
            }
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, -2);
        flp.setMargins(0, Ui.dp(app, 8), 0, 0);
        filter.setLayoutParams(flp);
        verBody.addView(filter);

        versionsList = Ui.box(app, true);
        verBody.addView(versionsList);
        vers.addView(verBody);
        box.addView(vers);

        LinearLayout snapCard = Ui.card(app);
        snapCard.addView(Ui.title(app, "Snapshot"));
        snapshot = Ui.text(app, "—", 12.5f, Ui.MUTED, false);
        snapshot.setLineSpacing(0, 1.3f);
        snapCard.addView(snapshot);
        box.addView(snapCard);
        if (snap != null) setSnap(snap);
        return root;
    }

    void setSnap(Db.Snap s) {
        snap = s;
        if (identity == null) return;
        Db.Version tb = find("TB_SW"), br = find("BR"), uboot = find("UBOOT"),
                cd = find("CD"), dbd = find("DbDwnl"), gruppo = find("Gruppo"),
                renesas = find("Renesas"), display = find("Display"), gui = find("GUI");
        StringBuilder b = new StringBuilder();
        b.append("Firmware: ").append(v(tb)).append(tb != null && !tb.date.isEmpty() ? "  (" + tb.date + ")" : "").append('\n');
        b.append("BSP: ").append(v(br)).append('\n');
        b.append("U-Boot: ").append(v(uboot)).append('\n');
        b.append("Renesas: ").append(v(renesas)).append("   ·   Display: ").append(v(display)).append('\n');
        b.append("GUI: ").append(v(gui)).append('\n');
        b.append("CD (raportat): ").append(v(cd)).append("   ·   DbDwnl: ").append(v(dbd))
                .append("   ·   Gruppo: ").append(v(gruppo));
        identity.setText(b.toString());

        StringBuilder m = new StringBuilder();
        m.append("CD (raportat de unitate): ").append(v(cd)).append('\n');
        m.append("Folder harti: /sdhc:0/MAPPE/020\n");
        m.append("Fisiere: CD_VER.NAV, CD_VER.NAV.INF, CURR_VERS_NAVI.TXT / .DAT\n");
        m.append("Versiunea exacta a hartii se citeste de pe unitate cu butonul de mai jos.\n");
        m.append("Pachet local de referinta: SMEG 5.43.A.R2");
        mapInfo.setText(m.toString());

        Db.Setting vin = snap.find("supervisor", "VIN");
        Db.Setting brand = snap.find("diag", "Vehicle_Brand");
        Db.Setting drm = snap.find("map", "DRM");
        Db.Setting date = snap.find("diag", "Telecoding_date");
        StringBuilder vh = new StringBuilder();
        vh.append("VIN: ").append(vin == null ? "—" : vin.value).append('\n');
        vh.append("Marca (cod): ").append(brand == null ? "—" : brand.value)
                .append("   ·   DRM harta: ").append(drm == null ? "—" : Db.pretty(drm)).append('\n');
        vh.append("Data telecodarii (bruta): ").append(date == null ? "—" : date.value);
        vehicle.setText(vh.toString());

        snapshot.setText(s.label + "\n" + s.settings.size() + " setari · " + s.versions.size()
                + " versiuni · " + s.options.size() + " optiuni · " + s.devices.size() + " dispozitive"
                + (s.notes.isEmpty() ? "" : "\n" + s.notes.get(0)));
        if (versionsToggle != null)
            versionsToggle.setText("Arata componentele software (" + s.versions.size() + ")");
        renderVersions();
    }

    private Db.Version find(String name) {
        if (snap == null) return null;
        for (Db.Version v : snap.versions) if (v.name.equals(name)) return v;
        return null;
    }

    private static String v(Db.Version x) {
        return x == null || x.version.isEmpty() ? "—" : x.version;
    }

    private void renderVersions() {
        if (versionsList == null) return;
        versionsList.removeAllViews();
        if (snap == null) {
            versionsList.addView(Ui.subtitle(app, "Se incarca..."));
            return;
        }
        int n = 0;
        for (Db.Version v : snap.versions) {
            String t = (v.name + " " + v.version).toLowerCase(Locale.US);
            if (!q.isEmpty() && !t.contains(q)) continue;
            LinearLayout r = new LinearLayout(app);
            r.setOrientation(LinearLayout.VERTICAL);
            TextView name = Ui.text(app, v.name, 12.5f, Ui.TEXT, true);
            r.addView(name);
            StringBuilder meta = new StringBuilder();
            meta.append(v.version.isEmpty() ? "—" : v.version);
            if (v.date != null && !v.date.isEmpty()) meta.append("   ·   ").append(v.date);
            TextView ver = Ui.text(app, meta.toString(), 11.5f, Ui.ACCENT, false);
            r.addView(ver);
            Ui.pad(r, app, 0, 5, 0, 5);
            versionsList.addView(r);
            View line = new View(app);
            line.setBackgroundColor(Ui.LINE);
            versionsList.addView(line, new LinearLayout.LayoutParams(-1, 1));
            n++;
            if (n >= 400) break;
        }
        if (n == 0) versionsList.addView(Ui.subtitle(app, "Nicio componenta pentru filtrul curent."));
    }

    void onShow() {
        if (mapUnit != null && app.unit.isConnected() && !mapRead) onConnected();
    }

    void onUnitIp(String ip) { }

    void onConnected() {
        if (mapRead || mapUnit == null) return;
        mapRead = true;
        if (app.unit.isConnected()) readUnit();
    }

    private void readUnit() {
        if (mapUnit == null) return;
        if (app.unitIp == null) { app.toast("Cauta intai unitatea (tab Acasa)."); return; }
        app.connectUnit(() -> {
            mapUnit.setText("Citesc de pe " + app.unitIp + " ...");
            app.pool.execute(() -> {
                String root = app.unit.request("ll(\"/sdhc:0\",1)", 20000);
                String maps = app.unit.request("ll(\"/sdhc:0/MAPPE/020\",1)", 20000);
                String txt = app.unit.request("cat(\"/sdhc:0/CURR_VERS_NAVI.TXT\")", 12000);
                String cd = app.unit.request("cat(\"/sdhc:0/CD_VER.NAV\")", 12000);
                String cd020 = app.unit.request("cat(\"/sdhc:0/MAPPE/020/CD_VER.NAV\")", 12000);
                app.ui.post(() -> renderUnitMap(root, maps, txt, cd, cd020));
            });
        });
    }

    private void renderUnitMap(String root, String maps, String txt, String cd, String cd020) {
        StringBuilder b = new StringBuilder();
        String t = cleanText(txt);
        String c = cleanText(cd);
        String c2 = cleanText(cd020);
        b.append("CURR_VERS_NAVI.TXT:\n").append(t.isEmpty() ? "(gol sau necitibil)" : t).append('\n');
        b.append("CD_VER.NAV (radacina):\n").append(c.isEmpty() ? "(gol sau necitibil)" : c).append('\n');
        b.append("CD_VER.NAV (020):\n").append(c2.isEmpty() ? "(gol sau necitibil)" : c2).append('\n');
        b.append("\nFisiere in /sdhc:0:\n").append(shortLs(root));
        b.append("\nFisiere in /sdhc:0/MAPPE/020:\n").append(shortLs(maps));
        mapUnit.setText(b.toString());
        app.log("[harti] versiuni citite de pe unitate (vezi tab Info).");
    }

    /** Elimina ecoul comenzii, prompturile si liniile de eroare vxWorks. */
    private static String cleanText(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (String line : s.split("\n")) {
            String l = line.trim();
            if (l.isEmpty() || l.equals("->") || l.endsWith("->")) continue;
            if (l.startsWith("cat(") || l.startsWith("value =") || l.contains("errno")) continue;
            b.append(line).append('\n');
        }
        return b.toString().trim();
    }

    private static String shortLs(String s) {
        if (s == null) return "—";
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (String line : s.split("\n")) {
            String l = line.trim();
            if (l.isEmpty() || l.equals("->") || l.endsWith("->")) continue;
            if (l.startsWith("ll(") || l.startsWith("Listing") || l.startsWith("value =")) continue;
            b.append(line).append('\n');
            if (++n >= 40) { b.append("…\n"); break; }
        }
        return b.toString().trim();
    }
}
