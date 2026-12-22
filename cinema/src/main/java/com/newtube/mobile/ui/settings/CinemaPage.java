package com.newtube.mobile.ui.settings;

import android.content.Context;
import android.content.SharedPreferences;

import com.newtube.mobile.cinema.Cinema;

import java.util.ArrayList;
import java.util.List;

final class CinemaPage {
    static final String ID = "cinema";
    static final String TITLE = "Cinema";
    private final SharedPreferences prefs;
    private final List<SettingsRow> rows = new ArrayList<>();

    private CinemaPage(Context context) {
        prefs = Cinema.prefs(context);
        rows.add(SettingsRow.note(Cinema.capabilities(context)));
        rows.add(SettingsRow.action("Play lighting test", "12 seconds · offline · includes a brief flash",
                page -> page.startActivity(new android.content.Intent(page.requireContext(),
                        com.newtube.mobile.cinema.CinemaPreview.class))));
        toggle("safe", "Use original player", "Suspend all Cinema effects without losing your choices.", false);
        rows.add(SettingsRow.header("Side lighting"));
        toggle("edges", "Match video colours", "Light the space beside a landscape video. Pinch in to fit if zoom hides the sides.", true);
        toggle("left", "Left edge", null, true);
        toggle("right", "Right edge", null, true);
        toggle("gradient", "Gradient", "Blend colours smoothly along each edge. Turn off for one colour per side.", true);
        toggle(Cinema.LED_SEGMENTS, "LED segments", "Show 32 separate blocks per side. Leave off for continuous light.", false);
        toggle("corners", "Corner glow", "Bring out the light at the top and bottom.", true);
        toggle("sparkle", "Sparkles", "Small glints follow bright colours.", false);
        toggle("brightness", "Adaptive brightness", "Soften the glow in bright scenes.", true);
        toggle("cuts", "Detect scene changes", "Follow hard cuts quickly and soften flashes.", true);
        choice("falloff", "Light falloff", 2, "Uniform", "Gentle", "Natural", "Steep");
        choice("strength", "Intensity", 3, "25%", "50%", "75%", "100%");
        choice("colour", "Saturation", 2, "Muted", "Natural", "Vivid", "Rich");
        choice("smooth", "Transition", 1, "Quick", "Smooth", "Slow");
        choice("performance", "Sampling", 0, "Automatic", "Battery saver", "Balanced", "Performance", "Ultra");
        choice("precision", "Colour precision", 0, "Automatic", "8-bit compatible");
        rows.add(SettingsRow.note("Lighting pauses with the player. Power saving and heat reduce sampling. "
                + "Wide colour depends on the Android rendering path. Reopen the player to refresh its style."));
        rows.add(SettingsRow.header("Sakuga UI"));
        choice("style", "Player style", 1, "Original", "Liquid Glass", "Colour Glass");
        toggle("motion", "Animate controls", "Follows Android’s reduced motion setting.", true);
        toggle("transport", "Playback controls", null, true);
        toggle("seek", "Seek gestures and scrubbing", null, true);
        toggle("buttons", "Buttons and menus", null, true);
        toggle("reaction", "Likes and subscriptions", null, true);
        toggle("navigation", "Navigation and cards", null, true);
        toggle("switches", "Settings and switches", null, true);
        toggle("levels", "Volume and brightness", null, true);
        toggle("loading", "Buffering indicator", null, true);
        toggle("particles", "Sakuga particles", "Show sparks, puffs and speed lines in the player.", true);
        toggle("words", "English sound words", "Add comic lettering to player reactions.", true);
        choice("tempo", "Button animation speed", 1, "0.75×", "1×", "1.5×");
        rows.add(SettingsRow.note("Updates come from harshsinghalh/meetube. The original MeeTube app installs separately."));
    }

    private void toggle(String key, String title, String detail, boolean initial) {
        rows.add(SettingsRow.toggle(title, detail, () -> prefs.getBoolean(key, initial),
                on -> prefs.edit().putBoolean(key, on).apply()));
    }

    private void choice(String key, String title, int initial, String... labels) {
        SettingsRow.Choice<Integer> row = SettingsRow.choice(title);
        for (int i = 0; i < labels.length; i++) row.option(labels[i], i);
        rows.add(row.bind(() -> prefs.getInt(key, initial), n -> prefs.edit().putInt(key, n).apply()));
    }

    static SettingsPages.Page build(Context context) {
        return new SettingsPages.Page(TITLE, new CinemaPage(context).rows);
    }
}
