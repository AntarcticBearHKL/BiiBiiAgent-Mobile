package com.biibiagent.app;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.animation.LinearInterpolator;

/**
 * Animated pink gradient used when the bottom drawer turns into the
 * "横屏观看" call-to-action. The gradient slowly drifts sideways; the optional
 * edge feather makes the pink glow dissolve towards both sides instead of
 * ending in a hard rectangle.
 */
final class PinkGradientDrawable extends Drawable {
    private static final int[] PINK_COLORS = {
        0xFFF25C8B, 0xFFFB7299, 0xFFFF9BBB, 0xFFFB7299, 0xFFF25C8B,
    };
    private static final long DURATION_MS = 4200L;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PorterDuffXfermode maskXfer = new PorterDuffXfermode(PorterDuff.Mode.DST_IN);
    private final Matrix matrix = new Matrix();
    private boolean featherEdges;
    private int shaderWidth;
    private int shaderHeight;
    private LinearGradient pinkShader;
    private LinearGradient maskShader;
    private boolean shaderFeather;
    private ValueAnimator animator;
    private float phase;

    PinkGradientDrawable() {
        paint.setStyle(Paint.Style.FILL);
        maskPaint.setStyle(Paint.Style.FILL);
        maskPaint.setXfermode(maskXfer);
    }

    void setFeatherEdges(boolean feather) {
        if (this.featherEdges == feather) return;
        this.featherEdges = feather;
        rebuildShader();
        invalidateSelf();
    }

    void start() {
        if (animator != null && animator.isStarted()) return;
        animator = ValueAnimator.ofFloat(0.0f, 1.0f);
        animator.setDuration(DURATION_MS);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                phase = (Float) animation.getAnimatedValue();
                applyPhase();
                invalidateSelf();
            }
        });
        animator.start();
    }

    void stop() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        phase = 0.0f;
        applyPhase();
    }

    @Override
    protected void onBoundsChange(android.graphics.Rect bounds) {
        super.onBoundsChange(bounds);
        rebuildShader();
        applyPhase();
    }

    private void rebuildShader() {
        int width = getBounds().width();
        int height = getBounds().height();
        if (width <= 0 || height <= 0) {
            pinkShader = null;
            maskShader = null;
            paint.setShader(null);
            maskPaint.setShader(null);
            shaderWidth = width;
            shaderHeight = height;
            return;
        }
        if (width == shaderWidth && height == shaderHeight && pinkShader != null
            && shaderFeather == featherEdges) {
            return;
        }
        shaderWidth = width;
        shaderHeight = height;
        shaderFeather = featherEdges;
        pinkShader = new LinearGradient(0.0f, 0.0f, width, 0.0f,
            PINK_COLORS, null, Shader.TileMode.MIRROR);
        paint.setShader(pinkShader);
        if (featherEdges) {
            maskShader = new LinearGradient(0.0f, 0.0f, width, 0.0f,
                new int[]{0x00FFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0x00FFFFFF},
                new float[]{0.0f, 0.22f, 0.78f, 1.0f}, Shader.TileMode.CLAMP);
            maskPaint.setShader(maskShader);
        } else {
            maskShader = null;
            maskPaint.setShader(null);
        }
    }

    private void applyPhase() {
        if (shaderWidth <= 0) return;
        matrix.setTranslate(-phase * shaderWidth, 0.0f);
        if (pinkShader != null) pinkShader.setLocalMatrix(matrix);
    }

    @Override
    public void draw(Canvas canvas) {
        android.graphics.Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        if (paint.getShader() == null) rebuildShader();
        if (paint.getShader() == null) return;
        if (!featherEdges || maskShader == null) {
            canvas.drawRect(bounds, paint);
            return;
        }
        int save = canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, null);
        canvas.drawRect(bounds, paint);
        canvas.drawRect(bounds, maskPaint);
        canvas.restoreToCount(save);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
