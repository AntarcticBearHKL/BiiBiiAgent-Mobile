package com.biibiagent.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CircleCrop;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes3.dex */
final class VideoListView extends FrameLayout {
    private final VideoRowAdapter adapter;
    private boolean dynamicDone;
    private String dynamicOffset;
    private final BiliExtras extras;
    private int generation;
    private TextView latestSort;
    private final RecyclerView list;
    private final FrameLayout.LayoutParams listParams;
    private boolean loading;
    private final Handler main;
    private final long mid;
    private final Mode mode;
    private final Runnable onLogin;
    private final OnOpen onOpen;
    private String order;
    private int page;
    private TextView playSort;
    private final ExecutorService pool;
    private FrameLayout sortTabsWrap;
    private View sortIndicator;
    private ValueAnimator sortAnimator;
    private final ArgbEvaluator argbEvaluator = new ArgbEvaluator();
    private int shownSortIndex = -1;
    private ImageView spaceAvatar;
    private OwnerGlassBackdropView spaceAmbient;
    private FrostedBackdropView spaceBackdropBlur;
    private View spaceGlassTint;
    private final TextView spaceFans;
    private final TextView spaceFollow;
    private final TextView spaceMessage;
    private boolean spaceFollowBusy;
    private boolean spaceFollowRequested;
    private long spaceFollower;
    private boolean spaceFollowing;
    private String spaceFaceUrl = "";
    private OnMessage onMessage;
    private final FrameLayout spaceHeader;
    private boolean spaceHeaderShown;
    private final TextView spaceName;
    private final FrameLayout spaceRing;
    private final TextView spaceSign;
    private final TextView spaceUid;
    private final TextView status;
    private SpaceQuickBar spaceQuickBar;
    private String spaceDisplayName = "";
    private ScrollView spaceDynamicScroll;
    private LinearLayout spaceDynamicRows;
    private TextView spaceDynamicStatus;
    private final ArrayList<DynamicItem> spaceDynamicItems = new ArrayList<>();
    private String spaceDynamicOffset = "";
    private boolean spaceDynamicHasMore = true;
    private boolean spaceDynamicLoading = false;
    private int spaceDynamicGeneration = 0;
    private boolean spaceShowingDynamic = false;
    private String spaceDynamicFilter = "video";
    private boolean destroyed = false;

    enum Mode {
        FOLLOWING,
        DYNAMIC,
        SPACE
    }

    interface OnOpen {
        void open(VideoItem videoItem, View view);
    }

    interface OnMessage {
        void open(long mid, String name, String face);
    }

    void setOnMessage(OnMessage value) {
        this.onMessage = value;
    }

