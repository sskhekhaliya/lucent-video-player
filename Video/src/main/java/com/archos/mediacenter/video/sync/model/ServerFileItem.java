package com.archos.mediacenter.video.sync.model;

import androidx.annotation.Keep;
import java.util.Map;

/**
 * Tier 2: Shared Server Library File Document (/servers/{server_id}/files/{file_id})
 */
@Keep
public class ServerFileItem {

    public String fileId;
    public String type;
    public Long movieOnlineId;
    public Long showOnlineId;
    public Integer episodeSeason;
    public Integer episodeNumber;
    public java.util.List<Integer> seasons;
    public Integer totalSeasons;
    public Integer totalEpisodes;
    public String relativePath;
    public String oldRelativePath;
    public String displayName;
    public String title;
    public long size;
    public int durationMs;
    public int width;
    public int height;
    public int videoDefinition;
    public int videoStereo;
    public String videoCodec;
    public String audioCodec;
    public int audioChannels;
    public java.util.List<String> audioLanguages;
    public int subtitleTracksCount;
    public int externalSubtitleCount;
    public long dateAdded;
    public long dateModified;
    public long updatedAt;
    public boolean deleted;

    public ServerFileItem() {
        // Default constructor
    }

    private static String optString(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key)) {
                Object val = map.get(key);
                if (val != null) {
                    String s = String.valueOf(val).trim();
                    if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) {
                        return s;
                    }
                }
            }
        }
        return null;
    }

    public static ServerFileItem fromMap(Map<String, Object> map) {
        if (map == null) return null;
        ServerFileItem item = new ServerFileItem();

        item.relativePath = optString(map, "relativePath", "relative_path");
        item.oldRelativePath = optString(map, "oldRelativePath", "old_relative_path", "old_path");
        item.displayName = optString(map, "displayName", "_display_name");
        item.type = optString(map, "type");
        item.title = optString(map, "title", "name", "show_name", "name_show");
        item.deleted = Boolean.TRUE.equals(map.get("deleted"));

        Object mId = map.containsKey("movieOnlineId") ? map.get("movieOnlineId") :
                (map.containsKey("m_online_id") ? map.get("m_online_id") : map.get("movie_id"));
        if (mId instanceof Number) item.movieOnlineId = ((Number) mId).longValue();
        else if (mId != null) {
            try { item.movieOnlineId = Long.parseLong(mId.toString()); } catch (Throwable ignored) {}
        }

        Object sId = map.containsKey("showOnlineId") ? map.get("showOnlineId") :
                (map.containsKey("s_online_id") ? map.get("s_online_id") :
                (map.containsKey("show_id") ? map.get("show_id") : map.get("s_id")));
        if (sId instanceof Number) item.showOnlineId = ((Number) sId).longValue();
        else if (sId != null) {
            try { item.showOnlineId = Long.parseLong(sId.toString()); } catch (Throwable ignored) {}
        }

        Object totS = map.containsKey("totalSeasons") ? map.get("totalSeasons") :
                (map.containsKey("total_seasons") ? map.get("total_seasons") : map.get("season_count"));
        if (totS instanceof Number) item.totalSeasons = ((Number) totS).intValue();
        else if (totS != null) {
            try { item.totalSeasons = Integer.parseInt(totS.toString()); } catch (Throwable ignored) {}
        }

        Object totE = map.containsKey("totalEpisodes") ? map.get("totalEpisodes") :
                (map.containsKey("total_episodes") ? map.get("total_episodes") : map.get("episode_count"));
        if (totE instanceof Number) item.totalEpisodes = ((Number) totE).intValue();
        else if (totE != null) {
            try { item.totalEpisodes = Integer.parseInt(totE.toString()); } catch (Throwable ignored) {}
        }

        Object sns = map.get("seasons");
        if (sns instanceof java.util.List) {
            item.seasons = new java.util.ArrayList<>();
            for (Object o : (java.util.List<?>) sns) {
                if (o instanceof Number) item.seasons.add(((Number) o).intValue());
                else if (o != null) {
                    try { item.seasons.add(Integer.parseInt(o.toString())); } catch (Throwable ignored) {}
                }
            }
        }

        Object sz = map.containsKey("size") ? map.get("size") : map.get("_size");
        if (sz instanceof Number) item.size = ((Number) sz).longValue();

        Object dur = map.containsKey("durationMs") ? map.get("durationMs") : map.get("duration");
        if (dur instanceof Number) item.durationMs = ((Number) dur).intValue();

        Object vDef = map.containsKey("videoDefinition") ? map.get("videoDefinition") : map.get("Archos_videoDefinition");
        if (vDef instanceof Number) item.videoDefinition = ((Number) vDef).intValue();

        Object epS = map.containsKey("episodeSeason") ? map.get("episodeSeason") :
                (map.containsKey("e_season") ? map.get("e_season") :
                (map.containsKey("season") ? map.get("season") : map.get("season_number")));
        if (epS instanceof Number) item.episodeSeason = ((Number) epS).intValue();
        else if (epS != null) {
            try { item.episodeSeason = Integer.parseInt(epS.toString()); } catch (Throwable ignored) {}
        }

        Object epN = map.containsKey("episodeNumber") ? map.get("episodeNumber") :
                (map.containsKey("e_episode") ? map.get("e_episode") :
                (map.containsKey("episode") ? map.get("episode") : map.get("episode_number")));
        if (epN instanceof Number) item.episodeNumber = ((Number) epN).intValue();
        else if (epN != null) {
            try { item.episodeNumber = Integer.parseInt(epN.toString()); } catch (Throwable ignored) {}
        }

        if (map.containsKey("videoCodec")) item.videoCodec = String.valueOf(map.get("videoCodec"));
        if (map.containsKey("audioCodec")) item.audioCodec = String.valueOf(map.get("audioCodec"));

        Object subCount = map.containsKey("subtitleTracksCount") ? map.get("subtitleTracksCount") :
                (map.containsKey("subtitle_tracks_count") ? map.get("subtitle_tracks_count") : map.get("subtitles"));
        if (subCount instanceof Number) item.subtitleTracksCount = ((Number) subCount).intValue();

        Object aLangs = map.containsKey("audioLanguages") ? map.get("audioLanguages") : map.get("audio_languages");
        if (aLangs instanceof java.util.List) {
            java.util.List<?> rawList = (java.util.List<?>) aLangs;
            item.audioLanguages = new java.util.ArrayList<>();
            for (Object obj : rawList) {
                if (obj != null) item.audioLanguages.add(String.valueOf(obj));
            }
        }

        // Server created/modified timestamp (mtime)
        Object dm = map.containsKey("dateModified") ? map.get("dateModified")
                : (map.containsKey("mtime") ? map.get("mtime")
                        : (map.containsKey("serverCreatedAt") ? map.get("serverCreatedAt") : null));
        if (dm instanceof Number) {
            long val = ((Number) dm).longValue();
            if (val > 1000000000000L) val /= 1000L;
            item.dateModified = val;
        } else if (dm instanceof com.google.firebase.Timestamp) {
            item.dateModified = ((com.google.firebase.Timestamp) dm).getSeconds();
        } else if (dm instanceof java.util.Date) {
            item.dateModified = ((java.util.Date) dm).getTime() / 1000L;
        }

        // Prioritize actual media file dateAdded (or dateModified) over generic server document creation time
        Object da = map.containsKey("dateAdded") ? map.get("dateAdded")
                : (map.containsKey("dateModified") ? map.get("dateModified")
                        : (map.containsKey("createdAt") ? map.get("createdAt")
                                : (map.containsKey("serverCreatedAt") ? map.get("serverCreatedAt") : null)));
        if (da instanceof Number) {
            long val = ((Number) da).longValue();
            if (val > 1000000000000L) val /= 1000L;
            item.dateAdded = val;
        } else if (da instanceof com.google.firebase.Timestamp) {
            item.dateAdded = ((com.google.firebase.Timestamp) da).getSeconds();
        } else if (da instanceof java.util.Date) {
            item.dateAdded = ((java.util.Date) da).getTime() / 1000L;
        }
        if (item.dateAdded > 0) {
            if (item.dateModified <= 0) {
                item.dateModified = item.dateAdded;
            }
        } else if (item.dateModified > 0) {
            item.dateAdded = item.dateModified;
        }
        Object ua = map.get("updatedAt");
        if (ua instanceof Number) {
            item.updatedAt = ((Number) ua).longValue();
        }
        // If neither createdAt nor dateAdded was specified, fall back to updatedAt
        if (item.dateAdded <= 0 && item.updatedAt > 0) {
            long upSec = item.updatedAt > 1000000000000L ? item.updatedAt / 1000L : item.updatedAt;
            item.dateAdded = upSec;
            item.dateModified = upSec;
        }

        return item;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new java.util.HashMap<>();
        if (relativePath != null) map.put("relativePath", relativePath);
        if (oldRelativePath != null) map.put("oldRelativePath", oldRelativePath);
        if (displayName != null) map.put("displayName", displayName);
        if (title != null) map.put("title", title);
        if (movieOnlineId != null) map.put("movieOnlineId", movieOnlineId);
        if (showOnlineId != null) map.put("showOnlineId", showOnlineId);
        if (episodeSeason != null) map.put("episodeSeason", episodeSeason);
        if (episodeNumber != null) map.put("episodeNumber", episodeNumber);
        if (size > 0) map.put("size", size);
        if (durationMs > 0) map.put("durationMs", durationMs);
        if (videoDefinition > 0) map.put("videoDefinition", videoDefinition);
        if (videoCodec != null) map.put("videoCodec", videoCodec);
        if (audioCodec != null) map.put("audioCodec", audioCodec);
        if (subtitleTracksCount >= 0) map.put("subtitleTracksCount", subtitleTracksCount);
        if (audioLanguages != null && !audioLanguages.isEmpty()) map.put("audioLanguages", audioLanguages);
        if (dateAdded > 0) {
            map.put("createdAt", dateAdded * 1000L);
            map.put("dateAdded", dateAdded);
        }
        if (dateModified > 0) {
            map.put("dateModified", dateModified);
        }
        map.put("updatedAt", System.currentTimeMillis());
        return map;
    }

    public boolean isMovie() {
        return "movie".equalsIgnoreCase(type) || (movieOnlineId != null && movieOnlineId > 0);
    }

    public boolean isEpisode() {
        return "episode".equalsIgnoreCase(type) || (showOnlineId != null && showOnlineId > 0 && episodeSeason != null && episodeNumber != null);
    }

    public boolean isShow() {
        return "show".equalsIgnoreCase(type) || (showOnlineId != null && showOnlineId > 0 && (episodeSeason == null || episodeSeason < 0) && (episodeNumber == null || episodeNumber < 0));
    }
}
