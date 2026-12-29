package com.biibiagent.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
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

/**
 * App-styled frosted-glass input dialog shared by the send-comment, send-danmaku
 * and reply flows. The screen behind is live-blurred through FrostedBackdropView
 * and the card itself is a rounded glass surface matching the bottom drawers.
 */
final class FrostedInputDialog {
    interface OnSubmit {
        void submit(String text);
    }

    private FrostedInputDialog() {
    }

    static void show(Context context, String title, String hint, String initialText,
                     String positiveLabel, boolean multiLine, int maxLength, final OnSubmit onSubmit) {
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

    private static Activity findActivity(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof Activity) return (Activity) current;
            current = ((ContextWrapper) current).getBaseContext();
        }
        return null;
    }
}
