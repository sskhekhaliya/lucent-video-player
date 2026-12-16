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
import android.net.Uri;
import android.provider.BaseColumns;

import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.loader.AllTvshowsLoader;
import com.archos.mediaprovider.video.VideoStore;

/**
 * Created by vapillon on 10/04/15.
 */
public class TvshowCursorMapper implements CompatibleCursorMapper {

    int mIdColumn;
    int mNameColumn;
    int mPosterPathColumn;
    int mPosterUrlColumn;
    int mSeasonCountColumn;
    int mEpisodeCountColumn;
    int mEpisodeWatchedCountColumn;
    int mTraktSeenColumn;
    int mTraktLibraryColumn;
    int mActorsColumn;
    int mYearColumn;
    int mPlotColumn;
    int mStudioColumn;
    int mRatingColumn;
    int mContentRatingColumn;
    int mPinnedColumn;
    int mOnlineIdColumn;
    int mImdbIdColumn;
    int mBackdropPathColumn;
    int mGenresColumn;
    private int mPathColumn;

    public TvshowCursorMapper() {
    }

    public void bindColumns(Cursor cursor) {
        mIdColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID);
        mNameColumn = cursor.getColumnIndexOrThrow(VideoStore.Video.VideoColumns.SCRAPER_TITLE);
        mPosterPathColumn = cursor.getColumnIndexOrThrow(VideoStore.Video.VideoColumns.SCRAPER_S_COVER);
        mPosterUrlColumn = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_S_POSTER_LARGE_URL);
        if (mPosterUrlColumn < 0) mPosterUrlColumn = cursor.getColumnIndex("s_po_large_url");
        if (mPosterUrlColumn < 0) mPosterUrlColumn = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_POSTER_LARGE_URL);
        if (mPosterUrlColumn < 0) mPosterUrlColumn = cursor.getColumnIndex("po_large_url");
        mSeasonCountColumn = cursor.getColumnIndexOrThrow(AllTvshowsLoader.COLUMN_SEASON_COUNT);
        mEpisodeCountColumn = cursor.getColumnIndexOrThrow(AllTvshowsLoader.COLUMN_EPISODE_COUNT);
        mEpisodeWatchedCountColumn = cursor.getColumnIndex(AllTvshowsLoader.COLUMN_EPISODE_WATCHED_COUNT);
        mTraktSeenColumn = cursor.getColumnIndexOrThrow( VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN);
        mTraktLibraryColumn = cursor.getColumnIndexOrThrow( VideoStore.Video.VideoColumns.ARCHOS_TRAKT_LIBRARY);
        mYearColumn = cursor.getColumnIndexOrThrow( VideoStore.Video.VideoColumns.SCRAPER_S_PREMIERED);
        mStudioColumn = cursor.getColumnIndexOrThrow( VideoStore.Video.VideoColumns.SCRAPER_S_STUDIOS);
        mPlotColumn = cursor.getColumnIndexOrThrow( VideoStore.Video.VideoColumns.SCRAPER_S_PLOT);
        mActorsColumn = cursor.getColumnIndexOrThrow( VideoStore.Video.VideoColumns.SCRAPER_E_ACTORS);
        mRatingColumn = cursor.getColumnIndexOrThrow( VideoStore.Video.VideoColumns.SCRAPER_S_RATING);
        mContentRatingColumn = cursor.getColumnIndexOrThrow( VideoStore.Video.VideoColumns.SCRAPER_S_CONTENT_RATING);
        mPinnedColumn = cursor.getColumnIndex(VideoStore.Video.VideoColumns.NOVA_PINNED);
        mOnlineIdColumn = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID);
        mImdbIdColumn = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_S_IMDB_ID);
        mBackdropPathColumn = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_S_BACKDROP_FILE);
        mGenresColumn = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_S_GENRES);
        mPathColumn = cursor.getColumnIndex("_data");
    }

    public Object bind(Cursor cursor) {
        final String filePath = cursor.getString(mPathColumn);
        long premiered = mYearColumn != -1 ? cursor.getLong(mYearColumn) : 0;
        int year = 0;
        if (premiered > 0) {
            if (premiered >= 1900 && premiered <= 2100) {
                year = (int) premiered;
            } else {
                try {
                    java.util.Calendar cal = java.util.Calendar.getInstance();
                    long ms = (premiered > 10000000000L) ? premiered : (premiered * 1000L);
                    cal.setTimeInMillis(ms);
                    int y = cal.get(java.util.Calendar.YEAR);
                    if (y >= 1900 && y <= 2100) year = y;
                } catch (Throwable ignored) {}
            }
        }
        long onlineId = (mOnlineIdColumn != -1 && !cursor.isNull(mOnlineIdColumn)) ? cursor.getLong(mOnlineIdColumn) : -1L;
        Uri backdropUri = null;
        if (mBackdropPathColumn != -1 && !cursor.isNull(mBackdropPathColumn)) {
            String bd = cursor.getString(mBackdropPathColumn);
            if (bd != null && !bd.isEmpty()) {
                backdropUri = Uri.parse("file://" + bd);
            }
        }
        String imdbId = (mImdbIdColumn != -1 && !cursor.isNull(mImdbIdColumn)) ? cursor.getString(mImdbIdColumn) : null;
        String genres = (mGenresColumn != -1 && !cursor.isNull(mGenresColumn)) ? cursor.getString(mGenresColumn) : null;
        return new Tvshow(
                cursor.getLong(mIdColumn),
                com.archos.mediascraper.StringUtils.cleanShowName(cursor.getString(mNameColumn)),
                getPosterUri(cursor),
                backdropUri,
                cursor.getInt(mSeasonCountColumn),
                cursor.getInt(mEpisodeCountColumn),
                mEpisodeWatchedCountColumn != -1 ? cursor.getInt(mEpisodeWatchedCountColumn) : -1,
                VideoCursorMapper.isTraktSeenOrLibrary(cursor, mTraktSeenColumn),
                VideoCursorMapper.isTraktSeenOrLibrary(cursor, mTraktLibraryColumn),
                cursor.getString(mPlotColumn),
                cursor.getString(mStudioColumn),
                cursor.getString(mActorsColumn),
                year,
                cursor.getFloat(mRatingColumn),
                cursor.getString(mContentRatingColumn),
                mPinnedColumn != -1 ? cursor.getLong(mPinnedColumn) : -1,
                onlineId,
                imdbId,
                genres,
                filePath
        );
    }


    private Uri getPosterUri(Cursor c) {
        String path = mPosterPathColumn >= 0 ? c.getString(mPosterPathColumn) : null;
        String url = mPosterUrlColumn >= 0 ? c.getString(mPosterUrlColumn) : null;
        return VideoCursorMapper.resolvePosterUri(path, url);
    }
}
