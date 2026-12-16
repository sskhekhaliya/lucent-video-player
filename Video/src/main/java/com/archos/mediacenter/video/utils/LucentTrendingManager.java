// Copyright 2026 Lucent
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

package com.archos.mediacenter.video.utils;

import com.archos.mediacenter.video.sync.TmdbCatalogClient;

import android.os.Handler;
import android.os.Looper;

import com.archos.mediacenter.video.browser.adapters.object.Base;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.adapters.object.Video;

import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages fetching, caching, and ranking movies and TV shows for the Lucent Home Carousel
 * using the TMDb priority ladder:
 * 1. Trending Today (TMDb /trending/movie/day & /trending/tv/day)
 * 2. Trending Weekly (TMDb /trending/movie/week & /trending/tv/week)
 * 3. What's Popular for Streaming (TMDb /discover/movie & /tv/popular)
 * 4. Top Rated in user's library (Movies & TV shows)
 * 5. Fallback from Recently Added or any remaining library items
 */
public class LucentTrendingManager {

    private static final Logger log = LoggerFactory.getLogger(LucentTrendingManager.class);
    private static final String TMDB_API_KEY = ""; // Read from local.properties / R.string.tmdb_api_key at build time
    private static final long CACHE_TTL_MS = 6 * 3600 * 1000L; // 6 hours

    private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor();
    private static final Handler sMainHandler = new Handler(Looper.getMainLooper());

    private static volatile List<Long> sTrendingDayIds = null;
    private static volatile List<Long> sTrendingWeekIds = null;
    private static volatile List<Long> sPopularStreamingIds = null;
    private static volatile List<Long> sTrendingTvDayIds = null;
    private static volatile List<Long> sTrendingTvWeekIds = null;
    private static volatile List<Long> sPopularTvIds = null;
    private static volatile long sLastFetchTime = 0;
    private static volatile boolean sIsFetching = false;
    private static final String PREF_NAME = "lucent_trending_prefs";
    private static volatile boolean sInitializedFromDisk = false;

    private LucentTrendingManager() {}

