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

package com.archos.mediacenter.video.browser.loader;

import android.content.Context;

/**
 * Loads all genres that contain movies and/or TV shows in the user's library.
 */
public class MoviesByGenreLoader extends MoviesByLoader {

    public static final String COLUMN_MOVIE_COUNT = "movie_count";
    public static final String COLUMN_SHOW_COUNT = "show_count";
    private static final String DEFAULT_SORT = COLUMN_SUBSET_NAME + " COLLATE NOCASE ASC";

    public MoviesByGenreLoader(Context context) {
        super(context);
        mSortOrder = DEFAULT_SORT;
        setSelection(getSelection(context));
    }

    public MoviesByGenreLoader(Context context, String sortOrder) {
        super(context);
        mSortOrder = sortOrder;
        setSelection(getSelection(context));
    }

    @Override
    protected String getSelection(Context context) {
        return "SELECT * FROM (\n" +
                "    SELECT\n" +
                "        genre._id AS _id,\n" +
                "        genre.name_genre AS name,\n" +
                "        (\n" +
                "            SELECT count(DISTINCT v.m_id)\n" +
                "            FROM video v\n" +
                "            WHERE v.m_id IS NOT NULL AND (\n" +
                "                v.m_id IN (SELECT bm.movie_belongs FROM belongs_movie bm WHERE bm.genre_belongs = genre._id OR bm.genre_belongs IN (SELECT _id FROM genre g2 WHERE g2.name_genre LIKE '%' || genre.name_genre || '%'))\n" +
                "                OR v.m_genres LIKE '%' || genre.name_genre || '%'\n" +
                "                OR v.genres LIKE '%' || genre.name_genre || '%'\n" +
                "                OR v.m_genres LIKE '%' || (CASE WHEN genre.name_genre LIKE '%Sci%' THEN 'Sci' ELSE genre.name_genre END) || '%'\n" +
                "                OR v.genres LIKE '%' || (CASE WHEN genre.name_genre LIKE '%Sci%' THEN 'Sci' ELSE genre.name_genre END) || '%'\n" +
                "            )\n" +
                "        ) AS movie_count,\n" +
                "        (\n" +
                "            SELECT count(DISTINCT v.s_id)\n" +
                "            FROM video v\n" +
                "            WHERE v.s_id IS NOT NULL AND (\n" +
                "                v.s_id IN (SELECT bs.show_belongs FROM belongs_show bs WHERE bs.genre_belongs = genre._id OR bs.genre_belongs IN (\n" +
                "                    SELECT _id FROM genre g3 WHERE g3.name_genre LIKE (\n" +
                "                        CASE\n" +
                "                            WHEN genre.name_genre = 'Action' THEN '%action%'\n" +
                "                            WHEN genre.name_genre = 'Adventure' THEN '%adventure%'\n" +
                "                            WHEN genre.name_genre LIKE '%Sci%' THEN '%sci-fi%'\n" +
                "                            WHEN genre.name_genre = 'Fantasy' THEN '%fantasy%'\n" +
                "                            ELSE '%' || genre.name_genre || '%'\n" +
                "                        END\n" +
                "                    )\n" +
                "                ))\n" +
                "                OR v.s_genres LIKE '%' || genre.name_genre || '%'\n" +
                "                OR v.genres LIKE '%' || genre.name_genre || '%'\n" +
                "            )\n" +
                "        ) AS show_count,\n" +
                "        COALESCE(\n" +
                "            (\n" +
                "                SELECT v.po_large_file FROM video v\n" +
                "                WHERE v.m_id IS NOT NULL AND v.po_large_file IS NOT NULL AND (\n" +
                "                    v.m_id IN (SELECT bm.movie_belongs FROM belongs_movie bm WHERE bm.genre_belongs = genre._id OR bm.genre_belongs IN (SELECT _id FROM genre g2 WHERE g2.name_genre LIKE '%' || genre.name_genre || '%'))\n" +
                "                    OR v.m_genres LIKE '%' || genre.name_genre || '%'\n" +
                "                    OR v.genres LIKE '%' || genre.name_genre || '%'\n" +
                "                ) ORDER BY v._id DESC LIMIT 1\n" +
                "            ),\n" +
                "            (\n" +
                "                SELECT v.s_po_large_file FROM video v\n" +
                "                WHERE v.s_id IS NOT NULL AND v.s_po_large_file IS NOT NULL AND (\n" +
                "                    v.s_id IN (SELECT bs.show_belongs FROM belongs_show bs WHERE bs.genre_belongs = genre._id OR bs.genre_belongs IN (\n" +
                "                        SELECT _id FROM genre g3 WHERE g3.name_genre LIKE (\n" +
                "                            CASE\n" +
                "                                WHEN genre.name_genre = 'Action' THEN '%action%'\n" +
                "                                WHEN genre.name_genre = 'Adventure' THEN '%adventure%'\n" +
                "                                WHEN genre.name_genre LIKE '%Sci%' THEN '%sci-fi%'\n" +
                "                                WHEN genre.name_genre = 'Fantasy' THEN '%fantasy%'\n" +
                "                            ELSE '%' || genre.name_genre || '%'\n" +
                "                        END\n" +
                "                    )\n" +
                "                ))\n" +
                "                OR v.s_genres LIKE '%' || genre.name_genre || '%'\n" +
                "                OR v.genres LIKE '%' || genre.name_genre || '%'\n" +
                "                ) ORDER BY v._id DESC LIMIT 1\n" +
                "            )\n" +
                "        ) AS po_file_list,\n" +
                "        COALESCE(\n" +
                "            (\n" +
                "                SELECT v.bd_large_file FROM video v\n" +
                "                WHERE v.m_id IS NOT NULL AND v.bd_large_file IS NOT NULL AND (\n" +
                "                    v.m_id IN (SELECT bm.movie_belongs FROM belongs_movie bm WHERE bm.genre_belongs = genre._id OR bm.genre_belongs IN (SELECT _id FROM genre g2 WHERE g2.name_genre LIKE '%' || genre.name_genre || '%'))\n" +
                "                    OR v.m_genres LIKE '%' || genre.name_genre || '%'\n" +
                "                    OR v.genres LIKE '%' || genre.name_genre || '%'\n" +
                "                ) ORDER BY v._id DESC LIMIT 1\n" +
                "            ),\n" +
                "            (\n" +
                "                SELECT v.bd_large_file FROM video v\n" +
                "                WHERE v.s_id IS NOT NULL AND v.bd_large_file IS NOT NULL AND (\n" +
                "                    v.s_id IN (SELECT bs.show_belongs FROM belongs_show bs WHERE bs.genre_belongs = genre._id OR bs.genre_belongs IN (\n" +
                "                        SELECT _id FROM genre g3 WHERE g3.name_genre LIKE (\n" +
                "                            CASE\n" +
                "                                WHEN genre.name_genre = 'Action' THEN '%action%'\n" +
                "                                WHEN genre.name_genre = 'Adventure' THEN '%adventure%'\n" +
                "                                WHEN genre.name_genre LIKE '%Sci%' THEN '%sci-fi%'\n" +
                "                                WHEN genre.name_genre = 'Fantasy' THEN '%fantasy%'\n" +
                "                            ELSE '%' || genre.name_genre || '%'\n" +
                "                        END\n" +
                "                    )\n" +
                "                ))\n" +
                "                OR v.s_genres LIKE '%' || genre.name_genre || '%'\n" +
                "                OR v.genres LIKE '%' || genre.name_genre || '%'\n" +
                "                ) ORDER BY v._id DESC LIMIT 1\n" +
                "            )\n" +
                "        ) AS bd_file_list,\n" +
                "        ((\n" +
                "            SELECT count(DISTINCT v.m_id)\n" +
                "            FROM video v\n" +
                "            WHERE v.m_id IS NOT NULL AND (\n" +
                "                v.m_id IN (SELECT bm.movie_belongs FROM belongs_movie bm WHERE bm.genre_belongs = genre._id OR bm.genre_belongs IN (SELECT _id FROM genre g2 WHERE g2.name_genre LIKE '%' || genre.name_genre || '%'))\n" +
                "                OR v.m_genres LIKE '%' || genre.name_genre || '%'\n" +
                "                OR v.genres LIKE '%' || genre.name_genre || '%'\n" +
                "                OR v.m_genres LIKE '%' || (CASE WHEN genre.name_genre LIKE '%Sci%' THEN 'Sci' ELSE genre.name_genre END) || '%'\n" +
                "                OR v.genres LIKE '%' || (CASE WHEN genre.name_genre LIKE '%Sci%' THEN 'Sci' ELSE genre.name_genre END) || '%'\n" +
                "            )\n" +
                "        ) + (\n" +
                "            SELECT count(DISTINCT v.s_id)\n" +
                "            FROM video v\n" +
                "            WHERE v.s_id IS NOT NULL AND (\n" +
                "                v.s_id IN (SELECT bs.show_belongs FROM belongs_show bs WHERE bs.genre_belongs = genre._id OR bs.genre_belongs IN (\n" +
                "                    SELECT _id FROM genre g3 WHERE g3.name_genre LIKE (\n" +
                "                        CASE\n" +
                "                            WHEN genre.name_genre = 'Action' THEN '%action%'\n" +
                "                            WHEN genre.name_genre = 'Adventure' THEN '%adventure%'\n" +
                "                            WHEN genre.name_genre LIKE '%Sci%' THEN '%sci-fi%'\n" +
                "                            WHEN genre.name_genre = 'Fantasy' THEN '%fantasy%'\n" +
                "                            ELSE '%' || genre.name_genre || '%'\n" +
                "                        END\n" +
                "                    )\n" +
                "                ))\n" +
                "                OR v.s_genres LIKE '%' || genre.name_genre || '%'\n" +
                "                OR v.genres LIKE '%' || genre.name_genre || '%'\n" +
                "            )\n" +
                "        )) AS number\n" +
                "    FROM genre\n" +
                "    WHERE genre.name_genre NOT IN ('Action & Adventure', 'Sci-Fi & Fantasy')\n" +
                ")\n" +
                "WHERE number > 0\n" +
                "ORDER BY " + mSortOrder;
    }
}
