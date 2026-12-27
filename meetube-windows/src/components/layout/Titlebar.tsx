import { Hable } from './Hable';
import React, { useEffect, useRef, useState } from 'react';
import {
  Bell,
  Menu,
  Mic,
  Minus,
  Music2,
  Play,
  Search,
  SlidersHorizontal,
  Square,
  User,
  X,
} from 'lucide-react';
import { api, isTauriEnv } from '../../api/client';
import { useApp } from '../../state/appStore';

interface TitlebarProps {
  searchInputRef: React.RefObject<HTMLInputElement>;
}

export const Titlebar: React.FC<TitlebarProps> = ({ searchInputRef }) => {
  const {
    mode,
    setMode,
    navigate,
    searchQuery,
    setSearchQuery,
    toggleSidebar,
    setEqOpen,
    setSignInOpen,
    accounts,
    pushToast,
  } = useApp();

  const [suggestions, setSuggestions] = useState<string[]>([]);
  const [focused, setFocused] = useState(false);
  const [listening, setListening] = useState(false);
  const wrapRef = useRef<HTMLDivElement | null>(null);
  const activeAccount = accounts.find((a) => a.isActive);

  useEffect(() => {
    const q = searchQuery.trim();
    if (!focused || q.length < 2) {
      setSuggestions([]);
      return;
    }
    const timer = window.setTimeout(() => {
      api.suggestions(q).then(setSuggestions).catch(() => setSuggestions([]));
    }, 180);
    return () => window.clearTimeout(timer);
  }, [searchQuery, focused]);

  useEffect(() => {
    const onClick = (e: MouseEvent) => {
      if (wrapRef.current && !wrapRef.current.contains(e.target as Node)) {
        setFocused(false);
      }
    };
    window.addEventListener('mousedown', onClick);
    return () => window.removeEventListener('mousedown', onClick);
  }, []);

  const submitSearch = (q: string) => {
    const trimmed = q.trim();
    if (!trimmed) return;
    setSearchQuery(trimmed);
    setFocused(false);
    setSuggestions([]);
    navigate('search', { query: trimmed });
  };

  const handleVoiceSearch = () => {
    const SR =
      (window as unknown as { SpeechRecognition?: new () => SpeechRecognitionLike; webkitSpeechRecognition?: new () => SpeechRecognitionLike }).SpeechRecognition ||
      (window as unknown as { webkitSpeechRecognition?: new () => SpeechRecognitionLike }).webkitSpeechRecognition;
    if (!SR) {
      pushToast('Voice search unavailable in this WebView runtime.');
      return;
    }
    try {
      const rec = new SR();
      rec.lang = 'en-US';
      rec.interimResults = false;
      setListening(true);
      rec.onresult = (ev) => {
        const transcript = ev.results?.[0]?.[0]?.transcript;
        if (transcript) submitSearch(transcript);
        setListening(false);
      };
      rec.onerror = () => setListening(false);
      rec.onend = () => setListening(false);
      rec.start();
    } catch {
      setListening(false);
    }
  };

  const handleWinControl = async (action: 'min' | 'max' | 'close') => {
    if (!isTauriEnv()) return;
    try {
      const { getCurrentWindow } = await import('@tauri-apps/api/window');
      const win = getCurrentWindow();
      if (action === 'min') await win.minimize();
      else if (action === 'max') await win.toggleMaximize();
      else await win.close();
    } catch {
      // Ignore in non-tauri test environment
    }
  };

  return (
    <header className="titlebar" data-tauri-drag-region>
      <div className="titlebar-left" data-tauri-drag-region>
        <button className="icon-btn" onClick={toggleSidebar} title="Toggle Sidebar" aria-label="Toggle Sidebar">
          <Menu size={18} />
        </button>
        <button className="brand-mark" onClick={() => navigate('home')} title="MeeTube Home">
          <span className="brand-badge">
            <Play size={14} fill="currentColor" strokeWidth={2.5} />
          </span>
          <span className="brand-text">MeeTube</span>
        </button>
        <div className="mode-switch" role="tablist" aria-label="App Mode">
          <button
            className={`mode-switch-btn ${mode === 'meetube' ? 'active' : ''}`}
            onClick={() => setMode('meetube')}
            role="tab"
            aria-selected={mode === 'meetube'}
          >
            <Play size={12} fill="currentColor" />
            <span>MeeTube</span>
          </button>
          <button
            className={`mode-switch-btn ${mode === 'meetune' ? 'active' : ''}`}
            onClick={() => setMode('meetune')}
            role="tab"
            aria-selected={mode === 'meetune'}
          >
            <Music2 size={12} />
            <span>MeeTune</span>
          </button>
        </div>
      </div>

      <div className="search-wrap" ref={wrapRef}>
        <form
          className="search-box"
          onSubmit={(e) => {
            e.preventDefault();
            submitSearch(searchQuery);
          }}
        >
          <Search size={15} style={{ opacity: 0.6, flexShrink: 0 }} />
          <input
            ref={searchInputRef}
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            onFocus={() => setFocused(true)}
            placeholder={mode === 'meetune' ? 'Search songs, artists, lyrics…  ( / )' : 'Search YouTube ad-free…  ( / )'}
            aria-label="Search"
          />
          {searchQuery && (
            <button type="button" className="icon-btn" style={{ width: 26, height: 26 }} onClick={() => setSearchQuery('')} aria-label="Clear search">
              <X size={14} />
            </button>
          )}
          <button
            type="button"
            className={`icon-btn ${listening ? 'listening' : ''}`}
            style={{ width: 28, height: 28 }}
            onClick={handleVoiceSearch}
            title="Voice Search (SiriGlow)"
            aria-label="Voice Search"
          >
            <Mic size={14} />
          </button>
        </form>
        {focused && suggestions.length > 0 && (
          <div className="search-suggestions glass">
            {suggestions.map((s) => (
              <button key={s} className="suggestion-item" onClick={() => submitSearch(s)}>
                <Search size={13} style={{ opacity: 0.55 }} />
                <span>{s}</span>
              </button>
            ))}
          </div>
        )}
      </div>

      <div className="titlebar-right">
        <Hable />
        <button className="icon-btn" onClick={() => setEqOpen(true)} title="Equalizer & Spatial Audio" aria-label="Equalizer">
          <SlidersHorizontal size={17} />
        </button>
        <button className="icon-btn" onClick={() => navigate('notifications')} title="Notifications" aria-label="Notifications">
          <Bell size={17} />
        </button>
        <button
          className="glass-pill"
          style={{ padding: '5px 11px 5px 6px' }}
          onClick={() => setSignInOpen(true)}
          title="Account"
        >
          <span className="avatar" style={{ width: 24, height: 24, fontSize: 11 }}>
            {activeAccount?.displayName?.[0]?.toUpperCase() || <User size={12} />}
          </span>
          <span className="account-label" style={{ fontSize: 12.5 }}>{activeAccount?.isGuest === false ? activeAccount.displayName : 'Guest'}</span>
        </button>
        <div className="win-controls">
          <button className="win-btn" onClick={() => handleWinControl('min')} title="Minimize" aria-label="Minimize">
            <Minus size={14} />
          </button>
          <button className="win-btn" onClick={() => handleWinControl('max')} title="Maximize / Snap" aria-label="Maximize">
            <Square size={11} />
          </button>
          <button className="win-btn close" onClick={() => handleWinControl('close')} title="Close to Tray" aria-label="Close">
            <X size={14} />
          </button>
        </div>
      </div>
    </header>
  );
};

interface SpeechRecognitionLike {
  lang: string;
  interimResults: boolean;
  onresult: ((ev: { results?: ArrayLike<ArrayLike<{ transcript?: string }>> }) => void) | null;
  onerror: (() => void) | null;
  onend: (() => void) | null;
  start: () => void;
}
