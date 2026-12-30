package com.archos.mediacenter.video.utils;

import com.archos.mediacenter.video.sync.TmdbCatalogClient;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * High-speed persistent & memory cache for TMDB textless hero artwork, logos,
 * and ambient theme colors.
 * Fully optimized with OMDb 6-pillar rate-limiting architecture (Read-through,
 * smart TTL, in-flight coalescing, quota guardrail).
 */
public class LucentArtworkCache {
    private static final String PREF_NAME = "lucent_artwork_cache";
    private static final Map<String, String> sMemoryCache = new ConcurrentHashMap<>();
    private static final Map<String, Integer> sColorCache = new ConcurrentHashMap<>();
    private static final Map<String, CriticRatings> sRatingsMemoryCache = new ConcurrentHashMap<>();

    // MDBList Quota & Optimization constants
    private static final String MDBLIST_API_KEY = "38o068t84nl91sfy7rclr29tu";
    private static final String MDBLIST_BASE_URL = "https://mdblist.com/api/";
    public static final String TMDB_BASE_URL = "https://image.tmdb.org/t/p/";
    private static final String PREF_MDB_QUOTA_DAY = "mdblist_quota_day";
    private static final String PREF_MDB_QUOTA_COUNT = "mdblist_quota_count";
    private static final int MDB_DAILY_SOFT_LIMIT = 900; // Guardrail buffer (1,000 max/day)

    private static final ConcurrentHashMap<String, Future<CriticRatings>> sInFlightMdb = new ConcurrentHashMap<>();
    private static final ExecutorService sMdbExecutor = Executors.newFixedThreadPool(2);

    private static SharedPreferences getPrefs(Context context) {
        if (context == null)
            return null;
        return context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Strips "https://image.tmdb.org/t/p/{size}" prefix to save just the unique
     * relative path (e.g. "/xyz.jpg").
     * Keeps local (file://, content://) and non-TMDB URLs intact.
     */
    public static String normalizeArtworkPath(String url) {
        if (url == null || url.isEmpty())
            return null;
        if (url.startsWith(TMDB_BASE_URL)) {
            int slashIdx = url.indexOf('/', TMDB_BASE_URL.length());
            if (slashIdx != -1) {
                return url.substring(slashIdx);
            }
        }
        return url;
    }

    /**
     * Resolves a relative TMDB path (e.g. "/xyz.jpg") with target size (e.g.
     * "original", "w500", "w185").
     * If already a full URL or local URI, returns as is.
     */
    public static String resolveArtworkUrl(String pathOrUrl, String targetSize) {
        if (pathOrUrl == null || pathOrUrl.isEmpty())
            return null;
        if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://") ||
                pathOrUrl.startsWith("file://") || pathOrUrl.startsWith("content://")) {
            return pathOrUrl;
        }
        String clean = pathOrUrl.startsWith("/") ? pathOrUrl : ("/" + pathOrUrl);
        String size = (targetSize != null && !targetSize.isEmpty()) ? targetSize : "original";
        return TMDB_BASE_URL + size + clean;
    }

    public static String normType(String type) {
        if (type == null)
            return "movie";
        if ("show".equalsIgnoreCase(type) || "tvshow".equalsIgnoreCase(type) || "tv_shows".equalsIgnoreCase(type)
                || "series".equalsIgnoreCase(type) || "tv_show".equalsIgnoreCase(type)) {
            return "tv";
        }
        return type.toLowerCase(Locale.ROOT);
    }

    public static boolean hasUserCustomPoster(Context context, String type, long onlineId, boolean isMobilePortrait) {
        if (onlineId <= 0)
            return false;
        type = normType(type);
        String customKey = "custom_hero_" + type + "_" + onlineId + "_" + (isMobilePortrait ? "p" : "b");
        if (sMemoryCache.containsKey(customKey))
            return true;
        SharedPreferences prefs = getPrefs(context);
        return prefs != null && prefs.contains(customKey);
    }

    public static String getUserCustomPoster(Context context, String type, long onlineId, boolean isMobilePortrait) {
        if (onlineId <= 0)
            return null;
        type = normType(type);
        String customKey = "custom_hero_" + type + "_" + onlineId + "_" + (isMobilePortrait ? "p" : "b");
        String cached = sMemoryCache.get(customKey);
        if (cached == null) {
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null && prefs.contains(customKey)) {
                cached = prefs.getString(customKey, null);
                if (cached != null) {
                    sMemoryCache.put(customKey, cached);
                }
            }
        }
        return resolveArtworkUrl(cached, isMobilePortrait ? "w780" : "w1280");
    }

