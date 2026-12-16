package com.archos.mediacenter.video.browser;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.archos.mediacenter.video.browser.adapters.object.Collection;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.profile.LucentProfile;
import com.archos.mediacenter.video.profile.LucentProfileManager;

import java.util.HashSet;
import java.util.Set;

public class LucentFavoritesManager {
    private static volatile LucentFavoritesManager sInstance;
    private static final String PREF_NAME = "lucent_favorites_prefs";
    private final java.util.concurrent.ConcurrentHashMap<String, Set<String>> mCache = new java.util.concurrent.ConcurrentHashMap<>();

    public static LucentFavoritesManager getInstance() {
        if (sInstance == null) {
            synchronized (LucentFavoritesManager.class) {
                if (sInstance == null) {
                    sInstance = new LucentFavoritesManager();
                }
            }
        }
        return sInstance;
    }

    private String getPrefKey(Context context) {
        String profileId = "default";
        if (context != null) {
            try {
                LucentProfile p = LucentProfileManager.getInstance(context).getActiveProfile();
                if (p != null && p.id != null) {
                    profileId = p.id;
                }
            } catch (Exception ignored) {}
        }
        return "fav_keys_" + profileId;
    }

    private Set<String> getFavoritesSet(Context context) {
        if (context == null) return new HashSet<>();
        String prefKey = getPrefKey(context);
        Set<String> cached = mCache.get(prefKey);
        if (cached != null) return cached;
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        Set<String> set = prefs.getStringSet(prefKey, null);
        Set<String> result = set != null ? new HashSet<>(set) : new HashSet<>();
        mCache.put(prefKey, result);
        return result;
    }

    public String getItemKey(Object item) {
        if (item == null) return null;
        if (item instanceof Episode ep) {
            return "video:" + ep.getId();
        } else if (item instanceof Movie m) {
            return "video:" + m.getId();
        } else if (item instanceof Video v) {
            return "video:" + v.getId();
        } else if (item instanceof Tvshow s) {
            return "tvshow:" + s.getTvshowId();
        } else if (item instanceof Collection c) {
            return "collection:" + c.getCollectionId();
        }
        return null;
    }

    public boolean isFavorite(Context context, Object item) {
        String key = getItemKey(item);
        if (key == null || context == null) return false;
        return getFavoritesSet(context).contains(key);
    }

    public boolean toggleFavorite(Context context, Object item) {
        String key = getItemKey(item);
        if (key == null || context == null) return false;
        String prefKey = getPrefKey(context);
        Set<String> current = getFavoritesSet(context);
        Set<String> updated = new HashSet<>(current);
        boolean nowFavorite;
        if (updated.contains(key)) {
            updated.remove(key);
            nowFavorite = false;
        } else {
            updated.add(key);
            nowFavorite = true;
        }
        mCache.put(prefKey, updated);
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putStringSet(prefKey, updated).apply();
        return nowFavorite;
    }

    public boolean isShowFavorite(Context context, long showId) {
        if (showId <= 0 || context == null) return false;
        return getFavoritesSet(context).contains("tvshow:" + showId);
    }

    public boolean toggleShowFavorite(Context context, long showId) {
        if (showId <= 0 || context == null) return false;
        String prefKey = getPrefKey(context);
        Set<String> current = getFavoritesSet(context);
        Set<String> updated = new HashSet<>(current);
        boolean nowFavorite;
        String key = "tvshow:" + showId;
        if (updated.contains(key)) {
            updated.remove(key);
            nowFavorite = false;
        } else {
            updated.add(key);
            nowFavorite = true;
        }
        mCache.put(prefKey, updated);
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putStringSet(prefKey, updated).apply();
        return nowFavorite;
    }

    public Set<String> getAllFavorites(Context context) {
        return new HashSet<>(getFavoritesSet(context));
    }

    public boolean hasFavorites(Context context) {
        return !getFavoritesSet(context).isEmpty();
    }
}
