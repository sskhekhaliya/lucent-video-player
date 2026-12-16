package com.archos.mediacenter.video.sync.model;

import android.text.TextUtils;
import androidx.annotation.Keep;
import com.archos.mediacenter.video.sync.TmdbGenreLookup;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tier 1: Global Catalog Movie Document (/catalog/movie_{id})
 * Fully conforms to documentation/schema/Movie.js
 */
@Keep
public class CatalogMovie {

    public long onlineId;
    public String imdbId;
    public String name;
    public String originalTitle;
    public int year;
    public long releaseDate;
    public float rating;
    public String plot;
    public String contentRating;
    public String originalLanguage;
    public String titleLanguage;
    public Long collectionId;
    public String collectionName;
    public String collectionPoster;
    public String collectionBackdrop;
    public String actors;
    public String directors;
    public String writers;
    public String genres;
    public String studios;
    public String thumbnail;
    public String posterNoLang;
    public String backdropNoLang;
    public String logo;
    public String posterLargeUrl;
    public String backdropLargeUrl;
    public long durationMs;
    public long lastUpdated;

    public CatalogMovie() {
        // Default constructor
    }

    public static CatalogMovie fromMap(Map<String, Object> map) {
        if (map == null) return null;
        CatalogMovie m = new CatalogMovie();

        // 1. ID
        Object oId = map.containsKey("id") ? map.get("id")
                : (map.containsKey("onlineId") ? map.get("onlineId") : map.get("m_online_id"));
        if (oId instanceof Number) m.onlineId = ((Number) oId).longValue();

        // 2. Title & Original Title
        Object nm = map.containsKey("title") ? map.get("title")
                : (map.containsKey("name") ? map.get("name") : map.get("m_name"));
        if (nm != null) m.name = String.valueOf(nm);

        Object oTitle = map.containsKey("originalTitle") ? map.get("originalTitle") : map.get("original_title");
        if (oTitle != null) m.originalTitle = String.valueOf(oTitle);

        // 3. Overview / Plot
        Object pl = map.containsKey("overview") ? map.get("overview")
                : (map.containsKey("plot") ? map.get("plot") : map.get("m_plot"));
        if (pl != null) m.plot = String.valueOf(pl);

        // 4. Release Date & Year
        Object rd = map.get("releaseDate");
        if (rd instanceof String) {
            String rdStr = (String) rd;
            if (rdStr.length() >= 4) {
                try {
                    m.year = Integer.parseInt(rdStr.substring(0, 4));
                } catch (Exception ignored) {}
            }
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                Date parsedDate = sdf.parse(rdStr);
                if (parsedDate != null) m.releaseDate = parsedDate.getTime();
            } catch (Exception ignored) {}
        } else if (rd instanceof Number) {
            m.releaseDate = ((Number) rd).longValue();
        }

        if (m.year == 0) {
            Object yr = map.containsKey("year") ? map.get("year") : map.get("m_year");
            if (yr instanceof Number) m.year = ((Number) yr).intValue();
        }
        if (m.year == 0 && m.releaseDate > 0) {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTimeInMillis(m.releaseDate > 10000000000L ? m.releaseDate : m.releaseDate * 1000L);
            m.year = cal.get(java.util.Calendar.YEAR);
        }

        // 5. Rating
        Object rt = map.containsKey("rating") ? map.get("rating")
                : (map.containsKey("voteAverage") ? map.get("voteAverage")
                        : (map.containsKey("vote_average") ? map.get("vote_average") : map.get("m_rating")));
        if (rt instanceof Number) m.rating = ((Number) rt).floatValue();

        // 6. Runtime & Duration
        Object dur = map.containsKey("durationMs") ? map.get("durationMs") : map.get("duration");
        if (dur instanceof Number) {
            m.durationMs = ((Number) dur).longValue();
        } else if (map.containsKey("runtime") && map.get("runtime") instanceof Number) {
            m.durationMs = ((Number) map.get("runtime")).longValue() * 60 * 1000L;
        }

