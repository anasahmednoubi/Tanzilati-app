import React, { useState, useEffect, useRef } from 'react';
import { flushSync } from 'react-dom';
import { Capacitor, registerPlugin } from '@capacitor/core';
import { Clipboard } from '@capacitor/clipboard';
import type { User } from 'firebase/auth';
import {
  subscribeAuthState,
  signInWithGoogle,
  signInWithEmail,
  signUpWithEmail,
  resetPasswordWithEmail,
  resendVerificationEmail,
  reloadAuthUser,
  signOutGoogle,
  syncUserProfile,
  uploadDownloadItems,
  subscribeUserDownloads,
  deleteAllUserDownloads,
  eraseAllCloudUserData,
  sanitizeDownloadId,
  type CloudDownloadInput,
} from './firebase';
import { EmojiIcon } from './components/EmojiIcon';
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
  if (lower.includes('pinterest.com') || lower.includes('pin.it')) return 'Pinterest';
  if (lower.includes('soundcloud')) return 'SoundCloud';
  if (lower.includes('vimeo.com')) return 'Vimeo';
  return 'Web';
};

interface HistoryEntry {
  id: string;
  n: string;
  enName?: string;
  a: boolean;
  fresh?: boolean;
  sourceUrl?: string;
  platform?: string;
  sizeText?: string;
  thumb?: string;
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
  filename?: string;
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

const APP_VERSION = '1.5.0';
const APP_BUILD = 15;
const GITHUB_REPO = 'anasahmednoubi/Tanzilati-app';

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
  videoOptions: ServerFormatOption[];
  audioOptions: ServerFormatOption[];
  fallbackStreamUrl?: string;
  fallbackAudioUrl?: string;
  previewUrl?: string;
  embedUrl?: string;
  userAgent?: string;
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

interface TanzeelatiMediaPlugin {
  resolveMedia(options: { url: string }): Promise<ServerMediaInfo>;
  getPendingSharedUrl(): Promise<{ url: string; subject?: string }>;
  clearPendingSharedUrl(): Promise<{ ok: boolean }>;
  downloadMedia(options: {
    jobId: string;
    url: string;
    videoUrl?: string;
    audioUrl?: string;
    userAgent?: string;
    qualityKey?: string;
    filename: string;
    mimeType: string;
    transcodeUrl?: string;
    alreadyTranscoded?: boolean;
    isAudio: boolean;
  }): Promise<{ ok: boolean; jobId: string; filename: string; savedPath?: string; fileSize?: number }>;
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
  addListener(
    eventName: 'downloadProgress',
    listenerFunc: (data: {
      jobId: string;
      phase: 'downloading' | 'extracting' | 'complete' | 'cancelled' | 'error';
      progress: number;
      speedMBs?: string;
      etaSec?: number;
    }) => void
  ): Promise<{ remove: () => Promise<void> }>;
  addListener(
    eventName: 'sharedLinkReceived',
    listenerFunc: (data: { url: string; subject?: string }) => void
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
  videoOptions?: ServerFormatOption[];
  audioOptions?: ServerFormatOption[];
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
    /((?:www\.|m\.|mbasic\.|web\.|touch\.)?(?:youtube\.com|youtu\.be|tiktok\.com|vm\.tiktok\.com|vt\.tiktok\.com|instagram\.com|instagr\.am|facebook\.com|fb\.watch|fb\.com|fb\.me|twitter\.com|x\.com|threads\.net|threads\.com|reddit\.com|redd\.it|soundcloud\.com|vimeo\.com|pin\.it|pinterest\.com)\/[^\s<>"'{}|\\^`.,;:!?)\]]+)/i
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
  const ytMatch = cleanUrl.match(
    /(?:youtu\.be\/|youtube\.com\/(?:watch\?v=|embed\/|shorts\/|v\/))([a-zA-Z0-9_-]{11})/i
  );
  if (ytMatch) {
    const videoId = ytMatch[1];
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
    for (const host of ['https://api.piped.private.coffee', 'https://pipedapi.kavin.rocks']) {
      try {
        const pRes = await fetch(`${host}/streams/${videoId}`, {
          signal: AbortSignal.timeout(4500),
        });
        if (pRes.ok) {
          const pData = await pRes.json();
          if (pData.title) title = pData.title;
          if (pData.uploader) author = pData.uploader;
          if (Number(pData.duration) > 0) durSec = Number(pData.duration);
          const prog = pData.videoStreams?.find(
            (v: any) => !v.videoOnly && v.format !== 'HLS' && v.url
          );
          if (prog) {
            directVideo = prog.url;
            directVideoBytes = Number(prog.contentLength) || 0;
          }
          const aud = pData.audioStreams?.find((a: any) => a.url);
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

  // 3. TWITTER / X (fxtwitter first, vxtwitter backup)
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
        const vid = tweet?.media?.videos?.[0];
        const mp4Variants = (vid?.variants || [])
          .filter((v: any) => v.content_type === 'video/mp4' && v.url)
          .sort((a: any, b: any) => (b.bitrate || 0) - (a.bitrate || 0));
        const bestVariant = mp4Variants[0];
        const bestUrl = bestVariant?.url || vid?.url;
        if (bestUrl) {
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
            title: (tweet?.text || (isEn ? 'X Video' : 'فيديو منصة X')).slice(0, 70),
            author: tweet?.author?.name ? `${tweet.author.name} (@${tweet.author.screen_name})` : 'X User',
            duration: durStr,
            durationSec: durSec,
            thumbnail: vid?.thumbnail_url || '',
            platformAr: 'منصة X',
            platformEn: 'X Platform',
            engine: 'fxtwitter',
            previewUrl: mp4Variants[1]?.url || bestUrl,
            videoOptions: [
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
            ],
            audioOptions: [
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
            ],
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
        const media = j.media_extended?.[0];
        const videoUrl = media?.type === 'video' ? media.url : undefined;
        if (videoUrl) {
          return {
            url: cleanUrl,
            title: (j.text || (isEn ? 'X / Twitter Video' : 'فيديو منصة X')).slice(0, 70),
            author: j.user_name ? `${j.user_name} (@${j.user_screen_name})` : 'X User',
            duration: '—',
            durationSec: 0,
            thumbnail: media?.thumbnail_url || '',
            platformAr: 'منصة X',
            platformEn: 'X Platform',
            engine: 'vxtwitter',
            previewUrl: videoUrl,
            videoOptions: [
              {
                key: 'best',
                labelAr: 'أفضل جودة متاحة (MP4)',
                labelEn: 'Best Available (MP4)',
                descAr: 'MP4 · جودة أصلية',
                descEn: 'MP4 · Original Quality',
                sizeText: '—',
                directUrl: videoUrl,
              },
            ],
            audioOptions: [
              {
                key: 'mp3-320',
                labelAr: 'MP3 – استخراج الصوت',
                labelEn: 'MP3 – Audio Extract',
                descAr: 'MP3 · صوت فقط',
                descEn: 'MP3 · Audio Only',
                sizeText: '—',
                directUrl: videoUrl,
              },
            ],
          };
        }
      }
    } catch {}
  }

  // 4. DIRECT MEDIA FILES ONLY (.mp4, .mp3, etc.)
  const isDirectMedia = /\.(mp4|m4v|mov|webm|mp3|m4a|aac|wav|ogg)($|\?)/i.test(cleanUrl);
  if (!isDirectMedia) {
    return null;
  }

  const isAudioExt = /\.(mp3|m4a|aac|wav|ogg)($|\?)/i.test(cleanUrl);
  const cleanTitle = cleanUrl.replace(/^https?:\/\/(www\.)?/, '').slice(0, 50);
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
  name.replace(/\.(mp4|m4a|mp3|opus|webm|mkv|avi|mov)$/i, '').trim();

const sanitizeBaseFilename = (rawTitle: string, fallback = 'tanzeelati-media') =>
  stripMediaExt(rawTitle)
    .replace(/[<>:"/\\|?*\x00-\x1f]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 80) || fallback;

const getPredictedExt = (isAudio: boolean, formatKey: string, _directUrl?: string) => {
  if (!isAudio) return 'mp4';
  if (formatKey === 'm4a') return 'm4a';
  if (formatKey === 'opus') return 'opus';
  return 'mp3';
};

const buildPredictedFilename = (
  rawTitle: string,
  isAudio: boolean,
  formatKey: string,
  directUrl?: string
) => {
  const safe = sanitizeBaseFilename(rawTitle);
  const ext = getPredictedExt(isAudio, formatKey, directUrl);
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

  // Video Fetch & Mode
  const [url, setUrl] = useState('');
  const [isFetching, setIsFetching] = useState(false);
  const [isRevealed, setIsRevealed] = useState(false);
  const [mode, setMode] = useState<'video' | 'audio'>('video');
  const [qv, setQv] = useState<string>(OPTIONS_I18N.ar.video[0][0]);
  const [ddOpen, setDdOpen] = useState(false);
  const [customFilenameStem, setCustomFilenameStem] = useState('');
  const [isEditingFilename, setIsEditingFilename] = useState(false);

  // Video Details in Main Card (null means prompt/default)
  const [customVideoMeta, setCustomVideoMeta] = useState<{
    title: string;
    author: string;
    duration: string;
    thumbnail?: string;
    previewUrl?: string;
    embedUrl?: string;
    resolvedUrl?: string;
    videoOptions?: ServerFormatOption[];
    audioOptions?: ServerFormatOption[];
  } | null>(null);

  const [mainPreviewActive, setMainPreviewActive] = useState(false);
  const [mainPreviewMode, setMainPreviewMode] = useState<'video' | 'embed' | 'none'>('video');

  const currentVideoTitle = customVideoMeta?.title || t.sampleTitle;
  const currentVideoAuthor = customVideoMeta?.author || t.sampleAuthor;
  const currentVideoDuration = customVideoMeta?.duration || '—';

  // Real Server Download State
  const [isDownloading, setIsDownloading] = useState(false);
  const [dlPhase, setDlPhase] = useState<'idle' | 'cancelled' | 'downloading' | 'extracting' | 'complete'>('idle');
  const [progress, setProgress] = useState(0);
  const [speedVal, setSpeedVal] = useState<string | null>(null);
  const [etaSec, setEtaSec] = useState<number | null>(null);
  const [showRes, setShowRes] = useState(false);
  const [activeDlMeta, setActiveDlMeta] = useState<ActiveDownloadMeta | null>(null);
  const timerRef = useRef<number | null>(null);
  const activeJobIdRef = useRef<string | null>(null);

  const stateText =
    dlPhase === 'idle'
      ? t.readyToDownload
      : dlPhase === 'cancelled'
        ? t.cancelled
        : dlPhase === 'downloading'
          ? t.downloading
          : dlPhase === 'extracting'
            ? t.extractingAudio
            : t.downloadComplete;
  const speedText = `${t.speedLabel} ${speedVal ? `${speedVal} MB/s` : '—'}`;
  const etaText = `${t.etaLabel} ${etaSec !== null ? `${etaSec} ${t.secUnit}` : '—'}`;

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
  const [hSub, setHSub] = useState<'font' | 'theme' | 'lang' | 'link' | 'notif' | null>(null);
  const [wipeArm, setWipeArm] = useState(false);
  const [wipeAllArm, setWipeAllArm] = useState(false);
  const [motOn, setMotOn] = useState<boolean>(() => {
    try {
      return localStorage.getItem('mot-on') === '1';
    } catch {
      return false;
    }
  });
  const [motMin, setMotMin] = useState<number>(() => {
    try {
      return +(localStorage.getItem('mot-min') || '60') || 60;
    } catch {
      return 60;
    }
  });
  const [devNotifOn, setDevNotifOn] = useState<boolean>(() => {
    try {
      return localStorage.getItem('dev-notif') === '1';
    } catch {
      return false;
    }
  });
  const [devNotifMsg, setDevNotifMsg] = useState('');
  const [tourStep, setTourStep] = useState<number>(-1);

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
  const [lastSyncedAt, setLastSyncedAt] = useState<number | null>(null);
  const [authError, setAuthError] = useState('');
  const [toastMsg, setToastMsg] = useState<{ title: string; body: string; icon?: 'check' | 'bell' | 'clipboard' } | null>(null);

  const historyRef = useRef<HistoryEntry[]>(history);
  historyRef.current = history;
  const firebaseUserRef = useRef<User | null>(firebaseUser);
  firebaseUserRef.current = firebaseUser;
  const cloudIdsRef = useRef<Set<string>>(new Set());
  const hasMergedLocalOnLoginRef = useRef<boolean>(false);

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
    const activeUser = firebaseUserRef.current;
    const canCloudSync = Boolean(activeUser && activeUser.emailVerified);
    const normalized: HistoryEntry = {
      ...entry,
      createdAtMs: entry.createdAtMs || Date.now(),
      synced: canCloudSync,
    };
    setHistory((prev) => [normalized, ...prev]);

    if (canCloudSync && activeUser) {
      setIsSyncingCloud(true);
      uploadDownloadItems(activeUser.uid, [toCloudDownload(normalized)], cloudIdsRef.current)
        .then(() => {
          setLastSyncedAt(Date.now());
        })
        .catch(() => {
          const curT = UI_TEXT[langRef.current];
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
      if (!user) {
        cloudIdsRef.current = new Set();
        setLastSyncedAt(null);
        setIsSyncingCloud(false);
      } else {
        setAuthError('');
      }
    });
    return () => unsubAuth();
  }, []);

  useEffect(() => {
    if (!firebaseUser || !firebaseUser.emailVerified) {
      cloudIdsRef.current = new Set();
      setIsSyncingCloud(false);
      return;
    }

    setIsSyncingCloud(true);
    void syncUserProfile(firebaseUser).catch(() => {});

    const unsubDownloads = subscribeUserDownloads(
      firebaseUser.uid,
      (cloudRecords) => {
        const cloudIds = new Set(cloudRecords.map((r) => r.id));
        cloudIdsRef.current = cloudIds;

        const existingLocal = historyRef.current;
        if (!hasMergedLocalOnLoginRef.current) {
          hasMergedLocalOnLoginRef.current = true;
          const localToUpload = existingLocal
            .filter((item) => !cloudIds.has(sanitizeDownloadId(item.id)))
            .map((item) => toCloudDownload(item));

          if (localToUpload.length > 0) {
            void uploadDownloadItems(firebaseUser.uid, localToUpload, cloudIds)
              .then(() => {
                setLastSyncedAt(Date.now());
              })
              .catch(() => {})
              .finally(() => {
                setIsSyncingCloud(false);
              });
          } else {
            setLastSyncedAt(Date.now());
            setIsSyncingCloud(false);
          }
        } else {
          setLastSyncedAt(Date.now());
          setIsSyncingCloud(false);
        }

        const freshIds = new Set(
          existingLocal.filter((h) => h.fresh).map((h) => sanitizeDownloadId(h.id))
        );
        const localThumbById = new Map<string, string>();
        for (const h of existingLocal) {
          if (h.thumb) localThumbById.set(sanitizeDownloadId(h.id), h.thumb);
        }

        const cloudMapped: HistoryEntry[] = cloudRecords.map((r) => ({
          id: r.id,
          n: r.name,
          enName: r.enName,
          a: r.isAudio,
          fresh: freshIds.has(r.id),
          sourceUrl: r.sourceUrl,
          platform: r.platform,
          sizeText: r.sizeText,
          thumb: localThumbById.get(r.id),
          createdAtMs: r.createdAtMs,
          synced: true,
        }));

        const pendingLocals = existingLocal
          .filter((item) => !cloudIds.has(sanitizeDownloadId(item.id)))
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
      }
    );

    return () => {
      unsubDownloads();
    };
  }, [firebaseUser?.uid, firebaseUser?.emailVerified, verifyTick]);

  // --- Clipboard & Share Sheet Catcher State ---
  const [caughtVideo, setCaughtVideo] = useState<CaughtVideoInfo | null>(null);
  const [caughtMode, setCaughtMode] = useState<'video' | 'audio'>('video');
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
    'idle' | 'checking' | 'available' | 'latest' | 'updating' | 'error'
  >('idle');
  const [updateInfo, setUpdateInfo] = useState<UpdateInfo | null>(null);
  const [updateProgress, setUpdateProgress] = useState(0);
  const [updateDialogOpen, setUpdateDialogOpen] = useState(false);
  const updateTimerRef = useRef<number | null>(null);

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
            releaseUrl: latestRelease.html_url,
            commitSha: latestCommit?.sha,
          };
          setUpdateInfo(nextUpdate);
          setUpdateStatus('available');
          if (!manual) {
            const curT = UI_TEXT[langRef.current];
            triggerToast(curT.updateAvailToastTitle, curT.updateAvailToastBody(nextUpdate.version));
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

  const applyAppUpdate = () => {
    if (!updateInfo || updateStatus === 'updating') return;
    setUpdateStatus('updating');
    setUpdateProgress(0);

    if (updateTimerRef.current) clearInterval(updateTimerRef.current);
    let p = 0;
    updateTimerRef.current = window.setInterval(() => {
      p = Math.min(100, p + 8 + Math.random() * 14);
      setUpdateProgress(p);
      if (p >= 100) {
        if (updateTimerRef.current) clearInterval(updateTimerRef.current);
        updateTimerRef.current = null;

        if (updateInfo.commitSha) {
          try {
            localStorage.setItem('tanzeelati-commit-sha', updateInfo.commitSha);
          } catch {}
        }

        const isNativeAndroid =
          typeof (window as any).Capacitor !== 'undefined' &&
          (window as any).Capacitor.isNativePlatform?.();

        if (isNativeAndroid && updateInfo.apkUrl) {
          window.location.href = updateInfo.apkUrl;
        } else if (updateInfo.apkUrl && updateInfo.apkUrl.endsWith('.apk')) {
          const a = document.createElement('a');
          a.href = updateInfo.apkUrl;
          a.target = '_blank';
          a.rel = 'noopener noreferrer';
          document.body.appendChild(a);
          a.click();
          document.body.removeChild(a);
        }

        const curT = UI_TEXT[langRef.current];
        setUpdateStatus('latest');
        setUpdateInfo(null);
        setUpdateDialogOpen(false);
        triggerToast(curT.updateDoneToastTitle, curT.updateDoneToastBody(updateInfo.version));

        if (!isNativeAndroid) {
          setTimeout(() => {
            window.location.reload();
          }, 1200);
        }
      }
    }, 110);
  };

  useEffect(() => {
    checkForUpdates(false);
    return () => {
      if (updateTimerRef.current) clearInterval(updateTimerRef.current);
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
        if (!real) return;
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
                videoOptions: real.videoOptions,
                audioOptions: real.audioOptions,
                source,
              }
            : prev
        );
        setCaughtPreviewMode(real.previewUrl ? 'video' : real.embedUrl ? 'embed' : 'none');
        if (real.videoOptions.length > 0) {
          setCaughtQuality(real.videoOptions[0].key);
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

    // 2. Native Android ACTION_SEND Share Sheet (cold start + warm onNewIntent)
    let shareListenerHandle: { remove: () => Promise<void> } | null = null;
    if (Capacitor.isNativePlatform()) {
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
    }

    return () => {
      window.removeEventListener('focus', handleFocus);
      document.removeEventListener('visibilitychange', handleFocus);
      shareListenerHandle?.remove().catch(() => {});
    };
  }, []);

  // Load Google fonts reliably (single font on boot, or batched group on picker open)
  const loadedFontsRef = useRef<Record<string, boolean>>({});
  const loadedGroupsRef = useRef<Record<string, boolean>>({});

  const fontQuerySpec = (fontName: string) =>
    'family=' +
    encodeURIComponent(fontName).replace(/%20/g, '+') +
    (ONE.has(fontName) ? '' : ':wght@400;600;700');

  const loadFont = (fontName: string) => {
    if (!fontName || loadedFontsRef.current[fontName]) return;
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

  // Tab Switcher with Direction
  const switchTab = (nextTab: 'D' | 'W' | 'S' | 'H') => {
    if (nextTab === curTab) return;
    const tabOrder = ['D', 'S', 'W', 'H'];
    const isForward = tabOrder.indexOf(nextTab) > tabOrder.indexOf(curTab);
    const dir = lang === 'ar' ? (isForward ? 'in-l' : 'in-r') : isForward ? 'in-r' : 'in-l';
    setTabDirection(dir);
    setCurTab(nextTab);
    if (nextTab === 'H') setHSub(null);
    if (nextTab === 'W' && Capacitor.isNativePlatform() && waItems.length === 0 && !waLoading) {
      void loadWhatsAppStatusesNative();
    }
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  // Share App & Copy Developer Email (matches Injazati More tab cards)
  const handleShareApp = async () => {
    const shareUrl =
      typeof window !== 'undefined' && window.location.origin.startsWith('http')
        ? window.location.origin
        : `https://github.com/${GITHUB_REPO}`;
    const shareTitle = t.appName;
    const shareText = `${t.appName} — ${t.tagline}`;
    if (navigator.share) {
      try {
        await navigator.share({ title: shareTitle, text: shareText, url: shareUrl });
        triggerToast(t.shareSuccessToast, t.appName);
        return;
      } catch (err: any) {
        if (err?.name === 'AbortError') return;
      }
    }
    const copied = await writeClipboardSafely(shareUrl);
    if (copied) {
      triggerToast(t.shareSuccessToast, t.shareCopiedToast);
    } else {
      triggerToast(t.shareSuccessToast, shareUrl);
    }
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
    let ok = true;
    const hScroll = (start: Element | null) => {
      let cur = start as HTMLElement | null;
      while (cur && cur !== document.body) {
        const cs = window.getComputedStyle(cur);
        if ((cs.overflowX === 'auto' || cs.overflowX === 'scroll') && cur.scrollWidth > cur.clientWidth + 2) {
          return true;
        }
        cur = cur.parentElement;
      }
      return false;
    };
    const onStart = (e: TouchEvent) => {
      const targetEl = e.target as HTMLElement;
      ok =
        !(
          targetEl.closest &&
          targetEl.closest('input,textarea,select,.sheet-container,.sheet-backdrop,.dlg-backdrop,.upd-sheet')
        ) && !hScroll(targetEl);
      sx = e.touches[0].clientX;
      sy = e.touches[0].clientY;
    };
    const onEnd = (e: TouchEvent) => {
      if (sx === null) return;
      const dx = e.changedTouches[0].clientX - sx;
      const dy = e.changedTouches[0].clientY - sy;
      sx = null;
      if (!ok || Math.abs(dx) < 50 || Math.abs(dx) < Math.abs(dy) * 1.3) return;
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

  // Active quality options (server-resolved formats when fetched, else localized defaults)
  const activeQualityList = (): [string, string, string, string][] => {
    const serverList = mode === 'video' ? customVideoMeta?.videoOptions : customVideoMeta?.audioOptions;
    if (serverList && serverList.length > 0) {
      return serverList.map((o) => [
        o.key,
        lang === 'ar' ? o.labelAr : o.labelEn,
        lang === 'ar' ? o.descAr : o.descEn,
        o.sizeText,
      ]);
    }
    return OPTIONS[mode];
  };

  // Quality label & selected option lookup
  const getQualityTuple = (val: string): [string, string, string, string] => {
    const opts = activeQualityList();
    return opts.find((o) => o[0] === val) || opts[0];
  };

  const getQualityLabel = (val: string) => getQualityTuple(val)[1];

  // Mode Change
  const handleModeChange = (newMode: 'video' | 'audio') => {
    setMode(newMode);
    const serverList = newMode === 'video' ? customVideoMeta?.videoOptions : customVideoMeta?.audioOptions;
    if (serverList && serverList.length > 0) {
      setQv(serverList[0].key);
    } else {
      setQv(OPTIONS[newMode][0][0]);
    }
    setDdOpen(false);
  };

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

    setMainPreviewActive(false);
    setMainPreviewMode('video');
    setIsFetching(true);
    const info = await fetchServerInfo(cleanUrl);
    setIsFetching(false);

    if (!info) {
      triggerToast(t.warningTitle, t.fetchErrorBody, 'bell');
      return;
    }

    setUrl(info.url);
    setCustomVideoMeta({
      title: info.title,
      author: info.author,
      duration: info.duration,
      thumbnail: info.thumbnail,
      previewUrl: info.previewUrl,
      embedUrl: info.embedUrl,
      resolvedUrl: info.url,
      videoOptions: info.videoOptions,
      audioOptions: info.audioOptions,
    });
    setCustomFilenameStem('');
    setIsEditingFilename(false);
    setMainPreviewMode(info.previewUrl ? 'video' : info.embedUrl ? 'embed' : 'none');
    const list = mode === 'video' ? info.videoOptions : info.audioOptions;
    if (list && list.length > 0) {
      setQv(list[0].key);
    }
    setIsRevealed(true);
    triggerToast(t.fetchSuccessToast, t.fetchSuccessBody(info.title.slice(0, 32)));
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

  // Direct in-app Blob download (when direct CORS media URL is available without backend server)
  const startDirectClientDownload = async (
    targetUrl: string,
    isAudio: boolean,
    formatKey: string,
    customStem?: string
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
          videoOptions: resolved.videoOptions,
          audioOptions: resolved.audioOptions,
        };
        setCustomVideoMeta(meta);
      }
    }

    const effectiveTitle = (customStem || '').trim() || meta?.title || (isAudio ? 'audio' : 'video');
    const cleanExt = isAudio ? (formatKey === 'm4a' ? 'm4a' : formatKey === 'opus' ? 'opus' : 'mp3') : 'mp4';
    const safeTitle = sanitizeBaseFilename(effectiveTitle);
    const filename = `${safeTitle}.${cleanExt}`;

    const optionsList = isAudio ? meta?.audioOptions : meta?.videoOptions;
    const selectedOption = optionsList?.find((o) => o.key === formatKey) || optionsList?.[0];
    const directMediaUrl = selectedOption?.directUrl;

    if (!directMediaUrl) {
      activeJobIdRef.current = null;
      setIsDownloading(false);
      setDlPhase('idle');
      setProgress(0);
      setSpeedVal(null);
      setEtaSec(null);
      const curT = UI_TEXT[langRef.current];
      triggerToast(curT.warningTitle, curT.downloadErrorBody, 'bell');
      return;
    }

    try {
      const curLang = langRef.current;
      const optLabel =
        (curLang === 'ar' ? selectedOption?.labelAr : selectedOption?.labelEn) ||
        OPTIONS_I18N[curLang][isAudio ? 'audio' : 'video'].find((o) => o[0] === formatKey)?.[1] ||
        formatKey;
      setActiveDlMeta({
        title: effectiveTitle,
        thumbnail: meta?.thumbnail,
        platform: inferPlatformLabel(cleanTarget),
        qualityLabel: optLabel,
        sizeText: selectedOption?.sizeText && selectedOption.sizeText !== '—' ? selectedOption.sizeText : undefined,
        isAudio,
        filename,
      });
      setShowRes(false);
      setProgress(5);
      setSpeedVal(null);
      setEtaSec(null);
      setIsDownloading(true);
      setDlPhase(isAudio ? 'extracting' : 'downloading');

      const controller = new AbortController();
      const res = await fetch(directMediaUrl, { signal: controller.signal });
      if (!res.ok) throw new Error('STREAM_FETCH_FAILED');

      const upstreamCt = (res.headers.get('content-type') || '').toLowerCase();
      const total = Number(res.headers.get('content-length')) || 0;
      const reader = res.body?.getReader();
      let rawBlob: Blob;

      if (reader) {
        const chunks: Uint8Array[] = [];
        let received = 0;
        let lastTick = Date.now();
        let lastBytes = 0;

        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          if (value) {
            chunks.push(value);
            received += value.byteLength;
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
                setProgress((prev) => Math.min(dlCap - 3, prev + 3));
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

      let finalBlob = rawBlob;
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
          // Preserve genuine container extension if transcoding service is unavailable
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
      setIsDownloading(false);
      setProgress(100);
      setDlPhase('complete');
      setEtaSec(0);
      setActiveDlMeta((prev) => (prev ? { ...prev, filename: finalFilename } : prev));
      setShowRes(true);

      const curT = UI_TEXT[langRef.current];
      const newEntry: HistoryEntry = {
        id: uid(),
        n: finalFilename,
        a: isAudio,
        fresh: true,
        sourceUrl: cleanTarget,
        platform: inferPlatformLabel(cleanTarget),
        sizeText: selectedOption?.sizeText && selectedOption.sizeText !== '—' ? selectedOption.sizeText : undefined,
        thumb: meta?.thumbnail,
        createdAtMs: Date.now(),
      };
      recordNewHistoryEntry(newEntry);
      triggerToast(curT.completedToastTitle, curT.completedToastBody(finalFilename.slice(0, 28)));
    } catch {
      activeJobIdRef.current = null;
      setIsDownloading(false);
      setDlPhase('idle');
      setProgress(0);
      setSpeedVal(null);
      setEtaSec(null);
      const curT = UI_TEXT[langRef.current];
      triggerToast(curT.warningTitle, curT.downloadErrorBody, 'bell');
    }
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
      videoOptions?: ServerFormatOption[];
      audioOptions?: ServerFormatOption[];
    },
    customStem?: string
  ) => {
    if (timerRef.current) {
      clearInterval(timerRef.current);
      timerRef.current = null;
    }
    const cleanTarget = extractUrlFromText(targetUrl) || targetUrl.trim();
    const trimmedCustomStem = stripMediaExt(customStem || '');
    const initialMeta = overrideMeta || customVideoMeta;
    const initialOptList = isAudio ? initialMeta?.audioOptions : initialMeta?.videoOptions;
    const initialOpt = initialOptList?.find((o) => o.key === formatKey) || initialOptList?.[0];
    const curLangNow = langRef.current;
    const fallbackQualLabel =
      (curLangNow === 'ar' ? initialOpt?.labelAr : initialOpt?.labelEn) ||
      OPTIONS_I18N[curLangNow][isAudio ? 'audio' : 'video'].find((o) => o[0] === formatKey)?.[1] ||
      formatKey;
    const previewBaseTitle = trimmedCustomStem || initialMeta?.title || (isAudio ? UI_TEXT[curLangNow].audioTab : UI_TEXT[curLangNow].videoTab);
    setActiveDlMeta({
      title: previewBaseTitle,
      thumbnail: initialMeta?.thumbnail,
      platform: inferPlatformLabel(cleanTarget),
      qualityLabel: fallbackQualLabel,
      sizeText: initialOpt?.sizeText && initialOpt.sizeText !== '—' ? initialOpt.sizeText : undefined,
      isAudio,
      filename: trimmedCustomStem || initialMeta
        ? buildPredictedFilename(trimmedCustomStem || initialMeta?.title || 'tanzeelati-media', isAudio, formatKey, initialOpt?.directUrl)
        : undefined,
    });
    setShowRes(false);
    setProgress(2);
    setSpeedVal(null);
    setEtaSec(null);
    setIsDownloading(true);
    setDlPhase(isAudio ? 'extracting' : 'downloading');

    const isNativeAndroid = Capacitor.isNativePlatform();
    const curLangNowForExt = langRef.current;

    // Path A: Native Android On-Device Direct Download & Mux Engine (when direct stream URLs are resolved natively)
    if (isNativeAndroid) {
      let nativeCancelled = false;
      const nativeJobId = `apk_${Date.now().toString(36)}`;
      activeJobIdRef.current = nativeJobId;
      let progressListenerHandle: { remove: () => Promise<void> } | null = null;

      try {
        let meta = overrideMeta || customVideoMeta;
        const hasNativeDirectStream = Boolean(
          meta &&
            meta.resolvedUrl === cleanTarget &&
            (isAudio ? meta.audioOptions : meta.videoOptions)?.some((o) => o.directUrl)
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
                videoOptions: fresh.videoOptions,
                audioOptions: fresh.audioOptions,
              };
              setCustomVideoMeta(meta);
            }
          } catch {}
        }

        const optionsList = isAudio ? meta?.audioOptions : meta?.videoOptions;
        const chosen = optionsList?.find((o) => o.key === formatKey) || optionsList?.[0];

        if (chosen?.directUrl) {
          const safeTitle = sanitizeBaseFilename(
            trimmedCustomStem || meta?.title || (isAudio ? 'audio' : 'video')
          );
          const ext = isAudio
            ? formatKey === 'm4a'
              ? 'm4a'
              : formatKey === 'opus'
                ? 'opus'
                : 'mp3'
            : 'mp4';
          const mimeType = isAudio
            ? ext === 'm4a'
              ? 'audio/mp4'
              : ext === 'opus'
                ? 'audio/ogg'
                : 'audio/mpeg'
            : 'video/mp4';
          const filename = `${safeTitle}.${ext}`;

          progressListenerHandle = await TanzeelatiMedia.addListener('downloadProgress', (ev) => {
            if (ev.jobId !== nativeJobId) return;
            if (typeof ev.progress === 'number') setProgress(ev.progress);
            if (ev.speedMBs) setSpeedVal(ev.speedMBs);
            if (typeof ev.etaSec === 'number') setEtaSec(ev.etaSec);
            if (ev.phase === 'extracting') setDlPhase('extracting');
            else if (ev.phase === 'downloading') setDlPhase('downloading');
          });

          const res = await TanzeelatiMedia.downloadMedia({
            jobId: nativeJobId,
            url: cleanTarget,
            videoUrl: isAudio ? undefined : chosen.directUrl,
            audioUrl: isAudio ? chosen.directUrl : chosen.audioUrl,
            userAgent: chosen.userAgent,
            qualityKey: formatKey,
            filename,
            mimeType,
            transcodeUrl: isAudio ? apiUrl('/api/audio/transcode') : undefined,
            isAudio,
          });

          await progressListenerHandle?.remove().catch(() => {});
          activeJobIdRef.current = null;
          setIsDownloading(false);
          setProgress(100);
          setDlPhase('complete');
          setEtaSec(0);
          setShowRes(true);

          const entryName = res.filename || filename;
          setActiveDlMeta((prev) => (prev ? { ...prev, filename: entryName } : prev));
          const curT = UI_TEXT[langRef.current];
          const newEntry: HistoryEntry = {
            id: uid(),
            n: entryName,
            a: isAudio,
            fresh: true,
            sourceUrl: cleanTarget,
            platform: inferPlatformLabel(cleanTarget),
            sizeText: chosen.sizeText && chosen.sizeText !== '—' ? chosen.sizeText : undefined,
            thumb: meta?.thumbnail,
            createdAtMs: Date.now(),
          };
          recordNewHistoryEntry(newEntry);
          triggerToast(curT.completedToastTitle, curT.completedToastBody(entryName.slice(0, 28)));
          return;
        }
      } catch (err: any) {
        await progressListenerHandle?.remove().catch(() => {});
        if (err?.message === 'CANCELLED') {
          nativeCancelled = true;
          activeJobIdRef.current = null;
          setIsDownloading(false);
          setSpeedVal(null);
          setEtaSec(null);
          setDlPhase('cancelled');
          return;
        }
        // Non-cancelled on-device error (e.g. HTTP 403 or yt-dlp-only social link) -> seamlessly fall through to Path B server-backed engine!
      }
      if (nativeCancelled) return;
      await progressListenerHandle?.remove().catch(() => {});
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
          mode: isAudio ? 'audio' : 'video',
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
      activeJobIdRef.current = jobId;

      timerRef.current = window.setInterval(async () => {
        try {
          const stRes = await fetch(apiUrl(`/api/download/status/${jobId}`));
          if (!stRes.ok) return;
          const st = await stRes.json();

          setProgress(typeof st.progress === 'number' ? Math.min(isNativeAndroid ? 92 : 100, st.progress) : 0);
          setSpeedVal(st.speedMBs || null);
          setEtaSec(typeof st.etaSec === 'number' ? st.etaSec : null);

          if (st.phase === 'extracting') setDlPhase('extracting');
          else if (st.phase === 'downloading') setDlPhase('downloading');

          if (st.status === 'ready') {
            if (timerRef.current) {
              clearInterval(timerRef.current);
              timerRef.current = null;
            }

            const entryName = st.filename || filename || `${title}.mp4`;
            if (isNativeAndroid) {
              try {
                const fileEndpoint = apiUrl(`/api/download/file/${jobId}`);
                const mimeType = isAudio
                  ? entryName.endsWith('.m4a')
                    ? 'audio/mp4'
                    : entryName.endsWith('.opus')
                      ? 'audio/ogg'
                      : 'audio/mpeg'
                  : 'video/mp4';
                await TanzeelatiMedia.downloadMedia({
                  jobId,
                  url: fileEndpoint,
                  videoUrl: isAudio ? undefined : fileEndpoint,
                  audioUrl: isAudio ? fileEndpoint : undefined,
                  qualityKey: formatKey,
                  filename: entryName,
                  mimeType,
                  alreadyTranscoded: true,
                  isAudio,
                });
              } catch {
                triggerDeviceSave(jobId, entryName);
              }
            } else {
              triggerDeviceSave(jobId, entryName);
            }

            activeJobIdRef.current = null;
            setIsDownloading(false);
            setProgress(100);
            setDlPhase('complete');
            setEtaSec(0);
            setShowRes(true);

            const curT = UI_TEXT[langRef.current];
            const activeMetaObj = overrideMeta || customVideoMeta;
            const activeOptList = isAudio
              ? activeMetaObj?.audioOptions
              : activeMetaObj?.videoOptions;
            const matchedOpt = activeOptList?.find((o) => o.key === formatKey) || activeOptList?.[0];
            setActiveDlMeta((prev) =>
              prev
                ? {
                    ...prev,
                    title: activeMetaObj?.title || title || prev.title || (curLangNowForExt === 'ar' ? 'ملف وسائط' : 'Media File'),
                    filename: entryName,
                  }
                : prev
            );
            const newEntry: HistoryEntry = {
              id: uid(),
              n: entryName,
              a: isAudio,
              fresh: true,
              sourceUrl: cleanTarget,
              platform: inferPlatformLabel(cleanTarget),
              sizeText: matchedOpt?.sizeText && matchedOpt.sizeText !== '—' ? matchedOpt.sizeText : undefined,
              thumb: activeMetaObj?.thumbnail,
              createdAtMs: Date.now(),
            };
            recordNewHistoryEntry(newEntry);
            triggerToast(curT.completedToastTitle, curT.completedToastBody(entryName.slice(0, 28)));
          } else if (st.status === 'error' || st.status === 'cancelled') {
            if (timerRef.current) {
              clearInterval(timerRef.current);
              timerRef.current = null;
            }
            activeJobIdRef.current = null;
            setIsDownloading(false);
            setSpeedVal(null);
            setEtaSec(null);
            if (st.status === 'error') {
              startDirectClientDownload(cleanTarget, isAudio, formatKey, trimmedCustomStem);
            }
          }
        } catch {}
      }, 280);
    } catch {
      startDirectClientDownload(cleanTarget, isAudio, formatKey, trimmedCustomStem);
    }
  };

  const handleDownloadToggle = () => {
    if (isDownloading) {
      if (timerRef.current) {
        clearInterval(timerRef.current);
        timerRef.current = null;
      }
      if (activeJobIdRef.current) {
        const jid = activeJobIdRef.current;
        activeJobIdRef.current = null;
        if (Capacitor.isNativePlatform()) {
          TanzeelatiMedia.cancelDownload({ jobId: jid }).catch(() => {});
        } else {
          fetch(apiUrl(`/api/download/cancel/${jid}`), { method: 'POST' }).catch(() => {});
        }
      }
      setIsDownloading(false);
      setDlPhase('cancelled');
      setSpeedVal(null);
      setEtaSec(null);
      return;
    }

    const targetUrl = url.trim() || customVideoMeta?.resolvedUrl || '';
    if (!targetUrl) {
      triggerToast(t.warningTitle, t.pasteUrlFirst, 'bell');
      document.getElementById('url')?.focus();
      return;
    }
    setIsEditingFilename(false);
    startRealDownload(targetUrl, mode === 'audio', qv, undefined, customFilenameStem);
  };

  // Apply and start download directly from Share / Caught Video Sheet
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
      videoOptions: caughtVideo.videoOptions,
      audioOptions: caughtVideo.audioOptions,
    };
    const chosenRename = caughtFilenameStem;
    setUrl(caughtVideo.url);
    setCustomVideoMeta(nextMeta);
    setCustomFilenameStem(chosenRename);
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
    startRealDownload(caughtVideo.url, caughtMode === 'audio', caughtQuality, nextMeta, chosenRename);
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
      videoOptions: caughtVideo.videoOptions,
      audioOptions: caughtVideo.audioOptions,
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

  // Motivational Notifications Scheduler
  useEffect(() => {
    try {
      localStorage.setItem('mot-on', motOn ? '1' : '0');
      localStorage.setItem('mot-min', String(motMin));
    } catch {}
    if (!motOn) return;
    let i = 0;
    const id = window.setInterval(() => {
      const curT = UI_TEXT[langRef.current];
      const msg = curT.motMsgs[i++ % curT.motMsgs.length];
      triggerToast(curT.motReminderTitle, msg, 'bell');
      try {
        if (devNotifOn && typeof Notification !== 'undefined' && Notification.permission === 'granted') {
          new Notification(curT.appName, { body: msg });
        }
      } catch {}
    }, motMin * 60000);
    return () => window.clearInterval(id);
  }, [motOn, motMin, devNotifOn]);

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

  // Firebase Google Account handlers
  const handleGoogleAuth = async () => {
    if (isSigningInGoogle) return;
    setAuthError('');
    setAuthInfo('');
    setIsSigningInGoogle(true);
    try {
      await signInWithGoogle();
      triggerToast(t.accountToastTitle, t.googleLinked);
    } catch (err: any) {
      const code = typeof err?.code === 'string' ? err.code : '';
      if (code === 'auth/popup-closed-by-user' || code === 'auth/cancelled-popup-request') {
        setAuthError(t.googleAuthCancelled);
      } else if (code === 'auth/popup-blocked') {
        setAuthError(t.googleAuthBlocked);
      } else {
        setAuthError(t.googleAuthFailed);
      }
    } finally {
      setIsSigningInGoogle(false);
    }
  };

  const handleSyncNow = async () => {
    if (!firebaseUser || !firebaseUser.emailVerified || isSyncingCloud) return;
    setIsSyncingCloud(true);
    try {
      await syncUserProfile(firebaseUser);
      const pending = historyRef.current
        .filter((h) => !cloudIdsRef.current.has(sanitizeDownloadId(h.id)))
        .map((h) => toCloudDownload(h));
      if (pending.length > 0) {
        await uploadDownloadItems(firebaseUser.uid, pending, cloudIdsRef.current);
      }
      setLastSyncedAt(Date.now());
      triggerToast(t.syncToastTitle, t.syncToastBody);
    } catch {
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

  // Close dropdown on outside click
  useEffect(() => {
    const close = (e: MouseEvent) => {
      const target = e.target as HTMLElement;
      if (!target.closest('#dd')) setDdOpen(false);
    };
    document.addEventListener('click', close);
    return () => document.removeEventListener('click', close);
  }, []);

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
        <div id="pD" className={`${curTab === 'D' ? '' : 'hide'} ${tabDirection}`}>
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
                  onChange={(e) => setUrl(e.target.value)}
                  onKeyDown={(e) => e.key === 'Enter' && handleFetch()}
                />
                {url.trim().length > 0 ? (
                  <button
                    type="button"
                    className="url-clear"
                    aria-label={t.clearUrlLabel}
                    title={t.clearUrlLabel}
                    onClick={() => {
                      setUrl('');
                      setCustomVideoMeta(null);
                      setCustomFilenameStem('');
                      setIsEditingFilename(false);
                      setMainPreviewActive(false);
                      setMainPreviewMode('video');
                      setIsRevealed(false);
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
                    <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                      <rect x="9" y="9" width="13" height="13" rx="2" ry="2" />
                      <path d="M5 15H4a2 2 0 01-2-2V4a2 2 0 012-2h9a2 2 0 012 2v1" />
                    </svg>
                    <span>{t.pasteBtn}</span>
                  </button>
                )}
              </div>
              <button id="fetch" disabled={isFetching} onClick={handleFetch}>
                {isFetching ? t.fetching : t.fetch}
              </button>
            </div>
            <div className={`reveal ${isRevealed ? 'open' : ''}`} id="rv">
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
                        <svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                          {mainPreviewActive ? (
                            <path d="M6 6h12v12H6z" />
                          ) : (
                            <path d="M8 5v14l11-7z" />
                          )}
                        </svg>
                        <span>{mainPreviewActive ? t.hidePreviewBtn : t.previewVideoBtn}</span>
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
                              <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                                <path d="M8 5v14l11-7z" />
                              </svg>
                              <span>{t.previewVideoBtn}</span>
                            </span>
                          )}
                        </button>
                      </div>
                    );
                  })()}
                </div>
              </div>
            </div>

            <div className="dl-card-sep" />

            {/* Segmented control with animated sliding pill */}
            <div className="mt" id="mt" data-m={mode} role="tablist">
              <span className="pill"></span>
              <button
                className={mode === 'video' ? 'on' : ''}
                data-m="video"
                role="tab"
                onClick={() => handleModeChange('video')}
              >
                {t.videoTab}
              </button>
              <button
                className={mode === 'audio' ? 'on' : ''}
                data-m="audio"
                role="tab"
                onClick={() => handleModeChange('audio')}
              >
                {t.audioTab}
              </button>
            </div>

            <div className={`dd ${ddOpen ? 'open' : ''}`} id="dd">
              <button
                className="dd-btn"
                id="ddBtn"
                type="button"
                aria-haspopup="listbox"
                aria-expanded={ddOpen}
                aria-label={t.qualityLabel}
                onClick={() => setDdOpen(!ddOpen)}
              >
                <span className="dd-btn-val" id="ddVal">
                  <span>{getQualityLabel(qv)}</span>
                  {getQualityTuple(qv)[3] !== '—' && (
                    <span className="dd-size">{getQualityTuple(qv)[3]}</span>
                  )}
                </span>
                <svg
                  width="18"
                  height="18"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2.4"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                >
                  <path d="M6 9l6 6 6-6" />
                </svg>
              </button>
              <div className="dd-list">
                <ul id="ddList" role="listbox" aria-label={t.qualityLabel}>
                  {activeQualityList().map(([v, labelText, , sizeText]) => (
                    <li
                      key={v}
                      role="option"
                      tabIndex={0}
                      data-v={v}
                      aria-selected={v === qv}
                      onClick={() => {
                        setQv(v);
                        setDdOpen(false);
                      }}
                    >
                      <span className="dd-opt-main">
                        <span>{labelText}</span>
                        {sizeText && sizeText !== '—' && <span className="dd-size">{sizeText}</span>}
                      </span>
                      <svg
                        width="18"
                        height="18"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="3"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                      >
                        <path d="M5 12l5 5 9-10" />
                      </svg>
                    </li>
                  ))}
                </ul>
              </div>
            </div>

            {(url.trim().length > 0 || isRevealed || Boolean(customVideoMeta)) && (() => {
              const selectedTuple = getQualityTuple(qv);
              const rawOpts = mode === 'video' ? customVideoMeta?.videoOptions : customVideoMeta?.audioOptions;
              const matchedOpt = rawOpts?.find((o) => o.key === qv) || rawOpts?.[0];
              const predictedExt = getPredictedExt(mode === 'audio', qv, matchedOpt?.directUrl);
              const defaultStem = customVideoMeta?.title
                ? sanitizeBaseFilename(customVideoMeta.title)
                : mode === 'audio'
                  ? 'tanzeelati-audio'
                  : 'tanzeelati-video';
              const activeStem = stripMediaExt(customFilenameStem) || defaultStem;
              const predictedName = `${sanitizeBaseFilename(activeStem)}.${predictedExt}`;
              const realSize =
                customVideoMeta && selectedTuple[3] && selectedTuple[3] !== '—'
                  ? selectedTuple[3]
                  : customVideoMeta
                    ? '—'
                    : t.sizeAfterFetch;

              return (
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
                        aria-label={t.renameInputAria}
                        onClick={() => {
                          if (!isEditingFilename && !customFilenameStem) {
                            setCustomFilenameStem(defaultStem);
                          }
                          setIsEditingFilename((v) => !v);
                        }}
                      >
                        <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                          <path d="M12 20h9" />
                          <path d="M16.5 3.5a2.121 2.121 0 1 1 3 3L7 19l-4 1 1-4L16.5 3.5z" />
                        </svg>
                        <span>{isEditingFilename ? t.renameDoneBtn : t.renameBtn}</span>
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
                            onClick={() => setCustomFilenameStem('')}
                          >
                            {t.renameResetBtn}
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => setIsEditingFilename(false)}
                        >
                          {t.renameDoneBtn}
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
              );
            })()}
          </section>

          <button
            className={`go ${isDownloading ? 'ghost' : ''}`}
            id="go"
            onClick={handleDownloadToggle}
          >
            <svg
              width="20"
              height="20"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2.6"
              strokeLinecap="round"
              strokeLinejoin="round"
            >
              <path d="M12 4v11M7 11l5 5 5-5M5 20h14" />
            </svg>
            <span id="goT">{isDownloading ? t.cancel : t.download}</span>
          </button>

          {(isDownloading || dlPhase !== 'idle') && (
            <section className="card dl-live-card" aria-live="polite" style={{ animation: 'pop 0.3s cubic-bezier(0.2, 0.8, 0.2, 1)' }}>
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
                    <span id="state" style={{ fontSize: '13.5px', fontWeight: 700, color: 'var(--acc)' }}>
                      {stateText}
                    </span>
                    <b id="pct">{Math.floor(progress)}%</b>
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
                <div
                  className={`fill ${isDownloading ? 'run' : ''}`}
                  id="bar"
                  style={{ width: `${progress}%` }}
                ></div>
              </div>
              <div className="meta">
                <span id="speed">{speedText}</span>
                <span id="eta">{etaText}</span>
              </div>
              <div className={`result ${showRes ? 'show' : ''}`} id="res">
                <EmojiIcon name="check" size={18} />
                <span>{t.savedResult}</span>
              </div>
            </section>
          )}
        </div>

        {/* Tab: WhatsApp Statuses (#pW) */}
        <div id="pW" className={`${curTab === 'W' ? '' : 'hide'} ${tabDirection}`}>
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
                  className="wa-action-btn"
                  disabled={waLoading}
                  onClick={() => {
                    if (Capacitor.isNativePlatform()) void loadWhatsAppStatusesNative();
                    else void handlePickWebWhatsAppFolder();
                  }}
                >
                  <svg
                    className={waLoading ? 'upd-spin' : ''}
                    width="15"
                    height="15"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.4"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <path d="M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8" />
                    <path d="M3 3v5h5" />
                    <path d="M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16" />
                    <path d="M16 16h5v5" />
                  </svg>
                  <span>{t.waRefreshBtn}</span>
                </button>
                <button
                  type="button"
                  className="ghost wa-action-btn"
                  disabled={waLoading}
                  onClick={() => {
                    if (Capacitor.isNativePlatform()) void handleConnectWhatsAppNative('whatsapp');
                    else void handlePickWebWhatsAppFolder();
                  }}
                >
                  <span>{t.waChangeFolderBtn}</span>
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
                        onClick={handleBatchSaveClick}
                      >
                        <EmojiIcon name="download" size={16} />
                        <span>
                          {waBatchProgress
                            ? t.waSavingBatchProgress(waBatchProgress.done, waBatchProgress.total)
                            : waIncludeVideos
                              ? t.waSaveAllBtn(photoCount + videoCount)
                              : t.waSavePhotosOnlyBtn(photoCount)}
                        </span>
                      </button>
                    </div>

                    <div className="chips">
                      <button
                        type="button"
                        className={`chip ${waFilter === 'all' ? 'on' : ''}`}
                        onClick={() => setWaFilter('all')}
                      >
                        {t.waFilterAll}
                      </button>
                      <button
                        type="button"
                        className={`chip ${waFilter === 'photo' ? 'on' : ''}`}
                        onClick={() => setWaFilter('photo')}
                      >
                        {t.waFilterPhotos} ({photoCount})
                      </button>
                      {waIncludeVideos && (
                        <button
                          type="button"
                          className={`chip ${waFilter === 'video' ? 'on' : ''}`}
                          onClick={() => setWaFilter('video')}
                        >
                          {t.waFilterVideos} ({videoCount})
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
                              <img src={thumbSrc} alt={item.name} loading="lazy" />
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
                              onClick={() => void saveSingleWhatsAppStatus(item)}
                            >
                              {isSaved ? (
                                <>
                                  <EmojiIcon name="check" size={16} />
                                  <span>{t.waSavedBadge}</span>
                                </>
                              ) : (
                                <span>{isSaving ? '…' : t.waSaveBtn}</span>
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
                      onClick={() => {
                        setWaIncludeVideos(true);
                        setWaFilter('all');
                      }}
                    >
                      <EmojiIcon name="video" size={18} />
                      <span>{t.waShowVideosNowBtn} ({videoCount})</span>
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

        {/* Tab: History / Downloads (#pS) */}
        <div id="pS" className={`${curTab === 'S' ? '' : 'hide'} ${tabDirection}`}>
          {(isDownloading || (dlPhase !== 'idle' && dlPhase !== 'cancelled' && activeDlMeta)) && (
            <section className="card dl-live-card" aria-live="polite">
              <div className="top" style={{ marginBottom: '10px' }}>
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '15px', fontWeight: 700 }}>
                  <EmojiIcon name="download" size={18} />
                  <span>{t.downloadingNowTitle}</span>
                </span>
                <b style={{ fontSize: '16px', color: 'var(--acc)' }}>{Math.floor(progress)}%</b>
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
                      activeDlMeta?.sizeText,
                      speedVal ? `${speedVal} MB/s` : null,
                      etaSec !== null && etaSec > 0 ? `${etaSec} ${t.secUnit}` : null,
                    ]
                      .filter(Boolean)
                      .join(' · ') || stateText}
                  </div>
                  <div className="bar" style={{ margin: '7px 0 0', height: '8px' }}>
                    <div
                      className={`fill ${isDownloading ? 'run' : ''}`}
                      style={{ width: `${progress}%` }}
                    ></div>
                  </div>
                </div>
                {isDownloading ? (
                  <button
                    type="button"
                    className="ghost dl-live-cancel"
                    onClick={handleDownloadToggle}
                  >
                    {t.cancel}
                  </button>
                ) : (
                  <EmojiIcon name="check" size={20} />
                )}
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
                  style={{
                    fontSize: '12.5px',
                    padding: '6px 12px',
                    borderRadius: '10px',
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '6px',
                    color: 'var(--ok)',
                  }}
                >
                  <EmojiIcon name="cloud" size={16} />
                  <span>{isSyncingCloud ? t.syncing : t.syncedWithGoogle}</span>
                </button>
              ) : (
                <button
                  type="button"
                  className="ghost"
                  onClick={() => {
                    switchTab('H');
                    setHSub('link');
                  }}
                  style={{
                    fontSize: '12.5px',
                    padding: '6px 12px',
                    borderRadius: '10px',
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '6px',
                    color: 'var(--acc)',
                  }}
                >
                  <span style={{ fontWeight: 700, color: '#4285f4' }}>G</span>
                  <span>{t.syncHintSignIn}</span>
                </button>
              )}
            </div>
            {history.length ? (
              history.map((h, i) => (
                <div key={h.id} className={`q ${h.fresh && i === 0 ? 'new' : ''}`}>
                  <div className="n" style={{ flex: 1, minWidth: 0 }}>
                    <div className="hist-thumb" aria-hidden="true">
                      {h.thumb ? (
                        <img src={h.thumb} alt={h.n} referrerPolicy="no-referrer" />
                      ) : (
                        <EmojiIcon name={h.a ? 'music' : 'video'} size={20} />
                      )}
                    </div>
                    <div style={{ minWidth: 0, flex: 1 }}>
                      <div style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', fontWeight: 600 }}>
                        {renderFileName(lang === 'en' && h.enName ? h.enName : h.n)}
                      </div>
                      {(h.platform || h.sizeText) && (
                        <div className="sub" style={{ fontSize: '12px', marginTop: '2px', fontVariantNumeric: 'tabular-nums' }}>
                          {[h.platform, h.sizeText].filter(Boolean).join(' · ')}
                        </div>
                      )}
                    </div>
                  </div>
                  <span className="s" style={{ display: 'inline-flex', alignItems: 'center', gap: '5px' }}>
                    <EmojiIcon name="check" size={15} />
                    <span>{t.completedBadge}</span>
                  </span>
                </div>
              ))
            ) : (
              <div className="empty">{t.emptyHistory}</div>
            )}
          </section>
        </div>

        {/* Tab: Settings/More (#pH) */}
        <div id="pH" className={`${curTab === 'H' ? '' : 'hide'} ${tabDirection}`}>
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
                <>
                  <div className="card">
                    <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '12px' }}>
                      <b>{t.motivationalNotifications}</b>
                      <button
                        type="button"
                        className={`swt ${motOn ? 'on' : ''}`}
                        role="switch"
                        aria-checked={motOn}
                        onClick={() => setMotOn((v) => !v)}
                      >
                        <i></i>
                      </button>
                    </div>
                    <div className="sub" style={{ marginTop: '6px' }}>
                      {t.motivationalDesc}
                    </div>
                    {motOn && (
                      <>
                        <div className="sub" style={{ marginTop: '12px' }}>
                          {t.notifInterval}
                        </div>
                        <div className="chips" style={{ margin: '8px 0 0' }}>
                          {t.motIntervals.map(([m, label]) => (
                            <button
                              key={m}
                              type="button"
                              className={`chip ${motMin === m ? 'on' : ''}`}
                              onClick={() => setMotMin(m)}
                            >
                              {label}
                            </button>
                          ))}
                        </div>
                      </>
                    )}
                  </div>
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
                </>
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
                        <div className="sync">
                          <span className="sub">
                            {isSyncingCloud
                              ? t.syncing
                              : lastSyncedAt
                                ? `${t.synced} (${history.length})`
                                : t.synced}
                          </span>
                          <button
                            type="button"
                            className="chip"
                            style={{ flex: 'none' }}
                            onClick={handleSyncNow}
                            disabled={isSyncingCloud}
                          >
                            {isSyncingCloud ? t.syncing : t.syncNow}
                          </button>
                        </div>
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
                    {motOn ? <span style={{ color: 'var(--ok)' }}>{t.notifOnBadge}</span> : ''}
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
                    onClick={handleShareApp}
                  >
                    <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                      <circle cx="18" cy="5" r="3" />
                      <circle cx="6" cy="12" r="3" />
                      <circle cx="18" cy="19" r="3" />
                      <line x1="8.59" y1="13.51" x2="15.42" y2="17.49" />
                      <line x1="15.41" y1="6.51" x2="8.59" y2="10.49" />
                    </svg>
                    <span>{t.shareBtn}</span>
                  </button>
                </div>
              </div>

