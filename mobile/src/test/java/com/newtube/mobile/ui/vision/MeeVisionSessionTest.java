package com.newtube.mobile.ui.vision;

import android.app.Application;
import android.os.Looper;
import android.view.TextureView;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Test the production binding and session lifecycle. The stub does not decode or draw. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class MeeVisionSessionTest {
    private static Tracks tracks(String mime,ColorInfo color){
        Format format=new Format.Builder().setSampleMimeType(mime).setColorInfo(color).build();
        return new Tracks(Collections.singletonList(new Tracks.Group(new TrackGroup(format),false,
            new int[]{C.FORMAT_HANDLED},new boolean[]{true})));
    }
    private static final class Stream implements InvocationHandler {
        final ExoPlayer player=(ExoPlayer)Proxy.newProxyInstance(ExoPlayer.class.getClassLoader(),new Class<?>[]{ExoPlayer.class},this);
        Tracks current=Tracks.EMPTY;
        MediaItem item=MediaItem.fromUri("content://fixture/video");
        final List<String> calls=new ArrayList<>();
        Player.Listener listener;
        VisionEffect grade;
        @Override public Object invoke(Object p,Method method,Object[] args){
            switch(method.getName()){
                case "hashCode":return System.identityHashCode(p);
                case "equals":return p==args[0];
                case "getApplicationLooper":return Looper.getMainLooper();
                case "getCurrentMediaItem":return item;
                case "getCurrentTracks":return current;
                case "getTrackSelectionParameters":return TrackSelectionParameters.DEFAULT;
                case "getPlaybackState":return Player.STATE_READY;
                case "getRendererCount":return 0;
                case "isPlaying":return false;
                case "setVideoEffects":grade=(VisionEffect)((List<?>)args[0]).get(0);calls.add("grade");break;
                case "stop":case "prepare":calls.add(method.getName());break;
                case "addListener":listener=(Player.Listener)args[0];break;
                case "removeListener":listener=null;break;
            }
            return null;
        }
        void select(Tracks next){current=next;listener.onTracksChanged(next);}
    }
    private final Application app=RuntimeEnvironment.getApplication();
    private void flush()throws Exception{
        for(int i=0;i<3;i++){
            GradeStore.io.submit(()->{}).get(15,TimeUnit.SECONDS);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
    }
    @Test public void protectedHdrWideAndAudioNeverInitialize()throws Exception{
        Look v=new Look();v.enabled=v.adaptive=true;
        GradeStore.save(app,v);
        Stream s=new Stream();
        Vision.bind(s.player,new TextureView(app));flush();
        try{
            for(Tracks item:new Tracks[]{Tracks.EMPTY,tracks(MimeTypes.AUDIO_AAC,null),
                tracks(MimeTypes.VIDEO_DOLBY_VISION,null),
                tracks(MimeTypes.VIDEO_H265,new ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_ST2084).build()),
                tracks(MimeTypes.VIDEO_H265,new ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_HLG).build()),
                tracks(MimeTypes.VIDEO_H265,new ColorInfo.Builder().setColorSpace(C.COLOR_SPACE_BT2020).build()),
                tracks(MimeTypes.VIDEO_H265,new ColorInfo.Builder().setLumaBitdepth(10).build())}){
                s.select(item);flush();assertTrue(s.calls.isEmpty());
            }
            s.item=s.item.buildUpon().setDrmConfiguration(new MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).build()).build();
            s.select(tracks(MimeTypes.VIDEO_H264,null));flush();
            assertTrue(s.calls.isEmpty());assertTrue(Vision.diagnostics().contains("Protected"));
        }finally{Vision.end(s.player);}
    }
    @Test public void repeatedTracksSurfaceReplacementReleaseAndIsolation()throws Exception{
        Look v=new Look();v.enabled=v.adaptive=v.split=true;
        GradeStore.save(app,v);
        Stream first=new Stream(),second=new Stream();
        TextureView surface=new TextureView(app);
        Vision.bindRaw(first.player,surface);Vision.bind(second.player,surface);flush();
        Tracks sdr=tracks(MimeTypes.VIDEO_H264,ColorInfo.SDR_BT709_LIMITED);
        try{
            first.select(sdr);first.select(Tracks.EMPTY);flush();
            assertTrue(first.calls.isEmpty());
            first.select(sdr);flush();
            assertEquals(Arrays.asList("stop","grade","prepare"),first.calls);
            assertTrue(second.calls.isEmpty());
            for(int i=0;i<500;i++){
                first.select(sdr);
                first.listener.onIsPlayingChanged(i%2==0);
                first.listener.onPositionDiscontinuity(null,null,Player.DISCONTINUITY_REASON_SEEK);
                if(i%25==0)Vision.bindRaw(first.player,new TextureView(app));
            }
            flush();
            assertEquals(3,first.calls.size());
            assertFalse(first.grade.blocked);assertTrue(first.grade.split);
            first.select(Tracks.EMPTY);assertTrue(first.grade.blocked);
            second.select(sdr);
            Vision.end(second.player);flush();
            assertTrue(second.calls.isEmpty());
        }finally{Vision.end(first.player);Vision.end(second.player);}
        assertNull(first.listener);assertTrue(Vision.diagnostics().contains("No local"));
    }
}
