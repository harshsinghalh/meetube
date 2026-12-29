package com.newtube.mobile.ui.hable;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.view.TextureView;

import static android.opengl.EGL14.*;

/** Transparent, view-sized GL layer. Choreographer drives the parent. A slow
 * driver can drop superseded frames, but never queues work on the UI thread. */
final class UniverseSurface extends TextureView implements TextureView.SurfaceTextureListener {
    private final HableOrb parent;
    private Worker worker;
    private boolean ready, failed;

    UniverseSurface(HableOrb owner){
        super(owner.getContext());
        parent=owner;
        setOpaque(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setSurfaceTextureListener(this);
    }
    boolean frame(UniverseMotion motion,float level){
        if(worker!=null && !failed)worker.submit(getWidth(),getHeight(),motion,level);
        return ready && !failed;
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int width,int height){
        ready=failed=false;setAlpha(1);
        worker=new Worker(surface);
        worker.start();
        parent.invalidate();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){parent.invalidate();}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s){
        if(!ready && !failed && worker!=null && worker.texture==s){
            ready=true;parent.invalidate();
        }
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s){
        ready=false;
        if(worker==null)return true;
        worker.stopRendering();
        worker=null;
        // The GL thread owns the texture until eglDestroySurface completes.
        return false;
    }

    private static final class Frame {
        final float[] weights=new float[4];
        int width,height;
        float seconds,level,x,y,zoom,u,v,strength,ignition;
        void set(int w,int h,UniverseMotion m,float rms){
            width=w;height=h;level=rms;
            System.arraycopy(m.weights,0,weights,0,4);
            seconds=m.seconds;x=m.x;y=m.y;zoom=m.zoom;
            u=m.pointerX;v=m.pointerY;strength=m.strength;ignition=m.ignition;
        }
    }

    private final class Worker extends Thread {
        final SurfaceTexture texture;
        private Frame pending=new Frame(),rendering=new Frame();
        private final Object gate=new Object();
        private boolean dirty,stopped,released,overwritten,skipped;
        private final UniverseBudget budget=new UniverseBudget();
        private EGLDisplay display=EGL_NO_DISPLAY;
        private EGLSurface surface=EGL_NO_SURFACE;
        private EGLContext context=EGL_NO_CONTEXT;

        Worker(SurfaceTexture t){super("Hable universe");texture=t;}
        void submit(int w,int h,UniverseMotion motion,float rms){
            if(w<=0||h<=0)return;
            synchronized(gate){
                pending.set(w,h,motion,rms);
                if(!dirty){dirty=true;gate.notifyAll();}
                else overwritten=true;
            }
        }
        void stopRendering(){
            synchronized(gate){
                stopped=true;gate.notifyAll();
                if(released)texture.release();
            }
        }
        private void swap(){
            Frame swap=rendering;rendering=pending;pending=swap;
            skipped=overwritten;overwritten=dirty=false;
        }
        private boolean take() throws InterruptedException {
            synchronized(gate){
                while(!dirty && !stopped)gate.wait();
                if(stopped)return false;
                swap();
                return true;
            }
        }
        private void require(boolean ok){
            if(!ok)throw new IllegalStateException("EGL "+Integer.toHexString(eglGetError()));
        }
        private void open(){
            display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
            require(display!=EGL_NO_DISPLAY && eglInitialize(display,null,0,null,0));
            EGLConfig[] chosen=new EGLConfig[1];
            int[] count=new int[1];
            int[] attrs={EGL_SURFACE_TYPE,EGL_WINDOW_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,
                EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
            require(eglChooseConfig(display,attrs,0,chosen,0,1,count,0) && count[0]>0);
            context=eglCreateContext(display,chosen[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
            require(context!=EGL_NO_CONTEXT);
            surface=eglCreateWindowSurface(display,chosen[0],texture,new int[]{EGL_NONE},0);
            require(surface!=EGL_NO_SURFACE && eglMakeCurrent(display,surface,surface,context));
        }
        private void release(){
            if(display==EGL_NO_DISPLAY)return;
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if(surface!=EGL_NO_SURFACE)eglDestroySurface(display,surface);
            if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
            eglReleaseThread();
            eglTerminate(display);
        }
        @Override public void run(){
            try{
                if(!take())return;
                open();
                UniverseRenderer renderer=new UniverseRenderer();
                renderer.init();
                // Discard the pre-compilation pose if a newer audio/animation
                // sample is already waiting after creation of the star buffer.
                synchronized(gate){
                    if(stopped)return;
                    if(dirty)swap();
                }
                do{
                    Frame f=rendering;
                    renderer.density=budget.next(skipped);
                    renderer.draw(f.width,f.height,f.seconds,f.weights,f.level,f.x,f.y,f.zoom,
                            f.u,f.v,f.strength,f.ignition);
                    require(eglSwapBuffers(display,surface));
                }while(take());
            }catch(InterruptedException interrupted){
                interrupt();
            }catch(RuntimeException | LinkageError unsupported){
                // No permission or new context required for the Canvas fallback.
                parent.post(()->{
                    if(worker==this){failed=true;setAlpha(0);parent.invalidate();}
                });
            }finally{
                try{release();}
                finally{
                    synchronized(gate){
                        released=true;
                        if(stopped)texture.release();
                    }
                }
            }
        }
    }
}
