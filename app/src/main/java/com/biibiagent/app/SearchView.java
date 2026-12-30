package com.biibiagent.app;

import android.content.Context;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Full-page search. The bottom drawer switches between 搜索记录 / 热搜 on the
 * landing page and between the official result filters once a query has been
 * submitted (全部 / 视频 / 用户 / 番剧 / 影视 / 直播).
 */
final class SearchView extends FrameLayout {
    private static final int MODE_LANDING = 0;
    private static final int MODE_SUGGEST = 1;
    private static final int MODE_RESULTS = 2;

    private static final String[] LANDING_LABELS = {"热搜", "搜索"};
    private static final String[] HISTORY_ONLY_LABEL = {"搜索记录"};
    private static final String PREF_SHOW_HOT = "search_show_hot";
    private static final String[] FILTER_KEYS = {"all", "video", "user"};

    static boolean showHot(Context context) {
        return NativeTheme.prefs(context).getBoolean(PREF_SHOW_HOT, true);
    }

    static void setShowHot(Context context, boolean show) {
        NativeTheme.prefs(context).edit().putBoolean(PREF_SHOW_HOT, show).apply();
    }
    private static final String[] FILTER_LABELS = {"全部", "视频", "用户"};

    interface OnOpen {
        void open(VideoItem videoItem);
    }

    interface OnOpenUser {
        void open(long mid);
    }

    interface OnOpenLink {
        void open(String url, String title);
    }

    interface OnExpandDrawer {
        void expand();
    }

    private final Context context;
    private final BiliApi api;
    private final OnOpen onOpen;
    private final OnOpenUser onOpenUser;
    private final OnOpenLink onOpenLink;
    private final OnExpandDrawer onExpandDrawer;
    private final Runnable onClose;
    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private final FrameLayout top;
    private final FrameLayout searchGlass;
    private final EditText field;
    private final ImageView clear;
    private final TextView status;
    private final FrameLayout contentHost;
    private final RecyclerView list;
    private final RecyclerView suggestionList;
    private final FrostedBackdropView headerBlur;
    private final View headerTint;
    private final SearchDrawerView drawer;

    private final ResultAdapter resultAdapter = new ResultAdapter();
    private final SuggestionAdapter suggestionAdapter;
    private final HistoryAdapter historyAdapter;

    private final List<String> hot = new ArrayList<>();
    private final List<String> history = new ArrayList<>();
    private int hotAttempts;
    private boolean hotLoaded;
    private boolean hotLoading;

    private int mode = MODE_LANDING;
    private int landingTab = 0;
    private int filterIndex = 0;
    private String activeTerm = "";
    private String activeFilter = "all";
    private int page = 1;
    private int numPages = 0;
    private int token = 0;
    private boolean loadingMore = false;
    private int topInset = 0;
    private int imeBottom = 0;

    private final Runnable suggestRunnable = new Runnable() {
        @Override
        public void run() {
            suggestNow();
        }
    };
    private final Runnable focusRunnable = new Runnable() {
        @Override
        public void run() {
            showKeyboard();
        }
    };

    SearchView(Context context, BiliApi api, OnOpen onOpen, OnOpenUser onOpenUser,
               OnOpenLink onOpenLink, OnExpandDrawer onExpandDrawer, Runnable onClose) {
        super(context);
        this.context = context;
        this.api = api;
        this.onOpen = onOpen;
        this.onOpenUser = onOpenUser;
        this.onOpenLink = onOpenLink;
        this.onExpandDrawer = onExpandDrawer;
        this.onClose = onClose;
        setBackgroundColor(NativeTheme.background(context));
        setClickable(true);

        this.topInset = statusBarHeight(context);
        this.top = new FrameLayout(context);
        this.top.setPadding(dp(10), this.topInset + dp(6), dp(10), 0);
        addView(this.top, new FrameLayout.LayoutParams(-1, this.topInset + dp(72)));

        this.searchGlass = new FrameLayout(context);
        this.searchGlass.setBackground(NativeTheme.rounded(NativeTheme.surface(context), dp(10)));
        this.top.addView(this.searchGlass, new FrameLayout.LayoutParams(-1, dp(60)));

        ImageView magnifier = new ImageView(context);
        magnifier.setImageResource(R.drawable.ic_nav_search);
        magnifier.setColorFilter(NativeTheme.tertiary(context));
        FrameLayout.LayoutParams magParams = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER_VERTICAL | Gravity.START);
        magParams.leftMargin = dp(16);
        this.searchGlass.addView(magnifier, magParams);

