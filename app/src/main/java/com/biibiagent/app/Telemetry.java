package com.biibiagent.app;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.DisplayMetrics;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Independent device/crash telemetry for the Bilibili-移动端测试 group.
 * Never touches login, model or network gateways; all reporting runs on
 * detached background threads with strict try/catch and bounded payloads.
 */
final class Telemetry {
    private static final String TAG = "Telemetry";
    private static final String BASE = "https://midtran.antarcticbearhkl.workers.dev";
    private static final String GROUP_CODE = "TG-LPYN-GJ49";
    private static final String PREFS = "biibiagent_telemetry";
    private static final String KEY_DEVICE_ID = "device_id";
    private static final String KEY_LAST_USER = "last_user";
    private static final int MAX_BODY_BYTES = 512 * 1024;
    private static final int MAX_STACK_BYTES = 64 * 1024;
    private static final int MAX_EXTRA_BYTES = 128 * 1024;
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 5000;
    private static final long HEARTBEAT_INTERVAL_MS = 60000L;
    private static final Object HEARTBEAT_LOCK = new Object();
    private static HandlerThread heartbeatThread;
    private static Handler heartbeatHandler;
    private static boolean heartbeatRunning;
    private static String heartbeatUser = "";
    private static Runnable heartbeatTask;

    private Telemetry() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static synchronized String deviceId(Context context) {
        try {
            SharedPreferences p = prefs(context);
            String id = p.getString(KEY_DEVICE_ID, "");
            if (id != null && id.length() >= 8 && id.length() <= 128) return id;
            id = UUID.randomUUID().toString();
            p.edit().putString(KEY_DEVICE_ID, id).commit();
            return id;
        } catch (Throwable ignored) {
            return UUID.randomUUID().toString();
        }
    }

