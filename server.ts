import express from 'express';
import path from 'node:path';
import fs from 'node:fs';
import { promises as fsp } from 'node:fs';
import { spawn, type ChildProcess } from 'node:child_process';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import { fileURLToPath } from 'node:url';
import dotenv from 'dotenv';

dotenv.config();

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

function resolvePort(): number {
  const argv = process.argv.slice(2);
  for (let i = 0; i < argv.length; i++) {
    if (argv[i] === '--port' && argv[i + 1]) {
      const p = Number(argv[i + 1]);
      if (Number.isFinite(p) && p > 0) return p;
    } else if (argv[i].startsWith('--port=')) {
      const p = Number(argv[i].slice('--port='.length));
      if (Number.isFinite(p) && p > 0) return p;
    }
  }
  const envPort = Number(process.env.PORT);
  if (Number.isFinite(envPort) && envPort > 0 && envPort !== 8080) return envPort;
  return Number(process.env.DEFAULT_APP_PORT) || 3000;
}

const PORT = resolvePort();
const TMP_DIR = '/tmp/tanzeelati-dl';
const YTDLP_PATH = '/tmp/yt-dlp';
const YTDLP_RELEASE_URL =
  'https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp_linux';

fs.mkdirSync(TMP_DIR, { recursive: true });

interface FormatOption {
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
  audioUserAgent?: string;
  isImage?: boolean;
}

interface MediaCarouselItem {
  index: number;
  type: 'image' | 'video';
  directUrl: string;
  thumbnail: string;
  userAgent?: string;
  sizeText: string;
  sizeBytes?: number;
}

interface MediaInfoResult {
  url: string;
  title: string;
  author: string;
  duration: string;
  durationSec: number;
  thumbnail: string;
  platformAr: string;
  platformEn: string;
  engine: 'yt-dlp' | 'piped' | 'tikwm' | 'fxtwitter' | 'direct' | 'innertube' | 'direct-image' | 'youtube-post';
  isPhotoPost?: boolean;
  videoOptions: FormatOption[];
  audioOptions: FormatOption[];
  imageOptions?: FormatOption[];
  mediaItems?: MediaCarouselItem[];
  fallbackStreamUrl?: string;
  fallbackAudioUrl?: string;
  previewUrl?: string;
  embedUrl?: string;
  userAgent?: string;
}

interface PreviewEntry {
  url: string;
  userAgent?: string;
  fallbackMime?: string;
  createdAt: number;
}

const previewStreams = new Map<string, PreviewEntry>();

function registerPreviewStream(url?: string, userAgent?: string, fallbackMime?: string): string | undefined {
  if (!url) return undefined;
  const id = `pv_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`;
  previewStreams.set(id, { url, userAgent, fallbackMime, createdAt: Date.now() });
  return `/api/preview/${id}`;
}

interface DownloadJob {
  id: string;
  status: 'starting' | 'downloading' | 'extracting' | 'paused' | 'ready' | 'error' | 'cancelled';
  phase: 'downloading' | 'extracting' | 'paused' | 'complete' | 'cancelled' | 'error';
  progress: number;
  speedMBs: string | null;
  etaSec: number | null;
  downloadedBytes?: number;
  totalBytes?: number;
  filePath?: string;
  filename: string;
  mimeType: string;
  fileSize?: number;
  error?: string;
  createdAt: number;
  abortController?: AbortController;
  childProcess?: ChildProcess;
  savedInfo?: MediaInfoResult;
  savedMode?: 'video' | 'audio' | 'image';
  savedQualityKey?: string;
  completedParts?: Set<string>;
}

const jobs = new Map<string, DownloadJob>();

interface CachedMediaEntry {
  info: MediaInfoResult;
  cachedAt: number;
}
const resolvedInfoCache = new Map<string, CachedMediaEntry>();

function getCachedMediaInfo(key: string): MediaInfoResult | null {
  const entry = resolvedInfoCache.get(key);
  if (!entry) return null;
  if (Date.now() - entry.cachedAt > 8 * 60 * 1000) {
    resolvedInfoCache.delete(key);
    return null;
  }
  return entry.info;
}

// Periodic cleanup of expired jobs, preview tokens & temp files (> 20 mins)
setInterval(() => {
  const now = Date.now();
  for (const [id, job] of jobs.entries()) {
    if (now - job.createdAt > 20 * 60 * 1000) {
      if (job.filePath && fs.existsSync(job.filePath)) {
        fsp.unlink(job.filePath).catch(() => {});
      }
      jobs.delete(id);
    }
  }
  for (const [pid, pv] of previewStreams.entries()) {
    if (now - pv.createdAt > 20 * 60 * 1000) {
      previewStreams.delete(pid);
    }
  }
}, 5 * 60 * 1000);

let ytDlpInitPromise: Promise<string | null> | null = null;

async function ensureYtDlp(): Promise<string | null> {
  if (ytDlpInitPromise) return ytDlpInitPromise;

  ytDlpInitPromise = (async () => {
    try {
      if (fs.existsSync(YTDLP_PATH)) {
        await fsp.chmod(YTDLP_PATH, 0o755);
        return YTDLP_PATH;
      }
      const res = await fetch(YTDLP_RELEASE_URL, {
        headers: { 'User-Agent': 'Tanzeelati-Downloader/1.1' },
        signal: AbortSignal.timeout(45000),
      });
      if (!res.ok || !res.body) return null;
      const tmpPart = `${YTDLP_PATH}.part`;
      await pipeline(Readable.fromWeb(res.body as any), fs.createWriteStream(tmpPart));
      await fsp.chmod(tmpPart, 0o755);
      await fsp.rename(tmpPart, YTDLP_PATH);
      return YTDLP_PATH;
    } catch {
      ytDlpInitPromise = null;
      return null;
    }
  })();

  return ytDlpInitPromise;
}

