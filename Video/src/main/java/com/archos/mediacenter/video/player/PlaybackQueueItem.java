package com.archos.mediacenter.video.player;

import android.net.Uri;

import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Video;

import java.io.Serializable;

public class PlaybackQueueItem implements Serializable {
    private final Video mVideo;
    private final long mId;
    private final Uri mFileUri;
    private final String mTitle;
    private final String mSubtitle;
    private final String mPosterUri;
    private final int mDurationMs;
    private boolean mWatched;

    public PlaybackQueueItem(Video video, String title, String subtitle, String posterUri) {
        this(video, video != null ? video.getId() : -1, video != null ? video.getFileUri() : null, title, subtitle, posterUri);
    }

    public PlaybackQueueItem(Video video, long id, Uri fileUri, String title, String subtitle, String posterUri) {
        this.mVideo = video;
        this.mId = video != null ? video.getId() : id;
        this.mFileUri = video != null ? video.getFileUri() : fileUri;
        this.mTitle = title != null ? title : (video != null ? video.getName() : "");
        this.mSubtitle = subtitle;
        this.mPosterUri = posterUri;
        this.mDurationMs = video != null ? video.getDurationMs() : 0;
    }

    public static PlaybackQueueItem fromVideo(Video video) {
        if (video == null) return null;
        String title = video.getName();
        String subtitle = "";
        String poster = video.getPosterUri() != null ? video.getPosterUri().toString() : null;

        if (video instanceof Episode) {
            Episode ep = (Episode) video;
            int s = ep.getSeasonNumber();
            int e = ep.getEpisodeNumber();
            String showName = ep.getShowName();
            if (showName != null && !showName.trim().isEmpty()) {
                title = showName;
                String epTitle = (ep.getEpisodeName() != null && !ep.getEpisodeName().isEmpty()) ? ep.getEpisodeName() : ep.getName();
                subtitle = "S" + s + ":E" + e + (epTitle != null && !epTitle.isEmpty() ? " • " + epTitle : "");
            } else {
                title = (ep.getEpisodeName() != null && !ep.getEpisodeName().isEmpty()) ? ep.getEpisodeName() : ep.getName();
                subtitle = "S" + s + ":E" + e;
            }
            if (ep.getPictureUri() != null) {
                poster = ep.getPictureUri().toString();
            }
        } else if (video instanceof Movie) {
            Movie m = (Movie) video;
            if (m.getYear() > 0) {
                subtitle = String.valueOf(m.getYear());
            }
        }

        return new PlaybackQueueItem(video, title, subtitle, poster);
    }

    public Video getVideo() {
        return mVideo;
    }

    public long getId() {
        return mId;
    }

    public Uri getFileUri() {
        return mFileUri;
    }

    public String getTitle() {
        return mTitle;
    }

    public String getSubtitle() {
        return mSubtitle;
    }

    public String getPosterUri() {
        return mPosterUri;
    }

    public int getDurationMs() {
        return mDurationMs;
    }

    public boolean isWatched() {
        if (mWatched) return true;
        return mVideo != null && mVideo.isWatched();
    }

    public void setWatched(boolean watched) {
        this.mWatched = watched;
    }
}