              {/* About Card */}
              <div className="card">
                <div style={{ display: 'flex', alignItems: 'center', gap: '12px', marginBottom: '8px' }}>
                  <img
                    src="/icon-192.png"
                    alt={t.appName}
                    width={44}
                    height={44}
                    style={{
                      borderRadius: '50%',
                      boxShadow: '0 2px 8px rgba(0,0,0,0.35)',
                    }}
                  />
                  <div>
                    <b style={{ fontSize: '16px', display: 'block' }}>{t.aboutTitle}</b>
                    <span className="sub" style={{ fontSize: '13px' }}>{t.appName}</span>
                  </div>
                </div>
                <div className="sub" style={{ marginTop: '6px' }}>
                  {t.aboutDesc}
                </div>
                <div className="about-foot">
                  <span className="sub" style={{ fontVariantNumeric: 'tabular-nums' }}>
                    {t.versionLabel(APP_VERSION)}
                  </span>
                  <button
                    type="button"
                    className="upd-btn"
                    onClick={() => checkForUpdates(true)}
                  >
                    <svg
                      className={updateStatus === 'checking' ? 'upd-spin' : ''}
                      width="15"
                      height="15"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="2.2"
                      strokeLinecap="round"
                      strokeLinejoin="round"
                    >
                      <path d="M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8" />
                      <path d="M3 3v5h5" />
                      <path d="M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16" />
                      <path d="M16 16h5v5" />
                    </svg>
                    <span>{t.checkUpdatesBtn}</span>
                    {updateStatus === 'available' && <span className="upd-btn-dot" aria-hidden="true"></span>}
                  </button>
                </div>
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
                <a className="fb-mail" href={`mailto:${t.feedbackEmail}`}>
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                    <rect x="2" y="4" width="20" height="16" rx="3" />
                    <path d="M22 7l-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7" />
                  </svg>
                  <span>{t.feedbackEmail}</span>
                </a>
                <div className="fb-copy-row">
                  <button
                    type="button"
                    className="ghost fb-copy-btn"
                    onClick={handleCopyDevEmail}
                  >
                    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                      <rect x="9" y="9" width="13" height="13" rx="2" ry="2" />
                      <path d="M5 15H4a2 2 0 01-2-2V4a2 2 0 012-2h9a2 2 0 012 2v1" />
                    </svg>
                    <span>{t.copyEmailBtn}</span>
                  </button>
                </div>
              </div>
            </>
          )}
        </div>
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
            {isDownloading && (
              <span
                style={{
                  position: 'absolute',
                  top: '7px',
                  insetInlineEnd: '10px',
                  width: '8px',
                  height: '8px',
                  borderRadius: '50%',
                  background: curTab === 'S' ? '#fff' : 'var(--ok)',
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
          {updateStatus === 'available' && <span className="tH-dot" aria-label={t.updateAvailableAria}></span>}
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

            <div className="flex items-start justify-between gap-3 mb-3">
              <div style={{ minWidth: 0 }}>
                <div className="sheet-meta-kicker">
                  {caughtVideo.platform} · {caughtVideo.duration}
                </div>
                <b id="caughtSheetTitle" style={{ fontSize: '18px', color: 'var(--text)', lineHeight: 1.3, display: 'block' }}>
                  {caughtVideo.source === 'share' ? t.sharedTitle : t.caughtTitle}
                </b>
              </div>
              <button
                type="button"
                className="ghost sheet-close"
                onClick={() => {
                  setCaughtPreviewActive(false);
                  setCaughtVideo(null);
                }}
              >
                {t.close}
              </button>
            </div>

            {/* Real playable video preview card so user can verify exact source video */}
            <div className="card" style={{ padding: '12px', marginBottom: '14px' }}>
              <div className="pv-head-row" style={{ marginBottom: '10px' }}>
                <div className="pv-head-meta">
                  <b style={{ fontSize: '14px' }}>{caughtVideo.title}</b>
                  <span style={{ fontSize: '12.5px' }}>
                    {isResolvingCaught ? t.resolvingQualities : caughtVideo.author}
                  </span>
                </div>
                {(caughtVideo.previewUrl || caughtVideo.embedUrl) && (
                  <button
                    type="button"
                    className="ghost pv-toggle-btn"
                    style={{ minHeight: '38px', padding: '6px 12px', fontSize: '12.5px' }}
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
                    <svg width="13" height="13" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                      {caughtPreviewActive ? (
                        <path d="M6 6h12v12H6z" />
                      ) : (
                        <path d="M8 5v14l11-7z" />
                      )}
                    </svg>
                    <span>{caughtPreviewActive ? t.hidePreviewBtn : t.previewVideoBtn}</span>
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
                          <svg width="15" height="15" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                            <path d="M8 5v14l11-7z" />
                          </svg>
                          <span>{t.previewVideoBtn}</span>
                        </span>
                      )}
                    </button>
                  </div>
                );
              })()}

              <div
                style={{
                  marginTop: '10px',
                  paddingTop: '8px',
                  borderTop: '1px solid var(--line)',
                  fontSize: '12px',
                  color: 'var(--mute)',
                  direction: 'ltr',
                  textAlign: 'left',
                  overflow: 'hidden',
                  textOverflow: 'ellipsis',
                  whiteSpace: 'nowrap',
                }}
              >
                <code>{caughtVideo.url}</code>
              </div>
            </div>

            {/* Selection: Video or Audio */}
            <div style={{ marginBottom: '14px' }}>
              <label className="t" style={{ fontSize: '14px', marginBottom: '8px' }}>
                {t.howToDownload}
              </label>
              <div className="mt" data-m={caughtMode} role="tablist" style={{ marginBottom: 0 }}>
                <span className="pill"></span>
                <button
                  className={caughtMode === 'video' ? 'on' : ''}
                  type="button"
                  role="tab"
                  aria-selected={caughtMode === 'video'}
                  onClick={() => {
                    setCaughtMode('video');
                    setCaughtQuality(
                      caughtVideo.videoOptions?.[0]?.key || OPTIONS.video[0][0]
                    );
                  }}
                >
                  {t.fullVideo}
                </button>
                <button
                  className={caughtMode === 'audio' ? 'on' : ''}
                  type="button"
                  role="tab"
                  aria-selected={caughtMode === 'audio'}
                  onClick={() => {
                    setCaughtMode('audio');
                    setCaughtQuality(
                      caughtVideo.audioOptions?.[0]?.key || OPTIONS.audio[0][0]
                    );
                  }}
                >
                  {t.audioExtractOnly}
                </button>
              </div>
            </div>

            {/* Selection: Quality Picker Grid */}
            <div>
              <label className="t" style={{ fontSize: '14px', marginBottom: '2px' }}>
                {t.whichQuality}
              </label>
              <div className="q-grid">
                {(caughtMode === 'video' && caughtVideo.videoOptions?.length
                  ? caughtVideo.videoOptions.map((o) => [
                      o.key,
                      lang === 'ar' ? o.labelAr : o.labelEn,
                      lang === 'ar' ? o.descAr : o.descEn,
                      o.sizeText,
                    ])
                  : caughtMode === 'audio' && caughtVideo.audioOptions?.length
                    ? caughtVideo.audioOptions.map((o) => [
                        o.key,
                        lang === 'ar' ? o.labelAr : o.labelEn,
                        lang === 'ar' ? o.descAr : o.descEn,
                        o.sizeText,
                      ])
                    : OPTIONS[caughtMode]
                ).map(([keyVal, label, desc, size]) => (
                  <button
                    type="button"
                    key={keyVal}
                    className={`q-opt ${caughtQuality === keyVal ? 'on' : ''}`}
                    aria-pressed={caughtQuality === keyVal}
                    onClick={() => setCaughtQuality(keyVal)}
                  >
                    <b>{label}</b>
                    <span>{desc}</span>
                    <span className="q-size">{size}</span>
                  </button>
                ))}
              </div>
            </div>

            {/* Output File Preview Summary inside Share Sheet */}
            {(() => {
              const rawList = caughtMode === 'video' ? caughtVideo.videoOptions : caughtVideo.audioOptions;
              const chosenServer = rawList?.find((o) => o.key === caughtQuality) || rawList?.[0];
              const fallbackTuple = OPTIONS[caughtMode].find((o) => o[0] === caughtQuality) || OPTIONS[caughtMode][0];
              const chosenLabel = chosenServer
                ? lang === 'ar'
                  ? chosenServer.labelAr
                  : chosenServer.labelEn
                : fallbackTuple[1];
              const chosenSize = chosenServer ? chosenServer.sizeText : isResolvingCaught ? '…' : '—';
              const predictedExt = getPredictedExt(caughtMode === 'audio', caughtQuality, chosenServer?.directUrl);
              const defaultStem = sanitizeBaseFilename(caughtVideo.title);
              const activeStem = stripMediaExt(caughtFilenameStem) || defaultStem;
              const predictedName = `${sanitizeBaseFilename(activeStem)}.${predictedExt}`;

              return (
                <div className="file-summary" aria-label={t.outputPreviewTitle}>
                  <div className="file-summary-title">
                    <EmojiIcon name={caughtMode === 'audio' ? 'music' : 'video'} size={16} />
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
                        aria-label={t.renameInputAria}
                        onClick={() => {
                          if (!isEditingCaughtFilename && !caughtFilenameStem) {
                            setCaughtFilenameStem(defaultStem);
                          }
                          setIsEditingCaughtFilename((v) => !v);
                        }}
                      >
                        <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
                          <path d="M12 20h9" />
                          <path d="M16.5 3.5a2.121 2.121 0 1 1 3 3L7 19l-4 1 1-4L16.5 3.5z" />
                        </svg>
                        <span>{isEditingCaughtFilename ? t.renameDoneBtn : t.renameBtn}</span>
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
                            onClick={() => setCaughtFilenameStem('')}
                          >
                            {t.renameResetBtn}
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => setIsEditingCaughtFilename(false)}
                        >
                          {t.renameDoneBtn}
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
              );
            })()}

            {/* Action Buttons */}
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px', marginTop: '14px' }}>
              <button
                type="button"
                className="go"
                style={{ margin: 0, padding: '14px', minHeight: '48px' }}
                onClick={handleDownloadFromCaught}
              >
                <svg
                  width="18"
                  height="18"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2.6"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                >
                  <path d="M12 4v11M7 11l5 5 5-5M5 20h14" />
                </svg>
                <span>{t.downloadNowQuality}</span>
              </button>

              <button
                type="button"
                className="ghost"
                style={{ width: '100%', padding: '11px', minHeight: '44px' }}
                onClick={handleOpenCaughtInApp}
              >
                {t.openInDownloadTab}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* --- App Update Bottom Sheet (bilingual ar/en + exact match to إنجازاتي) --- */}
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
                <div className="upd-glow" aria-hidden="true">
                  <svg
                    className="upd-spin"
                    width="26"
                    height="26"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <path d="M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8" />
                    <path d="M3 3v5h5" />
                    <path d="M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16" />
                    <path d="M16 16h5v5" />
                  </svg>
                </div>
                <div className="upd-pill">{t.updateCheckingPill}</div>
                <h3>{t.updateCheckingTitle}</h3>
                <p style={{ marginBottom: 0 }}>{t.updateCheckingDesc}</p>
              </>
            )}

            {updateStatus === 'latest' && (
              <>
                <div className="upd-glow ok" aria-hidden="true">
                  <svg
                    width="26"
                    height="26"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.8"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <path d="M5 12l5 5 9-10" />
                  </svg>
                </div>
                <div className="upd-pill ok">
                  <EmojiIcon name="sparkles" size={14} />
                  <span>{t.updateLatestPill}</span>
                </div>
                <h3 style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '8px' }}>
                  <span>{t.updateLatestTitle}</span>
                  <EmojiIcon name="sparkles" size={20} />
                </h3>
                <p>
                  {t.updateLatestDescBefore}
                  <span style={{ color: 'var(--acc)', fontWeight: 700 }}>{APP_VERSION}</span>
                  {t.updateLatestDescAfter}
                </p>
                <div className="upd-sheet-actions">
                  <button
                    type="button"
                    className="go"
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.updateLatestBtn}
                  </button>
                </div>
              </>
            )}

            {updateStatus === 'available' && updateInfo && (
              <>
                <div className="upd-glow" aria-hidden="true">
                  <svg
                    width="26"
                    height="26"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.5"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <path d="M12 4v11M7 11l5 5 5-5M5 20h14" />
                  </svg>
                </div>
                <div className="upd-pill">
                  <EmojiIcon name="sparkles" size={14} />
                  <span>{t.updateAvailPill}</span>
                </div>
                <h3 style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '8px' }}>
                  <span>{t.updateAvailTitle}</span>
                  <EmojiIcon name="sparkles" size={20} />
                </h3>
                <p style={{ marginBottom: '14px' }}>
                  {t.updateAvailVersionPrefix}
                  <span style={{ color: 'var(--acc)', fontWeight: 700 }}>{updateInfo.version}</span>
                  ) — {activeUpdateTitle}
                </p>

                <div className="dlg-features">
                  <div className="dlg-features-h">{t.updateFeaturesHeading}</div>
                  <ul>
                    {activeUpdateFeatures.map((feat, idx) => (
                      <li key={idx}>
                        <svg
                          width="16"
                          height="16"
                          viewBox="0 0 24 24"
                          fill="none"
                          stroke="currentColor"
                          strokeWidth="2.8"
                          strokeLinecap="round"
                          strokeLinejoin="round"
                        >
                          <path d="M5 12l5 5 9-10" />
                        </svg>
                        <span>{feat}</span>
                      </li>
                    ))}
                  </ul>
                </div>

                <div className="upd-sheet-actions">
                  <button type="button" className="go" onClick={applyAppUpdate}>
                    {t.updateNowBtn}
                  </button>
                  <button
                    type="button"
                    className="ghost"
                    style={{ width: '100%', padding: '11px' }}
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.laterBtn}
                  </button>
                </div>
              </>
            )}

            {updateStatus === 'updating' && (
              <>
                <div className="upd-glow" aria-hidden="true">
                  <svg
                    className="upd-spin"
                    width="26"
                    height="26"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <path d="M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8" />
                    <path d="M3 3v5h5" />
                    <path d="M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16" />
                    <path d="M16 16h5v5" />
                  </svg>
                </div>
                <div className="upd-pill">{t.updateUpdatingPill(Math.floor(updateProgress))}</div>
                <h3>{t.updateUpdatingTitle}</h3>
                <div className="bar" style={{ height: '12px', margin: '6px 0 14px' }}>
                  <div className="fill run" style={{ width: `${updateProgress}%` }}></div>
                </div>
                <p style={{ marginBottom: 0 }}>{t.updateUpdatingDesc}</p>
              </>
            )}

            {updateStatus === 'error' && (
              <>
                <div className="upd-glow err" aria-hidden="true">
                  <svg
                    width="26"
                    height="26"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.4"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <circle cx="12" cy="12" r="10" />
                    <line x1="12" y1="8" x2="12" y2="12" />
                    <line x1="12" y1="16" x2="12.01" y2="16" />
                  </svg>
                </div>
                <div className="upd-pill err">{t.updateErrorPill}</div>
                <h3>{t.updateErrorTitle}</h3>
                <p>{t.updateErrorDesc}</p>
                <div className="upd-sheet-actions">
                  <button type="button" className="go" onClick={() => checkForUpdates(true)}>
                    {t.retryBtn}
                  </button>
                  <button
                    type="button"
                    className="ghost"
                    style={{ width: '100%', padding: '11px' }}
                    onClick={() => setUpdateDialogOpen(false)}
                  >
                    {t.close}
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {/* --- Replayable Intro Tour Dialog --- */}
      {tourStep >= 0 && (
        <div className="dlg-backdrop" onClick={() => setTourStep(-1)} role="dialog" aria-modal="true">
          <div className="dlg-card" onClick={(e) => e.stopPropagation()} dir={lang === 'ar' ? 'rtl' : 'ltr'}>
            <h3 className="dlg-title">{t.tourSteps[tourStep][0]}</h3>
            <span className="dlg-ver">
              {tourStep + 1} / {t.tourSteps.length}
            </span>
            <p className="dlg-desc">{t.tourSteps[tourStep][1]}</p>
            <div className="dlg-actions">
              <button
                type="button"
                onClick={() => (tourStep >= t.tourSteps.length - 1 ? setTourStep(-1) : setTourStep(tourStep + 1))}
              >
                {tourStep >= t.tourSteps.length - 1 ? t.tourStart : t.tourNext}
              </button>
              {tourStep < t.tourSteps.length - 1 && (
                <button type="button" className="ghost" onClick={() => setTourStep(-1)}>
                  {t.tourSkip}
                </button>
              )}
            </div>
          </div>
        </div>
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
            <div className="flex items-center justify-between gap-3 mb-3">
              <div style={{ minWidth: 0 }}>
                <div className="sheet-meta-kicker">
                  {waPreviewItem.sourceApp || 'WhatsApp'} · {waPreviewItem.sizeText}
                </div>
                <b style={{ fontSize: '17px', display: 'block' }}>{t.waPreviewTitle}</b>
              </div>
              <button
                type="button"
                className="ghost sheet-close"
                onClick={() => setWaPreviewItem(null)}
              >
                {t.close}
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
              onClick={async () => {
                const target = waPreviewItem;
                setWaPreviewItem(null);
                const ok = await saveSingleWhatsAppStatus(target, target.isVideo && waIncludeVideos);
                if (ok) {
                  triggerToast(t.completedToastTitle, t.waSavedSingleToast(target.name.slice(0, 26)));
                }
              }}
            >
              <EmojiIcon name="download" size={18} />
              <span>{t.waSaveBtn}</span>
            </button>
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
              <div style={{ display: 'flex', justifyContent: 'center', marginBottom: '10px' }}>
                <EmojiIcon name="whatsapp" size={42} />
              </div>
              <h3 className="dlg-title">{t.waBatchDialogTitle}</h3>
              <p className="dlg-desc">{t.waBatchDialogDesc(pCount, vCount)}</p>
              <div className="dlg-actions">
                <button
                  type="button"
                  onClick={() => {
                    setWaIncludeVideos(true);
                    void executeBatchSaveWhatsApp(true);
                  }}
                >
                  {t.waBatchWithVideos(pCount + vCount)}
                </button>
                {pCount > 0 && (
                  <button
                    type="button"
                    className="ghost"
                    onClick={() => {
                      setWaIncludeVideos(false);
                      void executeBatchSaveWhatsApp(false);
                    }}
                  >
                    {t.waBatchPhotosOnly(pCount)}
                  </button>
                )}
                <button type="button" className="ghost" onClick={() => setWaBatchDialogOpen(false)}>
                  {t.cancel}
                </button>
              </div>
            </div>
          </div>
        );
      })()}

      {/* --- Single Video Prompt When Video Download Toggle is Off --- */}
      {waVideoPromptItem && (
        <div className="dlg-backdrop" onClick={() => setWaVideoPromptItem(null)} role="dialog" aria-modal="true">
          <div className="dlg-card" onClick={(e) => e.stopPropagation()} dir={lang === 'ar' ? 'rtl' : 'ltr'}>
            <div style={{ display: 'flex', justifyContent: 'center', marginBottom: '10px' }}>
              <EmojiIcon name="video" size={42} />
            </div>
            <h3 className="dlg-title">{t.waVideoChoiceTitle}</h3>
            <p className="dlg-desc">{t.waVideoChoiceDesc}</p>
            <div className="dlg-actions">
              <button
                type="button"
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
                {t.waEnableAndSaveVideo}
              </button>
              <button type="button" className="ghost" onClick={() => setWaVideoPromptItem(null)}>
                {t.cancel}
              </button>
            </div>
          </div>
        </div>
      )}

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
    </div>
  );
}
