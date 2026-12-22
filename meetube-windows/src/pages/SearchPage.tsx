import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { VideoCard } from '../components/common/VideoCard';
import { useApp } from '../state/appStore';
import type { VideoCard as VideoCardType } from '../types';

const FILTERS = ['all', 'videos', 'shorts', 'live', 'channels', 'playlists', 'movies'] as const;

export const SearchPage: React.FC = () => {
  const { searchQuery } = useApp();
  const [filter, setFilter] = useState<string>('all');
  const [results, setResults] = useState<VideoCardType[]>([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    const q = searchQuery.trim();
    if (!q) return;
    let canceled = false;
    setLoading(true);
    api
      .search(q, filter)
      .then((list) => {
        if (!canceled) setResults(list);
      })
      .catch(() => {
        if (!canceled) setResults([]);
      })
      .finally(() => {
        if (!canceled) setLoading(false);
      });
    return () => {
      canceled = true;
    };
  }, [searchQuery, filter]);

  return (
    <div className="content-max">
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 10, marginBottom: 12 }}>
        <h2 style={{ margin: 0, fontSize: 18 }}>
          {searchQuery ? `Results for "${searchQuery}"` : 'Search YouTube'}
        </h2>
        <div className="chip-bar" style={{ paddingBottom: 0 }}>
          {FILTERS.map((f) => (
            <button
              key={f}
              className={`glass-pill ${filter === f ? 'active' : ''}`}
              style={{ textTransform: 'capitalize' }}
              onClick={() => setFilter(f)}
            >
              {f}
            </button>
          ))}
        </div>
      </div>

      {loading ? (
        <div className="video-grid">
          {Array.from({ length: 8 }).map((_, i) => (
            <div key={i} className="skeleton" style={{ aspectRatio: '16 / 9' }} />
          ))}
        </div>
      ) : (
        <div className="video-grid">
          {results.map((v) => (
            <VideoCard key={v.videoId} video={v} />
          ))}
        </div>
      )}
    </div>
  );
};
