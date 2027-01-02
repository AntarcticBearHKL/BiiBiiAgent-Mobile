package com.biibiagent.app;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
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
        volatile long lastNotifyAt;
        volatile boolean sizeVerified;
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
    private static final String TAG = "BiiBiiAgentDownload";
    private static final long MEDIA_CHUNK = 2L * 1024L * 1024L;
    private static final int MEDIA_WORKERS = 24;
    private static final int MEDIA_INFLIGHT_PER_JOB = 12;
    private static final int SNAPSHOT_WORKERS = 8;
    private static final int API_WORKERS = 16;
    private static final int AVATAR_WORKERS = 12;

    private final ExecutorService downloadPool = Executors.newFixedThreadPool(3, namedFactory("biibiagent-offline-download"));
    private final ExecutorService controlPool = Executors.newFixedThreadPool(6, namedFactory("biibiagent-offline-control"));
    private final ExecutorService mediaPool = Executors.newFixedThreadPool(MEDIA_WORKERS, namedFactory("biibiagent-offline-media"));
    private final ExecutorService snapshotCoordinatorPool = Executors.newFixedThreadPool(3, namedFactory("biibiagent-offline-snapshot"));
    private final ExecutorService snapshotPool = Executors.newFixedThreadPool(SNAPSHOT_WORKERS, namedFactory("biibiagent-offline-snapshot-part"));
    private final ExecutorService apiPool = Executors.newFixedThreadPool(API_WORKERS, namedFactory("biibiagent-offline-comments"));
    private final ExecutorService avatarPool = Executors.newFixedThreadPool(AVATAR_WORKERS, namedFactory("biibiagent-offline-avatars"));
    private final Handler main = new Handler(Looper.getMainLooper());

    private static ThreadFactory namedFactory(final String name) {
        return new ThreadFactory() {
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, name);
                thread.setDaemon(true);
                return thread;
            }
        };
    }

    private static OkHttpClient buildHttpClient() {
        Dispatcher dispatcher = new Dispatcher();
        dispatcher.setMaxRequests(160);
        dispatcher.setMaxRequestsPerHost(48);
        return new OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectionPool(new ConnectionPool(96, 5, TimeUnit.MINUTES))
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

    private void runDownload(final Task task) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        synchronized (task) {
            if (task.workerActive || task.cancelFlag || !"downloading".equals(task.status)) return;
            task.workerActive = true;
        }
        task.started = true;
        notifyChanged();
        final File dir = taskDir(task);
        android.util.Log.i(TAG, "run start id=" + task.id + " bvid=" + task.bvid + " cid=" + task.cid
            + " qn=" + task.qn + " dir=" + dir.getAbsolutePath());
        final AtomicBoolean abort = new AtomicBoolean(false);
        Future<?> snapshotFuture = null;
        try {
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("无法创建离线目录");
            JSONObject play;
            String audioUrl = "";
            long videoTotal = 0L;
            long audioTotal = 0L;
            boolean mediaDone = false;
            for (int attempt = 0; attempt < 2 && !mediaDone; attempt += 1) {
                if (attempt > 0) {
                    try { Thread.sleep(450L); } catch (InterruptedException ignored) {}
                }
                if (isStopped(task, abort)) throw new Exception("cancelled");
                play = api.playQuality(task.bvid, task.cid, task.qn, true);
                if (play == null || !play.optBoolean("ok", false)) {
                    throw new Exception(play == null ? "无法获取播放地址" : play.optString("error", "无法获取播放地址"));
                }
                String videoUrl = play.optString("url", "");
                if (videoUrl.isEmpty()) throw new Exception("视频地址为空");
                audioUrl = play.optString("audio", "");
                String videoBackup = play.optString("backup", "");
                String audioBackup = play.optString("audioBackup", "");
                android.util.Log.i(TAG, "play attempt=" + attempt + " quality=" + play.optInt("quality", 0)
                    + " label=" + play.optString("qualityLabel", "") + " format=" + play.optString("format", "")
                    + " videoHost=" + hostOf(videoUrl) + " videoLen=" + videoUrl.length()
                    + " audioHost=" + hostOf(audioUrl) + " audioLen=" + audioUrl.length()
                    + " videoBackup=" + !videoBackup.isEmpty() + " audioBackup=" + !audioBackup.isEmpty());
                try {
                    File snapDir = new File(dir, "snapshot");
                    if (!snapDir.exists()) snapDir.mkdirs();
                    writeText(new File(snapDir, "play.json"), play.toString());
                } catch (Throwable ignored) {}
                if (snapshotFuture == null) {
                    snapshotFuture = snapshotCoordinatorPool.submit(new Runnable() {
                        @Override
                        public void run() {
                            downloadSnapshot(task, dir, abort);
                        }
                    });
                }
                // Probe both tracks at the same time, never serialising the setup cost.
                try {
                    final String fVideoUrl = videoUrl;
                    final String fVideoBackup = videoBackup;
                    final String fAudioUrl = audioUrl;
                    final String fAudioBackup = audioBackup;
                    Future<Probe> videoProbeFuture = controlPool.submit(new Callable<Probe>() {
                        @Override
                        public Probe call() {
                            return probeTrack(fVideoUrl, fVideoBackup);
                        }
                    });
                    Future<Probe> audioProbeFuture = audioUrl.isEmpty() ? null : controlPool.submit(new Callable<Probe>() {
                        @Override
                        public Probe call() {
                            return probeTrack(fAudioUrl, fAudioBackup);
                        }
                    });
                    Probe videoProbe;
                    Probe audioProbe = null;
                    try {
                        videoProbe = videoProbeFuture.get();
                        if (audioProbeFuture != null) audioProbe = audioProbeFuture.get();
                    } catch (ExecutionException probeError) {
                        Throwable cause = probeError.getCause() == null ? probeError : probeError.getCause();
                        throw new Exception(cause.getMessage() == null ? "无法获取文件大小" : cause.getMessage(), cause);
                    }
                    if (videoProbe == null || videoProbe.total <= 0L) throw new Exception("无法获取视频大小");
                    if (audioProbeFuture != null && (audioProbe == null || audioProbe.total <= 0L)) {
                        throw new Exception("无法获取音频大小");
                    }
                    videoTotal = videoProbe.total;
                    audioTotal = audioProbe == null ? 0L : audioProbe.total;
                    task.totalBytes = videoTotal + audioTotal;
                    notifyChanged();
                    downloadMedia(task, dir, videoProbe, audioProbe, abort);
                    mediaDone = true;
                } catch (Throwable mediaError) {
                    if (isStopped(task, abort)) throw mediaError;
                    android.util.Log.w("BiiBiiAgentDownload",
                        "media attempt failed, refreshing playurl: " + mediaError.getMessage());
                    if (attempt == 1) throw mediaError;
                }
            }
            if (!mediaDone) throw new Exception("媒体下载失败");
            if (!isStopped(task, abort)) {
                if (task.progress < 99) task.progress = 99;
                notifyChanged();
            }
            if (snapshotFuture != null) {
                try {
                    snapshotFuture.get();
                } catch (Throwable ignored) {
                }
            }
            if (isStopped(task, abort)) {
                task.status = "paused";
            } else {
                File videoFile = new File(dir, "video.m4s");
                if (!videoFile.exists() || videoFile.length() != videoTotal || videoFile.length() <= 0L) {
                    throw new Exception("视频文件不完整");
                }
                if (!audioUrl.isEmpty()) {
                    File audioFile = new File(dir, "audio.m4s");
                    if (!audioFile.exists() || audioFile.length() != audioTotal || audioFile.length() <= 0L) {
                        throw new Exception("音频文件不完整");
                    }
                }
                long actual = dirSize(dir);
                android.util.Log.i(TAG, "run done id=" + task.id + " videoBytes=" + videoFile.length()
                    + " audioBytes=" + (audioUrl.isEmpty() ? 0L : new File(dir, "audio.m4s").length())
                    + " expectedVideo=" + videoTotal + " expectedAudio=" + audioTotal
                    + " dirBytes=" + actual + " progressBefore=" + task.progress);
                task.bytes = actual;
                task.totalBytes = actual;
                task.progress = 100;
                task.status = "done";
                task.sizeVerified = true;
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
                manifest.put("videoBytes", videoTotal);
                manifest.put("audioBytes", audioTotal);
                manifest.put("bytes", task.bytes);
                manifest.put("video", "video.m4s");
                manifest.put("audio", audioUrl.isEmpty() ? "" : "audio.m4s");
                manifest.put("snapshotAt", System.currentTimeMillis());
                manifest.put("snapshots", "detail.json, detail_raw.json, pages.json, tags.json, player.json, danmaku.json, comments.json, related.json, play.json");
                writeText(new File(dir, "manifest.json"), manifest.toString());
            }
        } catch (Throwable error) {
            android.util.Log.w(TAG, "run failed id=" + task.id + " error=" + error, error);
            abort.set(true);
            if (snapshotFuture != null) {
                try { snapshotFuture.cancel(true); } catch (Throwable ignored) {}
            }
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

    private static final class Probe {
        final long total;
        final String url;
        final String backup;

        Probe(long total, String url, String backup) {
            this.total = total;
            this.url = url;
            this.backup = backup;
        }
    }

    private static final class MediaJob {
        final File target;
        final File partsDir;
        final long total;
        final boolean complete;
        final String url;
        final String backup;

        MediaJob(File target, File partsDir, long total, boolean complete, String url, String backup) {
            this.target = target;
            this.partsDir = partsDir;
            this.total = total;
            this.complete = complete;
            this.url = url;
            this.backup = backup;
        }
    }

    private static final class JobState {
        final MediaJob job;
        final List<Integer> missing = new ArrayList<>();
        int next;
        int inflight;

        JobState(MediaJob job) {
            this.job = job;
        }
    }

    private static boolean isStopped(Task task, AtomicBoolean abort) {
        return task.cancelFlag || (abort != null && abort.get()) || Thread.currentThread().isInterrupted();
    }

    private Probe probeTrack(String primary, String backup) {
        long total = probeSize(primary);
        android.util.Log.i(TAG, "probe primary host=" + hostOf(primary) + " total=" + total);
        if (total > 0L) return new Probe(total, primary, backup == null ? "" : backup);
        if (backup != null && !backup.isEmpty() && !backup.equals(primary)) {
            total = probeSize(backup);
            android.util.Log.i(TAG, "probe backup host=" + hostOf(backup) + " total=" + total);
            if (total > 0L) return new Probe(total, backup, primary);
        }
        return new Probe(0L, primary, backup == null ? "" : backup);
    }

    private MediaJob prepareMediaJob(Task task, File dir, String name, String url, String backup,
                                     long total, AtomicLong mediaDone) throws Exception {
        if (total <= 0L) throw new Exception("无法获取文件大小");
        File target = new File(dir, name);
        if (target.exists() && target.length() == total) {
            mediaDone.addAndGet(total);
            return new MediaJob(target, null, total, true, url, backup);
        }
        if (target.exists() && !target.delete()) throw new Exception("无法清理旧文件");
        File partsDir = new File(dir, name + ".parts");
        if (!partsDir.exists() && !partsDir.mkdirs()) throw new Exception("无法创建分片目录");
        int chunkCount = (int) ((total + MEDIA_CHUNK - 1L) / MEDIA_CHUNK);
        long done = 0L;
        for (int i = 0; i < chunkCount; i += 1) {
            long expected = Math.min(MEDIA_CHUNK, total - i * MEDIA_CHUNK);
            File part = partFile(partsDir, i);
            if (part.exists()) {
                if (part.length() == expected) {
                    done += expected;
                } else {
                    part.delete();
                }
            }
        }
        File[] leftovers = partsDir.listFiles();
        if (leftovers != null) {
            for (File file : leftovers) {
                String fileName = file.getName();
                if (fileName.endsWith(".tmp")) {
                    file.delete();
                    continue;
                }
                try {
                    int index = Integer.parseInt(fileName.substring(0, 6));
                    if (index < 0 || index >= chunkCount) file.delete();
                } catch (Throwable ignored) {
                    file.delete();
                }
            }
        }
        mediaDone.addAndGet(done);
        android.util.Log.i(TAG, "prepare " + name + " total=" + total + " chunks=" + chunkCount
            + " resumedBytes=" + done + " host=" + hostOf(url) + " backup=" + !(backup == null || backup.isEmpty()));
        return new MediaJob(target, partsDir, total, false, url, backup);
    }

    private static File partFile(File partsDir, int index) {
        return new File(partsDir, String.format(Locale.US, "%06d.part", index));
    }

    private void downloadMedia(Task task, File dir, Probe videoProbe, Probe audioProbe,
                               AtomicBoolean abort) throws Exception {
        final AtomicBoolean mediaAbort = new AtomicBoolean(false);
        final AtomicLong mediaDone = new AtomicLong(0L);
        final MediaJob video = prepareMediaJob(task, dir, "video.m4s",
            videoProbe.url, videoProbe.backup, videoProbe.total, mediaDone);
        final MediaJob audio = audioProbe == null || audioProbe.total <= 0L ? null
            : prepareMediaJob(task, dir, "audio.m4s",
                audioProbe.url, audioProbe.backup, audioProbe.total, mediaDone);
        final long mediaTotal = video.total + (audio == null ? 0L : audio.total);
        task.totalBytes = mediaTotal;
        task.bytes = mediaDone.get();
        task.progress = progressFor(mediaDone.get(), mediaTotal);
        android.util.Log.i(TAG, "media begin videoTotal=" + video.total + " audioTotal="
            + (audio == null ? 0L : audio.total) + " mediaTotal=" + mediaTotal + " alreadyBytes=" + mediaDone.get());
        notifyThrottled(task);

        ExecutorCompletionService<JobState> completion = new ExecutorCompletionService<>(mediaPool);
        List<MediaJob> jobs = new ArrayList<>();
        jobs.add(video);
        if (audio != null) jobs.add(audio);
        List<JobState> states = new ArrayList<>();
        for (final MediaJob job : jobs) {
            if (job.complete) continue;
            JobState state = new JobState(job);
            int chunkCount = (int) ((job.total + MEDIA_CHUNK - 1L) / MEDIA_CHUNK);
            for (int i = 0; i < chunkCount; i += 1) {
                long expected = Math.min(MEDIA_CHUNK, job.total - i * MEDIA_CHUNK);
                File part = partFile(job.partsDir, i);
                if (part.exists() && part.length() == expected) continue;
                state.missing.add(Integer.valueOf(i));
            }
            if (!state.missing.isEmpty()) states.add(state);
        }
        // Sliding window per file keeps video, audio, and every active task
        // interleaved in the shared pool instead of letting the first task fill
        // the whole queue.
        Throwable firstError = null;
        int pending = 0;
        while (true) {
            if (firstError == null) {
                for (final JobState state : states) {
                    while (state.inflight < MEDIA_INFLIGHT_PER_JOB && state.next < state.missing.size()) {
                        final int index = state.missing.get(state.next).intValue();
                        state.next += 1;
                        state.inflight += 1;
                        pending += 1;
                        completion.submit(new Callable<JobState>() {
                            @Override
                            public JobState call() throws Exception {
                                downloadChunk(task, state.job, index, mediaAbort, mediaDone, mediaTotal);
                                return state;
                            }
                        });
                    }
                }
            }
            if (pending == 0) break;
            Future<JobState> future = completion.take();
            pending -= 1;
            try {
                JobState state = future.get();
                state.inflight -= 1;
            } catch (Throwable error) {
                if (firstError == null) firstError = error;
                mediaAbort.set(true);
            }
        }
        if (firstError != null) {
            Throwable cause = firstError;
            if (cause instanceof ExecutionException && cause.getCause() != null) cause = cause.getCause();
            throw cause instanceof Exception ? (Exception) cause : new Exception(cause);
        }
        for (MediaJob job : jobs) {
            assembleMedia(job);
        }
        if (!video.target.exists() || video.target.length() != video.total) throw new Exception("视频合并失败");
        if (audio != null && (!audio.target.exists() || audio.target.length() != audio.total)) {
            throw new Exception("音频合并失败");
        }
        mediaDone.set(mediaTotal);
        task.bytes = mediaTotal;
        task.progress = 99;
        android.util.Log.i(TAG, "media complete mediaTotal=" + mediaTotal + " videoLen=" + video.target.length()
            + " audioLen=" + (audio == null ? -1L : audio.target.length()));
        notifyThrottled(task);
    }

    private static int progressFor(long done, long total) {
        if (total <= 0L) return 0;
        int value = (int) Math.min(99L, done * 99L / total);
        return Math.max(0, Math.min(99, value));
    }

    private void downloadChunk(Task task, MediaJob job, int index, AtomicBoolean mediaAbort,
                               AtomicLong mediaDone, long mediaTotal) throws Exception {
        if (task.cancelFlag || mediaAbort.get()) throw new IOException("cancelled");
        long start = index * MEDIA_CHUNK;
        long expected = Math.min(MEDIA_CHUNK, job.total - start);
        long end = start + expected - 1L;
        File part = partFile(job.partsDir, index);
        File tmp = new File(job.partsDir, part.getName() + ".tmp");
        Throwable last = null;
        for (int attempt = 0; attempt < 2; attempt += 1) {
            if (task.cancelFlag || mediaAbort.get()) throw new IOException("cancelled");
            String url = attempt == 0 ? job.url : job.backup;
            if (url == null || url.isEmpty() || (attempt > 0 && url.equals(job.url))) break;
            try {
                fetchChunk(task, url, start, end, job.total, expected, tmp, mediaAbort);
                if (part.exists()) part.delete();
                if (!tmp.renameTo(part)) throw new IOException("无法保存分片");
                mediaDone.addAndGet(expected);
                task.bytes = Math.min(mediaTotal, mediaDone.get());
                task.progress = progressFor(mediaDone.get(), mediaTotal);
                notifyThrottled(task);
                return;
            } catch (Throwable error) {
                last = error;
                android.util.Log.w(TAG, "chunk fail file=" + job.target.getName() + " index=" + index
                    + " offset=" + start + " expected=" + expected + " attempt=" + attempt
                    + " urlHost=" + hostOf(url) + " error=" + error.getMessage());
                try { tmp.delete(); } catch (Throwable ignored) {}
                if (task.cancelFlag || mediaAbort.get()) throw error;
            }
        }
        if (last instanceof Exception) throw (Exception) last;
        throw new Exception(last == null ? "分片下载失败" : last.getMessage());
    }

    private void fetchChunk(Task task, String urlString, long start, long end, long total,
                            long expected, File tmp, AtomicBoolean mediaAbort) throws Exception {
        Request request = mediaRequest(urlString)
            .header("Range", "bytes=" + start + "-" + end).build();
        Response response = null;
        try {
            response = http.newCall(request).execute();
            int code = response.code();
            if (start == 0L) {
                ResponseBody cb = response.body();
                android.util.Log.i(TAG, "chunk0 resp host=" + hostOf(urlString) + " code=" + code
                    + " contentRange=" + response.header("Content-Range")
                    + " contentLength=" + (cb == null ? -1L : cb.contentLength()) + " requested=" + expected);
            }
            if (code != 206 && !(code == 200 && start == 0L && end == total - 1L)) {
                throw new IOException("HTTP " + code);
            }
            if (code == 206) {
                String contentRange = response.header("Content-Range");
                if (contentRange != null && !contentRange.trim().isEmpty()) {
                    String value = contentRange.trim();
                    if (!value.startsWith("bytes ")) throw new IOException("Content-Range 无效");
                    String spec = value.substring(6).trim();
                    int slash = spec.indexOf('/');
                    if (slash <= 0) throw new IOException("Content-Range 无效");
                    if (!spec.substring(0, slash).trim().equals(start + "-" + end)) {
                        throw new IOException("分片范围不匹配");
                    }
                    String totalPart = spec.substring(slash + 1).trim();
                    if (!"*".equals(totalPart)) {
                        long remoteTotal;
                        try {
                            remoteTotal = Long.parseLong(totalPart);
                        } catch (Throwable ignored) {
                            remoteTotal = total;
                        }
                        if (remoteTotal != total) throw new IOException("远端文件大小变化");
                    }
                }
            }
            ResponseBody body = response.body();
            if (body == null) throw new IOException("empty body");
            InputStream input = body.byteStream();
            try (FileOutputStream fos = new FileOutputStream(tmp);
                 BufferedOutputStream output = new BufferedOutputStream(fos, 65536)) {
                byte[] buffer = new byte[65536];
                long left = expected;
                while (left > 0L) {
                    if (task.cancelFlag || mediaAbort.get()) throw new IOException("cancelled");
                    int read = input.read(buffer, 0, (int) Math.min(buffer.length, left));
                    if (read < 0) throw new IOException("分片提前结束，缺少 " + left + " 字节");
                    output.write(buffer, 0, read);
                    left -= read;
                }
                output.flush();
            } finally {
                try { input.close(); } catch (Throwable ignored) {}
            }
        } finally {
            if (response != null) response.close();
        }
    }

    private void assembleMedia(MediaJob job) throws Exception {
        if (job.complete) return;
        int chunkCount = (int) ((job.total + MEDIA_CHUNK - 1L) / MEDIA_CHUNK);
        File assembling = new File(job.target.getParentFile(), job.target.getName() + ".assembling");
        if (assembling.exists()) assembling.delete();
        try {
            try (FileOutputStream fos = new FileOutputStream(assembling);
                 BufferedOutputStream output = new BufferedOutputStream(fos, 262144)) {
                byte[] buffer = new byte[262144];
                long written = 0L;
                for (int i = 0; i < chunkCount; i += 1) {
                    long expected = Math.min(MEDIA_CHUNK, job.total - i * MEDIA_CHUNK);
                    File part = partFile(job.partsDir, i);
                    if (!part.exists() || part.length() != expected) {
                        throw new IOException("分片缺失: " + i);
                    }
                    try (FileInputStream input = new FileInputStream(part)) {
                        int read;
                        while ((read = input.read(buffer)) != -1) {
                            output.write(buffer, 0, read);
                            written += read;
                        }
                    }
                }
                output.flush();
                fos.getFD().sync();
                if (written != job.total) throw new IOException("合并大小不一致");
            }
        } catch (Throwable error) {
            try { assembling.delete(); } catch (Throwable ignored) {}
            throw error instanceof Exception ? (Exception) error : new Exception(error);
        }
        if (job.target.exists() && !job.target.delete()) {
            assembling.delete();
            throw new IOException("无法替换旧文件");
        }
        if (!assembling.renameTo(job.target)) {
            assembling.delete();
            throw new IOException("无法保存合并文件");
        }
        deleteTree(job.partsDir);
    }

    private void notifyThrottled(Task task) {
        long now = System.currentTimeMillis();
        if (now - task.lastNotifyAt < 250L) return;
        task.lastNotifyAt = now;
        notifyChanged();
    }

    /** Save a point-in-time snapshot of video detail, danmaku, comments and related data. */
    private void downloadSnapshot(final Task task, final File dir, final AtomicBoolean abort) {
        final File snapDir = new File(dir, "snapshot");
        if (!snapDir.exists()) snapDir.mkdirs();
        final long snapshotAt = System.currentTimeMillis();
        List<Future<?>> futures = new ArrayList<>();
        // Cover is part of the parallel snapshot team so it never blocks media startup.
        futures.add(snapshotPool.submit(new Runnable() {
            @Override
            public void run() {
                if (isStopped(task, abort)) return;
                downloadAsset(task, task.cover, new File(dir, "cover.jpg"), abort);
            }
        }));
        futures.add(snapshotPool.submit(new Runnable() {
            @Override
            public void run() {
                if (isStopped(task, abort)) return;
                try {
                    JSONObject detail = extras == null ? null : extras.videoInfo(task.bvid);
                    if (isStopped(task, abort)) return;
                    writeText(new File(snapDir, "detail.json"), detail == null ? "{}" : detail.toString());
                } catch (Throwable e) {
                    if (!isStopped(task, abort)) {
                        try { writeText(new File(snapDir, "detail.json"), "{\"ok\":false}"); } catch (Throwable ignored) {}
                    }
                }
            }
        }));
        final String[][] raw = {
            {"detail_raw.json", "https://api.bilibili.com/x/web-interface/view?bvid=" + task.bvid},
            {"pages.json", "https://api.bilibili.com/x/player/pagelist?bvid=" + task.bvid},
            {"tags.json", "https://api.bilibili.com/x/tag/archive/tags?bvid=" + task.bvid},
            {"player.json", "https://api.bilibili.com/x/player/v2?bvid=" + task.bvid + "&cid=" + task.cid},
        };
        for (final String[] item : raw) {
            futures.add(snapshotPool.submit(new Runnable() {
                @Override
                public void run() {
                    if (isStopped(task, abort)) return;
                    saveRawSnapshot(snapDir, item[0], item[1], snapshotAt, task, abort);
                }
            }));
        }
        futures.add(snapshotPool.submit(new Runnable() {
            @Override
            public void run() {
                if (isStopped(task, abort)) return;
                try {
                    JSONObject danmaku = api == null ? null : api.danmakuSnapshot(task.cid);
                    if (isStopped(task, abort)) return;
                    JSONObject out = new JSONObject();
                    out.put("snapshotAt", snapshotAt);
                    out.put("ok", danmaku != null && danmaku.optBoolean("ok", false));
                    JSONArray items = danmaku == null ? null : danmaku.optJSONArray("items");
                    out.put("count", items == null ? 0 : items.length());
                    out.put("items", items == null ? new JSONArray() : items);
                    writeText(new File(snapDir, "danmaku.json"), out.toString());
                } catch (Throwable e) {
                    if (!isStopped(task, abort)) {
                        try { writeText(new File(snapDir, "danmaku.json"), "{\"ok\":false}"); } catch (Throwable ignored) {}
                    }
                }
            }
        }));
        futures.add(snapshotPool.submit(new Runnable() {
            @Override
            public void run() {
                if (isStopped(task, abort)) return;
                try {
                    JSONObject related = extras == null ? null : extras.related(task.bvid);
                    if (isStopped(task, abort)) return;
                    writeText(new File(snapDir, "related.json"), related == null ? "{}" : related.toString());
                } catch (Throwable e) {
                    if (!isStopped(task, abort)) {
                        try { writeText(new File(snapDir, "related.json"), "{\"ok\":false}"); } catch (Throwable ignored) {}
                    }
                }
            }
        }));
        futures.add(snapshotPool.submit(new Runnable() {
            @Override
            public void run() {
                if (isStopped(task, abort)) return;
                JSONObject comments;
                try {
                    comments = fetchCommentsSnapshot(task, dir, abort);
                } catch (Throwable e) {
                    comments = emptyComments(false);
                }
                if (isStopped(task, abort)) return;
                try {
                    writeText(new File(snapDir, "comments.json"), comments.toString());
                } catch (Throwable ignored) {
                }
            }
        }));
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (Throwable ignored) {
            }
        }
    }

    private void saveRawSnapshot(File dir, String name, String url, long snapshotAt,
                                 Task task, AtomicBoolean abort) {
        try {
            if (cookies == null || isStopped(task, abort)) return;
            String raw = cookies.request(url, null, null);
            if (raw == null || raw.trim().isEmpty() || isStopped(task, abort)) return;
            JSONObject wrap = new JSONObject();
            wrap.put("snapshotAt", snapshotAt);
            wrap.put("url", url);
            wrap.put("data", new JSONObject(raw));
            writeText(new File(dir, name), wrap.toString());
        } catch (Throwable ignored) {
        }
    }

    private JSONObject emptyComments(boolean ok) {
        JSONObject out = new JSONObject();
        try {
            out.put("ok", ok);
            out.put("total", 0);
            out.put("replyCount", 0);
            out.put("items", new JSONArray());
        } catch (Throwable ignored) {
        }
        return out;
    }

    private void awaitAll(List<Future<?>> futures) {
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void addAvatarUrl(Set<String> urls, String avatar) {
        if (avatar == null) return;
        String value = avatar.trim();
        if (!value.isEmpty() && !value.startsWith("file://")) urls.add(value);
    }

    private static void appendReplyItems(JSONArray replies, JSONObject response, Set<String> avatarUrls) {
        if (response == null || !response.optBoolean("ok", false)) return;
        JSONArray items = response.optJSONArray("items");
        if (items == null) return;
        for (int i = 0; i < items.length(); i += 1) {
            JSONObject row = items.optJSONObject(i);
            if (row == null) continue;
            addAvatarUrl(avatarUrls, row.optString("avatar", ""));
            replies.put(row);
        }
    }

    private static void applyLocalAvatar(JSONObject row, Map<String, String> localAvatars) {
        if (row == null) return;
        String avatar = row.optString("avatar", "");
        if (avatar.isEmpty()) return;
        String local = localAvatars.get(avatar);
        try {
            row.put("avatar", local == null ? "" : local);
        } catch (Throwable ignored) {
        }
    }

    /** Fetch every comment page, every reply thread and all reply pages concurrently. */
    private JSONObject fetchCommentsSnapshot(final Task task, final File dir, final AtomicBoolean abort) {
        JSONArray all = new JSONArray();
        try {
            if (extras == null || task.aid <= 0L || isStopped(task, abort)) return emptyComments(true);
            final int maxRootPages = 300;
            final int maxReplyPages = 200;
            final int pageSize = 20;
            JSONObject first = extras.comments(task.aid, 1, 1, 1);
            if (first == null || !first.optBoolean("ok", false)) return emptyComments(true);
            int rootCount = first.optInt("count", 0);
            int rootPages = rootCount > 0 ? (rootCount + pageSize - 1) / pageSize
                : (first.optBoolean("hasMore", false) ? 2 : 1);
            rootPages = Math.max(1, Math.min(maxRootPages, rootPages));
            final JSONObject[] pageResults = new JSONObject[rootPages + 1];
            pageResults[1] = first;
            List<Future<?>> pending = new ArrayList<>();
            for (int page = 2; page <= rootPages; page += 1) {
                final int pageNo = page;
                pending.add(apiPool.submit(new Callable<Void>() {
                    @Override
                    public Void call() {
                        if (isStopped(task, abort)) return null;
                        try {
                            pageResults[pageNo] = extras.comments(task.aid, pageNo, 1, 1);
                        } catch (Throwable ignored) {
                        }
                        return null;
                    }
                }));
            }
            awaitAll(pending);

            final List<JSONObject> roots = new ArrayList<>();
            for (int page = 1; page <= rootPages; page += 1) {
                JSONObject result = pageResults[page];
                if (result == null || !result.optBoolean("ok", false)) continue;
                JSONArray items = result.optJSONArray("items");
                if (items == null) continue;
                for (int i = 0; i < items.length(); i += 1) {
                    JSONObject row = items.optJSONObject(i);
                    if (row != null) roots.add(row);
                }
            }
            if (roots.isEmpty()) return emptyComments(true);

            final Map<Long, JSONObject> replyFirst = new ConcurrentHashMap<>();
            pending = new ArrayList<>();
            for (final JSONObject root : roots) {
                final long rootId = root.optLong("rpid", 0L);
                if (rootId <= 0L || root.optInt("rcount", 0) <= 0) continue;
                pending.add(apiPool.submit(new Callable<Void>() {
                    @Override
                    public Void call() {
                        if (isStopped(task, abort)) return null;
                        try {
                            JSONObject result = extras.commentsReplies(task.aid, rootId, 1, 1);
                            if (result != null) replyFirst.put(rootId, result);
                        } catch (Throwable ignored) {
                        }
                        return null;
                    }
                }));
            }
            awaitAll(pending);

            final Map<Long, Map<Integer, JSONObject>> replyExtra =
                new ConcurrentHashMap<>();
            pending = new ArrayList<>();
            for (final JSONObject root : roots) {
                final long rootId = root.optLong("rpid", 0L);
                JSONObject firstReplyPage = replyFirst.get(rootId);
                if (firstReplyPage == null || !firstReplyPage.optBoolean("ok", false)) continue;
                int replyCount = firstReplyPage.optInt("count", 0);
                int replyPages = replyCount > 0 ? (replyCount + pageSize - 1) / pageSize
                    : (firstReplyPage.optBoolean("hasMore", false) ? 2 : 1);
                replyPages = Math.max(1, Math.min(maxReplyPages, replyPages));
                for (int page = 2; page <= replyPages; page += 1) {
                    final int pageNo = page;
                    pending.add(apiPool.submit(new Callable<Void>() {
                        @Override
                        public Void call() {
                            if (isStopped(task, abort)) return null;
                            try {
                                JSONObject result = extras.commentsReplies(task.aid, rootId, pageNo, 1);
                                if (result != null) {
                                    Map<Integer, JSONObject> pages = replyExtra.get(rootId);
                                    if (pages == null) {
                                        pages = new ConcurrentHashMap<>();
                                        Map<Integer, JSONObject> existing = replyExtra.putIfAbsent(rootId, pages);
                                        if (existing != null) pages = existing;
                                    }
                                    pages.put(pageNo, result);
                                }
                            } catch (Throwable ignored) {
                            }
                            return null;
                        }
                    }));
                }
            }
            awaitAll(pending);

            Set<String> avatarUrls = new LinkedHashSet<>();
            int replyCount = 0;
            for (JSONObject root : roots) {
                long rootId = root.optLong("rpid", 0L);
                addAvatarUrl(avatarUrls, root.optString("avatar", ""));
                JSONArray replies = new JSONArray();
                if (rootId > 0L) {
                    appendReplyItems(replies, replyFirst.get(rootId), avatarUrls);
                    Map<Integer, JSONObject> extraPages = replyExtra.get(rootId);
                    if (extraPages != null && !extraPages.isEmpty()) {
                        List<Integer> pages = new ArrayList<>(extraPages.keySet());
                        Collections.sort(pages);
                        for (Integer page : pages) {
                            appendReplyItems(replies, extraPages.get(page), avatarUrls);
                        }
                    }
                    if (root.optInt("rcount", 0) > 0) {
                        root.put("repliesSnapshot", replies);
                    }
                }
                replyCount += replies.length();
                all.put(root);
            }

            final Map<String, String> localAvatars = new ConcurrentHashMap<>();
            pending = new ArrayList<>();
            for (final String avatarUrl : avatarUrls) {
                pending.add(avatarPool.submit(new Callable<Void>() {
                    @Override
                    public Void call() {
                        if (isStopped(task, abort)) return null;
                        String local = downloadAvatarAsset(task, avatarUrl, dir, abort);
                        if (!local.isEmpty()) localAvatars.put(avatarUrl, local);
                        return null;
                    }
                }));
            }
            awaitAll(pending);

            for (int i = 0; i < all.length(); i += 1) {
                JSONObject root = all.optJSONObject(i);
                if (root == null) continue;
                applyLocalAvatar(root, localAvatars);
                JSONArray replies = root.optJSONArray("repliesSnapshot");
                if (replies == null) continue;
                for (int j = 0; j < replies.length(); j += 1) {
                    applyLocalAvatar(replies.optJSONObject(j), localAvatars);
                }
            }
            JSONObject out = new JSONObject();
            out.put("snapshotAt", System.currentTimeMillis());
            out.put("ok", true);
            out.put("total", all.length());
            out.put("replyCount", replyCount);
            out.put("items", all);
            return out;
        } catch (Throwable error) {
            try {
                JSONObject out = new JSONObject();
                out.put("ok", false);
                out.put("items", all);
                return out;
            } catch (Throwable ignored) {
                return emptyComments(false);
            }
        }
    }

    private String downloadAvatarAsset(Task task, String urlString, File dir, AtomicBoolean abort) {
        if (urlString == null || urlString.trim().isEmpty()) return "";
        String url = urlString.trim();
        if (url.startsWith("//")) url = "https:" + url;
        else if (url.startsWith("http://")) url = "https://" + url.substring(7);
        File avatars = new File(new File(dir, "snapshot"), "avatars");
        if (!avatars.exists() && !avatars.mkdirs()) return "";
        File target = new File(avatars, assetKey(url) + avatarExtension(url));
        if (target.exists() && target.length() > 0L) return Uri.fromFile(target).toString();
        File tmp = new File(avatars, target.getName() + ".tmp");
        for (int attempt = 0; attempt < 2; attempt += 1) {
            if (isStopped(task, abort)) return "";
            Response response = null;
            try {
                Request request = new Request.Builder().url(url).get()
                    .header("User-Agent", MediaProxy.MEDIA_UA)
                    .header("Referer", "https://www.bilibili.com/")
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    .build();
                response = http.newCall(request).execute();
                if (response.code() != 200) throw new IOException("HTTP " + response.code());
                ResponseBody body = response.body();
                if (body == null) throw new IOException("empty body");
                long total = 0L;
                try (InputStream input = body.byteStream();
                     FileOutputStream fos = new FileOutputStream(tmp);
                     BufferedOutputStream output = new BufferedOutputStream(fos, 16384)) {
                    byte[] buffer = new byte[16384];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        total += read;
                        if (total > 16L * 1024L * 1024L) throw new IOException("头像过大");
                        if (isStopped(task, abort)) throw new IOException("cancelled");
                        output.write(buffer, 0, read);
                    }
                    output.flush();
                }
                if (total <= 0L) throw new IOException("头像为空");
                if (target.exists()) target.delete();
                if (!tmp.renameTo(target)) throw new IOException("无法保存头像");
                return Uri.fromFile(target).toString();
            } catch (Throwable error) {
                try { tmp.delete(); } catch (Throwable ignored) {}
            } finally {
                if (response != null) response.close();
            }
            if (isStopped(task, abort)) return "";
        }
        return "";
    }

    private static String avatarExtension(String url) {
        String path = url;
        int query = path.indexOf('?');
        if (query >= 0) path = path.substring(0, query);
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return ".png";
        if (lower.endsWith(".webp")) return ".webp";
        if (lower.endsWith(".gif")) return ".gif";
        return ".jpg";
    }

    private static String assetKey(String url) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] bytes = digest.digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(bytes.length * 2);
            for (byte value : bytes) out.append(String.format(Locale.US, "%02x", value & 0xff));
            return out.toString();
        } catch (Throwable ignored) {
            return Integer.toHexString(url.hashCode());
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
            String range = response.header("Content-Range");
            ResponseBody probeBody = response.body();
            long contentLength = probeBody == null ? -1L : probeBody.contentLength();
            android.util.Log.i(TAG, "probe resp host=" + hostOf(urlString) + " code=" + code
                + " contentRange=" + range + " contentLength=" + contentLength);
            if ((code == 206 || code == 416) && range != null) {
                int slash = range.lastIndexOf('/');
                if (slash >= 0) {
                    String tail = range.substring(slash + 1).trim();
                    if (!tail.isEmpty() && !"*".equals(tail)) {
                        try {
                            long total = Long.parseLong(tail);
                            if (total > 0L) return total;
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            if (code == 200) {
                if (contentLength > 0L) return contentLength;
            }
            // A 206 without Content-Range only describes the 1-byte probe body,
            // never use it as the file total. Never guess; fall through to HEAD.
        } catch (Throwable ignored) {
        } finally {
            if (response != null) response.close();
        }
        return probeSizeHead(urlString);
    }

    private long probeSizeHead(String urlString) {
        Response response = null;
        try {
            Request request = mediaRequest(urlString).head().build();
            response = http.newCall(request).execute();
            ResponseBody body = response.body();
            long length = body == null ? -1L : body.contentLength();
            android.util.Log.i(TAG, "probe head host=" + hostOf(urlString) + " code=" + response.code()
                + " contentLength=" + length + " contentRange=" + response.header("Content-Range"));
            if (!response.isSuccessful()) return 0L;
            return Math.max(0L, length);
        } catch (Throwable ignored) {
            return 0L;
        } finally {
            if (response != null) response.close();
        }
    }

    private void downloadAsset(Task task, String urlString, File target, AtomicBoolean abort) {
        if (urlString == null || urlString.isEmpty() || isStopped(task, abort)) return;
        if (target.exists() && target.length() > 0L) return;
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        Response response = null;
        try {
            Request request = mediaRequest(urlString).build();
            response = http.newCall(request).execute();
            if (response.code() != 200) return;
            ResponseBody body = response.body();
            if (body == null) return;
            try (InputStream input = body.byteStream();
                 FileOutputStream fos = new FileOutputStream(tmp);
                 BufferedOutputStream output = new BufferedOutputStream(fos, 16384)) {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (isStopped(task, abort)) throw new IOException("cancelled");
                    output.write(buffer, 0, read);
                }
                output.flush();
            }
            if (tmp.length() <= 0L) return;
            if (target.exists()) target.delete();
            tmp.renameTo(target);
        } catch (Throwable ignored) {
        } finally {
            if (response != null) response.close();
            if (tmp.exists()) tmp.delete();
        }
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

    File taskDirectory(Task task) {
        return taskDir(task);
    }

    /** Repair sizes for tasks that were saved before size fields existed, or if probing failed. */
    void refreshTaskSize(Task task) {
        if (task == null) return;
        if (task.isDone() && task.sizeVerified) return;
        File dir = taskDir(task);
        long media = fileSize(new File(dir, "video.m4s")) + fileSize(new File(dir, "audio.m4s"))
            + partsSize(new File(dir, "video.m4s.parts")) + partsSize(new File(dir, "audio.m4s.parts"));
        if (task.isDone()) {
            long all = dirSize(dir);
            if (all > 0L) {
                task.bytes = all;
                task.totalBytes = all;
            } else if (media > 0L) {
                task.bytes = media;
                task.totalBytes = media;
            }
            task.sizeVerified = true;
        } else if (media > 0L) {
            task.bytes = Math.max(task.bytes, media);
            if (task.totalBytes <= 0L) task.totalBytes = media;
        }
    }

    private static long fileSize(File f) {
        return f != null && f.exists() ? f.length() : 0L;
    }

    private static long partsSize(File partsDir) {
        if (partsDir == null || !partsDir.isDirectory()) return 0L;
        long total = 0L;
        File[] files = partsDir.listFiles();
        if (files == null) return 0L;
        for (File file : files) {
            if (file != null && file.isFile() && file.getName().endsWith(".part")) total += file.length();
        }
        return total;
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
                    android.util.Log.i(TAG, "index load id=" + t.id + " status=" + t.status
                        + " bytes=" + t.bytes + " totalBytes=" + t.totalBytes + " dir=" + t.dirName);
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
