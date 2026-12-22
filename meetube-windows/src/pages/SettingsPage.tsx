import React, { useEffect, useState } from 'react';
import { RefreshCw, Search, Shield, Sparkles } from 'lucide-react';
import { api } from '../api/client';
import { useApp } from '../state/appStore';
import type { AccentName, DiagnosticsInfo, HomeEffect, SheetStyle, UpdateInfo } from '../types';
import { ACCENT_PALETTES } from '../utils/format';

export const SettingsPage: React.FC = () => {
  const { settings, updateSetting, pushToast, setEqOpen } = useApp();
  const [filter, setFilter] = useState('');
  const [diag, setDiag] = useState<DiagnosticsInfo | null>(null);
  const [update, setUpdate] = useState<UpdateInfo | null>(null);

  useEffect(() => {
    api.diagnostics().then(setDiag).catch(() => {});
  }, []);

  const match = (text: string) => !filter.trim() || text.toLowerCase().includes(filter.toLowerCase());

  return (
    <div className="content-max" style={{ display: 'flex', flexDirection: 'column', gap: 18, maxWidth: 960 }}>
      <div className="glass" style={{ padding: 14, borderRadius: 20, display: 'flex', alignItems: 'center', gap: 10 }}>
        <Search size={16} style={{ opacity: 0.6 }} />
        <input
          value={filter}
          onChange={(e) => setFilter(e.target.value)}
          placeholder="Search settings (theme, accent, codec, SponsorBlock, tray, updater…)"
          style={{ flex: 1, border: 'none', outline: 'none', background: 'transparent', color: 'var(--mt-fg)', fontSize: 14 }}
        />
      </div>

      {/* Appearance & Liquid Glass Themes */}
      {match('appearance theme dark light amoled mist glass accent ember sakura ocean particles') && (
        <section className="glass" style={{ padding: 20, borderRadius: 24, display: 'flex', flexDirection: 'column', gap: 16 }}>
          <h2 style={{ margin: 0, fontSize: 16, display: 'flex', alignItems: 'center', gap: 8 }}>
            <Sparkles size={16} style={{ color: 'var(--mt-accent)' }} /> Liquid Glass &amp; Appearance
          </h2>

          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
            <span>Theme Mode</span>
            <div style={{ display: 'flex', gap: 6 }}>
              {(['dark', 'light'] as const).map((t) => (
                <button key={t} className={`glass-pill ${settings.theme === t ? 'active' : ''}`} onClick={() => updateSetting('theme', t)} style={{ textTransform: 'capitalize' }}>
                  {t === 'dark' ? 'AMOLED Dark' : 'Light'}
                </button>
              ))}
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
            <span>Sheet Surface Style</span>
            <div style={{ display: 'flex', gap: 6 }}>
              {(['glass', 'amoled', 'mist'] as SheetStyle[]).map((s) => (
                <button key={s} className={`glass-pill ${settings.sheetStyle === s ? 'active' : ''}`} onClick={() => updateSetting('sheetStyle', s)} style={{ textTransform: 'capitalize' }}>
                  {s}
                </button>
              ))}
            </div>
          </div>

          <div>
            <div style={{ marginBottom: 8 }}>Accent Palette (9 Android Presets)</div>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, alignItems: 'center' }}>
              {ACCENT_PALETTES.map((a) => (
                <button
                  key={a.id}
                  className={`glass-pill ${settings.accent === a.id ? 'active' : ''}`}
                  onClick={() => updateSetting('accent', a.id as AccentName)}
                >
                  <span style={{ width: 12, height: 12, borderRadius: '50%', background: `linear-gradient(135deg, ${a.start}, ${a.end})` }} />
                  {a.name}
                </button>
              ))}
              {settings.accent === 'custom' && (
                <input
                  type="color"
                  value={settings.customAccentHex}
                  onChange={(e) => updateSetting('customAccentHex', e.target.value)}
                  style={{ width: 34, height: 34, border: 'none', background: 'transparent', cursor: 'pointer' }}
                />
              )}
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
            <span>Ambient Particles</span>
            <div style={{ display: 'flex', gap: 6 }}>
              {(['none', 'snow', 'sakura', 'stars'] as HomeEffect[]).map((fx) => (
                <button key={fx} className={`glass-pill ${settings.homeEffect === fx ? 'active' : ''}`} onClick={() => updateSetting('homeEffect', fx)} style={{ textTransform: 'capitalize' }}>
                  {fx}
                </button>
              ))}
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span>YouTube Mode (Classic sharp cards)</span>
            <button className={`glass-switch ${settings.youtubeMode ? 'on' : ''}`} onClick={() => updateSetting('youtubeMode', !settings.youtubeMode)} />
          </div>

          <div>
            <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 13, marginBottom: 6 }}>
              <span>Ambient Glow Intensity</span>
              <span className="tabular">{Math.round(settings.ambientGlowIntensity * 100)}%</span>
            </div>
            <input
              type="range"
              min={0}
              max={1}
              step={0.05}
              value={settings.ambientGlowIntensity}
              onChange={(e) => updateSetting('ambientGlowIntensity', parseFloat(e.target.value))}
              style={{ width: '100%', accentColor: 'var(--mt-accent)' }}
            />
          </div>
        </section>
      )}

      {/* Playback, Codecs, SponsorBlock, DeArrow, RYD */}
      {match('playback codec av1 vp9 h264 4k quality sponsorblock dearrow dislike ryd tray') && (
        <section className="glass" style={{ padding: 20, borderRadius: 24, display: 'flex', flexDirection: 'column', gap: 14 }}>
          <h2 style={{ margin: 0, fontSize: 16, display: 'flex', alignItems: 'center', gap: 8 }}>
            <Shield size={16} style={{ color: '#1FD67A' }} /> Playback &amp; Enhancements
          </h2>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
            <span>Max Streaming Quality</span>
            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
              {(['2160p', '1440p', '1080p', '720p', '480p', '360p'] as const).map((q) => (
                <button key={q} className={`glass-pill ${settings.maxQuality === q ? 'active' : ''}`} onClick={() => updateSetting('maxQuality', q)}>
                  {q}
                </button>
              ))}
            </div>
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
            <span>Preferred Video Codec</span>
            <div style={{ display: 'flex', gap: 6 }}>
              {(['auto', 'av1', 'vp9', 'h264'] as const).map((c) => (
                <button key={c} className={`glass-pill ${settings.preferredCodec === c ? 'active' : ''}`} onClick={() => updateSetting('preferredCodec', c)} style={{ textTransform: 'uppercase' }}>
                  {c}
                </button>
              ))}
            </div>
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span>SponsorBlock Enabled</span>
            <button className={`glass-switch ${settings.sponsorBlockEnabled ? 'on' : ''}`} onClick={() => updateSetting('sponsorBlockEnabled', !settings.sponsorBlockEnabled)} />
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span>SponsorBlock Auto-Skip (off = prompt pill)</span>
            <button className={`glass-switch ${settings.sponsorBlockAutoSkip ? 'on' : ''}`} onClick={() => updateSetting('sponsorBlockAutoSkip', !settings.sponsorBlockAutoSkip)} />
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span>Return YouTube Dislike</span>
            <button className={`glass-switch ${settings.rydEnabled ? 'on' : ''}`} onClick={() => updateSetting('rydEnabled', !settings.rydEnabled)} />
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span>DeArrow Anti-Clickbait Titles &amp; Thumbnails</span>
            <button className={`glass-switch ${settings.deArrowEnabled ? 'on' : ''}`} onClick={() => updateSetting('deArrowEnabled', !settings.deArrowEnabled)} />
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span>Close to Windows System Tray (background audio)</span>
            <button className={`glass-switch ${settings.closeToTray ? 'on' : ''}`} onClick={() => updateSetting('closeToTray', !settings.closeToTray)} />
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span>Audio Equalizer &amp; Spatial Sound</span>
            <button className="glass-pill" onClick={() => setEqOpen(true)}>Open Equalizer</button>
          </div>
        </section>
      )}

      {/* Diagnostics & Updater */}
      {match('diagnostics sqlite ffmpeg update version') && (
        <section className="glass" style={{ padding: 20, borderRadius: 24, display: 'flex', flexDirection: 'column', gap: 12 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h2 style={{ margin: 0, fontSize: 16 }}>Diagnostics &amp; Updates</h2>
            <button
              className="glass-pill"
              onClick={async () => {
                const res = await api.checkUpdates();
                setUpdate(res);
                pushToast(res.updateAvailable ? `Update available: ${res.latestVersion}` : `Up to date (v${res.currentVersion})`);
              }}
            >
              <RefreshCw size={13} /> Check GitHub Releases
            </button>
          </div>
          {update && (
            <div className="glass-soft" style={{ padding: 12, borderRadius: 14, fontSize: 13 }}>
              Latest: <strong>{update.latestVersion}</strong> (current v{update.currentVersion}){' '}
              {update.windowsAssetUrl && (
                <a href={update.windowsAssetUrl} target="_blank" rel="noreferrer" style={{ marginLeft: 8 }}>
                  Download .exe
                </a>
              )}
            </div>
          )}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: 10, fontSize: 12.5 }}>
            <div className="glass-soft" style={{ padding: 10, borderRadius: 12 }}>
              <div style={{ color: 'var(--mt-fg-muted)' }}>SQLite Integrity</div>
              <div style={{ fontWeight: 700, color: '#1FD67A' }}>{diag?.dbIntegrity ?? '—'}</div>
            </div>
            <div className="glass-soft" style={{ padding: 10, borderRadius: 12 }}>
              <div style={{ color: 'var(--mt-fg-muted)' }}>Active Player Lane</div>
              <div style={{ fontWeight: 700 }}>{diag?.activeClientLane ?? '—'}</div>
            </div>
            <div className="glass-soft" style={{ padding: 10, borderRadius: 12 }}>
              <div style={{ color: 'var(--mt-fg-muted)' }}>FFmpeg</div>
              <div style={{ fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis' }}>{diag?.ffmpegPath || 'Fallback progressive'}</div>
            </div>
            <div className="glass-soft" style={{ padding: 10, borderRadius: 12 }}>
              <div style={{ color: 'var(--mt-fg-muted)' }}>Backend RAM</div>
              <div style={{ fontWeight: 700 }} className="tabular">{diag ? `${diag.processMemoryMb} MB` : '—'}</div>
            </div>
          </div>
        </section>
      )}
    </div>
  );
};
