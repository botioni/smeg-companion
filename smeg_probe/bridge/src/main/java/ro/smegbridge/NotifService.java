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
    static final class Item { String key = "", pkg = "", app = "", title = "", text = "", time = "", color = ""; }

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

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        String key;
        try { key = sbn.getKey(); } catch (Exception e) { return; }
        if (key == null) return;
        synchronized (LOCK) {
            for (int i = 0; i < ITEMS.size(); i++) {
                if (key.equals(ITEMS.get(i).key)) { ITEMS.remove(i); break; }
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
            if (title.isEmpty() && text.isEmpty()) return;
            Item it = new Item();
            try { it.key = sbn.getKey(); } catch (Exception ignored) { }
            it.app = appName(pkg);
            it.pkg = pkg;
            it.title = title;
            it.text = text;
            it.time = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(sbn.getPostTime()));
            int c = 0;
            try { c = n.color; } catch (Exception ignored) { }
            it.color = (c != 0 && (c & 0xFFFFFF) != 0) ? String.format("#%06x", c & 0xFFFFFF) : "";
            if (it.color.isEmpty()) it.color = AppIcon.color(getApplicationContext(), pkg);
            synchronized (LOCK) {
                for (int i = 0; i < ITEMS.size(); i++) {
                    Item x = ITEMS.get(i);
                    if ((!it.key.isEmpty() && it.key.equals(x.key))
                            || (x.app.equals(it.app) && x.title.equals(it.title) && x.text.equals(it.text))) {
                        ITEMS.remove(i);
                        break;
                    }
                }
                ITEMS.add(0, it);
                while (ITEMS.size() > 25) ITEMS.remove(ITEMS.size() - 1);
            }
        } catch (Exception ignored) { }
    }

    private String appName(String pkg) {
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) { return pkg; }
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }

    static String json() {
        JSONObject o = new JSONObject();
        JSONArray arr = new JSONArray();
        try {
            o.put("enabled", connected);
            synchronized (LOCK) {
                for (Item it : ITEMS) {
                    JSONObject j = new JSONObject();
                    j.put("app", it.app);
                    j.put("pkg", it.pkg);
                    j.put("title", it.title);
                    j.put("text", it.text);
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
