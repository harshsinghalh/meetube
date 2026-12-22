import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { VideoCard } from '../components/common/VideoCard';
import { useApp } from '../state/appStore';
import type { SubscriptionRecord, VideoCard as VideoCardType } from '../types';

export const SubscriptionsPage: React.FC = () => {
  const { navigate } = useApp();
  const [subs, setSubs] = useState<SubscriptionRecord[]>([]);
  const [feed, setFeed] = useState<VideoCardType[]>([]);

  useEffect(() => {
    api.listSubscriptions().then(setSubs).catch(() => setSubs([]));
    api.feed('Tech').then(setFeed).catch(() => setFeed([]));
  }, []);

  return (
    <div className="content-max" style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div className="glass" style={{ padding: 16, borderRadius: 22 }}>
        <h2 style={{ margin: '0 0 12px', fontSize: 16 }}>Subscriptions ({subs.length})</h2>
        {subs.length === 0 ? (
          <div style={{ color: 'var(--mt-fg-secondary)', fontSize: 13.5 }}>
            Subscribe to channels on any watch page to see them here with optional auto-downloads.
          </div>
        ) : (
          <div style={{ display: 'flex', gap: 14, overflowX: 'auto', paddingBottom: 6 }}>
            {subs.slice(0, 30).map((s) => (
              <button
                key={s.channelId}
                onClick={() => navigate('channel', { channelId: s.channelId })}
                style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 6, minWidth: 74 }}
              >
                <div className="avatar" style={{ width: 52, height: 52, fontSize: 18 }}>
                  {s.avatarUrl ? <img src={s.avatarUrl} alt={s.title} /> : s.title[0]?.toUpperCase()}
                </div>
                <span style={{ fontSize: 11.5, maxWidth: 72, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                  {s.title}
                </span>
              </button>
            ))}
          </div>
        )}
      </div>

      <h3 style={{ margin: '4px 0 0', fontSize: 16 }}>Latest Uploads</h3>
      <div className="video-grid">
        {feed.map((v) => (
          <VideoCard key={v.videoId} video={v} />
        ))}
      </div>
    </div>
  );
};
