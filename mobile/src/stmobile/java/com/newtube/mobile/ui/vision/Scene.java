package com.newtube.mobile.ui.vision;

import static com.newtube.mobile.ui.vision.Look.*;
import java.util.Arrays;

/** Statistics only. Hue likelihoods cannot identify people, objects or genres. */
final class Scene {
    final double[] tone=new double[5],a=new double[3],b=new double[3],chroma=new double[3];
    double green,blue,warm,skin,saturated,clipped;
    int count;
    static Scene measure(int[] pixels){
        Scene d=new Scene();double[] lab=new double[3];int[] bins=new int[256],regions=new int[3];
        for(int c:pixels){
            if((c>>>24)<128)continue;
            lab(linear((c>>16&255)/255.),linear((c>>8&255)/255.),linear((c&255)/255.),lab);
            double L=lab[0],h=Math.atan2(lab[2],lab[1]),ch=Math.hypot(lab[1],lab[2]);
            int j=L<.38?0:L<.72?1:2;
            d.count++;regions[j]++;bins[(int)Math.round(unit(L)*255)]++;
            d.a[j]+=lab[1];d.b[j]+=lab[2];d.chroma[j]+=ch;
            if(ch>.17)d.saturated++;
            if(L>.985||L<.018)d.clipped++;
            if(ch<.035)continue;
            if(h>1.82&&h<3.1)d.green++;
            if(h<-1.1&&h>-2.9)d.blue++;
            if(h>.25&&h<1.8)d.warm++;
            if(h>.36&&h<1.18&&L>.25&&L<.91&&ch<.165)d.skin++;
        }
        for(int j=0;j<3;j++){int m=Math.max(1,regions[j]);d.a[j]/=m;d.b[j]/=m;d.chroma[j]/=m;}
        if(d.count>0){
            int total=0,k=0;double[] q={.04,.25,.5,.75,.96};
            for(int i=0;i<256;i++){
                total+=bins[i];
                while(k<5&&total>=d.count*q[k])d.tone[k++]=i/255.;
            }
            d.green/=d.count;d.blue/=d.count;d.warm/=d.count;d.skin/=d.count;d.saturated/=d.count;d.clipped/=d.count;
        }
        return d;
    }
    static Scene aggregate(java.util.List<Scene> shots){
        if(shots.isEmpty())throw new IllegalArgumentException("No readable frames");
        Scene s=new Scene();double[] x=new double[shots.size()];
        for(int i=0;i<20;i++){
            int j=0;for(Scene d:shots)x[j++]=d.get(i);
            Arrays.sort(x);s.put(i,(x[(j-1)/2]+x[j/2])/2);
        }
        s.count=shots.get(0).count;return s;
    }
    private double get(int i){
        if(i<5)return tone[i];if(i<8)return a[i-5];if(i<11)return b[i-8];if(i<14)return chroma[i-11];
        return i==14?green:i==15?blue:i==16?warm:i==17?skin:i==18?saturated:clipped;
    }
    private void put(int i,double x){
        if(i<5)tone[i]=x;else if(i<8)a[i-5]=x;else if(i<11)b[i-8]=x;else if(i<14)chroma[i-11]=x;
        else if(i==14)green=x;else if(i==15)blue=x;else if(i==16)warm=x;else if(i==17)skin=x;else if(i==18)saturated=x;else clipped=x;
    }
    double distance(Scene p){return Math.abs(tone[2]-p.tone[2])+.44*(Math.abs(green-p.green)+Math.abs(blue-p.blue)+Math.abs(warm-p.warm));}
    static final class Match {
        private final double[] x=new double[7],y=new double[7],da=new double[3],db=new double[3],sat=new double[3];
        final double confidence;
        final int mode;
        Match(Scene reference,Scene target,int mode){
            this.mode=mode;
            confidence=unit(Math.min(target.count,reference.count)/200.)*unit(Math.min(target.tone[4]-target.tone[0],
                reference.tone[4]-reference.tone[0])*4)*unit(1-.55*Math.max(reference.clipped,target.clipped));
            x[6]=y[6]=1;
            for(int i=1;i<6;i++){
                x[i]=Math.min(.99,Math.max(.01,target.tone[i-1]));
                double r=reference.tone[i-1];
                y[i]=x[i]+confidence*.81*Math.max(-.2,Math.min(.2,r-x[i]));
            }
            for(int i=0;i<3;i++){
                double wt=confidence*(mode==3?.55:.84);
                da[i]=wt*Math.max(-.065,Math.min(.065,reference.a[i]-target.a[i]));
                db[i]=wt*Math.max(-.065,Math.min(.065,reference.b[i]-target.b[i]));
                sat[i]=1+confidence*Math.max(-.42,Math.min(.48,(reference.chroma[i]-target.chroma[i])/(.04+target.chroma[i])));
            }
        }
        void apply(double[] p,double protect){
            double L=unit(p[0]);
            if(mode!=2&&mode!=3){
                for(int i=1;i<=6;i++)if(x[i]>=L){
                    p[0]=y[i-1]+(y[i]-y[i-1])*(L-x[i-1])/Math.max(.00001,x[i]-x[i-1]);break;
                }
            }
            if(mode==1)return;
            double f=unit((L-.2)/.6)*2;
            int k=Math.min(1,(int)f);f-=k;
            double u=4*L*(1-L)*(1-.68*protect),s=mode==3?0:(sat[k]*(1-f)+sat[k+1]*f-1);
            p[1]+=u*(s*p[1]+da[k]*(1-f)+da[k+1]*f);
            p[2]+=u*(s*p[2]+db[k]*(1-f)+db[k+1]*f);
        }
    }
    static final class Adaptive {
        Scene previous;
        long changed;
        int[] last;
        String reason="Waiting for picture";
        Look choose(Scene s,Look base,long time){
            boolean cut=previous==null||previous.distance(s)>.37||
                ((previous.chroma[0]+previous.chroma[1]+previous.chroma[2]<.029)!=(s.chroma[0]+s.chroma[1]+s.chroma[2]<.029));
            previous=s;
            if(!cut&&time-changed<2400)return null;
            double[] weights={s.green,s.blue,s.warm*.7,s.skin*1.5,unit((.4-s.tone[2])*3),.21};
            int[] ids={2,27,1,7,10,25};
            double sum=0;int best=0;
            for(int i=0;i<ids.length;i++){if(weights[i]>weights[best])best=i;sum+=weights[i];}
            double trust=unit((s.tone[4]-s.tone[0]) * 3)*unit((1-s.clipped)*1.3);
            if(s.chroma[0]+s.chroma[1]+s.chroma[2]<.029)trust=0;
            if(base.creator)trust*=unit(1-1.9*s.saturated);
            trust*=unit(weights[best]*2.8);
            Look out=base.copy();out.adaptive=false;out.enabled=true;
            int max=0;
            for(int j=0;j<out.v.length;j++){
                double v=0;
                for(int i=0;i<ids.length;i++)if(j<SEED[ids[i]].length)v+=SEED[ids[i]][j]*weights[i]/sum;
                int desired=(int)Math.round(v*trust);
                int diff=desired-(last==null?0:last[j]);
                out.v[j]=cut||last==null?desired:last[j]+Math.max(-3,Math.min(3,Math.round(diff*.52f)));
                max=Math.max(max,Math.abs(diff));
            }
            if(!cut&&max<3)return null;
            reason=trust<.09?"Neutral · uncertain scene":NAMES[ids[best]]+" blend · estimated";
            changed=time;last=out.v.clone();return out;
        }
    }
}
