package com.biibiagent.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Map;

/**
 * Reply composer embedded in the shared bottom drawer. Content matches the
 * existing reply panel, but the drawer itself handles the sheet, grip and
 * expansion/crossfade animation.
 */
final class ReplyComposerPanel extends ScrollView {
    interface OnSubmit {
        void submit(String text);
    }

    interface Listener {
        void onHeightChanged();

        void onCloseRequested();
    }

    private final Context context;
    private final LinearLayout content;
    private final TextView heading;
    private final FrameLayout quoteSlot;
    private final EditText input;
    private final TextView counter;
    private final TextView copyButton;
    private String copyText = "";
    private final int padH;
    private final int padTop;
    private final int basePadBottom;
    private Listener listener;
    private OnSubmit onSubmit;
    private int maxLength = 1000;
    private int imeInset;
    private FrostedInputDialog.OriginalQuoteController quoteController;
    private final Runnable heightRunnable = new Runnable() {
        @Override
        public void run() {
            if (listener != null) listener.onHeightChanged();
        }
    };

    ReplyComposerPanel(Context context, Listener listener) {
        super(context);
        this.context = context;
        this.listener = listener;
        setFillViewport(false);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(View.OVER_SCROLL_NEVER);
        setClipToOutline(true);
        setBackgroundColor(0);
        setFocusableInTouchMode(true);

        this.padH = dp(20);
        this.padTop = dp(2);
        this.basePadBottom = dp(12);
        this.content = new LinearLayout(context);
        this.content.setOrientation(LinearLayout.VERTICAL);
        this.content.setPadding(this.padH, this.padTop, this.padH, this.basePadBottom);
        addView(this.content, new ScrollView.LayoutParams(-1, -2));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(dp(34));
        this.content.addView(header, new LinearLayout.LayoutParams(-1, -2));

        this.heading = new TextView(context);
        this.heading.setTextColor(NativeTheme.foreground(context));
        this.heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        this.heading.setTypeface(NativeTheme.titleTypeface());
        this.heading.setIncludeFontPadding(false);
        this.heading.setSingleLine(true);
        this.heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(this.heading, new LinearLayout.LayoutParams(0, -2, 1f));

        this.copyButton = new TextView(context);
        this.copyButton.setText("复制");
        this.copyButton.setTextColor(NativeTheme.TAB_PINK);
        this.copyButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        this.copyButton.setTypeface(NativeTheme.titleTypeface());
        this.copyButton.setLetterSpacing(0.02f);
        this.copyButton.setGravity(Gravity.CENTER);
        this.copyButton.setIncludeFontPadding(false);
        int copyH = dp(13);
        int copyV = dp(6);
        this.copyButton.setPadding(copyH, copyV, copyH, copyV);
        this.copyButton.setBackground(NativeTheme.rounded(
            NativeTheme.isDark(context) ? 0x29FB7299 : 0xFFFFE8EF, dp(11)));
        this.copyButton.setClickable(true);
        this.copyButton.setFocusable(true);
        this.copyButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                copyOriginal();
            }
        });
        header.addView(this.copyButton, new LinearLayout.LayoutParams(-2, -2));

        this.quoteSlot = new FrameLayout(context);
        this.quoteSlot.setVisibility(GONE);
        this.content.addView(this.quoteSlot, new LinearLayout.LayoutParams(-1, -2));

        this.input = new EditText(context);
        this.input.setSingleLine(false);
        this.input.setMaxLines(4);
        this.input.setHorizontallyScrolling(false);
        this.input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        this.input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        this.input.setTextColor(NativeTheme.isDark(context) ? 0xFFFFFFFF : 0xFF23252D);
        this.input.setHintTextColor(NativeTheme.tertiary(context));
        this.input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        this.input.setTypeface(NativeTheme.bodyTypeface());
        GradientDrawable inputBg = NativeTheme.rounded(
            NativeTheme.isDark(context) ? 0xFF1D1E24 : 0xFFFFFFFF, dp(16));
        inputBg.setStroke(Math.max(1, dp(1.5f)), NativeTheme.TAB_PINK);
        this.input.setBackground(inputBg);
        this.input.setMinHeight(dp(58));
        this.input.setMinimumHeight(dp(58));
        this.input.setPadding(dp(15), dp(14), dp(15), dp(14));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(-1, -2);
        inputLp.topMargin = dp(16);
        this.content.addView(this.input, inputLp);

        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(-1, -2);
        footerLp.topMargin = dp(14);
        this.content.addView(footer, footerLp);

        this.counter = new TextView(context);
        this.counter.setTextColor(NativeTheme.tertiary(context));
        this.counter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        this.counter.setTypeface(NativeTheme.bodyTypeface());
        this.counter.setLetterSpacing(0.03f);
        this.counter.setIncludeFontPadding(false);
        footer.addView(this.counter, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView cancel = new TextView(context);
        cancel.setText("取消");
        cancel.setTextColor(NativeTheme.secondary(context));
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        cancel.setTypeface(NativeTheme.bodyTypeface());
        cancel.setGravity(Gravity.CENTER);
        cancel.setIncludeFontPadding(false);
        cancel.setPadding(dp(14), dp(10), dp(14), dp(10));
        cancel.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (ReplyComposerPanel.this.listener != null) {
                    ReplyComposerPanel.this.listener.onCloseRequested();
                }
            }
        });
        footer.addView(cancel, new LinearLayout.LayoutParams(-2, -2));

        TextView send = new TextView(context);
        send.setText("发送");
        send.setTextColor(0xFFFFFFFF);
        send.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        send.setTypeface(NativeTheme.titleTypeface());
        send.setGravity(Gravity.CENTER);
        send.setIncludeFontPadding(false);
        send.setBackground(NativeTheme.rounded(NativeTheme.TAB_PINK, dp(999)));
        send.setPadding(dp(26), 0, dp(26), 0);
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(-2, dp(40));
        sendLp.leftMargin = dp(8);
        footer.addView(send, sendLp);
        send.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                submit();
            }
        });
        this.input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submit();
                    return true;
                }
                return false;
            }
        });
        this.input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                ReplyComposerPanel.this.counter.setText(
                    (s == null ? 0 : s.length()) + " / " + ReplyComposerPanel.this.maxLength);
            }
        });
    }

    void bind(String title, String hint, String initialText, int maxLength,
              String originalRaw, Map<String, String> emotes, OnSubmit onSubmit) {
        this.onSubmit = onSubmit;
        this.maxLength = maxLength > 0 ? maxLength : 1000;
        String headingText = title == null ? "" : title;
        SpannableStringBuilder titleSpan = new SpannableStringBuilder(headingText);
        int at = headingText.indexOf('@');
        if (at >= 0) {
            titleSpan.setSpan(new ForegroundColorSpan(NativeTheme.TAB_PINK), at, titleSpan.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        this.heading.setText(titleSpan);

        this.quoteSlot.removeAllViews();
        this.quoteSlot.setVisibility(GONE);
        this.quoteController = null;
        this.copyText = originalRaw == null ? "" : CommentText.plain(originalRaw);
        boolean hasOriginal = !this.copyText.isEmpty();
        this.copyButton.setVisibility(VISIBLE);
        this.copyButton.setEnabled(true);
        this.copyButton.setAlpha(1f);
        if (hasOriginal) {
            LinearLayout quote = new LinearLayout(this.context);
            quote.setOrientation(LinearLayout.VERTICAL);
            boolean dark = NativeTheme.isDark(this.context);
            GradientDrawable line = new GradientDrawable();
            line.setColor(dark ? 0x66FB7299 : 0xFFFFD0DE);
            line.setCornerRadius(dp(1));
            LayerDrawable quoteBg = new LayerDrawable(new Drawable[]{line});
            quoteBg.setLayerGravity(0, Gravity.LEFT | Gravity.FILL_VERTICAL);
            quoteBg.setLayerWidth(0, Math.max(1, dp(2)));
            quote.setBackground(quoteBg);
            quote.setPadding(dp(15), dp(1), 0, dp(1));
            FrameLayout.LayoutParams quoteLp = new FrameLayout.LayoutParams(-1, -2);
            quoteLp.topMargin = dp(12);
            this.quoteSlot.addView(quote, quoteLp);

            TextView originalView = new TextView(this.context);
            originalView.setTextColor(dark ? 0xFFFFFFFF : 0xFF2B2D35);
            originalView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            originalView.setTypeface(NativeTheme.bodyTypeface());
            NativeTheme.applyIosLineHeight(originalView, 23.5f);
            originalView.setLetterSpacing(0.006f);
            originalView.setIncludeFontPadding(false);
            originalView.setHighlightColor(0);
            originalView.setMovementMethod(LinkMovementMethod.getInstance());
            CharSequence built = CommentText.build(this.context, originalRaw, emotes, 15, originalView);
            CharSequence sourceText = FrostedInputDialog.linkify(built, this.context);
            quote.addView(originalView, new LinearLayout.LayoutParams(-1, -2));
            int width = this.context.getResources().getDisplayMetrics().widthPixels
                - this.padH * 2 - dp(15);
            this.quoteController = new FrostedInputDialog.OriginalQuoteController(
                this.context, originalView, sourceText, Math.max(1, width), 3);
            this.quoteController.setOnHeightChanged(new Runnable() {
                @Override
                public void run() {
                    notifyHeightChanged();
                }
            });
            this.quoteController.bind();
            this.quoteSlot.setVisibility(VISIBLE);
        }

        this.input.setHint(hint);
        this.input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(this.maxLength)});
        if (initialText != null && !initialText.isEmpty()) {
            this.input.setText(initialText);
            this.input.setSelection(initialText.length());
        } else {
            this.input.setText("");
        }
        this.counter.setText(this.input.getText().length() + " / " + this.maxLength);
        this.imeInset = 0;
        updateContentPadding();
        scrollTo(0, 0);
        requestLayout();
        notifyHeightChanged();
    }

    void clearInputFocus() {
        this.input.clearFocus();
    }

    void setKeyboardInset(int inset) {
        int next = Math.max(0, inset);
        if (this.imeInset == next) return;
        this.imeInset = next;
        updateContentPadding();
    }

    private void updateContentPadding() {
        int bottom = this.basePadBottom + this.imeInset;
        if (this.content.getPaddingBottom() != bottom) {
            this.content.setPadding(this.padH, this.padTop, this.padH, bottom);
        }
    }

    int naturalHeight() {
        int width = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        this.content.measure(
            View.MeasureSpec.makeMeasureSpec(Math.max(1, width), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return Math.max(0, this.content.getMeasuredHeight() - this.imeInset);
    }

    void scrollInputIntoView() {
        post(new Runnable() {
            @Override
            public void run() {
                if (!input.hasFocus()) return;
                Rect r = new Rect();
                input.getDrawingRect(r);
                content.offsetDescendantRectToMyCoords(input, r);
                int visibleHeight = Math.max(1, getHeight() - imeInset);
                int target = Math.max(0, r.bottom + dp(16) - visibleHeight);
                if (target > getScrollY()) smoothScrollTo(0, target);
            }
        });
    }

    private void copyOriginal() {
        if (this.copyText == null || this.copyText.isEmpty()) {
            Toast.makeText(this.context, "没有可复制的原文", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            ClipboardManager manager = (ClipboardManager) this.context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (manager != null) {
                manager.setPrimaryClip(ClipData.newPlainText("评论内容", this.copyText));
                Toast.makeText(this.context, "已复制原文", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    void unbind() {
        this.onSubmit = null;
        this.quoteController = null;
        this.copyText = "";
        this.quoteSlot.removeAllViews();
        this.quoteSlot.setVisibility(GONE);
        this.input.setText("");
        this.input.clearFocus();
    }

    private void notifyHeightChanged() {
        removeCallbacks(this.heightRunnable);
        post(this.heightRunnable);
    }

    private void submit() {
        String text = this.input.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this.context, "回复内容不能为空", Toast.LENGTH_SHORT).show();
            return;
        }
        OnSubmit callback = this.onSubmit;
        if (callback != null) callback.submit(text);
        if (this.listener != null) this.listener.onCloseRequested();
    }

    private int dp(float value) {
        return NativeTheme.dp(this.context, value);
    }
}
