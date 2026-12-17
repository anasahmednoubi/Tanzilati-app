package com.tanzeelati.app;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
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
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.MediaStore;

import androidx.activity.result.ActivityResult;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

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
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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

    private interface ProgressSink {
        void onProgress(String jobId, String phase, double progress, String speedMBs, Integer etaSec);
    }

    private static final ConcurrentHashMap<String, ProgressSink> JOB_SINKS = new ConcurrentHashMap<>();
    private static final ExecutorService BG_QUEUE_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final List<String> BG_QUEUE_IDS = Collections.synchronizedList(new ArrayList<>());
    private static final Object BG_JOBS_LOCK = new Object();
    private static final LinkedHashMap<String, JSONObject> BG_JOB_STATES = new LinkedHashMap<>();
    private static final ConcurrentHashMap<String, AtomicBoolean> BG_CANCEL_FLAGS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> BG_NOTIF_IDS = new ConcurrentHashMap<>();
    private static volatile long bgLastBroadcastMs = 0L;
    private static volatile String[] cachedInvidiousHosts = new String[0];
    private static volatile long cachedInvidiousAtMs = 0L;
    private static int nextBgNotifId = 4100;

    private static volatile TanzeelatiMediaPlugin activeInstance;
    private static volatile String pendingSharedUrl = null;
    private static volatile String pendingSharedSubject = null;
    private static volatile String pendingOpenTab = null;

    private static volatile PluginCall pendingGoogleAuthCall = null;
    private static volatile String pendingGoogleAuthState = null;
    private static final AtomicBoolean pendingGoogleCompleted = new AtomicBoolean(false);
    private static final AtomicReference<ServerSocket> pendingGoogleServer = new AtomicReference<>(null);

    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final ConcurrentHashMap<String, AtomicBoolean> cancelFlags = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicBoolean> pauseFlags = new ConcurrentHashMap<>();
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
        if (jobId == null || jobId.isEmpty()) return;
        AtomicBoolean flag = BG_CANCEL_FLAGS.get(jobId);
        if (flag != null) {
            flag.set(true);
        }
        Integer nId = BG_NOTIF_IDS.remove(jobId);
        if (nId != null && ctx != null) {
            try {
                NotificationManager nm = (NotificationManager) ctx.getApplicationContext().getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(nId);
            } catch (Throwable ignored) {}
        }
        synchronized (BG_JOBS_LOCK) {
            JSONObject st = BG_JOB_STATES.get(jobId);
            if (st != null && "queued".equals(st.optString("status"))) {
                BG_JOB_STATES.remove(jobId);
                BG_QUEUE_IDS.remove(jobId);
            } else if (st != null) {
                try {
                    st.put("cancelling", true);
                } catch (Exception ignored) {}
            }
        }
        emitBgQueueSnapshot(true);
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
    public void cancelBackgroundDownload(PluginCall call) {
        String jobId = call.getString("jobId", "");
        cancelBackgroundJobInternal(safeContext(), jobId);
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
        final Context appCtx = ctx.getApplicationContext();
        final String jobId = "bg_" + System.currentTimeMillis() + "_" + Integer.toHexString(Math.abs((sourceUrl + qualityKey).hashCode()));
        final int notifId = nextBgNotifId++;
        final String safeName = sanitizeFilename(filename);
        final String displayTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : safeName;
        final String cleanPlatform = (platform != null && !platform.trim().isEmpty()) ? platform.trim() : "Web";
        final String cleanSize = (sizeText != null && !"—".equals(sizeText.trim())) ? sizeText.trim() : "";

        BG_QUEUE_IDS.add(jobId);
        final int queuePos = BG_QUEUE_IDS.size();
        final String[] uiPrefs = getUiPrefs(appCtx);
        final boolean isAr = !"en".equals(uiPrefs[0]);

        final AtomicBoolean bgCancelled = new AtomicBoolean(false);
        BG_CANCEL_FLAGS.put(jobId, bgCancelled);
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
                st.put("status", "queued");
                st.put("progress", 0);
                st.put("createdAtMs", System.currentTimeMillis());
                BG_JOB_STATES.put(jobId, st);
            } catch (Exception ignored) {}
        }
        emitBgQueueSnapshot(true);

        ensureDlNotificationChannel(appCtx);
        Intent openIntent = new Intent(appCtx, MainActivity.class);
        openIntent.putExtra("tanzeelati_open_tab", "S");
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
            appCtx,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        NotificationCompat.Builder queuedNotif = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(displayTitle)
            .setContentText(queuePos > 1
                ? (isAr ? "في قائمة الانتظار (#" + queuePos + ")" : "Queued (#" + queuePos + ")")
                : (isAr ? "جاري بدء التنزيل…" : "Starting download…"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setProgress(100, 0, true);
        safeNotify(appCtx, notifId, queuedNotif);

        BG_QUEUE_EXECUTOR.execute(() -> {
            if (bgCancelled.get()) {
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

            synchronized (BG_JOBS_LOCK) {
                JSONObject st = BG_JOB_STATES.get(jobId);
                if (st != null) {
                    try {
                        st.put("status", isAudio ? "extracting" : "downloading");
                        st.put("progress", 1);
                    } catch (Exception ignored) {}
                }
            }
            emitBgQueueSnapshot(true);

            TanzeelatiMediaPlugin worker = new TanzeelatiMediaPlugin(appCtx);
            AtomicBoolean paused = new AtomicBoolean(false);
            JOB_SINKS.put(jobId, (jId, phase, pct, speedMBs, etaSec) -> {
                if ("complete".equals(phase) || "cancelled".equals(phase) || "error".equals(phase)) {
                    return;
                }
                boolean phaseChanged = false;
                synchronized (BG_JOBS_LOCK) {
                    JSONObject st = BG_JOB_STATES.get(jobId);
                    if (st != null) {
                        String nextStatus = "extracting".equals(phase) ? "extracting" : "downloading";
                        phaseChanged = !nextStatus.equals(st.optString("status"));
                        try {
                            st.put("status", nextStatus);
                            st.put("progress", Math.max(0.0, Math.min(100.0, pct)));
                            if (speedMBs != null && !speedMBs.isEmpty()) {
                                st.put("speedMBs", speedMBs);
                            } else {
                                st.remove("speedMBs");
                            }
                            if (etaSec != null && etaSec >= 0) {
                                st.put("etaSec", etaSec);
                            } else {
                                st.remove("etaSec");
                            }
                        } catch (Exception ignored) {}
                    }
                }
                emitBgQueueSnapshot(phaseChanged);

                String statusStr = "extracting".equals(phase)
                    ? (isAr ? "جاري التجهيز والاستخراج… " : "Processing… ") + Math.round(pct) + "%"
                    : (isAr ? "جاري التحميل… " : "Downloading… ") + Math.round(pct) + "%";
                if (speedMBs != null && !speedMBs.isEmpty()) {
                    statusStr += " · " + speedMBs + " MB/s";
                }
                NotificationCompat.Builder upd = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle(displayTitle)
                    .setContentText(statusStr)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(pi)
                    .setProgress(100, (int) Math.max(0, Math.min(100, Math.round(pct))), false);
                safeNotify(appCtx, notifId, upd);
            });

            try {
                JSObject result = worker.runDownloadCore(
                    appCtx,
                    jobId,
                    extractCleanUrl(sourceUrl),
                    videoUrl,
                    audioUrl,
                    userAgent,
                    qualityKey,
                    safeName,
                    mimeType,
                    "",
                    fallbackUrl,
                    false,
                    isAudio,
                    false,
                    bgCancelled,
                    paused
                );
                String finalName = result.optString("filename", safeName);
                long finalSize = result.optLong("fileSize", 0L);
                String formattedSize = finalSize > 0 ? formatBytes(finalSize, true) : (sizeText != null ? sizeText : "—");

                JSONObject histItem = new JSONObject();
                histItem.put("id", jobId);
                histItem.put("n", finalName);
                histItem.put("a", isAudio);
                histItem.put("sourceUrl", extractCleanUrl(sourceUrl));
                histItem.put("platform", cleanPlatform);
                histItem.put("sizeText", formattedSize);
                if (thumbnail != null && !thumbnail.isEmpty()) histItem.put("thumb", thumbnail);
                histItem.put("createdAtMs", System.currentTimeMillis());
                appendPendingNativeHistory(appCtx, histItem);

                NotificationCompat.Builder done = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(isAr ? "اكتمل الحفظ في التنزيلات" : "Saved to Downloads")
                    .setContentText(finalName + (formattedSize != null && !"—".equals(formattedSize) ? (" · " + formattedSize) : ""))
                    .setAutoCancel(true)
                    .setOngoing(false)
                    .setContentIntent(pi)
                    .setProgress(0, 0, false);
                safeNotify(appCtx, notifId, done);
            } catch (Exception e) {
                if ("CANCELLED".equals(e.getMessage()) || bgCancelled.get()) {
                    try {
                        NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                        if (nm != null) nm.cancel(notifId);
                    } catch (Throwable ignored) {}
                } else {
                    NotificationCompat.Builder err = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_notify_error)
                        .setContentTitle(displayTitle)
                        .setContentText(isAr ? "تعذر إكمال التحميل" : "Download failed")
                        .setAutoCancel(true)
                        .setOngoing(false)
                        .setContentIntent(pi)
                        .setProgress(0, 0, false);
                    safeNotify(appCtx, notifId, err);
                }
            } finally {
                JOB_SINKS.remove(jobId);
                synchronized (BG_JOBS_LOCK) {
                    BG_JOB_STATES.remove(jobId);
                    BG_QUEUE_IDS.remove(jobId);
                }
                BG_CANCEL_FLAGS.remove(jobId);
                BG_NOTIF_IDS.remove(jobId);
                emitBgQueueSnapshot(true);
            }
        });
        return queuePos;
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
            AtomicBoolean flag = pauseFlags.get(jobId);
            if (flag != null) {
                flag.set(true);
            }
        }
        JSObject res = new JSObject();
        res.put("ok", true);
        call.resolve(res);
    }

    @PluginMethod
    public void cancelDownload(PluginCall call) {
        String jobId = call.getString("jobId", "");
        if (jobId != null && !jobId.isEmpty()) {
            if (BG_CANCEL_FLAGS.containsKey(jobId) || jobId.startsWith("bg_")) {
                cancelBackgroundJobInternal(safeContext(), jobId);
            }
            AtomicBoolean flag = cancelFlags.get(jobId);
            if (flag != null) {
                flag.set(true);
            } else {
                // If job was paused (not actively running), clean up its cached partial directory immediately
                File workDir = new File(safeContext().getCacheDir(), "tanzeelati_" + jobId);
                deleteDir(workDir);
            }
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
        String mimeType = call.getString("mimeType", "video/mp4");
        String transcodeUrl = call.getString("transcodeUrl", "");
        String fallbackUrl = call.getString("fallbackUrl", "");
        boolean alreadyTranscoded = Boolean.TRUE.equals(call.getBoolean("alreadyTranscoded", false));
        boolean isAudio = Boolean.TRUE.equals(call.getBoolean("isAudio", false));
        boolean resume = Boolean.TRUE.equals(call.getBoolean("resume", false));

        AtomicBoolean cancelled = new AtomicBoolean(false);
        AtomicBoolean paused = new AtomicBoolean(false);
        cancelFlags.put(jobId, cancelled);
        pauseFlags.put(jobId, paused);

        final Context appCtx = safeContext().getApplicationContext();
        final int notifId = nextBgNotifId++;
        final String[] uiPrefs = getUiPrefs(appCtx);
        final boolean isAr = !"en".equals(uiPrefs[0]);
        ensureDlNotificationChannel(appCtx);
        Intent openIntent = new Intent(appCtx, MainActivity.class);
        openIntent.putExtra("tanzeelati_open_tab", "S");
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        final PendingIntent pi = PendingIntent.getActivity(
            appCtx,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)
        );
        final long[] lastNotifAt = new long[] { 0L };

        NotificationCompat.Builder startNotif = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(displayTitle)
            .setContentText(isAr ? "جاري بدء التحميل…" : "Starting download…")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setProgress(100, 2, true);
        safeNotify(appCtx, notifId, startNotif);

        JOB_SINKS.put(jobId, (jId, phase, pct, speedMBs, etaSec) -> {
            if ("complete".equals(phase) || "cancelled".equals(phase) || "paused".equals(phase) || "error".equals(phase)) {
                return;
            }
            long now = System.currentTimeMillis();
            if ((now - lastNotifAt[0]) < 350L) return;
            lastNotifAt[0] = now;
            String statusStr = "extracting".equals(phase)
                ? (isAr ? "جاري التجهيز والاستخراج… " : "Processing… ") + Math.round(pct) + "%"
                : (isAr ? "جاري التحميل… " : "Downloading… ") + Math.round(pct) + "%";
            if (speedMBs != null && !speedMBs.isEmpty()) {
                statusStr += " · " + speedMBs + " MB/s";
            }
            NotificationCompat.Builder upd = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(displayTitle)
                .setContentText(statusStr)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .setProgress(100, (int) Math.max(0, Math.min(100, Math.round(pct))), false);
            safeNotify(appCtx, notifId, upd);
        });

        executor.execute(() -> {
            try {
                JSObject result = runDownloadCore(
                    appCtx,
                    jobId,
                    sourcePageUrl,
                    videoUrl,
                    audioUrl,
                    userAgent,
                    qualityKey,
                    filename,
                    mimeType,
                    transcodeUrl,
                    fallbackUrl,
                    alreadyTranscoded,
                    isAudio,
                    resume,
                    cancelled,
                    paused
                );
                String finalName = result.optString("filename", filename);
                long finalSize = result.optLong("fileSize", 0L);
                String formattedSize = finalSize > 0 ? formatBytes(finalSize, true) : "";
                NotificationCompat.Builder done = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(isAr ? "اكتمل الحفظ في التنزيلات" : "Saved to Downloads")
                    .setContentText(finalName + (!formattedSize.isEmpty() ? (" · " + formattedSize) : ""))
                    .setAutoCancel(true)
                    .setOngoing(false)
                    .setContentIntent(pi)
                    .setProgress(0, 0, false);
                safeNotify(appCtx, notifId, done);
                call.resolve(result);
            } catch (Exception e) {
                try {
                    NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null) nm.cancel(notifId);
                } catch (Throwable ignored) {}
                if ("CANCELLED".equals(e.getMessage()) || cancelled.get()) {
                    emitProgress(jobId, "cancelled", 0, null, null);
                    call.reject("CANCELLED");
                } else if ("PAUSED".equals(e.getMessage()) || paused.get()) {
                    emitProgress(jobId, "paused", -1, null, null);
                    call.reject("PAUSED");
                } else {
                    NotificationCompat.Builder err = new NotificationCompat.Builder(appCtx, DL_CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_notify_error)
                        .setContentTitle(displayTitle)
                        .setContentText(isAr ? "تعذر إكمال التحميل" : "Download failed")
                        .setAutoCancel(true)
                        .setOngoing(false)
                        .setContentIntent(pi)
                        .setProgress(0, 0, false);
                    safeNotify(appCtx, notifId, err);
                    emitProgress(jobId, "error", 0, null, null);
                    call.reject(e.getMessage() != null ? e.getMessage() : "DOWNLOAD_FAILED");
                }
            } finally {
                JOB_SINKS.remove(jobId);
                cancelFlags.remove(jobId);
                pauseFlags.remove(jobId);
            }
        });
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
        boolean resume,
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
                    if (!resume) emitProgress(jobId, "downloading", 4, null, null);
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

                if (isAudio) {
                    String stream = !resolvedAudioUrl.isEmpty() ? resolvedAudioUrl : resolvedVideoUrl;
                    String targetQ = ("mp3-320".equals(qualityKey) || "mp3-192".equals(qualityKey) || "opus".equals(qualityKey) || "m4a".equals(qualityKey))
                        ? qualityKey
                        : (finalFilename.toLowerCase(Locale.US).endsWith(".opus") ? "opus" : finalFilename.toLowerCase(Locale.US).endsWith(".m4a") ? "m4a" : "mp3-192");

                    if (alreadyTranscoded && !stream.isEmpty()) {
                        File doneMark = new File(finalTempFile.getAbsolutePath() + ".done");
                        if (!resume || !doneMark.exists() || !finalTempFile.exists() || finalTempFile.length() == 0) {
                            downloadFile(stream, resolvedUA, finalTempFile, jobId, "downloading", 5, 96, cancelled, paused);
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
                        if (!resolvedFallbackUrl.isEmpty() && !resolvedFallbackUrl.equals(stream)) {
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

                            if (!mp3Ready && typedRawFile != null && transcodeUrl != null && !transcodeUrl.trim().isEmpty()) {
                                emitProgress(jobId, "extracting", 80, null, 3);
                                mp3Ready = transcodeAudioViaServer(typedRawFile, finalTempFile, transcodeUrl.trim(), targetQ, cancelled);
                                if (mp3Ready && isFakeTextOrHtml(finalTempFile)) {
                                    finalTempFile.delete();
                                    mp3Ready = false;
                                }
                            }

                            if (!mp3Ready && typedRawFile != null) {
                                emitProgress(jobId, "extracting", 82, null, 4);
                                File encodeInput = typedRawFile;
                                File adtsNormM4a = null;
                                if (isAdtsAacHeader(typedRawFile)) {
                                    adtsNormM4a = new File(workDir, "adts_norm_mp3.m4a");
                                    if (remuxAdtsAacToM4a(typedRawFile, adtsNormM4a)) {
                                        encodeInput = adtsNormM4a;
                                    }
                                }
                                mp3Ready = OnDeviceMp3Encoder.encodeToMp3(
                                    encodeInput,
                                    finalTempFile,
                                    targetKbps,
                                    cancelled,
                                    ratio -> emitProgress(jobId, "extracting", 82.0 + ratio * 15.0, null, null),
                                    mp3Diag
                                );
                                if (!mp3Ready && encodeInput == typedRawFile && !isMp3Header(typedRawFile)) {
                                    File m4aNorm = new File(workDir, "norm_for_mp3.m4a");
                                    if (demuxAudioToM4a(typedRawFile, m4aNorm) || transcodeAudioOnDeviceToM4a(typedRawFile, m4aNorm, cancelled)) {
                                        if (finalTempFile.exists()) finalTempFile.delete();
                                        mp3Ready = OnDeviceMp3Encoder.encodeToMp3(
                                            m4aNorm,
                                            finalTempFile,
                                            targetKbps,
                                            cancelled,
                                            ratio -> emitProgress(jobId, "extracting", 84.0 + ratio * 13.0, null, null),
                                            mp3Diag
                                        );
                                    }
                                    if (m4aNorm.exists()) m4aNorm.delete();
                                }
                                if (adtsNormM4a != null && adtsNormM4a.exists()) adtsNormM4a.delete();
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
                                downloadFile(resolvedVideoUrl, resolvedUA, vTmp, jobId, "downloading", 3, 72, cancelled, paused);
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
                                        downloadFile(resolvedFallbackUrl, resolvedUA, finalTempFile, jobId, "downloading", 50, 96, cancelled, paused);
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
                                                downloadFile(progFb, resolvedUA, finalTempFile, jobId, "downloading", 50, 96, cancelled, paused);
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
                                downloadFile(resolvedVideoUrl, resolvedUA, finalTempFile, jobId, "downloading", 3, 96, cancelled, paused);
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
                                }
                                if (freshV.isEmpty()) freshV = refreshed.optString("fallbackStreamUrl", "");
                                if (!freshV.isEmpty()) {
                                    if (!freshA.isEmpty() && !freshA.equals(freshV)) {
                                        File vTmp2 = new File(workDir, "video_track_r.mp4");
                                        File aTmp2 = new File(workDir, "audio_track_r.m4a");
                                        downloadFile(freshV, freshUa, vTmp2, jobId, "downloading", 3, 72, cancelled, paused);
                                        downloadFile(freshA, freshUa, aTmp2, jobId, "downloading", 72, 92, cancelled, paused);
                                        emitProgress(jobId, "extracting", 94, null, 2);
                                        if (!muxMp4AndM4a(vTmp2, aTmp2, finalTempFile)) {
                                            copyFile(vTmp2, finalTempFile);
                                        }
                                        vTmp2.delete();
                                        aTmp2.delete();
                                    } else {
                                        if (finalTempFile.exists()) finalTempFile.delete();
                                        downloadFile(freshV, freshUa, finalTempFile, jobId, "downloading", 3, 96, cancelled, paused);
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
                String savedPath = saveToDownloads(finalTempFile, finalFilename, finalMimeType);
                long finalSize = finalTempFile.length();

                emitProgress(jobId, "complete", 100, null, 0);

                JSObject result = new JSObject();
                result.put("ok", true);
                result.put("jobId", jobId);
                result.put("filename", finalFilename);
                result.put("savedPath", savedPath);
                result.put("fileSize", finalSize);
                return result;
        } finally {
            if (!paused.get()) {
                deleteDir(workDir);
            }
        }
    }

    private void emitProgress(String jobId, String phase, double progress, String speedMBs, Integer etaSec) {
        double rounded = Math.round(progress * 10.0) / 10.0;
        ProgressSink sink = JOB_SINKS.get(jobId);
        if (sink != null) {
            try {
                sink.onProgress(jobId, phase, rounded, speedMBs, etaSec);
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
            inst.notifyListeners("downloadProgress", data);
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
        if (lower.contains("://t.co/") || lower.contains("://instagr.am/") || lower.contains("://fb.me/")) {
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

        // 5. YouTube
        String ytId = extractYouTubeId(targetUrl);
        if (ytId != null) {
            JSObject yt = resolveYouTubeInnerTube(ytId, targetUrl);
            if (yt != null) return yt;
            JSObject piped = resolveYouTubePiped(ytId, targetUrl);
            if (piped != null) return piped;
            JSObject cobalt = resolveYouTubeCobalt(ytId, targetUrl);
            if (cobalt != null) return cobalt;
        }

        // 6. Direct media links (.mp4, .mp3, .m4a, .webm, etc.)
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
            if (ct != null && (ct.startsWith("video/") || ct.startsWith("audio/"))) {
                return buildDirectResult(headConn.getURL().toString(), "رابط مباشر", "Direct Media", ct.startsWith("audio/"));
            }
        } catch (Exception ignored) {
        } finally {
            if (headConn != null) headConn.disconnect();
        }

        return null;
    }

    private String fetchYouTubeVisitorData(String videoId) {
        HttpURLConnection conn = null;
        try {
            conn = openConnectionFollowingRedirects("https://www.youtube.com/embed/" + videoId, MOBILE_CHROME_UA, 4500, "GET", false);
            if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                String html = readStreamAsString(conn.getInputStream());
                String vd = firstMatch(html, "\"visitorData\"\\s*:\\s*\"([^\"]+)\"");
                if (vd != null && !vd.isEmpty()) return vd;
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return "";
    }

    private JSObject resolveYouTubeInnerTube(String videoId, String originalUrl) {
        String vrUa162 = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
        String visitorData = fetchYouTubeVisitorData(videoId);
        // Prioritize ANDROID_VR (returns PO-token-free adaptive M4A/WebM), then ANDROID, IOS (for HLS ADTS audio + fallback), embedded TV, and ANDROID_MUSIC
        String[][] clients = new String[][] {
            { "ANDROID_VR", "1.62.27", vrUa162, "32", "Android", "12L" },
            { "ANDROID_VR", "1.60.19", ANDROID_VR_UA, "32", "Android", "12L" },
            { "ANDROID", "20.10.38", ANDROID_YT_UA, "34", "Android", "14" },
            { "IOS", "20.10.4", IOS_YT_UA, "", "iOS", "18.3.2.22D82" },
            { "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", DESKTOP_CHROME_UA, "", "Linux", "x86_64" },
            { "ANDROID_MUSIC", "7.29.52", ANDROID_MUSIC_UA, "34", "Android", "14" }
        };

        JSObject softFallback = null;
        String fallbackHlsAudioUrl = "";
        String fallbackHlsTitle = "YouTube Video";
        String fallbackHlsAuthor = "YouTube";
        String fallbackHlsThumb = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        int fallbackHlsDur = 0;

        for (String[] clientCfg : clients) {
            HttpURLConnection conn = null;
            try {
                URL u = new URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false");
                conn = (HttpURLConnection) u.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(6500);
                conn.setReadTimeout(9500);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("User-Agent", clientCfg[2]);
                if (!visitorData.isEmpty()) {
                    conn.setRequestProperty("X-Goog-Visitor-Id", visitorData);
                }

                JSONObject clientObj = new JSONObject();
                clientObj.put("clientName", clientCfg[0]);
                clientObj.put("clientVersion", clientCfg[1]);
                if (!clientCfg[3].isEmpty()) {
                    clientObj.put("androidSdkVersion", Integer.parseInt(clientCfg[3]));
                } else if ("iOS".equals(clientCfg[4])) {
                    clientObj.put("deviceMake", "Apple");
                    clientObj.put("deviceModel", "iPhone16,2");
                } else if ("TVHTML5_SIMPLY_EMBEDDED_PLAYER".equals(clientCfg[0])) {
                    clientObj.put("clientScreen", "EMBED");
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
                if ("TVHTML5_SIMPLY_EMBEDDED_PLAYER".equals(clientCfg[0])) {
                    JSONObject tp = new JSONObject();
                    tp.put("embedUrl", "https://www.youtube.com/embed/" + videoId);
                    contextObj.put("thirdParty", tp);
                }

                JSONObject body = new JSONObject();
                body.put("videoId", videoId);
                body.put("contentCheckOk", true);
                body.put("racyCheckOk", true);
                body.put("context", contextObj);

                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }

                if (conn.getResponseCode() != 200) continue;
                String jsonStr = readStreamAsString(conn.getInputStream());
                JSONObject data = new JSONObject(jsonStr);

                JSONObject playability = data.optJSONObject("playabilityStatus");
                if (playability == null || !"OK".equals(playability.optString("status"))) continue;

                JSONObject details = data.optJSONObject("videoDetails");
                JSONObject streaming = data.optJSONObject("streamingData");
                if (streaming == null) continue;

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
                if (!hlsManifestUrl.isEmpty() && fallbackHlsAudioUrl.isEmpty()) {
                    fallbackHlsAudioUrl = hlsManifestUrl;
                    fallbackHlsTitle = title;
                    fallbackHlsAuthor = author;
                    fallbackHlsThumb = thumb;
                    fallbackHlsDur = durSec;
                }

                // Find best progressive MP4 (with audio built-in)
                String progUrl = "";
                long progSize = 0;
                int progHeight = 360;
                JSONArray progArr = streaming.optJSONArray("formats");
                if (progArr != null) {
                    for (int i = progArr.length() - 1; i >= 0; i--) {
                        JSONObject f = progArr.getJSONObject(i);
                        String uStr = f.optString("url", "");
                        String mime = f.optString("mimeType", "");
                        if (!uStr.isEmpty() && mime.contains("video/mp4")) {
                            progUrl = uStr;
                            int pw = f.optInt("width", 0);
                            int ph = f.optInt("height", 360);
                            progHeight = (pw > 0 && ph > 0) ? Math.min(pw, ph) : ph;
                            progSize = parseLongSafe(f.optString("contentLength", "0"));
                            break;
                        }
                    }
                }

                // Find best AAC M4A audio track (itag 140 / audio/mp4) and best WebM/Opus audio track separately
                String bestMp4AudioUrl = "";
                long bestMp4AudioSize = 0;
                int bestMp4AudioBitrate = -1;
                String fallbackWebmAudioUrl = "";
                long fallbackWebmAudioSize = 0;
                int fallbackWebmBitrate = -1;
                JSONArray adapArr = streaming.optJSONArray("adaptiveFormats");
                if (adapArr != null) {
                    for (int i = 0; i < adapArr.length(); i++) {
                        JSONObject f = adapArr.getJSONObject(i);
                        String uStr = f.optString("url", "");
                        String mime = f.optString("mimeType", "");
                        if (uStr.isEmpty()) continue;
                        int br = f.optInt("bitrate", 0);
                        if (mime.startsWith("audio/mp4")) {
                            if (br > bestMp4AudioBitrate) {
                                bestMp4AudioBitrate = br;
                                bestMp4AudioUrl = uStr;
                                bestMp4AudioSize = parseLongSafe(f.optString("contentLength", "0"));
                            }
                        } else if (mime.startsWith("audio/")) {
                            if (br > fallbackWebmBitrate) {
                                fallbackWebmBitrate = br;
                                fallbackWebmAudioUrl = uStr;
                                fallbackWebmAudioSize = parseLongSafe(f.optString("contentLength", "0"));
                            }
                        }
                    }
                }

                String rawMp4AudioBackup = bestMp4AudioUrl;
                String rawWebmAudioBackup = fallbackWebmAudioUrl;
                String rawProgBackup = progUrl;

                // Validate audio stream reachability PAST 1 MiB so 403-throttled tokens are rejected first
                if (!bestMp4AudioUrl.isEmpty() && !isYouTubeStreamHealthyPast1Mb(bestMp4AudioUrl, usedUA, bestMp4AudioSize, durSec)) {
                    bestMp4AudioUrl = "";
                    bestMp4AudioSize = 0L;
                }
                if (!fallbackWebmAudioUrl.isEmpty() && !isYouTubeStreamHealthyPast1Mb(fallbackWebmAudioUrl, usedUA, fallbackWebmAudioSize, durSec)) {
                    fallbackWebmAudioUrl = "";
                    fallbackWebmAudioSize = 0L;
                }
                if (bestMp4AudioUrl.isEmpty() && fallbackWebmAudioUrl.isEmpty() && !progUrl.isEmpty()) {
                    if (!isYouTubeStreamHealthyPast1Mb(progUrl, usedUA, progSize, durSec)) {
                        // Remember soft fallback if 0-1k is reachable (e.g., slow mobile link timed out on 1 MiB probe)
                        if (softFallback == null && isStreamProbeReachable(rawProgBackup, usedUA)) {
                            JSArray sfVOpts = new JSArray();
                            JSObject sfBest = new JSObject();
                            sfBest.put("key", "best");
                            sfBest.put("labelAr", "أفضل جودة متاحة (" + progHeight + "p)");
                            sfBest.put("labelEn", "Best Available (" + progHeight + "p)");
                            sfBest.put("descAr", "MP4 · مباشر");
                            sfBest.put("descEn", "MP4 · Direct");
                            sfBest.put("sizeText", progSize > 0 ? formatBytes(progSize, true) : "—");
                            if (progSize > 0) sfBest.put("sizeBytes", progSize);
                            sfBest.put("height", progHeight);
                            sfBest.put("directUrl", rawProgBackup);
                            sfBest.put("userAgent", usedUA);
                            sfVOpts.put(sfBest);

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
                            sf.put("videoOptions", sfVOpts);
                            sf.put("audioOptions", buildAudioOptions(durSec, !rawMp4AudioBackup.isEmpty() ? rawMp4AudioBackup : (!fallbackHlsAudioUrl.isEmpty() ? fallbackHlsAudioUrl : rawProgBackup), rawWebmAudioBackup, usedUA, 0L, 0L, rawProgBackup));
                            sf.put("fallbackStreamUrl", !rawProgBackup.isEmpty() ? rawProgBackup : fallbackHlsAudioUrl);
                            sf.put("fallbackAudioUrl", !fallbackHlsAudioUrl.isEmpty() ? fallbackHlsAudioUrl : (!hlsManifestUrl.isEmpty() ? hlsManifestUrl : rawProgBackup));
                            sf.put("previewUrl", rawProgBackup);
                            sf.put("embedUrl", "https://www.youtube-nocookie.com/embed/" + videoId + "?rel=0&playsinline=1");
                            softFallback = sf;
                        }
                        continue;
                    }
                }
                if (bestMp4AudioUrl.isEmpty() && fallbackWebmAudioUrl.isEmpty() && progUrl.isEmpty()) {
                    if (softFallback == null && (!rawMp4AudioBackup.isEmpty() || !rawWebmAudioBackup.isEmpty() || !hlsManifestUrl.isEmpty())) {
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
                        softFallback = sf;
                    }
                    continue;
                }

                String bestAudioUrl = !bestMp4AudioUrl.isEmpty() ? bestMp4AudioUrl : fallbackWebmAudioUrl;
                long bestAudioSize = !bestMp4AudioUrl.isEmpty() ? bestMp4AudioSize : fallbackWebmAudioSize;

                // Collect H.264/AVC MP4 adaptive options so MediaMuxer merges cleanly with M4A
                List<JSONObject> h264Adaptive = new ArrayList<>();
                if (adapArr != null) {
                    for (int i = 0; i < adapArr.length(); i++) {
                        JSONObject f = adapArr.getJSONObject(i);
                        String uStr = f.optString("url", "");
                        String mime = f.optString("mimeType", "");
                        if (!uStr.isEmpty() && mime.startsWith("video/mp4") && (mime.contains("avc1") || mime.contains("mp4v"))) {
                            h264Adaptive.add(f);
                        }
                    }
                }
                Collections.sort(h264Adaptive, (a, b) -> {
                    int aw = a.optInt("width", 0);
                    int ah = a.optInt("height", 0);
                    int bw = b.optInt("width", 0);
                    int bh = b.optInt("height", 0);
                    int ta = (aw > 0 && ah > 0) ? Math.min(aw, ah) : ah;
                    int tb = (bw > 0 && bh > 0) ? Math.min(bw, bh) : bh;
                    return Integer.compare(tb, ta);
                });

                JSArray videoOptions = new JSArray();
                Set<Integer> seenH = new HashSet<>();

                if (!bestMp4AudioUrl.isEmpty()) {
                    if (bestMp4AudioSize <= 0) {
                        bestMp4AudioSize = probeContentLength(bestMp4AudioUrl, usedUA);
                        bestAudioSize = bestMp4AudioSize;
                    }
                    for (JSONObject f : h264Adaptive) {
                        int w = f.optInt("width", 0);
                        int rawH = f.optInt("height", 0);
                        int h = (w > 0 && rawH > 0) ? Math.min(w, rawH) : rawH;
                        if (h < 144 || seenH.contains(h)) continue;
                        if (h != 2160 && h != 1440 && h != 1080 && h != 720 && h != 480 && h != 360 && h != 240 && h != 144) continue;
                        seenH.add(h);
                        long vBytes = parseLongSafe(f.optString("contentLength", "0"));
                        if (vBytes <= 0) {
                            vBytes = probeContentLength(f.optString("url"), usedUA);
                        }
                        long totalBytes = (vBytes > 0 && bestMp4AudioSize > 0) ? (vBytes + bestMp4AudioSize) : vBytes;
                        JSObject opt = new JSObject();
                        opt.put("key", String.valueOf(h));
                        opt.put("labelAr", h >= 1080 ? h + "p (Full HD)" : h == 720 ? "720p (HD)" : h + "p");
                        opt.put("labelEn", h >= 1080 ? h + "p (Full HD)" : h == 720 ? "720p (HD)" : h + "p");
                        opt.put("descAr", h >= 720 ? "MP4 · عالي الوضوح" : "MP4 · موفر للبيانات");
                        opt.put("descEn", h >= 720 ? "MP4 · High Definition" : "MP4 · Data Saver");
                        opt.put("sizeText", totalBytes > 0 ? formatBytes(totalBytes, true) : "—");
                        if (totalBytes > 0) opt.put("sizeBytes", totalBytes);
                        opt.put("height", h);
                        opt.put("directUrl", f.optString("url"));
                        opt.put("audioUrl", bestMp4AudioUrl);
                        opt.put("userAgent", usedUA);
                        videoOptions.put(opt);
                    }
                }

                if (!progUrl.isEmpty() && !seenH.contains(progHeight)) {
                    if (progSize <= 0) {
                        progSize = probeContentLength(progUrl, usedUA);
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
                    opt.put("userAgent", usedUA);
                    videoOptions.put(opt);
                }

                if (videoOptions.length() == 0 && bestAudioUrl.isEmpty()) continue;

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
                    bestOpt.put("userAgent", usedUA);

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
                return out;
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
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

    private boolean isYouTubeStreamHealthyPast1Mb(String urlStr, String ua, long declaredBytes, int durSec) {
        if (urlStr == null || urlStr.isEmpty()) return false;
        String[] probeUas = new String[] { ua, IOS_YT_UA, ANDROID_YT_UA, DESKTOP_CHROME_UA };
        String workingUa = ua;
        boolean headOk = false;
        long total = declaredBytes;

        for (String tryUa : probeUas) {
            if (tryUa == null || tryUa.isEmpty()) continue;
            HttpURLConnection c = null;
            try {
                c = openConnectionFollowingRedirects(urlStr, tryUa, 6500, "GET", false, "bytes=0-1023");
                int code = c.getResponseCode();
                String ct = c.getContentType() != null ? c.getContentType().toLowerCase(Locale.US) : "";
                if ((code == 206 || (code >= 200 && code < 300)) && !ct.contains("text/html")) {
                    headOk = true;
                    workingUa = tryUa;
                    if (total <= 0L) {
                        long crTotal = parseContentRangeTotal(c.getHeaderField("Content-Range"));
                        if (crTotal > 0L) total = crTotal;
                    }
                    break;
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
        }
        if (!headOk) return false;

        if (!urlStr.toLowerCase(Locale.US).contains("googlevideo.com")) {
            return true;
        }
        boolean likelyOver1Mb = total > 1_150_000L || (total <= 0L && durSec > 25);
        if (!likelyOver1Mb) {
            return true;
        }

        HttpURLConnection c2 = null;
        try {
            c2 = openConnectionFollowingRedirects(urlStr, workingUa, 6500, "GET", false, "bytes=1050000-1051023");
            int code2 = c2.getResponseCode();
            String ct2 = c2.getContentType() != null ? c2.getContentType().toLowerCase(Locale.US) : "";
            return (code2 == 206 || code2 == 200 || code2 == 416) && !ct2.contains("text/html");
        } catch (Exception ignored) {
            return false;
        } finally {
            if (c2 != null) c2.disconnect();
        }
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

                JSONArray vStreams = data.optJSONArray("videoStreams");
                JSONArray aStreams = data.optJSONArray("audioStreams");
                String bestWebmAudio = "";
                String bestM4aAudio = "";
                int bestWebmBr = -1;
                int bestM4aBr = -1;
                if (aStreams != null) {
                    for (int i = 0; i < aStreams.length(); i++) {
                        JSONObject a = aStreams.getJSONObject(i);
                        String aUrl = a.optString("url", "");
                        if (aUrl.isEmpty()) continue;
                        String aMime = a.optString("mimeType", "").toLowerCase(Locale.US);
                        String aFmt = a.optString("format", "").toUpperCase(Locale.US);
                        int br = a.optInt("bitrate", 0);
                        if (aMime.contains("mp4") || "M4A".equals(aFmt)) {
                            if (br >= bestM4aBr) {
                                bestM4aBr = br;
                                bestM4aAudio = aUrl;
                            }
                        } else {
                            if (br >= bestWebmBr) {
                                bestWebmBr = br;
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
                JSONArray adapFmts = data.optJSONArray("adaptiveFormats");
                String bestM4aAudio = "";
                String bestWebmAudio = "";
                int bestM4aBr = -1;
                int bestWebmBr = -1;
                if (adapFmts != null) {
                    for (int i = 0; i < adapFmts.length(); i++) {
                        JSONObject af = adapFmts.getJSONObject(i);
                        String tp = af.optString("type", "").toLowerCase(Locale.US);
                        String u = af.optString("url", "");
                        if (u.isEmpty() || !tp.startsWith("audio/")) continue;
                        String fullU = u.startsWith("/") ? (inv + u) : u;
                        int br = af.optInt("bitrate", 0);
                        if (tp.contains("audio/mp4")) {
                            if (br > bestM4aBr) {
                                bestM4aBr = br;
                                bestM4aAudio = fullU;
                            }
                        } else {
                            if (br > bestWebmBr) {
                                bestWebmBr = br;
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
            String vrUa162 = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
            String[][] clients = new String[][] {
                { "ANDROID_VR", "1.62.27", vrUa162, "32", "Android", "12L" },
                { "ANDROID_VR", "1.60.19", ANDROID_VR_UA, "32", "Android", "12L" },
                { "ANDROID", "20.10.38", ANDROID_YT_UA, "34", "Android", "14" },
                { "IOS", "20.10.4", IOS_YT_UA, "", "iOS", "18.3.2.22D82" },
                { "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", DESKTOP_CHROME_UA, "", "Linux", "x86_64" },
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
                    if (!clientCfg[3].isEmpty()) {
                        clientObj.put("androidSdkVersion", Integer.parseInt(clientCfg[3]));
                    } else if ("iOS".equals(clientCfg[4])) {
                        clientObj.put("deviceMake", "Apple");
                        clientObj.put("deviceModel", "iPhone16,2");
                    } else if ("TVHTML5_SIMPLY_EMBEDDED_PLAYER".equals(clientCfg[0])) {
                        clientObj.put("clientScreen", "EMBED");
                    }
                    clientObj.put("osName", clientCfg[4]);
                    clientObj.put("osVersion", clientCfg[5]);
                    clientObj.put("hl", "en");
                    clientObj.put("gl", "US");
                    if (!visitorData.isEmpty()) clientObj.put("visitorData", visitorData);

                    JSONObject contextObj = new JSONObject();
                    contextObj.put("client", clientObj);
                    if ("TVHTML5_SIMPLY_EMBEDDED_PLAYER".equals(clientCfg[0])) {
                        JSONObject tp = new JSONObject();
                        tp.put("embedUrl", "https://www.youtube.com/embed/" + ytVideoId);
                        contextObj.put("thirdParty", tp);
                    }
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
                    int durSec = data.optJSONObject("videoDetails") != null
                        ? data.optJSONObject("videoDetails").optInt("lengthSeconds", 120) : 120;

                    String hlsUrl = streaming.optString("hlsManifestUrl", "");
                    if (!hlsUrl.isEmpty()) {
                        hlsCandidates.add(new AudioCandidate(hlsUrl, clientCfg[2], "aac", 0L));
                    }

                    String m4aU = "";
                    long m4aLen = 0L;
                    int m4aBr = -1;
                    String webmU = "";
                    long webmLen = 0L;
                    int webmBr = -1;
                    JSONArray adapArr = streaming.optJSONArray("adaptiveFormats");
                    if (adapArr != null) {
                        for (int i = 0; i < adapArr.length(); i++) {
                            JSONObject f = adapArr.getJSONObject(i);
                            String fUrl = f.optString("url", "");
                            String fMime = f.optString("mimeType", "").toLowerCase(Locale.US);
                            if (fUrl.isEmpty()) continue;
                            int br = f.optInt("bitrate", 0);
                            if (fMime.startsWith("audio/mp4") && br > m4aBr) {
                                m4aBr = br;
                                m4aU = fUrl;
                                m4aLen = parseLongSafe(f.optString("contentLength", "0"));
                            } else if (fMime.startsWith("audio/") && br > webmBr) {
                                webmBr = br;
                                webmU = fUrl;
                                webmLen = parseLongSafe(f.optString("contentLength", "0"));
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
            String m4aU = "";
            long m4aLen = 0L;
            int m4aBr = -1;
            String webmU = "";
            long webmLen = 0L;
            int webmBr = -1;
            JSONArray adapArr = streaming.optJSONArray("adaptiveFormats");
            if (adapArr != null) {
                for (int i = 0; i < adapArr.length(); i++) {
                    JSONObject f = adapArr.getJSONObject(i);
                    String uStr = f.optString("url", "");
                    String mime = f.optString("mimeType", "").toLowerCase(Locale.US);
                    if (uStr.isEmpty()) continue;
                    int br = f.optInt("bitrate", 0);
                    if (mime.startsWith("audio/mp4") && br > m4aBr) {
                        m4aBr = br;
                        m4aU = uStr;
                        m4aLen = parseLongSafe(f.optString("contentLength", "0"));
                    } else if (mime.startsWith("audio/") && br > webmBr) {
                        webmBr = br;
                        webmU = uStr;
                        webmLen = parseLongSafe(f.optString("contentLength", "0"));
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
                    downloadFile(cand.url, cand.ua, rawTmp, jobId, "extracting", 5, 78, cancelled, paused);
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
                    JSONArray videos = tweet.getJSONObject("media").optJSONArray("videos");
                    if (videos != null && videos.length() > 0) {
                        JSONObject v = videos.getJSONObject(0);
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
                        if (!bestUrl.isEmpty()) {
                            int dur = v.optInt("duration", 0);
                            long bestBytes = probeContentLength(bestUrl, MOBILE_CHROME_UA);
                            JSArray vOpts = new JSArray();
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

                            JSONObject authorObj = tweet.optJSONObject("author");
                            String author = authorObj != null ? authorObj.optString("name", authorObj.optString("screen_name", "X")) : "X";
                            String title = tweet.optString("text", "X Video " + statusId);
                            if (title.length() > 85) title = title.substring(0, 85);

                            JSObject out = new JSObject();
                            out.put("url", targetUrl);
                            out.put("title", title);
                            out.put("author", author);
                            out.put("duration", formatDuration(dur));
                            out.put("durationSec", dur);
                            out.put("thumbnail", v.optString("thumbnail_url", ""));
                            out.put("platformAr", "منصة X");
                            out.put("platformEn", "X Platform");
                            out.put("engine", "fxtwitter");
                            out.put("videoOptions", vOpts);
                            out.put("audioOptions", buildAudioOptions(dur, bestUrl, MOBILE_CHROME_UA, 0L));
                            out.put("fallbackStreamUrl", bestUrl);
                            out.put("fallbackAudioUrl", bestUrl);
                            out.put("previewUrl", mp4s.size() > 1 ? mp4s.get(1).optString("url", bestUrl) : bestUrl);
                            return out;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }

        // Tier 2: api.vxtwitter.com fallback
        HttpURLConnection vxConn = null;
        try {
            vxConn = openConnectionFollowingRedirects("https://api.vxtwitter.com/" + screenName + "/status/" + statusId, MOBILE_CHROME_UA, 7000, "GET");
            if (vxConn.getResponseCode() == 200) {
                JSONObject vx = new JSONObject(readStreamAsString(vxConn.getInputStream()));
                JSONArray medExt = vx.optJSONArray("media_extended");
                if (medExt != null) {
                    for (int i = 0; i < medExt.length(); i++) {
                        JSONObject item = medExt.getJSONObject(i);
                        String type = item.optString("type", "");
                        String vUrl = item.optString("url", "");
                        if (("video".equals(type) || "gif".equals(type) || vUrl.contains(".mp4")) && !vUrl.isEmpty()) {
                            int dur = (int) Math.round(item.optDouble("duration_millis", 0.0) / 1000.0);
                            long bytes = probeContentLength(vUrl, MOBILE_CHROME_UA);
                            JSArray vOpts = new JSArray();
                            JSObject best = new JSObject();
                            best.put("key", "best");
                            best.put("labelAr", "أفضل جودة متاحة (MP4)");
                            best.put("labelEn", "Best Available Quality (MP4)");
                            best.put("descAr", "MP4 · منصة X");
                            best.put("descEn", "MP4 · X Platform");
                            best.put("sizeText", bytes > 0 ? formatBytes(bytes, true) : "—");
                            if (bytes > 0) best.put("sizeBytes", bytes);
                            best.put("directUrl", vUrl);
                            best.put("userAgent", MOBILE_CHROME_UA);
                            vOpts.put(best);

                            String title = vx.optString("text", "X Video " + statusId);
                            if (title.length() > 85) title = title.substring(0, 85);
                            String author = vx.optString("user_name", vx.optString("user_screen_name", "X"));
                            JSObject out = new JSObject();
                            out.put("url", targetUrl);
                            out.put("title", title);
                            out.put("author", author);
                            out.put("duration", dur > 0 ? formatDuration(dur) : "—");
                            out.put("durationSec", dur);
                            out.put("thumbnail", item.optString("thumbnail_url", ""));
                            out.put("platformAr", "منصة X");
                            out.put("platformEn", "X Platform");
                            out.put("engine", "vxtwitter");
                            out.put("videoOptions", vOpts);
                            out.put("audioOptions", buildAudioOptions(dur, vUrl, MOBILE_CHROME_UA, 0L));
                            out.put("fallbackStreamUrl", vUrl);
                            out.put("fallbackAudioUrl", vUrl);
                            out.put("previewUrl", vUrl);
                            return out;
                        }
                    }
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
                    long aScore = (cl.contains("mp4a") ? 10_000_000L : 0L) + bw;
                    if (aScore > bestAudioScore) {
                        bestAudioScore = aScore;
                        bestAudio = baseUrl;
                    }
                } else if (repVideo) {
                    long vScore = height * 100_000L + bw;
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

        if (hdUrl.isEmpty() && sdUrl.isEmpty()) return null;

        String bestStream = !hdUrl.isEmpty() ? hdUrl : sdUrl;
        String sdStream = !sdUrl.isEmpty() ? sdUrl : hdUrl;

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
            title = "Facebook Video";
        }

        String thumb = firstMatch(html,
            "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']",
            "\"preferred_thumbnail\"\\s*:\\s*\\{[^}]*\"image\"\\s*:\\s*\\{\\s*\"uri\"\\s*:\\s*\"([^\"]+)\""
        );
        thumb = thumb != null ? unescapeHtmlAndJson(thumb) : "";

        long hdBytes = !hdUrl.isEmpty() ? probeContentLength(hdUrl, DESKTOP_CHROME_UA) : 0L;
        long sdBytes = !sdUrl.isEmpty() && !sdUrl.equals(hdUrl) ? probeContentLength(sdUrl, DESKTOP_CHROME_UA) : hdBytes;

        JSArray vOpts = new JSArray();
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
        }

        String effAudio = !audioUrl.isEmpty() ? audioUrl : sdStream;
        JSObject out = new JSObject();
        out.put("url", originalUrl);
        out.put("title", title.length() > 85 ? title.substring(0, 85) : title);
        out.put("author", "Facebook");
        out.put("duration", durSec > 0 ? formatDuration(durSec) : "—");
        out.put("durationSec", durSec);
        out.put("thumbnail", thumb.startsWith("http") ? thumb : "");
        out.put("platformAr", "فيسبوك");
        out.put("platformEn", "Facebook");
        out.put("engine", "direct");
        out.put("videoOptions", vOpts);
        out.put("audioOptions", buildAudioOptions(durSec, effAudio, DESKTOP_CHROME_UA, 0L));
        out.put("fallbackStreamUrl", bestStream);
        out.put("fallbackAudioUrl", effAudio);
        out.put("previewUrl", sdStream);
        return out;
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
                if (raw == null) continue;
                String clean = unescapeHtmlAndJson(raw);
                if (!clean.startsWith("http")) continue;

                long bytes = probeContentLength(clean, DESKTOP_CHROME_UA);
                String title = firstMatch(h,
                    "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
                    "<meta[^>]+property=[\"']og:description[\"'][^>]+content=[\"']([^\"']+)[\"']",
                    "<title>([^<]+)</title>"
                );
                if (title == null || title.trim().isEmpty()) {
                    title = firstMatch(unescapedBlock, "\"text\"\\s*:\\s*\"([^\"]+)\"");
                }
                title = title != null ? unescapeHtmlAndJson(title).replaceAll("\\s*on Instagram.*$", "").trim() : "Instagram Video";
                if (title.isEmpty() || title.equalsIgnoreCase("Instagram")) title = "Instagram Video";

                String author = firstMatch(unescapedBlock, "\"username\"\\s*:\\s*\"([^\"]+)\"");
                author = (author != null && !author.isEmpty()) ? ("@" + author) : "Instagram";

                String thumb = firstMatch(h, "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']");
                if (thumb == null || thumb.isEmpty()) {
                    thumb = firstMatch(unescapedBlock, "\"display_url\"\\s*:\\s*\"([^\"]+)\"", "\"thumbnail_src\"\\s*:\\s*\"([^\"]+)\"");
                }
                thumb = thumb != null ? unescapeHtmlAndJson(thumb) : "";

                int durSec = (int) Math.round(Double.parseDouble(
                    firstMatch(unescapedBlock, "\"video_duration\"\\s*:\\s*([\\d.]+)") != null
                        ? firstMatch(unescapedBlock, "\"video_duration\"\\s*:\\s*([\\d.]+)") : "0"
                ));

                JSArray vOpts = new JSArray();
                JSObject opt = new JSObject();
                opt.put("key", "best");
                opt.put("labelAr", "أفضل جودة متاحة (MP4)");
                opt.put("labelEn", "Best Available Quality (MP4)");
                opt.put("descAr", "MP4 · حفظ مباشر");
                opt.put("descEn", "MP4 · Direct Save");
                opt.put("sizeText", bytes > 0 ? formatBytes(bytes, true) : "—");
                if (bytes > 0) opt.put("sizeBytes", bytes);
                opt.put("directUrl", clean);
                if (!dashAudio.isEmpty()) opt.put("audioUrl", dashAudio);
                opt.put("userAgent", DESKTOP_CHROME_UA);
                vOpts.put(opt);

                String effAudio = !dashAudio.isEmpty() ? dashAudio : clean;
                JSObject out = new JSObject();
                out.put("url", targetUrl);
                out.put("title", title.length() > 85 ? title.substring(0, 85) : title);
                out.put("author", author);
                out.put("duration", durSec > 0 ? formatDuration(durSec) : "—");
                out.put("durationSec", durSec);
                out.put("thumbnail", thumb.startsWith("http") ? thumb : "");
                out.put("platformAr", "إنستغرام");
                out.put("platformEn", "Instagram");
                out.put("engine", "direct");
                out.put("videoOptions", vOpts);
                out.put("audioOptions", buildAudioOptions(durSec, effAudio, DESKTOP_CHROME_UA, 0L));
                out.put("fallbackStreamUrl", clean);
                out.put("fallbackAudioUrl", effAudio);
                out.put("previewUrl", clean);
                return out;
            }
        } catch (Exception ignored) {}
        return null;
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
            if (bestVideoUrl.isEmpty() && audioOnlySrc.isEmpty()) return null;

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
            if (cleanTitle.isEmpty()) cleanTitle = !audioOnlySrc.isEmpty() ? "Threads Audio" : "Threads Video";
            if (cleanTitle.length() > 85) cleanTitle = cleanTitle.substring(0, 85);

            String author = "Threads";
            String jsonUser = extractJsonStringAfterKeys(scoped, "username");
            if (!jsonUser.isEmpty()) {
                author = "@" + jsonUser;
            } else if (!isGenericThreadsSplash(cleanOgTitle)) {
                author = cleanOgTitle;
            }

            String thumb = firstMatch(bestHtml,
                "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:image[\"']"
            );
            thumb = thumb != null ? unescapeHtmlAndJson(thumb) : "";

            int durSec = dash.durationSec;
            String effAudio = !audioOnlySrc.isEmpty() ? audioOnlySrc
                : !dash.audioUrl.isEmpty() ? dash.audioUrl : bestVideoUrl;

            long videoBytes = !bestVideoUrl.isEmpty() ? probeContentLength(bestVideoUrl, DESKTOP_CHROME_UA) : 0L;
            long audioBytes = (!effAudio.isEmpty() && !effAudio.equals(bestVideoUrl))
                ? probeContentLength(effAudio, DESKTOP_CHROME_UA) : 0L;

            JSArray vOpts = new JSArray();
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
            } else {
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

            JSObject out = new JSObject();
            out.put("url", targetUrl);
            out.put("title", cleanTitle);
            out.put("author", author);
            out.put("duration", durSec > 0 ? formatDuration(durSec) : "—");
            out.put("durationSec", durSec);
            out.put("thumbnail", thumb.startsWith("http") ? thumb : "");
            out.put("platformAr", "ثريدز");
            out.put("platformEn", "Threads");
            out.put("engine", "direct");
            out.put("videoOptions", vOpts);
            out.put("audioOptions", buildAudioOptions(durSec, effAudio, DESKTOP_CHROME_UA, audioBytes));
            out.put("fallbackStreamUrl", !bestVideoUrl.isEmpty() ? bestVideoUrl : audioOnlySrc);
            out.put("fallbackAudioUrl", effAudio);
            if (!bestVideoUrl.isEmpty()) out.put("previewUrl", bestVideoUrl);
            return out;
        } catch (Exception ignored) {}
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

            if (videoUrl == null || videoUrl.isEmpty()) return null;
            videoUrl = unescapeHtmlAndJson(videoUrl);
            if (!videoUrl.startsWith("http")) return null;

            String title = firstMatch(html,
                "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "<title>([^<]+)</title>"
            );
            if (title == null || title.trim().isEmpty()) title = platEn + " Video";
            else title = unescapeHtmlAndJson(title).trim();

            String thumb = firstMatch(html,
                "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']"
            );
            if (thumb != null) thumb = unescapeHtmlAndJson(thumb);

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
        boolean isGoogleVideo = urlStr != null && urlStr.toLowerCase(Locale.US).contains("googlevideo.com");

        if (isGoogleVideo) {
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
                            : Math.min(endPct - 2.0, startPct + 10.0);
                        Integer eta = (total > 0 && bps > 0)
                            ? Math.max(1, (int) Math.round((total - downloaded) / bps))
                            : null;
                        emitProgress(jobId, phase, pct, mbps, eta);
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
            int bestRank = -1;
            String[] lines = playlistText.split("\\r?\\n");
            for (String line : lines) {
                String t = line.trim();
                if (t.startsWith("#EXT-X-MEDIA") && t.contains("TYPE=AUDIO") && t.contains("URI=\"")) {
                    Matcher um = Pattern.compile("URI=\"([^\"]+)\"").matcher(t);
                    if (!um.find()) continue;
                    String uri = um.group(1);
                    int rank = t.contains("GROUP-ID=\"234\"") ? 3 : (t.contains("DEFAULT=YES") ? 2 : 1);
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
                for (int attempt = 0; attempt < 3; attempt++) {
                    HttpURLConnection sConn = null;
                    try {
                        sConn = openConnectionFollowingRedirects(segUrl, activeUa, 12000, "GET", false);
                        if (sConn.getResponseCode() != 200) {
                            throw new Exception("HTTP_" + sConn.getResponseCode());
                        }
                        ByteArrayOutputStream bos = new ByteArrayOutputStream(65536);
                        try (InputStream sin = new BufferedInputStream(sConn.getInputStream(), 16384)) {
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = sin.read(buf)) != -1) {
                                if (cancelled.get()) throw new Exception("CANCELLED");
                                bos.write(buf, 0, n);
                            }
                        }
                        segBytes = bos.toByteArray();
                        break;
                    } catch (Exception se) {
                        if ("CANCELLED".equals(se.getMessage()) || cancelled.get()) throw se;
                        lastSegErr = se;
                    } finally {
                        if (sConn != null) sConn.disconnect();
                    }
                }
                if (segBytes == null || segBytes.length == 0) {
                    if (destFile.exists()) destFile.delete();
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
                emitProgress(jobId, phase, pct, mbps, null);
            }
            out.flush();
        }
        return totalBytes > 512 && destFile.exists() && destFile.length() > 512;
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
        final long CHUNK_SIZE = 1024L * 1024L; // 1 MB chunks bypass YouTube googlevideo bandwidth throttling
        String[] uas = new String[] { preferredUa, IOS_YT_UA, ANDROID_MUSIC_UA, ANDROID_YT_UA, ANDROID_VR_UA, MOBILE_CHROME_UA };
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
                firstConn = openConnectionFollowingRedirects(urlStr, ua, 25000, "GET", false, "bytes=" + rangeStart + "-" + rangeEnd);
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
                                : Math.min(endPct - 2.0, startPct + 12.0);
                            Integer eta = (totalFull > 0 && bps > 0)
                                ? Math.max(1, (int) Math.round((totalFull - downloadedFull) / bps))
                                : null;
                            emitProgress(jobId, phase, pct, mbps, eta);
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
                try (InputStream in = new BufferedInputStream(firstConn.getInputStream(), 32768)) {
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
                    }
                }
                firstConn.disconnect();
                firstConn = null;

                long now0 = System.currentTimeMillis();
                if (total > 0) {
                    double pct0 = Math.min(endPct, startPct + ((double) downloaded / (double) total) * (endPct - startPct));
                    emitProgress(jobId, phase, pct0, null, null);
                    lastTick = now0;
                    lastBytes = downloaded;
                }

                while (total > 0 && downloaded < total) {
                    if (cancelled.get()) throw new Exception("CANCELLED");
                    if (paused != null && paused.get()) {
                        out.flush();
                        throw new Exception("PAUSED");
                    }
                    long end = Math.min(total - 1L, downloaded + CHUNK_SIZE - 1L);
                    boolean chunkDone = false;
                    Exception lastChunkErr = null;
                    for (int attempt = 0; attempt < 3; attempt++) {
                        HttpURLConnection cConn = null;
                        try {
                            cConn = openConnectionFollowingRedirects(resolvedChunkUrl, activeUa, 25000, "GET", false, "bytes=" + downloaded + "-" + end);
                            int cCode = cConn.getResponseCode();
                            if (cCode != 206 && cCode != 200) {
                                throw new Exception("HTTP_" + cCode);
                            }
                            try (InputStream cin = new BufferedInputStream(cConn.getInputStream(), 32768)) {
                                byte[] buf = new byte[16384];
                                int read;
                                while ((read = cin.read(buf)) != -1) {
                                    if (cancelled.get()) throw new Exception("CANCELLED");
                                    if (paused != null && paused.get()) {
                                        out.flush();
                                        throw new Exception("PAUSED");
                                    }
                                    out.write(buf, 0, read);
                                    downloaded += read;
                                }
                            }
                            chunkDone = true;
                            break;
                        } catch (Exception ce) {
                            if ("CANCELLED".equals(ce.getMessage()) || cancelled.get()) throw ce;
                            if ("PAUSED".equals(ce.getMessage()) || (paused != null && paused.get())) throw ce;
                            lastChunkErr = ce;
                        } finally {
                            if (cConn != null) cConn.disconnect();
                        }
                    }
                    if (!chunkDone) {
                        if (destFile != null && destFile.exists()) destFile.delete();
                        throw (lastChunkErr != null ? lastChunkErr : new Exception("CHUNK_FAILED"));
                    }

                    long now = System.currentTimeMillis();
                    if (now - lastTick >= 150) {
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
                        emitProgress(jobId, phase, pct, mbps, eta);
                        lastTick = now;
                        lastBytes = downloaded;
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
        } finally {
            if (firstConn != null) firstConn.disconnect();
        }
    }

    private boolean muxMp4AndM4a(File videoFile, File audioFile, File outFile) {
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

                long lastVPts = -1L;
                while (true) {
                    int sampleSize = vExtractor.readSampleData(buffer, 0);
                    if (sampleSize < 0) break;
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

                long lastAPts = -1L;
                while (true) {
                    int sampleSize = aExtractor.readSampleData(buffer, 0);
                    if (sampleSize < 0) break;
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

    private String insertMediaStoreFile(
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
            return relPath + "/" + filename;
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

    private String saveToDownloads(File sourceFile, String filename, String mimeType) throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            String dlRel = Environment.DIRECTORY_DOWNLOADS + "/Tanzeelati";
            String uniqueSuffix = "_" + (System.currentTimeMillis() % 100000L);
            String uniqueName = appendSuffixBeforeExt(filename, uniqueSuffix);

            String saved = insertMediaStoreFile(sourceFile, MediaStore.Downloads.EXTERNAL_CONTENT_URI, dlRel, filename, mimeType);
            if (saved != null) return saved;

            saved = insertMediaStoreFile(sourceFile, MediaStore.Downloads.EXTERNAL_CONTENT_URI, dlRel, uniqueName, mimeType);
            if (saved != null) return saved;

            // Fall back to Pictures/Movies/Music MediaStore collections when strict OEM Downloads provider rejects media MIMEs
            if (mimeType != null && mimeType.startsWith("image/")) {
                String picRel = Environment.DIRECTORY_PICTURES + "/Tanzeelati";
                saved = insertMediaStoreFile(sourceFile, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, picRel, filename, mimeType);
                if (saved != null) return saved;
                saved = insertMediaStoreFile(sourceFile, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, picRel, uniqueName, "image/jpeg");
                if (saved != null) return saved;
            } else if (mimeType != null && mimeType.startsWith("video/")) {
                String vidRel = Environment.DIRECTORY_MOVIES + "/Tanzeelati";
                saved = insertMediaStoreFile(sourceFile, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vidRel, filename, mimeType);
                if (saved != null) return saved;
                saved = insertMediaStoreFile(sourceFile, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vidRel, uniqueName, "video/mp4");
                if (saved != null) return saved;
            } else if (mimeType != null && mimeType.startsWith("audio/")) {
                String musRel = Environment.DIRECTORY_MUSIC + "/Tanzeelati";
                saved = insertMediaStoreFile(sourceFile, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, musRel, filename, mimeType);
                if (saved != null) return saved;
                saved = insertMediaStoreFile(sourceFile, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, musRel, uniqueName, mimeType);
                if (saved != null) return saved;
            }

            saved = insertMediaStoreFile(sourceFile, MediaStore.Downloads.EXTERNAL_CONTENT_URI, dlRel, uniqueName, "application/octet-stream");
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
            return dest.getAbsolutePath();
        }
    }

    private static String inferCdnReferer(String urlStr) {
        if (urlStr == null) return null;
        String lower = urlStr.toLowerCase(Locale.US);
        if (lower.contains("fbcdn.net") || lower.contains("facebook.com")) return "https://www.facebook.com/";
        if (lower.contains("cdninstagram.com") || lower.contains("instagram.com")) return "https://www.instagram.com/";
        if (lower.contains("tiktok") || lower.contains("muscdn") || lower.contains("byteoversea")) return "https://www.tiktok.com/";
        if (lower.contains("twimg.com") || lower.contains("twitter.com") || lower.contains("x.com")) return "https://x.com/";
        return null;
    }

    private HttpURLConnection openConnectionFollowingRedirects(String urlStr, String ua, int timeoutMs, String method) throws Exception {
        return openConnectionFollowingRedirects(urlStr, ua, timeoutMs, method, true, null);
    }

    private HttpURLConnection openConnectionFollowingRedirects(String urlStr, String ua, int timeoutMs, String method, boolean sendReferer) throws Exception {
        return openConnectionFollowingRedirects(urlStr, ua, timeoutMs, method, sendReferer, null);
    }

    private HttpURLConnection openConnectionFollowingRedirects(String urlStr, String ua, int timeoutMs, String method, boolean sendReferer, String rangeHeader) throws Exception {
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

    private String readStreamAsString(InputStream in) throws Exception {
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
