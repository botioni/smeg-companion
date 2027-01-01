package ro.smegbridge;

import android.content.Context;
import android.net.Network;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Transfer harta 020: net -> card ESP (WiFi) -> unitate (telnet/xcopy) + backup/restore. */
final class MapDeploy {
    static final String UNIT_MAP = "/sdhc:0/MAPPE/020";
    static final String ESP_MAP = "MAPFILES";
    static final String ESP_BKP = "MAPBACKUP";
    private static final Pattern LS_PAT = Pattern.compile(
            "([-d])[rwxAsStT-]{9}\\s+(\\d+)\\s+(\\d+)\\s+(\\d+)\\s+(\\d+)\\s+"
            + "[A-Z][a-z]{2}\\s+\\d+\\s+(?:[\\d:]+|\\d{4})\\s+"
            + "(.+?)(?=[-d][rwxAsStT-]{9}\\s+\\d+\\s+\\d+|\\s|$)");

    private MapDeploy() { }

    interface Listener { void progress(int pct, String step, String logAdd, boolean fail); }
    interface Prog { void on(long done, long total); }

    static final class LsEntry {
        final String name; final long size; final boolean dir;
        LsEntry(String n, long s, boolean d) { name = n; size = s; dir = d; }
    }

    private static String mb(long b) { return String.format(Locale.US, "%.1f", b / 1048576.0); }

    private static String tail(String s, int n) {
        if (s == null) return "";
        s = s.replace("\r", "").trim();
        return s.length() <= n ? s : s.substring(s.length() - n);
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
    }

