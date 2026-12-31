package com.tanzeelati.app;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.Settings;

import androidx.activity.result.ActivityResult;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import android.content.pm.PackageInfo;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@CapacitorPlugin(
    name = "TanzeelatiMedia",
    permissions = {
        @Permission(
            alias = "storage",
            strings = {
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            }
        )
    }
)
public class TanzeelatiMediaPlugin extends Plugin {

    private static final String ANDROID_VR_UA =
        "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
    private static final String ANDROID_YT_UA =
        "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip";
    private static final String ANDROID_MUSIC_UA =
        "com.google.android.apps.youtube.music/7.29.52 (Linux; U; Android 14) gzip";
    private static final String IOS_YT_UA =
        "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
    private static final String MOBILE_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";
    private static final String DESKTOP_CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final String FB_EXTERNAL_HIT_UA =
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)";
    private static final String GOOGLEBOT_UA =
        "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)";
    private static final String WA_PREFS_NAME = "tanzeelati_wa_prefs";
    private static final String WA_TREE_URIS_KEY = "wa_tree_uris_json";
    private static final String UI_PREFS_NAME = "tanzeelati_ui_prefs";
    private static final String PENDING_NATIVE_HISTORY_KEY = "pending_native_history_json";
    private static final String DL_CHANNEL_ID = "tanzeelati_downloads_channel";
    private static final String UPD_CHANNEL_ID = "tanzeelati_updates_channel";
    private static final String UPD_PREFS_NAME = "tanzeelati_update_prefs";
    private static final String UPD_LAST_NOTIFIED_KEY = "last_notified_update_key";
    private static final String UPD_LAST_CHECK_AT_KEY = "last_auto_check_at_ms";
    private static final int UPD_NOTIF_ID = 7742;
    private static final int UPD_APK_NOTIF_ID = 7743;
    private static final AtomicBoolean updateDownloadCancelled = new AtomicBoolean(false);
    private static final AtomicBoolean updateDownloadRunning = new AtomicBoolean(false);
    private static volatile String lastDownloadedApkPath = null;

    private interface ProgressSink {
        void onProgress(
            String jobId,
            String phase,
            double progress,
            String speedMBs,
            Integer etaSec,
            long downloadedBytes,
            long totalBytes
        );
    }

    private static final class DownloadJobSpec {
        final String jobId;
        final int notifId;
        final String sourcePageUrl;
        final String title;
        final String displayTitle;
        final String thumbnail;
        final String platform;
        final String sizeText;
        final String videoUrl;
        final String audioUrl;
        final String userAgent;
        final String qualityKey;
        final String filename;
        final String mimeType;
        final String transcodeUrl;
        final String fallbackUrl;
        final boolean alreadyTranscoded;
        final boolean isAudio;
        final boolean isImage;
        final boolean isBg;
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final AtomicBoolean paused = new AtomicBoolean(false);
        final AtomicBoolean running = new AtomicBoolean(false);
        volatile double lastPct = 0.0;
        volatile long lastDownloadedBytes = 0L;
        volatile long lastTotalBytes = 0L;

        DownloadJobSpec(
            String jobId,
            int notifId,
            String sourcePageUrl,
            String title,
            String displayTitle,
            String thumbnail,
            String platform,
            String sizeText,
            String videoUrl,
            String audioUrl,
            String userAgent,
            String qualityKey,
            String filename,
            String mimeType,
            String transcodeUrl,
            String fallbackUrl,
            boolean alreadyTranscoded,
            boolean isAudio,
            boolean isImage,
            boolean isBg
        ) {
            this.jobId = jobId;
            this.notifId = notifId;
            this.sourcePageUrl = sourcePageUrl != null ? sourcePageUrl : "";
            this.title = title != null ? title : "";
            this.displayTitle = displayTitle != null ? displayTitle : "Tanzeelati";
            this.thumbnail = thumbnail != null ? thumbnail : "";
            this.platform = platform != null ? platform : "Web";
            this.sizeText = sizeText != null ? sizeText : "";
            this.videoUrl = videoUrl != null ? videoUrl : "";
            this.audioUrl = audioUrl != null ? audioUrl : "";
            this.userAgent = (userAgent != null && !userAgent.trim().isEmpty()) ? userAgent : MOBILE_CHROME_UA;
            this.qualityKey = qualityKey != null ? qualityKey : "best";
            this.filename = filename != null ? filename : "tanzeelati-media.mp4";
            this.mimeType = mimeType != null ? mimeType : "video/mp4";
            this.transcodeUrl = transcodeUrl != null ? transcodeUrl : "";
            this.fallbackUrl = fallbackUrl != null ? fallbackUrl : "";
            this.alreadyTranscoded = alreadyTranscoded;
            this.isAudio = isAudio;
            this.isImage = isImage;
            this.isBg = isBg;
        }
    }

    private static final ConcurrentHashMap<String, ProgressSink> JOB_SINKS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, DownloadJobSpec> ACTIVE_JOBS = new ConcurrentHashMap<>();
    private static final ExecutorService BG_QUEUE_EXECUTOR = Executors.newFixedThreadPool(4);
    private static final Object BG_SLOT_LOCK = new Object();
    private static int BG_ACTIVE_SLOTS = 0;
    private static final ExecutorService RESUME_EXECUTOR = Executors.newCachedThreadPool();
    private static final ExecutorService UPDATE_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final List<String> BG_QUEUE_IDS = Collections.synchronizedList(new ArrayList<>());
    private static final Object BG_JOBS_LOCK = new Object();
    private static final LinkedHashMap<String, JSONObject> BG_JOB_STATES = new LinkedHashMap<>();
    private static final ConcurrentHashMap<String, AtomicBoolean> BG_CANCEL_FLAGS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> BG_NOTIF_IDS = new ConcurrentHashMap<>();
    private static volatile long bgLastBroadcastMs = 0L;
    private static volatile String[] cachedInvidiousHosts = new String[0];
    private static volatile long cachedInvidiousAtMs = 0L;
    private static volatile String cachedYtVisitorData = "";
    private static volatile long cachedYtVisitorAtMs = 0L;
    private static volatile String cachedYtPlayerUrl = "";
    private static volatile List<String> cachedYtCipherOps = Collections.emptyList();
    private static volatile long cachedYtCipherAtMs = 0L;
    private static int nextBgNotifId = 4100;

    private static volatile TanzeelatiMediaPlugin activeInstance;
    private static volatile String pendingSharedUrl = null;
    private static volatile String pendingSharedSubject = null;
    private static volatile String pendingOpenTab = null;
    private static volatile boolean pendingOpenUpdate = false;

    private static volatile PluginCall pendingGoogleAuthCall = null;
    private static volatile String pendingGoogleAuthState = null;
    private static final AtomicBoolean pendingGoogleCompleted = new AtomicBoolean(false);
    private static final AtomicReference<ServerSocket> pendingGoogleServer = new AtomicReference<>(null);

    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final List<String> sessionWaTreeUris = new ArrayList<>();
    private Context standaloneCtx = null;

    public TanzeelatiMediaPlugin() {
    }

    private TanzeelatiMediaPlugin(Context ctx) {
        this.standaloneCtx = ctx != null ? ctx.getApplicationContext() : null;
    }

    private Context safeContext() {
        return standaloneCtx != null ? standaloneCtx : getContext();
    }

    @Override
    public void load() {
        super.load();
        activeInstance = this;
    }

    @Override
    protected void handleOnResume() {
        super.handleOnResume();
        final PluginCall activeCall = pendingGoogleAuthCall;
        final String activeState = pendingGoogleAuthState;
        if (activeCall != null && !pendingGoogleCompleted.get()) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (pendingGoogleAuthCall == activeCall
                    && activeState != null
                    && activeState.equals(pendingGoogleAuthState)
                    && !pendingGoogleCompleted.get()) {
                    pendingGoogleCompleted.set(true);
                    pendingGoogleAuthCall = null;
                    pendingGoogleAuthState = null;
                    ServerSocket srv = pendingGoogleServer.getAndSet(null);
                    if (srv != null) {
                        try { srv.close(); } catch (Exception ignored) {}
                    }
                    activeCall.reject("CANCELLED");
                }
            }, 2200L);
        }
    }

    public static void handleSharedIntent(Intent intent) {
        if (intent == null) return;
        if (intent.getBooleanExtra("tanzeelati_open_update", false)) {
            pendingOpenUpdate = true;
            intent.removeExtra("tanzeelati_open_update");
            TanzeelatiMediaPlugin instUpd = activeInstance;
            if (instUpd != null) {
                JSObject updData = new JSObject();
                updData.put("openUpdate", true);
                instUpd.notifyListeners("openUpdateRequested", updData, true);
            }
        }
        String tabTarget = intent.getStringExtra("tanzeelati_open_tab");
        if (tabTarget != null && !tabTarget.trim().isEmpty()) {
            pendingOpenTab = tabTarget.trim();
            intent.removeExtra("tanzeelati_open_tab");
            TanzeelatiMediaPlugin instTab = activeInstance;
            if (instTab != null) {
                JSObject tabData = new JSObject();
                tabData.put("tab", pendingOpenTab);
                instTab.notifyListeners("openTabRequested", tabData, true);
            }
        }
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action)) return;

        String rawText = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (rawText == null || rawText.trim().isEmpty()) {
            CharSequence cs = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (cs != null) rawText = cs.toString();
        }
        String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        if (subject == null) {
            subject = intent.getStringExtra(Intent.EXTRA_TITLE);
        }

        String foundUrl = extractUrlIfPresent(rawText);
        if (foundUrl == null || foundUrl.isEmpty()) return;

        pendingSharedUrl = foundUrl;
        pendingSharedSubject = subject != null ? subject.trim() : "";

        // Clear extras so orientation changes do not replay this share intent
        intent.removeExtra(Intent.EXTRA_TEXT);
        intent.setAction("");

        TanzeelatiMediaPlugin inst = activeInstance;
        if (inst != null) {
            JSObject data = new JSObject();
            data.put("url", pendingSharedUrl);
            data.put("subject", pendingSharedSubject);
            inst.notifyListeners("sharedLinkReceived", data, true);
        }
    }

    private static String extractUrlIfPresent(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        Matcher m = Pattern.compile("(https?://[^\\s<>\"'{}|\\\\^`]+)", Pattern.CASE_INSENSITIVE).matcher(raw.trim());
        if (m.find()) {
            return extractCleanUrl(m.group(1).replaceAll("[.,;:!?)]+$", ""));
        }
        Matcher dom = Pattern.compile(
            "((?:www\\.|m\\.|mbasic\\.|web\\.|touch\\.)?(?:youtube\\.com|youtu\\.be|tiktok\\.com|vm\\.tiktok\\.com|vt\\.tiktok\\.com|instagram\\.com|instagr\\.am|facebook\\.com|fb\\.watch|fb\\.com|fb\\.me|twitter\\.com|x\\.com|threads\\.net|threads\\.com|reddit\\.com|redd\\.it|soundcloud\\.com|vimeo\\.com|pin\\.it|pinterest\\.com)/[^\\s<>\"'{}|\\\\^`]+)",
            Pattern.CASE_INSENSITIVE
        ).matcher(raw.trim());
        if (dom.find()) {
            return extractCleanUrl("https://" + dom.group(1).replaceAll("[.,;:!?)]+$", ""));
        }
        return null;
    }

    @PluginMethod
    public void getPendingSharedUrl(PluginCall call) {
        String url = pendingSharedUrl;
        String subject = pendingSharedSubject;
        pendingSharedUrl = null;
        pendingSharedSubject = null;

        JSObject res = new JSObject();
        res.put("url", url != null ? url : "");
        res.put("subject", subject != null ? subject : "");
        call.resolve(res);
    }

    @PluginMethod
    public void getPendingOpenTab(PluginCall call) {
        String tab = pendingOpenTab;
        pendingOpenTab = null;
        JSObject res = new JSObject();
        res.put("tab", tab != null ? tab : "");
        call.resolve(res);
    }

    @PluginMethod
    public void getPendingOpenUpdate(PluginCall call) {
        boolean openUpd = pendingOpenUpdate;
        pendingOpenUpdate = false;
        JSObject res = new JSObject();
        res.put("openUpdate", openUpd);
        call.resolve(res);
    }

    @PluginMethod
    public void showUpdateNotification(PluginCall call) {
        String ver = call.getString("version", "");
        int build = call.getInt("build", 0);
        String notes = call.getString("notes", "");
        if (ver != null && !ver.trim().isEmpty()) {
            postUpdateNotification(safeContext(), ver.trim(), build, notes, true);
        }
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    public static void maybeAutoCheckUpdate(Context ctx) {
        if (ctx == null) return;
        final Context appCtx = ctx.getApplicationContext();
        long now = System.currentTimeMillis();
        SharedPreferences sp = appCtx.getSharedPreferences(UPD_PREFS_NAME, Context.MODE_PRIVATE);
        long lastAt = sp.getLong(UPD_LAST_CHECK_AT_KEY, 0L);
        if (now - lastAt < 4L * 60L * 60L * 1000L) return;
        sp.edit().putLong(UPD_LAST_CHECK_AT_KEY, now).apply();
        UPDATE_EXECUTOR.execute(() -> checkAndNotifyAppUpdateStandalone(appCtx));
    }

    public static void checkAndNotifyAppUpdateStandalone(Context ctx) {
        if (ctx == null) return;
        Context appCtx = ctx.getApplicationContext();
        try {
            PackageInfo pi = appCtx.getPackageManager().getPackageInfo(appCtx.getPackageName(), 0);
            String installedVer = pi.versionName != null ? pi.versionName : "1.0.0";
            long installedCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? pi.getLongVersionCode() : pi.versionCode;

            String remoteVer = "";
            int remoteBuild = 0;
            String releaseNotes = "";

            String[] verEndpoints = new String[] {
                "https://raw.githubusercontent.com/anasahmednoubi/Tanzilati-app/main/public/version.json",
                "https://api.github.com/repos/anasahmednoubi/Tanzilati-app/releases/latest"
            };
            for (String ep : verEndpoints) {
                HttpURLConnection conn = null;
                try {
                    conn = openConnectionFollowingRedirects(ep, MOBILE_CHROME_UA, 6500, "GET", false);
                    if (conn.getResponseCode() != 200) continue;
                    String body = readStreamAsString(conn.getInputStream());
                    JSONObject j = new JSONObject(body);
                    if (ep.contains("api.github.com")) {
                        String tag = j.optString("tag_name", "").replaceFirst("^[vV]", "").trim();
                        if (!tag.isEmpty()) {
                            remoteVer = tag;
                            releaseNotes = j.optString("body", "");
                            break;
                        }
                    } else {
                        String v = j.optString("version", "").replaceFirst("^[vV]", "").trim();
                        if (!v.isEmpty()) {
                            remoteVer = v;
                            remoteBuild = j.optInt("build", 0);
                            String[] uiPrefs = getUiPrefs(appCtx);
                            boolean isAr = !"en".equals(uiPrefs[0]);
                            releaseNotes = isAr
                                ? j.optString("notesAr", j.optString("notes", ""))
                                : j.optString("notesEn", j.optString("notes", ""));
                            if (releaseNotes.trim().isEmpty()) {
                                releaseNotes = isAr
                                    ? j.optString("title_ar", j.optString("title", ""))
                                    : j.optString("title_en", j.optString("title", ""));
                            }
                            if (releaseNotes.trim().isEmpty()) {
                                JSONArray feats = j.optJSONArray(isAr ? "features_ar" : "features_en");
                                if (feats == null) feats = j.optJSONArray("features");
                                if (feats != null && feats.length() > 0) {
                                    releaseNotes = feats.optString(0, "");
                                }
                            }
                            break;
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }

            if (remoteVer.isEmpty()) return;
            int cmp = compareSemVer(remoteVer, installedVer);
            boolean hasNewer = cmp > 0 || (cmp == 0 && remoteBuild > installedCode);
            if (!hasNewer) return;

            postUpdateNotification(appCtx, remoteVer, remoteBuild, releaseNotes, false);
        } catch (Throwable ignored) {}
    }

    private static int compareSemVer(String a, String b) {
        String[] pa = a.replaceFirst("^[vV]", "").split("[^0-9]+");
        String[] pb = b.replaceFirst("^[vV]", "").split("[^0-9]+");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length && !pa[i].isEmpty() ? Integer.parseInt(pa[i]) : 0;
            int vb = i < pb.length && !pb[i].isEmpty() ? Integer.parseInt(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static void ensureUpdateNotificationChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(UPD_CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(
                    UPD_CHANNEL_ID,
                    "App Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                );
                nm.createNotificationChannel(ch);
            }
        }
    }

    private static void postUpdateNotification(Context ctx, String version, int build, String notes, boolean force) {
        if (ctx == null || version == null || version.isEmpty()) return;
        Context appCtx = ctx.getApplicationContext();
        String key = version + "_" + build;
        SharedPreferences sp = appCtx.getSharedPreferences(UPD_PREFS_NAME, Context.MODE_PRIVATE);
        if (!force && key.equals(sp.getString(UPD_LAST_NOTIFIED_KEY, ""))) {
            return;
        }
        sp.edit().putString(UPD_LAST_NOTIFIED_KEY, key).apply();
        ensureUpdateNotificationChannel(appCtx);
        String[] uiPrefs = getUiPrefs(appCtx);
        boolean isAr = !"en".equals(uiPrefs[0]);

        Intent openIntent = new Intent(appCtx, MainActivity.class);
        openIntent.putExtra("tanzeelati_open_update", true);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
            appCtx,
            UPD_NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        String titleText = isAr ? ("تحديث جديد متاح — تنزيلاتي v" + version) : ("New Update Available — Tanzeelati v" + version);
        String bodyText = (notes != null && !notes.trim().isEmpty())
            ? notes.trim().replaceAll("\\s+", " ")
            : (isAr ? "اضغط هنا لتحميل الإصدار الأحدث من تنزيلاتي مباشرة." : "Tap to download the latest version of Tanzeelati.");

        NotificationCompat.Builder b = new NotificationCompat.Builder(appCtx, UPD_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(titleText)
            .setContentText(bodyText)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(bodyText))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT);
        safeNotify(appCtx, UPD_NOTIF_ID, b);
    }

    private static boolean isZipApkHeader(File file) {
        if (file == null || !file.exists() || file.length() < 4) return false;
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] sig = new byte[4];
            if (fis.read(sig) != 4) return false;
            return sig[0] == 0x50 && sig[1] == 0x4B && sig[2] == 0x03 && sig[3] == 0x04;
        } catch (Exception e) {
            return false;
        }
    }

    private static HttpURLConnection openApkConnectionFollowingRedirects(String urlStr) throws Exception {
        String current = urlStr;
        for (int i = 0; i < 10; i++) {
            URL u = new URL(current);
            String protocol = u.getProtocol() != null ? u.getProtocol().toLowerCase(Locale.US) : "";
            if (!"http".equals(protocol) && !"https".equals(protocol)) {
                throw new Exception("INVALID_PROTOCOL");
            }
            HttpURLConnection conn = (HttpURLConnection) u.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(25000);
            conn.setRequestProperty("User-Agent", MOBILE_CHROME_UA);
            conn.setRequestProperty("Accept", "application/vnd.android.package-archive,application/octet-stream,*/*");
            conn.setRequestProperty("Accept-Encoding", "identity");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.trim().isEmpty()) {
                    throw new Exception("EMPTY_REDIRECT");
                }
                current = new URL(u, loc.trim()).toString();
                continue;
            }
            return conn;
        }
        throw new Exception("TOO_MANY_REDIRECTS");
    }

    private static File findLatestDownloadedApk(Context ctx) {
        if (lastDownloadedApkPath != null) {
            File f = new File(lastDownloadedApkPath);
            if (f.exists() && f.length() > 100 * 1024L && isZipApkHeader(f)) {
                return f;
            }
        }
        File dir = new File(ctx.getCacheDir(), "updates");
        if (!dir.exists() || !dir.isDirectory()) return null;
        File[] files = dir.listFiles();
        if (files == null) return null;
        File newest = null;
        for (File f : files) {
            if (f != null && f.isFile() && f.getName().endsWith(".apk") && f.length() > 100 * 1024L && isZipApkHeader(f)) {
                if (newest == null || f.lastModified() > newest.lastModified()) {
                    newest = f;
                }
            }
        }
        if (newest != null) {
            lastDownloadedApkPath = newest.getAbsolutePath();
        }
        return newest;
    }

    private static String launchApkInstaller(Context ctx, File apkFile) {
        if (ctx == null || apkFile == null || !apkFile.exists() || apkFile.length() <= 100 * 1024L) {
            return "error";
        }
        Context appCtx = ctx.getApplicationContext();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!appCtx.getPackageManager().canRequestPackageInstalls()) {
                    Intent permIntent = new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + appCtx.getPackageName())
                    );
                    permIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    appCtx.startActivity(permIntent);
                    return "permission_required";
                }
            }
            Uri apkUri = FileProvider.getUriForFile(
                appCtx,
                appCtx.getPackageName() + ".fileprovider",
                apkFile
            );
            Intent installIntent = new Intent(Intent.ACTION_VIEW);
            installIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            appCtx.startActivity(installIntent);
            return "installing";
        } catch (Throwable t) {
            return "error";
        }
    }

    private static void emitUpdateDownloadProgress(
        String phase,
        double progress,
        long downloadedBytes,
        long totalBytes,
        String speedMBs,
        String error
    ) {
        TanzeelatiMediaPlugin inst = activeInstance;
        if (inst == null) return;
        JSObject data = new JSObject();
        data.put("phase", phase);
        data.put("progress", Math.max(0.0, Math.min(100.0, progress)));
        data.put("downloadedBytes", downloadedBytes);
        data.put("totalBytes", totalBytes);
        if (speedMBs != null) data.put("speedMBs", speedMBs);
        if (error != null) data.put("error", error);
        inst.notifyListeners("updateDownloadProgress", data, true);
    }

    @PluginMethod
    public void downloadAndInstallUpdate(PluginCall call) {
        final String apkUrl = call.getString("apkUrl", "").trim();
        final String version = call.getString("version", "").trim();

        if (apkUrl.isEmpty() || (!apkUrl.startsWith("https://") && !apkUrl.startsWith("http://"))) {
            call.reject("INVALID_APK_URL");
            return;
        }
        if (!updateDownloadRunning.compareAndSet(false, true)) {
            call.reject("ALREADY_RUNNING");
            return;
        }

        updateDownloadCancelled.set(false);
        final Context appCtx = safeContext().getApplicationContext();
        final String[] uiPrefs = getUiPrefs(appCtx);
        final boolean isAr = !"en".equals(uiPrefs[0]);
        final String safeVer = version.replaceAll("[^0-9A-Za-z._-]", "");
        final String fileStem = "tanzeelati-update" + (safeVer.isEmpty() ? "" : ("-" + safeVer));

        ensureUpdateNotificationChannel(appCtx);
        Intent openIntent = new Intent(appCtx, MainActivity.class);
        openIntent.putExtra("tanzeelati_open_update", true);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        final PendingIntent openPi = PendingIntent.getActivity(
            appCtx,
            UPD_APK_NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        UPDATE_EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            File partFile = null;
            try {
                File updatesDir = new File(appCtx.getCacheDir(), "updates");
                if (!updatesDir.exists()) {
                    updatesDir.mkdirs();
                } else {
                    File[] oldFiles = updatesDir.listFiles();
                    if (oldFiles != null) {
                        for (File old : oldFiles) {
                            if (old != null && old.isFile()) old.delete();
                        }
                    }
                }
                lastDownloadedApkPath = null;

                partFile = new File(updatesDir, fileStem + ".apk.part");
                File apkFile = new File(updatesDir, fileStem + ".apk");

                String notifTitle = isAr
                    ? ("جارٍ تحميل تحديث تنزيلاتي" + (safeVer.isEmpty() ? "" : (" v" + safeVer)))
                    : ("Downloading Tanzeelati Update" + (safeVer.isEmpty() ? "" : (" v" + safeVer)));

                safeNotify(appCtx, UPD_APK_NOTIF_ID, new NotificationCompat.Builder(appCtx, UPD_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle(notifTitle)
                    .setContentText(isAr ? "جارٍ الاتصال بالخادم..." : "Connecting...")
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(openPi)
                    .setProgress(100, 0, true));

                emitUpdateDownloadProgress("downloading", 0, 0, 0, "0.0", null);

                conn = openApkConnectionFollowingRedirects(apkUrl);
                int status = conn.getResponseCode();
                if (status < 200 || status >= 300) {
                    throw new Exception("HTTP_" + status);
                }

                long totalBytes = -1L;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    totalBytes = conn.getContentLengthLong();
                } else {
                    totalBytes = conn.getContentLength();
                }
                if (totalBytes <= 0) {
                    String cl = conn.getHeaderField("Content-Length");
                    if (cl != null && !cl.trim().isEmpty()) {
                        try {
                            totalBytes = Long.parseLong(cl.trim());
                        } catch (NumberFormatException ignored) {}
                    }
                }

                long downloaded = 0L;
                long startMs = System.currentTimeMillis();
                long lastEmitMs = 0L;
                byte[] buffer = new byte[16384];

                try (InputStream in = new BufferedInputStream(conn.getInputStream());
                     OutputStream out = new BufferedOutputStream(new FileOutputStream(partFile))) {
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        if (updateDownloadCancelled.get()) {
                            throw new Exception("CANCELLED");
                        }
                        out.write(buffer, 0, n);
                        downloaded += n;

                        long now = System.currentTimeMillis();
                        if (now - lastEmitMs >= 260L) {
                            lastEmitMs = now;
                            double elapsedSec = Math.max(0.15, (now - startMs) / 1000.0);
                            double speed = (downloaded / (1024.0 * 1024.0)) / elapsedSec;
                            String speedStr = String.format(Locale.US, "%.1f", speed);
                            double pct = totalBytes > 0 ? Math.min(99.0, (downloaded * 100.0) / totalBytes) : 0.0;
                            emitUpdateDownloadProgress("downloading", pct, downloaded, Math.max(0L, totalBytes), speedStr, null);

                            String progText = totalBytes > 0
                                ? (formatUpdateBytes(downloaded) + " / " + formatUpdateBytes(totalBytes) + " · " + speedStr + " MB/s")
                                : (formatUpdateBytes(downloaded) + " · " + speedStr + " MB/s");
                            safeNotify(appCtx, UPD_APK_NOTIF_ID, new NotificationCompat.Builder(appCtx, UPD_CHANNEL_ID)
                                .setSmallIcon(android.R.drawable.stat_sys_download)
                                .setContentTitle(notifTitle)
                                .setContentText(progText)
                                .setOngoing(true)
                                .setOnlyAlertOnce(true)
                                .setContentIntent(openPi)
                                .setProgress(100, (int) Math.round(pct), totalBytes <= 0));
                        }
                    }
                    out.flush();
                }

                if (updateDownloadCancelled.get()) {
                    throw new Exception("CANCELLED");
                }
                if (partFile.length() <= 100 * 1024L || !isZipApkHeader(partFile)) {
                    throw new Exception("INVALID_APK_FILE");
                }

                if (apkFile.exists()) apkFile.delete();
                if (!partFile.renameTo(apkFile)) {
                    copyFile(partFile, apkFile);
                    partFile.delete();
                }
                lastDownloadedApkPath = apkFile.getAbsolutePath();

                emitUpdateDownloadProgress("downloading", 100.0, apkFile.length(), apkFile.length(), null, null);
                String installOutcome = launchApkInstaller(appCtx, apkFile);

                NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                if ("permission_required".equals(installOutcome)) {
                    safeNotify(appCtx, UPD_APK_NOTIF_ID, new NotificationCompat.Builder(appCtx, UPD_CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentTitle(isAr ? "اكتمل تحميل التحديث" : "Update Downloaded")
                        .setContentText(isAr ? "اسمح بالتثبيت من هذا المصدر ثم عد للتطبيق." : "Allow installs from this source, then return to install.")
                        .setAutoCancel(true)
                        .setOngoing(false)
                        .setContentIntent(openPi));
                } else if (nm != null) {
                    nm.cancel(UPD_APK_NOTIF_ID);
                }

                emitUpdateDownloadProgress(installOutcome, 100.0, apkFile.length(), apkFile.length(), null, "error".equals(installOutcome) ? "INSTALL_LAUNCH_FAILED" : null);

                JSObject res = new JSObject();
                res.put("ok", !"error".equals(installOutcome));
                res.put("status", installOutcome);
                res.put("filePath", apkFile.getAbsolutePath());
                res.put("sizeBytes", apkFile.length());
                call.resolve(res);
            } catch (Exception e) {
                if (partFile != null && partFile.exists()) {
                    partFile.delete();
                }
                NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(UPD_APK_NOTIF_ID);

                String msg = e.getMessage() != null ? e.getMessage() : "DOWNLOAD_FAILED";
                if ("CANCELLED".equals(msg) || updateDownloadCancelled.get()) {
                    emitUpdateDownloadProgress("cancelled", 0, 0, 0, null, null);
                    JSObject res = new JSObject();
                    res.put("ok", false);
                    res.put("status", "cancelled");
                    call.resolve(res);
                } else {
                    emitUpdateDownloadProgress("error", 0, 0, 0, null, msg);
                    call.reject(msg);
                }
            } finally {
                if (conn != null) conn.disconnect();
                updateDownloadRunning.set(false);
            }
        });
    }

    @PluginMethod
    public void cancelUpdateDownload(PluginCall call) {
        updateDownloadCancelled.set(true);
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    @PluginMethod
    public void installDownloadedUpdate(PluginCall call) {
        Context appCtx = safeContext().getApplicationContext();
        File apkFile = findLatestDownloadedApk(appCtx);
        if (apkFile == null) {
            JSObject res = new JSObject();
            res.put("ok", false);
            res.put("status", "missing");
            call.resolve(res);
            return;
        }
        String outcome = launchApkInstaller(appCtx, apkFile);
        JSObject res = new JSObject();
        res.put("ok", !"error".equals(outcome));
        res.put("status", outcome);
        res.put("filePath", apkFile.getAbsolutePath());
        call.resolve(res);
    }

    @PluginMethod
    public void clearPendingSharedUrl(PluginCall call) {
        pendingSharedUrl = null;
        pendingSharedSubject = null;
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    @PluginMethod
    public void shareAppLink(PluginCall call) {
        String title = call.getString("title", "");
        String text = call.getString("text", "");
        String url = call.getString("url", "");
        String chooserTitle = call.getString("chooserTitle", "");

        String cleanTitle = title != null ? title.trim() : "";
        String cleanText = text != null ? text.trim() : "";
        String cleanUrl = url != null ? url.trim() : "";
        String cleanChooser = chooserTitle != null && !chooserTitle.trim().isEmpty()
            ? chooserTitle.trim()
            : (!cleanTitle.isEmpty() ? cleanTitle : "Share");

        StringBuilder payload = new StringBuilder();
        if (!cleanText.isEmpty()) {
            payload.append(cleanText);
        }
        if (!cleanUrl.isEmpty() && !cleanText.contains(cleanUrl)) {
            if (payload.length() > 0) payload.append("\n");
            payload.append(cleanUrl);
        }
        String finalPayload = payload.toString().trim();
        if (finalPayload.isEmpty()) {
            call.reject("EMPTY_SHARE_CONTENT");
            return;
        }

        Activity act = getActivity();
        if (act == null) {
            call.reject("NO_ACTIVITY");
            return;
        }

        act.runOnUiThread(() -> {
            try {
                Intent sendIntent = new Intent(Intent.ACTION_SEND);
                sendIntent.setType("text/plain");
                if (!cleanTitle.isEmpty()) {
                    sendIntent.putExtra(Intent.EXTRA_SUBJECT, cleanTitle);
                    sendIntent.putExtra(Intent.EXTRA_TITLE, cleanTitle);
                }
                sendIntent.putExtra(Intent.EXTRA_TEXT, finalPayload);
                Intent chooser = Intent.createChooser(sendIntent, cleanChooser);
                act.startActivity(chooser);
                JSObject res = new JSObject();
                res.put("ok", true);
                call.resolve(res);
            } catch (Throwable e) {
                call.reject(e.getMessage() != null ? e.getMessage() : "SHARE_FAILED");
            }
        });
    }

    public static String extractUrlFromSharedText(String raw) {
        return extractUrlIfPresent(raw);
    }

    public static String[] getUiPrefs(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE);
        String lang = sp.getString("lang", "ar");
        String theme = sp.getString("theme", "auto");
        String acc = sp.getString("accKey", "green");
        return new String[] { lang, theme, acc };
    }

    @PluginMethod
    public void syncUiPrefs(PluginCall call) {
        String lang = call.getString("lang", "ar");
        String theme = call.getString("theme", "auto");
        String accKey = call.getString("accKey", "green");
        safeContext().getApplicationContext()
            .getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("lang", "en".equals(lang) ? "en" : "ar")
            .putString("theme", ("light".equals(theme) || "dark".equals(theme)) ? theme : "auto")
            .putString("accKey", accKey != null ? accKey : "green")
            .apply();
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    public static int getMaxConcurrentDownloads(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE);
        int val = sp.getInt("maxConcurrent", 1);
        if (val < 1) return 1;
        if (val > 4) return 4;
        return val;
    }

    public static boolean getAllowMobileData(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean("allowMobileData", true);
    }

    public static boolean isOnMobileData(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network active = cm.getActiveNetwork();
                if (active == null) return false;
                NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                if (caps == null) return false;
                boolean hasWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
                boolean hasCell = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                return hasCell && !hasWifi;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    @PluginMethod
    public void syncDownloadPrefs(PluginCall call) {
        int rawMax = call.getInt("maxConcurrent", 1);
        int clamped = Math.max(1, Math.min(4, rawMax));
        boolean allowMobile = Boolean.TRUE.equals(call.getBoolean("allowMobileData", true));
        safeContext().getApplicationContext()
            .getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("maxConcurrent", clamped)
            .putBoolean("allowMobileData", allowMobile)
            .apply();
        synchronized (BG_SLOT_LOCK) {
            BG_SLOT_LOCK.notifyAll();
        }
        JSObject res = new JSObject();
        res.put("ok", true);
        res.put("maxConcurrent", clamped);
        res.put("allowMobileData", allowMobile);
        call.resolve(res);
    }

    @PluginMethod
    public void isMobileDataBlocked(PluginCall call) {
        Context appCtx = safeContext().getApplicationContext();
        boolean onCell = isOnMobileData(appCtx);
        boolean allow = getAllowMobileData(appCtx);
        JSObject res = new JSObject();
        res.put("onMobileData", onCell);
        res.put("allowMobileData", allow);
        res.put("blocked", onCell && !allow);
        call.resolve(res);
    }

    @PluginMethod
    public void enqueueBackgroundDownload(PluginCall call) {
        Context appCtx = safeContext().getApplicationContext();
        if (!getAllowMobileData(appCtx) && isOnMobileData(appCtx)) {
            call.reject("MOBILE_DATA_BLOCKED");
            return;
        }
        String sourceUrl = extractCleanUrl(call.getString("url", ""));
        String title = call.getString("title", "");
        String thumbnail = call.getString("thumbnail", "");
        String platform = call.getString("platform", "Web");
        String videoUrl = call.getString("videoUrl", "");
        String audioUrl = call.getString("audioUrl", "");
        String userAgent = call.getString("userAgent", MOBILE_CHROME_UA);
        String qualityKey = call.getString("qualityKey", "best");
        String sizeText = call.getString("sizeText", "");
        String filename = call.getString("filename", "tanzeelati-media.mp4");
        String mimeType = call.getString("mimeType", "video/mp4");
        String fallbackUrl = call.getString("fallbackUrl", "");
        boolean isAudio = Boolean.TRUE.equals(call.getBoolean("isAudio", false));
        boolean isImage = Boolean.TRUE.equals(call.getBoolean("isImage", false));
        int pos = enqueueBackgroundShareDownload(
            appCtx, sourceUrl, title, thumbnail, platform, videoUrl, audioUrl,
            userAgent, qualityKey, sizeText, filename, mimeType, fallbackUrl, isAudio, isImage
        );
        JSObject res = new JSObject();
        res.put("ok", true);
        res.put("queuePos", pos);
        call.resolve(res);
    }

    @PluginMethod
    public void drainPendingNativeHistory(PluginCall call) {
        SharedPreferences sp = safeContext().getApplicationContext().getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE);
        String raw = sp.getString(PENDING_NATIVE_HISTORY_KEY, "[]");
        sp.edit().remove(PENDING_NATIVE_HISTORY_KEY).apply();
        JSArray outArr = new JSArray();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                outArr.put(arr.get(i));
            }
        } catch (Exception ignored) {}
        JSObject res = new JSObject();
        res.put("items", outArr);
        call.resolve(res);
    }

    @PluginMethod
    public void getBgQueueCount(PluginCall call) {
        JSObject res = new JSObject();
        res.put("count", BG_QUEUE_IDS.size());
        call.resolve(res);
    }

    private static JSObject buildBgQueueSnapshotLocked() {
        JSArray arr = new JSArray();
        int idx = 0;
        for (JSONObject entry : BG_JOB_STATES.values()) {
            idx++;
            try {
                JSObject item = new JSObject(entry.toString());
                item.put("queuePos", idx);
                arr.put(item);
            } catch (Exception ignored) {}
        }
        JSObject snap = new JSObject();
        snap.put("jobs", arr);
        return snap;
    }

    private static void emitBgQueueSnapshot(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && (now - bgLastBroadcastMs) < 220L) {
            return;
        }
        TanzeelatiMediaPlugin inst = activeInstance;
        if (inst == null) return;
        JSObject snap;
        synchronized (BG_JOBS_LOCK) {
            bgLastBroadcastMs = now;
            snap = buildBgQueueSnapshotLocked();
        }
        try {
            inst.notifyListeners("bgQueueUpdated", snap, false);
        } catch (Exception ignored) {}
    }

    private static void cancelBackgroundJobInternal(Context ctx, String jobId) {
        cancelJobFromNotification(ctx, jobId);
    }

    private static PendingIntent buildActionBroadcastIntent(Context appCtx, String action, String jobId, int reqOffset) {
        Intent intent = new Intent(appCtx, DownloadActionReceiver.class);
        intent.setAction(action);
        intent.putExtra(DownloadActionReceiver.EXTRA_JOB_ID, jobId);
        int reqCode = Math.abs((jobId + "_" + reqOffset).hashCode());
        return PendingIntent.getBroadcast(
            appCtx,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)
        );
    }

    private static PendingIntent buildOpenDownloadsPendingIntent(Context appCtx, int notifId) {
        Intent openIntent = new Intent(appCtx, MainActivity.class);
        openIntent.putExtra("tanzeelati_open_tab", "S");
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
            appCtx,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)
        );
    }

    private static NotificationCompat.Builder buildDlNotification(
        Context appCtx,
        DownloadJobSpec spec,
        String contentText,
        int pct,
        boolean indeterminate,
        boolean isPausedState
    ) {
        String[] uiPrefs = getUiPrefs(appCtx);
        boolean isAr = !"en".equals(uiPrefs[0]);
        ensureDlNotificationChannel(appCtx);
        PendingIntent pi = buildOpenDownloadsPendingIntent(appCtx, spec.notifId);

        NotificationCompat.Builder b = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
            .setSmallIcon(isPausedState ? android.R.drawable.ic_media_pause : android.R.drawable.stat_sys_download)
            .setContentTitle(spec.displayTitle)
            .setContentText(contentText)
            .setOngoing(!isPausedState)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setProgress(100, Math.max(0, Math.min(100, pct)), indeterminate);

        if (isPausedState) {
            b.addAction(
                android.R.drawable.ic_media_play,
                isAr ? "تشغيل" : "Resume",
                buildActionBroadcastIntent(appCtx, DownloadActionReceiver.ACTION_RESUME, spec.jobId, 2)
            );
        } else {
            b.addAction(
                android.R.drawable.ic_media_pause,
                isAr ? "إيقاف مؤقت" : "Pause",
                buildActionBroadcastIntent(appCtx, DownloadActionReceiver.ACTION_PAUSE, spec.jobId, 1)
            );
        }
        b.addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            isAr ? "إلغاء" : "Cancel",
            buildActionBroadcastIntent(appCtx, DownloadActionReceiver.ACTION_CANCEL, spec.jobId, 3)
        );
        return b;
    }

    public static void pauseJobFromNotification(Context ctx, String jobId) {
        if (ctx == null || jobId == null || jobId.isEmpty()) return;
        Context appCtx = ctx.getApplicationContext();
        DownloadJobSpec spec = ACTIVE_JOBS.get(jobId);
        if (spec == null) return;
        spec.paused.set(true);
        String[] uiPrefs = getUiPrefs(appCtx);
        boolean isAr = !"en".equals(uiPrefs[0]);
        int pct = (int) Math.max(0, Math.min(100, Math.round(spec.lastPct)));
        String pText = isAr ? ("متوقف مؤقتاً" + (pct > 0 ? (" · " + pct + "%") : "")) : ("Paused" + (pct > 0 ? (" · " + pct + "%") : ""));
        safeNotify(appCtx, spec.notifId, buildDlNotification(appCtx, spec, pText, pct, false, true));

        if (spec.isBg) {
            synchronized (BG_JOBS_LOCK) {
                JSONObject st = BG_JOB_STATES.get(jobId);
                if (st != null) {
                    try { st.put("status", "paused"); } catch (Exception ignored) {}
                }
            }
            emitBgQueueSnapshot(true);
        }
        TanzeelatiMediaPlugin inst = activeInstance;
        if (inst != null) {
            inst.emitProgress(jobId, "paused", spec.lastPct > 0 ? spec.lastPct : -1, null, null, spec.lastDownloadedBytes, spec.lastTotalBytes);
        }
    }

    public static void resumeJobFromNotification(Context ctx, String jobId) {
        if (ctx == null || jobId == null || jobId.isEmpty()) return;
        Context appCtx = ctx.getApplicationContext();
        DownloadJobSpec spec = ACTIVE_JOBS.get(jobId);
        if (spec == null) {
            NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                Integer oldN = BG_NOTIF_IDS.remove(jobId);
                if (oldN != null) nm.cancel(oldN);
            }
            return;
        }
        spec.paused.set(false);
        spec.cancelled.set(false);

        String[] uiPrefs = getUiPrefs(appCtx);
        boolean isAr = !"en".equals(uiPrefs[0]);
        int pct = (int) Math.max(0, Math.min(100, Math.round(spec.lastPct)));
        String rText = isAr ? ("جاري استكمال التحميل… " + pct + "%") : ("Resuming download… " + pct + "%");
        safeNotify(appCtx, spec.notifId, buildDlNotification(appCtx, spec, rText, pct, pct <= 0, false));

        if (spec.isBg) {
            synchronized (BG_JOBS_LOCK) {
                JSONObject st = BG_JOB_STATES.get(jobId);
                if (st != null) {
                    try { st.put("status", "queued"); } catch (Exception ignored) {}
                }
            }
            emitBgQueueSnapshot(true);
            if (!spec.running.get()) {
                BG_QUEUE_EXECUTOR.execute(() -> executeBackgroundJobSpec(appCtx, spec, true));
            }
        } else {
            TanzeelatiMediaPlugin inst = activeInstance;
            if (inst != null) {
                inst.emitProgress(jobId, "downloading", spec.lastPct, null, null, spec.lastDownloadedBytes, spec.lastTotalBytes);
            }
            if (!spec.running.get()) {
                RESUME_EXECUTOR.execute(() -> executeForegroundJobSpec(appCtx, spec, true, null));
            }
        }
    }

    public static void cancelJobFromNotification(Context ctx, String jobId) {
        if (jobId == null || jobId.isEmpty()) return;
        Context appCtx = ctx != null ? ctx.getApplicationContext() : null;
        DownloadJobSpec spec = ACTIVE_JOBS.get(jobId);
        if (spec != null) {
            spec.cancelled.set(true);
            spec.paused.set(false);
        }
        AtomicBoolean flag = BG_CANCEL_FLAGS.get(jobId);
        if (flag != null) flag.set(true);

        Integer nId = spec != null ? spec.notifId : BG_NOTIF_IDS.get(jobId);
        if (nId != null && appCtx != null) {
            try {
                NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(nId);
            } catch (Throwable ignored) {}
        }

        boolean wasRunning = spec != null && spec.running.get();
        if (spec == null || spec.isBg) {
            synchronized (BG_JOBS_LOCK) {
                JSONObject st = BG_JOB_STATES.get(jobId);
                if (st != null && ("queued".equals(st.optString("status")) || "paused".equals(st.optString("status")) || !wasRunning)) {
                    BG_JOB_STATES.remove(jobId);
                    BG_QUEUE_IDS.remove(jobId);
                    BG_CANCEL_FLAGS.remove(jobId);
                    BG_NOTIF_IDS.remove(jobId);
                } else if (st != null) {
                    try { st.put("cancelling", true); } catch (Exception ignored) {}
                }
            }
            emitBgQueueSnapshot(true);
        }

        if (!wasRunning) {
            if (spec != null && appCtx != null) {
                try {
                    JSONObject histItem = new JSONObject();
                    histItem.put("id", jobId);
                    histItem.put("n", spec.filename);
                    histItem.put("a", spec.isAudio);
                    histItem.put("isImage", spec.isImage);
                    histItem.put("status", "cancelled");
                    histItem.put("formatKey", spec.qualityKey);
                    histItem.put("sourceUrl", extractCleanUrl(spec.sourcePageUrl));
                    histItem.put("platform", spec.platform);
                    histItem.put("sizeText", !spec.sizeText.isEmpty() ? spec.sizeText : "—");
                    if (!spec.thumbnail.isEmpty()) histItem.put("thumb", spec.thumbnail);
                    histItem.put("createdAtMs", System.currentTimeMillis());
                    appendPendingNativeHistory(appCtx, histItem);
                } catch (Exception ignored) {}
            }
            ACTIVE_JOBS.remove(jobId);
            JOB_SINKS.remove(jobId);
            if (appCtx != null) {
                deleteDir(new File(appCtx.getCacheDir(), "tanzeelati_" + jobId));
            }
            TanzeelatiMediaPlugin inst = activeInstance;
            if (inst != null) {
                inst.emitProgress(jobId, "cancelled", 0, null, null);
            }
        }
    }

    @PluginMethod
    public void getBackgroundQueueSnapshot(PluginCall call) {
        JSObject snap;
        synchronized (BG_JOBS_LOCK) {
            snap = buildBgQueueSnapshotLocked();
        }
        call.resolve(snap);
    }

    @PluginMethod
    public void pauseBackgroundDownload(PluginCall call) {
        String jobId = call.getString("jobId", "");
        pauseJobFromNotification(safeContext(), jobId);
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    @PluginMethod
    public void resumeBackgroundDownload(PluginCall call) {
        String jobId = call.getString("jobId", "");
        resumeJobFromNotification(safeContext(), jobId);
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    @PluginMethod
    public void cancelBackgroundDownload(PluginCall call) {
        String jobId = call.getString("jobId", "");
        cancelJobFromNotification(safeContext(), jobId);
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    public static void openInMainAppFromPopup(Context ctx, String url, String subject) {
        if (url != null && !url.trim().isEmpty()) {
            pendingSharedUrl = url.trim();
            pendingSharedSubject = subject != null ? subject.trim() : "";
            TanzeelatiMediaPlugin inst = activeInstance;
            if (inst != null) {
                JSObject data = new JSObject();
                data.put("url", pendingSharedUrl);
                data.put("subject", pendingSharedSubject);
                inst.notifyListeners("sharedLinkReceived", data, true);
            }
        }
        Intent openIntent = new Intent(ctx.getApplicationContext(), MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        ctx.startActivity(openIntent);
    }

    public static JSObject resolveMediaStandalone(Context ctx, String rawUrl) throws Exception {
        String clean = extractCleanUrl(rawUrl);
        return new TanzeelatiMediaPlugin(ctx).resolveMediaInternal(clean);
    }

    private static void ensureDlNotificationChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(DL_CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(
                    DL_CHANNEL_ID,
                    "Downloads",
                    NotificationManager.IMPORTANCE_LOW
                );
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
        }
    }

    private static void safeNotify(Context ctx, int id, NotificationCompat.Builder builder) {
        try {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(id, builder.build());
            }
        } catch (Throwable ignored) {}
    }

    private static void appendPendingNativeHistory(Context ctx, JSONObject itemObj) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE);
        synchronized (UI_PREFS_NAME) {
            try {
                JSONArray arr = new JSONArray(sp.getString(PENDING_NATIVE_HISTORY_KEY, "[]"));
                arr.put(itemObj);
                sp.edit().putString(PENDING_NATIVE_HISTORY_KEY, arr.toString()).apply();
            } catch (Exception ignored) {}
        }
        TanzeelatiMediaPlugin inst = activeInstance;
        if (inst != null) {
            try {
                JSObject data = new JSObject(itemObj.toString());
                inst.notifyListeners("nativeHistoryAdded", data, true);
            } catch (Exception ignored) {}
        }
    }

    public static int enqueueBackgroundShareDownload(
        Context ctx,
        String sourceUrl,
        String title,
        String thumbnail,
        String platform,
        String videoUrl,
        String audioUrl,
        String userAgent,
        String qualityKey,
        String sizeText,
        String filename,
        String mimeType,
        String fallbackUrl,
        boolean isAudio
    ) {
        return enqueueBackgroundShareDownload(
            ctx, sourceUrl, title, thumbnail, platform, videoUrl, audioUrl,
            userAgent, qualityKey, sizeText, filename, mimeType, fallbackUrl, isAudio, false
        );
    }

    public static int enqueueBackgroundShareDownload(
        Context ctx,
        String sourceUrl,
        String title,
        String thumbnail,
        String platform,
        String videoUrl,
        String audioUrl,
        String userAgent,
        String qualityKey,
        String sizeText,
        String filename,
        String mimeType,
        String fallbackUrl,
        boolean isAudio,
        boolean isImage
    ) {
        final Context appCtx = ctx.getApplicationContext();
        final String jobId = "bg_" + System.currentTimeMillis() + "_" + Integer.toHexString(Math.abs((sourceUrl + qualityKey).hashCode()));
        final int notifId = nextBgNotifId++;
        final String safeName = sanitizeFilename(filename);
        final String displayTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : safeName;
        final String cleanPlatform = (platform != null && !platform.trim().isEmpty()) ? platform.trim() : "Web";
        final String cleanSize = (sizeText != null && !"—".equals(sizeText.trim())) ? sizeText.trim() : "";

        DownloadJobSpec spec = new DownloadJobSpec(
            jobId, notifId, sourceUrl, title, displayTitle, thumbnail, cleanPlatform, cleanSize,
            videoUrl, audioUrl, userAgent, qualityKey, safeName, mimeType, "", fallbackUrl,
            false, isAudio, isImage, true
        );
        ACTIVE_JOBS.put(jobId, spec);
        BG_QUEUE_IDS.add(jobId);
        final int queuePos = BG_QUEUE_IDS.size();
        final String[] uiPrefs = getUiPrefs(appCtx);
        final boolean isAr = !"en".equals(uiPrefs[0]);

        BG_CANCEL_FLAGS.put(jobId, spec.cancelled);
        BG_NOTIF_IDS.put(jobId, notifId);
        synchronized (BG_JOBS_LOCK) {
            try {
                JSONObject st = new JSONObject();
                st.put("jobId", jobId);
                st.put("title", displayTitle);
                st.put("filename", safeName);
                st.put("thumbnail", thumbnail != null ? thumbnail : "");
                st.put("platform", cleanPlatform);
                st.put("sizeText", cleanSize);
                st.put("isAudio", isAudio);
                st.put("isImage", isImage);
                st.put("status", "queued");
                st.put("progress", 0);
                st.put("createdAtMs", System.currentTimeMillis());
                BG_JOB_STATES.put(jobId, st);
            } catch (Exception ignored) {}
        }
        emitBgQueueSnapshot(true);

        String qText = queuePos > 1
            ? (isAr ? "في قائمة الانتظار (#" + queuePos + ")" : "Queued (#" + queuePos + ")")
            : (isAr ? "جاري بدء التنزيل…" : "Starting download…");
        safeNotify(appCtx, notifId, buildDlNotification(appCtx, spec, qText, 0, true, false));

        BG_QUEUE_EXECUTOR.execute(() -> executeBackgroundJobSpec(appCtx, spec, false));
        return queuePos;
    }

    private static void executeBackgroundJobSpec(Context appCtx, DownloadJobSpec spec, boolean resume) {
        final String jobId = spec.jobId;
        final int notifId = spec.notifId;
        final String[] uiPrefs = getUiPrefs(appCtx);
        final boolean isAr = !"en".equals(uiPrefs[0]);
        final PendingIntent pi = buildOpenDownloadsPendingIntent(appCtx, notifId);

        if (spec.cancelled.get()) {
            ACTIVE_JOBS.remove(jobId);
            JOB_SINKS.remove(jobId);
            synchronized (BG_JOBS_LOCK) {
                BG_JOB_STATES.remove(jobId);
                BG_QUEUE_IDS.remove(jobId);
            }
            BG_CANCEL_FLAGS.remove(jobId);
            BG_NOTIF_IDS.remove(jobId);
            try {
                NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(notifId);
            } catch (Throwable ignored) {}
            emitBgQueueSnapshot(true);
            return;
        }

        if (spec.paused.get()) {
            return;
        }

        // Wait for an available concurrent background slot based on user setting (1..4)
        boolean slotAcquired = false;
        synchronized (BG_SLOT_LOCK) {
            while (!spec.cancelled.get() && !spec.paused.get() && BG_ACTIVE_SLOTS >= getMaxConcurrentDownloads(appCtx)) {
                try {
                    BG_SLOT_LOCK.wait(600L);
                } catch (InterruptedException ignored) {
                    if (spec.cancelled.get() || spec.paused.get()) return;
                }
            }
            if (spec.cancelled.get() || spec.paused.get()) {
                if (spec.cancelled.get()) {
                    ACTIVE_JOBS.remove(jobId);
                    JOB_SINKS.remove(jobId);
                    synchronized (BG_JOBS_LOCK) {
                        BG_JOB_STATES.remove(jobId);
                        BG_QUEUE_IDS.remove(jobId);
                    }
                    BG_CANCEL_FLAGS.remove(jobId);
                    BG_NOTIF_IDS.remove(jobId);
                    try {
                        NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                        if (nm != null) nm.cancel(notifId);
                    } catch (Throwable ignored) {}
                    emitBgQueueSnapshot(true);
                }
                return;
            }
            BG_ACTIVE_SLOTS++;
            slotAcquired = true;
        }

        // Mobile data guard before starting background download
        if (!getAllowMobileData(appCtx) && isOnMobileData(appCtx)) {
            if (slotAcquired) {
                synchronized (BG_SLOT_LOCK) {
                    BG_ACTIVE_SLOTS = Math.max(0, BG_ACTIVE_SLOTS - 1);
                    BG_SLOT_LOCK.notifyAll();
                }
            }
            ACTIVE_JOBS.remove(jobId);
            JOB_SINKS.remove(jobId);
            synchronized (BG_JOBS_LOCK) {
                BG_JOB_STATES.remove(jobId);
                BG_QUEUE_IDS.remove(jobId);
            }
            BG_CANCEL_FLAGS.remove(jobId);
            BG_NOTIF_IDS.remove(jobId);
            NotificationCompat.Builder err = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(spec.displayTitle)
                .setContentText(isAr ? "تم الإيقاف: بيانات الهاتف غير مسموحة" : "Paused: Mobile data disabled")
                .setAutoCancel(true)
                .setOngoing(false)
                .setContentIntent(pi)
                .setProgress(0, 0, false);
            safeNotify(appCtx, notifId, err);
            emitBgQueueSnapshot(true);
            return;
        }

        spec.running.set(true);
        synchronized (BG_JOBS_LOCK) {
            JSONObject st = BG_JOB_STATES.get(jobId);
            if (st != null) {
                try {
                    st.put("status", spec.isAudio ? "extracting" : "downloading");
                    if (!resume) st.put("progress", 0);
                } catch (Exception ignored) {}
            }
        }
        emitBgQueueSnapshot(true);

        TanzeelatiMediaPlugin worker = new TanzeelatiMediaPlugin(appCtx);
        final long[] lastNotifAt = new long[] { 0L };
        JOB_SINKS.put(jobId, (jId, phase, pct, speedMBs, etaSec, dlBytes, totBytes) -> {
            if ("complete".equals(phase) || "cancelled".equals(phase) || "paused".equals(phase) || "error".equals(phase)) {
                return;
            }
            if (pct >= 0) spec.lastPct = pct;
            if (dlBytes >= 0) spec.lastDownloadedBytes = dlBytes;
            if (totBytes >= 0) spec.lastTotalBytes = totBytes;
            boolean phaseChanged = false;
            synchronized (BG_JOBS_LOCK) {
                JSONObject st = BG_JOB_STATES.get(jobId);
                if (st != null && !spec.paused.get()) {
                    String nextStatus = "extracting".equals(phase) ? "extracting" : "downloading";
                    phaseChanged = !nextStatus.equals(st.optString("status"));
                    try {
                        st.put("status", nextStatus);
                        double safeBgPct = ("downloading".equals(phase) && spec.lastDownloadedBytes <= 0L && dlBytes <= 0L)
                            ? 0.0
                            : Math.max(0.0, Math.min(100.0, pct));
                        st.put("progress", safeBgPct);
                        if (speedMBs != null && !speedMBs.isEmpty()) st.put("speedMBs", speedMBs);
                        else st.remove("speedMBs");
                        if (etaSec != null && etaSec >= 0) st.put("etaSec", etaSec);
                        else st.remove("etaSec");
                        if (spec.lastDownloadedBytes > 0) st.put("downloadedBytes", spec.lastDownloadedBytes);
                        if (spec.lastTotalBytes > 0) st.put("totalBytes", spec.lastTotalBytes);
                    } catch (Exception ignored) {}
                }
            }
            emitBgQueueSnapshot(phaseChanged);

            if (spec.paused.get() || spec.cancelled.get()) return;
            long now = System.currentTimeMillis();
            if (!phaseChanged && (now - lastNotifAt[0]) < 350L) return;
            lastNotifAt[0] = now;
            String statusStr = "extracting".equals(phase)
                ? (isAr ? "جاري التجهيز والاستخراج… " : "Processing… ") + Math.round(pct) + "%"
                : (isAr ? "جاري التحميل… " : "Downloading… ") + Math.round(pct) + "%";
            if (spec.lastTotalBytes > 0 && spec.lastDownloadedBytes > 0) {
                statusStr += " · " + formatBytes(spec.lastDownloadedBytes, true) + " / " + formatBytes(spec.lastTotalBytes, true);
            } else if (spec.lastDownloadedBytes > 0) {
                statusStr += " · " + formatBytes(spec.lastDownloadedBytes, true);
            }
            if (speedMBs != null && !speedMBs.isEmpty()) statusStr += " · " + speedMBs + " MB/s";
            safeNotify(appCtx, notifId, buildDlNotification(appCtx, spec, statusStr, (int) Math.round(pct), false, false));
        });

        boolean keepForResume = false;
        try {
            JSObject result = worker.runDownloadCore(
                appCtx,
                jobId,
                extractCleanUrl(spec.sourcePageUrl),
                spec.videoUrl,
                spec.audioUrl,
                spec.userAgent,
                spec.qualityKey,
                spec.filename,
                spec.mimeType,
                spec.transcodeUrl,
                spec.fallbackUrl,
                spec.alreadyTranscoded,
                spec.isAudio,
                spec.isImage,
                resume,
                spec.thumbnail,
                spec.title,
                spec.platform,
                spec.cancelled,
                spec.paused
            );
            String finalName = result.optString("filename", spec.filename);
            String finalSavedPath = result.optString("savedPath", "");
            String finalSavedUri = result.optString("savedUri", "");
            long finalSize = result.optLong("fileSize", 0L);
            String formattedSize = finalSize > 0 ? formatBytes(finalSize, true) : (!spec.sizeText.isEmpty() ? spec.sizeText : "—");

            JSONObject histItem = new JSONObject();
            histItem.put("id", jobId);
            histItem.put("n", finalName);
            histItem.put("a", spec.isAudio);
            histItem.put("isImage", spec.isImage);
            histItem.put("sourceUrl", extractCleanUrl(spec.sourcePageUrl));
            histItem.put("platform", spec.platform);
            histItem.put("sizeText", formattedSize);
            histItem.put("mimeType", spec.mimeType);
            if (!finalSavedPath.isEmpty()) histItem.put("savedPath", finalSavedPath);
            if (!finalSavedUri.isEmpty()) histItem.put("savedUri", finalSavedUri);
            if (!spec.thumbnail.isEmpty()) histItem.put("thumb", spec.thumbnail);
            histItem.put("createdAtMs", System.currentTimeMillis());
            appendPendingNativeHistory(appCtx, histItem);

            NotificationCompat.Builder done = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(isAr ? "اكتمل الحفظ في التنزيلات" : "Saved to Downloads")
                .setContentText(finalName + (!"—".equals(formattedSize) ? (" · " + formattedSize) : ""))
                .setAutoCancel(true)
                .setOngoing(false)
                .setContentIntent(pi)
                .setProgress(0, 0, false);
            safeNotify(appCtx, notifId, done);
        } catch (Exception e) {
            if ("PAUSED".equals(e.getMessage()) || (spec.paused.get() && !spec.cancelled.get())) {
                keepForResume = true;
                int pct = (int) Math.max(0, Math.min(100, Math.round(spec.lastPct)));
                String pText = isAr ? ("متوقف مؤقتاً" + (pct > 0 ? (" · " + pct + "%") : "")) : ("Paused" + (pct > 0 ? (" · " + pct + "%") : ""));
                safeNotify(appCtx, notifId, buildDlNotification(appCtx, spec, pText, pct, false, true));
                synchronized (BG_JOBS_LOCK) {
                    JSONObject st = BG_JOB_STATES.get(jobId);
                    if (st != null) {
                        try { st.put("status", "paused"); } catch (Exception ignored) {}
                    }
                }
            } else if ("CANCELLED".equals(e.getMessage()) || spec.cancelled.get()) {
                try {
                    NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null) nm.cancel(notifId);
                } catch (Throwable ignored) {}
                try {
                    JSONObject histItem = new JSONObject();
                    histItem.put("id", jobId);
                    histItem.put("n", spec.filename);
                    histItem.put("a", spec.isAudio);
                    histItem.put("isImage", spec.isImage);
                    histItem.put("status", "cancelled");
                    histItem.put("formatKey", spec.qualityKey);
                    histItem.put("sourceUrl", extractCleanUrl(spec.sourcePageUrl));
                    histItem.put("platform", spec.platform);
                    histItem.put("sizeText", !spec.sizeText.isEmpty() ? spec.sizeText : "—");
                    if (!spec.thumbnail.isEmpty()) histItem.put("thumb", spec.thumbnail);
                    histItem.put("createdAtMs", System.currentTimeMillis());
                    appendPendingNativeHistory(appCtx, histItem);
                } catch (Exception ignored) {}
            } else {
                NotificationCompat.Builder err = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_notify_error)
                    .setContentTitle(spec.displayTitle)
                    .setContentText(isAr ? "تعذر إكمال التحميل" : "Download failed")
                    .setAutoCancel(true)
                    .setOngoing(false)
                    .setContentIntent(pi)
                    .setProgress(0, 0, false);
                safeNotify(appCtx, notifId, err);
                try {
                    JSONObject histItem = new JSONObject();
                    histItem.put("id", jobId);
                    histItem.put("n", spec.filename);
                    histItem.put("a", spec.isAudio);
                    histItem.put("isImage", spec.isImage);
                    histItem.put("status", "failed");
                    histItem.put("errorMsg", isAr ? "تعذر إكمال التحميل" : "Download failed");
                    histItem.put("formatKey", spec.qualityKey);
                    histItem.put("sourceUrl", extractCleanUrl(spec.sourcePageUrl));
                    histItem.put("platform", spec.platform);
                    histItem.put("sizeText", !spec.sizeText.isEmpty() ? spec.sizeText : "—");
                    if (!spec.thumbnail.isEmpty()) histItem.put("thumb", spec.thumbnail);
                    histItem.put("createdAtMs", System.currentTimeMillis());
                    appendPendingNativeHistory(appCtx, histItem);
                } catch (Exception ignored) {}
            }
        } finally {
            if (slotAcquired) {
                synchronized (BG_SLOT_LOCK) {
                    BG_ACTIVE_SLOTS = Math.max(0, BG_ACTIVE_SLOTS - 1);
                    BG_SLOT_LOCK.notifyAll();
                }
            }
            spec.running.set(false);
            JOB_SINKS.remove(jobId);
            if (!keepForResume) {
                ACTIVE_JOBS.remove(jobId);
                synchronized (BG_JOBS_LOCK) {
                    BG_JOB_STATES.remove(jobId);
                    BG_QUEUE_IDS.remove(jobId);
                }
                BG_CANCEL_FLAGS.remove(jobId);
                BG_NOTIF_IDS.remove(jobId);
            }
            emitBgQueueSnapshot(true);
        }
    }

    @PluginMethod
    public void signInWithGoogleNative(PluginCall call) {
        final String apiKey = call.getString("apiKey", "");
        final String authDomain = call.getString("authDomain", "");
        final String projectId = call.getString("projectId", "");
        final String appId = call.getString("appId", "");
        if (apiKey == null || apiKey.trim().isEmpty() || authDomain == null || authDomain.trim().isEmpty()) {
            call.reject("MISSING_FIREBASE_CONFIG");
            return;
        }
        Activity act = getActivity();
        if (act == null) {
            call.reject("NO_ACTIVITY");
            return;
        }

        // Cancel any lingering pending OAuth attempt
        ServerSocket oldSrv = pendingGoogleServer.getAndSet(null);
        if (oldSrv != null) {
            try { oldSrv.close(); } catch (Exception ignored) {}
        }
        if (pendingGoogleAuthCall != null && !pendingGoogleCompleted.get()) {
            try { pendingGoogleAuthCall.reject("CANCELLED"); } catch (Exception ignored) {}
        }

        final String state = UUID.randomUUID().toString();
        pendingGoogleAuthCall = call;
        pendingGoogleAuthState = state;
        pendingGoogleCompleted.set(false);
        final Context appCtx = safeContext().getApplicationContext();
        final String[] uiPrefs = getUiPrefs(appCtx);
        final boolean isAr = !"en".equals(uiPrefs[0]);

        executor.execute(() -> {
            ServerSocket server = null;
            try {
                server = new ServerSocket(0, 12, InetAddress.getByName("127.0.0.1"));
                pendingGoogleServer.set(server);
                final int port = server.getLocalPort();
                final String oauthUrl = "http://localhost:" + port + "/oauth.html?s=" + URLEncoder.encode(state, "UTF-8");

                final String html = buildLoopbackOauthHtml(apiKey, authDomain, projectId, appId, state, isAr);

                act.runOnUiThread(() -> {
                    try {
                        Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(oauthUrl));
                        Bundle extras = new Bundle();
                        extras.putBinder("android.support.customtabs.extra.SESSION", null);
                        browserIntent.putExtras(extras);
                        browserIntent.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF059669);
                        act.startActivity(browserIntent);
                    } catch (Throwable launchErr) {
                        if (pendingGoogleCompleted.compareAndSet(false, true)) {
                            pendingGoogleAuthCall = null;
                            pendingGoogleAuthState = null;
                            ServerSocket s2 = pendingGoogleServer.getAndSet(null);
                            if (s2 != null) {
                                try { s2.close(); } catch (Exception ignored) {}
                            }
                            call.reject("BROWSER_LAUNCH_FAILED");
                        }
                    }
                });

                long deadline = System.currentTimeMillis() + 180000L;
                while (!pendingGoogleCompleted.get() && System.currentTimeMillis() < deadline && !server.isClosed()) {
                    try {
                        server.setSoTimeout(3000);
                        Socket client = server.accept();
                        handleOauthSocketClient(client, appCtx, html, state, call);
                    } catch (java.net.SocketTimeoutException ignored) {
                    }
                }

                if (!pendingGoogleCompleted.get() && pendingGoogleAuthCall == call) {
                    pendingGoogleCompleted.set(true);
                    pendingGoogleAuthCall = null;
                    pendingGoogleAuthState = null;
                    call.reject("CANCELLED");
                }
            } catch (Exception e) {
                if (pendingGoogleCompleted.compareAndSet(false, true) && pendingGoogleAuthCall == call) {
                    pendingGoogleAuthCall = null;
                    pendingGoogleAuthState = null;
                    call.reject(e.getMessage() != null ? e.getMessage() : "GOOGLE_AUTH_FAILED");
                }
            } finally {
                if (server != null) {
                    try { server.close(); } catch (Exception ignored) {}
                }
                pendingGoogleServer.compareAndSet(server, null);
            }
        });
    }

    private static String buildLoopbackOauthHtml(
        String apiKey,
        String authDomain,
        String projectId,
        String appId,
        String state,
        boolean isAr
    ) {
        String cfgJson;
        try {
            cfgJson = new JSONObject()
                .put("apiKey", apiKey)
                .put("authDomain", authDomain)
                .put("projectId", projectId)
                .put("appId", appId)
                .toString();
        } catch (Exception ignored) {
            cfgJson = "{}";
        }
        String title = isAr ? "تسجيل الدخول بجوجل — تنزيلاتي" : "Google Sign-In — My Downloads";
        String heading = isAr ? "ربط حساب جوجل والمزامنة" : "Connect Google Account";
        String sub = isAr
            ? "اضغط الزر بالأسفل لاختيار حسابك في جوجل والعودة تلقائياً للتطبيق."
            : "Tap the button below to pick your Google account and return to the app.";
        String btnText = isAr ? "المتابعة بحساب جوجل" : "Continue with Google";
        String cancelText = isAr ? "إلغاء والعودة" : "Cancel";
        String doneText = isAr ? "تم ربط الحساب بنجاح! جاري العودة…" : "Signed in! Returning to app…";
        String errText = isAr ? "تعذر إتمام تسجيل الدخول. حاول مرة أخرى." : "Could not complete sign-in. Please try again.";
        String dir = isAr ? "rtl" : "ltr";

        return "<!doctype html><html dir='" + dir + "'><head><meta charset='utf-8'/>"
            + "<meta name='viewport' content='width=device-width,initial-scale=1'/>"
            + "<title>" + title + "</title>"
            + "<style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#0f172a;color:#f8fafc;font-family:system-ui,-apple-system,sans-serif;padding:20px;box-sizing:border-box}"
            + ".card{width:100%;max-width:380px;background:#1e293b;border:1px solid rgba(255,255,255,.12);border-radius:22px;padding:24px;text-align:center;box-shadow:0 18px 42px rgba(0,0,0,.45)}"
            + "h2{margin:0 0 8px;font-size:20px}p{margin:0 0 20px;color:#94a3b8;font-size:14px;line-height:1.55}"
            + "button{width:100%;min-height:48px;border-radius:14px;border:0;font-size:15px;font-weight:700;cursor:pointer;margin-bottom:10px}"
            + ".gbtn{background:#ffffff;color:#0f172a;display:flex;align-items:center;justify-content:center;gap:10px}"
            + ".cbtn{background:transparent;color:#94a3b8;border:1px solid rgba(255,255,255,.16)}"
            + ".msg{font-size:13px;margin-top:8px;min-height:20px;color:#38bdf8}</style></head><body>"
            + "<div class='card'>"
            + "<h2>" + heading + "</h2><p id='sub'>" + sub + "</p>"
            + "<button class='gbtn' id='goBtn'><span>G</span><span>" + btnText + "</span></button>"
            + "<button class='cbtn' id='cancelBtn'>" + cancelText + "</button>"
            + "<div class='msg' id='status'></div></div>"
            + "<script type='module'>"
            + "import { initializeApp } from 'https://www.gstatic.com/firebasejs/11.10.0/firebase-app.js';"
            + "import { getAuth, GoogleAuthProvider, signInWithPopup, signInWithRedirect, getRedirectResult } from 'https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js';"
            + "const cfg=" + cfgJson + ";const ST=" + JSONObject.quote(state) + ";"
            + "const app=initializeApp(cfg);const auth=getAuth(app);const prov=new GoogleAuthProvider();prov.setCustomParameters({prompt:'select_account'});"
            + "const stEl=document.getElementById('status');const goBtn=document.getElementById('goBtn');const cancelBtn=document.getElementById('cancelBtn');"
            + "async function finish(res){"
            + "const cred=GoogleAuthProvider.credentialFromResult(res);const idToken=cred?.idToken||'';const accessToken=cred?.accessToken||'';"
            + "if(!idToken&&!accessToken){throw new Error('NO_CRED');}"
            + "stEl.textContent=" + JSONObject.quote(doneText) + ";"
            + "await fetch('/complete',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({state:ST,idToken,accessToken})});"
            + "setTimeout(()=>{window.location.href='com.tanzeelati.app://oauth-done';},120);"
            + "}"
            + "getRedirectResult(auth).then(r=>{if(r&&r.user)return finish(r);}).catch(e=>{stEl.textContent=" + JSONObject.quote(errText) + ";});"
            + "goBtn.onclick=async()=>{stEl.textContent='';try{const r=await signInWithPopup(auth,prov);await finish(r);}catch(e){"
            + "const c=e?.code||'';if(c==='auth/popup-blocked'||c==='auth/operation-not-supported-in-this-environment'){await signInWithRedirect(auth,prov);return;}"
            + "if(c==='auth/popup-closed-by-user'||c==='auth/cancelled-popup-request'){return;}"
            + "stEl.textContent=" + JSONObject.quote(errText) + "+(c?' ('+c+')':'');"
            + "}};"
            + "cancelBtn.onclick=async()=>{try{await fetch('/cancel',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({state:ST})});}catch{}window.location.href='com.tanzeelati.app://oauth-done';};"
            + "</script></body></html>";
    }

    private void handleOauthSocketClient(Socket client, Context appCtx, String html, String expectedState, PluginCall call) {
        try (Socket s = client) {
            s.setSoTimeout(5000);
            BufferedReader reader = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String requestLine = reader.readLine();
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            String method = parts.length > 0 ? parts[0] : "GET";
            String path = parts.length > 1 ? parts[1] : "/";

            int contentLength = 0;
            String line;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                if (line.toLowerCase(Locale.US).startsWith("content-length:")) {
                    try {
                        contentLength = Integer.parseInt(line.substring(15).trim());
                    } catch (Exception ignored) {}
                }
            }

            String bodyStr = "";
            if (contentLength > 0 && contentLength < 65536) {
                char[] buf = new char[contentLength];
                int readTotal = 0;
                while (readTotal < contentLength) {
                    int r = reader.read(buf, readTotal, contentLength - readTotal);
                    if (r < 0) break;
                    readTotal += r;
                }
                bodyStr = new String(buf, 0, readTotal);
            }

            OutputStream os = s.getOutputStream();
            if ("POST".equalsIgnoreCase(method) && path.startsWith("/complete")) {
                JSONObject json = new JSONObject(bodyStr);
                String st = json.optString("state", "");
                String idToken = json.optString("idToken", "");
                String accessToken = json.optString("accessToken", "");
                writeHttpResponse(os, "200 OK", "application/json", "{\"ok\":true}");
                if (expectedState.equals(st) && (!idToken.isEmpty() || !accessToken.isEmpty())) {
                    if (pendingGoogleCompleted.compareAndSet(false, true)) {
                        pendingGoogleAuthCall = null;
                        pendingGoogleAuthState = null;
                        JSObject out = new JSObject();
                        out.put("idToken", idToken);
                        out.put("accessToken", accessToken);
                        call.resolve(out);
                        bringMainAppToFront(appCtx);
                        ServerSocket srv = pendingGoogleServer.getAndSet(null);
                        if (srv != null) {
                            try { srv.close(); } catch (Exception ignored) {}
                        }
                    }
                }
            } else if ("POST".equalsIgnoreCase(method) && path.startsWith("/cancel")) {
                writeHttpResponse(os, "200 OK", "application/json", "{\"ok\":true}");
                if (pendingGoogleCompleted.compareAndSet(false, true)) {
                    pendingGoogleAuthCall = null;
                    pendingGoogleAuthState = null;
                    call.reject("CANCELLED");
                    bringMainAppToFront(appCtx);
                    ServerSocket srv = pendingGoogleServer.getAndSet(null);
                    if (srv != null) {
                        try { srv.close(); } catch (Exception ignored) {}
                    }
                }
            } else {
                writeHttpResponse(os, "200 OK", "text/html; charset=utf-8", html);
            }
        } catch (Exception ignored) {}
    }

    private static void writeHttpResponse(OutputStream os, String status, String ct, String body) throws Exception {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 " + status + "\r\n"
            + "Content-Type: " + ct + "\r\n"
            + "Content-Length: " + b.length + "\r\n"
            + "Cache-Control: no-store\r\n"
            + "Connection: close\r\n\r\n";
        os.write(hdr.getBytes(StandardCharsets.US_ASCII));
        os.write(b);
        os.flush();
    }

    private static void bringMainAppToFront(Context appCtx) {
        try {
            Intent i = new Intent(appCtx, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            appCtx.startActivity(i);
        } catch (Exception ignored) {}
    }

    @PluginMethod
    public void resolveMedia(PluginCall call) {
        String rawUrl = call.getString("url", "");
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            call.reject("EMPTY_URL");
            return;
        }
        String targetUrl = extractCleanUrl(rawUrl);
        executor.execute(() -> {
            try {
                JSObject info = resolveMediaInternal(targetUrl);
                if (info == null) {
                    call.reject("EXTRACTION_FAILED");
                } else {
                    call.resolve(info);
                }
            } catch (Throwable e) {
                call.reject(e.getMessage() != null ? e.getMessage() : "EXTRACTION_FAILED");
            }
        });
    }

    @PluginMethod
    public void pauseDownload(PluginCall call) {
        String jobId = call.getString("jobId", "");
        if (jobId != null && !jobId.isEmpty()) {
            pauseJobFromNotification(safeContext(), jobId);
        }
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    @PluginMethod
    public void cancelDownload(PluginCall call) {
        String jobId = call.getString("jobId", "");
        if (jobId != null && !jobId.isEmpty()) {
            cancelJobFromNotification(safeContext(), jobId);
        }
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    @PluginMethod
    public void downloadMedia(PluginCall call) {
        String jobId = call.getString("jobId", "job_" + System.currentTimeMillis());
        String sourcePageUrl = extractCleanUrl(call.getString("url", ""));
        String videoUrl = call.getString("videoUrl", "");
        String audioUrl = call.getString("audioUrl", "");
        String userAgent = call.getString("userAgent", MOBILE_CHROME_UA);
        String qualityKey = call.getString("qualityKey", "best");
        String filename = sanitizeFilename(call.getString("filename", "tanzeelati-media.mp4"));
        String title = call.getString("title", "");
        String displayTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : filename;
        String thumbnail = call.getString("thumbnail", "");
        String platform = call.getString("platform", "");
        String mimeType = call.getString("mimeType", "video/mp4");
        String transcodeUrl = call.getString("transcodeUrl", "");
        String fallbackUrl = call.getString("fallbackUrl", "");
        boolean alreadyTranscoded = Boolean.TRUE.equals(call.getBoolean("alreadyTranscoded", false));
        boolean isAudio = Boolean.TRUE.equals(call.getBoolean("isAudio", false));
        boolean isImage = Boolean.TRUE.equals(call.getBoolean("isImage", false));
        boolean resume = Boolean.TRUE.equals(call.getBoolean("resume", false));

        final Context appCtx = safeContext().getApplicationContext();
        if (!getAllowMobileData(appCtx) && isOnMobileData(appCtx)) {
            call.reject("MOBILE_DATA_BLOCKED");
            return;
        }
        DownloadJobSpec prevSpec = resume ? ACTIVE_JOBS.get(jobId) : null;
        int notifId = prevSpec != null ? prevSpec.notifId : nextBgNotifId++;
        DownloadJobSpec spec = new DownloadJobSpec(
            jobId, notifId, sourcePageUrl, title, displayTitle, thumbnail, platform, "",
            videoUrl, audioUrl, userAgent, qualityKey, filename, mimeType, transcodeUrl, fallbackUrl,
            alreadyTranscoded, isAudio, isImage, false
        );
        if (prevSpec != null) {
            spec.lastPct = prevSpec.lastPct;
        }
        ACTIVE_JOBS.put(jobId, spec);

        String[] uiPrefs = getUiPrefs(appCtx);
        boolean isAr = !"en".equals(uiPrefs[0]);
        safeNotify(appCtx, notifId, buildDlNotification(
            appCtx,
            spec,
            isAr ? "جاري بدء التحميل…" : "Starting download…",
            resume ? (int) Math.max(0, Math.round(spec.lastPct)) : 0,
            !resume,
            false
        ));

        executor.execute(() -> executeForegroundJobSpec(appCtx, spec, resume, call));
    }

    private static void executeForegroundJobSpec(Context appCtx, DownloadJobSpec spec, boolean resume, PluginCall call) {
        final String jobId = spec.jobId;
        final int notifId = spec.notifId;
        final String[] uiPrefs = getUiPrefs(appCtx);
        final boolean isAr = !"en".equals(uiPrefs[0]);
        final PendingIntent pi = buildOpenDownloadsPendingIntent(appCtx, notifId);
        final long[] lastNotifAt = new long[] { 0L };

        if (spec.cancelled.get()) {
            ACTIVE_JOBS.remove(jobId);
            if (call != null) call.reject("CANCELLED");
            return;
        }

        spec.running.set(true);
        TanzeelatiMediaPlugin runner = new TanzeelatiMediaPlugin(appCtx);
        JOB_SINKS.put(jobId, (jId, phase, pct, speedMBs, etaSec, dlBytes, totBytes) -> {
            if ("complete".equals(phase) || "cancelled".equals(phase) || "paused".equals(phase) || "error".equals(phase)) {
                return;
            }
            if (pct >= 0) spec.lastPct = pct;
            if (dlBytes >= 0) spec.lastDownloadedBytes = dlBytes;
            if (totBytes >= 0) spec.lastTotalBytes = totBytes;
            if (spec.paused.get() || spec.cancelled.get()) return;
            long now = System.currentTimeMillis();
            if ((now - lastNotifAt[0]) < 350L) return;
            lastNotifAt[0] = now;
            String statusStr = "extracting".equals(phase)
                ? (isAr ? "جاري التجهيز والاستخراج… " : "Processing… ") + Math.round(pct) + "%"
                : (isAr ? "جاري التحميل… " : "Downloading… ") + Math.round(pct) + "%";
            if (spec.lastTotalBytes > 0 && spec.lastDownloadedBytes > 0) {
                statusStr += " · " + formatBytes(spec.lastDownloadedBytes, true) + " / " + formatBytes(spec.lastTotalBytes, true);
            } else if (spec.lastDownloadedBytes > 0) {
                statusStr += " · " + formatBytes(spec.lastDownloadedBytes, true);
            }
            if (speedMBs != null && !speedMBs.isEmpty()) statusStr += " · " + speedMBs + " MB/s";
            safeNotify(appCtx, notifId, buildDlNotification(appCtx, spec, statusStr, (int) Math.round(pct), false, false));
        });

        boolean keepForResume = false;
        try {
            JSObject result = runner.runDownloadCore(
                appCtx,
                jobId,
                spec.sourcePageUrl,
                spec.videoUrl,
                spec.audioUrl,
                spec.userAgent,
                spec.qualityKey,
                spec.filename,
                spec.mimeType,
                spec.transcodeUrl,
                spec.fallbackUrl,
                spec.alreadyTranscoded,
                spec.isAudio,
                spec.isImage,
                resume,
                spec.thumbnail,
                spec.title,
                spec.platform,
                spec.cancelled,
                spec.paused
            );
            String finalName = result.optString("filename", spec.filename);
            long finalSize = result.optLong("fileSize", 0L);
            String formattedSize = finalSize > 0 ? formatBytes(finalSize, true) : "";

            // When resumed directly from notification after UI PluginCall detached, queue into History & emit complete
            if (call == null) {
                try {
                    JSONObject histItem = new JSONObject();
                    histItem.put("id", jobId);
                    histItem.put("n", finalName);
                    histItem.put("a", spec.isAudio);
                    histItem.put("isImage", spec.isImage);
                    histItem.put("sourceUrl", spec.sourcePageUrl);
                    histItem.put("platform", spec.platform);
                    histItem.put("sizeText", !formattedSize.isEmpty() ? formattedSize : "—");
                    if (!spec.thumbnail.isEmpty()) histItem.put("thumb", spec.thumbnail);
                    histItem.put("createdAtMs", System.currentTimeMillis());
                    appendPendingNativeHistory(appCtx, histItem);
                } catch (Exception ignored) {}
            }

            NotificationCompat.Builder done = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(isAr ? "اكتمل الحفظ في التنزيلات" : "Saved to Downloads")
                .setContentText(finalName + (!formattedSize.isEmpty() ? (" · " + formattedSize) : ""))
                .setAutoCancel(true)
                .setOngoing(false)
                .setContentIntent(pi)
                .setProgress(0, 0, false);
            safeNotify(appCtx, notifId, done);
            if (call != null) call.resolve(result);
        } catch (Exception e) {
            if ("PAUSED".equals(e.getMessage()) || (spec.paused.get() && !spec.cancelled.get())) {
                keepForResume = true;
                int pct = (int) Math.max(0, Math.min(100, Math.round(spec.lastPct)));
                String pText = isAr ? ("متوقف مؤقتاً" + (pct > 0 ? (" · " + pct + "%") : "")) : ("Paused" + (pct > 0 ? (" · " + pct + "%") : ""));
                safeNotify(appCtx, notifId, buildDlNotification(appCtx, spec, pText, pct, false, true));
                runner.emitProgress(jobId, "paused", spec.lastPct > 0 ? spec.lastPct : -1, null, null);
                if (call != null) call.reject("PAUSED");
            } else {
                try {
                    NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null) nm.cancel(notifId);
                } catch (Throwable ignored) {}
                if ("CANCELLED".equals(e.getMessage()) || spec.cancelled.get()) {
                    if (call == null) {
                        try {
                            JSONObject histItem = new JSONObject();
                            histItem.put("id", jobId);
                            histItem.put("n", spec.filename);
                            histItem.put("a", spec.isAudio);
                            histItem.put("isImage", spec.isImage);
                            histItem.put("status", "cancelled");
                            histItem.put("formatKey", spec.qualityKey);
                            histItem.put("sourceUrl", spec.sourcePageUrl);
                            histItem.put("platform", spec.platform);
                            histItem.put("sizeText", !spec.sizeText.isEmpty() ? spec.sizeText : "—");
                            if (!spec.thumbnail.isEmpty()) histItem.put("thumb", spec.thumbnail);
                            histItem.put("createdAtMs", System.currentTimeMillis());
                            appendPendingNativeHistory(appCtx, histItem);
                        } catch (Exception ignored) {}
                    }
                    runner.emitProgress(jobId, "cancelled", 0, null, null);
                    if (call != null) call.reject("CANCELLED");
                } else {
                    NotificationCompat.Builder err = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_notify_error)
                        .setContentTitle(spec.displayTitle)
                        .setContentText(isAr ? "تعذر إكمال التحميل" : "Download failed")
                        .setAutoCancel(true)
                        .setOngoing(false)
                        .setContentIntent(pi)
                        .setProgress(0, 0, false);
                    safeNotify(appCtx, notifId, err);
                    if (call == null) {
                        try {
                            JSONObject histItem = new JSONObject();
                            histItem.put("id", jobId);
                            histItem.put("n", spec.filename);
                            histItem.put("a", spec.isAudio);
                            histItem.put("isImage", spec.isImage);
                            histItem.put("status", "failed");
                            histItem.put("errorMsg", isAr ? "تعذر إكمال التحميل" : "Download failed");
                            histItem.put("formatKey", spec.qualityKey);
                            histItem.put("sourceUrl", spec.sourcePageUrl);
                            histItem.put("platform", spec.platform);
                            histItem.put("sizeText", !spec.sizeText.isEmpty() ? spec.sizeText : "—");
                            if (!spec.thumbnail.isEmpty()) histItem.put("thumb", spec.thumbnail);
                            histItem.put("createdAtMs", System.currentTimeMillis());
                            appendPendingNativeHistory(appCtx, histItem);
                        } catch (Exception ignored) {}
                    }
                    runner.emitProgress(jobId, "error", 0, null, null);
                    if (call != null) call.reject(e.getMessage() != null ? e.getMessage() : "DOWNLOAD_FAILED");
                }
            }
        } finally {
            spec.running.set(false);
            JOB_SINKS.remove(jobId);
            if (!keepForResume) {
                ACTIVE_JOBS.remove(jobId);
            }
        }
    }

    private JSObject runDownloadCore(
        Context appCtx,
        String jobId,
        String sourcePageUrl,
        String videoUrl,
        String audioUrl,
        String userAgent,
        String qualityKey,
        String filename,
        String mimeType,
        String transcodeUrl,
        String fallbackUrl,
        boolean alreadyTranscoded,
        boolean isAudio,
        boolean isImage,
        boolean resume,
        String thumbnailUrl,
        String mediaTitle,
        String mediaPlatform,
        AtomicBoolean cancelled,
        AtomicBoolean paused
    ) throws Exception {
        File workDir = new File(appCtx.getCacheDir(), "tanzeelati_" + jobId);
        if (!resume && workDir.exists()) {
            deleteDir(workDir);
        }
        if (!workDir.exists()) {
            workDir.mkdirs();
        }
        try {
                String resolvedVideoUrl = videoUrl != null ? videoUrl.trim() : "";
                String resolvedAudioUrl = audioUrl != null ? audioUrl.trim() : "";
                String resolvedUA = (userAgent != null && !userAgent.trim().isEmpty()) ? userAgent : MOBILE_CHROME_UA;
                String resolvedFallbackUrl = fallbackUrl != null ? fallbackUrl.trim() : "";

                // If stream URLs weren't supplied, resolve them natively on device
                if ((isAudio && resolvedAudioUrl.isEmpty() && resolvedVideoUrl.isEmpty()) || (!isAudio && resolvedVideoUrl.isEmpty())) {
                    if (!resume) emitProgress(jobId, "downloading", 0, null, null);
                    JSObject fresh = resolveMediaInternal(sourcePageUrl);
                    if (fresh != null) {
                        if (isAudio) {
                            JSArray aOpts = (JSArray) fresh.get("audioOptions");
                            if (aOpts != null && aOpts.length() > 0) {
                                for (int i = 0; i < aOpts.length(); i++) {
                                    JSONObject opt = aOpts.getJSONObject(i);
                                    if (qualityKey.equals(opt.optString("key")) && opt.has("directUrl")) {
                                        resolvedAudioUrl = opt.optString("directUrl", "");
                                        resolvedUA = opt.optString("userAgent", resolvedUA);
                                        break;
                                    }
                                }
                                if (resolvedAudioUrl.isEmpty()) {
                                    JSONObject first = aOpts.getJSONObject(0);
                                    resolvedAudioUrl = first.optString("directUrl", "");
                                    resolvedUA = first.optString("userAgent", resolvedUA);
                                }
                            }
                            resolvedFallbackUrl = fresh.optString("fallbackStreamUrl", "");
                            if (resolvedAudioUrl.isEmpty()) {
                                resolvedAudioUrl = fresh.optString("fallbackAudioUrl", resolvedFallbackUrl);
                            }
                        } else {
                            JSArray vOpts = (JSArray) fresh.get("videoOptions");
                            if (vOpts != null && vOpts.length() > 0) {
                                JSONObject chosen = null;
                                for (int i = 0; i < vOpts.length(); i++) {
                                    JSONObject opt = vOpts.getJSONObject(i);
                                    if (qualityKey.equals(opt.optString("key"))) {
                                        chosen = opt;
                                        break;
                                    }
                                }
                                if (chosen == null) chosen = vOpts.getJSONObject(0);
                                resolvedVideoUrl = chosen.optString("directUrl", "");
                                resolvedAudioUrl = chosen.optString("audioUrl", "");
                                resolvedUA = chosen.optString("userAgent", resolvedUA);
                            }
                            resolvedFallbackUrl = fresh.optString("fallbackStreamUrl", "");
                            if (resolvedVideoUrl.isEmpty()) {
                                resolvedVideoUrl = resolvedFallbackUrl;
                            }
                        }
                    }
                }

                if (cancelled.get()) throw new Exception("CANCELLED");
                if (paused.get()) throw new Exception("PAUSED");

                String finalFilename = filename;
                String finalMimeType = mimeType;
                File finalTempFile = new File(workDir, finalFilename);

                if (isImage) {
                    String imgUrl = !resolvedVideoUrl.isEmpty() ? resolvedVideoUrl : (!resolvedFallbackUrl.isEmpty() ? resolvedFallbackUrl : sourcePageUrl);
                    if (imgUrl.isEmpty()) throw new Exception("NO_IMAGE_URL");
                    if (!finalFilename.toLowerCase(Locale.US).matches(".*\\.(jpg|jpeg|png|webp|gif)$")) {
                        finalFilename = replaceFileExt(finalFilename, ".jpg");
                        finalTempFile = new File(workDir, finalFilename);
                    }
                    File imgDone = new File(finalTempFile.getAbsolutePath() + ".done");
                    if (!resume || !imgDone.exists() || !finalTempFile.exists() || finalTempFile.length() == 0) {
                        downloadFile(imgUrl, resolvedUA, finalTempFile, jobId, "downloading", 0, 96, cancelled, paused);
                        try { imgDone.createNewFile(); } catch (Exception ignored) {}
                    }
                    if (isFakeTextOrHtml(finalTempFile)) {
                        throw new Exception("INVALID_IMAGE_HTML");
                    }
                    String sniffedExt = detectImageExtension(finalTempFile);
                    if (sniffedExt != null && !finalFilename.toLowerCase(Locale.US).endsWith(sniffedExt)) {
                        finalFilename = replaceFileExt(finalFilename, sniffedExt);
                        File renamed = new File(workDir, finalFilename);
                        if (renamed.exists()) renamed.delete();
                        if (finalTempFile.renameTo(renamed)) {
                            finalTempFile = renamed;
                        }
                    }
                    finalMimeType = inferStatusMime(finalFilename, false);
                    emitProgress(jobId, "extracting", 97, null, 1);
                } else if (isAudio) {
                    String stream = !resolvedAudioUrl.isEmpty() ? resolvedAudioUrl : resolvedVideoUrl;
                    String targetQ = ("mp3-320".equals(qualityKey) || "mp3-192".equals(qualityKey) || "opus".equals(qualityKey) || "m4a".equals(qualityKey))
                        ? qualityKey
                        : (finalFilename.toLowerCase(Locale.US).endsWith(".opus") ? "opus" : finalFilename.toLowerCase(Locale.US).endsWith(".m4a") ? "m4a" : "mp3-192");

                    if (alreadyTranscoded && !stream.isEmpty()) {
                        File doneMark = new File(finalTempFile.getAbsolutePath() + ".done");
                        if (!resume || !doneMark.exists() || !finalTempFile.exists() || finalTempFile.length() == 0) {
                            downloadFile(stream, resolvedUA, finalTempFile, jobId, "downloading", 0, 96, cancelled, paused);
                            try { doneMark.createNewFile(); } catch (Exception ignored) {}
                        }
                    } else {
                        String lowerName = finalFilename.toLowerCase(Locale.US);
                        boolean wantsMp3 = lowerName.endsWith(".mp3") || "mp3-320".equals(qualityKey) || "mp3-192".equals(qualityKey);
                        boolean wantsOpus = !wantsMp3 && (lowerName.endsWith(".opus") || "opus".equals(qualityKey));
                        String preferContainer = wantsOpus ? "webm" : "m4a";

                        List<AudioCandidate> initialCandidates = new ArrayList<>();
                        if (!stream.isEmpty()) {
                            initialCandidates.add(new AudioCandidate(stream, resolvedUA, "", 0L));
                        }
                        if (!resolvedVideoUrl.isEmpty() && !resolvedVideoUrl.equals(stream)) {
                            initialCandidates.add(new AudioCandidate(resolvedVideoUrl, resolvedUA, "", 0L));
                        }
                        if (!resolvedFallbackUrl.isEmpty() && !resolvedFallbackUrl.equals(stream) && !resolvedFallbackUrl.equals(resolvedVideoUrl)) {
                            initialCandidates.add(new AudioCandidate(resolvedFallbackUrl, resolvedUA, "", 0L));
                        }

                        File existingRaw = findExistingRawAudioFile(workDir);
                        File rawDone = new File(workDir, "raw_audio_src.done");
                        File typedRawFile = null;
                        Exception poolErr = null;
                        StringBuilder mp3Diag = new StringBuilder();

                        if (resume && rawDone.exists() && existingRaw != null && existingRaw.exists() && existingRaw.length() > 256 && !isFakeTextOrHtml(existingRaw)) {
                            typedRawFile = existingRaw;
                        } else {
                            if (existingRaw != null && existingRaw.exists()) existingRaw.delete();
                            if (rawDone.exists()) rawDone.delete();
                            Set<String> triedUrls = new HashSet<>();
                            try {
                                typedRawFile = downloadFromCandidatePool(
                                    workDir,
                                    initialCandidates,
                                    sourcePageUrl,
                                    preferContainer,
                                    triedUrls,
                                    jobId,
                                    cancelled,
                                    paused
                                );
                                if (typedRawFile != null && typedRawFile.exists() && typedRawFile.length() > 256) {
                                    try { rawDone.createNewFile(); } catch (Exception ignored) {}
                                }
                            } catch (Exception dlPoolEx) {
                                if ("CANCELLED".equals(dlPoolEx.getMessage()) || cancelled.get()) throw dlPoolEx;
                                if ("PAUSED".equals(dlPoolEx.getMessage()) || paused.get()) throw dlPoolEx;
                                poolErr = dlPoolEx;
                                typedRawFile = null;
                            }
                        }

                        if (cancelled.get()) throw new Exception("CANCELLED");
                        if (paused.get()) throw new Exception("PAUSED");

                        if (wantsMp3) {
                            int targetKbps = "mp3-320".equals(qualityKey) ? 320 : 192;
                            boolean mp3Ready = false;

                            if (typedRawFile != null && isMp3Header(typedRawFile)) {
                                copyFile(typedRawFile, finalTempFile);
                                mp3Ready = finalTempFile.exists() && finalTempFile.length() > 512;
                            }

                            // Two-stage audio pipeline: demux/extract standalone audio track BEFORE encoding MP3
                            File stage1Audio = typedRawFile;
                            File extractedClean = null;
                            if (!mp3Ready && typedRawFile != null) {
                                emitProgress(jobId, "extracting", 80, null, 4);
                                File cleanCandidate = extractCleanAudioFile(typedRawFile, workDir, "mp3", "stage1_audio", cancelled);
                                if (cleanCandidate != null && cleanCandidate.exists() && cleanCandidate.length() > 256) {
                                    if (!cleanCandidate.getAbsolutePath().equals(typedRawFile.getAbsolutePath())) {
                                        extractedClean = cleanCandidate;
                                    }
                                    stage1Audio = cleanCandidate;
                                }
                            }

                            if (!mp3Ready && stage1Audio != null && transcodeUrl != null && !transcodeUrl.trim().isEmpty()) {
                                emitProgress(jobId, "extracting", 82, null, 3);
                                mp3Ready = transcodeAudioViaServer(stage1Audio, finalTempFile, transcodeUrl.trim(), targetQ, cancelled);
                                if (mp3Ready && isFakeTextOrHtml(finalTempFile)) {
                                    finalTempFile.delete();
                                    mp3Ready = false;
                                }
                            }

                            if (!mp3Ready && stage1Audio != null) {
                                emitProgress(jobId, "extracting", 83, null, 4);
                                mp3Ready = OnDeviceMp3Encoder.encodeToMp3(
                                    stage1Audio,
                                    finalTempFile,
                                    targetKbps,
                                    cancelled,
                                    ratio -> emitProgress(jobId, "extracting", 83.0 + ratio * 14.0, null, null),
                                    mp3Diag
                                );
                                if (!mp3Ready && typedRawFile != stage1Audio && !isMp3Header(typedRawFile)) {
                                    File m4aTrans = new File(workDir, "norm_for_mp3_tc.m4a");
                                    if (transcodeAudioOnDeviceToM4a(typedRawFile, m4aTrans, cancelled)) {
                                        if (finalTempFile.exists()) finalTempFile.delete();
                                        mp3Ready = OnDeviceMp3Encoder.encodeToMp3(
                                            m4aTrans,
                                            finalTempFile,
                                            targetKbps,
                                            cancelled,
                                            ratio -> emitProgress(jobId, "extracting", 85.0 + ratio * 12.0, null, null),
                                            mp3Diag
                                        );
                                    }
                                    if (m4aTrans.exists()) m4aTrans.delete();
                                }
                                if (extractedClean != null && extractedClean.exists()) extractedClean.delete();
                                if (!mp3Ready && finalTempFile.exists()) finalTempFile.delete();
                            }

                            // Multi-source safety net: try alternate ANDROID_VR/ANDROID/IOS HLS/WebM/MP4 streams and encode MP3 on-device
                            if (!mp3Ready && !sourcePageUrl.isEmpty() && !sourcePageUrl.contains("/api/download/file/")) {
                                List<AudioCandidate> altPool = collectExtraAudioCandidates(sourcePageUrl, "m4a", extractYouTubeId(sourcePageUrl));
                                Set<String> altTried = new HashSet<>();
                                if (typedRawFile != null && !stream.isEmpty()) altTried.add(stream);
                                int altIdx = 0;
                                for (AudioCandidate alt : altPool) {
                                    if (cancelled.get()) throw new Exception("CANCELLED");
                                    if (paused.get()) throw new Exception("PAUSED");
                                    if (alt == null || alt.url.isEmpty() || altTried.contains(alt.url)) continue;
                                    if ("__YOUTUBE_BOT_CHECK__".equals(alt.url)) continue;
                                    altTried.add(alt.url);
                                    altIdx++;
                                    File altBin = new File(workDir, "alt_audio_" + altIdx + ".bin");
                                    try {
                                        downloadFile(alt.url, alt.ua, altBin, jobId, "extracting", 78, 86, cancelled, paused);
                                        if (!altBin.exists() || altBin.length() <= 256 || isFakeTextOrHtml(altBin)) {
                                            if (altBin.exists()) altBin.delete();
                                            continue;
                                        }
                                        File typedAlt = ensureTypedAudioFile(workDir, altBin, ".m4a", "alt_audio_" + altIdx);
                                        if (isMp3Header(typedAlt)) {
                                            copyFile(typedAlt, finalTempFile);
                                            mp3Ready = finalTempFile.exists() && finalTempFile.length() > 512;
                                        } else {
                                            File altEncodeIn = typedAlt;
                                            File altNormM4a = null;
                                            if (isAdtsAacHeader(typedAlt)) {
                                                altNormM4a = new File(workDir, "alt_norm_" + altIdx + ".m4a");
                                                if (remuxAdtsAacToM4a(typedAlt, altNormM4a)) {
                                                    altEncodeIn = altNormM4a;
                                                }
                                            }
                                            mp3Ready = OnDeviceMp3Encoder.encodeToMp3(
                                                altEncodeIn,
                                                finalTempFile,
                                                targetKbps,
                                                cancelled,
                                                ratio -> emitProgress(jobId, "extracting", 86.0 + ratio * 11.0, null, null),
                                                mp3Diag
                                            );
                                            if (!mp3Ready && altEncodeIn == typedAlt) {
                                                File m4aNorm2 = new File(workDir, "alt_norm2_" + altIdx + ".m4a");
                                                if (demuxAudioToM4a(typedAlt, m4aNorm2) || transcodeAudioOnDeviceToM4a(typedAlt, m4aNorm2, cancelled)) {
                                                    if (finalTempFile.exists()) finalTempFile.delete();
                                                    mp3Ready = OnDeviceMp3Encoder.encodeToMp3(
                                                        m4aNorm2,
                                                        finalTempFile,
                                                        targetKbps,
                                                        cancelled,
                                                        ratio -> emitProgress(jobId, "extracting", 86.0 + ratio * 11.0, null, null),
                                                        mp3Diag
                                                    );
                                                }
                                                if (m4aNorm2.exists()) m4aNorm2.delete();
                                            }
                                            if (altNormM4a != null && altNormM4a.exists()) altNormM4a.delete();
                                        }
                                        typedAlt.delete();
                                        if (mp3Ready && finalTempFile.exists() && finalTempFile.length() > 512) {
                                            break;
                                        }
                                        if (finalTempFile.exists()) finalTempFile.delete();
                                        mp3Ready = false;
                                    } catch (Exception altErr) {
                                        if ("CANCELLED".equals(altErr.getMessage()) || cancelled.get()) throw altErr;
                                        if ("PAUSED".equals(altErr.getMessage()) || paused.get()) throw altErr;
                                        if (poolErr == null) poolErr = altErr;
                                        if (altBin.exists()) altBin.delete();
                                    }
                                    if (altIdx >= 8) break;
                                }
                            }

                            if (!mp3Ready || !finalTempFile.exists() || finalTempFile.length() == 0) {
                                if (poolErr != null && "YOUTUBE_BOT_CHECK".equals(poolErr.getMessage()) && typedRawFile == null) {
                                    throw poolErr;
                                }
                                if (typedRawFile == null && poolErr != null) {
                                    throw poolErr;
                                }
                                String detail = mp3Diag.length() > 0 ? (":" + mp3Diag.toString()) : "";
                                throw new Exception("AUDIO_MP3_ENCODE_FAILED" + detail);
                            }
                        } else if (wantsOpus) {
                            emitProgress(jobId, "extracting", 84, null, 2);
                            boolean opusReady = false;

                            if (typedRawFile != null && isOggHeader(typedRawFile)) {
                                copyFile(typedRawFile, finalTempFile);
                                opusReady = finalTempFile.exists() && finalTempFile.length() > 256;
                            }

                            if (!opusReady && typedRawFile != null && isWebmHeader(typedRawFile)) {
                                if (remuxWebmOpusToOgg(typedRawFile, finalTempFile)) {
                                    opusReady = true;
                                } else if (transcodeUrl != null && !transcodeUrl.trim().isEmpty()
                                    && transcodeAudioViaServer(typedRawFile, finalTempFile, transcodeUrl.trim(), "opus", cancelled)) {
                                    opusReady = true;
                                } else {
                                    String webmName = replaceFileExt(finalFilename, ".webm");
                                    File webmFile = new File(workDir, webmName);
                                    copyFile(typedRawFile, webmFile);
                                    finalTempFile = webmFile;
                                    finalFilename = webmName;
                                    finalMimeType = "audio/webm";
                                    opusReady = true;
                                }
                            }

                            if (!opusReady && typedRawFile != null) {
                                if (transcodeUrl != null && !transcodeUrl.trim().isEmpty()
                                    && transcodeAudioViaServer(typedRawFile, finalTempFile, transcodeUrl.trim(), "opus", cancelled)) {
                                    opusReady = true;
                                } else {
                                    String m4aName = replaceFileExt(finalFilename, ".m4a");
                                    File m4aFile = new File(workDir, m4aName);
                                    if (demuxAudioToM4a(typedRawFile, m4aFile)
                                        || transcodeAudioOnDeviceToM4a(typedRawFile, m4aFile, cancelled)
                                        || isMp4OrM4aHeader(typedRawFile)) {
                                        if (!m4aFile.exists() || m4aFile.length() == 0) {
                                            copyFile(typedRawFile, m4aFile);
                                        }
                                        finalTempFile = m4aFile;
                                        finalFilename = m4aName;
                                        finalMimeType = "audio/mp4";
                                        opusReady = true;
                                    }
                                }
                            }

                            // Multi-source recovery if initial Opus/audio pool failed
                            if (!opusReady && !sourcePageUrl.isEmpty() && !sourcePageUrl.contains("/api/download/file/")) {
                                List<AudioCandidate> altPool = collectExtraAudioCandidates(sourcePageUrl, "webm", extractYouTubeId(sourcePageUrl));
                                Set<String> altTried = new HashSet<>();
                                if (!stream.isEmpty()) altTried.add(stream);
                                int altIdx = 0;
                                for (AudioCandidate alt : altPool) {
                                    if (cancelled.get()) throw new Exception("CANCELLED");
                                    if (paused.get()) throw new Exception("PAUSED");
                                    if (alt == null || alt.url.isEmpty() || altTried.contains(alt.url)) continue;
                                    altTried.add(alt.url);
                                    altIdx++;
                                    File altBin = new File(workDir, "alt_opus_" + altIdx + ".bin");
                                    try {
                                        downloadFile(alt.url, alt.ua, altBin, jobId, "extracting", 78, 92, cancelled, paused);
                                        if (!altBin.exists() || altBin.length() <= 256 || isFakeTextOrHtml(altBin)) {
                                            if (altBin.exists()) altBin.delete();
                                            continue;
                                        }
                                        File typedAlt = ensureTypedAudioFile(workDir, altBin, ".webm", "alt_opus_" + altIdx);
                                        if (isOggHeader(typedAlt)) {
                                            copyFile(typedAlt, finalTempFile);
                                            opusReady = true;
                                        } else if (isWebmHeader(typedAlt)) {
                                            if (!remuxWebmOpusToOgg(typedAlt, finalTempFile)) {
                                                String webmName = replaceFileExt(finalFilename, ".webm");
                                                File webmFile = new File(workDir, webmName);
                                                copyFile(typedAlt, webmFile);
                                                finalTempFile = webmFile;
                                                finalFilename = webmName;
                                                finalMimeType = "audio/webm";
                                            }
                                            opusReady = true;
                                        } else {
                                            String m4aName = replaceFileExt(finalFilename, ".m4a");
                                            File m4aFile = new File(workDir, m4aName);
                                            if (demuxAudioToM4a(typedAlt, m4aFile)
                                                || transcodeAudioOnDeviceToM4a(typedAlt, m4aFile, cancelled)
                                                || isMp4OrM4aHeader(typedAlt)) {
                                                if (!m4aFile.exists() || m4aFile.length() == 0) copyFile(typedAlt, m4aFile);
                                                finalTempFile = m4aFile;
                                                finalFilename = m4aName;
                                                finalMimeType = "audio/mp4";
                                                opusReady = true;
                                            }
                                        }
                                        typedAlt.delete();
                                        if (opusReady) break;
                                    } catch (Exception altErr) {
                                        if ("CANCELLED".equals(altErr.getMessage()) || cancelled.get()) throw altErr;
                                        if ("PAUSED".equals(altErr.getMessage()) || paused.get()) throw altErr;
                                        if (poolErr == null) poolErr = altErr;
                                        if (altBin.exists()) altBin.delete();
                                    }
                                    if (altIdx >= 8) break;
                                }
                            }

                            if (!opusReady) {
                                throw (typedRawFile == null && poolErr != null ? poolErr : new Exception("AUDIO_TRANSCODE_FAILED"));
                            }
                        } else {
                            // M4A / AAC target
                            emitProgress(jobId, "extracting", 84, null, 2);
                            boolean m4aReady = false;
                            if (typedRawFile != null) {
                                if (demuxAudioToM4a(typedRawFile, finalTempFile)) {
                                    m4aReady = true;
                                } else if (transcodeAudioOnDeviceToM4a(typedRawFile, finalTempFile, cancelled)) {
                                    m4aReady = true;
                                } else if (isMp4OrM4aHeader(typedRawFile)) {
                                    copyFile(typedRawFile, finalTempFile);
                                    m4aReady = true;
                                } else if (transcodeUrl != null && !transcodeUrl.trim().isEmpty()
                                    && transcodeAudioViaServer(typedRawFile, finalTempFile, transcodeUrl.trim(), "m4a", cancelled)) {
                                    m4aReady = true;
                                }
                            }

                            if (!m4aReady && !sourcePageUrl.isEmpty() && !sourcePageUrl.contains("/api/download/file/")) {
                                List<AudioCandidate> altPool = collectExtraAudioCandidates(sourcePageUrl, "m4a", extractYouTubeId(sourcePageUrl));
                                Set<String> altTried = new HashSet<>();
                                if (!stream.isEmpty()) altTried.add(stream);
                                int altIdx = 0;
                                for (AudioCandidate alt : altPool) {
                                    if (cancelled.get()) throw new Exception("CANCELLED");
                                    if (paused.get()) throw new Exception("PAUSED");
                                    if (alt == null || alt.url.isEmpty() || altTried.contains(alt.url)) continue;
                                    altTried.add(alt.url);
                                    altIdx++;
                                    File altBin = new File(workDir, "alt_m4a_" + altIdx + ".bin");
                                    try {
                                        downloadFile(alt.url, alt.ua, altBin, jobId, "extracting", 78, 90, cancelled, paused);
                                        if (!altBin.exists() || altBin.length() <= 256 || isFakeTextOrHtml(altBin)) {
                                            if (altBin.exists()) altBin.delete();
                                            continue;
                                        }
                                        File typedAlt = ensureTypedAudioFile(workDir, altBin, ".m4a", "alt_m4a_" + altIdx);
                                        if (demuxAudioToM4a(typedAlt, finalTempFile)
                                            || transcodeAudioOnDeviceToM4a(typedAlt, finalTempFile, cancelled)) {
                                            m4aReady = finalTempFile.exists() && finalTempFile.length() > 256;
                                        } else if (isMp4OrM4aHeader(typedAlt)) {
                                            copyFile(typedAlt, finalTempFile);
                                            m4aReady = finalTempFile.exists() && finalTempFile.length() > 256;
                                        }
                                        typedAlt.delete();
                                        if (m4aReady) break;
                                    } catch (Exception altErr) {
                                        if ("CANCELLED".equals(altErr.getMessage()) || cancelled.get()) throw altErr;
                                        if ("PAUSED".equals(altErr.getMessage()) || paused.get()) throw altErr;
                                        if (poolErr == null) poolErr = altErr;
                                        if (altBin.exists()) altBin.delete();
                                    }
                                    if (altIdx >= 8) break;
                                }
                            }

                            if (!m4aReady && typedRawFile != null && isOggHeader(typedRawFile)) {
                                String opusName = replaceFileExt(finalFilename, ".opus");
                                File opusFile = new File(workDir, opusName);
                                copyFile(typedRawFile, opusFile);
                                finalTempFile = opusFile;
                                finalFilename = opusName;
                                finalMimeType = "audio/ogg";
                                m4aReady = true;
                            } else if (!m4aReady && typedRawFile != null && isWebmHeader(typedRawFile)) {
                                String webmName = replaceFileExt(finalFilename, ".webm");
                                File webmFile = new File(workDir, webmName);
                                copyFile(typedRawFile, webmFile);
                                finalTempFile = webmFile;
                                finalFilename = webmName;
                                finalMimeType = "audio/webm";
                                m4aReady = true;
                            }

                            if (!m4aReady) {
                                throw (typedRawFile == null && poolErr != null ? poolErr : new Exception("AUDIO_TRANSCODE_FAILED"));
                            }
                        }

                        if (typedRawFile != null && typedRawFile.exists()) typedRawFile.delete();
                        if (rawDone.exists()) rawDone.delete();
                    }
                    emitProgress(jobId, "extracting", 97, null, 1);
                } else {
                    if (resolvedVideoUrl.isEmpty()) throw new Exception("NO_VIDEO_STREAM");
                    boolean needsMux = !resolvedAudioUrl.isEmpty() && !resolvedAudioUrl.equals(resolvedVideoUrl);
                    try {
                        if (needsMux) {
                            File vTmp = new File(workDir, "video_track.mp4");
                            File vDone = new File(vTmp.getAbsolutePath() + ".done");
                            File aTmp = new File(workDir, "audio_track.m4a");
                            File aDone = new File(aTmp.getAbsolutePath() + ".done");
                            if (!resume || !vDone.exists() || !vTmp.exists() || vTmp.length() == 0) {
                                downloadFile(resolvedVideoUrl, resolvedUA, vTmp, jobId, "downloading", 0, 72, cancelled, paused);
                                try { vDone.createNewFile(); } catch (Exception ignored) {}
                            }
                            if (!resume || !aDone.exists() || !aTmp.exists() || aTmp.length() == 0) {
                                downloadFile(resolvedAudioUrl, resolvedUA, aTmp, jobId, "downloading", 72, 92, cancelled, paused);
                                try { aDone.createNewFile(); } catch (Exception ignored) {}
                            }
                            if (cancelled.get()) throw new Exception("CANCELLED");
                            if (paused.get()) throw new Exception("PAUSED");
                            emitProgress(jobId, "extracting", 94, null, 2);
                            boolean muxOk = muxMp4AndM4a(vTmp, aTmp, finalTempFile);
                            if (!muxOk || !finalTempFile.exists() || finalTempFile.length() == 0) {
                                boolean fbOk = false;
                                if (!resolvedFallbackUrl.isEmpty() && !resolvedFallbackUrl.equals(resolvedVideoUrl)) {
                                    try {
                                        if (finalTempFile.exists()) finalTempFile.delete();
                                        downloadFile(resolvedFallbackUrl, resolvedUA, finalTempFile, jobId, "downloading", 0, 96, cancelled, paused);
                                        fbOk = finalTempFile.exists() && finalTempFile.length() > 0;
                                    } catch (Exception fbErr) {
                                        if ("CANCELLED".equals(fbErr.getMessage()) || cancelled.get()) throw fbErr;
                                        if ("PAUSED".equals(fbErr.getMessage()) || paused.get()) throw fbErr;
                                    }
                                }
                                if (!fbOk && !sourcePageUrl.isEmpty() && !sourcePageUrl.equals(resolvedVideoUrl) && !sourcePageUrl.contains("/api/download/file/")) {
                                    try {
                                        JSObject freshFb = resolveMediaInternal(sourcePageUrl);
                                        if (freshFb != null) {
                                            String progFb = freshFb.optString("fallbackStreamUrl", "");
                                            if (!progFb.isEmpty() && !progFb.equals(resolvedVideoUrl)) {
                                                if (finalTempFile.exists()) finalTempFile.delete();
                                                downloadFile(progFb, resolvedUA, finalTempFile, jobId, "downloading", 0, 96, cancelled, paused);
                                                fbOk = finalTempFile.exists() && finalTempFile.length() > 0;
                                            }
                                        }
                                    } catch (Exception fbErr2) {
                                        if ("CANCELLED".equals(fbErr2.getMessage()) || cancelled.get()) throw fbErr2;
                                        if ("PAUSED".equals(fbErr2.getMessage()) || paused.get()) throw fbErr2;
                                    }
                                }
                                if (!fbOk) {
                                    copyFile(vTmp, finalTempFile);
                                }
                            }
                            vTmp.delete();
                            vDone.delete();
                            aTmp.delete();
                            aDone.delete();
                        } else {
                            File vSingleDone = new File(finalTempFile.getAbsolutePath() + ".done");
                            if (!resume || !vSingleDone.exists() || !finalTempFile.exists() || finalTempFile.length() == 0) {
                                downloadFile(resolvedVideoUrl, resolvedUA, finalTempFile, jobId, "downloading", 0, 96, cancelled, paused);
                                try { vSingleDone.createNewFile(); } catch (Exception ignored) {}
                            }
                        }
                    } catch (Exception vErr) {
                        if ("CANCELLED".equals(vErr.getMessage()) || cancelled.get()) throw vErr;
                        if ("PAUSED".equals(vErr.getMessage()) || paused.get()) throw vErr;
                        boolean vRecovered = false;
                        if (!sourcePageUrl.isEmpty() && !sourcePageUrl.equals(resolvedVideoUrl) && !sourcePageUrl.contains("/api/download/file/")) {
                            JSObject refreshed = resolveMediaInternal(sourcePageUrl);
                            if (refreshed != null) {
                                JSArray vOpts = (JSArray) refreshed.get("videoOptions");
                                String freshV = "";
                                String freshA = "";
                                String freshUa = resolvedUA;
                                String freshAudioUa = resolvedUA;
                                if (vOpts != null && vOpts.length() > 0) {
                                    JSONObject matched = null;
                                    for (int i = 0; i < vOpts.length(); i++) {
                                        JSONObject o = vOpts.getJSONObject(i);
                                        if (qualityKey.equals(o.optString("key"))) {
                                            matched = o;
                                            break;
                                        }
                                    }
                                    if (matched == null) matched = vOpts.getJSONObject(0);
                                    freshV = matched.optString("directUrl", "");
                                    freshA = matched.optString("audioUrl", "");
                                    freshUa = matched.optString("userAgent", resolvedUA);
                                    freshAudioUa = matched.optString("audioUserAgent", freshUa);
                                }
                                if (freshV.isEmpty()) freshV = refreshed.optString("fallbackStreamUrl", "");
                                if (!freshV.isEmpty()) {
                                    if (!freshA.isEmpty() && !freshA.equals(freshV)) {
                                        File vTmp2 = new File(workDir, "video_track_r.mp4");
                                        File aTmp2 = new File(workDir, "audio_track_r.m4a");
                                        downloadFile(freshV, freshUa, vTmp2, jobId, "downloading", 0, 72, cancelled, paused);
                                        downloadFile(freshA, freshAudioUa, aTmp2, jobId, "downloading", 72, 92, cancelled, paused);
                                        emitProgress(jobId, "extracting", 94, null, 2);
                                        if (!muxMp4AndM4a(vTmp2, aTmp2, finalTempFile)) {
                                            copyFile(vTmp2, finalTempFile);
                                        }
                                        vTmp2.delete();
                                        aTmp2.delete();
                                    } else {
                                        if (finalTempFile.exists()) finalTempFile.delete();
                                        downloadFile(freshV, freshUa, finalTempFile, jobId, "downloading", 0, 96, cancelled, paused);
                                    }
                                    vRecovered = true;
                                }
                            }
                        }
                        if (!vRecovered) throw vErr;
                    }
                }

                if (cancelled.get()) throw new Exception("CANCELLED");
                if (paused.get()) throw new Exception("PAUSED");
                if (!finalTempFile.exists() || finalTempFile.length() == 0) {
                    throw new Exception("EMPTY_FILE");
                }

                emitProgress(jobId, "extracting", 98, null, 1);
                if (!isImage && thumbnailUrl != null && !thumbnailUrl.trim().isEmpty()) {
                    try {
                        embedThumbnailCoverIfPossible(
                            workDir,
                            finalTempFile,
                            finalFilename,
                            thumbnailUrl.trim(),
                            resolvedUA,
                            mediaTitle,
                            mediaPlatform,
                            isAudio,
                            cancelled
                        );
                    } catch (Throwable ignored) {}
                }
                SavedMediaRef savedRef = saveToDownloadsRef(finalTempFile, finalFilename, finalMimeType);
                long finalSize = finalTempFile.length();

                emitProgress(jobId, "complete", 100, null, 0, finalSize, finalSize);

                JSObject result = new JSObject();
                result.put("ok", true);
                result.put("jobId", jobId);
                result.put("filename", finalFilename);
                result.put("savedPath", savedRef.savedPath);
                if (savedRef.contentUri != null && !savedRef.contentUri.isEmpty()) {
                    result.put("savedUri", savedRef.contentUri);
                }
                result.put("fileSize", finalSize);
                return result;
        } finally {
            if (!paused.get()) {
                deleteDir(workDir);
            }
        }
    }

    private void emitProgress(String jobId, String phase, double progress, String speedMBs, Integer etaSec) {
        emitProgress(jobId, phase, progress, speedMBs, etaSec, -1L, -1L);
    }

    private void emitProgress(
        String jobId,
        String phase,
        double progress,
        String speedMBs,
        Integer etaSec,
        long downloadedBytes,
        long totalBytes
    ) {
        double clamped = ("downloading".equals(phase) && downloadedBytes == 0L)
            ? 0.0
            : Math.max(0.0, Math.min(100.0, progress));
        double rounded = Math.round(clamped * 10.0) / 10.0;
        ProgressSink sink = JOB_SINKS.get(jobId);
        if (sink != null) {
            try {
                sink.onProgress(jobId, phase, rounded, speedMBs, etaSec, downloadedBytes, totalBytes);
            } catch (Exception ignored) {}
        }
        TanzeelatiMediaPlugin inst = activeInstance;
        if (inst != null) {
            JSObject data = new JSObject();
            data.put("jobId", jobId);
            data.put("phase", phase);
            data.put("progress", rounded);
            if (speedMBs != null) data.put("speedMBs", speedMBs);
            if (etaSec != null) data.put("etaSec", etaSec);
            if (downloadedBytes >= 0) data.put("downloadedBytes", downloadedBytes);
            if (totalBytes >= 0) data.put("totalBytes", totalBytes);
            inst.notifyListeners("downloadProgress", data);
        }
    }

    private static boolean downloadAndNormalizeCoverJpeg(
        String thumbUrl,
        String userAgent,
        File outJpg,
        AtomicBoolean cancelled
    ) {
        if (thumbUrl == null || thumbUrl.trim().isEmpty()) return false;
        String cleanUrl = thumbUrl.trim();
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) return false;
        HttpURLConnection conn = null;
        try {
            String ua = (userAgent != null && !userAgent.trim().isEmpty()) ? userAgent : MOBILE_CHROME_UA;
            conn = openConnectionFollowingRedirects(cleanUrl, ua, 10000, "GET", true);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                conn.disconnect();
                conn = openConnectionFollowingRedirects(cleanUrl, DESKTOP_CHROME_UA, 10000, "GET", false);
                code = conn.getResponseCode();
            }
            if (code < 200 || code >= 300) return false;

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            try (InputStream in = new BufferedInputStream(conn.getInputStream(), 16384)) {
                int r;
                while ((r = in.read(buf)) != -1) {
                    if (cancelled != null && cancelled.get()) return false;
                    bos.write(buf, 0, r);
                    if (bos.size() > 8 * 1024 * 1024) return false;
                }
            }
            byte[] rawBytes = bos.toByteArray();
            if (rawBytes.length < 128) return false;

            Bitmap bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.length);
            if (bmp == null) return false;
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            if (w <= 0 || h <= 0) {
                bmp.recycle();
                return false;
            }
            int maxDim = 1080;
            Bitmap target = bmp;
            if (w > maxDim || h > maxDim) {
                float scale = Math.min((float) maxDim / w, (float) maxDim / h);
                int nw = Math.max(1, Math.round(w * scale));
                int nh = Math.max(1, Math.round(h * scale));
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true);
                if (scaled != bmp) {
                    bmp.recycle();
                    target = scaled;
                }
            }
            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(outJpg))) {
                boolean ok = target.compress(Bitmap.CompressFormat.JPEG, 88, out);
                out.flush();
                target.recycle();
                return ok && outJpg.exists() && outJpg.length() > 128;
            } catch (Throwable t) {
                try { target.recycle(); } catch (Throwable ignored) {}
                return false;
            }
        } catch (Throwable t) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static byte[] readFileBytes(File f) throws Exception {
        byte[] out = new byte[(int) f.length()];
        try (FileInputStream fis = new FileInputStream(f)) {
            int off = 0;
            while (off < out.length) {
                int r = fis.read(out, off, out.length - off);
                if (r < 0) break;
                off += r;
            }
        }
        return out;
    }

    private static void writeU32BE(OutputStream out, long v) throws Exception {
        out.write((int) ((v >>> 24) & 0xFF));
        out.write((int) ((v >>> 16) & 0xFF));
        out.write((int) ((v >>> 8) & 0xFF));
        out.write((int) (v & 0xFF));
    }

    private static void writeSynchsafe32(OutputStream out, int v) throws Exception {
        out.write((v >>> 21) & 0x7F);
        out.write((v >>> 14) & 0x7F);
        out.write((v >>> 7) & 0x7F);
        out.write(v & 0x7F);
    }

    private static void writeId3v23TextFrame(ByteArrayOutputStream frames, String frameId, String text) throws Exception {
        if (text == null || text.trim().isEmpty()) return;
        byte[] textBytes = text.trim().getBytes(StandardCharsets.UTF_16LE);
        int payloadLen = 1 + 2 + textBytes.length; // encoding(0x01) + BOM(FF FE) + UTF-16LE bytes
        frames.write(frameId.getBytes(StandardCharsets.US_ASCII));
        writeU32BE(frames, payloadLen);
        frames.write(0); // flags
        frames.write(0);
        frames.write(0x01); // UTF-16 with BOM
        frames.write(0xFF);
        frames.write(0xFE);
        frames.write(textBytes);
    }

    private static boolean embedCoverArtInMp3(File mp3File, File coverJpg, String title, String artist, File outFile) {
        try {
            byte[] jpeg = readFileBytes(coverJpg);
            if (jpeg.length < 128) return false;

            long audioOffset = 0L;
            try (FileInputStream fis = new FileInputStream(mp3File)) {
                byte[] hdr = new byte[10];
                if (fis.read(hdr) == 10 && hdr[0] == 'I' && hdr[1] == 'D' && hdr[2] == '3') {
                    int tagSize = ((hdr[6] & 0x7F) << 21)
                        | ((hdr[7] & 0x7F) << 14)
                        | ((hdr[8] & 0x7F) << 7)
                        | (hdr[9] & 0x7F);
                    int footer = ((hdr[5] & 0x10) != 0) ? 10 : 0;
                    long candidate = 10L + tagSize + footer;
                    if (candidate < mp3File.length()) {
                        audioOffset = candidate;
                    }
                }
            }

            ByteArrayOutputStream frames = new ByteArrayOutputStream();
            writeId3v23TextFrame(frames, "TIT2", title);
            writeId3v23TextFrame(frames, "TPE1", artist);

            // APIC frame: ISO-8859-1 mime "image/jpeg\0" + picType 0x03 (front cover) + desc "\0" + jpeg
            byte[] mime = "image/jpeg".getBytes(StandardCharsets.US_ASCII);
            int apicLen = 1 + mime.length + 1 + 1 + 1 + jpeg.length;
            frames.write("APIC".getBytes(StandardCharsets.US_ASCII));
            writeU32BE(frames, apicLen);
            frames.write(0);
            frames.write(0);
            frames.write(0x00); // ISO-8859-1
            frames.write(mime);
            frames.write(0x00); // null terminator for MIME
            frames.write(0x03); // Front cover
            frames.write(0x00); // Empty description null-terminated
            frames.write(jpeg);

            byte[] frameBytes = frames.toByteArray();
            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(outFile), 32768);
                 FileInputStream in = new FileInputStream(mp3File)) {
                out.write('I');
                out.write('D');
                out.write('3');
                out.write(0x03); // ID3v2.3
                out.write(0x00);
                out.write(0x00); // flags
                writeSynchsafe32(out, frameBytes.length);
                out.write(frameBytes);

                long skipped = 0L;
                while (skipped < audioOffset) {
                    long s = in.skip(audioOffset - skipped);
                    if (s <= 0) break;
                    skipped += s;
                }
                byte[] buf = new byte[32768];
                int r;
                while ((r = in.read(buf)) != -1) {
                    out.write(buf, 0, r);
                }
                out.flush();
            }
            return outFile.exists() && outFile.length() > mp3File.length() - audioOffset;
        } catch (Throwable t) {
            return false;
        }
    }

    private static long readU32BE(byte[] b, int off) {
        return ((b[off] & 0xFFL) << 24)
            | ((b[off + 1] & 0xFFL) << 16)
            | ((b[off + 2] & 0xFFL) << 8)
            | (b[off + 3] & 0xFFL);
    }

    private static long readU64BE(byte[] b, int off) {
        return (readU32BE(b, off) << 32) | readU32BE(b, off + 4);
    }

    private static void putU32BE(byte[] b, int off, long v) {
        b[off] = (byte) ((v >>> 24) & 0xFF);
        b[off + 1] = (byte) ((v >>> 16) & 0xFF);
        b[off + 2] = (byte) ((v >>> 8) & 0xFF);
        b[off + 3] = (byte) (v & 0xFF);
    }

    private static void putU64BE(byte[] b, int off, long v) {
        putU32BE(b, off, v >>> 32);
        putU32BE(b, off + 4, v & 0xFFFFFFFFL);
    }

    private static byte[] wrapMp4Box(String type4, byte[] payload) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(8 + payload.length);
        writeU32BE(bos, 8L + payload.length);
        bos.write(type4.getBytes(StandardCharsets.US_ASCII));
        bos.write(payload);
        return bos.toByteArray();
    }

    private static byte[] buildMp4CovrAtom(byte[] jpegBytes) throws Exception {
        ByteArrayOutputStream dataPayload = new ByteArrayOutputStream(8 + jpegBytes.length);
        writeU32BE(dataPayload, 13L); // Well-known type 13 = JPEG
        writeU32BE(dataPayload, 0L);  // Locale = 0
        dataPayload.write(jpegBytes);
        byte[] dataBox = wrapMp4Box("data", dataPayload.toByteArray());
        return wrapMp4Box("covr", dataBox);
    }

    private static byte[] buildMp4MdirHdlrBox() throws Exception {
        ByteArrayOutputStream p = new ByteArrayOutputStream(25);
        writeU32BE(p, 0L); // version + flags
        writeU32BE(p, 0L); // pre_defined
        p.write("mdir".getBytes(StandardCharsets.US_ASCII));
        p.write("appl".getBytes(StandardCharsets.US_ASCII));
        writeU32BE(p, 0L);
        writeU32BE(p, 0L);
        p.write(0); // empty name
        return wrapMp4Box("hdlr", p.toByteArray());
    }

    private static byte[] buildUpdatedMetaBox(byte[] existingMetaPayload, byte[] covrAtom) throws Exception {
        ByteArrayOutputStream outChildren = new ByteArrayOutputStream();
        boolean hasHdlr = false;
        boolean hasIlst = false;
        int start = 4; // skip version+flags
        if (existingMetaPayload != null && existingMetaPayload.length >= 4) {
            int pos = start;
            while (pos + 8 <= existingMetaPayload.length) {
                long sz = readU32BE(existingMetaPayload, pos);
                if (sz < 8 || pos + sz > existingMetaPayload.length) break;
                String t = new String(existingMetaPayload, pos + 4, 4, StandardCharsets.US_ASCII);
                if ("hdlr".equals(t)) {
                    hasHdlr = true;
                    outChildren.write(existingMetaPayload, pos, (int) sz);
                } else if ("ilst".equals(t)) {
                    hasIlst = true;
                    ByteArrayOutputStream ilstPayload = new ByteArrayOutputStream();
                    int ip = pos + 8;
                    int iEnd = pos + (int) sz;
                    while (ip + 8 <= iEnd) {
                        long isz = readU32BE(existingMetaPayload, ip);
                        if (isz < 8 || ip + isz > iEnd) break;
                        String it = new String(existingMetaPayload, ip + 4, 4, StandardCharsets.US_ASCII);
                        if (!"covr".equals(it)) {
                            ilstPayload.write(existingMetaPayload, ip, (int) isz);
                        }
                        ip += (int) isz;
                    }
                    ilstPayload.write(covrAtom);
                    outChildren.write(wrapMp4Box("ilst", ilstPayload.toByteArray()));
                } else {
                    outChildren.write(existingMetaPayload, pos, (int) sz);
                }
                pos += (int) sz;
            }
        }
        ByteArrayOutputStream metaPayload = new ByteArrayOutputStream();
        writeU32BE(metaPayload, 0L); // version + flags
        if (!hasHdlr) {
            metaPayload.write(buildMp4MdirHdlrBox());
        }
        metaPayload.write(outChildren.toByteArray());
        if (!hasIlst) {
            metaPayload.write(wrapMp4Box("ilst", covrAtom));
        }
        return wrapMp4Box("meta", metaPayload.toByteArray());
    }

    private static byte[] buildUpdatedUdtaBox(byte[] existingUdtaPayload, byte[] covrAtom) throws Exception {
        ByteArrayOutputStream udtaPayload = new ByteArrayOutputStream();
        boolean hasMeta = false;
        if (existingUdtaPayload != null) {
            int pos = 0;
            while (pos + 8 <= existingUdtaPayload.length) {
                long sz = readU32BE(existingUdtaPayload, pos);
                if (sz < 8 || pos + sz > existingUdtaPayload.length) break;
                String t = new String(existingUdtaPayload, pos + 4, 4, StandardCharsets.US_ASCII);
                if ("meta".equals(t)) {
                    hasMeta = true;
                    byte[] metaPayload = new byte[(int) sz - 8];
                    System.arraycopy(existingUdtaPayload, pos + 8, metaPayload, 0, metaPayload.length);
                    udtaPayload.write(buildUpdatedMetaBox(metaPayload, covrAtom));
                } else {
                    udtaPayload.write(existingUdtaPayload, pos, (int) sz);
                }
                pos += (int) sz;
            }
        }
        if (!hasMeta) {
            udtaPayload.write(buildUpdatedMetaBox(null, covrAtom));
        }
        return wrapMp4Box("udta", udtaPayload.toByteArray());
    }

    private static void patchMp4ChunkOffsets(byte[] buf, int start, int end, long delta) {
        int pos = start;
        while (pos + 8 <= end) {
            long sz = readU32BE(buf, pos);
            int hdr = 8;
            if (sz == 1 && pos + 16 <= end) {
                sz = readU64BE(buf, pos + 8);
                hdr = 16;
            } else if (sz == 0) {
                sz = end - pos;
            }
            if (sz < hdr || pos + sz > end) break;
            String t = new String(buf, pos + 4, 4, StandardCharsets.US_ASCII);
            int childStart = pos + hdr;
            int childEnd = pos + (int) sz;
            if ("moov".equals(t) || "trak".equals(t) || "mdia".equals(t) || "minf".equals(t) || "stbl".equals(t)) {
                patchMp4ChunkOffsets(buf, childStart, childEnd, delta);
            } else if ("stco".equals(t) && childStart + 8 <= childEnd) {
                long count = readU32BE(buf, childStart + 4);
                int off = childStart + 8;
                for (long i = 0; i < count && off + 4 <= childEnd; i++) {
                    long cur = readU32BE(buf, off);
                    putU32BE(buf, off, cur + delta);
                    off += 4;
                }
            } else if ("co64".equals(t) && childStart + 8 <= childEnd) {
                long count = readU32BE(buf, childStart + 4);
                int off = childStart + 8;
                for (long i = 0; i < count && off + 8 <= childEnd; i++) {
                    long cur = readU64BE(buf, off);
                    putU64BE(buf, off, cur + delta);
                    off += 8;
                }
            }
            pos = childEnd;
        }
    }

    private static boolean embedCoverArtInMp4(File mp4File, File coverJpg, File outFile) {
        try {
            long fileLen = mp4File.length();
            if (fileLen < 32) return false;
            byte[] jpeg = readFileBytes(coverJpg);
            if (jpeg.length < 128) return false;

            long moovPos = -1L;
            long moovSize = -1L;
            int moovHdr = 8;
            long mdatPos = -1L;
            boolean hasMoof = false;

            try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(mp4File, "r")) {
                long pos = 0L;
                byte[] hdrBuf = new byte[16];
                while (pos + 8 <= fileLen) {
                    raf.seek(pos);
                    int got = raf.read(hdrBuf, 0, (int) Math.min(16L, fileLen - pos));
                    if (got < 8) break;
                    long sz = readU32BE(hdrBuf, 0);
                    String t = new String(hdrBuf, 4, 4, StandardCharsets.US_ASCII);
                    int hdr = 8;
                    if (sz == 1) {
                        if (got < 16) return false;
                        sz = readU64BE(hdrBuf, 8);
                        hdr = 16;
                    } else if (sz == 0) {
                        sz = fileLen - pos;
                    }
                    if (sz < hdr || pos + sz > fileLen) return false;
                    if ("moov".equals(t)) {
                        moovPos = pos;
                        moovSize = sz;
                        moovHdr = hdr;
                    } else if ("moof".equals(t)) {
                        hasMoof = true;
                    } else if ("mdat".equals(t) && mdatPos < 0) {
                        mdatPos = pos;
                    }
                    pos += sz;
                }
            }

            if (hasMoof || moovPos < 0 || mdatPos < 0 || moovSize <= moovHdr || moovSize > 24L * 1024L * 1024L) {
                return false;
            }

            byte[] oldMoov = new byte[(int) moovSize];
            try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(mp4File, "r")) {
                raf.seek(moovPos);
                raf.readFully(oldMoov);
            }

            byte[] covrAtom = buildMp4CovrAtom(jpeg);
            ByteArrayOutputStream moovPayload = new ByteArrayOutputStream();
            boolean hasUdta = false;
            int pos = moovHdr;
            while (pos + 8 <= oldMoov.length) {
                long sz = readU32BE(oldMoov, pos);
                int hdr = 8;
                if (sz == 1 && pos + 16 <= oldMoov.length) {
                    sz = readU64BE(oldMoov, pos + 8);
                    hdr = 16;
                } else if (sz == 0) {
                    sz = oldMoov.length - pos;
                }
                if (sz < hdr || pos + sz > oldMoov.length) return false;
                String t = new String(oldMoov, pos + 4, 4, StandardCharsets.US_ASCII);
                if ("udta".equals(t)) {
                    hasUdta = true;
                    byte[] udtaPayload = new byte[(int) sz - hdr];
                    System.arraycopy(oldMoov, pos + hdr, udtaPayload, 0, udtaPayload.length);
                    moovPayload.write(buildUpdatedUdtaBox(udtaPayload, covrAtom));
                } else {
                    moovPayload.write(oldMoov, pos, (int) sz);
                }
                pos += (int) sz;
            }
            if (!hasUdta) {
                moovPayload.write(buildUpdatedUdtaBox(null, covrAtom));
            }

            byte[] newMoov = wrapMp4Box("moov", moovPayload.toByteArray());
            long delta = newMoov.length - moovSize;
            if (moovPos < mdatPos && delta != 0L) {
                patchMp4ChunkOffsets(newMoov, 0, newMoov.length, delta);
            }

            try (FileInputStream in = new FileInputStream(mp4File);
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(outFile), 32768)) {
                byte[] buf = new byte[32768];
                long remaining = moovPos;
                while (remaining > 0) {
                    int r = in.read(buf, 0, (int) Math.min(buf.length, remaining));
                    if (r < 0) return false;
                    out.write(buf, 0, r);
                    remaining -= r;
                }
                out.write(newMoov);
                long skipLeft = moovSize;
                while (skipLeft > 0) {
                    long s = in.skip(skipLeft);
                    if (s <= 0) return false;
                    skipLeft -= s;
                }
                int r;
                while ((r = in.read(buf)) != -1) {
                    out.write(buf, 0, r);
                }
                out.flush();
            }
            return outFile.exists() && outFile.length() == fileLen + delta;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void embedThumbnailCoverIfPossible(
        File workDir,
        File mediaFile,
        String filename,
        String thumbnailUrl,
        String userAgent,
        String title,
        String artist,
        boolean isAudio,
        AtomicBoolean cancelled
    ) {
        if (mediaFile == null || !mediaFile.exists() || mediaFile.length() < 1024) return;
        String lower = filename != null ? filename.toLowerCase(Locale.US) : "";
        boolean isMp3 = lower.endsWith(".mp3") || (isAudio && isMp3Header(mediaFile));
        boolean isMp4Container = lower.endsWith(".mp4") || lower.endsWith(".m4a") || isMp4OrM4aHeader(mediaFile);
        if (!isMp3 && !isMp4Container) return;

        File coverJpg = new File(workDir, "cover_art_embed.jpg");
        File taggedTmp = new File(workDir, "tagged_media.tmp");
        try {
            if (!downloadAndNormalizeCoverJpeg(thumbnailUrl, userAgent, coverJpg, cancelled)) {
                return;
            }
            boolean ok = false;
            if (isMp3) {
                ok = embedCoverArtInMp3(mediaFile, coverJpg, title, artist, taggedTmp);
            } else if (isMp4Container) {
                ok = embedCoverArtInMp4(mediaFile, coverJpg, taggedTmp);
            }
            if (ok && taggedTmp.exists() && taggedTmp.length() > mediaFile.length()) {
                if (mediaFile.delete()) {
                    if (!taggedTmp.renameTo(mediaFile)) {
                        copyFile(taggedTmp, mediaFile);
                    }
                } else {
                    copyFile(taggedTmp, mediaFile);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (coverJpg.exists()) coverJpg.delete();
            if (taggedTmp.exists()) taggedTmp.delete();
        }
    }

    private String expandShortRedirect(String urlStr) {
        if (urlStr == null || urlStr.isEmpty()) return urlStr;
        HttpURLConnection conn = null;
        try {
            conn = openConnectionFollowingRedirects(urlStr, DESKTOP_CHROME_UA, 6500, "GET", false);
            String finalU = conn.getURL() != null ? conn.getURL().toString() : "";
            if (!finalU.isEmpty() && !finalU.contains("/login")) {
                return extractCleanUrl(finalU);
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return urlStr;
    }

    private JSObject resolveMediaInternal(String rawTargetUrl) throws Exception {
        String targetUrl = rawTargetUrl;
        String lower = targetUrl.toLowerCase(Locale.US);
        if (lower.contains("://t.co/") || lower.contains("://instagr.am/") || lower.contains("://fb.me/") || lower.contains("://pin.it/")) {
            targetUrl = expandShortRedirect(targetUrl);
            lower = targetUrl.toLowerCase(Locale.US);
        }

        // 1. TikTok
        if (lower.contains("tiktok.com")) {
            JSObject tik = resolveTikTok(targetUrl);
            if (tik != null) return tik;
        }

        // 2. X / Twitter
        if (lower.contains("twitter.com") || lower.contains("x.com")) {
            JSObject tw = resolveTwitter(targetUrl);
            if (tw != null) return tw;
        }

        // 3. Facebook (handles share/r, share/v, fb.watch, fb.me, Reels, Watch, mbasic, plugins/video.php)
        if (lower.contains("facebook.com") || lower.contains("fb.watch") || lower.contains("fb.com") || lower.contains("fb.me")) {
            JSObject fb = resolveFacebook(targetUrl);
            if (fb != null) return fb;
        }

        // 4. Instagram (/reel/, /p/, /share/, /embed/)
        if (lower.contains("instagram.com") || lower.contains("instagr.am")) {
            JSObject ig = resolveInstagram(targetUrl);
            if (ig != null) return ig;
        }

        // 4b. Threads (threads.net / threads.com) SSR JSON + DASH extractor
        if (lower.contains("threads.net") || lower.contains("threads.com")) {
            JSObject th = resolveThreads(targetUrl);
            if (th != null) return th;
        }

        // 4c. Pinterest (pinterest.* / pin.it) pins, carousels, idea pins & video pins
        if (isPinterestUrl(targetUrl)) {
            JSObject pin = resolvePinterest(targetUrl);
            if (pin != null) return pin;
        }

        // 4d. Reddit (reddit.com / redd.it) via embed.reddit.com + v.redd.it DASHPlaylist.mpd
        if (lower.contains("reddit.com") || lower.contains("redd.it")) {
            JSObject rd = resolveReddit(targetUrl);
            if (rd != null) return rd;
        }

        // 4e. Vimeo (vimeo.com) via player.vimeo.com/video/<id>/config
        if (lower.contains("vimeo.com")) {
            JSObject vm = resolveVimeo(targetUrl);
            if (vm != null) return vm;
        }

        // 5. YouTube Community Posts & Videos
        if (isYouTubePostUrl(targetUrl)) {
            JSObject ytPost = resolveYouTubePost(targetUrl);
            if (ytPost != null) return ytPost;
        }

        String ytId = extractYouTubeId(targetUrl);
        if (ytId != null) {
            JSObject yt = resolveYouTubeInnerTube(ytId, targetUrl);
            if (yt != null) return yt;
            JSObject piped = resolveYouTubePiped(ytId, targetUrl);
            if (piped != null) return piped;
            JSObject cobalt = resolveYouTubeCobalt(ytId, targetUrl);
            if (cobalt != null) return cobalt;
        }

        // 6. Direct media links (.mp4, .mp3, .jpg, .png, .webp, .gif, etc.)
        if (lower.matches(".*\\.(jpg|jpeg|png|webp|gif)(\\?.*|$)")) {
            return buildDirectImageResult(targetUrl, "صورة مباشرة", "Direct Image");
        }
        if (lower.matches(".*\\.(mp4|m4v|mov|webm|mp3|m4a|aac|wav|ogg)(\\?.*|$)")) {
            return buildDirectResult(targetUrl, "رابط مباشر", "Direct Media", isAudioUrl(lower));
        }

        // 7. Generic HTML social extraction fallback
        JSObject htmlRes = resolveSocialPageHtml(targetUrl);
        if (htmlRes != null) return htmlRes;

        // 8. Content-Type probe fallback
        HttpURLConnection headConn = null;
        try {
            headConn = openConnectionFollowingRedirects(targetUrl, DESKTOP_CHROME_UA, 6000, "HEAD");
            String ct = headConn.getContentType();
            if (ct != null && ct.toLowerCase(Locale.US).startsWith("image/")) {
                return buildDirectImageResult(headConn.getURL().toString(), "صورة مباشرة", "Direct Image");
            }
            if (ct != null && (ct.startsWith("video/") || ct.startsWith("audio/"))) {
                return buildDirectResult(headConn.getURL().toString(), "رابط مباشر", "Direct Media", ct.startsWith("audio/"));
            }
        } catch (Exception ignored) {
        } finally {
            if (headConn != null) headConn.disconnect();
        }

        return null;
    }

    private static boolean isYouTubePostUrl(String urlStr) {
        if (urlStr == null || urlStr.isEmpty()) return false;
        String lower = urlStr.toLowerCase(Locale.US);
        if (!lower.contains("youtube.com") && !lower.contains("youtu.be")) return false;
        return lower.contains("/post/") || lower.contains("/community") || lower.contains("/posts") || lower.contains("lb=");
    }

    private String fetchYouTubeVisitorData(String videoId) {
        long now = System.currentTimeMillis();
        if (cachedYtVisitorData != null && !cachedYtVisitorData.isEmpty() && (now - cachedYtVisitorAtMs) < 30 * 60 * 1000L) {
            return cachedYtVisitorData;
        }
        HttpURLConnection conn = null;
        try {
            conn = openConnectionFollowingRedirects("https://www.youtube.com/embed/" + videoId, MOBILE_CHROME_UA, 4000, "GET", false);
            if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                String html = readStreamAsString(conn.getInputStream());
                String vd = firstMatch(html, "\"visitorData\"\\s*:\\s*\"([^\"]+)\"");
                if (vd != null && !vd.isEmpty()) {
                    cachedYtVisitorData = vd;
                    cachedYtVisitorAtMs = System.currentTimeMillis();
                    return vd;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return "";
    }

    private static List<String> ensureYouTubeCipherOps(String videoId) {
        long now = System.currentTimeMillis();
        if (!cachedYtCipherOps.isEmpty() && (now - cachedYtCipherAtMs) < 6L * 60L * 60L * 1000L) {
            return cachedYtCipherOps;
        }
        synchronized (TanzeelatiMediaPlugin.class) {
            now = System.currentTimeMillis();
            if (!cachedYtCipherOps.isEmpty() && (now - cachedYtCipherAtMs) < 6L * 60L * 60L * 1000L) {
                return cachedYtCipherOps;
            }
            HttpURLConnection wConn = null;
            HttpURLConnection pConn = null;
            try {
                String playerUrl = cachedYtPlayerUrl;
                if (playerUrl == null || playerUrl.isEmpty() || (now - cachedYtCipherAtMs) >= 6L * 60L * 60L * 1000L) {
                    wConn = openConnectionFollowingRedirects("https://www.youtube.com/watch?v=" + videoId + "&hl=en", DESKTOP_CHROME_UA, 5500, "GET", false);
                    if (wConn.getResponseCode() >= 200 && wConn.getResponseCode() < 300) {
                        String watchHtml = readStreamAsString(wConn.getInputStream());
                        String jsPath = firstMatch(watchHtml, "\"jsUrl\"\\s*:\\s*\"([^\"]+)\"", "(/s/player/[^\"']+base\\.js)");
                        if (jsPath != null && !jsPath.isEmpty()) {
                            jsPath = unescapeHtmlAndJson(jsPath);
                            playerUrl = jsPath.startsWith("http") ? jsPath : ("https://www.youtube.com" + jsPath);
                            cachedYtPlayerUrl = playerUrl;
                        }
                    }
                }
                if (playerUrl == null || playerUrl.isEmpty()) return Collections.emptyList();
                pConn = openConnectionFollowingRedirects(playerUrl, DESKTOP_CHROME_UA, 7000, "GET", false);
                if (pConn.getResponseCode() < 200 || pConn.getResponseCode() >= 300) return Collections.emptyList();
                String js = readStreamAsString(pConn.getInputStream());
                String fnBody = firstMatch(
                    js,
                    "=function\\(a\\)\\{a=a\\.split\\(\"\"\\);([\\s\\S]{10,500}?);return a\\.join\\(\"\"\\)\\}",
                    "function\\s+[A-Za-z0-9_$]+\\(a\\)\\{a=a\\.split\\(\"\"\\);([\\s\\S]{10,500}?);return a\\.join\\(\"\"\\)\\}"
                );
                if (fnBody == null || fnBody.isEmpty()) return Collections.emptyList();

                Matcher om = Pattern.compile("([A-Za-z0-9_$]+)\\.([A-Za-z0-9_$]+)\\(a,(\\d+)\\)").matcher(fnBody);
                String helperObjName = null;
                while (om.find()) {
                    helperObjName = om.group(1);
                    if (helperObjName != null && !helperObjName.isEmpty()) break;
                }
                if (helperObjName == null) return Collections.emptyList();

                String objBody = firstMatch(
                    js,
                    "(?:var|let|const)\\s+" + Pattern.quote(helperObjName) + "=\\{([\\s\\S]{10,600}?)\\};"
                );
                Map<String, String> methodTypes = new HashMap<>();
                if (objBody != null) {
                    Matcher pm = Pattern.compile("([A-Za-z0-9_$]+):function\\([^)]*\\)\\{([^}]+)\\}").matcher(objBody);
                    while (pm.find()) {
                        String mName = pm.group(1);
                        String mCode = pm.group(2);
                        if (mCode.contains("reverse")) methodTypes.put(mName, "r");
                        else if (mCode.contains("splice")) methodTypes.put(mName, "s");
                        else if (mCode.contains("var c=a[0]") || mCode.contains("a[0]=a[b%a.length]") || mCode.contains("a.length")) {
                            methodTypes.put(mName, "w");
                        }
                    }
                }

                List<String> ops = new ArrayList<>();
                Matcher callM = Pattern.compile(Pattern.quote(helperObjName) + "\\.([A-Za-z0-9_$]+)\\(a,(\\d+)\\)").matcher(fnBody);
                while (callM.find()) {
                    String mName = callM.group(1);
                    int arg = Integer.parseInt(callM.group(2));
                    String kind = methodTypes.get(mName);
                    if ("r".equals(kind)) ops.add("r");
                    else if ("s".equals(kind)) ops.add("s" + arg);
                    else if ("w".equals(kind)) ops.add("w" + arg);
                }
                if (!ops.isEmpty()) {
                    cachedYtCipherOps = Collections.unmodifiableList(new ArrayList<>(ops));
                    cachedYtCipherAtMs = System.currentTimeMillis();
                }
                return cachedYtCipherOps;
            } catch (Exception ignored) {
                return Collections.emptyList();
            } finally {
                if (wConn != null) wConn.disconnect();
                if (pConn != null) pConn.disconnect();
            }
        }
    }

    private static String applyCipherOps(String sig, List<String> ops) {
        if (sig == null || sig.isEmpty() || ops == null || ops.isEmpty()) return sig;
        List<Character> chars = new ArrayList<>(sig.length());
        for (int i = 0; i < sig.length(); i++) chars.add(sig.charAt(i));
        for (String op : ops) {
            if ("r".equals(op)) {
                Collections.reverse(chars);
            } else if (op.startsWith("s")) {
                int n = Math.max(0, Math.min(chars.size(), Integer.parseInt(op.substring(1))));
                chars = new ArrayList<>(chars.subList(n, chars.size()));
            } else if (op.startsWith("w")) {
                int k = Integer.parseInt(op.substring(1));
                if (!chars.isEmpty()) {
                    int idx = k % chars.size();
                    char c0 = chars.get(0);
                    chars.set(0, chars.get(idx));
                    chars.set(idx, c0);
                }
            }
        }
        StringBuilder sb = new StringBuilder(chars.size());
        for (char c : chars) sb.append(c);
        return sb.toString();
    }

    private static String extractFormatStreamUrl(JSONObject f, String videoId) {
        if (f == null) return "";
        String direct = f.optString("url", "");
        if (!direct.isEmpty()) return direct;
        String cipherStr = f.optString("signatureCipher", f.optString("cipher", ""));
        if (cipherStr.isEmpty()) return "";
        try {
            String sVal = null;
            String spVal = "sig";
            String urlVal = null;
            for (String part : cipherStr.split("&")) {
                int eq = part.indexOf('=');
                if (eq <= 0) continue;
                String k = URLDecoder.decode(part.substring(0, eq), "UTF-8");
                String v = URLDecoder.decode(part.substring(eq + 1), "UTF-8");
                if ("s".equals(k)) sVal = v;
                else if ("sp".equals(k)) spVal = v;
                else if ("url".equals(k)) urlVal = v;
            }
            if (urlVal == null || urlVal.isEmpty() || sVal == null || sVal.isEmpty()) return "";
            List<String> ops = ensureYouTubeCipherOps(videoId);
            if (ops.isEmpty()) return "";
            String sig = applyCipherOps(sVal, ops);
            return urlVal + (urlVal.contains("?") ? "&" : "?") + URLEncoder.encode(spVal, "UTF-8") + "=" + URLEncoder.encode(sig, "UTF-8");
        } catch (Exception ignored) {
            return "";
        }
    }

    private static class InnerTubeAttempt {
        final int idx;
        final JSObject primary;
        final JSObject softFallback;
        final String hlsUrl;
        final String hlsTitle;
        final String hlsAuthor;
        final String hlsThumb;
        final int hlsDur;

        InnerTubeAttempt(int idx, JSObject primary, JSObject softFallback, String hlsUrl, String hlsTitle, String hlsAuthor, String hlsThumb, int hlsDur) {
            this.idx = idx;
            this.primary = primary;
            this.softFallback = softFallback;
            this.hlsUrl = hlsUrl;
            this.hlsTitle = hlsTitle;
            this.hlsAuthor = hlsAuthor;
            this.hlsThumb = hlsThumb;
            this.hlsDur = hlsDur;
        }
    }

    private JSObject resolveYouTubeInnerTube(String videoId, String originalUrl) {
        final String vrUa171 = "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
        final String vrUa165 = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
        final String visionOsUa = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15";
        final String visitorData = fetchYouTubeVisitorData(videoId);
        final String[][] clients = new String[][] {
            { "ANDROID_VR", "1.71.26", vrUa171, "32", "Android", "12L" },
            { "ANDROID_VR", "1.65.10", vrUa165, "32", "Android", "12L" },
            { "ANDROID_VR", "1.60.19", ANDROID_VR_UA, "32", "Android", "12L" },
            { "ANDROID", "20.10.38", ANDROID_YT_UA, "34", "Android", "14" },
            { "IOS", "20.10.4", IOS_YT_UA, "", "iOS", "18.3.2.22D82" },
            { "VISIONOS", "0.1", visionOsUa, "", "visionOS", "1.3.21O771" },
            { "TVHTML5", "7.20250101.18.00", "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version", "", "Linux", "" },
            { "ANDROID_MUSIC", "7.29.52", ANDROID_MUSIC_UA, "34", "Android", "14" }
        };

        ExecutorService pool = Executors.newFixedThreadPool(clients.length);
        CompletionService<InnerTubeAttempt> ecs = new ExecutorCompletionService<>(pool);
        for (int ci = 0; ci < clients.length; ci++) {
            final int clientIdx = ci;
            final String[] clientCfg = clients[ci];
            ecs.submit(() -> querySingleInnerTubeClient(clientIdx, clientCfg, videoId, originalUrl, visitorData));
        }

        List<InnerTubeAttempt> primaryAttempts = new ArrayList<>();
        JSObject softFallback = null;
        String fallbackHlsAudioUrl = "";
        String fallbackHlsTitle = "YouTube Video";
        String fallbackHlsAuthor = "YouTube";
        String fallbackHlsThumb = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        int fallbackHlsDur = 0;

        try {
            for (int done = 0; done < clients.length; done++) {
                try {
                    Future<InnerTubeAttempt> f = ecs.take();
                    InnerTubeAttempt att = f.get();
                    if (att == null) continue;
                    if (!att.hlsUrl.isEmpty() && fallbackHlsAudioUrl.isEmpty()) {
                        fallbackHlsAudioUrl = att.hlsUrl;
                        fallbackHlsTitle = att.hlsTitle;
                        fallbackHlsAuthor = att.hlsAuthor;
                        fallbackHlsThumb = att.hlsThumb;
                        fallbackHlsDur = att.hlsDur;
                    }
                    if (att.softFallback != null && softFallback == null) {
                        softFallback = att.softFallback;
                    }
                    if (att.primary != null) {
                        primaryAttempts.add(att);
                        JSONArray pvo = att.primary.optJSONArray("videoOptions");
                        if (pvo != null && pvo.length() >= 5) {
                            int maxH = 0;
                            for (int k = 0; k < pvo.length(); k++) {
                                JSONObject vo = pvo.optJSONObject(k);
                                if (vo != null) maxH = Math.max(maxH, vo.optInt("height", 0));
                            }
                            if (maxH >= 720) {
                                // Fast path: a single client already gave >= 4 distinct real heights including >= 720p
                                return att.primary;
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }
        } finally {
            pool.shutdownNow();
        }

        if (!primaryAttempts.isEmpty()) {
            // Rank clients with the most verified video heights first; use client index as tie-breaker
            Collections.sort(primaryAttempts, (a, b) -> {
                int ca = countRealVideoHeights(a.primary);
                int cb = countRealVideoHeights(b.primary);
                int cmp = Integer.compare(cb, ca);
                if (cmp != 0) return cmp;
                return Integer.compare(a.idx, b.idx);
            });

            JSObject base = primaryAttempts.get(0).primary;
            Map<Integer, JSONObject> mergedByHeight = new LinkedHashMap<>();
            Map<Integer, Boolean> isAdaptiveByHeight = new HashMap<>();

            for (InnerTubeAttempt att : primaryAttempts) {
                JSONArray arr = att.primary.optJSONArray("videoOptions");
                if (arr == null) continue;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject vo = arr.optJSONObject(i);
                    if (vo == null) continue;
                    String key = vo.optString("key", "");
                    if ("best".equalsIgnoreCase(key)) continue;
                    int h = vo.optInt("height", 0);
                    if (h <= 0) continue;
                    boolean hasAudioTrack = vo.has("audioUrl") && !vo.optString("audioUrl", "").isEmpty();
                    if (!mergedByHeight.containsKey(h)) {
                        mergedByHeight.put(h, vo);
                        isAdaptiveByHeight.put(h, hasAudioTrack);
                    } else if (hasAudioTrack && Boolean.FALSE.equals(isAdaptiveByHeight.get(h))) {
                        // Prefer adaptive video+audio over progressive only when same height didn't already have adaptive
                        mergedByHeight.put(h, vo);
                        isAdaptiveByHeight.put(h, true);
                    }
                }
            }

            if (!mergedByHeight.isEmpty()) {
                List<JSONObject> sortedOpts = new ArrayList<>(mergedByHeight.values());
                Collections.sort(sortedOpts, (a, b) -> Integer.compare(b.optInt("height", 0), a.optInt("height", 0)));
                JSONObject top = sortedOpts.get(0);
                JSArray mergedFinal = new JSArray();
                try {
                    JSObject bestOpt = new JSObject();
                    bestOpt.put("key", "best");
                    bestOpt.put("labelAr", "أفضل جودة متاحة (" + top.optInt("height", 360) + "p)");
                    bestOpt.put("labelEn", "Best Available (" + top.optInt("height", 360) + "p)");
                    bestOpt.put("descAr", top.optString("descAr", "MP4 · أعلى دقة صوت وصورة"));
                    bestOpt.put("descEn", top.optString("descEn", "MP4 · Highest Audio & Video"));
                    bestOpt.put("sizeText", top.optString("sizeText", "—"));
                    if (top.has("sizeBytes")) bestOpt.put("sizeBytes", top.optLong("sizeBytes"));
                    bestOpt.put("height", top.optInt("height", 360));
                    bestOpt.put("directUrl", top.optString("directUrl", ""));
                    if (top.has("audioUrl") && !top.optString("audioUrl", "").isEmpty()) {
                        bestOpt.put("audioUrl", top.optString("audioUrl"));
                    }
                    if (top.has("userAgent")) bestOpt.put("userAgent", top.optString("userAgent"));
                    if (top.has("audioUserAgent")) bestOpt.put("audioUserAgent", top.optString("audioUserAgent"));
                    mergedFinal.put(bestOpt);
                    for (JSONObject vo : sortedOpts) {
                        mergedFinal.put(vo);
                    }
                    base.put("videoOptions", mergedFinal);
                    if (base.optString("fallbackStreamUrl", "").isEmpty()) {
                        base.put("fallbackStreamUrl", top.optString("directUrl", ""));
                    }
                    if (base.optString("previewUrl", "").isEmpty()) {
                        base.put("previewUrl", top.optString("directUrl", ""));
                    }
                } catch (Exception ignored) {}
            }
            return base;
        }

        if (softFallback != null) {
            JSONArray sfVid = softFallback.optJSONArray("videoOptions");
            if (sfVid != null && sfVid.length() > 0) {
                if (!fallbackHlsAudioUrl.isEmpty()) {
                    try {
                        softFallback.put("audioOptions", buildAudioOptions(fallbackHlsDur, fallbackHlsAudioUrl, "", IOS_YT_UA, 0L, 0L, ""));
                        softFallback.put("fallbackAudioUrl", fallbackHlsAudioUrl);
                    } catch (Exception ignored) {}
                }
                return softFallback;
            }
        }

        if (!fallbackHlsAudioUrl.isEmpty()) {
            try {
                JSObject hlsOut = new JSObject();
                hlsOut.put("url", originalUrl);
                hlsOut.put("title", fallbackHlsTitle);
                hlsOut.put("author", fallbackHlsAuthor);
                hlsOut.put("duration", formatDuration(fallbackHlsDur));
                hlsOut.put("durationSec", fallbackHlsDur);
                hlsOut.put("thumbnail", fallbackHlsThumb);
                hlsOut.put("platformAr", "يوتيوب");
                hlsOut.put("platformEn", "YouTube");
                hlsOut.put("engine", "innertube-hls");
                hlsOut.put("videoOptions", new JSArray());
                hlsOut.put("audioOptions", buildAudioOptions(fallbackHlsDur, fallbackHlsAudioUrl, "", IOS_YT_UA, 0L, 0L, ""));
                hlsOut.put("fallbackStreamUrl", fallbackHlsAudioUrl);
                hlsOut.put("fallbackAudioUrl", fallbackHlsAudioUrl);
                hlsOut.put("embedUrl", "https://www.youtube-nocookie.com/embed/" + videoId + "?rel=0&playsinline=1");
                return hlsOut;
            } catch (Exception ignored) {}
        }
        return softFallback;
    }

    private static boolean hasArabicText(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= '\u0600' && c <= '\u06FF') || (c >= '\u0750' && c <= '\u077F') || (c >= '\u08A0' && c <= '\u08FF')) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeXtagsLower(String s) {
        if (s == null || s.isEmpty()) return "";
        String out = s.toLowerCase(Locale.US);
        out = out.replace("%25", "%")
            .replace("%3d", "=")
            .replace("%3a", ":")
            .replace("%26", "&")
            .replace("%2b", "+")
            .replace("%2d", "-");
        return out;
    }

    private static long scoreYouTubeAudioTrack(JSONObject f, String streamUrl, boolean preferArabic) {
        if (f == null) return 0L;
        int br = f.optInt("bitrate", 0);
        long safeBr = Math.max(0L, Math.min((long) br, 999_999L));

        boolean hasTrackMeta = false;
        boolean isOriginal = false;
        boolean isDefault = false;
        boolean isAutoDubbed = false;
        boolean isDubbed = false;
        boolean isDescriptive = false;
        String lang = "";
        String disp = "";

        JSONObject track = f.optJSONObject("audioTrack");
        if (track != null) {
            hasTrackMeta = true;
            disp = track.optString("displayName", "").toLowerCase(Locale.US);
            String tid = track.optString("id", "").toLowerCase(Locale.US);
            if (track.optBoolean("audioIsDefault", false)) isDefault = true;
            if (track.optBoolean("isAutoDubbed", false)) isAutoDubbed = true;
            if (!tid.isEmpty()) {
                int dot = tid.indexOf('.');
                lang = dot > 0 ? tid.substring(0, dot) : tid;
            }
        }

        String pType = f.optString("audioTrackType", "").toUpperCase(Locale.US);
        if (!pType.isEmpty()) {
            hasTrackMeta = true;
            if (pType.contains("ORIGINAL")) isOriginal = true;
            else if (pType.contains("AUTO_DUB")) isAutoDubbed = true;
            else if (pType.contains("DUB")) isDubbed = true;
            else if (pType.contains("DESCRIPT")) isDescriptive = true;
        }

        String pName = f.optString("audioTrackName", "").toLowerCase(Locale.US);
        if (!pName.isEmpty()) {
            hasTrackMeta = true;
            if (disp.isEmpty()) disp = pName;
            else disp = disp + " " + pName;
        }

        String pLocale = f.optString("audioTrackLocale", "").toLowerCase(Locale.US);
        if (!pLocale.isEmpty()) {
            hasTrackMeta = true;
            if (lang.isEmpty()) lang = pLocale;
        }

        String pId = f.optString("audioTrackId", "").toLowerCase(Locale.US);
        if (!pId.isEmpty()) {
            hasTrackMeta = true;
            if (lang.isEmpty()) {
                int dot = pId.indexOf('.');
                lang = dot > 0 ? pId.substring(0, dot) : pId;
            }
        }

        String xtagsRaw = f.optString("xtags", "");
        String tags = normalizeXtagsLower(xtagsRaw + " " + (streamUrl != null ? streamUrl : ""));
        if (tags.contains("acont=original")) {
            hasTrackMeta = true;
            isOriginal = true;
        } else if (tags.contains("acont=dubbed-auto") || tags.contains("acont=auto-dubbed")) {
            hasTrackMeta = true;
            isAutoDubbed = true;
        } else if (tags.contains("acont=dubbed")) {
            hasTrackMeta = true;
            isDubbed = true;
        } else if (tags.contains("acont=descriptive")) {
            hasTrackMeta = true;
            isDescriptive = true;
        }
        if (lang.isEmpty()) {
            Matcher lm = Pattern.compile("(?:^|[:&?;\\s])lang=([a-z]{2,3}(?:-[a-z0-9]{2,4})?)").matcher(tags);
            if (lm.find()) lang = lm.group(1);
        }

        if (!disp.isEmpty()) {
            if (disp.contains("original") || disp.contains("الأصل") || disp.contains("أصلي") || disp.contains("اصلي")) {
                isOriginal = true;
            }
            if (disp.contains("auto-dubbed") || disp.contains("auto dubbed") || disp.contains("autodubbed") || disp.contains("مدبلج تلقائ")) {
                isAutoDubbed = true;
            } else if (disp.contains("dubbed") || disp.contains("مدبلج")) {
                isDubbed = true;
            }
            if (disp.contains("descriptive") || disp.contains("audio description") || disp.contains("وصف")) {
                isDescriptive = true;
            }
        }

        long tierScore;
        if (isOriginal && !isAutoDubbed && !isDubbed && !isDescriptive) {
            tierScore = 50_000_000L;
        } else if (!hasTrackMeta) {
            tierScore = 40_000_000L;
        } else if (isDefault && !isAutoDubbed && !isDubbed && !isDescriptive) {
            tierScore = 30_000_000L;
        } else if (!isAutoDubbed && !isDubbed && !isDescriptive) {
            tierScore = 20_000_000L;
        } else if (isDescriptive) {
            tierScore = 10_000_000L;
        } else if (isDubbed && !isAutoDubbed) {
            tierScore = 5_000_000L;
        } else {
            tierScore = 0L;
        }

        long langBonus = 0L;
        if (preferArabic && (lang.startsWith("ar") || disp.contains("arabic") || disp.contains("عربي") || disp.contains("العربية"))) {
            langBonus = 1_000_000L;
        }

        return tierScore + langBonus + safeBr;
    }

    private InnerTubeAttempt querySingleInnerTubeClient(
        int clientIdx,
        String[] clientCfg,
        String videoId,
        String originalUrl,
        String visitorData
    ) {
        HttpURLConnection conn = null;
        try {
            URL u = new URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false");
            conn = (HttpURLConnection) u.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(9000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("User-Agent", clientCfg[2]);
            if (!visitorData.isEmpty()) {
                conn.setRequestProperty("X-Goog-Visitor-Id", visitorData);
            }

            JSONObject clientObj = new JSONObject();
            clientObj.put("clientName", clientCfg[0]);
            clientObj.put("clientVersion", clientCfg[1]);
            if ("ANDROID_VR".equals(clientCfg[0])) {
                clientObj.put("deviceMake", "Oculus");
                clientObj.put("deviceModel", "Quest 3");
            }
            if (!clientCfg[3].isEmpty()) {
                clientObj.put("androidSdkVersion", Integer.parseInt(clientCfg[3]));
            } else if ("iOS".equals(clientCfg[4])) {
                clientObj.put("deviceMake", "Apple");
                clientObj.put("deviceModel", "iPhone16,2");
            } else if ("VISIONOS".equals(clientCfg[0])) {
                clientObj.put("deviceMake", "Apple");
                clientObj.put("deviceModel", "RealityDevice14,1");
            }
            clientObj.put("osName", clientCfg[4]);
            clientObj.put("osVersion", clientCfg[5]);
            clientObj.put("hl", "en");
            clientObj.put("gl", "US");
            if (!visitorData.isEmpty()) {
                clientObj.put("visitorData", visitorData);
            }

            JSONObject contextObj = new JSONObject();
            contextObj.put("client", clientObj);

            JSONObject body = new JSONObject();
            body.put("videoId", videoId);
            body.put("contentCheckOk", true);
            body.put("racyCheckOk", true);
            body.put("context", contextObj);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }

            if (conn.getResponseCode() != 200) return null;
            String jsonStr = readStreamAsString(conn.getInputStream());
            JSONObject data = new JSONObject(jsonStr);

            JSONObject playability = data.optJSONObject("playabilityStatus");
            if (playability == null || !"OK".equals(playability.optString("status"))) return null;

            JSONObject details = data.optJSONObject("videoDetails");
            JSONObject streaming = data.optJSONObject("streamingData");
            if (streaming == null) return null;

            String title = details != null ? details.optString("title", "YouTube Video") : "YouTube Video";
            String author = details != null ? details.optString("author", "YouTube") : "YouTube";
            int durSec = details != null ? details.optInt("lengthSeconds", 120) : 120;
            String thumb = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
            if (details != null && details.has("thumbnail")) {
                JSONArray thumbs = details.getJSONObject("thumbnail").optJSONArray("thumbnails");
                if (thumbs != null && thumbs.length() > 0) {
                    thumb = thumbs.getJSONObject(thumbs.length() - 1).optString("url", thumb);
                }
            }

            String usedUA = clientCfg[2];
            String hlsManifestUrl = streaming.optString("hlsManifestUrl", "");

            boolean preferArabic = hasArabicText(title);
            String progUrl = "";
            long progSize = 0;
            int progHeight = 360;
            long bestProgScore = Long.MIN_VALUE;
            JSONArray progArr = streaming.optJSONArray("formats");
            if (progArr != null) {
                for (int i = progArr.length() - 1; i >= 0; i--) {
                    JSONObject f = progArr.getJSONObject(i);
                    String uStr = extractFormatStreamUrl(f, videoId);
                    String mime = f.optString("mimeType", "");
                    if (!uStr.isEmpty() && mime.contains("video/mp4")) {
                        long pScore = scoreYouTubeAudioTrack(f, uStr, preferArabic);
                        if (pScore > bestProgScore) {
                            bestProgScore = pScore;
                            progUrl = uStr;
                            progHeight = extractYouTubeFormatHeight(f, 360);
                            progSize = parseLongSafe(f.optString("contentLength", "0"));
                        }
                    }
                }
            }

            String bestMp4AudioUrl = "";
            long bestMp4AudioSize = 0;
            long bestMp4AudioScore = Long.MIN_VALUE;
            String fallbackWebmAudioUrl = "";
            long fallbackWebmAudioSize = 0;
            long fallbackWebmScore = Long.MIN_VALUE;
            JSONArray adapArr = streaming.optJSONArray("adaptiveFormats");
            if (adapArr != null) {
                for (int i = 0; i < adapArr.length(); i++) {
                    JSONObject f = adapArr.getJSONObject(i);
                    String uStr = extractFormatStreamUrl(f, videoId);
                    String mime = f.optString("mimeType", "");
                    if (uStr.isEmpty()) continue;
                    if (mime.startsWith("audio/mp4")) {
                        long aScore = scoreYouTubeAudioTrack(f, uStr, preferArabic);
                        if (aScore > bestMp4AudioScore) {
                            bestMp4AudioScore = aScore;
                            bestMp4AudioUrl = uStr;
                            bestMp4AudioSize = parseLongSafe(f.optString("contentLength", "0"));
                        }
                    } else if (mime.startsWith("audio/")) {
                        long aScore = scoreYouTubeAudioTrack(f, uStr, preferArabic);
                        if (aScore > fallbackWebmScore) {
                            fallbackWebmScore = aScore;
                            fallbackWebmAudioUrl = uStr;
                            fallbackWebmAudioSize = parseLongSafe(f.optString("contentLength", "0"));
                        }
                    }
                }
            }

            String rawMp4AudioBackup = bestMp4AudioUrl;
            String rawWebmAudioBackup = fallbackWebmAudioUrl;
            String rawProgBackup = progUrl;

            StreamHealthResult mp4AudioHealth = !bestMp4AudioUrl.isEmpty()
                ? probeYouTubeStreamHealthyPast1Mb(bestMp4AudioUrl, usedUA, bestMp4AudioSize, durSec)
                : null;
            if (mp4AudioHealth == null) {
                bestMp4AudioUrl = "";
                bestMp4AudioSize = 0L;
            } else if (mp4AudioHealth.totalBytes > bestMp4AudioSize) {
                bestMp4AudioSize = mp4AudioHealth.totalBytes;
            }

            StreamHealthResult webmAudioHealth = !fallbackWebmAudioUrl.isEmpty()
                ? probeYouTubeStreamHealthyPast1Mb(fallbackWebmAudioUrl, usedUA, fallbackWebmAudioSize, durSec)
                : null;
            if (webmAudioHealth == null) {
                fallbackWebmAudioUrl = "";
                fallbackWebmAudioSize = 0L;
            } else if (webmAudioHealth.totalBytes > fallbackWebmAudioSize) {
                fallbackWebmAudioSize = webmAudioHealth.totalBytes;
            }

            String progWorkingUa = usedUA;
            if (bestMp4AudioUrl.isEmpty() && fallbackWebmAudioUrl.isEmpty() && !progUrl.isEmpty()) {
                StreamHealthResult progHealth = probeYouTubeStreamHealthyPast1Mb(progUrl, usedUA, progSize, durSec);
                if (progHealth == null) {
                    return new InnerTubeAttempt(clientIdx, null, null, hlsManifestUrl, title, author, thumb, durSec);
                }
                progWorkingUa = progHealth.workingUa != null && !progHealth.workingUa.isEmpty() ? progHealth.workingUa : usedUA;
            }
            if (bestMp4AudioUrl.isEmpty() && fallbackWebmAudioUrl.isEmpty() && progUrl.isEmpty()) {
                if (!rawMp4AudioBackup.isEmpty() || !rawWebmAudioBackup.isEmpty() || !hlsManifestUrl.isEmpty()) {
                    String effSoft = !hlsManifestUrl.isEmpty() ? hlsManifestUrl : (!rawMp4AudioBackup.isEmpty() ? rawMp4AudioBackup : rawWebmAudioBackup);
                    JSObject sf = new JSObject();
                    sf.put("url", originalUrl);
                    sf.put("title", title);
                    sf.put("author", author);
                    sf.put("duration", formatDuration(durSec));
                    sf.put("durationSec", durSec);
                    sf.put("thumbnail", thumb);
                    sf.put("platformAr", "يوتيوب");
                    sf.put("platformEn", "YouTube");
                    sf.put("engine", "innertube");
                    sf.put("videoOptions", new JSArray());
                    sf.put("audioOptions", buildAudioOptions(durSec, effSoft, rawWebmAudioBackup, usedUA, 0L, 0L, hlsManifestUrl));
                    sf.put("fallbackStreamUrl", effSoft);
                    sf.put("fallbackAudioUrl", !hlsManifestUrl.isEmpty() ? hlsManifestUrl : effSoft);
                    sf.put("embedUrl", "https://www.youtube-nocookie.com/embed/" + videoId + "?rel=0&playsinline=1");
                    return new InnerTubeAttempt(clientIdx, null, sf, hlsManifestUrl, title, author, thumb, durSec);
                }
                return new InnerTubeAttempt(clientIdx, null, null, hlsManifestUrl, title, author, thumb, durSec);
            }

            String bestAudioUrl = !bestMp4AudioUrl.isEmpty() ? bestMp4AudioUrl : fallbackWebmAudioUrl;
            long bestAudioSize = !bestMp4AudioUrl.isEmpty() ? bestMp4AudioSize : fallbackWebmAudioSize;

            List<JSONObject> h264Adaptive = new ArrayList<>();
            Map<Integer, String> h264UrlMap = new HashMap<>();
            if (adapArr != null) {
                for (int i = 0; i < adapArr.length(); i++) {
                    JSONObject f = adapArr.getJSONObject(i);
                    String uStr = extractFormatStreamUrl(f, videoId);
                    String mime = f.optString("mimeType", "");
                    if (!uStr.isEmpty() && mime.startsWith("video/mp4") && (mime.contains("avc1") || mime.contains("mp4v"))) {
                        h264Adaptive.add(f);
                        h264UrlMap.put(i, uStr);
                    }
                }
            }
            Collections.sort(h264Adaptive, (a, b) -> {
                int ta = extractYouTubeFormatHeight(a, 0);
                int tb = extractYouTubeFormatHeight(b, 0);
                int cmpH = Integer.compare(tb, ta);
                if (cmpH != 0) return cmpH;
                int afps = a.optInt("fps", 0);
                int bfps = b.optInt("fps", 0);
                int cmpFps = Integer.compare(bfps, afps);
                if (cmpFps != 0) return cmpFps;
                return Long.compare(b.optLong("bitrate", 0L), a.optLong("bitrate", 0L));
            });

            List<JSObject> verifiedVideoOpts = new ArrayList<>();
            Set<Integer> seenH = new HashSet<>();

            if (!bestMp4AudioUrl.isEmpty()) {
                if (bestMp4AudioSize <= 0) {
                    bestMp4AudioSize = probeContentLength(bestMp4AudioUrl, usedUA);
                    bestAudioSize = bestMp4AudioSize;
                }
                Map<Integer, List<JSONObject>> candidatesByHeight = new LinkedHashMap<>();
                for (JSONObject f : h264Adaptive) {
                    int h = extractYouTubeFormatHeight(f, 0);
                    if (h != 2160 && h != 1440 && h != 1080 && h != 720 && h != 480 && h != 360 && h != 240 && h != 144) continue;
                    String candUrl = extractFormatStreamUrl(f, videoId);
                    if (candUrl.isEmpty()) continue;
                    List<JSONObject> list = candidatesByHeight.get(h);
                    if (list == null) {
                        list = new ArrayList<>();
                        candidatesByHeight.put(h, list);
                    }
                    if (list.size() < 3) {
                        list.add(f);
                    }
                }

                if (!candidatesByHeight.isEmpty()) {
                    final long audioBytesFinal = bestMp4AudioSize;
                    final String baseUaFinal = usedUA;
                    final String audioUaFinal = (mp4AudioHealth != null && mp4AudioHealth.workingUa != null && !mp4AudioHealth.workingUa.isEmpty())
                        ? mp4AudioHealth.workingUa
                        : usedUA;
                    final int durSecFinal = durSec;
                    final String vidIdFinal = videoId;
                    final String audioUrlFinal = bestMp4AudioUrl;
                    ExecutorService probePool = Executors.newFixedThreadPool(Math.min(6, candidatesByHeight.size()));
                    List<Future<JSObject>> probeFutures = new ArrayList<>();
                    try {
                        for (Integer targetH : candidatesByHeight.keySet()) {
                            final int hVal = targetH;
                            final List<JSONObject> cands = candidatesByHeight.get(targetH);
                            probeFutures.add(probePool.submit(() -> {
                                if (cands == null) return null;
                                for (JSONObject f : cands) {
                                    String vUrl = extractFormatStreamUrl(f, vidIdFinal);
                                    if (vUrl.isEmpty()) continue;
                                    long declaredVBytes = parseLongSafe(f.optString("contentLength", "0"));
                                    StreamHealthResult vh = probeYouTubeStreamHealthyPast1Mb(vUrl, baseUaFinal, declaredVBytes, durSecFinal);
                                    if (vh == null) continue;
                                    long vBytes = vh.totalBytes > 0L ? vh.totalBytes : declaredVBytes;
                                    long totalBytes = (vBytes > 0 && audioBytesFinal > 0) ? (vBytes + audioBytesFinal) : vBytes;
                                    JSObject opt = new JSObject();
                                    opt.put("key", String.valueOf(hVal));
                                    opt.put("labelAr", hVal >= 1080 ? hVal + "p (Full HD)" : hVal == 720 ? "720p (HD)" : hVal + "p");
                                    opt.put("labelEn", hVal >= 1080 ? hVal + "p (Full HD)" : hVal == 720 ? "720p (HD)" : hVal + "p");
                                    opt.put("descAr", hVal >= 720 ? "MP4 · عالي الوضوح" : "MP4 · موفر للبيانات");
                                    opt.put("descEn", hVal >= 720 ? "MP4 · High Definition" : "MP4 · Data Saver");
                                    opt.put("sizeText", totalBytes > 0 ? formatBytes(totalBytes, true) : "—");
                                    if (totalBytes > 0) opt.put("sizeBytes", totalBytes);
                                    opt.put("height", hVal);
                                    opt.put("directUrl", vUrl);
                                    opt.put("audioUrl", audioUrlFinal);
                                    opt.put("userAgent", vh.workingUa != null && !vh.workingUa.isEmpty() ? vh.workingUa : baseUaFinal);
                                    opt.put("audioUserAgent", audioUaFinal);
                                    return opt;
                                }
                                return null;
                            }));
                        }
                        for (Future<JSObject> fut : probeFutures) {
                            try {
                                JSObject opt = fut.get();
                                if (opt != null) {
                                    verifiedVideoOpts.add(opt);
                                    seenH.add(opt.optInt("height", 0));
                                }
                            } catch (Exception ignored) {}
                        }
                    } finally {
                        probePool.shutdownNow();
                    }
                }
            }

            if (!progUrl.isEmpty() && !seenH.contains(progHeight)) {
                StreamHealthResult progHealth = probeYouTubeStreamHealthyPast1Mb(progUrl, progWorkingUa, progSize, durSec);
                if (progHealth != null) {
                    if (progHealth.totalBytes > progSize) {
                        progSize = progHealth.totalBytes;
                    }
                    if (progSize <= 0) {
                        progSize = probeContentLength(progUrl, progHealth.workingUa);
                    }
                    JSObject opt = new JSObject();
                    opt.put("key", String.valueOf(progHeight));
                    opt.put("labelAr", progHeight + "p (MP4 مباشر)");
                    opt.put("labelEn", progHeight + "p (Direct MP4)");
                    opt.put("descAr", "MP4 · صوت وصورة مدمجين");
                    opt.put("descEn", "MP4 · Video + Audio");
                    opt.put("sizeText", progSize > 0 ? formatBytes(progSize, true) : "—");
                    if (progSize > 0) opt.put("sizeBytes", progSize);
                    opt.put("height", progHeight);
                    opt.put("directUrl", progUrl);
                    opt.put("userAgent", progHealth.workingUa != null && !progHealth.workingUa.isEmpty() ? progHealth.workingUa : usedUA);
                    verifiedVideoOpts.add(opt);
                }
            }

            Collections.sort(verifiedVideoOpts, (a, b) -> Integer.compare(b.optInt("height", 0), a.optInt("height", 0)));
            JSArray videoOptions = new JSArray();
            for (JSObject vo : verifiedVideoOpts) {
                videoOptions.put(vo);
            }

            if (videoOptions.length() == 0 && bestAudioUrl.isEmpty()) {
                return new InnerTubeAttempt(clientIdx, null, null, hlsManifestUrl, title, author, thumb, durSec);
            }

            JSArray finalVideoOpts = new JSArray();
            String firstDirectUrl = progUrl;
            if (videoOptions.length() > 0) {
                JSONObject top = videoOptions.getJSONObject(0);
                firstDirectUrl = top.optString("directUrl");
                JSObject bestOpt = new JSObject();
                bestOpt.put("key", "best");
                bestOpt.put("labelAr", "أفضل جودة متاحة (" + top.optInt("height", 360) + "p)");
                bestOpt.put("labelEn", "Best Available (" + top.optInt("height", 360) + "p)");
                bestOpt.put("descAr", "MP4 · أعلى دقة صوت وصورة");
                bestOpt.put("descEn", "MP4 · Highest Audio & Video");
                bestOpt.put("sizeText", top.optString("sizeText", "—"));
                if (top.has("sizeBytes")) bestOpt.put("sizeBytes", top.optLong("sizeBytes"));
                bestOpt.put("height", top.optInt("height", 360));
                bestOpt.put("directUrl", firstDirectUrl);
                if (top.has("audioUrl")) bestOpt.put("audioUrl", top.optString("audioUrl"));
                bestOpt.put("userAgent", top.optString("userAgent", usedUA));
                if (top.has("audioUserAgent")) bestOpt.put("audioUserAgent", top.optString("audioUserAgent"));

                finalVideoOpts.put(bestOpt);
                for (int i = 0; i < videoOptions.length(); i++) {
                    finalVideoOpts.put(videoOptions.get(i));
                }
            }

            if (!fallbackWebmAudioUrl.isEmpty() && fallbackWebmAudioSize <= 0) {
                fallbackWebmAudioSize = probeContentLength(fallbackWebmAudioUrl, usedUA);
            }
            String effectiveAudio = !bestAudioUrl.isEmpty() ? bestAudioUrl : progUrl;
            JSArray audioOpts = buildAudioOptions(
                durSec,
                !bestMp4AudioUrl.isEmpty() ? bestMp4AudioUrl : effectiveAudio,
                fallbackWebmAudioUrl,
                usedUA,
                bestMp4AudioSize > 0 ? bestMp4AudioSize : bestAudioSize,
                fallbackWebmAudioSize,
                progUrl
            );

            JSObject out = new JSObject();
            out.put("url", originalUrl);
            out.put("title", title);
            out.put("author", author);
            out.put("duration", formatDuration(durSec));
            out.put("durationSec", durSec);
            out.put("thumbnail", thumb);
            out.put("platformAr", "يوتيوب");
            out.put("platformEn", "YouTube");
            out.put("engine", "innertube");
            out.put("videoOptions", finalVideoOpts);
            out.put("audioOptions", audioOpts);
            out.put("fallbackStreamUrl", !progUrl.isEmpty() ? progUrl : firstDirectUrl);
            out.put("fallbackAudioUrl", !hlsManifestUrl.isEmpty() ? hlsManifestUrl : (!fallbackWebmAudioUrl.isEmpty() ? fallbackWebmAudioUrl : effectiveAudio));
            out.put("previewUrl", !progUrl.isEmpty() ? progUrl : firstDirectUrl);
            out.put("embedUrl", "https://www.youtube-nocookie.com/embed/" + videoId + "?rel=0&playsinline=1");
            return new InnerTubeAttempt(clientIdx, out, null, hlsManifestUrl, title, author, thumb, durSec);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private JSObject resolveYouTubePost(String targetUrl) {
        try {
            PageFetchResult res = fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA, "https://www.youtube.com/");
            String html = (res != null && res.html != null) ? res.html : "";
            if (html.isEmpty()) return null;

            String title = firstMatch(html,
                "<meta[^>]+property=[\"']og:description[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<title>([^<]+)</title>"
            );
            title = title != null ? unescapeHtmlAndJson(title).replaceAll("\\s*-\\s*YouTube$", "").trim() : "YouTube Post";
            if (title.isEmpty()) title = "YouTube Post";

            String author = "YouTube";
            String authorMatch = firstMatch(html,
                "\"authorText\"\\s*:\\s*\\{\\s*\"runs\"\\s*:\\s*\\[\\s*\\{\\s*\"text\"\\s*:\\s*\"([^\"]+)\"",
                "\"channelMetadataRenderer\"\\s*:\\s*\\{[^}]*\"title\"\\s*:\\s*\"([^\"]+)\""
            );
            if (authorMatch != null && !authorMatch.trim().isEmpty()) {
                author = unescapeHtmlAndJson(authorMatch).trim();
            }

            List<String> images = new ArrayList<>();
            Set<String> seenImgs = new HashSet<>();

            // Parse ytInitialData backstage images & multi-image posts (picking highest-res thumbnail inside each backstageImageRenderer)
            Matcher biM = Pattern.compile("\"backstageImageRenderer\"\\s*:\\s*\\{\"image\"\\s*:\\s*\\{\"thumbnails\"\\s*:\\s*(\\[[^\\]]+\\])").matcher(html);
            while (biM.find()) {
                try {
                    JSONArray th = new JSONArray(biM.group(1));
                    if (th.length() > 0) {
                        String u = unescapeHtmlAndJson(th.getJSONObject(th.length() - 1).optString("url", ""));
                        if (u.startsWith("http") && seenImgs.add(u)) images.add(u);
                    }
                } catch (Exception ignored) {}
            }

            if (images.isEmpty()) {
                Matcher gm = Pattern.compile("https://yt3\\.ggpht\\.com/[A-Za-z0-9_=-]+").matcher(html);
                while (gm.find() && images.size() < 8) {
                    String cand = gm.group(0);
                    if (cand.contains("=s") || html.contains(cand)) {
                        int ctxStart = Math.max(0, gm.start() - 160);
                        String ctx = html.substring(ctxStart, gm.start());
                        if (ctx.contains("backstage") || ctx.contains("attachment") || ctx.contains("og:image")) {
                            String full = cand.replaceFirst("=s\\d+[^\"'&]*", "=s0");
                            if (seenImgs.add(full)) images.add(full);
                        }
                    }
                }
            }

            if (images.isEmpty()) {
                String ogImg = firstMatch(html,
                    "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']",
                    "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:image[\"']"
                );
                if (ogImg != null) {
                    String cleanOg = unescapeHtmlAndJson(ogImg);
                    if (cleanOg.startsWith("http") && !cleanOg.contains("yt_1200") && seenImgs.add(cleanOg)) {
                        images.add(cleanOg);
                    }
                }
            }

            // Check if the community post also embeds a YouTube video
            String attachedVidId = firstMatch(html, "\"backstageAttachment\"[\\s\\S]{0,600}?\"videoId\"\\s*:\\s*\"([A-Za-z0-9_-]{11})\"");
            JSObject vidRes = (attachedVidId != null && !attachedVidId.isEmpty())
                ? resolveYouTubeInnerTube(attachedVidId, "https://www.youtube.com/watch?v=" + attachedVidId)
                : null;

            if (images.isEmpty() && vidRes == null) return null;

            JSArray imageOptions = new JSArray();
            JSArray mediaItems = new JSArray();
            for (int i = 0; i < images.size(); i++) {
                String u = images.get(i);
                long bytes = i == 0 ? probeContentLength(u, DESKTOP_CHROME_UA) : 0L;
                imageOptions.put(buildImageOption(i, images.size(), u, DESKTOP_CHROME_UA, bytes));
                mediaItems.put(buildMediaItem(i, "image", u, u, DESKTOP_CHROME_UA, bytes));
            }

            JSArray vOpts = new JSArray();
            JSArray aOpts = new JSArray();
            String fbStream = images.isEmpty() ? "" : images.get(0);
            String fbAudio = "";
            String preview = fbStream;
            String thumb = !images.isEmpty() ? images.get(0) : "";

            if (vidRes != null) {
                JSONArray rawVOpts = vidRes.optJSONArray("videoOptions");
                if (rawVOpts != null) {
                    vOpts = new JSArray();
                    for (int i = 0; i < rawVOpts.length(); i++) {
                        Object item = rawVOpts.opt(i);
                        if (item != null) vOpts.put(item);
                    }
                }
                JSONArray rawAOpts = vidRes.optJSONArray("audioOptions");
                if (rawAOpts != null) {
                    aOpts = new JSArray();
                    for (int i = 0; i < rawAOpts.length(); i++) {
                        Object item = rawAOpts.opt(i);
                        if (item != null) aOpts.put(item);
                    }
                }
                fbStream = vidRes.optString("fallbackStreamUrl", fbStream);
                fbAudio = vidRes.optString("fallbackAudioUrl", "");
                if (!vidRes.optString("previewUrl", "").isEmpty()) preview = vidRes.optString("previewUrl");
                if (thumb.isEmpty()) thumb = vidRes.optString("thumbnail", "");
                if (vOpts.length() > 0) {
                    JSONObject topV = vOpts.getJSONObject(0);
                    mediaItems.put(buildMediaItem(mediaItems.length(), "video", topV.optString("directUrl"), thumb, topV.optString("userAgent", DESKTOP_CHROME_UA), topV.optLong("sizeBytes", 0L)));
                }
            }

            JSObject out = new JSObject();
            out.put("url", targetUrl);
            out.put("title", title.length() > 85 ? title.substring(0, 85) : title);
            out.put("author", author);
            out.put("duration", images.size() > 1 ? (images.size() + " صور") : "—");
            out.put("durationSec", 0);
            out.put("thumbnail", thumb);
            out.put("platformAr", "يوتيوب");
            out.put("platformEn", "YouTube");
            out.put("engine", "yt-post");
            out.put("isPhotoPost", vOpts.length() == 0);
            out.put("videoOptions", vOpts);
            out.put("audioOptions", aOpts);
            out.put("imageOptions", imageOptions);
            out.put("mediaItems", mediaItems);
            out.put("fallbackStreamUrl", fbStream);
            out.put("fallbackAudioUrl", fbAudio);
            if (!preview.isEmpty()) out.put("previewUrl", preview);
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean isStreamProbeReachable(String urlStr, String ua) {
        if (urlStr == null || urlStr.isEmpty()) return false;
        HttpURLConnection c = null;
        try {
            c = openConnectionFollowingRedirects(urlStr, ua, 5500, "GET", false, "bytes=0-1023");
            int code = c.getResponseCode();
            String ct = c.getContentType() != null ? c.getContentType().toLowerCase(Locale.US) : "";
            return (code == 206 || (code >= 200 && code < 300)) && !ct.contains("text/html");
        } catch (Exception ignored) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static class StreamHealthResult {
        final String workingUa;
        final long totalBytes;

        StreamHealthResult(String workingUa, long totalBytes) {
            this.workingUa = workingUa;
            this.totalBytes = totalBytes;
        }
    }

    private static int countRealVideoHeights(JSObject res) {
        if (res == null) return 0;
        JSONArray vo = res.optJSONArray("videoOptions");
        if (vo == null) return 0;
        Set<Integer> heights = new HashSet<>();
        for (int i = 0; i < vo.length(); i++) {
            JSONObject item = vo.optJSONObject(i);
            if (item == null) continue;
            if ("best".equalsIgnoreCase(item.optString("key", ""))) continue;
            int h = item.optInt("height", 0);
            if (h > 0) heights.add(h);
        }
        return heights.size();
    }

    private static int extractYouTubeFormatHeight(JSONObject f, int fallbackHeight) {
        if (f == null) return fallbackHeight;
        final int[] standard = new int[] { 2160, 1440, 1080, 720, 480, 360, 240, 144 };
        String qLabel = f.optString("qualityLabel", "");
        if (!qLabel.isEmpty()) {
            Matcher m = Pattern.compile("(\\d{3,4})p").matcher(qLabel);
            if (m.find()) {
                int parsed = parseIntSafe(m.group(1), 0);
                for (int sh : standard) {
                    if (Math.abs(parsed - sh) <= 10) return sh;
                }
            }
        }
        int w = f.optInt("width", 0);
        int rawH = f.optInt("height", 0);
        int base = (w > 0 && rawH > 0) ? Math.min(w, rawH) : (rawH > 0 ? rawH : fallbackHeight);
        for (int sh : standard) {
            if (Math.abs(base - sh) <= 24) return sh;
        }
        return base;
    }

    private static int parseIntSafe(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception ignored) {
            return def;
        }
    }

    private long probeRangeReadable(String urlStr, String ua, long start, long end, int timeoutMs) {
        HttpURLConnection c = null;
        try {
            c = openConnectionFollowingRedirects(urlStr, ua, timeoutMs, "GET", false, "bytes=" + start + "-" + end);
            int code = c.getResponseCode();
            String ct = c.getContentType() != null ? c.getContentType().toLowerCase(Locale.US) : "";
            if (code == 403 || code == 404 || code == 410 || code == 416) {
                return -2L; // Definitive HTTP rejection (do not retry same UA)
            }
            if ((code != 206 && (code < 200 || code >= 300)) || ct.contains("text/html") || ct.contains("application/json")) {
                return -1L;
            }
            long total = parseContentRangeTotal(c.getHeaderField("Content-Range"));
            if (total <= 0L) {
                long cl = c.getContentLengthLong();
                if (cl > 0L && code == 200 && start == 0L) {
                    total = cl;
                }
            }
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[512];
                int n = in.read(buf);
                if (n <= 0) return -2L;
            }
            return total > 0L ? total : 0L;
        } catch (Exception ignored) {
            return -1L; // Retryable network/timeout error
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private StreamHealthResult probeYouTubeStreamHealthyPast1Mb(String urlStr, String ua, long declaredBytes, int durSec) {
        if (urlStr == null || urlStr.isEmpty()) return null;
        String[] rawUas = new String[] { ua, ANDROID_VR_UA, IOS_YT_UA, ANDROID_YT_UA, ANDROID_MUSIC_UA, DESKTOP_CHROME_UA };
        List<String> uas = new ArrayList<>();
        Set<String> seenUas = new HashSet<>();
        for (String tryUa : rawUas) {
            if (tryUa != null && !tryUa.isEmpty() && seenUas.add(tryUa)) {
                uas.add(tryUa);
            }
        }
        if (uas.isEmpty()) return null;

        boolean isGoogleVideo = urlStr.toLowerCase(Locale.US).contains("googlevideo.com");
        long total = declaredBytes;
        boolean likelyOver1Mb = isGoogleVideo && (total > 1_150_000L || (total <= 0L && durSec > 25));

        String workingUa = null;
        if (likelyOver1Mb) {
            // Probe past 1 MB FIRST across UAs so we immediately find a UA that works past YouTube's 1 MB gate
            for (String tryUa : uas) {
                long r1m = probeRangeReadable(urlStr, tryUa, 1_050_000L, 1_051_023L, 6500);
                if (r1m == -1L) {
                    // Single quick retry on transient network timeout
                    r1m = probeRangeReadable(urlStr, tryUa, 1_050_000L, 1_051_023L, 7500);
                }
                if (r1m >= 0L) {
                    workingUa = tryUa;
                    if (r1m > total) total = r1m;
                    break;
                }
            }
            if (workingUa == null) return null;
            // Confirm header/start bytes are also readable with the winning UA
            long r0 = probeRangeReadable(urlStr, workingUa, 0L, 1023L, 6500);
            if (r0 == -1L) {
                r0 = probeRangeReadable(urlStr, workingUa, 0L, 1023L, 7500);
            }
            if (r0 < 0L) return null;
            if (r0 > total) total = r0;
        } else {
            for (String tryUa : uas) {
                long r0 = probeRangeReadable(urlStr, tryUa, 0L, 1023L, 6000);
                if (r0 == -1L) {
                    r0 = probeRangeReadable(urlStr, tryUa, 0L, 1023L, 7000);
                }
                if (r0 >= 0L) {
                    workingUa = tryUa;
                    if (r0 > total) total = r0;
                    break;
                }
            }
            if (workingUa == null) return null;
        }

        // For large googlevideo streams (>8 MB), verify midpoint with UA fallback & 1 retry so flaky mobile connections don't drop 720p/1080p
        if (isGoogleVideo && total > 8_000_000L) {
            long mid = total / 2L;
            long midEnd = Math.min(total - 1L, mid + 1023L);
            long rMid = probeRangeReadable(urlStr, workingUa, mid, midEnd, 7000);
            if (rMid < 0L) {
                for (String altUa : uas) {
                    if (altUa.equals(workingUa)) continue;
                    long altMid = probeRangeReadable(urlStr, altUa, mid, midEnd, 7500);
                    if (altMid >= 0L) {
                        rMid = altMid;
                        workingUa = altUa;
                        break;
                    }
                }
            }
            if (rMid < 0L) return null;
        }
        return new StreamHealthResult(workingUa, total);
    }

    private boolean isYouTubeStreamHealthyPast1Mb(String urlStr, String ua, long declaredBytes, int durSec) {
        return probeYouTubeStreamHealthyPast1Mb(urlStr, ua, declaredBytes, durSec) != null;
    }

    private JSObject resolveYouTubePiped(String videoId, String originalUrl) {
        String[] hosts = {
            "https://api.piped.private.coffee",
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.ducks.party",
            "https://pipedapi.adminforge.de"
        };
        for (String host : hosts) {
            HttpURLConnection conn = null;
            try {
                conn = openConnectionFollowingRedirects(host + "/streams/" + videoId, MOBILE_CHROME_UA, 6500, "GET");
                if (conn.getResponseCode() != 200) continue;
                JSONObject data = new JSONObject(readStreamAsString(conn.getInputStream()));
                if (!data.has("videoStreams")) continue;

                String title = data.optString("title", "YouTube Video");
                String author = data.optString("uploader", "YouTube");
                int dur = data.optInt("duration", 0);
                String thumb = data.optString("thumbnailUrl", "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg");

                boolean preferArabic = hasArabicText(title);
                JSONArray vStreams = data.optJSONArray("videoStreams");
                JSONArray aStreams = data.optJSONArray("audioStreams");
                String bestWebmAudio = "";
                String bestM4aAudio = "";
                long bestWebmScore = Long.MIN_VALUE;
                long bestM4aScore = Long.MIN_VALUE;
                if (aStreams != null) {
                    for (int i = 0; i < aStreams.length(); i++) {
                        JSONObject a = aStreams.getJSONObject(i);
                        String aUrl = a.optString("url", "");
                        if (aUrl.isEmpty()) continue;
                        String aMime = a.optString("mimeType", "").toLowerCase(Locale.US);
                        String aFmt = a.optString("format", "").toUpperCase(Locale.US);
                        long aScore = scoreYouTubeAudioTrack(a, aUrl, preferArabic);
                        if (aMime.contains("mp4") || "M4A".equals(aFmt)) {
                            if (aScore > bestM4aScore) {
                                bestM4aScore = aScore;
                                bestM4aAudio = aUrl;
                            }
                        } else {
                            if (aScore > bestWebmScore) {
                                bestWebmScore = aScore;
                                bestWebmAudio = aUrl;
                            }
                        }
                    }
                }

                String progUrl = "";
                String progLbryFallback = "";
                if (vStreams != null) {
                    for (int i = 0; i < vStreams.length(); i++) {
                        JSONObject v = vStreams.getJSONObject(i);
                        if (!v.optBoolean("videoOnly", true)
                            && !"HLS".equalsIgnoreCase(v.optString("format"))
                            && !v.optString("url", "").isEmpty()) {
                            String qStr = v.optString("quality", "").toUpperCase(Locale.US);
                            if (qStr.contains("LBRY")) {
                                if (progLbryFallback.isEmpty()) progLbryFallback = v.optString("url");
                            } else if (progUrl.isEmpty()) {
                                progUrl = v.optString("url");
                            }
                        }
                    }
                }
                if (progUrl.isEmpty() && !progLbryFallback.isEmpty()) {
                    progUrl = progLbryFallback;
                }
                if (!bestM4aAudio.isEmpty() && !isYouTubeStreamHealthyPast1Mb(bestM4aAudio, MOBILE_CHROME_UA, 0L, dur)) {
                    bestM4aAudio = "";
                }
                if (!bestWebmAudio.isEmpty() && !isYouTubeStreamHealthyPast1Mb(bestWebmAudio, MOBILE_CHROME_UA, 0L, dur)) {
                    bestWebmAudio = "";
                }
                if (!progUrl.isEmpty() && !isYouTubeStreamHealthyPast1Mb(progUrl, MOBILE_CHROME_UA, 0L, dur)) {
                    progUrl = "";
                }
                if (progUrl.isEmpty() && bestM4aAudio.isEmpty() && bestWebmAudio.isEmpty()) continue;

                long progBytes = !progUrl.isEmpty() ? probeContentLength(progUrl, MOBILE_CHROME_UA) : 0L;
                long m4aBytes = !bestM4aAudio.isEmpty() ? probeContentLength(bestM4aAudio, MOBILE_CHROME_UA) : 0L;
                long webmBytes = !bestWebmAudio.isEmpty() ? probeContentLength(bestWebmAudio, MOBILE_CHROME_UA) : 0L;

                JSArray vOpts = new JSArray();
                if (!progUrl.isEmpty()) {
                    JSObject opt = new JSObject();
                    opt.put("key", "best");
                    opt.put("labelAr", "أفضل جودة متاحة (MP4)");
                    opt.put("labelEn", "Best Available (MP4)");
                    opt.put("descAr", "MP4 · مباشر");
                    opt.put("descEn", "MP4 · Direct");
                    opt.put("sizeText", progBytes > 0 ? formatBytes(progBytes, true) : "—");
                    if (progBytes > 0) opt.put("sizeBytes", progBytes);
                    opt.put("directUrl", progUrl);
                    opt.put("userAgent", MOBILE_CHROME_UA);
                    vOpts.put(opt);
                }

                String effAudio = !bestM4aAudio.isEmpty() ? bestM4aAudio : (!bestWebmAudio.isEmpty() ? bestWebmAudio : progUrl);
                JSObject out = new JSObject();
                out.put("url", originalUrl);
                out.put("title", title);
                out.put("author", author);
                out.put("duration", formatDuration(dur));
                out.put("durationSec", dur);
                out.put("thumbnail", thumb);
                out.put("platformAr", "يوتيوب");
                out.put("platformEn", "YouTube");
                out.put("engine", "piped");
                out.put("videoOptions", vOpts);
                out.put("audioOptions", buildAudioOptions(dur, effAudio, bestWebmAudio, MOBILE_CHROME_UA, m4aBytes > 0 ? m4aBytes : webmBytes, webmBytes, progUrl));
                out.put("fallbackStreamUrl", !progUrl.isEmpty() ? progUrl : effAudio);
                out.put("fallbackAudioUrl", !bestWebmAudio.isEmpty() && !bestWebmAudio.equals(effAudio) ? bestWebmAudio : effAudio);
                if (!progUrl.isEmpty()) out.put("previewUrl", progUrl);
                out.put("embedUrl", "https://www.youtube-nocookie.com/embed/" + videoId + "?rel=0&playsinline=1");
                return out;
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        return resolveYouTubeInvidious(videoId, originalUrl);
    }

    private String[] getInvidiousCandidateHosts() {
        List<String> hosts = new ArrayList<>();
        long now = System.currentTimeMillis();
        if (cachedInvidiousHosts.length > 0 && (now - cachedInvidiousAtMs) < 15 * 60 * 1000L) {
            Collections.addAll(hosts, cachedInvidiousHosts);
        } else {
            HttpURLConnection c = null;
            try {
                c = openConnectionFollowingRedirects("https://api.invidious.io/instances.json?sort_by=health", DESKTOP_CHROME_UA, 4500, "GET", false);
                if (c.getResponseCode() == 200) {
                    JSONArray arr = new JSONArray(readStreamAsString(c.getInputStream()));
                    List<String> fresh = new ArrayList<>();
                    for (int i = 0; i < arr.length() && fresh.size() < 6; i++) {
                        JSONArray entry = arr.optJSONArray(i);
                        if (entry == null || entry.length() < 2) continue;
                        JSONObject meta = entry.optJSONObject(1);
                        if (meta == null || !meta.optBoolean("api", false)) continue;
                        String uri = meta.optString("uri", "").replaceAll("/+$", "");
                        if (uri.startsWith("https://")) fresh.add(uri);
                    }
                    if (!fresh.isEmpty()) {
                        cachedInvidiousHosts = fresh.toArray(new String[0]);
                        cachedInvidiousAtMs = now;
                        hosts.addAll(fresh);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
        }
        String[] defaults = {
            "https://inv.nadeko.net",
            "https://invidious.nerdvpn.de",
            "https://invidious.tiekoetter.com",
            "https://yt.chocolatemoo53.com"
        };
        for (String d : defaults) {
            if (!hosts.contains(d)) hosts.add(d);
        }
        return hosts.toArray(new String[0]);
    }

    private JSObject resolveYouTubeInvidious(String videoId, String originalUrl) {
        String[] invHosts = getInvidiousCandidateHosts();
        for (String inv : invHosts) {
            HttpURLConnection conn = null;
            try {
                conn = openConnectionFollowingRedirects(inv + "/api/v1/videos/" + videoId, MOBILE_CHROME_UA, 6500, "GET");
                if (conn.getResponseCode() != 200) continue;
                JSONObject data = new JSONObject(readStreamAsString(conn.getInputStream()));
                String title = data.optString("title", "YouTube Video");
                String author = data.optString("author", "YouTube");
                int dur = data.optInt("lengthSeconds", 0);
                String thumb = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";

                JSONArray fmtStreams = data.optJSONArray("formatStreams");
                String progUrl = "";
                if (fmtStreams != null && fmtStreams.length() > 0) {
                    for (int i = fmtStreams.length() - 1; i >= 0; i--) {
                        JSONObject fs = fmtStreams.getJSONObject(i);
                        String u = fs.optString("url", "");
                        if (!u.isEmpty() && fs.optString("container", "mp4").equalsIgnoreCase("mp4")) {
                            progUrl = u.startsWith("/") ? (inv + u) : u;
                            break;
                        }
                    }
                }
                boolean preferArabicInv = hasArabicText(title);
                JSONArray adapFmts = data.optJSONArray("adaptiveFormats");
                String bestM4aAudio = "";
                String bestWebmAudio = "";
                long bestM4aScore = Long.MIN_VALUE;
                long bestWebmScore = Long.MIN_VALUE;
                if (adapFmts != null) {
                    for (int i = 0; i < adapFmts.length(); i++) {
                        JSONObject af = adapFmts.getJSONObject(i);
                        String tp = af.optString("type", "").toLowerCase(Locale.US);
                        String u = af.optString("url", "");
                        if (u.isEmpty() || !tp.startsWith("audio/")) continue;
                        String fullU = u.startsWith("/") ? (inv + u) : u;
                        long aScore = scoreYouTubeAudioTrack(af, fullU, preferArabicInv);
                        if (tp.contains("audio/mp4")) {
                            if (aScore > bestM4aScore) {
                                bestM4aScore = aScore;
                                bestM4aAudio = fullU;
                            }
                        } else {
                            if (aScore > bestWebmScore) {
                                bestWebmScore = aScore;
                                bestWebmAudio = fullU;
                            }
                        }
                    }
                }
                if (!bestM4aAudio.isEmpty() && !isYouTubeStreamHealthyPast1Mb(bestM4aAudio, MOBILE_CHROME_UA, 0L, dur)) {
                    bestM4aAudio = "";
                }
                if (!bestWebmAudio.isEmpty() && !isYouTubeStreamHealthyPast1Mb(bestWebmAudio, MOBILE_CHROME_UA, 0L, dur)) {
                    bestWebmAudio = "";
                }
                if (!progUrl.isEmpty() && !isYouTubeStreamHealthyPast1Mb(progUrl, MOBILE_CHROME_UA, 0L, dur)) {
                    progUrl = "";
                }
                if (progUrl.isEmpty() && bestM4aAudio.isEmpty() && bestWebmAudio.isEmpty()) continue;

                long progBytes = !progUrl.isEmpty() ? probeContentLength(progUrl, MOBILE_CHROME_UA) : 0L;
                long m4aBytes = !bestM4aAudio.isEmpty() ? probeContentLength(bestM4aAudio, MOBILE_CHROME_UA) : 0L;
                long webmBytes = !bestWebmAudio.isEmpty() ? probeContentLength(bestWebmAudio, MOBILE_CHROME_UA) : 0L;

                JSArray vOpts = new JSArray();
                if (!progUrl.isEmpty()) {
                    JSObject opt = new JSObject();
                    opt.put("key", "best");
                    opt.put("labelAr", "أفضل جودة متاحة (MP4)");
                    opt.put("labelEn", "Best Available (MP4)");
                    opt.put("descAr", "MP4 · مباشر");
                    opt.put("descEn", "MP4 · Direct");
                    opt.put("sizeText", progBytes > 0 ? formatBytes(progBytes, true) : "—");
                    if (progBytes > 0) opt.put("sizeBytes", progBytes);
                    opt.put("directUrl", progUrl);
                    opt.put("userAgent", MOBILE_CHROME_UA);
                    vOpts.put(opt);
                }

                String effAudio = !bestM4aAudio.isEmpty() ? bestM4aAudio : (!bestWebmAudio.isEmpty() ? bestWebmAudio : progUrl);
                JSObject out = new JSObject();
                out.put("url", originalUrl);
                out.put("title", title);
                out.put("author", author);
                out.put("duration", formatDuration(dur));
                out.put("durationSec", dur);
                out.put("thumbnail", thumb);
                out.put("platformAr", "يوتيوب");
                out.put("platformEn", "YouTube");
                out.put("engine", "invidious");
                out.put("videoOptions", vOpts);
                out.put("audioOptions", buildAudioOptions(dur, effAudio, bestWebmAudio, MOBILE_CHROME_UA, m4aBytes > 0 ? m4aBytes : webmBytes, webmBytes, progUrl));
                out.put("fallbackStreamUrl", !progUrl.isEmpty() ? progUrl : effAudio);
                out.put("fallbackAudioUrl", !bestWebmAudio.isEmpty() && !bestWebmAudio.equals(effAudio) ? bestWebmAudio : effAudio);
                if (!progUrl.isEmpty()) out.put("previewUrl", progUrl);
                out.put("embedUrl", "https://www.youtube-nocookie.com/embed/" + videoId + "?rel=0&playsinline=1");
                return out;
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return null;
    }

    private JSObject resolveYouTubeCobalt(String videoId, String originalUrl) {
        AudioCandidate mp3Cand = fetchCobaltDirectAudioCandidate(originalUrl, "mp3", "192");
        AudioCandidate opusCand = fetchCobaltDirectAudioCandidate(originalUrl, "opus", "128");
        if (mp3Cand == null && opusCand == null) return null;

        String title = "YouTube Video";
        String author = "YouTube";
        HttpURLConnection oConn = null;
        try {
            oConn = openConnectionFollowingRedirects(
                "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(originalUrl, "UTF-8"),
                MOBILE_CHROME_UA,
                3500,
                "GET"
            );
            if (oConn.getResponseCode() == 200) {
                JSONObject o = new JSONObject(readStreamAsString(oConn.getInputStream()));
                title = o.optString("title", title);
                author = o.optString("author_name", author);
            }
        } catch (Exception ignored) {
        } finally {
            if (oConn != null) oConn.disconnect();
        }

        String primaryAudio = mp3Cand != null ? mp3Cand.url : opusCand.url;
        long primaryBytes = mp3Cand != null ? mp3Cand.bytes : opusCand.bytes;
        String opusUrl = opusCand != null ? opusCand.url : primaryAudio;
        long opusBytes = opusCand != null ? opusCand.bytes : 0L;

        JSObject out = new JSObject();
        out.put("url", originalUrl);
        out.put("title", title);
        out.put("author", author);
        out.put("duration", "—");
        out.put("durationSec", 0);
        out.put("thumbnail", "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg");
        out.put("platformAr", "يوتيوب");
        out.put("platformEn", "YouTube");
        out.put("engine", "cobalt");
        out.put("videoOptions", new JSArray());
        out.put("audioOptions", buildAudioOptions(0, primaryAudio, opusUrl, DESKTOP_CHROME_UA, primaryBytes, opusBytes, ""));
        out.put("fallbackStreamUrl", primaryAudio);
        out.put("fallbackAudioUrl", opusUrl);
        out.put("embedUrl", "https://www.youtube-nocookie.com/embed/" + videoId + "?rel=0&playsinline=1");
        return out;
    }

    private AudioCandidate fetchCobaltDirectAudioCandidate(String sourceUrl, String audioFormat, String audioBitrate) {
        if (sourceUrl == null || sourceUrl.trim().isEmpty()) return null;
        String[] cobaltApis = new String[] {
            "https://api.cobalt.tools/",
            "https://cobalt-api.kwiatekmiki.com/",
            "https://cobalt.canine.tools/",
            "https://co.wuk.sh/api/json"
        };
        for (String endpoint : cobaltApis) {
            HttpURLConnection conn = null;
            try {
                URL u = new URL(endpoint);
                conn = (HttpURLConnection) u.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(4500);
                conn.setReadTimeout(7500);
                conn.setDoOutput(true);
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("User-Agent", DESKTOP_CHROME_UA);

                JSONObject req = new JSONObject();
                req.put("url", sourceUrl);
                req.put("downloadMode", "audio");
                req.put("audioFormat", audioFormat);
                req.put("audioBitrate", audioBitrate);
                req.put("filenameStyle", "basic");

                try (OutputStream os = conn.getOutputStream()) {
                    os.write(req.toString().getBytes(StandardCharsets.UTF_8));
                }

                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) continue;
                String ct = conn.getContentType() != null ? conn.getContentType().toLowerCase(Locale.US) : "";
                if (!ct.contains("json")) continue;

                JSONObject resp = new JSONObject(readStreamAsString(conn.getInputStream()));
                String status = resp.optString("status", "").toLowerCase(Locale.US);
                if ("error".equals(status) || "rate-limit".equals(status)) continue;

                String streamUrl = resp.optString("url", "");
                if (streamUrl.isEmpty() && "picker".equals(status)) {
                    String audioPick = resp.optString("audio", "");
                    if (!audioPick.isEmpty()) {
                        streamUrl = audioPick;
                    } else {
                        JSONArray picker = resp.optJSONArray("picker");
                        if (picker != null && picker.length() > 0) {
                            streamUrl = picker.getJSONObject(0).optString("url", "");
                        }
                    }
                }
                if (streamUrl.isEmpty() || !streamUrl.startsWith("http")) continue;
                if (!isStreamProbeReachable(streamUrl, DESKTOP_CHROME_UA)) continue;
                long len = probeContentLength(streamUrl, DESKTOP_CHROME_UA);
                return new AudioCandidate(streamUrl, DESKTOP_CHROME_UA, audioFormat, len);
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return null;
    }

    private static final class AudioCandidate {
        final String url;
        final String ua;
        final String containerHint;
        final long bytes;

        AudioCandidate(String url, String ua, String containerHint, long bytes) {
            this.url = url != null ? url : "";
            this.ua = (ua != null && !ua.trim().isEmpty()) ? ua : MOBILE_CHROME_UA;
            this.containerHint = containerHint != null ? containerHint : "";
            this.bytes = bytes;
        }
    }

    private List<AudioCandidate> collectExtraAudioCandidates(String sourcePageUrl, String preferContainer, String ytVideoId) {
        List<AudioCandidate> list = new ArrayList<>();
        if (ytVideoId != null && !ytVideoId.isEmpty()) {
            String vrUa171 = "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
            String[][] clients = new String[][] {
                { "ANDROID_VR", "1.71.26", vrUa171, "32", "Android", "12L" },
                { "ANDROID_VR", "1.60.19", ANDROID_VR_UA, "32", "Android", "12L" },
                { "ANDROID", "20.10.38", ANDROID_YT_UA, "34", "Android", "14" },
                { "IOS", "20.10.4", IOS_YT_UA, "", "iOS", "18.3.2.22D82" },
                { "TVHTML5", "7.20250101.18.00", "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version", "", "Linux", "" },
                { "ANDROID_MUSIC", "7.29.52", ANDROID_MUSIC_UA, "34", "Android", "14" }
            };
            String visitorData = fetchYouTubeVisitorData(ytVideoId);
            boolean sawBotCheck = false;
            int workingClients = 0;

            List<AudioCandidate> hlsCandidates = new ArrayList<>();
            List<AudioCandidate> progCandidates = new ArrayList<>();
            List<AudioCandidate> softCandidates = new ArrayList<>();

            for (String[] clientCfg : clients) {
                HttpURLConnection conn = null;
                try {
                    URL u = new URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false");
                    conn = (HttpURLConnection) u.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(5500);
                    conn.setReadTimeout(7500);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setRequestProperty("User-Agent", clientCfg[2]);
                    if (!visitorData.isEmpty()) conn.setRequestProperty("X-Goog-Visitor-Id", visitorData);

                    JSONObject clientObj = new JSONObject();
                    clientObj.put("clientName", clientCfg[0]);
                    clientObj.put("clientVersion", clientCfg[1]);
                    if ("ANDROID_VR".equals(clientCfg[0])) {
                        clientObj.put("deviceMake", "Oculus");
                        clientObj.put("deviceModel", "Quest 3");
                    }
                    if (!clientCfg[3].isEmpty()) {
                        clientObj.put("androidSdkVersion", Integer.parseInt(clientCfg[3]));
                    } else if ("iOS".equals(clientCfg[4])) {
                        clientObj.put("deviceMake", "Apple");
                        clientObj.put("deviceModel", "iPhone16,2");
                    }
                    clientObj.put("osName", clientCfg[4]);
                    clientObj.put("osVersion", clientCfg[5]);
                    clientObj.put("hl", "en");
                    clientObj.put("gl", "US");
                    if (!visitorData.isEmpty()) clientObj.put("visitorData", visitorData);

                    JSONObject contextObj = new JSONObject();
                    contextObj.put("client", clientObj);
                    JSONObject body = new JSONObject();
                    body.put("videoId", ytVideoId);
                    body.put("contentCheckOk", true);
                    body.put("racyCheckOk", true);
                    body.put("context", contextObj);
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                    }
                    if (conn.getResponseCode() != 200) continue;
                    JSONObject data = new JSONObject(readStreamAsString(conn.getInputStream()));
                    JSONObject playStatus = data.optJSONObject("playabilityStatus");
                    if (playStatus != null && !"OK".equals(playStatus.optString("status"))) {
                        String reason = playStatus.optString("reason", "").toLowerCase(Locale.US);
                        if (reason.contains("not a bot") || reason.contains("sign in")) {
                            sawBotCheck = true;
                        }
                        continue;
                    }
                    JSONObject streaming = data.optJSONObject("streamingData");
                    if (streaming == null) continue;
                    JSONObject vd = data.optJSONObject("videoDetails");
                    int durSec = vd != null ? vd.optInt("lengthSeconds", 120) : 120;
                    boolean preferArabic = vd != null && hasArabicText(vd.optString("title", ""));

                    String hlsUrl = streaming.optString("hlsManifestUrl", "");
                    if (!hlsUrl.isEmpty()) {
                        hlsCandidates.add(new AudioCandidate(hlsUrl, clientCfg[2], "aac", 0L));
                    }

                    String m4aU = "";
                    long m4aLen = 0L;
                    long m4aScore = Long.MIN_VALUE;
                    String webmU = "";
                    long webmLen = 0L;
                    long webmScore = Long.MIN_VALUE;
                    JSONArray adapArr = streaming.optJSONArray("adaptiveFormats");
                    if (adapArr != null) {
                        for (int i = 0; i < adapArr.length(); i++) {
                            JSONObject f = adapArr.getJSONObject(i);
                            String fUrl = f.optString("url", "");
                            String fMime = f.optString("mimeType", "").toLowerCase(Locale.US);
                            if (fUrl.isEmpty()) continue;
                            if (fMime.startsWith("audio/mp4")) {
                                long aScore = scoreYouTubeAudioTrack(f, fUrl, preferArabic);
                                if (aScore > m4aScore) {
                                    m4aScore = aScore;
                                    m4aU = fUrl;
                                    m4aLen = parseLongSafe(f.optString("contentLength", "0"));
                                }
                            } else if (fMime.startsWith("audio/")) {
                                long aScore = scoreYouTubeAudioTrack(f, fUrl, preferArabic);
                                if (aScore > webmScore) {
                                    webmScore = aScore;
                                    webmU = fUrl;
                                    webmLen = parseLongSafe(f.optString("contentLength", "0"));
                                }
                            }
                        }
                    }

                    boolean addedFromClient = false;
                    if ("webm".equals(preferContainer)) {
                        if (!webmU.isEmpty()) {
                            if (isYouTubeStreamHealthyPast1Mb(webmU, clientCfg[2], webmLen, durSec)) {
                                list.add(new AudioCandidate(webmU, clientCfg[2], "webm", webmLen));
                                addedFromClient = true;
                            } else {
                                softCandidates.add(new AudioCandidate(webmU, clientCfg[2], "webm", webmLen));
                            }
                        }
                        if (!m4aU.isEmpty()) {
                            if (isYouTubeStreamHealthyPast1Mb(m4aU, clientCfg[2], m4aLen, durSec)) {
                                list.add(new AudioCandidate(m4aU, clientCfg[2], "m4a", m4aLen));
                                addedFromClient = true;
                            } else {
                                softCandidates.add(new AudioCandidate(m4aU, clientCfg[2], "m4a", m4aLen));
                            }
                        }
                    } else {
                        if (!m4aU.isEmpty()) {
                            if (isYouTubeStreamHealthyPast1Mb(m4aU, clientCfg[2], m4aLen, durSec)) {
                                list.add(new AudioCandidate(m4aU, clientCfg[2], "m4a", m4aLen));
                                addedFromClient = true;
                            } else {
                                softCandidates.add(new AudioCandidate(m4aU, clientCfg[2], "m4a", m4aLen));
                            }
                        }
                        if (!webmU.isEmpty()) {
                            if (isYouTubeStreamHealthyPast1Mb(webmU, clientCfg[2], webmLen, durSec)) {
                                list.add(new AudioCandidate(webmU, clientCfg[2], "webm", webmLen));
                                addedFromClient = true;
                            } else {
                                softCandidates.add(new AudioCandidate(webmU, clientCfg[2], "webm", webmLen));
                            }
                        }
                    }
                    JSONArray progArr = streaming.optJSONArray("formats");
                    if (progArr != null && progArr.length() > 0) {
                        for (int i = progArr.length() - 1; i >= 0; i--) {
                            JSONObject f = progArr.getJSONObject(i);
                            String pUrl = f.optString("url", "");
                            if (!pUrl.isEmpty() && f.optString("mimeType", "").contains("video/mp4")) {
                                long pLen = parseLongSafe(f.optString("contentLength", "0"));
                                if (isYouTubeStreamHealthyPast1Mb(pUrl, clientCfg[2], pLen, durSec)) {
                                    progCandidates.add(new AudioCandidate(pUrl, clientCfg[2], "mp4", pLen));
                                    addedFromClient = true;
                                } else {
                                    softCandidates.add(new AudioCandidate(pUrl, clientCfg[2], "mp4", pLen));
                                }
                                break;
                            }
                        }
                    }
                    if (addedFromClient) workingClients++;
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
                if (workingClients >= 2 && !hlsCandidates.isEmpty()) break;
            }

            // Prefer pure HLS ADTS AAC audio segments ahead of progressive video fallback
            list.addAll(hlsCandidates);
            list.addAll(progCandidates);

            // Fallback: parse direct watch page ytInitialPlayerResponse for cipherless audio / HLS
            if (list.isEmpty()) {
                appendWatchPageAudioCandidates(ytVideoId, preferContainer, list);
            }

            // Append Piped / Invidious as independent external sources
            try {
                JSObject piped = resolveYouTubePiped(ytVideoId, sourcePageUrl);
                if (piped != null) {
                    appendAudioCandidatesFromResolved(piped, list);
                }
            } catch (Exception ignored) {}
            // Keep soft (unverified) direct URLs at the end as last-resort before giving up
            list.addAll(softCandidates);

            if (list.isEmpty() && sawBotCheck) {
                list.add(new AudioCandidate("__YOUTUBE_BOT_CHECK__", MOBILE_CHROME_UA, "", 0L));
            }
        } else if (sourcePageUrl != null && !sourcePageUrl.isEmpty()) {
            try {
                JSObject refreshed = resolveMediaInternal(sourcePageUrl);
                if (refreshed != null) {
                    appendAudioCandidatesFromResolved(refreshed, list);
                }
            } catch (Exception ignored) {}
        }
        return list;
    }

    private void appendWatchPageAudioCandidates(String videoId, String preferContainer, List<AudioCandidate> outList) {
        if (videoId == null || videoId.isEmpty()) return;
        HttpURLConnection conn = null;
        try {
            String watchUrl = "https://www.youtube.com/watch?v=" + videoId + "&bpctr=9999999999&has_verified=1";
            conn = openConnectionFollowingRedirects(watchUrl, DESKTOP_CHROME_UA, 6500, "GET", true);
            if (conn.getResponseCode() != 200) return;
            String html = readStreamAsString(conn.getInputStream());
            if (html == null || html.isEmpty()) return;

            int idx = html.indexOf("ytInitialPlayerResponse");
            if (idx < 0) return;
            int eq = html.indexOf('=', idx);
            if (eq < 0) return;
            int startBrace = html.indexOf('{', eq);
            if (startBrace < 0) return;

            int depth = 0;
            boolean inStr = false;
            boolean esc = false;
            int endBrace = -1;
            int limit = Math.min(html.length(), startBrace + 650000);
            for (int i = startBrace; i < limit; i++) {
                char c = html.charAt(i);
                if (inStr) {
                    if (esc) {
                        esc = false;
                    } else if (c == '\\') {
                        esc = true;
                    } else if (c == '"') {
                        inStr = false;
                    }
                    continue;
                }
                if (c == '"') {
                    inStr = true;
                } else if (c == '{') {
                    depth++;
                } else if (c == '}') {
                    depth--;
                    if (depth == 0) {
                        endBrace = i;
                        break;
                    }
                }
            }
            if (endBrace <= startBrace) return;
            JSONObject pr = new JSONObject(html.substring(startBrace, endBrace + 1));
            JSONObject streaming = pr.optJSONObject("streamingData");
            if (streaming == null) return;

            String hlsUrl = streaming.optString("hlsManifestUrl", "");
            if (!hlsUrl.isEmpty()) {
                outList.add(new AudioCandidate(hlsUrl, DESKTOP_CHROME_UA, "aac", 0L));
            }
            JSONObject prVd = pr.optJSONObject("videoDetails");
            boolean preferArabicWp = prVd != null && hasArabicText(prVd.optString("title", ""));
            String m4aU = "";
            long m4aLen = 0L;
            long m4aScore = Long.MIN_VALUE;
            String webmU = "";
            long webmLen = 0L;
            long webmScore = Long.MIN_VALUE;
            JSONArray adapArr = streaming.optJSONArray("adaptiveFormats");
            if (adapArr != null) {
                for (int i = 0; i < adapArr.length(); i++) {
                    JSONObject f = adapArr.getJSONObject(i);
                    String uStr = f.optString("url", "");
                    String mime = f.optString("mimeType", "").toLowerCase(Locale.US);
                    if (uStr.isEmpty()) continue;
                    if (mime.startsWith("audio/mp4")) {
                        long aScore = scoreYouTubeAudioTrack(f, uStr, preferArabicWp);
                        if (aScore > m4aScore) {
                            m4aScore = aScore;
                            m4aU = uStr;
                            m4aLen = parseLongSafe(f.optString("contentLength", "0"));
                        }
                    } else if (mime.startsWith("audio/")) {
                        long aScore = scoreYouTubeAudioTrack(f, uStr, preferArabicWp);
                        if (aScore > webmScore) {
                            webmScore = aScore;
                            webmU = uStr;
                            webmLen = parseLongSafe(f.optString("contentLength", "0"));
                        }
                    }
                }
            }
            if ("webm".equals(preferContainer)) {
                if (!webmU.isEmpty()) outList.add(new AudioCandidate(webmU, DESKTOP_CHROME_UA, "webm", webmLen));
                if (!m4aU.isEmpty()) outList.add(new AudioCandidate(m4aU, DESKTOP_CHROME_UA, "m4a", m4aLen));
            } else {
                if (!m4aU.isEmpty()) outList.add(new AudioCandidate(m4aU, DESKTOP_CHROME_UA, "m4a", m4aLen));
                if (!webmU.isEmpty()) outList.add(new AudioCandidate(webmU, DESKTOP_CHROME_UA, "webm", webmLen));
            }
            JSONArray progArr = streaming.optJSONArray("formats");
            if (progArr != null) {
                for (int i = progArr.length() - 1; i >= 0; i--) {
                    JSONObject f = progArr.getJSONObject(i);
                    String pUrl = f.optString("url", "");
                    if (!pUrl.isEmpty() && f.optString("mimeType", "").contains("video/mp4")) {
                        outList.add(new AudioCandidate(pUrl, DESKTOP_CHROME_UA, "mp4", parseLongSafe(f.optString("contentLength", "0"))));
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void appendAudioCandidatesFromResolved(JSObject res, List<AudioCandidate> outList) {
        if (res == null) return;
        try {
            JSArray aOpts = (JSArray) res.get("audioOptions");
            if (aOpts != null) {
                for (int i = 0; i < aOpts.length(); i++) {
                    JSONObject o = aOpts.getJSONObject(i);
                    String u = o.optString("directUrl", "");
                    if (!u.isEmpty()) {
                        outList.add(new AudioCandidate(u, o.optString("userAgent", MOBILE_CHROME_UA), o.optString("key", ""), 0L));
                    }
                }
            }
            String fbAud = res.optString("fallbackAudioUrl", "");
            if (!fbAud.isEmpty()) {
                outList.add(new AudioCandidate(fbAud, MOBILE_CHROME_UA, "", 0L));
            }
            String fbStr = res.optString("fallbackStreamUrl", "");
            if (!fbStr.isEmpty()) {
                outList.add(new AudioCandidate(fbStr, MOBILE_CHROME_UA, "", 0L));
            }
        } catch (Exception ignored) {}
    }

    private File findExistingRawAudioFile(File workDir) {
        if (workDir == null || !workDir.exists()) return null;
        String[] candidates = {
            "raw_audio_src.mp3",
            "raw_audio_src.m4a",
            "raw_audio_src.aac",
            "raw_audio_src.webm",
            "raw_audio_src.ogg",
            "raw_audio_src.mp4",
            "raw_audio_src.bin"
        };
        for (String name : candidates) {
            File f = new File(workDir, name);
            if (f.exists() && f.length() > 256) return f;
        }
        return null;
    }

    private File downloadFromCandidatePool(
        File workDir,
        List<AudioCandidate> initialPool,
        String sourcePageUrl,
        String preferContainer,
        Set<String> triedUrls,
        String jobId,
        AtomicBoolean cancelled,
        AtomicBoolean paused
    ) throws Exception {
        Exception lastErr = null;
        boolean sawBotCheck = false;
        List<AudioCandidate> pool = new ArrayList<>(initialPool);
        boolean fetchedExtras = false;

        for (int pass = 0; pass < 2; pass++) {
            for (AudioCandidate cand : pool) {
                if (cancelled.get()) throw new Exception("CANCELLED");
                if (paused.get()) throw new Exception("PAUSED");
                if (cand == null || cand.url.isEmpty() || triedUrls.contains(cand.url)) continue;
                if ("__YOUTUBE_BOT_CHECK__".equals(cand.url)) {
                    sawBotCheck = true;
                    continue;
                }
                triedUrls.add(cand.url);

                File rawTmp = new File(workDir, "raw_audio_src.bin");
                if (rawTmp.exists()) rawTmp.delete();
                try {
                    downloadFile(cand.url, cand.ua, rawTmp, jobId, "extracting", 0, 78, cancelled, paused);
                    if (!rawTmp.exists() || rawTmp.length() <= 256 || isFakeTextOrHtml(rawTmp)) {
                        if (rawTmp.exists()) rawTmp.delete();
                        lastErr = new Exception("INVALID_AUDIO_PAYLOAD");
                        continue;
                    }
                    return ensureTypedAudioFile(workDir, rawTmp, "." + preferContainer, "raw_audio_src");
                } catch (Exception dlErr) {
                    if ("CANCELLED".equals(dlErr.getMessage()) || cancelled.get()) throw dlErr;
                    if ("PAUSED".equals(dlErr.getMessage()) || paused.get()) throw dlErr;
                    if (rawTmp.exists()) rawTmp.delete();
                    lastErr = dlErr;
                }
            }

            if (fetchedExtras || sourcePageUrl == null || sourcePageUrl.isEmpty() || sourcePageUrl.contains("/api/download/file/")) {
                break;
            }
            fetchedExtras = true;
            pool = collectExtraAudioCandidates(sourcePageUrl, preferContainer, extractYouTubeId(sourcePageUrl));
        }

        if (sawBotCheck) throw new Exception("YOUTUBE_BOT_CHECK");
        throw (lastErr != null ? lastErr : new Exception("NO_AUDIO_STREAM"));
    }

    private JSObject resolveTikTok(String targetUrl) {
        try {
            String api = "https://www.tikwm.com/api/?url=" + URLEncoder.encode(targetUrl, "UTF-8") + "&hd=1";
            for (int attempt = 0; attempt < 2; attempt++) {
                HttpURLConnection conn = null;
                try {
                    conn = openConnectionFollowingRedirects(api, MOBILE_CHROME_UA, 8000, "GET");
                    int code = conn.getResponseCode();
                    if (code == 429 && attempt == 0) {
                        conn.disconnect();
                        try { Thread.sleep(1100); } catch (InterruptedException ignored) {}
                        continue;
                    }
                    if (code != 200) break;
                    JSONObject json = new JSONObject(readStreamAsString(conn.getInputStream()));
                    if (json.optInt("code", -1) != 0 || !json.has("data")) {
                        if (attempt == 0) {
                            conn.disconnect();
                            try { Thread.sleep(1100); } catch (InterruptedException ignored) {}
                            continue;
                        }
                        break;
                    }
                    JSONObject d = json.getJSONObject("data");
                    String hdUrl = d.optString("hdplay", "");
                    if (hdUrl.isEmpty()) hdUrl = d.optString("play", "");
                    String sdUrl = d.optString("play", hdUrl);
                    if (hdUrl.isEmpty() && sdUrl.isEmpty()) break;

                    int dur = d.optInt("duration", 0);
                    String title = d.optString("title", "TikTok Video");
                    if (title.trim().isEmpty()) title = "TikTok Video";
                    JSONObject authorObj = d.optJSONObject("author");
                    String author = authorObj != null ? authorObj.optString("nickname", authorObj.optString("unique_id", "TikTok")) : "TikTok";
                    String cover = d.optString("cover", d.optString("origin_cover", ""));
                    String musicUrl = d.optString("music", "");

                    long hdBytes = d.optLong("hd_size", d.optLong("size", 0));
                    if (hdBytes <= 0) hdBytes = probeContentLength(hdUrl, MOBILE_CHROME_UA);
                    long sdBytes = d.optLong("size", 0);
                    if (sdBytes <= 0 && !sdUrl.isEmpty() && !sdUrl.equals(hdUrl)) {
                        sdBytes = probeContentLength(sdUrl, MOBILE_CHROME_UA);
                    }
                    long musicBytes = !musicUrl.isEmpty() ? probeContentLength(musicUrl, MOBILE_CHROME_UA) : 0L;

                    JSArray vOpts = new JSArray();
                    JSObject bestOpt = new JSObject();
                    bestOpt.put("key", "best");
                    bestOpt.put("labelAr", "أفضل جودة بدون علامة مائية");
                    bestOpt.put("labelEn", "Best Quality (No Watermark)");
                    bestOpt.put("descAr", "MP4 · HD أصلي");
                    bestOpt.put("descEn", "MP4 · Original HD");
                    bestOpt.put("sizeText", hdBytes > 0 ? formatBytes(hdBytes, true) : "—");
                    if (hdBytes > 0) bestOpt.put("sizeBytes", hdBytes);
                    bestOpt.put("directUrl", hdUrl);
                    bestOpt.put("userAgent", MOBILE_CHROME_UA);
                    vOpts.put(bestOpt);

                    if (!sdUrl.isEmpty() && !sdUrl.equals(hdUrl)) {
                        JSObject sdOpt = new JSObject();
                        sdOpt.put("key", "480");
                        sdOpt.put("labelAr", "جودة قياسية (موفر للبيانات)");
                        sdOpt.put("labelEn", "Standard Quality (Compact)");
                        sdOpt.put("descAr", "MP4 · بدون علامة مائية");
                        sdOpt.put("descEn", "MP4 · No Watermark");
                        sdOpt.put("sizeText", sdBytes > 0 ? formatBytes(sdBytes, true) : "—");
                        if (sdBytes > 0) sdOpt.put("sizeBytes", sdBytes);
                        sdOpt.put("directUrl", sdUrl);
                        sdOpt.put("userAgent", MOBILE_CHROME_UA);
                        vOpts.put(sdOpt);
                    }

                    String effectiveAudio = !musicUrl.isEmpty() ? musicUrl : hdUrl;
                    JSObject out = new JSObject();
                    out.put("url", targetUrl);
                    out.put("title", title);
                    out.put("author", author);
                    out.put("duration", formatDuration(dur));
                    out.put("durationSec", dur);
                    out.put("thumbnail", cover);
                    out.put("platformAr", "تيك توك");
                    out.put("platformEn", "TikTok");
                    out.put("engine", "tikwm");
                    out.put("videoOptions", vOpts);
                    out.put("audioOptions", buildAudioOptions(dur, effectiveAudio, MOBILE_CHROME_UA, musicBytes));
                    out.put("fallbackStreamUrl", hdUrl);
                    out.put("fallbackAudioUrl", effectiveAudio);
                    out.put("previewUrl", !sdUrl.isEmpty() ? sdUrl : hdUrl);
                    return out;
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }

            // Tier 2: Direct TikTok HTML (__UNIVERSAL_DATA_FOR_REHYDRATION__) fallback
            PageFetchResult p = fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA, "https://www.tiktok.com/");
            if (p != null && p.html != null && !p.html.isEmpty()) {
                String h = p.html;
                String rawPlay = firstMatch(h,
                    "\"playAddr\"\\s*:\\s*\"([^\"]+)\"",
                    "\"downloadAddr\"\\s*:\\s*\"([^\"]+)\""
                );
                if (rawPlay != null && !rawPlay.isEmpty()) {
                    String cleanPlay = unescapeHtmlAndJson(rawPlay);
                    if (cleanPlay.startsWith("http")) {
                        String rawMusic = firstMatch(h, "\"playUrl\"\\s*:\\s*\"([^\"]+)\"");
                        String cleanMusic = rawMusic != null ? unescapeHtmlAndJson(rawMusic) : "";
                        if (!cleanMusic.startsWith("http")) cleanMusic = "";
                        String title = firstMatch(h, "\"desc\"\\s*:\\s*\"([^\"]+)\"", "<title>([^<]+)</title>");
                        title = title != null ? unescapeHtmlAndJson(title).trim() : "TikTok Video";
                        if (title.isEmpty()) title = "TikTok Video";
                        String author = firstMatch(h, "\"nickname\"\\s*:\\s*\"([^\"]+)\"", "\"uniqueId\"\\s*:\\s*\"([^\"]+)\"");
                        author = author != null ? unescapeHtmlAndJson(author).trim() : "TikTok";
                        String cover = firstMatch(h, "\"cover\"\\s*:\\s*\"([^\"]+)\"", "\"originCover\"\\s*:\\s*\"([^\"]+)\"");
                        cover = cover != null ? unescapeHtmlAndJson(cover) : "";
                        int dur = (int) parseLongSafe(firstMatch(h, "\"duration\"\\s*:\\s*(\\d+)"));
                        long vBytes = probeContentLength(cleanPlay, DESKTOP_CHROME_UA);

                        JSArray vOpts = new JSArray();
                        JSObject bestOpt = new JSObject();
                        bestOpt.put("key", "best");
                        bestOpt.put("labelAr", "أفضل جودة متاحة (MP4)");
                        bestOpt.put("labelEn", "Best Available (MP4)");
                        bestOpt.put("descAr", "MP4 · تيك توك");
                        bestOpt.put("descEn", "MP4 · TikTok");
                        bestOpt.put("sizeText", vBytes > 0 ? formatBytes(vBytes, true) : "—");
                        if (vBytes > 0) bestOpt.put("sizeBytes", vBytes);
                        bestOpt.put("directUrl", cleanPlay);
                        bestOpt.put("userAgent", DESKTOP_CHROME_UA);
                        vOpts.put(bestOpt);

                        String effAud = !cleanMusic.isEmpty() ? cleanMusic : cleanPlay;
                        JSObject out = new JSObject();
                        out.put("url", targetUrl);
                        out.put("title", title.length() > 85 ? title.substring(0, 85) : title);
                        out.put("author", author);
                        out.put("duration", dur > 0 ? formatDuration(dur) : "—");
                        out.put("durationSec", dur);
                        out.put("thumbnail", cover.startsWith("http") ? cover : "");
                        out.put("platformAr", "تيك توك");
                        out.put("platformEn", "TikTok");
                        out.put("engine", "direct");
                        out.put("videoOptions", vOpts);
                        out.put("audioOptions", buildAudioOptions(dur, effAud, DESKTOP_CHROME_UA, 0L));
                        out.put("fallbackStreamUrl", cleanPlay);
                        out.put("fallbackAudioUrl", effAud);
                        out.put("previewUrl", cleanPlay);
                        return out;
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private JSObject resolveTwitter(String targetUrl) {
        String effectiveUrl = targetUrl;
        if (effectiveUrl.toLowerCase(Locale.US).contains("://t.co/")) {
            effectiveUrl = expandShortRedirect(effectiveUrl);
        }
        Matcher m = Pattern.compile("/([^/]+)/status/(\\d+)", Pattern.CASE_INSENSITIVE).matcher(effectiveUrl);
        if (!m.find()) return null;
        String screenName = m.group(1);
        String statusId = m.group(2);

        HttpURLConnection conn = null;
        try {
            conn = openConnectionFollowingRedirects("https://api.fxtwitter.com/" + screenName + "/status/" + statusId, MOBILE_CHROME_UA, 7000, "GET");
            if (conn.getResponseCode() == 200) {
                JSONObject json = new JSONObject(readStreamAsString(conn.getInputStream()));
                JSONObject tweet = json.optJSONObject("tweet");
                if (tweet != null && tweet.has("media")) {
                    JSONObject media = tweet.getJSONObject("media");
                    JSONArray videos = media.optJSONArray("videos");
                    JSONArray photos = media.optJSONArray("photos");

                    JSArray mediaItems = new JSArray();
                    JSArray imageOptions = new JSArray();
                    JSArray vOpts = new JSArray();
                    String firstVideoUrl = "";
                    String firstPhotoUrl = "";
                    String thumb = "";
                    int dur = 0;

                    if (photos != null && photos.length() > 0) {
                        for (int i = 0; i < photos.length(); i++) {
                            JSONObject p = photos.optJSONObject(i);
                            if (p == null) continue;
                            String pUrl = p.optString("url", "");
                            if (!pUrl.startsWith("http")) continue;
                            if (firstPhotoUrl.isEmpty()) firstPhotoUrl = pUrl;
                            if (thumb.isEmpty()) thumb = pUrl;
                            long bytes = i == 0 ? probeContentLength(pUrl, MOBILE_CHROME_UA) : 0L;
                            imageOptions.put(buildImageOption(imageOptions.length(), photos.length(), pUrl, MOBILE_CHROME_UA, bytes));
                            mediaItems.put(buildMediaItem(mediaItems.length(), "image", pUrl, pUrl, MOBILE_CHROME_UA, bytes));
                        }
                    }

                    if (videos != null && videos.length() > 0) {
                        for (int vi = 0; vi < videos.length(); vi++) {
                            JSONObject v = videos.optJSONObject(vi);
                            if (v == null) continue;
                            String bestUrl = v.optString("url", "");
                            JSONArray variants = v.optJSONArray("variants");
                            List<JSONObject> mp4s = new ArrayList<>();
                            if (variants != null) {
                                for (int i = 0; i < variants.length(); i++) {
                                    JSONObject vr = variants.getJSONObject(i);
                                    if ("video/mp4".equals(vr.optString("content_type")) && !vr.optString("url", "").isEmpty()) {
                                        mp4s.add(vr);
                                    }
                                }
                                Collections.sort(mp4s, (a, b) -> Integer.compare(b.optInt("bitrate", 0), a.optInt("bitrate", 0)));
                                if (!mp4s.isEmpty()) bestUrl = mp4s.get(0).optString("url");
                            }
                            if (bestUrl.isEmpty()) continue;

                            String vThumb = v.optString("thumbnail_url", "");
                            if (thumb.isEmpty()) thumb = vThumb;
                            int vDur = v.optInt("duration", 0);
                            if (vi == 0) dur = vDur;
                            long bestBytes = vi == 0 ? probeContentLength(bestUrl, MOBILE_CHROME_UA) : 0L;
                            if (firstVideoUrl.isEmpty()) firstVideoUrl = bestUrl;

                            mediaItems.put(buildMediaItem(mediaItems.length(), "video", bestUrl, vThumb, MOBILE_CHROME_UA, bestBytes));

                            if (vi == 0) {
                                JSObject best = new JSObject();
                                best.put("key", "best");
                                best.put("labelAr", "أفضل جودة متاحة (MP4)");
                                best.put("labelEn", "Best Available Quality (MP4)");
                                best.put("descAr", "MP4 · أعلى دقة");
                                best.put("descEn", "MP4 · Highest Resolution");
                                best.put("sizeText", bestBytes > 0 ? formatBytes(bestBytes, true) : "—");
                                if (bestBytes > 0) best.put("sizeBytes", bestBytes);
                                best.put("directUrl", bestUrl);
                                best.put("userAgent", MOBILE_CHROME_UA);
                                vOpts.put(best);

                                String[] keys = { "720", "480", "360" };
                                for (int i = 0; i < Math.min(3, mp4s.size()); i++) {
                                    JSONObject vr = mp4s.get(i);
                                    String vrUrl = vr.optString("url");
                                    int kbps = Math.round(vr.optInt("bitrate", 0) / 1000f);
                                    long vrBytes = i == 0 && bestBytes > 0 ? bestBytes : probeContentLength(vrUrl, MOBILE_CHROME_UA);
                                    JSObject o = new JSObject();
                                    o.put("key", keys[i]);
                                    o.put("labelAr", i == 0 ? "جودة عالية (HD)" : i == 1 ? "جودة متوسطة" : "حجم أصغر");
                                    o.put("labelEn", i == 0 ? "High Quality (HD)" : i == 1 ? "Medium Quality" : "Compact Size");
                                    o.put("descAr", kbps > 0 ? "MP4 · " + kbps + " kbps" : "MP4");
                                    o.put("descEn", kbps > 0 ? "MP4 · " + kbps + " kbps" : "MP4");
                                    o.put("sizeText", vrBytes > 0 ? formatBytes(vrBytes, true) : "—");
                                    if (vrBytes > 0) o.put("sizeBytes", vrBytes);
                                    o.put("directUrl", vrUrl);
                                    o.put("userAgent", MOBILE_CHROME_UA);
                                    vOpts.put(o);
                                }
                            } else {
                                JSObject extra = new JSObject();
                                extra.put("key", "vid_" + (vi + 1));
                                extra.put("labelAr", "فيديو رقم " + (vi + 1) + " (MP4)");
                                extra.put("labelEn", "Video #" + (vi + 1) + " (MP4)");
                                extra.put("descAr", "MP4 · عنصر متعدد");
                                extra.put("descEn", "MP4 · Carousel Video");
                                extra.put("sizeText", bestBytes > 0 ? formatBytes(bestBytes, true) : "—");
                                extra.put("directUrl", bestUrl);
                                extra.put("userAgent", MOBILE_CHROME_UA);
                                vOpts.put(extra);
                            }
                        }
                    }

                    if (vOpts.length() > 0 || imageOptions.length() > 0) {
                        JSONObject authorObj = tweet.optJSONObject("author");
                        String author = authorObj != null ? authorObj.optString("name", authorObj.optString("screen_name", "X")) : "X";
                        String title = tweet.optString("text", "X Post " + statusId);
                        if (title.trim().isEmpty()) title = "X Post " + statusId;
                        if (title.length() > 85) title = title.substring(0, 85);

                        JSObject out = new JSObject();
                        out.put("url", targetUrl);
                        out.put("title", title);
                        out.put("author", author);
                        out.put("duration", dur > 0 ? formatDuration(dur) : (imageOptions.length() > 1 ? (imageOptions.length() + " صور") : "—"));
                        out.put("durationSec", dur);
                        out.put("thumbnail", thumb);
                        out.put("platformAr", "منصة X");
                        out.put("platformEn", "X Platform");
                        out.put("engine", "fxtwitter");
                        out.put("isPhotoPost", vOpts.length() == 0);
                        out.put("videoOptions", vOpts);
                        out.put("audioOptions", !firstVideoUrl.isEmpty() ? buildAudioOptions(dur, firstVideoUrl, MOBILE_CHROME_UA, 0L) : new JSArray());
                        out.put("imageOptions", imageOptions);
                        out.put("mediaItems", mediaItems);
                        out.put("fallbackStreamUrl", !firstVideoUrl.isEmpty() ? firstVideoUrl : firstPhotoUrl);
                        out.put("fallbackAudioUrl", firstVideoUrl);
                        if (!firstVideoUrl.isEmpty()) out.put("previewUrl", firstVideoUrl);
                        return out;
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }

        // Tier 2: api.vxtwitter.com fallback (supports mixed videos + photos)
        HttpURLConnection vxConn = null;
        try {
            vxConn = openConnectionFollowingRedirects("https://api.vxtwitter.com/" + screenName + "/status/" + statusId, MOBILE_CHROME_UA, 7000, "GET");
            if (vxConn.getResponseCode() == 200) {
                JSONObject vx = new JSONObject(readStreamAsString(vxConn.getInputStream()));
                JSONArray medExt = vx.optJSONArray("media_extended");
                JSArray mediaItems = new JSArray();
                JSArray imageOptions = new JSArray();
                JSArray vOpts = new JSArray();
                String firstVid = "";
                String firstPhoto = "";
                String thumb = "";
                int dur = 0;

                if (medExt != null) {
                    int photoCount = 0;
                    for (int i = 0; i < medExt.length(); i++) {
                        JSONObject it = medExt.optJSONObject(i);
                        if (it != null && "image".equals(it.optString("type"))) photoCount++;
                    }
                    int vidIdx = 0;
                    for (int i = 0; i < medExt.length(); i++) {
                        JSONObject item = medExt.optJSONObject(i);
                        if (item == null) continue;
                        String type = item.optString("type", "");
                        String mUrl = item.optString("url", "");
                        if (mUrl.isEmpty()) continue;
                        if (("video".equals(type) || "gif".equals(type) || mUrl.contains(".mp4"))) {
                            int vDur = (int) Math.round(item.optDouble("duration_millis", 0.0) / 1000.0);
                            if (vidIdx == 0) dur = vDur;
                            String vThumb = item.optString("thumbnail_url", "");
                            if (thumb.isEmpty()) thumb = vThumb;
                            long bytes = vidIdx == 0 ? probeContentLength(mUrl, MOBILE_CHROME_UA) : 0L;
                            if (firstVid.isEmpty()) firstVid = mUrl;
                            mediaItems.put(buildMediaItem(mediaItems.length(), "video", mUrl, vThumb, MOBILE_CHROME_UA, bytes));
                            JSObject opt = new JSObject();
                            opt.put("key", vidIdx == 0 ? "best" : ("vid_" + (vidIdx + 1)));
                            opt.put("labelAr", vidIdx == 0 ? "أفضل جودة متاحة (MP4)" : ("فيديو رقم " + (vidIdx + 1)));
                            opt.put("labelEn", vidIdx == 0 ? "Best Available Quality (MP4)" : ("Video #" + (vidIdx + 1)));
                            opt.put("descAr", "MP4 · منصة X");
                            opt.put("descEn", "MP4 · X Platform");
                            opt.put("sizeText", bytes > 0 ? formatBytes(bytes, true) : "—");
                            if (bytes > 0) opt.put("sizeBytes", bytes);
                            opt.put("directUrl", mUrl);
                            opt.put("userAgent", MOBILE_CHROME_UA);
                            vOpts.put(opt);
                            vidIdx++;
                        } else if ("image".equals(type)) {
                            if (firstPhoto.isEmpty()) firstPhoto = mUrl;
                            if (thumb.isEmpty()) thumb = mUrl;
                            long bytes = imageOptions.length() == 0 ? probeContentLength(mUrl, MOBILE_CHROME_UA) : 0L;
                            imageOptions.put(buildImageOption(imageOptions.length(), Math.max(1, photoCount), mUrl, MOBILE_CHROME_UA, bytes));
                            mediaItems.put(buildMediaItem(mediaItems.length(), "image", mUrl, mUrl, MOBILE_CHROME_UA, bytes));
                        }
                    }
                }

                if (vOpts.length() > 0 || imageOptions.length() > 0) {
                    String title = vx.optString("text", "X Post " + statusId);
                    if (title.length() > 85) title = title.substring(0, 85);
                    String author = vx.optString("user_name", vx.optString("user_screen_name", "X"));
                    JSObject out = new JSObject();
                    out.put("url", targetUrl);
                    out.put("title", title);
                    out.put("author", author);
                    out.put("duration", dur > 0 ? formatDuration(dur) : "—");
                    out.put("durationSec", dur);
                    out.put("thumbnail", thumb);
                    out.put("platformAr", "منصة X");
                    out.put("platformEn", "X Platform");
                    out.put("engine", "vxtwitter");
                    out.put("isPhotoPost", vOpts.length() == 0);
                    out.put("videoOptions", vOpts);
                    out.put("audioOptions", !firstVid.isEmpty() ? buildAudioOptions(dur, firstVid, MOBILE_CHROME_UA, 0L) : new JSArray());
                    out.put("imageOptions", imageOptions);
                    out.put("mediaItems", mediaItems);
                    out.put("fallbackStreamUrl", !firstVid.isEmpty() ? firstVid : firstPhoto);
                    out.put("fallbackAudioUrl", firstVid);
                    if (!firstVid.isEmpty()) out.put("previewUrl", firstVid);
                    return out;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (vxConn != null) vxConn.disconnect();
        }
        return null;
    }

    private static class PageFetchResult {
        final String html;
        final String finalUrl;
        final String loginNextUrl;
        PageFetchResult(String html, String finalUrl, String loginNextUrl) {
            this.html = html;
            this.finalUrl = finalUrl;
            this.loginNextUrl = loginNextUrl;
        }
    }

    private static String unwrapFacebookLoginNext(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return null;
        try {
            URL u = new URL(rawUrl);
            String host = u.getHost().toLowerCase(Locale.US);
            if ((host.endsWith("facebook.com") || host.endsWith("instagram.com")
                || host.endsWith("threads.net") || host.endsWith("threads.com")) && u.getPath().contains("/login")) {
                String q = u.getQuery();
                if (q != null) {
                    for (String p : q.split("&")) {
                        if (p.startsWith("next=")) {
                            String decoded = URLDecoder.decode(p.substring(5), "UTF-8");
                            if (decoded.startsWith("http")) return decoded;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private PageFetchResult fetchHtmlWithCookies(String targetUrl, String ua, String referer) {
        Map<String, String> cookies = new LinkedHashMap<>();
        String current = targetUrl;
        String loginNextUrl = null;
        for (int hop = 0; hop < 8; hop++) {
            String unwrappedHere = unwrapFacebookLoginNext(current);
            if (unwrappedHere != null) loginNextUrl = unwrappedHere;

            HttpURLConnection conn = null;
            try {
                URL u = new URL(current);
                conn = (HttpURLConnection) u.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty("User-Agent", ua);
                conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8");
                conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9,ar;q=0.8");
                conn.setRequestProperty("Sec-Fetch-Dest", "document");
                conn.setRequestProperty("Sec-Fetch-Mode", "navigate");
                conn.setRequestProperty("Sec-Fetch-Site", referer != null ? "same-origin" : "none");
                conn.setRequestProperty("Sec-Fetch-User", "?1");
                conn.setRequestProperty("Upgrade-Insecure-Requests", "1");
                if (referer != null && !referer.isEmpty()) {
                    conn.setRequestProperty("Referer", referer);
                }
                if (!cookies.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    for (Map.Entry<String, String> e : cookies.entrySet()) {
                        if (sb.length() > 0) sb.append("; ");
                        sb.append(e.getKey()).append("=").append(e.getValue());
                    }
                    conn.setRequestProperty("Cookie", sb.toString());
                }

                Map<String, List<String>> hdrs = conn.getHeaderFields();
                if (hdrs != null) {
                    for (Map.Entry<String, List<String>> entry : hdrs.entrySet()) {
                        if (entry.getKey() != null && entry.getKey().equalsIgnoreCase("Set-Cookie") && entry.getValue() != null) {
                            for (String sc : entry.getValue()) {
                                String pair = sc.split(";")[0].trim();
                                int eq = pair.indexOf('=');
                                if (eq > 0) {
                                    cookies.put(pair.substring(0, eq), pair.substring(eq + 1));
                                }
                            }
                        }
                    }
                }

                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (loc == null || loc.isEmpty()) break;
                    String nextHop = new URL(u, loc).toString();
                    String nextU = unwrapFacebookLoginNext(nextHop);
                    if (nextU != null) loginNextUrl = nextU;
                    current = nextHop;
                    continue;
                }
                if (code < 200 || code >= 300) {
                    return loginNextUrl != null ? new PageFetchResult("", current, loginNextUrl) : null;
                }
                String body = readStreamAsString(conn.getInputStream());
                return new PageFetchResult(body, current, loginNextUrl);
            } catch (Exception ignored) {
                return loginNextUrl != null ? new PageFetchResult("", current, loginNextUrl) : null;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return loginNextUrl != null ? new PageFetchResult("", current, loginNextUrl) : null;
    }

    private static class DashParsed {
        String videoUrl = "";
        String audioUrl = "";
        int durationSec = 0;
    }

    private static String extractJsonStringAfterKeys(String text, String... keys) {
        if (text == null || text.isEmpty()) return "";
        for (String key : keys) {
            String token = "\"" + key + "\"";
            int fromIdx = 0;
            while (fromIdx < text.length()) {
                int idx = text.indexOf(token, fromIdx);
                if (idx < 0) break;
                int pos = idx + token.length();
                while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
                if (pos < text.length() && text.charAt(pos) == ':') {
                    pos++;
                    while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
                    if (pos < text.length() && text.charAt(pos) == '"') {
                        pos++;
                        StringBuilder out = new StringBuilder();
                        boolean escaped = false;
                        while (pos < text.length()) {
                            char c = text.charAt(pos++);
                            if (escaped) {
                                if (c == 'n') out.append('\n');
                                else if (c == 'r') out.append('\r');
                                else if (c == 't') out.append('\t');
                                else if (c == 'u' && pos + 4 <= text.length()) {
                                    String hex = text.substring(pos, pos + 4);
                                    try {
                                        out.append((char) Integer.parseInt(hex, 16));
                                        pos += 4;
                                    } catch (Exception ex) {
                                        out.append("\\u");
                                    }
                                } else {
                                    out.append(c);
                                }
                                escaped = false;
                            } else if (c == '\\') {
                                escaped = true;
                            } else if (c == '"') {
                                String val = out.toString();
                                if (!val.isEmpty()) return val;
                                break;
                            } else {
                                out.append(c);
                            }
                        }
                    }
                }
                fromIdx = idx + token.length();
            }
        }
        return "";
    }

    private DashParsed parseFacebookDashManifest(String html) {
        DashParsed result = new DashParsed();
        String xml = extractJsonStringAfterKeys(html, "dash_manifest", "video_dash_manifest", "dash_manifest_xml_string", "manifest_xml");
        if (!xml.isEmpty()) {
            xml = unescapeHtmlAndJson(xml).replace("\\n", "\n");
        } else if ((html.contains("<MPD") || html.contains("\\u003CMPD")) && (html.contains("<BaseURL>") || html.contains("BaseURL"))) {
            xml = unescapeHtmlAndJson(html);
        }

        if (xml.isEmpty() || !xml.contains("<BaseURL>")) {
            String dashUrlRaw = firstMatch(html, "\"dash_manifest_url\"\\s*:\\s*\"([^\"]+)\"");
            if (dashUrlRaw != null && !dashUrlRaw.isEmpty()) {
                String dashUrl = unescapeHtmlAndJson(dashUrlRaw);
                if (dashUrl.startsWith("http")) {
                    PageFetchResult mpdRes = fetchHtmlWithCookies(dashUrl, DESKTOP_CHROME_UA, "https://www.facebook.com/");
                    if (mpdRes != null && mpdRes.html != null && mpdRes.html.contains("<BaseURL>")) {
                        xml = unescapeHtmlAndJson(mpdRes.html);
                    }
                }
            }
        }

        if (xml.isEmpty() || !xml.contains("<BaseURL>")) return result;

        Matcher durM = Pattern.compile("mediaPresentationDuration=\"PT(?:(\\d+)H)?(?:(\\d+)M)?([\\d.]+)S\"", Pattern.CASE_INSENSITIVE).matcher(xml);
        if (durM.find()) {
            try {
                int h = durM.group(1) != null ? Integer.parseInt(durM.group(1)) : 0;
                int m = durM.group(2) != null ? Integer.parseInt(durM.group(2)) : 0;
                double s = Double.parseDouble(durM.group(3));
                result.durationSec = (int) Math.round(h * 3600 + m * 60 + s);
            } catch (Exception ignored) {}
        }

        String bestAvcVideo = "";
        long bestAvcScore = -1;
        String bestAnyVideo = "";
        long bestAnyScore = -1;
        String bestAudio = "";
        long bestAudioScore = -1;

        Matcher asetM = Pattern.compile("<AdaptationSet\\b([^>]*)>([\\s\\S]*?)</AdaptationSet>", Pattern.CASE_INSENSITIVE).matcher(xml);
        while (asetM.find()) {
            String asetAttrs = asetM.group(1) != null ? asetM.group(1) : "";
            String asetBody = asetM.group(2) != null ? asetM.group(2) : "";
            boolean isAudioSet = asetAttrs.toLowerCase(Locale.US).contains("contenttype=\"audio\"") || asetAttrs.toLowerCase(Locale.US).contains("mimetype=\"audio/");
            boolean isVideoSet = asetAttrs.toLowerCase(Locale.US).contains("contenttype=\"video\"") || asetAttrs.toLowerCase(Locale.US).contains("mimetype=\"video/");

            Matcher repM = Pattern.compile("<Representation\\b([^>]*)>([\\s\\S]*?)</Representation>", Pattern.CASE_INSENSITIVE).matcher(asetBody);
            while (repM.find()) {
                String repAttrs = repM.group(1) != null ? repM.group(1) : "";
                String repBody = repM.group(2) != null ? repM.group(2) : "";
                String baseRaw = firstMatch(repBody, "<BaseURL>([^<]+)</BaseURL>");
                if (baseRaw == null) continue;
                String baseUrl = unescapeHtmlAndJson(baseRaw);
                if (!baseUrl.startsWith("http")) continue;

                long bw = parseLongSafe(firstMatch(repAttrs, "bandwidth=[\"'](\\d+)[\"']"));
                long height = parseLongSafe(firstMatch(repAttrs, "height=[\"'](\\d+)[\"']"));
                String codecs = firstMatch(repAttrs, "codecs=[\"']([^\"']+)[\"']");
                if (codecs == null) codecs = "";
                String mime = firstMatch(repAttrs, "mimeType=[\"']([^\"']+)[\"']");
                if (mime == null) mime = "";
                String cl = codecs.toLowerCase(Locale.US);
                String ml = mime.toLowerCase(Locale.US);

                boolean repAudio = isAudioSet || ml.contains("audio/") || cl.contains("mp4a") || cl.contains("opus");
                boolean repVideo = isVideoSet || ml.contains("video/") || cl.contains("avc1") || cl.contains("av01") || cl.contains("vp9") || cl.contains("vp09") || cl.contains("hev1");

                if (repAudio && !repVideo) {
                    String asetLower = (asetAttrs + " " + asetBody).toLowerCase(Locale.US);
                    long roleBonus = 0L;
                    if (asetLower.contains("value=\"main\"") || asetLower.contains("original")) {
                        roleBonus = 100_000_000L;
                    } else if (asetLower.contains("value=\"dub\"") || asetLower.contains("dubbed") || asetLower.contains("auto-dub")) {
                        roleBonus = -100_000_000L;
                    } else if (asetLower.contains("value=\"description\"") || asetLower.contains("value=\"commentary\"")) {
                        roleBonus = -50_000_000L;
                    }
                    long aScore = roleBonus + (cl.contains("mp4a") ? 10_000_000L : 0L) + Math.min(bw, 9_999_999L);
                    if (aScore > bestAudioScore) {
                        bestAudioScore = aScore;
                        bestAudio = baseUrl;
                    }
                } else if (repVideo) {
                    long fps = 0L;
                    String frStr = firstMatch(repAttrs, "frameRate=[\"']([\\d./]+)[\"']");
                    if (frStr != null && !frStr.isEmpty()) {
                        try {
                            if (frStr.contains("/")) {
                                String[] p = frStr.split("/");
                                double num = Double.parseDouble(p[0]);
                                double den = Double.parseDouble(p[1]);
                                if (den > 0) fps = Math.round(num / den);
                            } else {
                                fps = Math.round(Double.parseDouble(frStr));
                            }
                        } catch (Exception ignored) {}
                    }
                    long vScore = height * 100_000_000L + fps * 1_000_000L + bw;
                    if (cl.contains("avc1") && vScore > bestAvcScore) {
                        bestAvcScore = vScore;
                        bestAvcVideo = baseUrl;
                    }
                    if (vScore > bestAnyScore) {
                        bestAnyScore = vScore;
                        bestAnyVideo = baseUrl;
                    }
                }
            }
        }

        result.videoUrl = !bestAvcVideo.isEmpty() ? bestAvcVideo : bestAnyVideo;
        result.audioUrl = bestAudio;
        return result;
    }

    private JSObject extractFacebookMedia(String html, String originalUrl) throws Exception {
        String hdRaw = firstMatch(html,
            "\"browser_native_hd_url\"\\s*:\\s*\"([^\"]+)\"",
            "\"playable_url_quality_hd\"\\s*:\\s*\"([^\"]+)\"",
            "\"hd_src_no_ratelimit\"\\s*:\\s*\"([^\"]+)\"",
            "\"hd_src\"\\s*:\\s*\"([^\"]+)\""
        );
        String sdRaw = firstMatch(html,
            "\"browser_native_sd_url\"\\s*:\\s*\"([^\"]+)\"",
            "\"playable_url\"\\s*:\\s*\"([^\"]+)\"",
            "\"sd_src_no_ratelimit\"\\s*:\\s*\"([^\"]+)\"",
            "\"sd_src\"\\s*:\\s*\"([^\"]+)\"",
            "<meta[^>]+property=[\"']og:video(?::secure_url)?[\"'][^>]+content=[\"']([^\"']+)[\"']",
            "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:video(?::secure_url)?[\"']"
        );

        String hdUrl = hdRaw != null ? unescapeHtmlAndJson(hdRaw) : "";
        if (!hdUrl.startsWith("http")) hdUrl = "";
        String sdUrl = sdRaw != null ? unescapeHtmlAndJson(sdRaw) : "";
        if (!sdUrl.startsWith("http")) sdUrl = "";

        if (hdUrl.isEmpty() || sdUrl.isEmpty()) {
            Matcher pm = Pattern.compile("\"progressive_url\"\\s*:\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE).matcher(html);
            while (pm.find()) {
                String cand = unescapeHtmlAndJson(pm.group(1));
                if (!cand.startsWith("http")) continue;
                int s = Math.max(0, pm.start() - 260);
                int e = Math.min(html.length(), pm.end() + 260);
                String ctx = html.substring(s, e);
                if (Pattern.compile("\"quality\"\\s*:\\s*\"HD\"", Pattern.CASE_INSENSITIVE).matcher(ctx).find()) {
                    if (hdUrl.isEmpty()) hdUrl = cand;
                } else if (sdUrl.isEmpty()) {
                    sdUrl = cand;
                }
            }
        }

        if (hdUrl.isEmpty() && sdUrl.isEmpty()) {
            String redirSrc = firstMatch(html, "/video_redirect/\\?src=([^\"'&<>\\s]+)");
            if (redirSrc != null && !redirSrc.isEmpty()) {
                try {
                    String dec = URLDecoder.decode(unescapeHtmlAndJson(redirSrc), "UTF-8");
                    if (dec.startsWith("http")) sdUrl = dec;
                } catch (Exception ignored) {}
            }
        }

        DashParsed dash = parseFacebookDashManifest(html);
        String audioUrl = "";
        if (hdUrl.isEmpty() && sdUrl.isEmpty() && !dash.videoUrl.isEmpty()) {
            sdUrl = dash.videoUrl;
            audioUrl = dash.audioUrl;
        }

        // JSON DASH representations fallback when neither progressive nor MPD XML matched
        if (hdUrl.isEmpty() && sdUrl.isEmpty() && html.contains("\"base_url\"")) {
            Matcher rm = Pattern.compile("\"base_url\"\\s*:\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE).matcher(html);
            String bestJVid = "";
            long bestJVScore = -1;
            String bestJAud = "";
            long bestJAScore = -1;
            while (rm.find()) {
                String base = unescapeHtmlAndJson(rm.group(1));
                if (!base.startsWith("http")) continue;
                int s = Math.max(0, rm.start() - 280);
                int e = Math.min(html.length(), rm.end() + 280);
                String ctx = html.substring(s, e).toLowerCase(Locale.US);
                long bw = parseLongSafe(firstMatch(ctx, "\"bandwidth\"\\s*:\\s*(\\d+)"));
                long h = parseLongSafe(firstMatch(ctx, "\"height\"\\s*:\\s*(\\d+)"));
                if (ctx.contains("audio/")) {
                    long score = (ctx.contains("mp4a") ? 10_000_000L : 0L) + bw;
                    if (score > bestJAScore) {
                        bestJAScore = score;
                        bestJAud = base;
                    }
                } else if (ctx.contains("video/") || h > 0) {
                    long score = h * 100_000L + (ctx.contains("avc1") ? 1_000_000_000L : 0L) + bw;
                    if (score > bestJVScore) {
                        bestJVScore = score;
                        bestJVid = base;
                    }
                }
            }
            if (!bestJVid.isEmpty()) {
                sdUrl = bestJVid;
                audioUrl = bestJAud;
            }
        }

        List<String> fbImages = extractFacebookPhotos(html);
        if (hdUrl.isEmpty() && sdUrl.isEmpty() && fbImages.isEmpty()) return null;

        String bestStream = !hdUrl.isEmpty() ? hdUrl : (!sdUrl.isEmpty() ? sdUrl : fbImages.get(0));
        String sdStream = !sdUrl.isEmpty() ? sdUrl : bestStream;

        int durSec = 0;
        String msDur = firstMatch(html, "\"playable_duration_in_ms\"\\s*:\\s*(\\d+)");
        if (msDur != null) {
            durSec = (int) Math.round(parseLongSafe(msDur) / 1000.0);
        }
        if (durSec <= 0) durSec = dash.durationSec;

        String title = firstMatch(html,
            "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
            "<meta[^>]+name=[\"']twitter:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
            "<title>([^<]+)</title>"
        );
        if (title != null) {
            title = unescapeHtmlAndJson(title).replaceAll("\\s*\\|\\s*Facebook$", "").trim();
        }
        if (title == null || title.isEmpty() || title.equalsIgnoreCase("Facebook")) {
            title = (!hdUrl.isEmpty() || !sdUrl.isEmpty()) ? "Facebook Video" : "Facebook Post";
        }

        String thumb = firstMatch(html,
            "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']",
            "\"preferred_thumbnail\"\\s*:\\s*\\{[^}]*\"image\"\\s*:\\s*\\{\\s*\"uri\"\\s*:\\s*\"([^\"]+)\""
        );
        thumb = thumb != null ? unescapeHtmlAndJson(thumb) : "";
        if (thumb.isEmpty() && !fbImages.isEmpty()) thumb = fbImages.get(0);

        long hdBytes = !hdUrl.isEmpty() ? probeContentLength(hdUrl, DESKTOP_CHROME_UA) : 0L;
        long sdBytes = !sdUrl.isEmpty() && !sdUrl.equals(hdUrl) ? probeContentLength(sdUrl, DESKTOP_CHROME_UA) : hdBytes;

        JSArray vOpts = new JSArray();
        JSArray mediaItems = new JSArray();
        JSArray imageOptions = new JSArray();

        if (!hdUrl.isEmpty()) {
            JSObject opt = new JSObject();
            opt.put("key", "best");
            opt.put("labelAr", "جودة عالية (HD · MP4)");
            opt.put("labelEn", "High Quality (HD · MP4)");
            opt.put("descAr", "MP4 · أعلى دقة من فيسبوك");
            opt.put("descEn", "MP4 · Facebook HD");
            opt.put("sizeText", hdBytes > 0 ? formatBytes(hdBytes, true) : "—");
            if (hdBytes > 0) opt.put("sizeBytes", hdBytes);
            opt.put("directUrl", hdUrl);
            if (!audioUrl.isEmpty()) opt.put("audioUrl", audioUrl);
            opt.put("userAgent", DESKTOP_CHROME_UA);
            vOpts.put(opt);
            mediaItems.put(buildMediaItem(mediaItems.length(), "video", hdUrl, thumb, DESKTOP_CHROME_UA, hdBytes));
        }
        if (!sdUrl.isEmpty() && !sdUrl.equals(hdUrl)) {
            JSObject opt = new JSObject();
            opt.put("key", !hdUrl.isEmpty() ? "480" : "best");
            opt.put("labelAr", !hdUrl.isEmpty() ? "جودة قياسية (SD · MP4)" : "أفضل جودة متاحة (MP4)");
            opt.put("labelEn", !hdUrl.isEmpty() ? "Standard Quality (SD · MP4)" : "Best Available (MP4)");
            opt.put("descAr", !hdUrl.isEmpty() ? "MP4 · حجم أقل" : "MP4 · حفظ مباشر");
            opt.put("descEn", !hdUrl.isEmpty() ? "MP4 · Compact Size" : "MP4 · Direct Save");
            opt.put("sizeText", sdBytes > 0 ? formatBytes(sdBytes, true) : "—");
            if (sdBytes > 0) opt.put("sizeBytes", sdBytes);
            opt.put("directUrl", sdUrl);
            if (!audioUrl.isEmpty()) opt.put("audioUrl", audioUrl);
            opt.put("userAgent", DESKTOP_CHROME_UA);
            vOpts.put(opt);
            if (hdUrl.isEmpty()) {
                mediaItems.put(buildMediaItem(mediaItems.length(), "video", sdUrl, thumb, DESKTOP_CHROME_UA, sdBytes));
            }
        }

        if (vOpts.length() == 0) {
            for (int i = 0; i < fbImages.size(); i++) {
                String imgU = fbImages.get(i);
                long iBytes = i == 0 ? probeContentLength(imgU, DESKTOP_CHROME_UA) : 0L;
                imageOptions.put(buildImageOption(i, fbImages.size(), imgU, DESKTOP_CHROME_UA, iBytes));
                mediaItems.put(buildMediaItem(mediaItems.length(), "image", imgU, imgU, DESKTOP_CHROME_UA, iBytes));
            }
        }

        String effAudio = !audioUrl.isEmpty() ? audioUrl : ((!hdUrl.isEmpty() || !sdUrl.isEmpty()) ? sdStream : "");
        JSObject out = new JSObject();
        out.put("url", originalUrl);
        out.put("title", title.length() > 85 ? title.substring(0, 85) : title);
        out.put("author", "Facebook");
        out.put("duration", durSec > 0 ? formatDuration(durSec) : (imageOptions.length() > 1 ? (imageOptions.length() + " صور") : "—"));
        out.put("durationSec", durSec);
        out.put("thumbnail", thumb.startsWith("http") ? thumb : "");
        out.put("platformAr", "فيسبوك");
        out.put("platformEn", "Facebook");
        out.put("engine", "direct");
        out.put("isPhotoPost", vOpts.length() == 0);
        out.put("videoOptions", vOpts);
        out.put("audioOptions", !effAudio.isEmpty() ? buildAudioOptions(durSec, effAudio, DESKTOP_CHROME_UA, 0L) : new JSArray());
        out.put("imageOptions", imageOptions);
        out.put("mediaItems", mediaItems);
        out.put("fallbackStreamUrl", bestStream);
        out.put("fallbackAudioUrl", effAudio);
        if (vOpts.length() > 0) out.put("previewUrl", sdStream);
        return out;
    }

    private List<String> extractFacebookPhotos(String html) {
        List<String> list = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher pm = Pattern.compile("\"(?:photo_image|viewer_image)\"\\s*:\\s*\\{[^}]*\"uri\"\\s*:\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE).matcher(html);
        while (pm.find() && list.size() < 10) {
            String u = unescapeHtmlAndJson(pm.group(1));
            if (isValidFacebookPhotoUrl(u) && seen.add(u)) list.add(u);
        }
        if (list.isEmpty()) {
            Matcher om = Pattern.compile("<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE).matcher(html);
            if (om.find()) {
                String u = unescapeHtmlAndJson(om.group(1));
                if (isValidFacebookPhotoUrl(u) && seen.add(u)) list.add(u);
            }
        }
        return list;
    }

    private static boolean isValidFacebookPhotoUrl(String u) {
        if (u == null || !u.startsWith("http")) return false;
        String lower = u.toLowerCase(Locale.US);
        return !lower.contains("rsrc.php")
            && !lower.contains("static.xx.fbcdn")
            && !lower.contains("emoji")
            && !lower.contains("/p50x50/")
            && !lower.contains("/s100x100/")
            && !lower.contains("safe_image.php");
    }

    private void enqueueFacebookDiscoveredUrl(
        String rawUrl,
        List<String[]> queue,
        Set<String> discoveredIds
    ) {
        if (rawUrl == null || rawUrl.isEmpty() || rawUrl.contains("/login")) return;
        try {
            if (!rawUrl.contains("plugins/video.php") &&
                Pattern.compile("/(?:reel|videos|watch)", Pattern.CASE_INSENSITIVE).matcher(rawUrl).find()) {
                String plug = "https://www.facebook.com/plugins/video.php?href=" + URLEncoder.encode(rawUrl, "UTF-8") + "&show_text=0&width=560";
                queue.add(new String[] { plug, DESKTOP_CHROME_UA });
                queue.add(new String[] { plug, FB_EXTERNAL_HIT_UA });
            }
            Matcher idM = Pattern.compile("(?:\\/(?:videos?|reel|reels|stories)\\/|story_fbid=|watch\\/?\\?v=)(\\d{8,})", Pattern.CASE_INSENSITIVE).matcher(rawUrl);
            if (idM.find()) {
                String vidId = idM.group(1);
                if (discoveredIds.add(vidId)) {
                    String watchPlug = "https://www.facebook.com/plugins/video.php?href=" + URLEncoder.encode("https://www.facebook.com/watch/?v=" + vidId, "UTF-8") + "&show_text=0&width=560";
                    queue.add(new String[] { watchPlug, DESKTOP_CHROME_UA });
                    queue.add(new String[] { "https://www.facebook.com/watch/?v=" + vidId, FB_EXTERNAL_HIT_UA });
                    queue.add(new String[] { "https://www.facebook.com/watch/?v=" + vidId, DESKTOP_CHROME_UA });
                    queue.add(new String[] { "https://www.facebook.com/reel/" + vidId, FB_EXTERNAL_HIT_UA });
                    queue.add(new String[] { "https://mbasic.facebook.com/watch/?v=" + vidId, MOBILE_CHROME_UA });
                }
            }
        } catch (Exception ignored) {}
    }

    private JSObject resolveFacebook(String targetUrl) {
        try {
            List<String[]> candidates = new ArrayList<>();
            List<String> discoveredUrls = new ArrayList<>();
            Set<String> discoveredIds = new HashSet<>();
            discoveredUrls.add(targetUrl);
            String canonical = targetUrl;

            PageFetchResult p1 = fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA, null);
            if (p1 != null) {
                if (p1.loginNextUrl != null && !p1.loginNextUrl.isEmpty()) {
                    discoveredUrls.add(p1.loginNextUrl);
                    canonical = p1.loginNextUrl;
                } else if (p1.finalUrl != null && !p1.finalUrl.isEmpty()) {
                    discoveredUrls.add(p1.finalUrl);
                    canonical = p1.finalUrl;
                }

                if (p1.html != null && !p1.html.isEmpty()) {
                    JSObject found1 = extractFacebookMedia(p1.html, targetUrl);
                    if (found1 != null) return found1;

                    String ogUrl = firstMatch(p1.html,
                        "<meta[^>]+property=[\"']og:url[\"'][^>]+content=[\"']([^\"']+)[\"']",
                        "<link[^>]+rel=[\"']canonical[\"'][^>]+href=[\"']([^\"']+)[\"']",
                        "<meta[^>]+http-equiv=[\"']refresh[\"'][^>]+content=[\"'][^\"']*url=([^\"'\\s>]+)"
                    );
                    if (ogUrl != null) {
                        String cu = unescapeHtmlAndJson(ogUrl);
                        if (cu.startsWith("http") && !cu.contains("/login")) {
                            discoveredUrls.add(cu);
                            if (canonical.equals(targetUrl) || canonical.contains("/share/") || canonical.contains("/login")) {
                                canonical = cu;
                            }
                        }
                    }

                    String bodyVid = firstMatch(p1.html,
                        "\"(?:video_id|story_fbid|shareable_id)\"\\s*:\\s*\"(\\d{8,})\"",
                        "facebook\\.com(?:\\\\)?/(?:reel|videos)(?:\\\\)?/(\\d{8,})"
                    );
                    if (bodyVid != null && !bodyVid.isEmpty()) {
                        discoveredUrls.add("https://www.facebook.com/watch/?v=" + bodyVid);
                        discoveredUrls.add("https://www.facebook.com/reel/" + bodyVid);
                    }
                }
            }

            String bestNonLogin = null;
            for (String u : discoveredUrls) {
                if (!u.contains("/login") && Pattern.compile("/(?:reel|videos|watch)", Pattern.CASE_INSENSITIVE).matcher(u).find()) {
                    bestNonLogin = u;
                    break;
                }
            }
            if (bestNonLogin == null) {
                bestNonLogin = canonical.contains("/login") ? targetUrl : canonical;
            }

            for (String u : new ArrayList<>(discoveredUrls)) {
                enqueueFacebookDiscoveredUrl(u, candidates, discoveredIds);
            }

            candidates.add(new String[] { bestNonLogin, FB_EXTERNAL_HIT_UA });
            if (!bestNonLogin.equals(targetUrl)) {
                candidates.add(new String[] { targetUrl, FB_EXTERNAL_HIT_UA });
                candidates.add(new String[] { bestNonLogin, DESKTOP_CHROME_UA });
            }

            try {
                URL cu = new URL(bestNonLogin);
                if (!cu.getHost().startsWith("mbasic.")) {
                    candidates.add(new String[] { bestNonLogin.replaceFirst("://[^/]+", "://mbasic.facebook.com"), MOBILE_CHROME_UA });
                }
            } catch (Exception ignored) {}

            Set<String> visited = new HashSet<>();
            for (int idx = 0; idx < candidates.size() && idx < 20; idx++) {
                String[] cand = candidates.get(idx);
                String key = cand[1] + "::" + cand[0];
                if (visited.contains(key)) continue;
                visited.add(key);
                PageFetchResult res = fetchHtmlWithCookies(cand[0], cand[1], "https://www.facebook.com/");
                if (res != null) {
                    if (res.loginNextUrl != null && !res.loginNextUrl.isEmpty()) {
                        enqueueFacebookDiscoveredUrl(res.loginNextUrl, candidates, discoveredIds);
                    }
                    if (res.finalUrl != null && !res.finalUrl.isEmpty()) {
                        enqueueFacebookDiscoveredUrl(res.finalUrl, candidates, discoveredIds);
                    }
                    if (res.html != null && !res.html.isEmpty()) {
                        JSObject found = extractFacebookMedia(res.html, targetUrl);
                        if (found != null) return found;

                        String bodyVid2 = firstMatch(res.html,
                            "\"(?:video_id|story_fbid|shareable_id)\"\\s*:\\s*\"(\\d{8,})\"",
                            "facebook\\.com(?:\\\\)?/(?:reel|videos)(?:\\\\)?/(\\d{8,})"
                        );
                        if (bodyVid2 != null && !bodyVid2.isEmpty()) {
                            enqueueFacebookDiscoveredUrl("https://www.facebook.com/watch/?v=" + bodyVid2, candidates, discoveredIds);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private JSObject resolveInstagram(String targetUrl) {
        try {
            PageFetchResult p1 = fetchHtmlWithCookies(targetUrl, DESKTOP_CHROME_UA, null);
            String finalUrl = (p1 != null && p1.loginNextUrl != null && !p1.loginNextUrl.isEmpty())
                ? p1.loginNextUrl
                : (p1 != null && p1.finalUrl != null ? p1.finalUrl : targetUrl);
            List<String> htmls = new ArrayList<>();
            if (p1 != null && p1.html != null && !p1.html.isEmpty()) htmls.add(p1.html);

            String decodedFinal = finalUrl;
            try { decodedFinal = URLDecoder.decode(finalUrl, "UTF-8"); } catch (Exception ignored) {}
            String decodedTarget = targetUrl;
            try { decodedTarget = URLDecoder.decode(targetUrl, "UTF-8"); } catch (Exception ignored) {}

            Matcher igM = Pattern.compile("/(reel|reels|p|tv)/([A-Za-z0-9_-]+)").matcher(decodedFinal);
            boolean hasIgMatch = igM.find();
            if (!hasIgMatch) {
                igM = Pattern.compile("/(reel|reels|p|tv)/([A-Za-z0-9_-]+)").matcher(decodedTarget);
                hasIgMatch = igM.find();
            }
            String igKind = hasIgMatch ? igM.group(1) : null;
            String igCode = hasIgMatch ? igM.group(2) : null;

            if (igKind != null && igCode != null) {
                String[] embedUrls = {
                    "https://www.instagram.com/" + igKind + "/" + igCode + "/embed/captioned/",
                    "https://www.instagram.com/" + igKind + "/" + igCode + "/embed/"
                };
                String[] embedUas = { DESKTOP_CHROME_UA, MOBILE_CHROME_UA, FB_EXTERNAL_HIT_UA };
                for (String ep : embedUrls) {
                    for (String ua : embedUas) {
                        PageFetchResult er = fetchHtmlWithCookies(ep, ua, "https://www.instagram.com/");
                        if (er != null && er.html != null && !er.html.isEmpty()) {
                            htmls.add(er.html);
                            if (er.html.contains("video_url") || er.html.contains("video_versions") || er.html.contains("og:video")) {
                                break;
                            }
                        }
                    }
                }
            }

            // Tier 2 fallback: vxinstagram TelegramBot HTML & Instagram public GraphQL
            if (igCode != null) {
                PageFetchResult vxRes = fetchHtmlWithCookies("https://www.vxinstagram.com/p/" + igCode + "/", "TelegramBot (like TwitterBot)", null);
                if (vxRes != null && vxRes.html != null && !vxRes.html.isEmpty()) htmls.add(vxRes.html);

                HttpURLConnection gConn = null;
                try {
                    URL gu = new URL("https://www.instagram.com/graphql/query");
                    String[] docIds = { "8845758582119845", "10015901848480474" };
                    for (String docId : docIds) {
                        gConn = (HttpURLConnection) gu.openConnection();
                        gConn.setRequestMethod("POST");
                        gConn.setConnectTimeout(6500);
                        gConn.setReadTimeout(8000);
                        gConn.setDoOutput(true);
                        gConn.setRequestProperty("User-Agent", DESKTOP_CHROME_UA);
                        gConn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                        gConn.setRequestProperty("X-IG-App-ID", "936619743392459");
                        gConn.setRequestProperty("Referer", "https://www.instagram.com/p/" + igCode + "/");
                        String vars = URLEncoder.encode("{\"shortcode\":\"" + igCode + "\"}", "UTF-8");
                        String bodyStr = "variables=" + vars + "&doc_id=" + docId;
                        try (OutputStream os = gConn.getOutputStream()) {
                            os.write(bodyStr.getBytes(StandardCharsets.UTF_8));
                        }
                        if (gConn.getResponseCode() == 200) {
                            String gBody = readStreamAsString(gConn.getInputStream());
                            if (gBody.contains("video_url") || gBody.contains("video_versions")) {
                                htmls.add(0, gBody);
                                gConn.disconnect();
                                gConn = null;
                                break;
                            }
                        }
                        gConn.disconnect();
                        gConn = null;
                    }
                } catch (Exception ignored) {
                } finally {
                    if (gConn != null) gConn.disconnect();
                }
            }

            for (String h : htmls) {
                String unescapedBlock = h.replace("\\\"", "\"").replace("\\/", "/");
                List<String[]> carouselEntries = extractInstagramCarouselEntries(unescapedBlock);

                String raw = firstMatch(h,
                    "<meta[^>]+property=[\"']og:video:secure_url[\"'][^>]+content=[\"']([^\"']+)[\"']",
                    "<meta[^>]+property=[\"']og:video[\"'][^>]+content=[\"']([^\"']+)[\"']",
                    "\"video_url\"\\s*:\\s*\"([^\"]+)\"",
                    "<video[^>]+src=[\"']([^\"']+)[\"']"
                );
                if (raw == null) {
                    raw = firstMatch(unescapedBlock, "\"video_url\"\\s*:\\s*\"([^\"]+)\"");
                }
                if (raw == null && unescapedBlock.contains("\"video_versions\"")) {
                    String vvJson = firstMatch(unescapedBlock, "\"video_versions\"\\s*:\\s*(\\[[\\s\\S]*?\\])");
                    if (vvJson != null) {
                        try {
                            JSONArray arr = new JSONArray(vvJson);
                            long bestPx = -1L;
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject it = arr.optJSONObject(i);
                                if (it == null) continue;
                                String u = unescapeHtmlAndJson(it.optString("url", ""));
                                if (!u.startsWith("http")) continue;
                                long px = (long) Math.max(1, it.optInt("width", 1)) * (long) Math.max(1, it.optInt("height", 1));
                                if (raw == null || px > bestPx) {
                                    bestPx = px;
                                    raw = u;
                                }
                            }
                        } catch (Exception ignored) {}
                    }
                }
                String dashAudio = "";
                if (raw == null) {
                    DashParsed dash = parseFacebookDashManifest(unescapedBlock);
                    if (!dash.videoUrl.isEmpty()) {
                        raw = dash.videoUrl;
                        dashAudio = dash.audioUrl;
                    }
                }

                String cleanVideo = raw != null ? unescapeHtmlAndJson(raw) : "";
                if (!cleanVideo.startsWith("http")) cleanVideo = "";

                String thumb = firstMatch(h, "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']");
                if (thumb == null || thumb.isEmpty()) {
                    thumb = firstMatch(unescapedBlock, "\"display_url\"\\s*:\\s*\"([^\"]+)\"", "\"thumbnail_src\"\\s*:\\s*\"([^\"]+)\"");
                }
                thumb = thumb != null ? unescapeHtmlAndJson(thumb) : "";
                if (!thumb.startsWith("http")) thumb = "";

                // Fall back to single display_url / og:image when post is photo-only
                if (carouselEntries.isEmpty() && cleanVideo.isEmpty()) {
                    String singlePhoto = firstMatch(unescapedBlock, "\"display_url\"\\s*:\\s*\"([^\"]+)\"");
                    if (singlePhoto != null) singlePhoto = unescapeHtmlAndJson(singlePhoto);
                    if (singlePhoto == null || !singlePhoto.startsWith("http")) singlePhoto = thumb;
                    if (singlePhoto != null && singlePhoto.startsWith("http")
                        && !singlePhoto.contains("static.cdninstagram.com")
                        && !singlePhoto.contains("rsrc.php")) {
                        carouselEntries.add(new String[] { "image", singlePhoto, singlePhoto });
                    }
                }

                if (cleanVideo.isEmpty() && carouselEntries.isEmpty()) continue;

                String title = firstMatch(h,
                    "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
                    "<meta[^>]+property=[\"']og:description[\"'][^>]+content=[\"']([^\"']+)[\"']",
                    "<title>([^<]+)</title>"
                );
                if (title == null || title.trim().isEmpty()) {
                    title = firstMatch(unescapedBlock, "\"text\"\\s*:\\s*\"([^\"]+)\"");
                }
                title = title != null ? unescapeHtmlAndJson(title).replaceAll("\\s*on Instagram.*$", "").trim() : "Instagram Post";
                if (title.isEmpty() || title.equalsIgnoreCase("Instagram")) title = cleanVideo.isEmpty() ? "Instagram Photo" : "Instagram Video";

                String author = firstMatch(unescapedBlock, "\"username\"\\s*:\\s*\"([^\"]+)\"");
                author = (author != null && !author.isEmpty()) ? ("@" + author) : "Instagram";

                int durSec = 0;
                String durRaw = firstMatch(unescapedBlock, "\"video_duration\"\\s*:\\s*([\\d.]+)");
                if (durRaw != null) {
                    try { durSec = (int) Math.round(Double.parseDouble(durRaw)); } catch (Exception ignored) {}
                }

                JSArray vOpts = new JSArray();
                JSArray imageOptions = new JSArray();
                JSArray mediaItems = new JSArray();

                int photoTotal = 0;
                for (String[] ce : carouselEntries) {
                    if ("image".equals(ce[0])) photoTotal++;
                }

                if (!carouselEntries.isEmpty()) {
                    int vCounter = 0;
                    for (String[] ce : carouselEntries) {
                        if ("video".equals(ce[0])) {
                            if (cleanVideo.isEmpty()) cleanVideo = ce[1];
                            long vb = vCounter == 0 ? probeContentLength(ce[1], DESKTOP_CHROME_UA) : 0L;
                            JSObject vo = new JSObject();
                            vo.put("key", vCounter == 0 ? "best" : ("vid_" + (vCounter + 1)));
                            vo.put("labelAr", vCounter == 0 ? "أفضل جودة متاحة (MP4)" : ("فيديو رقم " + (vCounter + 1) + " (MP4)"));
                            vo.put("labelEn", vCounter == 0 ? "Best Available Quality (MP4)" : ("Video #" + (vCounter + 1) + " (MP4)"));
                            vo.put("descAr", "MP4 · إنستغرام");
                            vo.put("descEn", "MP4 · Instagram");
                            vo.put("sizeText", vb > 0 ? formatBytes(vb, true) : "—");
                            if (vb > 0) vo.put("sizeBytes", vb);
                            vo.put("directUrl", ce[1]);
                            vo.put("userAgent", DESKTOP_CHROME_UA);
                            vOpts.put(vo);
                            mediaItems.put(buildMediaItem(mediaItems.length(), "video", ce[1], ce[2], DESKTOP_CHROME_UA, vb));
                            vCounter++;
                        } else {
                            if (thumb.isEmpty()) thumb = ce[1];
                            long ib = imageOptions.length() == 0 ? probeContentLength(ce[1], DESKTOP_CHROME_UA) : 0L;
                            imageOptions.put(buildImageOption(imageOptions.length(), Math.max(1, photoTotal), ce[1], DESKTOP_CHROME_UA, ib));
                            mediaItems.put(buildMediaItem(mediaItems.length(), "image", ce[1], ce[2], DESKTOP_CHROME_UA, ib));
                        }
                    }
                }

                if (vOpts.length() == 0 && !cleanVideo.isEmpty()) {
                    long bytes = probeContentLength(cleanVideo, DESKTOP_CHROME_UA);
                    JSObject opt = new JSObject();
                    opt.put("key", "best");
                    opt.put("labelAr", "أفضل جودة متاحة (MP4)");
                    opt.put("labelEn", "Best Available Quality (MP4)");
                    opt.put("descAr", "MP4 · حفظ مباشر");
                    opt.put("descEn", "MP4 · Direct Save");
                    opt.put("sizeText", bytes > 0 ? formatBytes(bytes, true) : "—");
                    if (bytes > 0) opt.put("sizeBytes", bytes);
                    opt.put("directUrl", cleanVideo);
                    if (!dashAudio.isEmpty()) opt.put("audioUrl", dashAudio);
                    opt.put("userAgent", DESKTOP_CHROME_UA);
                    vOpts.put(opt);
                    mediaItems.put(buildMediaItem(mediaItems.length(), "video", cleanVideo, thumb, DESKTOP_CHROME_UA, bytes));
                }

                String effAudio = !dashAudio.isEmpty() ? dashAudio : cleanVideo;
                String fallbackPrimary = !cleanVideo.isEmpty() ? cleanVideo : (imageOptions.length() > 0 ? imageOptions.getJSONObject(0).optString("directUrl") : "");
                if (fallbackPrimary.isEmpty()) continue;

                JSObject out = new JSObject();
                out.put("url", targetUrl);
                out.put("title", title.length() > 85 ? title.substring(0, 85) : title);
                out.put("author", author);
                out.put("duration", durSec > 0 ? formatDuration(durSec) : (imageOptions.length() > 1 ? (imageOptions.length() + " صور") : "—"));
                out.put("durationSec", durSec);
                out.put("thumbnail", thumb);
                out.put("platformAr", "إنستغرام");
                out.put("platformEn", "Instagram");
                out.put("engine", "direct");
                out.put("isPhotoPost", vOpts.length() == 0);
                out.put("videoOptions", vOpts);
                out.put("audioOptions", !effAudio.isEmpty() ? buildAudioOptions(durSec, effAudio, DESKTOP_CHROME_UA, 0L) : new JSArray());
                out.put("imageOptions", imageOptions);
                out.put("mediaItems", mediaItems);
                out.put("fallbackStreamUrl", fallbackPrimary);
                out.put("fallbackAudioUrl", effAudio);
                if (!cleanVideo.isEmpty()) out.put("previewUrl", cleanVideo);
                return out;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private List<String[]> extractInstagramCarouselEntries(String unescapedBlock) {
        List<String[]> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try {
            String scJson = firstMatch(unescapedBlock, "\"edge_sidecar_to_children\"\\s*:\\s*\\{\"edges\"\\s*:\\s*(\\[[\\s\\S]*?\\])\\}");
            if (scJson != null) {
                JSONArray edges = new JSONArray(scJson);
                for (int i = 0; i < edges.length(); i++) {
                    JSONObject node = edges.optJSONObject(i);
                    if (node != null && node.has("node")) node = node.optJSONObject("node");
                    if (node == null) continue;
                    String vUrl = unescapeHtmlAndJson(node.optString("video_url", ""));
                    String imgUrl = unescapeHtmlAndJson(node.optString("display_url", ""));
                    if (vUrl.startsWith("http")) {
                        if (seen.add(vUrl)) entries.add(new String[] { "video", vUrl, imgUrl });
                    } else if (imgUrl.startsWith("http") && seen.add(imgUrl)) {
                        entries.add(new String[] { "image", imgUrl, imgUrl });
                    }
                }
            }
            if (entries.isEmpty()) {
                String cmJson = firstMatch(unescapedBlock, "\"carousel_media\"\\s*:\\s*(\\[[\\s\\S]*?\\])");
                if (cmJson != null) {
                    JSONArray cm = new JSONArray(cmJson);
                    for (int i = 0; i < cm.length(); i++) {
                        JSONObject item = cm.optJSONObject(i);
                        if (item == null) continue;
                        String vUrl = "";
                        JSONArray vvs = item.optJSONArray("video_versions");
                        if (vvs != null && vvs.length() > 0) {
                            vUrl = unescapeHtmlAndJson(vvs.getJSONObject(0).optString("url", ""));
                        }
                        String imgUrl = "";
                        JSONObject iv2 = item.optJSONObject("image_versions2");
                        JSONArray cands = iv2 != null ? iv2.optJSONArray("candidates") : null;
                        if (cands != null && cands.length() > 0) {
                            imgUrl = unescapeHtmlAndJson(cands.getJSONObject(0).optString("url", ""));
                        }
                        if (vUrl.startsWith("http") && seen.add(vUrl)) {
                            entries.add(new String[] { "video", vUrl, imgUrl });
                        } else if (imgUrl.startsWith("http") && seen.add(imgUrl)) {
                            entries.add(new String[] { "image", imgUrl, imgUrl });
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return entries;
    }

    private static boolean isGenericThreadsSplash(String s) {
        if (s == null) return true;
        String lower = s.trim().toLowerCase(Locale.US);
        return lower.isEmpty()
            || lower.equals("threads")
            || lower.startsWith("threads •")
            || lower.startsWith("threads ·")
            || lower.contains("log in")
            || lower.contains("sign up")
            || lower.contains("join threads to share ideas")
            || lower.contains("say more with threads")
            || lower.contains("see more on threads")
            || lower.contains("انضم إلى threads")
            || lower.contains("تسجيل الدخول");
    }

    private JSObject resolveThreads(String targetUrl) {
        try {
            String postCode = firstMatch(targetUrl, "/(?:post|t)/([A-Za-z0-9_-]+)");
            List<String> candidateUrls = new ArrayList<>();
            candidateUrls.add(targetUrl);
            try {
                URL u = new URL(targetUrl);
                if (u.getHost().toLowerCase(Locale.US).endsWith("threads.net")) {
                    String pathAndQ = u.getFile();
                    candidateUrls.add("https://www.threads.com" + pathAndQ);
                }
            } catch (Exception ignored) {}

            String[] uas = new String[] { FB_EXTERNAL_HIT_UA, GOOGLEBOT_UA, DESKTOP_CHROME_UA };
            String bestHtml = "";
            outer:
            for (int ci = 0; ci < candidateUrls.size(); ci++) {
                String candUrl = candidateUrls.get(ci);
                for (String ua : uas) {
                    PageFetchResult res = fetchHtmlWithCookies(candUrl, ua, "https://www.threads.com/");
                    if (res != null && res.loginNextUrl != null && !res.loginNextUrl.isEmpty() && !candidateUrls.contains(res.loginNextUrl)) {
                        candidateUrls.add(res.loginNextUrl);
                    }
                    String html = (res != null && res.html != null) ? res.html : "";
                    if (!html.isEmpty() && (html.contains("\"video_versions\"")
                        || html.contains("\"video_dash_manifest\"")
                        || html.contains("\"audio_src\"")
                        || html.contains("og:video"))) {
                        bestHtml = html;
                        break outer;
                    }
                    if (html.length() > bestHtml.length()) {
                        bestHtml = html;
                    }
                }
            }
            if (bestHtml.isEmpty()) return null;

            String scoped = bestHtml;
            if (postCode != null && !postCode.isEmpty()) {
                Matcher cm = Pattern.compile("\"(?:code|shortcode)\"\\s*:\\s*\"" + Pattern.quote(postCode) + "\"").matcher(bestHtml);
                while (cm.find()) {
                    int idx = cm.start();
                    int ws = Math.max(0, idx - 16000);
                    int we = Math.min(bestHtml.length(), idx + 3500);
                    String slice = bestHtml.substring(ws, we);
                    if (slice.contains("\"video_versions\"") || slice.contains("\"video_dash_manifest\"") || slice.contains("\"audio_src\"")) {
                        scoped = slice;
                        break;
                    }
                }
            }

            String vvJson = firstMatch(scoped, "\"video_versions\"\\s*:\\s*(\\[[\\s\\S]*?\\])");
            if (vvJson == null && !scoped.equals(bestHtml)) {
                vvJson = firstMatch(bestHtml, "\"video_versions\"\\s*:\\s*(\\[[\\s\\S]*?\\])");
            }

            String bestProgUrl = "";
            long bestProgPixels = -1L;
            int bestProgHeight = 720;
            if (vvJson != null && !vvJson.isEmpty()) {
                try {
                    JSONArray arr = new JSONArray(vvJson);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.optJSONObject(i);
                        if (item == null) continue;
                        String rawU = item.optString("url", "");
                        String cleanU = unescapeHtmlAndJson(rawU);
                        if (!cleanU.startsWith("http")) continue;
                        int w = item.optInt("width", 0);
                        int h = item.optInt("height", 0);
                        long px = (long) Math.max(1, w) * (long) Math.max(1, h);
                        if (bestProgUrl.isEmpty() || px > bestProgPixels) {
                            bestProgPixels = px;
                            bestProgUrl = cleanU;
                            bestProgHeight = h > 0 ? h : 720;
                        }
                    }
                } catch (Exception ignored) {}
            }

            DashParsed dash = parseFacebookDashManifest(scoped);
            if (dash.videoUrl.isEmpty() && dash.audioUrl.isEmpty() && !scoped.equals(bestHtml)) {
                dash = parseFacebookDashManifest(bestHtml);
            }

            String audioSrcRaw = extractJsonStringAfterKeys(scoped, "audio_src");
            if (audioSrcRaw.isEmpty() && !scoped.equals(bestHtml)) {
                audioSrcRaw = extractJsonStringAfterKeys(bestHtml, "audio_src");
            }
            String audioOnlySrc = "";
            if (!audioSrcRaw.isEmpty()) {
                String c = unescapeHtmlAndJson(audioSrcRaw);
                if (c.startsWith("http")) audioOnlySrc = c;
            }

            if (bestProgUrl.isEmpty()) {
                String ogVid = firstMatch(bestHtml,
                    "<meta[^>]+property=[\"']og:video:secure_url[\"'][^>]+content=[\"']([^\"']+)[\"']",
                    "<meta[^>]+property=[\"']og:video[\"'][^>]+content=[\"']([^\"']+)[\"']"
                );
                if (ogVid != null) {
                    String c = unescapeHtmlAndJson(ogVid);
                    if (c.startsWith("http")) bestProgUrl = c;
                }
            }

            String bestVideoUrl = !bestProgUrl.isEmpty() ? bestProgUrl : dash.videoUrl;
            List<String[]> threadsCarousel = extractInstagramCarouselEntries(scoped.replace("\\\"", "\"").replace("\\/", "/"));

            String thumb = firstMatch(bestHtml,
                "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:image[\"']"
            );
            thumb = thumb != null ? unescapeHtmlAndJson(thumb) : "";
            if (!thumb.startsWith("http")) thumb = "";

            if (threadsCarousel.isEmpty() && bestVideoUrl.isEmpty() && audioOnlySrc.isEmpty()) {
                String singleImg = firstMatch(scoped.replace("\\\"", "\"").replace("\\/", "/"),
                    "\"image_versions2\"\\s*:\\s*\\{\"candidates\"\\s*:\\s*\\[\\s*\\{[^}]*\"url\"\\s*:\\s*\"([^\"]+)\""
                );
                if (singleImg != null) singleImg = unescapeHtmlAndJson(singleImg);
                if (singleImg == null || !singleImg.startsWith("http")) singleImg = thumb;
                if (singleImg != null && singleImg.startsWith("http")
                    && !singleImg.contains("threads-logo")
                    && !singleImg.contains("rsrc.php")) {
                    threadsCarousel.add(new String[] { "image", singleImg, singleImg });
                }
            }

            if (bestVideoUrl.isEmpty() && audioOnlySrc.isEmpty() && threadsCarousel.isEmpty()) return null;

            String ogDesc = firstMatch(bestHtml,
                "<meta[^>]+property=[\"']og:description[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:description[\"']"
            );
            String ogTitle = firstMatch(bestHtml,
                "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:title[\"']"
            );
            String cleanOgDesc = ogDesc != null ? unescapeHtmlAndJson(ogDesc).trim() : "";
            String cleanOgTitle = ogTitle != null ? unescapeHtmlAndJson(ogTitle).replaceAll("\\s+on Threads$", "").trim() : "";
            String capText = extractJsonStringAfterKeys(scoped, "text");
            String rawTitle = !isGenericThreadsSplash(cleanOgDesc) ? cleanOgDesc
                : !capText.isEmpty() ? capText
                : !isGenericThreadsSplash(cleanOgTitle) ? cleanOgTitle : "";
            String cleanTitle = unescapeHtmlAndJson(rawTitle).replaceAll("\\s+on Threads$", "").trim();
            if (cleanTitle.isEmpty()) cleanTitle = !audioOnlySrc.isEmpty() ? "Threads Audio" : (!bestVideoUrl.isEmpty() ? "Threads Video" : "Threads Post");
            if (cleanTitle.length() > 85) cleanTitle = cleanTitle.substring(0, 85);

            String author = "Threads";
            String jsonUser = extractJsonStringAfterKeys(scoped, "username");
            if (!jsonUser.isEmpty()) {
                author = "@" + jsonUser;
            } else if (!isGenericThreadsSplash(cleanOgTitle)) {
                author = cleanOgTitle;
            }

            int durSec = dash.durationSec;
            String effAudio = !audioOnlySrc.isEmpty() ? audioOnlySrc
                : !dash.audioUrl.isEmpty() ? dash.audioUrl : bestVideoUrl;

            long videoBytes = !bestVideoUrl.isEmpty() ? probeContentLength(bestVideoUrl, DESKTOP_CHROME_UA) : 0L;
            long audioBytes = (!effAudio.isEmpty() && !effAudio.equals(bestVideoUrl))
                ? probeContentLength(effAudio, DESKTOP_CHROME_UA) : 0L;

            JSArray vOpts = new JSArray();
            JSArray imageOptions = new JSArray();
            JSArray mediaItems = new JSArray();

            if (!bestProgUrl.isEmpty()) {
                int labelH = bestProgHeight >= 1000 ? 1080 : bestProgHeight >= 700 ? 720 : bestProgHeight;
                JSObject opt = new JSObject();
                opt.put("key", "best");
                opt.put("labelAr", "أفضل جودة متاحة (" + labelH + "p · MP4)");
                opt.put("labelEn", "Best Available (" + labelH + "p · MP4)");
                opt.put("descAr", "MP4 · أعلى جودة من ثريدز");
                opt.put("descEn", "MP4 · Threads Best Quality");
                opt.put("sizeText", videoBytes > 0 ? formatBytes(videoBytes, true) : "—");
                if (videoBytes > 0) opt.put("sizeBytes", videoBytes);
                opt.put("height", labelH);
                opt.put("directUrl", bestProgUrl);
                opt.put("userAgent", DESKTOP_CHROME_UA);
                vOpts.put(opt);
                mediaItems.put(buildMediaItem(mediaItems.length(), "video", bestProgUrl, thumb, DESKTOP_CHROME_UA, videoBytes));
            } else if (!dash.videoUrl.isEmpty()) {
                JSObject opt = new JSObject();
                opt.put("key", "best");
                opt.put("labelAr", "أفضل جودة متاحة (MP4)");
                opt.put("labelEn", "Best Available Quality (MP4)");
                opt.put("descAr", "MP4 · ثريدز HD");
                opt.put("descEn", "MP4 · Threads HD");
                opt.put("sizeText", videoBytes > 0 ? formatBytes(videoBytes, true) : "—");
                if (videoBytes > 0) opt.put("sizeBytes", videoBytes);
                opt.put("directUrl", dash.videoUrl);
                if (!dash.audioUrl.isEmpty()) opt.put("audioUrl", dash.audioUrl);
                opt.put("userAgent", DESKTOP_CHROME_UA);
                vOpts.put(opt);
                mediaItems.put(buildMediaItem(mediaItems.length(), "video", dash.videoUrl, thumb, DESKTOP_CHROME_UA, videoBytes));
            } else if (!audioOnlySrc.isEmpty()) {
                JSObject opt = new JSObject();
                opt.put("key", "best");
                opt.put("labelAr", "منشور صوتي (ثريدز)");
                opt.put("labelEn", "Audio Post (Threads)");
                opt.put("descAr", "ملف صوتي مباشر");
                opt.put("descEn", "Direct Audio Post");
                opt.put("sizeText", audioBytes > 0 ? formatBytes(audioBytes, true) : "—");
                if (audioBytes > 0) opt.put("sizeBytes", audioBytes);
                opt.put("directUrl", audioOnlySrc);
                opt.put("userAgent", DESKTOP_CHROME_UA);
                vOpts.put(opt);
            }

            if (!dash.videoUrl.isEmpty() && !dash.audioUrl.isEmpty() && !bestProgUrl.isEmpty() && !dash.videoUrl.equals(bestProgUrl)) {
                long dBytes = probeContentLength(dash.videoUrl, DESKTOP_CHROME_UA);
                long totalD = (dBytes > 0 && audioBytes > 0) ? (dBytes + audioBytes) : dBytes;
                JSObject opt2 = new JSObject();
                opt2.put("key", "720");
                opt2.put("labelAr", "جودة قياسية (MP4)");
                opt2.put("labelEn", "Standard Quality (MP4)");
                opt2.put("descAr", "MP4 · بديل سريع");
                opt2.put("descEn", "MP4 · Fast Stream");
                opt2.put("sizeText", totalD > 0 ? formatBytes(totalD, true) : "—");
                if (totalD > 0) opt2.put("sizeBytes", totalD);
                opt2.put("directUrl", dash.videoUrl);
                opt2.put("audioUrl", dash.audioUrl);
                opt2.put("userAgent", DESKTOP_CHROME_UA);
                vOpts.put(opt2);
            }

            int thPhotoCount = 0;
            for (String[] ce : threadsCarousel) {
                if ("image".equals(ce[0])) thPhotoCount++;
            }
            for (String[] ce : threadsCarousel) {
                if ("image".equals(ce[0])) {
                    if (thumb.isEmpty()) thumb = ce[1];
                    long ib = imageOptions.length() == 0 ? probeContentLength(ce[1], DESKTOP_CHROME_UA) : 0L;
                    imageOptions.put(buildImageOption(imageOptions.length(), Math.max(1, thPhotoCount), ce[1], DESKTOP_CHROME_UA, ib));
                    mediaItems.put(buildMediaItem(mediaItems.length(), "image", ce[1], ce[2], DESKTOP_CHROME_UA, ib));
                }
            }

            String fbStream = !bestVideoUrl.isEmpty() ? bestVideoUrl : (!audioOnlySrc.isEmpty() ? audioOnlySrc : (imageOptions.length() > 0 ? imageOptions.getJSONObject(0).optString("directUrl") : ""));
            JSObject out = new JSObject();
            out.put("url", targetUrl);
            out.put("title", cleanTitle);
            out.put("author", author);
            out.put("duration", durSec > 0 ? formatDuration(durSec) : (imageOptions.length() > 1 ? (imageOptions.length() + " صور") : "—"));
            out.put("durationSec", durSec);
            out.put("thumbnail", thumb);
            out.put("platformAr", "ثريدز");
            out.put("platformEn", "Threads");
            out.put("engine", "direct");
            out.put("isPhotoPost", vOpts.length() == 0);
            out.put("videoOptions", vOpts);
            out.put("audioOptions", !effAudio.isEmpty() ? buildAudioOptions(durSec, effAudio, DESKTOP_CHROME_UA, audioBytes) : new JSArray());
            out.put("imageOptions", imageOptions);
            out.put("mediaItems", mediaItems);
            out.put("fallbackStreamUrl", fbStream);
            out.put("fallbackAudioUrl", effAudio);
            if (!bestVideoUrl.isEmpty()) out.put("previewUrl", bestVideoUrl);
            return out;
        } catch (Exception ignored) {}
        return null;
    }

    private static boolean isPinterestUrl(String urlStr) {
        if (urlStr == null || urlStr.isEmpty()) return false;
        try {
            String host = new URL(urlStr).getHost().toLowerCase(Locale.US);
            return host.equals("pin.it") || host.endsWith(".pin.it") || host.matches("^(?:.*\\.)?pinterest\\.(?:com|co\\.uk|ca|de|fr|es|it|jp|kr|pt|ru|se|ch|at|cl|mx|ph|nz|ie|dk|fi|nl|pl|br|in|com\\.au|com\\.mx|co\\.kr|co\\.jp)$");
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isAllowedPinimgUrl(String urlStr) {
        if (urlStr == null || urlStr.isEmpty()) return false;
        try {
            URL u = new URL(urlStr);
            String scheme = u.getProtocol().toLowerCase(Locale.US);
            if (!"https".equals(scheme) && !"http".equals(scheme)) return false;
            String host = u.getHost().toLowerCase(Locale.US);
            return host.equals("i.pinimg.com") || host.equals("v1.pinimg.com") || host.equals("v.pinimg.com") || host.endsWith(".pinimg.com");
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String sanitizePinUrl(String raw) {
        if (raw == null) return "";
        String s = unescapeHtmlAndJson(raw).trim();
        if (s.startsWith("//")) return "https:" + s;
        if (s.startsWith("http://")) return "https://" + s.substring(7);
        return s;
    }

    private static String pinterestImageStem(String urlStr) {
        Matcher m = Pattern.compile("/([0-9a-f]{2}/[0-9a-f]{2}/[0-9a-f]{2}/[0-9a-f]+\\.[a-z0-9]+)", Pattern.CASE_INSENSITIVE).matcher(urlStr);
        if (m.find()) return m.group(1).toLowerCase(Locale.US);
        String noQ = urlStr.split("\\?")[0].toLowerCase(Locale.US);
        return noQ.replaceAll("/(?:\\d+x\\d*|originals)/", "/_/");
    }

    private static int pinterestImageRank(String urlStr) {
        String lower = urlStr.toLowerCase(Locale.US);
        if (lower.contains("/originals/")) return 10000;
        Matcher m = Pattern.compile("/(\\d{2,4})x(\\d{0,4})/", Pattern.CASE_INSENSITIVE).matcher(lower);
        if (m.find()) {
            try { return Integer.parseInt(m.group(1)); } catch (Exception ignored) {}
        }
        return 0;
    }

    private static boolean isBadPinterestAssetUrl(String urlStr) {
        String lower = urlStr.toLowerCase(Locale.US);
        if (lower.matches(".*(?:/(?:30x30|60x60|75x75|100x100|140x140|150x150|170x|200x|236x)|/avatars?/|user_avatars?|/profile/).*")) return true;
        return lower.contains("default_") || lower.contains("pinterest_logo") || lower.contains("favicon") || lower.contains("sprite") || lower.contains("webapp");
    }

    private static void addPinterestImageCandidate(Map<String, String> map, List<String> order, String rawUrl) {
        String clean = sanitizePinUrl(rawUrl);
        if (!isAllowedPinimgUrl(clean)) return;
        if (!clean.toLowerCase(Locale.US).matches(".*\\.(?:jpg|jpeg|png|webp|gif)(?:\\?.*|$)")) return;
        if (isBadPinterestAssetUrl(clean)) return;
        String stem = pinterestImageStem(clean);
        String existing = map.get(stem);
        if (existing == null) {
            map.put(stem, clean);
            order.add(stem);
        } else if (pinterestImageRank(clean) > pinterestImageRank(existing)) {
            map.put(stem, clean);
        }
    }

    private static String[] extractBestPinterestVideoFromList(JSONObject videoList) {
        if (videoList == null) return null;
        String bestUrl = "";
        int bestH = 0;
        int bestDurSec = 0;
        String bestThumb = "";
        java.util.Iterator<String> it = videoList.keys();
        while (it.hasNext()) {
            String key = it.next();
            JSONObject entry = videoList.optJSONObject(key);
            if (entry == null) continue;
            String vUrl = sanitizePinUrl(entry.optString("url", ""));
            if (!isAllowedPinimgUrl(vUrl)) continue;
            if (!vUrl.toLowerCase(Locale.US).matches(".*\\.mp4(?:\\?.*|$)")) continue;
            int h = entry.optInt("height", entry.optInt("width", 0));
            int durMs = entry.optInt("duration", 0);
            int durSec = durMs > 1000 ? Math.round(durMs / 1000f) : durMs;
            String vThumb = sanitizePinUrl(entry.optString("thumbnail", ""));
            if (bestUrl.isEmpty() || h > bestH) {
                bestUrl = vUrl;
                bestH = h;
                bestDurSec = durSec;
                bestThumb = vThumb;
            }
        }
        if (bestUrl.isEmpty()) return null;
        return new String[] { bestUrl, String.valueOf(bestH), String.valueOf(bestDurSec), bestThumb };
    }

    private static String extractPinterestPinId(String urlStr) {
        Matcher m1 = Pattern.compile("/pin/(?:[^/?#]+--)?(\\d{6,})(?:[/?#]|$)", Pattern.CASE_INSENSITIVE).matcher(urlStr);
        if (m1.find()) return m1.group(1);
        Matcher m2 = Pattern.compile("[?&](?:pin_id|pinId)=(\\d{6,})", Pattern.CASE_INSENSITIVE).matcher(urlStr);
        if (m2.find()) return m2.group(1);
        return null;
    }

    private static void collectPinDataFromJson(JSONObject pinData, Map<String, String> imageMap, List<String> imageOrder, List<String[]> videos, Set<String> seenVideos) {
        if (pinData == null) return;
        JSONObject carouselData = pinData.optJSONObject("carousel_data");
        if (carouselData != null) {
            JSONArray slots = carouselData.optJSONArray("carousel_slots");
            if (slots != null) {
                for (int i = 0; i < slots.length(); i++) {
                    JSONObject slot = slots.optJSONObject(i);
                    if (slot == null) continue;
                    JSONObject imgs = slot.optJSONObject("images");
                    if (imgs != null) {
                        String picked = pickPinterestImageFromMap(imgs);
                        if (!picked.isEmpty()) addPinterestImageCandidate(imageMap, imageOrder, picked);
                    }
                    JSONObject vObj = slot.optJSONObject("videos");
                    if (vObj != null) {
                        String[] vid = extractBestPinterestVideoFromList(vObj.optJSONObject("video_list"));
                        if (vid != null && seenVideos.add(vid[0])) videos.add(vid);
                    }
                }
            }
        }

        JSONObject storyData = pinData.optJSONObject("story_pin_data");
        if (storyData != null) {
            JSONArray pages = storyData.optJSONArray("pages");
            if (pages != null) {
                for (int i = 0; i < pages.length(); i++) {
                    JSONObject page = pages.optJSONObject(i);
                    if (page == null) continue;
                    JSONArray blocks = page.optJSONArray("blocks");
                    if (blocks != null) {
                        for (int j = 0; j < blocks.length(); j++) {
                            JSONObject block = blocks.optJSONObject(j);
                            if (block == null) continue;
                            JSONObject bImgWrap = block.optJSONObject("image");
                            if (bImgWrap != null) {
                                String picked = pickPinterestImageFromMap(bImgWrap.optJSONObject("images"));
                                if (!picked.isEmpty()) addPinterestImageCandidate(imageMap, imageOrder, picked);
                            }
                            JSONObject bVidWrap = block.optJSONObject("video");
                            if (bVidWrap != null) {
                                String[] vid = extractBestPinterestVideoFromList(bVidWrap.optJSONObject("video_list"));
                                if (vid != null && seenVideos.add(vid[0])) videos.add(vid);
                            }
                        }
                    }
                    JSONObject pImgWrap = page.optJSONObject("image");
                    if (pImgWrap != null) {
                        String picked = pickPinterestImageFromMap(pImgWrap.optJSONObject("images"));
                        if (!picked.isEmpty()) addPinterestImageCandidate(imageMap, imageOrder, picked);
                    }
                }
            }
        }

        JSONObject mainVidWrap = pinData.optJSONObject("videos");
        if (mainVidWrap != null) {
            String[] vid = extractBestPinterestVideoFromList(mainVidWrap.optJSONObject("video_list"));
            if (vid != null && seenVideos.add(vid[0])) videos.add(vid);
        }

        if (imageOrder.isEmpty()) {
            JSONObject imgs = pinData.optJSONObject("images");
            if (imgs != null) {
                String picked = pickPinterestImageFromMap(imgs);
                if (!picked.isEmpty()) addPinterestImageCandidate(imageMap, imageOrder, picked);
            }
        }
    }

    private static String pickPinterestImageFromMap(JSONObject imgs) {
        if (imgs == null) return "";
        String[] keys = new String[] { "orig", "originals", "1200x", "750x", "736x", "564x", "474x" };
        for (String k : keys) {
            JSONObject entry = imgs.optJSONObject(k);
            if (entry != null) {
                String u = entry.optString("url", "");
                if (!u.isEmpty()) return u;
            }
        }
        return "";
    }

    private JSObject resolvePinterest(String rawUrl) {
        try {
            String targetUrl = rawUrl;
            if (targetUrl.toLowerCase(Locale.US).contains("://pin.it/")) {
                targetUrl = expandShortRedirect(targetUrl);
            }
            String pinId = extractPinterestPinId(targetUrl);
            Map<String, String> imageMap = new LinkedHashMap<>();
            List<String> imageOrder = new ArrayList<>();
            List<String[]> videos = new ArrayList<>();
            Set<String> seenVideos = new HashSet<>();
            String title = "";
            String author = "Pinterest";

            // Tier 1: Pinterest PinResource JSON API
            if (pinId != null && !pinId.isEmpty()) {
                HttpURLConnection conn = null;
                try {
                    JSONObject payload = new JSONObject();
                    JSONObject opts = new JSONObject();
                    opts.put("id", pinId);
                    opts.put("field_set_key", "unauth_react_main_pin");
                    payload.put("options", opts);
                    payload.put("context", new JSONObject());
                    String apiUrl = "https://www.pinterest.com/resource/PinResource/get/?source_url="
                        + URLEncoder.encode("/pin/" + pinId + "/", "UTF-8")
                        + "&data=" + URLEncoder.encode(payload.toString(), "UTF-8");
                    conn = (HttpURLConnection) new URL(apiUrl).openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(12000);
                    conn.setRequestMethod("GET");
                    conn.setRequestProperty("User-Agent", DESKTOP_CHROME_UA);
                    conn.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
                    conn.setRequestProperty("X-Requested-With", "XMLHttpRequest");
                    conn.setRequestProperty("X-Pinterest-AppState", "active");
                    conn.setRequestProperty("X-Pinterest-Source-Url", "/pin/" + pinId + "/");
                    conn.setRequestProperty("X-Pinterest-PWS-Handler", "www/pin/[id].js");
                    conn.setRequestProperty("Referer", "https://www.pinterest.com/pin/" + pinId + "/");
                    if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                        String body = readStreamAsString(conn.getInputStream());
                        JSONObject root = new JSONObject(body);
                        JSONObject resp = root.optJSONObject("resource_response");
                        JSONObject pinData = resp != null ? resp.optJSONObject("data") : null;
                        if (pinData != null) {
                            collectPinDataFromJson(pinData, imageMap, imageOrder, videos, seenVideos);
                            String t1 = pinData.optString("title", "").trim();
                            if (t1.isEmpty()) t1 = pinData.optString("grid_title", "").trim();
                            if (t1.isEmpty()) t1 = pinData.optString("seo_title", "").trim();
                            if (t1.isEmpty()) t1 = pinData.optString("description", "").trim();
                            if (t1.isEmpty()) t1 = pinData.optString("closeup_unified_description", "").trim();
                            title = t1;
                            JSONObject pinner = pinData.optJSONObject("pinner");
                            if (pinner == null) pinner = pinData.optJSONObject("native_creator");
                            if (pinner != null) {
                                String fn = pinner.optString("full_name", "").trim();
                                String un = pinner.optString("username", "").trim();
                                if (!fn.isEmpty()) author = fn;
                                else if (!un.isEmpty()) author = "@" + un;
                            }
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }

            // Tier 2: Pin page HTML (__PWS_DATA__ / __PWS_INITIAL_PROPS__ + OG tags)
            if (imageOrder.isEmpty() && videos.isEmpty()) {
                String canonicalPin = (pinId != null && !pinId.isEmpty()) ? ("https://www.pinterest.com/pin/" + pinId + "/") : targetUrl;
                PageFetchResult fetched = fetchHtmlWithCookies(canonicalPin, DESKTOP_CHROME_UA, "https://www.pinterest.com/");
                if (fetched != null && fetched.html != null && !fetched.html.isEmpty()) {
                    String html = fetched.html;
                    if (fetched.finalUrl != null && isPinterestUrl(fetched.finalUrl)) {
                        targetUrl = fetched.finalUrl;
                    }
                    if (pinId != null && !pinId.isEmpty()) {
                        Matcher sm = Pattern.compile("<script[^>]+id=[\"'](?:__PWS_DATA__|__PWS_INITIAL_PROPS__)[\"'][^>]*>([\\s\\S]*?)</script>", Pattern.CASE_INSENSITIVE).matcher(html);
                        while (sm.find()) {
                            try {
                                JSONObject parsed = new JSONObject(sm.group(1));
                                Deque<Object> stack = new ArrayDeque<>();
                                stack.push(parsed);
                                int steps = 0;
                                while (!stack.isEmpty() && steps < 3500) {
                                    steps++;
                                    Object cur = stack.pop();
                                    if (cur instanceof JSONObject) {
                                        JSONObject obj = (JSONObject) cur;
                                        if (pinId.equals(obj.optString("id", "")) && (obj.has("images") || obj.has("carousel_data") || obj.has("story_pin_data") || obj.has("videos"))) {
                                            collectPinDataFromJson(obj, imageMap, imageOrder, videos, seenVideos);
                                            if (title.isEmpty()) {
                                                title = obj.optString("title", obj.optString("grid_title", obj.optString("description", ""))).trim();
                                            }
                                            if ("Pinterest".equals(author)) {
                                                JSONObject pn = obj.optJSONObject("pinner");
                                                if (pn != null) {
                                                    String fn = pn.optString("full_name", "").trim();
                                                    String un = pn.optString("username", "").trim();
                                                    if (!fn.isEmpty()) author = fn;
                                                    else if (!un.isEmpty()) author = "@" + un;
                                                }
                                            }
                                        }
                                        java.util.Iterator<String> keys = obj.keys();
                                        int kc = 0;
                                        while (keys.hasNext() && kc < 60) {
                                            kc++;
                                            Object child = obj.opt(keys.next());
                                            if (child instanceof JSONObject || child instanceof JSONArray) stack.push(child);
                                        }
                                    } else if (cur instanceof JSONArray) {
                                        JSONArray arr = (JSONArray) cur;
                                        for (int i = 0; i < arr.length() && i < 80; i++) {
                                            Object child = arr.opt(i);
                                            if (child instanceof JSONObject || child instanceof JSONArray) stack.push(child);
                                        }
                                    }
                                }
                            } catch (Exception ignored) {}
                        }
                    }

                    if (imageOrder.isEmpty() && videos.isEmpty()) {
                        String ogVid = firstMatch(html, "<meta[^>]+property=[\"']og:video(?::secure_url)?[\"'][^>]+content=[\"']([^\"']+)[\"']");
                        if (ogVid != null) {
                            String cleanV = sanitizePinUrl(ogVid);
                            if (isAllowedPinimgUrl(cleanV) && cleanV.toLowerCase(Locale.US).matches(".*\\.mp4(?:\\?.*|$)")) {
                                videos.add(new String[] { cleanV, "720", "0", "" });
                            }
                        }
                        Matcher imgM = Pattern.compile("https?://i\\.pinimg\\.com/(?:originals|1200x|736x)/[0-9a-f]{2}/[0-9a-f]{2}/[0-9a-f]{2}/[0-9a-f]+\\.(?:jpg|jpeg|png|webp|gif)", Pattern.CASE_INSENSITIVE).matcher(html);
                        while (imgM.find() && imageOrder.size() < 25) {
                            addPinterestImageCandidate(imageMap, imageOrder, imgM.group(0));
                        }
                        String ogImg = firstMatch(
                            html,
                            "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']",
                            "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:image[\"']"
                        );
                        if (ogImg != null) addPinterestImageCandidate(imageMap, imageOrder, ogImg);
                    }

                    if (title.isEmpty()) {
                        String ogT = firstMatch(
                            html,
                            "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
                            "<title[^>]*>([^<]+)</title>"
                        );
                        if (ogT != null) title = unescapeHtmlAndJson(ogT).replaceAll("\\s*\\|\\s*Pinterest\\s*$", "").trim();
                    }
                }
            }

            List<String> images = new ArrayList<>();
            for (String stem : imageOrder) {
                String u = imageMap.get(stem);
                if (u != null && !u.isEmpty()) images.add(u);
            }
            if (images.isEmpty() && videos.isEmpty()) return null;

            String cleanTitle = title.replaceAll("\\s+", " ").trim();
            if (cleanTitle.isEmpty()) cleanTitle = images.size() > 1 ? "Pinterest Images" : (!videos.isEmpty() ? "Pinterest Video" : "Pinterest Image");
            if (cleanTitle.length() > 90) cleanTitle = cleanTitle.substring(0, 90);

            JSArray vOpts = new JSArray();
            JSArray imageOptions = new JSArray();
            JSArray mediaItems = new JSArray();
            int maxDurSec = 0;
            long firstVideoBytes = 0L;
            String firstVideoUrl = "";

            for (int i = 0; i < videos.size(); i++) {
                String[] v = videos.get(i);
                int h = 0;
                int d = 0;
                try { h = Integer.parseInt(v[1]); } catch (Exception ignored) {}
                try { d = Integer.parseInt(v[2]); } catch (Exception ignored) {}
                if (d > maxDurSec) maxDurSec = d;
                long vBytes = i == 0 ? probeContentLength(v[0], DESKTOP_CHROME_UA) : 0L;
                if (i == 0) {
                    firstVideoBytes = vBytes;
                    firstVideoUrl = v[0];
                    JSObject opt = new JSObject();
                    opt.put("key", "best");
                    opt.put("labelAr", h > 0 ? ("أفضل جودة (" + h + "p · MP4)") : "أفضل جودة متاحة (MP4)");
                    opt.put("labelEn", h > 0 ? ("Best Quality (" + h + "p · MP4)") : "Best Available Quality (MP4)");
                    opt.put("descAr", "MP4 · بينترست HD");
                    opt.put("descEn", "MP4 · Pinterest HD");
                    opt.put("sizeText", vBytes > 0 ? formatBytes(vBytes, true) : "—");
                    if (vBytes > 0) opt.put("sizeBytes", vBytes);
                    opt.put("height", h > 0 ? h : 720);
                    opt.put("directUrl", v[0]);
                    opt.put("userAgent", DESKTOP_CHROME_UA);
                    vOpts.put(opt);
                }
                String vThumb = !v[3].isEmpty() ? v[3] : (!images.isEmpty() ? images.get(0) : "");
                mediaItems.put(buildMediaItem(mediaItems.length(), "video", v[0], vThumb, DESKTOP_CHROME_UA, vBytes));
            }

            for (int i = 0; i < images.size(); i++) {
                String imgUrl = images.get(i);
                long ib = i < 6 ? probeContentLength(imgUrl, DESKTOP_CHROME_UA) : 0L;
                imageOptions.put(buildImageOption(i, images.size(), imgUrl, DESKTOP_CHROME_UA, ib));
                mediaItems.put(buildMediaItem(mediaItems.length(), "image", imgUrl, imgUrl, DESKTOP_CHROME_UA, ib));
            }

            String primaryThumb = !images.isEmpty() ? images.get(0) : (!videos.isEmpty() ? videos.get(0)[3] : "");
            String fallbackStream = !firstVideoUrl.isEmpty() ? firstVideoUrl : (!images.isEmpty() ? images.get(0) : "");

            JSObject out = new JSObject();
            out.put("url", targetUrl);
            out.put("title", cleanTitle);
            out.put("author", author);
            out.put("duration", maxDurSec > 0 ? formatDuration(maxDurSec) : (images.size() > 1 ? (images.size() + " صور") : "—"));
            out.put("durationSec", maxDurSec);
            out.put("thumbnail", primaryThumb);
            out.put("platformAr", "بينترست");
            out.put("platformEn", "Pinterest");
            out.put("engine", "direct");
            out.put("isPhotoPost", vOpts.length() == 0);
            out.put("videoOptions", vOpts);
            out.put("audioOptions", !firstVideoUrl.isEmpty() ? buildAudioOptions(maxDurSec, firstVideoUrl, DESKTOP_CHROME_UA, firstVideoBytes) : new JSArray());
            out.put("imageOptions", imageOptions);
            out.put("mediaItems", mediaItems);
            out.put("fallbackStreamUrl", fallbackStream);
            out.put("fallbackAudioUrl", firstVideoUrl);
            if (!firstVideoUrl.isEmpty()) out.put("previewUrl", firstVideoUrl);
            return out;
        } catch (Exception ignored) {}
        return null;
    }

    private JSObject resolveReddit(String rawUrl) {
        try {
            String targetUrl = rawUrl;
            if (targetUrl.toLowerCase(Locale.US).contains("redd.it/") || targetUrl.toLowerCase(Locale.US).contains("/s/")) {
                String hopped = expandShortRedirect(targetUrl);
                if (hopped != null && hopped.toLowerCase(Locale.US).contains("reddit.com/")) {
                    targetUrl = hopped;
                }
            }
            String noQ = targetUrl.split("\\?")[0];
            String embedUrl = noQ.replaceFirst("(?i)^https?://(?:www\\.|old\\.|new\\.|np\\.|m\\.)?reddit\\.com/", "https://embed.reddit.com/");
            if (!embedUrl.contains("embed.reddit.com/")) return null;

            HttpURLConnection conn = null;
            String html = "";
            try {
                conn = openConnectionFollowingRedirects(embedUrl, DESKTOP_CHROME_UA, 12000, "GET", true);
                if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return null;
                html = readStreamAsString(conn.getInputStream());
            } finally {
                if (conn != null) conn.disconnect();
            }
            if (html == null || html.isEmpty()) return null;

            String titleRaw = firstMatch(
                html,
                "<shreddit-title[^>]+title=\"([^\"]+)\"",
                "<h1[^>]*>([\\s\\S]*?)</h1>",
                "<a[^>]+slot=\"title\"[^>]*>([\\s\\S]*?)</a>",
                "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']"
            );
            String cleanTitle = titleRaw != null
                ? unescapeHtmlAndJson(titleRaw.replaceAll("<[^>]+>", "")).replaceAll("\\s+", " ").replaceAll("\\s*[-–|]\\s*Reddit\\s*$", "").trim()
                : "Reddit Post";
            if (cleanTitle.isEmpty()) cleanTitle = "Reddit Post";
            if (cleanTitle.length() > 90) cleanTitle = cleanTitle.substring(0, 90);

            String sub = firstMatch(html, "r/([A-Za-z0-9_]{2,})");
            String author = (sub != null && !sub.isEmpty()) ? ("r/" + sub) : "Reddit";
            String thumbRaw = firstMatch(
                html,
                "poster=\"([^\"]+)\"",
                "(https://external-preview\\.redd\\.it/[^\"'\\s<>]+)",
                "(https://preview\\.redd\\.it/[^\"'\\s<>]+)"
            );
            String thumb = thumbRaw != null ? unescapeHtmlAndJson(thumbRaw) : "";

            String vidId = firstMatch(html, "https://v\\.redd\\.it/([A-Za-z0-9]+)");
            if (vidId != null && !vidId.isEmpty()) {
                HttpURLConnection mpdConn = null;
                String mpd = "";
                try {
                    mpdConn = openConnectionFollowingRedirects("https://v.redd.it/" + vidId + "/DASHPlaylist.mpd", DESKTOP_CHROME_UA, 10000, "GET", true);
                    if (mpdConn.getResponseCode() >= 200 && mpdConn.getResponseCode() < 300) {
                        mpd = readStreamAsString(mpdConn.getInputStream());
                    }
                } catch (Exception ignored) {
                } finally {
                    if (mpdConn != null) mpdConn.disconnect();
                }

                if (mpd != null && !mpd.isEmpty()) {
                    int durSec = 0;
                    Matcher dm = Pattern.compile("mediaPresentationDuration=\"PT(?:(\\d+)H)?(?:(\\d+)M)?(?:([\\d.]+)S)?\"", Pattern.CASE_INSENSITIVE).matcher(mpd);
                    if (dm.find()) {
                        double hh = dm.group(1) != null ? Double.parseDouble(dm.group(1)) : 0;
                        double mm = dm.group(2) != null ? Double.parseDouble(dm.group(2)) : 0;
                        double ss = dm.group(3) != null ? Double.parseDouble(dm.group(3)) : 0;
                        durSec = (int) Math.round(hh * 3600 + mm * 60 + ss);
                    }
                    List<String> bases = new ArrayList<>();
                    Set<String> seenB = new HashSet<>();
                    Matcher bm = Pattern.compile("<BaseURL>([^<]+)</BaseURL>", Pattern.CASE_INSENSITIVE).matcher(mpd);
                    while (bm.find()) {
                        String b = bm.group(1).trim();
                        if (!b.isEmpty() && seenB.add(b)) bases.add(b);
                    }

                    String audioUrl = "";
                    int bestAudBit = -1;
                    for (String b : bases) {
                        if (b.toUpperCase(Locale.US).contains("AUDIO")) {
                            String numStr = firstMatch(b, "(\\d+)");
                            int num = 0;
                            try { num = numStr != null ? Integer.parseInt(numStr) : 0; } catch (Exception ignored) {}
                            if (num > bestAudBit) {
                                bestAudBit = num;
                                audioUrl = "https://v.redd.it/" + vidId + "/" + b;
                            }
                        }
                    }
                    if (audioUrl.isEmpty()) {
                        for (String leg : new String[] { "DASH_audio.mp4", "audio" }) {
                            HttpURLConnection ac = null;
                            try {
                                String cand = "https://v.redd.it/" + vidId + "/" + leg;
                                ac = openConnectionFollowingRedirects(cand, DESKTOP_CHROME_UA, 4000, "HEAD", true);
                                if (ac.getResponseCode() >= 200 && ac.getResponseCode() < 300) {
                                    audioUrl = cand;
                                    break;
                                }
                            } catch (Exception ignored) {
                            } finally {
                                if (ac != null) ac.disconnect();
                            }
                        }
                    }

                    List<String[]> tracks = new ArrayList<>();
                    for (String b : bases) {
                        if (b.toUpperCase(Locale.US).contains("AUDIO")) continue;
                        String hStr = firstMatch(b, "^DASH_(\\d{3,4})\\.mp4$");
                        if (hStr != null) {
                            tracks.add(new String[] { b, hStr });
                            continue;
                        }
                        String lStr = firstMatch(b, "^DASH_(\\d+_\\d+_[MK]|\\d+_[MK])$");
                        if (lStr != null) {
                            String k = lStr.toUpperCase(Locale.US);
                            String mappedH = "480";
                            if ("9_6_M".equals(k)) mappedH = "1080";
                            else if ("4_8_M".equals(k)) mappedH = "720";
                            else if ("2_4_M".equals(k)) mappedH = "480";
                            else if ("1_2_M".equals(k)) mappedH = "360";
                            else if ("600_K".equals(k)) mappedH = "240";
                            tracks.add(new String[] { b, mappedH });
                        }
                    }
                    if (!tracks.isEmpty()) {
                        tracks.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
                        long audioBytes = !audioUrl.isEmpty() ? probeContentLength(audioUrl, DESKTOP_CHROME_UA) : 0L;
                        JSArray vOpts = new JSArray();
                        Set<Integer> pickedH = new HashSet<>();
                        String firstVUrl = "";
                        for (int i = 0; i < tracks.size() && vOpts.length() < 4; i++) {
                            String file = tracks.get(i)[0];
                            int h = Integer.parseInt(tracks.get(i)[1]);
                            if (i > 0 && pickedH.contains(h)) continue;
                            pickedH.add(h);
                            String vUrl = "https://v.redd.it/" + vidId + "/" + file;
                            if (firstVUrl.isEmpty()) firstVUrl = vUrl;
                            long vBytes = probeContentLength(vUrl, DESKTOP_CHROME_UA);
                            long tot = vBytes > 0 ? (vBytes + audioBytes) : 0L;
                            JSObject opt = new JSObject();
                            opt.put("key", i == 0 ? "best" : String.valueOf(h));
                            opt.put("labelAr", i == 0 ? ("أفضل جودة متاحة (" + h + "p)") : (h + "p"));
                            opt.put("labelEn", i == 0 ? ("Best Available Quality (" + h + "p)") : (h + "p"));
                            opt.put("descAr", !audioUrl.isEmpty() ? "MP4 · فيديو + صوت" : "MP4 · صامت");
                            opt.put("descEn", !audioUrl.isEmpty() ? "MP4 · Video + Audio" : "MP4 · Silent");
                            opt.put("sizeText", tot > 0 ? formatBytes(tot, true) : "—");
                            if (tot > 0) opt.put("sizeBytes", tot);
                            opt.put("height", h);
                            opt.put("directUrl", vUrl);
                            if (!audioUrl.isEmpty()) opt.put("audioUrl", audioUrl);
                            opt.put("userAgent", DESKTOP_CHROME_UA);
                            vOpts.put(opt);
                        }
                        JSObject out = new JSObject();
                        out.put("url", targetUrl);
                        out.put("title", cleanTitle);
                        out.put("author", author);
                        out.put("duration", formatDuration(durSec));
                        out.put("durationSec", durSec);
                        out.put("thumbnail", thumb);
                        out.put("platformAr", "ريديت");
                        out.put("platformEn", "Reddit");
                        out.put("engine", "direct");
                        out.put("videoOptions", vOpts);
                        out.put("audioOptions", !audioUrl.isEmpty() ? buildAudioOptions(durSec, audioUrl, DESKTOP_CHROME_UA, audioBytes) : new JSArray());
                        out.put("fallbackStreamUrl", firstVUrl);
                        out.put("fallbackAudioUrl", audioUrl);
                        out.put("previewUrl", firstVUrl);
                        return out;
                    }
                }
            }

            List<String> imgs = new ArrayList<>();
            Set<String> seenImg = new HashSet<>();
            Matcher im = Pattern.compile("https://i\\.redd\\.it/[A-Za-z0-9_-]+\\.(?:jpg|jpeg|png|webp|gif)", Pattern.CASE_INSENSITIVE).matcher(html);
            while (im.find() && imgs.size() < 12) {
                String u = im.group(0);
                if (seenImg.add(u)) imgs.add(u);
            }
            if (!imgs.isEmpty()) {
                JSArray imageOptions = new JSArray();
                JSArray mediaItems = new JSArray();
                for (int i = 0; i < imgs.size(); i++) {
                    String u = imgs.get(i);
                    long ib = i < 6 ? probeContentLength(u, DESKTOP_CHROME_UA) : 0L;
                    imageOptions.put(buildImageOption(i, imgs.size(), u, DESKTOP_CHROME_UA, ib));
                    mediaItems.put(buildMediaItem(i, "image", u, u, DESKTOP_CHROME_UA, ib));
                }
                JSObject out = new JSObject();
                out.put("url", targetUrl);
                out.put("title", cleanTitle);
                out.put("author", author);
                out.put("duration", imgs.size() > 1 ? (imgs.size() + " صور") : "—");
                out.put("durationSec", 0);
                out.put("thumbnail", imgs.get(0));
                out.put("platformAr", "ريديت");
                out.put("platformEn", "Reddit");
                out.put("engine", "direct-image");
                out.put("isPhotoPost", true);
                out.put("videoOptions", new JSArray());
                out.put("audioOptions", new JSArray());
                out.put("imageOptions", imageOptions);
                out.put("mediaItems", mediaItems);
                out.put("fallbackStreamUrl", imgs.get(0));
                return out;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private JSObject resolveVimeo(String rawUrl) {
        HttpURLConnection conn = null;
        try {
            String vidId = firstMatch(rawUrl, "vimeo\\.com/(?:video/|channels/[^/]+/|groups/[^/]+/videos/|album/\\d+/video/)?(\\d{5,})");
            if (vidId == null || vidId.isEmpty()) return null;
            String cfgUrl = "https://player.vimeo.com/video/" + vidId + "/config";
            conn = (HttpURLConnection) new URL(cfgUrl).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", DESKTOP_CHROME_UA);
            conn.setRequestProperty("Referer", "https://vimeo.com/");
            conn.setRequestProperty("Accept", "application/json");
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return null;
            String body = readStreamAsString(conn.getInputStream());
            JSONObject cfg = new JSONObject(body);
            JSONObject req = cfg.optJSONObject("request");
            JSONObject files = req != null ? req.optJSONObject("files") : null;
            JSONArray prog = files != null ? files.optJSONArray("progressive") : null;
            if (prog == null || prog.length() == 0) return null;

            JSONObject vidObj = cfg.optJSONObject("video");
            int durSec = vidObj != null ? vidObj.optInt("duration", 0) : 0;
            String title = vidObj != null ? vidObj.optString("title", "Vimeo Video").trim() : "Vimeo Video";
            if (title.length() > 90) title = title.substring(0, 90);
            JSONObject owner = vidObj != null ? vidObj.optJSONObject("owner") : null;
            String author = owner != null ? owner.optString("name", "Vimeo").trim() : "Vimeo";
            JSONObject thumbs = vidObj != null ? vidObj.optJSONObject("thumbs") : null;
            String thumb = "";
            if (thumbs != null) {
                thumb = thumbs.optString("1280", thumbs.optString("960", thumbs.optString("640", thumbs.optString("base", ""))));
            }

            List<JSONObject> sorted = new ArrayList<>();
            for (int i = 0; i < prog.length(); i++) {
                JSONObject p = prog.optJSONObject(i);
                if (p != null && !p.optString("url", "").isEmpty()) sorted.add(p);
            }
            if (sorted.isEmpty()) return null;
            sorted.sort((a, b) -> Integer.compare(b.optInt("height", 0), a.optInt("height", 0)));

            JSArray vOpts = new JSArray();
            Set<Integer> seenH = new HashSet<>();
            String firstUrl = "";
            for (int i = 0; i < sorted.size(); i++) {
                JSONObject p = sorted.get(i);
                String u = p.optString("url", "");
                int h = p.optInt("height", 0);
                if (i > 0 && h > 0 && seenH.contains(h)) continue;
                if (h > 0) seenH.add(h);
                if (firstUrl.isEmpty()) firstUrl = u;
                long sb = probeContentLength(u, DESKTOP_CHROME_UA);
                JSObject opt = new JSObject();
                opt.put("key", i == 0 ? "best" : String.valueOf(h > 0 ? h : i));
                opt.put("labelAr", i == 0 ? ("أفضل جودة متاحة" + (h > 0 ? " (" + h + "p)" : "")) : (h + "p"));
                opt.put("labelEn", i == 0 ? ("Best Available Quality" + (h > 0 ? " (" + h + "p)" : "")) : (h + "p"));
                opt.put("descAr", "MP4 · فيميو مباشر");
                opt.put("descEn", "MP4 · Vimeo Direct");
                opt.put("sizeText", sb > 0 ? formatBytes(sb, true) : "—");
                if (sb > 0) opt.put("sizeBytes", sb);
                if (h > 0) opt.put("height", h);
                opt.put("directUrl", u);
                opt.put("userAgent", DESKTOP_CHROME_UA);
                vOpts.put(opt);
            }
            if (vOpts.length() == 0) return null;

            JSObject out = new JSObject();
            out.put("url", rawUrl);
            out.put("title", title);
            out.put("author", author);
            out.put("duration", formatDuration(durSec));
            out.put("durationSec", durSec);
            out.put("thumbnail", thumb);
            out.put("platformAr", "فيميو");
            out.put("platformEn", "Vimeo");
            out.put("engine", "direct");
            out.put("videoOptions", vOpts);
            out.put("audioOptions", buildAudioOptions(durSec, firstUrl, DESKTOP_CHROME_UA, 0L));
            out.put("fallbackStreamUrl", firstUrl);
            out.put("fallbackAudioUrl", firstUrl);
            out.put("previewUrl", firstUrl);
            return out;
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return null;
    }

    private JSObject resolveSocialPageHtml(String targetUrl) {
        try {
            PageFetchResult fetched = fetchHtmlWithCookies(targetUrl, MOBILE_CHROME_UA, null);
            if (fetched == null || fetched.html == null || fetched.html.isEmpty()) return null;
            String html = fetched.html;
            String finalUrl = fetched.finalUrl != null ? fetched.finalUrl : targetUrl;
            String lower = finalUrl.toLowerCase(Locale.US);
            String platAr = "فيديو";
            String platEn = "Video";
            if (lower.contains("instagram.com")) { platAr = "إنستغرام"; platEn = "Instagram"; }
            else if (lower.contains("facebook.com") || lower.contains("fb.watch") || lower.contains("fb.com")) { platAr = "فيسبوك"; platEn = "Facebook"; }
            else if (lower.contains("reddit.com")) { platAr = "ريديت"; platEn = "Reddit"; }
            else if (lower.contains("vimeo.com")) { platAr = "فيميو"; platEn = "Vimeo"; }
            else if (lower.contains("soundcloud.com")) { platAr = "ساوند كلاود"; platEn = "SoundCloud"; }
            else if (lower.contains("threads.")) { platAr = "ثريدز"; platEn = "Threads"; }

            String videoUrl = firstMatch(html,
                "<meta[^>]+property=[\"']og:video:secure_url[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<meta[^>]+property=[\"']og:video[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:video:secure_url[\"']",
                "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:video[\"']",
                "\"playable_url_quality_hd\"\\s*:\\s*\"([^\"]+)\"",
                "\"playable_url\"\\s*:\\s*\"([^\"]+)\"",
                "\"hd_src\"\\s*:\\s*\"([^\"]+)\"",
                "\"sd_src\"\\s*:\\s*\"([^\"]+)\"",
                "\"video_url\"\\s*:\\s*\"([^\"]+)\"",
                "\"contentUrl\"\\s*:\\s*\"([^\"]+)\""
            );

            String title = firstMatch(html,
                "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<title>([^<]+)</title>"
            );
            String thumb = firstMatch(html,
                "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']"
            );
            if (thumb != null) thumb = unescapeHtmlAndJson(thumb);

            if (videoUrl != null && !videoUrl.isEmpty()) {
                videoUrl = unescapeHtmlAndJson(videoUrl);
                String vLow = videoUrl.toLowerCase(Locale.US);
                boolean looksHtmlPlayer = vLow.matches(".*player\\.vimeo\\.com/video/\\d+/?(?:\\?.*|$)")
                    || vLow.matches(".*/embed/[^/]*/?(?:\\?.*|$)")
                    || vLow.matches(".*\\.(?:html?|php)(?:\\?.*|$)");
                if (!videoUrl.startsWith("http") || looksHtmlPlayer) videoUrl = null;
            }

            if (videoUrl == null || videoUrl.isEmpty()) {
                if (thumb != null && thumb.startsWith("http") && !thumb.contains("rsrc.php")) {
                    if (title == null || title.trim().isEmpty()) title = platEn + " Photo";
                    else title = unescapeHtmlAndJson(title).trim();
                    long iBytes = probeContentLength(thumb, MOBILE_CHROME_UA);
                    JSArray imageOptions = new JSArray();
                    JSArray mediaItems = new JSArray();
                    imageOptions.put(buildImageOption(0, 1, thumb, MOBILE_CHROME_UA, iBytes));
                    mediaItems.put(buildMediaItem(0, "image", thumb, thumb, MOBILE_CHROME_UA, iBytes));

                    JSObject out = new JSObject();
                    out.put("url", targetUrl);
                    out.put("title", title.length() > 85 ? title.substring(0, 85) : title);
                    out.put("author", platEn);
                    out.put("duration", "—");
                    out.put("durationSec", 0);
                    out.put("thumbnail", thumb);
                    out.put("platformAr", platAr);
                    out.put("platformEn", platEn);
                    out.put("engine", "direct-image");
                    out.put("isPhotoPost", true);
                    out.put("videoOptions", new JSArray());
                    out.put("audioOptions", new JSArray());
                    out.put("imageOptions", imageOptions);
                    out.put("mediaItems", mediaItems);
                    out.put("fallbackStreamUrl", thumb);
                    out.put("fallbackAudioUrl", "");
                    return out;
                }
                return null;
            }

            if (title == null || title.trim().isEmpty()) title = platEn + " Video";
            else title = unescapeHtmlAndJson(title).trim();

            long videoBytes = probeContentLength(videoUrl, MOBILE_CHROME_UA);

            JSArray vOpts = new JSArray();
            JSObject opt = new JSObject();
            opt.put("key", "best");
            opt.put("labelAr", "أفضل جودة متاحة (MP4)");
            opt.put("labelEn", "Best Available Quality (MP4)");
            opt.put("descAr", "MP4 · حفظ مباشر");
            opt.put("descEn", "MP4 · Direct Save");
            opt.put("sizeText", videoBytes > 0 ? formatBytes(videoBytes, true) : "—");
            if (videoBytes > 0) opt.put("sizeBytes", videoBytes);
            opt.put("directUrl", videoUrl);
            opt.put("userAgent", MOBILE_CHROME_UA);
            vOpts.put(opt);

            JSObject out = new JSObject();
            out.put("url", targetUrl);
            out.put("title", title.length() > 85 ? title.substring(0, 85) : title);
            out.put("author", platEn);
            out.put("duration", "—");
            out.put("durationSec", 0);
            out.put("thumbnail", thumb != null ? thumb : "");
            out.put("platformAr", platAr);
            out.put("platformEn", platEn);
            out.put("engine", "direct");
            out.put("videoOptions", vOpts);
            out.put("audioOptions", buildAudioOptions(0, videoUrl, MOBILE_CHROME_UA, 0L));
            out.put("fallbackStreamUrl", videoUrl);
            out.put("fallbackAudioUrl", videoUrl);
            out.put("previewUrl", videoUrl);
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    private JSObject buildImageOption(int idx, int total, String imgUrl, String ua, long bytes) {
        JSObject opt = new JSObject();
        opt.put("key", total <= 1 ? "best" : ("img_" + (idx + 1)));
        opt.put("labelAr", total <= 1 ? "الصورة بأعلى دقة" : ("صورة رقم " + (idx + 1) + " (جودة أصلية)"));
        opt.put("labelEn", total <= 1 ? "Full Resolution Photo" : ("Photo #" + (idx + 1) + " (Original)"));
        opt.put("descAr", "صورة · حفظ مباشر في المعرض");
        opt.put("descEn", "Image · Direct Save");
        opt.put("sizeText", bytes > 0 ? formatBytes(bytes, true) : "—");
        if (bytes > 0) opt.put("sizeBytes", bytes);
        opt.put("directUrl", imgUrl);
        opt.put("userAgent", ua);
        opt.put("isImage", true);
        return opt;
    }

    private JSObject buildMediaItem(int idx, String type, String url, String thumb, String ua, long bytes) {
        JSObject m = new JSObject();
        m.put("index", idx);
        m.put("type", type);
        m.put("directUrl", url);
        m.put("thumbnail", thumb != null && !thumb.isEmpty() ? thumb : url);
        m.put("userAgent", ua);
        m.put("sizeText", bytes > 0 ? formatBytes(bytes, true) : "—");
        if (bytes > 0) m.put("sizeBytes", bytes);
        return m;
    }

    private JSObject buildDirectImageResult(String directUrl, String platAr, String platEn) {
        long directBytes = probeContentLength(directUrl, MOBILE_CHROME_UA);
        JSArray imageOptions = new JSArray();
        JSArray mediaItems = new JSArray();
        imageOptions.put(buildImageOption(0, 1, directUrl, MOBILE_CHROME_UA, directBytes));
        mediaItems.put(buildMediaItem(0, "image", directUrl, directUrl, MOBILE_CHROME_UA, directBytes));

        String name = "image-file";
        try {
            String path = new URL(directUrl).getPath();
            String last = path.substring(path.lastIndexOf('/') + 1);
            if (!last.isEmpty()) name = last.replaceFirst("\\.[^.]+$", "");
        } catch (Exception ignored) {}

        JSObject out = new JSObject();
        out.put("url", directUrl);
        out.put("title", name);
        out.put("author", platEn);
        out.put("duration", "—");
        out.put("durationSec", 0);
        out.put("thumbnail", directUrl);
        out.put("platformAr", platAr);
        out.put("platformEn", platEn);
        out.put("engine", "direct-image");
        out.put("isPhotoPost", true);
        out.put("videoOptions", new JSArray());
        out.put("audioOptions", new JSArray());
        out.put("imageOptions", imageOptions);
        out.put("mediaItems", mediaItems);
        out.put("fallbackStreamUrl", directUrl);
        out.put("fallbackAudioUrl", "");
        return out;
    }

    private JSObject buildDirectResult(String directUrl, String platAr, String platEn, boolean audioOnly) {
        long directBytes = probeContentLength(directUrl, MOBILE_CHROME_UA);

        JSArray vOpts = new JSArray();
        JSObject opt = new JSObject();
        opt.put("key", "best");
        opt.put("labelAr", "الجودة الأصلية (ملف مباشر)");
        opt.put("labelEn", "Original Quality (Direct File)");
        opt.put("descAr", audioOnly ? "ملف صوتي مباشر" : "ملف فيديو مباشر");
        opt.put("descEn", audioOnly ? "Direct Audio" : "Direct Video");
        opt.put("sizeText", directBytes > 0 ? formatBytes(directBytes, true) : "—");
        if (directBytes > 0) opt.put("sizeBytes", directBytes);
        opt.put("directUrl", directUrl);
        opt.put("userAgent", MOBILE_CHROME_UA);
        vOpts.put(opt);

        String name = "media-file";
        try {
            String path = new URL(directUrl).getPath();
            String last = path.substring(path.lastIndexOf('/') + 1);
            if (!last.isEmpty()) name = last.replaceFirst("\\.[^.]+$", "");
        } catch (Exception ignored) {}

        JSObject out = new JSObject();
        out.put("url", directUrl);
        out.put("title", name);
        out.put("author", platEn);
        out.put("duration", "—");
        out.put("durationSec", 0);
        out.put("thumbnail", "");
        out.put("platformAr", platAr);
        out.put("platformEn", platEn);
        out.put("engine", "direct");
        out.put("videoOptions", vOpts);
        out.put("audioOptions", buildAudioOptions(0, directUrl, MOBILE_CHROME_UA, audioOnly ? directBytes : 0L));
        out.put("fallbackStreamUrl", directUrl);
        out.put("fallbackAudioUrl", directUrl);
        if (!audioOnly) out.put("previewUrl", directUrl);
        return out;
    }

    private JSArray buildAudioOptions(int durSec, String directAudioUrl, String ua, long exactAudioBytes) {
        long resolvedAudioBytes = exactAudioBytes;
        String lower = directAudioUrl != null ? directAudioUrl.toLowerCase(Locale.US) : "";
        if (resolvedAudioBytes <= 0 && !lower.isEmpty() && (lower.contains("mime=audio") || lower.contains("tikwm") || isAudioUrl(lower))) {
            resolvedAudioBytes = probeContentLength(directAudioUrl, ua);
        }

        // Preserve 4-arg overload for existing social extractors
        return buildAudioOptions(durSec, directAudioUrl, "", ua, resolvedAudioBytes, 0L, "");
    }

    private JSArray buildAudioOptions(
        int durSec,
        String m4aAudioUrl,
        String opusAudioUrl,
        String ua,
        long resolvedM4aBytes,
        long resolvedOpusBytes,
        String progFallbackUrl
    ) {
        JSArray arr = new JSArray();
        String primaryUrl = (m4aAudioUrl != null && !m4aAudioUrl.isEmpty())
            ? m4aAudioUrl
            : ((opusAudioUrl != null && !opusAudioUrl.isEmpty()) ? opusAudioUrl : (progFallbackUrl != null ? progFallbackUrl : ""));
        String opusEffectiveUrl = (opusAudioUrl != null && !opusAudioUrl.isEmpty()) ? opusAudioUrl : primaryUrl;
        String lowerPrimary = primaryUrl.toLowerCase(Locale.US);

        String[][] specs = {
            { "mp3-320", "MP3 – جودة عالية (320 kbps)", "MP3 – High Quality (320 kbps)", "صوت نقي", "Purest Audio", "320" },
            { "mp3-192", "MP3 – جودة متوسطة (192 kbps)", "MP3 – Medium Quality (192 kbps)", "جودة معيارية", "Standard Quality", "192" },
            { "m4a", "M4A – صوت AAC أصلي", "M4A – Original AAC Audio", "M4A / AAC", "M4A / AAC", "128" },
            { "opus", "Opus – صوت مضغوط حديث", "Opus – Modern Compressed", "Opus · حجم أصغر", "Opus · Smaller Size", "128" }
        };
        for (String[] s : specs) {
            int kbps = Integer.parseInt(s[5]);
            long bytes = 0L;
            boolean isExact = false;
            String optUrl = "opus".equals(s[0]) ? opusEffectiveUrl : primaryUrl;

            if ("m4a".equals(s[0]) && resolvedM4aBytes > 0) {
                bytes = resolvedM4aBytes;
                isExact = true;
            } else if ("opus".equals(s[0]) && resolvedOpusBytes > 0) {
                bytes = resolvedOpusBytes;
                isExact = true;
            } else if (resolvedM4aBytes > 0 && isAudioUrl(lowerPrimary)) {
                bytes = resolvedM4aBytes;
                isExact = true;
            } else if (durSec > 0) {
                bytes = (kbps * 1000L * durSec) / 8L;
            }

            JSObject o = new JSObject();
            o.put("key", s[0]);
            o.put("labelAr", s[1]);
            o.put("labelEn", s[2]);
            o.put("descAr", s[3]);
            o.put("descEn", s[4]);
            o.put("sizeText", bytes > 0 ? formatBytes(bytes, isExact) : "—");
            if (bytes > 0) o.put("sizeBytes", bytes);
            o.put("directUrl", optUrl);
            o.put("userAgent", ua);
            arr.put(o);
        }
        return arr;
    }

    private static String replaceFileExt(String filename, String newExtWithDot) {
        int dot = filename.lastIndexOf('.');
        String stem = dot > 0 ? filename.substring(0, dot) : filename;
        return stem + newExtWithDot;
    }

    private static boolean isMp4OrM4aHeader(File f) {
        if (f == null || !f.exists() || f.length() < 8) return false;
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] h = new byte[12];
            int n = fis.read(h);
            if (n < 8) return false;
            String box = new String(h, 4, 4, StandardCharsets.US_ASCII);
            return "ftyp".equals(box) || "moov".equals(box) || "styp".equals(box) || "mdat".equals(box);
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isOggHeader(File f) {
        if (f == null || !f.exists() || f.length() < 4) return false;
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] h = new byte[4];
            if (fis.read(h) < 4) return false;
            return h[0] == 'O' && h[1] == 'g' && h[2] == 'g' && h[3] == 'S';
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isWebmHeader(File f) {
        if (f == null || !f.exists() || f.length() < 4) return false;
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] h = new byte[4];
            if (fis.read(h) < 4) return false;
            return (h[0] & 0xFF) == 0x1A && (h[1] & 0xFF) == 0x45 && (h[2] & 0xFF) == 0xDF && (h[3] & 0xFF) == 0xA3;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isWebmOrOggHeader(File f) {
        return isWebmHeader(f) || isOggHeader(f);
    }

    private static boolean isAdtsAacHeader(File f) {
        if (f == null || !f.exists() || f.length() < 4) return false;
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] h = new byte[4];
            if (fis.read(h) < 4) return false;
            return (h[0] & 0xFF) == 0xFF && (h[1] & 0xF6) == 0xF0;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isMp3Header(File f) {
        if (f == null || !f.exists() || f.length() < 4) return false;
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] h = new byte[10];
            int n = fis.read(h);
            if (n < 4) return false;
            if (h[0] == 'I' && h[1] == 'D' && h[2] == '3') {
                // Guard against unstripped YouTube HLS AAC ADTS segments that also start with ID3 PRIV tags
                if (n >= 10) {
                    int tagSize = ((h[6] & 0x7F) << 21) | ((h[7] & 0x7F) << 14) | ((h[8] & 0x7F) << 7) | (h[9] & 0x7F);
                    long after = 10L + tagSize;
                    if (after >= 10L && after + 2 < f.length()) {
                        try (FileInputStream fis2 = new FileInputStream(f)) {
                            long skipped = 0L;
                            while (skipped < after) {
                                long s = fis2.skip(after - skipped);
                                if (s <= 0) break;
                                skipped += s;
                            }
                            byte[] a = new byte[2];
                            if (fis2.read(a) == 2 && (a[0] & 0xFF) == 0xFF && (a[1] & 0xF6) == 0xF0) {
                                return false;
                            }
                        } catch (Exception ignored) {}
                    }
                }
                return true;
            }
            return (h[0] & 0xFF) == 0xFF && (h[1] & 0xE0) == 0xE0 && (h[1] & 0x06) != 0x00 && ((h[2] >> 4) & 0x0F) != 0x0F;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isHlsManifestUrl(String urlStr) {
        if (urlStr == null || urlStr.isEmpty()) return false;
        String lower = urlStr.toLowerCase(Locale.US);
        return lower.contains(".m3u8") || lower.contains("manifest.googlevideo.com/api/manifest/hls");
    }

    private static boolean isFakeTextOrHtml(File f) {
        if (f == null || !f.exists() || f.length() < 16) return true;
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] h = new byte[256];
            int n = fis.read(h);
            if (n <= 0) return true;
            String head = new String(h, 0, n, StandardCharsets.UTF_8).trim().toLowerCase(Locale.US);
            return head.startsWith("<!doctype")
                || head.startsWith("<html")
                || head.startsWith("<head")
                || head.startsWith("<?xml")
                || head.startsWith("{\"error")
                || head.startsWith("{\"status\":\"error")
                || head.startsWith("403 forbidden")
                || head.startsWith("access denied");
        } catch (Exception ignored) {
            return true;
        }
    }

    private static String detectImageExtension(File f) {
        if (f == null || !f.exists() || f.length() < 12) return null;
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] h = new byte[12];
            int n = fis.read(h);
            if (n < 4) return null;
            if ((h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
                return ".jpg";
            }
            if ((h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') {
                return ".png";
            }
            if (h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8') {
                return ".gif";
            }
            if (n >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
                return ".webp";
            }
        } catch (Exception ignored) {}
        return null;
    }

    private File extractCleanAudioFile(
        File rawInput,
        File workDir,
        String preferTargetExt,
        String stem,
        AtomicBoolean cancelled
    ) {
        if (rawInput == null || !rawInput.exists() || rawInput.length() < 256) return rawInput;
        try {
            if (isMp3Header(rawInput)) return rawInput;
            if ("opus".equalsIgnoreCase(preferTargetExt) && isOggHeader(rawInput)) return rawInput;

            File outM4a = new File(workDir, stem + "_clean.m4a");
            if (outM4a.exists()) outM4a.delete();

            if (isAdtsAacHeader(rawInput) && remuxAdtsAacToM4a(rawInput, outM4a)) {
                return outM4a;
            }
            if ("opus".equalsIgnoreCase(preferTargetExt) && isWebmHeader(rawInput)) {
                File outOgg = new File(workDir, stem + "_clean.ogg");
                if (outOgg.exists()) outOgg.delete();
                if (remuxWebmOpusToOgg(rawInput, outOgg)) {
                    return outOgg;
                }
            }
            // Strip any video tracks from MP4/M4A containers first so encoders operate on pure compact audio
            if (demuxAudioToM4a(rawInput, outM4a)) {
                return outM4a;
            }
            // Normalize WebM/Vorbis/Opus/MKV/video-audio containers into clean M4A via MediaCodec
            if (transcodeAudioOnDeviceToM4a(rawInput, outM4a, cancelled)) {
                return outM4a;
            }
        } catch (Exception ignored) {}
        return rawInput;
    }

    private static File ensureTypedAudioFile(File workDir, File rawFile, String fallbackExtWithDot, String baseStem) throws Exception {
        String ext = (fallbackExtWithDot != null && fallbackExtWithDot.startsWith(".")) ? fallbackExtWithDot : ".m4a";
        if (isMp3Header(rawFile)) {
            ext = ".mp3";
        } else if (isAdtsAacHeader(rawFile)) {
            ext = ".aac";
        } else if (isMp4OrM4aHeader(rawFile)) {
            ext = ".m4a";
        } else if (isOggHeader(rawFile)) {
            ext = ".ogg";
        } else if (isWebmHeader(rawFile)) {
            ext = ".webm";
        }
        File target = new File(workDir, baseStem + ext);
        if (target.getAbsolutePath().equals(rawFile.getAbsolutePath())) {
            return rawFile;
        }
        if (target.exists()) target.delete();
        if (!rawFile.renameTo(target)) {
            copyFile(rawFile, target);
            rawFile.delete();
        }
        return target;
    }

    private boolean transcodeAudioViaServer(
        File srcFile,
        File destFile,
        String transcodeUrl,
        String qualityKey,
        AtomicBoolean cancelled
    ) {
        if (srcFile == null || !srcFile.exists() || srcFile.length() == 0) return false;
        if (srcFile.length() > 145L * 1024L * 1024L) return false;
        HttpURLConnection conn = null;
        HttpURLConnection healthConn = null;
        try {
            URL baseU = new URL(transcodeUrl);
            String healthUrl = baseU.getProtocol() + "://" + baseU.getAuthority() + "/api/health";
            healthConn = (HttpURLConnection) new URL(healthUrl).openConnection();
            healthConn.setInstanceFollowRedirects(false);
            healthConn.setRequestMethod("GET");
            healthConn.setConnectTimeout(2000);
            healthConn.setReadTimeout(2500);
            int hCode = healthConn.getResponseCode();
            String hCt = healthConn.getContentType() != null ? healthConn.getContentType().toLowerCase(Locale.US) : "";
            healthConn.disconnect();
            healthConn = null;
            if (hCode != 200 || !hCt.contains("json")) {
                return false;
            }

            String sep = transcodeUrl.contains("?") ? "&" : "?";
            String fullUrl = transcodeUrl + sep + "quality=" + URLEncoder.encode(qualityKey, "UTF-8");
            URL u = new URL(fullUrl);
            conn = (HttpURLConnection) u.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(90000);
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(srcFile.length());
            conn.setRequestProperty("Content-Type", "application/octet-stream");
            conn.setRequestProperty("X-Audio-Quality", qualityKey);
            conn.setRequestProperty("Accept", "audio/*, application/octet-stream");

            try (InputStream in = new BufferedInputStream(new FileInputStream(srcFile), 32768);
                 OutputStream out = new BufferedOutputStream(conn.getOutputStream(), 32768)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) {
                    if (cancelled.get()) return false;
                    out.write(buf, 0, n);
                }
                out.flush();
            }

            int code = conn.getResponseCode();
            String ct = conn.getContentType() != null ? conn.getContentType().toLowerCase(Locale.US) : "";
            if (code < 200 || code >= 300 || ct.contains("text/html") || ct.contains("application/json")) {
                return false;
            }

            try (InputStream in = new BufferedInputStream(conn.getInputStream(), 32768);
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(destFile), 32768)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) {
                    if (cancelled.get()) {
                        destFile.delete();
                        return false;
                    }
                    out.write(buf, 0, n);
                }
                out.flush();
            }
            if (!destFile.exists() || destFile.length() <= 512 || isFakeTextOrHtml(destFile)) {
                if (destFile.exists()) destFile.delete();
                return false;
            }
            return true;
        } catch (Exception ignored) {
            if (destFile.exists()) destFile.delete();
            return false;
        } finally {
            if (healthConn != null) healthConn.disconnect();
            if (conn != null) conn.disconnect();
        }
    }

    private long parseContentRangeTotal(String contentRange) {
        if (contentRange == null) return -1L;
        int slash = contentRange.lastIndexOf('/');
        if (slash < 0 || slash + 1 >= contentRange.length()) return -1L;
        return parseLongSafe(contentRange.substring(slash + 1).trim());
    }

    private void downloadFile(
        String urlStr,
        String userAgent,
        File destFile,
        String jobId,
        String phase,
        double startPct,
        double endPct,
        AtomicBoolean cancelled,
        AtomicBoolean paused
    ) throws Exception {
        String activeUa = (userAgent != null && !userAgent.trim().isEmpty()) ? userAgent : DESKTOP_CHROME_UA;
        if (isHlsManifestUrl(urlStr)) {
            if (!downloadHlsAudioToAac(urlStr, activeUa, destFile, jobId, phase, startPct, endPct, cancelled, paused)) {
                throw new Exception("HLS_AUDIO_DOWNLOAD_FAILED");
            }
            return;
        }
        String lowerUrl = urlStr != null ? urlStr.toLowerCase(Locale.US) : "";
        boolean isGoogleVideo = lowerUrl.contains("googlevideo.com");
        boolean isLikelyImage = lowerUrl.matches(".*\\.(?:jpe?g|png|webp|gif|svg)(?:\\?.*)?$")
            || (destFile != null && destFile.getName().toLowerCase(Locale.US).contains("raw_image"));

        if (isGoogleVideo || !isLikelyImage) {
            if (downloadGoogleVideoChunked(urlStr, activeUa, destFile, jobId, phase, startPct, endPct, cancelled, paused)) {
                return;
            }
        }

        long existingBytes = (destFile != null && destFile.exists()) ? destFile.length() : 0L;
        String rangeHeader = existingBytes > 0L ? ("bytes=" + existingBytes + "-") : null;

        HttpURLConnection conn = null;
        try {
            conn = openConnectionFollowingRedirects(urlStr, activeUa, 30000, "GET", true, rangeHeader);
            int code = conn.getResponseCode();
            if (code == 416 && existingBytes > 0L) {
                emitProgress(jobId, phase, endPct, null, null);
                return;
            }
            String ct = conn.getContentType() != null ? conn.getContentType().toLowerCase(Locale.US) : "";
            if (code == 403 || code == 400 || ct.contains("text/html")) {
                String[] retryUas = isGoogleVideo
                    ? new String[] { IOS_YT_UA, ANDROID_MUSIC_UA, ANDROID_YT_UA, ANDROID_VR_UA, MOBILE_CHROME_UA }
                    : new String[] { FB_EXTERNAL_HIT_UA, MOBILE_CHROME_UA, DESKTOP_CHROME_UA };
                for (String retryUa : retryUas) {
                    conn.disconnect();
                    conn = openConnectionFollowingRedirects(urlStr, retryUa, 30000, "GET", false, rangeHeader);
                    code = conn.getResponseCode();
                    if (code == 416 && existingBytes > 0L) {
                        emitProgress(jobId, phase, endPct, null, null);
                        return;
                    }
                    ct = conn.getContentType() != null ? conn.getContentType().toLowerCase(Locale.US) : "";
                    if ((code >= 200 && code < 300 || code == 206) && !ct.contains("text/html")) {
                        activeUa = retryUa;
                        break;
                    }
                }
            }
            if ((code < 200 || code >= 300) && code != 206 && existingBytes > 0L) {
                conn.disconnect();
                rangeHeader = null;
                existingBytes = 0L;
                conn = openConnectionFollowingRedirects(urlStr, activeUa, 30000, "GET", true, null);
                code = conn.getResponseCode();
                ct = conn.getContentType() != null ? conn.getContentType().toLowerCase(Locale.US) : "";
            }
            if (code < 200 || (code >= 300 && code != 206)) {
                throw new Exception("HTTP_" + code);
            }
            if (ct.contains("text/html")) {
                throw new Exception("INVALID_MEDIA_HTML");
            }

            boolean isAppend = (code == 206 && existingBytes > 0L);
            long contentLen = conn.getContentLengthLong();
            long total = isAppend ? parseContentRangeTotal(conn.getHeaderField("Content-Range")) : contentLen;
            if (isAppend && total <= 0L && contentLen > 0L) {
                total = existingBytes + contentLen;
            }
            long downloaded = isAppend ? existingBytes : 0L;
            long lastTick = System.currentTimeMillis();
            long lastBytes = downloaded;

            try (InputStream in = new BufferedInputStream(conn.getInputStream(), 32768);
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(destFile, isAppend), 32768)) {
                byte[] buf = new byte[16384];
                int read;
                while ((read = in.read(buf)) != -1) {
                    if (cancelled.get()) throw new Exception("CANCELLED");
                    if (paused != null && paused.get()) {
                        out.flush();
                        throw new Exception("PAUSED");
                    }
                    out.write(buf, 0, read);
                    downloaded += read;

                    long now = System.currentTimeMillis();
                    if (now - lastTick >= 220) {
                        double dt = (now - lastTick) / 1000.0;
                        long delta = downloaded - lastBytes;
                        double bps = dt > 0 ? delta / dt : 0;
                        String mbps = String.format(Locale.US, "%.1f", Math.max(0.1, bps / (1024.0 * 1024.0)));
                        double pct = total > 0
                            ? Math.min(endPct, startPct + ((double) downloaded / (double) total) * (endPct - startPct))
                            : startPct;
                        Integer eta = (total > 0 && bps > 0)
                            ? Math.max(1, (int) Math.round((total - downloaded) / bps))
                            : null;
                        emitProgress(jobId, phase, pct, mbps, eta, downloaded, total > 0 ? total : -1L);
                        lastTick = now;
                        lastBytes = downloaded;
                    }
                }
                out.flush();
            }

            // Resume with Range header if upstream closed early before Content-Length
            int rangeRetries = 0;
            while (total > 0 && downloaded < total && rangeRetries < 2) {
                if (cancelled.get()) throw new Exception("CANCELLED");
                if (paused != null && paused.get()) throw new Exception("PAUSED");
                rangeRetries++;
                conn.disconnect();
                conn = openConnectionFollowingRedirects(urlStr, activeUa, 30000, "GET", true, "bytes=" + downloaded + "-" + (total - 1));
                int rCode = conn.getResponseCode();
                if (rCode != 206 && rCode != 200) break;
                try (InputStream in = new BufferedInputStream(conn.getInputStream(), 32768);
                     OutputStream out = new BufferedOutputStream(new FileOutputStream(destFile, rCode == 206), 32768)) {
                    if (rCode == 200) downloaded = 0;
                    byte[] buf = new byte[16384];
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        if (cancelled.get()) throw new Exception("CANCELLED");
                        if (paused != null && paused.get()) {
                            out.flush();
                            throw new Exception("PAUSED");
                        }
                        out.write(buf, 0, read);
                        downloaded += read;
                        long now = System.currentTimeMillis();
                        if (now - lastTick >= 220) {
                            double dt = (now - lastTick) / 1000.0;
                            long delta = downloaded - lastBytes;
                            double bps = dt > 0 ? delta / dt : 0;
                            String mbps = String.format(Locale.US, "%.1f", Math.max(0.1, bps / (1024.0 * 1024.0)));
                            double pct = total > 0
                                ? Math.min(endPct, startPct + ((double) downloaded / (double) total) * (endPct - startPct))
                                : endPct;
                            Integer eta = (total > 0 && bps > 0)
                                ? Math.max(1, (int) Math.round((total - downloaded) / bps))
                                : null;
                            emitProgress(jobId, phase, pct, mbps, eta, downloaded, total > 0 ? total : -1L);
                            lastTick = now;
                            lastBytes = downloaded;
                        }
                    }
                    out.flush();
                }
            }

            if (isFakeTextOrHtml(destFile)) {
                if (destFile.exists()) destFile.delete();
                throw new Exception("INVALID_MEDIA_HTML");
            }
            emitProgress(jobId, phase, endPct, null, null);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private boolean downloadHlsAudioToAac(
        String manifestUrl,
        String preferredUa,
        File destFile,
        String jobId,
        String phase,
        double startPct,
        double endPct,
        AtomicBoolean cancelled,
        AtomicBoolean paused
    ) throws Exception {
        String activeUa = (preferredUa != null && !preferredUa.trim().isEmpty()) ? preferredUa : IOS_YT_UA;
        String playlistText = "";
        HttpURLConnection mConn = null;
        try {
            mConn = openConnectionFollowingRedirects(manifestUrl, activeUa, 10000, "GET", false);
            if (mConn.getResponseCode() != 200) return false;
            playlistText = readStreamAsString(mConn.getInputStream());
        } finally {
            if (mConn != null) mConn.disconnect();
        }
        if (playlistText == null || !playlistText.contains("#EXTM3U")) return false;

        // If this is a master playlist, pick the highest-quality TYPE=AUDIO stream URI (YouTube IOS HLS gives pure ADTS AAC)
        if (playlistText.contains("#EXT-X-MEDIA") || playlistText.contains("#EXT-X-STREAM-INF")) {
            String bestAudioUri = "";
            int bestRank = Integer.MIN_VALUE;
            String[] lines = playlistText.split("\\r?\\n");
            for (String line : lines) {
                String t = line.trim();
                if (t.startsWith("#EXT-X-MEDIA") && t.contains("TYPE=AUDIO") && t.contains("URI=\"")) {
                    Matcher um = Pattern.compile("URI=\"([^\"]+)\"").matcher(t);
                    if (!um.find()) continue;
                    String uri = um.group(1);
                    String tl = t.toLowerCase(Locale.US);
                    String ul = normalizeXtagsLower(uri);
                    int rank = 0;
                    if (tl.contains("original") || tl.contains("الأصل") || tl.contains("أصلي") || ul.contains("acont=original")) {
                        rank += 50_000;
                    }
                    if (tl.contains("auto-dubbed") || tl.contains("auto dubbed") || tl.contains("مدبلج تلقائ") || ul.contains("acont=dubbed-auto") || ul.contains("acont=auto-dubbed")) {
                        rank -= 50_000;
                    } else if (tl.contains("dubbed") || tl.contains("مدبلج") || ul.contains("acont=dubbed")) {
                        rank -= 30_000;
                    } else if (tl.contains("descriptive") || tl.contains("وصف") || ul.contains("acont=descriptive")) {
                        rank -= 20_000;
                    }
                    if (t.contains("DEFAULT=YES")) rank += 2_000;
                    if (t.contains("AUTOSELECT=YES")) rank += 500;
                    if (t.contains("GROUP-ID=\"234\"")) rank += 300;
                    else if (t.contains("GROUP-ID=\"233\"")) rank += 100;
                    if (rank > bestRank) {
                        bestRank = rank;
                        bestAudioUri = uri;
                    }
                }
            }
            if (bestAudioUri.isEmpty()) {
                for (String line : lines) {
                    String t = line.trim();
                    if (!t.isEmpty() && !t.startsWith("#")) {
                        bestAudioUri = t;
                        break;
                    }
                }
            }
            if (bestAudioUri.isEmpty()) return false;
            String resolvedMediaUrl = new URL(new URL(manifestUrl), bestAudioUri).toString();
            HttpURLConnection pConn = null;
            try {
                pConn = openConnectionFollowingRedirects(resolvedMediaUrl, activeUa, 10000, "GET", false);
                if (pConn.getResponseCode() != 200) return false;
                playlistText = readStreamAsString(pConn.getInputStream());
                manifestUrl = resolvedMediaUrl;
            } finally {
                if (pConn != null) pConn.disconnect();
            }
        }

        List<String> segUrls = new ArrayList<>();
        String initMapUrl = "";
        URL baseUrl = new URL(manifestUrl);
        for (String line : playlistText.split("\\r?\\n")) {
            String t = line.trim();
            if (t.startsWith("#EXT-X-MAP") && initMapUrl.isEmpty()) {
                Matcher mm = Pattern.compile("URI=\"([^\"]+)\"").matcher(t);
                if (mm.find()) {
                    initMapUrl = new URL(baseUrl, mm.group(1)).toString();
                }
                continue;
            }
            if (t.isEmpty() || t.startsWith("#")) continue;
            segUrls.add(new URL(baseUrl, t).toString());
        }
        if (segUrls.isEmpty()) return false;

        long totalBytes = 0L;
        long startMs = System.currentTimeMillis();
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(destFile, false), 32768)) {
            if (!initMapUrl.isEmpty()) {
                for (int attempt = 0; attempt < 3; attempt++) {
                    HttpURLConnection mapConn = null;
                    try {
                        mapConn = openConnectionFollowingRedirects(initMapUrl, activeUa, 10000, "GET", false);
                        if (mapConn.getResponseCode() == 200) {
                            try (InputStream min = new BufferedInputStream(mapConn.getInputStream(), 16384)) {
                                byte[] mbuf = new byte[16384];
                                int mn;
                                while ((mn = min.read(mbuf)) != -1) {
                                    if (cancelled.get()) throw new Exception("CANCELLED");
                                    out.write(mbuf, 0, mn);
                                    totalBytes += mn;
                                }
                            }
                            break;
                        }
                    } catch (Exception me) {
                        if ("CANCELLED".equals(me.getMessage()) || cancelled.get()) throw me;
                    } finally {
                        if (mapConn != null) mapConn.disconnect();
                    }
                }
            }
            for (int idx = 0; idx < segUrls.size(); idx++) {
                if (cancelled.get()) throw new Exception("CANCELLED");
                if (paused != null && paused.get()) throw new Exception("PAUSED");
                String segUrl = segUrls.get(idx);
                byte[] segBytes = null;
                Exception lastSegErr = null;
                long[] segBackoff = new long[] { 350L, 800L, 1600L, 3000L, 5000L, 7000L };
                for (int attempt = 0; attempt < segBackoff.length; attempt++) {
                    HttpURLConnection sConn = null;
                    try {
                        sConn = openConnectionFollowingRedirects(segUrl, activeUa, 25000, "GET", false);
                        int sCode = sConn.getResponseCode();
                        if (sCode != 200) {
                            throw new Exception("HTTP_" + sCode);
                        }
                        ByteArrayOutputStream bos = new ByteArrayOutputStream(65536);
                        try (InputStream sin = new BufferedInputStream(sConn.getInputStream(), 16384)) {
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = sin.read(buf)) != -1) {
                                if (cancelled.get()) throw new Exception("CANCELLED");
                                if (paused != null && paused.get()) throw new Exception("PAUSED");
                                bos.write(buf, 0, n);
                            }
                        }
                        segBytes = bos.toByteArray();
                        break;
                    } catch (Exception se) {
                        if ("CANCELLED".equals(se.getMessage()) || cancelled.get()) throw se;
                        if ("PAUSED".equals(se.getMessage()) || (paused != null && paused.get())) throw se;
                        lastSegErr = se;
                    } finally {
                        if (sConn != null) sConn.disconnect();
                    }
                    if (attempt < segBackoff.length - 1) {
                        sleepChunkAbortable(segBackoff[attempt], cancelled, paused);
                    }
                }
                if (segBytes == null || segBytes.length == 0) {
                    if (cancelled.get() && destFile.exists()) destFile.delete();
                    throw (lastSegErr != null ? lastSegErr : new Exception("HLS_SEGMENT_FAILED"));
                }

                // Strip leading ID3v2 PRIV timestamp header so ADTS AAC frames (0xFF 0xF1) concatenate seamlessly
                int offset = 0;
                if (segBytes.length >= 10 && segBytes[0] == 'I' && segBytes[1] == 'D' && segBytes[2] == '3') {
                    int id3Size = ((segBytes[6] & 0x7F) << 21)
                        | ((segBytes[7] & 0x7F) << 14)
                        | ((segBytes[8] & 0x7F) << 7)
                        | (segBytes[9] & 0x7F);
                    if (10 + id3Size < segBytes.length) {
                        offset = 10 + id3Size;
                    }
                }
                out.write(segBytes, offset, segBytes.length - offset);
                totalBytes += (segBytes.length - offset);

                double ratio = (double) (idx + 1) / (double) segUrls.size();
                double pct = startPct + ratio * (endPct - startPct);
                double elapsedSec = Math.max(0.1, (System.currentTimeMillis() - startMs) / 1000.0);
                String mbps = String.format(Locale.US, "%.1f", Math.max(0.1, (totalBytes / elapsedSec) / (1024.0 * 1024.0)));
                emitProgress(jobId, phase, pct, mbps, null, totalBytes, -1L);
            }
            out.flush();
        }
        return totalBytes > 512 && destFile.exists() && destFile.length() > 512;
    }

    private static void sleepChunkAbortable(long ms, AtomicBoolean cancelled, AtomicBoolean paused) throws Exception {
        long elapsed = 0L;
        while (elapsed < ms) {
            if (cancelled.get()) throw new Exception("CANCELLED");
            if (paused != null && paused.get()) throw new Exception("PAUSED");
            long slice = Math.min(100L, ms - elapsed);
            try {
                Thread.sleep(slice);
            } catch (InterruptedException ie) {
                if (cancelled.get()) throw new Exception("CANCELLED");
                if (paused != null && paused.get()) throw new Exception("PAUSED");
                Thread.currentThread().interrupt();
                break;
            }
            elapsed += slice;
        }
    }

    private boolean downloadGoogleVideoChunked(
        String urlStr,
        String preferredUa,
        File destFile,
        String jobId,
        String phase,
        double startPct,
        double endPct,
        AtomicBoolean cancelled,
        AtomicBoolean paused
    ) throws Exception {
        boolean isGoogleVideo = urlStr != null && urlStr.toLowerCase(Locale.US).contains("googlevideo.com");
        // 2 MB chunks bypass YouTube throttling with half the round-trips; 4 MB for other Range-capable streams
        final long CHUNK_SIZE = isGoogleVideo ? (2L * 1024L * 1024L) : (4L * 1024L * 1024L);
        final long[] RETRY_BACKOFF_MS = new long[] { 350L, 800L, 1600L, 3000L, 5000L, 7000L };
        String[] uas = isGoogleVideo
            ? new String[] { preferredUa, IOS_YT_UA, ANDROID_MUSIC_UA, ANDROID_YT_UA, ANDROID_VR_UA, MOBILE_CHROME_UA }
            : new String[] { preferredUa, FB_EXTERNAL_HIT_UA, MOBILE_CHROME_UA, DESKTOP_CHROME_UA };
        String activeUa = preferredUa;
        HttpURLConnection firstConn = null;
        int code = -1;
        String ct = "";

        long existingBytes = (destFile != null && destFile.exists()) ? destFile.length() : 0L;
        long rangeStart = existingBytes;
        long rangeEnd = rangeStart + CHUNK_SIZE - 1L;
        String resolvedChunkUrl = urlStr;

        try {
            for (String ua : uas) {
                if (ua == null || ua.trim().isEmpty()) continue;
                if (firstConn != null) firstConn.disconnect();
                firstConn = openConnectionFollowingRedirects(urlStr, ua, 35000, "GET", !isGoogleVideo, "bytes=" + rangeStart + "-" + rangeEnd);
                code = firstConn.getResponseCode();
                if (code == 416 && existingBytes > 0L) {
                    emitProgress(jobId, phase, endPct, null, null);
                    return true;
                }
                ct = firstConn.getContentType() != null ? firstConn.getContentType().toLowerCase(Locale.US) : "";
                if ((code == 206 || code == 200) && !ct.contains("text/html")) {
                    activeUa = ua;
                    String finalU = firstConn.getURL() != null ? firstConn.getURL().toString() : "";
                    if (!finalU.isEmpty()) resolvedChunkUrl = finalU;
                    break;
                }
            }

            if (firstConn == null || (code != 206 && code != 200) || ct.contains("text/html")) {
                return false;
            }

            // If upstream returned 200 OK instead of 206 Partial Content, stream the entire body cleanly
            if (code == 200) {
                long totalFull = firstConn.getContentLengthLong();
                long downloadedFull = 0L;
                long lastTickFull = System.currentTimeMillis();
                long lastBytesFull = 0L;
                try (InputStream in = new BufferedInputStream(firstConn.getInputStream(), 32768);
                     OutputStream out = new BufferedOutputStream(new FileOutputStream(destFile, false), 32768)) {
                    byte[] buf = new byte[16384];
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        if (cancelled.get()) throw new Exception("CANCELLED");
                        if (paused != null && paused.get()) {
                            out.flush();
                            throw new Exception("PAUSED");
                        }
                        out.write(buf, 0, read);
                        downloadedFull += read;
                        long now = System.currentTimeMillis();
                        if (now - lastTickFull >= 180) {
                            double dt = (now - lastTickFull) / 1000.0;
                            long delta = downloadedFull - lastBytesFull;
                            double bps = dt > 0 ? delta / dt : 0;
                            String mbps = String.format(Locale.US, "%.1f", Math.max(0.1, bps / (1024.0 * 1024.0)));
                            double pct = totalFull > 0
                                ? Math.min(endPct, startPct + ((double) downloadedFull / (double) totalFull) * (endPct - startPct))
                                : startPct;
                            Integer eta = (totalFull > 0 && bps > 0)
                                ? Math.max(1, (int) Math.round((totalFull - downloadedFull) / bps))
                                : null;
                            emitProgress(jobId, phase, pct, mbps, eta, downloadedFull, totalFull > 0 ? totalFull : -1L);
                            lastTickFull = now;
                            lastBytesFull = downloadedFull;
                        }
                    }
                    out.flush();
                }
                if (isFakeTextOrHtml(destFile)) {
                    if (destFile.exists()) destFile.delete();
                    return false;
                }
                emitProgress(jobId, phase, endPct, null, null);
                return destFile.exists() && destFile.length() > 0;
            }

            long total = parseContentRangeTotal(firstConn.getHeaderField("Content-Range"));
            boolean isAppend = existingBytes > 0L;
            long downloaded = isAppend ? existingBytes : 0L;
            long lastTick = System.currentTimeMillis();
            long lastBytes = downloaded;

            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(destFile, isAppend), 32768)) {
                // Buffer the first chunk atomically so mid-read drops never corrupt destFile
                long firstExpectedEnd = total > 0 ? Math.min(total - 1L, rangeEnd) : rangeEnd;
                long firstExpectedLen = (firstExpectedEnd >= rangeStart) ? (firstExpectedEnd - rangeStart + 1L) : 0L;
                ByteArrayOutputStream firstChunkBuf = new ByteArrayOutputStream((int) Math.min(CHUNK_SIZE, 2L * 1024L * 1024L));
                boolean firstChunkOk = false;
                try (InputStream in = new BufferedInputStream(firstConn.getInputStream(), 32768)) {
                    byte[] buf = new byte[16384];
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        if (cancelled.get()) throw new Exception("CANCELLED");
                        if (paused != null && paused.get()) {
                            out.flush();
                            throw new Exception("PAUSED");
                        }
                        firstChunkBuf.write(buf, 0, read);
                        long curVis = downloaded + firstChunkBuf.size();
                        long now = System.currentTimeMillis();
                        if (now - lastTick >= 180) {
                            double dt = (now - lastTick) / 1000.0;
                            double bps = dt > 0 ? (curVis - lastBytes) / dt : 0;
                            String mbps = String.format(Locale.US, "%.1f", Math.max(0.1, bps / (1024.0 * 1024.0)));
                            double pct = total > 0
                                ? Math.min(endPct, startPct + ((double) curVis / (double) total) * (endPct - startPct))
                                : startPct;
                            Integer eta = (total > 0 && bps > 0)
                                ? Math.max(1, (int) Math.round((total - curVis) / bps))
                                : null;
                            emitProgress(jobId, phase, pct, mbps, eta, curVis, total > 0 ? total : -1L);
                            lastTick = now;
                            lastBytes = curVis;
                        }
                    }
                    firstChunkOk = firstChunkBuf.size() > 0 && (total <= 0L || firstExpectedLen <= 0L || firstChunkBuf.size() >= firstExpectedLen);
                } catch (Exception fe) {
                    if ("CANCELLED".equals(fe.getMessage()) || cancelled.get()) throw fe;
                    if ("PAUSED".equals(fe.getMessage()) || (paused != null && paused.get())) throw fe;
                    firstChunkOk = false;
                } finally {
                    firstConn.disconnect();
                    firstConn = null;
                }

                if (firstChunkOk) {
                    byte[] firstBytes = firstChunkBuf.toByteArray();
                    out.write(firstBytes);
                    out.flush();
                    downloaded += firstBytes.length;
                }

                if (total > 0) {
                    double pct0 = Math.min(endPct, startPct + ((double) downloaded / (double) total) * (endPct - startPct));
                    emitProgress(jobId, phase, pct0, null, null, downloaded, total);
                    lastTick = System.currentTimeMillis();
                    lastBytes = downloaded;
                }

                long activeChunkSize = CHUNK_SIZE;
                while (total > 0 && downloaded < total) {
                    if (cancelled.get()) throw new Exception("CANCELLED");
                    if (paused != null && paused.get()) {
                        out.flush();
                        throw new Exception("PAUSED");
                    }
                    long end = Math.min(total - 1L, downloaded + activeChunkSize - 1L);
                    long expectedLen = end - downloaded + 1L;
                    byte[] committedChunk = null;
                    Exception lastChunkErr = null;
                    for (int attempt = 0; attempt < RETRY_BACKOFF_MS.length; attempt++) {
                        HttpURLConnection cConn = null;
                        try {
                            long reqChunkSize = attempt >= 4 ? (512L * 1024L) : (attempt >= 2 ? (1024L * 1024L) : activeChunkSize);
                            end = Math.min(total - 1L, downloaded + reqChunkSize - 1L);
                            expectedLen = end - downloaded + 1L;
                            String reqUrl = attempt >= 3 ? urlStr : resolvedChunkUrl;
                            String reqUa = (attempt >= 2 && uas.length > 0)
                                ? uas[(attempt - 2) % uas.length]
                                : activeUa;
                            if (reqUa == null || reqUa.trim().isEmpty()) reqUa = activeUa;
                            cConn = openConnectionFollowingRedirects(reqUrl, reqUa, 45000, "GET", !isGoogleVideo, "bytes=" + downloaded + "-" + end);
                            int cCode = cConn.getResponseCode();
                            if (cCode != 206 && !(cCode == 200 && downloaded == 0L)) {
                                if (cCode == 403 || cCode == 400 || cCode == 429) {
                                    activeUa = uas[attempt % uas.length];
                                    if (attempt >= 2) {
                                        activeChunkSize = Math.max(512L * 1024L, activeChunkSize / 2L);
                                    }
                                }
                                throw new Exception("HTTP_" + cCode);
                            }
                            if (attempt >= 3) {
                                String reFinal = cConn.getURL() != null ? cConn.getURL().toString() : "";
                                if (!reFinal.isEmpty()) resolvedChunkUrl = reFinal;
                            }
                            ByteArrayOutputStream chunkBuf = new ByteArrayOutputStream((int) Math.min(expectedLen, 4L * 1024L * 1024L));
                            try (InputStream cin = new BufferedInputStream(cConn.getInputStream(), 32768)) {
                                byte[] buf = new byte[16384];
                                int read;
                                while ((read = cin.read(buf)) != -1) {
                                    if (cancelled.get()) throw new Exception("CANCELLED");
                                    if (paused != null && paused.get()) {
                                        out.flush();
                                        throw new Exception("PAUSED");
                                    }
                                    chunkBuf.write(buf, 0, read);
                                    long curVis = downloaded + chunkBuf.size();
                                    long now = System.currentTimeMillis();
                                    if (now - lastTick >= 180) {
                                        double dt = (now - lastTick) / 1000.0;
                                        double bps = dt > 0 ? (curVis - lastBytes) / dt : 0;
                                        String mbps = String.format(Locale.US, "%.1f", Math.max(0.1, bps / (1024.0 * 1024.0)));
                                        double pct = Math.min(endPct, startPct + ((double) curVis / (double) total) * (endPct - startPct));
                                        Integer eta = bps > 0 ? Math.max(1, (int) Math.round((total - curVis) / bps)) : null;
                                        emitProgress(jobId, phase, pct, mbps, eta, curVis, total);
                                        lastTick = now;
                                        lastBytes = curVis;
                                    }
                                }
                            }
                            if (chunkBuf.size() == 0) {
                                throw new Exception("EMPTY_CHUNK");
                            }
                            if (cCode == 206 && chunkBuf.size() < expectedLen) {
                                throw new Exception("SHORT_CHUNK_" + chunkBuf.size() + "_OF_" + expectedLen);
                            }
                            committedChunk = chunkBuf.toByteArray();
                            activeUa = reqUa;
                            break;
                        } catch (Exception ce) {
                            if ("CANCELLED".equals(ce.getMessage()) || cancelled.get()) throw ce;
                            if ("PAUSED".equals(ce.getMessage()) || (paused != null && paused.get())) throw ce;
                            lastChunkErr = ce;
                        } finally {
                            if (cConn != null) cConn.disconnect();
                        }
                        if (attempt < RETRY_BACKOFF_MS.length - 1) {
                            sleepChunkAbortable(RETRY_BACKOFF_MS[attempt], cancelled, paused);
                        }
                    }
                    if (committedChunk == null || committedChunk.length == 0) {
                        // Preserve partial destFile on disk so tapping Retry resumes from the exact byte offset
                        out.flush();
                        throw (lastChunkErr != null ? lastChunkErr : new Exception("CHUNK_FAILED"));
                    }
                    out.write(committedChunk);
                    out.flush();
                    downloaded += committedChunk.length;
                }
                out.flush();
            }

            if (isFakeTextOrHtml(destFile)) {
                if (destFile.exists()) destFile.delete();
                return false;
            }
            emitProgress(jobId, phase, endPct, null, null, downloaded, total > 0 ? total : -1L);
            return destFile.exists() && destFile.length() > 0;
        } finally {
            if (firstConn != null) firstConn.disconnect();
        }
    }

    private static int readI32BE(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24)
            | ((b[off + 1] & 0xFF) << 16)
            | ((b[off + 2] & 0xFF) << 8)
            | (b[off + 3] & 0xFF);
    }

    private static final class Mp4Range {
        final long pos;
        final long size;
        final int hdr;
        Mp4Range(long pos, long size, int hdr) {
            this.pos = pos;
            this.size = size;
            this.hdr = hdr;
        }
    }

    private static final class Mp4TrackData {
        final File srcFile;
        final boolean isVideo;
        long trackId = -1L;
        long timescale = 0L;
        long mediaDuration = 0L;
        long origElstMediaTime = -1L;
        byte[] tkhdBox;
        byte[] mdhdBox;
        byte[] hdlrBox;
        byte[] minfHeaderBox;
        byte[] dinfBox;
        byte[] stsdBox;

        long defaultDuration = 0L;
        int defaultSize = 0;
        int defaultFlags = 0;

        long[] offsets = new long[1024];
        int[] sizes = new int[1024];
        long[] durations = new long[1024];
        long[] ctsOffsets = new long[1024];
        boolean[] isSync = new boolean[1024];
        int sampleCount = 0;
        boolean hasCts = false;
        boolean allSync = true;
        long minCts = 0L;
        long maxCts = 0L;

        Mp4TrackData(File srcFile, boolean isVideo) {
            this.srcFile = srcFile;
            this.isVideo = isVideo;
        }

        void addSample(long offset, int size, long duration, long cts, boolean sync) {
            if (sampleCount == offsets.length) {
                int next = offsets.length * 2;
                offsets = Arrays.copyOf(offsets, next);
                sizes = Arrays.copyOf(sizes, next);
                durations = Arrays.copyOf(durations, next);
                ctsOffsets = Arrays.copyOf(ctsOffsets, next);
                isSync = Arrays.copyOf(isSync, next);
            }
            offsets[sampleCount] = offset;
            sizes[sampleCount] = size;
            durations[sampleCount] = duration;
            ctsOffsets[sampleCount] = cts;
            isSync[sampleCount] = sync;
            if (sampleCount == 0) {
                minCts = cts;
                maxCts = cts;
            } else {
                if (cts < minCts) minCts = cts;
                if (cts > maxCts) maxCts = cts;
            }
            if (cts != 0L) hasCts = true;
            if (!sync) allSync = false;
            if (duration > 0L) mediaDuration += duration;
            sampleCount++;
        }
    }

    private static final class Mp4ChunkPlan {
        final boolean isVideo;
        final int firstSample;
        final int count;
        final long totalBytes;
        final long startTimeUs;
        long dstOffset = 0L;

        Mp4ChunkPlan(boolean isVideo, int firstSample, int count, long totalBytes, long startTimeUs) {
            this.isVideo = isVideo;
            this.firstSample = firstSample;
            this.count = count;
            this.totalBytes = totalBytes;
            this.startTimeUs = startTimeUs;
        }
    }

    private static List<Mp4Range> scanMp4ChildBoxes(byte[] buf, int start, int end) {
        List<Mp4Range> out = new ArrayList<>();
        int pos = start;
        while (pos + 8 <= end) {
            long sz = readU32BE(buf, pos);
            int hdr = 8;
            if (sz == 1L) {
                if (pos + 16 > end) break;
                sz = readU64BE(buf, pos + 8);
                hdr = 16;
            } else if (sz == 0L) {
                sz = end - pos;
            }
            if (sz < hdr || pos + sz > end) break;
            out.add(new Mp4Range(pos, sz, hdr));
            pos += (int) sz;
        }
        return out;
    }

    private static String mp4BoxType(byte[] buf, Mp4Range r) {
        return new String(buf, (int) r.pos + 4, 4, StandardCharsets.US_ASCII);
    }

    private static byte[] mp4BoxBytes(byte[] buf, Mp4Range r) {
        byte[] copy = new byte[(int) r.size];
        System.arraycopy(buf, (int) r.pos, copy, 0, (int) r.size);
        return copy;
    }

    private static byte[] buildDefaultDinfBox() throws Exception {
        byte[] urlBox = new byte[] {
            0, 0, 0, 12, 'u', 'r', 'l', ' ', 0, 0, 0, 1
        };
        ByteArrayOutputStream dref = new ByteArrayOutputStream();
        dref.write(new byte[] { 0, 0, 0, 0 });
        writeU32BE(dref, 1L);
        dref.write(urlBox);
        return wrapMp4Box("dinf", wrapMp4Box("dref", dref.toByteArray()));
    }

    private static byte[] buildDefaultMinfHeader(boolean isVideo) throws Exception {
        if (isVideo) {
            return wrapMp4Box("vmhd", new byte[] {
                0, 0, 0, 1,
                0, 0,
                0, 0, 0, 0, 0, 0
            });
        }
        return wrapMp4Box("smhd", new byte[] {
            0, 0, 0, 0,
            0, 0, 0, 0
        });
    }

    private static Mp4TrackData parseMp4PrimaryTrack(File file, boolean wantVideo) {
        if (file == null || !file.exists() || file.length() < 32L) return null;
        try {
            long fileLen = file.length();
            Mp4Range moovRange = null;
            List<Mp4Range> moofRanges = new ArrayList<>();
            List<Mp4Range> mdatRanges = new ArrayList<>();

            try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "r")) {
                long pos = 0L;
                byte[] hdrBuf = new byte[16];
                while (pos + 8L <= fileLen) {
                    raf.seek(pos);
                    int got = raf.read(hdrBuf, 0, (int) Math.min(16L, fileLen - pos));
                    if (got < 8) break;
                    long sz = readU32BE(hdrBuf, 0);
                    String type = new String(hdrBuf, 4, 4, StandardCharsets.US_ASCII);
                    int hdr = 8;
                    if (sz == 1L) {
                        if (got < 16) return null;
                        sz = readU64BE(hdrBuf, 8);
                        hdr = 16;
                    } else if (sz == 0L) {
                        sz = fileLen - pos;
                    }
                    if (sz < hdr || pos + sz > fileLen) return null;
                    if ("moov".equals(type) && moovRange == null) {
                        moovRange = new Mp4Range(pos, sz, hdr);
                    } else if ("moof".equals(type)) {
                        moofRanges.add(new Mp4Range(pos, sz, hdr));
                    } else if ("mdat".equals(type)) {
                        mdatRanges.add(new Mp4Range(pos, sz, hdr));
                    }
                    pos += sz;
                }
            }

            if (moovRange == null || moovRange.size <= moovRange.hdr || moovRange.size > 32L * 1024L * 1024L) {
                return null;
            }

            byte[] moov = new byte[(int) moovRange.size];
            try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "r")) {
                raf.seek(moovRange.pos);
                raf.readFully(moov);
            }

            Map<Long, long[]> trexDefaults = new HashMap<>();
            List<Mp4Range> moovChildren = scanMp4ChildBoxes(moov, moovRange.hdr, moov.length);
            for (Mp4Range mc : moovChildren) {
                if ("mvex".equals(mp4BoxType(moov, mc))) {
                    for (Mp4Range mvc : scanMp4ChildBoxes(moov, (int) mc.pos + mc.hdr, (int) (mc.pos + mc.size))) {
                        if ("trex".equals(mp4BoxType(moov, mvc))) {
                            int p = (int) mvc.pos + mvc.hdr + 4;
                            if (p + 20 <= (int) (mvc.pos + mvc.size)) {
                                long tid = readU32BE(moov, p);
                                long defDur = readU32BE(moov, p + 8);
                                long defSz = readU32BE(moov, p + 12);
                                long defFl = readU32BE(moov, p + 16);
                                trexDefaults.put(tid, new long[] { defDur, defSz, defFl });
                            }
                        }
                    }
                }
            }

            Mp4TrackData chosen = null;
            byte[] sttsBox = null;
            byte[] cttsBox = null;
            byte[] stssBox = null;
            byte[] stszBox = null;
            byte[] stscBox = null;
            byte[] stcoBox = null;
            byte[] co64Box = null;

            String wantHandler = wantVideo ? "vide" : "soun";
            for (Mp4Range mc : moovChildren) {
                if (!"trak".equals(mp4BoxType(moov, mc))) continue;
                int tStart = (int) mc.pos + mc.hdr;
                int tEnd = (int) (mc.pos + mc.size);

                byte[] cTkhd = null;
                byte[] cMdhd = null;
                byte[] cHdlr = null;
                byte[] cMinfHdr = null;
                byte[] cDinf = null;
                byte[] cStsd = null;
                byte[] cStts = null;
                byte[] cCtts = null;
                byte[] cStss = null;
                byte[] cStsz = null;
                byte[] cStsc = null;
                byte[] cStco = null;
                byte[] cCo64 = null;
                long cTrackId = -1L;
                long cTimescale = 0L;
                long cOrigElstMediaTime = -1L;
                String cHandler = "";

                for (Mp4Range tc : scanMp4ChildBoxes(moov, tStart, tEnd)) {
                    String tt = mp4BoxType(moov, tc);
                    if ("tkhd".equals(tt)) {
                        cTkhd = mp4BoxBytes(moov, tc);
                        int p = (int) tc.pos + tc.hdr;
                        int ver = moov[p] & 0xFF;
                        if (ver == 0 && p + 20 <= moov.length) {
                            cTrackId = readU32BE(moov, p + 12);
                        } else if (ver == 1 && p + 28 <= moov.length) {
                            cTrackId = readU32BE(moov, p + 20);
                        }
                    } else if ("edts".equals(tt)) {
                        for (Mp4Range ec : scanMp4ChildBoxes(moov, (int) tc.pos + tc.hdr, (int) (tc.pos + tc.size))) {
                            if ("elst".equals(mp4BoxType(moov, ec))) {
                                int p = (int) ec.pos + ec.hdr;
                                int eEnd = (int) (ec.pos + ec.size);
                                if (p + 8 <= eEnd) {
                                    int ver = moov[p] & 0xFF;
                                    long entryCount = readU32BE(moov, p + 4);
                                    int ep = p + 8;
                                    for (long ei = 0; ei < entryCount; ei++) {
                                        if (ver == 0 && ep + 12 <= eEnd) {
                                            int mTime = readI32BE(moov, ep + 4);
                                            if (mTime >= 0) {
                                                cOrigElstMediaTime = mTime;
                                                break;
                                            }
                                            ep += 12;
                                        } else if (ver == 1 && ep + 20 <= eEnd) {
                                            long mTime = readU64BE(moov, ep + 8);
                                            if (mTime >= 0L) {
                                                cOrigElstMediaTime = mTime;
                                                break;
                                            }
                                            ep += 20;
                                        } else {
                                            break;
                                        }
                                    }
                                }
                            }
                        }
                    } else if ("mdia".equals(tt)) {
                        for (Mp4Range mdc : scanMp4ChildBoxes(moov, (int) tc.pos + tc.hdr, (int) (tc.pos + tc.size))) {
                            String mdt = mp4BoxType(moov, mdc);
                            if ("mdhd".equals(mdt)) {
                                cMdhd = mp4BoxBytes(moov, mdc);
                                int p = (int) mdc.pos + mdc.hdr;
                                int ver = moov[p] & 0xFF;
                                if (ver == 0 && p + 20 <= moov.length) {
                                    cTimescale = readU32BE(moov, p + 12);
                                } else if (ver == 1 && p + 28 <= moov.length) {
                                    cTimescale = readU32BE(moov, p + 20);
                                }
                            } else if ("hdlr".equals(mdt)) {
                                cHdlr = mp4BoxBytes(moov, mdc);
                                int p = (int) mdc.pos + mdc.hdr;
                                if (p + 12 <= (int) (mdc.pos + mdc.size)) {
                                    cHandler = new String(moov, p + 8, 4, StandardCharsets.US_ASCII);
                                }
                            } else if ("minf".equals(mdt)) {
                                for (Mp4Range mnc : scanMp4ChildBoxes(moov, (int) mdc.pos + mdc.hdr, (int) (mdc.pos + mdc.size))) {
                                    String mnt = mp4BoxType(moov, mnc);
                                    if ("vmhd".equals(mnt) || "smhd".equals(mnt)) {
                                        cMinfHdr = mp4BoxBytes(moov, mnc);
                                    } else if ("dinf".equals(mnt)) {
                                        cDinf = mp4BoxBytes(moov, mnc);
                                    } else if ("stbl".equals(mnt)) {
                                        for (Mp4Range sc : scanMp4ChildBoxes(moov, (int) mnc.pos + mnc.hdr, (int) (mnc.pos + mnc.size))) {
                                            String st = mp4BoxType(moov, sc);
                                            if ("stsd".equals(st)) cStsd = mp4BoxBytes(moov, sc);
                                            else if ("stts".equals(st)) cStts = mp4BoxBytes(moov, sc);
                                            else if ("ctts".equals(st)) cCtts = mp4BoxBytes(moov, sc);
                                            else if ("stss".equals(st)) cStss = mp4BoxBytes(moov, sc);
                                            else if ("stsz".equals(st)) cStsz = mp4BoxBytes(moov, sc);
                                            else if ("stsc".equals(st)) cStsc = mp4BoxBytes(moov, sc);
                                            else if ("stco".equals(st)) cStco = mp4BoxBytes(moov, sc);
                                            else if ("co64".equals(st)) cCo64 = mp4BoxBytes(moov, sc);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (wantHandler.equals(cHandler) && cTkhd != null && cMdhd != null && cHdlr != null && cStsd != null && cTimescale > 0L) {
                    chosen = new Mp4TrackData(file, wantVideo);
                    chosen.trackId = cTrackId;
                    chosen.timescale = cTimescale;
                    chosen.origElstMediaTime = cOrigElstMediaTime;
                    chosen.tkhdBox = cTkhd;
                    chosen.mdhdBox = cMdhd;
                    chosen.hdlrBox = cHdlr;
                    chosen.minfHeaderBox = cMinfHdr != null ? cMinfHdr : buildDefaultMinfHeader(wantVideo);
                    chosen.dinfBox = cDinf != null ? cDinf : buildDefaultDinfBox();
                    chosen.stsdBox = cStsd;
                    long[] td = trexDefaults.get(cTrackId);
                    if (td != null) {
                        chosen.defaultDuration = td[0];
                        chosen.defaultSize = (int) td[1];
                        chosen.defaultFlags = (int) td[2];
                    }
                    sttsBox = cStts;
                    cttsBox = cCtts;
                    stssBox = cStss;
                    stszBox = cStsz;
                    stscBox = cStsc;
                    stcoBox = cStco;
                    co64Box = cCo64;
                    break;
                }
            }

            if (chosen == null) return null;

            // Case A: Standard (non-fragmented) MP4 sample table
            int stdSampleCount = 0;
            int constSampleSize = 0;
            if (stszBox != null && stszBox.length >= 20) {
                constSampleSize = (int) readU32BE(stszBox, 12);
                stdSampleCount = (int) readU32BE(stszBox, 16);
            }

            if (stdSampleCount > 0 && sttsBox != null && stscBox != null && (stcoBox != null || co64Box != null)) {
                int[] sampleSizes = new int[stdSampleCount];
                if (constSampleSize > 0) {
                    Arrays.fill(sampleSizes, constSampleSize);
                } else {
                    if (20 + stdSampleCount * 4 > stszBox.length) return null;
                    for (int i = 0; i < stdSampleCount; i++) {
                        sampleSizes[i] = (int) readU32BE(stszBox, 20 + i * 4);
                    }
                }

                long[] sampleDurs = new long[stdSampleCount];
                int sttsEntries = (int) readU32BE(sttsBox, 12);
                int di = 0;
                int p = 16;
                for (int i = 0; i < sttsEntries && p + 8 <= sttsBox.length; i++) {
                    long cnt = readU32BE(sttsBox, p);
                    long dur = readU32BE(sttsBox, p + 4);
                    p += 8;
                    for (long k = 0; k < cnt && di < stdSampleCount; k++) {
                        sampleDurs[di++] = dur;
                    }
                }

                long[] sampleCts = new long[stdSampleCount];
                if (cttsBox != null && cttsBox.length >= 16) {
                    int cttsVer = cttsBox[8] & 0xFF;
                    int cttsEntries = (int) readU32BE(cttsBox, 12);
                    int ci = 0;
                    p = 16;
                    for (int i = 0; i < cttsEntries && p + 8 <= cttsBox.length; i++) {
                        long cnt = readU32BE(cttsBox, p);
                        long offVal = cttsVer == 1 ? (long) readI32BE(cttsBox, p + 4) : readU32BE(cttsBox, p + 4);
                        p += 8;
                        for (long k = 0; k < cnt && ci < stdSampleCount; k++) {
                            sampleCts[ci++] = offVal;
                        }
                    }
                }

                boolean[] syncArr;
                if (wantVideo && stssBox != null && stssBox.length >= 16) {
                    syncArr = new boolean[stdSampleCount];
                    int stssEntries = (int) readU32BE(stssBox, 12);
                    p = 16;
                    for (int i = 0; i < stssEntries && p + 4 <= stssBox.length; i++) {
                        int idx1 = (int) readU32BE(stssBox, p);
                        p += 4;
                        if (idx1 >= 1 && idx1 <= stdSampleCount) {
                            syncArr[idx1 - 1] = true;
                        }
                    }
                } else {
                    syncArr = null;
                }

                long[] chunkOffsets;
                if (stcoBox != null && stcoBox.length >= 16) {
                    int cnt = (int) readU32BE(stcoBox, 12);
                    if (16 + cnt * 4 > stcoBox.length) return null;
                    chunkOffsets = new long[cnt];
                    for (int i = 0; i < cnt; i++) chunkOffsets[i] = readU32BE(stcoBox, 16 + i * 4);
                } else if (co64Box != null && co64Box.length >= 16) {
                    int cnt = (int) readU32BE(co64Box, 12);
                    if (16 + cnt * 8 > co64Box.length) return null;
                    chunkOffsets = new long[cnt];
                    for (int i = 0; i < cnt; i++) chunkOffsets[i] = readU64BE(co64Box, 16 + i * 8);
                } else {
                    return null;
                }

                int stscEntries = (int) readU32BE(stscBox, 12);
                int[] firstChunks = new int[stscEntries];
                int[] spcArr = new int[stscEntries];
                p = 16;
                for (int i = 0; i < stscEntries && p + 12 <= stscBox.length; i++) {
                    firstChunks[i] = (int) readU32BE(stscBox, p);
                    spcArr[i] = (int) readU32BE(stscBox, p + 4);
                    p += 12;
                }

                int sampleIdx = 0;
                int stscIdx = 0;
                for (int c = 0; c < chunkOffsets.length && sampleIdx < stdSampleCount; c++) {
                    int chunkNum1 = c + 1;
                    while (stscIdx + 1 < stscEntries && chunkNum1 >= firstChunks[stscIdx + 1]) {
                        stscIdx++;
                    }
                    int spc = stscEntries > 0 ? spcArr[stscIdx] : 0;
                    if (spc <= 0) return null;
                    long off = chunkOffsets[c];
                    for (int k = 0; k < spc && sampleIdx < stdSampleCount; k++) {
                        int sz = sampleSizes[sampleIdx];
                        if (off < 0L || sz <= 0 || off + sz > fileLen) return null;
                        boolean sync = syncArr == null || syncArr[sampleIdx];
                        chosen.addSample(off, sz, sampleDurs[sampleIdx], sampleCts[sampleIdx], sync);
                        off += sz;
                        sampleIdx++;
                    }
                }
            } else if (!moofRanges.isEmpty()) {
                // Case B: Fragmented MP4 (fMP4 - YouTube, Facebook, Instagram, Threads)
                try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "r")) {
                    for (int mi = 0; mi < moofRanges.size(); mi++) {
                        Mp4Range mr = moofRanges.get(mi);
                        if (mr.size <= mr.hdr || mr.size > 16L * 1024L * 1024L) return null;
                        byte[] moof = new byte[(int) mr.size];
                        raf.seek(mr.pos);
                        raf.readFully(moof);

                        long prevTrafEnd = mr.pos;
                        long fallbackMdatStart = -1L;
                        for (Mp4Range md : mdatRanges) {
                            if (md.pos >= mr.pos + mr.size) {
                                fallbackMdatStart = md.pos + md.hdr;
                                break;
                            }
                        }

                        for (Mp4Range mc : scanMp4ChildBoxes(moof, mr.hdr, moof.length)) {
                            if (!"traf".equals(mp4BoxType(moof, mc))) continue;
                            List<Mp4Range> trafChildren = scanMp4ChildBoxes(moof, (int) mc.pos + mc.hdr, (int) (mc.pos + mc.size));

                            long tfhdTrackId = -1L;
                            int tfhdFlags = 0;
                            long baseDataOffset = -1L;
                            long defDur = chosen.defaultDuration;
                            int defSz = chosen.defaultSize;
                            int defFl = chosen.defaultFlags;

                            for (Mp4Range trc : trafChildren) {
                                if ("tfhd".equals(mp4BoxType(moof, trc))) {
                                    int p = (int) trc.pos + trc.hdr;
                                    int end = (int) (trc.pos + trc.size);
                                    if (p + 8 > end) break;
                                    tfhdFlags = (int) (readU32BE(moof, p) & 0xFFFFFFL);
                                    tfhdTrackId = readU32BE(moof, p + 4);
                                    p += 8;
                                    if ((tfhdFlags & 0x000001) != 0 && p + 8 <= end) {
                                        baseDataOffset = readU64BE(moof, p);
                                        p += 8;
                                    }
                                    if ((tfhdFlags & 0x000002) != 0 && p + 4 <= end) {
                                        p += 4;
                                    }
                                    if ((tfhdFlags & 0x000008) != 0 && p + 4 <= end) {
                                        defDur = readU32BE(moof, p);
                                        p += 4;
                                    }
                                    if ((tfhdFlags & 0x000010) != 0 && p + 4 <= end) {
                                        defSz = (int) readU32BE(moof, p);
                                        p += 4;
                                    }
                                    if ((tfhdFlags & 0x000020) != 0 && p + 4 <= end) {
                                        defFl = readI32BE(moof, p);
                                    }
                                    break;
                                }
                            }

                            if (tfhdTrackId != chosen.trackId) continue;

                            long effBase;
                            if ((tfhdFlags & 0x000001) != 0 && baseDataOffset >= 0L) {
                                effBase = baseDataOffset;
                            } else if ((tfhdFlags & 0x020000) != 0) {
                                effBase = mr.pos;
                            } else {
                                effBase = prevTrafEnd;
                            }

                            long runCursor = effBase;
                            boolean firstRunInTraf = true;
                            for (Mp4Range trc : trafChildren) {
                                if (!"trun".equals(mp4BoxType(moof, trc))) continue;
                                int p = (int) trc.pos + trc.hdr;
                                int end = (int) (trc.pos + trc.size);
                                if (p + 8 > end) return null;
                                int ver = moof[p] & 0xFF;
                                int trFlags = (int) (readU32BE(moof, p) & 0xFFFFFFL);
                                int sCount = (int) readU32BE(moof, p + 4);
                                p += 8;

                                if ((trFlags & 0x000001) != 0) {
                                    if (p + 4 > end) return null;
                                    long dataOffset = (long) readI32BE(moof, p);
                                    p += 4;
                                    runCursor = effBase + dataOffset;
                                } else if (firstRunInTraf && fallbackMdatStart >= 0L) {
                                    runCursor = fallbackMdatStart;
                                }
                                firstRunInTraf = false;

                                boolean hasFirstFlags = false;
                                int firstFlags = defFl;
                                if ((trFlags & 0x000004) != 0) {
                                    if (p + 4 > end) return null;
                                    firstFlags = readI32BE(moof, p);
                                    p += 4;
                                    hasFirstFlags = true;
                                }

                                for (int s = 0; s < sCount; s++) {
                                    long dur = defDur;
                                    int sz = defSz;
                                    int fl = (s == 0 && hasFirstFlags) ? firstFlags : defFl;
                                    long cts = 0L;

                                    if ((trFlags & 0x000100) != 0) {
                                        if (p + 4 > end) return null;
                                        dur = readU32BE(moof, p);
                                        p += 4;
                                    }
                                    if ((trFlags & 0x000200) != 0) {
                                        if (p + 4 > end) return null;
                                        sz = (int) readU32BE(moof, p);
                                        p += 4;
                                    }
                                    if ((trFlags & 0x000400) != 0) {
                                        if (p + 4 > end) return null;
                                        fl = readI32BE(moof, p);
                                        p += 4;
                                    }
                                    if ((trFlags & 0x000800) != 0) {
                                        if (p + 4 > end) return null;
                                        cts = (ver == 1) ? (long) readI32BE(moof, p) : readU32BE(moof, p);
                                        p += 4;
                                    }
                                    if (runCursor < 0L || sz <= 0 || runCursor + sz > fileLen) return null;
                                    boolean sync = !wantVideo || (((fl >>> 16) & 0x1) == 0);
                                    chosen.addSample(runCursor, sz, dur, cts, sync);
                                    runCursor += sz;
                                }
                            }
                            prevTrafEnd = runCursor;
                        }
                    }
                }
            } else {
                return null;
            }

            if (chosen.sampleCount == 0) return null;

            // Normalize any rare zero-duration sample so stts stays strictly positive
            long fallbackDur = chosen.defaultDuration > 0L ? chosen.defaultDuration : 0L;
            if (fallbackDur <= 0L) {
                for (int i = 0; i < chosen.sampleCount; i++) {
                    if (chosen.durations[i] > 0L) {
                        fallbackDur = chosen.durations[i];
                        break;
                    }
                }
            }
            if (fallbackDur <= 0L) fallbackDur = wantVideo ? Math.max(1L, chosen.timescale / 30L) : 1024L;
            long totalDur = 0L;
            for (int i = 0; i < chosen.sampleCount; i++) {
                if (chosen.durations[i] <= 0L) chosen.durations[i] = fallbackDur;
                totalDur += chosen.durations[i];
            }
            chosen.mediaDuration = totalDur;
            return chosen;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static List<Mp4ChunkPlan> buildChunkPlans(Mp4TrackData track, long targetChunkUs, long maxChunkBytes) {
        List<Mp4ChunkPlan> plans = new ArrayList<>();
        long dts = 0L;
        int i = 0;
        while (i < track.sampleCount) {
            int first = i;
            long startUs = (long) ((dts * 1_000_000.0) / Math.max(1L, track.timescale));
            long chunkDur = 0L;
            long chunkBytes = 0L;
            while (i < track.sampleCount) {
                long nextBytes = chunkBytes + track.sizes[i];
                long nextDurUs = (long) (((chunkDur + track.durations[i]) * 1_000_000.0) / Math.max(1L, track.timescale));
                if (i > first && (nextDurUs > targetChunkUs || nextBytes > maxChunkBytes)) {
                    break;
                }
                chunkDur += track.durations[i];
                chunkBytes = nextBytes;
                i++;
            }
            dts += chunkDur;
            plans.add(new Mp4ChunkPlan(track.isVideo, first, i - first, chunkBytes, startUs));
        }
        return plans;
    }

    private static byte[] patchTkhdBox(byte[] src, long newTrackId, long newDurMvhd) {
        byte[] out = Arrays.copyOf(src, src.length);
        int ver = out[8] & 0xFF;
        // Enable track_enabled (1) | track_in_movie (2)
        out[9] = 0;
        out[10] = 0;
        out[11] = 3;
        if (ver == 0 && out.length >= 32) {
            putU32BE(out, 20, newTrackId);
            putU32BE(out, 28, Math.min(0xFFFFFFFFL, Math.max(0L, newDurMvhd)));
        } else if (ver == 1 && out.length >= 44) {
            putU32BE(out, 28, newTrackId);
            putU64BE(out, 36, Math.max(0L, newDurMvhd));
        }
        return out;
    }

    private static byte[] patchMdhdBox(byte[] src, long newDurationMedia) {
        byte[] out = Arrays.copyOf(src, src.length);
        int ver = out[8] & 0xFF;
        if (ver == 0 && out.length >= 28) {
            putU32BE(out, 24, Math.min(0xFFFFFFFFL, Math.max(0L, newDurationMedia)));
        } else if (ver == 1 && out.length >= 40) {
            putU64BE(out, 32, Math.max(0L, newDurationMedia));
        }
        return out;
    }

    private static byte[] buildEdtsBox(long trackDurMvhd, long mediaTime) throws Exception {
        ByteArrayOutputStream elst = new ByteArrayOutputStream();
        if (trackDurMvhd <= 0xFFFFFFFFL && mediaTime <= 0x7FFFFFFFL && mediaTime >= 0L) {
            elst.write(new byte[] { 0, 0, 0, 0 });
            writeU32BE(elst, 1L);
            writeU32BE(elst, trackDurMvhd);
            writeU32BE(elst, mediaTime);
            elst.write(new byte[] { 0, 1, 0, 0 });
        } else {
            elst.write(new byte[] { 1, 0, 0, 0 });
            writeU32BE(elst, 1L);
            byte[] d64 = new byte[16];
            putU64BE(d64, 0, trackDurMvhd);
            putU64BE(d64, 8, Math.max(0L, mediaTime));
            elst.write(d64);
            elst.write(new byte[] { 0, 1, 0, 0 });
        }
        return wrapMp4Box("edts", wrapMp4Box("elst", elst.toByteArray()));
    }

    private static byte[] buildMvhdBox(long mvhdTimescale, long movieDurMvhd, long nextTrackId) throws Exception {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(new byte[] { 0, 0, 0, 0 }); // version=0, flags=0
        writeU32BE(p, 0L); // creation_time
        writeU32BE(p, 0L); // modification_time
        writeU32BE(p, mvhdTimescale);
        writeU32BE(p, Math.min(0xFFFFFFFFL, Math.max(0L, movieDurMvhd)));
        writeU32BE(p, 0x00010000L); // rate 1.0
        p.write(new byte[] { 0x01, 0x00 }); // volume 1.0
        p.write(new byte[10]); // reserved
        // Identity matrix
        writeU32BE(p, 0x00010000L); writeU32BE(p, 0L); writeU32BE(p, 0L);
        writeU32BE(p, 0L); writeU32BE(p, 0x00010000L); writeU32BE(p, 0L);
        writeU32BE(p, 0L); writeU32BE(p, 0L); writeU32BE(p, 0x40000000L);
        p.write(new byte[24]); // pre_defined
        writeU32BE(p, nextTrackId);
        return wrapMp4Box("mvhd", p.toByteArray());
    }

    private static byte[] buildSttsBox(Mp4TrackData track) throws Exception {
        ByteArrayOutputStream entries = new ByteArrayOutputStream();
        int entryCount = 0;
        long curDur = track.durations[0];
        int runLen = 1;
        for (int i = 1; i < track.sampleCount; i++) {
            if (track.durations[i] == curDur) {
                runLen++;
            } else {
                writeU32BE(entries, runLen);
                writeU32BE(entries, curDur);
                entryCount++;
                curDur = track.durations[i];
                runLen = 1;
            }
        }
        writeU32BE(entries, runLen);
        writeU32BE(entries, curDur);
        entryCount++;

        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(new byte[] { 0, 0, 0, 0 });
        writeU32BE(p, entryCount);
        p.write(entries.toByteArray());
        return wrapMp4Box("stts", p.toByteArray());
    }

    private static byte[] buildCttsBox(Mp4TrackData track, long shift) throws Exception {
        boolean anyNonZero = false;
        for (int i = 0; i < track.sampleCount; i++) {
            if (track.ctsOffsets[i] + shift != 0L) {
                anyNonZero = true;
                break;
            }
        }
        if (!anyNonZero) return null;

        ByteArrayOutputStream entries = new ByteArrayOutputStream();
        int entryCount = 0;
        long curVal = Math.max(0L, track.ctsOffsets[0] + shift);
        int runLen = 1;
        for (int i = 1; i < track.sampleCount; i++) {
            long val = Math.max(0L, track.ctsOffsets[i] + shift);
            if (val == curVal) {
                runLen++;
            } else {
                writeU32BE(entries, runLen);
                writeU32BE(entries, curVal);
                entryCount++;
                curVal = val;
                runLen = 1;
            }
        }
        writeU32BE(entries, runLen);
        writeU32BE(entries, curVal);
        entryCount++;

        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(new byte[] { 0, 0, 0, 0 }); // version 0 (unsigned, shifted >= 0 for universal player compatibility)
        writeU32BE(p, entryCount);
        p.write(entries.toByteArray());
        return wrapMp4Box("ctts", p.toByteArray());
    }

    private static byte[] buildStssBox(Mp4TrackData track) throws Exception {
        if (!track.isVideo || track.allSync) return null;
        int syncCount = 0;
        for (int i = 0; i < track.sampleCount; i++) {
            if (track.isSync[i]) syncCount++;
        }
        if (syncCount == 0 || syncCount == track.sampleCount) return null;
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(new byte[] { 0, 0, 0, 0 });
        writeU32BE(p, syncCount);
        for (int i = 0; i < track.sampleCount; i++) {
            if (track.isSync[i]) writeU32BE(p, i + 1L);
        }
        return wrapMp4Box("stss", p.toByteArray());
    }

    private static byte[] buildStszBox(Mp4TrackData track) throws Exception {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(new byte[] { 0, 0, 0, 0 });
        writeU32BE(p, 0L); // variable size
        writeU32BE(p, track.sampleCount);
        for (int i = 0; i < track.sampleCount; i++) {
            writeU32BE(p, track.sizes[i]);
        }
        return wrapMp4Box("stsz", p.toByteArray());
    }

    private static byte[] buildStscBox(List<Mp4ChunkPlan> chunks, boolean isVideo) throws Exception {
        ByteArrayOutputStream entries = new ByteArrayOutputStream();
        int entryCount = 0;
        int chunkIdx = 0;
        int lastSpc = -1;
        for (Mp4ChunkPlan cp : chunks) {
            if (cp.isVideo != isVideo) continue;
            chunkIdx++;
            if (cp.count != lastSpc) {
                writeU32BE(entries, chunkIdx);
                writeU32BE(entries, cp.count);
                writeU32BE(entries, 1L);
                entryCount++;
                lastSpc = cp.count;
            }
        }
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(new byte[] { 0, 0, 0, 0 });
        writeU32BE(p, entryCount);
        p.write(entries.toByteArray());
        return wrapMp4Box("stsc", p.toByteArray());
    }

    private static byte[] buildChunkOffsetBox(List<Mp4ChunkPlan> chunks, boolean isVideo, long mdatDataStart, boolean use64) throws Exception {
        int count = 0;
        for (Mp4ChunkPlan cp : chunks) {
            if (cp.isVideo == isVideo) count++;
        }
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(new byte[] { 0, 0, 0, 0 });
        writeU32BE(p, count);
        if (use64) {
            byte[] buf8 = new byte[8];
            for (Mp4ChunkPlan cp : chunks) {
                if (cp.isVideo != isVideo) continue;
                putU64BE(buf8, 0, cp.dstOffset + mdatDataStart);
                p.write(buf8);
            }
            return wrapMp4Box("co64", p.toByteArray());
        } else {
            for (Mp4ChunkPlan cp : chunks) {
                if (cp.isVideo != isVideo) continue;
                writeU32BE(p, cp.dstOffset + mdatDataStart);
            }
            return wrapMp4Box("stco", p.toByteArray());
        }
    }

    private static long computeFirstMinComp(Mp4TrackData track, int limit) {
        long dts = 0L;
        long minComp = Long.MAX_VALUE;
        int n = Math.min(limit, track.sampleCount);
        for (int i = 0; i < n; i++) {
            long comp = dts + track.ctsOffsets[i];
            if (comp < minComp) minComp = comp;
            dts += track.durations[i];
        }
        return minComp == Long.MAX_VALUE ? 0L : minComp;
    }

    private static byte[] buildTrakBox(
        Mp4TrackData track,
        long trackId,
        long trackDurMvhd,
        long elstMediaTime,
        long cttsShift,
        List<Mp4ChunkPlan> allChunks,
        long mdatDataStart,
        boolean use64
    ) throws Exception {
        ByteArrayOutputStream stbl = new ByteArrayOutputStream();
        stbl.write(track.stsdBox);
        stbl.write(buildSttsBox(track));
        byte[] stss = buildStssBox(track);
        if (stss != null) stbl.write(stss);
        byte[] ctts = buildCttsBox(track, cttsShift);
        if (ctts != null) stbl.write(ctts);
        stbl.write(buildStscBox(allChunks, track.isVideo));
        stbl.write(buildStszBox(track));
        stbl.write(buildChunkOffsetBox(allChunks, track.isVideo, mdatDataStart, use64));

        ByteArrayOutputStream minf = new ByteArrayOutputStream();
        minf.write(track.minfHeaderBox);
        minf.write(track.dinfBox);
        minf.write(wrapMp4Box("stbl", stbl.toByteArray()));

        ByteArrayOutputStream mdia = new ByteArrayOutputStream();
        mdia.write(patchMdhdBox(track.mdhdBox, track.mediaDuration));
        mdia.write(track.hdlrBox);
        mdia.write(wrapMp4Box("minf", minf.toByteArray()));

        ByteArrayOutputStream trak = new ByteArrayOutputStream();
        trak.write(patchTkhdBox(track.tkhdBox, trackId, trackDurMvhd));
        if (elstMediaTime >= 0L) {
            trak.write(buildEdtsBox(trackDurMvhd, elstMediaTime));
        }
        trak.write(wrapMp4Box("mdia", mdia.toByteArray()));
        return wrapMp4Box("trak", trak.toByteArray());
    }

    private static boolean remuxIsoBmffTracks(File videoFile, File audioFile, File outFile) {
        try {
            Mp4TrackData vTrack = parseMp4PrimaryTrack(videoFile, true);
            Mp4TrackData aTrack = parseMp4PrimaryTrack(audioFile, false);
            if (vTrack == null || aTrack == null) return false;

            List<Mp4ChunkPlan> vChunks = buildChunkPlans(vTrack, 500_000L, 2L * 1024L * 1024L);
            List<Mp4ChunkPlan> aChunks = buildChunkPlans(aTrack, 500_000L, 512L * 1024L);
            List<Mp4ChunkPlan> allChunks = new ArrayList<>(vChunks.size() + aChunks.size());
            allChunks.addAll(vChunks);
            allChunks.addAll(aChunks);
            Collections.sort(allChunks, (c1, c2) -> {
                int cmp = Long.compare(c1.startTimeUs, c2.startTimeUs);
                if (cmp != 0) return cmp;
                return Boolean.compare(c2.isVideo, c1.isVideo);
            });

            long mdatPayloadBytes = 0L;
            for (Mp4ChunkPlan cp : allChunks) {
                cp.dstOffset = mdatPayloadBytes;
                mdatPayloadBytes += cp.totalBytes;
            }
            if (mdatPayloadBytes <= 0L) return false;

            long mvhdTimescale = 1000L;
            long vShift = (vTrack.hasCts && vTrack.minCts < 0L) ? -vTrack.minCts : 0L;
            long vFirstMinComp = computeFirstMinComp(vTrack, 64);
            long vElstMediaTime;
            if (vTrack.origElstMediaTime >= 0L) {
                vElstMediaTime = vTrack.origElstMediaTime + vShift;
            } else if (vFirstMinComp + vShift > 0L) {
                vElstMediaTime = vFirstMinComp + vShift;
            } else {
                vElstMediaTime = -1L;
            }

            long aShift = (aTrack.hasCts && aTrack.minCts < 0L) ? -aTrack.minCts : 0L;
            long aElstMediaTime = aTrack.origElstMediaTime >= 0L ? (aTrack.origElstMediaTime + aShift) : -1L;

            long vDurMvhd = Math.max(1L, Math.round((vTrack.mediaDuration * (double) mvhdTimescale) / Math.max(1L, vTrack.timescale)));
            long aDurMvhd = Math.max(1L, Math.round((aTrack.mediaDuration * (double) mvhdTimescale) / Math.max(1L, aTrack.timescale)));
            long movieDurMvhd = Math.max(vDurMvhd, aDurMvhd);

            // Detect codec brand cleanly
            String stsdAscii = new String(vTrack.stsdBox, StandardCharsets.ISO_8859_1);
            boolean isAvc = stsdAscii.contains("avc1") || stsdAscii.contains("avc3");
            ByteArrayOutputStream ftypPayload = new ByteArrayOutputStream();
            ftypPayload.write("isom".getBytes(StandardCharsets.US_ASCII));
            writeU32BE(ftypPayload, 512L);
            ftypPayload.write("isom".getBytes(StandardCharsets.US_ASCII));
            ftypPayload.write("iso2".getBytes(StandardCharsets.US_ASCII));
            if (isAvc) {
                ftypPayload.write("avc1".getBytes(StandardCharsets.US_ASCII));
            }
            ftypPayload.write("mp41".getBytes(StandardCharsets.US_ASCII));
            byte[] ftyp = wrapMp4Box("ftyp", ftypPayload.toByteArray());

            byte[] mvhd = buildMvhdBox(mvhdTimescale, movieDurMvhd, 3L);
            boolean use64 = (mdatPayloadBytes + 16L * 1024L * 1024L) > 0xFFFF_FF00L;

            // Pass 1: build moov with dummy offsets to know exact faststart mdatDataStart
            ByteArrayOutputStream moovDummyP = new ByteArrayOutputStream();
            moovDummyP.write(mvhd);
            moovDummyP.write(buildTrakBox(vTrack, 1L, vDurMvhd, vElstMediaTime, vShift, allChunks, 0L, use64));
            moovDummyP.write(buildTrakBox(aTrack, 2L, aDurMvhd, aElstMediaTime, aShift, allChunks, 0L, use64));
            byte[] moovDummy = wrapMp4Box("moov", moovDummyP.toByteArray());

            boolean mdat64 = (mdatPayloadBytes + 8L) > 0xFFFFFFFFL;
            long mdatHeaderSize = mdat64 ? 16L : 8L;
            long mdatDataStart = ftyp.length + moovDummy.length + mdatHeaderSize;

            // Pass 2: rebuild moov with exact final chunk offsets
            ByteArrayOutputStream moovFinalP = new ByteArrayOutputStream();
            moovFinalP.write(mvhd);
            moovFinalP.write(buildTrakBox(vTrack, 1L, vDurMvhd, vElstMediaTime, vShift, allChunks, mdatDataStart, use64));
            moovFinalP.write(buildTrakBox(aTrack, 2L, aDurMvhd, aElstMediaTime, aShift, allChunks, mdatDataStart, use64));
            byte[] moovFinal = wrapMp4Box("moov", moovFinalP.toByteArray());
            if (moovFinal.length != moovDummy.length) return false;

            if (outFile.exists()) outFile.delete();
            try (java.io.RandomAccessFile vRaf = new java.io.RandomAccessFile(videoFile, "r");
                 java.io.RandomAccessFile aRaf = new java.io.RandomAccessFile(audioFile, "r");
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(outFile), 65536)) {
                out.write(ftyp);
                out.write(moovFinal);
                if (mdat64) {
                    byte[] mh = new byte[16];
                    putU32BE(mh, 0, 1L);
                    mh[4] = 'm'; mh[5] = 'd'; mh[6] = 'a'; mh[7] = 't';
                    putU64BE(mh, 8, mdatPayloadBytes + 16L);
                    out.write(mh);
                } else {
                    byte[] mh = new byte[8];
                    putU32BE(mh, 0, mdatPayloadBytes + 8L);
                    mh[4] = 'm'; mh[5] = 'd'; mh[6] = 'a'; mh[7] = 't';
                    out.write(mh);
                }

                byte[] buf = new byte[65536];
                for (Mp4ChunkPlan cp : allChunks) {
                    Mp4TrackData tr = cp.isVideo ? vTrack : aTrack;
                    java.io.RandomAccessFile raf = cp.isVideo ? vRaf : aRaf;
                    int endSample = cp.firstSample + cp.count;
                    for (int s = cp.firstSample; s < endSample; s++) {
                        long off = tr.offsets[s];
                        int remaining = tr.sizes[s];
                        raf.seek(off);
                        while (remaining > 0) {
                            int r = raf.read(buf, 0, Math.min(buf.length, remaining));
                            if (r <= 0) return false;
                            out.write(buf, 0, r);
                            remaining -= r;
                        }
                    }
                }
                out.flush();
            }

            long expectedLen = ftyp.length + moovFinal.length + mdatHeaderSize + mdatPayloadBytes;
            if (!outFile.exists() || outFile.length() != expectedLen) {
                if (outFile.exists()) outFile.delete();
                return false;
            }
            return true;
        } catch (Throwable ignored) {
            if (outFile != null && outFile.exists()) {
                try { outFile.delete(); } catch (Throwable ignored2) {}
            }
            return false;
        }
    }

    private boolean muxMp4AndM4a(File videoFile, File audioFile, File outFile) {
        // Primary path: lossless pure-Java ISO BMFF (MP4/fMP4) remuxer.
        // Preserves exact B-frame composition offsets (ctts), native fps (30/60/120),
        // rotation matrix, timescale, and interleaved faststart chunks with zero dropped frames.
        if (remuxIsoBmffTracks(videoFile, audioFile, outFile)) {
            return true;
        }

        // Fallback path for non-MP4 containers: interleaved MediaMuxer write
        MediaExtractor vExtractor = new MediaExtractor();
        MediaExtractor aExtractor = new MediaExtractor();
        MediaMuxer muxer = null;
        try {
            vExtractor.setDataSource(videoFile.getAbsolutePath());
            aExtractor.setDataSource(audioFile.getAbsolutePath());

            int vTrackIdx = -1;
            MediaFormat vFormat = null;
            for (int i = 0; i < vExtractor.getTrackCount(); i++) {
                MediaFormat fmt = vExtractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    vTrackIdx = i;
                    vFormat = fmt;
                    break;
                }
            }

            int aTrackIdx = -1;
            MediaFormat aFormat = null;
            for (int i = 0; i < aExtractor.getTrackCount(); i++) {
                MediaFormat fmt = aExtractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && (mime.startsWith("audio/mp4a") || mime.equals("audio/mp4") || mime.startsWith("audio/aac"))) {
                    aTrackIdx = i;
                    aFormat = fmt;
                    break;
                }
            }

            if (vTrackIdx < 0 || aTrackIdx < 0 || vFormat == null || aFormat == null) return false;

            vExtractor.selectTrack(vTrackIdx);
            aExtractor.selectTrack(aTrackIdx);

            muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int outVTrack = muxer.addTrack(vFormat);
            int outATrack = muxer.addTrack(aFormat);
            boolean muxStarted = false;
            int vSamples = 0;
            int aSamples = 0;
            try {
                muxer.start();
                muxStarted = true;

                ByteBuffer buffer = ByteBuffer.allocate(2 * 1024 * 1024);
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

                boolean vDone = false;
                boolean aDone = false;
                long lastVPts = -1L;
                long lastAPts = -1L;

                while (!vDone || !aDone) {
                    long nextVTime = vDone ? Long.MAX_VALUE : vExtractor.getSampleTime();
                    long nextATime = aDone ? Long.MAX_VALUE : aExtractor.getSampleTime();
                    if (!vDone && nextVTime < 0L) nextVTime = 0L;
                    if (!aDone && nextATime < 0L) nextATime = 0L;

                    if (!vDone && (aDone || nextVTime <= nextATime)) {
                        int sampleSize = vExtractor.readSampleData(buffer, 0);
                        if (sampleSize < 0) {
                            vDone = true;
                        } else {
                            long pts = Math.max(0L, vExtractor.getSampleTime());
                            if (lastVPts >= 0L && pts <= lastVPts) pts = lastVPts + 1L;
                            lastVPts = pts;
                            info.offset = 0;
                            info.size = sampleSize;
                            info.presentationTimeUs = pts;
                            info.flags = (vExtractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                                ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                            muxer.writeSampleData(outVTrack, buffer, info);
                            vSamples++;
                            vExtractor.advance();
                        }
                    } else if (!aDone) {
                        int sampleSize = aExtractor.readSampleData(buffer, 0);
                        if (sampleSize < 0) {
                            aDone = true;
                        } else {
                            long pts = Math.max(0L, aExtractor.getSampleTime());
                            if (lastAPts >= 0L && pts <= lastAPts) pts = lastAPts + 1L;
                            lastAPts = pts;
                            info.offset = 0;
                            info.size = sampleSize;
                            info.presentationTimeUs = pts;
                            info.flags = 0;
                            muxer.writeSampleData(outATrack, buffer, info);
                            aSamples++;
                            aExtractor.advance();
                        }
                    }
                }

                return vSamples > 0 && aSamples > 0;
            } finally {
                try {
                    if (muxStarted && (vSamples > 0 || aSamples > 0)) {
                        muxer.stop();
                    }
                    muxer.release();
                } catch (Exception ignored) {}
                muxer = null;
            }
        } catch (Exception e) {
            return false;
        } finally {
            try { if (muxer != null) muxer.release(); } catch (Exception ignored) {}
            try { vExtractor.release(); } catch (Exception ignored) {}
            try { aExtractor.release(); } catch (Exception ignored) {}
        }
    }

    private static final int[] ADTS_SAMPLE_RATES = new int[] {
        96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350
    };

    private boolean remuxAdtsAacToM4a(File adtsFile, File outM4a) {
        if (adtsFile == null || !adtsFile.exists() || adtsFile.length() < 16) return false;
        MediaMuxer muxer = null;
        boolean muxStarted = false;
        long frameCount = 0L;
        boolean success = false;
        try (InputStream fis = new BufferedInputStream(new FileInputStream(adtsFile), 65536)) {
            ByteArrayOutputStream rawHolder = new ByteArrayOutputStream((int) Math.min(adtsFile.length(), 16 * 1024 * 1024));
            byte[] tmp = new byte[16384];
            int n;
            while ((n = fis.read(tmp)) != -1) {
                rawHolder.write(tmp, 0, n);
            }
            byte[] data = rawHolder.toByteArray();
            int len = data.length;
            int pos = 0;

            // Skip optional leading ID3v2 header
            while (pos + 10 <= len && data[pos] == 'I' && data[pos + 1] == 'D' && data[pos + 2] == '3') {
                int tagSize = ((data[pos + 6] & 0x7F) << 21)
                    | ((data[pos + 7] & 0x7F) << 14)
                    | ((data[pos + 8] & 0x7F) << 7)
                    | (data[pos + 9] & 0x7F);
                pos += 10 + tagSize;
            }

            muxer = new MediaMuxer(outM4a.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int outTrack = -1;
            int sampleRate = 44100;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            ByteBuffer frameBuf = ByteBuffer.allocate(16384);

            while (pos + 7 <= len) {
                // Skip inline ID3v2 tags inserted at HLS segment boundaries if any
                if (pos + 10 <= len && data[pos] == 'I' && data[pos + 1] == 'D' && data[pos + 2] == '3') {
                    int tagSize = ((data[pos + 6] & 0x7F) << 21)
                        | ((data[pos + 7] & 0x7F) << 14)
                        | ((data[pos + 8] & 0x7F) << 7)
                        | (data[pos + 9] & 0x7F);
                    pos += 10 + tagSize;
                    continue;
                }
                if ((data[pos] & 0xFF) != 0xFF || (data[pos + 1] & 0xF6) != 0xF0) {
                    pos++;
                    continue;
                }

                int protectionAbsent = data[pos + 1] & 0x01;
                int hdrSize = protectionAbsent == 1 ? 7 : 9;
                if (pos + hdrSize > len) break;

                int profile = ((data[pos + 2] & 0xC0) >> 6) + 1;
                if (profile < 1 || profile > 4) profile = 2;
                int freqIdx = (data[pos + 2] & 0x3C) >> 2;
                if (freqIdx < 0 || freqIdx >= ADTS_SAMPLE_RATES.length) {
                    pos++;
                    continue;
                }
                int chanCfg = ((data[pos + 2] & 0x01) << 2) | ((data[pos + 3] & 0xC0) >> 6);
                if (chanCfg <= 0 || chanCfg > 7) chanCfg = 2;
                int frameLen = ((data[pos + 3] & 0x03) << 11)
                    | ((data[pos + 4] & 0xFF) << 3)
                    | ((data[pos + 5] & 0xE0) >> 5);
                if (frameLen < hdrSize || pos + frameLen > len) {
                    pos++;
                    continue;
                }

                if (!muxStarted) {
                    sampleRate = ADTS_SAMPLE_RATES[freqIdx];
                    int asc = (profile << 11) | (freqIdx << 7) | (chanCfg << 3);
                    byte[] csd0 = new byte[] { (byte) ((asc >> 8) & 0xFF), (byte) (asc & 0xFF) };
                    MediaFormat fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, chanCfg);
                    fmt.setByteBuffer("csd-0", ByteBuffer.wrap(csd0));
                    fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, profile);
                    fmt.setInteger(MediaFormat.KEY_IS_ADTS, 0);
                    outTrack = muxer.addTrack(fmt);
                    muxer.start();
                    muxStarted = true;
                }

                int payloadLen = frameLen - hdrSize;
                if (payloadLen > 0) {
                    if (frameBuf.capacity() < payloadLen) {
                        frameBuf = ByteBuffer.allocate(payloadLen + 1024);
                    }
                    frameBuf.clear();
                    frameBuf.put(data, pos + hdrSize, payloadLen);
                    frameBuf.flip();

                    info.offset = 0;
                    info.size = payloadLen;
                    info.presentationTimeUs = (frameCount * 1024L * 1_000_000L) / Math.max(8000, sampleRate);
                    info.flags = MediaCodec.BUFFER_FLAG_KEY_FRAME;
                    muxer.writeSampleData(outTrack, frameBuf, info);
                    frameCount++;
                }
                pos += frameLen;
            }
            success = muxStarted && frameCount > 0 && outM4a.exists() && outM4a.length() > 512;
            return success;
        } catch (Throwable ignored) {
            return false;
        } finally {
            try {
                if (muxer != null) {
                    if (muxStarted && frameCount > 0) muxer.stop();
                    muxer.release();
                }
            } catch (Throwable ignored) {}
            if (!success && outM4a != null && outM4a.exists()) {
                outM4a.delete();
            }
        }
    }

    private boolean demuxAudioToM4a(File inputMedia, File outM4a) {
        if (isAdtsAacHeader(inputMedia) && remuxAdtsAacToM4a(inputMedia, outM4a)) {
            return true;
        }
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean muxStarted = false;
        int sampleCount = 0;
        boolean success = false;
        try {
            extractor.setDataSource(inputMedia.getAbsolutePath());
            int aTrackIdx = -1;
            MediaFormat aFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && (mime.startsWith("audio/mp4a") || mime.equals("audio/mp4") || mime.startsWith("audio/aac"))) {
                    aTrackIdx = i;
                    aFormat = fmt;
                    break;
                }
            }
            if (aTrackIdx < 0 || aFormat == null) return false;
            extractor.selectTrack(aTrackIdx);
            muxer = new MediaMuxer(outM4a.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int outATrack = muxer.addTrack(aFormat);
            muxer.start();
            muxStarted = true;
            ByteBuffer buffer = ByteBuffer.allocate(1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long lastAPts = -1L;
            while (true) {
                int sampleSize = extractor.readSampleData(buffer, 0);
                if (sampleSize < 0) break;
                long pts = Math.max(0L, extractor.getSampleTime());
                if (lastAPts >= 0L && pts <= lastAPts) pts = lastAPts + 1L;
                lastAPts = pts;
                info.offset = 0;
                info.size = sampleSize;
                info.presentationTimeUs = pts;
                info.flags = (extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                muxer.writeSampleData(outATrack, buffer, info);
                sampleCount++;
                extractor.advance();
            }
            success = sampleCount > 0 && outM4a.exists() && outM4a.length() > 512;
            return success;
        } catch (Exception ignored) {
            return false;
        } finally {
            try {
                if (muxer != null) {
                    if (muxStarted && sampleCount > 0) {
                        muxer.stop();
                    }
                    muxer.release();
                }
            } catch (Exception ignored) {}
            try { extractor.release(); } catch (Exception ignored) {}
            if (!success && outM4a != null && outM4a.exists()) {
                outM4a.delete();
            }
        }
    }

    private boolean remuxWebmOpusToOgg(File inputWebm, File outOgg) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean muxStarted = false;
        int sampleCount = 0;
        boolean success = false;
        try {
            extractor.setDataSource(inputWebm.getAbsolutePath());
            int aTrackIdx = -1;
            MediaFormat aFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && (mime.equalsIgnoreCase("audio/opus") || mime.equalsIgnoreCase("audio/vorbis"))) {
                    aTrackIdx = i;
                    aFormat = fmt;
                    break;
                }
            }
            if (aTrackIdx < 0 || aFormat == null) return false;
            extractor.selectTrack(aTrackIdx);
            muxer = new MediaMuxer(outOgg.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG);
            int outATrack = muxer.addTrack(aFormat);
            muxer.start();
            muxStarted = true;
            ByteBuffer buffer = ByteBuffer.allocate(1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long lastAPts = -1L;
            while (true) {
                int sampleSize = extractor.readSampleData(buffer, 0);
                if (sampleSize < 0) break;
                long pts = Math.max(0L, extractor.getSampleTime());
                if (lastAPts >= 0L && pts <= lastAPts) pts = lastAPts + 1L;
                lastAPts = pts;
                info.offset = 0;
                info.size = sampleSize;
                info.presentationTimeUs = pts;
                info.flags = (extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                muxer.writeSampleData(outATrack, buffer, info);
                sampleCount++;
                extractor.advance();
            }
            success = sampleCount > 0 && outOgg.exists() && outOgg.length() > 256;
            return success;
        } catch (Exception ignored) {
            return false;
        } finally {
            try {
                if (muxer != null) {
                    if (muxStarted && sampleCount > 0) {
                        muxer.stop();
                    }
                    muxer.release();
                }
            } catch (Exception ignored) {}
            try { extractor.release(); } catch (Exception ignored) {}
            if (!success && outOgg != null && outOgg.exists()) {
                outOgg.delete();
            }
        }
    }

    private boolean transcodeAudioOnDeviceToM4a(File inputMedia, File outM4a, AtomicBoolean cancelled) {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        boolean muxStarted = false;
        int outTrack = -1;
        int sampleCount = 0;

        try {
            extractor.setDataSource(inputMedia.getAbsolutePath());
            int aTrackIdx = -1;
            MediaFormat inFormat = null;
            String inMime = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    aTrackIdx = i;
                    inFormat = fmt;
                    inMime = mime;
                    break;
                }
            }
            if (aTrackIdx < 0 || inFormat == null || inMime == null) return false;
            extractor.selectTrack(aTrackIdx);

            int initSampleRate = inFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                ? inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int initChannels = inFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                ? Math.max(1, Math.min(2, inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT))) : 2;
            int decPcmEncoding = AudioFormat.ENCODING_PCM_16BIT;
            int decRawChannels = initChannels;

            decoder = MediaCodec.createDecoderByType(inMime);
            decoder.configure(inFormat, null, null, 0);
            decoder.start();

            muxer = new MediaMuxer(outM4a.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            MediaCodec.BufferInfo decInfo = new MediaCodec.BufferInfo();
            MediaCodec.BufferInfo encInfo = new MediaCodec.BufferInfo();

            boolean extractorDone = false;
            boolean decoderDone = false;
            boolean encoderEosQueued = false;
            boolean encoderDone = false;
            int idleAfterEos = 0;
            long lastMuxPts = -1L;
            long startMs = System.currentTimeMillis();

            while (!encoderDone) {
                if (cancelled != null && cancelled.get()) return false;
                if (System.currentTimeMillis() - startMs > 180_000L) return false;

                if (!extractorDone) {
                    int inIdx = decoder.dequeueInputBuffer(5000);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = decoder.getInputBuffer(inIdx);
                        if (inBuf != null) {
                            inBuf.clear();
                            long sampleSize = -1L;
                            try {
                                sampleSize = extractor.getSampleSize();
                            } catch (Throwable ignored) {}
                            if (sampleSize > inBuf.remaining()) {
                                boolean advanced = extractor.advance();
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, advanced ? 0 : MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                if (!advanced) extractorDone = true;
                            } else {
                                int sz = extractor.readSampleData(inBuf, 0);
                                if (sz < 0) {
                                    decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                    extractorDone = true;
                                } else {
                                    long pts = Math.max(0L, extractor.getSampleTime());
                                    decoder.queueInputBuffer(inIdx, 0, sz, pts, 0);
                                    extractor.advance();
                                }
                            }
                        }
                    }
                }

                if (!decoderDone) {
                    int outIdx = decoder.dequeueOutputBuffer(decInfo, 5000);
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        idleAfterEos = 0;
                        MediaFormat decOutFmt = decoder.getOutputFormat();
                        if (Build.VERSION.SDK_INT >= 24 && decOutFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            decPcmEncoding = decOutFmt.getInteger(MediaFormat.KEY_PCM_ENCODING);
                        }
                        if (decOutFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            decRawChannels = Math.max(1, decOutFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                        }
                        if (encoder == null) {
                            int sr = decOutFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                                ? decOutFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : initSampleRate;
                            int ch = Math.max(1, Math.min(2, decRawChannels));
                            MediaFormat encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, ch);
                            encFmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
                            encFmt.setInteger(MediaFormat.KEY_BIT_RATE, 192000);
                            encFmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024);
                            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
                            encoder.configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                            encoder.start();
                        }
                    } else if (outIdx >= 0) {
                        idleAfterEos = 0;
                        if (encoder == null) {
                            MediaFormat encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, initSampleRate, initChannels);
                            encFmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
                            encFmt.setInteger(MediaFormat.KEY_BIT_RATE, 192000);
                            encFmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024);
                            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
                            encoder.configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                            encoder.start();
                        }

                        ByteBuffer rawOut = decoder.getOutputBuffer(outIdx);
                        if (rawOut != null && decInfo.size > 0 && (decInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            rawOut.position(decInfo.offset);
                            rawOut.limit(decInfo.offset + decInfo.size);
                            ByteBuffer pcmBuf = normalizePcmTo16BitLE(rawOut, decPcmEncoding, decRawChannels);
                            while (pcmBuf.hasRemaining()) {
                                if (cancelled != null && cancelled.get()) return false;
                                if (System.currentTimeMillis() - startMs > 180_000L) return false;
                                int encInIdx = encoder.dequeueInputBuffer(2000);
                                if (encInIdx >= 0) {
                                    ByteBuffer encInBuf = encoder.getInputBuffer(encInIdx);
                                    if (encInBuf != null) {
                                        encInBuf.clear();
                                        int chunk = Math.min(encInBuf.remaining(), pcmBuf.remaining());
                                        int prevLimit = pcmBuf.limit();
                                        pcmBuf.limit(pcmBuf.position() + chunk);
                                        encInBuf.put(pcmBuf);
                                        pcmBuf.limit(prevLimit);
                                        encoder.queueInputBuffer(encInIdx, 0, chunk, Math.max(0L, decInfo.presentationTimeUs), 0);
                                    }
                                }
                                // Drain encoder outputs inside PCM loop to prevent MediaCodec buffer deadlock
                                int innerOutIdx = encoder.dequeueOutputBuffer(encInfo, 0);
                                while (innerOutIdx != MediaCodec.INFO_TRY_AGAIN_LATER) {
                                    if (innerOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                                        if (!muxStarted) {
                                            outTrack = muxer.addTrack(encoder.getOutputFormat());
                                            muxer.start();
                                            muxStarted = true;
                                        }
                                    } else if (innerOutIdx >= 0) {
                                        ByteBuffer aacBuf = encoder.getOutputBuffer(innerOutIdx);
                                        if (aacBuf != null && encInfo.size > 0 && (encInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                            if (!muxStarted) {
                                                outTrack = muxer.addTrack(encoder.getOutputFormat());
                                                muxer.start();
                                                muxStarted = true;
                                            }
                                            aacBuf.position(encInfo.offset);
                                            aacBuf.limit(encInfo.offset + encInfo.size);
                                            if (lastMuxPts >= 0L && encInfo.presentationTimeUs <= lastMuxPts) {
                                                encInfo.presentationTimeUs = lastMuxPts + 1L;
                                            }
                                            lastMuxPts = encInfo.presentationTimeUs;
                                            muxer.writeSampleData(outTrack, aacBuf, encInfo);
                                            sampleCount++;
                                        }
                                        encoder.releaseOutputBuffer(innerOutIdx, false);
                                        if ((encInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                            encoderDone = true;
                                            break;
                                        }
                                    }
                                    innerOutIdx = encoder.dequeueOutputBuffer(encInfo, 0);
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false);
                        if ((decInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            decoderDone = true;
                        }
                    } else if (extractorDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        idleAfterEos++;
                        if (idleAfterEos > 500) {
                            decoderDone = true;
                        }
                    }
                } else if (encoder != null && !encoderEosQueued) {
                    int encInIdx = encoder.dequeueInputBuffer(5000);
                    if (encInIdx >= 0) {
                        encoder.queueInputBuffer(encInIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        encoderEosQueued = true;
                    }
                } else if (encoder == null) {
                    return false;
                }

                if (encoder != null) {
                    int encOutIdx = encoder.dequeueOutputBuffer(encInfo, 5000);
                    while (encOutIdx != MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            if (!muxStarted) {
                                outTrack = muxer.addTrack(encoder.getOutputFormat());
                                muxer.start();
                                muxStarted = true;
                            }
                        } else if (encOutIdx >= 0) {
                            ByteBuffer aacBuf = encoder.getOutputBuffer(encOutIdx);
                            if (aacBuf != null && encInfo.size > 0 && (encInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                if (!muxStarted) {
                                    outTrack = muxer.addTrack(encoder.getOutputFormat());
                                    muxer.start();
                                    muxStarted = true;
                                }
                                aacBuf.position(encInfo.offset);
                                aacBuf.limit(encInfo.offset + encInfo.size);
                                if (lastMuxPts >= 0L && encInfo.presentationTimeUs <= lastMuxPts) {
                                    encInfo.presentationTimeUs = lastMuxPts + 1L;
                                }
                                lastMuxPts = encInfo.presentationTimeUs;
                                muxer.writeSampleData(outTrack, aacBuf, encInfo);
                                sampleCount++;
                            }
                            encoder.releaseOutputBuffer(encOutIdx, false);
                            if ((encInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encoderDone = true;
                                break;
                            }
                        }
                        encOutIdx = encoder.dequeueOutputBuffer(encInfo, 0);
                    }
                }
            }

            return sampleCount > 0 && outM4a.exists() && outM4a.length() > 0;
        } catch (Exception ignored) {
            return false;
        } finally {
            try { if (decoder != null) { decoder.stop(); decoder.release(); } } catch (Exception ignored) {}
            try { if (encoder != null) { encoder.stop(); encoder.release(); } } catch (Exception ignored) {}
            try {
                if (muxer != null) {
                    if (muxStarted && sampleCount > 0) muxer.stop();
                    muxer.release();
                }
            } catch (Exception ignored) {}
            try { extractor.release(); } catch (Exception ignored) {}
        }
    }

    private static ByteBuffer normalizePcmTo16BitLE(ByteBuffer src, int pcmEncoding, int rawChannels) {
        int outCh = Math.max(1, Math.min(2, rawChannels));
        if (pcmEncoding == AudioFormat.ENCODING_PCM_16BIT && rawChannels <= 2) {
            return src;
        }
        byte[] raw = new byte[src.remaining()];
        src.get(raw);
        int bps = (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT || pcmEncoding == 22 /* ENCODING_PCM_32BIT */)
            ? 4
            : (pcmEncoding == 21 /* ENCODING_PCM_24BIT_PACKED */ ? 3 : (pcmEncoding == AudioFormat.ENCODING_PCM_8BIT ? 1 : 2));
        int stride = Math.max(1, bps * Math.max(1, rawChannels));
        int frames = raw.length / stride;
        ByteBuffer inBb = ByteBuffer.wrap(raw).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        ByteBuffer outBb = ByteBuffer.allocate(frames * outCh * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < frames; i++) {
            int base = i * stride;
            for (int c = 0; c < outCh; c++) {
                int off = base + Math.min(c, Math.max(0, rawChannels - 1)) * bps;
                int s16;
                if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                    float f = Math.max(-1.0f, Math.min(1.0f, inBb.getFloat(off)));
                    s16 = Math.round(f * 32767.0f);
                } else if (pcmEncoding == 22 /* ENCODING_PCM_32BIT */) {
                    s16 = inBb.getInt(off) >> 16;
                } else if (pcmEncoding == 21 /* ENCODING_PCM_24BIT_PACKED */) {
                    int b1 = inBb.get(off + 1) & 0xFF;
                    int b2 = inBb.get(off + 2);
                    s16 = (b2 << 8) | b1;
                } else if (pcmEncoding == AudioFormat.ENCODING_PCM_8BIT) {
                    s16 = (((inBb.get(off) & 0xFF) ^ 0x80) << 8);
                } else {
                    s16 = inBb.getShort(off);
                }
                outBb.putShort((short) Math.max(-32768, Math.min(32767, s16)));
            }
        }
        outBb.flip();
        return outBb;
    }

    private static final class SavedMediaRef {
        final String savedPath;
        final String contentUri;
        SavedMediaRef(String savedPath, String contentUri) {
            this.savedPath = savedPath != null ? savedPath : "";
            this.contentUri = contentUri != null ? contentUri : "";
        }
    }

    private SavedMediaRef insertMediaStoreFileRef(
        File sourceFile,
        Uri collectionUri,
        String relPath,
        String filename,
        String mimeType
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null;
        try {
            ContentResolver resolver = safeContext().getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
            if (mimeType != null && !mimeType.isEmpty()) {
                values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
            }
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, relPath);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);

            Uri uri = resolver.insert(collectionUri, values);
            if (uri == null) return null;

            try (InputStream in = new FileInputStream(sourceFile);
                 OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) {
                    try { resolver.delete(uri, null, null); } catch (Exception ignored) {}
                    return null;
                }
                byte[] buf = new byte[16384];
                int len;
                while ((len = in.read(buf)) > 0) {
                    out.write(buf, 0, len);
                }
                out.flush();
            }

            try {
                values.clear();
                values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                resolver.update(uri, values, null, null);
            } catch (Exception ignored) {}
            return new SavedMediaRef(relPath + "/" + filename, uri.toString());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String appendSuffixBeforeExt(String filename, String suffix) {
        int dot = filename.lastIndexOf('.');
        if (dot > 0) {
            return filename.substring(0, dot) + suffix + filename.substring(dot);
        }
        return filename + suffix;
    }

    private SavedMediaRef saveToDownloadsRef(File sourceFile, String filename, String mimeType) throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            String dlRel = Environment.DIRECTORY_DOWNLOADS + "/Tanzeelati";
            String uniqueSuffix = "_" + (System.currentTimeMillis() % 100000L);
            String uniqueName = appendSuffixBeforeExt(filename, uniqueSuffix);

            SavedMediaRef saved = insertMediaStoreFileRef(sourceFile, MediaStore.Downloads.EXTERNAL_CONTENT_URI, dlRel, filename, mimeType);
            if (saved != null) return saved;

            saved = insertMediaStoreFileRef(sourceFile, MediaStore.Downloads.EXTERNAL_CONTENT_URI, dlRel, uniqueName, mimeType);
            if (saved != null) return saved;

            // Fall back to Pictures/Movies/Music MediaStore collections when strict OEM Downloads provider rejects media MIMEs
            if (mimeType != null && mimeType.startsWith("image/")) {
                String picRel = Environment.DIRECTORY_PICTURES + "/Tanzeelati";
                saved = insertMediaStoreFileRef(sourceFile, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, picRel, filename, mimeType);
                if (saved != null) return saved;
                saved = insertMediaStoreFileRef(sourceFile, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, picRel, uniqueName, "image/jpeg");
                if (saved != null) return saved;
            } else if (mimeType != null && mimeType.startsWith("video/")) {
                String vidRel = Environment.DIRECTORY_MOVIES + "/Tanzeelati";
                saved = insertMediaStoreFileRef(sourceFile, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vidRel, filename, mimeType);
                if (saved != null) return saved;
                saved = insertMediaStoreFileRef(sourceFile, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vidRel, uniqueName, "video/mp4");
                if (saved != null) return saved;
            } else if (mimeType != null && mimeType.startsWith("audio/")) {
                String musRel = Environment.DIRECTORY_MUSIC + "/Tanzeelati";
                saved = insertMediaStoreFileRef(sourceFile, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, musRel, filename, mimeType);
                if (saved != null) return saved;
                saved = insertMediaStoreFileRef(sourceFile, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, musRel, uniqueName, mimeType);
                if (saved != null) return saved;
            }

            saved = insertMediaStoreFileRef(sourceFile, MediaStore.Downloads.EXTERNAL_CONTENT_URI, dlRel, uniqueName, "application/octet-stream");
            if (saved != null) return saved;

            throw new Exception("MEDIASTORE_INSERT_FAILED");
        } else {
            File dlDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Tanzeelati");
            if (!dlDir.exists()) dlDir.mkdirs();
            File dest = new File(dlDir, filename);
            if (dest.exists()) {
                dest = new File(dlDir, appendSuffixBeforeExt(filename, "_" + (System.currentTimeMillis() % 100000L)));
            }
            copyFile(sourceFile, dest);
            MediaScannerConnection.scanFile(safeContext(), new String[] { dest.getAbsolutePath() }, new String[] { mimeType }, null);
            String absPath = dest.getAbsolutePath();
            String uriStr = absPath;
            try {
                uriStr = FileProvider.getUriForFile(
                    safeContext(),
                    safeContext().getPackageName() + ".fileprovider",
                    dest
                ).toString();
            } catch (Exception ignored) {}
            return new SavedMediaRef(absPath, uriStr);
        }
    }

    private String saveToDownloads(File sourceFile, String filename, String mimeType) throws Exception {
        return saveToDownloadsRef(sourceFile, filename, mimeType).savedPath;
    }

    private static String inferMediaMimeFromName(String filename, boolean isAudio, boolean isImage) {
        String lower = filename != null ? filename.toLowerCase(Locale.US) : "";
        if (isImage || lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".m4a")) return "audio/mp4";
        if (lower.endsWith(".opus") || lower.endsWith(".ogg")) return "audio/ogg";
        if (lower.endsWith(".wav")) return "audio/wav";
        if (lower.endsWith(".mp3") || isAudio) return "audio/mpeg";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mkv")) return "video/x-matroska";
        return "video/mp4";
    }

    private boolean isContentUriReadable(Context ctx, Uri uri) {
        if (ctx == null || uri == null) return false;
        ParcelFileDescriptor pfd = null;
        try {
            pfd = ctx.getContentResolver().openFileDescriptor(uri, "r");
            return pfd != null;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (pfd != null) {
                try { pfd.close(); } catch (Exception ignored) {}
            }
        }
    }

    private Uri queryMediaStoreByName(Context ctx, Uri collection, String displayName, boolean preferTanzeelatiFolder) {
        if (ctx == null || collection == null || displayName == null || displayName.isEmpty()) return null;
        String[] projection = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            ? new String[] { MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH }
            : new String[] { MediaStore.MediaColumns._ID };
        String selection = MediaStore.MediaColumns.DISPLAY_NAME + " = ?";
        String[] selArgs = new String[] { displayName };
        if (preferTanzeelatiFolder && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selection = MediaStore.MediaColumns.DISPLAY_NAME + " = ? AND " + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?";
            selArgs = new String[] { displayName, "%Tanzeelati%" };
        }
        Cursor cursor = null;
        try {
            cursor = ctx.getContentResolver().query(
                collection,
                projection,
                selection,
                selArgs,
                MediaStore.MediaColumns.DATE_ADDED + " DESC"
            );
            if (cursor != null && cursor.moveToFirst()) {
                long id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID));
                Uri candidate = ContentUris.withAppendedId(collection, id);
                if (isContentUriReadable(ctx, candidate)) {
                    return candidate;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
        }
        return null;
    }

    private Uri resolveSavedMediaUri(Context ctx, String rawUri, String savedPath, String filename, boolean isAudio, boolean isImage) {
        // 1. Direct saved content:// URI
        if (rawUri != null && rawUri.startsWith("content://")) {
            try {
                Uri parsed = Uri.parse(rawUri);
                if (isContentUriReadable(ctx, parsed)) return parsed;
            } catch (Exception ignored) {}
        }

        // 2. Direct legacy file path
        if (savedPath != null && savedPath.startsWith("/")) {
            try {
                File f = new File(savedPath);
                if (f.exists() && f.length() > 0) {
                    return FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", f);
                }
            } catch (Exception ignored) {}
        }

        // 3. Extract filename if missing
        String targetName = filename != null ? filename.trim() : "";
        if (targetName.isEmpty() && savedPath != null && !savedPath.isEmpty()) {
            int slash = savedPath.lastIndexOf('/');
            targetName = slash >= 0 ? savedPath.substring(slash + 1) : savedPath;
        }
        if (targetName.isEmpty()) return null;

        // 4. MediaStore lookup (works for previously saved history items too!)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            List<Uri> collections = new ArrayList<>();
            collections.add(MediaStore.Downloads.EXTERNAL_CONTENT_URI);
            if (isImage) {
                collections.add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            } else if (isAudio) {
                collections.add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI);
                collections.add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
            } else {
                collections.add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
                collections.add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI);
            }
            for (Uri col : collections) {
                Uri found = queryMediaStoreByName(ctx, col, targetName, true);
                if (found != null) return found;
            }
            for (Uri col : collections) {
                Uri found = queryMediaStoreByName(ctx, col, targetName, false);
                if (found != null) return found;
            }
        } else {
            File[] candidates = new File[] {
                new File(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Tanzeelati"), targetName),
                new File(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Tanzeelati"), targetName),
                new File(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Tanzeelati"), targetName),
                new File(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Tanzeelati"), targetName),
            };
            for (File f : candidates) {
                if (f.exists() && f.length() > 0) {
                    try {
                        return FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", f);
                    } catch (Exception ignored) {}
                }
            }
        }
        return null;
    }

    @PluginMethod
    public void openSavedMedia(PluginCall call) {
        String rawUri = call.getString("uri", "");
        String savedPath = call.getString("savedPath", "");
        String filename = call.getString("filename", "");
        String mimeType = call.getString("mimeType", "");
        boolean isAudio = Boolean.TRUE.equals(call.getBoolean("isAudio", false));
        boolean isImage = Boolean.TRUE.equals(call.getBoolean("isImage", false));

        Context ctx = safeContext();
        String effMime = (mimeType != null && !mimeType.trim().isEmpty())
            ? mimeType.trim()
            : inferMediaMimeFromName(filename, isAudio, isImage);

        Uri targetUri = resolveSavedMediaUri(ctx, rawUri, savedPath, filename, isAudio, isImage);
        if (targetUri == null) {
            JSObject out = new JSObject();
            out.put("ok", false);
            out.put("error", "FILE_NOT_FOUND");
            call.resolve(out);
            return;
        }

        String wildcardMime = isImage ? "image/*" : isAudio ? "audio/*" : "video/*";
        String[] mimesToTry = effMime.equals(wildcardMime)
            ? new String[] { effMime }
            : new String[] { effMime, wildcardMime };

        Activity activity = getActivity();
        Context launchCtx = activity != null ? activity : ctx;

        for (String mime : mimesToTry) {
            try {
                Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                viewIntent.setDataAndType(targetUri, mime);
                viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (activity == null) {
                    viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
                launchCtx.startActivity(viewIntent);
                JSObject out = new JSObject();
                out.put("ok", true);
                out.put("uri", targetUri.toString());
                call.resolve(out);
                return;
            } catch (ActivityNotFoundException ignored) {
                // Retry with wildcard MIME
            } catch (Exception ignored) {
                break;
            }
        }

        JSObject out = new JSObject();
        out.put("ok", false);
        out.put("error", "NO_PLAYER");
        call.resolve(out);
    }

    @PluginMethod
    public void shareSavedMedia(PluginCall call) {
        String rawUri = call.getString("uri", "");
        String savedPath = call.getString("savedPath", "");
        String filename = call.getString("filename", "");
        String mimeType = call.getString("mimeType", "");
        String chooserTitle = call.getString("chooserTitle", "");
        boolean isAudio = Boolean.TRUE.equals(call.getBoolean("isAudio", false));
        boolean isImage = Boolean.TRUE.equals(call.getBoolean("isImage", false));

        Context ctx = safeContext();
        String effMime = (mimeType != null && !mimeType.trim().isEmpty())
            ? mimeType.trim()
            : inferMediaMimeFromName(filename, isAudio, isImage);

        Uri targetUri = resolveSavedMediaUri(ctx, rawUri, savedPath, filename, isAudio, isImage);
        if (targetUri == null) {
            JSObject out = new JSObject();
            out.put("ok", false);
            out.put("error", "FILE_NOT_FOUND");
            call.resolve(out);
            return;
        }

        String wildcardMime = isImage ? "image/*" : isAudio ? "audio/*" : "video/*";
        String cleanChooser = (chooserTitle != null && !chooserTitle.trim().isEmpty())
            ? chooserTitle.trim()
            : (filename != null && !filename.trim().isEmpty() ? filename.trim() : "Share");

        Activity activity = getActivity();
        if (activity == null) {
            JSObject out = new JSObject();
            out.put("ok", false);
            out.put("error", "NO_ACTIVITY");
            call.resolve(out);
            return;
        }

        String[] mimesToTry = effMime.equals(wildcardMime)
            ? new String[] { effMime }
            : new String[] { effMime, wildcardMime };

        activity.runOnUiThread(() -> {
            for (String mime : mimesToTry) {
                try {
                    Intent sendIntent = new Intent(Intent.ACTION_SEND);
                    sendIntent.setType(mime);
                    sendIntent.putExtra(Intent.EXTRA_STREAM, targetUri);
                    if (filename != null && !filename.trim().isEmpty()) {
                        sendIntent.putExtra(Intent.EXTRA_TITLE, filename.trim());
                        sendIntent.putExtra(Intent.EXTRA_SUBJECT, filename.trim());
                    }
                    sendIntent.setClipData(ClipData.newRawUri(cleanChooser, targetUri));
                    sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                    Intent chooser = Intent.createChooser(sendIntent, cleanChooser);
                    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    activity.startActivity(chooser);

                    JSObject out = new JSObject();
                    out.put("ok", true);
                    out.put("uri", targetUri.toString());
                    call.resolve(out);
                    return;
                } catch (ActivityNotFoundException ignored) {
                    // Retry with wildcard MIME
                } catch (Throwable ignored) {
                    break;
                }
            }
            JSObject out = new JSObject();
            out.put("ok", false);
            out.put("error", "NO_SHARE_APP");
            call.resolve(out);
        });
    }

    private static String extractYouTubePlaylistIdNative(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return null;
        try {
            URL parsed = new URL(rawUrl.trim());
            String host = parsed.getHost() != null ? parsed.getHost().toLowerCase(Locale.US) : "";
            if (host.startsWith("www.")) host = host.substring(4);
            if (host.startsWith("m.")) host = host.substring(2);
            if (!"youtube.com".equals(host) && !"music.youtube.com".equals(host) && !"youtu.be".equals(host)) {
                return null;
            }
            String query = parsed.getQuery();
            if (query == null || query.isEmpty()) return null;
            for (String pair : query.split("&")) {
                int eq = pair.indexOf('=');
                if (eq <= 0) continue;
                String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                if ("list".equals(k)) {
                    String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8").trim();
                    if (v.matches("^[A-Za-z0-9_-]{8,128}$")) return v;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String readYtJsonText(JSONObject obj) {
        if (obj == null) return "";
        String simple = obj.optString("simpleText", "");
        if (!simple.isEmpty()) return simple.trim();
        JSONArray runs = obj.optJSONArray("runs");
        if (runs != null && runs.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < runs.length(); i++) {
                JSONObject r = runs.optJSONObject(i);
                if (r != null) sb.append(r.optString("text", ""));
            }
            return sb.toString().trim();
        }
        return "";
    }

    private static void appendPlaylistItemsFromArray(JSONArray contents, String fallbackAuthor, JSArray outItems, HashSet<String> seenIds, List<String> nextTokenHolder) {
        if (contents == null) return;
        for (int i = 0; i < contents.length() && outItems.length() < 200; i++) {
            JSONObject node = contents.optJSONObject(i);
            if (node == null) continue;
            JSONObject v = node.optJSONObject("playlistVideoRenderer");
            if (v != null) {
                String vid = v.optString("videoId", "").trim();
                if (!vid.matches("^[A-Za-z0-9_-]{6,20}$") || seenIds.contains(vid)) continue;
                seenIds.add(vid);
                String vTitle = readYtJsonText(v.optJSONObject("title"));
                boolean unavailable = vTitle.isEmpty()
                    || vTitle.matches("(?i)^\\[(deleted|private)\\s+video\\]$")
                    || vTitle.matches("^فيديو (محذوف|خاص)$");
                String durText = readYtJsonText(v.optJSONObject("lengthText"));
                int durSec = 0;
                try {
                    String ls = v.optString("lengthSeconds", "0");
                    durSec = Integer.parseInt(ls);
                } catch (Exception ignored) {}
                if (durText.isEmpty() && durSec > 0) {
                    durText = formatDuration(durSec);
                }
                String vAuthor = readYtJsonText(v.optJSONObject("shortBylineText"));
                if (vAuthor.isEmpty()) vAuthor = fallbackAuthor;
                String bestThumb = "https://i.ytimg.com/vi/" + vid + "/hqdefault.jpg";
                JSONObject thObj = v.optJSONObject("thumbnail");
                JSONArray thumbs = thObj != null ? thObj.optJSONArray("thumbnails") : null;
                if (thumbs != null && thumbs.length() > 0) {
                    JSONObject lastTh = thumbs.optJSONObject(thumbs.length() - 1);
                    String tu = lastTh != null ? lastTh.optString("url", "") : "";
                    if (tu.startsWith("https://")) bestThumb = tu;
                }
                JSObject item = new JSObject();
                item.put("id", vid);
                item.put("index", outItems.length() + 1);
                item.put("url", "https://www.youtube.com/watch?v=" + vid);
                item.put("title", vTitle.isEmpty() ? (unavailable ? "Unavailable video" : vid) : vTitle);
                item.put("author", vAuthor);
                item.put("duration", durText);
                item.put("durationSec", durSec);
                item.put("thumbnail", bestThumb);
                item.put("unavailable", unavailable);
                outItems.put(item);
                continue;
            }
            JSONObject cont = node.optJSONObject("continuationItemRenderer");
            if (cont != null && nextTokenHolder.isEmpty()) {
                JSONObject ep = cont.optJSONObject("continuationEndpoint");
                JSONObject cmd = ep != null ? ep.optJSONObject("continuationCommand") : null;
                String tok = cmd != null ? cmd.optString("token", "") : "";
                if (!tok.isEmpty()) nextTokenHolder.add(tok);
            }
        }
    }

    private JSONObject postYouTubeBrowse(JSONObject payload, String hl) {
        HttpURLConnection conn = null;
        try {
            URL u = new URL("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false");
            conn = (HttpURLConnection) u.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("User-Agent", DESKTOP_CHROME_UA);
            conn.setRequestProperty("Accept-Language", hl + ",en;q=0.8");
            byte[] data = payload.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(data);
            }
            if (conn.getResponseCode() != 200) return null;
            String respText = readStreamAsString(conn.getInputStream());
            return new JSONObject(respText);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    @PluginMethod
    public void resolvePlaylist(PluginCall call) {
        String rawUrl = call.getString("url", "");
        String lang = "en".equals(call.getString("lang", "ar")) ? "en" : "ar";
        String listId = extractYouTubePlaylistIdNative(extractCleanUrl(rawUrl));
        if (listId == null) {
            call.reject("INVALID_PLAYLIST_URL");
            return;
        }
        executor.execute(() -> {
            String title = "";
            String author = "";
            JSArray outItems = new JSArray();
            HashSet<String> seenIds = new HashSet<>();
            String hl = "en".equals(lang) ? "en" : "ar";
            String canonicalUrl = "https://www.youtube.com/playlist?list=" + listId;

            // Tier 1: InnerTube browse API with continuation pagination (up to 200 videos)
            try {
                JSONObject clientObj = new JSONObject();
                clientObj.put("clientName", "WEB");
                clientObj.put("clientVersion", "2.20250101.00.00");
                clientObj.put("hl", hl);
                clientObj.put("gl", "US");
                JSONObject ctxObj = new JSONObject();
                ctxObj.put("client", clientObj);

                JSONObject body = new JSONObject();
                body.put("context", ctxObj);
                body.put("browseId", "VL" + listId);

                JSONObject json = postYouTubeBrowse(body, hl);
                if (json != null) {
                    JSONObject meta = json.optJSONObject("metadata");
                    JSONObject plMeta = meta != null ? meta.optJSONObject("playlistMetadataRenderer") : null;
                    if (plMeta != null) title = plMeta.optString("title", "").trim();
                    JSONObject header = json.optJSONObject("header");
                    JSONObject plHeader = header != null ? header.optJSONObject("playlistHeaderRenderer") : null;
                    if (plHeader != null) {
                        if (title.isEmpty()) title = readYtJsonText(plHeader.optJSONObject("title"));
                        author = readYtJsonText(plHeader.optJSONObject("ownerText"));
                    }

                    List<String> nextToken = new ArrayList<>();
                    JSONObject contentsObj = json.optJSONObject("contents");
                    JSONObject twoCol = contentsObj != null ? contentsObj.optJSONObject("twoColumnBrowseResultsRenderer") : null;
                    JSONArray tabs = twoCol != null ? twoCol.optJSONArray("tabs") : null;
                    if (tabs != null) {
                        for (int t = 0; t < tabs.length(); t++) {
                            JSONObject tabR = tabs.optJSONObject(t);
                            tabR = tabR != null ? tabR.optJSONObject("tabRenderer") : null;
                            JSONObject tabContent = tabR != null ? tabR.optJSONObject("content") : null;
                            JSONObject secList = tabContent != null ? tabContent.optJSONObject("sectionListRenderer") : null;
                            JSONArray secs = secList != null ? secList.optJSONArray("contents") : null;
                            if (secs == null) continue;
                            for (int s = 0; s < secs.length(); s++) {
                                JSONObject itemSec = secs.optJSONObject(s);
                                itemSec = itemSec != null ? itemSec.optJSONObject("itemSectionRenderer") : null;
                                JSONArray itemContents = itemSec != null ? itemSec.optJSONArray("contents") : null;
                                if (itemContents == null || itemContents.length() == 0) continue;
                                JSONObject plWrap = itemContents.optJSONObject(0);
                                JSONObject plList = plWrap != null ? plWrap.optJSONObject("playlistVideoListRenderer") : null;
                                if (plList != null) {
                                    appendPlaylistItemsFromArray(plList.optJSONArray("contents"), author, outItems, seenIds, nextToken);
                                }
                            }
                        }
                    }

                    int pageGuard = 0;
                    while (!nextToken.isEmpty() && outItems.length() < 200 && pageGuard < 3) {
                        pageGuard++;
                        String tok = nextToken.get(0);
                        nextToken.clear();
                        JSONObject contBody = new JSONObject();
                        contBody.put("context", ctxObj);
                        contBody.put("continuation", tok);
                        JSONObject cJson = postYouTubeBrowse(contBody, hl);
                        if (cJson == null) break;
                        JSONArray actions = cJson.optJSONArray("onResponseReceivedActions");
                        if (actions == null) break;
                        for (int a = 0; a < actions.length(); a++) {
                            JSONObject act = actions.optJSONObject(a);
                            JSONObject append = act != null ? act.optJSONObject("appendContinuationItemsAction") : null;
                            if (append != null) {
                                appendPlaylistItemsFromArray(append.optJSONArray("continuationItems"), author, outItems, seenIds, nextToken);
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }

            // Tier 2 fallback: direct HTML ytInitialData parse
            if (outItems.length() == 0) {
                HttpURLConnection conn = null;
                try {
                    String pageUrl = "https://www.youtube.com/playlist?list=" + URLEncoder.encode(listId, "UTF-8") + "&hl=" + hl;
                    conn = openConnectionFollowingRedirects(pageUrl, DESKTOP_CHROME_UA, 15000, "GET", false);
                    if (conn.getResponseCode() == 200) {
                        String html = readStreamAsString(conn.getInputStream());
                        Matcher m = Pattern.compile("var\\s+ytInitialData\\s*=\\s*(\\{[\\s\\S]*?\\});\\s*</script>").matcher(html);
                        if (!m.find()) {
                            m = Pattern.compile("window\\[\"ytInitialData\"\\]\\s*=\\s*(\\{[\\s\\S]*?\\});").matcher(html);
                            if (!m.find()) m = null;
                        }
                        if (m != null) {
                            JSONObject data = new JSONObject(m.group(1));
                            JSONObject meta = data.optJSONObject("metadata");
                            JSONObject plMeta = meta != null ? meta.optJSONObject("playlistMetadataRenderer") : null;
                            if (plMeta != null && title.isEmpty()) title = plMeta.optString("title", "").trim();
                            JSONObject header = data.optJSONObject("header");
                            JSONObject plHeader = header != null ? header.optJSONObject("playlistHeaderRenderer") : null;
                            if (plHeader != null) {
                                if (title.isEmpty()) title = readYtJsonText(plHeader.optJSONObject("title"));
                                if (author.isEmpty()) author = readYtJsonText(plHeader.optJSONObject("ownerText"));
                            }
                            JSONObject contentsObj = data.optJSONObject("contents");
                            JSONObject twoCol = contentsObj != null ? contentsObj.optJSONObject("twoColumnBrowseResultsRenderer") : null;
                            JSONArray tabs = twoCol != null ? twoCol.optJSONArray("tabs") : null;
                            List<String> dummyNext = new ArrayList<>();
                            if (tabs != null) {
                                for (int t = 0; t < tabs.length(); t++) {
                                    JSONObject tabR = tabs.optJSONObject(t);
                                    tabR = tabR != null ? tabR.optJSONObject("tabRenderer") : null;
                                    JSONObject tabContent = tabR != null ? tabR.optJSONObject("content") : null;
                                    JSONObject secList = tabContent != null ? tabContent.optJSONObject("sectionListRenderer") : null;
                                    JSONArray secs = secList != null ? secList.optJSONArray("contents") : null;
                                    if (secs == null) continue;
                                    for (int s = 0; s < secs.length(); s++) {
                                        JSONObject itemSec = secs.optJSONObject(s);
                                        itemSec = itemSec != null ? itemSec.optJSONObject("itemSectionRenderer") : null;
                                        JSONArray itemContents = itemSec != null ? itemSec.optJSONArray("contents") : null;
                                        if (itemContents == null || itemContents.length() == 0) continue;
                                        JSONObject plWrap = itemContents.optJSONObject(0);
                                        JSONObject plList = plWrap != null ? plWrap.optJSONObject("playlistVideoListRenderer") : null;
                                        if (plList != null) {
                                            appendPlaylistItemsFromArray(plList.optJSONArray("contents"), author, outItems, seenIds, dummyNext);
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }

            if (outItems.length() == 0) {
                call.reject("PLAYLIST_EXTRACTION_FAILED");
                return;
            }
            JSObject res = new JSObject();
            res.put("playlistId", listId);
            res.put("url", canonicalUrl);
            res.put("title", title.isEmpty() ? "YouTube Playlist" : title);
            res.put("author", author.isEmpty() ? "YouTube" : author);
            res.put("itemCount", outItems.length());
            res.put("items", outItems);
            call.resolve(res);
        });
    }

    private static String inferCdnReferer(String urlStr) {
        if (urlStr == null) return null;
        String lower = urlStr.toLowerCase(Locale.US);
        if (lower.contains("fbcdn.net") || lower.contains("facebook.com")) return "https://www.facebook.com/";
        if (lower.contains("cdninstagram.com") || lower.contains("instagram.com")) return "https://www.instagram.com/";
        if (lower.contains("tiktok") || lower.contains("muscdn") || lower.contains("byteoversea")) return "https://www.tiktok.com/";
        if (lower.contains("twimg.com") || lower.contains("twitter.com") || lower.contains("x.com")) return "https://x.com/";
        if (lower.contains("pinimg.com") || lower.contains("pinterest.")) return "https://www.pinterest.com/";
        if (lower.contains("vimeo.com") || lower.contains("vimeocdn.com")) return "https://vimeo.com/";
        if (lower.contains("redd.it") || lower.contains("reddit.com")) return "https://www.reddit.com/";
        return null;
    }

    private static HttpURLConnection openConnectionFollowingRedirects(String urlStr, String ua, int timeoutMs, String method) throws Exception {
        return openConnectionFollowingRedirects(urlStr, ua, timeoutMs, method, true, null);
    }

    private static HttpURLConnection openConnectionFollowingRedirects(String urlStr, String ua, int timeoutMs, String method, boolean sendReferer) throws Exception {
        return openConnectionFollowingRedirects(urlStr, ua, timeoutMs, method, sendReferer, null);
    }

    private static HttpURLConnection openConnectionFollowingRedirects(String urlStr, String ua, int timeoutMs, String method, boolean sendReferer, String rangeHeader) throws Exception {
        String current = urlStr;
        String referer = sendReferer ? inferCdnReferer(urlStr) : null;
        for (int i = 0; i < 8; i++) {
            URL u = new URL(current);
            HttpURLConnection conn = (HttpURLConnection) u.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod(method);
            conn.setConnectTimeout(Math.min(timeoutMs, 15000));
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("User-Agent", ua);
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            if (rangeHeader != null && !rangeHeader.isEmpty()) {
                conn.setRequestProperty("Range", rangeHeader);
            }
            if (referer != null) {
                conn.setRequestProperty("Referer", referer);
            }
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) return conn;
                current = new URL(u, loc).toString();
                continue;
            }
            return conn;
        }
        throw new Exception("TOO_MANY_REDIRECTS");
    }

    private static String readStreamAsString(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int len;
        while ((len = in.read(buf)) != -1) {
            bos.write(buf, 0, len);
            if (bos.size() > 12 * 1024 * 1024) break;
        }
        return bos.toString(StandardCharsets.UTF_8.name());
    }

    private static void copyFile(File src, File dst) throws Exception {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[16384];
            int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            out.flush();
        }
    }

    private static void deleteDir(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File c : children) deleteDir(c);
        }
        dir.delete();
    }

    private static String extractCleanUrl(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        String extracted = t;
        Matcher m = Pattern.compile("(https?://[^\\s<>\"'{}|\\\\^`]+)", Pattern.CASE_INSENSITIVE).matcher(t);
        if (m.find()) {
            extracted = m.group(1);
        } else if (!t.startsWith("http://") && !t.startsWith("https://") && !t.isEmpty()) {
            extracted = "https://" + t;
        }
        try {
            URL u = new URL(extracted);
            String host = u.getHost().toLowerCase(Locale.US);
            if ("l.facebook.com".equals(host) || "lm.facebook.com".equals(host)
                || "l.threads.net".equals(host) || "l.threads.com".equals(host)) {
                String q = u.getQuery();
                if (q != null) {
                    for (String p : q.split("&")) {
                        if (p.startsWith("u=")) {
                            return URLDecoder.decode(p.substring(2), "UTF-8");
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return extracted;
    }

    private static String extractYouTubeId(String rawUrl) {
        try {
            URL u = new URL(rawUrl);
            String host = u.getHost().toLowerCase(Locale.US).replaceFirst("^www\\.", "");
            if ("youtu.be".equals(host)) {
                String p = u.getPath().replaceAll("^/+", "");
                int slash = p.indexOf('/');
                String id = slash >= 0 ? p.substring(0, slash) : p;
                return id.length() >= 6 ? id : null;
            }
            if (host.endsWith("youtube.com") || "youtube-nocookie.com".equals(host)) {
                String q = u.getQuery();
                if (q != null) {
                    for (String param : q.split("&")) {
                        if (param.startsWith("v=")) {
                            String v = param.substring(2);
                            if (!v.isEmpty()) return v;
                        }
                    }
                }
                String[] parts = u.getPath().replaceAll("^/+", "").split("/");
                if (parts.length >= 2 && ("shorts".equals(parts[0]) || "embed".equals(parts[0]) || "live".equals(parts[0]) || "v".equals(parts[0]))) {
                    return parts[1];
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String firstMatch(String input, String... patterns) {
        for (String pat : patterns) {
            Matcher m = Pattern.compile(pat, Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.find()) {
                return m.group(1);
            }
        }
        return null;
    }

    private static String unescapeHtmlAndJson(String s) {
        if (s == null) return "";
        Matcher um = Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (um.find()) {
            int code = Integer.parseInt(um.group(1), 16);
            um.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) code)));
        }
        um.appendTail(sb);
        String step1 = sb.toString()
                .replace("\\/", "/")
                .replace("\\\"", "\"")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&#x3A;", ":")
                .replace("&#x2F;", "/");
        Matcher hm = Pattern.compile("&#x([0-9a-fA-F]+);").matcher(step1);
        StringBuffer sbHex = new StringBuffer();
        while (hm.find()) {
            try {
                int cp = Integer.parseInt(hm.group(1), 16);
                hm.appendReplacement(sbHex, Matcher.quoteReplacement(new String(Character.toChars(cp))));
            } catch (Exception ex) {
                hm.appendReplacement(sbHex, Matcher.quoteReplacement(hm.group(0)));
            }
        }
        hm.appendTail(sbHex);
        Matcher dm = Pattern.compile("&#(\\d+);").matcher(sbHex.toString());
        StringBuffer sbDec = new StringBuffer();
        while (dm.find()) {
            try {
                int cp = Integer.parseInt(dm.group(1), 10);
                dm.appendReplacement(sbDec, Matcher.quoteReplacement(new String(Character.toChars(cp))));
            } catch (Exception ex) {
                dm.appendReplacement(sbDec, Matcher.quoteReplacement(dm.group(0)));
            }
        }
        dm.appendTail(sbDec);
        return sbDec.toString().trim();
    }

    private static boolean isAudioUrl(String lower) {
        return lower.matches(".*\\.(mp3|m4a|aac|wav|ogg|opus)(\\?.*|$)");
    }

    private static String sanitizeFilename(String name) {
        String cleaned = name.replaceAll("[<>:\"/\\\\|?*\\x00-\\x1f]", " ")
                             .replaceAll("\\s+", " ")
                             .trim();
        if (cleaned.length() > 80) cleaned = cleaned.substring(0, 80).trim();
        return cleaned.isEmpty() ? "tanzeelati-media.mp4" : cleaned;
    }

    private static long parseLongSafe(String s) {
        try { return Long.parseLong(s); } catch (Exception e) { return 0L; }
    }

    private static String formatDuration(int sec) {
        if (sec <= 0) return "0:00";
        int h = sec / 3600;
        int m = (sec % 3600) / 60;
        int s = sec % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    private long probeContentLength(String urlStr, String ua) {
        if (urlStr == null || urlStr.trim().isEmpty()) return 0L;
        HttpURLConnection conn = null;
        try {
            conn = openConnectionFollowingRedirects(urlStr, ua != null && !ua.isEmpty() ? ua : MOBILE_CHROME_UA, 3200, "HEAD");
            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                long len = conn.getContentLengthLong();
                if (len > 0) return len;
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }

        HttpURLConnection rng = null;
        try {
            String current = urlStr;
            for (int i = 0; i < 4; i++) {
                URL u = new URL(current);
                rng = (HttpURLConnection) u.openConnection();
                rng.setInstanceFollowRedirects(false);
                rng.setRequestMethod("GET");
                rng.setConnectTimeout(3200);
                rng.setReadTimeout(3200);
                rng.setRequestProperty("User-Agent", ua != null && !ua.isEmpty() ? ua : MOBILE_CHROME_UA);
                rng.setRequestProperty("Range", "bytes=0-0");
                String cdnRef = inferCdnReferer(current);
                if (cdnRef != null) {
                    rng.setRequestProperty("Referer", cdnRef);
                }
                int code = rng.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = rng.getHeaderField("Location");
                    rng.disconnect();
                    rng = null;
                    if (loc == null || loc.isEmpty()) break;
                    current = new URL(u, loc).toString();
                    continue;
                }
                if (code == 206 || (code >= 200 && code < 300)) {
                    String cr = rng.getHeaderField("Content-Range");
                    if (cr != null) {
                        Matcher m = Pattern.compile("/(\\d+)$").matcher(cr.trim());
                        if (m.find()) {
                            long total = parseLongSafe(m.group(1));
                            if (total > 0) return total;
                        }
                    }
                    long cl = rng.getContentLengthLong();
                    if (cl > 1) return cl;
                }
                break;
            }
        } catch (Exception ignored) {
        } finally {
            if (rng != null) rng.disconnect();
        }
        return 0L;
    }

    private static String formatBytes(long bytes) {
        return formatBytes(bytes, false);
    }

    private static String formatBytes(long bytes, boolean exact) {
        if (bytes <= 0) return "—";
        String prefix = exact ? "" : "~";
        double mb = bytes / (1024.0 * 1024.0);
        if (mb >= 1.0) {
            return String.format(Locale.US, mb >= 100.0 ? "%s%.0f MB" : "%s%.1f MB", prefix, mb);
        }
        return String.format(Locale.US, "%s%d KB", prefix, Math.max(1, Math.round(bytes / 1024.0)));
    }

    private static String formatUpdateBytes(long bytes) {
        if (bytes <= 0) return "—";
        double mb = bytes / (1024.0 * 1024.0);
        if (mb >= 1.0) {
            return String.format(Locale.US, "%.2f MB", mb);
        }
        return String.format(Locale.US, "%d KB", Math.max(1, Math.round(bytes / 1024.0)));
    }

    // ==================== WhatsApp Statuses Reader & Saver (SAF + Legacy) ====================

    private static final String[] LEGACY_WA_PATHS = new String[] {
        "Android/media/com.whatsapp/WhatsApp/Media/.Statuses",
        "WhatsApp/Media/.Statuses",
        "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses",
        "WhatsApp Business/Media/.Statuses",
        "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/Statuses",
        "Android/media/com.gbwhatsapp/GBWhatsApp/Media/.Statuses",
        "GBWhatsApp/Media/.Statuses"
    };

    private List<String> getSavedWaTreeUris() {
        List<String> out = new ArrayList<>();
        try {
            SharedPreferences sp = getContext().getSharedPreferences(WA_PREFS_NAME, Context.MODE_PRIVATE);
            String raw = sp.getString(WA_TREE_URIS_KEY, "[]");
            JSONArray arr = new JSONArray(raw);
            List<UriPermission> persisted = getContext().getContentResolver().getPersistedUriPermissions();
            Set<String> validPerms = new HashSet<>();
            for (UriPermission p : persisted) {
                if (p.isReadPermission()) validPerms.add(p.getUri().toString());
            }
            for (int i = 0; i < arr.length(); i++) {
                String u = arr.optString(i, "");
                if (!u.isEmpty() && validPerms.contains(u) && !out.contains(u)) {
                    out.add(u);
                }
            }
        } catch (Exception ignored) {}
        synchronized (sessionWaTreeUris) {
            for (String su : sessionWaTreeUris) {
                if (!out.contains(su)) out.add(su);
            }
        }
        return out;
    }

    private void addSavedWaTreeUri(Uri treeUri) {
        String s = treeUri.toString();
        synchronized (sessionWaTreeUris) {
            if (!sessionWaTreeUris.contains(s)) sessionWaTreeUris.add(0, s);
        }
        try {
            List<String> existing = getSavedWaTreeUris();
            if (!existing.contains(s)) existing.add(0, s);
            JSONArray arr = new JSONArray();
            for (String u : existing) arr.put(u);
            getContext().getSharedPreferences(WA_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(WA_TREE_URIS_KEY, arr.toString())
                .apply();
        } catch (Exception ignored) {}
    }

    private List<File> getReadableLegacyStatusDirs() {
        List<File> dirs = new ArrayList<>();
        File extRoot = Environment.getExternalStorageDirectory();
        if (extRoot == null) return dirs;
        for (String rel : LEGACY_WA_PATHS) {
            File f = new File(extRoot, rel);
            if (f.exists() && f.isDirectory() && f.canRead()) {
                File[] test = f.listFiles();
                if (test != null) {
                    dirs.add(f);
                }
            }
        }
        return dirs;
    }

    @PluginMethod
    public void checkWhatsAppAccess(PluginCall call) {
        List<String> trees = getSavedWaTreeUris();
        if (!trees.isEmpty()) {
            JSObject res = new JSObject();
            res.put("hasAccess", true);
            res.put("mode", "saf");
            call.resolve(res);
            return;
        }
        List<File> legacyDirs = getReadableLegacyStatusDirs();
        if (!legacyDirs.isEmpty()) {
            JSObject res = new JSObject();
            res.put("hasAccess", true);
            res.put("mode", "legacy");
            call.resolve(res);
            return;
        }
        JSObject res = new JSObject();
        res.put("hasAccess", false);
        res.put("mode", "none");
        call.resolve(res);
    }

    @PluginMethod
    public void clearWhatsAppAccess(PluginCall call) {
        synchronized (sessionWaTreeUris) {
            sessionWaTreeUris.clear();
        }
        try {
            getContext().getSharedPreferences(WA_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(WA_TREE_URIS_KEY)
                .apply();
        } catch (Exception ignored) {}
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    @PluginMethod
    public void requestWhatsAppFolderAccess(PluginCall call) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            if (getPermissionState("storage") == PermissionState.GRANTED || !getReadableLegacyStatusDirs().isEmpty()) {
                executor.execute(() -> resolveWhatsAppListInternal(call, true));
                return;
            }
            requestPermissionForAlias("storage", call, "handleStoragePermission");
            return;
        }
        launchSafPicker(call);
    }

    @PermissionCallback
    private void handleStoragePermission(PluginCall call) {
        if (getPermissionState("storage") == PermissionState.GRANTED || !getReadableLegacyStatusDirs().isEmpty()) {
            executor.execute(() -> resolveWhatsAppListInternal(call, true));
        } else {
            launchSafPicker(call);
        }
    }

    private void launchSafPicker(PluginCall call) {
        String appType = call.getString("appType", "whatsapp");
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION |
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION |
            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            String[] candidates = "business".equals(appType)
                ? new String[] {
                    "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses",
                    "Android/media/com.whatsapp.w4b/WhatsApp Business/Media",
                    "Android/media/com.whatsapp.w4b/WhatsApp Business",
                    "Android/media/com.whatsapp.w4b",
                    "WhatsApp Business/Media/.Statuses",
                    "WhatsApp Business/Media",
                    "Android/media"
                }
                : new String[] {
                    "Android/media/com.whatsapp/WhatsApp/Media/.Statuses",
                    "Android/media/com.whatsapp/WhatsApp/Media",
                    "Android/media/com.whatsapp/WhatsApp",
                    "Android/media/com.whatsapp",
                    "WhatsApp/Media/.Statuses",
                    "WhatsApp/Media",
                    "Android/media"
                };
            String chosenRel = candidates[0];
            try {
                File ext = Environment.getExternalStorageDirectory();
                if (ext != null) {
                    for (String rel : candidates) {
                        File probe = new File(ext, rel);
                        if (probe.exists() && probe.isDirectory()) {
                            chosenRel = rel;
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {}
            String docPath = "primary:" + chosenRel;
            Uri initialUri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", docPath);
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri);
        }
        startActivityForResult(call, intent, "handleWhatsAppTreeResult");
    }

    @ActivityCallback
    private void handleWhatsAppTreeResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            JSObject out = new JSObject();
            out.put("granted", false);
            out.put("hasAccess", !getSavedWaTreeUris().isEmpty() || !getReadableLegacyStatusDirs().isEmpty());
            out.put("items", new JSArray());
            call.resolve(out);
            return;
        }
        Uri treeUri = result.getData().getData();
        try {
            getContext().getContentResolver().takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            );
        } catch (Exception ignored) {
            // Keep session read permission even if OEM rejects persistable flag
        }
        addSavedWaTreeUri(treeUri);
        executor.execute(() -> resolveWhatsAppListInternal(call, true));
    }

    @PluginMethod
    public void listWhatsAppStatuses(PluginCall call) {
        executor.execute(() -> resolveWhatsAppListInternal(call, false));
    }

    private static class WaStatusItem {
        String id;
        String name;
        String uri;
        boolean isVideo;
        String mimeType;
        long sizeBytes;
        long modifiedMs;
        String thumbPath;
        String sourceApp;
    }

    private void resolveWhatsAppListInternal(PluginCall call, boolean fromGrant) {
        try {
            List<String> treeUris = getSavedWaTreeUris();
            List<File> legacyDirs = getReadableLegacyStatusDirs();
            boolean hasAccess = !treeUris.isEmpty() || !legacyDirs.isEmpty();

            if (!hasAccess) {
                JSObject out = new JSObject();
                if (fromGrant) out.put("granted", false);
                out.put("hasAccess", false);
                out.put("items", new JSArray());
                call.resolve(out);
                return;
            }

            Map<String, WaStatusItem> byId = new LinkedHashMap<>();
            File thumbDir = new File(getContext().getCacheDir(), "wa_thumbs");
            if (!thumbDir.exists()) thumbDir.mkdirs();

            for (String treeStr : treeUris) {
                Uri treeUri = Uri.parse(treeStr);
                String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
                String sourceApp = treeStr.toLowerCase(Locale.US).contains("w4b") || treeStr.toLowerCase(Locale.US).contains("business")
                    ? "WhatsApp Business" : "WhatsApp";
                scanSafFolder(treeUri, rootDocId, 0, sourceApp, byId);
            }

            for (File dir : legacyDirs) {
                String sourceApp = dir.getAbsolutePath().toLowerCase(Locale.US).contains("business")
                    ? "WhatsApp Business" : "WhatsApp";
                File[] files = dir.listFiles();
                if (files == null) continue;
                for (File f : files) {
                    if (!f.isFile() || f.length() <= 0) continue;
                    String fname = f.getName();
                    if (!isSupportedStatusName(fname)) continue;
                    boolean isVid = isVideoFileName(fname);
                    String id = sha1Short(f.getAbsolutePath() + "_" + f.length());
                    WaStatusItem item = new WaStatusItem();
                    item.id = id;
                    item.name = fname;
                    item.uri = Uri.fromFile(f).toString();
                    item.isVideo = isVid;
                    item.mimeType = inferStatusMime(fname, isVid);
                    item.sizeBytes = f.length();
                    item.modifiedMs = f.lastModified();
                    item.sourceApp = sourceApp;
                    byId.putIfAbsent(fname + "_" + item.sizeBytes, item);
                }
            }

            List<WaStatusItem> sorted = new ArrayList<>(byId.values());
            Collections.sort(sorted, (a, b) -> Long.compare(b.modifiedMs, a.modifiedMs));

            // Generate thumbnails in parallel so large .Statuses folders load quickly
            int thumbLimit = Math.min(sorted.size(), 90);
            ExecutorService thumbPool = Executors.newFixedThreadPool(4);
            try {
                List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
                for (int i = 0; i < thumbLimit; i++) {
                    final WaStatusItem item = sorted.get(i);
                    futures.add(thumbPool.submit(() -> {
                        item.thumbPath = ensureThumbnailFile(item.uri, item.id, item.isVideo, thumbDir);
                    }));
                }
                for (java.util.concurrent.Future<?> f : futures) {
                    try { f.get(); } catch (Exception ignored) {}
                }
            } finally {
                thumbPool.shutdownNow();
            }

            JSArray arr = new JSArray();
            for (WaStatusItem it : sorted) {
                JSObject obj = new JSObject();
                obj.put("id", it.id);
                obj.put("name", it.name);
                obj.put("uri", it.uri);
                obj.put("isVideo", it.isVideo);
                obj.put("mimeType", it.mimeType);
                obj.put("sizeBytes", it.sizeBytes);
                obj.put("sizeText", formatBytes(it.sizeBytes, true));
                obj.put("modifiedMs", it.modifiedMs);
                obj.put("thumbPath", it.thumbPath != null ? it.thumbPath : "");
                obj.put("sourceApp", it.sourceApp);
                arr.put(obj);
            }

            JSObject res = new JSObject();
            if (fromGrant) res.put("granted", true);
            res.put("hasAccess", true);
            res.put("items", arr);
            call.resolve(res);
        } catch (Exception e) {
            call.reject(e.getMessage() != null ? e.getMessage() : "WA_SCAN_FAILED");
        }
    }

    private static boolean shouldDescendWaFolder(String lowerDirName) {
        return lowerDirName.equals(".statuses")
            || lowerDirName.equals("statuses")
            || lowerDirName.equals("media")
            || lowerDirName.equals("whatsapp")
            || lowerDirName.equals("whatsapp business")
            || lowerDirName.equals("gbwhatsapp")
            || lowerDirName.equals("com.whatsapp")
            || lowerDirName.equals("com.whatsapp.w4b")
            || lowerDirName.equals("com.gbwhatsapp")
            || lowerDirName.equals("android");
    }

    private void scanSafFolder(
        Uri treeUri,
        String parentDocId,
        int depth,
        String sourceApp,
        Map<String, WaStatusItem> byId
    ) {
        if (depth > 6) return;
        ContentResolver resolver = getContext().getContentResolver();
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        String[] projection = new String[] {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        };
        try (Cursor c = resolver.query(childrenUri, projection, null, null, null)) {
            if (c == null) return;
            while (c.moveToNext()) {
                String docId = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                long mod = c.isNull(3) ? System.currentTimeMillis() : c.getLong(3);
                long size = c.isNull(4) ? 0L : c.getLong(4);
                if (name == null) continue;

                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    String lowDir = name.toLowerCase(Locale.US);
                    if (shouldDescendWaFolder(lowDir)) {
                        String childSourceApp = (lowDir.contains("w4b") || lowDir.contains("business"))
                            ? "WhatsApp Business" : sourceApp;
                        scanSafFolder(treeUri, docId, depth + 1, childSourceApp, byId);
                    }
                    continue;
                }

                if (size <= 0 || !isSupportedStatusName(name)) continue;
                boolean isVid = isVideoFileName(name) || (mime != null && mime.startsWith("video/"));
                Uri fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId);
                String id = sha1Short(docId + "_" + size);
                WaStatusItem item = new WaStatusItem();
                item.id = id;
                item.name = name;
                item.uri = fileUri.toString();
                item.isVideo = isVid;
                item.mimeType = (mime != null && !mime.isEmpty()) ? mime : inferStatusMime(name, isVid);
                item.sizeBytes = size;
                item.modifiedMs = mod;
                item.sourceApp = sourceApp;
                byId.putIfAbsent(name + "_" + size, item);
            }
        } catch (Exception ignored) {}
    }

    private String ensureThumbnailFile(String uriStr, String id, boolean isVideo, File thumbDir) {
        File outFile = new File(thumbDir, id + ".jpg");
        if (outFile.exists() && outFile.length() > 0) {
            return Uri.fromFile(outFile).toString();
        }
        Uri uri = Uri.parse(uriStr);
        Bitmap bmp = null;
        try {
            if (isVideo) {
                MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                ParcelFileDescriptor pfd = null;
                try {
                    try {
                        pfd = getContext().getContentResolver().openFileDescriptor(uri, "r");
                        if (pfd != null) {
                            mmr.setDataSource(pfd.getFileDescriptor());
                        } else {
                            mmr.setDataSource(getContext(), uri);
                        }
                    } catch (Exception pfdEx) {
                        mmr.setDataSource(getContext(), uri);
                    }
                    bmp = mmr.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (bmp == null) bmp = mmr.getFrameAtTime();
                } finally {
                    try { mmr.release(); } catch (Exception ignored) {}
                    try { if (pfd != null) pfd.close(); } catch (Exception ignored) {}
                }
            } else {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream in = openStatusInputStream(uriStr)) {
                    if (in != null) BitmapFactory.decodeStream(in, null, bounds);
                }
                int sample = 1;
                int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
                while (maxDim / sample > 420) sample *= 2;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                try (InputStream in = openStatusInputStream(uriStr)) {
                    if (in != null) bmp = BitmapFactory.decodeStream(in, null, opts);
                }
            }
            if (bmp != null) {
                int w = bmp.getWidth();
                int h = bmp.getHeight();
                if (Math.max(w, h) > 400) {
                    float scale = 400f / Math.max(w, h);
                    Bitmap scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), true);
                    if (scaled != bmp) bmp.recycle();
                    bmp = scaled;
                }
                try (OutputStream out = new FileOutputStream(outFile)) {
                    bmp.compress(Bitmap.CompressFormat.JPEG, 78, out);
                    out.flush();
                }
                bmp.recycle();
                return Uri.fromFile(outFile).toString();
            }
        } catch (Exception ignored) {
            if (bmp != null && !bmp.isRecycled()) bmp.recycle();
        }
        return null;
    }

    private InputStream openStatusInputStream(String uriStr) throws Exception {
        Uri uri = Uri.parse(uriStr);
        try {
            InputStream in = getContext().getContentResolver().openInputStream(uri);
            if (in != null) return in;
        } catch (Exception ignored) {}
        if (uriStr.startsWith("file://") && uri.getPath() != null) {
            File f = new File(uri.getPath());
            if (f.exists() && f.isFile()) {
                return new FileInputStream(f);
            }
        }
        throw new Exception("OPEN_STREAM_FAILED");
    }

    @PluginMethod
    public void prepareWhatsAppPreview(PluginCall call) {
        String uriStr = call.getString("uri", "");
        String name = sanitizeFilename(call.getString("name", "status.mp4"));
        if (uriStr == null || uriStr.isEmpty()) {
            call.reject("EMPTY_URI");
            return;
        }
        executor.execute(() -> {
            try {
                if (uriStr.startsWith("file://")) {
                    JSObject res = new JSObject();
                    res.put("previewPath", uriStr);
                    call.resolve(res);
                    return;
                }
                File pvDir = new File(getContext().getCacheDir(), "wa_preview");
                if (!pvDir.exists()) pvDir.mkdirs();
                File dest = new File(pvDir, sha1Short(uriStr) + "_" + name);
                if (!dest.exists() || dest.length() == 0) {
                    try (InputStream in = openStatusInputStream(uriStr);
                         OutputStream out = new FileOutputStream(dest)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        out.flush();
                    }
                }
                JSObject res = new JSObject();
                res.put("previewPath", Uri.fromFile(dest).toString());
                call.resolve(res);
            } catch (Exception e) {
                call.reject(e.getMessage() != null ? e.getMessage() : "PREVIEW_FAILED");
            }
        });
    }

    @PluginMethod
    public void saveWhatsAppStatus(PluginCall call) {
        String uriStr = call.getString("uri", "");
        String rawName = call.getString("filename", "status_media.jpg");
        String mimeType = call.getString("mimeType", "image/jpeg");
        if (uriStr == null || uriStr.isEmpty()) {
            call.reject("EMPTY_URI");
            return;
        }
        String safeName = sanitizeFilename(rawName);
        executor.execute(() -> {
            File tmp = new File(getContext().getCacheDir(), "wa_save_" + System.currentTimeMillis() + "_" + safeName);
            try {
                try (InputStream in = openStatusInputStream(uriStr);
                     OutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.flush();
                }
                if (!tmp.exists() || tmp.length() == 0) {
                    throw new Exception("EMPTY_STATUS_FILE");
                }
                String savedPath = saveToDownloads(tmp, safeName, mimeType);
                long size = tmp.length();
                JSObject res = new JSObject();
                res.put("ok", true);
                res.put("filename", safeName);
                res.put("savedPath", savedPath);
                res.put("fileSize", size);
                call.resolve(res);
            } catch (Exception e) {
                call.reject(e.getMessage() != null ? e.getMessage() : "SAVE_STATUS_FAILED");
            } finally {
                if (tmp.exists()) tmp.delete();
            }
        });
    }

    private static boolean isSupportedStatusName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.US);
        if (lower.equals(".nomedia") || lower.startsWith(".")) return false;
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")
            || lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".3gp") || lower.endsWith(".webm");
    }

    private static boolean isVideoFileName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.US);
        return lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".3gp") || lower.endsWith(".webm");
    }

    private static String inferStatusMime(String name, boolean isVid) {
        String lower = name.toLowerCase(Locale.US);
        if (isVid) {
            if (lower.endsWith(".webm")) return "video/webm";
            if (lower.endsWith(".3gp")) return "video/3gpp";
            if (lower.endsWith(".mkv")) return "video/x-matroska";
            return "video/mp4";
        }
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        return "image/jpeg";
    }

    private static String sha1Short(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] dig = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8 && i < dig.length; i++) {
                sb.append(String.format(Locale.US, "%02x", dig[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
