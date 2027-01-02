package com.biibiagent.app;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Reads the point-in-time snapshots saved with offline downloads so player tabs work offline. */
final class OfflineSnapshot {
    private static Context app;

    private OfflineSnapshot() {
    }

    static void init(Context context) {
        if (context != null && app == null) app = context.getApplicationContext();
    }

    private static JSONObject read(File dir, String name) {
        if (dir == null) return null;
        File file = new File(new File(dir, "snapshot"), name);
        if (!file.exists() || file.length() <= 0L) return null;
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
            return new JSONObject(new String(data, 0, off, StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static VideoDownloadManager.Task findCid(long cid) {
        VideoDownloadManager mgr = VideoDownloadManager.get();
        if (mgr == null || cid <= 0L) return null;
        List<VideoDownloadManager.Task> tasks = mgr.tasks();
        for (int i = 0; i < tasks.size(); i += 1) {
            VideoDownloadManager.Task t = tasks.get(i);
            if (t.cid == cid && t.isDone()) return t;
        }
        return null;
    }

    private static VideoDownloadManager.Task findBvid(String bvid) {
        VideoDownloadManager mgr = VideoDownloadManager.get();
        if (mgr == null || bvid == null || bvid.isEmpty()) return null;
        List<VideoDownloadManager.Task> tasks = mgr.tasks();
        for (int i = 0; i < tasks.size(); i += 1) {
            VideoDownloadManager.Task t = tasks.get(i);
            if (bvid.equals(t.bvid) && t.isDone()) return t;
        }
        return null;
    }

    private static VideoDownloadManager.Task findAid(long aid) {
        VideoDownloadManager mgr = VideoDownloadManager.get();
        if (mgr == null || aid <= 0L) return null;
        List<VideoDownloadManager.Task> tasks = mgr.tasks();
        for (int i = 0; i < tasks.size(); i += 1) {
            VideoDownloadManager.Task t = tasks.get(i);
            if (t.aid == aid && t.isDone()) return t;
        }
        return null;
    }

    /** Build a local DASH play payload pointing at the downloaded video/audio files. */
    static JSONObject localPlay(String offlineDir) {
        if (offlineDir == null || offlineDir.isEmpty()) return null;
        File dir = new File(offlineDir);
        JSONObject play = read(dir, "play.json");
        if (play == null || play.optString("videoInit", "").isEmpty() || play.optString("videoIndex", "").isEmpty()) {
            return null;
        }
        String videoUrl = OfflineLocalServer.urlFor(new File(dir, "video.m4s"));
        if (videoUrl.isEmpty()) return null;
        try {
            JSONObject out = new JSONObject(play.toString());
            out.put("ok", true);
            out.put("url", videoUrl);
            out.put("remote", videoUrl);
            out.put("backup", videoUrl);
            File audio = new File(dir, "audio.m4s");
            String audioUrl = audio.exists() && play.optString("audioInit", "").length() > 0
                ? OfflineLocalServer.urlFor(audio) : "";
            if (!audioUrl.isEmpty()) {
                out.put("audio", audioUrl);
                out.put("audioBackup", audioUrl);
            } else {
                out.remove("audio");
                out.remove("audioBackup");
                out.remove("audioInit");
                out.remove("audioIndex");
            }
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static JSONObject danmaku(long cid) {
        VideoDownloadManager.Task task = findCid(cid);
        if (task == null) return null;
        JSONObject snap = read(VideoDownloadManager.get().taskDirectory(task), "danmaku.json");
        return snap != null && snap.optBoolean("ok", false) ? snap : null;
    }

    static JSONObject videoInfo(BiliExtras extras, String bvid) {
        VideoDownloadManager.Task task = findBvid(bvid);
        if (task != null) {
            JSONObject snap = read(VideoDownloadManager.get().taskDirectory(task), "detail.json");
            if (snap != null && snap.optBoolean("ok", false)) return snap;
        }
        return extras == null ? null : extras.videoInfo(bvid);
    }

    static JSONObject related(BiliExtras extras, String bvid) {
        VideoDownloadManager.Task task = findBvid(bvid);
        if (task != null) {
            JSONObject snap = read(VideoDownloadManager.get().taskDirectory(task), "related.json");
            if (snap != null && snap.optBoolean("ok", false)) return snap;
        }
        return extras == null ? null : extras.related(bvid);
    }

    static JSONObject comments(long aid, int page, int sort, int commentType) {
        VideoDownloadManager mgr = VideoDownloadManager.get();
        if (mgr == null) return null;
        VideoDownloadManager.Task task = findAid(aid);
        if (task == null) return null;
        if (page > 1) {
            JSONObject empty = new JSONObject();
            try {
                empty.put("ok", true);
                empty.put("items", new JSONArray());
                empty.put("count", 0);
                empty.put("page", page);
                empty.put("hasMore", false);
            } catch (Throwable ignored) {
            }
            return empty;
        }
        JSONObject snap = read(mgr.taskDirectory(task), "comments.json");
        if (snap == null || !snap.optBoolean("ok", false)) return null;
        try {
            JSONArray items = snap.optJSONArray("items");
            if (items == null) items = new JSONArray();
            JSONObject out = new JSONObject();
            out.put("ok", true);
            out.put("items", items);
            out.put("count", items.length());
            out.put("page", 1);
            out.put("hasMore", false);
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static JSONObject commentsReplies(long aid, long root, int page, int commentType) {
        VideoDownloadManager mgr = VideoDownloadManager.get();
        if (mgr == null) return null;
        VideoDownloadManager.Task task = findAid(aid);
        if (task == null) return null;
        JSONObject snap = read(mgr.taskDirectory(task), "comments.json");
        if (snap == null || !snap.optBoolean("ok", false)) return null;
        JSONArray items = snap.optJSONArray("items");
        JSONArray replies = new JSONArray();
        if (items != null && page <= 1) {
            for (int i = 0; i < items.length(); i += 1) {
                JSONObject row = items.optJSONObject(i);
                if (row != null && row.optLong("rpid", 0L) == root) {
                    JSONArray r = row.optJSONArray("repliesSnapshot");
                    if (r != null) replies = r;
                    break;
                }
            }
        }
        try {
            JSONObject out = new JSONObject();
            out.put("ok", true);
            out.put("items", replies);
            out.put("count", replies.length());
            out.put("page", Math.max(1, page));
            out.put("hasMore", false);
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
