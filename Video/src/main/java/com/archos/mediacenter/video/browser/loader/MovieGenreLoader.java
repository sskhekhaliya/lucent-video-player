package com.archos.mediacenter.video.browser.loader;

import android.content.Context;
import com.archos.mediaprovider.video.VideoStore;

public class MovieGenreLoader extends VideoLoader {

    public static final String DEFAULT_SORT = "name COLLATE LOCALIZED ASC";

    private final String mSortOrder;
    private final long mGenreId;
    private final String mListOfIds;

    public MovieGenreLoader(Context context, long genreId, String listOfIds) {
        this(context, genreId, listOfIds, DEFAULT_SORT);
    }

    public MovieGenreLoader(Context context, long genreId, String listOfIds, String sortOrder) {
        super(context);
        mGenreId = genreId;
        mListOfIds = listOfIds;
        mSortOrder = sortOrder;
        init();
    }

    @Override
    public String getSortOrder() {
        return mSortOrder;
    }

    @Override
    public String getSelection() {
        StringBuilder sb = new StringBuilder();
        sb.append(super.getSelection());
        if (sb.length() > 0) {
            sb.append(" AND ");
        }
        sb.append(VideoStore.Video.VideoColumns.SCRAPER_MOVIE_ID).append(" IS NOT NULL AND ");
        if (mGenreId > 0) {
            sb.append(VideoStore.Video.VideoColumns.SCRAPER_MOVIE_ID)
              .append(" IN (SELECT movie_belongs FROM belongs_movie WHERE genre_belongs = ")
              .append(mGenreId).append(")");
        } else if (mListOfIds != null && !mListOfIds.isEmpty()) {
            sb.append(VideoStore.Video.VideoColumns.SCRAPER_MOVIE_ID)
              .append(" IN (").append(mListOfIds).append(")");
        } else {
            sb.append("1=0");
        }
        sb.append(") GROUP BY (");
        sb.append("CASE WHEN ").append(VideoStore.Video.VideoColumns.SCRAPER_VIDEO_ONLINE_ID)
          .append(" > 0 THEN ").append(VideoStore.Video.VideoColumns.SCRAPER_VIDEO_ONLINE_ID)
          .append(" ELSE ").append(VideoStore.Video.VideoColumns._ID).append(" END");
        return sb.toString();
    }

    @Override
    public String[] getSelectionArgs() {
        return null;
    }
}
