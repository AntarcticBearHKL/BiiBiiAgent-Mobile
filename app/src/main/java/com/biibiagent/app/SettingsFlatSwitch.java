package com.biibiagent.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Minimal pill switch used by the redesigned settings page. */
final class SettingsFlatSwitch extends View {
    interface OnCheckedChangeListener {
        void onCheckedChanged(SettingsFlatSwitch view, boolean checked);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private boolean checked;
    private OnCheckedChangeListener listener;

    SettingsFlatSwitch(Context context, boolean checked) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        this.checked = checked;
        setClickable(true);
        setFocusable(true);
    }

    void setOnCheckedChangeListener(OnCheckedChangeListener value) {
        this.listener = value;
    }

    boolean isChecked() {
        return this.checked;
    }

    void setChecked(boolean value) {
        if (this.checked == value) return;
        this.checked = value;
        invalidate();
    }

    void toggle() {
        if (!isEnabled()) return;
        this.checked = !this.checked;
        invalidate();
        if (this.listener != null) this.listener.onCheckedChanged(this, this.checked);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(dp(46), dp(28));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        int accent = 0xFFFB7299;
        int track = NativeTheme.isDark(getContext()) ? 0xFF2E2F35 : 0xFFE8E8ED;
        this.paint.setColor(this.checked ? accent : track);
        this.rect.set(0, 0, w, h);
        canvas.drawRoundRect(this.rect, h / 2f, h / 2f, this.paint);
        float radius = Math.max(1f, h / 2f - 3f * this.density);
        float cx = this.checked ? w - h / 2f : h / 2f;
        this.paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx, h / 2f, radius, this.paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_UP) {
            performClick();
            return true;
        }
        return action == MotionEvent.ACTION_DOWN || super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        if (!isEnabled()) return false;
        toggle();
        return super.performClick();
    }

    private int dp(float value) {
        return Math.round(value * this.density);
    }
}
