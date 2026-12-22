import React from 'react';
import { RotateCcw, Sparkles, X } from 'lucide-react';
import { EQ_LABELS, EQ_PRESETS } from '../../audio/audioPipeline';
import { useApp } from '../../state/appStore';
import type { SpatialMode } from '../../types';

export const EqualizerModal: React.FC = () => {
  const { eqOpen, setEqOpen, settings, updateSetting } = useApp();
  if (!eqOpen) return null;

  const spatialModes: { id: SpatialMode; label: string }[] = [
    { id: 'off', label: 'Off' },
    { id: 'light', label: 'Light' },
    { id: 'strong', label: 'Strong' },
    { id: 'cinema', label: 'Cinema' },
    { id: 'wide', label: 'Wide' },
  ];

  const handleBand = (idx: number, val: number) => {
    const next = [...settings.eqBands];
    next[idx] = val;
    updateSetting('eqBands', next);
    updateSetting('eqPreset', 'Custom');
  };

  return (
    <div className="modal-backdrop" onClick={() => setEqOpen(false)}>
      <div className="modal-card glass" onClick={(e) => e.stopPropagation()} style={{ maxWidth: 680 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <Sparkles size={18} style={{ color: 'var(--mt-accent)' }} />
            <h2 style={{ margin: 0, fontSize: 18 }}>Equalizer & Spatial Audio</h2>
          </div>
          <div style={{ display: 'flex', gap: 6 }}>
            <button
              className="glass-pill"
              style={{ padding: '5px 10px', fontSize: 12 }}
              onClick={() => {
                updateSetting('eqPreset', 'Flat');
                updateSetting('eqBands', [...EQ_PRESETS.Flat]);
                updateSetting('eqBalance', 0);
              }}
            >
              <RotateCcw size={12} /> Reset
            </button>
            <button className="icon-btn" onClick={() => setEqOpen(false)} aria-label="Close">
              <X size={18} />
            </button>
          </div>
        </div>

        {/* 13 Exact Android Presets */}
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, marginBottom: 18 }}>
          {Object.keys(EQ_PRESETS).map((name) => (
            <button
              key={name}
              className={`glass-pill ${settings.eqPreset === name ? 'active' : ''}`}
              style={{ padding: '5px 12px', fontSize: 12 }}
              onClick={() => {
                updateSetting('eqPreset', name);
                updateSetting('eqBands', [...EQ_PRESETS[name]]);
              }}
            >
              {name}
            </button>
          ))}
        </div>

        {/* 7 Exact Android Frequency Bands */}
        <div
          className="glass-soft"
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(7, minmax(0, 1fr))',
            gap: 10,
            padding: '18px 14px',
            borderRadius: 18,
            marginBottom: 18,
          }}
        >
          {EQ_LABELS.map((label, idx) => {
            const val = settings.eqBands[idx] ?? 0;
            return (
              <div key={label} style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 8 }}>
                <span className="tabular" style={{ fontSize: 11.5, fontWeight: 700, color: val === 0 ? 'var(--mt-fg-secondary)' : 'var(--mt-accent)' }}>
                  {val > 0 ? `+${val}` : val} dB
                </span>
                <input
                  type="range"
                  min={-12}
                  max={12}
                  step={0.5}
                  value={val}
                  onChange={(e) => handleBand(idx, parseFloat(e.target.value))}
                  style={{
                    writingMode: 'vertical-lr',
                    direction: 'rtl',
                    height: 120,
                    accentColor: 'var(--mt-accent)',
                  }}
                  aria-label={`${label} Hz`}
                />
                <span style={{ fontSize: 11.5, color: 'var(--mt-fg-secondary)' }}>{label}</span>
              </div>
            );
          })}
        </div>

        {/* Spatial Audio & Loudness Norm */}
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 12 }}>
          <div className="glass-soft" style={{ padding: 14, borderRadius: 16 }}>
            <div style={{ fontSize: 12, fontWeight: 700, marginBottom: 10, color: 'var(--mt-fg-secondary)' }}>
              SPATIAL SOUND (MIT KEMAR / WIDE)
            </div>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {spatialModes.map((m) => (
                <button
                  key={m.id}
                  className={`glass-pill ${settings.spatialMode === m.id ? 'active' : ''}`}
                  style={{ padding: '5px 11px', fontSize: 12 }}
                  onClick={() => updateSetting('spatialMode', m.id)}
                >
                  {m.label}
                </button>
              ))}
            </div>
          </div>

          <div className="glass-soft" style={{ padding: 14, borderRadius: 16, display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <span style={{ fontSize: 13, fontWeight: 600 }}>Loudness Normalization</span>
              <button
                className={`glass-switch ${settings.loudnessNormalization ? 'on' : ''}`}
                onClick={() => updateSetting('loudnessNormalization', !settings.loudnessNormalization)}
                aria-label="Toggle Loudness Normalization"
              />
            </div>
            <div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12, color: 'var(--mt-fg-secondary)', marginBottom: 4 }}>
                <span>L / R Balance</span>
                <span className="tabular">{settings.eqBalance === 0 ? 'Center' : settings.eqBalance.toFixed(2)}</span>
              </div>
              <input
                type="range"
                min={-1}
                max={1}
                step={0.05}
                value={settings.eqBalance}
                onChange={(e) => updateSetting('eqBalance', parseFloat(e.target.value))}
                style={{ width: '100%', accentColor: 'var(--mt-accent)' }}
              />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
