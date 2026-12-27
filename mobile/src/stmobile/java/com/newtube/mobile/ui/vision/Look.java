package com.newtube.mobile.ui.vision;

import java.util.Arrays;
import static com.newtube.mobile.ui.vision.Cube.*;

/** SDR look, stored in a single versioned compact representation. All adjustments use -100..100. */
final class Look {
    static final String[] NAMES={"Original","Documentary Pro","Nature Ultra","Analog Film","Cyberpunk Night",
        "Golden Horizon","Dark Cinema","TrueSkin Pro","Dynamic Range+","Anime Vision","Night Recovery","Eye Comfort",
        "Adventure Cinema","Urban Cinema","Nature Master","Technology Studio","Minimal Cinema","Travel Dream",
        "Film 2383","Film 400","Monochrome Noir","Sports Motion","Vintage 1990s","Music Video","Food Vivid",
        "Travel Pro","Compression Recovery","Ocean","Desert","Gaming","Studio Accuracy","Tan study","Reference Accuracy"};
    // Contrast, saturation, warmth, shadow lift, clarity, tint, brilliance, highlights, split tone.
    static final int[][] SEED={
        {},{12,8,6,-10,8,1,6,-14,18},{10,18,-3,-8,15,0,9,-10,4},{5,-12,8,10,-5,3,-4,-16,-9},
        {20,15,-12,-15,10,14,8,-8,34},{8,10,20,5,5,4,8,-23,5},{18,-18,-5,-15,8,0,-7,-9,15},
        {4,3,4,5,2,2,6,-8,1},{12,8,0,15,12,0,12,-24,0},{8,15,0,3,10,3,4,-4,0},
        {-5,3,0,25,3,0,11,-5,0},{-8,-10,15,5,-5,0,-8,-9,0},
        {16,12,5,-7,9,0,9,-10,27},{19,-8,-9,-12,12,0,-4,-18,12},{7,13,1,4,7,-3,6,-14,7},
        {5,1,-2,0,4,0,2,-5,0},{-3,-14,2,8,-2,1,4,-18,0},{-6,6,9,12,-4,5,6,-15,8},
        {15,-4,6,-12,2,2,0,-18,12},{6,-6,10,11,-3,4,9,-21,-8},{24,-100,0,-11,12,0,2,-12,0},
        {12,10,-3,4,12,-2,9,-3,0},{-9,-16,6,15,-6,7,-8,-7,-12},{16,17,-7,-7,4,9,7,-19,22},
        {6,14,10,3,6,0,10,-9,5},{9,8,4,1,7,1,7,-11,13},{-5,-4,0,2,-14,0,2,-6,0},
        {9,10,-14,5,8,-5,6,-17,17},{11,-2,16,-7,8,4,1,-21,10},{12,15,-4,8,12,1,3,-9,0},
        {2,-2,0,1,2,0,0,-3,0},{6,10,-10,-18,25,0,-20,-5,8},{}
    };
    static final String[] KNOBS={"Contrast","Saturation","Temperature","Shadows","Clarity","Tint","Brilliance",
        "Highlights","Split tone","Exposure","Brightness","Whites","Blacks","Hue","Vibrance","Red","Green","Blue",
        "Warm colors","Foliage","Blues","Sharpness","Shadow hue","Midtone warmth","Highlight warmth","Shoulder"};
    final int[] v=new int[KNOBS.length];
    int profile,strength=82,quality=1;
    boolean adaptive,skin=true,creator=true,battery=true,enabled,split;
    String lut="";
    Look copy(){return decode(encode());}
    void apply(int i){
        if(i<0||i>=NAMES.length)throw new IllegalArgumentException();
        profile=i;lut="";adaptive=false;enabled=i!=0;
        Arrays.fill(v,0);System.arraycopy(SEED[i],0,v,0,SEED[i].length);
        if(i==31){v[10]=-2;v[11]=5;v[12]=-5;v[13]=5;v[21]=70;}
        if(i==2||i==14)v[19]=12;
        if(i==27)v[20]=15;
        if(i==24)v[18]=10;
    }
    String encode(){
        StringBuilder s=new StringBuilder("1,").append(profile).append(',').append(strength).append(',').append(quality)
            .append(',').append((adaptive?1:0)|(skin?2:0)|(creator?4:0)|(battery?8:0)|(enabled?16:0)|(split?32:0)).append(',').append(lut);
        for(int f:v)s.append(',').append(f);
        return s.toString();
    }
    static int num(String s,int low,int high){
        int n=Integer.parseInt(s);
        if(n<low||n>high)throw new IllegalArgumentException("Invalid grade");
        return n;
    }
    static Look decode(String s){
        if(s==null||s.length()>512)throw new IllegalArgumentException();
        Look l=new Look();
        String[] a=s.split(",",-1);
        if(a.length!=6+l.v.length||!"1".equals(a[0])||!a[5].matches("([a-f0-9]{32})?"))throw new IllegalArgumentException();
        l.profile=num(a[1],0,NAMES.length-1);l.strength=num(a[2],0,100);l.quality=num(a[3],0,2);
        int f=num(a[4],0,63);l.split=(f&32)!=0;l.adaptive=(f&1)!=0;l.skin=(f&2)!=0;l.creator=(f&4)!=0;l.battery=(f&8)!=0;l.enabled=(f&16)!=0;
        l.lut=a[5];
        for(int i=0;i<l.v.length;i++)l.v[i]=num(a[i+6],-100,100);
        return l;
    }
    float spatial(){return !enabled||quality==0?0:strength*.01f*Math.min(.55f,Math.max(-.35f,v[4]*.009f+v[21]*.004f));}
    static double linear(double x){return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);}
    static float encode(double x){return clamp((float)(x<=.0031308?12.92*x:1.055*Math.pow(x,1/2.4)-.055));}
    static void lab(double r,double g,double b,double[] a){
        double l=Math.cbrt(.4122214708*r+.5363325363*g+.0514459929*b);
        double m=Math.cbrt(.2119034982*r+.6806995451*g+.1073969566*b);
        double s=Math.cbrt(.0883024619*r+.2817188376*g+.6299787005*b);
        a[0]=.2104542553*l+.793617785*m-.0040720468*s;
        a[1]=1.9779984951*l-2.428592205*m+.4505937099*s;
        a[2]=.0259040371*l+.7827717662*m-.808675766*s;
    }
    static double cube(double x){return x*x*x;}
    static double unit(double v){return Math.max(0,Math.min(1,v));}
    static double mask(double v,double c,double w){double d=(v-c)/w;return Math.exp(-d*d);}
    static void rgb(double L,double A,double B,float[] out){
        double x=cube(L+.3963377774*A+.2158037573*B);
        double y=cube(L-.1055613458*A-.0638541728*B);
        double z=cube(L-.0894841775*A-1.291485548*B);
        double r=4.0767416621*x-3.3077115913*y+.2309699292*z;
        double g=-1.2684380046*x+2.6097574011*y-.3413193965*z;
        double b=-.0041960863*x-.7034186147*y+1.707614701*z;
        // Compress out-of-gamut chroma toward a neutral point of equal lightness.
        double hi=Math.max(r,Math.max(g,b)),lo=Math.min(r,Math.min(g,b)),p=cube(L);
        double s=Math.min(lo>=0?1:p/(p-lo),hi<=1?1:(1-p)/(hi-p));
        out[0]=encode(p+s*(r-p));out[1]=encode(p+s*(g-p));out[2]=encode(p+s*(b-p));
    }
    Cube compile(int n,Cube lut,Scene.Match match){
        if(n<2||n>65)throw new IllegalArgumentException("LUT size");
        float[] data=new float[3*n*n*n],out=new float[3];double[] a=new double[3];int k=0;
        double exposure=Math.pow(2,v[9]/50.),w=v[2]*.003,t=v[5]*.002;
        boolean manual=false;
        for(int i=0;i<v.length;i++)if(i!=4&&i!=21&&v[i]!=0)manual=true;
        for(int z=0;z<n;z++)for(int y=0;y<n;y++){
            cancel();
            for(int x=0;x<n;x++){
                float r=x/(n-1f),g=y/(n-1f),b=z/(n-1f);
                out[0]=r;out[1]=g;out[2]=b;
                if(enabled&&strength>0){
                    if(manual||match!=null){
                        lab(linear(r)*exposure*(1+w+t+v[15]*.003),linear(g)*exposure*(1-t+v[16]*.003),
                            linear(b)*exposure*(1-w+t+v[17]*.003),a);
                        double h=Math.atan2(a[2],a[1]),ch=Math.hypot(a[1],a[2]);
                        double protect=skin?mask(h,.86,.51)*unit(ch/.045)*unit((.27-ch)*11):0;
                        if(match!=null)match.apply(a,protect);
                        double L=unit(a[0]),f=L*(1-L),mid=4*f,sh=mid*(1-L),hi=mid*L;
                        L+=v[0]*.016*(L-.5)*mid + .003*(v[3]*sh+v[7]*hi) + v[6]*.0015*mid
                            +v[10]*.0018+v[11]*.0015*L*L+v[12]*.0015*(1-L)*(1-L);
                        if(L>.82&&v[25]>0){double d=L-.82;L=.82+d/(1+d*v[25]*.035);}
                        L=unit(L);
                        double hue=Math.atan2(a[2],a[1]),sat=Math.max(0,1+v[1]*.01+v[14]*.006*unit(1-ch*4)
                            +.006*(v[18]*mask(h,.75,.76)+v[19]*mask(h,2.5,.68)+v[20]*mask(h,-1.62,.82)));
                        double newH=hue+v[13]*.008*(1-protect*.8),C=Math.hypot(a[1],a[2])*sat;
                        double A=C*Math.cos(newH)-v[8]*.001*sh+v[22]*.001*sh;
                        double B=C*Math.sin(newH)+.001*(v[8]*(hi-sh)+v[23]*mid+v[24]*hi);
                        double keep=v[1]==-100?0:protect*.52;
                        rgb(L,A+(a[1]-A)*keep,B+(a[2]-B)*keep,out);
                    }
                    if(lut!=null)lut.sample(out[0],out[1],out[2],out);
                }
                float mix=enabled?strength*.01f:0;
                data[k++]=lerp(r,out[0],mix);data[k++]=lerp(g,out[1],mix);data[k++]=lerp(b,out[2],mix);
            }
        }
        return Cube.unit(n,data);
    }
}
