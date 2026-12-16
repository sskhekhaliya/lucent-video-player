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

package com.archos.mediacenter.video.browser.adapters.mappers;

import android.database.Cursor;
import android.database.DatabaseUtils;
import android.net.Uri;
import android.provider.BaseColumns;
import android.provider.MediaStore;

import com.archos.mediacenter.utils.trakt.Trakt;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.browser.loader.VideoLoader;
import com.archos.mediaprovider.video.VideoStore;
import com.archos.mediascraper.BaseTags;

/**
 * Created by vapillon on 10/04/15.
 */
public class VideoCursorMapper implements CompatibleCursorMapper {

    private static final String TAG = "VideoCursorMapper";
    private static final boolean DBG = false;

    int mIdColumn, mScraperTypeColumn, mPathColumn, mNameColumn, mPosterPathColumn, mPosterUrlColumn, mDateColumn, mRatingColumn, mContentRatingColumn, mPlotColumn;
    int mDurationColumn, mResumeColumn, mBookmarkColumn, m3dColumn, mGuessedDefinitionColumn;
    int mMovieIdColumn;
    int mCollectionIdColumn;
    int mCollectionNameColumn;
    int mSizeColumn;
    int mBackdropUrlColumn, mBackdropFileColumn;
    int mEpisodeIdColumn, mEpisodeSeasonColumn, mEpisodeNumberColumn, mEpisodeNameColumn, mShowNameColumn;
    int mTraktSeenColumn;
    int mUserHiddenColumn;
    int mTraktLibraryColumn;
    private int mSubsColumn;
    private int mEpisodePictureColumn;
    private int mOnlineIdColumn;
    private int mLastTimePlayedColumn;
    private int mCalculatedBestAudiotrackColumn;
    private int mBestAudioFormatColumn;
    private int mVideoFormatColumn;
    private int mCalculatedHeightColumn;
    private int mCalculatedWidthColumn;
    private int mGuessedAudioFormatColumn;
    private int mGuessedVideoFormatColumn;
    private int mCountColumn;
    private int mPinnedColumn;
    private int mGenresColumn;

    public void bindColumns(Cursor c) {
        mIdColumn = c.getColumnIndex(BaseColumns._ID);
        mScraperTypeColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE);

