package com.newtube.mobile.meesave;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.newtube.mobile.ui.hable.HableViews;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;

/** Preferences contain only rendering and format choices. A link and its filename are never defaults. */
final class MeeSaveUiOptions {
    private final MeeSaveActivity owner;
    private final HableViews ui;
    private final SharedPreferences prefs;
    private final LinearLayout pane;
    private final EditText name, dub, captions;
    private final java.util.Map<String, android.view.View> controls = new java.util.HashMap<>();
    private final String[][] fields = {
            {"videoQuality","Resolution","1080","max","4320","2160","1440","720","480","360","240","144"},
            {"audioFormat","Audio format","mp3","best","ogg","opus","wav"},
            {"audioBitrate","Bitrate (kbps)","128","320","256","96","64","8"},
            {"filenameStyle","File naming","classic","pretty","basic","nerdy"},
            {"localProcessing","Process on device","disabled","preferred"},
            {"youtubeVideoCodec","YouTube codec","h264","vp9","av1"},
            {"youtubeVideoContainer","YouTube container","auto","mp4","webm","mkv"}
    };
    private final String[][] flags = {
            {"disableMetadata","Remove metadata"}, {"convertGif","Restore GIF animations (.gif)"},
            {"allowH265","Allow H.265"}, {"tiktokFullAudio","Full TikTok audio"},
            {"youtubeHLS","YouTube HLS (legacy servers only)"}, {"youtubeBetterAudio","Prefer better YouTube audio"}
    };

    MeeSaveUiOptions(MeeSaveActivity activity, SharedPreferences prefs, LinearLayout pane) {
        this.owner = activity;
        this.prefs = prefs;
        this.pane = pane;
        ui = owner.ui;
        for (int i = 0; i < 3; i++) picker(fields[i]);
        TextView expand = ui.button("More options", () -> {});
        ui.add(pane, expand, 8);
        LinearLayout extra = ui.box(true);
        extra.setVisibility(android.view.View.GONE);
        expand.setOnClickListener(v -> {
            boolean show = extra.getVisibility() != android.view.View.VISIBLE;
            extra.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE);
            expand.setText(show ? "Fewer options" : "More options");
        });
        ui.add(pane, extra, 6);
        name = owner.field("Filename for this download", 100);
        ui.add(extra, name, 4);
        for (int i = 3; i < fields.length; i++) picker(extra, fields[i]);
        ui.add(extra, owner.note("Local processing can merge compatible tracks without re-encoding. Other formats may need the server."), 10);
        dub = language(extra, "YouTube dub", "youtubeDubLang");
        captions = language(extra, "Subtitle", "subtitleLang");
        for (String[] flag : flags) {
            var sw = ui.switchControl(flag[1], enabled(flag[0]),
                    on -> prefs.edit().putBoolean(flag[0], on).apply());
            controls.put(flag[0], sw);
            ui.add(extra, sw, 2);
        }
    }

    private EditText language(LinearLayout box, String title, String key) {
        EditText input = owner.field(title + " language (en, hi…)", 8);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setText(prefs.getString(key, ""));
        controls.put(key, input);
        ui.add(box, input, 10);
        return input;
    }

    private boolean enabled(String key) { return prefs.getBoolean(key, key.equals("convertGif")); }
    private void picker(String[] field) { picker(pane, field); }
    private void picker(LinearLayout panel, String[] field) {
        String[] options = Arrays.copyOfRange(field, 2, field.length);
        TextView row = ui.button(label(field), () -> {});
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setOnClickListener(v -> new AlertDialog.Builder(owner).setTitle(field[1])
                .setSingleChoiceItems(options, Arrays.asList(options).indexOf(value(field)), (dialog, index) -> {
                    prefs.edit().putString(field[0], options[index]).apply();
                    row.setText(label(field));
                    dialog.dismiss();
                }).setNegativeButton(android.R.string.cancel, null).show());
        controls.put(field[0],row);
        ui.add(panel, row, 7);
    }

    private String value(String[] field) {
        String value = prefs.getString(field[0], field[2]);
        for (int i = 2; i < field.length; i++) if (field[i].equals(value)) return value;
        return field[2];
    }

    private String label(String[] field) {
        String value = value(field);
        if (field[0].equals("videoQuality")) value = value.equals("max") ? "Highest" : value + "p";
        return field[1] + "   ·   " + value + "   ›";
    }

    private static boolean applies(String key, String mode) {
        return switch (key) {
            case "videoQuality","youtubeVideoCodec","youtubeVideoContainer","allowH265","convertGif" -> !mode.equals("audio");
            case "audioFormat","audioBitrate","youtubeDubLang","youtubeBetterAudio" -> !mode.equals("mute");
            case "tiktokFullAudio" -> mode.equals("audio");
            default -> true;
        };
    }
    void mode(int mode) {
        String type = mode == 1 ? "audio" : mode == 2 ? "mute" : "auto";
        controls.forEach((key,view) -> view.setVisibility(applies(key,type) ?
                android.view.View.VISIBLE : android.view.View.GONE));
    }

    void restore(String value) { name.setText(value); }
    String filename() { return name.getText().toString().trim(); }
    void clearFilename() { name.setText(""); }

    JSONObject request(String mode) throws JSONException {
        JSONObject json = new JSONObject().put("downloadMode", mode);
        for (String[] field : fields) {
            if (!applies(field[0],mode)) continue;
            json.put(field[0], value(field));
        }
        for (String[] flag : flags) if (applies(flag[0],mode)) json.put(flag[0], enabled(flag[0]));
        addLanguage(json, "subtitleLang", captions);
        if (applies("youtubeDubLang",mode)) addLanguage(json, "youtubeDubLang", dub);
        return json;
    }

    private void addLanguage(JSONObject json, String key, EditText input) throws JSONException {
        String value = input.getText().toString().trim();
        if (!value.isEmpty() && !value.matches("[a-zA-Z0-9-]{2,8}"))
            throw new JSONException("Use a short language code such as en or hi.");
        prefs.edit().putString(key, value).apply();
        if (!value.isEmpty()) json.put(key, value);
    }
}
