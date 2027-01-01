package com.euthopiar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.view.View;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.ui.PlayerView;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The host installs the bridges before entering the private My OTT process. */
public final class HostHooks {
    private HostHooks() {}
    public static final String OPTIONS = "myott_player_options";
    public static int studioFont;
    public interface Timeline {
        void draw(Canvas canvas, float width, float height, float density, float x,
                  float radius, boolean active, boolean glow, boolean motion);
    }
    public interface Decor {
        View create(Context context, int style);
    }
    public static java.util.function.BiFunction<Context,android.os.Bundle,Boolean> save = (context,changes) -> true;
    public static java.util.function.Function<Activity,View> hable;
    public static java.util.function.Function<Activity,View> stems;
    public static Supplier<AudioProcessor> stemProcessor;
    public static Runnable resetMix = () -> {};
    public static AudioProcessor[] audioChain(AudioProcessor input) {
        return stemProcessor == null ? new AudioProcessor[]{input}
                : new AudioProcessor[]{input, stemProcessor.get()};
    }
    public static Consumer<Activity> search = activity -> {};
    public static java.util.function.Function<Context,View> prism = View::new;
    public static Runnable pulse = () -> {};
    public static Consumer<PlayerView> video = view -> {};
    public static BiConsumer<androidx.media3.exoplayer.ExoPlayer,View> grade = (p,v) -> {};
    public static Consumer<Context> vision = c -> {};
    public static Consumer<Context> adaptive = c -> {};
    public static BiConsumer<Activity, Intent> styles = (activity, intent) -> {};
    public static Consumer<Context> refresh = context -> {};
    public static Supplier<Timeline> timeline = () -> null;
    public static Decor decor = (context, style) -> new View(context);
}
