package com.biibiagent.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import java.util.Collections;
import java.util.Map;

/**
 * Seeds buvid3/buvid4 into the WebView cookie jar before the embedded passport
 * page loads. Without them the page's captcha preflight mints a token without
 * a buvid, so the first SMS "获取验证码" attempt is rejected until Geetest is
 * solved a second time.
 */
final class LoginWebBootstrap {
    private LoginWebBootstrap() {
    }

    static void prepare(final Context context, final BiliApi api, final Runnable onReady) {
        final Context appContext = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                Map<String, String> buvid = Collections.emptyMap();
                try {
                    buvid = api.loginWebBuvid();
                } catch (Throwable ignored) {
                }
                final Map<String, String> seed = buvid;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        seedWebViewCookies(appContext, seed);
                        if (onReady != null) {
                            onReady.run();
                        }
                    }
                });
            }
        }, "biibiagent-login-web-prepare").start();
    }

    static void seedWebViewCookies(Context context, Map<String, String> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        try {
            CookieManager manager = CookieManager.getInstance();
            manager.setAcceptCookie(true);
            for (Map.Entry<String, String> entry : values.entrySet()) {
                String name = entry.getKey();
                String value = entry.getValue();
                if (name == null || name.isEmpty() || value == null || value.isEmpty()) {
                    continue;
                }
                String cookie = name + "=" + value
                    + "; Domain=.bilibili.com; Path=/; Max-Age=31536000; Secure";
                manager.setCookie("https://www.bilibili.com/", cookie);
                manager.setCookie("https://passport.bilibili.com/", cookie);
            }
            manager.flush();
        } catch (Throwable ignored) {
        }
    }
}
