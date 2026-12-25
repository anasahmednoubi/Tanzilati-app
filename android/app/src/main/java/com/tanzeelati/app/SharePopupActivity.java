package com.tanzeelati.app;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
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
import android.view.animation.DecelerateInterpolator;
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
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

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
    private static final String PREF_NAME = "tanzeelati_prefs";
    private static final String PREF_LAST_VIDEO_Q = "last_video_q";
    private static final String PREF_LAST_AUDIO_Q = "last_audio_q";

    private static final class OptionItem {
        String key;
        String label;
        String desc;
        String sizeText;
        String directUrl;
        String audioUrl;
        String userAgent;
        boolean isAudio;
        boolean isImage;
        boolean isSaveAll;
    }

    private static final class CarouselEntry {
        String type;
        String directUrl;
        String userAgent;
        String sizeText;
    }

    private enum IconKind {
        CLOSE,
        DOWNLOAD,
        QUEUE,
        OPEN_APP,
        VIDEO,
        AUDIO,
        IMAGE,
        CHECK,
        REFRESH,
        ALERT
    }

    /**
     * Crisp vector icon renderer drawn in normalized 24x24 coordinates
     * matching the in-app Lucide stroke aesthetic at every display density.
     */
    private static final class VectorIconView extends View {
        private final IconKind kind;
        private int tintColor;
        private float strokeWeight;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();

        VectorIconView(Context ctx, IconKind kind, int color, float strokeWeight) {
            super(ctx);
            this.kind = kind;
            this.tintColor = color;
            this.strokeWeight = strokeWeight;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            fillPaint.setStyle(Paint.Style.FILL);
        }

        void setTintColor(int color) {
            if (this.tintColor != color) {
                this.tintColor = color;
                invalidate();
            }
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            canvas.save();
            canvas.scale(w / 24f, h / 24f);
            strokePaint.setColor(tintColor);
            strokePaint.setStrokeWidth(strokeWeight);
            fillPaint.setColor(tintColor);

            switch (kind) {
                case CLOSE: {
                    canvas.drawLine(6f, 6f, 18f, 18f, strokePaint);
                    canvas.drawLine(18f, 6f, 6f, 18f, strokePaint);
                    break;
                }
                case DOWNLOAD: {
                    canvas.drawLine(12f, 4f, 12f, 15f, strokePaint);
                    path.reset();
                    path.moveTo(7f, 11f);
                    path.lineTo(12f, 16f);
                    path.lineTo(17f, 11f);
                    canvas.drawPath(path, strokePaint);
                    canvas.drawLine(5f, 20f, 19f, 20f, strokePaint);
                    break;
                }
                case QUEUE: {
                    canvas.drawLine(3f, 6f, 14f, 6f, strokePaint);
                    canvas.drawLine(3f, 12f, 12f, 12f, strokePaint);
                    canvas.drawLine(3f, 18f, 10f, 18f, strokePaint);
                    canvas.drawLine(18f, 12f, 18f, 19f, strokePaint);
                    canvas.drawLine(14.5f, 15.5f, 21.5f, 15.5f, strokePaint);
                    break;
                }
                case OPEN_APP: {
                    path.reset();
                    path.moveTo(15f, 3f);
                    path.lineTo(21f, 3f);
                    path.lineTo(21f, 9f);
                    canvas.drawPath(path, strokePaint);
                    canvas.drawLine(10f, 14f, 21f, 3f, strokePaint);
                    path.reset();
                    path.moveTo(18f, 13f);
                    path.lineTo(18f, 19f);
                    path.quadTo(18f, 21f, 16f, 21f);
                    path.lineTo(5f, 21f);
                    path.quadTo(3f, 21f, 3f, 19f);
                    path.lineTo(3f, 8f);
                    path.quadTo(3f, 6f, 5f, 6f);
                    path.lineTo(11f, 6f);
                    canvas.drawPath(path, strokePaint);
                    break;
                }
                case VIDEO: {
                    rect.set(2.5f, 4.5f, 21.5f, 19.5f);
                    canvas.drawRoundRect(rect, 3f, 3f, strokePaint);
                    path.reset();
                    path.moveTo(10f, 9f);
                    path.lineTo(15.5f, 12f);
                    path.lineTo(10f, 15f);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    break;
                }
                case AUDIO: {
                    path.reset();
                    path.moveTo(9f, 17.5f);
                    path.lineTo(9f, 6f);
                    path.lineTo(19f, 4.2f);
                    path.lineTo(19f, 15.5f);
                    canvas.drawPath(path, strokePaint);
                    canvas.drawCircle(6.5f, 17.5f, 2.5f, strokePaint);
                    canvas.drawCircle(16.5f, 15.5f, 2.5f, strokePaint);
                    break;
                }
                case IMAGE: {
                    rect.set(3f, 4f, 21f, 20f);
                    canvas.drawRoundRect(rect, 2.5f, 2.5f, strokePaint);
                    canvas.drawCircle(8.5f, 9f, 1.5f, fillPaint);
                    path.reset();
                    path.moveTo(21f, 15f);
                    path.lineTo(16f, 10f);
                    path.lineTo(6f, 20f);
                    canvas.drawPath(path, strokePaint);
                    break;
                }
                case CHECK: {
                    path.reset();
                    path.moveTo(5.5f, 12.5f);
                    path.lineTo(10f, 17f);
                    path.lineTo(18.5f, 7.5f);
                    canvas.drawPath(path, strokePaint);
                    break;
                }
                case REFRESH: {
                    rect.set(3.5f, 3.5f, 20.5f, 20.5f);
                    canvas.drawArc(rect, -45f, 285f, false, strokePaint);
                    path.reset();
                    path.moveTo(20.5f, 4f);
                    path.lineTo(20.5f, 9.5f);
                    path.lineTo(15f, 9.5f);
                    canvas.drawPath(path, strokePaint);
                    break;
                }
                case ALERT: {
                    canvas.drawCircle(12f, 12f, 9f, strokePaint);
                    canvas.drawLine(12f, 8f, 12f, 13f, strokePaint);
                    canvas.drawCircle(12f, 16.4f, 1.15f, fillPaint);
                    break;
                }
            }
            canvas.restore();
        }
    }

    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private boolean isAr = true;
    private boolean isDark = true;
    private int accentColor = 0xFF059669;
    private int accentHighlightColor = 0xFF17A478;
    private int accentTintColor = 0x28059669;
    private int bgColor;
    private int surfaceColor;
    private int trackColor;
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
    private final List<OptionItem> imageOptions = new ArrayList<>();
    private final List<CarouselEntry> mediaItems = new ArrayList<>();
    private String currentMode = "video";
    private int selectedIndex = 0;
    private int resolveEpoch = 0;
    private boolean pendingQueueFlag = false;

    private LinearLayout sheet;
    private TextView urlHostView;
    private LinearLayout metaCard;
    private FrameLayout thumbBox;
    private ImageView thumbView;
    private VectorIconView thumbPlaceholderIcon;
    private TextView titleView;
    private TextView subMetaView;
    private TextView urlCaptionView;

    private LinearLayout loadingBox;
    private LinearLayout errorBox;
    private TextView errorMsgView;

    private LinearLayout resolvedContainer;
    private LinearLayout modeRow;
    private LinearLayout tabVideoBtn;
    private VectorIconView tabVideoIcon;
    private TextView tabVideoTxt;
    private LinearLayout tabAudioBtn;
    private VectorIconView tabAudioIcon;
    private TextView tabAudioTxt;
    private LinearLayout tabImageBtn;
    private VectorIconView tabImageIcon;
    private TextView tabImageTxt;
    private LinearLayout optionsListContainer;
    private LinearLayout summaryRow;
    private VectorIconView summaryIcon;
    private TextView summaryView;
    private LinearLayout primaryDlBtn;
    private TextView primarySizeBadge;
    private FrameLayout queueBtn;
    private FrameLayout openAppBtn;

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

    private int blendColors(int base, int overlay, float ratio) {
        int r = Math.round(Color.red(base) * (1f - ratio) + Color.red(overlay) * ratio);
        int g = Math.round(Color.green(base) * (1f - ratio) + Color.green(overlay) * ratio);
        int b = Math.round(Color.blue(base) * (1f - ratio) + Color.blue(overlay) * ratio);
        return Color.rgb(r, g, b);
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

        // Exact Tanzeelati surface & line palette from src/index.css
        bgColor = isDark ? 0xFF16141D : 0xFFF6F4FB;
        surfaceColor = isDark ? 0xFF201D2B : 0xFFFFFFFF;
        trackColor = isDark ? 0xFF342F45 : 0xFFE9E5F2;
        borderColor = isDark ? 0xFF342F45 : 0xFFE3DFEE;
        textPrimary = isDark ? 0xFFF1EFF7 : 0xFF1D1B24;
        textMuted = isDark ? 0xFFA6A1B8 : 0xFF6B6778;

        int baseAccent;
        if ("blue".equals(acc)) {
            baseAccent = 0xFF2563EB;
        } else if ("violet".equals(acc) || "purple".equals(acc)) {
            baseAccent = 0xFF7C3AED;
        } else if ("orange".equals(acc) || "amber".equals(acc)) {
            baseAccent = 0xFFEA580C;
        } else if ("pink".equals(acc) || "rose".equals(acc)) {
            baseAccent = 0xFFDB2777;
        } else {
            baseAccent = 0xFF059669;
        }

        accentColor = isDark ? blendColors(baseAccent, Color.WHITE, 0.22f) : baseAccent;
        accentHighlightColor = blendColors(accentColor, Color.WHITE, 0.14f);
        accentTintColor = blendColors(surfaceColor, baseAccent, isDark ? 0.24f : 0.14f);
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

    private GradientDrawable accentButtonBg(int radiusDp) {
        GradientDrawable gd = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[] { accentHighlightColor, accentColor }
        );
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private FrameLayout makeSquareIconBtn(IconKind icon, int iconColor, int bgColor, int strokeCol, int sizeDp, int radiusDp, String desc) {
        FrameLayout btn = new FrameLayout(this);
        btn.setBackground(roundRect(bgColor, strokeCol, strokeCol != 0 ? dp(1) : 0, radiusDp));
        btn.setContentDescription(desc);
        btn.setClickable(true);
        btn.setFocusable(true);
        VectorIconView iv = new VectorIconView(this, icon, iconColor, 2.2f);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER);
        btn.addView(iv, ivLp);
        btn.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return btn;
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x88090710);
        root.setLayoutDirection(isAr ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        root.setOnClickListener(v -> finish());

        sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(surfaceColor);
        float r = dp(26);
        sheetBg.setCornerRadii(new float[] { r, r, r, r, 0f, 0f, 0f, 0f });
        sheetBg.setStroke(dp(1), borderColor);
        sheet.setBackground(sheetBg);
        final int padH = dp(18);
        final int padTop = dp(12);
        final int basePadBottom = dp(22);
        sheet.setPadding(padH, padTop, padH, basePadBottom);
        sheet.setClickable(true);

        ViewCompat.setOnApplyWindowInsetsListener(sheet, (v, insets) -> {
            int navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            v.setPadding(padH, padTop, padH, basePadBottom + navBottom);
            return insets;
        });

        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
        );
        int maxSheetWidth = dp(560);
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        if (screenWidth > maxSheetWidth) {
            sheetLp.width = maxSheetWidth;
        }
        root.addView(sheet, sheetLp);

        // Drag handle (.sheet-handle replica)
        View handle = new View(this);
        handle.setBackground(roundRect(borderColor, 0, 0, 4));
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        sheet.addView(handle, handleLp);

        // Unified Header (.sheet-head replica with brand badge + kicker + icon-only Close button)
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        headerLp.bottomMargin = dp(14);

        FrameLayout brandBadge = new FrameLayout(this);
        brandBadge.setBackground(roundRect(accentTintColor, blendColors(borderColor, accentColor, 0.25f), dp(1), 12));
        VectorIconView brandIco = new VectorIconView(this, IconKind.DOWNLOAD, accentColor, 2.3f);
        brandBadge.addView(brandIco, new FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER));
        LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        if (isAr) bbLp.leftMargin = dp(11); else bbLp.rightMargin = dp(11);
        header.addView(brandBadge, bbLp);

        LinearLayout headerTexts = new LinearLayout(this);
        headerTexts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        urlHostView = new TextView(this);
        urlHostView.setTextColor(accentColor);
        urlHostView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        urlHostView.setTypeface(null, Typeface.BOLD);
        urlHostView.setSingleLine(true);
        urlHostView.setEllipsize(TextUtils.TruncateAt.END);
        headerTexts.addView(urlHostView);

        TextView appTitle = new TextView(this);
        appTitle.setText(isAr ? "رابط مشترك للتحميل" : "Shared Media Link");
        appTitle.setTextColor(textPrimary);
        appTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        appTitle.setTypeface(null, Typeface.BOLD);
        appTitle.setSingleLine(true);
        appTitle.setEllipsize(TextUtils.TruncateAt.END);
        headerTexts.addView(appTitle);
        header.addView(headerTexts, htLp);

        FrameLayout closeBtn = makeSquareIconBtn(
            IconKind.CLOSE,
            textPrimary,
            trackColor,
            borderColor,
            40,
            12,
            isAr ? "إغلاق" : "Close"
        );
        if (isAr) ((LinearLayout.LayoutParams) closeBtn.getLayoutParams()).rightMargin = dp(10);
        else ((LinearLayout.LayoutParams) closeBtn.getLayoutParams()).leftMargin = dp(10);
        closeBtn.setOnClickListener(v -> finish());
        header.addView(closeBtn);
        sheet.addView(header, headerLp);

        // Flat Media Preview Block (matches .sheet-pv-wrap without nested card clutter)
        metaCard = new LinearLayout(this);
        metaCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        metaLp.bottomMargin = dp(12);
        metaCard.setVisibility(View.GONE);

        LinearLayout metaTopRow = new LinearLayout(this);
        metaTopRow.setOrientation(LinearLayout.HORIZONTAL);
        metaTopRow.setGravity(Gravity.CENTER_VERTICAL);

        thumbBox = new FrameLayout(this);
        thumbBox.setBackground(roundRect(bgColor, borderColor, dp(1), 12));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            thumbBox.setClipToOutline(true);
        }
        thumbPlaceholderIcon = new VectorIconView(this, IconKind.VIDEO, accentColor, 2.0f);
        thumbBox.addView(thumbPlaceholderIcon, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        thumbView = new ImageView(this);
        thumbView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbBox.addView(thumbView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));
        LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(dp(84), dp(54));
        if (isAr) thumbLp.leftMargin = dp(12); else thumbLp.rightMargin = dp(12);
        metaTopRow.addView(thumbBox, thumbLp);

        LinearLayout metaCol = new LinearLayout(this);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        titleView = new TextView(this);
        titleView.setTextColor(textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        titleView.setTypeface(null, Typeface.BOLD);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        metaCol.addView(titleView);

        subMetaView = new TextView(this);
        subMetaView.setTextColor(textMuted);
        subMetaView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        smLp.topMargin = dp(3);
        metaCol.addView(subMetaView, smLp);
        metaTopRow.addView(metaCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metaCard.addView(metaTopRow);

        urlCaptionView = new TextView(this);
        urlCaptionView.setTextColor(textMuted);
        urlCaptionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        urlCaptionView.setSingleLine(true);
        urlCaptionView.setEllipsize(TextUtils.TruncateAt.END);
        urlCaptionView.setTextDirection(View.TEXT_DIRECTION_LTR);
        urlCaptionView.setPadding(dp(11), dp(8), dp(11), dp(8));
        urlCaptionView.setBackground(roundRect(bgColor, borderColor, dp(1), 11));
        LinearLayout.LayoutParams urlCapLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        urlCapLp.topMargin = dp(10);
        metaCard.addView(urlCaptionView, urlCapLp);

        sheet.addView(metaCard, metaLp);

        // Loading box
        loadingBox = new LinearLayout(this);
        loadingBox.setOrientation(LinearLayout.HORIZONTAL);
        loadingBox.setGravity(Gravity.CENTER_VERTICAL);
        loadingBox.setBackground(roundRect(bgColor, borderColor, dp(1), 16));
        loadingBox.setPadding(dp(14), dp(16), dp(14), dp(16));
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lbLp.bottomMargin = dp(8);

        ProgressBar pb = new ProgressBar(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            pb.setIndeterminateTintList(ColorStateList.valueOf(accentColor));
        }
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        if (isAr) pbLp.leftMargin = dp(12); else pbLp.rightMargin = dp(12);
        loadingBox.addView(pb, pbLp);

        TextView loadTxt = new TextView(this);
        loadTxt.setText(isAr ? "جاري فحص الرابط وجلب خيارات الجودة والأحجام…" : "Inspecting link & fetching quality sizes…");
        loadTxt.setTextColor(textPrimary);
        loadTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        loadingBox.addView(loadTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(loadingBox, lbLp);

        // Error box (soft rose tint matching .sync-err-box)
        errorBox = new LinearLayout(this);
        errorBox.setOrientation(LinearLayout.VERTICAL);
        errorBox.setBackground(roundRect(isDark ? 0x24EF4444 : 0x16EF4444, 0x4CEF4444, dp(1), 16));
        errorBox.setPadding(dp(14), dp(14), dp(14), dp(14));
        errorBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ebLp.bottomMargin = dp(6);

        LinearLayout errMsgRow = new LinearLayout(this);
        errMsgRow.setOrientation(LinearLayout.HORIZONTAL);
        errMsgRow.setGravity(Gravity.CENTER_VERTICAL);
        VectorIconView errIcon = new VectorIconView(this, IconKind.ALERT, 0xFFEF4444, 2.2f);
        LinearLayout.LayoutParams eiLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        if (isAr) eiLp.leftMargin = dp(10); else eiLp.rightMargin = dp(10);
        errMsgRow.addView(errIcon, eiLp);

        errorMsgView = new TextView(this);
        errorMsgView.setTextColor(textPrimary);
        errorMsgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        errMsgRow.addView(errorMsgView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        errorBox.addView(errMsgRow);

        LinearLayout errBtns = new LinearLayout(this);
        errBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ebsLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ebsLp.topMargin = dp(12);

        FrameLayout retryBtn = new FrameLayout(this);
        retryBtn.setBackground(accentButtonBg(14));
        retryBtn.setContentDescription(isAr ? "إعادة المحاولة" : "Retry");
        retryBtn.setClickable(true);
        retryBtn.setFocusable(true);
        retryBtn.addView(new VectorIconView(this, IconKind.REFRESH, Color.WHITE, 2.2f), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        retryBtn.setOnClickListener(v -> resolveCurrentUrl());
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        if (isAr) rbLp.leftMargin = dp(8); else rbLp.rightMargin = dp(8);
        errBtns.addView(retryBtn, rbLp);

        FrameLayout errOpenApp = makeSquareIconBtn(
            IconKind.OPEN_APP,
            textPrimary,
            trackColor,
            borderColor,
            46,
            14,
            isAr ? "فتح في التطبيق" : "Open in App"
        );
        errOpenApp.setOnClickListener(v -> {
            TanzeelatiMediaPlugin.openInMainAppFromPopup(this, sharedUrl, sharedSubject);
            finish();
        });
        errBtns.addView(errOpenApp);
        errorBox.addView(errBtns, ebsLp);
        sheet.addView(errorBox, ebLp);

        // Resolved Quality Container (strictly hidden until streams resolve)
        resolvedContainer = new LinearLayout(this);
        resolvedContainer.setOrientation(LinearLayout.VERTICAL);
        resolvedContainer.setVisibility(View.GONE);

        // Hairline card separator (.dl-card-sep)
        View sep = new View(this);
        sep.setBackgroundColor(borderColor);
        LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(1)
        );
        sepLp.bottomMargin = dp(12);
        resolvedContainer.addView(sep, sepLp);

        // Segmented Video/Audio switcher (.mt replica)
        modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setBackground(roundRect(trackColor, borderColor, dp(1), 14));
        modeRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        mrLp.bottomMargin = dp(12);

        tabVideoBtn = new LinearLayout(this);
        tabVideoBtn.setOrientation(LinearLayout.HORIZONTAL);
        tabVideoBtn.setGravity(Gravity.CENTER);
        tabVideoBtn.setPadding(dp(8), dp(9), dp(8), dp(9));
        tabVideoIcon = new VectorIconView(this, IconKind.VIDEO, Color.WHITE, 2.2f);
        LinearLayout.LayoutParams tvILp = new LinearLayout.LayoutParams(dp(16), dp(16));
        if (isAr) tvILp.leftMargin = dp(6); else tvILp.rightMargin = dp(6);
        tabVideoBtn.addView(tabVideoIcon, tvILp);
        tabVideoTxt = new TextView(this);
        tabVideoTxt.setText(isAr ? "فيديو" : "Video");
        tabVideoTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tabVideoTxt.setTypeface(null, Typeface.BOLD);
        tabVideoBtn.addView(tabVideoTxt);
        tabVideoBtn.setOnClickListener(v -> {
            if (!videoOptions.isEmpty()) {
                currentMode = "video";
                selectedIndex = findPreferredOptionIndex(videoOptions, "video");
                renderOptions();
            }
        });
        modeRow.addView(tabVideoBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tabAudioBtn = new LinearLayout(this);
        tabAudioBtn.setOrientation(LinearLayout.HORIZONTAL);
        tabAudioBtn.setGravity(Gravity.CENTER);
        tabAudioBtn.setPadding(dp(8), dp(9), dp(8), dp(9));
        tabAudioIcon = new VectorIconView(this, IconKind.AUDIO, textMuted, 2.2f);
        LinearLayout.LayoutParams taILp = new LinearLayout.LayoutParams(dp(16), dp(16));
        if (isAr) taILp.leftMargin = dp(6); else taILp.rightMargin = dp(6);
        tabAudioBtn.addView(tabAudioIcon, taILp);
        tabAudioTxt = new TextView(this);
        tabAudioTxt.setText(isAr ? "صوت فقط" : "Audio Only");
        tabAudioTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tabAudioTxt.setTypeface(null, Typeface.BOLD);
        tabAudioBtn.addView(tabAudioTxt);
        tabAudioBtn.setOnClickListener(v -> {
            if (!audioOptions.isEmpty()) {
                currentMode = "audio";
                selectedIndex = findPreferredOptionIndex(audioOptions, "audio");
                renderOptions();
            }
        });
        modeRow.addView(tabAudioBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tabImageBtn = new LinearLayout(this);
        tabImageBtn.setOrientation(LinearLayout.HORIZONTAL);
        tabImageBtn.setGravity(Gravity.CENTER);
        tabImageBtn.setPadding(dp(8), dp(9), dp(8), dp(9));
        tabImageIcon = new VectorIconView(this, IconKind.IMAGE, textMuted, 2.2f);
        LinearLayout.LayoutParams tiILp = new LinearLayout.LayoutParams(dp(16), dp(16));
        if (isAr) tiILp.leftMargin = dp(6); else tiILp.rightMargin = dp(6);
        tabImageBtn.addView(tabImageIcon, tiILp);
        tabImageTxt = new TextView(this);
        tabImageTxt.setText(isAr ? "صور" : "Photos");
        tabImageTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tabImageTxt.setTypeface(null, Typeface.BOLD);
        tabImageBtn.addView(tabImageTxt);
        tabImageBtn.setOnClickListener(v -> {
            if (!imageOptions.isEmpty()) {
                currentMode = "image";
                selectedIndex = 0;
                renderOptions();
            }
        });
        modeRow.addView(tabImageBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        resolvedContainer.addView(modeRow, mrLp);

        // Rectangular quality stack (.q-rect-list replica, capped up to 225dp scrollable)
        ScrollView sv = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = dp(225);
                int clampedH = MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST);
                super.onMeasure(widthMeasureSpec, clampedH);
            }
        };
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        svLp.bottomMargin = dp(12);
        optionsListContainer = new LinearLayout(this);
        optionsListContainer.setOrientation(LinearLayout.VERTICAL);
        sv.addView(optionsListContainer);
        resolvedContainer.addView(sv, svLp);

        // Hairline summary row (.file-summary replica)
        View sumSep = new View(this);
        sumSep.setBackgroundColor(borderColor);
        resolvedContainer.addView(sumSep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        summaryRow = new LinearLayout(this);
        summaryRow.setOrientation(LinearLayout.HORIZONTAL);
        summaryRow.setGravity(Gravity.CENTER_VERTICAL);
        summaryRow.setPadding(dp(2), dp(10), dp(2), dp(12));
        summaryIcon = new VectorIconView(this, IconKind.VIDEO, accentColor, 2.2f);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(dp(16), dp(16));
        if (isAr) siLp.leftMargin = dp(8); else siLp.rightMargin = dp(8);
        summaryRow.addView(summaryIcon, siLp);

        summaryView = new TextView(this);
        summaryView.setTextColor(textMuted);
        summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        summaryView.setTypeface(null, Typeface.BOLD);
        summaryView.setSingleLine(true);
        summaryView.setEllipsize(TextUtils.TruncateAt.END);
        summaryRow.addView(summaryView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        resolvedContainer.addView(summaryRow);

        // Icon-First Horizontal Action Bar (.go-actions-row replica)
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);

        primaryDlBtn = new LinearLayout(this);
        primaryDlBtn.setOrientation(LinearLayout.HORIZONTAL);
        primaryDlBtn.setGravity(Gravity.CENTER);
        primaryDlBtn.setBackground(accentButtonBg(16));
        primaryDlBtn.setContentDescription(isAr ? "تحميل الآن" : "Download Now");
        primaryDlBtn.setClickable(true);
        primaryDlBtn.setFocusable(true);
        primaryDlBtn.setOnClickListener(v -> triggerDownload(false));

        VectorIconView dlIcon = new VectorIconView(this, IconKind.DOWNLOAD, Color.WHITE, 2.4f);
        primaryDlBtn.addView(dlIcon, new LinearLayout.LayoutParams(dp(22), dp(22)));

        primarySizeBadge = new TextView(this);
        primarySizeBadge.setTextColor(Color.WHITE);
        primarySizeBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        primarySizeBadge.setTypeface(null, Typeface.BOLD);
        primarySizeBadge.setTextDirection(View.TEXT_DIRECTION_LTR);
        primarySizeBadge.setPadding(dp(10), dp(3), dp(10), dp(3));
        primarySizeBadge.setBackground(roundRect(0x33FFFFFF, 0, 0, 9));
        LinearLayout.LayoutParams psLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        if (isAr) psLp.rightMargin = dp(8); else psLp.leftMargin = dp(8);
        primaryDlBtn.addView(primarySizeBadge, psLp);

        LinearLayout.LayoutParams pdLp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        if (isAr) pdLp.leftMargin = dp(8); else pdLp.rightMargin = dp(8);
        actionRow.addView(primaryDlBtn, pdLp);

        queueBtn = makeSquareIconBtn(
            IconKind.QUEUE,
            textPrimary,
            trackColor,
            borderColor,
            52,
            16,
            isAr ? "إضافة للقائمة" : "Add to Queue"
        );
        if (isAr) ((LinearLayout.LayoutParams) queueBtn.getLayoutParams()).leftMargin = dp(8);
        else ((LinearLayout.LayoutParams) queueBtn.getLayoutParams()).rightMargin = dp(8);
        queueBtn.setOnClickListener(v -> triggerDownload(true));
        actionRow.addView(queueBtn);

        openAppBtn = makeSquareIconBtn(
            IconKind.OPEN_APP,
            textPrimary,
            trackColor,
            borderColor,
            52,
            16,
            isAr ? "فتح في التطبيق" : "Open in App"
        );
        openAppBtn.setOnClickListener(v -> {
            TanzeelatiMediaPlugin.openInMainAppFromPopup(this, sharedUrl, sharedSubject);
            finish();
        });
        actionRow.addView(openAppBtn);

        resolvedContainer.addView(actionRow, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        sheet.addView(resolvedContainer, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        setContentView(root);

        // Subtle sheet slide-up entrance matching CSS slideUp
        sheet.post(() -> {
            sheet.setTranslationY(dp(64));
            sheet.setAlpha(0f);
            sheet.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(220)
                .setInterpolator(new DecelerateInterpolator())
                .start();
        });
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
        String hostDisplay = sharedUrl;
        try {
            Uri u = Uri.parse(sharedUrl);
            String host = u.getHost();
            if (host != null && !host.isEmpty()) {
                hostDisplay = host.replaceFirst("^www\\.", "");
            }
        } catch (Exception ignored) {}
        urlHostView.setText(hostDisplay);
        urlCaptionView.setText(sharedUrl);

        resolveCurrentUrl();
    }

    private void resolveCurrentUrl() {
        if (sharedUrl.isEmpty()) return;
        final int epoch = ++resolveEpoch;
        videoOptions.clear();
        audioOptions.clear();
        imageOptions.clear();
        mediaItems.clear();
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
        imageOptions.clear();
        mediaItems.clear();

        try {
            Object rawM = info.get("mediaItems");
            if (rawM instanceof JSArray) {
                JSArray arr = (JSArray) rawM;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String u = o.optString("directUrl", "");
                    if (u.isEmpty()) continue;
                    CarouselEntry ce = new CarouselEntry();
                    ce.type = o.optString("type", "image");
                    ce.directUrl = u;
                    ce.userAgent = o.optString("userAgent", "");
                    ce.sizeText = o.optString("sizeText", "—");
                    mediaItems.add(ce);
                }
            }
        } catch (Exception ignored) {}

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
                    item.isImage = false;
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
                    item.isImage = false;
                    audioOptions.add(item);
                }
            }
        } catch (Exception ignored) {}

        try {
            Object rawI = info.get("imageOptions");
            if (rawI instanceof JSArray) {
                JSArray arr = (JSArray) rawI;
                if (mediaItems.size() > 1 && arr.length() > 1) {
                    OptionItem all = new OptionItem();
                    all.key = "save_all";
                    all.label = isAr ? ("حفظ كل الوسائط (" + mediaItems.size() + ")") : ("Save All Media (" + mediaItems.size() + ")");
                    all.desc = isAr ? "تنزيل كافة الصور والفيديوهات دفعة واحدة" : "Download all carousel items at once";
                    all.sizeText = mediaItems.size() + (isAr ? " ملفات" : " files");
                    all.directUrl = mediaItems.get(0).directUrl;
                    all.userAgent = mediaItems.get(0).userAgent;
                    all.isAudio = false;
                    all.isImage = true;
                    all.isSaveAll = true;
                    imageOptions.add(all);
                }
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    OptionItem item = new OptionItem();
                    item.key = o.optString("key", "img_" + (i + 1));
                    item.label = isAr ? o.optString("labelAr", item.key) : o.optString("labelEn", item.key);
                    item.desc = isAr ? o.optString("descAr", "") : o.optString("descEn", "");
                    item.sizeText = o.optString("sizeText", "—");
                    item.directUrl = o.optString("directUrl", "");
                    item.audioUrl = "";
                    item.userAgent = o.optString("userAgent", "");
                    item.isAudio = false;
                    item.isImage = true;
                    imageOptions.add(item);
                }
            }
        } catch (Exception ignored) {}

        if (mediaItems.size() > 1 && !videoOptions.isEmpty()) {
            OptionItem allV = new OptionItem();
            allV.key = "save_all";
            allV.label = isAr ? ("حفظ كل العناصر المتعددة (" + mediaItems.size() + ")") : ("Save All Carousel Items (" + mediaItems.size() + ")");
            allV.desc = isAr ? "إضافة جميع الفيديوهات والصور للخلفية" : "Queue all videos & photos in background";
            allV.sizeText = mediaItems.size() + (isAr ? " ملفات" : " files");
            allV.directUrl = mediaItems.get(0).directUrl;
            allV.userAgent = mediaItems.get(0).userAgent;
            allV.isAudio = false;
            allV.isImage = false;
            allV.isSaveAll = true;
            videoOptions.add(0, allV);
        }

        if (videoOptions.isEmpty() && audioOptions.isEmpty() && imageOptions.isEmpty()) {
            showError(isAr ? "لا توجد صيغ قابلة للتحميل لهذا الرابط." : "No downloadable streams found for this link.");
            return;
        }

        String kicker = mediaPlatform;
        if (!mediaDuration.isEmpty() && !"—".equals(mediaDuration)) kicker += " · " + mediaDuration;
        urlHostView.setText(kicker);

        titleView.setText(mediaTitle);
        subMetaView.setText(isAr ? "جاهز للتحميل المباشر" : "Ready for direct download");
        thumbView.setImageDrawable(null);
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

        if (!videoOptions.isEmpty()) {
            currentMode = "video";
        } else if (!imageOptions.isEmpty()) {
            currentMode = "image";
        } else {
            currentMode = "audio";
        }
        selectedIndex = findPreferredOptionIndex(currentList(), currentMode);

        tabVideoBtn.setVisibility(videoOptions.isEmpty() ? View.GONE : View.VISIBLE);
        tabAudioBtn.setVisibility(audioOptions.isEmpty() ? View.GONE : View.VISIBLE);
        tabImageBtn.setVisibility(imageOptions.isEmpty() ? View.GONE : View.VISIBLE);
        int visibleTabs = (videoOptions.isEmpty() ? 0 : 1) + (audioOptions.isEmpty() ? 0 : 1) + (imageOptions.isEmpty() ? 0 : 1);
        modeRow.setVisibility(visibleTabs > 1 ? View.VISIBLE : View.GONE);

        resolvedContainer.setVisibility(View.VISIBLE);
        renderOptions();
    }

    private int findPreferredOptionIndex(List<OptionItem> list, String mode) {
        if (list == null || list.isEmpty()) return 0;
        if ("image".equals(mode)) return 0;
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString("audio".equals(mode) ? PREF_LAST_AUDIO_Q : PREF_LAST_VIDEO_Q, "");
        if (saved == null || saved.trim().isEmpty()) return 0;
        saved = saved.trim();
        for (int i = 0; i < list.size(); i++) {
            OptionItem item = list.get(i);
            if (!item.isSaveAll && saved.equals(item.key)) return i;
        }
        if ("video".equals(mode) && saved.matches("\\d+")) {
            int targetH = Integer.parseInt(saved);
            int bestLeIdx = -1;
            int bestLeH = -1;
            int minIdx = -1;
            int minH = Integer.MAX_VALUE;
            int bestKeywordIdx = -1;
            for (int i = 0; i < list.size(); i++) {
                OptionItem item = list.get(i);
                if (item.isSaveAll || item.key == null) continue;
                if ("best".equals(item.key)) bestKeywordIdx = i;
                if (item.key.matches("\\d+")) {
                    int h = Integer.parseInt(item.key);
                    if (h <= targetH && h > bestLeH) {
                        bestLeH = h;
                        bestLeIdx = i;
                    }
                    if (h < minH) {
                        minH = h;
                        minIdx = i;
                    }
                }
            }
            if (bestLeIdx >= 0) {
                if (targetH >= 720 && bestLeH < 720 && bestKeywordIdx >= 0) return bestKeywordIdx;
                return bestLeIdx;
            }
            if (minIdx >= 0) return minIdx;
        }
        return 0;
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
        if ("audio".equals(currentMode)) return audioOptions;
        if ("image".equals(currentMode)) return imageOptions;
        return videoOptions;
    }

    private void renderOptions() {
        List<OptionItem> list = currentList();
        if (list.isEmpty()) return;
        if (selectedIndex < 0 || selectedIndex >= list.size()) {
            selectedIndex = 0;
        }

        boolean vActive = "video".equals(currentMode);
        boolean aActive = "audio".equals(currentMode);
        boolean iActive = "image".equals(currentMode);

        tabVideoBtn.setBackground(vActive ? accentButtonBg(10) : null);
        tabVideoTxt.setTextColor(vActive ? Color.WHITE : textMuted);
        tabVideoIcon.setTintColor(vActive ? Color.WHITE : textMuted);

        tabAudioBtn.setBackground(aActive ? accentButtonBg(10) : null);
        tabAudioTxt.setTextColor(aActive ? Color.WHITE : textMuted);
        tabAudioIcon.setTintColor(aActive ? Color.WHITE : textMuted);

        tabImageBtn.setBackground(iActive ? accentButtonBg(10) : null);
        tabImageTxt.setTextColor(iActive ? Color.WHITE : textMuted);
        tabImageIcon.setTintColor(iActive ? Color.WHITE : textMuted);

        optionsListContainer.removeAllViews();
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            OptionItem item = list.get(i);
            boolean active = (i == selectedIndex);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            row.setBackground(roundRect(
                active ? accentTintColor : bgColor,
                active ? accentColor : borderColor,
                dp(1) + (active ? dp(1) / 2 : 0),
                14
            ));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) rLp.topMargin = dp(8);

            // Circular .q-rect-radio indicator
            FrameLayout radio = new FrameLayout(this);
            if (active) {
                radio.setBackground(roundRect(accentColor, accentColor, dp(2), 11));
                radio.addView(new VectorIconView(this, IconKind.CHECK, Color.WHITE, 3.0f), new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.CENTER));
            } else {
                int ringColor = blendColors(textMuted, borderColor, 0.45f);
                radio.setBackground(roundRect(surfaceColor, ringColor, dp(2), 11));
            }
            LinearLayout.LayoutParams radLp = new LinearLayout.LayoutParams(dp(22), dp(22));
            if (isAr) radLp.leftMargin = dp(11); else radLp.rightMargin = dp(11);
            row.addView(radio, radLp);

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            TextView lbl = new TextView(this);
            lbl.setText(item.label);
            lbl.setTextColor(textPrimary);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            lbl.setTypeface(null, Typeface.BOLD);
            lbl.setSingleLine(true);
            lbl.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(lbl);

            if (!item.desc.isEmpty()) {
                TextView desc = new TextView(this);
                desc.setText(item.desc);
                desc.setTextColor(textMuted);
                desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                desc.setSingleLine(true);
                desc.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(desc);
            }
            row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (item.sizeText != null && !item.sizeText.isEmpty() && !"—".equals(item.sizeText)) {
                TextView sizeText = new TextView(this);
                sizeText.setText(item.sizeText);
                sizeText.setTextColor(accentColor);
                sizeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                sizeText.setTypeface(null, Typeface.BOLD);
                sizeText.setTextDirection(View.TEXT_DIRECTION_LTR);
                LinearLayout.LayoutParams szLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                );
                if (isAr) szLp.rightMargin = dp(10); else szLp.leftMargin = dp(10);
                row.addView(sizeText, szLp);
            }

            row.setOnClickListener(v -> {
                selectedIndex = idx;
                renderOptions();
            });
            optionsListContainer.addView(row, rLp);
        }

        OptionItem sel = list.get(selectedIndex);
        boolean hasKnownSize = sel.sizeText != null && !sel.sizeText.isEmpty() && !"—".equals(sel.sizeText);
        String sizeDisplay = hasKnownSize ? sel.sizeText : (isAr ? "تلقائي" : "Auto");
        String formatTag = aActive
            ? (sel.key.toUpperCase(Locale.US).startsWith("MP3") ? "MP3" : sel.key.toUpperCase(Locale.US))
            : (iActive || sel.isImage ? "JPG" : "MP4");
        summaryIcon.setTintColor(accentColor);
        summaryView.setText(formatTag + " · " + sel.label + " · " + sizeDisplay);

        if (hasKnownSize) {
            primarySizeBadge.setText(sel.sizeText);
            primarySizeBadge.setVisibility(View.VISIBLE);
        } else {
            primarySizeBadge.setVisibility(View.GONE);
        }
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

        if (sel.isSaveAll && !mediaItems.isEmpty()) {
            int lastPos = 1;
            for (int i = 0; i < mediaItems.size(); i++) {
                CarouselEntry ce = mediaItems.get(i);
                boolean ceImg = "image".equalsIgnoreCase(ce.type);
                String itemExt = ceImg ? ".jpg" : ".mp4";
                String itemMime = ceImg ? "image/jpeg" : "video/mp4";
                String itemTitle = mediaTitle + " (" + (i + 1) + "/" + mediaItems.size() + ")";
                String itemName = safeTitle + "_" + (i + 1) + itemExt;
                lastPos = TanzeelatiMediaPlugin.enqueueBackgroundShareDownload(
                    getApplicationContext(),
                    sharedUrl,
                    itemTitle,
                    mediaThumb,
                    mediaPlatform,
                    ce.directUrl,
                    "",
                    ce.userAgent,
                    "best",
                    ce.sizeText,
                    itemName,
                    itemMime,
                    ce.directUrl,
                    false,
                    ceImg
                );
            }
            String toastAll = isAr
                ? ("جاري حفظ " + mediaItems.size() + " ملفات في الخلفية")
                : ("Downloading " + mediaItems.size() + " files in background (#" + lastPos + ")");
            Toast.makeText(getApplicationContext(), toastAll, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        String ext = ".mp4";
        String mime = "video/mp4";
        if (sel.isImage) {
            ext = ".jpg";
            mime = "image/jpeg";
        } else if (sel.isAudio) {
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

        if (!sel.isImage && sel.key != null && !sel.key.trim().isEmpty() && !sel.isSaveAll) {
            SharedPreferences prefs = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            prefs.edit()
                .putString(sel.isAudio ? PREF_LAST_AUDIO_Q : PREF_LAST_VIDEO_Q, sel.key.trim())
                .apply();
        }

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
            sel.isAudio,
            sel.isImage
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
