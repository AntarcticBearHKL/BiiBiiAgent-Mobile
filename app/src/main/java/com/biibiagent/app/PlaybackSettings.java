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
    static final String KEY_SKIP_AD = "playback_skip_ad";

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

    static boolean modeSwipe(Context context) {
        return NativeTheme.prefs(context).getBoolean(KEY_MODE_SWIPE, true);
    }

    static void setModeSwipe(Context context, boolean value) {
        NativeTheme.prefs(context).edit().putBoolean(KEY_MODE_SWIPE, value).apply();
    }

    static boolean searchSwipe(Context context) {
        return NativeTheme.prefs(context).getBoolean(KEY_SEARCH_SWIPE, true);
    }

    static void setSearchSwipe(Context context, boolean value) {
        NativeTheme.prefs(context).edit().putBoolean(KEY_SEARCH_SWIPE, value).apply();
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

    static boolean skipAd(Context context) {
        return adSkipMode(context) == AD_SKIP_AUTO;
    }

    static void setSkipAd(Context context, boolean value) {
        setAdSkipMode(context, value ? AD_SKIP_AUTO : AD_SKIP_OFF);
    }
}
