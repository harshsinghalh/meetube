package com.newtube.mobile.ui.hable;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.io.File;

/** A detail page inside Hable. Downloads outlive a rotation. Trial phrases never reach the router. */
final class SpeechPreferences {
    private final HableSettings host;
    private final Profile profile;
    private final HableViews ui;
    private final LinearLayout page;
    private final File root;
    private final PackRow[] rows=new PackRow[2];
    private TextView headline, detail, trial, status;
    private HableViews.Choices engines;
    private TinyVoice voice;
    private boolean supported,closed;
    private int previousJob=-1;
    private final Runnable poll=this::refresh;

    SpeechPreferences(HableSettings host,Profile profile,HableViews ui,LinearLayout page){
        this.host=host;this.profile=profile;this.ui=ui;this.page=page;
        root=SpeechStore.root(host);
        LinearLayout intro=card(4);
        headline=title("Recognition");
        ui.add(intro,headline,0);
        detail=body("");
        ui.add(intro,detail,6);
        engines=ui.new Choices();
        String[] labels={"Android","English","हिन्दी","Hinglish"};
        for(int i=0;i<labels.length;i++){
            int index=i;
            TextView button=ui.button(labels[i],()->{
                if(profile.engine==index)return;
                stopTrial();
                profile.engine=index;profile.save(host,false);
                engines.select(index);
                previousJob=-1;
                refresh();
            });
            button.setBackground(null);
            button.setPadding(ui.dp(5),ui.dp(6),ui.dp(5),ui.dp(6));
            button.setTextColor(ui.theme.ink);
            button.setTextSize(14);
            engines.addView(button);
        }
        engines.select(profile.engine);
        ui.add(intro,engines,15);
        trial=ui.button("Test microphone",this::trySpeech);
        ui.add(intro,trial,12);
        status=body("");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(intro,status,8);
        ui.add(page,title("Offline languages"),23);
        rows[0]=new PackRow(SpeechPacks.EN,"English","EN","33.7 MiB","39 MiB");
        rows[1]=new PackRow(SpeechPacks.HI,"हिन्दी  ·  Hindi","हि","32.2 MiB","44 MiB");
        TextView foot=body("TinyASR  ·  v10    /    8bdecc4d\nEach pack includes speech detection. Downloads come from GitHub. Your audio stays on this device with TinyASR.");
        foot.setPadding(ui.dp(6),0,ui.dp(6),ui.dp(18));
        ui.add(page,foot,15);
        refresh();
        SpeechStore.IO.execute(()->{
            boolean loaded=TinyAsrNative.available();
            host.runOnUiThread(()->{if(!closed){supported=loaded;previousJob=-1;refresh();}});
        });
    }
    private TextView body(String label){
        TextView text=ui.text(label,14,ui.theme.secondary);
        text.setLineSpacing(ui.dp(3),1);
        return text;
    }
    private TextView title(String label){
        TextView text=ui.text(label,19,ui.theme.ink);
        text.setTypeface(ui.strong);
        if(Build.VERSION.SDK_INT>=28)text.setAccessibilityHeading(true);
        return text;
    }
    private LinearLayout card(int gap){
        LinearLayout card=ui.box(true);
        card.setBackground(ui.pane(25,false));
        int p=ui.dp(16);card.setPadding(p,p,p,p);
        ui.add(page,card,gap);
        return card;
    }

