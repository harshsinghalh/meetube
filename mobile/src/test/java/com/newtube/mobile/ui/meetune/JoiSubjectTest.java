package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.graphics.*;
import android.view.View;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class JoiSubjectTest {
    // Original flat artwork with separate movable eye highlights. Never needs a library or network.
    private static Bitmap drawing(float time) {
        Bitmap bitmap=Bitmap.createBitmap(384,216,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bitmap);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0,0,384,0,Color.HSVToColor(new float[]{190+time*50,.86f,.78f}),
                Color.HSVToColor(new float[]{330-time*60,.8f,.96f}),Shader.TileMode.CLAMP));
        c.drawPaint(p);
        p.setShader(null);
        c.translate(192+50*(float)Math.sin(time*6.28),108);
        p.setColor(0xff142343);
        c.drawRoundRect(-88,-85,88,90,57,57,p);
        p.setColor(0xff70e4e8);
        c.drawRoundRect(-80,-78,80,80,52,52,p);
        p.setColor(0xffffe2ab);
        c.drawRoundRect(-71,-55,71,68,52,52,p);
        for(int x:new int[]{-34,34}) {
            p.setColor(0xff102142);
            c.drawRoundRect(x-18,-17,x+18,-8,4,4,p);
            p.setColor(Color.WHITE);
            c.drawOval(x-17,0,x+17,23,p);
            float pupil=x+6*(float)Math.cos(time*6.28);
            p.setColor(0xff2856bb);
            c.drawCircle(pupil,11,11,p);
            p.setColor(0xff081933);
            c.drawCircle(pupil,11,7,p);
            p.setColor(Color.WHITE);
            c.drawCircle(pupil-4,7,3,p);
        }
        return bitmap;
    }

    @Test public void movingIllustrationStaysIsolatedAndUpdatesColors() throws Exception {
        JoiPortrait live=new JoiPortrait(new View(RuntimeEnvironment.getApplication()));
        JoiCutIn strip=new JoiCutIn(4,0,1,true);
        String path=System.getenv("JOI_CAPTURES");
        int last=0;
        for(int i=0;i<75;i++) {
            Bitmap b=drawing(i/75f);
            JoiSubject.Frame f=JoiSubject.compose(b,null,null,true);
            assertNotNull("frame "+i,f.subject);
            assertEquals(0,Color.alpha(f.subject.getPixel(7,7)));
            assertEquals(255,Color.alpha(f.subject.getPixel((int)f.x,(int)f.y)));
            assertEquals(192+50*Math.sin(i*6.28/75),f.x,18);
            assertEquals("eyes, not eyebrows",119,f.y,8);
            assertEquals("distance between eyes",68,f.span,14);
            assertNotEquals(f.right,f.left);
            if(i==0) last=f.left;
            if(i==74) assertNotEquals(last,f.left);
            live.set(f);
            Bitmap frame=Bitmap.createBitmap(1200,348,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(frame);
            canvas.drawColor(0xff0e1122);
            canvas.save();
            strip.begin(canvas,b,false,1200,348,40L*i,3000,true,live);
            strip.finish(canvas,1200,348,true);
            canvas.restore();
            assertNotEquals(0xff0e1122,frame.getPixel(600,174));
            if(path!=null) try(FileOutputStream out=new FileOutputStream(path+"/strip"+i+".png")) {
                frame.compress(Bitmap.CompressFormat.PNG,100,out);
            }
            frame.recycle();
        }
    }

    @Test public void masksHonorEyePositionAndRejectMissingUnusableOrUniformFrames() {
        Bitmap b=drawing(0);
        int w=b.getWidth(),h=b.getHeight();
        float[] mask=new float[w*h];
        assertNull(JoiSubject.compose(b,mask,null,false).subject);
        for(int y=30;y<200;y++) for(int x=120;x<305;x++) mask[y*w+x]=.98f;
        JoiSubject.Frame frame=JoiSubject.compose(b,mask,new float[]{210,94,37},true);
        assertEquals(210,frame.x,0);
        assertEquals(94,frame.y,0);
        assertEquals(37,frame.span,0);
        assertEquals(0,Color.alpha(frame.subject.getPixel(10,94)));
        assertEquals(255,Color.alpha(frame.subject.getPixel(210,94)));
        assertNull(JoiSubject.compose(b,new float[4],null,false).subject);
        java.util.Arrays.fill(mask,1);
        b.eraseColor(0xff26386f);
        assertNull(JoiSubject.compose(b,mask,null,true).subject);
        assertNull(JoiSubject.compose(b,null,null,true).subject);
    }
}