        mNameColumn = c.getColumnIndex(VideoLoader.COLUMN_NAME);
        if (mNameColumn < 0) mNameColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_TITLE);
        if (mNameColumn < 0) mNameColumn = c.getColumnIndex(VideoStore.MediaColumns.TITLE);
        if (mNameColumn < 0) mNameColumn = c.getColumnIndex("name");

        mCountColumn = c.getColumnIndex(VideoLoader.COLUMN_COUNT);
        mOnlineIdColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_ONLINE_ID);
        mSizeColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SIZE);
        // Episodes stuff
        mEpisodeIdColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_EPISODE_ID);
        if (mEpisodeIdColumn < 0) mEpisodeIdColumn = c.getColumnIndex("e_id");
        mEpisodeSeasonColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_SEASON);
        if (mEpisodeSeasonColumn < 0) mEpisodeSeasonColumn = c.getColumnIndex("e_season");
        mEpisodeNumberColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE);
        if (mEpisodeNumberColumn < 0) mEpisodeNumberColumn = c.getColumnIndex("e_episode");
        mEpisodeNameColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_NAME);
        if (mEpisodeNameColumn < 0) mEpisodeNameColumn = c.getColumnIndex("e_name");
        mEpisodePictureColumn  = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_PICTURE);
        if (mEpisodePictureColumn < 0) mEpisodePictureColumn = c.getColumnIndex("e_picture");

        // Movies stuff
        mMovieIdColumn =  c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_MOVIE_ID);
        if (mMovieIdColumn < 0) mMovieIdColumn = c.getColumnIndex("m_id");
        mCollectionIdColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_ID);
        if (mCollectionIdColumn < 0) mCollectionIdColumn = c.getColumnIndex("m_coll_id");

        // Movies/Episodes common stuff
        mBackdropUrlColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_BACKDROP_LARGE_URL);
        mBackdropFileColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_BACKDROP_LARGE_FILE);
        mDateColumn = c.getColumnIndex(VideoLoader.COLUMN_DATE);
        if (mDateColumn < 0) mDateColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_AIRED);
        if (mDateColumn < 0) mDateColumn = c.getColumnIndex("e_aired");
        if (mDateColumn < 0) mDateColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_M_YEAR);
        if (mDateColumn < 0) mDateColumn = c.getColumnIndex("m_year");
        if (mDateColumn < 0) mDateColumn = c.getColumnIndex(VideoStore.MediaColumns.DATE_ADDED);

        mRatingColumn = c.getColumnIndex(VideoLoader.COLUMN_RATING);
        if (mRatingColumn < 0) mRatingColumn = c.getColumnIndex("rating");
        if (mRatingColumn < 0) mRatingColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_RATING);

        mPlotColumn = c.getColumnIndex(VideoLoader.COLUMN_PLOT);
        if (mPlotColumn < 0) mPlotColumn = c.getColumnIndex("plot");
        if (mPlotColumn < 0) mPlotColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_PLOT);
        if (mPlotColumn < 0) mPlotColumn = c.getColumnIndex("e_plot");
        if (mPlotColumn < 0) mPlotColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_M_PLOT);
        if (mPlotColumn < 0) mPlotColumn = c.getColumnIndex("m_plot");

        mContentRatingColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_CONTENT_RATING);
        if (mContentRatingColumn < 0) mContentRatingColumn = c.getColumnIndex("content_rating");

        mShowNameColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_TITLE);
        if (mShowNameColumn < 0) mShowNameColumn = c.getColumnIndex("s_name");
        if (mShowNameColumn < 0) mShowNameColumn = c.getColumnIndex("scraper_name");

        mPathColumn = c.getColumnIndex(VideoStore.MediaColumns.DATA);
        mPosterPathColumn = c.getColumnIndex(VideoLoader.COLUMN_COVER_PATH);
        if (mPosterPathColumn < 0) mPosterPathColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_COVER);
        if (mPosterPathColumn < 0) mPosterPathColumn = c.getColumnIndex("cover");
        if (mPosterPathColumn < 0) mPosterPathColumn = c.getColumnIndex("e_cover");
        if (mPosterPathColumn < 0) mPosterPathColumn = c.getColumnIndex("s_cover");

        mPosterUrlColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_POSTER_LARGE_URL);
        if (mPosterUrlColumn < 0) mPosterUrlColumn = c.getColumnIndex("po_large_url");
        if (mPosterUrlColumn < 0) mPosterUrlColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_S_POSTER_LARGE_URL);
        if (mPosterUrlColumn < 0) mPosterUrlColumn = c.getColumnIndex("s_po_large_url");

        mDurationColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.DURATION);
        mLastTimePlayedColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED);
        mResumeColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.BOOKMARK);
        mBookmarkColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_BOOKMARK);
        mSubsColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SUBTITLE_COUNT_EXTERNAL);
        m3dColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_VIDEO_STEREO);
        mGuessedDefinitionColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_VIDEO_DEFINITION);
        mCalculatedBestAudiotrackColumn =c.getColumnIndex( VideoStore.Video.VideoColumns.ARCHOS_CALCULATED_BEST_AUDIOTRACK_CHANNELS);
        mBestAudioFormatColumn =c.getColumnIndex( VideoStore.Video.VideoColumns.ARCHOS_CALCULATED_BEST_AUDIOTRACK_FORMAT);
        mGuessedAudioFormatColumn =c.getColumnIndex( VideoStore.Video.VideoColumns.ARCHOS_GUESSED_AUDIO_FORMAT);
        mGuessedVideoFormatColumn =c.getColumnIndex( VideoStore.Video.VideoColumns.ARCHOS_GUESSED_VIDEO_FORMAT);
        mVideoFormatColumn =c.getColumnIndex( VideoStore.Video.VideoColumns.ARCHOS_CALCULATED_VIDEO_FORMAT);
        mCalculatedHeightColumn =c.getColumnIndex( MediaStore.Video.VideoColumns.HEIGHT);
        mCalculatedWidthColumn =c.getColumnIndex( MediaStore.Video.VideoColumns.WIDTH);

        // Trakt
        mTraktSeenColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN);
        mTraktLibraryColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_LIBRARY);
        // User can show/hide some files
        mUserHiddenColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER);

        mPinnedColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.NOVA_PINNED);
        mGenresColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_GENRES);
        if (mGenresColumn < 0) mGenresColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_M_GENRES);
        if (mGenresColumn < 0) mGenresColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_S_GENRES);
        mBackdropFileColumn = c.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_BACKDROP_LARGE_FILE);
        if (mBackdropFileColumn < 0) mBackdropFileColumn = c.getColumnIndex("bd_large_file");
    }

    private static long safeGetLong(Cursor c, int col, long def) {
        return (col >= 0 && !c.isNull(col)) ? c.getLong(col) : def;
    }
    private static int safeGetInt(Cursor c, int col, int def) {
        return (col >= 0 && !c.isNull(col)) ? c.getInt(col) : def;
    }
    private static float safeGetFloat(Cursor c, int col, float def) {
        return (col >= 0 && !c.isNull(col)) ? c.getFloat(col) : def;
    }
    private static String safeGetString(Cursor c, int col) {
        return (col >= 0 && !c.isNull(col)) ? c.getString(col) : null;
    }


    public Object bind(Cursor c) {
        Video video = bindInternal(c);
        if (video != null) {
            if (mGenresColumn >= 0) {
                video.setGenres(safeGetString(c, mGenresColumn));
            }
            if (mBackdropFileColumn >= 0) {
                String bd = safeGetString(c, mBackdropFileColumn);
                if (bd != null && !bd.isEmpty()) {
                    video.setBackdropUri(Uri.parse(bd.startsWith("file://") || bd.startsWith("http") ? bd : ("file://" + bd)));
                }
            }
        }
        return video;
    }

    private Video bindInternal(Cursor c) {
        final int scraperType = safeGetInt(c, mScraperTypeColumn, -1);
        final String filePath = safeGetString(c, mPathColumn);

        int calculatedBestAudiotrack = -1;
        String bestAudioFormat= null;
        String videoFormat = null;
        String guessedAudioFormat= null;
        String guessedVideoFormat = null;
        int calculatedHeight = -1;
        int calculatedWidth = -1;

       if(mCalculatedBestAudiotrackColumn>=0){
               calculatedBestAudiotrack = safeGetInt(c, mCalculatedBestAudiotrackColumn, -1);
        }
        if(mBestAudioFormatColumn >=0){
            try {
                bestAudioFormat = safeGetString(c, mBestAudioFormatColumn);
            }catch (java.lang.NumberFormatException e){}
        }
        if(mVideoFormatColumn >=0){
            try {
                videoFormat = safeGetString(c, mVideoFormatColumn);
            }catch (java.lang.NumberFormatException e){}
        }

        if(mGuessedAudioFormatColumn >=0){
            try {
                guessedAudioFormat = safeGetString(c, mGuessedAudioFormatColumn);
            }catch (java.lang.NumberFormatException e){}
        }
        if(mGuessedVideoFormatColumn >=0){
            try {
                guessedVideoFormat = safeGetString(c, mGuessedVideoFormatColumn);
            }catch (java.lang.NumberFormatException e){}
        }

        if(mCalculatedHeightColumn>=0){
            try {
                String hStr = safeGetString(c, mCalculatedHeightColumn);
                if (hStr != null) calculatedHeight = Integer.parseInt(hStr);
            }catch (java.lang.NumberFormatException e){}

        }
        if(mCalculatedWidthColumn>=0){
            try {
                String wStr = safeGetString(c, mCalculatedWidthColumn);
                if (wStr != null) calculatedWidth = Integer.parseInt(wStr);
            }catch (java.lang.NumberFormatException e){}
        }
        int count = 1;
        if(mCountColumn>=0){
            count = safeGetInt(c, mCountColumn, 1);
        }

        if (scraperType == BaseTags.TV_SHOW) {
            return new Episode(safeGetLong(c, mIdColumn, -1L),
                    safeGetLong(c, mEpisodeIdColumn, -1L),
                    safeGetInt(c, mEpisodeSeasonColumn, 0),
                    safeGetInt(c, mEpisodeNumberColumn, 0),
                    safeGetString(c, mEpisodeNameColumn),
                    safeGetLong(c, mDateColumn, 0L),
                    safeGetFloat(c, mRatingColumn, 0f),
                    safeGetString(c, mContentRatingColumn),
                    safeGetString(c, mPlotColumn),
                    com.archos.mediascraper.StringUtils.cleanShowName(safeGetString(c, mShowNameColumn)),
                    filePath,
                    getPosterUri(safeGetString(c, mEpisodePictureColumn)),
                    getPosterUri(safeGetString(c, mPosterPathColumn), safeGetString(c, mPosterUrlColumn)),
                    safeGetInt(c, mDurationColumn, 0),
                    safeGetInt(c, mResumeColumn, 0),
                    safeGetInt(c, m3dColumn, 0),
                    safeGetInt(c, mGuessedDefinitionColumn, 0),
                    isTraktSeenOrLibrary(c, mTraktSeenColumn),
                    isTraktSeenOrLibrary(c, mTraktLibraryColumn),
                    safeGetInt(c, mSubsColumn, 0) > 0,
                    isUserHidden(c),
                    safeGetLong(c, mOnlineIdColumn, -1L),
                    safeGetLong(c, mLastTimePlayedColumn, 0L),
                    calculatedWidth,
                    calculatedHeight,
                    bestAudioFormat,
                    videoFormat,
                    guessedVideoFormat,
                    guessedAudioFormat,
                    calculatedBestAudiotrack,
                    count, safeGetLong(c, mSizeColumn, 0L));
        } else if (scraperType==BaseTags.MOVIE) {
            return new Movie(
                    safeGetLong(c, mIdColumn, -1L),
                    filePath,
                    safeGetString(c, mNameColumn),
                    safeGetLong(c, mMovieIdColumn, -1L),
                    safeGetString(c, mPlotColumn),
                    safeGetInt(c, mDateColumn, 0),
                    safeGetFloat(c, mRatingColumn, 0f),
                    safeGetString(c, mContentRatingColumn),
                    getPosterUri(safeGetString(c, mPosterPathColumn), safeGetString(c, mPosterUrlColumn)),
                    safeGetInt(c, mDurationColumn, 0),
                    safeGetInt(c, mResumeColumn, 0),
                    safeGetInt(c, m3dColumn, 0),
                    safeGetInt(c, mGuessedDefinitionColumn, 0),
                    isTraktSeenOrLibrary(c, mTraktSeenColumn),
                    isTraktSeenOrLibrary(c, mTraktLibraryColumn),
                    safeGetInt(c, mSubsColumn, 0) > 0,
                    isUserHidden(c),
                    safeGetLong(c, mOnlineIdColumn, -1L),
                    safeGetLong(c, mLastTimePlayedColumn, 0L),
                    calculatedWidth,
                    calculatedHeight,
                    bestAudioFormat,
                    guessedVideoFormat,
                    guessedAudioFormat,
                    videoFormat,
                    calculatedBestAudiotrack,
                    count, safeGetLong(c, mSizeColumn, 0L),
                    safeGetLong(c, mPinnedColumn, 0L));
        } else {
            long videoId = safeGetLong(c, mIdColumn, -1L);
            if (videoId < 0) {
                return null;
            }
            return new Video(
                    videoId,
                    filePath,
                    safeGetString(c, mNameColumn),
                    getPosterUri(safeGetString(c, mPosterPathColumn), safeGetString(c, mPosterUrlColumn)),
                    safeGetInt(c, mDurationColumn, 0),
                    safeGetInt(c, mResumeColumn, 0),
                    safeGetInt(c, m3dColumn, 0),
                    safeGetInt(c, mGuessedDefinitionColumn, 0),
                    isTraktSeenOrLibrary(c, mTraktSeenColumn),
                    isTraktSeenOrLibrary(c, mTraktLibraryColumn),
                    safeGetInt(c, mSubsColumn, 0) > 0,
                    isUserHidden(c),
                    safeGetLong(c, mLastTimePlayedColumn, 0L), (int) safeGetLong(c, mSizeColumn, 0L));
        }
    }

    public static Uri resolvePosterUri(String path, String url) {
        if (path != null && !path.isEmpty()) {
            if (path.startsWith("http://") || path.startsWith("https://") || path.startsWith("content://")) {
                return Uri.parse(path);
            }
            java.io.File f = new java.io.File(path);
            if (f.exists() && f.length() > 0) {
                return Uri.fromFile(f);
            }
        }
        if (url != null && !url.isEmpty()) {
            if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("content://")) {
                return Uri.parse(url);
            } else if (url.startsWith("/")) {
                return Uri.parse("https://image.tmdb.org/t/p/w500" + url);
            }
        }
        return null;
    }

    private Uri getPosterUri(String path) {
        return resolvePosterUri(path, null);
    }

    private Uri getPosterUri(String path, String url) {
        return resolvePosterUri(path, url);
    }

    /**
     * I'm reusing this class from somewhere else in the code, need a public version...
     * @param c
     */
    public void publicBindColumns(Cursor c) {
        bindColumns(c);
    }

    /**
     * I'm reusing this class from somewhere else in the code, need a public version...
     * @param c
     * @return
     */
    public Object publicBind(Cursor c) {
        return bind(c);
    }

    public static boolean isTraktSeenOrLibrary(Cursor c, int traktSeenColumn) {
        if (traktSeenColumn < 0 || c == null || c.isNull(traktSeenColumn)) return false;
        int val = c.getInt(traktSeenColumn);
        return (val == Trakt.TRAKT_DB_MARKED);
    }

    private boolean isUserHidden(Cursor c) {
        if (mUserHiddenColumn < 0 || c == null || c.isNull(mUserHiddenColumn)) return false;
        int val = c.getInt(mUserHiddenColumn);
        return (val > 0);
    }
}
