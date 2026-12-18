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
        return START_STICKY;
    }

    @Override public void onDestroy() {
        EspBle.stop();
        PortalServer.stop();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
