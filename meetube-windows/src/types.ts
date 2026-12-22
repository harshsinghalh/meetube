export type AppMode = 'meetube' | 'meetune';
export type RouteName =
  | 'home'
  | 'search'
  | 'watch'
  | 'shorts'
  | 'subscriptions'
  | 'channel'
  | 'playlists'
  | 'downloads'
  | 'notifications'
  | 'you'
  | 'settings'
  | 'meetune';

export type ThemeMode = 'dark' | 'light';
export type SheetStyle = 'glass' | 'amoled' | 'mist';
export type AccentName =
  | 'ember'
  | 'sakura'
  | 'sunset'
  | 'honey'
  | 'jade'
  | 'ocean'
  | 'amethyst'
  | 'pearl'
  | 'custom';
export type HomeEffect = 'none' | 'snow' | 'sakura' | 'stars';
export type SpatialMode = 'off' | 'light' | 'strong' | 'cinema' | 'wide';
export type PlayerSkin = 'meetune' | 'glacier' | 'glastic';

export interface VideoCard {
  videoId: string;
  title: string;
  author: string;
  channelId: string;
  channelAvatar?: string | null;
  thumbnailUrl: string;
  durationText: string;
  durationSec: number;
  viewCountText: string;
  publishedText: string;
  isLive: boolean;
  isShort: boolean;
  isMusic: boolean;
  qualityBadge?: string | null;
  descriptionSnippet?: string | null;
}

export interface Chapter {
  title: string;
  startSec: number;
  thumbnailUrl?: string | null;
}

export interface HeatmapPoint {
  startSec: number;
  durationSec: number;
  intensity: number;
}

export interface CaptionTrack {
  langCode: string;
  name: string;
  baseUrl: string;
  isAuto: boolean;
}

export interface TranscriptCue {
  startSec: number;
  endSec: number;
  text: string;
}

export interface StreamFormat {
  itag: number;
  url: string;
  mimeType: string;
  codecs: string;
  qualityLabel: string;
  width?: number | null;
  height?: number | null;
  fps?: number | null;
  bitrate: number;
  contentLength?: number | null;
  isVideo: boolean;
  isAudio: boolean;
  isProgressive: boolean;
  isHdr: boolean;
  audioQuality?: string | null;
}

export interface PlaybackStreams {
  videoId: string;
  clientUsed: string;
  title: string;
  author: string;
  channelId: string;
  thumbnailUrl: string;
  durationSec: number;
  isLive: boolean;
  viewCount: number;
  hlsManifestUrl?: string | null;
  formats: StreamFormat[];
  captions: CaptionTrack[];
  bestVideoItag?: number | null;
  bestAudioItag?: number | null;
  bestProgressiveItag?: number | null;
  expiresAt: number;
  localDownloadId?: string | null;
}

export interface SponsorSegment {
  uuid: string;
  category: string;
  startSec: number;
  endSec: number;
  actionType: string;
  videoDuration: number;
}

export interface RydStats {
  videoId: string;
  likes: number;
  dislikes: number;
  rating: number;
  viewCount: number;
}

export interface DeArrowInfo {
  videoId: string;
  title?: string | null;
  thumbnailTimestamp?: number | null;
  thumbnailUrl?: string | null;
}

export interface CommentItem {
  id: string;
  author: string;
  avatarUrl?: string | null;
  text: string;
  publishedText: string;
  likeCountText: string;
  replyCount: number;
  isCreator: boolean;
  timestampSec?: number | null;
}

export interface VideoDetails {
  videoId: string;
  title: string;
  description: string;
  author: string;
  channelId: string;
  channelAvatar?: string | null;
  subscriberText: string;
  thumbnailUrl: string;
  durationSec: number;
  viewCountText: string;
  likeCountText: string;
  publishedText: string;
  isLive: boolean;
  isMusic: boolean;
  chapters: Chapter[];
  heatmap: HeatmapPoint[];
  related: VideoCard[];
  comments: CommentItem[];
  captions: CaptionTrack[];
  sponsorSegments: SponsorSegment[];
  ryd?: RydStats | null;
  dearrow?: DeArrowInfo | null;
}

export interface LyricsWord {
  startMs: number;
  endMs: number;
  text: string;
}

export interface LyricsLine {
  startMs: number;
  endMs: number;
  text: string;
  words: LyricsWord[];
}

export interface LyricsData {
  videoId?: string | null;
  title: string;
  artist: string;
  source: string;
  isSynced: boolean;
  plainLyrics?: string | null;
  lines: LyricsLine[];
}

export interface ChannelInfo {
  channelId: string;
  title: string;
  handle: string;
  description: string;
  subscriberText: string;
  videoCountText: string;
  avatarUrl?: string | null;
  bannerUrl?: string | null;
  videos: VideoCard[];
  shorts: VideoCard[];
  playlists: VideoCard[];
}

