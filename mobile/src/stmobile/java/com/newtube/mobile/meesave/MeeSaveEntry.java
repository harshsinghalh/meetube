package com.newtube.mobile.meesave;

import android.app.Activity;
import android.content.Intent;
import android.widget.Toast;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.VideoDownloads;
import com.newtube.mobile.Profiles;
import com.newtube.mobile.downloads.AutoDownload;
import com.newtube.mobile.downloads.DownloadItem;
import com.newtube.mobile.downloads.DownloadMenu;
import com.newtube.mobile.downloads.DownloadPicker;
import com.newtube.mobile.downloads.DownloadRegistry;
import com.newtube.mobile.ui.meetune.MeeTune;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;

/** Bridges to the two existing players and the existing authenticated native download picker. */
public final class MeeSaveEntry {
    static final String LINK = "meesave.link", SONG = "meesave.song";
    private static final Pattern URL = Pattern.compile("(?i)(?<!\\S)https://[^\\s<>]+");
    private MeeSaveEntry() {}

    public static void open(Activity owner) { open(owner, null, false); }

    public static boolean accepts(Activity owner, Video video) {
        return MeeSave.available(owner) && VideoDownloads.canDownload(video)
                && !video.isMovie && video.videoId != null && video.videoId.matches("[a-zA-Z0-9_-]{11}");
    }

    public static void open(Activity owner, Video video, boolean audio) {
        if (video != null && !accepts(owner, video)) return;
        launch(owner, video == null ? null : "https://www.youtube.com/watch?v=" + video.videoId, audio);
    }

    static void launch(Activity owner, String link, boolean song) {
        if (!MeeSave.available(owner) || Profiles.needsUnlock(owner)) {
            Toast.makeText(owner, "Open MeeTube with an unlocked adult profile to use MeeSave.", Toast.LENGTH_LONG).show();
            return;
        }
        owner.startActivity(new Intent(owner, MeeSaveActivity.class).putExtra(LINK, link).putExtra(SONG, song));
    }

    // Only a validated public link crosses the activity boundary. Never forward an Intent or grants.
    static String extract(String text) {
        if (text == null || text.length() > 8192) return null;
        Matcher m = URL.matcher(text);
        if (!m.find()) return null;
        String raw = m.group();
        if (m.find() || text.indexOf("://") != text.lastIndexOf("://")) return null;
        try { return CobaltProtocol.source(raw).toString(); }
        catch (CobaltProtocol.Problem ignored) { return null; }
    }

    static String youtubeId(String link) {
        try {
            HttpUrl u = CobaltProtocol.source(link);
            String path = u.encodedPath();
            String id;
            if (u.host().equals("youtu.be")) id = path.substring(1);
            else if (!u.host().matches("(?:(?:www|m|music)\\.)?youtube\\.com")) return null;
            else if (path.equals("/watch") && u.queryParameterValues("v").size() == 1) id = u.queryParameter("v");
            else if (path.startsWith("/shorts/")) id = path.substring(8);
            else return null;
            return id != null && id.matches("[a-zA-Z0-9_-]{11}") ? id : null;
        } catch (CobaltProtocol.Problem ignored) { return null; }
    }

    static void nativePicker(Activity owner, String id, boolean audio) {
        Video video = Video.from(id);
        if (!accepts(owner, video)) return;
        DownloadItem active = DownloadRegistry.instance(owner).findActive(id);
        if (active != null && Profiles.file("").equals(active.profile)) DownloadMenu.show(owner, active);
        else if (audio) DownloadPicker.show(owner, video, AutoDownload.AUDIO);
        else DownloadPicker.show(owner, video);
    }

    static void play(Activity owner, MeeSave.Job file) {
        if (file.mime.startsWith("audio/")) {
            MeeTune.playSaved(owner, file.uri, file.name);
        } else if (file.mime.startsWith("video/")) {
            Video video = Video.from("meesave:" + file.id);
            video.localUri = file.uri.toString();
            video.title = file.name;
            PlaybackPresenter.instance(owner).openVideo(video);
        } else {
            owner.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(file.uri, file.mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }
    }
}
