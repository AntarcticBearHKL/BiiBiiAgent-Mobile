package com.biibiagent.app;

import android.content.Context;

/** Home recommendation source: official Web WBI endpoint or official App feed endpoint. */
final class FeedSourceSettings {
    private static final String KEY = "home_feed_source";
    static final String WEB = "web";
    static final String APP = "app";
    static final String[] LABELS = {"B站 Web（WBI）", "官方 App（游客）"};
    private static final String[] VALUES = {WEB, APP};

    private FeedSourceSettings() {
    }

    static String source(Context context) {
        // Home recommendations are fixed to the Bilibili web (WBI) source;
        // any older stored app-feed preference is ignored.
        return WEB;
    }

    static boolean useApp(Context context) {
        return false;
    }

    static void setSource(Context context, String value) {
        NativeTheme.prefs(context).edit().putString(KEY, WEB).apply();
    }

    static int index(Context context) {
        return useApp(context) ? 1 : 0;
    }

    static String title(Context context) {
        return LABELS[index(context)];
    }

    static String valueAt(int index) {
        return VALUES[index == 1 ? 1 : 0];
    }
}
