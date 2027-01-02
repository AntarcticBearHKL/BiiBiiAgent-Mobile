package com.biibiagent.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.PictureInPictureParams;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.util.Rational;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedCallback;
import androidx.core.view.ViewCompat;
import androidx.media3.extractor.metadata.dvbsi.AppInfoTableDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes3.dex */
public final class MainActivity extends Activity implements FeedView.Host, MyView.Host, SettingsHomeView.Host, PlaybackOrientation.Listener {
    private BiliApi api;
    private OnBackInvokedCallback backGuard;
    private int lastBackSwipeEdge = -1;
    private FrameLayout content;
    private CookieStore cookies;
    private View currentView;
    private DynamicView dynamic;
    private BackgroundPreparedPlayer backgroundPrepared;
    private BiliExtras extras;
    private FeedView feed;
    private FeedSkeletonView homeSkeleton;
    private FishView fish;
    private VideoListView following;
    private View fourthView;
    private ModuleView moduleView;
    private OfflineDownloadView libraryDrawer;
    private MessagesView messagesView;
    private SettingsHomeView settingsView;
    private VideoListView profileView;
    private long profileMid = 0L;
    private PageTourView tutorialView;
    private HomeGuidePagerView homeGuide;
    private String pendingTourKey = "";
    private boolean feedTourExpanded = false;
    private boolean profilePausedFeed = false;
    private ImageButton myButton;
    private MyView myView;
    private ConnectivityManager.NetworkCallback networkCallback;
    private PlayerOverlay overlay;
    private boolean playerOpening;
    private OrientationEventListener playerOrientationListener;
    private Dialog profileDialog;
    private Dialog profileHiddenForPlayer;
    private Dialog pageDialog;
    private BroadcastReceiver screenReceiver;
    private FrameLayout root;
    private View portraitCover;
    private Runnable pendingPortraitAction;
    private static final long RETENTION_IDLE_DELAY_MS = 4000L;
    private static final long RETENTION_RETRY_DELAY_MS = 2500L;
    private static final long RETENTION_PERIODIC_MS = 30L * 60L * 1000L;
    private boolean searchVisible;
    private final Handler clipboardHandler = new Handler(Looper.getMainLooper());
    private float highRefreshRate = 0.0f;
    private int highRefreshModeId = 0;
    private boolean frictionlessRefreshHold = false;
    private final Handler refreshKeeperHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshKeeperRunnable = new Runnable() {
        @Override // java.lang.Runnable
        public void run() {
            if (!frictionlessRefreshHold || isFinishing() || isDestroyed()) return;
            applyHighRefreshRequest(false);
            refreshKeeperHandler.postDelayed(this, 400L);
        }
    };
    private View clipboardShareOverlay;
    private ChatDrawerOverlay.OpenState pendingDrawerRestore;
    private ChatDrawerOverlay.Host homeDrawerHost;
    private static final String PREF_LAST_HANDLED_CLIPBOARD = "clipboard_last_handled_text";
    private String lastClipboardShareText = "";
    private boolean clipboardShareBusy = false;
    private boolean clipboardCheckPending = false;
    private ImageButton settingsButton;
    private MultiFingerGesture sideLyingGesture;
    private GlassTabBarView tabBar;
    private boolean toolbarHidden;
    private boolean feedReady = false;
    private LoginGateView loginGateView;
    private int authGeneration = 0;
    private String fourthId = "settings";
    private String fourthTitle = "设置";
    private int fourthIcon = R.drawable.ic_nav_settings;
    private String currentEntryId = "recommend";
    private int currentTabIndex = 0;
    private int previousTabIndex = 0;
    private boolean returningTab = false;
    private boolean playerLandscapeSuppressed = false;
    private boolean playerPromptLandscape = false;
    private boolean playerPromptSideLying = false;
    private boolean playerPhysicalLandscape = false;
    private boolean playerPhysicalSideLying = false;
    // After a prompt-entered side-lying session returns to portrait on physical
    // landscape, keep the landscape prompt suppressed until upright portrait.
    private boolean playerSideLyingExitSuppressed = false;
    private int lastKnownOrientationDegrees = -1;
    // Hysteresis for sensor-driven landscape rotation: enter only near a clear
    // sideways angle, exit only near portrait, and hold the transition briefly.
    // Without this, angles around the old hard threshold made the player flicker.
    private static final long ORIENTATION_SWITCH_DWELL_MS = 220L;
    private static final int ORIENTATION_STATE_PORTRAIT = 0;
    private static final int ORIENTATION_STATE_LANDSCAPE_90 = 1;
    private static final int ORIENTATION_STATE_LANDSCAPE_270 = 2;
    private static final int ORIENTATION_STATE_SIDE_LYING = 3;
    private int orientationStableState = ORIENTATION_STATE_PORTRAIT;
    private int orientationCandidateState = ORIENTATION_STATE_PORTRAIT;
    private long orientationCandidateSince = 0L;
    // Mirrors the old side-lying behavior: 1 when the last landscape angle was
    // near 90°, 2 when it was near 270°, 0 before any landscape was observed.
    private int lastLandscapeRotation = 0;

