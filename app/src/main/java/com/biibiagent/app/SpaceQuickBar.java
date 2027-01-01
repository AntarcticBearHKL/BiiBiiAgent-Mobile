package com.biibiagent.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Collapsed UP-space drawer: a four-item quick bar in the same visual language
 * as the home peek. The left two items are the primary switch (视频 / 动态);
 * the right two are the secondary switch for the active primary mode
 * (video: 新发布 / 播放量; dynamic: 视频 / 图文). Swiping up or tapping the
 * grip opens the shared AI drawer scoped to this UP.
 */
final class SpaceQuickBar extends LinearLayout {
    interface Listener {
        void onSelectContent(boolean dynamic);
        void onSelectSort(String order);
        void onSelectDynamicFilter(String filter);
        void onOpenAi();
    }

    private final LinearLayout videoItem;
    private final LinearLayout dynamicItem;
    private final LinearLayout newItem;
    private final LinearLayout hotItem;
    private final ImageView videoIcon;
    private final ImageView dynamicIcon;
    private final ImageView newIcon;
    private final ImageView hotIcon;
    private final TextView videoLabel;
    private final TextView dynamicLabel;
    private final TextView newLabel;
    private final TextView hotLabel;
    private final View newUnderline;
    private final View hotUnderline;
    private boolean dynamicMode;
    private String order = "pubdate";
    private String dynamicFilter = "video";
    private Listener listener;
    private float downX;
    private float downY;
    private boolean swipeArmed;

