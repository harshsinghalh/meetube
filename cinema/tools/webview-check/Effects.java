package check.sakuga;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.webkit.*;

/** Standalone Android smoke test of the exact player assets from an APK. No network permission. */
public final class Effects extends Activity {
    private static final String TAG = "SakugaCheck";
    private int errors;
    private boolean started;

    @Override public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        WebView view = new WebView(this);
        setContentView(view);
        WebSettings settings = view.getSettings();
        settings.setBlockNetworkLoads(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(true);
        Log.i(TAG, "Starting " + WebView.getCurrentWebViewPackage().versionName);
        view.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage message) {
                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    errors++;
                    Log.e(TAG, message.message() + " at " + message.lineNumber());
                }
                return true;
            }
        });
        view.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView web, String url) {
                if (started) return;
                started = true;
                String test = "(() => {const keys=Object.keys(words);"
                        + "window.framesSeen=0;window.startedAt=performance.now();"
                        + "requestAnimationFrame(function frame(){if(++window.framesSeen<120)requestAnimationFrame(frame);});"
                        + "for(const key of keys) react(key,true,true,182,220,48,48,1);"
                        + "react('seek',true,true,74,210,48,48,-1);"
                        + "const box=anchor.getBoundingClientRect();"
                        + "return [keys.length,box.left+box.width/2,box.top+box.height/2,"
                        + "Sakuga.FX.stats().items>0];})()";
                web.evaluateJavascript(test, result -> {
                    Log.i(TAG, "Moves, seek center, active particles " + result);
                    if (!"[14,74,210,true]".equals(result)) errors++;
                    web.postDelayed(() -> measureIdle(web, 1), 7000);
                });
            }
        });
        view.loadUrl("file:///android_asset/sakuga/index.html");
    }

    // Keep the original seven-second verdict. If the rendering thread is starved,
    // measure eventual cleanup too, without counting delayed cleanup as on time.
    private void measureIdle(WebView web, int sample) {
        web.evaluateJavascript("[Sakuga.FX.stats().items,document.querySelectorAll('.sk-w').length,"
                + "window.framesSeen,Math.round(performance.now()-window.startedAt)]", result -> {
            boolean empty = result.startsWith("[0,0,");
            boolean pass = empty && errors == 0;
            String status = pass ? (sample == 1 ? "PASS" : "DELAYED") : "FAIL";
            Log.i(TAG, status + " idle=" + result + " errors=" + errors + " sample=" + sample);
            if (!empty && sample < 5) web.postDelayed(() -> measureIdle(web, sample + 1), 7000);
        });
    }
}
