package com.newtube.mobile.ui.vision;

import android.app.*;
import com.newtube.mobile.ui.common.LensSurface;
import com.newtube.mobile.ui.common.HighRefresh;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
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
    private static final int INK=0xfff7f7ff,MUTED=0xffafb5c6,SELECT=0xffbff6e4;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Look look=new Look();
    private ChromaMedia reference,target;
    private Bitmap chart;
    private Map<String,String> library=Collections.emptyMap();
    private int tab,strategy,codec,rate,resolution,generation;
    private FrameLayout root;
    private LinearLayout column, tabs, modeBar;
    private ScrollView scroll;
    private final TextView[] swatches = new TextView[Look.NAMES.length];
    private final int[][] palettes = new int[Look.NAMES.length][4];
    private int shownTab = -1;
    private final int[] offsets = new int[5];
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
        getWindow().setStatusBarColor(0xff101319);
        getWindow().setNavigationBarColor(0xff090a0d);
        root=new FrameLayout(this);root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xff141922,0xff08090d,0xff101319}));
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(root);
        TextView label=text("Opening MeeVision…",18,INK);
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
            String last=status.getText().toString();screen();say(last);if(!busy)render();
        }
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout line(boolean vertical){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        if(!vertical)l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private TextView text(String title,int size,int color){
        TextView v=new TextView(this);v.setText(title);v.setTextSize(size);v.setTextColor(color);
        v.setPadding(dp(4),dp(6),dp(4),dp(6));return v;
    }
    private void add(LinearLayout l,View v,int width,int height,float weight){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width,height,weight);
        lp.setMargins(dp(3),dp(3),dp(3),dp(3));l.addView(v,lp);
    }
    private TextView chip(String label,boolean selected,Runnable action){
        Button b=new Button(this,null,android.R.attr.borderlessButtonStyle);
        b.setStateListAnimator(null);
        b.setAllCaps(false);b.setText(label);b.setTextSize(14);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinimumWidth(dp(48));b.setMinWidth(dp(48));
        b.setGravity(Gravity.CENTER);b.setPadding(dp(13),dp(6),dp(13),dp(6));
        LensSurface.control(b,25,false);
        b.setSelected(selected);
        b.setOnClickListener(v->{if(!busy)action.run();});
        return b;
    }
    private void screen(){
        Bitmap prior=preview==null?null:preview.after;
        root.removeAllViews();
        boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout body=line(!wide);
        body.setPadding(dp(11),dp(4),dp(11),dp(4));root.addView(body);
        LinearLayout left=wide?line(true):body,right=wide?line(true):body;
        if(wide){add(body,left,0,-1,1);add(body,right,0,-1,1.04f);}
        LinearLayout head=line(false);add(left,head,-1,-2,0);
        TextView title=text("MeeVision",24,INK);title.setTypeface(Typeface.DEFAULT_BOLD);title.setLetterSpacing(-.035f);
        add(head,title,0,-2,1);
        add(head,chip("Done",false,this::finish),-2,-2,0);
        preview=new Comparison();preview.before=target==null?chart:target.preview;preview.after=prior;
        add(left,preview,-1,wide?0:dp(Math.min(210,Math.max(102,getResources().getConfiguration().screenHeightDp/4))),wide?1:0);
        status=text("",13,MUTED);status.setMaxLines(3);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(left,status,-1,-2,0);
        tabs=rail(right);
        String[] names={"Looks","Match","Adjust","Library","Export"};
        tabs.setBackground(LensSurface.panel(tabs,28));
        for(int i=0;i<names.length;i++){
            int index=i;
            TextView item=chip(names[i],i==tab,()->{
                if(tab!=index){tab=index;refresh();description();}
            });
            LensSurface.control(item,24,true);
            item.setPadding(dp(8),dp(5),dp(8),dp(5));
            add(tabs,item,-2,-2,0);
        }
        ScrollView sc=scroll=new ScrollView(this);column=line(true);sc.addView(column);
        shownTab=-1;
        add(right,sc,-1,0,1);
        LinearLayout bottom=line(false);add(right,bottom,-1,-2,0);
        stop=chip("Reset",false,()->{});stop.setOnClickListener(v->{
            if(saving)return;
            if(busy)cancel();
            else{look=new Look();match=false;update();}
        });
        add(bottom,stop,-2,-2,0);
        apply=chip("Use in all players",true,this::use);
        add(bottom,apply,0,-2,1);
        lock(busy);
        refresh();
        description();
    }
    private void refresh(){
        if(shownTab>=0)offsets[shownTab]=scroll.getScrollY();
        shownTab=tab;
        for(int i=0;i<tabs.getChildCount();i++)tabs.getChildAt(i).setSelected(i==tab);
        View selected=tabs.getChildAt(tab);
        selected.post(()->{
            if(selected.isAttachedToWindow()&&selected.isSelected()){
                HorizontalScrollView row=(HorizontalScrollView)tabs.getParent();
                row.scrollTo(selected.getLeft()-(row.getWidth()-selected.getWidth())/2,0);
            }
        });
        Arrays.fill(swatches,null);
        column.removeAllViews();
        controls();
        // A laid-out ScrollView otherwise clamps to the previous page's range.
        int y=offsets[tab];
        scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View view,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                view.removeOnLayoutChangeListener(this);
                view.scrollTo(0,y);
            }
        });
    }
    private LinearLayout rail(LinearLayout box){
        HorizontalScrollView row=new HorizontalScrollView(this);row.setHorizontalScrollBarEnabled(false);
        row.setFillViewport(true);
        LinearLayout content=line(false);content.setGravity(Gravity.CENTER);row.addView(content);add(box,row,-1,-2,0);return content;
    }
    private void note(String text){add(column,text(text,14,MUTED),-1,-2,0);}
    private void heading(String text){
        TextView h=text(text,17,INK);h.setTypeface(Typeface.DEFAULT_BOLD);add(column,h,-1,-2,0);
    }
    private void action(String name,Runnable on){add(column,chip(name,false,on),-1,-2,0);}
    private void choices(String[] names,int current,java.util.function.IntConsumer select){
        LinearLayout r=rail(column);
        for(int i=0;i<names.length;i++){
            int j=i;TextView b=chip(names[i],current==i,()->{select.accept(j);update();});
            add(r,b,-2,-2,0);
            if(current==i)r.post(()->((HorizontalScrollView)r.getParent()).scrollTo(Math.max(0,b.getLeft()-dp(20)),0));
        }
    }
    private void toggle(String name,boolean value,java.util.function.Consumer<Boolean> setter){
        Switch v=new Switch(this);v.setText(name);v.setTextColor(INK);v.setTextSize(15);v.setChecked(value);v.setMinHeight(dp(48));
        v.setOnCheckedChangeListener((button,on)->{
            if(busy){button.setChecked(value);return;}setter.accept(on);later();
        });add(column,v,-1,-2,0);
    }
    private void slider(String title,int min,int value,java.util.function.IntConsumer set){
        LinearLayout row=line(false);TextView l=text(title,15,INK),r=text(Integer.toString(value),15,SELECT);
        add(row,l,0,-2,1);add(row,r,-2,-2,0);add(column,row,-1,-2,0);
        SeekBar bar=new SeekBar(this);bar.setMax(100-min);bar.setProgress(value-min);bar.setContentDescription(title);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(SELECT));bar.setThumbTintList(bar.getProgressTintList());
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int x,boolean user){
                if(!user||busy)return;
                set.accept(min+x);r.setText(Integer.toString(min+x));later();
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        add(column,bar,-1,dp(48),0);
    }
    private void controls(){
        if(tab==0){
            modeBar=rail(column);
            String[] modes={"Original","Manual","Adaptive"};
            for(int i=0;i<modes.length;i++){
                int mode=i;
                TextView button=chip(modes[i],false,()->{
                    boolean adaptive=look.enabled&&look.adaptive;
                    look.enabled=mode!=0;look.adaptive=mode==2;match=false;
                    if(mode==1&&look.profile==0&&look.lut.isEmpty())look.apply(1);
                    if(adaptive!=look.adaptive)update();else selectLook();
                });
                add(modeBar,button,-2,-2,0);
            }
            if(look.adaptive&&look.enabled)note("Adaptive follows the light and color of each scene. Low-confidence frames stay close to the original.");
            else profiles();
            highlightLook();
            quality();
            toggle("Compare in players · original on left",look.split,x->look.split=x);
            note("Comparison only affects playback. Exports use the full image.");
            note(Vision.diagnostics());
        }else if(tab==1){
            action(reference==null?"Choose reference":reference.name+" · Replace reference",()->pick(REF));
            action(target==null?"Choose target":target.name+" · Replace target",()->pick(TARGET));
            if(reference!=null)note(info(reference));
            if(target!=null)note(info(target));
            if(reference!=null&&target!=null){
                choices(new String[]{"Full look","Tone","Color","Balance"},match?strategy:-1,i->{
                    strategy=i;match=true;look=new Look();look.enabled=true;
                });
                if(match)note("Match confidence "+Math.round(100*new Scene.Match(reference.scene,target.scene,strategy).confidence)+"% · estimated from tonal range and clipping");
                slider("Match strength",0,look.strength,x->look.strength=x);
                action("Save match to LUT library",()->bake(false));
            }else note("Choose an SDR image or video for each side. Drag across the preview to compare. Double-tap to zoom.");
        }else if(tab==2){
            if(look.adaptive)action("Switch to manual adjustments",()->{look.adaptive=false;look.enabled=true;update();});
            else{
                quality();
                for(int i=0;i<look.v.length;i++){int j=i;slider(Look.KNOBS[j],-100,look.v[j],x->{look.v[j]=x;look.enabled=true;});}
            }
        }else if(tab==3){
            action("Import a 3D .cube",()->pick(IMPORT));
            action("Import preset JSON",()->pick(LOAD));
            heading("Shared looks");
            if(library.isEmpty())note("Imported LUTs and saved matches appear here. Use in all players applies the shared choice.");
            for(Map.Entry<String,String> e:library.entrySet()){
                LinearLayout row=line(false);
                add(row,chip(e.getValue(),look.lut.equals(e.getKey()),()->{
                    look=new Look();look.lut=e.getKey();look.enabled=true;look.strength=100;match=false;update();
                }),0,-2,1);
                add(row,chip("Remove",false,()->new AlertDialog.Builder(this).setTitle("Remove this LUT?")
                    .setMessage(e.getValue()).setNegativeButton("Cancel",null)
                    .setPositiveButton("Remove",(d,which)->remove(e.getKey())).show()),-2,-2,0);
                add(column,row,-1,-2,0);
            }
            note("Use SDR .cube files with 2–65 samples per axis. Log-camera LUTs can give incorrect results on display-ready video.");
        }else{
            if(look.adaptive){note("Choose a fixed look before exporting. Adaptive playback changes across scenes.");return;}
            action("Export 3D LUT",()->destination(LUT,"text/plain","MeeVision.cube"));
            if(look.lut.isEmpty()&&!match)action("Share preset JSON",()->destination(PRESET,"application/json","MeeVision.json"));
            note("A LUT includes pointwise color adjustments. Detail and sharpening need neighboring pixels and stay out of LUTs.");
            action(target==null?"Choose target":target.name+" · Replace target",()->pick(TARGET));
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
        for(int i=0;i<modeBar.getChildCount();i++)modeBar.getChildAt(i).setSelected(i==mode);
        for(int i=0;i<swatches.length;i++){
            if(swatches[i]!=null)swatches[i].setSelected(mode==1&&look.profile==i&&look.lut.isEmpty()&&!match);
        }
    }
    private void profiles(){
        heading("Profiles");
        Configuration config=getResources().getConfiguration();
        int width=config.screenWidthDp;
        if(config.orientation==Configuration.ORIENTATION_LANDSCAPE)width/=2;
        int count=Math.max(1,Math.min(5,(int)((width-28)/(154*config.fontScale))));
        LinearLayout row=null;
        for(int i=1;i<swatches.length;i++){
            if((i-1)%count==0){
                row=line(false);
                row.setWeightSum(count);
                column.addView(row,new LinearLayout.LayoutParams(-1,-2));
            }
            int id=i;
            TextView tile=chip(Look.NAMES[i],false,()->{look.apply(id);match=false;selectLook();});
            tile.setTextSize(13);tile.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            tile.setPadding(dp(10),dp(9),dp(10),dp(9));
            LensSurface.control(tile,16,false);
            GradientDrawable strip=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,palettes[i]);
            strip.setCornerRadius(dp(5));strip.setSize(dp(33),dp(30));
            strip.setStroke(1,0x55ffffff);
            tile.setCompoundDrawablesRelativeWithIntrinsicBounds(strip,null,null,null);
            tile.setCompoundDrawablePadding(dp(8));
            swatches[i]=tile;
            add(row,tile,0,-1,1);
        }
    }
    private void quality(){
        slider("Strength",0,look.strength,x->look.strength=x);
        choices(new String[]{"Eco 17³","Balanced 33³","Ultra 65³"},look.quality,i->look.quality=i);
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
    private void lock(boolean b){busy=b;stop.setText(saving?"Saving…":b?"Cancel":"Reset");stop.setEnabled(!saving);apply.setEnabled(!b);apply.setAlpha(b?.4f:1f);}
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
    @Override public void onBackPressed(){if(!saving){if(busy)cancel();else super.onBackPressed();}}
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
                divider=Cube.clamp(e.getX()/Math.max(1,getWidth()));invalidate();
            }
            return true;
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();float x=w*divider;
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
                p.setColor(0xeeffffff);p.setStrokeWidth(dp(1));c.drawLine(x,0,x,h,p);c.drawCircle(x,h*.5f,dp(9),p);
                p.setColor(0xff171623);c.drawLine(x-dp(2),h*.5f-dp(3),x-dp(2),h*.5f+dp(3),p);
                c.drawLine(x+dp(2),h*.5f-dp(3),x+dp(2),h*.5f+dp(3),p);
            }
            c.restoreToCount(start);
        }
    }
}
