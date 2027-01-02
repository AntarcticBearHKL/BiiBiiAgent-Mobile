package com.biibiagent.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RotateDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.drawable.TransitionDrawable;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputFilter;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.ReplacementSpan;
import android.util.Log;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.VelocityTracker;
import android.view.inputmethod.InputMethodManager;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CircleCrop;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes3.dex */
final class CommentsPanelView extends FrameLayout {
    private static final int ROW_COMMENT = 0;
    private static final int ROW_MORE = 2;
    private static final int ROW_REPLY = 1;
    private static final int REPLY_VISIBLE_BATCH = 5;
    private static final long REPLY_PREFETCH_START_DELAY_MS = 250L;
    private static final long REPLY_PREFETCH_STEP_DELAY_MS = 30L;
    private static final String TAG = "BiiBiiAgentComments";
    private static final Map<String, Bitmap> TINT_CACHE = new HashMap<>();
    private final CommentAdapter adapter;
    private final long aid;
    private final int commentType;
    private final Context context;
    private int commentsGeneration;
    private boolean destroyed;
    private Runnable dismissListener;
    private boolean dismissing;
    private final BiliExtras extras;
    private int bottomOverlayHeight;
    private boolean hasMore;
    private View headerBlur;
    private final TextView hot;
    private final TextView latest;
    private final int[] sortTextColor = new int[2];
    private final ValueAnimator[] sortColorAnimators = new ValueAnimator[2];
    private View sortPill;
    private int sortPillIndex = -1;
    private final RecyclerView list;
    private boolean loading;
    private final Handler main;
    private int page;
    private final ExecutorService pool;
    private final Set<Long> prefetchedReplies;
    private final ExecutorService replyPool;
    private final Map<Long, ReplyState> replyStates;
    private final Set<Long> likePending;
    private final ArrayDeque<CommentItem> replyPrefetchQueue;
    private boolean replyPrefetchActive;
    private View.OnLayoutChangeListener pendingAnchorListener;
    private Runnable pendingAnchorCancel;
    private ContentScrollListener scrollListener;
    private final Runnable replyPrefetchPump = new Runnable() {
        @Override // java.lang.Runnable
        public void run() {
            CommentsPanelView.this.pumpReplyPrefetch();
        }
    };
    private final Runnable blurResumeRunnable = new Runnable() {
        @Override // java.lang.Runnable
        public void run() {
            // Solid header has no backdrop capture to resume.
        }
    };
    private int sort;
    private final FrameLayout sortDock;
    private final TextView status;
    private long swipeLastAt;
    private float swipeLastX;
    private TabSwipeListener swipeListener;
    private float swipeStartX;
    private float swipeStartY;
    private float swipeVelocityX;
    private boolean swiping;

    /* JADX INFO: Access modifiers changed from: private */
    interface ImageAction {
        void open(List<String> list, int i);
    }

    /* JADX INFO: Access modifiers changed from: private */
    interface RunnableAction {
        void run();
    }

    CommentsPanelView(Context context, BiliApi api, BiliExtras extras, long aid) {
        this(context, api, extras, aid, 1);
    }

