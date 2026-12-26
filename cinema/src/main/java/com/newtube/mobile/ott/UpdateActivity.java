package com.newtube.mobile.ott;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/** One signed host release owns all embedded components. Upstream versions are informational. */
public final class UpdateActivity extends Activity {
    private static final String PREFS="lighting_updates";
    private static final long DAY = 86400000L;
    private static final ExecutorService automatic=Executors.newSingleThreadExecutor();
    private final ExecutorService requests=Executors.newFixedThreadPool(2);
    private TextView status, action;
    private LightingRelease offer;
    private LinearLayout body;
    private final int white=0xfff6f7ff, muted=0xffb5b7c3, accent=0xffb9c8ff;

    public static void open(Context c) { c.startActivity(new Intent(c,UpdateActivity.class)); }

    public static void onForeground(Activity host) {
        if (!LightingRelease.PACKAGE.equals(host.getPackageName())) return;
        SharedPreferences prefs=host.getSharedPreferences(PREFS,MODE_PRIVATE);
        if (!prefs.getBoolean("daily",false)) return;
        long now=System.currentTimeMillis(), last=prefs.getLong("checked",0);
        if (now>=last && now-last<DAY) return;
        prefs.edit().putLong("checked",now).apply();
        automatic.execute(()->{
            try {
                LightingRelease next=LightingRelease.check(host.getApplicationContext());
                if (next==null) return;
                host.runOnUiThread(()->{
                    if (!host.isFinishing() && !host.isDestroyed() && host.hasWindowFocus())
                        new AlertDialog.Builder(host).setTitle("Lighting "+next.version+" is available")
                            .setMessage("Review the signed update for all players.")
                            .setPositiveButton("Review",(d,i)->open(host))
                            .setNegativeButton("Later",null).show();
                });
            } catch (Exception offline) {
                prefs.edit().putLong("checked",System.currentTimeMillis()-DAY+3600000L).apply();
            }
        });
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView root=new ScrollView(this);
        root.setBackgroundColor(0xff08090d);
        body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(30),dp(20),dp(32));
        root.addView(body);
        setContentView(root);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
            androidx.core.graphics.Insets safe=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            return insets;
        });
        line("‹   Settings",16,accent).setOnClickListener(v->finish());
        line("Lighting updates",29,white);
        try {
            line("Installed   "+getPackageManager().getPackageInfo(getPackageName(),0).versionName,15,muted);
        } catch (Exception ignored) {}
        status=line("Checking for a signed build…",16,white);
        action=line("Check again",16,Color.BLACK);
        action.setGravity(Gravity.CENTER);
        GradientDrawable fill=new GradientDrawable();
        fill.setColor(accent); fill.setCornerRadius(dp(26));
        action.setBackground(fill);
        action.setMinHeight(dp(50));
        action.setOnClickListener(v->request(offer));
        SharedPreferences settings=getSharedPreferences(PREFS,MODE_PRIVATE);
        Switch toggle=new Switch(this);
        toggle.setText("Check daily when I open Lighting");
        toggle.setTextColor(white);
        toggle.setChecked(settings.getBoolean("daily",false));
        toggle.setMinHeight(dp(68));
        toggle.setOnCheckedChangeListener((button,on)->settings.edit().putBoolean("daily",on).apply());
        body.addView(toggle);
        line("Includes preview releases from harshsinghalh/meetube. Android asks before installing. "
                +"One update keeps MeeTube, MeeTune, AETHER and My OTT together.",14,muted);
        line("Original projects",20,white);
        line("These versions are checked separately. New changes enter Lighting after integration and testing.",14,muted);
        upstream("MeeTube","yashoncode/meetube","3.9.0");
        upstream("AETHER","GHOSTxASR/AETHER","3.2.0");
        upstream("Euthopiar",Euthopiar.PROJECT,"1.9.9");
        request(null);
    }

    private void request(LightingRelease next) {
        action.setEnabled(false);
        action.setAlpha(.5f);
        status.setText(next==null?"Checking GitHub…":"Downloading and verifying Lighting "+next.version+"…");
        requests.execute(()->{
            try {
                if (next==null) {
                    LightingRelease available=LightingRelease.check(this);
                    runOnUiThread(()->{
                        offer=available;
                        result(offer==null?"You have the latest available build.":"Lighting "+offer.version+" is available.");
                    });
                } else {
                    File apk=next.download(this);
                    runOnUiThread(()->{
                        if (isFinishing() || isDestroyed()) return;
                        try {
                            Euthopiar.install(this,apk);
                            result("Signature verified. Complete the update in Android.");
                        } catch (RuntimeException unavailable) { result("Android could not open the installer."); }
                    });
                }
            } catch (SecurityException denied) {
                runOnUiThread(()->result("Update blocked. The package, version, device or signing certificate does not match."));
            } catch (Exception error) {
                runOnUiThread(()->result("Could not reach the release. Check your connection and try again."));
            }
        });
    }
    private void result(String text) {
        if (isFinishing() || isDestroyed()) return;
        status.setText(text);
        action.setText(offer==null?"Check again":"Download "+offer.version);
        action.setEnabled(true); action.setAlpha(1);
    }
    private void upstream(String label,String repo,String bundled) {
        TextView v=line(label+"   "+bundled,15,white);
        requests.execute(()->{
            String name;
            try {
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                Euthopiar.fetch("https://api.github.com/repos/"+repo+"/releases/latest",data,1048576);
                name=new JSONObject(data.toString("UTF-8")).getString("tag_name").replaceFirst("^[vV]","");
                if (!name.matches("[A-Za-z0-9._+-]{1,40}")) name="unknown";
            } catch (Exception e) { name="unavailable"; }
            String latest=name;
            runOnUiThread(()->v.setText(label+"   "+bundled+"   ·   Upstream "+latest));
        });
    }
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private TextView line(String s,int size,int ink) {
        TextView v=new TextView(this);
        v.setText(s); v.setTextColor(ink); v.setTextSize(size); v.setPadding(0,dp(11),0,dp(11));
        if (size>=20) v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        body.addView(v,new LinearLayout.LayoutParams(-1,-2));
        return v;
    }
    @Override protected void onDestroy() { requests.shutdownNow(); super.onDestroy(); }
}
