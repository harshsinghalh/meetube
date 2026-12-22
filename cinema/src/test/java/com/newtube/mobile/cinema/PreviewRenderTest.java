package com.newtube.mobile.cinema;

import android.app.Application;
import android.graphics.*;
import android.view.PixelCopy;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.nio.ByteBuffer;
import android.widget.SeekBar;
import android.widget.TextView;
import org.robolectric.shadows.ShadowSystemClock;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/** Native Skia rendering of the real preview views. A decoded test frame replaces the hardware surface. */
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, application = Application.class, qualifiers = "w800dp-h360dp-land-xhdpi")
public class PreviewRenderTest {
    @Test public void bothStylesKeepThePictureIntact() throws Exception {
        File folder = new File("../cinema/build/frames");
        File input = new File(folder,"tide.png");
        Bitmap frame = BitmapFactory.decodeFile(input.getAbsolutePath());
        if (frame == null) {
            frame = Bitmap.createBitmap(640,360,Bitmap.Config.ARGB_8888);
            frame.eraseColor(0xffec3388);
            Canvas canvas = new Canvas(frame);
            Paint p = new Paint();
            p.setColor(0xff11ccee);
            canvas.drawRect(320,0,640,360,p);
        }
        boolean movie = "1".equals(System.getenv("CINEMA_RENDER"));
        Process decode = null, encode = null;
        if (movie) {
            decode = new ProcessBuilder("ffmpeg","-loglevel","error","-i","../cinema/src/main/res/raw/tide.mp4",
                    "-pix_fmt","rgba","-f","rawvideo","-").redirectError(ProcessBuilder.Redirect.INHERIT).start();
            encode = new ProcessBuilder("ffmpeg","-loglevel","error","-y","-f","rawvideo","-s","1200x540",
                    "-r","30","-pix_fmt","rgba","-i","-","-c:v","libx264","-pix_fmt","yuv420p","-crf","18",
                    "-threads","2","-movflags","+faststart",new File(folder,"demo.mp4").getAbsolutePath())
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start();
            frame = Bitmap.createBitmap(960,540,Bitmap.Config.ARGB_8888);
        }
        String[] renders = movie ? new String[]{"liquid", "colour"}
                : new String[]{"liquid", "colour", "segments", "solid"};
        for (String render : renders) {
            int style = render.equals("liquid") ? 1 : 2;
            Cinema.prefs(RuntimeEnvironment.getApplication()).edit().putInt("style",style)
                    .putBoolean(Cinema.LED_SEGMENTS,render.equals("segments"))
                    .putBoolean("gradient",!render.equals("solid")).commit();
            try (var controller = Robolectric.buildActivity(CinemaPreview.class).create().start().visible()) {
                CinemaPreview activity = controller.get();
                FrameLayout root = ReflectionHelpers.getField(activity,"root");
                View video = ReflectionHelpers.getField(activity,"video");
                LightStrip strip = LightStrip.attach(root,video,() -> null, () -> false);
                int w = 1600, h = 720;
                for (int n=0;n<2;n++) {
                    root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                    root.layout(0,0,w,h);
                }
                assertEquals(1280, video.getWidth());
                assertTrue(video.isShown());
                ReflectionHelpers.callInstanceMethod(strip,"allocate");
                Bitmap capture = ReflectionHelpers.getField(strip,"capture");
                int width = movie ? 1200 : w, height = movie ? 540 : h;
                Bitmap output = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(output);
                canvas.scale((float) width / w,(float) height / h);
                Canvas thumb = new Canvas(capture);
                SeekBar bar = ReflectionHelpers.getField(activity,"bar");
                TextView clock = ReflectionHelpers.getField(activity,"clock");
                ByteBuffer inputBytes = ByteBuffer.allocate(frame.getByteCount());
                ByteBuffer outputBytes = ByteBuffer.allocate(output.getByteCount());
                for (int n=0;n<(movie ? 180 : 1);n++) {
                    int time = movie ? ((style-1)*180+n)*1000/30 : 2000;
                    if (movie) {
                        assertEquals(inputBytes.capacity(), decode.getInputStream()
                                .readNBytes(inputBytes.array(),0,inputBytes.capacity()));
                        inputBytes.clear();
                        frame.copyPixelsFromBuffer(inputBytes);
                        ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(33));
                    }
                    bar.setProgress(time);
                    clock.setText(time<10000 ? "0:0"+time/1000 : "0:"+time/1000);
                    thumb.drawBitmap(frame,null,new Rect(0,0,capture.getWidth(),capture.getHeight()),new Paint(Paint.FILTER_BITMAP_FLAG));
                    strip.onPixelCopyFinished(PixelCopy.SUCCESS);
                    output.eraseColor(0);
                    strip.draw(canvas);
                    if (!movie) assertNotEquals(output.getPixel(145,330),output.getPixel(w-145,330));
                    assertEquals(0,output.getPixel(width/2,height/2));
                    canvas.drawBitmap(frame,null,new Rect(160,0,1440,720),new Paint(Paint.FILTER_BITMAP_FLAG));
                    for (int i=2;i<root.getChildCount();i++) {
                        View control = root.getChildAt(i);
                        canvas.save();
                        canvas.translate(control.getLeft(),control.getTop());
                        control.draw(canvas);
                        canvas.restore();
                    }
                    if (movie) {
                        outputBytes.clear();
                        output.copyPixelsToBuffer(outputBytes);
                        encode.getOutputStream().write(outputBytes.array());
                    } else if (input.isFile()) {
                        try (FileOutputStream out = new FileOutputStream(new File(folder,
                                render + ".png"))) {
                            output.compress(Bitmap.CompressFormat.PNG,100,out);
                        }
                    }
                }
                strip.close();
                assertNull(strip.getParent());
            }
        }
        if (movie) {
            encode.getOutputStream().close();
            assertEquals(0,decode.waitFor());
            assertEquals(0,encode.waitFor());
        }
    }
}