    // ---------------- descarcare URL -> fisier local ----------------
    static void downloadUrl(String urlIn, File dst, Prog cb) throws Exception {
        String u = urlIn.trim();
        if (!u.contains("://")) u = "http://" + u;
        URL url = new URL(u);
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setInstanceFollowRedirects(true);
        c.setConnectTimeout(15000);
        c.setReadTimeout(90000);
        c.setUseCaches(false);
        c.setRequestProperty("User-Agent", "SMEGBridge/11.52");
        int code = c.getResponseCode();
        if (code >= 400) throw new Exception("HTTP " + code + " de la " + u);
        long total = c.getContentLengthLong();
        long done = 0;
        long lastUi = 0;
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                long now = System.currentTimeMillis();
                if (cb != null && now - lastUi >= 150) {
                    lastUi = now;
                    cb.on(done, total);
                }
            }
        } catch (Exception e) {
            // anumite conexiuni nu permit getInputStream dupa redirect; eroarea originala se pastreaza
            try { dst.delete(); } catch (Exception ignored) { }
            throw e;
        } finally {
            c.disconnect();
        }
        if (total > 0 && done != total) {
            dst.delete();
            throw new Exception("Descarcare incompleta: " + done + " / " + total + " B");
        }
        if (cb != null) cb.on(done, total);
    }

    // ---------------- ESP: /api/sd_reload ----------------
    static String espSdReload(Network net, Context ctx) {
        try {
            String js = EspAp.get(net, EspAp.base(ctx) + "/api/sd_reload", 30000);
            return js == null ? "" : js.trim();
        } catch (Exception e) {
            return "ERR " + e.getMessage();
        }
    }

    private static long jsonLong(String js, String key) {
        if (js == null) return -1;
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)").matcher(js);
        return m.find() ? Long.parseLong(m.group(1)) : -1;
    }

    // ---------------- upload ZIP pe cardul ESP ----------------
    /** mode = "mapfiles" (doar intrari MAPFILES/...) sau "official" (toate fisierele, radacina card). */
    static void uploadZip(Network net, Context ctx, File zipFile, String mode, Listener l) throws Exception {
        List<ZipEntry> files = new ArrayList<>();
        long totalBytes = 0;
        try (ZipFile zf = new ZipFile(zipFile)) {
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String n = e.getName().replace('\\', '/');
                while (n.startsWith("./")) n = n.substring(2);
                if (n.startsWith("/") || n.contains("..")) continue;
                if ("mapfiles".equals(mode) && !n.startsWith(ESP_MAP + "/")) continue;
                if (e.getSize() < 0) throw new Exception("ZIP fara dimensiune pentru " + n);
                files.add(e);
                totalBytes += e.getSize();
            }
        }
        if (files.isEmpty()) throw new Exception("ZIP-ul nu are fisiere de trimis (mod " + mode + ")");
        final long totalB = totalBytes;
        final int totalF = files.size();

        l.progress(0, "Verific cardul ESP...", "ZIP: " + files.size() + " fisiere, " + mb(totalBytes) + " MB (mod " + mode + ")", false);
        String rl = espSdReload(net, ctx);
        long free = jsonLong(rl, "free");
        String freeTxt = free > 0 ? ("spatiu liber " + mb(free) + " MB") : rl;
        l.progress(1, "Card ESP: " + freeTxt, "sd_reload: " + tail(rl, 200), false);

        String base = EspAp.base(ctx);
        List<String> manifest = new ArrayList<>();
        long doneBytes = 0;
        final long[] lastUi = {0};
        int idx = 0;
        try (ZipFile zf = new ZipFile(zipFile)) {
            for (ZipEntry ent : files) {
                String name = ent.getName().replace('\\', '/');
                while (name.startsWith("./")) name = name.substring(2);
                int sl = name.lastIndexOf('/');
                String dir = sl >= 0 ? name.substring(0, sl) : "";
                String fn = sl >= 0 ? name.substring(sl + 1) : name;
                if (fn.isEmpty()) continue;
                if (fn.length() > 150 || dir.length() > 110)
                    throw new Exception("Cale prea lunga pentru ESP: " + name);
                for (String seg : dir.split("/")) {
                    if (seg.length() > 48 || seg.equals(".") || seg.equals(".."))
                        throw new Exception("Folder invalid pentru ESP: " + dir);
                    for (int i = 0; i < seg.length(); i++) {
                        char c = seg.charAt(i);
                        if (c < 32 || "\\:*?\"<>|".indexOf(c) >= 0)
                            throw new Exception("Caracter invalid in folder: " + dir);
                    }
                }
                for (int i = 0; i < fn.length(); i++) {
                    char c = fn.charAt(i);
                    if (c < 32 || "\\/:*?\"<>|".indexOf(c) >= 0)
                        throw new Exception("Caracter invalid in nume: " + fn);
                }
                final long esz = ent.getSize();
                final int eidx = ++idx;
                final long baseDone = doneBytes;
                String url = base + "/api/upload?dir=" + enc(dir) + "&name=" + enc(fn);
                final EspAp.Src src = new EspAp.Src() {
                    @Override public InputStream open() throws Exception { return zf.getInputStream(ent); }
                    @Override public long length() { return esz; }
                };
                final String showName = (dir.isEmpty() ? "" : dir + "/") + fn;
                int pct0 = totalB <= 0 ? 0 : (int) (doneBytes * 97 / totalB) + 2;
                l.progress(pct0, "Fisier " + eidx + "/" + files.size() + ": " + showName + " (" + mb(esz) + " MB)",
                        eidx == 1 || esz > 4 * 1024 * 1024 ? ("Trimit " + showName + " (" + esz + " B)...") : null, false);
                String resp;
                try {
                    resp = EspAp.postStream(net, url, src, "application/octet-stream", (sent, tot) -> {
                        long now = System.currentTimeMillis();
                        if (now - lastUi[0] >= 200) {
                            lastUi[0] = now;
                            long overall = baseDone + sent;
                            int pct = totalB <= 0 ? 0 : (int) (overall * 97 / totalB) + 2;
                            l.progress(pct, "Fisier " + eidx + "/" + totalF + ": " + showName
                                    + " " + (sent * 100 / Math.max(1, tot)) + "%", null, false);
                        }
                    });
                } catch (Exception ex) {
                    throw new Exception("Upload " + showName + ": " + ex.getMessage());
                }
                if (resp == null || !resp.contains("\"ok\":true"))
                    throw new Exception("ESP refuza " + showName + ": " + tail(resp, 200));
                long got = jsonLong(resp, "size");
                if (got >= 0 && got != esz)
                    throw new Exception("Dimensiune diferita la " + showName + ": " + got + " != " + esz);
                if ("mapfiles".equals(mode)) manifest.add(esz + "\t" + name.substring((ESP_MAP + "/").length()));
                doneBytes += esz;
                int pct = totalBytes <= 0 ? 99 : (int) (doneBytes * 97 / totalBytes) + 2;
                l.progress(pct, "Scris: " + showName, null, false);
            }
        }
        if ("mapfiles".equals(mode)) {
            File mf = manifestFile(ctx);
            StringBuilder sb = new StringBuilder();
            for (String s : manifest) sb.append(s).append('\n');
            try (FileOutputStream fo = new FileOutputStream(mf)) {
                fo.write(sb.toString().getBytes("UTF-8"));
            }
            l.progress(99, "Manifest salvat (" + manifest.size() + " fisiere)", "Manifest: " + mf.getName(), false);
        }
        l.progress(100, "Gata: " + files.size() + " fisiere pe card ESP (" + mb(totalBytes) + " MB)",
                "Transfer ESP complet: " + files.size() + " fisiere, " + totalBytes + " B.", false);
    }

    static File manifestFile(Context ctx) {
        return new File(ctx.getFilesDir(), "map_patch_manifest.tsv");
    }

    // ---------------- telnet pe unitate (comenzi lungi) ----------------
    private static String runUnit(Context ctx, Network net, String cmd, long maxMs, long idleMs,
                                  Telnet.LineWatch watch) throws Exception {
        String host;
        int port;
        if (net != null) {
            host = EspAp.host(ctx);
            port = 2323;
        } else {
            String wifi = EspAp.connectedSsid(ctx);
            String uip = Bt.prefs(ctx).getString("unit_ip", "");
            if ((wifi != null && wifi.equalsIgnoreCase(EspAp.ssid(ctx))) || uip == null || uip.isEmpty()) {
                host = EspAp.host(ctx);
                port = 2323;
            } else {
                host = uip;
                port = 23;
            }
        }
        String out = Telnet.runLong(net, host, port, cmd, maxMs, idleMs, watch);
        if (out != null && out.startsWith("ERR ")) throw new Exception(out.trim());
        return out == null ? "" : out;
    }

    static Map<String, LsEntry> parseLs(String raw) {
        Map<String, LsEntry> out = new LinkedHashMap<>();
        if (raw == null) return out;
        String flat = raw.replace("\r", "").replace("\n", "");
        Matcher m = LS_PAT.matcher(flat);
        // Liniile pot fi rupte de terminal la orice coloana (pana si in mijlocul numelui/campurilor),
        // de aceea toate newline-urile sunt scoase inainte de potrivire.
        while (m.find()) {
            String name = m.group(6);
            boolean dir = name.endsWith("/");
            String n = dir ? name.substring(0, name.length() - 1) : name;
            if (n.equals(".") || n.equals("..") || n.isEmpty()) continue;
            long size = Long.parseLong(m.group(5));
            out.put(n, new LsEntry(n, size, dir));
        }
        return out;
    }

    private static String flatText(String out) {
        return out == null ? "" : out.replace("\r", "").replace("\n", "");
    }

    private static int lastValue(String out) {
        Matcher m = Pattern.compile("value\\s*=\\s*(-?\\d+)").matcher(flatText(out));
        int v = Integer.MIN_VALUE;
        while (m.find()) {
            try { v = Integer.parseInt(m.group(1)); } catch (Exception ignored) { }
        }
        return v;
    }

    private static int countOcc(String out, String needle) {
        String s = flatText(out);
        int n = 0, p = 0;
        while ((p = s.indexOf(needle, p)) >= 0) { n++; p += needle.length(); }
        return n;
    }

    private static Map<String, LsEntry> lsUnit(Context ctx, Network net, String dir, Listener l) throws Exception {
        String raw = runUnit(ctx, net, "ls(\"" + dir + "\",1)", 120000, 20000, null);
        Map<String, LsEntry> m = parseLs(raw);
        if (m.isEmpty()) throw new Exception("Nu pot lista " + dir + " pe unitate:\n" + tail(raw, 400));
        return m;
    }

    // ---------------- backup harta veche: unitate -> ESP ----------------
    static String backupMap(Context ctx, Network net, Listener l) throws Exception {
        l.progress(-1, "Citesc lista hartii de pe unitate...", "Backup: citesc " + UNIT_MAP, false);
        Map<String, LsEntry> src = lsUnit(ctx, net, UNIT_MAP, l);
        long srcBytes = 0;
        int srcFiles = 0;
        for (LsEntry e : src.values()) if (!e.dir) { srcBytes += e.size; srcFiles++; }
        if (srcFiles == 0) throw new Exception("Folderul " + UNIT_MAP + " nu are fisiere pe unitate.");

        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String bname = "020_" + ts;
        String dstRoot = "/bd0/" + ESP_BKP;
        String dst = dstRoot + "/" + bname;
        l.progress(-1, "Backup harta veche pe cardul ESP (" + srcFiles + " fisiere in radacina, " + mb(srcBytes) + " MB)...",
                "Backup: " + UNIT_MAP + " -> " + dst, false);

        String r1 = runUnit(ctx, net, "mkdir(\"" + dstRoot + "\")", 30000, 6000, null);
        l.progress(-1, "Creez folderul de backup...", "mkdir " + dstRoot + ": " + tail(r1, 160), false);
        String r2 = runUnit(ctx, net, "mkdir(\"" + dst + "\")", 30000, 6000, null);
        l.progress(-1, "Creez folderul de backup...", "mkdir " + dst + ": " + tail(r2, 160), false);

        final int[] copied = {0};
        final long[] lastUi = {0};
        final String[] lastName = {""};
        Telnet.LineWatch w = line -> {
            if (line != null && line.contains("copying file ")) {
                copied[0]++;
                int p = line.indexOf("copying file ");
                String s = line.substring(p + 13).trim();
                int arrow = s.indexOf(" -> ");
                if (arrow > 0) s = s.substring(0, arrow);
                lastName[0] = s;
                long now = System.currentTimeMillis();
                if (now - lastUi[0] >= 700 || copied[0] <= 2) {
                    lastUi[0] = now;
                    l.progress(-1, "Backup: copiate " + copied[0] + " fisiere (ultimul: " + tail(s, 70) + ")",
                            copied[0] <= 3 ? ("copiez " + s) : null, false);
                }
            }
        };
        String out = runUnit(ctx, net, "xcopy(\"" + UNIT_MAP + "\",\"" + dst + "\")",
                60L * 60 * 1000, 5L * 60 * 1000, w);
        int v = lastValue(out);
        int nfiles = countOcc(out, "copying file ");
        if (v != Integer.MIN_VALUE && v != 0)
            throw new Exception("xcopy backup a returnat " + v + "\n" + tail(out, 500));
        if (nfiles == 0) throw new Exception("xcopy backup nu a copiat niciun fisier:\n" + tail(out, 500));

        l.progress(-1, "Verific backupul pe cardul ESP...", "Verific " + dst, false);
        Map<String, LsEntry> copy = lsUnit(ctx, net, dst, l);
        int mismatch = 0, checked = 0;
        for (LsEntry e : src.values()) {
            if (e.dir) continue;
            LsEntry c = copy.get(e.name);
            checked++;
            if (c == null || c.size != e.size) mismatch++;
        }
        String msg = "Backup gata: " + dst + " (" + nfiles + " fisiere copiate xcopy; verificat " + checked
                + "/" + srcFiles + " fisiere radacina, " + mismatch + " nepotriviri)";
        if (mismatch > 0) throw new Exception(msg + "\n" + tail(out, 300));
        l.progress(100, "Backup gata: " + bname, msg, false);
        return dst;
    }

    // ---------------- copiere din ESP in unitate ----------------
    static String copyMapFilesToUnit(Context ctx, Network net, Listener l) throws Exception {
        l.progress(-1, "Verific /bd0/" + ESP_MAP + "...", null, false);
        Map<String, LsEntry> src = lsUnit(ctx, net, "/bd0/" + ESP_MAP, l);
        if (src.isEmpty()) throw new Exception("Nu gasesc /bd0/" + ESP_MAP + " pe cardul ESP.");
        l.progress(-1, "Copiaza /bd0/" + ESP_MAP + " -> " + UNIT_MAP + " (poate dura cateva minute)...",
                "xcopy /bd0/" + ESP_MAP + " -> " + UNIT_MAP, false);

        final int[] copied = {0};
        final long[] lastUi = {0};
        Telnet.LineWatch w = line -> {
            if (line != null && line.contains("copying file ")) {
                copied[0]++;
                int p = line.indexOf("copying file ");
                String s = line.substring(p + 13).trim();
                int arrow = s.indexOf(" -> ");
                if (arrow > 0) s = s.substring(0, arrow);
                long now = System.currentTimeMillis();
                if (now - lastUi[0] >= 700 || copied[0] <= 2) {
                    lastUi[0] = now;
                    l.progress(-1, "Copiez in unitate: " + copied[0] + " fisiere (ultimul: " + tail(s, 70) + ")",
                            copied[0] <= 3 ? ("copiez " + s) : null, false);
                }
            }
        };
        String out = runUnit(ctx, net, "xcopy(\"/bd0/" + ESP_MAP + "\",\"" + UNIT_MAP + "\")",
                60L * 60 * 1000, 5L * 60 * 1000, w);
        int v = lastValue(out);
        int nfiles = countOcc(out, "copying file ");
        if (v != Integer.MIN_VALUE && v != 0)
            throw new Exception("xcopy in unitate a returnat " + v + "\n" + tail(out, 600));
        if (nfiles == 0) throw new Exception("xcopy nu a copiat niciun fisier:\n" + tail(out, 500));

        l.progress(-1, "Verific fisierele copiate pe unitate...", "Verific " + UNIT_MAP, false);
        Map<String, LsEntry> unit = lsUnit(ctx, net, UNIT_MAP, l);
        File mf = manifestFile(ctx);
        int mismatches = 0, checked = 0;
        if (mf.exists()) {
            try {
                for (String ln : new String(java.nio.file.Files.readAllBytes(mf.toPath()), "UTF-8").split("\n")) {
                    ln = ln.trim();
                    if (ln.isEmpty()) continue;
                    String[] p = ln.split("\t", 2);
                    if (p.length != 2) continue;
                    long sz = Long.parseLong(p[0]);
                    String rel = p[1].replace('\\', '/');
                    if (rel.contains("/")) continue;
                    LsEntry u = unit.get(rel);
                    checked++;
                    if (u == null || u.size != sz) {
                        mismatches++;
                        l.progress(-1, "Diferenta la " + rel + ": " + (u == null ? "lipsa" : u.size) + " vs " + sz, null, false);
                    }
                }
            } catch (Exception e) {
                l.progress(-1, "Nu pot citi manifestul: " + e, null, false);
            }
        }
        String msg = "Copiate " + nfiles + " fisiere in " + UNIT_MAP + "; verificate " + checked
                + " fisiere radacina, " + mismatches + " nepotriviri. Reboot unitate pentru reincarcarea hartii.";
        if (mismatches > 0) throw new Exception("Verificare esuata: " + msg + "\n" + tail(out, 500));
        l.progress(100, "Copiere gata pe unitate", msg, false);
        return msg;
    }

    static List<String> listBackups(Context ctx, Network net) throws Exception {
        List<String> out = new ArrayList<>();
        String raw = Telnet.runLong(net, EspAp.host(ctx), 2323, "ls(\"/bd0/" + ESP_BKP + "\",1)",
                120000, 15000, null);
        if (raw == null) return out;
        // daca telefonul nu e pe AP-ul ESP, incearca direct PAN
        if (raw.startsWith("ERR ") || parseLs(raw).isEmpty()) {
            String uip = Bt.prefs(ctx).getString("unit_ip", "");
            if (uip != null && !uip.isEmpty()) {
                raw = Telnet.runLong(null, uip, 23, "ls(\"/bd0/" + ESP_BKP + "\",1)", 120000, 15000, null);
            }
        }
        for (LsEntry e : parseLs(raw).values()) {
            if (e.dir && e.name.startsWith("020_")) out.add(e.name);
        }
        java.util.Collections.sort(out);
        java.util.Collections.reverse(out);
        return out;
    }

    static String restoreBackup(Context ctx, Network net, String name, Listener l) throws Exception {
        if (name == null || !name.matches("020_[0-9_]+"))
            throw new Exception("Nume backup invalid: " + name);
        String src = "/bd0/" + ESP_BKP + "/" + name;
        l.progress(-1, "Verific backupul " + src + "...", null, false);
        Map<String, LsEntry> bs = lsUnit(ctx, net, src, l);
        l.progress(-1, "Restaurez " + src + " -> " + UNIT_MAP + "...",
                "xcopy " + src + " -> " + UNIT_MAP, false);
        final int[] copied = {0};
        final long[] lastUi = {0};
        Telnet.LineWatch w = line -> {
            if (line != null && line.contains("copying file ")) {
                copied[0]++;
                long now = System.currentTimeMillis();
                if (now - lastUi[0] >= 700 || copied[0] <= 2) {
                    lastUi[0] = now;
                    l.progress(-1, "Restaulez: " + copied[0] + " fisiere...", null, false);
                }
            }
        };
        String out = runUnit(ctx, net, "xcopy(\"" + src + "\",\"" + UNIT_MAP + "\")",
                60L * 60 * 1000, 5L * 60 * 1000, w);
        int v = lastValue(out);
        int nfiles = countOcc(out, "copying file ");
        if (v != Integer.MIN_VALUE && v != 0)
            throw new Exception("xcopy restore a returnat " + v + "\n" + tail(out, 600));
        if (nfiles == 0) throw new Exception("xcopy restore nu a copiat niciun fisier:\n" + tail(out, 500));
        Map<String, LsEntry> unit = lsUnit(ctx, net, UNIT_MAP, l);
        int mismatch = 0, checked = 0;
        for (LsEntry e : bs.values()) {
            if (e.dir) continue;
            LsEntry u = unit.get(e.name);
            checked++;
            if (u == null || u.size != e.size) mismatch++;
        }
        String msg = "Restaurat " + name + ": " + nfiles + " fisiere copiate; verificate " + checked
                + " fisiere radacina, " + mismatch + " nepotriviri. Reboot unitate.";
        if (mismatch > 0) throw new Exception(msg);
        l.progress(100, "Restaurare gata: " + name, msg, false);
        return msg;
    }

    static void rebootUnit(Context ctx, Network net, Listener l) throws Exception {
        l.progress(-1, "Trimit reboot() unitatii...", null, false);
        String host;
        int port;
        if (net != null) {
            host = EspAp.host(ctx);
            port = 2323;
        } else {
            String wifi = EspAp.connectedSsid(ctx);
            String uip = Bt.prefs(ctx).getString("unit_ip", "");
            if ((wifi != null && wifi.equalsIgnoreCase(EspAp.ssid(ctx))) || uip == null || uip.isEmpty()) {
                host = EspAp.host(ctx);
                port = 2323;
            } else {
                host = uip;
                port = 23;
            }
        }
        String out = Telnet.runLong(net, host, port, "reboot()", 8000, 1500, null);
        l.progress(100, "Reboot trimis", "Raspuns: " + tail(out, 200), false);
    }

    // copiere fisier din content URI in cache (pentru ZipFile)
    static void copyUri(Context ctx, android.net.Uri uri, File dst, Prog cb) throws Exception {
        long total = -1;
        try (android.database.Cursor c = ctx.getContentResolver().query(uri,
                new String[]{android.provider.OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) total = c.getLong(0);
        } catch (Exception ignored) { }
        long done = 0;
        long lastUi = 0;
        try (InputStream in = ctx.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(dst)) {
            if (in == null) throw new Exception("Nu pot citi fisierul selectat");
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                long now = System.currentTimeMillis();
                if (cb != null && now - lastUi >= 150) {
                    lastUi = now;
                    cb.on(done, total);
                }
            }
        }
        if (cb != null) cb.on(done, total);
    }
}
