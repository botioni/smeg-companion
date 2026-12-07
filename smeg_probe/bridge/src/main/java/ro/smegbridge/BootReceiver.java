package ro.smegbridge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Porneste bridge-ul la boot (BOOT_COMPLETED este exceptat de la restrictiile de foreground service). */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        try {
            if (!Bt.autoStart(c)) return;
            Intent s = new Intent(c, BridgeService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s);
            else c.startService(s);
        } catch (Exception ignored) { }
    }
}
