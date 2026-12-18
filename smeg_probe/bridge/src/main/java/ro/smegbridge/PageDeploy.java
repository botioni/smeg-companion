package ro.smegbridge;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Pagina unitatii: generare our.html (din assets), export pe stick, instalare/revine prin telnet. */
final class PageDeploy {
    private PageDeploy() { }

    static String pageIp(Context c) {
        String s = Bt.prefs(c).getString("page_ip", "");
        if (s != null && !s.trim().isEmpty()) return s.trim();
        String pan = Net.panIp();
        if (pan != null) return pan;
        String loc = Net.localIp();
        return loc == null ? "10.165.237.41" : loc;
    }

    static String unitIp(Context c) {
        return Bt.prefs(c).getString("unit_ip", "");
    }

    private static boolean isUnitStyle(Context c) {
        return "unit".equals(Bt.prefs(c).getString("page_style", "classic"));
    }

    private static boolean isWide(Context c) {
        return Bt.prefs(c).getBoolean("page_wide", false);
    }

    static String styleLabel(Context c) {
        return "Stil pagina: " + (isUnitStyle(c) ? "Unit (stil unitate)" : "Clasic (dashboard)");
    }

    static String wideLabel(Context c) {
        return "Layout unit: " + (isWide(c) ? "LAT" : "NORMAL");
    }

    static void toggleStyle(Context c) {
        Bt.prefs(c).edit().putString("page_style", isUnitStyle(c) ? "classic" : "unit").apply();
    }

    static void toggleWide(Context c) {
        Bt.prefs(c).edit().putBoolean("page_wide", !isWide(c)).apply();
    }

