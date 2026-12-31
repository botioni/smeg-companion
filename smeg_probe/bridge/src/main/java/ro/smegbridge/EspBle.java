package ro.smegbridge;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.os.ParcelUuid;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Client BLE: se conecteaza la ESP (SMEG-BRIDGE) si trimite starea Bridge (JSON) la 3 secunde. */
final class EspBle {
    static final UUID SVC = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e");
    static final UUID RX  = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e");
    static final UUID TX  = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e");
    static final String NAME = "SMEG-BRIDGE";
    // cheia trimisa de APK in fiecare linie BLE (ESP-ul ignora liniile fara ea); trebuie sa fie
    // identica cu BLE_TOKEN din esp_modem/main/ble_srv.c
    static final String TOKEN = "smeg-ble-7c1d9a42e6b8";

    private static final int ST_OFF = 0, ST_SCAN = 1, ST_CONN = 2, ST_ERR = 3, ST_PERM = 4;
    private static final Handler H = new Handler(Looper.getMainLooper());

    private static Context ctx;
    private static BluetoothAdapter adapter;
    private static volatile BluetoothGatt gatt;
    private static volatile BluetoothGattCharacteristic rxChar;
    private static volatile BluetoothGattCharacteristic txChar;
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static volatile int sMtu = 23;
    private static volatile int state = ST_OFF;
    private static volatile boolean running = false;
    private static volatile boolean scanning = false;
    private static volatile CountDownLatch writeLatch;
    private static volatile boolean writeOk = false;
    private static Thread sender;
    private static Runnable scanStop;
    private static final ArrayList<String> NLOG = new ArrayList<>();
    private static final StringBuilder NLINE = new StringBuilder();
    private static volatile long lastNotifyAt = 0;
    private static volatile long lastTxOkAt = 0, lastTxFailAt = 0;
    private static volatile int txOkCount = 0, txFailCount = 0, lastWriteStatus = 0;
    private static volatile String lastWriteInfo = "";
    private static volatile int scanStarts = 0, scanResults = 0;
    private static volatile long lastScanResultAt = 0;
    private static volatile String lastScanName = "", lastScanAddr = "";
    private static volatile boolean scanDone = false;
    private static final String PREFS = "blecfg";
    private static final String P_MAC = "esp_mac";

    private static String savedMac() {
        try { return ctx == null ? "" : ctx.getSharedPreferences(PREFS, 0).getString(P_MAC, ""); }
        catch (Exception e) { return ""; }
    }

    private static void saveMac(String mac) {
        try {
            if (ctx != null && mac != null && !mac.isEmpty())
                ctx.getSharedPreferences(PREFS, 0).edit().putString(P_MAC, mac).apply();
        } catch (Exception ignored) { }
    }

    private EspBle() { }

    private static void addLog(String s) {
        if (s == null) return;
        String line = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + " " + s;
        synchronized (NLOG) {
            NLOG.add(line);
            while (NLOG.size() > 80) NLOG.remove(0);
        }
    }

