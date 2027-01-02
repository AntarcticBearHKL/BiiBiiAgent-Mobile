package com.biibiagent.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.bumptech.glide.Glide;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/** Single library page hosting 稍后再看 and 离线下载; the bottom bar switches content in place. */
final class OfflineDownloadView extends FrameLayout {
    interface Listener {
        void onOpenVideo(VideoItem item);
    }

    private final Context context;
    private final BiliExtras extras;
    private final Listener listener;
    private final LinearLayout content;
    private final LinearLayout watchContent;
    private final ScrollView scroll;
    private final LibrarySwitchBar switchBar;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService watchPool = Executors.newSingleThreadExecutor();
    private final ArrayList<VideoItem> watchItems = new ArrayList<>();
    private final VideoDownloadManager.Listener downloadListener;
    private String openSeriesKey = "";
    private String activeTab;
    private boolean watchLoading;
    private boolean watchLoaded;
    private String watchStatus = "";
    private int watchGeneration;
    private boolean rebuildPosted;

    OfflineDownloadView(Context context, BiliExtras extras, Listener listener, String initialTab) {
        super(context);
        this.context = context;
        this.extras = extras;
        this.listener = listener;
        this.activeTab = "downloads".equals(initialTab) ? "downloads" : "watch_later";
        setBackgroundColor(NativeTheme.background(context));
        setClickable(true);

        this.scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        LinearLayout scrollRoot = new LinearLayout(context);
        scrollRoot.setOrientation(LinearLayout.VERTICAL);
        int topInset = TopBlur.insetTop(this) + dp(14);
        this.content = new LinearLayout(context);
        this.content.setOrientation(LinearLayout.VERTICAL);
        this.content.setPadding(dp(18), topInset, dp(18), dp(116) + navigationBar());
        this.watchContent = new LinearLayout(context);
        this.watchContent.setOrientation(LinearLayout.VERTICAL);
        this.watchContent.setPadding(dp(16), topInset, dp(16), dp(116) + navigationBar());
        scrollRoot.addView(this.content, new LayoutParams(-1, -2));
        scrollRoot.addView(this.watchContent, new LayoutParams(-1, -2));
        scroll.addView(scrollRoot, new LayoutParams(-1, -2));
        addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        // Same top gradient blur as the home feed; no title/back header.
        final FrostedBackdropView topBlur = new FrostedBackdropView(context);
        topBlur.setSource(scroll);
        FrameLayout.LayoutParams blurLp = new FrameLayout.LayoutParams(-1, TopBlur.height(this, TopBlur.EXTRA_DP));
        blurLp.gravity = Gravity.TOP;
        addView(topBlur, blurLp);
        TopBlur.install(this, topBlur, TopBlur.EXTRA_DP);

        this.switchBar = new LibrarySwitchBar(context, this.activeTab, this::switchTab);
        FrameLayout.LayoutParams switchLp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        addView(this.switchBar, switchLp);
        bringChildToFront(this.switchBar);
        bringChildToFront(topBlur);

        this.downloadListener = new VideoDownloadManager.Listener() {
            @Override
            public void onDownloadsChanged() {
                if (!"downloads".equals(activeTab) || rebuildPosted) return;
                rebuildPosted = true;
                main.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        rebuildPosted = false;
                        if ("downloads".equals(activeTab)) rebuild();
                    }
                }, 200L);
            }
        };
        VideoDownloadManager manager = VideoDownloadManager.get();
        if (manager != null) manager.addListener(this.downloadListener);
        applyTab();
    }

    private void switchTab(String tab) {
        String next = "downloads".equals(tab) ? "downloads" : "watch_later";
        if (next.equals(this.activeTab)) return;
        this.activeTab = next;
        this.switchBar.setActive(next);
        applyTab();
        this.scroll.scrollTo(0, 0);
    }

    private void applyTab() {
        boolean downloads = "downloads".equals(this.activeTab);
        this.content.setVisibility(downloads ? VISIBLE : GONE);
        this.watchContent.setVisibility(downloads ? GONE : VISIBLE);
        if (downloads) {
            rebuild();
        } else {
            renderWatchLater();
            if (!this.watchLoaded && !this.watchLoading) loadWatchLater();
        }
    }

    private void loadWatchLater() {
        this.watchLoading = true;
        final int generation = ++this.watchGeneration;
        this.watchPool.execute(() -> {
            JSONObject result = null;
            try {
                result = extras == null ? null : extras.watchLater(1);
            } catch (Throwable ignored) {
            }
            final JSONObject value = result;
            this.main.post(() -> {
                if (generation != watchGeneration) return;
                watchLoading = false;
                watchItems.clear();
                if (value == null || !value.optBoolean("ok", false)) {
                    watchStatus = value == null ? "加载失败" : value.optString("error", "加载失败");
                    if (value != null && value.optBoolean("needLogin", false)) watchStatus = "登录后查看稍后再看";
                } else {
                    JSONArray array = value.optJSONArray("items");
                    if (array != null) {
                        for (int i = 0; i < array.length(); i += 1) {
                            JSONObject row = array.optJSONObject(i);
                            if (row != null) watchItems.add(VideoItem.from(row));
                        }
                    }
                    watchLoaded = true;
                    watchStatus = watchItems.isEmpty() ? "还没有稍后再看的视频" : "";
                }
                if ("watch_later".equals(activeTab)) renderWatchLater();
            });
        });
    }

    private void renderWatchLater() {
        this.watchContent.removeAllViews();
        if (this.watchLoading && this.watchItems.isEmpty()) {
            addWatchEmpty("正在加载稍后再看…");
            return;
        }
        if (this.watchItems.isEmpty()) {
            addWatchEmpty(this.watchStatus.isEmpty() ? "还没有稍后再看的视频" : this.watchStatus);
            return;
        }
        for (int i = 0; i < this.watchItems.size(); i += 1) {
            this.watchContent.addView(buildWatchRow(this.watchItems.get(i)));
        }
    }

    private void addWatchEmpty(String text) {
        TextView empty = new TextView(context);
        empty.setText(text);
        empty.setTextColor(NativeTheme.secondary(context));
        empty.setTextSize(2, 12.5f);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(18), dp(60), dp(18), dp(60));
        this.watchContent.addView(empty, new LinearLayout.LayoutParams(-1, -2));
    }

    private View buildWatchRow(final VideoItem item) {
        boolean dark = NativeTheme.isDark(context);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        row.setClickable(true);
        row.setOnClickListener(v -> {
            Haptics.tap(v);
            if (this.listener != null) this.listener.onOpenVideo(item);
        });
        FrameLayout coverWrap = new FrameLayout(context);
        coverWrap.setBackground(NativeTheme.rounded(dark ? 0xFF24262D : 0xFFDCE2EC, dp(12)));
        coverWrap.setClipToOutline(true);
        ImageView cover = new ImageView(context);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverWrap.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        if (item.pic != null && !item.pic.isEmpty()) Glide.with(this).load(item.pic).centerCrop().into(cover);
        if (item.duration != null && !item.duration.isEmpty()) {
            TextView dur = new TextView(context);
            dur.setText(item.duration);
            dur.setTextColor(0xFFFFFFFF);
            dur.setTextSize(2, 9.5f);
            dur.setTypeface(NativeTheme.numberTypeface());
            dur.setGravity(Gravity.CENTER);
            dur.setBackground(NativeTheme.rounded(0x9E000000, dp(5)));
            dur.setPadding(dp(4), 0, dp(4), 0);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(-2, dp(17), Gravity.BOTTOM | Gravity.RIGHT);
            dlp.rightMargin = dp(5);
            dlp.bottomMargin = dp(5);
            coverWrap.addView(dur, dlp);
        }
        row.addView(coverWrap, new LinearLayout.LayoutParams(dp(128), dp(72)));
        LinearLayout info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1f);
        ilp.leftMargin = dp(12);
        row.addView(info, ilp);
        TextView title = new TextView(context);
        title.setText(item.title == null ? "视频" : item.title);
        title.setTextColor(NativeTheme.foreground(context, dark));
        title.setTextSize(2, 13.5f);
        title.setTypeface(NativeTheme.titleTypeface());
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        NativeTheme.applyIosLineHeight(title, 19.0f);
        info.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView meta = new TextView(context);
        String owner = item.owner == null ? "" : item.owner;
        meta.setText(owner.isEmpty() ? "稍后再看" : owner);
        meta.setTextColor(NativeTheme.tertiary(context));
        meta.setTextSize(2, 11f);
        meta.setSingleLine(true);
        meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(4);
        info.addView(meta, mlp);
        ImageView trash = new ImageView(context);
        trash.setImageResource(R.drawable.ic_mock_trash);
        trash.setColorFilter(NativeTheme.tertiary(context));
        trash.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        trash.setPadding(dp(8), dp(8), dp(4), dp(8));
        trash.setContentDescription("从稍后再看移除");
        trash.setOnClickListener(v -> {
            Haptics.tap(v);
            removeWatchLater(item);
        });
        row.addView(trash, new LinearLayout.LayoutParams(dp(40), dp(40)));
        return row;
    }

    private void removeWatchLater(final VideoItem item) {
        if (extras == null || item == null) return;
        this.watchPool.execute(() -> {
            JSONObject result = null;
            try {
                result = extras.removeWatchLater(item);
            } catch (Throwable ignored) {
            }
            final JSONObject value = result;
            this.main.post(() -> {
                if (value != null && value.optBoolean("ok", false)) {
                    watchItems.remove(item);
                    watchStatus = watchItems.isEmpty() ? "还没有稍后再看的视频" : "";
                    renderWatchLater();
                } else {
                    String message = value == null ? "移除失败" : value.optString("error", "移除失败");
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    /** System back inside a series submenu returns to the download list root. */
    boolean handleBack() {
        if (!this.openSeriesKey.isEmpty()) {
            this.openSeriesKey = "";
            rebuild();
            return true;
        }
        return false;
    }

    private void rebuild() {
        VideoDownloadManager manager = VideoDownloadManager.get();
        this.content.removeAllViews();
        if (manager == null) {
            addEmpty("下载服务未初始化");
            return;
        }
        List<VideoDownloadManager.Task> tasks = manager.tasks();
        if (tasks.isEmpty()) {
            this.openSeriesKey = "";
            addEmpty("还没有离线视频\n在视频详情页点击下载，后台也能继续");
            return;
        }
        if (!this.openSeriesKey.isEmpty()) {
            for (int i = 0; i < tasks.size(); i += 1) manager.refreshTaskSize(tasks.get(i));
            ArrayList<VideoDownloadManager.Task> grouped = new ArrayList<>();
            for (int i = 0; i < tasks.size(); i += 1) {
                VideoDownloadManager.Task t = tasks.get(i);
                if (this.openSeriesKey.equals(t.seriesKey)) grouped.add(t);
            }
            if (!grouped.isEmpty()) {
                renderSeriesDetail(this.openSeriesKey, grouped);
                return;
            }
            this.openSeriesKey = "";
        }
        ArrayList<String> renderedSeries = new ArrayList<>();
        for (int i = 0; i < tasks.size(); i += 1) {
            manager.refreshTaskSize(tasks.get(i));
        }
        for (int i = 0; i < tasks.size(); i += 1) {
            VideoDownloadManager.Task t = tasks.get(i);
            if (t.seriesKey != null && !t.seriesKey.isEmpty()) {
                if (renderedSeries.contains(t.seriesKey)) continue;
                renderedSeries.add(t.seriesKey);
                ArrayList<VideoDownloadManager.Task> grouped = new ArrayList<>();
                for (int k = 0; k < tasks.size(); k += 1) {
                    if (t.seriesKey.equals(tasks.get(k).seriesKey)) grouped.add(tasks.get(k));
                }
                this.content.addView(buildSeriesCard(t.seriesKey, grouped));
            } else {
                this.content.addView(buildRow(t));
            }
        }
    }

    private View buildSeriesCard(final String seriesKey, List<VideoDownloadManager.Task> grouped) {
        boolean dark = NativeTheme.isDark(context);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(12), dp(8), dp(12));
        row.setBackground(NativeTheme.rounded(dark ? 0xFF15161A : 0xFFF7F8FA, dp(14)));
        row.setClickable(true);
        row.setOnClickListener(v -> {
            Haptics.tap(v);
            this.openSeriesKey = seriesKey;
            rebuild();
        });
        FrameLayout coverWrap = new FrameLayout(context);
        coverWrap.setBackground(NativeTheme.rounded(dark ? 0xFF24262D : 0xFFDCE2EC, dp(10)));
        coverWrap.setClipToOutline(true);
        ImageView cover = new ImageView(context);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverWrap.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        if (!grouped.isEmpty() && grouped.get(0).cover != null && !grouped.get(0).cover.isEmpty()) {
            Glide.with(this).load(grouped.get(0).cover).centerCrop().into(cover);
        }
        row.addView(coverWrap, new LinearLayout.LayoutParams(dp(86), dp(56)));
        LinearLayout info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1f);
        ilp.leftMargin = dp(11);
        row.addView(info, ilp);
        TextView title = new TextView(context);
        String seriesTitle = grouped.get(0).seriesTitle == null || grouped.get(0).seriesTitle.isEmpty()
            ? grouped.get(0).title : grouped.get(0).seriesTitle;
        title.setText(seriesTitle);
        title.setTextColor(NativeTheme.foreground(context, dark));
        title.setTextSize(2, 13.5f);
        title.setTypeface(NativeTheme.titleTypeface());
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        NativeTheme.applyIosLineHeight(title, 19.0f);
        info.addView(title, new LinearLayout.LayoutParams(-1, -2));
        int done = 0;
        int active = 0;
        int progress = 0;
        int totalEpisodes = 0;
        for (int i = 0; i < grouped.size(); i += 1) {
            VideoDownloadManager.Task t = grouped.get(i);
            if (t.isDone()) done += 1;
            else if (t.isActive()) {
                active += 1;
                progress = Math.max(progress, t.progress);
            }
            totalEpisodes = Math.max(totalEpisodes, t.seriesTotal);
        }
        if (totalEpisodes <= 0) totalEpisodes = grouped.size();
        TextView meta = new TextView(context);
        String metaText = "全 " + totalEpisodes + " 集 · 已下载 " + done;
        if (active > 0) metaText += " · " + active + " 集下载中 " + progress + "%";
        meta.setText(metaText);
        meta.setTextColor(NativeTheme.tertiary(context));
        meta.setTextSize(2, 11f);
        meta.setSingleLine(true);
        meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(4);
        info.addView(meta, mlp);
        ImageView chev = new ImageView(context);
        chev.setImageResource(R.drawable.ic_mock_chevron);
        chev.setColorFilter(NativeTheme.tertiary(context));
        chev.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        row.addView(chev, new LinearLayout.LayoutParams(dp(18), dp(18)));
        return row;
    }

    private void renderSeriesDetail(String seriesKey, List<VideoDownloadManager.Task> grouped) {
        boolean dark = NativeTheme.isDark(context);
        LinearLayout head = new LinearLayout(context);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(2), 0, dp(8));
        ImageView back = new ImageView(context);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(NativeTheme.foreground(context, dark));
        back.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        back.setPadding(dp(8), dp(8), dp(8), dp(8));
        back.setClickable(true);
        back.setOnClickListener(v -> {
            Haptics.tap(v);
            this.openSeriesKey = "";
            rebuild();
        });
        head.addView(back, new LinearLayout.LayoutParams(dp(36), dp(36)));
        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(4);
        head.addView(titles, tlp);
        TextView title = new TextView(context);
        String seriesTitle = grouped.get(0).seriesTitle == null || grouped.get(0).seriesTitle.isEmpty()
            ? grouped.get(0).title : grouped.get(0).seriesTitle;
        title.setText(seriesTitle);
        title.setTextColor(NativeTheme.foreground(context, dark));
        title.setTextSize(2, 15f);
        title.setTypeface(NativeTheme.titleTypeface());
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(title, new LinearLayout.LayoutParams(-1, -2));
        int done = 0;
        int active = 0;
        for (int i = 0; i < grouped.size(); i += 1) {
            if (grouped.get(i).isDone()) done += 1;
            else if (grouped.get(i).isActive()) active += 1;
        }
        TextView sub = new TextView(context);
        sub.setText("全 " + grouped.size() + " 集 · 已下载 " + done + (active > 0 ? " · " + active + " 集下载中" : ""));
        sub.setTextColor(NativeTheme.tertiary(context));
        sub.setTextSize(2, 11f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(3);
        titles.addView(sub, slp);
        this.content.addView(head, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout menu = new LinearLayout(context);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(dp(8), 0, dp(8), dp(4));
        menu.setBackground(NativeTheme.rounded(dark ? 0xFF141518 : 0xFFF7F8FA, dp(14)));
        for (int i = 0; i < grouped.size(); i += 1) {
            menu.addView(buildRow(grouped.get(i)));
        }
        this.content.addView(menu, new LinearLayout.LayoutParams(-1, -2));
    }

    private View buildRow(final VideoDownloadManager.Task task) {
        boolean dark = NativeTheme.isDark(context);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        row.setClickable(true);
        row.setOnClickListener(v -> {
            Haptics.tap(v);
            if (task.isDone()) {
                if (this.listener != null) this.listener.onOpenVideo(taskVideo(task));
            } else {
                VideoDownloadManager manager = VideoDownloadManager.get();
                if (manager != null) manager.togglePause(task);
            }
        });
        FrameLayout coverWrap = new FrameLayout(context);
        coverWrap.setBackground(NativeTheme.rounded(dark ? 0xFF24262D : 0xFFDCE2EC, dp(12)));
        coverWrap.setClipToOutline(true);
        ImageView cover = new ImageView(context);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverWrap.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        if (task.cover != null && !task.cover.isEmpty()) Glide.with(this).load(task.cover).centerCrop().into(cover);
        row.addView(coverWrap, new LinearLayout.LayoutParams(dp(122), dp(68)));
        LinearLayout info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1f);
        ilp.leftMargin = dp(11);
        row.addView(info, ilp);
        TextView title = new TextView(context);
        title.setText(task.title);
        title.setTextColor(NativeTheme.foreground(context, dark));
        title.setTextSize(2, 13f);
        title.setTypeface(NativeTheme.titleTypeface());
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        NativeTheme.applyIosLineHeight(title, 18.0f);
        info.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView meta = new TextView(context);
        String statusText;
        if (task.isDone()) statusText = "已下载";
        else if ("failed".equals(task.status)) statusText = "失败：" + (task.error == null || task.error.isEmpty() ? "下载失败" : task.error);
        else if ("paused".equals(task.status)) statusText = "已暂停 " + task.progress + "%";
        else if (!task.started) statusText = "等待中";
        else statusText = task.progress + "%";
        long shown = task.isDone()
            ? (task.totalBytes > 0L ? task.totalBytes : task.bytes)
            : (task.bytes > 0L ? task.bytes : task.totalBytes);
        String size = shown > 0L ? " · " + CacheManager.format(shown) : "";
        meta.setText(task.qualityLabel + " · " + statusText + size);
        meta.setTextColor("failed".equals(task.status) ? NativeTheme.TAB_PINK : NativeTheme.tertiary(context));
        meta.setTextSize(2, 10.5f);
        meta.setSingleLine(true);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(4);
        info.addView(meta, mlp);
        if (!task.isDone()) {
            LinearLayout bar = new LinearLayout(context);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setBackground(NativeTheme.rounded(dark ? 0xFF2A2B30 : 0xFFE9E9EE, dp(2)));
            int p = Math.max(0, Math.min(100, task.progress));
            View fill = new View(context);
            fill.setBackground(NativeTheme.rounded(NativeTheme.TAB_PINK, dp(2)));
            bar.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.01f, p / 100f)));
            View rest = new View(context);
            bar.addView(rest, new LinearLayout.LayoutParams(0, -1, Math.max(0.01f, 1f - p / 100f)));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(3));
            blp.topMargin = dp(7);
            info.addView(bar, blp);
        }
        ImageView trash = new ImageView(context);
        trash.setImageResource(R.drawable.ic_mock_trash);
        trash.setColorFilter(NativeTheme.tertiary(context));
        trash.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        trash.setPadding(dp(8), dp(8), dp(4), dp(8));
        trash.setContentDescription("删除下载");
        trash.setOnClickListener(v -> {
            Haptics.tap(v);
            VideoDownloadManager manager = VideoDownloadManager.get();
            if (manager != null) manager.remove(task);
        });
        row.addView(trash, new LinearLayout.LayoutParams(dp(40), dp(40)));
        return row;
    }

    private static VideoItem taskVideo(VideoDownloadManager.Task task) {
        VideoItem item = new VideoItem();
        item.bvid = task.bvid;
        item.aid = task.aid;
        item.cid = task.cid;
        item.title = task.title;
        item.pic = task.cover;
        item.owner = task.owner;
        item.duration = task.duration;
        VideoDownloadManager mgr = VideoDownloadManager.get();
        if (mgr != null) item.offlineDir = mgr.taskDirectory(task).getAbsolutePath();
        return item;
    }

    private void addEmpty(String text) {
        TextView empty = new TextView(context);
        empty.setText(text);
        empty.setTextColor(NativeTheme.secondary(context));
        empty.setTextSize(2, 12.5f);
        empty.setGravity(Gravity.CENTER);
        empty.setLineSpacing(dp(4), 1.1f);
        empty.setPadding(dp(18), dp(60), dp(18), dp(60));
        this.content.addView(empty, new LinearLayout.LayoutParams(-1, -2));
    }

    void destroy() {
        VideoDownloadManager manager = VideoDownloadManager.get();
        if (manager != null) manager.removeListener(this.downloadListener);
        this.watchGeneration++;
        this.main.removeCallbacksAndMessages(null);
        this.watchPool.shutdownNow();
    }

    private int dp(float value) {
        return NativeTheme.dp(context, value);
    }

    private int navigationBar() {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }
}
