package com.newtube.mobile.ott;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.newtube.mobile.cinema.Cinema;
import com.newtube.mobile.ui.common.HighRefresh;
import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Native My OTT hub. Its preferences, document grants and updater are owned by this feature. */
public final class MyOttActivity extends Activity {
    private static final int PICK = 52, WHITE = 0xfffaf9ff, SOFT = 0xffc4c2d0;
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private OttStore store;
    private SharedPreferences prefs;
    private int theme, accent, surface, filter;
    private boolean motion, busy;
    private String status;
    private LinearLayout content;
    private ScrollView scroll;
    private PackageInfo installed;
    private boolean verified;

    public static boolean usesDocument(Context context,Uri uri) {
        return new OttStore(context).find(uri) != null;
    }

    public static boolean shortcut(Context context) {
        return new OttStore(context).settings.getBoolean("shortcut",true);
    }

    static final String STYLES = "myott.styles";

    // Pass only display options. Android does not synchronize SharedPreferences across processes.
    private static Intent styled(Context context, Intent intent) {
        Bundle options = new Bundle();
        new OttStore(context).settings.getAll().forEach((name,value) -> {
            if (value instanceof Integer) options.putInt(name,(Integer)value);
            if (value instanceof Boolean) options.putBoolean(name,(Boolean)value);
        });
        return intent.putExtra(STYLES,options);
    }

    public static void open(Context context) {
        Intent embedded = new Intent().setClassName(context,"com.euthopiar.MainActivity");
        if (embedded.resolveActivityInfo(context.getPackageManager(),0) != null) {
            context.startActivity(styled(context,embedded));
        } else tools(context);
    }

    public static void tools(Context context) {
        context.startActivity(new Intent(context,MyOttActivity.class));
    }

