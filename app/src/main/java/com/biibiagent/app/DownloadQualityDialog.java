package com.biibiagent.app;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Minimal bottom sheet for choosing offline download quality (single video or selected episodes). */
final class DownloadQualityDialog {
    private DownloadQualityDialog() {
    }

    static void show(final Context context, final VideoItem item) {
        if (item == null) return;
        showBatch(context, Collections.singletonList(item), null, null);
    }

    static void showBatch(final Context context, final List<VideoItem> items, String heading, final Runnable onStarted) {
        if (context == null || items == null || items.isEmpty()) return;
        VideoDownloadManager manager = VideoDownloadManager.get();
        if (manager == null) return;
        final boolean dark = NativeTheme.isDark(context);
        final boolean batch = items.size() > 1;
        final int[] qns = {116, 112, 80, 74, 64, 32, 16};
        final String[] labels = {"1080P60", "1080P+", "1080P", "720P60", "720P", "480P", "360P"};
        int defaultIndex = 2;
        for (int i = 0; i < qns.length; i += 1) {
            if (qns[i] == NativeTheme.quality(context)) {
                defaultIndex = i;
                break;
            }
        }

        final Dialog dialog = new SideLyingDialog(context, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root = new FrameLayout(context);
        View scrim = new View(context);
        scrim.setBackgroundColor(dark ? 0x99000000 : 0x57101216);
        scrim.setOnClickListener(v -> dialog.dismiss());
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        final LinearLayout sheet = new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setClickable(true);
        sheet.setPadding(dp(context, 18), dp(context, 8), dp(context, 18), dp(context, 14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(NativeTheme.drawerSheet(context, dark));
        float r = dp(context, 28);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);

        View grip = new View(context);
        grip.setBackground(NativeTheme.rounded(dark ? 0x40FFFFFF : 0x26000000, dp(context, 2)));
        LinearLayout.LayoutParams gripLp = new LinearLayout.LayoutParams(dp(context, 36), dp(context, 4));
        gripLp.gravity = Gravity.CENTER_HORIZONTAL;
        gripLp.bottomMargin = dp(context, 10);
        sheet.addView(grip, gripLp);

        TextView title = new TextView(context);
        title.setText(batch ? "批量下载" : "下载视频");
        title.setTextColor(NativeTheme.foreground(context, dark));
        title.setTextSize(2, 18f);
        title.setTypeface(NativeTheme.titleTypeface());
        sheet.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView sub = new TextView(context);
        sub.setText(batch ? ("已选 " + items.size() + " 集 · 后台自动排队下载")
            : (items.get(0).title == null ? "" : items.get(0).title));
        sub.setTextColor(NativeTheme.secondary(context));
        sub.setTextSize(2, 11.5f);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(context, 4);
        subLp.bottomMargin = dp(context, 8);
        sheet.addView(sub, subLp);

        final int[] selected = {defaultIndex};
        final LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        final View[] rows = new View[qns.length];
        final TextView[] nameViews = new TextView[qns.length];
        final ImageView[] checks = new ImageView[qns.length];
        for (int i = 0; i < qns.length; i += 1) {
            final int index = i;
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context, 10), 0, dp(context, 10), 0);
            row.setClickable(true);
            row.setFocusable(true);
            TextView name = new TextView(context);
            name.setText(labels[i]);
            name.setTextSize(2, 13.5f);
            name.setTextColor(NativeTheme.foreground(context, dark));
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            ImageView check = new ImageView(context);
            check.setImageResource(R.drawable.ic_check_mark);
            check.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            row.addView(check, new LinearLayout.LayoutParams(dp(context, 18), dp(context, 18)));
            row.setOnClickListener(v -> {
                Haptics.tap(v);
                selected[0] = index;
                refreshRows(context, rows, nameViews, checks, selected[0], dark);
            });
            rows[i] = row;
            nameViews[i] = name;
            checks[i] = check;
            list.addView(row, new LinearLayout.LayoutParams(-1, dp(context, 44)));
        }
        sheet.addView(list, new LinearLayout.LayoutParams(-1, -2));
        refreshRows(context, rows, nameViews, checks, selected[0], dark);

        TextView button = new TextView(context);
        button.setText(batch ? ("开始下载 " + items.size() + " 集") : "开始下载");
        button.setTextColor(0xFFFFFFFF);
        button.setTextSize(2, 14f);
        button.setTypeface(NativeTheme.titleTypeface());
        button.setGravity(Gravity.CENTER);
        button.setClickable(true);
        button.setBackground(NativeTheme.rounded(NativeTheme.TAB_PINK, dp(context, 15)));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(-1, dp(context, 46));
        btnLp.topMargin = dp(context, 10);
        button.setOnClickListener(v -> {
            Haptics.tap(v);
            int idx = selected[0];
            ArrayList<VideoItem> copy = new ArrayList<>(items);
            for (int i = 0; i < copy.size(); i += 1) {
                manager.start(copy.get(i), qns[idx], labels[idx]);
            }
            dialog.dismiss();
            if (onStarted != null) onStarted.run();
        });
        sheet.addView(button, btnLp);

        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(sheet, sheetLp);
        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setDimAmount(0f);
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            window.setLayout(-1, -1);
        }
        dialog.show();
        if (window != null) window.setLayout(-1, -1);
    }

    private static void refreshRows(Context context, View[] rows, TextView[] names, ImageView[] checks,
                                    int selected, boolean dark) {
        int accent = dark ? 0xFFFF8FB0 : 0xFFD6336C;
        int ink = NativeTheme.foreground(context, dark);
        for (int i = 0; i < rows.length; i += 1) {
            boolean on = i == selected;
            rows[i].setBackground(on
                ? NativeTheme.rounded(dark ? 0x33FB7299 : 0xFFFFECF1, NativeTheme.dp(context, 11f))
                : null);
            names[i].setTextColor(on ? accent : ink);
            names[i].setTypeface(on ? NativeTheme.titleTypeface() : NativeTheme.bodyTypeface());
            checks[i].setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            checks[i].setColorFilter(NativeTheme.TAB_PINK);
        }
    }

    private static int dp(Context context, float v) {
        return NativeTheme.dp(context, v);
    }
}
