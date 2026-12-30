package com.biibiagent.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Flat slider with a title/value line and a thin track, matching the settings redesign. */
final class SettingsFlatSlider extends View {
    interface OnValueChanged {
        void onChanged(float value);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private final float scaledDensity;
    private final int accentColor = 0xFFFB7299;
    private final int titleColor;
    private final int valueColor;
    private final int trackColor;
    private final int thumbColor = 0xFFFFFFFF;
    private final int thumbBorderColor;
    private String title = "";
    private String valueText = "";
    private float value;
    private boolean dragging;
    private OnValueChanged listener;

    SettingsFlatSlider(Context context, int titleColor, int valueColor, int trackColor, int thumbBorderColor) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        this.scaledDensity = context.getResources().getDisplayMetrics().density;
        this.titleColor = titleColor;
        this.valueColor = valueColor;
        this.trackColor = trackColor;
        this.thumbBorderColor = thumbBorderColor;
        this.textPaint.setTypeface(NativeTheme.bodyTypeface());
        this.textPaint.setFontFeatureSettings("'tnum' 1");
    }

    void configure(String title, String valueText, float value) {
        this.title = title == null ? "" : title;
        this.valueText = valueText == null ? "" : valueText;
        this.value = clamp(value);
        invalidate();
    }

    void setValueText(String text) {
        this.valueText = text == null ? "" : text;
        invalidate();
    }

    void setFraction(float value) {
        this.value = clamp(value);
        invalidate();
    }

    void setOnValueChangedListener(OnValueChanged value) {
        this.listener = value;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(width, dp(62));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        if (w <= 0) return;
        float alpha = isEnabled() ? 1f : 0.38f;
        float left = 0f;
        float right = w;
        float lineHeight = 4f * this.density;
        float trackY = getHeight() - 20f * this.density;
        float centerY = trackY + lineHeight / 2f;
        float thumbRadius = 9f * this.density;
        float usable = Math.max(1f, w - thumbRadius * 2f);
        float thumbX = thumbRadius + usable * this.value;

        this.textPaint.setTextSize(13.5f * this.scaledDensity);
        this.textPaint.setTypeface(NativeTheme.bodyTypeface());
        this.textPaint.setTextAlign(Paint.Align.LEFT);
        this.textPaint.setColor(withAlpha(this.titleColor, alpha));
        float titleBaseline = 15f * this.density;
        canvas.drawText(this.title, left, titleBaseline, this.textPaint);

        this.textPaint.setTextSize(11.5f * this.scaledDensity);
        this.textPaint.setTextAlign(Paint.Align.RIGHT);
        this.textPaint.setColor(withAlpha(this.valueColor, alpha));
        canvas.drawText(this.valueText, right, titleBaseline, this.textPaint);

        this.paint.setColor(withAlpha(this.trackColor, alpha));
        this.rect.set(left, trackY, right, trackY + lineHeight);
        canvas.drawRoundRect(this.rect, lineHeight / 2f, lineHeight / 2f, this.paint);

        if (thumbX > left) {
            this.paint.setColor(withAlpha(this.accentColor, alpha));
            this.rect.set(left, trackY, thumbX, trackY + lineHeight);
            canvas.drawRoundRect(this.rect, lineHeight / 2f, lineHeight / 2f, this.paint);
        }

        this.paint.setColor(withAlpha(this.thumbColor, alpha));
        canvas.drawCircle(thumbX, centerY, thumbRadius, this.paint);
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setStrokeWidth(Math.max(1f, this.density));
        this.paint.setColor(withAlpha(this.thumbBorderColor, alpha));
        canvas.drawCircle(thumbX, centerY, thumbRadius, this.paint);
        this.paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            getParent().requestDisallowInterceptTouchEvent(true);
            this.dragging = true;
            updateFromX(event.getX());
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            if (this.dragging) updateFromX(event.getX());
            this.dragging = false;
            getParent().requestDisallowInterceptTouchEvent(false);
            performClick();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            this.dragging = false;
            getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void updateFromX(float x) {
        float thumbRadius = 9f * this.density;
        float usable = Math.max(1f, getWidth() - thumbRadius * 2f);
        float next = clamp((x - thumbRadius) / usable);
        if (next == this.value) return;
        this.value = next;
        if (this.listener != null) this.listener.onChanged(next);
        invalidate();
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 0xFF) * alpha);
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, a)) << 24);
    }

    private int dp(float value) {
        return Math.round(value * this.density);
    }
}
