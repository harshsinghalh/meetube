import { useEffect } from 'react';

interface ShortcutHandlers {
  onPlayPause?: () => void;
  onSeekRelative?: (sec: number) => void;
  onVolumeRelative?: (delta: number) => void;
  onToggleMute?: () => void;
  onToggleFullscreen?: () => void;
  onToggleTheater?: () => void;
  onToggleCaptions?: () => void;
  onTogglePip?: () => void;
  onFocusSearch?: () => void;
  onShortsPrev?: () => void;
  onShortsNext?: () => void;
  isShorts?: boolean;
}

export function useKeyboardShortcuts(h: ShortcutHandlers): void {
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      const inInput =
        target &&
        (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.isContentEditable);

      if (e.key === '/' && !inInput) {
        e.preventDefault();
        h.onFocusSearch?.();
        return;
      }
      if (inInput) return;

      switch (e.key.toLowerCase()) {
        case ' ':
        case 'k':
          e.preventDefault();
          h.onPlayPause?.();
          break;
        case 'j':
          e.preventDefault();
          h.onSeekRelative?.(-10);
          break;
        case 'l':
          e.preventDefault();
          h.onSeekRelative?.(10);
          break;
        case 'arrowleft':
          e.preventDefault();
          h.onSeekRelative?.(-5);
          break;
        case 'arrowright':
          e.preventDefault();
          h.onSeekRelative?.(5);
          break;
        case 'arrowup':
          e.preventDefault();
          if (h.isShorts) h.onShortsPrev?.();
          else h.onVolumeRelative?.(0.05);
          break;
        case 'arrowdown':
          e.preventDefault();
          if (h.isShorts) h.onShortsNext?.();
          else h.onVolumeRelative?.(-0.05);
          break;
        case 'm':
          h.onToggleMute?.();
          break;
        case 'f':
          h.onToggleFullscreen?.();
          break;
        case 't':
          h.onToggleTheater?.();
          break;
        case 'c':
          h.onToggleCaptions?.();
          break;
        case 'i':
          h.onTogglePip?.();
          break;
        default:
          break;
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [h]);
}
