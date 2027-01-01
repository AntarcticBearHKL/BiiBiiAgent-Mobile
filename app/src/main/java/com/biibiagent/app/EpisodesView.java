package com.biibiagent.app;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.view.GravityCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/* JADX INFO: loaded from: classes3.app */
final class EpisodesView extends FrameLayout {
    private final Adapter adapter;
    private long currentCid;
    private final RecyclerView list;
    private Listener listener;
    private List<VideoPage> pages;
    private ProgressSource progressSource;
    private final TextView status;
    private float swipeDownX;
    private float swipeDownY;
    private boolean swipeHorizontal;
    private float swipeLastX;
    private long swipeLastAt;
    private float swipeVelocityX;
    private TabSwipeListener swipeListener;
    private boolean swipeTracking;
    private final TextView titleView;
    private final ImageView downloadButton;
    private final LinearLayout selectHeader;
    private final TextView selectCount;
    private final TextView selectAllButton;
    private final TextView selectDownloadButton;
    private final TextView selectCancel;
    private final HashSet<Long> selectedCids = new HashSet<>();
    private boolean selectMode;

    interface Listener {
        void onSelect(VideoPage videoPage);

        default void onDownloadEpisodes(List<VideoPage> pages, Runnable onStarted) {
        }
    }

    interface ProgressSource {
        long position(VideoPage videoPage);

        boolean watched(VideoPage videoPage);
    }

