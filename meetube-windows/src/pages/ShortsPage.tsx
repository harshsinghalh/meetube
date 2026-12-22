import React, { useEffect, useRef, useState } from 'react';
import { Bookmark, ChevronDown, ChevronUp, Heart, Music2, Share2 } from 'lucide-react';
import { api, getStreamUrl } from '../api/client';
import { useApp } from '../state/appStore';
import type { VideoCard } from '../types';

export const ShortsPage: React.FC<{ onRegisterNav?: (fn: { prev: () => void; next: () => void }) => void }> = ({ onRegisterNav }) => {
  const { setAmbientFromImage, playTrack, pushToast } = useApp();
  const [shorts, setShorts] = useState<VideoCard[]>([]);
  const [activeIdx, setActiveIdx] = useState(0);
  const [liked, setLiked] = useState<Set<string>>(new Set());
  const stageRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    api
      .shorts()
      .then((list) => {
        setShorts(list);
        if (list[0]?.thumbnailUrl) setAmbientFromImage(list[0].thumbnailUrl);
      })
      .catch(() => setShorts([]));
  }, [setAmbientFromImage]);

  const scrollToIdx = (idx: number) => {
    const clamped = Math.max(0, Math.min(shorts.length - 1, idx));
    setActiveIdx(clamped);
    const el = stageRef.current?.children[clamped] as HTMLElement | undefined;
    el?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    if (shorts[clamped]?.thumbnailUrl) {
      setAmbientFromImage(shorts[clamped].thumbnailUrl);
    }
  };

  useEffect(() => {
    onRegisterNav?.({
      prev: () => scrollToIdx(activeIdx - 1),
      next: () => scrollToIdx(activeIdx + 1),
    });
  });

  const handleScroll = () => {
    const el = stageRef.current;
    if (!el || el.clientHeight === 0) return;
    const idx = Math.round(el.scrollTop / el.clientHeight);
    if (idx !== activeIdx && idx >= 0 && idx < shorts.length) {
      setActiveIdx(idx);
      if (shorts[idx]?.thumbnailUrl) setAmbientFromImage(shorts[idx].thumbnailUrl);
    }
  };

  return (
    <div ref={stageRef} className="shorts-stage" onScroll={handleScroll}>
      {shorts.map((s, idx) => {
        const isActive = idx === activeIdx;
        const isNear = Math.abs(idx - activeIdx) <= 1;
        const isLiked = liked.has(s.videoId);
        return (
          <section key={s.videoId} className="short-slide">
            <div
              className="short-ambient-glow"
              style={{
                background: 'linear-gradient(135deg, rgba(var(--ambient-r),var(--ambient-g),var(--ambient-b),0.8), color-mix(in srgb, var(--mt-accent-end) 80%, transparent))',
              }}
            />
            <div className="short-frame">
              {isNear ? (
                isActive ? (
                  <video
                    src={getStreamUrl(s.videoId, { maxHeight: 1080 })}
                    poster={s.thumbnailUrl}
                    autoPlay
                    loop
                    muted
                    playsInline
                  />
                ) : (
                  <img src={s.thumbnailUrl} alt={s.title} />
                )
              ) : (
                <div style={{ width: '100%', height: '100%', background: '#111' }} />
              )}
              <div
                style={{
                  position: 'absolute',
                  left: 0,
                  right: 0,
                  bottom: 0,
                  padding: '28px 16px 16px',
                  background: 'linear-gradient(transparent, rgba(0,0,0,0.84))',
                  color: '#fff',
                }}
              >
                <div style={{ fontWeight: 700, fontSize: 13.5 }}>{s.author}</div>
                <div style={{ fontSize: 13, marginTop: 4, lineHeight: 1.35 }}>{s.title}</div>
              </div>
            </div>

            <div className="short-actions">
              <button
                className="short-action-btn"
                onClick={() =>
                  setLiked((prev) => {
                    const n = new Set(prev);
                    if (n.has(s.videoId)) n.delete(s.videoId);
                    else n.add(s.videoId);
                    return n;
                  })
                }
              >
                <span className="short-action-disc glass" style={isLiked ? { color: '#FF2D55' } : undefined}>
                  <Heart size={19} fill={isLiked ? 'currentColor' : 'none'} />
                </span>
                <span>{isLiked ? 'Liked' : 'Like'}</span>
              </button>
              <button
                className="short-action-btn"
                onClick={async () => {
                  await api.addToPlaylist('watch_later', {
                    videoId: s.videoId,
                    title: s.title,
                    author: s.author,
                    thumbnailUrl: s.thumbnailUrl,
                    durationSec: s.durationSec,
                  });
                  pushToast('Saved Short to Watch Later', { kind: 'success' });
                }}
              >
                <span className="short-action-disc glass">
                  <Bookmark size={18} />
                </span>
                <span>Save</span>
              </button>
              <button className="short-action-btn" onClick={() => playTrack({ ...s, isMusic: true }, 0, true)}>
                <span className="short-action-disc glass">
                  <Music2 size={18} />
                </span>
                <span>Sound</span>
              </button>
              <button
                className="short-action-btn"
                onClick={() => {
                  navigator.clipboard?.writeText(`https://youtube.com/shorts/${s.videoId}`);
                  pushToast('Copied Short link', { kind: 'success' });
                }}
              >
                <span className="short-action-disc glass">
                  <Share2 size={18} />
                </span>
                <span>Share</span>
              </button>
              <button className="short-action-btn" onClick={() => scrollToIdx(idx - 1)} aria-label="Previous Short">
                <span className="short-action-disc glass">
                  <ChevronUp size={18} />
                </span>
              </button>
              <button className="short-action-btn" onClick={() => scrollToIdx(idx + 1)} aria-label="Next Short">
                <span className="short-action-disc glass">
                  <ChevronDown size={18} />
                </span>
              </button>
            </div>
          </section>
        );
      })}
    </div>
  );
};
