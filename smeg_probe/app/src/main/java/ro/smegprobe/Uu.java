package ro.smegprobe;

import java.io.ByteArrayOutputStream;

/** Decodor uuencode (formatul produs de comanda uuencode din vxWorks). */
final class Uu {
    private Uu() { }

    static byte[] decode(String text) {
        if (text == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean started = false;
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("begin ")) { started = true; continue; }
            if (line.equals("end")) break;
            if (!started) continue;
            if (line.equals("`")) continue;
            int len = (line.charAt(0) - 0x20) & 0x3F;
            if (len == 0) continue;
            int produced = 0;
            for (int i = 1; i + 3 < line.length() && produced < len; i += 4) {
                int a = (line.charAt(i) - 0x20) & 0x3F;
                int b = (line.charAt(i + 1) - 0x20) & 0x3F;
                int c = (line.charAt(i + 2) - 0x20) & 0x3F;
                int d = (line.charAt(i + 3) - 0x20) & 0x3F;
                out.write((a << 2) | (b >> 4));
                produced++;
                if (produced >= len) break;
                out.write(((b & 0x0F) << 4) | (c >> 2));
                produced++;
                if (produced >= len) break;
                out.write(((c & 0x03) << 6) | d);
                produced++;
            }
        }
        return out.toByteArray();
    }
}