    EpisodesView(Context context, List<VideoPage> pages, long currentCid) {
        super(context);
        this.pages = new ArrayList(pages);
        this.currentCid = currentCid;
        setBackgroundColor(NativeTheme.surface(context));
        this.list = new RecyclerView(context);
        this.list.setLayoutManager(new LinearLayoutManager(context));
        this.list.setClipToPadding(false);
        this.list.setPadding(0, NativeTheme.dp(context, 56.0f), 0, NativeTheme.dp(context, 96.0f) + navigationBar(context));
        this.list.setBackgroundColor(NativeTheme.surface(context));
        this.adapter = new Adapter();
        this.list.setAdapter(this.adapter);
        FrameLayout contentHost = new FrameLayout(context);
        contentHost.setBackgroundColor(NativeTheme.surface(context));
        contentHost.addView(this.list, new FrameLayout.LayoutParams(-1, -1));
        addView(contentHost, new FrameLayout.LayoutParams(-1, -1));
        View headerBlur = new View(context);
        headerBlur.setBackgroundColor(NativeTheme.surface(context));
        FrameLayout.LayoutParams headerBlurParams = new FrameLayout.LayoutParams(-1, NativeTheme.dp(context, 56.0f));
        headerBlurParams.gravity = 48;
        addView(headerBlur, headerBlurParams);
        FrameLayout header = new FrameLayout(context);
        header.setBackgroundColor(0);
        FrameLayout.LayoutParams headerParams = new FrameLayout.LayoutParams(-1, NativeTheme.dp(context, 56.0f));
        headerParams.gravity = 48;
        addView(header, headerParams);

        this.titleView = new TextView(context);
        this.titleView.setText("分集");
        this.titleView.setTextColor(NativeTheme.foreground(context));
        this.titleView.setTextSize(2, 16.0f);
        this.titleView.setTypeface(NativeTheme.titleTypeface(), 1);
        this.titleView.setGravity(16);
        FrameLayout.LayoutParams titleParams = new FrameLayout.LayoutParams(-2, -1);
        titleParams.leftMargin = NativeTheme.dp(context, 18.0f);
        header.addView(this.titleView, titleParams);

        this.downloadButton = new ImageView(context);
        this.downloadButton.setImageResource(R.drawable.ic_nav_download);
        this.downloadButton.setColorFilter(NativeTheme.secondary(context));
        this.downloadButton.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        this.downloadButton.setPadding(NativeTheme.dp(context, 8.0f), NativeTheme.dp(context, 8.0f),
            NativeTheme.dp(context, 8.0f), NativeTheme.dp(context, 8.0f));
        this.downloadButton.setContentDescription("下载分集");
        this.downloadButton.setClickable(true);
        this.downloadButton.setFocusable(true);
        FrameLayout.LayoutParams dlParams = new FrameLayout.LayoutParams(NativeTheme.dp(context, 40.0f), NativeTheme.dp(context, 40.0f));
        dlParams.gravity = GravityCompat.END | 16;
        dlParams.rightMargin = NativeTheme.dp(context, 10.0f);
        header.addView(this.downloadButton, dlParams);
        this.downloadButton.setOnClickListener(v -> {
            Haptics.tap(v);
            enterSelectMode();
        });

        this.selectHeader = new LinearLayout(context);
        this.selectHeader.setOrientation(LinearLayout.HORIZONTAL);
        this.selectHeader.setGravity(16);
        this.selectHeader.setPadding(NativeTheme.dp(context, 14.0f), 0, NativeTheme.dp(context, 10.0f), 0);
        this.selectHeader.setVisibility(GONE);
        FrameLayout.LayoutParams selParams = new FrameLayout.LayoutParams(-1, -1);
        header.addView(this.selectHeader, selParams);
        this.selectCancel = headerText(context, "取消");
        this.selectHeader.addView(this.selectCancel, new LinearLayout.LayoutParams(-2, -1));
        this.selectCount = headerText(context, "已选 0 集");
        LinearLayout.LayoutParams countLp = new LinearLayout.LayoutParams(0, -1, 1f);
        countLp.leftMargin = NativeTheme.dp(context, 14.0f);
        this.selectCount.setGravity(16);
        this.selectHeader.addView(this.selectCount, countLp);
        this.selectAllButton = headerText(context, "全选");
        this.selectHeader.addView(this.selectAllButton, new LinearLayout.LayoutParams(-2, -1));
        LinearLayout.LayoutParams dlBtnLp = new LinearLayout.LayoutParams(-2, NativeTheme.dp(context, 30.0f));
        dlBtnLp.leftMargin = NativeTheme.dp(context, 8.0f);
        dlBtnLp.gravity = 16;
        this.selectDownloadButton = new TextView(context);
        this.selectDownloadButton.setTextSize(2, 13.0f);
        this.selectDownloadButton.setTypeface(NativeTheme.titleTypeface());
        this.selectDownloadButton.setIncludeFontPadding(false);
        this.selectDownloadButton.setGravity(17);
        this.selectDownloadButton.setTextColor(0xFFFFFFFF);
        this.selectDownloadButton.setPadding(NativeTheme.dp(context, 14.0f), 0, NativeTheme.dp(context, 14.0f), 0);
        this.selectDownloadButton.setBackground(NativeTheme.rounded(NativeTheme.TAB_PINK, NativeTheme.dp(context, 15.0f)));
        this.selectDownloadButton.setClickable(true);
        this.selectDownloadButton.setFocusable(true);
        this.selectHeader.addView(this.selectDownloadButton, dlBtnLp);
        this.selectCancel.setOnClickListener(v -> {
            Haptics.tap(v);
            exitSelectMode();
        });
        this.selectAllButton.setOnClickListener(v -> {
            Haptics.tap(v);
            toggleSelectAll();
        });
        this.selectDownloadButton.setOnClickListener(v -> {
            Haptics.tap(v);
            requestDownloadSelected();
        });

        View line = new View(context);
        line.setBackgroundColor(NativeTheme.hairline(context));
        FrameLayout.LayoutParams lineParams = new FrameLayout.LayoutParams(-1, Math.max(1, NativeTheme.dp(context, 0.5f)));
        lineParams.gravity = 80;
        lineParams.leftMargin = NativeTheme.dp(context, 18.0f);
        lineParams.rightMargin = NativeTheme.dp(context, 18.0f);
        header.addView(line, lineParams);
        this.status = new TextView(context);
        this.status.setTextColor(NativeTheme.secondary(context));
        this.status.setTextSize(2, 13.0f);
        this.status.setTypeface(NativeTheme.bodyTypeface());
        this.status.setGravity(17);
        this.status.setText("暂无分集");
        this.status.setVisibility(pages.isEmpty() ? 0 : 8);
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(-2, -2);
        statusParams.gravity = 17;
        addView(this.status, statusParams);
        this.list.setVisibility(pages.isEmpty() ? 8 : 0);
    }