    static String diagJson() {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("state", statusLine());
            o.put("state_id", state);
            o.put("running", running);
            o.put("mtu", sMtu);
            o.put("tx_ok", txOkCount);
            o.put("tx_fail", txFailCount);
            o.put("last_write_status", lastWriteStatus);
            o.put("last_write_info", lastWriteInfo);
            long now = System.currentTimeMillis();
            o.put("last_tx_ok_age_ms", lastTxOkAt == 0 ? -1 : now - lastTxOkAt);
            o.put("last_tx_fail_age_ms", lastTxFailAt == 0 ? -1 : now - lastTxFailAt);
            o.put("last_notify_age_ms", lastNotifyAt == 0 ? -1 : now - lastNotifyAt);
            o.put("scan_starts", scanStarts);
            o.put("scan_results", scanResults);
            o.put("last_scan_age_ms", lastScanResultAt == 0 ? -1 : now - lastScanResultAt);
            o.put("last_scan_name", lastScanName);
            o.put("last_scan_addr", lastScanAddr);
            org.json.JSONArray a = new org.json.JSONArray();
            synchronized (NLOG) { for (String l : NLOG) a.put(l); }
            o.put("notify", a);
            return o.toString();
        } catch (Exception e) {
            return "{\"err\":\"" + e + "\"}";
        }
    }

    private static final Runnable POLL = new Runnable() {
        @Override public void run() {
            if (!running) return;
            H.removeCallbacks(POLL);
            if (state == ST_CONN || gatt != null) return;   // fara treziri periodice cat e conectat/auto-connect armat
            if (!hasPerms()) { state = ST_PERM; return; }
            if (adapter == null || !adapter.isEnabled()) { state = ST_ERR; scanDone = false; return; }
            String mac = savedMac();
            if (!mac.isEmpty()) startAutoConnect(mac);   // controllerul BT gestioneaza reconectarea cu consum mic
            else if (!scanning && !scanDone) startScan();
        }
    };

    static synchronized void start(Context c) {
        ctx = c.getApplicationContext();
        if (running) return;
        running = true;
        state = ST_SCAN;
        try {
            BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
            adapter = bm == null ? null : bm.getAdapter();
        } catch (Exception e) {
            adapter = null;
        }
        H.removeCallbacks(POLL);
        H.postDelayed(POLL, 400);
    }

    static synchronized void stop() {
        running = false;
        state = ST_OFF;
        H.removeCallbacks(POLL);
        stopScan();
        closeGatt(gatt);
        if (sender != null) { sender.interrupt(); sender = null; }
        scanning = false;
    }

    /** Apelat la conectarea Bluetooth cu masina: rearma auto-connect sau o scanare scurta daca nu avem MAC. */
    static synchronized void nudge() {
        if (!running || gatt != null || state == ST_CONN) return;
        String mac = savedMac();
        if (!mac.isEmpty()) {
            startAutoConnect(mac);
        } else if (adapter != null && adapter.isEnabled() && hasPerms() && !scanning) {
            scanDone = false;
            startScan();
        }
    }

    /** Reia scanarea BLE (diagnostic: /api/cmd?blescan=1). */
    static synchronized void restart() {
        BluetoothGatt g = gatt;
        if (g != null) closeGatt(g);
        stopScan();
        scanning = false;
        state = running ? ST_SCAN : ST_OFF;
        addLog("restart scan");
        H.removeCallbacks(POLL);
        if (running) H.postDelayed(POLL, 100);
    }

    static String statusLine() {
        switch (state) {
        case ST_CONN: return "BLE: conectat (" + NAME + ")";
        case ST_SCAN: return "BLE: caut " + NAME;
        case ST_PERM: return "BLE: permisiune lipsa: " + missingPerms(ctx);
        case ST_ERR:  return "BLE: Bluetooth oprit / indisponibil";
        default:      return "BLE: oprit";
        }
    }

    static String missingPerms(Context c) {
        if (c == null) return "?";
        StringBuilder sb = new StringBuilder();
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                if (c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                    sb.append("BLUETOOTH_CONNECT ");
                if (c.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
                    sb.append("BLUETOOTH_SCAN ");
            } else {
                if (c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                    sb.append("ACCESS_FINE_LOCATION ");
            }
        } catch (Exception ignored) { }
        return sb.toString().trim();
    }

    private static boolean hasPerms() {
        if (ctx == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                return ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                        && ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
            }
            return ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) {
            return false;
        }
    }

    private static void startScan() {
        if (!running || adapter == null || !adapter.isEnabled() || !hasPerms()) return;
        BluetoothLeScanner sc;
        try { sc = adapter.getBluetoothLeScanner(); } catch (Exception e) { sc = null; }
        if (sc == null) { state = ST_ERR; return; }
        scanning = true;
        state = ST_SCAN;
        scanStarts++;
        try {
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
            // fara filtru de nume (unele telefoane nu vad numele din ADV/scan rsp); potrivim in callback
            sc.startScan(Collections.<ScanFilter>emptyList(), settings, scanCb);
        } catch (Exception e) {
            addLog("scan err " + e);
            scanning = false;
            state = ST_ERR;
            return;
        }
        scanStop = new Runnable() {
            @Override public void run() {
                if (scanning) { stopScan(); scanning = false; scanDone = true; addLog("scan timeout"); }
            }
        };
        H.postDelayed(scanStop, 10000);
    }

    private static void stopScan() {
        if (scanStop != null) H.removeCallbacks(scanStop);
        if (!scanning || adapter == null) { scanning = false; return; }
        try {
            BluetoothLeScanner sc = adapter.getBluetoothLeScanner();
            if (sc != null) sc.stopScan(scanCb);
        } catch (Exception ignored) { }
        scanning = false;
    }

    private static final ScanCallback scanCb = new ScanCallback() {
        @Override public void onScanResult(int callbackType, ScanResult result) {
            if (gatt != null || result == null) return;
            scanResults++;
            lastScanResultAt = System.currentTimeMillis();
            BluetoothDevice dev = result.getDevice();
            if (dev == null) return;
            String name = null;
            List<ParcelUuid> uuids = null;
            try {
                ScanRecord rec = result.getScanRecord();
                if (rec != null) {
                    name = rec.getDeviceName();
                    uuids = rec.getServiceUuids();
                }
            } catch (Exception ignored) { }
            if (name == null || name.isEmpty()) {
                try { name = dev.getName(); } catch (Exception ignored) { }
            }
            if (name == null) name = "";
            String addr = "";
            try { addr = dev.getAddress(); } catch (Exception ignored) { }
            if (!name.isEmpty()) { lastScanName = name; lastScanAddr = addr; }
            boolean match = NAME.equalsIgnoreCase(name)
                    || (uuids != null && uuids.contains(new ParcelUuid(SVC)));
            if (match) {
                addLog("gasit " + NAME + " " + addr + " rssi=" + result.getRssi());
                stopScan();
                scanDone = false;
                if (!addr.isEmpty()) saveMac(addr);
                connect(dev);
            } else if (name.toUpperCase(Locale.US).contains("SMEG")) {
                addLog("vazut " + name + " " + addr);
            }
        }
        @Override public void onScanFailed(int errorCode) {
            addLog("scan fail " + errorCode);
            scanning = false;
            scanDone = true;
            state = ST_ERR;
        }
    };

    /** Auto-connect de fundal (fara scanare activa din aplicatie): controllerul BT se reconecteaza singur. */
    private static void startAutoConnect(String mac) {
        if (!running || gatt != null || adapter == null || !adapter.isEnabled() || !hasPerms()) return;
        try {
            BluetoothDevice dev = adapter.getRemoteDevice(mac);
            state = ST_SCAN;
            BluetoothGatt g = dev.connectGatt(ctx, true, gattCb, BluetoothDevice.TRANSPORT_LE);
            if (g != null) { gatt = g; addLog("auto-connect " + mac); }
        } catch (Exception e) {
            addLog("auto-connect err " + e);
        }
    }

    private static void connect(BluetoothDevice dev) {
        if (!running) return;
        stopScan();
        state = ST_SCAN;
        try {
            BluetoothGatt g = dev.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE);
            gatt = g;
            if (g == null) return;
            H.postDelayed(() -> { if (state != ST_CONN && gatt == g) closeGatt(g); }, 12000);
        } catch (Exception e) {
            gatt = null;
            state = ST_ERR;
        }
    }

    private static void closeGatt(BluetoothGatt g) {
        if (g == null) return;
        boolean ours = (gatt == g);
        if (ours) { gatt = null; rxChar = null; txChar = null; sMtu = 23; synchronized (NLINE) { NLINE.setLength(0); } }
        try { g.disconnect(); } catch (Exception ignored) { }
        try { g.close(); } catch (Exception ignored) { }
        if (state == ST_CONN) state = ST_SCAN;
        writeLatch = null;
        if (ours && running) {
            H.postDelayed(() -> {
                if (running && gatt == null) {
                    String mac = savedMac();
                    if (!mac.isEmpty()) startAutoConnect(mac);
                }
            }, 1000);
        }
    }

    private static final BluetoothGattCallback gattCb = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                addLog("conn status=" + status);
                try { BluetoothDevice d = g.getDevice(); if (d != null) saveMac(d.getAddress()); } catch (Exception ignored) { }
                state = ST_SCAN;
                startSecurity(g);
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                addLog("disconn status=" + status);
                closeGatt(g);
            }
        }
        @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
            if (status != BluetoothGatt.GATT_SUCCESS) { addLog("svc err=" + status); closeGatt(g); return; }
            try {
                BluetoothGattService svc = g.getService(SVC);
                if (svc == null) { addLog("svc lipsa"); closeGatt(g); return; }
                rxChar = svc.getCharacteristic(RX);
                if (rxChar == null) { addLog("rx lipsa"); closeGatt(g); return; }
                txChar = svc.getCharacteristic(TX);
                addLog("services ok");
                // IMPORTANT: Android nu permite operatii GATT suprapuse. Inainte porneam sender-ul
                // imediat dupa writeDescriptor/requestMtu -> primul writeCharacteristic dadea false
                // ("tx fail mtu=23") si intram in bucla conectare/deconectare.
                if (txChar != null) {
                    try {
                        g.setCharacteristicNotification(txChar, true);
                        BluetoothGattDescriptor d = txChar.getDescriptor(CCCD);
                        if (d != null) {
                            boolean okd;
                            if (Build.VERSION.SDK_INT >= 33) {
                                okd = g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == 0;
                            } else {
                                d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                                okd = g.writeDescriptor(d);
                            }
                            if (okd) { addLog("notify subscribe"); return; }   // continuam in onDescriptorWrite
                            addLog("notify start fail");
                        }
                    } catch (Exception e) { addLog("notify err " + e); }
                } else addLog("tx lipsa");
                afterReady(g);
            } catch (Exception e) {
                addLog("discover ex " + e);
                closeGatt(g);
            }
        }
        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor descriptor, int status) {
            addLog("desc write st=" + status);
            afterReady(g);
        }
        @Override public void onMtuChanged(BluetoothGatt g, int mtu, int status) {
            if (status == BluetoothGatt.GATT_SUCCESS && mtu > 22) sMtu = mtu;
            addLog("mtu=" + mtu + " st=" + status);
            beginSender(g);
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch) {
            try { onNotifyValue(ch.getValue()); } catch (Exception ignored) { }
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch, byte[] value) {
            onNotifyValue(value);
        }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic ch, int status) {
            if (status == 5 || status == 15) {   // INSUFFICIENT_AUTHENTICATION / ENCRYPTION
                txFailCount++;
                lastTxFailAt = System.currentTimeMillis();
                lastWriteStatus = status;
                lastWriteInfo = "auth";
                // cheia din telefon nu mai corespunde (ESP a sters perechile): stergem bond-ul si reimperechem
                try { BluetoothDevice d = g.getDevice(); if (d != null) removeBond(d); } catch (Exception ignored) { }
                addLog("write auth err=" + status);
                writeOk = false;
                CountDownLatch l0 = writeLatch;
                if (l0 != null) l0.countDown();
                closeGatt(g);
                return;
            }
            writeOk = (status == BluetoothGatt.GATT_SUCCESS);
            if (writeOk) {
                txOkCount++;
                lastTxOkAt = System.currentTimeMillis();
            } else {
                txFailCount++;
                lastTxFailAt = System.currentTimeMillis();
                lastWriteStatus = status;
                lastWriteInfo = ch == null ? "?" : ch.getUuid().toString();
                addLog("write err=" + status);
            }
            CountDownLatch l = writeLatch;
            if (l != null) l.countDown();
        }
    };

    private static void onNotifyValue(byte[] value) {
        if (value == null || value.length == 0) return;
        lastNotifyAt = System.currentTimeMillis();
        String s = new String(value, StandardCharsets.UTF_8);
        synchronized (NLINE) {
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '\n' || c == '\r') {
                    if (NLINE.length() > 0) {
                        String line = NLINE.toString();
                        NLINE.setLength(0);
                        addLog("esp " + line);
                    }
                } else if (NLINE.length() < 300) {
                    NLINE.append(c);
                }
            }
        }
    }

    private static void removeBond(BluetoothDevice d) {
        try { d.getClass().getMethod("removeBond").invoke(d); } catch (Exception ignored) { }
    }

    /** Dupa CCCD: cerem MTU si abia apoi pornim sender-ul (operatii GATT in secventa). */
    private static void afterReady(BluetoothGatt g) {
        if (gatt != g) return;
        boolean req = false;
        try { req = g.requestMtu(247); } catch (Exception ignored) { }
        addLog("mtu req=" + req);
        H.postDelayed(() -> { if (gatt == g && state != ST_CONN) beginSender(g); }, 800);
    }

    private static void beginSender(BluetoothGatt g) {
        if (gatt != g || state == ST_CONN) return;
        state = ST_CONN;
        startSender();
    }

    /** BLE e securizat (scrierea cere legatura criptata): ne asiguram ca telefonul e imperecheat cu ESP-ul. */
    private static void startSecurity(BluetoothGatt g) {
        BluetoothDevice dev;
        int bs;
        try { dev = g.getDevice(); bs = dev == null ? BluetoothDevice.BOND_NONE : dev.getBondState(); }
        catch (Exception e) { closeGatt(g); return; }
        if (dev == null) { closeGatt(g); return; }
        if (bs == BluetoothDevice.BOND_BONDED) {
            try { g.discoverServices(); } catch (Exception e) { closeGatt(g); }
            return;
        }
        if (bs == BluetoothDevice.BOND_NONE) {
            try { dev.createBond(); } catch (Exception ignored) { }
        }
        waitBond(g, dev, 0);
    }

    private static void waitBond(BluetoothGatt g, BluetoothDevice dev, int tries) {
        if (gatt != g) return;
        int bs;
        try { bs = dev.getBondState(); } catch (Exception e) { bs = BluetoothDevice.BOND_NONE; }
        if (bs == BluetoothDevice.BOND_BONDED) {
            try { g.discoverServices(); } catch (Exception e) { closeGatt(g); }
            return;
        }
        if (tries >= 60) {   // 30 s: imperechere refuzata / expirata -> reincercam la urmatorul scan
            closeGatt(g);
            return;
        }
        H.postDelayed(() -> waitBond(g, dev, tries + 1), 500);
    }

    private static void startSender() {
        if (sender != null && sender.isAlive()) return;
        sender = new Thread(() -> {
            int lastNf = -1;
            String lastCtrl = null;
            while (running && state == ST_CONN && gatt != null && rxChar != null) {
                try {
                    boolean ok = true;
                    String ctrl = PortalServer.bleControlJson();
                    if (ctrl == null) {
                        lastCtrl = null;
                    } else if (!ctrl.equals(lastCtrl)) {
                        ok = sendLine(ctrl);
                        if (ok) { lastCtrl = ctrl; addLog("ctrl tx"); }
                    }
                    if (ok) {
                        String payload = PortalServer.bleJson();
                        ok = sendLine(payload);
                    }
                    if (ok) {
                        int nfv = NotifService.version();
                        if (nfv != lastNf) {
                            String nf = PortalServer.notifFullLine();
                            if (nf != null && !nf.isEmpty()) {
                                if (sendLine(nf)) lastNf = nfv;
                                else ok = false;
                            }
                        }
                    }
                    if (!ok) {
                        addLog("tx fail mtu=" + sMtu);
                        BluetoothGatt g = gatt;
                        if (g != null) closeGatt(g);
                        break;
                    }
                    Thread.sleep(3000);
                } catch (InterruptedException e) {
                    break;
                } catch (Exception e) {
                    BluetoothGatt g = gatt;
                    if (g != null) closeGatt(g);
                    break;
                }
            }
        }, "espble-tx");
        sender.start();
    }

    private static boolean sendLine(String s) {
        BluetoothGatt g = gatt;
        BluetoothGattCharacteristic ch = rxChar;
        if (g == null || ch == null) return false;
        byte[] data = (s + "\n").getBytes(StandardCharsets.UTF_8);
        int chunk = Math.max(20, sMtu - 3);
        for (int off = 0; off < data.length; off += chunk) {
            byte[] part = Arrays.copyOfRange(data, off, Math.min(data.length, off + chunk));
            CountDownLatch latch = new CountDownLatch(1);
            writeOk = false;
            writeLatch = latch;
            boolean started;
            try {
                ch.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                ch.setValue(part);
                started = g.writeCharacteristic(ch);
            } catch (Exception e) {
                started = false;
            }
            if (!started) return false;
            try {
                if (!latch.await(1200, TimeUnit.MILLISECONDS)) return false;
            } catch (InterruptedException e) {
                return false;
            }
            if (!writeOk) return false;
        }
        return true;
    }
}