        this.field = new EditText(context);
        this.field.setSingleLine(true);
        this.field.setHint("搜索视频 / UP");
        this.field.setTextColor(NativeTheme.foreground(context));
        this.field.setHintTextColor(NativeTheme.tertiary(context));
        this.field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.0f);
        this.field.setTypeface(NativeTheme.bodyTypeface());
        this.field.setImeOptions(3);
        this.field.setPadding(dp(46), 0, dp(52), 0);
        this.field.setBackgroundColor(0);
        this.searchGlass.addView(this.field, new FrameLayout.LayoutParams(-1, -1));

        this.clear = new ImageView(context);
        this.clear.setImageResource(R.drawable.ic_input_clear);
        this.clear.setColorFilter(NativeTheme.secondary(context));
        this.clear.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        this.clear.setPadding(dp(11), dp(11), dp(11), dp(11));
        this.clear.setBackgroundColor(0);
        this.clear.setContentDescription("清除搜索内容");
        this.clear.setClickable(true);
        this.clear.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View view) {
                clearSearchText();
            }
        });
        FrameLayout.LayoutParams clearParams = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER_VERTICAL | Gravity.END);
        clearParams.rightMargin = dp(6);
        this.searchGlass.addView(this.clear, clearParams);

        this.list = new RecyclerView(context);
        this.list.setLayoutManager(new LinearLayoutManager(context));
        this.list.setBackgroundColor(0);
        this.list.setClipToPadding(false);
        this.list.setAdapter(this.resultAdapter);
        this.list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
                if (dy <= 0 || mode != MODE_RESULTS || loadingMore) return;
                if (numPages <= page || adapterItemCount() == 0) return;
                LinearLayoutManager lm = (LinearLayoutManager) recyclerView.getLayoutManager();
                if (lm != null && lm.findLastVisibleItemPosition() >= adapterItemCount() - 3) {
                    runSearch(activeTerm, activeFilter, page + 1, true);
                }
            }
        });

        this.suggestionList = new RecyclerView(context);
        this.suggestionList.setLayoutManager(new LinearLayoutManager(context));
        this.suggestionList.setBackgroundColor(0);
        this.suggestionList.setClipToPadding(false);
        this.suggestionAdapter = new SuggestionAdapter(context, new SuggestionAdapter.OnPick() {
            @Override
            public void pick(String str) {
                pickSuggestion(str);
            }
        });
        this.historyAdapter = new HistoryAdapter(context, new HistoryAdapter.OnPick() {
            @Override
            public void pick(String str) {
                pickSuggestion(str);
            }
        }, new HistoryAdapter.OnRemove() {
            @Override
            public void remove(String str) {
                history.clear();
                history.addAll(SearchHistoryStore.remove(context, str));
                historyAdapter.setItems(history);
                if (history.isEmpty()) {
                    status.setText("暂无搜索记录");
                    status.setVisibility(VISIBLE);
                }
            }
        }, new Runnable() {
            @Override
            public void run() {
                SearchHistoryStore.clear(context);
                history.clear();
                historyAdapter.setItems(history);
                status.setText("暂无搜索记录");
                status.setVisibility(VISIBLE);
            }
        });
        this.suggestionList.setAdapter(this.suggestionAdapter);

        this.contentHost = new FrameLayout(context);
        this.contentHost.setBackgroundColor(NativeTheme.background(context));
        this.contentHost.addView(this.list, new FrameLayout.LayoutParams(-1, -1));
        this.contentHost.addView(this.suggestionList, new FrameLayout.LayoutParams(-1, -1));
        addView(this.contentHost, new FrameLayout.LayoutParams(-1, -1));

        this.status = new TextView(context);
        this.status.setTextColor(NativeTheme.secondary(context));
        this.status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.0f);
        this.status.setTypeface(NativeTheme.bodyTypeface());
        this.status.setGravity(Gravity.CENTER);
        this.status.setVisibility(GONE);
        this.status.setPadding(dp(24), 0, dp(24), 0);
        addView(this.status, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        this.headerBlur = new FrostedBackdropView(context);
        FrameLayout.LayoutParams headerBlurParams = new FrameLayout.LayoutParams(-1, dp(72), Gravity.TOP);
        addView(this.headerBlur, headerBlurParams);
        this.headerBlur.setSource(this.contentHost);
        this.headerBlur.setFrameIntervalMs(45L);
        this.headerBlur.setBlurRadiusDp(44.0f);
        this.headerBlur.setGpuBlurEnabled(false);
        this.headerBlur.setFadeBottom(false);
        this.headerBlur.setSolidColor(NativeTheme.background(context));

        this.headerTint = new View(context);
        this.headerTint.setBackgroundColor(0);
        addView(this.headerTint, new FrameLayout.LayoutParams(-1, dp(72), Gravity.TOP));

        this.drawer = new SearchDrawerView(context);
        this.drawer.setBackdropSource(this.contentHost);
        this.drawer.setListener(new SearchDrawerView.Listener() {
            @Override
            public void onSelect(int index) {
                onDrawerSelect(index);
            }
        });
        this.drawer.setOnExpand(new SearchDrawerView.OnExpand() {
            @Override
            public void onExpand() {
                hideKeyboard();
                if (onExpandDrawer != null) onExpandDrawer.expand();
            }
        });
        addView(this.drawer, new FrameLayout.LayoutParams(-1, -1, Gravity.BOTTOM));

        this.top.bringToFront();
        this.drawer.bringToFront();
        this.status.bringToFront();

        this.field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                SearchView.this.main.removeCallbacks(suggestRunnable);
                String term = s == null ? "" : s.toString().trim();
                if (term.isEmpty()) {
                    SearchView.this.token++;
                    SearchView.this.loadingMore = false;
                    SearchView.this.showLanding();
                } else {
                    if (SearchView.this.mode != MODE_SUGGEST) {
                        SearchView.this.mode = MODE_SUGGEST;
                        SearchView.this.loadingMore = false;
                        SearchView.this.drawer.setVisibility(VISIBLE);
                        SearchView.this.drawer.setTabs(FILTER_LABELS, SearchView.this.filterIndex);
                        SearchView.this.status.setVisibility(GONE);
                    }
                    SearchView.this.main.postDelayed(suggestRunnable, 250L);
                }
                updateClearState();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        this.field.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == 3 || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_UP)) {
                    main.removeCallbacks(suggestRunnable);
                    searchNow();
                    hideKeyboard();
                    return true;
                }
                return false;
            }
        });

        applySearchChrome();
        updateClearState();
        this.landingTab = showHot(this.context) ? 0 : 1;
        showLanding();
        this.hotLoading = false;
        if (showHot(this.context)) loadHot();

        setOnApplyWindowInsetsListener(new OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                int insetTop = TopBlur.insetTop(view, insets);
                int oldIme = imeBottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    imeBottom = Math.max(0, insets.getInsets(WindowInsets.Type.ime()).bottom);
                } else {
                    int nav = navBarHeight(context);
                    int bottom = insets.getSystemWindowInsetBottom();
                    imeBottom = bottom > nav + dp(24) ? bottom : 0;
                }
                if (insetTop != topInset) {
                    topInset = insetTop;
                    applySearchChrome();
                }
                if (imeBottom != oldIme) applySearchChrome();
                return insets;
            }
        });
    }

    private void pickSuggestion(String value) {
        this.main.removeCallbacks(this.suggestRunnable);
        this.field.setText(value);
        this.field.setSelection(value.length());
        hideKeyboard();
        searchNow();
    }

    private void applySearchChrome() {
        int headerHeight = this.topInset + dp(72);
        this.top.setPadding(dp(10), this.topInset + dp(6), dp(10), 0);
        FrameLayout.LayoutParams topParams = (FrameLayout.LayoutParams) this.top.getLayoutParams();
        topParams.height = headerHeight;
        this.top.setLayoutParams(topParams);
        FrameLayout.LayoutParams blurParams = (FrameLayout.LayoutParams) this.headerBlur.getLayoutParams();
        blurParams.height = headerHeight;
        this.headerBlur.setLayoutParams(blurParams);
        FrameLayout.LayoutParams tintParams = (FrameLayout.LayoutParams) this.headerTint.getLayoutParams();
        tintParams.height = headerHeight;
        this.headerTint.setLayoutParams(tintParams);
        // The drawer stays pinned to the bottom and is never lifted by the IME;
        // only the scrollable content gets extra bottom room so the keyboard
        // cannot hide the last rows/suggestions.
        int bottomPad = Math.max(this.drawer.peekHeight() + dp(20), this.imeBottom + dp(24));
        this.list.setPadding(dp(10), headerHeight, dp(10), bottomPad);
        this.suggestionList.setPadding(0, headerHeight, 0, bottomPad);
    }

    void focus() {
        this.field.requestFocus();
        this.field.removeCallbacks(this.focusRunnable);
        this.field.postDelayed(this.focusRunnable, 120L);
    }

    private void showKeyboard() {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(this.field, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    void prepareForClose() {
        hideKeyboard();
        this.field.clearFocus();
    }

    private void updateClearState() {
        boolean hasText = this.field.getText().length() > 0;
        this.clear.setAlpha(hasText ? 1.0f : 0.45f);
    }

    private void clearSearchText() {
        this.main.removeCallbacks(this.suggestRunnable);
        this.token++;
        this.loadingMore = false;
        this.activeTerm = "";
        this.resultAdapter.clear();
        this.status.setText("");
        this.status.setVisibility(GONE);
        this.field.setText("");
        this.field.setSelection(0);
        this.list.scrollToPosition(0);
        this.suggestionList.scrollToPosition(0);
        updateClearState();
        if (this.mode != MODE_LANDING) showLanding();
        this.field.requestFocus();
    }

    void resetForClose() {
        this.main.removeCallbacks(this.suggestRunnable);
        this.token++;
        this.loadingMore = false;
        this.activeTerm = "";
        this.filterIndex = 0;
        this.activeFilter = FILTER_KEYS[0];
        this.field.setText("");
        this.resultAdapter.clear();
        this.status.setText("");
        this.status.setVisibility(GONE);
        this.list.scrollToPosition(0);
        this.suggestionList.scrollToPosition(0);
        this.history.clear();
        this.history.addAll(SearchHistoryStore.load(this.context));
        this.landingTab = showHot(this.context) ? 0 : 1;
        showLanding();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(this.field.getWindowToken(), 0);
        }
    }

    private void loadHot() {
        if (!showHot(this.context)) return;
        if (this.hotLoaded) {
            if (this.mode == MODE_LANDING && this.landingTab == 0) renderLanding();
            return;
        }
        if (this.hotLoading) return;
        this.hotLoading = true;
        this.pool.execute(new Runnable() {
            @Override
            public void run() {
                JSONArray array;
                JSONObject result = api.searchHot();
                final ArrayList<String> values = new ArrayList<>();
                if (result != null && result.optBoolean("ok", false) && (array = result.optJSONArray("items")) != null) {
                    for (int i = 0; i < array.length(); i++) {
                        JSONObject row = array.optJSONObject(i);
                        if (row != null) {
                            String keyword = row.optString("keyword", "");
                            if (!keyword.isEmpty() && !values.contains(keyword)) values.add(keyword);
                        }
                    }
                }
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        hotLoading = false;
                        if (!values.isEmpty()) {
                            hotLoaded = true;
                            hotAttempts = 0;
                            hot.clear();
                            hot.addAll(values);
                            if (mode == MODE_LANDING && landingTab == 0
                                && field.getText().toString().trim().isEmpty()) {
                                renderLanding();
                            }
                            return;
                        }
                        hotLoaded = false;
                        if (hotAttempts < 3) {
                            hotAttempts++;
                            main.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    loadHot();
                                }
                            }, 1200L * hotAttempts);
                        } else if (mode == MODE_LANDING && landingTab == 0 && hot.isEmpty()) {
                            status.setText("热搜加载失败，下拉重试或直接输入关键词");
                            status.setVisibility(VISIBLE);
                        }
                    }
                });
            }
        });
    }

    private void showLanding() {
        this.mode = MODE_LANDING;
        this.headerBlur.setSource(this.contentHost);
        this.list.setVisibility(GONE);
        this.suggestionList.setVisibility(VISIBLE);
        this.drawer.setVisibility(VISIBLE);
        if (showHot(this.context)) {
            this.drawer.setTabs(LANDING_LABELS, this.landingTab);
        } else {
            this.drawer.setTabs(HISTORY_ONLY_LABEL, 0);
        }
        renderLanding();
    }

    private void renderLanding() {
        if (this.mode != MODE_LANDING) return;
        boolean hotEnabled = showHot(this.context);
        if (this.landingTab == 1 || !hotEnabled) {
            this.history.clear();
            this.history.addAll(SearchHistoryStore.load(this.context));
            this.suggestionList.setAdapter(this.historyAdapter);
            this.historyAdapter.setItems(this.history);
            this.suggestionList.scrollToPosition(0);
            if (this.history.isEmpty()) {
                this.status.setText("暂无搜索记录");
                this.status.setVisibility(VISIBLE);
            } else {
                this.status.setVisibility(GONE);
            }
        } else {
            this.suggestionList.setAdapter(this.suggestionAdapter);
            this.suggestionAdapter.setItems(this.hot, true);
            this.suggestionList.scrollToPosition(0);
            if (this.hot.isEmpty()) {
                if (this.hotLoaded || this.hotAttempts >= 3) {
                    this.status.setText("热搜加载失败");
                    this.status.setVisibility(VISIBLE);
                } else {
                    this.status.setVisibility(GONE);
                }
            } else {
                this.status.setVisibility(GONE);
            }
            if (this.hot.isEmpty() && !this.hotLoaded) loadHot();
        }
        // Keep the drawer aligned with the active landing mode even if the
        // setting changed while the search page stayed alive.
        if (this.landingTab == 0 && !hotEnabled) {
            this.landingTab = 1;
            renderLanding();
        }
    }

    private void suggestNow() {
        final String term = this.field.getText().toString().trim();
        if (term.isEmpty()) {
            showLanding();
            return;
        }
        this.token++;
        final int current = this.token;
        this.pool.execute(new Runnable() {
            @Override
            public void run() {
                JSONArray array;
                JSONObject result = api.suggest(term);
                final ArrayList<String> values = new ArrayList<>();
                if (result != null && result.optBoolean("ok", false) && (array = result.optJSONArray("items")) != null) {
                    for (int i = 0; i < array.length(); i++) {
                        JSONObject row = array.optJSONObject(i);
                        if (row != null) {
                            String value = row.optString("value", "");
                            if (value.isEmpty()) value = row.optString("term", "");
                            if (!value.isEmpty()) values.add(value);
                        }
                    }
                }
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (current != token || mode != MODE_LANDING && mode != MODE_SUGGEST) return;
                        if (!field.getText().toString().trim().equals(term)) return;
                        mode = MODE_SUGGEST;
                        headerBlur.setSource(contentHost);
                        suggestionList.setAdapter(suggestionAdapter);
                        suggestionAdapter.setItems(values, false);
                        suggestionList.setVisibility(VISIBLE);
                        list.setVisibility(GONE);
                        drawer.setVisibility(VISIBLE);
                        drawer.setTabs(FILTER_LABELS, filterIndex);
                        status.setVisibility(GONE);
                    }
                });
            }
        });
    }

    private void enterResultsMode() {
        this.mode = MODE_RESULTS;
        this.headerBlur.setSource(this.contentHost);
        this.suggestionList.setVisibility(GONE);
        this.list.setVisibility(VISIBLE);
        this.drawer.setVisibility(VISIBLE);
        this.drawer.setTabs(FILTER_LABELS, this.filterIndex);
    }

    private void searchNow() {
        this.main.removeCallbacks(this.suggestRunnable);
        final String term = this.field.getText().toString().trim();
        if (term.isEmpty()) {
            showLanding();
            return;
        }
        this.history.clear();
        this.history.addAll(SearchHistoryStore.add(this.context, term));
        this.filterIndex = 0;
        this.activeFilter = FILTER_KEYS[this.filterIndex];
        this.activeTerm = term;
        runSearch(term, this.activeFilter, 1, false);
    }

    private void onDrawerSelect(int index) {
        if (this.mode == MODE_RESULTS || this.mode == MODE_SUGGEST) {
            if (index < 0 || index >= FILTER_KEYS.length) return;
            if (this.mode == MODE_RESULTS && index == this.filterIndex) return;
            this.filterIndex = index;
            this.drawer.setSelected(index, true);
            String term = this.field.getText().toString().trim();
            if (!term.isEmpty()) {
                hideKeyboard();
                this.activeTerm = term;
                this.activeFilter = FILTER_KEYS[index];
                runSearch(term, this.activeFilter, 1, false);
            }
        } else if (this.mode == MODE_LANDING) {
            boolean hotEnabled = showHot(this.context);
            int tabCount = hotEnabled ? LANDING_LABELS.length : 1;
            if (index < 0 || index >= tabCount) return;
            this.landingTab = hotEnabled ? index : 1;
            this.drawer.setSelected(index, true);
            this.suggestionList.scrollToPosition(0);
            renderLanding();
        }
    }

    private void runSearch(final String term, final String filter, final int nextPage, final boolean append) {
        this.token++;
        final int current = this.token;
        this.activeTerm = term;
        this.activeFilter = filter;
        this.page = nextPage;
        this.loadingMore = append;
        if (!append) {
            this.resultAdapter.clear();
            this.numPages = 0;
            this.status.setText("搜索中…");
            this.status.setVisibility(VISIBLE);
        }
        enterResultsMode();
        this.pool.execute(new Runnable() {
            @Override
            public void run() {
                final JSONObject result = api.search(term, nextPage, filter);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        applySearchResult(current, result, append, nextPage, filter);
                    }
                });
            }
        });
    }

    private void applySearchResult(int current, JSONObject result, boolean append, int appliedPage, String filter) {
        if (current != this.token) return;
        this.loadingMore = false;
        boolean ok = result != null && result.optBoolean("ok", false);
        ArrayList<Hit> hits = new ArrayList<>();
        if (ok) {
            JSONArray array = result.optJSONArray("items");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    JSONObject row = array.optJSONObject(i);
                    if (row == null) continue;
                    Hit hit = Hit.from(row);
                    if (hit != null) hits.add(hit);
                }
            }
        }
        if (append) {
            this.resultAdapter.append(hits);
        } else {
            this.resultAdapter.setItems(hits);
            this.numPages = ok ? result.optInt("numPages", 0) : 0;
            this.page = appliedPage;
        }
        if (!append) {
            if (!ok) {
                String message = result == null ? "" : result.optString("error", "");
                this.status.setText(TextUtils.isEmpty(message) ? "搜索失败，请稍后重试" : message);
                this.status.setVisibility(VISIBLE);
            } else if (hits.isEmpty()) {
                this.status.setText(emptyMessage(filter));
                this.status.setVisibility(VISIBLE);
            } else {
                this.status.setVisibility(GONE);
            }
            int prefetched = 0;
            int qn = NativeTheme.quality(getContext());
            for (int i = 0; i < hits.size() && prefetched < 4; i++) {
                Hit hit = hits.get(i);
                if (hit.video == null) continue;
                this.api.prefetchPlayQuality(hit.video, qn, prefetched < 2);
                prefetched++;
            }
        }
    }

    private static String emptyMessage(String filter) {
        if ("video".equals(filter) || "all".equals(filter)) return "video".equals(filter) ? "没有找到相关视频" : "没有找到相关内容";
        if ("user".equals(filter)) return "没有找到相关用户";
        if ("bangumi".equals(filter)) return "没有找到相关番剧";
        if ("film".equals(filter)) return "没有找到相关影视";
        if ("live".equals(filter)) return "没有找到相关直播";
        return "没有找到相关内容";
    }

    private int adapterItemCount() {
        return this.resultAdapter.getItemCount();
    }

    private void openHit(Hit hit) {
        hideKeyboard();
        if ("user".equals(hit.kind)) {
            if (this.onOpenUser != null) this.onOpenUser.open(hit.id);
            return;
        }
        String url = hit.link();
        if (!url.isEmpty() && this.onOpenLink != null) this.onOpenLink.open(url, hit.title);
    }

    private void openVideo(VideoItem item) {
        hideKeyboard();
        if (item != null && this.onOpen != null) this.onOpen.open(item);
    }

    void destroy() {
        this.token++;
        this.main.removeCallbacks(this.suggestRunnable);
        this.main.removeCallbacks(this.focusRunnable);
        this.pool.shutdownNow();
    }

    private int dp(float value) {
        return NativeTheme.dp(this.context, value);
    }

    private static void applyPressBackground(View view) {
        TypedValue value = new TypedValue();
        if (view.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true)) {
            view.setBackgroundResource(value.resourceId);
        }
    }

    private static int statusBarHeight(Context context) {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : NativeTheme.dp(context, 24.0f);
    }

    private static int navBarHeight(Context context) {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : NativeTheme.dp(context, 24.0f);
    }

    private static final class Hit {
        String kind;
        VideoItem video;
        long id;
        long mediaId;
        String title = "";
        String cover = "";
        String meta = "";
        String desc = "";

        static Hit from(JSONObject row) {
            String kind = row.optString("kind", "video");
            Hit hit = new Hit();
            hit.kind = kind;
            try {
                if ("user".equals(kind)) {
                    hit.id = row.optLong("mid", 0L);
                    hit.title = row.optString("title", "");
                    hit.cover = row.optString("cover", "");
                    hit.meta = row.optString("meta", "");
                    hit.desc = row.optString("desc", "");
                } else if ("bangumi".equals(kind) || "film".equals(kind)) {
                    hit.id = row.optLong("season_id", 0L);
                    hit.mediaId = row.optLong("media_id", 0L);
                    hit.title = row.optString("title", "");
                    hit.cover = row.optString("cover", "");
                    hit.meta = row.optString("meta", "");
                    hit.desc = row.optString("desc", "");
                } else if ("live".equals(kind)) {
                    hit.id = row.optLong("room_id", 0L);
                    hit.title = row.optString("title", "");
                    hit.cover = row.optString("cover", "");
                    hit.meta = row.optString("meta", "");
                    hit.desc = row.optString("desc", "");
                } else {
                    hit.kind = "video";
                    hit.video = VideoItem.from(row);
                    if (hit.video == null) return null;
                    hit.title = hit.video.title;
                }
            } catch (Throwable ignored) {
                return null;
            }
            return hit;
        }

        String link() {
            if ("bangumi".equals(this.kind) || "film".equals(this.kind)) {
                if (this.id > 0) return "https://www.bilibili.com/bangumi/play/ss" + this.id;
                if (this.mediaId > 0) return "https://www.bilibili.com/bangumi/media/md" + this.mediaId;
                return "";
            }
            if ("live".equals(this.kind) && this.id > 0) {
                return "https://live.bilibili.com/" + this.id;
            }
            return "";
        }
    }

    private final class ResultAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final List<Hit> items = new ArrayList<>();

        void setItems(List<Hit> values) {
            this.items.clear();
            if (values != null) this.items.addAll(values);
            notifyDataSetChanged();
        }

        void append(List<Hit> values) {
            if (values == null || values.isEmpty()) return;
            int start = this.items.size();
            this.items.addAll(values);
            notifyItemRangeInserted(start, values.size());
        }

        void clear() {
            this.items.clear();
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position) {
            Hit hit = this.items.get(position);
            if (hit.video != null) return 0;
            if ("user".equals(hit.kind)) return 1;
            return 2;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            if (viewType == 0) {
                VideoRowView row = new VideoRowView(context);
                RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(-1, -2);
                params.topMargin = dp(6);
                row.setLayoutParams(params);
                return new VideoHolder(row);
            }
            SimpleResultRow row = new SimpleResultRow(context, viewType == 1);
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(-1, -2);
            row.setLayoutParams(params);
            return new SimpleHolder(row);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            final Hit hit = this.items.get(position);
            if (holder instanceof VideoHolder) {
                VideoRowView row = ((VideoHolder) holder).row;
                row.setItem(hit.video, new Runnable() {
                    @Override
                    public void run() {
                        Haptics.tap(row);
                        openVideo(hit.video);
                    }
                });
            } else if (holder instanceof SimpleHolder) {
                SimpleResultRow row = ((SimpleHolder) holder).row;
                row.setData(hit, new Runnable() {
                    @Override
                    public void run() {
                        Haptics.tap(row);
                        openHit(hit);
                    }
                });
            }
        }

        @Override
        public int getItemCount() {
            return this.items.size();
        }
    }

    private static final class VideoHolder extends RecyclerView.ViewHolder {
        final VideoRowView row;

        VideoHolder(VideoRowView row) {
            super(row);
            this.row = row;
        }
    }

    private static final class SimpleHolder extends RecyclerView.ViewHolder {
        final SimpleResultRow row;

        SimpleHolder(SimpleResultRow row) {
            super(row);
            this.row = row;
        }
    }

    /** Row used for 用户 / 番剧 / 影视 / 直播 search results. */
    private static final class SimpleResultRow extends LinearLayout {
        private final ImageView cover;
        private final TextView title;
        private final TextView meta;
        private final TextView desc;

        SimpleResultRow(Context context, boolean avatar) {
            super(context);
            setOrientation(LinearLayout.HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(NativeTheme.dp(context, 16.0f), NativeTheme.dp(context, 8.0f),
                NativeTheme.dp(context, 16.0f), NativeTheme.dp(context, 8.0f));
            setMinimumHeight(NativeTheme.dp(context, avatar ? 76.0f : 88.0f));
            applyPressBackground(this);

            int cw = NativeTheme.dp(context, avatar ? 52.0f : 118.0f);
            int ch = NativeTheme.dp(context, avatar ? 52.0f : 66.0f);
            this.cover = new ImageView(context);
            this.cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable bg;
            if (avatar) {
                bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(NativeTheme.mediaPlaceholder(context));
            } else {
                bg = new GradientDrawable();
                bg.setCornerRadius(NativeTheme.videoCornerRadius(context));
                bg.setColor(NativeTheme.mediaPlaceholder(context));
            }
            this.cover.setBackground(bg);
            this.cover.setClipToOutline(true);
            addView(this.cover, new LayoutParams(cw, ch));

            LinearLayout copy = new LinearLayout(context);
            copy.setOrientation(LinearLayout.VERTICAL);
            LayoutParams copyParams = new LayoutParams(0, -2, 1.0f);
            copyParams.leftMargin = NativeTheme.dp(context, 12.0f);
            addView(copy, copyParams);

            this.title = new TextView(context);
            this.title.setTextColor(NativeTheme.foreground(context));
            this.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            this.title.setTypeface(NativeTheme.bodyTypeface());
            this.title.setMaxLines(2);
            this.title.setEllipsize(TextUtils.TruncateAt.END);
            NativeTheme.applyIosLineHeight(this.title, 17.0f);
            copy.addView(this.title, new LayoutParams(-1, -2));

            this.meta = new TextView(context);
            this.meta.setTextColor(NativeTheme.secondary(context));
            this.meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
            this.meta.setTypeface(NativeTheme.bodyTypeface());
            this.meta.setSingleLine(true);
            this.meta.setEllipsize(TextUtils.TruncateAt.END);
            LayoutParams metaParams = new LayoutParams(-1, -2);
            metaParams.topMargin = NativeTheme.dp(context, 5.0f);
            copy.addView(this.meta, metaParams);

            this.desc = new TextView(context);
            this.desc.setTextColor(NativeTheme.tertiary(context));
            this.desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
            this.desc.setTypeface(NativeTheme.bodyTypeface());
            this.desc.setSingleLine(true);
            this.desc.setEllipsize(TextUtils.TruncateAt.END);
            LayoutParams descParams = new LayoutParams(-1, -2);
            descParams.topMargin = NativeTheme.dp(context, 3.0f);
            copy.addView(this.desc, descParams);
        }

        void setData(final Hit hit, final Runnable open) {
            this.title.setText(hit.title);
            this.meta.setText(hit.meta);
            boolean hasDesc = !TextUtils.isEmpty(hit.desc);
            this.desc.setVisibility(hasDesc ? VISIBLE : GONE);
            this.desc.setText(hit.desc);
            this.cover.setImageDrawable(null);
            if (!TextUtils.isEmpty(hit.cover)) {
                Glide.with(this).load(hit.cover).centerCrop().into(this.cover);
            }
            setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    open.run();
                }
            });
        }
    }

    private static final class SuggestionAdapter extends RecyclerView.Adapter<SuggestionAdapter.Holder> {
        private final Context context;
        private final OnPick onPick;
        private final List<String> items = new ArrayList<>();
        private boolean hot = false;

        interface OnPick {
            void pick(String str);
        }

        SuggestionAdapter(Context context, OnPick onPick) {
            this.context = context;
            this.onPick = onPick;
        }

        void setItems(List<String> values, boolean hot) {
            this.items.clear();
            if (values != null) this.items.addAll(values);
            this.hot = hot;
            notifyDataSetChanged();
        }

        @Override
        public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout root = new LinearLayout(this.context);
            root.setOrientation(LinearLayout.VERTICAL);
            LinearLayout row = new LinearLayout(this.context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(NativeTheme.dp(this.context, 20.0f), 0, NativeTheme.dp(this.context, 20.0f), 0);
            root.addView(row, new LinearLayout.LayoutParams(-1, NativeTheme.dp(this.context, 54.0f)));

            TextView rank = new TextView(this.context);
            rank.setTextColor(NativeTheme.tertiary(this.context));
            rank.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            rank.setTypeface(NativeTheme.boldTypeface());
            rank.setGravity(Gravity.CENTER);
            row.addView(rank, new LinearLayout.LayoutParams(NativeTheme.dp(this.context, 22.0f), -2));

            TextView word = new TextView(this.context);
            word.setTextColor(NativeTheme.foreground(this.context));
            word.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            word.setTypeface(NativeTheme.bodyTypeface());
            word.setSingleLine(true);
            word.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams wordParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
            wordParams.leftMargin = NativeTheme.dp(this.context, 12.0f);
            row.addView(word, wordParams);

            View line = new View(this.context);
            line.setBackgroundColor(NativeTheme.hairline(this.context));
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(-1, Math.max(1, NativeTheme.dp(this.context, 0.5f)));
            lineParams.leftMargin = NativeTheme.dp(this.context, 18.0f);
            lineParams.rightMargin = NativeTheme.dp(this.context, 18.0f);
            root.addView(line, lineParams);
            root.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new Holder(root, rank, word);
        }

        @Override
        public void onBindViewHolder(Holder holder, int position) {
            final String value = this.items.get(position);
            boolean showRank = this.hot;
            holder.rank.setVisibility(showRank ? VISIBLE : INVISIBLE);
            holder.rank.setText(showRank ? String.valueOf(position + 1) : "");
            holder.rank.setTextColor((!showRank || position >= 3) ? NativeTheme.tertiary(this.context) : NativeTheme.navBlue(this.context));
            holder.word.setText(value);
            holder.root.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    Haptics.tap(v);
                    onPick.pick(value);
                }
            });
        }

        @Override
        public int getItemCount() {
            return this.items.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView rank;
            final LinearLayout root;
            final TextView word;

            Holder(LinearLayout root, TextView rank, TextView word) {
                super(root);
                this.root = root;
                this.rank = rank;
                this.word = word;
            }
        }
    }

    /** History list with a per-item remove button and a trailing clear-all row. */
    private static final class HistoryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final Context context;
        private final OnPick onPick;
        private final OnRemove onRemove;
        private final Runnable onClear;
        private final List<String> items = new ArrayList<>();

        interface OnPick {
            void pick(String str);
        }

        interface OnRemove {
            void remove(String str);
        }

        HistoryAdapter(Context context, OnPick onPick, OnRemove onRemove, Runnable onClear) {
            this.context = context;
            this.onPick = onPick;
            this.onRemove = onRemove;
            this.onClear = onClear;
        }

        void setItems(List<String> values) {
            this.items.clear();
            if (values != null) this.items.addAll(values);
            notifyDataSetChanged();
        }

        @Override
        public int getItemCount() {
            return this.items.isEmpty() ? 0 : this.items.size() + 1;
        }

        @Override
        public int getItemViewType(int position) {
            return position >= this.items.size() ? 1 : 0;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            if (viewType == 1) {
                TextView clear = new TextView(this.context);
                clear.setText("清空搜索记录");
                clear.setTextColor(NativeTheme.secondary(this.context));
                clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.0f);
                clear.setTypeface(NativeTheme.bodyTypeface());
                clear.setGravity(Gravity.CENTER);
                clear.setLayoutParams(new RecyclerView.LayoutParams(-1, NativeTheme.dp(this.context, 54.0f)));
                applyPressBackground(clear);
                return new ClearHolder(clear);
            }
            LinearLayout root = new LinearLayout(this.context);
            root.setOrientation(LinearLayout.VERTICAL);
            LinearLayout row = new LinearLayout(this.context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(NativeTheme.dp(this.context, 20.0f), 0, NativeTheme.dp(this.context, 8.0f), 0);
            root.addView(row, new LinearLayout.LayoutParams(-1, NativeTheme.dp(this.context, 50.0f)));

            TextView word = new TextView(this.context);
            word.setTextColor(NativeTheme.foreground(this.context));
            word.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            word.setTypeface(NativeTheme.bodyTypeface());
            word.setSingleLine(true);
            word.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(word, new LinearLayout.LayoutParams(0, -2, 1.0f));

            TextView remove = new TextView(this.context);
            remove.setText("×");
            remove.setTextColor(NativeTheme.tertiary(this.context));
            remove.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19.0f);
            remove.setTypeface(NativeTheme.bodyTypeface());
            remove.setGravity(Gravity.CENTER);
            remove.setContentDescription("删除这条搜索记录");
            applyPressBackground(remove);
            row.addView(remove, new LinearLayout.LayoutParams(NativeTheme.dp(this.context, 40.0f), NativeTheme.dp(this.context, 40.0f)));

            View line = new View(this.context);
            line.setBackgroundColor(NativeTheme.hairline(this.context));
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(-1, Math.max(1, NativeTheme.dp(this.context, 0.5f)));
            lineParams.leftMargin = NativeTheme.dp(this.context, 20.0f);
            lineParams.rightMargin = NativeTheme.dp(this.context, 20.0f);
            root.addView(line, lineParams);
            root.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new EntryHolder(root, word, remove);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            if (holder instanceof ClearHolder) {
                final TextView clear = ((ClearHolder) holder).view;
                clear.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Haptics.tap(v);
                        onClear.run();
                    }
                });
                return;
            }
            final String value = this.items.get(position);
            EntryHolder entry = (EntryHolder) holder;
            entry.word.setText(value);
            entry.root.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    Haptics.tap(v);
                    onPick.pick(value);
                }
            });
            entry.remove.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    Haptics.tap(v);
                    onRemove.remove(value);
                }
            });
        }

        static final class EntryHolder extends RecyclerView.ViewHolder {
            final LinearLayout root;
            final TextView word;
            final TextView remove;

            EntryHolder(LinearLayout root, TextView word, TextView remove) {
                super(root);
                this.root = root;
                this.word = word;
                this.remove = remove;
            }
        }

        static final class ClearHolder extends RecyclerView.ViewHolder {
            final TextView view;

            ClearHolder(TextView view) {
                super(view);
                this.view = view;
            }
        }
    }
}
