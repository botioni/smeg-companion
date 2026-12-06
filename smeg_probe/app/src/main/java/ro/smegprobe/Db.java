package ro.smegprobe;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.zip.GZIPInputStream;

/** Citirea bazelor SQLite copiate de pe unitate (snapshot in assets sau fisier ales manual). */
final class Db {
    static final class Setting {
        String db = "", section = "", name = "", desc = "", value = "";
        int type, idx, reset;
        boolean boolValue, on;
        final List<Object> values = new ArrayList<>();
    }

    static final class Wifi {
        String ssid = "", passphrase = "", ip = "", netmask = "", gateway = "";
        int encryption, authentication, dhcp;
    }

    static final class Version {
        int id;
        String name = "", version = "", date = "";
    }

    static final class Option {
        String name = "", desc = "";
        int value;
    }

    static final class Device {
        int type, priority, roaming, usability;
        String label = "";
    }

    static final class Snap {
        String label = "Snapshot unitate";
        final List<Setting> settings = new ArrayList<>();
        final List<Version> versions = new ArrayList<>();
        final List<Option> options = new ArrayList<>();
        final List<Device> devices = new ArrayList<>();
        final Wifi wifi = new Wifi();
        final List<String> notes = new ArrayList<>();

        Setting find(String section, String name) {
            for (Setting s : settings)
                if (s.section.equals(section) && s.name.equals(name)) return s;
            return null;
        }
    }

    private final Context ctx;
    private final File dir;
    private JSONObject dict;

    Db(Context c) {
        ctx = c.getApplicationContext();
        dir = new File(ctx.getFilesDir(), "db");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
    }

    // ---------- incarcare ----------

    Snap loadBundled() {
        Snap s = new Snap();
        s.label = "Backup din unitate (snapshot)";
        readUp(s, openAsset("up_config", "up_config.sqlite"), "up_config");
        readUp(s, openAsset("up_user", "up_user.sqlite"), "up_user");
        readUp(s, openAsset("up_common", "up_common.sqlite"), "up_common");
        readUp(s, openAsset("up_user_hmi", "up_user_hmi.sqlite"), "up_user_hmi");
        readVersions(s, openAsset("versions", "versions.sqlite"));
        readOptions(s, openAsset("config_options", "config_options.sqlite"));
        SQLiteDatabase conn = openAsset("connectivity", "connectivity.sqlite");
        readDevices(s, conn);
        readWifi(s, conn);
        s.notes.add("Snapshot-ul este doar citire; nu modifica unitatea.");
        return s;
    }

    /** Construieste un snapshot din fisierele primite live (uuencode) — cheile sunt numele bazelor. */
    Snap loadLive(Map<String, byte[]> files, String label) {
        Snap s = new Snap();
        s.label = label;
        try {
            if (files.containsKey("up_config")) readUp(s, openBytes("up_config", files.get("up_config")), "up_config");
            if (files.containsKey("up_user")) readUp(s, openBytes("up_user", files.get("up_user")), "up_user");
            if (files.containsKey("up_common")) readUp(s, openBytes("up_common", files.get("up_common")), "up_common");
            if (files.containsKey("up_user_hmi")) readUp(s, openBytes("up_user_hmi", files.get("up_user_hmi")), "up_user_hmi");
            if (files.containsKey("versions")) readVersions(s, openBytes("versions", files.get("versions")));
            if (files.containsKey("config_options")) readOptions(s, openBytes("config_options", files.get("config_options")));
            if (files.containsKey("connectivity")) {
                SQLiteDatabase db = openBytes("connectivity", files.get("connectivity"));
                readDevices(s, db);
                readWifi(s, db);
            }
            if (s.settings.isEmpty() && s.versions.isEmpty())
                s.notes.add("Nu am putut citi nicio baza live; foloseste copierea pe stick.");
        } catch (Exception e) {
            s.notes.add("Eroare citire live: " + e);
        }
        return s;
    }

