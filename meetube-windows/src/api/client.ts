import type {
  AccountInfo,
  ChannelInfo,
  DeArrowInfo,
  DeviceAuthResponse,
  DiagnosticsInfo,
  DownloadJob,
  HistoryItem,
  LyricsData,
  NotificationItem,
  PlaybackStreams,
  PlaylistItem,
  PlaylistRecord,
  RydStats,
  SponsorSegment,
  SubscriptionRecord,
  TranscriptCue,
  UpdateInfo,
  VideoCard,
  VideoDetails,
} from '../types';

declare global {
  interface Window {
    __TAURI_INTERNALS__?: {
      invoke: <T = unknown>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
    };
    __MEETUBE_API_BASE__?: string;
  }
}

export const isTauriEnv = (): boolean => typeof window !== 'undefined' && Boolean(window.__TAURI_INTERNALS__);

let resolvedBaseUrl = '';

export async function initApiBase(): Promise<string> {
  if (resolvedBaseUrl) return resolvedBaseUrl;
  if (typeof window !== 'undefined' && window.__MEETUBE_API_BASE__) {
    resolvedBaseUrl = window.__MEETUBE_API_BASE__;
    return resolvedBaseUrl;
  }
  if (isTauriEnv()) {
    try {
      const base = await window.__TAURI_INTERNALS__!.invoke<string>('get_backend_base_url');
      if (base) {
        resolvedBaseUrl = base;
        return resolvedBaseUrl;
      }
    } catch {
      // Fallback below
    }
  }
  // Check query param ?api=... for Playwright / headless harness
  if (typeof window !== 'undefined') {
    const params = new URLSearchParams(window.location.search);
    const paramApi = params.get('api');
    if (paramApi) {
      resolvedBaseUrl = paramApi.replace(/\/$/, '');
      return resolvedBaseUrl;
    }
  }
  resolvedBaseUrl = 'http://127.0.0.1:17890';
  return resolvedBaseUrl;
}

export function getApiBase(): string {
  return resolvedBaseUrl || 'http://127.0.0.1:17890';
}

export function getStreamUrl(
  videoId: string,
  opts?: { music?: boolean; itag?: number; maxHeight?: number; codec?: string; kind?: 'video' | 'audio' },
): string {
  const qs = new URLSearchParams();
  if (opts?.music) qs.set('music', 'true');
  if (opts?.itag) qs.set('itag', String(opts.itag));
  if (opts?.maxHeight) qs.set('maxHeight', String(opts.maxHeight));
  if (opts?.codec) qs.set('codec', opts.codec);
  if (opts?.kind) qs.set('kind', opts.kind);
  const query = qs.toString();
  return `${getApiBase()}/stream/${encodeURIComponent(videoId)}${query ? `?${query}` : ''}`;
}

export function getLocalDownloadUrl(downloadId: string): string {
  return `${getApiBase()}/local/${encodeURIComponent(downloadId)}`;
}

async function req<T>(path: string, init?: RequestInit): Promise<T> {
  const base = await initApiBase();
  const res = await fetch(`${base}${path}`, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
  });
  if (!res.ok) {
    const text = await res.text().catch(() => '');
    throw new Error(`API ${path} failed (${res.status}): ${text}`);
  }
  return (await res.json()) as T;
}

