package ro.smegbridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/** Serviciu persistent: tine API-ul pornit cat timp telefonul e conectat. */
public class BridgeService extends Service {
    static final String CH = "bridge";
    private Thread autoSrcThread;

    @Override public void onCreate() {
        super.onCreate();
        startForeground(1, notif("Bridge pornit"));
        try { Bt.prefs(this).edit().remove("ipjs_pan").remove("ipjs_txt").apply(); } catch (Exception ignored) { }
        PortalServer.start(this);
        EspAp.ensureSuggestion(getApplicationContext());
        EspBle.start(getApplicationContext());
        new Thread(() -> {
            try { Thread.sleep(5000); } catch (Exception ignored) { }
            while (true) {
                try { UnitAddr.sync(getApplicationContext()); } catch (Exception ignored) { }
                try { Thread.sleep(30000); } catch (Exception ignored) { }
            }
        }, "unitaddr").start();
    }

    private Notification notif(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CH, "SMEG Bridge",
                    NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(c);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        return b.setContentTitle("SMEG Bridge")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setOngoing(true)
                .build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        PortalServer.start(this);
        if (intent != null && intent.getBooleanExtra("auto_src", false)
                && (Bt.prefs(this).getBoolean("auto_bt_source", true)
                    || Bt.prefs(this).getBoolean("auto_bt_screen", true))) {
            startAutoTasks();
        }
        return START_STICKY;
    }

    /** Dupa conectarea Bluetooth: asteapta pornirea unitatii, apoi sursa BT + ecranul Internet (psakey). */
    private synchronized void startAutoTasks() {
        if (autoSrcThread != null && autoSrcThread.isAlive()) return;
        autoSrcThread = new Thread(() -> {
            final long connAt = System.currentTimeMillis();
            android.util.Log.i("SmegBridge", "auto: astept pornirea unitatii...");
            try { Thread.sleep(10000); } catch (InterruptedException ignored) { return; }
            boolean srcOn = Bt.prefs(this).getBoolean("auto_bt_source", true);
            boolean scrOn = Bt.prefs(this).getBoolean("auto_bt_screen", true);
            if (srcOn) {
                for (int i = 0; i < 10; i++) {
                    if (!Bt.prefs(this).getBoolean("auto_bt_source", true)) break;
                    try {
                        int last = PageDeploy.readLastSource(getApplicationContext());
                        android.util.Log.i("SmegBridge", "auto-src: Last_Source=" + last);
                        if (last < 0) {
                            // unitatea inca nu raspunde; mai asteptam
                        } else if (last != 8) {
                            android.util.Log.i("SmegBridge", "auto-src: sar peste (ultima sursa " + last + " nu e Bluetooth)");
                            break;
                        } else {
                            String r = PageDeploy.switchSourceBt(getApplicationContext());
                            android.util.Log.i("SmegBridge", "auto-src incercare " + (i + 1) + ": "
                                    + r.replace('\n', ' '));
                            if (r.contains("Bluetooth OK")) break;
                        }
                    } catch (Exception e) {
                        android.util.Log.w("SmegBridge", "auto-src: " + e);
                    }
                    try { Thread.sleep(5000); } catch (InterruptedException ignored) { return; }
                }
            }
            if (scrOn) {
                long wait = 30000L - (System.currentTimeMillis() - connAt);
                if (wait > 0) {
                    try { Thread.sleep(wait); } catch (InterruptedException ignored) { return; }
                }
                for (int i = 0; i < 10; i++) {
                    if (!Bt.prefs(this).getBoolean("auto_bt_screen", true)) return;
                    try {
                        String r = PageDeploy.switchScreenInternet(getApplicationContext());
                        android.util.Log.i("SmegBridge", "auto-screen incercare " + (i + 1) + ": "
                                + r.replace('\n', ' '));
                        if (r.contains("trimisa - OK")) return;
                    } catch (Exception e) {
                        android.util.Log.w("SmegBridge", "auto-screen: " + e);
                    }
                    try { Thread.sleep(4000); } catch (InterruptedException ignored) { return; }
                }
            }
        }, "auto-tasks");
        autoSrcThread.start();
    }

    @Override public void onDestroy() {
        if (autoSrcThread != null) { autoSrcThread.interrupt(); autoSrcThread = null; }
        EspBle.stop();
        PortalServer.stop();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
