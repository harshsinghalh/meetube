import { useMemo, useRef } from 'react';
import { EqualizerModal } from './components/meetune/EqualizerModal';
import { MiniDock } from './components/meetune/MiniDock';
import { SignInModal } from './components/common/SignInModal';
import { ToastStack } from './components/common/ToastStack';
import { AmbientBackdrop } from './components/layout/AmbientBackdrop';
import { Sidebar } from './components/layout/Sidebar';
import { Titlebar } from './components/layout/Titlebar';
import { useKeyboardShortcuts } from './hooks/useKeyboardShortcuts';
import { ChannelPage } from './pages/ChannelPage';
import { DownloadsPage } from './pages/DownloadsPage';
import { HomePage } from './pages/HomePage';
import { MeeTunePage } from './pages/meetune/MeeTunePage';
import { NotificationsPage } from './pages/NotificationsPage';
import { PlaylistsPage } from './pages/PlaylistsPage';
import { SearchPage } from './pages/SearchPage';
import { SettingsPage } from './pages/SettingsPage';
import { ShortsPage } from './pages/ShortsPage';
import { SubscriptionsPage } from './pages/SubscriptionsPage';
import { WatchPage } from './pages/WatchPage';
import { YouPage } from './pages/YouPage';
import { useApp } from './state/appStore';

interface PlayerControlsHandle {
  togglePlay: () => void;
  seekRelative: (sec: number) => void;
  seekTo: (sec: number) => void;
  changeVolume: (delta: number) => void;
  toggleMute: () => void;
  toggleFullscreen: () => void;
  toggleCaptions: () => void;
  currentTime: () => number;
}

export default function App() {
  const { route, nowPlaying, activeVideoId, toggleTheater, openPip } = useApp();
  const searchRef = useRef<HTMLInputElement>(null);
  const playerControlsRef = useRef<PlayerControlsHandle | null>(null);
  const shortsNavRef = useRef<{ prev: () => void; next: () => void } | null>(null);

  const shortcutHandlers = useMemo(
    () => ({
      onPlayPause: () => playerControlsRef.current?.togglePlay(),
      onSeekRelative: (s: number) => playerControlsRef.current?.seekRelative(s),
      onVolumeRelative: (d: number) => playerControlsRef.current?.changeVolume(d),
      onToggleMute: () => playerControlsRef.current?.toggleMute(),
      onToggleFullscreen: () => playerControlsRef.current?.toggleFullscreen(),
      onToggleTheater: () => toggleTheater(),
      onToggleCaptions: () => playerControlsRef.current?.toggleCaptions(),
      onTogglePip: () => {
        if (activeVideoId) openPip(activeVideoId, playerControlsRef.current?.currentTime() ?? 0);
      },
      onFocusSearch: () => searchRef.current?.focus(),
      onShortsPrev: () => shortsNavRef.current?.prev(),
      onShortsNext: () => shortsNavRef.current?.next(),
      isShorts: route === 'shorts',
    }),
    [activeVideoId, openPip, route, toggleTheater],
  );

  useKeyboardShortcuts(shortcutHandlers);

  const hasDock = Boolean(nowPlaying) && route !== 'meetune' && route !== 'shorts';

  return (
    <div className="app-shell">
      <AmbientBackdrop />
      <Titlebar searchInputRef={searchRef} />
      <div className="app-body">
        <Sidebar />
        <main className={`main-viewport ${hasDock ? 'has-dock' : ''} ${route === 'shorts' ? 'shorts-mode' : ''}`}>
          {route === 'home' && <HomePage />}
          {route === 'search' && <SearchPage />}
          {route === 'watch' && (
            <WatchPage
              onRegisterPlayerControls={(ctrl) => {
                playerControlsRef.current = ctrl;
              }}
            />
          )}
          {route === 'shorts' && (
            <ShortsPage
              onRegisterNav={(fn) => {
                shortsNavRef.current = fn;
              }}
            />
          )}
          {route === 'subscriptions' && <SubscriptionsPage />}
          {route === 'channel' && <ChannelPage />}
          {route === 'playlists' && <PlaylistsPage />}
          {route === 'downloads' && <DownloadsPage />}
          {route === 'notifications' && <NotificationsPage />}
          {route === 'you' && <YouPage />}
          {route === 'settings' && <SettingsPage />}
          {route === 'meetune' && <MeeTunePage />}
        </main>
      </div>
      <MiniDock />
      <EqualizerModal />
      <SignInModal />
      <ToastStack />
    </div>
  );
}
