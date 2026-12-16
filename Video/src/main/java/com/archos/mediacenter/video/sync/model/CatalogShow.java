package com.archos.mediacenter.video.sync.model;

import android.text.TextUtils;
import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.archos.mediacenter.video.sync.TmdbGenreLookup;
import com.google.firebase.firestore.PropertyName;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tier 1: Global Catalog TV Show Document (/catalog/tv_{s_online_id})
 * Fully conforms to documentation/schema/series_schema.js
 */
@Keep
public class CatalogShow {

    @PropertyName("s_online_id")
    public long onlineId;

    @PropertyName("s_imdb_id")
    public String imdbId;

    @PropertyName("s_name")
    public String name;

    public String originalTitle;

    @PropertyName("s_premiered")
    public long premiered;

    @PropertyName("s_rating")
    public float rating;

    @PropertyName("s_plot")
    public String plot;

    @PropertyName("s_content_rating")
    public String contentRating;

    @PropertyName("original_language")
    public String originalLanguage;

    @PropertyName("season_count")
    public int seasonCount;

    @PropertyName("s_actors")
    public String actors;

    @PropertyName("s_directors")
    public String directors;

    @PropertyName("s_genres")
    public String genres;

    @PropertyName("s_studios")
    public String studios;

    public String thumbnail;
    public String posterNoLang;
    public String backdropNoLang;
    public String logo;
    public String releaseDate;
    public String lastAirDate;
    public String status;

    @PropertyName("runtime")
    public long totalRuntimeMinutes;

    @PropertyName("po_large_url")
    public String posterLargeUrl;

    @PropertyName("bd_large_url")
    public String backdropLargeUrl;

    /**
     * Map of Season Number -> Season Details (including episodes)
     */
    @PropertyName("seasons")
    public Map<String, SeasonDetails> seasons = new HashMap<>();

    @PropertyName("last_updated")
    public long lastUpdated;

    public static class SeasonDetails {
        @PropertyName("season_number")
        public int seasonNumber;

        @PropertyName("name")
        public String name;

        @PropertyName("episodes")
        public List<CatalogEpisode> episodes = new ArrayList<>();

        public SeasonDetails() {}
    }

    public CatalogShow() {
        // Required for Firestore deserialization
    }

    /**
     * Finds a specific episode from the nested seasons map
     */
    public CatalogEpisode findEpisode(int season, int episode) {
        if (seasons == null) return null;
        SeasonDetails details = seasons.get(String.valueOf(season));
        if (details != null && details.episodes != null) {
            for (CatalogEpisode ep : details.episodes) {
                if (ep.episode == episode) {
                    return ep;
                }
            }
        }
        return null;
    }

    /**
     * Calculates total series runtime in milliseconds across all seasons and episodes.
     */
    public long getTotalRuntimeMs() {
        long totalMs = 0;
        if (seasons != null && !seasons.isEmpty()) {
            for (SeasonDetails sd : seasons.values()) {
                if (sd != null && sd.episodes != null) {
                    for (CatalogEpisode ep : sd.episodes) {
                        if (ep != null && ep.durationMs > 0) {
                            totalMs += ep.durationMs;
                        }
                    }
                }
            }
        }
        if (totalMs > 0) {
            return totalMs;
        }
        if (totalRuntimeMinutes > 0) {
            return totalRuntimeMinutes * 60 * 1000L;
        }
        return 0;
    }

