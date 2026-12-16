package com.archos.mediacenter.video.sync.model;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.firebase.firestore.PropertyName;
import java.util.Map;

/**
 * Tier 3: User Personal State Document (/users/{uid}/watch_history/{file_id})
 */
@Keep
public class UserWatchState {

    @PropertyName("bookmark")
    public int bookmark;

    @PropertyName("duration")
    public int duration;

    @PropertyName("Archos_lastTimePlayed")
    public long lastTimePlayed;

    @PropertyName("Archos_traktSeen")
    public int traktSeen;

    @PropertyName("Archos_traktLibrary")
    public int traktLibrary;

    @PropertyName("archos_hiddenbyuser")
    public int hiddenByUser = 0;

    @PropertyName("relativePath")
    public String relativePath;

    @PropertyName("serverId")
    public String serverId;

    @PropertyName("movieOnlineId")
    public long movieOnlineId;

    @PropertyName("showOnlineId")
    public long showOnlineId;

    @PropertyName("season")
    public int season;

    @PropertyName("episode")
    public int episode;

    @PropertyName("filename")
    public String filename;

    public UserWatchState() {
        // Required for Firestore deserialization
    }

    public UserWatchState(int bookmark, int duration, long lastTimePlayed, @Nullable String relativePath, @Nullable String serverId) {
        this.bookmark = bookmark;
        this.duration = duration;
        this.lastTimePlayed = lastTimePlayed;
        this.relativePath = relativePath;
        this.serverId = serverId;
        if (relativePath != null) {
            this.filename = relativePath.contains("/") ? relativePath.substring(relativePath.lastIndexOf("/") + 1) : relativePath;
        }
        this.traktSeen = isFullyWatched() ? 1 : 0;
        this.traktLibrary = 1;
    }

    public boolean isFullyWatched() {
        if (bookmark == -2) return true;
        if (duration > 0 && ((float) bookmark / duration) >= 0.92f) return true;
        return false;
    }

    @NonNull
    public static UserWatchState fromMap(@NonNull Map<String, Object> map) {
        UserWatchState state = new UserWatchState();
        if (map.containsKey("bookmark")) state.bookmark = getInt(map.get("bookmark"));
        else if (map.containsKey("resume_ms")) state.bookmark = getInt(map.get("resume_ms"));

        if (map.containsKey("duration")) state.duration = getInt(map.get("duration"));
        else if (map.containsKey("duration_ms")) state.duration = getInt(map.get("duration_ms"));

        if (map.containsKey("Archos_lastTimePlayed")) state.lastTimePlayed = getLong(map.get("Archos_lastTimePlayed"));
        else if (map.containsKey("last_played")) state.lastTimePlayed = getLong(map.get("last_played"));

        if (map.containsKey("Archos_traktSeen")) state.traktSeen = getInt(map.get("Archos_traktSeen"));
        if (map.containsKey("Archos_traktLibrary")) state.traktLibrary = getInt(map.get("Archos_traktLibrary"));
        if (map.containsKey("archos_hiddenbyuser")) state.hiddenByUser = getInt(map.get("archos_hiddenbyuser"));
        else if (map.containsKey("hiddenByUser")) state.hiddenByUser = getInt(map.get("hiddenByUser"));

        state.relativePath = optString(map, "relativePath", "relative_path");
        state.serverId = optString(map, "serverId", "server_id");
        state.filename = optString(map, "filename");
        if (state.filename == null && state.relativePath != null) {
            state.filename = state.relativePath.contains("/") ? state.relativePath.substring(state.relativePath.lastIndexOf("/") + 1) : state.relativePath;
        }

        if (map.containsKey("movieOnlineId")) state.movieOnlineId = getLong(map.get("movieOnlineId"));
        if (map.containsKey("showOnlineId")) state.showOnlineId = getLong(map.get("showOnlineId"));
        if (map.containsKey("season")) state.season = getInt(map.get("season"));
        if (map.containsKey("episode")) state.episode = getInt(map.get("episode"));

        if (!state.isFullyWatched() && state.bookmark > 0) {
            state.traktSeen = 0;
        } else if (state.isFullyWatched()) {
            state.traktSeen = state.traktSeen > 0 ? state.traktSeen : 1;
        }

        return state;
    }

    public org.json.JSONObject toJson() {
        try {
            org.json.JSONObject obj = new org.json.JSONObject();
            obj.put("bookmark", bookmark);
            obj.put("duration", duration);
            obj.put("lastTimePlayed", lastTimePlayed);
            obj.put("traktSeen", traktSeen);
            obj.put("traktLibrary", traktLibrary);
            obj.put("archos_hiddenbyuser", hiddenByUser);
            if (relativePath != null) obj.put("relativePath", relativePath);
            if (serverId != null) obj.put("serverId", serverId);
            obj.put("movieOnlineId", movieOnlineId);
            obj.put("showOnlineId", showOnlineId);
            obj.put("season", season);
            obj.put("episode", episode);
            if (filename != null) obj.put("filename", filename);
            return obj;
        } catch (Exception e) {
            return null;
        }
    }

    public static UserWatchState fromJson(org.json.JSONObject obj) {
        if (obj == null) return null;
        UserWatchState state = new UserWatchState();
        state.bookmark = obj.optInt("bookmark", 0);
        state.duration = obj.optInt("duration", 0);
        state.lastTimePlayed = obj.optLong("lastTimePlayed", 0L);
        state.traktSeen = obj.optInt("traktSeen", 0);
        state.traktLibrary = obj.optInt("traktLibrary", 1);
        state.hiddenByUser = obj.optInt("archos_hiddenbyuser", obj.optInt("hiddenByUser", 0));
        if (obj.has("relativePath")) state.relativePath = obj.optString("relativePath");
        if (obj.has("serverId")) state.serverId = obj.optString("serverId");
        state.movieOnlineId = obj.optLong("movieOnlineId", 0L);
        state.showOnlineId = obj.optLong("showOnlineId", 0L);
        state.season = obj.optInt("season", 0);
        state.episode = obj.optInt("episode", 0);
        if (obj.has("filename")) state.filename = obj.optString("filename");

        if (!state.isFullyWatched() && state.bookmark > 0) {
            state.traktSeen = 0;
        } else if (state.isFullyWatched()) {
            state.traktSeen = state.traktSeen > 0 ? state.traktSeen : 1;
        }

        return state;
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

    private static int getInt(Object obj) {
        if (obj instanceof Number) return ((Number) obj).intValue();
        return 0;
    }

    private static long getLong(Object obj) {
        if (obj instanceof Number) return ((Number) obj).longValue();
        return 0L;
    }
}
