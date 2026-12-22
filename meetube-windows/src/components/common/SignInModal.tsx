import React, { useEffect, useState } from 'react';
import { ExternalLink, LogOut, ShieldCheck, X } from 'lucide-react';
import { api } from '../../api/client';
import { useApp } from '../../state/appStore';
import type { DeviceAuthResponse } from '../../types';

export const SignInModal: React.FC = () => {
  const { signInOpen, setSignInOpen, accounts, refreshAccounts, pushToast } = useApp();
  const [auth, setAuth] = useState<DeviceAuthResponse | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!auth) return;
    const timer = window.setInterval(async () => {
      try {
        const res = await api.pollDeviceAuth(auth.deviceCode);
        if (res.authorized) {
          setAuth(null);
          await refreshAccounts();
          pushToast('Signed in to YouTube account!', { kind: 'success' });
          setSignInOpen(false);
        }
      } catch {
        // Keep polling until expiry or cancel
      }
    }, (auth.interval || 5) * 1000);
    return () => window.clearInterval(timer);
  }, [auth, refreshAccounts, pushToast, setSignInOpen]);

  if (!signInOpen) return null;
  const active = accounts.find((a) => a.isActive);

  const startOAuth = async () => {
    setBusy(true);
    try {
      const code = await api.startDeviceAuth();
      setAuth(code);
    } catch (e) {
      pushToast(`OAuth device code failed: ${String(e)}`, { kind: 'error' });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={() => setSignInOpen(false)}>
      <div className="modal-card glass" onClick={(e) => e.stopPropagation()} style={{ maxWidth: 460 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 18 }}>
          <h2 style={{ margin: 0, fontSize: 18 }}>Account & Sync</h2>
          <button className="icon-btn" onClick={() => setSignInOpen(false)} aria-label="Close">
            <X size={18} />
          </button>
        </div>

        <div className="glass-soft" style={{ padding: 14, borderRadius: 16, display: 'flex', alignItems: 'center', gap: 12, marginBottom: 18 }}>
          <div className="avatar" style={{ width: 44, height: 44, fontSize: 18 }}>
            {active?.displayName?.[0]?.toUpperCase() || 'G'}
          </div>
          <div style={{ flex: 1 }}>
            <div style={{ fontWeight: 700 }}>{active?.displayName || 'Guest Mode'}</div>
            <div style={{ fontSize: 12.5, color: 'var(--mt-fg-secondary)' }}>
              {active?.isGuest === false ? active.email || 'Connected via TV OAuth' : 'Local SQLite History, Playlists & Downloads'}
            </div>
          </div>
          {active?.isGuest === false && (
            <button
              className="glass-pill"
              onClick={async () => {
                await api.signOut();
                await refreshAccounts();
                pushToast('Switched to anonymous guest mode.');
              }}
            >
              <LogOut size={13} /> Sign Out
            </button>
          )}
        </div>

        {auth ? (
          <div className="glass-soft" style={{ padding: 18, borderRadius: 18, textAlign: 'center' }}>
            <div style={{ fontSize: 13, color: 'var(--mt-fg-secondary)', marginBottom: 6 }}>
              Enter this code at Google Device Sign-In:
            </div>
            <div
              className="tabular"
              style={{
                fontFamily: 'var(--mt-mono)',
                fontSize: 30,
                fontWeight: 800,
                letterSpacing: '0.12em',
                margin: '10px 0 14px',
              }}
            >
              {auth.userCode}
            </div>
            <a className="accent-btn" href={auth.verificationUrl} target="_blank" rel="noreferrer">
              <ExternalLink size={14} /> Open {auth.verificationUrl}
            </a>
            <div style={{ fontSize: 12, color: 'var(--mt-fg-muted)', marginTop: 12 }}>
              Waiting for authorization…
            </div>
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            <button className="accent-btn" style={{ justifyContent: 'center', padding: '12px 18px' }} onClick={startOAuth} disabled={busy}>
              <ShieldCheck size={16} /> {busy ? 'Requesting code…' : 'Sign in with Google (TV Device Code)'}
            </button>
            <button className="glass-pill" style={{ justifyContent: 'center', padding: '10px 18px' }} onClick={() => setSignInOpen(false)}>
              Continue in Anonymous Guest Mode
            </button>
          </div>
        )}
      </div>
    </div>
  );
};
