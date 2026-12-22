import React from 'react';
import { Music2, Pause, Play, SkipBack, SkipForward, SlidersHorizontal } from 'lucide-react';
import { useApp } from '../../state/appStore';

export const MiniDock: React.FC = () => {
  const { nowPlaying, isPlaying, setIsPlaying, playNext, playPrev, navigate, route, sidebarCollapsed, setEqOpen } = useApp();
  if (!nowPlaying || route === 'meetune' || route === 'shorts') return null;

  return (
    <div className={`mini-dock glass ${sidebarCollapsed ? 'rail' : ''}`}>
      <button
        style={{ display: 'flex', alignItems: 'center', gap: 12, minWidth: 0, textAlign: 'left', flex: 1 }}
        onClick={() => navigate('meetune')}
      >
        <img
          src={nowPlaying.thumbnailUrl}
          alt={nowPlaying.title}
          style={{ width: 46, height: 46, borderRadius: 12, objectFit: 'cover', flexShrink: 0 }}
        />
        <div style={{ minWidth: 0 }}>
          <div style={{ fontWeight: 700, fontSize: 13.5, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
            {nowPlaying.title}
          </div>
          <div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
            {nowPlaying.author}
          </div>
        </div>
      </button>

      <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
        <button className="icon-btn" onClick={playPrev} aria-label="Previous">
          <SkipBack size={16} />
        </button>
        <button
          className="accent-btn"
          style={{ width: 40, height: 40, padding: 0, justifyContent: 'center' }}
          onClick={() => setIsPlaying(!isPlaying)}
          aria-label={isPlaying ? 'Pause' : 'Play'}
        >
          {isPlaying ? <Pause size={16} fill="currentColor" /> : <Play size={16} fill="currentColor" />}
        </button>
        <button className="icon-btn" onClick={playNext} aria-label="Next">
          <SkipForward size={16} />
        </button>
      </div>

      <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
        <button className="icon-btn" onClick={() => setEqOpen(true)} title="Equalizer">
          <SlidersHorizontal size={16} />
        </button>
        <button className="glass-pill" style={{ padding: '6px 12px', fontSize: 12 }} onClick={() => navigate('meetune')}>
          <Music2 size={13} /> Lyrics
        </button>
      </div>
    </div>
  );
};