    CommentsPanelView(Context context, BiliApi api, BiliExtras extras, long aid, int commentType) {
        super(context);
        this.adapter = new CommentAdapter();
        this.pool = Executors.newSingleThreadExecutor();
        this.replyPool = Executors.newFixedThreadPool(3);
        this.main = new Handler(Looper.getMainLooper());
        this.replyStates = new HashMap();
        this.likePending = new HashSet();
        this.prefetchedReplies = new HashSet();
        this.replyPrefetchQueue = new ArrayDeque();
        this.commentsGeneration = 0;
        this.replyPrefetchActive = false;
        this.page = 1;
        this.sort = 1;
        this.loading = false;
        this.hasMore = true;
        this.destroyed = false;
        this.swipeStartX = 0.0f;
        this.swipeStartY = 0.0f;
        this.swipeLastX = 0.0f;
        this.swiping = false;
        this.swipeVelocityX = 0.0f;
        this.swipeLastAt = 0L;
        this.context = context;
        this.extras = extras;
        this.aid = aid;
        this.commentType = commentType;
        setBackgroundColor(NativeTheme.surface(context));
        setClickable(true);
        FrameLayout headerBar = new FrameLayout(context);
        headerBar.setBackgroundColor(0);
        FrameLayout.LayoutParams headerParams = new FrameLayout.LayoutParams(-1, NativeTheme.dp(context, 56.0f));
        headerParams.gravity = 48;
        addView(headerBar, headerParams);
        View headerLine = new View(context);
        headerLine.setBackgroundColor(NativeTheme.hairline(context));
        FrameLayout.LayoutParams headerLineParams = new FrameLayout.LayoutParams(-1, Math.max(1, NativeTheme.dp(context, 0.5f)));
        headerLineParams.gravity = 80;
        headerLineParams.leftMargin = NativeTheme.dp(context, 18.0f);
        headerLineParams.rightMargin = NativeTheme.dp(context, 18.0f);
        headerBar.addView(headerLine, headerLineParams);
        TextView heading = new TextView(context);
        heading.setText("评论");
        heading.setTextColor(NativeTheme.foreground(context));
        heading.setTextSize(2, 16.0f);
        heading.setLetterSpacing(0.01f);
        heading.setTypeface(NativeTheme.bodyTypeface());
        FrameLayout.LayoutParams headingParams = new FrameLayout.LayoutParams(-2, NativeTheme.dp(context, 36.0f));
        headingParams.leftMargin = NativeTheme.dp(context, 18.0f);
        headingParams.topMargin = NativeTheme.dp(context, 10.0f);
        heading.setGravity(16);
        addView(heading, headingParams);
        this.sortDock = new FrameLayout(context);
        this.sortDock.setBackground(null);
        this.sortDock.setElevation(0.0f);
        FrameLayout.LayoutParams dockParams = new FrameLayout.LayoutParams(NativeTheme.dp(context, 105.0f), NativeTheme.dp(context, 36.0f));
        dockParams.gravity = 8388661;
        dockParams.topMargin = NativeTheme.dp(context, 10.0f);
        dockParams.rightMargin = NativeTheme.dp(context, 14.0f);
        addView(this.sortDock, dockParams);
        LinearLayout sortRow = new LinearLayout(context);
        sortRow.setOrientation(0);
        sortRow.setGravity(17);
        sortRow.setPadding(NativeTheme.dp(context, 5.0f), 0, NativeTheme.dp(context, 5.0f), 0);
        this.sortPill = new View(context);
        this.sortPill.setBackground(NativeTheme.rounded(NativeTheme.tabPill(context), NativeTheme.dp(context, 10.0f)));
        this.sortDock.addView(this.sortPill, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.START));
        this.latest = new TextView(context);
        this.hot = new TextView(context);
        TextView[] textViewArr = {this.latest, this.hot};
        int i = 0;
        while (i < 2) {
            FrameLayout.LayoutParams headingParams2 = headingParams;
            TextView button = textViewArr[i];
            button.setTextSize(2, 14.0f);
            button.setLetterSpacing(0.01f);
            button.setGravity(17);
            button.setClickable(true);
            button.setBackground(null);
            button.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                           int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    if ((right - left) != (oldRight - oldLeft) || left != oldLeft || top != oldTop) {
                        positionSortPill(false);
                    }
                }
            });
            sortRow.addView(button, new LinearLayout.LayoutParams(NativeTheme.dp(context, 46.0f), NativeTheme.dp(context, 30.0f)));
            i++;
            headingParams = headingParams2;
            dockParams = dockParams;
            textViewArr = textViewArr;
        }
        this.latest.setText("最新");
        this.hot.setText("最热");
        LinearLayout.LayoutParams latestParams = (LinearLayout.LayoutParams) this.latest.getLayoutParams();
        latestParams.rightMargin = NativeTheme.dp(context, 3.0f);
        this.latest.setLayoutParams(latestParams);
        this.sortDock.addView(sortRow, new FrameLayout.LayoutParams(-1, -1));
        sortRow.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                    positionSortPill(false);
                }
            }
        });
        this.sortDock.post(new Runnable() {
            @Override
            public void run() {
                positionSortPill(false);
            }
        });
        this.latest.setOnClickListener(new View.OnClickListener() {
        final CommentsPanelView f$0 = CommentsPanelView.this; // from class: com.biibiagent.app.CommentsPanelView$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                this.f$0.lambda$new$0(view);
            }
        });
        this.hot.setOnClickListener(new View.OnClickListener() {
        final CommentsPanelView f$0 = CommentsPanelView.this; // from class: com.biibiagent.app.CommentsPanelView$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                this.f$0.lambda$new$1(view);
            }
        });
        this.status = new TextView(context);
        this.status.setTextColor(NativeTheme.secondary(context));
        this.status.setTextSize(2, 14.0f);
        this.status.setGravity(17);
        this.status.setVisibility(8);
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(-1, -2);
        statusParams.gravity = 17;
        addView(this.status, statusParams);
        // Re-centered dynamically once the host reports the bottom drawer height.
        this.list = new RecyclerView(context);
        this.list.setLayoutManager(new LinearLayoutManager(context));
        this.list.setBackgroundColor(0);
        this.list.setItemAnimator(null);
        this.list.setHasFixedSize(false);
        this.list.setItemViewCacheSize(24);
        RecyclerView.RecycledViewPool recyclePool = new RecyclerView.RecycledViewPool();
        recyclePool.setMaxRecycledViews(0, 16);
        recyclePool.setMaxRecycledViews(1, 16);
        recyclePool.setMaxRecycledViews(2, 6);
        this.list.setRecycledViewPool(recyclePool);
        this.adapter.setHasStableIds(true);
        this.list.setClipToPadding(false);
        this.list.setPadding(0, NativeTheme.dp(context, 58.0f), 0, NativeTheme.dp(context, 184.0f));
        this.list.setAdapter(this.adapter);
        this.list.addOnScrollListener(new RecyclerView.OnScrollListener() {
        final CommentsPanelView f$0 = CommentsPanelView.this; // from class: com.biibiagent.app.CommentsPanelView.1
            @Override // androidx.recyclerview.widget.RecyclerView.OnScrollListener
            public void onScrollStateChanged(RecyclerView view, int newState) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE) {
                    CommentsPanelView.this.cancelPendingAnchorRestore();
                }
            }

            @Override // androidx.recyclerview.widget.RecyclerView.OnScrollListener
            public void onScrolled(RecyclerView view, int dx, int dy) {
                if (CommentsPanelView.this.scrollListener != null && dy != 0) {
                    CommentsPanelView.this.scrollListener.onContentScroll(dy, view.computeVerticalScrollOffset());
                }
                if (!view.canScrollVertically(1)) {
                    CommentsPanelView.this.load(false);
                }
            }
        });
        FrameLayout contentHost = new FrameLayout(context);
        contentHost.setBackgroundColor(NativeTheme.surface(context));
        contentHost.addView(this.list, new FrameLayout.LayoutParams(-1, -1));
        addView(contentHost, new FrameLayout.LayoutParams(-1, -1));
        this.headerBlur = new View(context);
        this.headerBlur.setBackgroundColor(NativeTheme.surface(context));
        FrameLayout.LayoutParams headerBlurParams = new FrameLayout.LayoutParams(-1, NativeTheme.dp(context, 56.0f));
        headerBlurParams.gravity = 48;
        addView(this.headerBlur, headerBlurParams);
        headerBar.bringToFront();
        this.sortDock.bringToFront();
        heading.bringToFront();
        this.status.bringToFront();
        updateSort();
        load(true);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(View v) {
        Haptics.tap(v);
        switchSort(0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$1(View v) {
        Haptics.tap(v);
        switchSort(1);
    }

    /**
     * Height of the bottom drawer/peek overlaid on this panel. The status label
     * is centered in the panel area that remains visible above that overlay.
     */
    void setBottomOverlayHeight(int heightPx) {
        int value = Math.max(0, heightPx);
        if (this.bottomOverlayHeight == value) return;
        this.bottomOverlayHeight = value;
        this.status.setTranslationY(-value / 2.0f);
    }

    void setOnSwipeListener(TabSwipeListener value) {
        this.swipeListener = value;
    }

    void setOnDismissListener(Runnable value) {
        this.dismissListener = value;
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public void dismissWithAnimation() {
        dismissAnimated(1.0f);
    }

    private void dismissAnimated(float direction) {
        if (this.dismissing) {
            return;
        }
        this.dismissing = true;
        setClickable(false);
        int width = getWidth();
        if (width <= 0) {
            if (this.dismissListener != null) {
                this.dismissListener.run();
                return;
            }
            return;
        }
        float startX = getTranslationX();
        float targetX = (direction < 0.0f ? -1.0f : 1.0f) * width;
        float remaining = Math.min(1.0f, Math.abs(targetX - startX) / Math.max(1.0f, width));
        setPivotX(width / 2.0f);
        setPivotY(getHeight() / 2.0f);
        animate().cancel();
        animate().translationX(targetX).alpha(0.0f).scaleX(0.94f).scaleY(0.94f).setInterpolator(new DecelerateInterpolator(1.4f)).setDuration(Math.max(150, Math.round((200.0f * remaining) + 140.0f))).withEndAction(new Runnable() {
        final CommentsPanelView f$0 = CommentsPanelView.this; // from class: com.biibiagent.app.CommentsPanelView$$ExternalSyntheticLambda6
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$dismissAnimated$2();
            }
        }).start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$dismissAnimated$2() {
        if (this.dismissListener != null) {
            this.dismissListener.run();
        }
    }

    private void springBackFromSwipe() {
        if (getWidth() <= 0) {
            return;
        }
        setPivotX(getWidth() / 2.0f);
        setPivotY(getHeight() / 2.0f);
        animate().cancel();
        animate().translationX(0.0f).scaleX(1.0f).scaleY(1.0f).alpha(1.0f).setInterpolator(new DecelerateInterpolator(1.4f)).setDuration(180L).start();
    }

    void setOnContentScrollListener(ContentScrollListener value) {
        this.scrollListener = value;
    }

    private void switchSort(int next) {
        if (next == this.sort) {
            return;
        }
        this.sort = next;
        updateSort();
        load(true);
    }

    private void updateSort() {
        int i = 0;
        while (i < 2) {
            final TextView button = i == 0 ? this.latest : this.hot;
            boolean on = (i == 0 && this.sort == 0) || (i == 1 && this.sort == 1);
            Context context = this.context;
            int fg = on ? NativeTheme.tabSelected(context) : NativeTheme.tabUnselected(context);
            button.setTypeface(on ? NativeTheme.titleTypeface() : NativeTheme.bodyTypeface());
            if (this.sortTextColor[i] == 0 || this.sortTextColor[i] == fg) {
                button.setTextColor(fg);
            } else {
                ValueAnimator old = this.sortColorAnimators[i];
                if (old != null) {
                    old.cancel();
                    this.sortColorAnimators[i] = null;
                }
                ValueAnimator animator = ValueAnimator.ofObject(new ArgbEvaluator(), this.sortTextColor[i], fg);
                animator.setDuration(220L);
                animator.setInterpolator(DrawerMotion.easeOut());
                animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(ValueAnimator animation) {
                        button.setTextColor((Integer) animation.getAnimatedValue());
                    }
                });
                animator.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        button.setTextColor(fg);
                    }
                });
                this.sortColorAnimators[i] = animator;
                animator.start();
            }
            this.sortTextColor[i] = fg;
            i++;
        }
        boolean changed = this.sortPillIndex >= 0 && this.sortPillIndex != this.sort;
        positionSortPill(changed);
    }

    private void positionSortPill(boolean animate) {
        if (this.sortDock == null || this.sortPill == null) return;
        TextView button = this.sort == 0 ? this.latest : this.hot;
        if (button == null || button.getWidth() <= 0) {
            this.sortDock.post(new Runnable() {
                @Override
                public void run() {
                    positionSortPill(false);
                }
            });
            return;
        }
        float targetX = button.getLeft();
        float targetY = button.getTop();
        FrameLayout.LayoutParams lp = this.sortPill.getLayoutParams() instanceof FrameLayout.LayoutParams
            ? (FrameLayout.LayoutParams) this.sortPill.getLayoutParams()
            : new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.START);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = 0;
        int targetLpW = button.getWidth();
        int targetLpH = button.getHeight();
        int targetLpTop = Math.round(targetY);
        if (lp.width != targetLpW || lp.height != targetLpH || lp.topMargin != targetLpTop) {
            lp.width = targetLpW;
            lp.height = targetLpH;
            lp.topMargin = targetLpTop;
            this.sortPill.setLayoutParams(lp);
        }
        boolean changed = this.sortPillIndex != this.sort;
        this.sortPill.animate().cancel();
        if (animate && changed && this.sortPillIndex >= 0) {
            this.sortPill.animate().translationX(targetX)
                .setDuration(260L).setInterpolator(DrawerMotion.easeOut()).start();
        } else {
            this.sortPill.setTranslationX(targetX);
        }
        this.sortPillIndex = this.sort;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void load(final boolean reset) {
        // A reset (e.g. right after sending a comment) must preempt an in-flight
        // request instead of being ignored; otherwise the list would stay stale.
        if (!reset && this.loading) {
            return;
        }
        if (!this.hasMore && !reset) {
            return;
        }
        if (reset) {
            cancelPendingAnchorRestore();
            this.page = 1;
            this.hasMore = true;
            this.adapter.clear();
            this.replyStates.clear();
            this.commentsGeneration++;
            this.replyPrefetchQueue.clear();
            this.prefetchedReplies.clear();
            this.replyPrefetchActive = false;
            this.main.removeCallbacks(this.replyPrefetchPump);
        }
        this.loading = true;
        final int requestGeneration = this.commentsGeneration;
        if (this.adapter.getItemCount() == 0) {
            this.status.setText("正在加载评论…");
            this.status.setVisibility(0);
        }
        final int requestPage = this.page;
        final int requestSort = this.sort;
        this.pool.execute(new Runnable() {
        final CommentsPanelView f$0 = CommentsPanelView.this; // from class: com.biibiagent.app.CommentsPanelView$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$load$4(requestPage, requestSort, reset, requestGeneration);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$load$4(int requestPage, int requestSort, final boolean reset, final int requestGeneration) {
        JSONObject snapshot = OfflineSnapshot.comments(this.aid, requestPage, requestSort, this.commentType);
        final JSONObject value = snapshot != null ? snapshot
            : this.extras.comments(this.aid, requestPage, requestSort, this.commentType);
        this.main.post(new Runnable() {
        final CommentsPanelView f$0 = CommentsPanelView.this; // from class: com.biibiagent.app.CommentsPanelView$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$load$3(value, reset, requestGeneration);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$load$3(JSONObject value, boolean reset, int requestGeneration) {
        if (this.destroyed || requestGeneration != this.commentsGeneration) {
            return;
        }
        this.loading = false;
        if (value == null || !value.optBoolean("ok", false)) {
            this.status.setText(value != null ? value.optString("error", "评论加载失败") : "评论加载失败");
            this.status.setVisibility(0);
            return;
        }
        ArrayList<CommentItem> rows = new ArrayList<>();
        JSONArray array = value.optJSONArray("items");
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.optJSONObject(i);
                if (row != null) {
                    rows.add(CommentItem.from(row));
                }
            }
        }
        if (reset) {
            this.adapter.setItems(rows);
        } else {
            this.adapter.append(rows);
        }
        this.page++;
        this.hasMore = value.optBoolean("hasMore", rows.size() >= 20);
        if (this.adapter.getItemCount() == 0) {
            this.status.setText("无评论");
            this.status.setVisibility(0);
        } else {
            this.status.setVisibility(8);
        }
        if (!rows.isEmpty()) {
            enqueueReplyPrefetches(rows, reset ? REPLY_PREFETCH_START_DELAY_MS : 0L);
        }
    }

    private void showReplyDialog(final CommentItem target, final long rootRpid, final boolean replyingToReply) {
        if (target == null || target.rpid <= 0 || this.destroyed) return;
        final String name = (target.user == null || target.user.isEmpty()) ? "用户" : target.user;
        final String prefix = "回复 @" + name + " :";
        final String initial = replyingToReply ? prefix + " " : "";
        ReplyComposerPanel.OnSubmit submit = new ReplyComposerPanel.OnSubmit() {
            @Override
            public void submit(String text) {
                String body = text.trim();
                if (replyingToReply && !body.startsWith(prefix)) {
                    body = (prefix + " " + body).trim();
                }
                submitReply(target.rpid, rootRpid, body);
            }
        };
        MainActivity host = null;
        Context current = this.context;
        while (current instanceof android.content.ContextWrapper) {
            if (current instanceof MainActivity) {
                host = (MainActivity) current;
                break;
            }
            current = ((android.content.ContextWrapper) current).getBaseContext();
        }
        GlassTabBarView drawer = host == null ? null : host.sharedTabBar();
        if (drawer != null) {
            // Reuse the shared bottom drawer; its content cross-fades into the
            // reply composer and the drawer itself grows for the keyboard.
            drawer.openReply("回复 @" + name, "回复 @" + name, initial, target.message, target.emotes, submit);
            return;
        }
        FrostedInputDialog.showReply(this.context,
            "回复 @" + name,
            "回复 @" + name,
            initial,
            "发送", false, 1000,
            target.message, target.emotes,
            new FrostedInputDialog.OnSubmit() {
                @Override
                public void submit(String text) {
                    submit.submit(text);
                }
            });
    }

    private void submitReply(final long parentRpid, final long rootRpid, final String text) {
        this.pool.execute(new Runnable() {
            @Override
            public void run() {
                final JSONObject result = CommentsPanelView.this.extras.sendCommentReply(
                    CommentsPanelView.this.aid, rootRpid, parentRpid, text);
                CommentsPanelView.this.main.post(new Runnable() {
                    @Override
                    public void run() {
                        boolean ok = result != null && result.optBoolean("ok", false);
                        String message = ok ? "回复已发送" : (result == null ? "发送失败" : result.optString("error", "发送失败"));
                        Toast.makeText(CommentsPanelView.this.context, message, Toast.LENGTH_SHORT).show();
                        if (ok) CommentsPanelView.this.refreshThreadAfterReply(rootRpid);
                    }
                });
            }
        });
    }

    private void refreshThreadAfterReply(long rootRpid) {
        CommentItem root = null;
        for (CommentItem item : this.adapter.comments) {
            if (item.rpid == rootRpid) {
                root = item;
                break;
            }
        }
        if (root == null) {
            load(true);
            return;
        }
        // Refresh only this comment's reply thread: drop its cached page and any
        // queued prefetch, then immediately fetch page 1 in the expanded state.
        ReplyState previous = this.replyStates.remove(Long.valueOf(rootRpid));
        this.prefetchedReplies.remove(Long.valueOf(rootRpid));
        for (java.util.Iterator<CommentItem> it = this.replyPrefetchQueue.iterator(); it.hasNext(); ) {
            CommentItem queued = it.next();
            if (queued != null && queued.rpid == rootRpid) it.remove();
        }
        int total = root.rcount + 1;
        if (previous != null) total = Math.max(total, previous.total + 1);
        root.rcount = Math.max(root.rcount, total);
        ReplyState fresh = new ReplyState();
        fresh.total = total;
        fresh.expanded = true;
        fresh.pendingExpand = true;
        fresh.userLoading = true;
        this.replyStates.put(Long.valueOf(rootRpid), fresh);
        notifyCommentChanged(rootRpid);
        RecyclerView.ViewHolder holder = this.list.findViewHolderForItemId(rootRpid);
        if (holder instanceof CommentHolder) {
            ((CommentHolder) holder).row.setReplyLoading(true);
        }
        updateReplyToggleRow(rootRpid);
        fetchReplyPage(rootRpid, 1, true);
    }

    private void notifyLikeChanged(long rpid) {
        notifyCommentChanged(rpid);
    }

    private void notifyCommentChanged(long rpid) {
        if (this.destroyed) return;
        for (int i = 0; i < this.adapter.rows.size(); i++) {
            Row row = this.adapter.rows.get(i);
            if ((row.type == 0 || row.type == 1) && row.item.rpid == rpid) {
                this.adapter.notifyItemChanged(i);
            }
        }
    }

    private void collapseRepliesIfExpanded(CommentItem item) {
        if (item == null) return;
        ReplyState state = this.replyStates.get(Long.valueOf(item.rpid));
        if (state == null) return;
        if (state.expanded || state.pendingExpand) {
            state.pendingExpand = false;
            state.collapseRequested = state.loading;
            if (state.expanded) {
                state.expanded = false;
                state.visible = Math.min(REPLY_VISIBLE_BATCH, state.items.size());
                commitRowChange(item.rpid);
            }
        }
    }

    /** Tap on the gap above a comment toggles its text if truncated, otherwise its replies. */
    private void activateComment(CommentItem item) {
        if (item == null) return;
        if (item.textCollapsed) {
            toggleCommentText(item);
            return;
        }
        toggleReplies(item);
    }

    /**
     * Like / un-like one root comment or one reply. The item instance lives either
     * in adapter.comments, in a row template, or in ReplyState.items, so mutating
     * it in place keeps all caches and reply lists in sync; the network result
     * only rolls the optimistic change back on failure.
     */
    public void toggleLike(final CommentItem item) {
        if (item == null || item.rpid <= 0) return;
        final long key = item.rpid;
        if (!this.likePending.add(Long.valueOf(key))) return;
        final boolean oldLiked = item.liked;
        final int oldLike = item.like;
        final boolean target = !oldLiked;
        item.liked = target;
        item.like = Math.max(0, oldLike + (target ? 1 : -1));
        notifyLikeChanged(key);
        this.pool.execute(new Runnable() {
            @Override
            public void run() {
                final JSONObject result = CommentsPanelView.this.extras.likeReply(
                    CommentsPanelView.this.aid, key, target);
                CommentsPanelView.this.main.post(new Runnable() {
                    @Override
                    public void run() {
                        CommentsPanelView.this.likePending.remove(Long.valueOf(key));
                        boolean ok = result != null && result.optBoolean("ok", false);
                        if (ok) return;
                        item.liked = oldLiked;
                        item.like = oldLike;
                        CommentsPanelView.this.notifyLikeChanged(key);
                        String message = result == null ? "点赞失败" : result.optString("error", "点赞失败");
                        Toast.makeText(CommentsPanelView.this.context, message, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void enqueueReplyPrefetches(List<CommentItem> comments, long initialDelayMs) {
        if (this.destroyed || comments == null || comments.isEmpty()) {
            return;
        }
        boolean added = false;
        for (CommentItem item : comments) {
            if (item == null || item.rpid <= 0 || item.rcount <= 0) {
                continue;
            }
            Long key = Long.valueOf(item.rpid);
            if (!this.prefetchedReplies.add(key)) {
                continue;
            }
            ReplyState state = this.replyStates.get(key);
            if (state != null && (state.loading || state.loadedOnce)) {
                continue;
            }
            this.replyPrefetchQueue.addLast(item);
            added = true;
        }
        if (added && !this.replyPrefetchActive) {
            scheduleReplyPrefetch(initialDelayMs);
        }
    }

    private void scheduleReplyPrefetch(long delayMs) {
        if (this.destroyed || this.replyPrefetchActive || this.replyPrefetchQueue.isEmpty()) {
            return;
        }
        this.main.removeCallbacks(this.replyPrefetchPump);
        this.main.postDelayed(this.replyPrefetchPump, Math.max(0L, delayMs));
    }

    private void pumpReplyPrefetch() {
        if (this.destroyed || this.replyPrefetchActive) {
            return;
        }
        CommentItem item = null;
        while (!this.replyPrefetchQueue.isEmpty()) {
            CommentItem next = this.replyPrefetchQueue.pollFirst();
            if (next == null || next.rpid <= 0) {
                continue;
            }
            ReplyState state = this.replyStates.get(Long.valueOf(next.rpid));
            if (state != null && (state.loading || state.loadedOnce)) {
                continue;
            }
            item = next;
            break;
        }
        if (item == null) {
            return;
        }
        Long key = Long.valueOf(item.rpid);
        ReplyState state = this.replyStates.get(key);
        if (state == null) {
            state = new ReplyState();
            state.total = item.rcount;
            this.replyStates.put(key, state);
        }
        this.replyPrefetchActive = true;
        Log.i(TAG, "replyPrefetch start rpid=" + item.rpid + " rcount=" + item.rcount);
        fetchReplyPage(item.rpid, 1, false, true);
    }

    private void finishReplyPrefetch() {
        this.replyPrefetchActive = false;
        if (!this.destroyed && !this.replyPrefetchQueue.isEmpty()) {
            scheduleReplyPrefetch(REPLY_PREFETCH_STEP_DELAY_MS);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toggleReplies(CommentItem item) {
        if (item == null || item.rpid <= 0) {
            return;
        }
        ReplyState state = this.replyStates.get(Long.valueOf(item.rpid));
        int total = item.rcount;
        if (state != null) {
            total = Math.max(total, state.total);
        }
        if (total <= 0 && (state == null || state.items.isEmpty())) {
            return;
        }
        Haptics.tap(this);
        if (state == null) {
            state = new ReplyState();
            state.total = total;
            this.replyStates.put(Long.valueOf(item.rpid), state);
        }
        state.collapseRequested = false;
        if (state.expanded) {
            state.expanded = false;
            state.visible = Math.min(REPLY_VISIBLE_BATCH, state.items.size());
            state.collapseRequested = state.loading;
            commitRowChange(item.rpid);
            return;
        }
        if (state.pendingExpand) {
            RecyclerView.ViewHolder pendingHolder = this.list.findViewHolderForItemId(item.rpid);
            if (pendingHolder instanceof CommentHolder) {
                ((CommentHolder) pendingHolder).row.setReplyLoading(true);
            }
            updateReplyToggleRow(item.rpid);
            return;
        }
        if (state.loadedOnce && !state.items.isEmpty()) {
            state.visible = Math.min(REPLY_VISIBLE_BATCH, state.items.size());
            state.expanded = true;
            commitRowChange(item.rpid);
            return;
        }
        if (state.loadedOnce) {
            state.loadedOnce = false;
            state.nextPage = 1;
            state.hasMore = true;
        }
        state.pendingExpand = true;
        state.expanded = true;
        state.userLoading = true;
        RecyclerView.ViewHolder holder = this.list.findViewHolderForItemId(item.rpid);
        if (holder instanceof CommentHolder) {
            ((CommentHolder) holder).row.setReplyLoading(true);
        }
        updateReplyToggleRow(item.rpid);
        if (!state.loading) {
            fetchReplyPage(item.rpid, 1, true);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void prefetchReplies(CommentItem item) {
        if (item == null) {
            return;
        }
        enqueueReplyPrefetches(java.util.Collections.singletonList(item), 0L);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void loadMoreReplies(CommentItem item) {
        if (item == null) {
            return;
        }
        Haptics.tap(this);
        ReplyState state = this.replyStates.get(Long.valueOf(item.rpid));
        if (state == null || state.loading) {
            return;
        }
        if (state.loadedOnce && state.visible < state.items.size()) {
            state.visible = Math.min(state.items.size(), state.visible + REPLY_VISIBLE_BATCH);
            state.hasMore = state.visible < state.items.size() || state.serverMore;
            state.exhausted = !state.hasMore;
            commitRowChange(item.rpid);
            return;
        }
        if (state.loadedOnce && !state.hasMore) {
            return;
        }
        if (!state.loadedOnce) {
            fetchReplyPage(item.rpid, 1, true);
        } else {
            fetchReplyPage(item.rpid, state.nextPage, false);
        }
    }

    private void fetchReplyPage(long rpid, int requestPage, boolean expand) {
        fetchReplyPage(rpid, requestPage, expand, false);
    }

    private void fetchReplyPage(final long rpid, final int requestPage, final boolean expand, final boolean prefetch) {
        ReplyState state = this.replyStates.get(Long.valueOf(rpid));
        if (state == null) {
            if (prefetch) {
                finishReplyPrefetch();
            }
            return;
        }
        final int generation = this.commentsGeneration;
        final int token = ++state.token;
        state.loading = true;
        if (!prefetch) {
            state.userLoading = true;
            RecyclerView.ViewHolder holder = this.list.findViewHolderForItemId(rpid);
            if (holder instanceof CommentHolder) {
                ((CommentHolder) holder).row.setReplyLoading(true);
            }
            updateReplyToggleRow(rpid);
        }
        if (state.expanded) {
            this.adapter.notifyMoreChanged(rpid);
        }
        this.replyPool.execute(new Runnable() {
        final CommentsPanelView f$0 = CommentsPanelView.this; // from class: com.biibiagent.app.CommentsPanelView$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$fetchReplyPage$6(rpid, requestPage, expand, prefetch, generation, token);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$fetchReplyPage$6(final long rpid, final int requestPage, final boolean expand, final boolean prefetch, final int generation, final int token) {
        JSONObject snapshot = OfflineSnapshot.commentsReplies(this.aid, rpid, requestPage, this.commentType);
        final JSONObject value = snapshot != null ? snapshot
            : this.extras.commentsReplies(this.aid, rpid, requestPage, this.commentType);
        this.main.post(new Runnable() {
        final CommentsPanelView f$0 = CommentsPanelView.this; // from class: com.biibiagent.app.CommentsPanelView$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$fetchReplyPage$5(rpid, expand, value, prefetch, requestPage, generation, token);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$fetchReplyPage$5(long rpid, boolean expand, JSONObject value, boolean prefetch, int requestPage, int generation, int token) {
        ReplyState current;
        boolean wantsExpand;
        if (this.destroyed || generation != this.commentsGeneration) {
            if (prefetch) finishReplyPrefetch();
            return;
        }
        current = this.replyStates.get(Long.valueOf(rpid));
        if (current == null || current.token != token) {
            if (prefetch) {
                finishReplyPrefetch();
            }
            return;
        }
        boolean z = false;
        current.loading = false;
        current.userLoading = false;
        if (current.collapseRequested) {
            current.collapseRequested = false;
            wantsExpand = false;
            current.pendingExpand = false;
        } else if (!expand && !current.pendingExpand) {
            wantsExpand = false;
        } else {
            wantsExpand = true;
        }
        current.pendingExpand = false;
        if (value == null || !value.optBoolean("ok", false)) {
            if (current.items.isEmpty()) {
                current.hasMore = false;
                current.expanded = false;
            } else {
                current.hasMore = true;
            }
            if (wantsExpand || !prefetch) {
                commitRowChange(rpid);
            }
            if (prefetch) {
                finishReplyPrefetch();
            }
            return;
        }
        JSONArray array = value.optJSONArray("items");
        int added = 0;
        if (array != null) {
            HashSet<Long> ids = new HashSet<>();
            for (CommentItem existing : current.items) {
                ids.add(Long.valueOf(existing.rpid));
            }
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.optJSONObject(i);
                if (row != null) {
                    CommentItem item = CommentItem.from(row);
                    if (item.rpid > 0 && ids.add(Long.valueOf(item.rpid))) {
                        current.items.add(item);
                        added++;
                    }
                }
            }
        }
        current.loadedOnce = true;
        current.nextPage = requestPage + 1;
        int total = value.optInt("count", current.total);
        current.total = Math.max(current.total, total);
        int previous = current.visible;
        current.visible = (wantsExpand || prefetch)
            ? Math.min(REPLY_VISIBLE_BATCH, current.items.size())
            : Math.min(current.items.size(), previous + REPLY_VISIBLE_BATCH);
        current.serverMore = value.optBoolean("hasMore", false);
        if (!wantsExpand && !prefetch && added == 0 && current.visible >= current.items.size()) {
            current.serverMore = false;
        }
        if (current.visible < current.items.size() || current.serverMore) {
            z = true;
        }
        current.hasMore = z;
        current.expanded = wantsExpand;
        current.exhausted = !current.hasMore;
        if (current.visible == 0 && !current.items.isEmpty()) {
            current.visible = Math.min(REPLY_VISIBLE_BATCH, current.items.size());
        }
        if (wantsExpand || !prefetch) {
            commitRowChange(rpid);
        }
        if (prefetch) {
            finishReplyPrefetch();
        }
    }

    private void cancelPendingAnchorRestore() {
        if (this.pendingAnchorCancel != null) {
            this.main.removeCallbacks(this.pendingAnchorCancel);
            this.pendingAnchorCancel = null;
        }
        if (this.pendingAnchorListener != null) {
            this.list.removeOnLayoutChangeListener(this.pendingAnchorListener);
            this.pendingAnchorListener = null;
        }
    }

    private void scheduleAnchorRestore(final long anchorId, final int anchorTop) {
        cancelPendingAnchorRestore();
        final View.OnLayoutChangeListener listener = new View.OnLayoutChangeListener() {
            @Override // android.view.View.OnLayoutChangeListener
            public void onLayoutChange(View v, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (CommentsPanelView.this.pendingAnchorListener != this) {
                    return;
                }
                CommentsPanelView.this.cancelPendingAnchorRestore();
                if (CommentsPanelView.this.destroyed
                        || CommentsPanelView.this.list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
                    return;
                }
                RecyclerView.ViewHolder again = CommentsPanelView.this.list.findViewHolderForItemId(anchorId);
                if (again != null) {
                    int delta = again.itemView.getTop() - anchorTop;
                    if (delta != 0) {
                        CommentsPanelView.this.list.scrollBy(0, delta);
                    }
                }
            }
        };
        this.pendingAnchorListener = listener;
        this.list.addOnLayoutChangeListener(listener);
        Runnable cancel = new Runnable() {
            @Override // java.lang.Runnable
            public void run() {
                if (CommentsPanelView.this.pendingAnchorListener == listener) {
                    CommentsPanelView.this.cancelPendingAnchorRestore();
                }
            }
        };
        this.pendingAnchorCancel = cancel;
        this.main.postDelayed(cancel, 300L);
    }

    private void commitRowChange(long rpid) {
        cancelPendingAnchorRestore();
        RecyclerView.ViewHolder commentHolder = this.list.findViewHolderForItemId(rpid);
        if (commentHolder instanceof CommentHolder) {
            ((CommentHolder) commentHolder).row.setReplyLoading(false);
        }
        int targetTop = 0;
        if (commentHolder != null) {
            int top = commentHolder.itemView.getTop();
            int maxTop = Math.max(0, this.list.getHeight() - NativeTheme.dp(this.context, 96.0f));
            targetTop = top < 0 ? 0 : Math.min(top, maxTop);
        }
        long anchorId = rpid;
        LinearLayoutManager manager = (LinearLayoutManager) this.list.getLayoutManager();
        ReplyState state = this.replyStates.get(Long.valueOf(rpid));
        boolean expanding = state != null && state.expanded;
        if (expanding && manager != null) {
            // Expanding/previewing more replies inserts rows below the current
            // content. Keep the exact first visible row and its offset so the
            // list never jumps back up to the comment header.
            int firstPos = manager.findFirstVisibleItemPosition();
            RecyclerView.ViewHolder first = firstPos == RecyclerView.NO_POSITION
                ? null : this.list.findViewHolderForAdapterPosition(firstPos);
            if (first != null) {
                anchorId = first.getItemId();
                targetTop = first.itemView.getTop();
            }
        }
        if (manager == null) {
            this.adapter.rebuildRoot(rpid);
            this.adapter.notifyMoreChanged(rpid);
            updateReplyToggleRow(rpid);
            scheduleAnchorRestore(anchorId, targetTop);
            return;
        }
        this.adapter.rebuildRoot(rpid);
        this.adapter.notifyMoreChanged(rpid);
        updateReplyToggleRow(rpid);
        scheduleAnchorRestore(anchorId, targetTop);
    }

    private void updateReplyToggleRow(long rpid) {
        try {
            RecyclerView.ViewHolder holder = this.list.findViewHolderForItemId(rpid);
            if (holder instanceof CommentHolder) {
                ReplyState state = this.replyStates.get(Long.valueOf(rpid));
                ((CommentHolder) holder).row.updateReplyAction(state);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Toggle only the comment text; replies keep their own independent state. */
    private void toggleCommentText(CommentItem item) {
        if (item == null || !item.textCollapsed) return;
        Haptics.tap(this);
        RecyclerView.ViewHolder holder = this.list.findViewHolderForItemId(item.rpid);
        int targetTop = 0;
        if (holder != null) {
            int top = holder.itemView.getTop();
            int maxTop = Math.max(0, this.list.getHeight() - NativeTheme.dp(this.context, 96.0f));
            targetTop = top < 0 ? 0 : Math.min(top, maxTop);
        }
        item.textExpanded = !item.textExpanded;
        if (holder instanceof CommentHolder) {
            ((CommentHolder) holder).row.renderMessage(item);
        }
        scheduleAnchorRestore(item.rpid, targetTop);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public void destroy() {
        this.destroyed = true;
        cancelPendingAnchorRestore();
        this.commentsGeneration++;
        this.replyPrefetchQueue.clear();
        this.replyPrefetchActive = false;
        this.main.removeCallbacks(this.replyPrefetchPump);
        animate().cancel();
        this.pool.shutdownNow();
        this.replyPool.shutdownNow();
        this.main.removeCallbacksAndMessages(null);
    }

    private void trackSwipeVelocity(MotionEvent event) {
        long now = event.getEventTime();
        // Raw X: the host translates this view while dragging, so local getX() would feed back into itself.
        float x = event.getRawX();
        long dt = now - this.swipeLastAt;
        if (dt > 0) {
            float step = x - this.swipeLastX;
            float instant = step / (dt / 1000.0f);
            this.swipeVelocityX = (this.swipeVelocityX * 0.35f) + (0.65f * instant);
        }
        this.swipeLastX = x;
        this.swipeLastAt = now;
    }

    @Override // android.view.ViewGroup
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (this.dismissing) {
            return false;
        }
        switch (event.getActionMasked()) {
            case 0:
                animate().cancel();
                setTranslationX(0.0f);
                setScaleX(1.0f);
                setScaleY(1.0f);
                setAlpha(1.0f);
                this.swipeStartX = event.getRawX();
                this.swipeStartY = event.getY();
                this.swipeLastX = this.swipeStartX;
                this.swipeVelocityX = 0.0f;
                this.swipeLastAt = event.getEventTime();
                this.swiping = false;
                return false;
            case 1:
            default:
                return false;
            case 2:
                float dx = event.getRawX() - this.swipeStartX;
                float dy = event.getY() - this.swipeStartY;
                if (this.swiping || Math.abs(dx) <= NativeTheme.dp(this.context, 24.0f) || Math.abs(dx) <= Math.abs(dy) * 1.4f) {
                    return false;
                }
                this.swiping = true;
                return true;
        }
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent event) {
        if (!this.swiping) {
            return super.onTouchEvent(event);
        }
        switch (event.getActionMasked()) {
            case 1:
            case 3:
                trackSwipeVelocity(event);
                float upDx = event.getRawX() - this.swipeStartX;
                boolean cancelled = event.getActionMasked() == 3;
                this.swiping = false;
                if (this.dismissListener != null) {
                    int width = Math.max(1, getWidth());
                    boolean horizontal = Math.abs(upDx) > ((float) width) * 0.16f || Math.abs(this.swipeVelocityX) > 420.0f;
                    float direction = Math.abs(upDx) > 2.0f ? upDx : this.swipeVelocityX;
                    if (horizontal && !cancelled) {
                        springBackFromSwipe();
                        performHapticFeedback(1);
                        switchSort(direction < 0.0f ? 1 : 0);
                    } else if (getTranslationX() != 0.0f) {
                        springBackFromSwipe();
                    }
                } else if (this.swipeListener != null) {
                    // The host owns the adjacent-tab slide and settles it after the finger lifts.
                    this.swipeListener.onTabSwipeEnd(upDx, this.swipeVelocityX, cancelled);
                } else if (getTranslationX() != 0.0f) {
                    springBackFromSwipe();
                }
                return true;
            case 2:
                trackSwipeVelocity(event);
                if (this.swipeListener != null && this.dismissListener == null) {
                    this.swipeListener.onTabSwipeDrag(event.getRawX() - this.swipeStartX, this.swipeVelocityX);
                }
                return true;
            default:
                return true;
        }
    }

    static Drawable tinted(Context context, int resource, int color) {
        return tinted(context, resource, color, 9.5f);
    }

    static Drawable tinted(Context context, int resource, int color, float sizeDp) {
        int size = NativeTheme.dp(context, sizeDp);
        String key = resource + ":" + color + ":" + size;
        Bitmap cached;
        synchronized (TINT_CACHE) {
            cached = TINT_CACHE.get(key);
        }
        if (cached == null) {
            Drawable drawable2 = context.getDrawable(resource);
            if (drawable2 == null) {
                return null;
            }
            Drawable drawable3 = drawable2.mutate();
            drawable3.setTint(color);
            drawable3.setBounds(0, 0, size, size);
            cached = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            drawable3.draw(new Canvas(cached));
            synchronized (TINT_CACHE) {
                TINT_CACHE.put(key, cached);
            }
        }
        return new BitmapDrawable(context.getResources(), cached);
    }

    /* JADX INFO: Access modifiers changed from: private */
    final class CommentAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final List<CommentItem> comments;
        private final List<Row> rows;

        private CommentAdapter() {
            this.comments = new ArrayList();
            this.rows = new ArrayList();
        }

        void clear() {
            this.comments.clear();
            this.rows.clear();
            notifyDataSetChanged();
        }

        void setItems(List<CommentItem> values) {
            this.comments.clear();
            if (values != null) {
                this.comments.addAll(values);
            }
            rebuildAll();
            notifyDataSetChanged();
        }

        void append(List<CommentItem> values) {
            if (values == null || values.isEmpty()) {
                return;
            }
            int start = this.rows.size();
            for (CommentItem item : values) {
                this.comments.add(item);
                this.rows.add(Row.comment(item));
            }
            notifyItemRangeInserted(start, values.size());
        }

        private void rebuildAll() {
            this.rows.clear();
            for (CommentItem item : this.comments) {
                this.rows.add(Row.comment(item));
                appendReplyRows(this.rows, item);
            }
        }

        private void appendReplyRows(List<Row> target, CommentItem root) {
            ReplyState state = (ReplyState) CommentsPanelView.this.replyStates.get(Long.valueOf(root.rpid));
            if (state == null || !state.expanded) {
                return;
            }
            int shown = Math.min(state.visible, state.items.size());
            for (int i = 0; i < shown; i++) {
                target.add(Row.reply(state.items.get(i), root.rpid));
            }
            // "展开更多回复" belongs to the bottom of the reply list, never to
            // the bottom-right reply toggle in the comment action row.
            if (state.loadedOnce && (state.hasMore || state.loading)) {
                target.add(Row.more(root));
            }
        }

        private int indexOfCommentRow(long rpid) {
            for (int i = 0; i < this.rows.size(); i++) {
                Row row = this.rows.get(i);
                if (row.type == 0 && row.item.rpid == rpid) {
                    return i;
                }
            }
            return -1;
        }

        private int indexOfMoreRow(long rpid) {
            for (int i = 0; i < this.rows.size(); i++) {
                Row row = this.rows.get(i);
                if (row.type == 2 && row.root == rpid) {
                    return i;
                }
            }
            return -1;
        }

        void rebuildRoot(long rpid) {
            int commentIndex = indexOfCommentRow(rpid);
            if (commentIndex < 0) {
                return;
            }
            int start = commentIndex + 1;
            int end = start;
            while (end < this.rows.size() && this.rows.get(end).type != 0) {
                end++;
            }
            ArrayList<Row> current = new ArrayList<>(this.rows.subList(start, end));
            ArrayList<Row> desired = new ArrayList<>();
            appendReplyRows(desired, this.rows.get(commentIndex).item);
            HashMap<Long, Row> existing = new HashMap<>();
            for (Row row : current) {
                existing.put(Long.valueOf(rowKey(row)), row);
            }
            ArrayList<Row> merged = new ArrayList<>(desired.size());
            for (Row row2 : desired) {
                Row old = existing.remove(Long.valueOf(rowKey(row2)));
                merged.add(old == null ? row2 : old);
            }
            int prefix = 0;
            int maxPrefix = Math.min(current.size(), merged.size());
            while (prefix < maxPrefix && current.get(prefix) == merged.get(prefix)) {
                prefix++;
            }
            int suffix = 0;
            int maxSuffix = Math.min(current.size() - prefix, merged.size() - prefix);
            while (suffix < maxSuffix && current.get((current.size() - 1) - suffix) == merged.get((merged.size() - 1) - suffix)) {
                suffix++;
            }
            int removed = (current.size() - prefix) - suffix;
            int inserted = (merged.size() - prefix) - suffix;
            if (removed > 0) {
                this.rows.subList(start + prefix, start + prefix + removed).clear();
                notifyItemRangeRemoved(start + prefix, removed);
            }
            if (inserted > 0) {
                this.rows.addAll(start + prefix, merged.subList(prefix, prefix + inserted));
                notifyItemRangeInserted(start + prefix, inserted);
            }
        }

        private long rowKey(Row row) {
            return row.type == 2 ? -row.root : row.item.rpid;
        }

        void notifyMoreChanged(long rpid) {
            int index = indexOfMoreRow(rpid);
            if (index >= 0) {
                notifyItemChanged(index);
            }
        }

        private void toggleRoot(long rpid) {
            for (CommentItem item : this.comments) {
                if (item.rpid == rpid) {
                    CommentsPanelView.this.toggleReplies(item);
                    return;
                }
            }
        }

        @Override // androidx.recyclerview.widget.RecyclerView.Adapter
        public long getItemId(int position) {
            Row row = this.rows.get(position);
            if (row.type == 2) {
                return -row.root;
            }
            return row.item.rpid;
        }

        @Override // androidx.recyclerview.widget.RecyclerView.Adapter
        public int getItemViewType(int position) {
            return this.rows.get(position).type;
        }

        @Override // androidx.recyclerview.widget.RecyclerView.Adapter
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            if (viewType == 1) {
                ReplyRow row = new ReplyRow(CommentsPanelView.this.context);
                row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                return new ReplyHolder(row);
            }
            if (viewType == 2) {
                MoreRow row2 = new MoreRow(CommentsPanelView.this.context);
                row2.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                return new MoreHolder(row2);
            }
            CommentRow row3 = new CommentRow(CommentsPanelView.this.context);
            row3.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new CommentHolder(row3);
        }

        @Override // androidx.recyclerview.widget.RecyclerView.Adapter
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            final Row row = this.rows.get(position);
            ImageAction image = new ImageAction() {
        final CommentAdapter f$0 = CommentAdapter.this; // from class: com.biibiagent.app.CommentsPanelView$CommentAdapter$$ExternalSyntheticLambda0
                @Override // com.biibiagent.app.CommentsPanelView.ImageAction
                public final void open(List list, int i) {
                    this.f$0.lambda$onBindViewHolder$0(list, i);
                }
            };
            if (row.type == 1) {
                ((ReplyHolder) holder).row.setItem(row.item, image, new RunnableAction() {
        final CommentAdapter f$0 = CommentAdapter.this; // from class: com.biibiagent.app.CommentsPanelView$CommentAdapter$$ExternalSyntheticLambda1
                    @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                    public final void run() {
                        this.f$0.lambda$onBindViewHolder$1(row);
                    }
                }, new RunnableAction() {
                    @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                    public void run() {
                        CommentsPanelView.this.toggleLike(row.item);
                    }
                }, new RunnableAction() {
                    @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                    public void run() {
                        CommentsPanelView.this.showReplyDialog(row.item, row.root, true);
                    }
                });
            } else {
                if (row.type == 2) {
                    ((MoreHolder) holder).row.setItem(row.item, (ReplyState) CommentsPanelView.this.replyStates.get(Long.valueOf(row.root)), new RunnableAction() {
        final CommentAdapter f$0 = CommentAdapter.this; // from class: com.biibiagent.app.CommentsPanelView$CommentAdapter$$ExternalSyntheticLambda2
                        @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                        public final void run() {
                            this.f$0.lambda$onBindViewHolder$2(row);
                        }
                    });
                    return;
                }
                final CommentItem item = row.item;
                RunnableAction topGapToggle = null;
                if (position > 0) {
                    Row previous = this.rows.get(position - 1);
                    if (previous.type == 0) {
                        final CommentItem previousItem = previous.item;
                        topGapToggle = new RunnableAction() {
                            @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                            public void run() {
                                CommentsPanelView.this.activateComment(previousItem);
                            }
                        };
                    }
                }
                ((CommentHolder) holder).row.setItem(item, (ReplyState) CommentsPanelView.this.replyStates.get(Long.valueOf(item.rpid)), new RunnableAction() {
        final CommentAdapter f$0 = CommentAdapter.this; // from class: com.biibiagent.app.CommentsPanelView$CommentAdapter$$ExternalSyntheticLambda4
                    @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                    public final void run() {
                        this.f$0.lambda$onBindViewHolder$4(item);
                    }
                }, image, position != 0, topGapToggle, new RunnableAction() {
                    @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                    public void run() {
                        CommentsPanelView.this.toggleLike(item);
                    }
                }, new RunnableAction() {
                    @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                    public void run() {
                        CommentsPanelView.this.showReplyDialog(item, item.rpid, false);
                    }
                }, new RunnableAction() {
                    @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                    public void run() {
                        CommentsPanelView.this.collapseRepliesIfExpanded(item);
                    }
                }, new RunnableAction() {
                    @Override // com.biibiagent.app.CommentsPanelView.RunnableAction
                    public void run() {
                        CommentsPanelView.this.toggleCommentText(item);
                    }
                });
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onBindViewHolder$0(List urls, int start) {
            CommentImageViewer.show(CommentsPanelView.this.context, urls, start);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onBindViewHolder$1(Row row) {
            toggleRoot(row.root);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onBindViewHolder$2(Row row) {
            CommentsPanelView.this.loadMoreReplies(row.item);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onBindViewHolder$4(CommentItem item) {
            CommentsPanelView.this.toggleReplies(item);
        }

        @Override // androidx.recyclerview.widget.RecyclerView.Adapter
        public int getItemCount() {
            return this.rows.size();
        }
    }

    static final class CommentItem {
        long rpid = 0;
        String user = "";
        String avatar = "";
        String message = "";
        int like = 0;
        boolean liked = false;
        boolean textExpanded = false;
        boolean textCollapsed = false;
        int rcount = 0;
        long time = 0;
        String location = "";
        final List<String> images = new ArrayList();
        final List<Float> imageRatios = new ArrayList();
        final Map<String, String> emotes = new HashMap();

        CommentItem() {
        }

        static CommentItem from(JSONObject json) {
            CommentItem item = new CommentItem();
            item.rpid = json.optLong("rpid", 0L);
            item.user = json.optString("user", "用户");
            item.avatar = json.optString("avatar", "");
            item.message = json.optString("message", "");
            item.like = json.optInt("like", 0);
            item.liked = json.optInt("action", 0) == 1
                || (!json.has("action") && json.optBoolean("liked", false));
            item.rcount = json.optInt("rcount", 0);
            item.time = json.optLong("time", 0L);
            item.location = json.optString("location", "");
            JSONObject emoteJson = json.optJSONObject("emotes");
            if (emoteJson != null) {
                Iterator<String> itKeys = emoteJson.keys();
                while (itKeys.hasNext()) {
                    String key = itKeys.next();
                    String url = emoteJson.optString(key, "");
                    if (!key.isEmpty() && !url.isEmpty()) {
                        item.emotes.put(key, VideoItem.https(url));
                    }
                }
            }
            JSONArray array = json.optJSONArray("images");
            JSONArray ratios = json.optJSONArray("imageRatios");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    String url2 = array.optString(i, "");
                    if (!url2.isEmpty()) {
                        item.images.add(VideoItem.https(url2));
                        float ratio = ratios == null ? 0.0f : (float) ratios.optDouble(i, 0.0d);
                        item.imageRatios.add(Float.valueOf(saneRatio(ratio)));
                    }
                }
            }
            return item;
        }

        private static float saneRatio(float value) {
            if (!Float.isFinite(value) || value <= 0.05f) {
                return 1.3333334f;
            }
            return Math.max(0.2f, Math.min(5.0f, value));
        }
    }

    /** Offline snapshots store downloaded avatars as file:// URIs; Glide needs a File model for those. */
    private static Object avatarModel(String avatar) {
        if (avatar == null || avatar.isEmpty()) return "";
        if (avatar.startsWith("file://")) {
            String path = Uri.parse(avatar).getPath();
            return path == null ? "" : new File(path);
        }
        if (avatar.startsWith("/")) return new File(avatar);
        return ImageGlideModule.imageHost(avatar);
    }

    private static final class ReplyState {
        boolean exhausted;
        boolean expanded;
        boolean hasMore;
        final List<CommentItem> items;
        boolean loadedOnce;
        boolean loading;
        boolean userLoading;
        int nextPage;
        boolean pendingExpand;
        boolean collapseRequested;
        boolean serverMore;
        int total;
        int visible;
        int token;

        private ReplyState() {
            this.items = new ArrayList();
            this.visible = 0;
            this.nextPage = 1;
            this.total = 0;
            this.hasMore = true;
            this.loading = false;
            this.userLoading = false;
            this.expanded = false;
            this.loadedOnce = false;
            this.pendingExpand = false;
            this.exhausted = false;
            this.serverMore = false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class DismissRoot extends FrameLayout {
        private float downX;
        private float downY;
        private boolean dragging;
        private final float fadeDistance;
        private final float fling;
        private Host host;
        private final int slop;
        private final float threshold;
        private VelocityTracker tracker;

        interface Host {
            boolean canDismiss();

            void dismiss();
        }

        DismissRoot(Context context) {
            super(context);
            this.downX = 0.0f;
            this.downY = 0.0f;
            this.dragging = false;
            this.slop = ViewConfiguration.get(context).getScaledTouchSlop();
            this.threshold = NativeTheme.dp(context, 90.0f);
            this.fling = NativeTheme.dp(context, 650.0f);
            this.fadeDistance = Math.max(1, NativeTheme.dp(context, 520.0f));
        }

        void setHost(Host value) {
            this.host = value;
        }

        private void beginDrag(MotionEvent event) {
            this.dragging = true;
            animate().cancel();
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
            Haptics.tap(this);
        }

        private void cancelChildTouch(MotionEvent source) {
            try {
                MotionEvent cancel = MotionEvent.obtain(source);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            } catch (Throwable ignored) {
            }
        }

        private void trackMovement(MotionEvent event) {
            if (this.tracker == null) return;
            // The root itself is translated/scaled while dragging, so local event
            // coordinates feed back into the drag offset. Track raw screen coordinates.
            MotionEvent copy = MotionEvent.obtain(event);
            copy.offsetLocation(event.getRawX() - event.getX(), event.getRawY() - event.getY());
            this.tracker.addMovement(copy);
            copy.recycle();
        }

        private void updateDrag(MotionEvent event) {
            // Read raw Y: getY() is inverse-transformed by this view's own drag
            // translation/scale, which makes the offset oscillate (visible jitter).
            float dy = Math.max(0.0f, event.getRawY() - this.downY);
            float progress = Math.min(1.0f, dy / Math.max(1.0f, getHeight()));
            setTranslationY(dy);
            float scale = 1.0f - 0.22f * progress;
            setScaleX(scale);
            setScaleY(scale);
            setAlpha(Math.max(0.28f, 1.0f - (dy / this.fadeDistance)));
        }

        private void finishDrag(MotionEvent event) {
            float velocity = 0.0f;
            if (this.tracker != null) {
                trackMovement(event);
                this.tracker.computeCurrentVelocity(1000);
                velocity = this.tracker.getYVelocity();
            }
            float dy = Math.max(0.0f, event.getRawY() - this.downY);
            this.dragging = false;
            recycleTracker();
            if (dy > this.threshold || velocity > this.fling) {
                performHapticFeedback(1);
                final float targetY = Math.max(getHeight() * 0.86f, dy + getHeight() * 0.24f);
                float remaining = Math.max(0.05f, (targetY - dy) / Math.max(1.0f, targetY));
                animate().cancel();
                animate().translationY(targetY).scaleX(0.86f).scaleY(0.86f).alpha(0.0f)
                    .setDuration(DrawerMotion.durationFor(false, remaining))
                    .setInterpolator(DrawerMotion.easeOut())
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            setLayerType(View.LAYER_TYPE_NONE, null);
                            if (DismissRoot.this.host != null) DismissRoot.this.host.dismiss();
                        }
                    }).start();
            } else {
                settleBack();
            }
        }

        private void settleBack() {
            if (this.dragging || getTranslationY() != 0.0f || getScaleX() != 1.0f || getAlpha() != 1.0f) {
                this.dragging = false;
                recycleTracker();
                float dy = Math.max(0.0f, getTranslationY());
                float height = Math.max(1.0f, getHeight());
                animate().cancel();
                animate().translationY(0.0f).scaleX(1.0f).scaleY(1.0f).alpha(1.0f)
                    .setDuration(DrawerMotion.settleDuration(Math.min(1.0f, dy / height)))
                    .setInterpolator(DrawerMotion.easeOut())
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            setLayerType(View.LAYER_TYPE_NONE, null);
                        }
                    }).start();
            } else {
                setLayerType(View.LAYER_TYPE_NONE, null);
            }
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (event.getPointerCount() > 1) {
                if (this.dragging) settleBack();
                return super.dispatchTouchEvent(event);
            }
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    animate().cancel();
                    setLayerType(View.LAYER_TYPE_NONE, null);
                    setTranslationY(0.0f);
                    setScaleX(1.0f);
                    setScaleY(1.0f);
                    setAlpha(1.0f);
                    this.downX = event.getRawX();
                    this.downY = event.getRawY();
                    this.dragging = false;
                    recycleTracker();
                    this.tracker = VelocityTracker.obtain();
                    trackMovement(event);
                    return super.dispatchTouchEvent(event);
                case MotionEvent.ACTION_MOVE:
                    trackMovement(event);
                    float dx = event.getRawX() - this.downX;
                    float dy = event.getRawY() - this.downY;
                    if (!this.dragging && dy > this.slop && dy > Math.abs(dx) * 1.15f
                        && (this.host == null || this.host.canDismiss())) {
                        beginDrag(event);
                        cancelChildTouch(event);
                        updateDrag(event);
                        return true;
                    }
                    if (this.dragging) {
                        updateDrag(event);
                        return true;
                    }
                    return super.dispatchTouchEvent(event);
                case MotionEvent.ACTION_UP:
                    if (this.dragging) {
                        finishDrag(event);
                        return true;
                    }
                    recycleTracker();
                    return super.dispatchTouchEvent(event);
                case MotionEvent.ACTION_CANCEL:
                    if (this.dragging) {
                        settleBack();
                        return true;
                    }
                    recycleTracker();
                    return super.dispatchTouchEvent(event);
                default:
                    return super.dispatchTouchEvent(event);
            }
        }

        private void recycleTracker() {
            if (this.tracker != null) {
                this.tracker.recycle();
                this.tracker = null;
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            animate().cancel();
            recycleTracker();
            setLayerType(View.LAYER_TYPE_NONE, null);
            super.onDetachedFromWindow();
        }
    }

    static final class ZoomImageView extends ImageView {
        private float baseScale;
        private Drawable imageDrawable;
        private final Matrix matrix;
        private float scale;
        private final ScaleGestureDetector scaleDetector;
        private final GestureDetector tapDetector;
        private float tx;
        private float ty;

        ZoomImageView(Context context) {
            super(context);
            this.matrix = new Matrix();
            this.scale = 1.0f;
            this.baseScale = 1.0f;
            this.tx = 0.0f;
            this.ty = 0.0f;
            setScaleType(ImageView.ScaleType.MATRIX);
            setBackgroundColor(ViewCompat.MEASURED_STATE_MASK);
            this.scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
        final ZoomImageView f$0 = ZoomImageView.this; // from class: com.biibiagent.app.CommentsPanelView.ZoomImageView.1
                @Override // android.view.ScaleGestureDetector.SimpleOnScaleGestureListener, android.view.ScaleGestureDetector.OnScaleGestureListener
                public boolean onScaleBegin(ScaleGestureDetector detector) {
                    if (ZoomImageView.this.getParent() != null) {
                        ZoomImageView.this.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                }

                @Override // android.view.ScaleGestureDetector.SimpleOnScaleGestureListener, android.view.ScaleGestureDetector.OnScaleGestureListener
                public boolean onScale(ScaleGestureDetector detector) {
                    float next = Math.max(1.0f, Math.min(4.0f, ZoomImageView.this.scale * detector.getScaleFactor()));
                    float factor = next / ZoomImageView.this.scale;
                    ZoomImageView.this.scale = next;
                    ZoomImageView.this.matrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
                    ZoomImageView.this.tx = 0.0f;
                    ZoomImageView.this.ty = 0.0f;
                    ZoomImageView.this.clamp();
                    ZoomImageView.this.setImageMatrix(ZoomImageView.this.matrix);
                    return true;
                }
            });
            this.tapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
        final ZoomImageView f$0 = ZoomImageView.this; // from class: com.biibiagent.app.CommentsPanelView.ZoomImageView.2
                @Override // android.view.GestureDetector.SimpleOnGestureListener, android.view.GestureDetector.OnDoubleTapListener
                public boolean onDoubleTap(MotionEvent e) {
                    Haptics.tap(ZoomImageView.this);
                    if (ZoomImageView.this.scale > 1.01f) {
                        ZoomImageView.this.resetMatrix();
                        return true;
                    }
                    ZoomImageView.this.scale = 2.5f;
                    ZoomImageView.this.matrix.postScale(2.5f, 2.5f, e.getX(), e.getY());
                    ZoomImageView.this.clamp();
                    ZoomImageView.this.setImageMatrix(ZoomImageView.this.matrix);
                    return true;
                }

                @Override // android.view.GestureDetector.SimpleOnGestureListener, android.view.GestureDetector.OnGestureListener
                public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
                    if (ZoomImageView.this.scale <= 1.01f) {
                        return false;
                    }
                    ZoomImageView.this.matrix.postTranslate(-distanceX, -distanceY);
                    ZoomImageView.this.clamp();
                    ZoomImageView.this.setImageMatrix(ZoomImageView.this.matrix);
                    return true;
                }
            });
        }

        void setDrawable(Drawable value) {
            this.imageDrawable = value;
            setImageDrawable(value);
            if (value instanceof android.graphics.drawable.Animatable) {
                try {
                    ((android.graphics.drawable.Animatable) value).start();
                } catch (Throwable th) {
                }
            }
            resetMatrix();
            post(new Runnable() {
                @Override // java.lang.Runnable
                public final void run() {
                    ZoomImageView.this.resetMatrix();
                }
            });
        }

        void setBitmap(Bitmap value) {
            setDrawable(new BitmapDrawable(getResources(), value));
        }

        void release() {
            if (this.imageDrawable instanceof android.graphics.drawable.Animatable) {
                try {
                    ((android.graphics.drawable.Animatable) this.imageDrawable).stop();
                } catch (Throwable th) {
                }
            }
            this.imageDrawable = null;
            setImageDrawable(null);
        }

        boolean isZoomed() {
            return this.scale > 1.01f;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void resetMatrix() {
            Drawable drawable = this.imageDrawable;
            if (drawable == null) {
                drawable = getDrawable();
            }
            int bitmapWidth = drawable == null ? 0 : drawable.getIntrinsicWidth();
            int bitmapHeight = drawable == null ? 0 : drawable.getIntrinsicHeight();
            if (bitmapWidth <= 0 || bitmapHeight <= 0 || getWidth() <= 0 || getHeight() <= 0) {
                return;
            }
            this.scale = 1.0f;
            this.tx = 0.0f;
            this.ty = 0.0f;
            // Float division: integer division truncated scales below 1 to 0,
            // collapsing any image larger than the screen into a black view.
            float sx = getWidth() / (float) bitmapWidth;
            float sy = getHeight() / (float) bitmapHeight;
            this.baseScale = Math.min(sx, sy);
            if (!(this.baseScale > 0.0f) || !Float.isFinite(this.baseScale)) {
                return;
            }
            float dx = (getWidth() - (bitmapWidth * this.baseScale)) / 2.0f;
            float dy = (getHeight() - (bitmapHeight * this.baseScale)) / 2.0f;
            this.matrix.reset();
            this.matrix.postScale(this.baseScale, this.baseScale);
            this.matrix.postTranslate(dx, dy);
            setImageMatrix(this.matrix);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void clamp() {
            Drawable drawable = this.imageDrawable;
            if (drawable == null) {
                drawable = getDrawable();
            }
            int bitmapWidth = drawable == null ? 0 : drawable.getIntrinsicWidth();
            int bitmapHeight = drawable == null ? 0 : drawable.getIntrinsicHeight();
            if (bitmapWidth <= 0 || bitmapHeight <= 0) {
                return;
            }
            float[] values = new float[9];
            this.matrix.getValues(values);
            RectF rect = new RectF(0.0f, 0.0f, bitmapWidth, bitmapHeight);
            this.matrix.mapRect(rect);
            float dx = 0.0f;
            float dy = 0.0f;
            if (rect.width() <= getWidth()) {
                dx = ((getWidth() - rect.width()) / 2.0f) - rect.left;
            } else if (rect.left > 0.0f) {
                dx = -rect.left;
            } else if (rect.right < getWidth()) {
                dx = getWidth() - rect.right;
            }
            if (rect.height() <= getHeight()) {
                dy = ((getHeight() - rect.height()) / 2.0f) - rect.top;
            } else if (rect.top > 0.0f) {
                dy = -rect.top;
            } else if (rect.bottom < getHeight()) {
                dy = getHeight() - rect.bottom;
            }
            this.matrix.postTranslate(dx, dy);
        }

        @Override // android.view.View
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            resetMatrix();
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                if (this.scale > 1.01f && getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
            } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
            } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && this.scale <= 1.01f && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(false);
            }
            this.scaleDetector.onTouchEvent(event);
            this.tapDetector.onTouchEvent(event);
            return true;
        }
    }

    static final class CommentImageViewer {
        CommentImageViewer() {
        }

        static void show(Context context, final List<String> urls, int start) {
            if (urls != null && !urls.isEmpty()) {
                // Snapshot the caller's list: comment rows recycle their ImageStrip
                // backing lists while browsing, which used to swap the open viewer
                // onto another comment's images.
                final List<String> items = new ArrayList<>(urls);
                final SideLyingDialog sideLyingDialog = new SideLyingDialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
                sideLyingDialog.requestWindowFeature(1);
                sideLyingDialog.setCancelable(true);
                if (sideLyingDialog.getWindow() != null) {
                    sideLyingDialog.getWindow().setBackgroundDrawable(new ColorDrawable(0));
                    sideLyingDialog.getWindow().setDimAmount(0.0f);
                    sideLyingDialog.getWindow().addFlags(1024);
                }
                DismissRoot root = new DismissRoot(context);
                root.setBackgroundColor(ViewCompat.MEASURED_STATE_MASK);
                final ViewPager2 pager = new ViewPager2(context);
                pager.setBackgroundColor(ViewCompat.MEASURED_STATE_MASK);
                root.addView(pager, new FrameLayout.LayoutParams(-1, -1));
                final TextView counter = new TextView(context);
                counter.setTextColor(NativeTheme.foreground(context));
                counter.setTextSize(2, 13.0f);
                counter.setTypeface(NativeTheme.numberTypeface());
                counter.setPadding(NativeTheme.dp(context, 12.0f), NativeTheme.dp(context, 5.0f), NativeTheme.dp(context, 12.0f), NativeTheme.dp(context, 5.0f));
                counter.setBackground(viewerButtonBackground(context, 14.0f));
                final Handler main = new Handler(Looper.getMainLooper());
                final ExecutorService downloadPool = Executors.newSingleThreadExecutor();
                FrameLayout.LayoutParams counterParams = new FrameLayout.LayoutParams(-2, -2);
                counterParams.gravity = 81;
                counterParams.bottomMargin = NativeTheme.dp(context, 96.0f);
                root.addView(counter, counterParams);
                final TextView download = new TextView(context);
                download.setText("下载图片");
                download.setTextColor(NativeTheme.foreground(context));
                download.setTextSize(2, 16.0f);
                download.setTypeface(NativeTheme.titleTypeface());
                download.setGravity(17);
                download.setPadding(NativeTheme.dp(context, 26.0f), NativeTheme.dp(context, 12.0f), NativeTheme.dp(context, 26.0f), NativeTheme.dp(context, 12.0f));
                download.setBackground(viewerButtonBackground(context, 22.0f));
                FrameLayout.LayoutParams downloadParams = new FrameLayout.LayoutParams(-2, -2);
                downloadParams.gravity = 81;
                downloadParams.bottomMargin = NativeTheme.dp(context, 28.0f);
                download.setOnClickListener(new View.OnClickListener() {
                    @Override // android.view.View.OnClickListener
                    public final void onClick(final View view) {
                        if (view.getTag() != null) {
                            return;
                        }
                        final int index = pager.getCurrentItem();
                        if (index < 0 || index >= items.size()) {
                            return;
                        }
                        Haptics.tap(view);
                        view.setTag(Boolean.TRUE);
                        download.setEnabled(false);
                        download.setAlpha(0.65f);
                        download.setText("下载中…");
                        final String target = originalImageUrl((String) items.get(index));
                        downloadPool.execute(new Runnable() {
                            @Override // java.lang.Runnable
                            public void run() {
                                final boolean saved = saveImage(context, target);
                                main.post(new Runnable() {
                                    @Override // java.lang.Runnable
                                    public void run() {
                                        if (!sideLyingDialog.isShowing()) {
                                            return;
                                        }
                                        download.setTag(null);
                                        download.setEnabled(true);
                                        download.setAlpha(1.0f);
                                        download.setText(saved ? "已保存" : "下载图片");
                                        Toast.makeText(context.getApplicationContext(), saved ? "图片已保存" : "图片保存失败", Toast.LENGTH_SHORT).show();
                                    }
                                });
                            }
                        });
                    }
                });
                root.addView(download, downloadParams);
                TextView close = new TextView(context);
                close.setText("关闭");
                close.setTextColor(NativeTheme.foreground(context));
                close.setTextSize(2, 16.0f);
                close.setTypeface(NativeTheme.titleTypeface());
                close.setGravity(17);
                close.setPadding(NativeTheme.dp(context, 22.0f), NativeTheme.dp(context, 12.0f), NativeTheme.dp(context, 22.0f), NativeTheme.dp(context, 12.0f));
                close.setBackground(viewerButtonBackground(context, 22.0f));
                FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(-2, -2);
                closeParams.gravity = 8388661;
                closeParams.topMargin = NativeTheme.dp(context, 28.0f);
                closeParams.rightMargin = NativeTheme.dp(context, 16.0f);
                close.setOnClickListener(new View.OnClickListener() {
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        sideLyingDialog.dismiss();
                    }
                });
                root.addView(close, closeParams);
                final ArrayList<ZoomImageView> pages = new ArrayList<>();
                final int targetW = Math.max(1, context.getResources().getDisplayMetrics().widthPixels);
                final int targetH = Math.max(1, context.getResources().getDisplayMetrics().heightPixels);
                int initial = Math.max(0, Math.min(start, items.size() - 1));
                pager.setOffscreenPageLimit(1);
                pager.setAdapter(new RecyclerView.Adapter<ImagePageHolder>() {
                    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
                    public ImagePageHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                        FrameLayout holder = new FrameLayout(parent.getContext());
                        holder.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
                        ZoomImageView image = new ZoomImageView(parent.getContext());
                        holder.addView(image, new FrameLayout.LayoutParams(-1, -1));
                        ProgressBar spinner = new ProgressBar(parent.getContext(), null, android.R.attr.progressBarStyleSmall);
                        spinner.setIndeterminateTintList(ColorStateList.valueOf(-1));
                        spinner.setVisibility(8);
                        holder.addView(spinner, new FrameLayout.LayoutParams(NativeTheme.dp(parent.getContext(), 28.0f), NativeTheme.dp(parent.getContext(), 28.0f), 17));
                        TextView error = new TextView(parent.getContext());
                        error.setText("图片加载失败");
                        error.setTextColor(-3355444);
                        error.setTextSize(2, 14.0f);
                        error.setGravity(17);
                        error.setVisibility(8);
                        holder.addView(error, new FrameLayout.LayoutParams(-2, -2, 17));
                        pages.add(image);
                        return new ImagePageHolder(holder, image, spinner, error);
                    }

                    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
                    public void onBindViewHolder(final ImagePageHolder holder, int position) {
                        final ZoomImageView image = holder.image;
                        final ProgressBar spinner = holder.spinner;
                        final TextView error = holder.error;
                        if (holder.target != null) {
                            Glide.with(holder.itemView).clear(holder.target);
                            holder.target = null;
                        }
                        image.setDrawable(null);
                        error.setVisibility(8);
                        spinner.setVisibility(0);
                        CustomTarget<Drawable> target = new CustomTarget<Drawable>(targetW, targetH) {
                            @Override // com.bumptech.glide.request.target.Target
                            public void onResourceReady(Drawable resource, Transition<? super Drawable> transition) {
                                error.setVisibility(8);
                                image.setDrawable(resource);
                                spinner.setVisibility(8);
                            }

                            @Override // com.bumptech.glide.request.target.Target
                            public void onLoadCleared(Drawable placeholder) {
                                image.setDrawable(null);
                                spinner.setVisibility(0);
                            }

                            @Override // com.bumptech.glide.request.target.Target
                            public void onLoadFailed(Drawable errorDrawable) {
                                spinner.setVisibility(8);
                                error.setVisibility(0);
                            }
                        };
                        holder.target = target;
                        Glide.with(image)
                                .load(ImageGlideModule.imageHost((String) items.get(position)))
                                .override(targetW, targetH)
                                .format(com.bumptech.glide.load.DecodeFormat.PREFER_ARGB_8888)
                                .disallowHardwareConfig()
                                .dontAnimate()
                                .into(target);
                    }

                    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
                    public void onViewRecycled(ImagePageHolder holder) {
                        if (holder.target != null) {
                            Glide.with(holder.itemView).clear(holder.target);
                            holder.target = null;
                        }
                        holder.image.setDrawable(null);
                    }

                    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
                    public int getItemCount() {
                        return items.size();
                    }
                });
                pager.setCurrentItem(initial, false);
                counter.setText((initial + 1) + " / " + items.size());
                pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
                    @Override // androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback
                    public void onPageSelected(int position) {
                        counter.setText((position + 1) + " / " + items.size());
                        if (download.getTag() == null) {
                            download.setText("下载图片");
                        }
                    }
                });
                root.setHost(new DismissRoot.Host() {
                    @Override // com.biibiagent.app.CommentsPanelView.DismissRoot.Host
                    public boolean canDismiss() {
                        int index = pager.getCurrentItem();
                        return index < 0 || index >= pages.size() || !((ZoomImageView) pages.get(index)).isZoomed();
                    }

                    @Override // com.biibiagent.app.CommentsPanelView.DismissRoot.Host
                    public void dismiss() {
                        sideLyingDialog.dismiss();
                    }
                });
                sideLyingDialog.setContentView(root);
                sideLyingDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                    @Override // android.content.DialogInterface.OnDismissListener
                    public final void onDismiss(DialogInterface dialogInterface) {
                        CommentsPanelView.CommentImageViewer.lambda$show$1(pages, dialogInterface);
                        downloadPool.shutdownNow();
                        main.removeCallbacksAndMessages(null);
                    }
                });
                sideLyingDialog.show();
            }
        }

        static GradientDrawable viewerButtonBackground(Context context, float radiusDp) {
            GradientDrawable drawable = NativeTheme.rounded(NativeTheme.card(context), NativeTheme.dp(context, radiusDp));
            drawable.setStroke(Math.max(1, NativeTheme.dp(context, 0.5f)), NativeTheme.hairline(context));
            return drawable;
        }

        static String originalImageUrl(String url) {
            if (url == null || url.isEmpty()) {
                return url;
            }
            int query = url.indexOf('?');
            String base = query >= 0 ? url.substring(0, query) : url;
            String tail = query >= 0 ? url.substring(query) : "";
            int at = base.lastIndexOf('@');
            if (at > 0) {
                String suffix = base.substring(at + 1);
                if (suffix.matches("[0-9]+w_[0-9]+h\\.webp")) {
                    return base.substring(0, at) + tail;
                }
            }
            return url;
        }

        static boolean saveImage(Context context, String url) {
            if (context == null || url == null || url.isEmpty()) {
                return false;
            }
            Context app = context.getApplicationContext();
            Response response = null;
            try {
                OkHttpClient client = MediaProxy.get(app).client();
                Request request = new Request.Builder()
                        .url(url)
                        .get()
                        .header("User-Agent", MediaProxy.MEDIA_UA)
                        .header("Referer", "https://www.bilibili.com/")
                        .header("Accept-Encoding", "identity")
                        .build();
                Call call = client.newCall(request);
                call.timeout().timeout(30000L, TimeUnit.MILLISECONDS);
                response = call.execute();
                if (!response.isSuccessful()) {
                    return false;
                }
                ResponseBody body = response.body();
                if (body == null) {
                    return false;
                }
                String mime = imageMime(response.header("Content-Type"), url);
                String fileName = "BiiBiiAgent_" + System.currentTimeMillis() + "." + imageExtension(mime);
                ContentResolver resolver = app.getContentResolver();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/BiiBiiAgent");
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) {
                        return false;
                    }
                    OutputStream out = null;
                    try {
                        out = resolver.openOutputStream(uri);
                        if (out == null) {
                            throw new IOException("open output failed");
                        }
                        copyImage(body.byteStream(), out);
                        out.flush();
                    } catch (Throwable error) {
                        try {
                            resolver.delete(uri, null, null);
                        } catch (Throwable ignored) {
                        }
                        return false;
                    } finally {
                        if (out != null) {
                            try {
                                out.close();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                    ContentValues done = new ContentValues();
                    done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    try {
                        resolver.update(uri, done, null, null);
                    } catch (Throwable ignored) {
                    }
                    return true;
                }
                File dir = app.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                if (dir == null) {
                    return false;
                }
                if (!dir.exists() && !dir.mkdirs()) {
                    return false;
                }
                File file = new File(dir, fileName);
                FileOutputStream out = null;
                try {
                    out = new FileOutputStream(file);
                    copyImage(body.byteStream(), out);
                    out.flush();
                } finally {
                    if (out != null) {
                        try {
                            out.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
                MediaScannerConnection.scanFile(app, new String[]{file.getAbsolutePath()}, new String[]{mime}, null);
                return true;
            } catch (Throwable error) {
                Log.w(TAG, "image download failed", error);
                return false;
            } finally {
                if (response != null) {
                    try {
                        response.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        static String imageMime(String contentType, String url) {
            String mime = contentType == null ? "" : contentType.trim().toLowerCase(Locale.ROOT);
            int semi = mime.indexOf(';');
            if (semi >= 0) {
                mime = mime.substring(0, semi).trim();
            }
            if (mime.startsWith("image/")) {
                return mime;
            }
            String path = url == null ? "" : url;
            int query = path.indexOf('?');
            if (query >= 0) {
                path = path.substring(0, query);
            }
            String lower = path.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".png")) {
                return "image/png";
            }
            if (lower.endsWith(".gif")) {
                return "image/gif";
            }
            if (lower.endsWith(".webp")) {
                return "image/webp";
            }
            if (lower.endsWith(".bmp")) {
                return "image/bmp";
            }
            return "image/jpeg";
        }

        static String imageExtension(String mime) {
            if ("image/png".equals(mime)) {
                return "png";
            }
            if ("image/gif".equals(mime)) {
                return "gif";
            }
            if ("image/webp".equals(mime)) {
                return "webp";
            }
            if ("image/bmp".equals(mime)) {
                return "bmp";
            }
            if ("image/jpeg".equals(mime) || "image/jpg".equals(mime)) {
                return "jpg";
            }
            if (mime != null && mime.startsWith("image/")) {
                String ext = mime.substring(6).replaceAll("[^a-z0-9]", "");
                if (!ext.isEmpty()) {
                    return ext;
                }
            }
            return "jpg";
        }

        static void copyImage(InputStream in, OutputStream out) throws IOException {
            byte[] buffer = new byte[65536];
            while (true) {
                int read = in.read(buffer);
                if (read < 0) {
                    break;
                }
                if (read > 0) {
                    out.write(buffer, 0, read);
                }
            }
        }

        static /* synthetic */ void lambda$show$1(ArrayList pages, DialogInterface d) {
            Iterator it = pages.iterator();
            while (it.hasNext()) {
                ZoomImageView page = (ZoomImageView) it.next();
                page.release();
            }
        }

        static final class ImagePageHolder extends RecyclerView.ViewHolder {
            final ZoomImageView image;
            final ProgressBar spinner;
            final TextView error;
            CustomTarget<Drawable> target;

            ImagePageHolder(FrameLayout itemView, ZoomImageView image, ProgressBar spinner, TextView error) {
                super(itemView);
                this.image = image;
                this.spinner = spinner;
                this.error = error;
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class ImageStrip extends ViewGroup {
        private ImageAction action;
        private int[] childW;
        private int[] childX;
        private int[] childY;
        private int gap;
        private int plannedHeight;
        private final List<Float> ratios;
        private int tileHeight;
        private final List<ImageView> tiles;
        private final List<String> urls;
        private final List<String> originals;

        ImageStrip(Context context) {
            super(context);
            this.tiles = new ArrayList();
            this.urls = new ArrayList();
            this.originals = new ArrayList();
            this.ratios = new ArrayList();
            this.childX = new int[0];
            this.childY = new int[0];
            this.childW = new int[0];
            this.plannedHeight = 0;
            this.gap = NativeTheme.dp(context, 6.0f);
            setVisibility(8);
        }

        void setImages(List<String> values, List<Float> sourceRatios, boolean compact, ImageAction imageAction) {
            List<String> nextUrls = new ArrayList<>();
            List<String> nextOriginals = new ArrayList<>();
            List<Float> nextRatios = new ArrayList<>();
            if (values != null) {
                int i = 0;
                while (i < values.size()) {
                    String url = values.get(i);
                    if (url != null && !url.isEmpty()) {
                        float ratio = (sourceRatios == null || i >= sourceRatios.size()) ? 0.0f : sourceRatios.get(i).floatValue();
                        if (!Float.isFinite(ratio) || ratio <= 0.05f) {
                            ratio = 1.3333334f;
                        }
                        float ratio2 = Math.max(0.2f, Math.min(5.0f, ratio));
                        nextUrls.add(ImageGlideModule.commentImageUrl(url, 540));
                        nextOriginals.add(url);
                        nextRatios.add(Float.valueOf(ratio2));
                    }
                    i++;
                }
            }
            this.action = imageAction;
            if (nextUrls.equals(this.urls) && this.tiles.size() == nextUrls.size()) {
                return;
            }
            this.urls.clear();
            this.originals.clear();
            this.ratios.clear();
            this.urls.addAll(nextUrls);
            this.originals.addAll(nextOriginals);
            this.ratios.addAll(nextRatios);
            if (this.urls.isEmpty()) {
                for (int i2 = 0; i2 < this.tiles.size(); i2++) {
                    removeView(this.tiles.get(i2));
                }
                setVisibility(8);
                this.plannedHeight = 0;
                requestLayout();
                return;
            }
            setVisibility(0);
            int tileSize = NativeTheme.dp(getContext(), 112.0f);
            this.tileHeight = tileSize;
            for (int i2 = 0; i2 < this.urls.size(); i2++) {
                ImageView image;
                if (i2 < this.tiles.size()) {
                    image = this.tiles.get(i2);
                } else {
                    image = new ImageView(getContext());
                    image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    image.setBackground(NativeTheme.rounded(NativeTheme.mediaPlaceholder(getContext()), NativeTheme.dp(getContext(), 9.0f)));
                    image.setClipToOutline(true);
                    final int index = i2;
                    image.setOnClickListener(new View.OnClickListener() {
        final ImageStrip f$0 = ImageStrip.this; // from class: com.biibiagent.app.CommentsPanelView$ImageStrip$$ExternalSyntheticLambda0
                        @Override // android.view.View.OnClickListener
                        public final void onClick(View view) {
                            this.f$0.lambda$setImages$0(index, view);
                        }
                    });
                    this.tiles.add(image);
                }
                if (image.getParent() == null) {
                    addView(image);
                }
                String url = this.urls.get(i2);
                if (!url.equals(image.getTag())) {
                    image.setTag(url);
                    String fallback = i2 < this.originals.size() ? this.originals.get(i2) : "";
                    loadTile(image, url, fallback, tileSize, true);
                }
            }
            while (this.tiles.size() > this.urls.size()) {
                ImageView extra = this.tiles.remove(this.tiles.size() - 1);
                removeView(extra);
                extra.setTag(null);
            }
            requestLayout();
            invalidate();
        }

        /**
         * Decode comment thumbnails into a plain software ARGB_8888 bitmap and
         * let ImageView FIT_CENTER do the scaling. Glide's FitCenter
         * transformation with PREFER_RGB_565 can produce an all-black bitmap on
         * some devices, which made the whole tile look empty. If the resized CDN
         * URL still fails, retry the untouched source URL once.
         */
        private void loadTile(final ImageView tile,
                              final String url,
                              final String fallback,
                              final int tileSize,
                              final boolean allowFallback) {
            Glide.with(this)
                    .load(url)
                    .override(tileSize, tileSize)
                    .format(com.bumptech.glide.load.DecodeFormat.PREFER_ARGB_8888)
                    .disallowHardwareConfig()
                    .dontTransform()
                    .dontAnimate()
                    .listener(new com.bumptech.glide.request.RequestListener<Drawable>() {
                        @Override
                        public boolean onLoadFailed(com.bumptech.glide.load.engine.GlideException e,
                                                    Object model,
                                                    com.bumptech.glide.request.target.Target<Drawable> target,
                                                    boolean isFirstResource) {
                            Log.w(TAG, "comment image failed url=" + model, e);
                            if (allowFallback && fallback != null && !fallback.isEmpty()
                                    && !fallback.equals(url)) {
                                tile.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (url.equals(tile.getTag())) {
                                            loadTile(tile, ImageGlideModule.imageHost(fallback), "", tileSize, false);
                                        }
                                    }
                                });
                            }
                            return false;
                        }

                        @Override
                        public boolean onResourceReady(Drawable resource,
                                                       Object model,
                                                       com.bumptech.glide.request.target.Target<Drawable> target,
                                                       com.bumptech.glide.load.DataSource dataSource,
                                                       boolean isFirstResource) {
                            return false;
                        }
                    })
                    .into(tile);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$setImages$0(int index, View v) {
            Haptics.tap(v);
            if (this.action != null) {
                List<String> snapshot = new ArrayList<>(this.originals.isEmpty() ? this.urls : this.originals);
                this.action.open(snapshot, index);
            }
        }

        private void plan(int width) {
            int count = this.tiles.size();
            this.childX = new int[count];
            this.childY = new int[count];
            this.childW = new int[count];
            int size = Math.max(1, this.tileHeight);
            int x = 0;
            int y = 0;
            for (int i = 0; i < count; i++) {
                if (x > 0 && this.gap + x + size > width) {
                    x = 0;
                    y += size + this.gap;
                }
                this.childX[i] = x;
                this.childY[i] = y;
                this.childW[i] = size;
                x += this.gap + size;
            }
            this.plannedHeight = count == 0 ? 0 : y + size;
        }

        @Override // android.view.View
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = View.MeasureSpec.getSize(widthMeasureSpec);
            if (width <= 0) {
                width = getSuggestedMinimumWidth();
            }
            plan(width);
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).measure(View.MeasureSpec.makeMeasureSpec(this.childW[i], 1073741824), View.MeasureSpec.makeMeasureSpec(this.tileHeight, 1073741824));
            }
            int i2 = this.plannedHeight;
            setMeasuredDimension(width, i2);
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            plan(Math.max(1, r - l));
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                child.layout(this.childX[i], this.childY[i], this.childX[i] + this.childW[i], this.childY[i] + this.tileHeight);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class MoreRow extends LinearLayout {
        private final TextView button;

        MoreRow(Context context) {
            super(context);
            setOrientation(0);
            setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            setBackgroundColor(0);
            // Sits at the bottom of the reply list, aligned with the reply
            // content column (18 margin + 36 avatar + 11 gap = 65dp).
            setPadding(NativeTheme.dp(context, 65.0f), NativeTheme.dp(context, 2.0f),
                NativeTheme.dp(context, 18.0f), NativeTheme.dp(context, 12.0f));
            this.button = new TextView(context);
            this.button.setTextSize(2, 12.5f);
            this.button.setTypeface(NativeTheme.bodyTypeface());
            this.button.setLetterSpacing(0.02f);
            this.button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            this.button.setIncludeFontPadding(false);
            this.button.setSingleLine(true);
            this.button.setPadding(0, 0, 0, 0);
            this.button.setMinHeight(NativeTheme.dp(context, 32.0f));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, NativeTheme.dp(context, 32.0f));
            addView(this.button, bp);
        }

        void setItem(final CommentItem root, ReplyState state, final RunnableAction loadMore) {
            ViewGroup.LayoutParams params = getLayoutParams();
            if (params instanceof RecyclerView.LayoutParams) {
                RecyclerView.LayoutParams rowParams = (RecyclerView.LayoutParams) params;
                if (rowParams.topMargin != 0) {
                    rowParams.topMargin = 0;
                    setLayoutParams(rowParams);
                }
            }
            boolean loading = state != null && (state.loading || state.pendingExpand);
            int total = Math.max(root == null ? 0 : root.rcount, state == null ? 0 : state.total);
            int remaining = Math.max(0, total - (state == null ? 0 : state.visible));
            String label;
            if (loading) {
                label = "加载中…";
            } else if (remaining > 0) {
                label = "展开其余 " + NativeTheme.count(remaining) + " 条回复 \u2304";
            } else {
                label = "展开更多回复 \u2304";
            }
            this.button.setText(label);
            // Plain gray text action: no pill, no background, no border.
            this.button.setBackground(null);
            this.button.setTextColor(NativeTheme.tertiary(getContext()));
            this.button.setEnabled(!loading);
            this.button.setAlpha(loading ? 0.8f : 1.0f);
            this.button.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (loadMore != null) loadMore.run();
                }
            });
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    private static int replySoftBg(Context context) {
        return NativeTheme.isDark(context) ? 0x26FB7299 : 0xFFFFECF1;
    }

    private static int replyChipBg(Context context) {
        return NativeTheme.isDark(context) ? 0xFF1B1B1F : 0xFFF3F4F6;
    }

    private static int replyAccentText(Context context) {
        return NativeTheme.isDark(context) ? 0xFFFF8FB0 : 0xFFD6336C;
    }

    private static Drawable replyToggleBackground(Context context, boolean open) {
        int pressed = replyChipBg(context);
        float radius = NativeTheme.dp(context, 10.0f);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, NativeTheme.rounded(pressed, radius));
        states.addState(new int[0], NativeTheme.rounded(0, radius));
        return states;
    }

    private static Drawable replyThreadBackground(Context context) {
        // Replies sit directly in the comment text column: no rail, card or divider.
        return NativeTheme.rounded(0, 0.0f);
    }

    static final class ReplyRow extends LinearLayout {
        private final ImageView avatar;
        private final ImageStrip imageStrip;
        private final TextView likes;
        private final TextView location;
        private final TextView message;
        private final TextView name;
        private final TextView time;
        private RunnableAction onLike;
        private RunnableAction onReply;

        ReplyRow(Context context) {
            super(context);
            setOrientation(1);
            // Replies align with the comment's content column: 18 + avatar 36 + gap 11 = 65dp.
            // No rail or card: breathing room and a hairline above each reply do the separation.
            setPadding(NativeTheme.dp(context, 65.0f), 0, NativeTheme.dp(context, 18.0f), NativeTheme.dp(context, 14.0f));
            setBackground(replyThreadBackground(context));
            setOnLongClickListener(new OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    if (ReplyRow.this.onReply != null) {
                        ReplyRow.this.onReply.run();
                        return true;
                    }
                    return false;
                }
            });
            LinearLayout linearLayout = new LinearLayout(context);
            linearLayout.setOrientation(0);
            linearLayout.setGravity(16);
            addView(linearLayout, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout leftHeader = new LinearLayout(context);
            leftHeader.setOrientation(0);
            leftHeader.setGravity(16);
            linearLayout.addView(leftHeader, new LinearLayout.LayoutParams(0, -2, 5.0f));
            this.avatar = new ImageView(context);
            this.avatar.setBackground(NativeTheme.circle(NativeTheme.tertiary(context)));
            this.avatar.setClipToOutline(true);
            leftHeader.addView(this.avatar, new LinearLayout.LayoutParams(NativeTheme.dp(context, 28.0f), NativeTheme.dp(context, 28.0f)));
            this.name = new TextView(context);
            this.name.setTextColor(NativeTheme.tertiary(context));
            this.name.setTextSize(2, 14.0f);
            this.name.setTypeface(NativeTheme.titleTypeface());
            this.name.setLetterSpacing(0.025f);
            this.name.setSingleLine(true);
            this.name.setEllipsize(TextUtils.TruncateAt.END);
            this.name.setMinWidth(0);
            LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
            nameParams.leftMargin = NativeTheme.dp(context, 10.0f);
            leftHeader.addView(this.name, nameParams);
            LinearLayout metricRow = new LinearLayout(context);
            metricRow.setOrientation(0);
            metricRow.setGravity(16);
            linearLayout.addView(metricRow, new LinearLayout.LayoutParams(0, -2, 4.0f));
            this.location = new TextView(context);
            this.location.setTextColor(NativeTheme.tertiary(context));
            this.location.setTextSize(2, 12.0f);
            this.location.setTypeface(NativeTheme.bodyTypeface());
            this.location.setLetterSpacing(0.02f);
            this.location.setSingleLine(true);
            this.location.setEllipsize(TextUtils.TruncateAt.END);
            this.location.setGravity(8388627);
            this.location.setCompoundDrawablePadding(NativeTheme.dp(context, 3.0f));
            this.likes = CommentRow.metric(context);
            this.likes.setTextSize(2, 12.0f);
            this.likes.setClickable(true);
            this.likes.setFocusable(true);
            this.likes.setPadding(NativeTheme.dp(context, 6.0f), NativeTheme.dp(context, 6.0f), NativeTheme.dp(context, 6.0f), NativeTheme.dp(context, 6.0f));
            this.likes.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (ReplyRow.this.onLike != null) ReplyRow.this.onLike.run();
                }
            });
            metricRow.addView(this.likes, new LinearLayout.LayoutParams(0, -2, 1.5f));
            this.time = CommentRow.metric(context);
            this.time.setTextSize(2, 12.0f);
            this.time.setGravity(8388627);
            metricRow.addView(this.time, new LinearLayout.LayoutParams(0, -2, 1.0f));
            this.message = new JustifiedTextView(context);
            this.message.setTextColor((NativeTheme.foreground(context) & ViewCompat.MEASURED_SIZE_MASK) | (-620756992));
            this.message.setTextSize(2, 15.0f);
            NativeTheme.applyIosLineHeight(this.message, 26.0f);
            this.message.setLetterSpacing(0.012f);
            LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(-1, -2);
            messageParams.topMargin = NativeTheme.dp(context, 9.0f);
            addView(this.message, messageParams);
            this.imageStrip = new ImageStrip(context);
            LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(-1, -2);
            stripParams.topMargin = Math.max(0, Math.round(this.message.getLineSpacingExtra()));
            addView(this.imageStrip, stripParams);
        }

        void setItem(CommentItem item, ImageAction image, final RunnableAction toggle, RunnableAction like, RunnableAction reply) {
            this.onLike = like;
            this.onReply = reply;
            ViewGroup.LayoutParams params = getLayoutParams();
            if (params instanceof RecyclerView.LayoutParams) {
                RecyclerView.LayoutParams rowParams = (RecyclerView.LayoutParams) params;
                rowParams.topMargin = 0;
                setLayoutParams(rowParams);
            }
            this.name.setText(CommentRow.nameWithLocation(getContext(), item.user, item.location, 14f, 11f));
            this.location.setText(CommentRow.normalizeLocation(item.location));
            this.location.setCompoundDrawablesRelativeWithIntrinsicBounds(CommentsPanelView.tinted(getContext(), R.drawable.ic_location, NativeTheme.tertiary(getContext())), (Drawable) null, (Drawable) null, (Drawable) null);
            this.likes.setText(" " + NativeTheme.count(item.like));
            int likeTint = item.liked ? NativeTheme.TAB_PINK : NativeTheme.tertiary(getContext());
            this.likes.setTextColor(likeTint);
            this.likes.setCompoundDrawablesRelativeWithIntrinsicBounds(
                CommentsPanelView.tinted(getContext(), item.liked ? R.drawable.ic_heart : R.drawable.ic_heart_outline, likeTint, 11.5f),
                (Drawable) null, (Drawable) null, (Drawable) null);
            this.time.setText(NativeTheme.commentTime(item.time));
            this.time.setTextColor(NativeTheme.freshnessColor(item.time));
            this.time.setCompoundDrawablesRelativeWithIntrinsicBounds(CommentsPanelView.tinted(getContext(), R.drawable.ic_clock, NativeTheme.freshnessColor(item.time)), (Drawable) null, (Drawable) null, (Drawable) null);
            this.message.setText(CommentText.build(getContext(), item.message, item.emotes, 19, this.message));
            this.imageStrip.setImages(item.images, item.imageRatios, true, image);
            if (item.avatar == null || item.avatar.isEmpty()) {
                this.avatar.setImageResource(android.R.drawable.sym_def_app_icon);
            } else {
                Glide.with(this).load(avatarModel(item.avatar)).override(NativeTheme.dp(getContext(), 76.0f), NativeTheme.dp(getContext(), 76.0f)).format(com.bumptech.glide.load.DecodeFormat.PREFER_ARGB_8888).dontAnimate().transform(new CircleCrop()).into(this.avatar);
            }
            setOnClickListener(new View.OnClickListener() {
        final ReplyRow f$0 = ReplyRow.this; // from class: com.biibiagent.app.CommentsPanelView$ReplyRow$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    CommentsPanelView.ReplyRow.lambda$setItem$0(toggle, view);
                }
            });
        }

        static /* synthetic */ void lambda$setItem$0(RunnableAction toggle, View v) {
            if (toggle != null) {
                toggle.run();
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class CommentRow extends LinearLayout {
        private final ImageView avatar;
        private String avatarUrl;
        private final ImageStrip imageStrip;
        private final TextView likes;
        private final TextView location;
        private final TextView message;
        private final TextView name;
        private RunnableAction onToggle;
        private RunnableAction onTextToggle;
        private ReplyState replyState;
        private CharSequence messageSource;
        private int linkStart = -1;
        private int linkEnd = -1;
        private boolean linkDown;
        private RunnableAction onCollapseReplies;
        private final LinearLayout repliesStack;
        private final LinearLayout replyToggle;
        private final FrameLayout replyIconWrap;
        private final ImageView replyGlyph;
        private final ImageView replySpinnerView;
        private final ImageView replyChevron;
        private final TextView replyCount;
        private boolean replyLoading;
        private final RotateDrawable replySpinner;
        private final ValueAnimator replySpinnerAnimator;
        private final View actionSpace;
        private final View separator;
        private final TextView time;
        private int timeIconColor = Integer.MIN_VALUE;
        private RunnableAction topGapToggle;
        private RunnableAction onLike;
        private RunnableAction onReply;
        private CommentItem boundItem;
        private boolean downInTopGap;

        CommentRow(Context context) {
            super(context);
            setOrientation(1);
            setBackgroundColor(0);
            setPadding(NativeTheme.dp(context, 18.0f), 0, NativeTheme.dp(context, 18.0f), NativeTheme.dp(context, 4.0f));

            LinearLayout contentRow = new LinearLayout(context);
            contentRow.setOrientation(0);
            contentRow.setGravity(Gravity.TOP);
            contentRow.setPadding(0, NativeTheme.dp(context, 19.0f), 0, NativeTheme.dp(context, 2.0f));
            addView(contentRow, new LinearLayout.LayoutParams(-1, -2));

            this.avatar = new ImageView(context);
            this.avatar.setBackground(NativeTheme.circle(NativeTheme.tertiary(context)));
            this.avatar.setClipToOutline(true);
            LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(
                NativeTheme.dp(context, 36.0f), NativeTheme.dp(context, 36.0f));
            // Avatar top aligns with the visible title-text top, not the top
            // of the 36dp meta row.
            avatarParams.topMargin = NativeTheme.dp(context, 12.0f);
            contentRow.addView(this.avatar, avatarParams);

            LinearLayout body = new LinearLayout(context);
            body.setOrientation(1);
            LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
            bodyParams.leftMargin = NativeTheme.dp(context, 11.0f);
            contentRow.addView(body, bodyParams);

            LinearLayout metaRow = new LinearLayout(context);
            metaRow.setOrientation(0);
            metaRow.setGravity(Gravity.CENTER_VERTICAL);
            metaRow.setBaselineAligned(false);
            LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(-1, -2);
            // Wrap the title content instead of reserving a tall fixed row, so
            // title -> body uses the same visible gap as body -> action row.
            metaLp.topMargin = NativeTheme.dp(context, 8.0f);
            body.addView(metaRow, metaLp);

            this.name = new TextView(context);
            this.name.setTextColor(NativeTheme.tertiary(context));
            this.name.setTextSize(2, 13.5f);
            this.name.setTypeface(NativeTheme.titleTypeface());
            this.name.setLetterSpacing(0.01f);
            this.name.setSingleLine(true);
            this.name.setEllipsize(TextUtils.TruncateAt.END);
            this.name.setMinWidth(0);
            this.name.setIncludeFontPadding(false);
            LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
            metaRow.addView(this.name, nameParams);

            this.location = new TextView(context);
            this.location.setTextColor(NativeTheme.tertiary(context));
            this.location.setTextSize(2, 10.5f);
            this.location.setTypeface(NativeTheme.bodyTypeface());
            this.location.setLetterSpacing(0.01f);
            this.location.setSingleLine(true);
            this.location.setEllipsize(TextUtils.TruncateAt.END);
            this.location.setGravity(Gravity.CENTER_VERTICAL);
            this.location.setIncludeFontPadding(false);
            this.location.setCompoundDrawablePadding(NativeTheme.dp(context, 2.0f));
            this.location.setCompoundDrawablesRelativeWithIntrinsicBounds(CommentsPanelView.tinted(context, R.drawable.ic_location, NativeTheme.tertiary(context)), (Drawable) null, (Drawable) null, (Drawable) null);
            // Location is appended directly after the username in the name TextView.

            this.time = metric(context);
            this.time.setTextSize(2, 10.5f);
            this.time.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            this.time.setIncludeFontPadding(false);
            this.time.setPadding(0, NativeTheme.dp(context, 4.0f), 0, NativeTheme.dp(context, 4.0f));

            this.likes = metric(context);
            this.likes.setClickable(true);
            this.likes.setFocusable(true);
            this.likes.setGravity(Gravity.CENTER_VERTICAL);
            this.likes.setIncludeFontPadding(false);
            this.likes.setPadding(0, NativeTheme.dp(context, 2.0f), 0, NativeTheme.dp(context, 2.0f));
            this.likes.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (CommentRow.this.onLike != null) CommentRow.this.onLike.run();
                }
            });
            // Likes take the old top-right publish-time slot.
            metaRow.addView(this.likes, new LinearLayout.LayoutParams(-2, -2));
            this.replyToggle = new LinearLayout(context);
            this.replyToggle.setOrientation(0);
            this.replyToggle.setGravity(Gravity.CENTER_VERTICAL);
            this.replyToggle.setMinimumHeight(NativeTheme.dp(context, 44.0f));
            this.replyToggle.setBackground(replyToggleBackground(context, false));
            this.replyToggle.setClickable(true);
            this.replyToggle.setFocusable(true);
            this.replyToggle.setContentDescription("展开或收起回复");

            this.replyIconWrap = new FrameLayout(context);
            this.replyGlyph = new ImageView(context);
            this.replyGlyph.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            this.replyGlyph.setImageDrawable(CommentsPanelView.tinted(context, R.drawable.ic_reply_bubble, NativeTheme.TAB_PINK));
            this.replyIconWrap.addView(this.replyGlyph,
                    new FrameLayout.LayoutParams(NativeTheme.dp(context, 13.0f), NativeTheme.dp(context, 13.0f), Gravity.CENTER));

            this.replySpinner = new RotateDrawable();
            this.replySpinner.setDrawable(CommentsPanelView.tinted(context, R.drawable.ic_reply_bubble, -1));
            this.replySpinner.setPivotX(0.5f);
            this.replySpinner.setPivotY(0.5f);
            this.replySpinner.setLevel(0);
            this.replySpinnerView = new ImageView(context);
            this.replySpinnerView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            this.replySpinnerView.setImageDrawable(this.replySpinner);
            this.replySpinnerView.setVisibility(8);
            this.replyIconWrap.addView(this.replySpinnerView,
                    new FrameLayout.LayoutParams(NativeTheme.dp(context, 12.0f), NativeTheme.dp(context, 12.0f), Gravity.CENTER));
            this.replyToggle.addView(this.replyIconWrap,
                    new LinearLayout.LayoutParams(NativeTheme.dp(context, 14.0f), NativeTheme.dp(context, 14.0f)));

            this.replyCount = new TextView(context);
            this.replyCount.setTextColor(replyAccentText(context));
            // Keep the label and icons on the same visual scale as the publish time.
            this.replyCount.setTextSize(2, 12.0f);
            this.replyCount.setTypeface(NativeTheme.titleTypeface());
            this.replyCount.setSingleLine(true);
            this.replyCount.setIncludeFontPadding(false);
            this.replyCount.setGravity(Gravity.CENTER_VERTICAL);
            this.replyCount.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams replyLabelLp = new LinearLayout.LayoutParams(-2, -2);
            replyLabelLp.leftMargin = NativeTheme.dp(context, 5.0f);
            this.replyToggle.addView(this.replyCount, replyLabelLp);

            this.replyChevron = new ImageView(context);
            this.replyChevron.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            this.replyChevron.setImageDrawable(CommentsPanelView.tinted(context, R.drawable.ic_chevron_down_line, NativeTheme.TAB_PINK));
            LinearLayout.LayoutParams replyChevronLp = new LinearLayout.LayoutParams(NativeTheme.dp(context, 12.0f), NativeTheme.dp(context, 12.0f));
            replyChevronLp.leftMargin = NativeTheme.dp(context, 2.0f);
            this.replyToggle.addView(this.replyChevron, replyChevronLp);

            this.replySpinnerAnimator = ValueAnimator.ofInt(0, 10000);
            this.replySpinnerAnimator.setDuration(900L);
            this.replySpinnerAnimator.setRepeatCount(ValueAnimator.INFINITE);
            this.replySpinnerAnimator.setInterpolator(new LinearInterpolator());
            this.replySpinnerAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator animation) {
                    CommentRow.this.replySpinner.setLevel(((Integer) animation.getAnimatedValue()).intValue());
                }
            });

            this.message = new JustifiedTextView(context);
            this.message.setTextColor((NativeTheme.foreground(context) & ViewCompat.MEASURED_SIZE_MASK) | (-436207616));
            this.message.setTextSize(2, 15.0f);
            NativeTheme.applyIosLineHeight(this.message, 26.0f);
            this.message.setLetterSpacing(0.015f);
            this.message.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams messageLp = new LinearLayout.LayoutParams(-1, -2);
            messageLp.topMargin = NativeTheme.dp(context, 7.0f);
            body.addView(this.message, messageLp);
            this.message.setOnTouchListener(new OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    return handleMessageLinkTouch(event);
                }
            });
            this.message.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    CommentItem item = CommentRow.this.boundItem;
                    if (item != null && item.textCollapsed && CommentRow.this.onTextToggle != null) {
                        CommentRow.this.onTextToggle.run();
                    }
                }
            });
            this.message.setOnLongClickListener(new OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    if (CommentRow.this.onReply != null) {
                        CommentRow.this.onReply.run();
                        return true;
                    }
                    return false;
                }
            });
            this.imageStrip = new ImageStrip(context);
            LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(-1, -2);
            stripParams.topMargin = Math.max(0, Math.round(this.message.getLineSpacingExtra()));
            body.addView(this.imageStrip, stripParams);

            LinearLayout actionsRow = new LinearLayout(context);
            actionsRow.setOrientation(0);
            actionsRow.setGravity(Gravity.CENTER_VERTICAL);
            actionsRow.setBaselineAligned(false);
            LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
            actionsLp.topMargin = 0;
            body.addView(actionsRow, actionsLp);
            // The whole text-column row is tappable (44dp high); the publish time
            // stays at the far right. With zero replies the toggle is hidden and
            // actionSpace pushes the time to the same right edge.
            this.replyToggle.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (CommentRow.this.replyState != null
                        && (CommentRow.this.replyState.loading || CommentRow.this.replyState.userLoading || CommentRow.this.replyState.pendingExpand)) {
                        return;
                    }
                    Haptics.tap(v);
                    // This control only opens or collapses the whole reply
                    // thread; paging lives at the bottom of the replies.
                    if (CommentRow.this.onToggle != null) {
                        CommentRow.this.onToggle.run();
                    }
                }
            });
            actionsRow.addView(this.replyToggle, new LinearLayout.LayoutParams(0, NativeTheme.dp(context, 44.0f), 1.0f));
            this.actionSpace = new View(context);
            this.actionSpace.setVisibility(8);
            actionsRow.addView(this.actionSpace, new LinearLayout.LayoutParams(0, 1, 1.0f));
            LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(-2, -2);
            timeLp.leftMargin = NativeTheme.dp(context, 6.0f);
            actionsRow.addView(this.time, timeLp);

            this.repliesStack = new LinearLayout(context);
            this.repliesStack.setOrientation(1);
            this.repliesStack.setVisibility(8);
            this.separator = new View(context);
            this.separator.setBackgroundColor(NativeTheme.commentSeparator(context));
            ViewGroup.LayoutParams separatorParams = new LinearLayout.LayoutParams(-1, Math.max(1, NativeTheme.dp(context, 0.5f)));
            addView(this.separator, 0, separatorParams);
            // Comment text and replies have independent click targets below.
            setOnLongClickListener(new OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    if (CommentRow.this.onReply != null) {
                        CommentRow.this.onReply.run();
                        return true;
                    }
                    return false;
                }
            });
        }

        static TextView metric(Context context) {
            TextView view = new TextView(context);
            view.setTextColor(NativeTheme.tertiary(context));
            view.setTextSize(2, 12.0f);
            view.setTypeface(NativeTheme.bodyTypeface());
            view.setLetterSpacing(0.03f);
            view.setSingleLine(true);
            view.setIncludeFontPadding(false);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setEllipsize(TextUtils.TruncateAt.END);
            view.setCompoundDrawablePadding(NativeTheme.dp(context, 4.0f));
            return view;
        }

        void setReplyLoading(boolean loading) {
            if (this.replyLoading == loading) {
                if (loading && !this.replySpinnerAnimator.isStarted()) {
                    this.replySpinnerAnimator.start();
                }
                return;
            }
            this.replyLoading = loading;
            if (this.replyGlyph != null) {
                this.replyGlyph.setVisibility(loading ? GONE : VISIBLE);
            }
            if (this.replySpinnerView != null) {
                this.replySpinnerView.setVisibility(loading ? VISIBLE : GONE);
            }
            if (loading) {
                this.replySpinner.setLevel(0);
                if (!this.replySpinnerAnimator.isStarted()) {
                    this.replySpinnerAnimator.start();
                }
            } else {
                this.replySpinnerAnimator.cancel();
                this.replySpinner.setLevel(0);
            }
        }

        @Override // android.view.View
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            this.replySpinnerAnimator.cancel();
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                this.downInTopGap = getPaddingTop() > 0 && event.getY() < getPaddingTop();
                if (this.downInTopGap) {
                    return true;
                }
            } else if (this.downInTopGap) {
                if (action == MotionEvent.ACTION_UP) {
                    this.downInTopGap = false;
                    if (this.topGapToggle != null) {
                        this.topGapToggle.run();
                    }
                    return true;
                }
                if (action == MotionEvent.ACTION_CANCEL) {
                    this.downInTopGap = false;
                }
                return true;
            }
            return super.onTouchEvent(event);
        }

        void setItem(CommentItem item, ReplyState state, RunnableAction toggle, ImageAction image,
                     boolean showsTopSeparator, RunnableAction topGapToggle, RunnableAction like,
                     RunnableAction reply, RunnableAction collapseReplies, RunnableAction textToggle) {
            this.topGapToggle = showsTopSeparator ? topGapToggle : null;
            this.onLike = like;
            this.onReply = reply;
            this.onCollapseReplies = collapseReplies;
            this.onTextToggle = textToggle;
            this.replyState = state;
            ViewGroup.LayoutParams params = getLayoutParams();
            if (params instanceof RecyclerView.LayoutParams) {
                RecyclerView.LayoutParams rowParams = (RecyclerView.LayoutParams) params;
                if (rowParams.topMargin != 0) {
                    rowParams.topMargin = 0;
                    setLayoutParams(rowParams);
                }
            }
            int side = NativeTheme.dp(getContext(), 18.0f);
            int bottom = NativeTheme.dp(getContext(), 4.0f);
            if (getPaddingLeft() != side || getPaddingTop() != 0 || getPaddingRight() != side || getPaddingBottom() != bottom) {
                setPadding(side, 0, side, bottom);
            }
            this.boundItem = item;
            this.name.setText(nameWithLocation(getContext(), item.user, item.location, 13.5f, 10.5f));
            this.location.setText(normalizeLocation(item.location));
            this.messageSource = CommentText.build(getContext(), item.message, item.emotes, 20, this.message);
            this.linkStart = -1;
            this.linkEnd = -1;
            this.linkDown = false;
            // First bind paints immediately with native two-line truncation; the
            // post-layout pass swaps in the inline "...展开全文" action.
            this.message.setMaxLines(item.textExpanded ? Integer.MAX_VALUE : 2);
            this.message.setEllipsize(item.textExpanded ? null : TextUtils.TruncateAt.END);
            this.message.setText(this.messageSource);
            this.message.post(new Runnable() {
                @Override
                public void run() {
                    if (CommentRow.this.boundItem != item) return;
                    CommentRow.this.renderMessage(item);
                }
            });
            this.time.setText(NativeTheme.commentTime(item.time));
            int timeColor = NativeTheme.freshnessColor(item.time);
            this.time.setTextColor(timeColor);
            if (timeColor != this.timeIconColor) {
                this.timeIconColor = timeColor;
                this.time.setCompoundDrawablesRelativeWithIntrinsicBounds(CommentsPanelView.tinted(getContext(), R.drawable.ic_clock, timeColor), (Drawable) null, (Drawable) null, (Drawable) null);
            }
            this.likes.setText(" " + NativeTheme.count(item.like));
            int likeTint = item.liked ? NativeTheme.TAB_PINK : NativeTheme.tertiary(getContext());
            this.likes.setTextColor(likeTint);
            this.likes.setCompoundDrawablesRelativeWithIntrinsicBounds(
                CommentsPanelView.tinted(getContext(), item.liked ? R.drawable.ic_heart : R.drawable.ic_heart_outline, likeTint, 11.5f),
                (Drawable) null, (Drawable) null, (Drawable) null);
            int total = item.rcount;
            if (state != null) {
                total = Math.max(total, state.total);
            }
            boolean expandable = total > 0 || (state != null && (!state.items.isEmpty() || state.expanded));
            this.onToggle = expandable ? toggle : null;
            updateReplyAction(state);
            String nextAvatar = item.avatar == null ? "" : item.avatar;
            if (!nextAvatar.equals(this.avatarUrl)) {
                this.avatarUrl = nextAvatar;
                if (nextAvatar.isEmpty()) {
                    Glide.with(this).clear(this.avatar);
                    this.avatar.setImageResource(android.R.drawable.sym_def_app_icon);
                } else {
                    Glide.with(this).load(avatarModel(nextAvatar)).override(NativeTheme.dp(getContext(), 76.0f), NativeTheme.dp(getContext(), 76.0f)).format(com.bumptech.glide.load.DecodeFormat.PREFER_ARGB_8888).dontAnimate().transform(new CircleCrop()).into(this.avatar);
                }
            }
            this.imageStrip.setImages(item.images, item.imageRatios, false, image);
            this.repliesStack.setVisibility(8);
            this.separator.setVisibility(showsTopSeparator ? 0 : 8);
        }

        private int availableMessageWidth() {
            if (this.message == null) return 0;
            int width = this.message.getWidth()
                - this.message.getCompoundPaddingLeft()
                - this.message.getCompoundPaddingRight();
            return Math.max(0, width);
        }

        /**
         * Render the comment text according to its current collapsed/expanded
         * state. Collapsed text ends with black "…" plus a smaller gray
         * "展开全文"; expanded text ends with a smaller gray "收起全文".
         */
        void renderMessage(final CommentItem item) {
            if (item == null || this.messageSource == null || this.message == null) return;
            int width = availableMessageWidth();
            if (width <= 0) {
                this.message.setMaxLines(item.textExpanded ? Integer.MAX_VALUE : 2);
                this.message.setEllipsize(item.textExpanded ? null : TextUtils.TruncateAt.END);
                this.linkStart = -1;
                this.linkEnd = -1;
                this.message.setText(this.messageSource);
                this.message.post(new Runnable() {
                    @Override
                    public void run() {
                        if (CommentRow.this.boundItem == item) {
                            CommentRow.this.renderMessage(item);
                        }
                    }
                });
                return;
            }
            Layout fullLayout = buildMessageLayout(this.messageSource, width);
            boolean overflows = fullLayout != null && fullLayout.getLineCount() > 2;
            if (!overflows) {
                item.textCollapsed = false;
                item.textExpanded = false;
                this.linkStart = -1;
                this.linkEnd = -1;
                this.message.setMaxLines(Integer.MAX_VALUE);
                this.message.setEllipsize(null);
                this.message.setText(this.messageSource);
                return;
            }
            item.textCollapsed = true;
            this.message.setEllipsize(null);
            if (item.textExpanded) {
                this.message.setMaxLines(Integer.MAX_VALUE);
                this.message.setText(buildExpandedMessage(this.messageSource, width));
            } else {
                this.message.setMaxLines(2);
                this.message.setText(buildCollapsedMessage(this.messageSource, width));
            }
        }

        void updateReplyAction(ReplyState state) {
            if (this.replyToggle == null || this.replyCount == null) return;
            this.replyState = state;
            int total = this.boundItem == null ? 0 : this.boundItem.rcount;
            if (state != null) total = Math.max(total, state.total);
            boolean expandable = total > 0 || (state != null && (!state.items.isEmpty() || state.expanded));
            if (!expandable) {
                // Keep the publish time at the far right; no fake "no replies" button.
                setReplyLoading(false);
                this.replyToggle.setVisibility(GONE);
                this.replyToggle.setClickable(false);
                this.replyToggle.setFocusable(false);
                this.actionSpace.setVisibility(VISIBLE);
                return;
            }
            this.replyToggle.setVisibility(VISIBLE);
            this.replyToggle.setClickable(true);
            this.replyToggle.setFocusable(true);
            this.actionSpace.setVisibility(GONE);
            boolean loading = state != null && !state.collapseRequested
                    && (state.userLoading || state.pendingExpand);
            boolean open = state != null && state.expanded;
            setReplyLoading(loading);
            Context ctx = getContext();
            int secondary = NativeTheme.secondary(ctx);
            int tertiary = NativeTheme.tertiary(ctx);
            // No filled circle behind the icon: it stays on the same scale as the clock beside the time.
            // Expand and collapse share the same neutral gray; no pink tint.
            this.replyIconWrap.setBackground(null);
            this.replyGlyph.setImageDrawable(CommentsPanelView.tinted(ctx, R.drawable.ic_reply_bubble, tertiary));
            this.replySpinnerView.setColorFilter(secondary);
            this.replyChevron.setImageDrawable(CommentsPanelView.tinted(ctx, R.drawable.ic_chevron_down_line, tertiary));
            this.replyChevron.setVisibility(loading ? INVISIBLE : VISIBLE);
            this.replyChevron.setRotation(open && !loading ? 180.0f : 0.0f);
            this.replyCount.setText(loading
                    ? "正在加载回复…"
                    : (open ? "收起回复" : "展开 " + NativeTheme.count(total) + " 条回复"));
            this.replyCount.setTextColor(secondary);
            this.replyToggle.setBackground(replyToggleBackground(ctx, open));
        }

        static CharSequence nameWithLocation(Context context, String user, String rawLocation,
                                             float nameSizeSp, float locationSizeSp) {
            String userName = (user == null || user.isEmpty()) ? "用户" : user;
            SpannableStringBuilder out = new SpannableStringBuilder(userName);
            String loc = normalizeLocation(rawLocation);
            if (!loc.isEmpty()) {
                out.append("  ");
                Drawable icon = CommentsPanelView.tinted(context, R.drawable.ic_location, NativeTheme.tertiary(context));
                int iconSize = Math.max(1, NativeTheme.dp(context, locationSizeSp));
                icon.setBounds(0, 0, iconSize, iconSize);
                int iconStart = out.length();
                out.append("\uFFFC");
                out.setSpan(new ImageSpan(icon, ImageSpan.ALIGN_CENTER),
                    iconStart, iconStart + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.append(" ");
                int start = out.length();
                out.append(loc);
                int end = out.length();
                out.setSpan(new ForegroundColorSpan(NativeTheme.tertiary(context)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(locationSizeSp / nameSizeSp), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                // RelativeSizeSpan keeps baselines aligned, which makes the
                // smaller location text look low. Raise it so its visual
                // center shares the title row midline.
                float shift = Math.max(0.0f, nameSizeSp - locationSizeSp) * 0.34f
                    * context.getResources().getDisplayMetrics().scaledDensity;
                out.setSpan(new BaselineShiftSpan(shift), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            return out;
        }

        private static final class BaselineShiftSpan extends MetricAffectingSpan {
            private final float shiftPx;

            BaselineShiftSpan(float shiftPx) {
                this.shiftPx = shiftPx;
            }

            @Override // android.text.style.MetricAffectingSpan
            public void updateMeasureState(TextPaint paint) {
                paint.baselineShift -= this.shiftPx;
            }

            @Override // android.text.style.CharacterStyle
            public void updateDrawState(TextPaint paint) {
                paint.baselineShift -= this.shiftPx;
            }
        }

        private CharSequence buildExpandedMessage(CharSequence source, int width) {
            if (source == null) source = "";
            this.linkStart = -1;
            this.linkEnd = -1;
            SpannableStringBuilder action = new SpannableStringBuilder("收起全文");
            styleAction(action, 0, action.length(), NativeTheme.tertiary(getContext()));
            float actionWidth = measureTextWidth(action);
            SpannableStringBuilder out = new SpannableStringBuilder(source);
            float gap;
            boolean sameLine = false;
            Layout sourceLayout = buildMessageLayout(source, width);
            if (sourceLayout != null && sourceLayout.getLineCount() > 0) {
                int lastLine = sourceLayout.getLineCount() - 1;
                float lastLineWidth = sourceLayout.getLineWidth(lastLine);
                sameLine = lastLineWidth + actionWidth + NativeTheme.dp(getContext(), 8.0f) <= width;
                if (sameLine) {
                    gap = Math.max(0.0f, width - lastLineWidth - actionWidth - 1.0f);
                } else {
                    out.append("\n");
                    gap = Math.max(0.0f, width - actionWidth - 1.0f);
                }
            } else {
                out.append("\n");
                gap = Math.max(0.0f, width - actionWidth - 1.0f);
            }
            if (gap > 0.5f) {
                int spacerStart = out.length();
                out.append("\u200B");
                out.setSpan(new WidthSpan(gap), spacerStart, spacerStart + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            int actionStart = out.length();
            out.append(action);
            this.linkStart = actionStart;
            this.linkEnd = out.length();
            return out;
        }

        private CharSequence buildCollapsedMessage(CharSequence source, int width) {
            if (source == null) source = "";
            // Reserve room on the second line for the black ellipsis, a space,
            // and the smaller gray four-character action, then trim to fit.
            int lo = 0;
            int hi = source.length();
            while (lo < hi) {
                int mid = (lo + hi + 1) >>> 1;
                SpannableStringBuilder candidate = buildCollapsedCandidate(source, mid);
                Layout candidateLayout = buildMessageLayout(candidate, width);
                if (candidateLayout != null && candidateLayout.getLineCount() <= 2) {
                    lo = mid;
                } else {
                    hi = mid - 1;
                }
            }
            int cut = safeCut(source, lo);
            SpannableStringBuilder out = buildCollapsedCandidate(source, cut);
            int actionLength = "展开全文".length();
            this.linkStart = out.length() - actionLength;
            this.linkEnd = out.length();
            return out;
        }

        private SpannableStringBuilder buildCollapsedCandidate(CharSequence source, int cut) {
            int end = Math.max(0, Math.min(cut, source.length()));
            SpannableStringBuilder out = new SpannableStringBuilder(source.subSequence(0, end));
            int ellipsisStart = out.length();
            out.append("…");
            out.setSpan(new ForegroundColorSpan(NativeTheme.foreground(getContext())),
                ellipsisStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.append(" ");
            int actionStart = out.length();
            out.append("展开全文");
            styleAction(out, actionStart, out.length(), NativeTheme.tertiary(getContext()));
            return out;
        }

        /**
         * Inline action is gray and matches the 12sp reply-toggle label,
         * with a space separating it from the black ellipsis.
         */
        private void styleAction(SpannableStringBuilder text, int start, int end, int color) {
            text.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new RelativeSizeSpan(12f / 15f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        /** Keep cuts on emoji/span boundaries and drop trailing whitespace. */
        private int safeCut(CharSequence source, int cut) {
            if (source == null) return 0;
            if (cut > source.length()) cut = source.length();
            if (cut <= 0) return 0;
            boolean changed = true;
            while (changed && cut > 0) {
                changed = false;
                if (cut < source.length()
                        && Character.isHighSurrogate(source.charAt(cut - 1))
                        && Character.isLowSurrogate(source.charAt(cut))) {
                    cut -= 1;
                    changed = true;
                }
                if (source instanceof Spanned) {
                    Spanned spanned = (Spanned) source;
                    Object[] spans = spanned.getSpans(
                        Math.max(0, cut - 1), Math.min(source.length(), cut + 1), Object.class);
                    for (Object span : spans) {
                        int spanStart = spanned.getSpanStart(span);
                        int spanEnd = spanned.getSpanEnd(span);
                        if (spanStart >= 0 && spanStart < cut && spanEnd > cut) {
                            cut = spanStart;
                            changed = true;
                        }
                    }
                }
            }
            while (cut > 0 && Character.isWhitespace(source.charAt(cut - 1))) {
                cut -= 1;
            }
            return Math.max(0, cut);
        }

        private float measureTextWidth(CharSequence text) {
            TextPaint paint = new TextPaint(this.message.getPaint());
            Layout measured = StaticLayout.Builder.obtain(text, 0, text.length(), paint, 1000000)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(this.message.getIncludeFontPadding())
                .build();
            return measured.getLineCount() > 0 ? measured.getLineWidth(0) : 0f;
        }

        private static final class WidthSpan extends ReplacementSpan {
            private final int width;

            WidthSpan(float widthPx) {
                this.width = Math.max(0, Math.round(widthPx));
            }

            @Override // android.text.style.ReplacementSpan
            public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
                return this.width;
            }

            @Override // android.text.style.ReplacementSpan
            public void draw(Canvas canvas, CharSequence text, int start, int end,
                             float x, int top, int y, int bottom, Paint paint) {
            }
        }

        private Layout buildMessageLayout(CharSequence text, int width) {
            if (width <= 0) return null;
            TextPaint paint = new TextPaint(this.message.getPaint());
            return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(this.message.getLineSpacingExtra(), this.message.getLineSpacingMultiplier())
                .setIncludePad(this.message.getIncludeFontPadding())
                .setBreakStrategy(this.message.getBreakStrategy())
                .setHyphenationFrequency(this.message.getHyphenationFrequency())
                .setMaxLines(Integer.MAX_VALUE)
                .build();
        }

        private boolean isMessageLinkHit(float x, float y) {
            if (this.linkStart < 0 || this.linkEnd <= this.linkStart) return false;
            Layout layout = this.message.getLayout();
            if (layout == null) return false;
            int lx = (int) (x - this.message.getTotalPaddingLeft());
            int ly = (int) (y - this.message.getTotalPaddingTop() + this.message.getScrollY());
            if (lx < 0 || ly < 0) return false;
            int line = layout.getLineForVertical(ly);
            if (line < 0 || line >= layout.getLineCount()) return false;
            int startLine = layout.getLineForOffset(this.linkStart);
            int endLine = layout.getLineForOffset(Math.max(this.linkStart, this.linkEnd - 1));
            if (line < startLine || line > endLine) return false;
            float startX = line == startLine
                ? layout.getPrimaryHorizontal(this.linkStart) : layout.getLineLeft(line);
            int textLen = this.message.getText() == null ? 0 : this.message.getText().length();
            float endX = line == endLine
                ? (this.linkEnd >= textLen ? layout.getLineRight(line)
                    : layout.getPrimaryHorizontal(this.linkEnd))
                : layout.getLineRight(line);
            if (endX < startX) {
                float swap = startX;
                startX = endX;
                endX = swap;
            }
            float pad = NativeTheme.dp(getContext(), 6.0f);
            return lx >= startX - pad && lx <= endX + pad
                && ly >= layout.getLineTop(line) - pad && ly <= layout.getLineBottom(line) + pad;
        }

        private boolean handleMessageLinkTouch(MotionEvent event) {
            if (this.linkStart < 0 || this.linkEnd <= this.linkStart) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                this.linkDown = isMessageLinkHit(event.getX(), event.getY());
                return this.linkDown;
            }
            if (!this.linkDown) return false;
            if (action == MotionEvent.ACTION_UP) {
                this.linkDown = false;
                if (isMessageLinkHit(event.getX(), event.getY()) && this.onTextToggle != null) {
                    this.onTextToggle.run();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                this.linkDown = false;
            }
            return true;
        }

        static String normalizeLocation(String raw) {
            String value = raw == null ? "" : raw.trim();
            String[] strArr = {"IP属地：", "IP属地:", "IP：", "IP:"};
            for (int i = 0; i < 4; i++) {
                String prefix = strArr[i];
                if (value.startsWith(prefix)) {
                    value = value.substring(prefix.length()).trim();
                    break;
                }
            }
            return value.isEmpty() ? "IP未知" : value;
        }
    }

    private static final class MoreHolder extends RecyclerView.ViewHolder {
        final MoreRow row;

        MoreHolder(MoreRow row) {
            super(row);
            this.row = row;
        }
    }

    private static final class ReplyHolder extends RecyclerView.ViewHolder {
        final ReplyRow row;

        ReplyHolder(ReplyRow row) {
            super(row);
            this.row = row;
        }
    }

    private static final class CommentHolder extends RecyclerView.ViewHolder {
        final CommentRow row;

        CommentHolder(CommentRow row) {
            super(row);
            this.row = row;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class Row {
        final CommentItem item;
        final long root;
        final int type;

        Row(int type, CommentItem item, long root) {
            this.type = type;
            this.item = item;
            this.root = root;
        }

        static Row comment(CommentItem item) {
            return new Row(0, item, item.rpid);
        }

        static Row reply(CommentItem item, long root) {
            return new Row(1, item, root);
        }

        static Row more(CommentItem root) {
            return new Row(2, root, root.rpid);
        }
    }
}
