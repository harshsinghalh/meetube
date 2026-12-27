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
    private static final String[] PORTABLE = {
            "crop","motion","spatial","focus","zoom","pan","tilt","fade","flat","filter","light","contrast",
            "warmth","saturation","c0","c1","c2","c3","c4","f0","f1","f2","f3","size","wrap","visibility",
            "blend","align","spacing","shadow","glow","caps","italic","lines","weight","autoTone"
    };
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
        JoiStyle style = new JoiStyle(p.getString(DEFAULT,null));
        if (id != null && p.contains(key(id))) {
            JoiStyle local = new JoiStyle(p.getString(key(id),null));
            // Existing saved collections are full snapshots. Only new partial designs inherit.
            if (local.get("_partial") != 1) return local;
            for (java.util.Iterator<String> it = local.data.keys(); it.hasNext();) {
                String name = it.next();
                if (!name.startsWith("_")) style.put(name, local.data.opt(name));
            }
        }
        return style;
    }
    public static JoiStyle playing(Context c, String video) { return read(c, Joi.page(c,video)); }
    void save(Context c, String id, boolean defaults, boolean inherit) {
        SharedPreferences p = MeeTune.prefs(c);
        SharedPreferences.Editor edit = p.edit();
        if (defaults || id == null) {
            JoiStyle reusable = portable();
            edit.putString(DEFAULT,reusable.toString());
        }
        if (id != null) {
            if (inherit) edit.remove(key(id));
            else {
                JoiStyle local = new JoiStyle(toString());
                JoiStyle global = defaults ? portable() : read(c,null);
                JoiStyle previous = new JoiStyle(p.getString(key(id),null));
                // Save only changed fields. Explicit zeros (e.g. Automatic over a fixed
                // global color) must survive subsequent changes to the defaults.
                for (String name : PORTABLE) {
                    if (java.util.Objects.equals(data.opt(name), global.data.opt(name))
                            && !previous.data.has(name)) local.put(name,null);
                    else if (!data.has(name) && global.data.has(name)) local.put(name,0);
                }
                local.put("_partial",1);
                edit.putString(key(id),local.toString());
            }
        }
        edit.putLong("joi_revision",p.getLong("joi_revision",0)+1).apply();
    }
    /** No URIs, titles, untrusted fields or file references can cross collection boundaries. */
    JoiStyle portable() {
        JoiStyle copy = new JoiStyle();
        for (String name : PORTABLE) if (data.opt(name) instanceof Number) copy.put(name,get(name));
        return copy;
    }

    void replaceStyle(JoiStyle source) {
        for (String name : PORTABLE) put(name, source.data.has(name) ? source.get(name) : null);
    }

    // Keep deliberate color choices. Automatic roles derive from the actual artwork
    // whenever that artwork changes, even when MeeTune has a fixed global theme.
    void automatic() {
        put("autoTone",1);
        put("motion",0);
        put("spatial",1);
    }

    static final String[] LOOKS = {"Automatic","Cinematic","AMOLED","Porcelain","Midnight","Monochrome","Sunset"};
    void look(int index) {
        automatic();
        int[] bases = {0,0xff241c2b,Color.BLACK,0xfff8f4ed,0xff101833,0xff171717,0xff492031};
        int[] inks = {0,0xffffdcb5,Color.WHITE,0xff2b2027,0xffb1cbff,Color.WHITE,0xffffc396};
        if (index < 0 || index >= bases.length) index=0;
        put("c4",bases[index]);
        put("c2",inks[index]);
        put("flat",index==2 ? 1 : 0);
        put("filter",new int[]{0,3,0,4,0,1,3}[index]);
        put("f0",new int[]{0,2,0,2,1,6,5}[index]);
        put("motion",new int[]{0,2,1,1,2,1,3}[index]);
        put("visibility",1);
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
            if (get("weight")!=0 || get("italic")!=0) {
                int weight = new int[]{700,400,600,800}[range("weight",0,3)];
                text.setTypeface(Typeface.create(Typeface.create(FAMILIES[font],Typeface.NORMAL),weight,get("italic")==1));
            }
            text.setLineSpacing(Joi.dp(text.getContext(),range("lines",-2,10)),1);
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
