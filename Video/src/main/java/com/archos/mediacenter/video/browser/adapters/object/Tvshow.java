// Copyright 2017 Archos SA
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.archos.mediacenter.video.browser.adapters.object;

import android.content.Context;
import android.net.Uri;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.utils.VideoUtils;
import com.archos.mediascraper.BaseTags;
import com.archos.mediascraper.ShowTags;
import com.archos.mediascraper.TagsFactory;

import java.io.Serializable;

/**
 * Created by vapillon on 10/04/15.
 */
public class Tvshow extends Base implements Serializable {

    private final boolean mIsTraktSeen;
    private final boolean mIsTraktLibrary;
    private final float mRating;
    private final String mContentRating;

    @Override
    public String getName() {
        return com.archos.mediascraper.StringUtils.cleanShowName(super.getName());
    }

    public int getYear() {
        return mYear;
    }

    public String getPlot() {
        return mPlot;
    }

    public String getActors() {
        return mActors;
    }

    public String getStudio() {
        return mStudio;
    }

    // this point to the file
    public Uri getFileUri() {
        return VideoUtils.getFileUriFromMediaLibPath(mFilePath);
    }

    private final int mYear;
    private final String mStudio;
    private final String mActors;
    private final String mPlot;
    private final long mOnlineId;
    private final String mImdbId;
    private final String mBackdropUriString;
    private long mTvshowId;
    private int mSeasonCount;
    private int mEpisodeCount;
    private int mEpisodeWatchedCount;
    final String mFilePath;

    private final String mGenres;
    private long mPinned;

    /**
     * Not computed by this class but only a place to store it.
     * Need to be set with setShowTags()
     */
    private ShowTags mShowTags;

    public Tvshow(long tvshowId, String name, Uri posterUri, int seasonCount, int episodeCount, int episodeWatchedCount, String filePath) {
        this(tvshowId, name, posterUri, null, seasonCount, episodeCount, episodeWatchedCount, false, false, null, null, null, -1, -1, "", 0, -1L, filePath);
    }

    public Tvshow(long tvshowId,
                  String name,
                  Uri posterUri,
                  int seasonCount,
                  int episodeCount,
                  int episodeWatchedCount,
                  boolean traktSeen,
                  boolean traktLibrary,
                  String plot,
                  String studio,
                  String actors,
                  int year,
                  float rating,
                  String contentRating,
                  long pinned,
                  String filePath) {
        this(tvshowId, name, posterUri, null, seasonCount, episodeCount, episodeWatchedCount, traktSeen, traktLibrary, plot, studio, actors, year, rating, contentRating, pinned, -1L, filePath);
    }

    public Tvshow(long tvshowId,
                  String name,
                  Uri posterUri,
                  Uri backdropUri,
                  int seasonCount,
                  int episodeCount,
                  int episodeWatchedCount,
                  boolean traktSeen,
                  boolean traktLibrary,
                  String plot,
                  String studio,
                  String actors,
                  int year,
                  float rating,
                  String contentRating,
                  long pinned,
                  long onlineId,
                  String filePath) {
        this(tvshowId, name, posterUri, backdropUri, seasonCount, episodeCount, episodeWatchedCount, traktSeen, traktLibrary, plot, studio, actors, year, rating, contentRating, pinned, onlineId, null, filePath);
    }

    public Tvshow(long tvshowId,
                  String name,
                  Uri posterUri,
                  Uri backdropUri,
                  int seasonCount,
                  int episodeCount,
                  int episodeWatchedCount,
                  boolean traktSeen,
                  boolean traktLibrary,
                  String plot,
                  String studio,
                  String actors,
                  int year,
                  float rating,
                  String contentRating,
                  long pinned,
                  long onlineId,
                  String imdbId,
                  String filePath) {
        this(tvshowId, name, posterUri, backdropUri, seasonCount, episodeCount, episodeWatchedCount, traktSeen, traktLibrary, plot, studio, actors, year, rating, contentRating, pinned, onlineId, imdbId, null, filePath);
    }

