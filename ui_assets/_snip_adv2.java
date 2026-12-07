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
            final String saved = devicesText(isql(CONN_USER, SEL_DEV));
            final String t = "Live (/SYSTEM_TMP_DATA):\n" + live + "Salvat (/USER_DATA):\n" + saved;
            app.log("[pan-read] " + t.replace('\n', ' '));
            app.ui.post(() -> { if (panText != null) panText.setText(t); });
        }));
    }

    private void confirmPan(final boolean panFirst) {
        new android.app.AlertDialog.Builder(app)
                .setTitle(panFirst ? "PAN primul" : "DUN primul")
                .setMessage("Scriu prioritatile in tabelul devices, in ambele copii ale bazei connectivity "
                        + "(live si salvata), apoi citesc inapoi ca sa verific. Dupa aceea da reboot unitatii.")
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
            String[] paths = {CONN_TMP, CONN_USER};
            String[] names = {"Live", "Salvat"};
            for (int i = 0; i < paths.length; i++) {
                String w = isql(paths[i], sql);
                String back = devicesText(isql(paths[i], SEL_DEV));
                b.append(names[i]).append(" - scriere: ")
                        .append(w.contains("SQL error") || w.contains("unknown symbol") ? w.replace('\n', ' ').trim() : "ok")
                        .append("\n").append(back);
            }
            final String t = b.toString();
            app.log("[pan-write] " + t.replace('\n', ' '));
            app.ui.post(() -> {
                if (panText != null) panText.setText(t);
                app.showText(panFirst ? "PAN primul" : "DUN primul",
                        t + "\nDaca ambele arata ordinea dorita, da reboot unitatii (Avansat > Reboot unitate).");
            });
        }));
    }

