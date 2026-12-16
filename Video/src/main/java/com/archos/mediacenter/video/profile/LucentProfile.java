package com.archos.mediacenter.video.profile;

import android.net.Uri;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * Lucent Profile Model for multi-profile streaming ("Who is watching?").
 * Supports DiceBear Big Smile avatars and per-profile watch state isolation.
 */
public class LucentProfile implements Serializable {
    public static final String DEFAULT_PROFILE_ID = "default";
    public static final String DEFAULT_PROFILE_NAME = "Primary Profile";
    public static final String DEFAULT_AVATAR_SEED = "Felix";

    public String id;
    public String name;
    public String avatarSeed;
    public String avatarUrl;
    public boolean isKids;
    public long createdAt;

    public LucentProfile() {
        this(DEFAULT_PROFILE_ID, DEFAULT_PROFILE_NAME, DEFAULT_AVATAR_SEED, false);
    }

    public LucentProfile(String id, String name, String avatarSeed, boolean isKids) {
        this.id = (id != null && !id.trim().isEmpty()) ? id.trim() : DEFAULT_PROFILE_ID;
        this.name = (name != null && !name.trim().isEmpty()) ? name.trim() : DEFAULT_PROFILE_NAME;
        this.avatarSeed = (avatarSeed != null && !avatarSeed.trim().isEmpty()) ? avatarSeed.trim() : DEFAULT_AVATAR_SEED;
        this.avatarUrl = getDiceBearUrl(this.avatarSeed);
        this.isKids = isKids;
        this.createdAt = System.currentTimeMillis();
    }

    public static String getDiceBearUrl(String seed) {
        if (seed == null || seed.trim().isEmpty()) {
            seed = DEFAULT_AVATAR_SEED;
        }
        return "https://api.dicebear.com/9.x/big-smile/png?seed=" + Uri.encode(seed.trim());
    }

    public String getFirstName() {
        if (name == null || name.trim().isEmpty()) {
            return "Primary";
        }
        String[] parts = name.trim().split("\\s+");
        return parts[0];
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("id", id);
        map.put("name", name);
        map.put("avatarSeed", avatarSeed);
        map.put("avatarUrl", avatarUrl);
        map.put("isKids", isKids);
        map.put("createdAt", createdAt);
        return map;
    }

    public static LucentProfile fromMap(String docId, Map<String, Object> map) {
        if (map == null) return null;
        LucentProfile profile = new LucentProfile();
        profile.id = (docId != null && !docId.trim().isEmpty()) ? docId.trim() : String.valueOf(map.get("id"));
        if (map.containsKey("name") && map.get("name") != null) {
            profile.name = String.valueOf(map.get("name"));
        }
        if (map.containsKey("avatarSeed") && map.get("avatarSeed") != null) {
            profile.avatarSeed = String.valueOf(map.get("avatarSeed"));
        }
        profile.avatarUrl = getDiceBearUrl(profile.avatarSeed);
        if (map.containsKey("isKids") && map.get("isKids") != null) {
            Object k = map.get("isKids");
            profile.isKids = (k instanceof Boolean) ? (Boolean) k : Boolean.parseBoolean(String.valueOf(k));
        }
        if (map.containsKey("createdAt") && map.get("createdAt") != null) {
            try {
                profile.createdAt = ((Number) map.get("createdAt")).longValue();
            } catch (Exception ignored) {}
        }
        return profile;
    }

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("id", id);
            json.put("name", name);
            json.put("avatarSeed", avatarSeed);
            json.put("avatarUrl", avatarUrl);
            json.put("isKids", isKids);
            json.put("createdAt", createdAt);
        } catch (JSONException ignored) {}
        return json;
    }

    public static LucentProfile fromJson(JSONObject json) {
        if (json == null) return null;
        LucentProfile profile = new LucentProfile();
        profile.id = json.optString("id", DEFAULT_PROFILE_ID);
        profile.name = json.optString("name", DEFAULT_PROFILE_NAME);
        profile.avatarSeed = json.optString("avatarSeed", DEFAULT_AVATAR_SEED);
        profile.avatarUrl = getDiceBearUrl(profile.avatarSeed);
        profile.isKids = json.optBoolean("isKids", false);
        profile.createdAt = json.optLong("createdAt", System.currentTimeMillis());
        return profile;
    }
}
