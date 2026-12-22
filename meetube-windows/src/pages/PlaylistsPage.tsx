import React, { useEffect, useState } from 'react';
import { Plus, Trash2 } from 'lucide-react';
import { api } from '../api/client';
import { useApp } from '../state/appStore';
import type { HistoryItem, PlaylistItem, PlaylistRecord } from '../types';
import { formatDuration } from '../utils/format';

export const PlaylistsPage: React.FC = () => {
  const { navigate, pushToast } = useApp();
  const [tab, setTab] = useState<'history' | 'playlists'>('playlists');
  const [playlists, setPlaylists] = useState<PlaylistRecord[]>([]);
  const [activePl, setActivePl] = useState<string>('watch_later');
  const [items, setItems] = useState<PlaylistItem[]>([]);
  const [history, setHistory] = useState<HistoryItem[]>([]);
  const [newTitle, setNewTitle] = useState('');

  const loadAll = async () => {
    const [pls, hist] = await Promise.all([api.listPlaylists(), api.listHistory(200, 0)]);
    setPlaylists(pls);
    setHistory(hist);
  };

  useEffect(() => {
    loadAll().catch(() => {});
  }, []);

  useEffect(() => {
    if (activePl) api.playlistItems(activePl).then(setItems).catch(() => setItems([]));
  }, [activePl]);

  return (
    <div className="content-max" style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
        <div className="chip-bar" style={{ paddingBottom: 0 }}>
          <button className={`glass-pill ${tab === 'playlists' ? 'active' : ''}`} onClick={() => setTab('playlists')}>
            Playlists ({playlists.length})
          </button>
          <button className={`glass-pill ${tab === 'history' ? 'active' : ''}`} onClick={() => setTab('history')}>
            Watch History ({history.length})
          </button>
        </div>

        {tab === 'history' && history.length > 0 && (
          <button
            className="glass-pill"
            onClick={async () => {
              await api.clearHistory();
              await loadAll();
              pushToast('Cleared watch history');
            }}
          >
            <Trash2 size={13} /> Clear History
          </button>
        )}
      </div>

      {tab === 'playlists' ? (
        <div style={{ display: 'grid', gridTemplateColumns: 'minmax(240px, 300px) minmax(0, 1fr)', gap: 16 }}>
          <div className="glass" style={{ padding: 14, borderRadius: 20, display: 'flex', flexDirection: 'column', gap: 8 }}>
            <form
              style={{ display: 'flex', gap: 6, marginBottom: 6 }}
              onSubmit={async (e) => {
                e.preventDefault();
                if (!newTitle.trim()) return;
                await api.createPlaylist(newTitle.trim());
                setNewTitle('');
                await loadAll();
                pushToast('Created playlist', { kind: 'success' });
              }}
            >
              <input
                value={newTitle}
                onChange={(e) => setNewTitle(e.target.value)}
                placeholder="New playlist…"
                style={{
                  flex: 1,
                  minWidth: 0,
                  padding: '7px 10px',
                  borderRadius: 10,
                  border: '1px solid var(--mt-glass-stroke)',
                  background: 'var(--mt-glass-fill)',
                  color: 'var(--mt-fg)',
                }}
              />
              <button className="accent-btn" style={{ padding: '7px 10px' }} type="submit" aria-label="Create playlist">
                <Plus size={14} />
              </button>
            </form>
            {playlists.map((p) => (
              <button
                key={p.id}
                className={`nav-item ${activePl === p.id ? 'active' : ''}`}
                style={{ justifyContent: 'space-between' }}
                onClick={() => setActivePl(p.id)}
              >
                <span style={{ overflow: 'hidden', textOverflow: 'ellipsis' }}>{p.title}</span>
                <span className="tabular" style={{ fontSize: 11.5, opacity: 0.65 }}>{p.itemCount}</span>
              </button>
            ))}
          </div>

          <div className="glass" style={{ padding: 16, borderRadius: 20, display: 'flex', flexDirection: 'column', gap: 10 }}>
            {items.length === 0 ? (
              <div style={{ color: 'var(--mt-fg-secondary)', padding: 18 }}>This playlist is empty. Save videos using the Save button on any watch page.</div>
            ) : (
              items.slice(0, 120).map((it) => (
                <div
                  key={it.videoId}
                  className="glass-soft"
                  style={{ display: 'flex', alignItems: 'center', gap: 12, padding: 8, borderRadius: 14, cursor: 'pointer' }}
                  onClick={() => navigate('watch', { videoId: it.videoId })}
                >
                  <img src={it.thumbnailUrl} alt={it.title} style={{ width: 112, height: 64, borderRadius: 10, objectFit: 'cover' }} />
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{ fontWeight: 600, fontSize: 13.5 }}>{it.title}</div>
                    <div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>
                      {it.author} · {formatDuration(it.durationSec)}
                    </div>
                  </div>
                  <button
                    className="icon-btn"
                    onClick={async (e) => {
                      e.stopPropagation();
                      await api.removeFromPlaylist(activePl, it.videoId);
                      setItems((prev) => prev.filter((x) => x.videoId !== it.videoId));
                    }}
                    aria-label="Remove"
                  >
                    <Trash2 size={14} />
                  </button>
                </div>
              ))
            )}
          </div>
        </div>
      ) : (
        <div className="glass" style={{ padding: 16, borderRadius: 20, display: 'flex', flexDirection: 'column', gap: 8 }}>
          {history.length === 0 ? (
            <div style={{ color: 'var(--mt-fg-secondary)', padding: 18 }}>No watch history yet.</div>
          ) : (
            history.slice(0, 200).map((h) => (
              <div
                key={h.videoId}
                className="glass-soft"
                style={{ display: 'flex', alignItems: 'center', gap: 12, padding: 8, borderRadius: 14, cursor: 'pointer' }}
                onClick={() => navigate('watch', { videoId: h.videoId, startSec: h.positionSec })}
              >
                <img src={h.thumbnailUrl} alt={h.title} style={{ width: 112, height: 64, borderRadius: 10, objectFit: 'cover' }} />
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontWeight: 600, fontSize: 13.5 }}>{h.title}</div>
                  <div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>
                    {h.author} · {h.appMode.toUpperCase()} · {formatDuration(h.positionSec)} / {formatDuration(h.durationSec)}
                  </div>
                </div>
                <button
                  className="icon-btn"
                  onClick={async (e) => {
                    e.stopPropagation();
                    await api.removeHistory(h.videoId);
                    setHistory((prev) => prev.filter((x) => x.videoId !== h.videoId));
                  }}
                >
                  <Trash2 size={14} />
                </button>
              </div>
            ))
          )}
        </div>
      )}
    </div>
  );
};
