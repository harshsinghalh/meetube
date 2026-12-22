import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  BookmarkPlus,
  Check,
  Download,
  Music2,
  Shield,
  ThumbsDown,
  ThumbsUp,
  UserPlus,
} from 'lucide-react';
import { api } from '../api/client';
import { RightRail } from '../components/player/RightRail';
import { VideoPlayer } from '../components/player/VideoPlayer';
import { useApp } from '../state/appStore';
import type { PlaybackStreams, VideoDetails } from '../types';
import { categoryColor, categoryLabel, formatCount } from '../utils/format';

interface WatchPageProps {
  onRegisterPlayerControls: (api: {
    togglePlay: () => void;
    seekRelative: (sec: number) => void;
    seekTo: (sec: number) => void;
    changeVolume: (delta: number) => void;
    toggleMute: () => void;
    toggleFullscreen: () => void;
    toggleCaptions: () => void;
    currentTime: () => number;
  }) => void;
}

export const WatchPage: React.FC<WatchPageProps> = ({ onRegisterPlayerControls }) => {
  const {
    activeVideoId,
    activeVideoStartSec,
    theater,
    settings,
    navigate,
    playTrack,
    setAmbientFromImage,
    pushToast,
    refreshDownloads,
  } = useApp();

  const [details, setDetails] = useState<VideoDetails | null>(null);
  const [streams, setStreams] = useState<PlaybackStreams | null>(null);
  const [currentTime, setCurrentTime] = useState(0);
  const [seekReq, setSeekReq] = useState<number | null>(null);
  const [subscribed, setSubscribed] = useState(false);
  const [saved, setSaved] = useState(false);
  const [descExpanded, setDescExpanded] = useState(false);
  const lastHistorySave = useRef(0);

  useEffect(() => {
    if (!activeVideoId) return;
    let canceled = false;
    setDetails(null);
    setStreams(null);
    setSubscribed(false);
    setSaved(false);

    const maxH = parseInt(settings.maxQuality.replace(/\D/g, ''), 10) || 2160;
    Promise.allSettled([
      api.videoDetails(activeVideoId),
      api.streams(activeVideoId, { maxHeight: maxH, codec: settings.preferredCodec }),
    ]).then(([detRes, strRes]) => {
      if (canceled) return;
      if (detRes.status === 'fulfilled') {
        setDetails(detRes.value);
        setAmbientFromImage(detRes.value.thumbnailUrl);
      }
      if (strRes.status === 'fulfilled') {
        setStreams(strRes.value);
      }
    });

    return () => {
      canceled = true;
    };
  }, [activeVideoId, settings.maxQuality, settings.preferredCodec, setAmbientFromImage]);

  const handleTimeUpdate = useCallback(
    (sec: number, dur: number) => {
      setCurrentTime(sec);
      if (details && Date.now() - lastHistorySave.current > 5000) {
        lastHistorySave.current = Date.now();
        api
          .addHistory({
            videoId: details.videoId,
            title: details.title,
            author: details.author,
            channelId: details.channelId,
            thumbnailUrl: details.thumbnailUrl,
            durationSec: dur || details.durationSec,
            positionSec: sec,
            appMode: 'meetube',
          })
          .catch(() => {});
      }
    },
    [details],
  );

  if (!activeVideoId) {
    return <div className="glass" style={{ padding: 24, borderRadius: 20 }}>Select a video to watch.</div>;
  }

  const displayTitle =
    settings.deArrowEnabled && details?.dearrow?.title ? details.dearrow.title : details?.title || streams?.title || 'Loading video…';

  const handleDownload = async (kind: 'video' | 'audio') => {
    if (!details) return;
    try {
      await api.enqueueDownload({
        videoId: details.videoId,
        title: displayTitle,
        author: details.author,
        thumbnailUrl: details.thumbnailUrl,
        kind,
        quality: kind === 'audio' ? 'best' : settings.maxQuality,
        container: kind === 'audio' ? 'm4a' : 'mp4',
        includeSubtitles: true,
      });
      await refreshDownloads();
      pushToast(`Started ${kind === 'audio' ? 'Audio' : settings.maxQuality} download`, {
        kind: 'success',
        actionLabel: 'View Queue',
        onAction: () => navigate('downloads'),
      });
    } catch (e) {
      pushToast(`Download error: ${String(e)}`, { kind: 'error' });
    }
  };

  return (
    <div className="content-max">
      <div className={`watch-layout ${theater ? 'theater' : ''}`}>
        <div style={{ minWidth: 0, display: 'flex', flexDirection: 'column', gap: 16 }}>
          <VideoPlayer
            videoId={activeVideoId}
            streams={streams}
            chapters={details?.chapters ?? []}
            heatmap={details?.heatmap ?? []}
            sponsorSegments={details?.sponsorSegments ?? []}
            captions={details?.captions ?? streams?.captions ?? []}
            startSec={activeVideoStartSec}
            externalSeekSec={seekReq}
            onTimeUpdate={handleTimeUpdate}
            onRegisterControls={onRegisterPlayerControls}
          />

          <div className="glass" style={{ padding: 18, borderRadius: 22 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap', marginBottom: 8 }}>
              {settings.deArrowEnabled && details?.dearrow?.title && (
                <span className="glass-pill" style={{ padding: '2px 9px', fontSize: 11, color: '#64D2FF' }}>
                  DeArrow Title
                </span>
              )}
              {details?.sponsorSegments && details.sponsorSegments.length > 0 && (
                <span className="glass-pill" style={{ padding: '2px 9px', fontSize: 11, color: '#1FD67A' }}>
                  <Shield size={11} /> SponsorBlock · {details.sponsorSegments.length} segments
                </span>
              )}
            </div>

            <h1 style={{ margin: 0, fontSize: 20, fontWeight: 700, lineHeight: 1.3 }}>{displayTitle}</h1>

            <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: 12, marginTop: 14 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
                <button
                  className="avatar"
                  style={{ width: 42, height: 42, fontSize: 16 }}
                  onClick={() => details?.channelId && navigate('channel', { channelId: details.channelId })}
                >
                  {(details?.author || 'Y')[0].toUpperCase()}
                </button>
                <div>
                  <button
                    style={{ fontWeight: 700, fontSize: 14.5 }}
                    onClick={() => details?.channelId && navigate('channel', { channelId: details.channelId })}
                  >
                    {details?.author || streams?.author || 'Channel'}
                  </button>
                  <div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>
                    {details?.subscriberText || details?.viewCountText}
                  </div>
                </div>
                <button
                  className={subscribed ? 'glass-pill active' : 'accent-btn'}
                  onClick={async () => {
                    if (!details) return;
                    if (subscribed) {
                      await api.removeSubscription(details.channelId);
                      setSubscribed(false);
                    } else {
                      await api.addSubscription({
                        channelId: details.channelId || details.videoId,
                        title: details.author,
                        handle: `@${details.author.replace(/\s+/g, '')}`,
                        subscriberText: details.subscriberText,
                        autoDownload: false,
                      });
                      setSubscribed(true);
                      pushToast(`Subscribed to ${details.author}`, { kind: 'success' });
                    }
                  }}
                >
                  {subscribed ? <Check size={14} /> : <UserPlus size={14} />}
                  {subscribed ? 'Subscribed' : 'Subscribe'}
                </button>
              </div>

              <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 8 }}>
                <div className="glass-pill tabular">
                  <ThumbsUp size={14} /> {details?.ryd ? formatCount(details.ryd.likes) : details?.likeCountText || 'Like'}
                  <span style={{ opacity: 0.35 }}>|</span>
                  <ThumbsDown size={14} /> {details?.ryd && settings.rydEnabled ? formatCount(details.ryd.dislikes) : '—'}
                </div>

                <button
                  className="glass-pill"
                  onClick={() => {
                    if (!details) return;
                    playTrack(
                      {
                        videoId: details.videoId,
                        title: details.title,
                        author: details.author,
                        channelId: details.channelId,
                        thumbnailUrl: details.thumbnailUrl,
                        durationText: '',
                        durationSec: details.durationSec,
                        viewCountText: details.viewCountText,
                        publishedText: details.publishedText,
                        isLive: details.isLive,
                        isShort: false,
                        isMusic: true,
                      },
                      currentTime,
                      true,
                    );
                  }}
                >
                  <Music2 size={14} /> Open in MeeTune
                </button>

                <button
                  className="glass-pill"
                  onClick={async () => {
                    if (!details) return;
                    await api.addToPlaylist('watch_later', {
                      videoId: details.videoId,
                      title: displayTitle,
                      author: details.author,
                      thumbnailUrl: details.thumbnailUrl,
                      durationSec: details.durationSec,
                    });
                    setSaved(true);
                    pushToast('Saved to Watch Later', { kind: 'success' });
                  }}
                >
                  {saved ? <Check size={14} /> : <BookmarkPlus size={14} />} {saved ? 'Saved' : 'Save'}
                </button>

                <button className="glass-pill" onClick={() => handleDownload('video')}>
                  <Download size={14} /> Download {settings.maxQuality}
                </button>
              </div>
            </div>

            {details?.sponsorSegments && details.sponsorSegments.length > 0 && (
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, marginTop: 12 }}>
                {details.sponsorSegments.map((seg) => (
                  <span
                    key={seg.uuid}
                    className="glass-pill"
                    style={{
                      padding: '3px 10px',
                      fontSize: 11.5,
                      borderColor: categoryColor(seg.category),
                    }}
                  >
                    <span
                      style={{
                        width: 7,
                        height: 7,
                        borderRadius: '50%',
                        background: categoryColor(seg.category),
                      }}
                    />
                    {categoryLabel(seg.category)} ({Math.round(seg.endSec - seg.startSec)}s)
                  </span>
                ))}
              </div>
            )}

            <div
              className="glass-soft"
              style={{ marginTop: 14, padding: 14, borderRadius: 16, cursor: 'pointer' }}
              onClick={() => setDescExpanded((x) => !x)}
            >
              <div style={{ fontSize: 12.5, fontWeight: 600, marginBottom: 4 }}>
                {[details?.viewCountText, details?.publishedText].filter(Boolean).join(' · ')}
              </div>
              <div
                style={{
                  fontSize: 13,
                  lineHeight: 1.48,
                  color: 'var(--mt-fg-secondary)',
                  whiteSpace: 'pre-wrap',
                  maxHeight: descExpanded ? 'none' : 64,
                  overflow: 'hidden',
                }}
              >
                {details?.description || 'Loading description…'}
              </div>
            </div>
          </div>
        </div>

        <RightRail
          title={displayTitle}
          author={details?.author || ''}
          durationSec={details?.durationSec || 0}
          videoId={activeVideoId}
          related={details?.related ?? []}
          comments={details?.comments ?? []}
          chapters={details?.chapters ?? []}
          captions={details?.captions ?? []}
          currentTime={currentTime}
          onSeek={(sec) => setSeekReq(sec)}
        />
      </div>
    </div>
  );
};
