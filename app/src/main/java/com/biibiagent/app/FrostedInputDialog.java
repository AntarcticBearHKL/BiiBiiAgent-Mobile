package com.biibiagent.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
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
        showInternal(context, title, hint, initialText, positiveLabel, multiLine, maxLength,
            originalRaw, emotes, onSubmit);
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

        TextView heading = new TextView(themed);
        heading.setText(title);
        heading.setTextColor(NativeTheme.foreground(themed));
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.0f);
        heading.setTypeface(NativeTheme.titleTypeface());
        heading.setIncludeFontPadding(false);
        content.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        if (originalRaw != null && !CommentText.plain(originalRaw).isEmpty()) {
            LinearLayout quote = new LinearLayout(themed);
            quote.setOrientation(LinearLayout.VERTICAL);
            int qRad = NativeTheme.dp(themed, 14.0f);
            GradientDrawable quoteBg = NativeTheme.rounded(dark ? 0x14FFFFFF : 0x0D000000, qRad);
            quoteBg.setStroke(Math.max(1, NativeTheme.dp(themed, 0.5f)), NativeTheme.hairline(themed));
            quote.setBackground(quoteBg);
            int qH = NativeTheme.dp(themed, 13.0f);
            quote.setPadding(qH, NativeTheme.dp(themed, 11.0f), qH, NativeTheme.dp(themed, 9.0f));
            LinearLayout.LayoutParams quoteLp = new LinearLayout.LayoutParams(-1, -2);
            quoteLp.topMargin = NativeTheme.dp(themed, 12.0f);
            content.addView(quote, quoteLp);

            TextView originalView = new TextView(themed);
            originalView.setTextColor(NativeTheme.foreground(themed));
            originalView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            originalView.setTypeface(NativeTheme.bodyTypeface());
            originalView.setLineSpacing(NativeTheme.dp(themed, 3.0f), 1.0f);
            originalView.setIncludeFontPadding(false);
            CharSequence built = CommentText.build(themed, originalRaw, emotes, 15, originalView);
            originalView.setText(linkify(built, themed));
            originalView.setMovementMethod(LinkMovementMethod.getInstance());
            originalView.setHighlightColor(0);
            originalView.setMaxLines(8);
            originalView.setEllipsize(TextUtils.TruncateAt.END);
            quote.addView(originalView, new LinearLayout.LayoutParams(-1, -2));

            final String copyText = CommentText.plain(originalRaw);
            TextView copy = new TextView(themed);
            copy.setText("复制");
            copy.setTextColor(NativeTheme.TAB_PINK);
            copy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            copy.setTypeface(NativeTheme.titleTypeface());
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

        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            @Override
            public void onShow(android.content.DialogInterface d) {
                Window window = dialog.getWindow();
                if (window != null) {
                    window.setBackgroundDrawable(new ColorDrawable(0));
                    window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                        | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                    window.setDimAmount(0.0f);
                }
                input.requestFocus();
                input.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        InputMethodManager imm = (InputMethodManager) themed.getSystemService(Context.INPUT_METHOD_SERVICE);
                        if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                    }
                }, 100L);
            }
        });
        dialog.show();
    }

    private static CharSequence linkify(CharSequence source, final Context themed) {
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
                    openUrl(themed, url);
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

    private static void openUrl(Context themed, String url) {
        if (themed instanceof MainActivity) {
            ((MainActivity) themed).openLink(url, url);
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            themed.startActivity(intent);
        } catch (Throwable ignored) {
        }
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
