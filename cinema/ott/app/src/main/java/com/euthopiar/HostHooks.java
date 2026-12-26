package com.euthopiar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.view.View;
import androidx.media3.ui.PlayerView;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The host installs the bridges before entering the private My OTT process. */
public final class HostHooks {
    private HostHooks() {}
    public static final String OPTIONS = "myott_player_options";
    public interface Timeline {
        void draw(Canvas canvas, float width, float height, float density, float x,
                  float radius, boolean active, boolean glow, boolean motion);
    }
    public interface Decor {
        View create(Context context, int style);
    }
    public static java.util.function.BiFunction<Context,android.os.Bundle,Boolean> save = (context,changes) -> true;
    public static Consumer<Activity> search = activity -> {};
    public static Consumer<PlayerView> video = view -> {};
    public static BiConsumer<Activity, Intent> styles = (activity, intent) -> {};
    public static Consumer<Context> refresh = context -> {};
    public static Supplier<Timeline> timeline = () -> null;
    public static Decor decor = (context, style) -> new View(context);
}
