package com.newtube.mobile.ui.vision;

import android.content.Context;
import android.opengl.GLES20;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.*;
import androidx.media3.effect.*;
import java.nio.ByteBuffer;

/** Media3 owns the decoder surface and timestamps. The packed LUT stays in encoded SDR. */
public final class VisionEffect implements GlEffect {
    static final class Frame {
        final ByteBuffer pixels;
        final int n,cols,w,h;
        final float detail;
        Frame(Cube cube,float detail){
            this.detail=detail;
            n=cube.n;cols=(int)Math.ceil(Math.sqrt(n));w=n*cols;h=n*((n+cols-1)/cols);
            pixels=ByteBuffer.allocateDirect(4*w*h);
            float[] v=new float[3];
            for(int z=0;z<n;z++){
                Cube.cancel();
                for(int y=0;y<n;y++){
                    pixels.position(4*((z/cols*n+y)*w+z%cols*n));
                    for(int x=0;x<n;x++){
                        cube.sample(x/(n-1f),y/(n-1f),z/(n-1f),v);
                        for(float f:v)pixels.put((byte)Math.round(f*255));
                        pixels.put((byte)255);
                    }
                }
            }
            pixels.rewind();
        }
    }
    volatile Frame current;
    volatile boolean split,failed,blocked;
    final boolean exporting;
    VisionEffect(boolean export){exporting=export;}
    @Override public GlShaderProgram toGlShaderProgram(Context context,boolean hdr) throws VideoFrameProcessingException {
        if(hdr||failed){
            if(exporting)throw new VideoFrameProcessingException("Only SDR is supported");
            return new PassthroughShaderProgram();
        }
        try{return new Program(this);}
        catch(GlUtil.GlException|RuntimeException error){
            failed=true;
            if(exporting)throw new VideoFrameProcessingException(error);
            return new PassthroughShaderProgram();
        }
    }
    static final String VERTEX="""
        attribute vec4 aPosition;
        varying vec2 uv;
        void main(){gl_Position=aPosition;uv=aPosition.xy*0.5+0.5;}
        """;
    static final String FRAGMENT="""
        precision highp float;
        varying vec2 uv;
        uniform highp sampler2D picture;
        uniform highp sampler2D atlas;
        uniform vec2 atlasSize;
        uniform vec2 stepSize;
        uniform float n;
        uniform float columns;
        uniform float detail;
        uniform float enabled;
        uniform float edge;
        vec3 slice(float z,vec2 grid){
          vec2 start=vec2(mod(z,columns),floor(z/columns))*n;
          return texture2D(atlas,(start+grid+0.5)/atlasSize).rgb;
        }
        void main(){
          vec4 src=texture2D(picture,uv);
          if(enabled<0.5 || uv.x<edge){gl_FragColor=src;return;}
          vec3 v=src.rgb;
          if(abs(detail)>0.0001){
            vec3 blur=(texture2D(picture,uv+vec2(stepSize.x,0.0)).rgb+
                texture2D(picture,uv-vec2(stepSize.x,0.0)).rgb+
                texture2D(picture,uv+vec2(0.0,stepSize.y)).rgb+
                texture2D(picture,uv-vec2(0.0,stepSize.y)).rgb)*0.25;
            vec3 d=v-blur;
            v+=clamp(d,vec3(-0.045),vec3(0.045))*detail*(1.0-smoothstep(0.10,0.35,length(d)));
          }
          vec3 grid=clamp(v,0.0,1.0)*(n-1.0);
          float z=floor(grid.z);
          gl_FragColor=vec4(mix(slice(z,grid.xy),slice(min(n-1.0,z+1.0),grid.xy),grid.z-z),src.a);
        }
        """;
    static final class Program extends BaseGlShaderProgram {
        final VisionEffect owner;
        final GlProgram gl;
        final int[] names=new int[1];
        Frame loaded;
        Program(VisionEffect owner)throws GlUtil.GlException{
            super(false,1);
            this.owner=owner;
            gl=new GlProgram(VERTEX,FRAGMENT);
            gl.setBufferAttribute("aPosition",GlUtil.getNormalizedCoordinateBounds(),4);
            GLES20.glGenTextures(1,names,0);
            try {
                GlUtil.bindTexture(GLES20.GL_TEXTURE_2D,names[0],GLES20.GL_LINEAR);
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,1,1,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null);
                GlUtil.checkGlError();
            }catch(GlUtil.GlException ex){GLES20.glDeleteTextures(1,names,0);gl.delete();throw ex;}
            gl.setFloatsUniform("atlasSize",new float[]{1,1});
            gl.setFloatUniform("n",1);gl.setFloatUniform("columns",1);gl.setFloatUniform("detail",0);
        }
        @Override public Size configure(int width,int height){
            gl.setFloatsUniform("stepSize",new float[]{1f/width,1f/height});return new Size(width,height);
        }
        @Override public void drawFrame(int tex,long pts)throws VideoFrameProcessingException{
            try{
                gl.use();
                Frame next=owner.current;
                if(next!=null && next!=loaded && !owner.failed){
                    try {
                        GlUtil.bindTexture(GLES20.GL_TEXTURE_2D,names[0],GLES20.GL_LINEAR);
                        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,next.w,next.h,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,next.pixels);
                        GlUtil.checkGlError();
                        gl.setFloatsUniform("atlasSize",new float[]{next.w,next.h});
                        gl.setFloatUniform("n",next.n);gl.setFloatUniform("columns",next.cols);gl.setFloatUniform("detail",next.detail);
                        loaded=next;
                    }catch(GlUtil.GlException ex){
                        owner.failed=true;
                        if(owner.exporting)throw ex;
                    }
                }
                gl.setSamplerTexIdUniform("picture",tex,0);
                gl.setSamplerTexIdUniform("atlas",names[0],1);
                gl.setFloatUniform("enabled",next==null || owner.failed || owner.blocked?0:1);
                gl.setFloatUniform("edge",owner.split?.5f:0);
                gl.bindAttributesAndUniforms();
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
                GlUtil.checkGlError();
            }catch(GlUtil.GlException|RuntimeException e){owner.failed=true;throw new VideoFrameProcessingException(e,pts);}
        }
        @Override public void release()throws VideoFrameProcessingException{
            try{GLES20.glDeleteTextures(1,names,0);gl.delete();}
            catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}
            finally{super.release();loaded=null;}
        }
    }
}
