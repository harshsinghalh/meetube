package com.newtube.mobile.cinema;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.FrameLayout;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** Local, output-only FX surface. One per foreground player, never on the playback data path. */
public final class SakugaLayer extends WebView {
    private static final String PAGE = "file:///android_asset/sakuga/index.html";
    private final int[] at = new int[2], target = new int[2];
    private final boolean particles, words;
    private boolean ready;
    private String pending;

    public static void open(FrameLayout host) {
        open(host, Cinema.prefs(host.getContext()));
    }

    public static void open(FrameLayout host, SharedPreferences p) {
        close(host);
        Context c = host.getContext();
        if (!Cinema.enabled(p,"motion") || !Cinema.animations(c) || Cinema.lowMemory(c) || Cinema.conserve(c)
                || !(p.getBoolean("particles", true) || p.getBoolean("words", true))) return;
        try {
            if (Build.VERSION.SDK_INT >= 26 && WebView.getCurrentWebViewPackage() == null) return;
            SakugaLayer layer = new SakugaLayer(c, p);
            host.setTag(R.id.cinema_fx, layer);
            host.addView(layer, new FrameLayout.LayoutParams(-1, -1));
            layer.loadUrl(PAGE);
        } catch (RuntimeException | LinkageError unsupported) {
            close(host); // System WebView is optional. Native presses still work.
        }
    }

    public static void close(FrameLayout host) {
        SakugaLayer layer = (SakugaLayer) host.getTag(R.id.cinema_fx);
        if (layer != null) {
            host.setTag(R.id.cinema_fx, null);
            layer.ready = false;
            layer.pending = null;
            host.removeView(layer);
            layer.destroy();
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private SakugaLayer(Context c, SharedPreferences prefs) {
        super(c);
        particles = prefs.getBoolean("particles", true);
        words = prefs.getBoolean("words", true);
        setBackgroundColor(Color.TRANSPARENT);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        WebSettings settings = getSettings();
        settings.setBlockNetworkLoads(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(true);
        setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return true;
            }

            @Override public void onPageFinished(WebView v, String url) {
                if (getParent() == null || !PAGE.equals(url)) return;
                ready = true;
                if (pending != null) evaluateJavascript(pending, null);
                pending = null;
            }

            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
                if (getParent() instanceof FrameLayout) close((FrameLayout) getParent());
                return true;
            }
        });
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) { return false; }

    static void emit(View view, String key, int direction) {
        View host = view;
        while (host != null) {
            SakugaLayer layer = (SakugaLayer) host.getTag(R.id.cinema_fx);
            if (layer != null) {
                layer.drawAt(view, key, direction);
                return;
            }
            host = host.getParent() instanceof View ? (View) host.getParent() : null;
        }
    }

    private void drawAt(View view, String key, int dir) {
        if (getWidth() <= 0 || Cinema.conserve(getContext())) return;
        getLocationInWindow(at);
        view.getLocationInWindow(target);
        float d = getResources().getDisplayMetrics().density;
        int w = Math.round(view.getWidth() / d), h = Math.round(view.getHeight() / d);
        int x = Math.round((target[0] - at[0]) / d) + w / 2;
        int y = Math.round((target[1] - at[1]) / d) + h / 2;
        if (key.equals("seek")) {
            x = Math.round(getWidth() / d * (dir < 0 ? .23f : .77f));
            y = Math.round(getHeight() / d / 2);
            w = h = 48;
        }
        // Keys come from the fixed mapping in SakugaMotion. No titles, URLs or account data.
        String js = "window.react && react(" + org.json.JSONObject.quote(key) + "," + particles + "," + words
                + "," + x + "," + y + "," + w + "," + h + "," + dir + ")";
        if (ready) evaluateJavascript(js, null);
        else pending = js;
    }
}
