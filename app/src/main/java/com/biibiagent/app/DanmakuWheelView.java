package com.biibiagent.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** Vertical compact wheel used by the in-player danmaku settings strip. */
final class DanmakuWheelView extends View {
    interface OnChanged {
        void onChanged(int index);
    }

    private final String title;
    private final String[] values;
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final int labelColor;
    private final int valueColor;
    private OnChanged listener;
    private float position;
    private int index;
    private float downY;
    private float downPosition;
    private boolean dragging;

    DanmakuWheelView(Context context, String title, String[] values, int selected, OnChanged listener) {
        super(context);
        this.title = title == null ? "" : title;
        this.values = values == null ? new String[0] : values;
        this.index = Math.max(0, Math.min(this.values.length - 1, selected));
        this.position = this.index;
        this.listener = listener;
        this.density = context.getResources().getDisplayMetrics().density;
        boolean dark = NativeTheme.isDark(context);
        this.labelColor = 0xFFFB7299;
        this.valueColor = dark ? 0xFFF2F2F4 : 0xFF1F1F23;
        this.labelPaint.setTextAlign(Paint.Align.CENTER);
        this.labelPaint.setTypeface(NativeTheme.titleTypeface());
        this.valuePaint.setTextAlign(Paint.Align.CENTER);
        this.valuePaint.setTypeface(NativeTheme.titleTypeface());
        setClickable(true);
        setFocusable(true);
        setContentDescription(title);
    }

    int selectedIndex() {
        return this.index;
    }

    void setSelectedIndex(int value) {
        int next = Math.max(0, Math.min(this.values.length - 1, value));
        this.index = next;
        this.position = next;
        invalidate();
    }

    private float topInset() {
        return dp(16f);
    }

    private float spacing() {
        float wheelHeight = Math.max(dp(1f), getHeight() - topInset());
        return Math.max(dp(19f), wheelHeight * 0.34f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || this.values.length == 0) return;
        float top = topInset();
        float centerX = w * 0.5f;
        float centerY = top + (h - top) * 0.5f;
        float step = spacing();
        canvas.save();
        canvas.clipRect(0f, top, w, h);
        for (int i = 0; i < this.values.length; i++) {
            float d = i - this.position;
            float ad = Math.abs(d);
            if (ad >= 2.05f) continue;
            float y = centerY + d * step;
            boolean on = ad < 0.5f;
            boolean near = ad >= 0.5f && ad < 1.5f;
            this.valuePaint.setTextSize(on ? dp(17f) : dp(11.5f));
            this.valuePaint.setTypeface(on ? NativeTheme.boldTypeface() : NativeTheme.titleTypeface());
            int alpha = on ? 255 : (near ? 135 : 40);
            this.valuePaint.setColor(withAlpha(this.valueColor, alpha));
            Paint.FontMetrics fm = this.valuePaint.getFontMetrics();
            float baseline = y - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(this.values[i], centerX, baseline, this.valuePaint);
        }
        canvas.restore();
        this.labelPaint.setTextSize(dp(10.5f));
        this.labelPaint.setColor(this.labelColor);
        canvas.drawText(this.title, centerX, dp(10.5f), this.labelPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (this.values.length <= 1) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                this.downY = event.getY();
                this.downPosition = this.position;
                this.dragging = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!this.dragging) return false;
                float step = spacing();
                float next = this.downPosition - (event.getY() - this.downY) / step;
                this.position = Math.max(0f, Math.min(this.values.length - 1, next));
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!this.dragging) return false;
                this.dragging = false;
                getParent().requestDisallowInterceptTouchEvent(false);
                int snapped = Math.max(0, Math.min(this.values.length - 1, Math.round(this.position)));
                this.position = snapped;
                if (snapped != this.index) {
                    this.index = snapped;
                    if (this.listener != null) this.listener.onChanged(snapped);
                }
                invalidate();
                if (event.getActionMasked() == MotionEvent.ACTION_UP) performClick();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, alpha))) << 24);
    }

    private float dp(float value) {
        return value * this.density;
    }
}