    @Override public void finish() {
        setResult(RESULT_OK,styled(this,new Intent()));
        super.finish();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new OttStore(this);
        prefs = store.settings;
        filter = state == null ? 0 : state.getInt("filter");
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        scroll.setClipToPadding(true);
        scroll.setOnApplyWindowInsetsListener((v,insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        content = column();
        content.setPadding(dp(18),dp(8),dp(18),dp(34));
        scroll.addView(content);
        setContentView(scroll);
        work.execute(() -> {
            File[] old = new File(getCacheDir(),"myott").listFiles();
            if (old != null) for (File file : old)
                if ((file.getName().startsWith("euthopiar-") || file.getName().startsWith("lighting-"))
                        && file.lastModified() < System.currentTimeMillis()-86400000L)
                    file.delete();
        });
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("filter",filter);
        super.onSaveInstanceState(out);
    }

    @Override protected void onResume() {
        super.onResume();
        installed = Euthopiar.installed(getPackageManager());
        verified = Euthopiar.trusted(installed);
        render();
    }

    @Override protected void onDestroy() {
        work.shutdownNow();
        super.onDestroy();
    }

    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private LinearLayout row() {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        v.setTypeface(Typeface.create("sans-serif",bold ? Typeface.BOLD : Typeface.NORMAL));
        return v;
    }

    private void box(View v,int color,int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        v.setBackground(shape);
    }

    private void action(View v,Runnable click) {
        v.setFocusable(true);
        v.setOnClickListener(button -> {
            if (prefs.getBoolean("haptic",true))
                button.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            if (motion) {
                com.newtube.mobile.cinema.SakugaMotion.tap(button);
            }
            click.run();
        });
    }

    private TextView button(String text, boolean primary, Runnable click) {
        TextView v = label(text,14,primary ? 0xff100d19 : WHITE,true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(48));
        v.setPadding(dp(15),dp(8),dp(15),dp(8));
        box(v,primary ? accent : surface,26);
        action(v,click);
        return v;
    }

    private void add(View view,int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(top);
        content.addView(view,lp);
    }

    private void render() {
        theme = Math.max(0,Math.min(SakugaView.NAMES.length-1,prefs.getInt("theme",0)));
        accent = SakugaView.ACCENTS[theme];
        surface = androidx.core.graphics.ColorUtils.blendARGB(0xff181823,accent,.055f);
        motion = prefs.getBoolean("motion",true) && Cinema.animations(this) && !Cinema.conserve(this);
        HighRefresh.applyIndependent(this,prefs.getBoolean("refresh",true) && motion);
        scroll.setBackgroundColor(prefs.getBoolean("black",false) ? 0xff000000 : 0xff0c0c14);
        content.removeAllViews();
        LinearLayout top = row();
        TextView back = button("‹",false,this::finish);
        back.setContentDescription("Back to MeeTube");
        back.setTextSize(25);
        top.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title = label("My OTT",24,WHITE,true);
        title.setPadding(dp(12),0,0,0);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        top.addView(button("Customize",false,this::settings));
        add(top,6);
        LinearLayout intro = new SakugaView(this,theme,motion,prefs.getBoolean("wind",true));
        box(intro,surface,26);
        intro.setClipToOutline(true);
        intro.setGravity(Gravity.BOTTOM);
        intro.setMinimumHeight(dp(prefs.getBoolean("compact",false) ? 174 : 235));
        intro.setPadding(dp(20),dp(24),dp(14),dp(21));
        TextView eyebrow = label("MOVIES   /   SERIES   /   ANIME",10,0xfffff5e9,true);
        eyebrow.setLetterSpacing(.14f);
        intro.addView(eyebrow);
        TextView brand = label("Euthopiar",34,WHITE,true);
        brand.setLetterSpacing(-.04f);
        intro.addView(brand);
        TextView version = label(installed == null ? "Optional standalone app" : verified ?
                "Connected   ·   v"+installed.versionName : "Unrecognized signature",13,WHITE,false);
        version.setPadding(0,dp(4),0,dp(18));
        intro.addView(version);
        TextView go = button(verified ? "▶   Open Euthopiar" : "Get Euthopiar",true,this::launch);
        intro.addView(go,new LinearLayout.LayoutParams(-2,-2));
        add(intro,21);

        TextView help = button("How to play with side lighting   ↗",false,this::guide);
        add(help,10);
        TextView update = label(busy ? status : "Check companion updates",14,accent,true);
        update.setGravity(Gravity.CENTER);
        update.setMinHeight(dp(48));
        if (!busy) action(update,() -> check(false));
        add(update,0);

        LinearLayout bar = row();
        bar.addView(label("My videos",22,WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        bar.addView(button("＋  Add video",false,this::pick));
        add(bar,16);
        List<OttStore.Entry> entries = store.entries();
        if (entries.isEmpty()) {
            TextView empty = label("Choose a video on this device to watch it here. My OTT remembers where you stopped.",15,SOFT,false);
            empty.setLineSpacing(dp(4),1);
            empty.setPadding(dp(18),dp(18),dp(18),dp(18));
            box(empty,surface,20);
            add(empty,15);
        } else {
            LinearLayout tabs = row();
            String[] names = {"All","Continue","Watched"};
            for (int i=0; i<3; i++) {
                int id = i;
                TextView chip = button(names[i],filter==i,() -> { filter=id; render(); });
                chip.setPadding(dp(3),dp(6),dp(3),dp(6));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,-2,1);
                if (i>0) lp.leftMargin = dp(6);
                tabs.addView(chip,lp);
            }
            add(tabs,14);
            int count = 0;
            for (OttStore.Entry e : entries) {
                if (filter==1 && (e.finished() || e.position==0) || filter==2 && !e.finished()) continue;
                add(video(e),12);
                count++;
            }
            if (count==0) add(label(filter==1 ? "No videos in progress" : "No completed videos",15,SOFT,false),18);
        }
        TextView note = label("Your Euthopiar watchlist and accounts stay in Euthopiar.",13,SOFT,false);
        note.setLineSpacing(dp(3),1);
        add(note,22);
    }

    private View video(OttStore.Entry e) {
        LinearLayout row = row();
        box(row,surface,18);
        row.setPadding(dp(14),dp(14),dp(8),dp(14));
        LinearLayout info = column();
        TextView title = label(e.title,16,WHITE,true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(title);
        String line = e.finished() ? "Watch again" : e.position>0 ? "Resume   ·   "+time(e.position)+" / "+time(e.duration) : "Play video";
        TextView progress = label("▶   "+line,13,accent,true);
        progress.setPadding(0,dp(6),0,0);
        info.addView(progress);
        row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        action(row,() -> startActivity(new Intent(this,OttPlayer.class).setData(e.uri)));
        TextView more = button("•••",false,() -> options(e));
        more.setContentDescription("Options for "+e.title);
        row.addView(more);
        return row;
    }

    private static String time(long ms) { return String.format(Locale.ROOT,"%d:%02d",ms/60000,ms/1000%60); }

    private void options(OttStore.Entry e) {
        new AlertDialog.Builder(this).setTitle(e.title).setItems(new String[]{"Play from start","Remove from My OTT"},
                (d,index) -> {
                    if (index == 0) {
                        store.put(new OttStore.Entry(e.uri,e.title,0,e.duration));
                        startActivity(new Intent(this,OttPlayer.class).setData(e.uri));
                    } else {
                        store.remove(e.uri);
                        // A persistable grant can also belong to MeeTune artwork. Keep shared grants intact.
                        render();
                    }
                }).show();
    }

    private void pick() {
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),PICK); }
        catch (android.content.ActivityNotFoundException unavailable) { toast("No document picker available"); }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=PICK || result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) return;
        try { getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (SecurityException denied) { toast("Choose a file that allows ongoing access"); return; }
        work.execute(() -> {
            String name = null;
            try (Cursor cursor = getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
                if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
            } catch (RuntimeException ignored) {}
            String title = name==null || name.trim().isEmpty() ? "Local video" : name;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                OttStore.Entry old = store.find(uri);
                store.put(old!=null ? old : new OttStore.Entry(uri,title,0,0));
                filter = 0;
                render();
            });
        });
    }

    private void heading(LinearLayout list, String title) {
        TextView heading = label(title,18,WHITE,true);
        heading.setPadding(0,dp(22),0,dp(6));
        androidx.core.view.ViewCompat.setAccessibilityHeading(heading,true);
        list.addView(heading);
    }

    private void settings() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = column();
        list.setPadding(dp(16),dp(10),dp(16),dp(15));
        scroll.addView(list);
        AlertDialog dialog = new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Customize My OTT").setView(scroll).setPositiveButton("Done",null).create();
        if (LightingRelease.PACKAGE.equals(getPackageName())) {
            list.addView(button("Check built-in My OTT updates",false,() -> {
                dialog.dismiss();
                lighting(null);
            }));
        }
        heading(list,"Appearance");
        select(list,"Theme","theme",0,SakugaView.NAMES);
        select(list,"Settings sheet","sheet",0,"Floating","Bottom","Full screen");
        toggle(list,"My OTT in MeeTube top bar","shortcut",true);
        toggle(list,"Pure black background","black",false);
        toggle(list,"Compact header","compact",false);
        heading(list,"Effects and feedback");
        select(list,"Home animation","weather",0,"Off","Snow","Sakura","Stars");
        toggle(list,"Liquid glass","glass",true);
        toggle(list,"Progress glow","progress",true);
        toggle(list,"Red playback line","redTrack",true);
        toggle(list,"Search glow","search",true);
        toggle(list,"Typing glow","typing",true);
        toggle(list,"Red watched line on thumbnails","watched",true);
        toggle(list,"Icons on time pills","timeIcon",true);
        toggle(list,"Refresh sound","sound",true);
        select(list,"Haptic strength","touch",1,"Light","System","Firm");
        heading(list,"Playback");
        select(list,"Local video captions","captions",0,OttPlayer.LABELS);
        list.addView(label("For streaming, choose Default subtitle language in Playback settings. English is preferred when available.",13,0xffbfc5dc,false));
        heading(list,"Sakuga");
        toggle(list,"Sakuga motion","motion",true);
        toggle(list,"Animate timeline while dragging","timeline",true);
        select(list,"Animation tempo","tempo",1,"Relaxed","Normal","Quick");
        toggle(list,"Wind particles","wind",true);
        toggle(list,"Animate play and pause","transport",true);
        toggle(list,"Seek effects","seek",true);
        toggle(list,"Sakuga particles","particles",true);
        toggle(list,"Comic lettering","words",true);
        toggle(list,"High refresh rate","refresh",true);
        toggle(list,"Touch feedback","haptic",true);
        TextView lights = label("Landscape side lighting",18,WHITE,true);
        lights.setPadding(0,dp(22),0,dp(12));
        list.addView(lights);
        toggle(list,"Side lighting","edges",true);
        toggle(list,"Left side","left",true);
        toggle(list,"Right side","right",true);
        toggle(list,"Continuous colour gradients","gradient",true);
        select(list,"Light spread","spread",0,"Focused","Soft","Diffuse");
        select(list,"Colour precision","precision",0,"Automatic","Standard");
        toggle(list,"Auto brightness","brightness",true);
        toggle(list,"Detect scene cuts","cuts",true);
        toggle(list,"Corner diffusion","corners",true);
        toggle(list,"Sparkles","sparkle",false);
        select(list,"Intensity","strength",3,"25%","50%","75%","100%");
        select(list,"Colour","colour",2,"Muted","Natural","Rich","Vivid");
        select(list,"Response","smooth",1,"Quick","Balanced","Soft");
        select(list,"Falloff","falloff",2,"Flat","Gentle","Medium","Deep");
        select(list,"Sampling","performance",0,"Adaptive","Eco","12 Hz","30 Hz","60 Hz");
        list.addView(button("Reset My OTT appearance",false,() -> {
            prefs.edit().clear().apply();
            dialog.dismiss();
        }));
        dialog.setOnDismissListener(d -> { if (!isFinishing()) render(); });
        dialog.show();
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            int mode = prefs.getInt("sheet",0);
            GradientDrawable panel = new GradientDrawable();
            panel.setColor(prefs.getBoolean("black",false) ? 0xff000000 : 0xff0d0d11);
            panel.setCornerRadius(mode == 2 ? 0 : dp(24));
            window.setBackgroundDrawable(panel);
            if (mode == 1) window.setGravity(Gravity.BOTTOM);
            if (mode != 0) window.setLayout(-1,mode == 2 ? -1 :
                    (int)(getResources().getDisplayMetrics().heightPixels*.84f));
        }
    }

    private void toggle(LinearLayout list,String title,String key,boolean initial) {
        android.widget.Switch control = new android.widget.Switch(this);
        control.setText(title);
        control.setTextColor(WHITE);
        control.setTextSize(15);
        control.setMinHeight(dp(52));
        control.setChecked(prefs.getBoolean(key,initial));
        control.setSwitchPadding(dp(10));
        // Use full-opacity tracks so the selected state stays clear on dark themes.
        android.graphics.drawable.StateListDrawable track = new android.graphics.drawable.StateListDrawable();
        for (boolean active : new boolean[]{true,false}) {
            GradientDrawable capsule = new GradientDrawable();
            capsule.setCornerRadius(dp(16));
            capsule.setColor(active ? 0xffff4842 : 0xff565660);
            capsule.setSize(dp(48),dp(28));
            track.addState(active ? new int[]{android.R.attr.state_checked} : new int[0],capsule);
        }
        GradientDrawable knob = new GradientDrawable();
        knob.setShape(GradientDrawable.OVAL);
        knob.setSize(dp(22),dp(22));
        knob.setColor(WHITE);
        control.setTrackDrawable(track);
        control.setSwitchMinWidth(dp(50));
        control.setThumbDrawable(new android.graphics.drawable.InsetDrawable(knob,dp(3)));
        control.setOnCheckedChangeListener((v,on) -> prefs.edit().putBoolean(key,on).apply());
        if (java.util.Arrays.asList("glass","progress","redTrack","search","typing","watched","timeIcon",
                "sound","haptic","timeline").contains(key)) {
            LinearLayout row = row();
            row.setMinimumHeight(dp(65));
            OttEffectIcon sample = new OttEffectIcon(this,key);
            sample.setOnClickListener(v -> control.performClick());
            sample.setFocusable(false);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(68),dp(47));
            size.rightMargin = dp(13);
            row.addView(sample,size);
            row.addView(control,new LinearLayout.LayoutParams(0,-2,1));
            list.addView(row);
        } else list.addView(control);
    }

    private void select(LinearLayout list,String title,String key,int initial,String... names) {
        int current = Math.max(0,Math.min(names.length-1,prefs.getInt(key,initial)));
        TextView item = button(title+"    ·    "+names[current],false,() -> {});
        item.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(names,prefs.getInt(key,initial),(d,i) -> {
                    prefs.edit().putInt(key,i).apply();
                    item.setText(title+"    ·    "+names[i]);
                    d.dismiss();
                }).show());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(6);
        list.addView(item,lp);
    }

    private void guide() {
        new AlertDialog.Builder(this).setTitle("Watch in My OTT")
                .setMessage("In the built-in player, side lighting appears automatically in landscape when there is space beside the video. Use Customize to adjust either side.\n\nIn standalone Euthopiar, open the Cast menu during playback. Under external players, choose System App Chooser, then My OTT. Confirm the source.\n\nRotate to landscape. Light appears in the left and right margins when the video is narrower than the screen. Adjust it in Customize.\n\nYou can also add a video directly from this device.")
                .setPositiveButton("Got it",null).show();
    }

    private void launch() {
        Intent intent = Euthopiar.launcher(getPackageManager());
        if (intent == null) { check(true); return; }
        try { startActivity(intent); }
        catch (RuntimeException e) { problem("Euthopiar is unavailable. Check its installation."); }
    }

    private void problem(String text) {
        new AlertDialog.Builder(this).setTitle("Euthopiar").setMessage(text)
                .setPositiveButton("Close",null).setNeutralButton("Official releases",(d,i) -> {
                    try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(Euthopiar.SITE))); }
                    catch (RuntimeException unavailable) { toast("No browser available"); }
                }).show();
    }

    private void lighting(LightingRelease requested) {
        if (busy) return;
        busy = true;
        status = requested == null ? "Checking Lighting…" : "Verifying Lighting update…";
        render();
        work.execute(() -> {
            try {
                if (requested == null) {
                    LightingRelease next = LightingRelease.check(getApplicationContext());
                    complete(() -> {
                        if (next == null) { toast("No newer Lighting release found"); return; }
                        new AlertDialog.Builder(this).setTitle("Update MeeTube Lighting to "+next.version+"?")
                                .setMessage("This downloads a signed build from harshsinghalh/meetube. It updates MeeTube, MeeTune and built-in My OTT together. Lighting releases may be prereleases.")
                                .setPositiveButton("Download",(d,i) -> lighting(next))
                                .setNegativeButton(android.R.string.cancel,null).show();
                    });
                } else {
                    File apk = requested.download(getApplicationContext());
                    complete(() -> {
                        try { Euthopiar.install(this,apk); }
                        catch (RuntimeException failure) { toast("Android package installer unavailable"); }
                    });
                }
            } catch (SecurityException failure) {
                complete(() -> toast("Blocked an incompatible or incorrectly signed Lighting update"));
            } catch (Exception failure) {
                complete(() -> toast("Lighting update unavailable. Try again later."));
            }
        });
    }

    private void check(boolean opening) {
        if (busy) return;
        if (Build.VERSION.SDK_INT < 26) { problem("Euthopiar requires Android 8 or newer. My videos still works here."); return; }
        if (installed != null && !verified) { problem("This installed copy uses a different signing certificate. My OTT has blocked launch and update."); return; }
        if (opening && verified) { problem("The Euthopiar launcher is disabled or unavailable."); return; }
        busy = true;
        status = "Checking GitHub…";
        render();
        work.execute(() -> {
            try {
                Euthopiar.Release release = Euthopiar.latest();
                complete(() -> {
                    if (installed != null && release.version.equals(installed.versionName)) {
                        toast("Euthopiar "+release.version+" is up to date");
                        return;
                    }
                    new AlertDialog.Builder(this).setTitle("Euthopiar "+release.version)
                            .setMessage("Download "+((release.bytes+999999)/1000000)+" MB from the official GitHub release? Android will ask before installing this separate app. MeeTube and MeeTune stay unchanged.")
                            .setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton("Download",(d,i) -> download(release)).show();
                });
            } catch (Exception e) { complete(() -> problem("Couldn’t check for a compatible release. Try again later.")); }
        });
    }

    private void download(Euthopiar.Release release) {
        if (busy) return;
        busy = true;
        status = "Downloading and checking signature…";
        render();
        work.execute(() -> {
            try {
                File apk = Euthopiar.download(getApplicationContext(),release);
                complete(() -> {
                    try { Euthopiar.install(this,apk); }
                    catch (RuntimeException blocked) { problem("Android’s package installer is unavailable."); }
                });
            } catch (SecurityException invalid) {
                complete(() -> problem("This package failed the signature, compatibility or newer version check. Installation was blocked."));
            } catch (Exception unavailable) { complete(() -> problem("The download failed. Check your connection and try again.")); }
        });
    }

    private void complete(Runnable result) {
        runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            busy = false;
            render();
            if (hasWindowFocus()) result.run();
            else pending = result;
        });
    }

    private Runnable pending;
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && pending != null) {
            Runnable result = pending;
            pending = null;
            result.run();
        }
    }

    private void toast(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
}
