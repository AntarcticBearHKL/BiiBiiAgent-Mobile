package com.biibiagent.app;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Bottom drawer used by the search page. It mirrors the shared frosted bottom
 * drawer's peek (rounded top, grip bar, sliding selected pill) and lets the
 * caller swap the option set: 搜索记录 / 热搜 while browsing, then the official
 * result filters (全部 / 视频 / 用户 / …) once a query has been submitted.
 */
final class SearchDrawerView extends FrameLayout {
    interface Listener {
        void onSelect(int index);
    }

    interface OnExpand {
        void onExpand();
    }

    private final Context context;
    private final FrameLayout sheet;
    private final FrostedBackdropView blur;
    private final FrameLayout rowHost;
    private final LinearLayout row;
    private final View pill;
    private final GradientDrawable pillDrawable;
    private final List<LinearLayout> buttons = new ArrayList<>();
    private final List<ImageView> tabIcons = new ArrayList<>();
    private final List<TextView> tabLabels = new ArrayList<>();
    private final int navInset;
    private String[] labels = new String[0];
    private String currentKey = "";
    private int selected = -1;
    private Listener listener;
    private OnExpand onExpand;
    private final int touchSlop;
    private boolean sheetEligible;
    private boolean sheetDragging;
    private float dragDownRawX;
    private float dragDownRawY;

    SearchDrawerView(Context context) {
        super(context);
        this.context = context;
        this.navInset = navBarHeight(context);
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(false);
        setClipChildren(false);
        setClipToPadding(false);

        this.sheet = new FrameLayout(context);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(NativeTheme.drawerSheet(context));
        float radius = dp(18.0f);
        sheetBg.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
        sheetBg.setStroke(Math.max(1, dp(0.5f)), NativeTheme.hairline(context));
        this.sheet.setBackground(sheetBg);
        this.sheet.setElevation(dp(10.0f));
        this.sheet.setClipToOutline(true);
        this.sheet.setClipChildren(true);
        this.sheet.setClipToPadding(true);
        this.sheet.setClickable(true);

        this.blur = new FrostedBackdropView(context);
        this.blur.setClickable(false);
        this.blur.setFocusable(false);
        this.blur.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        this.blur.setBlurRadiusDp(NativeTheme.DRAWER_BLUR_DP);
        this.blur.setFrameIntervalMs(90L);
        this.blur.setGpuBlurEnabled(false);
        this.blur.setFadeBottom(false);
        this.blur.setTint(NativeTheme.drawerTint(context, NativeTheme.isDark(context)));
        this.sheet.addView(this.blur, new FrameLayout.LayoutParams(-1, -1));

        View grip = new View(context);
        grip.setBackground(NativeTheme.rounded(NativeTheme.isDark(context) ? 0x40FFFFFF : 0x2E111827, dp(2.0f)));
        FrameLayout.LayoutParams gripLp = new FrameLayout.LayoutParams(dp(64.0f), dp(4.5f), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        gripLp.topMargin = dp(8.0f);
        this.sheet.addView(grip, gripLp);

        this.rowHost = new FrameLayout(context);
        FrameLayout.LayoutParams hostLp = new FrameLayout.LayoutParams(-1, dp(76.0f), Gravity.BOTTOM);
        hostLp.bottomMargin = this.navInset;
        this.sheet.addView(this.rowHost, hostLp);

        this.pill = new View(context);
        this.pillDrawable = new GradientDrawable();
        this.pillDrawable.setCornerRadius(dp(11.0f));
        this.pillDrawable.setColor(NativeTheme.tabPill(context, NativeTheme.isDark(context)));
        this.pill.setBackground(this.pillDrawable);
        this.rowHost.addView(this.pill, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.START));

        this.row = new LinearLayout(context);
        this.row.setOrientation(LinearLayout.HORIZONTAL);
        this.row.setGravity(Gravity.CENTER_VERTICAL);
        this.row.setPadding(dp(6.0f), dp(4.0f), dp(6.0f), dp(10.0f));
        this.rowHost.addView(this.row, new FrameLayout.LayoutParams(-1, -1));

        int height = dp(28.0f) + dp(76.0f) + this.navInset;
        addView(this.sheet, new FrameLayout.LayoutParams(-1, height, Gravity.BOTTOM));
        int bottomPad = dp(118.0f) + this.navInset;
        // Inset is consumed by the sheet; keep the reserved scroll padding in dp.
        setPadding(0, 0, 0, 0);
    }

    int peekHeight() {
        return dp(28.0f) + dp(76.0f) + this.navInset;
    }

    private int iconForLabel(String label) {
        if ("热搜".equals(label)) return R.drawable.ic_nav_dynamic;
        if ("视频".equals(label)) return R.drawable.ic_player_fullscreen;
        if ("用户".equals(label)) return R.drawable.ic_nav_my;
        if ("全部".equals(label)) return R.drawable.ic_nav_home;
        return R.drawable.ic_nav_search;
    }

    void setBackdropSource(View view) {
        this.blur.setSource(view);
    }

    void setListener(Listener value) {
        this.listener = value;
    }

