package ro.smegbridge;

import android.content.Context;
import android.content.SharedPreferences;

/** Preferinte: ce dispozitiv Bluetooth declanseaza bridge-ul. */
final class Bt {
    private Bt() { }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("bridge", Context.MODE_PRIVATE);
    }

    static boolean autoStart(Context c) { return prefs(c).getBoolean("auto", true); }
    static void setAutoStart(Context c, boolean on) { prefs(c).edit().putBoolean("auto", on).apply(); }

    static String targetMac(Context c) { return prefs(c).getString("mac", ""); }
    static String targetName(Context c) { return prefs(c).getString("name", ""); }

    static void setTarget(Context c, String mac, String name) {
        prefs(c).edit().putString("mac", mac == null ? "" : mac)
                .putString("name", name == null ? "" : name).apply();
    }
}
