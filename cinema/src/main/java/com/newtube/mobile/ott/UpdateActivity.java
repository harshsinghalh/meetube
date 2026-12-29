package com.newtube.mobile.ott;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import com.newtube.mobile.Profiles;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import com.newtube.mobile.ui.hable.HableViews;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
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
    private Switch channel;
    private HableViews ui;
    private final int white=0xfff6f7ff, muted=0xffb5b7c3, accent=0xffb9c8ff;

    public static void open(Context c) { c.startActivity(new Intent(c,UpdateActivity.class)); }

    public static void onForeground(Activity host) {
        if (!LightingRelease.PACKAGE.equals(host.getPackageName()) || Profiles.isKids()
                || Profiles.isIncognito() || Profiles.needsUnlock(host)) return;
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
                    if (!host.isFinishing() && !host.isDestroyed() && host.hasWindowFocus()
                            && prefs.getBoolean("daily",false)
                            && (!next.preview || prefs.getBoolean("previews",true)))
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
        Profiles.guardScreen(this,this::screen);
    }

    private void screen() {
        ui=new HableViews(this,new GlassTheme(GlassTheme.AMOLED,Glass.isSolid(),true,1),false);
        ScrollView root=new ScrollView(this);
        root.setBackgroundColor(ui.theme.background);
        body=ui.box(true);
        int side=dp(Math.max(16,(getResources().getConfiguration().screenWidthDp-560)/2));
        body.setPadding(side,dp(12),side,dp(32));
        root.addView(body);
        setContentView(root);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
            androidx.core.graphics.Insets safe=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            return insets;
        });
        LinearLayout header=ui.box(false);
        header.setBackground(ui.pane(30,false));
        header.setPadding(dp(18),dp(6),dp(6),dp(6));
        TextView title=ui.text("Lighting updates",21,white);
        title.setTypeface(ui.strong);
        ui.weight(header,title,0);
        header.addView(ui.button("Done",this::finish));
        ui.add(body,header,0);

        LinearLayout card=card();
        String version="Lighting";
        try { version=getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
        catch (android.content.pm.PackageManager.NameNotFoundException ignored) {}
        line(card,"Installed on this device",14,muted);
        line(card,version,24,white);
        status=line(card,"Checking GitHub…",15,white);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        action=ui.button("Check for updates",()->request(offer));
        action.setSelected(true);
        ui.add(card,action,16);
        line(card,"One signed update keeps your players and settings together. Android asks before installing.",14,muted);

        section("Update preferences");
        SharedPreferences settings=getSharedPreferences(PREFS,MODE_PRIVATE);
        LinearLayout switches=card();
        ui.add(switches,ui.switchControl("Check daily when I open Lighting",settings.getBoolean("daily",false),
                on->settings.edit().putBoolean("daily",on).apply()),0);
        channel=ui.switchControl("Include preview builds",settings.getBoolean("previews",true),on->{
            settings.edit().putBoolean("previews",on).remove("checked").apply();
            offer=null;
            request(null);
        });
        ui.add(switches,channel,0);
        section("Inside this build");
        LinearLayout included=card();
        line(included,"MeeTube "+LightingRelease.UPSTREAM+" · Epic",18,white);
        line(included,"Profiles, video colors, speed gestures, caption languages and MeeTune playback after closing the app.",15,muted);
        line(included,"Joi, AETHER, MeeVision, My OTT and Hable are included.",15,muted);

        section("Original projects");
        LinearLayout sources=card();
        line(sources,"Original releases need a compatible Lighting build before you can install them here.",14,muted);
        upstream(sources,"MeeTube","yashoncode/meetube",LightingRelease.UPSTREAM);
        upstream(sources,"AETHER","GHOSTxASR/AETHER","3.2.0");
        upstream(sources,"Euthopiar",Euthopiar.PROJECT,"1.9.9");
        request(null);
    }

    private void request(LightingRelease next) {
        if (!channel.isEnabled()) return;
        channel.setEnabled(false);
        action.setEnabled(false);
        action.setAlpha(.5f);
        action.setText(next==null?"Checking…":"Verifying update…");
        status.setText(next==null?"Checking GitHub…":"Downloading and verifying Lighting "+next.version+"…");
        requests.execute(()->{
            try {
                if (next==null) {
                    LightingRelease available=LightingRelease.check(this);
                    runOnUiThread(()->{
                        offer=available;
                        result(offer==null?"No newer build on this channel.":"Lighting "+offer.version+(offer.preview?" preview":"")+" is available.");
                    });
                } else {
                    File apk=next.download(this);
                    runOnUiThread(()->{
                        if (isFinishing() || isDestroyed() || !hasWindowFocus()) {
                            apk.delete();
                            result("Return to this screen and tap Download to continue.");
                            return;
                        }
                        try {
                            Euthopiar.install(this,apk);
                            offer=null;
                            result("Signature verified. Complete the update in Android.");
                        } catch (RuntimeException unavailable) { apk.delete(); result("Android could not open the installer."); }
                    });
                }
            } catch (SecurityException denied) {
                runOnUiThread(()->result("Update blocked. The file, version, device or signing certificate does not match."));
            } catch (Exception error) {
                runOnUiThread(()->result("Could not reach the release. Check your connection and try again."));
            }
        });
    }
    private void result(String text) {
        if (isFinishing() || isDestroyed()) return;
        status.setText(text);
        action.setText(offer==null?"Check again":"Download "+offer.version);
        channel.setEnabled(true);
        action.setEnabled(true); action.setAlpha(1);
    }
    private void upstream(LinearLayout panel,String label,String repo,String bundled) {
        line(panel,label+"  ·  "+bundled,16,white);
        TextView v=line(panel,"Checking latest release…",14,muted);
        requests.execute(()->{
            String name;
            try {
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                Euthopiar.fetch("https://api.github.com/repos/"+repo+"/releases/latest",data,1048576);
                name=new JSONObject(data.toString("UTF-8")).getString("tag_name").replaceFirst("^[vV]","");
                if (!name.matches("[A-Za-z0-9._+-]{1,40}")) name="unknown";
            } catch (Exception e) { name="unavailable"; }
            String latest=name;
            runOnUiThread(()->{
                if (isDestroyed() || isFinishing()) return;
                v.setText(latest.equals(bundled) ? "Matches the original release"
                        : latest.equals("unavailable") || latest.equals("unknown") ? "Could not check the original release"
                        : "Latest original release  ·  "+latest);
            });
        });
    }
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private LinearLayout card() {
        LinearLayout panel=ui.box(true);
        panel.setBackground(ui.pane(24,false));
        panel.setPadding(dp(18),dp(6),dp(18),dp(18));
        ui.add(body,panel,12);
        return panel;
    }
    private void section(String name) {
        TextView label=ui.text(name,19,white);
        label.setTypeface(ui.strong);
        label.setPadding(dp(5),0,0,0);
        ui.add(body,label,24);
    }
    private TextView line(LinearLayout host,String s,int size,int ink) {
        TextView v=ui.text(s,size,ink);
        v.setLineSpacing(dp(2),1);
        if (size>=18) v.setTypeface(ui.strong);
        ui.add(host,v,10);
        return v;
    }
    @Override protected void onDestroy() { requests.shutdownNow(); super.onDestroy(); }
}
