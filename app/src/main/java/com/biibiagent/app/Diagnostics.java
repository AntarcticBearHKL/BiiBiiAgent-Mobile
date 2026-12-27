package com.biibiagent.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Local diagnostics: uncaught exception reports, main-thread jank/ANR watchdog
 * snapshots, lightweight breadcrumbs, and a shareable export for support.
 * Nothing leaves the device unless the user explicitly exports it.
 */
final class Diagnostics {
    private static final String TAG = "BiiBiiAgentDiag";
    private static final int MAX_BREADCRUMBS = 180;
    private static final int MAX_LOG_FILES = 40;
    private static final long JANK_THRESHOLD_MS = 2000L;
    private static final long JANK_REPORT_COOLDOWN_MS = 6000L;

    private static final ArrayDeque<String> BREADCRUMBS = new ArrayDeque<>();
    private static final Object BREADCRUMB_LOCK = new Object();
    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static final AtomicBoolean CRASH_WRITING = new AtomicBoolean(false);

    private static volatile Context appContext;
    private static volatile String currentActivity = "";
    private static volatile long lastMainTick = 0L;
    private static volatile long lastJankReportAt = 0L;
    private static volatile boolean watchdogRunning = false;

    private Diagnostics() {
    }

    static void init(Application app) {
        if (app == null) return;
        appContext = app.getApplicationContext() != null ? app.getApplicationContext() : app;
        if (!INSTALLED.compareAndSet(false, true)) return;
        try {
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread thread, Throwable error) {
                    handleUncaught(thread, error, previous);
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "install crash handler failed", t);
        }
        try {
            Application application = appContext instanceof Application ? (Application) appContext : app;
            application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                    log("Lifecycle", "created " + activity.getClass().getSimpleName());
                }

                @Override
                public void onActivityStarted(Activity activity) {
                }

                @Override
                public void onActivityResumed(Activity activity) {
                    currentActivity = activity.getClass().getSimpleName();
                    log("Lifecycle", "resumed " + currentActivity);
                }

                @Override
                public void onActivityPaused(Activity activity) {
                    log("Lifecycle", "paused " + activity.getClass().getSimpleName());
                }

                @Override
                public void onActivityStopped(Activity activity) {
                }

