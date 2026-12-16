package com.archos.mediacenter.video.browser.adapters.object;

import android.graphics.Color;
import android.net.Uri;
import java.io.Serializable;
import java.util.Locale;

public class Genre extends Base implements Serializable {

    private final long mId;
    private final String mName;
    private final int mCount;
    private final int mMovieCount;
    private final int mShowCount;
    private final String mMovieIds;
    private final String mPosterFile;
    private final String mBackdropFile;

    public Genre(long id, String name, int count, int movieCount, int showCount, String movieIds, String posterFile, String backdropFile) {
        super(name, com.archos.mediacenter.video.browser.LucentGenreThemeHelper.resolveMediaUri(posterFile));
        mId = id;
        mName = name;
        mCount = count > 0 ? count : (movieCount + showCount);
        mMovieCount = movieCount;
        mShowCount = showCount;
        mMovieIds = movieIds;
        mPosterFile = posterFile;
        mBackdropFile = backdropFile;
    }

    public Genre(long id, String name, int count, String movieIds, String posterFile, String backdropFile) {
        this(id, name, count, count, 0, movieIds, posterFile, backdropFile);
    }

    public long getId() {
        return mId;
    }

    @Override
    public String getName() {
        return mName;
    }

    public int getCount() {
        return mCount;
    }

    public int getMovieCount() {
        return mMovieCount;
    }

    public int getShowCount() {
        return mShowCount;
    }

    public String getFormattedCount() {
        return getFormattedDetailedCount();
    }

    public String getFormattedDetailedCount() {
        if (mMovieCount > 0 && mShowCount > 0) {
            return mMovieCount + (mMovieCount > 1 ? " Movies" : " Movie") + " • " + mShowCount + " Series";
        } else if (mMovieCount > 0) {
            return mMovieCount + (mMovieCount > 1 ? " Movies" : " Movie");
        } else if (mShowCount > 0) {
            return mShowCount + " Series";
        } else {
            return mCount + (mCount > 1 ? " Titles" : " Title");
        }
    }

    public String getMovieIds() {
        return mMovieIds;
    }

    public String getPosterFile() {
        return mPosterFile;
    }

    public String getBackdropFile() {
        return mBackdropFile;
    }

    public Uri getBackdropUri() {
        return com.archos.mediacenter.video.browser.LucentGenreThemeHelper.resolveMediaUri(mBackdropFile);
    }

    public static int getGenreColor(String name) {
        return com.archos.mediacenter.video.browser.LucentGenreThemeHelper.getGenrePrimaryColor(name);
    }
}
