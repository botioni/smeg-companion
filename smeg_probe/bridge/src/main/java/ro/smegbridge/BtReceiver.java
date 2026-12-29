package ro.smegbridge;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Porneste bridge-ul doar pentru unitatea Peugeot/SMEG. */
public class BtReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String act = i == null ? "" : i.getAction();
        BluetoothDevice dev = null;
        try { dev = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE); } catch (Exception ignored) { }
        String mac = dev == null ? "" : dev.getAddress();
        String name = "";
        try { name = dev == null || dev.getName() == null ? "" : dev.getName(); } catch (Exception ignored) { }
        if (!Bt.autoStart(c)) return;
        String target = Bt.targetMac(c);

        try {
            if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(act)) {
                if (!target.isEmpty() && target.equalsIgnoreCase(mac))
                    c.stopService(new Intent(c, BridgeService.class));
                return;
            }
            if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(act)) {
                boolean start;
                if (!target.isEmpty()) {
                    start = target.equalsIgnoreCase(mac);
                } else {
                    start = looksLikeCar(name);
                    if (start) Bt.setTarget(c, mac, name);   // invata unitatea
                }
                if (!start) return;
                Intent s = new Intent(c, BridgeService.class);
                s.putExtra("auto_src", true);
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s);
                else c.startService(s);
            }
        } catch (Exception ignored) { }
    }

    private static boolean looksLikeCar(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(java.util.Locale.US);
        return n.contains("peugeot") || n.contains("smeg") || n.contains("psa")
                || n.contains("citroen") || n.contains("citroën")
                || n.contains("508") || n.contains("308") || n.contains("3008")
                || n.contains("bt-") || n.startsWith("bt");
    }
}