    public static void initFromDisk(android.content.Context context) {
        if (sInitializedFromDisk || context == null) return;
        sInitializedFromDisk = true;
        try {
            android.content.SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE);
            sLastFetchTime = sp.getLong("last_fetch_time", 0);
            if (System.currentTimeMillis() - sLastFetchTime < CACHE_TTL_MS) {
                sTrendingDayIds = decodeIds(sp.getString("day_movies", null));
                sTrendingWeekIds = decodeIds(sp.getString("week_movies", null));
                sPopularStreamingIds = decodeIds(sp.getString("pop_movies", null));
                sTrendingTvDayIds = decodeIds(sp.getString("day_tv", null));
                sTrendingTvWeekIds = decodeIds(sp.getString("week_tv", null));
                sPopularTvIds = decodeIds(sp.getString("pop_tv", null));
            }
        } catch (Throwable t) {
            log.warn("initFromDisk error", t);
        }
    }

    private static void saveToDisk(android.content.Context context) {
        if (context == null) return;
        try {
            android.content.SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE);
            sp.edit()
                    .putLong("last_fetch_time", sLastFetchTime)
                    .putString("day_movies", encodeIds(sTrendingDayIds))
                    .putString("week_movies", encodeIds(sTrendingWeekIds))
                    .putString("pop_movies", encodeIds(sPopularStreamingIds))
                    .putString("day_tv", encodeIds(sTrendingTvDayIds))
                    .putString("week_tv", encodeIds(sTrendingTvWeekIds))
                    .putString("pop_tv", encodeIds(sPopularTvIds))
                    .apply();
        } catch (Throwable t) {
            log.warn("saveToDisk error", t);
        }
    }

    private static String encodeIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(ids.get(i));
        }
        return sb.toString();
    }

    private static List<Long> decodeIds(String str) {
        if (str == null || str.trim().isEmpty()) return null;
        List<Long> list = new ArrayList<>();
        for (String part : str.split(",")) {
            try {
                long val = Long.parseLong(part.trim());
                if (val > 0) list.add(val);
            } catch (Exception ignored) {}
        }
        return list.isEmpty() ? null : list;
    }

    public static boolean isCached() {
        return sTrendingDayIds != null && sTrendingWeekIds != null && sPopularStreamingIds != null
                && sTrendingTvDayIds != null && sTrendingTvWeekIds != null && sPopularTvIds != null
                && (System.currentTimeMillis() - sLastFetchTime < CACHE_TTL_MS);
    }

    public static void ensureTrendingDataAsync(Runnable onComplete) {
        ensureTrendingDataAsync(null, onComplete);
    }

    /**
     * Triggers background fetch of TMDb trending & popular lists if cache is expired or empty.
     * When completed, calls onComplete on main thread.
     */
    public static void ensureTrendingDataAsync(android.content.Context context, Runnable onComplete) {
        if (context != null) {
            initFromDisk(context);
        }
        if (isCached()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        if (sIsFetching) return;
        sIsFetching = true;

        sExecutor.execute(() -> {
            try {
                // 1. Movies Trending Today
                String urlDay = "https://api.themoviedb.org/3/trending/movie/day?api_key=" + TMDB_API_KEY;
                List<Long> day = fetchTmdbIds(urlDay);

                // 2. Movies Trending Weekly
                String urlWeek = "https://api.themoviedb.org/3/trending/movie/week?api_key=" + TMDB_API_KEY;
                List<Long> week = fetchTmdbIds(urlWeek);

                // 3. Movies Popular on Streaming (digital/flatrate, all except purely in theatre)
                String urlPopular = "https://api.themoviedb.org/3/discover/movie?api_key=" + TMDB_API_KEY
                        + "&sort_by=popularity.desc&watch_region=US&with_watch_monetization_types=flatrate|buy|rent";
                List<Long> popular = fetchTmdbIds(urlPopular);

                // 4. TV Trending Today
                String urlTvDay = "https://api.themoviedb.org/3/trending/tv/day?api_key=" + TMDB_API_KEY;
                List<Long> tvDay = fetchTmdbIds(urlTvDay);

                // 5. TV Trending Weekly
                String urlTvWeek = "https://api.themoviedb.org/3/trending/tv/week?api_key=" + TMDB_API_KEY;
                List<Long> tvWeek = fetchTmdbIds(urlTvWeek);

                // 6. TV Popular
                String urlTvPopular = "https://api.themoviedb.org/3/tv/popular?api_key=" + TMDB_API_KEY;
                List<Long> tvPopular = fetchTmdbIds(urlTvPopular);

                if (day != null && !day.isEmpty()) sTrendingDayIds = day;
                if (week != null && !week.isEmpty()) sTrendingWeekIds = week;
                if (popular != null && !popular.isEmpty()) sPopularStreamingIds = popular;
                if (tvDay != null && !tvDay.isEmpty()) sTrendingTvDayIds = tvDay;
                if (tvWeek != null && !tvWeek.isEmpty()) sTrendingTvWeekIds = tvWeek;
                if (tvPopular != null && !tvPopular.isEmpty()) sPopularTvIds = tvPopular;

                sLastFetchTime = System.currentTimeMillis();
                if (context != null) {
                    saveToDisk(context);
                }
                log.info("ensureTrendingDataAsync: successfully fetched movies(day={} week={} popular={}) tv(day={} week={} popular={})",
                        sTrendingDayIds != null ? sTrendingDayIds.size() : 0,
                        sTrendingWeekIds != null ? sTrendingWeekIds.size() : 0,
                        sPopularStreamingIds != null ? sPopularStreamingIds.size() : 0,
                        sTrendingTvDayIds != null ? sTrendingTvDayIds.size() : 0,
                        sTrendingTvWeekIds != null ? sTrendingTvWeekIds.size() : 0,
                        sPopularTvIds != null ? sPopularTvIds.size() : 0);
            } catch (Throwable t) {
                log.warn("ensureTrendingDataAsync: error fetching TMDb data", t);
            } finally {
                sIsFetching = false;
                if (onComplete != null) {
                    sMainHandler.post(onComplete);
                }
            }
        });
    }

    private static List<Long> fetchTmdbIds(String urlString) {
        List<Long> ids = new ArrayList<>();
        try {
            JSONObject json = TmdbCatalogClient.fetchJson(urlString);
            if (json != null) {
                JSONArray results = json.optJSONArray("results");
                if (results != null) {
                    for (int i = 0; i < results.length(); i++) {
                        JSONObject item = results.optJSONObject(i);
                        if (item != null) {
                            long id = item.optLong("id", -1);
                            if (id > 0) ids.add(id);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            log.warn("fetchTmdbIds error for {}: {}", urlString, t.getMessage());
        }
        return ids;
    }

    /**
     * Backward-compatible overload without libraryTvshows or topRatedList.
     */
    public static List<Base> selectHeroCandidates(List<Video> libraryMovies, List<Object> recentlyAdded, int targetCount) {
        return selectHeroCandidates(libraryMovies, null, null, recentlyAdded, targetCount);
    }

    /**
     * Backward-compatible overload without libraryTvshows.
     */
    public static List<Base> selectHeroCandidates(List<Video> libraryMovies, List<Video> topRatedList, List<Object> recentlyAdded, int targetCount) {
        return selectHeroCandidates(libraryMovies, null, topRatedList, recentlyAdded, targetCount);
    }

    /**
     * Selects up to targetCount (default 8) movies and TV shows from the user's library using the priority ladder:
     * 1. Trending Today (TMDb /trending/movie/day & /trending/tv/day)
     * 2. Trending Weekly (TMDb /trending/movie/week & /trending/tv/week)
     * 3. What's Popular for Streaming (TMDb /discover/movie & /tv/popular)
     * 4. Top Rated in User's Library (from topRatedList, libraryTvshows, and libraryMovies sorted by rating DESC)
     * 5. Fallback from Recently Added
     * 6. Fallback from any remaining library media
     */
    public static List<Base> selectHeroCandidates(
            List<Video> libraryMovies,
            List<Tvshow> libraryTvshows,
            List<?> topRatedList,
            List<Object> recentlyAdded,
            int targetCount) {
        List<Base> candidates = new ArrayList<>();
        Set<String> addedKeys = new HashSet<>();

        List<Long> dayMovies = sTrendingDayIds;
        List<Long> weekMovies = sTrendingWeekIds;
        List<Long> popularMovies = sPopularStreamingIds;

        List<Long> dayTv = sTrendingTvDayIds;
        List<Long> weekTv = sTrendingTvWeekIds;
        List<Long> popularTv = sPopularTvIds;

        java.util.function.Predicate<Base> tryAdd = item -> {
            if (item == null) return false;
            String key = getItemKey(item);
            if (addedKeys.add(key)) {
                candidates.add(item);
                return true;
            }
            return false;
        };

        // Ladder Step 1: Trending Today (interleave movies & tv shows)
        int maxDay = Math.max(dayMovies != null ? dayMovies.size() : 0, dayTv != null ? dayTv.size() : 0);
        for (int i = 0; i < maxDay; i++) {
            if (dayMovies != null && i < dayMovies.size() && libraryMovies != null) {
                long tmdbId = dayMovies.get(i);
                for (Video v : libraryMovies) {
                    if (v != null && v.hasScraperData() && getOnlineId(v) == tmdbId) {
                        if (tryAdd.test(v) && candidates.size() >= targetCount) return candidates;
                    }
                }
            }
            if (dayTv != null && i < dayTv.size() && libraryTvshows != null) {
                long tmdbId = dayTv.get(i);
                for (Tvshow s : libraryTvshows) {
                    if (s != null && getOnlineId(s) == tmdbId) {
                        if (tryAdd.test(s) && candidates.size() >= targetCount) return candidates;
                    }
                }
            }
        }

        // Ladder Step 2: Trending Weekly (interleave movies & tv shows)
        int maxWeek = Math.max(weekMovies != null ? weekMovies.size() : 0, weekTv != null ? weekTv.size() : 0);
        for (int i = 0; i < maxWeek; i++) {
            if (weekMovies != null && i < weekMovies.size() && libraryMovies != null) {
                long tmdbId = weekMovies.get(i);
                for (Video v : libraryMovies) {
                    if (v != null && v.hasScraperData() && getOnlineId(v) == tmdbId) {
                        if (tryAdd.test(v) && candidates.size() >= targetCount) return candidates;
                    }
                }
            }
            if (weekTv != null && i < weekTv.size() && libraryTvshows != null) {
                long tmdbId = weekTv.get(i);
                for (Tvshow s : libraryTvshows) {
                    if (s != null && getOnlineId(s) == tmdbId) {
                        if (tryAdd.test(s) && candidates.size() >= targetCount) return candidates;
                    }
                }
            }
        }

        // Ladder Step 3: What's Popular for Streaming / Popular TV Shows
        int maxPop = Math.max(popularMovies != null ? popularMovies.size() : 0, popularTv != null ? popularTv.size() : 0);
        for (int i = 0; i < maxPop; i++) {
            if (popularMovies != null && i < popularMovies.size() && libraryMovies != null) {
                long tmdbId = popularMovies.get(i);
                for (Video v : libraryMovies) {
                    if (v != null && v.hasScraperData() && getOnlineId(v) == tmdbId) {
                        if (tryAdd.test(v) && candidates.size() >= targetCount) return candidates;
                    }
                }
            }
            if (popularTv != null && i < popularTv.size() && libraryTvshows != null) {
                long tmdbId = popularTv.get(i);
                for (Tvshow s : libraryTvshows) {
                    if (s != null && getOnlineId(s) == tmdbId) {
                        if (tryAdd.test(s) && candidates.size() >= targetCount) return candidates;
                    }
                }
            }
        }

        // Ladder Step 4: Top Rated in User's Library (Movies & TV Shows)
        List<Base> topPool = new ArrayList<>();
        if (topRatedList != null) {
            for (Object obj : topRatedList) {
                if (obj instanceof Base b) {
                    topPool.add(b);
                }
            }
        }
        if (libraryMovies != null) {
            for (Video v : libraryMovies) {
                if (v != null && v.hasScraperData() && !addedKeys.contains(getItemKey(v))) {
                    topPool.add(v);
                }
            }
        }
        if (libraryTvshows != null) {
            for (Tvshow s : libraryTvshows) {
                if (s != null && s.getRating() > 0 && !addedKeys.contains(getItemKey(s))) {
                    topPool.add(s);
                }
            }
        }
        topPool.sort((b1, b2) -> Float.compare(getEffectiveRating(b2), getEffectiveRating(b1)));
        for (Base item : topPool) {
            if (tryAdd.test(item) && candidates.size() >= targetCount) return candidates;
        }

        // Ladder Step 5: Fallback to Recently Added
        if (recentlyAdded != null) {
            for (Object obj : recentlyAdded) {
                if (obj instanceof Base) {
                    Base b = (Base) obj;
                    if (tryAdd.test(b) && candidates.size() >= targetCount) return candidates;
                }
            }
        }

        // Ladder Step 6: Any remaining library items
        if (libraryTvshows != null) {
            for (Tvshow s : libraryTvshows) {
                if (tryAdd.test(s) && candidates.size() >= targetCount) return candidates;
            }
        }
        if (libraryMovies != null) {
            for (Video v : libraryMovies) {
                if (tryAdd.test(v) && candidates.size() >= targetCount) return candidates;
            }
        }

        return candidates;
    }

    private static long getOnlineId(Base item) {
        if (item instanceof Movie) {
            return ((Movie) item).getOnlineId();
        } else if (item instanceof Tvshow) {
            return ((Tvshow) item).getOnlineId();
        } else if (item instanceof Episode) {
            return ((Episode) item).getOnlineId();
        }
        return -1;
    }

    public static String getItemKey(Base item) {
        if (item instanceof Tvshow) {
            return "s_" + ((Tvshow) item).getTvshowId();
        } else if (item instanceof Video) {
            return "v_" + ((Video) item).getId();
        }
        return item.getClass().getSimpleName() + "_" + item.hashCode();
    }

    private static float getEffectiveRating(Base item) {
        if (item instanceof Movie) {
            return ((Movie) item).getRating();
        } else if (item instanceof Tvshow) {
            return ((Tvshow) item).getRating();
        }
        return 0f;
    }
}
