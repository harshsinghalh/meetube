package com.newtube.mobile.ui.hable;

import static android.opengl.GLES20.*;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashSet;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

/** Run the production renderer in a surfaceless host pbuffer, with no Android or phone FPS claims. */
public final class UniverseSmoke {
    interface EGL extends Library {
        Pointer eglGetDisplay(Pointer display);
        int eglInitialize(Pointer display,Pointer major,Pointer minor);
        int eglChooseConfig(Pointer display,int[] attrs,Pointer[] configs,int n,int[] count);
        Pointer eglCreateContext(Pointer display,Pointer config,Pointer share,int[] attrs);
        Pointer eglCreatePbufferSurface(Pointer display,Pointer config,int[] attrs);
        int eglMakeCurrent(Pointer display,Pointer write,Pointer read,Pointer context);
        int eglGetError();
        int eglDestroyContext(Pointer display,Pointer context);
        int eglDestroySurface(Pointer display,Pointer surface);
        int eglTerminate(Pointer display);
    }

    private static final int EGL_NONE=0x3038, MAX_SIZE=480, SMALL=180;
    private static final EGL egl=Native.load("EGL",EGL.class);
    private static final String[] NAMES={"spiral","sagittarius","collision","supernova"};

    private static void check(boolean ok,String step){
        if(!ok)throw new AssertionError(step+" (EGL 0x"+Integer.toHexString(egl.eglGetError())+")");
    }
    private static void readPixels(int size,byte[] pixels){
        check(pixels.length==size*size*4,"RGBA size");
        glReadPixels(0,0,size,size,0x1908,GL_UNSIGNED_BYTE,pixels);
        int error=glGetError();
        check(error==GL_NO_ERROR,"OpenGL ES error 0x"+Integer.toHexString(error));
        check(pixels[3]==0 && pixels[pixels.length-1]==0,"Opaque corner");
        check((pixels[(size*size/2+size/2)*4+3]&255)==255,"Transparent center");
    }
    private static long digest(byte[] frame){
        CRC32 hash=new CRC32();
        hash.update(frame);
        return hash.getValue();
    }

    private static void captures(UniverseRenderer renderer,int size,File dest) throws Exception {
        byte[] rgba=new byte[size*size*4];
        HashSet<Long> distinct=new HashSet<>();
        BufferedImage strip=new BufferedImage(size*4,size,BufferedImage.TYPE_INT_ARGB_PRE);
        for(int i=0;i<4;i++){
            float[] weights=new float[4];
            weights[i]=1;
            // Match the compact HTML at 2 s per selected tab on the large
            // comparison sheet. Keep both smaller phone previews at 2 s.
            float time=size==MAX_SIZE?(i+1)*2:2, yaw=size==MAX_SIZE?.036f*time:0;
            renderer.draw(size,size,time,weights,0,.28f,yaw,7.6f,0,0,0,1);
            readPixels(size,rgba);
            long baseline=digest(rgba);
            distinct.add(baseline);
            BufferedImage image=strip.getSubimage(i*size,0,size,size);
            int[] row=new int[size];
            int opaque=0,bright=0;
            for(int y=0;y<size;y++){
                for(int x=0;x<size;x++){
                    int offset=4*(x+size*y);
                    int r=rgba[offset]&255,g=rgba[offset+1]&255,b=rgba[offset+2]&255,a=rgba[offset+3]&255;
                    if(a==255)opaque++;
                    if(r+g+b>280)bright++;
                    row[x]=(a<<24)|(r<<16)|(g<<8)|b;
                }
                image.getRaster().setDataElements(0,size-1-y,size,1,row);
            }
            check(opaque>size*size*.55 && opaque<size*size*.65,"Circular aperture");
            check(bright>size,"No bright particles "+NAMES[i]);
            System.out.printf("%s %dpx  opaque=%d  bright=%d%n",NAMES[i],size,opaque,bright);
            ImageIO.write(image,"png",new File(dest,NAMES[i]+"-"+size+".png"));
            // Change only a single uniform group at a time. Time or scene
            // animation must not be able to hide a broken input path.
            renderer.draw(size,size,time,weights,.9f,.28f,yaw,7.6f,0,0,0,1);
            readPixels(size,rgba);
            check(digest(rgba)!=baseline,"Unresponsive voice level");
            renderer.draw(size,size,time,weights,0,.28f,yaw,7.6f,.3f,.1f,1,1);
            readPixels(size,rgba);
            check(digest(rgba)!=baseline,"Unresponsive pointer");
        }
        check(distinct.size()==4,"Indistinguishable scenes");
        ImageIO.write(strip,"png",new File(dest,"universe-"+size+".png"));
    }

