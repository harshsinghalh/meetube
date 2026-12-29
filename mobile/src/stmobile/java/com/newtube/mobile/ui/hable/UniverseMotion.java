package com.newtube.mobile.ui.hable;

/** One clock for the GPU, fallback and preview. Every transition continues from
 * the current particle distribution, including an interrupted transition. */
final class UniverseMotion {
    static final long REST_MS=30_000;
    final float[] weights=new float[4];
    private final int[] scenes={0,1,2,3};
    private int role=2, preview=-1;
    private long idleSince;
    private boolean initialized, cycle=true;
    float seconds, ignition, x=.28f, y, zoom=7.6f, pointerX, pointerY, strength;
    private float vx,vy,targetZoom=7.6f;
    private boolean touching;

    void configure(Profile p){
        for(int i=0;i<4;i++)scenes[i]=p.scene(i);
        cycle=p.cycle();
    }

    void preview(int scene){
        preview=scene>=0 && scene<4 ? scene : -1;
    }

    void role(int next,long now){
        if(role!=next || idleSince==0)idleSince=now;
        role=next;
    }

    int scene(long now){
        if(preview>=0)return preview;
        int r=role;
        if(role==2 && cycle && ((Math.max(0,now-idleSince)/REST_MS)&1)==1)r=3;
        return scenes[r];
    }

    long nextChange(long now){
        if(role!=2 || !cycle || preview>=0 || scenes[2]==scenes[3])return 0;
        return REST_MS-Math.max(0,now-idleSince)%REST_MS;
    }

    void touch(float u,float v,long now){
        idleSince=now;
        pointerX=(2*u-1)*1.9975f;
        pointerY=(1-2*v)*1.9975f;
        if(!touching)vx=vy=0;
        touching=true;
    }

    void release(){touching=false;}

    void drag(float dx,float dy,float span){
        vx=clamp(dy*3.5f/span,-.14f,.14f);
        vy=clamp(dx*3.5f/span,-.14f,.14f);
        x=clamp(x+vx,-1.35f,1.35f);
        y+=vy;
    }

    void pinch(float factor){
        if(Float.isFinite(factor) && factor>0)targetZoom=clamp(targetZoom/factor,3.6f,10.5f);
    }

    void step(long now,float dt,boolean animate){
        if(!initialized && idleSince==0)idleSince=now;
        int target=scene(now);
        dt=clamp(dt,0,.05f);
        float mix=!initialized || !animate ? 1 : 1-(float)Math.exp(-3.6*dt);
        for(int i=0;i<4;i++)weights[i]+=((target==i?1:0)-weights[i])*mix;
        initialized=true;
        if(!animate){
            ignition=1;strength=vx=vy=0;zoom=targetZoom;
            return;
        }
        ignition=Math.min(1,ignition+.95f*dt);
        seconds+=dt;
        if(!touching){
            // Integrate the reference drag decay in seconds, independent of refresh rate.
            float decay=(float)Math.pow(.06,dt);
            float glide=(1-decay)*21.326f;
            x=clamp(x+vx*glide,-1.35f,1.35f);
            y+=vy*glide+.036f*dt;
            vx*=decay;vy*=decay;
        }
        zoom+=(targetZoom-zoom)*(1-(float)Math.exp(-6.5*dt));
        strength+=((touching?1:0)-strength)*(1-(float)Math.exp(-6*dt));
    }

    private static float clamp(float n,float min,float max){
        return Math.max(min,Math.min(max,n));
    }
}
