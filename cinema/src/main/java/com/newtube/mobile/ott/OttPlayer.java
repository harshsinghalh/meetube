package com.newtube.mobile.ott;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import com.newtube.mobile.cinema.LightStrip;
import com.newtube.mobile.cinema.SakugaLayer;
import com.newtube.mobile.cinema.SakugaMotion;
import com.newtube.mobile.ui.common.HighRefresh;
import com.newtube.mobile.ui.hable.Hable;
import com.newtube.mobile.ui.hable.Command;

/** Local documents and consented streams have separate data sources. No shared player singleton. */
public class OttPlayer extends Activity {
    static final String[] LABELS = {"English","Off","Stream default","Hindi","Spanish","French","Tamil",
            "Telugu","Malayalam","Kannada","Bengali","Marathi","Punjabi","Gujarati","Urdu","German",
            "Japanese","Korean","Chinese","Portuguese","Italian","Russian","Arabic","Turkish","Indonesian","Thai","Vietnamese"};
    static final String[] LANGUAGES = {"en","off","auto","hi","es","fr","ta","te","ml","kn","bn","mr",
            "pa","gu","ur","de","ja","ko","zh","pt","it","ru","ar","tr","id","th","vi"};
    private FrameLayout screen;
    private PlayerView view;
    private ExoPlayer engine;
    private OttStore store;
    private OttStore.Entry document;
    private StreamRequest request;
    private LightStrip lights;
    private boolean approved, play = true;
    private long position;
    private AlertDialog failure;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new OttStore(this);
        if (this instanceof StreamReceiver) {
            request = StreamRequest.read(getIntent());
            if (request == null) { finish(); return; }
        } else {
            document = store.find(getIntent().getData());
            if (document == null) { finish(); return; }
            position = document.finished() ? 0 : document.position;
            approved = true;
        }
        if (state != null) {
            position = state.getLong("time",position);
            play = state.getBoolean("play",true);
            approved |= state.getBoolean("approved");
        }
        screen = new FrameLayout(this);
        screen.setBackgroundColor(Color.BLACK);
        view = new PlayerView(this);
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        view.setShowSubtitleButton(true);
        view.setShowNextButton(false);
        view.setShowPreviousButton(false);
        view.setControllerShowTimeoutMs(3000);
        OttControls.install(view,store.settings);
        screen.addView(view,new FrameLayout.LayoutParams(-1,-1));
        TextView close = new TextView(this);
        close.setText("‹   My OTT");
        close.setContentDescription("Close video");
        close.setTextColor(Color.WHITE);
        close.setTextSize(16);
        close.setBackgroundColor(0xaa101018);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v -> finish());
        float dp = getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int)(112*dp),(int)(48*dp),Gravity.TOP|Gravity.START);
        lp.leftMargin = lp.topMargin = (int)(12*dp);
        screen.addView(close,lp);
        View assistant=Hable.shortcut(this);
        FrameLayout.LayoutParams ask=new FrameLayout.LayoutParams(Math.round(48*dp),Math.round(48*dp),
                Gravity.TOP|Gravity.END);
        ask.setMarginEnd(Math.round(12*dp));
        ask.topMargin=lp.topMargin;
        screen.addView(assistant,ask);
        view.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)visibility -> {
            close.setVisibility(visibility);
            assistant.setVisibility(visibility);
        });
        setContentView(screen);
        if (!approved) {
            new AlertDialog.Builder(this).setTitle("Play in My OTT?")
                    .setMessage(request.title+"\n\nSource  "+request.uri.getScheme()+"://"+request.uri.getHost()
                            +"\n\nOnly continue if you trust this source.")
                    .setPositiveButton("Play",(d,i) -> { approved = true; startVideo(); })
                    .setNegativeButton(android.R.string.cancel,(d,i) -> finish())
                    .setOnCancelListener(d -> finish()).show();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        HighRefresh.applyIndependent(this,store.settings.getBoolean("refresh",true));
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(),screen);
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsetsCompat.Type.systemBars());
        if (approved && failure == null) startVideo();
    }

    private void startVideo() {
        if (engine != null || isFinishing()) return;
        ExoPlayer.Builder builder = new ExoPlayer.Builder(this);
        MediaItem.Builder item = new MediaItem.Builder();
        if (request != null) {
            // HTTP-only factory also rejects file/content URIs nested in remote playlists.
            DefaultHttpDataSource.Factory network = new DefaultHttpDataSource.Factory()
                    .setDefaultRequestProperties(request.headers);
            builder.setMediaSourceFactory(new DefaultMediaSourceFactory(network));
            item.setUri(request.uri).setMimeType(request.mime);
        } else item.setUri(document.uri);
        engine = builder.build();
        int index = store.settings.getInt("captions",0);
        String preferred = LANGUAGES[index < 0 || index >= LANGUAGES.length ? 0 : index];
        var tracks = engine.getTrackSelectionParameters().buildUpon();
        if ("off".equals(preferred)) tracks.setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT,true);
        else if (!"auto".equals(preferred)) tracks.setPreferredTextLanguage(preferred);
        engine.setTrackSelectionParameters(tracks.build());
        engine.setAudioAttributes(AudioAttributes.DEFAULT,true);
        engine.setHandleAudioBecomingNoisy(true);
        view.setPlayer(engine);
        View surface = view.getVideoSurfaceView();
        if (surface instanceof SurfaceView) {
            lights = LightStrip.attach(screen,surface,() -> ((SurfaceView)surface).getHolder().getSurface(),
                    () -> null,engine::isPlaying,store.settings);
        }
        SakugaLayer.open(screen,store.settings);
        engine.addListener(new Player.Listener() {
            @Override public void onPlayWhenReadyChanged(boolean playing, int reason) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
                        && engine != null && engine.getPlaybackState() == Player.STATE_READY
                        && store.settings.getBoolean("motion",true) && store.settings.getBoolean("transport",true)) {
                    SakugaMotion.tap(view.findViewById(androidx.media3.ui.R.id.exo_play_pause));
                }
            }
            @Override public void onPositionDiscontinuity(Player.PositionInfo old, Player.PositionInfo now, int reason) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK && store.settings.getBoolean("motion",true)
                        && store.settings.getBoolean("seek",true)) SakugaMotion.seek(screen,now.positionMs > old.positionMs,store.settings);
            }
            @Override public void onPlayerError(PlaybackException error) {
                if (isFinishing() || isDestroyed() || engine == null || failure != null) return;
                failure = new AlertDialog.Builder(OttPlayer.this).setTitle("Video unavailable")
                        .setMessage(document != null ? "Check the file is still available or add it again."
                                : "Try the original player for expired, sign-in or DRM-protected streams.")
                        .setPositiveButton("Retry",(d,i) -> { failure = null; if (engine != null) { engine.prepare(); engine.play(); } else startVideo(); })
                        .setNegativeButton("Close",(d,i) -> finish()).setOnCancelListener(d -> finish()).show();
            }
        });
        engine.setMediaItem(item.build(),position);
        engine.setPlayWhenReady(play);
        engine.prepare();
    }

    // A local file or approved external stream owns its own transport. Never
    // fall through to another player's controls or skip the consent dialog.
    public String hableSession() {
        return approved && engine!=null && failure==null ? "local/"+System.identityHashCode(engine) : null;
    }

    public String hableCommand(Command action) {
        if(hableSession()==null) return "Player unavailable";
        switch(action.kind){
            case PLAY:
                if(engine.getPlaybackState()==Player.STATE_ENDED)engine.seekToDefaultPosition();
                engine.play();return "Play";
            case PAUSE: engine.pause();return "Paused";
            case SEEK: case ABSOLUTE:
                if(!engine.isCurrentMediaItemSeekable() || engine.getDuration()<=0)return "Seeking unavailable";
                engine.seekTo(action.target(engine.getCurrentPosition(),engine.getDuration()));
                return "Position updated";
            case SPEED: engine.setPlaybackSpeed(action.amount/100f);return "Speed "+(action.amount/100f)+"×";
            case CAPTIONS: case AUDIO:
                boolean text=action.kind==Command.Kind.CAPTIONS;
                int type=text?androidx.media3.common.C.TRACK_TYPE_TEXT:androidx.media3.common.C.TRACK_TYPE_AUDIO;
                var params=engine.getTrackSelectionParameters().buildUpon().clearOverridesOfType(type);
                if(text && action.amount<0){
                    engine.setTrackSelectionParameters(params.setTrackTypeDisabled(type,true).build());
                    return "Captions off";
                }
                for(var group:engine.getCurrentTracks().getGroups()){
                    if(group.getType()!=type)continue;
                    for(int i=0;i<group.length;i++){
                        if(!group.isTrackSupported(i) || !action.matchesLanguage(group.getTrackFormat(i).language))continue;
                        var override=new androidx.media3.common.TrackSelectionOverride(group.getMediaTrackGroup(),i);
                        engine.setTrackSelectionParameters(params.setTrackTypeDisabled(type,false).setOverrideForType(override).build());
                        return text?"Captions on":"Audio updated";
                    }
                }
                return "Track unavailable";
            default: return "Unavailable in this player";
        }
    }

    private void snapshot() {
        if (engine == null) return;
        play = engine.getPlayWhenReady();
        if (engine.getPlaybackState() == Player.STATE_IDLE) return;
        position = Math.max(0,engine.getCurrentPosition());
        long duration = engine.getDuration();
        if (duration > 0 && engine.getPlaybackState() == Player.STATE_ENDED) position = duration;
        if (document != null && duration > 0 && store.find(document.uri) != null)
            store.put(new OttStore.Entry(document.uri,document.title,position,duration));
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        snapshot();
        out.putLong("time",position);
        out.putBoolean("play",play);
        out.putBoolean("approved",approved);
        super.onSaveInstanceState(out);
    }

    @Override protected void onStop() {
        snapshot();
        if (screen != null) SakugaLayer.close(screen);
        if (lights != null) { lights.close(); lights = null; }
        if (engine != null) {
            view.setPlayer(null);
            engine.release();
            engine = null;
        }
        super.onStop();
    }
}
