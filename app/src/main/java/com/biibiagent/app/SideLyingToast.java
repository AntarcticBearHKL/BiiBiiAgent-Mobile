package com.biibiagent.app;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;

final class SideLyingToast {
    private static final long HOLD_MS = 1650;
    private static WeakReference<View> active = new WeakReference<>(null);

    private SideLyingToast() {
    }

    static void show(Context context, FrameLayout frameLayout, int mode) {
        if (frameLayout == null) {
            return;
        }
        View previous = active.get();
        if (previous != null && (previous.getParent() instanceof FrameLayout)) {
            ((FrameLayout) previous.getParent()).removeView(previous);
        }
        final LinearLayout card = new LinearLayout(context);
        card.setOrientation(1);
        card.setGravity(17);
        card.setPadding(dp(context, 26.0f), dp(context, 15.0f), dp(context, 26.0f), dp(context, 15.0f));
        card.setMinimumWidth(dp(context, 236.0f));
        card.setMinimumHeight(dp(context, 64.0f));
        card.setAlpha(0.0f);
        card.setScaleX(0.9f);
        card.setScaleY(0.9f);
        card.setClickable(false);
        card.setFocusable(false);
        card.setElevation(dp(context, 12.0f));
        // Orientation-mode popup uses a solid surface instead of a translucent tint.
        GradientDrawable background = NativeTheme.rounded(NativeTheme.drawerSheet(context), dp(context, 18.0f));
        card.setBackground(background);
        TextView title = new TextView(context);
        title.setText(PlaybackOrientation.label(context, mode));
        title.setTextColor(NativeTheme.navBlue(context));
        title.setTextSize(2, 16.0f);
        title.setTypeface(NativeTheme.titleTypeface());
        title.setGravity(17);
        title.setSingleLine(true);
        card.addView(title, new LinearLayout.LayoutParams(-2, -2));
        TextView subtitle = new TextView(context);
        subtitle.setText(PlaybackOrientation.description(context, mode));
        subtitle.setTextColor(NativeTheme.isDark(context) ? 0xFFD8DCE6 : 0xFF4B5563);
        subtitle.setTextSize(2, 12.0f);
        subtitle.setTypeface(NativeTheme.bodyTypeface());
        subtitle.setGravity(17);
        subtitle.setSingleLine(true);
        LinearLayout.LayoutParams subtitleLp = new LinearLayout.LayoutParams(-2, -2);
        subtitleLp.topMargin = dp(context, 5.0f);
        card.addView(subtitle, subtitleLp);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2);
        params.gravity = 17;
        frameLayout.addView(card, params);
        frameLayout.bringChildToFront(card);
        active = new WeakReference<>(card);
        card.animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f).setDuration(340L).setInterpolator(new OvershootInterpolator(0.9f)).start();
        card.postDelayed(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                SideLyingToast.lambda$show$1(card);
            }
        }, HOLD_MS);
    }

    static /* synthetic */ void lambda$show$1(final LinearLayout card) {
        if (active.get() != card) {
            return;
        }
        card.animate().alpha(0.0f).scaleX(0.96f).scaleY(0.96f).setDuration(220L).setInterpolator(new AccelerateInterpolator()).withEndAction(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                SideLyingToast.lambda$show$0(card);
            }
        }).start();
    }

    static /* synthetic */ void lambda$show$0(LinearLayout card) {
        if (card.getParent() instanceof FrameLayout) {
            ((FrameLayout) card.getParent()).removeView(card);
        }
        if (active.get() == card) {
            active = new WeakReference<>(null);
        }
    }

    private static int dp(Context context, float value) {
        return NativeTheme.dp(context, value);
    }
}
