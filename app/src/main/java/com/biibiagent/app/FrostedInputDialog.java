package com.biibiagent.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * App-styled frosted-glass input dialog shared by the send-comment, send-danmaku
 * and reply flows. The screen behind is live-blurred through FrostedBackdropView
 * and the card itself is a rounded glass surface matching the bottom drawers.
 */
final class FrostedInputDialog {
    interface OnSubmit {
        void submit(String text);
    }

    private static final Pattern URL_PATTERN = Pattern.compile(
        "(?i)(?:https?://|www\\.)[^\\s<>\"'，。！？；：、（）()\\[\\]【】《》「」『』]+"
            + "|(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+(?:com|cn|net|org|tv|cc|me|io|top|xyz|info|link|vip|site|club|app|dev|co)(?::\\d+)?(?:/[^\\s<>\"'，。！？；：、（）()\\[\\]【】《》「」『』]*)?"
    );

    private FrostedInputDialog() {
    }

    static void show(Context context, String title, String hint, String initialText,
                     String positiveLabel, boolean multiLine, int maxLength, final OnSubmit onSubmit) {
        showInternal(context, title, hint, initialText, positiveLabel, multiLine, maxLength,
            null, null, onSubmit);
    }

    /**
     * Reply variant: shows the original comment above the input, with clickable
     * links and a copy-all button under it. Buttons and submit flow stay the same.
     */
    static void showReply(Context context, String title, String hint, String initialText,
                          String positiveLabel, boolean multiLine, int maxLength,
                          String originalRaw, Map<String, String> emotes, final OnSubmit onSubmit) {
        showReplySheet(context, title, hint, initialText, positiveLabel, maxLength,
            originalRaw, emotes, onSubmit);
    }

