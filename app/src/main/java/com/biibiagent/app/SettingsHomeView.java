package com.biibiagent.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CircleCrop;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

/** Modern, flat settings surface for BiiBiiAgent Mobile. */
final class SettingsHomeView extends FrameLayout implements PlaybackOrientation.Listener {
    interface Host {
        void settingsFeedFilterChanged();

        void settingsLayoutChanged(int i);

        void settingsStoryModeChanged();

        boolean settingsLoggedIn();

        JSONObject settingsAccount();

        void settingsResetTutorials();

        void settingsLogin();

        void settingsLogout();

        void settingsThemeChanged();

        void settingsShowGuide(int guide);
    }

    static final int GUIDE_SEARCH = 1;
    static final int GUIDE_FRICTIONLESS = 2;
    static final int GUIDE_EDGE_SWIPE = 3;
    static final int GUIDE_LANDSCAPE_SWIPE = 4;

    private interface Picker {
        void onPick(int i);
    }

    private final Context context;
    private final Host host;
    private final ScrollView scroll;
    private final LinearLayout list;
    private final FrostedBackdropView topBlur;
    private final Handler accountMain = new Handler(Looper.getMainLooper());

    private final String[] themeLabels = {"浅色", "深色", "跟随"};
    private final String[] themeValues = {"light", "dark", "system"};
    private final String[] qualityLabels = {"1080P60", "1080P+", "1080P", "720P60", "720P", "480P", "360P"};
    private final int[] qualityValues = {
        116, 112, 80, 74, 64, 32, 16
    };
    private final String[] layoutLabels = HomeFeedLayout.labels;
    private final String[] storyLabels = HomeFeedLayout.storyLabels;

    private final boolean dark;
    private final int pageBg;
    private final int surface;
    private final int surfaceSoft;
    private final int textColor;
    private final int text2;
    private final int text3;
    private final int line;
    private final int lineStrong;
    private final int accent;
    private final int accentSoft;
    private final int track;
    private final int danger;
    private final int ok;

    private Dialog drawer;
    private TextView orientationValue;
    private TextView qualityValue;
    private TextView defaultTabValue;
    private TextView adSkipValue;
    private TextView layoutValue;
    private TextView storyValue;
    private TextView providerValue;
    private TextView danmakuWeightValue;
    private TextView cacheValue;
    private TextView accountName;
    private TextView accountMeta;
    private TextView accountStats;
    private TextView accountBadge;
    private TextView accountLetter;
    private ImageView accountAvatar;
    private boolean updatePageOpen;

    private static final String KEY_ACCOUNT_CACHE = "settings_account_cache";
    private static final String KEY_AVATAR_FACE = "settings_avatar_face";
    private static final String AVATAR_FILE = "settings_avatar_cache.png";
    private static final int AVATAR_CACHE_SIZE = 192;

    private JSONObject accountInfo;
    private int accountGeneration;
    private boolean accountLoadFailed;
    private String avatarFaceApplied = "";

    SettingsHomeView(Context context, Host host) {
        super(context);
        this.context = context;
        this.host = host;
        this.dark = NativeTheme.isDark(context);
        this.pageBg = dark ? 0xFF0F1012 : 0xFFF5F5F7;
        this.surface = dark ? 0xFF18191C : 0xFFFFFFFF;
        this.surfaceSoft = dark ? 0xFF222327 : 0xFFF0F0F3;
        this.textColor = dark ? 0xFFF4F2EE : 0xFF18181B;
        this.text2 = dark ? 0xFFA4A4AC : 0xFF6F7078;
        this.text3 = dark ? 0xFF6F7078 : 0xFFA0A1A8;
        this.line = dark ? 0x14FFFFFF : 0x1218181B;
        this.lineStrong = dark ? 0x24FFFFFF : 0x2418181B;
        this.accent = 0xFFFB7299;
        this.accentSoft = dark ? 0x29FB7299 : 0xFFFFE8EF;
        this.track = dark ? 0xFF2A2B30 : 0xFFE9E9EE;
        this.danger = dark ? 0xFFFF6B70 : 0xFFE5484D;
        this.ok = dark ? 0xFF63C99A : 0xFF2F9A6C;

        ProviderStore.init(context);
        PlaybackOrientation.addListener(this);
        setBackgroundColor(this.pageBg);

        this.scroll = new ScrollView(context);
        this.scroll.setFillViewport(true);
        this.scroll.setVerticalScrollBarEnabled(false);
        this.scroll.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        addView(this.scroll, new FrameLayout.LayoutParams(-1, -1));

        this.list = new LinearLayout(context);
        this.list.setOrientation(LinearLayout.VERTICAL);
        int topInset = Math.max(TopBlur.insetTop(this), dp(8));
        // Leave enough room above the persistent bottom drawer so the last
        // settings rows can always scroll clear of its peek.
        this.list.setPadding(dp(14), topInset + dp(18), dp(14), dp(132) + navigationBar());
        this.scroll.addView(this.list, new ScrollView.LayoutParams(-1, -2));

        // Same frosted top fade as the home feed: solid behind the status bar,
        // then fading out over the top few dp of scrolling content.
        this.topBlur = new FrostedBackdropView(context);
        this.topBlur.setClickable(false);
        this.topBlur.setSource(this.scroll);
        FrameLayout.LayoutParams blurLp = new FrameLayout.LayoutParams(-1, TopBlur.height(this, TopBlur.EXTRA_DP));
        blurLp.gravity = Gravity.TOP;
        addView(this.topBlur, blurLp);
        TopBlur.install(this, this.topBlur, TopBlur.EXTRA_DP);

        this.accountInfo = loadCachedAccount();
        rebuild();
        renderAccount();
        loadAccount(false);
    }

    /** Called when settings is brought back to the front; always re-check the account once. */
    void onOpenedAgain() {
        loadAccount(false);
    }

    void refreshAccountState() {
        this.accountInfo = null;
        this.accountLoadFailed = false;
        this.accountGeneration++;
        rebuild();
        loadAccount(false);
    }

    void refreshProviderSummary() {
        if (this.providerValue != null) this.providerValue.setText(providerSummaryLabel());
    }

    boolean handleBack() {
        if (this.updatePageOpen) {
            this.updatePageOpen = false;
            this.scroll.scrollTo(0, 0);
            rebuild();
            return true;
        }
        return false;
    }

