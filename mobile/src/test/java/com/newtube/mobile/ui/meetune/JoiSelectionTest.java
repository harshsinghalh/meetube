package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

/** Exercise list selection up to the presenter handoff without launching a decoder. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, shadows=JoiSelectionTest.Presenter.class,
        instrumentedPackages="com.liskovsoft.smartyoutubetv2.common.app.presenters")
@ConscryptMode(ConscryptMode.Mode.OFF)
public class JoiSelectionTest {
    @Implements(value=PlaybackPresenter.class, isInAndroidSdk=false)
    public static class Presenter {
        static Video opened;
        @Implementation public void __constructor__(Context c) {}
        @Implementation public void openVideo(Video video) { opened = video; }
    }

    @Test public void directSelectionsAreMusicEvenWithoutAlbumMetadata() {
        MeeTuneActivity activity = Robolectric.buildActivity(MeeTuneActivity.class).get();
        activity.setTheme(R.style.Theme_NewTube);
        RecyclerView list = new RecyclerView(activity);
        RecyclerView suggestions = new RecyclerView(activity);
        suggestions.setVisibility(View.GONE);
        ReflectionHelpers.setField(activity,"mList",list);
        ReflectionHelpers.setField(activity,"mSuggestions",suggestions);
        Object[] tabs = ReflectionHelpers.getField(activity,"mTabs");
        int count = 0;
        for (int tab : new int[]{0,3,2,2}) {
            ReflectionHelpers.setField(activity,"mTab",tab);
            String page = count == 3 ? "meetune:local:music" : null;
            ReflectionHelpers.setField(tabs[tab],"browseId",page);
            MusicApi.Item song = new MusicApi.Item();
            song.videoId = "local:" + (101 + count++);
            song.title = "Test " + count;
            song.subtitle = "Artist";
            song.kind = MusicApi.SONG;
            long request = MeeTune.songRequest();
            activity.open(song, Collections.singletonList(song));
            assertNotNull(Presenter.opened);
            assertEquals(song.videoId, Presenter.opened.videoId);
            assertEquals(song.title, Presenter.opened.title);
            assertNotNull(Presenter.opened.localUri);
            assertTrue(MeeTune.isMusic(Presenter.opened));
            assertTrue(MeeTune.musicPlayer(activity));
            assertTrue(Joi.enabled(activity,Joi.Option.PLAYER));
            assertEquals(0,Joi.Option.START.value(activity));
            assertEquals(request+1, MeeTune.songRequest());
        }
    }

    @Test public void twoHundredRemoteSelectionsKeepTheirIdAndDoNotRouteToPhoneMusic() {
        var activity=Robolectric.buildActivity(MeeTuneActivity.class).get();
        activity.setTheme(R.style.Theme_NewTube);
        ReflectionHelpers.setField(activity,"mList",new RecyclerView(activity));
        RecyclerView suggestions=new RecyclerView(activity);
        suggestions.setVisibility(View.GONE);
        ReflectionHelpers.setField(activity,"mSuggestions",suggestions);
        Object[] tabs=ReflectionHelpers.getField(activity,"mTabs");
        for (int i=0;i<200;i++) {
            int tab=new int[]{0,3,2,2,2}[i%5];
            ReflectionHelpers.setField(activity,"mTab",tab);
            String page=i%5==3 ? "VLsmoke" : i%5==4 ? "MPREsmoke" : null;
            ReflectionHelpers.setField(tabs[tab],"browseId",page);
            MusicApi.Item item=new MusicApi.Item();
            item.kind=MusicApi.SONG;
            item.videoId="TestSong"+(100+i);
            item.title="Selection "+i;
            item.artist="Fixture";
            Presenter.opened=null;
            activity.open(item,Collections.singletonList(item));
            assertNotNull("Skipped selection "+i,Presenter.opened);
            assertEquals(item.videoId,Presenter.opened.videoId);
            assertNull(Presenter.opened.localUri);
            assertTrue(MeeTune.isMusic(Presenter.opened));
        }
    }
}