    VideoListView(Context context, BiliExtras extras, Mode mode, long mid, final OnOpen onOpen, final Runnable onLogin) {
        super(context);
        this.spaceFollower = 0L;
        this.spaceFollowing = false;
        this.spaceFollowBusy = false;
        this.spaceFollowRequested = false;
        this.pool = Executors.newSingleThreadExecutor();
        this.main = new Handler(Looper.getMainLooper());
        this.page = 1;
        this.generation = 0;
        this.order = "pubdate";
        this.dynamicOffset = "";
        this.dynamicDone = false;
        this.loading = false;
        this.spaceHeaderShown = false;
        this.extras = extras;
        this.mode = mode;
        this.mid = mid;
        this.onOpen = onOpen;
        this.onLogin = onLogin;
        setBackgroundColor(NativeTheme.background(context));
        if (mode != Mode.SPACE) {
            LinearLayout top = new LinearLayout(context);
            top.setOrientation(1);
            top.setPadding(NativeTheme.dp(context, 20.0f), statusBar(context) + NativeTheme.dp(context, 14.0f), 0, NativeTheme.dp(context, 8.0f));
            addView(top, new FrameLayout.LayoutParams(-1, -2));
            TextView title = new TextView(context);
            title.setText(mode == Mode.FOLLOWING ? "关注" : "动态");
            title.setTextColor(NativeTheme.foreground(context));
            title.setTextSize(2, 20.0f);
            title.setTypeface(NativeTheme.titleTypeface());
            top.addView(title);
        }
        if (mode == Mode.SPACE) {
            setClipChildren(false);
            this.spaceHeader = new FrameLayout(context);
            this.spaceHeader.setBackground(NativeTheme.ownerGlassBase(context, 0L, NativeTheme.dp(context, 28.0f)));
            this.spaceHeader.setClipToOutline(true);
            this.spaceHeader.setElevation(NativeTheme.dp(context, 8.0f));
            FrameLayout.LayoutParams headerParams = new FrameLayout.LayoutParams(
                -1, statusBar(context) + NativeTheme.dp(context, 112.0f));
            this.spaceHeader.setVisibility(8);
            addView(this.spaceHeader, headerParams);

            this.spaceAmbient = new OwnerGlassBackdropView(context);
            this.spaceHeader.addView(this.spaceAmbient, new FrameLayout.LayoutParams(-1, -1));

            this.spaceBackdropBlur = new FrostedBackdropView(context);
            this.spaceBackdropBlur.setClickable(false);
            this.spaceBackdropBlur.setFocusable(false);
            this.spaceBackdropBlur.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            this.spaceBackdropBlur.setBlurRadiusDp(48.0f);
            this.spaceBackdropBlur.setFrameIntervalMs(33L);
            this.spaceBackdropBlur.setGpuBlurEnabled(false);
            this.spaceBackdropBlur.setFadeBottom(false);
            this.spaceBackdropBlur.setTint(NativeTheme.isDark(context) ? 0x40000000 : 0x40FFFFFF);
            this.spaceBackdropBlur.setSource(this.spaceAmbient);
            this.spaceHeader.addView(this.spaceBackdropBlur, new FrameLayout.LayoutParams(-1, -1));

            this.spaceGlassTint = new View(context);
            this.spaceGlassTint.setClickable(false);
            this.spaceGlassTint.setFocusable(false);
            this.spaceGlassTint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            this.spaceGlassTint.setBackground(NativeTheme.ownerGlassTint(context, 0L));
            this.spaceHeader.addView(this.spaceGlassTint, new FrameLayout.LayoutParams(-1, -1));

            LinearLayout headerBody = new LinearLayout(context);
            headerBody.setOrientation(LinearLayout.VERTICAL);
            FrameLayout.LayoutParams headerBodyParams = new FrameLayout.LayoutParams(-1, -2);
            headerBodyParams.leftMargin = NativeTheme.dp(context, 16.0f);
            headerBodyParams.rightMargin = NativeTheme.dp(context, 16.0f);
            headerBodyParams.topMargin = statusBar(context) + NativeTheme.dp(context, 9.0f);
            this.spaceHeader.addView(headerBody, headerBodyParams);

            FrameLayout topRow = new FrameLayout(context);
            headerBody.addView(topRow, new LinearLayout.LayoutParams(-1, NativeTheme.dp(context, 84.0f)));

            this.spaceRing = new FrameLayout(context);
            GradientDrawable ringBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                NativeTheme.ownerRingColors(context, 0L));
            ringBg.setShape(GradientDrawable.OVAL);
            ringBg.setStroke(Math.max(1, NativeTheme.dp(context, 1.5f)),
                NativeTheme.isDark(context) ? 0x55FFFFFF : 0xB3FFFFFF);
            this.spaceRing.setBackground(ringBg);
            this.spaceRing.setElevation(NativeTheme.dp(context, 2.0f));
            FrameLayout.LayoutParams ringParams = new FrameLayout.LayoutParams(
                NativeTheme.dp(context, 70.0f), NativeTheme.dp(context, 70.0f));
            ringParams.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            topRow.addView(this.spaceRing, ringParams);

            this.spaceAvatar = new ImageView(context);
            this.spaceAvatar.setBackground(NativeTheme.circle(NativeTheme.tertiary(context)));
            this.spaceAvatar.setClipToOutline(true);
            FrameLayout.LayoutParams avatarParams = new FrameLayout.LayoutParams(
                NativeTheme.dp(context, 58.0f), NativeTheme.dp(context, 58.0f));
            avatarParams.gravity = Gravity.CENTER;
            this.spaceRing.addView(this.spaceAvatar, avatarParams);

            LinearLayout info = new LinearLayout(context);
            info.setOrientation(LinearLayout.VERTICAL);
            FrameLayout.LayoutParams infoParams = new FrameLayout.LayoutParams(-1, -2);
            infoParams.leftMargin = NativeTheme.dp(context, 82.0f);
            infoParams.rightMargin = NativeTheme.dp(context, 94.0f);
            infoParams.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            topRow.addView(info, infoParams);

            this.spaceName = new TextView(context);
            this.spaceName.setTextColor(NativeTheme.foreground(context));
            this.spaceName.setTextSize(2, 19.0f);
            this.spaceName.setTypeface(NativeTheme.boldTypeface());
            this.spaceName.setSingleLine(true);
            this.spaceName.setEllipsize(TextUtils.TruncateAt.END);
            this.spaceName.setShadowLayer(NativeTheme.dp(context, 3.0f), 0.0f,
                NativeTheme.dp(context, 1.0f),
                NativeTheme.isDark(context) ? 0x80000000 : 0x26000000);
            info.addView(this.spaceName, new LinearLayout.LayoutParams(-1, -2));

            LinearLayout metaRow = new LinearLayout(context);
            metaRow.setOrientation(LinearLayout.HORIZONTAL);
            metaRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(-1, -2);
            metaParams.topMargin = NativeTheme.dp(context, 4.0f);
            info.addView(metaRow, metaParams);

            this.spaceUid = new TextView(context);
            this.spaceUid.setTextColor(NativeTheme.secondary(context));
            this.spaceUid.setTextSize(2, 10.0f);
            this.spaceUid.setTypeface(NativeTheme.numberTypeface());
            this.spaceUid.setSingleLine(true);
            metaRow.addView(this.spaceUid, new LinearLayout.LayoutParams(-2, -2));

            this.spaceFans = new TextView(context);
            this.spaceFans.setTextColor(NativeTheme.foreground(context));
            this.spaceFans.setTextSize(2, 10.0f);
            this.spaceFans.setTypeface(NativeTheme.bodyTypeface());
            this.spaceFans.setSingleLine(true);
            this.spaceFans.setGravity(Gravity.CENTER);
            this.spaceFans.setPadding(NativeTheme.dp(context, 8.0f), NativeTheme.dp(context, 2.0f),
                NativeTheme.dp(context, 8.0f), NativeTheme.dp(context, 2.0f));
            GradientDrawable fansBg = NativeTheme.rounded(
                NativeTheme.isDark(context) ? 0x2EFFFFFF : 0x73FFFFFF, NativeTheme.dp(context, 11.0f));
            fansBg.setStroke(Math.max(1, NativeTheme.dp(context, 0.6f)),
                NativeTheme.isDark(context) ? 0x3DFFFFFF : 0x80FFFFFF);
            this.spaceFans.setBackground(fansBg);
            LinearLayout.LayoutParams fansParams = new LinearLayout.LayoutParams(-2, -2);
            fansParams.leftMargin = NativeTheme.dp(context, 8.0f);
            metaRow.addView(this.spaceFans, fansParams);

            this.spaceSign = new TextView(context);
            this.spaceSign.setTextColor(NativeTheme.secondary(context));
            this.spaceSign.setTextSize(2, 11.0f);
            this.spaceSign.setTypeface(NativeTheme.bodyTypeface());
            this.spaceSign.setSingleLine(true);
            this.spaceSign.setMaxLines(1);
            this.spaceSign.setEllipsize(TextUtils.TruncateAt.END);
            this.spaceSign.setLineSpacing(NativeTheme.dp(context, 1.0f), 1.05f);
            LinearLayout.LayoutParams signParams = new LinearLayout.LayoutParams(-1, -2);
            signParams.topMargin = NativeTheme.dp(context, 4.0f);
            info.addView(this.spaceSign, signParams);

            // 私信 / 关注 stack vertically on the right, filling the full card height.
            LinearLayout spaceActions = new LinearLayout(context);
            spaceActions.setOrientation(LinearLayout.VERTICAL);
            spaceActions.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout.LayoutParams actionsParams = new FrameLayout.LayoutParams(
                NativeTheme.dp(context, 84.0f), -1);
            actionsParams.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            topRow.addView(spaceActions, actionsParams);

            this.spaceMessage = new TextView(context);
            this.spaceMessage.setText("私信");
            this.spaceMessage.setTextSize(2, 12.5f);
            this.spaceMessage.setTypeface(NativeTheme.titleTypeface());
            this.spaceMessage.setGravity(Gravity.CENTER);
            this.spaceMessage.setIncludeFontPadding(false);
            this.spaceMessage.setSingleLine(true);
            this.spaceMessage.setTextColor(NativeTheme.foreground(context));
            GradientDrawable messageBg = NativeTheme.rounded(
                NativeTheme.isDark(context) ? 0x2EFFFFFF : 0x66FFFFFF, NativeTheme.dp(context, 19.0f));
            messageBg.setStroke(Math.max(1, NativeTheme.dp(context, 0.8f)),
                NativeTheme.isDark(context) ? 0x47FFFFFF : 0x8CFFFFFF);
            this.spaceMessage.setBackground(messageBg);
            this.spaceMessage.setOnClickListener(new View.OnClickListener() {
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    Haptics.tap(view);
                    if (VideoListView.this.onMessage != null) {
                        String name = VideoListView.this.spaceName == null ? "" : VideoListView.this.spaceName.getText().toString();
                        VideoListView.this.onMessage.open(VideoListView.this.mid, name, VideoListView.this.spaceFaceUrl);
                    }
                }
            });

