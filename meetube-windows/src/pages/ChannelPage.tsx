import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { VideoCard } from '../components/common/VideoCard';
import { useApp } from '../state/appStore';
import type { ChannelInfo } from '../types';

export const ChannelPage: React.FC = () => {
  const { activeChannelId, pushToast } = useApp();
  const [info, setInfo] = useState<ChannelInfo | null>(null);
  const [tab, setTab] = useState<'videos' | 'shorts' | 'about'>('videos');

  useEffect(() => {
    if (!activeChannelId) return;
    api.channel(activeChannelId).then(setInfo).catch(() => setInfo(null));
  }, [activeChannelId]);

  if (!info) {
    return <div className="glass" style={{ padding: 28, borderRadius: 22 }}>Loading channel…</div>;
  }

  return (
    <div className="content-max" style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div className="glass" style={{ borderRadius: 24, overflow: 'hidden' }}>
        {info.bannerUrl && (
          <img src={info.bannerUrl} alt="" style={{ width: '100%', height: 180, objectFit: 'cover', display: 'block' }} />
        )}
        <div style={{ padding: 20, display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 14 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
            <div className="avatar" style={{ width: 68, height: 68, fontSize: 26 }}>
              {info.avatarUrl ? <img src={info.avatarUrl} alt={info.title} /> : info.title[0]}
            </div>
            <div>
              <h1 style={{ margin: 0, fontSize: 22 }}>{info.title}</h1>
              <div style={{ fontSize: 13, color: 'var(--mt-fg-secondary)' }}>
                {[info.handle, info.subscriberText, info.videoCountText].filter(Boolean).join(' · ')}
              </div>
            </div>
          </div>
          <button
            className="accent-btn"
            onClick={async () => {
              await api.addSubscription({
                channelId: info.channelId,
                title: info.title,
                handle: info.handle,
                avatarUrl: info.avatarUrl,
                bannerUrl: info.bannerUrl,
                subscriberText: info.subscriberText,
                autoDownload: false,
              });
              pushToast(`Subscribed to ${info.title}`, { kind: 'success' });
            }}
          >
            Subscribe
          </button>
        </div>
        <div style={{ display: 'flex', gap: 6, padding: '0 20px 14px' }}>
          {(['videos', 'shorts', 'about'] as const).map((t) => (
            <button key={t} className={`glass-pill ${tab === t ? 'active' : ''}`} style={{ textTransform: 'capitalize' }} onClick={() => setTab(t)}>
              {t}
            </button>
          ))}
        </div>
      </div>

      {tab === 'videos' && (
        <div className="video-grid">
          {info.videos.map((v) => (
            <VideoCard key={v.videoId} video={v} />
          ))}
        </div>
      )}
      {tab === 'shorts' && (
        <div className="video-grid">
          {info.shorts.map((v) => (
            <VideoCard key={v.videoId} video={v} />
          ))}
        </div>
      )}
      {tab === 'about' && (
        <div className="glass" style={{ padding: 20, borderRadius: 20, whiteSpace: 'pre-wrap', lineHeight: 1.5 }}>
          {info.description || 'No description provided.'}
        </div>
      )}
    </div>
  );
};
