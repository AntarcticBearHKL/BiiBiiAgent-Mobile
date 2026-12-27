package com.biibiagent.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Explicit playback orientation policy.
 *
 * Posture (normal / lying on back / lying on side) cannot be inferred reliably
 * from motion sensors, so the player never guesses it. Instead the user picks
 * one of three modes and the player only applies that mode:
 *
 *   AUTO      跟随手机物理方向：竖持竖屏，横过来自动进入横屏全屏（FULL_SENSOR）
 *   PORTRAIT  锁定竖屏：永远保持竖屏，侧躺时也不会自动横屏
 *   LANDSCAPE 锁定横屏：永远保持横屏（左右横屏跟随重力方向，不锁死单侧）
 *
 * The mode is stored globally and used only while the player page is visible;
 * normal app pages stay portrait.
 */
final class PlaybackOrientation {
    static final int AUTO = 0;
    static final int PORTRAIT = 1;
    static final int LANDSCAPE = 2;

    static final String[] LABELS = {"自动横屏", "锁定竖屏", "锁定横屏"};
    static final String[] SHORT_LABELS = {"自动", "竖屏", "横屏"};
    static final String[] DESCRIPTIONS = {
        "跟随手机方向，横过来自动进入横屏",
        "始终竖屏，侧躺时不再自动横屏",
        "始终横屏，适合固定横屏观看"
    };

    private static final String KEY = "playback_orientation_mode";
    private static final String LEGACY_SIDE_LYING_KEY = "side_lying";
    private static final List<WeakReference<Listener>> listeners = new ArrayList<>();

    interface Listener {
        void onPlaybackOrientationChanged(int mode);
    }

    private PlaybackOrientation() {
    }

    static int clamp(int mode) {
        return mode < AUTO || mode > LANDSCAPE ? AUTO : mode;
    }

    static int mode(Context context) {
        SharedPreferences prefs = NativeTheme.prefs(context);
        if (prefs.contains(KEY)) return clamp(prefs.getInt(KEY, AUTO));
        // Old boolean side-lying mode meant "keep portrait when the phone is
        // sideways"; migrate it to explicit portrait lock instead of guessing.
        return prefs.getBoolean(LEGACY_SIDE_LYING_KEY, false) ? PORTRAIT : AUTO;
    }

    static void setMode(Context context, int value) {
        int next = clamp(value);
        SharedPreferences prefs = NativeTheme.prefs(context);
        boolean hadKey = prefs.contains(KEY);
        int current = mode(context);
        if (hadKey && current == next) return;
        prefs.edit().putInt(KEY, next).apply();
        if (current == next) return;
        List<WeakReference<Listener>> copy = new ArrayList<>(listeners);
        for (WeakReference<Listener> reference : copy) {
            Listener listener = reference.get();
            if (listener == null) {
                listeners.remove(reference);
            } else {
                listener.onPlaybackOrientationChanged(next);
            }
        }
    }

    static int next(int mode) {
        int value = clamp(mode) + 1;
        return value > LANDSCAPE ? AUTO : value;
    }

    static int cycle(Context context) {
        int nextMode = next(mode(context));
        setMode(context, nextMode);
        return nextMode;
    }

    /** Requested Activity orientation for the player under one explicit mode. */
    static int requestedOrientation(int mode) {
        switch (clamp(mode)) {
            case PORTRAIT:
                return ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
            case LANDSCAPE:
                return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
            default:
                return ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR;
        }
    }

    static String label(Context context, int mode) {
        return LABELS[clamp(mode)];
    }

    static String label(Context context) {
        return label(context, mode(context));
    }

    static String shortLabel(Context context, int mode) {
        return SHORT_LABELS[clamp(mode)];
    }

    static String shortLabel(Context context) {
        return shortLabel(context, mode(context));
    }

    static String description(Context context, int mode) {
        return DESCRIPTIONS[clamp(mode)];
    }

    static String description(Context context) {
        return description(context, mode(context));
    }

    static int iconRes(int mode) {
        switch (clamp(mode)) {
            case PORTRAIT:
                return R.drawable.ic_orientation_portrait;
            case LANDSCAPE:
                return R.drawable.ic_orientation_landscape;
            default:
                return R.drawable.ic_orientation_auto;
        }
    }

    static void addListener(Listener listener) {
        if (listener != null) listeners.add(new WeakReference<>(listener));
    }
}
