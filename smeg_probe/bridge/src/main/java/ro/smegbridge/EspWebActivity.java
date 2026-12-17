package ro.smegbridge;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Pagina web a ESP-ului (dashboard, setari WiFi, scan, loguri) direct in Bridge. */
public class EspWebActivity extends Activity {
    private WebView web;
    private LinearLayout top;

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private GradientDrawable bg(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private Button tb(String s, Runnable r) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(12);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setPadding(dp(10), dp(4), dp(10), dp(4));
        b.setBackground(bg(0xFF112A40, 8));
        b.setOnClickListener(v -> r.run());
        return b;
    }

    @Override protected void onCreate(Bundle st) {
        super.onCreate(st);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF08131F);

        top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xFF0F2234);
        top.setPadding(dp(10), dp(6), dp(10), dp(6));

        TextView title = new TextView(this);
        title.setText("SMEG-MODEM");
        title.setTextColor(0xFF7DD3FC);
        title.setTextSize(16);
        title.getPaint().setFakeBoldText(true);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        top.addView(tb("WiFi", () -> {
            try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
            catch (Exception ignored) { }
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        top.addView(tb("Reincarca", () -> { if (web != null) web.reload(); }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        top.addView(tb("Inchide", () -> finish()), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(top, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(false);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        web.setWebViewClient(new WebViewClient());
        web.setBackgroundColor(0xFF08131F);
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        web.loadUrl(EspAp.base(this) + "/");
    }

    @Override protected void onResume() {
        super.onResume();
        // daca revii din setarile WiFi, reincarca pagina
        if (web != null) web.loadUrl(EspAp.base(this) + "/");
    }

    @Override protected void onDestroy() {
        if (web != null) {
            try { web.loadUrl("about:blank"); web.destroy(); } catch (Exception ignored) { }
            web = null;
        }
        super.onDestroy();
    }
}