                @Override
                public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
                }

                @Override
                public void onActivityDestroyed(Activity activity) {
                    String name = activity.getClass().getSimpleName();
                    log("Lifecycle", "destroyed " + name);
                    if (name.equals(currentActivity)) currentActivity = "";
                }
            });
        } catch (Throwable ignored) {
        }
        cleanupOldLogs();
        startWatchdog();
        log("App", "process started version=" + versionName(appContext) + " sdk=" + Build.VERSION.SDK_INT);
    }

    /** Add a line to the in-memory breadcrumb ring (included in crash/jank/export reports). */
    static void log(String tag, String message) {
        try {
            String line = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date())
                + " [" + tag + "] " + message;
            synchronized (BREADCRUMB_LOCK) {
                while (BREADCRUMBS.size() >= MAX_BREADCRUMBS) BREADCRUMBS.removeFirst();
                BREADCRUMBS.addLast(line);
            }
        } catch (Throwable ignored) {
        }
    }

    static int logCount(Context context) {
        File dir = logDir(context);
        if (dir == null || !dir.exists()) return 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;
        int count = 0;
        for (File file : files) {
            if (file != null && file.isFile() && isReportName(file.getName())) count += 1;
        }
        return count;
    }

    static String summary(Context context) {
        int count = logCount(context);
        return count == 0 ? "0 条" : count + " 条";
    }

    static void exportAndShare(Activity activity) {
        if (activity == null) return;
        try {
            File out = buildExportFile(activity);
            Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", out);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.putExtra(Intent.EXTRA_SUBJECT, "BiiBiiAgent 诊断日志");
            intent.setClipData(ClipData.newRawUri("diagnostics", uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            log("Diagnostics", "export " + out.getName());
            activity.startActivity(Intent.createChooser(intent, "导出诊断日志"));
        } catch (Throwable error) {
            try {
                Toast.makeText(activity, "导出失败：" + error, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void handleUncaught(Thread thread, Throwable error, Thread.UncaughtExceptionHandler previous) {
        if (CRASH_WRITING.compareAndSet(false, true)) {
            try {
                StringBuilder sb = new StringBuilder(16384);
                sb.append("==== BiiBiiAgent CRASH ====\n");
                appendHeader(sb, "crash");
                sb.append("---- Exception on thread '").append(thread == null ? "?" : thread.getName()).append("' ----\n");
                StringWriter sw = new StringWriter();
                if (error != null) {
                    error.printStackTrace(new PrintWriter(sw));
                    Throwable cause = error.getCause();
                    int depth = 0;
                    while (cause != null && depth < 8) {
                        sb.append("---- Caused by ----\n");
                        cause.printStackTrace(new PrintWriter(sw));
                        cause = cause.getCause();
                        depth += 1;
                    }
                } else {
                    sw.write("(null throwable)");
                }
                sb.append(sw);
                appendBreadcrumbs(sb);
                writeLogFile("crash", sb.toString());
            } catch (Throwable ignored) {
            }
        }
        if (previous != null) {
            previous.uncaughtException(thread, error);
        } else {
            Process.killProcess(Process.myPid());
            System.exit(10);
        }
    }

    private static void startWatchdog() {
        if (watchdogRunning) return;
        watchdogRunning = true;
        final Handler main = new Handler(Looper.getMainLooper());
        lastMainTick = SystemClock.uptimeMillis();
        main.post(new Runnable() {
            @Override
            public void run() {
                lastMainTick = SystemClock.uptimeMillis();
                main.postDelayed(this, 400L);
            }
        });
        Thread watchdog = new Thread(new Runnable() {
            @Override
            public void run() {
                while (true) {
                    try {
                        Thread.sleep(400L);
                    } catch (InterruptedException ignored) {
                        return;
                    }
                    long last = lastMainTick;
                    if (last <= 0L) continue;
                    long stalled = SystemClock.uptimeMillis() - last;
                    if (stalled < JANK_THRESHOLD_MS) continue;
                    long now = SystemClock.uptimeMillis();
                    if (now - lastJankReportAt < JANK_REPORT_COOLDOWN_MS) continue;
                    lastJankReportAt = now;
                    writeJankReport(stalled);
                }
            }
        }, "biibiagent-jank-watchdog");
        watchdog.setDaemon(true);
        watchdog.setPriority(Thread.MIN_PRIORITY);
        watchdog.start();
    }

    private static void writeJankReport(long stalledMs) {
        try {
            StringBuilder sb = new StringBuilder(16384);
            sb.append("==== BiiBiiAgent JANK / ANR WATCHDOG ====\n");
            appendHeader(sb, "jank");
            sb.append("main thread stalled for >= ").append(stalledMs).append(" ms\n\n");
            sb.append("---- Main thread stack ----\n");
            Thread mainThread = Looper.getMainLooper().getThread();
            for (StackTraceElement element : mainThread.getStackTrace()) {
                sb.append("\tat ").append(element).append('\n');
            }
            appendBreadcrumbs(sb);
            writeLogFile("jank", sb.toString());
        } catch (Throwable ignored) {
        }
    }

    private static void appendHeader(StringBuilder sb, String kind) {
        Context ctx = appContext;
        sb.append("time: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())).append('\n');
        sb.append("kind: ").append(kind).append('\n');
        sb.append("app: ").append(ctx == null ? "?" : ctx.getPackageName())
            .append(" version=").append(versionName(ctx)).append('\n');
        sb.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            .append(" (").append(Build.DEVICE).append(") android=").append(Build.VERSION.RELEASE)
            .append(" sdk=").append(Build.VERSION.SDK_INT).append(" abi=").append(Build.SUPPORTED_ABIS)
            .append('\n');
        sb.append("activity: ").append(currentActivity.isEmpty() ? "?" : currentActivity).append('\n');
        sb.append("uptime: ").append(SystemClock.elapsedRealtime() / 1000L).append("s\n");
        sb.append("memory:\n").append(memoryInfo());
    }

    private static String memoryInfo() {
        StringBuilder sb = new StringBuilder();
        try {
            Runtime rt = Runtime.getRuntime();
            sb.append("  heap used=").append((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L))
                .append("MB total=").append(rt.totalMemory() / (1024L * 1024L))
                .append("MB max=").append(rt.maxMemory() / (1024L * 1024L)).append("MB\n");
        } catch (Throwable ignored) {
        }
        try {
            Context ctx = appContext;
            ActivityManager am = ctx == null ? null
                : (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                sb.append("  system avail=").append(mi.availMem / (1024L * 1024L))
                    .append("MB total=").append(mi.totalMem / (1024L * 1024L))
                    .append("MB threshold=").append(mi.threshold / (1024L * 1024L))
                    .append("MB lowMemory=").append(mi.lowMemory).append('\n');
            }
            Debug.MemoryInfo dmi = new Debug.MemoryInfo();
            Debug.getMemoryInfo(dmi);
            sb.append("  pss total=").append(dmi.getTotalPss() / 1024)
                .append("MB nativeAllocated=").append(Debug.getNativeHeapAllocatedSize() / (1024L * 1024L))
                .append("MB\n");
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    private static void appendBreadcrumbs(StringBuilder sb) {
        sb.append("\n---- Recent app events ----\n");
        synchronized (BREADCRUMB_LOCK) {
            if (BREADCRUMBS.isEmpty()) {
                sb.append("(none)\n");
            } else {
                for (String line : BREADCRUMBS) sb.append(line).append('\n');
            }
        }
    }

    private static File appFilesDir() {
        Context ctx = appContext;
        return ctx == null ? null : ctx.getFilesDir();
    }

    private static File logDir(Context context) {
        File base = context == null ? appFilesDir() : context.getFilesDir();
        if (base == null) base = appFilesDir();
        if (base == null) return null;
        File dir = new File(base, "logs");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static boolean isReportName(String name) {
        return name != null && (name.startsWith("crash-") || name.startsWith("jank-")) && name.endsWith(".log");
    }

    private static boolean writeLogFile(String prefix, String content) {
        try {
            File dir = logDir(null);
            if (dir == null) return false;
            String name = prefix + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(new Date()) + ".log";
            File file = new File(dir, name);
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(content == null ? new byte[0] : content.getBytes(StandardCharsets.UTF_8));
                out.flush();
            } finally {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
            pruneLogs(dir);
            return true;
        } catch (Throwable error) {
            Log.w(TAG, "write diagnostics log failed", error);
            return false;
        }
    }

    private static void cleanupOldLogs() {
        try {
            File dir = logDir(null);
            if (dir != null) pruneLogs(dir);
        } catch (Throwable ignored) {
        }
    }

    private static void pruneLogs(File dir) {
        File[] files = dir.listFiles();
        if (files == null || files.length <= MAX_LOG_FILES) return;
        List<File> reports = new ArrayList<>();
        for (File file : files) {
            if (file != null && file.isFile() && isReportName(file.getName())) reports.add(file);
        }
        if (reports.size() <= MAX_LOG_FILES) return;
        java.util.Collections.sort(reports, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().compareTo(b.getName());
            }
        });
        int remove = reports.size() - MAX_LOG_FILES;
        for (int i = 0; i < remove; i += 1) {
            try {
                reports.get(i).delete();
            } catch (Throwable ignored) {
            }
        }
    }

    private static File[] listLogFiles() {
        try {
            File dir = logDir(null);
            if (dir == null) return new File[0];
            File[] files = dir.listFiles();
            if (files == null) return new File[0];
            List<File> reports = new ArrayList<>();
            for (File file : files) {
                if (file != null && file.isFile() && isReportName(file.getName())) reports.add(file);
            }
            java.util.Collections.sort(reports, new Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return a.getName().compareTo(b.getName());
                }
            });
            return reports.toArray(new File[0]);
        } catch (Throwable ignored) {
            return new File[0];
        }
    }

    private static File buildExportFile(Context context) {
        Context ctx = context == null ? appContext : context;
        File dir = new File(ctx.getCacheDir(), "diag");
        if (!dir.exists()) dir.mkdirs();
        File[] stale = dir.listFiles();
        if (stale != null) {
            for (File file : stale) {
                try {
                    file.delete();
                } catch (Throwable ignored) {
                }
            }
        }
        File out = new File(dir, "BiiBiiAgent-diagnostics-"
            + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".txt");
        StringBuilder sb = new StringBuilder(24576);
        sb.append("==== BiiBiiAgent Diagnostic Export ====\n");
        appendHeader(sb, "export");
        File[] logs = listLogFiles();
        sb.append("\n---- Log files (").append(logs.length).append(") ----\n");
        if (logs.length == 0) sb.append("(no crash or jank logs yet)\n");
        int budget = 1600 * 1024;
        for (File file : logs) {
            if (budget <= 0) break;
            int cap = Math.min(200 * 1024, budget);
            String text = readTextCapped(file, cap);
            sb.append("\n===== ").append(file.getName()).append(" =====\n").append(text);
            if (!text.endsWith("\n")) sb.append('\n');
            budget -= text.length();
        }
        appendBreadcrumbs(sb);
        try {
            FileOutputStream fos = new FileOutputStream(out);
            try {
                fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                fos.flush();
            } finally {
                try {
                    fos.close();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "build export failed", error);
        }
        return out;
    }

    private static String readTextCapped(File file, int maxBytes) {
        if (file == null || maxBytes <= 0) return "";
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            byte[] buffer = new byte[Math.min(maxBytes, 16 * 1024)];
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            int total = 0;
            while (total < maxBytes) {
                int want = Math.min(buffer.length, maxBytes - total);
                int read = in.read(buffer, 0, want);
                if (read <= 0) break;
                out.write(buffer, 0, read);
                total += read;
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return "";
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String versionName(Context context) {
        if (context == null) return "?";
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName + " (" + info.versionCode + ")";
        } catch (Throwable ignored) {
            return "?";
        }
    }
}
