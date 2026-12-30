package com.archos.mediacenter.video.sync;

import android.content.Context;
import android.net.Uri;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import com.archos.mediascraper.LucentDns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Client-side TMDb Scraper helper that constructs catalog documents
 * strictly matching documentation/schema/Movie.js & series_schema.js.
 */
public class TmdbCatalogClient {

    private static final String TAG = "TmdbCatalogClient";
    private static final String DEFAULT_API_KEY = "04c35731a5ee918f014970082a0088b1";

    private static final OkHttpClient sHttpClient = new OkHttpClient.Builder()
            .dns(LucentDns.getInstance())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build();

    public static OkHttpClient getHttpClient() {
        return sHttpClient;
    }

    @NonNull
    public static String getTmdbApiKey(@NonNull Context context) {
        try {
            int resId = context.getResources().getIdentifier("tmdb_api_key", "string", context.getPackageName());
            if (resId != 0) {
                String key = context.getString(resId);
                if (key != null && !key.trim().isEmpty() && !key.contains("your_")) {
                    return key.trim();
                }
            }
        } catch (Throwable ignored) {}
        return DEFAULT_API_KEY;
    }

    @Nullable
    public static JSONObject fetchJson(@NonNull String url) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "Lucent-Android-Player")
                .build();
        try (Response response = sHttpClient.newCall(request).execute()) {
            if (response.isSuccessful() && response.body() != null) {
                String jsonStr = response.body().string();
                return new JSONObject(jsonStr);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error fetching URL: " + url + " - " + t.getMessage());
        }
        return null;
    }

    /**
     * Searches TMDb for a movie and returns the TMDb movie ID, or null if not found.
     */
    @Nullable
    public static Long searchMovie(@NonNull String title, @Nullable Integer year, @NonNull String apiKey) {
        try {
            String encodedTitle = Uri.encode(title);
            String url = "https://api.themoviedb.org/3/search/movie?api_key=" + apiKey
                    + "&query=" + encodedTitle + "&include_adult=false";
            if (year != null && year > 0) {
                url += "&primary_release_year=" + year + "&year=" + year;
            }
            JSONObject res = fetchJson(url);
            if (res != null && res.has("results")) {
                JSONArray results = res.getJSONArray("results");
                if (results.length() > 0) {
                    if (year != null && year > 0) {
                        for (int i = 0; i < results.length(); i++) {
                            JSONObject item = results.getJSONObject(i);
                            String rd = item.optString("release_date", "");
                            if (rd.startsWith(String.valueOf(year))) {
                                return item.optLong("id");
                            }
                        }
                    }
                    return results.getJSONObject(0).optLong("id");
                }
            }
            if (year != null && year > 0) {
                // Retry without year
                String retryUrl = "https://api.themoviedb.org/3/search/movie?api_key=" + apiKey
                        + "&query=" + encodedTitle + "&include_adult=false";
                JSONObject retryRes = fetchJson(retryUrl);
                if (retryRes != null && retryRes.has("results")) {
                    JSONArray results = retryRes.getJSONArray("results");
                    if (results.length() > 0) {
                        return results.getJSONObject(0).optLong("id");
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error searching movie: " + title, t);
        }
        return null;
    }

    /**
     * Searches TMDb for a TV show and returns the TMDb show ID, or null if not found.
     */
    @Nullable
    public static Long searchShow(@NonNull String title, @Nullable Integer year, @NonNull String apiKey) {
        try {
            String encodedTitle = Uri.encode(title);
            String url = "https://api.themoviedb.org/3/search/tv?api_key=" + apiKey
                    + "&query=" + encodedTitle + "&include_adult=false";
            if (year != null && year > 0) {
                url += "&first_air_date_year=" + year;
            }
            JSONObject res = fetchJson(url);
            if (res != null && res.has("results")) {
                JSONArray results = res.getJSONArray("results");
                if (results.length() > 0) {
                    return results.getJSONObject(0).optLong("id");
                }
            }
            if (year != null && year > 0) {
                String retryUrl = "https://api.themoviedb.org/3/search/tv?api_key=" + apiKey
                        + "&query=" + encodedTitle + "&include_adult=false";
                JSONObject retryRes = fetchJson(retryUrl);
                if (retryRes != null && retryRes.has("results")) {
                    JSONArray results = retryRes.getJSONArray("results");
                    if (results.length() > 0) {
                        return results.getJSONObject(0).optLong("id");
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Error searching show: " + title, t);
        }
        return null;
    }

    /**
     * Fetches full movie metadata and constructs a Firestore document strictly matching Movie.js.
     */
    @Nullable
    public static Map<String, Object> fetchMovieCatalogDoc(long movieId, @NonNull String apiKey) {
        String url = "https://api.themoviedb.org/3/movie/" + movieId + "?api_key=" + apiKey
                + "&append_to_response=release_dates,credits,images,external_ids&include_image_language=en,null";
        JSONObject data = fetchJson(url);
        if (data == null) return null;

        try {
            Map<String, Object> doc = new HashMap<>();
            doc.put("id", data.optLong("id", movieId));
            doc.put("type", "movie");
            doc.put("title", data.optString("title", ""));
            doc.put("originalTitle", data.optString("original_title", data.optString("title", "")));
            doc.put("overview", data.optString("overview", ""));

            // IMDb ID for universal search
            String imdbId = null;
            JSONObject externalIds = data.optJSONObject("external_ids");
            if (externalIds != null && !externalIds.isNull("imdb_id")) {
                imdbId = externalIds.optString("imdb_id", null);
            }
            if (imdbId == null || imdbId.trim().isEmpty() || "null".equalsIgnoreCase(imdbId)) {
                if (!data.isNull("imdb_id")) {
                    imdbId = data.optString("imdb_id", null);
                }
            }
            if (imdbId != null && (imdbId.trim().isEmpty() || "null".equalsIgnoreCase(imdbId))) {
                imdbId = null;
            }
            doc.put("imdbId", imdbId);

            doc.put("thumbnail", data.isNull("poster_path") ? null : data.optString("poster_path", null));

            // Artwork (Priority: no_lang_poster -> no_lang_backdrop -> any_poster -> any_backdrop -> null)
            String posterNoLang = null;
            String backdropNoLang = null;
            String primaryLogo = null;
            JSONObject images = data.optJSONObject("images");
            if (images != null) {
                JSONArray posters = images.optJSONArray("posters");
                JSONArray backdrops = images.optJSONArray("backdrops");
                JSONArray logos = images.optJSONArray("logos");

                if (logos != null) {
                    String firstLogo = null;
                    for (int i = 0; i < logos.length(); i++) {
                        JSONObject l = logos.getJSONObject(i);
                        String lp = l.optString("file_path", null);
                        if (lp != null && !lp.isEmpty() && !"null".equalsIgnoreCase(lp)) {
                            if (primaryLogo == null && "en".equalsIgnoreCase(l.optString("iso_639_1", ""))) {
                                primaryLogo = lp;
                            } else if (firstLogo == null) {
                                firstLogo = lp;
                            }
                        }
                    }
                    if (primaryLogo == null) {
                        primaryLogo = firstLogo;
                    }
                }

                if (posters != null) {
                    for (int i = 0; i < posters.length(); i++) {
                        JSONObject p = posters.getJSONObject(i);
                        if (p.isNull("iso_639_1")) {
                            posterNoLang = p.optString("file_path", null);
                            break;
                        }
                    }
                }
                if (backdrops != null) {
                    for (int i = 0; i < backdrops.length(); i++) {
                        JSONObject b = backdrops.getJSONObject(i);
                        if (b.isNull("iso_639_1")) {
                            backdropNoLang = b.optString("file_path", null);
                            if (posterNoLang == null) posterNoLang = backdropNoLang;
                            break;
                        }
                    }
                }
            }
            String thumbnail = data.isNull("poster_path") ? null : data.optString("poster_path", null);
            doc.put("thumbnail", thumbnail);
            doc.put("logo", primaryLogo);
            if (posterNoLang == null) {
                posterNoLang = thumbnail;
            }
            if (backdropNoLang == null) {
                backdropNoLang = data.isNull("backdrop_path") ? null : data.optString("backdrop_path", null);
            }
            doc.put("posterNoLang", posterNoLang);
            doc.put("backdropNoLang", backdropNoLang);

            // Genre IDs
            List<Integer> genreIds = new ArrayList<>();
            JSONArray genres = data.optJSONArray("genres");
            if (genres != null) {
                for (int i = 0; i < genres.length(); i++) {
                    genreIds.add(genres.getJSONObject(i).optInt("id"));
                }
            }
            doc.put("genreIds", genreIds);

            doc.put("originalLanguage", data.optString("original_language", "en"));

            List<String> originCountry = new ArrayList<>();
            JSONArray oc = data.optJSONArray("origin_country");
            if (oc != null) {
                for (int i = 0; i < oc.length(); i++) originCountry.add(oc.getString(i));
            }
            doc.put("originCountry", originCountry);
            doc.put("adult", data.optBoolean("adult", false));
            doc.put("rating", data.optDouble("vote_average", 0.0));
            doc.put("releaseDate", data.isNull("release_date") ? null : data.optString("release_date", null));
            doc.put("runtime", data.isNull("runtime") ? null : data.optInt("runtime", 0));

            // Collection reference (normalized to /catalog/collection_{id})
            JSONObject coll = data.optJSONObject("belongs_to_collection");
            Long collId = null;
            if (coll != null && !coll.isNull("id")) {
                collId = coll.optLong("id");
            }
            doc.put("collectionId", collId);

            // Certifications
            Map<String, String> certs = new HashMap<>();
            JSONObject rdObj = data.optJSONObject("release_dates");
            if (rdObj != null) {
                JSONArray rdResults = rdObj.optJSONArray("results");
                if (rdResults != null) {
                    for (int i = 0; i < rdResults.length(); i++) {
                        JSONObject rItem = rdResults.getJSONObject(i);
                        String iso = rItem.optString("iso_3166_1", "");
                        JSONArray dates = rItem.optJSONArray("release_dates");
                        if (!iso.isEmpty() && dates != null) {
                            for (int j = 0; j < dates.length(); j++) {
                                String cert = dates.getJSONObject(j).optString("certification", "").trim();
                                if (!cert.isEmpty()) {
                                    certs.put(iso, cert);
                                    break;
                                }
                            }
                        }
                    }
                }
            }
            doc.put("certifications", certs);

            // Cast (Directors + top 15 cast)
            List<Map<String, Object>> castList = new ArrayList<>();
            JSONObject credits = data.optJSONObject("credits");
            if (credits != null) {
                JSONArray crew = credits.optJSONArray("crew");
                if (crew != null) {
                    for (int i = 0; i < crew.length(); i++) {
                        JSONObject c = crew.getJSONObject(i);
                        if ("Director".equalsIgnoreCase(c.optString("job", ""))) {
                            Map<String, Object> person = new HashMap<>();
                            person.put("id", c.optLong("id"));
                            person.put("name", c.optString("name", ""));
                            person.put("profilePath", c.isNull("profile_path") ? null : c.optString("profile_path", null));
                            person.put("character", "Director");
                            castList.add(person);
                        }
                    }
                }
                JSONArray cast = credits.optJSONArray("cast");
                if (cast != null) {
                    int limit = Math.min(cast.length(), 15);
                    for (int i = 0; i < limit; i++) {
                        JSONObject c = cast.getJSONObject(i);
                        Map<String, Object> person = new HashMap<>();
                        person.put("id", c.optLong("id"));
                        person.put("name", c.optString("name", ""));
                        person.put("profilePath", c.isNull("profile_path") ? null : c.optString("profile_path", null));
                        person.put("character", c.optString("character", ""));
                        castList.add(person);
                    }
                }
            }
            doc.put("cast", castList);

            return doc;
        } catch (Throwable t) {
            Log.e(TAG, "Error building movie catalog doc for ID=" + movieId, t);
        }
        return null;
    }

    public static Map<String, Object> fetchCollectionCatalogDoc(long collId, String apiKey) {
        if (collId <= 0 || apiKey == null || apiKey.isEmpty()) return null;
        try {
            String url = "https://api.themoviedb.org/3/collection/" + collId + "?api_key=" + apiKey + "&language=en-US";
            JSONObject data = fetchJson(url);
            if (data == null) return null;
            Map<String, Object> doc = new HashMap<>();
            doc.put("id", collId);
            doc.put("type", "collection");
            doc.put("name", data.optString("name", ""));
            doc.put("overview", data.isNull("overview") ? null : data.optString("overview", null));
            doc.put("posterPath", data.isNull("poster_path") ? null : data.optString("poster_path", null));
            doc.put("backdropPath", data.isNull("backdrop_path") ? null : data.optString("backdrop_path", null));
            return doc;
        } catch (Throwable t) {
            Log.e(TAG, "Error fetching collection doc for ID=" + collId, t);
        }
        return null;
    }

    /**
     * Fetches full TV show metadata and ALL seasons' episodes, constructing a Firestore document
     * strictly matching series_schema.js.
     */
    @Nullable
    public static Map<String, Object> fetchShowCatalogDoc(long showId, @NonNull String apiKey) {
        String url = "https://api.themoviedb.org/3/tv/" + showId + "?api_key=" + apiKey
                + "&append_to_response=content_ratings,aggregate_credits,images,external_ids&include_image_language=en,null";
        JSONObject data = fetchJson(url);
        if (data == null) return null;

        try {
            Map<String, Object> doc = new HashMap<>();
            doc.put("id", data.optLong("id", showId));
            doc.put("type", data.optString("type", "Scripted"));
            doc.put("title", data.optString("name", ""));
            doc.put("originalTitle", data.optString("original_name", data.optString("name", "")));
            doc.put("overview", data.optString("overview", ""));

            // IMDb ID for universal search
            String imdbId = null;
            JSONObject externalIds = data.optJSONObject("external_ids");
            if (externalIds != null && !externalIds.isNull("imdb_id")) {
                imdbId = externalIds.optString("imdb_id", null);
            }
            if (imdbId != null && (imdbId.trim().isEmpty() || "null".equalsIgnoreCase(imdbId))) {
                imdbId = null;
            }
            doc.put("imdbId", imdbId);

            doc.put("thumbnail", data.isNull("poster_path") ? null : data.optString("poster_path", null));

            // Artwork
            String posterNoLang = null;
            String backdropNoLang = null;
            String primaryLogo = null;
            JSONObject images = data.optJSONObject("images");
            if (images != null) {
                JSONArray posters = images.optJSONArray("posters");
                JSONArray backdrops = images.optJSONArray("backdrops");
                JSONArray logos = images.optJSONArray("logos");

                if (logos != null) {
                    String firstLogo = null;
                    for (int i = 0; i < logos.length(); i++) {
                        JSONObject l = logos.getJSONObject(i);
                        String lp = l.optString("file_path", null);
                        if (lp != null && !lp.isEmpty() && !"null".equalsIgnoreCase(lp)) {
                            if (primaryLogo == null && "en".equalsIgnoreCase(l.optString("iso_639_1", ""))) {
                                primaryLogo = lp;
                            } else if (firstLogo == null) {
                                firstLogo = lp;
                            }
                        }
                    }
                    if (primaryLogo == null) {
                        primaryLogo = firstLogo;
                    }
                }

                if (posters != null) {
                    for (int i = 0; i < posters.length(); i++) {
                        JSONObject p = posters.getJSONObject(i);
                        if (p.isNull("iso_639_1")) {
                            posterNoLang = p.optString("file_path", null);
                            break;
                        }
                    }
                }
                if (backdrops != null) {
                    for (int i = 0; i < backdrops.length(); i++) {
                        JSONObject b = backdrops.getJSONObject(i);
                        if (b.isNull("iso_639_1")) {
                            backdropNoLang = b.optString("file_path", null);
                            if (posterNoLang == null) posterNoLang = backdropNoLang;
                            break;
                        }
                    }
                }
            }
            String thumbnail = data.isNull("poster_path") ? null : data.optString("poster_path", null);
            doc.put("thumbnail", thumbnail);
            doc.put("logo", primaryLogo);
            if (posterNoLang == null) {
                posterNoLang = thumbnail;
            }
            if (backdropNoLang == null) {
                backdropNoLang = data.isNull("backdrop_path") ? null : data.optString("backdrop_path", null);
            }
            doc.put("posterNoLang", posterNoLang);
            doc.put("backdropNoLang", backdropNoLang);

            // Genre IDs
            List<Integer> genreIds = new ArrayList<>();
            JSONArray genres = data.optJSONArray("genres");
            if (genres != null) {
                for (int i = 0; i < genres.length(); i++) {
                    genreIds.add(genres.getJSONObject(i).optInt("id"));
                }
            }
            doc.put("genreIds", genreIds);

            doc.put("originalLanguage", data.optString("original_language", "en"));

            List<String> originCountry = new ArrayList<>();
            JSONArray oc = data.optJSONArray("origin_country");
            if (oc != null) {
                for (int i = 0; i < oc.length(); i++) originCountry.add(oc.getString(i));
            }
            doc.put("originCountry", originCountry);
            doc.put("adult", data.optBoolean("adult", false));
            doc.put("rating", data.optDouble("vote_average", 0.0));
            doc.put("status", data.optString("status", "Ended"));
            doc.put("releaseDate", data.isNull("first_air_date") ? null : data.optString("first_air_date", null));
            doc.put("lastAirDate", data.isNull("last_air_date") ? null : data.optString("last_air_date", null));
            doc.put("numberOfSeasons", data.optInt("number_of_seasons", 0));
            doc.put("numberOfEpisodes", data.optInt("number_of_episodes", 0));

            // Fast season parsing from show payload: Zero extra HTTP calls!
            // Individual season episodes are loaded on-demand via fetchSeasonEpisodes when needed.
            List<Map<String, Object>> seasonsList = new ArrayList<>();
            int totalRuntime = 0;
            JSONArray seasons = data.optJSONArray("seasons");
            if (seasons != null) {
                for (int i = 0; i < seasons.length(); i++) {
                    JSONObject sInfo = seasons.getJSONObject(i);
                    int sNum = sInfo.optInt("season_number", 0);
                    if (sNum < 0) continue; // Invalid negative season number

                    Map<String, Object> sMap = new HashMap<>();
                    sMap.put("seasonNumber", sNum);
                    String seasonName = null;
                    if (sInfo.has("name") && !sInfo.isNull("name")) {
                        seasonName = sInfo.optString("name", null);
                    }
                    if (seasonName == null || seasonName.trim().isEmpty() || "null".equalsIgnoreCase(seasonName)) {
                        seasonName = "Season " + sNum;
                    }
                    sMap.put("name", seasonName);
                    sMap.put("episodeCount", sInfo.optInt("episode_count", 0));
                    sMap.put("episodes", new ArrayList<Map<String, Object>>());
                    seasonsList.add(sMap);
                }
            }
            doc.put("seasons", seasonsList);
            doc.put("runtime", totalRuntime);

            // Certifications
            Map<String, String> certs = new HashMap<>();
            JSONObject crObj = data.optJSONObject("content_ratings");
            if (crObj != null) {
                JSONArray crResults = crObj.optJSONArray("results");
                if (crResults != null) {
                    for (int i = 0; i < crResults.length(); i++) {
                        JSONObject rItem = crResults.getJSONObject(i);
                        String iso = rItem.optString("iso_3166_1", "");
                        String rating = rItem.optString("rating", "").trim();
                        if (!iso.isEmpty() && !rating.isEmpty()) {
                            certs.put(iso, rating);
                        }
                    }
                }
            }
            doc.put("certifications", certs);

            // Cast (Creators + top 15 aggregate credits)
            List<Map<String, Object>> castList = new ArrayList<>();
            JSONArray createdBy = data.optJSONArray("created_by");
            if (createdBy != null) {
                for (int i = 0; i < createdBy.length(); i++) {
                    JSONObject c = createdBy.getJSONObject(i);
                    Map<String, Object> person = new HashMap<>();
                    person.put("id", c.optLong("id"));
                    person.put("name", c.optString("name", ""));
                    person.put("profilePath", c.isNull("profile_path") ? null : c.optString("profile_path", null));
                    person.put("character", "Creator");
                    person.put("episodeCount", null);
                    castList.add(person);
                }
            }
            JSONObject aggCredits = data.optJSONObject("aggregate_credits");
            if (aggCredits != null) {
                JSONArray aggCast = aggCredits.optJSONArray("cast");
                if (aggCast != null) {
                    int limit = Math.min(aggCast.length(), 15);
                    for (int i = 0; i < limit; i++) {
                        JSONObject c = aggCast.getJSONObject(i);
                        Map<String, Object> person = new HashMap<>();
                        person.put("id", c.optLong("id"));
                        person.put("name", c.optString("name", ""));
                        person.put("profilePath", c.isNull("profile_path") ? null : c.optString("profile_path", null));

                        String charRole = "";
                        JSONArray roles = c.optJSONArray("roles");
                        if (roles != null && roles.length() > 0) {
                            List<String> roleNames = new ArrayList<>();
                            for (int k = 0; k < roles.length(); k++) {
                                String r = roles.getJSONObject(k).optString("character", "").trim();
                                if (!r.isEmpty()) roleNames.add(r);
                            }
                            charRole = android.text.TextUtils.join(" / ", roleNames);
                        }
                        if (charRole.isEmpty()) charRole = c.optString("character", "");
                        person.put("character", charRole);
                        person.put("episodeCount", c.optInt("total_episode_count", 0));
                        castList.add(person);
                    }
                }
            }
            doc.put("cast", castList);

            return doc;
        } catch (Throwable t) {
            Log.e(TAG, "Error building TV catalog doc for ID=" + showId, t);
        }
        return null;
    }

    /**
     * Fetches detailed episode records for a single season on-demand.
     */
    @NonNull
    public static List<Map<String, Object>> fetchSeasonEpisodes(long showId, int seasonNumber, @NonNull String apiKey) {
        if (showId <= 0 || seasonNumber < 0 || apiKey.isEmpty()) return Collections.emptyList();
        String sUrl = "https://api.themoviedb.org/3/tv/" + showId + "/season/" + seasonNumber
                + "?api_key=" + apiKey + "&language=en-US";
        JSONObject sData = fetchJson(sUrl);
        if (sData == null) return Collections.emptyList();
        JSONArray eps = sData.optJSONArray("episodes");
        if (eps == null) return Collections.emptyList();
        List<Map<String, Object>> list = new ArrayList<>();
        for (int j = 0; j < eps.length(); j++) {
            JSONObject ep = eps.optJSONObject(j);
            if (ep == null) continue;
            int epRt = ep.optInt("runtime", 0);
            Map<String, Object> epMap = new HashMap<>();
            epMap.put("id", ep.optLong("id"));
            epMap.put("episodeNumber", ep.optInt("episode_number"));
            epMap.put("title", ep.optString("name", ""));
            epMap.put("overview", ep.optString("overview", ""));
            epMap.put("airDate", ep.isNull("air_date") ? null : ep.optString("air_date", null));
            epMap.put("runtime", epRt > 0 ? epRt : null);
            epMap.put("stillPath", ep.isNull("still_path") ? null : ep.optString("still_path", null));
            list.add(epMap);
        }
        return list;
    }
}
