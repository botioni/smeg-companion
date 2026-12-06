package ro.smegprobe;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/** Client telnet minimal pentru shell-ul vxWorks al unitatii. */
final class Unit {
    interface Listener {
        void line(String s);
        void state(boolean connected, String message);
    }

    private Socket sock;
    private OutputStream out;
    private Thread reader;
    private volatile boolean running;
    private volatile boolean promptSeen;
    private final Object writeLock = new Object();
    private final Object requestLock = new Object();
    private StringBuilder capture;
    private volatile boolean capturing;
    private volatile java.io.ByteArrayOutputStream rawOut;
    private volatile boolean rawCapturing;
    private Listener listener;

    void setListener(Listener l) { listener = l; }

    synchronized void connect(String ip, int port, int timeoutMs) throws Exception {
        disconnect();
        Socket s = new Socket();
        boolean pan = Net.bindPan(s);
        s.connect(new InetSocketAddress(ip, port), timeoutMs);
        s.setTcpNoDelay(true);
        sock = s;
        out = s.getOutputStream();
        running = true;
        final InputStream in = s.getInputStream();
        reader = new Thread(() -> readLoop(in), "smeg-telnet");
        reader.setDaemon(true);
        reader.start();
        if (listener != null) listener.state(true, "Conectat la " + ip + ":" + port
                + (pan ? " (PAN)" : ""));
    }

    synchronized void disconnect() {
        running = false;
        try { if (sock != null) sock.close(); } catch (Exception ignored) { }
        sock = null;
        out = null;
    }

    boolean isConnected() {
        Socket s = sock;
        return running && s != null && !s.isClosed() && s.isConnected();
    }

    void send(String cmd) {
        synchronized (writeLock) {
            try {
                if (out == null) throw new Exception("neconectat");
                out.write((cmd + "\r\n").getBytes("ISO-8859-1"));
                out.flush();
            } catch (Exception e) {
                if (listener != null) listener.line("[eroare trimitere: " + e + "]");
            }
        }
    }

    /** Trimite o comanda si asteapta promptul "->"; intoarce tot ce a raspuns unitatea. */
    String request(String cmd, long timeoutMs) {
        synchronized (requestLock) {
            capture = new StringBuilder();
            promptSeen = false;
            capturing = true;
            send(cmd);
            long end = System.currentTimeMillis() + timeoutMs;
            while (!promptSeen && System.currentTimeMillis() < end && isConnected()) {
                try { Thread.sleep(50); } catch (InterruptedException e) { break; }
            }
            capturing = false;
            String result = capture == null ? "" : capture.toString();
            capture = null;
            return result;
        }
    }

    /**
     * Trimite o comanda si capteaza TOT output-ul brut, inclusiv task-urile care tiparesc
     * dupa ce promptul a aparut (ex. taskSpawn + doGetUPKey). Se opreste cand nu mai vine
     * nimic timp de quietMs (dupa ce a aparut startMarker) sau la maxMs.
     */
    String requestOutput(String cmd, String startMarker, long quietMs, long maxMs) {
        synchronized (requestLock) {
            final java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            rawOut = buf;
            rawCapturing = true;
            send(cmd);
            long start = System.currentTimeMillis();
            long lastChange = start;
            int last = -1;
            boolean started = startMarker == null;
            int expected = -1;
            while (isConnected()) {
                int len = buf.size();
                long now = System.currentTimeMillis();
                if (len != last) { last = len; lastChange = now; }
                String s = null;
                try { s = buf.toString("ISO-8859-1"); } catch (Exception ignored) { }
                if (s != null) {
                    if (!started && s.contains(startMarker)) {
                        started = true;
                        expected = expectedCount(s);
                    }
                    if (started) {
                        if (expected >= 0) {
                            // Stim exact cate chei vin: asteptam pana le avem pe toate,
                            // fara sa intrerupem la o pauza scurta a unitatii.
                            if (entryCount(s) >= expected) break;
                            // dar daca dump-ul e trunchiat, nu astepta la infinit
                            if (len > 0 && now - lastChange >= Math.max(15000, quietMs)) break;
                        } else if (len > 0 && now - lastChange >= quietMs) {
                            break;
                        }
                    } else if (now - start >= Math.max(8000, quietMs * 2)) {
                        break;
                    }
                }
                if (now - start > maxMs) break;
                try { Thread.sleep(100); } catch (InterruptedException e) { break; }
            }
            rawCapturing = false;
            rawOut = null;
            try { return buf.toString("ISO-8859-1"); } catch (Exception e) { return buf.toString(); }
        }
    }

