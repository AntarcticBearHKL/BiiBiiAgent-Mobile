package com.biibiagent.app;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bottom drawer-style switch shared by the 稍后再看 and 离线下载 pages (same 104dp peek as home). */
final class LibrarySwitchBar extends LinearLayout {
    interface Listener {
        void onSelect(String tab);
    }

    private final LinearLayout watchItem;
    private final LinearLayout downloadItem;
    private final ImageView watchIcon;
    private final ImageView downloadIcon;
    private final TextView watchLabel;
    private final TextView downloadLabel;

    LibrarySwitchBar(Context context, String activeTab, final Listener listener) {
        super(context);
        setOrientation(VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(NativeTheme.drawerSheet(context));
        float r = NativeTheme.dp(context, 24f);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setStroke(Math.max(1, NativeTheme.dp(context, 0.6f)), NativeTheme.hairline(context));
        setBackground(bg);
        setPadding(dp(10), 0, dp(10), dp(10) + navigationBar(context));
        FrameLayout gripWrap = new FrameLayout(context);
        View grip = new View(context);
        grip.setBackground(NativeTheme.rounded(NativeTheme.isDark(context) ? 0x40FFFFFF : 0x2E111827, dp(2)));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
            dp(64), dp(4.5f), Gravity.CENTER);
        gripWrap.addView(grip, glp);
        addView(gripWrap, new LayoutParams(-1, dp(28)));
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        this.watchItem = buildItem(context, R.drawable.ic_nav_watch_later, "稍后再看");
        this.downloadItem = buildItem(context, R.drawable.ic_nav_download, "离线下载");
        this.watchIcon = (ImageView) this.watchItem.getChildAt(0);
        this.watchLabel = (TextView) this.watchItem.getChildAt(1);
        this.downloadIcon = (ImageView) this.downloadItem.getChildAt(0);
        this.downloadLabel = (TextView) this.downloadItem.getChildAt(1);
        row.addView(this.watchItem, new LayoutParams(0, dp(64), 1f));
        row.addView(this.downloadItem, new LayoutParams(0, dp(64), 1f));
        addView(row, new LayoutParams(-1, dp(66)));
        this.watchItem.setOnClickListener(v -> {
            Haptics.tap(v);
            if (listener != null) listener.onSelect("watch_later");
        });
        this.downloadItem.setOnClickListener(v -> {
            Haptics.tap(v);
            if (listener != null) listener.onSelect("downloads");
        });
        style("downloads".equals(activeTab) ? "downloads" : "watch_later");
    }

    void setActive(String tab) {
        style("downloads".equals(tab) ? "downloads" : "watch_later");
    }

    private LinearLayout buildItem(Context context, int iconRes, String text) {
        LinearLayout item = new LinearLayout(context);
        item.setOrientation(VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setClickable(true);
        item.setFocusable(true);
        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        item.addView(icon, new LayoutParams(dp(22), dp(22)));
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(2, 11.8f);
        label.setIncludeFontPadding(false);
        label.setSingleLine(true);
        LayoutParams lp = new LayoutParams(-2, -2);
        lp.topMargin = dp(5);
        item.addView(label, lp);
        return item;
    }

    private void style(String tab) {
        boolean watch = "watch_later".equals(tab);
        styleItem(this.watchItem, this.watchIcon, this.watchLabel, watch);
        styleItem(this.downloadItem, this.downloadIcon, this.downloadLabel, !watch);
    }

    private void styleItem(LinearLayout item, ImageView icon, TextView label, boolean active) {
        Context context = getContext();
        int inactive = NativeTheme.tabUnselected(context);
        int accent = NativeTheme.isDark(context) ? 0xFFFF8FB0 : 0xFFD6336C;
        item.setBackground(active ? NativeTheme.rounded(
            NativeTheme.isDark(context) ? 0x26FB7299 : 0xFFFFECF1, dp(14)) : null);
        icon.setColorFilter(active ? NativeTheme.TAB_PINK : inactive);
        label.setTextColor(active ? accent : inactive);
        label.setTypeface(active ? NativeTheme.titleTypeface() : NativeTheme.bodyTypeface());
    }

    private int dp(float value) {
        return NativeTheme.dp(getContext(), value);
    }

    private static int navigationBar(Context context) {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }
}
