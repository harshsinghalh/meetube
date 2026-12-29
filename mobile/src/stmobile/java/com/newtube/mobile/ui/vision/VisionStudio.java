package com.newtube.mobile.ui.vision;

import android.app.*;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.common.GlassSource;
import com.newtube.mobile.ui.common.GlassView;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import com.newtube.mobile.ui.hable.HableViews;
import androidx.core.view.WindowCompat;
import android.graphics.drawable.*;
import android.graphics.drawable.shapes.PathShape;
import com.newtube.mobile.ui.common.HighRefresh;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.transformer.*;
import androidx.media3.effect.Presentation;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Foreground SDR editor. The same compiled cube drives the comparison, export and player. */
public final class VisionStudio extends Activity {
    private static final int REF=10,TARGET=11,IMPORT=12,LOAD=13,LUT=20,PRESET=21,MEDIA=22;
    private static final String[] TABS={"Looks","Match","Adjust","Library","Export"};
    private HableViews ui;
    private GlassTheme theme;
    private SharedPreferences appearance;
    private boolean showingAppearance;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Look look=new Look();
    private ChromaMedia reference,target;
    private Bitmap chart;
    private Map<String,String> library=Collections.emptyMap();
    private int tab,strategy,codec,rate,resolution,generation;
    private FrameLayout root;
    private LinearLayout column, section;
    private HableViews.Choices tabs, modeBar;
    private HorizontalScrollView rail;
    private int contentWidth;
    private ScrollView scroll;
    private final TextView[] swatches = new TextView[Look.NAMES.length];
    private final int[][] palettes = new int[Look.NAMES.length][4];
    private int shownTab = -1;
    private final int[] offsets = new int[TABS.length+1];
    private TextView status,apply,stop;
    private Comparison preview;
    private final Runnable debounce=this::render;
    private Future<?> task;
    private boolean busy,loading=true,match,saving;
    private Transformer transformer;
    private File movie;
    private long started;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        HighRefresh.apply(this, true);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        root=new FrameLayout(this);
        appearance=getSharedPreferences("meevision_appearance",MODE_PRIVATE);
        style();
        root.setOnApplyWindowInsetsListener((v,i)->{
            int left=i.getSystemWindowInsetLeft(),right=i.getSystemWindowInsetRight();
            int top=i.getSystemWindowInsetTop(),bottom=i.getSystemWindowInsetBottom();
            if(Build.VERSION.SDK_INT>=28 && i.getDisplayCutout()!=null){
                DisplayCutout cutout=i.getDisplayCutout();
                left=Math.max(left,cutout.getSafeInsetLeft());right=Math.max(right,cutout.getSafeInsetRight());
                top=Math.max(top,cutout.getSafeInsetTop());bottom=Math.max(bottom,cutout.getSafeInsetBottom());
            }
            v.setPadding(left,top,right,bottom);
            return i;
        });
        setContentView(root);
        TextView label=ui.text("Opening MeeVision…",18,theme.ink);
        root.addView(label,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        worker.submit(()->{
            Look initial=GradeStore.read(this);
            Map<String,String> files=GradeStore.library(this);
            Bitmap ramps=calibration();
            // A small tonal strip for each profile sampled through the actual transform.
            Look seed = new Look();
            int[] samples={0xff142335,0xff377e8f,0xffc58c69,0xfff4dfbf};
            float[] scratch=new float[3];
            for(int i=0;i<palettes.length;i++){
                seed.apply(i);
                Cube cube=seed.compile(5,null,null);
                for(int k=0;k<samples.length;k++)palettes[i][k]=cube.pixel(samples[k],scratch);
            }
            main.post(()->{
                if(isDestroyed())return;
                loading=false;look=initial;library=files;chart=ramps;screen();render();
            });
        });
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(!loading){
            style();
            screen();
        }
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void style(){
        theme=new GlassTheme(appearance.getInt("surface",GlassTheme.AMOLED),
                appearance.getBoolean("solid",false)||Glass.isSolid(),
                appearance.getBoolean("motion",true),appearance.getInt("profile",1));
        ui=new HableViews(this,theme,appearance.getBoolean("systemFont",false));
        root.setBackgroundColor(theme.background);
        var system=WindowCompat.getInsetsController(getWindow(),root);
        system.setAppearanceLightStatusBars(theme.light);
        system.setAppearanceLightNavigationBars(theme.light);
    }
    private TextView chip(String label,boolean selected,Runnable action){
        TextView item=ui.button(label,()->{if(!busy)action.run();});
        item.setSelected(selected);
        return item;
    }
    private TextView title(String text,int size){
        TextView view=ui.text(text,size,theme.ink);
        view.setTypeface(ui.strong);
        view.setLetterSpacing(-.025f);
        if(Build.VERSION.SDK_INT>=28)view.setAccessibilityHeading(true);
        return view;
    }
    private void appearanceButton(LinearLayout header){
        TextView button=chip("",false,()->{
            showingAppearance=!showingAppearance;
            screen();
        });
        button.setContentDescription("Editor appearance");
        Path icon=new Path();
        icon.addCircle(12,12,8.5f,Path.Direction.CW);
        icon.addArc(3.5f,3.5f,20.5f,20.5f,90,180);
        icon.close();
        ShapeDrawable shape=new ShapeDrawable(new PathShape(icon,24,24));
        shape.setBounds(0,0,dp(22),dp(22));
        shape.getPaint().setStyle(Paint.Style.STROKE);
        shape.getPaint().setStrokeWidth(1.75f);
        shape.getPaint().setColor(theme.ink);
        button.setCompoundDrawablesRelative(shape,null,null,null);
        button.setPaddingRelative(dp(13),0,dp(13),0);
        header.addView(button);
    }
    private void screen(){
        if(shownTab>=0)offsets[shownTab]=scroll.getScrollY();
        shownTab=-1;
        Comparison old=preview;
        CharSequence last=status==null?null:status.getText();
        root.removeAllViews();
        Configuration cfg=getResources().getConfiguration();
        int width=cfg.screenWidthDp;
        boolean wide=!showingAppearance && width>=610 && (width>=880 || width>cfg.screenHeightDp);
        boolean compact=!wide && (cfg.screenHeightDp<560 || cfg.fontScale>1.35f);
        int gutter=width<335?12:16;
        int side=dp(Math.max(gutter,(width-(wide?1100:580))/2));
        contentWidth=(width-2*gutter-(wide?16:0))/(wide?2:1);

        // Both bars sample the same underlying page. Neither records itself.
        GlassSource source=new GlassSource(this);
        source.setBackground(theme.wallpaper());
        root.addView(source,new FrameLayout.LayoutParams(-1,-1));
        GlassView header=ui.floatingBar(source);
        LinearLayout head=ui.box(false);
        head.setPaddingRelative(dp(width<335?14:21),dp(6),dp(6),dp(6));
        ui.weight(head,title(showingAppearance?"Appearance":"MeeVision",width<335?19:23),0);
        if(!showingAppearance)appearanceButton(head);
        TextView done=chip(showingAppearance?"Back":"Done",false,()->{
            if(showingAppearance){showingAppearance=false;screen();}
            else finish();
        });
        LinearLayout.LayoutParams end=new LinearLayout.LayoutParams(-2,-2);
        end.setMarginStart(dp(6));head.addView(done,end);
        header.addView(head,new FrameLayout.LayoutParams(-1,-2));
        FrameLayout.LayoutParams top=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);
        top.setMargins(side,dp(10),side,0);root.addView(header,top);

        LinearLayout body=ui.box(!wide);
        body.setGravity(Gravity.TOP);
        body.setPadding(side,dp(82),side,0);
        source.addView(body,new FrameLayout.LayoutParams(-1,-1));
        header.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int pad=b-t+dp(22);
            if(body.getPaddingTop()!=pad)body.setPadding(side,pad,side,0);
        });
        LinearLayout left=wide?ui.box(true):body,right=wide?ui.box(true):body;
        if(wide){
            body.addView(left,new LinearLayout.LayoutParams(0,-1,1));
            LinearLayout.LayoutParams split=new LinearLayout.LayoutParams(0,-1,1);
            split.setMarginStart(dp(16));body.addView(right,split);
            left.setPadding(0,0,0,dp(88));
            left.setGravity(Gravity.TOP);
            right.setGravity(Gravity.TOP);
        }

        scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(true);
        scroll.setPadding(0,0,0,dp(showingAppearance || wide ? 18 : 88));
        LinearLayout scrolled=ui.box(true);
        scrolled.setGravity(Gravity.TOP);
        scroll.addView(scrolled);
        LinearLayout hero=ui.box(true);
        hero.setBackground(ui.pane(26,true));
        hero.setPadding(dp(7),dp(7),dp(7),dp(12));
        preview=new Comparison();
        preview.before=target==null?chart:target.preview;
        if(old!=null){preview.after=old.after;preview.divider=old.divider;preview.zoom=old.zoom;}
        int height=Math.min(248,Math.max(110,Math.min((width-gutter*2-14)/2,cfg.screenHeightDp/4)));
        hero.addView(preview,new LinearLayout.LayoutParams(-1,wide?0:dp(height),wide?1:0));
        status=ui.text("",13,theme.light?theme.ink:theme.secondary);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(dp(6),0,dp(6),0);status.setGravity(Gravity.CENTER);
        status.setMaxLines(2);status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        ui.add(hero,status,10);
        if(last==null)description();else status.setText(last);

        if(showingAppearance){
            tabs=null;rail=null;modeBar=null;
        }else{
            if(wide)left.addView(hero,new LinearLayout.LayoutParams(-1,0,1));
            else ui.add(compact?scrolled:left,hero,0);
            rail=new HorizontalScrollView(this);
            rail.setHorizontalScrollBarEnabled(false);
            rail.setFillViewport(true);
            tabs=ui.choices(TABS,()->{},i->{
                if(busy)return;
                tab=i;refresh();description();
            });
            if(contentWidth<320){
                for(int i=0;i<tabs.getChildCount();i++){
                    TextView item=(TextView)tabs.getChildAt(i);
                    item.setPaddingRelative(dp(1),dp(5),dp(1),dp(5));
                    item.setTextSize(12);
                }
            }
            rail.addView(tabs);
            ui.add(compact?scrolled:right,rail,wide?0:12);
        }
        column=ui.box(true);
        column.setGravity(Gravity.TOP);
        ui.add(scrolled,column,0);
        right.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=ui.box(false);
        actions.setPadding(dp(6),dp(6),dp(6),dp(6));
        stop=ui.button("Reset",()->{
            if(saving)return;
            if(busy)cancel();
            else{look=new Look();match=false;update();}
        });
        actions.addView(stop);
        apply=chip("Use in all players",true,this::use);
        apply.setTypeface(ui.strong);
        ui.weight(actions,apply,8);
        if(!showingAppearance){
            GlassView footer=ui.floatingBar(source);
            footer.addView(actions,new FrameLayout.LayoutParams(-1,-2));
            FrameLayout.LayoutParams bottom=new FrameLayout.LayoutParams(
                    wide ? dp(contentWidth) : -1, -2, Gravity.BOTTOM | Gravity.START);
            bottom.setMargins(side,0,side,dp(12));
            root.addView(footer,bottom);
            // Keep the actions under the preview. Match the measured pane so
            // display cutouts, split-screen resizing and RTL all stay aligned.
            if (wide) left.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if (r>l && bottom.width!=r-l) {
                    bottom.width=r-l;
                    footer.setLayoutParams(bottom);
                }
            });
            footer.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                int pad=b-t+dp(26);
                if(!wide && scroll.getPaddingBottom()!=pad)scroll.setPadding(0,0,0,pad);
                if(wide && left.getPaddingBottom()!=pad)left.setPadding(0,0,0,pad);
            });
        }
        refresh();
        lock(busy);
    }
    private void refresh(){
        int page=showingAppearance?TABS.length:tab;
        boolean changing=shownTab>=0 && shownTab!=page;
        if(shownTab>=0)offsets[shownTab]=scroll.getScrollY();
        shownTab=page;
        if(!showingAppearance){
            tabs.select(tab);
            View selected=tabs.getChildAt(tab);
            selected.post(()->{
                if(selected.isAttachedToWindow() && selected.isSelected()){
                    int to=selected.getLeft()-(rail.getWidth()-selected.getWidth())/2;
                    if(changing&&theme.animate)rail.smoothScrollTo(to,0);
                    else rail.scrollTo(to,0);
                }
            });
        }
        Arrays.fill(swatches,null);
        column.removeAllViews();
        section=column;
        if(showingAppearance)appearanceControls();else controls();
        if(changing && theme.animate){
            column.animate().cancel();
            column.setAlpha(.55f);column.setTranslationY(dp(6));
            column.animate().alpha(1).translationY(0).setDuration(theme.popMs/2)
                    .setInterpolator(theme.bounce).start();
        }
        // Clamp only once the new controls have their real measured height.
        int y=offsets[page];
        scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View view,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                view.removeOnLayoutChangeListener(this);
                if(view==scroll && page==shownTab)view.scrollTo(0,y);
            }
        });
    }
    private void changeStyle(SharedPreferences.Editor change){
        change.apply();style();screen();
    }
    private void appearanceControls(){
        heading("Editor theme");
        choices(new String[]{"Midnight","Sky","AMOLED"},appearance.getInt("surface",GlassTheme.AMOLED),
                i->changeStyle(appearance.edit().putInt("surface",i)));
        option("Reduce transparency",appearance.getBoolean("solid",false),
                on->changeStyle(appearance.edit().putBoolean("solid",on)));
        option("Use system font",appearance.getBoolean("systemFont",false),
                on->changeStyle(appearance.edit().putBoolean("systemFont",on)));
        heading("Motion");
        boolean motion=appearance.getBoolean("motion",true);
        option("Animate controls",motion,on->changeStyle(appearance.edit().putBoolean("motion",on)));
        if(motion)choices(new String[]{"Calm","Normal","Bouncy","Jelly"},appearance.getInt("profile",1),
                i->changeStyle(appearance.edit().putInt("profile",i)));
        note("These settings change the editor only. Your grade stays the same.");
    }
    private void note(String text){
        TextView label=ui.text(text,14,theme.secondary);
        label.setLineSpacing(dp(3),1);
        ui.add(section,label,10);
    }
    private void heading(String text){
        TextView label=title(text,19);
        label.setPaddingRelative(dp(6),0,dp(6),0);
        ui.add(column,label,20);
        section=ui.box(true);
        section.setBackground(ui.pane(24,false));
        section.setPadding(dp(14),dp(6),dp(14),dp(15));
        ui.add(column,section,10);
    }
    private void action(String name,Runnable on){
        TextView item=chip(name,false,on);
        item.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        item.setMinHeight(dp(54));
        item.setPaddingRelative(dp(16),dp(10),dp(16),dp(10));
        item.setCompoundDrawablePadding(dp(10));
        Path path=new Path();
        path.moveTo(9,6);path.lineTo(15,12);path.lineTo(9,18);
        ShapeDrawable arrow=new ShapeDrawable(new PathShape(path,24,24));
        arrow.setBounds(0,0,dp(20),dp(20));arrow.setAutoMirrored(true);
        Paint p=arrow.getPaint();p.setColor(theme.secondary);p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.75f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        item.setCompoundDrawablesRelative(null,null,arrow,null);
        ui.add(column,item,10);
    }
    private void choices(String[] names,int current,java.util.function.IntConsumer select){
        HableViews.Choices row=ui.choices(names,()->{},index->{
            if(busy)return;
            select.accept(index);
            if(!showingAppearance){description();later();}
        });
        if(current>=0)row.select(current);
        ui.add(section,row,9);
    }
    private void option(String name,boolean value,java.util.function.Consumer<Boolean> setter){
        Switch option=ui.switchControl(name,value,setter);
        ui.add(section,option,0);
    }
    private void toggle(String name,boolean value,java.util.function.Consumer<Boolean> setter){
        option(name,value,on->{if(!busy){setter.accept(on);later();}});
    }
    private void slider(String title,int min,int value,java.util.function.IntConsumer set){
        LinearLayout row=ui.box(false);
        TextView label=ui.text(title,15,theme.ink);
        ui.weight(row,label,0);
        TextView amount=ui.text(Integer.toString(value),14,theme.light?theme.ink:theme.accent);
        amount.setTypeface(Typeface.MONOSPACE);
        amount.setFontFeatureSettings("tnum");
        row.addView(amount);
        ui.add(section,row,12);
        GradeSlider bar=new GradeSlider(this,theme,min);
        bar.setProgress(value-min);bar.setContentDescription(title);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int x,boolean user){
                if(!user||busy)return;
                set.accept(min+x);
                s.invalidate();
                amount.setText(Integer.toString(min+x));later();
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        section.addView(bar,new LinearLayout.LayoutParams(-1,dp(48)));
    }
    private void controls(){
        if(tab==0){
            modeBar=ui.choices(new String[]{"Original","Manual","Adaptive"},()->{},mode->{
                if(busy)return;
                boolean adaptive=look.enabled&&look.adaptive;
                look.enabled=mode!=0;look.adaptive=mode==2;match=false;
                if(mode==1&&look.profile==0&&look.lut.isEmpty())look.apply(1);
                if(adaptive!=look.adaptive)update();else selectLook();
            });
            ui.add(column,modeBar,12);
            if(look.adaptive&&look.enabled){
                heading("Adaptive");
                note("The grade follows each scene’s light and color. Uncertain frames stay close to the original.");
            }else profiles();
            highlightLook();
            quality();
            heading("Playback");
            toggle("Compare in players",look.split,x->look.split=x);
            note("Playback shows the original on the left. Exports use the full image.");
            note(Vision.diagnostics());
        }else if(tab==1){
            action(reference==null?"Choose reference":reference.name+" · Replace reference",()->pick(REF));
            action(target==null?"Choose target":target.name+" · Replace target",()->pick(TARGET));
            heading("Reference match");
            if(reference!=null)note("Reference  ·  "+info(reference));
            if(target!=null)note("Target  ·  "+info(target));
            if(reference!=null&&target!=null){
                choices(new String[]{"Full look","Tone","Color","Balance"},match?strategy:-1,i->{
                    strategy=i;match=true;look=new Look();look.enabled=true;refresh();
                });
                if(match){
                    note("Match confidence "+Math.round(100*new Scene.Match(reference.scene,target.scene,strategy).confidence)+"% · estimated from tonal range and clipping");
                    slider("Match strength",0,look.strength,x->look.strength=x);
                    action("Save match to LUT library",()->bake(false));
                }else note("Choose what to match before saving.");
            }else note("Choose an SDR image or video for each side. Drag across the preview to compare. Double-tap to zoom.");
        }else if(tab==2){
            if(look.adaptive)action("Switch to manual adjustments",()->{look.adaptive=false;look.enabled=true;update();});
            else{
                quality();
                adjustments("Light",9,10,0,6,7,3,11,12,25);
                adjustments("Color",1,14,2,5,13,8);
                adjustments("Channels",15,16,17,18,19,20);
                adjustments("Color grading",22,23,24);
                adjustments("Detail",4,21);
            }
        }else if(tab==3){
            action("Import a 3D .cube",()->pick(IMPORT));
            action("Import preset JSON",()->pick(LOAD));
            heading("Shared looks");
            if(library.isEmpty())note("Imported LUTs and saved matches appear here. Use in all players applies the shared choice.");
            for(Map.Entry<String,String> e:library.entrySet()){
                LinearLayout row=ui.box(contentWidth<330||getResources().getConfiguration().fontScale>1.3f);
                TextView item=chip(e.getValue(),look.enabled&&look.lut.equals(e.getKey()),()->{
                    look=new Look();look.lut=e.getKey();look.enabled=true;look.strength=100;match=false;update();
                });
                TextView remove=chip("Remove",false,()->new AlertDialog.Builder(this).setTitle("Remove this LUT?")
                    .setMessage(e.getValue()).setNegativeButton("Cancel",null)
                    .setPositiveButton("Remove",(d,which)->remove(e.getKey())).show());
                remove.setContentDescription("Remove "+e.getValue());
                if(row.getOrientation()==LinearLayout.HORIZONTAL){
                    ui.weight(row,item,0);row.addView(remove);
                }else{
                    ui.add(row,item,0);ui.add(row,remove,4);
                }
                ui.add(section,row,10);
            }
            note("Use SDR .cube files with 2–65 samples per axis. Log-camera LUTs can give incorrect results on display-ready video.");
        }else{
            if(look.adaptive){
                heading("Export");
                note("Adaptive playback changes with each scene. Choose a fixed look to export.");
                action("Choose a look",()->{tab=0;refresh();});
                return;
            }
            action("Export 3D LUT",()->destination(LUT,"text/plain","MeeVision.cube"));
            if(look.lut.isEmpty()&&!match)action("Share preset JSON",()->destination(PRESET,"application/json","MeeVision.json"));
            action(target==null?"Choose target":target.name+" · Replace target",()->pick(TARGET));
            heading("Export details");
            note("A LUT saves color adjustments. Detail and sharpening need neighboring pixels and only apply to media exports.");
            if(target!=null){
                if(target.video){
                    heading("Video · SDR MP4");
                    choices(new String[]{"H.264","HEVC"},codec,i->codec=i);
                    choices(new String[]{"Source","720p","1080p"},resolution,i->resolution=i);
                    choices(new String[]{"Auto","4 Mbps","8 Mbps","16 Mbps"},rate,i->rate=i);
                    note("One stable grade for the whole clip. Keep source timing and audio where supported. Stay here until export finishes.");
                }else note("Full-resolution sRGB PNG. Location and camera metadata are omitted.");
                action(target.video?"Export video":"Export photo",()->destination(MEDIA,target.video?"video/mp4":"image/png",
                    target.video?"MeeVision.mp4":"MeeVision.png"));
            }
        }
    }
    private void selectLook(){
        highlightLook();
        description();
        later();
    }
    private void highlightLook(){
        int mode=!look.enabled?0:look.adaptive?2:1;
        modeBar.select(mode);
        for(int i=0;i<swatches.length;i++){
            if(swatches[i]!=null)swatches[i].setSelected(mode==1&&look.profile==i&&look.lut.isEmpty()&&!match);
        }
    }
    private void profiles(){
        TextView label=title("Profiles",19);
        label.setPaddingRelative(dp(6),0,dp(6),0);
        ui.add(column,label,20);
        int count=Math.max(1,Math.min(4,(int)(contentWidth/(145*getResources().getConfiguration().fontScale))));
        LinearLayout row=null;
        for(int i=1;i<swatches.length;i++){
            int col=(i-1)%count;
            if(col==0){
                row=ui.box(false);row.setWeightSum(count);
                ui.add(column,row,8);
            }
            int id=i;
            TextView tile=chip(Look.NAMES[i],false,()->{look.apply(id);match=false;selectLook();});
            tile.setTextSize(13);tile.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            tile.setPaddingRelative(dp(10),dp(9),dp(9),dp(9));
            tile.setMinHeight(dp(58));
            tile.setCompoundDrawablesRelative(new ProfileSample(dp(36),palettes[i]),null,null,null);
            tile.setCompoundDrawablePadding(dp(9));
            swatches[i]=tile;
            LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(0,-1,1);
            if(col>0)bounds.setMarginStart(dp(8));
            row.addView(tile,bounds);
        }
    }
    /** The exact same four test colors passed through each profile. The
     * silhouettes keep shadow, skin, highlight and midtone differences legible. */
    private static final class ProfileSample extends Drawable {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path outline=new Path(), hills=new Path(), ridge=new Path();
        private final int[] colors;
        private final LinearGradient sky;
        ProfileSample(int side,int[] colors){
            this.colors=colors;
            setBounds(0,0,side,side);
            sky=new LinearGradient(0,0,0,side*.8f,colors[1],colors[3],Shader.TileMode.CLAMP);
            outline.addRoundRect(new RectF(0,0,side,side),side*.29f,side*.29f,Path.Direction.CW);
            hills.moveTo(0,side*.44f);
            hills.cubicTo(side*.38f,side*.46f,side*.56f,side*.85f,side,side*.6f);
            hills.lineTo(side,side);hills.lineTo(0,side);hills.close();
            ridge.moveTo(0,side*.85f);
            ridge.cubicTo(side*.32f,side*.9f,side*.7f,side*.52f,side,side*.5f);
            ridge.lineTo(side,side);ridge.lineTo(0,side);ridge.close();
        }
        @Override public void draw(Canvas c){
            int save=c.save();
            c.translate(getBounds().left,getBounds().top);
            int size=getBounds().width();
            c.clipPath(outline);
            paint.setShader(sky);c.drawPath(outline,paint);
            paint.setShader(null);paint.setColor(colors[3]);
            c.drawCircle(size*.65f,size*.34f,size*.13f,paint);
            paint.setColor(colors[2]);c.drawPath(hills,paint);
            paint.setColor(colors[0]);c.drawPath(ridge,paint);
            c.restoreToCount(save);
        }
        @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
        @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    private void adjustments(String name,int... ids){
        heading(name);
        for(int id:ids)slider(Look.KNOBS[id],-100,look.v[id],x->{look.v[id]=x;look.enabled=true;});
    }
    private void quality(){
        heading("Intensity and quality");
        slider("Strength",0,look.strength,x->look.strength=x);
        choices(new String[]{"Eco 17³","Balanced 33³","Ultra 65³"},look.quality,i->look.quality=i);
        heading("Safeguards");
        toggle("Protect skin tones",look.skin,x->look.skin=x);
        toggle("Respect strong source colors in Adaptive",look.creator,x->look.creator=x);
        toggle("Reduce effects for heat and battery",look.battery,x->look.battery=x);
    }
    private String info(ChromaMedia a){return a.width+" × "+a.height+(a.video?" · "+a.frames+" sampled frames · "+a.cuts+" possible cuts":" · sRGB proxy");}
    private void update(){refresh();description();later();}
    private void say(String text){status.setText(text);}
    private void description(){
        String name=!look.enabled?"Original":look.adaptive?"Adaptive":match?"Reference match":
            !look.lut.isEmpty()?library.getOrDefault(look.lut,"Custom"):Look.NAMES[look.profile];
        say(name+"  ·  "+(target==null?"Test chart":target.name)+"  ·  Drag to compare");
    }
    private void lock(boolean b){
        boolean changed=busy!=b;
        busy=b;
        stop.setText(saving?"Saving…":b?"Cancel":"Reset");
        stop.setEnabled(!saving);apply.setEnabled(!b);apply.setAlpha(b?.4f:1f);
        if(changed||busy){
            if(!showingAppearance)enabled(tabs,!busy);
            enabled(column,!busy);
        }
    }
    private void enabled(View view,boolean value){
        view.setEnabled(value);
        if(view instanceof ViewGroup group){
            for(int i=0;i<group.getChildCount();i++)enabled(group.getChildAt(i),value);
        }
    }
    private void later(){main.removeCallbacks(debounce);generation++;if(task!=null)task.cancel(true);main.postDelayed(debounce,115);}
    private Cube compile(Look v)throws IOException{
        return v.compile(new int[]{17,33,65}[v.quality],GradeStore.load(this,v.lut),match&&target!=null&&reference!=null?
            new Scene.Match(reference.scene,target.scene,strategy):null);
    }
    private void render(){
        if(busy||isDestroyed())return;
        int seq=++generation;
        Look v=look.copy();
        Bitmap src=target==null?chart:target.preview;
        preview.before=src;preview.invalidate();
        task=worker.submit(()->{
            try{
                Look render=v;
                if(v.enabled&&v.adaptive)render=new Scene.Adaptive().choose(ChromaMedia.stats(src),v,0);
                Bitmap result=ChromaMedia.grade(src,compile(render),render.spatial());
                main.post(()->{
                    if(seq!=generation||isDestroyed()){result.recycle();return;}
                    Bitmap old=preview.after;preview.after=result;preview.invalidate();
                    if(old!=null&&!old.isRecycled())old.recycle();
                    description();
                });
            }catch(Exception|OutOfMemoryError e){failure(seq,e);}
        });
    }
    private void use(){
        if(match&&look.enabled){bake(true);return;}
        saving=true;
        begin("Saving shared look…");
        Vision.save(this,look,()->{
            if(!isDestroyed()){Vision.toast(this,"Saved for all three players");finish();}
        },()->{
            if(!isDestroyed()){saving=false;lock(false);say("Couldn’t save. Check storage or choose another LUT.");}
        });
    }
    private int begin(String msg){
        main.removeCallbacks(debounce);if(task!=null)task.cancel(true);
        started=SystemClock.elapsedRealtime();say(msg);lock(true);return ++generation;
    }
    private void failure(int seq,Throwable error){
        main.post(()->{
            if(seq!=generation||isDestroyed())return;
            lock(false);
            String text=error.getMessage();
            say(error instanceof OutOfMemoryError?"Memory limit reached. Choose a smaller source.":
                error instanceof IOException||error instanceof IllegalArgumentException?
                text!=null&&!text.contains("://")?text:"Unsupported or invalid data":"Couldn’t process this file. Check access and format.");
        });
    }
    private void bake(boolean save){
        int seq=begin("Saving the match…");Look v=look.copy();
        task=worker.submit(()->{
            try{
                String id=GradeStore.add(this,compile(v),"Match · "+reference.name);
                Map<String,String> files=GradeStore.library(this);
                main.post(()->{
                    if(seq!=generation||isDestroyed())return;
                    library=files;match=false;look=new Look();look.enabled=true;look.lut=id;look.strength=100;
                    look.split=v.split;look.quality=v.quality;look.v[4]=Math.round(v.v[4]*v.strength/100f);look.v[21]=Math.round(v.v[21]*v.strength/100f);
                    lock(false);if(save)use();else{tab=3;update();}
                });
            }catch(Exception|OutOfMemoryError e){failure(seq,e);}
        });
    }
    private void remove(String key){
        int seq=begin("Updating library…");
        task=worker.submit(()->{
            try{
                GradeStore.remove(this,key);
                Map<String,String> files=GradeStore.library(this);
                main.post(()->{if(seq==generation&&!isDestroyed()){
                    library=files;if(key.equals(look.lut))look=new Look();lock(false);update();
                }});
            }catch(Exception e){failure(seq,e);}
        });
    }
    private void pick(int type){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        if(type==TARGET||type==REF)i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"});
        startActivityForResult(i,type);
    }
    private void destination(int kind,String mime,String name){
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(mime).putExtra(Intent.EXTRA_TITLE,name),kind);
    }
    @Override protected void onActivityResult(int id,int result,Intent data){
        super.onActivityResult(id,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||loading||busy)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){say("Choose a document from the system picker.");return;}
        if(id>=LUT){export(id,uri);return;}
        int seq=begin("Reading local media…");
        task=worker.submit(()->{
            try{
                if(id==TARGET||id==REF){
                    ChromaMedia asset=ChromaMedia.open(this,uri);
                    main.post(()->{
                        if(seq!=generation||isDestroyed()){asset.preview.recycle();return;}
                        ChromaMedia old=id==REF?reference:target;
                        if(id==REF)reference=asset;else target=asset;
                        preview.before=target==null?chart:target.preview;
                        if(old!=null)old.preview.recycle();
                        if(tab==1&&reference!=null&&target!=null){match=true;look=new Look();look.enabled=true;}
                        lock(false);update();
                    });
                }else{
                    Look next;
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(id==IMPORT){
                            next=new Look();next.enabled=true;next.strength=100;
                            next.lut=GradeStore.add(this,Cube.read(in),ChromaMedia.name(this,uri));
                        }else next=GradeStore.preset(in);
                    }
                    Map<String,String> files=GradeStore.library(this);
                    main.post(()->{if(seq==generation&&!isDestroyed()){match=false;look=next;library=files;lock(false);update();}});
                }
            }catch(Exception|OutOfMemoryError e){failure(seq,e);}
        });
    }
    private void export(int id,Uri uri){
        if(target!=null&&uri.equals(target.uri)||reference!=null&&uri.equals(reference.uri)){
            say("Choose a new destination.");return;
        }
        int seq=begin("Preparing export…");
        Look snapshot=look.copy();
        task=worker.submit(()->{
            File f=null;
            try{
                Cube table=id==PRESET?null:compile(snapshot);
                if(id==MEDIA&&target.video){
                    if(getCacheDir().getUsableSpace()<64L*1024*1024)throw new IOException("Not enough local space");
                    VisionEffect effect=new VisionEffect(true);
                    effect.current=new VisionEffect.Frame(table,snapshot.spatial());
                    main.post(()->{if(seq==generation&&!isDestroyed())video(seq,uri,effect);});return;
                }
                f=File.createTempFile("grade-",".partial",getCacheDir());
                String note;
                try(OutputStream out=new BufferedOutputStream(new FileOutputStream(f))){
                    if(id==LUT){table.write(out);note=table.n+"³ · SDR .cube";}
                    else if(id==PRESET){GradeStore.preset(snapshot,out);note="MeeVision preset";}
                    else{
                        Bitmap b=ChromaMedia.photo(this,target.uri,true,new int[2]);
                        try{
                            Bitmap output=ChromaMedia.grade(b,table,snapshot.spatial());
                            try{
                                if(!output.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG encoding failed");
                                note=output.getWidth()+" × "+output.getHeight()+" · sRGB PNG";
                            }finally{output.recycle();}
                        }finally{b.recycle();}
                    }
                }
                if(id==LUT)try(InputStream in=new FileInputStream(f)){Cube.read(in);}
                if(id==MEDIA){
                    BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(f.getAbsolutePath(),opts);
                    ChromaMedia.check(opts.outWidth,opts.outHeight,16000000);
                }
                copy(seq,f,uri,note);
            }catch(Exception|OutOfMemoryError e){failure(seq,e);}
            finally{if(f!=null)f.delete();}
        });
    }
    private void copy(int seq,File f,Uri out,String label)throws IOException{
        Cube.cancel();
        if(f.length()<1)throw new IOException("Empty export");
        long written=0;
        try(InputStream in=new FileInputStream(f);OutputStream target=getContentResolver().openOutputStream(out,"wt")){
            if(target==null)throw new IOException("Choose a writable folder");
            byte[] buf=new byte[65536];int n;
            while((n=in.read(buf))!=-1){Cube.cancel();target.write(buf,0,n);written+=n;}
            target.flush();
        }catch(IOException|RuntimeException e){
            // The picker created a new destination. Do not leave a partially encoded file.
            try(OutputStream empty=getContentResolver().openOutputStream(out,"wt")){if(empty!=null)empty.flush();}
            catch(Exception ignored){}
            throw e;
        }
        if(written!=f.length())throw new IOException("Incomplete copy");
        try(android.os.ParcelFileDescriptor check=getContentResolver().openFileDescriptor(out,"r")){
            if(check!=null&&check.getStatSize()>=0&&check.getStatSize()!=written)throw new IOException("Destination size mismatch");
        }
        main.post(()->{if(seq==generation&&!isDestroyed()){lock(false);say("Saved · "+label+" · "+(SystemClock.elapsedRealtime()-started)+" ms");}});
    }
    private void video(int seq,Uri uri,VisionEffect effect){
        try{
            movie=File.createTempFile("vision-",".mp4",getCacheDir());
            File temp=movie;
            ArrayList<Effect> effects=new ArrayList<>();effects.add(effect);
            if(resolution>0){
                int height=resolution==1?720:1080;
                if(target.height>height)effects.add(Presentation.createForHeight(height));
            }
            EditedMediaItem edited=new EditedMediaItem.Builder(MediaItem.fromUri(target.uri))
                    .setEffects(new Effects(Collections.emptyList(),effects)).build();
            Transformer.Builder options=new Transformer.Builder(this).setVideoMimeType(codec==0?MimeTypes.VIDEO_H264:MimeTypes.VIDEO_H265);
            if(rate>0)options.setEncoderFactory(new DefaultEncoderFactory.Builder(this).setRequestedVideoEncoderSettings(
                new VideoEncoderSettings.Builder().setBitrate(new int[]{0,4000000,8000000,16000000}[rate]).build()).build());
            transformer=options.addListener(new Transformer.Listener(){
                @Override public void onError(Composition c,ExportResult r,ExportException e){
                    temp.delete();
                    if(seq!=generation)return;
                    movie=null;transformer=null;
                    failure(seq,new IOException("Video export stopped · "+e.getErrorCodeName()));
                }
                @Override public void onCompleted(Composition composition,ExportResult result){
                    if(seq!=generation){temp.delete();return;}
                    transformer=null;movie=null;say("Checking video and audio…");
                    task=worker.submit(()->{
                        try{
                            String details=ChromaMedia.verifyVideo(temp,target.audio,target.duration);
                            if(effect.failed||result.videoFrameCount<1)throw new IOException("No graded video frames");
                            copy(seq,temp,uri,"MP4 · SDR · "+details);
                        }catch(Exception|OutOfMemoryError e){failure(seq,e);}
                        finally{temp.delete();}
                    });
                }
            }).build();
            transformer.start(edited,temp.getAbsolutePath());
            ProgressHolder progress=new ProgressHolder();
            main.post(new Runnable(){
                public void run(){
                    if(seq!=generation||transformer==null||isDestroyed())return;
                    if(transformer.getProgress(progress)==Transformer.PROGRESS_STATE_AVAILABLE)say("Encoding video · "+progress.progress+"%");
                    else say("Encoding video…");
                    main.postDelayed(this,500);
                }
            });
        }catch(Exception e){
            if(movie!=null)movie.delete();movie=null;transformer=null;failure(seq,e);
        }
    }
    private void cancel(){
        generation++;main.removeCallbacksAndMessages(null);
        if(task!=null)task.cancel(true);
        if(transformer!=null){transformer.cancel();transformer=null;}
        if(movie!=null){movie.delete();movie=null;}
        if(!loading){lock(false);say("Cancelled");}
    }
    @Override protected void onDestroy(){
        cancel();worker.shutdownNow();super.onDestroy();
    }
    @Override public void onBackPressed(){
        if(saving)return;
        if(busy)cancel();
        else if(showingAppearance){showingAppearance=false;screen();}
        else super.onBackPressed();
    }
    private static Bitmap calibration(){
        int w=768,h=384;int[] rgb=new int[w*h];
        int[] samples={0xff351e18,0xff69402e,0xffa65e40,0xffca8a62,0xffebbc9a,0xfff5d6ba,
            0xffa3c383,0xff18503f,0xff284d87,0xff63c8d7,0xffe65945,0xffd79b3e};
        float[] hsv=new float[3];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            float u=x/(w-1f),v=y/(float)h;
            hsv[0]=u*360;hsv[1]=.55f+(v-.22f)*.76f;hsv[2]=1-(v-.22f)*1.18f;
            rgb[y*w+x]=v<.22f?Color.rgb(u,u,u):v>.76f?samples[x/64]:
                Color.HSVToColor(hsv);
        }
        return Bitmap.createBitmap(rgb,w,h,Bitmap.Config.ARGB_8888);
    }
    private final class Comparison extends View {
        Bitmap before,after;
        float divider=.5f,zoom=1;
        final Paint p=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);

        final RectF dst=new RectF();
        final GestureDetector taps;
        Comparison(){
            super(VisionStudio.this);
            setOutlineProvider(new ViewOutlineProvider(){
                @Override public void getOutline(View view,Outline outline){
                    outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(21));
                }
            });
            setClipToOutline(true);
            setContentDescription("Original on left, grade on right. Drag to compare. Double tap for zoom.");
            setFocusable(true);setClickable(true);setOnClickListener(v->{divider=divider<.5f?1:0;invalidate();});
            taps=new GestureDetector(getContext(),new GestureDetector.SimpleOnGestureListener(){
                @Override public boolean onDown(MotionEvent e){return true;}
                @Override public boolean onDoubleTap(MotionEvent e){zoom=zoom==1?1.65f:1;invalidate();return true;}
            });
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            taps.onTouchEvent(e);
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN||e.getActionMasked()==MotionEvent.ACTION_MOVE){
                float next=Cube.clamp(e.getX()/Math.max(1,getWidth()));
                if (next!=divider) { divider=next; invalidate(); }
            }
            return true;
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();float x=w*divider;
            float handle=Math.min(w*.5f,dp(15)),cx=Math.max(handle,Math.min(w-handle,x)),cy=h*.5f;
            int start=c.save();c.drawColor(0xff03050a);
            if(before!=null&&!before.isRecycled()){
                float scale=zoom*Math.min(w/(float)before.getWidth(),h/(float)before.getHeight());
                float dx=before.getWidth()*scale/2,dy=before.getHeight()*scale/2;
                dst.set(w/2f-dx,h/2f-dy,w/2f+dx,h/2f+dy);
                boolean ready=after!=null&&!after.isRecycled()&&after.getWidth()==before.getWidth()&&after.getHeight()==before.getHeight();
                int left=c.save();
                if(ready)c.clipRect(0,0,x,h);
                c.drawBitmap(before,null,dst,p);
                c.restoreToCount(left);
                if(ready){
                    int clip=c.save();c.clipRect(x,0,w,h);c.drawBitmap(after,null,dst,p);c.restoreToCount(clip);
                }
                p.setColor(0x60000000);p.setStrokeWidth(dp(3));c.drawLine(x,0,x,h,p);
                p.setColor(Color.WHITE);p.setStrokeWidth(dp(1));c.drawLine(x,0,x,h,p);
                p.setColor(0x55000000);c.drawCircle(cx,cy+dp(1),dp(14),p);
                p.setColor(0xfaffffff);c.drawCircle(cx,cy,dp(13),p);
                p.setColor(0xff171623);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp(2));
                for(int sign=-1;sign<=1;sign+=2){
                    c.drawLine(cx+sign*dp(3),cy-dp(3),cx+sign*dp(6),cy,p);
                    c.drawLine(cx+sign*dp(3),cy+dp(3),cx+sign*dp(6),cy,p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
            }
            c.restoreToCount(start);
        }
    }
}