    @NonNull
    public static CatalogShow fromMap(@Nullable Map<String, Object> map) {
        CatalogShow show = new CatalogShow();
        if (map == null) return show;

        if (map.containsKey("runtime") && map.get("runtime") instanceof Number) {
            show.totalRuntimeMinutes = ((Number) map.get("runtime")).longValue();
        }

        // 1. ID
        Object oId = map.containsKey("id") ? map.get("id")
                : (map.containsKey("onlineId") ? map.get("onlineId") : map.get("s_online_id"));
        if (oId instanceof Number) show.onlineId = ((Number) oId).longValue();

        if (map.containsKey("imdbId")) show.imdbId = String.valueOf(map.get("imdbId"));
        else if (map.containsKey("s_imdb_id")) show.imdbId = String.valueOf(map.get("s_imdb_id"));
        else if (map.containsKey("imdb_id")) show.imdbId = String.valueOf(map.get("imdb_id"));

        if (show.imdbId != null && (show.imdbId.trim().isEmpty() || "null".equalsIgnoreCase(show.imdbId))) {
            show.imdbId = null;
        }

        // Clearlogo Artwork
        if (map.containsKey("logo") && map.get("logo") != null) {
            String lg = String.valueOf(map.get("logo")).trim();
            if (!lg.isEmpty() && !"null".equalsIgnoreCase(lg)) {
                show.logo = lg.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + lg) : lg;
            }
        } else if (map.get("logos") instanceof List) {
            List<?> lList = (List<?>) map.get("logos");
            if (!lList.isEmpty() && lList.get(0) != null) {
                String lStr = String.valueOf(lList.get(0)).trim();
                if (!lStr.isEmpty() && !"null".equalsIgnoreCase(lStr)) {
                    show.logo = lStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + lStr) : lStr;
                }
            }
        }

        // 2. Title & Original Title
        if (map.containsKey("title")) show.name = String.valueOf(map.get("title"));
        else if (map.containsKey("name")) show.name = String.valueOf(map.get("name"));
        else if (map.containsKey("s_name")) show.name = String.valueOf(map.get("s_name"));

        if (map.containsKey("originalTitle")) show.originalTitle = String.valueOf(map.get("originalTitle"));
        else if (map.containsKey("original_name")) show.originalTitle = String.valueOf(map.get("original_name"));

        // 3. Premiered / Release Date
        Object rd = map.get("releaseDate");
        if (rd instanceof String) {
            show.releaseDate = (String) rd;
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                Date parsedDate = sdf.parse((String) rd);
                if (parsedDate != null) show.premiered = parsedDate.getTime();
            } catch (Exception ignored) {}
        } else if (map.containsKey("first_air_date") && map.get("first_air_date") != null) {
            show.releaseDate = String.valueOf(map.get("first_air_date"));
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                Date parsedDate = sdf.parse(show.releaseDate);
                if (parsedDate != null) show.premiered = parsedDate.getTime();
            } catch (Exception ignored) {}
        } else if (map.containsKey("premiered") && map.get("premiered") instanceof Number) {
            show.premiered = ((Number) map.get("premiered")).longValue();
        } else if (map.containsKey("s_premiered") && map.get("s_premiered") instanceof Number) {
            show.premiered = ((Number) map.get("s_premiered")).longValue();
        }

        if (map.containsKey("lastAirDate") && map.get("lastAirDate") != null) {
            show.lastAirDate = String.valueOf(map.get("lastAirDate"));
        } else if (map.containsKey("last_air_date") && map.get("last_air_date") != null) {
            show.lastAirDate = String.valueOf(map.get("last_air_date"));
        }

        if (map.containsKey("status") && map.get("status") != null) {
            show.status = String.valueOf(map.get("status"));
        }

        // 4. Rating
        Object rat = map.containsKey("rating") ? map.get("rating")
                : (map.containsKey("voteAverage") ? map.get("voteAverage") : map.get("s_rating"));
        if (rat instanceof Number) show.rating = ((Number) rat).floatValue();

        // 5. Overview / Plot
        if (map.containsKey("overview")) show.plot = String.valueOf(map.get("overview"));
        else if (map.containsKey("plot")) show.plot = String.valueOf(map.get("plot"));
        else if (map.containsKey("s_plot")) show.plot = String.valueOf(map.get("s_plot"));

        // 6. Artwork (Thumbnail for cards/home; PosterNoLang & BackdropNoLang for dedicated screens)
        String poster = null;
        if (map.containsKey("thumbnail") && map.get("thumbnail") != null && !String.valueOf(map.get("thumbnail")).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(map.get("thumbnail")))) {
            poster = String.valueOf(map.get("thumbnail"));
        } else if (map.containsKey("poster_path") && map.get("poster_path") != null && !String.valueOf(map.get("poster_path")).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(map.get("poster_path")))) {
            poster = String.valueOf(map.get("poster_path"));
        } else if (map.containsKey("posterLargeUrl") && map.get("posterLargeUrl") != null) {
            poster = String.valueOf(map.get("posterLargeUrl"));
        } else if (map.containsKey("s_po_large_url") && map.get("s_po_large_url") != null) {
            poster = String.valueOf(map.get("s_po_large_url"));
        } else if (map.containsKey("po_large_url") && map.get("po_large_url") != null) {
            poster = String.valueOf(map.get("po_large_url"));
        }
        if (poster != null && !poster.isEmpty() && !"null".equalsIgnoreCase(poster)) {
            show.thumbnail = poster.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + poster) : poster;
            show.posterLargeUrl = show.thumbnail;
        }

        if (map.containsKey("posterNoLang") && map.get("posterNoLang") != null && !String.valueOf(map.get("posterNoLang")).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(map.get("posterNoLang")))) {
            String pNoLang = String.valueOf(map.get("posterNoLang"));
            show.posterNoLang = pNoLang.startsWith("/") ? ("https://image.tmdb.org/t/p/w780" + pNoLang) : pNoLang;
        }

        String backdrop = null;
        if (map.containsKey("backdropNoLang") && map.get("backdropNoLang") != null && !String.valueOf(map.get("backdropNoLang")).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(map.get("backdropNoLang")))) {
            backdrop = String.valueOf(map.get("backdropNoLang"));
        } else if (map.containsKey("backdrop_path") && map.get("backdrop_path") != null) {
            backdrop = String.valueOf(map.get("backdrop_path"));
        } else if (map.containsKey("backdropLargeUrl") && map.get("backdropLargeUrl") != null) {
            backdrop = String.valueOf(map.get("backdropLargeUrl"));
        } else if (map.containsKey("bd_large_url") && map.get("bd_large_url") != null) {
            backdrop = String.valueOf(map.get("bd_large_url"));
        }
        if (backdrop != null && !backdrop.isEmpty() && !"null".equalsIgnoreCase(backdrop)) {
            show.backdropNoLang = backdrop.startsWith("/") ? ("https://image.tmdb.org/t/p/w1280" + backdrop) : backdrop;
            show.backdropLargeUrl = show.backdropNoLang;
        }

        // 7. Genres (Map genreIds -> human-readable names via TmdbGenreLookup)
        if (map.containsKey("genreIds") && map.get("genreIds") instanceof List) {
            show.genres = TmdbGenreLookup.formatGenreIds((List<?>) map.get("genreIds"));
        } else if (map.containsKey("genres")) {
            Object gObj = map.get("genres");
            if (gObj instanceof List) {
                List<?> gList = (List<?>) gObj;
                List<String> names = new ArrayList<>();
                for (Object item : gList) {
                    if (item instanceof String) names.add((String) item);
                    else if (item instanceof Map) {
                        Object nameVal = ((Map<?, ?>) item).get("name");
                        if (nameVal != null) names.add(String.valueOf(nameVal));
                    }
                }
                show.genres = TextUtils.join(", ", names);
            } else if (gObj != null) {
                show.genres = String.valueOf(gObj);
            }
        } else if (map.containsKey("s_genres")) {
            show.genres = String.valueOf(map.get("s_genres"));
        }

        // 8. Certifications / Content Rating
        if (map.containsKey("certifications") && map.get("certifications") instanceof Map) {
            Map<?, ?> certMap = (Map<?, ?>) map.get("certifications");
            if (certMap.containsKey("US")) {
                show.contentRating = String.valueOf(certMap.get("US"));
            } else if (!certMap.isEmpty()) {
                show.contentRating = String.valueOf(certMap.values().iterator().next());
            }
        } else if (map.containsKey("contentRating")) {
            show.contentRating = String.valueOf(map.get("contentRating"));
        } else if (map.containsKey("s_content_rating")) {
            show.contentRating = String.valueOf(map.get("s_content_rating"));
        }

        // 9. Cast & Creators
        if (map.containsKey("cast") && map.get("cast") instanceof List) {
            List<?> castList = (List<?>) map.get("cast");
            List<String> actorNames = new ArrayList<>();
            List<String> directorNames = new ArrayList<>();
            for (Object item : castList) {
                if (item instanceof Map) {
                    Map<?, ?> pMap = (Map<?, ?>) item;
                    String pName = pMap.containsKey("name") ? String.valueOf(pMap.get("name")) : null;
                    String charRole = pMap.containsKey("character") ? String.valueOf(pMap.get("character")) : "";
                    if (pName != null && !pName.isEmpty()) {
                        if ("Creator".equalsIgnoreCase(charRole) || "Director".equalsIgnoreCase(charRole)) {
                            directorNames.add(pName);
                        } else {
                            actorNames.add(pName);
                        }
                    }
                }
            }
            if (!directorNames.isEmpty()) show.directors = TextUtils.join(", ", directorNames);
            if (!actorNames.isEmpty()) show.actors = TextUtils.join(", ", actorNames);
        } else {
            if (map.containsKey("actors")) show.actors = String.valueOf(map.get("actors"));
            else if (map.containsKey("s_actors")) show.actors = String.valueOf(map.get("s_actors"));
            if (map.containsKey("directors")) show.directors = String.valueOf(map.get("directors"));
            else if (map.containsKey("s_directors")) show.directors = String.valueOf(map.get("s_directors"));
        }

        if (map.containsKey("studios")) show.studios = String.valueOf(map.get("studios"));
        else if (map.containsKey("s_studios")) show.studios = String.valueOf(map.get("s_studios"));

        if (map.containsKey("originalLanguage")) show.originalLanguage = String.valueOf(map.get("originalLanguage"));
        else if (map.containsKey("original_language")) show.originalLanguage = String.valueOf(map.get("original_language"));

        // 10. Number of Seasons
        if (map.containsKey("numberOfSeasons") && map.get("numberOfSeasons") instanceof Number) {
            show.seasonCount = ((Number) map.get("numberOfSeasons")).intValue();
        } else if (map.containsKey("season_count") && map.get("season_count") instanceof Number) {
            show.seasonCount = ((Number) map.get("season_count")).intValue();
        }

        // 11. Parse Seasons (Supports both series_schema.js List and legacy Map)
        Object seasonsObj = map.get("seasons");
        if (seasonsObj instanceof List) {
            List<?> sList = (List<?>) seasonsObj;
            for (Object sItem : sList) {
                if (sItem instanceof Map) {
                    Map<String, Object> sData = (Map<String, Object>) sItem;
                    SeasonDetails details = new SeasonDetails();
                    Object sn = sData.containsKey("seasonNumber") ? sData.get("seasonNumber") : sData.get("season_number");
                    if (sn instanceof Number) details.seasonNumber = ((Number) sn).intValue();
                    Object sNameObj = sData.containsKey("name") ? sData.get("name") : null;
                    if (sNameObj != null && !String.valueOf(sNameObj).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(sNameObj))) {
                        details.name = String.valueOf(sNameObj);
                    } else {
                        details.name = "Season " + details.seasonNumber;
                    }

                    Object eps = sData.get("episodes");
                    if (eps instanceof List) {
                        for (Object epObj : (List<?>) eps) {
                            if (epObj instanceof Map) {
                                CatalogEpisode ep = CatalogEpisode.fromMap((Map<String, Object>) epObj);
                                if (ep.season == 0) ep.season = details.seasonNumber;
                                details.episodes.add(ep);
                            }
                        }
                    }
                    show.seasons.put(String.valueOf(details.seasonNumber), details);
                }
            }
        } else if (seasonsObj instanceof Map) {
            Map<?, ?> sMap = (Map<?, ?>) seasonsObj;
            for (Map.Entry<?, ?> entry : sMap.entrySet()) {
                String sKey = String.valueOf(entry.getKey());
                if (entry.getValue() instanceof Map) {
                    Map<String, Object> sData = (Map<String, Object>) entry.getValue();
                    SeasonDetails details = new SeasonDetails();
                    Object sn = sData.containsKey("season_number") ? sData.get("season_number") : sData.get("seasonNumber");
                    if (sn instanceof Number) details.seasonNumber = ((Number) sn).intValue();
                    Object sNameObj = sData.containsKey("name") ? sData.get("name") : null;
                    if (sNameObj != null && !String.valueOf(sNameObj).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(sNameObj))) {
                        details.name = String.valueOf(sNameObj);
                    } else {
                        details.name = "Season " + details.seasonNumber;
                    }
                    Object eps = sData.get("episodes");
                    if (eps instanceof List) {
                        for (Object epObj : (List<?>) eps) {
                            if (epObj instanceof Map) {
                                details.episodes.add(CatalogEpisode.fromMap((Map<String, Object>) epObj));
                            }
                        }
                    }
                    show.seasons.put(sKey, details);
                }
            }
        }

        if (show.seasonCount == 0 && !show.seasons.isEmpty()) {
            show.seasonCount = show.seasons.size();
        }

        return show;
    }
}
