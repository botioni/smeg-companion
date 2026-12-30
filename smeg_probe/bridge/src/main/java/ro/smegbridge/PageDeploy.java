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
        return "192.168.0.2";   // fara PAN: dongle-ul ESP
    }

    static String portalUrl(Context c) {
        return "http://" + pageIp(c) + ":8080/unit.html";
    }

    /** Valoarea pentru up_config.internet.URL_Proxy; "" = fara proxy. */
    static String proxyValue(Context c) {
        String m = Bt.prefs(c).getString("proxy_mode", "none");
        if ("esp".equals(m)) return "192.168.0.2:8080";
        if ("pan".equals(m)) {
            String pan = Net.panIp();
            return (pan == null || pan.isEmpty() ? "192.168.0.2" : pan) + ":8080";
        }
        if ("custom".equals(m)) return Bt.prefs(c).getString("proxy_custom", "").trim();
        return "";
    }

    static String proxyLabel(Context c) {
        String v = proxyValue(c);
        return "Proxy unitate (URL_Proxy): " + (v.isEmpty() ? "Fara (gol)" : v);
    }

    static void setProxyMode(Context c, String mode, String custom) {
        android.content.SharedPreferences.Editor e = Bt.prefs(c).edit();
        e.putString("proxy_mode", mode);
        if (custom != null) e.putString("proxy_custom", custom.trim());
        e.apply();
    }

    /** Citeste URL_Proxy din unitate (pentru verificare). */
    static String readProxy(Context c) {
        String suf = String.valueOf(System.currentTimeMillis() % 10000);
        String r = runUnit(c, "taskSpawn(\"tGp" + suf + "\", 100, 0, 30000, 0x01114ba4, \"up_config\", \"internet\", \"URL_Proxy\")", 5000);
        if (r == null) return "?";
        for (String ln : r.split("\n")) {
            if (ln.contains("URL_Proxy")) return ln.trim();
        }
        return r.replace("\r", "").trim();
    }

    /** Scrie URL_Proxy pe unitate; gol = sterge proxy-ul (browserul cere direct). */
    static String applyProxy(Context c, StringBuilder log) {
        return applyProxy(c, null, null, log);
    }

    static String applyProxy(Context c, android.net.Network net, String espHost, StringBuilder log) {
        String v = proxyValue(c);
        log.append("Proxy URL_Proxy = ").append(v.isEmpty() ? "(gol / fara proxy)" : v).append("\n");
        String suf = String.valueOf(System.currentTimeMillis() % 100000);
        String setCmd = "taskSpawn(\"tPx" + suf + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_Proxy\", \"" + v + "\", 0)";
        log.append("proxy: ").append(shortOut(runUnitVia(c, net, espHost, setCmd, 4000))).append("\n");
        String saveCmd = "taskSpawn(\"tDbSave" + suf + "\", 100, 0, 30000, 0x010fc454, \"up_config\")";
        log.append("save db: ").append(shortOut(runUnitVia(c, net, espHost, saveCmd, 4000))).append("\n");
        try { Thread.sleep(400); } catch (InterruptedException ignored) { }
        return log.toString();
    }

    /** Seteaza URL_PSA_portal direct la pagina servita de Bridge/ESP pe IP-ul ales. */
    static String deployDirect(Context c, StringBuilder log) {
        log.append("Tinta: ").append(targetLabel(c)).append("\n");
        String url = portalUrl(c);
        String suf = String.valueOf(System.currentTimeMillis() % 100000);
        String setCmd = "taskSpawn(\"tUrl" + suf + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", \"" + url + "\", 0)";
        log.append("portal: ").append(shortOut(runUnit(c, setCmd, 4000))).append("\n");
        String saveCmd = "taskSpawn(\"tDbSave" + suf + "\", 100, 0, 30000, 0x010fc454, \"up_config\")";
        log.append("save db: ").append(shortOut(runUnit(c, saveCmd, 4000))).append("\n");
        try { Thread.sleep(600); } catch (InterruptedException ignored) { }
        applyProxy(c, log);
        log.append("Portal direct: ").append(url).append("\nRedeschide Internet pe unitate (sau reboot).\n");
        return log.toString();
    }

    static String unitIp(Context c) {
        return Bt.prefs(c).getString("unit_ip", "");
    }

    private static boolean isWide(Context c) {
        return Bt.prefs(c).getBoolean("page_wide", false);
    }

    static String wideLabel(Context c) {
        return "Layout unit: " + (isWide(c) ? "LAT" : "NORMAL");
    }

    static void toggleWide(Context c) {
        Bt.prefs(c).edit().putBoolean("page_wide", !isWide(c)).apply();
    }

    static String localPage(Context c, String ip) {
        try (InputStream in = c.getAssets().open("portal/unit.html")) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            String html = bo.toString("UTF-8");
            if (ip == null || ip.trim().isEmpty()) ip = "192.168.0.2";
            String out = html.replaceAll("var B='[^']*';", "var B='http://" + ip + ":8080';");
            out = out.replaceAll("var PB=\\d+;", "var PB=" + PortalServer.UNIT_BUILD + ";");
            android.content.SharedPreferences p = Bt.prefs(c);
            int top = p.getInt("top_offset", 62);
            int left = p.getInt("left_offset", 56);
            int bot = p.getInt("bottom_offset", 16);
            int right = p.getInt("right_offset", 10);
            out = out.replaceAll("var TOPP=\\d+;", "var TOPP=" + top + ";");
            out = out.replaceAll("var LEFTP=\\d+;", "var LEFTP=" + left + ";");
            out = out.replaceAll("var BOTP=\\d+;", "var BOTP=" + bot + ";");
            out = out.replaceAll("var RIGHTP=\\d+;", "var RIGHTP=" + right + ";");
            if (isWide(c)) out = WideLayout.apply(out).replace("var WIDE=0;", "var WIDE=1;");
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

    /** Extrage cuvintele hex de pe linia de memorie vxWorks (fara adresa si fara zona ASCII). */
    private static int[] memWords(String out) {
        if (out == null) return new int[0];
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("0x[0-9a-fA-F]+:\\s+([0-9a-fA-F ]+?)\\s+\\*")
                .matcher(out);
        if (!m.find()) return new int[0];
        String[] t = m.group(1).trim().split("\\s+");
        int[] v = new int[t.length];
        try {
            for (int i = 0; i < t.length; i++) v[i] = (int) Long.parseLong(t[i], 16);
        } catch (Exception e) { return new int[0]; }
        return v;
    }

    /** Citeste valoarea de la adresa data prin `d`, cerand blocul aliniat la 16 octeti. */
    private static int readWord(Context c, long addr, int ms) {
        long base = addr & ~0xFL;
        int idx = (int) ((addr - base) / 4);
        String out = runUnit(c, String.format("d 0x%08x,4,4", base), ms);
        int[] w = memWords(out);
        return idx < w.length ? w[idx] : 0;
    }

    /** Se asigura ca unit_ip e in reteaua bt-pan curenta (rescan daca lipseste sau e din alta subretea). */
    private static String ensureUnitIp(Context c) {
        String cur = unitIp(c);
        String pan = UnitAddr.panIp();
        if (pan != null && (cur.isEmpty() || !UnitAddr.sameNet(cur, pan))) {
            String f = UnitAddr.findUnit(pan, 23);
            if (f != null) {
                Bt.prefs(c).edit().putString("unit_ip", f).apply();
                cur = f;
            }
        }
        return cur;
    }

    /** Comuta sursa audio a unitatii pe Bluetooth (POS_BT=8, sourceID=0x1e600) prin C_MGR_SRC::ActivateSourceID. */
    static String switchSourceBt(Context c) {
        StringBuilder log = new StringBuilder();
        try {
            ensureUnitIp(c);
            String raw = runUnit(c, "d 0x03677a10,1,4", 5000);
            int[] w = memWords(raw);
            int inst = w.length > 0 ? w[0] : 0;
            log.append("Unitate: ").append(targetLabel(c)).append("\n");
            log.append("mem: ").append(shortOut(raw)).append("\n");
            log.append("C_MGR_SRC = 0x").append(String.format("%08x", inst)).append("\n");
            if (inst == 0 || (inst >>> 28) != 0) {
                log.append("Instanta C_MGR_SRC invalida (unitatea nu raspunde sau nu e pe Bluetooth)\n");
                return log.toString().trim();
            }
            String task = "tSBT" + (System.currentTimeMillis() % 100000);
            String cmd = "taskSpawn(\"" + task + "\",100,0,30000,0x01697958,0x"
                    + String.format("%08x", inst) + ",0x1e600)";
            log.append("cmd: ").append(cmd).append("\n");
            String r = runUnit(c, cmd, 5000);
            log.append("exec: ").append(shortOut(r)).append("\n");
            int pos = 0;
            for (int k = 0; k < 5; k++) {
                try { Thread.sleep(700); } catch (InterruptedException ignored) { }
                pos = readWord(c, (long) inst + 0xb4, 5000);
                if (pos == 8) break;
            }
            log.append("Sursa curenta (SchedulPos) = ").append(pos)
               .append(pos == 8 ? " (Bluetooth OK)" : " (a?teptat 8)").append("\n");
            if (pos != 8) {
                // fallback: ForceSchedulerPosition(inst, POS_BT=8, 1, 1)
                String ftask = "tSF" + (System.currentTimeMillis() % 100000);
                String fcmd = "taskSpawn(\"" + ftask + "\",100,0,30000,0x016977d0,0x"
                        + String.format("%08x", inst) + ",8,1,1)";
                log.append("fallback: ").append(fcmd).append("\n");
                String fr = runUnit(c, fcmd, 5000);
                log.append("fallback exec: ").append(shortOut(fr)).append("\n");
                try { Thread.sleep(900); } catch (InterruptedException ignored) { }
                pos = readWord(c, (long) inst + 0xb4, 5000);
                log.append("Sursa dupa fallback = ").append(pos)
                   .append(pos == 8 ? " (Bluetooth OK)" : " (tot nu e 8)").append("\n");
            }
        } catch (Exception e) {
            log.append("Eroare: ").append(e).append("\n");
        }
        return log.toString().trim();
    }

    /** Citeste ultima sursa salvata in up_common.supervisor.Last_Source (8 = Bluetooth); -1 daca nu se poate citi. */
    static int readLastSource(Context c) {
        try {
            ensureUnitIp(c);
            String task = "tLS" + (System.currentTimeMillis() % 100000);
            String cmd = "taskSpawn(\"" + task + "\",100,0,30000,0x01114ba4,\"up_common\",\"supervisor\",\"Last_Source\")";
            String out = runUnit(c, cmd, 5000);
            if (out == null) return -1;
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("supervisor\\.Last_Source\\.\\d+\\s*<int>\\s*:\\s*(-?\\d+)")
                    .matcher(out);
            if (m.find()) return Integer.parseInt(m.group(1));
        } catch (Exception ignored) { }
        return -1;
    }

    /** Comuta ecranul unitatii pe aplicatia Internet (butonul fizic F / psakey) prin C_BCM_KIM::SendKeyEventNoAutoRepeat. */
    static String switchScreenInternet(Context c) {
        StringBuilder log = new StringBuilder();
        try {
            ensureUnitIp(c);
            int kim = readWord(c, 0x036774d0L, 4000);
            log.append("C_BCM_KIM = 0x").append(String.format("%08x", kim)).append("\n");
            if (kim == 0 || (kim >>> 28) != 0) {
                log.append("Instanta C_BCM_KIM invalida (unitatea nu raspunde sau nu e pe Bluetooth)\n");
                return log.toString().trim();
            }
            String task = "tKF" + (System.currentTimeMillis() % 100000);
            String cmd = "taskSpawn(\"" + task + "\",100,0,30000,0x014da78c,0x"
                    + String.format("%08x", kim) + ",0x64ca,0x46,0)";
            log.append("cmd: ").append(cmd).append("\n");
            String r = runUnit(c, cmd, 4000);
            log.append("exec: ").append(shortOut(r)).append("\n");
            log.append("Tasta F (Internet/psakey) trimisa - OK\n");
        } catch (Exception e) {
            log.append("Eroare: ").append(e).append("\n");
        }
        return log.toString().trim();
    }

    private static String shortOut(String s) {
        if (s == null) return "";
        s = s.replace("\r", "").trim();
        if (s.length() > 900) s = s.substring(0, 900) + "...";
        return s;
    }

    private static boolean onEspAp(Context c) {
        try {
            String w = EspAp.connectedSsid(c);
            return w != null && w.equalsIgnoreCase(EspAp.ssid(c));
        } catch (Exception e) { return false; }
    }

    private static String targetLabel(Context c) {
        if (onEspAp(c) || unitIp(c).isEmpty()) return EspAp.host(c) + ":2323 (proxy ESP -> 10.0.0.2:23)";
        return unitIp(c) + ":23 (PAN)";
    }

    private static String runUnit(Context c, String cmd, int ms) {
        if (onEspAp(c) || unitIp(c).isEmpty())
            return Telnet.run(EspAp.host(c), 2323, cmd, ms);
        return Telnet.run(unitIp(c), 23, cmd, ms);
    }

    static String checkUnit(Context c, StringBuilder log) {
        log.append("Tinta: ").append(targetLabel(c)).append("\n");
        log.append("--- version ---\n").append(shortOut(runUnit(c, "version", 2500))).append("\n");
        log.append("--- /USER_DATA/internet_user ---\n")
           .append(shortOut(runUnit(c, "ll(\"/USER_DATA/internet_user\",1)", 4000))).append("\n");
        return log.toString();
    }

    private static String runUnitVia(Context c, android.net.Network net, String espHost, String cmd, int ms) {
        if (net != null) return Telnet.runNet(net, espHost == null || espHost.isEmpty() ? EspAp.host(c) : espHost, 2323, cmd, ms);
        return runUnit(c, cmd, ms);
    }

    static boolean uploadPageToEsp(Context c, android.net.Network net, String html, StringBuilder log) {
        try {
            String url = EspAp.base(c) + "/api/upload?name=our.html";
            byte[] bytes = html.getBytes("UTF-8");
            String r = EspAp.post(net, url, bytes, "text/html; charset=utf-8", null);
            log.append("scriu our.html in cardul ESP (").append(bytes.length).append(" B): ").append(shortOut(r)).append("\n");
            boolean ok = r != null && r.contains("\"ok\":true") && r.contains("\"size\":" + bytes.length);
            log.append(ok ? "Card ESP VERIFICAT: " + bytes.length + " B\n"
                          : "EROARE: cardul ESP nu confirma " + bytes.length + " B\n");
            return ok;
        } catch (Exception e) {
            log.append("Eroare upload card ESP: ").append(e).append("\n");
            return false;
        }
    }

    static String deployFromCard(Context c, android.net.Network net, String espHost, int expectedBytes, StringBuilder log) {
        log.append("Tinta: ").append(net != null ? (espHost + ":2323 (ESP AP proxy)") : targetLabel(c)).append("\n");
        String bd = runUnitVia(c, net, espHost, "ll(\"/bd0\",1)", 5000);
        if (bd == null || !bd.toLowerCase().contains("our.html")) {
            log.append("Nu gasesc /bd0/our.html pe cardul ESP. Verifica modul SMEG Composite + cardul in dongle.\n");
            return log.toString();
        }
        log.append("Card OK: /bd0/our.html prezent.\n");
        log.append("mkdir: ").append(shortOut(runUnitVia(c, net, espHost, "mkdir(\"/USER_DATA/internet_user\")", 4000))).append("\n");
        log.append("backup: ").append(shortOut(runUnitVia(c, net, espHost,
                "cp(\"/USER_DATA/internet_user/our.html\",\"/USER_DATA/internet_user/our.bak\")", 8000))).append("\n");
        log.append("copiez din card in unitate...\n");
        log.append("cp: ").append(shortOut(runUnitVia(c, net, espHost,
                "cp(\"/bd0/our.html\",\"/USER_DATA/internet_user/our.html\")", 20000))).append("\n");
        log.append("ll: ").append(shortOut(runUnitVia(c, net, espHost,
                "ll(\"/USER_DATA/internet_user\",1)", 5000))).append("\n");
        runUnitVia(c, net, espHost, "pf=fopen(\"/USER_DATA/internet_user/our.html\",\"r\")", 4000);
        runUnitVia(c, net, espHost, "fseek(pf,0,2)", 4000);
        String sizeOut = runUnitVia(c, net, espHost, "ftell(pf)", 4000);
        runUnitVia(c, net, espHost, "fclose(pf)", 4000);
        int got = -1;
        if (sizeOut != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("value\\s*=\\s*(-?\\d+)").matcher(sizeOut);
            while (m.find()) {
                try { got = Integer.parseInt(m.group(1)); } catch (Exception ignored) { }
            }
        }
        if (got == expectedBytes) log.append("VERIFICAT pagina pe unitate: " + got + " B (OK)\n");
        else log.append("ATENTIE: pagina pe unitate are " + got + " B, asteptat " + expectedBytes + " B\n");
        String suf = String.valueOf(System.currentTimeMillis() % 100000);
        String setCmd = "taskSpawn(\"tUrl" + suf + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", \"/USER_DATA/internet_user/our.html\", 0)";
        log.append("portal: ").append(shortOut(runUnitVia(c, net, espHost, setCmd, 4000))).append("\n");
        String saveCmd = "taskSpawn(\"tDbSave" + suf + "\", 100, 0, 30000, 0x010fc454, \"up_config\")";
        log.append("save db: ").append(shortOut(runUnitVia(c, net, espHost, saveCmd, 4000))).append("\n");
        try { Thread.sleep(600); } catch (InterruptedException ignored) { }
        applyProxy(c, net, espHost, log);
        log.append("Gata. Redeschide Internet pe unitate (sau reboot).\n");
        return log.toString();
    }

    static String deployFromStick(Context c, StringBuilder log) {
        log.append("Tinta: ").append(targetLabel(c)).append("\n");
        String bd = runUnit(c, "ll(\"/bd0\",1)", 5000);
        if (bd == null || !bd.toLowerCase().contains("our.html")) {
            log.append("Nu gasesc /bd0/our.html pe stick. Fa intai pasul 2 (Exporta pe stick) si pune stick-ul in unitate.\n");
            return log.toString();
        }
        log.append("Stick OK: /bd0/our.html prezent.\n");
        log.append("mkdir: ").append(shortOut(runUnit(c, "mkdir(\"/USER_DATA/internet_user\")", 4000))).append("\n");
        log.append("backup: ").append(shortOut(runUnit(c,
                "cp(\"/USER_DATA/internet_user/our.html\",\"/USER_DATA/internet_user/our.bak\")", 8000))).append("\n");
        log.append("copiez de pe stick in unitate...\n");
        log.append("cp: ").append(shortOut(runUnit(c,
                "cp(\"/bd0/our.html\",\"/USER_DATA/internet_user/our.html\")", 20000))).append("\n");
        log.append("ll: ").append(shortOut(runUnit(c,
                "ll(\"/USER_DATA/internet_user\",1)", 5000))).append("\n");
        String suf = String.valueOf(System.currentTimeMillis() % 100000);
        String setCmd = "taskSpawn(\"tUrl" + suf + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", \"/USER_DATA/internet_user/our.html\", 0)";
        log.append("portal: ").append(shortOut(runUnit(c, setCmd, 4000))).append("\n");
        String saveCmd = "taskSpawn(\"tDbSave" + suf + "\", 100, 0, 30000, 0x010fc454, \"up_config\")";
        log.append("save db: ").append(shortOut(runUnit(c, saveCmd, 4000))).append("\n");
        try { Thread.sleep(600); } catch (InterruptedException ignored) { }
        applyProxy(c, log);
        log.append("Gata. Redeschide Internet pe unitate (sau reboot).\n");
        return log.toString();
    }

    /** Rescrie URL_PSA_portal pe fisierul local (pagina build 28) si salveaza up_config.
     *  Nu are nevoie de WiFi AP; merge prin PAN/telnet. */
    static String repairLocalPortal(Context c, StringBuilder log) {
        log.append("Tinta: ").append(targetLabel(c)).append("\n");
        String ll = runUnit(c, "ll(\"/USER_DATA/internet_user\",1)", 5000);
        log.append("ll: ").append(shortOut(ll)).append("\n");
        if (ll == null || !ll.toLowerCase().contains("our.html")) {
            log.append("ATENTIE: nu gasesc /USER_DATA/internet_user/our.html. Pune intai pagina din Bridge (WiFi) sau de pe stick.\n");
            return log.toString();
        }
        String suf = String.valueOf(System.currentTimeMillis() % 100000);
        String setCmd = "taskSpawn(\"tUrlFix" + suf + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", \"/USER_DATA/internet_user/our.html\", 0)";
        log.append("portal local: ").append(shortOut(runUnit(c, setCmd, 4000))).append("\n");
        String saveCmd = "taskSpawn(\"tDbSaveFix" + suf + "\", 100, 0, 30000, 0x010fc454, \"up_config\")";
        log.append("save db: ").append(shortOut(runUnit(c, saveCmd, 4000))).append("\n");
        String getCmd = "taskSpawn(\"tGpFix" + suf + "\", 100, 0, 30000, 0x01114ba4, \"up_config\", \"internet\", \"URL_PSA_portal\")";
        log.append("verif: ").append(shortOut(runUnit(c, getCmd, 4000))).append("\n");
        log.append("Gata. Inchide si redeschide aplicatia Internet pe unitate (sau reboot).\n");
        return log.toString();
    }

    static String restoreOriginal(Context c, StringBuilder log) {
        log.append("Tinta: ").append(targetLabel(c)).append("\n");
        log.append("restaurez our.html din backup (daca exista)...\n");
        log.append("cp: ").append(shortOut(runUnit(c,
                "cp(\"/USER_DATA/internet_user/our.bak\",\"/USER_DATA/internet_user/our.html\")", 8000))).append("\n");
        String suf = String.valueOf(System.currentTimeMillis() % 100000);
        String setCmd = "taskSpawn(\"tUrl" + suf + "\", 100, 0, 30000, 0x01113ba0, \"up_config\", \"internet\", \"URL_PSA_portal\", \"/SYSTEM/internet_default/portal/index.html\", 0)";
        log.append("portal original: ").append(shortOut(runUnit(c, setCmd, 4000))).append("\n");
        String saveCmd = "taskSpawn(\"tDbSave" + suf + "\", 100, 0, 30000, 0x010fc454, \"up_config\")";
        log.append("save db: ").append(shortOut(runUnit(c, saveCmd, 4000))).append("\n");
        try { Thread.sleep(600); } catch (InterruptedException ignored) { }
        setProxyMode(c, "none", null);
        applyProxy(c, log);
        log.append("Portal revenit la originalul unitatii. Redeschide Internet pe unitate.\n");
        return log.toString();
    }

    static String telnetCommand(Context c, String cmd) {
        String ip = ensureUnit(c);
        if (ip == null) return "Nu am gasit unitatea (bt-pan / unit_ip).";
        return "$ " + cmd + "\n" + shortOut(runUnit(c, cmd, 5000));
    }
}