    /** Ca requestOutput, dar se opreste imediat ce apare un marker cunoscut (ex. ZZEND). */
    String requestUntil(String cmd, String marker, long maxMs) {
        synchronized (requestLock) {
            final java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            rawOut = buf;
            rawCapturing = true;
            send(cmd);
            long start = System.currentTimeMillis();
            while (isConnected()) {
                String s;
                try { s = buf.toString("ISO-8859-1"); } catch (Exception e) { s = buf.toString(); }
                if (s.contains(marker)) {
                    try { Thread.sleep(150); } catch (InterruptedException ignored) { }
                    break;
                }
                if (System.currentTimeMillis() - start > maxMs) break;
                try { Thread.sleep(50); } catch (InterruptedException e) { break; }
            }
            rawCapturing = false;
            rawOut = null;
            try { return buf.toString("ISO-8859-1"); } catch (Exception e) { return buf.toString(); }
        }
    }

    private static int expectedCount(String s) {
        int i = s.indexOf("ShowStatus (");
        if (i < 0) return -1;
        int j = i + "ShowStatus (".length();
        int k = j;
        while (k < s.length() && Character.isDigit(s.charAt(k))) k++;
        try { return Integer.parseInt(s.substring(j, k)); } catch (Exception e) { return -1; }
    }

    private static int entryCount(String s) {
        return count(s, " <int> : ") + count(s, " <bool> : ") + count(s, " <float> : ")
                + count(s, " <string> : ") + count(s, " <array> : ") + count(s, " <unknown>");
    }

    private static int count(String s, String sub) {
        int n = 0, i = 0;
        while ((i = s.indexOf(sub, i)) >= 0) { n++; i += sub.length(); }
        return n;
    }

    private void readLoop(InputStream in) {
        StringBuilder line = new StringBuilder();
        try {
            int b;
            while (running && (b = in.read()) != -1) {
                if (b == 255) { // IAC telnet
                    int cmd = in.read();
                    if (cmd == 253 || cmd == 251) {
                        int opt = in.read();
                        raw(new byte[]{(byte) 255, (byte) (cmd == 253 ? 252 : 254), (byte) opt});
                    } else if (cmd == 250) {
                        int x, prev = 0;
                        while ((x = in.read()) != -1) {
                            if (prev == 255 && x == 240) break;
                            prev = x;
                        }
                    } else if (cmd == 254 || cmd == 252) {
                        in.read();
                    }
                    continue;
                }
                if (rawCapturing) {
                    // Citire bruta: NU mai trimitem fiecare fragment catre consola/UI/log,
                    // altfel citirea incetineste si unitatea se blocheaza pe TCP.
                    java.io.ByteArrayOutputStream r = rawOut;
                    if (r != null) r.write(b);
                    continue;
                }
                if (b == '\r') continue;
                if (b == '\n') { emit(line); continue; }
                line.append((char) b);
                if (in.available() == 0 && line.length() > 0) emit(line);
            }
        } catch (Exception ignored) {
        } finally {
            running = false;
            try { if (sock != null) sock.close(); } catch (Exception ignored) { }
            if (listener != null) listener.state(false, "Conexiunea s-a inchis");
        }
    }

    private void raw(byte[] data) {
        try {
            synchronized (writeLock) {
                if (out != null) {
                    out.write(data);
                    out.flush();
                }
            }
        } catch (Exception ignored) { }
    }

    private void emit(StringBuilder line) {
        String t = line.toString();
        line.setLength(0);
        if (t.isEmpty()) return;
        if (t.contains("Type <CR>") || t.contains("Q<CR> or q<CR>")) {
            send("q");
            line(t.trim());
            return;
        }
        String tr = t.trim();
        if (tr.equals("->") || tr.endsWith("->")) promptSeen = true;
        line(t);
    }

    private void line(String t) {
        if (capturing && capture != null) capture.append(t).append('\n');
        if (listener != null) listener.line(t);
    }
}