    @Override
    public void onPlaybackOrientationChanged(int mode) {
        if (this.orientationValue != null) {
            this.orientationValue.setText(PlaybackOrientation.label(this.context, mode));
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (this.drawer != null) {
            try {
                if (this.drawer.isShowing()) this.drawer.dismiss();
            } catch (Throwable ignored) {
            }
            this.drawer = null;
        }
        this.accountMain.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    // ------------------------------------------------------------------ page building

    private void rebuild() {
        this.list.removeAllViews();
        if (this.updatePageOpen) {
            buildUpdatePage();
            return;
        }
        this.orientationValue = null;
        this.qualityValue = null;
        this.defaultTabValue = null;
        this.adSkipValue = null;
        this.layoutValue = null;
        this.storyValue = null;
        this.providerValue = null;
        this.danmakuWeightValue = null;
        this.cacheValue = null;

        addHeader();
        addAccountCard();

        addSectionLabel("外观");
        LinearLayout appearance = addGroup();
        addThemeRow(appearance);

        addSectionLabel("首页");
        LinearLayout home = addGroup();
        this.layoutValue = addNavRow(home, R.drawable.ic_setting_layout, "首页布局", null,
                this.layoutLabels[HomeFeedLayout.displayIndex(this.context)], () -> showLayoutDrawer());
        this.storyValue = addNavRow(home, R.drawable.ic_setting_immersive, "抖音模式", null,
                this.storyLabels[HomeFeedLayout.storyIndex(this.context)], () -> showStoryDrawer());
        addSwitchRow(home, R.drawable.ic_setting_filter_watched, "过滤看过的", null,
                FeedFilterSettings.filterWatched(this.context),
                (view, checked) -> {
                    FeedFilterSettings.setFilterWatched(this.context, checked);
                    this.host.settingsFeedFilterChanged();
                });

        addOneHandSection();

        addSectionLabel("播放");
        LinearLayout play = addGroup();
        this.orientationValue = addNavRow(play, R.drawable.ic_setting_orientation, "播放方向",
                "自由模式自动旋转，弹窗模式先询问", PlaybackOrientation.label(this.context),
                () -> showOrientationDrawer(), GUIDE_LANDSCAPE_SWIPE);
        this.qualityValue = addNavRow(play, R.drawable.ic_setting_quality, "默认画质", null,
                qualityLabel(NativeTheme.quality(this.context)), () -> showQualityDrawer());
        this.defaultTabValue = addNavRow(play, R.drawable.ic_setting_default_tab, "默认标签页",
                "进入视频后默认显示的底部标签", PlaybackSettings.defaultVideoTabLabel(this.context),
                () -> showDefaultVideoTabDrawer());
        addSwitchRow(play, R.drawable.ic_setting_autoplay, "进入视频自动播放", null,
                PlaybackSettings.autoPlay(this.context),
                (view, checked) -> PlaybackSettings.setAutoPlay(this.context, checked));
        this.adSkipValue = addNavRow(play, R.drawable.ic_setting_ad_skip, "广告跳过", "当前视频仅触发一次",
                adSkipLabel(), () -> showAdSkipDrawer());
        addSwitchRow(play, R.drawable.ic_setting_pip, "小窗播放", null,
                PlaybackSettings.pip(this.context),
                (view, checked) -> PlaybackSettings.setPip(this.context, checked));
        addSwitchRow(play, R.drawable.ic_setting_lock_play, "锁屏播放", null,
                PlaybackSettings.lockScreen(this.context),
                (view, checked) -> {
                    PlaybackSettings.setLockScreen(this.context, checked);
                    if (!checked) PlaybackSession.detach(null);
                });

        addSectionLabel("搜索");
        LinearLayout search = addGroup();
        addSwitchRow(search, R.drawable.ic_setting_hot_search, "搜索页面显示热搜",
                "关闭后只显示搜索记录，底部仅保留一个选项", SearchView.showHot(this.context),
                (view, checked) -> SearchView.setShowHot(this.context, checked));

        addSectionLabel("模型与智能");
        LinearLayout model = addGroup();
        this.providerValue = addNavRow(model, R.drawable.ic_setting_model, "模型接入", "管理服务商、模型与密钥",
                providerSummaryLabel(), () -> ProviderSettingsActivity.open(this.context));

        addAudioSection();
        // Danmaku settings are intentionally hidden from the settings page pending a future redesign.

        addSectionLabel("系统与帮助");
        LinearLayout system = addGroup();
        this.cacheValue = addNavRow(system, R.drawable.ic_setting_cache, "缓存管理",
                "当前占用 " + CacheManager.format(CacheManager.totalSize(this.context)),
                CacheManager.format(CacheManager.totalSize(this.context)), this::showCachePanel);
        TextView resetValue = addNavRow(system, R.drawable.ic_setting_tutorial, "重置教程", "重新显示播放器与首页引导",
                "重置", () -> {
                    this.host.settingsResetTutorials();
                    Toast.makeText(this.context, "教程已重置", Toast.LENGTH_SHORT).show();
                });
        resetValue.setText("重置");
        addNavRow(system, R.drawable.ic_setting_diagnostics, "导出诊断日志", "包含最近运行信息与设备状态",
                "导出", () -> {
                    if (this.context instanceof Activity) {
                        Diagnostics.exportAndShare((Activity) this.context);
                    } else {
                        Toast.makeText(this.context, "请在应用内打开设置后导出", Toast.LENGTH_SHORT).show();
                    }
                });
        addNavRow(system, R.drawable.ic_setting_update, "更新",
                "自动更新、测试版与检查更新", null, () -> {
                    this.updatePageOpen = true;
                    this.scroll.scrollTo(0, 0);
                    rebuild();
                });
    }

    private void buildUpdatePage() {
        LinearLayout header = new LinearLayout(this.context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(2), dp(4), dp(6), dp(12));
        ImageView back = new ImageView(this.context);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(this.textColor);
        back.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        back.setPadding(dp(9), dp(9), dp(9), dp(9));
        back.setContentDescription("返回");
        back.setClickable(true);
        back.setFocusable(true);
        back.setOnClickListener(view -> {
            Haptics.tap(view);
            this.updatePageOpen = false;
            this.scroll.scrollTo(0, 0);
            rebuild();
        });
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        backLp.rightMargin = dp(4);
        header.addView(back, backLp);
        TextView title = text("更新", 26f, this.textColor);
        title.setTypeface(NativeTheme.boldTypeface());
        title.setLetterSpacing(-0.02f);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView version = text("v" + UpdateManager.currentVersion(this.context), 10.5f, this.text3);
        version.setGravity(Gravity.CENTER);
        version.setPadding(dp(9), dp(5), dp(9), dp(5));
        version.setBackground(strokeBg(this.surface, dp(999), this.line));
        header.addView(version, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(-1, -2);
        headerLp.bottomMargin = dp(14);
        this.list.addView(header, headerLp);

        LinearLayout group = addGroup();
        addSwitchRow(group, R.drawable.ic_setting_autoplay, "自动更新",
                "启动时在后台检查并自动下载新版本", UpdateManager.autoUpdate(this.context),
                (view, checked) -> UpdateManager.setAutoUpdate(this.context, checked));
        addSwitchRow(group, R.drawable.ic_setting_beta, "使用测试版",
                "接收 Beta、RC 等预发布版本", UpdateManager.betaUpdate(this.context),
                (view, checked) -> UpdateManager.setBetaUpdate(this.context, checked));
        addNavRow(group, R.drawable.ic_setting_update, "检查更新",
                "当前版本 " + UpdateManager.currentVersion(this.context), "检查",
                () -> UpdateManager.manualCheck(this.context));
    }

    private void addHeader() {
        LinearLayout header = new LinearLayout(this.context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.BOTTOM);
        header.setPadding(dp(6), dp(4), dp(6), dp(10));
        LinearLayout titles = new LinearLayout(this.context);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("设置", 29f, this.textColor);
        title.setTypeface(NativeTheme.boldTypeface());
        title.setLetterSpacing(-0.02f);
        titles.addView(title, new LinearLayout.LayoutParams(-2, -2));
        TextView sub = text("按你的习惯，调整观看体验", 12f, this.text2);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-2, -2);
        subLp.topMargin = dp(7);
        titles.addView(sub, subLp);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView version = text("v" + UpdateManager.currentVersion(this.context), 10.5f, this.text3);
        version.setGravity(Gravity.CENTER);
        version.setPadding(dp(9), dp(5), dp(9), dp(5));
        version.setBackground(strokeBg(this.surface, dp(999), this.line));
        header.addView(version, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        this.list.addView(header, lp);
    }

    private void addAccountCard() {
        LinearLayout card = new LinearLayout(this.context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(strokeBg(this.surface, dp(16), this.line));
        card.setClipToOutline(true);

        FrameLayout avatarBox = new FrameLayout(this.context);
        avatarBox.setBackground(circle(this.accentSoft));
        this.accountLetter = text("哔", 17f, this.accent);
        this.accountLetter.setTypeface(NativeTheme.boldTypeface());
        this.accountLetter.setGravity(Gravity.CENTER);
        avatarBox.addView(this.accountLetter, new FrameLayout.LayoutParams(-1, -1));
        this.accountAvatar = new ImageView(this.context);
        this.accountAvatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarBox.addView(this.accountAvatar, new FrameLayout.LayoutParams(-1, -1));
        this.avatarFaceApplied = "";
        LinearLayout.LayoutParams avatarLp = new LinearLayout.LayoutParams(dp(46), dp(46));
        card.addView(avatarBox, avatarLp);

        LinearLayout texts = new LinearLayout(this.context);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(0, -2, 1f);
        textsLp.leftMargin = dp(12);
        card.addView(texts, textsLp);
        this.accountName = text("B 站账号", 14f, this.textColor);
        this.accountName.setTypeface(NativeTheme.titleTypeface());
        this.accountName.setSingleLine(true);
        this.accountName.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(this.accountName, new LinearLayout.LayoutParams(-1, -2));
        this.accountMeta = text("正在加载账号信息…", 11f, this.text3);
        this.accountMeta.setSingleLine(true);
        this.accountMeta.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(-1, -2);
        metaLp.topMargin = dp(3);
        texts.addView(this.accountMeta, metaLp);
        this.accountStats = text("", 10.5f, this.text3);
        this.accountStats.setSingleLine(true);
        this.accountStats.setEllipsize(TextUtils.TruncateAt.END);
        // Keep the account card to two lines like the mockup; stats remain available in the account sheet.

        this.accountBadge = text("已登录", 10f, this.ok);
        this.accountBadge.setTypeface(NativeTheme.titleTypeface());
        this.accountBadge.setGravity(Gravity.CENTER);
        this.accountBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        this.accountBadge.setBackground(rounded(alpha(this.ok, 0.12f), dp(999)));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(-2, -2);
        badgeLp.leftMargin = dp(8);
        card.addView(this.accountBadge, badgeLp);
        ImageView accountChev = chevronView();
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(14), dp(14));
        chevLp.leftMargin = dp(3);
        card.addView(accountChev, chevLp);
        card.setOnClickListener(view -> {
            if (!this.host.settingsLoggedIn()) {
                this.host.settingsLogin();
            } else {
                showLogoutDialog();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(22);
        this.list.addView(card, lp);
        renderAccount();
    }

    private void addSectionLabel(String label) {
        TextView view = text(label, 12f, this.text2);
        view.setTypeface(NativeTheme.titleTypeface());
        view.setLetterSpacing(0.04f);
        view.setPadding(dp(8), dp(4), dp(8), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        this.list.addView(view, lp);
    }

    private LinearLayout addGroup() {
        LinearLayout group = new LinearLayout(this.context);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackground(strokeBg(this.surface, dp(18), this.line));
        group.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(22);
        this.list.addView(group, lp);
        return group;
    }

    private void addRowToGroup(LinearLayout group, View row, boolean dividerLeftMargin) {
        if (group.getChildCount() > 0) {
            View divider = new View(this.context);
            divider.setBackgroundColor(this.line);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.6f)));
            if (dividerLeftMargin) dlp.leftMargin = dp(48);
            group.addView(divider, dlp);
        }
        group.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private LinearLayout buildRowShell(int iconRes, String title, String desc) {
        LinearLayout row = new LinearLayout(this.context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        if (iconRes != 0) {
            ImageView icon = new ImageView(this.context);
            icon.setImageResource(iconRes);
            icon.setColorFilter(this.text2);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(20), dp(20));
            iconLp.rightMargin = dp(13);
            row.addView(icon, iconLp);
        }
        LinearLayout main = new LinearLayout(this.context);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setGravity(Gravity.CENTER_VERTICAL);
        TextView titleView = text(title, 14f, this.textColor);
        titleView.setTypeface(NativeTheme.bodyTypeface());
        main.addView(titleView, new LinearLayout.LayoutParams(-1, -2));
        if (desc != null && !desc.isEmpty()) {
            TextView descView = text(desc, 11f, this.text3);
            LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(-1, -2);
            descLp.topMargin = dp(3);
            main.addView(descView, descLp);
        }
        row.addView(main, new LinearLayout.LayoutParams(0, -2, 1f));
        return row;
    }

    private TextView addNavRow(LinearLayout group, int iconRes, String title, String desc, String value,
                               Runnable action) {
        return addNavRow(group, iconRes, title, desc, value, action, 0);
    }

    private TextView addNavRow(LinearLayout group, int iconRes, String title, String desc, String value,
                               Runnable action, int introGuide) {
        LinearLayout row = buildRowShell(iconRes, title, desc);
        TextView valueView = null;
        if (value != null && !value.isEmpty()) {
            valueView = text(value, 12f, this.text2);
            valueView.setSingleLine(true);
            valueView.setEllipsize(TextUtils.TruncateAt.END);
            valueView.setMaxWidth(dp(132));
            valueView.setGravity(Gravity.END);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-2, -2);
            vlp.leftMargin = dp(8);
            row.addView(valueView, vlp);
        }
        if (introGuide > 0) {
            TextView intro = createIntroButton(introGuide);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-2, -2);
            ilp.leftMargin = dp(6);
            row.addView(intro, ilp);
        }
        ImageView chev = chevronView();
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(14), dp(14));
        clp.leftMargin = dp(3);
        row.addView(chev, clp);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(view -> {
            Haptics.tap(view);
            if (action != null) action.run();
        });
        addRowToGroup(group, row, true);
        return valueView;
    }

    private TextView createIntroButton(int guide) {
        TextView intro = text("介绍", 11.5f, this.text2);
        intro.setTypeface(NativeTheme.titleTypeface());
        intro.setLetterSpacing(0.02f);
        intro.setGravity(Gravity.CENTER);
        intro.setIncludeFontPadding(false);
        intro.setPadding(dp(10), dp(5), dp(10), dp(5));
        intro.setBackground(strokeBg(this.surface, dp(999), this.line));
        intro.setClickable(true);
        intro.setFocusable(true);
        intro.setOnClickListener(view -> {
            if (!intro.isEnabled()) return;
            Haptics.tap(view);
            this.host.settingsShowGuide(guide);
        });
        return intro;
    }

    private SettingsFlatSwitch addSwitchRow(LinearLayout group, int iconRes, String title, String desc,
                                            boolean checked, SettingsFlatSwitch.OnCheckedChangeListener listener) {
        LinearLayout row = buildRowShell(iconRes, title, desc);
        SettingsFlatSwitch sw = new SettingsFlatSwitch(this.context, checked);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw, new LinearLayout.LayoutParams(dp(46), dp(28)));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(view -> {
            Haptics.tap(view);
            sw.toggle();
        });
        addRowToGroup(group, row, true);
        return sw;
    }

    private void addThemeRow(LinearLayout group) {
        LinearLayout row = buildRowShell(R.drawable.ic_setting_theme, "色彩主题", null);
        LinearLayout seg = new LinearLayout(this.context);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        seg.setBackground(rounded(this.surfaceSoft, dp(10)));
        String current = NativeTheme.themeMode(this.context);
        int selected = "light".equals(current) ? 0 : ("dark".equals(current) ? 1 : 2);
        for (int i = 0; i < this.themeLabels.length; i++) {
            final int index = i;
            TextView button = text(this.themeLabels[i], 11f, index == selected ? this.textColor : this.text2);
            button.setTypeface(NativeTheme.titleTypeface());
            button.setGravity(Gravity.CENTER);
            button.setPadding(dp(8), dp(6), dp(8), dp(6));
            if (index == selected) {
                button.setBackground(rounded(this.dark ? 0xFF2D2E34 : this.surface, dp(7)));
            }
            button.setOnClickListener(view -> {
                Haptics.tap(view);
                NativeTheme.setThemeMode(this.context, this.themeValues[index]);
                this.host.settingsThemeChanged();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) lp.leftMargin = dp(3);
            seg.addView(button, lp);
        }
        row.addView(seg, new LinearLayout.LayoutParams(-2, -2));
        addRowToGroup(group, row, true);
    }

    private void addOneHandSection() {
        addSectionLabel("单手模式");
        LinearLayout group = addGroup();
        final List<LinearLayout> subRows = new ArrayList<>();
        final List<SettingsFlatSwitch> subSwitches = new ArrayList<>();
        final List<TextView> introButtons = new ArrayList<>();

        LinearLayout masterRow = buildRowShell(R.drawable.ic_setting_one_hand, "单手模式",
                "开启后可使用以下单手操作");
        final SettingsFlatSwitch masterSw = new SettingsFlatSwitch(this.context,
                PlaybackSettings.oneHandMode(this.context));
        masterRow.addView(masterSw, new LinearLayout.LayoutParams(dp(46), dp(28)));
        masterRow.setClickable(true);
        masterRow.setFocusable(true);
        masterRow.setOnClickListener(view -> {
            Haptics.tap(view);
            masterSw.toggle();
        });
        addRowToGroup(group, masterRow, true);

        addOneHandSwitchRow(group, subRows, subSwitches, introButtons, R.drawable.ic_setting_half_full,
                "滑动切换半屏 / 全屏", "竖屏视频界面左右、上下滑动切换",
                PlaybackSettings.modeSwipeRaw(this.context),
                (view, checked) -> PlaybackSettings.setModeSwipe(this.context, checked),
                GUIDE_EDGE_SWIPE);
        addOneHandSwitchRow(group, subRows, subSwitches, introButtons, R.drawable.ic_setting_search_swipe,
                "首页滑动打开搜索", "首页左右边缘向内滑动打开搜索",
                PlaybackSettings.searchSwipeRaw(this.context),
                (view, checked) -> PlaybackSettings.setSearchSwipe(this.context, checked),
                GUIDE_SEARCH);
        addOneHandSwitchRow(group, subRows, subSwitches, introButtons, R.drawable.ic_setting_tab_swipe,
                "底部滑动切换标签", "半屏视频下方区域左右滑动切换标签",
                PlaybackSettings.bottomTabSwipeRaw(this.context),
                (view, checked) -> PlaybackSettings.setBottomTabSwipe(this.context, checked),
                0);
        final SettingsFlatSwitch frictionSw = addOneHandSwitchRow(group, subRows, subSwitches, introButtons,
                R.drawable.ic_setting_frictionless, "无摩擦模式", "首页自动滚动，减少手动操作",
                FrictionlessSettings.rawEnabled(this.context),
                (view, checked) -> FrictionlessSettings.setEnabled(this.context, checked),
                GUIDE_FRICTIONLESS);

        final SettingsFlatSlider slider = new SettingsFlatSlider(this.context, this.textColor, this.text2,
                this.track, this.lineStrong);
        slider.configure("滚动速度", speedLabel(FrictionlessSettings.multiplier(this.context)),
                speedFraction(FrictionlessSettings.multiplier(this.context)));
        slider.setOnValueChangedListener(value -> {
            float speed = speedValue(value);
            FrictionlessSettings.setMultiplier(this.context, speed);
            slider.setValueText(speedLabel(speed));
        });
        final LinearLayout sliderRow = addSliderToGroup(group, slider, 45, 14, true);

        final Runnable sync = new Runnable() {
            @Override
            public void run() {
                boolean enabled = masterSw.isChecked();
                for (LinearLayout row : subRows) {
                    row.setEnabled(enabled);
                    row.setClickable(enabled);
                    row.setFocusable(enabled);
                    row.setAlpha(enabled ? 1f : 0.38f);
                }
                for (SettingsFlatSwitch sw : subSwitches) {
                    sw.setEnabled(enabled);
                }
                for (TextView intro : introButtons) {
                    intro.setEnabled(enabled);
                    intro.setClickable(enabled);
                    intro.setFocusable(enabled);
                }
                boolean speedOn = enabled && frictionSw.isChecked();
                slider.setEnabled(speedOn);
                slider.setAlpha(1f);
                sliderRow.setEnabled(speedOn);
                sliderRow.setAlpha(speedOn ? 1f : 0.38f);
            }
        };
        masterSw.setOnCheckedChangeListener((view, checked) -> {
            PlaybackSettings.setOneHandMode(this.context, checked);
            sync.run();
        });
        frictionSw.setOnCheckedChangeListener((view, checked) -> {
            FrictionlessSettings.setEnabled(this.context, checked);
            sync.run();
        });
        sync.run();
    }

    private SettingsFlatSwitch addOneHandSwitchRow(LinearLayout group, List<LinearLayout> rows,
                                                   List<SettingsFlatSwitch> switches, List<TextView> introButtons,
                                                   int iconRes, String title, String desc, boolean checked,
                                                   SettingsFlatSwitch.OnCheckedChangeListener listener, int introGuide) {
        LinearLayout row = buildRowShell(iconRes, title, desc);
        if (introGuide > 0) {
            TextView intro = createIntroButton(introGuide);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-2, -2);
            ilp.rightMargin = dp(8);
            row.addView(intro, ilp);
            introButtons.add(intro);
        }
        final SettingsFlatSwitch sw = new SettingsFlatSwitch(this.context, checked);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw, new LinearLayout.LayoutParams(dp(46), dp(28)));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(view -> {
            if (!sw.isEnabled()) return;
            Haptics.tap(view);
            sw.toggle();
        });
        rows.add(row);
        switches.add(sw);
        addRowToGroup(group, row, true);
        return sw;
    }

