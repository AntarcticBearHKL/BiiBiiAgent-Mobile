package com.biibiagent.app;

import android.content.Context;
import android.os.Build;
import android.widget.FrameLayout;

final class SideLyingToggle {
    private SideLyingToggle() {
    }

    /** Legacy two-finger shortcut: cycle the explicit playback orientation mode. */
    static void toggle(Context context, FrameLayout host) {
        int mode = PlaybackOrientation.cycle(context);
        if (host != null) {
            host.performHapticFeedback(Build.VERSION.SDK_INT >= 30 ? 16 : 1);
            SideLyingToast.show(context, host, mode);
        }
    }
}
