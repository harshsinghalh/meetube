package com.newtube.mobile.ui.meetune;

import android.graphics.Bitmap;
import android.graphics.PointF;
import android.media.FaceDetector;
import android.os.Build;

/** Content analysis for one low-resolution working frame. No identity, storage or network access. */
final class JoiSubject {
    interface Matte {
        float[] mask(Bitmap bitmap) throws Exception;
        void close();
    }

    static final class Frame {
        final Bitmap image, subject;
        final int left, right;
        final float x, y, span;
        Frame(Bitmap image, Bitmap subject, int left, int right, float x, float y, float span) {
            this.image=image; this.subject=subject; this.left=left; this.right=right;
            this.x=x; this.y=y; this.span=span;
        }
    }

    private static int channel(int c,int bits) { return (c >>> bits) & 255; }
    private static int luminance(int c) {
        return (channel(c,16)*3 + channel(c,8)*6 + channel(c,0))/10;
    }
    private static int distance(int a,int b) {
        return Math.abs(channel(a,16)-channel(b,16)) + Math.abs(channel(a,8)-channel(b,8))
                + Math.abs(channel(a,0)-channel(b,0));
    }
    private static int sample(int[] pixels,int w,int h,boolean right) {
        long red=0, green=0, blue=0, count=0;
        for (int y=h/10;y<h-h/10;y+=3) for (int i=0;i<w/3;i+=3) {
            int c=pixels[y*w+(right?w-1-i:i)];
            int r=channel(c,16),g=channel(c,8),b=channel(c,0);
            int weight=16+Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b));
            red+=r*weight; green+=g*weight; blue+=b*weight; count+=weight;
        }
        return android.graphics.Color.rgb((int)(red/count),(int)(green/count),(int)(blue/count));
    }

    static float[] eyeCenter(Bitmap source) {
        // FaceDetector requires an even RGB565 bitmap. It is optional on some runtimes.
        if ((source.getWidth()&1)!=0 || "robolectric".equals(Build.FINGERPRINT)) return null;
        Bitmap input = null;
        try {
            input=source.copy(Bitmap.Config.RGB_565,false);
            FaceDetector.Face[] faces=new FaceDetector.Face[4];
            int n=new FaceDetector(input.getWidth(),input.getHeight(),faces.length).findFaces(input,faces);
            float best=0; PointF point=new PointF(); float[] result=null;
            for(int i=0;i<n;i++) {
                faces[i].getMidPoint(point);
                float gap=faces[i].eyesDistance();
                float score=faces[i].confidence()*gap/(1+Math.abs(point.x/input.getWidth()-.5f));
                if(gap>=6 && score>best && faces[i].confidence()>=.4f) {
                    best=score; result=new float[]{point.x,point.y,gap};
                }
            }
            return result;
        } catch (RuntimeException | LinkageError ignored) { return null; }
        finally { if (input!=null) input.recycle(); }
    }

    /** A fallback for flat illustrations. Flood only border-connected background colors.
     * Require two similarly sized high-contrast eye details before accepting this silhouette. */
    static float[] illustration(int[] p,int w,int h,float[] eye) {
        int[] queue=new int[p.length];
        int tail=0;
        float[] mask=new float[p.length];
        java.util.Arrays.fill(mask,1);
        for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
            if(x>0 && y>0 && x<w-1 && y<h-1) continue;
            int i=y*w+x;
            mask[i]=0; queue[tail++]=i;
        }
        int[] directions={-1,1,-w,w};
        for(int head=0;head<tail;head++) {
            int i=queue[head];
            for(int step:directions) {
                int j=i+step;
                if(j<0 || j>=p.length || mask[j]==0 || distance(p[i],p[j])>64) continue;
                mask[j]=0; queue[tail++]=j;
            }
        }
        if(tail<p.length*.14f || tail>p.length*.93f) return null;
        int unit=Math.max(2,Math.min(w,h)/32), best=0;
        // Look at two scales. An eyebrow and an iris can both be dark horizontal
        // details. Light at the sides of a pupil and a matching brow above it
        // distinguish an eye from a brow, without assuming a particular skin tone.
        int[] centers=new int[w], strengths=new int[w];
        for (int d : new int[]{unit,unit*2}) {
            for(int y=d;y<h*.69f;y+=2) {
                int n=0;
                for(int x=d;x<w-d;x++) {
                    int i=y*w+x;
                    if(mask[i]==0 || mask[i-w*d]==0 || mask[i+w*d]==0) continue;
                    int low=luminance(p[i]);
                    int contrast=Math.min(luminance(p[i-w*d]),luminance(p[i+w*d]))-low;
                    if(contrast<52) continue;
                    int side=Math.min(luminance(p[i-d]),luminance(p[i+d]))-low;
                    int strength=contrast+Math.max(0,side)*2;
                    if(y>2*d && luminance(p[i-w*2*d])<low+38) strength+=30;
                    if(n>0 && x-centers[n-1]<unit) {
                        if(strength>strengths[n-1]) { centers[n-1]=x; strengths[n-1]=strength; }
                    } else {
                        centers[n]=x; strengths[n]=strength; n++;
                    }
                }
                for(int j=1;j<n;j++) for(int k=j-1;k>=0;k--) {
                    int a=centers[k], b=centers[j], mid=(a+b)/2;
                    if(b-a>Math.min(w*.45f,h*.44f)) break;
                    if(b-a<unit*4 || mask[y*w+mid]==0) continue;
                    int low=Math.max(luminance(p[y*w+a]),luminance(p[y*w+b]));
                    if(luminance(p[y*w+mid])<low+28) continue;
                    int rank=Math.min(strengths[j],strengths[k])+Math.min(80,b-a)
                            -Math.abs(mid-w/2)/2-Math.abs(y-h/2)/3;
                    if(rank>best) { best=rank; eye[0]=mid; eye[1]=y; eye[2]=b-a; }
                }
            }
        }
        if(best<73) return null;
        // Keep only the foreground connected to the eyes. This removes text and floating badges.
        int seed=(int)eye[1]*w+(int)eye[0];
        queue[0]=seed; tail=1; mask[seed]=2;
        for(int k=0;k<tail;k++) {
            int i=queue[k];
            for(int step:directions) if(mask[i+step]==1) {
                mask[i+step]=2;
                queue[tail++]=i+step;
            }
        }
        if(tail<p.length*.06f) return null;
        for(int i=0;i<p.length;i++) mask[i]=mask[i]==2?1:0;
        return mask;
    }

    static Frame compose(Bitmap input,float[] mask,float[] eyes,boolean allowInk) {
        int w=input.getWidth(), h=input.getHeight();
        int[] p=new int[w*h];
        input.getPixels(p,0,w,0,0,w,h);
        int l=sample(p,w,h,false),r=sample(p,w,h,true);
        Frame scenery=new Frame(input,null,l,r,w*.5f,h*.46f,w*.35f);
        if (mask!=null && mask.length!=p.length) mask=null;
        int count=0;
        if(mask!=null) for(float v:mask) if(v>.62f) count++;
        if (count<p.length*.018f || count>p.length*.975f) {
            if(!allowInk) return scenery;
            float[] pair = new float[3];
            mask=illustration(p,w,h,pair);
            if(mask==null) return scenery;
            eyes=pair;
        }
        int top=h,bottom=0,min=w,max=0;
        for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
            float value=mask[y*w+x];
            if(value>.55f) {
                top=Math.min(top,y); bottom=Math.max(bottom,y);
                min=Math.min(min,x); max=Math.max(max,x);
            }
        }
        if(max-min<5 || bottom-top<8) return scenery;
        float x=(min+max)*.5f, y=top+(bottom-top)*.26f, gap=Math.min((max-min)*.29f,(bottom-top)*.21f);
        if(eyes!=null && eyes[0]>=min && eyes[0]<=max && eyes[1]>=top && eyes[1]<=bottom) {
            x=eyes[0]; y=eyes[1]; gap=eyes[2];
        } else {
            // When eyes are hidden use the upper silhouette, not the center of the torso.
            int row=Math.min(h-1,(int)y), a=w, b=-1;
            for(int i=0;i<w;i++) if(mask[row*w+i]>.5f) {a=Math.min(i,a); b=i;}
            if(b>a) { x=(a+b)*.5f; gap=Math.min(gap,(b-a)*.36f); }
        }
        for(int i=0;i<p.length;i++) {
            float v=mask[i];
            if (i>w && i<p.length-w-1 && i%w!=0 && i%w!=w-1)
                v=(v*4+mask[i-1]+mask[i+1]+mask[i-w]+mask[i+w])/8;
            float a=Math.max(0f,Math.min(1f,(v-.16f)*1.48f));
            p[i]=(p[i]&0xffffff)|(Math.round(255*a*a*(3-2*a))<<24);
        }
        Bitmap subject=Bitmap.createBitmap(p,w,h,Bitmap.Config.ARGB_8888);
        return new Frame(input,subject,l,r,x,y,Math.max(5,gap));
    }
}
