package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.TextView;
import org.json.JSONException;
import org.json.JSONObject;

/** An editor snapshot. Never mutate preferences during preview or while dragging a slider. */
public final class JoiStyle {
    static final String DEFAULT = "joi_default_design";
    static final String[] FONTS = {"Default","Rounded","Serif","Mono","Condensed","Script","Black","Light"};
    static final String[] FAMILIES = {"sans-serif","sans-serif-medium","serif","monospace",
            "sans-serif-condensed","cursive","sans-serif-black","sans-serif-light"};
    private final JSONObject data;
    JoiStyle() { this(null); }
    JoiStyle(String source) {
        JSONObject parsed;
        try { parsed = source == null ? new JSONObject() : new JSONObject(source); }
        catch (JSONException invalid) { parsed = new JSONObject(); }
        data = parsed;
    }
    @Override public String toString() { return data.toString(); }
    static String key(String id) { return id == null ? DEFAULT : "joi_design:" + id; }
    static JoiStyle read(Context c, String id) {
        SharedPreferences p = MeeTune.prefs(c);
        return new JoiStyle(p.getString(key(id), p.getString(DEFAULT,null)));
    }
    public static JoiStyle playing(Context c, String video) { return read(c, Joi.page(c,video)); }
    void save(Context c, String id, boolean defaults, boolean inherit) {
        SharedPreferences p = MeeTune.prefs(c);
        SharedPreferences.Editor edit = p.edit();
        if (defaults || id == null) {
            JoiStyle reusable = new JoiStyle(toString());
            reusable.put("title",null);
            reusable.put("logo",null);
            reusable.put("useLogo",null);
            edit.putString(DEFAULT,reusable.toString());
        }
        if (id != null) {
            if (inherit) edit.remove(key(id));
            else edit.putString(key(id),toString());
        }
        edit.putLong("joi_revision",p.getLong("joi_revision",0)+1).apply();
    }
    String string(String key) { return data.optString(key,""); }
    int get(String key) { return data.optInt(key,0); }
    int range(String key,int min,int max) { return Math.max(min,Math.min(max,get(key))); }
    void put(String key,Object value) {
        try { data.put(key,value); } catch (JSONException e) { throw new IllegalArgumentException(e); }
    }
    int color(int role,int fallback) {
        int c=get("c"+role);
        return c == 0 ? fallback : c | Color.BLACK;
    }
    boolean showTitle(Context c,boolean noStrip) {
        if (get("visibility")==2) return false;
        return noStrip || Joi.Option.TITLE.on(c) || get("visibility")==1 || !string("title").isEmpty()
                || get("c0")!=0 || get("f0")!=0 || get("size")!=0 || get("wrap")!=0
                || get("align")!=0 || get("blend")!=0 || get("shadow")!=0
                || get("spacing")!=0 || get("caps")!=0 || get("useLogo")==1;
    }
    public int lyricsInk() { return color(3,Color.WHITE); }
    public void type(TextView text,int role) {
        int font=range("f"+role,0,FONTS.length-1);
        if (font != 0 || role != 3) {
            text.setTypeface(Typeface.create(FAMILIES[font],font == 5 || font == 7 ? Typeface.NORMAL :
                    (role == 0 || role == 1 ? Typeface.BOLD : Typeface.NORMAL)));
        }
        if (role == 0) {
            text.setLetterSpacing(range("spacing",-8,20)*.01f);
            text.setAllCaps(get("caps")==1);
            text.setGravity(android.view.Gravity.CENTER_VERTICAL | new int[]{
                    android.view.Gravity.START,android.view.Gravity.CENTER_HORIZONTAL,android.view.Gravity.END}[range("align",0,2)]);
            float radius = range("shadow",0,3)*Joi.dp(text.getContext(),2);
            text.setShadowLayer(radius,0,radius*.25f,get("glow")==1 ? text.getCurrentTextColor() : 0xba000000);
            text.setAlpha(1f-range("blend",0,75)*.01f);
        }
    }
}
