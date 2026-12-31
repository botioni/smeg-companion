package ro.smegbridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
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
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) piFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 1, open, piFlags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        return b.setContentTitle("SMEG Bridge")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentIntent(pi)
                .setAutoCancel(false)
                .setOngoing(true)
                .build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        PortalServer.start(this);
        EspBle.nudge();
        if (intent != null && intent.getBooleanExtra("auto_src", false)
                && Bt.prefs(this).getBoolean("auto_bt_source", true)) {
            startAutoTasks();
        }
        return START_STICKY;
    }

    /** Dupa conectarea Bluetooth: asteapta pornirea unitatii, apoi cere ESP-ului auto sursa BT (prin BLE). */
    private synchronized void startAutoTasks() {
        if (autoSrcThread != null && autoSrcThread.isAlive()) return;
        autoSrcThread = new Thread(() -> {
            try { Thread.sleep(10000); } catch (InterruptedException ignored) { return; }
            for (int i = 0; i < 4; i++) {
                if (!Bt.prefs(this).getBoolean("auto_bt_source", true)) return;
                PortalServer.sendAutoSourceBt();
                android.util.Log.i("SmegBridge", "auto-src: cerere BLE asrc trimisa catre ESP (" + (i + 1) + "/4)");
                try { Thread.sleep(10000); } catch (InterruptedException ignored) { return; }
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
