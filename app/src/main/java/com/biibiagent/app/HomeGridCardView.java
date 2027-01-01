package com.biibiagent.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.view.ViewCompat;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.signature.ObjectKey;

/* JADX INFO: loaded from: classes3.dex */
final class HomeGridCardView extends LinearLayout {
    interface OnFeedback {
        void onFeedback(VideoItem item, int reasonId);
    }

    private final ImageView cover;
    private String cover43Url = "";
    private String coverOriginalUrl = "";
    private boolean coverReady;
    private boolean coverLoading;
    private final TextView duration;
    private VideoItem item;
    private OnFeedback onFeedback;
    private SideLyingDialog feedbackDialog;
    final FrameLayout mediaHost;
    private Runnable onOpen;
    private final TextView owner;
    private final TextView play;
    private final View progress;
    private final View progressFill;
    private final TextView time;
    private final TextView title;

    HomeGridCardView(Context context) {
        super(context);
        setOrientation(1);
        GradientDrawable bg = NativeTheme.rounded(NativeTheme.card(context), NativeTheme.dp(context, 6.0f));
        bg.setStroke(Math.max(1, NativeTheme.dp(context, 0.5f)), NativeTheme.hairline(context));
        setBackground(bg);
        setClipToOutline(true);
        setClipChildren(true);
        FrameLayout media = new FrameLayout(context) {
        final HomeGridCardView f$0 = HomeGridCardView.this; // from class: com.biibiagent.app.HomeGridCardView.1
            @Override // android.widget.FrameLayout, android.view.View
            protected void onMeasure(int widthSpec, int heightSpec) {
                int width = View.MeasureSpec.getSize(widthSpec);
                int height = Math.round((width * 3.0f) / 4.0f);
                super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(height, 1073741824));
            }
        };
        media.setClipChildren(true);
        addView(media, new LinearLayout.LayoutParams(-1, -2));
        this.cover = new ImageView(context);
        this.cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        this.cover.setBackgroundColor(NativeTheme.isDark(context) ? ViewCompat.MEASURED_STATE_MASK : -1775636);
        media.addView(this.cover, new FrameLayout.LayoutParams(-1, -1));
        this.mediaHost = new FrameLayout(context);
        this.mediaHost.setClickable(false);
        media.addView(this.mediaHost, new FrameLayout.LayoutParams(-1, -1));
        this.owner = new TextView(context);
        this.owner.setTextColor(-1);
        this.owner.setTextSize(2, 11.0f);
        this.owner.setTypeface(NativeTheme.bodyTypeface());
        this.owner.setSingleLine(true);
        this.owner.setEllipsize(TextUtils.TruncateAt.END);
        this.owner.setShadowLayer(3.0f, 1.0f, 1.0f, -872415232);
        FrameLayout.LayoutParams ownerParams = new FrameLayout.LayoutParams(-1, -2);
        ownerParams.gravity = 8388691;
        ownerParams.leftMargin = NativeTheme.dp(context, 8.0f);
        ownerParams.rightMargin = NativeTheme.dp(context, 56.0f);
        ownerParams.bottomMargin = NativeTheme.dp(context, 7.0f);
        media.addView(this.owner, ownerParams);
        this.duration = new TextView(context);
        this.duration.setTextColor(-1);
        this.duration.setTextSize(2, 11.0f);
        this.duration.setTypeface(NativeTheme.numberTypeface());
        this.duration.setGravity(8388693);
        this.duration.setShadowLayer(3.0f, 1.0f, 1.0f, -872415232);
        FrameLayout.LayoutParams durationParams = new FrameLayout.LayoutParams(-2, -2);
        durationParams.gravity = 8388693;
        durationParams.rightMargin = NativeTheme.dp(context, 8.0f);
        durationParams.bottomMargin = NativeTheme.dp(context, 6.0f);
        media.addView(this.duration, durationParams);
        setOnLongClickListener(new OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                v.performHapticFeedback(1);
                showFeedbackMenu();
                return true;
            }
        });
        FrameLayout progressTrack = new FrameLayout(context);
        progressTrack.setBackgroundColor(1207959551);
        this.progress = progressTrack;
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(-1, NativeTheme.dp(context, 3.0f));
        progressParams.gravity = 80;
        media.addView(this.progress, progressParams);
        this.progressFill = new View(context);
        this.progressFill.setBackgroundColor(-53971);
        this.progressFill.setPivotX(0.0f);
        progressTrack.addView(this.progressFill, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout info = new LinearLayout(context);
        info.setOrientation(1);
        info.setPadding(NativeTheme.dp(context, 8.0f), NativeTheme.dp(context, 8.0f), NativeTheme.dp(context, 8.0f), NativeTheme.dp(context, 10.0f));
        addView(info, new LinearLayout.LayoutParams(-1, -2));
        this.title = new TextView(context);
        this.title.setTextColor(NativeTheme.cardTitleColor(context));
        this.title.setTextSize(2, 14.0f);
        this.title.setTypeface(NativeTheme.bodyTypeface());
        this.title.setMaxLines(2);
        this.title.setEllipsize(TextUtils.TruncateAt.END);
        NativeTheme.applyIosLineHeight(this.title, 18.0f);
        this.title.setMinHeight(NativeTheme.dp(context, 36.0f));
        info.addView(this.title, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout meta = new LinearLayout(context);
        meta.setOrientation(0);
        meta.setGravity(16);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(-1, -2);
        metaParams.topMargin = NativeTheme.dp(context, 6.0f);
        info.addView(meta, metaParams);
        this.play = new TextView(context);
        this.play.setTextSize(2, 11.0f);
        this.play.setTypeface(NativeTheme.bodyTypeface());
        this.play.setFontFeatureSettings("'tnum' 1");
        this.play.setSingleLine(true);
        meta.addView(this.play, new LinearLayout.LayoutParams(-2, -2));
        View spacer = new View(context);
        meta.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1.0f));
        this.time = new TextView(context);
        this.time.setTextColor(NativeTheme.tertiary(context));
        this.time.setTextSize(2, 11.0f);
        this.time.setTypeface(NativeTheme.bodyTypeface());
        this.time.setFontFeatureSettings("'tnum' 1");
        this.time.setSingleLine(true);
        meta.addView(this.time, new LinearLayout.LayoutParams(-2, -2));
        setOnClickListener(new View.OnClickListener() {
        final HomeGridCardView f$0 = HomeGridCardView.this; // from class: com.biibiagent.app.HomeGridCardView$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                this.f$0.lambda$new$0(view);
            }
        });
        addOnAttachStateChangeListener(new OnAttachStateChangeListener() {
            @Override // android.view.View.OnAttachStateChangeListener
            public final void onViewAttachedToWindow(View view) {
                if (!coverReady && !coverLoading && !coverOriginalUrl.isEmpty()) {
                    loadCover(coverUrl(coverOriginalUrl, cover43Url), 0);
                }
            }

            @Override // android.view.View.OnAttachStateChangeListener
            public final void onViewDetachedFromWindow(View view) {
                coverLoading = false;
                if (feedbackDialog != null) {
                    try {
                        if (feedbackDialog.isShowing()) feedbackDialog.dismiss();
                    } catch (Throwable ignored) {
                    }
                    feedbackDialog = null;
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(View v) {
        final HomeGridCardView f$0 = HomeGridCardView.this;
        if (this.onOpen != null) {
            this.onOpen.run();
        }
    }

    void setOnFeedback(OnFeedback listener) {
        this.onFeedback = listener;
    }

    private int dp(float value) {
        return NativeTheme.dp(getContext(), value);
    }

    private static int navigationBarHeight(Context context) {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    private View feedbackRow(int iconRes, String titleText, String subtitleText,
                             int accent, int accentSoft, int textColor, int text2, int text3,
                             final Runnable action) {
        Context context = getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14.0f), 0, dp(12.0f), 0);
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FB7299), null, null));

        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setColorFilter(accent);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setPadding(dp(9.0f), dp(9.0f), dp(9.0f), dp(9.0f));
        icon.setBackground(NativeTheme.rounded(accentSoft, dp(12.0f)));
        row.addView(icon, new LinearLayout.LayoutParams(dp(40.0f), dp(40.0f)));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        textsLp.leftMargin = dp(12.0f);
        row.addView(texts, textsLp);

        TextView title = new TextView(context);
        title.setText(titleText);
        title.setTextColor(textColor);
        title.setTextSize(2, 14.5f);
        title.setTypeface(NativeTheme.titleTypeface());
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        texts.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitle = new TextView(context);
        subtitle.setText(subtitleText);
        subtitle.setTextColor(text2);
        subtitle.setTextSize(2, 11.5f);
        subtitle.setTypeface(NativeTheme.bodyTypeface());
        subtitle.setIncludeFontPadding(false);
        subtitle.setSingleLine(true);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(4.0f);
        texts.addView(subtitle, subLp);

        ImageView chevron = new ImageView(context);
        chevron.setImageResource(R.drawable.ic_mock_chevron);
        chevron.setColorFilter(text3);
        chevron.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        row.addView(chevron, new LinearLayout.LayoutParams(dp(16.0f), dp(16.0f)));

        row.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                Haptics.tap(v);
                action.run();
            }
        });
        return row;
    }

    private void showFeedbackMenu() {
        if (this.item == null || this.onFeedback == null) return;
        final Context context = getContext();
        final VideoItem target = this.item;
        if (this.feedbackDialog != null) {
            try {
                if (this.feedbackDialog.isShowing()) this.feedbackDialog.dismiss();
            } catch (Throwable ignored) {
            }
            this.feedbackDialog = null;
        }
        final boolean dark = NativeTheme.isDark(context);
        final int surface = NativeTheme.drawerSheet(context);
        final int line = NativeTheme.hairline(context);
        final int textColor = NativeTheme.foreground(context);
        final int text2 = NativeTheme.secondary(context);
        final int text3 = NativeTheme.tertiary(context);
        final int accent = NativeTheme.TAB_PINK;
        final int accentSoft = dark ? 0x26FB7299 : 0xFFFFECF1;
        final int rowSurface = NativeTheme.card(context);
        final int soft = dark ? 0xFF1C1C1E : 0xFFF7F7F8;
        final int track = dark ? 0x40FFFFFF : 0x26000000;

        final SideLyingDialog dialog = new SideLyingDialog(context, android.R.style.Theme_Translucent_NoTitleBar);
        this.feedbackDialog = dialog;

        final LinearLayout sheet = new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setClickable(true);
        sheet.setPadding(dp(10.0f), dp(8.0f), dp(10.0f), dp(12.0f) + navigationBarHeight(context));
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(surface);
        sheetBg.setCornerRadii(new float[]{dp(24.0f), dp(24.0f), dp(24.0f), dp(24.0f), 0, 0, 0, 0});
        sheetBg.setStroke(Math.max(1, dp(0.6f)), line);
        sheet.setBackground(sheetBg);

        final boolean[] closed = {false};
        final Runnable close = new Runnable() {
            @Override
            public void run() {
                if (closed[0]) return;
                closed[0] = true;
                if (sheet.getParent() instanceof DrawerDragRoot) {
                    ((DrawerDragRoot) sheet.getParent()).dismissAnimated();
                } else {
                    try {
                        dialog.dismiss();
                    } catch (Throwable ignored) {
                    }
                }
            }
        };

        View grip = new View(context);
        grip.setBackground(NativeTheme.rounded(track, dp(2.0f)));
        LinearLayout.LayoutParams gripLp = new LinearLayout.LayoutParams(dp(34.0f), dp(4.0f));
        gripLp.gravity = Gravity.CENTER_HORIZONTAL;
        gripLp.topMargin = dp(2.0f);
        gripLp.bottomMargin = dp(10.0f);
        sheet.addView(grip, gripLp);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(10.0f), 0, dp(10.0f), dp(12.0f));
        TextView title = new TextView(context);
        title.setText("不感兴趣");
        title.setTextColor(textColor);
        title.setTextSize(2, 16.0f);
        title.setTypeface(NativeTheme.boldTypeface());
        title.setIncludeFontPadding(false);
        header.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView subtitle = new TextView(context);
        subtitle.setText("选一个原因，首页会少推这类内容");
        subtitle.setTextColor(text2);
        subtitle.setTextSize(2, 12.0f);
        subtitle.setTypeface(NativeTheme.bodyTypeface());
        subtitle.setIncludeFontPadding(false);
        LinearLayout.LayoutParams subtitleLp = new LinearLayout.LayoutParams(-1, -2);
        subtitleLp.topMargin = dp(6.0f);
        header.addView(subtitle, subtitleLp);
        sheet.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setPadding(0, dp(3.0f), 0, dp(3.0f));
        GradientDrawable groupBg = NativeTheme.rounded(rowSurface, dp(16.0f));
        groupBg.setStroke(Math.max(1, dp(0.6f)), line);
        group.setBackground(groupBg);
        group.setClipToOutline(true);

        final Runnable pickHide = new Runnable() {
            @Override
            public void run() {
                if (feedbackDialog == dialog) feedbackDialog = null;
                close.run();
                OnFeedback listener = onFeedback;
                if (listener != null) listener.onFeedback(target, 1);
            }
        };
        group.addView(feedbackRow(R.drawable.ic_feedback_hide, "不感兴趣", "减少相似内容推荐",
                accent, accentSoft, textColor, text2, text3, pickHide), new LinearLayout.LayoutParams(-1, dp(70.0f)));

        View divider = new View(context);
        divider.setBackgroundColor(line);
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.5f)));
        dividerLp.leftMargin = dp(66.0f);
        dividerLp.rightMargin = dp(14.0f);
        group.addView(divider, dividerLp);

        final Runnable pickMuteUp = new Runnable() {
            @Override
            public void run() {
                if (feedbackDialog == dialog) feedbackDialog = null;
                close.run();
                OnFeedback listener = onFeedback;
                if (listener != null) listener.onFeedback(target, 4);
            }
        };
        group.addView(feedbackRow(R.drawable.ic_feedback_mute_up, "不想看此 UP 主", "减少该 UP 主的内容推荐",
                accent, accentSoft, textColor, text2, text3, pickMuteUp), new LinearLayout.LayoutParams(-1, dp(70.0f)));

        LinearLayout.LayoutParams groupLp = new LinearLayout.LayoutParams(-1, -2);
        groupLp.leftMargin = dp(2.0f);
        groupLp.rightMargin = dp(2.0f);
        sheet.addView(group, groupLp);

        TextView cancel = new TextView(context);
        cancel.setText("取消");
        cancel.setTextColor(text2);
        cancel.setTextSize(2, 13.5f);
        cancel.setTypeface(NativeTheme.titleTypeface());
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(NativeTheme.rounded(soft, dp(13.0f)));
        cancel.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                Haptics.tap(v);
                close.run();
            }
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(-1, dp(46.0f));
        cancelLp.topMargin = dp(10.0f);
        cancelLp.leftMargin = dp(2.0f);
        cancelLp.rightMargin = dp(2.0f);
        sheet.addView(cancel, cancelLp);

        final DrawerDragRoot root = new DrawerDragRoot(context, sheet, null, new Runnable() {
            @Override
            public void run() {
                try {
                    if (dialog.isShowing()) dialog.dismiss();
                } catch (Throwable ignored) {
                }
            }
        });
        root.setBackgroundColor(dark ? 0x99000000 : 0x66000000);
        root.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                close.run();
            }
        });
        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(-1, -2);
        sheetLp.gravity = Gravity.BOTTOM;
        root.addView(sheet, sheetLp);
        sheet.setTranslationY(context.getResources().getDisplayMetrics().heightPixels);

        dialog.setOnDismissListener(d -> {
            if (this.feedbackDialog == dialog) this.feedbackDialog = null;
        });
        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setDimAmount(0.0f);
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            window.setStatusBarColor(0);
            window.setNavigationBarColor(0);
            window.getDecorView().setSystemUiVisibility(1792);
            window.setLayout(-1, -1);
        }
        dialog.setOnBack(close);
        dialog.show();
        if (window != null) window.setLayout(-1, -1);
        root.post(new Runnable() {
            @Override
            public void run() {
                root.animateIn();
            }
        });
    }

    void setItem(VideoItem value, Runnable open) {
        this.item = value;
        this.onOpen = open;
        this.title.setText(value.title);
        this.owner.setText(value.owner);
        this.play.setText(value.playText.isEmpty() ? "" : value.playText + "播放");
        this.play.setTextColor(NativeTheme.playColor(getContext(), value.play));
        this.time.setText(NativeTheme.freshness(value.pubdate));
        this.time.setTextColor(NativeTheme.freshnessColor(value.pubdate));
        this.duration.setText(value.duration);
        this.duration.setVisibility(0);
        long localProgress = WatchStore.position(value.bvid, value.cid);
        long watchedSec = Math.max(value.progressSec, localProgress);
        if (watchedSec > 0 && value.durationSec > 0) {
            float ratio = Math.min(1.0f, watchedSec / (float) value.durationSec);
            this.progress.setVisibility(0);
            this.progressFill.setScaleX(Math.max(0.0f, ratio));
        } else {
            this.progress.setVisibility(8);
            this.progressFill.setScaleX(0.0f);
        }
        this.coverReady = false;
        this.coverLoading = false;
        this.coverOriginalUrl = value.pic == null ? "" : value.pic;
        this.cover43Url = value.pic43 == null ? "" : value.pic43;
        loadCover(coverUrl(this.coverOriginalUrl, this.cover43Url), 0);
        // With auto-play off, warm the 16:9 poster in memory so the player can show it immediately.
        if (!PlaybackSettings.autoPlay(getContext())) {
            PosterPreloadCache.preload(getContext(), this.coverOriginalUrl);
        }
    }

    static String coverUrl(String pic, String pic43) {
        if (pic43 != null && !pic43.isEmpty()) {
            return thumbUrl(pic43);
        }
        return thumbUrl(pic);
    }

    static String thumbUrl(String url) {
        if (url == null || url.isEmpty() || url.contains("@")) {
            return url;
        }
        int query = url.indexOf('?');
        String base = query >= 0 ? url.substring(0, query) : url;
        String tail = query >= 0 ? url.substring(query) : "";
        return base + "@540w_405h_1c.webp" + tail;
    }

    private void loadCover(final String url, final int attempt) {
        if (url == null || url.isEmpty()) {
            this.coverLoading = false;
            return;
        }
        this.coverLoading = true;
        final String token = this.coverOriginalUrl;
        com.bumptech.glide.RequestBuilder<Drawable> request = Glide.with(this)
                .load(url)
                .centerCrop()
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .priority(com.bumptech.glide.Priority.HIGH);
        if (attempt > 0) {
            request = request.signature(new ObjectKey(url + "#cover" + attempt + System.nanoTime()));
        }
        request.listener(new RequestListener<Drawable>() {
            @Override // com.bumptech.glide.request.RequestListener
            public final boolean onLoadFailed(GlideException e, Object model, Target<Drawable> target, boolean first) {
                HomeGridCardView.this.coverLoading = false;
                Log.w("BiiBiiAgentCover", "cover failed url=" + model + " attempt=" + attempt, e);
                if (attempt < 2) {
                    final String next = url.contains("@") ? HomeGridCardView.this.coverOriginalUrl : alternateCoverHost(url);
                    if (next != null && !next.isEmpty() && !next.equals(url)) {
                        HomeGridCardView.this.cover.postDelayed(new Runnable() {
                            @Override // java.lang.Runnable
                            public final void run() {
                                if (token.equals(HomeGridCardView.this.coverOriginalUrl)) {
                                    HomeGridCardView.this.loadCover(next, attempt + 1);
                                }
                            }
                        }, 300L);
                    }
                }
                return false;
            }

            @Override // com.bumptech.glide.request.RequestListener
            public final boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean first) {
                HomeGridCardView.this.coverLoading = false;
                HomeGridCardView.this.coverReady = true;
                return false;
            }
        }).into(this.cover);
    }

    private static String alternateCoverHost(String url) {
        if (url == null) {
            return null;
        }
        if (url.contains("://i0.hdslb.com/")) {
            return url.replace("://i0.hdslb.com/", "://i1.hdslb.com/");
        }
        if (url.contains("://i1.hdslb.com/")) {
            return url.replace("://i1.hdslb.com/", "://i2.hdslb.com/");
        }
        if (url.contains("://i2.hdslb.com/")) {
            return url.replace("://i2.hdslb.com/", "://i0.hdslb.com/");
        }
        return null;
    }

    VideoItem item() {
        return this.item;
    }

    FrameLayout mediaHost() {
        return this.mediaHost;
    }
}