            this.spaceFollow = new TextView(context);
            this.spaceFollow.setTextSize(2, 12.5f);
            this.spaceFollow.setTypeface(NativeTheme.titleTypeface());
            this.spaceFollow.setGravity(Gravity.CENTER);
            this.spaceFollow.setIncludeFontPadding(false);
            this.spaceFollow.setSingleLine(true);
            this.spaceFollow.setOnClickListener(new View.OnClickListener() {
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    VideoListView.this.toggleSpaceFollow();
                }
            });

            LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(-1, 0, 1.0f);
            messageParams.bottomMargin = NativeTheme.dp(context, 7.0f);
            spaceActions.addView(this.spaceMessage, messageParams);
            spaceActions.addView(this.spaceFollow, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            updateSpaceFollowStyle();
        } else {
            this.spaceHeader = null;
            this.spaceRing = null;
            this.spaceAvatar = null;
            this.spaceName = null;
            this.spaceUid = null;
            this.spaceSign = null;
            this.spaceFans = null;
            this.spaceFollow = null;
            this.spaceMessage = null;
        }
        this.list = new RecyclerView(context);
        this.list.setLayoutManager(new LinearLayoutManager(context));
        this.list.setClipToPadding(false);
        this.list.setPadding(NativeTheme.dp(context, 10.0f), 0, NativeTheme.dp(context, 10.0f), NativeTheme.dp(context, 24.0f));
        this.adapter = new VideoRowAdapter(context, new VideoRowAdapter.OnClick() {
        final VideoListView f$0 = VideoListView.this; // from class: com.biibiagent.app.VideoListView$$ExternalSyntheticLambda2
            @Override // com.biibiagent.app.VideoRowAdapter.OnClick
            public final void onClick(VideoItem videoItem, View view) {
                VideoListView.lambda$new$1(onOpen, videoItem, view);
            }
        });
        this.list.setAdapter(this.adapter);
        this.list.addOnScrollListener(new RecyclerView.OnScrollListener() {
        final VideoListView f$0 = VideoListView.this; // from class: com.biibiagent.app.VideoListView.1
            @Override // androidx.recyclerview.widget.RecyclerView.OnScrollListener
            public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
                if (!recyclerView.canScrollVertically(1)) {
                    VideoListView.this.load();
                }
            }
        });
        this.listParams = new FrameLayout.LayoutParams(-1, -1);
        // SPACE lets the list run under the top owner sheet; the gap lives in list padding.
        this.listParams.topMargin = mode == Mode.SPACE ? 0 : statusBar(context) + NativeTheme.dp(context, 76.0f);
        addView(this.list, this.listParams);
        this.status = new TextView(context);
        this.status.setTextColor(NativeTheme.secondary(context));
        this.status.setTextSize(2, 11.0f);
        this.status.setGravity(17);
        this.status.setVisibility(8);
        this.status.setOnClickListener(new View.OnClickListener() {
        final VideoListView f$0 = VideoListView.this; // from class: com.biibiagent.app.VideoListView$$ExternalSyntheticLambda3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                VideoListView.lambda$new$2(onLogin, view);
            }
        });
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(-2, -2);
        statusParams.gravity = 17;
        addView(this.status, statusParams);
        if (mode == Mode.SPACE) {
            int side = NativeTheme.dp(context, 10.0f);
            int topGap = statusBar(context) + NativeTheme.dp(context, 112.0f);
            int peek = SpaceQuickBar.peekHeightPx(context);
            this.list.setPadding(side, topGap, side, peek + NativeTheme.dp(context, 16.0f));
            setupSpaceDynamicFeed(context, topGap, peek);
            setupSpaceQuickBar(context);
            this.spaceHeader.bringToFront();
        }
        load();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(View v) {
        toggleSpaceFollow();
    }

    static /* synthetic */ void lambda$new$1(OnOpen onOpen, VideoItem item, View source) {
        if (onOpen != null) {
            onOpen.open(item, source);
        }
    }

    static /* synthetic */ void lambda$new$2(Runnable onLogin, View v) {
        if (onLogin != null) {
            onLogin.run();
        }
    }

    /** Glass segmented switcher at the bottom of the UP hero card. */
    private void buildSortDock() {
        Context context = getContext();
        this.sortTabsWrap = new FrameLayout(context);
        GradientDrawable wrapBg = NativeTheme.rounded(
            NativeTheme.isDark(context) ? 0x2EFFFFFF : 0x52FFFFFF, NativeTheme.dp(context, 22.0f));
        wrapBg.setStroke(Math.max(1, NativeTheme.dp(context, 0.8f)),
            NativeTheme.isDark(context) ? 0x3DFFFFFF : 0x80FFFFFF);
        this.sortTabsWrap.setBackground(wrapBg);
        this.sortTabsWrap.setPadding(NativeTheme.dp(context, 3.0f), NativeTheme.dp(context, 3.0f),
            NativeTheme.dp(context, 3.0f), NativeTheme.dp(context, 3.0f));
        this.sortIndicator = new View(context);
        GradientDrawable indicatorBg = NativeTheme.rounded(
            NativeTheme.tabPill(context), NativeTheme.dp(context, 19.0f));
        indicatorBg.setStroke(Math.max(1, NativeTheme.dp(context, 0.7f)),
            NativeTheme.tabPillStroke(context));
        this.sortIndicator.setBackground(indicatorBg);
        this.sortTabsWrap.addView(this.sortIndicator,
            new FrameLayout.LayoutParams(0, NativeTheme.dp(context, 38.0f), Gravity.TOP | Gravity.START));
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        this.latestSort = sortButton("新发布");
        this.playSort = sortButton("播放量");
        this.latestSort.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Haptics.tap(view);
                setOrder("pubdate");
            }
        });
        this.playSort.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Haptics.tap(view);
                setOrder("click");
            }
        });
        LinearLayout.LayoutParams first = new LinearLayout.LayoutParams(0, NativeTheme.dp(context, 38.0f), 1.0f);
        first.leftMargin = NativeTheme.dp(context, 2.0f);
        first.rightMargin = NativeTheme.dp(context, 2.0f);
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, NativeTheme.dp(context, 38.0f), 1.0f);
        second.leftMargin = NativeTheme.dp(context, 2.0f);
        second.rightMargin = NativeTheme.dp(context, 2.0f);
        row.addView(this.latestSort, first);
        row.addView(this.playSort, second);
        this.sortTabsWrap.addView(row, new FrameLayout.LayoutParams(-1, NativeTheme.dp(context, 38.0f)));
        this.sortTabsWrap.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if ((right - left) != (oldRight - oldLeft)) positionSortIndicator(false);
            }
        });
        FrameLayout.LayoutParams wrapParams = new FrameLayout.LayoutParams(-1, NativeTheme.dp(context, 44.0f));
        wrapParams.gravity = Gravity.BOTTOM;
        wrapParams.leftMargin = NativeTheme.dp(context, 16.0f);
        wrapParams.rightMargin = NativeTheme.dp(context, 16.0f);
        wrapParams.bottomMargin = NativeTheme.dp(context, 12.0f);
        this.spaceHeader.addView(this.sortTabsWrap, wrapParams);
        updateSortButtons(false);
    }

    private TextView sortButton(String label) {
        TextView button = new TextView(getContext());
        button.setText(label);
        button.setTextSize(2, 13.5f);
        button.setTypeface(NativeTheme.titleTypeface());
        button.setGravity(17);
        button.setSingleLine(true);
        button.setIncludeFontPadding(false);
        button.setClickable(true);
        button.setFocusable(true);
        button.setBackground(null);
        return button;
    }

    private int sortBlend(int from, int to, float t) {
        Integer blended = (Integer) this.argbEvaluator.evaluate(Math.max(0f, Math.min(1f, t)), from, to);
        return blended == null ? to : blended;
    }

    private void positionSortIndicator(boolean animate) {
        if (this.sortTabsWrap == null || this.sortIndicator == null) return;
        TextView selected = "click".equals(this.order) ? this.playSort : this.latestSort;
        if (selected == null || selected.getWidth() <= 0) return;
        FrameLayout.LayoutParams lp = this.sortIndicator.getLayoutParams() instanceof FrameLayout.LayoutParams
            ? (FrameLayout.LayoutParams) this.sortIndicator.getLayoutParams()
            : new FrameLayout.LayoutParams(selected.getWidth(), selected.getHeight(), Gravity.TOP | Gravity.START);
        lp.width = selected.getWidth();
        lp.height = selected.getHeight();
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = 0;
        this.sortIndicator.setLayoutParams(lp);
        float targetX = selected.getLeft();
        this.sortIndicator.animate().cancel();
        if (animate) {
            this.sortIndicator.animate().translationX(targetX)
                .setDuration(230L).setInterpolator(DrawerMotion.easeOut()).start();
        } else {
            this.sortIndicator.setTranslationX(targetX);
        }
    }

    private void updateSortButtons() {
        updateSortButtons(true);
    }

    private void updateSortButtons(boolean allowAnimate) {
        if (this.latestSort == null || this.playSort == null) {
            return;
        }
        int index = "click".equals(this.order) ? 1 : 0;
        int latestTarget = index == 0 ? NativeTheme.tabSelected(getContext()) : NativeTheme.tabUnselected(getContext());
        int playTarget = index == 1 ? NativeTheme.tabSelected(getContext()) : NativeTheme.tabUnselected(getContext());
        this.latestSort.setTypeface(index == 0 ? NativeTheme.titleTypeface() : NativeTheme.bodyTypeface());
        this.playSort.setTypeface(index == 1 ? NativeTheme.titleTypeface() : NativeTheme.bodyTypeface());
        if (this.sortAnimator != null) {
            this.sortAnimator.cancel();
            this.sortAnimator = null;
        }
        boolean changed = this.shownSortIndex != -1 && this.shownSortIndex != index;
        this.shownSortIndex = index;
        if (!allowAnimate || !changed) {
            this.latestSort.setTextColor(latestTarget);
            this.playSort.setTextColor(playTarget);
            if (this.sortTabsWrap != null && this.sortTabsWrap.getWidth() > 0) positionSortIndicator(false);
            return;
        }
        final int latestFrom = this.latestSort.getCurrentTextColor();
        final int playFrom = this.playSort.getCurrentTextColor();
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(220L);
        animator.setInterpolator(DrawerMotion.easeOut());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = ((Float) animation.getAnimatedValue()).floatValue();
                latestSort.setTextColor(sortBlend(latestFrom, latestTarget, t));
                playSort.setTextColor(sortBlend(playFrom, playTarget, t));
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (sortAnimator == animation) sortAnimator = null;
                if (cancelled) return;
                latestSort.setTextColor(latestTarget);
                playSort.setTextColor(playTarget);
            }
        });
        this.sortAnimator = animator;
        animator.start();
        positionSortIndicator(true);
    }

    private void setOrder(final String next) {
        if (next.equals(this.order)) {
            return;
        }
        final boolean forward = "click".equals(next);
        this.order = next;
        updateSpaceQuickBar();
        this.generation++;
        final int expectedGeneration = this.generation;
        this.loading = false;
        this.page = 1;
        this.status.setVisibility(8);
        updateSortButtons();
        performHapticFeedback(4);
        final float shift = NativeTheme.dp(getContext(), 14.0f) * (forward ? 1f : -1f);
        this.list.animate().cancel();
        this.list.animate().alpha(0f).translationX(-shift).setDuration(110L)
            .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
            .withEndAction(new Runnable() {
                @Override
                public void run() {
                    if (expectedGeneration != generation) return;
                    adapter.setItems(new ArrayList());
                    list.scrollToPosition(0);
                    list.setTranslationX(shift);
                    load();
                }
            }).start();
    }

    private void setupSpaceQuickBar(Context context) {
        SpaceQuickBar bar = new SpaceQuickBar(context);
        this.spaceQuickBar = bar;
        addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        bar.setListener(new SpaceQuickBar.Listener() {
            @Override // com.biibiagent.app.SpaceQuickBar.Listener
            public void onSelectContent(boolean dynamic) {
                if (dynamic) {
                    showSpaceDynamics();
                } else {
                    showSpaceVideos();
                }
            }

            @Override // com.biibiagent.app.SpaceQuickBar.Listener
            public void onSelectSort(String nextOrder) {
                if (VideoListView.this.mode == Mode.SPACE && !VideoListView.this.spaceShowingDynamic) {
                    VideoListView.this.setOrder(nextOrder);
                }
            }

            @Override // com.biibiagent.app.SpaceQuickBar.Listener
            public void onSelectDynamicFilter(String filter) {
                if (VideoListView.this.mode == Mode.SPACE && VideoListView.this.spaceShowingDynamic) {
                    VideoListView.this.setSpaceDynamicFilter(filter);
                }
            }

            @Override // com.biibiagent.app.SpaceQuickBar.Listener
            public void onOpenAi() {
                if (VideoListView.this.destroyed) return;
                if (VideoListView.this.getContext() instanceof MainActivity) {
                    ((MainActivity) VideoListView.this.getContext()).openSpaceAi(
                        VideoListView.this, VideoListView.this.mid, VideoListView.this.spaceDisplayName);
                }
            }
        });
        updateSpaceQuickBar();
    }

    private void updateSpaceQuickBar() {
        if (this.spaceQuickBar != null) {
            this.spaceQuickBar.setState(this.spaceShowingDynamic, this.order, this.spaceDynamicFilter);
        }
    }

    void setSpaceQuickBarHidden(boolean hidden) {
        if (this.spaceQuickBar == null) return;
        this.spaceQuickBar.animate().cancel();
        this.spaceQuickBar.setAlpha(1.0f);
        this.spaceQuickBar.setVisibility(hidden ? GONE : VISIBLE);
    }

    void showSpaceQuickBar() {
        setSpaceQuickBarHidden(false);
    }

    String spaceDisplayName() {
        return this.spaceDisplayName == null || this.spaceDisplayName.isEmpty() ? "UP 主" : this.spaceDisplayName;
    }

    private String shortSpaceVideoTitle() {
        VideoItem latest = this.adapter == null ? null : this.adapter.itemAt(0);
        String title = latest == null || latest.title == null ? "" : latest.title.trim();
        if (title.isEmpty()) return "";
        if (title.length() > 14) return title.substring(0, 14).trim() + "…";
        return title;
    }

    /** Suggested UP AI questions, adapted to the videos and dynamics this page has loaded. */
    String[] spaceAiPrompts() {
        String name = spaceDisplayName();
        ArrayList<String> prompts = new ArrayList<>();
        String latestTitle = shortSpaceVideoTitle();
        if (!latestTitle.isEmpty()) {
            prompts.add("总结《" + latestTitle + "》讲了什么");
        } else {
            prompts.add("总结一下" + name + "最近在做什么");
        }
        prompts.add("按主题给 " + name + " 的投稿分个类");
        if (this.adapter != null && this.adapter.getItemCount() >= 2) {
            prompts.add("从 " + name + " 的投稿里推荐 3 个值得补的");
        } else {
            prompts.add("结合最近动态，推荐 3 个值得看的视频");
        }
        if (!this.spaceDynamicItems.isEmpty()) {
            prompts.add("TA 最新一条动态在聊什么");
        } else {
            prompts.add("帮我给 " + name + " 写一条礼貌的合作私信");
        }
        return prompts.toArray(new String[0]);
    }

    String spaceAiHint() {
        String latestTitle = shortSpaceVideoTitle();
        if (!latestTitle.isEmpty()) {
            return "例如：总结《" + latestTitle + "》的重点…";
        }
        return "例如：总结一下" + spaceDisplayName() + "最近在做什么…";
    }

    /** Turn-scoped system context for AI chats opened from this UP's page. */
    String spaceAiContext() {
        String name = spaceDisplayName();
        StringBuilder sb = new StringBuilder();
        sb.append("当前页面是 B 站 UP 主「").append(name).append("」的主页（mid=").append(this.mid).append("）");
        if (this.spaceFollower > 0L) sb.append("，粉丝数 ").append(this.spaceFollower);
        sb.append("。用户说“TA / 他 / 这个 UP 主”时都指这位 UP 主。");
        ArrayList<String> titles = new ArrayList<>();
        if (this.adapter != null) {
            for (int i = 0; i < Math.min(3, this.adapter.getItemCount()); i += 1) {
                VideoItem video = this.adapter.itemAt(i);
                if (video == null || video.title == null || video.title.trim().isEmpty()) continue;
                titles.add("《" + video.title.trim() + "》");
            }
        }
        if (!titles.isEmpty()) {
            sb.append("主页已加载的近期投稿：").append(TextUtils.join("、", titles)).append("。");
        }
        ArrayList<String> dynamicSnippets = new ArrayList<>();
        for (int i = 0; i < this.spaceDynamicItems.size() && dynamicSnippets.size() < 2; i += 1) {
            DynamicItem item = this.spaceDynamicItems.get(i);
            if (item == null) continue;
            String snippet = item.text == null ? "" : item.text.replace('\n', ' ').trim();
            if (snippet.isEmpty() && item.video != null && item.video.title != null) {
                snippet = "分享了视频《" + item.video.title + "》";
            }
            if (snippet.isEmpty()) continue;
            if (snippet.length() > 42) snippet = snippet.substring(0, 42) + "…";
            dynamicSnippets.add(snippet);
        }
        if (!dynamicSnippets.isEmpty()) {
            sb.append("主页已加载的最新动态：").append(TextUtils.join("；", dynamicSnippets)).append("。");
        }
        sb.append("回答时优先调用工具核实 TA 的真实数据：up_info(mid=").append(this.mid)
            .append(")、up_videos(mid=").append(this.mid)
            .append(")、dynamic(mid=").append(this.mid)
            .append(")；需要看视频内容时用 open_video / 视频分析工具；用户明确要求关注、收藏或发私信时再用 follow / favorite / dm_send 等操作工具。不要编造数据。");
        return sb.toString();
    }

    private void setupSpaceDynamicFeed(Context context, int topGap, int peek) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setPadding(NativeTheme.dp(context, 8.0f), topGap,
                NativeTheme.dp(context, 8.0f), peek + NativeTheme.dp(context, 14.0f));
        LinearLayout rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, new FrameLayout.LayoutParams(-1, -2));
        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override // android.view.View.OnScrollChangeListener
            public void onScrollChange(View view, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                if (!VideoListView.this.spaceShowingDynamic || VideoListView.this.spaceDynamicLoading
                    || !VideoListView.this.spaceDynamicHasMore) {
                    return;
                }
                View child = scroll.getChildAt(0);
                if (child != null && scrollY + scroll.getHeight() >= child.getHeight() - NativeTheme.dp(getContext(), 320.0f)) {
                    loadSpaceDynamicPage();
                }
            }
        });
        this.spaceDynamicScroll = scroll;
        this.spaceDynamicRows = rows;
        scroll.setVisibility(GONE);
        addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        TextView state = new TextView(context);
        state.setTextColor(NativeTheme.secondary(context));
        state.setTextSize(2, 11.5f);
        state.setGravity(Gravity.CENTER);
        state.setVisibility(GONE);
        addView(state, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        this.spaceDynamicStatus = state;
    }

    private void showSpaceDynamics() {
        if (this.spaceShowingDynamic || this.spaceDynamicScroll == null) return;
        this.spaceShowingDynamic = true;
        this.list.setVisibility(GONE);
        this.status.setVisibility(GONE);
        this.spaceDynamicScroll.setVisibility(VISIBLE);
        updateSpaceQuickBar();
        if (this.spaceDynamicItems.isEmpty() && !this.spaceDynamicLoading) {
            loadSpaceDynamicPage();
        } else {
            updateSpaceDynamicState();
            ensureSpaceDynamicPageFills();
        }
    }

    private void setSpaceDynamicFilter(String filter) {
        String next = "image".equals(filter) ? "image" : "video";
        if (next.equals(this.spaceDynamicFilter)) return;
        this.spaceDynamicFilter = next;
        updateSpaceQuickBar();
        rebuildSpaceDynamicRows();
        updateSpaceDynamicState();
        ensureSpaceDynamicPageFills();
        if (this.spaceDynamicScroll != null) this.spaceDynamicScroll.scrollTo(0, 0);
    }

    private void ensureSpaceDynamicPageFills() {
        if (!this.spaceShowingDynamic || this.spaceDynamicLoading || !this.spaceDynamicHasMore) return;
        if (this.spaceDynamicRows != null && this.spaceDynamicRows.getChildCount() > 0) return;
        loadSpaceDynamicPage();
    }

    private static boolean spaceDynamicIsVideo(DynamicItem item) {
        if (item == null) return false;
        if (item.video != null) return true;
        return item.shared != null && item.shared.video != null;
    }

    private boolean matchesSpaceDynamicFilter(DynamicItem item) {
        boolean video = spaceDynamicIsVideo(item);
        return "video".equals(this.spaceDynamicFilter) ? video : !video;
    }

    private void rebuildSpaceDynamicRows() {
        if (this.spaceDynamicRows == null) return;
        this.spaceDynamicRows.removeAllViews();
        for (int i = 0; i < this.spaceDynamicItems.size(); i += 1) {
            DynamicItem item = this.spaceDynamicItems.get(i);
            if (matchesSpaceDynamicFilter(item)) appendSpaceDynamicRow(item);
        }
    }

    private void showSpaceVideos() {
        if (!this.spaceShowingDynamic) return;
        this.spaceShowingDynamic = false;
        if (this.spaceDynamicScroll != null) this.spaceDynamicScroll.setVisibility(GONE);
        if (this.spaceDynamicStatus != null) this.spaceDynamicStatus.setVisibility(GONE);
        this.list.setVisibility(VISIBLE);
        updateSpaceQuickBar();
        if (this.adapter.getItemCount() == 0 && !this.loading) {
            load();
        }
    }

    private void updateSpaceDynamicState() {
        if (this.spaceDynamicStatus == null) return;
        if (this.spaceDynamicItems.isEmpty()) {
            this.spaceDynamicStatus.setText("TA 还没有发布动态");
            this.spaceDynamicStatus.setVisibility(VISIBLE);
        } else if (this.spaceDynamicRows != null && this.spaceDynamicRows.getChildCount() == 0
                && !this.spaceDynamicLoading && !this.spaceDynamicHasMore) {
            this.spaceDynamicStatus.setText("video".equals(this.spaceDynamicFilter) ? "没有视频动态" : "没有图文动态");
            this.spaceDynamicStatus.setVisibility(VISIBLE);
        } else {
            this.spaceDynamicStatus.setVisibility(GONE);
        }
    }

    private void showSpaceDynamicState(String message) {
        if (this.spaceDynamicStatus == null) return;
        this.spaceDynamicStatus.setText(message == null ? "" : message);
        this.spaceDynamicStatus.setVisibility(VISIBLE);
    }

    private void appendSpaceDynamicRow(DynamicItem item) {
        if (item == null || this.spaceDynamicRows == null) return;
        DynamicPostRow row = new DynamicPostRow(getContext(), new DynamicPostRow.OnOpen() {
            @Override // com.biibiagent.app.DynamicPostRow.OnOpen
            public void open(DynamicItem dynamicItem, View source) {
                if (dynamicItem != null && dynamicItem.video != null && VideoListView.this.onOpen != null) {
                    VideoListView.this.onOpen.open(dynamicItem.video, source);
                }
            }
        }, new DynamicPostRow.OnVideo() {
            @Override // com.biibiagent.app.DynamicPostRow.OnVideo
            public void open(VideoItem videoItem, View source) {
                if (videoItem != null && VideoListView.this.onOpen != null) {
                    VideoListView.this.onOpen.open(videoItem, source);
                }
            }
        }, new DynamicPostRow.OnProfile() {
            @Override // com.biibiagent.app.DynamicPostRow.OnProfile
            public void open(long targetMid) {
            }
        }, new DynamicPostRow.OnArticle() {
            @Override // com.biibiagent.app.DynamicPostRow.OnArticle
            public void open(long articleId, String title) {
            }
        }, new DynamicPostRow.OnLink() {
            @Override // com.biibiagent.app.DynamicPostRow.OnLink
            public void open(String url, String title) {
            }
        });
        row.bind(item, true);
        this.spaceDynamicRows.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void loadSpaceDynamicPage() {
        if (this.destroyed || this.spaceDynamicLoading || !this.spaceDynamicHasMore || this.extras == null) {
            return;
        }
        this.spaceDynamicLoading = true;
        final int token = this.spaceDynamicGeneration;
        final String requestOffset = this.spaceDynamicOffset;
        if (this.spaceDynamicItems.isEmpty()) {
            showSpaceDynamicState("正在加载动态…");
        }
        try {
            this.pool.execute(new Runnable() {
                @Override // java.lang.Runnable
                public void run() {
                    JSONObject result = null;
                    try {
                        result = VideoListView.this.extras.spaceDynamic(VideoListView.this.mid, requestOffset);
                    } catch (Throwable ignored) {
                    }
                    final JSONObject value = result;
                    VideoListView.this.main.post(new Runnable() {
                        @Override // java.lang.Runnable
                        public void run() {
                            if (VideoListView.this.destroyed || token != VideoListView.this.spaceDynamicGeneration) {
                                return;
                            }
                            VideoListView.this.spaceDynamicLoading = false;
                            if (value == null || !value.optBoolean("ok", false)) {
                                if (VideoListView.this.spaceDynamicItems.isEmpty()) {
                                    showSpaceDynamicState(value != null ? value.optString("error", "动态加载失败") : "动态加载失败");
                                } else {
                                    VideoListView.this.spaceDynamicHasMore = false;
                                }
                                return;
                            }
                            JSONArray array = value.optJSONArray("items");
                            if (array != null) {
                                for (int i = 0; i < array.length(); i += 1) {
                                    JSONObject row = array.optJSONObject(i);
                                    if (row == null) continue;
                                    DynamicItem item = DynamicItem.from(row);
                                    VideoListView.this.spaceDynamicItems.add(item);
                                    if (matchesSpaceDynamicFilter(item)) appendSpaceDynamicRow(item);
                                }
                            }
                            String nextOffset = value.optString("offset", "");
                            boolean more = value.optBoolean("hasMore", false);
                            if (more && !nextOffset.isEmpty() && !nextOffset.equals(requestOffset)) {
                                VideoListView.this.spaceDynamicOffset = nextOffset;
                                VideoListView.this.spaceDynamicHasMore = true;
                            } else {
                                VideoListView.this.spaceDynamicHasMore = false;
                            }
                            updateSpaceDynamicState();
                            if (VideoListView.this.spaceShowingDynamic && VideoListView.this.spaceDynamicHasMore
                                && !VideoListView.this.spaceDynamicItems.isEmpty() && VideoListView.this.spaceDynamicScroll != null) {
                                View child = VideoListView.this.spaceDynamicScroll.getChildAt(0);
                                if (child != null && child.getHeight() <= VideoListView.this.spaceDynamicScroll.getHeight()) {
                                    VideoListView.this.main.postDelayed(new Runnable() {
                                        @Override // java.lang.Runnable
                                        public void run() {
                                            loadSpaceDynamicPage();
                                        }
                                    }, 80L);
                                }
                            }
                        }
                    });
                }
            });
        } catch (Throwable error) {
            this.spaceDynamicLoading = false;
            showSpaceDynamicState("动态加载失败");
        }
    }

    private static int statusBar(Context context) {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : NativeTheme.dp(context, 24.0f);
    }

    private static int navigationBar(Context context) {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        if (id > 0) {
            return context.getResources().getDimensionPixelSize(id);
        }
        return 0;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void load() {
        if (this.loading) {
            return;
        }
        if (this.mode == Mode.DYNAMIC && this.dynamicDone) {
            return;
        }
        this.loading = true;
        if (this.adapter.getItemCount() == 0) {
            this.status.setText("正在加载…");
            this.status.setVisibility(0);
        }
        final int request = this.page;
        final int requestGeneration = this.generation;
        final String requestDynamicOffset = this.dynamicOffset;
        final String requestOrder = this.order;
        this.pool.execute(new Runnable() {
        final VideoListView f$0 = VideoListView.this; // from class: com.biibiagent.app.VideoListView$$ExternalSyntheticLambda10
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$load$6(requestDynamicOffset, request, requestOrder, requestGeneration);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$load$6(String requestDynamicOffset, int request, String requestOrder, final int requestGeneration) {
        JSONObject result;
        if (this.mode == Mode.DYNAMIC) {
            result = this.extras.dynamicFeed(requestDynamicOffset, "");
        } else {
            result = this.mode == Mode.SPACE ? this.extras.space(this.mid, request, requestOrder) : this.extras.following(request);
        }
        final JSONObject value = result;
        this.main.post(new Runnable() {
        final VideoListView f$0 = VideoListView.this; // from class: com.biibiagent.app.VideoListView$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$load$5(requestGeneration, value);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$load$5(int requestGeneration, JSONObject value) {
        if (requestGeneration != this.generation) {
            return;
        }
        this.loading = false;
        if (value == null || !value.optBoolean("ok", false)) {
            if (this.adapter.getItemCount() == 0) {
                this.status.setText(value != null ? value.optString("error", "加载失败") : "加载失败");
                this.status.setVisibility(0);
                this.list.animate().cancel();
                this.list.setAlpha(1f);
                this.list.setTranslationX(0f);
                return;
            }
            return;
        }
        ArrayList<VideoItem> rows = new ArrayList<>();
        JSONArray array = value.optJSONArray("items");
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.optJSONObject(i);
                if (row != null) {
                    rows.add(VideoItem.from(row));
                }
            }
        }
        if (this.mode == Mode.SPACE && !this.spaceHeaderShown) {
            updateSpaceHeader(value);
        }
        this.adapter.append(rows);
        boolean z = true;
        this.page++;
        if (this.mode == Mode.DYNAMIC) {
            String nextOffset = value.optString("offset", "");
            if (!nextOffset.isEmpty() && value.optBoolean("hasMore", false) && !nextOffset.equals(this.dynamicOffset)) {
                z = false;
            }
            this.dynamicDone = z;
            this.dynamicOffset = nextOffset;
        }
        this.status.setVisibility((rows.isEmpty() && this.adapter.getItemCount() == 0) ? 0 : 8);
        this.list.animate().cancel();
        if (this.list.getAlpha() < 0.999f || Math.abs(this.list.getTranslationX()) > 0.5f) {
            this.list.animate().alpha(1f).translationX(0f).setDuration(210L)
                .setInterpolator(DrawerMotion.easeOut()).start();
        }
    }

    private void updateSpaceHeader(JSONObject value) {
        if (this.spaceHeader == null) {
            return;
        }
        String name = value.optString("name", "");
        String face = value.optString("face", "");
        String sign = value.optString("sign", "");
        long follower = value.optLong("follower", 0L);
        if (name.isEmpty() && face.isEmpty() && sign.isEmpty() && follower <= 0) {
            return;
        }
        this.spaceFaceUrl = face;
        this.spaceFollower = follower;
        this.spaceDisplayName = name.isEmpty() ? "UP 主" : name;
        this.spaceName.setText(this.spaceDisplayName);
        this.spaceUid.setText("UID " + this.mid);
        this.spaceSign.setText(sign);
        this.spaceSign.setVisibility(sign.isEmpty() ? 8 : 0);
        if (follower > 0) {
            this.spaceFans.setText(NativeTheme.count(follower) + " 粉丝");
            this.spaceFans.setVisibility(0);
        } else {
            this.spaceFans.setVisibility(8);
        }
        if (!face.isEmpty()) {
            Glide.with(getContext()).load(face).transform(new CircleCrop()).into(this.spaceAvatar);
        }
        this.spaceHeader.setBackground(NativeTheme.ownerGlassBase(getContext(), follower, NativeTheme.dp(getContext(), 28.0f)));
        if (this.spaceAmbient != null) {
            this.spaceAmbient.setFollowers(follower);
        }
        if (this.spaceGlassTint != null) {
            this.spaceGlassTint.setBackground(NativeTheme.ownerGlassTint(getContext(), follower));
        }
        if (this.spaceRing != null) {
            GradientDrawable ring = new GradientDrawable(GradientDrawable.Orientation.TL_BR, NativeTheme.ownerRingColors(getContext(), follower));
            ring.setShape(1);
            ring.setStroke(Math.max(1, NativeTheme.dp(getContext(), 1.5f)),
                NativeTheme.isDark(getContext()) ? 0x55FFFFFF : 0xB3FFFFFF);
            this.spaceRing.setBackground(ring);
        }
        this.spaceHeader.bringToFront();
        this.spaceHeader.setVisibility(0);
        this.spaceHeaderShown = true;
        refreshSpaceFollow();
    }

    private void updateSpaceFollowStyle() {
        float f;
        if (this.spaceFollow == null) {
            return;
        }
        this.spaceFollow.setEnabled(!this.spaceFollowBusy);
        TextView textView = this.spaceFollow;
        if (this.spaceFollowBusy) {
            f = 0.55f;
        } else {
            f = 1.0f;
        }
        textView.setAlpha(f);
        if (this.spaceFollowing) {
            this.spaceFollow.setText("已关注");
            this.spaceFollow.setTextColor(NativeTheme.foreground(getContext()));
            GradientDrawable bg = NativeTheme.rounded(
                NativeTheme.isDark(getContext()) ? 0x33FFFFFF : 0x73FFFFFF, NativeTheme.dp(getContext(), 19.0f));
            bg.setStroke(Math.max(1, NativeTheme.dp(getContext(), 0.8f)),
                NativeTheme.isDark(getContext()) ? 0x47FFFFFF : 0x8CFFFFFF);
            this.spaceFollow.setBackground(bg);
        } else {
            this.spaceFollow.setText("关注");
            this.spaceFollow.setTextColor(0xFFFFFFFF);
            GradientDrawable bg = NativeTheme.rounded(NativeTheme.TAB_PINK, NativeTheme.dp(getContext(), 19.0f));
            bg.setStroke(Math.max(1, NativeTheme.dp(getContext(), 0.7f)), 0x40FFFFFF);
            this.spaceFollow.setBackground(bg);
        }
    }

    private void refreshSpaceFollow() {
        if (this.spaceFollowRequested || this.mid <= 0) {
            return;
        }
        this.spaceFollowRequested = true;
        Boolean cached = FollowStore.cached(this.mid);
        if (cached != null) {
            this.spaceFollowing = cached.booleanValue();
            updateSpaceFollowStyle();
        }
        this.pool.execute(new Runnable() {
        final VideoListView f$0 = VideoListView.this; // from class: com.biibiagent.app.VideoListView$$ExternalSyntheticLambda9
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$refreshSpaceFollow$8();
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$refreshSpaceFollow$8() {
        final JSONObject result = this.extras.relation(this.mid);
        this.main.post(new Runnable() {
        final VideoListView f$0 = VideoListView.this; // from class: com.biibiagent.app.VideoListView$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$refreshSpaceFollow$7(result);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$refreshSpaceFollow$7(JSONObject result) {
        if (result == null || !result.optBoolean("ok", false)) {
            return;
        }
        this.spaceFollowing = result.optBoolean("followed", false);
        updateSpaceFollowStyle();
    }

    private void toggleSpaceFollow() {
        if (this.spaceFollowBusy || this.mid <= 0) {
            return;
        }
        final boolean next = !this.spaceFollowing;
        this.spaceFollowBusy = true;
        updateSpaceFollowStyle();
        this.pool.execute(new Runnable() {
        final VideoListView f$0 = VideoListView.this; // from class: com.biibiagent.app.VideoListView$$ExternalSyntheticLambda8
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$toggleSpaceFollow$10(next);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$toggleSpaceFollow$10(final boolean next) {
        final JSONObject result = this.extras.follow(this.mid, next);
        this.main.post(new Runnable() {
        final VideoListView f$0 = VideoListView.this; // from class: com.biibiagent.app.VideoListView$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$toggleSpaceFollow$9(result, next);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$toggleSpaceFollow$9(JSONObject result, boolean next) {
        this.spaceFollowBusy = false;
        boolean ok = result != null && result.optBoolean("ok", false);
        if (ok) {
            this.spaceFollowing = next;
            FollowStore.set(this.mid, next);
            Haptics.tap(this.spaceFollow);
        } else {
            String error = result != null ? result.optString("error", "关注失败") : "关注失败";
            Toast.makeText(getContext(), error, 0).show();
            if (error.contains("登录") && this.onLogin != null) {
                this.onLogin.run();
            }
        }
        updateSpaceFollowStyle();
    }

    void reload() {
        this.generation++;
        this.loading = false;
        this.adapter.setItems(new ArrayList());
        this.list.animate().cancel();
        this.list.setAlpha(1f);
        this.list.setTranslationX(0f);
        this.page = 1;
        this.dynamicOffset = "";
        this.dynamicDone = false;
        this.spaceDynamicGeneration++;
        this.spaceDynamicLoading = false;
        this.spaceDynamicOffset = "";
        this.spaceDynamicHasMore = true;
        this.spaceDynamicItems.clear();
        if (this.spaceDynamicRows != null) this.spaceDynamicRows.removeAllViews();
        if (this.spaceDynamicStatus != null) this.spaceDynamicStatus.setVisibility(GONE);
        if (this.mode == Mode.SPACE && this.spaceShowingDynamic) {
            loadSpaceDynamicPage();
        } else {
            load();
        }
    }

    void destroy() {
        this.destroyed = true;
        this.spaceDynamicGeneration++;
        if (this.sortAnimator != null) {
            this.sortAnimator.cancel();
            this.sortAnimator = null;
        }
        if (this.sortIndicator != null) this.sortIndicator.animate().cancel();
        if (this.list != null) this.list.animate().cancel();
        if (this.spaceQuickBar != null) this.spaceQuickBar.animate().cancel();
        this.pool.shutdownNow();
    }
}
