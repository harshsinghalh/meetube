package com.newtube.mobile.ui.meetune;

import android.app.Activity;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static com.newtube.mobile.ui.meetune.Joi.Option;

/** One outstanding capture per visible strip. Only reads the existing player or a private cover copy. */
final class JoiPortrait implements Runnable {
    private final View host;
    private final int backdrop, look, fps, density;
    private final boolean videoFirst, matteEnabled, inkEnabled, rim;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Paint copyPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint outline = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Matrix matrix = new Matrix();
    private final Matrix fieldMotion = new Matrix();
    private Bitmap art;
    private TextureView texture;
    private boolean playing, shown, busy, sampled, hasVideo;
    private int generation;
    private long retryAt;
    private Worker worker;
    private JoiSubject.Frame current;
    private LinearGradient field;
    private float aimX, aimY, gap, leftX, leftY, leftGap;
    private long changed;
    private int accent = Color.WHITE;
    private int previousL,previousR;

    private static final class Worker {
        final ExecutorService queue = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r,"Joi foreground");
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        JoiSubject.Matte model;
        boolean unavailable;
        float[] predict(Bitmap copy) {
            if (unavailable) return null;
            try {
                if (model==null) model=(JoiSubject.Matte)Class.forName(
                        "com.newtube.mobile.ui.meetune.OnDeviceMatte").getConstructor().newInstance();
                return model.mask(copy);
            } catch (Exception | LinkageError failure) {
                unavailable=true;
                return null;
            }
        }
        void close() {
            queue.execute(() -> { if(model!=null) model.close(); });
            queue.shutdown();
        }
    }

    JoiPortrait(View host) {
        this.host=host;
        android.content.Context c=host.getContext();
        backdrop=Option.BACKDROP.value(c);
        look=Option.FRAMING.value(c);
        fps=new int[]{5,10,16}[Option.SAMPLING.value(c)];
        density=Option.FRAGMENTS.value(c);
        rim=Option.OUTLINE.on(c);
        videoFirst=Option.CONTENT.value(c)==0;
        matteEnabled=Option.SUBJECT.value(c)!=2;
        inkEnabled=Option.SUBJECT.value(c)!=1;
    }

    void cover(Bitmap next) {
        if(art==next && next!=null) return;
        art=next;
        sampled=false;
        if(!hasVideo || next==null) clear();
        schedule(0);
    }

    void source(View link,boolean playing) {
        TextureView next=videoFirst && link instanceof TextureView ? (TextureView)link : null;
        boolean switched=texture!=next;
        if(switched) { texture=next; clear(); }
        if(switched || this.playing!=playing || next!=null && !hasVideo) {
            this.playing=playing;
            schedule(0);
        }
    }

    void visible(boolean active) {
        if(shown==active) return;
        shown=active;
        if(!shown) {
            clear();
            if(worker!=null) { worker.close(); worker=null; }
        } else schedule(0);
    }


    private void clear() {
        generation++;
        ui.removeCallbacks(this);
        current=null; sampled=false; hasVideo=false; retryAt=0;
        field=null;
        host.invalidate();
    }

    private boolean ready() {
        return shown && host.isShown() && host.isAttachedToWindow() && host.hasWindowFocus()
                && host.getWindowVisibility()==View.VISIBLE;
    }

    private void schedule(long delay) {
        ui.removeCallbacks(this);
        if (shown && !busy) ui.postDelayed(this,delay);
    }

    private boolean mayReadVideo() {
        if(texture==null || !texture.isAvailable() || !texture.isShown() ||
                texture.getWidth()==0 || texture.getHeight()==0 || !playing && hasVideo) return false;
        if(host.getContext() instanceof Activity) {
            int flags=((Activity)host.getContext()).getWindow().getAttributes().flags;
            if((flags & WindowManager.LayoutParams.FLAG_SECURE)!=0) return false;
        }
        return true;
    }

    private Bitmap frame(int w,int h) {
        float scale=384f/Math.max(w,h);
        return Bitmap.createBitmap(Math.max(32,Math.round(w*scale)&~1),
                Math.max(32,Math.round(h*scale)&~1),Bitmap.Config.ARGB_8888);
    }

    @Override public void run() {
        if(!ready() || busy) return;
        int token=generation;
        if(mayReadVideo() && SystemClock.uptimeMillis()>=retryAt) {
            SurfaceTexture source=texture.getSurfaceTexture();
            if(source!=null) {
                Bitmap copy=frame(texture.getWidth(),texture.getHeight());
                try {
                    Surface surface=new Surface(source);
                    busy=true;
                    if(worker==null) worker=new Worker();
                    worker.queue.execute(() -> {
                        PixelCopy.OnPixelCopyFinishedListener done=status -> {
                            surface.release();
                            if(token!=generation || !ready() || texture==null || texture.getSurfaceTexture()!=source) {
                                busy=false; schedule(120); return;
                            }
                            if(status==PixelCopy.SUCCESS) analyze(copy,token,true);
                            else failedVideo();
                        };
                        try {
                            PixelCopy.request(surface,copy,done,ui);
                        } catch (RuntimeException e) {
                            ui.post(() -> done.onPixelCopyFinished(PixelCopy.ERROR_SOURCE_INVALID));
                        }
                    });
                    return;
                } catch (RuntimeException unavailable) { /* The player has detached. */ }
                failedVideo();
                return;
            }
        }
        if(!sampled && art!=null && !art.isRecycled() && (android.os.Build.VERSION.SDK_INT<26 || art.getConfig()!=Bitmap.Config.HARDWARE)) {
            // Copy on the owning thread before Glide can return the original to its pool.
            Bitmap copy=frame(art.getWidth(),art.getHeight());
            new Canvas(copy).drawBitmap(art,null,new Rect(0,0,copy.getWidth(),copy.getHeight()),copyPaint);
            busy=true;
            sampled=true;
            analyze(copy,token,false);
        } else if(texture!=null && (playing || !hasVideo)) schedule(330);
    }

    private void failedVideo() {
        busy=false;
        if(hasVideo) { current=null; sampled=false; hasVideo=false; host.invalidate(); }
        retryAt=SystemClock.uptimeMillis()+1200;
        schedule(20);
    }

    private void analyze(Bitmap copy,int token,boolean video) {
        long started=SystemClock.uptimeMillis();
        if(worker==null) worker=new Worker();
        Worker task=worker;
        task.queue.execute(() -> {
            JoiSubject.Frame answer=null;
            try {
                float[] mask=matteEnabled?task.predict(copy):null;
                float[] eyes=mask==null?null:JoiSubject.eyeCenter(copy);
                answer=JoiSubject.compose(copy,mask,eyes,inkEnabled);
            } catch (RuntimeException | LinkageError unavailable) { /* Keep the cover usable. */ }
            JoiSubject.Frame result=answer;
            ui.post(() -> {
                busy=false;
                if (token!=generation || !ready()) {
                    if (!video && token==generation) sampled=false;
                    schedule(80);
                    return;
                }
                if(result!=null) { set(result); hasVideo=video; host.invalidate(); }
                if (video && result==null) failedVideo();
                else if(texture!=null && (playing || !hasVideo))
                    schedule(Math.max(8,1000/fps-(SystemClock.uptimeMillis()-started)));
            });
        });
    }

    private static int mix(int a,int b,float weight) {
        return androidx.core.graphics.ColorUtils.blendARGB(a,b,weight);
    }

    void set(JoiSubject.Frame next) {
        long now=SystemClock.uptimeMillis();
        boolean cut=current==null || current.image.getWidth()!=next.image.getWidth() ||
                current.image.getHeight()!=next.image.getHeight() || current.subject==null || next.subject==null ||
                Math.abs(next.x-aimX)>next.image.getWidth()*.28f || now-changed>650;
        leftX=cut?next.x:aimX; leftY=cut?next.y:aimY; leftGap=cut?next.span:gap;
        aimX=next.x; aimY=next.y; gap=next.span;
        changed=now;
        current=next;
        if(field==null || previousL!=next.left || previousR!=next.right) {
            previousL=next.left; previousR=next.right;
            accent=mix(next.left,Color.WHITE,.48f);
            field=new LinearGradient(-75,0,475,112,new int[]{mix(next.left,Color.BLACK,.65f),
                    next.left,mix(next.right,Color.BLACK,.26f),next.right,mix(next.left,Color.BLACK,.45f)},
                    null,Shader.TileMode.MIRROR);
            outline.setColorFilter(new PorterDuffColorFilter(accent,PorterDuff.Mode.SRC_IN));
        }
    }

    int accent() { return accent; }
    boolean hasFrame() { return current!=null; }

    /** Coordinates are the same 400 x 116 artboard as the hand-drawn strip. */
    void draw(Canvas c,float phase) {
        JoiSubject.Frame f=current;
        if(f==null) return;
        float wave=(float)Math.sin(phase*Math.PI*2);
        float rise=(float)Math.cos(phase*Math.PI*2);
        float interp=Math.min(1,(SystemClock.uptimeMillis()-changed)/(float)Math.min(90,1000/fps));
        float centerX=leftX+(aimX-leftX)*interp, centerY=leftY+(aimY-leftY)*interp;
        float span=leftGap+(gap-leftGap)*interp;
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        if(f.subject==null || backdrop==1) {
            float scale=Math.max(400f/f.image.getWidth(),116f/f.image.getHeight())*(1.15f+.09f*rise);
            float w=f.image.getWidth()*scale, h=f.image.getHeight()*scale;
            float x=(400-w)*(.5f+.44f*wave),y=(116-h)*(.48f+.3f*rise);
            rect.set(x,y,x+w,y+h);
            c.drawBitmap(f.image,null,rect,paint);
            c.drawColor(f.subject==null?0x2400010c:0x97000313);
        } else if(backdrop==2) c.drawColor(0xff070a11);
        else {
            fieldMotion.setTranslate(wave*93,0);
            field.setLocalMatrix(fieldMotion);
            paint.setShader(field);
            c.drawRect(0,0,400,116,paint);
            paint.setShader(null);
        }
        for(int i=0;i<10+density*11;i++) {
            float t=(phase*(1+i%3)+i*.618f)%1f;
            float x=t*515-80, y=(i*53)%115;
            paint.setColor(mix(f.right,Color.WHITE,.63f));
            paint.setAlpha((int)(185*Math.sin(t*Math.PI)));
            paint.setStrokeWidth(i%3+1);
            if (i%3==1) c.drawCircle(x,y+rise*6,1+i%4,paint);
            else c.drawLine(x-34-i%6*8,y+10,x,y,paint);
        }
        paint.setColor(Color.WHITE);
        if(f.subject==null) return;
        float target=look==1?66:look==2?38:105;
        float scale=Math.max(.25f,Math.min(4.6f,target/span))*(1+.038f*rise);
        matrix.setScale(scale,scale);
        matrix.postTranslate(200-centerX*scale+wave*7,(look==2?35:51)-centerY*scale+rise*3);
        if(rim) {
            for(int k=-1;k<=1;k+=2) {
                int save=c.save(); c.translate(k*3.2f,k*1.8f);
                c.drawBitmap(f.subject,matrix,outline);
                c.restoreToCount(save);
            }
        }
        c.drawBitmap(f.subject,matrix,paint);
    }
}
