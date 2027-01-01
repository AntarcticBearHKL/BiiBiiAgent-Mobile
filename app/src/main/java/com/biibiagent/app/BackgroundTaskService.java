package com.biibiagent.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

/** Keeps AI chats and video downloads running while the app is in the background. */
public final class BackgroundTaskService extends Service {
    private static final String CHANNEL_ID = "biibiagent_background_tasks";
    private static final int NOTIFICATION_ID = 1001;
    private static volatile boolean aiActive;
    private static volatile boolean downloadsActive;
    private static volatile String aiDetail = "";
    private static volatile String downloadDetail = "";

    static void setAiActive(Context context, boolean active, String detail) {
        String nextDetail = detail == null ? "" : detail.trim();
        if (aiActive == active && aiDetail.equals(nextDetail)) return;
        aiActive = active;
        aiDetail = nextDetail;
        apply(context);
    }

    static void setDownloadActive(Context context, boolean active, String detail) {
        String nextDetail = detail == null ? "" : detail.trim();
        if (downloadsActive == active && downloadDetail.equals(nextDetail)) return;
        downloadsActive = active;
        downloadDetail = nextDetail;
        apply(context);
    }

    private static void apply(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        try {
            Intent intent = new Intent(app, BackgroundTaskService.class);
            if (!aiActive && !downloadsActive) {
                app.stopService(intent);
            } else {
                ContextCompat.startForegroundService(app, intent);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "后台任务",
                NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("AI 对话和视频下载在后台继续运行");
            channel.setShowBadge(false);
            nm.createNotificationChannel(channel);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!aiActive && !downloadsActive) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        Notification notification = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (Throwable ignored) {
        }
        return START_STICKY;
    }

    private Notification buildNotification() {
        String text;
        if (aiActive && downloadsActive) {
            text = aiDetail.isEmpty() ? "AI 正在回复，视频正在后台下载" : "AI 正在回复 · " + downloadDetail;
        } else if (downloadsActive) {
            text = downloadDetail.isEmpty() ? "正在后台下载视频…" : downloadDetail;
        } else {
            text = aiDetail.isEmpty() ? "AI 正在后台回复…" : aiDetail;
        }
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open, piFlags);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("BiiBiiAgent")
            .setContentText(text)
            .setContentIntent(pending)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
