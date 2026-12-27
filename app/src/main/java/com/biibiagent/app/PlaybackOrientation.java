package com.biibiagent.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Explicit playback orientation policy with two user-selected modes.
 *
 *   FREE   自由模式：跟随手机方向，横过来直接进入横屏全屏。
 *   POPUP  弹窗模式：手机横过来时保持竖屏，底部抽屉的三个切换变成
 *          「横屏观看」按钮；点击才进入横屏全屏，左右滑动按钮可关闭。
 *
 * No posture inference is done. Physical landscape detection is only used in
 * POPUP mode to reveal that drawer button.
 */
final class PlaybackOrientation {
    static final int FREE = 0;
    static final int POPUP = 1;

    static final String[] LABELS = {"自由模式", "弹窗模式"};
    static final String[] SHORT_LABELS = {"自由", "弹窗"};
    static final String[] DESCRIPTIONS = {
        "跟随手机方向，横过来直接进入横屏全屏",
        "手机横过来保持竖屏，在底部抽屉点击「横屏观看」才横屏"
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
        // Old builds stored 0=auto, 1=portrait, 2=landscape. Mapping 1 to
        // POPUP and 0/2 to FREE migrates without an extra preferences step.
        return mode == POPUP ? POPUP : FREE;
    }

    static int mode(Context context) {
        SharedPreferences prefs = NativeTheme.prefs(context);
        if (prefs.contains(KEY)) return clamp(prefs.getInt(KEY, FREE));
        return prefs.getBoolean(LEGACY_SIDE_LYING_KEY, false) ? POPUP : FREE;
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
        return mode == FREE ? POPUP : FREE;
    }

    static int cycle(Context context) {
        int nextMode = next(mode(context));
        setMode(context, nextMode);
        return nextMode;
    }

    /**
     * Base requested orientation. Both modes start portrait; FREE-mode landscape
     * is driven by MainActivity's orientation listener so reverse portrait
     * (upside-down portrait, front camera at bottom) is never used.
     */
    static int requestedOrientation(int mode) {
        return ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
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
        return mode == POPUP ? R.drawable.ic_orientation_popup : R.drawable.ic_orientation_auto;
    }

    static void addListener(Listener listener) {
        if (listener != null) listeners.add(new WeakReference<>(listener));
    }
}
