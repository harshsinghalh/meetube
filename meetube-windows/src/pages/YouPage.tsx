import React, { useEffect, useState } from 'react';
import { Download, History, Library, Sparkles, Users } from 'lucide-react';
import { api } from '../api/client';
import { useApp } from '../state/appStore';
import type { DiagnosticsInfo } from '../types';

export const YouPage: React.FC = () => {
  const { navigate, accounts, setSignInOpen } = useApp();
  const [diag, setDiag] = useState<DiagnosticsInfo | null>(null);
  const active = accounts.find((a) => a.isActive);

  useEffect(() => {
    api.diagnostics().then(setDiag).catch(() => {});
  }, []);

  return (
    <div className="content-max" style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div className="glass" style={{ padding: 24, borderRadius: 26, display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 16 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
          <div className="avatar" style={{ width: 64, height: 64, fontSize: 26 }}>
            {active?.displayName?.[0]?.toUpperCase() || 'G'}
          </div>
          <div>
            <h1 style={{ margin: 0, fontSize: 22 }}>{active?.displayName || 'Guest'}</h1>
            <div style={{ fontSize: 13, color: 'var(--mt-fg-secondary)' }}>
              SQLite Database: {diag?.dbIntegrity === 'ok' ? 'Healthy (WAL)' : 'Checking…'}
            </div>
          </div>
        </div>
        <button className="accent-btn" onClick={() => setSignInOpen(true)}>
          Manage Account
        </button>
      </div>

      {/* Recap Card */}
      <div
        className="glass"
        style={{
          padding: 24,
          borderRadius: 26,
          background: 'linear-gradient(135deg, color-mix(in srgb, var(--mt-accent) 28%, transparent), color-mix(in srgb, var(--mt-accent-end) 22%, transparent))',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontWeight: 700, fontSize: 13, marginBottom: 8 }}>
          <Sparkles size={15} /> YOUR 2026 RECAP
        </div>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: 14 }}>
          <div className="glass-soft" style={{ padding: 14, borderRadius: 16 }}>
            <div style={{ fontSize: 26, fontWeight: 800 }} className="tabular">{diag?.historyCount ?? 0}</div>
            <div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>Videos &amp; tracks played</div>
          </div>
          <div className="glass-soft" style={{ padding: 14, borderRadius: 16 }}>
            <div style={{ fontSize: 26, fontWeight: 800 }} className="tabular">{diag?.playlistCount ?? 0}</div>
            <div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>Playlists curated</div>
          </div>
          <div className="glass-soft" style={{ padding: 14, borderRadius: 16 }}>
            <div style={{ fontSize: 26, fontWeight: 800 }} className="tabular">{diag?.subscriptionCount ?? 0}</div>
            <div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>Subscribed channels</div>
          </div>
          <div className="glass-soft" style={{ padding: 14, borderRadius: 16 }}>
            <div style={{ fontSize: 26, fontWeight: 800 }} className="tabular">{diag?.downloadCount ?? 0}</div>
            <div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>Saved offline</div>
          </div>
        </div>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 12 }}>
        <button className="glass" style={{ padding: 18, borderRadius: 20, textAlign: 'left', display: 'flex', alignItems: 'center', gap: 12 }} onClick={() => navigate('playlists')}>
          <History size={20} style={{ color: 'var(--mt-accent)' }} />
          <div><div style={{ fontWeight: 700 }}>History</div><div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>Resume where you left off</div></div>
        </button>
        <button className="glass" style={{ padding: 18, borderRadius: 20, textAlign: 'left', display: 'flex', alignItems: 'center', gap: 12 }} onClick={() => navigate('playlists')}>
          <Library size={20} style={{ color: 'var(--mt-accent)' }} />
          <div><div style={{ fontWeight: 700 }}>Playlists</div><div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>Watch Later &amp; custom</div></div>
        </button>
        <button className="glass" style={{ padding: 18, borderRadius: 20, textAlign: 'left', display: 'flex', alignItems: 'center', gap: 12 }} onClick={() => navigate('downloads')}>
          <Download size={20} style={{ color: 'var(--mt-accent)' }} />
          <div><div style={{ fontWeight: 700 }}>Downloads</div><div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>4K offline library</div></div>
        </button>
        <button className="glass" style={{ padding: 18, borderRadius: 20, textAlign: 'left', display: 'flex', alignItems: 'center', gap: 12 }} onClick={() => navigate('subscriptions')}>
          <Users size={20} style={{ color: 'var(--mt-accent)' }} />
          <div><div style={{ fontWeight: 700 }}>Subscriptions</div><div style={{ fontSize: 12, color: 'var(--mt-fg-secondary)' }}>Your creator feeds</div></div>
        </button>
      </div>
    </div>
  );
};
