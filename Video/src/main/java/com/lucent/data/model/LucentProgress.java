package com.lucent.data.model;

import java.io.Serializable;

/**
 * Tracks playback progress for resume across devices.
 * Matches Firebase `/users/{uid}/continue_watching/{media_id}` JSON structure.
 */
public class LucentProgress implements Serializable {
    private String mediaId;
    private long positionMs;
    private long durationMs;
    private float percentage;
    private long lastWatchedTimestamp;
    private String title;
    private String backdropUrl;
    private String logoUrl;
    private String sourcePath;

    public LucentProgress() {}

    public LucentProgress(String mediaId, long positionMs, long durationMs, String title, String backdropUrl, String logoUrl, String sourcePath) {
        this.mediaId = mediaId;
        this.positionMs = positionMs;
        this.durationMs = durationMs;
        this.percentage = durationMs > 0 ? ((float) positionMs / durationMs) * 100f : 0f;
        this.lastWatchedTimestamp = System.currentTimeMillis();
        this.title = title;
        this.backdropUrl = backdropUrl;
        this.logoUrl = logoUrl;
        this.sourcePath = sourcePath;
    }

    public String getMediaId() { return mediaId; }
    public void setMediaId(String mediaId) { this.mediaId = mediaId; }

    public long getPositionMs() { return positionMs; }
    public void setPositionMs(long positionMs) { this.positionMs = positionMs; }

    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }

    public float getPercentage() { return percentage; }
    public void setPercentage(float percentage) { this.percentage = percentage; }

    public long getLastWatchedTimestamp() { return lastWatchedTimestamp; }
    public void setLastWatchedTimestamp(long lastWatchedTimestamp) { this.lastWatchedTimestamp = lastWatchedTimestamp; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getBackdropUrl() { return backdropUrl; }
    public void setBackdropUrl(String backdropUrl) { this.backdropUrl = backdropUrl; }

    public String getLogoUrl() { return logoUrl; }
    public void setLogoUrl(String logoUrl) { this.logoUrl = logoUrl; }

    public String getSourcePath() { return sourcePath; }
    public void setSourcePath(String sourcePath) { this.sourcePath = sourcePath; }
}
