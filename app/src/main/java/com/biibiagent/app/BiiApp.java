package com.biibiagent.app;

import android.app.Application;
import android.content.ComponentCallbacks2;
import com.bumptech.glide.Glide;

public final class BiiApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Diagnostics.init(this);
        Telemetry.installCrashHandler(this);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            Diagnostics.log("Memory", "onTrimMemory level=" + level);
            clearImageMemory();
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        Diagnostics.log("Memory", "onLowMemory");
        clearImageMemory();
    }

    private void clearImageMemory() {
        try {
            Glide.get(this).clearMemory();
        } catch (Throwable ignored) {
        }
    }
}
