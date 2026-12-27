import React, { useEffect, useRef, useState } from 'react';
import {
  Download,
  ListMusic,
  Pause,
  Play,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Sparkles,
  Zap,
} from 'lucide-react';
import { api, getStreamUrl } from '../../api/client';
import { audioPipeline } from '../../audio/audioPipeline';
import { useApp } from '../../state/appStore';
import type { LyricsData, PlayerSkin, VideoCard } from '../../types';
import { formatDuration } from '../../utils/format';

export const MeeTunePage: React.FC = () => {
  const {
    nowPlaying,
    isPlaying,
    setIsPlaying,
    queue,
    playTrack,
    playNext,
    playPrev,
    settings,
    updateSetting,
    setEqOpen,
    pushToast,
    refreshDownloads,
  } = useApp();

  const [section, setSection] = useState<'home' | 'explore' | 'focus' | 'workout'>('home');
  const [tracks, setTracks] = useState<VideoCard[]>([]);
  const [lyrics, setLyrics] = useState<LyricsData | null>(null);
  const [lyricsLoading, setLyricsLoading] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [bars, setBars] = useState<number[]>(() => new Array(10).fill(0.15));
  const [fxMode, setFxMode] = useState<'normal' | 'slowed' | 'nightcore'>('normal');
  const audioRef = useRef<HTMLAudioElement | null>(null);

  useEffect(() => {
    api
      .music(section)
      .then((list) => {
        setTracks(list);
        if (!nowPlaying && list.length > 0) {
          playTrack(list[0], 0, true);
        }
      })
      .catch(() => setTracks([]));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [section]);

  useEffect(() => {
    if (!nowPlaying) return;
    let canceled = false;
    setLyrics(null);
    setLyricsLoading(true);
    api
      .lyrics(nowPlaying.title, nowPlaying.author, nowPlaying.durationSec, nowPlaying.videoId)
      .then((res) => {
        if (!canceled) setLyrics(res);
      })
      .catch(() => {
        if (!canceled) setLyrics(null);
      })
      .finally(() => {
        if (!canceled) setLyricsLoading(false);
      });
    return () => {
      canceled = true;
    };
  }, [nowPlaying]);

  useEffect(() => {
    const el = audioRef.current;
    if (!el || !nowPlaying) return;
    el.src = getStreamUrl(nowPlaying.videoId, { music: settings.audioOnlyInMusic, kind: 'audio' });
    audioPipeline.attachMediaElement(el);
    el.playbackRate = fxMode === 'slowed' ? 0.85 : fxMode === 'nightcore' ? 1.25 : 1;
    if (isPlaying) el.play().catch(() => {});
  }, [nowPlaying, settings.audioOnlyInMusic, fxMode]);

  useEffect(() => {
    const el = audioRef.current;
    if (!el) return;
    if (isPlaying) el.play().catch(() => {});
    else el.pause();
  }, [isPlaying]);

  // Live 10-band spectrum visualizer (matches Android MeeTuneEq.BANDS = 10)
  useEffect(() => {
    const timer = window.setInterval(() => {
      const fft = audioPipeline.getSpectrumBands();
      if (isPlaying && fft.every((v) => v === 0)) {
        // Gentle fallback pulse when Web Audio is cross-origin muted
        setBars((prev) => prev.map((_, i) => 0.18 + Math.abs(Math.sin(Date.now() * 0.004 + i * 0.65)) * 0.65));
      } else {
        setBars(fft.map((v) => Math.max(0.08, v)));
      }
    }, 80);
    return () => window.clearInterval(timer);
  }, [isPlaying]);

  const skins: { id: PlayerSkin; label: string }[] = [
    { id: 'meetune', label: 'MeeTune' },
    { id: 'glacier', label: 'Glacier' },
    { id: 'glastic', label: 'Glastic' },
  ];

  const activeLineIdx = lyrics?.lines.findIndex(
    (l) => currentTime * 1000 >= l.startMs && currentTime * 1000 < l.endMs,
  ) ?? -1;

  return (
    <div className="content-max" style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
      <audio
        data-hable-media={nowPlaying?.videoId}
        ref={audioRef}
        crossOrigin="anonymous"
        onTimeUpdate={(e) => {
          const el = e.currentTarget;
          setCurrentTime(el.currentTime);
          setDuration(el.duration || nowPlaying?.durationSec || 0);
        }}
        onEnded={playNext}
      />

      {/* Now Playing Liquid Glass Hero Stage */}
      {nowPlaying && (
        <section className={`meetune-hero glass ${settings.playerSkin}`}>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
            <div className="cover-art-wrap">
              <img src={nowPlaying.thumbnailUrl} alt={nowPlaying.title} />
              <div
                style={{
                  position: 'absolute',
                  top: 12,
                  right: 12,
                  padding: '4px 10px',
                  borderRadius: 999,
                  background: 'rgba(0,0,0,0.58)',
                  backdropFilter: 'blur(12px)',
                  fontSize: 11,
                  fontWeight: 700,
                  color: '#fff',
                }}
              >
                {settings.audioOnlyInMusic ? 'OPUS / M4A AUDIO' : 'FULL STREAM'}
              </div>
            </div>

            <div>
              <h2 style={{ margin: 0, fontSize: 22, fontWeight: 800, lineHeight: 1.2 }}>{nowPlaying.title}</h2>
              <div style={{ color: 'var(--mt-fg-secondary)', fontSize: 14, marginTop: 4 }}>{nowPlaying.author}</div>
            </div>

            {/* 10-band live bars */}
            <div className="eq-bars" aria-hidden="true">
              {bars.map((h, i) => (
                <div key={i} className="eq-bar" style={{ height: `${Math.round(h * 100)}%` }} />
              ))}
            </div>

            {/* Seek bar */}
            <div>
              <input
                type="range"
                min={0}
                max={duration || 100}
                step={0.5}
                value={currentTime}
                onChange={(e) => {
                  const val = parseFloat(e.target.value);
                  setCurrentTime(val);
                  if (audioRef.current) audioRef.current.currentTime = val;
                }}
                style={{ width: '100%', accentColor: 'var(--mt-meetune-accent)' }}
              />
              <div className="tabular" style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12, color: 'var(--mt-fg-secondary)' }}>
                <span>{formatDuration(currentTime)}</span>
                <span>{formatDuration(duration)}</span>
              </div>
            </div>

            {/* Transport */}
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 10 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <button className="icon-btn" onClick={playPrev} aria-label="Previous track">
                  <SkipBack size={20} />
                </button>
                <button
                  className="accent-btn"
                  style={{ width: 52, height: 52, padding: 0, justifyContent: 'center' }}
                  onClick={() => setIsPlaying(!isPlaying)}
                  aria-label={isPlaying ? 'Pause' : 'Play'}
                >
                  {isPlaying ? <Pause size={22} fill="currentColor" /> : <Play size={22} fill="currentColor" />}
                </button>
                <button className="icon-btn" onClick={playNext} aria-label="Next track">
                  <SkipForward size={20} />
                </button>
              </div>
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                <button className="glass-pill" style={{ padding: '6px 11px', fontSize: 12 }} onClick={() => setEqOpen(true)}>
                  <SlidersHorizontal size={13} /> EQ · {settings.eqPreset}
                </button>
                <button
                  className="glass-pill"
                  style={{ padding: '6px 11px', fontSize: 12 }}
                  onClick={async () => {
                    await api.enqueueDownload({
                      videoId: nowPlaying.videoId,
                      title: nowPlaying.title,
                      author: nowPlaying.author,
                      thumbnailUrl: nowPlaying.thumbnailUrl,
                      kind: 'audio',
                      quality: 'best',
                      container: 'mp3',
                    });
                    await refreshDownloads();
                    pushToast('Queued MP3 audio download', { kind: 'success' });
                  }}
                >
                  <Download size={13} /> MP3
                </button>
              </div>
            </div>

            {/* Skin, Slowed+Reverb / Nightcore, Best Part */}
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {skins.map((sk) => (
                <button
                  key={sk.id}
                  className={`glass-pill ${settings.playerSkin === sk.id ? 'active' : ''}`}
                  style={{ padding: '4px 10px', fontSize: 11.5 }}
                  onClick={() => updateSetting('playerSkin', sk.id)}
                >
                  {sk.label}
                </button>
              ))}
              <button
                className={`glass-pill ${fxMode === 'slowed' ? 'active' : ''}`}
                style={{ padding: '4px 10px', fontSize: 11.5 }}
                onClick={() => setFxMode((f) => (f === 'slowed' ? 'normal' : 'slowed'))}
              >
                <Sparkles size={11} /> Slowed
              </button>
              <button
                className={`glass-pill ${fxMode === 'nightcore' ? 'active' : ''}`}
                style={{ padding: '4px 10px', fontSize: 11.5 }}
                onClick={() => setFxMode((f) => (f === 'nightcore' ? 'normal' : 'nightcore'))}
              >
                <Zap size={11} /> Nightcore
              </button>
            </div>
          </div>

          {/* Synced Word/Line Lyrics Panel */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12, minWidth: 0 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <span style={{ fontWeight: 700, fontSize: 15 }}>Synced Lyrics</span>
                {lyrics?.source && (
                  <span className="glass-pill" style={{ padding: '2px 9px', fontSize: 11 }}>
                    {lyrics.source}
                  </span>
                )}
              </div>
              <span className="glass-pill" style={{ padding: '3px 10px', fontSize: 11.5 }}>
                Spatial: {settings.spatialMode.toUpperCase()}
              </span>
            </div>

            <div className="lyrics-scroll">
              {!lyrics && (
                <div style={{ color: 'var(--mt-fg-secondary)', fontSize: 15, padding: '24px 0' }}>
                  {lyricsLoading
                    ? `Searching LRCLIB & LyricsPlus word-synced lyrics for “${nowPlaying.title}”…`
                    : `No synced lyrics found for “${nowPlaying.title}”. Pick another track below or listen ad-free with the 7-band EQ.`}
                </div>
              )}
              {lyrics?.lines.map((line, i) => {
                const isActive = i === activeLineIdx;
                return (
                  <button
                    key={`${i}_${line.startMs}`}
                    className={`lyric-line ${isActive ? 'active' : ''}`}
                    onClick={() => {
                      const sec = line.startMs / 1000;
                      setCurrentTime(sec);
                      if (audioRef.current) audioRef.current.currentTime = sec;
                    }}
                  >
                    {line.words && line.words.length > 0 && isActive ? (
                      line.words.map((w, wi) => (
                        <span
                          key={wi}
                          className={`lyric-word ${currentTime * 1000 >= w.startMs ? 'lit' : ''}`}
                        >
                          {w.text}
                        </span>
                      ))
                    ) : (
                      line.text
                    )}
                  </button>
                );
              })}
            </div>
          </div>
        </section>
      )}

      {/* Mood & Discover Row + Queue */}
      <div className="meetune-bottom-grid">
        <div className="glass" style={{ padding: 18, borderRadius: 22 }}>
          <div className="chip-bar">
            {(['home', 'explore', 'focus', 'workout'] as const).map((s) => (
              <button
                key={s}
                className={`glass-pill ${section === s ? 'active' : ''}`}
                style={{ textTransform: 'capitalize' }}
                onClick={() => setSection(s)}
              >
                {s}
              </button>
            ))}
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(220px, 1fr))', gap: 12 }}>
            {tracks.map((t) => (
              <button
                key={t.videoId}
                className="glass-soft"
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 10,
                  padding: 8,
                  borderRadius: 14,
                  textAlign: 'left',
                  borderColor: nowPlaying?.videoId === t.videoId ? 'var(--mt-meetune-accent)' : undefined,
                }}
                onClick={() => playTrack(t, 0, true)}
              >
                <img src={t.thumbnailUrl} alt={t.title} style={{ width: 52, height: 52, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }} />
                <div style={{ minWidth: 0 }}>
                  <div style={{ fontWeight: 600, fontSize: 13, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{t.title}</div>
                  <div style={{ fontSize: 11.5, color: 'var(--mt-fg-secondary)', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{t.author}</div>
                </div>
              </button>
            ))}
          </div>
        </div>

        <div className="glass" style={{ padding: 16, borderRadius: 22, maxHeight: 420, overflowY: 'auto' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontWeight: 700, fontSize: 14, marginBottom: 12 }}>
            <ListMusic size={16} /> Up Next Queue ({queue.length})
          </div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            {queue.map((q) => (
              <button
                key={q.videoId}
                className="glass-soft"
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 10,
                  padding: 7,
                  borderRadius: 12,
                  textAlign: 'left',
                  background: nowPlaying?.videoId === q.videoId ? 'var(--mt-glass-selected)' : undefined,
                }}
                onClick={() => playTrack(q, 0, true)}
              >
                <img src={q.thumbnailUrl} alt={q.title} style={{ width: 40, height: 40, borderRadius: 8, objectFit: 'cover' }} />
                <div style={{ minWidth: 0, flex: 1 }}>
                  <div style={{ fontWeight: 600, fontSize: 12.5, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{q.title}</div>
                  <div style={{ fontSize: 11, color: 'var(--mt-fg-secondary)' }}>{q.author}</div>
                </div>
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
};