    private TextView headerText(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(2, 13.0f);
        view.setTypeface(NativeTheme.titleTypeface());
        view.setIncludeFontPadding(false);
        view.setSingleLine(true);
        view.setGravity(16);
        view.setTextColor(NativeTheme.foreground(context));
        view.setClickable(true);
        view.setFocusable(true);
        view.setPadding(NativeTheme.dp(context, 6.0f), 0, NativeTheme.dp(context, 6.0f), 0);
        return view;
    }

    private void enterSelectMode() {
        if (this.pages.isEmpty()) return;
        this.selectMode = true;
        this.selectedCids.clear();
        updateSelectHeader();
        this.adapter.notifyDataSetChanged();
    }

    void exitSelectMode() {
        if (!this.selectMode && this.selectedCids.isEmpty()) return;
        this.selectMode = false;
        this.selectedCids.clear();
        updateSelectHeader();
        this.adapter.notifyDataSetChanged();
    }

    private void updateSelectHeader() {
        boolean on = this.selectMode;
        this.titleView.setVisibility(on ? GONE : VISIBLE);
        this.downloadButton.setVisibility(on || this.pages.size() <= 1 ? GONE : VISIBLE);
        this.selectHeader.setVisibility(on ? VISIBLE : GONE);
        if (!on) return;
        int count = this.selectedCids.size();
        this.selectCount.setText("已选 " + count + " 集");
        this.selectAllButton.setText(count == this.pages.size() ? "取消全选" : "全选");
        this.selectDownloadButton.setText(count > 0 ? "下载(" + count + ")" : "下载");
        this.selectDownloadButton.setEnabled(count > 0);
        this.selectDownloadButton.setAlpha(count > 0 ? 1f : 0.35f);
    }

    private void toggleSelectAll() {
        if (this.selectedCids.size() == this.pages.size()) {
            this.selectedCids.clear();
        } else {
            for (int i = 0; i < this.pages.size(); i += 1) this.selectedCids.add(this.pages.get(i).cid);
        }
        updateSelectHeader();
        this.adapter.notifyDataSetChanged();
    }

    private void requestDownloadSelected() {
        if (this.selectedCids.isEmpty() || this.listener == null) return;
        ArrayList<VideoPage> chosen = new ArrayList<>();
        for (int i = 0; i < this.pages.size(); i += 1) {
            VideoPage page = this.pages.get(i);
            if (this.selectedCids.contains(page.cid)) chosen.add(page);
        }
        if (chosen.isEmpty()) return;
        this.listener.onDownloadEpisodes(chosen, this::exitSelectMode);
    }

    void setListener(Listener value) {
        this.listener = value;
    }

    void setOnSwipeListener(TabSwipeListener value) {
        this.swipeListener = value;
    }

