import React, { useEffect, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import { api } from '../api/client';
import { VideoCard } from '../components/common/VideoCard';
import { useApp } from '../state/appStore';
import type { VideoCard as VideoCardType } from '../types';

const TOPICS = ['All', 'Music', 'Gaming', 'Tech', 'Cinema', 'Live', 'Podcasts', 'Shorts'];

export const HomePage: React.FC = () => {
  const { setAmbientFromImage, pushToast } = useApp();
  const [topic, setTopic] = useState('All');
  const [videos, setVideos] = useState<VideoCardType[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = async (t: string) => {
    setLoading(true);
    setError(null);
    try {
      const list = await api.feed(t);
      setVideos(list);
      if (list[0]?.thumbnailUrl) {
        setAmbientFromImage(list[0].thumbnailUrl);
      }
    } catch (e) {
      setError(String(e));
      pushToast('Could not reach YouTube right now. Showing offline cache if available.', { kind: 'warning' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load(topic);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [topic]);

  return (
    <div className="content-max">
      <div className="chip-bar">
        {TOPICS.map((t) => (
          <button
            key={t}
            className={`glass-pill ${topic === t ? 'active' : ''}`}
            onClick={() => setTopic(t)}
          >
            {t}
          </button>
        ))}
        <button className="glass-pill" onClick={() => load(topic)} title="Refresh feed" style={{ marginLeft: 'auto' }}>
          <RefreshCw size={13} /> Refresh
        </button>
      </div>

      {loading && (
        <div className="video-grid">
          {Array.from({ length: 12 }).map((_, i) => (
            <div key={i} style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              <div className="skeleton" style={{ aspectRatio: '16 / 9' }} />
              <div className="skeleton" style={{ height: 14, width: '88%' }} />
              <div className="skeleton" style={{ height: 12, width: '56%' }} />
            </div>
          ))}
        </div>
      )}

      {!loading && error && videos.length === 0 && (
        <div className="glass" style={{ padding: 32, borderRadius: 24, textAlign: 'center', maxWidth: 520, margin: '40px auto' }}>
          <h3 style={{ marginTop: 0 }}>Feed unavailable</h3>
          <p style={{ color: 'var(--mt-fg-secondary)', fontSize: 13.5 }}>{error}</p>
          <button className="accent-btn" onClick={() => load(topic)}>
            <RefreshCw size={14} /> Try again
          </button>
        </div>
      )}

      {!loading && videos.length > 0 && (
        <div className="video-grid">
          {videos.map((v) => (
            <VideoCard key={v.videoId} video={v} />
          ))}
        </div>
      )}
    </div>
  );
};
