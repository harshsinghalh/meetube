package com.newtube.mobile.cinema;
import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.PixelCopy;
import android.view.View;
import android.widget.FrameLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import java.nio.file.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=34,application=Application.class,qualifiers="w800dp-h360dp-land-xhdpi")
public class ContrastTest {
    @Test public void compare() throws Exception {
        byte[] rgb = Files.readAllBytes(Path.of(System.getenv("LIGHTING_COMPARISON"),"pattern.rgb"));
        try (var host = Robolectric.buildActivity(Activity.class).setup()) {
            Activity a = host.get();
            FrameLayout area = new FrameLayout(a);
            a.setContentView(area);
            View video = new View(a);
            area.addView(video,new FrameLayout.LayoutParams(960,540,android.view.Gravity.CENTER));
            Cinema.prefs(a).edit().putBoolean("segments",true).putBoolean("individual_leds",true).commit();
            for (int h : new int[]{360,540,720,1080,1280,1440}) {
                int margin = h*2/9, width=h*16/9+margin*2;
                int[] oldStep = new int[2];
                video.setLayoutParams(new FrameLayout.LayoutParams(width-2*margin,h,android.view.Gravity.CENTER));
                for (boolean old : new boolean[]{true,false}) {
                    View strip = old ? OldLightStrip.attach(area,video,()->null,()->false)
                            : LightStrip.attach(area,video,()->null,()->false);
                    int exact=View.MeasureSpec.EXACTLY;
                    area.measure(exact|width,exact|h);
                    area.layout(0,0,width,h);
                    ReflectionHelpers.callInstanceMethod(strip,"allocate");
                    Bitmap capture=ReflectionHelpers.getField(strip,"capture");
                    for(int y=0,i=0;y<64;y++) for(int x=0;x<32;x++) {
                        capture.setPixel(x,y,Color.rgb(rgb[i++]&255,rgb[i++]&255,rgb[i++]&255));
                    }
                    ((PixelCopy.OnPixelCopyFinishedListener)strip).onPixelCopyFinished(PixelCopy.SUCCESS);
                    Bitmap b=Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888);
                    strip.draw(new Canvas(b));
                    for(int side=0;side<2;side++) {
                        int largest=0;
                        for(int tenth : new int[]{2,5,9}) {
                            int x=margin*tenth/10;
                            if (side==1) x=width-1-x;
                            int c=b.getPixel(x,h*2/5);
                            assertTrue((side==0?1:-1)*(Color.red(c)-Color.blue(c))>30);
                            for(int y=h/10;y<h*9/10;y++) {
                                int p=b.getPixel(x,y-1),q=b.getPixel(x,y);
                                for(int k=0;k<=16;k+=8) largest=Math.max(largest,Math.abs(((p>>k)&255)-((q>>k)&255)));
                            }
                        }
                        if(old) oldStep[side]=largest;
                        else {
                            System.out.println("Height "+h+" side "+side+" old "+oldStep[side]+" new "+largest);
                            assertTrue(largest>0 && largest*10 <= oldStep[side]);
                        }
                    }
                    assertEquals(Color.TRANSPARENT,b.getPixel(margin,h/2));
                    assertEquals(Color.TRANSPARENT,b.getPixel(width-margin-1,h/2));
                    if(old) ((OldLightStrip)strip).close(); else ((LightStrip)strip).close();
                    b.recycle();
                }
            }
        }
    }
}
