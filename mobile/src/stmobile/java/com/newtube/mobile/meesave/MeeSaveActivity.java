package com.newtube.mobile.meesave;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.newtube.mobile.Profiles;
import com.newtube.mobile.downloads.DownloadRegistry;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.common.ThemeMode;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import com.newtube.mobile.ui.hable.HableViews;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.function.Consumer;

/** A link remains on device until the user chooses a provider and explicitly requests a save. */
public final class MeeSaveActivity extends Activity implements MeeSave.Listener, DownloadRegistry.Listener {
    private static final String[] MODES = {"auto", "audio", "mute"};
    private static final String[] THEMES = {"Follow MeeTube", "Midnight", "Light", "AMOLED black"};
    HableViews ui;
    MeeSave engine;
    private SharedPreferences prefs;
    private String profile;
    private DownloadRegistry nativeJobs;
    private HableViews.Choices tabs, routes, types;
    private LinearLayout root, cobaltOptions, destination;
    private EditText link;
    private TextView detected, save, health, check, setup;
    private ScrollView composer;
    private MeeSaveUiLibrary library;
    private MeeSaveUiOptions options;
    private int tab, mode, route;
    private boolean busy, started, configured;
    private String endpoint = "";
    private int probe;
    private final Runnable refreshNative = () -> { if (started) library.refresh(); };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!accessible()) { finish(); return; }
        profile = Profiles.file("");
        prefs = getSharedPreferences(Profiles.file("meesave_display"), MODE_PRIVATE);
        engine = MeeSave.instance(this);
        nativeJobs = DownloadRegistry.instance(this);
        int appearance = prefs.getInt("appearance", 0);
        if (appearance == 0) appearance = ThemeMode.isLight(this) ? 2 : 1;
        ui = new HableViews(this, new GlassTheme(appearance - 1, Glass.isSolid(), true, 1), false);
        var controller = androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(ui.theme.light);
        controller.setAppearanceLightNavigationBars(ui.theme.light);
        getWindow().setStatusBarColor(ui.theme.background);
        getWindow().setNavigationBarColor(ui.theme.background);
        FrameLayout stage = new FrameLayout(this);
        stage.setBackground(ui.theme.wallpaper());
        stage.setFitsSystemWindows(true);
        // Constrain before measuring. Resizing a desktop or split window must never draw a
        // frame at the old width, even when a tab animation or keyboard transition is active.
        root = new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int cap = dp(660);
                if (MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED || MeasureSpec.getSize(widthSpec) > cap)
                    widthSpec = MeasureSpec.makeMeasureSpec(cap, MeasureSpec.EXACTLY);
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.TOP);
        root.setPadding(dp(16), dp(10), dp(16), 0);
        stage.addView(root, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL));
        setContentView(stage);
        LinearLayout head = ui.box(false);
        TextView back = ui.button("‹", this::finish);
        back.setTextSize(26);
        back.setContentDescription("Back");
        head.addView(back);
        TextView title = ui.text("MeeSave", 24, ui.theme.ink);
        title.setTypeface(ui.strong);
        title.setAccessibilityHeading(true);
        ui.weight(head, title, 14);
        head.addView(ui.button("Style", this::appearance));
        ui.add(root, head, 0);
        tabs = ui.choices(new String[]{"Save", "Queue", "Library"}, this::hideKeyboard, this::page);
        ui.add(root, tabs, 14);
        composer = new ScrollView(this);
        composer.setVerticalScrollBarEnabled(false);
        LinearLayout content = ui.box(true);
        content.setPadding(0,dp(6),0,dp(28));
        composer.addView(content);
        root.addView(composer, new LinearLayout.LayoutParams(-1,0,1));
        mode = getIntent().getBooleanExtra(MeeSaveEntry.SONG, false) ? 1 : prefs.getInt("mode", 0);
        if (mode < 0 || mode >= MODES.length) mode = 0;
        compose(content);
        library = new MeeSaveUiLibrary(this, nativeJobs);
        root.addView(library, new LinearLayout.LayoutParams(-1,0,1));
        page(state == null ? getIntent().getIntExtra("meesave.page", 0) : state.getInt("page"));
        Draft draft = (Draft) getLastNonConfigurationInstance();
        if (draft != null && profile.equals(draft.profile())) {
            route = draft.route();
            mode = draft.mode();
            link.setText(draft.url());
            options.restore(draft.filename());
        } else link.setText(getIntent().getStringExtra(MeeSaveEntry.LINK));
        // No URL in recents, saved instance state or subsequent recreation.
        getIntent().removeExtra(MeeSaveEntry.LINK);
        render();
    }

    private record Draft(String profile, int route, int mode, String url, String filename) {}

    @Override public Object onRetainNonConfigurationInstance() {
        return link == null || !accessible() ? null :
                new Draft(profile, route, mode, link.getText().toString(), options.filename());
    }

    private boolean accessible() {
        return MeeSave.available(this) && !Profiles.needsUnlock(this)
                && (profile == null || profile.equals(Profiles.file("")));
    }
    @Override protected void onStart() {
        super.onStart();
        if (engine == null || !accessible()) { finish(); return; }
        started = true;
        nativeJobs.addListener(this);
        engine.observe(this);
    }
    @Override protected void onResume() {
        super.onResume();
        if (!accessible()) finish();
    }
    @Override protected void onStop() {
        if (started) {
            started = false;
            engine.remove(this);
            nativeJobs.removeListener(this);
            root.removeCallbacks(refreshNative);
        }
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("page", tab);
    }
    @Override public void onDownloadsChanged() {
        if (root != null && root.getHandler() != null && !root.getHandler().hasCallbacks(refreshNative)) {
            root.postDelayed(refreshNative, 120);
        }
    }
    @Override public void changed(List<MeeSave.Job> jobs) {
        if (!started || !accessible()) return;
        String latest = engine.endpoint();
        if (!configured || !endpoint.equals(latest)) {
            configured = true;
            endpoint = latest;
            probe++;
            health.setText(endpoint.isEmpty() ? "No instance connected" : endpoint);
            render();
        }
        library.jobs(jobs);
    }

    private void page(int value) {
        tab = value;
        tabs.select(tab);
        composer.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        library.setVisibility(tab == 0 ? View.GONE : View.VISIBLE);
        library.show(tab);
    }

    private void compose(LinearLayout content) {
        LinearLayout hero = card(content, true);
        heading(hero, "Save a link");
        LinearLayout input = ui.box(false);
        link = field("Public media link", 8192);
        link.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ui.weight(input, link, 0);
        TextView paste = ui.button("Paste", this::paste);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginStart(dp(8));
        input.addView(paste,p);
        ui.add(hero, input, 14);
        detected = note("");
        ui.add(hero, detected, 10);
        watch(link, text -> render());
        routes = ui.choices(new String[]{"MeeTube", "Cobalt"}, this::hideKeyboard, i -> { route = i; render(); });
        ui.add(hero, routes, 18);
        types = ui.choices(new String[]{"Video", "Audio", "Muted"}, this::hideKeyboard, i -> {
            mode = i;
            prefs.edit().putInt("mode", i).apply();
            render();
        });
        ui.add(hero, types, 8);
        save = ui.button("Save", this::submit);
        save.setSelected(true);
        save.setTypeface(ui.strong);
        ui.add(hero, save, 18);
        ui.add(content, note("Save public media only when you have permission. Files saved to shared storage are visible to other apps."), 12);
        destination = card(content, false);
        heading(destination, "Cobalt instance");
        health = note("Reading settings…");
        health.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(destination, health, 8);
        LinearLayout actions = ui.box(false);
        setup = ui.button("Configure", this::configure);
        ui.weight(actions, setup, 0);
        check = ui.button("Check status", this::check);
        ui.weight(actions, check, 8);
        ui.add(destination, actions, 14);
        cobaltOptions = card(content, false);
        heading(cobaltOptions, "Format & quality");
        options = new MeeSaveUiOptions(this, prefs, cobaltOptions);
    }

    static String platformLabel(String key) {
        if (key == null || key.isEmpty()) return "Cobalt";
        return switch (key) {
            case "youtube" -> "YouTube";
            case "twitter" -> "X / Twitter";
            case "tiktok" -> "TikTok";
            case "soundcloud" -> "SoundCloud";
            case "bsky" -> "Bluesky";
            case "vk" -> "VK";
            default -> Character.toUpperCase(key.charAt(0)) + key.substring(1);
        };
    }

    private void render() {
        String raw = link.getText().toString().trim();
        String platform = MeeSave.platform(raw);
        boolean nativeLink = MeeSaveEntry.youtubeId(raw) != null;
        boolean external = route == 1 || (!nativeLink && platform != null);
        String prompt = raw.isEmpty() ? "Paste a link or share one from another app."
                : platform == null ? "Use one public HTTPS link from a recognized service."
                : external ? platformLabel(platform) + (endpoint.isEmpty() ? "  ·  Set up your own instance below" : "  →  " + endpoint)
                : "YouTube  ·  Uses your MeeTube quality settings";
        detected.setText(prompt);
        routes.setVisibility(nativeLink ? View.VISIBLE : View.GONE);
        routes.select(external ? 1 : 0);
        types.setVisibility(platform != null ? View.VISIBLE : View.GONE);
        types.getChildAt(2).setVisibility(external ? View.VISIBLE : View.GONE);
        types.select(!external && mode == 2 ? 0 : mode);
        types.getChildAt(0).setContentDescription(external ? "Video or original images" : "Video");
        cobaltOptions.setVisibility(external ? View.VISIBLE : View.GONE);
        destination.setVisibility(!nativeLink || external ? View.VISIBLE : View.GONE);
        options.mode(mode);
        setup.setEnabled(configured);
        setup.setAlpha(configured ? 1f : .55f);
        check.setEnabled(!endpoint.isEmpty());
        check.setAlpha(check.isEnabled() ? 1 : .55f);
        save.setText(busy ? "Adding…" : external ? "Save with Cobalt" : nativeLink ? "Save with MeeTube" : "Save");
        save.setEnabled(!busy && platform != null && (external ? !endpoint.isEmpty() : nativeLink));
        save.setAlpha(save.isEnabled() ? 1f : .55f);
    }

    private void submit() {
        if (!accessible() || busy || !save.isEnabled()) return;
        hideKeyboard();
        String raw = link.getText().toString().trim();
        String id = MeeSaveEntry.youtubeId(raw);
        if (route == 0 && id != null) { MeeSaveEntry.nativePicker(this, id, mode == 1); return; }
        if (endpoint.isEmpty() || !engine.endpoint().equals(endpoint)) { message("Check your instance first."); return; }
        try {
            JSONObject request = options.request(MODES[mode]);
            busy = true;
            render();
            engine.enqueue(raw, request, options.filename(), error -> {
                if (isDestroyed() || isFinishing()) return;
                busy = false;
                if (error == null) {
                    link.setText("");
                    options.clearFilename();
                    route = 0;
                    page(1);
                } else message(error);
                render();
            });
        } catch (JSONException bad) { message("Use short language codes such as en or hi."); }
    }

    private void check() {
        String host = endpoint;
        int generation = ++probe;
        check.setEnabled(false);
        health.setText("Checking " + host);
        engine.health(status -> {
            if (!isDestroyed() && generation == probe) {
                health.setText(host + "\n" + status);
                check.setEnabled(true);
            }
        });
    }

    private void paste() {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        ClipData data = clipboard == null ? null : clipboard.getPrimaryClip();
        CharSequence text = data != null && data.getItemCount() == 1 ? data.getItemAt(0).getText() : null;
        String result = text != null ? MeeSaveEntry.extract(text.toString()) : null;
        if (result == null) { message("Copy one public HTTPS link first."); return; }
        link.setText(result);
        hideKeyboard();
    }

    private void configure() {
        if (!configured) return;
        LinearLayout form = ui.box(true);
        form.setPadding(dp(20),dp(8),dp(20),dp(20));
        form.setBackgroundColor(ui.theme.surface);
        EditText address = field("https://your-instance.example", 256);
        address.setText(endpoint);
        ui.add(form, address, 6);
        EditText key = field("API key or Bearer token", 1024);
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        key.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        key.setSaveEnabled(false);
        ui.add(form, key, 10);
        android.widget.CheckBox keep = new android.widget.CheckBox(this);
        if (engine.hasKey()) {
            keep.setChecked(true);
            keep.setText("Keep the saved key for this instance");
            keep.setTextColor(ui.theme.ink);
            keep.setMinHeight(dp(48));
            ui.add(form, keep, 8);
        }
        ui.add(form, note("Use an approved HTTPS server. It receives links only when you choose Save with Cobalt. Leave the address empty to disconnect." +
                (engine.hasKey() ? " A new key replaces the saved key. Changing servers forgets it." : "")), 12);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Cobalt instance").setView(scroll)
                .setNegativeButton(android.R.string.cancel, null).setPositiveButton("Save", null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(d -> key.setText(""));
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            v.setEnabled(false);
            engine.configure(address.getText().toString(), key.getText().toString(), keep.isChecked(), error -> {
                if (!dialog.isShowing() || isDestroyed()) return;
                v.setEnabled(true);
                if (error == null) {
                    probe++;
                    endpoint = engine.endpoint();
                    health.setText(endpoint.isEmpty() ? "No instance connected" : endpoint);
                    render();
                    dialog.dismiss();
                } else message(error);
            });
        });
    }

    private void appearance() {
        new AlertDialog.Builder(this).setTitle("Appearance").setSingleChoiceItems(THEMES,
                prefs.getInt("appearance",0), (d, i) -> {
                    d.dismiss();
                    prefs.edit().putInt("appearance",i).apply();
                    recreate();
                }).show();
    }

    int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private void hideKeyboard() {
        getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(root.getWindowToken(), 0);
        root.clearFocus();
    }
    LinearLayout card(LinearLayout container, boolean hero) {
        LinearLayout box = ui.box(true);
        box.setPadding(dp(18),dp(18),dp(18),dp(18));
        box.setBackground(ui.pane(26,hero));
        ui.add(container,box,14);
        return box;
    }
    void heading(LinearLayout panel, String name) {
        TextView title = ui.text(name,19,ui.theme.ink);
        title.setTypeface(ui.strong);
        title.setAccessibilityHeading(true);
        ui.add(panel, title, 0);
    }
    TextView note(String line) {
        TextView text = ui.text(line,14,ui.theme.secondary);
        text.setLineSpacing(dp(2),1f);
        return text;
    }
    EditText field(String hint, int limit) {
        EditText field = new EditText(this);
        field.setBackground(ui.pane(20,false));
        field.setPadding(dp(14),dp(10),dp(14),dp(10));
        field.setTextSize(15);
        field.setMinHeight(dp(52));
        field.setTypeface(ui.body);
        field.setTextColor(ui.theme.ink);
        field.setHintTextColor(ui.theme.secondary);
        field.setHint(hint);
        field.setSingleLine();
        field.setSaveEnabled(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        return field;
    }
    static void watch(EditText view, Consumer<String> listener) {
        view.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int i,int n,int end) {}
            public void afterTextChanged(Editable s) { listener.accept(s.toString()); }
            public void onTextChanged(CharSequence s,int i,int before,int count) {}
        });
    }
    void message(String error) {
        if (error != null && !isDestroyed()) Toast.makeText(this, error, Toast.LENGTH_LONG).show();
    }
}
