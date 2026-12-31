import React, { useState, useEffect, useRef } from 'react';
import { flushSync } from 'react-dom';
import { Capacitor, registerPlugin } from '@capacitor/core';
import { Clipboard } from '@capacitor/clipboard';
import {
  AlertTriangle,
  ArrowLeft,
  ArrowRight,
  Ban,
  BookOpen,
  Check,
  ChevronLeft,
  ChevronRight,
  ClipboardPaste,
  Copy,
  Download,
  ExternalLink,
  Eye,
  EyeOff,
  Film,
  FolderOpen,
  Globe,
  Image as ImageIcon,
  LayoutGrid,
  Link2,
  ListPlus,
  ListVideo,
  Loader2,
  MoreVertical,
  Music,
  Pause,
  Pencil,
  Play,
  RefreshCw,
  RotateCcw,
  ScanSearch,
  Search,
  Share2,
  Sparkles,
  Trash2,
  UserPlus,
  X,
  ZoomIn,
} from 'lucide-react';
import type { User } from 'firebase/auth';
import {
  FIREBASE_PUBLIC_CONFIG,
  subscribeAuthState,
  signInWithGoogle,
  checkRedirectSignInResult,
  signInWithEmail,
  signUpWithEmail,
  resetPasswordWithEmail,
  resendVerificationEmail,
  reloadAuthUser,
  signOutGoogle,
  syncUserProfile,
  uploadDownloadItems,
  subscribeUserDownloads,
  saveUserPreferences,
  subscribeUserPreferences,
  deleteAllUserDownloads,
  eraseAllCloudUserData,
  sanitizeDownloadId,
  type CloudDownloadInput,
  type CloudPreferences,
} from './firebase';
import { EmojiIcon } from './components/EmojiIcon';
import { PWAInstallButton } from './components/PWAInstallButton';
import { OfflineIndicator } from './components/OfflineIndicator';
import { OnboardingScreen } from './OnboardingScreen';
import {
  AppLang,
  OPTIONS_I18N,
  ACC_LABELS,
  SZ_I18N,
  TH_LABELS,
  UI_TEXT,
  localizeFeatureLine,
  parseBilingualReleaseNotes,
} from './i18n';

const FG: [string, string[]][] = [
  [
    'arabicFonts',
    [
      'Cairo',
      'Tajawal',
      'Almarai',
      'Noto Naskh Arabic',
      'Noto Kufi Arabic',
      'Noto Sans Arabic',
      'IBM Plex Sans Arabic',
      'Amiri',
      'Amiri Quran',
      'Changa',
      'El Messiri',
      'Harmattan',
      'Lateef',
      'Markazi Text',
      'Mada',
      'Mirza',
      'Reem Kufi',
      'Scheherazade New',
      'Aref Ruqaa',
      'Rakkas',
      'Lalezar',
      'Katibeh',
      'Jomhuria',
      'Readex Pro',
      'Baloo Bhaijaan 2',
      'Lemonada',
      'Kufam',
      'Alexandria',
      'Zain',
      'Vazirmatn',
      'Noto Nastaliq Urdu',
      'Rubik',
      'Marhey',
      'Vibes',
      'Gulzar',
      'Playpen Sans Arabic',
    ],
  ],
  [
    'latinFonts',
    [
      'Inter',
      'Roboto',
      'Open Sans',
      'Lato',
      'Poppins',
      'Montserrat',
      'Nunito',
      'Source Sans 3',
      'Ubuntu',
      'Raleway',
      'Fira Sans',
      'Quicksand',
      'Work Sans',
      'DM Sans',
      'Noto Sans',
      'Comfortaa',
      'Merriweather',
      'Playfair Display',
      'Lora',
      'Noto Serif',
      'Oswald',
      'Caveat',
      'Pacifico',
    ],
  ],
];

const ONE = new Set([
  'Rakkas',
  'Lalezar',
  'Katibeh',
  'Jomhuria',
  'Vibes',
  'Gulzar',
  'Amiri Quran',
  'Pacifico',
]);

const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 6);

const inferPlatformLabel = (rawUrl: string): string => {
  const lower = rawUrl.toLowerCase();
  if (lower.includes('tiktok.com')) return 'TikTok';
  if (lower.includes('instagram.com') || lower.includes('instagr.am')) return 'Instagram';
  if (lower.includes('twitter.com') || lower.includes('x.com')) return 'X';
  if (lower.includes('youtube.com') || lower.includes('youtu.be')) return 'YouTube';
  if (lower.includes('facebook.com') || lower.includes('fb.watch') || lower.includes('fb.com') || lower.includes('fb.me')) return 'Facebook';
  if (lower.includes('threads.net') || lower.includes('threads.com')) return 'Threads';
  if (lower.includes('reddit.com') || lower.includes('redd.it')) return 'Reddit';
  if (lower.includes('pinterest.') || lower.includes('pin.it')) return 'Pinterest';
  if (lower.includes('soundcloud')) return 'SoundCloud';
  if (lower.includes('vimeo.com')) return 'Vimeo';
  return 'Web';
};

type PlatformKey =
  | 'youtube'
  | 'tiktok'
  | 'instagram'
  | 'facebook'
  | 'x'
  | 'threads'
  | 'reddit'
  | 'pinterest'
  | 'soundcloud'
  | 'vimeo'
  | 'whatsapp'
  | 'web';

const resolvePlatformKey = (platform?: string, rawUrl?: string): PlatformKey => {
  const hay = `${platform || ''} ${rawUrl || ''}`.toLowerCase();
  if (hay.includes('youtube') || hay.includes('youtu.be') || hay.includes('يوتيوب')) return 'youtube';
  if (hay.includes('tiktok') || hay.includes('تيك توك')) return 'tiktok';
  if (hay.includes('instagram') || hay.includes('instagr.am') || hay.includes('إنستغرام') || hay.includes('انستجرام')) return 'instagram';
  if (hay.includes('facebook') || hay.includes('fb.watch') || hay.includes('fb.com') || hay.includes('fb.me') || hay.includes('فيسبوك')) return 'facebook';
  if (hay.includes('twitter') || hay.includes('x.com') || /\bx\b/.test((platform || '').toLowerCase()) || hay.includes('منصة x')) return 'x';
  if (hay.includes('threads')) return 'threads';
  if (hay.includes('reddit') || hay.includes('redd.it') || hay.includes('ريديت')) return 'reddit';
  if (hay.includes('pinterest') || hay.includes('pin.it')) return 'pinterest';
  if (hay.includes('soundcloud') || hay.includes('ساوند كلاود')) return 'soundcloud';
  if (hay.includes('vimeo')) return 'vimeo';
  if (hay.includes('whatsapp') || hay.includes('واتساب')) return 'whatsapp';
  return 'web';
};

const PlatformBadgeIcon: React.FC<{ platform?: string; sourceUrl?: string }> = ({
  platform,
  sourceUrl,
}) => {
  const key = resolvePlatformKey(platform, sourceUrl);
  const label =
    platform ||
    (sourceUrl ? inferPlatformLabel(sourceUrl) : key === 'web' ? 'Web' : key);

  return (
    <span
      className={`hist-plat-badge is-${key}`}
      title={label}
      aria-label={label}
    >
      {key === 'youtube' ? (
        <svg viewBox="0 0 24 24" width="11" height="11" fill="currentColor" aria-hidden="true">
          <path d="M9.5 7.5v9l7.5-4.5-7.5-4.5z" />
        </svg>
      ) : key === 'tiktok' ? (
        <svg viewBox="0 0 24 24" width="11" height="11" fill="currentColor" aria-hidden="true">
          <path d="M16.5 6.2a4.6 4.6 0 0 0 3 1.2v2.9a7.3 7.3 0 0 1-3-.7v5.2a5.5 5.5 0 1 1-4.8-5.4v3a2.6 2.6 0 1 0 1.9 2.5V3.5h2.9v2.7z" />
        </svg>
      ) : key === 'instagram' ? (
        <svg viewBox="0 0 24 24" width="11" height="11" fill="none" stroke="currentColor" strokeWidth="2.3" aria-hidden="true">
          <rect x="4" y="4" width="16" height="16" rx="4.5" />
          <circle cx="12" cy="12" r="3.4" />
          <circle cx="16.8" cy="7.2" r="0.9" fill="currentColor" stroke="none" />
        </svg>
      ) : key === 'facebook' ? (
        <svg viewBox="0 0 24 24" width="11" height="11" fill="currentColor" aria-hidden="true">
          <path d="M13.8 20v-7.1h2.4l.4-2.8h-2.8V8.3c0-.8.2-1.4 1.4-1.4h1.5V4.4c-.3 0-1.2-.1-2.2-.1-2.2 0-3.7 1.3-3.7 3.8v2H8.4v2.8h2.4V20h3z" />
        </svg>
      ) : key === 'x' ? (
        <svg viewBox="0 0 24 24" width="10.5" height="10.5" fill="currentColor" aria-hidden="true">
          <path d="M18.2 4h2.6l-5.7 6.5 6.7 9.5h-5.2l-4.1-5.6L7.6 20H5l6.1-7L4.7 4H10l3.7 5.1L18.2 4zm-.9 14.4h1.4L9.2 5.5H7.7l9.6 12.9z" />
        </svg>
      ) : key === 'threads' ? (
        <svg viewBox="0 0 24 24" width="11" height="11" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
          <path d="M16.6 12c0 2.7-1.6 4.4-4 4.4-2.1 0-3.4-1.2-3.4-2.8 0-1.7 1.4-2.7 3.6-2.7 1.2 0 2.4.2 3.4.7-.2-2.6-1.5-4.1-4.1-4.1-1.9 0-3.3.7-4.2 1.8" />
          <path d="M18.5 11.4c-.3-4.6-3.1-7.4-6.9-7.4-4.1 0-7.1 3.2-7.1 8s3 8 7.3 8c2.6 0 4.6-1 5.9-2.8" />
        </svg>
      ) : key === 'reddit' ? (
        <svg viewBox="0 0 24 24" width="11" height="11" fill="currentColor" aria-hidden="true">
          <circle cx="12" cy="13.5" r="5.5" />
          <circle cx="9.8" cy="13" r="1" fill="#FF4500" />
          <circle cx="14.2" cy="13" r="1" fill="#FF4500" />
          <path d="M12 8l1.2-3.5 3 .8" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      ) : key === 'pinterest' ? (
        <svg viewBox="0 0 24 24" width="11" height="11" fill="currentColor" aria-hidden="true">
          <path d="M12 4a8 8 0 0 0-3 15.4l.7-2.8-.6-1.8c0-1.7 1-2.9 2.1-2.9.9 0 1.3.7 1.3 1.5 0 .9-.6 2.3-.9 3.5-.3 1.1.5 1.9 1.6 1.9 1.9 0 3.3-2 3.3-4.9 0-2.5-1.8-4.3-4.4-4.3-3 0-4.8 2.2-4.8 4.6 0 .9.3 1.9.8 2.4-.1.5-.3 1.4-.4 1.6-.6-.3-1.4-1.4-1.4-3.3 0-3.3 2.4-6.4 7-6.4 3.7 0 6.5 2.6 6.5 6.1 0 3.7-2.3 6.6-5.5 6.6-1.1 0-2.1-.6-2.5-1.2l-.7 2.5A8 8 0 1 0 12 4z" />
        </svg>
      ) : key === 'soundcloud' ? (
        <svg viewBox="0 0 24 24" width="12" height="12" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
          <path d="M4 14v-3M7.5 16V9.5M11 16V7.5M14.5 16V8.5M18 16v-3.5" />
        </svg>
      ) : key === 'vimeo' ? (
        <svg viewBox="0 0 24 24" width="11" height="11" fill="currentColor" aria-hidden="true">
          <path d="M19.8 8.7c-.1 1.9-1.4 4.4-3.9 7.6-2.6 3.3-4.8 5-6.6 5-1.1 0-2-.9-2.8-2.9l-1.5-5.6c-.6-2-1.2-3-1.8-3-.1 0-.6.3-1.4.8L1 9.5c.9-.8 1.8-1.6 2.7-2.4 1.2-1 2.1-1.6 2.7-1.6 1.4-.1 2.3.8 2.6 2.8.4 2.2.6 3.5.7 4 .4 1.9.9 2.8 1.4 2.8.4 0 1-.6 1.8-1.9.8-1.3 1.2-2.2 1.3-2.9.1-1.1-.3-1.6-1.3-1.6-.5 0-.9.1-1.4.3.9-3 2.7-4.5 5.2-4.4 1.9.1 2.8 1.3 2.7 3.7z" />
        </svg>
      ) : key === 'whatsapp' ? (
        <svg viewBox="0 0 24 24" width="11" height="11" fill="none" stroke="currentColor" strokeWidth="2.3" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M20 11.5a8 8 0 0 1-11.8 7l-4.2 1.1 1.2-4A8 8 0 1 1 20 11.5z" />
        </svg>
      ) : (
        <Globe size={11} strokeWidth={2.3} aria-hidden="true" />
      )}
    </span>
  );
};

type HistoryStatus = 'completed' | 'failed' | 'cancelled' | 'paused';

interface HistoryEntry {
  id: string;
  n: string;
  enName?: string;
  a: boolean;
  isImage?: boolean;
  status?: HistoryStatus;
  errorMsg?: string;
  formatKey?: string;
  fresh?: boolean;
  sourceUrl?: string;
  platform?: string;
  sizeText?: string;
  thumb?: string;
  savedPath?: string;
  savedUri?: string;
  mimeType?: string;
  createdAtMs?: number;
  synced?: boolean;
}

interface ActiveDownloadMeta {
  title: string;
  thumbnail?: string;
  platform?: string;
  qualityLabel: string;
  sizeText?: string;
  isAudio: boolean;
  isImage?: boolean;
  filename?: string;
}

interface MediaCarouselItem {
  index: number;
  type: 'video' | 'image';
  url?: string;
  thumbnail?: string;
  userAgent?: string;
  sizeText?: string;
  sizeBytes?: number;
}

interface QueuedDownloadJob {
  id: string;
  targetUrl: string;
  isAudio: boolean;
  isImage?: boolean;
  formatKey: string;
  title: string;
  thumbnail?: string;
  platform?: string;
  qualityLabel: string;
  sizeText?: string;
  customStem?: string;
  meta?: {
    title: string;
    author: string;
    duration: string;
    thumbnail?: string;
    previewUrl?: string;
    embedUrl?: string;
    resolvedUrl?: string;
    fallbackStreamUrl?: string;
    fallbackAudioUrl?: string;
    isPhotoPost?: boolean;
    videoOptions?: ServerFormatOption[];
    audioOptions?: ServerFormatOption[];
    imageOptions?: ServerFormatOption[];
    mediaItems?: MediaCarouselItem[];
  } | null;
}

const renderFileName = (rawName: string) => {
  const idx = rawName.lastIndexOf('.');
  if (idx <= 0 || idx === rawName.length - 1) {
    return (
      <span dir="auto" style={{ unicodeBidi: 'plaintext' }}>
        {rawName}
      </span>
    );
  }
  const stem = rawName.slice(0, idx);
  const ext = rawName.slice(idx);
  return (
    <span style={{ display: 'inline-flex', alignItems: 'baseline', maxWidth: '100%', minWidth: 0 }}>
      <span
        dir="auto"
        style={{
          overflow: 'hidden',
          textOverflow: 'ellipsis',
          whiteSpace: 'nowrap',
          minWidth: 0,
        }}
      >
        {stem}
      </span>
      <span
        dir="ltr"
        style={{
          flexShrink: 0,
          opacity: 0.72,
          fontSize: '0.9em',
          fontWeight: 500,
        }}
      >
        {ext}
      </span>
    </span>
  );
};

const APP_VERSION = '1.8.4';
const APP_BUILD = 31;
const GITHUB_REPO = 'anasahmednoubi/Tanzilati-app';
const DIRECT_APK_DOWNLOAD_URL = `https://github.com/${GITHUB_REPO}/releases/latest/download/tanzelati.apk`;

const compareSemver = (a: string, b: string): number => {
  const pa = a.replace(/^v/i, '').split('.').map((n) => parseInt(n, 10) || 0);
  const pb = b.replace(/^v/i, '').split('.').map((n) => parseInt(n, 10) || 0);
  const len = Math.max(pa.length, pb.length);
  for (let i = 0; i < len; i++) {
    const na = pa[i] || 0;
    const nb = pb[i] || 0;
    if (na > nb) return 1;
    if (na < nb) return -1;
  }
  return 0;
};

interface RawManifest {
  version?: string;
  build?: number;
  date?: string;
  title?: string | { ar?: string; en?: string };
  title_ar?: string;
  title_en?: string;
  features?: Array<string | { ar?: string; en?: string }>;
  features_ar?: string[];
  features_en?: string[];
  i18n?: {
    ar?: { title?: string; features?: string[] };
    en?: { title?: string; features?: string[] };
  };
  apkUrl?: string;
  apkSizeBytes?: number;
  releaseUrl?: string;
}

interface UpdateInfo {
  version: string;
  build?: number;
  date?: string;
  titleAr: string;
  titleEn: string;
  featuresAr: string[];
  featuresEn: string[];
  apkUrl?: string;
  apkSizeBytes?: number;
  releaseUrl?: string;
  commitSha?: string;
}

interface ServerFormatOption {
  key: string;
  labelAr: string;
  labelEn: string;
  descAr: string;
  descEn: string;
  sizeText: string;
  sizeBytes?: number;
  height?: number;
  directUrl?: string;
  audioUrl?: string;
  userAgent?: string;
  isImage?: boolean;
}

interface ServerMediaInfo {
  url: string;
  title: string;
  author: string;
  duration: string;
  durationSec?: number;
  thumbnail?: string;
  platformAr: string;
  platformEn: string;
  engine: string;
  isPhotoPost?: boolean;
  videoOptions: ServerFormatOption[];
  audioOptions: ServerFormatOption[];
  imageOptions?: ServerFormatOption[];
  mediaItems?: MediaCarouselItem[];
  fallbackStreamUrl?: string;
  fallbackAudioUrl?: string;
  previewUrl?: string;
  embedUrl?: string;
  userAgent?: string;
}

interface PlaylistItem {
  id: string;
  index: number;
  url: string;
  title: string;
  author: string;
  duration: string;
  durationSec?: number;
  thumbnail: string;
  unavailable?: boolean;
}

interface PlaylistInfo {
  playlistId: string;
  url: string;
  title: string;
  author: string;
  itemCount: number;
  items: PlaylistItem[];
}

function extractYouTubePlaylistId(rawUrl: string): { listId: string; isDedicatedPlaylist: boolean } | null {
  try {
    const clean = (rawUrl || '').trim();
    const m = clean.match(/https?:\/\/[^\s]+/i);
    const parsed = new URL(m ? m[0] : clean);
    const host = parsed.hostname.toLowerCase().replace(/^www\./, '').replace(/^m\./, '');
    if (host !== 'youtube.com' && host !== 'music.youtube.com' && host !== 'youtu.be') {
      return null;
    }
    const listId = (parsed.searchParams.get('list') || '').trim();
    if (!/^[A-Za-z0-9_-]{8,128}$/.test(listId)) return null;
    const isDedicatedPlaylist = /^\/playlist\/?$/i.test(parsed.pathname);
    // Ignore ephemeral YouTube auto-mix Radio IDs (RD...) on /watch links unless explicitly /playlist
    if (!isDedicatedPlaylist && /^RD/i.test(listId)) return null;
    return { listId, isDedicatedPlaylist };
  } catch {
    return null;
  }
}

function normalizeUrlForDupCheck(rawUrl?: string): string {
  if (!rawUrl) return '';
  try {
    const clean = rawUrl.trim();
    const m = clean.match(/https?:\/\/[^\s]+/i);
    const parsed = new URL(m ? m[0] : clean);
    const host = parsed.hostname.toLowerCase().replace(/^www\./, '').replace(/^m\./, '');
    // Canonicalize all YouTube video URL forms to the video ID
    if (host === 'youtu.be') {
      const id = parsed.pathname.replace(/^\/+/, '').split('/')[0];
      if (/^[A-Za-z0-9_-]{6,20}$/.test(id)) return `yt:${id}`;
    }
    if (host === 'youtube.com' || host === 'music.youtube.com') {
      const v = parsed.searchParams.get('v');
      if (v && /^[A-Za-z0-9_-]{6,20}$/.test(v)) return `yt:${v}`;
      const pathMatch = parsed.pathname.match(/^\/(?:shorts|live|embed|v)\/([A-Za-z0-9_-]{6,20})/i);
      if (pathMatch) return `yt:${pathMatch[1]}`;
    }
    // Strip common share/tracking query params so the same post matches cleanly
    const dropKeys = [
      'si', 'feature', 'pp', 't', 'start', 'ab_channel', 'igsh', 'igshid',
      'fbclid', 'ref', 'ref_src', 'ref_url', 's', 'is_from_webapp', 'sender_device',
      'utm_source', 'utm_medium', 'utm_campaign', 'utm_term', 'utm_content',
    ];
    dropKeys.forEach((k) => parsed.searchParams.delete(k));
    const sortedParams = [...parsed.searchParams.entries()]
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([k, val]) => `${k}=${val}`)
      .join('&');
    const cleanPath = parsed.pathname.replace(/\/+$/, '') || '/';
    return `${host}${cleanPath}${sortedParams ? `?${sortedParams}` : ''}`.toLowerCase();
  } catch {
    return '';
  }
}

interface PreviousDownloadMatch {
  hasVideo: boolean;
  hasAudio: boolean;
  hasImage: boolean;
  latestEntry: HistoryEntry;
  count: number;
}

function findPreviousDownloads(
  rawUrl: string | undefined,
  historyList: HistoryEntry[]
): PreviousDownloadMatch | null {
  const targetKey = normalizeUrlForDupCheck(rawUrl);
  if (!targetKey || historyList.length === 0) return null;
  let hasVideo = false;
  let hasAudio = false;
  let hasImage = false;
  let latestEntry: HistoryEntry | null = null;
  let count = 0;
  for (const item of historyList) {
    if (item.status && item.status !== 'completed') continue;
    if (!item.sourceUrl) continue;
    if (normalizeUrlForDupCheck(item.sourceUrl) !== targetKey) continue;
    count += 1;
    if (!latestEntry) latestEntry = item;
    if (item.isImage) hasImage = true;
    else if (item.a) hasAudio = true;
    else hasVideo = true;
  }
  if (!latestEntry || count === 0) return null;
  return { hasVideo, hasAudio, hasImage, latestEntry, count };
}

interface WhatsAppStatusItem {
  id: string;
  name: string;
  uri: string;
  isVideo: boolean;
  mimeType: string;
  sizeBytes: number;
  sizeText: string;
  modifiedMs: number;
  thumbPath?: string;
  sourceApp?: string;
  webFile?: File;
}

interface BgQueueJob {
  jobId: string;
  title: string;
  filename: string;
  thumbnail?: string;
  platform?: string;
  sizeText?: string;
  isAudio: boolean;
  isImage?: boolean;
  status: 'queued' | 'downloading' | 'extracting' | 'paused';
  progress: number;
  speedMBs?: string;
  etaSec?: number;
  downloadedBytes?: number;
  totalBytes?: number;
  queuePos?: number;
  cancelling?: boolean;
  createdAtMs?: number;
}

interface TanzeelatiMediaPlugin {
  resolveMedia(options: { url: string }): Promise<ServerMediaInfo>;
  resolvePlaylist(options: { url: string; lang?: AppLang }): Promise<PlaylistInfo>;
  getPendingSharedUrl(): Promise<{ url: string; subject?: string }>;
  getPendingOpenTab(): Promise<{ tab?: string }>;
  getPendingOpenUpdate(): Promise<{ openUpdate?: boolean }>;
  showUpdateNotification(options: { version: string; build?: number; notes?: string }): Promise<{ ok: boolean }>;
  clearPendingSharedUrl(): Promise<{ ok: boolean }>;
  shareAppLink(options: {
    title?: string;
    text?: string;
    url: string;
    chooserTitle?: string;
  }): Promise<{ ok: boolean }>;
  downloadMedia(options: {
    jobId: string;
    url: string;
    videoUrl?: string;
    audioUrl?: string;
    userAgent?: string;
    qualityKey?: string;
    filename: string;
    title?: string;
    thumbnail?: string;
    platform?: string;
    mimeType: string;
    transcodeUrl?: string;
    fallbackUrl?: string;
    alreadyTranscoded?: boolean;
    isAudio: boolean;
    isImage?: boolean;
    resume?: boolean;
  }): Promise<{ ok: boolean; jobId: string; filename: string; savedPath?: string; savedUri?: string; fileSize?: number }>;
  openSavedMedia(options: {
    uri?: string;
    savedPath?: string;
    filename?: string;
    mimeType?: string;
    isAudio?: boolean;
    isImage?: boolean;
  }): Promise<{ ok: boolean; uri?: string; error?: string }>;
  shareSavedMedia(options: {
    uri?: string;
    savedPath?: string;
    filename?: string;
    mimeType?: string;
    chooserTitle?: string;
    isAudio?: boolean;
    isImage?: boolean;
  }): Promise<{ ok: boolean; uri?: string; error?: string }>;
  pauseDownload(options: { jobId: string }): Promise<{ ok: boolean }>;
  cancelDownload(options: { jobId: string }): Promise<{ ok: boolean }>;
  checkWhatsAppAccess(): Promise<{ hasAccess: boolean; mode: 'saf' | 'legacy' | 'none' }>;
  clearWhatsAppAccess(): Promise<{ ok: boolean }>;
  requestWhatsAppFolderAccess(options?: { appType?: 'whatsapp' | 'business' }): Promise<{
    granted?: boolean;
    hasAccess: boolean;
    items: WhatsAppStatusItem[];
  }>;
  listWhatsAppStatuses(): Promise<{ hasAccess: boolean; items: WhatsAppStatusItem[] }>;
  prepareWhatsAppPreview(options: { uri: string; name?: string }): Promise<{ previewPath: string }>;
  saveWhatsAppStatus(options: {
    uri: string;
    filename: string;
    mimeType: string;
  }): Promise<{ ok: boolean; filename: string; savedPath?: string; fileSize?: number }>;
  signInWithGoogleNative(options: {
    apiKey: string;
    authDomain: string;
    projectId: string;
    appId: string;
  }): Promise<{ idToken?: string; accessToken?: string }>;
  syncUiPrefs(options: {
    lang: AppLang;
    theme: 'auto' | 'light' | 'dark';
    accKey: string;
  }): Promise<{ ok: boolean }>;
  syncDownloadPrefs(options: {
    maxConcurrent: number;
    allowMobileData: boolean;
  }): Promise<{ ok: boolean; maxConcurrent: number; allowMobileData: boolean }>;
  isMobileDataBlocked(): Promise<{
    onMobileData: boolean;
    allowMobileData: boolean;
    blocked: boolean;
  }>;
  enqueueBackgroundDownload(options: {
    url: string;
    title?: string;
    thumbnail?: string;
    platform?: string;
    videoUrl?: string;
    audioUrl?: string;
    userAgent?: string;
    qualityKey?: string;
    sizeText?: string;
    filename: string;
    mimeType: string;
    fallbackUrl?: string;
    isAudio: boolean;
    isImage?: boolean;
  }): Promise<{ ok: boolean; queuePos: number }>;
  drainPendingNativeHistory(): Promise<{
    items: Array<{
      id: string;
      n: string;
      a: boolean;
      isImage?: boolean;
      status?: HistoryStatus;
      errorMsg?: string;
      formatKey?: string;
      sourceUrl?: string;
      platform?: string;
      sizeText?: string;
      thumb?: string;
      savedPath?: string;
      savedUri?: string;
      mimeType?: string;
      createdAtMs?: number;
    }>;
  }>;
  getBgQueueCount(): Promise<{ count: number }>;
  getBackgroundQueueSnapshot(): Promise<{ jobs: BgQueueJob[] }>;
  pauseBackgroundDownload(options: { jobId: string }): Promise<{ ok: boolean }>;
  resumeBackgroundDownload(options: { jobId: string }): Promise<{ ok: boolean }>;
  cancelBackgroundDownload(options: { jobId: string }): Promise<{ ok: boolean }>;
  downloadAndInstallUpdate(options: { apkUrl: string; version?: string }): Promise<{
    ok: boolean;
    status?: 'installing' | 'permission_required' | 'cancelled' | 'error';
    filePath?: string;
    sizeBytes?: number;
  }>;
  cancelUpdateDownload(): Promise<{ ok: boolean }>;
  installDownloadedUpdate(): Promise<{
    ok: boolean;
    status?: 'installing' | 'permission_required' | 'missing' | 'error';
    filePath?: string;
  }>;
  addListener(
    eventName: 'downloadProgress',
    listenerFunc: (data: {
      jobId: string;
      phase: 'downloading' | 'extracting' | 'paused' | 'complete' | 'cancelled' | 'error';
      progress: number;
      speedMBs?: string;
      etaSec?: number;
      downloadedBytes?: number;
      totalBytes?: number;
    }) => void
  ): Promise<{ remove: () => Promise<void> }>;
  addListener(
    eventName: 'sharedLinkReceived',
    listenerFunc: (data: { url: string; subject?: string }) => void
  ): Promise<{ remove: () => Promise<void> }>;
  addListener(
    eventName: 'openTabRequested',
    listenerFunc: (data: { tab?: string }) => void
  ): Promise<{ remove: () => Promise<void> }>;
  addListener(
    eventName: 'openUpdateRequested',
    listenerFunc: (data: { version?: string }) => void
  ): Promise<{ remove: () => Promise<void> }>;
  addListener(
    eventName: 'nativeHistoryAdded',
    listenerFunc: (data: {
      id: string;
      n: string;
      a: boolean;
      isImage?: boolean;
      status?: HistoryStatus;
      errorMsg?: string;
      formatKey?: string;
      sourceUrl?: string;
      platform?: string;
      sizeText?: string;
      thumb?: string;
      createdAtMs?: number;
    }) => void
  ): Promise<{ remove: () => Promise<void> }>;
  addListener(
    eventName: 'bgQueueUpdated',
    listenerFunc: (data: { jobs: BgQueueJob[] }) => void
  ): Promise<{ remove: () => Promise<void> }>;
  addListener(
    eventName: 'updateDownloadProgress',
    listenerFunc: (data: {
      phase: 'downloading' | 'installing' | 'permission_required' | 'cancelled' | 'error';
      progress: number;
      downloadedBytes?: number;
      totalBytes?: number;
      speedMBs?: string;
      error?: string;
    }) => void
  ): Promise<{ remove: () => Promise<void> }>;
}

const TanzeelatiMedia = registerPlugin<TanzeelatiMediaPlugin>('TanzeelatiMedia');

interface CaughtVideoInfo {
  url: string;
  title: string;
  author: string;
  duration: string;
  platform: string;
  thumbnail?: string;
  previewUrl?: string;
  embedUrl?: string;
  fallbackStreamUrl?: string;
  fallbackAudioUrl?: string;
  isPhotoPost?: boolean;
  videoOptions?: ServerFormatOption[];
  audioOptions?: ServerFormatOption[];
  imageOptions?: ServerFormatOption[];
  mediaItems?: MediaCarouselItem[];
  source?: 'share' | 'clipboard';
}

function unwrapFacebookShimUrl(rawUrl: string): string {
  try {
    const u = new URL(rawUrl);
    if (
      (u.hostname === 'l.facebook.com' ||
        u.hostname === 'lm.facebook.com' ||
        u.hostname === 'l.threads.net' ||
        u.hostname === 'l.threads.com') &&
      u.searchParams.get('u')
    ) {
      return u.searchParams.get('u')!;
    }
  } catch {}
  return rawUrl;
}

// Cleanly extract a real URL from messy user-copied text
function extractUrlFromText(text?: string | null): string | null {
  if (!text) return null;
  const trimmed = text.trim();

  // Match full http/https URLs
  const httpMatch = trimmed.match(/(https?:\/\/[^\s<>"'{}|\\^`]+[^\s<>"'{}|\\^`.,;:!?)\]])/i);
  if (httpMatch) {
    return unwrapFacebookShimUrl(httpMatch[1]);
  }

  // Match domain links like youtu.be/xxx, fb.watch/xxx, or tiktok.com/@user/video/xxx
  const domainMatch = trimmed.match(
    /((?:www\.|m\.|mbasic\.|web\.|touch\.|[a-z]{2}\.)?(?:youtube\.com|youtu\.be|tiktok\.com|vm\.tiktok\.com|vt\.tiktok\.com|instagram\.com|instagr\.am|facebook\.com|fb\.watch|fb\.com|fb\.me|twitter\.com|x\.com|threads\.net|threads\.com|reddit\.com|redd\.it|soundcloud\.com|vimeo\.com|pin\.it|pinterest\.(?:com|co\.uk|ca|de|fr|es|it|jp|kr|pt|ru|se|ch|at|cl|mx|ph|nz|ie|dk|fi|nl|pl|br|in|com\.au|com\.mx|co\.kr|co\.jp))\/[^\s<>"'{}|\\^`.,;:!?)\]]+)/i
  );
  if (domainMatch) {
    return unwrapFacebookShimUrl(`https://${domainMatch[1]}`);
  }

  return null;
}

// Safely read system clipboard across Capacitor native Android and web browsers
async function readClipboardSafely(): Promise<string | null> {
  // 1. Native Capacitor Clipboard
  try {
    const res = await Clipboard.read();
    if (res && typeof res.value === 'string' && res.value.trim().length > 0) {
      return res.value.trim();
    }
  } catch {}

  // 2. Web Clipboard API
  try {
    if (typeof navigator !== 'undefined' && navigator.clipboard?.readText) {
      const text = await navigator.clipboard.readText();
      if (text && text.trim().length > 0) {
        return text.trim();
      }
    }
  } catch {}

  return null;
}

// Safely write to system clipboard
async function writeClipboardSafely(str: string): Promise<boolean> {
  try {
    await Clipboard.write({ string: str });
    return true;
  } catch {}

  try {
    if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(str);
      return true;
    }
  } catch {}

  return false;
}

function formatClientBytes(bytes?: number | null, exact = false): string {
  if (!bytes || !Number.isFinite(bytes) || bytes <= 0) return '—';
  const prefix = exact ? '' : '~';
  const mb = bytes / (1024 * 1024);
  if (mb >= 1) return `${prefix}${mb.toFixed(mb >= 100 ? 0 : 1)} MB`;
  return `${prefix}${Math.max(1, Math.round(bytes / 1024))} KB`;
}

// Standalone client-side media resolver (works 100% offline or on Android APK when backend server is unreachable)
async function resolveMediaClientSide(targetUrl: string, currentLang: AppLang): Promise<ServerMediaInfo | null> {
  const isEn = currentLang === 'en';
  const cleanUrl = targetUrl.trim();
  const lower = cleanUrl.toLowerCase();

  // 1. TIKTOK (TikWM public CORS-enabled API -> direct watermark-free MP4 & MP3)
  if (lower.includes('tiktok.com')) {
    try {
      const res = await fetch(`https://www.tikwm.com/api/?url=${encodeURIComponent(cleanUrl)}&hd=1`, {
        signal: AbortSignal.timeout(6000),
      });
      if (res.ok) {
        const j = await res.json();
        if (j && j.data) {
          const d = j.data;
          const durSec = Number(d.duration) || 0;
          const durStr =
            durSec > 0
              ? `${Math.floor(durSec / 60)}:${String(durSec % 60).padStart(2, '0')}`
              : '—';
          const hdBytes = Number(d.hd_size) || Number(d.size) || 0;
          const sdBytes = Number(d.size) || 0;
          const hdUrl = d.hdplay || d.play;
          const sdUrl = d.play || hdUrl;
          const audBytes320 = durSec > 0 ? Math.round((320 * 1000 * durSec) / 8) : 0;
          const audBytes128 = durSec > 0 ? Math.round((128 * 1000 * durSec) / 8) : 0;
          return {
            url: cleanUrl,
            title: d.title || (isEn ? 'TikTok Video' : 'فيديو تيك توك'),
            author: d.author?.nickname ? `@${d.author.unique_id || d.author.nickname}` : 'TikTok Creator',
            duration: durStr,
            durationSec: durSec,
            thumbnail: d.cover || d.origin_cover || '',
            platformAr: 'تيك توك',
            platformEn: 'TikTok',
            engine: 'tikwm',
            previewUrl: sdUrl || hdUrl,
            videoOptions: [
              {
                key: 'best',
                labelAr: 'أفضل جودة متاحة (HD بدون علامة مائية)',
                labelEn: 'Best Available (HD No Watermark)',
                descAr: 'MP4 · بدون علامة مائية',
                descEn: 'MP4 · Watermark Free',
                sizeText: hdBytes > 0 ? formatClientBytes(hdBytes, true) : '—',
                sizeBytes: hdBytes > 0 ? hdBytes : undefined,
                directUrl: hdUrl,
              },
              ...(sdUrl && sdUrl !== hdUrl
                ? [
                    {
                      key: '480',
                      labelAr: 'جودة قياسية (موفر للبيانات)',
                      labelEn: 'Standard Quality (Compact)',
                      descAr: 'MP4 · بدون علامة مائية',
                      descEn: 'MP4 · Watermark Free',
                      sizeText: sdBytes > 0 ? formatClientBytes(sdBytes, true) : '—',
                      sizeBytes: sdBytes > 0 ? sdBytes : undefined,
                      directUrl: sdUrl,
                    },
                  ]
                : []),
            ],
            audioOptions: [
              {
                key: 'mp3-320',
                labelAr: 'MP3 – صوت أصلي عالي الجودة',
                labelEn: 'MP3 – High Quality Original Sound',
                descAr: 'MP3 · استخراج الصوت فقط',
                descEn: 'MP3 · Audio Extract Only',
                sizeText: audBytes320 > 0 ? formatClientBytes(audBytes320, false) : '—',
                sizeBytes: audBytes320 > 0 ? audBytes320 : undefined,
                directUrl: d.music || hdUrl,
              },
              {
                key: 'm4a',
                labelAr: 'M4A – صوت AAC أصلي',
                labelEn: 'M4A – Original AAC Audio',
                descAr: 'M4A / AAC',
                descEn: 'M4A / AAC',
                sizeText: audBytes128 > 0 ? formatClientBytes(audBytes128, false) : '—',
                sizeBytes: audBytes128 > 0 ? audBytes128 : undefined,
                directUrl: d.music || hdUrl,
              },
            ],
          };
        }
      }
    } catch {}
  }

  // 2. YOUTUBE (oEmbed for official title/author/thumbnail + fallback public streams)
  const extractClientYouTubeId = (rawUrl: string): string | null => {
    try {
      const u = new URL(rawUrl);
      const host = u.hostname.replace(/^www\./i, '').toLowerCase();
      if (host === 'youtu.be') {
        const seg = u.pathname.split('/').filter(Boolean)[0];
        return seg && seg.length >= 6 ? seg : null;
      }
      if (host.endsWith('youtube.com') || host === 'youtube-nocookie.com') {
        const v = u.searchParams.get('v');
        if (v && v.length >= 6) return v;
        const parts = u.pathname.split('/').filter(Boolean);
        if (['shorts', 'embed', 'live', 'v'].includes(parts[0]) && parts[1]) {
          return parts[1];
        }
      }
    } catch {}
    return null;
  };

  const ytVideoId = extractClientYouTubeId(cleanUrl);
  if (ytVideoId) {
    const videoId = ytVideoId;
    let title = isEn ? 'YouTube Video' : 'فيديو يوتيوب';
    let author = isEn ? 'YouTube Channel' : 'قناة يوتيوب';
    let thumbnail = `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;
    let durSec = 0;

    // Fast oEmbed check
    try {
      const oRes = await fetch(
        `https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=${videoId}&format=json`,
        { signal: AbortSignal.timeout(3500) }
      );
      if (oRes.ok) {
        const oData = await oRes.json();
        if (oData.title) title = oData.title;
        if (oData.author_name) author = oData.author_name;
        if (oData.thumbnail_url) thumbnail = oData.thumbnail_url;
      }
    } catch {}

    // Check Piped instances for direct progressive streams
    let directVideo: string | undefined;
    let directVideoBytes = 0;
    let directAudio: string | undefined;
    let directAudioBytes = 0;
    for (const host of [
      'https://pipedapi.ducks.party',
      'https://api.piped.private.coffee',
      'https://pipedapi.kavin.rocks',
      'https://pipedapi.adminforge.de',
    ]) {
      try {
        const pRes = await fetch(`${host}/streams/${videoId}`, {
          signal: AbortSignal.timeout(4500),
        });
        if (pRes.ok) {
          const pData = await pRes.json();
          if (pData.title) title = pData.title;
          if (pData.uploader) author = pData.uploader;
          if (Number(pData.duration) > 0) durSec = Number(pData.duration);
          const vList: any[] = Array.isArray(pData.videoStreams) ? pData.videoStreams : [];
          const prog =
            vList.find(
              (v: any) =>
                !v.videoOnly &&
                v.format !== 'HLS' &&
                !String(v.quality || '').toUpperCase().includes('LBRY') &&
                v.url
            ) || vList.find((v: any) => !v.videoOnly && v.format !== 'HLS' && v.url);
          if (prog) {
            directVideo = prog.url;
            directVideoBytes = Number(prog.contentLength) || 0;
          }
          const audList: any[] = Array.isArray(pData.audioStreams) ? pData.audioStreams.filter((a: any) => a?.url) : [];
          const aud =
            audList.find((a: any) => String(a.mimeType || '').includes('mp4') || a.format === 'M4A') ||
            audList[0];
          if (aud) {
            directAudio = aud.url;
            directAudioBytes = Number(aud.contentLength) || 0;
          }
          if (directVideo || directAudio) break;
        }
      } catch {}
    }

    const durStr =
      durSec > 0
        ? `${Math.floor(durSec / 60)}:${String(durSec % 60).padStart(2, '0')}`
        : '—';

    if (directVideo || directAudio) {
      const aud320 = durSec > 0 ? Math.round((320 * 1000 * durSec) / 8) : 0;
      const aud128 = directAudioBytes > 0 ? directAudioBytes : durSec > 0 ? Math.round((128 * 1000 * durSec) / 8) : 0;
      return {
        url: cleanUrl,
        title,
        author,
        duration: durStr,
        durationSec: durSec,
        thumbnail,
        platformAr: 'يوتيوب',
        platformEn: 'YouTube',
        engine: 'client-yt',
        previewUrl: directVideo,
        embedUrl: `https://www.youtube-nocookie.com/embed/${videoId}?rel=0&playsinline=1`,
        videoOptions: directVideo
          ? [
              {
                key: 'best',
                labelAr: 'أفضل جودة متاحة (MP4)',
                labelEn: 'Best Available (MP4)',
                descAr: 'MP4 · حفظ مباشر',
                descEn: 'MP4 · Direct Save',
                sizeText: directVideoBytes > 0 ? formatClientBytes(directVideoBytes, true) : '—',
                sizeBytes: directVideoBytes > 0 ? directVideoBytes : undefined,
                directUrl: directVideo,
              },
            ]
          : [],
        audioOptions: directAudio || directVideo
          ? [
              {
                key: 'm4a',
                labelAr: 'M4A – صوت AAC أصلي',
                labelEn: 'M4A – Original AAC Audio',
                descAr: 'M4A / AAC',
                descEn: 'M4A / AAC',
                sizeText:
                  directAudioBytes > 0
                    ? formatClientBytes(directAudioBytes, true)
                    : aud128 > 0
                      ? formatClientBytes(aud128, false)
                      : '—',
                sizeBytes: aud128 > 0 ? aud128 : undefined,
                directUrl: directAudio || directVideo,
              },
              {
                key: 'mp3-320',
                labelAr: 'MP3 – جودة عالية (320 kbps)',
                labelEn: 'MP3 – High Quality (320 kbps)',
                descAr: 'MP3 · أنقى صوت',
                descEn: 'MP3 · Purest Audio',
                sizeText: aud320 > 0 ? formatClientBytes(aud320, false) : '—',
                sizeBytes: aud320 > 0 ? aud320 : undefined,
                directUrl: directAudio || directVideo,
              },
            ]
          : [],
      };
    }
  }

  // 3. TWITTER / X (fxtwitter first, vxtwitter backup — supports photos, videos & multi-media carousels)
  const twMatch = cleanUrl.match(/(?:twitter\.com|x\.com)\/([^/]+)\/status\/(\d+)/i);
  if (twMatch) {
    const screenName = twMatch[1];
    const tweetId = twMatch[2];
    try {
      const fxRes = await fetch(`https://api.fxtwitter.com/${screenName}/status/${tweetId}`, {
        signal: AbortSignal.timeout(4500),
      });
      if (fxRes.ok) {
        const fxJson = await fxRes.json();
        const tweet = fxJson?.tweet;
        const vidList = Array.isArray(tweet?.media?.videos) ? tweet.media.videos : [];
        const photoList = Array.isArray(tweet?.media?.photos) ? tweet.media.photos : [];
        const vid = vidList[0];
        const mp4Variants = (vid?.variants || [])
          .filter((v: any) => v.content_type === 'video/mp4' && v.url)
          .sort((a: any, b: any) => (b.bitrate || 0) - (a.bitrate || 0));
        const bestVariant = mp4Variants[0];
        const bestUrl = bestVariant?.url || vid?.url;

        const mediaItems: MediaCarouselItem[] = [];
        const imageOptions: ServerFormatOption[] = [];

        for (const v of vidList) {
          const vVars = (v?.variants || [])
            .filter((x: any) => x.content_type === 'video/mp4' && x.url)
            .sort((a: any, b: any) => (b.bitrate || 0) - (a.bitrate || 0));
          const vu = vVars[0]?.url || v?.url;
          if (vu) {
            mediaItems.push({
              index: mediaItems.length,
              type: 'video',
              url: vu,
              thumbnail: v.thumbnail_url || '',
            });
          }
        }
        photoList.forEach((p: any, idx: number) => {
          const pu = p?.url;
          if (pu) {
            imageOptions.push({
              key: `img-${idx + 1}`,
              labelAr: photoList.length > 1 ? `صورة ${idx + 1} من ${photoList.length} (أصلية)` : 'الصورة الأصلية (HD)',
              labelEn: photoList.length > 1 ? `Photo ${idx + 1} of ${photoList.length} (Original)` : 'Original Photo (HD)',
              descAr: 'صورة · دقة كاملة',
              descEn: 'Image · Full Resolution',
              sizeText: '—',
              directUrl: pu,
              isImage: true,
            });
            mediaItems.push({
              index: mediaItems.length,
              type: 'image',
              url: pu,
              thumbnail: pu,
            });
          }
        });

        if (bestUrl || imageOptions.length > 0) {
          const durSec = Number(vid?.duration) || 0;
          const durStr =
            durSec > 0
              ? `${Math.floor(durSec / 60)}:${String(durSec % 60).padStart(2, '0')}`
              : '—';
          const estVideoBytes =
            durSec > 0 && bestVariant?.bitrate
              ? Math.round((Number(bestVariant.bitrate) * durSec) / 8)
              : 0;
          const estAudioBytes = durSec > 0 ? Math.round((320 * 1000 * durSec) / 8) : 0;
          return {
            url: cleanUrl,
            title: (tweet?.text || (isEn ? 'X Post' : 'منشور منصة X')).slice(0, 70),
            author: tweet?.author?.name ? `${tweet.author.name} (@${tweet.author.screen_name})` : 'X User',
            duration: durStr,
            durationSec: durSec,
            thumbnail: vid?.thumbnail_url || imageOptions[0]?.directUrl || '',
            platformAr: 'منصة X',
            platformEn: 'X Platform',
            engine: 'fxtwitter',
            isPhotoPost: !bestUrl && imageOptions.length > 0,
            previewUrl: bestUrl ? mp4Variants[1]?.url || bestUrl : undefined,
            videoOptions: bestUrl
              ? [
                  {
                    key: 'best',
                    labelAr: 'أفضل جودة متاحة (MP4)',
                    labelEn: 'Best Available (MP4)',
                    descAr: 'MP4 · جودة أصلية',
                    descEn: 'MP4 · Original Quality',
                    sizeText: estVideoBytes > 0 ? formatClientBytes(estVideoBytes, false) : '—',
                    sizeBytes: estVideoBytes > 0 ? estVideoBytes : undefined,
                    directUrl: bestUrl,
                  },
                ]
              : [],
            audioOptions: bestUrl
              ? [
                  {
                    key: 'mp3-320',
                    labelAr: 'MP3 – استخراج الصوت',
                    labelEn: 'MP3 – Audio Extract',
                    descAr: 'MP3 · صوت فقط',
                    descEn: 'MP3 · Audio Only',
                    sizeText: estAudioBytes > 0 ? formatClientBytes(estAudioBytes, false) : '—',
                    sizeBytes: estAudioBytes > 0 ? estAudioBytes : undefined,
                    directUrl: bestUrl,
                  },
                ]
              : [],
            imageOptions: imageOptions.length > 0 ? imageOptions : undefined,
            mediaItems: mediaItems.length > 0 ? mediaItems : undefined,
          };
        }
      }
    } catch {}

    try {
      const res = await fetch(`https://api.vxtwitter.com/Twitter/status/${tweetId}`, {
        signal: AbortSignal.timeout(4500),
      });
      if (res.ok) {
        const j = await res.json();
        const ext = Array.isArray(j.media_extended) ? j.media_extended : [];
        const vidMedia = ext.find((m: any) => m?.type === 'video' && m?.url);
        const videoUrl = vidMedia?.url;
        const photoUrls = ext.filter((m: any) => m?.type === 'image' && m?.url).map((m: any) => m.url);
        const mediaItems: MediaCarouselItem[] = [];
        if (videoUrl) {
          mediaItems.push({ index: 0, type: 'video', url: videoUrl, thumbnail: vidMedia?.thumbnail_url || '' });
        }
        const imageOptions: ServerFormatOption[] = photoUrls.map((pu: string, idx: number) => {
          mediaItems.push({ index: mediaItems.length, type: 'image', url: pu, thumbnail: pu });
          return {
            key: `img-${idx + 1}`,
            labelAr: photoUrls.length > 1 ? `صورة ${idx + 1} من ${photoUrls.length} (أصلية)` : 'الصورة الأصلية (HD)',
            labelEn: photoUrls.length > 1 ? `Photo ${idx + 1} of ${photoUrls.length} (Original)` : 'Original Photo (HD)',
            descAr: 'صورة · دقة كاملة',
            descEn: 'Image · Full Resolution',
            sizeText: '—',
            directUrl: pu,
            isImage: true,
          };
        });
        if (videoUrl || imageOptions.length > 0) {
          return {
            url: cleanUrl,
            title: (j.text || (isEn ? 'X / Twitter Post' : 'منشور منصة X')).slice(0, 70),
            author: j.user_name ? `${j.user_name} (@${j.user_screen_name})` : 'X User',
            duration: '—',
            durationSec: 0,
            thumbnail: vidMedia?.thumbnail_url || photoUrls[0] || '',
            platformAr: 'منصة X',
            platformEn: 'X Platform',
            engine: 'vxtwitter',
            isPhotoPost: !videoUrl && imageOptions.length > 0,
            previewUrl: videoUrl,
            videoOptions: videoUrl
              ? [
                  {
                    key: 'best',
                    labelAr: 'أفضل جودة متاحة (MP4)',
                    labelEn: 'Best Available (MP4)',
                    descAr: 'MP4 · جودة أصلية',
                    descEn: 'MP4 · Original Quality',
                    sizeText: '—',
                    directUrl: videoUrl,
                  },
                ]
              : [],
            audioOptions: videoUrl
              ? [
                  {
                    key: 'mp3-320',
                    labelAr: 'MP3 – استخراج الصوت',
                    labelEn: 'MP3 – Audio Extract',
                    descAr: 'MP3 · صوت فقط',
                    descEn: 'MP3 · Audio Only',
                    sizeText: '—',
                    directUrl: videoUrl,
                  },
                ]
              : [],
            imageOptions: imageOptions.length > 0 ? imageOptions : undefined,
            mediaItems: mediaItems.length > 0 ? mediaItems : undefined,
          };
        }
      }
    } catch {}
  }

  // 4. DIRECT MEDIA FILES (.mp4, .mp3, .jpg, .png, .webp, etc.)
  const isDirectImage = /\.(jpg|jpeg|png|webp|gif|avif|bmp)($|\?)/i.test(cleanUrl);
  const isDirectMedia = isDirectImage || /\.(mp4|m4v|mov|webm|mp3|m4a|aac|wav|ogg)($|\?)/i.test(cleanUrl);
  if (!isDirectMedia) {
    return null;
  }

  const cleanTitle = cleanUrl.replace(/^https?:\/\/(www\.)?/, '').slice(0, 50);
  if (isDirectImage) {
    return {
      url: cleanUrl,
      title: cleanTitle,
      author: isEn ? 'Direct Image Link' : 'رابط صورة مباشر',
      duration: '—',
      durationSec: 0,
      thumbnail: cleanUrl,
      platformAr: 'صورة مباشرة',
      platformEn: 'Direct Image',
      engine: 'direct-image',
      isPhotoPost: true,
      videoOptions: [],
      audioOptions: [],
      imageOptions: [
        {
          key: 'img-1',
          labelAr: 'الصورة الأصلية (HD)',
          labelEn: 'Original Photo (HD)',
          descAr: 'صورة · دقة كاملة',
          descEn: 'Image · Full Resolution',
          sizeText: '—',
          directUrl: cleanUrl,
          isImage: true,
        },
      ],
      mediaItems: [{ index: 0, type: 'image', url: cleanUrl, thumbnail: cleanUrl }],
    };
  }

  const isAudioExt = /\.(mp3|m4a|aac|wav|ogg)($|\?)/i.test(cleanUrl);
  return {
    url: cleanUrl,
    title: cleanTitle,
    author: isEn ? 'Direct Media Stream' : 'ملف وسائط مباشر',
    duration: '—',
    durationSec: 0,
    thumbnail: '',
    platformAr: 'ملف مباشر',
    platformEn: 'Direct Media',
    engine: 'direct',
    previewUrl: isAudioExt ? undefined : cleanUrl,
    videoOptions: [
      {
        key: 'best',
        labelAr: 'أفضل جودة متاحة (MP4)',
        labelEn: 'Best Available (MP4)',
        descAr: 'MP4 · جودة كاملة',
        descEn: 'MP4 · Full Quality',
        sizeText: '—',
        directUrl: cleanUrl,
      },
    ],
    audioOptions: [
      {
        key: 'mp3-320',
        labelAr: 'MP3 – صوت أصلي',
        labelEn: 'MP3 – Original Audio',
        descAr: 'MP3 · استخراج الصوت',
        descEn: 'MP3 · Audio Extract',
        sizeText: '—',
        directUrl: cleanUrl,
      },
    ],
  };
}

const DEFAULT_API_BASE = 'https://ais-pre-53fpuawfkh5erpgpui3dm2-620276295533.europe-west3.run.app';
const apiUrl = (p: string): string => {
  const isNativeAndroid =
    typeof (window as any).Capacitor !== 'undefined' &&
    (window as any).Capacitor.isNativePlatform?.();
  if (isNativeAndroid) {
    const base = (import.meta as any).env?.VITE_API_URL || DEFAULT_API_BASE;
    return `${String(base).replace(/\/$/, '')}${p}`;
  }
  return p;
};

const resolvePreviewSrc = (raw?: string): string | undefined => {
  if (!raw) return undefined;
  return raw.startsWith('/api/') ? apiUrl(raw) : raw;
};

const stripMediaExt = (name: string) =>
  name.replace(/\.(mp4|m4a|mp3|opus|webm|mkv|avi|mov|jpg|jpeg|png|webp|gif)$/i, '').trim();

const sanitizeBaseFilename = (rawTitle: string, fallback = 'tanzeelati-media') =>
  stripMediaExt(rawTitle)
    .replace(/[<>:"/\\|?*\x00-\x1f]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 80) || fallback;

const getPredictedExt = (isAudio: boolean, formatKey: string, directUrl?: string, isImage = false) => {
  if (isImage) {
    const clean = (directUrl || '').split('?')[0].toLowerCase();
    if (clean.endsWith('.png')) return 'png';
    if (clean.endsWith('.webp')) return 'webp';
    if (clean.endsWith('.gif')) return 'gif';
    return 'jpg';
  }
  if (!isAudio) return 'mp4';
  if (formatKey === 'm4a') return 'm4a';
  if (formatKey === 'opus') return 'opus';
  return 'mp3';
};

const buildPredictedFilename = (
  rawTitle: string,
  isAudio: boolean,
  formatKey: string,
  directUrl?: string,
  isImage = false
) => {
  const safe = sanitizeBaseFilename(rawTitle);
  const ext = getPredictedExt(isAudio, formatKey, directUrl, isImage);
  return `${safe}.${ext}`;
};

export default function App() {
  // Language ('ar' | 'en')
  const [lang, setLang] = useState<AppLang>(() => {
    try {
      return localStorage.getItem('tanzeelati-lang') === 'en' ? 'en' : 'ar';
    } catch {
      return 'ar';
    }
  });
  const langRef = useRef<AppLang>(lang);
  langRef.current = lang;

  const t = UI_TEXT[lang];
  const OPTIONS = OPTIONS_I18N[lang];

  // Sync HTML lang, dir, and title
  useEffect(() => {
    const root = document.documentElement;
    root.lang = lang;
    root.dir = lang === 'ar' ? 'rtl' : 'ltr';
    document.title = lang === 'ar' ? 'تنزيلاتي' : 'My Downloads';
    try {
      localStorage.setItem('tanzeelati-lang', lang);
    } catch {}
  }, [lang]);

  // Navigation Tabs: 'D' (Download), 'W' (WhatsApp Statuses), 'S' (History), 'H' (Settings/More)
  const [curTab, setCurTab] = useState<'D' | 'W' | 'S' | 'H'>('D');
  const [tabDirection, setTabDirection] = useState<'in-l' | 'in-r' | ''>('');

  // WhatsApp Statuses Tab State
  const [waHasAccess, setWaHasAccess] = useState(false);
  const [waItems, setWaItems] = useState<WhatsAppStatusItem[]>([]);
  const [waLoading, setWaLoading] = useState(false);
  const [waIncludeVideos, setWaIncludeVideos] = useState<boolean>(() => {
    try {
      return localStorage.getItem('wa-include-videos') !== '0';
    } catch {
      return true;
    }
  });
  const [waFilter, setWaFilter] = useState<'all' | 'photo' | 'video'>('all');
  const [waSavedIds, setWaSavedIds] = useState<Record<string, boolean>>({});
  const [waSavingId, setWaSavingId] = useState<string | null>(null);
  const [waBatchProgress, setWaBatchProgress] = useState<{ done: number; total: number } | null>(null);
  const [waBatchDialogOpen, setWaBatchDialogOpen] = useState(false);
  const [waVideoPromptItem, setWaVideoPromptItem] = useState<WhatsAppStatusItem | null>(null);
  const [waPreviewItem, setWaPreviewItem] = useState<(WhatsAppStatusItem & { resolvedPreviewUrl?: string }) | null>(null);
  const waWebInputRef = useRef<HTMLInputElement | null>(null);
  const waObjectUrlsRef = useRef<string[]>([]);

  useEffect(() => {
    try {
      localStorage.setItem('wa-include-videos', waIncludeVideos ? '1' : '0');
    } catch {}
    if (!waIncludeVideos && waFilter === 'video') {
      setWaFilter('all');
    }
  }, [waIncludeVideos, waFilter]);

  useEffect(() => {
    return () => {
      waObjectUrlsRef.current.forEach((u) => {
        try {
          URL.revokeObjectURL(u);
        } catch {}
      });
    };
  }, []);

  // Theme, Accent, Progress Bar Style, Tab Dock Position
  const [theme, setThemeState] = useState<'auto' | 'light' | 'dark'>(() => {
    return (localStorage.getItem('tanzeelati-theme') as any) || 'auto';
  });
  const [accKey, setAccKey] = useState<string>(() => {
    try {
      const saved = localStorage.getItem('tanzeelati-acc');
      return saved && ACC_LABELS[saved] ? saved : 'green';
    } catch {
      return 'green';
    }
  });
  const [dockPos, setDockPos] = useState<'bottom' | 'top'>(() => {
    try {
      return localStorage.getItem('tanzeelati-dock') === 'top' ? 'top' : 'bottom';
    } catch {
      return 'bottom';
    }
  });
  const [themeDd, setThemeDd] = useState<'color' | 'dock' | null>(null);
  const [spinThm, setSpinThm] = useState(false);

  // Fonts
  const [fontFamily, setFontFamily] = useState<string>(() => {
    try {
      const q = JSON.parse(localStorage.getItem('font-v1') || 'null');
      return q?.f || '';
    } catch {
      return '';
    }
  });
  const [fontSizeScale, setFontSizeScale] = useState<number>(() => {
    try {
      const q = JSON.parse(localStorage.getItem('font-v1') || 'null');
      return +q?.s || 1;
    } catch {
      return 1;
    }
  });
  const [fOpen, setFOpen] = useState(false);
  const [sOpen, setSOpen] = useState(false);

  // Video / Audio / Photos Fetch & Mode
  const [url, setUrl] = useState('');
  const [isFetching, setIsFetching] = useState(false);
  const [isRevealed, setIsRevealed] = useState(false);
  const [mode, setMode] = useState<'video' | 'audio' | 'image'>('video');
  const [playlistInfo, setPlaylistInfo] = useState<PlaylistInfo | null>(null);
  const [playlistLoading, setPlaylistLoading] = useState(false);
  const [playlistSelectedIds, setPlaylistSelectedIds] = useState<Set<string>>(() => new Set());
  const [playlistMode, setPlaylistMode] = useState<'video' | 'audio'>('video');
  const [playlistQuality, setPlaylistQuality] = useState<string>(() => {
    const saved = typeof localStorage !== 'undefined' ? localStorage.getItem('tanzeelati-last-video-q') : '';
    if (saved && OPTIONS_I18N.ar.video.some((o) => o[0] === saved)) return saved;
    return OPTIONS_I18N.ar.video[0][0];
  });
  const [playlistSearch, setPlaylistSearch] = useState('');
  const lastResolvedPlaylistIdRef = useRef<string>('');
  const playlistEpochRef = useRef<number>(0);
  const lastVideoQRef = useRef<string>(
    (() => {
      try {
        return localStorage.getItem('tanzeelati-last-video-q') || '';
      } catch {
        return '';
      }
    })()
  );
  const lastAudioQRef = useRef<string>(
    (() => {
      try {
        return localStorage.getItem('tanzeelati-last-audio-q') || '';
      } catch {
        return '';
      }
    })()
  );
  const [qv, setQv] = useState<string>(() => {
    const saved = lastVideoQRef.current;
    if (saved && OPTIONS_I18N.ar.video.some((o) => o[0] === saved)) return saved;
    return OPTIONS_I18N.ar.video[0][0];
  });
  const [customFilenameStem, setCustomFilenameStem] = useState('');
  const [isEditingFilename, setIsEditingFilename] = useState(false);

  // Media Details in Main Card (null means prompt/default)
  const [customVideoMeta, setCustomVideoMeta] = useState<{
    title: string;
    author: string;
    duration: string;
    thumbnail?: string;
    previewUrl?: string;
    embedUrl?: string;
    resolvedUrl?: string;
    fallbackStreamUrl?: string;
    fallbackAudioUrl?: string;
    isPhotoPost?: boolean;
    videoOptions?: ServerFormatOption[];
    audioOptions?: ServerFormatOption[];
    imageOptions?: ServerFormatOption[];
    mediaItems?: MediaCarouselItem[];
  } | null>(null);

  const [mainPreviewActive, setMainPreviewActive] = useState(false);
  const [mainPreviewMode, setMainPreviewMode] = useState<'video' | 'embed' | 'none'>('video');

  // Multi-image selection & full-size preview lightbox
  const [selectedMediaIndices, setSelectedMediaIndices] = useState<Set<number>>(() => new Set());
  const [caughtSelectedMediaIndices, setCaughtSelectedMediaIndices] = useState<Set<number>>(() => new Set());
  const [mediaLightbox, setMediaLightbox] = useState<{
    items: MediaCarouselItem[];
    index: number;
    title: string;
    source: 'main' | 'caught';
  } | null>(null);

  useEffect(() => {
    const items = customVideoMeta?.mediaItems || [];
    if (items.length > 0) {
      setSelectedMediaIndices(new Set(items.map((it) => it.index)));
    } else {
      setSelectedMediaIndices(new Set());
    }
  }, [customVideoMeta?.resolvedUrl, customVideoMeta?.mediaItems]);

  useEffect(() => {
    if (!mediaLightbox) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setMediaLightbox(null);
      } else if (e.key === 'ArrowRight') {
        setMediaLightbox((prev) =>
          prev && prev.items.length > 1
            ? { ...prev, index: (prev.index + (lang === 'ar' ? -1 : 1) + prev.items.length) % prev.items.length }
            : prev
        );
      } else if (e.key === 'ArrowLeft') {
        setMediaLightbox((prev) =>
          prev && prev.items.length > 1
            ? { ...prev, index: (prev.index + (lang === 'ar' ? 1 : -1) + prev.items.length) % prev.items.length }
            : prev
        );
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [mediaLightbox, lang]);

  const currentVideoTitle = customVideoMeta?.title || t.sampleTitle;
  const currentVideoAuthor = customVideoMeta?.author || t.sampleAuthor;
  const currentVideoDuration = customVideoMeta?.duration || '—';

  // Real Server Download State
  const [isDownloading, setIsDownloading] = useState(false);
  const [dlPhase, setDlPhase] = useState<
    'idle' | 'cancelled' | 'downloading' | 'extracting' | 'paused' | 'complete'
  >('idle');
  const [progress, setProgress] = useState(0);
  const [speedVal, setSpeedVal] = useState<string | null>(null);
  const [etaSec, setEtaSec] = useState<number | null>(null);
  const [dlBytes, setDlBytes] = useState(0);
  const [dlTotalBytes, setDlTotalBytes] = useState(0);
  const [showRes, setShowRes] = useState(false);
  const [activeDlMeta, setActiveDlMeta] = useState<ActiveDownloadMeta | null>(null);
  const [downloadQueue, setDownloadQueue] = useState<QueuedDownloadJob[]>([]);
  const [bgJobs, setBgJobs] = useState<BgQueueJob[]>([]);
  const downloadQueueRef = useRef<QueuedDownloadJob[]>([]);
  downloadQueueRef.current = downloadQueue;
  const startRealDownloadRef = useRef<
    | ((
        targetUrl: string,
        isAudio: boolean,
        formatKey: string,
        overrideMeta?: QueuedDownloadJob['meta'] extends infer M ? Exclude<M, null> : never,
        customStem?: string,
        isImage?: boolean
      ) => Promise<void>)
    | null
  >(null);
  const resolveEpochRef = useRef(0);
  const autoResolveTimerRef = useRef<number | null>(null);
  const lastAutoResolvedUrlRef = useRef('');
  const timerRef = useRef<number | null>(null);
  const activeJobIdRef = useRef<string | null>(null);
  const clientActionRef = useRef<'none' | 'pause' | 'cancel'>('none');
  const activeSessionRef = useRef<{
    engine: 'native' | 'server' | 'client';
    jobId: string;
    targetUrl: string;
    isAudio: boolean;
    isImage?: boolean;
    formatKey: string;
    meta?: {
      title: string;
      author: string;
      duration: string;
      thumbnail?: string;
      resolvedUrl?: string;
      fallbackStreamUrl?: string;
      fallbackAudioUrl?: string;
      isPhotoPost?: boolean;
      videoOptions?: ServerFormatOption[];
      audioOptions?: ServerFormatOption[];
      imageOptions?: ServerFormatOption[];
      mediaItems?: MediaCarouselItem[];
    } | null;
    customStem?: string;
    title?: string;
    filename?: string;
    videoUrl?: string;
    audioUrl?: string;
    userAgent?: string;
    mimeType?: string;
    transcodeUrl?: string;
    fallbackUrl?: string;
    alreadyTranscoded?: boolean;
    selectedSizeText?: string;
    directMediaUrl?: string;
    upstreamCt?: string;
    totalBytes?: number;
    chunks?: Uint8Array[];
    receivedBytes?: number;
    abortController?: AbortController;
  } | null>(null);

  const stateText =
    dlPhase === 'idle'
      ? t.readyToDownload
      : dlPhase === 'cancelled'
        ? t.cancelled
        : dlPhase === 'paused'
          ? t.pausedStatus
          : dlPhase === 'downloading'
            ? t.downloading
            : dlPhase === 'extracting'
              ? t.extractingAudio
              : t.downloadComplete;
  const formatProgressSize = (bytes: number): string => {
    if (!Number.isFinite(bytes) || bytes <= 0) return '0.0 MB';
    const mb = bytes / (1024 * 1024);
    if (mb >= 0.1) return `${mb.toFixed(1)} MB`;
    return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  };
  const formatBytesPair = (loaded: number, total: number): string | null => {
    if (total > 0 && loaded >= 0) {
      return `${formatProgressSize(Math.min(loaded, total))} / ${formatProgressSize(total)}`;
    }
    if (loaded > 0) return formatProgressSize(loaded);
    return null;
  };
  const formatEtaText = (rawSec: number | null | undefined): string | null => {
    if (typeof rawSec !== 'number' || !Number.isFinite(rawSec) || rawSec < 0) return null;
    const totalSec = Math.max(0, Math.round(rawSec));
    if (totalSec === 0) return `0 ${t.secUnit}`;
    const hrs = Math.floor(totalSec / 3600);
    const mins = Math.floor((totalSec % 3600) / 60);
    const secs = totalSec % 60;
    if (hrs > 0) {
      return mins > 0 ? `${hrs} ${t.hrUnit} ${mins} ${t.minUnit}` : `${hrs} ${t.hrUnit}`;
    }
    if (mins > 0) {
      return secs > 0 ? `${mins} ${t.minUnit} ${secs} ${t.secUnit}` : `${mins} ${t.minUnit}`;
    }
    return `${secs} ${t.secUnit}`;
  };
  const dlBytesText = formatBytesPair(dlBytes, dlTotalBytes);
  const speedText = `${t.speedLabel} ${speedVal ? `${speedVal} MB/s` : '—'}`;
  const formattedEta = formatEtaText(etaSec);
  const etaText = `${t.etaLabel} ${formattedEta || '—'}`;

  const [motQuoteIdx, setMotQuoteIdx] = useState<number>(() => {
    const d = new Date();
    return (d.getDate() + d.getHours()) % 6;
  });
  const [historyFilter, setHistoryFilter] = useState<'all' | 'completed' | 'issues'>('all');
  const [openHistMenuId, setOpenHistMenuId] = useState<string | null>(null);

  useEffect(() => {
    if (!openHistMenuId) return;
    const handleOutside = (e: PointerEvent) => {
      const target = e.target as HTMLElement | null;
      if (!target || !target.closest('.q-menu-wrap')) {
        setOpenHistMenuId(null);
      }
    };
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpenHistMenuId(null);
    };
    document.addEventListener('pointerdown', handleOutside);
    document.addEventListener('keydown', handleKey);
    return () => {
      document.removeEventListener('pointerdown', handleOutside);
      document.removeEventListener('keydown', handleKey);
    };
  }, [openHistMenuId]);

  // History List (persisted)
  const [history, setHistory] = useState<HistoryEntry[]>(() => {
    try {
      const saved = JSON.parse(localStorage.getItem('dl-history-v1') || 'null');
      if (Array.isArray(saved)) return saved;
    } catch {}
    return [];
  });

  useEffect(() => {
    try {
      localStorage.setItem('dl-history-v1', JSON.stringify(history));
    } catch {}
  }, [history]);

  // Settings Sub-Page: null (main settings) | 'font' | 'theme' | 'lang' | 'link' | 'notif'
  const [hSub, setHSub] = useState<'font' | 'theme' | 'lang' | 'link' | 'notif' | 'downloads' | null>(null);
  const [maxConcurrentDownloads, setMaxConcurrentDownloads] = useState<number>(() => {
    try {
      const saved = parseInt(localStorage.getItem('tz-max-concurrent') || '1', 10);
      if (saved >= 1 && saved <= 4) return saved;
    } catch {}
    return 1;
  });
  const [allowMobileData, setAllowMobileData] = useState<boolean>(() => {
    try {
      const saved = localStorage.getItem('tz-allow-mobile-data');
      if (saved === '0') return false;
    } catch {}
    return true;
  });
  const maxConcurrentRef = useRef<number>(maxConcurrentDownloads);
  maxConcurrentRef.current = maxConcurrentDownloads;
  const allowMobileDataRef = useRef<boolean>(allowMobileData);
  allowMobileDataRef.current = allowMobileData;
  const webBgTimersRef = useRef<Map<string, number>>(new Map());
  const webBgActiveCountRef = useRef<number>(0);

  useEffect(() => {
    try {
      localStorage.setItem('tz-max-concurrent', String(maxConcurrentDownloads));
    } catch {}
    try {
      localStorage.setItem('tz-allow-mobile-data', allowMobileData ? '1' : '0');
    } catch {}
    if (Capacitor.isNativePlatform()) {
      TanzeelatiMedia.syncDownloadPrefs({
        maxConcurrent: maxConcurrentDownloads,
        allowMobileData,
      }).catch(() => {});
    }
  }, [maxConcurrentDownloads, allowMobileData]);
  const [shareSheetOpen, setShareSheetOpen] = useState(false);
  const [wipeArm, setWipeArm] = useState(false);
  const [wipeAllArm, setWipeAllArm] = useState(false);
  const [devNotifOn, setDevNotifOn] = useState<boolean>(() => {
    try {
      return localStorage.getItem('dev-notif') === '1';
    } catch {
      return false;
    }
  });
  const [devNotifMsg, setDevNotifMsg] = useState('');
  const [tourStep, setTourStep] = useState<number>(() => {
    try {
      return localStorage.getItem('tanzeelati-onboarding-done') === '1' ? -1 : 0;
    } catch {
      return -1;
    }
  });
  const closeTour = () => {
    setTourStep(-1);
    try {
      localStorage.setItem('tanzeelati-onboarding-done', '1');
    } catch {}
  };

  // Firebase Account & Cloud History Sync
  const [firebaseUser, setFirebaseUser] = useState<User | null>(null);
  const [authMode, setAuthMode] = useState<'in' | 'up'>('in');
  const [authName, setAuthName] = useState('');
  const [authEmail, setAuthEmail] = useState('');
  const [authPassword, setAuthPassword] = useState('');
  const [authInfo, setAuthInfo] = useState('');
  const [isSubmittingEmailAuth, setIsSubmittingEmailAuth] = useState(false);
  const [isCheckingVerify, setIsCheckingVerify] = useState(false);
  const [verifyTick, setVerifyTick] = useState(0);
  const [isSigningInGoogle, setIsSigningInGoogle] = useState(false);
  const [isSyncingCloud, setIsSyncingCloud] = useState(false);
  const [syncError, setSyncError] = useState('');
  const [lastSyncedAt, setLastSyncedAt] = useState<number | null>(null);
  const [authError, setAuthError] = useState('');
  const [toastMsg, setToastMsg] = useState<{ title: string; body: string; icon?: 'check' | 'bell' | 'clipboard' } | null>(null);

  const historyRef = useRef<HistoryEntry[]>(history);
  historyRef.current = history;
  const firebaseUserRef = useRef<User | null>(firebaseUser);
  firebaseUserRef.current = firebaseUser;
  const cloudIdsRef = useRef<Set<string>>(new Set());
  const hasMergedLocalOnLoginRef = useRef<boolean>(false);
  const applyingCloudPrefsRef = useRef<boolean>(false);
  const hasInitialPrefsSnapshotRef = useRef<boolean>(false);

  const toCloudDownload = (entry: HistoryEntry): CloudDownloadInput => ({
    id: sanitizeDownloadId(entry.id),
    name: entry.n,
    enName: entry.enName,
    isAudio: entry.a,
    sourceUrl: entry.sourceUrl,
    platform: entry.platform,
    sizeText: entry.sizeText,
    createdAtMs: entry.createdAtMs || Date.now(),
  });

  const recordNewHistoryEntry = (entry: HistoryEntry) => {
    const entryId = sanitizeDownloadId(entry.id);
    const nextStatus: HistoryStatus = entry.status || 'completed';
    const existingItem = historyRef.current.find((h) => sanitizeDownloadId(h.id) === entryId);
    if (existingItem) {
      const existingStatus: HistoryStatus = existingItem.status || 'completed';
      if (existingStatus === nextStatus || existingStatus === 'completed') {
        return;
      }
    }

    const activeUser = firebaseUserRef.current;
    const isCompleted = nextStatus === 'completed';
    const canCloudSync = Boolean(isCompleted && activeUser && activeUser.emailVerified);
    const normalized: HistoryEntry = {
      ...entry,
      status: nextStatus,
      createdAtMs: entry.createdAtMs || Date.now(),
      synced: false,
    };

    setHistory((prev) => {
      const withoutSame = prev.filter((h) => sanitizeDownloadId(h.id) !== entryId);
      return [normalized, ...withoutSame];
    });

    if (canCloudSync && activeUser) {
      setIsSyncingCloud(true);
      setSyncError('');
      uploadDownloadItems(activeUser.uid, [toCloudDownload(normalized)], cloudIdsRef.current)
        .then(() => {
          cloudIdsRef.current.add(entryId);
          setHistory((prev) =>
            prev.map((h) => (sanitizeDownloadId(h.id) === entryId ? { ...h, synced: true } : h))
          );
          setLastSyncedAt(Date.now());
          setSyncError('');
        })
        .catch(() => {
          const curT = UI_TEXT[langRef.current];
          setSyncError(curT.syncErrorStatus);
          triggerToast(curT.syncToastTitle, curT.syncErrorBody, 'bell');
        })
        .finally(() => {
          setIsSyncingCloud(false);
        });
    }
  };

  useEffect(() => {
    const unsubAuth = subscribeAuthState((user) => {
      setFirebaseUser(user);
      hasMergedLocalOnLoginRef.current = false;
      hasInitialPrefsSnapshotRef.current = false;
      if (!user) {
        cloudIdsRef.current = new Set();
        setLastSyncedAt(null);
        setIsSyncingCloud(false);
        setSyncError('');
      } else {
        setAuthError('');
      }
    });
    return () => unsubAuth();
  }, []);

  useEffect(() => {
    checkRedirectSignInResult()
      .then((cred) => {
        if (cred?.user) {
          const curT = UI_TEXT[langRef.current];
          triggerToast(curT.accountToastTitle, curT.googleLinked);
        }
      })
      .catch((err: any) => {
        const curT = UI_TEXT[langRef.current];
        const code = typeof err?.code === 'string' ? err.code : '';
        if (code === 'auth/unauthorized-domain') setAuthError(curT.googleAuthUnauthorizedDomain);
        else if (code === 'auth/network-request-failed') setAuthError(curT.googleAuthNetwork);
        else if (code === 'auth/operation-not-allowed') setAuthError(curT.googleAuthNotEnabled);
        else setAuthError(curT.googleAuthFailed);
      });
  }, []);

  useEffect(() => {
    if (!firebaseUser || !firebaseUser.emailVerified) {
      cloudIdsRef.current = new Set();
      setIsSyncingCloud(false);
      setSyncError('');
      hasInitialPrefsSnapshotRef.current = false;
      return;
    }

    setIsSyncingCloud(true);
    setSyncError('');
    void syncUserProfile(firebaseUser).catch(() => {
      setSyncError(UI_TEXT[langRef.current].syncErrorStatus);
    });

    const unsubDownloads = subscribeUserDownloads(
      firebaseUser.uid,
      (cloudRecords, meta) => {
        const cloudIds = new Set(cloudRecords.map((r) => r.id));
        cloudIdsRef.current = cloudIds;

        const existingLocal = historyRef.current;
        if (!meta.fromCache && !hasMergedLocalOnLoginRef.current) {
          hasMergedLocalOnLoginRef.current = true;
          const localToUpload = existingLocal
            .filter(
              (item) =>
                (item.status || 'completed') === 'completed' &&
                !item.synced &&
                !cloudIds.has(sanitizeDownloadId(item.id))
            )
            .map((item) => toCloudDownload(item));

          if (localToUpload.length > 0) {
            void uploadDownloadItems(firebaseUser.uid, localToUpload, cloudIds)
              .then(() => {
                setLastSyncedAt(Date.now());
                setSyncError('');
              })
              .catch(() => {
                setSyncError(UI_TEXT[langRef.current].syncErrorStatus);
              })
              .finally(() => {
                setIsSyncingCloud(false);
              });
          } else {
            setLastSyncedAt(Date.now());
            setSyncError('');
            setIsSyncingCloud(false);
          }
        } else if (!meta.fromCache) {
          setLastSyncedAt(Date.now());
          setSyncError('');
          setIsSyncingCloud(false);
        }

        const freshIds = new Set(
          existingLocal.filter((h) => h.fresh).map((h) => sanitizeDownloadId(h.id))
        );
        const localThumbById = new Map<string, string>();
        const localSavedById = new Map<string, { savedPath?: string; savedUri?: string; mimeType?: string }>();
        for (const h of existingLocal) {
          const hid = sanitizeDownloadId(h.id);
          if (h.thumb) localThumbById.set(hid, h.thumb);
          if (h.savedUri || h.savedPath || h.mimeType) {
            localSavedById.set(hid, {
              savedPath: h.savedPath,
              savedUri: h.savedUri,
              mimeType: h.mimeType,
            });
          }
        }

        const cloudMapped: HistoryEntry[] = cloudRecords.map((r) => {
          const savedLocal = localSavedById.get(r.id);
          return {
            id: r.id,
            n: r.name,
            enName: r.enName,
            a: r.isAudio,
            status: 'completed',
            fresh: freshIds.has(r.id),
            sourceUrl: r.sourceUrl,
            platform: r.platform,
            sizeText: r.sizeText,
            thumb: localThumbById.get(r.id),
            savedPath: savedLocal?.savedPath,
            savedUri: savedLocal?.savedUri,
            mimeType: savedLocal?.mimeType,
            createdAtMs: r.createdAtMs,
            synced: true,
          };
        });

        // Preserve unsynced local entries AND failed/cancelled/paused local items; completed synced items removed on another device stay deleted.
        const pendingLocals = existingLocal
          .filter(
            (item) =>
              (!item.synced && !cloudIds.has(sanitizeDownloadId(item.id))) ||
              (item.status && item.status !== 'completed')
          )
          .map((item) => ({
            ...item,
            createdAtMs: item.createdAtMs || Date.now(),
          }));

        const merged = [...pendingLocals, ...cloudMapped].sort(
          (a, b) => (b.createdAtMs || 0) - (a.createdAtMs || 0)
        );
        setHistory(merged);
      },
      () => {
        setIsSyncingCloud(false);
        setSyncError(UI_TEXT[langRef.current].syncErrorStatus);
      }
    );

    const unsubPrefs = subscribeUserPreferences(
      firebaseUser.uid,
      (cloudPrefs, meta) => {
        if (!meta.fromCache && !hasInitialPrefsSnapshotRef.current) {
          hasInitialPrefsSnapshotRef.current = true;
          if (!cloudPrefs) {
            void saveUserPreferences(firebaseUser.uid, {
              lang: langRef.current,
              theme,
              accKey: (ACC_LABELS[accKey] ? accKey : 'green') as CloudPreferences['accKey'],
              dockPos,
              fontFamily,
              fontSizeScale,
            }).catch(() => {});
            return;
          }
        }
        if (cloudPrefs) {
          applyingCloudPrefsRef.current = true;
          if (cloudPrefs.lang === 'ar' || cloudPrefs.lang === 'en') setLang(cloudPrefs.lang);
          if (cloudPrefs.theme === 'auto' || cloudPrefs.theme === 'light' || cloudPrefs.theme === 'dark') {
            setThemeState(cloudPrefs.theme);
          }
          if (cloudPrefs.accKey && ACC_LABELS[cloudPrefs.accKey]) setAccKey(cloudPrefs.accKey);
          if (cloudPrefs.dockPos === 'bottom' || cloudPrefs.dockPos === 'top') setDockPos(cloudPrefs.dockPos);
          if (typeof cloudPrefs.fontFamily === 'string') setFontFamily(cloudPrefs.fontFamily);
          if (typeof cloudPrefs.fontSizeScale === 'number') setFontSizeScale(cloudPrefs.fontSizeScale);
          window.setTimeout(() => {
            applyingCloudPrefsRef.current = false;
          }, 250);
        }
      },
      () => {}
    );

    return () => {
      unsubDownloads();
      unsubPrefs();
    };
  }, [firebaseUser?.uid, firebaseUser?.emailVerified, verifyTick]);

  // Debounced cross-device preference upload when signed in & verified
  useEffect(() => {
    if (!firebaseUser?.uid || !firebaseUser.emailVerified) return;
    if (!hasInitialPrefsSnapshotRef.current || applyingCloudPrefsRef.current) return;
    const tId = window.setTimeout(() => {
      if (applyingCloudPrefsRef.current) return;
      void saveUserPreferences(firebaseUser.uid, {
        lang,
        theme,
        accKey: (ACC_LABELS[accKey] ? accKey : 'green') as CloudPreferences['accKey'],
        dockPos,
        fontFamily,
        fontSizeScale,
      }).catch(() => {});
    }, 1200);
    return () => window.clearTimeout(tId);
  }, [lang, theme, accKey, dockPos, fontFamily, fontSizeScale, firebaseUser?.uid, firebaseUser?.emailVerified]);

  // --- Clipboard & Share Sheet Catcher State ---
  const [caughtVideo, setCaughtVideo] = useState<CaughtVideoInfo | null>(null);

  useEffect(() => {
    const items = caughtVideo?.mediaItems || [];
    if (items.length > 0) {
      setCaughtSelectedMediaIndices(new Set(items.map((it) => it.index)));
    } else {
      setCaughtSelectedMediaIndices(new Set());
    }
  }, [caughtVideo?.url, caughtVideo?.mediaItems]);
  const [caughtMode, setCaughtMode] = useState<'video' | 'audio' | 'image'>('video');
  const [caughtQuality, setCaughtQuality] = useState<string>(OPTIONS_I18N.ar.video[0][0]);
  const [caughtPreviewActive, setCaughtPreviewActive] = useState(false);
  const [caughtPreviewMode, setCaughtPreviewMode] = useState<'video' | 'embed' | 'none'>('video');
  const [caughtFilenameStem, setCaughtFilenameStem] = useState('');
  const [isEditingCaughtFilename, setIsEditingCaughtFilename] = useState(false);
  const [isResolvingCaught, setIsResolvingCaught] = useState(false);
  const lastClipboardRef = useRef<string>('');
  const lastShareHandledAtRef = useRef<number>(0);

  // --- GitHub App Update State ---
  const [updateStatus, setUpdateStatus] = useState<
    | 'idle'
    | 'checking'
    | 'available'
    | 'latest'
    | 'updating'
    | 'ready_install'
    | 'permission_needed'
    | 'download_error'
    | 'error'
  >('idle');
  const [updateInfo, setUpdateInfo] = useState<UpdateInfo | null>(null);
  const [updateProgress, setUpdateProgress] = useState(0);
  const [updateDlBytes, setUpdateDlBytes] = useState(0);
  const [updateTotalBytes, setUpdateTotalBytes] = useState(0);
  const [updateSpeedMBs, setUpdateSpeedMBs] = useState('');
  const [updateDialogOpen, setUpdateDialogOpen] = useState(false);
  const updateListenerRef = useRef<{ remove: () => Promise<void> } | null>(null);

  const extractManifestBilingual = (manifest: RawManifest, versionFallback: string) => {
    let titleAr =
      manifest.title_ar ||
      manifest.i18n?.ar?.title ||
      (typeof manifest.title === 'object' ? manifest.title?.ar : undefined) ||
      (typeof manifest.title === 'string' ? manifest.title : '');
    let titleEn =
      manifest.title_en ||
      manifest.i18n?.en?.title ||
      (typeof manifest.title === 'object' ? manifest.title?.en : undefined) ||
      (typeof manifest.title === 'string' ? manifest.title : '');

    if (!titleAr && titleEn) titleAr = localizeFeatureLine(titleEn, 'ar');
    if (!titleEn && titleAr) titleEn = localizeFeatureLine(titleAr, 'en');
    if (!titleAr) titleAr = `تحديث جديد للإصدار ${versionFallback}`;
    if (!titleEn) titleEn = `New update to version ${versionFallback}`;

    let featuresAr: string[] = Array.isArray(manifest.features_ar)
      ? manifest.features_ar.filter(Boolean)
      : Array.isArray(manifest.i18n?.ar?.features)
        ? manifest.i18n!.ar!.features!.filter(Boolean)
        : [];
    let featuresEn: string[] = Array.isArray(manifest.features_en)
      ? manifest.features_en.filter(Boolean)
      : Array.isArray(manifest.i18n?.en?.features)
        ? manifest.i18n!.en!.features!.filter(Boolean)
        : [];

    if (Array.isArray(manifest.features) && manifest.features.length > 0) {
      const fromObjsAr: string[] = [];
      const fromObjsEn: string[] = [];
      for (const item of manifest.features) {
        if (typeof item === 'string') {
          if (/[\u0600-\u06FF]/.test(item)) {
            fromObjsAr.push(item);
            fromObjsEn.push(localizeFeatureLine(item, 'en'));
          } else {
            fromObjsEn.push(item);
            fromObjsAr.push(localizeFeatureLine(item, 'ar'));
          }
        } else if (item && typeof item === 'object') {
          if (item.ar) fromObjsAr.push(item.ar);
          if (item.en) fromObjsEn.push(item.en);
        }
      }
      if (featuresAr.length === 0) featuresAr = fromObjsAr;
      if (featuresEn.length === 0) featuresEn = fromObjsEn;
    }

    if (featuresAr.length === 0 && featuresEn.length > 0) {
      featuresAr = featuresEn.map((f) => localizeFeatureLine(f, 'ar'));
    }
    if (featuresEn.length === 0 && featuresAr.length > 0) {
      featuresEn = featuresAr.map((f) => localizeFeatureLine(f, 'en'));
    }
    if (featuresAr.length === 0) featuresAr = ['تحسينات عامة في الأداء وإصلاح الأخطاء'];
    if (featuresEn.length === 0) featuresEn = ['General performance improvements and bug fixes'];

    return { titleAr, titleEn, featuresAr, featuresEn };
  };

  const notifyUserAboutUpdate = (nextUpdate: UpdateInfo) => {
    try {
      const notifiedVer = localStorage.getItem('tz_notified_update_ver');
      if (notifiedVer === nextUpdate.version) return;
      localStorage.setItem('tz_notified_update_ver', nextUpdate.version);
    } catch {}

    const curT = UI_TEXT[langRef.current];
    const featList = langRef.current === 'ar' ? nextUpdate.featuresAr : nextUpdate.featuresEn;
    const summaryNotes = featList.slice(0, 3).join(' • ');

    if (Capacitor.isNativePlatform()) {
      TanzeelatiMedia.showUpdateNotification({
        version: nextUpdate.version,
        build: nextUpdate.build || APP_BUILD,
        notes: summaryNotes,
      }).catch(() => {});
      return;
    }

    try {
      if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
        const n = new Notification(curT.updateNotifTitle(nextUpdate.version), {
          body: curT.updateNotifBody,
        });
        n.onclick = () => {
          try {
            window.focus();
          } catch {}
          setUpdateDialogOpen(true);
        };
      }
    } catch {}
  };

  const checkForUpdates = async (manual = false) => {
    if (updateStatus === 'checking' || updateStatus === 'updating') return;
    if (manual) setUpdateDialogOpen(true);
    setUpdateStatus('checking');

    const activeText = UI_TEXT[langRef.current];

    try {
      const cacheBust = Date.now();
      const [manifestRes, releaseRes, commitRes] = await Promise.allSettled([
        fetch(
          `https://raw.githubusercontent.com/${GITHUB_REPO}/main/public/version.json?t=${cacheBust}`,
          { cache: 'no-store' }
        ),
        fetch(`https://api.github.com/repos/${GITHUB_REPO}/releases/latest`, {
          cache: 'no-store',
        }),
        fetch(`https://api.github.com/repos/${GITHUB_REPO}/commits/main`, {
          cache: 'no-store',
        }),
      ]);

      let remoteManifest: RawManifest | null = null;
      if (manifestRes.status === 'fulfilled' && manifestRes.value.ok) {
        remoteManifest = await manifestRes.value.json();
      }

      let latestRelease: any = null;
      if (releaseRes.status === 'fulfilled' && releaseRes.value.ok) {
        latestRelease = await releaseRes.value.json();
      }

      let latestCommit: any = null;
      if (commitRes.status === 'fulfilled' && commitRes.value.ok) {
        latestCommit = await commitRes.value.json();
      }

      // 1. Check version.json manifest on GitHub
      if (remoteManifest && remoteManifest.version) {
        const isNewerSemver = compareSemver(remoteManifest.version, APP_VERSION) > 0;
        const isNewerBuild =
          typeof remoteManifest.build === 'number' && remoteManifest.build > APP_BUILD;

        if (isNewerSemver || isNewerBuild) {
          const apkAsset = latestRelease?.assets?.find((a: any) =>
            String(a.name).toLowerCase().endsWith('.apk')
          );
          const localized = extractManifestBilingual(remoteManifest, remoteManifest.version);
          const nextUpdate: UpdateInfo = {
            version: remoteManifest.version,
            build: remoteManifest.build,
            date: remoteManifest.date,
            titleAr: localized.titleAr,
            titleEn: localized.titleEn,
            featuresAr: localized.featuresAr,
            featuresEn: localized.featuresEn,
            apkUrl:
              apkAsset?.browser_download_url ||
              remoteManifest.apkUrl ||
              latestRelease?.html_url ||
              `https://github.com/${GITHUB_REPO}/releases/latest`,
            apkSizeBytes:
              typeof apkAsset?.size === 'number' && apkAsset.size > 0
                ? apkAsset.size
                : typeof remoteManifest.apkSizeBytes === 'number' && remoteManifest.apkSizeBytes > 0
                  ? remoteManifest.apkSizeBytes
                  : undefined,
            releaseUrl:
              remoteManifest.releaseUrl ||
              latestRelease?.html_url ||
              `https://github.com/${GITHUB_REPO}/releases`,
            commitSha: latestCommit?.sha,
          };
          setUpdateInfo(nextUpdate);
          setUpdateStatus('available');
          if (!manual) {
            const curT = UI_TEXT[langRef.current];
            triggerToast(curT.updateAvailToastTitle, curT.updateAvailToastBody(nextUpdate.version));
            notifyUserAboutUpdate(nextUpdate);
          }
          return;
        }
      }

      // 2. Check GitHub Releases directly if newer than installed APP_VERSION
      if (latestRelease && latestRelease.tag_name) {
        const releaseVer = String(latestRelease.tag_name).replace(/^v/i, '');
        if (compareSemver(releaseVer, APP_VERSION) > 0) {
          const apkAsset = latestRelease.assets?.find((a: any) =>
            String(a.name).toLowerCase().endsWith('.apk')
          );
          const bilingualNotes = parseBilingualReleaseNotes(String(latestRelease.body || ''));
          const rawReleaseName = String(latestRelease.name || `الإصدار ${releaseVer}`);

          const nextUpdate: UpdateInfo = {
            version: releaseVer,
            titleAr: /[\u0600-\u06FF]/.test(rawReleaseName)
              ? rawReleaseName
              : localizeFeatureLine(rawReleaseName, 'ar'),
            titleEn: !/[\u0600-\u06FF]/.test(rawReleaseName)
              ? rawReleaseName
              : `Release ${releaseVer}`,
            featuresAr: bilingualNotes.ar,
            featuresEn: bilingualNotes.en,
            apkUrl: apkAsset?.browser_download_url || latestRelease.html_url,
            apkSizeBytes:
              typeof apkAsset?.size === 'number' && apkAsset.size > 0
                ? apkAsset.size
                : undefined,
            releaseUrl: latestRelease.html_url,
            commitSha: latestCommit?.sha,
          };
          setUpdateInfo(nextUpdate);
          setUpdateStatus('available');
          if (!manual) {
            const curT = UI_TEXT[langRef.current];
            triggerToast(curT.updateAvailToastTitle, curT.updateAvailToastBody(nextUpdate.version));
            notifyUserAboutUpdate(nextUpdate);
          }
          return;
        }
      }

      // 3. Check latest commit SHA on main branch (catches code pushes even without bumping version.json)
      if (latestCommit && latestCommit.sha) {
        const savedSha = localStorage.getItem('tanzeelati-commit-sha');
        if (!savedSha) {
          try {
            localStorage.setItem('tanzeelati-commit-sha', latestCommit.sha);
          } catch {}
        } else if (savedSha !== latestCommit.sha) {
          const rawMsg = String(latestCommit.commit?.message || 'New code update');
          const msgLines = rawMsg
            .split('\n')
            .map((l) => l.trim())
            .filter(Boolean);
          const apkAsset = latestRelease?.assets?.find((a: any) =>
            String(a.name).toLowerCase().endsWith('.apk')
          );

          const commitAr = msgLines.slice(0, 3).map((l) => localizeFeatureLine(l, 'ar'));
          const commitEn = msgLines.slice(0, 3).map((l) => localizeFeatureLine(l, 'en'));

          const nextUpdate: UpdateInfo = {
            version: `${APP_VERSION} (${latestCommit.sha.slice(0, 7)})`,
            titleAr: 'تحديث جديد متاح على GitHub',
            titleEn: 'New Update Available on GitHub',
            featuresAr: [
              ...(commitAr.length > 0 ? commitAr : ['تحسينات وتعديلات جديدة على الكود']),
              'إصدار APK محدّث جاهز للتنزيل عبر GitHub',
            ],
            featuresEn: [
              ...(commitEn.length > 0 ? commitEn : ['New code improvements and updates']),
              'Updated APK build ready to download via GitHub',
            ],
            apkUrl:
              apkAsset?.browser_download_url ||
              latestRelease?.html_url ||
              `https://github.com/${GITHUB_REPO}/actions`,
            apkSizeBytes:
              typeof apkAsset?.size === 'number' && apkAsset.size > 0
                ? apkAsset.size
                : undefined,
            releaseUrl: `https://github.com/${GITHUB_REPO}/commits/main`,
            commitSha: latestCommit.sha,
          };
          setUpdateInfo(nextUpdate);
          setUpdateStatus('available');
          if (!manual) {
            const curT = UI_TEXT[langRef.current];
            triggerToast(
              curT.updateAvailToastTitle,
              langRef.current === 'ar' ? nextUpdate.featuresAr[0] : nextUpdate.featuresEn[0]
            );
            notifyUserAboutUpdate(nextUpdate);
          }
          return;
        }
      }

      if (!remoteManifest && !latestRelease && !latestCommit) {
        setUpdateStatus('error');
        return;
      }

      setUpdateInfo(null);
      setUpdateStatus('latest');
      if (manual) {
        const curT = UI_TEXT[langRef.current];
        triggerToast(curT.appName, curT.updateLatestToast(APP_VERSION), 'bell');
      }
    } catch {
      if (activeText) setUpdateStatus('error');
    }
  };

  const formatUpdateMB = (bytes: number) => {
    if (!Number.isFinite(bytes) || bytes <= 0) return '0.00 MB';
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  };

  const getDirectApkUrl = (info: UpdateInfo | null) => {
    const raw = info?.apkUrl?.trim() || '';
    if (/\.apk(\?|$)/i.test(raw)) return raw;
    return DIRECT_APK_DOWNLOAD_URL;
  };

  const cleanupUpdateListener = () => {
    const sub = updateListenerRef.current;
    updateListenerRef.current = null;
    if (sub) {
      sub.remove().catch(() => {});
    }
  };

  const handleOpenUpdateInBrowser = () => {
    const targetUrl = getDirectApkUrl(updateInfo);
    const a = document.createElement('a');
    a.href = targetUrl;
    a.target = '_blank';
    a.rel = 'noopener noreferrer';
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
  };

  const handleCancelUpdateDownload = async () => {
    try {
      if (Capacitor.isNativePlatform()) {
        await TanzeelatiMedia.cancelUpdateDownload();
      }
    } catch {}
    cleanupUpdateListener();
    setUpdateProgress(0);
    setUpdateDlBytes(0);
    setUpdateTotalBytes(0);
    setUpdateSpeedMBs('');
    setUpdateStatus(updateInfo ? 'available' : 'idle');
    const curT = UI_TEXT[langRef.current];
    triggerToast(curT.appName, curT.updateCancelledToast, 'bell');
  };

  const handleInstallDownloadedUpdate = async () => {
    const curT = UI_TEXT[langRef.current];
    if (!Capacitor.isNativePlatform()) {
      handleOpenUpdateInBrowser();
      return;
    }
    try {
      const res = await TanzeelatiMedia.installDownloadedUpdate();
      if (res?.status === 'installing') {
        setUpdateStatus('ready_install');
        triggerToast(curT.appName, curT.updateInstallingToast, 'check');
      } else if (res?.status === 'permission_required') {
        setUpdateStatus('permission_needed');
      } else if (res?.status === 'missing') {
        setUpdateStatus(updateInfo ? 'available' : 'download_error');
        if (updateInfo) {
          void applyAppUpdate();
        }
      } else {
        setUpdateStatus('download_error');
      }
    } catch {
      setUpdateStatus('download_error');
    }
  };

  const applyAppUpdate = async () => {
    if (!updateInfo || updateStatus === 'updating') return;
    const directApk = getDirectApkUrl(updateInfo);
    const curT = UI_TEXT[langRef.current];

    if (!Capacitor.isNativePlatform()) {
      handleOpenUpdateInBrowser();
      triggerToast(curT.updateDoneToastTitle, curT.updateDoneToastBody(updateInfo.version));
      setUpdateDialogOpen(false);
      return;
    }

    setUpdateStatus('updating');
    setUpdateProgress(0);
    setUpdateDlBytes(0);
    setUpdateTotalBytes(updateInfo.apkSizeBytes && updateInfo.apkSizeBytes > 0 ? updateInfo.apkSizeBytes : 0);
    setUpdateSpeedMBs('');
    cleanupUpdateListener();

    try {
      updateListenerRef.current = await TanzeelatiMedia.addListener(
        'updateDownloadProgress',
        (ev) => {
          if (ev.phase === 'downloading') {
            setUpdateProgress(Math.max(0, Math.min(100, Number(ev.progress) || 0)));
            if (typeof ev.downloadedBytes === 'number') setUpdateDlBytes(ev.downloadedBytes);
            if (typeof ev.totalBytes === 'number' && ev.totalBytes > 0) setUpdateTotalBytes(ev.totalBytes);
            if (typeof ev.speedMBs === 'string') setUpdateSpeedMBs(ev.speedMBs);
          } else if (ev.phase === 'installing') {
            setUpdateProgress(100);
            setUpdateStatus('ready_install');
          } else if (ev.phase === 'permission_required') {
            setUpdateProgress(100);
            setUpdateStatus('permission_needed');
          } else if (ev.phase === 'cancelled') {
            setUpdateProgress(0);
            setUpdateDlBytes(0);
            setUpdateTotalBytes(0);
            setUpdateSpeedMBs('');
            setUpdateStatus('available');
          } else if (ev.phase === 'error') {
            setUpdateStatus('download_error');
          }
        }
      );

      const res = await TanzeelatiMedia.downloadAndInstallUpdate({
        apkUrl: directApk,
        version: updateInfo.version,
      });

      cleanupUpdateListener();

      if (updateInfo.commitSha) {
        try {
          localStorage.setItem('tanzeelati-commit-sha', updateInfo.commitSha);
        } catch {}
      }

      if (res?.status === 'installing') {
        setUpdateProgress(100);
        setUpdateStatus('ready_install');
        triggerToast(curT.appName, curT.updateInstallingToast, 'check');
      } else if (res?.status === 'permission_required') {
        setUpdateProgress(100);
        setUpdateStatus('permission_needed');
      } else if (res?.status === 'cancelled') {
        setUpdateProgress(0);
        setUpdateDlBytes(0);
        setUpdateTotalBytes(0);
        setUpdateSpeedMBs('');
        setUpdateStatus('available');
      } else {
        setUpdateStatus('download_error');
      }
    } catch {
      cleanupUpdateListener();
      setUpdateStatus('download_error');
    }
  };

  useEffect(() => {
    checkForUpdates(false);
    return () => {
      cleanupUpdateListener();
    };
  }, []);

  // Quick local URL preview helper before server metadata arrives
  const parseVideoMetadata = (targetUrl: string, currentLang: AppLang = langRef.current): CaughtVideoInfo => {
    const lower = targetUrl.toLowerCase();
    const isEn = currentLang === 'en';
    let platform = isEn ? 'Video' : 'فيديو';
    if (lower.includes('tiktok.com')) platform = isEn ? 'TikTok' : 'تيك توك';
    else if (lower.includes('instagram.com') || lower.includes('instagr.am')) platform = isEn ? 'Instagram' : 'إنستغرام';
    else if (lower.includes('twitter.com') || lower.includes('x.com')) platform = isEn ? 'X Platform' : 'منصة X';
    else if (lower.includes('youtube.com') || lower.includes('youtu.be')) platform = isEn ? 'YouTube' : 'يوتيوب';
    else if (lower.includes('facebook.com') || lower.includes('fb.watch') || lower.includes('fb.com') || lower.includes('fb.me')) platform = isEn ? 'Facebook' : 'فيسبوك';
    else if (lower.includes('threads.')) platform = isEn ? 'Threads' : 'ثريدز';
    else if (lower.includes('reddit.com') || lower.includes('redd.it')) platform = isEn ? 'Reddit' : 'ريديت';
    else if (lower.includes('soundcloud')) platform = isEn ? 'SoundCloud' : 'ساوند كلاود';

    return {
      url: targetUrl,
      title: targetUrl.replace(/^https?:\/\/(www\.)?/, '').slice(0, 44),
      author: isEn ? 'Loading real details…' : 'جارٍ جلب التفاصيل الحقيقية…',
      duration: '—',
      platform,
    };
  };

  const fetchServerInfo = async (targetUrl: string): Promise<ServerMediaInfo | null> => {
    const cleanTarget = extractUrlFromText(targetUrl) || targetUrl.trim();
    const isNativeAndroid = Capacitor.isNativePlatform();

    // 1. On Native Android APK: resolve directly via on-device Java plugin first
    if (isNativeAndroid) {
      try {
        const nativeInfo = await TanzeelatiMedia.resolveMedia({ url: cleanTarget });
        if (nativeInfo && nativeInfo.title) {
          return nativeInfo;
        }
      } catch {}
    }

    // 2. Always fall back to backend server API (/api/info runs Facebook multi-tier + Instagram + yt-dlp + InnerTube + TikWM + FxTwitter)
    try {
      const controller = new AbortController();
      const timeoutId = setTimeout(() => controller.abort(), 22000);
      const res = await fetch(apiUrl('/api/info'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ url: cleanTarget }),
        signal: controller.signal,
      });
      clearTimeout(timeoutId);
      const ct = res.headers.get('content-type') || '';
      if (res.ok && ct.includes('application/json')) {
        const data = await res.json();
        if (data && data.title) {
          return data as ServerMediaInfo;
        }
      }
    } catch {
      // Server unreachable
    }

    // 3. CORS-enabled client-side resolver (TikTok/X/YouTube/Direct)
    return await resolveMediaClientSide(cleanTarget, langRef.current);
  };

  const resetPlaylistState = () => {
    playlistEpochRef.current += 1;
    lastResolvedPlaylistIdRef.current = '';
    setPlaylistInfo(null);
    setPlaylistLoading(false);
    setPlaylistSelectedIds(new Set());
    setPlaylistSearch('');
  };

  const fetchPlaylistInfo = async (targetUrl: string, silentToast = false): Promise<PlaylistInfo | null> => {
    const cleanTarget = extractUrlFromText(targetUrl) || targetUrl.trim();
    const detected = extractYouTubePlaylistId(cleanTarget);
    if (!detected) return null;
    const epoch = ++playlistEpochRef.current;
    lastResolvedPlaylistIdRef.current = detected.listId;
    setPlaylistLoading(true);
    let resolved: PlaylistInfo | null = null;
    try {
      if (Capacitor.isNativePlatform()) {
        try {
          const nativePl = await TanzeelatiMedia.resolvePlaylist({
            url: `https://www.youtube.com/playlist?list=${detected.listId}`,
            lang: langRef.current,
          });
          if (nativePl && Array.isArray(nativePl.items) && nativePl.items.length > 0) {
            resolved = nativePl;
          }
        } catch {}
      }
      if (!resolved) {
        const controller = new AbortController();
        const tid = setTimeout(() => controller.abort(), 25000);
        const res = await fetch(apiUrl('/api/playlist'), {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            url: `https://www.youtube.com/playlist?list=${detected.listId}`,
            lang: langRef.current,
          }),
          signal: controller.signal,
        });
        clearTimeout(tid);
        if (res.ok) {
          const data = await res.json();
          if (data && Array.isArray(data.items) && data.items.length > 0) {
            resolved = data as PlaylistInfo;
          }
        }
      }
    } catch {}
    if (epoch !== playlistEpochRef.current) return null;
    setPlaylistLoading(false);
    if (!resolved) {
      if (!silentToast) {
        const curT = UI_TEXT[langRef.current];
        triggerToast(curT.warningTitle, curT.playlistErrorBody, 'bell');
      }
      return null;
    }
    const availableIds = resolved.items.filter((it) => !it.unavailable).map((it) => it.id);
    setPlaylistInfo(resolved);
    setPlaylistSelectedIds(new Set(availableIds));
    setPlaylistSearch('');
    setCustomVideoMeta(null);
    setIsRevealed(false);
    if (!silentToast) {
      const curT = UI_TEXT[langRef.current];
      triggerToast(curT.fetchSuccessToast, curT.fetchSuccessBody(resolved.title.slice(0, 32)));
    }
    return resolved;
  };

  const openCaughtWithRealInfo = (
    targetUrl: string,
    source: 'share' | 'clipboard' = 'clipboard',
    sharedSubject?: string
  ) => {
    const cleanTarget = extractUrlFromText(targetUrl) || targetUrl.trim();
    const initial = parseVideoMetadata(cleanTarget, langRef.current);
    if (sharedSubject && sharedSubject.trim()) {
      initial.title = sharedSubject.trim();
    }
    initial.source = source;

    if (source === 'share') {
      lastShareHandledAtRef.current = Date.now();
      lastClipboardRef.current = cleanTarget;
      setUrl(cleanTarget);
    }

    setCaughtVideo(initial);
    setCaughtMode('video');
    setCaughtQuality(OPTIONS_I18N[langRef.current].video[0][0]);
    setCaughtPreviewActive(false);
    setCaughtPreviewMode('video');
    setCaughtFilenameStem('');
    setIsEditingCaughtFilename(false);
    setIsResolvingCaught(true);

    fetchServerInfo(cleanTarget)
      .then((real) => {
        if (
          !real ||
          ((real.videoOptions?.length || 0) === 0 &&
            (real.audioOptions?.length || 0) === 0 &&
            (real.imageOptions?.length || 0) === 0 &&
            (real.mediaItems?.length || 0) === 0)
        ) {
          return;
        }
        const isEn = langRef.current === 'en';
        setCaughtVideo((prev) =>
          prev && prev.url === cleanTarget
            ? {
                url: real.url,
                title: real.title,
                author: real.author,
                duration: real.duration,
                platform: isEn ? real.platformEn : real.platformAr,
                thumbnail: real.thumbnail,
                previewUrl: real.previewUrl,
                embedUrl: real.embedUrl,
                fallbackStreamUrl: real.fallbackStreamUrl,
                fallbackAudioUrl: real.fallbackAudioUrl,
                isPhotoPost: real.isPhotoPost,
                videoOptions: real.videoOptions,
                audioOptions: real.audioOptions,
                imageOptions: real.imageOptions,
                mediaItems: real.mediaItems,
                source,
              }
            : prev
        );
        setCaughtPreviewMode(real.previewUrl ? 'video' : real.embedUrl ? 'embed' : 'none');
        if (real.isPhotoPost || (real.videoOptions.length === 0 && (real.imageOptions?.length || 0) > 0)) {
          setCaughtMode('image');
          setCaughtQuality(real.imageOptions?.[0]?.key || 'img-1');
        } else if (real.videoOptions.length > 0) {
          setCaughtMode('video');
          setCaughtQuality(real.videoOptions[0].key);
        } else if (real.audioOptions.length > 0) {
          setCaughtMode('audio');
          setCaughtQuality(real.audioOptions[0].key);
        }
      })
      .finally(() => {
        setIsResolvingCaught(false);
      });
  };

  // Check clipboard safely across Capacitor Android & Web
  const checkClipboard = async (silent = true) => {
    if (silent && Date.now() - lastShareHandledAtRef.current < 4000) {
      return;
    }
    const curT = UI_TEXT[langRef.current];
    try {
      const rawText = await readClipboardSafely();
      if (!rawText) {
        if (!silent) {
          triggerToast(curT.clipboardTitle, curT.clipboardEmpty);
        }
        return;
      }

      const extracted = extractUrlFromText(rawText);
      if (extracted) {
        if (extracted !== lastClipboardRef.current) {
          lastClipboardRef.current = extracted;
          setUrl(extracted);
          openCaughtWithRealInfo(extracted, 'clipboard');
          triggerToast(
            curT.linkDetectedToast,
            curT.linkCaptured(extracted.replace(/^https?:\/\/(www\.)?/, '').slice(0, 24)),
            'clipboard'
          );
        } else if (!silent) {
          setUrl(extracted);
          openCaughtWithRealInfo(extracted, 'clipboard');
        }
      } else {
        if (!silent) {
          setUrl(rawText);
          triggerToast(curT.clipboardTitle, curT.clipboardPastedText);
        }
      }
    } catch {
      if (!silent) {
        triggerToast(curT.clipboardTitle, curT.clipboardEmpty);
      }
    }
  };

  // Monitor window focus for clipboard changes + listen for Android Share Sheet & Web Share Target
  useEffect(() => {
    const handleFocus = () => {
      checkClipboard(true);
    };
    window.addEventListener('focus', handleFocus);
    document.addEventListener('visibilitychange', handleFocus);

    // 1. Web Share Target query params (?url=... or ?text=...&title=...)
    try {
      const sp = new URLSearchParams(window.location.search);
      const sharedParam = sp.get('url') || sp.get('text') || '';
      const sharedSubject = sp.get('title') || '';
      const webSharedUrl = extractUrlFromText(sharedParam);
      if (webSharedUrl) {
        openCaughtWithRealInfo(webSharedUrl, 'share', sharedSubject);
        const cleanHref = `${window.location.pathname}${window.location.hash || ''}`;
        window.history.replaceState({}, document.title, cleanHref);
      }
    } catch {}

    // 2. Native Android ACTION_SEND Share Sheet (cold start + warm onNewIntent) + SharePopupActivity history drain + live background queue
    let shareListenerHandle: { remove: () => Promise<void> } | null = null;
    let openTabListenerHandle: { remove: () => Promise<void> } | null = null;
    let openUpdateListenerHandle: { remove: () => Promise<void> } | null = null;
    let nativeHistListenerHandle: { remove: () => Promise<void> } | null = null;
    let bgQueueListenerHandle: { remove: () => Promise<void> } | null = null;
    let prevBgCount = 0;

    const drainNativePopupHistory = () => {
      if (!Capacitor.isNativePlatform()) return;
      TanzeelatiMedia.drainPendingNativeHistory()
        .then((res) => {
          const items = Array.isArray(res?.items) ? res.items : [];
          for (const it of items) {
            if (!it?.id || !it?.n) continue;
            recordNewHistoryEntry({
              id: it.id,
              n: it.n,
              a: Boolean(it.a),
              isImage: Boolean(it.isImage),
              status: it.status || 'completed',
              errorMsg: it.errorMsg,
              formatKey: it.formatKey,
              fresh: true,
              sourceUrl: it.sourceUrl,
              platform: it.platform,
              sizeText: it.sizeText,
              thumb: it.thumb,
              savedPath: it.savedPath,
              savedUri: it.savedUri,
              mimeType: it.mimeType,
              createdAtMs: it.createdAtMs || Date.now(),
            });
          }
        })
        .catch(() => {});
    };

    const isSameBgJobs = (a: BgQueueJob[], b: BgQueueJob[]) => {
      if (a === b) return true;
      if (a.length !== b.length) return false;
      for (let i = 0; i < a.length; i += 1) {
        const x = a[i];
        const y = b[i];
        if (
          x.jobId !== y.jobId ||
          x.status !== y.status ||
          Math.floor(x.progress || 0) !== Math.floor(y.progress || 0) ||
          x.speedMBs !== y.speedMBs ||
          x.etaSec !== y.etaSec ||
          x.cancelling !== y.cancelling
        ) {
          return false;
        }
      }
      return true;
    };

    const applyBgSnapshot = (nextJobs: BgQueueJob[]) => {
      setBgJobs((prev) => (isSameBgJobs(prev, nextJobs) ? prev : nextJobs));
      if (nextJobs.length < prevBgCount) {
        drainNativePopupHistory();
      }
      prevBgCount = nextJobs.length;
    };

    const syncBgQueueSnapshot = () => {
      if (!Capacitor.isNativePlatform()) return;
      TanzeelatiMedia.getBackgroundQueueSnapshot()
        .then((res) => {
          applyBgSnapshot(Array.isArray(res?.jobs) ? res.jobs : []);
        })
        .catch(() => {});
    };

    const triggerUpdateSheetFromNotification = () => {
      setCurTab('H');
      setUpdateDialogOpen(true);
      void checkForUpdates(true);
    };

    const handleResumeOrFocus = () => {
      checkClipboard(true);
      drainNativePopupHistory();
      syncBgQueueSnapshot();
      if (Capacitor.isNativePlatform()) {
        TanzeelatiMedia.getPendingOpenTab()
          .then((res) => {
            if (res?.tab === 'S' || res?.tab === 'D' || res?.tab === 'W' || res?.tab === 'H') {
              setCurTab(res.tab);
            }
          })
          .catch(() => {});
        TanzeelatiMedia.getPendingOpenUpdate()
          .then((res) => {
            if (res?.openUpdate) {
              triggerUpdateSheetFromNotification();
            }
          })
          .catch(() => {});
      }
    };
    window.removeEventListener('focus', handleFocus);
    document.removeEventListener('visibilitychange', handleFocus);
    window.addEventListener('focus', handleResumeOrFocus);
    document.addEventListener('visibilitychange', handleResumeOrFocus);

    if (Capacitor.isNativePlatform()) {
      drainNativePopupHistory();
      syncBgQueueSnapshot();

      TanzeelatiMedia.getPendingOpenTab()
        .then((res) => {
          if (res?.tab === 'S' || res?.tab === 'D' || res?.tab === 'W' || res?.tab === 'H') {
            setCurTab(res.tab);
          }
        })
        .catch(() => {});

      TanzeelatiMedia.getPendingOpenUpdate()
        .then((res) => {
          if (res?.openUpdate) {
            triggerUpdateSheetFromNotification();
          }
        })
        .catch(() => {});

      TanzeelatiMedia.getPendingSharedUrl()
        .then((res) => {
          const clean = extractUrlFromText(res?.url);
          if (clean) {
            openCaughtWithRealInfo(clean, 'share', res?.subject);
          }
        })
        .catch(() => {});

      TanzeelatiMedia.addListener('sharedLinkReceived', (data) => {
        const clean = extractUrlFromText(data?.url);
        if (clean) {
          TanzeelatiMedia.clearPendingSharedUrl().catch(() => {});
          openCaughtWithRealInfo(clean, 'share', data?.subject);
        }
      })
        .then((handle) => {
          shareListenerHandle = handle;
        })
        .catch(() => {});

      TanzeelatiMedia.addListener('openTabRequested', (data) => {
        if (data?.tab === 'S' || data?.tab === 'D' || data?.tab === 'W' || data?.tab === 'H') {
          setCurTab(data.tab);
          syncBgQueueSnapshot();
          drainNativePopupHistory();
        }
      })
        .then((handle) => {
          openTabListenerHandle = handle;
        })
        .catch(() => {});

      TanzeelatiMedia.addListener('openUpdateRequested', () => {
        triggerUpdateSheetFromNotification();
      })
        .then((handle) => {
          openUpdateListenerHandle = handle;
        })
        .catch(() => {});

      TanzeelatiMedia.addListener('nativeHistoryAdded', (it) => {
        if (it?.id && it?.n) {
          recordNewHistoryEntry({
            id: it.id,
            n: it.n,
            a: Boolean(it.a),
            isImage: Boolean(it.isImage),
            status: it.status || 'completed',
            errorMsg: it.errorMsg,
            formatKey: it.formatKey,
            fresh: true,
            sourceUrl: it.sourceUrl,
            platform: it.platform,
            sizeText: it.sizeText,
            thumb: it.thumb,
            createdAtMs: it.createdAtMs || Date.now(),
          });
        }
      })
        .then((handle) => {
          nativeHistListenerHandle = handle;
        })
        .catch(() => {});

      TanzeelatiMedia.addListener('bgQueueUpdated', (data) => {
        applyBgSnapshot(Array.isArray(data?.jobs) ? data.jobs : []);
      })
        .then((handle) => {
          bgQueueListenerHandle = handle;
        })
        .catch(() => {});
    }

    return () => {
      window.removeEventListener('focus', handleResumeOrFocus);
      document.removeEventListener('visibilitychange', handleResumeOrFocus);
      shareListenerHandle?.remove().catch(() => {});
      openTabListenerHandle?.remove().catch(() => {});
      openUpdateListenerHandle?.remove().catch(() => {});
      nativeHistListenerHandle?.remove().catch(() => {});
      bgQueueListenerHandle?.remove().catch(() => {});
    };
  }, []);

  // Poll native background queue periodically while active or viewing Downloads tab so progress stays live
  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return;
    if (curTab !== 'S' && bgJobs.length === 0) return;
    let cancelled = false;
    const poll = () => {
      if (cancelled) return;
      TanzeelatiMedia.getBackgroundQueueSnapshot()
        .then((res) => {
          if (cancelled) return;
          const next = Array.isArray(res?.jobs) ? res.jobs : [];
          setBgJobs((prev) => {
            if (next.length < prev.length) {
              TanzeelatiMedia.drainPendingNativeHistory()
                .then((hRes) => {
                  const items = Array.isArray(hRes?.items) ? hRes.items : [];
                  for (const it of items) {
                    if (!it?.id || !it?.n) continue;
                    recordNewHistoryEntry({
                      id: it.id,
                      n: it.n,
                      a: Boolean(it.a),
                      isImage: Boolean(it.isImage),
                      status: it.status || 'completed',
                      errorMsg: it.errorMsg,
                      formatKey: it.formatKey,
                      fresh: true,
                      sourceUrl: it.sourceUrl,
                      platform: it.platform,
                      sizeText: it.sizeText,
                      thumb: it.thumb,
                      savedPath: it.savedPath,
                      savedUri: it.savedUri,
                      mimeType: it.mimeType,
                      createdAtMs: it.createdAtMs || Date.now(),
                    });
                  }
                })
                .catch(() => {});
            }
            if (prev.length === next.length) {
              let same = true;
              for (let i = 0; i < prev.length; i += 1) {
                const a = prev[i];
                const b = next[i];
                if (
                  a.jobId !== b.jobId ||
                  a.status !== b.status ||
                  Math.floor(a.progress || 0) !== Math.floor(b.progress || 0) ||
                  a.speedMBs !== b.speedMBs ||
                  a.etaSec !== b.etaSec ||
                  a.cancelling !== b.cancelling
                ) {
                  same = false;
                  break;
                }
              }
              if (same) return prev;
            }
            return next;
          });
        })
        .catch(() => {});
    };
    const iv = window.setInterval(poll, 700);
    return () => {
      cancelled = true;
      window.clearInterval(iv);
    };
  }, [curTab, bgJobs.length > 0]);

  // Load Google fonts reliably (IBM Plex Sans Arabic is pre-bundled offline; other fonts fetch once per session)
  const loadedFontsRef = useRef<Record<string, boolean>>({ 'IBM Plex Sans Arabic': true });
  const loadedGroupsRef = useRef<Record<string, boolean>>({});

  const fontQuerySpec = (fontName: string) =>
    'family=' +
    encodeURIComponent(fontName).replace(/%20/g, '+') +
    (ONE.has(fontName) ? '' : ':wght@400;600;700');

  const loadFont = (fontName: string) => {
    if (!fontName || fontName === 'IBM Plex Sans Arabic' || loadedFontsRef.current[fontName]) return;
    loadedFontsRef.current[fontName] = true;
    const link = document.createElement('link');
    link.rel = 'stylesheet';
    link.href = `https://fonts.googleapis.com/css2?${fontQuerySpec(fontName)}&display=swap`;
    document.head.appendChild(link);
  };

  const loadFontGroup = (groupKey: string, fonts: string[]) => {
    if (loadedGroupsRef.current[groupKey]) return;
    loadedGroupsRef.current[groupKey] = true;
    fonts.forEach((f) => {
      loadedFontsRef.current[f] = true;
    });
    const query = fonts.map(fontQuerySpec).join('&');
    const link = document.createElement('link');
    link.rel = 'stylesheet';
    link.href = `https://fonts.googleapis.com/css2?${query}&display=swap`;
    document.head.appendChild(link);
  };

  // Sync fonts to root CSS variables
  useEffect(() => {
    if (fontFamily) {
      loadFont(fontFamily);
      document.documentElement.style.setProperty(
        '--ff',
        `"${fontFamily}", system-ui, -apple-system, "Segoe UI", Tahoma, sans-serif`
      );
    } else {
      document.documentElement.style.removeProperty('--ff');
    }
    document.documentElement.style.setProperty('--zs', String(fontSizeScale));
    try {
      localStorage.setItem('font-v1', JSON.stringify({ f: fontFamily, s: fontSizeScale }));
    } catch {}
  }, [fontFamily, fontSizeScale]);

  // Sync Theme
  const isDarkNow = () => {
    if (theme === 'dark') return true;
    if (theme === 'light') return false;
    return window.matchMedia('(prefers-color-scheme: dark)').matches;
  };

  useEffect(() => {
    const root = document.documentElement;
    if (theme === 'auto') {
      delete root.dataset.theme;
    } else {
      root.dataset.theme = theme;
    }
    try {
      localStorage.setItem('tanzeelati-theme', theme);
    } catch {}
  }, [theme]);

  // Sync Accent Color (persisted across sessions; works reliably in both Light and Dark mode)
  useEffect(() => {
    const root = document.documentElement;
    const color = ACC_LABELS[accKey]?.color || ACC_LABELS.green.color;
    root.dataset.acc = accKey;
    root.style.setProperty('--ab', color);
    try {
      localStorage.setItem('tanzeelati-acc', accKey);
    } catch {}
  }, [accKey]);

  // Keep native Android UI prefs aligned so SharePopupActivity mirrors theme, language, and accent
  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return;
    void TanzeelatiMedia.syncUiPrefs({ lang, theme, accKey }).catch(() => {});
  }, [lang, theme, accKey]);

  // Sync Tab Dock Position
  useEffect(() => {
    const root = document.documentElement;
    if (dockPos === 'top') {
      root.dataset.dock = 'top';
    } else {
      delete root.dataset.dock;
    }
    try {
      localStorage.setItem('tanzeelati-dock', dockPos);
    } catch {}
  }, [dockPos]);

  // WhatsApp Statuses Loaders & Savers
  const loadWhatsAppStatusesNative = async () => {
    if (!Capacitor.isNativePlatform()) return;
    setWaLoading(true);
    try {
      const accessRes = await TanzeelatiMedia.checkWhatsAppAccess();
      if (!accessRes?.hasAccess) {
        setWaHasAccess(false);
        setWaItems([]);
        return;
      }
      setWaHasAccess(true);
      const listRes = await TanzeelatiMedia.listWhatsAppStatuses();
      setWaItems(Array.isArray(listRes?.items) ? listRes.items : []);
    } catch {
      const curT = UI_TEXT[langRef.current];
      triggerToast(curT.warningTitle, curT.waAccessErrorBody, 'bell');
    } finally {
      setWaLoading(false);
    }
  };

  const handleConnectWhatsAppNative = async (appType: 'whatsapp' | 'business' = 'whatsapp') => {
    if (!Capacitor.isNativePlatform()) return;
    setWaLoading(true);
    try {
      const res = await TanzeelatiMedia.requestWhatsAppFolderAccess({ appType });
      if (res?.hasAccess) {
        setWaHasAccess(true);
        setWaItems(Array.isArray(res.items) ? res.items : []);
      } else {
        const curT = UI_TEXT[langRef.current];
        triggerToast(curT.warningTitle, curT.waAccessErrorBody, 'bell');
      }
    } catch {
      const curT = UI_TEXT[langRef.current];
      triggerToast(curT.warningTitle, curT.waAccessErrorBody, 'bell');
    } finally {
      setWaLoading(false);
    }
  };

  const processSelectedWebStatusFiles = (files: File[]) => {
    waObjectUrlsRef.current.forEach((u) => {
      try {
        URL.revokeObjectURL(u);
      } catch {}
    });
    waObjectUrlsRef.current = [];

    const validExt = /\.(jpg|jpeg|png|webp|mp4|mkv|3gp|webm)$/i;
    const vidExt = /\.(mp4|mkv|3gp|webm)$/i;
    const mapped: WhatsAppStatusItem[] = [];

    for (const file of files) {
      if (!file || file.size <= 0) continue;
      if (file.name.startsWith('.') || !validExt.test(file.name)) continue;
      const isVid = vidExt.test(file.name) || file.type.startsWith('video/');
      const objUrl = URL.createObjectURL(file);
      waObjectUrlsRef.current.push(objUrl);
      mapped.push({
        id: `web_${file.name}_${file.size}_${file.lastModified}`,
        name: file.name,
        uri: objUrl,
        isVideo: isVid,
        mimeType: file.type || (isVid ? 'video/mp4' : 'image/jpeg'),
        sizeBytes: file.size,
        sizeText: formatClientBytes(file.size, true),
        modifiedMs: file.lastModified || Date.now(),
        thumbPath: isVid ? undefined : objUrl,
        sourceApp: 'WhatsApp',
        webFile: file,
      });
    }
    mapped.sort((a, b) => b.modifiedMs - a.modifiedMs);
    setWaHasAccess(true);
    setWaItems(mapped);
  };

  const handlePickWebWhatsAppFolder = async () => {
    const win = window as any;
    const isStatusFolder = (name: string) => {
      const n = name.trim().toLowerCase();
      return n === '.statuses' || n === 'statuses';
    };
    const shouldDescendDir = (name: string) => {
      const n = name.trim().toLowerCase();
      return (
        n === 'android' ||
        n === 'media' ||
        n === 'com.whatsapp' ||
        n === 'com.whatsapp.w4b' ||
        n === 'com.gbwhatsapp' ||
        n === 'whatsapp' ||
        n === 'whatsapp business' ||
        n === 'gbwhatsapp' ||
        n === '.statuses' ||
        n === 'statuses'
      );
    };

    if (typeof win.showDirectoryPicker === 'function') {
      try {
        setWaLoading(true);
        const dirHandle = await win.showDirectoryPicker({ mode: 'read' });
        const collected: File[] = [];
        const walk = async (handle: any, insideStatuses: boolean, depth: number) => {
          if (depth > 5) return;
          for await (const entry of handle.values()) {
            if (entry.kind === 'file') {
              if (insideStatuses || depth === 0) {
                const f = await entry.getFile();
                collected.push(f);
              }
            } else if (entry.kind === 'directory') {
              const name = String(entry.name || '');
              const nextIsStatus = insideStatuses || isStatusFolder(name);
              if (nextIsStatus || shouldDescendDir(name)) {
                await walk(entry, nextIsStatus, depth + 1);
              }
            }
          }
        };
        await walk(dirHandle, isStatusFolder(String(dirHandle?.name || '')), 0);
        processSelectedWebStatusFiles(collected);
        return;
      } catch (err: any) {
        if (err?.name === 'AbortError') return;
      } finally {
        setWaLoading(false);
      }
    }
    waWebInputRef.current?.click();
  };

  const saveSingleWhatsAppStatus = async (item: WhatsAppStatusItem, forceEnableVideo = false): Promise<boolean> => {
    const curT = UI_TEXT[langRef.current];
    if (item.isVideo && !waIncludeVideos && !forceEnableVideo) {
      setWaVideoPromptItem(item);
      return false;
    }

    setWaSavingId(item.id);
    try {
      const saveFilename = item.name.startsWith('WA_') ? item.name : `WA_Status_${item.name}`;
      if (Capacitor.isNativePlatform()) {
        const res = await TanzeelatiMedia.saveWhatsAppStatus({
          uri: item.uri,
          filename: saveFilename,
          mimeType: item.mimeType,
        });
        setWaSavedIds((prev) => ({ ...prev, [item.id]: true }));
        recordNewHistoryEntry({
          id: uid(),
          n: res.filename || saveFilename,
          a: false,
          fresh: true,
          platform: item.sourceApp || 'WhatsApp',
          sizeText: item.sizeText,
          thumb: item.thumbPath ? Capacitor.convertFileSrc(item.thumbPath) : undefined,
          createdAtMs: Date.now(),
        });
        return true;
      } else {
        const dlUrl = item.webFile ? URL.createObjectURL(item.webFile) : item.uri;
        const a = document.createElement('a');
        a.href = dlUrl;
        a.download = saveFilename;
        a.style.display = 'none';
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        if (item.webFile) {
          setTimeout(() => URL.revokeObjectURL(dlUrl), 30000);
        }
        setWaSavedIds((prev) => ({ ...prev, [item.id]: true }));
        recordNewHistoryEntry({
          id: uid(),
          n: saveFilename,
          a: false,
          fresh: true,
          platform: item.sourceApp || 'WhatsApp',
          sizeText: item.sizeText,
          createdAtMs: Date.now(),
        });
        return true;
      }
    } catch {
      triggerToast(curT.warningTitle, curT.waSaveErrorBody, 'bell');
      return false;
    } finally {
      setWaSavingId((prev) => (prev === item.id ? null : prev));
    }
  };

  const executeBatchSaveWhatsApp = async (includeVideos: boolean) => {
    const curT = UI_TEXT[langRef.current];
    const targets = waItems.filter((it) => includeVideos || !it.isVideo);
    if (targets.length === 0) return;

    setWaBatchDialogOpen(false);
    setWaBatchProgress({ done: 0, total: targets.length });
    let savedCount = 0;

    for (let i = 0; i < targets.length; i++) {
      const ok = await saveSingleWhatsAppStatus(targets[i], includeVideos);
      if (ok) savedCount++;
      setWaBatchProgress({ done: i + 1, total: targets.length });
    }

    setWaBatchProgress(null);
    if (savedCount > 0) {
      triggerToast(curT.completedToastTitle, curT.waSavedBatchToast(savedCount));
    }
  };

  const handleBatchSaveClick = () => {
    const hasVideos = waItems.some((it) => it.isVideo);
    if (hasVideos) {
      setWaBatchDialogOpen(true);
    } else {
      void executeBatchSaveWhatsApp(false);
    }
  };

  const openWhatsAppPreview = async (item: WhatsAppStatusItem) => {
    if (!Capacitor.isNativePlatform()) {
      setWaPreviewItem({ ...item, resolvedPreviewUrl: item.uri });
      return;
    }
    if (!item.isVideo && item.uri.startsWith('file://')) {
      setWaPreviewItem({ ...item, resolvedPreviewUrl: Capacitor.convertFileSrc(item.uri) });
      return;
    }
    setWaPreviewItem({
      ...item,
      resolvedPreviewUrl: item.thumbPath ? Capacitor.convertFileSrc(item.thumbPath) : undefined,
    });
    try {
      const pv = await TanzeelatiMedia.prepareWhatsAppPreview({ uri: item.uri, name: item.name });
      if (pv?.previewPath) {
        const src = Capacitor.convertFileSrc(pv.previewPath);
        setWaPreviewItem((prev) => (prev && prev.id === item.id ? { ...prev, resolvedPreviewUrl: src } : prev));
      }
    } catch {}
  };

  const handlePauseBgJob = (jobId: string) => {
    if (!Capacitor.isNativePlatform()) {
      setBgJobs((prev) => prev.map((j) => (j.jobId === jobId ? { ...j, status: 'paused' } : j)));
      fetch(apiUrl(`/api/download/pause/${jobId}`), { method: 'POST' })
        .then(() => {
          const curT = UI_TEXT[langRef.current];
          triggerToast(curT.appName, curT.bgPausedToast, 'bell');
        })
        .catch(() => {});
      return;
    }
    setBgJobs((prev) => prev.map((j) => (j.jobId === jobId ? { ...j, status: 'paused' } : j)));
    TanzeelatiMedia.pauseBackgroundDownload({ jobId })
      .then(() => {
        const curT = UI_TEXT[langRef.current];
        triggerToast(curT.appName, curT.bgPausedToast, 'bell');
        return TanzeelatiMedia.getBackgroundQueueSnapshot();
      })
      .then((res) => {
        if (res) setBgJobs(Array.isArray(res.jobs) ? res.jobs : []);
      })
      .catch(() => {});
  };

  const handleResumeBgJob = (jobId: string) => {
    if (!Capacitor.isNativePlatform()) {
      setBgJobs((prev) => prev.map((j) => (j.jobId === jobId ? { ...j, status: 'downloading' } : j)));
      fetch(apiUrl(`/api/download/resume/${jobId}`), { method: 'POST' })
        .then(() => {
          const curT = UI_TEXT[langRef.current];
          triggerToast(curT.appName, curT.bgResumedToast, 'check');
        })
        .catch(() => {});
      return;
    }
    setBgJobs((prev) => prev.map((j) => (j.jobId === jobId ? { ...j, status: 'downloading' } : j)));
    TanzeelatiMedia.resumeBackgroundDownload({ jobId })
      .then(() => {
        const curT = UI_TEXT[langRef.current];
        triggerToast(curT.appName, curT.bgResumedToast, 'check');
        return TanzeelatiMedia.getBackgroundQueueSnapshot();
      })
      .then((res) => {
        if (res) setBgJobs(Array.isArray(res.jobs) ? res.jobs : []);
      })
      .catch(() => {});
  };

  const handleCancelBgJob = (jobId: string) => {
    if (!Capacitor.isNativePlatform()) {
      const iv = webBgTimersRef.current.get(jobId);
      if (iv) {
        window.clearInterval(iv);
        webBgTimersRef.current.delete(jobId);
        webBgActiveCountRef.current = Math.max(0, webBgActiveCountRef.current - 1);
      }
      setBgJobs((prev) => prev.filter((j) => j.jobId !== jobId));
      fetch(apiUrl(`/api/download/cancel/${jobId}`), { method: 'POST' }).catch(() => {});
      const curT = UI_TEXT[langRef.current];
      triggerToast(curT.appName, curT.bgCancelledToast, 'bell');
      window.setTimeout(() => dispatchParallelQueueSlots(), 120);
      return;
    }
    setBgJobs((prev) => prev.map((j) => (j.jobId === jobId ? { ...j, cancelling: true } : j)));
    TanzeelatiMedia.cancelBackgroundDownload({ jobId })
      .then(() => {
        const curT = UI_TEXT[langRef.current];
        triggerToast(curT.appName, curT.bgCancelledToast, 'bell');
        return TanzeelatiMedia.getBackgroundQueueSnapshot();
      })
      .then((res) => {
        if (res) setBgJobs(Array.isArray(res.jobs) ? res.jobs : []);
      })
      .catch(() => {});
  };

  // Tab Switcher with Direction
  const switchTab = (nextTab: 'D' | 'W' | 'S' | 'H') => {
    if (nextTab === curTab) return;
    const tabOrder = ['D', 'S', 'W', 'H'];
    const isForward = tabOrder.indexOf(nextTab) > tabOrder.indexOf(curTab);
    const dir = lang === 'ar' ? (isForward ? 'in-l' : 'in-r') : isForward ? 'in-r' : 'in-l';
    setTabDirection(dir);
    setOpenHistMenuId(null);
    setCurTab(nextTab);
    if (nextTab === 'H') setHSub(null);
    if (nextTab === 'S' && Capacitor.isNativePlatform()) {
      TanzeelatiMedia.getBackgroundQueueSnapshot()
        .then((res) => setBgJobs(Array.isArray(res?.jobs) ? res.jobs : []))
        .catch(() => {});
      TanzeelatiMedia.drainPendingNativeHistory()
        .then((res) => {
          const items = Array.isArray(res?.items) ? res.items : [];
          for (const it of items) {
            if (!it?.id || !it?.n) continue;
            recordNewHistoryEntry({
              id: it.id,
              n: it.n,
              a: Boolean(it.a),
              isImage: Boolean(it.isImage),
              status: it.status || 'completed',
              errorMsg: it.errorMsg,
              formatKey: it.formatKey,
              fresh: true,
              sourceUrl: it.sourceUrl,
              platform: it.platform,
              sizeText: it.sizeText,
              thumb: it.thumb,
              savedPath: it.savedPath,
              savedUri: it.savedUri,
              mimeType: it.mimeType,
              createdAtMs: it.createdAtMs || Date.now(),
            });
          }
        })
        .catch(() => {});
    }
    if (nextTab === 'W' && Capacitor.isNativePlatform() && waItems.length === 0 && !waLoading) {
      void loadWhatsAppStatusesNative();
    }
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  // Share App & Copy Developer Email (matches Injazati More tab cards)
  const getAppShareInfo = () => {
    const shareUrl = DIRECT_APK_DOWNLOAD_URL;
    const shareTitle = t.appName;
    const shareText = t.shareApkText;
    return { shareUrl, shareTitle, shareText };
  };

  const handleShareApp = async () => {
    const { shareUrl, shareTitle, shareText } = getAppShareInfo();

    if (Capacitor.isNativePlatform()) {
      try {
        await TanzeelatiMedia.shareAppLink({
          title: shareTitle,
          text: shareText,
          url: shareUrl,
          chooserTitle: t.shareBtn,
        });
        return;
      } catch {
        // Fall through to web share / custom apps sheet
      }
    }

    if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
      try {
        await navigator.share({ title: shareTitle, text: shareText, url: shareUrl });
        triggerToast(t.shareSuccessToast, t.appName);
        return;
      } catch (err: any) {
        if (err?.name === 'AbortError') return;
      }
    }

    setShareSheetOpen(true);
  };

  const handleCopyDevEmail = async () => {
    const copied = await writeClipboardSafely(t.feedbackEmail);
    if (copied) {
      triggerToast(t.emailCopiedTitle, t.emailCopiedBody);
    } else {
      triggerToast(t.emailCopiedTitle, t.feedbackEmail);
    }
  };

  // Document-level Swipe Navigation (RTL & LTR aware)
  const curTabRef = useRef(curTab);
  curTabRef.current = curTab;
  const switchTabRef = useRef(switchTab);
  switchTabRef.current = switchTab;

  useEffect(() => {
    let sx: number | null = null;
    let sy = 0;
    let startTarget: Element | null = null;
    let ok = true;
    const hScroll = (start: Element | null) => {
      let cur = start as HTMLElement | null;
      while (cur && cur !== document.body) {
        if (cur.scrollWidth > cur.clientWidth + 2) {
          const cs = window.getComputedStyle(cur);
          if (cs.overflowX === 'auto' || cs.overflowX === 'scroll') {
            return true;
          }
        }
        cur = cur.parentElement;
      }
      return false;
    };
    const onStart = (e: TouchEvent) => {
      const targetEl = e.target as HTMLElement | null;
      startTarget = targetEl;
      ok = !(
        targetEl?.closest &&
        targetEl.closest('input,textarea,select,.sheet-container,.sheet-backdrop,.dlg-backdrop,.upd-sheet,.onb-overlay,.tour-overlay')
      );
      sx = e.touches[0].clientX;
      sy = e.touches[0].clientY;
    };
    const onEnd = (e: TouchEvent) => {
      if (sx === null) return;
      const dx = e.changedTouches[0].clientX - sx;
      const dy = e.changedTouches[0].clientY - sy;
      const el = startTarget;
      sx = null;
      startTarget = null;
      if (!ok || Math.abs(dx) < 50 || Math.abs(dx) < Math.abs(dy) * 1.3) return;
      if (hScroll(el)) return;
      const order = ['D', 'S', 'W', 'H'] as const;
      const i = order.indexOf(curTabRef.current);
      const forward = langRef.current === 'en' ? dx < 0 : dx > 0;
      const next = order[i + (forward ? 1 : -1)];
      if (next) switchTabRef.current(next);
    };
    document.addEventListener('touchstart', onStart, { passive: true });
    document.addEventListener('touchend', onEnd, { passive: true });
    return () => {
      document.removeEventListener('touchstart', onStart);
      document.removeEventListener('touchend', onEnd);
    };
  }, []);

  // Active quality options (strictly from resolved media metadata — never show dummy options without a link)
  const activeQualityList = (): [string, string, string, string][] => {
    const primary =
      mode === 'image'
        ? customVideoMeta?.imageOptions
        : mode === 'video'
          ? customVideoMeta?.videoOptions
          : customVideoMeta?.audioOptions;
    const secondary =
      mode === 'image'
        ? customVideoMeta?.videoOptions?.length
          ? customVideoMeta.videoOptions
          : customVideoMeta?.audioOptions
        : mode === 'video'
          ? customVideoMeta?.audioOptions?.length
            ? customVideoMeta.audioOptions
            : customVideoMeta?.imageOptions
          : customVideoMeta?.videoOptions?.length
            ? customVideoMeta.videoOptions
            : customVideoMeta?.imageOptions;
    const serverList = primary && primary.length > 0 ? primary : secondary;
    if (serverList && serverList.length > 0) {
      return serverList.map((o) => [
        o.key,
        lang === 'ar' ? o.labelAr : o.labelEn,
        lang === 'ar' ? o.descAr : o.descEn,
        o.sizeText,
      ]);
    }
    return [];
  };

  // Quality label & selected option lookup
  const getQualityTuple = (val: string): [string, string, string, string] => {
    const opts = activeQualityList();
    if (opts.length > 0) {
      return opts.find((o) => o[0] === val) || opts[0];
    }
    return OPTIONS[mode].find((o) => o[0] === val) || OPTIONS[mode][0];
  };

  const getQualityLabel = (val: string) => getQualityTuple(val)[1];

  const pickPreferredQualityKey = (
    targetMode: 'video' | 'audio' | 'image',
    keys: string[]
  ): string => {
    if (!keys.length) return '';
    if (targetMode === 'image') return keys[0];
    const saved = (targetMode === 'audio' ? lastAudioQRef.current : lastVideoQRef.current).trim();
    if (!saved) return keys[0];
    if (keys.includes(saved)) return saved;
    if (targetMode === 'video') {
      const targetH = /^\d+$/.test(saved) ? parseInt(saved, 10) : NaN;
      if (Number.isFinite(targetH) && targetH > 0) {
        const numeric = keys
          .filter((k) => /^\d+$/.test(k))
          .map((k) => ({ k, h: parseInt(k, 10) }))
          .sort((a, b) => b.h - a.h);
        if (numeric.length > 0) {
          const bestLe = numeric.find((x) => x.h <= targetH);
          if (bestLe) {
            if (targetH >= 720 && bestLe.h < 720 && keys.includes('best')) return 'best';
            return bestLe.k;
          }
          return numeric[numeric.length - 1].k;
        }
      }
    }
    return keys[0];
  };

  // Mode Change
  const handleModeChange = (newMode: 'video' | 'audio' | 'image') => {
    setMode(newMode);
    const serverList =
      newMode === 'image'
        ? customVideoMeta?.imageOptions
        : newMode === 'video'
          ? customVideoMeta?.videoOptions
          : customVideoMeta?.audioOptions;
    if (serverList && serverList.length > 0) {
      setQv(pickPreferredQualityKey(newMode, serverList.map((o) => o.key)));
    } else {
      setQv(pickPreferredQualityKey(newMode, OPTIONS[newMode].map((o) => o[0])));
    }
  };

  const isDownloadableUrlCandidate = (raw: string): boolean => {
    const trimmed = raw.trim();
    if (!trimmed) return false;
    if (extractUrlFromText(trimmed)) return true;
    try {
      const parsed = new URL(trimmed);
      return (parsed.protocol === 'http:' || parsed.protocol === 'https:') && parsed.hostname.includes('.');
    } catch {
      return false;
    }
  };

  const applyResolvedMetaToComposer = (info: ServerMediaInfo, silentToast = false) => {
    setUrl(info.url);
    lastAutoResolvedUrlRef.current = info.url;
    setCustomVideoMeta({
      title: info.title,
      author: info.author,
      duration: info.duration,
      thumbnail: info.thumbnail,
      previewUrl: info.previewUrl,
      embedUrl: info.embedUrl,
      resolvedUrl: info.url,
      fallbackStreamUrl: info.fallbackStreamUrl,
      fallbackAudioUrl: info.fallbackAudioUrl,
      isPhotoPost: info.isPhotoPost,
      videoOptions: info.videoOptions,
      audioOptions: info.audioOptions,
      imageOptions: info.imageOptions,
      mediaItems: info.mediaItems,
    });
    setCustomFilenameStem('');
    setIsEditingFilename(false);
    setMainPreviewMode(info.previewUrl ? 'video' : info.embedUrl ? 'embed' : 'none');

    const hasVid = (info.videoOptions?.length || 0) > 0;
    const hasAud = (info.audioOptions?.length || 0) > 0;
    const hasImg = (info.imageOptions?.length || 0) > 0;
    let nextMode: 'video' | 'audio' | 'image' = mode;
    if (info.isPhotoPost || (!hasVid && !hasAud && hasImg)) {
      nextMode = 'image';
      setMode('image');
    } else if (nextMode === 'image' && !hasImg) {
      nextMode = hasVid ? 'video' : 'audio';
      setMode(nextMode);
    } else if (nextMode === 'video' && !hasVid) {
      nextMode = hasAud ? 'audio' : hasImg ? 'image' : 'video';
      setMode(nextMode);
    } else if (nextMode === 'audio' && !hasAud) {
      nextMode = hasVid ? 'video' : hasImg ? 'image' : 'audio';
      setMode(nextMode);
    }
    const list =
      nextMode === 'image'
        ? info.imageOptions
        : nextMode === 'video'
          ? info.videoOptions
          : info.audioOptions;
    if (list && list.length > 0) {
      setQv(pickPreferredQualityKey(nextMode, list.map((o) => o.key)));
    }
    setIsRevealed(true);
    if (!silentToast) {
      const curT = UI_TEXT[langRef.current];
      triggerToast(curT.fetchSuccessToast, curT.fetchSuccessBody(info.title.slice(0, 32)));
    }
  };

  const handleUrlInputChange = (nextVal: string) => {
    setUrl(nextVal);
    const cleanNext = extractUrlFromText(nextVal) || nextVal.trim();
    if (customVideoMeta && customVideoMeta.resolvedUrl !== cleanNext) {
      setCustomVideoMeta(null);
      setCustomFilenameStem('');
      setIsEditingFilename(false);
      setMainPreviewActive(false);
      setMainPreviewMode('video');
      setIsRevealed(false);
    }
    const nextPl = extractYouTubePlaylistId(cleanNext);
    if (playlistInfo && (!nextPl || nextPl.listId !== playlistInfo.playlistId)) {
      resetPlaylistState();
    }
  };

  // Debounced auto-resolve whenever a valid link is entered/pasted so quality options & sizes appear automatically
  useEffect(() => {
    if (autoResolveTimerRef.current) {
      clearTimeout(autoResolveTimerRef.current);
      autoResolveTimerRef.current = null;
    }
    const raw = url.trim();
    if (!raw || !isDownloadableUrlCandidate(raw)) {
      lastAutoResolvedUrlRef.current = '';
      if (customVideoMeta !== null) {
        setCustomVideoMeta(null);
        setCustomFilenameStem('');
        setIsEditingFilename(false);
        setMainPreviewActive(false);
        setMainPreviewMode('video');
        setIsRevealed(false);
      }
      if (playlistInfo !== null || playlistLoading) {
        resetPlaylistState();
      }
      return;
    }
    const cleanTarget = extractUrlFromText(raw) || raw;
    const plDetected = extractYouTubePlaylistId(cleanTarget);
    if (plDetected?.isDedicatedPlaylist) {
      if (
        (playlistInfo && playlistInfo.playlistId === plDetected.listId) ||
        lastResolvedPlaylistIdRef.current === plDetected.listId
      ) {
        return;
      }
      autoResolveTimerRef.current = window.setTimeout(async () => {
        setIsFetching(true);
        try {
          await fetchPlaylistInfo(cleanTarget, true);
        } finally {
          setIsFetching(false);
        }
      }, 450);
      return () => {
        if (autoResolveTimerRef.current) {
          clearTimeout(autoResolveTimerRef.current);
          autoResolveTimerRef.current = null;
        }
      };
    }
    if (
      (customVideoMeta && customVideoMeta.resolvedUrl === cleanTarget) ||
      lastAutoResolvedUrlRef.current === cleanTarget
    ) {
      return;
    }

    autoResolveTimerRef.current = window.setTimeout(async () => {
      const epoch = ++resolveEpochRef.current;
      lastAutoResolvedUrlRef.current = cleanTarget;
      setIsFetching(true);
      try {
        const info = await fetchServerInfo(cleanTarget);
        if (epoch !== resolveEpochRef.current) return;
        const latestClean = extractUrlFromText(url) || url.trim();
        if (info && (latestClean === cleanTarget || cleanTarget === info.url)) {
          applyResolvedMetaToComposer(info, true);
        }
      } finally {
        if (epoch === resolveEpochRef.current) {
          setIsFetching(false);
        }
      }
    }, 450);

    return () => {
      if (autoResolveTimerRef.current) {
        clearTimeout(autoResolveTimerRef.current);
        autoResolveTimerRef.current = null;
      }
    };
  }, [url]);

  // Handle real URL fetch via /api/info with automatic client-side fallback
  const handleFetch = async () => {
    const raw = url.trim();
    if (!raw) {
      triggerToast(t.warningTitle, t.pasteUrlFirst, 'bell');
      document.getElementById('url')?.focus();
      return;
    }
    const cleanUrl = extractUrlFromText(raw) || raw;
    setUrl(cleanUrl);
    const plDetected = extractYouTubePlaylistId(cleanUrl);
    if (plDetected?.isDedicatedPlaylist) {
      setMainPreviewActive(false);
      setIsFetching(true);
      await fetchPlaylistInfo(cleanUrl, false);
      setIsFetching(false);
      return;
    }
    lastAutoResolvedUrlRef.current = cleanUrl;
    const epoch = ++resolveEpochRef.current;

    setMainPreviewActive(false);
    setMainPreviewMode('video');
    setIsFetching(true);
    const info = await fetchServerInfo(cleanUrl);
    if (epoch !== resolveEpochRef.current) return;
    setIsFetching(false);

    if (
      !info ||
      ((info.videoOptions?.length || 0) === 0 &&
        (info.audioOptions?.length || 0) === 0 &&
        (info.imageOptions?.length || 0) === 0 &&
        (info.mediaItems?.length || 0) === 0)
    ) {
      setCustomVideoMeta(null);
      setIsRevealed(false);
      triggerToast(t.warningTitle, t.fetchErrorBody, 'bell');
      return;
    }

    applyResolvedMetaToComposer(info, false);
  };

  // Trigger real browser/device download of completed server file
  const triggerDeviceSave = (jobId: string, filename: string) => {
    const downloadEndpoint = apiUrl(`/api/download/file/${jobId}`);
    const a = document.createElement('a');
    a.href = downloadEndpoint;
    a.download = filename;
    a.style.display = 'none';
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
  };

  const runClientDirectDownload = async (
    params: {
      directMediaUrl: string;
      cleanTarget: string;
      isAudio: boolean;
      formatKey: string;
      effectiveTitle: string;
      filename: string;
      selectedSizeText?: string;
      thumbnail?: string;
      meta?: {
        title: string;
        author: string;
        duration: string;
        thumbnail?: string;
        resolvedUrl?: string;
        videoOptions?: ServerFormatOption[];
        audioOptions?: ServerFormatOption[];
      } | null;
      customStem?: string;
      chunks?: Uint8Array[];
      receivedBytes?: number;
      totalBytes?: number;
      upstreamCt?: string;
    },
    resume = false
  ) => {
    const {
      directMediaUrl,
      cleanTarget,
      isAudio,
      formatKey,
      effectiveTitle,
      filename,
      selectedSizeText,
      thumbnail,
      meta,
      customStem,
    } = params;
    const safeTitle = sanitizeBaseFilename(effectiveTitle);
    const controller = new AbortController();
    const chunks = resume && params.chunks ? params.chunks : [];
    let received = resume && typeof params.receivedBytes === 'number' ? params.receivedBytes : 0;
    let total = resume && typeof params.totalBytes === 'number' ? params.totalBytes : 0;
    let upstreamCt = resume && params.upstreamCt ? params.upstreamCt : '';
    clientActionRef.current = 'none';

    const jobId = activeSessionRef.current?.jobId || `cli_${Date.now().toString(36)}`;
    activeJobIdRef.current = jobId;
    activeSessionRef.current = {
      engine: 'client',
      jobId,
      targetUrl: cleanTarget,
      isAudio,
      formatKey,
      meta,
      customStem,
      filename,
      selectedSizeText,
      directMediaUrl,
      chunks,
      receivedBytes: received,
      totalBytes: total,
      upstreamCt,
      abortController: controller,
    };

    try {
      const fetchHeaders: Record<string, string> = {};
      if (resume && received > 0) {
        fetchHeaders.Range = `bytes=${received}-`;
      }
      let res = await fetch(directMediaUrl, {
        headers: Object.keys(fetchHeaders).length > 0 ? fetchHeaders : undefined,
        signal: controller.signal,
      });

      if (resume && res.status === 200 && received > 0) {
        // Upstream ignored Range -> restart cleanly from 0
        chunks.length = 0;
        received = 0;
      }

      let rawBlob: Blob | null = null;
      if (resume && res.status === 416 && received > 0) {
        rawBlob = new Blob(chunks as BlobPart[], {
          type: upstreamCt || (isAudio ? 'application/octet-stream' : 'video/mp4'),
        });
      } else {
        if (!res.ok && res.status !== 206) throw new Error('STREAM_FETCH_FAILED');
        upstreamCt = (res.headers.get('content-type') || upstreamCt || '').toLowerCase();
        if (res.status === 206 && received > 0) {
          const cr = res.headers.get('content-range') || '';
          const m = cr.match(/\/(\d+)$/);
          const rem = Number(res.headers.get('content-length')) || 0;
          total = m ? Number(m[1]) : rem > 0 ? received + rem : total;
        } else {
          total = Number(res.headers.get('content-length')) || 0;
        }
        if (activeSessionRef.current) {
          activeSessionRef.current.upstreamCt = upstreamCt;
          activeSessionRef.current.totalBytes = total;
        }

        const reader = res.body?.getReader();
        if (reader) {
          let lastTick = Date.now();
          let lastBytes = received;

          while (true) {
            const { done, value } = await reader.read();
            if (done) break;
            if (value) {
              chunks.push(value);
              received += value.byteLength;
              if (activeSessionRef.current) {
                activeSessionRef.current.receivedBytes = received;
              }
              const now = Date.now();
              if (now - lastTick >= 200) {
                const dt = (now - lastTick) / 1000;
                const bps = dt > 0 ? (received - lastBytes) / dt : 0;
                const mbps = (bps / (1024 * 1024)).toFixed(1);
                setSpeedVal(Number(mbps) > 0 ? mbps : '0.1');
                const dlCap = isAudio ? 82 : 98;
                if (total > 0) {
                  setProgress(Math.min(dlCap, Math.round((received / total) * dlCap)));
                  setEtaSec(bps > 0 ? Math.max(1, Math.round((total - received) / bps)) : null);
                } else {
                  setEtaSec(null);
                }
                lastTick = now;
                lastBytes = received;
              }
            }
          }
          rawBlob = new Blob(chunks as BlobPart[], {
            type: upstreamCt || (isAudio ? 'application/octet-stream' : 'video/mp4'),
          });
        } else {
          rawBlob = await res.blob();
        }
      }

      let finalBlob = rawBlob!;
      let finalFilename = filename;

      if (isAudio) {
        setDlPhase('extracting');
        setProgress(88);
        setEtaSec(2);
        let converted = false;
        try {
          const tcRes = await fetch(
            apiUrl(`/api/audio/transcode?quality=${encodeURIComponent(formatKey)}`),
            {
              method: 'POST',
              headers: {
                'Content-Type': 'application/octet-stream',
                'X-Audio-Quality': formatKey,
              },
              body: rawBlob,
              signal: AbortSignal.timeout(90000),
            }
          );
          const tcCt = (tcRes.headers.get('content-type') || '').toLowerCase();
          if (tcRes.ok && !tcCt.includes('application/json') && !tcCt.includes('text/html')) {
            finalBlob = await tcRes.blob();
            converted = finalBlob.size > 0;
          }
        } catch {}

        if (!converted) {
          if (upstreamCt.includes('mp4') || /\.m4a(\?|$)/i.test(directMediaUrl)) {
            finalFilename = `${safeTitle}.m4a`;
          } else if (upstreamCt.includes('webm')) {
            finalFilename = `${safeTitle}.webm`;
          } else if (upstreamCt.includes('ogg') || upstreamCt.includes('opus')) {
            finalFilename = `${safeTitle}.opus`;
          }
        }
      }

      const blobUrl = URL.createObjectURL(finalBlob);
      const a = document.createElement('a');
      a.href = blobUrl;
      a.download = finalFilename;
      a.style.display = 'none';
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      setTimeout(() => URL.revokeObjectURL(blobUrl), 60000);

      activeJobIdRef.current = null;
      activeSessionRef.current = null;
      setIsDownloading(false);
      setProgress(100);
      setDlPhase('complete');
      setEtaSec(0);
      setActiveDlMeta((prev) => (prev ? { ...prev, filename: finalFilename } : prev));
      setShowRes(true);

      const curT = UI_TEXT[langRef.current];
      const newEntry: HistoryEntry = {
        id: jobId,
        n: finalFilename,
        a: isAudio,
        status: 'completed',
        formatKey,
        fresh: true,
        sourceUrl: cleanTarget,
        platform: inferPlatformLabel(cleanTarget),
        sizeText: selectedSizeText,
        thumb: thumbnail,
        createdAtMs: Date.now(),
      };
      recordNewHistoryEntry(newEntry);
      triggerToast(curT.completedToastTitle, curT.completedToastBody(finalFilename.slice(0, 28)));
      processNextInQueue();
    } catch {
      const action = clientActionRef.current as 'none' | 'pause' | 'cancel';
      clientActionRef.current = 'none';
      const curT = UI_TEXT[langRef.current];
      if (action === 'pause') {
        setIsDownloading(false);
        setDlPhase('paused');
        setSpeedVal(null);
        setEtaSec(null);
        recordNewHistoryEntry({
          id: jobId,
          n: filename,
          a: isAudio,
          status: 'paused',
          formatKey,
          fresh: true,
          sourceUrl: cleanTarget,
          platform: inferPlatformLabel(cleanTarget),
          sizeText: selectedSizeText,
          thumb: thumbnail,
          createdAtMs: Date.now(),
        });
        return;
      }
      if (action === 'cancel') {
        activeJobIdRef.current = null;
        activeSessionRef.current = null;
        setIsDownloading(false);
        setDlPhase('cancelled');
        setSpeedVal(null);
        setEtaSec(null);
        recordNewHistoryEntry({
          id: jobId,
          n: filename,
          a: isAudio,
          status: 'cancelled',
          formatKey,
          fresh: true,
          sourceUrl: cleanTarget,
          platform: inferPlatformLabel(cleanTarget),
          sizeText: selectedSizeText,
          thumb: thumbnail,
          createdAtMs: Date.now(),
        });
        return;
      }
      activeJobIdRef.current = null;
      activeSessionRef.current = null;
      setIsDownloading(false);
      setDlPhase('idle');
      setProgress(0);
      setSpeedVal(null);
      setEtaSec(null);
      recordNewHistoryEntry({
        id: jobId,
        n: filename,
        a: isAudio,
        status: 'failed',
        errorMsg: curT.downloadErrorBody,
        formatKey,
        fresh: true,
        sourceUrl: cleanTarget,
        platform: inferPlatformLabel(cleanTarget),
        sizeText: selectedSizeText,
        thumb: thumbnail,
        createdAtMs: Date.now(),
      });
      triggerToast(curT.warningTitle, curT.downloadErrorBody, 'bell');
      processNextInQueue();
    }
  };

  // Direct in-app Blob download (when direct CORS media URL is available without backend server)
  const startDirectClientDownload = async (
    targetUrl: string,
    isAudio: boolean,
    formatKey: string,
    customStem?: string,
    isImage = false
  ) => {
    const cleanTarget = extractUrlFromText(targetUrl) || targetUrl.trim();
    let meta = customVideoMeta;
    if (!meta || meta.resolvedUrl !== cleanTarget) {
      const resolved = await resolveMediaClientSide(cleanTarget, langRef.current);
      if (resolved) {
        meta = {
          title: resolved.title,
          author: resolved.author,
          duration: resolved.duration,
          thumbnail: resolved.thumbnail,
          resolvedUrl: resolved.url,
          isPhotoPost: resolved.isPhotoPost,
          videoOptions: resolved.videoOptions,
          audioOptions: resolved.audioOptions,
          imageOptions: resolved.imageOptions,
          mediaItems: resolved.mediaItems,
        };
        setCustomVideoMeta(meta);
      }
    }

    const effectiveTitle =
      (customStem || '').trim() ||
      meta?.title ||
      (isImage ? 'photo' : isAudio ? 'audio' : 'video');
    const optionsList = isImage
      ? meta?.imageOptions
      : isAudio
        ? meta?.audioOptions
        : meta?.videoOptions;
    const selectedOption = optionsList?.find((o) => o.key === formatKey) || optionsList?.[0];
    const directMediaUrl =
      selectedOption?.directUrl ||
      (isImage
        ? meta?.mediaItems?.find((m) => m.type === 'image' && m.url)?.url
        : isAudio
          ? meta?.fallbackAudioUrl || meta?.fallbackStreamUrl
          : meta?.fallbackStreamUrl);

    const filename = buildPredictedFilename(
      effectiveTitle,
      isAudio,
      formatKey,
      directMediaUrl,
      isImage
    );

    if (!directMediaUrl) {
      activeJobIdRef.current = null;
      activeSessionRef.current = null;
      setIsDownloading(false);
      setDlPhase('idle');
      setProgress(0);
      setSpeedVal(null);
      setEtaSec(null);
      const curT = UI_TEXT[langRef.current];
      recordNewHistoryEntry({
        id: `err_${uid()}`,
        n: filename,
        a: isAudio,
        isImage,
        status: 'failed',
        errorMsg: curT.downloadErrorBody,
        formatKey,
        fresh: true,
        sourceUrl: cleanTarget,
        platform: inferPlatformLabel(cleanTarget),
        sizeText:
          selectedOption?.sizeText && selectedOption.sizeText !== '—'
            ? selectedOption.sizeText
            : undefined,
        thumb: meta?.thumbnail,
        createdAtMs: Date.now(),
      });
      triggerToast(curT.warningTitle, curT.downloadErrorBody, 'bell');
      processNextInQueue();
      return;
    }

    const curLang = langRef.current;
    const optLabel =
      (curLang === 'ar' ? selectedOption?.labelAr : selectedOption?.labelEn) ||
      OPTIONS_I18N[curLang][isImage ? 'image' : isAudio ? 'audio' : 'video'].find(
        (o) => o[0] === formatKey
      )?.[1] ||
      formatKey;
    const selectedSizeText =
      selectedOption?.sizeText && selectedOption.sizeText !== '—' ? selectedOption.sizeText : undefined;
    setActiveDlMeta({
      title: effectiveTitle,
      thumbnail: meta?.thumbnail,
      platform: inferPlatformLabel(cleanTarget),
      qualityLabel: optLabel,
      sizeText: selectedSizeText,
      isAudio,
      isImage,
      filename,
    });
    setShowRes(false);
    setProgress(0);
    setSpeedVal(null);
    setEtaSec(null);
    setIsDownloading(true);
    setDlPhase(isAudio ? 'extracting' : 'downloading');

    await runClientDirectDownload({
      directMediaUrl,
      cleanTarget,
      isAudio: isImage ? false : isAudio,
      formatKey,
      effectiveTitle,
      filename,
      selectedSizeText,
      thumbnail: meta?.thumbnail,
      meta,
      customStem,
    });
  };

  // Native Android On-Device Download Runner (supports initial run and byte-Range resume)
  const runNativeDownloadJob = async (
    params: {
      jobId: string;
      cleanTarget: string;
      videoUrl?: string;
      audioUrl?: string;
      userAgent?: string;
      formatKey: string;
      filename: string;
      mimeType: string;
      transcodeUrl?: string;
      fallbackUrl?: string;
      alreadyTranscoded?: boolean;
      isAudio: boolean;
      isImage?: boolean;
      selectedSizeText?: string;
      meta?: {
        title: string;
        author: string;
        duration: string;
        thumbnail?: string;
        resolvedUrl?: string;
        fallbackStreamUrl?: string;
        fallbackAudioUrl?: string;
        isPhotoPost?: boolean;
        videoOptions?: ServerFormatOption[];
        audioOptions?: ServerFormatOption[];
        imageOptions?: ServerFormatOption[];
        mediaItems?: MediaCarouselItem[];
      } | null;
      customStem?: string;
    },
    resume = false
  ): Promise<'completed' | 'paused' | 'cancelled' | 'error'> => {
    const {
      jobId,
      cleanTarget,
      videoUrl,
      audioUrl,
      userAgent,
      formatKey,
      filename,
      mimeType,
      transcodeUrl,
      fallbackUrl,
      alreadyTranscoded,
      isAudio,
      isImage,
      selectedSizeText,
      meta,
      customStem,
    } = params;

    activeJobIdRef.current = jobId;
    activeSessionRef.current = {
      engine: 'native',
      jobId,
      targetUrl: cleanTarget,
      isAudio,
      isImage,
      formatKey,
      meta,
      customStem,
      videoUrl,
      audioUrl,
      userAgent,
      filename,
      mimeType,
      transcodeUrl,
      fallbackUrl,
      alreadyTranscoded,
      selectedSizeText,
    };

    let progressListenerHandle: { remove: () => Promise<void> } | null = null;
    try {
      progressListenerHandle = await TanzeelatiMedia.addListener('downloadProgress', (ev) => {
        if (ev.jobId !== jobId) return;
        if (ev.phase === 'paused') {
          setDlPhase('paused');
          setIsDownloading(false);
          setSpeedVal(null);
          setEtaSec(null);
          return;
        }
        if (typeof ev.downloadedBytes === 'number' && ev.downloadedBytes >= 0) {
          setDlBytes(ev.downloadedBytes);
        }
        if (typeof ev.totalBytes === 'number' && ev.totalBytes >= 0) {
          setDlTotalBytes(ev.totalBytes);
        }
        if (typeof ev.progress === 'number' && ev.progress >= 0) {
          const isZeroRealBytes =
            ev.phase === 'downloading' &&
            typeof ev.downloadedBytes === 'number' &&
            ev.downloadedBytes === 0;
          setProgress(isZeroRealBytes ? 0 : Math.max(0, Math.min(100, ev.progress)));
        }
        if (ev.speedMBs) setSpeedVal(ev.speedMBs);
        if (typeof ev.etaSec === 'number') setEtaSec(ev.etaSec);
        if (ev.phase === 'extracting') setDlPhase('extracting');
        else if (ev.phase === 'downloading') setDlPhase('downloading');
      });

      const res = await TanzeelatiMedia.downloadMedia({
        jobId,
        url: cleanTarget,
        videoUrl,
        audioUrl,
        userAgent,
        qualityKey: formatKey,
        filename,
        title: (customStem || '').trim() || meta?.title || filename,
        thumbnail: meta?.thumbnail,
        platform: inferPlatformLabel(cleanTarget),
        mimeType,
        transcodeUrl,
        fallbackUrl,
        alreadyTranscoded,
        isAudio,
        isImage: Boolean(isImage),
        resume,
      });

      await progressListenerHandle?.remove().catch(() => {});
      activeJobIdRef.current = null;
      activeSessionRef.current = null;
      setIsDownloading(false);
      setProgress(100);
      if (typeof res.fileSize === 'number' && res.fileSize > 0) {
        setDlBytes(res.fileSize);
        setDlTotalBytes(res.fileSize);
      }
      setDlPhase('complete');
      setEtaSec(0);
      setShowRes(true);

      const entryName = res.filename || filename;
      setActiveDlMeta((prev) => (prev ? { ...prev, filename: entryName } : prev));
      const curT = UI_TEXT[langRef.current];
      const newEntry: HistoryEntry = {
        id: jobId || uid(),
        n: entryName,
        a: isAudio,
        isImage: Boolean(isImage),
        status: 'completed',
        formatKey,
        fresh: true,
        sourceUrl: cleanTarget,
        platform: inferPlatformLabel(cleanTarget),
        sizeText: selectedSizeText,
        thumb: meta?.thumbnail,
        savedPath: res.savedPath,
        savedUri: res.savedUri,
        mimeType,
        createdAtMs: Date.now(),
      };
      recordNewHistoryEntry(newEntry);
      triggerToast(curT.completedToastTitle, curT.completedToastBody(entryName.slice(0, 28)));
      processNextInQueue();
      return 'completed';
    } catch (err: any) {
      await progressListenerHandle?.remove().catch(() => {});
      const msg = String(err?.message || '');
      if (msg === 'PAUSED') {
        setIsDownloading(false);
        setSpeedVal(null);
        setEtaSec(null);
        setDlPhase('paused');
        recordNewHistoryEntry({
          id: jobId,
          n: filename,
          a: isAudio,
          isImage: Boolean(isImage),
          status: 'paused',
          formatKey,
          fresh: true,
          sourceUrl: cleanTarget,
          platform: inferPlatformLabel(cleanTarget),
          sizeText: selectedSizeText,
          thumb: meta?.thumbnail,
          createdAtMs: Date.now(),
        });
        return 'paused';
      }
      if (msg === 'CANCELLED') {
        activeJobIdRef.current = null;
        activeSessionRef.current = null;
        setIsDownloading(false);
        setSpeedVal(null);
        setEtaSec(null);
        setDlPhase('cancelled');
        recordNewHistoryEntry({
          id: jobId,
          n: filename,
          a: isAudio,
          isImage: Boolean(isImage),
          status: 'cancelled',
          formatKey,
          fresh: true,
          sourceUrl: cleanTarget,
          platform: inferPlatformLabel(cleanTarget),
          sizeText: selectedSizeText,
          thumb: meta?.thumbnail,
          createdAtMs: Date.now(),
        });
        return 'cancelled';
      }
      return 'error';
    }
  };

  // Server Status Polling Runner (supports initial run and resume)
  const startServerPolling = (params: {
    jobId: string;
    filename: string;
    title: string;
    cleanTarget: string;
    isAudio: boolean;
    isImage?: boolean;
    formatKey: string;
    meta?: {
      title: string;
      author: string;
      duration: string;
      thumbnail?: string;
      resolvedUrl?: string;
      isPhotoPost?: boolean;
      videoOptions?: ServerFormatOption[];
      audioOptions?: ServerFormatOption[];
      imageOptions?: ServerFormatOption[];
      mediaItems?: MediaCarouselItem[];
    } | null;
    customStem?: string;
  }) => {
    const { jobId, filename, title, cleanTarget, isAudio, isImage, formatKey, meta, customStem } = params;
    const isNativeAndroid = Capacitor.isNativePlatform();
    const curLangNowForExt = langRef.current;

    if (timerRef.current) {
      clearInterval(timerRef.current);
      timerRef.current = null;
    }

    activeJobIdRef.current = jobId;
    activeSessionRef.current = {
      engine: 'server',
      jobId,
      targetUrl: cleanTarget,
      isAudio,
      isImage,
      formatKey,
      meta,
      customStem,
      title,
      filename,
    };

    timerRef.current = window.setInterval(async () => {
      try {
        const stRes = await fetch(apiUrl(`/api/download/status/${jobId}`));
        if (!stRes.ok) return;
        const st = await stRes.json();

        if (st.status === 'paused' || st.phase === 'paused') {
          if (timerRef.current) {
            clearInterval(timerRef.current);
            timerRef.current = null;
          }
          setIsDownloading(false);
          setDlPhase('paused');
          setSpeedVal(null);
          setEtaSec(null);
          recordNewHistoryEntry({
            id: jobId,
            n: filename || `${title}.${isImage ? 'jpg' : isAudio ? 'mp3' : 'mp4'}`,
            a: isAudio,
            isImage: Boolean(isImage),
            status: 'paused',
            formatKey,
            fresh: true,
            sourceUrl: cleanTarget,
            platform: inferPlatformLabel(cleanTarget),
            thumb: (meta || customVideoMeta)?.thumbnail,
            createdAtMs: Date.now(),
          });
          return;
        }

        const stDlBytes = typeof st.downloadedBytes === 'number' && st.downloadedBytes >= 0 ? st.downloadedBytes : 0;
        const stTotalBytes = typeof st.totalBytes === 'number' && st.totalBytes >= 0 ? st.totalBytes : 0;
        const isServerZeroBytes =
          st.phase === 'downloading' && stTotalBytes > 0 && stDlBytes === 0;
        setProgress(
          isServerZeroBytes
            ? 0
            : typeof st.progress === 'number'
              ? Math.max(0, Math.min(isNativeAndroid ? 92 : 100, st.progress))
              : 0
        );
        setSpeedVal(st.speedMBs || null);
        setEtaSec(typeof st.etaSec === 'number' ? st.etaSec : null);
        if (stDlBytes > 0) {
          setDlBytes(stDlBytes);
        }
        if (stTotalBytes > 0) {
          setDlTotalBytes(stTotalBytes);
        }

        if (st.phase === 'extracting') setDlPhase('extracting');
        else if (st.phase === 'downloading') setDlPhase('downloading');

        if (st.status === 'ready') {
          if (timerRef.current) {
            clearInterval(timerRef.current);
            timerRef.current = null;
          }

          const entryName = st.filename || filename || (isImage ? `${title}.jpg` : `${title}.mp4`);
          let nativeSavedPath: string | undefined;
          let nativeSavedUri: string | undefined;
          let nativeSavedMime: string | undefined;
          if (isNativeAndroid) {
            try {
              const fileEndpoint = apiUrl(`/api/download/file/${jobId}`);
              const mimeType = isImage
                ? entryName.endsWith('.png')
                  ? 'image/png'
                  : entryName.endsWith('.webp')
                    ? 'image/webp'
                    : entryName.endsWith('.gif')
                      ? 'image/gif'
                      : 'image/jpeg'
                : isAudio
                  ? entryName.endsWith('.m4a')
                    ? 'audio/mp4'
                    : entryName.endsWith('.opus')
                      ? 'audio/ogg'
                      : 'audio/mpeg'
                  : 'video/mp4';
              nativeSavedMime = mimeType;
              const saveRes = await TanzeelatiMedia.downloadMedia({
                jobId,
                url: fileEndpoint,
                videoUrl: isAudio ? undefined : fileEndpoint,
                audioUrl: isAudio ? fileEndpoint : undefined,
                qualityKey: formatKey,
                filename: entryName,
                title,
                thumbnail: (meta || customVideoMeta)?.thumbnail,
                platform: inferPlatformLabel(cleanTarget),
                mimeType,
                alreadyTranscoded: true,
                isAudio,
                isImage: Boolean(isImage),
              });
              nativeSavedPath = saveRes.savedPath;
              nativeSavedUri = saveRes.savedUri;
            } catch {
              triggerDeviceSave(jobId, entryName);
            }
          } else {
            triggerDeviceSave(jobId, entryName);
          }

          activeJobIdRef.current = null;
          activeSessionRef.current = null;
          setIsDownloading(false);
          setProgress(100);
          if (typeof st.fileSize === 'number' && st.fileSize > 0) {
            setDlBytes(st.fileSize);
            setDlTotalBytes(st.fileSize);
          }
          setDlPhase('complete');
          setEtaSec(0);
          setShowRes(true);

          const curT = UI_TEXT[langRef.current];
          const activeMetaObj = meta || customVideoMeta;
          const activeOptList = isImage
            ? activeMetaObj?.imageOptions
            : isAudio
              ? activeMetaObj?.audioOptions
              : activeMetaObj?.videoOptions;
          const matchedOpt = activeOptList?.find((o) => o.key === formatKey) || activeOptList?.[0];
          setActiveDlMeta((prev) =>
            prev
              ? {
                  ...prev,
                  title:
                    activeMetaObj?.title ||
                    title ||
                    prev.title ||
                    (curLangNowForExt === 'ar' ? 'ملف وسائط' : 'Media File'),
                  filename: entryName,
                }
              : prev
          );
          const newEntry: HistoryEntry = {
            id: jobId || uid(),
            n: entryName,
            a: isAudio,
            isImage: Boolean(isImage),
            status: 'completed',
            formatKey,
            fresh: true,
            sourceUrl: cleanTarget,
            platform: inferPlatformLabel(cleanTarget),
            sizeText: matchedOpt?.sizeText && matchedOpt.sizeText !== '—' ? matchedOpt.sizeText : undefined,
            thumb: activeMetaObj?.thumbnail,
            savedPath: nativeSavedPath,
            savedUri: nativeSavedUri,
            mimeType: nativeSavedMime,
            createdAtMs: Date.now(),
          };
          recordNewHistoryEntry(newEntry);
          triggerToast(curT.completedToastTitle, curT.completedToastBody(entryName.slice(0, 28)));
          processNextInQueue();
        } else if (st.status === 'error' || st.status === 'cancelled') {
          if (timerRef.current) {
            clearInterval(timerRef.current);
            timerRef.current = null;
          }
          activeJobIdRef.current = null;
          activeSessionRef.current = null;
          setIsDownloading(false);
          setSpeedVal(null);
          setEtaSec(null);
          if (st.status === 'cancelled') {
            setDlPhase('cancelled');
            recordNewHistoryEntry({
              id: jobId,
              n: filename || `${title}.${isImage ? 'jpg' : isAudio ? 'mp3' : 'mp4'}`,
              a: isAudio,
              isImage: Boolean(isImage),
              status: 'cancelled',
              formatKey,
              fresh: true,
              sourceUrl: cleanTarget,
              platform: inferPlatformLabel(cleanTarget),
              thumb: (meta || customVideoMeta)?.thumbnail,
              createdAtMs: Date.now(),
            });
          } else {
            startDirectClientDownload(cleanTarget, isAudio, formatKey, customStem, Boolean(isImage));
          }
        }
      } catch {}
    }, 280);
  };

  // Real Server / Native Android Download Job + Live Progress
  const startRealDownload = async (
    targetUrl: string,
    isAudio: boolean,
    formatKey: string,
    overrideMeta?: {
      title: string;
      author: string;
      duration: string;
      thumbnail?: string;
      resolvedUrl?: string;
      fallbackStreamUrl?: string;
      fallbackAudioUrl?: string;
      isPhotoPost?: boolean;
      videoOptions?: ServerFormatOption[];
      audioOptions?: ServerFormatOption[];
      imageOptions?: ServerFormatOption[];
      mediaItems?: MediaCarouselItem[];
    },
    customStem?: string,
    isImage = false
  ) => {
    if (timerRef.current) {
      clearInterval(timerRef.current);
      timerRef.current = null;
    }
    if (!allowMobileDataRef.current) {
      const blocked = await isBlockedByMobileData();
      if (blocked) {
        const curT = UI_TEXT[langRef.current];
        triggerToast(curT.mobileDataBlockedTitle, curT.mobileDataBlockedBody, 'bell');
        return;
      }
    }
    const cleanTarget = extractUrlFromText(targetUrl) || targetUrl.trim();
    const trimmedCustomStem = stripMediaExt(customStem || '');
    if (!isImage && formatKey && formatKey !== 'all') {
      if (isAudio) {
        lastAudioQRef.current = formatKey;
        try {
          localStorage.setItem('tanzeelati-last-audio-q', formatKey);
        } catch {}
      } else {
        lastVideoQRef.current = formatKey;
        try {
          localStorage.setItem('tanzeelati-last-video-q', formatKey);
        } catch {}
      }
    }
    const initialMeta = overrideMeta || customVideoMeta;
    const initialOptList = isImage
      ? initialMeta?.imageOptions
      : isAudio
        ? initialMeta?.audioOptions
        : initialMeta?.videoOptions;
    const initialOpt = initialOptList?.find((o) => o.key === formatKey) || initialOptList?.[0];
    const curLangNow = langRef.current;
    const fallbackQualLabel =
      (curLangNow === 'ar' ? initialOpt?.labelAr : initialOpt?.labelEn) ||
      OPTIONS_I18N[curLangNow][isImage ? 'image' : isAudio ? 'audio' : 'video'].find(
        (o) => o[0] === formatKey
      )?.[1] ||
      formatKey;
    const previewBaseTitle =
      trimmedCustomStem ||
      initialMeta?.title ||
      (isImage
        ? UI_TEXT[curLangNow].photosTab
        : isAudio
          ? UI_TEXT[curLangNow].audioTab
          : UI_TEXT[curLangNow].videoTab);
    setActiveDlMeta({
      title: previewBaseTitle,
      thumbnail: initialMeta?.thumbnail,
      platform: inferPlatformLabel(cleanTarget),
      qualityLabel: fallbackQualLabel,
      sizeText: initialOpt?.sizeText && initialOpt.sizeText !== '—' ? initialOpt.sizeText : undefined,
      isAudio,
      isImage,
      filename:
        trimmedCustomStem || initialMeta
          ? buildPredictedFilename(
              trimmedCustomStem || initialMeta?.title || 'tanzeelati-media',
              isAudio,
              formatKey,
              initialOpt?.directUrl,
              isImage
            )
          : undefined,
    });
    setShowRes(false);
    setProgress(0);
    setDlBytes(0);
    setDlTotalBytes(0);
    setSpeedVal(null);
    setEtaSec(null);
    setIsDownloading(true);
    setDlPhase(isAudio ? 'extracting' : 'downloading');

    const isNativeAndroid = Capacitor.isNativePlatform();

    // Path A: Native Android On-Device Direct Download & Mux Engine (when direct stream URLs are resolved natively)
    if (isNativeAndroid) {
      const nativeJobId = `apk_${Date.now().toString(36)}`;
      let meta = overrideMeta || customVideoMeta;
      const hasNativeDirectStream = Boolean(
        meta &&
          meta.resolvedUrl === cleanTarget &&
          (isImage
            ? meta.imageOptions
            : isAudio
              ? meta.audioOptions
              : meta.videoOptions
          )?.some((o) => o.directUrl)
      );

      if (!meta || meta.resolvedUrl !== cleanTarget || !hasNativeDirectStream) {
        try {
          const fresh = await TanzeelatiMedia.resolveMedia({ url: cleanTarget });
          if (fresh) {
            meta = {
              title: fresh.title,
              author: fresh.author,
              duration: fresh.duration,
              thumbnail: fresh.thumbnail,
              resolvedUrl: fresh.url,
              fallbackStreamUrl: fresh.fallbackStreamUrl,
              fallbackAudioUrl: fresh.fallbackAudioUrl,
              isPhotoPost: fresh.isPhotoPost,
              videoOptions: fresh.videoOptions,
              audioOptions: fresh.audioOptions,
              imageOptions: fresh.imageOptions,
              mediaItems: fresh.mediaItems,
            };
            setCustomVideoMeta(meta);
          }
        } catch {}
      }

      const mediaSlideMatch = formatKey.match(/^media-(\d+)$/);
      const matchedSlide =
        mediaSlideMatch && meta?.mediaItems
          ? meta.mediaItems.find((m) => m.index === Number(mediaSlideMatch[1]))
          : undefined;

      const optionsList = isImage
        ? meta?.imageOptions
        : isAudio
          ? meta?.audioOptions
          : meta?.videoOptions;
      const chosen = optionsList?.find((o) => o.key === formatKey) || optionsList?.[0];
      const slideDirectUrl = matchedSlide?.url || chosen?.directUrl;

      const safeTitle = sanitizeBaseFilename(
        trimmedCustomStem || meta?.title || (isImage ? 'photo' : isAudio ? 'audio' : 'video')
      );
      const ext = getPredictedExt(isAudio, formatKey, slideDirectUrl, isImage);
      const mimeType = isImage
        ? ext === 'png'
          ? 'image/png'
          : ext === 'webp'
            ? 'image/webp'
            : ext === 'gif'
              ? 'image/gif'
              : 'image/jpeg'
        : isAudio
          ? ext === 'm4a'
            ? 'audio/mp4'
            : ext === 'opus'
              ? 'audio/ogg'
              : 'audio/mpeg'
          : 'video/mp4';
      const filename = `${safeTitle}.${ext}`;
      const progressiveVideoFb = meta?.videoOptions?.find((o) => o.directUrl && !o.audioUrl)?.directUrl;
      const fallbackUrl = isImage
        ? slideDirectUrl || meta?.thumbnail
        : isAudio
          ? meta?.fallbackAudioUrl || meta?.fallbackStreamUrl || progressiveVideoFb
          : meta?.fallbackStreamUrl || progressiveVideoFb;
      const outcome = await runNativeDownloadJob({
        jobId: nativeJobId,
        cleanTarget,
        videoUrl: isAudio ? undefined : (slideDirectUrl || fallbackUrl),
        audioUrl: isAudio ? (slideDirectUrl || fallbackUrl) : chosen?.audioUrl,
        userAgent: matchedSlide?.userAgent || chosen?.userAgent,
        formatKey,
        filename,
        mimeType,
        transcodeUrl: isAudio ? apiUrl('/api/audio/transcode') : undefined,
        fallbackUrl,
        isAudio: isImage ? false : isAudio,
        isImage,
        selectedSizeText:
          (matchedSlide?.sizeText && matchedSlide.sizeText !== '—'
            ? matchedSlide.sizeText
            : chosen?.sizeText && chosen.sizeText !== '—'
              ? chosen.sizeText
              : undefined),
        meta,
        customStem: trimmedCustomStem,
      });
      if (outcome === 'completed' || outcome === 'paused' || outcome === 'cancelled') {
        return;
      }
      // On-device multi-source download failed: quickly check if optional backend API is live before falling back
      let serverReachable = false;
      try {
        const healthRes = await fetch(apiUrl('/api/health'), {
          signal: AbortSignal.timeout(2200),
        });
        const healthCt = healthRes.headers.get('content-type') || '';
        if (healthRes.ok && healthCt.includes('application/json')) {
          const healthJson = await healthRes.json();
          serverReachable = Boolean(healthJson?.ok);
        }
      } catch {}

      if (!serverReachable) {
        activeJobIdRef.current = null;
        activeSessionRef.current = null;
        setIsDownloading(false);
        setDlPhase('idle');
        setProgress(0);
        setSpeedVal(null);
        setEtaSec(null);
        const curT = UI_TEXT[langRef.current];
        recordNewHistoryEntry({
          id: nativeJobId,
          n: filename,
          a: isImage ? false : isAudio,
          isImage: Boolean(isImage),
          status: 'failed',
          errorMsg: curT.downloadErrorBody,
          formatKey,
          fresh: true,
          sourceUrl: cleanTarget,
          platform: inferPlatformLabel(cleanTarget),
          sizeText:
            matchedSlide?.sizeText && matchedSlide.sizeText !== '—'
              ? matchedSlide.sizeText
              : chosen?.sizeText && chosen.sizeText !== '—'
                ? chosen.sizeText
                : undefined,
          thumb: meta?.thumbnail,
          createdAtMs: Date.now(),
        });
        triggerToast(curT.warningTitle, curT.downloadErrorBody, 'bell');
        processNextInQueue();
        return;
      }
    }

    // Path B: Server-Backed Download (yt-dlp + ffmpeg + Facebook/Instagram resolvers on server.ts)
    try {
      const controller = new AbortController();
      const timeoutId = setTimeout(() => controller.abort(), 25000);

      const startRes = await fetch(apiUrl('/api/download/start'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          url: cleanTarget,
          mode: isImage ? 'image' : isAudio ? 'audio' : 'video',
          quality: formatKey,
          ...(trimmedCustomStem ? { customName: trimmedCustomStem } : {}),
        }),
        signal: controller.signal,
      });
      clearTimeout(timeoutId);

      const startCt = startRes.headers.get('content-type') || '';
      if (!startRes.ok || !startCt.includes('application/json')) {
        throw new Error('START_FAILED');
      }

      const { jobId, filename, title } = (await startRes.json()) as {
        jobId: string;
        filename: string;
        title: string;
      };
      startServerPolling({
        jobId,
        filename,
        title,
        cleanTarget,
        isAudio: isImage ? false : isAudio,
        isImage,
        formatKey,
        meta: overrideMeta || customVideoMeta,
        customStem: trimmedCustomStem,
      });
    } catch {
      startDirectClientDownload(cleanTarget, isAudio, formatKey, trimmedCustomStem, isImage);
    }
  };

  startRealDownloadRef.current = startRealDownload;

  const processNextInQueue = (): boolean => {
    const curQueue = downloadQueueRef.current;
    if (!curQueue.length) return false;
    const [nextJob, ...rest] = curQueue;
    downloadQueueRef.current = rest;
    setDownloadQueue(rest);
    window.setTimeout(() => {
      void startRealDownloadRef.current?.(
        nextJob.targetUrl,
        nextJob.isAudio,
        nextJob.formatKey,
        nextJob.meta || undefined,
        nextJob.customStem,
        Boolean(nextJob.isImage)
      );
    }, 180);
    return true;
  };

  const buildQueuedJobFromState = (
    targetUrl: string,
    isAudio: boolean,
    formatKey: string,
    metaObj: QueuedDownloadJob['meta'],
    customStem?: string,
    isImage = false
  ): QueuedDownloadJob => {
    const cleanUrl = extractUrlFromText(targetUrl) || targetUrl.trim();
    const list = isImage
      ? metaObj?.imageOptions
      : isAudio
        ? metaObj?.audioOptions
        : metaObj?.videoOptions;
    const opt = list?.find((o) => o.key === formatKey) || list?.[0];
    const curLang = langRef.current;
    const qLabel =
      (curLang === 'ar' ? opt?.labelAr : opt?.labelEn) ||
      OPTIONS_I18N[curLang][isImage ? 'image' : isAudio ? 'audio' : 'video'].find(
        (o) => o[0] === formatKey
      )?.[1] ||
      formatKey;
    const cleanTitle = (customStem || '').trim() || metaObj?.title || cleanUrl;
    return {
      id: `q_${uid()}`,
      targetUrl: cleanUrl,
      isAudio: isImage ? false : isAudio,
      isImage,
      formatKey,
      title: cleanTitle,
      thumbnail: metaObj?.thumbnail,
      platform: inferPlatformLabel(cleanUrl),
      qualityLabel: qLabel,
      sizeText: opt?.sizeText && opt.sizeText !== '—' ? opt.sizeText : undefined,
      customStem: stripMediaExt(customStem || ''),
      meta: metaObj,
    };
  };

  const isBlockedByMobileData = async (): Promise<boolean> => {
    if (allowMobileDataRef.current) return false;
    if (Capacitor.isNativePlatform()) {
      try {
        const res = await TanzeelatiMedia.isMobileDataBlocked();
        return Boolean(res?.blocked);
      } catch {
        return false;
      }
    }
    try {
      const conn = (navigator as Navigator & { connection?: { type?: string } }).connection;
      if (conn && conn.type === 'cellular') return true;
    } catch {}
    return false;
  };

  const launchParallelBgJob = async (job: QueuedDownloadJob) => {
    const blocked = await isBlockedByMobileData();
    if (blocked) {
      const curT = UI_TEXT[langRef.current];
      triggerToast(curT.mobileDataBlockedTitle, curT.mobileDataBlockedBody, 'bell');
      const nextQueue = [job, ...downloadQueueRef.current];
      downloadQueueRef.current = nextQueue;
      setDownloadQueue(nextQueue);
      return;
    }

    const isImg = Boolean(job.isImage);
    const isAud = !isImg && job.isAudio;

    if (Capacitor.isNativePlatform()) {
      const meta = job.meta;
      const slideM = job.formatKey.match(/^media-(\d+)$/);
      const slide = slideM && meta?.mediaItems
        ? meta.mediaItems.find((m) => m.index === Number(slideM[1]))
        : undefined;
      const opts = isImg ? meta?.imageOptions : isAud ? meta?.audioOptions : meta?.videoOptions;
      const chosen = opts?.find((o) => o.key === job.formatKey) || opts?.[0];
      const videoUrl = isImg
        ? slide?.url || chosen?.directUrl || meta?.thumbnail || ''
        : slide?.url || chosen?.directUrl || meta?.fallbackStreamUrl || '';
      const audioUrl = isImg
        ? ''
        : chosen?.audioUrl || (isAud ? chosen?.directUrl || meta?.fallbackAudioUrl : '') || '';
      const mimeType = isImg
        ? 'image/jpeg'
        : isAud
          ? 'audio/mpeg'
          : 'video/mp4';
      const filename = buildPredictedFilename(
        job.customStem || job.title || 'tanzeelati-media',
        isAud,
        job.formatKey,
        videoUrl,
        isImg
      );
      try {
        await TanzeelatiMedia.enqueueBackgroundDownload({
          url: job.targetUrl,
          title: job.title,
          thumbnail: job.thumbnail,
          platform: job.platform,
          videoUrl,
          audioUrl,
          userAgent: slide?.userAgent || chosen?.userAgent,
          qualityKey: job.formatKey,
          sizeText: job.sizeText,
          filename,
          mimeType,
          fallbackUrl: meta?.fallbackStreamUrl,
          isAudio: isAud,
          isImage: isImg,
        });
        const snap = await TanzeelatiMedia.getBackgroundQueueSnapshot();
        if (snap) setBgJobs(Array.isArray(snap.jobs) ? snap.jobs : []);
      } catch (err: any) {
        const msg = String(err?.message || err || '');
        if (msg.includes('MOBILE_DATA_BLOCKED')) {
          const curT = UI_TEXT[langRef.current];
          triggerToast(curT.mobileDataBlockedTitle, curT.mobileDataBlockedBody, 'bell');
        }
      }
      return;
    }

    // Web parallel background job against /api/download/start
    webBgActiveCountRef.current += 1;
    try {
      const startRes = await fetch(apiUrl('/api/download/start'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          url: job.targetUrl,
          mode: isImg ? 'image' : isAud ? 'audio' : 'video',
          quality: job.formatKey,
          ...(job.customStem ? { customName: job.customStem } : {}),
        }),
      });
      if (!startRes.ok) throw new Error('START_FAILED');
      const { jobId, filename, title } = (await startRes.json()) as {
        jobId: string;
        filename: string;
        title: string;
      };
      const entryBg: BgQueueJob = {
        jobId,
        title: job.title || title || filename,
        filename: filename || job.title,
        thumbnail: job.thumbnail,
        platform: job.platform,
        sizeText: job.sizeText,
        isAudio: isAud,
        isImage: isImg,
        status: isAud ? 'extracting' : 'downloading',
        progress: 0,
      };
      setBgJobs((prev) => [...prev.filter((b) => b.jobId !== jobId), entryBg]);

      const iv = window.setInterval(async () => {
        try {
          const stRes = await fetch(apiUrl(`/api/download/status/${jobId}`));
          if (!stRes.ok) return;
          const st = await stRes.json();
          const stDl = typeof st.downloadedBytes === 'number' ? st.downloadedBytes : 0;
          const stTot = typeof st.totalBytes === 'number' ? st.totalBytes : 0;
          const pct =
            st.phase === 'downloading' && stTot > 0 && stDl === 0
              ? 0
              : typeof st.progress === 'number'
                ? Math.max(0, Math.min(100, st.progress))
                : 0;
          if (st.status === 'ready') {
            window.clearInterval(iv);
            webBgTimersRef.current.delete(jobId);
            webBgActiveCountRef.current = Math.max(0, webBgActiveCountRef.current - 1);
            setBgJobs((prev) => prev.filter((b) => b.jobId !== jobId));
            const outName = st.filename || filename || `${job.title}.${isImg ? 'jpg' : isAud ? 'mp3' : 'mp4'}`;
            const a = document.createElement('a');
            a.href = apiUrl(`/api/download/file/${jobId}`);
            a.download = outName;
            document.body.appendChild(a);
            a.click();
            a.remove();
            recordNewHistoryEntry({
              id: jobId,
              n: outName,
              a: isAud,
              isImage: isImg,
              status: 'completed',
              formatKey: job.formatKey,
              fresh: true,
              sourceUrl: job.targetUrl,
              platform: job.platform,
              sizeText: stTot > 0 ? formatClientBytes(stTot, true) : job.sizeText,
              thumb: job.thumbnail,
              createdAtMs: Date.now(),
            });
            dispatchParallelQueueSlots();
            return;
          }
          if (st.status === 'error' || st.status === 'cancelled') {
            window.clearInterval(iv);
            webBgTimersRef.current.delete(jobId);
            webBgActiveCountRef.current = Math.max(0, webBgActiveCountRef.current - 1);
            setBgJobs((prev) => prev.filter((b) => b.jobId !== jobId));
            recordNewHistoryEntry({
              id: jobId,
              n: filename || job.title,
              a: isAud,
              isImage: isImg,
              status: st.status === 'cancelled' ? 'cancelled' : 'failed',
              formatKey: job.formatKey,
              fresh: true,
              sourceUrl: job.targetUrl,
              platform: job.platform,
              sizeText: job.sizeText,
              thumb: job.thumbnail,
              createdAtMs: Date.now(),
            });
            dispatchParallelQueueSlots();
            return;
          }
          setBgJobs((prev) =>
            prev.map((b) =>
              b.jobId === jobId
                ? {
                    ...b,
                    status: st.status === 'paused' ? 'paused' : st.phase === 'extracting' ? 'extracting' : 'downloading',
                    progress: pct,
                    speedMBs: st.speedMBs || undefined,
                    etaSec: typeof st.etaSec === 'number' ? st.etaSec : undefined,
                    downloadedBytes: stDl > 0 ? stDl : b.downloadedBytes,
                    totalBytes: stTot > 0 ? stTot : b.totalBytes,
                  }
                : b
            )
          );
        } catch {}
      }, 650);
      webBgTimersRef.current.set(jobId, iv);
    } catch {
      webBgActiveCountRef.current = Math.max(0, webBgActiveCountRef.current - 1);
      dispatchParallelQueueSlots();
    }
  };

  const dispatchParallelQueueSlots = () => {
    const limit = Math.max(1, Math.min(4, maxConcurrentRef.current));
    if (limit <= 1) return;
    while (downloadQueueRef.current.length > 0) {
      const mainBusy =
        isDownloading || dlPhase === 'paused' || Boolean(activeSessionRef.current);
      const nativeBgActive = Capacitor.isNativePlatform()
        ? bgJobs.filter((b) => b.status === 'downloading' || b.status === 'extracting' || b.status === 'queued').length
        : 0;
      const usedSlots = (mainBusy ? 1 : 0) + webBgActiveCountRef.current + nativeBgActive;
      if (usedSlots >= limit) break;
      const [nextJob, ...rest] = downloadQueueRef.current;
      downloadQueueRef.current = rest;
      setDownloadQueue(rest);
      if (Capacitor.isNativePlatform()) {
        void launchParallelBgJob(nextJob);
        break; // native snapshot updates async; subsequent ticks fill any remaining slots
      } else {
        void launchParallelBgJob(nextJob);
      }
    }
  };

  useEffect(() => {
    if (maxConcurrentDownloads > 1 && downloadQueue.length > 0) {
      dispatchParallelQueueSlots();
    }
  }, [maxConcurrentDownloads, downloadQueue.length]);

  const enqueueDownloadJob = (job: QueuedDownloadJob, clearComposer = false) => {
    const isBusy =
      isDownloading || dlPhase === 'paused' || Boolean(activeSessionRef.current);
    if (!isBusy) {
      if (clearComposer) {
        setUrl('');
        setCustomVideoMeta(null);
        setCustomFilenameStem('');
        setIsEditingFilename(false);
        setMainPreviewActive(false);
        setIsRevealed(false);
      }
      void startRealDownload(
        job.targetUrl,
        job.isAudio,
        job.formatKey,
        job.meta || undefined,
        job.customStem,
        Boolean(job.isImage)
      );
      return;
    }

    const nextQueue = [...downloadQueueRef.current, job];
    downloadQueueRef.current = nextQueue;
    setDownloadQueue(nextQueue);
    const curT = UI_TEXT[langRef.current];
    triggerToast(
      curT.queueAddedToastTitle,
      curT.queueAddedToastBody(job.title.slice(0, 26), nextQueue.length)
    );
    if (clearComposer) {
      setUrl('');
      setCustomVideoMeta(null);
      setCustomFilenameStem('');
      setIsEditingFilename(false);
      setMainPreviewActive(false);
      setIsRevealed(false);
    }
    if (maxConcurrentRef.current > 1) {
      window.setTimeout(() => dispatchParallelQueueSlots(), 80);
    }
  };

  const enqueueMediaCarouselSlide = (
    item: MediaCarouselItem,
    targetUrl: string,
    metaObj: QueuedDownloadJob['meta'],
    customStem?: string,
    silentToast = false
  ) => {
    const isImg = item.type === 'image';
    const baseStem = stripMediaExt(customStem || metaObj?.title || 'tanzeelati-media');
    const slideStem = `${baseStem}_${item.index + 1}`;
    const slideFormatKey = `media-${item.index}`;
    const slideMeta: QueuedDownloadJob['meta'] = metaObj
      ? {
          ...metaObj,
          thumbnail: item.thumbnail || metaObj.thumbnail,
          imageOptions:
            isImg && item.url
              ? [
                  {
                    key: slideFormatKey,
                    labelAr: `${UI_TEXT.ar.photoTypeLabel} ${item.index + 1}`,
                    labelEn: `${UI_TEXT.en.photoTypeLabel} ${item.index + 1}`,
                    descAr: 'صورة · دقة كاملة',
                    descEn: 'Image · Full Resolution',
                    sizeText: item.sizeText || '—',
                    directUrl: item.url,
                    userAgent: item.userAgent,
                    isImage: true,
                  },
                ]
              : metaObj.imageOptions,
          videoOptions:
            !isImg && item.url
              ? [
                  {
                    key: slideFormatKey,
                    labelAr: `${UI_TEXT.ar.videoTypeLabel} ${item.index + 1}`,
                    labelEn: `${UI_TEXT.en.videoTypeLabel} ${item.index + 1}`,
                    descAr: 'MP4 · جودة أصلية',
                    descEn: 'MP4 · Original Quality',
                    sizeText: item.sizeText || '—',
                    directUrl: item.url,
                    userAgent: item.userAgent,
                  },
                ]
              : metaObj.videoOptions,
        }
      : null;

    const job = buildQueuedJobFromState(
      targetUrl,
      false,
      slideFormatKey,
      slideMeta,
      slideStem,
      isImg
    );
    if (item.sizeText && item.sizeText !== '—') job.sizeText = item.sizeText;
    if (silentToast) {
      const isBusy =
        isDownloading || dlPhase === 'paused' || Boolean(activeSessionRef.current);
      if (!isBusy) {
        void startRealDownload(
          job.targetUrl,
          false,
          job.formatKey,
          job.meta || undefined,
          job.customStem,
          isImg
        );
      } else {
        const nextQueue = [...downloadQueueRef.current, job];
        downloadQueueRef.current = nextQueue;
        setDownloadQueue(nextQueue);
      }
      return;
    }
    enqueueDownloadJob(job, false);
  };

  const enqueueAllMediaCarousel = (
    items: MediaCarouselItem[],
    targetUrl: string,
    metaObj: QueuedDownloadJob['meta'],
    customStem?: string
  ) => {
    if (!items.length) return;
    items.forEach((item, idx) => {
      enqueueMediaCarouselSlide(item, targetUrl, metaObj, customStem, idx > 0);
    });
    const curT = UI_TEXT[langRef.current];
    if (items.length > 1) {
      triggerToast(curT.queueAddedToastTitle, curT.savingPhotosToast(items.length));
    }
  };

  const enqueuePlaylistItems = () => {
    if (!playlistInfo) return;
    const chosen = playlistInfo.items.filter(
      (it) => !it.unavailable && playlistSelectedIds.has(it.id)
    );
    if (chosen.length === 0) return;
    const isAud = playlistMode === 'audio';
    const qKey = playlistQuality;
    const curLang = langRef.current;
    const curT = UI_TEXT[curLang];
    const jobs: QueuedDownloadJob[] = chosen.map((it) => {
      const optList = isAud ? OPTIONS_I18N[curLang].audio : OPTIONS_I18N[curLang].video;
      const optRow = optList.find((o) => o[0] === qKey) || optList[0];
      const meta: QueuedDownloadJob['meta'] = {
        title: it.title,
        author: it.author || playlistInfo.author,
        duration: it.duration || '—',
        thumbnail: it.thumbnail,
        resolvedUrl: it.url,
        videoOptions: isAud
          ? []
          : optList.map((o) => ({
              key: o[0],
              labelAr: OPTIONS_I18N.ar.video.find((x) => x[0] === o[0])?.[1] || o[1],
              labelEn: OPTIONS_I18N.en.video.find((x) => x[0] === o[0])?.[1] || o[1],
              descAr: OPTIONS_I18N.ar.video.find((x) => x[0] === o[0])?.[2] || o[2],
              descEn: OPTIONS_I18N.en.video.find((x) => x[0] === o[0])?.[2] || o[2],
              sizeText: '—',
            })),
        audioOptions: isAud
          ? optList.map((o) => ({
              key: o[0],
              labelAr: OPTIONS_I18N.ar.audio.find((x) => x[0] === o[0])?.[1] || o[1],
              labelEn: OPTIONS_I18N.en.audio.find((x) => x[0] === o[0])?.[1] || o[1],
              descAr: OPTIONS_I18N.ar.audio.find((x) => x[0] === o[0])?.[2] || o[2],
              descEn: OPTIONS_I18N.en.audio.find((x) => x[0] === o[0])?.[2] || o[2],
              sizeText: '—',
            }))
          : [],
      };
      return {
        id: `q_${uid()}`,
        targetUrl: it.url,
        isAudio: isAud,
        isImage: false,
        formatKey: optRow[0],
        title: it.title,
        thumbnail: it.thumbnail,
        platform: 'YouTube',
        qualityLabel: optRow[1],
        customStem: stripMediaExt(it.title),
        meta,
      };
    });

    const isBusy =
      isDownloading || dlPhase === 'paused' || Boolean(activeSessionRef.current);
    const toQueue = isBusy ? jobs : jobs.slice(1);
    if (toQueue.length > 0) {
      const nextQueue = [...downloadQueueRef.current, ...toQueue];
      downloadQueueRef.current = nextQueue;
      setDownloadQueue(nextQueue);
    }
    if (!isBusy && jobs.length > 0) {
      const first = jobs[0];
      void startRealDownload(
        first.targetUrl,
        first.isAudio,
        first.formatKey,
        first.meta || undefined,
        first.customStem,
        false
      );
    }
    triggerToast(curT.queueAddedToastTitle, curT.playlistQueuedToast(jobs.length));
    resetPlaylistState();
    setUrl('');
  };

  const removeQueuedJob = (jobId: string) => {
    const filtered = downloadQueueRef.current.filter((q) => q.id !== jobId);
    downloadQueueRef.current = filtered;
    setDownloadQueue(filtered);
  };

  const clearDownloadQueue = () => {
    downloadQueueRef.current = [];
    setDownloadQueue([]);
    triggerToast(t.queueCardTitle(0), t.queueEmptyCleared);
  };

  const handlePauseDownload = () => {
    if (!isDownloading) return;
    if (timerRef.current) {
      clearInterval(timerRef.current);
      timerRef.current = null;
    }
    setIsDownloading(false);
    setDlPhase('paused');
    setSpeedVal(null);
    setEtaSec(null);

    const session = activeSessionRef.current;
    const jid = session?.jobId || activeJobIdRef.current;

    if (session?.engine === 'client') {
      clientActionRef.current = 'pause';
      try {
        session.abortController?.abort();
      } catch {}
    } else if (jid) {
      if (session?.engine === 'native' || (Capacitor.isNativePlatform() && jid.startsWith('apk_'))) {
        TanzeelatiMedia.pauseDownload({ jobId: jid }).catch(() => {});
      } else {
        fetch(apiUrl(`/api/download/pause/${jid}`), { method: 'POST' }).catch(() => {});
      }
      recordNewHistoryEntry({
        id: jid,
        n:
          session?.filename ||
          activeDlMeta?.filename ||
          session?.meta?.title ||
          activeDlMeta?.title ||
          'tanzeelati-media',
        a: Boolean(session?.isAudio),
        isImage: Boolean(session?.isImage),
        status: 'paused',
        formatKey: session?.formatKey,
        fresh: true,
        sourceUrl: session?.targetUrl,
        platform: session?.targetUrl ? inferPlatformLabel(session.targetUrl) : activeDlMeta?.platform,
        sizeText: session?.selectedSizeText || activeDlMeta?.sizeText,
        thumb: session?.meta?.thumbnail || activeDlMeta?.thumbnail,
        createdAtMs: Date.now(),
      });
    }
    triggerToast(t.pausedToastTitle, t.pausedToastBody, 'bell');
  };

  const handleResumeDownload = async () => {
    const session = activeSessionRef.current;
    if (!session) return;

    setShowRes(false);
    setSpeedVal(null);
    setEtaSec(null);
    setIsDownloading(true);
    setDlPhase(session.isAudio && progress >= 80 ? 'extracting' : 'downloading');

    if (session.engine === 'native') {
      const outcome = await runNativeDownloadJob(
        {
          jobId: session.jobId,
          cleanTarget: session.targetUrl,
          videoUrl: session.videoUrl,
          audioUrl: session.audioUrl,
          userAgent: session.userAgent,
          formatKey: session.formatKey,
          filename: session.filename || 'tanzeelati-media.mp4',
          mimeType:
            session.mimeType ||
            (session.isImage ? 'image/jpeg' : session.isAudio ? 'audio/mpeg' : 'video/mp4'),
          transcodeUrl: session.transcodeUrl,
          fallbackUrl: session.fallbackUrl,
          alreadyTranscoded: session.alreadyTranscoded,
          isAudio: session.isAudio,
          isImage: session.isImage,
          selectedSizeText: session.selectedSizeText,
          meta: session.meta,
          customStem: session.customStem,
        },
        true
      );
      if (outcome === 'error') {
        startRealDownload(
          session.targetUrl,
          session.isAudio,
          session.formatKey,
          session.meta || undefined,
          session.customStem,
          Boolean(session.isImage)
        );
      }
      return;
    }

    if (session.engine === 'client' && session.directMediaUrl) {
      await runClientDirectDownload(
        {
          directMediaUrl: session.directMediaUrl,
          cleanTarget: session.targetUrl,
          isAudio: session.isAudio,
          formatKey: session.formatKey,
          effectiveTitle:
            session.customStem ||
            session.meta?.title ||
            (session.isImage ? 'photo' : session.isAudio ? 'audio' : 'video'),
          filename: session.filename || 'tanzeelati-media.mp4',
          selectedSizeText: session.selectedSizeText,
          thumbnail: session.meta?.thumbnail,
          meta: session.meta,
          customStem: session.customStem,
          chunks: session.chunks,
          receivedBytes: session.receivedBytes,
          totalBytes: session.totalBytes,
          upstreamCt: session.upstreamCt,
        },
        true
      );
      return;
    }

    // Engine: server
    try {
      const res = await fetch(apiUrl(`/api/download/resume/${session.jobId}`), { method: 'POST' });
      if (!res.ok) throw new Error('RESUME_NOT_FOUND');
      startServerPolling({
        jobId: session.jobId,
        filename: session.filename || 'tanzeelati-media.mp4',
        title: session.title || session.meta?.title || 'Media',
        cleanTarget: session.targetUrl,
        isAudio: session.isAudio,
        isImage: session.isImage,
        formatKey: session.formatKey,
        meta: session.meta,
        customStem: session.customStem,
      });
    } catch {
      startRealDownload(
        session.targetUrl,
        session.isAudio,
        session.formatKey,
        session.meta || undefined,
        session.customStem,
        Boolean(session.isImage)
      );
    }
  };

  const handleCancelDownload = () => {
    if (timerRef.current) {
      clearInterval(timerRef.current);
      timerRef.current = null;
    }
    const session = activeSessionRef.current;
    const jid = session?.jobId || activeJobIdRef.current;

    if (session?.engine === 'client') {
      clientActionRef.current = 'cancel';
      try {
        session.abortController?.abort();
      } catch {}
    } else if (jid) {
      if (session?.engine === 'native' || (Capacitor.isNativePlatform() && jid.startsWith('apk_'))) {
        TanzeelatiMedia.cancelDownload({ jobId: jid }).catch(() => {});
      } else {
        fetch(apiUrl(`/api/download/cancel/${jid}`), { method: 'POST' }).catch(() => {});
      }
      recordNewHistoryEntry({
        id: jid,
        n:
          session?.filename ||
          activeDlMeta?.filename ||
          session?.meta?.title ||
          activeDlMeta?.title ||
          'tanzeelati-media',
        a: Boolean(session?.isAudio),
        isImage: Boolean(session?.isImage),
        status: 'cancelled',
        formatKey: session?.formatKey,
        fresh: true,
        sourceUrl: session?.targetUrl,
        platform: session?.targetUrl ? inferPlatformLabel(session.targetUrl) : activeDlMeta?.platform,
        sizeText: session?.selectedSizeText || activeDlMeta?.sizeText,
        thumb: session?.meta?.thumbnail || activeDlMeta?.thumbnail,
        createdAtMs: Date.now(),
      });
    }

    activeJobIdRef.current = null;
    activeSessionRef.current = null;
    setIsDownloading(false);
    setDlPhase('cancelled');
    setSpeedVal(null);
    setEtaSec(null);
    processNextInQueue();
  };

  const [historyPreviewItem, setHistoryPreviewItem] = useState<{
    entry: HistoryEntry;
    streamUrl: string | null;
    loading: boolean;
  } | null>(null);

  const handleOpenHistoryItem = async (item: HistoryEntry) => {
    const curT = UI_TEXT[langRef.current];
    if (Capacitor.isNativePlatform()) {
      try {
        const res = await TanzeelatiMedia.openSavedMedia({
          uri: item.savedUri,
          savedPath: item.savedPath,
          filename: item.n,
          mimeType: item.mimeType,
          isAudio: Boolean(item.a),
          isImage: Boolean(item.isImage),
        });
        if (!res?.ok) {
          triggerToast(
            curT.historyOpenNotFoundTitle,
            res?.error === 'NO_PLAYER' ? curT.historyOpenNoPlayerBody : curT.historyOpenNotFoundBody,
            'bell'
          );
          return;
        }
        if (res.uri && res.uri !== item.savedUri) {
          setHistory((prev) =>
            prev.map((h) => (h.id === item.id ? { ...h, savedUri: res.uri } : h))
          );
        }
      } catch {
        triggerToast(curT.historyOpenNotFoundTitle, curT.historyOpenNotFoundBody, 'bell');
      }
      return;
    }

    if (!item.sourceUrl) {
      triggerToast(curT.historyOpenNotFoundTitle, curT.historyOpenWebErrorBody, 'bell');
      return;
    }

    setHistoryPreviewItem({ entry: item, streamUrl: null, loading: true });
    try {
      const infoRes = await fetch(apiUrl('/api/info'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ url: item.sourceUrl }),
      });
      if (!infoRes.ok) throw new Error('INFO_FAIL');
      const info: ServerMediaInfo = await infoRes.json();
      const streamUrl = item.isImage
        ? info.imageOptions?.[0]?.directUrl || info.thumbnail || null
        : item.a
          ? info.fallbackAudioUrl || info.audioOptions?.[0]?.directUrl || info.previewUrl || null
          : info.previewUrl || info.fallbackStreamUrl || info.videoOptions?.[0]?.directUrl || null;
      if (!streamUrl) {
        setHistoryPreviewItem(null);
        triggerToast(curT.historyOpenNotFoundTitle, curT.historyOpenWebErrorBody, 'bell');
        return;
      }
      setHistoryPreviewItem({ entry: item, streamUrl, loading: false });
    } catch {
      setHistoryPreviewItem(null);
      triggerToast(curT.historyOpenNotFoundTitle, curT.historyOpenWebErrorBody, 'bell');
    }
  };

  const handleShareHistoryItem = async (item: HistoryEntry) => {
    const curT = UI_TEXT[langRef.current];
    const displayTitle = langRef.current === 'en' && item.enName ? item.enName : item.n;
    const safeLink = safeHttpUrl(item.sourceUrl);
    const isCompleted = (item.status || 'completed') === 'completed';

    if (Capacitor.isNativePlatform()) {
      if (isCompleted) {
        try {
          const res = await TanzeelatiMedia.shareSavedMedia({
            uri: item.savedUri,
            savedPath: item.savedPath,
            filename: item.n,
            mimeType: item.mimeType,
            chooserTitle: curT.historyShareBtn,
            isAudio: Boolean(item.a),
            isImage: Boolean(item.isImage),
          });
          if (res?.ok) {
            if (res.uri && res.uri !== item.savedUri) {
              setHistory((prev) =>
                prev.map((h) => (h.id === item.id ? { ...h, savedUri: res.uri } : h))
              );
            }
            return;
          }
          if (safeLink) {
            await TanzeelatiMedia.shareAppLink({
              title: displayTitle,
              text: displayTitle,
              url: safeLink,
              chooserTitle: curT.historyShareBtn,
            });
            return;
          }
          triggerToast(curT.historyShareErrorTitle, curT.historyShareNoFileBody, 'bell');
          return;
        } catch {
          if (safeLink) {
            try {
              await TanzeelatiMedia.shareAppLink({
                title: displayTitle,
                text: displayTitle,
                url: safeLink,
                chooserTitle: curT.historyShareBtn,
              });
              return;
            } catch {}
          }
          triggerToast(curT.historyShareErrorTitle, curT.historyShareNoFileBody, 'bell');
          return;
        }
      }

      if (safeLink) {
        try {
          await TanzeelatiMedia.shareAppLink({
            title: displayTitle,
            text: displayTitle,
            url: safeLink,
            chooserTitle: curT.historyShareBtn,
          });
        } catch {
          triggerToast(curT.historyShareErrorTitle, curT.historyShareNoFileBody, 'bell');
        }
      } else {
        triggerToast(curT.historyShareErrorTitle, curT.historyShareNoFileBody, 'bell');
      }
      return;
    }

    if (safeLink && typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
      try {
        await navigator.share({ title: displayTitle, url: safeLink });
        return;
      } catch (err: any) {
        if (err?.name === 'AbortError') return;
      }
    }

    if (safeLink) {
      await handleCopyHistoryUrl(safeLink);
    } else {
      triggerToast(curT.historyShareErrorTitle, curT.historyShareNoFileBody, 'bell');
    }
  };

  const handleRemoveHistoryItem = (entryId: string) => {
    setHistory((prev) => prev.filter((item) => item.id !== entryId));
  };

  const handleRetryHistoryItem = (item: HistoryEntry) => {
    if (item.status === 'paused') {
      if (bgJobs.some((b) => b.jobId === item.id)) {
        handleResumeBgJob(item.id);
        return;
      }
      if (activeSessionRef.current?.jobId === item.id && dlPhase === 'paused') {
        void handleResumeDownload();
        return;
      }
    }
    if (!item.sourceUrl) return;
    handleRemoveHistoryItem(item.id);
    const fmt = item.formatKey || (item.isImage ? 'img-best' : item.a ? 'mp3-320' : '1080p');
    const job = buildQueuedJobFromState(
      item.sourceUrl,
      item.a,
      fmt,
      null,
      stripMediaExt(item.n),
      Boolean(item.isImage)
    );
    enqueueDownloadJob(job, false);
  };

  const safeHttpUrl = (raw?: string): string | null => {
    if (!raw) return null;
    const trimmed = raw.trim();
    if (/^https?:\/\//i.test(trimmed)) return trimmed;
    return null;
  };

  const formatShortLinkUrl = (rawUrl: string): string => {
    try {
      const u = new URL(rawUrl);
      const host = u.hostname.replace(/^www\./i, '');
      const rest = `${u.pathname === '/' ? '' : u.pathname}${u.search}`;
      const combined = `${host}${rest}`;
      return combined.length > 42 ? `${combined.slice(0, 42)}…` : combined;
    } catch {
      const stripped = rawUrl.replace(/^https?:\/\/(?:www\.)?/i, '');
      return stripped.length > 42 ? `${stripped.slice(0, 42)}…` : stripped;
    }
  };

  const handleCopyHistoryUrl = async (rawUrl?: string) => {
    const safe = safeHttpUrl(rawUrl);
    if (!safe) return;
    const curT = UI_TEXT[langRef.current];
    const copied = await writeClipboardSafely(safe);
    triggerToast(curT.historyCopiedLinkToast, copied ? formatShortLinkUrl(safe) : safe);
  };

  const handleLoadHistoryUrl = (item: HistoryEntry) => {
    const safe = safeHttpUrl(item.sourceUrl);
    if (!safe) return;
    const curT = UI_TEXT[langRef.current];
    setHistoryPreviewItem(null);
    lastAutoResolvedUrlRef.current = '';
    const prevUrl = url.trim();
    setUrl(safe);
    setMode(item.isImage ? 'image' : item.a ? 'audio' : 'video');
    setMainPreviewActive(false);
    setMainPreviewMode('video');
    if (prevUrl === safe) {
      if (customVideoMeta?.resolvedUrl === safe) {
        setIsRevealed(true);
      } else {
        setTimeout(() => void handleFetch(), 0);
      }
    }
    switchTab('D');
    triggerToast(curT.historyLoadedLinkTitle, curT.historyLoadedLinkBody);
  };

  const handleDownloadToggle = () => {
    const targetUrl = url.trim() || customVideoMeta?.resolvedUrl || '';
    const isBusy = isDownloading || dlPhase === 'paused' || Boolean(activeSessionRef.current);

    if (isBusy) {
      const cleanInput = targetUrl ? extractUrlFromText(targetUrl) || targetUrl : '';
      if (cleanInput && customVideoMeta && customVideoMeta.resolvedUrl === cleanInput) {
        const job = buildQueuedJobFromState(
          cleanInput,
          mode === 'audio',
          qv,
          customVideoMeta,
          customFilenameStem,
          mode === 'image'
        );
        enqueueDownloadJob(job, true);
        return;
      }
      if (dlPhase === 'paused' && activeSessionRef.current) {
        handleResumeDownload();
        return;
      }
      if (isDownloading) {
        handleCancelDownload();
        return;
      }
    }

    if (!targetUrl) {
      triggerToast(t.warningTitle, t.pasteUrlFirst, 'bell');
      document.getElementById('url')?.focus();
      return;
    }
    setIsEditingFilename(false);
    startRealDownload(targetUrl, mode === 'audio', qv, undefined, customFilenameStem, mode === 'image');
  };

  // Apply and start/queue download directly from Share / Caught Video Sheet
  const handleDownloadFromCaught = () => {
    if (!caughtVideo) return;
    const nextMeta = {
      title: caughtVideo.title,
      author: caughtVideo.author,
      duration: caughtVideo.duration,
      thumbnail: caughtVideo.thumbnail,
      previewUrl: caughtVideo.previewUrl,
      embedUrl: caughtVideo.embedUrl,
      resolvedUrl: caughtVideo.url,
      fallbackStreamUrl: caughtVideo.fallbackStreamUrl,
      fallbackAudioUrl: caughtVideo.fallbackAudioUrl,
      isPhotoPost: caughtVideo.isPhotoPost,
      videoOptions: caughtVideo.videoOptions,
      audioOptions: caughtVideo.audioOptions,
      imageOptions: caughtVideo.imageOptions,
      mediaItems: caughtVideo.mediaItems,
    };
    const chosenRename = caughtFilenameStem;
    const job = buildQueuedJobFromState(
      caughtVideo.url,
      caughtMode === 'audio',
      caughtQuality,
      nextMeta,
      chosenRename,
      caughtMode === 'image'
    );
    const isBusy = isDownloading || dlPhase === 'paused' || Boolean(activeSessionRef.current);
    setCaughtPreviewActive(false);
    setIsEditingCaughtFilename(false);
    setCaughtVideo(null);
    switchTab('D');
    if (!isBusy) {
      setUrl(caughtVideo.url);
      setCustomVideoMeta(nextMeta);
      setCustomFilenameStem(chosenRename);
      setIsEditingFilename(false);
      setMainPreviewActive(false);
      setMainPreviewMode(caughtVideo.previewUrl ? 'video' : caughtVideo.embedUrl ? 'embed' : 'none');
      setIsRevealed(true);
      setMode(caughtMode);
      setQv(caughtQuality);
    }
    enqueueDownloadJob(job, isBusy);
  };

  // Just load the caught video into the input
  const handleOpenCaughtInApp = () => {
    if (!caughtVideo) return;
    setUrl(caughtVideo.url);
    setCustomVideoMeta({
      title: caughtVideo.title,
      author: caughtVideo.author,
      duration: caughtVideo.duration,
      thumbnail: caughtVideo.thumbnail,
      previewUrl: caughtVideo.previewUrl,
      embedUrl: caughtVideo.embedUrl,
      resolvedUrl: caughtVideo.url,
      fallbackStreamUrl: caughtVideo.fallbackStreamUrl,
      fallbackAudioUrl: caughtVideo.fallbackAudioUrl,
      isPhotoPost: caughtVideo.isPhotoPost,
      videoOptions: caughtVideo.videoOptions,
      audioOptions: caughtVideo.audioOptions,
      imageOptions: caughtVideo.imageOptions,
      mediaItems: caughtVideo.mediaItems,
    });
    setCustomFilenameStem(caughtFilenameStem);
    setIsEditingFilename(false);
    setMainPreviewActive(false);
    setMainPreviewMode(caughtVideo.previewUrl ? 'video' : caughtVideo.embedUrl ? 'embed' : 'none');
    setIsRevealed(true);
    setMode(caughtMode);
    setQv(caughtQuality);
    setCaughtPreviewActive(false);
    setIsEditingCaughtFilename(false);
    setCaughtVideo(null);
    switchTab('D');
  };

  const triggerToast = (title: string, body: string, icon: 'check' | 'bell' | 'clipboard' = 'check') => {
    setToastMsg({ title, body, icon });
    setTimeout(() => {
      setToastMsg((prev) => (prev?.title === title ? null : prev));
    }, 3500);
  };

  const toggleDevNotif = async () => {
    const curT = UI_TEXT[langRef.current];
    if (devNotifOn) {
      setDevNotifOn(false);
      try {
        localStorage.setItem('dev-notif', '0');
      } catch {}
      setDevNotifMsg('');
      return;
    }
    try {
      if (typeof Notification === 'undefined') {
        setDevNotifMsg(curT.notifUnsupported);
        return;
      }
      const p = Notification.permission === 'granted' ? 'granted' : await Notification.requestPermission();
      if (p === 'granted') {
        setDevNotifOn(true);
        try {
          localStorage.setItem('dev-notif', '1');
        } catch {}
        setDevNotifMsg('');
        new Notification(curT.appName, { body: curT.notifActivated });
      } else {
        setDevNotifMsg(curT.notifDenied);
      }
    } catch {
      setDevNotifMsg(curT.notifError);
    }
  };

  const runThemeTransition = (apply: () => void, el?: HTMLElement | null) => {
    const doc = document as any;
    const reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (doc.startViewTransition && !reduced) {
      try {
        const r = el ? el.getBoundingClientRect() : null;
        const x = r ? r.left + r.width / 2 : window.innerWidth / 2;
        const y = r ? r.top + r.height / 2 : 0;
        const rad = Math.hypot(Math.max(x, window.innerWidth - x), Math.max(y, window.innerHeight - y));
        const vt = doc.startViewTransition(() => {
          flushSync(apply);
        });
        vt.ready
          .then(() => {
            document.documentElement.animate(
              { clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${rad}px at ${x}px ${y}px)`] },
              { duration: 700, easing: 'cubic-bezier(0.4, 0, 0.2, 1)', pseudoElement: '::view-transition-new(root)' }
            );
          })
          .catch(() => {});
        return;
      } catch {}
    }
    if (!reduced) {
      document.documentElement.classList.add('tt');
      apply();
      setTimeout(() => document.documentElement.classList.remove('tt'), 550);
      return;
    }
    apply();
  };

  const handleThemeToggle = (e?: React.MouseEvent) => {
    setSpinThm(true);
    setTimeout(() => setSpinThm(false), 700);
    const next: 'light' | 'dark' = isDarkNow() ? 'light' : 'dark';
    runThemeTransition(() => {
      setThemeState(next);
      document.documentElement.dataset.theme = next;
    }, e?.currentTarget as HTMLElement | undefined);
  };

  const handleThemeChipSelect = (nextTheme: 'auto' | 'light' | 'dark', el?: HTMLElement | null) => {
    setSpinThm(true);
    setTimeout(() => setSpinThm(false), 700);
    runThemeTransition(() => {
      setThemeState(nextTheme);
      if (nextTheme === 'auto') {
        delete document.documentElement.dataset.theme;
      } else {
        document.documentElement.dataset.theme = nextTheme;
      }
    }, el);
  };

  const handleAccSelect = (nextAcc: string) => {
    const reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (!reduced) {
      document.documentElement.classList.add('tt');
      setAccKey(nextAcc);
      setTimeout(() => document.documentElement.classList.remove('tt'), 550);
    } else {
      setAccKey(nextAcc);
    }
  };

  const handleLanguageSwitch = (nextLang: AppLang) => {
    if (nextLang === lang) return;
    setLang(nextLang);
  };

  const EMAIL_RE = /^\S+@\S+\.\S+$/;

  const mapFirebaseAuthError = (err: any): string => {
    const code = typeof err?.code === 'string' ? err.code : '';
    if (code === 'auth/invalid-email') return t.authErrInvalidEmail;
    if (code === 'auth/weak-password') return t.authErrShortPassword;
    if (code === 'auth/email-already-in-use') return t.authErrEmailInUse;
    if (
      code === 'auth/wrong-password' ||
      code === 'auth/user-not-found' ||
      code === 'auth/invalid-credential'
    ) {
      return t.authErrWrongCredentials;
    }
    if (code === 'auth/operation-not-allowed') return t.authErrProviderDisabled;
    if (code === 'auth/too-many-requests') return t.authErrTooManyRequests;
    return t.googleAuthFailed;
  };

  const handleEmailAuthSubmit = async () => {
    if (isSubmittingEmailAuth) return;
    const email = authEmail.trim();
    const password = authPassword;
    setAuthError('');
    setAuthInfo('');

    if (!EMAIL_RE.test(email)) {
      setAuthError(t.authErrInvalidEmail);
      return;
    }
    if (password.length < 6) {
      setAuthError(t.authErrShortPassword);
      return;
    }

    setIsSubmittingEmailAuth(true);
    try {
      if (authMode === 'up') {
        const cred = await signUpWithEmail(email, password, authName);
        setFirebaseUser(cred.user);
        setAuthPassword('');
        setAuthName('');
        triggerToast(t.accountToastTitle, t.authSignedUpToast);
      } else {
        const cred = await signInWithEmail(email, password);
        setFirebaseUser(cred.user);
        setAuthPassword('');
        triggerToast(t.accountToastTitle, t.authSignedInToast);
      }
    } catch (err: any) {
      setAuthError(mapFirebaseAuthError(err));
    } finally {
      setIsSubmittingEmailAuth(false);
    }
  };

  const handlePasswordReset = async () => {
    const email = authEmail.trim();
    setAuthInfo('');
    if (!EMAIL_RE.test(email)) {
      setAuthError(t.authErrInvalidEmail);
      return;
    }
    setAuthError('');
    try {
      await resetPasswordWithEmail(email);
      setAuthInfo(t.authResetSent);
    } catch (err: any) {
      setAuthError(mapFirebaseAuthError(err) || t.authResetFailed);
    }
  };

  const handleCheckVerification = async () => {
    if (isCheckingVerify) return;
    setIsCheckingVerify(true);
    setAuthError('');
    setAuthInfo('');
    try {
      const reloaded = await reloadAuthUser();
      if (reloaded) {
        setFirebaseUser(reloaded);
        if (reloaded.emailVerified) {
          setVerifyTick((v) => v + 1);
          triggerToast(t.syncToastTitle, t.authVerifiedNowToast);
        } else {
          setAuthError(t.authNotVerifiedYet);
        }
      }
    } catch {
      setAuthError(t.syncErrorBody);
    } finally {
      setIsCheckingVerify(false);
    }
  };

  const handleResendVerification = async () => {
    if (!firebaseUser) return;
    setAuthError('');
    try {
      await resendVerificationEmail(firebaseUser);
      setAuthInfo(t.authVerifyResentInfo);
    } catch (err: any) {
      setAuthError(mapFirebaseAuthError(err));
    }
  };

  const mapGoogleAuthError = (err: any): string => {
    const code = typeof err?.code === 'string' ? err.code : '';
    const msg = typeof err?.message === 'string' ? err.message : '';
    if (
      code === 'auth/popup-closed-by-user' ||
      code === 'auth/cancelled-popup-request' ||
      msg === 'CANCELLED'
    ) {
      return t.googleAuthCancelled;
    }
    if (code === 'auth/popup-blocked') return t.googleAuthBlocked;
    if (code === 'auth/unauthorized-domain') return t.googleAuthUnauthorizedDomain;
    if (code === 'auth/operation-not-allowed') return t.googleAuthNotEnabled;
    if (code === 'auth/network-request-failed') return t.googleAuthNetwork;
    return t.googleAuthFailed;
  };

  // Firebase Google Account handlers
  const handleGoogleAuth = async () => {
    if (isSigningInGoogle) return;
    setAuthError('');
    setAuthInfo('');
    setSyncError('');
    setIsSigningInGoogle(true);
    try {
      const cred = await signInWithGoogle(() =>
        TanzeelatiMedia.signInWithGoogleNative(FIREBASE_PUBLIC_CONFIG)
      );
      if (cred?.user) {
        triggerToast(t.accountToastTitle, t.googleLinked);
      }
    } catch (err: any) {
      setAuthError(mapGoogleAuthError(err));
    } finally {
      setIsSigningInGoogle(false);
    }
  };

  const handleSyncNow = async () => {
    if (!firebaseUser || !firebaseUser.emailVerified || isSyncingCloud) return;
    setIsSyncingCloud(true);
    setSyncError('');
    try {
      await syncUserProfile(firebaseUser);
      const pending = historyRef.current
        .filter(
          (h) =>
            (h.status || 'completed') === 'completed' &&
            (!h.synced || !cloudIdsRef.current.has(sanitizeDownloadId(h.id)))
        )
        .map((h) => toCloudDownload(h));
      if (pending.length > 0) {
        await uploadDownloadItems(firebaseUser.uid, pending, cloudIdsRef.current);
        setHistory((prev) =>
          prev.map((h) =>
            (h.status || 'completed') === 'completed' ? { ...h, synced: true } : h
          )
        );
      }
      await saveUserPreferences(firebaseUser.uid, {
        lang,
        theme,
        accKey: (ACC_LABELS[accKey] ? accKey : 'green') as CloudPreferences['accKey'],
        dockPos,
        fontFamily,
        fontSizeScale,
      });
      setLastSyncedAt(Date.now());
      setSyncError('');
      triggerToast(t.syncToastTitle, t.syncToastBody);
    } catch {
      setSyncError(t.syncErrorStatus);
      triggerToast(t.syncToastTitle, t.syncErrorBody, 'bell');
    } finally {
      setIsSyncingCloud(false);
    }
  };

  const handleUnlink = async () => {
    try {
      await signOutGoogle();
      setAuthError('');
      setAuthInfo('');
      try {
        localStorage.removeItem('link-v1');
      } catch {}
      triggerToast(t.accountToastTitle, t.signOutToast);
    } catch {
      triggerToast(t.accountToastTitle, t.syncErrorBody, 'bell');
    }
  };

  const isLinked = Boolean(firebaseUser);
  const isGoogleLinked = Boolean(
    firebaseUser?.providerData?.some((p) => p.providerId === 'google.com')
  );
  const isEmailVerified = Boolean(firebaseUser?.emailVerified);
  const linkedEmail = firebaseUser?.email || '';
  const linkedPhoto = firebaseUser?.photoURL || '';
  const linkedDisplayName =
    firebaseUser?.displayName ||
    (linkedEmail && linkedEmail.includes('@') ? linkedEmail.split('@')[0] : linkedEmail) ||
    '';

  const backArrowTransform = lang === 'en' ? 'rotate(90deg)' : 'rotate(-90deg)';
  const rowChevronTransform = lang === 'en' ? 'rotate(-90deg)' : 'rotate(90deg)';

  const activeUpdateTitle = updateInfo
    ? lang === 'ar'
      ? updateInfo.titleAr
      : updateInfo.titleEn
    : '';
  const activeUpdateFeatures = updateInfo
    ? lang === 'ar'
      ? updateInfo.featuresAr
      : updateInfo.featuresEn
    : [];
  const formattedUpdateDate = (() => {
    const raw = updateInfo?.date?.trim();
    if (!raw) return '';
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(raw);
    return m ? `${m[3]}-${m[2]}-${m[1]}` : raw;
  })();

  return (
    <div className="min-h-screen">
      <main>
        {/* Header with new brand logo + quick language toggle + circular ripple theme button */}
        <div className="hd">
          <div className="brand">
            <svg className="logo" width="42" height="37" viewBox="0 3 48 42" aria-hidden="true">
              <rect
                x="2"
                y="5"
                width="44"
                height="38"
                rx="13"
                fill="var(--card)"
                stroke="var(--lbd)"
                strokeWidth="1.2"
              />
              <rect x="6" y="9" width="36" height="30" rx="9" fill="var(--ab, #059669)" />
              <path
                className="arrow"
                d="M24 14.5v12M18 21.5l6 6 6-6"
                fill="none"
                stroke="var(--lar)"
                strokeWidth="3.4"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
              <path
                className="tray"
                d="M18 33h12"
                fill="none"
                stroke="var(--lar)"
                strokeWidth="3.4"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
            <h1>{t.appName}</h1>
          </div>
          <button
            id="thm"
            className={spinThm ? 'spin' : ''}
            onClick={handleThemeToggle}
            aria-label={t.toggleThemeAria}
          >
            {isDarkNow() ? (
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
                <circle cx="12" cy="12" r="4" />
                <path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
              </svg>
            ) : (
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="M21 12.8A9 9 0 1111.2 3a7 7 0 009.8 9.8z" />
              </svg>
            )}
          </button>
        </div>

        <p className="sub lead">{t.tagline}</p>

        {/* Tab: Download (#pD) */}
        {curTab === 'D' && (
        <div id="pD" className={tabDirection}>
          <section className="card">
            <div className="row">
              <div className="url-wrap">
                <input
                  type="text"
                  id="url"
                  placeholder="https://"
                  aria-label={t.videoUrlLabel}
                  inputMode="url"
                  autoComplete="off"
                  value={url}
                  onChange={(e) => handleUrlInputChange(e.target.value)}
                  onKeyDown={(e) => e.key === 'Enter' && handleFetch()}
                />
                {url.trim().length > 0 ? (
                  <button
                    type="button"
                    className="url-clear"
                    aria-label={t.clearUrlLabel}
                    title={t.clearUrlLabel}
                    onClick={() => {
                      resolveEpochRef.current += 1;
                      lastAutoResolvedUrlRef.current = '';
                      setUrl('');
                      setCustomVideoMeta(null);
                      setCustomFilenameStem('');
                      setIsEditingFilename(false);
                      setMainPreviewActive(false);
                      setMainPreviewMode('video');
                      setIsRevealed(false);
                      resetPlaylistState();
                    }}
                  >
                    <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round">
                      <path d="M18 6L6 18M6 6l12 12" />
                    </svg>
                  </button>
                ) : (
                  <button
                    type="button"
                    className="url-quick-paste"
                    aria-label={t.pasteBtn}
                    title={t.pasteBtn}
                    onClick={() => checkClipboard(false)}
                  >
                    <ClipboardPaste size={17} strokeWidth={2.2} />
                  </button>
                )}
              </div>
              <button
                id="fetch"
                disabled={isFetching}
                onClick={handleFetch}
                aria-label={isFetching ? t.fetching : t.fetch}
                title={isFetching ? t.fetching : t.fetch}
              >
                {isFetching ? (
                  <Loader2 size={20} strokeWidth={2.4} className="upd-spin" />
                ) : (
                  <ScanSearch size={21} strokeWidth={2.3} />
                )}
              </button>
            </div>
            {(() => {
              const cleanNow = extractUrlFromText(url) || url.trim();
              const dupMatch = cleanNow ? findPreviousDownloads(cleanNow, history) : null;
              if (!dupMatch) return null;
              const dupTitle =
                dupMatch.hasVideo && dupMatch.hasAudio
                  ? t.dupAlertTitleBoth
                  : dupMatch.hasAudio
                    ? t.dupAlertTitleAudio
                    : dupMatch.hasImage && !dupMatch.hasVideo
                      ? t.dupAlertTitleImage
                      : t.dupAlertTitleVideo;
              return (
                <div className="dup-alert-banner" role="status">
                  <div className="dup-alert-ico" aria-hidden="true">
                    <AlertTriangle size={16} strokeWidth={2.3} />
                  </div>
                  <div className="dup-alert-body">
                    <b>{dupTitle}</b>
                    <span>{t.dupAlertHint}</span>
                  </div>
                  <button
                    type="button"
                    className="dup-alert-btn"
                    onClick={() => switchTab('S')}
                  >
                    {t.dupAlertViewHistory}
                  </button>
                </div>
              );
            })()}
            {(() => {
              const cleanNow = extractUrlFromText(url) || url.trim();
              const plDetect = extractYouTubePlaylistId(cleanNow);
              if (plDetect && !plDetect.isDedicatedPlaylist && !playlistInfo && !playlistLoading) {
                return (
                  <div className="pl-detect-banner">
                    <div className="pl-detect-info">
                      <ListVideo size={17} strokeWidth={2.2} />
                      <span>{t.playlistBannerTitle}</span>
                    </div>
                    <button
                      type="button"
                      className="pl-detect-btn"
                      onClick={() => void fetchPlaylistInfo(cleanNow, false)}
                    >
                      {t.playlistOpenBtn}
                    </button>
                  </div>
                );
              }
              return null;
            })()}
            {playlistLoading && (
              <div className="pl-loading-box" role="status">
                <Loader2 size={18} strokeWidth={2.3} className="upd-spin" />
                <span>{t.playlistLoading}</span>
              </div>
            )}
            {playlistInfo && !playlistLoading && (() => {
              const availItems = playlistInfo.items.filter((it) => !it.unavailable);
              const allAvailSelected =
                availItems.length > 0 &&
                availItems.every((it) => playlistSelectedIds.has(it.id));
              const qNorm = playlistSearch.trim().toLowerCase();
              const visibleItems = qNorm
                ? playlistInfo.items.filter(
                    (it) =>
                      it.title.toLowerCase().includes(qNorm) ||
                      it.author.toLowerCase().includes(qNorm)
                  )
                : playlistInfo.items;
              const selectedCount = availItems.filter((it) =>
                playlistSelectedIds.has(it.id)
              ).length;
              const plOpts =
                playlistMode === 'audio' ? OPTIONS_I18N[lang].audio : OPTIONS_I18N[lang].video;

              return (
                <div className="pl-card">
                  <div className="pl-head">
                    <div className="pl-head-ico" aria-hidden="true">
                      <ListVideo size={19} strokeWidth={2.2} />
                    </div>
                    <div className="pl-head-meta">
                      <b>{playlistInfo.title || t.playlistTitle}</b>
                      <span>
                        {playlistInfo.author} · {t.playlistVideosCount(playlistInfo.items.length)}
                      </span>
                    </div>
                    <button
                      type="button"
                      className="pl-close-btn"
                      aria-label={t.playlistCloseAria}
                      title={t.playlistCloseAria}
                      onClick={() => resetPlaylistState()}
                    >
                      <X size={16} strokeWidth={2.4} />
                    </button>
                  </div>

                  <div className="pl-opts-row">
                    <div className="pl-mode-seg" role="tablist">
                      <button
                        type="button"
                        role="tab"
                        aria-selected={playlistMode === 'video'}
                        className={playlistMode === 'video' ? 'on' : ''}
                        onClick={() => {
                          setPlaylistMode('video');
                          setPlaylistQuality(
                            pickPreferredQualityKey(
                              'video',
                              OPTIONS_I18N[lang].video.map((o) => o[0])
                            )
                          );
                        }}
                      >
                        <Film size={14} strokeWidth={2.2} />
                        <span>{t.videoTab}</span>
                      </button>
                      <button
                        type="button"
                        role="tab"
                        aria-selected={playlistMode === 'audio'}
                        className={playlistMode === 'audio' ? 'on' : ''}
                        onClick={() => {
                          setPlaylistMode('audio');
                          setPlaylistQuality(
                            pickPreferredQualityKey(
                              'audio',
                              OPTIONS_I18N[lang].audio.map((o) => o[0])
                            )
                          );
                        }}
                      >
                        <Music size={14} strokeWidth={2.2} />
                        <span>{t.audioTab}</span>
                      </button>
                    </div>
                    <select
                      className="pl-quality-sel"
                      aria-label={t.qualityLabel}
                      value={playlistQuality}
                      onChange={(e) => setPlaylistQuality(e.target.value)}
                    >
                      {plOpts.map(([k, lbl]) => (
                        <option key={k} value={k}>
                          {lbl}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div className="pl-toolbar">
                    <button
                      type="button"
                      className="pl-sel-all-btn"
                      onClick={() => {
                        if (allAvailSelected) {
                          setPlaylistSelectedIds(new Set());
                        } else {
                          setPlaylistSelectedIds(new Set(availItems.map((it) => it.id)));
                        }
                      }}
                    >
                      <span className={`pl-check-box ${allAvailSelected ? 'on' : ''}`}>
                        {allAvailSelected && <Check size={12} strokeWidth={3} />}
                      </span>
                      <span>{allAvailSelected ? t.playlistDeselectAll : t.playlistSelectAll}</span>
                    </button>
                    <span className="pl-count-badge">
                      {t.playlistSelectedCount(selectedCount, availItems.length)}
                    </span>
                  </div>

                  {playlistInfo.items.length >= 8 && (
                    <div className="pl-search-wrap">
                      <Search size={14} strokeWidth={2.2} />
                      <input
                        type="text"
                        className="pl-search-input"
                        placeholder={t.playlistSearchPlaceholder}
                        value={playlistSearch}
                        onChange={(e) => setPlaylistSearch(e.target.value)}
                      />
                    </div>
                  )}

                  <div className="pl-list" role="list">
                    {visibleItems.map((it) => {
                      const isSel = !it.unavailable && playlistSelectedIds.has(it.id);
                      return (
                        <button
                          key={it.id}
                          type="button"
                          role="listitem"
                          disabled={Boolean(it.unavailable)}
                          className={`pl-item ${isSel ? 'sel' : ''} ${it.unavailable ? 'dis' : ''}`}
                          onClick={() => {
                            if (it.unavailable) return;
                            setPlaylistSelectedIds((prev) => {
                              const next = new Set(prev);
                              if (next.has(it.id)) next.delete(it.id);
                              else next.add(it.id);
                              return next;
                            });
                          }}
                        >
                          <span className={`pl-check-box ${isSel ? 'on' : ''}`} aria-hidden="true">
                            {isSel && <Check size={12} strokeWidth={3} />}
                          </span>
                          <span className="pl-thumb-wrap">
                            <img
                              src={it.thumbnail}
                              alt=""
                              loading="lazy"
                              referrerPolicy="no-referrer"
                            />
                            <span className="pl-idx-chip">{it.index}</span>
                            {it.duration && <span className="pl-dur-chip">{it.duration}</span>}
                          </span>
                          <span className="pl-item-meta">
                            <b>{it.unavailable ? t.playlistUnavailable : it.title}</b>
                            {!it.unavailable && (
                              <span>
                                {findPreviousDownloads(it.url, history)
                                  ? `${it.author ? `${it.author} · ` : ''}${t.dupAlertPlaylistChip}`
                                  : it.author}
                              </span>
                            )}
                          </span>
                        </button>
                      );
                    })}
                  </div>

                  <button
                    type="button"
                    className="pl-dl-btn"
                    disabled={selectedCount === 0}
                    onClick={enqueuePlaylistItems}
                  >
                    <Download size={18} strokeWidth={2.4} />
                    <span>{t.playlistDownloadSelected(selectedCount)}</span>
                  </button>
                </div>
              );
            })()}
            <div className={`reveal ${isRevealed && !playlistInfo && !playlistLoading ? 'open' : ''}`} id="rv">
              <div>
                <div className="pv-wrap">
                  <div className="pv-head-row">
                    <div className="pv-head-meta">
                      <b>{currentVideoTitle}</b>
                      <span>
                        {currentVideoAuthor} · {currentVideoDuration}
                      </span>
                    </div>
                    {(customVideoMeta?.previewUrl || customVideoMeta?.embedUrl) && (
                      <button
                        type="button"
                        className="ghost pv-toggle-btn"
                        aria-label={mainPreviewActive ? t.hidePreviewBtn : t.previewVideoBtn}
                        title={mainPreviewActive ? t.hidePreviewBtn : t.previewVideoBtn}
                        onClick={() => {
                          if (mainPreviewActive) {
                            setMainPreviewActive(false);
                          } else {
                            setMainPreviewMode(
                              customVideoMeta?.previewUrl
                                ? 'video'
                                : customVideoMeta?.embedUrl
                                  ? 'embed'
                                  : 'none'
                            );
                            setMainPreviewActive(true);
                          }
                        }}
                      >
                        {mainPreviewActive ? (
                          <EyeOff size={18} strokeWidth={2.2} />
                        ) : (
                          <Play size={17} fill="currentColor" strokeWidth={2} />
                        )}
                      </button>
                    )}
                  </div>

                  {(() => {
                    const playableVideo = resolvePreviewSrc(customVideoMeta?.previewUrl);
                    const embedSrc = customVideoMeta?.embedUrl;
                    if (!customVideoMeta?.thumbnail && !playableVideo && !embedSrc) return null;

                    if (mainPreviewActive) {
                      if (mainPreviewMode === 'video' && playableVideo) {
                        return (
                          <div className="pv-player-box">
                            <video
                              className="pv-video"
                              src={playableVideo}
                              poster={customVideoMeta?.thumbnail}
                              controls
                              autoPlay
                              playsInline
                              preload="metadata"
                              onError={() => {
                                if (embedSrc) setMainPreviewMode('embed');
                                else setMainPreviewMode('none');
                              }}
                            />
                          </div>
                        );
                      }
                      if (mainPreviewMode === 'embed' && embedSrc) {
                        return (
                          <div className="pv-player-box">
                            <iframe
                              className="pv-embed"
                              src={embedSrc}
                              title={currentVideoTitle}
                              allow="autoplay; encrypted-media; picture-in-picture"
                              allowFullScreen
                              referrerPolicy="strict-origin-when-cross-origin"
                            />
                          </div>
                        );
                      }
                      return <p className="pv-unavail">{t.videoPreviewUnavailable}</p>;
                    }

                    return (
                      <div className="pv-player-box">
                        <button
                          type="button"
                          className="pv-poster-btn"
                          onClick={() => {
                            if (playableVideo) {
                              setMainPreviewMode('video');
                              setMainPreviewActive(true);
                            } else if (embedSrc) {
                              setMainPreviewMode('embed');
                              setMainPreviewActive(true);
                            }
                          }}
                          aria-label={t.previewVideoBtn}
                        >
                          {customVideoMeta?.thumbnail && (
                            <img
                              src={customVideoMeta.thumbnail}
                              alt={currentVideoTitle}
                              referrerPolicy="no-referrer"
                            />
                          )}
                          <span className="pv-poster-scrim" aria-hidden="true"></span>
                          {(playableVideo || embedSrc) && (
                            <span className="pv-play-core">
                              <Play size={22} fill="currentColor" strokeWidth={2} />
                            </span>
                          )}
                        </button>
                      </div>
                    );
                  })()}
                </div>
              </div>
            </div>

            {(() => {
              const hasAnyInput = url.trim().length > 0;
              const isValidCandidate = hasAnyInput && isDownloadableUrlCandidate(url);
              const cleanUrlNow = extractUrlFromText(url) || url.trim();
              const matchesResolved =
                !customVideoMeta?.resolvedUrl || customVideoMeta.resolvedUrl === cleanUrlNow;
              const hasVideoOpts = (customVideoMeta?.videoOptions?.length || 0) > 0;
              const hasAudioOpts = (customVideoMeta?.audioOptions?.length || 0) > 0;
              const hasImageOpts = (customVideoMeta?.imageOptions?.length || 0) > 0;
              const carouselItems = customVideoMeta?.mediaItems || [];
              const canShowQualityOptions = Boolean(
                isValidCandidate &&
                  customVideoMeta &&
                  matchesResolved &&
                  (hasVideoOpts || hasAudioOpts || hasImageOpts || carouselItems.length > 0)
              );

              if (playlistInfo || playlistLoading) {
                return null;
              }
              if (!canShowQualityOptions) {
                return (
                  <div className="q-composer-hint" role="status">
                    <EmojiIcon name="sparkles" size={18} />
                    <span>
                      {isFetching
                        ? t.resolvingQualities
                        : hasAnyInput && !isValidCandidate
                          ? t.invalidUrlHint
                          : t.qualityHiddenUntilLink}
                    </span>
                  </div>
                );
              }

              const availableModes: Array<'video' | 'audio' | 'image'> = [];
              if (hasVideoOpts) availableModes.push('video');
              if (hasAudioOpts) availableModes.push('audio');
              if (hasImageOpts) availableModes.push('image');
              const activeTabIdx = Math.max(0, availableModes.indexOf(mode));

              const selectedTuple = getQualityTuple(qv);
              const rawOpts =
                mode === 'image'
                  ? customVideoMeta?.imageOptions
                  : mode === 'video'
                    ? customVideoMeta?.videoOptions
                    : customVideoMeta?.audioOptions;
              const matchedOpt = rawOpts?.find((o) => o.key === qv) || rawOpts?.[0];
              const predictedExt = getPredictedExt(
                mode === 'audio',
                qv,
                matchedOpt?.directUrl,
                mode === 'image'
              );
              const defaultStem = customVideoMeta?.title
                ? sanitizeBaseFilename(customVideoMeta.title)
                : mode === 'image'
                  ? 'tanzeelati-photo'
                  : mode === 'audio'
                    ? 'tanzeelati-audio'
                    : 'tanzeelati-video';
              const activeStem = stripMediaExt(customFilenameStem) || defaultStem;
              const predictedName = `${sanitizeBaseFilename(activeStem)}.${predictedExt}`;
              const realSize =
                selectedTuple[3] && selectedTuple[3] !== '—'
                  ? selectedTuple[3]
                  : '—';

              const showCarousel =
                carouselItems.length > 1 || (mode === 'image' && carouselItems.length > 0);
              const targetUrlMain = customVideoMeta?.resolvedUrl || cleanUrlNow;

              return (
                <>
                  <div className="dl-card-sep" />

                  {availableModes.length > 1 && (
                    <div
                      className="mt"
                      id="mt"
                      data-m={mode}
                      data-cols={availableModes.length}
                      data-idx={activeTabIdx}
                      role="tablist"
                    >
                      <span className="pill"></span>
                      {hasVideoOpts && (
                        <button
                          className={mode === 'video' ? 'on' : ''}
                          data-m="video"
                          role="tab"
                          aria-label={t.videoTab}
                          onClick={() => handleModeChange('video')}
                        >
                          <Film size={16} strokeWidth={2.2} />
                          <span>{t.videoTab}</span>
                        </button>
                      )}
                      {hasAudioOpts && (
                        <button
                          className={mode === 'audio' ? 'on' : ''}
                          data-m="audio"
                          role="tab"
                          aria-label={t.audioTab}
                          onClick={() => handleModeChange('audio')}
                        >
                          <Music size={16} strokeWidth={2.2} />
                          <span>{t.audioTab}</span>
                        </button>
                      )}
                      {hasImageOpts && (
                        <button
                          className={mode === 'image' ? 'on' : ''}
                          data-m="image"
                          role="tab"
                          aria-label={t.photosTab}
                          onClick={() => handleModeChange('image')}
                        >
                          <ImageIcon size={16} strokeWidth={2.2} />
                          <span>{t.photosTab}</span>
                        </button>
                      )}
                    </div>
                  )}

                  {showCarousel && (() => {
                    const selectedItems = carouselItems.filter((it) =>
                      selectedMediaIndices.has(it.index)
                    );
                    const allSelected =
                      carouselItems.length > 0 && selectedItems.length === carouselItems.length;
                    const toggleMainItem = (idx: number) => {
                      setSelectedMediaIndices((prev) => {
                        const next = new Set(prev);
                        if (next.has(idx)) next.delete(idx);
                        else next.add(idx);
                        return next;
                      });
                    };
                    const toggleMainAll = () => {
                      if (allSelected) setSelectedMediaIndices(new Set());
                      else setSelectedMediaIndices(new Set(carouselItems.map((it) => it.index)));
                    };
                    return (
                      <div className="media-gallery-card" aria-label={t.mediaItemsCount(carouselItems.length)}>
                        <div className="media-gallery-head">
                          <span className="media-gallery-title">
                            <LayoutGrid size={16} strokeWidth={2.2} />
                            <span>{t.mediaItemsCount(carouselItems.length)}</span>
                          </span>
                          {carouselItems.length > 1 && (
                            <div className="media-gallery-actions">
                              <button
                                type="button"
                                className="media-sel-all-btn"
                                onClick={toggleMainAll}
                              >
                                <span className={`media-sel-all-box ${allSelected ? 'on' : ''}`}>
                                  {allSelected && <Check size={11} strokeWidth={3} />}
                                </span>
                                <span>{allSelected ? t.mediaDeselectAll : t.mediaSelectAll}</span>
                                <span className="media-sel-count">
                                  {t.mediaSelectedCount(selectedItems.length, carouselItems.length)}
                                </span>
                              </button>
                              <button
                                type="button"
                                className="media-gallery-all-btn"
                                disabled={selectedItems.length === 0}
                                onClick={() =>
                                  enqueueAllMediaCarousel(
                                    selectedItems,
                                    targetUrlMain,
                                    customVideoMeta,
                                    customFilenameStem
                                  )
                                }
                              >
                                <Download size={14} strokeWidth={2.4} />
                                <span>
                                  {allSelected
                                    ? t.saveAllMediaBtn(carouselItems.length)
                                    : t.mediaDownloadSelected(selectedItems.length)}
                                </span>
                              </button>
                            </div>
                          )}
                        </div>
                        <div className="media-gallery-grid">
                          {carouselItems.map((item, pos) => {
                            const thumbSrc = resolvePreviewSrc(item.thumbnail || item.url);
                            const isChecked = selectedMediaIndices.has(item.index);
                            return (
                              <article
                                key={`slide-${item.index}`}
                                className={`media-item-card ${carouselItems.length > 1 && isChecked ? 'sel' : ''}`}
                              >
                                <div className="media-item-thumb">
                                  <button
                                    type="button"
                                    className="media-item-thumb-btn"
                                    aria-label={t.mediaPreviewAria(pos + 1)}
                                    onClick={() =>
                                      setMediaLightbox({
                                        items: carouselItems,
                                        index: pos,
                                        title: customVideoMeta?.title || 'Media',
                                        source: 'main',
                                      })
                                    }
                                  >
                                    {thumbSrc ? (
                                      <img
                                        src={thumbSrc}
                                        alt={`${customVideoMeta?.title || 'Media'} ${pos + 1}`}
                                        loading="lazy"
                                        referrerPolicy="no-referrer"
                                      />
                                    ) : (
                                      <EmojiIcon name={item.type === 'video' ? 'video' : 'sparkles'} size={24} />
                                    )}
                                    <span className="media-item-zoom-hint" aria-hidden="true">
                                      <ZoomIn size={13} strokeWidth={2.4} />
                                    </span>
                                  </button>
                                  <span className="media-item-badge">
                                    {item.type === 'image' ? (
                                      <ImageIcon size={11} strokeWidth={2.3} />
                                    ) : (
                                      <Film size={11} strokeWidth={2.3} />
                                    )}
                                    <span>{pos + 1}</span>
                                  </span>
                                  {carouselItems.length > 1 && (
                                    <button
                                      type="button"
                                      className={`media-item-check ${isChecked ? 'on' : ''}`}
                                      aria-label={t.mediaSelectItemAria(pos + 1)}
                                      aria-pressed={isChecked}
                                      onClick={(e) => {
                                        e.stopPropagation();
                                        toggleMainItem(item.index);
                                      }}
                                    >
                                      {isChecked && <Check size={14} strokeWidth={3} />}
                                    </button>
                                  )}
                                </div>
                                <div className="media-item-foot">
                                  <span className="media-item-meta">
                                    {item.sizeText && item.sizeText !== '—'
                                      ? item.sizeText
                                      : item.type === 'image'
                                        ? t.photoTypeLabel
                                        : t.videoTypeLabel}
                                  </span>
                                  <button
                                    type="button"
                                    className="media-item-save"
                                    aria-label={t.savePhotoBtn}
                                    title={t.savePhotoBtn}
                                    onClick={() =>
                                      enqueueMediaCarouselSlide(
                                        item,
                                        targetUrlMain,
                                        customVideoMeta,
                                        customFilenameStem
                                      )
                                    }
                                  >
                                    <Download size={15} strokeWidth={2.4} />
                                  </button>
                                </div>
                              </article>
                            );
                          })}
                        </div>
                      </div>
                    );
                  })()}

                  <div className="q-rect-list" id="ddList" role="radiogroup" aria-label={t.qualityLabel}>
                    {activeQualityList().map(([v, labelText, descText, sizeText]) => {
                      const selected = v === qv;
                      return (
                        <button
                          key={v}
                          type="button"
                          role="radio"
                          aria-checked={selected}
                          data-v={v}
                          className={`q-rect-item ${selected ? 'on' : ''}`}
                          onClick={() => setQv(v)}
                        >
                          <span className="q-rect-main">
                            <span className="q-rect-radio" aria-hidden="true">
                              {selected && (
                                <svg
                                  width="13"
                                  height="13"
                                  viewBox="0 0 24 24"
                                  fill="none"
                                  stroke="currentColor"
                                  strokeWidth="3.2"
                                  strokeLinecap="round"
                                  strokeLinejoin="round"
                                >
                                  <path d="M5 12l5 5 9-10" />
                                </svg>
                              )}
                            </span>
                            <span className="q-rect-text">
                              <span className="q-rect-title">{labelText}</span>
                              {descText && <span className="q-rect-desc">{descText}</span>}
                            </span>
                          </span>
                          {sizeText && sizeText !== '—' && (
                            <span className="q-rect-size">{sizeText}</span>
                          )}
                        </button>
                      );
                    })}
                  </div>

                  <div className="file-summary" aria-label={t.outputPreviewTitle}>
                    <div className="file-summary-title">
                      <EmojiIcon name={mode === 'audio' ? 'music' : 'video'} size={16} />
                      <span>{t.outputPreviewTitle}</span>
                    </div>
                    <div className="file-summary-row">
                      <span className="k">{t.outputFileNameLabel}</span>
                      <div className="file-name-inline">
                        <span className="v" title={predictedName}>
                          {renderFileName(predictedName)}
                        </span>
                        <button
                          type="button"
                          className="file-rename-btn"
                          aria-label={isEditingFilename ? t.renameDoneBtn : t.renameInputAria}
                          title={isEditingFilename ? t.renameDoneBtn : t.renameBtn}
                          onClick={() => {
                            if (!isEditingFilename && !customFilenameStem) {
                              setCustomFilenameStem(defaultStem);
                            }
                            setIsEditingFilename((v) => !v);
                          }}
                        >
                          {isEditingFilename ? (
                            <Check size={15} strokeWidth={2.5} />
                          ) : (
                            <Pencil size={15} strokeWidth={2.2} />
                          )}
                        </button>
                      </div>
                    </div>
                    {isEditingFilename && (
                      <div className="file-rename-box">
                        <div className="file-rename-field">
                          <input
                            type="text"
                            className="file-rename-input"
                            dir="auto"
                            autoFocus
                            aria-label={t.renameInputAria}
                            placeholder={t.renamePlaceholder}
                            value={customFilenameStem}
                            onChange={(e) => setCustomFilenameStem(e.target.value)}
                            onKeyDown={(e) => {
                              if (e.key === 'Enter') setIsEditingFilename(false);
                            }}
                          />
                          <span className="file-rename-ext">.{predictedExt}</span>
                        </div>
                        <div className="file-rename-actions">
                          {customFilenameStem.trim() !== '' && customFilenameStem.trim() !== defaultStem && (
                            <button
                              type="button"
                              className="ghost"
                              aria-label={t.renameResetBtn}
                              title={t.renameResetBtn}
                              onClick={() => setCustomFilenameStem('')}
                            >
                              <RotateCcw size={16} strokeWidth={2.2} />
                            </button>
                          )}
                          <button
                            type="button"
                            aria-label={t.renameDoneBtn}
                            title={t.renameDoneBtn}
                            onClick={() => setIsEditingFilename(false)}
                          >
                            <Check size={17} strokeWidth={2.5} />
                          </button>
                        </div>
                      </div>
                    )}
                    <div className="file-summary-row">
                      <span className="k">{t.outputFormatLabel}</span>
                      <span className="v">{selectedTuple[1]}</span>
                    </div>
                    <div className="file-summary-row">
                      <span className="k">{t.outputRealSizeLabel}</span>
                      <span className="v size">{realSize}</span>
                    </div>
                  </div>
                </>
              );
            })()}
          </section>

          {(() => {
            const hasAnyInput = url.trim().length > 0;
            const isValidCandidate = hasAnyInput && isDownloadableUrlCandidate(url);
            const cleanUrlNow = extractUrlFromText(url) || url.trim();
            const matchesResolved =
              !customVideoMeta?.resolvedUrl || customVideoMeta.resolvedUrl === cleanUrlNow;
            const hasResolvedOpts = Boolean(
              isValidCandidate &&
                customVideoMeta &&
                matchesResolved &&
                ((customVideoMeta.videoOptions?.length || 0) > 0 ||
                  (customVideoMeta.audioOptions?.length || 0) > 0 ||
                  (customVideoMeta.imageOptions?.length || 0) > 0 ||
                  (customVideoMeta.mediaItems?.length || 0) > 0)
            );
            if (!hasResolvedOpts) return null;

            const isBusy = isDownloading || dlPhase === 'paused' || Boolean(activeSessionRef.current);
            const selectedTuple = getQualityTuple(qv);
            const sizeBadge = selectedTuple[3] && selectedTuple[3] !== '—' ? selectedTuple[3] : null;
            const targetUrl = customVideoMeta?.resolvedUrl || url.trim();

            return (
              <div className="go-actions-row">
                <button
                  className="go"
                  id="go"
                  onClick={handleDownloadToggle}
                  aria-label={isBusy ? t.addToQueueBtn : t.download}
                  title={isBusy ? t.addToQueueBtn : t.download}
                >
                  {isBusy ? (
                    <ListPlus size={22} strokeWidth={2.4} />
                  ) : (
                    <Download size={22} strokeWidth={2.4} />
                  )}
                  {sizeBadge && <span className="go-size-badge">{sizeBadge}</span>}
                </button>
                <button
                  type="button"
                  className="ghost go-queue-btn"
                  aria-label={t.queueNextAndAddAnother}
                  title={t.queueNextAndAddAnother}
                  onClick={() => {
                    const job = buildQueuedJobFromState(
                      targetUrl,
                      mode === 'audio',
                      qv,
                      customVideoMeta,
                      customFilenameStem,
                      mode === 'image'
                    );
                    enqueueDownloadJob(job, true);
                    window.setTimeout(() => {
                      document.getElementById('url')?.focus();
                    }, 60);
                  }}
                >
                  <ListPlus size={21} strokeWidth={2.2} />
                </button>
              </div>
            );
          })()}

          {(isDownloading || dlPhase !== 'idle') && (
            <section
              className={`card dl-live-card ${dlPhase === 'paused' ? 'is-paused' : ''}`}
              aria-live="polite"
              style={{ animation: 'pop 0.3s cubic-bezier(0.2, 0.8, 0.2, 1)' }}
            >
              <div className="dl-media-row">
                <div className="dl-thumb">
                  {activeDlMeta?.thumbnail ? (
                    <img
                      src={activeDlMeta.thumbnail}
                      alt={activeDlMeta.title}
                      referrerPolicy="no-referrer"
                    />
                  ) : (
                    <EmojiIcon name={activeDlMeta?.isAudio ? 'music' : 'video'} size={26} />
                  )}
                  <span className="dl-thumb-badge">
                    <EmojiIcon name={activeDlMeta?.isAudio ? 'music' : 'video'} size={13} />
                  </span>
                </div>
                <div className="dl-info">
                  <div className="top">
                    <span
                      id="state"
                      style={{
                        fontSize: '13.5px',
                        fontWeight: 700,
                        color: dlPhase === 'paused' ? '#d97706' : 'var(--acc)',
                      }}
                    >
                      {stateText}
                    </span>
                    <b id="pct">
                      {Math.floor(
                        dlPhase === 'downloading' && dlTotalBytes > 0 && dlBytes <= 0
                          ? 0
                          : Math.max(0, Math.min(100, progress))
                      )}%
                    </b>
                  </div>
                  <div className="dl-title" dir="auto">
                    {activeDlMeta?.title || currentVideoTitle}
                  </div>
                  {activeDlMeta && (
                    <div className="dl-submeta">
                      {[activeDlMeta.platform, activeDlMeta.qualityLabel, activeDlMeta.sizeText]
                        .filter(Boolean)
                        .join(' · ')}
                    </div>
                  )}
                </div>
              </div>
              <div className="bar">
                {(() => {
                  const effPct =
                    dlPhase === 'downloading' && dlTotalBytes > 0 && dlBytes <= 0
                      ? 0
                      : Math.max(0, Math.min(100, progress));
                  return (
                    <div
                      className={`fill ${isDownloading ? 'run' : dlPhase === 'paused' ? 'paused' : ''}`}
                      id="bar"
                      style={{
                        width: `${effPct}%`,
                        transition: effPct === 0 ? 'none' : undefined,
                      }}
                    ></div>
                  );
                })()}
              </div>
              <div className="meta">
                <span id="speed">{speedText}</span>
                {dlBytesText && (
                  <span className="meta-bytes" dir="ltr">
                    {dlBytesText}
                  </span>
                )}
                <span id="eta">{etaText}</span>
              </div>
              {(isDownloading || dlPhase === 'paused') && (
                <div className="dl-live-actions">
                  {isDownloading ? (
                    <button
                      type="button"
                      className="ghost dl-live-btn"
                      aria-label={t.pauseBtn}
                      title={t.pauseBtn}
                      onClick={handlePauseDownload}
                    >
                      <Pause size={20} strokeWidth={2.3} />
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="dl-live-btn resume"
                      aria-label={t.resumeBtn}
                      title={t.resumeBtn}
                      onClick={handleResumeDownload}
                    >
                      <Play size={20} fill="currentColor" strokeWidth={2} />
                    </button>
                  )}
                  <button
                    type="button"
                    className="ghost dl-live-cancel"
                    aria-label={t.cancel}
                    title={t.cancel}
                    onClick={handleCancelDownload}
                  >
                    <X size={20} strokeWidth={2.4} />
                  </button>
                </div>
              )}
              <div className={`result ${showRes ? 'show' : ''}`} id="res">
                <EmojiIcon name="check" size={18} />
                <span>{t.savedResult}</span>
              </div>
            </section>
          )}

          {downloadQueue.length > 0 && (
            <section className="card queue-card" aria-label={t.queueCardTitle(downloadQueue.length)}>
              <div className="queue-head">
                <div className="queue-head-title">
                  <span>{t.queueCardTitle(downloadQueue.length)}</span>
                  <span className="queue-count-meta">· {downloadQueue.length}</span>
                </div>
                <button
                  type="button"
                  className="ghost danger queue-clear-btn"
                  aria-label={t.clearQueueBtn}
                  title={t.clearQueueBtn}
                  onClick={clearDownloadQueue}
                >
                  <Trash2 size={17} strokeWidth={2.2} />
                </button>
              </div>
              <div className="queue-list">
                {downloadQueue.map((item, idx) => (
                  <div key={item.id} className="queue-item">
                    <div className="queue-item-thumb" aria-hidden="true">
                      {item.thumbnail ? (
                        <img src={item.thumbnail} alt={item.title} referrerPolicy="no-referrer" />
                      ) : (
                        <EmojiIcon name={item.isAudio ? 'music' : 'video'} size={18} />
                      )}
                    </div>
                    <div className="queue-item-info">
                      <div className="queue-item-title" dir="auto">{item.title}</div>
                      <div className="queue-item-meta">
                        <span className="queue-item-pos">#{idx + 1}</span>
                        <span>{[item.platform, item.qualityLabel, item.sizeText, t.queueItemWaiting].filter(Boolean).join(' · ')}</span>
                      </div>
                    </div>
                    <button
                      type="button"
                      className="ghost queue-item-remove"
                      aria-label={t.removeFromQueue}
                      title={t.removeFromQueue}
                      onClick={() => removeQueuedJob(item.id)}
                    >
                      <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round">
                        <path d="M18 6L6 18M6 6l12 12" />
                      </svg>
                    </button>
                  </div>
                ))}
              </div>
            </section>
          )}
          {!url.trim() && !isRevealed && !isDownloading && dlPhase === 'idle' && downloadQueue.length === 0 && (() => {
            const quotes = t.dlMotivationQuotes;
            const activeQuote = quotes[motQuoteIdx % quotes.length] || quotes[0];
            return (
              <section className="card dl-mot-card" aria-label={t.dlMotivationKicker}>
                <div className="dl-mot-head">
                  <div className="dl-mot-kicker-wrap">
                    <span className="dl-mot-ico" aria-hidden="true">
                      <Sparkles size={17} strokeWidth={2.1} />
                    </span>
                    <span className="dl-mot-kicker">{t.dlMotivationKicker}</span>
                  </div>
                  <button
                    type="button"
                    className="ghost dl-mot-next"
                    aria-label={t.dlMotivationNextBtn}
                    title={t.dlMotivationNextBtn}
                    onClick={() => setMotQuoteIdx((prev) => (prev + 1) % quotes.length)}
                  >
                    <RefreshCw size={17} strokeWidth={2.1} />
                  </button>
                </div>
                <p className="dl-mot-quote">{activeQuote[0]}</p>
                <p className="dl-mot-sub">{activeQuote[1]}</p>
                <div className="dl-mot-foot" dir="ltr">
                  {t.dlMotivationPlatforms}
                </div>
              </section>
            );
          })()}
        </div>
        )}

        {/* Tab: WhatsApp Statuses (#pW) */}
        {curTab === 'W' && (
        <div id="pW" className={tabDirection}>
          <input
            ref={waWebInputRef}
            type="file"
            multiple
            // @ts-expect-error webkitdirectory is standard across desktop & Android Chromium browsers
            webkitdirectory="true"
            className="hide"
            onChange={(e) => {
              const files = e.target.files ? Array.from(e.target.files) : [];
              if (files.length > 0) processSelectedWebStatusFiles(files);
              e.target.value = '';
            }}
          />

          <section className="card wa-head-card">
            <div className="wa-head-top">
              <div className="wa-head-brand">
                <EmojiIcon name="whatsapp" size={30} />
                <div style={{ minWidth: 0 }}>
                  <b style={{ fontSize: '16.5px', display: 'block', lineHeight: 1.3 }}>{t.waTitle}</b>
                  <span className="sub" style={{ fontSize: '13px', display: 'block' }}>
                    {t.waSubtitle}
                  </span>
                </div>
              </div>
            </div>

            {waHasAccess && (
              <div className="wa-head-actions">
                <button
                  type="button"
                  className="wa-action-btn icon-only"
                  disabled={waLoading}
                  aria-label={t.waRefreshBtn}
                  title={t.waRefreshBtn}
                  onClick={() => {
                    if (Capacitor.isNativePlatform()) void loadWhatsAppStatusesNative();
                    else void handlePickWebWhatsAppFolder();
                  }}
                >
                  <RefreshCw size={19} strokeWidth={2.2} className={waLoading ? 'upd-spin' : ''} />
                </button>
                <button
                  type="button"
                  className="ghost wa-action-btn icon-only"
                  disabled={waLoading}
                  aria-label={t.waChangeFolderBtn}
                  title={t.waChangeFolderBtn}
                  onClick={() => {
                    if (Capacitor.isNativePlatform()) void handleConnectWhatsAppNative('whatsapp');
                    else void handlePickWebWhatsAppFolder();
                  }}
                >
                  <FolderOpen size={19} strokeWidth={2.2} />
                </button>
              </div>
            )}

            {/* User Switch: Choose whether to download Video Statuses or Photos Only */}
            <div className="wa-divider wa-toggle-row">
              <div style={{ display: 'flex', alignItems: 'center', gap: '10px', minWidth: 0 }}>
                <EmojiIcon name="video" size={20} />
                <div style={{ minWidth: 0 }}>
                  <b style={{ display: 'block', fontSize: '14.5px' }}>{t.waIncludeVideosTitle}</b>
                  <span className="sub" style={{ fontSize: '12.5px', display: 'block', marginTop: '2px' }}>
                    {waIncludeVideos ? t.waIncludeVideosDescOn : t.waIncludeVideosDescOff}
                  </span>
                </div>
              </div>
              <button
                type="button"
                className={`swt ${waIncludeVideos ? 'on' : ''}`}
                role="switch"
                aria-checked={waIncludeVideos}
                aria-label={t.waIncludeVideosTitle}
                onClick={() => setWaIncludeVideos((v) => !v)}
              >
                <i></i>
              </button>
            </div>
          </section>

          {!waHasAccess ? (
            <section className="card">
              <b style={{ fontSize: '16px', display: 'block', marginBottom: '6px' }}>{t.waGrantTitle}</b>
              <p className="sub" style={{ margin: '0 0 10px', lineHeight: 1.55 }}>
                {Capacitor.isNativePlatform() ? t.waGrantDesc : t.waWebHint}
              </p>
              <code className="wa-path-code">{t.waFolderPathHint}</code>

              <div className="wa-head-actions" style={{ marginTop: '14px' }}>
                {Capacitor.isNativePlatform() ? (
                  <>
                    <button
                      type="button"
                      className="wa-action-btn"
                      style={{ flex: 1 }}
                      disabled={waLoading}
                      onClick={() => void handleConnectWhatsAppNative('whatsapp')}
                    >
                      <EmojiIcon name="whatsapp" size={18} />
                      <span>{t.waConnectBtn}</span>
                    </button>
                    <button
                      type="button"
                      className="ghost wa-action-btn"
                      disabled={waLoading}
                      onClick={() => void handleConnectWhatsAppNative('business')}
                    >
                      <span>{t.waConnectBusinessBtn}</span>
                    </button>
                  </>
                ) : (
                  <button
                    type="button"
                    className="wa-action-btn"
                    style={{ width: '100%' }}
                    disabled={waLoading}
                    onClick={() => void handlePickWebWhatsAppFolder()}
                  >
                    <EmojiIcon name="whatsapp" size={18} />
                    <span>{t.waPickWebFolderBtn}</span>
                  </button>
                )}
              </div>
            </section>
          ) : waLoading && waItems.length === 0 ? (
            <section className="card">
              <div className="empty">{t.waScanningLabel}</div>
            </section>
          ) : (() => {
            const photoCount = waItems.filter((i) => !i.isVideo).length;
            const videoCount = waItems.filter((i) => i.isVideo).length;
            const visibleItems = waItems.filter((it) => {
              if (!waIncludeVideos && it.isVideo) return false;
              if (waFilter === 'photo') return !it.isVideo;
              if (waFilter === 'video') return it.isVideo;
              return true;
            });

            return (
              <>
                {waItems.length > 0 && (
                  <section className="card" style={{ paddingBottom: '14px' }}>
                    <div className="wa-toolbar">
                      <span className="sub" style={{ fontWeight: 600, fontVariantNumeric: 'tabular-nums' }}>
                        {t.waCountSummary(photoCount, videoCount)}
                      </span>
                      <button
                        type="button"
                        className="wa-action-btn"
                        disabled={Boolean(waBatchProgress) || (photoCount === 0 && !waIncludeVideos)}
                        aria-label={
                          waIncludeVideos
                            ? t.waSaveAllBtn(photoCount + videoCount)
                            : t.waSavePhotosOnlyBtn(photoCount)
                        }
                        title={
                          waIncludeVideos
                            ? t.waSaveAllBtn(photoCount + videoCount)
                            : t.waSavePhotosOnlyBtn(photoCount)
                        }
                        onClick={handleBatchSaveClick}
                      >
                        {waBatchProgress ? (
                          <Loader2 size={18} strokeWidth={2.3} className="upd-spin" />
                        ) : (
                          <Download size={18} strokeWidth={2.4} />
                        )}
                        <span style={{ fontVariantNumeric: 'tabular-nums' }}>
                          {waBatchProgress
                            ? `${waBatchProgress.done}/${waBatchProgress.total}`
                            : waIncludeVideos
                              ? photoCount + videoCount
                              : photoCount}
                        </span>
                      </button>
                    </div>

                    <div className="chips">
                      <button
                        type="button"
                        className={`chip ${waFilter === 'all' ? 'on' : ''}`}
                        aria-label={t.waFilterAll}
                        title={t.waFilterAll}
                        onClick={() => setWaFilter('all')}
                        style={{ display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: '5px' }}
                      >
                        <LayoutGrid size={16} strokeWidth={2.2} />
                      </button>
                      <button
                        type="button"
                        className={`chip ${waFilter === 'photo' ? 'on' : ''}`}
                        aria-label={`${t.waFilterPhotos} (${photoCount})`}
                        title={`${t.waFilterPhotos} (${photoCount})`}
                        onClick={() => setWaFilter('photo')}
                        style={{ display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: '5px', fontVariantNumeric: 'tabular-nums' }}
                      >
                        <ImageIcon size={16} strokeWidth={2.2} />
                        <span>{photoCount}</span>
                      </button>
                      {waIncludeVideos && (
                        <button
                          type="button"
                          className={`chip ${waFilter === 'video' ? 'on' : ''}`}
                          aria-label={`${t.waFilterVideos} (${videoCount})`}
                          title={`${t.waFilterVideos} (${videoCount})`}
                          onClick={() => setWaFilter('video')}
                          style={{ display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: '5px', fontVariantNumeric: 'tabular-nums' }}
                        >
                          <Film size={16} strokeWidth={2.2} />
                          <span>{videoCount}</span>
                        </button>
                      )}
                    </div>

                    {!waIncludeVideos && videoCount > 0 && (
                      <p className="hint" style={{ marginTop: '10px', fontSize: '12.5px' }}>
                        {t.waVideosHiddenHint}
                      </p>
                    )}
                  </section>
                )}

                {visibleItems.length > 0 ? (
                  <div className="wa-grid">
                    {visibleItems.map((item) => {
                      const thumbSrc =
                        item.thumbPath && item.thumbPath.startsWith('file://') && Capacitor.isNativePlatform()
                          ? Capacitor.convertFileSrc(item.thumbPath)
                          : item.thumbPath || '';
                      const isSaved = Boolean(waSavedIds[item.id]);
                      const isSaving = waSavingId === item.id;

                      return (
                        <article key={item.id} className="wa-card">
                          <button
                            type="button"
                            className="wa-thumb-btn"
                            onClick={() => void openWhatsAppPreview(item)}
                            aria-label={item.name}
                          >
                            {thumbSrc ? (
                              <img src={thumbSrc} alt={item.name} loading="lazy" decoding="async" />
                            ) : (
                              <EmojiIcon name={item.isVideo ? 'video' : 'sparkles'} size={34} />
                            )}
                            <span className="wa-type-badge">
                              <EmojiIcon name={item.isVideo ? 'video' : 'sparkles'} size={15} />
                            </span>
                            {item.isVideo && (
                              <span className="wa-play-overlay" aria-hidden="true">
                                <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor">
                                  <path d="M8 5v14l11-7z" />
                                </svg>
                              </span>
                            )}
                            <span className="wa-size-badge">{item.sizeText}</span>
                          </button>

                          <div className="wa-card-foot">
                            <div className="wa-card-meta">
                              <div className="wa-card-name" dir="auto">
                                {item.sourceApp || 'WhatsApp'}
                              </div>
                              <div className="wa-card-src">
                                {item.isVideo ? t.waFilterVideos : t.waFilterPhotos}
                              </div>
                            </div>
                            <button
                              type="button"
                              className={`wa-save-btn ${isSaved ? 'saved' : ''}`}
                              disabled={isSaving}
                              aria-label={isSaved ? t.waSavedBadge : t.waSaveBtn}
                              title={isSaved ? t.waSavedBadge : t.waSaveBtn}
                              onClick={() => void saveSingleWhatsAppStatus(item)}
                            >
                              {isSaved ? (
                                <Check size={20} strokeWidth={2.6} />
                              ) : isSaving ? (
                                <Loader2 size={19} strokeWidth={2.4} className="upd-spin" />
                              ) : (
                                <Download size={20} strokeWidth={2.3} />
                              )}
                            </button>
                          </div>
                        </article>
                      );
                    })}
                  </div>
                ) : videoCount > 0 && !waIncludeVideos ? (
                  <section className="card">
                    <b style={{ display: 'block', textAlign: 'center', marginBottom: '6px' }}>{t.waIncludeVideosTitle}</b>
                    <div className="empty" style={{ padding: '8px 0 12px' }}>
                      {t.waVideosHiddenHint}
                    </div>
                    <button
                      type="button"
                      className="wa-action-btn"
                      style={{ width: '100%' }}
                      aria-label={t.waShowVideosNowBtn}
                      title={t.waShowVideosNowBtn}
                      onClick={() => {
                        setWaIncludeVideos(true);
                        setWaFilter('all');
                      }}
                    >
                      <Eye size={19} strokeWidth={2.2} />
                      <span style={{ fontVariantNumeric: 'tabular-nums' }}>{videoCount}</span>
                    </button>
                  </section>
                ) : (
                  <section className="card">
                    <b style={{ display: 'block', textAlign: 'center', marginBottom: '6px' }}>{t.waEmptyTitle}</b>
                    <div className="empty" style={{ padding: '8px 0' }}>
                      {t.waEmptyDesc}
                    </div>
                    <p className="hint" style={{ textAlign: 'center', margin: '0 0 12px', fontSize: '12.5px' }}>
                      {t.waEmptyWrongFolderHint}
                    </p>
                    <div className="wa-head-actions">
                      {Capacitor.isNativePlatform() ? (
                        <>
                          <button
                            type="button"
                            className="wa-action-btn"
                            style={{ flex: 1 }}
                            disabled={waLoading}
                            onClick={() => void handleConnectWhatsAppNative('whatsapp')}
                          >
                            <span>{t.waChangeFolderBtn}</span>
                          </button>
                          <button
                            type="button"
                            className="ghost wa-action-btn"
                            disabled={waLoading}
                            onClick={() => void handleConnectWhatsAppNative('business')}
                          >
                            <span>{t.waConnectBusinessBtn}</span>
                          </button>
                        </>
                      ) : (
                        <button
                          type="button"
                          className="wa-action-btn"
                          style={{ width: '100%' }}
                          disabled={waLoading}
                          onClick={() => void handlePickWebWhatsAppFolder()}
                        >
                          <span>{t.waPickWebFolderBtn}</span>
                        </button>
                      )}
                    </div>
                  </section>
                )}
              </>
            );
          })()}
        </div>
        )}

        {/* Tab: History / Downloads (#pS) */}
        {curTab === 'S' && (
        <div id="pS" className={tabDirection}>
          {(isDownloading || dlPhase === 'paused' || (dlPhase !== 'idle' && dlPhase !== 'cancelled' && activeDlMeta)) && (
            <section className={`card dl-live-card ${dlPhase === 'paused' ? 'is-paused' : ''}`} aria-live="polite">
              <div className="top" style={{ marginBottom: '10px' }}>
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '15px', fontWeight: 700 }}>
                  <EmojiIcon name={dlPhase === 'complete' ? 'check' : 'download'} size={18} />
                  <span>
                    {dlPhase === 'paused'
                      ? t.pausedStatus
                      : dlPhase === 'complete'
                        ? t.downloadComplete
                        : t.downloadingNowTitle}
                  </span>
                </span>
                <b style={{ fontSize: '16px', color: dlPhase === 'paused' ? '#d97706' : 'var(--acc)' }}>
                  {Math.floor(
                    dlPhase === 'downloading' && dlTotalBytes > 0 && dlBytes <= 0
                      ? 0
                      : Math.max(0, Math.min(100, progress))
                  )}%
                </b>
              </div>
              <div className="dl-media-row">
                <div className="dl-thumb">
                  {activeDlMeta?.thumbnail ? (
                    <img
                      src={activeDlMeta.thumbnail}
                      alt={activeDlMeta.title}
                      referrerPolicy="no-referrer"
                    />
                  ) : (
                    <EmojiIcon name={activeDlMeta?.isAudio ? 'music' : 'video'} size={24} />
                  )}
                  <span className="dl-thumb-badge">
                    <EmojiIcon name={activeDlMeta?.isAudio ? 'music' : 'video'} size={13} />
                  </span>
                </div>
                <div className="dl-info">
                  <div className="dl-title" dir="auto">
                    {activeDlMeta?.filename || activeDlMeta?.title || currentVideoTitle}
                  </div>
                  <div className="dl-submeta">
                    {[
                      activeDlMeta?.platform,
                      dlBytesText || activeDlMeta?.sizeText,
                      dlPhase === 'paused' ? t.pausedStatus : null,
                      isDownloading && speedVal ? `${speedVal} MB/s` : null,
                      isDownloading && etaSec !== null && etaSec > 0 ? formatEtaText(etaSec) : null,
                    ]
                      .filter(Boolean)
                      .join(' · ') || stateText}
                  </div>
                  <div className="bar" style={{ margin: '7px 0 0' }}>
                    {(() => {
                      const effPct =
                        dlPhase === 'downloading' && dlTotalBytes > 0 && dlBytes <= 0
                          ? 0
                          : Math.max(0, Math.min(100, progress));
                      return (
                        <div
                          className={`fill ${isDownloading ? 'run' : dlPhase === 'paused' ? 'paused' : ''}`}
                          style={{
                            width: `${effPct}%`,
                            transition: effPct === 0 ? 'none' : undefined,
                          }}
                        ></div>
                      );
                    })()}
                  </div>
                </div>
                {dlPhase === 'complete' && !isDownloading && (
                  <EmojiIcon name="check" size={20} />
                )}
              </div>
              {(isDownloading || dlPhase === 'paused') && (
                <div className="dl-live-actions">
                  {isDownloading ? (
                    <button
                      type="button"
                      className="ghost dl-live-btn"
                      aria-label={t.pauseBtn}
                      title={t.pauseBtn}
                      onClick={handlePauseDownload}
                    >
                      <Pause size={20} strokeWidth={2.3} />
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="dl-live-btn resume"
                      aria-label={t.resumeBtn}
                      title={t.resumeBtn}
                      onClick={handleResumeDownload}
                    >
                      <Play size={20} fill="currentColor" strokeWidth={2} />
                    </button>
                  )}
                  <button
                    type="button"
                    className="ghost dl-live-cancel"
                    aria-label={t.cancel}
                    title={t.cancel}
                    onClick={handleCancelDownload}
                  >
                    <X size={20} strokeWidth={2.4} />
                  </button>
                </div>
              )}
            </section>
          )}

          {downloadQueue.length > 0 && (
            <section className="card queue-card" aria-label={t.queueCardTitle(downloadQueue.length)}>
              <div className="queue-head">
                <div className="queue-head-title">
                  <span>{t.queueCardTitle(downloadQueue.length)}</span>
                  <span className="queue-count-meta">· {downloadQueue.length}</span>
                </div>
                <button
                  type="button"
                  className="ghost danger queue-clear-btn"
                  aria-label={t.clearQueueBtn}
                  title={t.clearQueueBtn}
                  onClick={clearDownloadQueue}
                >
                  <Trash2 size={17} strokeWidth={2.2} />
                </button>
              </div>
              <div className="queue-list">
                {downloadQueue.map((item, idx) => (
                  <div key={item.id} className="queue-item">
                    <div className="queue-item-thumb" aria-hidden="true">
                      {item.thumbnail ? (
                        <img src={item.thumbnail} alt={item.title} referrerPolicy="no-referrer" />
                      ) : (
                        <EmojiIcon name={item.isAudio ? 'music' : 'video'} size={18} />
                      )}
                    </div>
                    <div className="queue-item-info">
                      <div className="queue-item-title" dir="auto">{item.title}</div>
                      <div className="queue-item-meta">
                        <span className="queue-item-pos">#{idx + 1}</span>
                        <span>{[item.platform, item.qualityLabel, item.sizeText, t.queueItemWaiting].filter(Boolean).join(' · ')}</span>
                      </div>
                    </div>
                    <button
                      type="button"
                      className="ghost queue-item-remove"
                      aria-label={t.removeFromQueue}
                      title={t.removeFromQueue}
                      onClick={() => removeQueuedJob(item.id)}
                    >
                      <X size={15} strokeWidth={2.5} />
                    </button>
                  </div>
                ))}
              </div>
            </section>
          )}

          {bgJobs.length > 0 && (
            <section className="card bg-jobs-card" aria-label={t.bgDownloadsTitle(bgJobs.length)}>
              <div className="queue-head">
                <div className="queue-head-title">
                  <span>{t.bgDownloadsTitle(bgJobs.length)}</span>
                  <span className="queue-count-meta">· {bgJobs.length}</span>
                </div>
              </div>
              <div className="queue-list">
                {bgJobs.map((job) => {
                  const isPausedJob = job.status === 'paused';
                  const statusLabel = isPausedJob
                    ? t.bgPausedLabel
                    : job.status === 'extracting'
                      ? t.bgExtractingLabel
                      : job.status === 'queued'
                        ? t.bgQueuedLabel
                        : job.progress > 0
                          ? t.bgDownloadingLabel
                          : t.bgStartingLabel;
                  const jobBytesText = formatBytesPair(job.downloadedBytes || 0, job.totalBytes || 0);
                  const metaLine = [
                    statusLabel,
                    job.platform,
                    jobBytesText || job.sizeText,
                    !isPausedJob && job.speedMBs ? `${job.speedMBs} MB/s` : null,
                    !isPausedJob && job.etaSec && job.etaSec > 0 ? formatEtaText(job.etaSec) : null,
                  ]
                    .filter(Boolean)
                    .join(' · ');
                  const pct =
                    job.status === 'queued' ||
                    (job.status === 'downloading' && (job.downloadedBytes || 0) <= 0)
                      ? 0
                      : Math.max(0, Math.min(100, Math.floor(job.progress || 0)));
                  return (
                    <div key={job.jobId} className={`bg-job-item ${isPausedJob ? 'is-paused' : ''}`}>
                      <div className="bg-job-top">
                        <div className="queue-item-thumb" aria-hidden="true">
                          {job.thumbnail ? (
                            <img src={job.thumbnail} alt={job.title} referrerPolicy="no-referrer" />
                          ) : (
                            <EmojiIcon name={job.isAudio ? 'music' : 'video'} size={18} />
                          )}
                        </div>
                        <div className="queue-item-info">
                          <div className="queue-item-title" dir="auto">
                            {job.title || job.filename}
                          </div>
                          <div className="queue-item-meta">
                            {job.status === 'queued' && (
                              <span className="queue-item-pos">#{job.queuePos || 1}</span>
                            )}
                            <span>{metaLine}</span>
                          </div>
                        </div>
                        <span className="bg-job-pct">{pct}%</span>
                        <div className="bg-job-actions">
                          {isPausedJob ? (
                            <button
                              type="button"
                              className="bg-job-action-btn resume"
                              aria-label={t.bgResumeBtn}
                              title={t.bgResumeBtn}
                              onClick={() => handleResumeBgJob(job.jobId)}
                            >
                              <Play size={14} fill="currentColor" strokeWidth={2.2} />
                            </button>
                          ) : job.status === 'downloading' ? (
                            <button
                              type="button"
                              className="ghost bg-job-action-btn"
                              aria-label={t.bgPauseBtn}
                              title={t.bgPauseBtn}
                              onClick={() => handlePauseBgJob(job.jobId)}
                            >
                              <Pause size={14} strokeWidth={2.3} />
                            </button>
                          ) : null}
                          <button
                            type="button"
                            className="ghost queue-item-remove"
                            aria-label={t.bgCancelBtn}
                            title={t.bgCancelBtn}
                            disabled={Boolean(job.cancelling)}
                            onClick={() => handleCancelBgJob(job.jobId)}
                          >
                            <X size={15} strokeWidth={2.5} />
                          </button>
                        </div>
                      </div>
                      <div className="bar bg-job-bar">
                        <div
                          className={`fill ${isPausedJob ? 'paused' : 'run'}`}
                          style={{
                            width: `${job.status === 'queued' ? 0 : pct}%`,
                            transition: job.status === 'queued' || pct === 0 ? 'none' : undefined,
                          }}
                        ></div>
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>
          )}

          <section className="card">
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '10px', flexWrap: 'wrap', marginBottom: '6px' }}>
              <div>
                <b style={{ fontSize: '18px' }}>{t.historyTitle}</b>
                <div className="sub" style={{ margin: '2px 0 4px' }}>
                  {t.filesCount(history.length)}
                </div>
              </div>
              {isLinked ? (
                <button
                  type="button"
                  className="ghost"
                  onClick={handleSyncNow}
                  disabled={isSyncingCloud}
                  aria-label={isSyncingCloud ? t.syncing : syncError ? t.retrySyncBtn : t.syncedWithGoogle}
                  title={isSyncingCloud ? t.syncing : syncError ? t.retrySyncBtn : t.syncedWithGoogle}
                  style={{
                    width: '44px',
                    height: '44px',
                    minWidth: '44px',
                    minHeight: '44px',
                    padding: 0,
                    borderRadius: '13px',
                    display: 'grid',
                    placeItems: 'center',
                    color: syncError ? '#ef4444' : 'var(--ok)',
                  }}
                >
                  <RefreshCw size={18} strokeWidth={2.2} className={isSyncingCloud ? 'upd-spin' : ''} />
                </button>
              ) : (
                <button
                  type="button"
                  className="ghost"
                  aria-label={t.syncHintSignIn}
                  title={t.syncHintSignIn}
                  onClick={() => {
                    switchTab('H');
                    setHSub('link');
                  }}
                  style={{
                    width: '44px',
                    height: '44px',
                    minWidth: '44px',
                    minHeight: '44px',
                    padding: 0,
                    borderRadius: '13px',
                    display: 'grid',
                    placeItems: 'center',
                    color: 'var(--acc)',
                  }}
                >
                  <UserPlus size={18} strokeWidth={2.2} />
                </button>
              )}
            </div>
            {syncError && isLinked && isEmailVerified && (
              <div className="sync-err-box" role="alert">
                <span>{syncError}</span>
                <button
                  type="button"
                  className="ghost"
                  aria-label={t.retrySyncBtn}
                  title={t.retrySyncBtn}
                  onClick={handleSyncNow}
                  disabled={isSyncingCloud}
                  style={{ width: '38px', height: '38px', padding: 0, display: 'grid', placeItems: 'center' }}
                >
                  <RefreshCw size={16} strokeWidth={2.2} className={isSyncingCloud ? 'upd-spin' : ''} />
                </button>
              </div>
            )}
            {(() => {
              const visibleHistory = history.filter((h) => {
                if ((h.status || 'completed') === 'paused') {
                  if ((isDownloading || dlPhase === 'paused') && activeSessionRef.current?.jobId === h.id) {
                    return false;
                  }
                  if (bgJobs.some((b) => b.jobId === h.id)) {
                    return false;
                  }
                }
                return true;
              });
              const issueCount = visibleHistory.filter((h) => h.status && h.status !== 'completed').length;
              const filteredHistory = visibleHistory.filter((h) => {
                const st = h.status || 'completed';
                if (historyFilter === 'completed') return st === 'completed';
                if (historyFilter === 'issues') return st !== 'completed';
                return true;
              });

              if (!visibleHistory.length) {
                return <div className="empty">{t.emptyHistory}</div>;
              }

              return (
                <>
                  {issueCount > 0 && (
                    <div className="hist-filter-row" role="tablist" aria-label={t.historyTitle}>
                      <button
                        type="button"
                        role="tab"
                        aria-selected={historyFilter === 'all'}
                        className={`hist-filter-btn ${historyFilter === 'all' ? 'on' : ''}`}
                        onClick={() => setHistoryFilter('all')}
                      >
                        {t.historyFilterAll}
                      </button>
                      <button
                        type="button"
                        role="tab"
                        aria-selected={historyFilter === 'completed'}
                        className={`hist-filter-btn ${historyFilter === 'completed' ? 'on' : ''}`}
                        onClick={() => setHistoryFilter('completed')}
                      >
                        {t.historyFilterDone}
                      </button>
                      <button
                        type="button"
                        role="tab"
                        aria-selected={historyFilter === 'issues'}
                        className={`hist-filter-btn ${historyFilter === 'issues' ? 'on' : ''}`}
                        onClick={() => setHistoryFilter('issues')}
                      >
                        {t.historyFilterIssues} ({issueCount})
                      </button>
                    </div>
                  )}

                  {filteredHistory.length ? (
                    filteredHistory.map((h, i) => {
                      const st: HistoryStatus = h.status || 'completed';
                      const isIssue = st !== 'completed';
                      const isOpenable = st === 'completed';
                      const safeLink = safeHttpUrl(h.sourceUrl);
                      const isMenuOpen = openHistMenuId === h.id;
                      const openMenuUp = filteredHistory.length >= 2 && i >= filteredHistory.length - 1;
                      return (
                        <div
                          key={h.id}
                          className={`q ${h.fresh && i === 0 ? 'new' : ''} ${isOpenable ? 'q-openable' : ''} ${isMenuOpen ? 'menu-open' : ''}`}
                          role={isOpenable ? 'button' : undefined}
                          tabIndex={isOpenable ? 0 : undefined}
                          aria-label={isOpenable ? `${t.historyOpenAria}: ${lang === 'en' && h.enName ? h.enName : h.n}` : undefined}
                          onClick={isOpenable ? () => void handleOpenHistoryItem(h) : undefined}
                          onKeyDown={
                            isOpenable
                              ? (e) => {
                                  if (e.target !== e.currentTarget) return;
                                  if (e.key === 'Enter' || e.key === ' ') {
                                    e.preventDefault();
                                    void handleOpenHistoryItem(h);
                                  }
                                }
                              : undefined
                          }
                        >
                          <div className="q-main-row">
                            <div className="n" style={{ flex: 1, minWidth: 0 }}>
                              <div className="hist-thumb-wrap">
                                <div className="hist-thumb" aria-hidden="true">
                                  {h.thumb ? (
                                    <img
                                      src={h.thumb}
                                      alt={h.n}
                                      referrerPolicy="no-referrer"
                                      loading="lazy"
                                      decoding="async"
                                    />
                                  ) : h.isImage ? (
                                    <ImageIcon size={20} strokeWidth={2} />
                                  ) : (
                                    <EmojiIcon name={h.a ? 'music' : 'video'} size={20} />
                                  )}
                                  {isOpenable && !h.isImage && (
                                    <span className="hist-play-badge">
                                      <Play size={11} fill="currentColor" strokeWidth={2.2} />
                                    </span>
                                  )}
                                </div>
                                <PlatformBadgeIcon platform={h.platform} sourceUrl={h.sourceUrl} />
                              </div>
                              <div style={{ minWidth: 0, flex: 1 }}>
                                <div
                                  style={{
                                    overflow: 'hidden',
                                    textOverflow: 'ellipsis',
                                    whiteSpace: 'nowrap',
                                    fontWeight: 600,
                                  }}
                                >
                                  {renderFileName(lang === 'en' && h.enName ? h.enName : h.n)}
                                </div>
                                {(safeLink || h.sizeText) && (
                                  <div className="sub q-sub-meta">
                                    {safeLink && (
                                      <a
                                        className="q-sub-link"
                                        href={safeLink}
                                        target="_blank"
                                        rel="noopener noreferrer"
                                        dir="ltr"
                                        aria-label={t.historyOpenLinkAria}
                                        title={safeLink}
                                        onClick={(e) => e.stopPropagation()}
                                        onKeyDown={(e) => e.stopPropagation()}
                                      >
                                        <Link2 size={11.5} strokeWidth={2.2} />
                                        <span>{formatShortLinkUrl(safeLink)}</span>
                                      </a>
                                    )}
                                    {safeLink && h.sizeText && (
                                      <span className="q-sub-sep" aria-hidden="true">·</span>
                                    )}
                                    {h.sizeText && (
                                      <span className="q-sub-size">{h.sizeText}</span>
                                    )}
                                  </div>
                                )}
                                {st === 'failed' && h.errorMsg && (
                                  <div className="q-item-err">{h.errorMsg}</div>
                                )}
                              </div>
                            </div>
                            <div
                              className="q-status-side"
                              onClick={(e) => e.stopPropagation()}
                              onKeyDown={(e) => e.stopPropagation()}
                            >
                              {st === 'completed' ? (
                                <span className="s">
                                  <EmojiIcon name="check" size={14} />
                                  <span>{t.completedBadge}</span>
                                </span>
                              ) : st === 'paused' ? (
                                <span className="s is-paused">
                                  <Pause size={13} strokeWidth={2.3} />
                                  <span>{t.historyPausedBadge}</span>
                                </span>
                              ) : st === 'cancelled' ? (
                                <span className="s is-stopped">
                                  <Ban size={13} strokeWidth={2.2} />
                                  <span>{t.historyStoppedBadge}</span>
                                </span>
                              ) : (
                                <span className="s is-failed">
                                  <AlertTriangle size={13} strokeWidth={2.2} />
                                  <span>{t.historyFailedBadge}</span>
                                </span>
                              )}

                              <div className="q-menu-wrap">
                                <button
                                  type="button"
                                  className={`q-menu-trigger ${isMenuOpen ? 'on' : ''}`}
                                  aria-label={t.historyMoreActionsAria}
                                  title={t.historyMoreActionsAria}
                                  aria-haspopup="menu"
                                  aria-expanded={isMenuOpen}
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    setOpenHistMenuId((prev) => (prev === h.id ? null : h.id));
                                  }}
                                >
                                  <MoreVertical size={17} strokeWidth={2.2} />
                                </button>

                                {isMenuOpen && (
                                  <div
                                    className={`q-dropdown ${openMenuUp ? 'open-up' : ''}`}
                                    role="menu"
                                  >
                                    {(isOpenable || safeLink) && (
                                      <button
                                        type="button"
                                        role="menuitem"
                                        className="q-dropdown-item is-accent"
                                        onClick={() => {
                                          setOpenHistMenuId(null);
                                          void handleShareHistoryItem(h);
                                        }}
                                      >
                                        <Share2 size={15} strokeWidth={2.2} />
                                        <span>{t.historyShareBtn}</span>
                                      </button>
                                    )}
                                    {isIssue && safeLink && (
                                      <button
                                        type="button"
                                        role="menuitem"
                                        className="q-dropdown-item"
                                        onClick={() => {
                                          setOpenHistMenuId(null);
                                          handleRetryHistoryItem(h);
                                        }}
                                      >
                                        <RotateCcw size={15} strokeWidth={2.2} />
                                        <span>{t.historyRetryBtn}</span>
                                      </button>
                                    )}
                                    {safeLink && (
                                      <button
                                        type="button"
                                        role="menuitem"
                                        className="q-dropdown-item"
                                        onClick={() => {
                                          setOpenHistMenuId(null);
                                          handleLoadHistoryUrl(h);
                                        }}
                                      >
                                        <Download size={15} strokeWidth={2.2} />
                                        <span>{t.historyRedownloadBtn}</span>
                                      </button>
                                    )}
                                    {safeLink && (
                                      <button
                                        type="button"
                                        role="menuitem"
                                        className="q-dropdown-item"
                                        onClick={() => {
                                          setOpenHistMenuId(null);
                                          void handleCopyHistoryUrl(safeLink);
                                        }}
                                      >
                                        <Copy size={15} strokeWidth={2.1} />
                                        <span>{t.historyCopyLinkBtn}</span>
                                      </button>
                                    )}
                                    {(isOpenable || safeLink) && <div className="q-dropdown-sep" role="separator" />}
                                    <button
                                      type="button"
                                      role="menuitem"
                                      className="q-dropdown-item is-danger"
                                      onClick={() => {
                                        setOpenHistMenuId(null);
                                        handleRemoveHistoryItem(h.id);
                                      }}
                                    >
                                      <Trash2 size={15} strokeWidth={2.1} />
                                      <span>{t.historyDeleteShort}</span>
                                    </button>
                                  </div>
                                )}
                              </div>
                            </div>
                          </div>
                        </div>
                      );
                    })
                  ) : (
                    <div className="empty">{t.emptyFilteredHistory}</div>
                  )}
                </>
              );
            })()}
          </section>
        </div>
        )}

        {/* Tab: Settings/More (#pH) */}
        {curTab === 'H' && (
        <div id="pH" className={tabDirection}>
          {hSub ? (
            /* Settings Sub-Pages */
            <div>
              <div className="back">
                <button onClick={() => setHSub(null)} aria-label={t.backAria}>
                  <span style={{ display: 'inline-flex', transform: backArrowTransform }}>
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                      <path d="M6 9l6 6 6-6" />
                    </svg>
                  </span>
                </button>
                <b>{t.subTitles[hSub]}</b>
              </div>

              {/* Sub-page: Language */}
              {hSub === 'lang' && (
                <div className="card">
                  <b>{t.appLanguage}</b>
                  <div className="chips" style={{ marginTop: '10px' }}>
                    <button
                      type="button"
                      className={`chip ${lang === 'ar' ? 'on' : ''}`}
                      onClick={() => handleLanguageSwitch('ar')}
                    >
                      {t.langArabic}
                    </button>
                    <button
                      type="button"
                      className={`chip ${lang === 'en' ? 'on' : ''}`}
                      onClick={() => handleLanguageSwitch('en')}
                    >
                      {t.langEnglish}
                    </button>
                  </div>
                  <p className="hint" style={{ marginTop: '10px' }}>
                    {t.languageHint}
                  </p>
                </div>
              )}

              {/* Sub-page: Theme (Injazati Appearance options) */}
              {hSub === 'theme' && (() => {
                const renderDockPhoneIcon = (pos: 'bottom' | 'top') => (
                  <svg width="20" height="20" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                    <rect
                      x="6"
                      y="2.5"
                      width="12"
                      height="19"
                      rx="2.6"
                      stroke="currentColor"
                      strokeWidth="1.7"
                      opacity="0.7"
                    />
                    <rect
                      x="8.2"
                      y={pos === 'top' ? '5' : '16.5'}
                      width="7.6"
                      height="2.4"
                      rx="1.2"
                      fill="var(--acc)"
                    />
                  </svg>
                );

                const accLabel = ACC_LABELS[accKey]
                  ? lang === 'ar'
                    ? ACC_LABELS[accKey].ar
                    : ACC_LABELS[accKey].en
                  : '';

                return (
                  <>
                    {/* Card 1: Auto / Light / Dark */}
                    <div className="card">
                      <div className="chips pill-chips">
                        {(['auto', 'light', 'dark'] as const).map((k) => (
                          <button
                            key={k}
                            type="button"
                            className={`chip ${theme === k ? 'on' : ''}`}
                            onClick={(e) => handleThemeChipSelect(k, e.currentTarget)}
                          >
                            {TH_LABELS[lang][k]}
                          </button>
                        ))}
                      </div>
                    </div>

                    {/* Card 2: App Color Dropdown */}
                    <div className="card">
                      <b className="theme-card-title">{t.appColor}</b>
                      <button
                        type="button"
                        className="fdd theme-fdd"
                        aria-expanded={themeDd === 'color'}
                        onClick={() => setThemeDd(themeDd === 'color' ? null : 'color')}
                      >
                        <span className="theme-dd-val">
                          <span
                            className="theme-swatch"
                            style={{ background: ACC_LABELS[accKey]?.color || ACC_LABELS.green.color }}
                          />
                          <span>{accLabel}</span>
                        </span>
                        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                          <path d="M6 9l6 6 6-6" />
                        </svg>
                      </button>
                      {themeDd === 'color' && (
                        <div className="fpanel" role="listbox" aria-label={t.appColor}>
                          {Object.keys(ACC_LABELS).map((c) => {
                            const active = accKey === c;
                            return (
                              <button
                                key={c}
                                type="button"
                                className={`fi ${active ? 'on' : ''}`}
                                onClick={() => {
                                  handleAccSelect(c);
                                  setThemeDd(null);
                                }}
                              >
                                <span className="theme-opt-left">
                                  <span className="theme-swatch" style={{ background: ACC_LABELS[c].color }} />
                                  <span>{lang === 'ar' ? ACC_LABELS[c].ar : ACC_LABELS[c].en}</span>
                                </span>
                                {active && (
                                  <svg className="theme-check" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round">
                                    <polyline points="20 6 9 17 4 12" />
                                  </svg>
                                )}
                              </button>
                            );
                          })}
                        </div>
                      )}
                    </div>

                    {/* Card 3: Tab Bar Position Dropdown */}
                    <div className="card">
                      <b className="theme-card-title">{t.dockPositionTitle}</b>
                      <button
                        type="button"
                        className="fdd theme-fdd"
                        aria-expanded={themeDd === 'dock'}
                        onClick={() => setThemeDd(themeDd === 'dock' ? null : 'dock')}
                      >
                        <span className="theme-dd-val">
                          {renderDockPhoneIcon(dockPos)}
                          <span>{dockPos === 'top' ? t.dockTopLabel : t.dockBottomLabel}</span>
                        </span>
                        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                          <path d="M6 9l6 6 6-6" />
                        </svg>
                      </button>
                      {themeDd === 'dock' && (
                        <div className="fpanel" role="listbox" aria-label={t.dockPositionTitle}>
                          {(['bottom', 'top'] as const).map((p) => {
                            const active = dockPos === p;
                            return (
                              <button
                                key={p}
                                type="button"
                                className={`fi ${active ? 'on' : ''}`}
                                onClick={() => {
                                  setDockPos(p);
                                  setThemeDd(null);
                                }}
                              >
                                <span className="theme-opt-left">
                                  {renderDockPhoneIcon(p)}
                                  <span>{p === 'top' ? t.dockTopLabel : t.dockBottomLabel}</span>
                                </span>
                                {active && (
                                  <svg className="theme-check" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round">
                                    <polyline points="20 6 9 17 4 12" />
                                  </svg>
                                )}
                              </button>
                            );
                          })}
                        </div>
                      )}
                    </div>
                  </>
                );
              })()}

              {/* Sub-page: Font */}
              {hSub === 'font' && (
                <div className="card">
                  <div className="sub" style={{ margin: '0 0 8px' }}>
                    {t.fontStyle}
                  </div>
                  <button
                    className="fdd"
                    aria-expanded={fOpen}
                    onClick={() => {
                      setFOpen(!fOpen);
                      if (!fOpen) {
                        setSOpen(false);
                        FG.forEach((g) => loadFontGroup(g[0], g[1]));
                      }
                    }}
                  >
                    <span style={fontFamily ? { fontFamily: `'${fontFamily}', system-ui, sans-serif` } : {}}>
                      {fontFamily || t.defaultLabel}
                    </span>
                    <span style={{ display: 'inline-flex' }}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M6 9l6 6 6-6" />
                      </svg>
                    </span>
                  </button>

                  {fOpen && (
                    <div className="fpanel">
                      <button
                        className={`fi ${!fontFamily ? 'on' : ''}`}
                        onClick={() => {
                          setFontFamily('');
                          setFOpen(false);
                        }}
                      >
                        <span>{t.defaultLabel}</span>
                      </button>
                      {FG.map((g, gi) => (
                        <React.Fragment key={g[0]}>
                          <div className="fg">
                            {g[0] === 'arabicFonts' ? t.arabicFonts : t.latinFonts}
                          </div>
                          {g[1].map((fontName) => (
                            <button
                              key={fontName}
                              className={`fi ${fontFamily === fontName ? 'on' : ''}`}
                              style={{ fontFamily: `'${fontName}', system-ui, sans-serif` }}
                              onClick={() => {
                                setFontFamily(fontName);
                                setFOpen(false);
                              }}
                            >
                              <span>{fontName}</span>
                              {gi === 0 ? (
                                <span dir="rtl">أبجد هوز</span>
                              ) : (
                                <span dir="ltr">Aa Bb 123</span>
                              )}
                            </button>
                          ))}
                        </React.Fragment>
                      ))}
                    </div>
                  )}

                  <div className="sub" style={{ margin: '12px 0 8px' }}>
                    {t.fontSize}
                  </div>
                  <button
                    className="fdd"
                    aria-expanded={sOpen}
                    onClick={() => {
                      setSOpen(!sOpen);
                      if (!sOpen) setFOpen(false);
                    }}
                  >
                    <span style={{ fontSize: `${16 * fontSizeScale}px` }}>
                      {lang === 'ar'
                        ? (SZ_I18N.find((x) => x[0] === fontSizeScale) || SZ_I18N[2])[1]
                        : (SZ_I18N.find((x) => x[0] === fontSizeScale) || SZ_I18N[2])[2]}{' '}
                      · {Math.round(fontSizeScale * 100)}%
                    </span>
                    <span style={{ display: 'inline-flex' }}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M6 9l6 6 6-6" />
                      </svg>
                    </span>
                  </button>

                  {sOpen && (
                    <div className="fpanel">
                      {SZ_I18N.map((x) => (
                        <button
                          key={x[0]}
                          className={`fi ${fontSizeScale === x[0] ? 'on' : ''}`}
                          style={{ fontSize: `${16 * x[0]}px` }}
                          onClick={() => {
                            setFontSizeScale(x[0]);
                            setSOpen(false);
                          }}
                        >
                          <span>{lang === 'ar' ? x[1] : x[2]}</span>
                          <span>{Math.round(x[0] * 100)}%</span>
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              )}

              {/* Sub-page: Notifications */}
              {hSub === 'notif' && (
                <div className="card">
                  <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '12px' }}>
                    <b>{t.showDeviceNotif}</b>
                    <button
                      type="button"
                      className={`swt ${devNotifOn ? 'on' : ''}`}
                      role="switch"
                      aria-checked={devNotifOn}
                      onClick={toggleDevNotif}
                    >
                      <i></i>
                    </button>
                  </div>
                  {devNotifMsg && (
                    <div className="sub" style={{ marginTop: '8px' }}>
                      {devNotifMsg}
                    </div>
                  )}
                </div>
              )}

              {/* Sub-page: Downloads Settings (Concurrent limit & Mobile data) */}
              {hSub === 'downloads' && (
                <div className="card">
                  <div>
                    <b style={{ display: 'block', fontSize: '15px' }}>{t.concurrentDownloadsTitle}</b>
                    <div className="sub" style={{ marginTop: '5px' }}>
                      {t.concurrentDownloadsDesc}
                    </div>
                    <div
                      className="dl-conc-grid"
                      role="radiogroup"
                      aria-label={t.concurrentDownloadsTitle}
                    >
                      {[1, 2, 3, 4].map((num) => {
                        const active = maxConcurrentDownloads === num;
                        return (
                          <button
                            key={num}
                            type="button"
                            role="radio"
                            aria-checked={active}
                            className={`dl-conc-btn ${active ? 'on' : ''}`}
                            onClick={() => setMaxConcurrentDownloads(num)}
                          >
                            {t.concurrentOptionLabel(num)}
                          </button>
                        );
                      })}
                    </div>
                  </div>

                  <div className="dl-settings-sep" />

                  <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '12px' }}>
                    <div style={{ minWidth: 0 }}>
                      <b style={{ display: 'block', fontSize: '15px' }}>{t.mobileDataTitle}</b>
                      <div className="sub" style={{ marginTop: '4px' }}>
                        {allowMobileData ? t.mobileDataDescOn : t.mobileDataDescOff}
                      </div>
                    </div>
                    <button
                      type="button"
                      className={`swt ${allowMobileData ? 'on' : ''}`}
                      role="switch"
                      aria-checked={allowMobileData}
                      aria-label={t.mobileDataTitle}
                      onClick={() => setAllowMobileData((prev) => !prev)}
                    >
                      <i></i>
                    </button>
                  </div>
                </div>
              )}

              {/* Sub-page: Link Account (Sign in / Create account + Sync with Google) */}
              {hSub === 'link' && (
                <div className="card">
                  {isLinked ? (
                    <>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
                        {linkedPhoto ? (
                          <img
                            src={linkedPhoto}
                            alt={linkedDisplayName || 'Account'}
                            referrerPolicy="no-referrer"
                            style={{
                              width: '44px',
                              height: '44px',
                              borderRadius: '50%',
                              objectFit: 'cover',
                              border: '1px solid var(--line)',
                            }}
                          />
                        ) : (
                          <span
                            className="badge"
                            style={{
                              width: '44px',
                              height: '44px',
                              fontSize: '20px',
                              background: isGoogleLinked ? '#fff' : 'var(--accbg)',
                              color: isGoogleLinked ? '#4285f4' : 'var(--acc)',
                              borderColor: isGoogleLinked ? 'var(--line)' : 'transparent',
                            }}
                          >
                            {isGoogleLinked
                              ? 'G'
                              : Array.from(linkedDisplayName || linkedEmail || '?')[0]}
                          </span>
                        )}
                        <div style={{ flex: 1, minWidth: 0 }}>
                          {linkedDisplayName && (
                            <div style={{ fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis' }} dir="auto">
                              {linkedDisplayName}
                            </div>
                          )}
                          {linkedEmail && (
                            <div className="sub" style={{ fontSize: '13px', overflow: 'hidden', textOverflow: 'ellipsis' }} dir="auto">
                              {linkedEmail}
                            </div>
                          )}
                          <div style={{ color: isEmailVerified ? 'var(--ok)' : 'var(--acc)', fontSize: '13px', marginTop: '2px' }}>
                            {isGoogleLinked ? t.linkedGoogle : t.linked}
                          </div>
                        </div>
                      </div>

                      {isEmailVerified ? (
                        <>
                          <div className="sync">
                            <span className="sub">
                              {isSyncingCloud
                                ? t.syncing
                                : syncError
                                  ? syncError
                                  : lastSyncedAt
                                    ? `${t.synced} (${history.length})`
                                    : t.synced}
                            </span>
                            <button
                              type="button"
                              className="chip"
                              aria-label={isSyncingCloud ? t.syncing : syncError ? t.retrySyncBtn : t.syncNow}
                              title={isSyncingCloud ? t.syncing : syncError ? t.retrySyncBtn : t.syncNow}
                              style={{ flex: 'none', width: '44px', minWidth: '44px', padding: 0, display: 'grid', placeItems: 'center' }}
                              onClick={handleSyncNow}
                              disabled={isSyncingCloud}
                            >
                              <RefreshCw size={17} strokeWidth={2.2} className={isSyncingCloud ? 'upd-spin' : ''} />
                            </button>
                          </div>
                          {syncError && (
                            <div className="sync-err-box" role="alert">
                              <span>{t.syncErrorBody}</span>
                              <button
                                type="button"
                                className="ghost"
                                aria-label={t.retrySyncBtn}
                                title={t.retrySyncBtn}
                                onClick={handleSyncNow}
                                disabled={isSyncingCloud}
                                style={{ width: '38px', height: '38px', padding: 0, display: 'grid', placeItems: 'center' }}
                              >
                                <RefreshCw size={16} strokeWidth={2.2} className={isSyncingCloud ? 'upd-spin' : ''} />
                              </button>
                            </div>
                          )}
                        </>
                      ) : (
                        <div className="sync" style={{ flexDirection: 'column', alignItems: 'stretch', gap: '10px' }}>
                          <div>
                            <b style={{ display: 'block', fontSize: '14px', marginBottom: '4px' }}>
                              {t.authVerifyTitle}
                            </b>
                            <div className="sub" style={{ fontSize: '13px', lineHeight: 1.55 }}>
                              {t.authVerifyDesc}
                            </div>
                          </div>

                          {authError && (
                            <div className="danger" style={{ fontSize: '13px' }}>
                              {authError}
                            </div>
                          )}
                          {authInfo && (
                            <div style={{ color: 'var(--ok)', fontSize: '13px' }}>
                              {authInfo}
                            </div>
                          )}

                          <div className="row">
                            <button
                              type="button"
                              style={{ flex: 1 }}
                              onClick={handleCheckVerification}
                              disabled={isCheckingVerify}
                            >
                              {isCheckingVerify ? t.authSubmitting : t.authVerifyRefreshBtn}
                            </button>
                            <button
                              type="button"
                              className="ghost"
                              style={{ flex: 1 }}
                              onClick={handleResendVerification}
                            >
                              {t.authVerifyResendBtn}
                            </button>
                          </div>

                          <div className="or" style={{ margin: '4px 0' }}>{t.authOrDivider}</div>

                          <button
                            type="button"
                            className="ghost gbtn"
                            onClick={handleGoogleAuth}
                            disabled={isSigningInGoogle}
                          >
                            <span
                              className="badge"
                              style={{
                                width: '24px',
                                height: '24px',
                                fontSize: '13px',
                                background: '#fff',
                                color: '#4285f4',
                              }}
                            >
                              G
                            </span>
                            <span>{isSigningInGoogle ? t.signingInGoogle : t.syncWithGoogleBtn}</span>
                          </button>
                        </div>
                      )}

                      <button
                        type="button"
                        className="ghost danger"
                        style={{ width: '100%', marginTop: '14px' }}
                        onClick={handleUnlink}
                      >
                        {t.signOut}
                      </button>
                      {isEmailVerified && (
                        <div className="sub" style={{ marginTop: '12px' }}>
                          {t.linkNoteSignedIn}
                        </div>
                      )}
                    </>
                  ) : (
                    <>
                      <div className="chips">
                        {(
                          [
                            ['in', t.authTabSignIn],
                            ['up', t.authTabSignUp],
                          ] as const
                        ).map(([modeVal, label]) => (
                          <button
                            key={modeVal}
                            type="button"
                            className={`chip ${authMode === modeVal ? 'on' : ''}`}
                            onClick={() => {
                              setAuthMode(modeVal);
                              setAuthError('');
                              setAuthInfo('');
                            }}
                          >
                            {label}
                          </button>
                        ))}
                      </div>

                      {authMode === 'up' && (
                        <div className="row" style={{ marginTop: '10px' }}>
                          <input
                            type="text"
                            placeholder={t.authNamePlaceholder}
                            autoComplete="name"
                            value={authName}
                            onChange={(e) => setAuthName(e.target.value)}
                            style={{ direction: lang === 'ar' ? 'rtl' : 'ltr', textAlign: 'start' }}
                          />
                        </div>
                      )}

                      <div className="row" style={{ marginTop: '10px' }}>
                        <input
                          type="email"
                          placeholder={t.authEmailPlaceholder}
                          autoComplete="email"
                          value={authEmail}
                          onChange={(e) => setAuthEmail(e.target.value)}
                        />
                      </div>

                      <div className="row" style={{ marginTop: '10px' }}>
                        <input
                          type="password"
                          placeholder={t.authPasswordPlaceholder}
                          autoComplete={authMode === 'up' ? 'new-password' : 'current-password'}
                          value={authPassword}
                          onChange={(e) => setAuthPassword(e.target.value)}
                          onKeyDown={(e) => e.key === 'Enter' && void handleEmailAuthSubmit()}
                        />
                      </div>

                      {authError && (
                        <div className="danger" style={{ fontSize: '13px', marginTop: '8px' }}>
                          {authError}
                        </div>
                      )}

                      {authInfo && (
                        <div style={{ color: 'var(--ok)', fontSize: '13px', marginTop: '8px' }}>
                          {authInfo}
                        </div>
                      )}

                      <button
                        type="button"
                        style={{ width: '100%', marginTop: '12px' }}
                        onClick={handleEmailAuthSubmit}
                        disabled={isSubmittingEmailAuth}
                      >
                        {isSubmittingEmailAuth
                          ? t.authSubmitting
                          : authMode === 'up'
                            ? t.authCreateAccountBtn
                            : t.authSignInBtn}
                      </button>

                      {authMode === 'in' && (
                        <button
                          type="button"
                          className="linkbtn"
                          onClick={handlePasswordReset}
                        >
                          {t.authForgotPasswordBtn}
                        </button>
                      )}

                      <div className="or">{t.authOrDivider}</div>

                      <button
                        type="button"
                        className="ghost gbtn"
                        onClick={handleGoogleAuth}
                        disabled={isSigningInGoogle}
                      >
                        <span
                          className="badge"
                          style={{
                            width: '24px',
                            height: '24px',
                            fontSize: '13px',
                            background: '#fff',
                            color: '#4285f4',
                          }}
                        >
                          G
                        </span>
                        <span>{isSigningInGoogle ? t.signingInGoogle : t.syncWithGoogleBtn}</span>
                      </button>
                    </>
                  )}
                </div>
              )}
            </div>
          ) : (
            /* Main Settings Overview */
            <>
              <div className="card">
                <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
                  <div className="av" style={linkedPhoto ? { padding: 0, overflow: 'hidden' } : undefined}>
                    {linkedPhoto ? (
                      <img
                        src={linkedPhoto}
                        alt={linkedDisplayName || 'Google'}
                        referrerPolicy="no-referrer"
                        style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                      />
                    ) : linkedDisplayName ? (
                      Array.from(linkedDisplayName)[0]
                    ) : (
                      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                        <circle cx="12" cy="8" r="4" />
                        <path d="M4 21c0-4 4-6 8-6s8 2 8 6" />
                      </svg>
                    )}
                  </div>
                  <div style={{ flex: 1, minWidth: 0 }}>
                    {linkedDisplayName && (
                      <div
                        style={{
                          fontSize: '17px',
                          fontWeight: 700,
                          overflow: 'hidden',
                          textOverflow: 'ellipsis',
                          whiteSpace: 'nowrap',
                        }}
                      >
                        {t.hello}{' '}
                        <span style={{ color: 'var(--acc)' }} dir="auto">
                          {linkedDisplayName}
                        </span>
                      </div>
                    )}
                    <div className="sub" style={{ overflowWrap: 'anywhere' }}>
                      {t.accountLabel}
                      {isLinked && linkedEmail ? (
                        <>
                          :{' '}
                          <span dir="auto" style={{ color: 'var(--text)' }}>
                            {linkedEmail}
                          </span>
                        </>
                      ) : (
                        ''
                      )}
                    </div>
                  </div>
                </div>
                <div className="sub" style={{ marginTop: '10px' }}>
                  {isLinked
                    ? t.deviceAndAccountSaved(history.length)
                    : t.deviceOnlySaved(history.length)}
                </div>
              </div>

              <div className="card">
                <b className="settings-card-title">{t.settingsTitle}</b>

                {/* 1. Font Row */}
                <button
                  type="button"
                  className="srow"
                  onClick={() => {
                    setHSub('font');
                    setFOpen(false);
                    setSOpen(false);
                  }}
                >
                  <span className="l">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                      <polyline points="4 7 4 4 20 4 20 7" />
                      <line x1="9" y1="20" x2="15" y2="20" />
                      <line x1="12" y1="4" x2="12" y2="20" />
                    </svg>
                    <span>{t.subTitles.font}</span>
                  </span>
                  <span className="v">
                    {fontFamily || t.defaultLabel}
                    <span style={{ display: 'inline-flex', transform: rowChevronTransform }}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M6 9l6 6 6-6" />
                      </svg>
                    </span>
                  </span>
                </button>

                {/* 2. Theme Row */}
                <button
                  type="button"
                  className="srow"
                  onClick={() => {
                    setHSub('theme');
                    setThemeDd(null);
                  }}
                >
                  <span className="l">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                      <circle cx="13.5" cy="6.5" r="1" />
                      <circle cx="17.5" cy="10.5" r="1" />
                      <circle cx="8.5" cy="7.5" r="1" />
                      <circle cx="6.5" cy="12.5" r="1" />
                      <path d="M12 2a10 10 0 100 20c1.1 0 2-.9 2-2 0-.5-.2-1-.5-1.3-.3-.3-.5-.8-.5-1.3 0-1.1.9-2 2-2H18a4 4 0 004-4c0-5-4.5-9-10-9z" />
                    </svg>
                    <span>{t.subTitles.theme}</span>
                  </span>
                  <span className="v">
                    {TH_LABELS[lang][theme]}
                    <span style={{ display: 'inline-flex', transform: rowChevronTransform }}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M6 9l6 6 6-6" />
                      </svg>
                    </span>
                  </span>
                </button>

                {/* 3. Notifications Row */}
                <button type="button" className="srow" onClick={() => setHSub('notif')}>
                  <span className="l">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                      <path d="M18 8a6 6 0 10-12 0c0 7-3 9-3 9h18s-3-2-3-9" />
                      <path d="M13.7 21a2 2 0 01-3.4 0" />
                    </svg>
                    <span>{t.notificationsTitle}</span>
                  </span>
                  <span className="v">
                    {devNotifOn ? <span style={{ color: 'var(--ok)' }}>{t.notifOnBadge}</span> : ''}
                    <span style={{ display: 'inline-flex', transform: rowChevronTransform }}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M6 9l6 6 6-6" />
                      </svg>
                    </span>
                  </span>
                </button>

                {/* 3b. Downloads Settings Row (Concurrent limit & Mobile data) */}
                <button type="button" className="srow" onClick={() => setHSub('downloads')}>
                  <span className="l">
                    <Download size={20} strokeWidth={2} />
                    <span>{t.subTitles.downloads}</span>
                  </span>
                  <span className="v">
                    <span>{t.downloadsRowSummary(maxConcurrentDownloads, allowMobileData)}</span>
                    <span style={{ display: 'inline-flex', transform: rowChevronTransform }}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M6 9l6 6 6-6" />
                      </svg>
                    </span>
                  </span>
                </button>

                {/* 4. Link Row */}
                <button type="button" className="srow" onClick={() => setHSub('link')}>
                  <span className="l">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                      <path d="M10 13a5 5 0 007.54.54l3-3a5 5 0 00-7.07-7.07l-1.72 1.71" />
                      <path d="M14 11a5 5 0 00-7.54-.54l-3 3a5 5 0 007.07 7.07l1.71-1.71" />
                    </svg>
                    <span>{t.subTitles.link}</span>
                  </span>
                  <span className="v">
                    {isLinked ? <span style={{ color: 'var(--ok)' }}>{t.linked}</span> : ''}
                    <span style={{ display: 'inline-flex', transform: rowChevronTransform }}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M6 9l6 6 6-6" />
                      </svg>
                    </span>
                  </span>
                </button>

                {/* 5. Language Row */}
                <button type="button" className="srow" onClick={() => setHSub('lang')}>
                  <span className="l">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                      <circle cx="12" cy="12" r="10" />
                      <line x1="2" y1="12" x2="22" y2="12" />
                      <path d="M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z" />
                    </svg>
                    <span>{t.subTitles.lang}</span>
                  </span>
                  <span className="v">
                    {lang === 'ar' ? 'العربية' : 'English'}
                    <span style={{ display: 'inline-flex', transform: rowChevronTransform }}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M6 9l6 6 6-6" />
                      </svg>
                    </span>
                  </span>
                </button>

                <div className="settings-actions-sep">
                  <button
                    type="button"
                    className="sact"
                    onClick={() => setTourStep(0)}
                  >
                    {t.replayTour}
                  </button>

                  <button
                    type="button"
                    className="sact danger"
                    id="wipe"
                    onClick={async () => {
                      if (!wipeArm) {
                        setWipeArm(true);
                        setTimeout(() => setWipeArm(false), 3000);
                      } else {
                        setWipeArm(false);
                        setHistory([]);
                        if (firebaseUser && firebaseUser.emailVerified) {
                          try {
                            await deleteAllUserDownloads(firebaseUser.uid);
                            cloudIdsRef.current = new Set();
                          } catch {}
                        }
                        triggerToast(t.historyLabel, t.historyCleared);
                      }
                    }}
                  >
                    {wipeArm ? t.confirmClearHistory : t.clearHistory}
                  </button>

                  <button
                    type="button"
                    className="sact danger"
                    onClick={async () => {
                      if (!wipeAllArm) {
                        setWipeAllArm(true);
                        setTimeout(() => setWipeAllArm(false), 3000);
                      } else {
                        setWipeAllArm(false);
                        if (firebaseUser) {
                          try {
                            if (firebaseUser.emailVerified) {
                              await eraseAllCloudUserData(firebaseUser.uid);
                            }
                            await signOutGoogle();
                          } catch {}
                        }
                        try {
                          [
                            'tanzeelati-theme',
                            'tanzeelati-acc',
                            'tanzeelati-dock',
                            'font-v1',
                            'link-v1',
                            'tanzeelati-commit-sha',
                            'tanzeelati-lang',
                            'lang-v1',
                            'mot-on',
                            'mot-min',
                            'dev-notif',
                            'dl-history-v1',
                            'tanzeelati-last-video-q',
                            'tanzeelati-last-audio-q',
                            'tanzeelati-onboarding-done',
                          ].forEach((k) => localStorage.removeItem(k));
                        } catch {}
                        setHistory([]);
                        triggerToast(t.erasedToastTitle, t.erasedToastBody);
                        setTimeout(() => window.location.reload(), 800);
                      }
                    }}
                  >
                    {wipeAllArm ? t.confirmClearHistory : t.eraseAllData}
                  </button>
                </div>
              </div>

              {/* Quranic Accountability Reminder Card */}
              <div className="card reminder-card">
                <div className="reminder-head">
                  <div className="reminder-ico" aria-hidden="true">
                    <BookOpen size={20} strokeWidth={2.1} />
                  </div>
                  <div style={{ minWidth: 0 }}>
                    <div className="reminder-title">{t.reminderTitle}</div>
                    <div className="reminder-sub">{t.reminderSubtitle}</div>
                  </div>
                </div>
                <div
                  className="reminder-lead"
                  lang={lang === 'ar' ? 'ar' : undefined}
                  dir={lang === 'ar' ? 'rtl' : 'auto'}
                >
                  {t.reminderLead}
                </div>
                <p className="reminder-ayah" lang="ar" dir="rtl">
                  {t.reminderAyah}
                </p>
                {t.reminderTranslation && (
                  <p className="reminder-trans">{t.reminderTranslation}</p>
                )}
                <div className="reminder-ref">{t.reminderRef}</div>
              </div>

              {/* Share App Card (matched to Injazati visual identity) */}
              <div className="card share-card">
                <div className="share-row">
                  <div style={{ minWidth: 0, flex: 1 }}>
                    <div className="share-title">
                      <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                        <circle cx="18" cy="5" r="3" />
                        <circle cx="6" cy="12" r="3" />
                        <circle cx="18" cy="19" r="3" />
                        <line x1="8.59" y1="13.51" x2="15.42" y2="17.49" />
                        <line x1="15.41" y1="6.51" x2="8.59" y2="10.49" />
                      </svg>
                      <span>{t.shareCardTitle}</span>
                    </div>
                    <div className="sub" style={{ marginTop: '4px', fontSize: '13px', lineHeight: 1.45 }}>
                      {t.shareCardDesc}
                    </div>
                  </div>
                  <button
                    type="button"
                    className="share-go"
                    aria-label={t.shareBtn}
                    title={t.shareBtn}
                    onClick={handleShareApp}
                  >
                    <Share2 size={19} strokeWidth={2.2} />
                  </button>
                </div>
              </div>

              {/* About Card */}
              <div className="card">
                <b className="about-card-title">{t.aboutTitle}</b>
                <div className="sub" style={{ lineHeight: 1.55 }}>
                  {t.aboutDesc}
                </div>
                <div className="about-foot">
                  <span className="about-ver-row">
                    <span>{t.versionLabel(APP_VERSION)}</span>
                    {(updateStatus === 'available' ||
                      updateStatus === 'ready_install' ||
                      updateStatus === 'permission_needed' ||
                      updateStatus === 'download_error') && (
                      <span className="about-upd-tag">{t.updateAvailableParen}</span>
                    )}
                  </span>
                  <button
                    type="button"
                    className="about-check-btn"
                    onClick={() => checkForUpdates(true)}
                  >
                    <RefreshCw
                      className={updateStatus === 'checking' ? 'upd-spin' : ''}
                      size={15}
                      strokeWidth={2.3}
                    />
                    <span>{t.checkUpdatesLabel}</span>
                  </button>
                </div>
                <PWAInstallButton lang={lang} />
                {(updateStatus === 'available' ||
                  updateStatus === 'ready_install' ||
                  updateStatus === 'permission_needed' ||
                  updateStatus === 'download_error') &&
                  updateInfo && (
                  <div className="about-upd-banner">
                    <span className="about-upd-banner-txt">
                      <span aria-hidden="true">🎉</span>
                      <span>{t.updateNewVersionBanner(updateInfo.version)}</span>
                    </span>
                    <button
                      type="button"
                      className="about-upd-view-btn"
                      onClick={() => setUpdateDialogOpen(true)}
                    >
                      {t.updateViewBtn}
                    </button>
                  </div>
                )}
              </div>

              {/* Feedback & Suggestions Card (matched to Injazati visual identity) */}
              <div className="card feedback-card">
                <div className="fb-head">
                  <div className="fb-ico" aria-hidden="true">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.1" strokeLinecap="round" strokeLinejoin="round">
                      <rect x="2" y="4" width="20" height="16" rx="3" />
                      <path d="M22 7l-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7" />
                    </svg>
                  </div>
                  <div style={{ minWidth: 0 }}>
                    <div className="fb-title">{t.feedbackTitle}</div>
                    <div className="fb-sub">{t.feedbackSubtitle}</div>
                  </div>
                </div>
                <p className="fb-desc">{t.feedbackDesc}</p>
                <div className="fb-action-row">
                  <a className="fb-mail" href={`mailto:${t.feedbackEmail}`}>
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                      <rect x="2" y="4" width="20" height="16" rx="3" />
                      <path d="M22 7l-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7" />
                    </svg>
                    <span>{t.feedbackEmail}</span>
                  </a>
                  <button
                    type="button"
                    className="ghost fb-copy-btn"
                    aria-label={t.copyEmailBtn}
                    title={t.copyEmailBtn}
                    onClick={handleCopyDevEmail}
                  >
                    <Copy size={18} strokeWidth={2.2} />
                  </button>
                </div>
              </div>
            </>
          )}
        </div>
        )}
      </main>

      {/* Floating Bottom Dock (#dock) */}
      <div id="dock">
        <div id="nav" role="tablist">
          <button
            id="tD"
            className={curTab === 'D' ? 'on' : ''}
            aria-label={t.navDownload}
            role="tab"
            aria-selected={curTab === 'D'}
            onClick={() => switchTab('D')}
          >
            <svg
              width="20"
              height="20"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2.2"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <path d="M12 4v11M7 11l5 5 5-5M5 20h14" />
            </svg>
            <span className="tn">{t.navDownload}</span>
          </button>

          <button
            id="tS"
            className={curTab === 'S' ? 'on' : ''}
            aria-label={t.navHistory}
            role="tab"
            aria-selected={curTab === 'S'}
            onClick={() => switchTab('S')}
            style={{ position: 'relative' }}
          >
            {(isDownloading || dlPhase === 'paused' || downloadQueue.length > 0 || bgJobs.length > 0) && (
              <span
                style={{
                  position: 'absolute',
                  top: '7px',
                  insetInlineEnd: '10px',
                  width: '8px',
                  height: '8px',
                  borderRadius: '50%',
                  background: curTab === 'S' ? '#fff' : dlPhase === 'paused' ? '#f59e0b' : 'var(--ok)',
                }}
                aria-hidden="true"
              />
            )}
            <svg
              width="20"
              height="20"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2.2"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <path d="M3 12a9 9 0 109-9 9 9 0 00-6.4 2.6L3 8" />
              <path d="M3 3v5h5M12 7v5l3 2" />
            </svg>
            <span className="tn">{t.navHistory}</span>
          </button>

          <button
            id="tW"
            className={curTab === 'W' ? 'on' : ''}
            aria-label={t.navStatuses}
            role="tab"
            aria-selected={curTab === 'W'}
            onClick={() => switchTab('W')}
          >
            <svg
              width="20"
              height="20"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2.1"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z" />
            </svg>
            <span className="tn">{t.navStatuses}</span>
          </button>
        </div>

        <button
          id="tH"
          className={curTab === 'H' ? 'on' : ''}
          aria-label={t.navMore}
          onClick={() => switchTab('H')}
        >
          {(updateStatus === 'available' ||
            updateStatus === 'ready_install' ||
            updateStatus === 'permission_needed' ||
            updateStatus === 'download_error') && (
            <span className="tH-dot" aria-label={t.updateAvailableAria}></span>
          )}
          <svg
            width="24"
            height="24"
            viewBox="0 0 24 24"
            fill="currentColor"
            aria-hidden="true"
          >
            <circle cx="5" cy="12" r="1.8" />
            <circle cx="12" cy="12" r="1.8" />
            <circle cx="19" cy="12" r="1.8" />
          </svg>
        </button>
      </div>

      {/* --- Shared / Clipboard Link Format & Quality Sheet --- */}
      {caughtVideo && (
        <div
          className="sheet-backdrop"
          onClick={() => {
            setCaughtPreviewActive(false);
            setCaughtVideo(null);
          }}
          role="dialog"
          aria-modal="true"
          aria-labelledby="caughtSheetTitle"
        >
          <div
            className="sheet-container"
            onClick={(e) => e.stopPropagation()}
            dir={lang === 'ar' ? 'rtl' : 'ltr'}
          >
            <div className="sheet-handle"></div>

            <div className="sheet-head">
              <div className="sheet-head-brand">
                <div className="sheet-brand-badge" aria-hidden="true">
                  <Download size={19} strokeWidth={2.4} />
                </div>
                <div style={{ minWidth: 0, flex: 1 }}>
                  <div className="sheet-meta-kicker">
                    {caughtVideo.platform} · {caughtVideo.duration}
                  </div>
                  <b id="caughtSheetTitle" style={{ fontSize: '17px', color: 'var(--text)', lineHeight: 1.3, display: 'block' }}>
                    {caughtVideo.source === 'share' ? t.sharedTitle : t.caughtTitle}
                  </b>
                </div>
              </div>
              <button
                type="button"
                className="ghost sheet-close"
                aria-label={t.close}
                title={t.close}
                onClick={() => {
                  setCaughtPreviewActive(false);
                  setCaughtVideo(null);
                }}
              >
                <X size={19} strokeWidth={2.4} />
              </button>
            </div>

            {(() => {
              const dupMatch = findPreviousDownloads(caughtVideo.url, history);
              if (!dupMatch) return null;
              const dupTitle =
                dupMatch.hasVideo && dupMatch.hasAudio
                  ? t.dupAlertTitleBoth
                  : dupMatch.hasAudio
                    ? t.dupAlertTitleAudio
                    : dupMatch.hasImage && !dupMatch.hasVideo
                      ? t.dupAlertTitleImage
                      : t.dupAlertTitleVideo;
              return (
                <div className="dup-alert-banner dup-alert-sheet" role="status">
                  <div className="dup-alert-ico" aria-hidden="true">
                    <AlertTriangle size={16} strokeWidth={2.3} />
                  </div>
                  <div className="dup-alert-body">
                    <b>{dupTitle}</b>
                    <span>{t.dupAlertHint}</span>
                  </div>
                  <button
                    type="button"
                    className="dup-alert-btn"
                    onClick={() => {
                      setCaughtPreviewActive(false);
                      setCaughtVideo(null);
                      switchTab('S');
                    }}
                  >
                    {t.dupAlertViewHistory}
                  </button>
                </div>
              );
            })()}

            {/* Real playable video preview block without nested card border */}
            <div className="sheet-pv-wrap">
              <div className="pv-head-row" style={{ marginBottom: '10px' }}>
                <div className="pv-head-meta">
                  <b style={{ fontSize: '14.5px' }}>{caughtVideo.title}</b>
                  <span style={{ fontSize: '12.5px' }}>
                    {isResolvingCaught ? t.resolvingQualities : caughtVideo.author}
                  </span>
                </div>
                {(caughtVideo.previewUrl || caughtVideo.embedUrl) && (
                  <button
                    type="button"
                    className="ghost pv-toggle-btn"
                    aria-label={caughtPreviewActive ? t.hidePreviewBtn : t.previewVideoBtn}
                    title={caughtPreviewActive ? t.hidePreviewBtn : t.previewVideoBtn}
                    onClick={() => {
                      if (caughtPreviewActive) {
                        setCaughtPreviewActive(false);
                      } else {
                        setCaughtPreviewMode(
                          caughtVideo.previewUrl
                            ? 'video'
                            : caughtVideo.embedUrl
                              ? 'embed'
                              : 'none'
                        );
                        setCaughtPreviewActive(true);
                      }
                    }}
                  >
                    {caughtPreviewActive ? (
                      <EyeOff size={18} strokeWidth={2.2} />
                    ) : (
                      <Play size={17} fill="currentColor" strokeWidth={2} />
                    )}
                  </button>
                )}
              </div>

              {(() => {
                const playable = resolvePreviewSrc(caughtVideo.previewUrl);
                const embedSrc = caughtVideo.embedUrl;
                if (caughtPreviewActive) {
                  if (caughtPreviewMode === 'video' && playable) {
                    return (
                      <div className="pv-player-box">
                        <video
                          className="pv-video"
                          src={playable}
                          poster={caughtVideo.thumbnail}
                          controls
                          autoPlay
                          playsInline
                          preload="metadata"
                          onError={() => {
                            if (embedSrc) setCaughtPreviewMode('embed');
                            else setCaughtPreviewMode('none');
                          }}
                        />
                      </div>
                    );
                  }
                  if (caughtPreviewMode === 'embed' && embedSrc) {
                    return (
                      <div className="pv-player-box">
                        <iframe
                          className="pv-embed"
                          src={embedSrc}
                          title={caughtVideo.title}
                          allow="autoplay; encrypted-media; picture-in-picture"
                          allowFullScreen
                          referrerPolicy="strict-origin-when-cross-origin"
                        />
                      </div>
                    );
                  }
                  return <p className="pv-unavail">{t.videoPreviewUnavailable}</p>;
                }

                return (
                  <div className="pv-player-box">
                    <button
                      type="button"
                      className="pv-poster-btn"
                      onClick={() => {
                        if (playable) {
                          setCaughtPreviewMode('video');
                          setCaughtPreviewActive(true);
                        } else if (embedSrc) {
                          setCaughtPreviewMode('embed');
                          setCaughtPreviewActive(true);
                        }
                      }}
                      aria-label={t.previewVideoBtn}
                    >
                      {caughtVideo.thumbnail && (
                        <img
                          src={caughtVideo.thumbnail}
                          alt={caughtVideo.title}
                          referrerPolicy="no-referrer"
                        />
                      )}
                      <span className="pv-poster-scrim" aria-hidden="true"></span>
                      {(playable || embedSrc) && (
                        <span className="pv-play-core">
                          <Play size={22} fill="currentColor" strokeWidth={2} />
                        </span>
                      )}
                    </button>
                  </div>
                );
              })()}

              <div className="sheet-url-line" style={{ marginTop: '10px' }} title={caughtVideo.url}>
                <code>{caughtVideo.url}</code>
              </div>
            </div>

            {(() => {
              const hasCaughtVideo = (caughtVideo.videoOptions?.length || 0) > 0;
              const hasCaughtAudio = (caughtVideo.audioOptions?.length || 0) > 0;
              const hasCaughtImage = (caughtVideo.imageOptions?.length || 0) > 0;
              const caughtCarousel = caughtVideo.mediaItems || [];
              const canShowCaughtOpts =
                hasCaughtVideo || hasCaughtAudio || hasCaughtImage || caughtCarousel.length > 0;

              if (!canShowCaughtOpts) {
                return (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', marginTop: '4px' }}>
                    <div className="q-composer-hint" role="status" style={{ marginTop: 0 }}>
                      {isResolvingCaught ? (
                        <Loader2 size={18} strokeWidth={2.2} className="upd-spin" />
                      ) : (
                        <EmojiIcon name="sparkles" size={18} />
                      )}
                      <span>
                        {isResolvingCaught ? t.resolvingQualities : t.fetchErrorBody}
                      </span>
                    </div>
                    <button
                      type="button"
                      className="ghost"
                      aria-label={t.openInDownloadTab}
                      title={t.openInDownloadTab}
                      style={{ width: '100%', minHeight: '48px', display: 'inline-flex', alignItems: 'center', justifyContent: 'center' }}
                      onClick={handleOpenCaughtInApp}
                    >
                      <ExternalLink size={20} strokeWidth={2.2} />
                    </button>
                  </div>
                );
              }

              const availableCaughtModes: Array<'video' | 'audio' | 'image'> = [];
              if (hasCaughtVideo) availableCaughtModes.push('video');
              if (hasCaughtAudio) availableCaughtModes.push('audio');
              if (hasCaughtImage) availableCaughtModes.push('image');

              let effectiveMode: 'video' | 'audio' | 'image' = caughtMode;
              if (!availableCaughtModes.includes(effectiveMode)) {
                effectiveMode = availableCaughtModes[0] || 'video';
              }
              const caughtTabIdx = Math.max(0, availableCaughtModes.indexOf(effectiveMode));

              const rawList =
                effectiveMode === 'image'
                  ? caughtVideo.imageOptions || []
                  : effectiveMode === 'video'
                    ? caughtVideo.videoOptions || []
                    : caughtVideo.audioOptions || [];
              const chosenServer =
                rawList.find((o) => o.key === caughtQuality) || rawList[0];
              const chosenLabel = chosenServer
                ? lang === 'ar'
                  ? chosenServer.labelAr
                  : chosenServer.labelEn
                : caughtQuality;
              const chosenSize = chosenServer?.sizeText || '—';
              const predictedExt = getPredictedExt(
                effectiveMode === 'audio',
                chosenServer?.key || caughtQuality,
                chosenServer?.directUrl,
                effectiveMode === 'image'
              );
              const defaultStem = sanitizeBaseFilename(caughtVideo.title);
              const activeStem = stripMediaExt(caughtFilenameStem) || defaultStem;
              const predictedName = `${sanitizeBaseFilename(activeStem)}.${predictedExt}`;
              const sizeBadge =
                chosenServer?.sizeText && chosenServer.sizeText !== '—'
                  ? chosenServer.sizeText
                  : null;
              const isBusy =
                isDownloading || dlPhase === 'paused' || Boolean(activeSessionRef.current);
              const caughtMetaForQueue = {
                title: caughtVideo.title,
                author: caughtVideo.author,
                duration: caughtVideo.duration,
                thumbnail: caughtVideo.thumbnail,
                previewUrl: caughtVideo.previewUrl,
                embedUrl: caughtVideo.embedUrl,
                resolvedUrl: caughtVideo.url,
                fallbackStreamUrl: caughtVideo.fallbackStreamUrl,
                fallbackAudioUrl: caughtVideo.fallbackAudioUrl,
                isPhotoPost: caughtVideo.isPhotoPost,
                videoOptions: caughtVideo.videoOptions,
                audioOptions: caughtVideo.audioOptions,
                imageOptions: caughtVideo.imageOptions,
                mediaItems: caughtVideo.mediaItems,
              };
              const showCaughtCarousel =
                caughtCarousel.length > 1 || (effectiveMode === 'image' && caughtCarousel.length > 0);

              return (
                <>
                  <div className="dl-card-sep" style={{ marginTop: '4px' }} />

                  {/* Selection: Video, Audio, or Photos */}
                  {availableCaughtModes.length > 1 && (
                    <div
                      className="mt"
                      data-m={effectiveMode}
                      data-cols={availableCaughtModes.length}
                      data-idx={caughtTabIdx}
                      role="tablist"
                    >
                      <span className="pill"></span>
                      {hasCaughtVideo && (
                        <button
                          className={effectiveMode === 'video' ? 'on' : ''}
                          type="button"
                          role="tab"
                          aria-selected={effectiveMode === 'video'}
                          aria-label={t.videoTab}
                          onClick={() => {
                            setCaughtMode('video');
                            setCaughtQuality(
                              caughtVideo.videoOptions?.[0]?.key || OPTIONS.video[0][0]
                            );
                          }}
                        >
                          <Film size={16} strokeWidth={2.2} />
                          <span>{t.videoTab}</span>
                        </button>
                      )}
                      {hasCaughtAudio && (
                        <button
                          className={effectiveMode === 'audio' ? 'on' : ''}
                          type="button"
                          role="tab"
                          aria-selected={effectiveMode === 'audio'}
                          aria-label={t.audioTab}
                          onClick={() => {
                            setCaughtMode('audio');
                            setCaughtQuality(
                              caughtVideo.audioOptions?.[0]?.key || OPTIONS.audio[0][0]
                            );
                          }}
                        >
                          <Music size={16} strokeWidth={2.2} />
                          <span>{t.audioTab}</span>
                        </button>
                      )}
                      {hasCaughtImage && (
                        <button
                          className={effectiveMode === 'image' ? 'on' : ''}
                          type="button"
                          role="tab"
                          aria-selected={effectiveMode === 'image'}
                          aria-label={t.photosTab}
                          onClick={() => {
                            setCaughtMode('image');
                            setCaughtQuality(
                              caughtVideo.imageOptions?.[0]?.key || OPTIONS.image[0][0]
                            );
                          }}
                        >
                          <ImageIcon size={16} strokeWidth={2.2} />
                          <span>{t.photosTab}</span>
                        </button>
                      )}
                    </div>
                  )}

                  {showCaughtCarousel && (() => {
                    const selectedCaughtItems = caughtCarousel.filter((it) =>
                      caughtSelectedMediaIndices.has(it.index)
                    );
                    const allCaughtSelected =
                      caughtCarousel.length > 0 && selectedCaughtItems.length === caughtCarousel.length;
                    const toggleCaughtItem = (idx: number) => {
                      setCaughtSelectedMediaIndices((prev) => {
                        const next = new Set(prev);
                        if (next.has(idx)) next.delete(idx);
                        else next.add(idx);
                        return next;
                      });
                    };
                    const toggleCaughtAll = () => {
                      if (allCaughtSelected) setCaughtSelectedMediaIndices(new Set());
                      else setCaughtSelectedMediaIndices(new Set(caughtCarousel.map((it) => it.index)));
                    };
                    return (
                      <div className="media-gallery-card" aria-label={t.mediaItemsCount(caughtCarousel.length)}>
                        <div className="media-gallery-head">
                          <span className="media-gallery-title">
                            <LayoutGrid size={16} strokeWidth={2.2} />
                            <span>{t.mediaItemsCount(caughtCarousel.length)}</span>
                          </span>
                          {caughtCarousel.length > 1 && (
                            <div className="media-gallery-actions">
                              <button
                                type="button"
                                className="media-sel-all-btn"
                                onClick={toggleCaughtAll}
                              >
                                <span className={`media-sel-all-box ${allCaughtSelected ? 'on' : ''}`}>
                                  {allCaughtSelected && <Check size={11} strokeWidth={3} />}
                                </span>
                                <span>{allCaughtSelected ? t.mediaDeselectAll : t.mediaSelectAll}</span>
                                <span className="media-sel-count">
                                  {t.mediaSelectedCount(selectedCaughtItems.length, caughtCarousel.length)}
                                </span>
                              </button>
                              <button
                                type="button"
                                className="media-gallery-all-btn"
                                disabled={selectedCaughtItems.length === 0}
                                onClick={() => {
                                  enqueueAllMediaCarousel(
                                    selectedCaughtItems,
                                    caughtVideo.url,
                                    caughtMetaForQueue,
                                    caughtFilenameStem
                                  );
                                  setCaughtPreviewActive(false);
                                  setIsEditingCaughtFilename(false);
                                  setCaughtVideo(null);
                                  switchTab('D');
                                }}
                              >
                                <Download size={14} strokeWidth={2.4} />
                                <span>
                                  {allCaughtSelected
                                    ? t.saveAllMediaBtn(caughtCarousel.length)
                                    : t.mediaDownloadSelected(selectedCaughtItems.length)}
                                </span>
                              </button>
                            </div>
                          )}
                        </div>
                        <div className="media-gallery-grid">
                          {caughtCarousel.map((item, pos) => {
                            const thumbSrc = resolvePreviewSrc(item.thumbnail || item.url);
                            const isChecked = caughtSelectedMediaIndices.has(item.index);
                            return (
                              <article
                                key={`caught-slide-${item.index}`}
                                className={`media-item-card ${caughtCarousel.length > 1 && isChecked ? 'sel' : ''}`}
                              >
                                <div className="media-item-thumb">
                                  <button
                                    type="button"
                                    className="media-item-thumb-btn"
                                    aria-label={t.mediaPreviewAria(pos + 1)}
                                    onClick={() =>
                                      setMediaLightbox({
                                        items: caughtCarousel,
                                        index: pos,
                                        title: caughtVideo.title,
                                        source: 'caught',
                                      })
                                    }
                                  >
                                    {thumbSrc ? (
                                      <img
                                        src={thumbSrc}
                                        alt={`${caughtVideo.title} ${pos + 1}`}
                                        loading="lazy"
                                        referrerPolicy="no-referrer"
                                      />
                                    ) : (
                                      <EmojiIcon name={item.type === 'video' ? 'video' : 'sparkles'} size={24} />
                                    )}
                                    <span className="media-item-zoom-hint" aria-hidden="true">
                                      <ZoomIn size={13} strokeWidth={2.4} />
                                    </span>
                                  </button>
                                  <span className="media-item-badge">
                                    {item.type === 'image' ? (
                                      <ImageIcon size={11} strokeWidth={2.3} />
                                    ) : (
                                      <Film size={11} strokeWidth={2.3} />
                                    )}
                                    <span>{pos + 1}</span>
                                  </span>
                                  {caughtCarousel.length > 1 && (
                                    <button
                                      type="button"
                                      className={`media-item-check ${isChecked ? 'on' : ''}`}
                                      aria-label={t.mediaSelectItemAria(pos + 1)}
                                      aria-pressed={isChecked}
                                      onClick={(e) => {
                                        e.stopPropagation();
                                        toggleCaughtItem(item.index);
                                      }}
                                    >
                                      {isChecked && <Check size={14} strokeWidth={3} />}
                                    </button>
                                  )}
                                </div>
                                <div className="media-item-foot">
                                  <span className="media-item-meta">
                                    {item.sizeText && item.sizeText !== '—'
                                      ? item.sizeText
                                      : item.type === 'image'
                                        ? t.photoTypeLabel
                                        : t.videoTypeLabel}
                                  </span>
                                  <button
                                    type="button"
                                    className="media-item-save"
                                    aria-label={t.savePhotoBtn}
                                    title={t.savePhotoBtn}
                                    onClick={() => {
                                      enqueueMediaCarouselSlide(
                                        item,
                                        caughtVideo.url,
                                        caughtMetaForQueue,
                                        caughtFilenameStem
                                      );
                                      setCaughtPreviewActive(false);
                                      setIsEditingCaughtFilename(false);
                                      setCaughtVideo(null);
                                      switchTab('D');
                                    }}
                                  >
                                    <Download size={15} strokeWidth={2.4} />
                                  </button>
                                </div>
                              </article>
                            );
                          })}
                        </div>
                      </div>
                    );
                  })()}

                  {/* Selection: Rectangular Quality Picker List */}
                  <div className="q-rect-list" role="radiogroup" aria-label={t.qualityLabel}>
                    {rawList.map((o) => {
                      const selected = (chosenServer?.key || caughtQuality) === o.key;
                      const label = lang === 'ar' ? o.labelAr : o.labelEn;
                      const desc = lang === 'ar' ? o.descAr : o.descEn;
                      return (
                        <button
                          type="button"
                          key={o.key}
                          role="radio"
                          aria-checked={selected}
                          className={`q-rect-item ${selected ? 'on' : ''}`}
                          onClick={() => setCaughtQuality(o.key)}
                        >
                          <span className="q-rect-main">
                            <span className="q-rect-radio" aria-hidden="true">
                              {selected && <Check size={13} strokeWidth={3.2} />}
                            </span>
                            <span className="q-rect-text">
                              <span className="q-rect-title">{label}</span>
                              {desc && <span className="q-rect-desc">{desc}</span>}
                            </span>
                          </span>
                          {o.sizeText && o.sizeText !== '—' && (
                            <span className="q-rect-size">{o.sizeText}</span>
                          )}
                        </button>
                      );
                    })}
                  </div>

                  {/* Output File Preview Summary inside Share Sheet */}
                  <div className="file-summary" aria-label={t.outputPreviewTitle}>
                    <div className="file-summary-title">
                      <EmojiIcon name={effectiveMode === 'audio' ? 'music' : 'video'} size={16} />
                      <span>{t.outputPreviewTitle}</span>
                    </div>
                    <div className="file-summary-row">
                      <span className="k">{t.outputFileNameLabel}</span>
                      <div className="file-name-inline">
                        <span className="v" title={predictedName}>
                          {renderFileName(predictedName)}
                        </span>
                        <button
                          type="button"
                          className="file-rename-btn"
                          aria-label={isEditingCaughtFilename ? t.renameDoneBtn : t.renameInputAria}
                          title={isEditingCaughtFilename ? t.renameDoneBtn : t.renameBtn}
                          onClick={() => {
                            if (!isEditingCaughtFilename && !caughtFilenameStem) {
                              setCaughtFilenameStem(defaultStem);
                            }
                            setIsEditingCaughtFilename((v) => !v);
                          }}
                        >
                          {isEditingCaughtFilename ? (
                            <Check size={15} strokeWidth={2.5} />
                          ) : (
                            <Pencil size={15} strokeWidth={2.2} />
                          )}
                        </button>
                      </div>
                    </div>
                    {isEditingCaughtFilename && (
                      <div className="file-rename-box">
                        <div className="file-rename-field">
                          <input
                            type="text"
                            className="file-rename-input"
                            dir="auto"
                            autoFocus
                            aria-label={t.renameInputAria}
                            placeholder={t.renamePlaceholder}
                            value={caughtFilenameStem}
                            onChange={(e) => setCaughtFilenameStem(e.target.value)}
                            onKeyDown={(e) => {
                              if (e.key === 'Enter') setIsEditingCaughtFilename(false);
                            }}
                          />
                          <span className="file-rename-ext">.{predictedExt}</span>
                        </div>
                        <div className="file-rename-actions">
                          {caughtFilenameStem.trim() !== '' && caughtFilenameStem.trim() !== defaultStem && (
                            <button
                              type="button"
                              className="ghost"
                              aria-label={t.renameResetBtn}
                              title={t.renameResetBtn}
                              onClick={() => setCaughtFilenameStem('')}
                            >
                              <RotateCcw size={16} strokeWidth={2.2} />
                            </button>
                          )}
                          <button
                            type="button"
                            aria-label={t.renameDoneBtn}
                            title={t.renameDoneBtn}
                            onClick={() => setIsEditingCaughtFilename(false)}
                          >
                            <Check size={17} strokeWidth={2.5} />
                          </button>
                        </div>
                      </div>
                    )}
                    <div className="file-summary-row">
                      <span className="k">{t.outputFormatLabel}</span>
                      <span className="v">{chosenLabel}</span>
                    </div>
                    <div className="file-summary-row">
                      <span className="k">{t.outputRealSizeLabel}</span>
                      <span className="v size">{chosenSize}</span>
                    </div>
                  </div>

                  {/* Icon-First Action Row matching #pD */}
                  <div className="go-actions-row" style={{ marginTop: '14px', marginBottom: 0 }}>
                    <button
                      type="button"
                      className="go"
                      aria-label={isBusy ? t.addToQueueBtn : t.downloadNowQuality}
                      title={isBusy ? t.addToQueueBtn : t.downloadNowQuality}
                      onClick={handleDownloadFromCaught}
                    >
                      {isBusy ? (
                        <ListPlus size={22} strokeWidth={2.4} />
                      ) : (
                        <Download size={22} strokeWidth={2.4} />
                      )}
                      {sizeBadge && <span className="go-size-badge">{sizeBadge}</span>}
                    </button>

                    <button
                      type="button"
                      className="ghost go-queue-btn"
                      aria-label={t.openInDownloadTab}
                      title={t.openInDownloadTab}
                      onClick={handleOpenCaughtInApp}
                    >
                      <ExternalLink size={20} strokeWidth={2.2} />
                    </button>
                  </div>
                </>
              );
            })()}
          </div>
        </div>
      )}

      {/* --- App Update Bottom Sheet --- */}
      {updateDialogOpen && (
        <div
          className="sheet-backdrop"
          style={{ zIndex: 200 }}
          onClick={() => {
            if (updateStatus !== 'updating') setUpdateDialogOpen(false);
          }}
          role="dialog"
          aria-modal="true"
        >
          <div className="upd-sheet" onClick={(e) => e.stopPropagation()} dir={lang === 'ar' ? 'rtl' : 'ltr'}>
            {updateStatus === 'checking' && (
              <>
                <div className="upd-hdr">
                  <div className="upd-sparkle" aria-hidden="true">
                    <RefreshCw className="upd-spin" size={21} strokeWidth={2.2} />
                  </div>
                  <div className="upd-hdr-info">
                    <h3>{t.updateCheckingTitle}</h3>
                    <div className="upd-hdr-meta">{t.updateCheckingPill}</div>
                  </div>
                </div>
                <p className="upd-body-desc">{t.updateCheckingDesc}</p>
                <div className="upd-sheet-actions">
                  <button
                    type="button"
                    className="upd-pill-later"
                    style={{ flex: 1 }}
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.close}
                  </button>
                </div>
              </>
            )}

            {updateStatus === 'latest' && (
              <>
                <div className="upd-hdr">
                  <div className="upd-sparkle ok" aria-hidden="true">
                    <Check size={22} strokeWidth={2.6} />
                  </div>
                  <div className="upd-hdr-info">
                    <h3>{t.updateLatestTitle}</h3>
                    <div className="upd-hdr-meta">
                      {t.versionLabel(APP_VERSION)}
                    </div>
                  </div>
                </div>
                <p className="upd-body-desc">
                  {t.updateLatestDescBefore}
                  <span dir="ltr" style={{ color: 'var(--acc)', fontWeight: 700 }}>{APP_VERSION}</span>
                  {t.updateLatestDescAfter}
                </p>
                <div className="upd-sheet-actions">
                  <button
                    type="button"
                    className="upd-pill-primary"
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.updateLatestBtn}
                  </button>
                </div>
              </>
            )}

            {updateStatus === 'available' && updateInfo && (
              <>
                <div className="upd-hdr">
                  <div className="upd-sparkle" aria-hidden="true">
                    <Sparkles size={22} strokeWidth={2.1} />
                  </div>
                  <div className="upd-hdr-info">
                    <h3>{t.updateAvailTitle}</h3>
                    <div className="upd-hdr-meta">
                      <span>{t.updateNewVerColon} </span>
                      <span dir="ltr" style={{ color: 'var(--acc)', fontWeight: 700 }}>{updateInfo.version}</span>
                      {formattedUpdateDate ? (
                        <>
                          {' • '}
                          <span dir="ltr">{formattedUpdateDate}</span>
                        </>
                      ) : null}
                      {updateInfo.apkSizeBytes && updateInfo.apkSizeBytes > 0 ? (
                        <>
                          {' • '}
                          <span dir="ltr">{formatUpdateMB(updateInfo.apkSizeBytes)}</span>
                        </>
                      ) : null}
                    </div>
                  </div>
                </div>

                <div className="upd-whatsnew">
                  <div className="upd-whatsnew-h">{t.updateFeaturesHeading}</div>
                  <ul>
                    {activeUpdateFeatures.map((feat, idx) => (
                      <li key={idx}>{feat}</li>
                    ))}
                  </ul>
                </div>

                <div className="upd-sheet-actions">
                  <button
                    type="button"
                    className="upd-pill-primary"
                    onClick={applyAppUpdate}
                  >
                    {t.updateDownloadNowBtn}
                  </button>
                  <button
                    type="button"
                    className="upd-pill-later"
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.laterBtn}
                  </button>
                </div>
              </>
            )}

            {updateStatus === 'updating' && (
              <>
                <div className="upd-hdr">
                  <div className="upd-sparkle" aria-hidden="true">
                    <RefreshCw className="upd-spin" size={21} strokeWidth={2.2} />
                  </div>
                  <div className="upd-hdr-info">
                    <h3>{t.updateUpdatingTitle}</h3>
                    <div className="upd-hdr-meta">{t.updateUpdatingPill(Math.floor(updateProgress))}</div>
                  </div>
                </div>
                <div className="bar" style={{ margin: '6px 0 8px' }}>
                  <div
                    className="fill run"
                    style={{ width: `${updateTotalBytes > 0 ? Math.max(2, updateProgress) : 38}%` }}
                  ></div>
                </div>
                <div className="upd-dl-meta" dir="ltr">
                  <span>
                    {updateTotalBytes > 0
                      ? `${formatUpdateMB(updateDlBytes)} / ${formatUpdateMB(updateTotalBytes)}`
                      : updateDlBytes > 0
                        ? formatUpdateMB(updateDlBytes)
                        : '—'}
                  </span>
                  <span>{updateSpeedMBs ? `${updateSpeedMBs} MB/s` : ''}</span>
                </div>
                <p className="upd-body-desc" style={{ marginBottom: 18 }}>{t.updateUpdatingDesc}</p>
                <div className="upd-sheet-actions">
                  <button
                    type="button"
                    className="upd-pill-later"
                    style={{ flex: 1 }}
                    onClick={handleCancelUpdateDownload}
                  >
                    {t.updateCancelDownloadBtn}
                  </button>
                </div>
              </>
            )}

            {updateStatus === 'ready_install' && (
              <>
                <div className="upd-hdr">
                  <div className="upd-sparkle ok" aria-hidden="true">
                    <Check size={22} strokeWidth={2.6} />
                  </div>
                  <div className="upd-hdr-info">
                    <h3>{t.updateReadyToInstallTitle}</h3>
                    <div className="upd-hdr-meta">{t.updateReadyToInstallPill}</div>
                  </div>
                </div>
                <p className="upd-body-desc">{t.updateReadyToInstallDesc}</p>
                <div className="upd-sheet-actions">
                  <button
                    type="button"
                    className="upd-pill-primary"
                    onClick={handleInstallDownloadedUpdate}
                  >
                    <Download size={17} strokeWidth={2.4} />
                    <span>{t.updateInstallNowBtn}</span>
                  </button>
                  <button
                    type="button"
                    className="upd-pill-later"
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.laterBtn}
                  </button>
                </div>
              </>
            )}

            {updateStatus === 'permission_needed' && (
              <>
                <div className="upd-hdr">
                  <div className="upd-sparkle warn" aria-hidden="true">
                    <AlertTriangle size={22} strokeWidth={2.2} />
                  </div>
                  <div className="upd-hdr-info">
                    <h3>{t.updatePermissionTitle}</h3>
                    <div className="upd-hdr-meta">{t.updatePermissionPill}</div>
                  </div>
                </div>
                <p className="upd-body-desc">{t.updatePermissionDesc}</p>
                <div className="upd-sheet-actions">
                  <button
                    type="button"
                    className="upd-pill-primary"
                    onClick={handleInstallDownloadedUpdate}
                  >
                    <Download size={17} strokeWidth={2.4} />
                    <span>{t.updateInstallNowBtn}</span>
                  </button>
                  <button
                    type="button"
                    className="upd-pill-later"
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.laterBtn}
                  </button>
                </div>
              </>
            )}

            {updateStatus === 'download_error' && (
              <>
                <div className="upd-hdr">
                  <div className="upd-sparkle err" aria-hidden="true">
                    <X size={22} strokeWidth={2.4} />
                  </div>
                  <div className="upd-hdr-info">
                    <h3>{t.updateDownloadErrTitle}</h3>
                    <div className="upd-hdr-meta">{t.updateDownloadErrPill}</div>
                  </div>
                </div>
                <p className="upd-body-desc">{t.updateDownloadErrDesc}</p>
                <div className="upd-sheet-actions" style={{ flexWrap: 'wrap' }}>
                  <button
                    type="button"
                    className="upd-pill-primary"
                    onClick={applyAppUpdate}
                  >
                    <RotateCcw size={16} strokeWidth={2.3} />
                    <span>{t.retryBtn}</span>
                  </button>
                  <button
                    type="button"
                    className="upd-pill-later"
                    onClick={handleOpenUpdateInBrowser}
                  >
                    {t.updateOpenInBrowserBtn}
                  </button>
                </div>
                <div className="upd-sheet-actions" style={{ marginTop: 8 }}>
                  <button
                    type="button"
                    className="upd-pill-later"
                    style={{ flex: 1 }}
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.laterBtn}
                  </button>
                </div>
              </>
            )}

            {updateStatus === 'error' && (
              <>
                <div className="upd-hdr">
                  <div className="upd-sparkle err" aria-hidden="true">
                    <X size={22} strokeWidth={2.4} />
                  </div>
                  <div className="upd-hdr-info">
                    <h3>{t.updateErrorTitle}</h3>
                    <div className="upd-hdr-meta">{t.updateErrorPill}</div>
                  </div>
                </div>
                <p className="upd-body-desc">{t.updateErrorDesc}</p>
                <div className="upd-sheet-actions">
                  <button
                    type="button"
                    className="upd-pill-primary"
                    onClick={() => checkForUpdates(true)}
                  >
                    {t.retryBtn}
                  </button>
                  <button
                    type="button"
                    className="upd-pill-later"
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.laterBtn}
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {/* --- First-Launch Interactive Per-Tab Spotlight Tour --- */}
      {tourStep >= 0 && (
        <OnboardingScreen
          step={tourStep}
          lang={lang}
          theme={theme}
          onStepChange={setTourStep}
          onSwitchTab={switchTab}
          onResetSettingsSub={() => setHSub(null)}
          onClose={closeTour}
          onLangChange={handleLanguageSwitch}
          onThemeChange={handleThemeChipSelect}
        />
      )}

      {/* --- WhatsApp Status Preview Sheet --- */}
      {waPreviewItem && (
        <div
          className="sheet-backdrop"
          style={{ zIndex: 180 }}
          onClick={() => setWaPreviewItem(null)}
          role="dialog"
          aria-modal="true"
        >
          <div
            className="sheet-container"
            onClick={(e) => e.stopPropagation()}
            dir={lang === 'ar' ? 'rtl' : 'ltr'}
          >
            <div className="sheet-handle"></div>
            <div className="sheet-head">
              <div className="sheet-head-brand">
                <div className="sheet-brand-badge" aria-hidden="true">
                  <EmojiIcon name="whatsapp" size={22} />
                </div>
                <div style={{ minWidth: 0, flex: 1 }}>
                  <div className="sheet-meta-kicker">
                    {waPreviewItem.sourceApp || 'WhatsApp'} · {waPreviewItem.sizeText}
                  </div>
                  <b style={{ fontSize: '17px', display: 'block' }}>{t.waPreviewTitle}</b>
                </div>
              </div>
              <button
                type="button"
                className="ghost sheet-close"
                aria-label={t.close}
                title={t.close}
                onClick={() => setWaPreviewItem(null)}
              >
                <X size={19} strokeWidth={2.4} />
              </button>
            </div>

            <div className="wa-preview-box">
              {waPreviewItem.isVideo ? (
                waPreviewItem.resolvedPreviewUrl ? (
                  <video
                    src={waPreviewItem.resolvedPreviewUrl}
                    controls
                    autoPlay
                    playsInline
                  />
                ) : (
                  <EmojiIcon name="video" size={44} />
                )
              ) : waPreviewItem.resolvedPreviewUrl ? (
                <img src={waPreviewItem.resolvedPreviewUrl} alt={waPreviewItem.name} />
              ) : (
                <EmojiIcon name="sparkles" size={44} />
              )}
            </div>

            <button
              type="button"
              className="go"
              style={{ marginBottom: 0 }}
              aria-label={t.waSaveBtn}
              title={t.waSaveBtn}
              onClick={async () => {
                const target = waPreviewItem;
                setWaPreviewItem(null);
                const ok = await saveSingleWhatsAppStatus(target, target.isVideo && waIncludeVideos);
                if (ok) {
                  triggerToast(t.completedToastTitle, t.waSavedSingleToast(target.name.slice(0, 26)));
                }
              }}
            >
              <Download size={22} strokeWidth={2.4} />
            </button>
          </div>
        </div>
      )}

      {/* --- History Web Media Preview Sheet --- */}
      {historyPreviewItem && (
        <div
          className="sheet-backdrop"
          style={{ zIndex: 185 }}
          role="dialog"
          aria-modal="true"
          onClick={() => setHistoryPreviewItem(null)}
        >
          <div
            className="sheet-container"
            onClick={(e) => e.stopPropagation()}
            dir={lang === 'ar' ? 'rtl' : 'ltr'}
          >
            <div className="sheet-handle"></div>
            <div className="sheet-head">
              <div className="sheet-head-brand">
                <div className="sheet-brand-badge" aria-hidden="true">
                  <EmojiIcon
                    name={historyPreviewItem.entry.isImage ? 'sparkles' : historyPreviewItem.entry.a ? 'music' : 'video'}
                    size={20}
                  />
                </div>
                <div style={{ minWidth: 0, flex: 1 }}>
                  <div className="sheet-meta-kicker">
                    {[historyPreviewItem.entry.platform, historyPreviewItem.entry.sizeText]
                      .filter(Boolean)
                      .join(' · ') || t.historyTitle}
                  </div>
                  <b
                    style={{
                      fontSize: '15px',
                      display: 'block',
                      overflow: 'hidden',
                      textOverflow: 'ellipsis',
                      whiteSpace: 'nowrap',
                    }}
                  >
                    {lang === 'en' && historyPreviewItem.entry.enName
                      ? historyPreviewItem.entry.enName
                      : historyPreviewItem.entry.n}
                  </b>
                </div>
              </div>
              <button
                type="button"
                className="ghost sheet-close"
                aria-label={t.close}
                title={t.close}
                onClick={() => setHistoryPreviewItem(null)}
              >
                <X size={19} strokeWidth={2.4} />
              </button>
            </div>

            <div className="wa-preview-box">
              {historyPreviewItem.loading ? (
                <Loader2 size={28} className="spin" />
              ) : historyPreviewItem.entry.isImage && historyPreviewItem.streamUrl ? (
                <img src={historyPreviewItem.streamUrl} alt={historyPreviewItem.entry.n} />
              ) : historyPreviewItem.entry.a && historyPreviewItem.streamUrl ? (
                <div className="hist-audio-player">
                  {historyPreviewItem.entry.thumb && (
                    <img
                      src={historyPreviewItem.entry.thumb}
                      alt={historyPreviewItem.entry.n}
                      referrerPolicy="no-referrer"
                    />
                  )}
                  <audio src={historyPreviewItem.streamUrl} controls autoPlay style={{ width: '100%' }} />
                </div>
              ) : historyPreviewItem.streamUrl ? (
                <video
                  src={historyPreviewItem.streamUrl}
                  poster={historyPreviewItem.entry.thumb}
                  controls
                  autoPlay
                  playsInline
                />
              ) : (
                <EmojiIcon name={historyPreviewItem.entry.a ? 'music' : 'video'} size={42} />
              )}
            </div>
            <div className="hist-preview-actions">
              {safeHttpUrl(historyPreviewItem.entry.sourceUrl) && (
                <>
                  <button
                    type="button"
                    className="ghost"
                    onClick={() => void handleCopyHistoryUrl(historyPreviewItem.entry.sourceUrl)}
                  >
                    <Copy size={16} strokeWidth={2.2} />
                    <span>{t.historyCopyLinkBtn}</span>
                  </button>
                  <button
                    type="button"
                    className="dl-live-btn resume"
                    onClick={() => handleLoadHistoryUrl(historyPreviewItem.entry)}
                  >
                    <Download size={16} strokeWidth={2.3} />
                    <span>{t.historyRedownloadBtn}</span>
                  </button>
                </>
              )}
              <button
                type="button"
                className="ghost q-item-action danger hist-preview-del"
                aria-label={t.historyRemoveBtn}
                title={t.historyRemoveBtn}
                onClick={() => {
                  const id = historyPreviewItem.entry.id;
                  setHistoryPreviewItem(null);
                  handleRemoveHistoryItem(id);
                }}
              >
                <Trash2 size={16} strokeWidth={2.1} />
              </button>
            </div>
          </div>
        </div>
      )}

      {/* --- WhatsApp Batch Video Choice Dialog --- */}
      {waBatchDialogOpen && (() => {
        const pCount = waItems.filter((i) => !i.isVideo).length;
        const vCount = waItems.filter((i) => i.isVideo).length;
        return (
          <div className="dlg-backdrop" onClick={() => setWaBatchDialogOpen(false)} role="dialog" aria-modal="true">
            <div className="dlg-card" onClick={(e) => e.stopPropagation()} dir={lang === 'ar' ? 'rtl' : 'ltr'}>
              <button
                type="button"
                className="ghost sheet-close dlg-close-corner"
                aria-label={t.cancel}
                title={t.cancel}
                onClick={() => setWaBatchDialogOpen(false)}
              >
                <X size={18} strokeWidth={2.4} />
              </button>
              <div className="upd-glow" aria-hidden="true">
                <EmojiIcon name="whatsapp" size={28} />
              </div>
              <h3 className="dlg-title">{t.waBatchDialogTitle}</h3>
              <p className="dlg-desc">{t.waBatchDialogDesc(pCount, vCount)}</p>
              <div className="dlg-actions row-actions">
                <button
                  type="button"
                  className="go"
                  style={{ marginBottom: 0, flex: 1 }}
                  aria-label={t.waBatchWithVideos(pCount + vCount)}
                  title={t.waBatchWithVideos(pCount + vCount)}
                  onClick={() => {
                    setWaIncludeVideos(true);
                    void executeBatchSaveWhatsApp(true);
                  }}
                >
                  <Download size={19} strokeWidth={2.4} />
                  <Film size={18} strokeWidth={2.2} />
                  <span style={{ fontVariantNumeric: 'tabular-nums' }}>{pCount + vCount}</span>
                </button>
                {pCount > 0 && (
                  <button
                    type="button"
                    className="ghost"
                    style={{ flex: 1 }}
                    aria-label={t.waBatchPhotosOnly(pCount)}
                    title={t.waBatchPhotosOnly(pCount)}
                    onClick={() => {
                      setWaIncludeVideos(false);
                      void executeBatchSaveWhatsApp(false);
                    }}
                  >
                    <ImageIcon size={19} strokeWidth={2.2} />
                    <span style={{ fontVariantNumeric: 'tabular-nums' }}>{pCount}</span>
                  </button>
                )}
              </div>
            </div>
          </div>
        );
      })()}

      {/* --- Single Video Prompt When Video Download Toggle is Off --- */}
      {waVideoPromptItem && (
        <div className="dlg-backdrop" onClick={() => setWaVideoPromptItem(null)} role="dialog" aria-modal="true">
          <div className="dlg-card" onClick={(e) => e.stopPropagation()} dir={lang === 'ar' ? 'rtl' : 'ltr'}>
            <button
              type="button"
              className="ghost sheet-close dlg-close-corner"
              aria-label={t.cancel}
              title={t.cancel}
              onClick={() => setWaVideoPromptItem(null)}
            >
              <X size={18} strokeWidth={2.4} />
            </button>
            <div className="upd-glow" aria-hidden="true">
              <Film size={25} strokeWidth={2.2} />
            </div>
            <h3 className="dlg-title">{t.waVideoChoiceTitle}</h3>
            <p className="dlg-desc">{t.waVideoChoiceDesc}</p>
            <div className="dlg-actions">
              <button
                type="button"
                className="go"
                style={{ marginBottom: 0 }}
                aria-label={t.waEnableAndSaveVideo}
                title={t.waEnableAndSaveVideo}
                onClick={async () => {
                  const target = waVideoPromptItem;
                  setWaVideoPromptItem(null);
                  setWaIncludeVideos(true);
                  const ok = await saveSingleWhatsAppStatus(target, true);
                  if (ok) {
                    triggerToast(t.completedToastTitle, t.waSavedSingleToast(target.name.slice(0, 26)));
                  }
                }}
              >
                <Download size={21} strokeWidth={2.4} />
                <Film size={19} strokeWidth={2.2} />
              </button>
            </div>
          </div>
        </div>
      )}

      {/* --- Share Apps Sheet (Desktop / WebView fallback) --- */}
      {shareSheetOpen && (() => {
        const { shareUrl, shareTitle, shareText } = getAppShareInfo();
        const combinedText = `${shareText}\n${shareUrl}`;
        const shareTargets = [
          {
            id: 'whatsapp',
            label: t.shareWhatsApp,
            href: `https://wa.me/?text=${encodeURIComponent(combinedText)}`,
            bg: 'rgba(37, 211, 102, 0.14)',
            color: '#25d366',
            icon: (
              <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z" />
              </svg>
            ),
          },
          {
            id: 'telegram',
            label: t.shareTelegram,
            href: `https://t.me/share/url?url=${encodeURIComponent(shareUrl)}&text=${encodeURIComponent(shareText)}`,
            bg: 'rgba(34, 158, 217, 0.14)',
            color: '#229ed9',
            icon: (
              <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="m22 2-7 20-4-9-9-4Z" />
                <path d="M22 2 11 13" />
              </svg>
            ),
          },
          {
            id: 'x',
            label: t.shareX,
            href: `https://twitter.com/intent/tweet?text=${encodeURIComponent(shareText)}&url=${encodeURIComponent(shareUrl)}`,
            bg: 'rgba(148, 163, 184, 0.16)',
            color: 'var(--text)',
            icon: (
              <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor">
                <path d="M18.244 2.25h3.308l-7.227 8.26 8.502 11.24H16.17l-5.214-6.817L4.99 21.75H1.68l7.73-8.835L1.254 2.25H8.08l4.713 6.231zm-1.161 17.52h1.833L7.084 4.126H5.117z" />
              </svg>
            ),
          },
          {
            id: 'facebook',
            label: t.shareFacebook,
            href: `https://www.facebook.com/sharer/sharer.php?u=${encodeURIComponent(shareUrl)}`,
            bg: 'rgba(24, 119, 242, 0.14)',
            color: '#1877f2',
            icon: (
              <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="M18 2h-3a5 5 0 0 0-5 5v3H7v4h3v8h4v-8h3l1-4h-4V7a1 1 0 0 1 1-1h3z" />
              </svg>
            ),
          },
          {
            id: 'email',
            label: t.shareEmail,
            href: `mailto:?subject=${encodeURIComponent(shareTitle)}&body=${encodeURIComponent(`${shareText}\n\n${shareUrl}`)}`,
            bg: 'rgba(16, 185, 129, 0.14)',
            color: '#10b981',
            icon: (
              <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <rect width="20" height="16" x="2" y="4" rx="2" />
                <path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7" />
              </svg>
            ),
          },
        ];

        return (
          <div
            className="sheet-backdrop"
            style={{ zIndex: 185 }}
            onClick={() => setShareSheetOpen(false)}
            role="dialog"
            aria-modal="true"
          >
            <div
              className="sheet-container"
              onClick={(e) => e.stopPropagation()}
              dir={lang === 'ar' ? 'rtl' : 'ltr'}
            >
              <div className="sheet-handle"></div>
              <div className="sheet-head">
                <div className="sheet-head-brand">
                  <div className="sheet-brand-badge" aria-hidden="true">
                    <Share2 size={19} strokeWidth={2.2} />
                  </div>
                  <div style={{ minWidth: 0, flex: 1 }}>
                    <div className="sheet-meta-kicker">{t.appName}</div>
                    <b style={{ fontSize: '17px', display: 'block' }}>{t.shareSheetTitle}</b>
                  </div>
                </div>
                <button
                  type="button"
                  className="ghost sheet-close"
                  aria-label={t.close}
                  title={t.close}
                  onClick={() => setShareSheetOpen(false)}
                >
                  <X size={19} strokeWidth={2.4} />
                </button>
              </div>

              <div className="share-link-box" title={shareUrl}>
                <span>{shareUrl}</span>
              </div>

              <div className="share-apps-grid">
                {shareTargets.map((item) => (
                  <a
                    key={item.id}
                    className="share-app-btn"
                    href={item.href}
                    target="_blank"
                    rel="noopener noreferrer"
                    onClick={() => {
                      setShareSheetOpen(false);
                      triggerToast(t.shareSuccessToast, item.label);
                    }}
                  >
                    <div className="share-app-ico" style={{ background: item.bg, color: item.color }}>
                      {item.icon}
                    </div>
                    <span>{item.label}</span>
                  </a>
                ))}

                <button
                  type="button"
                  className="share-app-btn"
                  aria-label={t.shareCopyLinkBtn}
                  title={t.shareCopyLinkBtn}
                  onClick={async () => {
                    const copied = await writeClipboardSafely(shareUrl);
                    setShareSheetOpen(false);
                    if (copied) {
                      triggerToast(t.shareSuccessToast, t.shareCopiedToast);
                    } else {
                      triggerToast(t.shareSuccessToast, shareUrl);
                    }
                  }}
                >
                  <div className="share-app-ico" style={{ background: 'var(--accbg)', color: 'var(--acc)' }}>
                    <Copy size={20} strokeWidth={2.2} />
                  </div>
                  <span>{t.shareCopyLinkBtn}</span>
                </button>
              </div>
            </div>
          </div>
        );
      })()}

      {/* Full-Size Multi-Image Preview Lightbox */}
      {mediaLightbox && (() => {
        const curItem = mediaLightbox.items[mediaLightbox.index];
        if (!curItem) return null;
        const fullSrc = resolvePreviewSrc(
          curItem.type === 'video' ? (curItem.url || curItem.thumbnail) : (curItem.url || curItem.thumbnail)
        );
        const posterSrc = resolvePreviewSrc(curItem.thumbnail);
        const activeSet =
          mediaLightbox.source === 'caught' ? caughtSelectedMediaIndices : selectedMediaIndices;
        const isSel = activeSet.has(curItem.index);
        const canMultiSelect = mediaLightbox.items.length > 1;
        const toggleCurrent = () => {
          const setter =
            mediaLightbox.source === 'caught'
              ? setCaughtSelectedMediaIndices
              : setSelectedMediaIndices;
          setter((prev) => {
            const next = new Set(prev);
            if (next.has(curItem.index)) next.delete(curItem.index);
            else next.add(curItem.index);
            return next;
          });
        };
        const goPrev = () =>
          setMediaLightbox((prev) =>
            prev
              ? {
                  ...prev,
                  index: (prev.index - 1 + prev.items.length) % prev.items.length,
                }
              : null
          );
        const goNext = () =>
          setMediaLightbox((prev) =>
            prev ? { ...prev, index: (prev.index + 1) % prev.items.length } : null
          );
        return (
          <div
            className="media-lightbox-backdrop"
            role="dialog"
            aria-modal="true"
            aria-label={t.mediaPreviewAria(mediaLightbox.index + 1)}
            onClick={() => setMediaLightbox(null)}
          >
            <div className="media-lightbox-dialog" onClick={(e) => e.stopPropagation()}>
              <div className="media-lightbox-head">
                <div className="media-lightbox-title-wrap">
                  <span className="media-lightbox-counter">
                    {mediaLightbox.index + 1} / {mediaLightbox.items.length}
                  </span>
                  <span className="media-lightbox-title">{mediaLightbox.title}</span>
                </div>
                <button
                  type="button"
                  className="media-lightbox-close"
                  aria-label={t.mediaLightboxCloseAria}
                  onClick={() => setMediaLightbox(null)}
                >
                  <X size={18} strokeWidth={2.4} />
                </button>
              </div>
              <div className="media-lightbox-stage">
                {canMultiSelect && (
                  <button
                    type="button"
                    className="media-lightbox-nav prev"
                    aria-label={t.mediaLightboxPrevAria}
                    onClick={goPrev}
                  >
                    {lang === 'ar' ? (
                      <ChevronRight size={22} strokeWidth={2.4} />
                    ) : (
                      <ChevronLeft size={22} strokeWidth={2.4} />
                    )}
                  </button>
                )}
                {curItem.type === 'video' && fullSrc ? (
                  <video
                    key={`lb-v-${curItem.index}`}
                    src={fullSrc}
                    poster={posterSrc || undefined}
                    controls
                    playsInline
                    className="media-lightbox-media"
                  />
                ) : fullSrc ? (
                  <img
                    key={`lb-i-${curItem.index}`}
                    src={fullSrc}
                    alt={`${mediaLightbox.title} ${mediaLightbox.index + 1}`}
                    referrerPolicy="no-referrer"
                    className="media-lightbox-media"
                  />
                ) : (
                  <EmojiIcon name="sparkles" size={44} />
                )}
                {canMultiSelect && (
                  <button
                    type="button"
                    className="media-lightbox-nav next"
                    aria-label={t.mediaLightboxNextAria}
                    onClick={goNext}
                  >
                    {lang === 'ar' ? (
                      <ChevronLeft size={22} strokeWidth={2.4} />
                    ) : (
                      <ChevronRight size={22} strokeWidth={2.4} />
                    )}
                  </button>
                )}
              </div>
              <div className="media-lightbox-foot">
                <span className="media-lightbox-meta">
                  {curItem.sizeText && curItem.sizeText !== '—'
                    ? curItem.sizeText
                    : curItem.type === 'image'
                      ? t.photoTypeLabel
                      : t.videoTypeLabel}
                </span>
                {canMultiSelect && (
                  <button
                    type="button"
                    className={`media-lightbox-toggle ${isSel ? 'on' : ''}`}
                    onClick={toggleCurrent}
                  >
                    <span className={`media-sel-all-box ${isSel ? 'on' : ''}`}>
                      {isSel && <Check size={11} strokeWidth={3} />}
                    </span>
                    <span>{isSel ? t.mediaLightboxSelected : t.mediaLightboxSelect}</span>
                  </button>
                )}
              </div>
            </div>
          </div>
        );
      })()}

      {/* Floating Toast Notification (.nbn) */}
      {toastMsg && (
        <div className="nbn">
          <div className="ni">
            {toastMsg.icon === 'bell' ? (
              <EmojiIcon name="bell" size={20} />
            ) : toastMsg.icon === 'clipboard' ? (
              <EmojiIcon name="clipboard" size={20} />
            ) : (
              <EmojiIcon name="check" size={20} />
            )}
          </div>
          <div style={{ minWidth: 0 }}>
            <b>{toastMsg.title}</b>
            <span className="t">{toastMsg.body}</span>
          </div>
        </div>
      )}
      <OfflineIndicator lang={lang} />
    </div>
  );
}
