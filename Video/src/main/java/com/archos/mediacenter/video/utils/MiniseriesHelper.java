package com.archos.mediacenter.video.utils;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import com.archos.environment.ArchosUtils;
import com.archos.mediaprovider.video.ScraperStore;
import com.archos.mediaprovider.video.VideoStore;
import com.archos.mediascraper.xml.ShowScraper4;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MiniseriesHelper {
    private static final Logger log = LoggerFactory.getLogger(MiniseriesHelper.class);
    private static final String PREF_NAME = "miniseries_tmdb_type_cache_v2";

    private static final Map<Long, Boolean> sCache = new ConcurrentHashMap<>();
    private static final Set<Long> sPendingChecks = ConcurrentHashMap.newKeySet();
    private static final Map<Long, java.util.List<Runnable>> sListeners = new ConcurrentHashMap<>();
    private static SharedPreferences sPrefs = null;

    private static SharedPreferences getPrefs() {
        if (sPrefs == null) {
            Context ctx = ArchosUtils.getGlobalContext();
            if (ctx != null) {
                sPrefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            }
        }
        return sPrefs;
    }

    /**
     * Determines whether a TV show is a Miniseries strictly based on TMDB "type": "Miniseries"
     * (as opposed to standard TV series which have "type": "Scripted").
     */
    public static boolean isMiniseries(long onlineId, String name, String genres, String plot) {
        return isMiniseries(onlineId, name, genres, plot, null);
    }

    public static boolean isMiniseries(long onlineId, String name, String genres, String plot, Runnable onConfirmedMiniseries) {
        if (onlineId > 0) {
            // 1. Check in-memory cache
            Boolean cached = sCache.get(onlineId);
            if (cached != null) return cached;

            // 2. Check persistent SharedPreferences cache
            SharedPreferences prefs = getPrefs();
            if (prefs != null && prefs.contains("show_" + onlineId)) {
                boolean isMini = prefs.getBoolean("show_" + onlineId, false);
                sCache.put(onlineId, isMini);
                return isMini;
            }

            // 3. Check if genres has already been tagged with "Miniseries" from TMDB
            if (genres != null && genres.toLowerCase(Locale.ROOT).contains("miniseries")) {
                sCache.put(onlineId, true);
                if (prefs != null) {
                    prefs.edit().putBoolean("show_" + onlineId, true).apply();
                }
                return true;
            }

            // 4. Query TMDB asynchronously for the exact "type" field ("Miniseries" vs "Scripted")
            if (onConfirmedMiniseries != null) {
                sListeners.computeIfAbsent(onlineId, k -> java.util.Collections.synchronizedList(new java.util.ArrayList<>()))
                        .add(onConfirmedMiniseries);
            }
            checkTmdbAsync(onlineId);
            return false;
        }

        // For non-TMDB items, only return true if explicitly has "Miniseries" in genres
        if (genres != null && genres.toLowerCase(Locale.ROOT).contains("miniseries")) {
            return true;
        }
        return false;
    }

    private static final ExecutorService sExecutor = Executors.newCachedThreadPool();

    private static void checkTmdbAsync(long onlineId) {
        if (onlineId <= 0 || sPendingChecks.contains(onlineId)) return;
        sPendingChecks.add(onlineId);

        sExecutor.execute(() -> {
            try {
                // Strictly checks TMDB show.type ("Miniseries" vs "Scripted") via TmdbCatalogClient
                Context ctx = ArchosUtils.getGlobalContext();
                String apiKey = ctx != null ? com.archos.mediacenter.video.sync.TmdbCatalogClient.getTmdbApiKey(ctx) : null;
                if (apiKey == null || apiKey.trim().isEmpty()) {
                    apiKey = "051012651ba326cf5b1e2f482342eaa2";
                }
                String url = "https://api.themoviedb.org/3/tv/" + onlineId + "?api_key=" + apiKey;
                org.json.JSONObject json = com.archos.mediacenter.video.sync.TmdbCatalogClient.fetchJson(url);
                Boolean isMini = null;
                if (json != null && json.has("type")) {
                    String typeStr = json.optString("type", "");
                    isMini = "Miniseries".equalsIgnoreCase(typeStr.trim());
                }
                if (isMini != null) {
                    sCache.put(onlineId, isMini);
                    SharedPreferences prefs = getPrefs();
                    if (prefs != null) {
                        prefs.edit().putBoolean("show_" + onlineId, isMini).apply();
                    }

                    if (isMini) {
                        log.info("TMDB confirmed show id={} has type: Miniseries", onlineId);
                        updateDatabaseWithMiniseriesTag(onlineId);
                        java.util.List<Runnable> cbs = sListeners.remove(onlineId);
                        if (cbs != null && !cbs.isEmpty()) {
                            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                                for (Runnable r : cbs) {
                                    try { r.run(); } catch (Throwable ignored) {}
                                }
                            });
                        }
                    } else {
                        sListeners.remove(onlineId);
                        log.info("TMDB confirmed show id={} is not a miniseries (type: Scripted or other)", onlineId);
                    }
                }
            } catch (Throwable t) {
                log.warn("checkTmdbAsync error for onlineId " + onlineId, t);
            } finally {
                sPendingChecks.remove(onlineId);
            }
        });
    }

    private static void updateDatabaseWithMiniseriesTag(long onlineId) {
        try {
            Context ctx = ArchosUtils.getGlobalContext();
            if (ctx == null) return;
            ContentValues cv = new ContentValues();
            Uri uri = ScraperStore.Show.URI.ALL;
            String selection = ScraperStore.Show.ONLINE_ID + "=?";
            String[] args = new String[] { String.valueOf(onlineId) };

            try (android.database.Cursor c = ctx.getContentResolver().query(uri,
                    new String[] { ScraperStore.Show.ID, ScraperStore.Show.GERNES_FORMATTED },
                    selection, args, null)) {
                if (c != null && c.moveToFirst()) {
                    long showId = c.getLong(0);
                    String currentGenres = c.getString(1);
                    if (currentGenres == null || !currentGenres.toLowerCase(Locale.ROOT).contains("miniseries")) {
                        String newGenres = (currentGenres == null || currentGenres.isEmpty())
                                ? "Miniseries" : "Miniseries, " + currentGenres;
                        cv.put(ScraperStore.Show.GERNES_FORMATTED, newGenres);
                        ctx.getContentResolver().update(
                                android.content.ContentUris.withAppendedId(ScraperStore.Show.URI.ID, showId),
                                cv, null, null);
                        ctx.getContentResolver().notifyChange(ScraperStore.Show.URI.ALL, null);
                        ctx.getContentResolver().notifyChange(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, null);
                    }
                }
            }
        } catch (Throwable t) {
            log.warn("updateDatabaseWithMiniseriesTag failed for onlineId " + onlineId, t);
        }
    }
}