export interface HistoryItem {
  videoId: string;
  title: string;
  author: string;
  channelId: string;
  thumbnailUrl: string;
  durationSec: number;
  positionSec: number;
  appMode: string;
  watchedAt: number;
}

export interface PlaylistRecord {
  id: string;
  title: string;
  description: string;
  isSystem: boolean;
  source: string;
  itemCount: number;
  thumbnailUrl?: string | null;
  updatedAt: number;
}

export interface PlaylistItem {
  playlistId: string;
  videoId: string;
  position: number;
  title: string;
  author: string;
  thumbnailUrl: string;
  durationSec: number;
  addedAt: number;
}

export interface SubscriptionRecord {
  channelId: string;
  title: string;
  handle: string;
  avatarUrl?: string | null;
  bannerUrl?: string | null;
  subscriberText: string;
  autoDownload: boolean;
  subscribedAt: number;
}

export interface DownloadJob {
  id: string;
  videoId: string;
  title: string;
  author: string;
  thumbnailUrl: string;
  kind: 'video' | 'audio' | string;
  qualityLabel: string;
  codec: string;
  container: string;
  filePath: string;
  bytesDownloaded: number;
  bytesTotal: number;
  status: string;
  progress: number;
  errorMessage?: string | null;
  createdAt: number;
  updatedAt: number;
}

export interface NotificationItem {
  id: string;
  kind: string;
  title: string;
  body: string;
  videoId?: string | null;
  channelId?: string | null;
  thumbnailUrl?: string | null;
  isRead: boolean;
  createdAt: number;
}

export interface AccountInfo {
  id: string;
  displayName: string;
  email?: string | null;
  avatarUrl?: string | null;
  isGuest: boolean;
  isActive: boolean;
}

export interface DeviceAuthResponse {
  userCode: string;
  verificationUrl: string;
  deviceCode: string;
  interval: number;
  expiresIn: number;
}

export interface UpdateInfo {
  currentVersion: string;
  latestVersion: string;
  updateAvailable: boolean;
  releaseUrl: string;
  notes: string;
  windowsAssetUrl?: string | null;
}

export interface DiagnosticsInfo {
  version: string;
  platform: string;
  dbPath: string;
  dbIntegrity: string;
  ffmpegPath?: string | null;
  visitorDataPresent: boolean;
  activeClientLane: string;
  processMemoryMb: number;
  cpuUsagePct: number;
  historyCount: number;
  playlistCount: number;
  subscriptionCount: number;
  downloadCount: number;
}

export interface ToastMessage {
  id: string;
  text: string;
  actionLabel?: string;
  onAction?: () => void;
  kind?: 'info' | 'success' | 'warning' | 'error';
}

export interface AppSettings {
  theme: ThemeMode;
  sheetStyle: SheetStyle;
  accent: AccentName;
  customAccentHex: string;
  youtubeMode: boolean;
  homeEffect: HomeEffect;
  ambientGlowIntensity: number;
  closeToTray: boolean;
  preferredCodec: 'auto' | 'av1' | 'vp9' | 'h264';
  maxQuality: '2160p' | '1440p' | '1080p' | '720p' | '480p' | '360p';
  sponsorBlockEnabled: boolean;
  sponsorBlockAutoSkip: boolean;
  deArrowEnabled: boolean;
  rydEnabled: boolean;
  dualCaptionsLang: string;
  playerSkin: PlayerSkin;
  spatialMode: SpatialMode;
  loudnessNormalization: boolean;
  crossfadeSec: number;
  eqPreset: string;
  eqBands: number[];
  eqBalance: number;
  audioOnlyInMusic: boolean;
  downloadDir: string;
  geminiApiKey: string;
}

export const DEFAULT_SETTINGS: AppSettings = {
  theme: 'dark',
  sheetStyle: 'glass',
  accent: 'ember',
  customAccentHex: '#00C2B8',
  youtubeMode: false,
  homeEffect: 'stars',
  ambientGlowIntensity: 0.72,
  closeToTray: true,
  preferredCodec: 'auto',
  maxQuality: '2160p',
  sponsorBlockEnabled: true,
  sponsorBlockAutoSkip: true,
  deArrowEnabled: true,
  rydEnabled: true,
  dualCaptionsLang: 'none',
  playerSkin: 'meetune',
  spatialMode: 'wide',
  loudnessNormalization: true,
  crossfadeSec: 4,
  eqPreset: 'Flat',
  eqBands: [0, 0, 0, 0, 0, 0, 0],
  eqBalance: 0,
  audioOnlyInMusic: true,
  downloadDir: '',
  geminiApiKey: '',
};
