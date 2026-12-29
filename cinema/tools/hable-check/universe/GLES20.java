package android.opengl;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.StringArray;
import java.nio.ByteBuffer;

/**
 * Host test source set only. Forward the Android ES 2.0 calls the renderer
 * uses to the active Mesa ES context, including actual GLSL compilation.
 */
public final class GLES20 {
    public static final int GL_POINTS=0, GL_TRIANGLES=4, GL_COLOR_BUFFER_BIT=0x4000,
            GL_BLEND=0x0BE2, GL_DEPTH_TEST=0x0B71, GL_DST_ALPHA=0x0304, GL_ONE=1,
            GL_ARRAY_BUFFER=0x8892, GL_STATIC_DRAW=0x88E4, GL_BYTE=0x1400, GL_SHORT=0x1402,
            GL_UNSIGNED_BYTE=0x1401, GL_VERTEX_SHADER=0x8B31, GL_FRAGMENT_SHADER=0x8B30,
            GL_COMPILE_STATUS=0x8B81, GL_LINK_STATUS=0x8B82, GL_NO_ERROR=0;
    static { Native.register(GLES20.class,"GL"); }

    public static native void glEnable(int cap);
    public static native void glDisable(int cap);
    public static native void glBlendFunc(int source,int dest);
    public static native void glViewport(int x,int y,int width,int height);
    public static native void glClearColor(float r,float g,float b,float a);
    public static native void glClear(int mask);
    public static native int glGetError();
    public static native int glCreateShader(int type);
    public static native void glCompileShader(int shader);
    public static native void glDeleteShader(int shader);
    public static native int glCreateProgram();
    public static native void glAttachShader(int program,int shader);
    public static native void glBindAttribLocation(int program,int location,String name);
    public static native void glLinkProgram(int program);
    public static native void glUseProgram(int program);
    public static native int glGetUniformLocation(int program,String name);
    public static native void glUniform3f(int loc,float a,float b,float c);
    public static native void glUniform4f(int loc,float a,float b,float c,float d);
    public static native void glBindBuffer(int target,int id);
    public static native void glEnableVertexAttribArray(int location);
    public static native void glDrawArrays(int mode,int first,int count);
    public static native void glReadPixels(int x,int y,int w,int h,int format,int type,byte[] rgba);
    public static native String glGetString(int name);

    private static native void glGenBuffers(int count,int[] ids);
    private static native void glBufferData(int target,long size,ByteBuffer bytes,int usage);
    private static native void glVertexAttribPointer(int id,int size,int type,byte norm,int stride,Pointer offset);
    private static native void glShaderSource(int id,int count,Pointer source,Pointer lengths);
    private static native void glGetShaderiv(int shader,int key,int[] result);
    private static native void glGetProgramiv(int program,int key,int[] result);
    private static native void glGetShaderInfoLog(int shader,int size,Pointer length,byte[] log);
    private static native void glGetProgramInfoLog(int program,int size,Pointer length,byte[] log);

    public static void glGenBuffers(int n,int[] ids,int offset){
        if(offset!=0 || n>ids.length)throw new AssertionError("Invalid buffer range");
        glGenBuffers(n,ids);
    }
    public static void glBufferData(int target,int size,ByteBuffer data,int usage){
        if(size!=data.remaining() || !data.isDirect())throw new AssertionError("Invalid VBO");
        glBufferData(target,(long)size,data,usage);
    }
    public static void glVertexAttribPointer(int id,int size,int type,boolean norm,int stride,int offset){
        glVertexAttribPointer(id,size,type,(byte)(norm?1:0),stride,Pointer.createConstant(offset));
    }
    public static void glShaderSource(int id,String source){
        glShaderSource(id,1,new StringArray(new String[]{source}),null);
    }
    public static void glGetShaderiv(int id,int key,int[] result,int offset){
        if(offset!=0)throw new AssertionError("Expected status at index zero");
        glGetShaderiv(id,key,result);
    }
    public static void glGetProgramiv(int id,int key,int[] result,int offset){
        if(offset!=0)throw new AssertionError("Expected status at index zero");
        glGetProgramiv(id,key,result);
    }
    public static String glGetShaderInfoLog(int id){
        byte[] log=new byte[4096];
        glGetShaderInfoLog(id,log.length,null,log);
        return Native.toString(log);
    }
    public static String glGetProgramInfoLog(int id){
        byte[] log=new byte[4096];
        glGetProgramInfoLog(id,log.length,null,log);
        return Native.toString(log);
    }
}