    SpaceQuickBar(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setClickable(true);
        setFocusable(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(NativeTheme.drawerSheet(context));
        float radius = dp(context, 24.0f);
        bg.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
        bg.setStroke(Math.max(1, dp(context, 0.6f)), NativeTheme.hairline(context));
        setBackground(bg);
        setPadding(dp(context, 10.0f), dp(context, 8.0f), dp(context, 10.0f),
                dp(context, 10.0f) + navigationBarHeight(context));

        View grip = new View(context);
        grip.setBackground(NativeTheme.rounded(
                NativeTheme.isDark(context) ? 0x40FFFFFF : 0x26000000, dp(context, 2.0f)));
        LayoutParams gripLp = new LayoutParams(dp(context, 36.0f), dp(context, 4.0f));
        gripLp.gravity = Gravity.CENTER_HORIZONTAL;
        gripLp.topMargin = dp(context, 6.0f);
        gripLp.bottomMargin = dp(context, 8.0f);
        addView(grip, gripLp);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        addView(row, new LayoutParams(-1, dp(context, 68.0f)));

        this.videoItem = buildItem(context, R.drawable.ic_space_video, "视频", false);
        this.dynamicItem = buildItem(context, R.drawable.ic_space_dynamic, "动态", false);
        this.newItem = buildItem(context, R.drawable.ic_space_clock, "新发布", true);
        this.hotItem = buildItem(context, R.drawable.ic_space_plays, "播放量", true);
        this.videoIcon = (ImageView) this.videoItem.getChildAt(0);
        this.videoLabel = (TextView) this.videoItem.getChildAt(1);
        this.dynamicIcon = (ImageView) this.dynamicItem.getChildAt(0);
        this.dynamicLabel = (TextView) this.dynamicItem.getChildAt(1);
        this.newIcon = (ImageView) this.newItem.getChildAt(0);
        this.newLabel = (TextView) this.newItem.getChildAt(1);
        this.hotIcon = (ImageView) this.hotItem.getChildAt(0);
        this.hotLabel = (TextView) this.hotItem.getChildAt(1);
        this.newUnderline = this.newItem.getChildAt(2);
        this.hotUnderline = this.hotItem.getChildAt(2);

        row.addView(this.videoItem, new LayoutParams(0, dp(context, 64.0f), 1.0f));
        row.addView(this.dynamicItem, new LayoutParams(0, dp(context, 64.0f), 1.0f));
        row.addView(this.newItem, new LayoutParams(0, dp(context, 64.0f), 1.0f));
        row.addView(this.hotItem, new LayoutParams(0, dp(context, 64.0f), 1.0f));

        this.videoItem.setOnClickListener(v -> {
            if (this.listener != null) this.listener.onSelectContent(false);
        });
        this.dynamicItem.setOnClickListener(v -> {
            if (this.listener != null) this.listener.onSelectContent(true);
        });
        this.newItem.setOnClickListener(v -> {
            if (this.listener == null) return;
            if (this.dynamicMode) {
                this.listener.onSelectDynamicFilter("video");
            } else {
                this.listener.onSelectSort("pubdate");
            }
        });
        this.hotItem.setOnClickListener(v -> {
            if (this.listener == null) return;
            if (this.dynamicMode) {
                this.listener.onSelectDynamicFilter("image");
            } else {
                this.listener.onSelectSort("click");
            }
        });
        setOnClickListener(v -> {
            if (this.listener != null) this.listener.onOpenAi();
        });
        applyState();
    }

    void setListener(Listener value) {
        this.listener = value;
    }

    void setState(boolean dynamic, String nextOrder, String nextFilter) {
        this.dynamicMode = dynamic;
        this.order = "click".equals(nextOrder) ? "click" : "pubdate";
        this.dynamicFilter = "image".equals(nextFilter) ? "image" : "video";
        applyState();
    }

    static int peekHeightPx(Context context) {
        return dp(context, 104.0f) + navigationBarHeight(context);
    }

    private static int navigationBarHeight(Context context) {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    private static int dp(Context context, float value) {
        return NativeTheme.dp(context, value);
    }

    private static int softPink(Context context) {
        return NativeTheme.isDark(context) ? 0x26FB7299 : 0xFFFFECF1;
    }

    private static int softPinkPressed(Context context) {
        return NativeTheme.isDark(context) ? 0x40FB7299 : 0xFFFFDFE8;
    }

    private static int accentText(Context context) {
        return NativeTheme.isDark(context) ? 0xFFFF8FB0 : 0xFFD6336C;
    }

    private RippleDrawable itemRipple(Context context) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FB7299), null,
                NativeTheme.rounded(0xFFFFFFFF, dp(context, 14.0f)));
    }

    private LinearLayout buildItem(Context context, int iconRes, String label, boolean sort) {
        LinearLayout item = new LinearLayout(context);
        item.setOrientation(VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setClickable(true);
        item.setFocusable(true);
        item.setPadding(dp(context, 2.0f), dp(context, 5.0f), dp(context, 2.0f), dp(context, 4.0f));
        item.setBackground(itemRipple(context));

        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        item.addView(icon, new LayoutParams(dp(context, 22.0f), dp(context, 22.0f)));

        TextView text = new TextView(context);
        text.setText(label);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
        text.setTypeface(NativeTheme.bodyTypeface());
        text.setIncludeFontPadding(false);
        text.setSingleLine(true);
        text.setGravity(Gravity.CENTER);
        LayoutParams textLp = new LayoutParams(-2, -2);
        textLp.topMargin = dp(context, 6.0f);
        item.addView(text, textLp);

        if (sort) {
            View underline = new View(context);
            underline.setBackground(NativeTheme.rounded(NativeTheme.TAB_PINK, dp(context, 1.0f)));
            LayoutParams underlineLp = new LayoutParams(dp(context, 14.0f), Math.max(2, dp(context, 2.0f)));
            underlineLp.topMargin = dp(context, 5.0f);
            underline.setVisibility(INVISIBLE);
            item.addView(underline, underlineLp);
        }
        return item;
    }

    private void applyState() {
        Context context = getContext();
        int inactive = NativeTheme.tabUnselected(context);
        int accent = accentText(context);
        int pink = NativeTheme.TAB_PINK;

        styleContentItem(this.videoItem, this.videoIcon, this.videoLabel, !this.dynamicMode, inactive, accent, pink);
        styleContentItem(this.dynamicItem, this.dynamicIcon, this.dynamicLabel, this.dynamicMode, inactive, accent, pink);

        if (this.dynamicMode) {
            this.newIcon.setImageResource(R.drawable.ic_space_video);
            this.hotIcon.setImageResource(R.drawable.ic_space_article);
            this.newLabel.setText("视频");
            this.hotLabel.setText("图文");
            styleSortItem(this.newItem, this.newIcon, this.newLabel, this.newUnderline,
                    "video".equals(this.dynamicFilter), true, inactive, accent, pink);
            styleSortItem(this.hotItem, this.hotIcon, this.hotLabel, this.hotUnderline,
                    "image".equals(this.dynamicFilter), true, inactive, accent, pink);
        } else {
            this.newIcon.setImageResource(R.drawable.ic_space_clock);
            this.hotIcon.setImageResource(R.drawable.ic_space_plays);
            this.newLabel.setText("新发布");
            this.hotLabel.setText("播放量");
            styleSortItem(this.newItem, this.newIcon, this.newLabel, this.newUnderline,
                    "pubdate".equals(this.order), true, inactive, accent, pink);
            styleSortItem(this.hotItem, this.hotIcon, this.hotLabel, this.hotUnderline,
                    "click".equals(this.order), true, inactive, accent, pink);
        }
    }

    private void styleContentItem(LinearLayout item, ImageView icon, TextView label, boolean active,
                                  int inactive, int accent, int pink) {
        Context context = getContext();
        item.setBackground(active
                ? NativeTheme.rounded(softPink(context), dp(context, 14.0f))
                : itemRipple(context));
        icon.setColorFilter(active ? pink : inactive);
        label.setTextColor(active ? accent : inactive);
        label.setTypeface(active ? NativeTheme.titleTypeface() : NativeTheme.bodyTypeface());
    }

    private void styleSortItem(LinearLayout item, ImageView icon, TextView label, View underline,
                               boolean active, boolean enabled, int inactive, int accent, int pink) {
        Context context = getContext();
        item.setEnabled(enabled);
        item.setClickable(enabled);
        item.setAlpha(enabled ? 1.0f : 0.3f);
        item.setBackground(active ? null : itemRipple(context));
        icon.setColorFilter(active ? pink : inactive);
        label.setTextColor(active ? accent : inactive);
        label.setTypeface(active ? NativeTheme.titleTypeface() : NativeTheme.bodyTypeface());
        underline.setVisibility(active ? VISIBLE : INVISIBLE);
    }

    private boolean isUpSwipe(MotionEvent ev) {
        float dy = ev.getY() - this.downY;
        float dx = ev.getX() - this.downX;
        return dy < -dp(getContext(), 14.0f) && Math.abs(dy) > Math.abs(dx) * 1.15f;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            this.downX = ev.getX();
            this.downY = ev.getY();
            this.swipeArmed = false;
        } else if (action == MotionEvent.ACTION_MOVE && !this.swipeArmed && isUpSwipe(ev)) {
            this.swipeArmed = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            this.downX = ev.getX();
            this.downY = ev.getY();
            this.swipeArmed = false;
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (!this.swipeArmed && isUpSwipe(ev)) {
                this.swipeArmed = true;
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            boolean swiped = this.swipeArmed;
            this.swipeArmed = false;
            if (swiped) {
                if (this.listener != null) this.listener.onOpenAi();
            } else {
                performClick();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            this.swipeArmed = false;
            return true;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
