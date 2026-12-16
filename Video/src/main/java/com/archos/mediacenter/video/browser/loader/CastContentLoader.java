package com.archos.mediacenter.video.browser.loader;

import android.content.Context;
import com.archos.mediaprovider.video.VideoStore;

public class CastContentLoader extends VideoLoader {

    public static final String DEFAULT_SORT = "uName COLLATE LOCALIZED ASC";

    private final String mCastName;
    private final String mSortOrder;

    static private final String[] CAST_COLUMNS = new String[] {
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

    public CastContentLoader(Context context, String castName) {
        this(context, castName, DEFAULT_SORT);
    }

    public CastContentLoader(Context context, String castName, String sortOrder) {
        super(context);
        mCastName = castName;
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
        return concatTwoStringArrays(super.getProjection(), CAST_COLUMNS);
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

        String safeName = mCastName != null ? mCastName.replace("'", "''").trim() : "";
        if (safeName.isEmpty()) {
            sb.append("(0 = 1)");
            return sb.toString();
        }

        sb.append("(");
        // Movies matching actor or director
        sb.append("(m_id IS NOT NULL AND (")
          .append("m_actors LIKE '%").append(safeName).append("%'")
          .append(" OR m_directors LIKE '%").append(safeName).append("%'")
          .append("))");

        sb.append(" OR ");

        // TV shows matching show actors, episode actors/guests, or directors
        sb.append("(s_id IS NOT NULL AND (")
          .append("s_actors LIKE '%").append(safeName).append("%'")
          .append(" OR e_actors LIKE '%").append(safeName).append("%'")
          .append(" OR s_directors LIKE '%").append(safeName).append("%'")
          .append(" OR e_directors LIKE '%").append(safeName).append("%'")
          .append("))");

        sb.append(")");

        return sb.toString();
    }

    @Override
    public String[] getSelectionArgs() {
        return null;
    }
}