        // 7. Artwork (Thumbnail for cards/home; PosterNoLang & BackdropNoLang for dedicated screens)
        String poster = null;
        if (map.containsKey("thumbnail") && map.get("thumbnail") != null && !String.valueOf(map.get("thumbnail")).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(map.get("thumbnail")))) {
            poster = String.valueOf(map.get("thumbnail"));
        } else if (map.containsKey("poster_path") && map.get("poster_path") != null && !String.valueOf(map.get("poster_path")).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(map.get("poster_path")))) {
            poster = String.valueOf(map.get("poster_path"));
        } else if (map.containsKey("posterLargeUrl") && map.get("posterLargeUrl") != null) {
            poster = String.valueOf(map.get("posterLargeUrl"));
        } else if (map.containsKey("po_large_url") && map.get("po_large_url") != null) {
            poster = String.valueOf(map.get("po_large_url"));
        }

        if (poster != null && !poster.isEmpty() && !"null".equalsIgnoreCase(poster)) {
            m.thumbnail = poster.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + poster) : poster;
            m.posterLargeUrl = m.thumbnail;
        }

        if (map.containsKey("posterNoLang") && map.get("posterNoLang") != null && !String.valueOf(map.get("posterNoLang")).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(map.get("posterNoLang")))) {
            String pNoLang = String.valueOf(map.get("posterNoLang"));
            m.posterNoLang = pNoLang.startsWith("/") ? ("https://image.tmdb.org/t/p/w780" + pNoLang) : pNoLang;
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
            m.backdropNoLang = backdrop.startsWith("/") ? ("https://image.tmdb.org/t/p/w1280" + backdrop) : backdrop;
            m.backdropLargeUrl = m.backdropNoLang;
        }

        // 8. Genres (Map genreIds -> human-readable names via TmdbGenreLookup)
        if (map.containsKey("genreIds") && map.get("genreIds") instanceof List) {
            m.genres = TmdbGenreLookup.formatGenreIds((List<?>) map.get("genreIds"));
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
                m.genres = TextUtils.join(", ", names);
            } else if (gObj != null) {
                m.genres = String.valueOf(gObj);
            }
        }

        // 9. Certifications / Content Rating
        if (map.containsKey("certifications") && map.get("certifications") instanceof Map) {
            Map<?, ?> certMap = (Map<?, ?>) map.get("certifications");
            if (certMap.containsKey("US")) {
                m.contentRating = String.valueOf(certMap.get("US"));
            } else if (!certMap.isEmpty()) {
                m.contentRating = String.valueOf(certMap.values().iterator().next());
            }
        } else {
            Object cr = map.containsKey("contentRating") ? map.get("contentRating") : map.get("m_content_rating");
            if (cr != null) m.contentRating = String.valueOf(cr);
        }

        // 10. Cast & Directors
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
                        if ("Director".equalsIgnoreCase(charRole)) {
                            directorNames.add(pName);
                        } else {
                            actorNames.add(pName);
                        }
                    }
                }
            }
            if (!directorNames.isEmpty()) m.directors = TextUtils.join(", ", directorNames);
            if (!actorNames.isEmpty()) m.actors = TextUtils.join(", ", actorNames);
        } else {
            if (map.containsKey("actors")) m.actors = String.valueOf(map.get("actors"));
            if (map.containsKey("directors")) m.directors = String.valueOf(map.get("directors"));
        }

        // 11. Belongs to Collection
        Object btc = map.containsKey("belongsToCollection") ? map.get("belongsToCollection") : map.get("belongs_to_collection");
        if (btc instanceof Map) {
            Map<?, ?> coll = (Map<?, ?>) btc;
            Object cId = coll.get("id");
            if (cId instanceof Number) {
                m.collectionId = ((Number) cId).longValue();
            } else if (cId != null) {
                try { m.collectionId = Long.parseLong(String.valueOf(cId)); } catch (Exception ignored) {}
            }
            if (coll.get("name") != null) m.collectionName = String.valueOf(coll.get("name"));
            Object pPath = coll.containsKey("posterPath") ? coll.get("posterPath") : coll.get("poster_path");
            if (pPath != null) m.collectionPoster = String.valueOf(pPath);
            Object bPath = coll.containsKey("backdropPath") ? coll.get("backdropPath") : coll.get("backdrop_path");
            if (bPath != null) m.collectionBackdrop = String.valueOf(bPath);
        } else if (map.containsKey("collectionId")) {
            Object cid = map.get("collectionId");
            if (cid instanceof Number) {
                m.collectionId = ((Number) cid).longValue();
            } else if (cid != null) {
                try { m.collectionId = Long.parseLong(String.valueOf(cid)); } catch (Exception ignored) {}
            }
            if (map.get("collectionName") != null) m.collectionName = String.valueOf(map.get("collectionName"));
        }

        // 12. Original Language
        Object ol = map.containsKey("originalLanguage") ? map.get("originalLanguage") : map.get("original_language");
        if (ol != null) m.originalLanguage = String.valueOf(ol);

        // 13. IMDb ID
        Object imdb = map.containsKey("imdbId") ? map.get("imdbId")
                : (map.containsKey("imdb_id") ? map.get("imdb_id") : map.get("m_imdb_id"));
        if (imdb != null && !String.valueOf(imdb).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(imdb))) {
            m.imdbId = String.valueOf(imdb).trim();
        }

        // 14. Clearlogo Artwork
        if (map.containsKey("logo") && map.get("logo") != null) {
            String lg = String.valueOf(map.get("logo")).trim();
            if (!lg.isEmpty() && !"null".equalsIgnoreCase(lg)) {
                m.logo = lg.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + lg) : lg;
            }
        } else if (map.get("logos") instanceof List) {
            List<?> lList = (List<?>) map.get("logos");
            if (!lList.isEmpty() && lList.get(0) != null) {
                String lStr = String.valueOf(lList.get(0)).trim();
                if (!lStr.isEmpty() && !"null".equalsIgnoreCase(lStr)) {
                    m.logo = lStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + lStr) : lStr;
                }
            }
        }

        return m;
    }
}