    private static void transitions(UniverseRenderer renderer){
        // All 12 directed pairs. Readback forces the driver to execute every draw.
        byte[] pixels=new byte[SMALL*SMALL*4];
        HashSet<Long> unique=new HashSet<>();
        int frames=0;
        for(int from=0;from<4;from++)for(int to=0;to<4;to++){
            if(from==to)continue;
            float[] weights=new float[4];
            for(int i=0;i<20;i++){
                float u=i/19f;
                weights[to]=u*u*(3-2*u);
                weights[from]=1-weights[to];
                float seconds=2+frames/120f;
                renderer.draw(SMALL,SMALL,seconds,weights,(float)Math.sin(Math.PI*u),
                    .28f+.2f*u,seconds*.3f,6.5f+u,2*u-1,1-u,1-u,1);
                readPixels(SMALL,pixels);
                unique.add(digest(pixels));
                frames++;
            }
        }
        check(unique.size()==frames,"Repeated readbacks");
        System.out.printf("PASS 12 directed transitions, %d distinct frames, no GL errors%n",frames);
    }

    /** Include a blocking readback and retain every sample. This measures a
     * complete software render on this host, not SurfaceFlinger presentation. */
    private static void measure(UniverseRenderer renderer,File dest) throws Exception {
        int size=SMALL;
        byte[] pixels=new byte[size*size*4];
        long[] nanos=new long[1200];
        float[] weights={1,0,0,0};
        int late=0;
        for(int i=-120;i<nanos.length;i++){
            int j=i+120;
            int scene=(j/90)%4;
            float seconds=j/120f;
            float level=.45f+.45f*(float)Math.sin(seconds*9);
            long start=System.nanoTime();
            for(int k=0;k<4;k++)weights[k]+=((scene==k?1:0)-weights[k])*.029554466f;
            renderer.draw(size,size,seconds,weights,level,.28f,.036f*seconds,7.6f,0,0,0,1);
            glReadPixels(0,0,size,size,0x1908,GL_UNSIGNED_BYTE,pixels);
            long elapsed=System.nanoTime()-start;
            check(glGetError()==GL_NO_ERROR,"Timed render");
            if(i<0)continue;
            nanos[i]=elapsed;
            if(elapsed>1000000000L/120)late++;
        }
        try(var file=new java.io.PrintWriter(new File(dest,"software-render.csv"),"UTF-8")){
            file.println("sample,render_and_readback_ns");
            for(int i=0;i<nanos.length;i++)file.println(i+","+nanos[i]);
        }
        java.util.Arrays.sort(nanos);
        System.out.printf(java.util.Locale.ROOT,
            "Host software rendering + readback, 180px, %d samples, p50 %.3f ms, p95 %.3f ms, p99 %.3f ms, %d above 8.33 ms%n",
            nanos.length,nanos[599]/1e6,nanos[1139]/1e6,nanos[1187]/1e6,late);
    }

    public static void main(String[] args) throws Exception {
        File dest=new File(args[0]);
        Pointer display=egl.eglGetDisplay(null);
        check(display!=null && egl.eglInitialize(display,null,null)!=0,"Initialize surfaceless EGL");
        Pointer context=null,surface=null;
        try {
            Pointer[] config=new Pointer[1];
            int[] count=new int[1];
            // Pbuffer, ES2, 8 bits each of red, green, blue and alpha.
            int[] attrs={0x3033,1,0x3040,4,0x3024,8,0x3023,8,0x3022,8,0x3021,8,EGL_NONE};
            check(egl.eglChooseConfig(display,attrs,config,1,count)!=0 && count[0]>0,"Choose RGBA8888");
            context=egl.eglCreateContext(display,config[0],null,new int[]{0x3098,2,EGL_NONE});
            check(context!=null,"Create ES2 context");
            surface=egl.eglCreatePbufferSurface(display,config[0],new int[]{0x3057,MAX_SIZE,0x3056,MAX_SIZE,EGL_NONE});
            check(surface!=null && egl.eglMakeCurrent(display,surface,surface,context)!=0,"Bind pbuffer");
            System.out.println(glGetString(0x1f02)+" · "+glGetString(0x1f01));
            UniverseRenderer renderer=new UniverseRenderer();
            renderer.init();
            captures(renderer,MAX_SIZE,dest);
            captures(renderer,320,dest);
            captures(renderer,SMALL,dest);
            System.out.println("PASS 4 scenes at 3 sizes, separate voice and touch responses");
            transitions(renderer);
            if("1".equals(System.getenv("MEASURE_UNIVERSE"))){
                System.out.println("Full density");
                measure(renderer,dest);
                // Repeat at the pressure floor with identical dimensions and motion.
                // This deliberately isolates density, not an Android FPS simulation.
                UniverseBudget budget=new UniverseBudget();
                for(int i=0;i<240;i++)renderer.density=budget.next(true);
                check(Math.abs(renderer.density-.48f)<.0001,"pressure floor");
                File floor=new File(dest,"pressure");
                check(floor.isDirectory() || floor.mkdirs(),"pressure output");
                System.out.println("Sustained frame replacement, density "+renderer.density);
                measure(renderer,floor);
            }
        } finally {
            egl.eglMakeCurrent(display,null,null,null);
            if(surface!=null)egl.eglDestroySurface(display,surface);
            if(context!=null)egl.eglDestroyContext(display,context);
            egl.eglTerminate(display);
        }
    }
}
