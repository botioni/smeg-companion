package ro.smegbridge;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Notificarile telefonului, expuse prin API. */
public class NotifService extends NotificationListenerService {
    static final class Item { int seq; String key = "", pkg = "", app = "", title = "", text = "", lines = "", time = "", color = ""; }

    private static final Object LOCK = new Object();
    private static final List<Item> ITEMS = new ArrayList<>();
    private static volatile boolean connected;
    private static volatile int ver = 1;
    private static int seqCounter = 0;

    static int version() { return ver; }

    static boolean isConnected() { return connected; }

    @Override public void onListenerConnected() {
        connected = true;
        ver++;
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) for (StatusBarNotification sbn : active) add(sbn);
        } catch (Exception ignored) { }
    }

    @Override public void onListenerDisconnected() { connected = false; ver++; }

    @Override public void onNotificationPosted(StatusBarNotification sbn) { add(sbn); }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        String key;
        try { key = sbn.getKey(); } catch (Exception e) { return; }
        if (key == null) return;
        synchronized (LOCK) {
            for (int i = 0; i < ITEMS.size(); i++) {
                if (key.equals(ITEMS.get(i).key)) { ITEMS.remove(i); ver++; break; }
            }
        }
    }

    private void add(StatusBarNotification sbn) {
        try {
            Notification n = sbn.getNotification();
            if (n == null) return;
            String pkg = sbn.getPackageName() == null ? "" : sbn.getPackageName();
            if (pkg.equals("android") || pkg.startsWith("com.android.systemui")
                    || pkg.startsWith("com.android.settings") || pkg.startsWith("com.android.shell")
                    || pkg.startsWith("com.android.bluetooth") || pkg.startsWith("com.android.providers"))
                return;
            Bundle e = n.extras;
            String title = str(e.getCharSequence(Notification.EXTRA_TITLE));
            String text = str(e.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (text.isEmpty()) text = str(e.getCharSequence(Notification.EXTRA_TEXT));
            if (text.isEmpty() && n.tickerText != null) text = n.tickerText.toString();
            String big = str(e.getCharSequence(Notification.EXTRA_BIG_TEXT));
            String shortT = str(e.getCharSequence(Notification.EXTRA_TEXT));
            String[] cv = conversation(e, title);
            String lines = cv[0];
            boolean summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
            if (lines.isEmpty() && summary) return; // rezumat de grup fara continut (ex. "3 new messages")
            if (!cv[1].isEmpty()) text = cv[1]; // in lista: doar ultimul mesaj; conversatia completa la click
            // mail si alte aplicatii: in lista textul scurt, la click textul lung (BigText)
            if (lines.isEmpty() && !big.isEmpty() && !shortT.isEmpty() && !big.equals(shortT)) { lines = big; text = shortT; }
            if (title.isEmpty() && text.isEmpty()) return;
            Item it = new Item();
            try { it.key = sbn.getKey(); } catch (Exception ignored) { }
            it.app = appName(pkg);
            it.pkg = pkg;
            it.title = title;
            it.text = text;
            it.lines = lines.equals(text) ? "" : lines;
            it.time = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(sbn.getPostTime()));
            int c = 0;
            try { c = n.color; } catch (Exception ignored) { }
            it.color = (c != 0 && (c & 0xFFFFFF) != 0) ? String.format("#%06x", c & 0xFFFFFF) : "";
            if (it.color.isEmpty()) it.color = AppIcon.color(getApplicationContext(), pkg);
            synchronized (LOCK) {
                for (int i = 0; i < ITEMS.size(); i++) {
                    Item x = ITEMS.get(i);
                    // repostare identica (acelasi key, acelasi continut): nu e notificare noua
                    if (!it.key.isEmpty() && it.key.equals(x.key) && x.title.equals(it.title)
                            && x.text.equals(it.text) && x.lines.equals(it.lines)) return;
                    if ((!it.key.isEmpty() && it.key.equals(x.key))
                            || (x.app.equals(it.app) && x.title.equals(it.title) && x.text.equals(it.text))) {
                        ITEMS.remove(i);
                        break;
                    }
                }
                it.seq = ++seqCounter;
                ITEMS.add(0, it);
                while (ITEMS.size() > 25) ITEMS.remove(ITEMS.size() - 1);
                ver++;
            }
        } catch (Exception ignored) { }
    }

    private String appName(String pkg) {
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) { return pkg; }
    }

    /** Mesajele reale (MessagingStyle sau InboxStyle), ultimele 8. Intoarce {conversatia pe linii, ultimul mesaj}.
     *  Numele expeditorului se omite cand e chiar titlul notificarii (conversatie 1 la 1). */
    private static String[] conversation(Bundle e, String title) {
        StringBuilder sb = new StringBuilder();
        String last = "";
        try {
            android.os.Parcelable[] ms = e.getParcelableArray("android.messages");
            if (ms != null) {
                int from = Math.max(0, ms.length - 8);
                for (int i = from; i < ms.length; i++) {
                    if (!(ms[i] instanceof Bundle)) continue;
                    Bundle b = (Bundle) ms[i];
                    String t = str(b.getCharSequence("text"));
                    if (t.isEmpty()) continue;
                    String who = str(b.getCharSequence("sender"));
                    if (who.isEmpty()) {
                        try {
                            Object per = b.get("sender_person");
                            if (per instanceof android.app.Person) who = str(((android.app.Person) per).getName());
                        } catch (Throwable ignored) { }
                    }
                    if (who.equals(title)) who = "";
                    if (sb.length() > 0) sb.append((char) 10);
                    if (!who.isEmpty()) sb.append(who).append(": ");
                    sb.append(t);
                    last = t;
                }
            }
            if (sb.length() == 0) {
                CharSequence[] tl = e.getCharSequenceArray("android.textLines");
                if (tl != null) {
                    int from = Math.max(0, tl.length - 8);
                    for (int i = from; i < tl.length; i++) {
                        String t = str(tl[i]);
                        if (t.isEmpty()) continue;
                        if (sb.length() > 0) sb.append((char) 10);
                        sb.append(t);
                        last = t;
                    }
                }
            }
        } catch (Exception ignored) { }
        return new String[]{sb.toString(), last};
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }

    /** Rezumat usor pentru poll: numar, ultimul seq si (daca e mai nou decat last) ultima notificare. */
    static String summaryJson(int last) {
        JSONObject o = new JSONObject();
        try {
            o.put("enabled", connected);
            o.put("v", ver);
            synchronized (LOCK) {
                int top = ITEMS.isEmpty() ? 0 : ITEMS.get(0).seq;
                o.put("count", Math.min(ITEMS.size(), 20));
                o.put("ls", top);
                if (last >= 0 && top > last) o.put("nw", brief(ITEMS.get(0), 80, 120));
            }
        } catch (Exception ignored) { }
        return o.toString();
    }

    /** O pagina de rezumate (fara textul complet). */
    static String pageJson(int off, int n) {
        JSONObject o = new JSONObject();
        JSONArray arr = new JSONArray();
        try {
            synchronized (LOCK) {
                int tot = Math.min(ITEMS.size(), 20);
                if (off < 0) off = 0;
                if (n < 1) n = 1;
                if (n > 20) n = 20;
                for (int i = off; i < tot && i < off + n; i++) arr.put(brief(ITEMS.get(i), 80, 100));
                o.put("tot", tot);
                o.put("off", off);
            }
            o.put("items", arr);
        } catch (Exception ignored) { }
        return o.toString();
    }

    /** O notificare completa, doar la cerere (click). */
    static String itemJson(int id) {
        JSONObject o = new JSONObject();
        try {
            synchronized (LOCK) {
                for (Item it : ITEMS) {
                    if (it.seq != id) continue;
                    o = brief(it, 160, 400);
                    String body = it.lines.isEmpty() ? it.text : it.lines;
                    o.put("lines", cut(body, 2500, true));
                    return o.toString();
                }
            }
            o.put("gone", 1);
        } catch (Exception ignored) { }
        return o.toString();
    }

    private static JSONObject brief(Item it, int tmax, int xmax) throws org.json.JSONException {
        JSONObject j = new JSONObject();
        j.put("id", it.seq);
        j.put("app", it.app);
        j.put("pkg", it.pkg);
        j.put("title", cut(it.title, tmax, false));
        j.put("text", cut(it.text, xmax, false));
        j.put("time", it.time);
        j.put("color", it.color);
        return j;
    }

    /** Limiteaza lungimea (pagina de pe unitate are memorie putina); tail=true pastreaza sfarsitul. */
    private static String cut(String t, int max, boolean tail) {
        if (t == null || t.length() <= max) return t == null ? "" : t;
        return tail ? t.substring(t.length() - max) : t.substring(0, max);
    }

    /** Payload complet pentru /api/notifs (toate notificarile, cu lines) - trimis comprimat prin BLE catre ESP. */
    static String fullPayloadJson() {
        StringBuilder sb = new StringBuilder();
        try {
            int tot = Math.min(ITEMS.size(), 20);
            int added = 0;
            synchronized (LOCK) {
                for (Item it : ITEMS) {
                    if (added >= 20) break;
                    JSONObject j = new JSONObject();
                    j.put("id", it.seq);
                    j.put("app", cut(it.app, 40, false));
                    j.put("pkg", it.pkg);
                    j.put("title", cut(it.title, 110, false));
                    j.put("text", cut(it.text, 180, false));
                    String body = it.lines.isEmpty() ? it.text : it.lines;
                    j.put("lines", cut(body, 500, true));
                    j.put("time", it.time);
                    j.put("color", it.color);
                    String js = j.toString();
                    if (sb.length() + js.length() + 1 > 3700) {
                        j.remove("lines");
                        j.put("text", cut(it.text, 180, false));
                        js = j.toString();
                        if (sb.length() + js.length() + 1 > 5200) break;   // incape in zona nfull de pe ESP (~5.3 KB)
                    }
                    if (added > 0) sb.append(',');
                    sb.append(js);
                    added++;
                }
            }
            return "{\"tot\":" + added + ",\"off\":0,\"items\":[" + sb + "]}";
        } catch (Exception e) {
            return "{\"tot\":0,\"off\":0,\"items\":[]}";
        }
    }

    static String json() {
        JSONObject o = new JSONObject();
        JSONArray arr = new JSONArray();
        try {
            o.put("enabled", connected);
            o.put("v", ver);
            synchronized (LOCK) {
                int cnt = 0;
                for (Item it : ITEMS) {
                    if (++cnt > 20) break;
                    JSONObject j = new JSONObject();
                    j.put("app", it.app);
                    j.put("pkg", it.pkg);
                    j.put("title", cut(it.title, 120, false));
                    j.put("text", cut(it.text, 240, false));
                    if (!it.lines.isEmpty()) j.put("lines", cut(it.lines, 1500, true));
                    j.put("time", it.time);
                    j.put("color", it.color);
                    arr.put(j);
                }
            }
            o.put("items", arr);
        } catch (Exception ignored) { }
        return o.toString();
    }
}
