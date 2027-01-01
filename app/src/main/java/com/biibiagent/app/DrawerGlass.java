package com.biibiagent.app;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.FrameLayout;

/** Shared frosted-glass backdrop helpers for dialog-hosted drawers. */
final class DrawerGlass {
    private DrawerGlass() {
    }

    /** Rounded top clip with a solid sheet color and deliberately no stroke. */
    static GradientDrawable clipBackground(Context context) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(NativeTheme.drawerSheet(context, NativeTheme.isDark(context)));
        float radius = NativeTheme.dp(context, 28.0f);
        background.setCornerRadii(new float[]{radius, radius, radius, radius, 0.0f, 0.0f, 0.0f, 0.0f});
        return background;
    }

    static FrostedBackdropView backdrop(Context context) {
        FrostedBackdropView blur = new FrostedBackdropView(context);
        blur.setBlurRadiusDp(NativeTheme.DRAWER_BLUR_DP);
        blur.setGpuBlurEnabled(false);
        blur.setTint(NativeTheme.drawerTint(context, NativeTheme.isDark(context)));
        View source = activitySource(context);
        if (source != null) {
            blur.setSource(source);
        }
        return blur;
    }

    /**
     * Wrap bottom-drawer dialog content in the same solid sheet used by the
     * shared AI drawer: pure surface color, 28dp top corners, no blur/frost.
     */
    static FrameLayout wrapSheet(Context context, View content) {
        FrameLayout frame = new FrameLayout(context);
        frame.setBackground(clipBackground(context));
        frame.setClipChildren(true);
        frame.setClipToOutline(true);
        // Elevation casts a rounded outer shadow that follows the rounded outline.
        frame.setElevation(NativeTheme.dp(context, 10.0f));
        frame.addView(content, new FrameLayout.LayoutParams(-1, -2));
        return frame;
    }

    static View activitySource(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof Activity) {
                Activity activity = (Activity) current;
                if (activity.getWindow() != null) {
                    View decor = activity.getWindow().getDecorView();
                    if (decor != null) return decor;
                }
                return activity.findViewById(android.R.id.content);
            }
            Context base = ((ContextWrapper) current).getBaseContext();
            if (base == null || base == current) break;
            current = base;
        }
        return null;
    }
}
