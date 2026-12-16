package com.archos.mediacenter.video.sync.model;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.firebase.firestore.PropertyName;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/**
 * Episode entity nested within CatalogShow.
 * Fully conforms to documentation/schema/series_schema.js
 */
@Keep
public class CatalogEpisode {

    @PropertyName("e_season")
    public int season;

    @PropertyName("e_episode")
    public int episode;

    @PropertyName("e_name")
    public String name;

    @PropertyName("e_aired")
    public long aired;

    @PropertyName("e_rating")
    public float rating;

    @PropertyName("e_plot")
    public String plot;

    @PropertyName("e_online_id")
    public long onlineId;

    @PropertyName("e_imdb_id")
    public String imdbId;

    @PropertyName("e_picture_url")
    public String pictureUrl;

    @PropertyName("durationMs")
    public long durationMs;

    public CatalogEpisode() {
        // Required for Firestore deserialization
    }

    @NonNull
    public static CatalogEpisode fromMap(@Nullable Map<String, Object> map) {
        CatalogEpisode ep = new CatalogEpisode();
        if (map == null) return ep;

        // Season number
        Object s = map.containsKey("seasonNumber") ? map.get("seasonNumber")
                : (map.containsKey("season") ? map.get("season") : map.get("e_season"));
        if (s instanceof Number) ep.season = ((Number) s).intValue();

        // Episode number
        Object e = map.containsKey("episodeNumber") ? map.get("episodeNumber")
                : (map.containsKey("episode") ? map.get("episode") : map.get("e_episode"));
        if (e instanceof Number) ep.episode = ((Number) e).intValue();

        // Title / Name
        if (map.containsKey("title")) ep.name = String.valueOf(map.get("title"));
        else if (map.containsKey("name")) ep.name = String.valueOf(map.get("name"));
        else if (map.containsKey("e_name")) ep.name = String.valueOf(map.get("e_name"));

        // Air Date / Aired
        Object ad = map.get("airDate");
        if (ad instanceof String) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                Date d = sdf.parse((String) ad);
                if (d != null) ep.aired = d.getTime();
            } catch (Exception ignored) {}
        } else if (map.containsKey("aired") && map.get("aired") instanceof Number) {
            ep.aired = ((Number) map.get("aired")).longValue();
        } else if (map.containsKey("e_aired") && map.get("e_aired") instanceof Number) {
            ep.aired = ((Number) map.get("e_aired")).longValue();
        }

        // Rating
        Object rat = map.containsKey("rating") ? map.get("rating")
                : (map.containsKey("voteAverage") ? map.get("voteAverage") : map.get("e_rating"));
        if (rat instanceof Number) ep.rating = ((Number) rat).floatValue();

        // Plot / Overview
        if (map.containsKey("overview")) ep.plot = String.valueOf(map.get("overview"));
        else if (map.containsKey("plot")) ep.plot = String.valueOf(map.get("plot"));
        else if (map.containsKey("e_plot")) ep.plot = String.valueOf(map.get("e_plot"));

        // Online ID
        Object oId = map.containsKey("id") ? map.get("id")
                : (map.containsKey("onlineId") ? map.get("onlineId") : map.get("e_online_id"));
        if (oId instanceof Number) ep.onlineId = ((Number) oId).longValue();

        if (map.containsKey("imdbId")) ep.imdbId = String.valueOf(map.get("imdbId"));
        else if (map.containsKey("e_imdb_id")) ep.imdbId = String.valueOf(map.get("e_imdb_id"));

        // Still Path / Picture URL
        String still = null;
        if (map.containsKey("stillPath") && map.get("stillPath") != null) {
            still = String.valueOf(map.get("stillPath"));
        } else if (map.containsKey("pictureUrl") && map.get("pictureUrl") != null) {
            still = String.valueOf(map.get("pictureUrl"));
        } else if (map.containsKey("e_picture_url") && map.get("e_picture_url") != null) {
            still = String.valueOf(map.get("e_picture_url"));
        }
        if (still != null && !still.isEmpty()) {
            ep.pictureUrl = still.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + still) : still;
        }

        // Duration / Runtime
        Object dur = map.containsKey("durationMs") ? map.get("durationMs") : map.get("duration");
        if (dur instanceof Number) {
            long d = ((Number) dur).longValue();
            if (d > 0 && d <= 600) {
                ep.durationMs = d * 60 * 1000L;
            } else {
                ep.durationMs = d;
            }
        } else if (map.containsKey("runtime") && map.get("runtime") instanceof Number) {
            long r = ((Number) map.get("runtime")).longValue();
            ep.durationMs = r * 60 * 1000L;
        }

        return ep;
    }
}