    void setOnExpand(OnExpand value) {
        this.onExpand = value;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            float x = ev.getX();
            float y = ev.getY();
            this.sheetEligible = x >= this.sheet.getLeft() && x <= this.sheet.getRight()
                && y >= this.sheet.getTop() && y <= this.sheet.getBottom();
            this.dragDownRawX = ev.getRawX();
            this.dragDownRawY = ev.getRawY();
            this.sheetDragging = false;
            if (this.sheetEligible) this.sheet.animate().cancel();
            return false;
        }
        if (!this.sheetEligible || action != MotionEvent.ACTION_MOVE) return false;
        float dy = ev.getRawY() - this.dragDownRawY;
        float dx = ev.getRawX() - this.dragDownRawX;
        if (dy < -this.touchSlop && Math.abs(dy) > Math.abs(dx) * 1.2f) {
            this.sheetDragging = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!this.sheetDragging) return super.onTouchEvent(ev);
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            float offset = ev.getRawY() - this.dragDownRawY;
            float max = dp(60.0f);
            this.sheet.setTranslationY(Math.max(-max, Math.min(0.0f, offset * 0.4f)));
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            this.sheetDragging = false;
            float dy = ev.getRawY() - this.dragDownRawY;
            boolean expand = dy < -dp(22.0f);
            this.sheet.animate().translationY(0.0f).setDuration(150L)
                .setInterpolator(DrawerMotion.easeOut()).start();
            if (expand && this.onExpand != null) {
                Haptics.tap(this);
                this.onExpand.onExpand();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            this.sheetDragging = false;
            this.sheet.animate().translationY(0.0f).setDuration(120L)
                .setInterpolator(DrawerMotion.easeOut()).start();
            return true;
        }
        return true;
    }

    void setTabs(String[] values, int selectedIndex) {
        if (values == null) values = new String[0];
        String key = TextUtils.join("|", values);
        if (key.equals(this.currentKey) && this.buttons.size() == values.length) {
            setSelected(selectedIndex, true);
            return;
        }
        this.currentKey = key;
        this.labels = values.clone();
        this.selected = selectedIndex;
        this.row.removeAllViews();
        this.buttons.clear();
        this.tabIcons.clear();
        this.tabLabels.clear();
        boolean dark = NativeTheme.isDark(context);
        for (int i = 0; i < values.length; i += 1) {
            final int index = i;
            LinearLayout button = new LinearLayout(context);
            button.setOrientation(LinearLayout.VERTICAL);
            button.setGravity(Gravity.CENTER);
            button.setPadding(dp(4.0f), dp(5.0f), dp(4.0f), dp(5.0f));
            button.setBackground(null);
            button.setClickable(true);
            button.setFocusable(true);
            button.setContentDescription(values[i]);
            button.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    Haptics.tap(v);
                    if (listener != null) listener.onSelect(index);
                }
            });

            ImageView icon = new ImageView(context);
            icon.setImageResource(iconForLabel(values[i]));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            button.addView(icon, new LinearLayout.LayoutParams(dp(22.0f), dp(22.0f)));

            TextView label = new TextView(context);
            label.setText(values[i]);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.8f);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setIncludeFontPadding(false);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-2, -2);
            labelLp.topMargin = dp(4.0f);
            button.addView(label, labelLp);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(62.0f), 1.0f);
            lp.leftMargin = dp(3.0f);
            lp.rightMargin = dp(3.0f);
            this.row.addView(button, lp);
            this.buttons.add(button);
            this.tabIcons.add(icon);
            this.tabLabels.add(label);
        }
        updateButtonStyles();
        this.row.post(new Runnable() {
            @Override
            public void run() {
                positionPill(false);
            }
        });
    }

    void setSelected(int index, boolean animate) {
        if (index < 0 || index >= this.buttons.size()) return;
        boolean changed = this.selected != index;
        this.selected = index;
        updateButtonStyles();
        positionPill(animate && changed);
    }

    private void updateButtonStyles() {
        boolean dark = NativeTheme.isDark(context);
        for (int i = 0; i < this.buttons.size(); i += 1) {
            LinearLayout button = this.buttons.get(i);
            boolean on = i == this.selected;
            button.setSelected(on);
            int color = on ? NativeTheme.tabSelected(context) : NativeTheme.tabUnselected(context, dark);
            if (i < this.tabIcons.size()) {
                ImageView icon = this.tabIcons.get(i);
                icon.setColorFilter(color);
                icon.setScaleX(on ? 1.1f : 1f);
                icon.setScaleY(on ? 1.1f : 1f);
            }
            if (i < this.tabLabels.size()) {
                TextView label = this.tabLabels.get(i);
                label.setTypeface(on ? NativeTheme.titleTypeface() : NativeTheme.bodyTypeface());
                label.setTextColor(color);
                label.setAlpha(on ? 1.0f : 0.82f);
            }
        }
    }

    private void positionPill(boolean animate) {
        if (this.selected < 0 || this.selected >= this.buttons.size() || this.rowHost == null) return;
        final LinearLayout button = this.buttons.get(this.selected);
        if (button.getWidth() <= 0 || button.getHeight() <= 0) {
            this.rowHost.post(new Runnable() {
                @Override
                public void run() {
                    positionPill(false);
                }
            });
            return;
        }
        float targetX = this.row.getLeft() + button.getLeft();
        float targetY = this.row.getTop() + button.getTop();
        FrameLayout.LayoutParams lp = this.pill.getLayoutParams() instanceof FrameLayout.LayoutParams
            ? (FrameLayout.LayoutParams) this.pill.getLayoutParams()
            : new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.START);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = 0;
        lp.topMargin = 0;
        if (lp.width != button.getWidth() || lp.height != button.getHeight()) {
            lp.width = button.getWidth();
            lp.height = button.getHeight();
            this.pill.setLayoutParams(lp);
        }
        this.pill.animate().cancel();
        if (!animate) {
            this.pill.setTranslationX(targetX);
            this.pill.setTranslationY(targetY);
        } else {
            this.pill.animate().translationX(targetX).translationY(targetY)
                .setDuration(220L).setInterpolator(DrawerMotion.easeOut()).start();
        }
    }

    private int dp(float value) {
        return NativeTheme.dp(context, value);
    }

    private static int navBarHeight(Context context) {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : NativeTheme.dp(context, 24.0f);
    }
}