export const api = {
  health: () => req<{ status: string; version: string; dbIntegrity: string }>('/api/health'),
  diagnostics: () => req<DiagnosticsInfo>('/api/diagnostics'),
  feed: (topic = 'All') => req<VideoCard[]>(`/api/feed?topic=${encodeURIComponent(topic)}`),
  shorts: () => req<VideoCard[]>('/api/shorts'),
  music: (section = 'home') => req<VideoCard[]>(`/api/music?section=${encodeURIComponent(section)}`),
  search: (q: string, filter = 'all') =>
    req<VideoCard[]>(`/api/search?q=${encodeURIComponent(q)}&filter=${encodeURIComponent(filter)}`),
  suggestions: (q: string) => req<string[]>(`/api/suggestions?q=${encodeURIComponent(q)}`),
  videoDetails: (videoId: string) => req<VideoDetails>(`/api/video/${encodeURIComponent(videoId)}`),
  streams: (videoId: string, opts?: { music?: boolean; maxHeight?: number; codec?: string; refresh?: boolean }) => {
    const qs = new URLSearchParams();
    if (opts?.music) qs.set('music', 'true');
    if (opts?.maxHeight) qs.set('maxHeight', String(opts.maxHeight));
    if (opts?.codec) qs.set('codec', opts.codec);
    if (opts?.refresh) qs.set('refresh', 'true');
    return req<PlaybackStreams>(`/api/streams/${encodeURIComponent(videoId)}?${qs.toString()}`);
  },
  transcript: (url: string) => req<TranscriptCue[]>(`/api/transcript?url=${encodeURIComponent(url)}`),
  sponsorBlock: (videoId: string) => req<SponsorSegment[]>(`/api/sponsorblock/${encodeURIComponent(videoId)}`),
  ryd: (videoId: string) => req<RydStats | null>(`/api/ryd/${encodeURIComponent(videoId)}`),
  dearrow: (videoId: string) => req<DeArrowInfo | null>(`/api/dearrow/${encodeURIComponent(videoId)}`),
  lyrics: (title: string, artist: string, duration = 0, videoId?: string) => {
    const qs = new URLSearchParams({ title, artist, duration: String(Math.round(duration)) });
    if (videoId) qs.set('videoId', videoId);
    return req<LyricsData | null>(`/api/lyrics?${qs.toString()}`);
  },
  channel: (channelId: string) => req<ChannelInfo>(`/api/channel/${encodeURIComponent(channelId)}`),
  listHistory: (limit = 200, offset = 0, mode?: string) => {
    const qs = new URLSearchParams({ limit: String(limit), offset: String(offset) });
    if (mode) qs.set('mode', mode);
    return req<HistoryItem[]>(`/api/history?${qs.toString()}`);
  },
  addHistory: (item: Omit<HistoryItem, 'watchedAt'> & { watchedAt?: number }) =>
    req<{ ok: boolean }>('/api/history', {
      method: 'POST',
      body: JSON.stringify({ ...item, watchedAt: item.watchedAt ?? Math.floor(Date.now() / 1000) }),
    }),
  removeHistory: (videoId: string) => req<{ ok: boolean }>(`/api/history/${encodeURIComponent(videoId)}`, { method: 'DELETE' }),
  clearHistory: () => req<{ ok: boolean }>('/api/history', { method: 'DELETE' }),
  listPlaylists: () => req<PlaylistRecord[]>('/api/playlists'),
  createPlaylist: (title: string, description = '') =>
    req<PlaylistRecord>('/api/playlists', { method: 'POST', body: JSON.stringify({ title, description }) }),
  playlistItems: (id: string) => req<PlaylistItem[]>(`/api/playlists/${encodeURIComponent(id)}/items`),
  addToPlaylist: (id: string, item: Omit<PlaylistItem, 'playlistId' | 'position' | 'addedAt'>) =>
    req<{ ok: boolean }>(`/api/playlists/${encodeURIComponent(id)}/items`, {
      method: 'POST',
      body: JSON.stringify({ ...item, playlistId: id, position: 0, addedAt: Math.floor(Date.now() / 1000) }),
    }),
  removeFromPlaylist: (id: string, videoId: string) =>
    req<{ ok: boolean }>(`/api/playlists/${encodeURIComponent(id)}/items/${encodeURIComponent(videoId)}`, {
      method: 'DELETE',
    }),
  listSubscriptions: () => req<SubscriptionRecord[]>('/api/subscriptions'),
  addSubscription: (sub: Omit<SubscriptionRecord, 'subscribedAt'>) =>
    req<{ ok: boolean }>('/api/subscriptions', {
      method: 'POST',
      body: JSON.stringify({ ...sub, subscribedAt: Math.floor(Date.now() / 1000) }),
    }),
  removeSubscription: (channelId: string) =>
    req<{ ok: boolean }>(`/api/subscriptions/${encodeURIComponent(channelId)}`, { method: 'DELETE' }),
  listDownloads: () => req<DownloadJob[]>('/api/downloads'),
  enqueueDownload: (payload: {
    videoId: string;
    title: string;
    author: string;
    thumbnailUrl: string;
    kind: 'video' | 'audio';
    quality: string;
    container: string;
    includeSubtitles?: boolean;
    outputDir?: string;
  }) => req<DownloadJob>('/api/downloads', { method: 'POST', body: JSON.stringify(payload) }),
  cancelDownload: (id: string) => req<{ ok: boolean }>(`/api/downloads/${encodeURIComponent(id)}/cancel`, { method: 'POST' }),
  deleteDownload: (id: string) => req<{ ok: boolean }>(`/api/downloads/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  getSettings: () => req<Record<string, unknown>>('/api/settings'),
  setSetting: (key: string, value: unknown) =>
    req<{ ok: boolean }>('/api/settings', { method: 'POST', body: JSON.stringify({ key, value }) }),
  listNotifications: () => req<NotificationItem[]>('/api/notifications'),
  listAccounts: () => req<AccountInfo[]>('/api/accounts'),
  startDeviceAuth: () => req<DeviceAuthResponse>('/api/auth/device/start', { method: 'POST' }),
  pollDeviceAuth: (deviceCode: string) =>
    req<{ authorized: boolean }>('/api/auth/device/poll', {
      method: 'POST',
      body: JSON.stringify({ device_code: deviceCode }),
    }),
  signOut: () => req<{ ok: boolean }>('/api/auth/signout', { method: 'POST' }),
  checkUpdates: () => req<UpdateInfo>('/api/updates/check'),
  seedStress: (historyCount: number, playlistItems: number, subscriptionsCount: number) =>
    req<{ ok: boolean; history: number; playlists: number; subscriptions: number; downloads: number }>('/api/stress/seed', {
      method: 'POST',
      body: JSON.stringify({ historyCount, playlistItems, subscriptionsCount }),
    }),
  saveSession: (key: string, value: unknown) =>
    req<{ ok: boolean }>('/api/session', { method: 'POST', body: JSON.stringify({ key, value }) }),
  loadSession: <T = unknown>(key: string) => req<T | null>(`/api/session?key=${encodeURIComponent(key)}`),
};

export async function tauriInvoke<T = unknown>(cmd: string, args?: Record<string, unknown>): Promise<T | null> {
  if (!isTauriEnv()) return null;
  try {
    return await window.__TAURI_INTERNALS__!.invoke<T>(cmd, args);
  } catch {
    return null;
  }
}
