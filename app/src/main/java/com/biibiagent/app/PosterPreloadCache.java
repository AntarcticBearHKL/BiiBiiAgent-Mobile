package com.biibiagent.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small in-memory cache of 16:9 poster bitmaps. Cards warm it as they bind so
 * opening a video can show its cover on the very first frame, without waiting
 * for a fresh Glide request.
 */
final class PosterPreloadCache {
    private static final int WIDTH = 720;
    private static final int HEIGHT = 405;
    private static final int MAX_BYTES = 24 * 1024 * 1024;
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(MAX_BYTES) {
        @Override // android.util.LruCache
        protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : value.getByteCount();
        }
    };
    private static final Set<String> LOADING = ConcurrentHashMap.newKeySet();

    private PosterPreloadCache() {
    }

    static Bitmap get(String url) {
        if (url == null || url.isEmpty()) {
            return null;
        }
        Bitmap bitmap = CACHE.get(url);
        return (bitmap == null || bitmap.isRecycled()) ? null : bitmap;
    }

    static void preload(Context context, String url) {
        if (context == null || url == null || url.isEmpty() || get(url) != null || !LOADING.add(url)) {
            return;
        }
        final Context app = context.getApplicationContext();
        final String key = url;
        try {
            Glide.with(app).asBitmap().load(url).override(WIDTH, HEIGHT).centerCrop()
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .into(new CustomTarget<Bitmap>(WIDTH, HEIGHT) {
                        @Override // com.bumptech.glide.request.target.Target
                        public void onResourceReady(Bitmap resource, Transition<? super Bitmap> transition) {
                            try {
                                if (resource != null && !resource.isRecycled()) {
                                    Bitmap copy = resource.copy(Bitmap.Config.ARGB_8888, false);
                                    if (copy != null) {
                                        CACHE.put(key, copy);
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                            LOADING.remove(key);
                            try {
                                Glide.with(app).clear(this);
                            } catch (Throwable ignored) {
                            }
                        }

                        @Override // com.bumptech.glide.request.target.Target
                        public void onLoadCleared(Drawable placeholder) {
                        }

                        @Override // com.bumptech.glide.request.target.Target
                        public void onLoadFailed(Drawable errorDrawable) {
                            LOADING.remove(key);
                        }
                    });
        } catch (Throwable ignored) {
            LOADING.remove(url);
        }
    }
}
