package com.biibiagent.app;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/**
 * Shared input shell used by drawer chat, new-chat and video Q&amp;A.
 * It carries no fill: a low-radius outline sits directly on the shared frosted
 * drawer sheet so every part samples one backdrop.
 */
final class FrostedInputBox {
    static final float HEIGHT_DP = 54.0f;
    static final float RADIUS_DP = 6.0f;

    final FrameLayout frame;
    final LinearLayout row;
    private final Context context;
    private boolean rounded;

    FrostedInputBox(Context context, View source, boolean dark) {
        this.context = context;
        this.frame = new FrameLayout(context);
        this.frame.setClipChildren(true);
        this.row = new LinearLayout(context);
        this.row.setOrientation(LinearLayout.HORIZONTAL);
        this.row.setGravity(Gravity.CENTER_VERTICAL);
        this.row.setPadding(NativeTheme.dp(context, 12.0f), 0, NativeTheme.dp(context, 5.0f), 0);
        this.frame.addView(this.row, new FrameLayout.LayoutParams(-1, -1));
        applyTheme(dark, source);
    }

    /** Rounded pill input with a solid surface, as used by the new-chat panel. */
    void setRounded(boolean value) {
        if (this.rounded == value) return;
        this.rounded = value;
        applyTheme(NativeTheme.isDark(context), null);
    }

    void applyTheme(boolean dark, View source) {
        if (this.rounded) {
            GradientDrawable pill = NativeTheme.rounded(dark ? 0xFF1B1C21 : 0xFFFFFFFF,
                NativeTheme.dp(context, 22.0f));
            pill.setStroke(Math.max(1, NativeTheme.dp(context, 0.8f)),
                dark ? 0x24FFFFFF : 0xFFE7E8ED);
            this.frame.setBackground(pill);
            this.frame.setClipToOutline(true);
            this.frame.setElevation(0f);
            this.frame.setForeground(null);
            return;
        }
        // Border only (no fill / blur layer); the drawer frosted backdrop shows through.
        GradientDrawable border = NativeTheme.rounded(0, NativeTheme.dp(context, RADIUS_DP));
        border.setStroke(Math.max(1, NativeTheme.dp(context, 0.8f)),
            NativeTheme.hairline(context, dark));
        this.frame.setBackground(border);
        this.frame.setClipToOutline(false);
        this.frame.setElevation(0f);
        this.frame.setForeground(null);
    }

    void setSource(View source) {
    }
}
