package com.euthopiar;

import android.app.Activity;
import android.content.Intent;
import androidx.media3.ui.PlayerView;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** The host installs both callbacks before entering the activity in its own process. */
public final class HostHooks {
    private HostHooks() {}
    public static Consumer<PlayerView> video = view -> {};
    public static BiConsumer<Activity, Intent> styles = (activity, intent) -> {};
}
