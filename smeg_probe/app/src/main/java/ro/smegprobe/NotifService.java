package ro.smegprobe;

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

/** Citeste notificarile telefonului (cu permisiunea utilizatorului) pentru portalul local. */
public class NotifService extends NotificationListenerService {
    static final class Item {
        String app = "", title = "", text = "", lines = "", time = "", color = "";
    }

    private static final Object LOCK = new Object();
    private static final List<Item> ITEMS = new ArrayList<>();
    private static volatile boolean connected;

    static boolean isConnected() { return connected; }

    @Override public void onListenerConnected() {
        connected = true;
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) for (StatusBarNotification sbn : active) add(sbn);
        } catch (Exception ignored) { }
    }

    @Override public void onListenerDisconnected() { connected = false; }

    @Override public void onNotificationPosted(StatusBarNotification sbn) { add(sbn); }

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
            it.app = appName(sbn.getPackageName());
            it.color = colorOf(sbn.getPackageName(), n);
            it.title = title;
            it.text = text;
            it.lines = lines.equals(text) ? "" : lines;
            it.time = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(sbn.getPostTime()));
            synchronized (LOCK) {
                // elimina duplicatul apropiat
                for (int i = 0; i < ITEMS.size(); i++) {
                    Item x = ITEMS.get(i);
                    if (x.app.equals(it.app) && x.title.equals(it.title) && x.text.equals(it.text)) {
                        ITEMS.remove(i);
                        break;
                    }
                }
                ITEMS.add(0, it);
                while (ITEMS.size() > 25) ITEMS.remove(ITEMS.size() - 1);
            }
        } catch (Exception ignored) { }
    }

    private static final java.util.Map<String, String> COLOR_CACHE = new java.util.HashMap<>();

    private String colorOf(String pkg, Notification n) {
        String cached = COLOR_CACHE.get(pkg);
        if (cached != null) return cached;
        int c = 0;
        try { c = n.color; } catch (Exception ignored) { }
        if (c != 0 && (c & 0xFFFFFF) != 0) {
            String hex = String.format("#%06x", c & 0xFFFFFF);
            COLOR_CACHE.put(pkg, hex);
            return hex;
        }
        String hex = "#38bdf8";
        try {
            android.graphics.drawable.Drawable d = getPackageManager().getApplicationIcon(pkg);
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(24, 24, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(bm);
            d.setBounds(0, 0, 24, 24);
            d.draw(cv);
            int best = 0, bestScore = -1;
            for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
                int px = bm.getPixel(x, y);
                int a = (px >>> 24) & 0xFF;
                if (a < 60) continue;
                int r = (px >> 16) & 0xFF, g = (px >> 8) & 0xFF, b = px & 0xFF;
                int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
                int sat = mx - mn;
                if (mx < 40) continue;
                int score = sat * 4 + mx;
                if (score > bestScore) { bestScore = score; best = px & 0xFFFFFF; }
            }
            bm.recycle();
            if (best != 0) hex = String.format("#%06x", best);
        } catch (Exception ignored) { }
        COLOR_CACHE.put(pkg, hex);
        return hex;
    }

    private String appName(String pkg) {
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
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

    private static String str(CharSequence cs) { return cs == null ? "" : cs.toString().trim(); }

    static String json() {
        JSONObject o = new JSONObject();
        JSONArray arr = new JSONArray();
        try {
            o.put("enabled", connected);
            synchronized (LOCK) {
                for (Item it : ITEMS) {
                    JSONObject j = new JSONObject();
                    j.put("app", it.app);
                    j.put("title", it.title);
                    j.put("text", it.text);
                    if (!it.lines.isEmpty()) j.put("lines", it.lines);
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