function formatDuration(seconds?: number | null): string {
  if (!seconds || !Number.isFinite(seconds) || seconds <= 0) return '0:00';
  const s = Math.floor(seconds);
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  if (h > 0) {
    return `${h}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
  }
  return `${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
}

function formatBytes(bytes?: number | null, exact = false): string {
  if (!bytes || !Number.isFinite(bytes) || bytes <= 0) return '—';
  const prefix = exact ? '' : '~';
  const mb = bytes / (1024 * 1024);
  if (mb >= 1) return `${prefix}${mb.toFixed(mb >= 100 ? 0 : 1)} MB`;
  const kb = bytes / 1024;
  return `${prefix}${Math.max(1, Math.round(kb))} KB`;
}

function isProtectedSocialCdn(streamUrl?: string): boolean {
  if (!streamUrl) return false;
  const lower = streamUrl.toLowerCase();
  return (
    lower.includes('fbcdn.net') ||
    lower.includes('cdninstagram.com') ||
    lower.includes('scontent-') ||
    lower.includes('fna.fbcdn.net')
  );
}

function buildImageOption(
  index: number,
  total: number,
  directUrl: string,
  userAgent?: string,
  bytes?: number
): FormatOption {
  return {
    key: `img-${index + 1}`,
    labelAr: total > 1 ? `صورة ${index + 1} (جودة أصلية)` : 'الصورة الأصلية (جودة كاملة)',
    labelEn: total > 1 ? `Photo ${index + 1} (Original)` : 'Original Photo (Full Quality)',
    descAr: 'صورة · حفظ مباشر بدقة كاملة',
    descEn: 'Image · Full Resolution',
    sizeText: bytes && bytes > 0 ? formatBytes(bytes, true) : '—',
    sizeBytes: bytes && bytes > 0 ? bytes : undefined,
    directUrl,
    userAgent,
    isImage: true,
  };
}

function buildMediaItem(
  index: number,
  type: 'image' | 'video',
  directUrl: string,
  thumbnail: string,
  userAgent?: string,
  bytes?: number
): MediaCarouselItem {
  return {
    index,
    type,
    directUrl,
    thumbnail: thumbnail || directUrl,
    userAgent,
    sizeText: bytes && bytes > 0 ? formatBytes(bytes, true) : '—',
    sizeBytes: bytes && bytes > 0 ? bytes : undefined,
  };
}

async function sniffImageFile(filePath: string): Promise<{ ext: string; mime: string } | null> {
  try {
    const fh = await fsp.open(filePath, 'r');
    try {
      const buf = Buffer.alloc(12);
      const { bytesRead } = await fh.read(buf, 0, 12, 0);
      if (bytesRead < 4) return null;
      if (buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) {
        return { ext: 'jpg', mime: 'image/jpeg' };
      }
      if (buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47) {
        return { ext: 'png', mime: 'image/png' };
      }
      if (buf.subarray(0, 4).toString('ascii') === 'GIF8') {
        return { ext: 'gif', mime: 'image/gif' };
      }
      if (
        bytesRead >= 12 &&
        buf.subarray(0, 4).toString('ascii') === 'RIFF' &&
        buf.subarray(8, 12).toString('ascii') === 'WEBP'
      ) {
        return { ext: 'webp', mime: 'image/webp' };
      }
      return null;
    } finally {
      await fh.close();
    }
  } catch {
    return null;
  }
}

function inferCdnReferer(streamUrl?: string): string | undefined {
  if (!streamUrl) return undefined;
  const lower = streamUrl.toLowerCase();
  if (lower.includes('fbcdn.net') || lower.includes('facebook.com')) return 'https://www.facebook.com/';
  if (lower.includes('cdninstagram.com') || lower.includes('instagram.com')) return 'https://www.instagram.com/';
  if (lower.includes('tiktok') || lower.includes('muscdn') || lower.includes('byteoversea')) return 'https://www.tiktok.com/';
  if (lower.includes('twimg.com') || lower.includes('twitter.com') || lower.includes('x.com')) return 'https://x.com/';
  if (lower.includes('pinimg.com') || lower.includes('pinterest.')) return 'https://www.pinterest.com/';
  if (lower.includes('vimeo.com') || lower.includes('vimeocdn.com')) return 'https://vimeo.com/';
  if (lower.includes('redd.it') || lower.includes('reddit.com')) return 'https://www.reddit.com/';
  return undefined;
}

async function probeContentLength(streamUrl?: string, customUa?: string): Promise<number | undefined> {
  if (!streamUrl) return undefined;
  const ua =
    customUa ||
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36';
  const referer = inferCdnReferer(streamUrl);
  const baseHeaders: Record<string, string> = { 'User-Agent': ua };
  if (referer) baseHeaders.Referer = referer;
  try {
    const head = await fetch(streamUrl, {
      method: 'HEAD',
      headers: baseHeaders,
      signal: AbortSignal.timeout(3000),
    });
    if (head.ok) {
      const cl = Number(head.headers.get('content-length')) || 0;
      if (cl > 0) return cl;
    }
    const rng = await fetch(streamUrl, {
      headers: { ...baseHeaders, Range: 'bytes=0-0' },
      signal: AbortSignal.timeout(3000),
    });
    if (rng.ok || rng.status === 206) {
      const cr = rng.headers.get('content-range') || '';
      const totalMatch = cr.match(/\/(\d+)$/);
      if (totalMatch) {
        const total = Number(totalMatch[1]);
        if (total > 0) return total;
      }
      const cl = Number(rng.headers.get('content-length')) || 0;
      if (cl > 1) return cl;
    }
  } catch {}
  return undefined;
}

function normalizeUrl(raw: string): string {
  const trimmed = raw.trim();
  if (!trimmed) return '';
  let extracted = '';
  const match = trimmed.match(/(https?:\/\/[^\s<>"'{}|\\^`]+[^\s<>"'{}|\\^`.,;:!?)\]])/i);
  if (match) {
    extracted = match[1];
  } else if (/^https?:\/\//i.test(trimmed)) {
    extracted = trimmed;
  } else {
    extracted = `https://${trimmed}`;
  }
  // Unwrap l.facebook.com / lm.facebook.com / l.threads.* external link shims
  try {
    const u = new URL(extracted);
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
  return extracted;
}

function sanitizeFilename(title: string, ext: string): string {
  const cleaned = title
    .replace(/[<>:"/\\|?*\x00-\x1f]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 80);
  const base = cleaned || 'tanzeelati-media';
  return `${base}.${ext}`;
}

function isYouTubePostUrl(rawUrl: string): boolean {
  try {
    const u = new URL(rawUrl);
    const host = u.hostname.replace(/^www\.|^m\./i, '').toLowerCase();
    if (!host.endsWith('youtube.com')) return false;
    const p = u.pathname.toLowerCase();
    return (
      p.startsWith('/post/') ||
      p.includes('/community') ||
      /\/posts(?:\/|$)/.test(p) ||
      u.searchParams.has('lb')
    );
  } catch {
    return false;
  }
}

function extractYouTubeId(rawUrl: string): string | null {
  try {
    const u = new URL(rawUrl);
    const host = u.hostname.replace(/^www\./i, '').toLowerCase();
    if (host === 'youtu.be') {
      const id = u.pathname.split('/').filter(Boolean)[0];
      return id && id.length >= 6 ? id : null;
    }
    if (host.endsWith('youtube.com') || host === 'youtube-nocookie.com') {
      const v = u.searchParams.get('v');
      if (v) return v;
      const parts = u.pathname.split('/').filter(Boolean);
      if (['shorts', 'embed', 'live', 'v'].includes(parts[0]) && parts[1]) {
        return parts[1];
      }
    }
  } catch {}
  return null;
}

function defaultAudioOptions(durationSec = 0, exactM4aBytes?: number): FormatOption[] {
  const hasDur = Number.isFinite(durationSec) && durationSec > 0;
  const est = (kbps: number) =>
    hasDur ? formatBytes((kbps * 1000 * durationSec) / 8, false) : '—';
  const estBytes = (kbps: number) =>
    hasDur ? Math.round((kbps * 1000 * durationSec) / 8) : undefined;
  return [
    {
      key: 'mp3-320',
      labelAr: 'MP3 – جودة عالية (320 kbps)',
      labelEn: 'MP3 – High Quality (320 kbps)',
      descAr: 'MP3 · أنقى صوت',
      descEn: 'MP3 · Purest Audio',
      sizeText: est(320),
      sizeBytes: estBytes(320),
    },
    {
      key: 'mp3-192',
      labelAr: 'MP3 – جودة متوسطة (192 kbps)',
      labelEn: 'MP3 – Medium Quality (192 kbps)',
      descAr: 'MP3 · جودة معيارية',
      descEn: 'MP3 · Standard Quality',
      sizeText: est(192),
      sizeBytes: estBytes(192),
    },
    {
      key: 'm4a',
      labelAr: 'M4A – صوت AAC أصلي',
      labelEn: 'M4A – Original AAC Audio',
      descAr: 'M4A / AAC',
      descEn: 'M4A / AAC',
      sizeText:
        exactM4aBytes && exactM4aBytes > 0
          ? formatBytes(exactM4aBytes, true)
          : est(128),
      sizeBytes: exactM4aBytes && exactM4aBytes > 0 ? exactM4aBytes : estBytes(128),
    },
    {
      key: 'opus',
      labelAr: 'Opus – أصغر حجم',
      labelEn: 'Opus – Smallest Size',
      descAr: 'Opus · فائق الخفة',
      descEn: 'Opus · Ultra Light',
      sizeText: est(128),
      sizeBytes: estBytes(128),
    },
  ];
}

function hasArabicText(s?: string | null): boolean {
  return Boolean(s && /[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]/.test(s));
}

function normalizeXtagsLower(s?: string | null): string {
  if (!s) return '';
  return String(s)
    .toLowerCase()
    .replace(/%25/g, '%')
    .replace(/%3d/g, '=')
    .replace(/%3a/g, ':')
    .replace(/%26/g, '&')
    .replace(/%2b/g, '+')
    .replace(/%2d/g, '-');
}

function scoreYouTubeAudioTrack(f: any, streamUrl: string, preferArabic: boolean): number {
  if (!f) return 0;
  const br = Number(f.bitrate || f.abr || 0) || 0;
  const safeBr = Math.max(0, Math.min(br, 999_999));

  let hasTrackMeta = false;
  let isOriginal = false;
  let isDefault = false;
  let isAutoDubbed = false;
  let isDubbed = false;
  let isDescriptive = false;
  let lang = '';
  let disp = '';

  const track = f.audioTrack;
  if (track && typeof track === 'object') {
    hasTrackMeta = true;
    disp = String(track.displayName || '').toLowerCase();
    const tid = String(track.id || '').toLowerCase();
    if (track.audioIsDefault) isDefault = true;
    if (track.isAutoDubbed) isAutoDubbed = true;
    if (tid) lang = tid.split('.')[0] || '';
  }

  const pType = String(f.audioTrackType || '').toUpperCase();
  if (pType) {
    hasTrackMeta = true;
    if (pType.includes('ORIGINAL')) isOriginal = true;
    else if (pType.includes('AUTO_DUB')) isAutoDubbed = true;
    else if (pType.includes('DUB')) isDubbed = true;
    else if (pType.includes('DESCRIPT')) isDescriptive = true;
  }

  const pName = String(f.audioTrackName || '').toLowerCase();
  if (pName) {
    hasTrackMeta = true;
    disp = disp ? `${disp} ${pName}` : pName;
  }

  const pLocale = String(f.audioTrackLocale || '').toLowerCase();
  if (pLocale) {
    hasTrackMeta = true;
    if (!lang) lang = pLocale;
  }

  const pId = String(f.audioTrackId || '').toLowerCase();
  if (pId) {
    hasTrackMeta = true;
    if (!lang) lang = pId.split('.')[0] || '';
  }

  const tags = normalizeXtagsLower(`${f.xtags || ''} ${streamUrl || ''}`);
  if (tags.includes('acont=original')) {
    hasTrackMeta = true;
    isOriginal = true;
  } else if (tags.includes('acont=dubbed-auto') || tags.includes('acont=auto-dubbed')) {
    hasTrackMeta = true;
    isAutoDubbed = true;
  } else if (tags.includes('acont=dubbed')) {
    hasTrackMeta = true;
    isDubbed = true;
  } else if (tags.includes('acont=descriptive')) {
    hasTrackMeta = true;
    isDescriptive = true;
  }
  if (!lang) {
    const lm = tags.match(/(?:^|[:&?;\s])lang=([a-z]{2,3}(?:-[a-z0-9]{2,4})?)/);
    if (lm?.[1]) lang = lm[1];
  }

  if (disp) {
    if (disp.includes('original') || disp.includes('الأصل') || disp.includes('أصلي') || disp.includes('اصلي')) {
      isOriginal = true;
    }
    if (disp.includes('auto-dubbed') || disp.includes('auto dubbed') || disp.includes('autodubbed') || disp.includes('مدبلج تلقائ')) {
      isAutoDubbed = true;
    } else if (disp.includes('dubbed') || disp.includes('مدبلج')) {
      isDubbed = true;
    }
    if (disp.includes('descriptive') || disp.includes('audio description') || disp.includes('وصف')) {
      isDescriptive = true;
    }
  }

  let tierScore = 0;
  if (isOriginal && !isAutoDubbed && !isDubbed && !isDescriptive) {
    tierScore = 50_000_000;
  } else if (!hasTrackMeta) {
    tierScore = 40_000_000;
  } else if (isDefault && !isAutoDubbed && !isDubbed && !isDescriptive) {
    tierScore = 30_000_000;
  } else if (!isAutoDubbed && !isDubbed && !isDescriptive) {
    tierScore = 20_000_000;
  } else if (isDescriptive) {
    tierScore = 10_000_000;
  } else if (isDubbed && !isAutoDubbed) {
    tierScore = 5_000_000;
  } else {
    tierScore = 0;
  }

  const langBonus =
    preferArabic && (lang.startsWith('ar') || disp.includes('arabic') || disp.includes('عربي') || disp.includes('العربية'))
      ? 1_000_000
      : 0;

  return tierScore + langBonus + safeBr;
}

function scoreYtDlpAudioFormat(f: any, preferArabic: boolean): number {
  if (!f) return 0;
  const note = String(f.format_note || '').toLowerCase();
  const lang = String(f.language || '').toLowerCase();
  const langPref = typeof f.language_preference === 'number' ? f.language_preference : null;
  const br = Number(f.abr || f.tbr || 0) || 0;
  const safeBr = Math.max(0, Math.min(Math.round(br * 1000), 999_999));

  const isOriginal = note.includes('original') || note.includes('الأصل') || (langPref !== null && langPref >= 10);
  const isAutoDubbed = note.includes('auto-dubbed') || note.includes('dubbed-auto') || note.includes('auto dubbed');
  const isDubbed = !isAutoDubbed && (note.includes('dubbed') || (langPref !== null && langPref < 0));
  const isDefault = note.includes('default') || (langPref !== null && langPref >= 5);

  let tierScore = 40_000_000;
  if (isOriginal && !isAutoDubbed && !isDubbed) {
    tierScore = 50_000_000;
  } else if (isAutoDubbed) {
    tierScore = 0;
  } else if (isDubbed) {
    tierScore = 5_000_000;
  } else if (isDefault) {
    tierScore = 45_000_000;
  }
  const langBonus = preferArabic && lang.startsWith('ar') ? 1_000_000 : 0;
  return tierScore + langBonus + safeBr;
}

function runYtDlpJson(bin: string, targetUrl: string): Promise<any | null> {
  const isYt = /(?:youtube\.com|youtu\.be)/i.test(targetUrl);
  const isVimeo = /vimeo\.com/i.test(targetUrl);
  const isReddit = /(?:reddit\.com|redd\.it)/i.test(targetUrl);
  const execAttempt = (extraArgs: string[]) =>
    new Promise<any | null>((resolve) => {
      const args = [
        '-4',
        '-J',
        '--no-playlist',
        '--no-warnings',
        '--js-runtimes',
        `node:${process.execPath}`,
        '--user-agent',
        'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36',
        ...(isYt ? [] : ['--add-header', 'Accept-Language:en-US,en;q=0.9']),
        ...(isVimeo ? ['--referer', 'https://vimeo.com/'] : []),
        ...(isReddit ? ['--referer', 'https://www.reddit.com/'] : []),
        ...extraArgs,
        targetUrl,
      ];
      if (process.env.YT_COOKIES_FILE && fs.existsSync(process.env.YT_COOKIES_FILE)) {
        args.unshift('--cookies', process.env.YT_COOKIES_FILE);
      }

      const child = spawn(bin, args, { stdio: ['ignore', 'pipe', 'pipe'] });
      let stdout = '';
      let settled = false;

      const timer = setTimeout(() => {
        if (!settled) {
          settled = true;
          child.kill('SIGKILL');
          resolve(null);
        }
      }, 18000);

      child.stdout.on('data', (chunk) => {
        stdout += chunk.toString();
      });

      child.on('close', (code) => {
        clearTimeout(timer);
        if (settled) return;
        settled = true;
        if (code !== 0 || !stdout.trim()) return resolve(null);
        try {
          const parsed = JSON.parse(stdout);
          resolve(parsed && parsed.title ? parsed : null);
        } catch {
          resolve(null);
        }
      });

      child.on('error', () => {
        clearTimeout(timer);
        if (!settled) {
          settled = true;
          resolve(null);
        }
      });
    });

  return execAttempt([]).then((first) => {
    if (first) return first;
    if (/youtube\.com|youtu\.be/i.test(targetUrl)) {
      return execAttempt(['--extractor-args', 'youtube:player_client=tv,web_embedded,mweb,android_vr']);
    }
    return null;
  });
}

const PIPED_INSTANCES = [
  'https://pipedapi.ducks.party',
  'https://api.piped.private.coffee',
  'https://pipedapi.kavin.rocks',
  'https://pipedapi.adminforge.de',
];

const INVIDIOUS_INSTANCES = [
  'https://inv.nadeko.net',
  'https://invidious.nerdvpn.de',
  'https://invidious.tiekoetter.com',
  'https://yewtu.be',
];

let cachedInvHosts: { hosts: string[]; fetchedAt: number } | null = null;

async function getInvidiousCandidateHosts(): Promise<string[]> {
  if (cachedInvHosts && Date.now() - cachedInvHosts.fetchedAt < 10 * 60 * 1000) {
    return cachedInvHosts.hosts;
  }
  const merged = new Set<string>(INVIDIOUS_INSTANCES);
  try {
    const res = await fetch('https://api.invidious.io/instances.json?sort_by=health', {
      headers: { 'User-Agent': DESKTOP_CHROME_UA },
      signal: AbortSignal.timeout(3500),
    });
    if (res.ok) {
      const arr: any = await res.json();
      if (Array.isArray(arr)) {
        let added = 0;
        for (const item of arr) {
          if (!Array.isArray(item) || item.length < 2) continue;
          const meta = item[1];
          const uri = String(meta?.uri || '').replace(/\/+$/, '');
          if (meta?.type === 'https' && meta?.api === true && uri.startsWith('https://')) {
            merged.add(uri);
            added++;
            if (added >= 6) break;
          }
        }
      }
    }
  } catch {}
  const list = Array.from(merged);
  cachedInvHosts = { hosts: list, fetchedAt: Date.now() };
  return list;
}

async function readProbeChunk(res: Response, minBytes = 1): Promise<boolean> {
  if (!res.body) return false;
  const reader = res.body.getReader();
  let got = 0;
  try {
    while (got < minBytes) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value) got += value.byteLength;
    }
  } catch {
    return false;
  } finally {
    reader.cancel().catch(() => {});
  }
  return got >= minBytes;
}

async function verifyRangeReadable(
  streamUrl: string,
  ua: string,
  start: number,
  end: number,
  timeoutMs = 6000
): Promise<{ ok: boolean; definitive: boolean; total: number }> {
  try {
    const res = await fetch(streamUrl, {
      headers: { Range: `bytes=${start}-${end}`, 'User-Agent': ua },
      signal: AbortSignal.timeout(timeoutMs),
    });
    const ct = (res.headers.get('content-type') || '').toLowerCase();
    if (res.status === 403 || res.status === 404 || res.status === 410 || res.status === 416) {
      res.body?.cancel().catch(() => {});
      return { ok: false, definitive: true, total: 0 };
    }
    if ((res.status !== 206 && !res.ok) || ct.includes('text/html') || ct.includes('application/json')) {
      res.body?.cancel().catch(() => {});
      return { ok: false, definitive: false, total: 0 };
    }
    const cr = res.headers.get('content-range') || '';
    const m = cr.match(/\/(\d+)$/);
    const total = m ? Number(m[1]) : Number(res.headers.get('content-length')) || 0;
    const hasBytes = await readProbeChunk(res, 1);
    if (!hasBytes) return { ok: false, definitive: true, total: 0 };
    return { ok: true, definitive: false, total };
  } catch {
    return { ok: false, definitive: false, total: 0 };
  }
}

async function verifyStreamReachable(
  streamUrl: string,
  declaredBytes?: number,
  durSec = 0,
  preferredUa?: string
): Promise<{ ok: boolean; size?: number; ua?: string }> {
  const uas = Array.from(
    new Set(
      [
        preferredUa,
        INNERTUBE_VR_UA,
        INNERTUBE_IOS_UA,
        INNERTUBE_ANDROID_UA,
        INNERTUBE_ANDROID_MUSIC_UA,
        DESKTOP_CHROME_UA,
        MOBILE_CHROME_UA,
      ].filter(Boolean) as string[]
    )
  );
  const isGoogleVideo = streamUrl.toLowerCase().includes('googlevideo.com');
  let workingUa: string | undefined;
  let total = declaredBytes && declaredBytes > 0 ? declaredBytes : 0;
  const likelyOver1Mb = isGoogleVideo && (total > 1_150_000 || (total <= 0 && durSec > 25));

  if (likelyOver1Mb) {
    // Probe past 1 MB FIRST across UAs to immediately find one that clears YouTube's 1 MB gate
    for (const ua of uas) {
      let res1m = await verifyRangeReadable(streamUrl, ua, 1_050_000, 1_051_023, 6000);
      if (!res1m.ok && !res1m.definitive) {
        res1m = await verifyRangeReadable(streamUrl, ua, 1_050_000, 1_051_023, 7000);
      }
      if (res1m.ok) {
        if (res1m.total > total) total = res1m.total;
        workingUa = ua;
        break;
      }
    }
    if (!workingUa) return { ok: false };
    let first = await verifyRangeReadable(streamUrl, workingUa, 0, 1023, 6000);
    if (!first.ok && !first.definitive) {
      first = await verifyRangeReadable(streamUrl, workingUa, 0, 1023, 7000);
    }
    if (!first.ok) return { ok: false };
    if (first.total > total) total = first.total;
  } else {
    for (const ua of uas) {
      let first = await verifyRangeReadable(streamUrl, ua, 0, 1023, 5500);
      if (!first.ok && !first.definitive) {
        first = await verifyRangeReadable(streamUrl, ua, 0, 1023, 6500);
      }
      if (first.ok) {
        if (first.total > total) total = first.total;
        workingUa = ua;
        break;
      }
    }
    if (!workingUa) return { ok: false };
  }

  // For large googlevideo streams (>8 MB), check midpoint with UA fallback instead of dropping on a single flaky tail check
  if (isGoogleVideo && total > 8_000_000) {
    const mid = Math.floor(total / 2);
    const midEnd = Math.min(total - 1, mid + 1023);
    let midRes = await verifyRangeReadable(streamUrl, workingUa, mid, midEnd, 6500);
    if (!midRes.ok) {
      for (const altUa of uas) {
        if (altUa === workingUa) continue;
        const altRes = await verifyRangeReadable(streamUrl, altUa, mid, midEnd, 7000);
        if (altRes.ok) {
          midRes = altRes;
          workingUa = altUa;
          break;
        }
      }
    }
    if (!midRes.ok) return { ok: false };
  }
  return { ok: true, size: total > 0 ? total : undefined, ua: workingUa };
}

async function resolveYouTubeViaPiped(videoId: string, originalUrl: string): Promise<MediaInfoResult | null> {
  for (const host of PIPED_INSTANCES) {
    try {
      const res = await fetch(`${host}/streams/${videoId}`, {
        headers: { 'User-Agent': 'Mozilla/5.0' },
        signal: AbortSignal.timeout(6500),
      });
      if (!res.ok) continue;
      const data: any = await res.json();
      if (!data || !data.title || !Array.isArray(data.videoStreams)) continue;

      // Prefer non-LBRY first; keep LBRY progressive MP4 as last resort if regular streams are blocked
      const nonLbryVideos: any[] = data.videoStreams.filter(
        (v: any) =>
          v?.url &&
          v.format !== 'HLS' &&
          !String(v.quality || '').toUpperCase().includes('LBRY')
      );
      const fallbackAllVideos: any[] = data.videoStreams.filter(
        (v: any) => v?.url && v.format !== 'HLS'
      );
      const rawVideos: any[] = nonLbryVideos.length > 0 ? nonLbryVideos : fallbackAllVideos;
      const audioStreams: any[] = Array.isArray(data.audioStreams)
        ? data.audioStreams.filter((a: any) => a?.url)
        : [];

      const preferArabicPiped = hasArabicText(data.title);
      const bestAudio =
        audioStreams.sort(
          (a, b) =>
            scoreYouTubeAudioTrack(b, String(b.url || ''), preferArabicPiped) -
            scoreYouTubeAudioTrack(a, String(a.url || ''), preferArabicPiped)
        )[0] || null;

      // Prefer progressive first and verify reachability on candidate streams
      const progressive = rawVideos.filter((v) => !v.videoOnly);
      const adaptive = rawVideos.filter((v) => v.videoOnly && bestAudio);

      let workingProgressive: { stream: any; size?: number } | null = null;
      for (const cand of progressive) {
        const check = await verifyStreamReachable(cand.url);
        if (check.ok) {
          workingProgressive = { stream: cand, size: check.size };
          break;
        }
      }

      const usableOptions: FormatOption[] = [];
      const seenHeight = new Set<number>();

      // Check top adaptive resolutions if audio is also reachable
      let audioOk = false;
      if (bestAudio) {
        const aCheck = await verifyStreamReachable(bestAudio.url);
        audioOk = aCheck.ok;
      }

      if (audioOk && adaptive.length > 0) {
        const sortedAdaptive = adaptive
          .filter((v) => v.mimeType?.includes('mp4') || v.format === 'MPEG_4')
          .sort((a, b) => (b.height || parseInt(b.quality, 10) || 0) - (a.height || parseInt(a.quality, 10) || 0));

        for (const v of sortedAdaptive) {
          const h = v.height || parseInt(String(v.quality || ''), 10) || 0;
          if (!h || seenHeight.has(h) || ![1080, 720, 480, 360].includes(h)) continue;
          const vCheck = await verifyStreamReachable(v.url);
          if (!vCheck.ok) continue;
          seenHeight.add(h);
          const totalBytes = (vCheck.size || 0) + (bestAudio.contentLength || 0);
          usableOptions.push({
            key: String(h),
            labelAr: h >= 1080 ? `${h}p (Full HD)` : h === 720 ? `${h}p (HD)` : `${h}p`,
            labelEn: h >= 1080 ? `${h}p (Full HD)` : h === 720 ? `${h}p (HD)` : `${h}p`,
            descAr: `MP4 · ${h >= 720 ? 'عالي الوضوح' : 'جودة قياسية'}`,
            descEn: `MP4 · ${h >= 720 ? 'High Definition' : 'Standard'}`,
            sizeText: totalBytes > 0 ? formatBytes(totalBytes, true) : '—',
            sizeBytes: totalBytes > 0 ? totalBytes : undefined,
            height: h,
            directUrl: v.url,
            audioUrl: bestAudio.url,
          });
        }
      }

      if (workingProgressive) {
        const h =
          workingProgressive.stream.height ||
          parseInt(String(workingProgressive.stream.quality || '360'), 10) ||
          360;
        const pBytes = workingProgressive.size || workingProgressive.stream.contentLength || 0;
        if (!seenHeight.has(h)) {
          seenHeight.add(h);
          usableOptions.push({
            key: String(h),
            labelAr: `${h}p (MP4 مباشر)`,
            labelEn: `${h}p (Direct MP4)`,
            descAr: 'MP4 · صوت وصورة مدمجين',
            descEn: 'MP4 · Video + Audio',
            sizeText: pBytes > 0 ? formatBytes(pBytes, true) : '—',
            sizeBytes: pBytes > 0 ? pBytes : undefined,
            height: h,
            directUrl: workingProgressive.stream.url,
          });
        }
      }

      if (usableOptions.length === 0) continue;

      usableOptions.sort((a, b) => (b.height || 0) - (a.height || 0));
      const bestOpt = usableOptions[0];
      const videoOptions: FormatOption[] = [
        {
          key: 'best',
          labelAr: `أفضل جودة متاحة (${bestOpt.height || 360}p)`,
          labelEn: `Best Available (${bestOpt.height || 360}p)`,
          descAr: bestOpt.descAr,
          descEn: bestOpt.descEn,
          sizeText: bestOpt.sizeText,
          sizeBytes: bestOpt.sizeBytes,
          height: bestOpt.height,
          directUrl: bestOpt.directUrl,
          audioUrl: bestOpt.audioUrl,
        },
        ...usableOptions,
      ];

      const fallbackStreamUrl = workingProgressive?.stream.url || bestOpt.directUrl;
      const fallbackAudioUrl = audioOk && bestAudio ? bestAudio.url : workingProgressive?.stream.url;
      const previewUrl = workingProgressive?.stream.url || bestOpt.directUrl;

      return {
        url: originalUrl,
        title: String(data.title),
        author: String(data.uploader || 'YouTube'),
        duration: formatDuration(data.duration),
        durationSec: Number(data.duration) || 0,
        thumbnail: String(data.thumbnailUrl || `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`),
        platformAr: 'يوتيوب',
        platformEn: 'YouTube',
        engine: 'piped',
        videoOptions,
        audioOptions: defaultAudioOptions(Number(data.duration) || 0, Number(bestAudio?.contentLength) || undefined),
        fallbackStreamUrl,
        fallbackAudioUrl,
        previewUrl,
        embedUrl: `https://www.youtube-nocookie.com/embed/${videoId}?rel=0&playsinline=1`,
      };
    } catch {}
  }

  const invHosts = await getInvidiousCandidateHosts();
  for (const invHost of invHosts) {
    try {
      const res = await fetch(`${invHost}/api/v1/videos/${videoId}`, {
        headers: { 'User-Agent': DESKTOP_CHROME_UA },
        signal: AbortSignal.timeout(6000),
      });
      if (!res.ok) continue;
      const data: any = await res.json();
      if (!data?.title) continue;
      const formatStreams: any[] = Array.isArray(data.formatStreams) ? data.formatStreams.filter((f: any) => f?.url) : [];
      const adaptiveFormats: any[] = Array.isArray(data.adaptiveFormats) ? data.adaptiveFormats.filter((f: any) => f?.url) : [];
      const bestProg = formatStreams.sort((a, b) => (parseInt(b.resolution, 10) || 0) - (parseInt(a.resolution, 10) || 0))[0] || null;
      const preferArabicInv = hasArabicText(data.title);
      const bestAud = adaptiveFormats
        .filter((f) => String(f.type || '').startsWith('audio/mp4') || String(f.type || '').startsWith('audio/'))
        .sort(
          (a, b) =>
            scoreYouTubeAudioTrack(b, String(b.url || ''), preferArabicInv) -
            scoreYouTubeAudioTrack(a, String(a.url || ''), preferArabicInv)
        )[0] || null;

      let progOk = false;
      if (bestProg?.url) {
        const chk = await verifyStreamReachable(bestProg.url);
        progOk = chk.ok;
      }
      let audOk = false;
      if (bestAud?.url) {
        const chk = await verifyStreamReachable(bestAud.url);
        audOk = chk.ok;
      }
      if (!progOk && !audOk) continue;

      const dur = Number(data.lengthSeconds) || 0;
      const vOpts: FormatOption[] = [];
      if (progOk && bestProg) {
        vOpts.push({
          key: 'best',
          labelAr: `أفضل جودة متاحة (${bestProg.resolution || 'MP4'})`,
          labelEn: `Best Available (${bestProg.resolution || 'MP4'})`,
          descAr: 'MP4 · صوت وصورة مدمجين',
          descEn: 'MP4 · Video + Audio',
          sizeText: '—',
          directUrl: bestProg.url,
          userAgent: DESKTOP_CHROME_UA,
        });
      }
      const thumbs: any[] = Array.isArray(data.videoThumbnails) ? data.videoThumbnails : [];
      const thumb = thumbs[0]?.url || `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;
      return {
        url: originalUrl,
        title: String(data.title),
        author: String(data.author || 'YouTube'),
        duration: formatDuration(dur),
        durationSec: dur,
        thumbnail: thumb,
        platformAr: 'يوتيوب',
        platformEn: 'YouTube',
        engine: 'piped',
        videoOptions: vOpts,
        audioOptions: defaultAudioOptions(dur, Number(bestAud?.clen) || undefined),
        fallbackStreamUrl: progOk ? bestProg.url : bestAud?.url,
        fallbackAudioUrl: audOk ? bestAud.url : bestProg?.url,
        previewUrl: progOk ? bestProg.url : undefined,
        embedUrl: `https://www.youtube-nocookie.com/embed/${videoId}?rel=0&playsinline=1`,
        userAgent: DESKTOP_CHROME_UA,
      };
    } catch {}
  }
  return null;
}

async function resolveTikTok(targetUrl: string): Promise<MediaInfoResult | null> {
  // Tier 1: TikWM (with 1 automatic backoff retry on 429 / rate limit)
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      if (attempt > 0) await new Promise((r) => setTimeout(r, 1100));
      const api = `https://www.tikwm.com/api/?url=${encodeURIComponent(targetUrl)}&hd=1`;
      const res = await fetch(api, {
        headers: { 'User-Agent': DESKTOP_CHROME_UA },
        signal: AbortSignal.timeout(8000),
      });
      if (res.status === 429) continue;
      if (!res.ok) break;
      const json: any = await res.json();
      if (json?.code === -1 && attempt === 0) continue;
      if (json?.code !== 0 || !json?.data) break;
      const d = json.data;
      const hdUrl = d.hdplay || d.play;
      const sdUrl = d.play || d.hdplay;
      if (!hdUrl && !sdUrl) break;

      const dur = Number(d.duration) || 0;
      const [hdSize, sdSize, musicSize] = await Promise.all([
        Number(d.hd_size) > 0 ? Promise.resolve(Number(d.hd_size)) : probeContentLength(hdUrl),
        Number(d.size) > 0 ? Promise.resolve(Number(d.size)) : sdUrl && sdUrl !== hdUrl ? probeContentLength(sdUrl) : Promise.resolve(undefined),
        d.music ? probeContentLength(d.music) : Promise.resolve(undefined),
      ]);

      const videoOptions: FormatOption[] = [
        {
          key: 'best',
          labelAr: 'أفضل جودة بدون علامة مائية',
          labelEn: 'Best Quality (No Watermark)',
          descAr: 'MP4 · HD أصلي',
          descEn: 'MP4 · Original HD',
          sizeText: hdSize ? formatBytes(hdSize, true) : sdSize ? formatBytes(sdSize, true) : '—',
          sizeBytes: hdSize || sdSize,
          height: 1080,
          directUrl: hdUrl,
        },
      ];
      if (sdUrl && sdUrl !== hdUrl) {
        videoOptions.push({
          key: '480',
          labelAr: 'جودة قياسية (موفر للبيانات)',
          labelEn: 'Standard Quality (Compact)',
          descAr: 'MP4 · بدون علامة مائية',
          descEn: 'MP4 · No Watermark',
          sizeText: sdSize ? formatBytes(sdSize, true) : '—',
          sizeBytes: sdSize,
          height: 480,
          directUrl: sdUrl,
        });
      }

      return {
        url: targetUrl,
        title: String(d.title || 'TikTok Video').trim() || 'TikTok Video',
        author: String(d.author?.nickname || d.author?.unique_id || 'TikTok'),
        duration: formatDuration(dur),
        durationSec: dur,
        thumbnail: String(d.cover || d.origin_cover || ''),
        platformAr: 'تيك توك',
        platformEn: 'TikTok',
        engine: 'tikwm',
        videoOptions,
        audioOptions: defaultAudioOptions(dur, musicSize),
        fallbackStreamUrl: hdUrl,
        fallbackAudioUrl: d.music || hdUrl,
        previewUrl: sdUrl || hdUrl,
      };
    } catch {}
  }

  // Tier 2: Direct TikTok HTML (__UNIVERSAL_DATA_FOR_REHYDRATION__) fallback
  try {
    const fetched = await fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA, 'https://www.tiktok.com/');
    const html = fetched?.html || '';
    if (html) {
      const playRaw =
        extractJsonStringValueByKey(html, ['playAddr', 'downloadAddr']) ||
        html.match(/"playAddr"\s*:\s*"([^"]+)"/)?.[1] ||
        '';
      const cleanPlay = unescapeSocialUrl(decodeHtmlEntities(playRaw));
      if (cleanPlay.startsWith('http')) {
        const musicRaw = extractJsonStringValueByKey(html, ['playUrl']);
        const cleanMusic = unescapeSocialUrl(decodeHtmlEntities(musicRaw));
        const desc = extractJsonStringValueByKey(html, ['desc']) || 'TikTok Video';
        const author = extractJsonStringValueByKey(html, ['nickname', 'uniqueId']) || 'TikTok';
        const cover = unescapeSocialUrl(extractJsonStringValueByKey(html, ['cover', 'originCover']));
        const durMatch = html.match(/"duration"\s*:\s*(\d+)/);
        const dur = durMatch ? Number(durMatch[1]) : 0;
        const size = await probeContentLength(cleanPlay, DESKTOP_CHROME_UA);
        return {
          url: targetUrl,
          title: desc.slice(0, 90),
          author,
          duration: dur > 0 ? formatDuration(dur) : '—',
          durationSec: dur,
          thumbnail: cover.startsWith('http') ? cover : '',
          platformAr: 'تيك توك',
          platformEn: 'TikTok',
          engine: 'direct',
          videoOptions: [
            {
              key: 'best',
              labelAr: 'أفضل جودة متاحة (MP4)',
              labelEn: 'Best Available Quality (MP4)',
              descAr: 'MP4 · حفظ مباشر',
              descEn: 'MP4 · Direct Save',
              sizeText: size ? formatBytes(size, true) : '—',
              sizeBytes: size,
              height: 1080,
              directUrl: cleanPlay,
              userAgent: DESKTOP_CHROME_UA,
            },
          ],
          audioOptions: defaultAudioOptions(dur),
          fallbackStreamUrl: cleanPlay,
          fallbackAudioUrl: cleanMusic.startsWith('http') ? cleanMusic : cleanPlay,
          previewUrl: cleanPlay,
          userAgent: DESKTOP_CHROME_UA,
        };
      }
    }
  } catch {}
  return null;
}

async function resolveFxTwitter(targetUrl: string): Promise<MediaInfoResult | null> {
  try {
    let resolvedUrl = targetUrl;
    if (/^https?:\/\/t\.co\//i.test(resolvedUrl)) {
      const hopped = await fetchHtmlWithCookies(resolvedUrl, DESKTOP_CHROME_UA);
      if (hopped?.finalUrl) resolvedUrl = hopped.finalUrl;
    }
    const u = new URL(resolvedUrl);
    const m = u.pathname.match(/\/([^/]+)\/status\/(\d+)/i);
    if (!m) return null;

    // Tier 1: FxTwitter (videos, photos, multi-media carousels)
    try {
      const apiUrl = `https://api.fxtwitter.com/${m[1]}/status/${m[2]}`;
      const res = await fetch(apiUrl, {
        headers: { 'User-Agent': 'Mozilla/5.0' },
        signal: AbortSignal.timeout(7000),
      });
      if (res.ok) {
        const json: any = await res.json();
        const tweet = json?.tweet;
        const videos: any[] = Array.isArray(tweet?.media?.videos) ? tweet.media.videos : [];
        const photos: any[] = Array.isArray(tweet?.media?.photos) ? tweet.media.photos : [];
        const allMedia: any[] = Array.isArray(tweet?.media?.all) ? tweet.media.all : [];

        const imageOptions: FormatOption[] = [];
        const mediaItems: MediaCarouselItem[] = [];
        const videoOptions: FormatOption[] = [];
        let dur = 0;
        let thumb = '';
        let bestVideoUrl = '';
        let previewVideoUrl = '';

        const photoUrls: string[] = [];
        const pushPhoto = (rawUrl?: string) => {
          if (!rawUrl || !rawUrl.startsWith('http')) return;
          const clean = rawUrl.includes('pbs.twimg.com/media/') && !rawUrl.includes('name=')
            ? `${rawUrl}${rawUrl.includes('?') ? '&' : '?'}name=orig`
            : rawUrl;
          if (!photoUrls.includes(clean)) photoUrls.push(clean);
        };

        for (const p of photos) pushPhoto(p?.url);
        for (const item of allMedia) {
          if (item?.type === 'photo' || item?.type === 'image') pushPhoto(item?.url);
        }

        if (videos.length > 0) {
          const v = videos[0];
          const variants: any[] = (v.variants || [])
            .filter((x: any) => x?.content_type === 'video/mp4' && x?.url)
            .sort((a: any, b: any) => (b.bitrate || 0) - (a.bitrate || 0));

          bestVideoUrl = variants[0]?.url || v.url || '';
          if (bestVideoUrl) {
            dur = Number(v.duration) || 0;
            thumb = String(v.thumbnail_url || '');
            const topVariants = variants.slice(0, 3);
            const probedSizes = await Promise.all(topVariants.map((vr) => probeContentLength(vr.url)));
            const bestBytes = probedSizes[0] ?? (await probeContentLength(bestVideoUrl));

            videoOptions.push({
              key: 'best',
              labelAr: 'أفضل جودة متاحة',
              labelEn: 'Best Available Quality',
              descAr: 'MP4 · أعلى دقة',
              descEn: 'MP4 · Highest Resolution',
              sizeText: bestBytes ? formatBytes(bestBytes, true) : '—',
              sizeBytes: bestBytes,
              height: 1080,
              directUrl: bestVideoUrl,
            });
            topVariants.forEach((vr, idx) => {
              const bytes = probedSizes[idx];
              videoOptions.push({
                key: idx === 0 ? '720' : idx === 1 ? '480' : '360',
                labelAr: idx === 0 ? 'جودة عالية (HD)' : idx === 1 ? 'جودة متوسطة' : 'حجم أصغر',
                labelEn: idx === 0 ? 'High Quality (HD)' : idx === 1 ? 'Medium Quality' : 'Compact Size',
                descAr: vr.bitrate ? `MP4 · ${Math.round(vr.bitrate / 1000)} kbps` : 'MP4',
                descEn: vr.bitrate ? `MP4 · ${Math.round(vr.bitrate / 1000)} kbps` : 'MP4',
                sizeText: bytes ? formatBytes(bytes, true) : '—',
                sizeBytes: bytes,
                height: idx === 0 ? 720 : idx === 1 ? 480 : 360,
                directUrl: vr.url,
              });
            });
            previewVideoUrl = topVariants[topVariants.length - 1]?.url || bestVideoUrl;

            // Populate all video slides into mediaItems
            videos.forEach((vid) => {
              const vList = (vid.variants || [])
                .filter((x: any) => x?.content_type === 'video/mp4' && x?.url)
                .sort((a: any, b: any) => (b.bitrate || 0) - (a.bitrate || 0));
              const vUrl = vList[0]?.url || vid.url;
              if (vUrl) {
                mediaItems.push(
                  buildMediaItem(
                    mediaItems.length,
                    'video',
                    vUrl,
                    String(vid.thumbnail_url || thumb || ''),
                    undefined,
                    mediaItems.length === 0 ? bestBytes : undefined
                  )
                );
              }
            });
          }
        }

        if (photoUrls.length > 0) {
          const photoSizes = await Promise.all(photoUrls.slice(0, 8).map((pu) => probeContentLength(pu)));
          photoUrls.forEach((pu, i) => {
            const pSize = photoSizes[i];
            imageOptions.push(buildImageOption(i, photoUrls.length, pu, undefined, pSize));
            mediaItems.push(buildMediaItem(mediaItems.length, 'image', pu, pu, undefined, pSize));
          });
          if (!thumb) thumb = photoUrls[0];
        }

        if (videoOptions.length > 0 || imageOptions.length > 0) {
          return {
            url: resolvedUrl,
            title: String(tweet?.text || `X Media ${m[2]}`).slice(0, 90),
            author: String(tweet?.author?.name || tweet?.author?.screen_name || 'X'),
            duration: dur > 0 ? formatDuration(dur) : '—',
            durationSec: dur,
            thumbnail: thumb,
            platformAr: 'منصة X',
            platformEn: 'X Platform',
            engine: 'fxtwitter',
            isPhotoPost: videoOptions.length === 0 && imageOptions.length > 0,
            videoOptions,
            audioOptions: videoOptions.length > 0 ? defaultAudioOptions(dur) : [],
            imageOptions: imageOptions.length > 0 ? imageOptions : undefined,
            mediaItems: mediaItems.length > 0 ? mediaItems : undefined,
            fallbackStreamUrl: bestVideoUrl || photoUrls[0],
            fallbackAudioUrl: bestVideoUrl || undefined,
            previewUrl: previewVideoUrl || undefined,
          };
        }
      }
    } catch {}

    // Tier 2: VxTwitter fallback (videos, photos, carousels)
    try {
      const vxRes = await fetch(`https://api.vxtwitter.com/${m[1]}/status/${m[2]}`, {
        headers: { 'User-Agent': 'Mozilla/5.0' },
        signal: AbortSignal.timeout(7000),
      });
      if (vxRes.ok) {
        const vx: any = await vxRes.json();
        const mediaList: any[] = Array.isArray(vx?.media_extended) ? vx.media_extended : [];
        const vidMedia = mediaList.find((x) => (x?.type === 'video' || x?.type === 'gif') && x?.url);
        const bestUrl = vidMedia?.url || (Array.isArray(vx?.mediaURLs) ? vx.mediaURLs.find((u: string) => /\.mp4/i.test(u)) : '');
        const vxPhotos: string[] = [];
        for (const item of mediaList) {
          if (item?.type === 'image' && item?.url?.startsWith('http') && !vxPhotos.includes(item.url)) {
            vxPhotos.push(item.url);
          }
        }
        if (vxPhotos.length === 0 && Array.isArray(vx?.mediaURLs)) {
          for (const mu of vx.mediaURLs) {
            if (typeof mu === 'string' && mu.startsWith('http') && !/\.mp4/i.test(mu) && !vxPhotos.includes(mu)) {
              vxPhotos.push(mu);
            }
          }
        }

        const videoOptions: FormatOption[] = [];
        const imageOptions: FormatOption[] = [];
        const mediaItems: MediaCarouselItem[] = [];
        let dur = 0;

        if (bestUrl && bestUrl.startsWith('http')) {
          dur = Math.round((Number(vidMedia?.duration_millis) || 0) / 1000);
          const bestBytes = await probeContentLength(bestUrl);
          videoOptions.push({
            key: 'best',
            labelAr: 'أفضل جودة متاحة (MP4)',
            labelEn: 'Best Available Quality (MP4)',
            descAr: 'MP4 · أعلى دقة',
            descEn: 'MP4 · Highest Resolution',
            sizeText: bestBytes ? formatBytes(bestBytes, true) : '—',
            sizeBytes: bestBytes,
            height: 1080,
            directUrl: bestUrl,
          });
          mediaItems.push(buildMediaItem(0, 'video', bestUrl, String(vidMedia?.thumbnail_url || ''), undefined, bestBytes));
        }

        if (vxPhotos.length > 0) {
          const pSizes = await Promise.all(vxPhotos.slice(0, 8).map((pu) => probeContentLength(pu)));
          vxPhotos.forEach((pu, i) => {
            imageOptions.push(buildImageOption(i, vxPhotos.length, pu, undefined, pSizes[i]));
            mediaItems.push(buildMediaItem(mediaItems.length, 'image', pu, pu, undefined, pSizes[i]));
          });
        }

        if (videoOptions.length > 0 || imageOptions.length > 0) {
          return {
            url: resolvedUrl,
            title: String(vx.text || `X Media ${m[2]}`).slice(0, 90),
            author: String(vx.user_name || vx.user_screen_name || 'X'),
            duration: dur > 0 ? formatDuration(dur) : '—',
            durationSec: dur,
            thumbnail: String(vidMedia?.thumbnail_url || vxPhotos[0] || ''),
            platformAr: 'منصة X',
            platformEn: 'X Platform',
            engine: 'fxtwitter',
            isPhotoPost: videoOptions.length === 0 && imageOptions.length > 0,
            videoOptions,
            audioOptions: videoOptions.length > 0 ? defaultAudioOptions(dur) : [],
            imageOptions: imageOptions.length > 0 ? imageOptions : undefined,
            mediaItems: mediaItems.length > 0 ? mediaItems : undefined,
            fallbackStreamUrl: bestUrl || vxPhotos[0],
            fallbackAudioUrl: bestUrl || undefined,
            previewUrl: bestUrl || undefined,
          };
        }
      }
    } catch {}
  } catch {}
  return null;
}

function buildYtDlpMediaInfo(targetUrl: string, raw: any): MediaInfoResult {
  const extractor = String(raw.extractor_key || raw.extractor || 'Video');
  const dur = Number(raw.duration) || 0;
  const formats: any[] = Array.isArray(raw.formats) ? raw.formats : [];

  const preferArabicYtDlp = hasArabicText(raw.title);
  const bestAudioFmt = formats
    .filter((f) => (!f.vcodec || f.vcodec === 'none') && f.acodec && f.acodec !== 'none')
    .sort((a, b) => scoreYtDlpAudioFormat(b, preferArabicYtDlp) - scoreYtDlpAudioFormat(a, preferArabicYtDlp))[0];

  const exactAudioBytes = Number(bestAudioFmt?.filesize || bestAudioFmt?.filesize_approx || 0);
  const approxAudioBytes =
    exactAudioBytes > 0
      ? exactAudioBytes
      : dur > 0 && bestAudioFmt?.tbr
        ? Math.round((Number(bestAudioFmt.tbr) * 1000 * dur) / 8)
        : 0;

  const audioOnlyExtractors = /^(soundcloud|bandcamp|mixcloud|spotify|audiomack|hearthisat|jamendo)/i;
  const hasRealVideoStream =
    !audioOnlyExtractors.test(extractor) &&
    formats.some(
      (f) =>
        f.vcodec &&
        f.vcodec !== 'none' &&
        !/^(none|mjpeg|png|webp)$/i.test(String(f.vcodec))
    );

  const heights = hasRealVideoStream
    ? Array.from(
        new Set(
          formats
            .filter((f) => f.vcodec && f.vcodec !== 'none' && typeof f.height === 'number' && f.height >= 240)
            .map((f) => Number(f.height))
        )
      ).sort((a, b) => b - a)
    : [];

  const isH264 = (f: any) => /^(avc1|h264)/i.test(String(f.vcodec || ''));
  const pickNearest = (maxH: number) =>
    formats
      .filter((f) => f.vcodec && f.vcodec !== 'none' && (f.height || 0) <= maxH)
      .sort(
        (a, b) =>
          (b.height || 0) - (a.height || 0) ||
          Number(isH264(b)) - Number(isH264(a)) ||
          (Number(b.fps) || 0) - (Number(a.fps) || 0) ||
          (b.tbr || 0) - (a.tbr || 0)
      )[0];

  const estimateForHeight = (h: number): { sizeText: string; sizeBytes?: number } => {
    const f = pickNearest(h);
    if (!f) return { sizeText: '—' };
    const hasAudioBuiltIn = f.acodec && f.acodec !== 'none';
    const rawSize = Number(f.filesize || 0);
    const approxSize = Number(f.filesize_approx || 0);
    if (rawSize > 0) {
      const total = hasAudioBuiltIn ? rawSize : rawSize + (exactAudioBytes || approxAudioBytes);
      return { sizeText: formatBytes(total, hasAudioBuiltIn || exactAudioBytes > 0), sizeBytes: total };
    }
    if (approxSize > 0) {
      const total = hasAudioBuiltIn ? approxSize : approxSize + approxAudioBytes;
      return { sizeText: formatBytes(total, false), sizeBytes: total };
    }
    const vTbr = Number(f.vbr || f.tbr || 0);
    if (dur > 0 && vTbr > 0) {
      const aTbr = hasAudioBuiltIn ? 0 : Number(bestAudioFmt?.abr || bestAudioFmt?.tbr || 128);
      const calcBytes = Math.round(((vTbr + aTbr) * 1000 * dur) / 8);
      return { sizeText: formatBytes(calcBytes, false), sizeBytes: calcBytes };
    }
    return { sizeText: '—' };
  };

  const targetHeights = heights.length
    ? [2160, 1440, 1080, 720, 480, 360, 240, 144].filter((th) =>
        heights.some((h) => Math.abs(h - th) <= 60)
      )
    : [];

  const bestEst = estimateForHeight(heights[0] || 1080);

  const videoOptions: FormatOption[] = hasRealVideoStream
    ? [
        {
          key: 'best',
          labelAr: `أفضل جودة متاحة${heights[0] ? ` (${heights[0]}p)` : ''}`,
          labelEn: `Best Available Quality${heights[0] ? ` (${heights[0]}p)` : ''}`,
          descAr: 'MP4 · أعلى جودة صوت وصورة',
          descEn: 'MP4 · Highest Audio & Video',
          sizeText: bestEst.sizeText,
          sizeBytes: bestEst.sizeBytes,
          height: heights[0] || 1080,
        },
        ...targetHeights.map((h) => {
          const est = estimateForHeight(h);
          return {
            key: String(h),
            labelAr: h >= 1080 ? `${h}p (Full HD)` : h === 720 ? '720p (HD)' : `${h}p`,
            labelEn: h >= 1080 ? `${h}p (Full HD)` : h === 720 ? '720p (HD)' : `${h}p`,
            descAr: h >= 720 ? 'MP4 · عالي الوضوح' : 'MP4 · موفر للبيانات',
            descEn: h >= 720 ? 'MP4 · High Definition' : 'MP4 · Data Saver',
            sizeText: est.sizeText,
            sizeBytes: est.sizeBytes,
            height: h,
          };
        }),
      ]
    : [];

  const progressivePreview = formats
    .filter(
      (f) =>
        f.url &&
        f.vcodec &&
        f.vcodec !== 'none' &&
        f.acodec &&
        f.acodec !== 'none' &&
        (f.ext === 'mp4' || String(f.protocol || '').startsWith('http'))
    )
    .sort((a, b) => (b.height || 0) - (a.height || 0))[0];

  const hasRealAudioStream =
    audioOnlyExtractors.test(extractor) ||
    formats.some(
      (f) =>
        f.acodec &&
        f.acodec !== 'none' &&
        !/^(none|unknown)$/i.test(String(f.acodec))
    ) ||
    formats.some(
      (f) =>
        (!f.vcodec || f.vcodec === 'none') &&
        f.acodec !== 'none' &&
        String(f.resolution || '').toLowerCase().includes('audio')
    );

  const isArabicPlatform: Record<string, string> = {
    Youtube: 'يوتيوب',
    TikTok: 'تيك توك',
    Instagram: 'إنستغرام',
    Threads: 'ثريدز',
    Twitter: 'منصة X',
    Facebook: 'فيسبوك',
    Reddit: 'ريديت',
    Soundcloud: 'ساوند كلاود',
    Vimeo: 'فيميو',
  };

  const ytId = extractYouTubeId(targetUrl);

  return {
    url: targetUrl,
    title: unescapeSocialUrl(String(raw.title || 'Media')).replace(/\\n/g, ' ').replace(/\s+/g, ' ').trim() || 'Media',
    author: String(raw.uploader || raw.channel || extractor),
    duration: formatDuration(dur),
    durationSec: dur,
    thumbnail: String(raw.thumbnail || ''),
    platformAr: isArabicPlatform[extractor] || extractor,
    platformEn: extractor,
    engine: 'yt-dlp',
    videoOptions,
    audioOptions: hasRealAudioStream
      ? defaultAudioOptions(dur, exactAudioBytes > 0 ? exactAudioBytes : approxAudioBytes || undefined)
      : [],
    previewUrl: progressivePreview?.url,
    embedUrl: ytId ? `https://www.youtube-nocookie.com/embed/${ytId}?rel=0&playsinline=1` : undefined,
    userAgent: progressivePreview?.http_headers?.['User-Agent'],
  };
}

async function resolveDirectMedia(targetUrl: string): Promise<MediaInfoResult | null> {
  try {
    const res = await fetch(targetUrl, {
      method: 'HEAD',
      headers: { 'User-Agent': 'Mozilla/5.0' },
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) return null;
    const ct = (res.headers.get('content-type') || '').toLowerCase();
    const isImage = ct.startsWith('image/');
    if (!ct.startsWith('video/') && !ct.startsWith('audio/') && !isImage) return null;

    const len = (Number(res.headers.get('content-length')) || 0) || (await probeContentLength(targetUrl)) || 0;
    const pathname = new URL(targetUrl).pathname;
    const fileTitle = decodeURIComponent(path.basename(pathname) || 'media-file').replace(/\.[^.]+$/, '');

    if (isImage) {
      return {
        url: targetUrl,
        title: fileTitle || 'Image File',
        author: new URL(targetUrl).hostname.replace(/^www\./, ''),
        duration: '—',
        durationSec: 0,
        thumbnail: targetUrl,
        platformAr: 'صورة مباشرة',
        platformEn: 'Direct Image',
        engine: 'direct-image',
        isPhotoPost: true,
        videoOptions: [],
        audioOptions: [],
        imageOptions: [buildImageOption(0, 1, targetUrl, undefined, len)],
        mediaItems: [buildMediaItem(0, 'image', targetUrl, targetUrl, undefined, len)],
        fallbackStreamUrl: targetUrl,
      };
    }

    return {
      url: targetUrl,
      title: fileTitle || 'Media File',
      author: new URL(targetUrl).hostname.replace(/^www\./, ''),
      duration: '—',
      durationSec: 0,
      thumbnail: '',
      platformAr: 'رابط مباشر',
      platformEn: 'Direct Media',
      engine: 'direct',
      videoOptions: [
        {
          key: 'best',
          labelAr: 'الجودة الأصلية (ملف مباشر)',
          labelEn: 'Original Quality (Direct File)',
          descAr: ct.toUpperCase(),
          descEn: ct.toUpperCase(),
          sizeText: len > 0 ? formatBytes(len, true) : '—',
          sizeBytes: len > 0 ? len : undefined,
          directUrl: targetUrl,
        },
      ],
      audioOptions: defaultAudioOptions(0, ct.startsWith('audio/') && len > 0 ? len : undefined),
      fallbackStreamUrl: targetUrl,
      fallbackAudioUrl: targetUrl,
      previewUrl: ct.startsWith('video/') ? targetUrl : undefined,
    };
  } catch {
    return null;
  }
}

const INNERTUBE_VR_UA =
  'com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip';
const INNERTUBE_ANDROID_UA =
  'com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip';
const INNERTUBE_IOS_UA =
  'com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)';

const INNERTUBE_ANDROID_MUSIC_UA =
  'com.google.android.apps.youtube.music/7.29.52 (Linux; U; Android 14; en_US) gzip';

let cachedVisitorData: { value: string; fetchedAt: number } | null = null;
type CipherOp = { op: 'reverse' | 'splice' | 'swap'; arg: number };
let cachedCipherOps: { ops: CipherOp[]; playerUrl: string; fetchedAt: number } | null = null;

async function fetchYouTubeVisitorData(videoId: string): Promise<string> {
  if (cachedVisitorData && cachedVisitorData.value && Date.now() - cachedVisitorData.fetchedAt < 30 * 60 * 1000) {
    return cachedVisitorData.value;
  }
  try {
    const res = await fetch(`https://www.youtube.com/embed/${videoId}`, {
      headers: {
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36',
      },
      signal: AbortSignal.timeout(4500),
    });
    if (!res.ok) return cachedVisitorData?.value || '';
    const html = await res.text();
    const m = html.match(/"VISITOR_DATA"\s*:\s*"([^"]+)"/) || html.match(/"visitorData"\s*:\s*"([^"]+)"/);
    const val = m?.[1] || '';
    if (val) {
      cachedVisitorData = { value: val, fetchedAt: Date.now() };
    }
    return val || cachedVisitorData?.value || '';
  } catch {
    return cachedVisitorData?.value || '';
  }
}

function applyCipherOps(sig: string, ops: CipherOp[]): string {
  const arr = sig.split('');
  for (const step of ops) {
    if (step.op === 'reverse') {
      arr.reverse();
    } else if (step.op === 'splice') {
      arr.splice(0, step.arg);
    } else if (step.op === 'swap' && arr.length > 0) {
      const idx = step.arg % arr.length;
      const tmp = arr[0];
      arr[0] = arr[idx];
      arr[idx] = tmp;
    }
  }
  return arr.join('');
}

async function ensureYouTubeCipherOps(videoId?: string): Promise<CipherOp[]> {
  if (cachedCipherOps && Date.now() - cachedCipherOps.fetchedAt < 6 * 60 * 60 * 1000) {
    return cachedCipherOps.ops;
  }
  try {
    const probeUrl = videoId
      ? `https://www.youtube.com/embed/${videoId}`
      : 'https://www.youtube.com/iframe_api';
    const pageRes = await fetch(probeUrl, {
      headers: { 'User-Agent': DESKTOP_CHROME_UA },
      signal: AbortSignal.timeout(4500),
    });
    if (!pageRes.ok) return cachedCipherOps?.ops || [];
    const pageHtml = await pageRes.text();
    const jsPathM = pageHtml.match(/(\/s\/player\/[A-Za-z0-9_-]+\/[^"'\s]+\.js)/);
    if (!jsPathM?.[1]) return cachedCipherOps?.ops || [];
    const playerUrl = `https://www.youtube.com${jsPathM[1]}`;
    const jsRes = await fetch(playerUrl, {
      headers: { 'User-Agent': DESKTOP_CHROME_UA },
      signal: AbortSignal.timeout(6500),
    });
    if (!jsRes.ok) return cachedCipherOps?.ops || [];
    const js = await jsRes.text();

    // Locate main decipher function body: x=x.split("");<helper>.<fn>(x,N);...return x.join("")
    const fnMatch = js.match(/=function\(([a-zA-Z0-9_$]+)\)\{\1=\1\.split\(""\);([\s\S]{10,450}?);return \1\.join\(""\)\}/);
    if (!fnMatch) return [];
    const body = fnMatch[2];
    const helperCalls = body.split(';').map((s) => s.trim()).filter(Boolean);
    const helperObjM = helperCalls[0]?.match(/^([a-zA-Z0-9_$]+)\./);
    if (!helperObjM?.[1]) return [];
    const helperName = helperObjM[1].replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const objDefM = js.match(new RegExp(`var ${helperName}=\\{([\\s\\S]{10,600}?)\\};`));
    if (!objDefM?.[1]) return [];
    const objBody = objDefM[1];

    const methodMap = new Map<string, 'reverse' | 'splice' | 'swap'>();
    const methodRegex = /([a-zA-Z0-9_$]+)\s*:\s*function\([^)]*\)\{([^}]+)\}/g;
    let mm: RegExpExecArray | null;
    while ((mm = methodRegex.exec(objBody)) !== null) {
      const mName = mm[1];
      const mBody = mm[2];
      if (mBody.includes('.reverse()')) methodMap.set(mName, 'reverse');
      else if (mBody.includes('.splice(')) methodMap.set(mName, 'splice');
      else if (mBody.includes('%')) methodMap.set(mName, 'swap');
    }

    const ops: CipherOp[] = [];
    for (const stmt of helperCalls) {
      const cm = stmt.match(/^[a-zA-Z0-9_$]+\.([a-zA-Z0-9_$]+)\([^,]+,\s*(\d+)\)/);
      if (!cm) continue;
      const opType = methodMap.get(cm[1]);
      if (opType) ops.push({ op: opType, arg: Number(cm[2]) || 0 });
    }
    if (ops.length > 0) {
      cachedCipherOps = { ops, playerUrl, fetchedAt: Date.now() };
      return ops;
    }
  } catch {}
  return cachedCipherOps?.ops || [];
}

function extractFormatStreamUrl(fmt: any, cipherOps: CipherOp[]): string {
  if (!fmt) return '';
  if (typeof fmt.url === 'string' && fmt.url.startsWith('http')) return fmt.url;
  const rawCipher = String(fmt.signatureCipher || fmt.cipher || '');
  if (!rawCipher) return '';
  try {
    const params = new URLSearchParams(rawCipher);
    const baseUrl = params.get('url');
    const sVal = params.get('s');
    const spKey = params.get('sp') || 'signature';
    if (!baseUrl || !baseUrl.startsWith('http')) return '';
    if (sVal && cipherOps.length > 0) {
      const decSig = applyCipherOps(sVal, cipherOps);
      const u = new URL(baseUrl);
      u.searchParams.set(spKey, decSig);
      return u.toString();
    }
    return sVal ? '' : baseUrl;
  } catch {
    return '';
  }
}

function extractYouTubeFormatHeight(f: any, fallbackHeight = 0): number {
  const standard = [2160, 1440, 1080, 720, 480, 360, 240, 144];
  const qLabel = String(f?.qualityLabel || '');
  const m = qLabel.match(/(\d{3,4})p/i);
  if (m) {
    const parsed = Number(m[1]) || 0;
    const hit = standard.find((sh) => Math.abs(parsed - sh) <= 10);
    if (hit) return hit;
  }
  const w = Number(f?.width) || 0;
  const rawH = Number(f?.height) || 0;
  const base = w > 0 && rawH > 0 ? Math.min(w, rawH) : rawH > 0 ? rawH : fallbackHeight;
  const snapped = standard.find((sh) => Math.abs(base - sh) <= 24);
  return snapped || base;
}

async function resolveYouTubeViaInnerTube(
  videoId: string,
  originalUrl: string
): Promise<MediaInfoResult | null> {
  const visitorData = await fetchYouTubeVisitorData(videoId);
  const clientConfigs = [
    {
      ua: 'com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip',
      client: {
        clientName: 'ANDROID_VR',
        clientVersion: '1.71.26',
        deviceMake: 'Oculus',
        deviceModel: 'Quest 3',
        androidSdkVersion: 32,
        osName: 'Android',
        osVersion: '12L',
        hl: 'en',
        gl: 'US',
        ...(visitorData ? { visitorData } : {}),
      },
    },
    {
      ua: 'com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip',
      client: {
        clientName: 'ANDROID_VR',
        clientVersion: '1.65.10',
        deviceMake: 'Oculus',
        deviceModel: 'Quest 3',
        androidSdkVersion: 32,
        osName: 'Android',
        osVersion: '12L',
        hl: 'en',
        gl: 'US',
        ...(visitorData ? { visitorData } : {}),
      },
    },
    {
      ua: INNERTUBE_VR_UA,
      client: {
        clientName: 'ANDROID_VR',
        clientVersion: '1.60.19',
        deviceMake: 'Oculus',
        deviceModel: 'Quest 3',
        androidSdkVersion: 32,
        osName: 'Android',
        osVersion: '12L',
        hl: 'en',
        gl: 'US',
        ...(visitorData ? { visitorData } : {}),
      },
    },
    {
      ua: INNERTUBE_ANDROID_UA,
      client: {
        clientName: 'ANDROID',
        clientVersion: '20.10.38',
        androidSdkVersion: 34,
        osName: 'Android',
        osVersion: '14',
        hl: 'en',
        gl: 'US',
        ...(visitorData ? { visitorData } : {}),
      },
    },
    {
      ua: INNERTUBE_IOS_UA,
      client: {
        clientName: 'IOS',
        clientVersion: '20.10.4',
        deviceMake: 'Apple',
        deviceModel: 'iPhone16,2',
        osVersion: '18.3.2.22D82',
        hl: 'en',
        gl: 'US',
        ...(visitorData ? { visitorData } : {}),
      },
    },
    {
      ua: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15',
      client: {
        clientName: 'VISIONOS',
        clientVersion: '0.1',
        deviceMake: 'Apple',
        deviceModel: 'RealityDevice14,1',
        osName: 'visionOS',
        osVersion: '1.3.21O771',
        hl: 'en',
        gl: 'US',
        ...(visitorData ? { visitorData } : {}),
      },
    },
    {
      ua: 'Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version',
      client: {
        clientName: 'TVHTML5',
        clientVersion: '7.20250101.18.00',
        osName: 'Linux',
        osVersion: '',
        hl: 'en',
        gl: 'US',
        ...(visitorData ? { visitorData } : {}),
      },
    },
    {
      ua: INNERTUBE_ANDROID_MUSIC_UA,
      client: {
        clientName: 'ANDROID_MUSIC',
        clientVersion: '7.29.52',
        androidSdkVersion: 34,
        osName: 'Android',
        osVersion: '14',
        hl: 'en',
        gl: 'US',
        ...(visitorData ? { visitorData } : {}),
      },
    },
  ];

  // Probe all InnerTube clients in parallel for drastically faster resolution
  const probeResults = await Promise.allSettled(
    clientConfigs.map(async (cfg) => {
      const headers: Record<string, string> = {
        'Content-Type': 'application/json',
        'User-Agent': cfg.ua,
      };
      if (visitorData) headers['X-Goog-Visitor-Id'] = visitorData;
      const res = await fetch('https://www.youtube.com/youtubei/v1/player?prettyPrint=false', {
        method: 'POST',
        headers,
        body: JSON.stringify({
          videoId,
          contentCheckOk: true,
          racyCheckOk: true,
          context: { client: cfg.client },
        }),
        signal: AbortSignal.timeout(5500),
      });
      if (!res.ok) return null;
      const data: any = await res.json();
      if (data?.playabilityStatus?.status !== 'OK' || !data?.streamingData) return null;
      return { cfg, data };
    })
  );

  let fallbackHlsInfo: MediaInfoResult | null = null;
  let cipherOps: CipherOp[] | null = null;
  const collectedResults: MediaInfoResult[] = [];

  for (const r of probeResults) {
    if (r.status !== 'fulfilled' || !r.value) continue;
    const { cfg, data } = r.value;
    try {
      const details = data.videoDetails || {};
      const durSec = Number(details.lengthSeconds) || 120;
      const thumbs: any[] = details.thumbnail?.thumbnails || [];
      const thumb =
        thumbs[thumbs.length - 1]?.url || `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;

      const hlsManifestUrl = String(data.streamingData.hlsManifestUrl || '');
      if (hlsManifestUrl && !fallbackHlsInfo) {
        fallbackHlsInfo = {
          url: originalUrl,
          title: String(details.title || 'YouTube Video'),
          author: String(details.author || 'YouTube'),
          duration: formatDuration(durSec),
          durationSec: durSec,
          thumbnail: thumb,
          platformAr: 'يوتيوب',
          platformEn: 'YouTube',
          engine: 'innertube',
          videoOptions: [],
          audioOptions: defaultAudioOptions(durSec),
          fallbackStreamUrl: hlsManifestUrl,
          fallbackAudioUrl: hlsManifestUrl,
          embedUrl: `https://www.youtube-nocookie.com/embed/${videoId}?rel=0&playsinline=1`,
          userAgent: cfg.ua,
        };
      }

      const rawProg = data.streamingData.formats || [];
      const rawAdap = data.streamingData.adaptiveFormats || [];
      const needsCipher = [...rawProg, ...rawAdap].some(
        (f: any) => !f?.url && (f?.signatureCipher || f?.cipher)
      );
      if (needsCipher && cipherOps === null) {
        cipherOps = await ensureYouTubeCipherOps(videoId);
      }
      const activeCipherOps = cipherOps || [];

      const progFormats: any[] = rawProg
        .map((f: any) => ({ ...f, resolvedUrl: extractFormatStreamUrl(f, activeCipherOps) }))
        .filter((f: any) => f.resolvedUrl && String(f.mimeType || '').includes('video/mp4'));

      const adapFormats: any[] = rawAdap
        .map((f: any) => ({ ...f, resolvedUrl: extractFormatStreamUrl(f, activeCipherOps) }))
        .filter((f: any) => Boolean(f.resolvedUrl));

      const preferArabic = hasArabicText(details.title);
      let bestMp4Audio =
        adapFormats
          .filter((f: any) => String(f.mimeType || '').startsWith('audio/mp4'))
          .sort(
            (a: any, b: any) =>
              scoreYouTubeAudioTrack(b, b.resolvedUrl, preferArabic) -
              scoreYouTubeAudioTrack(a, a.resolvedUrl, preferArabic)
          )[0] || null;
      let bestOtherAudio =
        adapFormats
          .filter((f: any) => String(f.mimeType || '').startsWith('audio/') && !String(f.mimeType || '').startsWith('audio/mp4'))
          .sort(
            (a: any, b: any) =>
              scoreYouTubeAudioTrack(b, b.resolvedUrl, preferArabic) -
              scoreYouTubeAudioTrack(a, a.resolvedUrl, preferArabic)
          )[0] || null;
      let bestProg =
        [...progFormats].sort(
          (a: any, b: any) =>
            scoreYouTubeAudioTrack(b, b.resolvedUrl, preferArabic) -
            scoreYouTubeAudioTrack(a, a.resolvedUrl, preferArabic)
        )[0] || null;
      const usedUa = cfg.ua;

      // Verify candidate audio & progressive streams in parallel
      let bestMp4AudioSize = Number(bestMp4Audio?.contentLength) || 0;
      let bestMp4AudioUa = usedUa;
      let bestOtherAudioSize = Number(bestOtherAudio?.contentLength) || 0;
      let bestProgSize = Number(bestProg?.contentLength) || 0;
      let bestProgUa = usedUa;
      await Promise.all([
        (async () => {
          if (bestMp4Audio) {
            const chk = await verifyStreamReachable(bestMp4Audio.resolvedUrl, bestMp4AudioSize, durSec, usedUa);
            if (!chk.ok) bestMp4Audio = null;
            else {
              if (chk.size && chk.size > bestMp4AudioSize) bestMp4AudioSize = chk.size;
              if (chk.ua) bestMp4AudioUa = chk.ua;
            }
          }
        })(),
        (async () => {
          if (bestOtherAudio) {
            const chk = await verifyStreamReachable(bestOtherAudio.resolvedUrl, bestOtherAudioSize, durSec, usedUa);
            if (!chk.ok) bestOtherAudio = null;
            else if (chk.size && chk.size > bestOtherAudioSize) bestOtherAudioSize = chk.size;
          }
        })(),
        (async () => {
          if (bestProg) {
            const chk = await verifyStreamReachable(bestProg.resolvedUrl, bestProgSize, durSec, usedUa);
            if (!chk.ok) bestProg = null;
            else {
              if (chk.size && chk.size > bestProgSize) bestProgSize = chk.size;
              if (chk.ua) bestProgUa = chk.ua;
            }
          }
        })(),
      ]);

      const bestAudio = bestMp4Audio || bestOtherAudio;
      const videoOptions: FormatOption[] = [];
      const seenHeights = new Set<number>();

      if (bestMp4Audio) {
        const h264Adaptive = adapFormats
          .filter(
            (f: any) =>
              String(f.mimeType || '').startsWith('video/mp4') &&
              (String(f.mimeType).includes('avc1') || String(f.mimeType).includes('mp4v'))
          )
          .sort((a: any, b: any) => {
            const ta = extractYouTubeFormatHeight(a, 0);
            const tb = extractYouTubeFormatHeight(b, 0);
            return (
              tb - ta ||
              (Number(b.fps) || 0) - (Number(a.fps) || 0) ||
              (Number(b.bitrate) || 0) - (Number(a.bitrate) || 0)
            );
          });

        // Group up to 3 best H.264 adaptive candidates per target height and verify health past 1 MB in parallel
        const allowedHeights = [2160, 1440, 1080, 720, 480, 360, 240, 144];
        const candidatesByHeight = new Map<number, any[]>();
        for (const f of h264Adaptive) {
          const h = extractYouTubeFormatHeight(f, 0);
          if (!allowedHeights.includes(h) || !f.resolvedUrl) continue;
          const list = candidatesByHeight.get(h) || [];
          if (list.length < 3) {
            list.push(f);
            candidatesByHeight.set(h, list);
          }
        }

        const verifiedByHeight = await Promise.all(
          Array.from(candidatesByHeight.entries()).map(async ([h, list]) => {
            for (const cand of list) {
              const declaredBytes = Number(cand.contentLength) || 0;
              const chk = await verifyStreamReachable(cand.resolvedUrl, declaredBytes, durSec, usedUa);
              if (chk.ok) {
                const vBytes = chk.size && chk.size > 0 ? chk.size : declaredBytes;
                const totalBytes = vBytes > 0 ? vBytes + bestMp4AudioSize : 0;
                return {
                  height: h,
                  format: cand,
                  totalBytes,
                  ua: chk.ua || usedUa,
                };
              }
            }
            return null;
          })
        );

        for (const item of verifiedByHeight) {
          if (!item) continue;
          const h = item.height;
          seenHeights.add(h);
          videoOptions.push({
            key: String(h),
            labelAr: h >= 1080 ? `${h}p (Full HD)` : h === 720 ? `${h}p (HD)` : `${h}p`,
            labelEn: h >= 1080 ? `${h}p (Full HD)` : h === 720 ? `${h}p (HD)` : `${h}p`,
            descAr: h >= 720 ? 'MP4 · عالي الوضوح' : 'MP4 · موفر للبيانات',
            descEn: h >= 720 ? 'MP4 · High Definition' : 'MP4 · Data Saver',
            sizeText: item.totalBytes > 0 ? formatBytes(item.totalBytes, true) : '—',
            sizeBytes: item.totalBytes > 0 ? item.totalBytes : undefined,
            height: h,
            directUrl: item.format.resolvedUrl,
            audioUrl: bestMp4Audio.resolvedUrl,
            userAgent: item.ua,
            audioUserAgent: bestMp4AudioUa,
          });
        }
      }

      if (bestProg) {
        const ph = extractYouTubeFormatHeight(bestProg, 360);
        const progBytes = bestProgSize;
        if (!seenHeights.has(ph)) {
          seenHeights.add(ph);
          videoOptions.push({
            key: String(ph),
            labelAr: `${ph}p (MP4 مباشر)`,
            labelEn: `${ph}p (Direct MP4)`,
            descAr: 'MP4 · صوت وصورة مدمجين',
            descEn: 'MP4 · Video + Audio',
            sizeText: progBytes > 0 ? formatBytes(progBytes, true) : '—',
            sizeBytes: progBytes > 0 ? progBytes : undefined,
            height: ph,
            directUrl: bestProg.resolvedUrl,
            userAgent: bestProgUa,
          });
        }
      }

      if (videoOptions.length === 0 && !bestAudio) continue;

      videoOptions.sort((a, b) => (b.height || 0) - (a.height || 0));
      const top = videoOptions[0];
      const finalOptions: FormatOption[] = top
        ? [
            {
              key: 'best',
              labelAr: `أفضل جودة متاحة (${top.height || 360}p)`,
              labelEn: `Best Available (${top.height || 360}p)`,
              descAr: top.descAr,
              descEn: top.descEn,
              sizeText: top.sizeText,
              sizeBytes: top.sizeBytes,
              height: top.height,
              directUrl: top.directUrl,
              audioUrl: top.audioUrl,
              userAgent: top.userAgent || usedUa,
              audioUserAgent: top.audioUserAgent,
            },
            ...videoOptions,
          ]
        : [];

      const audioBytes = Number(bestAudio?.contentLength) || undefined;
      const result: MediaInfoResult = {
        url: originalUrl,
        title: String(details.title || 'YouTube Video'),
        author: String(details.author || 'YouTube'),
        duration: formatDuration(durSec),
        durationSec: durSec,
        thumbnail: thumb,
        platformAr: 'يوتيوب',
        platformEn: 'YouTube',
        engine: 'innertube',
        videoOptions: finalOptions,
        audioOptions: defaultAudioOptions(durSec, audioBytes),
        fallbackStreamUrl: bestProg?.resolvedUrl || top?.directUrl || hlsManifestUrl || undefined,
        fallbackAudioUrl: bestAudio?.resolvedUrl || hlsManifestUrl || bestProg?.resolvedUrl,
        previewUrl: bestProg?.resolvedUrl || top?.directUrl,
        embedUrl: `https://www.youtube-nocookie.com/embed/${videoId}?rel=0&playsinline=1`,
        userAgent: usedUa,
      };
      collectedResults.push(result);
      // Fast return only when a client already verified >= 4 distinct real heights including >= 720p
      if (videoOptions.length >= 4 && (top?.height || 0) >= 720) {
        return result;
      }
    } catch {}
  }

  if (collectedResults.length > 0) {
    collectedResults.sort((a, b) => {
      const ca = a.videoOptions.filter((v) => v.key !== 'best').length;
      const cb = b.videoOptions.filter((v) => v.key !== 'best').length;
      return cb - ca;
    });
    const base = collectedResults[0];
    const mergedByHeight = new Map<number, FormatOption>();
    for (const res of collectedResults) {
      for (const vo of res.videoOptions) {
        if (vo.key === 'best' || !vo.height) continue;
        const existing = mergedByHeight.get(vo.height);
        if (!existing || (vo.audioUrl && !existing.audioUrl)) {
          mergedByHeight.set(vo.height, vo);
        }
      }
    }
    if (mergedByHeight.size > 0) {
      const sorted = Array.from(mergedByHeight.values()).sort((a, b) => (b.height || 0) - (a.height || 0));
      const top = sorted[0];
      base.videoOptions = [
        {
          key: 'best',
          labelAr: `أفضل جودة متاحة (${top.height || 360}p)`,
          labelEn: `Best Available (${top.height || 360}p)`,
          descAr: top.descAr,
          descEn: top.descEn,
          sizeText: top.sizeText,
          sizeBytes: top.sizeBytes,
          height: top.height,
          directUrl: top.directUrl,
          audioUrl: top.audioUrl,
          userAgent: top.userAgent || base.userAgent,
          audioUserAgent: top.audioUserAgent,
        },
        ...sorted,
      ];
      if (!base.fallbackStreamUrl) base.fallbackStreamUrl = top.directUrl;
      if (!base.previewUrl) base.previewUrl = top.directUrl;
    }
    return base;
  }
  return fallbackHlsInfo;
}

async function resolveYouTubePost(targetUrl: string): Promise<MediaInfoResult | null> {
  try {
    const res = await fetch(targetUrl, {
      headers: {
        'User-Agent': DESKTOP_CHROME_UA,
        'Accept-Language': 'en-US,en;q=0.9,ar;q=0.8',
        Cookie: 'CONSENT=YES+cb; SOCS=CAI;',
      },
      signal: AbortSignal.timeout(9000),
    });
    if (!res.ok) return null;
    const html = await res.text();

    let ytData: any = null;
    const initM = html.match(/var\s+ytInitialData\s*=\s*(\{[\s\S]*?\});\s*<\/script>/) ||
      html.match(/ytInitialData\s*=\s*(\{[\s\S]*?\});/);
    if (initM?.[1]) {
      try {
        ytData = JSON.parse(initM[1]);
      } catch {}
    }

    const foundPostImages: string[] = [];
    let attachedVideoId = '';
    let postText = '';
    let postAuthor = '';

    const upgradeYtImgUrl = (u: string) =>
      u.replace(/=s\d+[^?#]*/i, '=s0').replace(/=w\d+-h\d+[^?#]*/i, '=s0');

    const pushPostImage = (u?: string) => {
      if (!u || !u.startsWith('http')) return;
      if (u.includes('yt_1200') || u.includes('/favicon') || u.includes('default_profile')) return;
      if (/=s(?:48|64|88|100|176)\b/i.test(u)) return; // Skip tiny channel avatars
      const hi = upgradeYtImgUrl(u);
      if (!foundPostImages.includes(hi)) foundPostImages.push(hi);
    };

    const collectFromNode = (node: any, depth = 0): void => {
      if (!node || typeof node !== 'object' || depth > 22) return;
      if (Array.isArray(node)) {
        for (const el of node) collectFromNode(el, depth + 1);
        return;
      }
      if (node.backstagePostRenderer || node.sharedPostRenderer) {
        const post = node.backstagePostRenderer || node.sharedPostRenderer;
        if (!postAuthor && post?.authorText?.runs?.[0]?.text) {
          postAuthor = String(post.authorText.runs[0].text);
        }
        if (!postText && Array.isArray(post?.contentText?.runs)) {
          postText = post.contentText.runs.map((r: any) => r?.text || '').join('').trim();
        }
        const att = post?.backstageAttachment;
        if (att?.backstageImageRenderer?.image?.thumbnails) {
          const thumbs = att.backstageImageRenderer.image.thumbnails;
          pushPostImage(thumbs[thumbs.length - 1]?.url);
        }
        if (Array.isArray(att?.postMultiImageRenderer?.images)) {
          for (const im of att.postMultiImageRenderer.images) {
            const thumbs = im?.backstageImageRenderer?.image?.thumbnails;
            if (Array.isArray(thumbs) && thumbs.length > 0) {
              pushPostImage(thumbs[thumbs.length - 1]?.url);
            }
          }
        }
        if (!attachedVideoId && att?.videoRenderer?.videoId) {
          attachedVideoId = String(att.videoRenderer.videoId);
        }
        return;
      }
      for (const k of Object.keys(node)) {
        if (k === 'authorThumbnail' || k === 'channelThumbnail' || k === 'topbar') continue;
        collectFromNode(node[k], depth + 1);
      }
    };

    if (ytData) collectFromNode(ytData, 0);

    // Fallback: regex backstageImageRenderer or yt3.googleusercontent.com high-res attachments
    if (foundPostImages.length === 0) {
      const imgRe = /"(?:url)"\s*:\s*"(https:\/\/(?:yt3\.googleusercontent\.com|yt3\.ggpht\.com)\/[^"]+)"/gi;
      let im: RegExpExecArray | null;
      while ((im = imgRe.exec(html)) !== null && foundPostImages.length < 10) {
        const u = unescapeSocialUrl(im[1]);
        if (!/=s(?:32|48|64|76|88|100|176)\b/.test(u) && !u.includes('ytc')) {
          pushPostImage(u);
        }
      }
    }

    const ogImg = html.match(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']/i)?.[1];
    if (foundPostImages.length === 0 && ogImg && !ogImg.includes('youtube_social_icon')) {
      pushPostImage(unescapeSocialUrl(decodeHtmlEntities(ogImg)));
    }

    const ogTitle = html.match(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']/i)?.[1];
    const ogDesc = html.match(/<meta[^>]+property=["']og:description["'][^>]+content=["']([^"']+)["']/i)?.[1];
    const title = (postText || decodeHtmlEntities(ogDesc || ogTitle || '') || 'YouTube Community Post').slice(0, 90);

    // If post has an attached video and no multiple images, resolve attached video + include images
    let baseVideoInfo: MediaInfoResult | null = null;
    if (attachedVideoId) {
      baseVideoInfo = await resolveYouTubeViaInnerTube(
        attachedVideoId,
        `https://www.youtube.com/watch?v=${attachedVideoId}`
      );
    }

    const imageOptions: FormatOption[] = [];
    const mediaItems: MediaCarouselItem[] = [];
    if (baseVideoInfo?.videoOptions?.length) {
      const vOpt = baseVideoInfo.videoOptions[0];
      if (vOpt.directUrl) {
        mediaItems.push(buildMediaItem(0, 'video', vOpt.directUrl, baseVideoInfo.thumbnail, baseVideoInfo.userAgent, vOpt.sizeBytes));
      }
    }

    if (foundPostImages.length > 0) {
      const sizes = await Promise.all(foundPostImages.slice(0, 8).map((u) => probeContentLength(u, DESKTOP_CHROME_UA)));
      foundPostImages.forEach((u, i) => {
        imageOptions.push(buildImageOption(i, foundPostImages.length, u, DESKTOP_CHROME_UA, sizes[i]));
        mediaItems.push(buildMediaItem(mediaItems.length, 'image', u, u, DESKTOP_CHROME_UA, sizes[i]));
      });
    }

    if (imageOptions.length === 0 && (!baseVideoInfo || baseVideoInfo.videoOptions.length === 0)) {
      return null;
    }

    if (baseVideoInfo && baseVideoInfo.videoOptions.length > 0) {
      return {
        ...baseVideoInfo,
        url: targetUrl,
        title: postText ? title : baseVideoInfo.title,
        imageOptions: imageOptions.length > 0 ? imageOptions : undefined,
        mediaItems: mediaItems.length > 0 ? mediaItems : undefined,
      };
    }

    return {
      url: targetUrl,
      title,
      author: postAuthor || 'YouTube',
      duration: '—',
      durationSec: 0,
      thumbnail: foundPostImages[0] || '',
      platformAr: 'منشور يوتيوب',
      platformEn: 'YouTube Post',
      engine: 'youtube-post',
      isPhotoPost: true,
      videoOptions: [],
      audioOptions: [],
      imageOptions,
      mediaItems,
      fallbackStreamUrl: foundPostImages[0],
    };
  } catch {
    return null;
  }
}

const DESKTOP_CHROME_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36';
const MOBILE_CHROME_UA =
  'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36';
const FB_EXTERNAL_HIT_UA =
  'facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)';
const GOOGLEBOT_UA =
  'Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)';

function unescapeSocialUrl(raw?: string | null): string {
  if (!raw) return '';
  return raw
    .replace(/\\u([0-9a-fA-F]{4})/g, (_m, hex) => String.fromCharCode(parseInt(hex, 16)))
    .replace(/\\\//g, '/')
    .replace(/\\"/g, '"')
    .replace(/&amp;/g, '&')
    .replace(/&#x3A;/gi, ':')
    .replace(/&#x2F;/gi, '/')
    .trim();
}

function decodeHtmlEntities(raw?: string | null): string {
  if (!raw) return '';
  return raw
    .replace(/&#x([0-9a-fA-F]+);/g, (_m, h) => String.fromCodePoint(parseInt(h, 16)))
    .replace(/&#(\d+);/g, (_m, d) => String.fromCodePoint(parseInt(d, 10)))
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#039;/g, "'");
}

function unwrapFacebookLoginNext(rawUrl?: string | null): string | null {
  if (!rawUrl) return null;
  try {
    const u = new URL(rawUrl);
    if (
      (/(?:facebook\.com|instagram\.com|threads\.net|threads\.com)$/i.test(u.hostname)) &&
      u.pathname.includes('/login')
    ) {
      const next = u.searchParams.get('next');
      if (next && next.startsWith('http')) return next;
    }
  } catch {}
  return null;
}

async function fetchHtmlWithCookies(
  targetUrl: string,
  ua: string,
  referer?: string
): Promise<{ html: string; finalUrl: string; loginNextUrl?: string } | null> {
  const cookieJar = new Map<string, string>();
  let current = targetUrl;
  let loginNextUrl: string | undefined;

  for (let hop = 0; hop < 8; hop++) {
    const nextUnwrapped = unwrapFacebookLoginNext(current);
    if (nextUnwrapped) {
      loginNextUrl = nextUnwrapped;
    }
    const cookieHeader = Array.from(cookieJar.entries())
      .map(([k, v]) => `${k}=${v}`)
      .join('; ');
    const headers: Record<string, string> = {
      'User-Agent': ua,
      Accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8',
      'Accept-Language': 'en-US,en;q=0.9,ar;q=0.8',
      'Sec-Fetch-Dest': 'document',
      'Sec-Fetch-Mode': 'navigate',
      'Sec-Fetch-Site': referer ? 'same-origin' : 'none',
      'Sec-Fetch-User': '?1',
      'Upgrade-Insecure-Requests': '1',
    };
    if (referer) headers.Referer = referer;
    if (cookieHeader) headers.Cookie = cookieHeader;

    const res = await fetch(current, {
      headers,
      redirect: 'manual',
      signal: AbortSignal.timeout(10000),
    });

    const getSetCookie = (res.headers as any).getSetCookie?.() as string[] | undefined;
    const rawSetCookies = getSetCookie || (res.headers.get('set-cookie') ? [res.headers.get('set-cookie')!] : []);
    for (const sc of rawSetCookies) {
      const pair = sc.split(';')[0]?.trim();
      const eq = pair?.indexOf('=');
      if (pair && eq && eq > 0) {
        cookieJar.set(pair.slice(0, eq), pair.slice(eq + 1));
      }
    }

    if ([301, 302, 303, 307, 308].includes(res.status)) {
      const loc = res.headers.get('location');
      if (!loc) break;
      const nextHop = new URL(loc, current).toString();
      const unwrapped = unwrapFacebookLoginNext(nextHop);
      if (unwrapped) loginNextUrl = unwrapped;
      current = nextHop;
      continue;
    }

    if (!res.ok) return loginNextUrl ? { html: '', finalUrl: current, loginNextUrl } : null;
    const html = await res.text();
    return { html, finalUrl: current, loginNextUrl };
  }
  return loginNextUrl ? { html: '', finalUrl: current, loginNextUrl } : null;
}

function extractJsonStringValueByKey(src: string, keys: string[]): string {
  for (const key of keys) {
    const idx = src.indexOf(`"${key}"`);
    if (idx < 0) continue;
    let p = src.indexOf(':', idx + key.length + 2);
    if (p < 0) continue;
    p++;
    while (p < src.length && /\s/.test(src[p])) p++;
    if (p >= src.length || src[p] !== '"') continue;
    p++;
    let end = p;
    let escaped = false;
    while (end < src.length) {
      const ch = src[end];
      if (escaped) {
        escaped = false;
      } else if (ch === '\\') {
        escaped = true;
      } else if (ch === '"') {
        break;
      }
      end++;
    }
    if (end > p) {
      const raw = src.slice(p, end);
      try {
        return JSON.parse(`"${raw}"`);
      } catch {
        return unescapeSocialUrl(raw);
      }
    }
  }
  return '';
}

function parseFacebookDashManifest(html: string): {
  videoUrl?: string;
  audioUrl?: string;
  durationSec?: number;
  dashManifestUrl?: string;
} {
  let xml = extractJsonStringValueByKey(html, [
    'dash_manifest',
    'video_dash_manifest',
    'dash_manifest_xml_string',
    'manifest_xml',
  ]);
  if (!xml) {
    if ((html.includes('<MPD') || html.includes('\\u003CMPD') || html.includes('\\u003cMPD')) &&
      (html.includes('<BaseURL>') || html.includes('\\u003CBaseURL\\u003E') || html.includes('\\u003cBaseURL\\u003e'))) {
      xml = unescapeSocialUrl(html);
    }
  }

  let bestAvcVideo: { url: string; score: number } | null = null;
  let bestAnyVideo: { url: string; score: number } | null = null;
  let bestAudio: { url: string; score: number } | null = null;
  let durationSec = 0;

  if (xml && xml.includes('<BaseURL>')) {
    const durM = xml.match(/mediaPresentationDuration="PT(?:(\d+)H)?(?:(\d+)M)?([\d.]+)S"/i);
    if (durM) {
      durationSec = Math.round(
        (Number(durM[1] || 0) * 3600) +
        (Number(durM[2] || 0) * 60) +
        (Number(durM[3] || 0))
      );
    }

    const adaptSets = Array.from(xml.matchAll(/<AdaptationSet\b([^>]*)>([\s\S]*?)<\/AdaptationSet>/gi));
    for (const aset of adaptSets) {
      const asetAttrs = aset[1] || '';
      const asetBody = aset[2] || '';
      const isAudioSet = /contentType=["']audio["']|mimeType=["']audio\//i.test(asetAttrs);
      const isVideoSet = /contentType=["']video["']|mimeType=["']video\//i.test(asetAttrs);

      const reps = Array.from(asetBody.matchAll(/<Representation\b([^>]*)>([\s\S]*?)<\/Representation>/gi));
      for (const rep of reps) {
        const repAttrs = rep[1] || '';
        const repBody = rep[2] || '';
        const baseMatch = repBody.match(/<BaseURL>([^<]+)<\/BaseURL>/i);
        if (!baseMatch?.[1]) continue;
        const baseUrl = decodeHtmlEntities(unescapeSocialUrl(baseMatch[1]));
        if (!baseUrl.startsWith('http')) continue;

        const bw = Number(repAttrs.match(/bandwidth=["'](\d+)["']/i)?.[1] || 0);
        const height = Number(repAttrs.match(/height=["'](\d+)["']/i)?.[1] || 0);
        const codecs = repAttrs.match(/codecs=["']([^"']+)["']/i)?.[1] || '';
        const mime = repAttrs.match(/mimeType=["']([^"']+)["']/i)?.[1] || '';

        const repIsAudio = isAudioSet || /audio\//i.test(mime) || /mp4a|opus/i.test(codecs);
        const repIsVideo = isVideoSet || /video\//i.test(mime) || /avc1|av01|vp0?9|hev1|hvc1/i.test(codecs);

        if (repIsAudio && !repIsVideo) {
          const asetLower = `${asetAttrs} ${asetBody}`.toLowerCase();
          let roleBonus = 0;
          if (asetLower.includes('value="main"') || asetLower.includes('original')) {
            roleBonus = 100_000_000;
          } else if (asetLower.includes('value="dub"') || asetLower.includes('dubbed') || asetLower.includes('auto-dub')) {
            roleBonus = -100_000_000;
          } else if (asetLower.includes('value="description"') || asetLower.includes('value="commentary"')) {
            roleBonus = -50_000_000;
          }
          const audioScore = roleBonus + (/mp4a/i.test(codecs) ? 10_000_000 : 0) + Math.min(bw, 9_999_999);
          if (!bestAudio || audioScore > bestAudio.score) {
            bestAudio = { url: baseUrl, score: audioScore };
          }
        } else if (repIsVideo) {
          const frMatch = repAttrs.match(/frameRate=["']([\d./]+)["']/i)?.[1] || '';
          let fps = 0;
          if (frMatch) {
            if (frMatch.includes('/')) {
              const [num, den] = frMatch.split('/').map(Number);
              if (den > 0) fps = Math.round(num / den);
            } else {
              fps = Math.round(Number(frMatch) || 0);
            }
          }
          const score = height * 100_000_000 + fps * 1_000_000 + bw;
          if (/avc1/i.test(codecs)) {
            if (!bestAvcVideo || score > bestAvcVideo.score) {
              bestAvcVideo = { url: baseUrl, score };
            }
          }
          if (!bestAnyVideo || score > bestAnyVideo.score) {
            bestAnyVideo = { url: baseUrl, score };
          }
        }
      }
    }
  }

  // Fallback for newer Facebook Relay JSON "representations": [{"base_url": "...", "mime_type": "...", ...}]
  if (!bestAvcVideo && !bestAnyVideo && html.includes('"base_url"')) {
    const baseMatches = Array.from(html.matchAll(/"base_url"\s*:\s*"([^"]+)"/gi));
    for (const bm of baseMatches) {
      const baseUrl = decodeHtmlEntities(unescapeSocialUrl(bm[1] || ''));
      if (!baseUrl.startsWith('http')) continue;
      const start = Math.max(0, (bm.index || 0) - 220);
      const end = Math.min(html.length, (bm.index || 0) + bm[0].length + 220);
      const ctx = html.slice(start, end);
      const mime = ctx.match(/"mime_type"\s*:\s*"([^"]+)"/i)?.[1] || '';
      const codecs = ctx.match(/"codecs"\s*:\s*"([^"]+)"/i)?.[1] || '';
      const bw = Number(ctx.match(/"bandwidth"\s*:\s*(\d+)/i)?.[1] || 0);
      const height = Number(ctx.match(/"height"\s*:\s*(\d+)/i)?.[1] || 0);

      const repIsAudio = /audio\//i.test(mime) || /mp4a|opus/i.test(codecs);
      const repIsVideo = /video\//i.test(mime) || /avc1|av01|vp0?9|hev1|hvc1/i.test(codecs);
      if (repIsAudio && !repIsVideo) {
        const audioScore = (/mp4a/i.test(codecs) ? 10_000_000 : 0) + bw;
        if (!bestAudio || audioScore > bestAudio.score) {
          bestAudio = { url: baseUrl, score: audioScore };
        }
      } else if (repIsVideo || (!mime && !codecs && /\.mp4/i.test(baseUrl))) {
        const score = height * 100_000 + bw;
        if (/avc1/i.test(codecs)) {
          if (!bestAvcVideo || score > bestAvcVideo.score) {
            bestAvcVideo = { url: baseUrl, score };
          }
        }
        if (!bestAnyVideo || score > bestAnyVideo.score) {
          bestAnyVideo = { url: baseUrl, score };
        }
      }
    }
  }

  const manifestUrlRaw = html.match(/"dash_manifest_url"\s*:\s*"([^"]+)"/i)?.[1];
  const dashManifestUrl = manifestUrlRaw ? decodeHtmlEntities(unescapeSocialUrl(manifestUrlRaw)) : undefined;

  const pickedVideo = bestAvcVideo || bestAnyVideo;
  return {
    videoUrl: pickedVideo?.url,
    audioUrl: bestAudio?.url,
    durationSec: durationSec > 0 ? durationSec : undefined,
    dashManifestUrl: dashManifestUrl?.startsWith('http') ? dashManifestUrl : undefined,
  };
}

function extractFacebookMediaFromHtml(html: string): {
  hdUrl?: string;
  sdUrl?: string;
  audioUrl?: string;
  dashManifestUrl?: string;
  images?: string[];
  title?: string;
  thumbnail?: string;
  durationSec?: number;
} {
  const hdPatterns = [
    /"browser_native_hd_url"\s*:\s*"([^"]+)"/i,
    /"playable_url_quality_hd"\s*:\s*"([^"]+)"/i,
    /"hd_src_no_ratelimit"\s*:\s*"([^"]+)"/i,
    /"hd_src"\s*:\s*"([^"]+)"/i,
  ];
  const sdPatterns = [
    /"browser_native_sd_url"\s*:\s*"([^"]+)"/i,
    /"playable_url"\s*:\s*"([^"]+)"/i,
    /"sd_src_no_ratelimit"\s*:\s*"([^"]+)"/i,
    /"sd_src"\s*:\s*"([^"]+)"/i,
    /<meta[^>]+property=["']og:video(?::secure_url)?["'][^>]+content=["']([^"']+)["']/i,
    /<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:video(?::secure_url)?["']/i,
  ];

  let hdUrl = '';
  for (const re of hdPatterns) {
    const m = html.match(re);
    if (m?.[1]) {
      const cand = unescapeSocialUrl(m[1]);
      if (cand.startsWith('http')) {
        hdUrl = cand;
        break;
      }
    }
  }

  let sdUrl = '';
  for (const re of sdPatterns) {
    const m = html.match(re);
    if (m?.[1]) {
      const cand = unescapeSocialUrl(m[1]);
      if (cand.startsWith('http')) {
        sdUrl = cand;
        break;
      }
    }
  }

  // Modern Facebook GraphQL "progressive_urls" array (quality: HD / SD)
  if (!hdUrl || !sdUrl) {
    const progMatches = Array.from(html.matchAll(/"progressive_url"\s*:\s*"([^"]+)"/gi));
    for (const pm of progMatches) {
      const rawCand = pm[1];
      const cand = unescapeSocialUrl(rawCand);
      if (!cand.startsWith('http')) continue;
      const start = Math.max(0, (pm.index || 0) - 260);
      const end = Math.min(html.length, (pm.index || 0) + pm[0].length + 260);
      const ctx = html.slice(start, end);
      if (/"quality"\s*:\s*"HD"/i.test(ctx) || /"height"\s*:\s*(?:720|1080|1440|2160)/i.test(ctx)) {
        if (!hdUrl) hdUrl = cand;
      } else if (!sdUrl) {
        sdUrl = cand;
      }
    }
  }

  // mbasic.facebook.com video redirect link
  if (!hdUrl && !sdUrl) {
    const redirMatch = html.match(/\/video_redirect\/\?src=([^"'&<>\s]+)/i);
    if (redirMatch?.[1]) {
      try {
        const decoded = decodeURIComponent(decodeHtmlEntities(redirMatch[1]));
        if (decoded.startsWith('http')) sdUrl = decoded;
      } catch {}
    }
  }

  // Facebook DASH XML manifest (AdaptationSet-aware video + audio separation)
  const dash = parseFacebookDashManifest(html);
  let audioUrl = dash.audioUrl || '';
  if (!hdUrl && !sdUrl && dash.videoUrl) {
    sdUrl = dash.videoUrl;
  } else {
    // Only attach dash audio if video came from DASH
    if (hdUrl || sdUrl) audioUrl = '';
  }

  const msDurMatch = html.match(/"playable_duration_in_ms"\s*:\s*(\d+)/i);
  const durationSec = msDurMatch?.[1]
    ? Math.round(Number(msDurMatch[1]) / 1000)
    : dash.durationSec || 0;

  const ogTitle =
    html.match(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']/i)?.[1] ||
    html.match(/<meta[^>]+name=["']twitter:title["'][^>]+content=["']([^"']+)["']/i)?.[1] ||
    html.match(/<title>([^<]+)<\/title>/i)?.[1] ||
    '';
  const cleanTitle = decodeHtmlEntities(unescapeSocialUrl(ogTitle))
    .replace(/\s*\|\s*Facebook$/i, '')
    .trim();

  const ogThumb =
    html.match(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']/i)?.[1] ||
    html.match(/"preferred_thumbnail"\s*:\s*\{[^}]*"image"\s*:\s*\{\s*"uri"\s*:\s*"([^"]+)"/i)?.[1] ||
    '';
  const cleanThumb = unescapeSocialUrl(decodeHtmlEntities(ogThumb));

  // Extract Facebook photo posts / multi-photo albums ONLY when no video was found
  const images: string[] = [];
  const pushFbImage = (raw?: string) => {
    if (!raw) return;
    const u = unescapeSocialUrl(decodeHtmlEntities(raw));
    if (!u.startsWith('http')) return;
    const low = u.toLowerCase();
    if (
      low.includes('/rsrc.php') ||
      low.includes('static.xx.fbcdn') ||
      low.includes('emoji.php') ||
      low.includes('s32x32') ||
      low.includes('s40x40') ||
      low.includes('s48x48') ||
      low.includes('s60x60') ||
      low.includes('p50x50')
    ) {
      return;
    }
    const baseKey = u.split('?')[0];
    if (!images.some((existing) => existing.split('?')[0] === baseKey)) {
      images.push(u);
    }
  };

  if (!hdUrl && !sdUrl) {
    const fbImgPatterns = [
      /"photo_image"\s*:\s*\{[^}]*"uri"\s*:\s*"([^"]+)"/gi,
      /"viewer_image"\s*:\s*\{[^}]*"uri"\s*:\s*"([^"]+)"/gi,
      /"full_size_image"\s*:\s*\{[^}]*"uri"\s*:\s*"([^"]+)"/gi,
      /"image"\s*:\s*\{\s*"uri"\s*:\s*"(https:[^"]*fbcdn[^"]+)"/gi,
    ];
    for (const re of fbImgPatterns) {
      let im: RegExpExecArray | null;
      while ((im = re.exec(html)) !== null && images.length < 12) {
        pushFbImage(im[1]);
      }
    }
    if (images.length === 0 && cleanThumb.startsWith('http') && cleanThumb.includes('fbcdn')) {
      pushFbImage(cleanThumb);
    }
  }

  return {
    hdUrl: hdUrl || undefined,
    sdUrl: sdUrl || undefined,
    audioUrl: audioUrl || undefined,
    dashManifestUrl: dash.dashManifestUrl,
    images: images.length > 0 ? images : undefined,
    title: cleanTitle && !/^facebook$/i.test(cleanTitle) ? cleanTitle.slice(0, 90) : undefined,
    thumbnail: (cleanThumb.startsWith('http') ? cleanThumb : images[0]) || undefined,
    durationSec: durationSec > 0 ? durationSec : undefined,
  };
}

async function resolveFacebookDashUrl(extracted: ReturnType<typeof extractFacebookMediaFromHtml>): Promise<boolean> {
  if ((extracted.hdUrl || extracted.sdUrl) || !extracted.dashManifestUrl) return false;
  try {
    const mpdRes = await fetch(extracted.dashManifestUrl, {
      headers: { 'User-Agent': DESKTOP_CHROME_UA, Accept: 'application/dash+xml,application/xml,text/xml,*/*' },
      signal: AbortSignal.timeout(10000),
    });
    if (!mpdRes.ok) return false;
    const mpdXml = await mpdRes.text();
    const dash = parseFacebookDashManifest(mpdXml);
    if (dash.videoUrl) {
      extracted.sdUrl = dash.videoUrl;
      if (dash.audioUrl) extracted.audioUrl = dash.audioUrl;
      if (dash.durationSec && !extracted.durationSec) extracted.durationSec = dash.durationSec;
      return true;
    }
  } catch {}
  return false;
}

async function resolveFacebook(targetUrl: string): Promise<MediaInfoResult | null> {
  const candidates: Array<{ url: string; ua: string }> = [];
  const discoveredUrls: string[] = [targetUrl];
  let resolvedCanonical = targetUrl;

  const pushCandidate = (url: string, ua: string) => {
    if (url && url.startsWith('http')) {
      candidates.push({ url, ua });
    }
  };

  const enqueueDiscoveredUrl = (discovered: string) => {
    if (!discovered || !discovered.startsWith('http') || discovered.includes('/login')) return;
    if (!discoveredUrls.includes(discovered)) discoveredUrls.push(discovered);
    const isLikelyPhotoOnly = /photo\.php|\/photo\/|\/photos\//i.test(discovered) && !/\/(?:videos?|reel|watch)/i.test(discovered);
    if (!discovered.includes('plugins/') && !isLikelyPhotoOnly) {
      const plug = `https://www.facebook.com/plugins/video.php?href=${encodeURIComponent(discovered)}&show_text=0&width=560`;
      pushCandidate(plug, DESKTOP_CHROME_UA);
      pushCandidate(plug, FB_EXTERNAL_HIT_UA);
    }
    if (isLikelyPhotoOnly || /\/posts\//i.test(discovered)) {
      pushCandidate(discovered, FB_EXTERNAL_HIT_UA);
      pushCandidate(discovered, DESKTOP_CHROME_UA);
    }
    const idM = discovered.match(/(?:\/(?:videos?|reel|reels|stories)\/|story_fbid=|watch\/?\?v=)(\d{8,})/i);
    if (idM?.[1]) {
      const vid = idM[1];
      const watchPlug = `https://www.facebook.com/plugins/video.php?href=${encodeURIComponent(`https://www.facebook.com/watch/?v=${vid}`)}&show_text=0&width=560`;
      pushCandidate(watchPlug, DESKTOP_CHROME_UA);
      pushCandidate(`https://www.facebook.com/watch/?v=${vid}`, FB_EXTERNAL_HIT_UA);
      pushCandidate(`https://www.facebook.com/watch/?v=${vid}`, DESKTOP_CHROME_UA);
      pushCandidate(`https://www.facebook.com/reel/${vid}`, FB_EXTERNAL_HIT_UA);
      pushCandidate(`https://mbasic.facebook.com/watch/?v=${vid}`, MOBILE_CHROME_UA);
    }
  };

  const harvestHtmlHints = (html: string) => {
    if (!html) return;
    const ogUrl = html.match(/<meta[^>]+property=["']og:url["'][^>]+content=["']([^"']+)["']/i)?.[1];
    const canonicalTag = html.match(/<link[^>]+rel=["']canonical["'][^>]+href=["']([^"']+)["']/i)?.[1];
    const metaRefresh = html.match(/<meta[^>]+http-equiv=["']refresh["'][^>]+content=["'][^"']*url=([^"'\s>]+)/i)?.[1];
    for (const rawCanon of [ogUrl, canonicalTag, metaRefresh]) {
      const cleanCanon = unescapeSocialUrl(decodeHtmlEntities(rawCanon));
      if (cleanCanon.startsWith('http') && !cleanCanon.includes('/login')) {
        enqueueDiscoveredUrl(cleanCanon);
        if (resolvedCanonical === targetUrl || resolvedCanonical.includes('/share/') || resolvedCanonical.includes('/login')) {
          resolvedCanonical = cleanCanon;
        }
      }
    }
    const bodyIdMatch = html.match(
      /"(?:video_id|story_fbid|shareable_id)"\s*:\s*"(\d{8,})"|facebook\.com(?:\\)?\/(?:reel|videos)(?:\\)?\/(\d{8,})/i
    );
    const bodyVidId = bodyIdMatch?.[1] || bodyIdMatch?.[2];
    if (bodyVidId) {
      enqueueDiscoveredUrl(`https://www.facebook.com/watch/?v=${bodyVidId}`);
      enqueueDiscoveredUrl(`https://www.facebook.com/reel/${bodyVidId}`);
    }
  };

  // Tier 1: Try target URL with Desktop Chrome UA
  let fallbackPhotoCandidate: ReturnType<typeof extractFacebookMediaFromHtml> | null = null;
  try {
    const page1 = await fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA);
    if (page1) {
      if (page1.loginNextUrl) {
        enqueueDiscoveredUrl(page1.loginNextUrl);
        resolvedCanonical = page1.loginNextUrl;
      } else if (page1.finalUrl) {
        enqueueDiscoveredUrl(page1.finalUrl);
        resolvedCanonical = page1.finalUrl;
      }

      if (page1.html) {
        const direct = extractFacebookMediaFromHtml(page1.html);
        if (direct.hdUrl || direct.sdUrl || (await resolveFacebookDashUrl(direct))) {
          return await buildFacebookResult(targetUrl, direct);
        }
        if (direct.images && direct.images.length > 0) {
          fallbackPhotoCandidate = direct;
        }
        harvestHtmlHints(page1.html);
      }
    }
  } catch {}

  // Build prioritized fallbacks: plugins/video.php & facebookexternalhit (avoids login splash)
  const bestNonLoginUrl =
    discoveredUrls.find((u) => /\/(?:reel|videos|watch|photo|posts)/i.test(u) && !u.includes('/login')) ||
    (resolvedCanonical.includes('/login') ? targetUrl : resolvedCanonical);

  enqueueDiscoveredUrl(bestNonLoginUrl);
  pushCandidate(bestNonLoginUrl, FB_EXTERNAL_HIT_UA);
  if (bestNonLoginUrl !== targetUrl) {
    pushCandidate(targetUrl, FB_EXTERNAL_HIT_UA);
    pushCandidate(bestNonLoginUrl, DESKTOP_CHROME_UA);
  }

  try {
    const u = new URL(bestNonLoginUrl);
    if (!u.hostname.startsWith('mbasic.')) {
      u.hostname = 'mbasic.facebook.com';
      pushCandidate(u.toString(), MOBILE_CHROME_UA);
    }
  } catch {}

  const seen = new Set<string>();
  for (let i = 0; i < candidates.length && i < 24; i++) {
    const cand = candidates[i];
    const key = `${cand.ua}::${cand.url}`;
    if (seen.has(key)) continue;
    seen.add(key);
    try {
      const res = await fetchHtmlWithCookies(cand.url, cand.ua, 'https://www.facebook.com/');
      if (!res) continue;
      if (res.loginNextUrl) enqueueDiscoveredUrl(res.loginNextUrl);
      if (res.finalUrl) enqueueDiscoveredUrl(res.finalUrl);
      if (!res.html) continue;

      const extracted = extractFacebookMediaFromHtml(res.html);
      if (extracted.hdUrl || extracted.sdUrl || (await resolveFacebookDashUrl(extracted))) {
        return await buildFacebookResult(targetUrl, extracted);
      }
      if (extracted.images && extracted.images.length > (fallbackPhotoCandidate?.images?.length || 0)) {
        fallbackPhotoCandidate = extracted;
      }
      harvestHtmlHints(res.html);
    } catch {}
  }

  if (fallbackPhotoCandidate && fallbackPhotoCandidate.images?.length) {
    return await buildFacebookResult(targetUrl, fallbackPhotoCandidate);
  }

  return null;
}

async function buildFacebookResult(
  originalUrl: string,
  extracted: {
    hdUrl?: string;
    sdUrl?: string;
    audioUrl?: string;
    images?: string[];
    title?: string;
    thumbnail?: string;
    durationSec?: number;
  }
): Promise<MediaInfoResult> {
  const bestStream = extracted.hdUrl || extracted.sdUrl || '';
  const sdStream = extracted.sdUrl || extracted.hdUrl || '';
  const images = extracted.images || [];
  const [hdBytes, sdBytes, ...imgSizes] = await Promise.all([
    bestStream ? probeContentLength(bestStream, DESKTOP_CHROME_UA) : Promise.resolve(undefined),
    sdStream && sdStream !== bestStream ? probeContentLength(sdStream, DESKTOP_CHROME_UA) : Promise.resolve(undefined),
    ...images.slice(0, 8).map((u) => probeContentLength(u, DESKTOP_CHROME_UA)),
  ]);

  const videoOptions: FormatOption[] = [];
  const mediaItems: MediaCarouselItem[] = [];
  if (extracted.hdUrl) {
    videoOptions.push({
      key: 'best',
      labelAr: 'جودة عالية (HD · MP4)',
      labelEn: 'High Quality (HD · MP4)',
      descAr: 'MP4 · أعلى دقة من فيسبوك',
      descEn: 'MP4 · Facebook HD',
      sizeText: hdBytes ? formatBytes(hdBytes, true) : '—',
      sizeBytes: hdBytes,
      height: 1080,
      directUrl: extracted.hdUrl,
      audioUrl: extracted.audioUrl,
      userAgent: DESKTOP_CHROME_UA,
    });
  }
  if (extracted.sdUrl && extracted.sdUrl !== extracted.hdUrl) {
    videoOptions.push({
      key: extracted.hdUrl ? '480' : 'best',
      labelAr: extracted.hdUrl ? 'جودة قياسية (SD · MP4)' : 'أفضل جودة متاحة (MP4)',
      labelEn: extracted.hdUrl ? 'Standard Quality (SD · MP4)' : 'Best Available (MP4)',
      descAr: extracted.hdUrl ? 'MP4 · حجم أقل' : 'MP4 · حفظ مباشر',
      descEn: extracted.hdUrl ? 'MP4 · Compact Size' : 'MP4 · Direct Save',
      sizeText: sdBytes ? formatBytes(sdBytes, true) : '—',
      sizeBytes: sdBytes,
      height: 480,
      directUrl: extracted.sdUrl,
      audioUrl: extracted.audioUrl,
      userAgent: DESKTOP_CHROME_UA,
    });
  }
  if (bestStream) {
    mediaItems.push(buildMediaItem(0, 'video', bestStream, extracted.thumbnail || '', DESKTOP_CHROME_UA, hdBytes ?? sdBytes));
  }

  const imageOptions: FormatOption[] = [];
  images.forEach((imgUrl, idx) => {
    const b = idx < imgSizes.length ? imgSizes[idx] : undefined;
    imageOptions.push(buildImageOption(idx, images.length, imgUrl, DESKTOP_CHROME_UA, b));
    mediaItems.push(buildMediaItem(mediaItems.length, 'image', imgUrl, imgUrl, DESKTOP_CHROME_UA, b));
  });

  const isPhotoPost = videoOptions.length === 0 && imageOptions.length > 0;
  const durSec = extracted.durationSec || 0;
  const audioSrc = extracted.audioUrl || sdStream || undefined;
  return {
    url: originalUrl,
    title: extracted.title || (isPhotoPost ? 'Facebook Photo' : 'Facebook Video'),
    author: 'Facebook',
    duration: durSec > 0 ? formatDuration(durSec) : '—',
    durationSec: durSec,
    thumbnail: extracted.thumbnail || images[0] || '',
    platformAr: 'فيسبوك',
    platformEn: 'Facebook',
    engine: 'direct',
    isPhotoPost,
    videoOptions,
    audioOptions: videoOptions.length > 0 ? defaultAudioOptions(durSec) : [],
    imageOptions: imageOptions.length > 0 ? imageOptions : undefined,
    mediaItems: mediaItems.length > 0 ? mediaItems : undefined,
    fallbackStreamUrl: bestStream || images[0],
    fallbackAudioUrl: audioSrc,
    previewUrl: sdStream || undefined,
    userAgent: DESKTOP_CHROME_UA,
  };
}

async function resolveInstagram(targetUrl: string): Promise<MediaInfoResult | null> {
  try {
    let workingUrl = targetUrl;
    const htmls: string[] = [];

    const res1 = await fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA);
    if (res1?.loginNextUrl && !res1.loginNextUrl.includes('/login')) {
      workingUrl = res1.loginNextUrl;
    } else if (res1?.finalUrl && !res1.finalUrl.includes('/login')) {
      workingUrl = res1.finalUrl;
    }
    if (res1?.html) htmls.push(res1.html);

    const scMatch = workingUrl.match(/\/(reel|reels|p|tv)\/([A-Za-z0-9_-]+)/i) ||
      targetUrl.match(/\/(reel|reels|p|tv)\/([A-Za-z0-9_-]+)/i);

    if (scMatch) {
      const postKind = scMatch[1].toLowerCase() === 'reels' ? 'reel' : scMatch[1].toLowerCase();
      const postCode = scMatch[2];
      const canonicalIg = `https://www.instagram.com/${postKind}/${postCode}/`;

      // Instagram GraphQL public persisted query (handles carousels, photos, and videos cleanly)
      for (const docId of ['8845758582119845', '10015901848480474']) {
        try {
          const gRes = await fetch('https://www.instagram.com/graphql/query', {
            method: 'POST',
            headers: {
              'User-Agent': DESKTOP_CHROME_UA,
              'Content-Type': 'application/x-www-form-urlencoded',
              'X-IG-App-ID': '936619743392459',
              'X-Requested-With': 'XMLHttpRequest',
              Referer: canonicalIg,
            },
            body: new URLSearchParams({
              variables: JSON.stringify({ shortcode: postCode }),
              doc_id: docId,
            }).toString(),
            signal: AbortSignal.timeout(5500),
          });
          if (gRes.ok) {
            const gTxt = await gRes.text();
            if (
              gTxt &&
              (gTxt.includes('video_url') ||
                gTxt.includes('video_versions') ||
                gTxt.includes('display_url') ||
                gTxt.includes('edge_sidecar_to_children') ||
                gTxt.includes('carousel_media'))
            ) {
              htmls.unshift(gTxt);
              break;
            }
          }
        } catch {}
      }

      const embedEndpoints = [
        { url: `https://www.instagram.com/${postKind}/${postCode}/embed/captioned/`, ua: DESKTOP_CHROME_UA, ref: 'https://www.instagram.com/' },
        { url: `https://www.instagram.com/${postKind}/${postCode}/embed/captioned/`, ua: MOBILE_CHROME_UA, ref: 'https://www.instagram.com/' },
        { url: `https://www.instagram.com/${postKind}/${postCode}/embed/`, ua: DESKTOP_CHROME_UA, ref: 'https://www.instagram.com/' },
        { url: canonicalIg, ua: FB_EXTERNAL_HIT_UA, ref: 'https://www.instagram.com/' },
        { url: canonicalIg, ua: GOOGLEBOT_UA, ref: 'https://www.instagram.com/' },
      ];

      for (const ep of embedEndpoints) {
        try {
          const er = await fetchHtmlWithCookies(ep.url, ep.ua, ep.ref);
          if (er?.html) htmls.push(er.html);
        } catch {}
      }

      // VxInstagram fallback (clean OG video/image mirror)
      try {
        const vxRes = await fetchHtmlWithCookies(
          `https://www.vxinstagram.com/${postKind}/${postCode}/`,
          'TelegramBot (like TwitterBot)'
        );
        if (vxRes?.html) htmls.push(vxRes.html);
      } catch {}
    }

    for (const h of htmls) {
      const normalized = h.includes('\\"video_url\\"') || h.includes('\\"video_versions\\"') || h.includes('\\"display_url\\"')
        ? h.replace(/\\"/g, '"').replace(/\\\\\//g, '/')
        : h;

      const carouselItems: Array<{ type: 'image' | 'video'; url: string; thumb: string }> = [];
      const seenItemKeys = new Set<string>();
      const pushSlide = (type: 'image' | 'video', rawU?: string, rawThumb?: string) => {
        if (!rawU) return;
        const cleanU = unescapeSocialUrl(decodeHtmlEntities(rawU));
        if (!cleanU.startsWith('http')) return;
        if (type === 'image' && /\/s150x150\/|\/p150x150\/|44x44|static\.cdninstagram\.com\/rsrc/i.test(cleanU)) return;
        const baseKey = `${type}:${cleanU.split('?')[0]}`;
        if (seenItemKeys.has(baseKey)) return;
        seenItemKeys.add(baseKey);
        const cleanT = rawThumb ? unescapeSocialUrl(decodeHtmlEntities(rawThumb)) : cleanU;
        carouselItems.push({ type, url: cleanU, thumb: cleanT.startsWith('http') ? cleanT : cleanU });
      };

      // Parse GraphQL JSON if structured media object exists
      try {
        if (normalized.trim().startsWith('{')) {
          const parsedJson: any = JSON.parse(normalized);
          const mediaNode =
            parsedJson?.data?.xdt_shortcode_media ||
            parsedJson?.data?.shortcode_media ||
            parsedJson?.items?.[0];
          if (mediaNode) {
            const sidecar = mediaNode?.edge_sidecar_to_children?.edges;
            const cMedia = mediaNode?.carousel_media;
            if (Array.isArray(sidecar) && sidecar.length > 0) {
              for (const edge of sidecar) {
                const n = edge?.node;
                if (n?.is_video && n?.video_url) {
                  pushSlide('video', n.video_url, n.display_url);
                } else if (n?.display_url) {
                  pushSlide('image', n.display_url, n.display_url);
                }
              }
            } else if (Array.isArray(cMedia) && cMedia.length > 0) {
              for (const cm of cMedia) {
                const vv = Array.isArray(cm?.video_versions) ? cm.video_versions : [];
                const iv = Array.isArray(cm?.image_versions2?.candidates) ? cm.image_versions2.candidates : [];
                if (vv.length > 0) {
                  vv.sort((a: any, b: any) => (b.width || 0) * (b.height || 0) - (a.width || 0) * (a.height || 0));
                  pushSlide('video', vv[0]?.url, iv[0]?.url);
                } else if (iv.length > 0) {
                  iv.sort((a: any, b: any) => (b.width || 0) * (b.height || 0) - (a.width || 0) * (a.height || 0));
                  pushSlide('image', iv[0]?.url, iv[0]?.url);
                }
              }
            }
          }
        }
      } catch {}

      let cleanStream = '';
      let dashAudio = '';
      const rawMatch = normalized.match(
        /<meta[^>]+property=["']og:video(?::secure_url)?["'][^>]+content=["']([^"']+)["']|<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:video(?::secure_url)?["']|"playable_url_quality_hd"\s*:\s*"([^"]+)"|"playable_url"\s*:\s*"([^"]+)"|"video_url"\s*:\s*"([^"]+)"|"contentUrl"\s*:\s*"([^"]+)"|<video[^>]+src=["']([^"']+)["']/i
      );
      const rawCandidate =
        rawMatch?.[1] || rawMatch?.[2] || rawMatch?.[3] || rawMatch?.[4] || rawMatch?.[5] || rawMatch?.[6] || rawMatch?.[7];
      if (rawCandidate) {
        const c = unescapeSocialUrl(decodeHtmlEntities(rawCandidate));
        if (c.startsWith('http')) cleanStream = c;
      }

      if (!cleanStream && normalized.includes('"video_versions"')) {
        const vv = normalized.match(/"video_versions"\s*:\s*(\[[\s\S]*?\])/);
        if (vv?.[1]) {
          try {
            const parsed = JSON.parse(vv[1]);
            if (Array.isArray(parsed)) {
              parsed.sort((a: any, b: any) => (Number(b.width || 0) * Number(b.height || 0)) - (Number(a.width || 0) * Number(a.height || 0)));
              const u = parsed[0]?.url ? unescapeSocialUrl(parsed[0].url) : '';
              if (u.startsWith('http')) cleanStream = u;
            }
          } catch {}
        }
      }

      if (!cleanStream) {
        const dash = parseFacebookDashManifest(normalized);
        if (dash.videoUrl) {
          cleanStream = dash.videoUrl;
          dashAudio = dash.audioUrl || '';
        }
      }

      // Extract display_url / image_versions2 / og:image for photo posts or mixed carousels
      if (carouselItems.length === 0) {
        const dispRe = /"display_url"\s*:\s*"([^"]+)"/gi;
        let dm: RegExpExecArray | null;
        while ((dm = dispRe.exec(normalized)) !== null && carouselItems.length < 10) {
          const idx = dm.index || 0;
          const ctx = normalized.slice(Math.max(0, idx - 120), Math.min(normalized.length, idx + 220));
          if (!/"is_video"\s*:\s*true/i.test(ctx)) {
            pushSlide('image', dm[1]);
          }
        }
      }

      const thumbMatch = normalized.match(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']|"display_url"\s*:\s*"([^"]+)"|"thumbnail_src"\s*:\s*"([^"]+)"/i);
      const thumb = unescapeSocialUrl(decodeHtmlEntities(thumbMatch?.[1] || thumbMatch?.[2] || thumbMatch?.[3] || ''));
      if (carouselItems.length === 0 && !cleanStream && thumb.startsWith('http') && !/rsrc|static\.cdninstagram|s150x150/i.test(thumb)) {
        pushSlide('image', thumb, thumb);
      }

      const videoSlides = carouselItems.filter((c) => c.type === 'video');
      const imageSlides = carouselItems.filter((c) => c.type === 'image');
      if (!cleanStream && videoSlides.length > 0) {
        cleanStream = videoSlides[0].url;
      }

      if (!cleanStream && imageSlides.length === 0) continue;

      const size = cleanStream ? await probeContentLength(cleanStream, DESKTOP_CHROME_UA) : undefined;
      const titleMatch = normalized.match(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']|<meta[^>]+property=["']og:description["'][^>]+content=["']([^"']+)["']|<title>([^<]+)<\/title>/i);
      const jsonText = extractJsonStringValueByKey(normalized, ['text', 'caption']);
      const rawTitle = unescapeSocialUrl(
        decodeHtmlEntities(titleMatch?.[1] || titleMatch?.[2] || titleMatch?.[3] || jsonText || '')
      ).replace(/\\n/g, ' ').replace(/\s+/g, ' ').trim();
      const cleanTitle =
        rawTitle && !/^instagram$/i.test(rawTitle.trim()) && !/log in|sign up/i.test(rawTitle)
          ? rawTitle.replace(/\s*•\s*Instagram.*$/i, '').trim().slice(0, 85)
          : jsonText
            ? unescapeSocialUrl(jsonText).replace(/\\n/g, ' ').replace(/\s+/g, ' ').trim().slice(0, 85)
            : (cleanStream ? 'Instagram Video' : 'Instagram Photo');

      const jsonAuthor = extractJsonStringValueByKey(normalized, ['username']);
      const durM = normalized.match(/"video_duration"\s*:\s*([\d.]+)/);
      const durSec = durM ? Math.round(Number(durM[1])) : 0;

      const videoOptions: FormatOption[] = cleanStream
        ? [
            {
              key: 'best',
              labelAr: 'أفضل جودة متاحة (MP4)',
              labelEn: 'Best Available Quality (MP4)',
              descAr: 'MP4 · حفظ مباشر',
              descEn: 'MP4 · Direct Save',
              sizeText: size ? formatBytes(size, true) : '—',
              sizeBytes: size,
              directUrl: cleanStream,
              ...(dashAudio ? { audioUrl: dashAudio } : {}),
              userAgent: DESKTOP_CHROME_UA,
            },
          ]
        : [];

      const imageOptions: FormatOption[] = [];
      const mediaItems: MediaCarouselItem[] = [];
      if (carouselItems.length > 0) {
        const imgSizes = await Promise.all(
          imageSlides.slice(0, 8).map((s) => probeContentLength(s.url, DESKTOP_CHROME_UA))
        );
        let imgPtr = 0;
        for (const item of carouselItems) {
          if (item.type === 'image') {
            const b = imgPtr < imgSizes.length ? imgSizes[imgPtr] : undefined;
            imageOptions.push(buildImageOption(imgPtr, imageSlides.length, item.url, DESKTOP_CHROME_UA, b));
            mediaItems.push(buildMediaItem(mediaItems.length, 'image', item.url, item.thumb, DESKTOP_CHROME_UA, b));
            imgPtr++;
          } else {
            mediaItems.push(buildMediaItem(mediaItems.length, 'video', item.url, item.thumb, DESKTOP_CHROME_UA, mediaItems.length === 0 ? size : undefined));
          }
        }
      } else if (cleanStream) {
        mediaItems.push(buildMediaItem(0, 'video', cleanStream, thumb || '', DESKTOP_CHROME_UA, size));
      }

      return {
        url: workingUrl,
        title: cleanTitle,
        author: jsonAuthor ? `@${jsonAuthor}` : 'Instagram',
        duration: durSec > 0 ? formatDuration(durSec) : '—',
        durationSec: durSec,
        thumbnail: thumb.startsWith('http') ? thumb : (imageSlides[0]?.thumb || ''),
        platformAr: 'إنستغرام',
        platformEn: 'Instagram',
        engine: 'direct',
        isPhotoPost: videoOptions.length === 0 && imageOptions.length > 0,
        videoOptions,
        audioOptions: videoOptions.length > 0 ? defaultAudioOptions(durSec) : [],
        imageOptions: imageOptions.length > 0 ? imageOptions : undefined,
        mediaItems: mediaItems.length > 0 ? mediaItems : undefined,
        fallbackStreamUrl: cleanStream || imageSlides[0]?.url,
        fallbackAudioUrl: dashAudio || cleanStream || undefined,
        previewUrl: cleanStream || undefined,
        userAgent: DESKTOP_CHROME_UA,
      };
    }
  } catch {}
  return null;
}

function isGenericThreadsSplash(text?: string | null): boolean {
  if (!text) return true;
  const t = text.trim().toLowerCase();
  return (
    !t ||
    t === 'threads' ||
    t.includes('threads • log in') ||
    t.includes('threads · log in') ||
    t.includes('join threads to share ideas') ||
    t.includes('log in with your instagram')
  );
}

async function resolveThreads(targetUrl: string): Promise<MediaInfoResult | null> {
  try {
    const codeM = targetUrl.match(/\/(?:post|t)\/([A-Za-z0-9_-]+)/i);
    const postCode = codeM?.[1] || '';

    const candidateUrls = [targetUrl];
    try {
      const u = new URL(targetUrl);
      if (u.hostname.toLowerCase().endsWith('threads.net')) {
        u.hostname = 'www.threads.com';
        candidateUrls.push(u.toString());
      }
      if (!u.searchParams.has('xmt')) {
        const stripped = `${u.origin}${u.pathname}`;
        if (!candidateUrls.includes(stripped)) candidateUrls.push(stripped);
      }
    } catch {}

    const userAgents = [FB_EXTERNAL_HIT_UA, GOOGLEBOT_UA, DESKTOP_CHROME_UA];
    let bestHtml = '';

    outer: for (const candUrl of candidateUrls) {
      for (const ua of userAgents) {
        try {
          const fetched = await fetchHtmlWithCookies(candUrl, ua, 'https://www.threads.com/');
          const html = fetched?.html || '';
          if (
            html &&
            (html.includes('"video_versions"') ||
              html.includes('"video_dash_manifest"') ||
              html.includes('"audio_src"') ||
              html.includes('"carousel_media"') ||
              html.includes('"image_versions2"') ||
              html.includes('og:video'))
          ) {
            bestHtml = html;
            break outer;
          }
          if (html && html.length > bestHtml.length) {
            bestHtml = html;
          }
        } catch {}
      }
    }

    if (!bestHtml) return null;

    // Narrow to the target post payload when shortcode is present so we don't pick videos/images from replies below
    let scoped = bestHtml;
    if (postCode) {
      const codePattern = new RegExp(`"(?:code|shortcode)"\\s*:\\s*"${postCode.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}"`, 'g');
      let match: RegExpExecArray | null;
      while ((match = codePattern.exec(bestHtml)) !== null) {
        const idx = match.index;
        const winStart = Math.max(0, idx - 16000);
        const winEnd = Math.min(bestHtml.length, idx + 3500);
        const windowSlice = bestHtml.slice(winStart, winEnd);
        if (
          windowSlice.includes('"video_versions"') ||
          windowSlice.includes('"video_dash_manifest"') ||
          windowSlice.includes('"audio_src"') ||
          windowSlice.includes('"carousel_media"') ||
          windowSlice.includes('"image_versions2"')
        ) {
          scoped = windowSlice;
          break;
        }
      }
    }

    // 1. Parse progressive MP4 versions from video_versions array
    interface VideoVer {
      url: string;
      width: number;
      height: number;
    }
    const progVersions: VideoVer[] = [];
    const vvMatch = scoped.match(/"video_versions"\s*:\s*(\[[\s\S]*?\])/) || bestHtml.match(/"video_versions"\s*:\s*(\[[\s\S]*?\])/);
    if (vvMatch?.[1]) {
      try {
        const parsed = JSON.parse(vvMatch[1]);
        if (Array.isArray(parsed)) {
          const seenUrls = new Set<string>();
          for (const item of parsed) {
            const rawU = typeof item?.url === 'string' ? unescapeSocialUrl(item.url) : '';
            if (!rawU.startsWith('http') || seenUrls.has(rawU)) continue;
            seenUrls.add(rawU);
            progVersions.push({
              url: rawU,
              width: Number(item.width) || 0,
              height: Number(item.height) || 0,
            });
          }
        }
      } catch {}
    }
    progVersions.sort((a, b) => (b.height * b.width) - (a.height * a.width) || b.height - a.height);

    // 1b. Parse Threads carousels ("carousel_media") & single photo posts ("image_versions2")
    const carouselSlides: Array<{ type: 'image' | 'video'; url: string; thumb: string }> = [];
    const seenSlide = new Set<string>();
    const addSlide = (type: 'image' | 'video', rawUrl?: string, rawThumb?: string) => {
      if (!rawUrl) return;
      const u = unescapeSocialUrl(decodeHtmlEntities(rawUrl));
      if (!u.startsWith('http')) return;
      if (type === 'image' && /\/s150x150\/|\/p150x150\/|t51\.2885-19/i.test(u)) return; // skip user avatars
      const key = `${type}:${u.split('?')[0]}`;
      if (seenSlide.has(key)) return;
      seenSlide.add(key);
      const t = rawThumb ? unescapeSocialUrl(decodeHtmlEntities(rawThumb)) : u;
      carouselSlides.push({ type, url: u, thumb: t.startsWith('http') ? t : u });
    };

    const cmMatch = scoped.match(/"carousel_media"\s*:\s*(\[[\s\S]*?\])\s*,\s*"[a-z_]+"/);
    if (cmMatch?.[1]) {
      try {
        const arr = JSON.parse(cmMatch[1]);
        if (Array.isArray(arr)) {
          for (const slide of arr) {
            const vvs = Array.isArray(slide?.video_versions) ? slide.video_versions : [];
            const ivs = Array.isArray(slide?.image_versions2?.candidates) ? slide.image_versions2.candidates : [];
            ivs.sort((a: any, b: any) => (b.width || 0) * (b.height || 0) - (a.width || 0) * (a.height || 0));
            const bestImg = ivs[0]?.url || '';
            if (vvs.length > 0) {
              vvs.sort((a: any, b: any) => (b.width || 0) * (b.height || 0) - (a.width || 0) * (a.height || 0));
              addSlide('video', vvs[0]?.url, bestImg);
            } else if (bestImg) {
              addSlide('image', bestImg, bestImg);
            }
          }
        }
      } catch {}
    }

    if (carouselSlides.length === 0) {
      const ivMatches = Array.from(scoped.matchAll(/"image_versions2"\s*:\s*\{\s*"candidates"\s*:\s*(\[[\s\S]*?\])/g));
      for (const m of ivMatches) {
        const preCtx = scoped.slice(Math.max(0, (m.index || 0) - 180), m.index || 0);
        if (preCtx.includes('"profile_pic') || preCtx.includes('"user"')) continue;
        try {
          const cands = JSON.parse(m[1]);
          if (Array.isArray(cands) && cands.length > 0) {
            cands.sort((a: any, b: any) => (b.width || 0) * (b.height || 0) - (a.width || 0) * (a.height || 0));
            addSlide('image', cands[0]?.url, cands[0]?.url);
          }
        } catch {}
      }
    }

    // 2. Parse DASH manifest (provides exact duration, separate HD streams, and standalone M4A AAC audio!)
    const dash = parseFacebookDashManifest(scoped);
    const dashFallback = (!dash.videoUrl && !dash.audioUrl && scoped !== bestHtml)
      ? parseFacebookDashManifest(bestHtml)
      : dash;
    const effectiveDash = dash.videoUrl || dash.audioUrl ? dash : dashFallback;

    // 3. Check Threads voice/audio-only post ("audio_src") or og:video fallback
    const audioSrcRaw = extractJsonStringValueByKey(scoped, ['audio_src']) ||
      (scoped !== bestHtml ? extractJsonStringValueByKey(bestHtml, ['audio_src']) : '');
    const audioOnlySrc = audioSrcRaw && audioSrcRaw.startsWith('http') ? unescapeSocialUrl(audioSrcRaw) : '';

    const ogVideoRaw = bestHtml.match(
      /<meta[^>]+property=["']og:video(?::secure_url)?["'][^>]+content=["']([^"']+)["']|<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:video(?::secure_url)?["']/i
    );
    const ogVideoUrl = unescapeSocialUrl(decodeHtmlEntities(ogVideoRaw?.[1] || ogVideoRaw?.[2] || ''));

    const ogImg = bestHtml.match(
      /<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']|<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']/i
    );
    const jsonThumb = extractJsonStringValueByKey(scoped, ['url']);
    const thumb = unescapeSocialUrl(decodeHtmlEntities(ogImg?.[1] || ogImg?.[2] || (jsonThumb.includes('fbcdn') || jsonThumb.includes('cdninstagram') ? jsonThumb : '')));

    const firstVideoSlide = carouselSlides.find((s) => s.type === 'video');
    const bestProg = progVersions[0] || (ogVideoUrl.startsWith('http') ? { url: ogVideoUrl, width: 0, height: 0 } : firstVideoSlide ? { url: firstVideoSlide.url, width: 0, height: 0 } : null);
    const bestVideoUrl = bestProg?.url || effectiveDash.videoUrl || '';

    // Filter out Threads generic splash / profile avatars when falling back to og:image for photo-only posts
    if (
      carouselSlides.length === 0 &&
      !bestVideoUrl &&
      !audioOnlySrc &&
      thumb.startsWith('http') &&
      (thumb.includes('cdninstagram') || thumb.includes('fbcdn')) &&
      !/\/s150x150\/|\/p150x150\/|t51\.2885-19|rsrc\.php/i.test(thumb)
    ) {
      addSlide('image', thumb, thumb);
    }

    const imageSlides = carouselSlides.filter((s) => s.type === 'image');
    if (!bestVideoUrl && !audioOnlySrc && imageSlides.length === 0) return null;

    // Metadata (post caption as title, author handle, thumbnail, duration; ignore login-wall OG placeholders)
    const ogDescRaw = bestHtml.match(
      /<meta[^>]+property=["']og:description["'][^>]+content=["']([^"']+)["']|<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:description["']/i
    );
    const ogTitleRaw = bestHtml.match(
      /<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']|<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title["']/i
    );
    const ogDescClean = decodeHtmlEntities(ogDescRaw?.[1] || ogDescRaw?.[2] || '');
    const ogTitleClean = decodeHtmlEntities(ogTitleRaw?.[1] || ogTitleRaw?.[2] || '');
    const captionText = extractJsonStringValueByKey(scoped, ['text']);

    const rawTitle = !isGenericThreadsSplash(captionText)
      ? captionText
      : !isGenericThreadsSplash(ogDescClean)
        ? ogDescClean
        : !isGenericThreadsSplash(ogTitleClean)
          ? ogTitleClean
          : '';
    const cleanTitle =
      rawTitle.replace(/\s+on Threads$/i, '').trim().slice(0, 90) ||
      (audioOnlySrc ? 'Threads Audio' : !bestVideoUrl ? 'Threads Photo' : 'Threads Video');

    const urlHandle = targetUrl.match(/\/@([A-Za-z0-9._]+)/)?.[1];
    const jsonUsername = extractJsonStringValueByKey(scoped, ['username']);
    const author = !isGenericThreadsSplash(ogTitleClean)
      ? ogTitleClean.replace(/\s+on Threads$/i, '').trim()
      : jsonUsername
        ? `@${jsonUsername}`
        : urlHandle
          ? `@${urlHandle}`
          : 'Threads';

    const durSec = effectiveDash.durationSec || 0;
    const effectiveAudioUrl = audioOnlySrc || effectiveDash.audioUrl || bestVideoUrl;
    const [videoBytes, audioBytes, ...imgSizes] = await Promise.all([
      bestVideoUrl ? probeContentLength(bestVideoUrl, DESKTOP_CHROME_UA) : Promise.resolve(undefined),
      effectiveAudioUrl && effectiveAudioUrl !== bestVideoUrl
        ? probeContentLength(effectiveAudioUrl, DESKTOP_CHROME_UA)
        : Promise.resolve(undefined),
      ...imageSlides.slice(0, 8).map((s) => probeContentLength(s.url, DESKTOP_CHROME_UA)),
    ]);

    const videoOptions: FormatOption[] = [];
    if (bestProg) {
      const h = bestProg.height >= 1000 ? 1080 : bestProg.height >= 700 ? 720 : bestProg.height > 0 ? bestProg.height : 720;
      videoOptions.push({
        key: 'best',
        labelAr: `أفضل جودة متاحة (${h}p · MP4)`,
        labelEn: `Best Available (${h}p · MP4)`,
        descAr: 'MP4 · أعلى جودة من ثريدز',
        descEn: 'MP4 · Threads Best Quality',
        sizeText: videoBytes ? formatBytes(videoBytes, true) : '—',
        sizeBytes: videoBytes,
        height: h,
        directUrl: bestProg.url,
        userAgent: DESKTOP_CHROME_UA,
      });
    } else if (effectiveDash.videoUrl) {
      videoOptions.push({
        key: 'best',
        labelAr: 'أفضل جودة متاحة (MP4)',
        labelEn: 'Best Available Quality (MP4)',
        descAr: 'MP4 · ثريدز HD',
        descEn: 'MP4 · Threads HD',
        sizeText: videoBytes ? formatBytes(videoBytes, true) : '—',
        sizeBytes: videoBytes,
        height: 720,
        directUrl: effectiveDash.videoUrl,
        audioUrl: effectiveDash.audioUrl,
        userAgent: DESKTOP_CHROME_UA,
      });
    } else if (audioOnlySrc) {
      videoOptions.push({
        key: 'best',
        labelAr: 'منشور صوتي (ثريدز)',
        labelEn: 'Audio Post (Threads)',
        descAr: 'ملف صوتي مباشر',
        descEn: 'Direct Audio Post',
        sizeText: audioBytes ? formatBytes(audioBytes, true) : '—',
        sizeBytes: audioBytes,
        directUrl: audioOnlySrc,
        userAgent: DESKTOP_CHROME_UA,
      });
    }

    if (effectiveDash.videoUrl && effectiveDash.audioUrl && bestProg && effectiveDash.videoUrl !== bestProg.url) {
      const sdBytes = await probeContentLength(effectiveDash.videoUrl, DESKTOP_CHROME_UA);
      const comb = sdBytes && audioBytes ? sdBytes + audioBytes : sdBytes;
      videoOptions.push({
        key: '720',
        labelAr: 'جودة قياسية (MP4)',
        labelEn: 'Standard Quality (MP4)',
        descAr: 'MP4 · بديل سريع',
        descEn: 'MP4 · Fast Stream',
        sizeText: comb ? formatBytes(comb, true) : '—',
        sizeBytes: comb,
        height: 720,
        directUrl: effectiveDash.videoUrl,
        audioUrl: effectiveDash.audioUrl,
        userAgent: DESKTOP_CHROME_UA,
      });
    }

    const imageOptions: FormatOption[] = [];
    const mediaItems: MediaCarouselItem[] = [];
    if (carouselSlides.length > 0) {
      let imgPtr = 0;
      for (const s of carouselSlides) {
        if (s.type === 'image') {
          const b = imgPtr < imgSizes.length ? imgSizes[imgPtr] : undefined;
          imageOptions.push(buildImageOption(imgPtr, imageSlides.length, s.url, DESKTOP_CHROME_UA, b));
          mediaItems.push(buildMediaItem(mediaItems.length, 'image', s.url, s.thumb, DESKTOP_CHROME_UA, b));
          imgPtr++;
        } else {
          mediaItems.push(buildMediaItem(mediaItems.length, 'video', s.url, s.thumb, DESKTOP_CHROME_UA, mediaItems.length === 0 ? videoBytes : undefined));
        }
      }
    } else if (bestVideoUrl) {
      mediaItems.push(buildMediaItem(0, 'video', bestVideoUrl, thumb || '', DESKTOP_CHROME_UA, videoBytes));
    }

    const isPhotoPost = videoOptions.length === 0 && imageOptions.length > 0;
    return {
      url: targetUrl,
      title: cleanTitle,
      author,
      duration: durSec > 0 ? formatDuration(durSec) : '—',
      durationSec: durSec,
      thumbnail: thumb.startsWith('http') ? thumb : (imageSlides[0]?.thumb || ''),
      platformAr: 'ثريدز',
      platformEn: 'Threads',
      engine: 'direct',
      isPhotoPost,
      videoOptions,
      audioOptions: videoOptions.length > 0 ? defaultAudioOptions(durSec, audioBytes) : [],
      imageOptions: imageOptions.length > 0 ? imageOptions : undefined,
      mediaItems: mediaItems.length > 0 ? mediaItems : undefined,
      fallbackStreamUrl: bestVideoUrl || audioOnlySrc || imageSlides[0]?.url,
      fallbackAudioUrl: effectiveAudioUrl || undefined,
      previewUrl: bestVideoUrl || undefined,
      userAgent: DESKTOP_CHROME_UA,
    };
  } catch {
    return null;
  }
}

async function resolveSocialHtmlFallback(targetUrl: string): Promise<MediaInfoResult | null> {
  try {
    const fetched = await fetchHtmlWithCookies(targetUrl, MOBILE_CHROME_UA);
    if (!fetched) return null;
    const html = fetched.html;
    const match = html.match(
      /<meta[^>]+property=["']og:video(?::secure_url)?["'][^>]+content=["']([^"']+)["']|"playable_url_quality_hd"\s*:\s*"([^"]+)"|"playable_url"\s*:\s*"([^"]+)"|"video_url"\s*:\s*"([^"]+)"|"contentUrl"\s*:\s*"([^"]+)"/i
    );
    const rawStream = match?.[1] || match?.[2] || match?.[3] || match?.[4] || match?.[5];
    const titleMatch = html.match(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']|<title>([^<]+)<\/title>/i);
    const thumbMatch = html.match(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']|<meta[^>]+name=["']twitter:image["'][^>]+content=["']([^"']+)["']/i);
    const lower = (fetched.finalUrl || targetUrl).toLowerCase();
    const platAr = lower.includes('instagram.com')
      ? 'إنستغرام'
      : lower.includes('facebook.com') || lower.includes('fb.watch') || lower.includes('fb.com')
        ? 'فيسبوك'
        : lower.includes('threads.')
          ? 'ثريدز'
          : 'فيديو';
    const platEn = lower.includes('instagram.com')
      ? 'Instagram'
      : lower.includes('facebook.com') || lower.includes('fb.watch') || lower.includes('fb.com')
        ? 'Facebook'
        : lower.includes('threads.')
          ? 'Threads'
          : 'Video';

    const cleanThumb = unescapeSocialUrl(decodeHtmlEntities(thumbMatch?.[1] || thumbMatch?.[2] || ''));
    if (!rawStream) {
      if (cleanThumb.startsWith('http') && !/rsrc\.php|favicon|default_profile|s150x150/i.test(cleanThumb)) {
        const imgBytes = await probeContentLength(cleanThumb, MOBILE_CHROME_UA);
        return {
          url: targetUrl,
          title: decodeHtmlEntities(titleMatch?.[1] || titleMatch?.[2] || `${platEn} Photo`).slice(0, 80),
          author: platEn,
          duration: '—',
          durationSec: 0,
          thumbnail: cleanThumb,
          platformAr: platAr,
          platformEn: platEn,
          engine: 'direct-image',
          isPhotoPost: true,
          videoOptions: [],
          audioOptions: [],
          imageOptions: [buildImageOption(0, 1, cleanThumb, MOBILE_CHROME_UA, imgBytes)],
          mediaItems: [buildMediaItem(0, 'image', cleanThumb, cleanThumb, MOBILE_CHROME_UA, imgBytes)],
          fallbackStreamUrl: cleanThumb,
          userAgent: MOBILE_CHROME_UA,
        };
      }
      return null;
    }

    const cleanStream = unescapeSocialUrl(decodeHtmlEntities(rawStream));
    if (!cleanStream.startsWith('http')) return null;

    // Reject HTML embed/player pages mistakenly advertised in og:video (e.g. player.vimeo.com/video/123)
    const isLikelyHtmlPage =
      /player\.vimeo\.com\/video\/\d+\/?(?:\?|$)/i.test(cleanStream) ||
      /\/embed\/[^/]*\/?(?:\?|$)/i.test(cleanStream) ||
      /\.(?:html?|php)(?:\?|$)/i.test(cleanStream);
    if (isLikelyHtmlPage) return null;

    const probedSize = await probeContentLength(cleanStream, MOBILE_CHROME_UA);
    try {
      const checkHead = await fetch(cleanStream, {
        method: 'HEAD',
        headers: { 'User-Agent': MOBILE_CHROME_UA, ...(inferCdnReferer(cleanStream) ? { Referer: inferCdnReferer(cleanStream)! } : {}) },
        signal: AbortSignal.timeout(3000),
      });
      const ct = (checkHead.headers.get('content-type') || '').toLowerCase();
      if (ct.startsWith('text/html') || ct.startsWith('application/xhtml') || ct.startsWith('application/json')) {
        return null;
      }
    } catch {}

    return {
      url: targetUrl,
      title: decodeHtmlEntities(titleMatch?.[1] || titleMatch?.[2] || `${platEn} Video`).slice(0, 80),
      author: platEn,
      duration: '—',
      durationSec: 0,
      thumbnail: cleanThumb,
      platformAr: platAr,
      platformEn: platEn,
      engine: 'direct',
      videoOptions: [
        {
          key: 'best',
          labelAr: 'أفضل جودة متاحة (MP4)',
          labelEn: 'Best Available Quality (MP4)',
          descAr: 'MP4 · حفظ مباشر',
          descEn: 'MP4 · Direct Save',
          sizeText: probedSize ? formatBytes(probedSize, true) : '—',
          sizeBytes: probedSize,
          directUrl: cleanStream,
          userAgent: MOBILE_CHROME_UA,
        },
      ],
      audioOptions: defaultAudioOptions(0),
      fallbackStreamUrl: cleanStream,
      fallbackAudioUrl: cleanStream,
      previewUrl: cleanStream,
      userAgent: MOBILE_CHROME_UA,
    };
  } catch {
    return null;
  }
}

function isPinterestUrl(rawUrl: string): boolean {
  try {
    const host = new URL(rawUrl).hostname.toLowerCase();
    return (
      host === 'pin.it' ||
      host.endsWith('.pin.it') ||
      /(?:^|\.)pinterest\.(?:com|co\.uk|ca|de|fr|es|it|jp|kr|pt|ru|se|ch|at|cl|mx|ph|nz|ie|dk|fi|nl|pl|br|in|com\.au|com\.mx|co\.kr|co\.jp)$/.test(host)
    );
  } catch {
    return false;
  }
}

function isAllowedPinimgUrl(rawUrl?: string | null): boolean {
  if (!rawUrl || !/^https?:\/\//i.test(rawUrl)) return false;
  try {
    const u = new URL(rawUrl);
    const host = u.hostname.toLowerCase();
    return host === 'i.pinimg.com' || host === 'v1.pinimg.com' || host === 'v.pinimg.com' || host.endsWith('.pinimg.com');
  } catch {
    return false;
  }
}

function sanitizePinUrl(rawUrl?: string | null): string {
  const cleaned = unescapeSocialUrl(decodeHtmlEntities(rawUrl || '')).trim();
  if (!cleaned) return '';
  if (cleaned.startsWith('//')) return `https:${cleaned}`;
  if (cleaned.startsWith('http://')) return `https://${cleaned.slice(7)}`;
  return cleaned;
}

function pinterestImageStem(urlStr: string): string {
  const m = urlStr.match(/\/([0-9a-f]{2}\/[0-9a-f]{2}\/[0-9a-f]{2}\/[0-9a-f]+\.[a-z0-9]+)/i);
  if (m?.[1]) return m[1].toLowerCase();
  return urlStr.replace(/\/(?:\d+x\d*|originals)\//i, '/_/').split('?')[0].toLowerCase();
}

function pinterestImageRank(urlStr: string): number {
  if (/\/originals\//i.test(urlStr)) return 10000;
  const m = urlStr.match(/\/(\d{2,4})x(\d{0,4})\//i);
  if (m) return Number(m[1]) || 0;
  return 0;
}

function isBadPinterestAssetUrl(urlStr: string): boolean {
  const lower = urlStr.toLowerCase();
  if (/\/(?:30x30|60x60|75x75|100x100|140x140|150x150|170x|200x|236x|avatars?|user_avatars?|profile)\b/i.test(lower)) {
    return true;
  }
  if (/default_\d+|pinterest_logo|favicon|badge|sprite|webapp/i.test(lower)) return true;
  return false;
}

function addPinterestImageCandidate(
  map: Map<string, string>,
  order: string[],
  rawUrl?: string | null
) {
  const url = sanitizePinUrl(rawUrl);
  if (!isAllowedPinimgUrl(url)) return;
  if (!/\.(?:jpe?g|png|webp|gif)(?:\?|$)/i.test(url)) return;
  if (isBadPinterestAssetUrl(url)) return;
  const stem = pinterestImageStem(url);
  const existing = map.get(stem);
  if (!existing) {
    map.set(stem, url);
    order.push(stem);
  } else if (pinterestImageRank(url) > pinterestImageRank(existing)) {
    map.set(stem, url);
  }
}

function extractBestPinterestVideoFromList(videoList: any): { url: string; height: number; durationSec: number; thumbnail: string } | null {
  if (!videoList || typeof videoList !== 'object') return null;
  let best: { url: string; height: number; durationSec: number; thumbnail: string } | null = null;
  for (const key of Object.keys(videoList)) {
    const entry = videoList[key];
    if (!entry || typeof entry !== 'object') continue;
    const rawVUrl = sanitizePinUrl(entry.url);
    if (!isAllowedPinimgUrl(rawVUrl)) continue;
    if (!/\.mp4(?:\?|$)/i.test(rawVUrl)) continue;
    const h = Number(entry.height) || Number(entry.width) || 0;
    const durMs = Number(entry.duration) || 0;
    const durSec = durMs > 1000 ? Math.round(durMs / 1000) : Math.round(durMs);
    const thumb = sanitizePinUrl(entry.thumbnail || '');
    if (!best || h > best.height) {
      best = { url: rawVUrl, height: h, durationSec: durSec, thumbnail: thumb };
    }
  }
  return best;
}

function extractPinterestPinId(urlStr: string): string | null {
  const m1 = urlStr.match(/\/pin\/(?:[^/?#]+--)?(\d{6,})(?:[/?#]|$)/i);
  if (m1?.[1]) return m1[1];
  const m2 = urlStr.match(/[?&](?:pin_id|pinId)=(\d{6,})/i);
  if (m2?.[1]) return m2[1];
  return null;
}

function collectPinDataFromObject(
  pinData: any,
  imageMap: Map<string, string>,
  imageOrder: string[],
  videos: Array<{ url: string; height: number; durationSec: number; thumbnail: string }>
) {
  if (!pinData || typeof pinData !== 'object') return;

  // 1. Carousel slots (multi-image / mixed pins)
  const slots = pinData.carousel_data?.carousel_slots;
  if (Array.isArray(slots) && slots.length > 0) {
    for (const slot of slots) {
      if (!slot || typeof slot !== 'object') continue;
      const imgs = slot.images;
      const picked =
        imgs?.orig?.url ||
        imgs?.['1200x']?.url ||
        imgs?.['736x']?.url ||
        imgs?.['564x']?.url ||
        imgs?.['474x']?.url;
      if (picked) addPinterestImageCandidate(imageMap, imageOrder, picked);
      const vid = extractBestPinterestVideoFromList(slot.videos?.video_list);
      if (vid && !videos.some((v) => v.url === vid.url)) videos.push(vid);
    }
  }

  // 2. Story / Idea Pins (multi-page)
  const pages = pinData.story_pin_data?.pages;
  if (Array.isArray(pages) && pages.length > 0) {
    for (const page of pages) {
      const blocks = Array.isArray(page?.blocks) ? page.blocks : [];
      for (const block of blocks) {
        if (!block || typeof block !== 'object') continue;
        const bImgs = block.image?.images;
        const bUrl =
          bImgs?.originals?.url ||
          bImgs?.orig?.url ||
          bImgs?.['1200x']?.url ||
          bImgs?.['750x']?.url ||
          bImgs?.['736x']?.url ||
          bImgs?.['564x']?.url;
        if (bUrl) addPinterestImageCandidate(imageMap, imageOrder, bUrl);
        const bVid = extractBestPinterestVideoFromList(block.video?.video_list);
        if (bVid && !videos.some((v) => v.url === bVid.url)) videos.push(bVid);
      }
      if (page?.image?.images) {
        const pImgs = page.image.images;
        addPinterestImageCandidate(
          imageMap,
          imageOrder,
          pImgs.originals?.url || pImgs.orig?.url || pImgs['1200x']?.url || pImgs['736x']?.url
        );
      }
    }
  }

  // 3. Single video on pin
  const mainVid = extractBestPinterestVideoFromList(pinData.videos?.video_list);
  if (mainVid && !videos.some((v) => v.url === mainVid.url)) videos.push(mainVid);

  // 4. Primary image (only add if carousel/story didn't already populate multiple images)
  if (imageOrder.length === 0 && pinData.images && typeof pinData.images === 'object') {
    const imgs = pinData.images;
    const orig =
      imgs.orig?.url ||
      imgs.originals?.url ||
      imgs['1200x']?.url ||
      imgs['736x']?.url ||
      imgs['564x']?.url ||
      imgs['474x']?.url;
    if (orig) addPinterestImageCandidate(imageMap, imageOrder, orig);
  }
}

async function resolvePinterest(rawUrl: string): Promise<MediaInfoResult | null> {
  try {
    let targetUrl = rawUrl;
    if (/^https?:\/\/(?:www\.)?pin\.it\//i.test(targetUrl)) {
      const hopped = await fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA);
      if (hopped?.finalUrl && isPinterestUrl(hopped.finalUrl)) {
        targetUrl = hopped.finalUrl;
      }
    }

    const pinId = extractPinterestPinId(targetUrl);
    const imageMap = new Map<string, string>();
    const imageOrder: string[] = [];
    const videos: Array<{ url: string; height: number; durationSec: number; thumbnail: string }> = [];
    let title = '';
    let author = 'Pinterest';

    // Tier 1: Pinterest PinResource JSON API (no auth required for public pins)
    if (pinId) {
      try {
        const dataPayload = encodeURIComponent(
          JSON.stringify({
            options: { id: pinId, field_set_key: 'unauth_react_main_pin' },
            context: {},
          })
        );
        const sourcePath = encodeURIComponent(`/pin/${pinId}/`);
        const apiUrl = `https://www.pinterest.com/resource/PinResource/get/?source_url=${sourcePath}&data=${dataPayload}`;
        const ctrl = new AbortController();
        const timer = setTimeout(() => ctrl.abort(), 12000);
        try {
          const resp = await fetch(apiUrl, {
            headers: {
              'User-Agent': DESKTOP_CHROME_UA,
              Accept: 'application/json, text/javascript, */*; q=0.01',
              'X-Requested-With': 'XMLHttpRequest',
              'X-Pinterest-AppState': 'active',
              'X-Pinterest-Source-Url': `/pin/${pinId}/`,
              'X-Pinterest-PWS-Handler': 'www/pin/[id].js',
              Referer: `https://www.pinterest.com/pin/${pinId}/`,
            },
            signal: ctrl.signal,
          });
          if (resp.ok) {
            const json: any = await resp.json();
            const pinData = json?.resource_response?.data;
            if (pinData && typeof pinData === 'object') {
              collectPinDataFromObject(pinData, imageMap, imageOrder, videos);
              title = String(
                pinData.title ||
                  pinData.grid_title ||
                  pinData.seo_title ||
                  pinData.description ||
                  pinData.closeup_unified_description ||
                  ''
              ).trim();
              const pinner = pinData.pinner || pinData.native_creator;
              if (pinner?.full_name) author = String(pinner.full_name).trim();
              else if (pinner?.username) author = `@${String(pinner.username).trim()}`;
            }
          }
        } finally {
          clearTimeout(timer);
        }
      } catch {}
    }

    // Tier 2: Pin page HTML (__PWS_DATA__ / __PWS_INITIAL_PROPS__ + OG tags)
    if (imageOrder.length === 0 && videos.length === 0) {
      const canonicalPinUrl = pinId ? `https://www.pinterest.com/pin/${pinId}/` : targetUrl;
      const fetched = await fetchHtmlWithCookies(canonicalPinUrl, DESKTOP_CHROME_UA);
      if (fetched?.html) {
        const html = fetched.html;
        if (fetched.finalUrl && isPinterestUrl(fetched.finalUrl)) {
          targetUrl = fetched.finalUrl;
        }

        // Parse embedded JSON scripts first
        const scriptRegex = /<script[^>]+id=["'](?:__PWS_DATA__|__PWS_INITIAL_PROPS__)["'][^>]*>([\s\S]*?)<\/script>/gi;
        let sm: RegExpExecArray | null;
        while ((sm = scriptRegex.exec(html)) !== null) {
          try {
            const parsed = JSON.parse(sm[1]);
            const stack: any[] = [parsed];
            const seenObjs = new Set<any>();
            let steps = 0;
            while (stack.length > 0 && steps < 4000) {
              steps++;
              const cur = stack.pop();
              if (!cur || typeof cur !== 'object' || seenObjs.has(cur)) continue;
              seenObjs.add(cur);
              if (pinId && String(cur.id || '') === pinId && (cur.images || cur.carousel_data || cur.story_pin_data || cur.videos)) {
                collectPinDataFromObject(cur, imageMap, imageOrder, videos);
                if (!title) {
                  title = String(cur.title || cur.grid_title || cur.description || '').trim();
                }
                const pinner = cur.pinner || cur.native_creator;
                if (author === 'Pinterest' && pinner) {
                  if (pinner.full_name) author = String(pinner.full_name).trim();
                  else if (pinner.username) author = `@${String(pinner.username).trim()}`;
                }
              }
              if (Array.isArray(cur)) {
                for (let i = 0; i < cur.length && i < 80; i++) stack.push(cur[i]);
              } else {
                const keys = Object.keys(cur);
                for (let i = 0; i < keys.length && i < 60; i++) stack.push(cur[keys[i]]);
              }
            }
          } catch {}
        }

        // Fallback: OG tags & raw originals URLs in HTML
        if (imageOrder.length === 0 && videos.length === 0) {
          const ogVideo = html.match(/<meta[^>]+property=["']og:video(?::secure_url)?["'][^>]+content=["']([^"']+)["']/i)?.[1];
          if (ogVideo) {
            const cleanV = sanitizePinUrl(ogVideo);
            if (isAllowedPinimgUrl(cleanV) && /\.mp4(?:\?|$)/i.test(cleanV)) {
              videos.push({ url: cleanV, height: 720, durationSec: 0, thumbnail: '' });
            }
          }

          const origMatches = html.matchAll(/https?:\/\/i\.pinimg\.com\/(?:originals|1200x|736x)\/[0-9a-f]{2}\/[0-9a-f]{2}\/[0-9a-f]{2}\/[0-9a-f]+\.(?:jpg|jpeg|png|webp|gif)/gi);
          for (const m of origMatches) {
            addPinterestImageCandidate(imageMap, imageOrder, m[0]);
            if (imageOrder.length >= 25) break;
          }

          const ogImg =
            html.match(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']/i)?.[1] ||
            html.match(/<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']/i)?.[1];
          if (ogImg) addPinterestImageCandidate(imageMap, imageOrder, ogImg);
        }

        if (!title) {
          const ogTitle =
            html.match(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']/i)?.[1] ||
            html.match(/<title[^>]*>([^<]+)<\/title>/i)?.[1];
          if (ogTitle) title = decodeHtmlEntities(ogTitle).replace(/\s*\|\s*Pinterest\s*$/i, '').trim();
        }
      }
    }

    const images = imageOrder.map((stem) => imageMap.get(stem)!).filter(Boolean);
    if (images.length === 0 && videos.length === 0) return null;

    const cleanTitle = (title || (images.length > 1 ? 'Pinterest Images' : videos.length > 0 ? 'Pinterest Video' : 'Pinterest Image'))
      .replace(/\s+/g, ' ')
      .slice(0, 90);

    const videoOptions: FormatOption[] = [];
    const imageOptions: FormatOption[] = [];
    const mediaItems: MediaCarouselItem[] = [];

    const imgSizes = await Promise.all(
      images.slice(0, 20).map((u, idx) => (idx < 8 ? probeContentLength(u, DESKTOP_CHROME_UA) : Promise.resolve(undefined)))
    );

    let maxDurSec = 0;
    let firstVideoBytes: number | undefined;
    for (let i = 0; i < videos.length; i++) {
      const v = videos[i];
      if (v.durationSec > maxDurSec) maxDurSec = v.durationSec;
      const vBytes = i === 0 ? await probeContentLength(v.url, DESKTOP_CHROME_UA) : undefined;
      if (i === 0) firstVideoBytes = vBytes;
      if (i === 0) {
        videoOptions.push({
          key: 'best',
          labelAr: v.height > 0 ? `أفضل جودة (${v.height}p · MP4)` : 'أفضل جودة متاحة (MP4)',
          labelEn: v.height > 0 ? `Best Quality (${v.height}p · MP4)` : 'Best Available Quality (MP4)',
          descAr: 'MP4 · بينترست HD',
          descEn: 'MP4 · Pinterest HD',
          sizeText: vBytes ? formatBytes(vBytes, true) : '—',
          sizeBytes: vBytes,
          height: v.height || 720,
          directUrl: v.url,
          userAgent: DESKTOP_CHROME_UA,
        });
      }
      mediaItems.push(
        buildMediaItem(mediaItems.length, 'video', v.url, v.thumbnail || images[0] || '', DESKTOP_CHROME_UA, vBytes)
      );
    }

    for (let i = 0; i < images.length; i++) {
      const imgUrl = images[i];
      const b = imgSizes[i];
      imageOptions.push(buildImageOption(i, images.length, imgUrl, DESKTOP_CHROME_UA, b));
      mediaItems.push(buildMediaItem(mediaItems.length, 'image', imgUrl, imgUrl, DESKTOP_CHROME_UA, b));
    }

    const isPhotoPost = videoOptions.length === 0 && imageOptions.length > 0;
    const primaryThumb = images[0] || videos[0]?.thumbnail || '';

    return {
      url: targetUrl,
      title: cleanTitle,
      author,
      duration: maxDurSec > 0 ? formatDuration(maxDurSec) : images.length > 1 ? `${images.length} صور` : '—',
      durationSec: maxDurSec,
      thumbnail: primaryThumb,
      platformAr: 'بينترست',
      platformEn: 'Pinterest',
      engine: 'direct',
      isPhotoPost,
      videoOptions,
      audioOptions: videoOptions.length > 0 ? defaultAudioOptions(maxDurSec, firstVideoBytes) : [],
      imageOptions: imageOptions.length > 0 ? imageOptions : undefined,
      mediaItems: mediaItems.length > 0 ? mediaItems : undefined,
      fallbackStreamUrl: videos[0]?.url || images[0],
      fallbackAudioUrl: videos[0]?.url,
      previewUrl: videos[0]?.url,
      userAgent: DESKTOP_CHROME_UA,
    };
  } catch {
    return null;
  }
}

async function resolveReddit(rawUrl: string): Promise<MediaInfoResult | null> {
  try {
    let targetUrl = rawUrl;
    if (/redd\.it\//i.test(targetUrl) || /\/s\/[A-Za-z0-9]+/i.test(targetUrl)) {
      try {
        const hopped = await fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA, 'https://www.reddit.com/');
        if (hopped?.finalUrl && /reddit\.com\//i.test(hopped.finalUrl)) {
          targetUrl = hopped.finalUrl;
        }
      } catch {}
    }

    const embedUrl = targetUrl
      .replace(/^https?:\/\/(?:www\.|old\.|new\.|np\.|m\.)?reddit\.com\//i, 'https://embed.reddit.com/')
      .split('?')[0];
    if (!embedUrl.includes('embed.reddit.com/')) return null;

    const r = await fetch(embedUrl, {
      headers: {
        'User-Agent': DESKTOP_CHROME_UA,
        Accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
        'Accept-Language': 'en-US,en;q=0.9',
      },
      redirect: 'follow',
      signal: AbortSignal.timeout(10000),
    });
    if (!r.ok) return null;
    const html = await r.text();
    if (!html) return null;

    const titleRaw =
      html.match(/<shreddit-title[^>]+title="([^"]+)"/i)?.[1] ||
      html.match(/<h1[^>]*>([\s\S]*?)<\/h1>/i)?.[1] ||
      html.match(/<a[^>]+slot="title"[^>]*>([\s\S]*?)<\/a>/i)?.[1] ||
      html.match(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']/i)?.[1] ||
      '';
    const cleanTitle =
      decodeHtmlEntities(titleRaw.replace(/<[^>]+>/g, ''))
        .replace(/\s+/g, ' ')
        .replace(/\s*[-–|]\s*Reddit\s*$/i, '')
        .trim()
        .slice(0, 90) || 'Reddit Post';
    const subMatch = html.match(/r\/([A-Za-z0-9_]{2,})/)?.[1];
    const author = subMatch ? `r/${subMatch}` : 'Reddit';
    const thumbRaw =
      html.match(/poster="([^"]+)"/i)?.[1] ||
      html.match(/https:\/\/external-preview\.redd\.it\/[^"'\s<>]+/i)?.[0] ||
      html.match(/https:\/\/preview\.redd\.it\/[^"'\s<>]+/i)?.[0] ||
      '';
    const thumb = decodeHtmlEntities(thumbRaw);

    const vidId = html.match(/https:\/\/v\.redd\.it\/([A-Za-z0-9]+)/i)?.[1];
    if (vidId) {
      const mpdRes = await fetch(`https://v.redd.it/${vidId}/DASHPlaylist.mpd`, {
        headers: { 'User-Agent': DESKTOP_CHROME_UA, Referer: 'https://www.reddit.com/' },
        signal: AbortSignal.timeout(8000),
      });
      if (mpdRes.ok) {
        const mpd = await mpdRes.text();
        const durIso = mpd.match(/mediaPresentationDuration="PT(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?"/i);
        const durSec = durIso
          ? Math.round((Number(durIso[1] || 0) * 3600) + (Number(durIso[2] || 0) * 60) + Number(durIso[3] || 0))
          : 0;
        const bases = Array.from(
          new Set(
            Array.from(mpd.matchAll(/<BaseURL>([^<]+)<\/BaseURL>/gi))
              .map((m) => m[1].trim())
              .filter(Boolean)
          )
        );

        const audioCandidates: string[] = bases.filter((b) => /AUDIO/i.test(b));
        let audioUrl = '';
        if (audioCandidates.length > 0) {
          audioCandidates.sort((a, b) => {
            const na = parseInt(a.match(/(\d+)/)?.[1] || '0', 10);
            const nb = parseInt(b.match(/(\d+)/)?.[1] || '0', 10);
            return nb - na;
          });
          audioUrl = `https://v.redd.it/${vidId}/${audioCandidates[0]}`;
        } else {
          // Probe legacy audio filenames for older v.redd.it posts
          for (const legacyAud of ['DASH_audio.mp4', 'audio']) {
            try {
              const ah = await fetch(`https://v.redd.it/${vidId}/${legacyAud}`, {
                method: 'HEAD',
                headers: { 'User-Agent': DESKTOP_CHROME_UA },
                signal: AbortSignal.timeout(3000),
              });
              if (ah.ok) {
                audioUrl = `https://v.redd.it/${vidId}/${legacyAud}`;
                break;
              }
            } catch {}
          }
        }

        const videoTracks: Array<{ file: string; height: number; score: number }> = [];
        const legacyBitrateToHeight: Record<string, number> = {
          '9_6_M': 1080,
          '4_8_M': 720,
          '2_4_M': 480,
          '1_2_M': 360,
          '600_K': 240,
        };
        for (const b of bases) {
          if (/AUDIO/i.test(b)) continue;
          const hMatch = b.match(/^DASH_(\d{3,4})\.mp4$/i);
          if (hMatch) {
            const h = Number(hMatch[1]);
            videoTracks.push({ file: b, height: h, score: h });
            continue;
          }
          const lMatch = b.match(/^DASH_(\d+_\d+_[MK]|\d+_[MK])$/i);
          if (lMatch) {
            const key = lMatch[1].toUpperCase();
            const h = legacyBitrateToHeight[key] || 480;
            videoTracks.push({ file: b, height: h, score: h });
          }
        }

        if (videoTracks.length > 0) {
          videoTracks.sort((a, b) => b.score - a.score);
          const audioBytes = audioUrl ? await probeContentLength(audioUrl, DESKTOP_CHROME_UA) : undefined;
          const videoOptions: FormatOption[] = [];
          const pickedHeights = new Set<number>();

          const addOpt = async (
            key: string,
            track: { file: string; height: number },
            labelAr: string,
            labelEn: string,
            descAr: string,
            descEn: string
          ) => {
            const vUrl = `https://v.redd.it/${vidId}/${track.file}`;
            const vBytes = await probeContentLength(vUrl, DESKTOP_CHROME_UA);
            const total = vBytes ? vBytes + (audioBytes || 0) : undefined;
            videoOptions.push({
              key,
              labelAr,
              labelEn,
              descAr,
              descEn,
              sizeText: total ? formatBytes(total, true) : '—',
              sizeBytes: total,
              height: track.height,
              directUrl: vUrl,
              ...(audioUrl ? { audioUrl } : {}),
              userAgent: DESKTOP_CHROME_UA,
            });
          };

          const best = videoTracks[0];
          await addOpt(
            'best',
            best,
            `أفضل جودة متاحة (${best.height}p)`,
            `Best Available Quality (${best.height}p)`,
            audioUrl ? 'MP4 · فيديو + صوت' : 'MP4 · صامت',
            audioUrl ? 'MP4 · Video + Audio' : 'MP4 · Silent'
          );
          pickedHeights.add(best.height);

          for (const th of [1080, 720, 480, 360]) {
            const cand = videoTracks.find((t) => t.height <= th && !pickedHeights.has(t.height));
            if (cand && cand.file !== best.file && videoOptions.length < 4) {
              pickedHeights.add(cand.height);
              await addOpt(
                String(cand.height),
                cand,
                `${cand.height}p`,
                `${cand.height}p`,
                audioUrl ? 'MP4 · فيديو + صوت' : 'MP4 · صامت',
                audioUrl ? 'MP4 · Video + Audio' : 'MP4 · Silent'
              );
            }
          }

          return {
            url: targetUrl,
            title: cleanTitle,
            author,
            duration: formatDuration(durSec),
            durationSec: durSec,
            thumbnail: thumb,
            platformAr: 'ريديت',
            platformEn: 'Reddit',
            engine: 'direct',
            videoOptions,
            audioOptions: audioUrl ? defaultAudioOptions(durSec, audioBytes) : [],
            fallbackStreamUrl: videoOptions[0].directUrl,
            fallbackAudioUrl: audioUrl || undefined,
            previewUrl: videoOptions[0].directUrl,
            userAgent: DESKTOP_CHROME_UA,
          };
        }
      }
    }

    // Image post fallback from embed.reddit.com
    const imgMatches = Array.from(
      new Set(
        Array.from(html.matchAll(/https:\/\/i\.redd\.it\/[A-Za-z0-9_-]+\.(?:jpg|jpeg|png|webp|gif)/gi))
          .map((m) => m[0])
      )
    ).slice(0, 12);
    if (imgMatches.length > 0) {
      const sizes = await Promise.all(imgMatches.slice(0, 6).map((u) => probeContentLength(u, DESKTOP_CHROME_UA)));
      const imageOptions = imgMatches.map((u, idx) => buildImageOption(idx, imgMatches.length, u, DESKTOP_CHROME_UA, sizes[idx]));
      const mediaItems = imgMatches.map((u, idx) => buildMediaItem(idx, 'image', u, u, DESKTOP_CHROME_UA, sizes[idx]));
      return {
        url: targetUrl,
        title: cleanTitle,
        author,
        duration: imgMatches.length > 1 ? `${imgMatches.length} صور` : '—',
        durationSec: 0,
        thumbnail: imgMatches[0],
        platformAr: 'ريديت',
        platformEn: 'Reddit',
        engine: 'direct-image',
        isPhotoPost: true,
        videoOptions: [],
        audioOptions: [],
        imageOptions,
        mediaItems,
        fallbackStreamUrl: imgMatches[0],
        userAgent: DESKTOP_CHROME_UA,
      };
    }
  } catch {}
  return null;
}

async function resolveVimeo(rawUrl: string): Promise<MediaInfoResult | null> {
  try {
    const idMatch = rawUrl.match(/vimeo\.com\/(?:video\/|channels\/[^/]+\/|groups\/[^/]+\/videos\/|album\/\d+\/video\/)?(\d{5,})/i);
    const vimeoId = idMatch?.[1];
    if (!vimeoId) return null;

    const playerUrl = `https://player.vimeo.com/video/${vimeoId}`;
    const configUrl = `${playerUrl}/config`;
    try {
      const cfgRes = await fetch(configUrl, {
        headers: {
          'User-Agent': DESKTOP_CHROME_UA,
          Referer: 'https://vimeo.com/',
          Accept: 'application/json',
        },
        signal: AbortSignal.timeout(8000),
      });
      if (cfgRes.ok) {
        const cfg: any = await cfgRes.json();
        const prog: any[] = Array.isArray(cfg?.request?.files?.progressive) ? cfg.request.files.progressive : [];
        const durSec = Number(cfg?.video?.duration) || 0;
        const title = String(cfg?.video?.title || 'Vimeo Video').trim();
        const author = String(cfg?.video?.owner?.name || 'Vimeo').trim();
        const thumbs = cfg?.video?.thumbs || {};
        const thumb = String(thumbs['1280'] || thumbs['960'] || thumbs['640'] || thumbs.base || Object.values(thumbs)[0] || '');

        if (prog.length > 0) {
          prog.sort((a, b) => (Number(b.height) || 0) - (Number(a.height) || 0));
          const videoOptions: FormatOption[] = [];
          const seenH = new Set<number>();
          for (let i = 0; i < prog.length; i++) {
            const p = prog[i];
            if (!p?.url) continue;
            const h = Number(p.height) || 0;
            if (i > 0 && h && seenH.has(h)) continue;
            if (h) seenH.add(h);
            const sizeBytes = await probeContentLength(p.url, DESKTOP_CHROME_UA);
            videoOptions.push({
              key: i === 0 ? 'best' : String(h || i),
              labelAr: i === 0 ? `أفضل جودة متاحة${h ? ` (${h}p)` : ''}` : `${h}p`,
              labelEn: i === 0 ? `Best Available Quality${h ? ` (${h}p)` : ''}` : `${h}p`,
              descAr: 'MP4 · فيميو مباشر',
              descEn: 'MP4 · Vimeo Direct',
              sizeText: sizeBytes ? formatBytes(sizeBytes, true) : '—',
              sizeBytes,
              height: h || undefined,
              directUrl: p.url,
              userAgent: DESKTOP_CHROME_UA,
            });
          }
          if (videoOptions.length > 0) {
            return {
              url: rawUrl,
              title: title.slice(0, 90),
              author,
              duration: formatDuration(durSec),
              durationSec: durSec,
              thumbnail: thumb,
              platformAr: 'فيميو',
              platformEn: 'Vimeo',
              engine: 'direct',
              videoOptions,
              audioOptions: defaultAudioOptions(durSec),
              fallbackStreamUrl: videoOptions[0].directUrl,
              fallbackAudioUrl: videoOptions[0].directUrl,
              previewUrl: videoOptions[0].directUrl,
              userAgent: DESKTOP_CHROME_UA,
            };
          }
        }
      }
    } catch {}

    // HLS-only Vimeo videos: use player.vimeo.com/video/<id> with Referer via yt-dlp (no login required!)
    const ytDlpBin = await ensureYtDlp();
    if (ytDlpBin) {
      const raw = await runYtDlpJson(ytDlpBin, playerUrl);
      if (raw) {
        return buildYtDlpMediaInfo(playerUrl, raw);
      }
    }
  } catch {}
  return null;
}

async function resolveMediaInfo(rawUrl: string): Promise<MediaInfoResult> {
  let targetUrl = normalizeUrl(rawUrl);
  if (!targetUrl) throw new Error('EMPTY_URL');

  if (/^https?:\/\/(?:t\.co|pin\.it)\//i.test(targetUrl)) {
    try {
      const hopped = await fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA);
      if (hopped?.finalUrl && hopped.finalUrl.startsWith('http')) {
        targetUrl = hopped.finalUrl;
      }
    } catch {}
  }

  const lower = targetUrl.toLowerCase();
  const ytId = extractYouTubeId(targetUrl);

  // 1. TikTok fast no-watermark resolver first, fallback to yt-dlp
  if (lower.includes('tiktok.com')) {
    const tik = await resolveTikTok(targetUrl);
    if (tik) return tik;
  }

  // 2. X / Twitter fast resolver first (videos + photos + carousels)
  if (lower.includes('twitter.com') || lower.includes('x.com')) {
    const tw = await resolveFxTwitter(targetUrl);
    if (tw) return tw;
  }

  // 3. Facebook multi-tier extractor (videos, reels, photos, multi-photo posts)
  if (
    lower.includes('facebook.com') ||
    lower.includes('fb.watch') ||
    lower.includes('fb.com') ||
    lower.includes('fb.me')
  ) {
    const fb = await resolveFacebook(targetUrl);
    if (fb) return fb;
  }

  // 4. Instagram multi-tier extractor (reels, carousels, photos)
  // If HTML extractor returns photo-only on a Reel/Post/TV link, prefer yt-dlp when it finds real video!
  if (lower.includes('instagram.com') || lower.includes('instagr.am')) {
    const ig = await resolveInstagram(targetUrl);
    if (ig && ig.videoOptions.length > 0) return ig;
    if (/\/(?:reel|reels|tv|p)\//i.test(targetUrl)) {
      const ytDlpBinIg = await ensureYtDlp();
      if (ytDlpBinIg) {
        const rawIg = await runYtDlpJson(ytDlpBinIg, targetUrl);
        if (rawIg) {
          const builtIg = buildYtDlpMediaInfo(targetUrl, rawIg);
          if (builtIg.videoOptions.length > 0) return builtIg;
        }
      }
    }
    if (ig) return ig;
  }

  // 4b. Threads (threads.net / threads.com) carousels, photos, videos & audio posts
  if (lower.includes('threads.net') || lower.includes('threads.com')) {
    const th = await resolveThreads(targetUrl);
    if (th) return th;
  }

  // 4c. Pinterest pins, carousels, story/idea pins & video pins
  if (isPinterestUrl(targetUrl)) {
    const pin = await resolvePinterest(targetUrl);
    if (pin) return pin;
  }

  // 4d. Reddit videos & images (embed.reddit.com + v.redd.it DASHPlaylist.mpd bypasses 403/auth wall)
  if (lower.includes('reddit.com') || lower.includes('redd.it')) {
    const rd = await resolveReddit(targetUrl);
    if (rd) return rd;
  }

  // 4e. Vimeo videos (player.vimeo.com config + embed yt-dlp bypasses login-only web client)
  if (lower.includes('vimeo.com')) {
    const vm = await resolveVimeo(targetUrl);
    if (vm) return vm;
  }

  // 4f. YouTube Community Posts (/post/, /community, /posts, ?lb=)
  if (isYouTubePostUrl(targetUrl)) {
    const ytPost = await resolveYouTubePost(targetUrl);
    if (ytPost) return ytPost;
  }

  // 5. Direct .mp4 / .mp3 / image / video/* / audio/* links
  if (/\.(mp4|webm|mov|mp3|m4a|opus|ogg|wav|jpg|jpeg|png|webp|gif)(\?|$)/i.test(lower)) {
    const direct = await resolveDirectMedia(targetUrl);
    if (direct) return direct;
  }

  // 6. YouTube fast InnerTube resolver first (direct playable MP4/M4A URLs)
  if (ytId) {
    const inner = await resolveYouTubeViaInnerTube(ytId, targetUrl);
    if (inner) return inner;
  }

  // 7. Try yt-dlp (supports 1000+ platforms including Facebook, Instagram, Reddit, SoundCloud, Vimeo, YouTube)
  const ytDlpBin = await ensureYtDlp();
  if (ytDlpBin) {
    // Resolve canonical URL first if short share link so yt-dlp extractor matches cleanly
    let ytdlpUrl = targetUrl;
    if (/fb\.watch|fb\.me|facebook\.com\/share\/|instagram\.com\/share\/|vm\.tiktok\.com|vt\.tiktok\.com|t\.co\//i.test(targetUrl)) {
      try {
        const hopped = await fetchHtmlWithCookies(targetUrl, FB_EXTERNAL_HIT_UA);
        if (hopped?.loginNextUrl) {
          ytdlpUrl = hopped.loginNextUrl;
        } else if (hopped?.finalUrl && !hopped.finalUrl.includes('/login') && !hopped.finalUrl.includes('/share/')) {
          ytdlpUrl = hopped.finalUrl;
        } else if (hopped?.html) {
          const ogUrl = hopped.html.match(/<meta[^>]+property=["']og:url["'][^>]+content=["']([^"']+)["']/i)?.[1];
          const canon = hopped.html.match(/<link[^>]+rel=["']canonical["'][^>]+href=["']([^"']+)["']/i)?.[1];
          const cleanCanon = unescapeSocialUrl(decodeHtmlEntities(ogUrl || canon));
          if (cleanCanon.startsWith('http') && !cleanCanon.includes('/login') && !cleanCanon.includes('/share/')) {
            ytdlpUrl = cleanCanon;
          } else {
            const vidM = hopped.html.match(/"(?:video_id|story_fbid|shareable_id)"\s*:\s*"(\d{8,})"/i);
            if (vidM?.[1]) ytdlpUrl = `https://www.facebook.com/watch/?v=${vidM[1]}`;
          }
        }
      } catch {}
    }
    const raw = await runYtDlpJson(ytDlpBin, ytdlpUrl);
    if (raw) {
      return buildYtDlpMediaInfo(ytdlpUrl, raw);
    }
  }

  // 8. YouTube fallback via healthy Piped APIs
  if (ytId) {
    const piped = await resolveYouTubeViaPiped(ytId, targetUrl);
    if (piped) return piped;
  }

  // 9. Generic Social HTML OG video/photo extractor
  const htmlSocial = await resolveSocialHtmlFallback(targetUrl);
  if (htmlSocial) return htmlSocial;

  // 10. Direct media probe fallback for non-extension URLs
  const direct = await resolveDirectMedia(targetUrl);
  if (direct) return direct;

  throw new Error('EXTRACTION_FAILED');
}

function runFfmpeg(args: string[], signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    const child = spawn('ffmpeg', args, { stdio: ['ignore', 'ignore', 'pipe'] });
    let errText = '';
    const onAbort = () => {
      child.kill('SIGKILL');
      reject(new Error('CANCELLED'));
    };
    if (signal) {
      if (signal.aborted) return onAbort();
      signal.addEventListener('abort', onAbort, { once: true });
    }
    child.stderr.on('data', (c) => {
      errText += c.toString();
    });
    child.on('close', (code) => {
      if (signal) signal.removeEventListener('abort', onAbort);
      if (code === 0) resolve();
      else reject(new Error(errText.slice(-300) || `ffmpeg exited with code ${code}`));
    });
    child.on('error', (err) => {
      if (signal) signal.removeEventListener('abort', onAbort);
      reject(err);
    });
  });
}

async function embedCoverArtIntoMedia(
  mediaPath: string,
  info: MediaInfoResult,
  mode: 'video' | 'audio' | 'image',
  workDir: string,
  signal?: AbortSignal
): Promise<void> {
  if (mode === 'image') return;
  const thumbUrl = String(info.thumbnail || '').trim();
  if (!/^https?:\/\//i.test(thumbUrl)) return;
  const ext = path.extname(mediaPath).toLowerCase();
  if (ext !== '.mp4' && ext !== '.mp3' && ext !== '.m4a') return;

  const rawThumbPath = path.join(workDir, 'cover_raw.img');
  const jpgThumbPath = path.join(workDir, 'cover_art.jpg');
  const outTaggedPath = path.join(workDir, `tagged_output${ext}`);

  try {
    const referer = inferCdnReferer(thumbUrl);
    const headers: Record<string, string> = {
      'User-Agent': info.userAgent || DESKTOP_CHROME_UA,
      Accept: 'image/*,*/*;q=0.8',
    };
    if (referer) headers.Referer = referer;
    let res = await fetch(thumbUrl, { headers, redirect: 'follow', signal });
    if (!res.ok) {
      res = await fetch(thumbUrl, {
        headers: { 'User-Agent': DESKTOP_CHROME_UA, Accept: 'image/*,*/*;q=0.8' },
        redirect: 'follow',
        signal,
      });
    }
    if (!res.ok) return;
    const rawBuf = Buffer.from(await res.arrayBuffer());
    if (rawBuf.byteLength < 128 || rawBuf.byteLength > 8 * 1024 * 1024) return;
    await fsp.writeFile(rawThumbPath, rawBuf);

    // Normalize WebP/PNG/JPEG to baseline RGB JPEG capped at 1080px for max player compatibility
    await runFfmpeg(
      [
        '-y',
        '-i',
        rawThumbPath,
        '-frames:v',
        '1',
        '-vf',
        "scale='min(1080,iw)':'-2'",
        '-q:v',
        '2',
        '-pix_fmt',
        'yuvj420p',
        jpgThumbPath,
      ],
      signal
    );
    if (!fs.existsSync(jpgThumbPath) || (await fsp.stat(jpgThumbPath)).size < 128) return;

    const titleMeta = String(info.title || '').trim().slice(0, 120);
    const artistMeta = String(info.author || info.platformEn || '').trim().slice(0, 100);
    const metaArgs: string[] = [];
    if (titleMeta) metaArgs.push('-metadata', `title=${titleMeta}`);
    if (artistMeta) metaArgs.push('-metadata', `artist=${artistMeta}`);

    if (ext === '.mp3') {
      await runFfmpeg(
        [
          '-y',
          '-i',
          mediaPath,
          '-i',
          jpgThumbPath,
          '-map',
          '0:a',
          '-map',
          '1:v',
          '-c:a',
          'copy',
          '-c:v',
          'mjpeg',
          '-id3v2_version',
          '3',
          '-metadata:s:v',
          'title=Album cover',
          '-metadata:s:v',
          'comment=Cover (front)',
          ...metaArgs,
          outTaggedPath,
        ],
        signal
      );
    } else if (ext === '.m4a') {
      await runFfmpeg(
        [
          '-y',
          '-i',
          mediaPath,
          '-i',
          jpgThumbPath,
          '-map',
          '0:a',
          '-map',
          '1:v',
          '-c:a',
          'copy',
          '-c:v',
          'copy',
          '-disposition:v:0',
          'attached_pic',
          ...metaArgs,
          '-movflags',
          '+faststart',
          '-f',
          'ipod',
          outTaggedPath,
        ],
        signal
      );
    } else {
      await runFfmpeg(
        [
          '-y',
          '-i',
          mediaPath,
          '-i',
          jpgThumbPath,
          '-map',
          '0',
          '-map',
          '1',
          '-c',
          'copy',
          '-disposition:v:1',
          'attached_pic',
          ...metaArgs,
          '-movflags',
          '+faststart',
          outTaggedPath,
        ],
        signal
      );
    }

    if (fs.existsSync(outTaggedPath)) {
      const origStat = await fsp.stat(mediaPath);
      const taggedStat = await fsp.stat(outTaggedPath);
      if (taggedStat.size > origStat.size) {
        await fsp.rename(outTaggedPath, mediaPath);
      }
    }
  } catch {
    // Keep original media file intact if cover embedding fails
  } finally {
    await fsp.unlink(rawThumbPath).catch(() => {});
    await fsp.unlink(jpgThumbPath).catch(() => {});
    await fsp.unlink(outTaggedPath).catch(() => {});
  }
}

async function downloadStreamToFile(
  streamUrl: string,
  destPath: string,
  job: DownloadJob,
  startPct: number,
  endPct: number,
  customUserAgent?: string
): Promise<void> {
  const controller = new AbortController();
  job.abortController = controller;

  const isGoogleVideo = streamUrl.toLowerCase().includes('googlevideo.com');
  const shouldTryChunked =
    isGoogleVideo ||
    (!/\.(?:jpe?g|png|webp|gif|svg)(?:\?|$)/i.test(streamUrl) &&
      !destPath.endsWith('raw_image.bin'));
  const referer = inferCdnReferer(streamUrl);
  let activeUa = customUserAgent || DESKTOP_CHROME_UA;
  // 2 MB chunks bypass YouTube throttling with half the round-trips; 4 MB for other Range-capable streams
  const CHUNK_SIZE = isGoogleVideo ? 2 * 1024 * 1024 : 4 * 1024 * 1024;
  const RETRY_DELAYS_MS = [350, 800, 1600, 3000, 5000, 7000];
  const retryUasPool = isGoogleVideo
    ? [INNERTUBE_VR_UA, INNERTUBE_ANDROID_UA, INNERTUBE_IOS_UA, MOBILE_CHROME_UA, DESKTOP_CHROME_UA]
    : [FB_EXTERNAL_HIT_UA, MOBILE_CHROME_UA, DESKTOP_CHROME_UA];

  const isPausedOrCancelled = () =>
    (job.status as DownloadJob['status']) === 'paused' ||
    (job.status as DownloadJob['status']) === 'cancelled';
  const stopErr = () =>
    new Error((job.status as DownloadJob['status']) === 'paused' ? 'PAUSED' : 'CANCELLED');
  const isPauseAbort = (err: any) =>
    (job.status as DownloadJob['status']) === 'paused' ||
    err?.message === 'PAUSED' ||
    (err?.name === 'AbortError' && (job.status as DownloadJob['status']) === 'paused');

  const sleepAbortable = async (ms: number) => {
    const step = 100;
    let elapsed = 0;
    while (elapsed < ms) {
      if (isPausedOrCancelled()) throw stopErr();
      await new Promise((r) => setTimeout(r, Math.min(step, ms - elapsed)));
      elapsed += step;
    }
  };

  const fetchWithRetry = async (extraHeaders: Record<string, string> = {}) => {
    const headers: Record<string, string> = {
      'User-Agent': activeUa,
      'Accept-Language': 'en-US,en;q=0.9',
      ...extraHeaders,
    };
    if (referer) headers.Referer = referer;
    let res = await fetch(streamUrl, { headers, signal: controller.signal });
    if (res.status === 403 || res.status === 400 || res.status === 429) {
      for (const ua of retryUasPool) {
        if (isPausedOrCancelled()) throw stopErr();
        const retryHeaders: Record<string, string> = {
          'User-Agent': ua,
          'Accept-Language': 'en-US,en;q=0.9',
          ...extraHeaders,
        };
        if (referer) retryHeaders.Referer = referer;
        res = await fetch(streamUrl, { headers: retryHeaders, signal: controller.signal });
        if (res.ok && res.body) {
          activeUa = ua;
          break;
        }
      }
    }
    return res;
  };

  let existingBytes = 0;
  try {
    if (fs.existsSync(destPath)) {
      existingBytes = fs.statSync(destPath).size;
    }
  } catch {}

  if (shouldTryChunked) {
    const firstRangeEnd = existingBytes + CHUNK_SIZE - 1;
    let firstRes: Response | null = null;
    for (let attempt = 0; attempt < 3; attempt++) {
      try {
        firstRes = await fetchWithRetry({ Range: `bytes=${existingBytes}-${firstRangeEnd}` });
        if (firstRes.status === 416 || firstRes.status === 206 || (firstRes.ok && firstRes.status === 200)) {
          break;
        }
      } catch (e: any) {
        if (isPausedOrCancelled() || e?.name === 'AbortError') throw e;
      }
      if (attempt < 2) await sleepAbortable(RETRY_DELAYS_MS[attempt]);
    }
    if (firstRes && firstRes.status === 416 && existingBytes > 0) {
      job.progress = endPct;
      return;
    }
    if (firstRes && firstRes.status === 206 && firstRes.body) {
      const ct206 = (firstRes.headers.get('content-type') || '').toLowerCase();
      if (ct206.startsWith('text/html') || ct206.startsWith('application/xhtml') || ct206.startsWith('application/json')) {
        throw new Error('INVALID_MEDIA_CONTENT_TYPE');
      }
      const cr = firstRes.headers.get('content-range') || '';
      const totalMatch = cr.match(/\/(\d+)$/);
      const totalBytes = totalMatch ? Number(totalMatch[1]) : 0;
      const isAppend = existingBytes > 0;
      const outStream = fs.createWriteStream(destPath, isAppend ? { flags: 'a' } : undefined);
      let downloaded = isAppend ? existingBytes : 0;
      let lastTick = Date.now();
      let lastBytes = downloaded;

      const writeBuf = (buf: Buffer) =>
        new Promise<void>((resolve, reject) => {
          const ok = outStream.write(buf, (err) => (err ? reject(err) : resolve()));
          if (!ok) outStream.once('drain', resolve);
        });

      const updateStats = (overrideDownloaded?: number) => {
        const cur = typeof overrideDownloaded === 'number' ? overrideDownloaded : downloaded;
        job.downloadedBytes = cur;
        if (totalBytes > 0) job.totalBytes = totalBytes;
        const now = Date.now();
        if (now - lastTick >= 150) {
          const dt = (now - lastTick) / 1000;
          const speedBps = dt > 0 ? (cur - lastBytes) / dt : 0;
          const speedMBs = (speedBps / (1024 * 1024)).toFixed(1);
          job.speedMBs = Number(speedMBs) > 0 ? speedMBs : '0.1';
          if (totalBytes > 0) {
            const ratio = Math.min(1, cur / totalBytes);
            job.progress = Math.min(endPct, startPct + ratio * (endPct - startPct));
            job.etaSec = speedBps > 0 ? Math.max(1, Math.round((totalBytes - cur) / speedBps)) : null;
          }
          lastTick = now;
          lastBytes = cur;
        }
      };

      const readChunkAtomically = async (resp: Response, expectedStart: number, expectedEnd: number): Promise<Buffer> => {
        if (!resp.body) throw new Error('EMPTY_CHUNK_BODY');
        const parts: Buffer[] = [];
        let got = 0;
        const reader = resp.body.getReader();
        while (true) {
          if (isPausedOrCancelled()) {
            await reader.cancel().catch(() => {});
            throw stopErr();
          }
          const { done, value } = await reader.read();
          if (done) break;
          if (value && value.byteLength > 0) {
            parts.push(Buffer.from(value));
            got += value.byteLength;
            updateStats(downloaded + got);
          }
        }
        const expectedLen = expectedEnd >= expectedStart ? expectedEnd - expectedStart + 1 : 0;
        if (got === 0) throw new Error('EMPTY_CHUNK_BODY');
        if (totalBytes > 0 && expectedLen > 0 && resp.status === 206 && got < expectedLen) {
          throw new Error(`SHORT_CHUNK_${got}_OF_${expectedLen}`);
        }
        return Buffer.concat(parts, got);
      };

      try {
        if (isPausedOrCancelled()) throw stopErr();
        const firstBuf = await readChunkAtomically(
          firstRes,
          existingBytes,
          totalBytes > 0 ? Math.min(totalBytes - 1, firstRangeEnd) : firstRangeEnd
        );
        if (isPausedOrCancelled()) throw stopErr();
        await writeBuf(firstBuf);
        downloaded += firstBuf.byteLength;
        updateStats();

        while (totalBytes > 0 && downloaded < totalBytes) {
          if (isPausedOrCancelled()) throw stopErr();
          const end = Math.min(totalBytes - 1, downloaded + CHUNK_SIZE - 1);
          let chunkBuf: Buffer | null = null;
          let lastChunkErr: any = null;
          for (let attempt = 0; attempt < RETRY_DELAYS_MS.length; attempt++) {
            try {
              const reqUa =
                attempt >= 2 ? retryUasPool[(attempt - 2) % retryUasPool.length] : activeUa;
              const reqHeaders: Record<string, string> = {
                'User-Agent': reqUa,
                'Accept-Language': 'en-US,en;q=0.9',
                Range: `bytes=${downloaded}-${end}`,
              };
              if (referer) reqHeaders.Referer = referer;
              const cRes = await fetch(streamUrl, {
                headers: reqHeaders,
                signal: controller.signal,
              });
              if (cRes.status === 206) {
                chunkBuf = await readChunkAtomically(cRes, downloaded, end);
                activeUa = reqUa;
                break;
              }
              if (cRes.status === 200 && downloaded === 0) {
                chunkBuf = await readChunkAtomically(cRes, 0, totalBytes - 1);
                activeUa = reqUa;
                break;
              }
              lastChunkErr = new Error(`CHUNK_HTTP_${cRes.status}`);
              if (cRes.status === 403 || cRes.status === 400 || cRes.status === 429) {
                activeUa = retryUasPool[attempt % retryUasPool.length];
              }
            } catch (e: any) {
              if (isPausedOrCancelled() || e?.name === 'AbortError') throw e;
              lastChunkErr = e;
            }
            if (attempt < RETRY_DELAYS_MS.length - 1) {
              await sleepAbortable(RETRY_DELAYS_MS[attempt]);
            }
          }
          if (isPausedOrCancelled()) throw stopErr();
          if (!chunkBuf || chunkBuf.byteLength === 0) {
            throw lastChunkErr || new Error('CHUNK_DOWNLOAD_FAILED');
          }
          await writeBuf(chunkBuf);
          downloaded += chunkBuf.byteLength;
          updateStats();
        }
        await new Promise<void>((resolve) => outStream.end(resolve));
        job.progress = endPct;
        return;
      } catch (err) {
        if (isPauseAbort(err)) {
          await new Promise<void>((resolve) => outStream.end(resolve)).catch(() => {});
          throw new Error('PAUSED');
        }
        if ((job.status as DownloadJob['status']) === 'cancelled' || (err as any)?.message === 'CANCELLED') {
          outStream.destroy();
          if (fs.existsSync(destPath)) await fsp.unlink(destPath).catch(() => {});
          throw err;
        }
        // Preserve partial bytes on transient errors so retry can resume cleanly
        await new Promise<void>((resolve) => outStream.end(resolve)).catch(() => {});
        throw err;
      }
    }
    if (firstRes && firstRes.ok && firstRes.body && firstRes.status === 200) {
      // Server returned full body even with Range header — stream it directly
      const ct200 = (firstRes.headers.get('content-type') || '').toLowerCase();
      if (ct200.startsWith('text/html') || ct200.startsWith('application/xhtml') || ct200.startsWith('application/json')) {
        throw new Error('INVALID_MEDIA_CONTENT_TYPE');
      }
      const totalBytes = Number(firstRes.headers.get('content-length')) || 0;
      let downloaded = 0;
      let lastTick = Date.now();
      let lastBytes = 0;
      const outStream = fs.createWriteStream(destPath);
      const reader = firstRes.body.getReader();
      try {
        while (true) {
          if (isPausedOrCancelled()) throw stopErr();
          const { done, value } = await reader.read();
          if (done) break;
          if (value) {
            await new Promise<void>((resolve, reject) => {
              const ok = outStream.write(Buffer.from(value), (err) => (err ? reject(err) : resolve()));
              if (!ok) outStream.once('drain', resolve);
            });
            downloaded += value.byteLength;
            job.downloadedBytes = downloaded;
            if (totalBytes > 0) job.totalBytes = totalBytes;
            const now = Date.now();
            if (now - lastTick >= 200) {
              const dt = (now - lastTick) / 1000;
              const speedBps = dt > 0 ? (downloaded - lastBytes) / dt : 0;
              const speedMBs = (speedBps / (1024 * 1024)).toFixed(1);
              job.speedMBs = Number(speedMBs) > 0 ? speedMBs : '0.1';
              if (totalBytes > 0) {
                job.progress = Math.min(endPct, startPct + Math.min(1, downloaded / totalBytes) * (endPct - startPct));
                job.etaSec = speedBps > 0 ? Math.max(1, Math.round((totalBytes - downloaded) / speedBps)) : null;
              }
              lastTick = now;
              lastBytes = downloaded;
            }
          }
        }
        await new Promise<void>((resolve) => outStream.end(resolve));
        job.progress = endPct;
        return;
      } catch (err) {
        if (isPauseAbort(err)) {
          await new Promise<void>((resolve) => outStream.end(resolve)).catch(() => {});
          throw new Error('PAUSED');
        }
        if ((job.status as DownloadJob['status']) === 'cancelled' || (err as any)?.message === 'CANCELLED') {
          outStream.destroy();
          if (fs.existsSync(destPath)) await fsp.unlink(destPath).catch(() => {});
          throw err;
        }
        await new Promise<void>((resolve) => outStream.end(resolve)).catch(() => {});
        throw err;
      }
    }
  }

  let res = existingBytes > 0
    ? await fetchWithRetry({ Range: `bytes=${existingBytes}-` })
    : await fetchWithRetry();

  if (res.status === 416 && existingBytes > 0) {
    job.progress = endPct;
    return;
  }

  if (!res.ok && res.status !== 206 && existingBytes > 0) {
    res = await fetchWithRetry();
  }

  if ((!res.ok && res.status !== 206) || !res.body) {
    throw new Error(`HTTP ${res.status}`);
  }
  const ctFinal = (res.headers.get('content-type') || '').toLowerCase();
  if (ctFinal.startsWith('text/html') || ctFinal.startsWith('application/xhtml') || ctFinal.startsWith('application/json')) {
    throw new Error('INVALID_MEDIA_CONTENT_TYPE');
  }

  const isAppend = res.status === 206 && existingBytes > 0;
  let totalBytes = 0;
  if (isAppend) {
    const cr = res.headers.get('content-range') || '';
    const totalMatch = cr.match(/\/(\d+)$/);
    const remLen = Number(res.headers.get('content-length')) || 0;
    totalBytes = totalMatch ? Number(totalMatch[1]) : remLen > 0 ? existingBytes + remLen : 0;
  } else {
    totalBytes = Number(res.headers.get('content-length')) || 0;
  }

  let downloaded = isAppend ? existingBytes : 0;
  const startedAt = Date.now();
  let lastTick = startedAt;
  let lastBytes = downloaded;

  const outStream = fs.createWriteStream(destPath, isAppend ? { flags: 'a' } : undefined);
  const reader = res.body.getReader();

  try {
    while (true) {
      if (isPausedOrCancelled()) {
        throw stopErr();
      }
      const { done, value } = await reader.read();
      if (done) break;
      if (value) {
        await new Promise<void>((resolve, reject) => {
          const ok = outStream.write(Buffer.from(value), (err) => (err ? reject(err) : resolve()));
          if (!ok) outStream.once('drain', resolve);
        });
        downloaded += value.byteLength;
        job.downloadedBytes = downloaded;
        if (totalBytes > 0) job.totalBytes = totalBytes;

        const now = Date.now();
        if (now - lastTick >= 200) {
          const dt = (now - lastTick) / 1000;
          const bytesDelta = downloaded - lastBytes;
          const speedBps = dt > 0 ? bytesDelta / dt : 0;
          const speedMBs = (speedBps / (1024 * 1024)).toFixed(1);
          job.speedMBs = Number(speedMBs) > 0 ? speedMBs : '0.1';

          if (totalBytes > 0) {
            const ratio = Math.min(1, downloaded / totalBytes);
            job.progress = Math.min(endPct, startPct + ratio * (endPct - startPct));
            const remainingBytes = Math.max(0, totalBytes - downloaded);
            job.etaSec = speedBps > 0 ? Math.max(1, Math.round(remainingBytes / speedBps)) : null;
          } else {
            job.etaSec = null;
          }
          lastTick = now;
          lastBytes = downloaded;
        }
      }
    }
    await new Promise<void>((resolve) => outStream.end(resolve));
    job.progress = endPct;
  } catch (err) {
    if (isPauseAbort(err)) {
      await new Promise<void>((resolve) => outStream.end(resolve)).catch(() => {});
      throw new Error('PAUSED');
    }
    outStream.destroy();
    if (fs.existsSync(destPath)) {
      await fsp.unlink(destPath).catch(() => {});
    }
    throw err;
  }
}

async function processDownloadJob(
  job: DownloadJob,
  info: MediaInfoResult,
  mode: 'video' | 'audio' | 'image',
  qualityKey: string
) {
  const workDir = path.join(TMP_DIR, job.id);
  await fsp.mkdir(workDir, { recursive: true });
  if (!job.completedParts) job.completedParts = new Set<string>();

  try {
    if (mode === 'image') {
      const idxM = qualityKey.match(/^(?:img-|media-)(\d+)$/);
      const itemIdx = idxM ? Number(idxM[1]) - (qualityKey.startsWith('img-') ? 1 : 0) : 0;
      const chosenImg =
        info.imageOptions?.find((o) => o.key === qualityKey) ||
        (info.mediaItems?.[itemIdx]?.type === 'image' ? info.mediaItems[itemIdx] : undefined) ||
        info.imageOptions?.[0];
      const imgUrl = chosenImg?.directUrl || info.thumbnail || info.fallbackStreamUrl;
      if (!imgUrl) throw new Error('NO_IMAGE_URL');

      const tmpRaw = path.join(workDir, 'raw_image.bin');
      job.status = 'downloading';
      job.phase = 'downloading';
      await downloadStreamToFile(imgUrl, tmpRaw, job, 0, 95, chosenImg?.userAgent || info.userAgent);

      const detected = await sniffImageFile(tmpRaw);
      const finalExt = detected?.ext || 'jpg';
      const finalMime = detected?.mime || 'image/jpeg';
      job.filename = job.filename.replace(/\.[^.]+$/, '') + `.${finalExt}`;
      job.mimeType = finalMime;
      const finalPath = path.join(workDir, job.filename);
      await fsp.rename(tmpRaw, finalPath);
      const stat = await fsp.stat(finalPath);
      if (stat.size <= 0) throw new Error('EMPTY_IMAGE');

      job.filePath = finalPath;
      job.fileSize = stat.size;
      job.progress = 100;
      job.etaSec = 0;
      job.status = 'ready';
      job.phase = 'complete';
      return;
    }

    // Direct / Piped / TikWM / FxTwitter direct-stream engines (with automatic yt-dlp fallback on stream error)
    if (info.engine !== 'yt-dlp') {
      try {
        if (mode === 'video') {
          const mediaIdxM = qualityKey.match(/^media-(\d+)$/);
          const mediaSlide = mediaIdxM ? info.mediaItems?.[Number(mediaIdxM[1])] : undefined;
          const chosen = mediaSlide?.type === 'video'
            ? undefined
            : info.videoOptions.find((v) => v.key === qualityKey) || info.videoOptions[0];
          const videoStreamUrl =
            (mediaSlide?.type === 'video' ? mediaSlide.directUrl : undefined) ||
            chosen?.directUrl ||
            info.fallbackStreamUrl;
          if (!videoStreamUrl) throw new Error('NO_STREAM');

          const finalPath = path.join(workDir, job.filename);
          job.status = 'downloading';
          job.phase = 'downloading';

          const ua = mediaSlide?.userAgent || chosen?.userAgent || info.userAgent;

          if (chosen?.audioUrl && chosen.audioUrl !== videoStreamUrl) {
            // Adaptive separate video + audio -> download both & mux via ffmpeg
            const vTmp = path.join(workDir, 'video.mp4');
            const aTmp = path.join(workDir, 'audio.media');
            if (!job.completedParts.has('video') || !fs.existsSync(vTmp)) {
              await downloadStreamToFile(videoStreamUrl, vTmp, job, 0, 70, ua);
              job.completedParts.add('video');
            }
            if (!job.completedParts.has('audio') || !fs.existsSync(aTmp)) {
              await downloadStreamToFile(chosen.audioUrl, aTmp, job, 70, 90, chosen.audioUserAgent || ua);
              job.completedParts.add('audio');
            }
            job.status = 'extracting';
            job.phase = 'extracting';
            job.etaSec = 2;
            const ac = new AbortController();
            job.abortController = ac;
            try {
              await runFfmpeg(
                ['-y', '-i', vTmp, '-i', aTmp, '-c', 'copy', '-movflags', '+faststart', finalPath],
                ac.signal
              );
            } catch (muxErr: any) {
              if ((job.status as DownloadJob['status']) === 'paused' || (job.status as DownloadJob['status']) === 'cancelled') {
                throw muxErr;
              }
              await runFfmpeg(
                ['-y', '-i', vTmp, '-i', aTmp, '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k', '-movflags', '+faststart', finalPath],
                ac.signal
              );
            }
            await fsp.unlink(vTmp).catch(() => {});
            await fsp.unlink(aTmp).catch(() => {});
          } else {
            await downloadStreamToFile(videoStreamUrl, finalPath, job, 0, 99, ua);
          }

          job.status = 'extracting';
          job.phase = 'extracting';
          await embedCoverArtIntoMedia(finalPath, info, 'video', workDir, job.abortController?.signal);

          const stat = await fsp.stat(finalPath);
          job.filePath = finalPath;
          job.fileSize = stat.size;
          job.downloadedBytes = stat.size;
          job.totalBytes = stat.size;
          job.progress = 100;
          job.etaSec = 0;
          job.status = 'ready';
          job.phase = 'complete';
          return;
        } else {
          // Two-stage Video-to-Audio pipeline:
          // Stage 1: Extract clean audio-only container (strip all video/subtitle streams first)
          // Stage 2: Convert clean audio into requested target codec (MP3 / M4A / Opus)
          const rawCandidates = [
            info.fallbackAudioUrl,
            info.fallbackStreamUrl,
            info.videoOptions[0]?.directUrl,
            info.previewUrl,
          ].filter((u, idx, arr): u is string => Boolean(u) && arr.indexOf(u) === idx);
          if (rawCandidates.length === 0) throw new Error('NO_AUDIO_STREAM');

          const rawTmp = path.join(workDir, 'source.media');
          const stage1Audio = path.join(workDir, 'stage1_audio.m4a');
          const finalPath = path.join(workDir, job.filename);

          const ffmpegStage2Args: Record<string, string[]> = {
            'mp3-320': ['-vn', '-sn', '-dn', '-c:a', 'libmp3lame', '-b:a', '320k', '-ar', '44100', '-f', 'mp3', finalPath],
            'mp3-192': ['-vn', '-sn', '-dn', '-c:a', 'libmp3lame', '-b:a', '192k', '-ar', '44100', '-f', 'mp3', finalPath],
            m4a: ['-vn', '-sn', '-dn', '-c:a', 'aac', '-b:a', '192k', '-movflags', '+faststart', '-f', 'ipod', finalPath],
            opus: ['-vn', '-sn', '-dn', '-c:a', 'libopus', '-b:a', '128k', '-f', 'ogg', finalPath],
          };
          const codecArgs = ffmpegStage2Args[qualityKey] || ffmpegStage2Args['mp3-192'];

          let audioSucceeded = false;
          let lastAudioErr: any = null;
          for (const candidateUrl of rawCandidates) {
            const isHls = /\.m3u8(\?|$)/i.test(candidateUrl) || candidateUrl.includes('/api/manifest/hls');
            try {
              const ac = new AbortController();
              job.abortController = ac;

              // Stage 1: Download & extract clean standalone audio track
              await fsp.unlink(stage1Audio).catch(() => {});
              if (isHls) {
                job.status = 'extracting';
                job.phase = 'extracting';
                job.etaSec = 8;
                const ua = info.userAgent || INNERTUBE_IOS_UA;
                try {
                  await runFfmpeg(
                    ['-y', '-user_agent', ua, '-i', candidateUrl, '-vn', '-sn', '-dn', '-c:a', 'copy', '-movflags', '+faststart', '-f', 'ipod', stage1Audio],
                    ac.signal
                  );
                } catch (e: any) {
                  if ((job.status as DownloadJob['status']) === 'paused' || (job.status as DownloadJob['status']) === 'cancelled') throw e;
                  await runFfmpeg(
                    ['-y', '-user_agent', ua, '-i', candidateUrl, '-vn', '-sn', '-dn', '-c:a', 'aac', '-b:a', '192k', '-movflags', '+faststart', '-f', 'ipod', stage1Audio],
                    ac.signal
                  );
                }
              } else {
                job.status = 'downloading';
                job.phase = 'downloading';
                await fsp.unlink(rawTmp).catch(() => {});
                await downloadStreamToFile(candidateUrl, rawTmp, job, 0, 72, info.userAgent);
                job.completedParts.add('rawAudio');

                job.status = 'extracting';
                job.phase = 'extracting';
                job.progress = Math.max(job.progress, 78);
                job.etaSec = 4;

                try {
                  await runFfmpeg(
                    ['-y', '-i', rawTmp, '-vn', '-sn', '-dn', '-c:a', 'copy', '-movflags', '+faststart', '-f', 'ipod', stage1Audio],
                    ac.signal
                  );
                } catch (demuxErr: any) {
                  if ((job.status as DownloadJob['status']) === 'paused' || (job.status as DownloadJob['status']) === 'cancelled') throw demuxErr;
                  await runFfmpeg(
                    ['-y', '-i', rawTmp, '-vn', '-sn', '-dn', '-c:a', 'aac', '-b:a', '192k', '-movflags', '+faststart', '-f', 'ipod', stage1Audio],
                    ac.signal
                  );
                }
                await fsp.unlink(rawTmp).catch(() => {});
              }

              // Stage 2: Fast remux or convert standalone audio to final target format
              job.progress = Math.max(job.progress, 88);
              job.etaSec = 2;
              if (qualityKey === 'm4a' && fs.existsSync(stage1Audio) && (await fsp.stat(stage1Audio)).size > 256) {
                await fsp.rename(stage1Audio, finalPath);
              } else {
                const encodeInput = fs.existsSync(stage1Audio) ? stage1Audio : rawTmp;
                await runFfmpeg(['-y', '-i', encodeInput, ...codecArgs], ac.signal);
              }

              if (fs.existsSync(finalPath) && (await fsp.stat(finalPath)).size > 256) {
                audioSucceeded = true;
                break;
              }
            } catch (audErr: any) {
              if (
                audErr?.message === 'CANCELLED' ||
                audErr?.message === 'PAUSED' ||
                (job.status as DownloadJob['status']) === 'cancelled' ||
                (job.status as DownloadJob['status']) === 'paused'
              ) {
                throw audErr;
              }
              lastAudioErr = audErr;
            } finally {
              await fsp.unlink(rawTmp).catch(() => {});
              await fsp.unlink(stage1Audio).catch(() => {});
            }
          }

          if (!audioSucceeded) {
            throw lastAudioErr || new Error('AUDIO_CANDIDATES_FAILED');
          }

          job.status = 'extracting';
          job.phase = 'extracting';
          await embedCoverArtIntoMedia(finalPath, info, 'audio', workDir, job.abortController?.signal);

          const stat = await fsp.stat(finalPath);
          job.filePath = finalPath;
          job.fileSize = stat.size;
          job.downloadedBytes = stat.size;
          job.totalBytes = stat.size;
          job.progress = 100;
          job.etaSec = 0;
          job.status = 'ready';
          job.phase = 'complete';
          return;
        }
      } catch (directErr: any) {
        if (
          (job.status as DownloadJob['status']) === 'cancelled' ||
          (job.status as DownloadJob['status']) === 'paused' ||
          directErr?.message === 'CANCELLED' ||
          directErr?.message === 'PAUSED'
        ) {
          throw directErr;
        }
        // Invalidate stale cache and fall through to yt-dlp engine below
        resolvedInfoCache.delete(normalizeUrl(info.url));
      }
    }

    // Engine: yt-dlp (with --continue so paused .part downloads resume seamlessly)
    const ytDlpBin = await ensureYtDlp();
    if (!ytDlpBin) throw new Error('YTDLP_UNAVAILABLE');

    const outTemplate = path.join(workDir, 'output.%(ext)s');
    const isYtUrl = /(?:youtube\.com|youtu\.be)/i.test(info.url);
    const buildYtDlpArgs = (extraArgs: string[]): string[] => {
      const a: string[] = [
        '-4',
        '--continue',
        '--http-chunk-size',
        '4M',
        '--retries',
        '10',
        '--fragment-retries',
        '10',
        '--retry-sleep',
        'http:exp=1:12',
        '--file-access-retries',
        '5',
        '--socket-timeout',
        '30',
        '--concurrent-fragments',
        '4',
        '--newline',
        '--progress',
        '--no-playlist',
        '--no-warnings',
        '--js-runtimes',
        `node:${process.execPath}`,
        '--user-agent',
        DESKTOP_CHROME_UA,
        ...(isYtUrl ? [] : ['--add-header', 'Accept-Language:en-US,en;q=0.9']),
        ...(/vimeo\.com/i.test(info.url) ? ['--referer', 'https://vimeo.com/'] : []),
        ...(/(?:reddit\.com|redd\.it)/i.test(info.url) ? ['--referer', 'https://www.reddit.com/'] : []),
        ...extraArgs,
        '-o',
        outTemplate,
      ];

      if (process.env.YT_COOKIES_FILE && fs.existsSync(process.env.YT_COOKIES_FILE)) {
        a.push('--cookies', process.env.YT_COOKIES_FILE);
      }

      if (mode === 'video') {
        const h = parseInt(qualityKey, 10);
        if (Number.isFinite(h) && h > 0) {
          a.push(
            '-S',
            `lang,vcodec:h264,res:${h},fps,acodec:aac,ext:mp4:m4a`,
            '-f',
            `bv*[height<=${h}][vcodec^=avc1]+ba[format_note*=original][ext=m4a]/bv*[height<=${h}][vcodec^=avc1]+ba[ext=m4a][format_note!*=dubbed]/bv*[height<=${h}][vcodec^=avc1]+ba[ext=m4a]/bv*[height<=${h}][ext=mp4]+ba[format_note*=original][ext=m4a]/bv*[height<=${h}][ext=mp4]+ba[ext=m4a][format_note!*=dubbed]/b[height<=${h}][ext=mp4]/bv*[height<=${h}]+ba[format_note*=original]/bv*[height<=${h}]+ba[format_note!*=dubbed]/bv*[height<=${h}]+ba/b`
          );
        } else {
          a.push(
            '-S',
            'lang,vcodec:h264,fps,acodec:aac,ext:mp4:m4a',
            '-f',
            'bv*[vcodec^=avc1]+ba[format_note*=original][ext=m4a]/bv*[vcodec^=avc1]+ba[ext=m4a][format_note!*=dubbed]/bv*[vcodec^=avc1]+ba[ext=m4a]/bv*[ext=mp4]+ba[format_note*=original][ext=m4a]/bv*[ext=mp4]+ba[ext=m4a][format_note!*=dubbed]/b[ext=mp4]/bv*+ba[format_note*=original]/bv*+ba[format_note!*=dubbed]/bv*+ba/b'
          );
        }
        a.push('--merge-output-format', 'mp4');
      } else {
        const audioFmt =
          qualityKey === 'm4a' ? 'm4a' : qualityKey === 'opus' ? 'opus' : 'mp3';
        const audioQ = qualityKey === 'mp3-320' ? '320K' : qualityKey === 'mp3-192' ? '192K' : '0';
        a.push(
          '-S',
          'lang,abr,acodec:aac',
          '-f',
          'ba[format_note*=original]/ba[format_note!*=dubbed]/ba/b',
          '-x',
          '--audio-format',
          audioFmt,
          '--audio-quality',
          audioQ,
          '--no-keep-video'
        );
      }
      a.push(info.url);
      return a;
    };

    const runYtDlpProcess = (args: string[]) =>
      new Promise<void>((resolve, reject) => {
        const child = spawn(ytDlpBin, args, { stdio: ['ignore', 'pipe', 'pipe'] });
        job.childProcess = child;
        let errBuf = '';

        const parseLine = (line: string) => {
          if ((job.status as DownloadJob['status']) === 'paused' || (job.status as DownloadJob['status']) === 'cancelled') {
            return;
          }
          const dlMatch = line.match(
            /\[download\]\s+(\d+(?:\.\d+)?)%(?:\s+of\s+~?\s*([\d.]+)\s*(KiB|MiB|GiB|KB|MB|GB|B))?(?:.*?at\s+([\d.]+)(\w+\/s))?(?:.*?ETA\s+(\d+:\d+))?/i
          );
          if (dlMatch) {
            const pct = parseFloat(dlMatch[1]);
            job.progress = mode === 'audio' ? Math.min(85, pct * 0.85) : Math.min(96, pct * 0.96);
            if (dlMatch[2] && dlMatch[3]) {
              const sizeVal = parseFloat(dlMatch[2]);
              const sUnit = dlMatch[3].toLowerCase();
              const mult =
                sUnit === 'gib' || sUnit === 'gb'
                  ? 1024 * 1024 * 1024
                  : sUnit === 'mib' || sUnit === 'mb'
                    ? 1024 * 1024
                    : sUnit === 'kib' || sUnit === 'kb'
                      ? 1024
                      : 1;
              const totB = Math.round(sizeVal * mult);
              if (totB > 0) {
                job.totalBytes = totB;
                job.downloadedBytes = Math.round((Math.min(100, pct) / 100) * totB);
              }
            }
            if (dlMatch[4] && dlMatch[5]) {
              const val = parseFloat(dlMatch[4]);
              const unit = dlMatch[5].toLowerCase();
              job.speedMBs = unit.startsWith('k')
                ? (val / 1024).toFixed(1)
                : unit.startsWith('g')
                  ? (val * 1024).toFixed(1)
                  : val.toFixed(1);
            }
            if (dlMatch[6]) {
              const [mm, ss] = dlMatch[6].split(':').map(Number);
              job.etaSec = (mm || 0) * 60 + (ss || 0);
            }
          }
          if (/\[ExtractAudio\]|\[Merger\]|\[VideoConvertor\]/i.test(line)) {
            job.status = 'extracting';
            job.phase = 'extracting';
            job.progress = Math.max(job.progress, 90);
          }
        };

        child.stdout.on('data', (chunk) => {
          chunk
            .toString()
            .split('\n')
            .forEach((l: string) => parseLine(l));
        });
        child.stderr.on('data', (chunk) => {
          errBuf += chunk.toString();
        });

        child.on('close', (code) => {
          if ((job.status as DownloadJob['status']) === 'paused') return reject(new Error('PAUSED'));
          if ((job.status as DownloadJob['status']) === 'cancelled') return reject(new Error('CANCELLED'));
          if (code === 0) resolve();
          else reject(new Error(errBuf.slice(-300) || `yt-dlp exit ${code}`));
        });
        child.on('error', reject);
      });

    job.status = 'downloading';
    job.phase = mode === 'audio' ? 'extracting' : 'downloading';

    try {
      await runYtDlpProcess(buildYtDlpArgs([]));
    } catch (ytErr: any) {
      if (
        ytErr?.message === 'PAUSED' ||
        ytErr?.message === 'CANCELLED' ||
        !/youtube\.com|youtu\.be/i.test(info.url)
      ) {
        throw ytErr;
      }
      await runYtDlpProcess(
        buildYtDlpArgs(['--extractor-args', 'youtube:player_client=tv,web_embedded,mweb,android_vr'])
      );
    }

    const files = await fsp.readdir(workDir);
    const expectedExt = path.extname(job.filename).replace(/^\./, '').toLowerCase();
    const targetFile =
      (expectedExt ? files.find((f) => f.toLowerCase() === `output.${expectedExt}`) : undefined) ||
      files.find((f) => f.startsWith('output.') && !f.endsWith('.part') && !f.endsWith('.ytdl'));
    if (!targetFile) throw new Error('OUTPUT_NOT_FOUND');

    const producedPath = path.join(workDir, targetFile);
    const finalPath = path.join(workDir, job.filename);
    if (producedPath !== finalPath) {
      await fsp.rename(producedPath, finalPath).catch(async () => {
        job.filePath = producedPath;
      });
    }
    if (!job.filePath) job.filePath = finalPath;

    job.status = 'extracting';
    job.phase = 'extracting';
    await embedCoverArtIntoMedia(job.filePath, info, mode, workDir, job.abortController?.signal);

    const stat = await fsp.stat(job.filePath);
    job.fileSize = stat.size;
    job.downloadedBytes = stat.size;
    job.totalBytes = stat.size;
    job.progress = 100;
    job.etaSec = 0;
    job.status = 'ready';
    job.phase = 'complete';
  } catch (err: any) {
    if ((job.status as DownloadJob['status']) === 'paused' || err?.message === 'PAUSED') {
      job.status = 'paused';
      job.phase = 'paused';
      job.speedMBs = null;
      job.etaSec = null;
      return;
    }
    if ((job.status as DownloadJob['status']) === 'cancelled' || err?.message === 'CANCELLED') {
      job.status = 'cancelled';
      job.phase = 'cancelled';
    } else {
      job.status = 'error';
      job.phase = 'error';
      job.error = err?.message || 'Download failed';
    }
    await fsp.rm(workDir, { recursive: true, force: true }).catch(() => {});
  }
}

async function startServer() {
  const app = express();
  app.use(express.json({ limit: '1mb' }));

  // Allow CORS for Capacitor / Android WebView
  app.use('/api', (req, res, next) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type, X-Audio-Quality');
    if (req.method === 'OPTIONS') {
      res.status(204).end();
      return;
    }
    next();
  });

  // 1. Resolve Media Info & Real Formats
  app.post('/api/info', async (req, res) => {
    try {
      const rawUrl = String(req.body?.url || '').trim();
      if (!rawUrl) {
        res.status(400).json({ error: 'EMPTY_URL' });
        return;
      }
      const info = await resolveMediaInfo(rawUrl);
      const cacheKey = normalizeUrl(rawUrl);
      if (cacheKey) {
        resolvedInfoCache.set(cacheKey, { info, cachedAt: Date.now() });
      }
      const previewProxy = registerPreviewStream(info.previewUrl, info.userAgent, 'video/mp4');
      const thumbProxy = isProtectedSocialCdn(info.thumbnail)
        ? (registerPreviewStream(info.thumbnail, info.userAgent, 'image/jpeg') || info.thumbnail)
        : info.thumbnail;
      const safeMediaItems = info.mediaItems?.map((m) => ({
        index: m.index,
        type: m.type,
        thumbnail: isProtectedSocialCdn(m.thumbnail)
          ? (registerPreviewStream(m.thumbnail, m.userAgent || info.userAgent, 'image/jpeg') || m.thumbnail)
          : m.thumbnail,
        sizeText: m.sizeText,
        sizeBytes: m.sizeBytes,
      }));
      res.json({
        url: info.url,
        title: info.title,
        author: info.author,
        duration: info.duration,
        durationSec: info.durationSec,
        thumbnail: thumbProxy,
        platformAr: info.platformAr,
        platformEn: info.platformEn,
        engine: info.engine,
        isPhotoPost: Boolean(info.isPhotoPost),
        previewUrl: previewProxy || info.previewUrl,
        embedUrl: info.embedUrl,
        videoOptions: info.videoOptions.map(({ key, labelAr, labelEn, descAr, descEn, sizeText, sizeBytes, height }) => ({
          key,
          labelAr,
          labelEn,
          descAr,
          descEn,
          sizeText,
          sizeBytes,
          height,
        })),
        audioOptions: info.audioOptions.map(({ key, labelAr, labelEn, descAr, descEn, sizeText, sizeBytes }) => ({
          key,
          labelAr,
          labelEn,
          descAr,
          descEn,
          sizeText,
          sizeBytes,
        })),
        imageOptions: (info.imageOptions || []).map(({ key, labelAr, labelEn, descAr, descEn, sizeText, sizeBytes }) => ({
          key,
          labelAr,
          labelEn,
          descAr,
          descEn,
          sizeText,
          sizeBytes,
          isImage: true,
        })),
        mediaItems: safeMediaItems,
      });
    } catch (err: any) {
      res.status(422).json({
        error: err?.message || 'EXTRACTION_FAILED',
      });
    }
  });

  // 1a. Resolve YouTube Playlist items (flat yt-dlp + HTML ytInitialData fallback)
  const extractYouTubePlaylistIdServer = (rawUrl: string): string | null => {
    try {
      const parsed = new URL(rawUrl);
      const host = parsed.hostname.toLowerCase().replace(/^www\./, '').replace(/^m\./, '');
      if (host !== 'youtube.com' && host !== 'music.youtube.com' && host !== 'youtu.be') {
        return null;
      }
      const listId = (parsed.searchParams.get('list') || '').trim();
      if (!/^[A-Za-z0-9_-]{8,128}$/.test(listId)) return null;
      return listId;
    } catch {
      return null;
    }
  };

  const runYtDlpFlatPlaylistJson = (bin: string, playlistUrl: string): Promise<any | null> =>
    new Promise((resolve) => {
      const args = [
        '-4',
        '--flat-playlist',
        '-J',
        '--playlist-end',
        '200',
        '--no-warnings',
        '--user-agent',
        DESKTOP_CHROME_UA,
        playlistUrl,
      ];
      if (process.env.YT_COOKIES_FILE && fs.existsSync(process.env.YT_COOKIES_FILE)) {
        args.unshift('--cookies', process.env.YT_COOKIES_FILE);
      }
      const child = spawn(bin, args, { stdio: ['ignore', 'pipe', 'pipe'] });
      let stdout = '';
      let settled = false;
      const timer = setTimeout(() => {
        if (!settled) {
          settled = true;
          child.kill('SIGKILL');
          resolve(null);
        }
      }, 22000);
      child.stdout.on('data', (chunk) => {
        stdout += chunk.toString();
      });
      child.on('close', (code) => {
        clearTimeout(timer);
        if (settled) return;
        settled = true;
        if (code !== 0 || !stdout.trim()) return resolve(null);
        try {
          resolve(JSON.parse(stdout));
        } catch {
          resolve(null);
        }
      });
      child.on('error', () => {
        clearTimeout(timer);
        if (!settled) {
          settled = true;
          resolve(null);
        }
      });
    });

  const readYtText = (obj: any): string => {
    if (!obj) return '';
    if (typeof obj.simpleText === 'string') return obj.simpleText.trim();
    if (Array.isArray(obj.runs)) {
      return obj.runs.map((r: any) => String(r?.text || '')).join('').trim();
    }
    return '';
  };

  const fetchYouTubePlaylistHtmlFallback = async (listId: string, lang: string) => {
    const hl = lang === 'ar' ? 'ar' : 'en';
    const pageUrl = `https://www.youtube.com/playlist?list=${encodeURIComponent(listId)}&hl=${hl}`;
    const resp = await fetch(pageUrl, {
      headers: {
        'User-Agent': DESKTOP_CHROME_UA,
        'Accept-Language': `${hl},en;q=0.8`,
      },
      signal: AbortSignal.timeout(15000),
    });
    if (!resp.ok) return null;
    const html = await resp.text();
    const m =
      html.match(/var\s+ytInitialData\s*=\s*(\{[\s\S]*?\});\s*<\/script>/) ||
      html.match(/window\["ytInitialData"\]\s*=\s*(\{[\s\S]*?\});/);
    if (!m) return null;
    const data = JSON.parse(m[1]);
    const headerMeta = data?.metadata?.playlistMetadataRenderer;
    const title = String(headerMeta?.title || data?.header?.playlistHeaderRenderer?.title?.simpleText || '').trim();
    const author = readYtText(data?.header?.playlistHeaderRenderer?.ownerText);
    const tabs = data?.contents?.twoColumnBrowseResultsRenderer?.tabs || [];
    let contents: any[] = [];
    for (const tab of tabs) {
      const sec = tab?.tabRenderer?.content?.sectionListRenderer?.contents || [];
      for (const s of sec) {
        const listContents = s?.itemSectionRenderer?.contents?.[0]?.playlistVideoListRenderer?.contents;
        if (Array.isArray(listContents) && listContents.length > 0) {
          contents = listContents;
          break;
        }
      }
      if (contents.length > 0) break;
    }
    const items: any[] = [];
    for (const node of contents) {
      const v = node?.playlistVideoRenderer;
      if (!v || !v.videoId) continue;
      const vid = String(v.videoId);
      if (!/^[A-Za-z0-9_-]{6,20}$/.test(vid)) continue;
      const vTitle = readYtText(v.title);
      const isUnavailable =
        !vTitle ||
        /^\[(deleted|private)\s+video\]$/i.test(vTitle) ||
        /^فيديو (محذوف|خاص)$/.test(vTitle);
      const thumbs = v?.thumbnail?.thumbnails || [];
      const bestThumb =
        thumbs.length > 0 ? String(thumbs[thumbs.length - 1]?.url || '') : `https://i.ytimg.com/vi/${vid}/hqdefault.jpg`;
      const durSec = Number(v.lengthSeconds) || 0;
      const durText = readYtText(v.lengthText) || (durSec > 0 ? formatDuration(durSec) : '');
      const vAuthor = readYtText(v.shortBylineText) || author;
      items.push({
        id: vid,
        index: items.length + 1,
        url: `https://www.youtube.com/watch?v=${vid}`,
        title: vTitle || (isUnavailable ? 'Unavailable video' : vid),
        author: vAuthor,
        duration: durText,
        durationSec: durSec,
        thumbnail: bestThumb.startsWith('https://') ? bestThumb : `https://i.ytimg.com/vi/${vid}/hqdefault.jpg`,
        unavailable: isUnavailable,
      });
      if (items.length >= 200) break;
    }
    if (items.length === 0) return null;
    return {
      playlistId: listId,
      url: `https://www.youtube.com/playlist?list=${listId}`,
      title: title || 'YouTube Playlist',
      author: author || 'YouTube',
      itemCount: items.length,
      items,
    };
  };

  app.post('/api/playlist', async (req, res) => {
    try {
      const rawUrl = String(req.body?.url || '').trim();
      const lang = req.body?.lang === 'en' ? 'en' : 'ar';
      const listId = extractYouTubePlaylistIdServer(rawUrl);
      if (!listId) {
        res.status(400).json({ error: 'INVALID_PLAYLIST_URL' });
        return;
      }
      const canonicalUrl = `https://www.youtube.com/playlist?list=${listId}`;
      let result: any = null;

      // Tier 1: yt-dlp --flat-playlist
      try {
        const bin = await ensureYtDlp();
        if (bin) {
          const json = await runYtDlpFlatPlaylistJson(bin, canonicalUrl);
          const entries = Array.isArray(json?.entries) ? json.entries : [];
          if (entries.length > 0) {
            const items: any[] = [];
            for (const entry of entries) {
              const vid = String(entry?.id || '').trim();
              if (!/^[A-Za-z0-9_-]{6,20}$/.test(vid)) continue;
              const rawTitle = String(entry?.title || '').trim();
              const isUnavailable =
                !rawTitle ||
                /^\[(deleted|private)\s+video\]$/i.test(rawTitle) ||
                entry?.availability === 'private' ||
                entry?.availability === 'needs_auth';
              const durSec = Number(entry?.duration) || 0;
              const thumbs = Array.isArray(entry?.thumbnails) ? entry.thumbnails : [];
              const thumbUrl =
                (thumbs.length > 0 ? String(thumbs[thumbs.length - 1]?.url || '') : '') ||
                String(entry?.thumbnail || '') ||
                `https://i.ytimg.com/vi/${vid}/hqdefault.jpg`;
              items.push({
                id: vid,
                index: items.length + 1,
                url: `https://www.youtube.com/watch?v=${vid}`,
                title: rawTitle || (isUnavailable ? 'Unavailable video' : vid),
                author: String(entry?.uploader || entry?.channel || json?.uploader || '').trim(),
                duration: durSec > 0 ? formatDuration(durSec) : '',
                durationSec: durSec,
                thumbnail: thumbUrl.startsWith('https://') ? thumbUrl : `https://i.ytimg.com/vi/${vid}/hqdefault.jpg`,
                unavailable: isUnavailable,
              });
              if (items.length >= 200) break;
            }
            if (items.length > 0) {
              result = {
                playlistId: listId,
                url: canonicalUrl,
                title: String(json?.title || 'YouTube Playlist').trim(),
                author: String(json?.uploader || json?.channel || 'YouTube').trim(),
                itemCount: items.length,
                items,
              };
            }
          }
        }
      } catch {}

      // Tier 2 fallback: direct HTML ytInitialData parse
      if (!result) {
        try {
          result = await fetchYouTubePlaylistHtmlFallback(listId, lang);
        } catch {}
      }

      if (!result) {
        res.status(422).json({ error: 'PLAYLIST_EXTRACTION_FAILED' });
        return;
      }
      res.json(result);
    } catch (err: any) {
      res.status(422).json({ error: err?.message || 'PLAYLIST_EXTRACTION_FAILED' });
    }
  });

  // 1b. Byte-Range Video & Protected-CDN Image Preview Proxy
  app.get('/api/preview/:previewId', async (req, res) => {
    const entry = previewStreams.get(req.params.previewId);
    if (!entry) {
      res.status(404).end();
      return;
    }
    try {
      const headers: Record<string, string> = {
        'User-Agent': entry.userAgent || DESKTOP_CHROME_UA,
      };
      const referer = inferCdnReferer(entry.url);
      if (referer) {
        headers.Referer = referer;
      }
      if (req.headers.range) {
        headers.Range = String(req.headers.range);
      }
      let upstream = await fetch(entry.url, {
        headers,
        signal: AbortSignal.timeout(20000),
      });
      if (upstream.status === 403 || upstream.status === 400) {
        const retryH: Record<string, string> = { 'User-Agent': FB_EXTERNAL_HIT_UA };
        if (req.headers.range) retryH.Range = String(req.headers.range);
        upstream = await fetch(entry.url, { headers: retryH, signal: AbortSignal.timeout(20000) });
      }
      if (!upstream.ok && upstream.status !== 206) {
        res.status(upstream.status).end();
        return;
      }
      res.status(upstream.status);
      for (const h of ['content-type', 'content-length', 'content-range', 'accept-ranges']) {
        const v = upstream.headers.get(h);
        if (v) res.setHeader(h, v);
      }
      if (!upstream.headers.get('content-type')) {
        res.setHeader('Content-Type', entry.fallbackMime || 'video/mp4');
      }
      if (!upstream.body) {
        res.end();
        return;
      }
      const nodeStream = Readable.fromWeb(upstream.body as any);
      req.on('close', () => {
        nodeStream.destroy();
      });
      nodeStream.pipe(res);
    } catch {
      if (!res.headersSent) res.status(502).end();
    }
  });

  // 2. Start Real Download Job
  app.post('/api/download/start', async (req, res) => {
    try {
      const rawUrl = String(req.body?.url || '').trim();
      const rawMode = req.body?.mode ?? req.body?.kind;
      const mode: 'video' | 'audio' | 'image' =
        rawMode === 'image' ? 'image' : rawMode === 'audio' ? 'audio' : 'video';
      const qualityKey = String(req.body?.quality ?? req.body?.qualityKey ?? 'best');

      if (!rawUrl) {
        res.status(400).json({ error: 'EMPTY_URL' });
        return;
      }

      const cacheKey = normalizeUrl(rawUrl);
      const info = (cacheKey ? getCachedMediaInfo(cacheKey) : null) || (await resolveMediaInfo(rawUrl));
      if (cacheKey) {
        resolvedInfoCache.set(cacheKey, { info, cachedAt: Date.now() });
      }
      const ext =
        mode === 'image'
          ? 'jpg'
          : mode === 'audio'
            ? qualityKey === 'm4a'
              ? 'm4a'
              : qualityKey === 'opus'
                ? 'opus'
                : 'mp3'
            : 'mp4';

      const mimeMap: Record<string, string> = {
        mp4: 'video/mp4',
        mp3: 'audio/mpeg',
        m4a: 'audio/mp4',
        opus: 'audio/ogg',
        jpg: 'image/jpeg',
      };

      const rawCustomName = String(req.body?.customName || req.body?.filename || '')
        .replace(/\.(mp4|m4a|mp3|opus|webm|mkv|avi|mov|jpg|jpeg|png|webp|gif)$/i, '')
        .trim();

      const jobId = `dl_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`;
      const filename = sanitizeFilename(rawCustomName || info.title, ext);

      const job: DownloadJob = {
        id: jobId,
        status: 'starting',
        phase: mode === 'audio' ? 'extracting' : 'downloading',
        progress: 0,
        speedMBs: null,
        etaSec: null,
        filename,
        mimeType: mimeMap[ext] || 'application/octet-stream',
        createdAt: Date.now(),
        savedInfo: info,
        savedMode: mode,
        savedQualityKey: qualityKey,
        completedParts: new Set<string>(),
      };
      jobs.set(jobId, job);

      // Run in background
      processDownloadJob(job, info, mode, qualityKey).catch(() => {});

      res.json({
        jobId,
        filename,
        title: info.title,
        isAudio: mode === 'audio',
        isImage: mode === 'image',
      });
    } catch (err: any) {
      res.status(422).json({ error: err?.message || 'DOWNLOAD_START_FAILED' });
    }
  });

  // 3. Poll Job Status
  app.get('/api/download/status/:jobId', (req, res) => {
    const job = jobs.get(req.params.jobId);
    if (!job) {
      res.status(404).json({ error: 'JOB_NOT_FOUND' });
      return;
    }
    res.json({
      id: job.id,
      status: job.status,
      phase: job.phase,
      progress:
        job.phase === 'downloading' &&
        job.status !== 'ready' &&
        (job.totalBytes || 0) > 0 &&
        (job.downloadedBytes || 0) === 0
          ? 0
          : Math.round(job.progress * 10) / 10,
      speedMBs: job.speedMBs,
      etaSec: job.etaSec,
      downloadedBytes: job.downloadedBytes || 0,
      totalBytes: job.totalBytes || 0,
      filename: job.filename,
      fileSize: job.fileSize,
      error: job.error,
    });
  });

  // 4. Pause Running Job (keeps partial files on disk for Range resumption)
  app.post('/api/download/pause/:jobId', (req, res) => {
    const job = jobs.get(req.params.jobId);
    if (!job) {
      res.status(404).json({ error: 'JOB_NOT_FOUND' });
      return;
    }
    if (job.status === 'ready' || job.status === 'cancelled' || job.status === 'error') {
      res.json({ ok: true, status: job.status });
      return;
    }
    job.status = 'paused';
    job.phase = 'paused';
    job.speedMBs = null;
    job.etaSec = null;
    try {
      job.abortController?.abort();
    } catch {}
    try {
      job.childProcess?.kill('SIGKILL');
    } catch {}
    res.json({ ok: true, status: 'paused', progress: Math.round(job.progress * 10) / 10 });
  });

  // 4b. Resume Paused Job
  app.post('/api/download/resume/:jobId', (req, res) => {
    const job = jobs.get(req.params.jobId);
    if (!job || !job.savedInfo || !job.savedMode) {
      res.status(404).json({ error: 'JOB_NOT_FOUND' });
      return;
    }
    if (job.status === 'ready') {
      res.json({ ok: true, status: 'ready', filename: job.filename });
      return;
    }
    if (job.status === 'paused') {
      job.status = 'downloading';
      job.phase = job.savedMode === 'audio' && job.progress >= 80 ? 'extracting' : 'downloading';
      processDownloadJob(job, job.savedInfo, job.savedMode, job.savedQualityKey || 'best').catch(() => {});
    }
    res.json({ ok: true, status: job.status, filename: job.filename });
  });

  // 4c. Cancel Running or Paused Job
  app.post('/api/download/cancel/:jobId', (req, res) => {
    const job = jobs.get(req.params.jobId);
    if (!job) {
      res.json({ ok: true });
      return;
    }
    const wasPaused = job.status === 'paused';
    job.status = 'cancelled';
    job.phase = 'cancelled';
    try {
      job.abortController?.abort();
    } catch {}
    try {
      job.childProcess?.kill('SIGKILL');
    } catch {}
    if (wasPaused) {
      const workDir = path.join(TMP_DIR, job.id);
      fsp.rm(workDir, { recursive: true, force: true }).catch(() => {});
    }
    res.json({ ok: true });
  });

  // 5. Stream Completed Real File to User's Device (Browser Save Dialog / Downloads Folder)
  app.get('/api/download/file/:jobId', async (req, res) => {
    const job = jobs.get(req.params.jobId);
    if (!job || job.status !== 'ready' || !job.filePath || !fs.existsSync(job.filePath)) {
      res.status(404).json({ error: 'FILE_NOT_READY' });
      return;
    }

    const stat = await fsp.stat(job.filePath);
    const asciiFallback = job.filename.replace(/[^\x20-\x7E]/g, '_') || 'download.mp4';
    const encodedName = encodeURIComponent(job.filename);

    res.setHeader('Content-Type', job.mimeType);
    res.setHeader('Content-Length', String(stat.size));
    res.setHeader(
      'Content-Disposition',
      `attachment; filename="${asciiFallback}"; filename*=UTF-8''${encodedName}`
    );

    const stream = fs.createReadStream(job.filePath);
    stream.pipe(res);

    res.on('finish', () => {
      // Clean up after short grace period in case browser retries range
      setTimeout(() => {
        const dir = path.dirname(job.filePath!);
        fsp.rm(dir, { recursive: true, force: true }).catch(() => {});
        jobs.delete(job.id);
      }, 60 * 1000);
    });
  });

  // 6. Real Server Audio Transcode (converts raw YouTube/social AAC/WebM/MP4 streams into genuine MP3/M4A/Opus via ffmpeg)
  app.post('/api/audio/transcode', async (req, res) => {
    const tcId = `tc_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`;
    const workDir = path.join(TMP_DIR, tcId);
    const inPath = path.join(workDir, 'input.bin');
    const rawQuality = String(req.query?.quality || req.headers['x-audio-quality'] || 'mp3-192');
    const qualityKey = ['mp3-320', 'mp3-192', 'm4a', 'opus'].includes(rawQuality) ? rawQuality : 'mp3-192';
    const outExt = qualityKey === 'm4a' ? 'm4a' : qualityKey === 'opus' ? 'opus' : 'mp3';
    const outPath = path.join(workDir, `output.${outExt}`);
    const mimeMap: Record<string, string> = {
      mp3: 'audio/mpeg',
      m4a: 'audio/mp4',
      opus: 'audio/ogg',
    };

    try {
      await fsp.mkdir(workDir, { recursive: true });
      const MAX_UPLOAD_BYTES = 150 * 1024 * 1024;
      let received = 0;

      await new Promise<void>((resolve, reject) => {
        const ws = fs.createWriteStream(inPath);
        let settled = false;
        const fail = (err: Error) => {
          if (settled) return;
          settled = true;
          ws.destroy();
          reject(err);
        };
        req.on('data', (chunk: Buffer) => {
          received += chunk.length;
          if (received > MAX_UPLOAD_BYTES) {
            req.destroy();
            fail(new Error('PAYLOAD_TOO_LARGE'));
          }
        });
        req.on('error', fail);
        ws.on('error', fail);
        ws.on('finish', () => {
          if (!settled) {
            settled = true;
            resolve();
          }
        });
        req.pipe(ws);
      });

      if (received === 0) {
        res.status(400).json({ error: 'EMPTY_AUDIO_BODY' });
        await fsp.rm(workDir, { recursive: true, force: true }).catch(() => {});
        return;
      }

      const ffmpegArgs: Record<string, string[]> = {
        'mp3-320': ['-y', '-i', inPath, '-vn', '-sn', '-dn', '-c:a', 'libmp3lame', '-b:a', '320k', '-ar', '44100', '-f', 'mp3', outPath],
        'mp3-192': ['-y', '-i', inPath, '-vn', '-sn', '-dn', '-c:a', 'libmp3lame', '-b:a', '192k', '-ar', '44100', '-f', 'mp3', outPath],
        m4a: ['-y', '-i', inPath, '-vn', '-sn', '-dn', '-c:a', 'aac', '-b:a', '192k', '-movflags', '+faststart', '-f', 'ipod', outPath],
        opus: ['-y', '-i', inPath, '-vn', '-sn', '-dn', '-c:a', 'libopus', '-b:a', '128k', '-f', 'ogg', outPath],
      };

      const abortCtl = new AbortController();
      req.on('close', () => {
        if (!res.writableEnded) abortCtl.abort();
      });

      await runFfmpeg(ffmpegArgs[qualityKey] || ffmpegArgs['mp3-192'], abortCtl.signal);
      await fsp.unlink(inPath).catch(() => {});

      const stat = await fsp.stat(outPath);
      if (!stat.size) throw new Error('TRANSCODE_EMPTY_OUTPUT');

      res.setHeader('Content-Type', mimeMap[outExt] || 'audio/mpeg');
      res.setHeader('Content-Length', String(stat.size));
      const readStream = fs.createReadStream(outPath);
      readStream.on('close', () => {
        fsp.rm(workDir, { recursive: true, force: true }).catch(() => {});
      });
      readStream.on('error', () => {
        fsp.rm(workDir, { recursive: true, force: true }).catch(() => {});
        if (!res.headersSent) res.status(500).end();
      });
      readStream.pipe(res);
    } catch (err: any) {
      await fsp.rm(workDir, { recursive: true, force: true }).catch(() => {});
      if (!res.headersSent) {
        res.status(422).json({ error: err?.message || 'TRANSCODE_FAILED' });
      }
    }
  });

  // Healthcheck
  app.get('/api/health', (_req, res) => {
    res.json({ ok: true, ytdlpReady: fs.existsSync(YTDLP_PATH) });
  });

  // Dev Vite middleware or Prod static assets
  if (process.env.NODE_ENV === 'production') {
    const distDir = path.join(__dirname, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  } else {
    const viteReadyPromise = import('vite').then(({ createServer: createViteServer }) =>
      createViteServer({
        server: {
          middlewareMode: true,
          hmr: process.env.DISABLE_HMR === 'true' ? false : undefined,
        },
        appType: 'spa',
      })
    );
    viteReadyPromise.catch((err) => {
      console.error('Failed to initialize Vite dev middleware:', err);
    });
    app.use((req, res, next) => {
      viteReadyPromise
        .then((vite) => vite.middlewares(req, res, next))
        .catch(next);
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Tanzeelati server running on http://0.0.0.0:${PORT}`);
    // Warm up yt-dlp binary after server is ready so boot stays fast
    setTimeout(() => {
      ensureYtDlp().catch(() => {});
    }, 4000);
  });
}

process.on('unhandledRejection', (err) => {
  console.error('Unhandled rejection:', err);
});

startServer().catch((err) => {
  console.error('Failed to start Tanzeelati server:', err);
  process.exit(1);
});
