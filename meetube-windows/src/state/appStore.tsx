import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { api, initApiBase, tauriInvoke } from '../api/client';
import { audioPipeline } from '../audio/audioPipeline';
import {
  DEFAULT_SETTINGS,
  type AccountInfo,
  type AppMode,
  type AppSettings,
  type DownloadJob,
  type RouteName,
  type ToastMessage,
  type VideoCard,
} from '../types';
import { extractDominantColor } from '../utils/format';

interface AppContextValue {
  mode: AppMode;
  setMode: (m: AppMode) => void;
  route: RouteName;
  navigate: (r: RouteName, opts?: { videoId?: string; channelId?: string; query?: string; startSec?: number }) => void;
  activeVideoId: string | null;
  activeVideoStartSec: number;
  activeChannelId: string | null;
  searchQuery: string;
  setSearchQuery: (q: string) => void;
  sidebarCollapsed: boolean;
  toggleSidebar: () => void;
  theater: boolean;
  toggleTheater: () => void;
  // Shared MeeTune/background playback state
  nowPlaying: VideoCard | null;
  isPlaying: boolean;
  setIsPlaying: (p: boolean) => void;
  queue: VideoCard[];
  playTrack: (track: VideoCard, startSec?: number, openMusic?: boolean) => void;
  addToQueue: (track: VideoCard) => void;
  playNext: () => void;
  playPrev: () => void;
  setAmbientFromImage: (url: string) => void;
  // Settings & modals
  settings: AppSettings;
  updateSetting: <K extends keyof AppSettings>(key: K, value: AppSettings[K]) => void;
  eqOpen: boolean;
  setEqOpen: (v: boolean) => void;
  signInOpen: boolean;
  setSignInOpen: (v: boolean) => void;
  accounts: AccountInfo[];
  refreshAccounts: () => Promise<void>;
  downloads: DownloadJob[];
  refreshDownloads: () => Promise<void>;
  toasts: ToastMessage[];
  pushToast: (text: string, opts?: Omit<ToastMessage, 'id' | 'text'>) => void;
  dismissToast: (id: string) => void;
  openPip: (videoId: string, timeSec: number) => void;
}

const AppContext = createContext<AppContextValue | null>(null);

