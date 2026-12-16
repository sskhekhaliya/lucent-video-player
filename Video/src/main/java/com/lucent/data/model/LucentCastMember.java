package com.lucent.data.model;

import com.archos.mediacenter.video.utils.LucentArtworkCache;
import java.io.Serializable;

public class LucentCastMember implements Serializable {
    private String name;
    private String role;
    private String avatarPath; // Relative path e.g. "/xyz.jpg" or full URL

    public LucentCastMember() {}

    public LucentCastMember(String name, String role, String avatarUrlOrPath) {
        this.name = name;
        this.role = role;
        setAvatarUrl(avatarUrlOrPath);
    }

    public String getName() { return name != null ? name : ""; }
    public void setName(String name) { this.name = name; }

    public String getRole() { return role != null ? role : ""; }
    public void setRole(String role) { this.role = role; }

    public String getAvatarPath() { return avatarPath; }

    /**
     * Returns the full avatar image URL with default thumbnail resolution (w185).
     */
    public String getAvatarUrl() {
        return getAvatarUrl("w185");
    }

    /**
     * Dynamically resolves avatar URL for requested TMDB size (e.g. "w185", "h632", "original").
     */
    public String getAvatarUrl(String size) {
        return LucentArtworkCache.resolveArtworkUrl(avatarPath, size);
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarPath = LucentArtworkCache.normalizeArtworkPath(avatarUrl);
    }
}
