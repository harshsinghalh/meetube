import React, { useEffect, useRef, useState } from 'react';
import { Maximize2, Pause, Play, X } from 'lucide-react';
import { getStreamUrl, initApiBase, tauriInvoke } from '../api/client';

export const PipWindow: React.FC = () => {
  const [videoId, setVideoId] = useState('');
  const [src, setSrc] = useState('');
  const [playing, setPlaying] = useState(true);
  const [streamErr, setStreamErr] = useState(false);
  const videoRef = useRef<HTMLVideoElement | null>(null);

  useEffect(() => {
    const hash = window.location.hash;
    const qs = new URLSearchParams(hash.includes('?') ? hash.split('?')[1] : '');
    const v = qs.get('v') || '';
    const t = parseFloat(qs.get('t') || '0');
    setVideoId(v);
    setStreamErr(false);
    initApiBase().then(() => {
      if (v) setSrc(getStreamUrl(v, { maxHeight: 720 }));
      window.setTimeout(() => {
        if (videoRef.current && t > 0) videoRef.current.currentTime = t;
      }, 600);
    });
  }, []);

  const thumb = videoId ? `https://i.ytimg.com/vi/${videoId}/maxresdefault.jpg` : '';

  return (
    <div className="pip-shell" data-tauri-drag-region>
      {src ? (
        <video
          ref={videoRef}
          src={src}
          poster={thumb}
          autoPlay
          playsInline
          onPlay={() => {
            setPlaying(true);
            setStreamErr(false);
          }}
          onPause={() => setPlaying(false)}
          onError={() => setStreamErr(true)}
        />
      ) : (
        <div style={{ width: '100%', height: '100%', display: 'grid', placeItems: 'center', color: '#fff', fontSize: 13 }}>
          MeeTube Floating PiP ({videoId || 'Ready'})
        </div>
      )}
      {streamErr && thumb && (
        <img
          src={thumb}
          alt="PiP preview"
          onError={(e) => {
            (e.currentTarget as HTMLImageElement).src = `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;
          }}
          style={{ position: 'absolute', inset: 0, width: '100%', height: '100%', objectFit: 'cover', pointerEvents: 'none' }}
        />
      )}
      <div
        className="pip-overlay"
        data-tauri-drag-region
        style={streamErr ? { opacity: 1 } : undefined}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }} data-tauri-drag-region>
          <span
            className="glass-pill"
            style={{ color: '#fff', fontSize: 11, fontWeight: 700, padding: '3px 9px', background: 'rgba(12,12,16,0.68)' }}
          >
            MeeTube PiP · Always on Top
          </span>
          <div style={{ display: 'flex', gap: 4 }}>
            <button
              className="osd-btn"
              style={{ width: 28, height: 28 }}
              onClick={() => tauriInvoke('close_pip_window')}
              title="Close PiP"
            >
              <X size={13} />
            </button>
          </div>
        </div>
        <div style={{ display: 'flex', justifyContent: 'center', gap: 10 }}>
          <button
            className="osd-btn"
            onClick={() => {
              const el = videoRef.current;
              if (!el) return;
              if (el.paused) el.play().catch(() => {});
              else el.pause();
            }}
          >
            {playing ? <Pause size={15} fill="currentColor" /> : <Play size={15} fill="currentColor" />}
          </button>
          <button className="osd-btn" onClick={() => tauriInvoke('close_pip_window')} title="Return to Main">
            <Maximize2 size={14} />
          </button>
        </div>
      </div>
    </div>
  );
};