export const AppProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [mode, setModeState] = useState<AppMode>('meetube');
  const [route, setRoute] = useState<RouteName>('home');
  const [activeVideoId, setActiveVideoId] = useState<string | null>(null);
  const [activeVideoStartSec, setActiveVideoStartSec] = useState(0);
  const [activeChannelId, setActiveChannelId] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
  const [theater, setTheater] = useState(false);
  const [nowPlaying, setNowPlaying] = useState<VideoCard | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [queue, setQueue] = useState<VideoCard[]>([]);
  const [settings, setSettings] = useState<AppSettings>(DEFAULT_SETTINGS);
  const [eqOpen, setEqOpen] = useState(false);
  const [signInOpen, setSignInOpen] = useState(false);
  const [accounts, setAccounts] = useState<AccountInfo[]>([]);
  const [downloads, setDownloads] = useState<DownloadJob[]>([]);
  const [toasts, setToasts] = useState<ToastMessage[]>([]);

  const pushToast = useCallback((text: string, opts?: Omit<ToastMessage, 'id' | 'text'>) => {
    const id = `${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
    setToasts((prev) => [...prev.slice(-3), { id, text, ...opts }]);
    window.setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 4200);
  }, []);

  const dismissToast = useCallback((id: string) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const refreshAccounts = useCallback(async () => {
    try {
      setAccounts(await api.listAccounts());
    } catch {
      // Ignore transient startup error
    }
  }, []);

  const refreshDownloads = useCallback(async () => {
    try {
      setDownloads(await api.listDownloads());
    } catch {
      // Ignore
    }
  }, []);

  // Initialize backend URL, persisted settings, accounts, downloads
  useEffect(() => {
    (async () => {
      await initApiBase();
      try {
        const stored = await api.getSettings();
        if (stored && Object.keys(stored).length > 0) {
          setSettings((prev) => ({ ...prev, ...(stored as Partial<AppSettings>) }));
        }
      } catch {
        // Offline / first launch uses defaults
      }
      await refreshAccounts();
      await refreshDownloads();
    })();
  }, [refreshAccounts, refreshDownloads]);

  // Poll active downloads
  useEffect(() => {
    const hasActive = downloads.some((d) => d.status === 'queued' || d.status === 'downloading' || d.status === 'muxing');
    const timer = window.setInterval(() => {
      if (hasActive) refreshDownloads();
    }, 1000);
    return () => window.clearInterval(timer);
  }, [downloads, refreshDownloads]);

  // Apply Liquid Glass DOM attributes + Audio Pipeline settings
  useEffect(() => {
    const root = document.documentElement;
    root.dataset.theme = settings.theme;
    root.dataset.sheet = settings.sheetStyle;
    root.dataset.accent = settings.accent;
    root.dataset.youtubeMode = String(settings.youtubeMode);
    root.style.setProperty('--ambient-intensity', String(settings.ambientGlowIntensity));
    if (settings.accent === 'custom') {
      root.style.setProperty('--mt-accent', settings.customAccentHex);
      root.style.setProperty('--mt-accent-end', settings.customAccentHex);
    } else {
      root.style.removeProperty('--mt-accent');
      root.style.removeProperty('--mt-accent-end');
    }
    audioPipeline.applyBands(settings.eqBands);
    audioPipeline.applyBalance(settings.eqBalance);
    audioPipeline.applySpatial(settings.spatialMode);
    audioPipeline.applyLoudnessNorm(settings.loudnessNormalization);
  }, [settings]);

  const updateSetting = useCallback(<K extends keyof AppSettings>(key: K, value: AppSettings[K]) => {
    setSettings((prev) => ({ ...prev, [key]: value }));
    api.setSetting(key as string, value).catch(() => {});
    if (key === 'closeToTray') {
      tauriInvoke('set_close_to_tray', { enabled: Boolean(value) });
    }
  }, []);

  const setAmbientFromImage = useCallback(async (url: string) => {
    if (!url) return;
    const [r, g, b] = await extractDominantColor(url);
    const root = document.documentElement;
    root.style.setProperty('--ambient-r', String(r));
    root.style.setProperty('--ambient-g', String(g));
    root.style.setProperty('--ambient-b', String(b));
  }, []);

  const setMode = useCallback((m: AppMode) => {
    setModeState(m);
    if (m === 'meetune') {
      setRoute('meetune');
    } else if (route === 'meetune') {
      setRoute('home');
    }
  }, [route]);

  const navigate = useCallback(
    (r: RouteName, opts?: { videoId?: string; channelId?: string; query?: string; startSec?: number }) => {
      if (opts?.videoId) setActiveVideoId(opts.videoId);
      if (opts?.startSec !== undefined) setActiveVideoStartSec(opts.startSec);
      else if (opts?.videoId) setActiveVideoStartSec(0);
      if (opts?.channelId) setActiveChannelId(opts.channelId);
      if (opts?.query !== undefined) setSearchQuery(opts.query);
      if (r === 'meetune') setModeState('meetune');
      else if (r !== 'settings' && r !== 'downloads') setModeState('meetube');
      setRoute(r);
      api.saveSession('last_route', { route: r, videoId: opts?.videoId ?? activeVideoId }).catch(() => {});
    },
    [activeVideoId],
  );

  const playTrack = useCallback(
    (track: VideoCard, startSec = 0, openMusic = true) => {
      setNowPlaying(track);
      setIsPlaying(true);
      setQueue((prev) => (prev.some((t) => t.videoId === track.videoId) ? prev : [track, ...prev.slice(0, 29)]));
      setAmbientFromImage(track.thumbnailUrl);
      if (openMusic) {
        setModeState('meetune');
        setRoute('meetune');
      }
      api.addHistory({
        videoId: track.videoId,
        title: track.title,
        author: track.author,
        channelId: track.channelId,
        thumbnailUrl: track.thumbnailUrl,
        durationSec: track.durationSec,
        positionSec: startSec,
        appMode: 'meetune',
      }).catch(() => {});
    },
    [setAmbientFromImage],
  );

  const addToQueue = useCallback(
    (track: VideoCard) => {
      setQueue((prev) => {
        if (prev.some((t) => t.videoId === track.videoId)) return prev;
        return [...prev, track];
      });
      pushToast(`Added "${track.title}" to queue`, { kind: 'success' });
    },
    [pushToast],
  );

  const playNext = useCallback(() => {
    if (!queue.length) return;
    const idx = nowPlaying ? queue.findIndex((t) => t.videoId === nowPlaying.videoId) : -1;
    const next = queue[(idx + 1) % queue.length];
    if (next) playTrack(next, 0, route === 'meetune');
  }, [nowPlaying, playTrack, queue, route]);

  const playPrev = useCallback(() => {
    if (!queue.length) return;
    const idx = nowPlaying ? queue.findIndex((t) => t.videoId === nowPlaying.videoId) : 0;
    const prev = queue[(idx - 1 + queue.length) % queue.length];
    if (prev) playTrack(prev, 0, route === 'meetune');
  }, [nowPlaying, playTrack, queue, route]);

  const openPip = useCallback(
    async (videoId: string, timeSec: number) => {
      const res = await tauriInvoke('open_pip_window', { videoId, timeSec });
      if (res === null) {
        // Browser fallback: document Picture-in-Picture API
        const v = document.querySelector('video');
        if (v && document.pictureInPictureEnabled) {
          v.requestPictureInPicture().catch(() => {
            pushToast('Floating PiP opens as a native always-on-top window in the Windows app.');
          });
        } else {
          pushToast('Floating PiP opens as a native always-on-top window in the Windows app.');
        }
      }
    },
    [pushToast],
  );

  return (
    <AppContext.Provider
      value={{
        mode,
        setMode,
        route,
        navigate,
        activeVideoId,
        activeVideoStartSec,
        activeChannelId,
        searchQuery,
        setSearchQuery,
        sidebarCollapsed,
        toggleSidebar: () => setSidebarCollapsed((s) => !s),
        theater,
        toggleTheater: () => setTheater((t) => !t),
        nowPlaying,
        isPlaying,
        setIsPlaying,
        queue,
        playTrack,
        addToQueue,
        playNext,
        playPrev,
        setAmbientFromImage,
        settings,
        updateSetting,
        eqOpen,
        setEqOpen,
        signInOpen,
        setSignInOpen,
        accounts,
        refreshAccounts,
        downloads,
        refreshDownloads,
        toasts,
        pushToast,
        dismissToast,
        openPip,
      }}
    >
      {children}
    </AppContext.Provider>
  );
};

export function useApp(): AppContextValue {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp must be used inside AppProvider');
  return ctx;
}
