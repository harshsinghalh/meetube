package com.newtube.mobile.ui.meetune;

import android.app.Activity;
import com.newtube.mobile.ui.common.LensSurface;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import androidx.core.graphics.ColorUtils;
import java.util.ArrayDeque;

/** Edits an isolated copy of the design and displays the actual album renderer. */
final class JoiEditor extends Dialog {
    private static final int WHITE=0xfff8f8fa, MUTED=0xffa9a9af, SURFACE=0xff1f1f21;
    private static final String[] TABS={"Artwork","Title","Colors","Fonts","Background"};
    private static final String[] ROLES={"Primary","Secondary","Tertiary","Lyrics","Background"};
    private final Activity a;
    private final String id;
    private final MeeTuneAdapter.Row row;
    private final Runnable saved;
    private final java.util.function.Consumer<Boolean> choose;
    private final LinearLayout root, tabs, trackList;
    private final FrameLayout toolSlot;
    // Retain only the five top-level panels for the current draft. Detached
    // panels are outside the layout, focus and accessibility hierarchies.
    private final LinearLayout[] panels=new LinearLayout[TABS.length];
    private LinearLayout tools;
    private final FrameLayout preview;
    private final JoiAlbum album;
    private final ArrayDeque<String> past=new ArrayDeque<>(),future=new ArrayDeque<>();
    private final TextView done, undo, redo, now;
    private final String original;
    private final int width, height;
    private Joi.Palette palette;
    private JoiStyle draft;
    private int page, sub, role;
    private boolean defaults, inherit, pending;
    private String photo;
    private final String initialPhoto;
    private boolean video;
    private final java.util.List<JoiButton> previewButtons=new java.util.ArrayList<>();
    private TextView previewArtist;
    private boolean comparing;
    private int accent = 0xffbaadff;

    /** A stand-alone preview. Never mutate a live queue entry or start playback. */
    static MeeTuneAdapter.Row defaultsPreview(Activity context) {
        var video=com.newtube.mobile.ui.playback.MiniPlayerBridge.getVideo();
        boolean playing=video!=null && video.videoId!=null && MeeTune.isMusic(video);
        MusicApi.Item item=new MusicApi.Item();
        item.title=playing && !TextUtils.isEmpty(video.title) ? video.title : "Afterglow";
        item.artist=playing && !TextUtils.isEmpty(video.author) ? video.author : "MeeTune";
        item.art=playing ? MeeTune.art(video) : "android.resource://"+context.getPackageName()+"/"
                +com.liskovsoft.smartyoutubetv2.tv.R.drawable.joi_afterglow;
        item.meta=playing ? "Album • Now playing" : "Album • Preview";
        item.phoneSave=true;
        MeeTuneAdapter.Row row=new MeeTuneAdapter.Row(MeeTuneAdapter.HEADER);
        row.item=item;
        row.siblings=java.util.Collections.singletonList(item);
        return row;
    }

