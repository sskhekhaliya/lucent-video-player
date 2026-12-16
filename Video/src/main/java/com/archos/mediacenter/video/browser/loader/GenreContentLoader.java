package com.archos.mediacenter.video.browser.loader;

import android.content.Context;
import com.archos.mediaprovider.video.VideoStore;
import java.util.Locale;

public class GenreContentLoader extends VideoLoader {

    public static final String DEFAULT_SORT = "uName COLLATE LOCALIZED ASC";

    private final long mGenreId;
    private final String mGenreName;
    private final String mSortOrder;

    static private final String[] GENRE_COLUMNS = new String[] {
        "CASE WHEN s_id IS NULL THEN m_id ELSE s_id END uId",
        "CASE WHEN s_id IS NULL THEN '0' ELSE '1' END isShow",
        "CASE WHEN s_id IS NULL THEN m_name ELSE s_name END uName",
        "CASE WHEN s_id IS NULL THEN m_plot ELSE s_plot END uPlot",
        "CASE WHEN s_id IS NULL THEN m_studios ELSE s_studios END uStudios",
        "CASE WHEN s_id IS NULL THEN m_actors ELSE e_actors END uActors",
        "CASE WHEN s_id IS NULL THEN m_year ELSE s_premiered END uYear",
        "CASE WHEN s_id IS NULL THEN po_large_file ELSE s_po_large_file END uPoster",
        "CASE WHEN s_id IS NULL THEN '0' ELSE COUNT(CASE bookmark WHEN -2 THEN 1 ELSE NULL END) END episode_watched_count",
        "CASE WHEN s_id IS NULL THEN '0' ELSE COUNT(DISTINCT e_season) END season_count",
        "CASE WHEN s_id IS NULL THEN '0' ELSE COUNT(DISTINCT e_episode) END episode_count",
        "CASE WHEN s_id IS NULL THEN COUNT(DISTINCT m_id) ELSE COUNT(DISTINCT e_id) END count"
    };

    public GenreContentLoader(Context context, long genreId, String genreName) {
        this(context, genreId, genreName, DEFAULT_SORT);
    }

    public GenreContentLoader(Context context, long genreId, String genreName, String sortOrder) {
        super(context);
        mGenreId = genreId;
        mGenreName = genreName;
        mSortOrder = sortOrder;
        init();
    }

    @Override
    protected void init() {
        super.init();
        setUri(getUri().buildUpon().appendQueryParameter("group",
                "CASE WHEN s_id IS NULL THEN 'm_' || m_id ELSE 's_' || s_id END"
        ).build());
    }

    @Override
    public String[] getProjection() {
        return concatTwoStringArrays(super.getProjection(), GENRE_COLUMNS);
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

        String safeName = mGenreName != null ? mGenreName.replace("'", "''") : "";
        String showPattern;
        if (mGenreName != null) {
            String lower = mGenreName.toLowerCase(Locale.ROOT);
            if (lower.contains("action")) showPattern = "%action%";
            else if (lower.contains("adventure")) showPattern = "%adventure%";
            else if (lower.contains("sci") || lower.contains("science")) showPattern = "%sci-fi%";
            else if (lower.contains("fantasy")) showPattern = "%fantasy%";
            else showPattern = "%" + safeName + "%";
        } else {
            showPattern = "";
        }

        String p = !showPattern.isEmpty() ? showPattern : (!safeName.isEmpty() ? ("%" + safeName + "%") : "");

        sb.append("(");
        // Movies:
        sb.append("(m_id IS NOT NULL AND (");
        StringBuilder movieCond = new StringBuilder();
        if (mGenreId > 0) {
            movieCond.append("m_id IN (SELECT movie_belongs FROM belongs_movie WHERE genre_belongs = ").append(mGenreId).append(")");
        }
        if (!safeName.isEmpty()) {
            if (movieCond.length() > 0) movieCond.append(" OR ");
            movieCond.append("m_id IN (SELECT movie_belongs FROM belongs_movie WHERE genre_belongs IN (SELECT _id FROM genre WHERE name_genre LIKE '%").append(safeName).append("%'))");
            movieCond.append(" OR m_genres LIKE '%").append(safeName).append("%'");
            movieCond.append(" OR genres LIKE '%").append(safeName).append("%'");
            if (!p.isEmpty() && !p.equals("%" + safeName + "%")) {
                movieCond.append(" OR m_genres LIKE '").append(p).append("'");
                movieCond.append(" OR genres LIKE '").append(p).append("'");
            }
        }
        if (movieCond.length() == 0) {
            movieCond.append("0 = 1");
        }
        sb.append(movieCond);
        sb.append("))");

        sb.append(" OR ");

        // Shows:
        sb.append("(s_id IS NOT NULL AND (");
        StringBuilder showCond = new StringBuilder();
        if (mGenreId > 0) {
            showCond.append("s_id IN (SELECT show_belongs FROM belongs_show WHERE genre_belongs = ").append(mGenreId).append(")");
        }
        if (!p.isEmpty()) {
            if (showCond.length() > 0) showCond.append(" OR ");
            showCond.append("s_id IN (SELECT show_belongs FROM belongs_show WHERE genre_belongs IN (SELECT _id FROM genre WHERE name_genre LIKE '").append(p).append("'))");
            showCond.append(" OR s_genres LIKE '").append(p).append("'");
            showCond.append(" OR genres LIKE '").append(p).append("'");
        }
        if (showCond.length() == 0) {
            showCond.append("0 = 1");
        }
        sb.append(showCond);
        sb.append("))");
        sb.append(")");

        return sb.toString();
    }

    @Override
    public String[] getSelectionArgs() {
        return null;
    }
}
