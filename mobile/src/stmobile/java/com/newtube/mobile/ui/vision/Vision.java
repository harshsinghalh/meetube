package com.newtube.mobile.ui.vision;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.io.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.Future;

/** One user choice per installation, and one render/analysis lifecycle per ExoPlayer. */
public final class Vision {
    private static final Handler ui=new Handler(Looper.getMainLooper());
    private static final WeakHashMap<ExoPlayer,Session> sessions=new WeakHashMap<>();
    private static FileObserver changes;
    private static Look active=new Look();
    private static int request;
    private static void watch(Context app){
        if(changes!=null)return;
        changes=new FileObserver(GradeStore.home(app).getAbsolutePath(),FileObserver.MOVED_TO|FileObserver.CLOSE_WRITE){
            @Override public void onEvent(int event,String file){
                if(GradeStore.ACTIVE.equals(file))ui.post(()->refresh(app));
            }
        };
        changes.startWatching();refresh(app);
    }
    private static void refresh(Context app){
        int token=++request;
        GradeStore.io.execute(()->{
            Look next=GradeStore.read(app);
            ui.post(()->{
                if(request!=token)return;
                active=next;
                for(Session s:new ArrayList<>(sessions.values()))s.reset();
            });
        });
    }
    static void save(Context c,Look look,Runnable onSuccess,Runnable onFailure){
        Context app=c.getApplicationContext();
        Look snapshot=look.copy();
        GradeStore.io.execute(()->{
            try{
                GradeStore.save(app,snapshot);
                ui.post(()->{refresh(app);onSuccess.run();});
            }catch(IOException e){ui.post(onFailure);}
        });
    }
    public static void toggle(Context c){
        Context app=c.getApplicationContext();
        GradeStore.io.execute(()->{
            try{
                Look next=GradeStore.read(app);
                boolean enable=!(next.enabled&&next.adaptive);
                next.enabled=enable;next.adaptive=enable;
                if(enable&&next.strength==0)next.strength=82;
                GradeStore.save(app,next);
                ui.post(()->{refresh(app);toast(app,enable?"Adaptive grading selected · SDR only":"Original picture");});
            }catch(IOException e){ui.post(()->toast(app,"Couldn’t change the grade"));}
        });
    }
    static void toast(Context c,String text){Toast.makeText(c,text,Toast.LENGTH_SHORT).show();}
    public static void open(Context c){
        c.startActivity(new Intent(c,VisionStudio.class).addFlags(c instanceof Activity?0:Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    public static void button(LinearLayout row){
        Context c=row.getContext();
        int size=(int)(44*c.getResources().getDisplayMetrics().density);
        View grade=new View(c){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas){
                float k=Math.min(getWidth(),getHeight())/2f;
                paint.setStyle(Paint.Style.FILL);paint.setColor(0x73121523);
                canvas.drawCircle(k,k,k*.89f,paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(k*.038f);paint.setColor(0x68ffffff);canvas.drawCircle(k,k,k*.88f,paint);
                paint.setStrokeWidth(k*.088f);
                paint.setColor(0xff96eaff);canvas.drawCircle(k*.80f,k*1.13f,k*.30f,paint);
                paint.setColor(0xffffb6cc);canvas.drawCircle(k*1.20f,k*1.13f,k*.30f,paint);
                paint.setColor(0xffffdb8d);canvas.drawCircle(k,k*.79f,k*.30f,paint);
            }
        };
        grade.setContentDescription("Adaptive Colour Grade");
        grade.setTooltipText("Adaptive Colour Grade · Hold for MeeVision");
        grade.setOnClickListener(v->toggle(c));
        grade.setOnLongClickListener(v->{open(c);return true;});
        grade.setFocusable(true);
        row.addView(grade,0,new LinearLayout.LayoutParams(size,size));
    }
    public static void bindRaw(ExoPlayer player,View view){
        bind(player,view);
        Session session=sessions.get(player);
        if(session!=null){session.raw=true;session.size();}
    }
    public static void bind(PlayerView view){
        if(view.getPlayer() instanceof ExoPlayer p)bind(p,view.getVideoSurfaceView());
    }
    public static void bind(ExoPlayer player,View surface){
        if(surface==null || player==null || player.getApplicationLooper()!=Looper.getMainLooper())return;
        Session previous=sessions.get(player);
        if(previous!=null){
            previous.raw=false;
            if(previous.surface.get()!=surface){
                previous.surface=new WeakReference<>(surface);
                if(active.enabled && player.isPlaying()){
                    ui.removeCallbacks(previous.sample);
                    ui.postDelayed(previous.sample,350);
                }
            }
            return;
        }
        Context app=surface.getContext().getApplicationContext();
        watch(app);
        Session s=new Session(player,surface,app);
        sessions.put(player,s);player.addListener(s);player.addAnalyticsListener(s);s.reset();
    }
    public static void end(ExoPlayer p){
        Session s=sessions.remove(p);
        if(s!=null){s.closed=true;s.cancel();p.removeListener(s);p.removeAnalyticsListener(s);}
    }
    static String diagnostics(){
        StringBuilder status=new StringBuilder();
        for(Session s:new ArrayList<>(sessions.values())){
            if(s.closed)continue;
            status.append(s.effect.failed?"GPU unavailable · original":s.status);
            status.append("  ·  ").append(s.drops).append(" dropped frames reported\n");
        }
        return status.length()==0?"No local video session in this process":status.toString().trim();
    }
    private static final class Session implements Player.Listener,androidx.media3.exoplayer.analytics.AnalyticsListener {
        final WeakReference<ExoPlayer> ref;
        WeakReference<View> surface;
        final Context app;
        final VisionEffect effect=new VisionEffect(false);
        final PowerManager power;
        final Runnable sample=this::sample;
        Scene.Adaptive adaptive=new Scene.Adaptive();
        String status="Original picture";
        int generation,drops;
        long throttle;
        boolean initialized,closed,copying,reading,stopped,raw;
        Future<?> job;
        Session(ExoPlayer p,View v,Context app){
            this.app=app;surface=new WeakReference<>(v);ref=new WeakReference<>(p);
            power=app.getSystemService(PowerManager.class);
        }
        void size(){
            ExoPlayer p=ref.get();View v=surface.get();
            if(!raw||p==null||v==null||!initialized||closed)return;
            if(v.getWidth()==0||v.getHeight()==0)return;
            for(int i=0;i<p.getRendererCount();i++)if(p.getRendererType(i)==C.TRACK_TYPE_VIDEO)
                p.createMessage(p.getRenderer(i)).setType(androidx.media3.exoplayer.Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION)
                    .setPayload(new androidx.media3.common.util.Size(v.getWidth(),v.getHeight())).send();
        }
        @Override public void onVideoSizeChanged(VideoSize video){size();}
        void cancel(){
            generation++;ui.removeCallbacks(sample);
            if(job!=null){job.cancel(true);job=null;}
            reading=false;effect.current=null;effect.blocked=true;
            adaptive=new Scene.Adaptive();
        }
        @Override public void onPlayerReleased(EventTime time){
            closed=true;cancel();sessions.remove(ref.get());
        }
        @Override public void onDroppedVideoFrames(EventTime t,int count,long elapsed){
            drops+=count;
            if(count>=4 && elapsed<4000)throttle=SystemClock.uptimeMillis()+18000;
        }
        @Override public void onMediaItemTransition(MediaItem item,int reason){stopped=false;reset();}
        @Override public void onPositionDiscontinuity(Player.PositionInfo old,Player.PositionInfo now,int reason){
            if(active.adaptive && reason==Player.DISCONTINUITY_REASON_SEEK)reset();
        }
        @Override public void onTracksChanged(Tracks tracks){
            if(!active.enabled)return;
            reset();
        }
        @Override public void onIsPlayingChanged(boolean playing){
            ui.removeCallbacks(sample);
            if(playing&&active.enabled&&!closed)ui.postDelayed(sample,500);
        }
        @Override public void onPlayerError(PlaybackException e){
            if(!initialized)return;
            if(e.errorCode==PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED ||
                    e.errorCode==PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED){
                cancel();effect.failed=true;status="GPU failed · reopen in Original";
                Look off=active.copy();off.enabled=false;
                save(app,off,()->toast(app,"Grading disabled after a renderer error. Reopen the video."),
                    ()->toast(app,"Renderer failed. Choose Original in MeeVision."));
            }
        }
        String restriction(ExoPlayer p){
            MediaItem m=p.getCurrentMediaItem();
            if(m!=null&&m.localConfiguration!=null&&m.localConfiguration.drmConfiguration!=null)return "Protected video";
            if(p.getTrackSelectionParameters() instanceof androidx.media3.exoplayer.trackselection.DefaultTrackSelector.Parameters params &&
                params.tunnelingEnabled)return "Tunneled video";
            boolean found=false;
            for(Tracks.Group g:p.getCurrentTracks().getGroups()){
                if(g.getType()!=C.TRACK_TYPE_VIDEO)continue;
                for(int i=0;i<g.length;i++){
                    if(!g.isTrackSelected(i))continue;
                    found=true;Format f=g.getTrackFormat(i);
                    if(f.drmInitData!=null||f.cryptoType!=C.CRYPTO_TYPE_NONE)return "Protected video";
                    if(MimeTypes.VIDEO_DOLBY_VISION.equals(f.sampleMimeType))return "Dolby Vision";
                    ColorInfo color=f.colorInfo;
                    if(color!=null&&(ColorInfo.isTransferHdr(color)||color.colorSpace==C.COLOR_SPACE_BT2020
                        ||color.lumaBitdepth>8))return "HDR or wide gamut";
                }
            }
            return found?null:"Waiting for a video track";
        }
        void reset(){
            cancel();
            ExoPlayer p=ref.get();
            if(p==null||closed||!active.enabled||active.strength<=0||effect.failed){status="Original picture";return;}
            String reason=restriction(p);
            if(reason!=null){status=reason+" · original";return;}
            if(!initialized){
                int token=generation;
                ui.post(()->{
                    if(token!=generation||closed||!active.enabled||restriction(p)!=null)return;
                    if(p.getPlaybackState()==Player.STATE_ENDED)return;
                    try{
                        // The first opt-in requires a fresh prepare. Wait for track metadata
                        // first so we never initialize a grade on an audio or secure source.
                        initialized=true;
                        p.stop();
                        p.setVideoEffects(Collections.singletonList(effect));
                        size();
                        p.prepare();
                    }catch(RuntimeException e){
                        effect.failed=true;
                        if(p.getPlaybackState()==Player.STATE_IDLE)p.prepare();
                        toast(app,"Video effects unavailable");
                    }
                });
                return;
            }
            effect.split=active.split;effect.blocked=false;
            status=active.adaptive?"Waiting for scene":"Preparing look";
            if(!active.adaptive)compile(active,active.lut.isEmpty()?Look.NAMES[active.profile]:"Custom LUT");
            ui.postDelayed(sample,280);
        }
        boolean eco(){
            return active.battery&&(power.isPowerSaveMode()||SystemClock.uptimeMillis()<throttle||
                Build.VERSION.SDK_INT>=29&&power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_MODERATE);
        }
        void compile(Look value,String description){
            int tag=generation;
            boolean low=eco();
            int size=low||value.quality==0?17:value.quality==2?65:33;
            reading=true;
            job=GradeStore.math.submit(()->{
                try{
                    Cube table=value.compile(size,GradeStore.load(app,value.lut),null);
                    VisionEffect.Frame result=new VisionEffect.Frame(table,low?0:value.spatial());
                    ui.post(()->{
                        if(tag!=generation||closed)return;
                        effect.current=result;reading=false;status=description+" · "+size+"³";
                    });
                }catch(IOException|RuntimeException|OutOfMemoryError e){
                    ui.post(()->{if(tag==generation){reading=false;effect.blocked=true;status="Look unavailable · original";}});
                }
            });
        }
        void sample(){
            ui.removeCallbacks(sample);
            ExoPlayer p=ref.get();View v=surface.get();
            if(closed||p==null||v==null||effect.failed||!active.enabled||!initialized||!p.isPlaying())return;
            boolean hot=active.battery&&Build.VERSION.SDK_INT>=29&&power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE;
            if(hot){stopped=true;effect.blocked=true;status="Cooling down · original";}
            else if(stopped&&power.getCurrentThermalStatus()<=PowerManager.THERMAL_STATUS_LIGHT){stopped=false;reset();return;}
            ui.postDelayed(sample,eco()?2400:active.adaptive?1150:3000);
            if(stopped||!active.adaptive||copying||reading||!v.isShown()||!v.hasWindowFocus()||restriction(p)!=null)return;
            if(v.getWidth()==0||v.getHeight()==0)return;
            int tag=generation;
            Bitmap b=Bitmap.createBitmap(48,27,Bitmap.Config.ARGB_8888);
            Surface owned=v instanceof TextureView t && t.isAvailable()?new Surface(t.getSurfaceTexture()):null;
            copying=true;
            PixelCopy.OnPixelCopyFinishedListener done=result->{
                if(owned!=null)owned.release();copying=false;
                if(result==PixelCopy.SUCCESS && tag==generation && !closed && p.isPlaying()){
                    int[] rgb=new int[48*27];b.getPixels(rgb,0,48,0,0,48,27);
                    reading=true;
                    Scene.Adaptive model=adaptive;
                    Look seed=active;
                    job=GradeStore.math.submit(()->{
                        Look next=model.choose(Scene.measure(rgb),seed,SystemClock.uptimeMillis());
                        ui.post(()->{
                            if(tag!=generation||closed)return;
                            reading=false;
                            if(next!=null)compile(next,model.reason);
                        });
                    });
                }else if(tag==generation && result!=PixelCopy.SUCCESS)status="Frame unavailable · waiting";
                b.recycle();
            };
            try{
                if(v instanceof SurfaceView sv)PixelCopy.request(sv,b,done,ui);
                else if(owned!=null)PixelCopy.request(owned,b,done,ui);
                else done.onPixelCopyFinished(PixelCopy.ERROR_SOURCE_INVALID);
            }catch(IllegalArgumentException|IllegalStateException e){done.onPixelCopyFinished(PixelCopy.ERROR_SOURCE_INVALID);}
        }
    }
}
