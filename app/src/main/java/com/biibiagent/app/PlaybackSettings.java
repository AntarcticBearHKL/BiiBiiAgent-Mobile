package com.biibiagent.app;

import android.content.Context;

/* JADX INFO: loaded from: classes3.dex */
final class PlaybackSettings {
    static final String KEY_AUTO_PLAY = "playback_auto_play";
    static final String KEY_AD_SKIP_MODE = "playback_ad_skip_mode";
    static final int AD_SKIP_OFF = 0;
    static final int AD_SKIP_ASK = 1;
    static final int AD_SKIP_AUTO = 2;
    static final String KEY_LOCK_SCREEN = "playback_lock_screen";
    static final String KEY_PIP = "playback_pip";
    static final String KEY_MODE_SWIPE = "playback_mode_swipe";
    static final String KEY_SEARCH_SWIPE = "feed_search_swipe";
    static final String KEY_ONE_HAND = "one_hand_mode";
    static final String KEY_BOTTOM_TAB_SWIPE = "playback_bottom_tab_swipe";
    static final String KEY_SKIP_AD = "playback_skip_ad";
    static final String KEY_DEFAULT_VIDEO_TAB = "playback_default_video_tab";
    static final String DEFAULT_VIDEO_TAB_DETAIL = "detail";
    static final String DEFAULT_VIDEO_TAB_COMMENTS = "comments";
    static final String DEFAULT_VIDEO_TAB_RELATED = "related";
    static final String[] DEFAULT_VIDEO_TAB_LABELS = {"详情", "评论", "相关"};
    private static final String[] DEFAULT_VIDEO_TAB_VALUES = {
        DEFAULT_VIDEO_TAB_DETAIL, DEFAULT_VIDEO_TAB_COMMENTS, DEFAULT_VIDEO_TAB_RELATED
    };

    private PlaybackSettings() {
    }

    static boolean autoPlay(Context context) {
        return NativeTheme.prefs(context).getBoolean(KEY_AUTO_PLAY, true);
    }

    static void setAutoPlay(Context context, boolean value) {
        NativeTheme.prefs(context).edit().putBoolean(KEY_AUTO_PLAY, value).apply();
    }

    static boolean pip(Context context) {
        return NativeTheme.prefs(context).getBoolean(KEY_PIP, true);
    }

    static void setPip(Context context, boolean value) {
        NativeTheme.prefs(context).edit().putBoolean(KEY_PIP, value).apply();
    }

    static boolean lockScreen(Context context) {
        return NativeTheme.prefs(context).getBoolean(KEY_LOCK_SCREEN, true);
    }

    static void setLockScreen(Context context, boolean value) {
        NativeTheme.prefs(context).edit().putBoolean(KEY_LOCK_SCREEN, value).apply();
    }

    static boolean oneHandMode(Context context) {
        return NativeTheme.prefs(context).getBoolean(KEY_ONE_HAND, true);
    }

    static void setOneHandMode(Context context, boolean value) {
        NativeTheme.prefs(context).edit().putBoolean(KEY_ONE_HAND, value).apply();
    }

    static boolean modeSwipeRaw(Context context) {
        return NativeTheme.prefs(context).getBoolean(KEY_MODE_SWIPE, true);
    }

    static boolean modeSwipe(Context context) {
        return oneHandMode(context) && modeSwipeRaw(context);
    }

    static void setModeSwipe(Context context, boolean value) {
        NativeTheme.prefs(context).edit().putBoolean(KEY_MODE_SWIPE, value).apply();
    }

    static boolean searchSwipeRaw(Context context) {
        return NativeTheme.prefs(context).getBoolean(KEY_SEARCH_SWIPE, true);
    }

    static boolean searchSwipe(Context context) {
        return oneHandMode(context) && searchSwipeRaw(context);
    }

    static void setSearchSwipe(Context context, boolean value) {
        NativeTheme.prefs(context).edit().putBoolean(KEY_SEARCH_SWIPE, value).apply();
    }

    static boolean bottomTabSwipeRaw(Context context) {
        return NativeTheme.prefs(context).getBoolean(KEY_BOTTOM_TAB_SWIPE, true);
    }

    static boolean bottomTabSwipe(Context context) {
        return oneHandMode(context) && bottomTabSwipeRaw(context);
    }

    static void setBottomTabSwipe(Context context, boolean value) {
        NativeTheme.prefs(context).edit().putBoolean(KEY_BOTTOM_TAB_SWIPE, value).apply();
    }

    static int adSkipMode(Context context) {
        if (NativeTheme.prefs(context).contains(KEY_AD_SKIP_MODE)) {
            int mode = NativeTheme.prefs(context).getInt(KEY_AD_SKIP_MODE, AD_SKIP_AUTO);
            return mode >= AD_SKIP_OFF && mode <= AD_SKIP_AUTO ? mode : AD_SKIP_AUTO;
        }
        return NativeTheme.prefs(context).getBoolean(KEY_SKIP_AD, true) ? AD_SKIP_AUTO : AD_SKIP_OFF;
    }

    static void setAdSkipMode(Context context, int mode) {
        int value = Math.max(AD_SKIP_OFF, Math.min(AD_SKIP_AUTO, mode));
        NativeTheme.prefs(context).edit()
                .putInt(KEY_AD_SKIP_MODE, value)
                .putBoolean(KEY_SKIP_AD, value == AD_SKIP_AUTO)
                .apply();
    }

    static String defaultVideoTab(Context context) {
        String value = NativeTheme.prefs(context).getString(KEY_DEFAULT_VIDEO_TAB, DEFAULT_VIDEO_TAB_COMMENTS);
        if (DEFAULT_VIDEO_TAB_DETAIL.equals(value) || DEFAULT_VIDEO_TAB_RELATED.equals(value)) return value;
        return DEFAULT_VIDEO_TAB_COMMENTS;
    }

    static int defaultVideoTabSettingIndex(Context context) {
        String value = defaultVideoTab(context);
        if (DEFAULT_VIDEO_TAB_DETAIL.equals(value)) return 0;
        if (DEFAULT_VIDEO_TAB_RELATED.equals(value)) return 2;
        return 1;
    }

    static String defaultVideoTabLabel(Context context) {
        return DEFAULT_VIDEO_TAB_LABELS[defaultVideoTabSettingIndex(context)];
    }

    /** 0 = 详情, 1 = 评论, 2 = 相关. Returns the PlayerOverlay tab constant. */
    static int defaultVideoTabOverlayIndex(Context context) {
        String value = defaultVideoTab(context);
        if (DEFAULT_VIDEO_TAB_DETAIL.equals(value)) return 0;
        if (DEFAULT_VIDEO_TAB_RELATED.equals(value)) return 3;
        return 1;
    }

    static void setDefaultVideoTabBySettingIndex(Context context, int index) {
        int safe = Math.max(0, Math.min(DEFAULT_VIDEO_TAB_VALUES.length - 1, index));
        NativeTheme.prefs(context).edit().putString(KEY_DEFAULT_VIDEO_TAB, DEFAULT_VIDEO_TAB_VALUES[safe]).apply();
    }

    static boolean skipAd(Context context) {
        return adSkipMode(context) == AD_SKIP_AUTO;
    }

    static void setSkipAd(Context context, boolean value) {
        setAdSkipMode(context, value ? AD_SKIP_AUTO : AD_SKIP_OFF);
    }
}
