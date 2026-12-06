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
    private static final int SIZE = 48;
    private static final HashMap<String, byte[]> PNG = new HashMap<>();
    private static final HashMap<String, String> COL = new HashMap<>();

    private AppIcon() { }

    private static void prep(Context c, String pkg) {
        if (PNG.containsKey(pkg)) return;
        try {
            Drawable d = c.getPackageManager().getApplicationIcon(pkg);
            Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            d.setBounds(0, 0, SIZE, SIZE);
            d.draw(cv);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.PNG, 100, bo);
            PNG.put(pkg, bo.toByteArray());
            COL.put(pkg, dominant(b));
            b.recycle();
        } catch (Throwable t) {
            PNG.put(pkg, new byte[0]);
            COL.put(pkg, "");
        }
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
