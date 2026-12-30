package com.biibiagent.app;

import android.os.Build;
import android.webkit.WebSettings;
import android.webkit.WebView;

/** Keeps the embedded Bilibili passport login page permanently light. */
final class LoginWebTheme {
    private static final String CSS_TEXT =
            ":root,html,body{color-scheme:light!important}" +
            "html,body{background:#ffffff!important}" +
            "html.bili_dark{color-scheme:light!important;" +
            "--bg1:#ffffff;--bg2:#f6f7f8;--bg3:#f1f2f3;" +
            "--bg1_float:#ffffff;--bg2_float:#f1f2f3;--bg3_float:#f1f2f3;" +
            "--text1:#18191c;--text2:#61666d;--text3:#9499a0;--text4:#c9ccd0;" +
            "--line_light:#f1f2f3;--line_regular:#e3e5e7;--line_bold:#c9ccd0;" +
            "--Ga0:#f6f7f8;--Ga1:#f1f2f3;--Ga2:#e3e5e7;--Ga3:#c9ccd0;" +
            "--Ga4:#aeb3b9;--Ga5:#9499a0;--Ga6:#797f87;--Ga7:#61666d;" +
            "--Ga8:#484c53;--Ga9:#2f3238;--Ga10:#18191c;--Ga11:#ffffff;" +
            "--Ga12:#f1f2f3;--Ga13:#f1f2f3;--Wh0:#ffffff;--Wh0_s:#ffffff;--Wh0_t:#ffffff;" +
            "--Ba0:#000000;--Ba0_s:#000000;--Ba0_t:#000000;" +
            "--Pi1:#ffecf1;--Pi5:#ff6699}" +
            "#passport-app,#app{background-color:#ffffff!important}";

    private static final String JS =
            "(function(){var root=document.documentElement;if(!root)return;" +
            "function strip(){if(root.classList&&root.classList.contains('bili_dark'))root.classList.remove('bili_dark');}" +
            "strip();try{if(window.__biibiagentLightObserver)window.__biibiagentLightObserver.disconnect();" +
            "var o=new MutationObserver(strip);o.observe(root,{attributes:true,attributeFilter:['class']});" +
            "window.__biibiagentLightObserver=o;}catch(e){}" +
            "var id='biibiagent-light-theme';var s=document.getElementById(id);" +
            "if(!s){s=document.createElement('style');s.id=id;s.textContent='" + CSS_TEXT + "';" +
            "(document.head||root).appendChild(s);}})();";

    private LoginWebTheme() {
    }

    static void configure(WebSettings settings) {
        if (settings == null) return;
        if (Build.VERSION.SDK_INT >= 33) {
            settings.setAlgorithmicDarkeningAllowed(false);
        } else if (Build.VERSION.SDK_INT >= 29) {
            forceDarkOff(settings);
        }
    }

    @SuppressWarnings("deprecation")
    private static void forceDarkOff(WebSettings settings) {
        settings.setForceDark(WebSettings.FORCE_DARK_OFF);
    }

    static void apply(WebView view) {
        if (view == null) return;
        try {
            view.evaluateJavascript(JS, null);
        } catch (Throwable ignored) {
        }
    }
}
