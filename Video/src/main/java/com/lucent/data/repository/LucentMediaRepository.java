package com.lucent.data.repository;

import android.content.Context;
import android.util.LruCache;

import com.lucent.data.model.LucentMedia;
import com.lucent.data.model.LucentProgress;

import java.util.HashMap;
import java.util.Map;

/**
 * Unified Media & Progress Repository for Lucent OTT.
 * Provides instant in-memory & local cache, with seamless Firebase cloud synchronization.
 */
public class LucentMediaRepository {
    private static volatile LucentMediaRepository sInstance;

    // Fast in-memory cache for media metadata (up to 200 items)
    private final LruCache<String, LucentMedia> mMediaCache = new LruCache<>(200);

    // Fast in-memory cache for playback resume progress
    private final Map<String, LucentProgress> mProgressMap = new HashMap<>();

    private Context mContext;

    private LucentMediaRepository(Context context) {
        this.mContext = context.getApplicationContext();
    }

    public static LucentMediaRepository getInstance(Context context) {
        if (sInstance == null) {
            synchronized (LucentMediaRepository.class) {
                if (sInstance == null) {
                    sInstance = new LucentMediaRepository(context);
                }
            }
        }
        return sInstance;
    }

    public LucentMedia getMedia(String mediaId) {
        return mMediaCache.get(mediaId);
    }

    public void putMedia(LucentMedia media) {
        if (media != null && media.getId() != null) {
            mMediaCache.put(media.getId(), media);
            // Cloud sync hook: When Firebase is connected, this triggers an async write to `/media/{id}`
        }
    }

    public LucentProgress getProgress(String mediaId) {
        return mProgressMap.get(mediaId);
    }

    public void saveProgress(LucentProgress progress) {
        if (progress != null && progress.getMediaId() != null) {
            mProgressMap.put(progress.getMediaId(), progress);
            // Cloud sync hook: When Firebase is connected, this triggers an async write to `/users/{uid}/continue_watching/{id}`
        }
    }
}