    static String localPage(Context c, String ip) {
        try (InputStream in = c.getAssets().open(isUnitStyle(c) ? "portal/unit.html" : "portal/dashboard.html")) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            String html = bo.toString("UTF-8");
            if (ip == null || ip.trim().isEmpty()) ip = "10.165.237.41";
            String out = html.replaceAll("var B='[^']*';", "var B='http://" + ip + ":8080';");
            int pb = isUnitStyle(c) ? PortalServer.UNIT_BUILD : PortalServer.PAGE_BUILD;
            out = out.replaceAll("var PB=\\d+;", "var PB=" + pb + ";");
            android.content.SharedPreferences p = Bt.prefs(c);
            int top = p.getInt("top_offset", 62);
            int left = p.getInt("left_offset", 56);
            int bot = p.getInt("bottom_offset", 16);
            int right = p.getInt("right_offset", 10);
            out = out.replaceAll("var TOPP=\\d+;", "var TOPP=" + top + ";");
            out = out.replaceAll("var LEFTP=\\d+;", "var LEFTP=" + left + ";");
            out = out.replaceAll("var BOTP=\\d+;", "var BOTP=" + bot + ";");
            out = out.replaceAll("var RIGHTP=\\d+;", "var RIGHTP=" + right + ";");
            if (isUnitStyle(c) && isWide(c)) out = WideLayout.apply(out).replace("var WIDE=0;", "var WIDE=1;");
            return out;
        } catch (Exception e) {
            return "<html><body>Eroare pagina: " + e + "</body></html>";
        }
    }

    /** Gaseste unitatea in reteaua PAN (port 23) si salveaza unit_ip. */
    static String findUnit(Context c) {
        String pan = Net.panIp();
        if (pan == null) {
            String cur = unitIp(c);
            return cur.isEmpty() ? null : cur;
        }
        String cur = unitIp(c);
        if (!cur.isEmpty() && UnitAddr.sameNet(cur, pan)) {
            String t = Telnet.run(cur, 23, "i", 1500);
            if (t != null && !t.contains("ERR ")) return cur;
        }
        String f = UnitAddr.findUnit(pan, 23);
        if (f != null) {
            Bt.prefs(c).edit().putString("unit_ip", f).apply();
        }
        return f;
    }

    static String ensureUnit(Context c) {
        String cur = unitIp(c);
        if (!cur.isEmpty()) return cur;
        return findUnit(c);
    }

    private static String shortOut(String s) {
        if (s == null) return "";
        s = s.replace("\r", "").trim();
        if (s.length() > 900) s = s.substring(0, 900) + "...";
        return s;
    }

    static String checkUnit(Context c, StringBuilder log) {
        String ip = ensureUnit(c);
        if (ip == null) {
            log.append("Nu am gasit unitatea. Conecteaza telefonul la unitate pe Bluetooth PAN (bt-pan).\n");
            return log.toString();
        }
        log.append("Unitate: ").append(ip).append("\n");
        log.append("--- version ---\n").append(shortOut(Telnet.run(ip, 23, "version", 2500))).append("\n");
        log.append("--- /USER_DATA/internet_user ---\n")
           .append(shortOut(Telnet.run(ip, 23, "ll(\"/USER_DATA/internet_user\",1)", 4000))).append("\n");
        return log.toString();
    }

    static String deployFromStick(Context c, StringBuilder log) {
        String ip = ensureUnit(c);
        if (ip == null) {
            log.append("Nu am gasit unitatea (bt-pan / unit_ip).\n");
            return log.toString();
        }
        log.append("Unitate: ").append(ip).append("\n");
        String bd = Telnet.run(ip, 23, "ll(\"/bd0\",1)", 5000);
        if (bd == null || !bd.toLowerCase().contains("our.html")) {
            log.append("Nu gasesc /bd0/our.html pe stick. Fa intai pasul 2 (Exporta pe stick) si pune stick-ul in unitate.\n");
            return log.toString();
        }
        log.append("Stick OK: /bd0/our.html prezent.\n");
        log.append("mkdir: ").append(shortOut(Telnet.run(ip, 23, "mkdir(\"/USER_DATA/internet_user\")", 4000))).append("\n");
        log.append("backup: ").append(shortOut(Telnet.run(ip, 23,
                "cp(\"/USER_DATA/internet_user/our.html\",\"/USER_DATA/internet_user/our.bak\")", 8000))).append("\n");
        log.append("copiez de pe stick in unitate...\n");
        log.append("cp: ").append(shortOut(Telnet.run(ip, 23,
                "cp(\"/bd0/our.html\",\"/USER_DATA/internet_user/our.html\")", 20000))).append("\n");
        log.append("ll: ").append(shortOut(Telnet.run(ip, 23,
                "ll(\"/USER_DATA/internet_user\",1)", 5000))).append("\n");
        String suf = String.valueOf(System.currentTimeMillis() % 100000);
        String setCmd = "taskSpawn(\"tUrl" + suf + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", \"/USER_DATA/internet_user/our.html\", 0)";
        log.append("portal: ").append(shortOut(Telnet.run(ip, 23, setCmd, 4000))).append("\n");
        String saveCmd = "taskSpawn(\"tDbSave" + suf + "\", 100, 0, 30000, 0x010fc454, \"up_config\")";
        log.append("save db: ").append(shortOut(Telnet.run(ip, 23, saveCmd, 4000))).append("\n");
        try { Thread.sleep(600); } catch (InterruptedException ignored) { }
        log.append("Gata. Redeschide Internet pe unitate (sau reboot).\n");
        return log.toString();
    }

    static String restoreOriginal(Context c, StringBuilder log) {
        String ip = ensureUnit(c);
        if (ip == null) {
            log.append("Nu am gasit unitatea (bt-pan / unit_ip).\n");
            return log.toString();
        }
        log.append("Unitate: ").append(ip).append("\n");
        log.append("restaurez our.html din backup (daca exista)...\n");
        log.append("cp: ").append(shortOut(Telnet.run(ip, 23,
                "cp(\"/USER_DATA/internet_user/our.bak\",\"/USER_DATA/internet_user/our.html\")", 8000))).append("\n");
        String suf = String.valueOf(System.currentTimeMillis() % 100000);
        String setCmd = "taskSpawn(\"tUrl" + suf + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", \"/SYSTEM/internet_default/portal/index.html\", 0)";
        log.append("portal original: ").append(shortOut(Telnet.run(ip, 23, setCmd, 4000))).append("\n");
        String saveCmd = "taskSpawn(\"tDbSave" + suf + "\", 100, 0, 30000, 0x010fc454, \"up_config\")";
        log.append("save db: ").append(shortOut(Telnet.run(ip, 23, saveCmd, 4000))).append("\n");
        try { Thread.sleep(600); } catch (InterruptedException ignored) { }
        log.append("Portal revenit la originalul unitatii. Redeschide Internet pe unitate.\n");
        return log.toString();
    }

    static String telnetCommand(Context c, String cmd) {
        String ip = ensureUnit(c);
        if (ip == null) return "Nu am gasit unitatea (bt-pan / unit_ip).";
        return "$ " + cmd + "\n" + shortOut(Telnet.run(ip, 23, cmd, 5000));
    }
}
