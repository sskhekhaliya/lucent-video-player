package com.archos.mediacenter.video.browser.download;

import android.net.Uri;
import java.io.File;

public class LucentDownloadTask {
    public enum Status {
        QUEUED,
        CONNECTING,
        DOWNLOADING,
        COMPLETED,
        FAILED,
        CANCELLED
    }

    public final String id;
    public final long videoId;
    public final Uri sourceUri;
    public final File destFile;
    public final String title;
    public final String groupTitle;
    public final boolean isMiniseries;
    public final int seasonNumber;
    public final int episodeNumber;
    public final Uri posterUri;
    public final long durationMs;
    public final int year;
    public final float rating;
    public final String plot;

    public volatile Status status = Status.QUEUED;
    public volatile long totalBytes = -1;
    public volatile long downloadedBytes = 0;
    public volatile int progressPercent = 0;
    public volatile long speedBytesPerSec = 0;
    public volatile String errorMessage = null;
    public volatile long queueTime = System.currentTimeMillis();

    public LucentDownloadTask(String id, long videoId, Uri sourceUri, File destFile,
                              String title, String groupTitle, boolean isMiniseries,
                              int seasonNumber, int episodeNumber) {
        this(id, videoId, sourceUri, destFile, title, groupTitle, isMiniseries, seasonNumber, episodeNumber,
                null, 0, 0, 0f, null);
    }

    public LucentDownloadTask(String id, long videoId, Uri sourceUri, File destFile,
                              String title, String groupTitle, boolean isMiniseries,
                              int seasonNumber, int episodeNumber,
                              Uri posterUri, long durationMs, int year, float rating, String plot) {
        this.id = id;
        this.videoId = videoId;
        this.sourceUri = sourceUri;
        this.destFile = destFile;
        this.title = title;
        this.groupTitle = groupTitle;
        this.isMiniseries = isMiniseries;
        this.seasonNumber = seasonNumber;
        this.episodeNumber = episodeNumber;
        this.posterUri = posterUri;
        this.durationMs = durationMs;
        this.year = year;
        this.rating = rating;
        this.plot = plot;
    }
}