    /**
     * Construieste un snapshot din output-ul `doGetUPKey` (format CMMUPKeys::ShowStatus):
     * fiecare cheie apare ca `section.name.idx <int|bool|float|string> : valoare`.
     */
    Snap parseShowStatus(Map<String, String> texts, String label) {
        Snap s = new Snap();
        s.label = label;
        java.util.regex.Pattern pat = java.util.regex.Pattern.compile(
                "^(.*?)\\.([^.]+)\\.(\\d+) <(int|bool|float|string|array|unknown)> : *(.*)$");
        for (Map.Entry<String, String> en : texts.entrySet()) {
            String dbName = en.getKey();
            Map<String, Setting> byKey = new LinkedHashMap<>();
            for (String raw : en.getValue().split("\n")) {
                String ln = raw.trim();
                if (ln.isEmpty()) continue;
                java.util.regex.Matcher m = pat.matcher(ln);
                if (!m.matches()) continue;
                String sec = m.group(1), name = m.group(2);
                int idx;
                try { idx = Integer.parseInt(m.group(3)); } catch (Exception e) { continue; }
                String type = m.group(4), val = m.group(5);
                String key = dbName + "\u0000" + sec + "\u0000" + name;
                Setting st = byKey.get(key);
                if (st == null) {
                    st = new Setting();
                    st.db = dbName;
                    st.section = sec;
                    st.name = name;
                    st.idx = idx;
                    st.type = "bool".equals(type) ? 2 : "float".equals(type) ? 3
                            : "string".equals(type) ? 4 : 1;
                    st.desc = dd("up_key", sec + "." + name);
                    byKey.put(key, st);
                }
                Object v;
                try {
                    if ("bool".equals(type)) v = val.equalsIgnoreCase("true") ? 1 : 0;
                    else if ("int".equals(type)) v = Integer.parseInt(val.trim());
                    else if ("float".equals(type)) v = Double.parseDouble(val.trim());
                    else if ("string".equals(type)) {
                        String str = val;
                        if (str.startsWith("-") && str.endsWith("-") && str.length() >= 2)
                            str = str.substring(1, str.length() - 1);
                        v = str;
                    } else v = val;
                } catch (Exception e) {
                    v = val;
                }
                st.values.add(v);
            }
            for (Setting st : byKey.values()) {
                render(st);
                s.settings.add(st);
            }
        }
        if (s.settings.isEmpty())
            s.notes.add("doGetUPKey nu a returnat setari (verifica jurnalul).");
        return s;
    }

    /**
     * Construieste un snapshot din randuri pipe-separate produse de isqlite:
     * Section|Name|Idx|Type|IntValue|FloatValue|StringValue
     */
    Snap parseSqlRows(Map<String, List<String>> rowsByDb, String label) {
        Snap s = new Snap();
        s.label = label;
        for (Map.Entry<String, List<String>> en : rowsByDb.entrySet()) {
            String dbName = en.getKey();
            Map<String, Setting> byKey = new LinkedHashMap<>();
            for (String line : en.getValue()) {
                if (line == null) continue;
                String tr = line.trim();
                if (tr.isEmpty() || tr.startsWith("ZZEND") || tr.startsWith("Opening")) continue;
                String[] c = line.split("\\|", -1);
                if (c.length < 7) continue;
                String sec = c[0], name = c[1];
                int idx, type;
                try {
                    idx = Integer.parseInt(c[2].trim());
                    type = Integer.parseInt(c[3].trim());
                } catch (Exception e) {
                    continue;
                }
                String key = dbName + "\u0000" + sec + "\u0000" + name;
                Setting st = byKey.get(key);
                if (st == null) {
                    st = new Setting();
                    st.db = dbName;
                    st.section = sec;
                    st.name = name;
                    st.idx = idx;
                    st.type = type;
                    st.desc = dd("up_key", sec + "." + name);
                    byKey.put(key, st);
                }
                Object v;
                try {
                    if (type == 2) {
                        String iv = c[4].trim();
                        v = iv.isEmpty() ? 0 : (iv.equals("0") ? 0 : 1);
                    } else if (type == 3) {
                        String fv = c[5].trim();
                        v = fv.isEmpty() ? 0.0 : Double.parseDouble(fv);
                    } else if (type == 4) {
                        v = c[6];
                    } else {
                        String iv = c[4].trim();
                        v = iv.isEmpty() ? 0 : Integer.parseInt(iv);
                    }
                } catch (Exception e) {
                    v = c[4];
                }
                st.values.add(v);
            }
            for (Setting st : byKey.values()) {
                render(st);
                s.settings.add(st);
            }
        }
        if (s.settings.isEmpty())
            s.notes.add("isqlite nu a returnat randuri.");
        return s;
    }

