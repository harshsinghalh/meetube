import React, { useState } from 'react';
import { Download, Play, Trash2, XCircle } from 'lucide-react';
import { api } from '../api/client';
import { useApp } from '../state/appStore';
import { formatBytes } from '../utils/format';

export const DownloadsPage: React.FC = () => {
  const { downloads, refreshDownloads, navigate, pushToast } = useApp();
  const [urlInput, setUrlInput] = useState('');
  const [kind, setKind] = useState<'video' | 'audio'>('video');
  const [quality, setQuality] = useState('2160p');
  const [container, setContainer] = useState('mp4');

  const extractVideoId = (raw: string): string => {
    const trimmed = raw.trim();
    const m = trimmed.match(/(?:v=|youtu\.be\/|shorts\/)([a-zA-Z0-9_-]{11})/);
    return m ? m[1] : trimmed;
  };

  const handleQueue = async (e: React.FormEvent) => {
    e.preventDefault();
    const videoId = extractVideoId(urlInput);
    if (!videoId) return;
    try {
      await api.enqueueDownload({
        videoId,
        title: `Download ${videoId}`,
        author: 'YouTube',
        thumbnailUrl: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
        kind,
        quality,
        container,
        includeSubtitles: true,
      });
      setUrlInput('');
      await refreshDownloads();
      pushToast(`Queued ${kind === 'video' ? quality : container.toUpperCase()} download`, { kind: 'success' });
    } catch (err) {
      pushToast(`Failed to queue download: ${String(err)}`, { kind: 'error' });
    }
  };

  return (
    <div className="content-max" style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <form className="glass" onSubmit={handleQueue} style={{ padding: 18, borderRadius: 22, display: 'flex', flexWrap: 'wrap', gap: 10, alignItems: 'center' }}>
        <input
          value={urlInput}
          onChange={(e) => setUrlInput(e.target.value)}
          placeholder="Paste YouTube URL or 11-char video ID for 4K mux / audio download…"
          style={{
            flex: '1 1 280px',
            padding: '10px 14px',
            borderRadius: 14,
            border: '1px solid var(--mt-glass-stroke)',
            background: 'var(--mt-glass-fill)',
            color: 'var(--mt-fg)',
          }}
        />
        <select
          value={kind}
          onChange={(e) => {
            const k = e.target.value as 'video' | 'audio';
            setKind(k);
            setContainer(k === 'audio' ? 'm4a' : 'mp4');
          }}
          className="glass-pill"
          style={{ background: 'var(--mt-surface)' }}
        >
          <option value="video">Video + Audio Mux</option>
          <option value="audio">Audio Only</option>
        </select>
        {kind === 'video' ? (
          <select value={quality} onChange={(e) => setQuality(e.target.value)} className="glass-pill" style={{ background: 'var(--mt-surface)' }}>
            <option value="2160p">4K (2160p60)</option>
            <option value="1440p">1440p</option>
            <option value="1080p">1080p60</option>
            <option value="720p">720p</option>
            <option value="360p">360p</option>
          </select>
        ) : (
          <select value={container} onChange={(e) => setContainer(e.target.value)} className="glass-pill" style={{ background: 'var(--mt-surface)' }}>
            <option value="mp3">MP3</option>
            <option value="m4a">M4A (AAC)</option>
            <option value="opus">Opus</option>
          </select>
        )}
        <button className="accent-btn" type="submit">
          <Download size={14} /> Queue Download
        </button>
      </form>

      <div className="glass" style={{ padding: 18, borderRadius: 22 }}>
        <h2 style={{ margin: '0 0 14px', fontSize: 17 }}>Offline Library &amp; 4K Queue ({downloads.length})</h2>
        {downloads.length === 0 ? (
          <div style={{ color: 'var(--mt-fg-secondary)', padding: 20, fontSize: 13.5 }}>
            No downloads yet. Click Download on any video card or paste a link above to save 4K muxed videos or MP3/M4A/Opus audio offline.
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            {downloads.map((job) => (
              <div key={job.id} className="glass-soft" style={{ padding: 12, borderRadius: 16, display: 'flex', alignItems: 'center', gap: 14, flexWrap: 'wrap' }}>
                <img src={job.thumbnailUrl} alt={job.title} style={{ width: 112, height: 64, borderRadius: 10, objectFit: 'cover' }} />
                <div style={{ flex: 1, minWidth: 200 }}>
                  <div style={{ fontWeight: 700, fontSize: 14 }}>{job.title}</div>
                  <div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)', marginTop: 2 }}>
                    {job.qualityLabel.toUpperCase()} · {job.container.toUpperCase()} · {job.codec || 'auto'} ·{' '}
                    <span style={{ color: job.status === 'completed' ? '#1FD67A' : job.status === 'failed' ? '#FF453A' : 'var(--mt-link)' }}>
                      {job.status.toUpperCase()}
                    </span>
                  </div>
                  <div style={{ height: 5, borderRadius: 99, background: 'var(--mt-track)', marginTop: 8, overflow: 'hidden' }}>
                    <div
                      style={{
                        height: '100%',
                        width: `${Math.round(job.progress * 100)}%`,
                        background: job.status === 'completed' ? '#1FD67A' : 'linear-gradient(90deg, var(--mt-accent), var(--mt-accent-end))',
                        transition: 'width 200ms',
                      }}
                    />
                  </div>
                  <div className="tabular" style={{ fontSize: 11.5, color: 'var(--mt-fg-muted)', marginTop: 4 }}>
                    {formatBytes(job.bytesDownloaded)} {job.bytesTotal > 0 ? `/ ${formatBytes(job.bytesTotal)}` : ''} ({Math.round(job.progress * 100)}%)
                    {job.errorMessage ? ` · ${job.errorMessage}` : ''}
                  </div>
                </div>

                <div style={{ display: 'flex', gap: 6 }}>
                  {job.status === 'completed' && (
                    <button className="accent-btn" style={{ padding: '6px 12px' }} onClick={() => navigate('watch', { videoId: job.videoId })}>
                      <Play size={13} fill="currentColor" /> Play Offline
                    </button>
                  )}
                  {(job.status === 'downloading' || job.status === 'queued') && (
                    <button
                      className="icon-btn"
                      onClick={async () => {
                        await api.cancelDownload(job.id);
                        await refreshDownloads();
                      }}
                      title="Cancel"
                    >
                      <XCircle size={16} />
                    </button>
                  )}
                  <button
                    className="icon-btn"
                    onClick={async () => {
                      await api.deleteDownload(job.id);
                      await refreshDownloads();
                    }}
                    title="Delete"
                  >
                    <Trash2 size={15} />
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
