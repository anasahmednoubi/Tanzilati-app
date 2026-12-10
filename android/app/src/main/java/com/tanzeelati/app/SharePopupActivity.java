package com.tanzeelati.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SharePopupActivity extends AppCompatActivity {

    private static final int REQ_NOTIF_PERM = 7412;

    private static final class OptionItem {
        String key;
        String label;
        String desc;
        String sizeText;
        String directUrl;
        String audioUrl;
        String userAgent;
        boolean isAudio;
    }

    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private boolean isAr = true;
    private boolean isDark = true;
    private int accentColor = 0xFF059669;
    private int accentTintColor = 0x24059669;
    private int surfaceColor;
    private int cardColor;
    private int borderColor;
    private int textPrimary;
    private int textMuted;

    private String sharedUrl = "";
    private String sharedSubject = "";
    private String mediaTitle = "";
    private String mediaPlatform = "Web";
    private String mediaDuration = "";
    private String mediaThumb = "";
    private String fallbackVideoUrl = "";
    private String fallbackAudioUrl = "";

    private final List<OptionItem> videoOptions = new ArrayList<>();
    private final List<OptionItem> audioOptions = new ArrayList<>();
    private boolean currentModeAudio = false;
    private int selectedIndex = 0;
    private int resolveEpoch = 0;
    private boolean pendingQueueFlag = false;

    private TextView urlHostView;
    private LinearLayout metaCard;
    private ImageView thumbView;
    private TextView titleView;
    private TextView subMetaView;

    private LinearLayout loadingBox;
    private LinearLayout errorBox;
    private TextView errorMsgView;

    private LinearLayout resolvedContainer;
    private LinearLayout modeRow;
    private TextView tabVideoBtn;
    private TextView tabAudioBtn;
    private LinearLayout optionsListContainer;
    private TextView summaryView;
    private TextView primaryDlBtn;
    private TextView queueBtn;
    private TextView openAppBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        readThemeAndColors();
        buildUi();
        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        bgExecutor.shutdownNow();
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            getResources().getDisplayMetrics()
        ));
    }

    private void readThemeAndColors() {
        String[] prefs = TanzeelatiMediaPlugin.getUiPrefs(this);
        isAr = !"en".equals(prefs[0]);
        String theme = prefs[1];
        String acc = prefs[2];

        if ("dark".equals(theme)) {
            isDark = true;
        } else if ("light".equals(theme)) {
            isDark = false;
        } else {
            int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            isDark = night == Configuration.UI_MODE_NIGHT_YES;
        }

        if ("blue".equals(acc)) {
            accentColor = isDark ? 0xFF3B82F6 : 0xFF2563EB;
        } else if ("violet".equals(acc) || "purple".equals(acc)) {
            accentColor = isDark ? 0xFF8B5CF6 : 0xFF7C3AED;
        } else if ("orange".equals(acc) || "amber".equals(acc)) {
            accentColor = isDark ? 0xFFF97316 : 0xFFEA580C;
        } else if ("pink".equals(acc) || "rose".equals(acc)) {
            accentColor = isDark ? 0xFFEC4899 : 0xFFDB2777;
        } else {
            accentColor = isDark ? 0xFF10B981 : 0xFF059669;
        }
        accentTintColor = Color.argb(
            isDark ? 42 : 24,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        );

        surfaceColor = isDark ? 0xFF0F172A : 0xFFFFFFFF;
        cardColor = isDark ? 0xFF1E293B : 0xFFF1F5F9;
        borderColor = isDark ? 0x33FFFFFF : 0x220F172A;
        textPrimary = isDark ? 0xFFF8FAFC : 0xFF0F172A;
        textMuted = isDark ? 0xFF94A3B8 : 0xFF64748B;
    }

    private GradientDrawable roundRect(int fillColor, int strokeColor, int strokePx, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(radiusDp));
        if (strokePx > 0) {
            gd.setStroke(strokePx, strokeColor);
        }
        return gd;
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.setLayoutDirection(isAr ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        root.setOnClickListener(v -> finish());

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(surfaceColor);
        float r = dp(24);
        sheetBg.setCornerRadii(new float[] { r, r, r, r, 0f, 0f, 0f, 0f });
        sheetBg.setStroke(dp(1), borderColor);
        sheet.setBackground(sheetBg);
        sheet.setPadding(dp(18), dp(10), dp(18), dp(18));
        sheet.setClickable(true);

        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
        );
        int maxSheetWidth = dp(540);
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        if (screenWidth > maxSheetWidth) {
            sheetLp.width = maxSheetWidth;
        }
        root.addView(sheet, sheetLp);

        // Drag handle
        View handle = new View(this);
        handle.setBackground(roundRect(borderColor, 0, 0, 4));
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(12);
        sheet.addView(handle, handleLp);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        headerLp.bottomMargin = dp(12);

        LinearLayout headerTexts = new LinearLayout(this);
        headerTexts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        TextView appBadge = new TextView(this);
        appBadge.setText(isAr ? "تنزيلاتي · تحميل سريع" : "My Downloads · Quick Save");
        appBadge.setTextColor(textPrimary);
        appBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        appBadge.setTypeface(null, Typeface.BOLD);
        headerTexts.addView(appBadge);

        urlHostView = new TextView(this);
        urlHostView.setTextColor(textMuted);
        urlHostView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        urlHostView.setSingleLine(true);
        urlHostView.setEllipsize(TextUtils.TruncateAt.END);
        headerTexts.addView(urlHostView);
        header.addView(headerTexts, htLp);

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setTextColor(textPrimary);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        closeBtn.setTypeface(null, Typeface.BOLD);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setBackground(roundRect(cardColor, borderColor, dp(1), 12));
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        closeBtn.setOnClickListener(v -> finish());
        header.addView(closeBtn, closeLp);
        sheet.addView(header, headerLp);

        // Media preview card
        metaCard = new LinearLayout(this);
        metaCard.setOrientation(LinearLayout.HORIZONTAL);
        metaCard.setGravity(Gravity.CENTER_VERTICAL);
        metaCard.setBackground(roundRect(cardColor, borderColor, dp(1), 16));
        metaCard.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        metaLp.bottomMargin = dp(12);
        metaCard.setVisibility(View.GONE);

        thumbView = new ImageView(this);
        thumbView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbView.setBackground(roundRect(isDark ? 0xFF0B1220 : 0xFFE2E8F0, borderColor, dp(1), 10));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            thumbView.setClipToOutline(true);
        }
        LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(dp(64), dp(64));
        if (isAr) thumbLp.leftMargin = dp(10); else thumbLp.rightMargin = dp(10);
        metaCard.addView(thumbView, thumbLp);

        LinearLayout metaCol = new LinearLayout(this);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        titleView = new TextView(this);
        titleView.setTextColor(textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        titleView.setTypeface(null, Typeface.BOLD);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        metaCol.addView(titleView);

        subMetaView = new TextView(this);
        subMetaView.setTextColor(accentColor);
        subMetaView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subMetaView.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        smLp.topMargin = dp(4);
        metaCol.addView(subMetaView, smLp);
        metaCard.addView(metaCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(metaCard, metaLp);

        // Loading box
        loadingBox = new LinearLayout(this);
        loadingBox.setOrientation(LinearLayout.HORIZONTAL);
        loadingBox.setGravity(Gravity.CENTER_VERTICAL);
        loadingBox.setBackground(roundRect(cardColor, borderColor, dp(1), 16));
        loadingBox.setPadding(dp(14), dp(16), dp(14), dp(16));
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lbLp.bottomMargin = dp(12);

        ProgressBar pb = new ProgressBar(this);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        if (isAr) pbLp.leftMargin = dp(12); else pbLp.rightMargin = dp(12);
        loadingBox.addView(pb, pbLp);

        TextView loadTxt = new TextView(this);
        loadTxt.setText(isAr ? "جاري فحص الرابط وجلب خيارات الجودة والأحجام…" : "Inspecting link & fetching quality sizes…");
        loadTxt.setTextColor(textPrimary);
        loadTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        loadingBox.addView(loadTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(loadingBox, lbLp);

        // Error box
        errorBox = new LinearLayout(this);
        errorBox.setOrientation(LinearLayout.VERTICAL);
        errorBox.setBackground(roundRect(isDark ? 0x26EF4444 : 0x18EF4444, 0x55EF4444, dp(1), 16));
        errorBox.setPadding(dp(14), dp(14), dp(14), dp(14));
        errorBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ebLp.bottomMargin = dp(12);

        errorMsgView = new TextView(this);
        errorMsgView.setTextColor(textPrimary);
        errorMsgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        errorBox.addView(errorMsgView);

        LinearLayout errBtns = new LinearLayout(this);
        errBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ebsLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ebsLp.topMargin = dp(10);

        TextView retryBtn = new TextView(this);
        retryBtn.setText(isAr ? "إعادة المحاولة" : "Retry");
        retryBtn.setTextColor(Color.WHITE);
        retryBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        retryBtn.setTypeface(null, Typeface.BOLD);
        retryBtn.setGravity(Gravity.CENTER);
        retryBtn.setBackground(roundRect(accentColor, 0, 0, 12));
        retryBtn.setPadding(dp(14), dp(10), dp(14), dp(10));
        retryBtn.setOnClickListener(v -> resolveCurrentUrl());
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isAr) rbLp.leftMargin = dp(8); else rbLp.rightMargin = dp(8);
        errBtns.addView(retryBtn, rbLp);

        TextView errOpenApp = new TextView(this);
        errOpenApp.setText(isAr ? "فتح في التطبيق" : "Open in App");
        errOpenApp.setTextColor(textPrimary);
        errOpenApp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        errOpenApp.setTypeface(null, Typeface.BOLD);
        errOpenApp.setGravity(Gravity.CENTER);
        errOpenApp.setBackground(roundRect(cardColor, borderColor, dp(1), 12));
        errOpenApp.setPadding(dp(14), dp(10), dp(14), dp(10));
        errOpenApp.setOnClickListener(v -> {
            TanzeelatiMediaPlugin.openInMainAppFromPopup(this, sharedUrl, sharedSubject);
            finish();
        });
        errBtns.addView(errOpenApp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        errorBox.addView(errBtns, ebsLp);
        sheet.addView(errorBox, ebLp);

        // Resolved Quality Container (Strictly hidden until options resolve)
        resolvedContainer = new LinearLayout(this);
        resolvedContainer.setOrientation(LinearLayout.VERTICAL);
        resolvedContainer.setVisibility(View.GONE);

        // Mode toggle
        modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setBackground(roundRect(cardColor, borderColor, dp(1), 14));
        modeRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        mrLp.bottomMargin = dp(10);

        tabVideoBtn = new TextView(this);
        tabVideoBtn.setText(isAr ? "فيديو MP4" : "Video MP4");
        tabVideoBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tabVideoBtn.setTypeface(null, Typeface.BOLD);
        tabVideoBtn.setGravity(Gravity.CENTER);
        tabVideoBtn.setPadding(dp(10), dp(9), dp(10), dp(9));
        tabVideoBtn.setOnClickListener(v -> {
            if (!videoOptions.isEmpty()) {
                currentModeAudio = false;
                selectedIndex = 0;
                renderOptions();
            }
        });
        modeRow.addView(tabVideoBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tabAudioBtn = new TextView(this);
        tabAudioBtn.setText(isAr ? "صوت فقط" : "Audio Only");
        tabAudioBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tabAudioBtn.setTypeface(null, Typeface.BOLD);
        tabAudioBtn.setGravity(Gravity.CENTER);
        tabAudioBtn.setPadding(dp(10), dp(9), dp(10), dp(9));
        tabAudioBtn.setOnClickListener(v -> {
            if (!audioOptions.isEmpty()) {
                currentModeAudio = true;
                selectedIndex = 0;
                renderOptions();
            }
        });
        modeRow.addView(tabAudioBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        resolvedContainer.addView(modeRow, mrLp);

        // Rectangular quality stack (compact up to 220dp)
        ScrollView sv = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = dp(220);
                int clampedH = MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST);
                super.onMeasure(widthMeasureSpec, clampedH);
            }
        };
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        svLp.bottomMargin = dp(10);
        optionsListContainer = new LinearLayout(this);
        optionsListContainer.setOrientation(LinearLayout.VERTICAL);
        sv.addView(optionsListContainer);
        resolvedContainer.addView(sv, svLp);

        // Selected summary line
        summaryView = new TextView(this);
        summaryView.setTextColor(textMuted);
        summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        summaryView.setTypeface(null, Typeface.BOLD);
        summaryView.setGravity(Gravity.CENTER);
        summaryView.setPadding(dp(10), dp(7), dp(10), dp(7));
        summaryView.setBackground(roundRect(cardColor, borderColor, dp(1), 10));
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        sumLp.bottomMargin = dp(10);
        resolvedContainer.addView(summaryView, sumLp);

        // Primary download button
        primaryDlBtn = new TextView(this);
        primaryDlBtn.setTextColor(Color.WHITE);
        primaryDlBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        primaryDlBtn.setTypeface(null, Typeface.BOLD);
        primaryDlBtn.setGravity(Gravity.CENTER);
        primaryDlBtn.setBackground(roundRect(accentColor, 0, 0, 14));
        primaryDlBtn.setPadding(dp(14), dp(13), dp(14), dp(13));
        primaryDlBtn.setOnClickListener(v -> triggerDownload(false));
        LinearLayout.LayoutParams pdLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        pdLp.bottomMargin = dp(8);
        resolvedContainer.addView(primaryDlBtn, pdLp);

        // Secondary buttons row: Add to Queue + Open in App
        LinearLayout secRow = new LinearLayout(this);
        secRow.setOrientation(LinearLayout.HORIZONTAL);

        queueBtn = new TextView(this);
        queueBtn.setText(isAr ? "إضافة للقائمة" : "Add to Queue");
        queueBtn.setTextColor(textPrimary);
        queueBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        queueBtn.setTypeface(null, Typeface.BOLD);
        queueBtn.setGravity(Gravity.CENTER);
        queueBtn.setBackground(roundRect(cardColor, borderColor, dp(1), 12));
        queueBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        queueBtn.setOnClickListener(v -> triggerDownload(true));
        LinearLayout.LayoutParams qbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isAr) qbLp.leftMargin = dp(8); else qbLp.rightMargin = dp(8);
        secRow.addView(queueBtn, qbLp);

        openAppBtn = new TextView(this);
        openAppBtn.setText(isAr ? "فتح في التطبيق" : "Open in App");
        openAppBtn.setTextColor(textPrimary);
        openAppBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        openAppBtn.setTypeface(null, Typeface.BOLD);
        openAppBtn.setGravity(Gravity.CENTER);
        openAppBtn.setBackground(roundRect(cardColor, borderColor, dp(1), 12));
        openAppBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        openAppBtn.setOnClickListener(v -> {
            TanzeelatiMediaPlugin.openInMainAppFromPopup(this, sharedUrl, sharedSubject);
            finish();
        });
        secRow.addView(openAppBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        resolvedContainer.addView(secRow, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        sheet.addView(resolvedContainer, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        setContentView(root);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) {
            finish();
            return;
        }
        String rawText = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (rawText == null || rawText.trim().isEmpty()) {
            CharSequence cs = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (cs != null) rawText = cs.toString();
        }
        String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        if (subject == null) subject = intent.getStringExtra(Intent.EXTRA_TITLE);
        sharedSubject = subject != null ? subject.trim() : "";

        String extracted = TanzeelatiMediaPlugin.extractUrlFromSharedText(rawText);
        if (extracted == null || extracted.trim().isEmpty()) {
            TanzeelatiMediaPlugin.openInMainAppFromPopup(this, null, null);
            finish();
            return;
        }

        sharedUrl = extracted.trim();
        try {
            Uri u = Uri.parse(sharedUrl);
            String host = u.getHost();
            urlHostView.setText(host != null ? host.replaceFirst("^www\\.", "") : sharedUrl);
        } catch (Exception ignored) {
            urlHostView.setText(sharedUrl);
        }

        resolveCurrentUrl();
    }

    private void resolveCurrentUrl() {
        if (sharedUrl.isEmpty()) return;
        final int epoch = ++resolveEpoch;
        videoOptions.clear();
        audioOptions.clear();
        selectedIndex = 0;

        metaCard.setVisibility(View.GONE);
        errorBox.setVisibility(View.GONE);
        resolvedContainer.setVisibility(View.GONE);
        loadingBox.setVisibility(View.VISIBLE);

        final String urlToResolve = sharedUrl;
        bgExecutor.execute(() -> {
            try {
                JSObject info = TanzeelatiMediaPlugin.resolveMediaStandalone(getApplicationContext(), urlToResolve);
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed() || epoch != resolveEpoch) return;
                    loadingBox.setVisibility(View.GONE);
                    if (info == null) {
                        showError(isAr ? "تعذر قراءة خيارات التحميل من هذا الرابط." : "Could not load download options for this link.");
                        return;
                    }
                    applyResolvedMedia(info);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed() || epoch != resolveEpoch) return;
                    loadingBox.setVisibility(View.GONE);
                    showError(isAr ? "تعذر استخراج الجودات من الرابط. تأكد من الاتصال أو افتح التطبيق." : "Could not fetch qualities. Check your connection or open the app.");
                });
            }
        });
    }

    private void showError(String msg) {
        resolvedContainer.setVisibility(View.GONE);
        errorMsgView.setText(msg);
        errorBox.setVisibility(View.VISIBLE);
    }

    private void applyResolvedMedia(JSObject info) {
        mediaTitle = info.optString("title", sharedSubject.isEmpty() ? "Media" : sharedSubject);
        mediaPlatform = isAr ? info.optString("platformAr", "الإنترنت") : info.optString("platformEn", "Web");
        mediaDuration = info.optString("duration", "");
        mediaThumb = info.optString("thumbnail", "");
        fallbackVideoUrl = info.optString("fallbackStreamUrl", "");
        fallbackAudioUrl = info.optString("fallbackAudioUrl", "");

        videoOptions.clear();
        audioOptions.clear();

        try {
            Object rawV = info.get("videoOptions");
            if (rawV instanceof JSArray) {
                JSArray arr = (JSArray) rawV;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    OptionItem item = new OptionItem();
                    item.key = o.optString("key", "best");
                    item.label = isAr ? o.optString("labelAr", item.key) : o.optString("labelEn", item.key);
                    item.desc = isAr ? o.optString("descAr", "") : o.optString("descEn", "");
                    item.sizeText = o.optString("sizeText", "—");
                    item.directUrl = o.optString("directUrl", "");
                    item.audioUrl = o.optString("audioUrl", "");
                    item.userAgent = o.optString("userAgent", "");
                    item.isAudio = false;
                    videoOptions.add(item);
                }
            }
        } catch (Exception ignored) {}

        try {
            Object rawA = info.get("audioOptions");
            if (rawA instanceof JSArray) {
                JSArray arr = (JSArray) rawA;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    OptionItem item = new OptionItem();
                    item.key = o.optString("key", "mp3-192");
                    item.label = isAr ? o.optString("labelAr", item.key) : o.optString("labelEn", item.key);
                    item.desc = isAr ? o.optString("descAr", "") : o.optString("descEn", "");
                    item.sizeText = o.optString("sizeText", "—");
                    item.directUrl = o.optString("directUrl", "");
                    item.audioUrl = "";
                    item.userAgent = o.optString("userAgent", "");
                    item.isAudio = true;
                    audioOptions.add(item);
                }
            }
        } catch (Exception ignored) {}

        if (videoOptions.isEmpty() && audioOptions.isEmpty()) {
            showError(isAr ? "لا توجد صيغ قابلة للتحميل لهذا الرابط." : "No downloadable streams found for this link.");
            return;
        }

        titleView.setText(mediaTitle);
        String sub = mediaPlatform;
        if (!mediaDuration.isEmpty()) sub += " · " + mediaDuration;
        subMetaView.setText(sub);
        metaCard.setVisibility(View.VISIBLE);

        if (!mediaThumb.isEmpty()) {
            final String thumbToLoad = mediaThumb;
            bgExecutor.execute(() -> {
                Bitmap bmp = fetchThumbBitmap(thumbToLoad);
                if (bmp != null) {
                    mainHandler.post(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            thumbView.setImageBitmap(bmp);
                        }
                    });
                }
            });
        }

        currentModeAudio = videoOptions.isEmpty();
        selectedIndex = 0;

        tabVideoBtn.setVisibility(videoOptions.isEmpty() ? View.GONE : View.VISIBLE);
        tabAudioBtn.setVisibility(audioOptions.isEmpty() ? View.GONE : View.VISIBLE);
        modeRow.setVisibility((!videoOptions.isEmpty() && !audioOptions.isEmpty()) ? View.VISIBLE : View.GONE);

        resolvedContainer.setVisibility(View.VISIBLE);
        renderOptions();
    }

    private Bitmap fetchThumbBitmap(String thumbUrl) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(thumbUrl).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                try (InputStream is = conn.getInputStream()) {
                    return BitmapFactory.decodeStream(is);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return null;
    }

    private List<OptionItem> currentList() {
        return currentModeAudio ? audioOptions : videoOptions;
    }

    private void renderOptions() {
        List<OptionItem> list = currentList();
        if (list.isEmpty()) return;
        if (selectedIndex < 0 || selectedIndex >= list.size()) {
            selectedIndex = 0;
        }

        tabVideoBtn.setBackground(currentModeAudio ? null : roundRect(accentColor, 0, 0, 10));
        tabVideoBtn.setTextColor(currentModeAudio ? textMuted : Color.WHITE);
        tabAudioBtn.setBackground(currentModeAudio ? roundRect(accentColor, 0, 0, 10) : null);
        tabAudioBtn.setTextColor(currentModeAudio ? Color.WHITE : textMuted);

        optionsListContainer.removeAllViews();
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            OptionItem item = list.get(i);
            boolean active = (i == selectedIndex);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(roundRect(
                active ? accentTintColor : cardColor,
                active ? accentColor : borderColor,
                dp(active ? 2 : 1),
                12
            ));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) rLp.topMargin = dp(7);

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            TextView lbl = new TextView(this);
            lbl.setText(item.label);
            lbl.setTextColor(textPrimary);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            lbl.setTypeface(null, Typeface.BOLD);
            textCol.addView(lbl);

            if (!item.desc.isEmpty()) {
                TextView desc = new TextView(this);
                desc.setText(item.desc);
                desc.setTextColor(textMuted);
                desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                textCol.addView(desc);
            }
            row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView sizeBadge = new TextView(this);
            sizeBadge.setText(item.sizeText != null && !item.sizeText.isEmpty() ? item.sizeText : "—");
            sizeBadge.setTextColor(active ? accentColor : textPrimary);
            sizeBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sizeBadge.setTypeface(null, Typeface.BOLD);
            sizeBadge.setPadding(dp(9), dp(4), dp(9), dp(4));
            sizeBadge.setBackground(roundRect(
                active ? (isDark ? 0xFF0F172A : 0xFFFFFFFF) : (isDark ? 0x22FFFFFF : 0x110F172A),
                active ? accentColor : borderColor,
                dp(1),
                8
            ));
            row.addView(sizeBadge);

            row.setOnClickListener(v -> {
                selectedIndex = idx;
                renderOptions();
            });
            optionsListContainer.addView(row, rLp);
        }

        OptionItem sel = list.get(selectedIndex);
        String sizeDisplay = (sel.sizeText != null && !sel.sizeText.isEmpty() && !"—".equals(sel.sizeText))
            ? sel.sizeText
            : (isAr ? "تلقائي" : "Auto");
        String formatTag = currentModeAudio
            ? (sel.key.toUpperCase(Locale.US).startsWith("MP3") ? "MP3" : sel.key.toUpperCase(Locale.US))
            : "MP4";
        summaryView.setText((isAr ? "المحدد: " : "Selected: ") + formatTag + " · " + sel.label + " · " + sizeDisplay);

        String dlText = isAr ? "تحميل الآن" : "Download Now";
        if (sel.sizeText != null && !sel.sizeText.isEmpty() && !"—".equals(sel.sizeText)) {
            dlText += " · " + sel.sizeText;
        }
        primaryDlBtn.setText(dlText);
    }

    private void triggerDownload(boolean asQueue) {
        List<OptionItem> list = currentList();
        if (list.isEmpty()) return;
        pendingQueueFlag = asQueue;

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_NOTIF_PERM);
            return;
        }
        commitBackgroundEnqueue();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF_PERM) {
            commitBackgroundEnqueue();
        }
    }

    private void commitBackgroundEnqueue() {
        List<OptionItem> list = currentList();
        if (list.isEmpty()) {
            finish();
            return;
        }
        OptionItem sel = list.get(Math.max(0, Math.min(selectedIndex, list.size() - 1)));
        String safeTitle = mediaTitle != null && !mediaTitle.trim().isEmpty()
            ? mediaTitle.trim().replaceAll("[\\\\/:*?\"<>|]+", "_").trim()
            : ("tanzeelati_" + System.currentTimeMillis());
        if (safeTitle.length() > 72) {
            safeTitle = safeTitle.substring(0, 72);
        }

        String ext = ".mp4";
        String mime = "video/mp4";
        if (sel.isAudio) {
            if ("m4a".equalsIgnoreCase(sel.key)) {
                ext = ".m4a";
                mime = "audio/mp4";
            } else if ("opus".equalsIgnoreCase(sel.key)) {
                ext = ".opus";
                mime = "audio/ogg";
            } else {
                ext = ".mp3";
                mime = "audio/mpeg";
            }
        }
        String filename = safeTitle + ext;

        String videoUrl = sel.isAudio ? "" : (sel.directUrl != null && !sel.directUrl.isEmpty() ? sel.directUrl : fallbackVideoUrl);
        String audioUrl = sel.isAudio
            ? (sel.directUrl != null && !sel.directUrl.isEmpty() ? sel.directUrl : fallbackAudioUrl)
            : sel.audioUrl;
        String fallback = sel.isAudio ? fallbackAudioUrl : fallbackVideoUrl;

        int queuePos = TanzeelatiMediaPlugin.enqueueBackgroundShareDownload(
            getApplicationContext(),
            sharedUrl,
            mediaTitle,
            mediaThumb,
            mediaPlatform,
            videoUrl,
            audioUrl,
            sel.userAgent,
            sel.key,
            sel.sizeText,
            filename,
            mime,
            fallback,
            sel.isAudio
        );

        String toastMsg;
        if (queuePos > 1 || pendingQueueFlag) {
            toastMsg = isAr
                ? ("أضيف لقائمة التنزيل في الخلفية (#" + queuePos + ")")
                : ("Added to background download queue (#" + queuePos + ")");
        } else {
            toastMsg = isAr
                ? "بدأ التحميل في الخلفية في التنزيلات"
                : "Download started in background";
        }
        Toast.makeText(getApplicationContext(), toastMsg, Toast.LENGTH_SHORT).show();
        finish();
    }
}