    private SQLiteDatabase openBytes(String name, byte[] data) throws Exception {
        byte[] raw = data;
        if (raw.length > 1 && (raw[0] & 0xFF) == 0x1F && (raw[1] & 0xFF) == 0x8B) {
            try (GZIPInputStream gz = new GZIPInputStream(new java.io.ByteArrayInputStream(raw))) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int n;
                while ((n = gz.read(buf)) > 0) bo.write(buf, 0, n);
                raw = bo.toByteArray();
            }
        }
        File f = new File(ctx.getCacheDir(), "live_" + name + ".sqlite");
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(raw);
        }
        return SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READONLY);
    }

    Snap loadExternal(Uri uri, String displayName) {        Snap s = new Snap();
        s.label = "Fisier: " + displayName;
        File tmp = new File(ctx.getCacheDir(), "import.sqlite");
        try (InputStream raw = ctx.getContentResolver().openInputStream(uri)) {
            if (raw == null) throw new Exception("fisier gol");
            java.io.BufferedInputStream in = new java.io.BufferedInputStream(raw);
            in.mark(4);
            int a = in.read(), b = in.read();
            in.reset();
            InputStream src = (a == 0x1f && b == 0x8b) ? new GZIPInputStream(in) : in;
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = src.read(buf)) > 0) out.write(buf, 0, n);
            }
            if (src instanceof GZIPInputStream) src.close();
        } catch (Exception e) {
            s.notes.add("Nu am putut citi fisierul: " + e);
            return s;
        }
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(tmp.getPath(), null, SQLiteDatabase.OPEN_READONLY);
            if (hasTable(db, "UP_Keys")) readUp(s, db, "import");
            if (hasTable(db, "versions")) readVersions(s, db);
            if (hasTable(db, "sw_option")) readOptions(s, db);
            if (hasTable(db, "devices")) readDevices(s, db);
            if (s.settings.isEmpty() && s.versions.isEmpty() && s.options.isEmpty())
                s.notes.add("Baza nu contine tabele cunoscute (UP_Keys / versions / sw_option / devices).");
        } catch (Exception e) {
            s.notes.add("SQLite: " + e);
        } finally {
            if (db != null) db.close();
        }
        return s;
    }

    private static boolean hasTable(SQLiteDatabase db, String name) {
        try (Cursor c = db.rawQuery("select name from sqlite_master where type='table' and name=?", new String[]{name})) {
            return c.moveToFirst();
        } catch (Exception e) {
            return false;
        }
    }

    private SQLiteDatabase openAsset(String asset, String fileName) {
        File f = new File(dir, fileName);
        if (!f.exists() || f.length() == 0) {
            try {
                byte[] data = readAsset("db/" + asset + ".sqlite");
                if (data == null) data = readAsset("db/" + asset + ".sqlite.gz");
                if (data == null) throw new Exception("lipseste din APK");
                if (data.length > 1 && (data[0] & 0xFF) == 0x1F && (data[1] & 0xFF) == 0x8B) {
                    try (GZIPInputStream gz = new GZIPInputStream(new java.io.ByteArrayInputStream(data))) {
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = gz.read(buf)) > 0) bo.write(buf, 0, n);
                        data = bo.toByteArray();
                    }
                }
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(data);
                }
            } catch (Exception e) {
                throw new RuntimeException("Nu pot pregati " + asset + ": " + e);
            }
        }
        return SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READONLY);
    }

    private byte[] readAsset(String path) {
        try (InputStream in = ctx.getAssets().open(path)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- UP_Keys ----------

    private void readUp(Snap s, SQLiteDatabase db, String dbName) {
        Map<String, Setting> byKey = new LinkedHashMap<>();
        try (Cursor c = db.rawQuery("select Section,Name,Type,Idx,IntValue,FloatValue,StringValue,BlobValue,reset_factory_enabled "
                + "from UP_Keys order by Section,Name,Idx", null)) {
            while (c.moveToNext()) {
                String sec = nz(c.getString(0)), name = nz(c.getString(1));
                int type = c.getInt(2);
                String key = sec + "\u0000" + name;
                Setting st = byKey.get(key);
                if (st == null) {
                    st = new Setting();
                    st.section = sec;
                    st.name = name;
                    st.db = dbName;
                    st.type = type;
                    st.idx = c.getInt(3);
                    st.reset = c.getInt(8);
                    st.desc = dd("up_key", sec + "." + name);
                    byKey.put(key, st);
                }
                Object v = null;
                if (!c.isNull(4)) v = c.getInt(4);
                else if (!c.isNull(5)) v = c.getDouble(5);
                else if (!c.isNull(6)) v = c.getString(6);
                else if (!c.isNull(7)) v = new Blob(c.getBlob(7).length);
                if (v != null) st.values.add(v);
            }
        }
        for (Setting st : byKey.values()) {
            render(st);
            s.settings.add(st);
        }
    }

    private static final class Blob {
        final int len;
        Blob(int l) { len = l; }
    }

    private static void render(Setting st) {
        StringBuilder join = new StringBuilder();
        List<Integer> nums = new ArrayList<>();
        boolean onlyInts = true;
        for (Object o : st.values) {
            if (o instanceof Integer) nums.add((Integer) o);
            else onlyInts = false;
            if (join.length() > 0) join.append(", ");
            join.append(o instanceof Blob ? "<blob " + ((Blob) o).len + " B>" : String.valueOf(o));
        }
        st.boolValue = st.type == 2;
        if (st.boolValue) {
            int v = 0;
            for (Object o : st.values) if (o instanceof Integer) { v = (Integer) o; break; }
            st.value = v != 0 ? "DA" : "NU";
            st.on = v != 0;
            return;
        }
        if (onlyInts && !nums.isEmpty()) {
            if (st.name.equals("VIN") || st.name.equalsIgnoreCase("Vin")) {
                StringBuilder vin = new StringBuilder();
                for (int n : nums) if (n >= 32 && n < 127) vin.append((char) n);
                if (vin.length() >= 5) { st.value = vin.toString(); st.on = true; return; }
            }
            if (st.name.startsWith("m_last_") && st.name.endsWith("bdaddress") && nums.size() == 6) {
                StringBuilder mac = new StringBuilder();
                for (int n : nums) {
                    if (mac.length() > 0) mac.append(':');
                    mac.append(String.format(Locale.US, "%02X", n & 0xFF));
                }
                st.value = mac.toString();
                return;
            }
        }
        if (st.type == 4) {
            st.value = join.toString();
        } else if (st.type == 3) {
            st.value = trimNum(join.toString());
        } else {
            st.value = st.values.size() > 12 ? cut(join.toString(), 90) : join.toString();
        }
        st.on = st.boolValue && st.on;
    }

    private static String trimNum(String s) {
        try {
            double d = Double.parseDouble(s);
            if (d == Math.rint(d)) return String.valueOf((long) d);
            return String.format(Locale.US, "%.2f", d).replaceAll("0+$", "").replaceAll("\\.$", "");
        } catch (Exception e) {
            return s;
        }
    }

    private static String cut(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n - 1) + "…";
    }

    // ---------- versions / options / devices ----------

    private void readVersions(Snap s, SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("select ID,Name,Version,Date from versions order by ID,Name", null)) {
            while (c.moveToNext()) {
                Version v = new Version();
                v.id = c.getInt(0);
                v.name = nz(c.getString(1));
                v.version = nz(c.getString(2)).trim();
                v.date = nz(c.getString(3)).trim();
                s.versions.add(v);
            }
        } catch (Exception ignored) { }
    }

    private void readOptions(Snap s, SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("select name,value from sw_option order by name", null)) {
            while (c.moveToNext()) {
                Option o = new Option();
                o.name = nz(c.getString(0));
                o.value = c.getInt(1);
                o.desc = dd("flags", o.name);
                s.options.add(o);
            }
        } catch (Exception ignored) { }
    }

    private void readDevices(Snap s, SQLiteDatabase db) {
        String[] labels = {"USB 3G", "USB WiFi", "Bluetooth DUN", "Bluetooth PAN", "USB CDC"};
        try (Cursor c = db.rawQuery("select device_type,priority,roaming,usability from devices order by priority", null)) {
            while (c.moveToNext()) {
                Device d = new Device();
                d.type = c.getInt(0);
                d.priority = c.getInt(1);
                d.roaming = c.getInt(2);
                d.usability = c.getInt(3);
                d.label = d.type >= 0 && d.type < labels.length ? labels[d.type] : "tip " + d.type;
                s.devices.add(d);
            }
        } catch (Exception ignored) { }
    }

    private void readWifi(Snap s, SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("select ssid,encryption,authentication,passphrase,dhcp,ip,netmask,gateway from wifi limit 1", null)) {
            if (c.moveToNext()) {
                s.wifi.ssid = nz(c.getString(0));
                s.wifi.encryption = c.getInt(1);
                s.wifi.authentication = c.getInt(2);
                s.wifi.passphrase = nz(c.getString(3));
                s.wifi.dhcp = c.getInt(4);
                s.wifi.ip = nz(c.getString(5));
                s.wifi.netmask = nz(c.getString(6));
                s.wifi.gateway = nz(c.getString(7));
            }
        } catch (Exception ignored) { }
    }

    // ---------- dictionar ----------

    String dd(String group, String key) {
        JSONObject g = dict().optJSONObject(group);
        return g == null ? "" : g.optString(key, "");
    }

    private JSONObject dict() {
        if (dict == null) {
            try (InputStream in = ctx.getAssets().open("dict.json")) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) bo.write(b, 0, n);
                dict = new JSONObject(bo.toString("UTF-8"));
            } catch (Exception e) {
                dict = new JSONObject();
            }
        }
        return dict;
    }

    static String nz(String s) { return s == null ? "" : s; }

    /** Valoare prietenoasa pentru o cheie cunoscuta (altfel valoarea bruta). */
    static String pretty(Setting s) {
        if (s == null) return "";
        if (s.type == 2) return s.on ? "DA" : "NU";
        return s.value;
    }
}
