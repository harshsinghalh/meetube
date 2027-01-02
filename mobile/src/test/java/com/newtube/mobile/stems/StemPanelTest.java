package com.newtube.mobile.stems;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.SeekBar;
import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import com.newtube.mobile.ui.meetune.MeeTuneEq;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, application = android.app.Application.class, qualifiers = "w360dp-h750dp-port-mdpi")
public class StemPanelTest {
    @After public void clean() {
        MeeTuneEq.setPlaying(false);
        for (int i = 0; i < 3; i++) StemPanel.reset(i);
    }

    private static void collect(View v, List<SeekBar> out) {
        if (v instanceof SeekBar bar) out.add(bar);
        if (v instanceof ViewGroup group)
            for (int i=0; i<group.getChildCount(); i++) collect(group.getChildAt(i), out);
    }

    private static void capture(View root) throws Exception {
        String dir = System.getenv("JOI_CAPTURES");
        if (dir == null) return;
        root.measure(View.MeasureSpec.makeMeasureSpec(344,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(740, View.MeasureSpec.AT_MOST));
        root.layout(0,0,root.getMeasuredWidth(),root.getMeasuredHeight());
        Bitmap image = Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(image));
        try (FileOutputStream file = new FileOutputStream(dir+"/stemfusion-panel.png")) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,file));
        } finally { image.recycle(); }
    }

    @Test public void mixerOutputHonorsScopeAndBypassesUnsupportedFormats() throws Exception {
        try (var host = Robolectric.buildActivity(Activity.class).setup()) {
            Activity a = host.get();
            StemPanel.button(a, StemPanel.TUNE).performClick();
            Dialog dialog = ShadowDialog.getLatestDialog();
            View sheet = dialog.getWindow().getDecorView().findViewById(android.R.id.content);
            List<SeekBar> sliders = new ArrayList<>();
            collect(sheet, sliders);
            assertEquals(4, sliders.size());
            for (SeekBar slider : sliders) slider.setProgress(30);
            capture(sheet);
            dialog.dismiss();
            assertEquals(StemMix.ALL, StemPanel.levels(StemPanel.TUBE));
            assertEquals(StemMix.ALL, StemPanel.levels(StemPanel.OTT));
            assertEquals(0x1e1e1e1e, StemPanel.levels(StemPanel.TUNE));
            StemAudio stereo = new StemAudio(false);
            StemAudio ott = new StemAudio(true);
            for (StemAudio p : new StemAudio[]{stereo,ott}) {
                for (int channels : new int[]{1,6}) assertSame(AudioProcessor.AudioFormat.NOT_SET,
                        p.configure(new AudioProcessor.AudioFormat(48000,channels,C.ENCODING_PCM_16BIT)));
                assertSame(AudioProcessor.AudioFormat.NOT_SET,
                        p.configure(new AudioProcessor.AudioFormat(48000,2,C.ENCODING_PCM_FLOAT)));
                p.configure(new AudioProcessor.AudioFormat(48000,2,C.ENCODING_PCM_16BIT));
                p.flush();
            }
            MeeTuneEq.setPlaying(true);
            assertEquals(3000,render(stereo),1);
            assertEquals(10000,render(ott));
            MeeTuneEq.setPlaying(false);
            assertEquals(10000,render(stereo));
            stereo.reset();
            ott.reset();
        }
    }

    private static int render(StemAudio p) {
        ByteBuffer pcm = ByteBuffer.allocateDirect(8192*4).order(ByteOrder.nativeOrder());
        while (pcm.hasRemaining()) pcm.putShort((short)10000);
        pcm.flip();
        p.queueInput(pcm);
        ByteBuffer result = p.getOutput();
        assertEquals(pcm.capacity(),result.remaining());
        assertFalse(pcm.hasRemaining());
        return result.getShort(result.limit()-2);
    }
}