    private LinearLayout addSliderToGroup(LinearLayout group, SettingsFlatSlider slider, int leftMarginDp,
                                          int rightMarginDp, boolean withDivider) {
        if (withDivider && group.getChildCount() > 0) {
            View divider = new View(this.context);
            divider.setBackgroundColor(this.line);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.6f)));
            dlp.leftMargin = dp(leftMarginDp);
            group.addView(divider, dlp);
        }
        LinearLayout holder = new LinearLayout(this.context);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setPadding(dp(leftMarginDp), dp(10), dp(rightMarginDp), dp(10));
        holder.addView(slider, new LinearLayout.LayoutParams(-1, -2));
        group.addView(holder, new LinearLayout.LayoutParams(-1, -2));
        return holder;
    }

    private void addAudioSection() {
        addSectionLabel("音效");
        final AudioFxController fx = AudioFxController.get(this.context);

        // Block 1: 均衡器。顶部开关只管理均衡器是否启用。
        LinearLayout eqGroup = addGroup();
        final EqCurveView curve = new EqCurveView(this.context);
        curve.setGains(fx.gains());
        final LinearLayout chips = new LinearLayout(this.context);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        curve.setOnGainChanged((index, value) -> {
            if (!fx.isEnabled()) return;
            fx.setGain(index, value);
            updateEqualizerChips(chips, fx, curve);
        });
        final LinearLayout[] eqBody = new LinearLayout[1];
        addSwitchRow(eqGroup, R.drawable.ic_setting_equalizer, "均衡器", "开启后可调整频段与预设",
                fx.isEnabled(), (view, checked) -> {
                    fx.setEnabled(checked);
                    curve.setEnabled(checked);
                    if (eqBody[0] != null) eqBody[0].setAlpha(checked ? 1f : 0.42f);
                });
        eqBody[0] = buildEqualizerBlock(fx, curve, chips);
        curve.setEnabled(fx.isEnabled());
        eqBody[0].setAlpha(fx.isEnabled() ? 1f : 0.42f);
        addRowToGroup(eqGroup, eqBody[0], false);
        addResetRow(eqGroup, () -> {
            fx.resetEqualizer();
            curve.setGains(fx.gains());
            updateEqualizerChips(chips, fx, curve);
            Toast.makeText(this.context, "均衡器已恢复默认", Toast.LENGTH_SHORT).show();
        });

        // Block 2: 音量统一。
        LinearLayout volumeGroup = addGroup();
        final SettingsFlatSlider unify = new SettingsFlatSlider(this.context, this.textColor, this.text2,
                this.track, this.lineStrong);
        unify.configure("音量统一强度", audioPercent(fx.unifyStrength()), fx.unifyStrength());
        unify.setOnValueChangedListener(value -> {
            fx.setUnifyStrength(value);
            unify.setValueText(audioPercent(value));
        });
        final SettingsFlatSlider gain = new SettingsFlatSlider(this.context, this.textColor, this.text2,
                this.track, this.lineStrong);
        gain.configure("输出增益", audioDb(fx.preamp()), (fx.preamp() + 6f) / 12f);
        gain.setOnValueChangedListener(value -> {
            float db = value * 12f - 6f;
            fx.setPreamp(db);
            gain.setValueText(audioDb(db));
        });
        SettingsFlatSwitch unifySwitch = addSwitchRow(volumeGroup, R.drawable.ic_setting_volume_level, "音量统一",
                "平衡不同视频之间的响度", fx.isUnify(), null);
        unify.setEnabled(fx.isUnify());
        unify.setAlpha(fx.isUnify() ? 1f : 0.38f);
        gain.setEnabled(fx.isUnify());
        gain.setAlpha(fx.isUnify() ? 1f : 0.38f);
        unifySwitch.setOnCheckedChangeListener((view, checked) -> {
            fx.setUnify(checked);
            unify.setEnabled(checked);
            unify.setAlpha(checked ? 1f : 0.38f);
            gain.setEnabled(checked);
            gain.setAlpha(checked ? 1f : 0.38f);
        });
        addSliderToGroup(volumeGroup, unify, 16, 16, true);
        addSliderToGroup(volumeGroup, gain, 16, 16, true);
        addResetRow(volumeGroup, () -> {
            fx.resetVolume();
            unify.setFraction(fx.unifyStrength());
            unify.setValueText(audioPercent(fx.unifyStrength()));
            gain.setFraction((fx.preamp() + 6f) / 12f);
            gain.setValueText(audioDb(fx.preamp()));
            Toast.makeText(this.context, "音量统一已恢复默认", Toast.LENGTH_SHORT).show();
        });
    }

    private void addResetRow(LinearLayout group, Runnable action) {
        TextView row = text("恢复默认设置", 13f, this.accent);
        row.setTypeface(NativeTheme.titleTypeface());
        row.setGravity(Gravity.CENTER);
        row.setMinimumHeight(dp(54));
        row.setPadding(dp(16), dp(15), dp(16), dp(15));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(view -> {
            Haptics.tap(view);
            if (action != null) action.run();
        });
        addRowToGroup(group, row, false);
    }

    private LinearLayout buildEqualizerBlock(final AudioFxController fx, final EqCurveView curve,
                                             final LinearLayout chips) {
        LinearLayout block = new LinearLayout(this.context);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(16), dp(18), dp(12), dp(14));
        LinearLayout.LayoutParams curveLp = new LinearLayout.LayoutParams(-1, dp(190));
        curveLp.topMargin = dp(4);
        block.addView(curve, curveLp);
        TextView hint = text("拖动节点调节频段", 11f, this.text3);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-1, -2);
        hintLp.topMargin = dp(6);
        block.addView(hint, hintLp);
        HorizontalScrollView scroller = new HorizontalScrollView(this.context);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setOverScrollMode(OVER_SCROLL_NEVER);
        chips.setPadding(0, dp(10), dp(4), 0);
        scroller.addView(chips, new FrameLayout.LayoutParams(-2, -2));
        block.addView(scroller, new LinearLayout.LayoutParams(-1, -2));
        updateEqualizerChips(chips, fx, curve);
        return block;
    }

    private void updateEqualizerChips(final LinearLayout chips, final AudioFxController fx, final EqCurveView curve) {
        chips.removeAllViews();
        int selected = fx.preset();
        for (int i = 0; i < AudioFxController.PRESET_NAMES.length; i++) {
            final int index = i;
            boolean active = i == selected;
            TextView chip = text(AudioFxController.PRESET_NAMES[i], 11f, active ? 0xFFFFFFFF : this.textColor);
            chip.setTypeface(NativeTheme.bodyTypeface());
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(13), dp(7), dp(13), dp(7));
            chip.setBackground(rounded(active ? this.accent : this.surfaceSoft, dp(16)));
            chip.setOnClickListener(view -> {
                if (!fx.isEnabled()) return;
                Haptics.tap(view);
                fx.setPreset(index);
                curve.setGains(fx.gains());
                updateEqualizerChips(chips, fx, curve);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) lp.leftMargin = dp(7);
            chips.addView(chip, lp);
        }
    }

    private void addDanmakuSection() {
        addSectionLabel("弹幕");
        LinearLayout group = addGroup();
        addSwitchRow(group, R.drawable.ic_setting_danmaku, "弹幕显示", null,
                DanmakuSettings.enabled(this.context),
                (view, checked) -> DanmakuSettings.setEnabled(this.context, checked));
        this.danmakuWeightValue = addNavRow(group, R.drawable.ic_setting_text_weight, "字体粗细", null,
                DanmakuSettings.weightLabel(DanmakuSettings.weight(this.context)),
                () -> showDanmakuWeightDrawer());
        addDanmakuSlider(group, "不透明度", 0f, 100f, 1f, DanmakuSettings.opacity(this.context),
                value -> String.format(Locale.CHINA, "%.0f%%", value),
                value -> DanmakuSettings.setOpacity(this.context, value));
        addDanmakuSlider(group, "字号", 50f, 150f, 1f, DanmakuSettings.size(this.context),
                value -> String.format(Locale.CHINA, "%.0f%%", value),
                value -> DanmakuSettings.setSize(this.context, value));
        addDanmakuSlider(group, "速度", 50f, 200f, 1f, DanmakuSettings.speed(this.context),
                value -> String.format(Locale.CHINA, "%.1f×", value / 100f),
                value -> DanmakuSettings.setSpeed(this.context, value));
        addDanmakuSlider(group, "显示区域", 5f, 100f, 5f, DanmakuSettings.area(this.context),
                value -> String.format(Locale.CHINA, "%.0f%%", value),
                value -> DanmakuSettings.setArea(this.context, value));
    }

    private void addDanmakuSlider(LinearLayout group, String title, float min, float max, float step,
                                  float current, java.util.function.Function<Float, String> format,
                                  java.util.function.Consumer<Float> setter) {
        final SettingsFlatSlider slider = new SettingsFlatSlider(this.context, this.textColor, this.text2,
                this.track, this.lineStrong);
        float clamped = Math.max(min, Math.min(max, current));
        slider.configure(title, format.apply(clamped), (clamped - min) / (max - min));
        slider.setOnValueChangedListener(fraction -> {
            float raw = min + fraction * (max - min);
            float value = Math.round(raw / step) * step;
            value = Math.max(min, Math.min(max, value));
            slider.setValueText(format.apply(value));
            setter.accept(value);
        });
        addSliderToGroup(group, slider, 45, 14, true);
    }

    // ------------------------------------------------------------------ account

    private void loadAccount(boolean reset) {
        if (!this.host.settingsLoggedIn()) {
            this.accountInfo = null;
            this.accountLoadFailed = false;
            this.accountGeneration++;
            renderAccount();
            return;
        }
        if (reset) {
            this.accountInfo = null;
            this.accountLoadFailed = false;
        }
        if (this.accountInfo == null) this.accountInfo = loadCachedAccount();
        final boolean hadInfo = this.accountInfo != null;
        if (!hadInfo) renderAccount();
        final int generation = ++this.accountGeneration;
        new Thread(() -> {
            final JSONObject result = this.host.settingsAccount();
            if (result != null && result.optBoolean("ok", false)) {
                try {
                    NativeTheme.prefs(this.context).edit()
                            .putString(KEY_ACCOUNT_CACHE, result.toString()).apply();
                } catch (Throwable ignored) {
                }
                if (result.optBoolean("loggedIn", false)) {
                    String face = result.optString("face", "");
                    String oldFace = NativeTheme.prefs(this.context).getString(KEY_AVATAR_FACE, "");
                    File file = new File(this.context.getFilesDir(), AVATAR_FILE);
                    if (face.isEmpty()) {
                        NativeTheme.prefs(this.context).edit().remove(KEY_AVATAR_FACE).apply();
                    } else if (!face.equals(oldFace) || !file.exists()) {
                        if (downloadAvatar(face, file)) {
                            NativeTheme.prefs(this.context).edit().putString(KEY_AVATAR_FACE, face).apply();
                        }
                    }
                }
            }
            this.accountMain.post(() -> {
                if (generation != this.accountGeneration) return;
                if (result != null && result.optBoolean("ok", false)) {
                    this.accountInfo = result;
                    this.accountLoadFailed = false;
                } else if (this.accountInfo == null) {
                    this.accountLoadFailed = true;
                }
                renderAccount();
            });
        }, "settings-account").start();
    }

    private JSONObject loadCachedAccount() {
        try {
            String raw = NativeTheme.prefs(this.context).getString(KEY_ACCOUNT_CACHE, "");
            if (raw == null || raw.isEmpty()) return null;
            JSONObject cached = new JSONObject(raw);
            try {
                String uid = new CookieStore(this.context).get("DedeUserID");
                long mid = cached.optLong("mid", 0L);
                if (uid != null && !uid.trim().isEmpty() && mid > 0L
                        && !uid.trim().equals(String.valueOf(mid))) {
                    return null;
                }
            } catch (Throwable ignored) {
            }
            return cached;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void applyAccountAvatar(String face) {
        if (this.accountAvatar == null || this.accountLetter == null) return;
        if (face == null || face.isEmpty()) {
            this.accountAvatar.setImageDrawable(null);
            this.accountLetter.setVisibility(VISIBLE);
            this.avatarFaceApplied = "";
            return;
        }
        this.accountLetter.setVisibility(GONE);
        if (face.equals(this.avatarFaceApplied) && this.accountAvatar.getDrawable() != null) return;
        String cachedFace = NativeTheme.prefs(this.context).getString(KEY_AVATAR_FACE, "");
        File file = new File(this.context.getFilesDir(), AVATAR_FILE);
        if (face.equals(cachedFace) && file.exists()) {
            Bitmap cached = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (cached != null) {
                this.accountAvatar.setImageBitmap(circleAvatar(cached));
                this.avatarFaceApplied = face;
                return;
            }
        }
        this.avatarFaceApplied = face;
        Glide.with(this.context).load(face).transform(new CircleCrop()).into(this.accountAvatar);
    }

    private static Bitmap circleAvatar(Bitmap source) {
        try {
            int size = Math.min(source.getWidth(), source.getHeight());
            if (size <= 0) return source;
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            BitmapShader shader = new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            paint.setShader(shader);
            float r = size / 2f;
            canvas.drawCircle(r, r, r, paint);
            return out;
        } catch (Throwable ignored) {
            return source;
        }
    }

    private static boolean downloadAvatar(String face, File dest) {
        HttpURLConnection conn = null;
        InputStream in = null;
        File tmp = null;
        try {
            URL url = new URL(face);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            conn.setRequestProperty("Referer", "https://www.bilibili.com/");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return false;
            in = conn.getInputStream();
            Bitmap src = BitmapFactory.decodeStream(in);
            if (src == null) return false;
            int w = src.getWidth();
            int h = src.getHeight();
            if (w <= 0 || h <= 0) return false;
            int side = Math.min(w, h);
            Bitmap square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(square);
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            int left = (w - side) / 2;
            int top = (h - side) / 2;
            canvas.drawBitmap(src, new Rect(left, top, left + side, top + side),
                    new Rect(0, 0, side, side), paint);
            if (side != AVATAR_CACHE_SIZE) {
                Bitmap scaled = Bitmap.createScaledBitmap(square, AVATAR_CACHE_SIZE,
                        AVATAR_CACHE_SIZE, true);
                if (scaled != square) square = scaled;
            }
            tmp = new File(dest.getParentFile(), dest.getName() + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                square.compress(Bitmap.CompressFormat.PNG, 100, out);
                out.flush();
            } finally {
                out.close();
            }
            if (dest.exists()) dest.delete();
            if (!tmp.renameTo(dest)) {
                // Fall back to a direct copy if rename is not allowed.
                FileOutputStream direct = new FileOutputStream(dest);
                java.io.FileInputStream copy = new java.io.FileInputStream(tmp);
                try {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = copy.read(buf)) > 0) direct.write(buf, 0, n);
                    direct.flush();
                } finally {
                    copy.close();
                    direct.close();
                }
                tmp.delete();
            }
            return dest.exists();
        } catch (Throwable ignored) {
            return false;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Throwable ignored) {
            }
            if (conn != null) conn.disconnect();
            if (tmp != null && tmp.exists()) tmp.delete();
        }
    }

    private void renderAccount() {
        if (this.accountName == null || this.accountMeta == null || this.accountAvatar == null) return;
        if (!this.host.settingsLoggedIn()) {
            this.accountAvatar.setImageDrawable(null);
            this.accountLetter.setVisibility(VISIBLE);
            this.avatarFaceApplied = "";
            this.accountName.setText("未登录");
            this.accountMeta.setText("登录后查看账号信息");
            this.accountStats.setVisibility(GONE);
            this.accountBadge.setText("未登录");
            this.accountBadge.setTextColor(this.text3);
            this.accountBadge.setBackground(rounded(this.surfaceSoft, dp(999)));
            return;
        }
        JSONObject info = this.accountInfo;
        if (info == null) {
            this.accountAvatar.setImageDrawable(null);
            this.accountLetter.setVisibility(VISIBLE);
            this.avatarFaceApplied = "";
            this.accountName.setText("B 站账号");
            this.accountMeta.setText(this.accountLoadFailed ? "账号信息加载失败" : "正在加载账号信息…");
            this.accountStats.setVisibility(GONE);
            this.accountBadge.setText("已登录");
            this.accountBadge.setTextColor(this.ok);
            this.accountBadge.setBackground(rounded(alpha(this.ok, 0.12f), dp(999)));
            return;
        }
        if (!info.optBoolean("loggedIn", false)) {
            this.accountAvatar.setImageDrawable(null);
            this.accountLetter.setVisibility(VISIBLE);
            this.avatarFaceApplied = "";
            String name = info.optString("name", "");
            this.accountName.setText(name.isEmpty() ? "B 站账号" : name);
            this.accountMeta.setText(info.optBoolean("ok", false) ? "登录状态已失效，请重新登录" : "账号信息加载失败");
            this.accountStats.setVisibility(GONE);
            this.accountBadge.setText("未登录");
            this.accountBadge.setTextColor(this.text3);
            this.accountBadge.setBackground(rounded(this.surfaceSoft, dp(999)));
            return;
        }
        String name = info.optString("name", "");
        this.accountName.setText(name.isEmpty() ? "B 站账号" : name);
        applyAccountAvatar(info.optString("face", ""));
        long mid = info.optLong("mid", 0L);
        int level = info.optInt("level", 0);
        boolean vip = info.optBoolean("vip", false);
        String vipLabel = info.optString("vipLabel", "");
        StringBuilder meta = new StringBuilder();
        if (mid > 0) meta.append("UID ").append(mid);
        if (level > 0) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append("Lv").append(level);
        }
        if (vip) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(vipLabel.isEmpty() ? "大会员" : vipLabel);
        }
        this.accountMeta.setText(meta.length() == 0 ? "已登录" : meta.toString());
        this.accountStats.setVisibility(VISIBLE);
        this.accountStats.setText("硬币 " + NativeTheme.count(info.optLong("coins", 0L))
                + " · 关注 " + NativeTheme.count(info.optLong("following", 0L))
                + " · 粉丝 " + NativeTheme.count(info.optLong("follower", 0L)));
        this.accountBadge.setText("已登录");
        this.accountBadge.setTextColor(this.ok);
        this.accountBadge.setBackground(rounded(alpha(this.ok, 0.12f), dp(999)));
    }

    // ------------------------------------------------------------------ drawers / pickers

    private String adSkipLabel() {
        int mode = PlaybackSettings.adSkipMode(this.context);
        if (mode == PlaybackSettings.AD_SKIP_AUTO) return "自动跳过";
        if (mode == PlaybackSettings.AD_SKIP_ASK) return "弹窗询问";
        return "关闭";
    }

    private String providerSummaryLabel() {
        String name = ProviderStore.providerName(this.context);
        if (name == null || name.trim().isEmpty()) return "未配置";
        return name + (ProviderStore.hasUsableConfig(this.context) ? " · 已连接" : " · 未连接");
    }

    private void showAdSkipDrawer() {
        final String[] labels = {"关闭", "弹窗询问", "自动跳过"};
        showDrawer(labels, PlaybackSettings.adSkipMode(this.context), index -> {
            PlaybackSettings.setAdSkipMode(this.context, index);
            if (this.adSkipValue != null) this.adSkipValue.setText(labels[index]);
        });
    }

    private void showOrientationDrawer() {
        showDrawer(PlaybackOrientation.LABELS, PlaybackOrientation.mode(this.context), index -> {
            PlaybackOrientation.setMode(this.context, index);
            if (this.orientationValue != null) {
                this.orientationValue.setText(PlaybackOrientation.label(this.context, index));
            }
        });
    }

    private void showQualityDrawer() {
        int selected = 3;
        int current = NativeTheme.quality(this.context);
        for (int i = 0; i < this.qualityValues.length; i++) {
            if (this.qualityValues[i] == current) selected = i;
        }
        showDrawer(this.qualityLabels, selected, index -> {
            NativeTheme.setQuality(this.context, this.qualityValues[index]);
            if (this.qualityValue != null) this.qualityValue.setText(this.qualityLabels[index]);
            Toast.makeText(this.context, "已设为 " + this.qualityLabels[index], Toast.LENGTH_SHORT).show();
        });
    }

    private void showLayoutDrawer() {
        showDrawer(this.layoutLabels, HomeFeedLayout.displayIndex(this.context), index -> {
            int mode = HomeFeedLayout.modeAtDisplayIndex(index);
            HomeFeedLayout.setMode(this.context, mode);
            if (this.layoutValue != null) this.layoutValue.setText(this.layoutLabels[index]);
            this.host.settingsLayoutChanged(mode);
            rebuild();
        });
    }

    private void showStoryDrawer() {
        showDrawer(this.storyLabels, HomeFeedLayout.storyIndex(this.context), index -> {
            HomeFeedLayout.setStoryIndex(this.context, index);
            if (this.storyValue != null) this.storyValue.setText(this.storyLabels[index]);
            this.host.settingsStoryModeChanged();
            rebuild();
        });
    }

    private void showDefaultVideoTabDrawer() {
        showDrawer(PlaybackSettings.DEFAULT_VIDEO_TAB_LABELS,
                PlaybackSettings.defaultVideoTabSettingIndex(this.context), index -> {
                    PlaybackSettings.setDefaultVideoTabBySettingIndex(this.context, index);
                    if (this.defaultTabValue != null) {
                        this.defaultTabValue.setText(PlaybackSettings.DEFAULT_VIDEO_TAB_LABELS[index]);
                    }
                });
    }

    private void showDanmakuWeightDrawer() {
        showDrawer(DanmakuSettings.WEIGHT_LABELS, DanmakuSettings.weight(this.context), index -> {
            DanmakuSettings.setWeight(this.context, index);
            if (this.danmakuWeightValue != null) {
                this.danmakuWeightValue.setText(DanmakuSettings.weightLabel(index));
            }
        });
    }

    private void showLogoutDialog() {
        Haptics.tap(this);
        final Dialog dialog = new Dialog(this.context, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout wrap = new LinearLayout(this.context);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout card = new LinearLayout(this.context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable bg = strokeBg(this.surface, dp(20), this.line);
        card.setBackground(bg);
        card.setElevation(dp(14));
        TextView logout = text("退出登录", 15f, this.danger);
        logout.setTypeface(NativeTheme.titleTypeface());
        logout.setGravity(Gravity.CENTER);
        logout.setBackground(rounded(this.surfaceSoft, dp(14)));
        logout.setClickable(true);
        logout.setFocusable(true);
        logout.setOnClickListener(view -> {
            Haptics.tap(view);
            dialog.dismiss();
            this.host.settingsLogout();
        });
        card.addView(logout, new LinearLayout.LayoutParams(-1, dp(54)));
        wrap.addView(card, new LinearLayout.LayoutParams(-1, -2));
        dialog.setContentView(wrap);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = Math.min(this.getResources().getDisplayMetrics().widthPixels - dp(48), dp(286));
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.CENTER;
            lp.dimAmount = 0.35f;
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setAttributes(lp);
            window.setLayout(lp.width, WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showCachePanel() {
        CachePanel.show(this.context, this::rebuild);
    }

    private void showDrawer(final String[] labels, int selected, final Picker picker) {
        Haptics.tap(this);
        if (this.drawer != null && this.drawer.isShowing()) {
            try {
                this.drawer.dismiss();
            } catch (Throwable ignored) {
            }
        }
        final SideLyingDialog dialog = new SideLyingDialog(this.context, android.R.style.Theme_Translucent_NoTitleBar);
        this.drawer = dialog;

        LinearLayout sheet = new LinearLayout(this.context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setClickable(true);
        sheet.setPadding(dp(10), dp(8), dp(10), dp(12) + navigationBar());
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(this.surface);
        sheetBg.setCornerRadii(new float[]{dp(24), dp(24), dp(24), dp(24), 0, 0, 0, 0});
        sheetBg.setStroke(Math.max(1, dp(0.6f)), this.line);
        sheet.setBackground(sheetBg);
        sheet.setElevation(dp(12));

        View grip = new View(this.context);
        grip.setBackground(rounded(this.track, dp(4)));
        LinearLayout.LayoutParams gripLp = new LinearLayout.LayoutParams(dp(34), dp(4));
        gripLp.gravity = Gravity.CENTER_HORIZONTAL;
        gripLp.topMargin = dp(2);
        gripLp.bottomMargin = dp(12);
        sheet.addView(grip, gripLp);

        TextView title = text("选择", 15f, this.textColor);
        title.setTypeface(NativeTheme.boldTypeface());
        title.setPadding(dp(10), 0, dp(10), dp(10));
        sheet.addView(title, new LinearLayout.LayoutParams(-1, -2));

        final boolean[] closed = {false};

        final Runnable close = () -> {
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
        };

        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            boolean active = index == selected;
            LinearLayout option = new LinearLayout(this.context);
            option.setOrientation(LinearLayout.HORIZONTAL);
            option.setGravity(Gravity.CENTER_VERTICAL);
            option.setPadding(dp(12), 0, dp(12), 0);
            option.setClickable(true);
            option.setBackground(rounded(active ? this.accentSoft : 0, dp(13)));
            TextView label = text(labels[i], 13.5f, active ? this.accent : this.textColor);
            if (active) label.setTypeface(NativeTheme.titleTypeface());
            option.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView tick = text("✓", 15f, this.accent);
            tick.setTypeface(NativeTheme.boldTypeface());
            tick.setVisibility(active ? VISIBLE : INVISIBLE);
            option.addView(tick, new LinearLayout.LayoutParams(-2, -2));
            option.setOnClickListener(view -> {
                Haptics.tap(view);
                close.run();
                picker.onPick(index);
            });
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-1, dp(48));
            olp.bottomMargin = dp(2);
            sheet.addView(option, olp);
        }

        TextView cancel = text("取消", 13f, this.text2);
        cancel.setTypeface(NativeTheme.titleTypeface());
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(rounded(this.surfaceSoft, dp(13)));
        cancel.setOnClickListener(view -> {
            Haptics.tap(view);
            close.run();
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(-1, dp(46));
        cancelLp.topMargin = dp(8);
        sheet.addView(cancel, cancelLp);

        final DrawerDragRoot root = new DrawerDragRoot(this.context, sheet, null, () -> {
            try {
                if (dialog.isShowing()) dialog.dismiss();
            } catch (Throwable ignored) {
            }
        });
        root.setBackgroundColor(0x66000000);
        root.setOnClickListener(view -> {
            if (sheet.getParent() instanceof DrawerDragRoot) {
                ((DrawerDragRoot) sheet.getParent()).dismissAnimated();
            } else {
                close.run();
            }
        });
        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(-1, -2);
        sheetLp.gravity = Gravity.BOTTOM;
        root.addView(sheet, sheetLp);
        sheet.setTranslationY(getResources().getDisplayMetrics().heightPixels);

        dialog.setOnDismissListener(d -> {
            if (this.drawer == dialog) this.drawer = null;
        });
        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setDimAmount(0f);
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
        root.post(() -> root.animateIn());
    }

    // ------------------------------------------------------------------ helpers

    private ImageView chevronView() {
        ImageView view = new ImageView(this.context);
        view.setImageResource(R.drawable.ic_mock_chevron);
        view.setColorFilter(this.text3);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return view;
    }

    private TextView text(String value, float sizeDp, int color) {
        TextView view = new TextView(this.context);
        view.setText(value == null ? "" : value);
        // The mockup is laid out in CSS pixels at 1x; use density-scaled pixels so system font scaling
        // cannot inflate row text and distort the carefully tuned settings row heights.
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        return view;
    }

    private GradientDrawable rounded(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private GradientDrawable strokeBg(int color, float radius, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        drawable.setStroke(Math.max(1, dp(0.6f)), strokeColor);
        return drawable;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        return drawable;
    }

    private static int alpha(int color, float factor) {
        int a = Math.round(((color >>> 24) & 0xFF) * factor);
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, a))) << 24);
    }

    private String qualityLabel(int qn) {
        if (qn >= 116) return "1080P60";
        if (qn >= 112) return "1080P+";
        if (qn >= 80) return "1080P";
        if (qn >= 74) return "720P60";
        if (qn >= 64) return "720P";
        if (qn >= 32) return "480P";
        return "360P";
    }

    private static String audioPercent(float value) {
        return Math.round(value * 100f) + "%";
    }

    private static String audioDb(float value) {
        return (value > 0f ? "+" : "") + String.format(Locale.CHINA, "%.1f", value) + " dB";
    }

    private static float speedFraction(float speed) {
        return Math.max(0f, Math.min(1f, (speed - FrictionlessSettings.SPEED_MIN)
                / (FrictionlessSettings.SPEED_MAX - FrictionlessSettings.SPEED_MIN)));
    }

    private static float speedValue(float fraction) {
        float f = Math.max(0f, Math.min(1f, fraction));
        return FrictionlessSettings.SPEED_MIN
                + f * (FrictionlessSettings.SPEED_MAX - FrictionlessSettings.SPEED_MIN);
    }

    private static String speedLabel(float value) {
        return String.format(Locale.CHINA, "%.1f×", value);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int navigationBar() {
        int id = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : dp(20);
    }
}
