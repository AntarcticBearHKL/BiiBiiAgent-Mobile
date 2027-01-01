package com.biibiagent.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;

/** Foreground-backed offline video download manager. Stores tasks under filesDir/offline. */
final class VideoDownloadManager {
    interface Listener {
        void onDownloadsChanged();
    }

    static final class Task {
        String id = "";
        String bvid = "";
        long aid;
        long cid;
        String title = "";
        String cover = "";
        String owner = "";
        String duration = "";
        String seriesKey = "";
        String seriesTitle = "";
        int seriesIndex = 0;
        int seriesTotal = 0;
        int qn = 80;
        String qualityLabel = "1080P";
        String dirName = "";
        String status = "downloading"; // downloading / paused / done / failed
        volatile int progress;
        volatile long bytes;
        volatile long totalBytes;
        volatile boolean cancelFlag;
        volatile boolean started;
        volatile boolean workerActive;
        String error = "";

        boolean isActive() { return "downloading".equals(status); }
        boolean isDone() { return "done".equals(status); }
    }

    private static VideoDownloadManager instance;
    private final Context app;
    private final BiliApi api;
    private final BiliExtras extras;
    private final CookieStore cookies;
    private final OkHttpClient http = buildHttpClient();
    private final ExecutorService downloadPool = Executors.newFixedThreadPool(3, new ThreadFactory() {
        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "biibiagent-offline-download");
            thread.setDaemon(true);
            return thread;
        }
    });
    private final Handler main = new Handler(Looper.getMainLooper());

    private static OkHttpClient buildHttpClient() {
        Dispatcher dispatcher = new Dispatcher();
        dispatcher.setMaxRequests(96);
        dispatcher.setMaxRequestsPerHost(24);
        return new OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectionPool(new ConnectionPool(32, 5, TimeUnit.MINUTES))
            .protocols(Collections.singletonList(Protocol.HTTP_1_1))
            .dns(RobustDns.get())
            .build();
    }
    private final Object lock = new Object();
    private final List<Task> tasks = new ArrayList<>();
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    static synchronized void init(Context context, BiliApi api, BiliExtras extras, CookieStore cookies) {
        if (instance == null) {
            instance = new VideoDownloadManager(context.getApplicationContext(), api, extras, cookies);
        }
    }

    static VideoDownloadManager get() {
        return instance;
    }

    private VideoDownloadManager(Context app, BiliApi api, BiliExtras extras, CookieStore cookies) {
        this.app = app;
        this.api = api;
        this.extras = extras;
        this.cookies = cookies;
        loadIndex();
    }

    void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) listeners.add(listener);
    }

    void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    List<Task> tasks() {
        ArrayList<Task> copy;
        synchronized (lock) {
            copy = new ArrayList<>(tasks);
        }
        Collections.sort(copy, new Comparator<Task>() {
            @Override
            public int compare(Task a, Task b) {
                int ra = rank(a), rb = rank(b);
                return ra != rb ? ra - rb : 0;
            }
            private int rank(Task t) {
                return t.isActive() ? 0 : ("paused".equals(t.status) || "failed".equals(t.status) ? 1 : 2);
            }
        });
        return copy;
    }

    Task find(String id) {
        synchronized (lock) {
            for (Task t : tasks) if (t.id.equals(id)) return t;
        }
        return null;
    }

    Task taskFor(String bvid, long cid) {
        if (bvid == null) return null;
        synchronized (lock) {
            for (Task t : tasks) {
                if (bvid.equals(t.bvid) && (cid <= 0 || cid == t.cid)) return t;
            }
        }
        return null;
    }

    Task start(VideoItem item, int qn, String label) {
        if (item == null || item.bvid == null || item.bvid.trim().isEmpty() || item.cid <= 0) return null;
        String id = item.bvid.trim() + "_" + item.cid + "_" + qn;
        synchronized (lock) {
            Task existing = find(id);
            if (existing != null) {
                if ("paused".equals(existing.status) || "failed".equals(existing.status)) {
                    existing.status = "downloading";
                    existing.cancelFlag = false;
                    existing.error = "";
                    saveIndexLocked();
                    notifyChanged();
                    updateService();
                    startWorker(existing);
                }
                return existing;
            }
            Task t = new Task();
            t.id = id;
            t.bvid = item.bvid.trim();
            t.aid = item.aid;
            t.cid = item.cid;
            t.title = item.title == null ? "视频" : item.title;
            t.cover = item.pic == null ? "" : item.pic;
            t.owner = item.owner == null ? "" : item.owner;
            t.duration = item.duration == null ? "" : item.duration;
            t.seriesKey = item.seriesKey == null ? "" : item.seriesKey;
            t.seriesTitle = item.seriesTitle == null ? "" : item.seriesTitle;
            t.seriesIndex = item.seriesIndex;
            t.seriesTotal = item.seriesTotal;
            t.qn = qn;
            t.qualityLabel = label == null || label.isEmpty() ? String.valueOf(qn) : label;
            t.dirName = id;
            t.status = "downloading";
            t.progress = 0;
            tasks.add(t);
            saveIndexLocked();
            notifyChanged();
            updateService();
            startWorker(t);
            return t;
        }
    }

    void togglePause(Task task) {
        if (task == null) return;
        synchronized (lock) {
            if ("downloading".equals(task.status)) {
                task.cancelFlag = true;
                task.status = "paused";
                saveIndexLocked();
            } else if ("paused".equals(task.status) || "failed".equals(task.status)) {
                task.cancelFlag = false;
                task.status = "downloading";
                task.error = "";
                saveIndexLocked();
                startWorker(task);
            } else {
                return;
            }
        }
        notifyChanged();
        updateService();
    }

    void remove(Task task) {
        if (task == null) return;
        task.cancelFlag = true;
        synchronized (lock) {
            tasks.remove(task);
            saveIndexLocked();
        }
        deleteTree(taskDir(task));
        notifyChanged();
        updateService();
    }

    private void startWorker(final Task task) {
        if (task.isDone()) return;
        task.started = false;
        this.downloadPool.execute(new Runnable() {
            @Override
            public void run() {
                runDownload(task);
            }
        });
        notifyChanged();
    }

    private void runDownload(Task task) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        synchronized (task) {
            if (task.workerActive || task.cancelFlag || !"downloading".equals(task.status)) return;
            task.workerActive = true;
        }
        task.started = true;
        notifyChanged();
        File dir = taskDir(task);
        try {
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("无法创建离线目录");
            JSONObject play = null;
            String audioUrl = "";
            File videoFile = new File(dir, "video.m4s");
            File audioFile = new File(dir, "audio.m4s");
            // A cached playurl can be expired (2h deadline) and return 403. Always
            // fetch a fresh playurl, and if the CDN still rejects, refresh once and
            // continue from the existing partial files.
            for (int attempt = 0; attempt < 2; attempt += 1) {
                if (attempt > 0) {
                    try { Thread.sleep(450L); } catch (InterruptedException ignored) {}
                }
                play = api.playQuality(task.bvid, task.cid, task.qn, true);
                if (play == null || !play.optBoolean("ok", false)) {
                    throw new Exception(play == null ? "无法获取播放地址" : play.optString("error", "无法获取播放地址"));
                }
                String videoUrl = play.optString("url", "");
                if (videoUrl.isEmpty()) throw new Exception("视频地址为空");
                audioUrl = play.optString("audio", "");
                String videoBackup = play.optString("backup", "");
                String audioBackup = play.optString("audioBackup", "");
                long videoTotal = probeSize(videoUrl);
                if (videoTotal <= 0L) videoTotal = probeSize(videoBackup);
                long audioTotal = audioUrl.isEmpty() ? 0L : probeSize(audioUrl);
                if (audioTotal <= 0L && !audioBackup.isEmpty()) audioTotal = probeSize(audioBackup);
                if (videoTotal > 0L) task.totalBytes = videoTotal + Math.max(0L, audioTotal);
                downloadAsset(task, task.cover, new File(dir, "cover.jpg"));
                try {
                    long videoBytes = downloadPart(task, videoFile, videoUrl, videoBackup,
                        0, audioUrl.isEmpty() ? 100 : 85, 0L, videoTotal);
                    if (!audioUrl.isEmpty() && !task.cancelFlag) {
                        downloadPart(task, audioFile, audioUrl, audioBackup, 85, 100, videoBytes, audioTotal);
                    }
                    break;
                } catch (Throwable mediaError) {
                    if (task.cancelFlag || attempt == 1) throw mediaError;
                    android.util.Log.w("BiiBiiAgentDownload",
                        "media attempt failed, refreshing playurl: " + mediaError.getMessage());
                }
            }
            if (!task.cancelFlag) {
                task.progress = Math.max(task.progress, 94);
                notifyChanged();
                try {
                    downloadSnapshot(task, dir, play);
                } catch (Throwable ignored) {
                }
            }
            if (task.cancelFlag) {
                task.status = "paused";
            } else {
                long actual = dirSize(dir);
                task.bytes = actual;
                task.totalBytes = actual;
                task.progress = 100;
                task.status = "done";
                task.error = "";
                JSONObject manifest = new JSONObject();
                manifest.put("id", task.id);
                manifest.put("bvid", task.bvid);
                manifest.put("aid", task.aid);
                manifest.put("cid", task.cid);
                manifest.put("title", task.title);
                manifest.put("cover", task.cover);
                manifest.put("coverFile", "cover.jpg");
                manifest.put("owner", task.owner);
                manifest.put("duration", task.duration);
                manifest.put("seriesKey", task.seriesKey);
                manifest.put("seriesTitle", task.seriesTitle);
                manifest.put("seriesIndex", task.seriesIndex);
                manifest.put("qn", task.qn);
                manifest.put("qualityLabel", task.qualityLabel);
                manifest.put("bytes", task.bytes);
                manifest.put("video", "video.m4s");
                manifest.put("audio", audioUrl.isEmpty() ? "" : "audio.m4s");
                manifest.put("snapshotAt", System.currentTimeMillis());
                manifest.put("snapshots", "detail.json, detail_raw.json, pages.json, tags.json, player.json, danmaku.json, comments.json, related.json, play.json");
                writeText(new File(dir, "manifest.json"), manifest.toString());
            }
        } catch (Throwable error) {
            if (task.cancelFlag || "paused".equals(task.status)) {
                task.status = "paused";
            } else {
                task.status = "failed";
                task.error = error.getMessage() == null ? "下载失败" : error.getMessage();
            }
        } finally {
            task.workerActive = false;
        }
        synchronized (lock) {
            saveIndexLocked();
        }
        notifyChanged();
        updateService();
    }

    private long downloadPart(Task task, File target, String url, String backupUrl,
                              int weightStart, int weightEnd, long baseBytes, long knownTotal) throws Exception {
        try {
            return downloadStream(task, target, url, weightStart, weightEnd, baseBytes, knownTotal);
        } catch (Throwable first) {
            if (task.cancelFlag || backupUrl == null || backupUrl.isEmpty()) throw first;
            return downloadStream(task, target, backupUrl, weightStart, weightEnd, baseBytes, knownTotal);
        }
    }

    /** Exactly the same request shape MediaProxy uses for streaming tracks. */
    private Request.Builder mediaRequest(String urlString) {
        Request.Builder builder = new Request.Builder().url(urlString).get()
            .header("User-Agent", MediaProxy.MEDIA_UA)
            .header("Referer", "https://www.bilibili.com/")
            .header("Origin", "https://www.bilibili.com")
            .header("Accept-Encoding", "identity");
        try {
            if (cookies != null) {
                String cookie = cookies.header();
                if (cookie != null && !cookie.isEmpty()) builder.header("Cookie", cookie);
            }
        } catch (Throwable ignored) {
        }
        return builder;
    }

    private long probeSize(String urlString) {
        if (urlString == null || urlString.isEmpty()) return 0L;
        Response response = null;
        try {
            Request request = mediaRequest(urlString).header("Range", "bytes=0-0").build();
            response = http.newCall(request).execute();
            int code = response.code();
            if (code != 200 && code != 206) return 0L;
            String range = response.header("Content-Range");
            if (range != null) {
                int slash = range.lastIndexOf('/');
                if (slash >= 0) {
                    try {
                        long total = Long.parseLong(range.substring(slash + 1).trim());
                        if (total > 0L) return total;
                    } catch (Throwable ignored) {
                    }
                }
            }
            ResponseBody body = response.body();
            return body == null ? 0L : Math.max(0L, body.contentLength());
        } catch (Throwable ignored) {
            return 0L;
        } finally {
            if (response != null) response.close();
        }
    }

    private void downloadAsset(Task task, String urlString, File target) {
        if (urlString == null || urlString.isEmpty()) return;
        Response response = null;
        InputStream input = null;
        OutputStream output = null;
        try {
            if (target.exists() && target.length() > 0L) return;
            Request request = mediaRequest(urlString).build();
            response = http.newCall(request).execute();
            if (response.code() != 200) return;
            ResponseBody body = response.body();
            if (body == null) return;
            input = body.byteStream();
            output = new FileOutputStream(target);
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            output.flush();
        } catch (Throwable ignored) {
        } finally {
            try { if (output != null) output.close(); } catch (Throwable ignored) {}
            try { if (input != null) input.close(); } catch (Throwable ignored) {}
            if (response != null) response.close();
        }
    }

    private long downloadStream(Task task, File target, String urlString, int weightStart, int weightEnd,
                                long baseBytes, long knownTotal) throws Exception {
        final long chunkSize = 4L * 1024L * 1024L;
        long existing = target.exists() ? target.length() : 0L;
        long total = knownTotal;
        if (total > 0L && existing >= total) return existing;
        java.io.RandomAccessFile raf = null;
        Response response = null;
        try {
            raf = new java.io.RandomAccessFile(target, "rw");
            byte[] buffer = new byte[65536];
            long lastNotify = 0L;
            while (true) {
                if (task.cancelFlag) throw new Exception("cancelled");
                if (total > 0L && existing >= total) break;
                long end = existing + chunkSize - 1L;
                if (total > 0L) end = Math.min(end, total - 1L);
                Request request = mediaRequest(urlString)
                    .header("Range", "bytes=" + existing + "-" + end).build();
                response = http.newCall(request).execute();
                int code = response.code();
                if (code == 416 && existing > 0L) break;
                if (code == 200 && existing > 0L) {
                    // Server ignored Range: restart from zero.
                    existing = 0L;
                    raf.setLength(0);
                }
                if (code != 200 && code != 206) {
                    android.util.Log.w("BiiBiiAgentDownload",
                        "download failed code=" + code + " host=" + hostOf(urlString));
                    throw new Exception("HTTP " + code);
                }
                String contentRange = response.header("Content-Range");
                if (total <= 0L && contentRange != null) {
                    int slash = contentRange.lastIndexOf('/');
                    if (slash >= 0) {
                        try {
                            long parsed = Long.parseLong(contentRange.substring(slash + 1).trim());
                            if (parsed > 0L) total = parsed;
                        } catch (Throwable ignored) {
                        }
                    }
                }
                ResponseBody body = response.body();
                if (body == null) throw new Exception("empty body");
                InputStream input = body.byteStream();
                raf.seek(existing);
                int readInChunk = 0;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (task.cancelFlag) throw new Exception("cancelled");
                    raf.write(buffer, 0, read);
                    existing += read;
                    readInChunk += read;
                    task.bytes = baseBytes + existing;
                    if (total > 0L) {
                        task.progress = Math.min(weightEnd,
                            weightStart + (int) ((weightEnd - weightStart) * existing / total));
                    }
                    long now = System.currentTimeMillis();
                    if (now - lastNotify > 350L) {
                        lastNotify = now;
                        notifyChanged();
                    }
                }
                response.close();
                response = null;
                if (total <= 0L && readInChunk < chunkSize) break;
                if (readInChunk == 0) break;
            }
            raf.getFD().sync();
            return existing;
        } finally {
            try { if (response != null) response.close(); } catch (Throwable ignored) {}
            try { if (raf != null) raf.close(); } catch (Throwable ignored) {}
        }
    }

    /** Save a point-in-time snapshot of video detail, danmaku, comments and related data. */
    private void downloadSnapshot(Task task, File dir, JSONObject play) {
        File snapDir = new File(dir, "snapshot");
        if (!snapDir.exists()) snapDir.mkdirs();
        long snapshotAt = System.currentTimeMillis();
        try {
            JSONObject detail = extras == null ? null : extras.videoInfo(task.bvid);
            writeText(new File(snapDir, "detail.json"), detail == null ? "{}" : detail.toString());
        } catch (Throwable e) {
            try { writeText(new File(snapDir, "detail.json"), "{\"ok\":false}"); } catch (Throwable ignored) {}
        }
        // Complete raw payloads the video detail page uses: view (desc, stat, owner,
        // dimension, tname/tid, season, pages...), pagelist (episodes), tags, player v2.
        saveRawSnapshot(snapDir, "detail_raw.json",
            "https://api.bilibili.com/x/web-interface/view?bvid=" + task.bvid, snapshotAt);
        saveRawSnapshot(snapDir, "pages.json",
            "https://api.bilibili.com/x/player/pagelist?bvid=" + task.bvid, snapshotAt);
        saveRawSnapshot(snapDir, "tags.json",
            "https://api.bilibili.com/x/tag/archive/tags?bvid=" + task.bvid, snapshotAt);
        saveRawSnapshot(snapDir, "player.json",
            "https://api.bilibili.com/x/player/v2?bvid=" + task.bvid + "&cid=" + task.cid, snapshotAt);
        try {
            JSONObject danmaku = api == null ? null : api.danmakuSnapshot(task.cid);
            JSONObject out = new JSONObject();
            out.put("snapshotAt", snapshotAt);
            out.put("ok", danmaku != null && danmaku.optBoolean("ok", false));
            JSONArray items = danmaku == null ? null : danmaku.optJSONArray("items");
            out.put("count", items == null ? 0 : items.length());
            out.put("items", items == null ? new JSONArray() : items);
            writeText(new File(snapDir, "danmaku.json"), out.toString());
        } catch (Throwable e) {
            try { writeText(new File(snapDir, "danmaku.json"), "{\"ok\":false}"); } catch (Throwable ignored) {}
        }
        try {
            JSONObject comments = fetchCommentsSnapshot(task, snapshotAt);
            writeText(new File(snapDir, "comments.json"), comments.toString());
        } catch (Throwable e) {
            try { writeText(new File(snapDir, "comments.json"), "{\"ok\":false}"); } catch (Throwable ignored) {}
        }
        try {
            JSONObject related = extras == null ? null : extras.related(task.bvid);
            writeText(new File(snapDir, "related.json"), related == null ? "{}" : related.toString());
        } catch (Throwable e) {
            try { writeText(new File(snapDir, "related.json"), "{\"ok\":false}"); } catch (Throwable ignored) {}
        }
        try {
            writeText(new File(snapDir, "play.json"), play == null ? "{}" : play.toString());
        } catch (Throwable ignored) {
        }
    }

    private void saveRawSnapshot(File dir, String name, String url, long snapshotAt) {
        try {
            if (cookies == null) return;
            String raw = cookies.request(url, null, null);
            if (raw == null || raw.trim().isEmpty()) return;
            JSONObject wrap = new JSONObject();
            wrap.put("snapshotAt", snapshotAt);
            wrap.put("url", url);
            wrap.put("data", new JSONObject(raw));
            writeText(new File(dir, name), wrap.toString());
        } catch (Throwable ignored) {
        }
    }

    private JSONObject fetchCommentsSnapshot(Task task, long snapshotAt) throws Exception {
        JSONArray all = new JSONArray();
        int replyCount = 0;
        if (extras != null && task.aid > 0) {
            for (int page = 1; page <= 300; page += 1) {
                if (task.cancelFlag) break;
                JSONObject res = extras.comments(task.aid, page, 1, 1);
                if (res == null || !res.optBoolean("ok", false)) break;
                JSONArray items = res.optJSONArray("items");
                if (items == null || items.length() == 0) break;
                for (int i = 0; i < items.length(); i += 1) {
                    JSONObject row = items.optJSONObject(i);
                    if (row == null) continue;
                    int rcount = row.optInt("rcount", 0);
                    long rpid = row.optLong("rpid", 0L);
                    if (rcount > 0 && rpid > 0L) {
                        JSONArray replies = new JSONArray();
                        for (int rp = 1; rp <= 200; rp += 1) {
                            if (task.cancelFlag) break;
                            JSONObject rres = extras.commentsReplies(task.aid, rpid, rp, 1);
                            if (rres == null || !rres.optBoolean("ok", false)) break;
                            JSONArray ritems = rres.optJSONArray("items");
                            if (ritems == null || ritems.length() == 0) break;
                            for (int k = 0; k < ritems.length(); k += 1) {
                                JSONObject rr = ritems.optJSONObject(k);
                                if (rr != null) {
                                    replies.put(rr);
                                    replyCount += 1;
                                }
                            }
                            if (!rres.optBoolean("hasMore", false)) break;
                            try { Thread.sleep(40L); } catch (InterruptedException ignored) {}
                        }
                        row.put("repliesSnapshot", replies);
                    }
                    all.put(row);
                }
                if (!res.optBoolean("hasMore", false)) break;
                try { Thread.sleep(50L); } catch (InterruptedException ignored) {}
            }
        }
        JSONObject out = new JSONObject();
        out.put("snapshotAt", snapshotAt);
        out.put("ok", true);
        out.put("total", all.length());
        out.put("replyCount", replyCount);
        out.put("items", all);
        return out;
    }

    private static long dirSize(File file) {
        if (file == null || !file.exists()) return 0L;
        if (file.isFile()) return file.length();
        long total = 0L;
        File[] children = file.listFiles();
        if (children != null) for (File c : children) total += dirSize(c);
        return total;
    }

    private static String hostOf(String url) {
        try {
            return new java.net.URL(url).getHost();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private void updateService() {
        boolean active = false;
        String detail = "";
        synchronized (lock) {
            for (Task t : tasks) {
                if (t.isActive()) {
                    active = true;
                    detail = "正在下载：" + t.title;
                    break;
                }
            }
        }
        BackgroundTaskService.setDownloadActive(app, active, detail);
    }

    private void notifyChanged() {
        main.post(new Runnable() {
            @Override
            public void run() {
                for (Listener l : listeners) {
                    if (l != null) l.onDownloadsChanged();
                }
            }
        });
    }

    private File rootDir() {
        File dir = new File(app.getFilesDir(), "offline");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private File taskDir(Task task) {
        return new File(rootDir(), task.dirName == null || task.dirName.isEmpty() ? task.id : task.dirName);
    }

    private void saveIndexLocked() {
        try {
            JSONArray arr = new JSONArray();
            for (Task t : tasks) {
                JSONObject o = new JSONObject();
                o.put("id", t.id);
                o.put("bvid", t.bvid);
                o.put("aid", t.aid);
                o.put("cid", t.cid);
                o.put("title", t.title);
                o.put("cover", t.cover);
                o.put("owner", t.owner);
                o.put("duration", t.duration);
                o.put("seriesKey", t.seriesKey);
                o.put("seriesTitle", t.seriesTitle);
                o.put("seriesIndex", t.seriesIndex);
                o.put("seriesTotal", t.seriesTotal);
                o.put("qn", t.qn);
                o.put("qualityLabel", t.qualityLabel);
                o.put("dirName", t.dirName);
                o.put("status", t.status);
                o.put("progress", t.progress);
                o.put("bytes", t.bytes);
                o.put("totalBytes", t.totalBytes);
                o.put("error", t.error);
                arr.put(o);
            }
            writeText(new File(rootDir(), "index.json"), arr.toString());
        } catch (Throwable ignored) {
        }
    }

    private void loadIndex() {
        try {
            File file = new File(rootDir(), "index.json");
            if (!file.exists()) return;
            String raw = readText(file);
            JSONArray arr = new JSONArray(raw);
            synchronized (lock) {
                tasks.clear();
                for (int i = 0; i < arr.length(); i += 1) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    Task t = new Task();
                    t.id = o.optString("id", "");
                    t.bvid = o.optString("bvid", "");
                    t.aid = o.optLong("aid", 0L);
                    t.cid = o.optLong("cid", 0L);
                    t.title = o.optString("title", "视频");
                    t.cover = o.optString("cover", "");
                    t.owner = o.optString("owner", "");
                    t.duration = o.optString("duration", "");
                    t.seriesKey = o.optString("seriesKey", "");
                    t.seriesTitle = o.optString("seriesTitle", "");
                    t.seriesIndex = o.optInt("seriesIndex", 0);
                    t.seriesTotal = o.optInt("seriesTotal", 0);
                    t.qn = o.optInt("qn", 80);
                    t.qualityLabel = o.optString("qualityLabel", "1080P");
                    t.dirName = o.optString("dirName", t.id);
                    t.status = o.optString("status", "paused");
                    t.progress = o.optInt("progress", 0);
                    t.bytes = o.optLong("bytes", 0L);
                    t.totalBytes = o.optLong("totalBytes", 0L);
                    t.error = o.optString("error", "");
                    if ("downloading".equals(t.status)) t.status = "paused";
                    if (t.id.isEmpty()) continue;
                    tasks.add(t);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void writeText(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String readText(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
            return new String(data, 0, off, StandardCharsets.UTF_8);
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File c : children) deleteTree(c);
        }
        file.delete();
    }
}
