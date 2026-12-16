package com.archos.mediacenter.video.browser.download;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import com.archos.filecorelibrary.FileUtils;
import com.archos.mediacenter.video.browser.adapters.object.Collection;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.utils.MiniseriesHelper;
import com.archos.mediaprovider.video.VideoStore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

public class LucentDownloadManager {
    private static final Logger log = LoggerFactory.getLogger(LucentDownloadManager.class);
    private static volatile LucentDownloadManager sInstance;

    public interface DownloadListener {
        void onDownloadProgress(LucentDownloadTask task);
        void onDownloadStatusChanged(LucentDownloadTask task);
        void onDownloadCompleted(LucentDownloadTask task);
        void onDownloadFailed(LucentDownloadTask task, String error);
        default void onDownloadsChanged() {}
    }

    private final ConcurrentLinkedQueue<LucentDownloadTask> mQueue = new ConcurrentLinkedQueue<>();
    private final Map<String, LucentDownloadTask> mAllTasks = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<DownloadListener> mListeners = new CopyOnWriteArrayList<>();
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());

    private LucentDownloadManager() {}

    public static LucentDownloadManager getInstance() {
        if (sInstance == null) {
            synchronized (LucentDownloadManager.class) {
                if (sInstance == null) {
                    sInstance = new LucentDownloadManager();
                }
            }
        }
        return sInstance;
    }

    public static class DownloadedMeta {
        public String title;
        public String groupTitle;
        public String posterUri;
        public long durationMs;
        public int year;
        public float rating;
        public String plot;
        public int season;
        public int episode;
        public boolean isMovie;
        public long originalVideoId;
    }

    public static void saveDownloadedMetadata(Context context, String targetFilePath, DownloadedMeta meta) {
        if (context == null || targetFilePath == null || meta == null) return;
        android.content.SharedPreferences sp = context.getSharedPreferences("lucent_downloads_metadata", Context.MODE_PRIVATE);
        String nameKey = new File(targetFilePath).getName();
        sp.edit()
                .putString(nameKey + "_title", meta.title)
                .putString(nameKey + "_groupTitle", meta.groupTitle)
                .putString(nameKey + "_posterUri", meta.posterUri)
                .putLong(nameKey + "_duration", meta.durationMs)
                .putInt(nameKey + "_year", meta.year)
                .putFloat(nameKey + "_rating", meta.rating)
                .putString(nameKey + "_plot", meta.plot)
                .putInt(nameKey + "_season", meta.season)
                .putInt(nameKey + "_episode", meta.episode)
                .putBoolean(nameKey + "_isMovie", meta.isMovie)
                .putLong(nameKey + "_origId", meta.originalVideoId)
                .apply();
    }

    public static DownloadedMeta getDownloadedMetadata(Context context, String filePath) {
        if (context == null || filePath == null) return null;
        android.content.SharedPreferences sp = context.getSharedPreferences("lucent_downloads_metadata", Context.MODE_PRIVATE);
        String nameKey = new File(filePath).getName();
        if (!sp.contains(nameKey + "_title") && !sp.contains(nameKey + "_posterUri")) {
            return null;
        }
        DownloadedMeta m = new DownloadedMeta();
        m.title = sp.getString(nameKey + "_title", null);
        m.groupTitle = sp.getString(nameKey + "_groupTitle", null);
        m.posterUri = sp.getString(nameKey + "_posterUri", null);
        m.durationMs = sp.getLong(nameKey + "_duration", 0);
        m.year = sp.getInt(nameKey + "_year", 0);
        m.rating = sp.getFloat(nameKey + "_rating", 0f);
        m.plot = sp.getString(nameKey + "_plot", null);
        m.season = sp.getInt(nameKey + "_season", 0);
        m.episode = sp.getInt(nameKey + "_episode", 0);
        m.isMovie = sp.getBoolean(nameKey + "_isMovie", true);
        m.originalVideoId = sp.getLong(nameKey + "_origId", -1);
        return m;
    }

    public static String sanitize(String name) {
        if (name == null || name.trim().isEmpty()) return "Unknown";
        return name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
    }

    public static File getBaseMovieFolder() {
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File lucent = new File(downloads, "Lucent/Movie");
        if (!lucent.exists()) {
            lucent.mkdirs();
        }
        return lucent;
    }

    public static File getBaseSeriesFolder() {
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File lucent = new File(downloads, "Lucent/Series");
        if (!lucent.exists()) {
            lucent.mkdirs();
        }
        return lucent;
    }

    /**
     * Folder structure:
     * If movie: Download/Lucent/Movie/Movie Name Folder/
     */
    public static File getFolderForMovie(String movieName) {
        File folder = new File(getBaseMovieFolder(), sanitize(movieName));
        if (!folder.exists()) folder.mkdirs();
        return folder;
    }

    /**
     * Folder structure:
     * If collection: Download/Lucent/Movie/Movie Collection Name Folder/
     */
    public static File getFolderForCollection(String collectionName) {
        File folder = new File(getBaseMovieFolder(), sanitize(collectionName));
        if (!folder.exists()) folder.mkdirs();
        return folder;
    }

    /**
     * Folder structure:
     * If series: Download/Lucent/Series/Series Name Folder/Season number/
     * If miniseries: Download/Lucent/Series/Mini Series Name Folder/
     */
    public static File getFolderForEpisode(String showName, int seasonNumber, boolean isMiniseries) {
        File showFolder = new File(getBaseSeriesFolder(), sanitize(showName));
        if (isMiniseries || seasonNumber <= 0) {
            if (!showFolder.exists()) showFolder.mkdirs();
            return showFolder;
        } else {
            File seasonFolder = new File(showFolder, "Season " + seasonNumber);
            if (!seasonFolder.exists()) seasonFolder.mkdirs();
            return seasonFolder;
        }
    }

    public static File getTargetFileForVideo(Video video) {
        return getTargetFileForVideo(null, video);
    }

    public static File getTargetFileForVideo(Context context, Video video) {
        if (video == null || video.getFileUri() == null) return null;
        Uri sourceUri = video.getFileUri();
        String filename = FileUtils.getName(sourceUri);
        if (filename == null || filename.trim().isEmpty()) {
            filename = sanitize(video.getName()) + ".mp4";
        }

        if (video instanceof Episode ep) {
            String showName = ep.getShowName() != null ? ep.getShowName() : ep.getName();
            boolean isMini = MiniseriesHelper.isMiniseries(ep.getOnlineId(), showName, null, null);
            File folder = getFolderForEpisode(showName, ep.getSeasonNumber(), isMini);
            return new File(folder, filename);
        }

        if (context != null && video.getId() > 0) {
            try (Cursor c = context.getContentResolver().query(
                    VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[]{
                            VideoStore.Video.VideoColumns.SCRAPER_VIDEO_ONLINE_ID,
                            VideoStore.Video.VideoColumns.SCRAPER_E_SEASON,
                            VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE,
                            VideoStore.Video.VideoColumns.SCRAPER_TITLE,
                            VideoStore.Video.VideoColumns.SCRAPER_S_NAME
                    },
                    VideoStore.Video.VideoColumns._ID + "=?",
                    new String[]{String.valueOf(video.getId())},
                    null)) {
                if (c != null && c.moveToFirst()) {
                    long onlineId = c.getLong(0);
                    int season = c.getInt(1);
                    int epNum = c.getInt(2);
                    String sTitle = c.getString(3);
                    String showNameCol = c.getString(4);
                    if (season > 0 || epNum > 0 || (showNameCol != null && !showNameCol.trim().isEmpty())) {
                        String showName = (showNameCol != null && !showNameCol.trim().isEmpty()) ? showNameCol : sTitle;
                        if (showName == null || showName.isEmpty()) showName = video.getName();
                        boolean isMini = MiniseriesHelper.isMiniseries(onlineId, showName, null, null);
                        File folder = getFolderForEpisode(showName, season, isMini);
                        return new File(folder, filename);
                    }
                }
            } catch (Throwable ignored) {}
        }

        File folder = getFolderForMovie(video.getName());
        return new File(folder, filename);
    }

    private final Set<String> mDownloadedFileNamesCache = java.util.Collections.synchronizedSet(new HashSet<>());
    private final Set<Long> mDownloadedVideoIdsCache = java.util.Collections.synchronizedSet(new HashSet<>());
    private final Set<String> mDownloadedEpKeysCache = java.util.Collections.synchronizedSet(new HashSet<>());
    private volatile long mLastDownloadScanTime = 0;

    public void refreshDownloadedCache(Context context) {
        mLastDownloadScanTime = System.currentTimeMillis();
        new Thread(() -> refreshDownloadedCacheSync(context), "DownloadCacheScan").start();
    }

    public synchronized void refreshDownloadedCacheSync(Context context) {
        mLastDownloadScanTime = System.currentTimeMillis();
        try {
            List<File> allFiles = getAllDownloadedFiles();
            Set<String> existingNames = new HashSet<>();
            Set<String> epKeys = new HashSet<>();
            for (File f : allFiles) {
                if (f != null && f.exists() && f.length() > 0 && !f.getName().endsWith(".download")) {
                    existingNames.add(f.getName().toLowerCase());
                }
            }

            Set<Long> validIds = new HashSet<>();
            if (context != null) {
                android.content.SharedPreferences sp = context.getSharedPreferences("lucent_downloads_metadata", Context.MODE_PRIVATE);
                Map<String, ?> all = sp.getAll();
                android.content.SharedPreferences.Editor editor = sp.edit();
                boolean needsCommit = false;

                for (Map.Entry<String, ?> entry : all.entrySet()) {
                    String key = entry.getKey();
                    if (key.endsWith("_origId")) {
                        String nameKey = key.substring(0, key.length() - "_origId".length());
                        if (existingNames.contains(nameKey.toLowerCase())) {
                            Object val = entry.getValue();
                            if (val instanceof Long) {
                                validIds.add((Long) val);
                            } else if (val instanceof Integer) {
                                validIds.add(((Integer) val).longValue());
                            }
                        } else {
                            // File was deleted from disk! Purge dead metadata
                            needsCommit = true;
                            editor.remove(nameKey + "_title")
                                  .remove(nameKey + "_groupTitle")
                                  .remove(nameKey + "_posterUri")
                                  .remove(nameKey + "_duration")
                                  .remove(nameKey + "_year")
                                  .remove(nameKey + "_rating")
                                  .remove(nameKey + "_plot")
                                  .remove(nameKey + "_season")
                                  .remove(nameKey + "_episode")
                                  .remove(nameKey + "_isMovie")
                                  .remove(nameKey + "_origId");
                        }
                    }
                }
                if (needsCommit) {
                    editor.apply();
                }

                for (File f : allFiles) {
                    if (f != null && f.exists() && f.length() > 0) {
                        DownloadedMeta meta = getDownloadedMetadata(context, f.getAbsolutePath());
                        if (meta != null && !meta.isMovie && meta.groupTitle != null) {
                            String k = sanitize(meta.groupTitle).toLowerCase() + "_s" + meta.season + "e" + meta.episode;
                            epKeys.add(k);
                        }
                    }
                }
            }

            mDownloadedFileNamesCache.clear();
            mDownloadedFileNamesCache.addAll(existingNames);
            mDownloadedVideoIdsCache.clear();
            mDownloadedVideoIdsCache.addAll(validIds);
            mDownloadedEpKeysCache.clear();
            mDownloadedEpKeysCache.addAll(epKeys);
        } catch (Throwable ignored) {}
    }

    public boolean removeDownloadedFile(Context context, File file) {
        if (file == null) return false;
        String fileName = file.getName();
        boolean deleted = false;
        if (file.exists()) {
            deleted = file.delete();
            cleanEmptyParents(file.getParentFile());
        }
        if (context != null) {
            android.content.SharedPreferences sp = context.getSharedPreferences("lucent_downloads_metadata", Context.MODE_PRIVATE);
            long origId = sp.getLong(fileName + "_origId", -1);
            if (origId > 0) {
                mDownloadedVideoIdsCache.remove(origId);
            }
            sp.edit()
                    .remove(fileName + "_title")
                    .remove(fileName + "_groupTitle")
                    .remove(fileName + "_posterUri")
                    .remove(fileName + "_duration")
                    .remove(fileName + "_year")
                    .remove(fileName + "_rating")
                    .remove(fileName + "_plot")
                    .remove(fileName + "_season")
                    .remove(fileName + "_episode")
                    .remove(fileName + "_isMovie")
                    .remove(fileName + "_origId")
                    .apply();
        }
        mDownloadedFileNamesCache.remove(fileName.toLowerCase());
        refreshDownloadedCacheSync(context);
        notifyDownloadsChanged();
        return deleted;
    }

    public boolean removeDownloadedVideo(Context context, Video video) {
        if (video == null) return false;
        boolean anyRemoved = false;
        if (video.getFileUri() != null && "file".equalsIgnoreCase(video.getFileUri().getScheme())) {
            File f = new File(video.getFileUri().getPath());
            if (removeDownloadedFile(context, f)) anyRemoved = true;
        }
        File targetFile = getTargetFileForVideo(context, video);
        if (targetFile != null && targetFile.exists()) {
            if (removeDownloadedFile(context, targetFile)) anyRemoved = true;
        }
        List<File> all = getAllDownloadedFiles();
        for (File f : all) {
            DownloadedMeta meta = getDownloadedMetadata(context, f.getAbsolutePath());
            if (meta != null && video.getId() > 0 && meta.originalVideoId == video.getId()) {
                if (removeDownloadedFile(context, f)) anyRemoved = true;
            } else if (video.getFileUri() != null) {
                String name = FileUtils.getName(video.getFileUri());
                if (name != null && name.equalsIgnoreCase(f.getName())) {
                    if (removeDownloadedFile(context, f)) anyRemoved = true;
                }
            }
        }
        if (video.getId() > 0) {
            mDownloadedVideoIdsCache.remove(video.getId());
        }
        refreshDownloadedCacheSync(context);
        notifyDownloadsChanged();
        return anyRemoved;
    }

    public boolean removeDownloadedTvshow(Context context, Tvshow tvshow) {
        if (tvshow == null) return false;
        File base = getBaseSeriesFolder();
        File showFolder = new File(base, sanitize(tvshow.getName()));
        boolean deleted = deleteRecursive(context, showFolder);
        refreshDownloadedCacheSync(context);
        notifyDownloadsChanged();
        return deleted;
    }

    public boolean removeDownloadedCollection(Context context, Collection coll) {
        if (coll == null) return false;
        File base = getBaseMovieFolder();
        File collFolder = new File(base, sanitize(coll.getName()));
        boolean deleted = deleteRecursive(context, collFolder);
        refreshDownloadedCacheSync(context);
        notifyDownloadsChanged();
        return deleted;
    }

    private static boolean deleteRecursive(Context context, File fileOrDir) {
        if (fileOrDir == null || !fileOrDir.exists()) return false;
        if (fileOrDir.isDirectory()) {
            File[] children = fileOrDir.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(context, child);
                }
            }
        } else {
            if (context != null) {
                String fileName = fileOrDir.getName();
                android.content.SharedPreferences sp = context.getSharedPreferences("lucent_downloads_metadata", Context.MODE_PRIVATE);
                sp.edit()
                        .remove(fileName + "_title")
                        .remove(fileName + "_groupTitle")
                        .remove(fileName + "_posterUri")
                        .remove(fileName + "_duration")
                        .remove(fileName + "_year")
                        .remove(fileName + "_rating")
                        .remove(fileName + "_plot")
                        .remove(fileName + "_season")
                        .remove(fileName + "_episode")
                        .remove(fileName + "_isMovie")
                        .remove(fileName + "_origId")
                        .apply();
            }
        }
        return fileOrDir.delete();
    }

    private static void cleanEmptyParents(File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File baseMovie = getBaseMovieFolder();
        File baseSeries = getBaseSeriesFolder();
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File baseLucent = new File(downloads, "Lucent");
        if (dir.equals(baseMovie) || dir.equals(baseSeries) || dir.equals(baseLucent) || dir.equals(downloads)) return;

        File[] files = dir.listFiles();
        if (files == null || files.length == 0) {
            File parent = dir.getParentFile();
            dir.delete();
            if (parent != null) {
                cleanEmptyParents(parent);
            }
        }
    }

    public void notifyDownloadsChanged() {
        mMainHandler.post(() -> {
            for (DownloadListener l : mListeners) {
                try {
                    l.onDownloadsChanged();
                } catch (Throwable ignored) {}
            }
        });
    }

    public boolean isDownloaded(Video video) {
        return isDownloaded(null, video);
    }

    public boolean isDownloaded(Context context, Video video) {
        if (video == null) return false;
        if (video.getFileUri() != null && "file".equalsIgnoreCase(video.getFileUri().getScheme())) {
            File f = new File(video.getFileUri().getPath());
            if (f.exists() && f.length() > 0) return true;
        }

        if (video.getId() > 0 && mDownloadedVideoIdsCache.contains(video.getId())) {
            return true;
        }

        String targetName = null;
        if (video.getFileUri() != null) {
            targetName = FileUtils.getName(video.getFileUri());
        }
        if (targetName == null || targetName.isEmpty()) {
            targetName = video.getFileNameWithExtension();
        }
        if (targetName != null && !targetName.isEmpty() && mDownloadedFileNamesCache.contains(targetName.toLowerCase())) {
            return true;
        }

        if (video instanceof Episode ep) {
            String show = ep.getShowName();
            int season = ep.getSeasonNumber();
            int episode = ep.getEpisodeNumber();
            if (show != null) {
                String epKey = sanitize(show).toLowerCase() + "_s" + season + "e" + episode;
                if (mDownloadedEpKeysCache.contains(epKey)) {
                    return true;
                }
            }
        }

        if (System.currentTimeMillis() - mLastDownloadScanTime > 30000) {
            refreshDownloadedCache(context);
        }

        return false;
    }

    private static boolean hasMediaFiles(File dir) {
        if (dir == null || !dir.exists()) return false;
        File[] files = dir.listFiles();
        if (files == null) return false;
        for (File f : files) {
            if (f.isFile() && f.length() > 0 && !f.getName().endsWith(".download")) return true;
            if (f.isDirectory() && hasMediaFiles(f)) return true;
        }
        return false;
    }

    public boolean isDownloaded(Tvshow tvshow) {
        if (tvshow == null) return false;
        File base = getBaseSeriesFolder();
        File showFolder = new File(base, sanitize(tvshow.getName()));
        if (!showFolder.exists() || !showFolder.isDirectory()) return false;
        return hasMediaFiles(showFolder);
    }

    public boolean isDownloaded(Collection coll) {
        if (coll == null) return false;
        File base = getBaseMovieFolder();
        File collFolder = new File(base, sanitize(coll.getName()));
        if (!collFolder.exists() || !collFolder.isDirectory()) return false;
        return hasMediaFiles(collFolder);
    }

    public boolean isDownloading(long videoId) {
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (t.videoId == videoId && (t.status == LucentDownloadTask.Status.QUEUED
                    || t.status == LucentDownloadTask.Status.CONNECTING
                    || t.status == LucentDownloadTask.Status.DOWNLOADING)) {
                return true;
            }
        }
        return false;
    }

    public int getDownloadProgress(long videoId) {
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (t.videoId == videoId) {
                return t.progressPercent;
            }
        }
        return 0;
    }

    public boolean isDownloadingShow(String showName) {
        if (showName == null) return false;
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (showName.equalsIgnoreCase(t.groupTitle) && (t.status == LucentDownloadTask.Status.QUEUED
                    || t.status == LucentDownloadTask.Status.CONNECTING
                    || t.status == LucentDownloadTask.Status.DOWNLOADING)) {
                return true;
            }
        }
        return false;
    }

    public int getShowProgress(String showName) {
        if (showName == null) return 0;
        long total = 0;
        long downloaded = 0;
        int count = 0;
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (showName.equalsIgnoreCase(t.groupTitle)) {
                count++;
                if (t.totalBytes > 0) {
                    total += t.totalBytes;
                    downloaded += t.downloadedBytes;
                } else if (t.status == LucentDownloadTask.Status.COMPLETED) {
                    total += 100;
                    downloaded += 100;
                }
            }
        }
        if (total > 0) {
            return (int) ((downloaded * 100) / total);
        }
        return count > 0 ? 5 : 0;
    }

    public boolean isDownloadingCollection(String collectionName) {
        if (collectionName == null) return false;
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (collectionName.equalsIgnoreCase(t.groupTitle) && (t.status == LucentDownloadTask.Status.QUEUED
                    || t.status == LucentDownloadTask.Status.CONNECTING
                    || t.status == LucentDownloadTask.Status.DOWNLOADING)) {
                return true;
            }
        }
        return false;
    }

    public int getCollectionProgress(String collectionName) {
        if (collectionName == null) return 0;
        long total = 0;
        long downloaded = 0;
        int count = 0;
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (collectionName.equalsIgnoreCase(t.groupTitle)) {
                count++;
                if (t.totalBytes > 0) {
                    total += t.totalBytes;
                    downloaded += t.downloadedBytes;
                } else if (t.status == LucentDownloadTask.Status.COMPLETED) {
                    total += 100;
                    downloaded += 100;
                }
            }
        }
        if (total > 0) {
            return (int) ((downloaded * 100) / total);
        }
        return count > 0 ? 5 : 0;
    }

    public void downloadVideo(Context context, Video video) {
        if (video == null || video.getFileUri() == null) return;
        File targetFile = getTargetFileForVideo(context, video);
        if (targetFile == null) return;

        String realFileName = null;
        if (video.getFileNameWithExtension() != null && !video.getFileNameWithExtension().trim().isEmpty()) {
            realFileName = video.getFileNameWithExtension();
        } else if (video.getFileUri() != null) {
            realFileName = FileUtils.getName(video.getFileUri());
        }
        if (realFileName == null || realFileName.trim().isEmpty()) {
            realFileName = (targetFile != null) ? targetFile.getName() : video.getName();
        }

        String title = realFileName;
        String groupTitle = null;
        boolean isMini = false;
        int seasonNum = 0;
        int epNum = 0;

        long initialSize = video.getSize();
        if (video instanceof Episode ep) {
            groupTitle = ep.getShowName();
            isMini = MiniseriesHelper.isMiniseries(ep.getOnlineId(), groupTitle, null, null);
            seasonNum = ep.getSeasonNumber();
            epNum = ep.getEpisodeNumber();
        } else if (context != null && video.getId() > 0) {
            try (Cursor c = context.getContentResolver().query(
                    VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[]{
                            VideoStore.Video.VideoColumns.SCRAPER_VIDEO_ONLINE_ID,
                            VideoStore.Video.VideoColumns.SCRAPER_E_SEASON,
                            VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE,
                            VideoStore.Video.VideoColumns.SCRAPER_TITLE,
                            VideoStore.Video.VideoColumns.SCRAPER_S_NAME,
                            VideoStore.MediaColumns.SIZE
                    },
                    VideoStore.Video.VideoColumns._ID + "=?",
                    new String[]{String.valueOf(video.getId())},
                    null)) {
                if (c != null && c.moveToFirst()) {
                    long onlineId = c.getLong(0);
                    int season = c.getInt(1);
                    int ep = c.getInt(2);
                    String sTitle = c.getString(3);
                    String showNameCol = c.getString(4);
                    long dbSize = c.getLong(5);
                    if (initialSize <= 0 && dbSize > 0) initialSize = dbSize;
                    boolean isEpisode = (season > 0 || ep > 0);
                    if (isEpisode) {
                        groupTitle = (showNameCol != null && !showNameCol.trim().isEmpty()) ? showNameCol : sTitle;
                        if (groupTitle == null || groupTitle.isEmpty()) groupTitle = video.getName();
                        seasonNum = season;
                        epNum = ep;
                        isMini = MiniseriesHelper.isMiniseries(onlineId, groupTitle, null, null);
                    } else {
                        groupTitle = null;
                    }
                }
            } catch (Throwable ignored) {}
        }

        Uri posterUri = video.getPosterUri();
        if (posterUri == null && video instanceof Episode ep) {
            posterUri = ep.getPictureUri();
        }
        if (posterUri == null && video.getId() > 0) {
            posterUri = com.archos.mediacenter.video.picasso.ThumbnailRequestHandler.buildUri(video.getId());
        }
        if (posterUri == null && video.getOnlineId() > 0 && context != null) {
            String hero = com.archos.mediacenter.video.utils.LucentArtworkCache.getHeroUrl(context, video.isMovie() ? "movie" : "show", video.getOnlineId(), true);
            if (hero != null && !hero.isEmpty()) {
                posterUri = Uri.parse(hero);
            }
        }
        long durationMs = video.getDurationMs();
        int year = (video instanceof Movie m) ? m.getYear() : (video.getYear() > 0 ? video.getYear() : 0);
        float rating = (video instanceof Movie m) ? m.getRating() : (video.getRating() > 0 ? video.getRating() : 0f);
        String plot = video.getDescriptionBody();

        DownloadedMeta meta = new DownloadedMeta();
        meta.title = realFileName;
        meta.groupTitle = groupTitle;
        meta.posterUri = (posterUri != null) ? posterUri.toString() : null;
        meta.durationMs = durationMs;
        meta.year = year;
        meta.rating = rating;
        meta.plot = plot;
        meta.season = seasonNum;
        meta.episode = epNum;
        meta.isMovie = !(video instanceof Episode);
        meta.originalVideoId = video.getId();
        saveDownloadedMetadata(context, targetFile.getAbsolutePath(), meta);

        LucentDownloadTask task = new LucentDownloadTask(
                "video_" + video.getId() + "_" + System.currentTimeMillis(),
                video.getId(),
                video.getFileUri(),
                targetFile,
                title,
                groupTitle,
                isMini,
                seasonNum,
                epNum,
                posterUri,
                durationMs,
                year,
                rating,
                plot
        );
        if (initialSize > 0) {
            task.totalBytes = initialSize;
        }

        enqueueTask(context, task);
    }

    public void downloadTvshow(Context context, Tvshow tvshow) {
        if (tvshow == null || context == null) return;
        new Thread(() -> {
            try {
                String showName = tvshow.getName();
                boolean isMini = tvshow.isMiniseries();
                long showId = tvshow.getTvshowId();
                long onlineId = tvshow.getOnlineId();

                String selection;
                String[] args;
                if (showId > 0 && onlineId > 0) {
                    selection = "(" + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " = ? OR "
                            + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ? OR "
                            + "_id IN (SELECT video_id FROM episode e JOIN show s ON e.show_episode=s._id WHERE s._id=?))"
                            + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/'"
                            + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%'"
                            + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
                    args = new String[]{Long.toString(showId), Long.toString(onlineId), Long.toString(showId)};
                } else if (showId > 0) {
                    selection = "(" + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " = ? OR "
                            + "_id IN (SELECT video_id FROM episode e JOIN show s ON e.show_episode=s._id WHERE s._id=?))"
                            + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/'"
                            + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%'"
                            + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
                    args = new String[]{Long.toString(showId), Long.toString(showId)};
                } else {
                    selection = VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ?"
                            + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/'"
                            + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%'"
                            + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
                    args = new String[]{Long.toString(onlineId)};
                }

                String order = VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " ASC, "
                        + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " ASC";

                List<LucentDownloadTask> tasksList = new ArrayList<>();
                try (Cursor c = context.getContentResolver().query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[]{VideoStore.Video.VideoColumns._ID, VideoStore.MediaColumns.DATA,
                                VideoStore.Video.VideoColumns.SCRAPER_E_SEASON,
                                VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE,
                                VideoStore.Video.VideoColumns.SCRAPER_TITLE,
                                VideoStore.MediaColumns.SIZE,
                                VideoStore.Video.VideoColumns.SCRAPER_COVER},
                        selection, args, order)) {

                    if (c != null && c.moveToFirst()) {
                        int idxId = c.getColumnIndex(VideoStore.Video.VideoColumns._ID);
                        int idxData = c.getColumnIndex(VideoStore.MediaColumns.DATA);
                        int idxSeason = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_SEASON);
                        int idxEpisode = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE);
                        int idxTitle = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_TITLE);
                        int idxSize = c.getColumnIndex(VideoStore.MediaColumns.SIZE);
                        int idxCover = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_COVER);

                        Uri showPoster = tvshow.getPosterUri();

                        do {
                            long id = c.getLong(idxId);
                            String path = c.getString(idxData);
                            int season = idxSeason >= 0 ? c.getInt(idxSeason) : 1;
                            int episode = idxEpisode >= 0 ? c.getInt(idxEpisode) : 1;
                            long epSize = idxSize >= 0 ? c.getLong(idxSize) : -1;
                            String epCover = idxCover >= 0 ? c.getString(idxCover) : null;

                            if (path != null) {
                                Uri uri = Uri.parse(path);
                                String realFileName = FileUtils.getName(uri);
                                if (realFileName == null || realFileName.trim().isEmpty()) {
                                    realFileName = showName + ".S" + String.format("%02d", season) + "E" + String.format("%02d", episode) + ".mp4";
                                }

                                File folder = getFolderForEpisode(showName, season, isMini);
                                File targetFile = new File(folder, realFileName);

                                if (targetFile.exists() && targetFile.length() > 0) {
                                    continue;
                                }
                                if (isDownloading(id)) {
                                    continue;
                                }

                                Uri epPoster = showPoster;
                                if (epCover != null && !epCover.isEmpty()) {
                                    epPoster = Uri.parse(epCover);
                                } else if (id > 0) {
                                    epPoster = com.archos.mediacenter.video.picasso.ThumbnailRequestHandler.buildUri(id);
                                }

                                DownloadedMeta meta = new DownloadedMeta();
                                meta.title = realFileName;
                                meta.groupTitle = showName;
                                meta.posterUri = (epPoster != null) ? epPoster.toString() : null;
                                meta.season = season;
                                meta.episode = episode;
                                meta.isMovie = false;
                                meta.originalVideoId = id;
                                saveDownloadedMetadata(context, targetFile.getAbsolutePath(), meta);

                                LucentDownloadTask task = new LucentDownloadTask(
                                        "ep_" + id + "_" + System.currentTimeMillis(),
                                        id,
                                        uri,
                                        targetFile,
                                        realFileName,
                                        showName,
                                        isMini,
                                        season,
                                        episode,
                                        epPoster,
                                        0,
                                        0,
                                        0f,
                                        null
                                );
                                if (epSize > 0) {
                                    task.totalBytes = epSize;
                                }
                                tasksList.add(task);
                            }
                        } while (c.moveToNext());
                    }
                }

                // Strictly sort in ascending season and episode order:
                // S01E01 -> S01E02 -> S01E03 ... -> S02E01 -> S02E02 ...
                Collections.sort(tasksList, (t1, t2) -> {
                    if (t1.seasonNumber != t2.seasonNumber) {
                        return Integer.compare(t1.seasonNumber, t2.seasonNumber);
                    }
                    return Integer.compare(t1.episodeNumber, t2.episodeNumber);
                });

                // Enqueue sequentially so they are queued in exact order
                long baseTime = System.currentTimeMillis();
                for (int i = 0; i < tasksList.size(); i++) {
                    LucentDownloadTask task = tasksList.get(i);
                    task.queueTime = baseTime + i;
                    enqueueTask(context, task);
                }
            } catch (Throwable t) {
                log.error("Error queueing show download: " + tvshow.getName(), t);
            }
        }).start();
    }

    public void downloadCollection(Context context, Collection coll) {
        if (coll == null || context == null) return;
        new Thread(() -> {
            try {
                String collName = coll.getName();
                long collId = coll.getCollectionId();

                String selection = "_id IN (SELECT video_id FROM movie m WHERE m.m_coll_id=?)";
                String[] args = new String[]{Long.toString(collId)};

                List<LucentDownloadTask> tasksList = new ArrayList<>();
                try (Cursor c = context.getContentResolver().query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[]{VideoStore.Video.VideoColumns._ID, VideoStore.MediaColumns.DATA,
                                VideoStore.Video.VideoColumns.SCRAPER_TITLE,
                                VideoStore.MediaColumns.SIZE,
                                VideoStore.Video.VideoColumns.SCRAPER_COVER},
                        selection, args, VideoStore.Video.VideoColumns.SCRAPER_M_YEAR + " ASC, " + VideoStore.Video.VideoColumns.SCRAPER_TITLE + " ASC")) {

                    if (c != null && c.moveToFirst()) {
                        int idxId = c.getColumnIndex(VideoStore.Video.VideoColumns._ID);
                        int idxData = c.getColumnIndex(VideoStore.MediaColumns.DATA);
                        int idxTitle = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_TITLE);
                        int idxSize = c.getColumnIndex(VideoStore.MediaColumns.SIZE);
                        int idxCover = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_COVER);

                        File collFolder = getFolderForCollection(collName);
                        Uri collPoster = coll.getPosterUri();

                        do {
                            long id = c.getLong(idxId);
                            String path = c.getString(idxData);
                            String title = idxTitle >= 0 ? c.getString(idxTitle) : "Movie";
                            long movSize = idxSize >= 0 ? c.getLong(idxSize) : -1;
                            String movCover = idxCover >= 0 ? c.getString(idxCover) : null;

                            if (path != null) {
                                Uri uri = Uri.parse(path);
                                String realFileName = FileUtils.getName(uri);
                                if (realFileName == null || realFileName.isEmpty()) {
                                    realFileName = sanitize(title) + ".mp4";
                                }

                                File targetFile = new File(collFolder, realFileName);
                                if (targetFile.exists() && targetFile.length() > 0) continue;
                                if (isDownloading(id)) continue;

                                Uri movPoster = collPoster;
                                if (movCover != null && !movCover.isEmpty()) {
                                    movPoster = Uri.parse(movCover);
                                } else if (id > 0) {
                                    movPoster = com.archos.mediacenter.video.picasso.ThumbnailRequestHandler.buildUri(id);
                                }

                                DownloadedMeta meta = new DownloadedMeta();
                                meta.title = realFileName;
                                meta.groupTitle = collName;
                                meta.posterUri = (movPoster != null) ? movPoster.toString() : null;
                                meta.isMovie = true;
                                meta.originalVideoId = id;
                                saveDownloadedMetadata(context, targetFile.getAbsolutePath(), meta);

                                LucentDownloadTask task = new LucentDownloadTask(
                                        "coll_mov_" + id + "_" + System.currentTimeMillis(),
                                        id,
                                        uri,
                                        targetFile,
                                        realFileName,
                                        collName,
                                        false,
                                        0,
                                        0,
                                        movPoster,
                                        0,
                                        0,
                                        0f,
                                        null
                                );
                                if (movSize > 0) {
                                    task.totalBytes = movSize;
                                }
                                tasksList.add(task);
                            }
                        } while (c.moveToNext());
                    }
                }

                long baseTime = System.currentTimeMillis();
                for (int i = 0; i < tasksList.size(); i++) {
                    LucentDownloadTask task = tasksList.get(i);
                    task.queueTime = baseTime + i;
                    enqueueTask(context, task);
                }
            } catch (Throwable t) {
                log.error("Error queueing collection download: " + coll.getName(), t);
            }
        }).start();
    }

    private synchronized void enqueueTask(Context context, LucentDownloadTask task) {
        mAllTasks.put(task.id, task);
        mQueue.add(task);
        notifyStatus(task);

        Intent intent = new Intent(context, LucentDownloadService.class);
        intent.setAction(LucentDownloadService.ACTION_START);
        context.startService(intent);
    }

    public LucentDownloadTask peekNextTask() {
        return mQueue.peek();
    }

    public LucentDownloadTask pollNextTask() {
        return mQueue.poll();
    }

    public void removeQueuedTask(String taskId) {
        for (LucentDownloadTask t : mQueue) {
            if (t.id.equals(taskId)) {
                mQueue.remove(t);
                t.status = LucentDownloadTask.Status.CANCELLED;
                notifyCancelled(t);
                break;
            }
        }
    }

    public void clearQueue() {
        for (LucentDownloadTask t : mQueue) {
            t.status = LucentDownloadTask.Status.CANCELLED;
            notifyCancelled(t);
        }
        mQueue.clear();
    }

    public List<LucentDownloadTask> getActiveTasks() {
        List<LucentDownloadTask> active = new ArrayList<>();
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (t.status == LucentDownloadTask.Status.QUEUED
                    || t.status == LucentDownloadTask.Status.CONNECTING
                    || t.status == LucentDownloadTask.Status.DOWNLOADING) {
                active.add(t);
            }
        }
        Collections.sort(active, (t1, t2) -> {
            boolean running1 = (t1.status == LucentDownloadTask.Status.DOWNLOADING || t1.status == LucentDownloadTask.Status.CONNECTING);
            boolean running2 = (t2.status == LucentDownloadTask.Status.DOWNLOADING || t2.status == LucentDownloadTask.Status.CONNECTING);
            if (running1 && !running2) return -1;
            if (!running1 && running2) return 1;

            if (t1.groupTitle != null && t2.groupTitle != null && t1.groupTitle.equalsIgnoreCase(t2.groupTitle)) {
                if (t1.seasonNumber != t2.seasonNumber) {
                    return Integer.compare(t1.seasonNumber, t2.seasonNumber);
                }
                if (t1.episodeNumber != t2.episodeNumber) {
                    return Integer.compare(t1.episodeNumber, t2.episodeNumber);
                }
            }
            return Long.compare(t1.queueTime, t2.queueTime);
        });
        return active;
    }

    public void cancelDownload(Context context, long videoId) {
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (t.videoId == videoId && (t.status == LucentDownloadTask.Status.QUEUED
                    || t.status == LucentDownloadTask.Status.CONNECTING
                    || t.status == LucentDownloadTask.Status.DOWNLOADING)) {
                cancelTask(context, t.id);
            }
        }
    }

    public void cancelTask(Context context, String taskId) {
        if (taskId == null) return;
        removeQueuedTask(taskId);
        LucentDownloadService service = LucentDownloadService.getInstance();
        if (service != null) {
            service.cancelTask(taskId);
        } else if (context != null) {
            Intent intent = new Intent(context, LucentDownloadService.class);
            intent.setAction(LucentDownloadService.ACTION_CANCEL_TASK);
            intent.putExtra(LucentDownloadService.EXTRA_TASK_ID, taskId);
            context.startService(intent);
        }
    }

    public void cancelShow(Context context, String showName) {
        if (showName == null) return;
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (showName.equalsIgnoreCase(t.groupTitle) && (t.status == LucentDownloadTask.Status.QUEUED
                    || t.status == LucentDownloadTask.Status.CONNECTING
                    || t.status == LucentDownloadTask.Status.DOWNLOADING)) {
                cancelTask(context, t.id);
            }
        }
    }

    public void cancelCollection(Context context, String collName) {
        if (collName == null) return;
        for (LucentDownloadTask t : mAllTasks.values()) {
            if (collName.equalsIgnoreCase(t.groupTitle) && (t.status == LucentDownloadTask.Status.QUEUED
                    || t.status == LucentDownloadTask.Status.CONNECTING
                    || t.status == LucentDownloadTask.Status.DOWNLOADING)) {
                cancelTask(context, t.id);
            }
        }
    }

    public void addListener(DownloadListener listener) {
        if (!mListeners.contains(listener)) {
            mListeners.add(listener);
        }
    }

    public void removeListener(DownloadListener listener) {
        mListeners.remove(listener);
    }

    void notifyProgress(LucentDownloadTask task) {
        mMainHandler.post(() -> {
            for (DownloadListener l : mListeners) {
                l.onDownloadProgress(task);
            }
        });
    }

    void notifyStatus(LucentDownloadTask task) {
        mMainHandler.post(() -> {
            for (DownloadListener l : mListeners) {
                l.onDownloadStatusChanged(task);
            }
        });
    }

    void notifyCompleted(LucentDownloadTask task) {
        mMainHandler.post(() -> {
            for (DownloadListener l : mListeners) {
                l.onDownloadCompleted(task);
            }
        });
    }

    void notifyCancelled(LucentDownloadTask task) {
        mMainHandler.post(() -> {
            for (DownloadListener l : mListeners) {
                l.onDownloadStatusChanged(task);
            }
        });
    }

    void notifyFailed(LucentDownloadTask task, String error) {
        mMainHandler.post(() -> {
            for (DownloadListener l : mListeners) {
                l.onDownloadFailed(task, error);
            }
        });
    }

    /**
     * Recursively retrieves all downloaded video files from Download/Lucent/Movie/ and Download/Lucent/Series/
     */
    public static List<File> getAllDownloadedFiles() {
        List<File> result = new ArrayList<>();
        scanDir(getBaseMovieFolder(), result);
        scanDir(getBaseSeriesFolder(), result);
        return result;
    }

    private static void scanDir(File dir, List<File> list) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                scanDir(f, list);
            } else if (f.isFile() && isVideoFile(f.getName()) && !f.getName().endsWith(".download")) {
                list.add(f);
            }
        }
    }

    private static boolean isVideoFile(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        return lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".avi")
                || lower.endsWith(".mov") || lower.endsWith(".webm") || lower.endsWith(".ts")
                || lower.endsWith(".m4v") || lower.endsWith(".wmv") || lower.endsWith(".flv");
    }
}
