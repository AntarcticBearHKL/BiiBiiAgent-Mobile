package com.biibiagent.app;

import android.app.Application;

public final class BiiApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Diagnostics.init(this);
    }
}