    /** A null id edits the reusable defaults, never the preview's content. */
    JoiEditor(Activity context, MeeTuneAdapter.Host host, MeeTuneAdapter.Row row, String id,
              java.util.function.Consumer<Boolean> choose, Runnable saved) {
        super(context, android.R.style.Theme_Material_NoActionBar);
        this.a=context;
        this.id=id;
        this.row=row;
        this.choose=choose;
        this.saved=saved;
        draft=JoiStyle.read(a,id);
        original=draft.toString();
        photo=initialPhoto=id==null ? null : MeeTune.prefs(a).getString("joi_cover:"+id,null);
        video=id!=null && MeeTune.prefs(a).getBoolean("joi_video:"+id,false);
        width=Math.max(dp(320),Math.min(dp(480),a.getResources().getDisplayMetrics().widthPixels));
        height=Math.max(Math.round(width*1.84f),Math.min(Math.round(width*2.24f),a.getResources().getDisplayMetrics().heightPixels));
        root=column();
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(dp(8),dp(6),dp(8),dp(9));
        setContentView(root);
        Window window=getWindow();
        if (window != null) {
            window.setLayout(-1,-1);
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.BLACK));
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window,false);
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{
                androidx.core.graphics.Insets safe=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()
                        | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
                view.setPadding(safe.left+dp(8),safe.top+dp(6),safe.right+dp(8),safe.bottom+dp(9));
                return insets;
            });
        }
        LinearLayout top=line();
        root.addView(top,lp(-1,dp(50)));
        top.addView(button("Cancel",this::cancel),lp(dp(76),dp(48)));
        TextView scope=text(id==null?"Joi defaults":"Joi editor",14,WHITE);
        top.addView(scope,new LinearLayout.LayoutParams(0,-1,1));
        done=button("Done",this::commit);
        top.addView(done,lp(dp(68),dp(48)));

        FrameLayout slot=new FrameLayout(a);
        root.addView(slot,new LinearLayout.LayoutParams(-1,0,1));
        preview=new FrameLayout(a) {
            private final Path mask=new Path();
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
                // The tool strip changes independently of the scaled album.
                // Let Android reuse its painted layer on small software surfaces.
                // Edits, scrolls and artwork updates still invalidate this view.
                boolean cache = !isHardwareAccelerated() && w>0 && h>0 && (long)w*h<=1024*1024;
                setLayerType(cache ? LAYER_TYPE_SOFTWARE : LAYER_TYPE_NONE, null);
                mask.reset();
                mask.addRoundRect(0,0,w,h,dp(38),dp(38),Path.Direction.CW);
            }
            @Override protected void dispatchDraw(Canvas canvas) {
                int save=canvas.save();
                if (!canvas.isHardwareAccelerated()) canvas.clipPath(mask);
                super.dispatchDraw(canvas);
                canvas.restoreToCount(save);
            }
        };
        preview.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(38));
            }
        });
        preview.setClipToOutline(true);
        slot.addView(preview,new FrameLayout.LayoutParams(width,height,Gravity.CENTER));
        slot.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            float scale=Math.max(.01f,Math.min((r-l)*.8f/width,(b-t-dp(16f))/(float)height));
            preview.setScaleX(scale);
            preview.setScaleY(scale);
        });
        ScrollView scroll=new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        preview.addView(scroll);
        trackList=column();
        scroll.addView(trackList);
        trackList.setPadding(0,0,0,dp(155));
        now=text("",14,WHITE);
        now.setGravity(Gravity.CENTER_VERTICAL);
        album=new JoiAlbum(a,host,row,id==null?Joi.GLOBAL_STRIP:id,new JoiAlbum.Actions() {
            public int height() { return height; }
            public int bottom() { return dp(161); }
            public void tracks() {}
            public void library() {}
            public void artwork() {}
            public void more(View view) {}
            public void theme(JoiAlbum album,Joi.Palette colors) {
                if (palette==null || palette.base!=colors.base || palette.ink!=colors.ink ||
                        palette.detail!=colors.detail || palette.accent!=colors.accent) clearPanels();
                palette=colors;
                trackList.setBackgroundColor(colors.base);
                now.setTextColor(colors.ink);
                if (previewArtist!=null) previewArtist.setTextColor(colors.detail);
                for (JoiButton b:previewButtons) b.tint(colors.ink);
                for (int i=1;i<trackList.getChildCount();i++) {
                    TextView t=(TextView)trackList.getChildAt(i);
                    t.setTextColor(colors.detail);
                    (comparing ? new JoiStyle(original) : draft).type(t,1);
                }
                accent=ColorUtils.blendARGB(colors.base,WHITE,.55f);
            }
        });
        scope.setContentDescription("Hold to compare with saved design");
        scope.setOnTouchListener((v,e)->{
            int event=e.getActionMasked();
            if (event==MotionEvent.ACTION_DOWN || event==MotionEvent.ACTION_UP || event==MotionEvent.ACTION_CANCEL) {
                comparing=event==MotionEvent.ACTION_DOWN;
                scope.setText(comparing?"Saved":id==null?"Joi defaults":"Joi editor");
                album.design(comparing?new JoiStyle(original):draft);
                if (!TextUtils.equals(photo,initialPhoto)) album.load(comparing?initialPhoto:photo,
                        comparing?id!=null && MeeTune.prefs(a).getBoolean("joi_video:"+id,false):video);
            }
            return true;
        });
        disable(album);
        trackList.addView(album,lp(-1,height));
        for (int i=0; i<Math.min(40,row.siblings.size()); i++) {
            TextView song=text((i+1)+"     "+row.siblings.get(i).title,15,WHITE);
            song.setPadding(dp(22),0,dp(22),0);
            song.setGravity(Gravity.CENTER_VERTICAL);
            trackList.addView(song,lp(-1,dp(52)));
        }
        footer();
        album.load(photo,video);
        toolSlot=new FrameLayout(a);
        root.addView(toolSlot,lp(-1,-2));
        LinearLayout nav=line();
        root.addView(nav,lp(-1,dp(52)));
        undo=button("↶",()->travel(past,future));
        redo=button("↷",()->travel(future,past));
        undo.setTextSize(22);
        redo.setTextSize(22);
        undo.setContentDescription("Undo");
        redo.setContentDescription("Redo");
        nav.addView(undo,lp(dp(48),dp(48)));
        nav.addView(redo,lp(dp(48),dp(48)));
        tabs=line();
        for (int i=0;i<TABS.length;i++) {
            int k=i;
            TextView tab=button(TABS[i].toUpperCase(java.util.Locale.ROOT),()->showPage(k));
            LensSurface.control(tab,24,true);
            tabs.addView(tab,lp(dp(Math.max(78,TABS[i].length()*9+18)),dp(48)));
        }
        HorizontalScrollView rail=scroller(tabs);
        rail.setBackground(LensSurface.panel(rail,26));
        LinearLayout.LayoutParams middle=new LinearLayout.LayoutParams(0,dp(52),1);
        middle.setMargins(dp(5),0,dp(5),0);
        nav.addView(rail,middle);
        TextView overflow=button("•••",this::menu);
        overflow.setContentDescription("More design options");
        nav.addView(overflow,lp(dp(48),dp(48)));
        refresh();
        showPage(0);
    }

    private void disable(View view) {
        view.setClickable(false);
        view.setLongClickable(false);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (view instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)view;
            for (int i=0;i<group.getChildCount();i++) disable(group.getChildAt(i));
        }
    }
    private void footer() {
        LinearLayout bottom=column();
        bottom.setPadding(dp(20),0,dp(20),dp(19));
        LinearLayout buttons=line();
        LinearLayout dock=line();
        dock.setBackground(round(0x26ffffff,27,true));
        for (JoiButton.Icon icon:new JoiButton.Icon[]{JoiButton.Icon.BACK,JoiButton.Icon.MORE,
                JoiButton.Icon.HOME,JoiButton.Icon.LIBRARY,JoiButton.Icon.SEARCH}) {
            if (icon==JoiButton.Icon.HOME) buttons.addView(new View(a),new LinearLayout.LayoutParams(0,1,1));
            JoiButton b=new JoiButton(a,icon,20,()->{});
            previewButtons.add(b);
            b.tint(palette.ink);
            boolean separate=icon==JoiButton.Icon.BACK || icon==JoiButton.Icon.MORE;
            if (separate || icon==JoiButton.Icon.LIBRARY)
                b.setBackground(round(separate ? 0x38ffffff : 0x70000000,26,true));
            (separate?buttons:dock).addView(b,lp(dp(47),dp(47)));
        }
        buttons.addView(dock,lp(-2,dp(49)));
        bottom.addView(buttons,lp(-1,dp(62)));
        MusicApi.Item song=row.siblings.isEmpty()?row.item:row.siblings.get(0);
        LinearLayout mini=line();
        mini.setPadding(dp(12),0,dp(12),0);
        mini.setBackground(round(0x393b3b40,36,true));
        ImageView cover=new ImageView(a);
        cover.setBackground(round(SURFACE,10,false));
        cover.setClipToOutline(true);
        com.bumptech.glide.Glide.with(a).load(row.item.art).placeholder(new MeeTuneCover(row.item.title)).centerCrop().into(cover);
        mini.addView(cover,lp(dp(42),dp(42)));
        now.setText(song.title);
        LinearLayout meta=column();
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.setPadding(dp(9),0,0,0);
        now.setSingleLine();
        now.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(now,lp(-1,-2));
        previewArtist=text(song.artist!=null?song.artist:row.item.artist,12,palette.detail);
        previewArtist.setSingleLine();
        previewArtist.setGravity(Gravity.START);
        meta.addView(previewArtist,lp(-1,-2));
        mini.addView(meta,new LinearLayout.LayoutParams(0,-1,1));
        for (JoiButton.Icon icon:new JoiButton.Icon[]{JoiButton.Icon.PLAY,JoiButton.Icon.NEXT}) {
            JoiButton b=new JoiButton(a,icon,21,()->{});
            previewButtons.add(b);
            b.tint(palette.ink);
            mini.addView(b,lp(dp(39),dp(46)));
        }
        bottom.addView(mini,lp(-1,dp(63)));
        disable(bottom);
        preview.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
    }

    private int dp(float n) { return Joi.dp(a,n); }
    private LinearLayout.LayoutParams lp(int w,int h) { return new LinearLayout.LayoutParams(w,h); }
    private GradientDrawable round(int color,int radius,boolean border) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (border) d.setStroke(Math.max(1,dp(.65f)),0x38ffffff);
        return d;
    }
    private LinearLayout line() {
        LinearLayout layout=new LinearLayout(a);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }
    private LinearLayout column() {
        LinearLayout layout=line();
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }
    private HorizontalScrollView scroller(LinearLayout line) {
        // A posted scroll can run before measurement or after a different page has
        // replaced the row. Use the actual viewport and preserve manual scrolling.
        HorizontalScrollView scroll=new HorizontalScrollView(a) {
            private View focusedChoice;
            private int viewport;
            private int sizedFor;
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = MeasureSpec.getSize(widthSpec);
                if (width > 0 && sizedFor != width) {
                    sizedFor = width;
                    // The editor can be narrower than the configuration in split screen.
                    boolean rail = line == tabs;
                    boolean compact = width < dp(rail ? 222 : 366);
                    for (int i = 0; i < line.getChildCount(); i++) {
                        View child = line.getChildAt(i);
                        TextView label;
                        if (rail) label = (TextView)child;
                        else if (child instanceof LinearLayout && ((LinearLayout)child).getChildCount()==2
                                && ((LinearLayout)child).getChildAt(0) instanceof TextView
                                && ((LinearLayout)child).getChildAt(1) instanceof TextView) {
                            label = (TextView)((LinearLayout)child).getChildAt(1);
                        } else continue;
                        label.setTextSize(compact ? 10 : 11);
                        int minimum = rail ? (compact ? 55 : 78) : (compact ? 57 : 69);
                        int text = (int)Math.ceil(label.getPaint().measureText(label.getText().toString()));
                        child.getLayoutParams().width = Math.max(dp(minimum), text+dp(rail ? 8 : 4));
                    }
                }
                super.onMeasure(widthSpec, heightSpec);
            }
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
                super.onLayout(changed,l,t,r,b);
                for (int i=0;i<line.getChildCount();i++) {
                    View item=line.getChildAt(i);
                    if (!item.isSelected()) continue;
                    if (item!=focusedChoice || viewport!=getWidth()) {
                        viewport=getWidth();
                        focusedChoice=item;
                        scrollTo(item.getLeft()-(viewport-item.getWidth())/2,0);
                    }
                    break;
                }
            }
        };
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setHorizontalFadingEdgeEnabled(line != tabs);
        scroll.setFadingEdgeLength(dp(10));
        scroll.addView(line,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER_VERTICAL));
        return scroll;
    }
    private TextView text(String s,int size,int color) {
        TextView t=Joi.label(a,size,true);
        t.setGravity(Gravity.CENTER);
        t.setText(s);
        t.setTextColor(color);
        return t;
    }
    private TextView button(String s,Runnable action) {
        TextView t=text(s,13,WHITE);
        LensSurface.control(t,26,false);
        t.setOnClickListener(view->{ Joi.feedback(view); action.run(); });
        return t;
    }

    private void showPage(int index) {
        page=index;
        sub=0;
        role=0;
        for (int i=0;i<TABS.length;i++) {
            TextView tab=(TextView)tabs.getChildAt(i);
            tab.setSelected(i==index);
        }
        tabs.requestLayout();
        controls();
    }

    private LinearLayout strip(int h) {
        LinearLayout row=line();
        tools.addView(scroller(row),lp(-1,dp(h)));
        return row;
    }
    private void circle(LinearLayout target,String name,String icon,int fill,boolean selected,Runnable action) {
        LinearLayout group=column();
        group.setGravity(Gravity.CENTER);
        TextView face=text(icon,19,WHITE);
        if (page==3) face.setTypeface(Typeface.create(JoiStyle.FAMILIES[
                draft.range("f"+java.util.Arrays.asList(ROLES).indexOf(name),0,JoiStyle.FAMILIES.length-1)],Typeface.NORMAL));
        GradientDrawable d=round(fill,30,true);
        if (selected) d.setStroke(dp(2),accent);
        face.setBackground(d);
        if(page!=2 && page!=3){
            android.graphics.drawable.Drawable glyph=JoiToolIcon.forTool(name);
            if(glyph!=null){
                face.setText("");
                face.setForeground(glyph);
            }
            if(!selected)face.setBackground(LensSurface.panel(face,24));
        }
        if (page==2) {
            // Keep pale swatches legible on dark artwork and dark ones on the black canvas.
            face.setBackground(round(SURFACE,28,true));
            var swatch=round(fill,22,true);
            var inset=new android.graphics.drawable.InsetDrawable(swatch,dp(8));
            face.setForeground(inset);
            if (selected) ((GradientDrawable)face.getBackground()).setStroke(dp(2),accent);
        }
        group.addView(face,lp(dp(48),dp(48)));
        group.addView(text(name,11,selected?WHITE:MUTED),lp(-1,dp(page==2?15:23)));
        if (page==2) {
            int index=java.util.Arrays.asList(ROLES).indexOf(name);
            boolean auto=draft.get("c"+index)==0;
            group.addView(text(auto?"Automatic":"Custom",9,auto?MUTED:accent),lp(-1,dp(13)));
        }
        group.setFocusable(true);
        group.setContentDescription(name);
        group.setSelected(selected);
        group.setOnClickListener(v->{ Joi.feedback(v); action.run(); });
        target.addView(group,lp(dp(page==2 ? Math.max(62, Math.min(78,
                (a.getResources().getDisplayMetrics().widthPixels-dp(16))*1f/dp(5))) : 69),dp(76)));
    }
    private void choices(String key,String... names) {
        LinearLayout row=strip(65);
        for (int i=0;i<names.length;i++) {
            int k=i;
            boolean selected=draft.get(key)==i;
            GradientDrawable bg=round(SURFACE,13,false);
            if (selected) bg.setStroke(dp(2),WHITE);
            if (key.equals("crop")) {
                String cover=photo==null?this.row.item.art:photo;
                ImageView tile=new ImageView(a);
                tile.setScaleType(i==2 ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
                tile.setBackground(bg);
                tile.setClipToOutline(true);
                int inset=dp(i==1?10:3);
                tile.setPadding(inset,inset,inset,inset);
                com.bumptech.glide.Glide.with(a).load(cover).placeholder(new MeeTuneCover(this.row.item.title))
                        .override(dp(92)).dontAnimate().into(tile);
                LinearLayout box=column();
                box.setGravity(Gravity.CENTER);
                box.setContentDescription(names[i]);
                box.setSelected(selected);
                box.setOnClickListener(v->set(key,k));
                box.addView(tile,lp(dp(i==4?35:46),dp(46)));
                box.addView(text(names[i],10,selected?WHITE:MUTED),lp(-1,dp(19)));
                row.addView(box,lp(dp(71),-1));
                continue;
            }
            TextView t=text(names[i],13,WHITE);
            t.setOnClickListener(v->{ Joi.feedback(v); set(key,k); });
            t.setBackground(bg);
            t.setSelected(selected);
            if (key.matches("f[0-3]") && k<JoiStyle.FAMILIES.length)
                t.setTypeface(Typeface.create(JoiStyle.FAMILIES[k],Typeface.NORMAL));
            LinearLayout.LayoutParams lp=lp(dp(Math.max(75,names[i].length()*8+20)),dp(52));
            lp.setMargins(dp(3),0,dp(3),0);
            row.addView(t,lp);
        }
    }
    private void adjust(String key,String title,int low,int high) {
        LinearLayout line=line();
        TextView label=text(title+"   "+draft.get(key),12,WHITE);
        line.addView(label,lp(dp(111),-1));
        SeekBar seek=new SeekBar(a);
        seek.setMax(high-low);
        seek.setProgress(draft.range(key,low,high)-low);
        seek.setContentDescription(title);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            boolean moving;
            public void onStartTrackingTouch(SeekBar v) { checkpoint(); moving=true; }
            public void onStopTrackingTouch(SeekBar v) { moving=false; }
            public void onProgressChanged(SeekBar v,int value,boolean user) {
                if (!user) return;
                if (!moving) checkpoint();
                label.setText(title+"   "+(value+low));
                draft.put(key,value+low);
                schedule();
            }
        });
        line.addView(seek,new LinearLayout.LayoutParams(0,dp(43),1));
        tools.addView(line,lp(-1,dp(43)));
    }
    private void clearPanels() {
        java.util.Arrays.fill(panels,null);
    }
    private void controls() {
        boolean top=sub==0 && role==0;
        LinearLayout next=top ? panels[page] : null;
        if (next!=null && next==tools) return;
        toolSlot.removeAllViews();
        tools=next==null ? column() : next;
        if (next==null) {
            buildControls();
            if (top) panels[page]=tools;
        }
        toolSlot.addView(tools,new FrameLayout.LayoutParams(-1,-2));
    }
    private void buildControls() {
        LinearLayout row=strip(79);
        if (page==2 || page==3) {
            int[] colors={palette.ink,palette.detail,palette.ink,WHITE,palette.base};
            for (int i=0;i<(page==2?5:4);i++) {
                int k=i;
                circle(row,ROLES[i],page==3?"Aa":"",page==3 ? SURFACE : draft.color(i,colors[i]),role==i,
                        ()->{role=k;controls();});
            }
            if (page==3) choices("f"+role,JoiStyle.FONTS);
            else {
                LinearLayout swatches=line();
                swatches.addView(button("Automatic",()->set("c"+role,0)),lp(dp(93),dp(48)));
                swatches.addView(button("HEX",this::hex),lp(dp(50),dp(48)));
                swatches.addView(new View(a),new LinearLayout.LayoutParams(0,1,1));
                LinearLayout quick=line();
                for (int c:new int[]{palette.base,palette.accent,accent,WHITE,Color.BLACK}) {
                    View v=new View(a);
                    v.setBackground(new android.graphics.drawable.InsetDrawable(round(c,24,true),dp(8)));
                    v.setContentDescription(String.format("#%06X",c&0xffffff));
                    v.setOnClickListener(x->set("c"+role,c));
                    v.setFocusable(true);
                    quick.addView(v,lp(dp(48),dp(48)));
                }
                swatches.addView(scroller(quick),lp(-1,dp(48)));
                tools.addView(swatches,lp(-1,dp(50)));
                tools.addView(new Colors(draft.color(role,colors[role])),lp(-1,dp(79)));
            }
            return;
        }
        String[] names=page==0 ? new String[]{"Artwork","Filter","Adjust","Motion","Spatial","Photo","Color","Position","Looks"}
                : page==1 ? new String[]{"Text","Logo","Font","Size","Spacing","Effects","Blend","Align","Show","Style"}
                : new String[]{"Wash","Feather","Focus","Zoom","Automatic"};
        if (id==null && page==1) names[0]="Wrap";
        for (int i=0;i<names.length;i++) {
            if (id==null && (page==0 && i==5 || page==1 && i==1)) continue;
            int k=i;
            circle(row,names[i],"Aa",sub==i?0xff38383d:SURFACE,sub==i,()->{
                if (page==0 && k==5) choose.accept(false);
                else if (page==0 && k==8) looks();
                else if (page==1 && k==0 && id!=null) title();
                else if (page==1 && k==1) choose.accept(true);
                else if (page==4 && k==4) automatic();
                else { sub=k; controls(); }
            });
        }
        if (page==0) switch (sub) {
            case 0: choices("crop","Original","Framed","Fit square","Square","Tall (3:4)"); break;
            case 1: choices("filter","Original","Mono","Vivid","Amber","Silver"); break;
            case 2: adjust("light","Exposure",-60,60); adjust("contrast","Contrast",-40,50); break;
            case 3: choices("motion","Automatic","Still","Drift","Pulse"); break;
            case 4: choices("spatial","Flat","Depth"); break;
            case 6: adjust("saturation","Saturation",-100,100); adjust("warmth","Warmth",-40,40); break;
            case 7: adjust("pan","Pan",-50,50); adjust("tilt","Rotation",-15,15); break;
        }
        if (page==1) switch (sub) {
            case 0:
                if (id!=null) choices("useLogo","Text","Logo");
                choices("wrap","One line","Two lines");
                break;
            case 2: choices("f0",JoiStyle.FONTS); break;
            case 3: adjust("size","Size offset",-6,21); break;
            case 4: adjust("spacing","Spacing",-8,20); adjust("lines","Line height",-2,10); break;
            case 5: choices("glow","Shadow","Glow"); adjust("shadow","Strength",0,3); break;
            case 6: adjust("blend","Transparency",0,75); break;
            case 9: choices("weight","Default","Regular","Medium","Bold"); choices("italic","Upright","Italic"); break;
            case 8: choices("visibility","Automatic","Show title","Hide title"); break;
            case 7: choices("align","Start","Center","End"); choices("caps","Original","Uppercase"); break;
        }
        if (page==4) switch (sub) {
            case 0: choices("flat","Artwork wash","Solid"); break;
            case 1: adjust("fade","Feather",-50,80); break;
            case 2: choices("focus","Automatic","Top","Center","Bottom"); break;
            case 3: adjust("zoom","Zoom",0,65); break;
        }
    }

    private void title() {
        EditText field=new EditText(a);
        field.setHint(row.item.title);
        field.setText(draft.string("title"));
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(160)});
        new AlertDialog.Builder(a).setTitle("Display title").setView(field)
            .setNegativeButton(android.R.string.cancel,null).setNeutralButton("Original",(d,w)->set("title",null))
            .setPositiveButton("Apply",(d,w)->{ checkpoint(); draft.put("title",field.getText().toString().trim());
                draft.put("useLogo",0); draft.put("visibility",1); sub=0; refresh(); controls(); }).show();
    }

    private void hex() {
        int[] colors={palette.ink,palette.detail,palette.ink,WHITE,palette.base};
        EditText input=new EditText(a);
        input.setSingleLine();
        input.setText(String.format("#%06X",draft.color(role,colors[role])&0xffffff));
        input.selectAll();
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(ROLES[role]+" color").setView(input)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton("Apply",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String code=input.getText().toString().trim().replaceFirst("^#","");
            if (!code.matches("[0-9a-fA-F]{6}")) { input.setError("Use six digits, for example #FFB891"); return; }
            set("c"+role,Color.parseColor("#"+code));
            dialog.dismiss();
        });
    }

    private void looks() {
        new AlertDialog.Builder(a).setTitle("Apply a look").setItems(JoiStyle.LOOKS,(d,index)->{
            checkpoint();
            draft.look(index);
            refresh(); controls();
        }).show();
    }

    private void copyStyle() {
        // Only the reusable subset goes on the clipboard, never a photo URI or custom title.
        var board=a.getSystemService(android.content.ClipboardManager.class);
        board.setPrimaryClip(android.content.ClipData.newPlainText("Joi design","Joi/1 "+draft.portable()));
        Toast.makeText(a,"Style copied without titles or images",Toast.LENGTH_SHORT).show();
    }

    private void pasteStyle() {
        var clip=a.getSystemService(android.content.ClipboardManager.class).getPrimaryClip();
        CharSequence value=clip==null || clip.getItemCount()==0 ? null : clip.getItemAt(0).getText();
        if (value!=null && value.length()<=4096 && value.toString().startsWith("Joi/1 {")) {
            String json=value.toString().substring(6);
            try {
                org.json.JSONObject data=new org.json.JSONObject(json);
                JoiStyle style=new JoiStyle(json).portable();
                if (new org.json.JSONObject(style.toString()).length()==data.length()) {
                    checkpoint();
                    draft.replaceStyle(style);
                    refresh(); controls();
                    return;
                }
            } catch (org.json.JSONException invalid) { /* report below */ }
        }
        Toast.makeText(a,"Copy a Joi design first",Toast.LENGTH_SHORT).show();
    }

    private void menu() {
        java.util.List<String> items=new java.util.ArrayList<>(java.util.Arrays.asList(
                "Automatic palette and motion · keep custom colors","Choose a look","Copy style","Paste style",
                "Save preset","Apply saved preset",id==null?"Reset default design":"Reset design"));
        if (id!=null) java.util.Collections.addAll(items,defaults?"Save only here":"Also set as default",
                "Use current defaults","Remove logo","Restore original cover");
        new AlertDialog.Builder(a).setTitle(id==null?"Joi defaults":"Joi editor")
            .setItems(items.toArray(new String[0]),(d,index)->{
                switch(index) {
                    case 0: automatic(); return;
                    case 1: looks(); return;
                    case 2: copyStyle(); return;
                    case 3: pasteStyle(); return;
                    case 4:
                        MeeTune.prefs(a).edit().putString("joi_saved_preset",draft.portable().toString()).apply();
                        Toast.makeText(a,"Reusable style saved",Toast.LENGTH_SHORT).show(); return;
                    case 5:
                        String saved=MeeTune.prefs(a).getString("joi_saved_preset",null);
                        if (saved==null) { Toast.makeText(a,"Save a preset first",Toast.LENGTH_SHORT).show(); return; }
                        checkpoint(); draft.replaceStyle(new JoiStyle(saved)); break;
                    case 6: checkpoint(); draft=new JoiStyle(); break;
                    case 7:
                        checkpoint(); defaults=!defaults;
                        Toast.makeText(a,defaults?"Done will also save the default":"Only this page will change",Toast.LENGTH_SHORT).show();
                        break;
                    case 8: checkpoint(); draft=JoiStyle.read(a,null); inherit=true; defaults=false; break;
                    case 9: checkpoint(); draft.put("useLogo",0); draft.put("logo",null); break;
                    case 10: checkpoint(); photo=null; video=false; album.load(null,false); break;
                }
                refresh(); controls();
            }).show();
    }

    private void automatic() {
        checkpoint();
        draft.automatic();
        refresh(); controls();
    }
    void photo(String uri,boolean logo) {
        if (id==null) return;
        checkpoint();
        if (logo) { draft.put("logo",uri); draft.put("useLogo",1); draft.put("visibility",1); sub=0; }
        else { photo=uri; video=false; album.load(uri,false); }
        refresh(); controls();
    }
    private void set(String key,Object value) {
        if (key.equals("useLogo") && Integer.valueOf(1).equals(value) && draft.string("logo").isEmpty()) {
            choose.accept(true);
            return;
        }
        checkpoint();
        if (key.equals("useLogo")) draft.put("visibility",1);
        draft.put(key,value);
        refresh(); controls();
    }
    private String snapshot() {
        JoiStyle state=new JoiStyle(draft.toString());
        state.put("_defaults",defaults?1:0); state.put("_photo",photo); state.put("_video",video?1:0); state.put("_inherit",inherit?1:0);
        return state.toString();
    }
    private void checkpoint() {
        clearPanels();
        if (past.size()>=64) past.removeFirst();
        past.addLast(snapshot());
        future.clear();
        inherit=false;
    }
    private void travel(ArrayDeque<String> from,ArrayDeque<String> to) {
        if (from.isEmpty()) return;
        to.addLast(snapshot());
        draft=new JoiStyle(from.removeLast());
        String old=photo;
        photo=draft.string("_photo");
        if (photo.isEmpty()) photo=null;
        video=draft.get("_video")==1;
        inherit=draft.get("_inherit")==1;
        defaults=draft.get("_defaults")==1;
        draft.put("_defaults",null);
        draft.put("_photo",null); draft.put("_video",null); draft.put("_inherit",null);
        if (!TextUtils.equals(photo,old)) album.load(photo,video);
        refresh(); controls();
    }
    private void schedule() {
        if (pending) return;
        pending=true;
        root.postOnAnimation(()->{ pending=false; if (isShowing()) refresh(); });
    }
    private void refresh() {
        clearPanels();
        album.design(draft);
        done.setEnabled(defaults || inherit || !original.equals(draft.toString()) || !TextUtils.equals(photo,initialPhoto));
        done.setBackground(round(done.isEnabled()?accent:SURFACE,24,true));
        done.setTextColor(done.isEnabled()?Color.BLACK:0xff777777);
        undo.setEnabled(!past.isEmpty()); redo.setEnabled(!future.isEmpty());
        undo.setAlpha(undo.isEnabled()?1:.4f); redo.setAlpha(redo.isEnabled()?1:.4f);
    }
    private void commit() {
        if (id!=null && !TextUtils.equals(photo,initialPhoto)) MeeTune.prefs(a).edit().putString("joi_cover:"+id,photo)
                .putBoolean("joi_video:"+id,video).apply();
        draft.save(a,id,defaults,inherit);
        dismiss();
        saved.run();
    }

    private final class Colors extends View {
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] hsv=new float[3];
        private final RectF rect=new RectF();
        private Shader rainbow, value, saturation;
        private boolean hue;
        Colors(int color) {
            super(a);
            Color.colorToHSV(color,hsv);
            setContentDescription("Color picker. Hue above, saturation and brightness below.");
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            rainbow=new LinearGradient(dp(9),0,w-dp(9),0,new int[]{Color.RED,Color.YELLOW,Color.GREEN,
                    Color.CYAN,Color.BLUE,Color.MAGENTA,Color.RED},null,Shader.TileMode.CLAMP);
            value=new LinearGradient(0,dp(34),0,h-dp(5),Color.TRANSPARENT,Color.BLACK,Shader.TileMode.CLAMP);
            saturation=null;
        }
        @Override protected void onDraw(Canvas canvas) {
            float x=dp(9), r=getWidth()-x, bottom=getHeight()-dp(5);
            if (saturation==null) saturation=new LinearGradient(x,0,r,0,WHITE,
                    Color.HSVToColor(new float[]{hsv[0],1,1}),Shader.TileMode.CLAMP);
            brush.setShader(rainbow);
            rect.set(x,dp(8),r,dp(26));
            canvas.drawRoundRect(rect,x,x,brush);
            rect.set(x,dp(34),r,bottom);
            brush.setShader(saturation); canvas.drawRoundRect(rect,x,x,brush);
            brush.setShader(value); canvas.drawRoundRect(rect,x,x,brush);
            brush.setShader(null);
            knob(canvas,x+(r-x)*hsv[0]/360,dp(17));
            knob(canvas,x+(r-x)*hsv[1],dp(34)+(1-hsv[2])*(bottom-dp(34)));
        }
        private void knob(Canvas canvas,float x,float y) {
            brush.setColor(WHITE); canvas.drawCircle(x,y,dp(9),brush);
            brush.setColor(Color.HSVToColor(hsv)); canvas.drawCircle(x,y,dp(7),brush);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked()==MotionEvent.ACTION_CANCEL) return true;
            if (e.getActionMasked()==MotionEvent.ACTION_DOWN) { checkpoint(); hue=e.getY()<dp(30); }
            float x=Math.max(0,Math.min(1,(e.getX()-dp(9))/(getWidth()-dp(18))));
            if (hue) {
                hsv[0]=360*x;
                if (hsv[1]==0) hsv[1]=.8f;
                if (hsv[2]==0) hsv[2]=1f;
                saturation=null;
            }
            else {
                hsv[1]=x;
                hsv[2]=1-Math.max(0,Math.min(1,(e.getY()-dp(34))/(getHeight()-dp(39))));
            }
            draft.put("c"+role,Color.HSVToColor(hsv));
            schedule(); invalidate();
            if (e.getActionMasked()==MotionEvent.ACTION_UP) { refresh(); controls(); }
            return true;
        }
    }
}
