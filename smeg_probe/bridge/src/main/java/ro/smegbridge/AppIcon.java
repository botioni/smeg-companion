package ro.smegbridge;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;

/** Iconita aplicatiei (PNG mic) si culoarea ei dominanta, cu cache. */
final class AppIcon {
    private static final int SIZE = 40;      // cel mai mare afisaj pe unitate = 40 px
    private static final int SMALL = 32;     // daca iese tot prea mare
    private static final int MAX_BYTES = 3500;
    private static final HashMap<String, byte[]> PNG = new HashMap<>();
    private static final HashMap<String, String> COL = new HashMap<>();

    private AppIcon() { }

    private static void prep(Context c, String pkg) {
        if (PNG.containsKey(pkg)) return;
        try {
            Drawable d = c.getPackageManager().getApplicationIcon(pkg);
            byte[] out = null;
            String col = "";
            int sz = SIZE;
            for (int attempt = 0; attempt < 2; attempt++) {
                Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(b);
                d.setBounds(0, 0, sz, sz);
                d.draw(cv);
                if (attempt == 0) col = dominant(b);
                poster(b);
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.PNG, 100, bo);
                out = bo.toByteArray();
                b.recycle();
                if (out.length <= MAX_BYTES || sz <= SMALL) break;
                sz = SMALL;
            }
            PNG.put(pkg, out);
            COL.put(pkg, col);
        } catch (Throwable t) {
            PNG.put(pkg, new byte[0]);
            COL.put(pkg, "");
        }
    }

    /** Reduce culorile (16 niveluri / canal, alfa ~4 niveluri): PNG-ul se comprima mult mai bine. */
    private static void poster(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int a = (p >>> 24) & 0xFF;
            if (a < 24) { px[i] = 0; continue; }
            a = a >= 232 ? 255 : ((a & 0xC0) | 0x20);
            int r = ((p >> 16) & 0xF0) | 8, g = ((p >> 8) & 0xF0) | 8, bl = (p & 0xF0) | 8;
            px[i] = (a << 24) | (r << 16) | (g << 8) | bl;
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
    }

    static synchronized byte[] png(Context c, String pkg) {
        prep(c, pkg);
        return PNG.get(pkg);
    }

    static synchronized String color(Context c, String pkg) {
        prep(c, pkg);
        String s = COL.get(pkg);
        return s == null ? "" : s;
    }

    /** Culoarea cea mai "vie" din iconita (medie ponderata cu saturatia si luminozitatea). */
    private static String dominant(Bitmap b) {
        double r = 0, g = 0, bl = 0, wt = 0;
        float[] hsv = new float[3];
        for (int y = 0; y < b.getHeight(); y++) {
            for (int x = 0; x < b.getWidth(); x++) {
                int p = b.getPixel(x, y);
                if (Color.alpha(p) < 200) continue;
                Color.colorToHSV(p, hsv);
                if (hsv[1] < 0.30f || hsv[2] < 0.30f) continue;
                double w = hsv[1] * hsv[2];
                r += Color.red(p) * w;
                g += Color.green(p) * w;
                bl += Color.blue(p) * w;
                wt += w;
            }
        }
        if (wt < 5) return "";
        return String.format("#%02x%02x%02x", (int) (r / wt), (int) (g / wt), (int) (bl / wt));
    }
}