    static void installCrashHandler(Context context) {
        final Context app = context.getApplicationContext();
        try {
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            final AtomicBoolean handling = new AtomicBoolean(false);
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(final Thread thread, final Throwable error) {
                    if (handling.compareAndSet(false, true)) {
                        final JSONObject payload;
                        try {
                            payload = buildCrashPayload(app, error, thread);
                        } catch (Throwable ignored) {
                            if (previous != null) previous.uncaughtException(thread, error);
                            return;
                        }
                        try {
                            Thread sender = new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        boolean ok = postJson("/telemetry/v1/crash", payload);
                                        if (!ok) {
                                            try {
                                                Thread.sleep(700L);
                                            } catch (InterruptedException ignored) {
                                            }
                                            ok = postJson("/telemetry/v1/crash", payload);
                                        }
                                        if (!ok) logLocal("crash report failed");
                                    } catch (Throwable failure) {
                                        logLocal("crash report error: " + failure.getClass().getSimpleName());
                                    }
                                }
                            }, "biibiagent-telemetry-crash");
                            sender.setDaemon(true);
                            sender.start();
                            try {
                                sender.join(6500L);
                            } catch (InterruptedException ignored) {
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    if (previous != null) {
                        previous.uncaughtException(thread, error);
                    } else {
                        try {
                            android.os.Process.killProcess(android.os.Process.myPid());
                        } catch (Throwable ignored) {
                        }
                        System.exit(10);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Fire-and-forget device report after login/restored session. */
    static void reportDeviceAsync(final Context context, final String user) {
        try {
            final Context app = context.getApplicationContext();
            final JSONObject payload = buildDevicePayload(app, user);
            if (user != null && !user.trim().isEmpty()) {
                try {
                    prefs(app).edit().putString(KEY_LAST_USER, clip(user, 200)).apply();
                } catch (Throwable ignored) {
                }
            }
            Thread worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        boolean ok = postJson("/telemetry/v1/device", payload);
                        if (!ok) {
                            try {
                                Thread.sleep(700L);
                            } catch (InterruptedException ignored) {
                            }
                            ok = postJson("/telemetry/v1/device", payload);
                        }
                        if (!ok) logLocal("device report failed");
                    } catch (Throwable failure) {
                        logLocal("device report error: " + failure.getClass().getSimpleName());
                    }
                }
            }, "biibiagent-telemetry-device");
            worker.setDaemon(true);
            worker.start();
        } catch (Throwable ignored) {
        }
    }

    /** Start (or keep) the 60s heartbeat loop for the signed-in user. Idempotent. */
    static void startHeartbeat(final Context context, String user) {
        try {
            if (context == null) return;
            final String raw = user == null ? "" : user;
            if (raw.trim().isEmpty()) return;
            final Context app = context.getApplicationContext();
            synchronized (HEARTBEAT_LOCK) {
                if (heartbeatRunning && raw.equals(heartbeatUser)) return;
                stopHeartbeatLocked();
                Handler handler = ensureHeartbeatHandler();
                if (handler == null) return;
                heartbeatRunning = true;
                heartbeatUser = raw;
                heartbeatTask = new Runnable() {
                    @Override
                    public void run() {
                        final String current;
                        synchronized (HEARTBEAT_LOCK) {
                            if (!heartbeatRunning || this != heartbeatTask) return;
                            current = heartbeatUser;
                        }
                        sendHeartbeatAsync(app, current);
                        synchronized (HEARTBEAT_LOCK) {
                            if (heartbeatRunning && this == heartbeatTask && heartbeatHandler != null) {
                                heartbeatHandler.postDelayed(this, HEARTBEAT_INTERVAL_MS);
                            }
                        }
                    }
                };
                handler.post(heartbeatTask);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Stop the heartbeat loop when the app goes to background, logs out, or exits. */
    static void stopHeartbeat() {
        try {
            synchronized (HEARTBEAT_LOCK) {
                stopHeartbeatLocked();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void stopHeartbeatLocked() {
        heartbeatRunning = false;
        heartbeatUser = "";
        if (heartbeatHandler != null && heartbeatTask != null) {
            try {
                heartbeatHandler.removeCallbacks(heartbeatTask);
            } catch (Throwable ignored) {
            }
        }
        heartbeatTask = null;
    }

    private static Handler ensureHeartbeatHandler() {
        try {
            if (heartbeatThread == null || !heartbeatThread.isAlive()) {
                heartbeatThread = new HandlerThread("biibiagent-telemetry-heartbeat");
                heartbeatThread.start();
                heartbeatHandler = new Handler(heartbeatThread.getLooper());
            } else if (heartbeatHandler == null) {
                Looper looper = heartbeatThread.getLooper();
                if (looper != null) heartbeatHandler = new Handler(looper);
            }
            return heartbeatHandler;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void sendHeartbeatAsync(final Context app, final String user) {
        try {
            if (app == null || user == null || user.trim().isEmpty()) return;
            final JSONObject payload = buildDevicePayload(app, user);
            Thread worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        boolean ok = postJson("/telemetry/v1/heartbeat", payload);
                        if (!ok) {
                            try {
                                Thread.sleep(700L);
                            } catch (InterruptedException ignored) {
                            }
                            ok = postJson("/telemetry/v1/heartbeat", payload);
                        }
                        if (!ok) logLocal("heartbeat report failed");
                    } catch (Throwable failure) {
                        logLocal("heartbeat report error: " + failure.getClass().getSimpleName());
                    }
                }
            }, "biibiagent-telemetry-heartbeat-net");
            worker.setDaemon(true);
            worker.start();
        } catch (Throwable failure) {
            logLocal("heartbeat payload error: " + failure.getClass().getSimpleName());
        }
    }

    private static JSONObject buildDevicePayload(Context context, String user) throws Exception {
        JSONObject out = new JSONObject();
        out.put("group_code", GROUP_CODE);
        out.put("device_id", deviceId(context));
        if (user != null && !user.trim().isEmpty()) out.put("user", clip(user.trim(), 200));
        fillDeviceFields(context, out);
        out.put("extra", buildExtra(context));
        return out;
    }

    private static JSONObject buildCrashPayload(Context context, Throwable error, Thread thread) throws Exception {
        JSONObject out = new JSONObject();
        out.put("group_code", GROUP_CODE);
        out.put("device_id", deviceId(context));
        try {
            String lastUser = prefs(context).getString(KEY_LAST_USER, "");
            if (lastUser != null && !lastUser.trim().isEmpty()) out.put("user", clip(lastUser.trim(), 200));
        } catch (Throwable ignored) {
        }
        fillDeviceFields(context, out);
        out.put("occurred_at", isoUtcNow());
        String message = error == null ? "Unknown error" : error.getClass().getName();
        if (error != null && error.getMessage() != null && !error.getMessage().isEmpty()) {
            message += ": " + error.getMessage();
        }
        out.put("message", clip(message, 1000));
        String stack = "";
        try {
            stack = android.util.Log.getStackTraceString(error);
        } catch (Throwable ignored) {
        }
        if (stack == null || stack.trim().isEmpty()) stack = message;
        out.put("stack", clipUtf8(stack, MAX_STACK_BYTES));
        JSONObject extra = buildExtra(context);
        extra.put("process", context.getPackageName());
        extra.put("thread", thread == null ? "" : thread.getName());
        extra.put("source", "uncaught_exception");
        ensureExtraLimit(extra);
        out.put("extra", extra);
        return out;
    }

    private static void fillDeviceFields(Context context, JSONObject out) {
        try {
            out.put("app_version", appVersion(context));
        } catch (Throwable ignored) {
        }
        try {
            out.put("platform", "android");
        } catch (Throwable ignored) {
        }
        try {
            out.put("os_version", "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        } catch (Throwable ignored) {
        }
        try {
            out.put("arch", arch());
        } catch (Throwable ignored) {
        }
        try {
            String maker = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
            String model = Build.MODEL == null ? "" : Build.MODEL.trim();
            String name = model.toLowerCase(Locale.ROOT).startsWith(maker.toLowerCase(Locale.ROOT))
                ? model : (maker + " " + model).trim();
            out.put("device_name", clip(name.isEmpty() ? "Android device" : name, 120));
        } catch (Throwable ignored) {
        }
        try {
            out.put("locale", Locale.getDefault().toLanguageTag());
        } catch (Throwable ignored) {
        }
        try {
            out.put("timezone", TimeZone.getDefault().getID());
        } catch (Throwable ignored) {
        }
    }

    private static JSONObject buildExtra(Context context) {
        JSONObject extra = new JSONObject();
        try {
            extra.put("app_package", context.getPackageName());
            extra.put("sdk_int", Build.VERSION.SDK_INT);
            extra.put("manufacturer", clip(Build.MANUFACTURER == null ? "" : Build.MANUFACTURER, 60));
            extra.put("model", clip(Build.MODEL == null ? "" : Build.MODEL, 80));
            extra.put("cpu_cores", Runtime.getRuntime().availableProcessors());
            try {
                ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    double gb = Math.round((mi.totalMem / 1073741824.0) * 10.0) / 10.0;
                    extra.put("memory_gb", gb);
                }
            } catch (Throwable ignored) {
            }
            try {
                DisplayMetrics dm = context.getResources().getDisplayMetrics();
                extra.put("screen", dm.widthPixels + "x" + dm.heightPixels);
                extra.put("density_dpi", dm.densityDpi);
            } catch (Throwable ignored) {
            }
            try {
                extra.put("network", networkType(context));
            } catch (Throwable ignored) {
            }
            if (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0) {
                extra.put("abis", clip(android.text.TextUtils.join(",", Build.SUPPORTED_ABIS), 120));
            }
        } catch (Throwable ignored) {
        }
        ensureExtraLimit(extra);
        return extra;
    }

    private static void ensureExtraLimit(JSONObject extra) {
        try {
            byte[] bytes = extra.toString().getBytes(StandardCharsets.UTF_8);
            if (bytes.length <= MAX_EXTRA_BYTES) return;
        } catch (Throwable ignored) {
            return;
        }
        try {
            extra.remove("abis");
            extra.remove("manufacturer");
            extra.remove("model");
        } catch (Throwable ignored) {
        }
    }

    private static String appVersion(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            String name = info == null ? null : info.versionName;
            return name == null || name.isEmpty() ? "0.0.0" : name;
        } catch (Throwable ignored) {
            return "0.0.0";
        }
    }

    private static String arch() {
        try {
            String abi = Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0
                ? Build.SUPPORTED_ABIS[0] : "";
            if (abi.startsWith("arm64")) return "arm64";
            if (abi.startsWith("armeabi")) return "arm";
            if (abi.startsWith("x86_64")) return "x64";
            if (abi.startsWith("x86")) return "x86";
            return abi;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String networkType(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return "";
            Network network = cm.getActiveNetwork();
            if (network == null) return "offline";
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps == null) return "";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "wifi";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "cellular";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "ethernet";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "vpn";
            return "other";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean postJson(String path, JSONObject payload) {
        HttpURLConnection connection = null;
        try {
            if (payload == null) return false;
            byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
            if (body.length > MAX_BODY_BYTES) return false;
            URL url = new URL(BASE + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setFixedLengthStreamingMode(body.length);
            OutputStream os = connection.getOutputStream();
            try {
                os.write(body);
                os.flush();
            } finally {
                os.close();
            }
            int code = connection.getResponseCode();
            try {
                InputStream is = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
                if (is != null) {
                    ByteArrayOutputStream sink = new ByteArrayOutputStream();
                    byte[] buffer = new byte[1024];
                    int n;
                    while ((n = is.read(buffer)) > 0 && sink.size() < 8192) sink.write(buffer, 0, n);
                    is.close();
                }
            } catch (Throwable ignored) {
            }
            return code >= 200 && code < 300;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (connection != null) {
                try {
                    connection.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void logLocal(String message) {
        try {
            Diagnostics.log(TAG, message);
        } catch (Throwable ignored) {
        }
    }

    private static String isoUtcNow() {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            return format.format(new Date());
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String clip(String value, int maxChars) {
        if (value == null) return "";
        return value.length() <= maxChars ? value : value.substring(0, maxChars);
    }

    private static String clipUtf8(String value, int maxBytes) {
        if (value == null) return "";
        try {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            if (bytes.length <= maxBytes) return value;
            int end = maxBytes;
            while (end > 0 && (bytes[end] & 0xC0) == 0x80) end -= 1;
            return new String(bytes, 0, end, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return clip(value, maxBytes / 3);
        }
    }
}
