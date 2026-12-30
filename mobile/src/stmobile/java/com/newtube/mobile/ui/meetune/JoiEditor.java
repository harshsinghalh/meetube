package com.newtube.mobile.ui.meetune;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import com.newtube.mobile.ui.hable.HableViews;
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
    private static final int WHITE=0xfff8f8fa, SURFACE=0xff1f1f21;
    private static final String[] TABS={"Artwork","Title","Colors","Fonts","Background"};
    private static final String[] ROLES={"Primary","Secondary","Tertiary","Lyrics","Background"};
    private final Activity a;
    private final String id;
    private final MeeTuneAdapter.Row row;
    private final Runnable saved;
    private final java.util.function.Consumer<Boolean> choose;
    private final Workbench root;
    private final LinearLayout trackList;
    private final FrameLayout slot;
    private final ScrollView toolScroll;
    private LinearLayout header, nav;
    private PageRail tabs;
    private final SharedPreferences appearance;
    private GlassTheme theme;
    private HableViews ui;
    private final FrameLayout toolSlot;
    // Cache the last tool used on each of the five pages, including subtools.
    // Detached views stay out of layout, focus and accessibility traversal.
    private final LinearLayout[] panels=new LinearLayout[TABS.length];
    private final int[] panelSub=new int[TABS.length], panelRole=new int[TABS.length];
    private LinearLayout tools;
    private final FrameLayout preview;
    private final JoiAlbum album;
    private final ArrayDeque<String> past=new ArrayDeque<>(),future=new ArrayDeque<>();
    private TextView done, undo, redo, scope, hint;
    private final TextView now;
    private final String original;
    private final JoiStyle savedStyle;
    private final int width, height;
    private Joi.Palette palette;
    private JoiStyle draft;
    private int page, sub, role;
    private boolean defaults, inherit, pending;
    private String pendingKey;
    private String photo;
    private final String initialPhoto;
    private boolean video;
    private final java.util.List<JoiButton> previewButtons=new java.util.ArrayList<>();
    private TextView previewArtist, lyricsSample;
    private int lyricBackdrop, lyricFont=-1;
    private Dialog popup;
    private boolean comparing;
    private final int[] positions=new int[TABS.length];
    private final int[] roles=new int[TABS.length];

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
        savedStyle=new JoiStyle(original);
        photo=initialPhoto=id==null ? null : MeeTune.prefs(a).getString("joi_cover:"+id,null);
        video=id!=null && MeeTune.prefs(a).getBoolean("joi_video:"+id,false);
        width=Math.max(dp(320),Math.min(dp(480),a.getResources().getDisplayMetrics().widthPixels));
        height=Math.max(Math.round(width*1.84f),Math.min(Math.round(width*2.24f),a.getResources().getDisplayMetrics().heightPixels));
        appearance=a.getSharedPreferences("joi_editor_appearance",Activity.MODE_PRIVATE);
        root=new Workbench();
        // PhoneWindow creates its decor lazily. Install content before asking
        // for a WindowInsetsController, even for a dialog with no action bar.
        setContentView(root);
        style();
        Window window=getWindow();
        if (window != null) {
            window.setLayout(-1,-1);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            // Dialog windows do not inherit the player's refresh vote.
            var params=window.getAttributes();
            params.preferredRefreshRate=a.getWindow().getAttributes().preferredRefreshRate;
            window.setAttributes(params);
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window,false);
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{
                androidx.core.graphics.Insets safe=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()
                        | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
                view.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                return insets;
            });
        }
        slot=new FrameLayout(a);
        root.addView(slot);
        preview=new FrameLayout(a) {
            private final Path mask=new Path();
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
                // A tab change does not touch the album. Keep its small software layer
                // until the preview actually changes. Accelerated windows use RenderNodes.
                boolean cache = !isHardwareAccelerated() && w>0 && h>0
                        && (long)w*h<=1024*1024;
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
            float scale=Math.max(.01f,Math.min((r-l)/(float)width,(b-t)/(float)height));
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
            private int trackFont=-1;
            public void theme(JoiAlbum album,Joi.Palette colors) {
                boolean detailsChanged=palette==null || palette.detail!=colors.detail;
                boolean changed=detailsChanged || palette.base!=colors.base || palette.ink!=colors.ink ||
                        palette.accent!=colors.accent;
                palette=colors;
                if (changed) {
                    clearPanels();
                    trackList.setBackgroundColor(colors.base);
                    now.setTextColor(colors.ink);
                    if (previewArtist!=null) previewArtist.setTextColor(colors.detail);
                    for (JoiButton b:previewButtons) b.tint(colors.ink);
                }
                // A filter or crop drag must not restyle up to forty track labels per frame.
                JoiStyle style=comparing?savedStyle:draft;
                int font=style.get("f1");
                if (trackList.getChildCount()>1 && (detailsChanged || trackFont!=font)) {
                    for (int i=1;i<trackList.getChildCount();i++) {
                        TextView t=(TextView)trackList.getChildAt(i);
                        if (detailsChanged || trackFont==-1) t.setTextColor(colors.detail);
                        if (trackFont!=font) style.type(t,1);
                    }
                    trackFont=font;
                }
                // Album sampling can finish after the tools have been bound.
                if (!comparing && page==2 && tools!=null) bindSwatches();
            }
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
        lyricsSample=text(row.item.title,23,WHITE);
        lyricsSample.setPadding(dp(18),dp(16),dp(18),dp(16));
        lyricsSample.setVisibility(View.GONE);
        lyricsSample.setContentDescription("Lyric style preview");
        FrameLayout.LayoutParams sampleParams=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);
        sampleParams.setMargins(dp(18),0,dp(18),0);
        preview.addView(lyricsSample,sampleParams);
        album.load(photo,video);
        toolSlot=new FrameLayout(a);
        toolScroll=new ScrollView(a);
        toolScroll.addView(toolSlot,new FrameLayout.LayoutParams(-1,-2));
        toolScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        root.addView(toolScroll);
        chrome();
    }

    private void style() {
        theme=new GlassTheme(appearance.getInt("surface",GlassTheme.AMOLED),
                appearance.getBoolean("solid",false) || Glass.isSolid(),Joi.animate(a),
                appearance.getInt("profile",1));
        ui=new HableViews(a,theme,appearance.getBoolean("systemFont",false));
        root.setBackground(theme.wallpaper());
        Window window=getWindow();
        if (window!=null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(theme.background));
            var bars=androidx.core.view.WindowCompat.getInsetsController(window,root);
            bars.setAppearanceLightStatusBars(theme.light);
            bars.setAppearanceLightNavigationBars(theme.light);
        }
    }

    /** Rebind only editor chrome when the appearance changes. The preview and draft survive. */
    private void chrome() {
        if (header!=null) {
            root.removeView(header);
            root.removeView(nav);
        }
        clearPanels();
        header=line();
        header.setBackground(ui.pane(30,false));
        header.setPadding(dp(6),0,dp(6),0);
        root.addView(header);
        TextView cancel=button("Cancel",this::cancel);
        cancel.setPadding(dp(6),0,dp(6),0);
        header.addView(cancel,lp(dp(71),dp(48)));
        LinearLayout compare=column();
        compare.setGravity(Gravity.CENTER);
        compare.setFocusable(true);
        compare.setContentDescription((id==null?"Joi defaults":"Joi editor")+". Compare saved design");
        scope=label(id==null?"Joi defaults":"Joi editor",18,theme.ink);
        scope.setTypeface(ui.strong);
        scope.setLetterSpacing(-.025f);
        scopedSize(scope,12,18);
        compare.addView(scope,lp(-1,dp(24)));
        hint=label("Hold to compare",11,theme.secondary);
        scopedSize(hint,9,11);
        compare.addView(hint,lp(-1,dp(16)));
        compare.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: compare(true); break;
                case MotionEvent.ACTION_CANCEL: case MotionEvent.ACTION_UP: compare(false); break;
            }
            return true;
        });
        compare.setOnClickListener(v->compare(!comparing)); // keyboard and accessibility
        header.addView(compare,new LinearLayout.LayoutParams(0,dp(52),1));
        done=button("Done",this::commit);
        done.setPadding(dp(6),0,dp(6),0);
        header.addView(done,lp(dp(71),dp(48)));

        nav=line();
        root.addView(nav);
        LinearLayout history=line();
        history.setPadding(dp(2),0,dp(2),0);
        history.setBackground(ui.pane(28,false));
        undo=iconButton("Undo",()->travel(past,future));
        redo=iconButton("Redo",()->travel(future,past));
        history.addView(undo,lp(dp(48),dp(48)));
        history.addView(redo,lp(dp(48),dp(48)));
        nav.addView(history,lp(-2,dp(56)));
        tabs=new PageRail();
        for (int i=0;i<TABS.length;i++) {
            int k=i;
            TextView tab=label(TABS[i].toUpperCase(java.util.Locale.ROOT),12,theme.ink);
            tab.setTypeface(ui.strong);
            tab.setFocusable(true);
            tab.setOnClickListener(v->{ if (k!=page) { Joi.feedback(v); showPage(k); } });
            tabs.addView(tab,lp(-2,dp(48)));
        }
        HorizontalScrollView rail=scroller(tabs);
        rail.setBackground(ui.pane(28,false));
        LinearLayout.LayoutParams middle=new LinearLayout.LayoutParams(0,dp(56),1);
        middle.setMargins(dp(6),0,dp(6),0);
        nav.addView(rail,middle);
        TextView overflow=iconButton("More design options",this::menu);
        overflow.setBackground(ui.pane(28,false));
        nav.addView(overflow,lp(dp(52),dp(52)));
        refresh();
        showPage(page);
    }

    private void scopedSize(TextView text,int low,int high) {
        text.setAutoSizeTextTypeUniformWithConfiguration(low,high,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    }
    private void compare(boolean saved) {
        if (comparing==saved) return;
        comparing=saved;
        scope.setText(saved?"Saved":id==null?"Joi defaults":"Joi editor");
        hint.setText(saved?"Original design":defaults?"Also saves defaults":"Hold to compare");
        album.design(saved?savedStyle:draft);
        lyricPreview();
        if (!TextUtils.equals(photo,initialPhoto)) album.load(saved?initialPhoto:photo,
                saved?id!=null && MeeTune.prefs(a).getBoolean("joi_video:"+id,false):video);
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus && comparing) compare(false);
    }

    /**
     * Measure the actual safe window, including split-screen and folds. On short
     * displays only the tools scroll. The preview, Done and page rail stay reachable.
     */
    private final class Workbench extends ViewGroup {
        Workbench() { super(a); }
        private int stageLeft,stageTop,toolsLeft,toolsTop,top,bottom;
        private int exact(int size) { return MeasureSpec.makeMeasureSpec(Math.max(0,size),MeasureSpec.EXACTLY); }
        @Override protected void onMeasure(int ws,int hs) {
            int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
            setMeasuredDimension(w,h);
            if (header==null) return;
            int available=w-getPaddingLeft()-getPaddingRight();
            int safeH=h-getPaddingTop()-getPaddingBottom();
            boolean split=available>=dp(440) && (available>safeH || available>=dp(880));
            int margin=dp(available<dp(345)?10:16);
            int span=Math.max(1,Math.min(dp(split?1040:576),available-2*margin));
            int left=getPaddingLeft()+(available-span)/2;
            int gap=dp(safeH<dp(600)?6:10);
            int pad=dp(safeH<dp(600)?8:12);
            top=getPaddingTop()+pad;
            bottom=top+Math.max(dp(116),safeH-2*pad);
            int stageW=split ? Math.min(span-dp(256),Math.min(span*2/5,
                    Math.max(dp(124),Math.round((bottom-top)*width/(float)height)))) : span;
            int panelW=split ? span-stageW-gap : span;
            toolsLeft=split ? left+stageW+gap : left;
            stageLeft=left;
            stageTop=split ? top : top+dp(60)+gap;
            header.measure(exact(panelW),exact(dp(60)));
            nav.measure(exact(panelW),exact(dp(56)));
            int remaining=Math.max(0,bottom-top-dp(116)-2*gap);
            int limit=split ? remaining : Math.min(Math.round(remaining*.62f),Math.max(dp(150),remaining-dp(180)-gap));
            toolScroll.measure(exact(panelW),MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST));
            int toolH=toolScroll.getMeasuredHeight();
            toolsTop=split ? top+dp(60)+gap+(remaining-toolH)/2 : bottom-dp(56)-gap-toolH;
            slot.measure(exact(stageW),exact(split?bottom-top:toolsTop-stageTop-gap));
        }
        private void place(View v,int x,int y) { v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight()); }
        @Override protected void onLayout(boolean c,int l,int t,int r,int b) {
            if (header==null) return;
            place(slot,stageLeft,stageTop);
            place(header,toolsLeft,top);
            place(toolScroll,toolsLeft,toolsTop);
            place(nav,toolsLeft,bottom-nav.getMeasuredHeight());
        }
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
    /** The moving lens is confined to the little rail, never an offscreen
     * draw of the whole album. Switch ink only when it covers a label's centre. */
    private final class PageRail extends LinearLayout {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF start=new RectF(), lens=new RectF();
        private android.animation.ValueAnimator slide;
        PageRail() {
            super(a);
            setPadding(dp(4),0,dp(4),0);
            setGravity(Gravity.CENTER_VERTICAL);
            paint.setColor(theme.accent);
        }
        void select(int index) {
            if (slide!=null) slide.cancel();
            View target=getChildAt(index);
            for (int i=0;i<getChildCount();i++) {
                View tab=getChildAt(i);
                if (tab.isSelected()!=(tab==target)) tab.setSelected(tab==target);
            }
            // The labels have fixed dimensions. A new selection only needs
            // scrolling and paint, not a full measure of the rail and its siblings.
            if (target.isLaidOut() && getParent() instanceof HorizontalScrollView viewport) {
                int center=target.getLeft()-(viewport.getWidth()-target.getWidth())/2;
                viewport.scrollTo(center,0);
            }
            if (!theme.animate || lens.isEmpty() || !isAttachedToWindow()
                    || !target.isLaidOut() || target.getLeft()==lens.left) {
                snap();
                return;
            }
            start.set(lens);
            slide=android.animation.ValueAnimator.ofFloat(0,1);
            slide.setDuration(Math.round(theme.response*590));
            slide.setInterpolator(theme.bounce);
            slide.addUpdateListener(anim->{
                float t=anim.getAnimatedFraction();
                float stretch=dp(4)*4*t*(1-t);
                lens.set(start.left+(target.getLeft()-start.left)*t-stretch,start.top,
                        start.right+(target.getRight()-start.right)*t+stretch,start.bottom);
                invalidate();
            });
            slide.start();
        }
        private void snap() {
            if (slide!=null) slide.cancel();
            View target=getChildAt(page);
            lens.set(target.getLeft(),target.getTop(),target.getRight(),target.getBottom());
            invalidate();
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
            super.onLayout(changed,l,t,r,b);
            if (changed || slide==null || !slide.isRunning()) snap();
        }
        @Override protected void dispatchDraw(Canvas c) {
            c.drawRoundRect(lens,dp(24),dp(24),paint);
            for (int i=0;i<getChildCount();i++) {
                TextView v=(TextView)getChildAt(i);
                float x=(v.getLeft()+v.getRight())*.5f;
                int color=x>=lens.left && x<lens.right?theme.accentInk:theme.ink;
                if (v.getCurrentTextColor()!=color) v.setTextColor(color);
            }
            super.dispatchDraw(c);
        }
        @Override protected void onDetachedFromWindow() {
            if (slide!=null) slide.cancel();
            super.onDetachedFromWindow();
        }
    }
    private HorizontalScrollView scroller(LinearLayout line) {
        // Size against the actual window. Short strips share available space and
        // long strips scroll to the selection only after a user change or resize.
        HorizontalScrollView scroll=new HorizontalScrollView(a) {
            private View focusedChoice;
            private int viewport, sizedFor;
            @Override protected void onMeasure(int ws,int hs) {
                int width=MeasureSpec.getSize(ws);
                if (width>0 && sizedFor!=width) {
                    sizedFor=width;
                    boolean rail=line==tabs;
                    int count=line.getChildCount();
                    int available=width-line.getPaddingLeft()-line.getPaddingRight();
                    int tabInset=dp(14);
                    if (rail && count>0) {
                        // Keep all five labels on a single row as soon as they
                        // fit. Base room on the actual typeface and font scale.
                        int total=0;
                        for (int i=0;i<count;i++) {
                            TextView tab=(TextView)line.getChildAt(i);
                            total+=Math.max(dp(48),(int)Math.ceil(tab.getPaint().measureText(tab.getText().toString()))+dp(12));
                        }
                        if (total<=available) tabInset=dp(12);
                    }
                    for (int i=0;i<count;i++) {
                        View child=line.getChildAt(i);
                        int size=child.getMinimumWidth();
                        if (rail) {
                            TextView tab=(TextView)child;
                            int text=(int)Math.ceil(tab.getPaint().measureText(tab.getText().toString()));
                            size=Math.min(Math.max(dp(48),text+tabInset),Math.max(dp(48),width-dp(8)));
                        }
                        if (size==0) continue; // quick colors have fixed tap targets
                        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)child.getLayoutParams();
                        p.width=size;
                        available-=size+p.leftMargin+p.rightMargin;
                    }
                    if (available>0 && count>0 && (rail || line.getChildAt(0).getMinimumWidth()>0)) {
                        for (int i=0;i<count;i++) line.getChildAt(i).getLayoutParams().width+=available/count;
                    }
                }
                super.onMeasure(ws,hs);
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
        scroll.setHorizontalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(dp(line==tabs ? 16 : 8));
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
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
    private TextView label(String title,int size,int color) {
        TextView t=ui.text(title,size,color);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
    private int textWidth(TextView t) {
        return (int)Math.ceil(t.getPaint().measureText(t.getText().toString()));
    }
    private TextView button(String text,Runnable action) {
        TextView b=ui.button(text,action);
        b.setOnClickListener(v->{ Joi.feedback(v); action.run(); });
        b.setMaxLines(1);
        b.setEllipsize(TextUtils.TruncateAt.END);
        return b;
    }
    private TextView iconButton(String name,Runnable action) {
        TextView b=button("",action);
        b.setBackground(null);
        b.setContentDescription(name);
        Drawable glyph=JoiToolIcon.forTool(name);
        glyph.setTint(theme.ink);
        b.setForeground(glyph);
        return b;
    }
    private void showPage(int index) {
        positions[page]=sub;
        roles[page]=role;
        page=index;
        sub=positions[page];
        role=roles[page];
        tabs.select(index);
        controls();
        toolScroll.scrollTo(0,0);
    }
    private LinearLayout strip(int h) {
        LinearLayout row=line();
        tools.addView(scroller(row),lp(-1,dp(h)));
        return row;
    }
    private final GradientDrawable[] colorChips=new GradientDrawable[ROLES.length];
    private final GradientDrawable[] quickChips=new GradientDrawable[5];
    private final int[] quickColors=new int[5];
    private Colors picker;
    private final TextView[] colorModes=new TextView[ROLES.length];
    private TextView automaticColor;
    private int roleColor(int index) {
        int automatic=index==4?palette.base:index==3?Color.WHITE:index==1?palette.detail:palette.ink;
        return draft.color(index,automatic);
    }
    private static void tint(GradientDrawable chip,int color) {
        ColorStateList fill=chip.getColor();
        if (fill==null || fill.getDefaultColor()!=color) chip.setColor(color);
    }
    private void bindSwatches() {
        for (int i=0;i<ROLES.length;i++) {
            if (colorChips[i]==null) continue;
            tint(colorChips[i],roleColor(i));
            TextView mode=colorModes[i];
            String status=draft.get("c"+i)==0?"Automatic":"Custom";
            if (!status.contentEquals(mode.getText())) {
                mode.setText(status);
                ((View)mode.getParent()).setContentDescription(ROLES[i]+", "+status);
            }
        }
        quickColors[0]=palette.base;
        quickColors[1]=palette.accent;
        quickColors[2]=ColorUtils.blendARGB(palette.base,WHITE,.55f);
        quickColors[3]=WHITE;
        quickColors[4]=Color.BLACK;
        for (int i=0;i<quickColors.length;i++) {
            if (quickChips[i]!=null) tint(quickChips[i],quickColors[i]);
        }
        if (automaticColor!=null) automaticColor.setSelected(draft.get("c"+role)==0);
        if (picker!=null) picker.sync(roleColor(role));
    }
    private void circle(LinearLayout target,String name,boolean selected,Runnable action) {
        LinearLayout group=column();
        group.setGravity(Gravity.CENTER);
        int ink=selected?theme.accentInk:theme.ink;
        TextView face=label("Aa",20,ink);
        face.setBackground(selected?round(theme.accent,24,false):ui.pane(24,false));
        int index=java.util.Arrays.asList(ROLES).indexOf(name);
        if (page==3) {
            face.setTypeface(Typeface.create(JoiStyle.FAMILIES[
                    draft.range("f"+index,0,JoiStyle.FAMILIES.length-1)],Typeface.NORMAL));
        } else if (page==2) {
            face.setText("");
            GradientDrawable rim=round(theme.surface,24,false);
            rim.setStroke(dp(selected?2:1),selected?theme.accent:theme.rim);
            face.setBackground(rim);
            colorChips[index]=round(roleColor(index),22,true);
            face.setForeground(new android.graphics.drawable.InsetDrawable(colorChips[index],dp(6)));
        } else {
            Drawable glyph=JoiToolIcon.forTool(name);
            if (glyph!=null) {
                face.setText("");
                glyph.setTint(ink);
                face.setForeground(glyph);
            }
        }
        group.addView(face,lp(dp(48),dp(48)));
        TextView title=label(name,12,selected?theme.ink:theme.secondary);
        if (selected) title.setTypeface(ui.strong);
        group.addView(title,lp(-1,dp(23)));
        String description=name;
        int minWidth=Math.max(dp(62),textWidth(title)+dp(10));
        if (page==2) {
            String state=draft.get("c"+index)==0?"Automatic":"Custom";
            TextView mode=label(state,10,theme.secondary);
            colorModes[index]=mode;
            group.addView(mode,lp(-1,dp(15)));
            minWidth=Math.max(minWidth,(int)Math.ceil(mode.getPaint().measureText("Automatic"))+dp(6));
            description+=", "+state;
        }
        group.setFocusable(true);
        group.setContentDescription(description);
        group.setSelected(selected);
        group.setOnClickListener(v->{ Joi.feedback(v); action.run(); });
        group.setMinimumWidth(minWidth);
        target.addView(group,lp(minWidth,-1));
    }
    private void choices(String key,String... names) {
        boolean crop=key.equals("crop");
        LinearLayout row=strip(crop?74:56);
        if (!crop) {
            row.setPadding(dp(3),0,dp(3),0);
            ((View)row.getParent()).setBackground(ui.pane(28,false));
        }
        for (int i=0;i<names.length;i++) {
            int k=i;
            boolean selected=draft.get(key)==i;
            if (crop) {
                String cover=photo==null?this.row.item.art:photo;
                ImageView tile=new ImageView(a);
                tile.setScaleType(i==2?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);
                tile.setBackground(ui.pane(13,false));
                tile.setClipToOutline(true);
                // Draw the ring above the artwork, even on edge-to-edge thumbnails.
                GradientDrawable ring=round(Color.TRANSPARENT,13,false);
                ring.setStroke(dp(selected?2:1),selected?theme.accent:theme.rim);
                tile.setForeground(ring);
                int inset=dp(i==1?9:3);
                tile.setPadding(inset,inset,inset,inset);
                com.bumptech.glide.Glide.with(a).load(cover).placeholder(new MeeTuneCover(this.row.item.title))
                        .override(dp(92)).dontAnimate().into(tile);
                LinearLayout box=column();
                box.setGravity(Gravity.CENTER);
                box.setContentDescription(names[i]);
                box.setSelected(selected);
                box.setFocusable(true);
                box.setOnClickListener(v->{ Joi.feedback(v); chooseInPlace(row,key,k); });
                box.addView(tile,lp(dp(i==4?36:i==0?57:48),dp(48)));
                TextView name=label(names[i],11,selected?theme.ink:theme.secondary);
                box.addView(name,lp(-1,dp(22)));
                box.setMinimumWidth(Math.max(dp(62),textWidth(name)+dp(10)));
                row.addView(box,lp(box.getMinimumWidth(),-1));
                continue;
            }
            TextView t=button(names[i],()->chooseInPlace(row,key,k));
            t.setPadding(dp(8),0,dp(8),0);
            t.setSelected(selected);
            if (!selected) t.setBackground(choiceSurface(false));
            if (key.length()==2 && key.charAt(0)=='f' && k<JoiStyle.FAMILIES.length)
                t.setTypeface(Typeface.create(JoiStyle.FAMILIES[k],Typeface.NORMAL));
            t.setMinimumWidth(Math.max(dp(72),textWidth(t)+dp(24)));
            row.addView(t,lp(t.getMinimumWidth(),dp(48)));
        }
    }

    private Drawable choiceSurface(boolean selected) {
        return selected ? new RippleDrawable(ColorStateList.valueOf(theme.light?0x20111322:0x28ffffff),
                round(theme.accent,24,false),null)
                : new RippleDrawable(ColorStateList.valueOf(theme.rim),null,round(WHITE,24,false));
    }

    // Keep the pressed control, focus and loaded thumbnails in place. Replacing the
    // panel here would also cancel the rebound animation and restart Glide.
    private void chooseInPlace(LinearLayout row,String key,int index) {
        if (key.equals("useLogo") || page==3) {
            set(key,index); // The logo picker and the Aa samples have extra bindings.
            return;
        }
        if (draft.get(key)==index) return;
        checkpoint();
        draft.put(key,index);
        refresh(key);
        for (int i=0;i<row.getChildCount();i++) {
            View choice=row.getChildAt(i);
            boolean selected=i==index;
            if (choice.isSelected()==selected) continue;
            choice.setSelected(selected);
            if (key.equals("crop")) {
                LinearLayout box=(LinearLayout)choice;
                GradientDrawable ring=(GradientDrawable)box.getChildAt(0).getForeground();
                ring.setStroke(dp(selected?2:1),selected?theme.accent:theme.rim);
                ((TextView)box.getChildAt(1)).setTextColor(selected?theme.ink:theme.secondary);
            } else choice.setBackground(choiceSurface(selected));
        }
        ((View)row.getParent()).requestLayout(); // keep the selected option in view
        rememberPanel();
    }

    private void adjust(String key,String title,int low,int high) {
        LinearLayout line=line();
        line.setBackground(ui.pane(26,false));
        line.setPaddingRelative(dp(14),0,dp(4),0);
        TextView name=label(title,13,theme.ink);
        name.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        line.addView(name,lp(Math.min(dp(88),textWidth(name)+dp(6)),-1));
        TextView valueLabel=label(String.valueOf(draft.range(key,low,high)),13,theme.ink);
        valueLabel.setTypeface(Typeface.MONOSPACE);
        valueLabel.setFontFeatureSettings("tnum");
        line.addView(valueLabel,lp(dp(38),-1));
        SeekBar seek=new SeekBar(a);
        seek.setMin(low);
        seek.setMax(high);
        seek.setProgress(draft.range(key,low,high));
        seek.setContentDescription(title);
        seek.setProgressTintList(ColorStateList.valueOf(theme.light?theme.ink:theme.accent));
        seek.setThumbTintList(ColorStateList.valueOf(theme.light?theme.ink:theme.accent));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(Joi.alpha(theme.ink,52)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            boolean moving, recorded;
            public void onStartTrackingTouch(SeekBar v) { moving=true; recorded=false; }
            public void onStopTrackingTouch(SeekBar v) { moving=false; }
            public void onProgressChanged(SeekBar v,int value,boolean user) {
                if (!user || value==draft.get(key)) return;
                if (!moving || !recorded) { checkpoint(); recorded=true; }
                if ((value==low || value==high || value==0) && Joi.Option.HAPTIC.on(a))
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                valueLabel.setText(String.valueOf(value));
                draft.put(key,value);
                schedule(key);
            }
        });
        line.addView(seek,new LinearLayout.LayoutParams(0,dp(48),1));
        tools.addView(line,lp(-1,dp(52)));
    }
    private void clearPanels() {
        java.util.Arrays.fill(panels,null);
    }
    private void rememberPanel() {
        panels[page]=tools;
        panelSub[page]=sub;
        panelRole[page]=role;
    }

    private void controls() {
        LinearLayout next=panelSub[page]==sub && panelRole[page]==role ? panels[page] : null;
        if (next!=null && next==tools) return;
        toolSlot.removeAllViews();
        tools=next==null ? column() : next;
        if (next==null) {
            tools.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
            GradientDrawable space=round(Color.TRANSPARENT,0,false);
            space.setSize(1,dp(6));
            tools.setDividerDrawable(space);
            buildControls();
            rememberPanel();
        }
        if (next==null) toolSlot.addView(tools,new FrameLayout.LayoutParams(-1,-2));
        else toolSlot.addView(tools);
        lyricPreview();
    }

    // The album itself has no lyrics. Show the title in this collection's lyric
    // style only while editing that role. This never requests or starts playback.
    private void lyricPreview() {
        boolean visible=(page==2 || page==3) && role==3;
        lyricsSample.setVisibility(visible?View.VISIBLE:View.GONE);
        if (!visible) return;
        JoiStyle style=comparing?savedStyle:draft;
        int ink=style.lyricsInk();
        int bg=ColorUtils.calculateContrast(ink,Color.BLACK)>=4.5?Color.BLACK:Color.WHITE;
        if (lyricsSample.getCurrentTextColor()!=ink) lyricsSample.setTextColor(ink);
        if (lyricBackdrop!=bg) {
            lyricBackdrop=bg;
            lyricsSample.setBackground(round(bg,22,true));
        }
        int font=style.range("f3",0,JoiStyle.FAMILIES.length-1);
        if (lyricFont!=font) {
            lyricFont=font;
            if (font==0) lyricsSample.setTypeface(Typeface.DEFAULT_BOLD);
            else style.type(lyricsSample,3);
        }
    }

    private void buildControls() {
        LinearLayout row=strip(page==2?88:76);
        if (page==2 || page==3) {
            for (int i=0;i<(page==2?5:4);i++) {
                int k=i;
                circle(row,ROLES[i],role==i,()->{
                    if (role==k) return;
                    if (page==2) panels[2]=null;
                    role=k;
                    controls();
                });
            }
            if (page==3) {
                choices("f"+role,JoiStyle.FONTS);
                if (role==3) tools.addView(button("Lyrics studio",this::lyricsStudio),lp(-1,dp(48)));
            }
            else {
                LinearLayout swatches=line();
                TextView auto=button("Automatic",()->set("c"+role,0));
                automaticColor=auto;
                auto.setPadding(dp(8),0,dp(8),0);
                auto.setSelected(draft.get("c"+role)==0);
                swatches.addView(auto,lp(Math.min(dp(120),textWidth(auto)+dp(20)),dp(48)));
                TextView hex=button("HEX",this::hex);
                hex.setContentDescription("Enter "+ROLES[role]+" hex color");
                hex.setPadding(dp(4),0,dp(4),0);
                LinearLayout.LayoutParams hexLayout=lp(dp(56),dp(48));
                hexLayout.setMarginStart(dp(6));
                swatches.addView(hex,hexLayout);
                LinearLayout quick=line();
                String[] labels={"Album background","Album accent","Pale tint","White","Black"};
                for (int i=0;i<quickColors.length;i++) {
                    int k=i;
                    View v=new View(a);
                    quickChips[k]=round(theme.surface,24,true);
                    v.setBackground(new android.graphics.drawable.InsetDrawable(quickChips[k],dp(7)));
                    v.setContentDescription(labels[k]);
                    v.setOnClickListener(x->{ Joi.feedback(x); set("c"+role,quickColors[k]); });
                    v.setFocusable(true);
                    quick.addView(v,lp(dp(48),dp(48)));
                }
                swatches.addView(scroller(quick),new LinearLayout.LayoutParams(0,dp(48),1));
                tools.addView(swatches,lp(-1,dp(48)));
                picker=new Colors(roleColor(role));
                tools.addView(picker,lp(-1,dp(79)));
                bindSwatches();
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
            circle(row,names[i],sub==i,()->{
                if (page==0 && k==5) choose.accept(false);
                else if (page==0 && k==8) looks();
                else if (page==1 && k==0 && id!=null) { sub=0; controls(); title(); }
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

    /** One surface and one scroll container for menus, editors and appearance. */
    private final class Sheet {
        final Dialog dialog=new Dialog(a,android.R.style.Theme_Material_Dialog_NoActionBar);
        final LinearLayout content=column();
        Sheet(String name) {
            if (popup!=null) popup.dismiss();
            popup=dialog;
            dialog.setOnDismissListener(d->{ if (popup==dialog) popup=null; });
            LinearLayout body=column();
            body.setBackground(ui.pane(28,true));
            body.setPadding(dp(12),dp(12),dp(12),dp(14));
            LinearLayout bar=line();
            TextView title=label(name,18,theme.ink);
            title.setTypeface(ui.strong);
            title.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            title.setPaddingRelative(dp(6),0,dp(6),0);
            title.setMaxLines(2);
            bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            bar.addView(button("Close",dialog::dismiss),lp(-2,dp(48)));
            body.addView(bar,lp(-1,-2));
            ScrollView scroll=new ScrollView(a);
            scroll.addView(content,new FrameLayout.LayoutParams(-1,-2));
            body.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
            dialog.setContentView(body);
            Window w=dialog.getWindow();
            if (w!=null) {
                w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                int screen=root.getWidth()>0?root.getWidth():a.getResources().getDisplayMetrics().widthPixels;
                w.setLayout(Math.min(dp(440),screen-dp(24)),WindowManager.LayoutParams.WRAP_CONTENT);
            }
        }
        void section(String title) {
            TextView label=ui.text(title,13,theme.secondary);
            label.setPaddingRelative(dp(8),dp(8),dp(8),0);
            ui.add(content,label,6);
        }
        TextView action(String title,Runnable run) {
            TextView button=button(title,()->{ dialog.dismiss(); run.run(); });
            button.setMaxLines(3);
            button.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            button.setPaddingRelative(dp(16),dp(9),dp(16),dp(9));
            ui.add(content,button,6);
            return button;
        }
        EditText input(String value,String hint) {
            EditText field=new EditText(a);
            field.setHint(hint);
            field.setText(value);
            field.setTypeface(ui.body);
            field.setTextColor(theme.ink);
            field.setHintTextColor(theme.secondary);
            field.setMinHeight(dp(52));
            field.setPadding(dp(16),dp(12),dp(16),dp(12));
            field.setBackground(ui.pane(20,false));
            field.setSelectAllOnFocus(true);
            ui.add(content,field,12);
            return field;
        }
        void show() { dialog.show(); }
    }

    @Override protected void onStop() {
        if (popup!=null) popup.dismiss();
        root.removeCallbacks(frame);
        pending=false;
        pendingKey=null;
        super.onStop();
    }
    private void title() {
        Sheet sheet=new Sheet("Display title");
        EditText field=sheet.input(draft.string("title"),row.item.title);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(160)});
        sheet.action("Apply",()->{
            checkpoint();
            draft.put("title",field.getText().toString().trim());
            draft.put("useLogo",0);
            draft.put("visibility",1);
            sub=0;
            refresh();
            controls();
        }).setSelected(true);
        sheet.action("Original",()->{
            checkpoint();
            draft.put("title",null);
            draft.put("useLogo",0);
            draft.put("visibility",1);
            refresh();
            controls();
        });
        sheet.show();
    }

    private void hex() {
        Sheet sheet=new Sheet(ROLES[role]+" color");
        EditText field=sheet.input(String.format(java.util.Locale.ROOT,"#%06X",roleColor(role)&0xffffff),"#RRGGBB");
        field.setSingleLine();
        field.setTypeface(Typeface.MONOSPACE);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        TextView apply=button("Apply",()->{
            String code=field.getText().toString().trim().replaceFirst("^#","");
            if (!code.matches("[0-9a-fA-F]{6}")) { field.setError("Enter six hex digits, such as #FFB891"); return; }
            set("c"+role,Color.parseColor("#"+code));
            sheet.dialog.dismiss();
        });
        apply.setSelected(true);
        ui.add(sheet.content,apply,10);
        sheet.show();
    }
    private void looks() {
        Sheet sheet=new Sheet("Choose a look");
        for (int i=0;i<JoiStyle.LOOKS.length;i++) {
            int index=i;
            TextView t=sheet.action(JoiStyle.LOOKS[i],()->{
                checkpoint();
                draft.look(index);
                refresh();
                controls();
            });
            JoiStyle sample=new JoiStyle();
            sample.look(index);
            sample.type(t,0);
            t.setTextSize(15);
            t.setTextColor(sample.color(2,palette.ink));
            t.setBackground(round(sample.color(4,palette.base),24,true));
        }
        sheet.show();
    }

    private void appearance(String key,Object value) {
        if (value instanceof Boolean) appearance.edit().putBoolean(key,(Boolean)value).apply();
        else appearance.edit().putInt(key,(Integer)value).apply();
        style();
        chrome();
    }
    private void appearance() {
        Sheet sheet=new Sheet("Editor appearance");
        sheet.section("Surface");
        String[] modes={"Midnight","Sky","AMOLED"};
        var surfaces=ui.choices(modes,sheet.dialog::dismiss,index->appearance("surface",index));
        surfaces.select(theme.light?1:theme.amoled?2:0);
        ui.add(sheet.content,surfaces,8);
        sheet.section("Motion");
        var motion=ui.choices(new String[]{"Calm","Normal","Bouncy","Jelly"},sheet.dialog::dismiss,
                index->appearance("profile",index));
        motion.select(appearance.getInt("profile",1));
        ui.add(sheet.content,motion,8);
        ui.add(sheet.content,ui.switchControl("System font",appearance.getBoolean("systemFont",false),on->{
            sheet.dialog.dismiss();
            appearance("systemFont",on);
        }),10);
        if (!Glass.isSolid()) ui.add(sheet.content,ui.switchControl("Reduce transparency",theme.solid,on->{
            sheet.dialog.dismiss();
            appearance("solid",on);
        }),4);
        sheet.show();
    }
    private void lyricsStudio() { LyricsStudio.show(a,null); }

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
        Sheet sheet=new Sheet(id==null?"Joi defaults":"Joi editor");
        sheet.section("Design");
        sheet.action("Automatic palette and motion",this::automatic);
        sheet.action("Choose a look",this::looks);
        if (id!=null) {
            sheet.action(defaults?"Save only here":"Also set as default",()->{
                checkpoint();
                defaults=!defaults;
                refresh(); controls();
            });
            sheet.action("Use current defaults",()->{
                checkpoint();
                draft=JoiStyle.read(a,null);
                inherit=true; defaults=false;
                refresh(); controls();
            });
        }
        sheet.section("Reusable styles");
        sheet.action("Copy style",this::copyStyle);
        sheet.action("Paste style",this::pasteStyle);
        sheet.action("Save preset",()->{
            MeeTune.prefs(a).edit().putString("joi_saved_preset",draft.portable().toString()).apply();
            Toast.makeText(a,"Reusable style saved",Toast.LENGTH_SHORT).show();
        });
        sheet.action("Apply saved preset",()->{
            String saved=MeeTune.prefs(a).getString("joi_saved_preset",null);
            if (saved==null) { Toast.makeText(a,"Save a preset first",Toast.LENGTH_SHORT).show(); return; }
            checkpoint(); draft.replaceStyle(new JoiStyle(saved));
            refresh(); controls();
        });
        sheet.section("Settings");
        sheet.action("Editor appearance",this::appearance);
        sheet.action("Lyrics studio",this::lyricsStudio);
        sheet.section("Restore");
        if (id!=null && !draft.string("logo").isEmpty()) sheet.action("Remove logo",()->{
            checkpoint(); draft.put("useLogo",0); draft.put("logo",null); refresh(); controls();
        });
        if (id!=null && photo!=null) sheet.action("Restore original cover",()->{
            checkpoint(); photo=null; video=false; album.load(null,false); refresh(); controls();
        });
        sheet.action(id==null?"Reset default design":"Reset design",()->{
            checkpoint(); draft=new JoiStyle(); refresh(); controls();
        });
        sheet.show();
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
        refresh(key);
        if (page==2 && key.equals("c"+role)) rememberPanel();
        else controls();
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
    private final Runnable frame=()->{
        String key=pendingKey;
        pending=false;
        pendingKey=null;
        if (isShowing()) refresh(key);
    };
    private void schedule(String key) {
        if (pending) {
            // Two fingers may operate different sliders in one frame.
            if (!key.equals(pendingKey)) pendingKey=null;
            return;
        }
        pendingKey=key;
        pending=true;
        root.postOnAnimation(frame);
    }
    private void refresh() { refresh(null); }
    private void refresh(String key) {
        if (pending) {
            root.removeCallbacks(frame);
            if (!TextUtils.equals(key,pendingKey)) key=null;
            pending=false;
            pendingKey=null;
        }
        if (comparing) compare(false);
        clearPanels();
        album.adjust(draft,key);
        if (page==2 && ("c3".equals(key) || "c0".equals(key))) bindSwatches();
        lyricPreview();
        String note=defaults?"Also saves defaults":"Hold to compare";
        if (!note.contentEquals(hint.getText())) hint.setText(note);
        // The actively edited numeric value usually differs. Serialize a draft only
        // when we need to distinguish a real reset from a change to another field.
        boolean changed=defaults || inherit || !TextUtils.equals(photo,initialPhoto)
                || (key!=null && savedStyle.get(key)!=draft.get(key)) || !original.equals(draft.toString());
        done.setEnabled(changed);
        done.setSelected(done.isEnabled());
        done.setAlpha(done.isEnabled()?1f:.54f);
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
        private final float[] hsv=new float[3], pure={0f,1f,1f};
        private final RectF rect=new RectF();
        private Shader rainbow, value, saturation;
        private boolean hue, dragging;
        void sync(int color) {
            if (!dragging && Color.HSVToColor(hsv)!=color) {
                Color.colorToHSV(color,hsv);
                invalidate();
            }
        }
        Colors(int color) {
            super(a);
            Color.colorToHSV(color,hsv);
            setContentDescription("Color picker. Hue above, saturation and brightness below.");
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            rainbow=new LinearGradient(dp(9),0,w-dp(9),0,new int[]{Color.RED,Color.YELLOW,Color.GREEN,
                    Color.CYAN,Color.BLUE,Color.MAGENTA,Color.RED},null,Shader.TileMode.CLAMP);
            value=new LinearGradient(0,dp(34),0,h-dp(9),Color.TRANSPARENT,Color.BLACK,Shader.TileMode.CLAMP);
            saturation=new LinearGradient(dp(9),0,w-dp(9),0,Color.WHITE,0x00ffffff,Shader.TileMode.CLAMP);
        }
        @Override protected void onDraw(Canvas canvas) {
            float x=dp(9), r=getWidth()-x, bottom=getHeight()-dp(9);
            brush.setShader(rainbow);
            rect.set(x,dp(8),r,dp(26));
            canvas.drawRoundRect(rect,x,x,brush);
            rect.set(x,dp(34),r,bottom);
            pure[0]=hsv[0];
            brush.setShader(null);
            brush.setColor(Color.HSVToColor(pure));
            canvas.drawRoundRect(rect,x,x,brush);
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
            if (e.getActionMasked()==MotionEvent.ACTION_CANCEL) {
                dragging=false;
                if (picker==this && getParent()!=null) schedule("c"+role);
                return true;
            }
            if (e.getActionMasked()==MotionEvent.ACTION_DOWN) {
                if (getWidth()<=dp(18) || getHeight()<=dp(43)) return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                dragging=true;
                checkpoint();
                hue=e.getY()<dp(30);
            }
            float x=Math.max(0,Math.min(1,(e.getX()-dp(9))/(getWidth()-dp(18))));
            if (hue) {
                hsv[0]=360*x;
                if (hsv[1]==0) hsv[1]=.8f;
                if (hsv[2]==0) hsv[2]=1f;
            }
            else {
                hsv[1]=x;
                hsv[2]=1-Math.max(0,Math.min(1,(e.getY()-dp(34))/(getHeight()-dp(43))));
            }
            draft.put("c"+role,Color.HSVToColor(hsv));
            invalidate();
            if (e.getActionMasked()==MotionEvent.ACTION_UP) {
                dragging=false;
                refresh("c"+role);
                rememberPanel();
            } else schedule("c"+role);
            return true;
        }
    }
}