    @Override // android.app.Activity
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.Theme_BiiBiiAgent);
        super.onCreate(savedInstanceState);
        PlaybackOrientation.addListener(this);
        setRequestedOrientation(1);
        getWindow().addFlags(128);
        NativeTheme.init(this);
        ProviderStore.init(getApplicationContext());
        NativeTheme.applySystemBars(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(NativeTheme.background(this)));
        this.sideLyingGesture = new MultiFingerGesture(this, new MultiFingerGesture.Listener() {
            @Override // com.biibiagent.app.MultiFingerGesture.Listener
            public void onTwoFingerGesture() {
                MainActivity.this.toggleSideLyingTarget();
            }
        });
        RobustDns.init(this);
        this.cookies = new CookieStore(this);
        this.api = new BiliApi(this, this.cookies);
        if (this.cookies.loggedIn()) {
            FrameLayout launchRoot = new FrameLayout(this);
            launchRoot.setBackgroundColor(NativeTheme.background(this));
            FeedSkeletonView launchSkeleton = new FeedSkeletonView(this);
            launchSkeleton.setMode(HomeFeedLayout.mode(this));
            launchRoot.addView(launchSkeleton, new FrameLayout.LayoutParams(-1, -1));
            setContentView(launchRoot);
            launchRoot.postDelayed(new Runnable() {
                @Override // java.lang.Runnable
                public void run() {
                    initApp();
                }
            }, 30L);
        } else {
            showLoginGate(false);
        }
        installBackGuard();
        this.screenReceiver = new BroadcastReceiver() {
            @Override // android.content.BroadcastReceiver
            public void onReceive(Context context, Intent intent) {
                if (!Intent.ACTION_SCREEN_OFF.equals(intent.getAction()) || PlaybackSettings.lockScreen(MainActivity.this)) {
                    return;
                }
                if (MainActivity.this.overlay != null) {
                    MainActivity.this.overlay.pausePlayback();
                }
                if (MainActivity.this.feed != null) {
                    MainActivity.this.feed.onPauseFeed();
                }
            }
        };
        registerReceiver(this.screenReceiver, new IntentFilter(Intent.ACTION_SCREEN_OFF));
    }

    private void initApp() {
        if (isFinishing() || isDestroyed() || this.loginGateView != null || this.root != null) {
            return;
        }
        buildShell();
        this.homeSkeleton = new FeedSkeletonView(this);
        this.homeSkeleton.setMode(HomeFeedLayout.mode(this));
        this.content.addView(this.homeSkeleton, new FrameLayout.LayoutParams(-1, -1));
        this.content.bringChildToFront(this.homeSkeleton);
        final int generation = this.authGeneration;
        this.root.postDelayed(new Runnable() {
            @Override // java.lang.Runnable
            public void run() {
                if (generation == MainActivity.this.authGeneration) {
                    initHome();
                }
            }
        }, 30L);
    }

    private void initHome() {
        if (isFinishing() || isDestroyed() || this.loginGateView != null || this.root == null) {
            return;
        }
        if (this.cookies == null) {
            this.cookies = new CookieStore(this);
        }
        if (this.api == null) {
            this.api = new BiliApi(this, this.cookies);
        }
        this.extras = new BiliExtras(this.cookies, this.api);
        VideoDownloadManager.init(this, this.api, this.extras, this.cookies);
        OfflineSnapshot.init(this);
        if (this.cookies != null && this.cookies.loggedIn()) {
            try {
                String telemetryUser = this.cookies.get("DedeUserID");
                Telemetry.reportDeviceAsync(this, telemetryUser == null ? "" : telemetryUser);
                Telemetry.startHeartbeat(this, telemetryUser == null ? "" : telemetryUser);
            } catch (Throwable ignored) {
            }
        }
        if (this.tabBar != null) {
            this.tabBar.setEngine(AgentEngine.get(this, this.cookies, this.api, this.extras));
        }
        PlaybackSession.clearNotification(this);
        WatchStore.init(this);
        ImageGlideModule.clearLegacyDiskCacheOnce(this);
        CacheManager.oneTimeResetIfNeeded(this);
        UpdateManager.cleanupUpdateCache(this);
        FeedSeenStore.prewarm(this);
        final int generation = this.authGeneration;
        this.currentEntryId = "recommend";
        showTab(0);
        if (this.clipboardCheckPending) {
            scheduleClipboardShareCheck(350L);
        }
        if (this.homeSkeleton != null) {
            this.content.removeView(this.homeSkeleton);
            this.homeSkeleton = null;
        }
        installNetworkMonitor();
        NetworkPrewarm.start();
        ImageGlideModule.prewarm();
        requestHighRefreshRate();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override // java.lang.Runnable
            public void run() {
                if (generation == MainActivity.this.authGeneration && MainActivity.this.loginGateView == null) {
                    UpdateManager.autoCheck(MainActivity.this);
                }
            }
        }, 2500L);
    }

    private void requestHighRefreshRate() {
        try {
            Display display = getWindowManager().getDefaultDisplay();
            Display.Mode best = null;
            for (Display.Mode mode : display.getSupportedModes()) {
                if (best == null || mode.getRefreshRate() > best.getRefreshRate() + 0.1f) {
                    best = mode;
                }
            }
            if (best == null) {
                return;
            }
            this.highRefreshRate = best.getRefreshRate();
            this.highRefreshModeId = best.getModeId();
            WindowManager.LayoutParams attrs = getWindow().getAttributes();
            if (attrs.preferredDisplayModeId != this.highRefreshModeId
                    || Math.abs(attrs.preferredRefreshRate - this.highRefreshRate) > 0.1f) {
                attrs.preferredDisplayModeId = this.highRefreshModeId;
                attrs.preferredRefreshRate = this.highRefreshRate;
                getWindow().setAttributes(attrs);
            }
            applyHighRefreshRequest(true);
        } catch (Throwable th) {
        }
    }

    /**
     * Re-assert the display's top refresh rate. On Android 15+ the system otherwise
     * enables frame-rate power-savings balance (adaptive refresh rate) and drops
     * windows to 60Hz when there has been no touch for a while, which makes the
     * continuously scrolling frictionless home feed visibly stutter.
     */
    private void applyHighRefreshRequest(boolean forceDisplayMode) {
        if (this.highRefreshRate <= 0.0f) return;
        try {
            android.view.Window window = getWindow();
            Display display = getWindowManager().getDefaultDisplay();
            boolean dropped = display.getMode().getRefreshRate() < this.highRefreshRate - 0.5f;
            if (forceDisplayMode || dropped) {
                WindowManager.LayoutParams attrs = window.getAttributes();
                attrs.preferredDisplayModeId = this.highRefreshModeId;
                attrs.preferredRefreshRate = this.highRefreshRate;
                window.setAttributes(attrs);
            }
            if (Build.VERSION.SDK_INT >= 35) {
                window.setFrameRatePowerSavingsBalanced(false);
            }
            if (this.frictionlessRefreshHold && (forceDisplayMode || dropped)) {
                applyRequestedFrameRate(this.highRefreshRate);
            }
            requestWindowFrameRate(this.highRefreshRate);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Android 15+ refresh-rate votes come from every view's own requested
     * frame rate. A vote on the root alone is not enough while child views
     * (RecyclerView rows, cards) draw; on Android 16 propagate the rate to the
     * whole tree so the window keeps 120Hz during frictionless scrolling.
     */
    private void applyRequestedFrameRate(float rate) {
        if (this.root == null || Build.VERSION.SDK_INT < 35 || rate <= 0.0f) return;
        try {
            if (Build.VERSION.SDK_INT >= 36) {
                try {
                    java.lang.reflect.Method propagate = android.view.ViewGroup.class
                        .getMethod("propagateRequestedFrameRate", float.class, boolean.class);
                    propagate.invoke(this.root, Float.valueOf(rate), Boolean.TRUE);
                    return;
                } catch (Throwable ignored) {
                }
            }
            applyRequestedFrameRateTree(this.root, rate);
        } catch (Throwable ignored) {
        }
    }

    private static void applyRequestedFrameRateTree(View view, float rate) {
        if (view == null) return;
        view.setRequestedFrameRate(rate);
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i += 1) {
                applyRequestedFrameRateTree(group.getChildAt(i), rate);
            }
        }
    }

    private void setFrictionlessRefreshHold(boolean active) {
        if (this.frictionlessRefreshHold == active) return;
        this.frictionlessRefreshHold = active;
        this.refreshKeeperHandler.removeCallbacks(this.refreshKeeperRunnable);
        if (active) {
            requestHighRefreshRate();
            applyHighRefreshRequest(false);
            this.refreshKeeperHandler.postDelayed(this.refreshKeeperRunnable, 400L);
        }
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onFrictionlessChanged(boolean active) {
        setFrictionlessRefreshHold(active);
    }

    private void requestWindowFrameRate(float rate) {
        if (Build.VERSION.SDK_INT < 30) {
            return;
        }
        try {
            java.lang.reflect.Method method = getWindow().getClass()
                .getMethod("setFrameRate", float.class, int.class);
            method.invoke(getWindow(), Float.valueOf(rate), Integer.valueOf(1));
        } catch (Throwable ignored) {
        }
    }

    private void buildShell() {
        releaseBackgroundPrepared();
        this.root = new FrameLayout(this);
        this.root.setBackgroundColor(NativeTheme.background(this));
        setContentView(this.root);
        NativeTheme.excludeSystemEdgeGestures(this.root);
        this.content = new FrameLayout(this);
        this.content.setBackgroundColor(NativeTheme.background(this));
        this.root.addView(this.content, new FrameLayout.LayoutParams(-1, -1));
        this.tabBar = new GlassTabBarView(this);
        this.tabBar.setForcedDark(HomeFeedLayout.isDouyin(this));
        this.homeDrawerHost = new ChatDrawerOverlay.Host() {
            @Override
            public void onDrawerModeChanged(int mode) {
                if (MainActivity.this.tabBar != null && MainActivity.this.tabBar.isExpanded()) {
                    MainActivity.this.onDrawerExpandedForOrientation();
                }
                MainActivity.this.refreshPageOrientation();
            }

            @Override
            public void onDrawerClosed() {
                if (MainActivity.this.profileView != null) {
                    // UP page owns the bottom while its AI drawer is closed: restore the
                    // four-item quick bar and hide the shared home peek.
                    if (MainActivity.this.tabBar != null) {
                        MainActivity.this.tabBar.setHidden(true, true);
                    }
                    MainActivity.this.profileView.showSpaceQuickBar();
                } else if (MainActivity.this.searchVisible && MainActivity.this.tabBar != null) {
                    // The AI drawer was opened from the search page's drawer swipe.
                    // Once it closes, hand the bottom back to the search drawer.
                    MainActivity.this.tabBar.setHidden(true, true);
                }
                MainActivity.this.scheduleAgentRetentionCleanup(1800L);
            }

            @Override
            public boolean onOpenVideo(VideoItem item) {
                return MainActivity.this.openVideoFromDrawerCard(item);
            }
        };
        this.tabBar.setHost(this.homeDrawerHost);
        this.tabBar.setOnSelect(new GlassTabBarView.OnSelect() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda16
            @Override // com.biibiagent.app.GlassTabBarView.OnSelect
            public final void select(String str) {
                this.f$0.selectEntry(str);
            }
        });
        this.tabBar.setOnReselect(new GlassTabBarView.OnReselect() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda17
            @Override // com.biibiagent.app.GlassTabBarView.OnReselect
            public final void reselect(String str) {
                this.f$0.reselectEntry(str);
            }
        });
        this.tabBar.setOnCycle(new GlassTabBarView.OnCycle() {
            @Override // com.biibiagent.app.GlassTabBarView.OnCycle
            public void cycle(int direction) {
                MainActivity.this.cycleFeedLayout(direction);
            }
        });
        FrameLayout.LayoutParams tabParams = new FrameLayout.LayoutParams(-1, -1);
        this.root.addView(this.tabBar, tabParams);
        this.tabBar.setBackdropSource(this.content);
        this.tabBar.setPromptContext(new ChatDrawerOverlay.PromptContext() {
            @Override // com.biibiagent.app.ChatDrawerOverlay.PromptContext
            public String pageKey() {
                return MainActivity.this.drawerPageKey();
            }

            @Override // com.biibiagent.app.ChatDrawerOverlay.PromptContext
            public String newChatTabLabel() {
                return MainActivity.this.profileView != null && "space".equals(MainActivity.this.drawerPageKey())
                        ? "问 TA" : "";
            }

            @Override // com.biibiagent.app.ChatDrawerOverlay.PromptContext
            public String newChatTitle() {
                return MainActivity.this.profileView != null && "space".equals(MainActivity.this.drawerPageKey())
                        ? "问问 " + MainActivity.this.spaceAiName() : "";
            }

            @Override // com.biibiagent.app.ChatDrawerOverlay.PromptContext
            public String newChatDescription() {
                return MainActivity.this.profileView != null && "space".equals(MainActivity.this.drawerPageKey())
                        ? "结合 TA 最近的投稿和动态来回答，也可以直接打字。" : "";
            }

            @Override // com.biibiagent.app.ChatDrawerOverlay.PromptContext
            public String newChatHint() {
                return MainActivity.this.profileView != null && "space".equals(MainActivity.this.drawerPageKey())
                        ? MainActivity.this.profileView.spaceAiHint() : "";
            }

            @Override // com.biibiagent.app.ChatDrawerOverlay.PromptContext
            public String[] newChatPrompts() {
                if (MainActivity.this.profileView == null || !"space".equals(MainActivity.this.drawerPageKey())) {
                    return null;
                }
                return MainActivity.this.profileView.spaceAiPrompts();
            }

            @Override // com.biibiagent.app.ChatDrawerOverlay.PromptContext
            public String turnContext() {
                if (MainActivity.this.profileView == null || !"space".equals(MainActivity.this.drawerPageKey())) {
                    return "";
                }
                return MainActivity.this.profileView.spaceAiContext();
            }
        });
        this.tabBar.setFavoritesSource(new ChatDrawerOverlay.FavoritesSource() {
            @Override // com.biibiagent.app.ChatDrawerOverlay.FavoritesSource
            public JSONObject loadFavoriteFolders() {
                return MainActivity.this.extras == null ? null : MainActivity.this.extras.favoriteFolderList();
            }

            @Override // com.biibiagent.app.ChatDrawerOverlay.FavoritesSource
            public long currentFavoriteFolderId() {
                ModuleView favorites = MainActivity.this.favoritesModule();
                return favorites == null ? 0L : favorites.currentFavoriteFolderId();
            }

            @Override // com.biibiagent.app.ChatDrawerOverlay.FavoritesSource
            public void openFavoriteFolder(long folderId, String title) {
                MainActivity.this.openFavoriteFolder(folderId, title);
            }
        });
        this.settingsButton = new ImageButton(this);
        this.settingsButton.setImageResource(android.R.drawable.ic_menu_manage);
        this.settingsButton.setColorFilter(NativeTheme.foreground(this));
        this.settingsButton.setBackground(NativeTheme.rounded(NativeTheme.glass(this), NativeTheme.dp(this, 20.0f)));
        this.settingsButton.setPadding(NativeTheme.dp(this, 9.0f), NativeTheme.dp(this, 9.0f), NativeTheme.dp(this, 9.0f), NativeTheme.dp(this, 9.0f));
        this.settingsButton.setOnClickListener(new View.OnClickListener() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda18
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                this.f$0.lambda$buildShell$3(view);
            }
        });
        FrameLayout.LayoutParams settingsParams = new FrameLayout.LayoutParams(NativeTheme.dp(this, 40.0f), NativeTheme.dp(this, 40.0f));
        settingsParams.gravity = 8388661;
        settingsParams.rightMargin = NativeTheme.dp(this, 16.0f);
        settingsParams.topMargin = statusBar() + NativeTheme.dp(this, 6.0f);
        this.root.addView(this.settingsButton, settingsParams);
        this.myButton = new ImageButton(this);
        this.myButton.setImageResource(android.R.drawable.ic_menu_myplaces);
        this.myButton.setColorFilter(NativeTheme.foreground(this));
        this.myButton.setBackground(NativeTheme.rounded(NativeTheme.glass(this), NativeTheme.dp(this, 20.0f)));
        this.myButton.setPadding(NativeTheme.dp(this, 9.0f), NativeTheme.dp(this, 9.0f), NativeTheme.dp(this, 9.0f), NativeTheme.dp(this, 9.0f));
        this.myButton.setOnClickListener(new View.OnClickListener() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda19
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                this.f$0.lambda$buildShell$4(view);
            }
        });
        FrameLayout.LayoutParams myParams = new FrameLayout.LayoutParams(NativeTheme.dp(this, 40.0f), NativeTheme.dp(this, 40.0f));
        myParams.gravity = 8388659;
        myParams.leftMargin = NativeTheme.dp(this, 16.0f);
        myParams.topMargin = statusBar() + NativeTheme.dp(this, 6.0f);
        this.root.addView(this.myButton, myParams);
        this.settingsButton.setVisibility(8);
        this.myButton.setVisibility(8);
        if (this.root != null && this.api != null && this.cookies != null) {
            this.backgroundPrepared = new BackgroundPreparedPlayer(this.root, this.api, this.cookies);
        }
    }

    private void releaseBackgroundPrepared() {
        if (this.backgroundPrepared != null) {
            try {
                this.backgroundPrepared.release();
            } catch (Throwable ignored) {
            }
            this.backgroundPrepared = null;
        }
    }

    private void toggleSideLyingTarget() {
        FrameLayout target = this.root != null ? this.root : this.loginGateView;
        if (target != null) {
            SideLyingToggle.toggle(this, target);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$buildShell$3(View v) {
        showSettings();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$buildShell$4(View v) {
        openMyView();
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (this.sideLyingGesture != null) {
            boolean arStage = this.overlay != null && event.getPointerCount() >= 2
                    && this.overlay.isArGestureEligible();
            if (arStage) {
                // Fullscreen two-finger drawing belongs to the player, never to the side-lying shortcut.
                this.sideLyingGesture.cancel();
            } else {
                boolean swallow = this.sideLyingGesture.onTouch(event);
                if (swallow) {
                    if (this.sideLyingGesture.takeCancelRequest()) {
                        MotionEvent cancel = MotionEvent.obtain(event);
                        cancel.setAction(3);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                    }
                    return true;
                }
            }
        }
        return super.dispatchTouchEvent(event);
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onFeedReady() {
        if (this.feedReady || isFinishing() || isDestroyed() || this.loginGateView != null || this.root == null
                || this.cookies == null || !this.cookies.loggedIn()) {
            return;
        }
        this.feedReady = true;
        final int generation = this.authGeneration;
        final FrameLayout root = this.root;
        scheduleAgentRetentionCleanup(RETENTION_IDLE_DELAY_MS);
        root.postDelayed(new Runnable() {
            @Override // java.lang.Runnable
            public void run() {
                if (generation == MainActivity.this.authGeneration && MainActivity.this.loginGateView == null
                        && MainActivity.this.root == root && !isFinishing() && MainActivity.this.cookies != null
                        && MainActivity.this.cookies.loggedIn()) {
                    VideoEngine.warmOne(MainActivity.this, MainActivity.this.cookies);
                }
            }
        }, 350L);
        root.postDelayed(new Runnable() {
            @Override // java.lang.Runnable
            public void run() {
                if (generation == MainActivity.this.authGeneration && MainActivity.this.loginGateView == null
                        && MainActivity.this.root == root && !isFinishing() && !isDestroyed()
                        && MainActivity.this.extras != null) {
                    MainActivity.this.extras.prefetchDynamic();
                }
            }
        }, 900L);
        root.postDelayed(new Runnable() {
            @Override // java.lang.Runnable
            public void run() {
                if (generation != MainActivity.this.authGeneration || MainActivity.this.root != root
                        || MainActivity.this.loginGateView != null || isFinishing() || isDestroyed()
                        || MainActivity.this.tabBar == null) {
                    return;
                }
                MainActivity.this.showPersistentDrawer();
                root.postDelayed(new Runnable() {
                    @Override // java.lang.Runnable
                    public void run() {
                        if (generation == MainActivity.this.authGeneration
                                && MainActivity.this.root == root && MainActivity.this.loginGateView == null
                                && MainActivity.this.currentTabIndex == 0 && MainActivity.this.currentView == MainActivity.this.feed
                                && MainActivity.this.overlay == null && MainActivity.this.myView == null
                                && !MainActivity.this.hasModuleOverlay() && !MainActivity.this.isAgentVisible()) {
                            MainActivity.this.maybeShowHomeTutorial();
                        }
                    }
                }, 450L);
            }
        }, 300L);
    }

    private int statusBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : NativeTheme.dp(this, 24.0f);
    }

    private int bottomInset() {
        int id = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        if (id > 0) {
            return getResources().getDimensionPixelSize(id);
        }
        return 0;
    }

    private boolean shouldForceDarkDrawer() {
        // 抖音模式 always uses the dark home drawer, even when the app theme is light
        // or the mode's fullscreen switch is off.
        boolean home = this.overlay == null && this.myView == null && !hasModuleOverlay()
            && this.loginGateView == null && !this.playerOpening && !this.searchVisible;
        if (!home) return false;
        if (this.feed == null && this.currentView == null) {
            return HomeFeedLayout.isDouyin(this);
        }
        return "recommend".equals(this.currentEntryId)
            && this.currentView == this.feed
            && this.feed != null
            && HomeFeedLayout.isDouyin(this);
    }

    private void updateTabBarStyle() {
        if (this.tabBar == null) {
            return;
        }
        this.tabBar.setForcedDark(shouldForceDarkDrawer());
    }

    private boolean isAgentVisible() {
        return false;
    }

    GlassTabBarView sharedTabBar() {
        return this.tabBar;
    }

    private String drawerPageKey() {
        if (this.overlay != null) return "player";
        if (this.profileView != null) return "space";
        if (this.messagesView != null) {
            return this.messagesView.currentTab() == MessagesView.TAB_NOTICE ? "messages_notice" : "messages_dm";
        }
        if (this.settingsView != null) return "settings";
        if (this.currentTabIndex == 1) return "dynamic";
        if (this.currentTabIndex == 3) return "favorites";
        if (this.feed != null && this.feed.isImmersiveMode()) return "douyin";
        return "recommend";
    }

    private boolean hasFullscreenPage() {
        // Settings is hosted below the persistent bottom drawer like Messages.
        return this.libraryDrawer != null || (this.moduleView != null && this.moduleView.isFullscreenPage());
    }

    private String spaceAiName() {
        String name = this.profileView == null ? "" : this.profileView.spaceDisplayName();
        return name == null || name.trim().isEmpty() ? "UP 主" : name.trim();
    }

    /** Open the shared AI drawer in UP context; the UP page's quick bar hides while it is open. */
    public void openSpaceAi(VideoListView view, long mid, String name) {
        if (view == null || view != this.profileView || this.root == null || this.tabBar == null) {
            return;
        }
        view.setSpaceQuickBarHidden(true);
        // When the UP page was opened from the player, the shared drawer still
        // belongs to that player: take it over so the UP drawer opens in UP
        // context instead of the current video's AI panel.
        if (this.overlay != null) {
            this.overlay.yieldSharedDrawerToSpace();
        }
        this.tabBar.setHost(this.homeDrawerHost);
        this.tabBar.setBackdropSource(view);
        updateTabBarStyle();
        this.tabBar.setHidden(false, false);
        if (this.tabBar.getParent() == this.root) {
            this.root.bringChildToFront(this.tabBar);
        }
        this.tabBar.openHistory();
    }

    private boolean isDrawerExpanded() {
        return this.tabBar != null && this.tabBar.isExpanded();
    }

    /** Opening the shared drawer freezes playback orientation and hides any rotate prompt. */
    void onDrawerExpandedForOrientation() {
        this.playerPhysicalLandscape = false;
        this.playerPhysicalSideLying = false;
        if (this.overlay != null) {
            this.overlay.setRotatePromptVisible(false);
        }
    }

    private boolean shouldKeepDrawerHidden() {
        if (this.profileView != null) return true;
        if (this.overlay != null) return false;
        if (hasFullscreenPage()) return true;
        if (this.searchVisible) return true;
        return this.feed != null && this.feed.isSearchOpen();
    }

    private View drawerBackdropSource() {
        if (this.overlay != null) {
            View playerSource = this.overlay.drawerBackdropSourceView();
            return playerSource != null ? playerSource : this.overlay;
        }
        if (this.libraryDrawer != null) return this.libraryDrawer;
        if (this.settingsView != null) return this.settingsView;
        if (this.messagesView != null) return this.messagesView;
        if (this.moduleView != null && this.moduleView.getVisibility() == View.VISIBLE) return this.moduleView;
        if (this.profileView != null && this.profileView.getVisibility() == View.VISIBLE) return this.profileView;
        if (this.currentView != null) return this.currentView;
        return this.content;
    }

    private void updateDrawerBackdropSource() {
        if (this.tabBar == null) return;
        this.tabBar.setBackdropSource(drawerBackdropSource());
    }

    /** The bottom drawer stays resident except on fullscreen pages and Search. */
    private void showPersistentDrawer() {
        if (this.tabBar == null || this.root == null) {
            return;
        }
        updateDrawerBackdropSource();
        if (shouldKeepDrawerHidden()) {
            this.tabBar.setHidden(true, false);
            bringPortraitCoverToFrontIfNeeded();
            return;
        }
        updateTabBarStyle();
        this.tabBar.setHidden(false, false);
        if (this.messagesView != null) {
            this.tabBar.leaveMessagesPage("messages");
        } else {
            this.tabBar.leaveMessagesPage(this.overlay == null ? this.currentEntryId : null);
        }
        if (this.tabBar.getParent() == this.root) {
            this.root.bringChildToFront(this.tabBar);
        }
        bringPortraitCoverToFrontIfNeeded();
    }

    private void openAgentView() {
        if (this.loginGateView != null || this.root == null) {
            return;
        }
        if (this.overlay != null || this.myView != null || this.hasModuleOverlay()) {
            return;
        }
        // No dedicated AI page: the shared conversation drawer is the only AI
        // surface, listing every conversation and opening each chat in place.
        if (this.tabBar == null) {
            return;
        }
        this.tabBar.selectId(this.currentEntryId, false);
        this.showPersistentDrawer();
        this.tabBar.openHistory();
    }

    private void closeAgentView() {
        if (this.fish == null) {
            return;
        }
        // Keep the page (and a running Agent turn) alive while the user browses
        // other tabs; reopening Agent resumes exactly where it left off.
        this.fish.setVisibility(View.GONE);
        if (this.tabBar != null) {
            this.tabBar.selectId(this.currentEntryId, false);
            this.showPersistentDrawer();
        }
        if (this.feed != null && this.currentView == this.feed && this.overlay == null
            && this.myView == null && !hasModuleOverlay()) {
            this.feed.onResumeFeed();
        }
        refreshHomeStatusBar();
        refreshSystemEdgeGestures();
        refreshPageOrientation();
    }

    private void showTab(int index) {
        String entryId;
        boolean createdFeed = false;
        View previousView = this.currentView;
        int previousIndex = this.currentTabIndex;
        boolean enteringFeedFromTab = index == 0 && this.currentView != null && this.currentView != this.feed;
        if (this.feed != null && this.currentView == this.feed && index != 0) {
            this.feed.onPauseFeed();
        }
        if (this.currentView != null) {
            this.content.removeView(this.currentView);
        }
        this.toolbarHidden = false;
        if (index == 0 && this.feed != null) {
            this.feed.resetToolbarHidden();
        }
        this.showPersistentDrawer();
        switch (index) {
            case 0:
                if (this.feed == null) {
                    this.feed = new FeedView(this, this.api, this.extras, this.cookies, this);
                    createdFeed = true;
                }
                this.currentView = this.feed;
                entryId = "recommend";
                break;
            case 1:
                if (this.dynamic == null) {
                    this.dynamic = new DynamicView(this, this.extras, new DynamicView.OnVideo() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda24
                        @Override // com.biibiagent.app.DynamicView.OnVideo
                        public final void open(VideoItem videoItem, View view) {
                            this.f$0.lambda$showTab$7(videoItem, view);
                        }
                    }, new DynamicView.OnComments() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda25
                        @Override // com.biibiagent.app.DynamicView.OnComments
                        public final void open(DynamicItem dynamicItem) {
                            this.f$0.openDynamicComments(dynamicItem);
                        }
                    }, new DynamicPostRow.OnProfile() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda26
                        @Override // com.biibiagent.app.DynamicPostRow.OnProfile
                        public final void open(long j) {
                            this.f$0.openProfile(j);
                        }
                    }, new DynamicPostRow.OnArticle() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda27
                        @Override // com.biibiagent.app.DynamicPostRow.OnArticle
                        public final void open(long j, String str) {
                            this.f$0.openArticle(j, str);
                        }
                    }, new DynamicPostRow.OnLink() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda28
                        @Override // com.biibiagent.app.DynamicPostRow.OnLink
                        public final void open(String str, String str2) {
                            this.f$0.openLink(str, str2);
                        }
                    }, new MainActivity$$ExternalSyntheticLambda21(this));
                }
                this.currentView = this.dynamic;
                entryId = "dynamic";
                break;
            default:
                this.currentView = fourthView();
                entryId = this.fourthId;
                break;
        }
        this.content.addView(this.currentView, new FrameLayout.LayoutParams(-1, -1));
        if (this.currentView != null && previousView != null && previousView != this.currentView) {
            float startY = NativeTheme.dp(this, index < 0 || index >= previousIndex ? 10.0f : -10.0f);
            this.currentView.animate().cancel();
            this.currentView.setAlpha(0f);
            this.currentView.setTranslationY(startY);
            this.currentView.animate().alpha(1f).translationY(0f).setDuration(240L)
                .setInterpolator(DrawerMotion.easeOut()).start();
        } else if (this.currentView != null) {
            this.currentView.animate().cancel();
            this.currentView.setAlpha(1f);
            this.currentView.setTranslationY(0f);
        }
        this.currentEntryId = entryId;
        this.currentTabIndex = index;
        updateDrawerBackdropSource();
        updateTabBarStyle();
        refreshSystemEdgeGestures();
        this.tabBar.selectId(entryId, false);
        if (this.myView != null) {
            this.root.bringChildToFront(this.myView);
        }
        if (this.moduleView != null || this.messagesView != null
            || this.settingsView != null || this.profileView != null) {
            bringModuleOverlayToFront();
        }
        if (this.overlay != null) {
            this.root.bringChildToFront(this.overlay);
        }
        if (this.tabBar != null) {
            this.root.bringChildToFront(this.tabBar);
        }
        if (index == 0 && this.feed != null && this.overlay == null && this.myView == null && !hasModuleOverlay() && !this.playerOpening) {
            this.feed.onResumeFeed();
            if (enteringFeedFromTab && !createdFeed) {
                this.feed.onFeedTabEntered();
            }
        }
        refreshHomeStatusBar();
        refreshPageOrientation();
        if (index == 0 && this.feed != null && this.feedReady) {
            maybeShowHomeTutorial();
        }
        if (index == 3 && this.fourthView instanceof SettingsHomeView && this.tabBar != null) {
            this.tabBar.setExpanded(false, true);
        }
    }

    private void refreshHomeStatusBar() {
        if (Build.VERSION.SDK_INT < 30) {
            return;
        }
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller == null) {
            return;
        }
        boolean home = this.fish == null && this.currentView == this.feed && this.overlay == null
            && this.myView == null && !hasModuleOverlay();
        if (home) {
            controller.hide(WindowInsets.Type.statusBars());
        } else {
            controller.show(WindowInsets.Type.statusBars());
        }
    }

    private void refreshSystemEdgeGestures() {
        if (this.root == null) {
            return;
        }
        boolean fullscreenPage = hasFullscreenPage();
        boolean reserve = this.overlay == null && this.myView == null && !hasModuleOverlay()
            && !fullscreenPage && this.currentTabIndex != 3
            && (this.feed == null || !this.feed.isSearchOpen());
        boolean onFeed = !fullscreenPage && this.currentView == this.feed && this.feed != null;
        if (!reserve || (onFeed && !PlaybackSettings.searchSwipe(this))) {
            NativeTheme.allowSystemEdgeGestures(this.root);
        } else {
            NativeTheme.excludeSystemEdgeGestures(this.root);
            boolean bothEdges = onFeed && !this.feed.isSearchOpen() && PlaybackSettings.searchSwipe(this);
            NativeTheme.setBothSidesEdgeExclusion(this.root, bothEdges);
        }
    }

    private boolean returnToPreviousTab() {
        if (this.returningTab || this.currentTabIndex != 3 || this.currentView == null) {
            return false;
        }
        final View outgoing = this.currentView;
        final int target = this.previousTabIndex != 3 ? this.previousTabIndex : 0;
        final int width = getResources().getDisplayMetrics().widthPixels;
        this.returningTab = true;
        outgoing.animate().cancel();
        this.content.removeView(outgoing);
        this.currentView = null;
        showTab(target);
        if (this.currentView != null) {
            this.currentView.setTranslationX((-width) * 0.18f);
            this.currentView.setAlpha(1.0f);
            this.currentView.animate().translationX(0.0f).setDuration(200L).start();
        }
        outgoing.setTranslationX(0.0f);
        outgoing.setAlpha(1.0f);
        this.content.addView(outgoing, new FrameLayout.LayoutParams(-1, -1));
        outgoing.animate().translationX(width).setDuration(200L).withEndAction(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.content.removeView(outgoing);
                outgoing.setTranslationX(0.0f);
                outgoing.setAlpha(1.0f);
                MainActivity.this.returningTab = false;
            }
        }).start();
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void reselectEntry(String id) {
        if ("recommend".equals(id) && this.feed != null && this.currentView == this.feed) {
            this.feed.refreshFromTabClick();
            return;
        }
        if ("dynamic".equals(id) && this.dynamic != null) {
            this.dynamic.refreshFromTop();
            return;
        }
        if ("fish".equals(id)) {
            openAgentView();
            return;
        }
        if (("messages_dm".equals(id) || "messages_notice".equals(id)) && this.messagesView != null) {
            showMessagesTab("messages_notice".equals(id) ? MessagesView.TAB_NOTICE : MessagesView.TAB_DM);
            return;
        }
        if ("settings".equals(id) && (this.fourthView instanceof SettingsHomeView)) {
            ((SettingsHomeView) this.fourthView).handleBack();
        }
    }

    private void showMessagesTab(int tab) {
        if (this.messagesView == null) return;
        int target = tab == MessagesView.TAB_NOTICE ? MessagesView.TAB_NOTICE : MessagesView.TAB_DM;
        this.messagesView.showTab(target);
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
    /* JADX WARN: Code duplicated, block: B:32:0x0066  */
    public void selectEntry(String id) {
        if ("recommend".equals(id)) {
            if (this.pendingPortraitAction != null) {
                this.pendingPortraitAction = null;
                refreshPageOrientation();
            }
        } else if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.selectEntry(id);
            }
        })) {
            return;
        }
        boolean messageEntry = "messages".equals(id) || "messages_dm".equals(id) || "messages_notice".equals(id);
        boolean keepOverlay = messageEntry && this.messagesView != null;
        if (!keepOverlay) {
            if (this.messagesView != null) closeMessagesView();
            if (this.moduleView != null) closeModuleView();
            if (this.profileView != null) closeProfileView();
        }
        if (this.settingsView != null && !"settings".equals(id)) {
            closeSettingsView();
        }
        switch (id) {
            case "recommend":
                showTab(0);
                break;
            case "dynamic":
                showTab(1);
                break;
            case "fish":
                openAgentView();
                break;
            case "favorites":
                openHomeModuleView(ModuleView.Type.FAVORITES, "收藏夹", R.drawable.ic_nav_favorite);
                break;
            case "messages":
                if (this.messagesView == null) {
                    openMessagesView(MessagesView.TAB_DM);
                } else {
                    showMessagesTab(this.messagesView.currentTab());
                }
                break;
            case "messages_dm":
                if (this.messagesView == null) {
                    openMessagesView(MessagesView.TAB_DM);
                } else {
                    showMessagesTab(MessagesView.TAB_DM);
                }
                break;
            case "messages_notice":
                if (this.messagesView == null) {
                    openMessagesView(MessagesView.TAB_NOTICE);
                } else {
                    showMessagesTab(MessagesView.TAB_NOTICE);
                }
                break;
            case "history":
                openModuleView(ModuleView.Type.HISTORY, 0L, "播放历史");
                break;
            case "watch_later":
                openLibraryPage("watch_later");
                break;
            case "search":
                openHomeSearchFromToolbar();
                break;
            case "settings":
                showSettings();
                break;
        }
    }

    private void openHomeSearchFromToolbar() {
        if (isFinishing() || isDestroyed() || this.loginGateView != null) {
            return;
        }
        if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.openHomeSearchFromToolbar();
            }
        })) {
            return;
        }
        if (this.currentView != this.feed) {
            showTab(0);
        }
        if (this.feed != null) {
            this.feed.openSearchFromHost();
        }
    }

    private View fourthView() {
        if (this.fourthView == null) {
            this.fourthId = "favorites";
            this.fourthTitle = "收藏夹";
            this.fourthIcon = R.drawable.ic_nav_favorite;
            this.fourthView = createModuleView(ModuleView.Type.FAVORITES, 0L, "收藏夹", true);
        }
        return this.fourthView;
    }

    private void openHomeModule(String id, String title, int iconRes, View view) {
        if (this.currentTabIndex != 3) {
            this.previousTabIndex = this.currentTabIndex;
        }
        if (this.fourthView != null && this.fourthView != view) {
            this.content.removeView(this.fourthView);
            if (this.fourthView instanceof ModuleView) {
                ((ModuleView) this.fourthView).destroy();
            }
        }
        this.fourthId = id;
        this.fourthTitle = title;
        this.fourthIcon = iconRes;
        this.fourthView = view;
        if (this.tabBar != null) {
            this.tabBar.setFourth(title, iconRes, id);
        }
        showTab(3);
        // Per-module page-tour bubbles were removed.
    }

    private ModuleView createModuleView(final ModuleView.Type type, long targetId, String title, final boolean embedded) {
        return new ModuleView(this, this.api, this.extras, type, targetId, title, new ModuleView.Listener() {
            @Override // com.biibiagent.app.ModuleView.Listener
            public void onItem(ModuleItem item) {
                if (item == null || item.kind == ModuleItem.Kind.MESSAGE) {
                    return;
                }
                if (item.kind == ModuleItem.Kind.SEASON) {
                    MainActivity.this.openModuleView(ModuleView.Type.SEASON, item.seasonId, item.title);
                } else {
                    MainActivity.this.lambda$showTab$7(item.toVideo(), null);
                }
            }

            @Override // com.biibiagent.app.ModuleView.Listener
            public void onLogin() {
                MainActivity.this.showLogin();
            }

            @Override // com.biibiagent.app.ModuleView.Listener
            public void onClose() {
                MainActivity.this.closeModuleView();
            }
        }, embedded);
    }

    private void openHomeModuleView(ModuleView.Type type, String title, int iconRes) {
        if (type == ModuleView.Type.MESSAGES) {
            openMessagesView(MessagesView.TAB_DM);
            return;
        }
        if (type == ModuleView.Type.WATCH_LATER) {
            openLibraryPage("watch_later");
            return;
        }
        if (type == ModuleView.Type.HISTORY) {
            openModuleView(type, 0L, title);
            return;
        }
        ModuleView view = createModuleView(type, 0L, title, true);
        openHomeModule(type.name().toLowerCase(Locale.ROOT), title, iconRes, view);
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onOpenPlayer(VideoItem item, View source, ImmersiveFeedView.Handoff handoff) {
        this.pendingDrawerRestore = null;
        openPlayer(item, source, handoff);
    }

    /** Video card tapped inside the conversation drawer: open the real player, remember the drawer. */
    private boolean openVideoFromDrawerCard(final VideoItem item) {
        if (item == null || item.bvid == null || item.bvid.trim().isEmpty()) return false;
        if (this.clipboardShareOverlay != null) dismissClipboardSharePrompt();
        if (this.overlay != null) {
            this.overlay.openRelated(item);
            return true;
        }
        if (this.cookies == null || !this.cookies.loggedIn()) {
            openPlayer(item, null, null);
            return true;
        }
        if (this.tabBar != null) {
            ChatDrawerOverlay.OpenState state = this.tabBar.captureOpenState();
            if (state != null) this.pendingDrawerRestore = state;
            this.tabBar.setMode(ChatDrawerOverlay.MODE_COLLAPSED, false);
        }
        openPlayer(item, null, null);
        return true;
    }

    /** Route timeline chapter taps straight to the live player when the drawer host is detached. */
    boolean seekVideoFromDrawer(String bvid, double seconds) {
        PlayerOverlay ov = this.overlay;
        if (ov == null) return false;
        ov.seekFromTimeline(bvid, seconds);
        return true;
    }

    /** Current player position used to highlight the active timeline chapter. */
    double currentPlaybackSeconds() {
        PlayerOverlay ov = this.overlay;
        return ov == null ? -1.0 : ov.currentPlaybackSeconds();
    }

    private void restoreDrawerAfterPlayer(final boolean allowHandback) {
        if (this.tabBar == null) return;
        if (!allowHandback) {
            this.pendingDrawerRestore = null;
            return;
        }
        this.tabBar.setHost(this.homeDrawerHost);
        if (this.pendingDrawerRestore == null) return;
        final ChatDrawerOverlay.OpenState restore = this.pendingDrawerRestore;
        this.pendingDrawerRestore = null;
        this.tabBar.restoreOpenStateImmediate(restore);
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onOpenComments(VideoItem item, View source, ImmersiveFeedView.Handoff handoff) {
        this.pendingDrawerRestore = null;
        openPlayer(item, source, handoff, true);
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onOpenProfile(long mid) {
        openProfile(mid);
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onOpenLink(String url, String title) {
        openLink(url, title);
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onSearchDrawerExpand() {
        openSearchAiDrawer();
    }

    /** Search page drawer swipe-up: open the shared AI/history drawer above search. */
    private void openSearchAiDrawer() {
        if (this.tabBar == null || this.root == null || !this.searchVisible) return;
        updateDrawerBackdropSource();
        this.tabBar.setHidden(false, false);
        if (this.tabBar.getParent() == this.root) {
            this.root.bringChildToFront(this.tabBar);
        }
        this.tabBar.openHistory();
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onToolbarHidden(boolean hidden) {
        setBottomBarHidden(hidden);
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onImmersiveChanged(boolean immersive) {
        updateTabBarStyle();
    }

    void setBottomBarHidden(boolean hidden) {
        // The bottom drawer is permanent; only full-page overlays/search hide it.
        updateTabBarStyle();
        this.toolbarHidden = false;
        if (this.searchVisible) {
            return;
        }
        this.showPersistentDrawer();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openDynamicComments(DynamicItem item) {
        if (item == null) {
            return;
        }
        Haptics.tap(this.root);
        String raw = (item.commentId == null || item.commentId.isEmpty()) ? item.id : item.commentId;
        if (raw == null) {
            return;
        }
        try {
            long oid = Long.parseLong(raw.trim());
            if (oid <= 0) {
                return;
            }
            this.root.performHapticFeedback(1);
            final CommentsPanelView panel = new CommentsPanelView(this, this.api, this.extras, oid, Math.max(1, item.commentType));
            FrameLayout holder = new FrameLayout(this);
            holder.setBackgroundColor(NativeTheme.surface(this));
            holder.addView(panel, new FrameLayout.LayoutParams(-1, -1));
            ImageButton close = new ImageButton(this);
            close.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
            close.setColorFilter(NativeTheme.foreground(this));
            close.setBackground(NativeTheme.rounded(NativeTheme.glass(this), NativeTheme.dp(this, 22.0f)));
            close.setPadding(NativeTheme.dp(this, 10.0f), NativeTheme.dp(this, 10.0f), NativeTheme.dp(this, 10.0f), NativeTheme.dp(this, 10.0f));
            FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(NativeTheme.dp(this, 44.0f), NativeTheme.dp(this, 44.0f));
            closeParams.gravity = 8388693;
            closeParams.rightMargin = NativeTheme.dp(this, 18.0f);
            closeParams.bottomMargin = NativeTheme.dp(this, 28.0f) + bottomInset();
            holder.addView(close, closeParams);
            SideLyingDialog dialog = new SideLyingDialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen);
            dialog.setContentView(holder);
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda10
                @Override // android.content.DialogInterface.OnDismissListener
                public final void onDismiss(DialogInterface dialogInterface) {
                    panel.destroy();
                }
            });
            Objects.requireNonNull(dialog);
            panel.setOnDismissListener(new MainActivity$$ExternalSyntheticLambda32(dialog));
            close.setOnClickListener(new View.OnClickListener() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda12
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    panel.dismissWithAnimation();
                }
            });
            dialog.setOnBack(new Runnable() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda13
                @Override // java.lang.Runnable
                public final void run() {
                    panel.dismissWithAnimation();
                }
            });
            dialog.show();
        } catch (Throwable th) {
        }
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onSearchVisibility(boolean visible) {
        this.searchVisible = visible;
        if (!visible) {
            this.toolbarHidden = false;
            if (this.feed != null) {
                this.feed.resetToolbarHidden();
            }
        } else if (this.feed != null) {
            this.toolbarHidden = this.feed.isToolbarHidden();
        }
        this.showPersistentDrawer();
        refreshSystemEdgeGestures();
        refreshPageOrientation();
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onBackgroundPrepare(VideoItem item, int qn) {
        if (item == null || this.backgroundPrepared == null || this.loginGateView != null
                || this.overlay != null || this.playerOpening || this.root == null
                || this.feed == null || this.currentView != this.feed
                || this.feed.isImmersiveMode() || this.feed.isFeedPaused()) {
            return;
        }
        this.backgroundPrepared.prepare(item, qn);
    }

    @Override // com.biibiagent.app.FeedView.Host
    public void onBackgroundPrepareCancel() {
        if (this.backgroundPrepared != null) {
            this.backgroundPrepared.clear();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX INFO: renamed from: openPlayer, reason: merged with bridge method [inline-methods] and merged with bridge method [inline-methods] */
    public void lambda$showTab$7(VideoItem item, View source) {
        openPlayer(item, source, null);
    }

    private void openPlayer(VideoItem item, View source, ImmersiveFeedView.Handoff handoff) {
        openPlayer(item, source, handoff, false);
    }

    private void openPlayer(VideoItem item, View source, ImmersiveFeedView.Handoff handoff, boolean openComments) {
        if (item == null) {
            return;
        }
        if (this.loginGateView != null) {
            return;
        }
        if (this.cookies == null || !this.cookies.loggedIn()) {
            performLogout();
            return;
        }
        this.pendingPortraitAction = null;
        hidePortraitCover();
        if (this.sideLyingGesture == null || !this.sideLyingGesture.isSuppressingTap()) {
            this.playerOpening = true;
            this.root.performHapticFeedback(1);
            if (this.profileDialog != null && this.profileDialog.isShowing()) {
                this.profileDialog.hide();
                this.profileHiddenForPlayer = this.profileDialog;
            }
            if (this.overlay != null) {
                closeOverlay(false);
            }
            if (handoff == null && item.epId <= 0 && this.backgroundPrepared != null && this.root != null) {
                ImmersiveFeedView.Handoff prepared = this.backgroundPrepared.claim(
                        item, NativeTheme.quality(this));
                if (prepared != null) {
                    handoff = prepared;
                }
            }
            if (this.feed != null) {
                this.feed.onPauseFeed(true);
            }
            this.playerLandscapeSuppressed = false;
            this.playerPromptLandscape = false;
            this.playerPromptSideLying = false;
            this.playerPhysicalLandscape = false;
            this.playerPhysicalSideLying = false;
            this.playerSideLyingExitSuppressed = false;
            this.lastKnownOrientationDegrees = -1;
            resetOrientationLandscapeState();
            int startOrientation = PlaybackOrientation.requestedOrientation(PlaybackOrientation.mode(this));
            if (getRequestedOrientation() != startOrientation) {
                setRequestedOrientation(startOrientation);
            }
            if (item.epId <= 0) {
                this.api.promotePlayQuality(item, NativeTheme.quality(this));
            }
            PlayerOverlay view = new PlayerOverlay(this, this.api, this.cookies, item, source, handoff, new Runnable() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    this.f$0.lambda$openPlayer$12();
                }
            }, new LongConsumer() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda11
                @Override // java.util.function.LongConsumer
                public final void accept(long j) {
                    this.f$0.openProfile(j);
                }
            });
            view.setOnOpenVideo(new Consumer() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda22
                @Override // java.util.function.Consumer
                public final void accept(Object obj) {
                    this.f$0.lambda$openPlayer$13((VideoItem) obj);
                }
            });
            view.setRestoreDrawerOnClose(this.pendingDrawerRestore != null);
            this.overlay = view;
            this.playerOpening = false;
            updateTabBarStyle();
            refreshSystemEdgeGestures();
            int tabIndex = this.root.indexOfChild(this.tabBar);
            if (hasFullscreenPage()) {
                this.root.addView(view, new FrameLayout.LayoutParams(-1, -1));
                this.root.bringChildToFront(view);
                showPersistentDrawer();
            } else if (tabIndex >= 0) {
                this.root.addView(view, tabIndex, new FrameLayout.LayoutParams(-1, -1));
                this.root.bringChildToFront(this.tabBar);
            } else {
                this.root.addView(view, new FrameLayout.LayoutParams(-1, -1));
            }
            updateDrawerBackdropSource();
            if (this.fish != null) {
                this.fish.setHostActive(false);
            }
            view.start();
            configurePip(true);
            if (openComments) {
                view.openCommentsTab();
            }
            refreshPageOrientation();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$openPlayer$13(VideoItem value) {
        closeOverlay(false);
        lambda$showTab$7(value, null);
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX INFO: renamed from: closeOverlay, reason: merged with bridge method [inline-methods] */
    public void lambda$openPlayer$12() {
        closeOverlay(true);
    }

    private void closeOverlay(boolean allowHandback) {
        WindowInsetsController controller;
        if (this.overlay == null) {
            return;
        }
        Log.i("BiiBiiAgentBack", "closeOverlay start");
        final PlayerOverlay view = this.overlay;
        view.notifyAnalysisVideoClosed();
        boolean restoringProfile = allowHandback && this.profileHiddenForPlayer != null
            && this.profileHiddenForPlayer == this.profileDialog;
        if (restoringProfile) {
            // Re-show the owner page (a dialog window above this activity) before
            // detaching the player so the paused home feed never flashes through.
            Dialog restoreDialog = this.profileHiddenForPlayer;
            this.profileHiddenForPlayer = null;
            try {
                if (!restoreDialog.isShowing()) {
                    restoreDialog.show();
                }
            } catch (Throwable ignored) {
                restoringProfile = false;
            }
        }
        if (this.profileView != null) restoringProfile = true;
        this.overlay = null;
        this.playerLandscapeSuppressed = false;
        this.playerPromptLandscape = false;
        this.playerPromptSideLying = false;
        this.playerPhysicalLandscape = false;
        this.playerPhysicalSideLying = false;
        this.playerSideLyingExitSuppressed = false;
        this.lastKnownOrientationDegrees = -1;
        resetOrientationLandscapeState();
        this.playerOpening = false;
        configurePip(false);
        ImmersiveFeedView.Handoff handback = null;
        if (allowHandback && this.feed != null && this.feed.canAdoptImmersiveHandback(view.immersiveBvid())) {
            handback = view.takeImmersiveHandback();
        }
        if (handback != null && this.feed != null) {
            this.feed.adoptImmersiveHandback(handback);
        }
        view.releaseSharedDrawer(allowHandback);
        this.root.removeView(view);
        if (allowHandback && this.tabBar != null) this.tabBar.setHost(this.homeDrawerHost);
        updateDrawerBackdropSource();
        if (this.fish != null) {
            this.fish.setHostActive(true);
        }
        Log.i("BiiBiiAgentBack", "closeOverlay removed view");
        boolean fast = view.isFastClose();
        refreshSystemEdgeGestures();
        endPlayerOrientationTracking();
        refreshPageOrientation();
        if (fast && isLandscapeConfiguration()) {
            this.root.postDelayed(new Runnable() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda5
                @Override // java.lang.Runnable
                public final void run() {
                    this.f$0.lambda$closeOverlay$15();
                }
            }, 120L);
        }
        Log.i("BiiBiiAgentBack", "closeOverlay portrait");
        if (Build.VERSION.SDK_INT >= 30 && (controller = getWindow().getInsetsController()) != null) {
            controller.show(WindowInsets.Type.systemBars());
        }
        NativeTheme.applySystemBars(this);
        Log.i("BiiBiiAgentBack", "closeOverlay bars");
        boolean agentVisible = isAgentVisible();
        if (this.feed != null && this.currentView == this.feed && !agentVisible && !hasModuleOverlay()) {
            this.toolbarHidden = this.feed.isToolbarHidden();
        }
        if (this.tabBar != null) {
            try { this.tabBar.cancelPeekDragPreview(); } catch (Throwable ignored) {}
        }
        this.showPersistentDrawer();
        if (!agentVisible && this.feed != null && this.currentView == this.feed && !restoringProfile
            && !hasModuleOverlay()) {
            this.feed.onResumeFeed();
        }
        refreshHomeStatusBar();
        if (fast) {
            FrameLayout frameLayout = this.root;
            Objects.requireNonNull(view);
            frameLayout.postDelayed(new Runnable() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda6
                @Override // java.lang.Runnable
                public final void run() {
                    view.destroy();
                }
            }, 350L);
        } else {
            view.destroy();
            Log.i("BiiBiiAgentBack", "closeOverlay destroyed view");
        }
        if (restoringProfile) {
            if (this.feed != null && this.currentView == this.feed) {
                if (!this.feed.isFeedPaused()) {
                    this.feed.onPauseFeed();
                }
                this.profilePausedFeed = true;
            }
        }
        restoreDrawerAfterPlayer(allowHandback);
        if (allowHandback && this.tabBar != null && !shouldKeepDrawerHidden()) {
            this.tabBar.setHost(this.homeDrawerHost);
            this.tabBar.setHidden(false, false);
        }
        refreshPageOrientation();
        scheduleAgentRetentionCleanup(RETENTION_RETRY_DELAY_MS);
        Log.i("BiiBiiAgentBack", "closeOverlay end");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$closeOverlay$15() {
        if (isFinishing() || isDestroyed() || this.root == null) return;
        refreshPageOrientation();
    }

    @Override // com.biibiagent.app.PlaybackOrientation.Listener
    public void onPlaybackOrientationChanged(int mode) {
        this.playerLandscapeSuppressed = false;
        this.playerPromptLandscape = false;
        this.playerPromptSideLying = false;
        this.playerPhysicalLandscape = false;
        this.playerPhysicalSideLying = false;
        this.playerSideLyingExitSuppressed = false;
        resetOrientationLandscapeState();
        if (this.overlay != null) {
            this.overlay.setRotatePromptVisible(false);
        }
        if (this.overlay == null || !isPlayerPageVisible()) {
            refreshPageOrientation();
            return;
        }
        applyPlayerOrientationForMode();
        beginPlayerOrientationTracking();
    }

    /**
     * After the user minimizes a FREE-mode landscape player back to half-screen,
     * hold the portrait half-screen layout until the phone is physically upright
     * again. In POPUP mode the prompt is simply hidden until the next rotation.
     */
    void armPlayerLandscapeSuppression() {
        this.playerPromptLandscape = false;
        this.playerPromptSideLying = false;
        if (this.overlay != null) {
            this.overlay.setRotatePromptVisible(false);
        }
        if (PlaybackOrientation.mode(this) != PlaybackOrientation.FREE) {
            this.playerLandscapeSuppressed = false;
            beginPlayerOrientationTracking();
            return;
        }
        this.playerLandscapeSuppressed = true;
        beginPlayerOrientationTracking();
    }

    /** Called from the POPUP-mode drawer prompt: enter landscape without changing mode. */
    void enterLandscapeFromRotatePrompt() {
        if (PlaybackOrientation.mode(this) != PlaybackOrientation.POPUP) {
            return;
        }
        this.playerLandscapeSuppressed = false;
        this.playerPromptLandscape = true;
        this.playerPromptSideLying = isOrientationSideLyingState();
        int target = this.playerPromptSideLying
            ? sideLyingLandscapeOrientation()
            : landscapeOrientationForState();
        if (getRequestedOrientation() != target) {
            setRequestedOrientation(target);
        }
    }

    private void resetOrientationLandscapeState() {
        this.orientationStableState = ORIENTATION_STATE_PORTRAIT;
        this.orientationCandidateState = ORIENTATION_STATE_PORTRAIT;
        this.orientationCandidateSince = 0L;
    }

    private boolean isOrientationLandscapeState() {
        return this.orientationStableState == ORIENTATION_STATE_LANDSCAPE_90
            || this.orientationStableState == ORIENTATION_STATE_LANDSCAPE_270;
    }

    private boolean isOrientationSideLyingState() {
        return this.orientationStableState == ORIENTATION_STATE_SIDE_LYING;
    }

    private boolean isOrientationLandscapeLike() {
        return isOrientationLandscapeState() || isOrientationSideLyingState();
    }

    /**
     * In portrait orientation the old side-lying feature used the last
     * landscape direction to decide which side to lie on: flipping the phone
     * upside-down reverses the last landscape side.
     */
    private int sideLyingLandscapeOrientation() {
        if (this.lastLandscapeRotation == 0) this.lastLandscapeRotation = 1;
        return this.lastLandscapeRotation == 1
            ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
    }

    /**
     * Explicit landscape side matching the physical sensor state. Sensor 90°
     * corresponds to reverse landscape and 270° to normal landscape; using
     * these constants directly avoids the 180° flip that SENSOR_LANDSCAPE
     * could leave behind after a side-lying lock.
     */
    private int landscapeOrientationForState() {
        return this.orientationStableState == ORIENTATION_STATE_LANDSCAPE_90
            ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
    }

    /**
     * Sensor angle -> stable playback orientation state with hysteresis.
     * Landscape near 90/270, upside-down 180 as side-lying, portrait near 0.
     * Ambiguous angles keep the current state; a change must persist briefly.
     */
    private int updateOrientationState(int orientation) {
        if (orientation >= 50 && orientation <= 130) {
            this.lastLandscapeRotation = 1;
        } else if (orientation >= 230 && orientation <= 310) {
            this.lastLandscapeRotation = 2;
        }
        boolean landscape90 = orientation >= 50 && orientation <= 130;
        boolean landscape270 = orientation >= 230 && orientation <= 310;
        boolean sideLying = orientation >= 145 && orientation <= 215;
        boolean portrait = orientation <= 35 || orientation >= 325;
        int desired = this.orientationStableState;
        if (landscape90) desired = ORIENTATION_STATE_LANDSCAPE_90;
        else if (landscape270) desired = ORIENTATION_STATE_LANDSCAPE_270;
        else if (sideLying) {
            // Side-lying is only a follow-up to landscape: the phone turns from
            // sideways to upside-down portrait (~180). A direct portrait -> 180
            // flip must not jump into side-lying on its own.
            if (this.orientationStableState == ORIENTATION_STATE_LANDSCAPE_90
                || this.orientationStableState == ORIENTATION_STATE_LANDSCAPE_270) {
                desired = ORIENTATION_STATE_SIDE_LYING;
            }
        } else if (portrait) {
            desired = ORIENTATION_STATE_PORTRAIT;
        }
        long now = SystemClock.elapsedRealtime();
        if (desired != this.orientationStableState) {
            if (this.orientationCandidateSince == 0L || this.orientationCandidateState != desired) {
                this.orientationCandidateState = desired;
                this.orientationCandidateSince = now;
            } else if (now - this.orientationCandidateSince >= ORIENTATION_SWITCH_DWELL_MS) {
                this.orientationStableState = desired;
                this.orientationCandidateSince = 0L;
            }
        } else {
            this.orientationCandidateSince = 0L;
        }
        return this.orientationStableState;
    }

    /** True while the fullscreen player is still the topmost layer (page overlays may sit below it). */
    private boolean isOverlayAbovePageOverlays() {
        if (this.overlay == null) {
            return false;
        }
        if (this.root == null) {
            return true;
        }
        int overlayIndex = this.root.indexOfChild(this.overlay);
        if (this.messagesView != null && this.root.indexOfChild(this.messagesView) > overlayIndex) return false;
        if (this.settingsView != null && this.root.indexOfChild(this.settingsView) > overlayIndex) return false;
        if (this.moduleView != null && this.root.indexOfChild(this.moduleView) > overlayIndex) return false;
        if (this.profileView != null && this.root.indexOfChild(this.profileView) > overlayIndex) return false;
        return true;
    }

    private boolean isPlayerPageVisible() {
        if (this.overlay == null) {
            return false;
        }
        if (this.myView != null) {
            return false;
        }
        if ((this.messagesView != null || this.moduleView != null || this.settingsView != null
            || this.profileView != null) && !isOverlayAbovePageOverlays()) {
            return false;
        }
        if (this.profileDialog != null && this.profileDialog.isShowing()) {
            return false;
        }
        if (this.pageDialog != null && this.pageDialog.isShowing()) {
            return false;
        }
        return this.profileHiddenForPlayer == null || !this.profileHiddenForPlayer.isShowing();
    }

    /** 抖音模式 is fullscreen portrait only; the home feed never rotates to landscape. */
    private boolean isDouyinFeedRotatable() {
        return false;
    }

    /** True while the activity window itself is laid out landscape. */
    private boolean isLandscapeConfiguration() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    /**
     * Rotate to portrait before opening a non-video page from a landscape surface
     * (Douyin feed or the fullscreen player), so the page never renders in landscape.
     */
    private boolean deferPortraitNavigation(final Runnable action) {
        if (action == null || this.root == null || isFinishing() || isDestroyed()) return false;
        if (!isLandscapeConfiguration()) return false;
        if (this.pendingPortraitAction == null && !isDouyinFeedRotatable()
            && !isPlayerPageVisible()) {
            return false;
        }
        this.pendingPortraitAction = action;
        if (getRequestedOrientation() != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
        return true;
    }

    /** Opaque portrait-only cover hiding page content while a landscape window rotates back. */
    private void showPortraitCover() {
        if (this.root == null) return;
        if (this.portraitCover == null) {
            FrameLayout cover = new FrameLayout(this);
            cover.setClickable(true);
            cover.setFocusable(false);
            cover.setContentDescription("portrait");
            this.portraitCover = cover;
        }
        this.portraitCover.setBackgroundColor(NativeTheme.background(this));
        if (this.portraitCover.getParent() == null) {
            this.root.addView(this.portraitCover, new FrameLayout.LayoutParams(-1, -1));
        }
        this.portraitCover.setVisibility(View.VISIBLE);
        this.root.bringChildToFront(this.portraitCover);
    }

    private void hidePortraitCover() {
        View cover = this.portraitCover;
        if (cover == null) return;
        ViewParent parent = cover.getParent();
        if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(cover);
    }

    private void bringPortraitCoverToFrontIfNeeded() {
        if (this.root == null || this.portraitCover == null) return;
        if (this.portraitCover.getParent() == this.root && this.overlay == null
            && !isPlayerPageVisible()) {
            this.root.bringChildToFront(this.portraitCover);
        }
    }

    private void runPendingPortraitActionIfReady() {
        Runnable pending = this.pendingPortraitAction;
        if (pending == null || isLandscapeConfiguration()) return;
        this.pendingPortraitAction = null;
        pending.run();
    }

    private void refreshPageOrientation() {
        if (isDrawerExpanded()) return;
        if (!isPlayerPageVisible()) {
            boolean feedRotatable = isDouyinFeedRotatable();
            if (feedRotatable) beginPlayerOrientationTracking();
            else endPlayerOrientationTracking();
            // Reverse portrait is never requested. Douyin feed may rotate to
            // landscape through the orientation listener, all other pages stay portrait.
            int target = feedRotatable && lastKnownOrientationDegrees >= 0
                && isOrientationLandscapeState()
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
            if (target == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                // Never leave a non-video page visible in landscape while the window rotates.
                if (isLandscapeConfiguration()) showPortraitCover();
                else hidePortraitCover();
            } else {
                hidePortraitCover();
            }
            if (getRequestedOrientation() != target) {
                setRequestedOrientation(target);
            }
            return;
        }
        hidePortraitCover();
        beginPlayerOrientationTracking();
        applyPlayerOrientationForMode();
    }

    private void beginPlayerOrientationTracking() {
        if (this.playerOrientationListener == null) {
            this.playerOrientationListener = new OrientationEventListener(this, 2) {
                @Override
                public void onOrientationChanged(int orientation) {
                    if (orientation == -1) {
                        return;
                    }
                    if (MainActivity.this.isDrawerExpanded()) {
                        // A drawer is open (AI history/chat/ask/video): ignore
                        // sensor orientation completely, never rotate or prompt.
                        return;
                    }
                    MainActivity.this.lastKnownOrientationDegrees = orientation;
                    MainActivity.this.updateOrientationState(orientation);
                    boolean landscape = MainActivity.this.isOrientationLandscapeState();
                    boolean sideLying = MainActivity.this.isOrientationSideLyingState();
                    boolean landscapeLike = landscape || sideLying;
                    if (MainActivity.this.overlay == null) {
                        if (!MainActivity.this.isDouyinFeedRotatable()) return;
                        int target = landscape
                            ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
                        if (MainActivity.this.getRequestedOrientation() != target) {
                            MainActivity.this.setRequestedOrientation(target);
                        }
                        return;
                    }
                    boolean popupMode = PlaybackOrientation.mode(MainActivity.this) == PlaybackOrientation.POPUP;
                    boolean uprightPortrait = orientation < 35 || orientation >= 325;
                    if (popupMode) {
                        if (MainActivity.this.playerPromptLandscape) {
                            // Landscape was entered by tapping the POPUP prompt. In
                            // popup mode it must return to proper upright portrait when:
                            //  - the phone is physically upright again, or
                            //  - a side-lying session ends because the phone moved from
                            //    upside-down portrait (~180) back to landscape. Do NOT
                            //    auto-enter landscape there; popup mode only rotates after
                            //    the user taps a prompt.
                            boolean sideLyingSessionEnded = MainActivity.this.playerPromptSideLying
                                && MainActivity.this.orientationStableState != ORIENTATION_STATE_SIDE_LYING;
                            if (uprightPortrait || sideLyingSessionEnded) {
                                MainActivity.this.playerPromptLandscape = false;
                                MainActivity.this.playerPromptSideLying = false;
                                MainActivity.this.playerPhysicalLandscape = false;
                                MainActivity.this.playerPhysicalSideLying = false;
                                MainActivity.this.playerSideLyingExitSuppressed =
                                    sideLyingSessionEnded && !uprightPortrait;
                                MainActivity.this.playerLandscapeSuppressed = false;
                                // Returning to portrait from prompt-entered landscape:
                                // clear the latched orientation immediately so the
                                // portrait relayout cannot briefly show the pink prompt.
                                MainActivity.this.resetOrientationLandscapeState();
                                if (MainActivity.this.overlay != null) {
                                    MainActivity.this.overlay.setRotatePromptVisible(false);
                                }
                                MainActivity.this.applyPlayerOrientationForMode();
                                MainActivity.this.beginPlayerOrientationTracking();
                            } else {
                                // Normal prompt landscape -> upside-down portrait (~180)
                                // follows into side-lying (opposite landscape side).
                                // While still in normal landscape, a change between the
                                // two physical landscape sides is tracked too.
                                boolean wantSideLying = MainActivity.this.orientationStableState
                                    == ORIENTATION_STATE_SIDE_LYING;
                                MainActivity.this.playerPromptSideLying = wantSideLying;
                                MainActivity.this.applyPlayerOrientationForMode();
                            }
                            return;
                        }
                        if (MainActivity.this.playerSideLyingExitSuppressed) {
                            // Side-lying was entered from a 180° prompt and the phone
                            // just went back to physical landscape: return to portrait
                            // without immediately asking "横屏观看". Re-arm only after
                            // the phone is upright again.
                            if (uprightPortrait) {
                                MainActivity.this.playerSideLyingExitSuppressed = false;
                            }
                            return;
                        }
                        if (landscapeLike && !isLandscapeConfiguration()) {
                            int rotation = sideLying ? 180
                                : (MainActivity.this.orientationStableState == ORIENTATION_STATE_LANDSCAPE_270 ? 270 : 90);
                            boolean kindChanged = MainActivity.this.playerPhysicalLandscape
                                && MainActivity.this.playerPhysicalSideLying != sideLying;
                            if (!MainActivity.this.playerPhysicalLandscape || kindChanged) {
                                MainActivity.this.playerPhysicalLandscape = true;
                                MainActivity.this.playerPhysicalSideLying = sideLying;
                                if (MainActivity.this.overlay != null) {
                                    MainActivity.this.overlay.setRotatePromptVisible(true, rotation);
                                }
                            } else if (MainActivity.this.overlay != null) {
                                MainActivity.this.overlay.updateRotatePromptRotation(rotation);
                            }
                        } else if (MainActivity.this.playerPhysicalLandscape
                            && MainActivity.this.orientationStableState == ORIENTATION_STATE_PORTRAIT) {
                            // Only returning to upright portrait resets the prompt for the next rotation.
                            MainActivity.this.playerPhysicalLandscape = false;
                            MainActivity.this.playerPhysicalSideLying = false;
                            MainActivity.this.playerSideLyingExitSuppressed = false;
                            if (MainActivity.this.overlay != null) {
                                MainActivity.this.overlay.setRotatePromptVisible(false);
                            }
                        }
                        return;
                    }
                    // FREE mode: portrait upright stays portrait; sideways rotates to
                    // landscape; upside-down portrait automatically enters side-lying
                    // landscape using the opposite side of the last landscape direction.
                    if (MainActivity.this.playerLandscapeSuppressed) {
                        if (landscapeLike) return;
                        MainActivity.this.playerLandscapeSuppressed = false;
                        MainActivity.this.applyPlayerOrientationForMode();
                        MainActivity.this.beginPlayerOrientationTracking();
                        return;
                    }
                    MainActivity.this.applyPlayerOrientationForMode();
                }
            };
        }
        boolean need = this.overlay != null || isDouyinFeedRotatable();
        if (need && this.playerOrientationListener.canDetectOrientation()) {
            this.playerOrientationListener.enable();
        } else {
            this.playerOrientationListener.disable();
        }
    }

    private void endPlayerOrientationTracking() {
        if (this.playerOrientationListener != null) {
            this.playerOrientationListener.disable();
        }
    }

    /**
     * Single source of truth for player orientation: FREE follows system sensor
     * rotation; POPUP stays portrait until the drawer prompt is clicked.
     */
    private void applyPlayerOrientationForMode() {
        if (this.overlay == null || isDrawerExpanded()) {
            return;
        }
        if (this.playerLandscapeSuppressed) {
            if (getRequestedOrientation() != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            }
            return;
        }
        int target;
        if (this.playerPromptLandscape) {
            target = this.playerPromptSideLying
                ? sideLyingLandscapeOrientation()
                : landscapeOrientationForState();
        } else if (PlaybackOrientation.mode(this) == PlaybackOrientation.POPUP) {
            target = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        } else if (this.lastKnownOrientationDegrees >= 0 && this.orientationStableState == ORIENTATION_STATE_SIDE_LYING) {
            target = sideLyingLandscapeOrientation();
        } else if (this.lastKnownOrientationDegrees >= 0 && this.isOrientationLandscapeState()) {
            // Explicit side instead of SENSOR_LANDSCAPE: switching away from a
            // locked side-lying orientation must reliably flip the window to
            // the physical landscape side the user has returned to.
            target = landscapeOrientationForState();
        } else {
            target = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        }
        if (getRequestedOrientation() != target) {
            setRequestedOrientation(target);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openArticle(long cvid, String title) {
        if (cvid <= 0) {
            return;
        }
        SideLyingDialog dialog = new SideLyingDialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        Objects.requireNonNull(dialog);
        final ArticleView view = new ArticleView(this, cvid, title, new MainActivity$$ExternalSyntheticLambda32(dialog));
        dialog.setContentView(view);
        this.pageDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda34
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                if (MainActivity.this.pageDialog == dialog) {
                    MainActivity.this.pageDialog = null;
                }
                view.destroy();
                refreshPageOrientation();
            }
        });
        endPlayerOrientationTracking();
        setRequestedOrientation(1);
        dialog.show();
        refreshPageOrientation();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openLink(String url, String title) {
        if (url == null || url.isEmpty()) {
            return;
        }
        SideLyingDialog dialog = new SideLyingDialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        Objects.requireNonNull(dialog);
        final ArticleView view = new ArticleView(this, url, title, new MainActivity$$ExternalSyntheticLambda32(dialog));
        dialog.setContentView(view);
        this.pageDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda33
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                if (MainActivity.this.pageDialog == dialog) {
                    MainActivity.this.pageDialog = null;
                }
                view.destroy();
                refreshPageOrientation();
            }
        });
        endPlayerOrientationTracking();
        setRequestedOrientation(1);
        dialog.show();
        refreshPageOrientation();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openProfile(long mid) {
        if (mid <= 0) {
            return;
        }
        if (this.sideLyingGesture != null && this.sideLyingGesture.isSuppressingTap()) {
            return;
        }
        if (this.loginGateView != null) {
            return;
        }
        if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.openProfile(mid);
            }
        })) {
            return;
        }
        if (this.profileView != null && this.profileMid == mid) {
            this.showPersistentDrawer();
            return;
        }
        if (this.overlay != null) {
            this.overlay.pauseForProfile();
        } else if (this.feed != null && this.currentView == this.feed && !this.feed.isFeedPaused()) {
            this.feed.onPauseFeed();
            this.profilePausedFeed = true;
        }
        removeOverlayForPageSwitch(true);
        final VideoListView view = new VideoListView(this, this.extras, VideoListView.Mode.SPACE, mid, new VideoListView.OnOpen() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda20
            @Override // com.biibiagent.app.VideoListView.OnOpen
            public final void open(VideoItem videoItem, View view2) {
                this.f$0.lambda$openProfile$18(videoItem, view2);
            }
        }, new MainActivity$$ExternalSyntheticLambda21(this));
        view.setOnMessage(new VideoListView.OnMessage() {
            @Override // com.biibiagent.app.VideoListView.OnMessage
            public void open(long mid2, String name, String face) {
                MainActivity.this.openProfileConversation(mid2, name, face);
            }
        });
        this.profileView = view;
        this.profileMid = mid;
        addOverlayBelowDrawer(view);
        animatePageIn(view);
        refreshPageOrientation();
        refreshSystemEdgeGestures();
        refreshHomeStatusBar();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$openProfile$18(VideoItem videoItem, View view2) {
        openPlayer(videoItem, view2, null);
    }

    public void closeProfileView() {
        if (this.profileView == null) {
            return;
        }
        final VideoListView view = this.profileView;
        this.profileView = null;
        this.profileMid = 0L;
        animatePageOut(view, new Runnable() {
            @Override
            public void run() {
                if (root != null) root.removeView(view);
                try {
                    view.destroy();
                } catch (Throwable ignored) {
                }
                if (overlay != null) {
                    // Drop any UP AI drawer and give the shared drawer back to the player.
                    if (tabBar != null && tabBar.isExpanded()) tabBar.collapse();
                    overlay.reclaimSharedDrawer();
                }
                showPersistentDrawer();
                refreshSystemEdgeGestures();
                refreshHomeStatusBar();
                refreshPageOrientation();
                if (overlay != null) {
                    profilePausedFeed = false;
                    overlay.resumeAfterProfile();
                } else if (profilePausedFeed) {
                    profilePausedFeed = false;
                    if (feed != null && currentView == feed && myView == null && !hasModuleOverlay()
                        && !searchVisible && !isAgentVisible()) {
                        feed.onResumeFeed();
                    }
                }
            }
        });
    }

    @Override // com.biibiagent.app.MyView.Host
    public void openModule(ModuleView.Type type, long targetId, String title) {
        if (type == ModuleView.Type.MESSAGES) {
            closeMyView();
            openMessagesView();
        } else if (type == ModuleView.Type.DYNAMIC) {
            closeMyView();
            showTab(1);
        } else {
            openModuleView(type, targetId, title);
        }
    }

    @Override // com.biibiagent.app.MyView.Host
    public void openFish() {
        closeMyView();
        openAgentView();
    }

    @Override // com.biibiagent.app.MyView.Host
    public void openSettings() {
        closeMyView();
        showSettings();
    }

    @Override // com.biibiagent.app.MyView.Host
    public void closeMy() {
        closeMyView();
    }

    @Override // com.biibiagent.app.MyView.Host
    public void logout() {
        performLogout();
    }

    private void openMyView() {
        if (this.myView != null) {
            return;
        }
        if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.openMyView();
            }
        })) {
            return;
        }
        MyView view = new MyView(this, this.api, this.extras, this.cookies, this);
        this.myView = view;
        view.setTranslationX(-getResources().getDisplayMetrics().widthPixels);
        this.root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        view.animate().translationX(0.0f).setDuration(240L).start();
        refreshPageOrientation();
        this.showPersistentDrawer();
        refreshSystemEdgeGestures();
        if (this.feed != null) {
            this.feed.onPauseFeed();
        }
        refreshHomeStatusBar();
        // "我的" page tour was removed.
    }

    private void closeMyView() {
        if (this.myView == null) {
            return;
        }
        final MyView view = this.myView;
        this.myView = null;
        view.animate().translationX(-getResources().getDisplayMetrics().widthPixels).setDuration(200L).withEndAction(new Runnable() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.lambda$closeMyView$20(view);
            }
        }).start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$closeMyView$20(MyView view) {
        this.root.removeView(view);
        view.destroy();
        this.showPersistentDrawer();
        if (this.feed != null && this.currentView == this.feed) {
            this.feed.onResumeFeed();
        }
        refreshHomeStatusBar();
        refreshSystemEdgeGestures();
        refreshPageOrientation();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openModuleView(final ModuleView.Type type, final long targetId, final String title) {
        if (type == ModuleView.Type.WATCH_LATER) {
            openLibraryPage("watch_later");
            return;
        }
        if (type == ModuleView.Type.MESSAGES) {
            openMessagesView();
            return;
        }
        if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.openModuleView(type, targetId, title);
            }
        })) {
            return;
        }
        removeOverlayForPageSwitch(true);
        final ModuleView view = createModuleView(type, targetId, title, false);
        this.moduleView = view;
        if (view.isFullscreenPage()) {
            addFullscreenPage(view);
        } else {
            addOverlayBelowDrawer(view);
        }
        refreshPageOrientation();
        animatePageIn(view);
        refreshSystemEdgeGestures();
        if (this.feed != null) {
            this.feed.onPauseFeed();
        }
        refreshHomeStatusBar();
        // Per-module page-tour bubbles were removed.
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeModuleView() {
        if (this.moduleView == null) {
            return;
        }
        final ModuleView view = this.moduleView;
        this.moduleView = null;
        animatePageOut(view, new Runnable() {
            @Override
            public void run() {
                if (root != null) root.removeView(view);
                try {
                    view.destroy();
                } catch (Throwable ignored) {
                }
                showPersistentDrawer();
                refreshSystemEdgeGestures();
                refreshHomeStatusBar();
                refreshPageOrientation();
                if (feed != null && currentView == feed && overlay == null && myView == null
                    && !hasModuleOverlay() && !searchVisible && !isAgentVisible()) {
                    feed.onResumeFeed();
                }
            }
        });
    }

    private void openLibraryPage(String initialTab) {
        if (this.messagesView != null) closeMessagesView();
        if (this.settingsView != null) closeSettingsView();
        if (this.moduleView != null) closeModuleView();
        if (this.profileView != null) closeProfileView();
        if (this.libraryDrawer != null) {
            this.libraryDrawer.destroy();
            if (this.root != null) this.root.removeView(this.libraryDrawer);
            this.libraryDrawer = null;
        }
        if (isFinishing() || isDestroyed() || this.root == null) return;
        OfflineDownloadView view = new OfflineDownloadView(this, this.extras, new OfflineDownloadView.Listener() {
            @Override
            public void onOpenVideo(VideoItem item) {
                // Keep the library page underneath so closing the player returns to
                // the exact same tab, scroll position and open series submenu.
                if (item != null && item.bvid != null && !item.bvid.isEmpty()) {
                    MainActivity.this.lambda$showTab$7(item, null);
                }
            }
        }, initialTab);
        this.libraryDrawer = view;
        addFullscreenPage(view);
        animatePageIn(view);
        refreshPageOrientation();
        refreshSystemEdgeGestures();
        if (this.feed != null) this.feed.onPauseFeed();
        refreshHomeStatusBar();
    }

    private void closeLibraryDrawer() {
        if (this.libraryDrawer == null) return;
        final OfflineDownloadView view = this.libraryDrawer;
        this.libraryDrawer = null;
        if (this.root == null) {
            view.destroy();
            return;
        }
        animatePageOut(view, new Runnable() {
            @Override
            public void run() {
                if (root != null) root.removeView(view);
                try {
                    view.destroy();
                } catch (Throwable ignored) {
                }
                if (overlay == null && (currentView != feed || currentTabIndex != 0)) {
                    showTab(0);
                } else {
                    showPersistentDrawer();
                }
                refreshSystemEdgeGestures();
                refreshHomeStatusBar();
                refreshPageOrientation();
                if (feed != null && currentView == feed && overlay == null && myView == null
                    && !hasModuleOverlay() && !searchVisible && !isAgentVisible()) {
                    feed.onResumeFeed();
                }
            }
        });
    }

    private void openProfileConversation(long mid, String name, String face) {
        openMessagesView(mid, name, face);
        if (this.overlay != null) {
            this.overlay.pauseForProfile();
        }
    }

    private void openMessagesView() {
        openMessagesView(MessagesView.TAB_DM);
    }

    private void openMessagesView(int initialTab) {
        openMessagesView(initialTab, 0L, "", "");
    }

    private void openMessagesView(long talkerId, String name, String face) {
        openMessagesView(MessagesView.TAB_DM, talkerId, name, face);
    }

    private void openMessagesView(final int initialTab, final long talkerId, final String name, final String face) {
        if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.openMessagesView(initialTab, talkerId, name, face);
            }
        })) {
            return;
        }
        removeOverlayForPageSwitch(true);
        MessagesView view = new MessagesView(this, this.extras, this.cookies, new MessagesView.Listener() {
            @Override // com.biibiagent.app.MessagesView.Listener
            public void onClose() {
                MainActivity.this.closeMessagesView();
            }

            @Override // com.biibiagent.app.MessagesView.Listener
            public void onLogin() {
                MainActivity.this.showLogin();
            }
        }, initialTab);
        this.messagesView = view;
        addOverlayBelowDrawer(view);
        refreshPageOrientation();
        animatePageIn(view);
        refreshSystemEdgeGestures();
        if (this.feed != null) {
            this.feed.onPauseFeed();
        }
        refreshHomeStatusBar();
        if (talkerId > 0) {
            view.openConversation(talkerId, name, face);
        }
    }

    private void closeMessagesView() {
        if (this.messagesView == null) {
            return;
        }
        final MessagesView view = this.messagesView;
        this.messagesView = null;
        animatePageOut(view, new Runnable() {
            @Override
            public void run() {
                if (root != null) root.removeView(view);
                try {
                    view.destroy();
                } catch (Throwable ignored) {
                }
                showPersistentDrawer();
                refreshSystemEdgeGestures();
                refreshHomeStatusBar();
                refreshPageOrientation();
                if (overlay != null) {
                    profilePausedFeed = false;
                    overlay.resumeAfterProfile();
                } else if (profilePausedFeed) {
                    profilePausedFeed = false;
                    if (feed != null && currentView == feed && myView == null && !hasModuleOverlay()
                        && !searchVisible && !isAgentVisible()) {
                        feed.onResumeFeed();
                    }
                } else if (feed != null && currentView == feed && overlay == null
                    && myView == null && !hasModuleOverlay() && !searchVisible && !isAgentVisible()) {
                    feed.onResumeFeed();
                }
            }
        });
    }

    private boolean hasModuleOverlay() {
        return this.moduleView != null || this.messagesView != null
            || this.settingsView != null || this.profileView != null;
    }

    private void bringModuleOverlayToFront() {
        View view = this.settingsView != null ? this.settingsView
            : (this.messagesView != null ? this.messagesView
            : (this.moduleView != null ? this.moduleView : this.profileView));
        if (view != null && this.root != null) {
            this.root.bringChildToFront(view);
            if (this.tabBar != null && !shouldKeepDrawerHidden()) this.root.bringChildToFront(this.tabBar);
            bringPortraitCoverToFrontIfNeeded();
        }
    }

    /** Smooth shared enter/exit motion for full-page drawer-hosted surfaces. */
    private void animatePageIn(View view) {
        if (view == null) return;
        view.animate().cancel();
        view.setAlpha(0f);
        view.setTranslationY(NativeTheme.dp(this, 16.0f));
        view.animate().alpha(1f).translationY(0f).setDuration(260L)
            .setInterpolator(DrawerMotion.easeOut()).start();
    }

    private void animatePageOut(View view, final Runnable endAction) {
        if (view == null) {
            if (endAction != null) endAction.run();
            return;
        }
        view.animate().cancel();
        view.animate().alpha(0f).translationY(NativeTheme.dp(this, 12.0f)).setDuration(170L)
            .setInterpolator(DrawerMotion.easeOut())
            .withEndAction(new Runnable() {
                @Override
                public void run() {
                    if (endAction != null) endAction.run();
                }
            }).start();
    }

    /** Remove any standalone overlay page immediately (used when switching page kinds). */
    private void removeOverlayForPageSwitch(boolean includeProfile) {
        if (this.libraryDrawer != null) {
            OfflineDownloadView view = this.libraryDrawer;
            this.libraryDrawer = null;
            if (this.root != null) this.root.removeView(view);
            try {
                view.destroy();
            } catch (Throwable ignored) {
            }
        }
        if (this.settingsView != null) {
            SettingsHomeView view = this.settingsView;
            this.settingsView = null;
            if (this.root != null) this.root.removeView(view);
        }
        if (this.messagesView != null) {
            MessagesView view = this.messagesView;
            this.messagesView = null;
            if (this.root != null) this.root.removeView(view);
            try {
                view.destroy();
            } catch (Throwable ignored) {
            }
        }
        if (this.moduleView != null) {
            ModuleView view = this.moduleView;
            this.moduleView = null;
            if (this.root != null) this.root.removeView(view);
            try {
                view.destroy();
            } catch (Throwable ignored) {
            }
        }
        if (includeProfile && this.profileView != null) {
            VideoListView view = this.profileView;
            this.profileView = null;
            this.profileMid = 0L;
            if (this.root != null) this.root.removeView(view);
            try {
                view.destroy();
            } catch (Throwable ignored) {
            }
        }
    }

    private void addOverlayBelowDrawer(View view) {
        if (this.root == null || view == null) return;
        int tabIndex = this.tabBar == null ? -1 : this.root.indexOfChild(this.tabBar);
        if (tabIndex >= 0) {
            this.root.addView(view, tabIndex, new FrameLayout.LayoutParams(-1, -1));
        } else {
            this.root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        }
        this.showPersistentDrawer();
    }

    /** Fullscreen pages hide the bottom drawer completely and return via system back. */
    private void addFullscreenPage(View view) {
        if (this.root == null || view == null) return;
        this.root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        this.root.bringChildToFront(view);
        if (this.tabBar != null) {
            this.tabBar.setHidden(true, false);
        }
    }

    private void cycleFeedLayout(int direction) {
        if (this.currentView != this.feed || this.feed == null) {
            return;
        }
        int count = HomeFeedLayout.displayModes.length;
        int index = HomeFeedLayout.displayIndex(this);
        int next = index + (direction < 0 ? -1 : 1);
        next = ((next % count) + count) % count;
        int mode = HomeFeedLayout.modeAtDisplayIndex(next);
        HomeFeedLayout.setMode(this, mode);
        this.feed.applyFeedLayoutMode(mode);
        updateTabBarStyle();
    }

    private String tourKeyForEntry(String id) {
        if (id == null || id.isEmpty()) return "";
        switch (id) {
            case "settings":
                return "";
            case "favorites":
            case "history":
            case "watch_later":
            case "messages":
                return "";
            default:
                return "module_" + id;
        }
    }

    private String tourKeyForModule(ModuleView.Type type) {
        if (type == null) return "";
        switch (type) {
            case FAVORITES:
            case HISTORY:
            case WATCH_LATER:
            case MESSAGES:
                return "";
            default:
                return "module_" + type.name().toLowerCase(Locale.ROOT);
        }
    }

    private void maybeShowHomeTutorial() {
        if (isFinishing() || isDestroyed() || this.loginGateView != null || this.root == null) {
            return;
        }
        if (this.currentView != this.feed || this.overlay != null || this.myView != null
            || hasModuleOverlay() || isAgentVisible() || this.playerOpening) {
            return;
        }
        if (this.homeGuide != null) {
            return;
        }
        if (this.tutorialView != null || this.homeGuide != null) {
            return;
        }
        // The three home setup pages are manual introductions opened from
        // Settings now; only the feed swipe-up gesture tour stays automatic.
        if (!TutorialSettings.seen(this, PageTourView.TOUR_FEED)
            || PageTourView.TOUR_FEED.equals(this.pendingTourKey)) {
            maybeShowPageTour(PageTourView.TOUR_FEED, "");
        }
    }

    private void maybeShowHomeGuide(final int startPage) {
        if (this.homeGuide != null || this.root == null || this.feed == null) {
            return;
        }
        if (isFinishing() || isDestroyed() || this.loginGateView != null) {
            return;
        }
        if (this.currentView != this.feed || this.overlay != null || this.myView != null
            || hasModuleOverlay() || isAgentVisible() || this.playerOpening
            || this.tutorialView != null || this.searchVisible) {
            return;
        }
        if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.maybeShowHomeGuide(startPage);
            }
        })) {
            return;
        }
        if (startPage == 0) {
            if (TutorialSettings.seen(this, HomeModeGuideView.KEY)) {
                return;
            }
            if (!this.pendingTourKey.isEmpty() && !PageTourView.TOUR_FEED.equals(this.pendingTourKey)) {
                return;
            }
            if (PageTourView.TOUR_FEED.equals(this.pendingTourKey)) {
                this.pendingTourKey = "";
            }
        } else {
            String key = startPage == 1 ? HomeSearchGuideView.KEY : HomeFrictionlessGuideView.KEY;
            if (TutorialSettings.seen(this, key)) {
                return;
            }
            if (!this.pendingTourKey.isEmpty()) {
                return;
            }
        }
        HomeGuidePagerView view = new HomeGuidePagerView(this, startPage,
            new HomeGuidePagerView.Listener() {
                @Override
                public void onFinish(HomeGuidePagerView v) {
                    MainActivity.this.finishHomeGuide(v);
                }
            });
        this.homeGuide = view;
        this.root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        view.setElevation(NativeTheme.dp(this, 60.0f));
        this.root.bringChildToFront(view);
        refreshPageOrientation();
        if (this.feed != null && this.currentView == this.feed && this.overlay == null) {
            this.feed.onPauseFeed();
        }
    }

    private void finishHomeGuide(HomeGuidePagerView view) {
        if (this.homeGuide == null || (view != null && this.homeGuide != view)) {
            return;
        }
        HomeGuidePagerView guide = this.homeGuide;
        this.homeGuide = null;
        if (this.root != null) {
            this.root.removeView(guide);
        }
        guide.destroy();
        TutorialSettings.markSeen(this, HomeModeGuideView.KEY);
        TutorialSettings.markSeen(this, HomeSearchGuideView.KEY);
        TutorialSettings.markSeen(this, HomeFrictionlessGuideView.KEY);
        int mode = HomeFeedLayout.mode(this);
        if (this.feed != null) {
            this.feed.applyFeedLayoutMode(mode);
        }
        updateTabBarStyle();
        refreshPageOrientation();
        if (this.feed != null && this.currentView == this.feed && this.overlay == null
            && this.myView == null && !hasModuleOverlay() && !isAgentVisible()
            && !this.playerOpening && !this.searchVisible
            && this.messagesView == null && this.moduleView == null) {
            this.feed.onResumeFeed();
        }
        refreshSystemEdgeGestures();
        refreshHomeStatusBar();
        if (this.feedReady && this.root != null
            && !TutorialSettings.seen(this, PageTourView.TOUR_FEED)) {
            this.root.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && !isDestroyed() && MainActivity.this.root != null
                        && MainActivity.this.currentView == MainActivity.this.feed
                        && MainActivity.this.homeGuide == null
                        && MainActivity.this.tutorialView == null
                        && MainActivity.this.overlay == null && MainActivity.this.myView == null
                        && !MainActivity.this.hasModuleOverlay()
                        && !MainActivity.this.isAgentVisible()) {
                        MainActivity.this.maybeShowPageTour(PageTourView.TOUR_FEED, "");
                    }
                }
            }, 160L);
        }
    }

    private void maybeShowPageTour(String key, String title) {
        if (key == null || key.isEmpty() || this.loginGateView != null || this.homeGuide != null
            || this.root == null || isFinishing() || isDestroyed()) {
            return;
        }
        boolean force = key.equals(this.pendingTourKey);
        if (!this.pendingTourKey.isEmpty() && !force) {
            // A replay from Settings is navigating to its target; don't let
            // intermediate pages steal the guide.
            return;
        }
        if (!force && (this.tutorialView != null || TutorialSettings.seen(this, key))) {
            return;
        }
        if (force) {
            this.pendingTourKey = "";
        }
        showPageTourNow(key, title, true);
    }

    private void showPageTourNow(final String key, final String title, final boolean markSeen) {
        if (key == null || key.isEmpty() || this.root == null || this.loginGateView != null
            || isFinishing() || isDestroyed()) {
            return;
        }
        if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.showPageTourNow(key, title, markSeen);
            }
        })) {
            return;
        }
        if (this.tutorialView != null) discardTutorial();
        if (PageTourView.TOUR_FEED.equals(key) && this.tabBar != null) {
            this.tabBar.setExpanded(false, false);
            this.feedTourExpanded = false;
        }
        List<PageTourView.Step> steps = buildTourSteps(key, title);
        PageTourView view = new PageTourView(this, key, title, steps, new PageTourView.Listener() {
            @Override
            public void onDismiss(String dismissedKey) {
                MainActivity.this.finishPageTour(dismissedKey, markSeen);
            }

            @Override
            public void onSwipeProgress(String k, float progress) {
                if (PageTourView.TOUR_FEED.equals(k) && MainActivity.this.tabBar != null
                    && MainActivity.this.currentView == MainActivity.this.feed
                    && MainActivity.this.overlay == null) {
                    if (progress <= 0.001f) {
                        MainActivity.this.tabBar.setExpanded(false, true);
                    } else {
                        MainActivity.this.tabBar.previewExpansion(progress);
                    }
                }
            }

            @Override
            public void onSwipeUp(String k) {
                if (!PageTourView.TOUR_FEED.equals(k)) return;
                MainActivity.this.feedTourExpanded = true;
                if (MainActivity.this.tabBar != null) {
                    MainActivity.this.tabBar.setExpanded(true, true);
                }
                if (MainActivity.this.tutorialView != null) {
                    MainActivity.this.finishPageTour(k, true);
                }
            }
        });
        this.tutorialView = view;
        this.root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        view.setElevation(NativeTheme.dp(this, 40.0f));
        this.root.bringChildToFront(view);
        refreshPageOrientation();
        if (this.overlay != null) {
            this.overlay.pauseForProfile();
        } else if (this.feed != null && this.currentView == this.feed && !isAgentVisible()) {
            this.feed.onPauseFeed();
        }
    }

    private List<PageTourView.Step> buildTourSteps(String key, String title) {
        List<PageTourView.Step> steps = new ArrayList<>();
        switch (key) {
            case PageTourView.TOUR_FEED:
                if (this.tabBar != null) {
                    steps.add(new PageTourView.Step(
                        "上滑展示更多页面",
                        "上滑展示更多功能",
                        this.tabBar.peekAnchor()));
                }
                break;
            case PageTourView.TOUR_MY:
                if (this.myView != null) {
                    steps.add(new PageTourView.Step(
                        "常用入口",
                        "主页模块、播放、弹幕、外观、屏蔽、智能云屏蔽、优化都在列表里，点任意一行进入对应设置。",
                        this.myView.tourFirstRow()));
                    steps.add(new PageTourView.Step(
                        "账号",
                        "底部显示当前登录账号和昵称，点右侧按钮查看账号信息或登录 / 退出。",
                        this.myView.tourAccountBar()));
                }
                break;
            default:
                if (key != null && key.startsWith("module_")) {
                    addModuleTourSteps(steps, key, title,
                        "上下滑动浏览，滑到底自动加载更多；点任意一行视频直接进入播放器。");
                }
                break;
        }
        if (steps.isEmpty()) {
            String fallbackTitle = (title == null || title.trim().isEmpty())
                ? PageTourView.replayLabel(key) : title.trim();
            steps.add(new PageTourView.Step(fallbackTitle, "熟悉界面后就可以开始使用了。", null));
        }
        return steps;
    }

    private void addModuleTourSteps(List<PageTourView.Step> steps, String key, String title, String listDetail) {
        ModuleView mv = null;
        if (this.moduleView != null) {
            mv = this.moduleView;
        } else if (this.fourthView instanceof ModuleView) {
            mv = (ModuleView) this.fourthView;
        }
        String label = (title == null || title.trim().isEmpty())
            ? PageTourView.replayLabel(key) : title.trim();
        if (mv != null && mv.tourHeader() != null) {
            String detail = (mv.hasFilters()
                ? "顶部是返回、标题和筛选标签；" : "顶部是返回和栏目标题；") + listDetail;
            steps.add(new PageTourView.Step(label, detail, mv.tourHeader()));
        } else {
            steps.add(new PageTourView.Step(label, listDetail, null));
        }
    }

    private void finishPageTour(String key, boolean markSeen) {
        if (markSeen && key != null && !key.isEmpty()) {
            TutorialSettings.markSeen(this, key);
        }
        boolean hadOverlay = this.overlay != null;
        if (PageTourView.TOUR_FEED.equals(key)) {
            boolean expandedBySwipe = this.feedTourExpanded;
            this.feedTourExpanded = false;
            if (!expandedBySwipe && this.tabBar != null && this.overlay == null && this.currentView == this.feed) {
                this.tabBar.setExpanded(false, true);
            }
        }
        discardTutorial();
        if (hadOverlay && this.overlay != null) {
            this.overlay.resumeAfterProfile();
            return;
        }
        if (this.feed != null && this.currentView == this.feed && this.overlay == null
            && this.myView == null && !hasModuleOverlay() && !isAgentVisible() && !this.searchVisible
            && this.messagesView == null && this.moduleView == null) {
            this.feed.onResumeFeed();
        }
    }

    private void discardTutorial() {
        if (this.homeGuide != null) {
            HomeGuidePagerView guide = this.homeGuide;
            this.homeGuide = null;
            if (this.root != null) {
                this.root.removeView(guide);
            }
            guide.destroy();
        }
        if (this.tutorialView == null) return;
        PageTourView view = this.tutorialView;
        this.tutorialView = null;
        if (this.root != null) this.root.removeView(view);
        view.destroy();
        refreshPageOrientation();
    }

    private void showTutorialPicker() {
        final String[] keys = PageTourView.replayKeys();
        final String[] labels = new String[keys.length + 1];
        for (int i = 0; i < keys.length; i += 1) labels[i] = PageTourView.replayLabel(keys[i]);
        labels[keys.length] = "重置全部页面引导";
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("使用教程")
            .setItems(labels, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    if (which == keys.length) {
                        MainActivity.this.pendingTourKey = "";
                        TutorialSettings.resetAll(MainActivity.this);
                        return;
                    }
                    MainActivity.this.replayPageTour(keys[which]);
                }
            })
            .create();
        dialog.show();
    }

    private void replayPageTour(final String key) {
        if (key == null || key.isEmpty() || this.root == null) return;
        if (PageTourView.TOUR_PLAYER.equals(key)) {
            TutorialSettings.markUnseen(this, key);
            Toast.makeText(this, "播放任意视频时会自动显示播放器引导", Toast.LENGTH_LONG).show();
            return;
        }
        if (PageTourView.TOUR_FEED.equals(key)) {
            TutorialSettings.markUnseen(this, key);
            TutorialSettings.markUnseen(this, HomeModeGuideView.KEY);
        }
        this.pendingTourKey = key;
        this.root.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (key.equals(MainActivity.this.pendingTourKey)) {
                    MainActivity.this.pendingTourKey = "";
                }
            }
        }, 4200L);
        this.root.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed() || MainActivity.this.root == null
                    || MainActivity.this.loginGateView != null) {
                    MainActivity.this.pendingTourKey = "";
                    return;
                }
                MainActivity.this.navigateForTourReplay(key);
            }
        }, 180L);
    }

    private void navigateForTourReplay(final String key) {
        if (PageTourView.TOUR_FEED.equals(key)) {
            showTab(0);
            if (this.homeGuide == null) {
                maybeShowPageTour(key, "");
            }
        } else if (PageTourView.TOUR_MY.equals(key)) {
            openMyView();
            maybeShowPageTour(key, "");
        }
    }

    private void showSettings() {
        if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.showSettings();
            }
        })) {
            return;
        }
        closeMyView();
        this.currentEntryId = "settings";
        if (this.tabBar != null) this.tabBar.selectId("settings", false);
        if (this.settingsView != null) {
            if (this.root != null) {
                this.root.bringChildToFront(this.settingsView);
                this.settingsView.animate().cancel();
                this.settingsView.setAlpha(1f);
                this.settingsView.setTranslationY(0f);
            }
            this.settingsView.onOpenedAgain();
            showPersistentDrawer();
            return;
        }
        if (this.messagesView != null) closeMessagesView();
        if (this.moduleView != null) closeModuleView();
        if (this.profileView != null) closeProfileView();
        SettingsHomeView view = new SettingsHomeView(this, this);
        this.settingsView = view;
        addOverlayBelowDrawer(view);
        animatePageIn(view);
        refreshPageOrientation();
        refreshSystemEdgeGestures();
        if (this.feed != null) {
            this.feed.onPauseFeed();
        }
        refreshHomeStatusBar();
    }

    private void closeSettingsView() {
        if (this.settingsView == null) {
            return;
        }
        final SettingsHomeView view = this.settingsView;
        this.settingsView = null;
        animatePageOut(view, new Runnable() {
            @Override
            public void run() {
                if (root != null) root.removeView(view);
                showPersistentDrawer();
                refreshSystemEdgeGestures();
                refreshHomeStatusBar();
                refreshPageOrientation();
                if (feed != null && currentView == feed && overlay == null && myView == null
                    && !hasModuleOverlay() && !searchVisible && !isAgentVisible()) {
                    feed.onResumeFeed();
                }
            }
        });
    }

    private ModuleView favoritesModule() {
        if (this.fourthView instanceof ModuleView && ((ModuleView) this.fourthView).isFavorites()) {
            return (ModuleView) this.fourthView;
        }
        if (this.moduleView != null && this.moduleView.isFavorites()) {
            return this.moduleView;
        }
        return null;
    }

    void onFavoriteStateChanged(long aid, long folderId, boolean faved) {
        if (this.fourthView instanceof ModuleView && ((ModuleView) this.fourthView).isFavorites()) {
            ((ModuleView) this.fourthView).syncFavoriteChanged(aid, folderId, faved);
        }
        if (this.moduleView != null && this.moduleView.isFavorites()) {
            this.moduleView.syncFavoriteChanged(aid, folderId, faved);
        }
    }

    private void openFavoriteFolder(long folderId, String title) {
        ModuleView favorites = favoritesModule();
        if (favorites != null) {
            favorites.selectFavoriteFolder(folderId, title);
        }
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public boolean settingsLoggedIn() {
        return this.cookies.loggedIn();
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public JSONObject settingsAccount() {
        return this.extras == null ? null : this.extras.account();
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public void settingsLogin() {
        showLogin();
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public void settingsLogout() {
        performLogout();
    }

    private void performLogout() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        try {
            Telemetry.stopHeartbeat();
        } catch (Throwable ignored) {
        }
        this.authGeneration++;
        teardownAuthenticatedUi();
        CookieStore oldCookies = this.cookies;
        if (oldCookies != null) {
            oldCookies.clear();
        }
        FollowStore.clear();
        Toast.makeText(this, "已退出登录", 0).show();
        this.cookies = new CookieStore(this);
        this.api = new BiliApi(this, this.cookies);
        this.extras = null;
        showLoginGate(true);
    }

    private void teardownAuthenticatedUi() {
        dismissClipboardSharePrompt();
        this.pendingPortraitAction = null;
        hidePortraitCover();
        releaseBackgroundPrepared();
        endPlayerOrientationTracking();
        try {
            configurePip(false);
        } catch (Throwable ignored) {
        }
        if (this.overlay != null) {
            PlayerOverlay view = this.overlay;
            this.overlay = null;
            view.releaseSharedDrawer(false);
            try {
                view.pausePlayback();
            } catch (Throwable ignored) {
            }
            if (this.root != null) {
                try {
                    this.root.removeView(view);
                } catch (Throwable ignored) {
                }
            }
            try {
                view.destroy();
            } catch (Throwable ignored) {
            }
        }
        if (this.feed != null) {
            FeedView view = this.feed;
            this.feed = null;
            try {
                view.onPauseFeed();
            } catch (Throwable ignored) {
            }
            try {
                view.destroy();
            } catch (Throwable ignored) {
            }
        }
        if (this.profileDialog != null) {
            try {
                this.profileDialog.dismiss();
            } catch (Throwable ignored) {
            }
            this.profileDialog = null;
        }
        if (this.pageDialog != null) {
            try {
                this.pageDialog.dismiss();
            } catch (Throwable ignored) {
            }
            this.pageDialog = null;
        }
        if (this.profileHiddenForPlayer != null) {
            try {
                this.profileHiddenForPlayer.dismiss();
            } catch (Throwable ignored) {
            }
            this.profileHiddenForPlayer = null;
        }
        if (this.myView != null) {
            if (this.root != null) {
                this.root.removeView(this.myView);
            }
            try {
                this.myView.destroy();
            } catch (Throwable ignored) {
            }
            this.myView = null;
        }
        if (this.moduleView != null) {
            if (this.root != null) {
                this.root.removeView(this.moduleView);
            }
            try {
                this.moduleView.destroy();
            } catch (Throwable ignored) {
            }
            this.moduleView = null;
        }
        if (this.messagesView != null) {
            if (this.root != null) {
                this.root.removeView(this.messagesView);
            }
            try {
                this.messagesView.destroy();
            } catch (Throwable ignored) {
            }
            this.messagesView = null;
        }
        if (this.settingsView != null) {
            if (this.root != null) {
                this.root.removeView(this.settingsView);
            }
            this.settingsView = null;
        }
        if (this.profileView != null) {
            if (this.root != null) {
                this.root.removeView(this.profileView);
            }
            try {
                this.profileView.destroy();
            } catch (Throwable ignored) {
            }
            this.profileView = null;
            this.profileMid = 0L;
        }
        if (this.dynamic != null) {
            try {
                this.dynamic.destroy();
            } catch (Throwable ignored) {
            }
            this.dynamic = null;
        }
        if (this.fish != null) {
            try {
                this.fish.destroy();
            } catch (Throwable ignored) {
            }
            this.fish = null;
        }
        if (this.following != null) {
            try {
                this.following.destroy();
            } catch (Throwable ignored) {
            }
            this.following = null;
        }
        if (this.fourthView instanceof ModuleView) {
            try {
                ((ModuleView) this.fourthView).destroy();
            } catch (Throwable ignored) {
            }
        }
        this.fourthView = null;
        discardTutorial();
        if (this.homeSkeleton != null) {
            if (this.root != null) {
                this.root.removeView(this.homeSkeleton);
            }
            this.homeSkeleton = null;
        }
        if (this.root != null) {
            if (this.content != null) {
                this.content.removeAllViews();
            }
            this.root.removeAllViews();
        }
        if (this.api != null) {
            this.api.setBackgroundPrefetchPaused(true);
            this.api.suspendMediaPrefetch();
        }
        if (this.networkCallback != null) {
            try {
                ConnectivityManager manager = (ConnectivityManager) getSystemService("connectivity");
                if (manager != null) {
                    manager.unregisterNetworkCallback(this.networkCallback);
                }
            } catch (Throwable ignored) {
            }
            this.networkCallback = null;
        }
        PlaybackSession.clearNotification(this);
        this.root = null;
        this.content = null;
        this.tabBar = null;
        this.myButton = null;
        this.settingsButton = null;
        this.currentView = null;
        this.currentEntryId = "recommend";
        this.currentTabIndex = 0;
        this.previousTabIndex = 0;
        this.returningTab = false;
        this.toolbarHidden = false;
        this.searchVisible = false;
        this.feedReady = false;
        this.playerOpening = false;
        this.playerLandscapeSuppressed = false;
        this.playerPromptLandscape = false;
        this.playerPromptSideLying = false;
        this.playerPhysicalLandscape = false;
        this.playerPhysicalSideLying = false;
        this.playerSideLyingExitSuppressed = false;
        this.lastKnownOrientationDegrees = -1;
        resetOrientationLandscapeState();
        try {
            setRequestedOrientation(1);
        } catch (Throwable ignored) {
        }
    }

    private void showLoginGate(boolean waitForCookieClear) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        this.authGeneration++;
        if (this.loginGateView != null) {
            this.loginGateView.destroy();
            this.loginGateView = null;
        }
        if (this.cookies == null) {
            this.cookies = new CookieStore(this);
        }
        if (this.api == null) {
            this.api = new BiliApi(this, this.cookies);
        }
        final LoginGateView gate = new LoginGateView(this, this.api, new LoginGateView.OnLogin() {
            @Override // com.biibiagent.app.LoginGateView.OnLogin
            public void onLogin() {
                MainActivity.this.handleLoginSuccess();
            }
        });
        this.loginGateView = gate;
        setContentView(gate);
        showLoginSystemBars();
        gate.post(new Runnable() {
            @Override // java.lang.Runnable
            public void run() {
                if (MainActivity.this.loginGateView == gate) {
                    MainActivity.this.showLoginSystemBars();
                }
            }
        });
        if (waitForCookieClear) {
            CookieStore.clearWebViewCookies(new Runnable() {
                @Override // java.lang.Runnable
                public void run() {
                    if (!isFinishing() && !isDestroyed() && MainActivity.this.loginGateView == gate) {
                        gate.start();
                    }
                }
            });
        } else {
            gate.start();
        }
    }

    private void handleLoginSuccess() {
        if (this.loginGateView == null || this.cookies == null || !this.cookies.loggedIn()) {
            return;
        }
        LoginGateView gate = this.loginGateView;
        this.loginGateView = null;
        gate.destroy();
        Toast.makeText(this, "登录成功", 0).show();
        initApp();
    }

    private void showLoginSystemBars() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null) {
                    controller.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                }
            }
            NativeTheme.applySystemBars(this);
        } catch (Throwable ignored) {
        }
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public void settingsLayoutChanged(int mode) {
        if (this.feed != null) {
            this.feed.applyFeedLayoutMode(mode);
        }
        updateTabBarStyle();
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public void settingsStoryModeChanged() {
        if (this.feed != null) {
            this.feed.applyStoryMode();
        }
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public void settingsResetTutorials() {
        this.pendingTourKey = "";
        TutorialSettings.resetAll(this);
        NativeTheme.prefs(this).edit()
            .remove(PlayerOverlay.PREF_GUIDE_EDGE)
            .remove(PlayerOverlay.PREF_GUIDE_HALF_CONTROLS)
            .remove(PlayerOverlay.PREF_GUIDE_FULLSCREEN)
            .remove(PlayerOverlay.PREF_GUIDE_AR)
            .remove(PlayerOverlay.PREF_GUIDE_LANDSCAPE)
            .remove(PlayerOverlay.PREF_AR_HINT_SHOWN)
            .apply();
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public void settingsShowGuide(final int guide) {
        if (isFinishing() || isDestroyed()) return;
        final SideLyingDialog dialog = new SideLyingDialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        if (guide == SettingsHomeView.GUIDE_SEARCH) {
            final HomeSearchGuideView page = new HomeSearchGuideView(this, new HomeSearchGuideView.Listener() {
                @Override
                public void onDone(HomeSearchGuideView view) {
                    dialog.dismiss();
                }
            });
            dialog.setContentView(page);
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface d) {
                    page.destroy();
                }
            });
        } else if (guide == SettingsHomeView.GUIDE_FRICTIONLESS) {
            final HomeFrictionlessGuideView page = new HomeFrictionlessGuideView(this, new HomeFrictionlessGuideView.Listener() {
                @Override
                public void onDone(HomeFrictionlessGuideView view) {
                    dialog.dismiss();
                }
            });
            dialog.setContentView(page);
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface d) {
                    page.destroy();
                }
            });
        } else if (guide == SettingsHomeView.GUIDE_EDGE_SWIPE) {
            PlayerVisualGuideView page = new PlayerVisualGuideView(this, PlayerVisualGuideView.TYPE_EDGE_SWIPE, false,
                new PlayerVisualGuideView.Listener() {
                    @Override
                    public void onDismiss(PlayerVisualGuideView view) {
                        dialog.dismiss();
                    }
                });
            dialog.setContentView(page);
        } else if (guide == SettingsHomeView.GUIDE_LANDSCAPE_SWIPE) {
            PlayerFullscreenCoachView page = new PlayerFullscreenCoachView(this,
                PlayerFullscreenCoachView.PHASE_LANDSCAPE_SWIPE,
                new PlayerFullscreenCoachView.Listener() {
                    @Override
                    public void onDone(PlayerFullscreenCoachView view) {
                        dialog.dismiss();
                    }
                });
            dialog.setContentView(page);
        } else {
            return;
        }
        dialog.show();
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public void settingsFeedFilterChanged() {
        if (this.feed != null) {
            this.feed.reloadWithFilters();
        }
    }

    @Override // com.biibiagent.app.SettingsHomeView.Host
    public void settingsThemeChanged() {
        applyThemeInPlace();
    }

    private void applyThemeInPlace() {
        String entry = this.currentEntryId;
        boolean reopenSettings = this.settingsView != null;
        NativeTheme.applySystemBars(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(NativeTheme.background(this)));
        if (this.loginGateView != null) {
            showLoginSystemBars();
            return;
        }
        discardTutorial();
        if (this.profileDialog != null) {
            this.profileDialog.dismiss();
            this.profileDialog = null;
        }
        if (this.overlay != null) {
            this.overlay.destroy();
            this.overlay = null;
        }
        if (this.settingsView != null) {
            this.settingsView = null;
        }
        if (this.myView != null) {
            this.myView.destroy();
            this.myView = null;
        }
        if (this.moduleView != null) {
            this.moduleView.destroy();
            this.moduleView = null;
        }
        if (this.messagesView != null) {
            this.messagesView.destroy();
            this.messagesView = null;
        }
        if (this.profileView != null) {
            this.profileView.destroy();
            this.profileView = null;
            this.profileMid = 0L;
        }
        if (this.fourthView instanceof ModuleView) {
            ((ModuleView) this.fourthView).destroy();
        }
        if (this.feed != null) {
            this.feed.destroy();
            this.feed = null;
        }
        if (this.dynamic != null) {
            this.dynamic.destroy();
            this.dynamic = null;
        }
        if (this.fish != null) {
            this.fish.destroy();
            this.fish = null;
        }
        this.fourthView = null;
        this.currentView = null;
        this.fourthId = "favorites";
        this.fourthTitle = "收藏夹";
        this.fourthIcon = R.drawable.ic_nav_favorite;
        if (this.root != null) {
            this.root.removeAllViews();
        }
        buildShell();
        this.currentEntryId = entry;
        showPersistentDrawer();
        selectEntry(entry);
        if (reopenSettings) {
            showSettings();
        }
    }

    private static String speedLabel(float value) {
        String text = String.format(Locale.CHINA, "%.2f", Float.valueOf(value));
        return text.replaceAll("0+$", "").replaceAll("\\.$", "") + "x";
    }

    private void chooseFrictionlessSpeed() {
        final float[] values = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f};
        final String[] labels = new String[values.length];
        int checked = 0;
        float current = FrictionlessSettings.multiplier(this);
        for (int i = 0; i < values.length; i++) {
            labels[i] = speedLabel(values[i]);
            if (Math.abs(values[i] - current) < 0.001f) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this).setTitle("流畅滚动速度").setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda7
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i2) {
                this.f$0.lambda$chooseFrictionlessSpeed$21(values, labels, dialogInterface, i2);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$chooseFrictionlessSpeed$21(float[] values, String[] labels, DialogInterface dialog, int which) {
        FrictionlessSettings.setMultiplier(this, values[which]);
        dialog.dismiss();
        Toast.makeText(this, "已设为 " + labels[which], 0).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showLogin() {
        if (this.loginGateView != null || this.cookies == null || this.api == null) {
            return;
        }
        LoginDialog.show(this, this.api, new LoginDialog.OnLogin() {
            @Override // com.biibiagent.app.LoginDialog.OnLogin
            public void onLogin() {
                MainActivity.this.lambda$showLogin$22();
            }
        }, false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void lambda$showLogin$22() {
        Toast.makeText(this, "登录成功", 0).show();
        try {
            String telemetryUser = this.cookies == null ? "" : this.cookies.get("DedeUserID");
            Telemetry.reportDeviceAsync(this, telemetryUser == null ? "" : telemetryUser);
            Telemetry.startHeartbeat(this, telemetryUser == null ? "" : telemetryUser);
        } catch (Throwable ignored) {
        }
        if (this.following != null) {
            this.following.reload();
        }
        if (this.dynamic != null) {
            this.dynamic.reload();
        }
        if (this.moduleView != null) {
            this.moduleView.reload();
        }
        if (this.messagesView != null) {
            this.messagesView.reload();
        }
        if (this.settingsView != null) {
            this.settingsView.refreshAccountState();
        }
        if (this.profileView != null) {
            this.profileView.reload();
        }
        if (this.myView != null) {
            this.myView.reload();
        }
        if (this.fourthView instanceof SettingsHomeView) {
            ((SettingsHomeView) this.fourthView).refreshAccountState();
        }
        if (this.feed != null) {
            this.feed.onResumeFeed();
        }
    }

    private void chooseTheme() {
        String[] labels = {"跟随系统", "浅色", "深色"};
        final String[] values = {"system", "light", "dark"};
        int checked = 0;
        String current = NativeTheme.themeMode(this);
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this).setTitle("外观").setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda35
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i2) {
                this.f$0.lambda$chooseTheme$23(values, dialogInterface, i2);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$chooseTheme$23(String[] values, DialogInterface dialog, int which) {
        NativeTheme.setThemeMode(this, values[which]);
        dialog.dismiss();
        applyThemeInPlace();
    }

    private void chooseQuality() {
        final String[] labels = {"1080P60", "1080P+", "1080P", "720P60", "720P", "480P", "360P"};
        final int[] values = {AppInfoTableDecoder.APPLICATION_INFORMATION_TABLE_ID, 112, 80, 74, 64, 32, 16};
        int checked = 0;
        int current = NativeTheme.quality(this);
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this).setTitle("默认清晰度").setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda9
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i2) {
                this.f$0.lambda$chooseQuality$24(values, labels, dialogInterface, i2);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$chooseQuality$24(int[] values, String[] labels, DialogInterface dialog, int which) {
        NativeTheme.setQuality(this, values[which]);
        dialog.dismiss();
        Toast.makeText(this, "已设为 " + labels[which], 0).show();
    }

    private void showDanmakuSettings() {
        DanmakuSettingsDialog.show(this);
    }

    private static String qualityLabel(int qn) {
        if (qn >= 116) {
            return "1080P60";
        }
        if (qn >= 112) {
            return "1080P+";
        }
        if (qn >= 80) {
            return "1080P";
        }
        if (qn >= 74) {
            return "720P60";
        }
        if (qn >= 64) {
            return "720P";
        }
        return qn >= 32 ? "480P" : "360P";
    }

    @Override // android.app.Activity
    public void onUserLeaveHint() {
        if (PlaybackSettings.pip(this) && this.overlay != null && this.overlay.isPlaying()) {
            enterPip();
        } else if (this.overlay != null && !PlaybackSettings.lockScreen(this)) {
            this.overlay.pausePlayback();
        }
        super.onUserLeaveHint();
    }

    private void enterPip() {
        try {
            PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder().setAspectRatio(new Rational(16, 9));
            if (Build.VERSION.SDK_INT >= 31) {
                builder.setAutoEnterEnabled(true);
            }
            setPictureInPictureParams(builder.build());
            enterPictureInPictureMode(builder.build());
        } catch (Throwable th) {
        }
    }

    private void configurePip(boolean enabled) {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }
        try {
            PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16, 9))
                .setAutoEnterEnabled(enabled && PlaybackSettings.pip(this));
            setPictureInPictureParams(builder.build());
        } catch (Throwable th) {
        }
    }

    @Override // android.app.Activity
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean douyinRotatable = isDouyinFeedRotatable();
        if (!isPlayerPageVisible() && newConfig.orientation != Configuration.ORIENTATION_PORTRAIT
            && !douyinRotatable) {
            showPortraitCover();
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            return;
        }
        if (newConfig.orientation == Configuration.ORIENTATION_PORTRAIT) {
            hidePortraitCover();
            Runnable pending = this.pendingPortraitAction;
            if (pending != null) {
                this.pendingPortraitAction = null;
                pending.run();
                douyinRotatable = isDouyinFeedRotatable();
            }
        } else {
            hidePortraitCover();
        }
        if (douyinRotatable && this.feed != null) {
            this.feed.onOrientationChanged();
        }
        if (this.overlay != null) {
            this.overlay.relayoutForConfiguration();
        }
    }

    @Override // android.app.Activity
    public void onPictureInPictureModeChanged(boolean inPip, Configuration config) {
        super.onPictureInPictureModeChanged(inPip, config);
        if (this.overlay != null) {
            this.overlay.setPipMode(inPip);
        }
        this.content.setVisibility(inPip ? 8 : 0);
        if (this.tabBar != null) {
            this.tabBar.setPipHidden(inPip);
        }
        this.root.setBackgroundColor(inPip ? ViewCompat.MEASURED_STATE_MASK : NativeTheme.background(this));
        if (inPip || !isFinishing() || this.overlay == null) {
            return;
        }
        this.overlay.close();
    }

    @Override // android.app.Activity
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            CacheManager.trimInBackground(this, level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE);
        }
    }

    @Override // android.app.Activity
    public void onLowMemory() {
        super.onLowMemory();
        CacheManager.trimInBackground(this, true);
    }

    @Override // android.app.Activity
    protected void onPause() {
        super.onPause();
        this.frictionlessRefreshHold = false;
        this.refreshKeeperHandler.removeCallbacks(this.refreshKeeperRunnable);
        if (this.feed == null || isInPictureInPictureMode()) {
            return;
        }
        this.feed.onActivityPaused();
        this.feed.onPauseFeed();
    }

    @Override // android.app.Activity
    protected void onStop() {
        super.onStop();
        try {
            Telemetry.stopHeartbeat();
        } catch (Throwable ignored) {
        }
        if (this.overlay != null && !isInPictureInPictureMode() && isFinishing()) {
            this.overlay.close();
        }
        if (!isFinishing() && canRunRetentionCleanup()) {
            AgentRetention.runAsync(getApplicationContext());
        }
    }

    private boolean canRunRetentionCleanup() {
        if (this.root == null || isFinishing() || isDestroyed() || this.loginGateView != null) return false;
        if (!this.feedReady) return false;
        if (this.overlay != null || this.myView != null || hasModuleOverlay()
            || this.messagesView != null || this.settingsView != null || this.profileView != null
            || this.tutorialView != null || this.homeGuide != null
            || this.searchVisible || (this.feed != null && this.feed.isSearchOpen())
            || this.playerOpening) {
            return false;
        }
        if (this.tabBar != null && this.tabBar.isExpanded()) return false;
        if (this.profileDialog != null && this.profileDialog.isShowing()) return false;
        if (this.pageDialog != null && this.pageDialog.isShowing()) return false;
        if (this.clipboardShareOverlay != null) return false;
        AgentEngine engine = AgentEngine.sharedInstance();
        if (engine != null) {
            if (engine.isBusy() || engine.isCurrentRunning()) return false;
            if (engine.sidebar() != null && engine.sidebar().hasActiveWork()) return false;
        }
        return true;
    }

    private void scheduleAgentRetentionCleanup(long delayMs) {
        if (this.root == null || isFinishing() || isDestroyed()) return;
        this.root.removeCallbacks(this.retentionCleanupRunnable);
        if (delayMs <= 0L) {
            this.root.post(this.retentionCleanupRunnable);
        } else {
            this.root.postDelayed(this.retentionCleanupRunnable, delayMs);
        }
    }

    private final Runnable retentionCleanupRunnable = new Runnable() {
        @Override // java.lang.Runnable
        public void run() {
            if (isFinishing() || isDestroyed() || MainActivity.this.root == null) return;
            if (!canRunRetentionCleanup()) return;
            AgentRetention.runAsync(getApplicationContext());
            scheduleAgentRetentionCleanup(RETENTION_PERIODIC_MS);
        }
    };

    @Override // android.app.Activity
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && this.loginGateView != null) {
            showLoginSystemBars();
        }
        if (hasFocus && this.clipboardCheckPending) {
            checkClipboardShare();
        }
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        try {
            if (this.cookies != null && this.cookies.loggedIn()) {
                String telemetryUser = this.cookies.get("DedeUserID");
                if (telemetryUser != null && !telemetryUser.trim().isEmpty()) {
                    Telemetry.startHeartbeat(this, telemetryUser);
                }
            }
        } catch (Throwable ignored) {
        }
        requestHighRefreshRate();
        if (this.feed != null && this.feed.isFrictionlessActive()) {
            setFrictionlessRefreshHold(true);
        }
        updateTabBarStyle();
        if (this.settingsView != null) {
            this.settingsView.refreshProviderSummary();
        }
        if (this.fourthView instanceof SettingsHomeView) {
            ((SettingsHomeView) this.fourthView).refreshProviderSummary();
        }
        if (this.fish != null) {
            this.fish.refreshProviderState();
        }
        if (this.feed != null && this.overlay == null && !this.playerOpening && !isInPictureInPictureMode()
            && this.currentView == this.feed && this.homeGuide == null
            && this.tutorialView == null) {
            this.feed.onResumeFeed();
            this.feed.onActivityResumed();
        }
        refreshHomeStatusBar();
        if (!isInPictureInPictureMode()) {
            refreshPageOrientation();
            runPendingPortraitActionIfReady();
        }
        if (this.feedReady) {
            scheduleAgentRetentionCleanup(RETENTION_RETRY_DELAY_MS);
        }
        this.clipboardCheckPending = true;
        scheduleClipboardShareCheck(320L);
    }

    private void scheduleClipboardShareCheck(long delayMs) {
        this.clipboardHandler.removeCallbacks(this.clipboardShareRunnable);
        this.clipboardHandler.postDelayed(this.clipboardShareRunnable, Math.max(0L, delayMs));
    }

    private final Runnable clipboardShareRunnable = new Runnable() {
        @Override
        public void run() {
            checkClipboardShare();
        }
    };

    /** Clipboard text we already offered to open; persisted so relaunching the app does not prompt again. */
    private String handledClipboardText() {
        if (this.lastClipboardShareText == null || this.lastClipboardShareText.isEmpty()) {
            this.lastClipboardShareText = NativeTheme.prefs(this).getString(PREF_LAST_HANDLED_CLIPBOARD, "");
        }
        return this.lastClipboardShareText == null ? "" : this.lastClipboardShareText;
    }

    private void rememberHandledClipboard(String text) {
        String value = text == null ? "" : text.trim();
        this.lastClipboardShareText = value;
        NativeTheme.prefs(this).edit().putString(PREF_LAST_HANDLED_CLIPBOARD, value).apply();
    }

    private void checkClipboardShare() {
        if (isFinishing() || isDestroyed()) return;
        if (this.loginGateView != null || this.root == null || this.cookies == null || !this.cookies.loggedIn()) {
            return;
        }
        if (this.extras == null) {
            this.clipboardCheckPending = true;
            return;
        }
        if (this.clipboardShareBusy) {
            this.clipboardCheckPending = true;
            return;
        }
        this.clipboardCheckPending = false;
        String text = "";
        try {
            ClipboardManager manager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (manager != null && manager.hasPrimaryClip()) {
                ClipData clip = manager.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0) {
                    CharSequence value = clip.getItemAt(0).coerceToText(this);
                    if (value != null) text = value.toString().trim();
                }
            }
        } catch (Throwable ignored) {
            return;
        }
        if (text.isEmpty() || !ShareLink.hasShareCandidate(text)) {
            // The clipboard moved on to something unrelated, so the next share link is a new copy.
            rememberHandledClipboard("");
            ShareLink.clearOwnShareCopyIfChanged(text);
            return;
        }
        if (ShareLink.isOwnShareCopy(text)) {
            rememberHandledClipboard(text);
            return;
        }
        if (text.equals(handledClipboardText())) {
            return;
        }
        rememberHandledClipboard(text);
        this.clipboardShareBusy = true;
        final String shareText = text;
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                ShareLink.Target target = ShareLink.resolve(shareText);
                VideoItem item = target == null ? null : resolveShareVideo(target);
                final VideoItem video = item;
                clipboardHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        clipboardShareBusy = false;
                        if (isFinishing() || isDestroyed() || loginGateView != null || root == null) {
                            return;
                        }
                        if (video != null && video.bvid != null && !video.bvid.isEmpty()) {
                            showClipboardShareDialog(video);
                        } else if (target != null) {
                            Toast.makeText(MainActivity.this, "打开分享视频失败", Toast.LENGTH_SHORT).show();
                        }
                        if (clipboardCheckPending) {
                            clipboardCheckPending = false;
                            scheduleClipboardShareCheck(120L);
                        }
                    }
                });
            }
        }, "biibiagent-share-open");
        thread.setDaemon(true);
        thread.start();
    }

    private void showClipboardShareDialog(final VideoItem video) {
        if (isFinishing() || isDestroyed() || this.root == null) return;
        if (this.clipboardShareOverlay != null) return;
        if (deferPortraitNavigation(new Runnable() {
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.showClipboardShareDialog(video);
            }
        })) {
            return;
        }
        final boolean dark = NativeTheme.isDark(this);
        FrameLayout overlay = new FrameLayout(this);
        overlay.setClickable(true);
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissClipboardSharePrompt();
                refreshPageOrientation();
            }
        });
        FrostedBackdropView blur = new FrostedBackdropView(this);
        View source = this.currentView != null ? this.currentView : this.content;
        blur.setSource(source);
        blur.setFrameIntervalMs(30L);
        blur.setBlurRadiusDp(NativeTheme.MAX_GLASS_BLUR_DP);
        blur.setGpuBlurEnabled(false);
        blur.setTint(NativeTheme.drawerTint(this, dark));
        overlay.addView(blur, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setPadding(NativeTheme.dp(this, 22f), NativeTheme.dp(this, 22f),
            NativeTheme.dp(this, 22f), NativeTheme.dp(this, 16f));
        GradientDrawable cardBg = NativeTheme.rounded(NativeTheme.card(this), NativeTheme.dp(this, 22f));
        cardBg.setStroke(Math.max(1, NativeTheme.dp(this, 0.6f)), NativeTheme.hairline(this));
        card.setBackground(cardBg);

        String videoTitle = video.title == null ? "" : video.title.trim();
        if (videoTitle.isEmpty()) videoTitle = video.bvid == null ? "" : video.bvid;
        TextView question = new TextView(this);
        question.setText("打开《" + videoTitle + "》？");
        question.setTextColor(NativeTheme.foreground(this));
        question.setTextSize(2, 15.5f);
        question.setTypeface(NativeTheme.titleTypeface());
        question.setGravity(Gravity.CENTER);
        question.setMaxLines(3);
        question.setEllipsize(android.text.TextUtils.TruncateAt.END);
        question.setLineSpacing(NativeTheme.dp(this, 3f), 1.2f);
        card.addView(question, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = NativeTheme.dp(this, 18f);
        card.addView(actions, actionsLp);

        TextView ignore = new TextView(this);
        ignore.setText("无视");
        ignore.setTextColor(NativeTheme.secondary(this));
        ignore.setTextSize(2, 13.5f);
        ignore.setTypeface(NativeTheme.titleTypeface());
        ignore.setGravity(Gravity.CENTER);
        ignore.setPadding(NativeTheme.dp(this, 18f), 0, NativeTheme.dp(this, 18f), 0);
        ignore.setClickable(true);
        ignore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissClipboardSharePrompt();
                refreshPageOrientation();
            }
        });
        actions.addView(ignore, new LinearLayout.LayoutParams(-2, NativeTheme.dp(this, 40f)));

        TextView open = new TextView(this);
        open.setText("打开");
        open.setTextColor(0xFFFFFFFF);
        open.setTextSize(2, 13.5f);
        open.setTypeface(NativeTheme.titleTypeface());
        open.setGravity(Gravity.CENTER);
        open.setPadding(NativeTheme.dp(this, 22f), 0, NativeTheme.dp(this, 22f), 0);
        open.setBackground(NativeTheme.rounded(NativeTheme.TAB_PINK, NativeTheme.dp(this, 20f)));
        open.setClickable(true);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissClipboardSharePrompt();
                clearClipboardAfterShareOpen();
                pendingDrawerRestore = null;
                openPlayer(video, null, null);
            }
        });
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(-2, NativeTheme.dp(this, 40f));
        openLp.leftMargin = NativeTheme.dp(this, 8f);
        actions.addView(open, openLp);

        int cardWidth = Math.min(getResources().getDisplayMetrics().widthPixels - NativeTheme.dp(this, 64f),
            NativeTheme.dp(this, 360f));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(Math.max(1, cardWidth), -2, Gravity.CENTER);
        overlay.addView(card, cardLp);
        this.clipboardShareOverlay = overlay;
        this.root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        this.root.bringChildToFront(overlay);
        refreshPageOrientation();
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(150L).start();
        card.setScaleX(0.96f);
        card.setScaleY(0.96f);
        card.animate().scaleX(1f).scaleY(1f).setDuration(180L)
            .setInterpolator(DrawerMotion.easeOut()).start();
    }

    private void dismissClipboardSharePrompt() {
        View overlay = this.clipboardShareOverlay;
        this.clipboardShareOverlay = null;
        if (overlay != null && overlay.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) overlay.getParent()).removeView(overlay);
        }
    }

    private void clearClipboardAfterShareOpen() {
        try {
            ClipboardManager manager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (manager != null) {
                if (Build.VERSION.SDK_INT >= 28) manager.clearPrimaryClip();
                else manager.setPrimaryClip(ClipData.newPlainText("", ""));
            }
        } catch (Throwable ignored) {
        }
        // Keep the remembered text: if clearing the clipboard fails, the same share link
        // must still not re-trigger the prompt.
        ShareLink.noteOwnShareCopy("");
    }

    private VideoItem resolveShareVideo(ShareLink.Target target) {
        if (target == null) return null;
        String bvid = target.bvid == null ? "" : target.bvid.trim();
        if (bvid.isEmpty() && target.aid > 0 && this.extras != null) {
            bvid = this.extras.bvidForAid(target.aid);
        }
        if (bvid.isEmpty() || this.extras == null) return null;
        JSONObject info = this.extras.videoInfo(bvid);
        if (info == null || !info.optBoolean("ok", false)) return null;
        VideoItem item = new VideoItem();
        item.bvid = info.optString("bvid", bvid);
        item.aid = info.optLong("aid", target.aid);
        item.title = info.optString("title", "??");
        item.pic = info.optString("pic", "");
        item.owner = info.optString("owner", "UP ?");
        item.ownerFace = info.optString("ownerFace", "");
        item.mid = info.optLong("mid", 0L);
        item.pubdate = info.optLong("pubdate", 0L);
        item.desc = info.optString("desc", "");
        item.cid = info.optLong("cid", 0L);
        item.durationSec = info.optInt("durationSec", 0);
        item.duration = info.optString("duration", "00:00");
        JSONObject stat = info.optJSONObject("stat");
        if (stat != null) {
            item.play = stat.optLong("view", 0L);
            item.like = stat.optLong("like", 0L);
            item.coin = stat.optLong("coin", 0L);
            item.favorite = stat.optLong("favorite", 0L);
            item.reply = stat.optLong("reply", 0L);
        }
        item.playText = NativeTheme.count(Math.max(0L, item.play));
        JSONArray pages = info.optJSONArray("pages");
        int part = Math.max(1, target.part);
        if (pages != null && part > 1 && part <= pages.length()) {
            JSONObject page = pages.optJSONObject(part - 1);
            if (page != null) {
                item.cid = page.optLong("cid", item.cid);
                int pageDuration = page.optInt("duration", 0);
                if (pageDuration > 0) {
                    item.durationSec = pageDuration;
                    item.duration = formatShareDuration(pageDuration);
                }
            }
        }
        item.startMs = Math.max(0L, target.startMs);
        item.progressSec = (int) Math.min(Integer.MAX_VALUE, item.startMs / 1000L);
        return item;
    }

    private static String formatShareDuration(int seconds) {
        int s = Math.max(0, seconds);
        int h = s / 3600;
        int m = (s % 3600) / 60;
        int r = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, r);
        return String.format(Locale.US, "%02d:%02d", m, r);
    }

    private boolean gestureNavigation() {
        try {
            return Settings.Secure.getInt(getContentResolver(), "navigation_mode", 0) == 2;
        } catch (Throwable th) {
            return false;
        }
    }

    private void installNetworkMonitor() {
        try {
            ConnectivityManager manager = (ConnectivityManager) getSystemService("connectivity");
            if (manager == null) {
                return;
            }
            this.networkCallback = new ConnectivityManager.NetworkCallback() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity.4
                @Override // android.net.ConnectivityManager.NetworkCallback
                public void onAvailable(Network network) {
                    MainActivity.this.resetNetworkState();
                }

                @Override // android.net.ConnectivityManager.NetworkCallback
                public void onLost(Network network) {
                    MainActivity.this.resetNetworkState();
                }
            };
            manager.registerDefaultNetworkCallback(this.networkCallback);
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void resetNetworkState() {
        CookieStore.resetNetwork();
        ImageGlideModule.resetNetwork();
        try {
            MediaProxy.get(this).resetNetwork();
        } catch (Throwable th) {
        }
    }

    private void installBackGuard() {
        if (Build.VERSION.SDK_INT >= 34 && gestureNavigation()) {
            this.backGuard = new OnBackAnimationCallback() {
                @Override // android.window.OnBackAnimationCallback
                public void onBackStarted(BackEvent backEvent) {
                    MainActivity.this.lastBackSwipeEdge = backEvent != null ? backEvent.getSwipeEdge() : -1;
                }

                @Override // android.window.OnBackAnimationCallback
                public void onBackCancelled() {
                    MainActivity.this.lastBackSwipeEdge = -1;
                }

                @Override // android.window.OnBackInvokedCallback
                public void onBackInvoked() {
                    MainActivity.this.lambda$installBackGuard$25();
                }
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this.backGuard);
        } else if (Build.VERSION.SDK_INT >= 33 && gestureNavigation()) {
            this.backGuard = new OnBackInvokedCallback() {
        final MainActivity f$0 = MainActivity.this; // from class: com.biibiagent.app.MainActivity$$ExternalSyntheticLambda1
                @Override // android.window.OnBackInvokedCallback
                public final void onBackInvoked() {
                    this.f$0.lambda$installBackGuard$25();
                }
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this.backGuard);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$installBackGuard$25() {
        Log.i("BiiBiiAgentBack", "guard overlay=" + (this.overlay != null) + " edge=" + this.lastBackSwipeEdge);
        int swipeEdge = this.lastBackSwipeEdge;
        this.lastBackSwipeEdge = -1;
        if (this.loginGateView != null) {
            return;
        }
        if (this.clipboardShareOverlay != null) {
            dismissClipboardSharePrompt();
            refreshPageOrientation();
            return;
        }
        if (this.profileDialog != null && this.profileDialog.isShowing()) {
            this.profileDialog.dismiss();
            return;
        }
        if (this.homeGuide != null) {
            this.homeGuide.handleBack();
            return;
        }
        if (this.tutorialView != null) {
            this.tutorialView.handleBack();
            return;
        }
        if (this.myView != null) {
            closeMyView();
            return;
        }
        if (this.overlay != null && isOverlayAbovePageOverlays()) {
            this.overlay.handleSystemBack();
            return;
        }
        if (this.messagesView != null) {
            if (this.messagesView.handleBack()) {
                return;
            }
            closeMessagesView();
            return;
        }
        if (this.settingsView != null) {
            if (this.settingsView.handleBack()) {
                return;
            }
            closeSettingsView();
            return;
        }
        if (this.libraryDrawer != null) {
            if (!this.libraryDrawer.handleBack()) closeLibraryDrawer();
            return;
        }
        if (this.moduleView != null) {
            closeModuleView();
            return;
        }
        if (this.profileView != null) {
            closeProfileView();
            return;
        }
        if (this.overlay != null) {
            this.overlay.handleSystemBack();
            return;
        }
        if (this.fish != null) {
            if (!this.fish.handleBack()) {
                closeAgentView();
            }
            return;
        }
        if (this.searchVisible && this.tabBar != null && this.tabBar.isExpanded()) {
            // The AI drawer opened from the search page sits above search; back
            // closes the drawer first and returns to search instead of closing it.
            this.tabBar.collapse();
            return;
        }
        if (this.feed != null && this.feed.isSearchOpen()) {
            this.feed.closeSearchFromHost(swipeEdge);
            return;
        }
        if (this.currentView instanceof SettingsHomeView && ((SettingsHomeView) this.currentView).handleBack()) {
            return;
        }
        if (returnToPreviousTab()) {
            return;
        }
        if (this.tabBar != null && this.tabBar.isExpanded()) {
            this.tabBar.collapse();
        } else {
            if (isToolbarRootPage()) {
                return;
            }
            finish();
        }
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        Log.i("BiiBiiAgentBack", "onBackPressed overlay=" + (this.overlay != null));
        int swipeEdge = this.lastBackSwipeEdge;
        this.lastBackSwipeEdge = -1;
        if (this.loginGateView != null) {
            return;
        }
        if (this.clipboardShareOverlay != null) {
            dismissClipboardSharePrompt();
            refreshPageOrientation();
            return;
        }
        if (this.profileDialog != null && this.profileDialog.isShowing()) {
            this.profileDialog.dismiss();
            return;
        }
        if (this.homeGuide != null) {
            this.homeGuide.handleBack();
            return;
        }
        if (this.tutorialView != null) {
            this.tutorialView.handleBack();
            return;
        }
        if (this.myView != null) {
            closeMyView();
            return;
        }
        if (this.overlay != null && isOverlayAbovePageOverlays()) {
            this.overlay.handleSystemBack();
            return;
        }
        if (this.messagesView != null) {
            if (this.messagesView.handleBack()) {
                return;
            }
            closeMessagesView();
            return;
        }
        if (this.settingsView != null) {
            if (this.settingsView.handleBack()) {
                return;
            }
            closeSettingsView();
            return;
        }
        if (this.libraryDrawer != null) {
            if (!this.libraryDrawer.handleBack()) closeLibraryDrawer();
            return;
        }
        if (this.moduleView != null) {
            closeModuleView();
            return;
        }
        if (this.profileView != null) {
            closeProfileView();
            return;
        }
        if (this.overlay != null) {
            this.overlay.handleSystemBack();
            return;
        }
        if (this.fish != null) {
            if (!this.fish.handleBack()) {
                closeAgentView();
            }
            return;
        }
        if (this.searchVisible && this.tabBar != null && this.tabBar.isExpanded()) {
            // The AI drawer opened from the search page sits above search; back
            // closes the drawer first and returns to search instead of closing it.
            this.tabBar.collapse();
            return;
        }
        if (this.feed != null && this.feed.isSearchOpen()) {
            this.feed.closeSearchFromHost(swipeEdge);
            return;
        }
        if (this.currentView instanceof SettingsHomeView && ((SettingsHomeView) this.currentView).handleBack()) {
            return;
        }
        if (returnToPreviousTab()) {
            return;
        }
        if (this.tabBar != null && this.tabBar.handleBackForKeyboard()) {
            return;
        }
        if (this.tabBar != null && this.tabBar.isExpanded()) {
            this.tabBar.collapse();
        } else {
            if (isToolbarRootPage()) {
                return;
            }
            super.onBackPressed();
        }
    }

    private boolean isToolbarRootPage() {
        if (this.homeGuide != null || this.tutorialView != null) {
            return false;
        }
        if (this.overlay != null || this.myView != null || hasModuleOverlay()) {
            return false;
        }
        if (this.profileDialog != null && this.profileDialog.isShowing()) {
            return false;
        }
        if (this.feed == null || !this.feed.isSearchOpen()) {
            return (this.tabBar == null || !this.tabBar.isExpanded()) && this.currentView != null;
        }
        return false;
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        try {
            Telemetry.stopHeartbeat();
        } catch (Throwable ignored) {
        }
        if (this.root != null) {
            this.root.removeCallbacks(this.retentionCleanupRunnable);
        }
        this.refreshKeeperHandler.removeCallbacks(this.refreshKeeperRunnable);
        if (this.clipboardHandler != null) {
            this.clipboardHandler.removeCallbacksAndMessages(null);
        }
        releaseBackgroundPrepared();
        if (this.screenReceiver != null) {
            try {
                unregisterReceiver(this.screenReceiver);
            } catch (Throwable th) {
            }
            this.screenReceiver = null;
        }
        if (this.networkCallback != null) {
            try {
                ConnectivityManager manager = (ConnectivityManager) getSystemService("connectivity");
                if (manager != null) {
                    manager.unregisterNetworkCallback(this.networkCallback);
                }
            } catch (Throwable th) {
            }
            this.networkCallback = null;
        }
        if (this.backGuard != null && Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(this.backGuard);
            this.backGuard = null;
        }
        if (this.profileDialog != null) {
            this.profileDialog.dismiss();
            this.profileDialog = null;
        }
        if (this.feed != null) {
            this.feed.destroy();
        }
        if (this.dynamic != null) {
            this.dynamic.destroy();
        }
        if (this.fish != null) {
            this.fish.destroy();
        }
        if (this.myView != null) {
            this.myView.destroy();
            this.myView = null;
        }
        if (this.moduleView != null) {
            this.moduleView.destroy();
            this.moduleView = null;
        }
        if (this.messagesView != null) {
            this.messagesView.destroy();
            this.messagesView = null;
        }
        if (this.settingsView != null) {
            this.settingsView = null;
        }
        if (this.profileView != null) {
            this.profileView.destroy();
            this.profileView = null;
            this.profileMid = 0L;
        }
        discardTutorial();
        if (this.overlay != null) {
            this.overlay.destroy();
            this.overlay = null;
        }
        if (this.loginGateView != null) {
            this.loginGateView.destroy();
            this.loginGateView = null;
        }
        super.onDestroy();
    }
}
