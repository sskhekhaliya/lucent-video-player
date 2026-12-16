package com.archos.mediacenter.video.sync.model;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.firebase.firestore.PropertyName;
import org.json.JSONObject;
import java.util.Map;

/**
 * Currently Watching Item stored directly in Firebase under:
 * /users/{uid}/profiles/{profileId}/currently_watching/{docId}
 * Capped at 10 items maximum.
 */
@Keep
public class CurrentlyWatchingItem {

    @PropertyName("docId")
    public String docId;

    @PropertyName("title")
    public String title;

    @PropertyName("subtitle")
    public String subtitle;

    @PropertyName("posterUrl")
    public String posterUrl;

    @PropertyName("backdropUrl")
    public String backdropUrl;

    @PropertyName("videoUri")
    public String videoUri;

    @PropertyName("bookmark")
    public int bookmark;

    @PropertyName("duration")
    public int duration;

    @PropertyName("lastTimePlayed")
    public long lastTimePlayed;

    @PropertyName("movieOnlineId")
    public long movieOnlineId;

    @PropertyName("showOnlineId")
    public long showOnlineId;

    @PropertyName("season")
    public int season;

    @PropertyName("episode")
    public int episode;

    @PropertyName("episodeName")
    public String episodeName;

    @PropertyName("mediaType")
    public String mediaType; // "movie", "episode", "video"

    @PropertyName("fileId")
    public String fileId;

    @PropertyName("videoId")
    public long videoId = -1;

    public CurrentlyWatchingItem() {
        // Required for Firestore deserialization
    }

    public static CurrentlyWatchingItem fromMap(@NonNull Map<String, Object> map) {
        CurrentlyWatchingItem item = new CurrentlyWatchingItem();
        if (map.containsKey("docId")) item.docId = String.valueOf(map.get("docId"));
        if (map.containsKey("title")) item.title = String.valueOf(map.get("title"));
        if (map.containsKey("subtitle")) item.subtitle = String.valueOf(map.get("subtitle"));
        if (map.containsKey("posterUrl")) item.posterUrl = String.valueOf(map.get("posterUrl"));
        if (map.containsKey("backdropUrl")) item.backdropUrl = String.valueOf(map.get("backdropUrl"));
        if (map.containsKey("videoUri")) item.videoUri = String.valueOf(map.get("videoUri"));
        if (map.containsKey("bookmark")) item.bookmark = getInt(map.get("bookmark"));
        if (map.containsKey("duration")) item.duration = getInt(map.get("duration"));
        if (map.containsKey("lastTimePlayed")) item.lastTimePlayed = getLong(map.get("lastTimePlayed"));
        if (map.containsKey("movieOnlineId")) item.movieOnlineId = getLong(map.get("movieOnlineId"));
        if (map.containsKey("showOnlineId")) item.showOnlineId = getLong(map.get("showOnlineId"));
        if (map.containsKey("season")) item.season = getInt(map.get("season"));
        if (map.containsKey("episode")) item.episode = getInt(map.get("episode"));
        if (map.containsKey("episodeName")) item.episodeName = String.valueOf(map.get("episodeName"));
        if (map.containsKey("mediaType")) item.mediaType = String.valueOf(map.get("mediaType"));
        if (map.containsKey("fileId")) item.fileId = String.valueOf(map.get("fileId"));
        if (map.containsKey("videoId")) item.videoId = getLong(map.get("videoId"));
        return item;
    }

    public JSONObject toJson() {
        try {
            JSONObject obj = new JSONObject();
            if (docId != null) obj.put("docId", docId);
            if (title != null) obj.put("title", title);
            if (subtitle != null) obj.put("subtitle", subtitle);
            if (posterUrl != null) obj.put("posterUrl", posterUrl);
            if (backdropUrl != null) obj.put("backdropUrl", backdropUrl);
            if (videoUri != null) obj.put("videoUri", videoUri);
            obj.put("bookmark", bookmark);
            obj.put("duration", duration);
            obj.put("lastTimePlayed", lastTimePlayed);
            obj.put("movieOnlineId", movieOnlineId);
            obj.put("showOnlineId", showOnlineId);
            obj.put("season", season);
            obj.put("episode", episode);
            if (episodeName != null) obj.put("episodeName", episodeName);
            if (mediaType != null) obj.put("mediaType", mediaType);
            if (fileId != null) obj.put("fileId", fileId);
            obj.put("videoId", videoId);
            return obj;
        } catch (Exception e) {
            return null;
        }
    }

    public static CurrentlyWatchingItem fromJson(JSONObject obj) {
        if (obj == null) return null;
        CurrentlyWatchingItem item = new CurrentlyWatchingItem();
        item.docId = obj.optString("docId", null);
        item.title = obj.optString("title", null);
        item.subtitle = obj.optString("subtitle", null);
        item.posterUrl = obj.optString("posterUrl", null);
        item.backdropUrl = obj.optString("backdropUrl", null);
        item.videoUri = obj.optString("videoUri", null);
        item.bookmark = obj.optInt("bookmark", 0);
        item.duration = obj.optInt("duration", 0);
        item.lastTimePlayed = obj.optLong("lastTimePlayed", 0L);
        item.movieOnlineId = obj.optLong("movieOnlineId", 0L);
        item.showOnlineId = obj.optLong("showOnlineId", 0L);
        item.season = obj.optInt("season", 0);
        item.episode = obj.optInt("episode", 0);
        item.episodeName = obj.optString("episodeName", null);
        item.mediaType = obj.optString("mediaType", null);
        item.fileId = obj.optString("fileId", null);
        item.videoId = obj.optLong("videoId", -1L);
        return item;
    }

    private static int getInt(Object val) {
        if (val instanceof Number) return ((Number) val).intValue();
        if (val instanceof String) {
            try { return Integer.parseInt((String) val); } catch (Exception ignored) {}
        }
        return 0;
    }

    private static long getLong(Object val) {
        if (val instanceof Number) return ((Number) val).longValue();
        if (val instanceof String) {
            try { return Long.parseLong((String) val); } catch (Exception ignored) {}
        }
        return 0L;
    }
}