    private final class PackRow {
        final int lang;
        final String label,download,storage;
        final LinearLayout container,actions;
        final TextView meta,detail,action;
        PackRow(int lang,String label,String glyph,String download,String storage){
            this.lang=lang;this.label=label;this.download=download;this.storage=storage;
            container=card(10);
            LinearLayout row=ui.box(false);
            TextView mark=ui.text(glyph,17,ui.theme.accentInk);
            mark.setGravity(Gravity.CENTER);mark.setTypeface(ui.strong);
            mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            mark.setBackground(ui.glass(18,ui.theme.accent,ui.theme.accent));
            row.addView(mark,new LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)));
            LinearLayout info=ui.box(true);
            ui.weight(row,info,13);
            TextView name=ui.text(label,17,ui.theme.ink);name.setTypeface(ui.strong);
            ui.add(info,name,0);
            meta=body("");
            ui.add(info,meta,3);
            ui.add(container,row,0);
            detail=body("");
            ui.add(container,detail,10);
            action=ui.button("Download",()->{
                if(SpeechStore.current()==lang)SpeechStore.cancel();
                else start(SpeechStore.Action.INSTALL);
            });
            ui.add(container,action,12);
            actions=ui.box(true);ui.add(container,actions,0);
        }
        void start(SpeechStore.Action op){
            if(SpeechStore.busy())return;
            stopTrial();
            SpeechStore.start(host,lang,op);
            previousJob=-1;refresh();
        }
        void bind(int active){
            boolean installed=SpeechPacks.ready(root,lang);
            boolean chosen=(profile.engine & lang)!=0;
            meta.setText(installed?(chosen?"Selected  ·  "+storage:"On device  ·  "+storage):download+" download");
            detail.setText(installed?"Available offline":"Needs "+storage+" after installation");
            action.setText(active==lang?(SpeechStore.downloading()?"Cancel download":"Updating…"):installed?"Verify and reinstall":"Download "+label);
            action.setEnabled((active==lang && SpeechStore.downloading()) || (active==0 && supported));
            action.setAlpha(action.isEnabled()?1f:.55f);
            action.setSelected(active==0 && !installed && chosen && supported);
            action.setContentDescription(action.getText()+(installed?" "+label:""));
            actions.removeAllViews();
            if(active!=0)return;
            if(SpeechPacks.previous(root,lang)){
                ui.add(actions,ui.button("Restore previous copy",()->start(SpeechStore.Action.RESTORE)),8);
            }
            if(installed || SpeechPacks.leftovers(root,lang)){
                TextView remove=ui.button(installed?"Remove "+label:"Clear unfinished download",()->{
                    actions.removeAllViews();
                    ui.add(actions,body("Remove "+label+" and its saved copies?"),10);
                    ui.add(actions,ui.button("Keep files",()->bind(SpeechStore.current())),8);
                    ui.add(actions,ui.button("Confirm removal",()->start(SpeechStore.Action.REMOVE)),8);
                });
                ui.add(actions,remove,8);
            }
        }
    }

    void refresh(){
        page.removeCallbacks(poll);
        if(closed)return;
        int active=SpeechStore.current();
        if(previousJob!=active){
            previousJob=active;
            for(PackRow row:rows)row.bind(active);
            int mode=profile.engine;
            boolean ready=mode!=0 && supported && SpeechPacks.ready(root,mode);
            headline.setText(mode==0?"Android speech":ready?"Ready offline":"Set up offline speech");
            detail.setText(mode==0?"Uses your Android speech preferences. Choose a language here to use TinyASR instead.":
                    !supported?"This device needs a compatible TinyASR build. Android speech and typing are still available.":
                    mode==3?"English and Hindi check the same recording. Review each command before sending.":
                    ready?"Review each command before sending. Test a phrase below without controlling playback.":
                    "Download the selected language below. Until then, you can type or select Android.");
            trial.setVisibility(ready && active==0?View.VISIBLE:View.GONE);
            if(voice==null)status.setText(ready && !profile.voice?"Enable Voice commands in Hable to test.":SpeechStore.status);
            status.setVisibility(status.length()>0?View.VISIBLE:View.GONE);
        }
        if(active!=0){
            rows[active-1].detail.setText(SpeechStore.status);
            page.postDelayed(poll,250);
        }
    }

    private void trySpeech(){
        if(voice!=null){stopTrial();return;}
        if(!profile.voice || host.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            show("Enable Voice commands in Hable first.");return;
        }
        trial.setText("Stop test");
        show("Preparing offline speech…");
        voice=new TinyVoice(host,profile.engine,new TinyVoice.Listener(){
            public void ready(){show("Listening · Try “pause” or “दस सेकंड आगे”");}
            public void level(float value){}
            public void partial(String text){if(!text.isEmpty())show(text);}
            public void working(){show("Checking your words…");}
            public void result(String text,String second){
                stopTrial();show(second==null?text:"English  ·  "+text+"\nहिन्दी  ·  "+second);
            }
            public void error(String reason){stopTrial();show(reason);}
        });
        voice.start();
    }
    private void show(String value){status.setText(value);status.setVisibility(View.VISIBLE);}
    void stopTrial(){
        if(voice!=null){voice.close();voice=null;}
        trial.setText("Test microphone");status.setVisibility(View.GONE);
    }
    void close(){closed=true;stopTrial();page.removeCallbacks(poll);}
}