    private void trackSwipeVelocity(MotionEvent event) {
        long now = event.getEventTime();
        float x = event.getRawX();
        long dt = now - this.swipeLastAt;
        if (dt > 0) {
            float instant = (x - this.swipeLastX) / (dt / 1000.0f);
            this.swipeVelocityX = (this.swipeVelocityX * 0.3f) + (0.7f * instant);
        }
        this.swipeLastX = x;
        this.swipeLastAt = now;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case 0:
                this.swipeDownX = event.getRawX();
                this.swipeDownY = event.getY();
                this.swipeLastX = this.swipeDownX;
                this.swipeLastAt = event.getEventTime();
                this.swipeVelocityX = 0.0f;
                this.swipeTracking = true;
                this.swipeHorizontal = false;
                return false;
            case 1:
            default:
                return false;
            case 2:
                if (!this.swipeTracking) return false;
                float dx = event.getX() - this.swipeDownX;
                float dy = event.getY() - this.swipeDownY;
                float slop = NativeTheme.dp(getContext(), 14.0f);
                if (Math.abs(dx) <= slop || Math.abs(dx) <= Math.abs(dy) * 1.4f) return false;
                this.swipeHorizontal = true;
                return true;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!this.swipeHorizontal) return super.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case 1:
            case 3:
                trackSwipeVelocity(event);
                float dx = event.getRawX() - this.swipeDownX;
                boolean cancelled = event.getActionMasked() == 3;
                if (this.swipeListener != null) this.swipeListener.onTabSwipeEnd(dx, this.swipeVelocityX, cancelled);
                this.swipeHorizontal = false;
                this.swipeTracking = false;
                return true;
            case 2:
                trackSwipeVelocity(event);
                if (this.swipeListener != null) this.swipeListener.onTabSwipeDrag(event.getRawX() - this.swipeDownX, this.swipeVelocityX);
                return true;
            default:
                return true;
        }
    }

    void setProgressSource(ProgressSource value) {
        this.progressSource = value;
        this.adapter.notifyDataSetChanged();
    }

    void refreshProgress() {
        this.adapter.notifyDataSetChanged();
    }

    long watchedSeconds(VideoPage page) {
        return this.progressSource != null ? Math.max(0L, this.progressSource.position(page)) : WatchStore.position(page.cid);
    }

    boolean watched(VideoPage page) {
        return this.progressSource != null ? this.progressSource.watched(page) : WatchStore.hasWatchedCid(page.cid);
    }

    void setPages(List<VideoPage> values, long currentCid) {
        this.pages = new ArrayList(values);
        this.currentCid = currentCid;
        if (this.pages.size() <= 1 && this.selectMode) exitSelectMode();
        this.status.setVisibility(this.pages.isEmpty() ? 0 : 8);
        this.list.setVisibility(this.pages.isEmpty() ? 8 : 0);
        updateSelectHeader();
        this.adapter.notifyDataSetChanged();
    }

    void setCurrentCid(long cid) {
        if (this.currentCid == cid) return;
        this.currentCid = cid;
        this.adapter.notifyDataSetChanged();
    }

    private static int navigationBar(Context context) {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : NativeTheme.dp(context, 24.0f);
    }

    private static String duration(int seconds) {
        if (seconds <= 0) return "";
        int hours = seconds / 3600;
        int minutes = (seconds % 3600) / 60;
        int secs = seconds % 60;
        if (hours > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs);
        return String.format(Locale.ROOT, "%02d:%02d", minutes, secs);
    }

    static String progressText(VideoPage page, long watched, boolean seen) {
        String total = duration(page.duration);
        if (watched <= 0) return seen ? "已看完" : total;
        long safeWatched = page.duration > 0 ? Math.min(watched, page.duration) : watched;
        String current = duration((int) safeWatched);
        if (page.duration <= 0 || ((long) page.duration) - safeWatched > 3) {
            return !total.isEmpty() ? current + " / " + total : "已看 " + current;
        }
        return "已看完";
    }

    private final class Adapter extends RecyclerView.Adapter<Adapter.Holder> {
        Adapter() {
        }

        final class Holder extends RecyclerView.ViewHolder {
            final LinearLayout row;
            final ImageView check;
            final TextView duration;
            final TextView title;

            Holder(LinearLayout row, LinearLayout wrap, ImageView check, TextView title, TextView duration) {
                super(wrap);
                this.row = row;
                this.check = check;
                this.title = title;
                this.duration = duration;
            }
        }

        @Override
        public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            Context context = parent.getContext();
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(16);
            row.setPadding(NativeTheme.dp(context, 20.0f), 0, NativeTheme.dp(context, 20.0f), 0);
            ImageView check = new ImageView(context);
            check.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(NativeTheme.dp(context, 21.0f), NativeTheme.dp(context, 21.0f));
            checkLp.rightMargin = NativeTheme.dp(context, 8.0f);
            row.addView(check, checkLp);
            TextView title = new TextView(context);
            title.setTextColor(NativeTheme.foreground(context));
            title.setTextSize(2, 14.5f);
            title.setTypeface(NativeTheme.bodyTypeface());
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(title, new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView duration = new TextView(context);
            duration.setTextColor(NativeTheme.tertiary(context));
            duration.setTextSize(2, 11.0f);
            duration.setTypeface(NativeTheme.numberTypeface());
            duration.setGravity(GravityCompat.END);
            duration.setSingleLine(true);
            LinearLayout.LayoutParams durationParams = new LinearLayout.LayoutParams(-2, -2);
            durationParams.leftMargin = NativeTheme.dp(context, 12.0f);
            row.addView(duration, durationParams);
            View line = new View(context);
            line.setBackgroundColor(NativeTheme.hairline(context));
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(-1, Math.max(1, NativeTheme.dp(context, 0.5f)));
            lineParams.leftMargin = NativeTheme.dp(context, 20.0f);
            lineParams.rightMargin = NativeTheme.dp(context, 20.0f);
            LinearLayout wrap = new LinearLayout(context);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.addView(row, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            wrap.addView(line, lineParams);
            wrap.setLayoutParams(new RecyclerView.LayoutParams(-1, NativeTheme.dp(context, 58.0f)));
            return new Holder(row, wrap, check, title, duration);
        }

        private GradientDrawable circleBg(Context context, boolean selected) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            int size = NativeTheme.dp(context, 20.0f);
            if (selected) {
                bg.setColor(NativeTheme.TAB_PINK);
            } else {
                bg.setColor(0);
                bg.setStroke(Math.max(1, NativeTheme.dp(context, 1.3f)), NativeTheme.tertiary(context));
            }
            return bg;
        }

        @Override
        public void onBindViewHolder(Holder holder, int position) {
            final VideoPage page = pages.get(position);
            Context ctx = EpisodesView.this.getContext();
            boolean current = page.cid == currentCid;
            boolean selected = selectMode && selectedCids.contains(page.cid);
            String text = (page.title == null || page.title.isEmpty()) ? "P" + page.page : page.title;
            int padH = NativeTheme.dp(ctx, selectMode ? 8.0f : 20.0f);
            holder.row.setPadding(padH, 0, NativeTheme.dp(ctx, selectMode ? 12.0f : 20.0f), 0);
            holder.check.setVisibility(selectMode ? VISIBLE : GONE);
            if (selectMode) {
                holder.check.setBackground(circleBg(ctx, selected));
                holder.check.setImageResource(R.drawable.ic_check_mark);
                holder.check.setColorFilter(selected ? 0xFFFFFFFF : 0x00000000);
                holder.check.setVisibility(VISIBLE);
                holder.row.setBackground(selected
                    ? NativeTheme.rounded(NativeTheme.isDark(ctx) ? 0x2B1A21 : 0xFFFFECF1, NativeTheme.dp(ctx, 12.0f))
                    : null);
            } else {
                holder.row.setBackground(null);
            }
            holder.title.setText(text);
            holder.title.setTextColor(selected || current ? NativeTheme.TAB_PINK : NativeTheme.foreground(ctx));
            long watched = watchedSeconds(page);
            boolean seen = watched(page);
            holder.duration.setText(progressText(page, watched, seen));
            int secondary;
            if (selected || current) secondary = NativeTheme.TAB_PINK;
            else if (watched > 0 || seen) secondary = NativeTheme.secondary(ctx);
            else secondary = NativeTheme.tertiary(ctx);
            holder.duration.setTextColor(secondary);
            holder.itemView.setOnClickListener(v -> {
                if (selectMode) {
                    Haptics.tap(v);
                    if (!selectedCids.remove(page.cid)) selectedCids.add(page.cid);
                    updateSelectHeader();
                    notifyItemChanged(holder.getAdapterPosition());
                    return;
                }
                if (page.cid == currentCid) return;
                currentCid = page.cid;
                notifyDataSetChanged();
                if (EpisodesView.this.listener != null) EpisodesView.this.listener.onSelect(page);
            });
        }

        @Override
        public int getItemCount() {
            return pages.size();
        }
    }
}