    public Tvshow(long tvshowId,
                  String name,
                  Uri posterUri,
                  Uri backdropUri,
                  int seasonCount,
                  int episodeCount,
                  int episodeWatchedCount,
                  boolean traktSeen,
                  boolean traktLibrary,
                  String plot,
                  String studio,
                  String actors,
                  int year,
                  float rating,
                  String contentRating,
                  long pinned,
                  long onlineId,
                  String imdbId,
                  String genres,
                  String filePath) {
        super(name, posterUri);
        mTvshowId = tvshowId;
        mBackdropUriString = (backdropUri != null) ? backdropUri.toString() : null;
        mSeasonCount = seasonCount;
        mIsTraktSeen = traktSeen;
        mIsTraktLibrary = traktLibrary;
        mEpisodeCount = episodeCount;
        mEpisodeWatchedCount = episodeWatchedCount;
        mStudio = studio;
        mPlot = plot;
        mActors = actors;
        mYear = year;
        mRating = rating;
        mContentRating = contentRating;
        mPinned = pinned;
        mOnlineId = onlineId;
        mImdbId = imdbId;
        mGenres = genres;
        mFilePath = filePath;
    }

    public String getGenres() {
        return mGenres;
    }

    public boolean isMiniseries() {
        if (mSeasonCount > 1) return false;
        return com.archos.mediacenter.video.utils.MiniseriesHelper.isMiniseries(mOnlineId, getName(), mGenres, mPlot);
    }

    public String getSeasonDisplayString() {
        if (isMiniseries()) {
            return "Miniseries";
        }
        int seasons = getSeasonCount();
        return seasons > 0 ? (seasons + (seasons > 1 ? " Seasons" : " Season")) : "1 Season";
    }

    public String getSubtitleWithRating() {
        String base = getSeasonDisplayString();
        float r = getRating();
        if (r <= 0 && mOnlineId > 0) {
            android.content.Context ctx = com.archos.environment.ArchosUtils.getGlobalContext();
            if (ctx != null) {
                r = com.archos.mediacenter.video.utils.LucentArtworkCache.getTmdbRating(ctx, "tv", mOnlineId);
            }
        }
        if (r > 0) {
            return base + " • ★ " + String.format(java.util.Locale.US, "%.1f", r);
        }
        return base;
    }

    public long getOnlineId() {
        return mOnlineId;
    }

    public String getImdbId() {
        return mImdbId;
    }

    public Uri getBackdropUri() {
        if (mBackdropUriString != null) {
            return Uri.parse(mBackdropUriString);
        }
        if (mOnlineId > 0) {
            String hero = com.archos.mediacenter.video.utils.LucentArtworkCache.getHeroUrl(null, "tv", mOnlineId, false);
            if (hero != null && !hero.isEmpty()) {
                return Uri.parse(hero);
            }
        }
        return null;
    }

    public String getCountString(Context context) {
        if (isMiniseries()) {
            return "Miniseries";
        }
        if (mSeasonCount > 1) {
            return context.getResources().getQuantityString(R.plurals.Nseasons, mSeasonCount, mSeasonCount);
        } else {
            return context.getResources().getQuantityString(R.plurals.Nepisodes, mEpisodeCount, mEpisodeCount);
        }
    }

    public int getSeasonCount() {
        return mSeasonCount;
    }

    public int getEpisodeCount() {
        return mEpisodeCount;
    }

    public int getEpisodeWatchedCount() {
        return mEpisodeWatchedCount;
    }

    public boolean isWatched() {
        return mEpisodeWatchedCount>=mEpisodeCount;
    }

    public boolean isPinned() {
        return mPinned > 0;
    }

    public long getTvshowId() {
        return mTvshowId;
    }

    public long getId() {
        return mTvshowId;
    }

    @Override
    public BaseTags getFullScraperTags(Context context) {
        return TagsFactory.buildShowTags(context, mTvshowId);
    }

    public void setShowTags(ShowTags showTags) {
        mShowTags = showTags;
    }

    /**
     *
     * @return null if you did not set the show tags with @link:setShowTags before
     */
    public ShowTags getShowTags() {
        return mShowTags;
    }

    public boolean isTraktSeen() {
        return mIsTraktSeen;
    }

    public boolean isTraktLibrary() {
        return mIsTraktLibrary;
    }

    public float getRating() {
        return mRating;
    }

    public String getContentRating() { return mContentRating; }

    @Override
    public Uri getPosterUri() {
        Uri u = super.getPosterUri();
        if (u != null) return u;
        if (mOnlineId > 0) {
            String hero = com.archos.mediacenter.video.utils.LucentArtworkCache.getHeroUrl(null, "tv", mOnlineId, true);
            if (hero != null && !hero.isEmpty()) {
                return Uri.parse(hero);
            }
        }
        return null;
    }
}
