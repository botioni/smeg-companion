package ro.smegprobe;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Helper-e mici pentru UI construit programatic (fara XML, fara AndroidX). */
final class Ui {
    static final int BG = 0xFFF1F3F6;
    static final int CARD = 0xFFFFFFFF;
    static final int TEXT = 0xFF17191C;
    static final int MUTED = 0xFF68707C;
    static final int ACCENT = 0xFF0B63B6;
    static final int ACCENT_SOFT = 0xFFE3EEFB;
    static final int OK = 0xFF16804A;
    static final int OK_SOFT = 0xFFE3F4EA;
    static final int OFF = 0xFF8A94A3;
    static final int OFF_SOFT = 0xFFEDF0F4;
    static final int WARN = 0xFF9A5B00;
    static final int WARN_SOFT = 0xFFFDF0DA;
    static final int DIFF = 0xFF6B21A8;
    static final int DIFF_SOFT = 0xFFF2E9FD;
    static final int LINE = 0xFFE2E6EC;

    private Ui() { }

    static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    static GradientDrawable round(int color, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    static GradientDrawable round(int color, float radiusDp, int strokeColor, Context c) {
        GradientDrawable d = round(color, radiusDp, c);
        d.setStroke(dp(c, 1), strokeColor);
        return d;
    }

    static void pad(View v, Context c, float l, float t, float r, float b) {
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    static LinearLayout box(Context c, boolean vertical) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        l.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(CARD, 14, LINE, c));
        pad(l, c, 14, 14, 14, 14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, dp(c, 12));
        l.setLayoutParams(lp);
        return l;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.08f);
        return t;
    }

    static TextView title(Context c, String s) {
        TextView t = text(c, s, 17, TEXT, true);
        pad(t, c, 0, 0, 0, 6);
        return t;
    }

    static TextView subtitle(Context c, String s) {
        TextView t = text(c, s, 12.5f, MUTED, false);
        pad(t, c, 0, 0, 0, 8);
        return t;
    }

    static TextView sectionLabel(Context c, String s) {
        TextView t = text(c, s.toUpperCase(), 11, MUTED, true);
        t.setLetterSpacing(0.06f);
        pad(t, c, 2, 2, 0, 10);
        return t;
    }

    static TextView chip(Context c, String s, int fg, int bg) {
        TextView t = text(c, s, 12, fg, true);
        t.setBackground(round(bg, 20, c));
        pad(t, c, 10, 5, 10, 5);
        return t;
    }

    static TextView button(Context c, String s, Runnable click) {
        TextView b = text(c, s, 14, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        pad(b, c, 14, 11, 14, 11);
        GradientDrawable bg = round(ACCENT, 10, c);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, null));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    static TextView buttonSoft(Context c, String s, Runnable click) {
        TextView b = text(c, s, 14, ACCENT, true);
        b.setGravity(Gravity.CENTER);
        pad(b, c, 14, 11, 14, 11);
        GradientDrawable bg = round(ACCENT_SOFT, 10, c);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x220B63B6), bg, null));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, -2, w);
    }

    static void margin(View v, Context c, float l, float t, float r, float b) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p instanceof LinearLayout.LayoutParams) {
            ((LinearLayout.LayoutParams) p).setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        }
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(c, 1));
        lp.setMargins(0, dp(c, 8), 0, dp(c, 8));
        v.setLayoutParams(lp);
        return v;
    }

    static View gap(Context c, float h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, h)));
        return v;
    }

    /** Rand eticheta/valoare, folosit in carduri. */
    static LinearLayout kv(Context c, String k, String v, int vColor, boolean boldValue) {
        LinearLayout r = row(c);
        TextView a = text(c, k, 13.5f, TEXT, false);
        r.addView(a, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = text(c, v, 13.5f, vColor, boldValue);
        b.setGravity(Gravity.END);
        r.addView(b);
        pad(r, c, 0, 6, 0, 6);
        return r;
    }
}