    /**
     * Reply composer: a bottom sheet over the blurred comment page. The original
     * comment sits directly on the white sheet (no gray quote block), links are
     * pink and clickable, and long originals collapse to three lines with a
     * right-aligned "展开原文" / "收起原文" action.
     */
    private static void showReplySheet(Context context, String title, String hint, String initialText,
                                       String positiveLabel, int maxLength,
                                       String originalRaw, Map<String, String> emotes,
                                       final OnSubmit onSubmit) {
        if (context == null) return;
        final Activity activity = findActivity(context);
        final Context themed = activity != null ? activity : context;
        final boolean dark = NativeTheme.isDark(themed);
        final int surface = dark ? 0xFF17181D : 0xFFFFFFFF;
        final Dialog dialog = new Dialog(themed, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final FrameLayout root = new FrameLayout(themed);
        root.setClickable(true);
        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        // Normal bottom drawer: transparent tap-outside area, no blur and no
        // white/dim scrim behind the sheet.
        ScrollView sheet = new ScrollView(themed);
        sheet.setClickable(true);
        sheet.setFillViewport(false);
        sheet.setVerticalScrollBarEnabled(false);
        sheet.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sheet.setClipToOutline(true);
        sheet.setBackgroundColor(surface);
        sheet.setElevation(NativeTheme.dp(themed, 18.0f));
        float radius = NativeTheme.dp(themed, 28.0f);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(surface);
        sheetBg.setCornerRadii(new float[]{radius, radius, radius, radius, 0f, 0f, 0f, 0f});
        sheet.setBackground(sheetBg);

        LinearLayout content = new LinearLayout(themed);
        content.setOrientation(LinearLayout.VERTICAL);
        int padH = NativeTheme.dp(themed, 20.0f);
        content.setPadding(padH, NativeTheme.dp(themed, 8.0f), padH, NativeTheme.dp(themed, 12.0f));
        sheet.addView(content, new ScrollView.LayoutParams(-1, -2));

        View grip = new View(themed);
        grip.setBackground(NativeTheme.rounded(dark ? 0xFF3A3C44 : 0xFFDCDEE5, NativeTheme.dp(themed, 2.0f)));
        LinearLayout.LayoutParams gripLp = new LinearLayout.LayoutParams(
            NativeTheme.dp(themed, 36.0f), NativeTheme.dp(themed, 4.0f));
        gripLp.gravity = Gravity.CENTER_HORIZONTAL;
        gripLp.bottomMargin = NativeTheme.dp(themed, 10.0f);
        content.addView(grip, gripLp);

        LinearLayout header = new LinearLayout(themed);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(NativeTheme.dp(themed, 34.0f));
        content.addView(header, new LinearLayout.LayoutParams(-1, -2));

        TextView heading = new TextView(themed);
        String headingText = title == null ? "" : title;
        SpannableStringBuilder titleSpan = new SpannableStringBuilder(headingText);
        int at = headingText.indexOf('@');
        if (at >= 0) {
            titleSpan.setSpan(new ForegroundColorSpan(NativeTheme.TAB_PINK), at, titleSpan.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        heading.setText(titleSpan);
        heading.setTextColor(dark ? 0xFFFFFFFF : 0xFF17181C);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.0f);
        heading.setTypeface(NativeTheme.titleTypeface());
        heading.setIncludeFontPadding(false);
        heading.setSingleLine(true);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1.0f));

        TextView close = new TextView(themed);
        close.setText("✕");
        close.setTextColor(dark ? 0xFF9A9DA8 : 0xFF8D909A);
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        close.setTypeface(NativeTheme.bodyTypeface());
        close.setGravity(Gravity.CENTER);
        close.setIncludeFontPadding(false);
        close.setBackground(NativeTheme.circle(dark ? 0xFF26272D : 0xFFF6F7F9));
        close.setClickable(true);
        close.setFocusable(true);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        header.addView(close, new LinearLayout.LayoutParams(
            NativeTheme.dp(themed, 32.0f), NativeTheme.dp(themed, 32.0f)));

        int screenW = themed.getResources().getDisplayMetrics().widthPixels;
        int quoteWidth = Math.max(1, screenW - padH * 2 - NativeTheme.dp(themed, 15.0f));
        boolean hasOriginal = originalRaw != null && !CommentText.plain(originalRaw).isEmpty();
        String copyText = hasOriginal ? CommentText.plain(originalRaw) : "";
        TextView copyButton = null;
        if (hasOriginal) {
            LinearLayout quote = new LinearLayout(themed);
            quote.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable line = new GradientDrawable();
            line.setColor(dark ? 0x66FB7299 : 0xFFFFD0DE);
            line.setCornerRadius(NativeTheme.dp(themed, 1.0f));
            LayerDrawable quoteBg = new LayerDrawable(new Drawable[]{line});
            quoteBg.setLayerGravity(0, Gravity.LEFT | Gravity.FILL_VERTICAL);
            quoteBg.setLayerWidth(0, Math.max(1, NativeTheme.dp(themed, 2.0f)));
            quote.setBackground(quoteBg);
            quote.setPadding(NativeTheme.dp(themed, 15.0f), NativeTheme.dp(themed, 1.0f), 0,
                NativeTheme.dp(themed, 1.0f));
            LinearLayout.LayoutParams quoteLp = new LinearLayout.LayoutParams(-1, -2);
            quoteLp.topMargin = NativeTheme.dp(themed, 12.0f);
            content.addView(quote, quoteLp);

            LinearLayout quoteHead = new LinearLayout(themed);
            quoteHead.setOrientation(LinearLayout.HORIZONTAL);
            quoteHead.setGravity(Gravity.CENTER_VERTICAL);
            quoteHead.setMinimumHeight(NativeTheme.dp(themed, 22.0f));
            LinearLayout.LayoutParams qhLp = new LinearLayout.LayoutParams(-1, -2);
            qhLp.bottomMargin = NativeTheme.dp(themed, 7.0f);
            quote.addView(quoteHead, qhLp);

            View dot = new View(themed);
            dot.setBackground(NativeTheme.circle(NativeTheme.TAB_PINK));
            quoteHead.addView(dot, new LinearLayout.LayoutParams(
                NativeTheme.dp(themed, 5.0f), NativeTheme.dp(themed, 5.0f)));
            TextView label = new TextView(themed);
            label.setText("原文");
            label.setTextColor(NativeTheme.tertiary(themed));
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            label.setTypeface(NativeTheme.titleTypeface());
            label.setLetterSpacing(0.08f);
            label.setIncludeFontPadding(false);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-2, -2);
            labelLp.leftMargin = NativeTheme.dp(themed, 6.0f);
            quoteHead.addView(label, labelLp);
            View spacer = new View(themed);
            quoteHead.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1.0f));

            copyButton = new TextView(themed);
            copyButton.setText("复制原文");
            copyButton.setTextColor(NativeTheme.tertiary(themed));
            copyButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            copyButton.setTypeface(NativeTheme.bodyTypeface());
            copyButton.setIncludeFontPadding(false);
            copyButton.setPadding(NativeTheme.dp(themed, 6.0f), NativeTheme.dp(themed, 6.0f),
                NativeTheme.dp(themed, 0.0f), NativeTheme.dp(themed, 6.0f));
            copyButton.setClickable(true);
            copyButton.setFocusable(true);
            quoteHead.addView(copyButton, new LinearLayout.LayoutParams(-2, -2));

            final TextView copyView = copyButton;
            final String copiedText = copyText;
            copyButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Haptics.tap(v);
                    try {
                        ClipboardManager manager = (ClipboardManager) themed.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (manager != null) {
                            manager.setPrimaryClip(ClipData.newPlainText("评论内容", copiedText));
                            copyView.setText("已复制");
                            copyView.setTextColor(NativeTheme.TAB_PINK);
                            copyView.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    if (copyView != null) {
                                        copyView.setText("复制原文");
                                        copyView.setTextColor(NativeTheme.tertiary(themed));
                                    }
                                }
                            }, 1500L);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });

            TextView originalView = new TextView(themed);
            originalView.setTextColor(dark ? 0xFFFFFFFF : 0xFF2B2D35);
            originalView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            originalView.setTypeface(NativeTheme.bodyTypeface());
            NativeTheme.applyIosLineHeight(originalView, 23.5f);
            originalView.setLetterSpacing(0.006f);
            originalView.setIncludeFontPadding(false);
            originalView.setHighlightColor(0);
            originalView.setMovementMethod(LinkMovementMethod.getInstance());
            CharSequence built = CommentText.build(themed, originalRaw, emotes, 15, originalView);
            CharSequence sourceText = linkify(built, themed);
            quote.addView(originalView, new LinearLayout.LayoutParams(-1, -2));
            new OriginalQuoteController(themed, originalView, sourceText, quoteWidth, 3).bind();
        }

        final EditText input = new EditText(themed);
        input.setSingleLine(false);
        input.setMaxLines(4);
        input.setHorizontallyScrolling(false);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setHint(hint);
        if (initialText != null && !initialText.isEmpty()) {
            input.setText(initialText);
            input.setSelection(initialText.length());
        }
        input.setTextColor(dark ? 0xFFFFFFFF : 0xFF23252D);
        input.setHintTextColor(NativeTheme.tertiary(themed));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.0f);
        input.setTypeface(NativeTheme.bodyTypeface());
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength > 0 ? maxLength : 1000)});
        GradientDrawable inputBg = NativeTheme.rounded(dark ? 0xFF1D1E24 : 0xFFFFFFFF, NativeTheme.dp(themed, 16.0f));
        inputBg.setStroke(Math.max(1, NativeTheme.dp(themed, 1.5f)), NativeTheme.TAB_PINK);
        input.setBackground(inputBg);
        input.setMinHeight(NativeTheme.dp(themed, 58.0f));
        input.setMinimumHeight(NativeTheme.dp(themed, 58.0f));
        int inH = NativeTheme.dp(themed, 15.0f);
        int inV = NativeTheme.dp(themed, 14.0f);
        input.setPadding(inH, inV, inH, inV);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(-1, -2);
        inputLp.topMargin = NativeTheme.dp(themed, 16.0f);
        content.addView(input, inputLp);

        LinearLayout footer = new LinearLayout(themed);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(-1, -2);
        footerLp.topMargin = NativeTheme.dp(themed, 14.0f);
        content.addView(footer, footerLp);

        final int effectiveMax = maxLength > 0 ? maxLength : 1000;
        final TextView counter = new TextView(themed);
        counter.setTextColor(NativeTheme.tertiary(themed));
        counter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        counter.setTypeface(NativeTheme.bodyTypeface());
        counter.setLetterSpacing(0.03f);
        counter.setIncludeFontPadding(false);
        int initialLength = initialText == null ? 0 : initialText.length();
        counter.setText(initialLength + " / " + effectiveMax);
        footer.addView(counter, new LinearLayout.LayoutParams(0, -2, 1.0f));
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                counter.setText((s == null ? 0 : s.length()) + " / " + effectiveMax);
            }
        });

        TextView cancel = new TextView(themed);
        cancel.setText("取消");
        cancel.setTextColor(NativeTheme.secondary(themed));
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        cancel.setTypeface(NativeTheme.bodyTypeface());
        cancel.setGravity(Gravity.CENTER);
        cancel.setIncludeFontPadding(false);
        cancel.setPadding(NativeTheme.dp(themed, 14.0f), NativeTheme.dp(themed, 10.0f),
            NativeTheme.dp(themed, 14.0f), NativeTheme.dp(themed, 10.0f));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        footer.addView(cancel, new LinearLayout.LayoutParams(-2, -2));

        final TextView send = new TextView(themed);
        send.setText(positiveLabel == null ? "发送" : positiveLabel);
        send.setTextColor(Color.WHITE);
        send.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        send.setTypeface(NativeTheme.titleTypeface());
        send.setGravity(Gravity.CENTER);
        send.setIncludeFontPadding(false);
        send.setBackground(NativeTheme.rounded(NativeTheme.TAB_PINK, NativeTheme.dp(themed, 999.0f)));
        send.setPadding(NativeTheme.dp(themed, 26.0f), 0, NativeTheme.dp(themed, 26.0f), 0);
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(-2, NativeTheme.dp(themed, 40.0f));
        sendLp.leftMargin = NativeTheme.dp(themed, 8.0f);
        footer.addView(send, sendLp);

        final Runnable submit = new Runnable() {
            @Override
            public void run() {
                String text = input.getText().toString().trim();
                if (text.isEmpty()) {
                    Toast.makeText(themed, "回复内容不能为空", Toast.LENGTH_SHORT).show();
                    return;
                }
                dialog.dismiss();
                if (onSubmit != null) onSubmit.submit(text);
            }
        };
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Haptics.tap(v);
                submit.run();
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submit.run();
                    return true;
                }
                return false;
            }
        });

        View homeBar = new View(themed);
        homeBar.setBackground(NativeTheme.rounded(dark ? 0xE6FFFFFF : 0xE617181C, NativeTheme.dp(themed, 3.0f)));
        LinearLayout.LayoutParams homeLp = new LinearLayout.LayoutParams(
            NativeTheme.dp(themed, 134.0f), NativeTheme.dp(themed, 5.0f));
        homeLp.gravity = Gravity.CENTER_HORIZONTAL;
        homeLp.topMargin = NativeTheme.dp(themed, 13.0f);
        content.addView(homeBar, homeLp);

        int contentWidth = screenW;
        content.measure(
            View.MeasureSpec.makeMeasureSpec(contentWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int intrinsicSheetH = content.getMeasuredHeight();
        final int screenH = themed.getResources().getDisplayMetrics().heightPixels;
        final int baseMaxSheetH = Math.max(NativeTheme.dp(themed, 240.0f),
            Math.min(Math.round(screenH * 0.80f), NativeTheme.dp(themed, 620.0f)));
        final int topGap = NativeTheme.dp(themed, 12.0f);
        final int minKeyboard = NativeTheme.dp(themed, 80.0f);
        final int scrollPad = NativeTheme.dp(themed, 16.0f);
        final int sheetH = Math.min(intrinsicSheetH, baseMaxSheetH);
        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(-1, sheetH, Gravity.BOTTOM);
        root.addView(sheet, sheetLp);
        final int[] currentMaxH = {baseMaxSheetH};
        // The drawer height follows the content: expanding/collapsing the
        // original text grows or shrinks the sheet instead of leaving a fixed
        // height with awkward inner scrolling.
        content.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                int contentH = bottom - top;
                if (contentH <= 0) return;
                int nextH = Math.min(contentH, currentMaxH[0]);
                ViewGroup.LayoutParams lp = sheet.getLayoutParams();
                if (lp != null && lp.height != nextH) {
                    lp.height = nextH;
                    sheet.setLayoutParams(lp);
                }
            }
        });

        final int[] lastKeyboard = {0};
        final OnApplyWindowInsetsListener insetsListener = new OnApplyWindowInsetsListener() {
            @Override
            public WindowInsetsCompat onApplyWindowInsets(View v, WindowInsetsCompat insets) {
                int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                if (ime < minKeyboard) ime = 0;
                if (ime != lastKeyboard[0]) {
                    lastKeyboard[0] = ime;
                    int rootH = root.getHeight() > 0 ? root.getHeight() : screenH;
                    adjustReplySheetForKeyboard(sheet, content, input, currentMaxH, baseMaxSheetH,
                        rootH, ime, topGap, scrollPad, themed);
                }
                return insets;
            }
        };
        ViewCompat.setOnApplyWindowInsetsListener(root, insetsListener);

        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                ViewCompat.setOnApplyWindowInsetsListener(root, null);
            }
        });
        dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            @Override
            public void onShow(android.content.DialogInterface d) {
                Window window = dialog.getWindow();
                if (window != null) {
                    window.setBackgroundDrawable(new ColorDrawable(0));
                    window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                    // Do not focus the input or open the keyboard automatically;
                    // IME visibility is handled manually above when the user taps.
                    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                        | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
                    window.setDimAmount(0.0f);
                }
                root.setFocusableInTouchMode(true);
                root.requestFocus();
                ViewCompat.requestApplyInsets(root);
                sheet.setAlpha(0f);
                sheet.setTranslationY(NativeTheme.dp(themed, 36.0f));
                sheet.animate().translationY(0f).alpha(1f).setDuration(260L)
                    .setInterpolator(DrawerMotion.easeOut()).start();
            }
        });
        dialog.show();
    }

    private static void adjustReplySheetForKeyboard(final ScrollView sheet, final LinearLayout content,
                                                    final EditText input, int[] currentMaxH,
                                                    int baseMaxHeight, int rootHeight, final int covered,
                                                    int topGap, final int scrollPad, Context themed) {
        int maxH = baseMaxHeight;
        if (covered > 0) {
            maxH = Math.max(NativeTheme.dp(themed, 200.0f),
                Math.min(baseMaxHeight, rootHeight - covered - topGap));
        }
        currentMaxH[0] = maxH;
        int contentH = content.getHeight() > 0 ? content.getHeight() : content.getMeasuredHeight();
        int nextH = Math.min(contentH, maxH);
        ViewGroup.LayoutParams lp = sheet.getLayoutParams();
        if (lp != null && lp.height != nextH) {
            lp.height = nextH;
            sheet.setLayoutParams(lp);
        }
        // Lift the sheet above the keyboard. Its top edge moves up with the
        // keyboard, while the available sheet height grows up to the cap.
        sheet.setTranslationY(-covered);
        if (covered > 0) {
            sheet.post(new Runnable() {
                @Override
                public void run() {
                    if (!input.hasFocus()) return;
                    Rect inputRect = new Rect();
                    input.getDrawingRect(inputRect);
                    content.offsetDescendantRectToMyCoords(input, inputRect);
                    int target = Math.max(0, inputRect.bottom + scrollPad - sheet.getHeight());
                    if (target > sheet.getScrollY()) {
                        int maxScroll = Math.max(0, content.getHeight() - sheet.getHeight());
                        sheet.smoothScrollTo(0, Math.min(target, maxScroll));
                    }
                }
            });
        }
    }

    private static void showInternal(Context context, String title, String hint, String initialText,
                                     String positiveLabel, boolean multiLine, int maxLength,
                                     String originalRaw, Map<String, String> emotes,
                                     final OnSubmit onSubmit) {
        if (context == null) return;
        final Activity activity = findActivity(context);
        final Context themed = activity != null ? activity : context;
        final boolean dark = NativeTheme.isDark(themed);
        final Dialog dialog = new Dialog(themed, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final FrameLayout root = new FrameLayout(themed);
        root.setClickable(true);
        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        View source = null;
        if (activity != null && activity.getWindow() != null) {
            source = activity.getWindow().getDecorView();
        }
        if (source != null) {
            FrostedBackdropView backdrop = new FrostedBackdropView(themed);
            backdrop.setClickable(false);
            backdrop.setFocusable(false);
            backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            backdrop.setBlurRadiusDp(46.0f);
            backdrop.setFrameIntervalMs(60L);
            backdrop.setGpuBlurEnabled(false);
            backdrop.setFadeBottom(false);
            backdrop.setTint(dark ? 0x8A0C0D10 : 0x70F3EEE5);
            backdrop.setSource(source);
            root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        } else {
            root.setBackgroundColor(dark ? 0xCC0F1013 : 0xCCF5F1EA);
        }

        final FrameLayout card = new FrameLayout(themed);
        card.setClickable(true);
        card.setElevation(NativeTheme.dp(themed, 18.0f));
        float radius = NativeTheme.dp(themed, 22.0f);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(dark ? 0xE616171B : 0xE6FCFCFD);
        cardBg.setCornerRadius(radius);
        card.setBackground(cardBg);
        card.setClipToOutline(true);
        if (source != null) {
            FrostedBackdropView glass = new FrostedBackdropView(themed);
            glass.setClickable(false);
            glass.setFocusable(false);
            glass.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            glass.setBlurRadiusDp(52.0f);
            glass.setFrameIntervalMs(55L);
            glass.setGpuBlurEnabled(false);
            glass.setFadeBottom(false);
            glass.setTint(dark ? 0xB814161A : 0xC8FCFCFD);
            glass.setSource(source);
            card.addView(glass, new FrameLayout.LayoutParams(-1, -1));
        }

        LinearLayout content = new LinearLayout(themed);
        content.setOrientation(LinearLayout.VERTICAL);
        int padH = NativeTheme.dp(themed, 22.0f);
        content.setPadding(padH, NativeTheme.dp(themed, 20.0f), padH, NativeTheme.dp(themed, 16.0f));
        card.addView(content, new FrameLayout.LayoutParams(-1, -2));

        final boolean replyMode = originalRaw != null && !CommentText.plain(originalRaw).isEmpty();
        TextView heading = new TextView(themed);
        heading.setText(title);
        heading.setTextColor(NativeTheme.foreground(themed));
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        heading.setTypeface(NativeTheme.titleTypeface());
        heading.setLetterSpacing(0.01f);
        heading.setIncludeFontPadding(false);
        content.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        if (replyMode) {
            LinearLayout quote = new LinearLayout(themed);
            quote.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable line = new GradientDrawable();
            line.setColor(dark ? 0x66FB7299 : 0xFFFFD0DE);
            line.setCornerRadius(NativeTheme.dp(themed, 1.0f));
            LayerDrawable quoteBg = new LayerDrawable(new Drawable[]{line});
            quoteBg.setLayerGravity(0, Gravity.LEFT | Gravity.FILL_VERTICAL);
            quoteBg.setLayerWidth(0, Math.max(1, NativeTheme.dp(themed, 2.0f)));
            quote.setBackground(quoteBg);
            quote.setPadding(NativeTheme.dp(themed, 15.0f), NativeTheme.dp(themed, 1.0f), 0,
                NativeTheme.dp(themed, 1.0f));
            LinearLayout.LayoutParams quoteLp = new LinearLayout.LayoutParams(-1, -2);
            quoteLp.topMargin = NativeTheme.dp(themed, 12.0f);
            content.addView(quote, quoteLp);

            TextView originalView = new TextView(themed);
            originalView.setTextColor(dark ? 0xFFFFFFFF : 0xFF2B2D35);
            originalView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            originalView.setTypeface(NativeTheme.bodyTypeface());
            NativeTheme.applyIosLineHeight(originalView, 23.5f);
            originalView.setLetterSpacing(0.006f);
            originalView.setIncludeFontPadding(false);
            originalView.setHighlightColor(0);
            originalView.setMovementMethod(LinkMovementMethod.getInstance());
            CharSequence built = CommentText.build(themed, originalRaw, emotes, 15, originalView);
            CharSequence sourceText = linkify(built, themed);
            quote.addView(originalView, new LinearLayout.LayoutParams(-1, -2));
            int side0 = NativeTheme.dp(themed, 22.0f);
            int screenW0 = themed.getResources().getDisplayMetrics().widthPixels;
            int quoteWidth = Math.max(1, screenW0 - side0 * 2 - padH * 2 - NativeTheme.dp(themed, 15.0f));
            new OriginalQuoteController(themed, originalView, sourceText, quoteWidth, 3).bind();

            final String copyText = CommentText.plain(originalRaw);
            TextView copy = new TextView(themed);
            copy.setText("复制");
            copy.setTextColor(NativeTheme.TAB_PINK);
            copy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
            copy.setTypeface(NativeTheme.titleTypeface());
            copy.setLetterSpacing(0.02f);
            copy.setIncludeFontPadding(false);
            copy.setGravity(Gravity.CENTER);
            int cH = NativeTheme.dp(themed, 13.0f);
            int cV = NativeTheme.dp(themed, 6.0f);
            copy.setPadding(cH, cV, cH, cV);
            copy.setBackground(NativeTheme.rounded(dark ? 0x29FB7299 : 0xFFFFE8EF, NativeTheme.dp(themed, 11.0f)));
            copy.setClickable(true);
            copy.setFocusable(true);
            copy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Haptics.tap(v);
                    try {
                        ClipboardManager manager = (ClipboardManager) themed.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (manager != null) {
                            manager.setPrimaryClip(ClipData.newPlainText("评论内容", copyText));
                            Toast.makeText(themed, "已复制全部内容", Toast.LENGTH_SHORT).show();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(-2, -2);
            copyLp.topMargin = NativeTheme.dp(themed, 9.0f);
            copyLp.gravity = Gravity.END;
            quote.addView(copy, copyLp);
        }

        final EditText input = new EditText(themed);
        if (multiLine) {
            input.setSingleLine(false);
            input.setMaxLines(4);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            input.setImeOptions(EditorInfo.IME_FLAG_NO_ENTER_ACTION);
        } else {
            input.setSingleLine(true);
            input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        }
        input.setHint(hint);
        if (initialText != null && !initialText.isEmpty()) {
            input.setText(initialText);
            input.setSelection(initialText.length());
        }
        input.setTextColor(NativeTheme.foreground(themed));
        input.setHintTextColor(NativeTheme.tertiary(themed));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.0f);
        input.setTypeface(NativeTheme.bodyTypeface());
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength > 0 ? maxLength : 1000)});
        GradientDrawable inputBg = NativeTheme.rounded(dark ? 0x1FFFFFFF : 0x11000000, NativeTheme.dp(themed, 14.0f));
        inputBg.setStroke(Math.max(1, NativeTheme.dp(themed, 0.6f)), NativeTheme.hairline(themed));
        input.setBackground(inputBg);
        input.setMinHeight(0);
        input.setMinimumHeight(0);
        int inH = NativeTheme.dp(themed, 14.0f);
        int inV = NativeTheme.dp(themed, 10.0f);
        input.setPadding(inH, inV, inH, inV);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(-1, -2);
        inputLp.topMargin = NativeTheme.dp(themed, 14.0f);
        content.addView(input, inputLp);

        LinearLayout actions = new LinearLayout(themed);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = NativeTheme.dp(themed, 16.0f);
        content.addView(actions, actionsLp);

        TextView cancel = new TextView(themed);
        cancel.setText("取消");
        cancel.setTextColor(NativeTheme.secondary(themed));
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        cancel.setTypeface(NativeTheme.bodyTypeface());
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(NativeTheme.dp(themed, 16.0f), NativeTheme.dp(themed, 10.0f),
            NativeTheme.dp(themed, 16.0f), NativeTheme.dp(themed, 10.0f));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        actions.addView(cancel, new LinearLayout.LayoutParams(-2, -2));

        final TextView send = new TextView(themed);
        send.setText(positiveLabel);
        send.setTextColor(Color.WHITE);
        send.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        send.setTypeface(NativeTheme.titleTypeface());
        send.setGravity(Gravity.CENTER);
        GradientDrawable sendBg = NativeTheme.rounded(NativeTheme.TAB_PINK, NativeTheme.dp(themed, 19.0f));
        send.setBackground(sendBg);
        send.setPadding(NativeTheme.dp(themed, 24.0f), NativeTheme.dp(themed, 10.0f),
            NativeTheme.dp(themed, 24.0f), NativeTheme.dp(themed, 10.0f));
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(-2, -2);
        sendLp.leftMargin = NativeTheme.dp(themed, 8.0f);
        actions.addView(send, sendLp);

        final Runnable submit = new Runnable() {
            @Override
            public void run() {
                String text = input.getText().toString().trim();
                if (text.isEmpty()) {
                    Toast.makeText(themed, hint != null && hint.contains("弹幕") ? "弹幕不能为空"
                        : (hint != null && hint.contains("评论") ? "评论不能为空" : "内容不能为空"), Toast.LENGTH_SHORT).show();
                    return;
                }
                dialog.dismiss();
                if (onSubmit != null) onSubmit.submit(text);
            }
        };
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Haptics.tap(v);
                submit.run();
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN && !multiLine)) {
                    submit.run();
                    return true;
                }
                return false;
            }
        });

        View border = new View(themed);
        GradientDrawable borderBg = new GradientDrawable();
        borderBg.setColor(0);
        borderBg.setCornerRadius(radius);
        borderBg.setStroke(Math.max(1, NativeTheme.dp(themed, 0.6f)), NativeTheme.drawerOutline(themed));
        border.setBackground(borderBg);
        border.setClickable(false);
        border.setFocusable(false);
        card.addView(border, new FrameLayout.LayoutParams(-1, -1));

        // The glass layer is MATCH_PARENT, so the card must have an explicit
        // measured height; wrapping a MATCH_PARENT child would stretch the
        // dialog card to the full screen height.
        int side = NativeTheme.dp(themed, 22.0f);
        int screenW = themed.getResources().getDisplayMetrics().widthPixels;
        int cardW = Math.max(1, screenW - side * 2);
        content.measure(
            View.MeasureSpec.makeMeasureSpec(cardW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(-1, content.getMeasuredHeight(), Gravity.CENTER);
        cardLp.leftMargin = side;
        cardLp.rightMargin = side;
        root.addView(card, cardLp);

        if (replyMode) {
            final int[] lastIme = {0};
            final OnApplyWindowInsetsListener replyInsetsListener = new OnApplyWindowInsetsListener() {
                @Override
                public WindowInsetsCompat onApplyWindowInsets(View v, WindowInsetsCompat insets) {
                    int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                    if (ime < NativeTheme.dp(themed, 80.0f)) ime = 0;
                    if (ime != lastIme[0]) {
                        lastIme[0] = ime;
                        int rootH = root.getHeight() > 0 ? root.getHeight()
                            : themed.getResources().getDisplayMetrics().heightPixels;
                        int cardH = card.getHeight() > 0 ? card.getHeight() : content.getMeasuredHeight();
                        float normalTop = (rootH - cardH) / 2.0f;
                        float desiredTop = (rootH - ime - cardH) / 2.0f;
                        float minTop = NativeTheme.dp(themed, 12.0f);
                        if (desiredTop < minTop) desiredTop = minTop;
                        card.setTranslationY(desiredTop - normalTop);
                    }
                    return insets;
                }
            };
            ViewCompat.setOnApplyWindowInsetsListener(root, replyInsetsListener);
            dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(android.content.DialogInterface d) {
                    ViewCompat.setOnApplyWindowInsetsListener(root, null);
                }
            });
        }

        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            @Override
            public void onShow(android.content.DialogInterface d) {
                Window window = dialog.getWindow();
                if (window != null) {
                    window.setBackgroundDrawable(new ColorDrawable(0));
                    window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                    if (replyMode) {
                        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
                    } else {
                        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                    }
                    window.setDimAmount(0.0f);
                }
                if (replyMode) {
                    // Reply card opens cleanly: no input focus and no keyboard
                    // until the user taps the field.
                    root.setFocusableInTouchMode(true);
                    root.requestFocus();
                    ViewCompat.requestApplyInsets(root);
                } else {
                    input.requestFocus();
                    input.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            InputMethodManager imm = (InputMethodManager) themed.getSystemService(Context.INPUT_METHOD_SERVICE);
                            if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                        }
                    }, 100L);
                }
            }
        });
        dialog.show();
    }

    /**
     * Original-comment text inside the reply sheet. Long originals collapse to
     * three lines with a black ellipsis right after the text and a gray
     * right-aligned action. Expanding shows the full text with the same action
     * pinned to the same right edge.
     */
    static final class OriginalQuoteController {
        private final Context context;
        private final TextView view;
        private final CharSequence source;
        private final int width;
        private final int collapsedLines;
        private boolean overflowChecked;
        private boolean overflow;
        private boolean expanded;
        private Runnable onHeightChanged;

        void setOnHeightChanged(Runnable callback) {
            this.onHeightChanged = callback;
        }

        OriginalQuoteController(Context context, TextView view, CharSequence source, int width, int collapsedLines) {
            this.context = context;
            this.view = view;
            this.source = source;
            this.width = width;
            this.collapsedLines = collapsedLines;
        }

        void bind() {
            // Show the complete original comment by default; "收起原文"
            // collapses it to three lines with a right-aligned "展开原文".
            this.expanded = true;
            apply();
        }

        private void apply() {
            if (this.view == null || this.source == null) return;
            if (!this.overflowChecked) {
                Layout full = buildLayout(this.source, this.width);
                this.overflow = full != null && full.getLineCount() > this.collapsedLines;
                this.overflowChecked = true;
            }
            if (!this.overflow) {
                this.expanded = false;
                this.view.setMaxLines(Integer.MAX_VALUE);
                this.view.setEllipsize(null);
                this.view.setText(this.source);
                return;
            }
            if (this.expanded) {
                this.view.setMaxLines(Integer.MAX_VALUE);
                this.view.setEllipsize(null);
                this.view.setText(buildCollapsedOrExpanded(true));
            } else {
                this.view.setMaxLines(this.collapsedLines);
                this.view.setEllipsize(null);
                this.view.setText(buildCollapsedOrExpanded(false));
            }
        }

        private SpannableStringBuilder buildCollapsedOrExpanded(boolean expand) {
            SpannableStringBuilder action = new SpannableStringBuilder(expand ? "收起原文" : "展开原文");
            action.setSpan(new ForegroundColorSpan(NativeTheme.tertiary(this.context)),
                0, action.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            action.setSpan(new RelativeSizeSpan(12.0f / 14.5f),
                0, action.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            action.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    expanded = !expanded;
                    apply();
                    if (onHeightChanged != null) onHeightChanged.run();
                }

                @Override
                public void updateDrawState(TextPaint ds) {
                    ds.setColor(NativeTheme.tertiary(context));
                    ds.setUnderlineText(false);
                }
            }, 0, action.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

            if (expand) {
                SpannableStringBuilder body = new SpannableStringBuilder(this.source);
                float actionWidth = actionWidth(action);
                Layout base = buildLayout(this.source, this.width);
                int lines = base == null ? 0 : base.getLineCount();
                float lastWidth = base == null || lines == 0 ? 0f : base.getLineWidth(lines - 1);
                if (lastWidth + actionWidth + dp(8.0f) > this.width) {
                    body.append("\n");
                }
                return pinToRight(body, action, Integer.MAX_VALUE);
            }

            // Locate the longest prefix that still leaves room on the last
            // allowed line for the ellipsis, a gap and the action.
            int lo = 0;
            int hi = this.source.length();
            while (lo < hi) {
                int mid = (lo + hi + 1) >>> 1;
                SpannableStringBuilder candidate = collapsedCandidate(mid, action);
                Layout layout = buildLayout(candidate, this.width);
                if (layout != null && layout.getLineCount() <= this.collapsedLines) {
                    lo = mid;
                } else {
                    hi = mid - 1;
                }
            }
            int cut = safeCut(this.source, lo);
            SpannableStringBuilder body = new SpannableStringBuilder(this.source.subSequence(0, cut));
            int dotStart = body.length();
            body.append("…");
            body.setSpan(new ForegroundColorSpan(NativeTheme.foreground(this.context)),
                dotStart, body.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return pinToRight(body, action, this.collapsedLines);
        }

        private SpannableStringBuilder collapsedCandidate(int cut, SpannableStringBuilder action) {
            int end = Math.max(0, Math.min(cut, this.source.length()));
            SpannableStringBuilder out = new SpannableStringBuilder(this.source.subSequence(0, end));
            int dotStart = out.length();
            out.append("…");
            out.setSpan(new ForegroundColorSpan(NativeTheme.foreground(this.context)),
                dotStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.append(" ");
            out.append(action);
            return out;
        }

        private SpannableStringBuilder pinToRight(SpannableStringBuilder body,
                                                  SpannableStringBuilder action, int maxLines) {
            Layout base = buildLayout(body, this.width);
            int baseLines = base == null ? 0 : base.getLineCount();
            float baseWidth = base == null || baseLines == 0 ? 0f : base.getLineWidth(baseLines - 1);
            float gap = this.width - baseWidth - actionWidth(action) - 1.0f;
            SpannableStringBuilder result = null;
            float useGap = Math.max(0f, gap);
            for (int tries = 0; tries < 18; tries++) {
                SpannableStringBuilder out = new SpannableStringBuilder(body);
                if (useGap > 0.5f) {
                    int spacerStart = out.length();
                    out.append("\u200B");
                    out.setSpan(new WidthSpan(useGap), spacerStart, spacerStart + 1,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                out.append(action);
                result = out;
                Layout layout = buildLayout(out, this.width);
                if (layout != null && layout.getLineCount() <= maxLines) {
                    return out;
                }
                useGap -= dp(1.0f);
                if (useGap <= 0f) {
                    useGap = 0f;
                }
            }
            return result == null ? body : result;
        }

        private float actionWidth(CharSequence action) {
            TextPaint paint = new TextPaint(this.view.getPaint());
            Layout measured = StaticLayout.Builder.obtain(action, 0, action.length(), paint, 1000000)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(this.view.getIncludeFontPadding())
                .build();
            return measured.getLineCount() > 0 ? measured.getLineWidth(0) : 0f;
        }

        private Layout buildLayout(CharSequence text, int width) {
            if (width <= 0 || text == null) return null;
            TextPaint paint = new TextPaint(this.view.getPaint());
            return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(this.view.getLineSpacingExtra(), this.view.getLineSpacingMultiplier())
                .setIncludePad(this.view.getIncludeFontPadding())
                .setBreakStrategy(this.view.getBreakStrategy())
                .setHyphenationFrequency(this.view.getHyphenationFrequency())
                .setMaxLines(Integer.MAX_VALUE)
                .build();
        }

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

        private float dp(float value) {
            return value * this.context.getResources().getDisplayMetrics().density;
        }
    }

    private static final class WidthSpan extends ReplacementSpan {
        private final int width;

        WidthSpan(float widthPx) {
            this.width = Math.max(0, Math.round(widthPx));
        }

        @Override
        public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            return this.width;
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end,
                         float x, int top, int y, int bottom, Paint paint) {
        }
    }

    static CharSequence linkify(CharSequence source, final Context themed) {
        SpannableStringBuilder builder = new SpannableStringBuilder(source);
        String plain = builder.toString();
        Matcher matcher = URL_PATTERN.matcher(plain);
        while (matcher.find()) {
            int start = matcher.start();
            int end = matcher.end();
            while (end > start && isTrailingUrlPunctuation(plain.charAt(end - 1))) {
                end--;
            }
            if (end - start < 4) continue;
            final String url = normalizeUrl(plain.substring(start, end));
            ClickableSpan span = new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    // Reply links only copy the URL; never open an in-app browser.
                    try {
                        ClipboardManager manager = (ClipboardManager) themed.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (manager != null) {
                            manager.setPrimaryClip(ClipData.newPlainText("链接", url));
                            Toast.makeText(themed, "已复制链接", Toast.LENGTH_SHORT).show();
                        }
                    } catch (Throwable ignored) {
                    }
                }

                @Override
                public void updateDrawState(TextPaint ds) {
                    ds.setColor(NativeTheme.TAB_PINK);
                    ds.setUnderlineText(true);
                }
            };
            builder.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return builder;
    }

    private static boolean isTrailingUrlPunctuation(char c) {
        return c == '.' || c == ',' || c == ';' || c == ':' || c == '!' || c == '?'
            || c == '，' || c == '。' || c == '！' || c == '？' || c == '；' || c == '：'
            || c == '、' || c == '」' || c == '』';
    }

    private static String normalizeUrl(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.regionMatches(true, 0, "http://", 0, 7)
            || value.regionMatches(true, 0, "https://", 0, 8)) {
            return value;
        }
        return "https://" + value;
    }

    private static Activity findActivity(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof Activity) return (Activity) current;
            current = ((ContextWrapper) current).getBaseContext();
        }
        return null;
    }
}
