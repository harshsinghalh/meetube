import React from 'react';
import { Download, Music2, Plus } from 'lucide-react';
import { api } from '../../api/client';
import { useApp } from '../../state/appStore';
import type { VideoCard as VideoCardType } from '../../types';

interface Props {
  video: VideoCardType;
  compact?: boolean;
}

export const VideoCard: React.FC<Props> = ({ video, compact }) => {
  const { navigate, playTrack, addToQueue, pushToast, refreshDownloads } = useApp();

  const handleOpen = () => {
    if (video.isShort) {
      navigate('shorts', { videoId: video.videoId });
    } else if (video.isMusic) {
      playTrack(video, 0, true);
    } else {
      navigate('watch', { videoId: video.videoId });
    }
  };

  const handleQuickDownload = async (e: React.MouseEvent) => {
    e.stopPropagation();
    try {
      await api.enqueueDownload({
        videoId: video.videoId,
        title: video.title,
        author: video.author,
        thumbnailUrl: video.thumbnailUrl,
        kind: video.isMusic ? 'audio' : 'video',
        quality: video.isMusic ? 'best' : '1080p',
        container: video.isMusic ? 'm4a' : 'mp4',
      });
      await refreshDownloads();
      pushToast(`Queued download: ${video.title}`, { kind: 'success' });
    } catch (err) {
      pushToast(`Download failed: ${String(err)}`, { kind: 'error' });
    }
  };

  return (
    <article
      className="video-card"
      onClick={handleOpen}
      style={compact ? { flexDirection: 'row', gap: 10, padding: 6 } : undefined}
    >
      <div
        className="thumb-box"
        style={compact ? { width: 152, minWidth: 152, borderRadius: 10 } : undefined}
      >
        <img
          src={video.thumbnailUrl}
          alt={video.title}
          loading="lazy"
          onError={(e) => {
            (e.currentTarget as HTMLImageElement).src = `https://i.ytimg.com/vi/${video.videoId}/hqdefault.jpg`;
          }}
        />
        {video.qualityBadge && (
          <span className="thumb-badge-tl" style={video.isLive ? { background: '#FF2D55' } : undefined}>
            {video.qualityBadge}
          </span>
        )}
        {video.durationText && (
          <span className={`thumb-badge ${video.isLive ? 'live' : ''}`}>{video.durationText}</span>
        )}
      </div>

      <div className="card-meta" style={compact ? { flex: 1, minWidth: 0, flexDirection: 'column', gap: 2 } : undefined}>
        {!compact && (
          <div
            className="avatar"
            onClick={(e) => {
              if (video.channelId) {
                e.stopPropagation();
                navigate('channel', { channelId: video.channelId });
              }
            }}
          >
            {video.channelAvatar ? (
              <img src={video.channelAvatar} alt={video.author} />
            ) : (
              video.author.slice(0, 1).toUpperCase()
            )}
          </div>
        )}
        <div style={{ flex: 1, minWidth: 0 }}>
          <h3 className="card-title" style={compact ? { fontSize: 13 } : undefined}>
            {video.title}
          </h3>
          <div className="card-sub">
            <div>{video.author}</div>
            <div>
              {[video.viewCountText, video.publishedText].filter(Boolean).join(' · ')}
            </div>
          </div>
          {!compact && (
            <div style={{ display: 'flex', gap: 6, marginTop: 8 }}>
              <button
                className="glass-pill"
                style={{ padding: '4px 9px', fontSize: 11.5 }}
                onClick={(e) => {
                  e.stopPropagation();
                  playTrack({ ...video, isMusic: true }, 0, true);
                }}
                title="Open in MeeTune"
              >
                <Music2 size={11} /> Listen
              </button>
              <button
                className="glass-pill"
                style={{ padding: '4px 9px', fontSize: 11.5 }}
                onClick={(e) => {
                  e.stopPropagation();
                  addToQueue(video);
                }}
                title="Add to Queue"
              >
                <Plus size={11} /> Queue
              </button>
              <button
                className="glass-pill"
                style={{ padding: '4px 9px', fontSize: 11.5 }}
                onClick={handleQuickDownload}
                title="Download"
              >
                <Download size={11} />
              </button>
            </div>
          )}
        </div>
      </div>
    </article>
  );
};