    public static void setUserCustomPosterLocally(Context context, String type, long onlineId, boolean isMobilePortrait,
            String url) {
        if (onlineId <= 0 || url == null || url.isEmpty())
            return;
        type = normType(type);
        String normalized = normalizeArtworkPath(url);
        String customKey = "custom_hero_" + type + "_" + onlineId + "_" + (isMobilePortrait ? "p" : "b");

        sMemoryCache.put(customKey, normalized);

        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit()
                    .putString(customKey, normalized)
                    .apply();
        }
    }

    public static void setUserCustomPoster(Context context, String type, long onlineId, boolean isMobilePortrait,
            String url) {
        setUserCustomPosterLocally(context, type, onlineId, isMobilePortrait, url);

        // Also push to active user/profile cloud storage for seamless multi-device
        // synchronization
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(context)
                    .pushUserCustomPoster(type, onlineId, isMobilePortrait, url);
        } catch (Throwable ignored) {
        }
    }

    public static void clearUserCustomPosterLocally(Context context, String type, long onlineId,
            boolean isMobilePortrait) {
        if (onlineId <= 0)
            return;
        type = normType(type);
        String customKey = "custom_hero_" + type + "_" + onlineId + "_" + (isMobilePortrait ? "p" : "b");
        sMemoryCache.remove(customKey);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().remove(customKey).apply();
        }
    }

    public static void clearUserCustomPoster(Context context, String type, long onlineId, boolean isMobilePortrait) {
        clearUserCustomPosterLocally(context, type, onlineId, isMobilePortrait);
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(context)
                    .deleteUserCustomPoster(type, onlineId, isMobilePortrait);
        } catch (Throwable ignored) {
        }
    }

    public static String getUserCustomThumbnail(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return null;
        type = normType(type);
        String thumbKey = "custom_thumb_" + type + "_" + onlineId;
        String cached = sMemoryCache.get(thumbKey);
        if (cached == null) {
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null && prefs.contains(thumbKey)) {
                cached = prefs.getString(thumbKey, null);
                if (cached != null) {
                    sMemoryCache.put(thumbKey, cached);
                }
            }
        }
        return resolveArtworkUrl(cached, "w500");
    }

    public static android.net.Uri resolveThumbnailUri(Context context, String type, long onlineId,
            android.net.Uri fallbackUri) {
        if (context != null && onlineId > 0) {
            String customThumb = getUserCustomThumbnail(context, type, onlineId);
            if (customThumb != null && !customThumb.isEmpty()) {
                return android.net.Uri.parse(customThumb);
            }
        }
        return fallbackUri;
    }

    public static void setUserCustomThumbnailLocally(Context context, String type, long onlineId, String url) {
        if (onlineId <= 0 || url == null || url.isEmpty())
            return;
        type = normType(type);
        String normalized = normalizeArtworkPath(url);
        String thumbKey = "custom_thumb_" + type + "_" + onlineId;
        sMemoryCache.put(thumbKey, normalized);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(thumbKey, normalized).apply();
        }
        if ("collection".equals(type)) {
            setCollectionThumbnail(context, onlineId, resolveArtworkUrl(normalized, "w500"));
        }
    }

    public static void setUserCustomThumbnail(Context context, String type, long onlineId, String url) {
        setUserCustomThumbnailLocally(context, type, onlineId, url);
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(context)
                    .pushUserCustomThumbnail(type, onlineId, url);
        } catch (Throwable ignored) {
        }
    }

    public static void clearUserCustomThumbnailLocally(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return;
        type = normType(type);
        String thumbKey = "custom_thumb_" + type + "_" + onlineId;
        sMemoryCache.remove(thumbKey);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            SharedPreferences.Editor ed = prefs.edit().remove(thumbKey);
            if ("collection".equals(type)) {
                String collKey = "coll_thumb_" + onlineId;
                sMemoryCache.remove(collKey);
                ed.remove(collKey);
            }
            ed.apply();
        }
    }

    public static void clearUserCustomThumbnail(Context context, String type, long onlineId) {
        clearUserCustomThumbnailLocally(context, type, onlineId);
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(context)
                    .deleteUserCustomThumbnail(type, onlineId);
        } catch (Throwable ignored) {
        }
    }

    public static String getHeroUrl(Context context, String type, long onlineId, boolean isMobilePortrait) {
        if (onlineId <= 0)
            return null;
        type = normType(type);

        // 1. Strictly prioritize User's chosen custom preference
        String customKey = "custom_hero_" + type + "_" + onlineId + "_" + (isMobilePortrait ? "p" : "b");
        String customVal = sMemoryCache.get(customKey);
        if (customVal == null) {
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null && prefs.contains(customKey)) {
                customVal = prefs.getString(customKey, null);
                if (customVal != null) {
                    sMemoryCache.put(customKey, customVal);
                }
            }
        }
        if (customVal != null && !customVal.isEmpty()) {
            return resolveArtworkUrl(customVal, isMobilePortrait ? "w780" : "w1280");
        }

        // 2. Fall back to standard scraper/movie database artwork
        String key = "hero_" + type + "_" + onlineId + "_" + (isMobilePortrait ? "p" : "b");
        String cached = sMemoryCache.get(key);
        if (cached == null) {
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null && prefs.contains(key)) {
                cached = prefs.getString(key, null);
                if (cached != null) {
                    sMemoryCache.put(key, cached);
                }
            }
        }
        return resolveArtworkUrl(cached, isMobilePortrait ? "w780" : "w1280");
    }

    public static void setHeroUrl(Context context, String type, long onlineId, boolean isMobilePortrait, String url) {
        if (onlineId <= 0 || url == null || url.isEmpty())
            return;
        type = normType(type);
        // If user already chose a custom preference, protect it! NEVER overwrite user
        // preference with scraper data
        if (hasUserCustomPoster(context, type, onlineId, isMobilePortrait)) {
            return;
        }
        String normalized = normalizeArtworkPath(url);
        String key = "hero_" + type + "_" + onlineId + "_" + (isMobilePortrait ? "p" : "b");
        sMemoryCache.put(key, normalized);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(key, normalized).apply();
        }
    }

    public static boolean hasUserCustomLogo(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return false;
        type = normType(type);
        String customKey = "custom_logo_" + type + "_" + onlineId;
        if (sMemoryCache.containsKey(customKey))
            return true;
        SharedPreferences prefs = getPrefs(context);
        return prefs != null && prefs.contains(customKey);
    }

    public static String getLogoUrl(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return null;
        type = normType(type);
        String customKey = "custom_logo_" + type + "_" + onlineId;
        String cached = sMemoryCache.get(customKey);
        if (cached == null) {
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null && prefs.contains(customKey)) {
                cached = prefs.getString(customKey, null);
                if (cached != null) {
                    sMemoryCache.put(customKey, cached);
                }
            }
        }
        if (cached != null) {
            return resolveArtworkUrl(cached, "w500");
        }
        String key = "logo_" + type + "_" + onlineId;
        cached = sMemoryCache.get(key);
        if (cached == null) {
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null && prefs.contains(key)) {
                cached = prefs.getString(key, null);
                if (cached != null) {
                    sMemoryCache.put(key, cached);
                }
            }
        }
        return resolveArtworkUrl(cached, "w500");
    }

    public static void setLogoUrl(Context context, String type, long onlineId, String url) {
        if (onlineId <= 0 || url == null || url.isEmpty())
            return;
        type = normType(type);
        String normalized = normalizeArtworkPath(url);
        String key = "logo_" + type + "_" + onlineId;
        sMemoryCache.put(key, normalized);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(key, normalized).apply();
        }
    }

    public static void setUserCustomLogoLocally(Context context, String type, long onlineId, String url) {
        if (onlineId <= 0 || url == null || url.isEmpty())
            return;
        type = normType(type);
        String normalized = normalizeArtworkPath(url);
        String customKey = "custom_logo_" + type + "_" + onlineId;
        sMemoryCache.put(customKey, normalized);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit()
                    .putString(customKey, normalized)
                    .apply();
        }
    }

    public static void setUserCustomLogo(Context context, String type, long onlineId, String url) {
        setUserCustomLogoLocally(context, type, onlineId, url);
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(context)
                    .pushUserCustomLogo(type, onlineId, url);
        } catch (Throwable ignored) {
        }
    }

    public static void clearUserCustomLogoLocally(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return;
        type = normType(type);
        String customKey = "custom_logo_" + type + "_" + onlineId;
        sMemoryCache.remove(customKey);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().remove(customKey).apply();
        }
    }

    public static void clearUserCustomLogo(Context context, String type, long onlineId) {
        clearUserCustomLogoLocally(context, type, onlineId);
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(context)
                    .deleteUserCustomLogo(type, onlineId);
        } catch (Throwable ignored) {
        }
    }

    public interface OnLogoLoadedListener {
        void onLoaded(String logoUrl);
    }

    public static void fetchLogoAsync(Context context, String type, long onlineId, OnLogoLoadedListener listener) {
        if (context == null || onlineId <= 0 || type == null) {
            if (listener != null)
                listener.onLoaded(null);
            return;
        }
        final String resolvedType = normType(type);
        String cached = getLogoUrl(context, resolvedType, onlineId);
        if (cached != null) {
            if (listener != null)
                listener.onLoaded(cached);
            return;
        }
        new Thread(() -> {
            String logoUrl = null;
            try {
                String urlStr = "https://api.themoviedb.org/3/" + resolvedType + "/" + onlineId
                        + "/images?api_key=051012651ba326cf5b1e2f482342eaa2&include_image_language=en,null";
                JSONObject json = com.archos.mediacenter.video.sync.TmdbCatalogClient.fetchJson(urlStr);
                if (json != null && json.has("logos")) {
                    JSONArray logos = json.getJSONArray("logos");
                    String bestLogoPath = null;
                    for (int i = 0; i < logos.length(); i++) {
                        JSONObject logoObj = logos.getJSONObject(i);
                        String lang = logoObj.optString("iso_639_1", "");
                        String path = logoObj.optString("file_path", "");
                        if (!path.isEmpty()) {
                            if ("en".equalsIgnoreCase(lang)) {
                                bestLogoPath = path;
                                break;
                            } else if (bestLogoPath == null) {
                                bestLogoPath = path;
                            }
                        }
                    }
                    if (bestLogoPath != null) {
                        logoUrl = resolveArtworkUrl(bestLogoPath, "w500");
                        setLogoUrl(context, resolvedType, onlineId, logoUrl);
                    }
                }
            } catch (Throwable ignored) {
            }
            final String finalLogo = logoUrl;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (listener != null)
                    listener.onLoaded(finalLogo);
            });
        }).start();
    }

    public static int getThemeColor(Context context, String type, long onlineId) {
        if (onlineId <= 0 || context == null)
            return 0;
        type = normType(type);
        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        String key = "color_" + (isDark ? "dark_" : "light_") + type + "_" + onlineId;
        Integer cached = sColorCache.get(key);
        if (cached != null)
            return cached;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            int color = prefs.getInt(key, 0);
            sColorCache.put(key, color);
            return color;
        }
        return 0;
    }

    public static void setThemeColor(Context context, String type, long onlineId, int color) {
        if (onlineId <= 0 || color == 0 || context == null)
            return;
        type = normType(type);
        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        String key = "color_" + (isDark ? "dark_" : "light_") + type + "_" + onlineId;
        sColorCache.put(key, color);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(key, color).apply();
        }
    }

    public static String getContentRating(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return null;
        type = normType(type);
        String key = "cert_" + type + "_" + onlineId;
        String cached = sMemoryCache.get(key);
        if (cached != null)
            return cached;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            cached = prefs.getString(key, null);
            if (cached != null)
                sMemoryCache.put(key, cached);
            return cached;
        }
        return null;
    }

    public static void setContentRating(Context context, String type, long onlineId, String cert) {
        if (onlineId <= 0 || cert == null)
            return;
        type = normType(type);
        String key = "cert_" + type + "_" + onlineId;
        sMemoryCache.put(key, cert);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(key, cert).apply();
        }
    }

    public static float getTmdbRating(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return 0f;
        type = normType(type);
        String key = "tmdb_rating_" + type + "_" + onlineId;
        String cached = sMemoryCache.get(key);
        if (cached != null) {
            try {
                return Float.parseFloat(cached);
            } catch (Exception ignored) {
            }
        }
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            float val = prefs.getFloat(key, 0f);
            sMemoryCache.put(key, String.valueOf(val));
            return val;
        }
        return 0f;
    }

    public static void setTmdbRating(Context context, String type, long onlineId, float rating) {
        if (onlineId <= 0 || rating <= 0f)
            return;
        type = normType(type);
        String key = "tmdb_rating_" + type + "_" + onlineId;
        sMemoryCache.put(key, String.valueOf(rating));
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putFloat(key, rating).apply();
        }
    }

    public static long getSeriesTotalDuration(Context context, long showOnlineId) {
        if (showOnlineId <= 0)
            return 0;
        String key = "series_dur_" + showOnlineId;
        String cached = sMemoryCache.get(key);
        if (cached != null) {
            try {
                return Long.parseLong(cached);
            } catch (Exception ignored) {
            }
        }
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            long val = prefs.getLong(key, 0);
            sMemoryCache.put(key, String.valueOf(val));
            return val;
        }
        return 0;
    }

    public static void setSeriesTotalDuration(Context context, long showOnlineId, long durationMs) {
        if (showOnlineId <= 0 || durationMs <= 0)
            return;
        String key = "series_dur_" + showOnlineId;
        sMemoryCache.put(key, String.valueOf(durationMs));
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putLong(key, durationMs).apply();
        }
    }

    public static String getCollectionThumbnail(Context context, long collectionId) {
        if (collectionId <= 0)
            return null;
        String key = "coll_thumb_" + collectionId;
        String cached = sMemoryCache.get(key);
        if (cached != null)
            return cached;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            cached = prefs.getString(key, null);
            if (cached != null) {
                sMemoryCache.put(key, cached);
                return cached;
            }
        }
        if (context != null) {
            try {
                java.util.Map<String, Object> cDoc = com.archos.mediacenter.video.sync.FirebaseSyncManager
                        .getInstance(context).getCatalogDocSync("collection_" + collectionId);
                if (cDoc != null) {
                    Object p = cDoc.get("posterPath");
                    if (p == null)
                        p = cDoc.get("poster_path");
                    if (p != null && !String.valueOf(p).trim().isEmpty()
                            && !"null".equalsIgnoreCase(String.valueOf(p))) {
                        String pStr = String.valueOf(p).trim();
                        cached = pStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + pStr) : pStr;
                        setCollectionThumbnail(context, collectionId, cached);
                        return cached;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static void setCollectionThumbnail(Context context, long collectionId, String url) {
        if (collectionId <= 0 || url == null || url.trim().isEmpty())
            return;
        String key = "coll_thumb_" + collectionId;
        sMemoryCache.put(key, url);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(key, url).apply();
        }
    }

    public static String getCollectionTitle(Context context, long collectionId) {
        if (collectionId <= 0)
            return null;
        String key = "coll_title_" + collectionId;
        String cached = sMemoryCache.get(key);
        if (cached != null)
            return cached;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            cached = prefs.getString(key, null);
            if (cached != null) {
                sMemoryCache.put(key, cached);
                return cached;
            }
        }
        if (context != null) {
            try {
                java.util.Map<String, Object> cDoc = com.archos.mediacenter.video.sync.FirebaseSyncManager
                        .getInstance(context).getCatalogDocSync("collection_" + collectionId);
                if (cDoc != null) {
                    Object n = cDoc.get("name");
                    if (n != null && !String.valueOf(n).trim().isEmpty()
                            && !"null".equalsIgnoreCase(String.valueOf(n))) {
                        cached = String.valueOf(n).trim();
                        setCollectionTitle(context, collectionId, cached);
                        return cached;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static void setCollectionTitle(Context context, long collectionId, String title) {
        if (collectionId <= 0 || title == null || title.trim().isEmpty() || "null".equalsIgnoreCase(title.trim()))
            return;
        String clean = title.trim();
        String key = "coll_title_" + collectionId;
        sMemoryCache.put(key, clean);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(key, clean).apply();
        }
    }

    public interface CollectionInfoCallback {
        void onResult(String title, String overview, String posterUrl);
    }

    public static String getCollectionOverview(Context context, long collectionId) {
        if (collectionId <= 0)
            return null;
        String key = "coll_overview_" + collectionId;
        String cached = sMemoryCache.get(key);
        if (cached != null)
            return cached;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            cached = prefs.getString(key, null);
            if (cached != null) {
                sMemoryCache.put(key, cached);
                return cached;
            }
        }
        return null;
    }

    public static void setCollectionOverview(Context context, long collectionId, String overview) {
        if (collectionId <= 0 || overview == null || overview.trim().isEmpty())
            return;
        String key = "coll_overview_" + collectionId;
        sMemoryCache.put(key, overview);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(key, overview).apply();
        }
    }

    public static void fetchCollectionInfoFromTmdb(Context context, long collectionId, CollectionInfoCallback callback) {
        if (collectionId <= 0) {
            if (callback != null) callback.onResult(null, null, null);
            return;
        }
        String cachedTitle = getCollectionTitle(context, collectionId);
        String cachedOverview = getCollectionOverview(context, collectionId);
        String cachedThumb = getCollectionThumbnail(context, collectionId);
        if (cachedTitle != null && !cachedTitle.isEmpty() && cachedOverview != null && !cachedOverview.isEmpty()) {
            if (callback != null) {
                new Handler(Looper.getMainLooper()).post(() -> callback.onResult(cachedTitle, cachedOverview, cachedThumb));
            }
            return;
        }

        sMdbExecutor.execute(() -> {
            String title = cachedTitle;
            String overview = cachedOverview;
            String posterUrl = cachedThumb;

            if (context != null) {
                try {
                    Map<String, Object> cDoc = com.archos.mediacenter.video.sync.FirebaseSyncManager
                            .getInstance(context).getCatalogDocSync("collection_" + collectionId);
                    if (cDoc != null) {
                        if (title == null || title.isEmpty()) {
                            Object n = cDoc.get("name");
                            if (n != null && !String.valueOf(n).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(n))) {
                                title = String.valueOf(n).trim();
                                setCollectionTitle(context, collectionId, title);
                            }
                        }
                        if (overview == null || overview.isEmpty()) {
                            Object ov = cDoc.get("overview");
                            if (ov != null && !String.valueOf(ov).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(ov))) {
                                overview = String.valueOf(ov).trim();
                                setCollectionOverview(context, collectionId, overview);
                            }
                        }
                        if (posterUrl == null || posterUrl.isEmpty()) {
                            Object p = cDoc.get("posterPath");
                            if (p == null) p = cDoc.get("poster_path");
                            if (p != null && !String.valueOf(p).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(p))) {
                                String pStr = String.valueOf(p).trim();
                                posterUrl = pStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + pStr) : pStr;
                                setCollectionThumbnail(context, collectionId, posterUrl);
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }

            if (title == null || title.isEmpty() || overview == null || overview.isEmpty() || posterUrl == null || posterUrl.isEmpty()) {
                try {
                    String apiKey = com.archos.mediacenter.video.sync.TmdbCatalogClient.getTmdbApiKey(context);
                    Map<String, Object> doc = com.archos.mediacenter.video.sync.TmdbCatalogClient.fetchCollectionCatalogDoc(collectionId, apiKey);
                    if (doc != null) {
                        Object n = doc.get("name");
                        if (n != null && !n.toString().trim().isEmpty() && !"null".equalsIgnoreCase(n.toString())) {
                            title = n.toString().trim();
                            setCollectionTitle(context, collectionId, title);
                        }
                        Object ov = doc.get("overview");
                        if (ov != null && !ov.toString().trim().isEmpty() && !"null".equalsIgnoreCase(ov.toString())) {
                            overview = ov.toString().trim();
                            setCollectionOverview(context, collectionId, overview);
                        }
                        Object p = doc.get("posterPath");
                        if (p != null && !p.toString().trim().isEmpty() && !"null".equalsIgnoreCase(p.toString())) {
                            String pStr = p.toString().trim();
                            posterUrl = pStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + pStr) : pStr;
                            setCollectionThumbnail(context, collectionId, posterUrl);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }

            if (context != null && (title != null || overview != null || posterUrl != null)) {
                try {
                    ContentValues collValues = new ContentValues();
                    collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.ID, collectionId);
                    if (title != null && !title.isEmpty()) {
                        collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.NAME, title);
                    }
                    if (overview != null && !overview.isEmpty()) {
                        collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.DESCRIPTION, overview);
                    }
                    if (posterUrl != null && !posterUrl.isEmpty()) {
                        collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.POSTER_LARGE_URL, posterUrl);
                        collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.POSTER_LARGE_FILE, posterUrl);
                        collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.POSTER_THUMB_URL, posterUrl);
                        collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.POSTER_THUMB_FILE, posterUrl);
                    }
                    int updated = context.getContentResolver().update(
                            com.archos.mediaprovider.video.ScraperStore.MovieCollections.URI.BASE, collValues,
                            com.archos.mediaprovider.video.ScraperStore.MovieCollections.ID + " = ?",
                            new String[] { String.valueOf(collectionId) });
                    if (updated == 0) {
                        context.getContentResolver().insert(
                                com.archos.mediaprovider.video.ScraperStore.MovieCollections.URI.BASE,
                                collValues);
                    }
                } catch (Throwable ignored) {
                }
            }

            final String finalTitle = title;
            final String finalOverview = overview;
            final String finalPoster = posterUrl;
            if (callback != null) {
                new Handler(Looper.getMainLooper()).post(() -> callback.onResult(finalTitle, finalOverview, finalPoster));
            }
        });
    }

    public static String getGenres(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return null;
        type = normType(type);
        String key = "genres_" + type + "_" + onlineId;
        String cached = sMemoryCache.get(key);
        if (cached != null)
            return cached;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            cached = prefs.getString(key, null);
            if (cached != null)
                sMemoryCache.put(key, cached);
            return cached;
        }
        return null;
    }

    public static void setGenres(Context context, String type, long onlineId, String genres) {
        if (onlineId <= 0 || genres == null || genres.trim().isEmpty())
            return;
        type = normType(type);
        String key = "genres_" + type + "_" + onlineId;
        sMemoryCache.put(key, genres.trim());
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(key, genres.trim()).apply();
        }
    }

    public static String getOriginCountries(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return null;
        type = normType(type);
        String key = "countries_" + type + "_" + onlineId;
        String cached = sMemoryCache.get(key);
        if (cached != null)
            return cached;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            cached = prefs.getString(key, null);
            if (cached != null)
                sMemoryCache.put(key, cached);
            return cached;
        }
        return null;
    }

    public static void setOriginCountries(Context context, String type, long onlineId, String countriesCsv) {
        if (onlineId <= 0 || countriesCsv == null || countriesCsv.trim().isEmpty())
            return;
        type = normType(type);
        String key = "countries_" + type + "_" + onlineId;
        String normalized = countriesCsv.trim().toUpperCase(java.util.Locale.ROOT);
        sMemoryCache.put(key, normalized);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(key, normalized).apply();
        }
    }

    public static String getImdbId(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return null;
        type = normType(type);
        String key = "imdb_" + type + "_" + onlineId;
        String cached = sMemoryCache.get(key);
        if (cached != null)
            return cached;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && prefs.contains(key)) {
            cached = prefs.getString(key, null);
            if (cached != null)
                sMemoryCache.put(key, cached);
            return cached;
        }
        return null;
    }

    public static void setImdbId(Context context, String type, long onlineId, String imdbId) {
        if (onlineId <= 0 || imdbId == null || imdbId.isEmpty())
            return;
        type = normType(type);
        String key = "imdb_" + type + "_" + onlineId;
        sMemoryCache.put(key, imdbId);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(key, imdbId).apply();
        }
    }

    // -------------------------------------------------------------
    // Cast & Crew Caching
    // -------------------------------------------------------------
    public static List<String[]> getCast(Context context, String type, long onlineId) {
        if (onlineId <= 0)
            return null;
        type = normType(type);
        String key = "cast_" + type + "_" + onlineId;
        String json = sMemoryCache.get(key);
        if (json == null) {
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null && prefs.contains(key)) {
                json = prefs.getString(key, null);
                if (json != null)
                    sMemoryCache.put(key, json);
            }
        }
        if (json == null || json.isEmpty())
            return null;
        try {
            JSONArray arr = new JSONArray(json);
            List<String[]> list = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                list.add(new String[] {
                        obj.optString("n", ""),
                        obj.optString("c", ""),
                        resolveArtworkUrl(obj.optString("p", ""), "w185")
                });
            }
            return list;
        } catch (Exception e) {
            return null;
        }
    }

    public static void setCast(Context context, String type, long onlineId, List<String[]> cast) {
        if (onlineId <= 0 || cast == null)
            return;
        type = normType(type);
        String key = "cast_" + type + "_" + onlineId;
        try {
            JSONArray arr = new JSONArray();
            for (String[] member : cast) {
                JSONObject obj = new JSONObject();
                obj.put("n", member[0]);
                obj.put("c", member[1]);
                obj.put("p", normalizeArtworkPath(member[2]));
                arr.put(obj);
            }
            String json = arr.toString();
            sMemoryCache.put(key, json);
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null) {
                prefs.edit().putString(key, json).apply();
            }
        } catch (Exception ignored) {
        }
    }

    public interface OnEpisodeCastLoadedListener {
        void onLoaded(List<String[]> cast);
    }

    public static List<String[]> getEpisodeCast(Context context, long showOnlineId, int season, int episode) {
        if (showOnlineId <= 0 || season <= 0 || episode <= 0)
            return null;
        return getCast(context, "ep_" + season + "_" + episode, showOnlineId);
    }

    public static void setEpisodeCast(Context context, long showOnlineId, int season, int episode,
            List<String[]> cast) {
        if (showOnlineId <= 0 || season <= 0 || episode <= 0 || cast == null)
            return;
        setCast(context, "ep_" + season + "_" + episode, showOnlineId, cast);
    }

    public static void fetchEpisodeCastAsync(Context context, long showOnlineId, int season, int episode,
            OnEpisodeCastLoadedListener listener) {
        if (context == null || showOnlineId <= 0 || season <= 0 || episode <= 0) {
            if (listener != null)
                listener.onLoaded(null);
            return;
        }
        List<String[]> cached = getEpisodeCast(context, showOnlineId, season, episode);
        if (cached != null) {
            if (listener != null)
                listener.onLoaded(cached);
            return;
        }
        sMdbExecutor.execute(() -> {
            List<String[]> list = null;
            try {
                String urlStr = "https://api.themoviedb.org/3/tv/" + showOnlineId + "/season/" + season
                        + "/episode/" + episode + "/credits?api_key=051012651ba326cf5b1e2f482342eaa2";
                JSONObject rootJson = com.archos.mediacenter.video.sync.TmdbCatalogClient.fetchJson(urlStr);
                if (rootJson != null) {
                    list = new ArrayList<>();

                    // 1. Crew (Directors first)
                    if (rootJson.has("crew")) {
                        JSONArray crewArr = rootJson.getJSONArray("crew");
                        for (int i = 0; i < crewArr.length(); i++) {
                            JSONObject person = crewArr.getJSONObject(i);
                            String job = person.optString("job", "").trim();
                            if ("Director".equalsIgnoreCase(job)) {
                                String name = person.optString("name", "").trim();
                                String profilePath = person.optString("profile_path", "").trim();
                                String profileUrl = !profilePath.isEmpty()
                                        ? "https://image.tmdb.org/t/p/w185" + profilePath
                                        : null;
                                if (!name.isEmpty()) {
                                    list.add(new String[] { name, "Director", profileUrl });
                                    break;
                                }
                            }
                        }
                    }

                    // 2. Guest Stars
                    if (rootJson.has("guest_stars")) {
                        JSONArray guestArr = rootJson.getJSONArray("guest_stars");
                        int maxGuests = Math.min(guestArr.length(), 15);
                        for (int i = 0; i < maxGuests; i++) {
                            JSONObject person = guestArr.getJSONObject(i);
                            String name = person.optString("name", "").trim();
                            String character = person.optString("character", "").trim();
                            String profilePath = person.optString("profile_path", "").trim();
                            String profileUrl = !profilePath.isEmpty()
                                    ? "https://image.tmdb.org/t/p/w185" + profilePath
                                    : null;
                            if (!name.isEmpty()) {
                                list.add(new String[] { name, character.isEmpty() ? "Guest" : character, profileUrl });
                            }
                        }
                    }

                    // 3. Regular Cast
                    if (rootJson.has("cast")) {
                        JSONArray castArr = rootJson.getJSONArray("cast");
                        int maxCast = Math.min(castArr.length(), 20);
                        for (int i = 0; i < maxCast; i++) {
                            JSONObject person = castArr.getJSONObject(i);
                            String name = person.optString("name", "").trim();
                            String character = person.optString("character", "").trim();
                            String profilePath = person.optString("profile_path", "").trim();
                            String profileUrl = !profilePath.isEmpty()
                                    ? "https://image.tmdb.org/t/p/w185" + profilePath
                                    : null;
                            if (!name.isEmpty()) {
                                list.add(new String[] { name, character, profileUrl });
                            }
                        }
                    }

                    if (!list.isEmpty()) {
                        setEpisodeCast(context, showOnlineId, season, episode, list);
                    }
                }
            } catch (Exception ignored) {
            }
            final List<String[]> finalList = list;
            if (listener != null) {
                listener.onLoaded(finalList);
            }
        });
    }

    // -------------------------------------------------------------
    // Critic Ratings Data Model & MDBList Caching
    // -------------------------------------------------------------
    public static class CriticRatings {
        public final String imdb;
        public final String rt;
        public final String rtAudience;
        public final String meta;
        public final String letterboxd;
        public final String mal;
        public final long timestamp;
        public final boolean isNegative;

        public CriticRatings(String imdb, String rt, String rtAudience, String meta, String letterboxd, String mal) {
            this(imdb, rt, rtAudience, meta, letterboxd, mal, System.currentTimeMillis(), false);
        }

        public CriticRatings(String imdb, String rt, String rtAudience, String meta, String letterboxd, String mal,
                long timestamp, boolean isNegative) {
            this.imdb = imdb;
            this.rt = rt;
            this.rtAudience = rtAudience;
            this.meta = meta;
            this.letterboxd = letterboxd;
            this.mal = mal;
            this.timestamp = timestamp;
            this.isNegative = isNegative;
        }

        public CriticRatings(String imdb, String rt, String meta) {
            this(imdb, rt, null, meta, null, null, System.currentTimeMillis(), false);
        }

        public boolean hasRatings() {
            return (imdb != null && !imdb.isEmpty()) || (rt != null && !rt.isEmpty())
                    || (rtAudience != null && !rtAudience.isEmpty())
                    || (meta != null && !meta.isEmpty())
                    || (letterboxd != null && !letterboxd.isEmpty())
                    || (mal != null && !mal.isEmpty());
        }
    }

    public static String normalizeImdbId(String imdbId) {
        if (imdbId == null)
            return null;
        String trimmed = imdbId.trim().toLowerCase(Locale.ROOT);
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static CriticRatings getRatings(Context context, String imdbId) {
        return getRatings(context, imdbId, 0);
    }

    public static CriticRatings getRatings(Context context, long tmdbId, String rawImdbId, int releaseYear) {
        CriticRatings r = null;
        if (tmdbId > 0) {
            r = getRatingsByKey(context, "tmdb_" + tmdbId, releaseYear);
        }
        if (r == null && rawImdbId != null && !rawImdbId.isEmpty()) {
            r = getRatingsByKey(context, normalizeImdbId(rawImdbId), releaseYear);
        }
        return r;
    }

    public static CriticRatings getRatings(Context context, String rawImdbId, int releaseYear) {
        String imdbId = normalizeImdbId(rawImdbId);
        if (imdbId == null)
            return null;
        return getRatingsByKey(context, imdbId, releaseYear);
    }

    public static CriticRatings getRatingsByKey(Context context, String cacheKey, int releaseYear) {
        if (cacheKey == null)
            return null;
        CriticRatings mem = sRatingsMemoryCache.get(cacheKey);
        if (mem != null) {
            if (isCacheValid(mem, releaseYear)) {
                return mem.isNegative ? null : mem;
            }
        }

        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && (prefs.contains("mdb_time_" + cacheKey) || prefs.contains("omdb_time_" + cacheKey))) {
            long time = prefs.contains("mdb_time_" + cacheKey) ? prefs.getLong("mdb_time_" + cacheKey, 0)
                    : prefs.getLong("omdb_time_" + cacheKey, 0);
            boolean isNegative = prefs.getBoolean("mdb_neg_" + cacheKey,
                    prefs.getBoolean("omdb_neg_" + cacheKey, false));
            String imdb = prefs.getString("rating_imdb_" + cacheKey, null);
            String rt = prefs.getString("rating_rt_" + cacheKey, null);
            String rta = prefs.getString("rating_rta_" + cacheKey, null);
            String meta = prefs.getString("rating_meta_" + cacheKey, null);
            String lb = prefs.getString("rating_lb_" + cacheKey, null);
            String mal = prefs.getString("rating_mal_" + cacheKey, null);

            CriticRatings cr = new CriticRatings(imdb, rt, rta, meta, lb, mal, time, isNegative);
            sRatingsMemoryCache.put(cacheKey, cr);

            if (isCacheValid(cr, releaseYear)) {
                return isNegative ? null : cr;
            }
        }
        return null;
    }

    public static CriticRatings getStaleRatings(Context context, String rawImdbId) {
        String imdbId = normalizeImdbId(rawImdbId);
        if (imdbId == null)
            return null;
        return getStaleRatingsByKey(context, imdbId);
    }

    public static CriticRatings getStaleRatings(Context context, long tmdbId, String rawImdbId) {
        CriticRatings r = null;
        if (tmdbId > 0) {
            r = getStaleRatingsByKey(context, "tmdb_" + tmdbId);
        }
        if (r == null && rawImdbId != null && !rawImdbId.isEmpty()) {
            r = getStaleRatingsByKey(context, normalizeImdbId(rawImdbId));
        }
        return r;
    }

    public static CriticRatings getStaleRatingsByKey(Context context, String cacheKey) {
        if (cacheKey == null)
            return null;
        CriticRatings mem = sRatingsMemoryCache.get(cacheKey);
        if (mem != null && !mem.isNegative)
            return mem;
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null && (prefs.contains("rating_imdb_" + cacheKey) || prefs.contains("rating_rt_" + cacheKey))) {
            String imdb = prefs.getString("rating_imdb_" + cacheKey, null);
            String rt = prefs.getString("rating_rt_" + cacheKey, null);
            String rta = prefs.getString("rating_rta_" + cacheKey, null);
            String meta = prefs.getString("rating_meta_" + cacheKey, null);
            String lb = prefs.getString("rating_lb_" + cacheKey, null);
            String mal = prefs.getString("rating_mal_" + cacheKey, null);
            boolean isNeg = prefs.getBoolean("mdb_neg_" + cacheKey, false);
            if (!isNeg && (imdb != null || rt != null || rta != null || meta != null)) {
                return new CriticRatings(imdb, rt, rta, meta, lb, mal);
            }
        }
        return null;
    }

    private static boolean isCacheValid(CriticRatings ratings, int releaseYear) {
        if (ratings == null || ratings.timestamp <= 0)
            return false;
        long age = System.currentTimeMillis() - ratings.timestamp;
        if (ratings.isNegative) {
            return age < (24L * 3600 * 1000L);
        }
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);
        if (releaseYear > 0 && releaseYear < currentYear) {
            return age < (60L * 24 * 3600 * 1000L);
        } else {
            return age < (48L * 3600 * 1000L);
        }
    }

    public static void setRatings(Context context, String imdbId, String imdb, String rt, String meta) {
        setRatings(context, imdbId, imdb, rt, meta, false);
    }

    public static void setRatings(Context context, String rawImdbId, String imdb, String rt, String meta,
            boolean isNegative) {
        String imdbId = normalizeImdbId(rawImdbId);
        if (imdbId == null)
            return;
        CriticRatings cr = new CriticRatings(imdb, rt, null, meta, null, null, System.currentTimeMillis(), isNegative);
        if (isNegative) {
            setNegativeRatingsInternal(context, imdbId);
        } else {
            setRatingsInternal(context, imdbId, cr);
        }
    }

    private static void setRatingsInternal(Context context, String cacheKey, CriticRatings cr) {
        if (cacheKey == null || cr == null)
            return;
        sRatingsMemoryCache.put(cacheKey, cr);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            SharedPreferences.Editor ed = prefs.edit();
            ed.putLong("mdb_time_" + cacheKey, cr.timestamp);
            ed.putBoolean("mdb_neg_" + cacheKey, cr.isNegative);
            if (cr.imdb != null)
                ed.putString("rating_imdb_" + cacheKey, cr.imdb);
            else
                ed.remove("rating_imdb_" + cacheKey);
            if (cr.rt != null)
                ed.putString("rating_rt_" + cacheKey, cr.rt);
            else
                ed.remove("rating_rt_" + cacheKey);
            if (cr.rtAudience != null)
                ed.putString("rating_rta_" + cacheKey, cr.rtAudience);
            else
                ed.remove("rating_rta_" + cacheKey);
            if (cr.meta != null)
                ed.putString("rating_meta_" + cacheKey, cr.meta);
            else
                ed.remove("rating_meta_" + cacheKey);
            if (cr.letterboxd != null)
                ed.putString("rating_lb_" + cacheKey, cr.letterboxd);
            else
                ed.remove("rating_lb_" + cacheKey);
            if (cr.mal != null)
                ed.putString("rating_mal_" + cacheKey, cr.mal);
            else
                ed.remove("rating_mal_" + cacheKey);
            ed.apply();
        }
    }

    private static void setNegativeRatingsInternal(Context context, String cacheKey) {
        if (cacheKey == null)
            return;
        long now = System.currentTimeMillis();
        CriticRatings cr = new CriticRatings(null, null, null, null, null, null, now, true);
        sRatingsMemoryCache.put(cacheKey, cr);
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit()
                    .putLong("mdb_time_" + cacheKey, now)
                    .putBoolean("mdb_neg_" + cacheKey, true)
                    .apply();
        }
    }

    // -------------------------------------------------------------
    // Daily Quota Tracking & Guardrails (Soft limit 900 calls/24h)
    // -------------------------------------------------------------
    private static synchronized boolean checkAndIncrementDailyQuota(Context context) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs == null)
            return true;

        String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        String savedDay = prefs.getString(PREF_MDB_QUOTA_DAY, "");
        int count = prefs.getInt(PREF_MDB_QUOTA_COUNT, 0);

        if (!today.equals(savedDay)) {
            prefs.edit().putString(PREF_MDB_QUOTA_DAY, today).putInt(PREF_MDB_QUOTA_COUNT, 1).apply();
            return true;
        }

        if (count >= MDB_DAILY_SOFT_LIMIT) {
            return false;
        }

        prefs.edit().putInt(PREF_MDB_QUOTA_COUNT, count + 1).apply();
        return true;
    }

    public static boolean isDailyQuotaReached(Context context) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs == null)
            return false;
        String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        String savedDay = prefs.getString(PREF_MDB_QUOTA_DAY, "");
        int count = prefs.getInt(PREF_MDB_QUOTA_COUNT, 0);
        return today.equals(savedDay) && count >= MDB_DAILY_SOFT_LIMIT;
    }

    // -------------------------------------------------------------
    // Read-Through Optimized MDBList Fetch with In-Flight Coalescing
    // -------------------------------------------------------------
    public static CriticRatings fetchCriticRatingsWithOptimization(Context context, long tmdbId, String rawImdbId,
            int releaseYear, boolean isTvShow) {
        String imdbId = normalizeImdbId(rawImdbId);
        String cacheKey = (tmdbId > 0) ? ("tmdb_" + tmdbId) : imdbId;
        if (cacheKey == null)
            return null;

        // 1. Read-Through Local Cache
        CriticRatings cached = getRatingsByKey(context, cacheKey, releaseYear);
        if (cached == null && imdbId != null) {
            cached = getRatingsByKey(context, imdbId, releaseYear);
        }
        if (cached != null)
            return cached;

        // 2. Quota Guardrail Check
        if (isDailyQuotaReached(context)) {
            return getStaleRatingsByKey(context, cacheKey);
        }

        // 3. Request Deduplication (In-Flight Coalescing)
        final String inFlightKey = cacheKey;
        FutureTask<CriticRatings> task = new FutureTask<>(() -> {
            if (!checkAndIncrementDailyQuota(context)) {
                return getStaleRatingsByKey(context, inFlightKey);
            }
            return executeMdbListNetworkQuery(context, tmdbId, imdbId, isTvShow);
        });

        Future<CriticRatings> existing = sInFlightMdb.putIfAbsent(inFlightKey, task);
        Future<CriticRatings> future = (existing != null) ? existing : task;

        if (existing == null) {
            sMdbExecutor.execute(task);
        }

        try {
            return future.get(4000, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            return getStaleRatingsByKey(context, inFlightKey);
        } finally {
            if (existing == null) {
                sInFlightMdb.remove(inFlightKey);
            }
        }
    }

    public static CriticRatings fetchCriticRatingsWithOptimization(Context context, String rawImdbId, int releaseYear) {
        return fetchCriticRatingsWithOptimization(context, -1, rawImdbId, releaseYear, false);
    }

    private static CriticRatings executeMdbListNetworkQuery(Context context, long tmdbId, String imdbId,
            boolean isTvShow) {
        HttpURLConnection conn = null;
        try {
            String urlStr;
            if (tmdbId > 0) {
                urlStr = MDBLIST_BASE_URL + "?apikey=" + MDBLIST_API_KEY + "&tm=" + tmdbId
                        + (isTvShow ? "&m=show" : "&m=movie");
            } else if (imdbId != null && !imdbId.isEmpty()) {
                urlStr = MDBLIST_BASE_URL + "?apikey=" + MDBLIST_API_KEY + "&i=" + imdbId;
            } else {
                return null;
            }

            JSONObject json = TmdbCatalogClient.fetchJson(urlStr);
            if (json != null && json.optBoolean("response", true) && !json.has("error")) {
                    String imdbRating = null;
                    String rtRating = null;
                    String rtAudience = null;
                    String metaRating = null;
                    String letterboxd = null;
                    String mal = null;

                    if (json.has("ratings")) {
                        JSONArray rArr = json.getJSONArray("ratings");
                        for (int k = 0; k < rArr.length(); k++) {
                            JSONObject rObj = rArr.getJSONObject(k);
                            String source = rObj.optString("source", "");
                            if ("imdb".equalsIgnoreCase(source)) {
                                double val = rObj.optDouble("value", -1);
                                if (val > 0) {
                                    imdbRating = String.format(Locale.US, "%.1f", val);
                                }
                            } else if ("tomatoes".equalsIgnoreCase(source)) {
                                int val = rObj.optInt("score", rObj.optInt("value", -1));
                                if (val > 0) {
                                    rtRating = val + "%";
                                }
                            } else if ("tomatoesaudience".equalsIgnoreCase(source)) {
                                int val = rObj.optInt("score", rObj.optInt("value", -1));
                                if (val > 0) {
                                    rtAudience = val + "%";
                                }
                            } else if ("metacritic".equalsIgnoreCase(source)) {
                                int val = rObj.optInt("score", rObj.optInt("value", -1));
                                if (val > 0) {
                                    metaRating = String.valueOf(val);
                                }
                            } else if ("letterboxd".equalsIgnoreCase(source)) {
                                double val = rObj.optDouble("value", -1);
                                if (val > 0) {
                                    letterboxd = String.format(Locale.US, "%.1f", val);
                                }
                            } else if ("myanimelist".equalsIgnoreCase(source)) {
                                double val = rObj.optDouble("value", -1);
                                if (val > 0) {
                                    mal = String.format(Locale.US, "%.1f", val);
                                }
                            }
                        }
                    }

                    CriticRatings cr = new CriticRatings(imdbRating, rtRating, rtAudience, metaRating, letterboxd, mal);
                    String cacheKey = (tmdbId > 0) ? ("tmdb_" + tmdbId) : imdbId;
                    setRatingsInternal(context, cacheKey, cr);
                    if (imdbId != null && !imdbId.isEmpty() && tmdbId > 0) {
                        setRatingsInternal(context, imdbId, cr);
                    }
                    return cr;
                } else {
                    String cacheKey = (tmdbId > 0) ? ("tmdb_" + tmdbId) : imdbId;
                    setNegativeRatingsInternal(context, cacheKey);
                    return null;
                }
        } catch (Exception e) {
            Log.w("LucentArtworkCache", "MDBList query failed: " + e.getMessage());
        }
        return null;
    }

    public interface OnRatingsLoadedListener {
        void onLoaded(CriticRatings ratings);
    }

    public static CriticRatings getEpisodeRatings(Context context, String seriesImdbId, int season, int episode) {
        if (seriesImdbId == null || seriesImdbId.isEmpty() || season <= 0 || episode <= 0)
            return null;
        String epKey = seriesImdbId + "_s" + season + "e" + episode;
        return getRatingsByKey(context, epKey, 0);
    }

    public static void fetchEpisodeRatingsAsync(Context context, String seriesImdbId, int season, int episode,
            OnRatingsLoadedListener listener) {
        if (context == null || seriesImdbId == null || seriesImdbId.isEmpty() || season <= 0 || episode <= 0) {
            if (listener != null)
                listener.onLoaded(null);
            return;
        }
        final String epKey = seriesImdbId + "_s" + season + "e" + episode;
        CriticRatings cached = getRatingsByKey(context, epKey, 0);
        if (cached != null) {
            if (listener != null)
                listener.onLoaded(cached);
            return;
        }

        // Return series-level ratings for episode if episode specific not found
        CriticRatings seriesRating = getRatingsByKey(context, seriesImdbId, 0);
        if (listener != null) {
            listener.onLoaded(seriesRating);
        }
    }

    // -------------------------------------------------------------
    // Video Technical File Info Caching (Languages, Quality, Bitrate, FPS,
    // Bit-depth)
    // -------------------------------------------------------------
    public static class VideoFileInfo {
        public final List<String> languages;
        public final String quality;
        public final String resolution;
        public final double bitrateMbps;
        public final String fps;
        public final String bitDepth;
        public final long fileSize;
        public final int durationMs;
        public final String audioTrackDescription;

        public VideoFileInfo(List<String> languages, String quality, String resolution,
                double bitrateMbps, String fps, String bitDepth,
                long fileSize, int durationMs, String audioTrackDescription) {
            this.languages = languages != null ? languages : new ArrayList<>();
            this.quality = quality != null ? quality : "";
            this.resolution = resolution != null ? resolution : "";
            this.bitrateMbps = bitrateMbps;
            this.fps = fps != null ? fps : "";
            this.bitDepth = bitDepth != null ? bitDepth : "";
            this.fileSize = fileSize;
            this.durationMs = durationMs;
            this.audioTrackDescription = audioTrackDescription != null ? audioTrackDescription : "";
        }
    }

    private static String getFileKey(String filePath) {
        if (filePath == null)
            return "";
        return "fileinfo_" + Math.abs(filePath.hashCode());
    }

    public static VideoFileInfo getVideoFileInfo(Context context, String filePath, long expectedFileSize) {
        if (filePath == null || filePath.isEmpty())
            return null;
        String key = getFileKey(filePath);
        String json = sMemoryCache.get(key);
        if (json == null) {
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null && prefs.contains(key)) {
                json = prefs.getString(key, null);
                if (json != null)
                    sMemoryCache.put(key, json);
            }
        }
        if (json == null || json.isEmpty())
            return null;

        try {
            JSONObject obj = new JSONObject(json);
            long cachedSize = obj.optLong("size", 0);
            if (expectedFileSize > 0 && cachedSize > 0 && cachedSize != expectedFileSize) {
                // File size changed! Invalidate cached technical info
                return null;
            }
            List<String> langs = new ArrayList<>();
            if (obj.has("langs")) {
                JSONArray arr = obj.getJSONArray("langs");
                for (int i = 0; i < arr.length(); i++) {
                    langs.add(arr.getString(i));
                }
            }
            return new VideoFileInfo(
                    langs,
                    obj.optString("quality", ""),
                    obj.optString("resolution", ""),
                    obj.optDouble("mbps", 0),
                    obj.optString("fps", ""),
                    obj.optString("bitDepth", ""),
                    cachedSize,
                    obj.optInt("duration", 0),
                    obj.optString("audioDesc", ""));
        } catch (Exception e) {
            return null;
        }
    }

    public static void saveVideoFileInfo(Context context, String filePath, VideoFileInfo info) {
        if (filePath == null || filePath.isEmpty() || info == null)
            return;
        String key = getFileKey(filePath);
        try {
            JSONObject obj = new JSONObject();
            obj.put("size", info.fileSize);
            obj.put("quality", info.quality);
            obj.put("resolution", info.resolution);
            obj.put("mbps", info.bitrateMbps);
            obj.put("fps", info.fps);
            obj.put("bitDepth", info.bitDepth);
            obj.put("duration", info.durationMs);
            obj.put("audioDesc", info.audioTrackDescription);
            JSONArray arr = new JSONArray();
            if (info.languages != null) {
                for (String l : info.languages)
                    arr.put(l);
            }
            obj.put("langs", arr);

            String json = obj.toString();
            sMemoryCache.put(key, json);
            SharedPreferences prefs = getPrefs(context);
            if (prefs != null) {
                prefs.edit().putString(key, json).apply();
            }
        } catch (Exception ignored) {
        }
    }

    public static void relocateVideoFileInfo(Context context, String oldFilePath, String newFilePath) {
        if (oldFilePath == null || newFilePath == null || oldFilePath.equals(newFilePath))
            return;
        VideoFileInfo info = getVideoFileInfo(context, oldFilePath, 0);
        if (info != null) {
            saveVideoFileInfo(context, newFilePath, info);
        }
    }

    public static void fetchCriticRatingsAsync(Context context, String rawImdbId, int releaseYear,
            OnRatingsLoadedListener listener) {
        new Thread(() -> {
            CriticRatings ratings = fetchCriticRatingsWithOptimization(context, rawImdbId, releaseYear);
            if (listener != null) {
                listener.onLoaded(ratings);
            }
        }).start();
    }

    public static void setSeriesAirDates(Context context, long showOnlineId, String firstAirDate, String lastAirDate,
            String status) {
        if (context == null || showOnlineId <= 0)
            return;
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit()
                .putString("series_first_air_" + showOnlineId, firstAirDate != null ? firstAirDate : "")
                .putString("series_last_air_" + showOnlineId, lastAirDate != null ? lastAirDate : "")
                .putString("series_status_" + showOnlineId, status != null ? status : "")
                .apply();
    }

    public static String getSeriesYearRange(Context context, long showOnlineId, int fallbackStartYear) {
        if (context == null || showOnlineId <= 0) {
            return fallbackStartYear > 0 ? String.valueOf(fallbackStartYear) : "";
        }
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String firstAir = sp.getString("series_first_air_" + showOnlineId, null);
        String lastAir = sp.getString("series_last_air_" + showOnlineId, null);
        String status = sp.getString("series_status_" + showOnlineId, null);
        if (firstAir == null && lastAir == null && status == null) {
            return fallbackStartYear > 0 ? String.valueOf(fallbackStartYear) : "";
        }
        return formatSeriesYearRange(firstAir, lastAir, status, fallbackStartYear);
    }

    public static String extract4DigitYear(String dateStr) {
        if (dateStr == null || dateStr.trim().isEmpty())
            return null;
        String s = dateStr.trim();
        try {
            long val = Long.parseLong(s);
            if (val > 3000) {
                java.util.Calendar cal = java.util.Calendar.getInstance();
                cal.setTimeInMillis(val > 10000000000L ? val : val * 1000L);
                return String.valueOf(cal.get(java.util.Calendar.YEAR));
            } else if (val >= 1800 && val <= 2100) {
                return String.valueOf(val);
            }
        } catch (Exception ignored) {
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{4})").matcher(s);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    public static String formatSeriesYearRange(String firstAirDate, String lastAirDate, String status,
            int fallbackStartYear) {
        String startYear = extract4DigitYear(firstAirDate);
        if (startYear == null && fallbackStartYear > 0) {
            startYear = String.valueOf(fallbackStartYear);
        }
        if (startYear == null || startYear.isEmpty()) {
            return fallbackStartYear > 0 ? String.valueOf(fallbackStartYear) : "";
        }
        String endYear = extract4DigitYear(lastAirDate);
        boolean isEnded = status != null
                && ("Ended".equalsIgnoreCase(status.trim()) || "Canceled".equalsIgnoreCase(status.trim()));
        if (isEnded) {
            if (endYear != null && !endYear.isEmpty() && !endYear.equals(startYear)) {
                return startYear + "-" + endYear;
            } else {
                return startYear;
            }
        } else {
            return startYear + "-";
        }
    }
}
