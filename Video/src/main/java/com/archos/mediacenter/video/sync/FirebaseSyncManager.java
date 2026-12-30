package com.archos.mediacenter.video.sync;

import android.content.BroadcastReceiver;
import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.util.LruCache;
import android.widget.Toast;
import java.io.File;
import java.util.Locale;

import org.json.JSONObject;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.player.PlayerActivity;
import com.archos.mediaprovider.ArchosMediaIntent;
import com.archos.mediacenter.utils.ShortcutDbAdapter;
import com.archos.filecorelibrary.samba.NetworkCredentialsDatabase;
import com.archos.mediacenter.video.utils.LucentArtworkCache;
import com.archos.mediacenter.video.sync.model.CatalogCollection;
import com.archos.mediacenter.video.sync.model.CatalogEpisode;
import com.archos.mediacenter.video.sync.model.CatalogMovie;
import com.archos.mediacenter.video.sync.model.CatalogShow;
import com.archos.mediacenter.video.sync.model.ServerFileItem;
import com.archos.mediacenter.video.sync.model.UserWatchState;
import com.archos.mediacenter.video.sync.model.CurrentlyWatchingItem;
import com.archos.mediaprovider.video.ScraperStore;
import com.archos.mediacenter.video.browser.ShortcutDb;
import com.archos.mediaprovider.video.VideoStore;
import com.archos.mediascraper.ScraperImage;
import com.archos.mediascraper.preprocess.MovieSearchInfo;
import com.archos.mediascraper.preprocess.SearchInfo;
import com.archos.mediascraper.preprocess.SearchPreprocessor;
import com.archos.mediascraper.preprocess.TvShowSearchInfo;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.AggregateQuery;
import com.google.firebase.firestore.AggregateQuerySnapshot;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Real-time synchronization manager connecting Firestore 3-tier catalog with
 * local SQLite database.
 */
public class FirebaseSyncManager {

    private static final String TAG = "FirebaseSyncManager";
    private static volatile FirebaseSyncManager sInstance;

    private final Context mContext;
    private final FirebaseFirestore mFirestore;
    private final FirebaseAuth mAuth;
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final Runnable mDebouncedNotifyChangeRunnable;

    public void scheduleContentResolverNotify() {
        mMainHandler.removeCallbacks(mDebouncedNotifyChangeRunnable);
        mMainHandler.postDelayed(mDebouncedNotifyChangeRunnable, 500);
    }

    public static final String SERVICE_ACCOUNT_EMAIL = "lucent_service@lucent.ott";
    private static final String SERVICE_ACCOUNT_PASS = "LucentPassword123!";

    private final Map<String, ListenerRegistration> mServerListeners = new ConcurrentHashMap<>();
    private final Map<String, ListenerRegistration> mServerDocListeners = new ConcurrentHashMap<>();
    private final Map<String, String> mConfiguredServers = new ConcurrentHashMap<>();
    private final Set<String> mClaimedServers = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<String, String> mUriToFileIdMap = new ConcurrentHashMap<>();
    private final Map<String, String> mFileIdToUriMap = new ConcurrentHashMap<>();
    private final Set<String> mRelocatedUris = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<String, Runnable> mPendingDeletes = new ConcurrentHashMap<>();
    private final Map<String, UserWatchState> mMediaWatchCache = new ConcurrentHashMap<>();
    private final LruCache<String, Object> mCatalogCache = new LruCache<>(500);

    private final ExecutorService mNetExecutor = Executors.newFixedThreadPool(4);

    private static class PendingEpReq {
        final int season;
        final int episode;
        final long videoId;

        PendingEpReq(int season, int episode, long videoId) {
            this.season = season;
            this.episode = episode;
            this.videoId = videoId;
        }
    }

    private final Map<String, List<Long>> mPendingMovieVideoIds = new ConcurrentHashMap<>();
    private final Map<String, List<PendingEpReq>> mPendingEpisodeRequests = new ConcurrentHashMap<>();
    private final Set<String> mInFlightFetches = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private ListenerRegistration mWatchHistoryListener;
    private ListenerRegistration mCustomPostersListener;

    public interface CustomPosterListener {
        void onCustomPosterChanged(String type, long onlineId);
    }

    private final java.util.Set<CustomPosterListener> mCustomPosterListeners = new java.util.concurrent.CopyOnWriteArraySet<>();

    public void addCustomPosterListener(CustomPosterListener listener) {
        if (listener != null) {
            mCustomPosterListeners.add(listener);
        }
    }

    public void removeCustomPosterListener(CustomPosterListener listener) {
        if (listener != null) {
            mCustomPosterListeners.remove(listener);
        }
    }

    private void notifyCustomPosterListeners(String type, long onlineId) {
        if (mCustomPosterListeners.isEmpty())
            return;
        new Handler(Looper.getMainLooper()).post(() -> {
            for (CustomPosterListener l : mCustomPosterListeners) {
                try {
                    l.onCustomPosterChanged(type, onlineId);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private FirebaseSyncManager(@NonNull Context context) {
        mContext = context.getApplicationContext();
        mDebouncedNotifyChangeRunnable = () -> {
            try {
                ContentResolver cr = mContext.getContentResolver();
                cr.notifyChange(VideoStore.ALL_CONTENT_URI, null);
                cr.notifyChange(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, null);
                cr.notifyChange(ScraperStore.ALL_CONTENT_URI, null);
                cr.notifyChange(ScraperStore.Movie.URI.ALL, null);
                cr.notifyChange(ScraperStore.Show.URI.ALL, null);
                cr.notifyChange(ScraperStore.Episode.URI.BASE, null);
            } catch (Throwable ignored) {
            }
        };
        try {
            if (com.google.firebase.FirebaseApp.getApps(mContext).isEmpty()) {
                com.google.firebase.FirebaseApp.initializeApp(mContext);
            }
        } catch (Throwable ignored) {
        }
        mFirestore = FirebaseFirestore.getInstance();
        try {
            com.google.firebase.firestore.FirebaseFirestoreSettings settings = new com.google.firebase.firestore.FirebaseFirestoreSettings.Builder()
                    .setPersistenceEnabled(true)
                    .build();
            mFirestore.setFirestoreSettings(settings);
        } catch (Throwable ignored) {
        }
        mAuth = FirebaseAuth.getInstance();

        mAuth.addAuthStateListener(firebaseAuth -> {
            FirebaseUser u = firebaseAuth.getCurrentUser();
            if (u != null && !SERVICE_ACCOUNT_EMAIL.equalsIgnoreCase(u.getEmail())) {
                Log.i(TAG, "Auth state changed: Real user signed in (" + u.getUid() + ")");
                syncUserServersFromCloud(this::syncAllConfiguredServers);
                startWatchHistorySync();
            } else if (u == null) {
                Log.i(TAG, "Auth state changed: User signed out. Restoring service fallback...");
                if (mWatchHistoryListener != null) {
                    mWatchHistoryListener.remove();
                    mWatchHistoryListener = null;
                }
                if (mCustomPostersListener != null) {
                    mCustomPostersListener.remove();
                    mCustomPostersListener = null;
                }
                stopAllServerSync();
                wipeInvitedMemberServersOnSignOut();
                ensureAuthForCatalogAsync();
            }
        });

        registerCatalogInterceptor();
        ensureAuthForCatalogAsync();
        syncAllCollectionsFromCatalog();
        cleanupOrphanedScraperPointers();
        // repairAndDownloadMissingPostersAsync() disabled on startup to prevent 1-2 min
        // disk/network hang

        IntentFilter filter = new IntentFilter(ArchosMediaIntent.ACTION_VIDEO_SCANNER_SCAN_FINISHED);
        ContextCompat.registerReceiver(mContext, new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                Log.i(TAG, "Network scanner finished. Triggering scanAndScrapeAllConfiguredServers()");
                scanAndScrapeAllConfiguredServers();
            }
        }, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    public void ensureAuthForCatalog() {
        if (mAuth.getCurrentUser() == null) {
            try {
                Tasks.await(mAuth.signInWithEmailAndPassword(SERVICE_ACCOUNT_EMAIL, SERVICE_ACCOUNT_PASS), 8,
                        TimeUnit.SECONDS);
                Log.i(TAG, "Authenticated service fallback for catalog access");
            } catch (Throwable t) {
                Log.w(TAG, "Failed service auth for catalog: " + t.getMessage());
            }
        }
    }

    public void ensureAuthForCatalogAsync() {
        if (mAuth.getCurrentUser() == null) {
            mAuth.signInWithEmailAndPassword(SERVICE_ACCOUNT_EMAIL, SERVICE_ACCOUNT_PASS)
                    .addOnSuccessListener(auth -> Log.i(TAG, "Async authenticated service fallback for catalog access"))
                    .addOnFailureListener(e -> Log.w(TAG, "Failed async service auth for catalog: " + e.getMessage()));
        }
    }

    public void repairAndDownloadMissingPostersAsync() {
        mExecutor.execute(() -> {
            try {
                ensureAuthForCatalog();
                ContentResolver cr = mContext.getContentResolver();
                String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);
                boolean anyRepaired = false;

                // 1. Movies: ensure every movie uses official "thumbnail" (with localized
                // title)
                try (Cursor mc = cr.query(ScraperStore.Movie.URI.ALL,
                        new String[] { ScraperStore.Movie.ID, ScraperStore.Movie.ONLINE_ID, ScraperStore.Movie.NAME,
                                ScraperStore.Movie.COVER, ScraperStore.Movie.POSTER_ID },
                        null, null, null)) {
                    if (mc != null) {
                        int idCol = mc.getColumnIndex(ScraperStore.Movie.ID);
                        int onlCol = mc.getColumnIndex(ScraperStore.Movie.ONLINE_ID);
                        int nameCol = mc.getColumnIndex(ScraperStore.Movie.NAME);
                        int coverCol = mc.getColumnIndex(ScraperStore.Movie.COVER);
                        int posterIdCol = mc.getColumnIndex(ScraperStore.Movie.POSTER_ID);

                        while (mc.moveToNext()) {
                            long movieId = mc.getLong(idCol);
                            long onlineId = mc.getLong(onlCol);
                            String movieName = mc.getString(nameCol);
                            String currentCover = mc.getString(coverCol);
                            long currentPosterId = mc.getLong(posterIdCol);

                            if (onlineId <= 0)
                                continue;

                            Map<String, Object> catDoc = (Map<String, Object>) mCatalogCache.get("movie_" + onlineId);
                            if (catDoc == null) {
                                catDoc = TmdbCatalogClient.fetchMovieCatalogDoc(onlineId, tmdbKey);
                                if (catDoc != null) {
                                    mCatalogCache.put("movie_" + onlineId, catDoc);
                                }
                            }

                            if (catDoc == null)
                                continue;

                            // Cache textless posterNoLang & backdropNoLang in LucentArtworkCache
                            if (onlineId > 0 && mContext != null) {
                                Object pNoLang = catDoc.get("posterNoLang");
                                if (pNoLang != null && !String.valueOf(pNoLang).trim().isEmpty()
                                        && !"null".equalsIgnoreCase(String.valueOf(pNoLang))) {
                                    String pStr = String.valueOf(pNoLang).trim();
                                    String url = pStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w780" + pStr)
                                            : pStr;
                                    com.archos.mediacenter.video.utils.LucentArtworkCache.setHeroUrl(mContext, "movie",
                                            onlineId, true, url);
                                }
                                Object bNoLang = catDoc.get("backdropNoLang");
                                if (bNoLang != null && !String.valueOf(bNoLang).trim().isEmpty()
                                        && !"null".equalsIgnoreCase(String.valueOf(bNoLang))) {
                                    String bStr = String.valueOf(bNoLang).trim();
                                    String url = bStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w1280" + bStr)
                                            : bStr;
                                    com.archos.mediacenter.video.utils.LucentArtworkCache.setHeroUrl(mContext, "movie",
                                            onlineId, false, url);
                                }
                            }

                            // Update IMDb ID in SQLite if available
                            Object imdbVal = catDoc.get("imdbId");
                            if (imdbVal != null && !String.valueOf(imdbVal).isEmpty()
                                    && !"null".equalsIgnoreCase(String.valueOf(imdbVal))) {
                                try {
                                    ContentValues icv = new ContentValues();
                                    icv.put(ScraperStore.Movie.IMDB_ID, String.valueOf(imdbVal));
                                    cr.update(ContentUris.withAppendedId(ScraperStore.Movie.URI.ID, movieId), icv, null,
                                            null);
                                } catch (Throwable ignored) {
                                }
                            }

                            Object th = catDoc.get("thumbnail");
                            if (th == null || String.valueOf(th).trim().isEmpty()
                                    || "null".equalsIgnoreCase(String.valueOf(th))) {
                                th = catDoc.get("poster_path");
                            }
                            if (th == null || String.valueOf(th).trim().isEmpty()
                                    || "null".equalsIgnoreCase(String.valueOf(th))) {
                                continue;
                            }

                            String tStr = String.valueOf(th).trim();
                            String targetThumbUrl = tStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + tStr)
                                    : tStr;

                            // Check existing movieposters entry
                            String existingUrl = null;
                            String existingLargeFile = null;
                            String existingThumbFile = null;
                            long posterRowId = currentPosterId;

                            try (Cursor pc = cr.query(ScraperStore.MoviePosters.URI.BASE,
                                    new String[] { ScraperStore.MoviePosters.ID, ScraperStore.MoviePosters.LARGE_URL,
                                            ScraperStore.MoviePosters.LARGE_FILE,
                                            ScraperStore.MoviePosters.THUMB_FILE },
                                    ScraperStore.MoviePosters.MOVIE_ID + "=?", new String[] { String.valueOf(movieId) },
                                    null)) {
                                if (pc != null && pc.moveToFirst()) {
                                    posterRowId = pc.getLong(0);
                                    existingUrl = pc.getString(1);
                                    existingLargeFile = pc.getString(2);
                                    existingThumbFile = pc.getString(3);
                                }
                            } catch (Throwable ignored) {
                            }

                            // If URL already matches targetThumbUrl and file exists, no repair needed
                            if (targetThumbUrl.equalsIgnoreCase(existingUrl) && existingLargeFile != null) {
                                File ef = new File(existingLargeFile);
                                if (ef.exists() && ef.length() > 0) {
                                    continue;
                                }
                            }

                            // Need repair: delete old cached files if URL changed
                            if (existingLargeFile != null && !existingLargeFile.isEmpty()) {
                                try {
                                    new File(existingLargeFile).delete();
                                } catch (Throwable ignored) {
                                }
                            }
                            if (existingThumbFile != null && !existingThumbFile.isEmpty()) {
                                try {
                                    new File(existingThumbFile).delete();
                                } catch (Throwable ignored) {
                                }
                            }
                            if (currentCover != null && !currentCover.isEmpty()
                                    && !currentCover.equals(existingLargeFile)) {
                                try {
                                    new File(currentCover).delete();
                                } catch (Throwable ignored) {
                                }
                            }

                            ScraperImage poster = new ScraperImage(ScraperImage.Type.MOVIE_POSTER, movieName);
                            poster.setLargeUrl(targetThumbUrl);
                            poster.setThumbUrl(targetThumbUrl);
                            poster.generateFileNames(mContext);
                            String targetFile = poster.getLargeFile();

                            // Force fresh download
                            if (targetFile != null) {
                                try {
                                    new File(targetFile).delete();
                                } catch (Throwable ignored) {
                                }
                            }
                            boolean downloaded = poster.download(mContext);

                            if (posterRowId > 0) {
                                ContentValues cv = new ContentValues();
                                cv.put(ScraperStore.MoviePosters.LARGE_URL, targetThumbUrl);
                                cv.put(ScraperStore.MoviePosters.THUMB_URL, targetThumbUrl);
                                cv.put(ScraperStore.MoviePosters.LARGE_FILE, targetFile);
                                cv.put(ScraperStore.MoviePosters.THUMB_FILE, poster.getThumbFile());
                                cr.update(ScraperStore.MoviePosters.URI.BASE, cv, "_id=?",
                                        new String[] { String.valueOf(posterRowId) });
                                poster.setId(posterRowId);
                            } else {
                                long newPId = poster.save(mContext, movieId);
                                poster.setId(newPId);
                            }

                            poster.setRemoteId(movieId);
                            poster.setAsDefault(mContext);

                            ContentValues mcv = new ContentValues();
                            mcv.put(ScraperStore.Movie.COVER, targetFile);
                            if (poster.getId() > 0) {
                                mcv.put(ScraperStore.Movie.POSTER_ID, poster.getId());
                            }
                            cr.update(ContentUris.withAppendedId(ScraperStore.Movie.URI.ID, movieId), mcv, null, null);

                            Log.i(TAG, "Repaired movie thumbnail for '" + movieName + "' -> " + targetThumbUrl
                                    + " (downloaded=" + downloaded + ")");
                            anyRepaired = true;
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Error in movie thumbnail repair: " + t.getMessage(), t);
                }

                // 2. TV Shows: ensure every show uses official "thumbnail" (with localized
                // title)
                try (Cursor sc = cr.query(ScraperStore.Show.URI.ALL,
                        new String[] { ScraperStore.Show.ID, ScraperStore.Show.ONLINE_ID, ScraperStore.Show.NAME,
                                ScraperStore.Show.COVER, ScraperStore.Show.POSTER_ID },
                        null, null, null)) {
                    if (sc != null) {
                        int idCol = sc.getColumnIndex(ScraperStore.Show.ID);
                        int onlCol = sc.getColumnIndex(ScraperStore.Show.ONLINE_ID);
                        int nameCol = sc.getColumnIndex(ScraperStore.Show.NAME);
                        int coverCol = sc.getColumnIndex(ScraperStore.Show.COVER);
                        int posterIdCol = sc.getColumnIndex(ScraperStore.Show.POSTER_ID);

                        while (sc.moveToNext()) {
                            long showId = sc.getLong(idCol);
                            long onlineId = sc.getLong(onlCol);
                            String showName = sc.getString(nameCol);
                            String currentCover = sc.getString(coverCol);
                            long currentPosterId = sc.getLong(posterIdCol);

                            if (onlineId <= 0)
                                continue;

                            Map<String, Object> catDoc = (Map<String, Object>) mCatalogCache.get("tv_" + onlineId);
                            if (catDoc == null) {
                                catDoc = TmdbCatalogClient.fetchShowCatalogDoc(onlineId, tmdbKey);
                                if (catDoc != null) {
                                    mCatalogCache.put("tv_" + onlineId, catDoc);
                                }
                            }

                            if (catDoc == null)
                                continue;

                            // Cache textless posterNoLang & backdropNoLang in LucentArtworkCache
                            if (onlineId > 0 && mContext != null) {
                                Object pNoLang = catDoc.get("posterNoLang");
                                if (pNoLang != null && !String.valueOf(pNoLang).trim().isEmpty()
                                        && !"null".equalsIgnoreCase(String.valueOf(pNoLang))) {
                                    String pStr = String.valueOf(pNoLang).trim();
                                    String url = pStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w780" + pStr)
                                            : pStr;
                                    com.archos.mediacenter.video.utils.LucentArtworkCache.setHeroUrl(mContext, "show",
                                            onlineId, true, url);
                                }
                                Object bNoLang = catDoc.get("backdropNoLang");
                                if (bNoLang != null && !String.valueOf(bNoLang).trim().isEmpty()
                                        && !"null".equalsIgnoreCase(String.valueOf(bNoLang))) {
                                    String bStr = String.valueOf(bNoLang).trim();
                                    String url = bStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w1280" + bStr)
                                            : bStr;
                                    com.archos.mediacenter.video.utils.LucentArtworkCache.setHeroUrl(mContext, "show",
                                            onlineId, false, url);
                                }
                            }

                            // Update IMDb ID in SQLite if available
                            Object imdbVal = catDoc.get("imdbId");
                            if (imdbVal != null && !String.valueOf(imdbVal).isEmpty()
                                    && !"null".equalsIgnoreCase(String.valueOf(imdbVal))) {
                                try {
                                    ContentValues icv = new ContentValues();
                                    icv.put(ScraperStore.Show.IMDB_ID, String.valueOf(imdbVal));
                                    cr.update(ContentUris.withAppendedId(ScraperStore.Show.URI.ID, showId), icv, null,
                                            null);
                                } catch (Throwable ignored) {
                                }
                            }

                            Object th = catDoc.get("thumbnail");
                            if (th == null || String.valueOf(th).trim().isEmpty()
                                    || "null".equalsIgnoreCase(String.valueOf(th))) {
                                th = catDoc.get("poster_path");
                            }
                            if (th == null || String.valueOf(th).trim().isEmpty()
                                    || "null".equalsIgnoreCase(String.valueOf(th))) {
                                continue;
                            }

                            String tStr = String.valueOf(th).trim();
                            String targetThumbUrl = tStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + tStr)
                                    : tStr;

                            // Check existing showposters entry
                            String existingUrl = null;
                            String existingLargeFile = null;
                            String existingThumbFile = null;
                            long posterRowId = currentPosterId;

                            try (Cursor pc = cr.query(ScraperStore.ShowPosters.URI.BASE,
                                    new String[] { ScraperStore.ShowPosters.ID, ScraperStore.ShowPosters.LARGE_URL,
                                            ScraperStore.ShowPosters.LARGE_FILE, ScraperStore.ShowPosters.THUMB_FILE },
                                    ScraperStore.ShowPosters.SHOW_ID + "=?", new String[] { String.valueOf(showId) },
                                    null)) {
                                if (pc != null && pc.moveToFirst()) {
                                    posterRowId = pc.getLong(0);
                                    existingUrl = pc.getString(1);
                                    existingLargeFile = pc.getString(2);
                                    existingThumbFile = pc.getString(3);
                                }
                            } catch (Throwable ignored) {
                            }

                            // If URL already matches targetThumbUrl and file exists, no repair needed
                            if (targetThumbUrl.equalsIgnoreCase(existingUrl) && existingLargeFile != null) {
                                File ef = new File(existingLargeFile);
                                if (ef.exists() && ef.length() > 0) {
                                    continue;
                                }
                            }

                            // Need repair: delete old cached files if URL changed
                            if (existingLargeFile != null && !existingLargeFile.isEmpty()) {
                                try {
                                    new File(existingLargeFile).delete();
                                } catch (Throwable ignored) {
                                }
                            }
                            if (existingThumbFile != null && !existingThumbFile.isEmpty()) {
                                try {
                                    new File(existingThumbFile).delete();
                                } catch (Throwable ignored) {
                                }
                            }
                            if (currentCover != null && !currentCover.isEmpty()
                                    && !currentCover.equals(existingLargeFile)) {
                                try {
                                    new File(currentCover).delete();
                                } catch (Throwable ignored) {
                                }
                            }

                            ScraperImage poster = new ScraperImage(ScraperImage.Type.SHOW_POSTER, showName);
                            poster.setLargeUrl(targetThumbUrl);
                            poster.setThumbUrl(targetThumbUrl);
                            poster.generateFileNames(mContext);
                            String targetFile = poster.getLargeFile();

                            // Force fresh download
                            if (targetFile != null) {
                                try {
                                    new File(targetFile).delete();
                                } catch (Throwable ignored) {
                                }
                            }
                            boolean downloaded = poster.download(mContext);

                            if (posterRowId > 0) {
                                ContentValues cv = new ContentValues();
                                cv.put(ScraperStore.ShowPosters.LARGE_URL, targetThumbUrl);
                                cv.put(ScraperStore.ShowPosters.THUMB_URL, targetThumbUrl);
                                cv.put(ScraperStore.ShowPosters.LARGE_FILE, targetFile);
                                cv.put(ScraperStore.ShowPosters.THUMB_FILE, poster.getThumbFile());
                                cr.update(ScraperStore.ShowPosters.URI.BASE, cv, "_id=?",
                                        new String[] { String.valueOf(posterRowId) });
                                poster.setId(posterRowId);
                            } else {
                                long newPId = poster.save(mContext, showId);
                                poster.setId(newPId);
                            }

                            poster.setRemoteId(showId);
                            poster.setAsDefault(mContext);

                            ContentValues scv = new ContentValues();
                            scv.put(ScraperStore.Show.COVER, targetFile);
                            if (poster.getId() > 0) {
                                scv.put(ScraperStore.Show.POSTER_ID, poster.getId());
                            }
                            cr.update(ContentUris.withAppendedId(ScraperStore.Show.URI.ID, showId), scv, null, null);

                            Log.i(TAG, "Repaired show thumbnail for '" + showName + "' -> " + targetThumbUrl
                                    + " (downloaded=" + downloaded + ")");
                            anyRepaired = true;
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Error in show thumbnail repair: " + t.getMessage(), t);
                }

                // 3. Collections: sync official posterPath for all collections from
                // /catalog/collection_{id}
                syncAllCollectionsFromCatalog();

                if (anyRepaired) {
                    Log.i(TAG, "Notifying content observers after repairing thumbnails");
                    cr.notifyChange(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, null);
                    cr.notifyChange(ScraperStore.Movie.URI.ALL, null);
                    cr.notifyChange(ScraperStore.Show.URI.ALL, null);
                    cr.notifyChange(ScraperStore.AllVideos.URI.ALL, null);
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error in repairAndDownloadMissingPostersAsync: " + t.getMessage(), t);
            }
        });
    }

    public boolean isRealUserSignedIn() {
        FirebaseUser user = mAuth.getCurrentUser();
        return user != null && !SERVICE_ACCOUNT_EMAIL.equalsIgnoreCase(user.getEmail());
    }

    @Nullable
    public FirebaseUser getRealCurrentUser() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user != null && SERVICE_ACCOUNT_EMAIL.equalsIgnoreCase(user.getEmail())) {
            return null;
        }
        return user;
    }

    public boolean isServerClaimed(@NonNull String serverId) {
        return mClaimedServers.contains(serverId);
    }

    public void markServerClaimed(@NonNull String serverId, boolean claimed) {
        if (claimed) {
            mClaimedServers.add(serverId);
        } else {
            mClaimedServers.remove(serverId);
        }
    }

    private void registerCatalogInterceptor() {
        com.archos.mediascraper.Scraper.setCatalogInterceptor((fileUri, searchInfo, videoId) -> {
            return resolveOrSaveCatalogDirect(fileUri, searchInfo, videoId);
        });
    }

    public static FirebaseSyncManager getInstance(@NonNull Context context) {
        if (sInstance == null) {
            synchronized (FirebaseSyncManager.class) {
                if (sInstance == null) {
                    sInstance = new FirebaseSyncManager(context);
                }
            }
        }
        return sInstance;
    }

    @Nullable
    public static FirebaseSyncManager getInstance() {
        return sInstance;
    }

    /**
     * Scans all saved storage shortcuts and attaches real-time Firestore listeners
     * for each shared server.
     */
    public void syncAllConfiguredServers() {
        mExecutor.execute(() -> {
            try {
                Cursor cursor = ShortcutDbAdapter.VIDEO.queryAllShortcuts(mContext);
                if (cursor != null) {
                    int pathIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_PATH);
                    while (cursor.moveToNext()) {
                        String path = cursor.getString(pathIdx);
                        if (path != null && !path.isEmpty()) {
                            String serverId = getServerIdForShortcut(path);
                            startServerSync(serverId, path);
                        }
                    }
                    cursor.close();
                }

                // Also check static shortcuts
                java.util.List<ShortcutDb.Shortcut> staticShortcuts = ShortcutDb.STATIC.getAllShortcuts(mContext);
                if (staticShortcuts != null) {
                    for (ShortcutDb.Shortcut sc : staticShortcuts) {
                        if (sc.uri != null && !sc.uri.isEmpty()) {
                            String serverId = getServerIdForShortcut(sc.uri);
                            startServerSync(serverId, sc.uri);
                        }
                    }
                }
                fetchLibraryStats(null);
            } catch (Throwable t) {
                Log.e(TAG, "Error in syncAllConfiguredServers", t);
            }
        });
    }

    /**
     * Performs a synchronous, end-to-end background catalog and file sync.
     * Designed to be called by WorkManager (LucentBackgroundSyncWorker) when the
     * app is in
     * the background, ensuring new movies and episodes are already in SQLite and
     * artwork is cached
     * before the user ever opens the app (Netflix/Instagram instant experience).
     */
    public boolean performBackgroundSyncBlocking() {
        Log.i(TAG, "performBackgroundSyncBlocking: Starting background catalog sync");
        boolean hasChanges = false;
        try {
            // 1. Ensure Firebase Auth
            FirebaseUser user = getRealCurrentUser();
            if (user == null) {
                ensureAuthForCatalog();
            }

            // 2. Refresh user servers from cloud if logged in
            if (user != null) {
                final CountDownLatch latch = new CountDownLatch(1);
                syncUserServersFromCloud(latch::countDown);
                try {
                    latch.await(12, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }
            }

            // 3. Collect all servers to sync
            Map<String, String> serversToSync = getAllServerBases();

            Log.i(TAG, "performBackgroundSyncBlocking: Found " + serversToSync.size() + " server(s) to sync");

            // 4. Fetch and sync files for each server
            for (Map.Entry<String, String> entry : serversToSync.entrySet()) {
                String serverId = entry.getKey();
                String cleanBase = entry.getValue();

                try {
                    // Check server document first (to verify claim and credentials)
                    DocumentSnapshot srvSnap = Tasks.await(
                            mFirestore.collection("servers").document(serverId).get(),
                            8, TimeUnit.SECONDS);
                    if (srvSnap != null && srvSnap.exists()) {
                        syncOrRestoreCredentialsForServer(serverId, cleanBase, srvSnap);
                    }

                    // Query candidates: use delta watermark when available to avoid re-reading
                    // unchanged docs, plus a one-time paginated catchup_v2 pass per server.
                    List<DocumentSnapshot> fileSnaps = new ArrayList<>();
                    long cutoff = getSyncWatermark(serverId, 0L);
                    SharedPreferences wmPrefs = mContext.getSharedPreferences("lucent_sync_watermarks",
                            Context.MODE_PRIVATE);
                    boolean needsCatchup = !wmPrefs.getBoolean("catchup_v2_" + serverId, false);

                    if (cutoff > 0L && !needsCatchup) {
                        try {
                            DocumentSnapshot lastDeltaDoc = null;
                            while (true) {
                                Query deltaQ = mFirestore.collection("servers").document(serverId).collection("files")
                                        .whereGreaterThan("updatedAt", cutoff)
                                        .orderBy("updatedAt", Query.Direction.ASCENDING)
                                        .limit(200);
                                if (lastDeltaDoc != null) {
                                    deltaQ = deltaQ.startAfter(lastDeltaDoc);
                                }
                                QuerySnapshot deltaSnaps = Tasks.await(deltaQ.get(), 10, TimeUnit.SECONDS);
                                if (deltaSnaps == null || deltaSnaps.isEmpty()) {
                                    break;
                                }
                                List<DocumentSnapshot> pageDocs = deltaSnaps.getDocuments();
                                fileSnaps.addAll(pageDocs);
                                updateSyncWatermarkFromDocs(serverId, pageDocs);
                                if (pageDocs.size() < 200) {
                                    break;
                                }
                                lastDeltaDoc = pageDocs.get(pageDocs.size() - 1);
                            }
                        } catch (Throwable t) {
                            Log.e(TAG, "performBackgroundSyncBlocking: delta query failed for server " + serverId, t);
                        }
                    } else {
                        fileSnaps.addAll(fetchCatchupCandidateDocs(serverId, wmPrefs));
                    }

                    if (!fileSnaps.isEmpty()) {
                        Log.i(TAG, "performBackgroundSyncBlocking: Server " + serverId + " has " + fileSnaps.size()
                                + " file(s)");
                        Set<Long> syncedTvShowsInPass = new HashSet<>();
                        for (DocumentSnapshot doc : fileSnaps) {
                            String docId = doc.getId();
                            ServerFileItem item = ServerFileItem.fromMap(doc.getData());
                            if (item == null)
                                continue;
                            if (item.deleted && item.relativePath != null) {
                                String delUri = cleanBase
                                        + (item.relativePath.startsWith("/") ? item.relativePath
                                                : "/" + item.relativePath);
                                if (deleteLocalFileByUri(delUri)) {
                                    hasChanges = true;
                                }
                                continue;
                            }

                            // Hybrid architecture optimization:
                            // For TV Shows, we only need to sync one episode per show during global
                            // background sync
                            // so that the TV Show card and poster appear instantly on the Home/TV screen.
                            // Full episodes for each show are fetched on-demand when the user opens the
                            // show.
                            if (item.isEpisode() && item.showOnlineId != null && item.showOnlineId > 0) {
                                if (syncedTvShowsInPass.contains(item.showOnlineId)) {
                                    continue;
                                }
                                syncedTvShowsInPass.add(item.showOnlineId);
                            }

                            long serverTime = item.dateModified > 0 ? item.dateModified : item.dateAdded;
                            if (serverTime <= 0) {
                                try {
                                    com.google.firebase.Timestamp ts = doc.getTimestamp("createdAt");
                                    if (ts == null)
                                        ts = doc.getTimestamp("serverCreatedAt");
                                    if (ts != null)
                                        serverTime = ts.getSeconds();
                                } catch (Throwable ignored) {
                                }
                            } else if (serverTime > 1000000000000L) {
                                serverTime = serverTime / 1000L;
                            }
                            item.dateAdded = serverTime;
                            item.dateModified = serverTime;

                            String fullUri = null;
                            if (item.relativePath != null && !item.relativePath.trim().isEmpty()
                                    && !"null".equalsIgnoreCase(item.relativePath.trim())) {
                                fullUri = cleanBase + (item.relativePath.startsWith("/") ? item.relativePath
                                        : "/" + item.relativePath);
                            }
                            if (fullUri == null) {
                                fullUri = mFileIdToUriMap.get(docId);
                            }
                            if (fullUri == null && item.isShow() && item.showOnlineId != null
                                    && item.showOnlineId > 0) {
                                fullUri = cleanBase + "/shows/show_" + item.showOnlineId;
                            }

                            if (fullUri != null) {
                                mUriToFileIdMap.put(fullUri, docId);
                                mFileIdToUriMap.put(docId, fullUri);
                                if (syncItemToLocalDb(item, fullUri, cleanBase)) {
                                    hasChanges = true;
                                }
                            }
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Error syncing server " + serverId + " in background: " + t.getMessage());
                }
            }

            // 5. Pre-cache collections in the background
            try {
                syncAllCollectionsFromCatalog();
            } catch (Throwable ignored) {
            }

            if (hasChanges) {
                scheduleContentResolverNotify();
            }
        } catch (Throwable t) {
            Log.e(TAG, "Error in performBackgroundSyncBlocking: " + t.getMessage(), t);
        }
        return hasChanges;
    }

    /**
     * Resolves all configured cloud servers and mapped local shortcut paths.
     */
    public Map<String, String> getAllServerBases() {
        Map<String, String> serversToSync = new HashMap<>(mConfiguredServers);
        try {
            Cursor cursor = ShortcutDbAdapter.VIDEO.queryAllShortcuts(mContext);
            if (cursor != null) {
                int pathIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_PATH);
                while (cursor.moveToNext()) {
                    String path = cursor.getString(pathIdx);
                    if (path != null && !path.isEmpty()) {
                        String serverId = getServerIdForShortcut(path);
                        if (serverId != null) {
                            String cleanBase = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
                            serversToSync.put(serverId, cleanBase);
                        }
                    }
                }
                cursor.close();
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error querying shortcuts: " + t.getMessage());
        }

        try {
            List<ShortcutDb.Shortcut> staticShortcuts = ShortcutDb.STATIC.getAllShortcuts(mContext);
            if (staticShortcuts != null) {
                for (ShortcutDb.Shortcut sc : staticShortcuts) {
                    if (sc.uri != null && !sc.uri.isEmpty()) {
                        String serverId = getServerIdForShortcut(sc.uri);
                        if (serverId != null) {
                            String cleanBase = sc.uri.endsWith("/") ? sc.uri.substring(0, sc.uri.length() - 1) : sc.uri;
                            serversToSync.put(serverId, cleanBase);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error querying static shortcuts: " + t.getMessage());
        }
        return serversToSync;
    }

    /**
     * Hybrid On-Demand Episode Sync:
     * Fetches all episodes for a specific TV show directly from Firestore
     * /servers/{serverId}/files
     * where showOnlineId == targetShowOnlineId, inserts/updates them in local
     * SQLite, and notifies
     * onComplete so the UI updates instantly.
     */
    public interface EpisodeFetchCallback {
        void onResult(int fetchedCount, int totalInSeason, boolean hasMore);
    }

    private final Set<String> mFullyFetchedSeasons = java.util.Collections.synchronizedSet(new HashSet<>());
    private final Set<Long> mPrefetchedShows = java.util.Collections.synchronizedSet(new HashSet<>());
    private final Set<Long> mDiscoveredShowSeasons = java.util.Collections.synchronizedSet(new HashSet<>());

    public int getCachedWatchedCountForShow(long showOnlineId) {
        if (showOnlineId <= 0)
            return 0;
        String prefix = "show_" + showOnlineId + "_s";
        int count = 0;
        for (Map.Entry<String, UserWatchState> e : mMediaWatchCache.entrySet()) {
            if (e.getKey().startsWith(prefix) && e.getValue() != null && e.getValue().isFullyWatched()) {
                count++;
            }
        }
        return count;
    }

    /**
     * Prefetches all episodes of a show's active season (Season 1 by default,
     * or the current/next watching season based on watch history) once per session.
     */
    public void prefetchActiveSeasonForShow(final long showOnlineId, final int totalSeasons) {
        if (showOnlineId <= 0 || !mPrefetchedShows.add(showOnlineId)) {
            return;
        }
        String prefix = "show_" + showOnlineId + "_s";
        int maxWatchedSeason = 0;
        int inProgressSeason = 0;
        for (Map.Entry<String, UserWatchState> e : mMediaWatchCache.entrySet()) {
            if (!e.getKey().startsWith(prefix))
                continue;
            UserWatchState st = e.getValue();
            if (st == null || st.season <= 0)
                continue;
            if (st.isFullyWatched()) {
                if (st.season > maxWatchedSeason) {
                    maxWatchedSeason = st.season;
                }
            } else if (st.bookmark > 0) {
                if (inProgressSeason == 0 || st.season < inProgressSeason) {
                    inProgressSeason = st.season;
                }
            }
        }
        int targetSeason = 1;
        if (inProgressSeason > 0) {
            targetSeason = inProgressSeason;
        } else if (maxWatchedSeason > 0) {
            int maxKnown = Math.max(1, totalSeasons);
            targetSeason = Math.min(maxWatchedSeason + 1, maxKnown);
        }
        if (!isSeasonFullyFetched(showOnlineId, targetSeason)) {
            fetchEpisodesForShowSeasonPaged(showOnlineId, targetSeason, 1, Integer.MAX_VALUE,
                    (EpisodeFetchCallback) null);
        }
    }

    public boolean isSeasonFullyFetched(long showOnlineId, int seasonNumber) {
        if (showOnlineId <= 0 || seasonNumber < 0)
            return false;
        String key = showOnlineId + "_s" + seasonNumber;
        return mFullyFetchedSeasons.contains(key);
    }

    public void markSeasonFullyFetched(long showOnlineId, int seasonNumber) {
        if (showOnlineId <= 0 || seasonNumber < 0)
            return;
        String key = showOnlineId + "_s" + seasonNumber;
        mFullyFetchedSeasons.add(key);
    }

    /**
     * Checks if SQLite already contains real playable episodes for a given show and
     * season.
     * Strictly excludes synthetic folder placeholders.
     */
    public boolean hasEpisodesInSqlite(final long showOnlineId, final int seasonNumber) {
        if (showOnlineId <= 0)
            return false;
        try {
            ContentResolver cr = mContext.getContentResolver();
            String sel = "(" + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ? OR "
                    + VideoStore.Video.VideoColumns.SCRAPER_ONLINE_ID + " = ?)";
            List<String> selArgs = new ArrayList<>();
            selArgs.add(String.valueOf(showOnlineId));
            selArgs.add(String.valueOf(showOnlineId));
            if (seasonNumber >= 0) {
                sel += " AND " + VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " = ?";
                selArgs.add(String.valueOf(seasonNumber));
            }
            sel += " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/'";
            sel += " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%'";
            sel += " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
            try (Cursor epc = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { "count(*)" }, sel, selArgs.toArray(new String[0]), null)) {
                if (epc != null && epc.moveToFirst() && epc.getInt(0) > 0) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Ensures the show document and its season stubs are synced into SQLite from
     * Firestore.
     */
    /**
     * Ensures the show document (or all seasons if show_<id> is missing) is synced
     * into local SQLite. Guarded by an in-memory session set and a 24h
     * SharedPreferences
     * TTL so repeated opens do not spike Firestore reads.
     */
    public void ensureShowDocSynced(final long showOnlineId, @Nullable final Runnable onComplete) {
        if (showOnlineId <= 0) {
            if (onComplete != null)
                new Handler(Looper.getMainLooper()).post(onComplete);
            return;
        }
        if (!mDiscoveredShowSeasons.add(showOnlineId)) {
            if (onComplete != null)
                new Handler(Looper.getMainLooper()).post(onComplete);
            return;
        }
        mExecutor.execute(() -> {
            try {
                SharedPreferences prefs = null;
                try {
                    prefs = mContext.getSharedPreferences("lucent_fetched_seasons", Context.MODE_PRIVATE);
                    long lastDiscovered = prefs.getLong("show_discovered_" + showOnlineId, 0L);
                    if (lastDiscovered > 0 && (System.currentTimeMillis() - lastDiscovered) < 24L * 60L * 60L * 1000L
                            && hasEpisodesInSqlite(showOnlineId, -1)) {
                        Log.d(TAG, "ensureShowDocSynced: show " + showOnlineId
                                + " already discovered within 24h. Skipping Firestore.");
                        return;
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "ensureShowDocSynced: prefs check failed for show " + showOnlineId, t);
                }

                Map<String, String> servers = getAllServerBases();
                boolean discoveredAny = false;
                for (Map.Entry<String, String> entry : servers.entrySet()) {
                    String serverId = entry.getKey();
                    String cleanBase = entry.getValue();
                    com.google.firebase.firestore.DocumentReference showDocRef = mFirestore
                            .collection("servers").document(serverId)
                            .collection("files").document("show_" + showOnlineId);
                    DocumentSnapshot snap = Tasks.await(showDocRef.get(), 6, TimeUnit.SECONDS);
                    if (snap != null && snap.exists()) {
                        if (processDocumentSnapshots(java.util.Collections.singletonList(snap), cleanBase)) {
                            scheduleContentResolverNotify();
                        }
                        discoveredAny = true;
                        break;
                    }

                    // Fallback: show_<id> document is missing in Firestore (e.g. Mahabharat 60550).
                    // Run a single bounded query for episodes of this show so missing seasons are
                    // discovered.
                    Log.w(TAG, "ensureShowDocSynced: show_" + showOnlineId
                            + " missing in Firestore for server " + serverId + "; running bounded episode discovery");
                    QuerySnapshot epSnaps = null;
                    try {
                        epSnaps = Tasks.await(
                                mFirestore.collection("servers").document(serverId)
                                        .collection("files")
                                        .whereEqualTo("showOnlineId", showOnlineId)
                                        .limit(250)
                                        .get(),
                                12, TimeUnit.SECONDS);
                        if (epSnaps == null || epSnaps.isEmpty()) {
                            epSnaps = Tasks.await(
                                    mFirestore.collection("servers").document(serverId)
                                            .collection("files")
                                            .whereEqualTo("showOnlineId", String.valueOf(showOnlineId))
                                            .limit(250)
                                            .get(),
                                    10, TimeUnit.SECONDS);
                        }
                    } catch (Throwable qt) {
                        Log.e(TAG, "ensureShowDocSynced: episode discovery query failed for show "
                                + showOnlineId + " on server " + serverId, qt);
                    }

                    if (epSnaps != null && !epSnaps.isEmpty()) {
                        List<DocumentSnapshot> epDocs = epSnaps.getDocuments();
                        Log.i(TAG, "ensureShowDocSynced: discovered " + epDocs.size()
                                + " doc(s) for show " + showOnlineId + " on server " + serverId);
                        if (processDocumentSnapshots(epDocs, cleanBase)) {
                            scheduleContentResolverNotify();
                        }
                        if (epDocs.size() < 250) {
                            Set<Integer> seasonsFound = new HashSet<>();
                            for (DocumentSnapshot d : epDocs) {
                                Object sObj = d.get("episodeSeason");
                                if (sObj instanceof Number) {
                                    seasonsFound.add(((Number) sObj).intValue());
                                } else if (sObj instanceof String) {
                                    try {
                                        seasonsFound.add(Integer.parseInt((String) sObj));
                                    } catch (NumberFormatException ignored) {
                                    }
                                }
                            }
                            for (int s : seasonsFound) {
                                markSeasonFullyFetched(showOnlineId, s);
                            }
                        }
                        discoveredAny = true;
                        break;
                    } else {
                        Log.w(TAG, "ensureShowDocSynced: no episode docs found in Firestore for show "
                                + showOnlineId + " on server " + serverId);
                    }
                }
                if (discoveredAny && prefs != null) {
                    prefs.edit().putLong("show_discovered_" + showOnlineId, System.currentTimeMillis()).apply();
                }
            } catch (Throwable t) {
                Log.e(TAG, "ensureShowDocSynced failed for show " + showOnlineId + ": " + t.getMessage(), t);
            } finally {
                if (onComplete != null) {
                    new Handler(Looper.getMainLooper()).post(onComplete);
                }
            }
        });
    }

    /**
     * Lazy-loads episodes for a specific TV show season on-demand from Firestore in
     * pages (e.g. 1-25).
     * If episodes already exist in SQLite and the season is fully fetched, loads
     * directly from SQLite.
     */
    public void fetchEpisodesForShowSeasonPaged(final long showOnlineId, final int seasonNumber,
            final int offset, final int limit, @Nullable final EpisodeFetchCallback callback) {
        if (showOnlineId <= 0) {
            if (callback != null) {
                new Handler(Looper.getMainLooper()).post(() -> callback.onResult(0, 0, false));
            }
            return;
        }

        mExecutor.execute(() -> {
            int fetchedCount = 0;
            int totalInSeason = 0;
            boolean hasMore = false;
            boolean hasChanges = false;

            try {
                // If offset == 1 and season is already marked fully fetched and exists in
                // SQLite, skip Firestore!
                if (offset <= 1 && seasonNumber >= 0 && isSeasonFullyFetched(showOnlineId, seasonNumber)) {
                    try {
                        ContentResolver cr = mContext.getContentResolver();
                        String sel = "(" + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ? OR "
                                + VideoStore.Video.VideoColumns.SCRAPER_ONLINE_ID + " = ?) AND "
                                + VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " = ? AND "
                                + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/' AND "
                                + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%' AND "
                                + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
                        try (Cursor epc = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                                new String[] { "count(*)" }, sel,
                                new String[] { String.valueOf(showOnlineId), String.valueOf(showOnlineId),
                                        String.valueOf(seasonNumber) },
                                null)) {
                            if (epc != null && epc.moveToFirst() && epc.getInt(0) > 0) {
                                int existingCount = epc.getInt(0);
                                Log.i(TAG, "fetchEpisodesForShowSeasonPaged: SQLite already has " + existingCount
                                        + " episodes for show " + showOnlineId + " s" + seasonNumber
                                        + ". Skipping Firestore.");
                                if (callback != null) {
                                    new Handler(Looper.getMainLooper())
                                            .post(() -> callback.onResult(existingCount, existingCount, false));
                                }
                                return;
                            }
                        }
                        mFullyFetchedSeasons.remove(showOnlineId + "_s" + seasonNumber);
                        try {
                            SharedPreferences prefs = mContext.getSharedPreferences("lucent_fetched_seasons",
                                    Context.MODE_PRIVATE);
                            prefs.edit().remove(showOnlineId + "_s" + seasonNumber).apply();
                        } catch (Throwable ignored) {
                        }
                    } catch (Throwable ignored) {
                    }
                }

                Map<String, String> serversToSync = getAllServerBases();
                Log.i(TAG, "fetchEpisodesForShowSeasonPaged: showOnlineId=" + showOnlineId + " season="
                        + seasonNumber + " offset=" + offset + " limit=" + limit + " across " + serversToSync.size()
                        + " server(s)");

                for (Map.Entry<String, String> entry : serversToSync.entrySet()) {
                    String serverId = entry.getKey();
                    String cleanBase = entry.getValue();

                    try {
                        // Ensure the show document itself is synced into SQLite if missing
                        String showRelPath = null;
                        try {
                            com.google.firebase.firestore.DocumentReference showDocRef = mFirestore
                                    .collection("servers").document(serverId)
                                    .collection("files").document("show_" + showOnlineId);
                            DocumentSnapshot showSnap = Tasks.await(showDocRef.get(), 6, TimeUnit.SECONDS);
                            if (showSnap != null && showSnap.exists()) {
                                showRelPath = showSnap.getString("relativePath");
                                processDocumentSnapshots(java.util.Collections.singletonList(showSnap), cleanBase);
                            }
                        } catch (Throwable ignored) {
                        }

                        Query query = mFirestore.collection("servers").document(serverId)
                                .collection("files")
                                .whereEqualTo("showOnlineId", showOnlineId);

                        if (seasonNumber >= 0) {
                            query = query.whereEqualTo("episodeSeason", seasonNumber);
                        }

                        QuerySnapshot snaps = Tasks.await(query.get(), 12, TimeUnit.SECONDS);

                        if (snaps == null || snaps.isEmpty()) {
                            // Try type fallbacks (Integer, Long, String)
                            try {
                                Query strQ = mFirestore.collection("servers").document(serverId)
                                        .collection("files")
                                        .whereEqualTo("showOnlineId", String.valueOf(showOnlineId));
                                if (seasonNumber >= 0) {
                                    strQ = strQ.whereEqualTo("episodeSeason", seasonNumber);
                                }
                                QuerySnapshot strSnaps = Tasks.await(strQ.get(), 10, TimeUnit.SECONDS);
                                if (strSnaps != null && !strSnaps.isEmpty()) {
                                    snaps = strSnaps;
                                } else if (seasonNumber >= 0) {
                                    Query strSQ = mFirestore.collection("servers").document(serverId)
                                            .collection("files")
                                            .whereEqualTo("showOnlineId", showOnlineId)
                                            .whereEqualTo("episodeSeason", String.valueOf(seasonNumber));
                                    QuerySnapshot strSSnaps = Tasks.await(strSQ.get(), 10, TimeUnit.SECONDS);
                                    if (strSSnaps != null && !strSSnaps.isEmpty()) {
                                        snaps = strSSnaps;
                                    } else {
                                        Query allStrQ = mFirestore.collection("servers").document(serverId)
                                                .collection("files")
                                                .whereEqualTo("showOnlineId", String.valueOf(showOnlineId))
                                                .whereEqualTo("episodeSeason", String.valueOf(seasonNumber));
                                        QuerySnapshot allStrSnaps = Tasks.await(allStrQ.get(), 10, TimeUnit.SECONDS);
                                        if (allStrSnaps != null && !allStrSnaps.isEmpty()) {
                                            snaps = allStrSnaps;
                                        }
                                    }
                                }
                            } catch (Throwable qt) {
                                Log.e(TAG, "fetchEpisodesForShowSeasonPaged: string fallback query failed for show "
                                        + showOnlineId + " s" + seasonNumber, qt);
                            }
                        }

                        List<DocumentSnapshot> allDocs = new ArrayList<>();
                        if (snaps != null && !snaps.isEmpty()) {
                            for (DocumentSnapshot doc : snaps.getDocuments()) {
                                String path = doc.getString("relativePath");
                                if (path == null)
                                    path = doc.getString("relative_path");
                                // Filter out synthetic folder/season stubs
                                if (path != null && (path.contains("/season_") || path.contains("#season"))) {
                                    continue;
                                }
                                allDocs.add(doc);
                            }
                        }

                        // Fallback B: If requested season has <= 1 match on showOnlineId (e.g. episodes
                        // lack
                        // showOnlineId in Firestore like One Piece S1-S10 or 3 Body Problem
                        // S1E1/E3-E8),
                        // query by show's relativePath prefix and filter to the requested season first.
                        List<DocumentSnapshot> anyPathMatches = new ArrayList<>();
                        if (allDocs.size() <= 1 && showRelPath != null && !showRelPath.isEmpty()) {
                            try {
                                String prefix = showRelPath.endsWith("/") ? showRelPath : (showRelPath + "/");
                                String endPrefix = prefix.substring(0, prefix.length() - 1) + "0";
                                Query pathQ = mFirestore.collection("servers").document(serverId)
                                        .collection("files")
                                        .whereGreaterThanOrEqualTo("relativePath", prefix)
                                        .whereLessThan("relativePath", endPrefix);
                                QuerySnapshot pathSnaps = Tasks.await(pathQ.get(), 12, TimeUnit.SECONDS);
                                if (pathSnaps != null && !pathSnaps.isEmpty()) {
                                    java.util.Set<String> existingIds = new java.util.HashSet<>();
                                    for (DocumentSnapshot d : allDocs) {
                                        existingIds.add(d.getId());
                                    }
                                    for (DocumentSnapshot doc : pathSnaps.getDocuments()) {
                                        if (existingIds.contains(doc.getId()))
                                            continue;
                                        if (!"episode".equals(doc.getString("type")))
                                            continue;
                                        String path = doc.getString("relativePath");
                                        if (path != null && (path.contains("/season_") || path.contains("#season")))
                                            continue;
                                        anyPathMatches.add(doc);
                                        if (seasonNumber >= 0) {
                                            Long es = doc.getLong("episodeSeason");
                                            if (es != null && es == seasonNumber) {
                                                allDocs.add(doc);
                                            }
                                        } else {
                                            allDocs.add(doc);
                                        }
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }

                        // Fallback A: If requested season still has no real episodes, query all seasons
                        // for showOnlineId
                        // (or use anyPathMatches from relativePath)
                        if (allDocs.isEmpty() && seasonNumber >= 0) {
                            try {
                                Query anySeasonQ = mFirestore.collection("servers").document(serverId)
                                        .collection("files")
                                        .whereEqualTo("showOnlineId", showOnlineId);
                                QuerySnapshot anySnaps = Tasks.await(anySeasonQ.get(), 12, TimeUnit.SECONDS);
                                if (anySnaps != null && !anySnaps.isEmpty()) {
                                    for (DocumentSnapshot doc : anySnaps.getDocuments()) {
                                        if ("show".equals(doc.getString("type")))
                                            continue;
                                        String path = doc.getString("relativePath");
                                        if (path == null)
                                            path = doc.getString("relative_path");
                                        if (path != null && (path.contains("/season_") || path.contains("#season")))
                                            continue;
                                        allDocs.add(doc);
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                            if (allDocs.isEmpty() && !anyPathMatches.isEmpty()) {
                                allDocs.addAll(anyPathMatches);
                            }
                        }

                        if (!allDocs.isEmpty()) {
                            allDocs.sort((a, b) -> {
                                Long sA = a.getLong("episodeSeason");
                                Long sB = b.getLong("episodeSeason");
                                int sCmp = Long.compare(sA != null ? sA : 0L, sB != null ? sB : 0L);
                                if (sCmp != 0)
                                    return sCmp;
                                Long epA = a.getLong("episodeNumber");
                                Long epB = b.getLong("episodeNumber");
                                if (epA == null) {
                                    Object oA = a.get("episodeNumber");
                                    if (oA != null)
                                        try {
                                            epA = Long.parseLong(oA.toString());
                                        } catch (Throwable ignored) {
                                        }
                                }
                                if (epB == null) {
                                    Object oB = b.get("episodeNumber");
                                    if (oB != null)
                                        try {
                                            epB = Long.parseLong(oB.toString());
                                        } catch (Throwable ignored) {
                                        }
                                }
                                long valA = (epA != null) ? epA : 0L;
                                long valB = (epB != null) ? epB : 0L;
                                return Long.compare(valA, valB);
                            });

                            totalInSeason = Math.max(totalInSeason, allDocs.size());
                            int startIdx = Math.max(0, offset - 1);
                            if (startIdx < allDocs.size()) {
                                int endIdx = Math.min(allDocs.size(), startIdx + limit);
                                List<DocumentSnapshot> pageDocs = allDocs.subList(startIdx, endIdx);
                                fetchedCount += pageDocs.size();
                                hasMore = (endIdx < allDocs.size());

                                if (processDocumentSnapshots(pageDocs, cleanBase, showOnlineId)) {
                                    hasChanges = true;
                                }

                                if (!hasMore && seasonNumber >= 0 && !allDocs.isEmpty()) {
                                    markSeasonFullyFetched(showOnlineId, seasonNumber);
                                }
                            }
                        }
                    } catch (Throwable t) {
                        Log.w(TAG,
                                "fetchEpisodesForShowSeasonPaged error on server " + serverId + ": " + t.getMessage());
                    }
                }

                if (hasChanges) {
                    scheduleContentResolverNotify();
                }
            } catch (Throwable t) {
                Log.e(TAG, "fetchEpisodesForShowSeasonPaged failed: " + t.getMessage(), t);
            } finally {
                final int fCount = fetchedCount;
                final int fTotal = totalInSeason;
                final boolean fHasMore = hasMore;
                if (callback != null) {
                    new Handler(Looper.getMainLooper()).post(() -> callback.onResult(fCount, fTotal, fHasMore));
                }
            }
        });
    }

    public void fetchEpisodesForShowSeasonPaged(final long showOnlineId, final int seasonNumber,
            final int offset, final int limit, @Nullable final Runnable onComplete) {
        fetchEpisodesForShowSeasonPaged(showOnlineId, seasonNumber, offset, limit,
                (fetchedCount, totalInSeason, hasMore) -> {
                    if (onComplete != null)
                        onComplete.run();
                });
    }

    public void fetchEpisodesForShowSeasonOnDemand(final long showOnlineId, final int seasonNumber,
            @Nullable final Runnable onComplete) {
        fetchEpisodesForShowSeasonPaged(showOnlineId, seasonNumber > 0 ? seasonNumber : 1, 1, 25, onComplete);
    }

    public void fetchEpisodesForShowOnDemand(final long showOnlineId, @Nullable final Runnable onComplete) {
        fetchEpisodesForShowSeasonPaged(showOnlineId, 1, 1, 25, onComplete);
    }

    /**
     * Returns the persistent Cloud Server ID for a given shortcut base URI.
     * If not already assigned, generates a deterministic ID.
     */
    public String getServerIdForShortcut(@NonNull String shortcutUri) {
        android.content.SharedPreferences prefs = mContext.getSharedPreferences("lucent_server_ids",
                Context.MODE_PRIVATE);

        // 1. Direct match
        String serverId = prefs.getString(shortcutUri, null);
        if (serverId != null)
            return serverId;

        Uri uri = Uri.parse(shortcutUri);
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "file";
        String host = uri.getHost() != null ? uri.getHost().toLowerCase() : "";
        int port = uri.getPort();
        String path = uri.getPath() != null ? uri.getPath() : "";
        while (path.endsWith("/") && path.length() > 0) {
            path = path.substring(0, path.length() - 1);
        }

        // 2. Check normalized variations already mapped
        String normProto = ("http".equals(scheme)) ? "webdav" : (("https".equals(scheme)) ? "webdavs" : scheme);
        String cleanUri = normProto + "://" + host + (port != -1 ? ":" + port : "") + path;
        serverId = prefs.getString(cleanUri, null);
        if (serverId != null) {
            prefs.edit().putString(shortcutUri, serverId).apply();
            return serverId;
        }

        // 3. Check if any existing entry has the same host and port
        java.util.Map<String, ?> all = prefs.getAll();
        if (all != null) {
            for (java.util.Map.Entry<String, ?> entry : all.entrySet()) {
                if (entry.getValue() instanceof String && !entry.getKey().startsWith("srv_")) {
                    try {
                        Uri entryUri = Uri.parse(entry.getKey());
                        if (host.equalsIgnoreCase(entryUri.getHost())
                                && (port == entryUri.getPort() || port == -1 || entryUri.getPort() == -1)) {
                            String existingId = (String) entry.getValue();
                            if (!TextUtils.isEmpty(existingId)) {
                                prefs.edit().putString(shortcutUri, existingId).putString(cleanUri, existingId).apply();
                                return existingId;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        // 4. Generate deterministic ID
        serverId = ServerIdGenerator.generateDeterministicId(
                scheme,
                host.isEmpty() ? "localhost" : host,
                port,
                path);
        prefs.edit().putString(shortcutUri, serverId).putString(cleanUri, serverId).apply();
        Log.i(TAG, "Generated deterministic Server ID for " + shortcutUri + " -> " + serverId);
        return serverId;
    }

    /**
     * Manually pairs a shortcut URI with an existing shared Server ID (e.g. from
     * family invite).
     */
    public void setServerIdForShortcut(@NonNull String shortcutUri, @NonNull String serverId) {
        android.content.SharedPreferences prefs = mContext.getSharedPreferences("lucent_server_ids",
                Context.MODE_PRIVATE);
        String oldId = prefs.getString(shortcutUri, null);
        if (oldId != null && !oldId.equals(serverId)) {
            stopServerSync(oldId);
        }

        Uri uri = Uri.parse(shortcutUri);
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "webdav";
        String host = uri.getHost() != null ? uri.getHost().toLowerCase() : "";
        int port = uri.getPort();
        String path = uri.getPath() != null ? uri.getPath() : "";
        while (path.endsWith("/") && path.length() > 0) {
            path = path.substring(0, path.length() - 1);
        }

        String normProto = ("http".equals(scheme)) ? "webdav" : (("https".equals(scheme)) ? "webdavs" : scheme);
        String cleanUri = normProto + "://" + host + (port != -1 ? ":" + port : "") + path;

        prefs.edit().putString(shortcutUri, serverId)
                .putString(cleanUri, serverId)
                .putString(cleanUri + "/", serverId)
                .apply();
        startServerSync(serverId, shortcutUri);
    }

    /**
     * Attaches a real-time Firestore listener to a shared server's file
     * sub-collection.
     *
     * @param serverId      Unique server ID (e.g. srv_3a9f8b1c...)
     * @param serverBaseUri Local client root URI (e.g.
     *                      "webdav://user:pass@host:port/path" or
     *                      "smb://192.168.1.50/share")
     */
    public synchronized void startServerSync(@NonNull String serverId, @NonNull String serverBaseUri) {
        String cleanBase = serverBaseUri.endsWith("/") ? serverBaseUri.substring(0, serverBaseUri.length() - 1)
                : serverBaseUri;
        mConfiguredServers.put(serverId, cleanBase);

        if (mServerListeners.containsKey(serverId)) {
            Log.d(TAG, "Sync listener already active for server: " + serverId);
            return;
        }

        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance()
                    .subscribeToTopic("server_" + serverId)
                    .addOnSuccessListener(v -> Log.i(TAG, "Subscribed to FCM topic: server_" + serverId))
                    .addOnFailureListener(
                            e -> Log.w(TAG, "FCM topic subscribe failed for " + serverId + ": " + e.getMessage()));
        } catch (Throwable ignored) {
        }

        Log.i(TAG, "Checking claim and member status for server: " + serverId + " (Base URI: " + serverBaseUri + ")");
        mFirestore.collection("servers").document(serverId).get()
                .addOnSuccessListener(snap -> {
                    if (snap != null && snap.exists()) {
                        String cloudBaseUri = snap.getString("baseUri");
                        String effectiveBase = cleanBase;
                        if (!TextUtils.isEmpty(cloudBaseUri)) {
                            Uri cloudUri = Uri.parse(cloudBaseUri);
                            String cloudPath = cloudUri.getPath();
                            if (cloudPath != null && cloudPath.length() > 1 && !"/".equals(cloudPath)) {
                                effectiveBase = cloudBaseUri.endsWith("/")
                                        ? cloudBaseUri.substring(0, cloudBaseUri.length() - 1)
                                        : cloudBaseUri;
                            }
                        }
                        mConfiguredServers.put(serverId, effectiveBase);
                        syncOrRestoreCredentialsForServer(serverId, effectiveBase, snap);

                        FirebaseUser curUser = getRealCurrentUser();
                        String curUid = curUser != null ? curUser.getUid() : null;
                        String curEmail = (curUser != null && curUser.getEmail() != null)
                                ? curUser.getEmail().toLowerCase().trim()
                                : null;

                        String adminUid = snap.getString("adminUid");
                        if (TextUtils.isEmpty(adminUid))
                            adminUid = snap.getString("ownerUid");
                        java.util.List<String> adminUids = (java.util.List<String>) snap.get("adminUids");
                        java.util.List<String> adminEmails = (java.util.List<String>) snap.get("adminEmails");
                        java.util.List<String> memberUids = (java.util.List<String>) snap.get("memberUids");
                        java.util.List<String> memberEmails = (java.util.List<String>) snap.get("memberEmails");

                        boolean isAdmin = (!TextUtils.isEmpty(adminUid) && curUid != null && curUid.equals(adminUid))
                                || (adminUids != null && curUid != null && adminUids.contains(curUid))
                                || (adminEmails != null && curEmail != null && adminEmails.contains(curEmail));

                        boolean isMember = (memberUids != null && curUid != null && memberUids.contains(curUid))
                                || (memberEmails != null && curEmail != null && memberEmails.contains(curEmail));

                        boolean isClaimed = !TextUtils.isEmpty(adminUid) || (adminUids != null && !adminUids.isEmpty());

                        if (isClaimed || isMember || isAdmin) {
                            Log.i(TAG, "Server " + serverId + " is active (isAdmin=" + isAdmin + ", isMember="
                                    + isMember + "). Attaching real-time sync listeners.");
                            mClaimedServers.add(serverId);
                            attachListener(serverId, effectiveBase);
                            attachServerMembershipListener(serverId, effectiveBase);
                        } else {
                            Log.i(TAG, "Server " + serverId + " is unclaimed in Firestore. Skipping cloud files sync.");
                            mClaimedServers.remove(serverId);
                        }
                    } else {
                        Log.i(TAG, "Server " + serverId + " does not exist in Firestore. Skipping cloud files sync.");
                        mClaimedServers.remove(serverId);
                    }
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Could not verify claim status for server " + serverId + ": " + e.getMessage());
                });
    }

    public interface CategoryPageCallback {
        void onPageLoaded(int countLoaded, boolean hasMore);
    }

    private final Map<String, DocumentSnapshot> mLastSnapshots = new HashMap<>();

    public void resetCategoryPagination() {
        mLastSnapshots.clear();
    }

    public static final int CATEGORY_RECENT = 1;
    public static final int CATEGORY_MOVIES = 2;
    public static final int CATEGORY_TV_SHOWS = 3;
    public static final int CATEGORY_ANIME = 4;

    /**
     * Lazy-load pagination for "All >" categories (Movies, TV Shows, Recent) and
     * horizontal shelves.
     * Fetches only pageSize (max 30) items at a time from Firestore on-demand and
     * saves them into SQLite.
     * Never performs multi-batch 500-doc scans so Firebase read costs remain
     * minimal.
     */
    public void fetchCategoryPageFromCloud(int categoryType, int pageSize, @NonNull CategoryPageCallback callback) {
        mExecutor.execute(() -> {
            try {
                Map<String, String> servers = getAllServerBases();
                if (servers.isEmpty()) {
                    mMainHandler.post(() -> callback.onPageLoaded(0, false));
                    return;
                }

                int totalLoaded = 0;
                boolean anyHasMore = false;
                int fetchSize = (pageSize > 0) ? Math.min(pageSize, 30) : 30;

                for (Map.Entry<String, String> entry : servers.entrySet()) {
                    String serverId = entry.getKey();
                    String cleanBase = entry.getValue();
                    String cacheKey = serverId + "_" + categoryType;
                    DocumentSnapshot lastSnap = mLastSnapshots.get(cacheKey);

                    Query query;
                    if (categoryType == CATEGORY_MOVIES) {
                        query = mFirestore.collection("servers").document(serverId).collection("files")
                                .whereEqualTo("type", "movie")
                                .orderBy("createdAt", Query.Direction.DESCENDING);
                    } else if (categoryType == CATEGORY_TV_SHOWS) {
                        query = mFirestore.collection("servers").document(serverId).collection("files")
                                .whereEqualTo("type", "show");
                    } else if (categoryType == CATEGORY_ANIME) {
                        query = mFirestore.collection("servers").document(serverId).collection("files")
                                .whereEqualTo("isAnime", true)
                                .orderBy("createdAt", Query.Direction.DESCENDING);
                    } else {
                        query = mFirestore.collection("servers").document(serverId).collection("files")
                                .whereIn("type", java.util.Arrays.asList("movie", "show"))
                                .orderBy("createdAt", Query.Direction.DESCENDING);
                    }

                    if (lastSnap != null) {
                        query = query.startAfter(lastSnap);
                    }
                    query = query.limit(fetchSize);

                    try {
                        QuerySnapshot snaps = Tasks.await(query.get(), 8, TimeUnit.SECONDS);

                        if (snaps != null && !snaps.isEmpty()) {
                            List<DocumentSnapshot> docs = snaps.getDocuments();
                            DocumentSnapshot newLastSnap = docs.get(docs.size() - 1);
                            mLastSnapshots.put(cacheKey, newLastSnap);

                            if (processDocumentSnapshots(docs, cleanBase)) {
                                totalLoaded += docs.size();
                            } else {
                                totalLoaded += docs.size();
                            }

                            if (docs.size() >= fetchSize) {
                                anyHasMore = true;
                            }
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "fetchCategoryPageFromCloud error for server " + serverId + ": " + t.getMessage());
                    }
                }

                if (totalLoaded > 0) {
                    scheduleContentResolverNotify();
                }

                final int finalLoaded = totalLoaded;
                final boolean finalHasMore = anyHasMore;
                mMainHandler.post(() -> callback.onPageLoaded(finalLoaded, finalHasMore));
            } catch (Throwable t) {
                Log.e(TAG, "Error in fetchCategoryPageFromCloud", t);
                mMainHandler.post(() -> callback.onPageLoaded(0, false));
            }
        });
    }

    public interface LibraryStatsCallback {
        void onStatsLoaded(int movieCount, int seriesCount);
    }

    private static final String PREFS_LIBRARY_STATS = "lucent_library_stats";
    private static final String KEY_TOTAL_MOVIES = "pref_total_movies";
    private static final String KEY_TOTAL_SERIES = "pref_total_shows";

    public int getCachedMovieCount() {
        if (mContext == null)
            return 0;
        return mContext.getSharedPreferences(PREFS_LIBRARY_STATS, Context.MODE_PRIVATE)
                .getInt(KEY_TOTAL_MOVIES, 0);
    }

    public int getCachedSeriesCount() {
        if (mContext == null)
            return 0;
        return mContext.getSharedPreferences(PREFS_LIBRARY_STATS, Context.MODE_PRIVATE)
                .getInt(KEY_TOTAL_SERIES, 0);
    }

    public Set<String> getAllServerIds() {
        Set<String> ids = new HashSet<>(mConfiguredServers.keySet());
        for (String sId : getAllServerBases().keySet()) {
            if (sId != null && !sId.isEmpty()) {
                ids.add(sId);
            }
        }
        if (mContext != null) {
            SharedPreferences prefs = mContext.getSharedPreferences("lucent_server_ids", Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                if (e.getValue() instanceof String) {
                    String val = (String) e.getValue();
                    if (val.startsWith("srv_")) {
                        ids.add(val);
                    }
                }
            }
        }
        return ids;
    }

    /**
     * Queries Firestore directly using AggregateQuery to count total movies and
     * shows
     * in the cloud library without downloading full documents.
     */
    private int getLocalSqliteSeriesCount() {
        if (mContext == null) {
            return 0;
        }
        try (Cursor c = mContext.getContentResolver().query(
                VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                new String[] { "COUNT(DISTINCT " + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + ")" },
                VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " IS NOT NULL AND "
                        + VideoStore.Video.VideoColumns.ARCHOS_HIDE_FILE + " = 0",
                null,
                null)) {
            if (c != null && c.moveToFirst()) {
                return c.getInt(0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "getLocalSqliteSeriesCount failed: " + t.getMessage());
        }
        return 0;
    }

    public void fetchLibraryStats(@Nullable final LibraryStatsCallback callback) {
        final int cachedMovies = getCachedMovieCount();
        final int cachedShows = getCachedSeriesCount();
        if (callback != null && (cachedMovies > 0 || cachedShows > 0)) {
            mMainHandler.post(() -> callback.onStatsLoaded(cachedMovies, cachedShows));
        }

        mExecutor.execute(() -> {
            try {
                Set<String> serverIds = getAllServerIds();
                if (serverIds.isEmpty()) {
                    return;
                }

                int totalMovies = 0;
                int totalShows = 0;

                for (String serverId : serverIds) {
                    if (TextUtils.isEmpty(serverId))
                        continue;
                    try {
                        AggregateQuery movieCountQuery = mFirestore.collection("servers")
                                .document(serverId)
                                .collection("files")
                                .whereEqualTo("type", "movie")
                                .count();
                        AggregateQuery showCountQuery = mFirestore.collection("servers")
                                .document(serverId)
                                .collection("files")
                                .whereEqualTo("type", "show")
                                .count();

                        AggregateQuerySnapshot movieSnap = Tasks.await(
                                movieCountQuery.get(AggregateSource.SERVER), 8, TimeUnit.SECONDS);
                        AggregateQuerySnapshot showSnap = Tasks.await(
                                showCountQuery.get(AggregateSource.SERVER), 8, TimeUnit.SECONDS);

                        if (movieSnap != null) {
                            totalMovies += (int) movieSnap.getCount();
                        }
                        if (showSnap != null) {
                            totalShows += (int) showSnap.getCount();
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "Error fetching aggregate count for server " + serverId + ": " + t.getMessage());
                    }
                }

                // Include local SQLite distinct show count so episode-only shows without a
                // show_<id> document in Firestore (e.g. Mahabharat) are not undercounted.
                int sqliteShows = getLocalSqliteSeriesCount();
                if (sqliteShows > totalShows) {
                    totalShows = sqliteShows;
                }

                if (totalMovies > 0 || totalShows > 0) {
                    if (mContext != null) {
                        mContext.getSharedPreferences(PREFS_LIBRARY_STATS, Context.MODE_PRIVATE)
                                .edit()
                                .putInt(KEY_TOTAL_MOVIES, totalMovies)
                                .putInt(KEY_TOTAL_SERIES, totalShows)
                                .apply();
                    }
                    final int finalM = totalMovies;
                    final int finalS = totalShows;
                    if (callback != null) {
                        mMainHandler.post(() -> callback.onStatsLoaded(finalM, finalS));
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error in fetchLibraryStats: " + t.getMessage());
            }
        });
    }

    /**
     * Searches cloud files for titles matching the search query on-demand and syncs
     * matches to SQLite.
     * Invoked by LucentSearchActivity to surface media present in Firestore but not
     * yet cached locally.
     */
    public void searchCloudFilesAndSync(@NonNull String queryText, @NonNull Runnable onComplete) {
        final String q = queryText.trim();
        if (q.length() < 3) {
            mMainHandler.post(onComplete);
            return;
        }
        mExecutor.execute(() -> {
            try {
                Map<String, String> servers = getAllServerBases();
                if (servers.isEmpty()) {
                    mMainHandler.post(onComplete);
                    return;
                }
                String qLower = q.toLowerCase(Locale.ROOT);
                boolean anySynced = false;

                for (Map.Entry<String, String> entry : servers.entrySet()) {
                    String serverId = entry.getKey();
                    String cleanBase = entry.getValue();

                    java.util.LinkedHashMap<String, DocumentSnapshot> candidateDocs = new java.util.LinkedHashMap<>();
                    try {
                        QuerySnapshot showSnaps = Tasks.await(
                                mFirestore.collection("servers").document(serverId).collection("files")
                                        .whereEqualTo("type", "show")
                                        .limit(500)
                                        .get(),
                                8, TimeUnit.SECONDS);
                        if (showSnaps != null) {
                            for (DocumentSnapshot d : showSnaps.getDocuments())
                                candidateDocs.put(d.getId(), d);
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        QuerySnapshot movieSnaps = Tasks.await(
                                mFirestore.collection("servers").document(serverId).collection("files")
                                        .whereEqualTo("type", "movie")
                                        .limit(500)
                                        .get(),
                                8, TimeUnit.SECONDS);
                        if (movieSnaps != null) {
                            for (DocumentSnapshot d : movieSnaps.getDocuments())
                                candidateDocs.put(d.getId(), d);
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        QuerySnapshot snaps = Tasks.await(
                                mFirestore.collection("servers").document(serverId).collection("files")
                                        .limit(200)
                                        .get(),
                                6, TimeUnit.SECONDS);
                        if (snaps != null) {
                            for (DocumentSnapshot d : snaps.getDocuments())
                                candidateDocs.put(d.getId(), d);
                        }
                    } catch (Throwable ignored) {
                    }

                    if (!candidateDocs.isEmpty()) {
                        List<DocumentSnapshot> matches = new ArrayList<>();
                        for (DocumentSnapshot doc : candidateDocs.values()) {
                            String title = doc.getString("title");
                            String name = doc.getString("name");
                            String dispName = doc.getString("displayName");
                            String relPath = doc.getString("relativePath");
                            String showTitle = doc.getString("showTitle");
                            Long tmdbId = doc.getLong("tmdbId");
                            String tmdbStr = tmdbId != null ? String.valueOf(tmdbId) : null;

                            if ((title != null && title.toLowerCase(Locale.ROOT).contains(qLower)) ||
                                    (name != null && name.toLowerCase(Locale.ROOT).contains(qLower)) ||
                                    (dispName != null && dispName.toLowerCase(Locale.ROOT).contains(qLower)) ||
                                    (relPath != null && relPath.toLowerCase(Locale.ROOT).contains(qLower)) ||
                                    (showTitle != null && showTitle.toLowerCase(Locale.ROOT).contains(qLower)) ||
                                    (tmdbStr != null && tmdbStr.contains(qLower))) {
                                matches.add(doc);
                            }
                        }

                        if (!matches.isEmpty()) {
                            processDocumentSnapshots(matches, cleanBase);
                            anySynced = true;
                        }
                    }
                }

                if (anySynced) {
                    scheduleContentResolverNotify();
                }
            } catch (Throwable t) {
                Log.w(TAG, "searchCloudFilesAndSync error: " + t.getMessage());
            } finally {
                mMainHandler.post(onComplete);
            }
        });
    }

    /**
     * Strips username, password, and userinfo from a server URI so it matches
     * the sanitized format stored in SQLite files table.
     */
    public static String stripCredentialsFromUri(String uriString) {
        if (uriString == null)
            return null;
        try {
            Uri uri = Uri.parse(uriString);
            String userInfo = uri.getUserInfo();
            if (userInfo != null && !userInfo.isEmpty()) {
                String authority = uri.getAuthority();
                if (authority != null && authority.contains("@")) {
                    String cleanAuthority = authority.substring(authority.indexOf('@') + 1);
                    return uri.buildUpon().encodedAuthority(cleanAuthority).build().toString();
                }
            }
        } catch (Throwable ignored) {
        }
        return uriString;
    }

    public int getLocalFileCountForServer(String serverBaseUri) {
        if (mContext == null || serverBaseUri == null)
            return 0;
        ContentResolver cr = mContext.getContentResolver();
        Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
        String clean = stripCredentialsFromUri(serverBaseUri);
        if (clean != null && clean.endsWith("/"))
            clean = clean.substring(0, clean.length() - 1);

        try (Cursor cursor = cr.query(rawFilesUri, new String[] { "count(*)" },
                VideoStore.MediaColumns.DATA + " LIKE ?",
                new String[] { clean + "%" }, null)) {
            if (cursor != null && cursor.moveToFirst() && cursor.getInt(0) > 0) {
                return cursor.getInt(0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "getLocalFileCountForServer error: " + t.getMessage());
        }

        if (clean != null && !clean.equals(serverBaseUri)) {
            try (Cursor cursor = cr.query(rawFilesUri, new String[] { "count(*)" },
                    VideoStore.MediaColumns.DATA + " LIKE ?",
                    new String[] { serverBaseUri + "%" }, null)) {
                if (cursor != null && cursor.moveToFirst() && cursor.getInt(0) > 0) {
                    return cursor.getInt(0);
                }
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    public long getLatestTimestampForServer(String serverBaseUri) {
        if (mContext == null || serverBaseUri == null)
            return 0;
        ContentResolver cr = mContext.getContentResolver();
        Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
        String clean = stripCredentialsFromUri(serverBaseUri);
        if (clean != null && clean.endsWith("/"))
            clean = clean.substring(0, clean.length() - 1);

        try (Cursor cursor = cr.query(rawFilesUri, new String[] { "MAX(" + VideoStore.MediaColumns.DATE_ADDED + ")" },
                VideoStore.MediaColumns.DATA + " LIKE ?",
                new String[] { clean + "%" }, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                long sec = cursor.getLong(0);
                if (sec > 0)
                    return sec > 1000000000000L ? sec : sec * 1000L;
            }
        } catch (Throwable t) {
            Log.w(TAG, "getLatestTimestampForServer error: " + t.getMessage());
        }

        if (clean != null && !clean.equals(serverBaseUri)) {
            try (Cursor cursor = cr.query(rawFilesUri,
                    new String[] { "MAX(" + VideoStore.MediaColumns.DATE_ADDED + ")" },
                    VideoStore.MediaColumns.DATA + " LIKE ?",
                    new String[] { serverBaseUri + "%" }, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    long sec = cursor.getLong(0);
                    if (sec > 0)
                        return sec > 1000000000000L ? sec : sec * 1000L;
                }
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    private boolean hasLocalSearchMatches(String query) {
        if (mContext == null)
            return false;
        try (Cursor c = mContext.getContentResolver().query(
                VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                new String[] { VideoStore.Video.VideoColumns._ID },
                VideoStore.MediaColumns.TITLE + " LIKE ? OR " + VideoStore.Video.VideoColumns.SCRAPER_TITLE + " LIKE ?",
                new String[] { "%" + query + "%", "%" + query + "%" }, null)) {
            return c != null && c.getCount() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private long getSyncWatermark(@NonNull String serverId, long fallbackTimestamp) {
        long fbMs = fallbackTimestamp > 1000000000000L ? fallbackTimestamp
                : (fallbackTimestamp > 0 ? fallbackTimestamp * 1000L : 0L);
        try {
            SharedPreferences sp = mContext.getSharedPreferences("lucent_sync_watermarks", Context.MODE_PRIVATE);
            long saved = sp.getLong("wm_" + serverId, 0L);
            return Math.max(saved, fbMs);
        } catch (Throwable ignored) {
            return fbMs;
        }
    }

    private void updateSyncWatermarkFromDocs(@NonNull String serverId, @NonNull List<DocumentSnapshot> docs) {
        long maxUpdatedAt = 0L;
        for (DocumentSnapshot doc : docs) {
            try {
                Long u = doc.getLong("updatedAt");
                if (u != null && u > maxUpdatedAt) {
                    maxUpdatedAt = u;
                }
            } catch (Throwable ignored) {
            }
        }
        if (maxUpdatedAt > 0L) {
            try {
                SharedPreferences sp = mContext.getSharedPreferences("lucent_sync_watermarks", Context.MODE_PRIVATE);
                long prev = sp.getLong("wm_" + serverId, 0L);
                if (maxUpdatedAt > prev) {
                    sp.edit().putLong("wm_" + serverId, maxUpdatedAt).apply();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Lightweight delta-only sync across configured servers for pull-to-refresh.
     * Queries only documents with updatedAt > local watermark (0 doc reads if
     * unchanged).
     */
    public void quickDeltaSyncAllServers(@Nullable Runnable onComplete) {
        if (mFirestore == null || mConfiguredServers.isEmpty()) {
            if (onComplete != null) {
                mMainHandler.post(onComplete);
            }
            return;
        }
        final java.util.concurrent.atomic.AtomicInteger pending = new java.util.concurrent.atomic.AtomicInteger(0);
        for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
            String serverId = entry.getKey();
            String cleanBase = entry.getValue();
            if (!TextUtils.isEmpty(serverId) && !TextUtils.isEmpty(cleanBase)) {
                pending.addAndGet(2);
                Runnable finishOne = () -> {
                    if (pending.decrementAndGet() <= 0 && onComplete != null) {
                        mMainHandler.post(onComplete);
                    }
                };
                syncRecentFilesForManualRefresh(serverId, cleanBase, finishOne);
                pruneDeletedRecentLocalFiles(serverId, cleanBase, finishOne);
            }
        }
        if (pending.get() == 0 && onComplete != null) {
            mMainHandler.post(onComplete);
        }
    }

    /**
     * Lightweight manual pull-to-refresh check: queries at most the 20 most
     * recently
     * updated Firestore docs for the server so any file already in Firestore but
     * missing
     * locally becomes visible immediately without a full collection scan.
     */
    private void syncRecentFilesForManualRefresh(@NonNull String serverId, @NonNull String cleanBase,
            @Nullable Runnable onDone) {
        if (mFirestore == null || !isServerClaimed(serverId)) {
            if (onDone != null)
                onDone.run();
            return;
        }
        mFirestore.collection("servers").document(serverId).collection("files")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(20)
                .get()
                .addOnSuccessListener(snaps -> {
                    if (snaps != null && !snaps.isEmpty()) {
                        List<DocumentSnapshot> docs = snaps.getDocuments();
                        mExecutor.execute(() -> {
                            try {
                                if (processDocumentSnapshots(docs, cleanBase)) {
                                    scheduleContentResolverNotify();
                                }
                                updateSyncWatermarkFromDocs(serverId, docs);
                            } finally {
                                if (onDone != null)
                                    onDone.run();
                            }
                        });
                    } else if (onDone != null) {
                        onDone.run();
                    }
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "syncRecentFilesForManualRefresh failed for " + serverId + ": " + e.getMessage());
                    if (onDone != null)
                        onDone.run();
                });
    }

    /**
     * Checks the top 20 newest local files for this server against Firestore on
     * manual
     * pull-to-refresh, removing any file that was deleted or renamed in Firestore.
     */
    private void pruneDeletedRecentLocalFiles(@NonNull String serverId, @NonNull String cleanBase,
            @Nullable Runnable onDone) {
        if (mFirestore == null || !isServerClaimed(serverId)) {
            if (onDone != null)
                onDone.run();
            return;
        }
        mExecutor.execute(() -> {
            try {
                ContentResolver cr = mContext.getContentResolver();
                Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
                String basePrefix = cleanBase.endsWith("/") ? cleanBase.substring(0, cleanBase.length() - 1)
                        : cleanBase;
                List<Long> idsToCheck = new ArrayList<>();
                List<String> urisToCheck = new ArrayList<>();
                try (Cursor c = cr.query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] { VideoStore.Video.VideoColumns._ID, VideoStore.MediaColumns.DATA },
                        VideoStore.MediaColumns.DATA + " LIKE ?",
                        new String[] { basePrefix + "/%" },
                        VideoStore.MediaColumns.DATE_ADDED + " DESC")) {
                    if (c != null) {
                        while (c.moveToNext() && idsToCheck.size() < 20) {
                            String uri = c.getString(1);
                            if (TextUtils.isEmpty(uri) || uri.contains("/season_") || uri.contains("#season")) {
                                continue;
                            }
                            idsToCheck.add(c.getLong(0));
                            urisToCheck.add(uri);
                        }
                    }
                }
                // Also check any watch-history stub rows (_size = 1MB) that may have fallen
                // below top 20
                try (Cursor cStub = cr.query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] { VideoStore.Video.VideoColumns._ID, VideoStore.MediaColumns.DATA },
                        VideoStore.MediaColumns.DATA + " LIKE ? AND " + VideoStore.MediaColumns.SIZE + " = ?",
                        new String[] { basePrefix + "/%", String.valueOf(1024L * 1024L) },
                        VideoStore.MediaColumns.DATE_ADDED + " DESC")) {
                    if (cStub != null) {
                        int addedStubs = 0;
                        while (cStub.moveToNext() && addedStubs < 20) {
                            long sid = cStub.getLong(0);
                            String suri = cStub.getString(1);
                            if (!idsToCheck.contains(sid) && !TextUtils.isEmpty(suri)
                                    && !suri.contains("/season_") && !suri.contains("#season")) {
                                idsToCheck.add(sid);
                                urisToCheck.add(suri);
                                addedStubs++;
                            }
                        }
                    }
                }
                boolean anyDeleted = false;
                for (int i = 0; i < idsToCheck.size(); i++) {
                    long rowId = idsToCheck.get(i);
                    String dataUri = urisToCheck.get(i);
                    if (TextUtils.isEmpty(dataUri) || !dataUri.startsWith(basePrefix))
                        continue;
                    String relPath = dataUri.substring(basePrefix.length());
                    if (!relPath.startsWith("/"))
                        relPath = "/" + relPath;
                    String docId = generateFileId(relPath);
                    try {
                        DocumentSnapshot snap = Tasks.await(
                                mFirestore.collection("servers").document(serverId)
                                        .collection("files").document(docId)
                                        .get(com.google.firebase.firestore.Source.SERVER),
                                5, TimeUnit.SECONDS);
                        boolean isGhostDoc = snap != null && snap.exists()
                                && !Boolean.TRUE.equals(snap.getBoolean("deleted"))
                                && TextUtils.isEmpty(snap.getString("relativePath"))
                                && TextUtils.isEmpty(snap.getString("relative_path"));
                        if (snap != null
                                && (!snap.exists() || Boolean.TRUE.equals(snap.getBoolean("deleted")) || isGhostDoc)) {
                            boolean existsAlt = false;
                            if (!snap.exists() && relPath.startsWith("/webdav/family_ott/")) {
                                String altRel = relPath.substring("/webdav/family_ott".length());
                                DocumentSnapshot altSnap = Tasks.await(
                                        mFirestore.collection("servers").document(serverId)
                                                .collection("files").document(generateFileId(altRel))
                                                .get(com.google.firebase.firestore.Source.SERVER),
                                        5, TimeUnit.SECONDS);
                                if (altSnap != null && altSnap.exists()
                                        && !Boolean.TRUE.equals(altSnap.getBoolean("deleted"))
                                        && (!TextUtils.isEmpty(altSnap.getString("relativePath"))
                                                || !TextUtils.isEmpty(altSnap.getString("relative_path")))) {
                                    existsAlt = true;
                                }
                            }
                            if (!existsAlt) {
                                if (isGhostDoc) {
                                    try {
                                        snap.getReference().delete();
                                    } catch (Throwable ignored) {
                                    }
                                }
                                boolean deletedLocal = deleteLocalFileByUri(dataUri, rowId);
                                purgeStaleWatchState(docId, dataUri);
                                Log.i(TAG, "pruneDeletedRecentLocalFiles: deleteLocal=" + deletedLocal
                                        + " rowId=" + rowId + " docId=" + docId + " uri=" + dataUri);
                                if (deletedLocal) {
                                    anyDeleted = true;
                                }
                            } else if (dataUri.contains("Vaulted Halls")) {
                                Log.i(TAG, "pruneDeletedRecentLocalFiles: kept (existsAlt=true) rowId="
                                        + rowId + " docId=" + docId);
                            }
                        } else if (dataUri.contains("Vaulted Halls")) {
                            Log.i(TAG, "pruneDeletedRecentLocalFiles: kept rowId=" + rowId
                                    + " docId=" + docId
                                    + " exists=" + (snap != null && snap.exists())
                                    + " deleted=" + (snap != null ? snap.getBoolean("deleted") : null)
                                    + " relPath=" + (snap != null ? snap.getString("relativePath") : null)
                                    + " rel_path=" + (snap != null ? snap.getString("relative_path") : null));
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "pruneDeletedRecentLocalFiles: check failed rowId=" + rowId
                                + " docId=" + docId + " err=" + t.getMessage());
                    }
                }
                Log.i(TAG, "pruneDeletedRecentLocalFiles: Checked " + idsToCheck.size()
                        + " recent file(s) for " + serverId + ", anyDeleted=" + anyDeleted);
                if (anyDeleted) {
                    scheduleContentResolverNotify();
                }
            } catch (Throwable t) {
                Log.w(TAG, "pruneDeletedRecentLocalFiles error: " + t.getMessage());
            } finally {
                if (onDone != null)
                    onDone.run();
            }
        });
    }

    private void syncDeltaHomeFiles(@NonNull String serverId, @NonNull String cleanBase, long latestTimestampMs) {
        mExecutor.execute(() -> {
            try {
                SharedPreferences sp = mContext.getSharedPreferences("lucent_sync_watermarks", Context.MODE_PRIVATE);
                String bfKey = "backfill_animes_movies_v1_" + serverId;
                if (!sp.getBoolean(bfKey, false)) {
                    sp.edit().putBoolean(bfKey, true).apply();
                    mFirestore.collection("servers").document(serverId).collection("files")
                            .whereEqualTo("type", "movie")
                            .orderBy("createdAt", Query.Direction.DESCENDING)
                            .limit(25)
                            .get()
                            .addOnSuccessListener(bfSnaps -> {
                                if (bfSnaps != null && !bfSnaps.isEmpty()) {
                                    List<DocumentSnapshot> bfDocs = bfSnaps.getDocuments();
                                    mExecutor.execute(() -> {
                                        if (processDocumentSnapshots(bfDocs, cleanBase)) {
                                            scheduleContentResolverNotify();
                                        }
                                    });
                                }
                            });
                }
                String restoreDatesKey = "restore_dates_v1_" + serverId;
                if (!sp.getBoolean(restoreDatesKey, false)) {
                    sp.edit().putBoolean(restoreDatesKey, true).apply();
                    mExecutor.execute(() -> {
                        try {
                            List<DocumentSnapshot> restoreDocs = new ArrayList<>();
                            try {
                                QuerySnapshot sSnaps = Tasks.await(
                                        mFirestore.collection("servers").document(serverId).collection("files")
                                                .whereEqualTo("type", "show").limit(50).get(),
                                        10, TimeUnit.SECONDS);
                                if (sSnaps != null)
                                    restoreDocs.addAll(sSnaps.getDocuments());
                            } catch (Throwable ignored) {
                            }
                            try {
                                QuerySnapshot mSnaps = Tasks.await(
                                        mFirestore.collection("servers").document(serverId).collection("files")
                                                .whereEqualTo("type", "movie")
                                                .orderBy("createdAt", Query.Direction.DESCENDING)
                                                .limit(50).get(),
                                        10, TimeUnit.SECONDS);
                                if (mSnaps != null)
                                    restoreDocs.addAll(mSnaps.getDocuments());
                            } catch (Throwable ignored) {
                            }
                            try {
                                QuerySnapshot eSnaps = Tasks.await(
                                        mFirestore.collection("servers").document(serverId).collection("files")
                                                .whereEqualTo("type", "episode")
                                                .orderBy("createdAt", Query.Direction.DESCENDING)
                                                .limit(100).get(),
                                        10, TimeUnit.SECONDS);
                                if (eSnaps != null)
                                    restoreDocs.addAll(eSnaps.getDocuments());
                            } catch (Throwable ignored) {
                            }
                            if (!restoreDocs.isEmpty()) {
                                // Only reset flooded dates once real server timestamps are in hand
                                ContentResolver cr = mContext.getContentResolver();
                                Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
                                ContentValues resetCv = new ContentValues();
                                resetCv.put(VideoStore.MediaColumns.DATE_ADDED, 1000000000L);
                                int resetCount = cr.update(rawFilesUri, resetCv,
                                        VideoStore.MediaColumns.DATE_ADDED + " >= ?",
                                        new String[] { "1796625000" });
                                Log.i(TAG, "restore_dates_v1: Reset " + resetCount + " flooded date_added row(s)");
                                processDocumentSnapshots(restoreDocs, cleanBase);
                                scheduleContentResolverNotify();
                            }
                        } catch (Throwable t) {
                            Log.w(TAG, "restore_dates_v1 error: " + t.getMessage());
                        }
                    });
                }
                long cutoff = getSyncWatermark(serverId, latestTimestampMs);
                if (cutoff <= 0)
                    return;
                mFirestore.collection("servers").document(serverId).collection("files")
                        .whereGreaterThan("updatedAt", cutoff)
                        .orderBy("updatedAt", Query.Direction.DESCENDING)
                        .limit(30)
                        .get()
                        .addOnSuccessListener(snaps -> {
                            if (snaps != null && !snaps.isEmpty()) {
                                List<DocumentSnapshot> docs = snaps.getDocuments();
                                Log.i(TAG,
                                        "syncDeltaHomeFiles: Found " + docs.size() + " new/updated file(s) for server "
                                                + serverId);
                                mExecutor.execute(() -> {
                                    if (processDocumentSnapshots(docs, cleanBase)) {
                                        scheduleContentResolverNotify();
                                    }
                                    updateSyncWatermarkFromDocs(serverId, docs);
                                });
                            } else {
                                Log.i(TAG, "syncDeltaHomeFiles: 0 new/updated files in cloud for server " + serverId
                                        + " (up to date!)");
                            }
                        })
                        .addOnFailureListener(e -> {
                            Log.w(TAG, "syncDeltaHomeFiles failed: " + e.getMessage());
                        });
            } catch (Throwable t) {
                Log.w(TAG, "syncDeltaHomeFiles error for " + serverId + ": " + t.getMessage());
            }
        });
    }

    /**
     * Initial fast-start sync for first-time server connections.
     * Fetches balanced initial items (recent movies and recent shows) to render the
     * home screen
     * and saves them to SQLite.
     * Never performs background bulk downloads. Further items are fetched
     * on-demand.
     */
    private List<DocumentSnapshot> fetchCatchupCandidateDocs(@NonNull String serverId,
            @NonNull SharedPreferences wmPrefs) {
        List<DocumentSnapshot> fileSnaps = new ArrayList<>();
        boolean allQueriesSucceeded = true;

        try {
            DocumentSnapshot lastShow = null;
            while (true) {
                Query showQ = mFirestore.collection("servers").document(serverId).collection("files")
                        .whereEqualTo("type", "show")
                        .limit(200);
                if (lastShow != null) {
                    showQ = showQ.startAfter(lastShow);
                }
                QuerySnapshot showSnaps = Tasks.await(showQ.get(), 10, TimeUnit.SECONDS);
                if (showSnaps == null || showSnaps.isEmpty()) {
                    break;
                }
                List<DocumentSnapshot> pageDocs = showSnaps.getDocuments();
                fileSnaps.addAll(pageDocs);
                if (pageDocs.size() < 200) {
                    break;
                }
                lastShow = pageDocs.get(pageDocs.size() - 1);
            }
        } catch (Throwable t) {
            allQueriesSucceeded = false;
            Log.e(TAG, "fetchCatchupCandidateDocs: show query failed for server " + serverId, t);
        }

        try {
            DocumentSnapshot lastMovie = null;
            while (true) {
                Query movieQ = mFirestore.collection("servers").document(serverId).collection("files")
                        .whereEqualTo("type", "movie")
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(200);
                if (lastMovie != null) {
                    movieQ = movieQ.startAfter(lastMovie);
                }
                QuerySnapshot movieSnaps = Tasks.await(movieQ.get(), 10, TimeUnit.SECONDS);
                if (movieSnaps == null || movieSnaps.isEmpty()) {
                    break;
                }
                List<DocumentSnapshot> pageDocs = movieSnaps.getDocuments();
                fileSnaps.addAll(pageDocs);
                if (pageDocs.size() < 200) {
                    break;
                }
                lastMovie = pageDocs.get(pageDocs.size() - 1);
            }
        } catch (Throwable t) {
            allQueriesSucceeded = false;
            Log.e(TAG, "fetchCatchupCandidateDocs: movie query failed for server " + serverId, t);
        }

        try {
            Set<Long> seenShowIds = new HashSet<>();
            DocumentSnapshot lastEp = null;
            while (true) {
                Query epQ = mFirestore.collection("servers").document(serverId).collection("files")
                        .whereEqualTo("type", "episode")
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(300);
                if (lastEp != null) {
                    epQ = epQ.startAfter(lastEp);
                }
                QuerySnapshot epSnaps = Tasks.await(epQ.get(), 12, TimeUnit.SECONDS);
                if (epSnaps == null || epSnaps.isEmpty()) {
                    break;
                }
                List<DocumentSnapshot> pageDocs = epSnaps.getDocuments();
                for (DocumentSnapshot ed : pageDocs) {
                    Long sId = ed.getLong("showOnlineId");
                    if (sId != null && sId > 0) {
                        if (!seenShowIds.contains(sId)) {
                            seenShowIds.add(sId);
                            fileSnaps.add(ed);
                        }
                    } else {
                        fileSnaps.add(ed);
                    }
                }
                if (pageDocs.size() < 300) {
                    break;
                }
                lastEp = pageDocs.get(pageDocs.size() - 1);
            }
        } catch (Throwable t) {
            allQueriesSucceeded = false;
            Log.e(TAG, "fetchCatchupCandidateDocs: episode query failed for server " + serverId, t);
        }

        if (!fileSnaps.isEmpty()) {
            updateSyncWatermarkFromDocs(serverId, fileSnaps);
        }
        if (allQueriesSucceeded) {
            wmPrefs.edit().putBoolean("catchup_v2_" + serverId, true).apply();
            Log.i(TAG, "fetchCatchupCandidateDocs: completed catchup_v2 for server " + serverId
                    + " (" + fileSnaps.size() + " candidate docs)");
        }
        return fileSnaps;
    }

    public void syncInitialHomeFiles(@NonNull String serverId, @NonNull String cleanBase) {
        mExecutor.execute(() -> {
            try {
                int localCount = getLocalFileCountForServer(cleanBase);
                long latestTimestampMs = getLatestTimestampForServer(cleanBase);

                ContentResolver cr = mContext.getContentResolver();
                int localShowCount = 0;
                try (Cursor sc = cr.query(ScraperStore.Show.URI.ALL, new String[] { "count(*)" }, null, null, null)) {
                    if (sc != null && sc.moveToFirst())
                        localShowCount = sc.getInt(0);
                } catch (Throwable ignored) {
                }

                int localMovieCount = 0;
                try (Cursor mc = cr.query(ScraperStore.Movie.URI.ALL, new String[] { "count(*)" }, null, null, null)) {
                    if (mc != null && mc.moveToFirst())
                        localMovieCount = mc.getInt(0);
                } catch (Throwable ignored) {
                }

                Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");

                // Ensure all season stubs have media_type = 3 so they appear in video view,
                // AllTvshowsLoader & SeasonsLoader
                try {
                    ContentValues fixMt = new ContentValues();
                    fixMt.put(VideoStore.Files.FileColumns.MEDIA_TYPE, VideoStore.Files.FileColumns.MEDIA_TYPE_VIDEO);
                    int fixed = cr.update(rawFilesUri, fixMt,
                            VideoStore.MediaColumns.DATA + " LIKE '%/season/_%' ESCAPE '/' AND ("
                                    + VideoStore.Files.FileColumns.MEDIA_TYPE + " IS NULL OR "
                                    + VideoStore.Files.FileColumns.MEDIA_TYPE + " != 3)",
                            null);
                    if (fixed > 0) {
                        Log.i(TAG, "Fixed media_type=3 for " + fixed + " season stubs");
                    }

                    // Keep base show folders at media_type = 0 so they don't leak into video view
                    // as unscraped videos
                    ContentValues fixFolderMt = new ContentValues();
                    fixFolderMt.put(VideoStore.Files.FileColumns.MEDIA_TYPE, 0);
                    cr.update(rawFilesUri, fixFolderMt,
                            "(" + VideoStore.MediaColumns.DATA + " LIKE '%/shows/%' OR "
                                    + VideoStore.MediaColumns.DATA + " LIKE '%/Shows/%' OR "
                                    + VideoStore.MediaColumns.DATA + " LIKE '%/Animes/%') AND "
                                    + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/' AND "
                                    + VideoStore.MediaColumns.DATA + " NOT LIKE '%.mkv' AND "
                                    + VideoStore.MediaColumns.DATA + " NOT LIKE '%.mp4' AND "
                                    + VideoStore.MediaColumns.DATA + " NOT LIKE '%.avi' AND "
                                    + VideoStore.MediaColumns.DATA + " NOT LIKE '%.ts' AND "
                                    + VideoStore.Files.FileColumns.MEDIA_TYPE + " = 3",
                            null);
                } catch (Throwable t) {
                    Log.w(TAG, "Error fixing season stub media_type: " + t.getMessage());
                }

                int seasonStubCount = 0;
                try (Cursor sc = cr.query(rawFilesUri, new String[] { "count(*)" },
                        VideoStore.MediaColumns.DATA + " LIKE '%/season/_%' ESCAPE '/' AND "
                                + VideoStore.Files.FileColumns.MEDIA_TYPE + " = 3",
                        null, null)) {
                    if (sc != null && sc.moveToFirst())
                        seasonStubCount = sc.getInt(0);
                } catch (Throwable ignored) {
                }

                int localEpCount = 0;
                try (Cursor ec = cr.query(rawFilesUri, new String[] { "count(*)" },
                        VideoStore.Files.FileColumns.MEDIA_TYPE + " = 3 AND "
                                + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/' AND ("
                                + VideoStore.MediaColumns.DATA + " LIKE '%/Shows/%' OR "
                                + VideoStore.MediaColumns.DATA + " LIKE '%/shows/%' OR "
                                + VideoStore.MediaColumns.DATA + " LIKE '%/Animes/%')",
                        null, null)) {
                    if (ec != null && ec.moveToFirst())
                        localEpCount = ec.getInt(0);
                } catch (Throwable ignored) {
                }

                // 0. If local SQLite already has movies, shows, and episodes populated, skip
                // initial mass fetch, but run one-time catchup_v2 if not yet completed, then delta sync
                if (localShowCount >= 18 && localMovieCount >= 20 && localEpCount >= 6 && seasonStubCount >= 50) {
                    SharedPreferences wmPrefs = mContext.getSharedPreferences("lucent_sync_watermarks",
                            Context.MODE_PRIVATE);
                    if (!wmPrefs.getBoolean("catchup_v2_" + serverId, false)) {
                        Log.i(TAG, "syncInitialHomeFiles: running one-time catchup_v2 for server " + serverId);
                        List<DocumentSnapshot> catchupDocs = fetchCatchupCandidateDocs(serverId, wmPrefs);
                        if (!catchupDocs.isEmpty() && processDocumentSnapshots(catchupDocs, cleanBase)) {
                            scheduleContentResolverNotify();
                        }
                        fetchLibraryStats(null);
                        return;
                    }
                    Log.i(TAG, "syncInitialHomeFiles: SQLite already populated (" + localMovieCount + " movies, "
                            + localShowCount + " shows, " + localEpCount + " eps, " + seasonStubCount
                            + " season stubs). Running delta sync only.");
                    if (latestTimestampMs > 0) {
                        syncDeltaHomeFiles(serverId, cleanBase, latestTimestampMs);
                    }
                    return;
                }

                // 1. Fetch TV Shows if not all shows or their season stubs are synced
                if (localShowCount < 18 || seasonStubCount < 50) {
                    mFirestore.collection("servers").document(serverId).collection("files")
                            .whereEqualTo("type", "show")
                            .limit(50)
                            .get()
                            .addOnSuccessListener(snaps -> {
                                if (snaps != null && !snaps.isEmpty()) {
                                    List<DocumentSnapshot> docs = snaps.getDocuments();
                                    Log.i(TAG, "syncInitialHomeFiles: fetched " + docs.size() + " show documents");
                                    mLastSnapshots.put(serverId + "_" + CATEGORY_TV_SHOWS, docs.get(docs.size() - 1));
                                    mExecutor.execute(() -> {
                                        if (processDocumentSnapshots(docs, cleanBase)) {
                                            scheduleContentResolverNotify();
                                        }
                                    });
                                }
                            })
                            .addOnFailureListener(
                                    e -> Log.w(TAG, "syncInitialHomeFiles shows query failed: " + e.getMessage()));
                }

                // 2. Fetch recent Movies if missing locally (up to 50)
                if (localMovieCount < 20) {
                    mFirestore.collection("servers").document(serverId).collection("files")
                            .whereEqualTo("type", "movie")
                            .orderBy("createdAt", Query.Direction.DESCENDING)
                            .limit(50)
                            .get()
                            .addOnSuccessListener(snaps -> {
                                if (snaps != null && !snaps.isEmpty()) {
                                    List<DocumentSnapshot> docs = snaps.getDocuments();
                                    mLastSnapshots.put(serverId + "_" + CATEGORY_MOVIES, docs.get(docs.size() - 1));
                                    mExecutor.execute(() -> {
                                        if (processDocumentSnapshots(docs, cleanBase)) {
                                            scheduleContentResolverNotify();
                                        }
                                    });
                                }
                            })
                            .addOnFailureListener(
                                    e -> Log.w(TAG, "syncInitialHomeFiles movies query failed: " + e.getMessage()));
                }

                // 3. Fetch representative episodes for TV shows (up to 200 recent, 1 per show)
                if (localEpCount < 8) {
                    mFirestore.collection("servers").document(serverId).collection("files")
                            .whereEqualTo("type", "episode")
                            .orderBy("createdAt", Query.Direction.DESCENDING)
                            .limit(200)
                            .get()
                            .addOnSuccessListener(snaps -> {
                                if (snaps != null && !snaps.isEmpty()) {
                                    List<DocumentSnapshot> docs = snaps.getDocuments();
                                    mExecutor.execute(() -> {
                                        Set<Long> seenShowIds = new HashSet<>();
                                        List<DocumentSnapshot> repDocs = new ArrayList<>();
                                        for (DocumentSnapshot ed : docs) {
                                            Long sId = ed.getLong("showOnlineId");
                                            if (sId != null && sId > 0) {
                                                if (!seenShowIds.contains(sId)) {
                                                    seenShowIds.add(sId);
                                                    repDocs.add(ed);
                                                }
                                            } else {
                                                repDocs.add(ed);
                                            }
                                        }
                                        if (processDocumentSnapshots(repDocs, cleanBase)) {
                                            scheduleContentResolverNotify();
                                        }
                                    });
                                }
                            })
                            .addOnFailureListener(
                                    e -> Log.w(TAG, "syncInitialHomeFiles episodes query failed: " + e.getMessage()));
                }

                if (localCount >= 30 && latestTimestampMs > 0) {
                    syncDeltaHomeFiles(serverId, cleanBase, latestTimestampMs);
                }

            } catch (Throwable t) {
                Log.w(TAG, "syncInitialHomeFiles error for " + serverId + ": " + t.getMessage());
            }
        });
    }

    private synchronized void attachListener(@NonNull String serverId, @NonNull String cleanBase) {
        if (mServerListeners.containsKey(serverId)) {
            return;
        }

        startWatchHistorySync();

        int localCount = getLocalFileCountForServer(cleanBase);
        long latestTimestampMs = getLatestTimestampForServer(cleanBase);
        Log.i(TAG, "attachListener: Server " + serverId + " has " + localCount + " items in local SQLite (latestTs="
                + latestTimestampMs + ")");

        // Initial balanced sync (checks local cache and only queries missing
        // categories)
        syncInitialHomeFiles(serverId, cleanBase);

        // 2. Real-time live window listener: listens to additions and renames/updates
        // arriving after current latest updatedAt timestamp
        long liveCutoff = getSyncWatermark(serverId, latestTimestampMs);
        if (liveCutoff <= 0) {
            liveCutoff = System.currentTimeMillis();
        }
        Query liveWindowQuery;
        try {
            liveWindowQuery = mFirestore.collection("servers")
                    .document(serverId)
                    .collection("files")
                    .whereGreaterThan("updatedAt", liveCutoff)
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(25);
        } catch (Throwable t) {
            liveWindowQuery = mFirestore.collection("servers")
                    .document(serverId)
                    .collection("files")
                    .whereGreaterThan("updatedAt", liveCutoff)
                    .limit(25);
        }

        ListenerRegistration reg = liveWindowQuery.addSnapshotListener((snapshots, error) -> {
            if (error != null) {
                Log.e(TAG, "Error in Firestore snapshot listener for server " + serverId, error);
                return;
            }
            if (snapshots == null || snapshots.isEmpty()) {
                return;
            }

            Log.i(TAG, "Received Firestore snapshot update with " + snapshots.getDocumentChanges().size()
                    + " change(s)");
            mExecutor.execute(() -> processDocumentChanges(snapshots.getDocumentChanges(), cleanBase));
        });

        mServerListeners.put(serverId, reg);
    }

    /**
     * Silently pushes extracted audio languages and subtitle count to Firestore
     * /servers/{serverId}/files/{docId}.
     * This ensures zero manual setup by the user while making audio languages
     * immediately available to all devices.
     */
    public void pushMediaStreamsToCloud(@NonNull String fullUri, @Nullable java.util.List<String> audioLanguages,
            int subtitleCount) {
        if (audioLanguages == null || audioLanguages.isEmpty() || fullUri.contains("/external/video/media/"))
            return;
        mExecutor.execute(() -> {
            try {
                String fileDocId = mUriToFileIdMap.get(fullUri);
                String serverId = null;
                for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
                    if (fullUri.startsWith(entry.getValue())) {
                        serverId = entry.getKey();
                        break;
                    }
                }
                if (serverId != null && isServerClaimed(serverId) && fileDocId != null) {
                    Map<String, Object> updates = new java.util.HashMap<>();
                    updates.put("audioLanguages", audioLanguages);
                    if (subtitleCount >= 0) {
                        updates.put("subtitleTracksCount", subtitleCount);
                    }
                    updates.put("updatedAt", System.currentTimeMillis());
                    mFirestore.collection("servers").document(serverId)
                            .collection("files").document(fileDocId)
                            .update(updates)
                            .addOnSuccessListener(v -> Log.i(TAG,
                                    "Pushed audioLanguages " + audioLanguages + " to Firestore for " + fullUri))
                            .addOnFailureListener(
                                    e -> Log.w(TAG, "Failed to push audioLanguages to Firestore: " + e.getMessage()));
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error pushing media streams to Firestore for " + fullUri, t);
            }
        });
    }

    /**
     * Attaches a real-time Firestore listener to the server document to monitor
     * credential updates and verify membership status.
     */
    private synchronized void attachServerMembershipListener(@NonNull String serverId, @NonNull String cleanBase) {
        if (mServerDocListeners.containsKey(serverId)) {
            return;
        }

        ListenerRegistration docReg = mFirestore.collection("servers")
                .document(serverId)
                .addSnapshotListener((snap, error) -> {
                    if (error != null) {
                        if (error instanceof com.google.firebase.firestore.FirebaseFirestoreException
                                && ((com.google.firebase.firestore.FirebaseFirestoreException) error)
                                        .getCode() == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.w(TAG, "PERMISSION_DENIED on server " + serverId + "; revoking local access.");
                            revokeLocalServerAccess(serverId, cleanBase);
                        }
                        return;
                    }
                    if (snap == null || !snap.exists()) {
                        return;
                    }

                    // 1. Sync credentials if updated
                    syncOrRestoreCredentialsForServer(serverId, cleanBase, snap);

                    // 2. Check membership
                    FirebaseUser curUser = getRealCurrentUser();
                    if (curUser == null)
                        return;
                    String curUid = curUser.getUid();
                    String curEmail = (curUser.getEmail() != null) ? curUser.getEmail().toLowerCase().trim() : null;

                    String adminUid = snap.getString("adminUid");
                    if (TextUtils.isEmpty(adminUid))
                        adminUid = snap.getString("ownerUid");
                    List<String> adminUids = (List<String>) snap.get("adminUids");
                    List<String> adminEmails = (List<String>) snap.get("adminEmails");
                    List<String> memberUids = (List<String>) snap.get("memberUids");
                    List<String> memberEmails = (List<String>) snap.get("memberEmails");

                    boolean isAdmin = (!TextUtils.isEmpty(adminUid) && curUid != null && curUid.equals(adminUid))
                            || (adminUids != null && curUid != null && adminUids.contains(curUid))
                            || (adminEmails != null && curEmail != null && adminEmails.contains(curEmail));

                    boolean isMember = (memberUids != null && curUid != null && memberUids.contains(curUid))
                            || (memberEmails != null && curEmail != null && memberEmails.contains(curEmail));

                    // If neither admin nor member, access was revoked!
                    if (!isAdmin && !isMember) {
                        Log.w(TAG, "Access to server " + serverId + " has been revoked by admin.");
                        revokeLocalServerAccess(serverId, cleanBase);
                    }
                });

        mServerDocListeners.put(serverId, docReg);
    }

    private void revokeLocalServerAccess(@NonNull String serverId, @NonNull String cleanBase) {
        stopServerSync(serverId);
        mExecutor.execute(() -> {
            String host = null;
            int port = -1;
            try {
                Uri base = Uri.parse(cleanBase);
                host = base.getHost();
                port = base.getPort();
            } catch (Throwable ignored) {
            }

            try {
                ShortcutDb.STATIC.removeShortcut(mContext, Uri.parse(cleanBase));
                ShortcutDb.STATIC.removeShortcut(mContext, Uri.parse(cleanBase + "/"));
                if (host != null && !host.isEmpty()) {
                    for (ShortcutDb.Shortcut sc : ShortcutDb.STATIC.getAllShortcuts(mContext)) {
                        if (sc.uri != null && sc.uri.contains(host)) {
                            ShortcutDb.STATIC.removeShortcut(mContext, Uri.parse(sc.uri));
                        }
                    }
                }
            } catch (Throwable ignored) {
            }

            try {
                Cursor c = ShortcutDbAdapter.VIDEO.queryAllShortcuts(mContext);
                if (c != null) {
                    int idIdx = c.getColumnIndex(ShortcutDbAdapter.KEY_ROWID);
                    int pathIdx = c.getColumnIndex(ShortcutDbAdapter.KEY_PATH);
                    while (c.moveToNext()) {
                        String p = pathIdx != -1 ? c.getString(pathIdx) : null;
                        if (p != null && (p.startsWith(cleanBase) || (host != null && p.contains(host)))) {
                            long rowId = idIdx != -1 ? c.getLong(idIdx) : -1;
                            if (rowId >= 0) {
                                ShortcutDbAdapter.VIDEO.deleteShortcut(mContext, rowId);
                            }
                        }
                    }
                    c.close();
                }
            } catch (Throwable ignored) {
            }

            try {
                NetworkCredentialsDatabase ncd = NetworkCredentialsDatabase.getInstance();
                ncd.loadCredentials(mContext);
                List<NetworkCredentialsDatabase.Credential> allCreds = ncd.getAllPersistentCredentials();
                if (allCreds != null) {
                    for (NetworkCredentialsDatabase.Credential cred : new ArrayList<>(allCreds)) {
                        String u = cred.getUriString();
                        if (u != null && (u.startsWith(cleanBase) || (host != null && u.contains(host)))) {
                            ncd.deleteCredential(u);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }

            try {
                SharedPreferences prefs = mContext.getSharedPreferences("lucent_server_ids", Context.MODE_PRIVATE);
                SharedPreferences.Editor pe = prefs.edit().remove(cleanBase).remove(cleanBase + "/").remove(serverId);
                for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                    if (serverId.equals(entry.getValue()) || (host != null && entry.getKey().contains(host))) {
                        pe.remove(entry.getKey());
                    }
                }
                pe.apply();

                SharedPreferences metaPrefs = mContext.getSharedPreferences("lucent_sources_meta",
                        Context.MODE_PRIVATE);
                Set<String> invIds = new HashSet<>(
                        metaPrefs.getStringSet("invited_server_ids", Collections.emptySet()));
                invIds.remove(serverId);
                Set<String> invUris = new HashSet<>(
                        metaPrefs.getStringSet("invited_source_uris", Collections.emptySet()));
                Set<String> userAdded = new HashSet<>(
                        metaPrefs.getStringSet("user_added_online_sources", Collections.emptySet()));
                if (host != null && !host.isEmpty()) {
                    final String matchHost = host;
                    invUris.removeIf(u -> u != null && u.contains(matchHost));
                    userAdded.removeIf(u -> u != null && u.contains(matchHost));
                } else {
                    invUris.remove(cleanBase);
                    userAdded.remove(cleanBase);
                }
                metaPrefs.edit()
                        .putStringSet("invited_server_ids", invIds)
                        .putStringSet("invited_source_uris", invUris)
                        .putStringSet("user_added_online_sources", userAdded)
                        .apply();
            } catch (Throwable ignored) {
            }

            try {
                ContentResolver cr = mContext.getContentResolver();
                String portPart = (port != -1) ? (":" + port) : "";
                String[] prefixes = (host != null && !host.isEmpty())
                        ? new String[] {
                                "http://" + host + portPart + "%",
                                "https://" + host + portPart + "%",
                                "webdav://" + host + portPart + "%",
                                "webdavs://" + host + portPart + "%"
                        }
                        : new String[] { cleanBase + "%" };
                for (String pat : prefixes) {
                    cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"), "_data LIKE ?",
                            new String[] { pat });
                    cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned"), "_data LIKE ?",
                            new String[] { pat });
                    cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_import"), "_data LIKE ?",
                            new String[] { pat });
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error deleting revoked server files from SQLite", t);
            }

            scheduleContentResolverNotify();
            mMainHandler.post(() -> Toast.makeText(mContext, "Server access was revoked by the administrator.",
                    Toast.LENGTH_LONG).show());
        });
    }

    /**
     * Called on Sign Out.
     * Selectively wipes ONLY invited/member servers so member access is strictly
     * available while logged in.
     * Personal sources added manually by the user (local storage, personal
     * SMB/WebDAV, own server)
     * are completely preserved and untouched!
     */
    public void wipeInvitedMemberServersOnSignOut() {
        mExecutor.execute(() -> {
            try {
                SharedPreferences prefs = mContext.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE);
                Set<String> invitedServers = new HashSet<>(
                        prefs.getStringSet("invited_server_ids", Collections.emptySet()));
                Set<String> invitedUris = new HashSet<>(
                        prefs.getStringSet("invited_source_uris", Collections.emptySet()));
                Set<String> userAdded = prefs.getStringSet("user_added_online_sources", Collections.emptySet());

                if (invitedServers.isEmpty() && invitedUris.isEmpty()) {
                    Log.i(TAG, "No invited member servers to wipe on sign-out.");
                    return;
                }

                Log.i(TAG, "Wiping " + invitedServers.size() + " invited member server(s) on sign-out...");

                for (String serverId : invitedServers) {
                    stopServerSync(serverId);
                }

                // Collect only invited URIs that were NOT explicitly added by the user as a
                // personal source
                Set<String> urisToWipe = new HashSet<>();
                for (String uri : invitedUris) {
                    if (uri != null && !uri.isEmpty()) {
                        String clean = uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
                        if (userAdded == null || (!userAdded.contains(clean) && !userAdded.contains(clean + "/"))) {
                            urisToWipe.add(clean);
                        }
                    }
                }

                // 1. Wipe shortcuts
                for (String uri : urisToWipe) {
                    try {
                        ShortcutDb.STATIC.removeShortcut(mContext, Uri.parse(uri));
                        ShortcutDb.STATIC.removeShortcut(mContext, Uri.parse(uri + "/"));
                    } catch (Throwable ignored) {
                    }
                    try {
                        Cursor c = ShortcutDbAdapter.VIDEO.queryAllShortcuts(mContext);
                        if (c != null) {
                            int idIdx = c.getColumnIndex(ShortcutDbAdapter.KEY_ROWID);
                            int pathIdx = c.getColumnIndex(ShortcutDbAdapter.KEY_PATH);
                            while (c.moveToNext()) {
                                String p = pathIdx != -1 ? c.getString(pathIdx) : null;
                                if (p != null && (p.startsWith(uri) || p.startsWith(uri + "/"))) {
                                    long rowId = idIdx != -1 ? c.getLong(idIdx) : -1;
                                    if (rowId >= 0) {
                                        ShortcutDbAdapter.VIDEO.deleteShortcut(mContext, rowId);
                                    }
                                }
                            }
                            c.close();
                        }
                    } catch (Throwable ignored) {
                    }
                }

                // 2. Wipe credentials from NetworkCredentialsDatabase
                NetworkCredentialsDatabase ncd = NetworkCredentialsDatabase.getInstance();
                ncd.loadCredentials(mContext);
                List<NetworkCredentialsDatabase.Credential> allCreds = ncd.getAllPersistentCredentials();
                if (allCreds != null) {
                    for (NetworkCredentialsDatabase.Credential cred : new ArrayList<>(allCreds)) {
                        String u = cred.getUriString();
                        if (u != null) {
                            for (String wipeUri : urisToWipe) {
                                if (u.startsWith(wipeUri) || (Uri.parse(wipeUri).getHost() != null
                                        && u.contains(Uri.parse(wipeUri).getHost()))) {
                                    ncd.deleteCredential(u);
                                    break;
                                }
                            }
                        }
                    }
                }

                // 3. Wipe indexed media files from SQLite VideoStore
                ContentResolver cr = mContext.getContentResolver();
                for (String wipeUri : urisToWipe) {
                    try {
                        String host = Uri.parse(wipeUri).getHost();
                        int port = Uri.parse(wipeUri).getPort();
                        String portPart = (port != -1) ? (":" + port) : "";
                        String[] prefixes = (host != null && !host.isEmpty())
                                ? new String[] {
                                        "http://" + host + portPart + "%",
                                        "https://" + host + portPart + "%",
                                        "webdav://" + host + portPart + "%",
                                        "webdavs://" + host + portPart + "%"
                                }
                                : new String[] { wipeUri + "%" };
                        for (String pat : prefixes) {
                            cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"), "_data LIKE ?",
                                    new String[] { pat });
                            cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned"),
                                    "_data LIKE ?",
                                    new String[] { pat });
                            cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_import"),
                                    "_data LIKE ?",
                                    new String[] { pat });
                        }
                    } catch (Throwable ignored) {
                    }
                }

                // 4. Clear invited records from SharedPreferences
                prefs.edit()
                        .remove("invited_server_ids")
                        .remove("invited_source_uris")
                        .apply();

                scheduleContentResolverNotify();
                Log.i(TAG, "Successfully wiped all invited member servers on sign-out. Personal sources preserved.");
            } catch (Throwable t) {
                Log.w(TAG, "Error wiping invited member servers on sign-out", t);
            }
        });
    }

    /**
     * Stops listening to a server's file and document changes.
     */
    public synchronized void stopServerSync(@NonNull String serverId) {
        ListenerRegistration reg = mServerListeners.remove(serverId);
        if (reg != null) {
            reg.remove();
            Log.i(TAG, "Stopped sync for server: " + serverId);
        }
        ListenerRegistration docReg = mServerDocListeners.remove(serverId);
        if (docReg != null) {
            docReg.remove();
        }
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance()
                    .unsubscribeFromTopic("server_" + serverId);
        } catch (Throwable ignored) {
        }
    }

    public synchronized void stopAllServerSync() {
        for (Map.Entry<String, ListenerRegistration> entry : mServerListeners.entrySet()) {
            if (entry.getValue() != null)
                entry.getValue().remove();
        }
        mServerListeners.clear();
        for (Map.Entry<String, ListenerRegistration> entry : mServerDocListeners.entrySet()) {
            if (entry.getValue() != null)
                entry.getValue().remove();
        }
        mServerDocListeners.clear();
        mConfiguredServers.clear();
        mClaimedServers.clear();
        Log.i(TAG, "Stopped sync for all servers.");
    }

    /**
     * Processes added/modified/removed file items from Firestore in a background
     * worker thread.
     */
    private boolean deleteLocalFileByUri(@NonNull String fullUri) {
        return deleteLocalFileByUri(fullUri, -1L);
    }

    private boolean deleteLocalFileByUri(@NonNull String fullUri, long knownRowId) {
        try {
            ContentResolver cr = mContext.getContentResolver();
            Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
            List<Long> ids = new ArrayList<>();
            if (knownRowId > 0)
                ids.add(knownRowId);
            try (Cursor c = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.Video.VideoColumns._ID },
                    VideoStore.MediaColumns.DATA + " = ?",
                    new String[] { fullUri }, null)) {
                if (c != null) {
                    while (c.moveToNext()) {
                        long id = c.getLong(0);
                        if (!ids.contains(id))
                            ids.add(id);
                    }
                }
            } catch (Throwable ignored) {
            }
            int total = 0;
            for (Long id : ids) {
                cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/episode"),
                        "video_id = ?", new String[] { String.valueOf(id) });
                cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/movie"),
                        "video_id = ?", new String[] { String.valueOf(id) });
                total += cr.delete(rawFilesUri, VideoStore.Files.FileColumns._ID + " = ?",
                        new String[] { String.valueOf(id) });
            }
            total += cr.delete(rawFilesUri, VideoStore.MediaColumns.DATA + " = ?", new String[] { fullUri });
            total += cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned"),
                    VideoStore.MediaColumns.DATA + " = ?", new String[] { fullUri });
            total += cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_import"),
                    VideoStore.MediaColumns.DATA + " = ?", new String[] { fullUri });
            return total > 0 || !ids.isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean processDocumentSnapshots(java.util.List<DocumentSnapshot> docs, String serverBaseUri) {
        return processDocumentSnapshots(docs, serverBaseUri, -1L);
    }

    public boolean processDocumentSnapshots(java.util.List<DocumentSnapshot> docs, String serverBaseUri,
            long fallbackShowOnlineId) {
        boolean hasLocalChanges = false;
        boolean needAutoScrape = false;

        for (DocumentSnapshot doc : docs) {
            String docId = doc.getId();
            ServerFileItem item = ServerFileItem.fromMap(doc.getData());
            if (item == null || (!item.isShow() && (item.relativePath == null
                    || item.relativePath.trim().isEmpty()
                    || "null".equalsIgnoreCase(item.relativePath.trim())))) {
                // Ignore ghost or incomplete documents lacking relative paths
                continue;
            }
            if (item.relativePath != null && (item.relativePath.contains("/external/video/media/")
                    || item.relativePath.startsWith("external/video/media/"))) {
                Log.w(TAG, "Ignoring and deleting bogus MediaStore relativePath: " + item.relativePath);
                try {
                    doc.getReference().delete();
                } catch (Throwable ignored) {
                }
                continue;
            }
            if (item.deleted) {
                if (!TextUtils.isEmpty(item.relativePath) && !TextUtils.isEmpty(serverBaseUri)) {
                    String delUri = serverBaseUri
                            + (item.relativePath.startsWith("/") ? item.relativePath : "/" + item.relativePath);
                    if (deleteLocalFileByUri(delUri)) {
                        hasLocalChanges = true;
                        Log.i(TAG, "processDocumentSnapshots: Soft-deleted local file: " + delUri);
                    }
                }
                continue;
            }
            if (fallbackShowOnlineId > 0 && item.isEpisode()
                    && (item.showOnlineId == null || item.showOnlineId <= 0)) {
                item.showOnlineId = fallbackShowOnlineId;
            }
            if (item.isMovie()) {
                String p = item.relativePath != null ? item.relativePath.toLowerCase() : "";
                boolean hasVidExt = p.endsWith(".mp4") || p.endsWith(".mkv") || p.endsWith(".avi")
                        || p.endsWith(".mov") || p.endsWith(".wmv") || p.endsWith(".webm") || p.endsWith(".ts");
                if (!hasVidExt || p.contains("/shows/show_") || p.contains("/season_")) {
                    Log.w(TAG, "Ignoring non-movie or folder path masquerading as movie: " + item.relativePath);
                    continue;
                }
            }
            if (item != null) {
                // Match Lucent-Window getFileAddedAt priority: dateAdded ->
                // createdAt/serverCreatedAt -> dateModified -> updatedAt
                long serverTime = item.dateAdded;
                if (serverTime <= 0) {
                    try {
                        com.google.firebase.Timestamp ts = doc.getTimestamp("createdAt");
                        if (ts == null)
                            ts = doc.getTimestamp("serverCreatedAt");
                        if (ts != null) {
                            serverTime = ts.getSeconds();
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (serverTime <= 0) {
                    serverTime = item.dateModified;
                }
                if (serverTime <= 0 && item.updatedAt > 0) {
                    serverTime = item.updatedAt > 1000000000000L ? item.updatedAt / 1000L : item.updatedAt;
                }
                if (serverTime > 1000000000000L) {
                    serverTime = serverTime / 1000L;
                }
                if (serverTime <= 0) {
                    serverTime = 1000000000L;
                }
                item.dateAdded = serverTime;
                item.dateModified = serverTime;
            }

            String fullUri = null;
            if (item != null && item.relativePath != null) {
                fullUri = serverBaseUri
                        + (item.relativePath.startsWith("/") ? item.relativePath : "/" + item.relativePath);
            }
            if (fullUri == null) {
                fullUri = mFileIdToUriMap.get(docId);
            }
            if (fullUri == null && item != null && item.isShow() && item.showOnlineId != null
                    && item.showOnlineId > 0) {
                fullUri = serverBaseUri + "/shows/show_" + item.showOnlineId;
            }
            if (fullUri == null && item != null && item.isShow() && item.showOnlineId != null
                    && item.showOnlineId > 0) {
                fullUri = serverBaseUri + "/shows/show_" + item.showOnlineId;
            }

            if (item != null && fullUri != null) {
                mUriToFileIdMap.put(fullUri, docId);
                mFileIdToUriMap.put(docId, fullUri);
                if (syncItemToLocalDb(item, fullUri, serverBaseUri)) {
                    hasLocalChanges = true;
                    if ((!item.isMovie() && !item.isEpisode() && !item.isShow())
                            || (item.isMovie() && (item.movieOnlineId == null || item.movieOnlineId <= 0))) {
                        needAutoScrape = true;
                    }
                }
            }
        }

        if (needAutoScrape) {
            try {
                com.archos.mediascraper.AutoScrapeService.startService(mContext);
            } catch (Throwable ignored) {
            }
        }
        return hasLocalChanges;
    }

    private void processDocumentChanges(java.util.List<DocumentChange> changes, String serverBaseUri) {
        boolean hasLocalChanges = false;
        boolean needAutoScrape = false;
        ContentResolver cr = mContext.getContentResolver();

        // Separate upserts (ADDED / MODIFIED) and deletes (REMOVED)
        // We MUST process ADDED / MODIFIED first so moves/renames can relocate existing
        // local rows
        // BEFORE the REMOVED change for the old path is processed.
        java.util.List<DocumentChange> upserts = new java.util.ArrayList<>();
        java.util.List<DocumentChange> deletes = new java.util.ArrayList<>();
        for (DocumentChange dc : changes) {
            if (dc.getType() == DocumentChange.Type.REMOVED) {
                deletes.add(dc);
            } else {
                upserts.add(dc);
            }
        }

        java.util.List<DocumentSnapshot> upsertDocs = new java.util.ArrayList<>();
        for (DocumentChange dc : upserts) {
            upsertDocs.add(dc.getDocument());
        }
        if (processDocumentSnapshots(upsertDocs, serverBaseUri)) {
            hasLocalChanges = true;
        }

        for (DocumentChange dc : deletes) {
            String docId = dc.getDocument().getId();
            ServerFileItem item = ServerFileItem.fromMap(dc.getDocument().getData());

            String fullUri = null;
            if (item != null && item.relativePath != null) {
                fullUri = serverBaseUri
                        + (item.relativePath.startsWith("/") ? item.relativePath : "/" + item.relativePath);
            }
            if (fullUri == null) {
                fullUri = mFileIdToUriMap.get(docId);
            }
            if (fullUri == null && item != null && item.isShow() && item.showOnlineId != null
                    && item.showOnlineId > 0) {
                fullUri = serverBaseUri + "/shows/show_" + item.showOnlineId;
            }

            Log.i(TAG, "Processing delete for docId: " + docId + " (fullUri: " + fullUri + ")");

            if (fullUri != null) {
                mUriToFileIdMap.remove(fullUri);
                mFileIdToUriMap.remove(docId);

                // Check if this fullUri was recently relocated
                if (mRelocatedUris.remove(fullUri)) {
                    Log.i(TAG, "Skipping deletion of " + fullUri + " because it was relocated in-place.");
                    continue;
                }

                // Schedule deletion with a 60-second grace period so folder moves (e.g.
                // Telegram / WebDAV)
                // have time to match and relocate the row in-place without losing resume data!
                cancelPendingDelete(fullUri);
                final String targetDeleteUri = fullUri;
                Runnable deleteRunnable = () -> {
                    mPendingDeletes.remove(targetDeleteUri);
                    try {
                        int d1 = cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"),
                                "_data = ?", new String[] { targetDeleteUri });
                        int d2 = cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned"),
                                "_data = ?", new String[] { targetDeleteUri });
                        int d3 = cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_import"),
                                "_data = ?", new String[] { targetDeleteUri });
                        if (d1 > 0 || d2 > 0 || d3 > 0) {
                            Log.i(TAG, "Executed delayed deletion for: " + targetDeleteUri);
                            scheduleContentResolverNotify();
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "Error safely deleting removed file: " + targetDeleteUri, t);
                    }
                };
                mPendingDeletes.put(targetDeleteUri, deleteRunnable);
                mMainHandler.postDelayed(deleteRunnable, 60000);
            }
        }

        if (hasLocalChanges) {
            Log.d(TAG, "Notifying ContentResolver of real-time sync changes");
            scheduleContentResolverNotify();
        }

        if (needAutoScrape) {
            try {
                Log.i(TAG, "Triggering AutoScrapeService for newly added unscraped items");
                com.archos.mediascraper.AutoScrapeService.startService(mContext);
            } catch (Throwable t) {
                Log.w(TAG, "Error starting AutoScrapeService: " + t.getMessage());
            }
        }
    }

    private void cancelPendingDelete(@NonNull String fullUri) {
        Runnable r = mPendingDeletes.remove(fullUri);
        if (r != null) {
            mMainHandler.removeCallbacks(r);
            Log.i(TAG, "Cancelled pending delete for: " + fullUri);
        }
    }

    @Nullable
    private String findMatchingOldMediaUri(@NonNull ServerFileItem item, @NonNull String serverBaseUri,
            @NonNull String newFullUri) {
        ContentResolver cr = mContext.getContentResolver();
        String filename = Uri.parse(newFullUri).getLastPathSegment();

        // 1. Check pending deletes (recent deletions in grace period on this server)
        for (String pendingUri : mPendingDeletes.keySet()) {
            if (pendingUri.startsWith(serverBaseUri) && !pendingUri.equals(newFullUri)) {
                String pendingFilename = Uri.parse(pendingUri).getLastPathSegment();
                if (filename != null && filename.equalsIgnoreCase(pendingFilename)) {
                    return pendingUri;
                }
            }
        }

        // 2. Query Video view by movieOnlineId
        if (item.isMovie() && item.movieOnlineId != null && item.movieOnlineId > 0) {
            try (Cursor c = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.MediaColumns.DATA },
                    "m_online_id = ? AND _data != ? AND _data NOT LIKE '%/season_%' AND _data NOT LIKE '%#season%' AND _data NOT LIKE '%/shows/show_%'",
                    new String[] { String.valueOf(item.movieOnlineId), newFullUri }, null)) {
                if (c != null && c.moveToFirst()) {
                    String oldUri = c.getString(0);
                    if (oldUri != null) {
                        return oldUri;
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // 3. Query Video view by TV episode (s_online_id, e_season, e_episode)
        if (item.isEpisode() && item.showOnlineId != null && item.showOnlineId > 0
                && item.episodeSeason != null && item.episodeNumber != null) {
            try (Cursor c = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.MediaColumns.DATA },
                    "s_online_id = ? AND e_season = ? AND e_episode = ? AND _data != ? AND _data NOT LIKE '%/season_%' AND _data NOT LIKE '%#season%' AND _data NOT LIKE '%/shows/show_%'",
                    new String[] { String.valueOf(item.showOnlineId), String.valueOf(item.episodeSeason),
                            String.valueOf(item.episodeNumber), newFullUri },
                    null)) {
                if (c != null && c.moveToFirst()) {
                    String oldUri = c.getString(0);
                    if (oldUri != null) {
                        return oldUri;
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // 4. Query files by exact filename on this server
        if (filename != null && !filename.isEmpty()) {
            try (Cursor c = cr.query(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"),
                    new String[] { VideoStore.MediaColumns.DATA },
                    "_data LIKE ? AND _data != ? AND (_display_name = ? OR _data LIKE ?)",
                    new String[] { serverBaseUri + "%", newFullUri, filename, "%/" + filename }, null)) {
                if (c != null && c.moveToFirst()) {
                    return c.getString(0);
                }
            } catch (Throwable ignored) {
            }
        }

        return null;
    }

    @Nullable
    private UserWatchState getCachedWatchState(@NonNull ServerFileItem item, @NonNull String fullUri) {
        if (item.isMovie() && item.movieOnlineId != null && item.movieOnlineId > 0) {
            UserWatchState s = mMediaWatchCache.get("movie_" + item.movieOnlineId);
            if (s != null)
                return s;
        }
        if (item.isEpisode() && item.showOnlineId != null && item.showOnlineId > 0) {
            UserWatchState s = mMediaWatchCache
                    .get("show_" + item.showOnlineId + "_s" + item.episodeSeason + "_e" + item.episodeNumber);
            if (s != null)
                return s;
        }
        String fname = Uri.parse(fullUri).getLastPathSegment();
        if (fname != null) {
            UserWatchState s = mMediaWatchCache.get("file_" + fname.toLowerCase());
            if (s != null)
                return s;
        }
        return null;
    }

    /**
     * Updates file URI, display name, and size in-place across raw/files,
     * raw/files_scanned,
     * and raw/files_import so that resume progress (bookmark), watch history, and
     * scraper links
     * are 100% preserved.
     */
    private long relocateLocalFile(@NonNull String oldFullUri, @NonNull String newFullUri,
            @NonNull ServerFileItem item) {
        ContentResolver cr = mContext.getContentResolver();
        long fileId = -1;

        // 1. Locate existing file by oldFullUri
        try (Cursor cursor = cr.query(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"),
                new String[] { VideoStore.Files.FileColumns._ID },
                VideoStore.MediaColumns.DATA + " = ?",
                new String[] { oldFullUri }, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                fileId = cursor.getLong(0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error looking up file for relocation in raw/files: " + oldFullUri, t);
        }

        if (fileId <= 0) {
            // Check files_scanned
            try (Cursor cursor = cr.query(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned"),
                    new String[] { VideoStore.Files.FileColumns._ID },
                    VideoStore.MediaColumns.DATA + " = ?",
                    new String[] { oldFullUri }, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    long scannedId = cursor.getLong(0);
                    fileId = scannedId + 2000000000L;
                }
            } catch (Throwable ignored) {
            }
        }

        if (fileId <= 0) {
            Log.i(TAG, "No existing local record found to relocate for old URI: " + oldFullUri);
            return -1;
        }

        Log.i(TAG, "Relocating existing fileId=" + fileId + " from: " + oldFullUri + " -> " + newFullUri);

        String newDisplayName = item.displayName != null ? item.displayName
                : Uri.parse(newFullUri).getLastPathSegment();

        ContentValues cvScanned = new ContentValues();
        cvScanned.put(VideoStore.MediaColumns.DATA, newFullUri);
        if (newDisplayName != null && !newDisplayName.isEmpty()) {
            cvScanned.put(VideoStore.MediaColumns.DISPLAY_NAME, newDisplayName);
        }
        if (item.title != null && !item.title.isEmpty()) {
            cvScanned.put(VideoStore.Video.VideoColumns.TITLE, item.title);
        }
        if (item.size > 0) {
            cvScanned.put(VideoStore.MediaColumns.SIZE, item.size);
        }

        ContentValues cvFiles = new ContentValues();
        cvFiles.put(VideoStore.MediaColumns.DATA, newFullUri);
        if (newDisplayName != null && !newDisplayName.isEmpty()) {
            cvFiles.put(VideoStore.MediaColumns.DISPLAY_NAME, newDisplayName);
        }
        if (item.title != null && !item.title.isEmpty()) {
            cvFiles.put(VideoStore.Video.VideoColumns.TITLE, item.title);
        }
        if (item.size > 0) {
            cvFiles.put(VideoStore.MediaColumns.SIZE, item.size);
        }

        try {
            // Update raw/files_scanned
            cr.update(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned"),
                    cvScanned, VideoStore.MediaColumns.DATA + " = ?", new String[] { oldFullUri });
        } catch (Throwable t) {
            Log.w(TAG, "Error updating raw/files_scanned on relocate: " + t.getMessage());
        }

        try {
            // Update raw/files
            cr.update(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"),
                    cvFiles, VideoStore.Files.FileColumns._ID + " = ?", new String[] { String.valueOf(fileId) });
        } catch (Throwable t) {
            Log.w(TAG, "Error updating raw/files on relocate: " + t.getMessage());
        }

        try {
            // Update raw/files_import (only columns in files_import: _data, _display_name,
            // _size)
            ContentValues cvImport = new ContentValues();
            cvImport.put(VideoStore.MediaColumns.DATA, newFullUri);
            if (newDisplayName != null && !newDisplayName.isEmpty()) {
                cvImport.put(VideoStore.MediaColumns.DISPLAY_NAME, newDisplayName);
            }
            if (item.size > 0) {
                cvImport.put(VideoStore.MediaColumns.SIZE, item.size);
            }
            cr.update(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_import"),
                    cvImport, VideoStore.MediaColumns.DATA + " = ?", new String[] { oldFullUri });
        } catch (Throwable ignored) {
        }

        // Track that this old URI was relocated so a subsequent REMOVED event doesn't
        // delete it
        mRelocatedUris.add(oldFullUri);

        // Relocate cached technical file info (languages, resolution, audio tracks) so
        // pills are not lost on move
        com.archos.mediacenter.video.utils.LucentArtworkCache.relocateVideoFileInfo(mContext, oldFullUri, newFullUri);

        return fileId;
    }

    /**
     * Migrates watch progress from oldFileId to newFileId in cloud Firestore.
     */
    private void migrateCloudWatchHistory(@NonNull String oldRelativePath, @NonNull String newRelativePath) {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null)
            return;
        String oldFileId = generateFileId(oldRelativePath);
        String newFileId = generateFileId(newRelativePath);
        if (oldFileId.equals(newFileId))
            return;

        final String activeProfileId = getActiveProfileId();
        com.google.firebase.firestore.DocumentReference oldDoc = mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("watch_history")
                .document(oldFileId);

        com.google.firebase.firestore.DocumentReference newDoc = mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("watch_history")
                .document(newFileId);

        oldDoc.get().addOnSuccessListener(snapshot -> {
            if (snapshot.exists()) {
                Map<String, Object> data = snapshot.getData();
                if (data != null) {
                    data.put("relativePath", newRelativePath);
                    newDoc.set(data).addOnSuccessListener(aVoid -> {
                        Log.i(TAG, "Migrated cloud watch history from " + oldFileId + " -> " + newFileId);
                        oldDoc.delete();
                    });
                }
            }
        }).addOnFailureListener(e -> Log.w(TAG, "Error migrating watch history: " + e.getMessage()));
    }

    private boolean syncShowToLocalDb(@NonNull ServerFileItem item, @NonNull String fullUri,
            @NonNull String serverBaseUri) {
        if (item.showOnlineId == null || item.showOnlineId <= 0)
            return false;
        ContentResolver cr = mContext.getContentResolver();

        // 1. Hydrate show in ScraperStore.Show table if not present or missing details
        hydrateShowMetadata(item.showOnlineId);

        // 2. Locate or insert the show's representative files row
        Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
        Uri rawFilesScannedUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned");
        long fileId = -1;
        try (Cursor cursor = cr.query(rawFilesUri, new String[] { VideoStore.Files.FileColumns._ID },
                VideoStore.MediaColumns.DATA + " = ?", new String[] { fullUri }, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                fileId = cursor.getLong(0);
            }
        } catch (Throwable ignored) {
        }

        long serverTime = item.dateAdded > 0 ? item.dateAdded : item.dateModified;
        if (serverTime <= 0 && item.updatedAt > 0) {
            serverTime = item.updatedAt > 1000000000000L ? item.updatedAt / 1000L : item.updatedAt;
        }
        if (serverTime <= 0)
            serverTime = 1000000000L;

        String showTitle = item.title != null ? item.title : (item.displayName != null ? item.displayName : "Show");

        if (fileId < 0) {
            long genId = (System.currentTimeMillis() % 1000000000L) * 1000L + (long) (Math.random() * 999);
            ContentValues scanValues = new ContentValues();
            scanValues.put(VideoStore.Files.FileColumns._ID, genId);
            scanValues.put(VideoStore.MediaColumns.DATA, fullUri);
            scanValues.put(VideoStore.MediaColumns.DISPLAY_NAME, showTitle);
            scanValues.put(VideoStore.MediaColumns.TITLE, showTitle);
            scanValues.put(VideoStore.MediaColumns.SIZE, item.size > 0 ? item.size : 1024L);
            scanValues.put(VideoStore.MediaColumns.DATE_ADDED, serverTime);
            scanValues.put(VideoStore.MediaColumns.DATE_MODIFIED, serverTime);
            scanValues.put(VideoStore.Files.FileColumns.MEDIA_TYPE, 0); // Keep base show folder at 0 so it doesn't leak
                                                                        // into video view as unscraped
            scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                    com.archos.mediascraper.BaseTags.TV_SHOW);
            scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID, -1L);
            try {
                cr.insert(rawFilesUri, scanValues);
            } catch (Throwable t) {
                Log.w(TAG, "Error inserting show to files: " + t.getMessage());
            }

            try (Cursor cursor = cr.query(rawFilesUri, new String[] { VideoStore.Files.FileColumns._ID },
                    VideoStore.MediaColumns.DATA + " = ?", new String[] { fullUri }, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    fileId = cursor.getLong(0);
                }
            } catch (Throwable ignored) {
            }
        } else {
            ContentValues upCv = new ContentValues();
            upCv.put(VideoStore.Files.FileColumns.MEDIA_TYPE, 0);
            upCv.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE, com.archos.mediascraper.BaseTags.TV_SHOW);
            upCv.put(VideoStore.MediaColumns.DATE_ADDED, serverTime);
            upCv.put(VideoStore.MediaColumns.DATE_MODIFIED, serverTime);
            try {
                cr.update(rawFilesUri, upCv, VideoStore.MediaColumns.DATA + " = ?", new String[] { fullUri });
            } catch (Throwable ignored) {
            }
        }

        // 3. Ensure show row exists in show table and resolve its _id
        long showTableId = -1;
        try (Cursor sc = cr.query(ContentUris.withAppendedId(ScraperStore.Show.URI.ONLINE_ID, item.showOnlineId),
                new String[] { ScraperStore.Show.ID }, null, null, null)) {
            if (sc != null && sc.moveToFirst()) {
                showTableId = sc.getLong(0);
            }
        } catch (Throwable ignored) {
        }
        if (showTableId < 0) {
            try (Cursor sc = cr.query(ScraperStore.Show.URI.ALL, new String[] { ScraperStore.Show.ID },
                    ScraperStore.Show.ONLINE_ID + " = ?", new String[] { String.valueOf(item.showOnlineId) }, null)) {
                if (sc != null && sc.moveToFirst()) {
                    showTableId = sc.getLong(0);
                }
            } catch (Throwable ignored) {
            }
        }
        if (showTableId < 0) {
            ContentValues sv = new ContentValues();
            sv.put(ScraperStore.Show.NAME, showTitle);
            sv.put(ScraperStore.Show.ONLINE_ID, item.showOnlineId);
            try {
                Uri sUri = cr.insert(ScraperStore.Show.URI.BASE, sv);
                if (sUri != null) {
                    showTableId = ContentUris.parseId(sUri);
                }
            } catch (Throwable ignored) {
            }
        }

        // 4. Ensure files entry links to this show via episode so the show appears in
        // TV Shows catalog / AllTvshowsLoader
        if (showTableId > 0) {
            try {
                Uri rawEpisodeUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/episode");
                java.util.List<Integer> seasonList = item.seasons;
                if (seasonList == null || seasonList.isEmpty()) {
                    int tot = (item.totalSeasons != null && item.totalSeasons > 0) ? item.totalSeasons : 1;
                    seasonList = new java.util.ArrayList<>();
                    for (int s = 1; s <= tot; s++)
                        seasonList.add(s);
                }

                long firstEpId = -1;
                for (int seasonNum : seasonList) {
                    String seasonUri = fullUri + "/season_" + seasonNum;
                    long seasonFileId = -1;
                    try (Cursor sc = cr.query(rawFilesUri, new String[] { VideoStore.Files.FileColumns._ID },
                            VideoStore.MediaColumns.DATA + " = ?", new String[] { seasonUri }, null)) {
                        if (sc != null && sc.moveToFirst()) {
                            seasonFileId = sc.getLong(0);
                        }
                    } catch (Throwable ignored) {
                    }

                    if (seasonFileId < 0) {
                        long genSeasonFileId = (showTableId * 100000L) + seasonNum;
                        ContentValues sfv = new ContentValues();
                        sfv.put(VideoStore.Files.FileColumns._ID, genSeasonFileId);
                        sfv.put(VideoStore.MediaColumns.DATA, seasonUri);
                        sfv.put(VideoStore.MediaColumns.DISPLAY_NAME, showTitle + " S" + seasonNum);
                        sfv.put(VideoStore.MediaColumns.TITLE, showTitle);
                        sfv.put(VideoStore.MediaColumns.SIZE, 1024L);
                        sfv.put(VideoStore.MediaColumns.DATE_ADDED, serverTime);
                        sfv.put(VideoStore.MediaColumns.DATE_MODIFIED, serverTime);
                        sfv.put(VideoStore.Files.FileColumns.MEDIA_TYPE, VideoStore.Files.FileColumns.MEDIA_TYPE_VIDEO);
                        sfv.put("scan_state", 2147483647L);
                        sfv.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                                com.archos.mediascraper.BaseTags.TV_SHOW);
                        sfv.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID, -1L);
                        try {
                            cr.insert(rawFilesUri, sfv);
                            seasonFileId = genSeasonFileId;
                            ContentValues forceMt = new ContentValues();
                            forceMt.put(VideoStore.Files.FileColumns.MEDIA_TYPE,
                                    VideoStore.Files.FileColumns.MEDIA_TYPE_VIDEO);
                            forceMt.put("scan_state", 2147483647L);
                            cr.update(rawFilesUri, forceMt, VideoStore.Files.FileColumns._ID + " = ?",
                                    new String[] { String.valueOf(seasonFileId) });
                        } catch (Throwable t) {
                            Log.w(TAG, "Error inserting season stub file: " + t.getMessage());
                        }
                    } else {
                        ContentValues upSeason = new ContentValues();
                        upSeason.put(VideoStore.Files.FileColumns.MEDIA_TYPE,
                                VideoStore.Files.FileColumns.MEDIA_TYPE_VIDEO);
                        upSeason.put("scan_state", 2147483647L);
                        upSeason.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                                com.archos.mediascraper.BaseTags.TV_SHOW);
                        upSeason.put(VideoStore.MediaColumns.DATE_ADDED, serverTime);
                        upSeason.put(VideoStore.MediaColumns.DATE_MODIFIED, serverTime);
                        try {
                            cr.update(rawFilesUri, upSeason, VideoStore.Files.FileColumns._ID + " = ?",
                                    new String[] { String.valueOf(seasonFileId) });
                        } catch (Throwable ignored) {
                        }
                    }

                    if (seasonFileId > 0) {
                        long epId = -1;
                        try (Cursor ec = cr.query(rawEpisodeUri, new String[] { ScraperStore.Episode.ID },
                                ScraperStore.Episode.VIDEO_ID + " = ?",
                                new String[] { String.valueOf(seasonFileId) }, null)) {
                            if (ec != null && ec.moveToFirst()) {
                                epId = ec.getLong(0);
                            }
                        } catch (Throwable ignored) {
                        }

                        if (epId < 0) {
                            ContentValues ev = new ContentValues();
                            ev.put(ScraperStore.Episode.VIDEO_ID, seasonFileId);
                            ev.put(ScraperStore.Episode.SHOW, showTableId);
                            ev.put(ScraperStore.Episode.NAME, showTitle);
                            ev.put(ScraperStore.Episode.SEASON, seasonNum);
                            ev.put(ScraperStore.Episode.NUMBER, 0);
                            Uri insertedEp = cr.insert(ScraperStore.Episode.URI.BASE, ev);
                            if (insertedEp != null) {
                                epId = ContentUris.parseId(insertedEp);
                            }
                        }

                        if (epId > 0) {
                            if (firstEpId < 0) {
                                firstEpId = epId;
                            }
                            ContentValues scraperLink = new ContentValues();
                            scraperLink.put(VideoStore.Files.FileColumns.MEDIA_TYPE,
                                    VideoStore.Files.FileColumns.MEDIA_TYPE_VIDEO);
                            scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID, epId);
                            scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                                    com.archos.mediascraper.BaseTags.TV_SHOW);
                            scraperLink.put(VideoStore.Video.VideoColumns.TITLE, showTitle);
                            scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_TITLE, showTitle);
                            try {
                                cr.update(rawFilesUri, scraperLink, VideoStore.Files.FileColumns._ID + " = ?",
                                        new String[] { String.valueOf(seasonFileId) });
                                cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, scraperLink,
                                        VideoStore.Video.VideoColumns._ID + " = ?",
                                        new String[] { String.valueOf(seasonFileId) });
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }

                if (firstEpId > 0 && fileId > 0) {
                    ContentValues scraperLink = new ContentValues();
                    scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID, firstEpId);
                    scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                            com.archos.mediascraper.BaseTags.TV_SHOW);
                    scraperLink.put(VideoStore.Video.VideoColumns.TITLE, showTitle);
                    scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_TITLE, showTitle);
                    cr.update(rawFilesUri, scraperLink, VideoStore.Files.FileColumns._ID + " = ?",
                            new String[] { String.valueOf(fileId) });
                    cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, scraperLink,
                            VideoStore.Video.VideoColumns._ID + " = ?", new String[] { String.valueOf(fileId) });
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error linking show file to episode: " + t.getMessage());
            }
        }

        // Detailed episodes are lazy-loaded strictly on demand when user views the show
        // or season
        // to minimize Firestore read requests.
        return true;
    }

    /**
     * Inserts or updates a ServerFileItem into SQLite via ContentResolver.
     */
    private boolean syncItemToLocalDb(@NonNull ServerFileItem item, @NonNull String fullUri,
            @NonNull String serverBaseUri) {
        if (fullUri.contains("/external/video/media/") || fullUri.endsWith("/null")) {
            Log.w(TAG, "syncItemToLocalDb: Ignoring bogus MediaStore/null URI: " + fullUri);
            return false;
        }
        if (item.isShow()) {
            return syncShowToLocalDb(item, fullUri, serverBaseUri);
        }
        ContentResolver cr = mContext.getContentResolver();
        Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");

        long fileId = -1;
        long scraperId = -1;
        long existingSize = -1;

        // 1. Fast path: check if file already exists in files table at fullUri
        try (Cursor cursor = cr.query(rawFilesUri,
                new String[] {
                        VideoStore.Files.FileColumns._ID,
                        VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID,
                        VideoStore.MediaColumns.SIZE
                },
                VideoStore.MediaColumns.DATA + " = ?",
                new String[] { fullUri }, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                fileId = cursor.getLong(0);
                scraperId = cursor.getLong(1);
                existingSize = cursor.getLong(2);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error fast checking existing file: " + fullUri, t);
        }

        if (fileId < 0) {
            // Secondary check against video view
            try (Cursor cursor = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] {
                            VideoStore.Video.VideoColumns._ID,
                            VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID,
                            VideoStore.MediaColumns.SIZE
                    },
                    VideoStore.MediaColumns.DATA + " = ?",
                    new String[] { fullUri }, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    fileId = cursor.getLong(0);
                    scraperId = cursor.getLong(1);
                    existingSize = cursor.getLong(2);
                }
            } catch (Throwable ignored) {
            }
        }

        // Verify whether scraper metadata is genuinely present in SQLite
        boolean metadataPresent = false;
        if (fileId > 0) {
            if (item.isMovie() && item.movieOnlineId != null && item.movieOnlineId > 0) {
                try (Cursor mc = cr.query(ScraperStore.Movie.URI.ALL,
                        new String[] { ScraperStore.Movie.ID, ScraperStore.Movie.ONLINE_ID },
                        ScraperStore.Movie.VIDEO_ID + " = ?",
                        new String[] { String.valueOf(fileId) }, null)) {
                    if (mc != null && mc.moveToFirst()) {
                        long onlId = mc.getLong(1);
                        if (onlId == item.movieOnlineId) {
                            metadataPresent = true;
                            scraperId = mc.getLong(0);
                        }
                    }
                } catch (Throwable ignored) {
                }
            } else if (item.isEpisode() && item.showOnlineId != null && item.showOnlineId > 0) {
                try (Cursor ec = cr.query(ScraperStore.Episode.URI.BASE,
                        new String[] { ScraperStore.Episode.ID, ScraperStore.Episode.PICTURE },
                        ScraperStore.Episode.VIDEO_ID + " = ?",
                        new String[] { String.valueOf(fileId) }, null)) {
                    if (ec != null && ec.moveToFirst()) {
                        String pic = ec.getString(1);
                        if (pic != null && !pic.isEmpty() && !pic.contains("app_scraper_pictures")) {
                            metadataPresent = true;
                        }
                        scraperId = ec.getLong(0);
                    }
                } catch (Throwable ignored) {
                }
            } else if (scraperId > 0) {
                metadataPresent = true;
            }
        }

        // Ensure date_added and date_modified match true server created timestamp
        boolean timestampChanged = false;
        long targetServerTime = item.dateAdded > 0 ? item.dateAdded : item.dateModified;
        if (targetServerTime <= 0)
            targetServerTime = 1000000000L;
        if (fileId > 0 && targetServerTime > 0) {
            try {
                ContentValues dCv = new ContentValues();
                dCv.put(VideoStore.MediaColumns.DATE_ADDED, targetServerTime);
                dCv.put(VideoStore.MediaColumns.DATE_MODIFIED, targetServerTime);
                int rows = cr.update(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"), dCv,
                        VideoStore.Files.FileColumns._ID + " = ? AND ("
                                + VideoStore.MediaColumns.DATE_MODIFIED + " IS NULL OR "
                                + VideoStore.MediaColumns.DATE_MODIFIED + " != ? OR "
                                + VideoStore.MediaColumns.DATE_ADDED + " != ?)",
                        new String[] { String.valueOf(fileId), String.valueOf(targetServerTime),
                                String.valueOf(targetServerTime) });
                if (rows > 0)
                    timestampChanged = true;
            } catch (Throwable ignored) {
            }
        }

        // Fast exit: file already exists, size matches, and metadata is genuinely
        // present in DB!
        if (fileId > 0 && metadataPresent && (item.size <= 0 || existingSize == item.size)) {
            // Restore watch bookmark from memory cache if not already restored
            UserWatchState cachedWatch = getCachedWatchState(item, fullUri);
            if (cachedWatch != null && cachedWatch.bookmark > 0) {
                ContentValues watchCv = new ContentValues();
                watchCv.put(VideoStore.Video.VideoColumns.BOOKMARK, cachedWatch.bookmark);
                watchCv.put(VideoStore.Video.VideoColumns.ARCHOS_BOOKMARK, cachedWatch.bookmark);
                if (cachedWatch.lastTimePlayed > 0) {
                    watchCv.put(VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED, cachedWatch.lastTimePlayed);
                }
                try {
                    cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, watchCv,
                            VideoStore.Video.VideoColumns._ID + " = ? AND ("
                                    + VideoStore.Video.VideoColumns.BOOKMARK + " IS NULL OR "
                                    + VideoStore.Video.VideoColumns.BOOKMARK + " != ?)",
                            new String[] { String.valueOf(fileId), String.valueOf(cachedWatch.bookmark) });
                } catch (Throwable ignored) {
                }
            }
            return timestampChanged;
        }

        // 2. Resolve filesize if not already provided (only for files needing sync or
        // missing size)
        if (item.size <= 0 && (fileId < 0 || existingSize <= 0)) {
            try {
                com.archos.filecorelibrary.FileEditor editor = com.archos.filecorelibrary.FileEditorFactory
                        .getFileEditorForUrl(Uri.parse(fullUri), mContext);
                long len = editor.length();
                if (len > 0) {
                    item.size = len;
                    Log.i(TAG, "Resolved local filesize for " + fullUri + " -> " + len + " bytes");
                }
            } catch (Throwable ignored) {
            }
        }

        // Skip genuinely new files if size is 0 bytes (file is currently in the middle
        // of being uploaded)
        if (item.size <= 0 && fileId < 0) {
            Log.i(TAG, "syncItemToLocalDb: Skipping 0-byte or uploading file: " + fullUri);
            return false;
        }

        // 3. If genuinely new file (fileId < 0), check for in-place relocation from old
        // path
        if (fileId < 0 && item.oldRelativePath != null && !item.oldRelativePath.isEmpty()) {
            String oldFullUri = serverBaseUri
                    + (item.oldRelativePath.startsWith("/") ? item.oldRelativePath : "/" + item.oldRelativePath);
            if (!oldFullUri.equals(fullUri)) {
                cancelPendingDelete(oldFullUri);
                long relocatedId = relocateLocalFile(oldFullUri, fullUri, item);
                if (relocatedId > 0) {
                    fileId = relocatedId;
                    migrateCloudWatchHistory(item.oldRelativePath, item.relativePath);
                }
            }
        }

        // 3b. Smart media matching (only for genuinely new files)
        if (fileId < 0) {
            String matchedOldUri = findMatchingOldMediaUri(item, serverBaseUri, fullUri);
            if (matchedOldUri != null && !matchedOldUri.equals(fullUri)) {
                Log.i(TAG, "Smart matched existing media for relocation: " + matchedOldUri + " -> " + fullUri);
                cancelPendingDelete(matchedOldUri);
                long relocatedId = relocateLocalFile(matchedOldUri, fullUri, item);
                if (relocatedId > 0) {
                    fileId = relocatedId;
                    String oldRel = matchedOldUri.startsWith(serverBaseUri)
                            ? matchedOldUri.substring(serverBaseUri.length())
                            : matchedOldUri;
                    migrateCloudWatchHistory(oldRel, item.relativePath);
                }
            }
        }

        if (fileId < 0) {
            // Insert into files_scanned raw table which triggers automatic insertion into
            // files with media_type=3
            ContentValues scanValues = new ContentValues();
            String titleToUse = item.title != null && !item.title.isEmpty() ? item.title
                    : (item.displayName != null ? item.displayName : Uri.parse(fullUri).getLastPathSegment());
            scanValues.put(VideoStore.MediaColumns.DATA, fullUri);
            scanValues.put(VideoStore.MediaColumns.DISPLAY_NAME,
                    item.displayName != null ? item.displayName : Uri.parse(fullUri).getLastPathSegment());
            if (item.size > 0)
                scanValues.put(VideoStore.MediaColumns.SIZE, item.size);
            scanValues.put(VideoStore.MediaColumns.TITLE, titleToUse);
            long timestampSec = (item.dateAdded > 0) ? item.dateAdded
                    : ((item.dateModified > 0) ? item.dateModified : 1000000000L);
            scanValues.put(VideoStore.MediaColumns.DATE_ADDED, timestampSec);
            scanValues.put(VideoStore.MediaColumns.DATE_MODIFIED,
                    (item.dateModified > 0) ? item.dateModified : timestampSec);
            scanValues.put(VideoStore.Files.FileColumns.MEDIA_TYPE, VideoStore.Files.FileColumns.MEDIA_TYPE_VIDEO);

            Uri scannedUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned");
            Uri insertedUri = null;
            try {
                insertedUri = cr.insert(scannedUri, scanValues);
            } catch (Throwable t) {
                Log.w(TAG, "Error inserting file into files_scanned: " + fullUri, t);
            }

            if (insertedUri != null) {
                try {
                    long scannedId = Long.parseLong(insertedUri.getLastPathSegment());
                    fileId = scannedId + 2000000000L; // SCANNED_ID_OFFSET
                } catch (Exception ignored) {
                }
            }

            // Fallback: direct insert into raw/files if files_scanned failed
            if (fileId < 0) {
                try {
                    ContentValues fileVals = new ContentValues(scanValues);
                    fileVals.put(VideoStore.Video.VideoColumns.ARCHOS_TITLE, titleToUse);
                    Uri rawInserted = cr.insert(rawFilesUri, fileVals);
                    if (rawInserted != null) {
                        fileId = Long.parseLong(rawInserted.getLastPathSegment());
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Error fallback inserting into raw/files: " + fullUri, t);
                }
            }

            // Re-query fileId if not resolved directly
            if (fileId < 0) {
                try (Cursor cursor = cr.query(rawFilesUri,
                        new String[] { VideoStore.Files.FileColumns._ID },
                        VideoStore.MediaColumns.DATA + " = ?",
                        new String[] { fullUri }, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        fileId = cursor.getLong(0);
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        if (fileId <= 0) {
            Log.e(TAG, "Failed to resolve fileId for: " + fullUri);
            return false;
        }

        // Ensure media_type is explicitly set to MEDIA_TYPE_VIDEO in files table and
        // title/size are set
        ContentValues mediaTypeVal = new ContentValues();
        mediaTypeVal.put(VideoStore.Files.FileColumns.MEDIA_TYPE, VideoStore.Files.FileColumns.MEDIA_TYPE_VIDEO);
        if (item.size > 0)
            mediaTypeVal.put(VideoStore.MediaColumns.SIZE, item.size);
        String resolvedTitle = item.title != null && !item.title.isEmpty() ? item.title
                : (item.displayName != null ? item.displayName : Uri.parse(fullUri).getLastPathSegment());
        if (resolvedTitle != null) {
            mediaTypeVal.put(VideoStore.MediaColumns.TITLE, resolvedTitle);
            mediaTypeVal.put(VideoStore.Video.VideoColumns.ARCHOS_TITLE, resolvedTitle);
        }
        if (item.dateAdded > 0) {
            mediaTypeVal.put(VideoStore.MediaColumns.DATE_ADDED, item.dateAdded);
        }
        if (item.isEpisode()) {
            mediaTypeVal.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                    com.archos.mediascraper.BaseTags.TV_SHOW);
        }
        mediaTypeVal.put("remote_id", fileId);
        try {
            cr.update(rawFilesUri, mediaTypeVal, VideoStore.Files.FileColumns._ID + " = ?",
                    new String[] { String.valueOf(fileId) });
        } catch (Throwable ignored) {
        }

        Log.i(TAG, "syncItemToLocalDb: fullUri=" + fullUri + " resolved fileId=" + fileId + " isMovie=" + item.isMovie()
                + " (movieOnlineId=" + item.movieOnlineId + ")");

        // Restore watch state / bookmark from media cache if available
        UserWatchState cachedWatch = getCachedWatchState(item, fullUri);
        if (cachedWatch != null && cachedWatch.bookmark > 0) {
            ContentValues watchCv = new ContentValues();
            watchCv.put(VideoStore.Video.VideoColumns.BOOKMARK, cachedWatch.bookmark);
            watchCv.put(VideoStore.Video.VideoColumns.ARCHOS_BOOKMARK, cachedWatch.bookmark);
            if (cachedWatch.lastTimePlayed > 0) {
                watchCv.put(VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED, cachedWatch.lastTimePlayed);
            }
            if (cachedWatch.duration > 0 && item.durationMs <= 0) {
                watchCv.put(VideoStore.Video.VideoColumns.DURATION, cachedWatch.duration);
            }
            try {
                cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, watchCv,
                        VideoStore.Video.VideoColumns._ID + " = ?", new String[] { String.valueOf(fileId) });
                Log.i(TAG, "Restored watch bookmark " + cachedWatch.bookmark + "ms for fileId=" + fileId);
            } catch (Throwable ignored) {
            }
        }

        // 3. Update media technical metadata (duration, codecs, resolution)
        ContentValues updateValues = new ContentValues();
        updateValues.put(VideoStore.Files.FileColumns.MEDIA_TYPE, VideoStore.Files.FileColumns.MEDIA_TYPE_VIDEO);
        if (item.dateAdded > 0)
            updateValues.put(VideoStore.MediaColumns.DATE_ADDED, item.dateAdded);
        if (item.size > 0)
            updateValues.put(VideoStore.MediaColumns.SIZE, item.size);
        if (item.durationMs > 0)
            updateValues.put(VideoStore.Video.VideoColumns.DURATION, item.durationMs);
        if (item.videoDefinition > 0)
            updateValues.put(VideoStore.Video.VideoColumns.ARCHOS_VIDEO_DEFINITION, item.videoDefinition);
        if (item.videoStereo > 0)
            updateValues.put(VideoStore.Video.VideoColumns.ARCHOS_VIDEO_STEREO, item.videoStereo);
        if (item.videoCodec != null)
            updateValues.put(VideoStore.Video.VideoColumns.ARCHOS_VIDEO_FOURCC_CODEC, item.videoCodec);
        if (item.audioCodec != null)
            updateValues.put(VideoStore.Video.VideoColumns.ARCHOS_AUDIO_WAVE_CODEC, item.audioCodec);
        if (item.audioChannels > 0)
            updateValues.put(VideoStore.Video.VideoColumns.ARCHOS_NUMBER_OF_CHANNELS, item.audioChannels);
        if (item.subtitleTracksCount > 0)
            updateValues.put(VideoStore.Video.VideoColumns.ARCHOS_NUMBER_OF_SUBTITLE_TRACKS, item.subtitleTracksCount);
        if (item.externalSubtitleCount > 0)
            updateValues.put(VideoStore.Video.VideoColumns.SUBTITLE_COUNT_EXTERNAL, item.externalSubtitleCount);

        if (updateValues.size() > 0) {
            try {
                cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, updateValues,
                        VideoStore.Video.VideoColumns._ID + " = ?", new String[] { String.valueOf(fileId) });
            } catch (Throwable t) {
                Log.w(TAG, "Error updating technical metadata for: " + fullUri, t);
            }
        }

        // Save audio languages & resolution in local ArtworkCache for 0ms instant pill
        // display
        if (item.audioLanguages != null && !item.audioLanguages.isEmpty()) {
            String resStr = "";
            if (item.videoDefinition >= 2160)
                resStr = "4K";
            else if (item.videoDefinition >= 1080)
                resStr = "1080p";
            else if (item.videoDefinition >= 720)
                resStr = "720p";

            com.archos.mediacenter.video.utils.LucentArtworkCache.saveVideoFileInfo(
                    mContext,
                    fullUri,
                    new com.archos.mediacenter.video.utils.LucentArtworkCache.VideoFileInfo(
                            item.audioLanguages,
                            "",
                            resStr,
                            0,
                            "",
                            "",
                            item.size,
                            item.durationMs,
                            ""));
        }

        // 4. Hydrate Scraper Metadata (Tier 1 Global Catalog - only if not already
        // scraped)
        if (!metadataPresent) {
            if (item.isMovie() && item.movieOnlineId != null && item.movieOnlineId > 0) {
                hydrateMovieMetadata(item.movieOnlineId, fileId);
            } else if (item.isEpisode() && item.showOnlineId != null && item.showOnlineId > 0
                    && item.episodeSeason != null && item.episodeNumber != null) {
                hydrateEpisodeMetadata(item.showOnlineId, item.episodeSeason, item.episodeNumber, fileId);
            }
        } else if (item.isEpisode() && item.showOnlineId != null && item.showOnlineId > 0) {
            hydrateShowMetadata(item.showOnlineId);
        }

        // Note: Do not call ensureCloudShowRegistered() when syncing episodes down from
        // Firestore;
        // writing updatedAt back to show_{showOnlineId} on every synced episode causes
        // write amplification
        // and triggers an updatedAt delta-sync feedback loop.

        return true;
    }

    /**
     * Silently and atomically ensures the show's metadata and seasons in Firestore
     * are up to date.
     * Bumps createdAt, serverCreatedAt, dateAdded, dateModified, and updatedAt so
     * the show
     * correctly ranks at the top of Recently Added when new episodes or seasons
     * arrive.
     */
    private void ensureCloudShowRegistered(@NonNull String fullUri, long showOnlineId, int seasonNumber,
            long epDateAddedSec, long epDateModifiedSec, long epUpdatedAtMs, @Nullable String showTitle) {
        if (showOnlineId <= 0)
            return;
        mExecutor.execute(() -> {
            try {
                String serverId = null;
                for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
                    if (fullUri.startsWith(entry.getValue())) {
                        serverId = entry.getKey();
                        break;
                    }
                }
                final String targetServerId = serverId;
                if (targetServerId != null && isServerClaimed(targetServerId)) {
                    com.google.firebase.firestore.DocumentReference showDoc = mFirestore
                            .collection("servers").document(targetServerId)
                            .collection("files").document("show_" + showOnlineId);

                    showDoc.get().addOnSuccessListener(snap -> {
                        long nowMs = System.currentTimeMillis();
                        long nowSec = nowMs / 1000L;
                        long epTimeSec = epDateAddedSec > 0 ? epDateAddedSec
                                : (epDateModifiedSec > 0 ? epDateModifiedSec : 0L);
                        long targetTimeSec = epTimeSec > 0 ? epTimeSec : 1000000000L;
                        long targetTimeMs = targetTimeSec * 1000L;

                        Map<String, Object> updates = new java.util.HashMap<>();
                        if (seasonNumber > 0) {
                            updates.put("seasons", com.google.firebase.firestore.FieldValue.arrayUnion(seasonNumber));
                        }
                        updates.put("updatedAt", nowMs);

                        if (snap != null && snap.exists()) {
                            if (epTimeSec > 0) {
                                Long curCreatedAt = snap.getLong("createdAt");
                                Long curDateAdded = snap.getLong("dateAdded");
                                if (curCreatedAt == null || targetTimeMs > curCreatedAt) {
                                    updates.put("createdAt", targetTimeMs);
                                }
                                if (curDateAdded == null || epTimeSec > curDateAdded) {
                                    updates.put("dateAdded", epTimeSec);
                                    updates.put("dateModified", epTimeSec);
                                }
                            }
                            List<?> curSeasons = (List<?>) snap.get("seasons");
                            int existingCount = curSeasons != null ? curSeasons.size() : 0;
                            if (seasonNumber > existingCount) {
                                updates.put("totalSeasons", seasonNumber);
                            }
                            String curRp = snap.getString("relativePath");
                            if (TextUtils.isEmpty(curRp)) {
                                String cleanBase = mConfiguredServers.get(targetServerId);
                                if (cleanBase != null && fullUri.startsWith(cleanBase)) {
                                    String rel = fullUri.substring(cleanBase.length());
                                    if (rel.startsWith("/"))
                                        rel = rel.substring(1);
                                    String[] parts = rel.split("/");
                                    if (parts.length >= 2) {
                                        updates.put("relativePath", "/" + parts[0] + "/" + parts[1]);
                                    } else if (parts.length == 1) {
                                        updates.put("relativePath", "/" + parts[0]);
                                    }
                                }
                            }
                        } else {
                            updates.put("type", "show");
                            updates.put("showOnlineId", showOnlineId);
                            if (!TextUtils.isEmpty(showTitle)) {
                                updates.put("title", showTitle);
                                updates.put("displayName", showTitle);
                            }
                            updates.put("createdAt", targetTimeMs);
                            updates.put("dateAdded", targetTimeSec);
                            updates.put("dateModified", targetTimeSec);
                            if (seasonNumber > 0) {
                                updates.put("totalSeasons", seasonNumber);
                            }
                        }

                        showDoc.set(updates, com.google.firebase.firestore.SetOptions.merge())
                                .addOnSuccessListener(aVoid -> Log.i(TAG, "Updated show_" + showOnlineId
                                        + " in Firestore: season=" + seasonNumber + ", time=" + targetTimeSec))
                                .addOnFailureListener(
                                        e -> Log.w(TAG, "Failed to update show in Firestore: " + e.getMessage()));
                    });
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error updating show in Firestore: " + t.getMessage());
            }
        });
    }

    /**
     * Resolves Movie metadata directly from TMDb (Ultra-Lightweight / Zero-Quota
     * Burning) and writes to SQLite.
     */
    private void hydrateMovieMetadata(long onlineId, long videoId) {
        String docKey = "movie_" + onlineId;
        CatalogMovie cached = (CatalogMovie) mCatalogCache.get(docKey);

        if (cached != null) {
            saveMovieToDb(cached, videoId);
            return;
        }

        mPendingMovieVideoIds.computeIfAbsent(docKey, k -> new CopyOnWriteArrayList<>()).add(videoId);

        if (mInFlightFetches.add(docKey)) {
            Log.i(TAG, "Direct TMDb hydration for: " + docKey + " (starting fetch)");
            mNetExecutor.execute(() -> {
                try {
                    String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);
                    Map<String, Object> catDoc = TmdbCatalogClient.fetchMovieCatalogDoc(onlineId, tmdbKey);
                    if (catDoc != null) {
                        CatalogMovie movie = CatalogMovie.fromMap(catDoc);
                        if (movie != null) {
                            mCatalogCache.put(docKey, movie);
                            List<Long> pending = mPendingMovieVideoIds.remove(docKey);
                            if (pending != null) {
                                for (Long vid : pending) {
                                    saveMovieToDb(movie, vid);
                                }
                            }
                            scheduleContentResolverNotify();
                        }
                    }
                } catch (Throwable t) {
                    Log.e(TAG, "Error hydrating movie metadata from TMDb: " + docKey, t);
                } finally {
                    mInFlightFetches.remove(docKey);
                }
            });
        }
    }

    private void saveMovieToDb(@NonNull CatalogMovie movie, long videoId) {
        ContentResolver cr = mContext.getContentResolver();

        // Check if movie already exists for this videoId
        long movieId = -1;
        try (Cursor c = cr.query(ScraperStore.Movie.URI.ALL,
                new String[] { ScraperStore.Movie.ID },
                ScraperStore.Movie.VIDEO_ID + " = ?",
                new String[] { String.valueOf(videoId) }, null)) {
            if (c != null && c.moveToFirst()) {
                movieId = c.getLong(0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error checking existing movie: " + t.getMessage());
        }

        ContentValues cv = new ContentValues();
        cv.put(ScraperStore.Movie.VIDEO_ID, videoId);
        cv.put(ScraperStore.Movie.NAME, movie.name != null ? movie.name : "Unknown");
        cv.put(ScraperStore.Movie.YEAR, movie.year);
        if (movie.releaseDate > 0) {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
            cv.put(ScraperStore.Movie.RELEASE_DATE, sdf.format(new java.util.Date(movie.releaseDate)));
        } else if (movie.year > 0) {
            cv.put(ScraperStore.Movie.RELEASE_DATE, String.valueOf(movie.year));
        }
        cv.put(ScraperStore.Movie.RATING, movie.rating);
        cv.put(ScraperStore.Movie.PLOT, movie.plot != null ? movie.plot : "");
        cv.put(ScraperStore.Movie.ONLINE_ID, movie.onlineId);
        if (movie.imdbId != null)
            cv.put(ScraperStore.Movie.IMDB_ID, movie.imdbId);
        if (movie.contentRating != null)
            cv.put(ScraperStore.Movie.CONTENT_RATING, movie.contentRating);
        cv.put(ScraperStore.Movie.ORIGINAL_LANGUAGE, movie.originalLanguage != null ? movie.originalLanguage : "en");
        cv.put(ScraperStore.Movie.ORIGINAL_TITLE, movie.name != null ? movie.name : "");
        cv.put(ScraperStore.Movie.SPOKEN_LANGUAGES, "en");
        cv.put(ScraperStore.Movie.TITLE_LANGUAGE, movie.titleLanguage != null ? movie.titleLanguage : "en");
        if (movie.collectionId != null)
            cv.put(ScraperStore.Movie.COLLECTION_ID, movie.collectionId);
        if (movie.actors != null)
            cv.put(ScraperStore.Movie.ACTORS_FORMATTED, movie.actors);
        if (movie.directors != null)
            cv.put(ScraperStore.Movie.DIRECTORS_FORMATTED, movie.directors);
        if (movie.writers != null)
            cv.put(ScraperStore.Movie.WRITERS_FORMATTED, movie.writers);
        if (movie.genres != null)
            cv.put(ScraperStore.Movie.GERNES_FORMATTED, movie.genres);
        if (movie.studios != null)
            cv.put(ScraperStore.Movie.STUDIOS_FORMATTED, movie.studios);

        Uri rawMovieUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/movie");
        if (movieId < 0) {
            // Ensure files.remote_id matches videoId so the foreign key constraint is
            // satisfied
            try {
                ContentValues remoteIdCv = new ContentValues();
                remoteIdCv.put("remote_id", videoId);
                cr.update(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"), remoteIdCv,
                        VideoStore.Files.FileColumns._ID + " = ? AND (remote_id IS NULL OR remote_id != ?)",
                        new String[] { String.valueOf(videoId), String.valueOf(videoId) });
            } catch (Throwable ignored) {
            }
            try {
                Uri mUri = cr.insert(ScraperStore.Movie.URI.BASE, cv);
                if (mUri != null) {
                    movieId = Long.parseLong(mUri.getLastPathSegment());
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error inserting movie scraper metadata: " + movie.name, t);
            }
            if (movieId < 0) {
                try (Cursor c = cr.query(ScraperStore.Movie.URI.ALL,
                        new String[] { ScraperStore.Movie.ID },
                        ScraperStore.Movie.VIDEO_ID + " = ?",
                        new String[] { String.valueOf(videoId) }, null)) {
                    if (c != null && c.moveToFirst()) {
                        movieId = c.getLong(0);
                    }
                } catch (Throwable ignored) {
                }
            }
        } else {
            try {
                cr.update(rawMovieUri, cv,
                        ScraperStore.Movie.ID + " = ?", new String[] { String.valueOf(movieId) });
            } catch (Throwable t) {
                Log.w(TAG, "Error updating movie scraper metadata: " + movie.name, t);
            }
        }

        if (movie.collectionId != null && movie.collectionId > 0) {
            syncCollection(movie.collectionId, movie.collectionName, movie.collectionPoster, movie.collectionBackdrop);
        }

        if (movieId > 0) {
            Log.i(TAG, "saveMovieToDb: saved movie " + movie.name + " with movieId=" + movieId + " for videoId="
                    + videoId);

            // Link video to scraper movie so it appears in Movies catalog
            ContentValues scraperLink = new ContentValues();
            scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID, movieId);
            scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                    com.archos.mediascraper.BaseTags.MOVIE);
            if (movie.name != null && !movie.name.isEmpty()) {
                scraperLink.put(VideoStore.Video.VideoColumns.TITLE, movie.name);
                scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_TITLE, movie.name);
            }
            if (movie.durationMs > 0) {
                scraperLink.put(VideoStore.Video.VideoColumns.DURATION, movie.durationMs);
            }
            try {
                cr.update(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"), scraperLink,
                        VideoStore.Files.FileColumns._ID + " = ?", new String[] { String.valueOf(videoId) });
                cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, scraperLink,
                        VideoStore.Video.VideoColumns._ID + " = ?", new String[] { String.valueOf(videoId) });
            } catch (Throwable t) {
                Log.w(TAG, "Error linking movie scraper ID to video: " + t.getMessage());
            }

            if (movie.onlineId > 0 && mContext != null) {
                if (movie.posterNoLang != null && !movie.posterNoLang.isEmpty()) {
                    com.archos.mediacenter.video.utils.LucentArtworkCache.setHeroUrl(mContext, "movie", movie.onlineId,
                            true, movie.posterNoLang);
                }
                if (movie.backdropNoLang != null && !movie.backdropNoLang.isEmpty()) {
                    com.archos.mediacenter.video.utils.LucentArtworkCache.setHeroUrl(mContext, "movie", movie.onlineId,
                            false, movie.backdropNoLang);
                }
            }

            ContentValues imageUpdates = new ContentValues();

            // Progressive Poster Hydration (Thumbnail)
            if (movie.posterLargeUrl != null && !movie.posterLargeUrl.isEmpty()) {
                try {
                    ScraperImage poster = new ScraperImage(ScraperImage.Type.MOVIE_POSTER, movie.name);
                    String pUrl = movie.posterLargeUrl.startsWith("http") ? movie.posterLargeUrl
                            : ("https://image.tmdb.org/t/p/w500" + movie.posterLargeUrl);
                    poster.setLargeUrl(pUrl);
                    poster.setThumbUrl(pUrl);
                    poster.generateFileNames(mContext);
                    long posterId = poster.save(mContext, movieId);
                    if (posterId > 0) {
                        imageUpdates.put(ScraperStore.Movie.POSTER_ID, posterId);
                        if (poster.getLargeFile() != null) {
                            imageUpdates.put(ScraperStore.Movie.COVER, poster.getLargeFile());
                        }
                        poster.setRemoteId(movieId);
                        if (poster.getLargeFile() == null || !new java.io.File(poster.getLargeFile()).exists()) {
                            poster.setAsDefaultAndDownloadAsync(mContext);
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Error saving movie poster: " + movie.posterLargeUrl, t);
                }
            }

            // Progressive Backdrop Hydration
            if (movie.backdropLargeUrl != null && !movie.backdropLargeUrl.isEmpty()) {
                try {
                    ScraperImage backdrop = new ScraperImage(ScraperImage.Type.MOVIE_BACKDROP, movie.name);
                    String bUrl = movie.backdropLargeUrl.startsWith("http") ? movie.backdropLargeUrl
                            : ("https://image.tmdb.org/t/p/w1280" + movie.backdropLargeUrl);
                    backdrop.setLargeUrl(bUrl);
                    backdrop.setThumbUrl(bUrl);
                    backdrop.generateFileNames(mContext);
                    long backdropId = backdrop.save(mContext, movieId);
                    if (backdropId > 0) {
                        imageUpdates.put(ScraperStore.Movie.BACKDROP_ID, backdropId);
                        if (backdrop.getLargeFile() != null) {
                            imageUpdates.put(ScraperStore.Movie.BACKDROP, backdrop.getLargeFile());
                        }
                        backdrop.setRemoteId(movieId);
                        if (backdrop.getLargeFile() == null || !new java.io.File(backdrop.getLargeFile()).exists()) {
                            backdrop.setAsDefaultAndDownloadAsync(mContext);
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Error saving movie backdrop: " + movie.backdropLargeUrl, t);
                }
            }

            if (imageUpdates.size() > 0) {
                try {
                    cr.update(rawMovieUri, imageUpdates,
                            ScraperStore.Movie.ID + " = ?", new String[] { String.valueOf(movieId) });
                } catch (Throwable ignored) {
                }
            }
        }

        if (movie.onlineId > 0) {
            if (movie.logo != null && !movie.logo.isEmpty()) {
                LucentArtworkCache.setLogoUrl(mContext, "movie", movie.onlineId, movie.logo);
            }
            if (movie.genres != null && !movie.genres.isEmpty()) {
                LucentArtworkCache.setGenres(mContext, "movie", movie.onlineId, movie.genres);
            }
        }

        // Notify UI to refresh rows (debounced to avoid stuttering)
        scheduleContentResolverNotify();
    }

    public void saveCollectionToDb(long collectionId, String name, String poster, String backdrop) {
        if (collectionId <= 0)
            return;
        mExecutor.execute(() -> {
            try {
                ContentResolver cr = mContext.getContentResolver();
                ContentValues collCv = new ContentValues();
                collCv.put(ScraperStore.MovieCollections.ID, collectionId);
                if (name != null && !name.isEmpty()) {
                    collCv.put(ScraperStore.MovieCollections.NAME, name);
                }
                if (poster != null && !poster.isEmpty() && !"null".equalsIgnoreCase(poster)) {
                    String pUrl = poster.startsWith("http") ? poster
                            : "https://image.tmdb.org/t/p/w500" + poster;
                    collCv.put(ScraperStore.MovieCollections.POSTER_LARGE_URL, pUrl);
                    collCv.put(ScraperStore.MovieCollections.POSTER_LARGE_FILE, pUrl);
                    collCv.put(ScraperStore.MovieCollections.POSTER_THUMB_URL, pUrl);
                    collCv.put(ScraperStore.MovieCollections.POSTER_THUMB_FILE, pUrl);
                    com.archos.mediacenter.video.utils.LucentArtworkCache.setCollectionThumbnail(mContext, collectionId,
                            pUrl);
                }
                if (backdrop != null && !backdrop.isEmpty() && !"null".equalsIgnoreCase(backdrop)) {
                    String bUrl = backdrop.startsWith("http") ? backdrop
                            : "https://image.tmdb.org/t/p/w1280" + backdrop;
                    collCv.put(ScraperStore.MovieCollections.BACKDROP_LARGE_URL, bUrl);
                    collCv.put(ScraperStore.MovieCollections.BACKDROP_LARGE_FILE, bUrl);
                    collCv.put(ScraperStore.MovieCollections.BACKDROP_THUMB_URL, bUrl);
                    collCv.put(ScraperStore.MovieCollections.BACKDROP_THUMB_FILE, bUrl);
                }
                int updated = cr.update(ScraperStore.MovieCollections.URI.BASE, collCv,
                        ScraperStore.MovieCollections.ID + " = ?", new String[] { String.valueOf(collectionId) });
                if (updated == 0) {
                    cr.insert(ScraperStore.MovieCollections.URI.BASE, collCv);
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error saving movie collection " + collectionId + ": " + t.getMessage());
            }
        });
    }

    public void syncAllCollectionsFromCatalog() {
        // No-op: collections are resolved direct-to-device from TMDb (Zero Firestore
        // quota)
    }

    public void syncCollection(long collectionId, String nameFallback, String posterFallback, String backdropFallback) {
        if (collectionId <= 0)
            return;
        if (nameFallback != null && !nameFallback.isEmpty() && posterFallback != null && !posterFallback.isEmpty()) {
            saveCollectionToDb(collectionId, nameFallback, posterFallback, backdropFallback);
        }
        String collDocKey = "collection_" + collectionId;
        Map<String, Object> cached = getCatalogDocSync(collDocKey);
        if (cached != null) {
            String name = cached.get("name") != null ? String.valueOf(cached.get("name")) : nameFallback;
            String poster = cached.get("posterPath") != null ? String.valueOf(cached.get("posterPath"))
                    : posterFallback;
            String backdrop = cached.get("backdropPath") != null ? String.valueOf(cached.get("backdropPath"))
                    : backdropFallback;
            saveCollectionToDb(collectionId, name, poster, backdrop);
            return;
        }

        mExecutor.execute(() -> {
            try {
                String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);
                Map<String, Object> data = TmdbCatalogClient.fetchCollectionCatalogDoc(collectionId, tmdbKey);
                if (data != null) {
                    mCatalogCache.put(collDocKey, data);
                    String name = data.get("name") != null ? String.valueOf(data.get("name")) : nameFallback;
                    String poster = data.get("posterPath") != null ? String.valueOf(data.get("posterPath"))
                            : posterFallback;
                    String backdrop = data.get("backdropPath") != null ? String.valueOf(data.get("backdropPath"))
                            : backdropFallback;
                    saveCollectionToDb(collectionId, name, poster, backdrop);
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error fetching collection from TMDb: " + collDocKey, t);
            }
        });
    }

    private void ensureSeasonEpisodesLoaded(@NonNull CatalogShow show, int season, @NonNull String tmdbKey) {
        if (season < 0 || show.onlineId <= 0)
            return;
        CatalogShow.SeasonDetails details = show.seasons.get(String.valueOf(season));
        if (details != null && details.episodes != null && !details.episodes.isEmpty()) {
            return; // Already loaded!
        }
        try {
            List<Map<String, Object>> epMaps = TmdbCatalogClient.fetchSeasonEpisodes(show.onlineId, season, tmdbKey);
            if (epMaps != null && !epMaps.isEmpty()) {
                if (details == null) {
                    details = new CatalogShow.SeasonDetails();
                    details.seasonNumber = season;
                    details.name = (season == 0) ? "Specials" : ("Season " + season);
                    show.seasons.put(String.valueOf(season), details);
                }
                List<CatalogEpisode> epList = new ArrayList<>();
                for (Map<String, Object> m : epMaps) {
                    CatalogEpisode ep = CatalogEpisode.fromMap(m);
                    ep.season = season;
                    epList.add(ep);
                }
                details.episodes = epList;
            }
        } catch (Throwable t) {
            Log.w(TAG,
                    "Error loading season " + season + " episodes for show " + show.onlineId + ": " + t.getMessage());
        }
    }

    /**
     * Resolves Episode and Show metadata directly from TMDb (Ultra-Lightweight /
     * Zero-Quota Burning) and writes to SQLite.
     */
    private void hydrateEpisodeMetadata(long showOnlineId, int season, int episode, long videoId) {
        String docKey = "tv_" + showOnlineId;
        CatalogShow cached = (CatalogShow) mCatalogCache.get(docKey);

        if (cached != null) {
            String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);
            ensureSeasonEpisodesLoaded(cached, season, tmdbKey);
            saveEpisodeToDb(cached, season, episode, videoId);
            return;
        }

        mPendingEpisodeRequests.computeIfAbsent(docKey, k -> new CopyOnWriteArrayList<>())
                .add(new PendingEpReq(season, episode, videoId));

        if (mInFlightFetches.add(docKey)) {
            Log.i(TAG, "Direct TMDb hydration for: " + docKey + " (starting in-flight fetch)");
            mNetExecutor.execute(() -> {
                try {
                    String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);
                    Map<String, Object> catDoc = TmdbCatalogClient.fetchShowCatalogDoc(showOnlineId, tmdbKey);
                    if (catDoc != null) {
                        CatalogShow show = CatalogShow.fromMap(catDoc);
                        if (show != null) {
                            mCatalogCache.put(docKey, show);
                            saveShowToDb(show);
                            List<PendingEpReq> pending = mPendingEpisodeRequests.remove(docKey);
                            if (pending != null) {
                                for (PendingEpReq req : pending) {
                                    ensureSeasonEpisodesLoaded(show, req.season, tmdbKey);
                                    saveEpisodeToDb(show, req.season, req.episode, req.videoId);
                                }
                            }
                            scheduleContentResolverNotify();
                        }
                    }
                } catch (Throwable t) {
                    Log.e(TAG, "Error hydrating episode metadata from TMDb: " + docKey, t);
                } finally {
                    mInFlightFetches.remove(docKey);
                }
            });
        }
    }

    public interface CatalogShowCallback {
        void onShowLoaded(@Nullable CatalogShow show);
    }

    public void getCatalogShow(long showOnlineId, @NonNull CatalogShowCallback callback) {
        if (showOnlineId <= 0) {
            callback.onShowLoaded(null);
            return;
        }
        String docKey = "tv_" + showOnlineId;
        CatalogShow cached = (CatalogShow) mCatalogCache.get(docKey);
        if (cached != null) {
            callback.onShowLoaded(cached);
            return;
        }
        mNetExecutor.execute(() -> {
            try {
                String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);
                Map<String, Object> catDoc = TmdbCatalogClient.fetchShowCatalogDoc(showOnlineId, tmdbKey);
                if (catDoc != null) {
                    CatalogShow show = CatalogShow.fromMap(catDoc);
                    if (show != null) {
                        mCatalogCache.put(docKey, show);
                        callback.onShowLoaded(show);
                        return;
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error fetching show doc from TMDb: " + docKey, t);
            }
            callback.onShowLoaded(null);
        });
    }

    public CatalogShow getCachedCatalogShow(long showOnlineId) {
        if (showOnlineId <= 0)
            return null;
        return (CatalogShow) mCatalogCache.get("tv_" + showOnlineId);
    }

    public long saveShowToDb(@NonNull CatalogShow show) {
        ContentResolver cr = mContext.getContentResolver();

        // 1. Ensure Show exists in show table
        long showId = -1;
        try (Cursor cursor = cr.query(ScraperStore.Show.URI.ALL,
                new String[] { ScraperStore.Show.ID },
                ScraperStore.Show.ONLINE_ID + " = ?",
                new String[] { String.valueOf(show.onlineId) }, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                showId = cursor.getLong(0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error checking existing show: " + t.getMessage());
        }

        String baseName = (show.name != null && !show.name.trim().isEmpty()) ? show.name.trim() : "Unknown";
        String finalShowName = baseName;

        if (showId < 0) {
            try (Cursor cursor = cr.query(ScraperStore.Show.URI.ALL,
                    new String[] { ScraperStore.Show.ID, ScraperStore.Show.ONLINE_ID },
                    ScraperStore.Show.NAME + " = ?",
                    new String[] { baseName }, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    long existingId = cursor.getLong(0);
                    long existingOnlineId = cursor.isNull(1) ? 0L : cursor.getLong(1);
                    if (existingOnlineId <= 0 || existingOnlineId == show.onlineId) {
                        showId = existingId;
                    } else {
                        // Another show with the same name but a DIFFERENT onlineId already exists.
                        // Disambiguate name_show (UNIQUE column) instead of overwriting the other show!
                        String disambiguated = baseName + " (" + show.onlineId + ")";
                        if (show.premiered > 0) {
                            java.util.Calendar cal = java.util.Calendar.getInstance();
                            cal.setTimeInMillis(show.premiered);
                            int yr = cal.get(java.util.Calendar.YEAR);
                            if (yr > 1900) {
                                String withYear = baseName + " (" + yr + ")";
                                boolean yearNameTaken = false;
                                try (Cursor yc = cr.query(ScraperStore.Show.URI.ALL,
                                        new String[] { ScraperStore.Show.ID, ScraperStore.Show.ONLINE_ID },
                                        ScraperStore.Show.NAME + " = ?",
                                        new String[] { withYear }, null)) {
                                    if (yc != null && yc.moveToFirst()) {
                                        long yExistingOnlineId = yc.isNull(1) ? 0L : yc.getLong(1);
                                        if (yExistingOnlineId > 0 && yExistingOnlineId != show.onlineId) {
                                            yearNameTaken = true;
                                        } else {
                                            showId = yc.getLong(0);
                                        }
                                    }
                                } catch (Throwable ignored) {
                                }
                                if (!yearNameTaken) {
                                    disambiguated = withYear;
                                }
                            }
                        }
                        finalShowName = disambiguated;
                    }
                }
            } catch (Throwable ignored) {
            }
        } else {
            // Preserve existing unique name_show if updating an already-disambiguated row
            try (Cursor cursor = cr.query(ScraperStore.Show.URI.ALL,
                    new String[] { ScraperStore.Show.NAME },
                    ScraperStore.Show.ID + " = ?",
                    new String[] { String.valueOf(showId) }, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    String existingName = cursor.getString(0);
                    if (existingName != null && !existingName.trim().isEmpty()) {
                        finalShowName = existingName;
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        if (show.onlineId > 0 && mContext != null) {
            if (show.posterNoLang != null && !show.posterNoLang.isEmpty()) {
                com.archos.mediacenter.video.utils.LucentArtworkCache.setHeroUrl(mContext, "show", show.onlineId, true,
                        show.posterNoLang);
            }
            if (show.backdropNoLang != null && !show.backdropNoLang.isEmpty()) {
                com.archos.mediacenter.video.utils.LucentArtworkCache.setHeroUrl(mContext, "show", show.onlineId, false,
                        show.backdropNoLang);
            }
        }

        ContentValues sv = new ContentValues();
        sv.put(ScraperStore.Show.NAME, finalShowName);
        sv.put(ScraperStore.Show.PREMIERED, show.premiered);
        sv.put(ScraperStore.Show.RATING, show.rating);
        sv.put(ScraperStore.Show.PLOT, show.plot != null ? show.plot : "");
        sv.put(ScraperStore.Show.ONLINE_ID, show.onlineId);
        if (show.imdbId != null)
            sv.put(ScraperStore.Show.IMDB_ID, show.imdbId);
        if (show.contentRating != null)
            sv.put(ScraperStore.Show.CONTENT_RATING, show.contentRating);
        sv.put(ScraperStore.Show.ORIGINAL_LANGUAGE, show.originalLanguage != null ? show.originalLanguage : "en");
        sv.put(ScraperStore.Show.ORIGINAL_TITLE, show.name != null ? show.name : finalShowName);
        sv.put(ScraperStore.Show.SPOKEN_LANGUAGES, "en");
        sv.put(ScraperStore.Show.TITLE_LANGUAGE, "en");
        if (show.actors != null)
            sv.put(ScraperStore.Show.ACTORS_FORMATTED, show.actors);
        if (show.directors != null)
            sv.put(ScraperStore.Show.DIRECTORS_FORMATTED, show.directors);
        if (show.genres != null) {
            sv.put(ScraperStore.Show.GERNES_FORMATTED, show.genres);
            if (show.genres.toLowerCase().contains("animation")) {
                sv.put(ScraperStore.Show.GENRE_IDS, ",16,");
            }
        }
        if (show.studios != null)
            sv.put(ScraperStore.Show.STUDIOS_FORMATTED, show.studios);

        Uri rawShowUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/show");
        if (showId < 0) {
            try {
                Uri sUri = cr.insert(ScraperStore.Show.URI.BASE, sv);
                if (sUri != null) {
                    showId = Long.parseLong(sUri.getLastPathSegment());
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error inserting show metadata: " + show.name, t);
            }
            if (showId < 0) {
                try (Cursor cursor = cr.query(ScraperStore.Show.URI.ALL,
                        new String[] { ScraperStore.Show.ID },
                        ScraperStore.Show.ONLINE_ID + " = ?",
                        new String[] { String.valueOf(show.onlineId) }, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        showId = cursor.getLong(0);
                    }
                } catch (Throwable ignored) {
                }
            }
        } else {
            try {
                cr.update(rawShowUri, sv,
                        ScraperStore.Show.ID + " = ?", new String[] { String.valueOf(showId) });
            } catch (Throwable t) {
                Log.w(TAG, "Error updating show metadata: " + show.name, t);
            }
        }

        if (showId > 0) {
            ContentValues showImages = new ContentValues();
            if (show.posterLargeUrl != null && !show.posterLargeUrl.isEmpty()) {
                try {
                    long pId = -1;
                    Uri rawShowPostersUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/show_posters");
                    try (Cursor pc = cr.query(rawShowPostersUri, new String[] { "_id" },
                            "show_id = ?", new String[] { String.valueOf(showId) }, null)) {
                        if (pc != null && pc.moveToFirst()) {
                            pId = pc.getLong(0);
                        }
                    } catch (Throwable ignored) {
                    }

                    ScraperImage sp = new ScraperImage(ScraperImage.Type.SHOW_POSTER, show.name);
                    String pUrl = show.posterLargeUrl.startsWith("http") ? show.posterLargeUrl
                            : ("https://image.tmdb.org/t/p/w500" + show.posterLargeUrl);
                    sp.setLargeUrl(pUrl);
                    sp.setThumbUrl(pUrl);
                    sp.generateFileNames(mContext);

                    if (pId < 0) {
                        pId = sp.save(mContext, showId);
                    } else {
                        ContentValues upCv = sp.toContentValues(showId);
                        cr.update(rawShowPostersUri, upCv, "_id = ?", new String[] { String.valueOf(pId) });
                    }

                    if (pId > 0) {
                        showImages.put(ScraperStore.Show.POSTER_ID, pId);
                        if (sp.getLargeFile() != null) {
                            showImages.put(ScraperStore.Show.COVER, sp.getLargeFile());
                        }
                        sp.setRemoteId(showId);
                        if (sp.getLargeFile() == null || !new java.io.File(sp.getLargeFile()).exists()) {
                            sp.setAsDefaultAndDownloadAsync(mContext);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }

            if (show.backdropLargeUrl != null && !show.backdropLargeUrl.isEmpty()) {
                try {
                    long bId = -1;
                    Uri rawShowBackdropsUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/show_backdrops");
                    try (Cursor bc = cr.query(rawShowBackdropsUri, new String[] { "_id" },
                            "show_id = ?", new String[] { String.valueOf(showId) }, null)) {
                        if (bc != null && bc.moveToFirst()) {
                            bId = bc.getLong(0);
                        }
                    } catch (Throwable ignored) {
                    }

                    ScraperImage sb = new ScraperImage(ScraperImage.Type.SHOW_BACKDROP, show.name);
                    String bUrl = show.backdropLargeUrl.startsWith("http") ? show.backdropLargeUrl
                            : ("https://image.tmdb.org/t/p/w1280" + show.backdropLargeUrl);
                    sb.setLargeUrl(bUrl);
                    sb.setThumbUrl(bUrl);
                    sb.generateFileNames(mContext);

                    if (bId < 0) {
                        bId = sb.save(mContext, showId);
                    } else {
                        ContentValues upCv = sb.toContentValues(showId);
                        cr.update(rawShowBackdropsUri, upCv, "_id = ?", new String[] { String.valueOf(bId) });
                    }

                    if (bId > 0) {
                        showImages.put(ScraperStore.Show.BACKDROP_ID, bId);
                        if (sb.getLargeFile() != null) {
                            showImages.put(ScraperStore.Show.BACKDROP, sb.getLargeFile());
                        }
                        sb.setRemoteId(showId);
                        if (sb.getLargeFile() == null || !new java.io.File(sb.getLargeFile()).exists()) {
                            sb.setAsDefaultAndDownloadAsync(mContext);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }

            if (showImages.size() > 0) {
                try {
                    cr.update(rawShowUri, showImages,
                            ScraperStore.Show.ID + " = ?", new String[] { String.valueOf(showId) });
                } catch (Throwable ignored) {
                }
            }
        }

        if (show.onlineId > 0) {
            if (show.logo != null && !show.logo.isEmpty()) {
                LucentArtworkCache.setLogoUrl(mContext, "tv", show.onlineId, show.logo);
            }
            if (show.genres != null && !show.genres.isEmpty()) {
                LucentArtworkCache.setGenres(mContext, "tv", show.onlineId, show.genres);
            }
            LucentArtworkCache.setSeriesAirDates(mContext, show.onlineId, show.releaseDate, show.lastAirDate,
                    show.status);
        }

        scheduleContentResolverNotify();
        return showId;
    }

    public void hydrateShowMetadata(long showOnlineId) {
        if (showOnlineId <= 0)
            return;
        String docKey = "tv_" + showOnlineId;
        CatalogShow cached = (CatalogShow) mCatalogCache.get(docKey);
        if (cached != null) {
            saveShowToDb(cached);
            return;
        }
        if (mInFlightFetches.add(docKey)) {
            mNetExecutor.execute(() -> {
                try {
                    String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);
                    Map<String, Object> catDoc = TmdbCatalogClient.fetchShowCatalogDoc(showOnlineId, tmdbKey);
                    if (catDoc != null) {
                        CatalogShow show = CatalogShow.fromMap(catDoc);
                        if (show != null) {
                            mCatalogCache.put(docKey, show);
                            saveShowToDb(show);
                            List<PendingEpReq> pending = mPendingEpisodeRequests.remove(docKey);
                            if (pending != null) {
                                for (PendingEpReq req : pending) {
                                    ensureSeasonEpisodesLoaded(show, req.season, tmdbKey);
                                    saveEpisodeToDb(show, req.season, req.episode, req.videoId);
                                }
                            }
                            scheduleContentResolverNotify();
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Error hydrating show metadata from TMDb: " + docKey, t);
                } finally {
                    mInFlightFetches.remove(docKey);
                }
            });
        }
    }

    private void saveEpisodeToDb(@NonNull CatalogShow show, int season, int episodeNum, long videoId) {
        ContentResolver cr = mContext.getContentResolver();
        long showId = saveShowToDb(show);

        // 2. Insert Episode
        Uri rawEpisodeUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/episode");
        long existingEpisodeId = -1;
        try (Cursor c = cr.query(rawEpisodeUri,
                new String[] { ScraperStore.Episode.ID },
                ScraperStore.Episode.VIDEO_ID + " = ?",
                new String[] { String.valueOf(videoId) }, null)) {
            if (c != null && c.moveToFirst()) {
                existingEpisodeId = c.getLong(0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error checking existing episode: " + t.getMessage());
        }

        CatalogEpisode ep = show.findEpisode(season, episodeNum);
        ContentValues ev = new ContentValues();
        ev.put(ScraperStore.Episode.VIDEO_ID, videoId);
        ev.put(ScraperStore.Episode.SHOW, showId > 0 ? showId : 0);
        ev.put(ScraperStore.Episode.NAME, ep != null && ep.name != null ? ep.name : ("Episode " + episodeNum));
        ev.put(ScraperStore.Episode.SEASON, season);
        ev.put(ScraperStore.Episode.NUMBER, episodeNum);
        if (ep != null) {
            ev.put(ScraperStore.Episode.AIRED, ep.aired);
            ev.put(ScraperStore.Episode.RATING, ep.rating);
            ev.put(ScraperStore.Episode.PLOT, ep.plot != null ? ep.plot : "");
            ev.put(ScraperStore.Episode.ONLINE_ID, ep.onlineId);
            if (ep.imdbId != null)
                ev.put(ScraperStore.Episode.IMDB_ID, ep.imdbId);
            if (ep.pictureUrl != null)
                ev.put(ScraperStore.Episode.PICTURE, ep.pictureUrl);
        }

        long episodeId = existingEpisodeId;
        if (existingEpisodeId < 0) {
            // Ensure files.remote_id matches videoId so the foreign key constraint is
            // satisfied
            try {
                ContentValues remoteIdCv = new ContentValues();
                remoteIdCv.put("remote_id", videoId);
                cr.update(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"), remoteIdCv,
                        VideoStore.Files.FileColumns._ID + " = ? AND (remote_id IS NULL OR remote_id != ?)",
                        new String[] { String.valueOf(videoId), String.valueOf(videoId) });
            } catch (Throwable ignored) {
            }
            try {
                Uri eUri = cr.insert(ScraperStore.Episode.URI.BASE, ev);
                if (eUri != null) {
                    episodeId = Long.parseLong(eUri.getLastPathSegment());
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error inserting episode metadata: S" + season + "E" + episodeNum, t);
            }
        } else {
            try {
                cr.update(rawEpisodeUri, ev, ScraperStore.Episode.ID + " = ?",
                        new String[] { String.valueOf(existingEpisodeId) });
            } catch (Throwable t) {
                Log.w(TAG, "Error updating episode metadata: S" + season + "E" + episodeNum, t);
            }
        }

        if (episodeId > 0) {
            // Link video to scraper episode and show so it appears in TV Shows catalog
            ContentValues scraperLink = new ContentValues();
            scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID, episodeId);
            scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                    com.archos.mediascraper.BaseTags.TV_SHOW);
            if (ep != null && ep.name != null && !ep.name.isEmpty()) {
                scraperLink.put(VideoStore.Video.VideoColumns.TITLE, ep.name);
                scraperLink.put(VideoStore.Video.VideoColumns.ARCHOS_TITLE, ep.name);
            }
            long epDur = ep != null && ep.durationMs > 0 ? ep.durationMs : 0;
            if (epDur > 0) {
                scraperLink.put(VideoStore.Video.VideoColumns.DURATION, epDur);
            }
            try {
                cr.update(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files"), scraperLink,
                        VideoStore.Files.FileColumns._ID + " = ?", new String[] { String.valueOf(videoId) });
                cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, scraperLink,
                        VideoStore.Video.VideoColumns._ID + " = ?", new String[] { String.valueOf(videoId) });
            } catch (Throwable t) {
                Log.w(TAG, "Error linking episode scraper ID to video: " + t.getMessage());
            }
        }

        // Notify UI to refresh rows (debounced)
        scheduleContentResolverNotify();
    }

    /**
     * Tier 3: Pushes playback progress to the user's private cloud history given
     * the video Uri.
     */
    public void pushWatchProgress(@NonNull Uri videoUri, int resumeMs, int durationMs, long lastPlayedTime) {
        pushWatchProgress(videoUri, resumeMs, durationMs, lastPlayedTime, 0);
    }

    public void pushWatchProgress(@NonNull Uri videoUri, int resumeMs, int durationMs, long lastPlayedTime,
            int hiddenByUser) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null)
            return;

        String uriStr = videoUri.toString();
        ContentResolver cr = mContext.getContentResolver();
        if (uriStr.startsWith("content://com.lucent.media.video/")) {
            String lastSeg = videoUri.getLastPathSegment();
            if (lastSeg != null && lastSeg.matches("\\d+")) {
                try (Cursor cId = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] { VideoStore.MediaColumns.DATA },
                        VideoStore.Video.VideoColumns._ID + " = ?",
                        new String[] { lastSeg }, null)) {
                    if (cId != null && cId.moveToFirst()) {
                        String realData = cId.getString(0);
                        if (realData != null && !realData.isEmpty() && !realData.startsWith("content://")) {
                            uriStr = realData;
                            videoUri = Uri.parse(realData);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        String matchedServerId = null;
        String relativePath = null;
        for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
            String base = entry.getValue();
            if (uriStr.startsWith(base)) {
                matchedServerId = entry.getKey();
                relativePath = uriStr.substring(base.length());
                break;
            }
        }
        if (relativePath == null) {
            relativePath = videoUri.getPath();
        }

        String fileId = mUriToFileIdMap.get(uriStr);
        if (fileId == null) {
            fileId = generateFileId(relativePath != null ? relativePath : uriStr);
        }

        UserWatchState state = new UserWatchState(resumeMs, durationMs, lastPlayedTime, relativePath, matchedServerId);
        state.hiddenByUser = hiddenByUser;
        try (Cursor c = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                new String[] { "m_online_id", "s_online_id", "e_season", "e_episode",
                        VideoStore.MediaColumns.DISPLAY_NAME },
                VideoStore.MediaColumns.DATA + " = ?",
                new String[] { uriStr }, null)) {
            if (c != null && c.moveToFirst()) {
                state.movieOnlineId = c.getLong(0);
                state.showOnlineId = c.getLong(1);
                state.season = c.getInt(2);
                state.episode = c.getInt(3);
                String disp = c.getString(4);
                if (disp != null)
                    state.filename = disp;
            }
        } catch (Throwable ignored) {
        }

        // Populate in-memory media watch cache (bypass stale check for explicit
        // LAST_POSITION_END)
        if (state.movieOnlineId > 0) {
            UserWatchState existing = mMediaWatchCache.get("movie_" + state.movieOnlineId);
            if (resumeMs != PlayerActivity.LAST_POSITION_END && existing != null
                    && existing.lastTimePlayed > lastPlayedTime) {
                Log.i(TAG, "Ignoring stale push for movie_" + state.movieOnlineId + " (cached="
                        + existing.lastTimePlayed + " > incoming=" + lastPlayedTime + ")");
                return;
            }
            mMediaWatchCache.put("movie_" + state.movieOnlineId, state);
        }
        if (state.showOnlineId > 0) {
            UserWatchState existing = mMediaWatchCache
                    .get("show_" + state.showOnlineId + "_s" + state.season + "_e" + state.episode);
            if (resumeMs != PlayerActivity.LAST_POSITION_END && existing != null
                    && existing.lastTimePlayed > lastPlayedTime) {
                Log.i(TAG, "Ignoring stale push for show episode (cached=" + existing.lastTimePlayed + " > incoming="
                        + lastPlayedTime + ")");
                return;
            }
            mMediaWatchCache.put("show_" + state.showOnlineId + "_s" + state.season + "_e" + state.episode, state);
        }
        if (state.filename != null)
            mMediaWatchCache.put("file_" + state.filename.toLowerCase(), state);

        final String activeProfileId = getActiveProfileId();
        final String finalFileId = fileId;
        saveWatchStateToLocalProfile(activeProfileId, finalFileId, state);
        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("watch_history")
                .document(fileId)
                .set(state)
                .addOnSuccessListener(aVoid -> Log.d(TAG,
                        "Pushed watch progress to cloud for " + finalFileId + " [profile: " + activeProfileId + "] ("
                                + resumeMs + "/" + durationMs + " hidden=" + hiddenByUser + ")"))
                .addOnFailureListener(
                        e -> Log.w(TAG, "Failed to push watch state to cloud for file: " + finalFileId, e));

        if (hiddenByUser == 1 || resumeMs == PlayerActivity.LAST_POSITION_END || state.isFullyWatched()) {
            deleteFromCurrentlyWatching(videoUri);
            if (state.movieOnlineId > 0)
                deleteFromCurrentlyWatching("movie_" + state.movieOnlineId);
            if (state.showOnlineId > 0)
                deleteFromCurrentlyWatching("show_" + state.showOnlineId);
        } else if (resumeMs > 0 && hiddenByUser == 0) {
            boolean isUnresolvedContentUri = uriStr.startsWith("content://")
                    && state.movieOnlineId <= 0 && state.showOnlineId <= 0;
            if (!isUnresolvedContentUri) {
                saveWatchStateToCurrentlyWatching(finalFileId, state, uriStr);
            }
        }
    }

    /**
     * Removes a video from the user's cloud watch history (used when user marks as
     * unwatched / removes from history).
     */
    public void deleteWatchHistory(@Nullable Video video) {
        if (video == null)
            return;
        FirebaseUser user = getRealCurrentUser();
        final String activeProfileId = getActiveProfileId();

        if (video instanceof Episode ep) {
            long showId = ep.getOnlineId();
            int season = ep.getSeasonNumber();
            int episode = ep.getEpisodeNumber();
            if (showId > 0) {
                mMediaWatchCache.remove("show_" + showId + "_s" + season + "_e" + episode);
                if (user != null) {
                    mFirestore.collection("users").document(user.getUid())
                            .collection("profiles").document(activeProfileId)
                            .collection("watch_history")
                            .whereEqualTo("showOnlineId", showId)
                            .whereEqualTo("season", season)
                            .whereEqualTo("episode", episode)
                            .get()
                            .addOnSuccessListener(snaps -> {
                                if (snaps != null) {
                                    for (DocumentSnapshot doc : snaps.getDocuments()) {
                                        doc.getReference().delete();
                                        removeWatchStateFromLocalProfile(activeProfileId, doc.getId());
                                    }
                                }
                            });
                }
            }
        } else if (video instanceof Movie m && m.getMovieId() > 0) {
            long movieId = m.getMovieId();
            mMediaWatchCache.remove("movie_" + movieId);
            if (user != null) {
                mFirestore.collection("users").document(user.getUid())
                        .collection("profiles").document(activeProfileId)
                        .collection("watch_history")
                        .whereEqualTo("movieOnlineId", movieId)
                        .get()
                        .addOnSuccessListener(snaps -> {
                            if (snaps != null) {
                                for (DocumentSnapshot doc : snaps.getDocuments()) {
                                    doc.getReference().delete();
                                    removeWatchStateFromLocalProfile(activeProfileId, doc.getId());
                                }
                            }
                        });
            }
        }
        if (video.getName() != null) {
            mMediaWatchCache.remove("file_" + video.getName().toLowerCase());
        }
        if (video.getFileUri() != null) {
            deleteWatchHistory(video.getFileUri());
        }
        deleteFromCurrentlyWatching(video);
    }

    /**
     * Marks all episodes of a show (or a specific season if seasonNumber > 0) as
     * watched or unwatched in Firestore,
     * including episodes not yet lazy-loaded into local SQLite.
     */
    public void markShowOrSeasonWatchedInCloud(final long showOnlineId, final int seasonNumber, final boolean watched) {
        if (showOnlineId <= 0)
            return;
        mExecutor.execute(() -> {
            try {
                FirebaseUser user = getRealCurrentUser();
                if (user == null)
                    return;
                final String activeProfileId = getActiveProfileId();
                final long nowSec = System.currentTimeMillis() / 1000L;
                com.google.firebase.firestore.CollectionReference whRef = mFirestore
                        .collection("users").document(user.getUid())
                        .collection("profiles").document(activeProfileId)
                        .collection("watch_history");

                if (!watched) {
                    Query q = whRef.whereEqualTo("showOnlineId", showOnlineId);
                    if (seasonNumber > 0) {
                        q = q.whereEqualTo("season", seasonNumber);
                    }
                    QuerySnapshot snaps = Tasks.await(q.get(), 12, TimeUnit.SECONDS);
                    if (snaps != null && !snaps.isEmpty()) {
                        com.google.firebase.firestore.WriteBatch batch = mFirestore.batch();
                        int ops = 0;
                        for (DocumentSnapshot doc : snaps.getDocuments()) {
                            batch.delete(doc.getReference());
                            removeWatchStateFromLocalProfile(activeProfileId, doc.getId());
                            Long s = doc.getLong("season");
                            Long e = doc.getLong("episode");
                            if (s != null && e != null) {
                                mMediaWatchCache.remove("show_" + showOnlineId + "_s" + s + "_e" + e);
                            }
                            if (++ops >= 400) {
                                Tasks.await(batch.commit(), 12, TimeUnit.SECONDS);
                                batch = mFirestore.batch();
                                ops = 0;
                            }
                        }
                        if (ops > 0) {
                            Tasks.await(batch.commit(), 12, TimeUnit.SECONDS);
                        }
                    }
                    if (seasonNumber <= 0) {
                        deleteFromCurrentlyWatching("show_" + showOnlineId);
                    }
                    return;
                }

                // Mark as watched in Firestore across all configured servers
                deleteFromCurrentlyWatching("show_" + showOnlineId);
                Map<String, String> servers = getAllServerBases();
                com.google.firebase.firestore.WriteBatch batch = mFirestore.batch();
                int ops = 0;

                for (Map.Entry<String, String> entry : servers.entrySet()) {
                    String serverId = entry.getKey();
                    Query q = mFirestore.collection("servers").document(serverId)
                            .collection("files")
                            .whereEqualTo("showOnlineId", showOnlineId);
                    if (seasonNumber > 0) {
                        q = q.whereEqualTo("episodeSeason", seasonNumber);
                    }
                    QuerySnapshot snaps = Tasks.await(q.get(), 15, TimeUnit.SECONDS);
                    if (snaps == null || snaps.isEmpty())
                        continue;

                    for (DocumentSnapshot doc : snaps.getDocuments()) {
                        if ("show".equals(doc.getString("type")))
                            continue;
                        String relPath = doc.getString("relativePath");
                        if (relPath == null)
                            relPath = doc.getString("relative_path");
                        if (relPath != null && (relPath.contains("/season_") || relPath.contains("#season")))
                            continue;

                        Long sLong = doc.getLong("episodeSeason");
                        Long eLong = doc.getLong("episodeNumber");
                        int s = sLong != null ? sLong.intValue() : 0;
                        int e = eLong != null ? eLong.intValue() : 0;
                        if (e <= 0)
                            continue;

                        Long durLong = doc.getLong("durationMs");
                        if (durLong == null)
                            durLong = doc.getLong("duration");
                        int durMs = durLong != null ? durLong.intValue() : 0;
                        String disp = doc.getString("displayName");
                        if (disp == null)
                            disp = doc.getString("title");

                        UserWatchState state = new UserWatchState(
                                PlayerActivity.LAST_POSITION_END, durMs, nowSec, relPath, serverId);
                        state.showOnlineId = showOnlineId;
                        state.season = s;
                        state.episode = e;
                        state.filename = disp;

                        mMediaWatchCache.put("show_" + showOnlineId + "_s" + s + "_e" + e, state);
                        saveWatchStateToLocalProfile(activeProfileId, doc.getId(), state);
                        batch.set(whRef.document(doc.getId()), state);
                        if (++ops >= 400) {
                            Tasks.await(batch.commit(), 15, TimeUnit.SECONDS);
                            batch = mFirestore.batch();
                            ops = 0;
                        }
                    }
                }
                if (ops > 0) {
                    Tasks.await(batch.commit(), 15, TimeUnit.SECONDS);
                }
                Log.i(TAG, "markShowOrSeasonWatchedInCloud: synced show=" + showOnlineId
                        + " season=" + seasonNumber + " watched=" + watched);
            } catch (Throwable t) {
                Log.w(TAG, "markShowOrSeasonWatchedInCloud failed: " + t.getMessage());
            }
        });
    }

    public void deleteWatchHistory(@NonNull Uri videoUri) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null)
            return;
        String uriStr = videoUri.toString();
        String fileId = mUriToFileIdMap.get(uriStr);
        String relativePath = null;
        for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
            String base = entry.getValue();
            if (uriStr.startsWith(base)) {
                relativePath = uriStr.substring(base.length());
                break;
            }
        }
        if (fileId == null) {
            fileId = generateFileId(relativePath != null ? relativePath : uriStr);
        }

        final String targetFileId = fileId;
        final String activeProfileId = getActiveProfileId();
        removeWatchStateFromLocalProfile(activeProfileId, targetFileId);

        // Compute potential alternate file ID (with or without /webdav/family_ott)
        List<String> fileIdsToDelete = new ArrayList<>();
        fileIdsToDelete.add(targetFileId);
        if (relativePath != null) {
            String altRel = relativePath.startsWith("/webdav/family_ott")
                    ? relativePath.substring("/webdav/family_ott".length())
                    : ("/webdav/family_ott" + relativePath);
            String altId = generateFileId(altRel);
            if (!fileIdsToDelete.contains(altId))
                fileIdsToDelete.add(altId);
        }

        // Clear from in-memory cache
        for (java.util.Iterator<Map.Entry<String, UserWatchState>> it = mMediaWatchCache.entrySet().iterator(); it
                .hasNext();) {
            Map.Entry<String, UserWatchState> e = it.next();
            UserWatchState s = e.getValue();
            if (s != null) {
                if (uriStr.equals(s.relativePath) || (s.relativePath != null && uriStr.endsWith(s.relativePath))) {
                    it.remove();
                } else if (fileIdsToDelete.contains(e.getKey())
                        || (s.filename != null && uriStr.endsWith(s.filename))) {
                    it.remove();
                }
            }
        }

        for (String idToDelete : fileIdsToDelete) {
            removeWatchStateFromLocalProfile(activeProfileId, idToDelete);
            mFirestore.collection("users")
                    .document(user.getUid())
                    .collection("profiles")
                    .document(activeProfileId)
                    .collection("watch_history")
                    .document(idToDelete)
                    .delete();
            // Also delete from legacy root watch_history
            mFirestore.collection("users")
                    .document(user.getUid())
                    .collection("watch_history")
                    .document(idToDelete)
                    .delete();
        }
        deleteFromCurrentlyWatching(videoUri);
        Log.i(TAG, "Deleted watch history for: " + fileIdsToDelete);
    }

    public String getActiveProfileId() {
        try {
            return com.archos.mediacenter.video.profile.LucentProfileManager.getInstance(mContext)
                    .getActiveProfile().id;
        } catch (Throwable t) {
            return "default";
        }
    }

    /**
     * Reconciles local SQLite watch states with cloud on startup/profile load.
     * If the app was previously killed or crashed, this flushes the last 30s local
     * checkpoint to Firestore.
     */
    public synchronized void reconcilePendingLocalWatchStateToCloud() {
        FirebaseUser user = getRealCurrentUser();
        if (user == null || mContext == null)
            return;
        mExecutor.execute(() -> {
            try {
                ContentResolver cr = mContext.getContentResolver();
                Uri queryUri = VideoStore.Video.Media.EXTERNAL_CONTENT_URI;
                String[] projection = new String[] {
                        VideoStore.MediaColumns.DATA,
                        VideoStore.Video.VideoColumns.BOOKMARK,
                        VideoStore.Video.VideoColumns.DURATION,
                        VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED,
                        VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN
                };
                String selection = VideoStore.Video.VideoColumns.BOOKMARK + " > 0 AND " +
                        VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED + " > 0";
                try (Cursor c = cr.query(queryUri, projection, selection, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        SharedPreferences prefs = mContext.getSharedPreferences(PREFS_WATCH_STORE,
                                Context.MODE_PRIVATE);
                        String activeProfile = getActiveProfileId();
                        String jsonStr = prefs.getString("watch_" + activeProfile, null);
                        JSONObject rootObj = (jsonStr != null && !jsonStr.trim().isEmpty()) ? new JSONObject(jsonStr)
                                : new JSONObject();

                        do {
                            String fullUri = c.getString(0);
                            int bookmark = c.getInt(1);
                            int duration = c.getInt(2);
                            long lastPlayed = c.getLong(3);
                            if (fullUri == null || fullUri.isEmpty() || lastPlayed <= 0)
                                continue;

                            String fileId = mUriToFileIdMap.get(fullUri);
                            if (fileId == null) {
                                String relPath = null;
                                for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
                                    if (fullUri.startsWith(entry.getValue())) {
                                        relPath = fullUri.substring(entry.getValue().length());
                                        break;
                                    }
                                }
                                fileId = generateFileId(relPath != null ? relPath : fullUri);
                            }

                            JSONObject cached = rootObj.optJSONObject(fileId);
                            long cachedLastPlayed = cached != null ? cached.optLong("lastTimePlayed", 0L) : 0L;

                            // If local SQLite is newer than what was recorded in profile/cloud, push it!
                            if (lastPlayed > cachedLastPlayed) {
                                Uri uri = Uri.parse(fullUri);
                                pushWatchProgress(uri, bookmark, duration, lastPlayed);
                                Log.i(TAG, "Reconciled newer local bookmark to cloud for " + fileId + " (lastPlayed="
                                        + lastPlayed + " > " + cachedLastPlayed + ")");
                            }
                        } while (c.moveToNext());
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error reconciling local watch state with cloud: " + t.getMessage());
            }
        });
    }

    /**
     * Starts listening to Tier 3 user watch history changes from Firestore scoped
     * to the active profile.
     */
    public synchronized void startWatchHistorySync() {
        if (mWatchHistoryListener != null) {
            try {
                mWatchHistoryListener.remove();
            } catch (Throwable ignored) {
            }
            mWatchHistoryListener = null;
        }
        FirebaseUser user = getRealCurrentUser();
        if (user == null)
            return;

        final String activeProfileId = getActiveProfileId();
        reconcilePendingLocalWatchStateToCloud();
        startCustomPostersSync();
        mWatchHistoryListener = mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("watch_history")
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Log.w(TAG, "Error in watch_history snapshot listener: " + error.getMessage());
                        return;
                    }
                    if (snapshots == null)
                        return;

                    mExecutor.execute(() -> {
                        boolean anyUpdated = false;
                        final String profileId = getActiveProfileId();
                        for (DocumentChange dc : snapshots.getDocumentChanges()) {
                            if (dc.getType() == DocumentChange.Type.ADDED
                                    || dc.getType() == DocumentChange.Type.MODIFIED) {
                                UserWatchState state = UserWatchState.fromMap(dc.getDocument().getData());
                                if (applyWatchStateToLocalDb(dc.getDocument().getId(), state)) {
                                    anyUpdated = true;
                                }
                            } else if (dc.getType() == DocumentChange.Type.REMOVED) {
                                UserWatchState removedState = UserWatchState.fromMap(dc.getDocument().getData());
                                if (removeWatchStateFromLocalDb(profileId, dc.getDocument().getId(), removedState)) {
                                    anyUpdated = true;
                                }
                            }
                        }
                        if (anyUpdated) {
                            scheduleContentResolverNotify();
                        }
                    });
                });

        // Automatically clean up legacy root watch_history and duplicate
        // /webdav/family_ott paths
        try {
            mFirestore.collection("users")
                    .document(user.getUid())
                    .collection("watch_history")
                    .get()
                    .addOnSuccessListener(snaps -> {
                        if (snaps != null && !snaps.isEmpty()) {
                            for (DocumentSnapshot doc : snaps.getDocuments()) {
                                doc.getReference().delete();
                            }
                            Log.i(TAG, "Cleaned up " + snaps.size() + " legacy root watch_history docs");
                        }
                    });

            mFirestore.collection("users")
                    .document(user.getUid())
                    .collection("profiles")
                    .document(activeProfileId)
                    .collection("watch_history")
                    .get()
                    .addOnSuccessListener(snaps -> {
                        if (snaps != null && !snaps.isEmpty()) {
                            for (DocumentSnapshot doc : snaps.getDocuments()) {
                                String rel = doc.getString("relativePath");
                                if (rel != null && (rel.startsWith("/webdav/family_ott")
                                        || rel.contains("/external/video/media/"))) {
                                    doc.getReference().delete();
                                    Log.i(TAG, "Deleted invalid/legacy watch history doc: "
                                            + doc.getId());
                                }
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }

        startCurrentlyWatchingListener();

        Log.i(TAG, "Started real-time watch history sync for user: " + user.getUid() + " [profile: " + activeProfileId
                + "]");
    }

    public interface CurrentlyWatchingListener {
        void onCurrentlyWatchingChanged(List<CurrentlyWatchingItem> items);
    }

    private final List<CurrentlyWatchingListener> mCurrentlyWatchingListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<CurrentlyWatchingItem> mCurrentlyWatchingCache = new ArrayList<>();
    private ListenerRegistration mCurrentlyWatchingRegistration;

    public void registerCurrentlyWatchingListener(@NonNull CurrentlyWatchingListener listener) {
        if (!mCurrentlyWatchingListeners.contains(listener)) {
            mCurrentlyWatchingListeners.add(listener);
        }
        synchronized (mCurrentlyWatchingCache) {
            if (!mCurrentlyWatchingCache.isEmpty()) {
                listener.onCurrentlyWatchingChanged(new ArrayList<>(mCurrentlyWatchingCache));
            }
        }
        startCurrentlyWatchingListener();
    }

    public void unregisterCurrentlyWatchingListener(@NonNull CurrentlyWatchingListener listener) {
        mCurrentlyWatchingListeners.remove(listener);
    }

    public synchronized void startCurrentlyWatchingListener() {
        FirebaseUser user = getRealCurrentUser();
        if (user == null || mFirestore == null)
            return;
        final String activeProfileId = getActiveProfileId();

        if (mCurrentlyWatchingRegistration != null) {
            try {
                mCurrentlyWatchingRegistration.remove();
            } catch (Throwable ignored) {
            }
            mCurrentlyWatchingRegistration = null;
        }

        mCurrentlyWatchingRegistration = mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("currently_watching")
                .orderBy("lastTimePlayed", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(10)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Log.w(TAG, "Error in currently_watching snapshot listener: " + error.getMessage());
                        return;
                    }
                    if (snapshots == null)
                        return;

                    List<CurrentlyWatchingItem> items = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshots.getDocuments()) {
                        Map<String, Object> data = doc.getData();
                        if (data != null) {
                            CurrentlyWatchingItem item = CurrentlyWatchingItem.fromMap(data);
                            item.docId = doc.getId();
                            boolean isBogusContentEntry = (item.docId != null && item.docId.startsWith("file_file_"))
                                    || (item.videoUri != null && item.videoUri.contains("/external/video/media/"));
                            if (isBogusContentEntry) {
                                doc.getReference().delete();
                                Log.i(TAG, "Deleted bogus currently_watching doc: " + item.docId);
                                continue;
                            }
                            boolean needsPathNorm = (item.posterUrl != null
                                    && item.posterUrl.startsWith(LucentArtworkCache.TMDB_BASE_URL))
                                    || (item.backdropUrl != null
                                            && item.backdropUrl.startsWith(LucentArtworkCache.TMDB_BASE_URL));
                            if (needsPathNorm) {
                                Map<String, Object> normPatch = new HashMap<>();
                                if (item.posterUrl != null) {
                                    item.posterUrl = LucentArtworkCache.normalizeArtworkPath(item.posterUrl);
                                    normPatch.put("posterUrl", item.posterUrl);
                                }
                                if (item.backdropUrl != null) {
                                    item.backdropUrl = LucentArtworkCache.normalizeArtworkPath(item.backdropUrl);
                                    normPatch.put("backdropUrl", item.backdropUrl);
                                }
                                doc.getReference().update(normPatch);
                            }
                            items.add(item);
                        }
                    }

                    synchronized (mCurrentlyWatchingCache) {
                        mCurrentlyWatchingCache.clear();
                        mCurrentlyWatchingCache.addAll(items);
                    }

                    for (CurrentlyWatchingListener l : mCurrentlyWatchingListeners) {
                        try {
                            l.onCurrentlyWatchingChanged(new ArrayList<>(items));
                        } catch (Throwable t) {
                            Log.e(TAG, "Error dispatching currently watching update", t);
                        }
                    }

                    if (items.isEmpty()) {
                        android.content.SharedPreferences prefs = mContext.getSharedPreferences("lucent_cw_seed",
                                Context.MODE_PRIVATE);
                        if (!prefs.getBoolean("seeded_" + user.getUid() + "_" + activeProfileId, false)) {
                            prefs.edit().putBoolean("seeded_" + user.getUid() + "_" + activeProfileId, true).apply();
                            seedCurrentlyWatchingFromWatchHistoryIfNeeded(user.getUid(), activeProfileId);
                        }
                    }
                });
    }

    private void seedCurrentlyWatchingFromWatchHistoryIfNeeded(String uid, String profileId) {
        if (mFirestore == null)
            return;
        mFirestore.collection("users")
                .document(uid)
                .collection("profiles")
                .document(profileId)
                .collection("watch_history")
                .limit(30)
                .get()
                .addOnSuccessListener(fallbackSnaps -> {
                    if (fallbackSnaps != null && !fallbackSnaps.isEmpty()) {
                        int count = 0;
                        for (DocumentSnapshot doc : fallbackSnaps.getDocuments()) {
                            UserWatchState state = UserWatchState.fromMap(doc.getData());
                            if (state.bookmark > 0 && !state.isFullyWatched() && state.hiddenByUser == 0) {
                                saveWatchStateToCurrentlyWatching(doc.getId(), state, null);
                                count++;
                                if (count >= 10)
                                    break;
                            }
                        }
                    }
                });
    }

    public void saveWatchStateToCurrentlyWatching(String fileId, UserWatchState state,
            @Nullable String optionalFullUri) {
        if (state == null || state.bookmark <= 0 || state.isFullyWatched() || state.hiddenByUser == 1)
            return;
        FirebaseUser user = getRealCurrentUser();
        if (user == null || mFirestore == null)
            return;
        final String activeProfileId = getActiveProfileId();

        String docId;
        if (state.movieOnlineId > 0) {
            docId = "movie_" + state.movieOnlineId;
        } else if (state.showOnlineId > 0) {
            docId = "show_" + state.showOnlineId;
        } else {
            String fid = fileId != null ? fileId
                    : generateFileId(state.relativePath != null ? state.relativePath : "unknown");
            docId = fid.startsWith("file_") ? fid : ("file_" + fid);
        }

        CurrentlyWatchingItem cw = new CurrentlyWatchingItem();
        cw.docId = docId;
        cw.fileId = fileId;
        cw.bookmark = state.bookmark;
        cw.duration = state.duration;
        cw.lastTimePlayed = state.lastTimePlayed > 0 ? state.lastTimePlayed : (System.currentTimeMillis() / 1000L);
        cw.movieOnlineId = state.movieOnlineId;
        cw.showOnlineId = state.showOnlineId;
        cw.season = state.season;
        cw.episode = state.episode;
        cw.videoUri = optionalFullUri;

        populateCwMetadata(cw, state.relativePath, state.movieOnlineId, state.showOnlineId, state.season, state.episode,
                optionalFullUri);

        saveCurrentlyWatchingItem(cw);
    }

    public void saveCurrentlyWatchingItem(CurrentlyWatchingItem cw) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null || mFirestore == null || cw == null || cw.docId == null)
            return;
        final String activeProfileId = getActiveProfileId();

        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("currently_watching")
                .document(cw.docId)
                .set(cw)
                .addOnSuccessListener(aVoid -> {
                    Log.d(TAG, "Saved currently watching item: " + cw.docId + " (" + cw.title + ")");
                    enforceCurrentlyWatchingLimit(user.getUid(), activeProfileId);
                })
                .addOnFailureListener(e -> Log.w(TAG, "Failed to save currently watching item: " + cw.docId, e));
    }

    private void enforceCurrentlyWatchingLimit(String uid, String profileId) {
        if (mFirestore == null)
            return;
        mFirestore.collection("users")
                .document(uid)
                .collection("profiles")
                .document(profileId)
                .collection("currently_watching")
                .orderBy("lastTimePlayed", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(snapshots -> {
                    if (snapshots != null && snapshots.size() > 10) {
                        List<DocumentSnapshot> docs = snapshots.getDocuments();
                        for (int i = 10; i < docs.size(); i++) {
                            docs.get(i).getReference().delete();
                        }
                    }
                });
    }

    public void deleteFromCurrentlyWatching(String docId) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null || mFirestore == null || docId == null)
            return;
        final String activeProfileId = getActiveProfileId();

        synchronized (mCurrentlyWatchingCache) {
            for (java.util.Iterator<CurrentlyWatchingItem> it = mCurrentlyWatchingCache.iterator(); it.hasNext();) {
                CurrentlyWatchingItem item = it.next();
                if (docId.equals(item.docId)) {
                    it.remove();
                }
            }
        }
        for (CurrentlyWatchingListener l : mCurrentlyWatchingListeners) {
            try {
                l.onCurrentlyWatchingChanged(new ArrayList<>(mCurrentlyWatchingCache));
            } catch (Throwable t) {
                Log.e(TAG, "Error dispatching currently watching update", t);
            }
        }

        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("currently_watching")
                .document(docId)
                .delete()
                .addOnSuccessListener(aVoid -> Log.d(TAG, "Deleted from currently watching: " + docId));
    }

    public void deleteFromCurrentlyWatching(@Nullable Video video) {
        if (video == null)
            return;
        if (video instanceof Episode ep) {
            if (ep.getOnlineId() > 0) {
                deleteFromCurrentlyWatching("show_" + ep.getOnlineId());
            }
        } else if (video instanceof Movie m) {
            long movieOnlineId = m.getOnlineId() > 0 ? m.getOnlineId() : m.getMovieId();
            if (movieOnlineId > 0) {
                deleteFromCurrentlyWatching("movie_" + movieOnlineId);
            }
        }
        if (video.getFileUri() != null) {
            deleteFromCurrentlyWatching(video.getFileUri());
            String fileId = mUriToFileIdMap.get(video.getFileUri().toString());
            if (fileId != null) {
                deleteFromCurrentlyWatching("file_" + fileId);
            }
        }
    }

    public void deleteFromCurrentlyWatching(@NonNull Uri videoUri) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null || mFirestore == null)
            return;
        final String activeProfileId = getActiveProfileId();
        String uriStr = videoUri.toString();

        synchronized (mCurrentlyWatchingCache) {
            for (java.util.Iterator<CurrentlyWatchingItem> it = mCurrentlyWatchingCache.iterator(); it.hasNext();) {
                CurrentlyWatchingItem item = it.next();
                if (uriStr.equals(item.videoUri)) {
                    it.remove();
                }
            }
        }
        for (CurrentlyWatchingListener l : mCurrentlyWatchingListeners) {
            try {
                l.onCurrentlyWatchingChanged(new ArrayList<>(mCurrentlyWatchingCache));
            } catch (Throwable t) {
                Log.e(TAG, "Error dispatching currently watching update", t);
            }
        }

        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("currently_watching")
                .whereEqualTo("videoUri", uriStr)
                .get()
                .addOnSuccessListener(snaps -> {
                    if (snaps != null) {
                        for (DocumentSnapshot doc : snaps.getDocuments()) {
                            doc.getReference().delete();
                        }
                    }
                });
    }

    public void addToCurrentlyWatching(@NonNull Video video) {
        if (video.getFileUri() != null) {
            pushWatchProgress(video.getFileUri(), 1000, video.getDurationMs(), System.currentTimeMillis() / 1000L, 0);
        }
    }

    public void addToCurrentlyWatching(@NonNull com.archos.mediacenter.video.browser.adapters.object.Tvshow tvshow) {
        if (tvshow.getTvshowId() >= 0 && mContext != null) {
            ContentResolver cr = mContext.getContentResolver();
            try (Cursor c = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.MediaColumns.DATA, VideoStore.Video.VideoColumns.DURATION,
                            VideoStore.Video.VideoColumns._ID },
                    "_id IN (SELECT video_id FROM episode e JOIN show s ON e.show_episode=s._id WHERE s._id=?)",
                    new String[] { String.valueOf(tvshow.getTvshowId()) },
                    "Archos_traktSeen ASC, e_season ASC, e_episode ASC LIMIT 1")) {
                if (c != null && c.moveToFirst()) {
                    String data = c.getString(0);
                    int dur = c.getInt(1);
                    if (data != null) {
                        pushWatchProgress(Uri.parse(data), 1000, dur, System.currentTimeMillis() / 1000L, 0);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public boolean isCurrentlyWatching(@Nullable Video video) {
        if (video == null)
            return false;
        if (video.isUserHidden())
            return false;
        synchronized (mCurrentlyWatchingCache) {
            for (CurrentlyWatchingItem item : mCurrentlyWatchingCache) {
                if (video instanceof com.archos.mediacenter.video.browser.adapters.object.Episode ep) {
                    if (item.showOnlineId > 0 && item.showOnlineId == ep.getOnlineId()) {
                        return true;
                    }
                } else if (video instanceof com.archos.mediacenter.video.browser.adapters.object.Movie m) {
                    if (item.movieOnlineId > 0 && item.movieOnlineId == m.getMovieId()) {
                        return true;
                    }
                }
                if (item.videoId > 0 && item.videoId == video.getId()) {
                    return true;
                }
                if (video.getFileUri() != null && item.videoUri != null
                        && video.getFileUri().toString().equals(item.videoUri)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isCurrentlyWatching(@Nullable com.archos.mediacenter.video.browser.adapters.object.Tvshow tvshow) {
        if (tvshow == null)
            return false;
        synchronized (mCurrentlyWatchingCache) {
            for (CurrentlyWatchingItem item : mCurrentlyWatchingCache) {
                if (item.showOnlineId > 0 && item.showOnlineId == tvshow.getOnlineId()) {
                    return true;
                }
            }
        }
        return false;
    }

    private void populateCwMetadata(CurrentlyWatchingItem cw, String relativePath, long movieOnlineId,
            long showOnlineId, int season, int episode, @Nullable String fallbackUri) {
        if (mContext == null)
            return;
        ContentResolver cr = mContext.getContentResolver();
        try {
            Uri queryUri = VideoStore.Video.Media.EXTERNAL_CONTENT_URI;
            String selection = null;
            String[] selectionArgs = null;

            if (movieOnlineId > 0) {
                selection = VideoStore.Video.VideoColumns.SCRAPER_M_ONLINE_ID + " = ?";
                selectionArgs = new String[] { String.valueOf(movieOnlineId) };
            } else if (showOnlineId > 0 && season > 0 && episode > 0) {
                selection = VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ? AND "
                        + VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " = ? AND "
                        + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " = ?";
                selectionArgs = new String[] { String.valueOf(showOnlineId), String.valueOf(season),
                        String.valueOf(episode) };
            } else if (fallbackUri != null) {
                selection = VideoStore.MediaColumns.DATA + " = ?";
                selectionArgs = new String[] { fallbackUri };
            } else if (relativePath != null) {
                selection = VideoStore.MediaColumns.DATA + " LIKE ?";
                selectionArgs = new String[] { "%" + relativePath };
            }

            if (selection != null) {
                String[] projection = new String[] {
                        VideoStore.Video.VideoColumns._ID,
                        VideoStore.MediaColumns.DATA,
                        VideoStore.Video.VideoColumns.SCRAPER_TITLE,
                        VideoStore.Video.VideoColumns.SCRAPER_S_NAME,
                        VideoStore.Video.VideoColumns.SCRAPER_E_NAME,
                        VideoStore.Video.VideoColumns.SCRAPER_E_SEASON,
                        VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE,
                        VideoStore.Video.VideoColumns.SCRAPER_M_YEAR,
                        VideoStore.Video.VideoColumns.SCRAPER_POSTER_LARGE_URL,
                        VideoStore.Video.VideoColumns.SCRAPER_BACKDROP_LARGE_URL,
                        VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE
                };
                try (Cursor c = cr.query(queryUri, projection, selection, selectionArgs, null)) {
                    if (c != null && c.moveToFirst()) {
                        cw.videoId = c.getLong(0);
                        if (cw.videoUri == null || cw.videoUri.isEmpty())
                            cw.videoUri = c.getString(1);
                        String title = c.getString(2);
                        String sName = c.getString(3);
                        String eName = c.getString(4);
                        int sNum = c.getInt(5);
                        int eNum = c.getInt(6);
                        int year = c.getInt(7);
                        String poster = c.getString(8);
                        String backdrop = c.getString(9);

                        if (sName != null && !sName.isEmpty()) {
                            cw.title = sName;
                            cw.mediaType = "episode";
                            cw.season = sNum;
                            cw.episode = eNum;
                            cw.episodeName = eName;
                            cw.subtitle = "S" + sNum + ":E" + eNum
                                    + (eName != null && !eName.isEmpty() ? " • " + eName : "");
                        } else if (title != null && !title.isEmpty()) {
                            cw.title = title;
                            cw.mediaType = "movie";
                            cw.subtitle = year > 0 ? String.valueOf(year) : "Movie";
                        }
                        if (poster != null)
                            cw.posterUrl = LucentArtworkCache.normalizeArtworkPath(poster);
                        if (backdrop != null)
                            cw.backdropUrl = LucentArtworkCache.normalizeArtworkPath(backdrop);
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error populating CW metadata: " + t.getMessage());
        }

        if (cw.videoUri == null && fallbackUri != null) {
            cw.videoUri = fallbackUri;
        }

        // Fallback to filename if title is still missing
        if (cw.title == null) {
            if (relativePath != null) {
                cw.title = relativePath.contains("/") ? relativePath.substring(relativePath.lastIndexOf("/") + 1)
                        : relativePath;
            } else if (fallbackUri != null) {
                cw.title = Uri.parse(fallbackUri).getLastPathSegment();
            }
            if (cw.title == null)
                cw.title = "Video";
            cw.subtitle = "Video";
            cw.mediaType = "video";
        }
    }

    private static final String PREFS_WATCH_STORE = "lucent_profile_watch_store";

    /**
     * Snapshots the current SQLite watch state (all videos with bookmark > 0 or
     * traktSeen = 1)
     * to persistent local SharedPreferences for the specified profile.
     */
    private synchronized void snapshotCurrentSqliteWatchStateToProfile(@NonNull String profileId) {
        if (mContext == null)
            return;
        try {
            ContentResolver cr = mContext.getContentResolver();
            Uri queryUri = VideoStore.Video.Media.EXTERNAL_CONTENT_URI;
            String[] projection = new String[] {
                    VideoStore.Video.VideoColumns._ID,
                    VideoStore.MediaColumns.DATA,
                    VideoStore.Video.VideoColumns.BOOKMARK,
                    VideoStore.Video.VideoColumns.DURATION,
                    VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED,
                    VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN,
                    VideoStore.Video.VideoColumns.ARCHOS_TRAKT_LIBRARY,
                    VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER,
                    "m_online_id",
                    "s_online_id",
                    "e_season",
                    "e_episode",
                    VideoStore.MediaColumns.DISPLAY_NAME
            };
            String selection = VideoStore.Video.VideoColumns.BOOKMARK + " > 0 OR "
                    + VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN + " = 1 OR "
                    + VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED + " > 0";

            SharedPreferences prefs = mContext.getSharedPreferences(PREFS_WATCH_STORE, Context.MODE_PRIVATE);
            String existingStr = prefs.getString("watch_" + profileId, null);
            JSONObject rootObj = (existingStr != null && !existingStr.trim().isEmpty()) ? new JSONObject(existingStr)
                    : new JSONObject();

            try (Cursor c = cr.query(queryUri, projection, selection, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int dataCol = c.getColumnIndex(VideoStore.MediaColumns.DATA);
                    int bCol = c.getColumnIndex(VideoStore.Video.VideoColumns.BOOKMARK);
                    int durCol = c.getColumnIndex(VideoStore.Video.VideoColumns.DURATION);
                    int lastCol = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED);
                    int seenCol = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN);
                    int libCol = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_LIBRARY);
                    int hiddenCol = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER);
                    int mOnlineCol = c.getColumnIndex("m_online_id");
                    int sOnlineCol = c.getColumnIndex("s_online_id");
                    int seaCol = c.getColumnIndex("e_season");
                    int epCol = c.getColumnIndex("e_episode");
                    int nameCol = c.getColumnIndex(VideoStore.MediaColumns.DISPLAY_NAME);

                    do {
                        String fullUri = dataCol >= 0 ? c.getString(dataCol) : null;
                        if (fullUri == null || fullUri.isEmpty())
                            continue;

                        String fileId = mUriToFileIdMap.get(fullUri);
                        if (fileId == null) {
                            fileId = generateFileId(fullUri);
                        }

                        UserWatchState state = new UserWatchState();
                        state.bookmark = bCol >= 0 ? c.getInt(bCol) : 0;
                        state.duration = durCol >= 0 ? c.getInt(durCol) : 0;
                        state.lastTimePlayed = lastCol >= 0 ? c.getLong(lastCol) : 0L;
                        int rawSeen = seenCol >= 0 ? c.getInt(seenCol) : 0;
                        if (state.isFullyWatched()) {
                            state.traktSeen = rawSeen > 0 ? rawSeen : 1;
                        } else if (state.bookmark > 0) {
                            state.traktSeen = 0;
                        } else {
                            state.traktSeen = rawSeen;
                        }
                        state.traktLibrary = libCol >= 0 ? c.getInt(libCol) : 1;
                        state.hiddenByUser = hiddenCol >= 0 ? c.getInt(hiddenCol) : 0;
                        state.movieOnlineId = mOnlineCol >= 0 ? c.getLong(mOnlineCol) : 0L;
                        state.showOnlineId = sOnlineCol >= 0 ? c.getLong(sOnlineCol) : 0L;
                        state.season = seaCol >= 0 ? c.getInt(seaCol) : 0;
                        state.episode = epCol >= 0 ? c.getInt(epCol) : 0;
                        state.filename = nameCol >= 0 ? c.getString(nameCol) : null;
                        state.relativePath = fullUri;

                        JSONObject stateJson = state.toJson();
                        if (stateJson != null) {
                            rootObj.put(fileId, stateJson);
                        }
                    } while (c.moveToNext());
                }
            }

            prefs.edit().putString("watch_" + profileId, rootObj.toString()).apply();
            Log.i(TAG, "Saved " + rootObj.length() + " watch history items to local profile store for: " + profileId);
        } catch (Throwable t) {
            Log.w(TAG, "Error snapshotting SQLite watch state for profile " + profileId, t);
        }
    }

    /**
     * Resets watch state fields in local SQLite database to 0 / unwatched.
     */
    private synchronized void clearLocalSqliteWatchState() {
        if (mContext == null)
            return;
        try {
            ContentResolver cr = mContext.getContentResolver();
            ContentValues resetCv = new ContentValues();
            resetCv.put("bookmark", 0);
            resetCv.put("Archos_bookmark", -1);
            resetCv.put("Archos_lastTimePlayed", 0);
            resetCv.put("Archos_traktSeen", 0);
            resetCv.put("Archos_traktResume", -1);

            Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
            int updated = cr.update(rawFilesUri, resetCv,
                    "bookmark > 0 OR Archos_traktSeen = 1 OR Archos_lastTimePlayed > 0", null);
            Log.i(TAG, "Cleared local SQLite watch state (" + updated + " rows reset)");
        } catch (Throwable t) {
            Log.w(TAG, "Error clearing local SQLite watch state", t);
        }
    }

    /**
     * Restores watch history from local profile store into SQLite.
     */
    private synchronized void restoreProfileWatchStateToSqlite(@NonNull String profileId) {
        if (mContext == null)
            return;
        try {
            SharedPreferences prefs = mContext.getSharedPreferences(PREFS_WATCH_STORE, Context.MODE_PRIVATE);
            String jsonStr = prefs.getString("watch_" + profileId, null);
            if (jsonStr == null || jsonStr.trim().isEmpty()) {
                Log.i(TAG, "No local cached watch state found for profile: " + profileId);
                return;
            }
            JSONObject rootObj = new JSONObject(jsonStr);
            java.util.Iterator<String> keys = rootObj.keys();
            int appliedCount = 0;
            while (keys.hasNext()) {
                String docId = keys.next();
                JSONObject itemJson = rootObj.optJSONObject(docId);
                if (itemJson != null) {
                    UserWatchState state = UserWatchState.fromJson(itemJson);
                    if (state != null) {
                        applyWatchStateToLocalDb(docId, state);
                        appliedCount++;
                    }
                }
            }
            Log.i(TAG, "Restored " + appliedCount + " watch history items from local store for profile: " + profileId);
        } catch (Throwable t) {
            Log.w(TAG, "Error restoring watch state from local profile store for " + profileId, t);
        }
    }

    /**
     * Persists an individual watch state to the profile's local store.
     */
    private synchronized void saveWatchStateToLocalProfile(@NonNull String profileId, @NonNull String docId,
            @NonNull UserWatchState state) {
        if (mContext == null)
            return;
        try {
            SharedPreferences prefs = mContext.getSharedPreferences(PREFS_WATCH_STORE, Context.MODE_PRIVATE);
            String jsonStr = prefs.getString("watch_" + profileId, null);
            JSONObject rootObj = (jsonStr != null && !jsonStr.trim().isEmpty()) ? new JSONObject(jsonStr)
                    : new JSONObject();
            JSONObject stateJson = state.toJson();
            if (stateJson != null) {
                rootObj.put(docId, stateJson);
                prefs.edit().putString("watch_" + profileId, rootObj.toString()).apply();
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error saving watch state to local profile store: " + t.getMessage());
        }
    }

    /**
     * Removes an individual watch state from the profile's local store.
     */
    private synchronized void removeWatchStateFromLocalProfile(@NonNull String profileId, @NonNull String docId) {
        if (mContext == null)
            return;
        try {
            SharedPreferences prefs = mContext.getSharedPreferences(PREFS_WATCH_STORE, Context.MODE_PRIVATE);
            String jsonStr = prefs.getString("watch_" + profileId, null);
            if (jsonStr != null && !jsonStr.trim().isEmpty()) {
                JSONObject rootObj = new JSONObject(jsonStr);
                if (rootObj.has(docId)) {
                    rootObj.remove(docId);
                    prefs.edit().putString("watch_" + profileId, rootObj.toString()).apply();
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error removing watch state from local profile store: " + t.getMessage());
        }
    }

    /**
     * Called when active profile switches. Refreshes in-memory watch state,
     * re-attaches Firestore watch history listener, and syncs custom posters.
     */
    public synchronized void onProfileChanged(String oldProfileId, String newProfileId) {
        Log.i(TAG, "Profile changed: " + oldProfileId + " -> " + newProfileId);
        if (oldProfileId != null && !oldProfileId.isEmpty() && !oldProfileId.equals(newProfileId)) {
            snapshotCurrentSqliteWatchStateToProfile(oldProfileId);
        }
        mMediaWatchCache.clear();
        clearLocalSqliteWatchState();
        if (newProfileId != null && !newProfileId.isEmpty()) {
            restoreProfileWatchStateToSqlite(newProfileId);
        }
        startWatchHistorySync();
        syncUserCustomPostersFromCloud();
        scheduleContentResolverNotify();
    }

    public synchronized void onProfileChanged(String profileId) {
        onProfileChanged(null, profileId);
    }

    /**
     * Pushes user's custom poster preference to
     * /users/{uid}/profiles/{activeProfileId}/custom_posters.
     * Persists across all user devices (Mobile, TV, Tablet).
     */
    public void pushUserCustomPoster(String type, long onlineId, boolean isMobilePortrait, String posterUrl) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null || posterUrl == null || posterUrl.trim().isEmpty())
            return;

        final String activeProfileId = getActiveProfileId();
        String docKey = type + "_" + onlineId + (isMobilePortrait ? "_portrait" : "");
        String normalizedPath = LucentArtworkCache.normalizeArtworkPath(posterUrl);

        Map<String, Object> data = new HashMap<>();
        data.put("type", type);
        data.put("onlineId", onlineId);
        data.put("isMobilePortrait", isMobilePortrait);
        data.put("posterUrl", normalizedPath);
        data.put("updatedAt", System.currentTimeMillis());

        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("custom_posters")
                .document(docKey)
                .set(data, SetOptions.merge())
                .addOnSuccessListener(v -> Log.i(TAG, "Custom poster synced to cloud for " + docKey))
                .addOnFailureListener(e -> Log.w(TAG, "Failed syncing custom poster: " + e.getMessage()));
    }

    public void pushUserCustomLogo(String type, long onlineId, String logoUrl) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null || logoUrl == null || logoUrl.trim().isEmpty())
            return;

        final String activeProfileId = getActiveProfileId();
        String docKey = type + "_" + onlineId + "_logo";
        String normalizedPath = LucentArtworkCache.normalizeArtworkPath(logoUrl);

        Map<String, Object> data = new HashMap<>();
        data.put("kind", "logo");
        data.put("type", type);
        data.put("onlineId", onlineId);
        data.put("logoPath", normalizedPath);
        data.put("updatedAt", System.currentTimeMillis());

        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("custom_posters")
                .document(docKey)
                .set(data, SetOptions.merge())
                .addOnSuccessListener(v -> Log.i(TAG, "Custom logo synced to cloud for " + docKey))
                .addOnFailureListener(e -> Log.w(TAG, "Failed syncing custom logo: " + e.getMessage()));
    }

    public void deleteUserCustomPoster(String type, long onlineId, boolean isMobilePortrait) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null)
            return;
        final String activeProfileId = getActiveProfileId();
        String docKey = type + "_" + onlineId + (isMobilePortrait ? "_portrait" : "");
        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("custom_posters")
                .document(docKey)
                .delete()
                .addOnSuccessListener(v -> Log.i(TAG, "Deleted custom poster from cloud: " + docKey))
                .addOnFailureListener(e -> Log.w(TAG, "Failed deleting custom poster: " + e.getMessage()));
    }

    public void deleteUserCustomLogo(String type, long onlineId) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null)
            return;
        final String activeProfileId = getActiveProfileId();
        String docKey = type + "_" + onlineId + "_logo";
        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("custom_posters")
                .document(docKey)
                .delete()
                .addOnSuccessListener(v -> Log.i(TAG, "Deleted custom logo from cloud: " + docKey))
                .addOnFailureListener(e -> Log.w(TAG, "Failed deleting custom logo: " + e.getMessage()));
    }

    public void pushUserCustomThumbnail(String type, long onlineId, String thumbUrl) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null || thumbUrl == null || thumbUrl.trim().isEmpty())
            return;

        final String activeProfileId = getActiveProfileId();
        String docKey = type + "_" + onlineId + "_thumb";
        String normalizedPath = LucentArtworkCache.normalizeArtworkPath(thumbUrl);

        Map<String, Object> data = new HashMap<>();
        data.put("kind", "thumbnail");
        data.put("type", type);
        data.put("onlineId", onlineId);
        data.put("posterUrl", normalizedPath);
        data.put("updatedAt", System.currentTimeMillis());

        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("custom_posters")
                .document(docKey)
                .set(data, SetOptions.merge())
                .addOnSuccessListener(v -> Log.i(TAG, "Custom thumbnail synced to cloud for " + docKey))
                .addOnFailureListener(e -> Log.w(TAG, "Failed syncing custom thumbnail: " + e.getMessage()));
    }

    public void deleteUserCustomThumbnail(String type, long onlineId) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null)
            return;
        final String activeProfileId = getActiveProfileId();
        String docKey = type + "_" + onlineId + "_thumb";
        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("custom_posters")
                .document(docKey)
                .delete()
                .addOnSuccessListener(v -> Log.i(TAG, "Deleted custom thumbnail from cloud: " + docKey))
                .addOnFailureListener(e -> Log.w(TAG, "Failed deleting custom thumbnail: " + e.getMessage()));
    }

    /**
     * Listens in real time to user's custom_posters (thumbnail, portrait poster,
     * backdrop, and logo) for the active profile so changes from other devices
     * (e.g. Lucent-Window) reflect immediately.
     */
    public synchronized void startCustomPostersSync() {
        if (mCustomPostersListener != null) {
            try {
                mCustomPostersListener.remove();
            } catch (Throwable ignored) {
            }
            mCustomPostersListener = null;
        }
        FirebaseUser user = getRealCurrentUser();
        if (user == null)
            return;

        final String activeProfileId = getActiveProfileId();
        mCustomPostersListener = mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("custom_posters")
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Log.w(TAG, "Error in custom_posters snapshot listener: " + error.getMessage());
                        return;
                    }
                    if (snapshots == null)
                        return;
                    boolean changed = false;
                    for (DocumentChange dc : snapshots.getDocumentChanges()) {
                        boolean isRemoved = dc.getType() == DocumentChange.Type.REMOVED;
                        DocumentSnapshot doc = dc.getDocument();
                        if (applyCustomPosterDoc(doc, isRemoved)) {
                            changed = true;
                            String t = doc.getString("type");
                            Long oid = doc.getLong("onlineId");
                            if (t != null && oid != null && oid > 0) {
                                notifyCustomPosterListeners(t, oid);
                            }
                        }
                    }
                    if (changed) {
                        scheduleContentResolverNotify();
                    }
                });
    }

    private boolean applyCustomPosterDoc(DocumentSnapshot doc, boolean removed) {
        if (doc == null)
            return false;
        try {
            String type = doc.getString("type");
            Long onlineId = doc.getLong("onlineId");
            if (type == null || onlineId == null || onlineId <= 0)
                return false;
            String kind = doc.getString("kind");
            String logoPath = doc.getString("logoPath");
            if ("logo".equals(kind) || logoPath != null) {
                if (removed) {
                    LucentArtworkCache.clearUserCustomLogoLocally(mContext, type, onlineId);
                    return true;
                } else if (logoPath != null) {
                    LucentArtworkCache.setUserCustomLogoLocally(mContext, type, onlineId, logoPath);
                    return true;
                }
                return false;
            }
            String posterUrl = doc.getString("posterUrl");
            if ("thumbnail".equals(kind)) {
                if (removed) {
                    LucentArtworkCache.clearUserCustomThumbnailLocally(mContext, type, onlineId);
                    return true;
                } else if (posterUrl != null) {
                    LucentArtworkCache.setUserCustomThumbnailLocally(mContext, type, onlineId, posterUrl);
                    return true;
                }
                return false;
            }
            Boolean isMobilePortrait = doc.getBoolean("isMobilePortrait");
            boolean portrait = isMobilePortrait != null && isMobilePortrait;
            if (removed) {
                LucentArtworkCache.clearUserCustomPosterLocally(mContext, type, onlineId, portrait);
                return true;
            } else if (posterUrl != null) {
                LucentArtworkCache.setUserCustomPosterLocally(mContext, type, onlineId, portrait, posterUrl);
                return true;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error applying custom poster from cloud", t);
        }
        return false;
    }

    /**
     * Pulls user's custom posters from Firestore and populates local
     * LucentArtworkCache.
     */
    public void syncUserCustomPostersFromCloud() {
        FirebaseUser user = getRealCurrentUser();
        if (user == null)
            return;

        final String activeProfileId = getActiveProfileId();
        mFirestore.collection("users")
                .document(user.getUid())
                .collection("profiles")
                .document(activeProfileId)
                .collection("custom_posters")
                .get()
                .addOnSuccessListener(snapshots -> {
                    if (snapshots != null && !snapshots.isEmpty()) {
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            applyCustomPosterDoc(doc, false);
                        }
                        scheduleContentResolverNotify();
                    }
                })
                .addOnFailureListener(e -> Log.w(TAG, "Error fetching custom posters: " + e.getMessage()));
    }

    private boolean removeWatchStateFromLocalDb(@NonNull String profileId, @NonNull String docId,
            @Nullable UserWatchState state) {
        removeWatchStateFromLocalProfile(profileId, docId);
        if (state != null) {
            if (state.movieOnlineId > 0) {
                mMediaWatchCache.remove("movie_" + state.movieOnlineId);
            }
            if (state.showOnlineId > 0) {
                mMediaWatchCache.remove("show_" + state.showOnlineId + "_s" + state.season + "_e" + state.episode);
            }
            if (state.filename != null) {
                mMediaWatchCache.remove("file_" + state.filename.toLowerCase());
            }
        }

        ContentResolver cr = mContext.getContentResolver();
        ContentValues resetCv = new ContentValues();
        resetCv.put(VideoStore.Video.VideoColumns.BOOKMARK, PlayerActivity.LAST_POSITION_UNKNOWN);
        resetCv.put(VideoStore.Video.VideoColumns.ARCHOS_BOOKMARK, PlayerActivity.LAST_POSITION_UNKNOWN);
        resetCv.put(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN, 0);
        resetCv.put(VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED, 0);

        int updated = 0;
        String targetUri = mFileIdToUriMap.get(docId);
        if (targetUri != null) {
            try {
                updated = cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, resetCv,
                        VideoStore.MediaColumns.DATA + " = ?", new String[] { targetUri });
            } catch (Throwable ignored) {
            }
        }
        if (updated == 0 && state != null && state.relativePath != null && !state.relativePath.isEmpty()) {
            try {
                updated = cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, resetCv,
                        VideoStore.MediaColumns.DATA + " LIKE ?",
                        new String[] { "%" + state.relativePath });
            } catch (Throwable ignored) {
            }
        }
        if (updated == 0 && state != null && state.showOnlineId > 0 && state.episode > 0) {
            try {
                updated = cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, resetCv,
                        VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ? AND "
                                + VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " = ? AND "
                                + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " = ?",
                        new String[] { String.valueOf(state.showOnlineId), String.valueOf(state.season),
                                String.valueOf(state.episode) });
            } catch (Throwable ignored) {
            }
        }
        if (updated == 0 && state != null && state.movieOnlineId > 0) {
            try {
                updated = cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, resetCv,
                        VideoStore.Video.VideoColumns.SCRAPER_M_ONLINE_ID + " = ?",
                        new String[] { String.valueOf(state.movieOnlineId) });
            } catch (Throwable ignored) {
            }
        }
        return updated > 0;
    }

    private boolean applyWatchStateToLocalDb(@NonNull String docId, @NonNull UserWatchState state) {
        ContentResolver cr = mContext.getContentResolver();
        Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");

        // Cache in memory by media identity
        if (state.movieOnlineId > 0)
            mMediaWatchCache.put("movie_" + state.movieOnlineId, state);
        if (state.showOnlineId > 0)
            mMediaWatchCache.put("show_" + state.showOnlineId + "_s" + state.season + "_e" + state.episode, state);
        if (state.filename != null)
            mMediaWatchCache.put("file_" + state.filename.toLowerCase(), state);

        long fileId = -1;
        long currentBookmark = -1;
        int currentSeen = -1;
        long currentLastPlayed = -1;
        int currentHidden = -1;

        // 1. Match by relativePath
        if (state.relativePath != null && !state.relativePath.isEmpty()) {
            try (Cursor cursor = cr.query(rawFilesUri,
                    new String[] { VideoStore.Files.FileColumns._ID, VideoStore.Video.VideoColumns.BOOKMARK,
                            VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN,
                            VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED,
                            VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER },
                    VideoStore.MediaColumns.DATA + " LIKE ?",
                    new String[] { "%" + state.relativePath }, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    fileId = cursor.getLong(0);
                    currentBookmark = cursor.getLong(1);
                    currentSeen = cursor.getInt(2);
                    currentLastPlayed = cursor.getLong(3);
                    currentHidden = cursor.getInt(4);
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error finding file for watch state relativePath: " + state.relativePath, t);
            }
        }

        // 2. Match by in-memory URI map
        if (fileId < 0) {
            for (Map.Entry<String, String> entry : mUriToFileIdMap.entrySet()) {
                if (docId.equals(entry.getValue())) {
                    String fullUri = entry.getKey();
                    try (Cursor cursor = cr.query(rawFilesUri,
                            new String[] { VideoStore.Files.FileColumns._ID, VideoStore.Video.VideoColumns.BOOKMARK,
                                    VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN,
                                    VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED,
                                    VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER },
                            VideoStore.MediaColumns.DATA + " = ?",
                            new String[] { fullUri }, null)) {
                        if (cursor != null && cursor.moveToFirst()) {
                            fileId = cursor.getLong(0);
                            currentBookmark = cursor.getLong(1);
                            currentSeen = cursor.getInt(2);
                            currentLastPlayed = cursor.getLong(3);
                            currentHidden = cursor.getInt(4);
                        }
                    } catch (Throwable ignored) {
                    }
                    break;
                }
            }
        }

        // 3. Match by Movie Online ID
        if (fileId < 0 && state.movieOnlineId > 0) {
            try (Cursor cursor = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.Video.VideoColumns._ID, VideoStore.Video.VideoColumns.BOOKMARK,
                            VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN,
                            VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED,
                            VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER },
                    "m_online_id = ?",
                    new String[] { String.valueOf(state.movieOnlineId) }, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    fileId = cursor.getLong(0);
                    currentBookmark = cursor.getLong(1);
                    currentSeen = cursor.getInt(2);
                    currentLastPlayed = cursor.getLong(3);
                    currentHidden = cursor.getInt(4);
                }
            } catch (Throwable ignored) {
            }
        }

        // 4. Match by TV Show + Season + Episode
        if (fileId < 0 && state.showOnlineId > 0) {
            try (Cursor cursor = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.Video.VideoColumns._ID, VideoStore.Video.VideoColumns.BOOKMARK,
                            VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN,
                            VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED,
                            VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER },
                    "s_online_id = ? AND e_season = ? AND e_episode = ?",
                    new String[] { String.valueOf(state.showOnlineId), String.valueOf(state.season),
                            String.valueOf(state.episode) },
                    null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    fileId = cursor.getLong(0);
                    currentBookmark = cursor.getLong(1);
                    currentSeen = cursor.getInt(2);
                    currentLastPlayed = cursor.getLong(3);
                    currentHidden = cursor.getInt(4);
                }
            } catch (Throwable ignored) {
            }
        }

        // 5. Match by Filename
        if (fileId < 0 && state.filename != null && !state.filename.isEmpty()) {
            try (Cursor cursor = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.Video.VideoColumns._ID, VideoStore.Video.VideoColumns.BOOKMARK,
                            VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN,
                            VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED,
                            VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER },
                    "_display_name = ? OR _data LIKE ?",
                    new String[] { state.filename, "%/" + state.filename }, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    fileId = cursor.getLong(0);
                    currentBookmark = cursor.getLong(1);
                    currentSeen = cursor.getInt(2);
                    currentLastPlayed = cursor.getLong(3);
                    currentHidden = cursor.getInt(4);
                }
            } catch (Throwable ignored) {
            }
        }

        if (fileId <= 0) {
            // If this is an active watch history item or in-progress video, hydrate it into
            // SQLite!
            if (state.bookmark > 0 || state.lastTimePlayed > 0 || state.traktSeen > 0) {
                fileId = hydrateWatchStateStub(docId, state);
            }
        }

        if (fileId <= 0)
            return false;

        // Monotonic timestamp check (Conflict Resolution):
        // If local device has played more recently than this incoming cloud record, do
        // NOT overwrite local!
        if (state.lastTimePlayed > 0 && currentLastPlayed > 0 && state.lastTimePlayed < currentLastPlayed) {
            Log.d(TAG, "Skipping older cloud state for docId=" + docId + " (cloud=" + state.lastTimePlayed + " < local="
                    + currentLastPlayed + ")");
            return false;
        }

        int expectedSeen = (state.traktSeen > 0 || state.isFullyWatched()) ? (state.traktSeen > 0 ? state.traktSeen : 1)
                : 0;

        // Skip update only if bookmark and traktSeen match, AND local is NOT hidden
        if (currentBookmark == state.bookmark && currentSeen == expectedSeen && currentHidden == 0) {
            return false;
        }

        ContentValues cv = new ContentValues();
        if (state.isFullyWatched() || state.bookmark == PlayerActivity.LAST_POSITION_END) {
            cv.put(VideoStore.Video.VideoColumns.BOOKMARK, PlayerActivity.LAST_POSITION_END);
            cv.put(VideoStore.Video.VideoColumns.ARCHOS_BOOKMARK, PlayerActivity.LAST_POSITION_END);
        } else {
            cv.put(VideoStore.Video.VideoColumns.BOOKMARK, state.bookmark);
            cv.put(VideoStore.Video.VideoColumns.ARCHOS_BOOKMARK, state.bookmark);
        }
        cv.put(VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER, 0);
        if (state.duration > 0) {
            cv.put(VideoStore.Video.VideoColumns.DURATION, state.duration);
        }
        if (state.lastTimePlayed > 0) {
            cv.put(VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED, state.lastTimePlayed);
        }
        if (state.traktSeen > 0 || state.isFullyWatched()) {
            cv.put(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN, state.traktSeen > 0 ? state.traktSeen : 1);
        } else {
            cv.put(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN, 0);
        }
        if (state.traktLibrary > 0) {
            cv.put(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_LIBRARY, state.traktLibrary);
        }

        try {
            int updated = cr.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, cv,
                    VideoStore.Video.VideoColumns._ID + " = ?", new String[] { String.valueOf(fileId) });
            if (updated > 0) {
                saveWatchStateToLocalProfile(getActiveProfileId(), docId, state);
                Log.d(TAG, "Applied watch progress from cloud for videoId=" + fileId + " bookmark=" + state.bookmark);
                return true;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error applying watch state to SQLite: " + t.getMessage());
        }
        return false;
    }

    private long hydrateWatchStateStub(@NonNull String docId, @NonNull UserWatchState state) {
        try {
            ContentResolver cr = mContext.getContentResolver();
            Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
            Uri rawFilesScannedUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned");

            String serverBaseUri = null;
            String serverId = state.serverId;
            if (serverId != null) {
                serverBaseUri = mConfiguredServers.get(serverId);
            }
            if (serverBaseUri == null && !mConfiguredServers.isEmpty()) {
                Map.Entry<String, String> first = mConfiguredServers.entrySet().iterator().next();
                serverId = first.getKey();
                serverBaseUri = first.getValue();
            }
            if (serverBaseUri == null) {
                return -1;
            }

            String rel = state.relativePath != null ? state.relativePath.trim()
                    : (state.filename != null ? state.filename.trim() : null);
            if (rel == null || rel.isEmpty() || "null".equalsIgnoreCase(rel) || "/null".equalsIgnoreCase(rel)) {
                return -1;
            }
            if (rel.startsWith("/webdav/family_ott/")) {
                rel = rel.substring("/webdav/family_ott".length());
            }
            if (!rel.startsWith("/")) {
                rel = "/" + rel;
            }
            String fullUri = serverBaseUri + rel;

            // Verify on server (when off main thread) that this file wasn't deleted or
            // renamed
            // before inserting a watch-history stub row into SQLite.
            if (mFirestore != null && serverId != null && docId != null
                    && android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
                try {
                    DocumentSnapshot serverSnap = Tasks.await(
                            mFirestore.collection("servers").document(serverId)
                                    .collection("files").document(docId)
                                    .get(com.google.firebase.firestore.Source.SERVER),
                            5, TimeUnit.SECONDS);
                    if (isMissingOrDeletedServerDoc(serverSnap)) {
                        String altDocId = generateFileId(rel);
                        boolean altExists = false;
                        if (!altDocId.equals(docId)) {
                            DocumentSnapshot altSnap = Tasks.await(
                                    mFirestore.collection("servers").document(serverId)
                                            .collection("files").document(altDocId)
                                            .get(com.google.firebase.firestore.Source.SERVER),
                                    5, TimeUnit.SECONDS);
                            altExists = !isMissingOrDeletedServerDoc(altSnap);
                        }
                        if (!altExists) {
                            Log.i(TAG, "hydrateWatchStateStub: Skipping & purging deleted/ghost file docId="
                                    + docId + ", fullUri=" + fullUri);
                            purgeStaleWatchState(docId, fullUri);
                            return -1;
                        }
                    }
                } catch (Throwable ignored) {
                    // Offline or timeout; fall through and let async check / pull-to-refresh handle
                    // it
                }
            }

            long genId = (System.currentTimeMillis() % 1000000000L) * 1000L + (long) (Math.random() * 999);
            ContentValues scanValues = new ContentValues();
            scanValues.put(VideoStore.Files.FileColumns._ID, genId);
            scanValues.put(VideoStore.MediaColumns.DATA, fullUri);
            String title = (state.filename != null && !state.filename.isEmpty()) ? state.filename : "Video";
            scanValues.put(VideoStore.MediaColumns.DISPLAY_NAME, title);
            scanValues.put(VideoStore.MediaColumns.TITLE, title);
            scanValues.put(VideoStore.MediaColumns.SIZE, 1024L * 1024L);
            long time = state.lastTimePlayed > 0 ? state.lastTimePlayed : 1000000000L;
            scanValues.put(VideoStore.MediaColumns.DATE_ADDED, time);
            scanValues.put(VideoStore.MediaColumns.DATE_MODIFIED, time);
            scanValues.put(VideoStore.Files.FileColumns.MEDIA_TYPE, VideoStore.Files.FileColumns.MEDIA_TYPE_VIDEO);
            if (state.isFullyWatched() || state.bookmark == PlayerActivity.LAST_POSITION_END) {
                scanValues.put(VideoStore.Video.VideoColumns.BOOKMARK, PlayerActivity.LAST_POSITION_END);
                scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_BOOKMARK, PlayerActivity.LAST_POSITION_END);
            } else {
                scanValues.put(VideoStore.Video.VideoColumns.BOOKMARK, state.bookmark);
                scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_BOOKMARK, state.bookmark);
            }
            scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER, 0);
            if (state.duration > 0)
                scanValues.put(VideoStore.Video.VideoColumns.DURATION, state.duration);
            if (state.lastTimePlayed > 0)
                scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED, state.lastTimePlayed);
            scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN,
                    (state.traktSeen > 0 || state.isFullyWatched()) ? 1 : 0);
            scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_LIBRARY, 1);

            if (state.showOnlineId > 0) {
                scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                        com.archos.mediascraper.BaseTags.TV_SHOW);
                scanValues.put(VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID, state.showOnlineId);
                scanValues.put(VideoStore.Video.VideoColumns.SCRAPER_E_SEASON, state.season);
                scanValues.put(VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE, state.episode);
            } else if (state.movieOnlineId > 0) {
                scanValues.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                        com.archos.mediascraper.BaseTags.MOVIE);
                scanValues.put(VideoStore.Video.VideoColumns.SCRAPER_M_ONLINE_ID, state.movieOnlineId);
            }

            cr.insert(rawFilesUri, scanValues);
            cr.insert(rawFilesScannedUri, scanValues);

            if (state.showOnlineId > 0) {
                hydrateShowMetadata(state.showOnlineId);
                if (state.season > 0 && state.episode > 0) {
                    hydrateEpisodeMetadata(state.showOnlineId, state.season, state.episode, genId);
                }
            } else if (state.movieOnlineId > 0) {
                hydrateMovieMetadata(state.movieOnlineId, genId);
            }

            // Also asynchronously fetch server file details if serverId is known
            if (mFirestore != null && serverId != null && docId != null) {
                final String fServerId = serverId;
                final String fBase = serverBaseUri;
                mFirestore.collection("servers").document(fServerId).collection("files").document(docId)
                        .get(com.google.firebase.firestore.Source.SERVER)
                        .addOnSuccessListener(snap -> {
                            if (isMissingOrDeletedServerDoc(snap)) {
                                mExecutor.execute(() -> {
                                    Log.i(TAG, "hydrateWatchStateStub async: Removing stub for deleted/ghost docId="
                                            + docId + ", fullUri=" + fullUri);
                                    deleteLocalFileByUri(fullUri, genId);
                                    purgeStaleWatchState(docId, fullUri);
                                    scheduleContentResolverNotify();
                                });
                            } else {
                                ServerFileItem it = ServerFileItem.fromMap(snap.getData());
                                if (it != null) {
                                    mExecutor.execute(() -> {
                                        syncItemToLocalDb(it, fullUri, fBase);
                                        scheduleContentResolverNotify();
                                    });
                                }
                            }
                        });
            }

            Log.i(TAG, "Hydrated watch state stub video row in SQLite for docId=" + docId + ", fileId=" + genId
                    + ", fullUri=" + fullUri);
            return genId;
        } catch (Throwable t) {
            Log.w(TAG, "Error hydrating watch state stub: " + t.getMessage(), t);
            return -1;
        }
    }

    private static boolean isMissingOrDeletedServerDoc(@Nullable DocumentSnapshot snap) {
        if (snap == null || !snap.exists()) {
            return true;
        }
        if (Boolean.TRUE.equals(snap.getBoolean("deleted"))) {
            return true;
        }
        return TextUtils.isEmpty(snap.getString("relativePath"))
                && TextUtils.isEmpty(snap.getString("relative_path"));
    }

    private void purgeStaleWatchState(@NonNull String docId, @Nullable String fullUri) {
        try {
            mMediaWatchCache.remove(docId);
            if (!TextUtils.isEmpty(fullUri)) {
                mMediaWatchCache.remove(fullUri);
            }
            String activeProfileId = getActiveProfileId();
            if (!TextUtils.isEmpty(activeProfileId)) {
                removeWatchStateFromLocalProfile(activeProfileId, docId);
            }
            com.google.firebase.auth.FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (mFirestore != null && user != null) {
                if (!TextUtils.isEmpty(activeProfileId)) {
                    mFirestore.collection("users")
                            .document(user.getUid())
                            .collection("profiles")
                            .document(activeProfileId)
                            .collection("watch_history")
                            .document(docId)
                            .delete();
                }
                mFirestore.collection("users")
                        .document(user.getUid())
                        .collection("watch_history")
                        .document(docId)
                        .delete();
            }
        } catch (Throwable t) {
            Log.w(TAG, "purgeStaleWatchState error for " + docId + ": " + t.getMessage());
        }
    }

    public static String generateFileId(@NonNull String path) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(path.trim().toLowerCase().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return "file_" + sb.toString();
        } catch (Exception e) {
            return "file_" + Math.abs(path.hashCode());
        }
    }

    /**
     * Creates or updates the user profile document at /users/{uid} in Firestore.
     */
    public void saveUserProfile(@Nullable FirebaseUser user, @Nullable String providerName) {
        if (user == null || SERVICE_ACCOUNT_EMAIL.equalsIgnoreCase(user.getEmail()))
            return;
        mExecutor.execute(() -> {
            try {
                Map<String, Object> profile = new HashMap<>();
                profile.put("uid", user.getUid());
                profile.put("email", user.getEmail() != null ? user.getEmail() : "");
                profile.put("displayName", user.getDisplayName() != null ? user.getDisplayName() : "");
                String photoUrl = user.getPhotoUrl() != null ? user.getPhotoUrl().toString() : "";
                profile.put("photoUrl", photoUrl);
                if (!photoUrl.isEmpty()) {
                    mContext.getSharedPreferences("lucent_auth_prefs", Context.MODE_PRIVATE)
                            .edit().putString("google_photo_url_" + user.getUid(), photoUrl).apply();
                }
                profile.put("lastLoginAt", System.currentTimeMillis());
                if (providerName != null) {
                    profile.put("provider", providerName);
                }

                mFirestore.collection("users").document(user.getUid())
                        .set(profile, com.google.firebase.firestore.SetOptions.merge())
                        .addOnSuccessListener(v -> {
                            Log.i(TAG, "User profile saved to Firestore: " + user.getUid());
                            syncAllLocalSourcesToCloud();
                            syncUserServersFromCloud(null);
                        })
                        .addOnFailureListener(
                                e -> Log.w(TAG, "Failed to save user profile to Firestore: " + e.getMessage()));
            } catch (Throwable t) {
                Log.w(TAG, "Error saving user profile to Firestore", t);
            }
        });
    }

    /**
     * Uploads all locally configured storage credentials and sources to the user's
     * cloud account (/users/{uid}/servers/{serverId}).
     */
    public void syncAllLocalSourcesToCloud() {
        FirebaseUser user = getRealCurrentUser();
        if (user == null || SERVICE_ACCOUNT_EMAIL.equalsIgnoreCase(user.getEmail()))
            return;
        mExecutor.execute(() -> {
            try {
                SharedPreferences prefs = mContext.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE);
                Set<String> invitedServers = prefs.getStringSet("invited_server_ids", Collections.emptySet());
                Set<String> invitedUris = prefs.getStringSet("invited_source_uris", Collections.emptySet());

                java.util.Map<String, String> shortcutMap = new java.util.LinkedHashMap<>(); // uri -> name

                // 1. Shortcuts from ShortcutDbAdapter.VIDEO
                Cursor cursor = ShortcutDbAdapter.VIDEO.queryAllShortcuts(mContext);
                if (cursor != null) {
                    try {
                        int pathIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_PATH);
                        int nameIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_NAME);
                        while (cursor.moveToNext()) {
                            if (pathIdx != -1) {
                                String path = cursor.getString(pathIdx);
                                String name = (nameIdx != -1) ? cursor.getString(nameIdx) : null;
                                if (path != null && !path.isEmpty() && isOnlineSourceUri(path)) {
                                    shortcutMap.put(path, name);
                                }
                            }
                        }
                    } finally {
                        cursor.close();
                    }
                }

                // 2. Shortcuts from ShortcutDb.STATIC
                java.util.List<ShortcutDb.Shortcut> staticShortcuts = ShortcutDb.STATIC.getAllShortcuts(mContext);
                if (staticShortcuts != null) {
                    for (ShortcutDb.Shortcut sc : staticShortcuts) {
                        if (sc.uri != null && !sc.uri.isEmpty() && isOnlineSourceUri(sc.uri)) {
                            if (!shortcutMap.containsKey(sc.uri)) {
                                shortcutMap.put(sc.uri, sc.name);
                            }
                        }
                    }
                }

                // 3. NetworkCredentialsDatabase (ONLY if contains actual subpath, e.g.
                // /webdav/family_ott)
                java.util.List<com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.Credential> creds = com.archos.filecorelibrary.samba.NetworkCredentialsDatabase
                        .getInstance().getAllPersistentCredentials();
                if (creds != null) {
                    for (com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.Credential c : creds) {
                        String u = c.getUriString();
                        if (u != null && !u.isEmpty() && isOnlineSourceUri(u)) {
                            Uri p = Uri.parse(u);
                            String pPath = p.getPath();
                            if (pPath != null && pPath.length() > 1 && !"/".equals(pPath)) {
                                if (!shortcutMap.containsKey(u)) {
                                    shortcutMap.put(u, p.getHost());
                                }
                            }
                        }
                    }
                }

                if (shortcutMap.isEmpty())
                    return;

                java.util.Set<String> processedServerIds = new java.util.HashSet<>();
                for (Map.Entry<String, String> entry : shortcutMap.entrySet()) {
                    String uriStr = entry.getKey();
                    String name = entry.getValue();

                    String serverId = getServerIdForShortcut(uriStr);
                    if (invitedServers != null && invitedServers.contains(serverId)) {
                        continue;
                    }
                    if (invitedUris != null && (invitedUris.contains(uriStr) || invitedUris.contains(
                            uriStr.endsWith("/") ? uriStr.substring(0, uriStr.length() - 1) : uriStr + "/"))) {
                        continue;
                    }

                    if (!processedServerIds.contains(serverId)) {
                        processedServerIds.add(serverId);

                        com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.Credential cred = com.archos.filecorelibrary.samba.NetworkCredentialsDatabase
                                .getInstance().getCredential(uriStr);
                        String username = (cred != null) ? cred.getUsername() : "";
                        String password = (cred != null) ? cred.getPassword() : "";

                        if (TextUtils.isEmpty(username)) {
                            Uri p = Uri.parse(uriStr);
                            if (p.getHost() != null) {
                                String root = (p.getScheme() != null ? p.getScheme() : "webdav") + "://" + p.getHost()
                                        + (p.getPort() != -1 ? ":" + p.getPort() : "");
                                com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.Credential rootCred = com.archos.filecorelibrary.samba.NetworkCredentialsDatabase
                                        .getInstance().getCredential(root);
                                if (rootCred != null) {
                                    username = rootCred.getUsername();
                                    password = rootCred.getPassword();
                                }
                            }
                        }

                        String cleanBase = uriStr.endsWith("/") ? uriStr.substring(0, uriStr.length() - 1) : uriStr;
                        saveServerToUserCloud(serverId, cleanBase, username, password, name);
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error syncing local sources to cloud: " + t.getMessage());
            }
        });
    }

    /**
     * Uploads/Syncs a server connection profile to the user's private Firestore
     * collection:
     * /users/{uid}/servers/{serverId}
     *
     * The password is encrypted with AES-256-GCM before uploading.
     */
    public void saveServerToUserCloud(@NonNull String serverId, @NonNull String baseUri,
            @Nullable String username, @Nullable String plainPassword,
            @Nullable String serverName) {
        SharedPreferences prefs = mContext.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE);
        Set<String> invitedServers = prefs.getStringSet("invited_server_ids", Collections.emptySet());
        Set<String> invitedUris = prefs.getStringSet("invited_source_uris", Collections.emptySet());
        if (invitedServers != null && invitedServers.contains(serverId)) {
            Log.d(TAG, "Skipping saveServerToUserCloud for invited server: " + serverId);
            return;
        }
        if (invitedUris != null && (invitedUris.contains(baseUri) || invitedUris.contains(baseUri + "/"))) {
            Log.d(TAG, "Skipping saveServerToUserCloud for invited URI: " + baseUri);
            return;
        }

        recordUserAddedOnlineSource(baseUri);
        FirebaseUser user = getRealCurrentUser();
        if (user == null) {
            Log.w(TAG, "Cannot save server to cloud: user not logged in");
            return;
        }

        Uri uri = Uri.parse(baseUri);
        String scheme = uri.getScheme() != null ? uri.getScheme() : "webdav";
        String host = uri.getHost() != null ? uri.getHost() : "";
        int port = uri.getPort();
        String path = uri.getPath() != null ? uri.getPath() : "";

        String encryptedPassword = CloudCredentialCipher.encrypt(plainPassword);

        // Normalized Server Schema:
        // Top-level /servers/{serverId} holds network configuration ONCE (host, ip,
        // port, path, scheme, baseUri)
        Map<String, Object> publicServerDoc = new HashMap<>();
        publicServerDoc.put("serverId", serverId);
        publicServerDoc.put("baseUri", baseUri);
        publicServerDoc.put("name", serverName != null ? serverName : (host.isEmpty() ? serverId : host));
        publicServerDoc.put("scheme", scheme);
        publicServerDoc.put("host", host);
        publicServerDoc.put("port", port);
        publicServerDoc.put("path", path);
        publicServerDoc.put("username", username != null ? username : "");
        publicServerDoc.put("encryptedPassword", encryptedPassword != null ? encryptedPassword : "");
        publicServerDoc.put("updatedAt", System.currentTimeMillis());

        mFirestore.collection("servers")
                .document(serverId)
                .set(publicServerDoc, SetOptions.merge())
                .addOnSuccessListener(
                        aVoid -> Log.i(TAG, "Server " + serverId + " credentials & network config saved at root"))
                .addOnFailureListener(e -> Log.w(TAG, "Failed syncing server network config: " + e.getMessage()));

        // User's server reference (admin bookmark)
        Map<String, Object> userServerRef = new HashMap<>();
        userServerRef.put("serverId", serverId);
        userServerRef.put("name", serverName != null ? serverName : (host.isEmpty() ? serverId : host));
        userServerRef.put("updatedAt", System.currentTimeMillis());

        mFirestore.collection("users")
                .document(user.getUid())
                .collection("servers")
                .document(serverId)
                .set(userServerRef, SetOptions.merge())
                .addOnSuccessListener(aVoid -> Log.i(TAG, "Server " + serverId + " dedicated user credentials saved!"))
                .addOnFailureListener(e -> Log.e(TAG, "Failed to save dedicated user credentials for " + serverId, e));
    }

    /**
     * Saves streaming credentials into NetworkCredentialsDatabase for baseUri,
     * normalized variations (with/without slash, host authority root, and
     * http/webdav scheme mirrors).
     */
    public static void saveStreamingCredentials(@NonNull Context context, @NonNull String baseUri,
            @NonNull String username, @Nullable String plainPassword) {
        if (TextUtils.isEmpty(baseUri) || TextUtils.isEmpty(username)) {
            return;
        }
        String password = plainPassword != null ? plainPassword : "";
        NetworkCredentialsDatabase ncd = NetworkCredentialsDatabase.getInstance();
        try {
            ncd.loadCredentials(context);
        } catch (Throwable ignored) {
        }

        // 1. Exact baseUri
        ncd.saveCredential(new NetworkCredentialsDatabase.Credential(username, password, baseUri, "", false));

        // 2. Trailing slash and non-trailing slash
        String cleanBase = baseUri.endsWith("/") ? baseUri.substring(0, baseUri.length() - 1) : baseUri;
        ncd.saveCredential(new NetworkCredentialsDatabase.Credential(username, password, cleanBase, "", false));
        ncd.saveCredential(new NetworkCredentialsDatabase.Credential(username, password, cleanBase + "/", "", false));

        // 3. Authority root (scheme://host:port and scheme://host:port/)
        try {
            Uri parsed = Uri.parse(baseUri);
            String scheme = parsed.getScheme();
            String host = parsed.getHost();
            int port = parsed.getPort();
            if (scheme != null && host != null && !host.isEmpty()) {
                String root = scheme + "://" + host + (port != -1 ? ":" + port : "");
                ncd.saveCredential(new NetworkCredentialsDatabase.Credential(username, password, root, "", false));
                ncd.saveCredential(
                        new NetworkCredentialsDatabase.Credential(username, password, root + "/", "", false));

                // 4. Scheme mirror: webdav <-> http, webdavs <-> https
                if ("webdav".equalsIgnoreCase(scheme)) {
                    String httpRoot = "http://" + host + (port != -1 ? ":" + port : "");
                    ncd.saveCredential(
                            new NetworkCredentialsDatabase.Credential(username, password, httpRoot, "", false));
                    ncd.saveCredential(
                            new NetworkCredentialsDatabase.Credential(username, password, httpRoot + "/", "", false));
                    if (cleanBase.startsWith("webdav://")) {
                        String httpClean = "http://" + cleanBase.substring(9);
                        ncd.saveCredential(
                                new NetworkCredentialsDatabase.Credential(username, password, httpClean, "", false));
                        ncd.saveCredential(new NetworkCredentialsDatabase.Credential(username, password,
                                httpClean + "/", "", false));
                    }
                } else if ("webdavs".equalsIgnoreCase(scheme)) {
                    String httpsRoot = "https://" + host + (port != -1 ? ":" + port : "");
                    ncd.saveCredential(
                            new NetworkCredentialsDatabase.Credential(username, password, httpsRoot, "", false));
                    ncd.saveCredential(
                            new NetworkCredentialsDatabase.Credential(username, password, httpsRoot + "/", "", false));
                    if (cleanBase.startsWith("webdavs://")) {
                        String httpsClean = "https://" + cleanBase.substring(10);
                        ncd.saveCredential(
                                new NetworkCredentialsDatabase.Credential(username, password, httpsClean, "", false));
                        ncd.saveCredential(new NetworkCredentialsDatabase.Credential(username, password,
                                httpsClean + "/", "", false));
                    }
                } else if ("http".equalsIgnoreCase(scheme)) {
                    String webdavRoot = "webdav://" + host + (port != -1 ? ":" + port : "");
                    ncd.saveCredential(
                            new NetworkCredentialsDatabase.Credential(username, password, webdavRoot, "", false));
                    ncd.saveCredential(
                            new NetworkCredentialsDatabase.Credential(username, password, webdavRoot + "/", "", false));
                    if (cleanBase.startsWith("http://")) {
                        String webdavClean = "webdav://" + cleanBase.substring(7);
                        ncd.saveCredential(
                                new NetworkCredentialsDatabase.Credential(username, password, webdavClean, "", false));
                        ncd.saveCredential(new NetworkCredentialsDatabase.Credential(username, password,
                                webdavClean + "/", "", false));
                    }
                }
            }

            // Also ensure shortcut exists in ShortcutDb
            ShortcutDb sDb = ShortcutDb.STATIC;
            if (sDb.isShortcut(context, baseUri) < 0) {
                sDb.insertShortcut(context, parsed, "Lucent Media Server", baseUri);
            }
            if (!baseUri.equals(cleanBase) && sDb.isShortcut(context, cleanBase) < 0) {
                sDb.insertShortcut(context, Uri.parse(cleanBase), "Lucent Media Server", cleanBase);
            }
        } catch (Throwable t) {
            Log.w(TAG, "saveStreamingCredentials: error parsing baseUri " + baseUri, t);
        }
    }

    private void syncOrRestoreCredentialsForServer(@NonNull String serverId, @NonNull String serverBaseUri,
            @NonNull DocumentSnapshot snap) {
        NetworkCredentialsDatabase ncd = NetworkCredentialsDatabase.getInstance();
        try {
            ncd.loadCredentials(mContext);
        } catch (Throwable ignored) {
        }

        FirebaseUser fUser = getRealCurrentUser();
        String curUid = fUser != null ? fUser.getUid() : null;
        String curEmail = (fUser != null && fUser.getEmail() != null)
                ? fUser.getEmail().toLowerCase().trim()
                : null;
        String adminUid = snap.getString("adminUid");
        if (TextUtils.isEmpty(adminUid))
            adminUid = snap.getString("ownerUid");
        @SuppressWarnings("unchecked")
        List<String> adminUids = (List<String>) snap.get("adminUids");
        @SuppressWarnings("unchecked")
        List<String> adminEmails = (List<String>) snap.get("adminEmails");
        boolean isAdmin = curUid != null && (curUid.equals(adminUid)
                || (adminUids != null && adminUids.contains(curUid))
                || (adminEmails != null && curEmail != null && adminEmails.contains(curEmail)));

        NetworkCredentialsDatabase.Credential localCred = ncd.getCredential(serverBaseUri);
        boolean hasLocalCred = localCred != null && !TextUtils.isEmpty(localCred.getUsername())
                && !"anonymous".equalsIgnoreCase(localCred.getUsername());

        if (isAdmin && hasLocalCred) {
            // Admin device already has valid credentials: ensure /servers/{serverId} has
            // them
            String srvUser = snap.getString("username");
            String srvEncPass = snap.getString("encryptedPassword");

            if (TextUtils.isEmpty(srvUser) || TextUtils.isEmpty(srvEncPass)) {
                try {
                    Map<String, Object> update = new HashMap<>();
                    update.put("baseUri", serverBaseUri);
                    update.put("username", localCred.getUsername());
                    if (!TextUtils.isEmpty(localCred.getPassword())) {
                        String enc = CloudCredentialCipher.encrypt(localCred.getPassword());
                        update.put("encryptedPassword", enc);
                    }
                    mFirestore.collection("servers").document(serverId).set(update, SetOptions.merge())
                            .addOnSuccessListener(
                                    aVoid -> Log.i(TAG, "Uploaded streaming credentials to /servers/" + serverId))
                            .addOnFailureListener(e -> Log.w(TAG,
                                    "Failed uploading streaming credentials to /servers/" + serverId, e));
                } catch (Throwable t) {
                    Log.w(TAG, "Error packaging server credentials for upload", t);
                }
            }
        } else if (isAdmin || curUid != null) {
            // Unified streaming credentials for both Admin and Members:
            // The streaming credentials live securely on the root server document.
            String srvUser = snap.getString("username");
            if (TextUtils.isEmpty(srvUser))
                srvUser = snap.getString("streamerUsername");
            String srvEncPass = snap.getString("encryptedPassword");
            if (TextUtils.isEmpty(srvEncPass))
                srvEncPass = snap.getString("encryptedStreamerPassword");
            if (!TextUtils.isEmpty(srvUser) && !TextUtils.isEmpty(srvEncPass)) {
                String plainPass = CloudCredentialCipher.decrypt(srvEncPass);
                saveStreamingCredentials(mContext, serverBaseUri, srvUser, plainPass);
                Log.i(TAG, "Restored unified streaming credentials for " + serverId + " (user=" + srvUser
                        + ", role=" + (isAdmin ? "admin" : "member") + ")");
            }
        }
    }

    /**
     * Fetches all server profiles saved under the user's cloud account
     * (/users/{uid}/servers) as well as any shared servers where this user
     * is an admin or invited member (via memberUids, memberEmails, adminUids, or
     * invitations),
     * and sets them up locally in NetworkCredentialsDatabase and ShortcutDb, then
     * starts real-time sync.
     */
    public void syncUserServersFromCloud(@Nullable Runnable onComplete) {
        FirebaseUser user = getRealCurrentUser();
        if (user == null) {
            if (onComplete != null)
                onComplete.run();
            return;
        }

        final String curUid = user.getUid();
        final String curEmail = (user.getEmail() != null) ? user.getEmail().toLowerCase().trim() : null;

        Log.i(TAG, "syncUserServersFromCloud for user: " + curUid + " (" + curEmail + ")");

        mExecutor.execute(() -> {
            try {
                List<com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot>> tasks = new ArrayList<>();

                // 1. Direct user servers collection /users/{uid}/servers
                tasks.add(mFirestore.collection("users").document(curUid).collection("servers").get());

                // 2. Servers where memberUids contains curUid
                tasks.add(mFirestore.collection("servers").whereArrayContains("memberUids", curUid).get());

                // 3. Servers where adminUids contains curUid
                tasks.add(mFirestore.collection("servers").whereArrayContains("adminUids", curUid).get());

                // 4. Servers where adminUid == curUid
                tasks.add(mFirestore.collection("servers").whereEqualTo("adminUid", curUid).get());

                // 5. If curEmail available, query by email and accepted invitations
                if (curEmail != null) {
                    tasks.add(mFirestore.collection("servers").whereArrayContains("memberEmails", curEmail).get());
                    tasks.add(mFirestore.collection("servers").whereArrayContains("adminEmails", curEmail).get());
                    tasks.add(mFirestore.collection("invitations").whereEqualTo("toEmail", curEmail)
                            .whereEqualTo("status", "ACCEPTED").get());
                }

                try {
                    Tasks.await(Tasks.whenAllComplete(tasks), 10, TimeUnit.SECONDS);
                } catch (Throwable t) {
                    Log.w(TAG, "Error or timeout awaiting user server queries: " + t.getMessage());
                }

                Map<String, DocumentSnapshot> serverDocs = new HashMap<>();

                for (com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> task : tasks) {
                    if (task.isSuccessful() && task.getResult() != null) {
                        for (DocumentSnapshot snap : task.getResult().getDocuments()) {
                            // Check if this is an invitation doc
                            if ("ACCEPTED".equals(snap.getString("status")) && snap.contains("serverId")) {
                                String invServerId = snap.getString("serverId");
                                if (!TextUtils.isEmpty(invServerId) && !serverDocs.containsKey(invServerId)) {
                                    try {
                                        DocumentSnapshot srvSnap = Tasks.await(
                                                mFirestore.collection("servers").document(invServerId).get(), 5,
                                                TimeUnit.SECONDS);
                                        if (srvSnap != null && srvSnap.exists()) {
                                            serverDocs.put(invServerId, srvSnap);
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                }
                            } else {
                                String sId = snap.getString("serverId");
                                if (TextUtils.isEmpty(sId))
                                    sId = snap.getId();
                                if (!TextUtils.isEmpty(sId)) {
                                    // If already present from /servers, prefer the /servers doc because it has true
                                    // memberUids/credentials
                                    if (!serverDocs.containsKey(sId)
                                            || snap.getReference().getPath().startsWith("servers/")) {
                                        serverDocs.put(sId, snap);
                                    }
                                }
                            }
                        }
                    }
                }

                Log.i(TAG, "Discovered " + serverDocs.size() + " server(s) for user " + curUid);

                for (Map.Entry<String, DocumentSnapshot> entry : serverDocs.entrySet()) {
                    String serverId = entry.getKey();
                    DocumentSnapshot doc = entry.getValue();
                    try {
                        String baseUri = doc.getString("baseUri");
                        if (!doc.getReference().getPath().startsWith("servers/")) {
                            try {
                                DocumentSnapshot sDoc = Tasks.await(
                                        mFirestore.collection("servers").document(serverId).get(), 5, TimeUnit.SECONDS);
                                if (sDoc != null && sDoc.exists()) {
                                    doc = sDoc;
                                    if (!TextUtils.isEmpty(doc.getString("baseUri"))) {
                                        baseUri = doc.getString("baseUri");
                                    }
                                } else {
                                    Log.w(TAG, "Authoritative /servers/" + serverId
                                            + " missing; removing stale user server link.");
                                    try {
                                        doc.getReference().delete();
                                    } catch (Throwable ignored) {
                                    }
                                    if (!TextUtils.isEmpty(baseUri))
                                        revokeLocalServerAccess(serverId, baseUri);
                                    continue;
                                }
                            } catch (Throwable t) {
                                Log.w(TAG, "Cannot access /servers/" + serverId
                                        + " (revoked/denied); removing stale user link.", t);
                                try {
                                    doc.getReference().delete();
                                } catch (Throwable ignored) {
                                }
                                if (!TextUtils.isEmpty(baseUri))
                                    revokeLocalServerAccess(serverId, baseUri);
                                continue;
                            }
                        } else if (TextUtils.isEmpty(baseUri)) {
                            baseUri = doc.getString("baseUri");
                        }

                        if (TextUtils.isEmpty(baseUri))
                            continue;

                        String serverPath = doc.getString("path");
                        if (!TextUtils.isEmpty(serverPath) && !"/".equals(serverPath)) {
                            String curBasePath = Uri.parse(baseUri).getPath();
                            if (TextUtils.isEmpty(curBasePath) || "/".equals(curBasePath)) {
                                String cleanBaseUri = baseUri.endsWith("/")
                                        ? baseUri.substring(0, baseUri.length() - 1)
                                        : baseUri;
                                String cleanServerPath = serverPath.startsWith("/") ? serverPath : ("/" + serverPath);
                                if (cleanServerPath.endsWith("/")) {
                                    cleanServerPath = cleanServerPath.substring(0, cleanServerPath.length() - 1);
                                }
                                baseUri = cleanBaseUri + cleanServerPath;
                            }
                        }

                        String serverName = doc.getString("name");

                        String adminUid = doc.getString("adminUid");
                        if (TextUtils.isEmpty(adminUid))
                            adminUid = doc.getString("ownerUid");
                        List<String> adminUids = (List<String>) doc.get("adminUids");
                        List<String> adminEmails = (List<String>) doc.get("adminEmails");
                        List<String> memberUids = (List<String>) doc.get("memberUids");
                        List<String> memberEmails = (List<String>) doc.get("memberEmails");

                        boolean isAdmin = (!TextUtils.isEmpty(adminUid) && curUid.equals(adminUid))
                                || (adminUids != null && adminUids.contains(curUid))
                                || (adminEmails != null && curEmail != null && adminEmails.contains(curEmail));

                        boolean isMember = (memberUids != null && memberUids.contains(curUid))
                                || (memberEmails != null && curEmail != null && memberEmails.contains(curEmail));

                        String username = null;
                        String encPassword = null;

                        // Unified streaming credentials for both Admin and Members
                        username = doc.getString("username");
                        if (TextUtils.isEmpty(username))
                            username = doc.getString("streamerUsername");
                        encPassword = doc.getString("encryptedPassword");
                        if (TextUtils.isEmpty(encPassword))
                            encPassword = doc.getString("encryptedStreamerPassword");

                        if (isMember && !isAdmin) {
                            recordServerJoinedViaInvitation(serverId, baseUri);
                        } else if (isAdmin) {
                            recordUserAddedOnlineSource(baseUri);
                        } else {
                            Log.w(TAG, "Skipping server " + serverId
                                    + " in syncUserServersFromCloud: user is neither admin nor member");
                            try {
                                mFirestore.collection("users").document(curUid)
                                        .collection("servers").document(serverId).delete();
                            } catch (Throwable ignored) {
                            }
                            revokeLocalServerAccess(serverId, baseUri);
                            continue;
                        }

                        String plainPassword = !TextUtils.isEmpty(encPassword)
                                ? CloudCredentialCipher.decrypt(encPassword)
                                : "";

                        // 1. Save into local NetworkCredentialsDatabase
                        if (username != null && !username.isEmpty()) {
                            saveStreamingCredentials(mContext, baseUri, username, plainPassword);
                        }

                        // 2. Ensure shortcut exists in ShortcutDb
                        try {
                            ShortcutDb sDb = ShortcutDb.STATIC;
                            Uri parsedUri = Uri.parse(baseUri);
                            if (sDb.isShortcut(mContext, baseUri) < 0) {
                                sDb.insertShortcut(mContext, parsedUri,
                                        serverName != null ? serverName : baseUri, baseUri);
                                Log.i(TAG, "Added cloud server shortcut locally: " + baseUri);
                            }
                        } catch (Throwable t) {
                            Log.w(TAG, "Error adding cloud server shortcut", t);
                        }

                        // 3. Set shortcut to server ID mapping
                        setServerIdForShortcut(baseUri, serverId);

                        // 4. Ensure saved in user cloud profile
                        try {
                            Map<String, Object> uSrv = new HashMap<>();
                            uSrv.put("serverId", serverId);
                            uSrv.put("baseUri", baseUri);
                            uSrv.put("name", serverName != null ? serverName : baseUri);
                            uSrv.put("username", username != null ? username : "");
                            uSrv.put("encryptedPassword", encPassword != null ? encPassword : "");
                            uSrv.put("isMember", isMember && !isAdmin);
                            uSrv.put("updatedAt", System.currentTimeMillis());
                            mFirestore.collection("users").document(curUid)
                                    .collection("servers").document(serverId).set(uSrv, SetOptions.merge());
                        } catch (Throwable ignored) {
                        }

                        // 5. Start real-time Firestore sync
                        startServerSync(serverId, baseUri);

                    } catch (Throwable t) {
                        Log.e(TAG, "Error applying server doc: " + serverId, t);
                    }
                }

                // Notify loaders and UI immediately so restored servers show content
                scheduleContentResolverNotify();

                if (onComplete != null) {
                    mMainHandler.post(onComplete);
                }

            } catch (Throwable t) {
                Log.e(TAG, "Error in syncUserServersFromCloud", t);
                if (onComplete != null) {
                    mMainHandler.post(onComplete);
                }
            }
        });
    }

    /**
     * Scans and scrapes any media files on configured servers that have not yet
     * been scraped.
     * Strictly queries ARCHOS_MEDIA_SCRAPER_ID <= 0 (skipping already scraped
     * items).
     * Checks Firebase /catalog first; if not present, fetches full TMDb metadata
     * (Movie.js / series_schema.js)
     * and saves to Firestore /catalog before hydrating local SQLite and writing to
     * /servers/{serverId}/files.
     */
    public void scanAndScrapeAllConfiguredServers() {
        mExecutor.execute(() -> {
            for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
                scanAndScrapeServerMedia(entry.getKey(), entry.getValue());
            }
        });
    }

    public void cleanupOrphanedScraperPointers() {
        mExecutor.execute(() -> {
            try {
                ContentResolver cr = mContext.getContentResolver();
                Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
                ContentValues resetCv = new ContentValues();
                resetCv.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID, 0);
                resetCv.put(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE, 0);

                // Clear movies that have ArchosMediaScraper_type = 11 but no matching row in
                // movie table for their video_id
                String movieOrphanWhere = "media_type = 3 AND ArchosMediaScraper_type = 11 AND NOT EXISTS (SELECT 1 FROM movie WHERE movie.video_id = files._id)";
                int mCleaned = cr.update(rawFilesUri, resetCv, movieOrphanWhere, null);
                if (mCleaned > 0) {
                    Log.i(TAG, "cleanupOrphanedScraperPointers: Reset " + mCleaned + " orphaned movie pointer(s)");
                }

                // Clear episodes that have ArchosMediaScraper_type = 12 but no matching row in
                // episode table for their video_id
                String epOrphanWhere = "media_type = 3 AND ArchosMediaScraper_type = 12 AND NOT EXISTS (SELECT 1 FROM episode WHERE episode.video_id = files._id)";
                int epCleaned = cr.update(rawFilesUri, resetCv, epOrphanWhere, null);
                if (epCleaned > 0) {
                    Log.i(TAG, "cleanupOrphanedScraperPointers: Reset " + epCleaned + " orphaned episode pointer(s)");
                }

                // Purge any dummy skeleton episodes or synthetic #season files
                try {
                    int deletedEp = cr.delete(
                            ScraperStore.Episode.URI.BASE,
                            ScraperStore.Episode.ONLINE_ID + " <= 0 AND " + ScraperStore.Episode.VIDEO_ID
                                    + " IN (SELECT _id FROM files WHERE _data LIKE '%#season%' OR _data LIKE '%/season_%' OR _data LIKE '%/shows/show_%')",
                            null);
                    if (deletedEp > 0) {
                        Log.i(TAG,
                                "cleanupOrphanedScraperPointers: Purged " + deletedEp + " dummy skeleton episode(s)");
                    }
                    int deletedNullMovies = cr.delete(
                            Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/movie"),
                            "video_id IN (SELECT _id FROM files WHERE _data LIKE '%/null')",
                            null);
                    int deletedFiles = cr.delete(
                            rawFilesUri,
                            VideoStore.MediaColumns.DATA + " LIKE '%/external/video/media/%' OR "
                                    + VideoStore.MediaColumns.DATA + " LIKE '%/null'",
                            null);
                    try {
                        cr.delete(
                                Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_scanned"),
                                VideoStore.MediaColumns.DATA + " LIKE '%/external/video/media/%' OR "
                                        + VideoStore.MediaColumns.DATA + " LIKE '%/null'",
                                null);
                        cr.delete(
                                Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files_import"),
                                VideoStore.MediaColumns.DATA + " LIKE '%/external/video/media/%' OR "
                                        + VideoStore.MediaColumns.DATA + " LIKE '%/null'",
                                null);
                    } catch (Throwable ignored) {
                    }
                    if (deletedNullMovies > 0 || deletedFiles > 0) {
                        Log.i(TAG, "cleanupOrphanedScraperPointers: Purged " + deletedFiles
                                + " stub/null file(s) and " + deletedNullMovies + " corrupted movie row(s)");
                        scheduleContentResolverNotify();
                    }

                    // One-time cleanup of unscraped duplicate rows flooded by NetworkScanner
                    try {
                        SharedPreferences sp = mContext.getSharedPreferences("lucent_sync_watermarks",
                                Context.MODE_PRIVATE);
                        if (!sp.getBoolean("cleanup_unscraped_webdavs_v1", false)) {
                            sp.edit().putBoolean("cleanup_unscraped_webdavs_v1", true).apply();
                            int purgedUnscraped = cr.delete(
                                    rawFilesUri,
                                    VideoStore.MediaColumns.DATA + " LIKE ? AND "
                                            + VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID + " <= 0",
                                    new String[] { "webdavs://stream.sskhekhaliya.in%" });
                            if (purgedUnscraped > 0) {
                                Log.i(TAG, "cleanupOrphanedScraperPointers: Purged " + purgedUnscraped
                                        + " unscraped NetworkScanner row(s)");
                                scheduleContentResolverNotify();
                            }
                        }
                    } catch (Throwable ignored) {
                    }

                    // Deduplicate renamed files in the same folder with identical byte size (>10MB)
                    try (Cursor dupC = cr.query(
                            rawFilesUri,
                            new String[] { VideoStore.Files.FileColumns._ID, VideoStore.MediaColumns.DATA,
                                    VideoStore.MediaColumns.SIZE },
                            VideoStore.Files.FileColumns.MEDIA_TYPE + " = 3 AND "
                                    + VideoStore.MediaColumns.SIZE + " > 10000000",
                            null,
                            VideoStore.MediaColumns.DATE_ADDED + " DESC, " + VideoStore.Files.FileColumns._ID
                                    + " DESC")) {
                        if (dupC != null) {
                            Map<String, Long> seenFolderSize = new HashMap<>();
                            List<Long> staleDupIds = new ArrayList<>();
                            while (dupC.moveToNext()) {
                                long id = dupC.getLong(0);
                                String data = dupC.getString(1);
                                long size = dupC.getLong(2);
                                if (data == null || size <= 0)
                                    continue;
                                int slash = data.lastIndexOf('/');
                                if (slash <= 0)
                                    continue;
                                String key = data.substring(0, slash) + "|" + size;
                                if (seenFolderSize.containsKey(key)) {
                                    staleDupIds.add(id);
                                } else {
                                    seenFolderSize.put(key, id);
                                }
                            }
                            if (!staleDupIds.isEmpty()) {
                                StringBuilder inClause = new StringBuilder();
                                for (int i = 0; i < staleDupIds.size(); i++) {
                                    if (i > 0)
                                        inClause.append(",");
                                    inClause.append(staleDupIds.get(i));
                                }
                                String idList = inClause.toString();
                                cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/episode"),
                                        "video_id IN (" + idList + ")", null);
                                cr.delete(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/movie"),
                                        "video_id IN (" + idList + ")", null);
                                int purgedDups = cr.delete(rawFilesUri, "_id IN (" + idList + ")", null);
                                if (purgedDups > 0) {
                                    Log.i(TAG, "cleanupOrphanedScraperPointers: Purged " + purgedDups
                                            + " renamed duplicate file(s)");
                                    scheduleContentResolverNotify();
                                }
                            }
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "Duplicate size cleanup error: " + t.getMessage());
                    }

                    // Reset corrupted episode pictures (where showId was mistakenly written to
                    // episode._id)
                    ContentValues clearPicCv = new ContentValues();
                    clearPicCv.putNull(ScraperStore.Episode.PICTURE);
                    int cleanedPics = cr.update(
                            Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/episode"),
                            clearPicCv,
                            ScraperStore.Episode.PICTURE + " LIKE '%app_scraper_pictures%'",
                            null);
                    if (cleanedPics > 0) {
                        Log.i(TAG, "cleanupOrphanedScraperPointers: Reset " + cleanedPics
                                + " corrupted episode picture paths in SQLite.");
                    }

                    // Reset cached season fully fetched state so incomplete shows refresh
                    mFullyFetchedSeasons.clear();
                    mDiscoveredShowSeasons.clear();
                    try {
                        mContext.getSharedPreferences("lucent_fetched_seasons", Context.MODE_PRIVATE)
                                .edit().clear().apply();
                    } catch (Throwable ignored) {
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Failed purging dummy skeleton records: " + t.getMessage());
                }

                // Self-healing: identify any existing shows in SQLite that are missing poster
                // art and hydrate them
                try (Cursor c = cr.query(Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/show"),
                        new String[] { ScraperStore.Show.ONLINE_ID },
                        ScraperStore.Show.ONLINE_ID + " > 0 AND (" + ScraperStore.Show.POSTER_ID + " IS NULL OR "
                                + ScraperStore.Show.COVER + " IS NULL)",
                        null, null)) {
                    if (c != null && c.moveToFirst()) {
                        do {
                            long onlId = c.getLong(0);
                            if (onlId > 0) {
                                Log.i(TAG, "Self-healing missing artwork for show onlineId=" + onlId);
                                hydrateShowMetadata(onlId);
                            }
                        } while (c.moveToNext());
                    }
                }
                repairMismatchedShowYearEpisodes();
                // Self-heal any Season 0 (Specials) episodes that previously lacked TMDb
                // episode metadata
                try (Cursor s0c = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] {
                                VideoStore.Video.VideoColumns._ID,
                                VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID,
                                VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE
                        },
                        VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " > 0 AND "
                                + VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " = 0 AND "
                                + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " > 0 AND "
                                + "(" + VideoStore.Video.VideoColumns.SCRAPER_E_ONLINE_ID + " IS NULL OR "
                                + VideoStore.Video.VideoColumns.SCRAPER_E_ONLINE_ID + " <= 0)",
                        null, null)) {
                    if (s0c != null) {
                        while (s0c.moveToNext()) {
                            long vid = s0c.getLong(0);
                            long sId = s0c.getLong(1);
                            int epNum = s0c.getInt(2);
                            if (vid > 0 && sId > 0 && epNum > 0) {
                                Log.i(TAG, "Self-healing Season 0 episode metadata: showOnlineId=" + sId
                                        + " S00E" + epNum + " videoId=" + vid);
                                hydrateEpisodeMetadata(sId, 0, epNum, vid);
                            }
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "cleanupOrphanedScraperPointers error: " + t.getMessage());
            }
        });
    }

    /**
     * One-time repair for TV episodes whose filename/folder carries an explicit
     * year (e.g. "Berserk (1997)")
     * that mismatches their linked show's premiered year (e.g. merged into "Berserk
     * (2016)").
     */
    private void repairMismatchedShowYearEpisodes() {
        try {
            SharedPreferences flags = mContext.getSharedPreferences("lucent_sync_flags", Context.MODE_PRIVATE);
            if (flags.getBoolean("repair_mismatched_show_years_v1", false)) {
                return;
            }
            ContentResolver cr = mContext.getContentResolver();
            Map<Long, Integer> showYearsByOnlineId = new HashMap<>();
            try (Cursor sc = cr.query(ScraperStore.Show.URI.ALL,
                    new String[] { ScraperStore.Show.ONLINE_ID, ScraperStore.Show.PREMIERED },
                    ScraperStore.Show.ONLINE_ID + " > 0 AND " + ScraperStore.Show.PREMIERED + " > 0",
                    null, null)) {
                if (sc != null) {
                    java.util.Calendar cal = java.util.Calendar.getInstance();
                    while (sc.moveToNext()) {
                        long sOnlineId = sc.getLong(0);
                        long premMs = sc.getLong(1);
                        if (sOnlineId > 0 && premMs > 0) {
                            cal.setTimeInMillis(premMs);
                            showYearsByOnlineId.put(sOnlineId, cal.get(java.util.Calendar.YEAR));
                        }
                    }
                }
            }
            if (showYearsByOnlineId.isEmpty()) {
                return;
            }
            String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);
            if (TextUtils.isEmpty(tmdbKey)) {
                return;
            }
            java.util.regex.Pattern titleYearPattern = java.util.regex.Pattern
                    .compile("([^/\\\\]+?)\\s*\\((19\\d{2}|20\\d{2})\\)");
            Map<String, Long> resolvedShowCache = new HashMap<>();
            boolean anyRepaired = false;

            try (Cursor vc = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] {
                            VideoStore.Video.VideoColumns._ID,
                            VideoStore.MediaColumns.DATA,
                            VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID,
                            VideoStore.Video.VideoColumns.SCRAPER_E_SEASON,
                            VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE
                    },
                    VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " > 0 AND "
                            + VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " > 0",
                    null, null)) {
                if (vc != null) {
                    while (vc.moveToNext()) {
                        long videoId = vc.getLong(0);
                        String dataUri = vc.getString(1);
                        long currentShowId = vc.getLong(2);
                        int season = vc.getInt(3);
                        int episode = vc.getInt(4);
                        Integer showYear = showYearsByOnlineId.get(currentShowId);
                        if (showYear == null || TextUtils.isEmpty(dataUri) || episode <= 0) {
                            continue;
                        }
                        java.util.regex.Matcher m = titleYearPattern.matcher(dataUri);
                        String matchedTitle = null;
                        int fileYear = -1;
                        while (m.find()) {
                            String candTitle = m.group(1).replaceAll("^[-\\s._]+|[-\\s._]+$", "").trim();
                            int candYear = Integer.parseInt(m.group(2));
                            if (!candTitle.isEmpty() && !candTitle.matches("(?i)^(?:season|s)\\s*\\d+$")) {
                                matchedTitle = candTitle;
                                fileYear = candYear;
                            }
                        }
                        if (matchedTitle == null || fileYear <= 1900 || Math.abs(fileYear - showYear) < 2) {
                            continue;
                        }
                        String cacheKey = matchedTitle.toLowerCase(java.util.Locale.US) + "_" + fileYear;
                        Long targetShowOnlineId = resolvedShowCache.get(cacheKey);
                        if (targetShowOnlineId == null && !resolvedShowCache.containsKey(cacheKey)) {
                            targetShowOnlineId = TmdbCatalogClient.searchShow(matchedTitle, fileYear, tmdbKey);
                            resolvedShowCache.put(cacheKey, targetShowOnlineId);
                        }
                        if (targetShowOnlineId != null && targetShowOnlineId > 0
                                && targetShowOnlineId != currentShowId) {
                            Log.i(TAG, "repairMismatchedShowYearEpisodes: Splitting videoId=" + videoId
                                    + " (" + matchedTitle + " " + fileYear + ") from showOnlineId=" + currentShowId
                                    + " -> " + targetShowOnlineId + " S" + season + "E" + episode);
                            hydrateEpisodeMetadata(targetShowOnlineId, season, episode, videoId);
                            anyRepaired = true;
                        }
                    }
                }
            }
            flags.edit().putBoolean("repair_mismatched_show_years_v1", true).apply();
            if (anyRepaired) {
                scheduleContentResolverNotify();
            }
        } catch (Throwable t) {
            Log.w(TAG, "repairMismatchedShowYearEpisodes error: " + t.getMessage());
        }
    }

    public void scanAndScrapeServerMedia(@NonNull String serverId, @NonNull String serverBaseUri) {
        mExecutor.execute(() -> {
            try {
                String cleanBase = serverBaseUri.endsWith("/") ? serverBaseUri.substring(0, serverBaseUri.length() - 1)
                        : serverBaseUri;
                ContentResolver cr = mContext.getContentResolver();

                // Query unscraped files: ARCHOS_MEDIA_SCRAPER_ID <= 0 OR scraper_name IS NULL
                String selection = "(" + VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_ID
                        + " <= 0 OR scraper_name IS NULL) AND "
                        + VideoStore.MediaColumns.DATA + " LIKE ?";
                String[] selectionArgs = new String[] { cleanBase + "%" };
                String[] projection = new String[] {
                        VideoStore.Video.VideoColumns._ID,
                        VideoStore.MediaColumns.DATA,
                        VideoStore.MediaColumns.SIZE
                };

                List<UnscrapedFile> unscraped = new ArrayList<>();
                try (Cursor cursor = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, projection, selection,
                        selectionArgs, null)) {
                    if (cursor != null) {
                        int idIdx = cursor.getColumnIndexOrThrow(VideoStore.Video.VideoColumns._ID);
                        int dataIdx = cursor.getColumnIndexOrThrow(VideoStore.MediaColumns.DATA);
                        int sizeIdx = cursor.getColumnIndexOrThrow(VideoStore.MediaColumns.SIZE);
                        while (cursor.moveToNext()) {
                            long fileId = cursor.getLong(idIdx);
                            String data = cursor.getString(dataIdx);
                            long size = cursor.getLong(sizeIdx);
                            if (data != null && !data.isEmpty()) {
                                String p = data.toLowerCase(Locale.ROOT);
                                boolean hasVidExt = p.endsWith(".mp4") || p.endsWith(".mkv") || p.endsWith(".avi")
                                        || p.endsWith(".mov") || p.endsWith(".wmv") || p.endsWith(".webm")
                                        || p.endsWith(".ts") || p.endsWith(".m4v") || p.endsWith(".iso");
                                if (hasVidExt && !p.contains("#season")) {
                                    unscraped.add(new UnscrapedFile(fileId, data, size));
                                }
                            }
                        }
                    }
                }

                if (unscraped.isEmpty()) {
                    Log.i(TAG, "scanAndScrapeServerMedia: No unscraped files found for server " + serverId);
                    return;
                }

                Log.i(TAG, "scanAndScrapeServerMedia: Found " + unscraped.size() + " unscraped file(s) for server "
                        + serverId);
                String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);

                for (UnscrapedFile item : unscraped) {
                    processUnscrapedFile(serverId, cleanBase, item, tmdbKey);
                }
            } catch (Throwable t) {
                Log.e(TAG, "Error in scanAndScrapeServerMedia for server " + serverId, t);
            }
        });
    }

    @Nullable
    public Map<String, Object> getCatalogDocSync(@NonNull String docKey) {
        Object cached = mCatalogCache.get(docKey);
        if (cached instanceof Map) {
            return (Map<String, Object>) cached;
        }
        return null;
    }

    public boolean resolveOrSaveCatalogDirect(@NonNull Uri fileUri, @NonNull SearchInfo searchInfo, long videoId) {
        try {
            String p = fileUri.toString().toLowerCase(Locale.ROOT);
            boolean hasVidExt = p.endsWith(".mp4") || p.endsWith(".mkv") || p.endsWith(".avi")
                    || p.endsWith(".mov") || p.endsWith(".wmv") || p.endsWith(".webm")
                    || p.endsWith(".ts") || p.endsWith(".m4v") || p.endsWith(".iso");
            if (!hasVidExt || p.contains("#season")) {
                Log.d(TAG, "resolveOrSaveCatalogDirect: ignoring non-video or season URI: " + fileUri);
                return false;
            }
            ensureAuthForCatalog();

            boolean isTvShow = searchInfo.isTvShow();
            String title = null;
            Integer year = null;
            int season = 1;
            int episode = 1;

            if (isTvShow && searchInfo instanceof TvShowSearchInfo) {
                TvShowSearchInfo tvInfo = (TvShowSearchInfo) searchInfo;
                title = tvInfo.getShowName();
                season = tvInfo.getSeason();
                episode = tvInfo.getEpisode();
                String yrStr = tvInfo.getFirstAiredYear();
                if (yrStr != null && !yrStr.isEmpty()) {
                    try {
                        year = Integer.parseInt(yrStr);
                    } catch (Exception ignored) {
                    }
                }
            } else if (!isTvShow && searchInfo instanceof MovieSearchInfo) {
                MovieSearchInfo mInfo = (MovieSearchInfo) searchInfo;
                title = mInfo.getName();
                String yrStr = mInfo.getYear();
                if (yrStr != null && !yrStr.isEmpty()) {
                    try {
                        year = Integer.parseInt(yrStr);
                    } catch (Exception ignored) {
                    }
                }
            }
            if (title == null || title.trim().isEmpty()) {
                title = searchInfo.getSearchSuggestion();
            }
            if (title == null || title.trim().isEmpty()) {
                title = fileUri.getLastPathSegment();
            }

            if (title == null || title.trim().isEmpty()) {
                Log.w(TAG, "resolveOrSaveCatalogDirect: title is empty for " + fileUri);
                return false;
            }

            String tmdbKey = TmdbCatalogClient.getTmdbApiKey(mContext);
            Long tmdbId = isTvShow ? TmdbCatalogClient.searchShow(title, year, tmdbKey)
                    : TmdbCatalogClient.searchMovie(title, year, tmdbKey);

            if (tmdbId == null || tmdbId <= 0) {
                if (isTvShow) {
                    Long altId = TmdbCatalogClient.searchMovie(title, year, tmdbKey);
                    if (altId != null && altId > 0) {
                        tmdbId = altId;
                        isTvShow = false;
                    }
                } else {
                    Long altId = TmdbCatalogClient.searchShow(title, year, tmdbKey);
                    if (altId != null && altId > 0) {
                        tmdbId = altId;
                        isTvShow = true;
                    }
                }
            }

            if (tmdbId == null || tmdbId <= 0) {
                Log.w(TAG, "resolveOrSaveCatalogDirect: TMDb ID not found for " + title + " (" + fileUri + ")");
                return false;
            }

            String docKey = (isTvShow ? "tv_" : "movie_") + tmdbId;

            // Step 1: Resolve metadata directly via Memory Cache or TMDb (Zero Firebase
            // Quota consumption)
            long durationMs = 0;
            String resolvedTitle = title;
            Object memCached = mCatalogCache.get(docKey);

            if (memCached instanceof CatalogMovie) {
                CatalogMovie movie = (CatalogMovie) memCached;
                saveMovieToDb(movie, videoId);
                durationMs = movie.durationMs;
                if (movie.name != null && !movie.name.isEmpty())
                    resolvedTitle = movie.name;
            } else if (memCached instanceof CatalogShow) {
                CatalogShow show = (CatalogShow) memCached;
                saveEpisodeToDb(show, season, episode, videoId);
                CatalogEpisode ep = show.findEpisode(season, episode);
                if (ep != null) {
                    durationMs = ep.durationMs;
                    if (ep.name != null && !ep.name.isEmpty())
                        resolvedTitle = ep.name;
                }
            } else {
                Map<String, Object> catalogDoc = null;
                if (memCached instanceof Map) {
                    catalogDoc = (Map<String, Object>) memCached;
                }
                if (catalogDoc == null) {
                    Log.i(TAG, "Fetching catalog doc " + docKey + " directly from TMDb...");
                    catalogDoc = isTvShow ? TmdbCatalogClient.fetchShowCatalogDoc(tmdbId, tmdbKey)
                            : TmdbCatalogClient.fetchMovieCatalogDoc(tmdbId, tmdbKey);
                }

                if (catalogDoc == null) {
                    Log.w(TAG, "No catalog metadata available for " + docKey);
                    return false;
                }

                // Step 2: Hydrate local SQLite
                if (isTvShow) {
                    CatalogShow show = CatalogShow.fromMap(catalogDoc);
                    mCatalogCache.put(docKey, show);
                    saveEpisodeToDb(show, season, episode, videoId);
                    CatalogEpisode ep = show.findEpisode(season, episode);
                    if (ep != null) {
                        durationMs = ep.durationMs;
                        if (ep.name != null && !ep.name.isEmpty())
                            resolvedTitle = ep.name;
                    }
                } else {
                    CatalogMovie movie = CatalogMovie.fromMap(catalogDoc);
                    mCatalogCache.put(docKey, movie);
                    saveMovieToDb(movie, videoId);
                    durationMs = movie.durationMs;
                    if (movie.name != null && !movie.name.isEmpty())
                        resolvedTitle = movie.name;
                }
            }

            // Step 3: ONLY write file record to Firestore if file belongs to a confirmed
            // claimed server
            String uriStr = fileUri.toString();
            if (uriStr.contains("/external/video/media/") || uriStr.startsWith("content://")) {
                return true;
            }
            for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
                String serverId = entry.getKey();
                String baseUri = entry.getValue();
                if (uriStr.startsWith(baseUri)) {
                    if (isServerClaimed(serverId)) {
                        String relPath = uriStr.substring(baseUri.length());
                        if (!relPath.startsWith("/"))
                            relPath = "/" + relPath;
                        if (relPath.startsWith("/webdav/family_ott/")) {
                            relPath = relPath.substring("/webdav/family_ott".length());
                        }
                        String fileDocId = generateFileId(relPath);

                        Map<String, Object> fileWrite = new HashMap<>();
                        fileWrite.put("fileId", fileDocId);
                        fileWrite.put("relativePath", relPath);
                        fileWrite.put("displayName", resolvedTitle);
                        fileWrite.put("title", resolvedTitle);
                        fileWrite.put("type", isTvShow ? "episode" : "movie");
                        if (durationMs > 0)
                            fileWrite.put("durationMs", durationMs);
                        fileWrite.put("updatedAt", System.currentTimeMillis());
                        if (isTvShow) {
                            fileWrite.put("showOnlineId", tmdbId);
                            fileWrite.put("episodeSeason", season);
                            fileWrite.put("episodeNumber", episode);
                            fileWrite.put("movieOnlineId", com.google.firebase.firestore.FieldValue.delete());
                        } else {
                            fileWrite.put("movieOnlineId", tmdbId);
                            fileWrite.put("showOnlineId", com.google.firebase.firestore.FieldValue.delete());
                            fileWrite.put("episodeSeason", com.google.firebase.firestore.FieldValue.delete());
                            fileWrite.put("episodeNumber", com.google.firebase.firestore.FieldValue.delete());
                        }

                        mFirestore.collection("servers").document(serverId)
                                .collection("files").document(fileDocId)
                                .set(fileWrite, SetOptions.merge())
                                .addOnSuccessListener(
                                        v -> Log.i(TAG, "Pushed file record to claimed server: " + fileDocId))
                                .addOnFailureListener(e -> Log.w(TAG,
                                        "Failed pushing file record to claimed server: " + e.getMessage()));

                        mUriToFileIdMap.put(uriStr, fileDocId);
                        mFileIdToUriMap.put(fileDocId, uriStr);
                    } else {
                        Log.d(TAG, "Server " + serverId + " is unclaimed. Not writing /servers doc.");
                    }
                    break;
                }
            }

            return true;
        } catch (Throwable t) {
            Log.e(TAG, "Error in resolveOrSaveCatalogDirect for " + fileUri, t);
            return false;
        }
    }

    public boolean rescrapeSingleVideo(@NonNull Uri fileUri, long videoId) {
        try {
            Log.i(TAG, "rescrapeSingleVideo: uri=" + fileUri + " videoId=" + videoId);
            ContentResolver cr = mContext.getContentResolver();
            String uriLower = fileUri.toString().toLowerCase(Locale.ROOT);
            boolean isSyntheticStub = uriLower.contains("#season") || uriLower.contains("/season_");

            long oldShowId = -1, oldShowOnlineId = -1, oldMovieId = -1, oldMovieOnlineId = -1;
            if (videoId > 0) {
                try (Cursor c = cr.query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] {
                                VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID,
                                VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID,
                                VideoStore.Video.VideoColumns.SCRAPER_MOVIE_ID,
                                VideoStore.Video.VideoColumns.SCRAPER_M_ONLINE_ID
                        },
                        VideoStore.Video.VideoColumns._ID + " = ?",
                        new String[] { String.valueOf(videoId) }, null)) {
                    if (c != null && c.moveToFirst()) {
                        oldShowId = c.isNull(0) ? -1 : c.getLong(0);
                        oldShowOnlineId = c.isNull(1) ? -1 : c.getLong(1);
                        oldMovieId = c.isNull(2) ? -1 : c.getLong(2);
                        oldMovieOnlineId = c.isNull(3) ? -1 : c.getLong(3);
                    }
                } catch (Throwable ignored) {
                }

                try {
                    cr.delete(ScraperStore.Movie.URI.BASE, ScraperStore.Movie.VIDEO_ID + " = ?",
                            new String[] { String.valueOf(videoId) });
                    cr.delete(ScraperStore.Episode.URI.BASE, ScraperStore.Episode.VIDEO_ID + " = ?",
                            new String[] { String.valueOf(videoId) });
                } catch (Throwable ignored) {
                }
            }

            if (isSyntheticStub) {
                // Never delete a lazy-loaded show's stub blindly inside rescrapeSingleVideo
                return false;
            }

            SearchInfo searchInfo = SearchPreprocessor.instance().parseFileBased(fileUri, null);
            if (searchInfo == null) {
                Log.w(TAG, "rescrapeSingleVideo: SearchPreprocessor returned null for " + fileUri);
                return false;
            }
            boolean ok = resolveOrSaveCatalogDirect(fileUri, searchInfo, videoId);
            Log.i(TAG, "rescrapeSingleVideo: result=" + ok + " isTv=" + searchInfo.isTvShow() + " for " + fileUri);
            if (ok) {
                long newShowId = -1, newShowOnlineId = -1, newMovieId = -1, newMovieOnlineId = -1;
                if (videoId > 0) {
                    try (Cursor c = cr.query(
                            VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                            new String[] {
                                    VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID,
                                    VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID,
                                    VideoStore.Video.VideoColumns.SCRAPER_MOVIE_ID,
                                    VideoStore.Video.VideoColumns.SCRAPER_M_ONLINE_ID
                            },
                            VideoStore.Video.VideoColumns._ID + " = ?",
                            new String[] { String.valueOf(videoId) }, null)) {
                        if (c != null && c.moveToFirst()) {
                            newShowId = c.isNull(0) ? -1 : c.getLong(0);
                            newShowOnlineId = c.isNull(1) ? -1 : c.getLong(1);
                            newMovieId = c.isNull(2) ? -1 : c.getLong(2);
                            newMovieOnlineId = c.isNull(3) ? -1 : c.getLong(3);
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if ((oldShowId > 0 && oldShowId != newShowId)
                        || (oldShowOnlineId > 0 && oldShowOnlineId != newShowOnlineId)) {
                    cleanupShowStubsIfOrphaned(cr, fileUri, oldShowId, oldShowOnlineId);
                }
                if (oldMovieId > 0 && oldMovieId != newMovieId) {
                    cleanupMovieIfOrphaned(cr, oldMovieId);
                }
                scheduleContentResolverNotify();
            }
            return ok;
        } catch (Throwable t) {
            Log.e(TAG, "Error rescrapeSingleVideo for " + fileUri, t);
            return false;
        }
    }

    private void cleanupShowStubsIfOrphaned(ContentResolver cr, Uri referenceFileUri, long oldShowId,
            long oldShowOnlineId) {
        if (oldShowId <= 0 && oldShowOnlineId <= 0)
            return;
        try {
            // Check if any real (non-stub) video files still belong to oldShowId /
            // oldShowOnlineId
            int realCount = 0;
            String sel = (oldShowId > 0 && oldShowOnlineId > 0)
                    ? "(" + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " = ? OR "
                            + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ?)"
                    : (oldShowId > 0 ? VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " = ?"
                            : VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ?");
            String[] args = (oldShowId > 0 && oldShowOnlineId > 0)
                    ? new String[] { String.valueOf(oldShowId), String.valueOf(oldShowOnlineId) }
                    : new String[] { String.valueOf(oldShowId > 0 ? oldShowId : oldShowOnlineId) };

            List<Long> stubIds = new ArrayList<>();
            try (Cursor c = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.Video.VideoColumns._ID, VideoStore.MediaColumns.DATA },
                    sel, args, null)) {
                if (c != null) {
                    while (c.moveToNext()) {
                        long id = c.getLong(0);
                        String data = c.getString(1);
                        String low = data != null ? data.toLowerCase(Locale.ROOT) : "";
                        if (low.contains("#season") || low.contains("/season_")) {
                            stubIds.add(id);
                        } else {
                            realCount++;
                        }
                    }
                }
            }
            if (realCount == 0) {
                Uri rawFilesUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/files");
                for (long sid : stubIds) {
                    try {
                        cr.delete(ScraperStore.Episode.URI.BASE, ScraperStore.Episode.VIDEO_ID + " = ?",
                                new String[] { String.valueOf(sid) });
                        cr.delete(rawFilesUri, VideoStore.Files.FileColumns._ID + " = ?",
                                new String[] { String.valueOf(sid) });
                    } catch (Throwable ignored) {
                    }
                }
                if (oldShowId > 0) {
                    try {
                        cr.delete(ScraperStore.Episode.URI.BASE, ScraperStore.Episode.SHOW + " = ?",
                                new String[] { String.valueOf(oldShowId) });
                        cr.delete(ScraperStore.Show.URI.BASE, ScraperStore.Show.ID + " = ?",
                                new String[] { String.valueOf(oldShowId) });
                    } catch (Throwable ignored) {
                    }
                }
                if (oldShowOnlineId > 0 && referenceFileUri != null && mFirestore != null) {
                    String uriStr = referenceFileUri.toString();
                    for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
                        String serverId = entry.getKey();
                        String baseUri = entry.getValue();
                        if (uriStr.startsWith(baseUri) && isServerClaimed(serverId)) {
                            mFirestore.collection("servers").document(serverId)
                                    .collection("files").document("show_" + oldShowOnlineId)
                                    .delete()
                                    .addOnSuccessListener(v -> Log.i(TAG,
                                            "Deleted stale show_" + oldShowOnlineId + " from Firestore"))
                                    .addOnFailureListener(e -> Log.w(TAG,
                                            "Failed deleting stale show_" + oldShowOnlineId + ": " + e.getMessage()));
                            break;
                        }
                    }
                }
                Log.i(TAG, "Cleaned up orphaned showId=" + oldShowId + " onlineId=" + oldShowOnlineId + " stubs="
                        + stubIds.size());
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error in cleanupShowStubsIfOrphaned", t);
        }
    }

    private void cleanupMovieIfOrphaned(ContentResolver cr, long oldMovieId) {
        if (oldMovieId <= 0)
            return;
        try {
            int count = 0;
            try (Cursor c = cr.query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.Video.VideoColumns._ID },
                    VideoStore.Video.VideoColumns.SCRAPER_MOVIE_ID + " = ?",
                    new String[] { String.valueOf(oldMovieId) }, null)) {
                if (c != null)
                    count = c.getCount();
            }
            if (count == 0) {
                cr.delete(ScraperStore.Movie.URI.BASE, ScraperStore.Movie.ID + " = ?",
                        new String[] { String.valueOf(oldMovieId) });
                Log.i(TAG, "Cleaned up orphaned movieId=" + oldMovieId);
            }
        } catch (Throwable ignored) {
        }
    }

    public int rescrapeShow(long showId) {
        return rescrapeShow(showId, -1L);
    }

    public int rescrapeShow(long showId, long onlineId) {
        if (showId <= 0 && onlineId <= 0)
            return 0;
        int count = 0;
        List<UnscrapedFile> targets = new ArrayList<>();
        String sel;
        String[] args;
        if (showId > 0 && onlineId > 0) {
            sel = VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " = ? OR "
                    + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ?";
            args = new String[] { String.valueOf(showId), String.valueOf(onlineId) };
        } else if (showId > 0) {
            sel = VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " = ?";
            args = new String[] { String.valueOf(showId) };
        } else {
            sel = VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ?";
            args = new String[] { String.valueOf(onlineId) };
        }
        try (Cursor c = mContext.getContentResolver().query(
                VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                new String[] { VideoStore.Video.VideoColumns._ID, VideoStore.MediaColumns.DATA },
                sel, args, null)) {
            if (c != null) {
                while (c.moveToNext()) {
                    long vid = c.getLong(0);
                    String data = c.getString(1);
                    if (data != null && !data.isEmpty()) {
                        targets.add(new UnscrapedFile(vid, data, 0));
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error querying episodes for rescrapeShow " + showId, t);
        }
        Log.i(TAG, "rescrapeShow: showId=" + showId + " onlineId=" + onlineId + " found=" + targets.size());
        boolean anyRealFile = false;
        Uri refUri = null;
        for (UnscrapedFile f : targets) {
            String low = f.fullUri.toLowerCase(Locale.ROOT);
            if (!low.contains("#season") && !low.contains("/season_")) {
                anyRealFile = true;
            }
            if (refUri == null)
                refUri = Uri.parse(f.fullUri);
            if (rescrapeSingleVideo(Uri.parse(f.fullUri), f.fileId)) {
                count++;
            }
        }
        // If only synthetic stubs existed locally (no real episodes in media.db), check
        // Firestore before cleaning up
        if (!anyRealFile && onlineId > 0 && refUri != null && mFirestore != null) {
            String uriStr = refUri.toString();
            for (Map.Entry<String, String> entry : mConfiguredServers.entrySet()) {
                String serverId = entry.getKey();
                String baseUri = entry.getValue();
                if (uriStr.startsWith(baseUri)) {
                    try {
                        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> qTask = mFirestore
                                .collection("servers").document(serverId).collection("files")
                                .whereEqualTo("showOnlineId", onlineId)
                                .whereEqualTo("type", "episode")
                                .limit(1)
                                .get();
                        com.google.firebase.firestore.QuerySnapshot snap = com.google.android.gms.tasks.Tasks
                                .await(qTask, 8, java.util.concurrent.TimeUnit.SECONDS);
                        if (snap == null || snap.isEmpty()) {
                            cleanupShowStubsIfOrphaned(mContext.getContentResolver(), refUri, showId, onlineId);
                            scheduleContentResolverNotify();
                        }
                    } catch (Throwable ignored) {
                    }
                    break;
                }
            }
        }
        return count;
    }

    private void processUnscrapedFile(String serverId, String cleanBase, UnscrapedFile item, String tmdbKey) {
        try {
            Uri fileUri = Uri.parse(item.fullUri);
            String p = fileUri.toString().toLowerCase(Locale.ROOT);
            boolean hasVidExt = p.endsWith(".mp4") || p.endsWith(".mkv") || p.endsWith(".avi")
                    || p.endsWith(".mov") || p.endsWith(".wmv") || p.endsWith(".webm")
                    || p.endsWith(".ts") || p.endsWith(".m4v") || p.endsWith(".iso");
            if (!hasVidExt || p.contains("#season")) {
                return;
            }
            SearchInfo searchInfo = SearchPreprocessor.instance().parseFileBased(fileUri, null);
            if (searchInfo != null) {
                resolveOrSaveCatalogDirect(fileUri, searchInfo, item.fileId);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Error processing unscraped file " + item.fullUri, t);
        }
    }

    private static class UnscrapedFile {
        final long fileId;
        final String fullUri;
        final long size;

        UnscrapedFile(long fileId, String fullUri, long size) {
            this.fileId = fileId;
            this.fullUri = fullUri;
            this.size = size;
        }
    }

    /**
     * Checks if a given URI string represents an online source (WebDAV, SMB, FTP,
     * SFTP, UPnP, etc.),
     * explicitly excluding local storage paths (file://, content://, local
     * filesystem).
     */
    public static boolean isOnlineSourceUri(@Nullable String uriString) {
        if (TextUtils.isEmpty(uriString))
            return false;
        if (uriString.startsWith("/"))
            return false; // local filesystem path
        try {
            Uri uri = Uri.parse(uriString);
            String scheme = uri.getScheme();
            if (scheme == null)
                return false;
            scheme = scheme.toLowerCase();
            if ("file".equals(scheme) || "content".equals(scheme))
                return false;
            return "webdav".equals(scheme) || "webdavs".equals(scheme) || "dav".equals(scheme) || "davs".equals(scheme)
                    || "smb".equals(scheme) || "ftp".equals(scheme) || "ftps".equals(scheme) || "sftp".equals(scheme)
                    || "upnp".equals(scheme) || "http".equals(scheme) || "https".equals(scheme);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Records that a server was joined purely via an invitation (as a member
     * streamer).
     */
    public void recordServerJoinedViaInvitation(@NonNull String serverId, @Nullable String baseUri) {
        try {
            SharedPreferences prefs = mContext.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE);
            Set<String> invitedServers = new HashSet<>(
                    prefs.getStringSet("invited_server_ids", Collections.emptySet()));
            invitedServers.add(serverId);
            SharedPreferences.Editor editor = prefs.edit().putStringSet("invited_server_ids", invitedServers);

            if (baseUri != null && !baseUri.isEmpty()) {
                Set<String> invitedUris = new HashSet<>(
                        prefs.getStringSet("invited_source_uris", Collections.emptySet()));
                invitedUris.add(baseUri);
                editor.putStringSet("invited_source_uris", invitedUris);
            }
            editor.apply();
        } catch (Throwable t) {
            Log.w(TAG, "Error recording server joined via invitation", t);
        }
    }

    /**
     * Records that the user manually added an online source (e.g. WebDAV, SMB).
     */
    public void recordUserAddedOnlineSource(@NonNull String uriString) {
        if (!isOnlineSourceUri(uriString))
            return;
        try {
            String cleanUri = uriString.endsWith("/") ? uriString.substring(0, uriString.length() - 1) : uriString;
            SharedPreferences prefs = mContext.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE);
            Set<String> sources = new HashSet<>(
                    prefs.getStringSet("user_added_online_sources", Collections.emptySet()));
            sources.add(cleanUri);
            prefs.edit().putStringSet("user_added_online_sources", sources).apply();
        } catch (Throwable t) {
            Log.w(TAG, "Error recording user added online source", t);
        }
    }

    /**
     * Removes an online source from user-added records when deleted by user.
     */
    public void removeUserAddedOnlineSource(@Nullable String uriString) {
        if (uriString == null)
            return;
        try {
            SharedPreferences prefs = mContext.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE);
            Set<String> sources = prefs.getStringSet("user_added_online_sources", null);
            if (sources != null && sources.contains(uriString)) {
                Set<String> updated = new HashSet<>(sources);
                updated.remove(uriString);
                prefs.edit().putStringSet("user_added_online_sources", updated).apply();
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error removing user added online source", t);
        }
    }

    /**
     * Returns true if the current user added/owns this online source and can edit
     * its details.
     * Returns false for local storage paths and for sources joined purely via
     * member invitation.
     */
    public boolean canEditSource(@Nullable String serverId, @Nullable String uriString) {
        if (!isOnlineSourceUri(uriString)) {
            return false;
        }
        try {
            String cleanUri = uriString.endsWith("/") ? uriString.substring(0, uriString.length() - 1) : uriString;
            SharedPreferences prefs = mContext.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE);
            Set<String> userAdded = prefs.getStringSet("user_added_online_sources", Collections.emptySet());
            Set<String> invitedUris = prefs.getStringSet("invited_source_uris", Collections.emptySet());
            Set<String> invitedServers = prefs.getStringSet("invited_server_ids", Collections.emptySet());

            if (userAdded != null && (userAdded.contains(cleanUri) || userAdded.contains(cleanUri + "/"))) {
                return true;
            }
            if (!TextUtils.isEmpty(serverId) && invitedServers != null && invitedServers.contains(serverId)) {
                return false;
            }
            if (invitedUris != null && (invitedUris.contains(cleanUri) || invitedUris.contains(cleanUri + "/"))) {
                return false;
            }
            return true;
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * Updates an existing source's URI, credentials, and (if logged in) its cloud
     * /servers/{serverId}
     * record while preserving the existing serverId so invited members receive the
     * updated details.
     */
    public void updateSourceDetails(@Nullable String existingServerId, @NonNull String oldUri,
            @NonNull String newUri, @Nullable String username, @Nullable String password,
            @Nullable String serverName) {
        String cleanOld = oldUri.endsWith("/") ? oldUri.substring(0, oldUri.length() - 1) : oldUri;
        String cleanNew = newUri.endsWith("/") ? newUri.substring(0, newUri.length() - 1) : newUri;
        String sid = !TextUtils.isEmpty(existingServerId) ? existingServerId : getServerIdForShortcut(cleanNew);

        if (!cleanOld.equals(cleanNew)) {
            removeUserAddedOnlineSource(cleanOld);
        }
        recordUserAddedOnlineSource(cleanNew);
        com.archos.mediacenter.video.info.VideoInfoCommonClass.invalidateStreamAuthCache();
        if (!TextUtils.isEmpty(username)) {
            saveStreamingCredentials(mContext, cleanNew, username, password != null ? password : "");
        }

        if (!TextUtils.isEmpty(sid)) {
            mConfiguredServers.put(sid, cleanNew);
            if (getRealCurrentUser() != null) {
                saveServerToUserCloud(sid, cleanNew, username != null ? username : "",
                        password != null ? password : "", serverName);
            }
        }

        if (!cleanOld.equals(cleanNew)) {
            mExecutor.execute(() -> {
                try {
                    ContentResolver cr = mContext.getContentResolver();
                    String[] tables = { "raw/files", "raw/files_scanned", "raw/files_import" };
                    for (String tbl : tables) {
                        Uri tableUri = Uri.parse("content://" + VideoStore.AUTHORITY + "/" + tbl);
                        List<Long> ids = new ArrayList<>();
                        List<String> newPaths = new ArrayList<>();
                        try (Cursor c = cr.query(tableUri,
                                new String[] { VideoStore.Files.FileColumns._ID, VideoStore.MediaColumns.DATA },
                                VideoStore.MediaColumns.DATA + " LIKE ?",
                                new String[] { cleanOld + "/%" }, null)) {
                            if (c != null) {
                                while (c.moveToNext()) {
                                    long rowId = c.getLong(0);
                                    String data = c.getString(1);
                                    if (data != null && data.startsWith(cleanOld)) {
                                        ids.add(rowId);
                                        newPaths.add(cleanNew + data.substring(cleanOld.length()));
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        for (int i = 0; i < ids.size(); i++) {
                            ContentValues cv = new ContentValues();
                            cv.put(VideoStore.MediaColumns.DATA, newPaths.get(i));
                            try {
                                cr.update(tableUri, cv, VideoStore.Files.FileColumns._ID + " = ?",
                                        new String[] { String.valueOf(ids.get(i)) });
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                    scheduleContentResolverNotify();
                } catch (Throwable t) {
                    Log.w(TAG, "Error migrating local paths after source edit", t);
                }
            });
        }

        if (!TextUtils.isEmpty(sid)) {
            stopServerSync(sid);
            startServerSync(sid, cleanNew);
        }
    }

    /**
     * Determines whether the user has added any online source (excluding local
     * storage).
     * If the user only has local storage, or only runs by invitation, this returns
     * false.
     */
    public boolean hasUserAddedOnlineSource() {
        try {
            SharedPreferences prefs = mContext.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE);
            Set<String> userAdded = prefs.getStringSet("user_added_online_sources", Collections.emptySet());
            Set<String> invitedUris = prefs.getStringSet("invited_source_uris", Collections.emptySet());
            Set<String> invitedServers = prefs.getStringSet("invited_server_ids", Collections.emptySet());

            // 1. Check userAdded set first
            if (userAdded != null && !userAdded.isEmpty()) {
                for (String uri : userAdded) {
                    if (isOnlineSourceUri(uri) && (invitedUris == null || !invitedUris.contains(uri))) {
                        return true;
                    }
                }
            }

            // 2. Check local database shortcuts (ShortcutDbAdapter.VIDEO)
            Cursor cursor = null;
            try {
                cursor = ShortcutDbAdapter.VIDEO.queryAllShortcuts(mContext);
                if (cursor != null) {
                    int pathIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_PATH);
                    while (cursor.moveToNext() && pathIdx != -1) {
                        String path = cursor.getString(pathIdx);
                        if (isOnlineSourceUri(path)) {
                            String sId = getServerIdForShortcut(path);
                            boolean isInvited = (invitedUris != null && invitedUris.contains(path))
                                    || (sId != null && invitedServers != null && invitedServers.contains(sId));
                            if (!isInvited) {
                                return true;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (cursor != null)
                    cursor.close();
            }

            // 3. Check NetworkCredentialsDatabase
            try {
                List<com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.Credential> creds = com.archos.filecorelibrary.samba.NetworkCredentialsDatabase
                        .getInstance().getAllPersistentCredentials();
                if (creds != null) {
                    for (com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.Credential c : creds) {
                        String uri = c.getUriString();
                        if (isOnlineSourceUri(uri)) {
                            String sId = getServerIdForShortcut(uri);
                            boolean isInvited = (invitedUris != null && invitedUris.contains(uri))
                                    || (sId != null && invitedServers != null && invitedServers.contains(sId));
                            if (!isInvited) {
                                return true;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error checking hasUserAddedOnlineSource", t);
        }

        return false;
    }
}
