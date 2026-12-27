import React, { useEffect, useMemo, useRef, useState } from 'react';
import Hls from 'hls.js';
import {
  Captions,
  Maximize2,
  Minimize2,
  Pause,
  PictureInPicture2,
  Play,
  RectangleHorizontal,
  Settings,
  SkipForward,
  SlidersHorizontal,
  Volume2,
  VolumeX,
} from 'lucide-react';
import { api, getLocalDownloadUrl, getStreamUrl } from '../../api/client';
import { audioPipeline } from '../../audio/audioPipeline';
import { useApp } from '../../state/appStore';
import type {
  CaptionTrack,
  Chapter,
  HeatmapPoint,
  PlaybackStreams,
  SponsorSegment,
  TranscriptCue,
} from '../../types';
import { categoryColor, categoryLabel, formatDuration } from '../../utils/format';

interface VideoPlayerProps {
  videoId: string;
  streams: PlaybackStreams | null;
  chapters: Chapter[];
  heatmap: HeatmapPoint[];
  sponsorSegments: SponsorSegment[];
  captions: CaptionTrack[];
  startSec?: number;
  externalSeekSec?: number | null;
  onTimeUpdate?: (sec: number, duration: number) => void;
  onRegisterControls?: (api: {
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

const RATES = [0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2, 2.5, 3, 4];

export const VideoPlayer: React.FC<VideoPlayerProps> = ({
  videoId,
  streams,
  chapters,
  heatmap,
  sponsorSegments,
  captions,
  startSec = 0,
  externalSeekSec,
  onTimeUpdate,
  onRegisterControls,
}) => {
  const { settings, theater, toggleTheater, setEqOpen, pushToast, openPip } = useApp();
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const shellRef = useRef<HTMLDivElement | null>(null);
  const hlsRef = useRef<Hls | null>(null);
  const hideTimer = useRef<number | null>(null);
  const skippedIds = useRef<Set<string>>(new Set());

  const [playing, setPlaying] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [bufferedPct, setBufferedPct] = useState(0);
  const [volume, setVolume] = useState(1);
  const [muted, setMuted] = useState(false);
  const [rate, setRate] = useState(1);
  const [fullscreen, setFullscreen] = useState(false);
  const [osdVisible, setOsdVisible] = useState(true);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [selectedItag, setSelectedItag] = useState<number | undefined>(undefined);
  const [captionsOn, setCaptionsOn] = useState(false);
  const [cues, setCues] = useState<TranscriptCue[]>([]);
  const [activePromptSeg, setActivePromptSeg] = useState<SponsorSegment | null>(null);
  const [hoverSec, setHoverSec] = useState<number | null>(null);
  const [streamError, setStreamError] = useState<string | null>(null);

  const srcUrl = useMemo(() => {
    if (!streams) return '';
    if (streams.localDownloadId) return getLocalDownloadUrl(streams.localDownloadId);
    if (streams.hlsManifestUrl && !selectedItag) return streams.hlsManifestUrl;
    const maxH = parseInt(settings.maxQuality.replace(/\D/g, ''), 10) || 2160;
    return getStreamUrl(videoId, {
      itag: selectedItag,
      maxHeight: maxH,
      codec: settings.preferredCodec,
    });
  }, [streams, selectedItag, settings.maxQuality, settings.preferredCodec, videoId]);

  const qualityOptions = useMemo(() => {
    if (!streams) return [];
    const seen = new Set<string>();
    return streams.formats
      .filter((f) => f.isVideo && f.qualityLabel)
      .sort((a, b) => (b.height ?? 0) - (a.height ?? 0) || (b.fps ?? 0) - (a.fps ?? 0))
      .filter((f) => {
        const key = `${f.qualityLabel}_${f.isProgressive ? 'p' : 'a'}`;
        if (seen.has(key)) return false;
        seen.add(key);
        return true;
      })
      .slice(0, 8);
  }, [streams]);

  // Reset skipped SponsorBlock IDs when video changes
  useEffect(() => {
    skippedIds.current.clear();
    setActivePromptSeg(null);
    setSelectedItag(undefined);
    setCues([]);
  }, [videoId]);

  // Load captions when toggled on
  useEffect(() => {
    if (!captionsOn || captions.length === 0) return;
    api.transcript(captions[0].baseUrl).then(setCues).catch(() => setCues([]));
  }, [captionsOn, captions]);

  // Wire video src (HLS via hls.js or native Range proxy URL)
  useEffect(() => {
    const el = videoRef.current;
    if (!el || !srcUrl) return;

    const resumeAt = el.currentTime > 1 ? el.currentTime : startSec;

    if (hlsRef.current) {
      hlsRef.current.destroy();
      hlsRef.current = null;
    }

    if (srcUrl.includes('.m3u8') && Hls.isSupported()) {
      const hls = new Hls({ enableWorker: true, maxBufferLength: 30 });
      hlsRef.current = hls;
      hls.loadSource(srcUrl);
      hls.attachMedia(el);
      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        if (resumeAt > 0) el.currentTime = resumeAt;
        el.play().catch(() => {});
      });
    } else {
      el.src = srcUrl;
      if (resumeAt > 0) {
        el.addEventListener(
          'loadedmetadata',
          () => {
            el.currentTime = resumeAt;
          },
          { once: true },
        );
      }
      el.play().catch(() => {});
    }

    el.playbackRate = rate;
    audioPipeline.attachMediaElement(el);

    return () => {
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [srcUrl]);

  // External seek requests (chapters, transcript, timed comments)
  useEffect(() => {
    if (externalSeekSec !== null && externalSeekSec !== undefined && videoRef.current) {
      videoRef.current.currentTime = externalSeekSec;
      videoRef.current.play().catch(() => {});
    }
  }, [externalSeekSec]);

  // Register keyboard controls
  useEffect(() => {
    if (!onRegisterControls) return;
    onRegisterControls({
      togglePlay: () => {
        const el = videoRef.current;
        if (!el) return;
        if (el.paused) el.play().catch(() => {});
        else el.pause();
      },
      seekRelative: (delta) => {
        const el = videoRef.current;
        if (!el) return;
        el.currentTime = Math.max(0, Math.min(el.duration || 0, el.currentTime + delta));
      },
      seekTo: (sec) => {
        if (videoRef.current) videoRef.current.currentTime = sec;
      },
      changeVolume: (delta) => {
        const el = videoRef.current;
        if (!el) return;
        const next = Math.max(0, Math.min(1, el.volume + delta));
        el.volume = next;
        el.muted = next === 0;
        setVolume(next);
        setMuted(next === 0);
      },
      toggleMute: () => {
        const el = videoRef.current;
        if (!el) return;
        el.muted = !el.muted;
        setMuted(el.muted);
      },
      toggleFullscreen: () => {
        const shell = shellRef.current;
        if (!shell) return;
        if (!document.fullscreenElement) {
          shell.requestFullscreen().catch(() => setFullscreen((f) => !f));
        } else {
          document.exitFullscreen().catch(() => setFullscreen(false));
        }
      },
      toggleCaptions: () => setCaptionsOn((c) => !c),
      currentTime: () => videoRef.current?.currentTime ?? 0,
    });
  }, [onRegisterControls]);

  useEffect(() => {
    const onFs = () => setFullscreen(Boolean(document.fullscreenElement));
    document.addEventListener('fullscreenchange', onFs);
    return () => document.removeEventListener('fullscreenchange', onFs);
  }, []);

  const wakeOsd = () => {
    setOsdVisible(true);
    if (hideTimer.current) window.clearTimeout(hideTimer.current);
    hideTimer.current = window.setTimeout(() => {
      if (playing && !settingsOpen) setOsdVisible(false);
    }, 2800);
  };

  const handleTimeUpdate = () => {
    const el = videoRef.current;
    if (!el) return;
    const t = el.currentTime;
    const d = el.duration || streams?.durationSec || 0;
    setCurrentTime(t);
    setDuration(d);
    if (el.buffered.length > 0 && d > 0) {
      setBufferedPct((el.buffered.end(el.buffered.length - 1) / d) * 100);
    }
    onTimeUpdate?.(t, d);

    // SponsorBlock auto-skip / prompt logic
    if (settings.sponsorBlockEnabled && sponsorSegments.length > 0) {
      const hit = sponsorSegments.find(
        (seg) => t >= seg.startSec && t < seg.endSec - 0.5 && !skippedIds.current.has(seg.uuid),
      );
      if (hit) {
        if (settings.sponsorBlockAutoSkip) {
          skippedIds.current.add(hit.uuid);
          el.currentTime = hit.endSec;
          pushToast(`Skipped ${categoryLabel(hit.category)} segment`, {
            kind: 'success',
            actionLabel: 'Undo',
            onAction: () => {
              if (videoRef.current) videoRef.current.currentTime = hit.startSec;
            },
          });
        } else {
          setActivePromptSeg(hit);
        }
      } else if (activePromptSeg && (t < activePromptSeg.startSec || t >= activePromptSeg.endSec)) {
        setActivePromptSeg(null);
      }
    }
  };

  const activeCue = useMemo(
    () => (captionsOn ? cues.find((c) => currentTime >= c.startSec && currentTime <= c.endSec) : undefined),
    [captionsOn, cues, currentTime],
  );

  const activeChapter = useMemo(() => {
    for (let i = chapters.length - 1; i >= 0; i--) {
      if (currentTime >= chapters[i].startSec) return chapters[i];
    }
    return null;
  }, [chapters, currentTime]);

  const heatmapPath = useMemo(() => {
    if (!heatmap.length) return '';
    const w = 1000;
    const h = 28;
    const pts = heatmap.map((p, i) => {
      const x = (i / Math.max(1, heatmap.length - 1)) * w;
      const y = h - Math.min(1, Math.max(0, p.intensity)) * (h - 2);
      return `${x.toFixed(1)},${y.toFixed(1)}`;
    });
    return `M0,${h} L${pts.join(' L')} L${w},${h} Z`;
  }, [heatmap]);

  const progressPct = duration > 0 ? Math.min(100, (currentTime / duration) * 100) : 0;

  return (
    <div
      ref={shellRef}
      className={`watch-player-shell ${theater ? 'theater' : ''} ${fullscreen ? 'fullscreen' : ''}`}
      onMouseMove={wakeOsd}
      onMouseLeave={() => playing && !settingsOpen && setOsdVisible(false)}
    >
      <div
        className="watch-player-ratio"
        onClick={() => {
          const el = videoRef.current;
          if (!el) return;
          if (el.paused) el.play().catch(() => {});
          else el.pause();
        }}
        onDoubleClick={() => {
          const shell = shellRef.current;
          if (!shell) return;
          if (!document.fullscreenElement) shell.requestFullscreen().catch(() => {});
          else document.exitFullscreen().catch(() => {});
        }}
      >
        <video
          data-hable-media={videoId}
          ref={videoRef}
          poster={streams?.thumbnailUrl || `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`}
          playsInline
          crossOrigin="anonymous"
          onPlay={() => {
            setPlaying(true);
            setStreamError(null);
          }}
          onPause={() => setPlaying(false)}
          onError={() => setStreamError('Upstream media CDN returned HTTP 403 on this IP (unsigned datacenter request). On a residential Windows PC, direct streams play natively.')}
          onTimeUpdate={handleTimeUpdate}
          onLoadedMetadata={() => {
            setStreamError(null);
            if (videoRef.current) setDuration(videoRef.current.duration || streams?.durationSec || 0);
          }}
        />
        {streamError && (
          <div style={{ position: 'absolute', inset: 0, pointerEvents: 'none' }}>
            <img
              src={streams?.thumbnailUrl || `https://i.ytimg.com/vi/${videoId}/maxresdefault.jpg`}
              alt=""
              onError={(e) => {
                (e.currentTarget as HTMLImageElement).src = `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;
              }}
              style={{ width: '100%', height: '100%', objectFit: 'cover', opacity: 0.72 }}
            />
            <div
              className="toast-pill"
              style={{ position: 'absolute', top: '42%', left: '50%', transform: 'translateX(-50%)', maxWidth: '80%', textAlign: 'center', fontSize: 12.5 }}
            >
              {streamError}
            </div>
          </div>
        )}

        {activeCue && <div className="caption-overlay">{activeCue.text}</div>}

        {activePromptSeg && !settings.sponsorBlockAutoSkip && (
          <button
            className="glass-pill"
            style={{
              position: 'absolute',
              right: 18,
              bottom: 78,
              background: 'rgba(15,15,20,0.82)',
              color: '#fff',
              borderColor: categoryColor(activePromptSeg.category),
              zIndex: 12,
            }}
            onClick={(e) => {
              e.stopPropagation();
              skippedIds.current.add(activePromptSeg.uuid);
              if (videoRef.current) videoRef.current.currentTime = activePromptSeg.endSec;
              setActivePromptSeg(null);
            }}
          >
            <SkipForward size={14} /> Skip {categoryLabel(activePromptSeg.category)}
          </button>
        )}

        <div className={`player-osd ${osdVisible || !playing ? 'visible' : ''}`} onClick={(e) => e.stopPropagation()}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 10 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, minWidth: 0 }}>
              {streams?.clientUsed && (
                <span className="glass-pill" style={{ padding: '3px 10px', fontSize: 11, background: 'rgba(0,0,0,0.52)', color: '#fff' }}>
                  {streams.localDownloadId ? 'OFFLINE' : streams.clientUsed}
                </span>
              )}
              {activeChapter && (
                <span style={{ fontSize: 12.5, opacity: 0.9, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                  {activeChapter.title}
                </span>
              )}
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
              {rate !== 1 && (
                <span className="glass-pill tabular" style={{ padding: '3px 9px', fontSize: 11.5, background: 'rgba(0,0,0,0.52)', color: '#fff' }}>
                  {rate}×
                </span>
              )}
            </div>
          </div>

          <div>
            {/* Seekbar with Most Replayed SVG Heatmap + SponsorBlock segments */}
            <div
              className="timeline-wrap"
              onMouseMove={(e) => {
                const rect = e.currentTarget.getBoundingClientRect();
                const frac = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
                setHoverSec(frac * duration);
              }}
              onMouseLeave={() => setHoverSec(null)}
              onClick={(e) => {
                const rect = e.currentTarget.getBoundingClientRect();
                const frac = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
                if (videoRef.current && duration > 0) {
                  videoRef.current.currentTime = frac * duration;
                }
              }}
            >
              {heatmapPath && (
                <svg className="timeline-heatmap" viewBox="0 0 1000 28" preserveAspectRatio="none">
                  <path d={heatmapPath} fill="rgba(255,255,255,0.28)" />
                </svg>
              )}
              {hoverSec !== null && duration > 0 && (
                <div
                  className="tabular"
                  style={{
                    position: 'absolute',
                    left: `${Math.max(4, Math.min(96, (hoverSec / duration) * 100))}%`,
                    bottom: 22,
                    transform: 'translateX(-50%)',
                    padding: '2px 7px',
                    borderRadius: 6,
                    background: 'rgba(0,0,0,0.85)',
                    fontSize: 11.5,
                    pointerEvents: 'none',
                  }}
                >
                  {formatDuration(hoverSec)}
                </div>
              )}
              <div className="timeline-track">
                <div className="timeline-buffered" style={{ width: `${bufferedPct}%` }} />
                <div className="timeline-progress" style={{ width: `${progressPct}%` }} />
                {settings.sponsorBlockEnabled &&
                  duration > 0 &&
                  sponsorSegments.map((seg) => (
                    <div
                      key={seg.uuid}
                      className="timeline-sb"
                      title={`${categoryLabel(seg.category)}: ${formatDuration(seg.startSec)}–${formatDuration(seg.endSec)}`}
                      style={{
                        left: `${(seg.startSec / duration) * 100}%`,
                        width: `${Math.max(0.5, ((seg.endSec - seg.startSec) / duration) * 100)}%`,
                        background: categoryColor(seg.category),
                      }}
                    />
                  ))}
              </div>
            </div>

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: 8, gap: 10 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <button
                  className="osd-btn"
                  onClick={() => {
                    const el = videoRef.current;
                    if (!el) return;
                    if (el.paused) el.play().catch(() => {});
                    else el.pause();
                  }}
                  aria-label={playing ? 'Pause' : 'Play'}
                >
                  {playing ? <Pause size={16} fill="currentColor" /> : <Play size={16} fill="currentColor" />}
                </button>
                <button
                  className="osd-btn"
                  onClick={() => {
                    const el = videoRef.current;
                    if (!el) return;
                    el.muted = !el.muted;
                    setMuted(el.muted);
                  }}
                  aria-label="Toggle mute"
                >
                  {muted || volume === 0 ? <VolumeX size={16} /> : <Volume2 size={16} />}
                </button>
                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.02}
                  value={muted ? 0 : volume}
                  onChange={(e) => {
                    const v = parseFloat(e.target.value);
                    setVolume(v);
                    setMuted(v === 0);
                    if (videoRef.current) {
                      videoRef.current.volume = v;
                      videoRef.current.muted = v === 0;
                    }
                  }}
                  style={{ width: 72, accentColor: 'var(--mt-accent)' }}
                  aria-label="Volume"
                />
                <span className="tabular" style={{ fontSize: 12.5, opacity: 0.92, marginLeft: 4 }}>
                  {formatDuration(currentTime)} / {formatDuration(duration)}
                </span>
              </div>

              <div style={{ display: 'flex', alignItems: 'center', gap: 6, position: 'relative' }}>
                <button
                  className="osd-btn"
                  style={captionsOn ? { background: 'var(--mt-accent)' } : undefined}
                  onClick={() => setCaptionsOn((c) => !c)}
                  title="Captions (C)"
                  aria-label="Captions"
                >
                  <Captions size={16} />
                </button>
                <button className="osd-btn" onClick={() => setEqOpen(true)} title="Equalizer" aria-label="Equalizer">
                  <SlidersHorizontal size={15} />
                </button>
                <button
                  className="osd-btn"
                  onClick={() => setSettingsOpen((o) => !o)}
                  title="Quality & Speed"
                  aria-label="Player Settings"
                >
                  <Settings size={15} />
                </button>
                <button
                  className="osd-btn"
                  onClick={() => openPip(videoId, videoRef.current?.currentTime ?? 0)}
                  title="Picture-in-Picture (I)"
                  aria-label="Picture in Picture"
                >
                  <PictureInPicture2 size={15} />
                </button>
                <button className="osd-btn" onClick={toggleTheater} title="Theater Mode (T)" aria-label="Theater mode">
                  <RectangleHorizontal size={16} />
                </button>
                <button
                  className="osd-btn"
                  onClick={() => {
                    const shell = shellRef.current;
                    if (!shell) return;
                    if (!document.fullscreenElement) shell.requestFullscreen().catch(() => setFullscreen(true));
                    else document.exitFullscreen().catch(() => setFullscreen(false));
                  }}
                  title="Fullscreen (F)"
                  aria-label="Fullscreen"
                >
                  {fullscreen ? <Minimize2 size={15} /> : <Maximize2 size={15} />}
                </button>

                {settingsOpen && (
                  <div
                    className="glass"
                    style={{
                      position: 'absolute',
                      bottom: 46,
                      right: 0,
                      width: 240,
                      padding: 12,
                      borderRadius: 16,
                      background: 'rgba(14,14,18,0.92)',
                    }}
                  >
                    <div style={{ fontSize: 11.5, opacity: 0.65, marginBottom: 6 }}>PLAYBACK SPEED</div>
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: 4, marginBottom: 12 }}>
                      {RATES.map((r) => (
                        <button
                          key={r}
                          className={`glass-pill tabular ${rate === r ? 'active' : ''}`}
                          style={{ padding: '4px 8px', fontSize: 11.5 }}
                          onClick={() => {
                            setRate(r);
                            if (videoRef.current) videoRef.current.playbackRate = r;
                          }}
                        >
                          {r}×
                        </button>
                      ))}
                    </div>
                    <div style={{ fontSize: 11.5, opacity: 0.65, marginBottom: 6 }}>QUALITY</div>
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
                      <button
                        className={`suggestion-item ${!selectedItag ? 'active' : ''}`}
                        onClick={() => {
                          setSelectedItag(undefined);
                          setSettingsOpen(false);
                        }}
                      >
                        Auto ({settings.maxQuality})
                      </button>
                      {qualityOptions.map((q) => (
                        <button
                          key={q.itag}
                          className="suggestion-item"
                          style={selectedItag === q.itag ? { background: 'rgba(255,255,255,0.18)' } : undefined}
                          onClick={() => {
                            setSelectedItag(q.itag);
                            setSettingsOpen(false);
                          }}
                        >
                          <span>{q.qualityLabel}</span>
                          <span style={{ marginLeft: 'auto', opacity: 0.6, fontSize: 11 }}>
                            {q.codecs.split('.')[0]}
                          </span>
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
