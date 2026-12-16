package com.lucent.data.model;

import com.archos.mediacenter.video.utils.LucentArtworkCache;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Unified Media Model for Lucent OTT Platform.
 * Matches Firebase `/media/{id}` JSON structure for cloud caching.
 * Supports compact relative TMDB paths with dynamic resolution for any size.
 */
public class LucentMedia implements Serializable {
    private String id;              // e.g. "movie_674"
    private long tmdbId;            // e.g. 674
    private String imdbId;          // e.g. "tt0330373"
    private String type;            // "movie" or "show"
    private String title;
    private int year;
    private int runtimeMinutes;
    private float rating;
    private String contentRating;   // "PG-13", "R", "U/A 16+"
    private String synopsis;
    private List<String> genres = new ArrayList<>();

    // Compact relative artwork paths (or full URLs for local/custom media)
    private String backdropPath;    // e.g. "/7c9UVPPiTPltouxShY9fNuRJ0wv.jpg"
    private String posterPath;      // e.g. "/wuMc08ipKEatf9rnMNXvIDxqP4W.jpg"
    private String logoPath;        // e.g. "/e21b79G9qRkC5vjL5Wb.png"
    private String thumbnailPath;   // Local poster URI or relative TMDB poster path

    // Critic Ratings
    private float imdbRating;
    private float tmdbRating;
    private int rtRating;           // Rotten tomatoes percentage e.g. 88

    // Cast & Crew
    private String director;
    private List<LucentCastMember> cast = new ArrayList<>();

    // Collection / Franchise
    private int collectionId;
    private String collectionName;

    // Local / Cloud source file
    private String filePath;
    private long fileSize;

    public LucentMedia() {}

    public String getId() { return id != null ? id : (type + "_" + tmdbId); }
    public void setId(String id) { this.id = id; }

    public long getTmdbId() { return tmdbId; }
    public void setTmdbId(long tmdbId) { this.tmdbId = tmdbId; }

    public String getImdbId() { return imdbId; }
    public void setImdbId(String imdbId) { this.imdbId = imdbId; }

    public String getType() { return type != null ? type : "movie"; }
    public void setType(String type) { this.type = type; }

    public String getTitle() { return title != null ? title : ""; }
    public void setTitle(String title) { this.title = title; }

    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }

    public int getRuntimeMinutes() { return runtimeMinutes; }
    public void setRuntimeMinutes(int runtimeMinutes) { this.runtimeMinutes = runtimeMinutes; }

    public float getRating() { return rating; }
    public void setRating(float rating) { this.rating = rating; }

    public String getContentRating() { return contentRating; }
    public void setContentRating(String contentRating) { this.contentRating = contentRating; }

    public String getSynopsis() { return synopsis != null ? synopsis : ""; }
    public void setSynopsis(String synopsis) { this.synopsis = synopsis; }

    public List<String> getGenres() { return genres; }
    public void setGenres(List<String> genres) { this.genres = genres != null ? genres : new ArrayList<>(); }

    // --- Dynamic Artwork Getters & Setters ---

    public String getBackdropPath() { return backdropPath; }
    public String getBackdropUrl() { return getBackdropUrl("original"); }
    public String getBackdropUrl(String size) {
        return LucentArtworkCache.resolveArtworkUrl(backdropPath, size);
    }
    public void setBackdropUrl(String backdropUrl) {
        this.backdropPath = LucentArtworkCache.normalizeArtworkPath(backdropUrl);
    }

    public String getPosterPath() { return posterPath; }
    public String getPosterUrl() { return getPosterUrl("w500"); }
    public String getPosterUrl(String size) {
        return LucentArtworkCache.resolveArtworkUrl(posterPath, size);
    }
    public void setPosterUrl(String posterUrl) {
        this.posterPath = LucentArtworkCache.normalizeArtworkPath(posterUrl);
    }

    public String getLogoPath() { return logoPath; }
    public String getLogoUrl() { return getLogoUrl("w500"); }
    public String getLogoUrl(String size) {
        return LucentArtworkCache.resolveArtworkUrl(logoPath, size);
    }
    public void setLogoUrl(String logoUrl) {
        this.logoPath = LucentArtworkCache.normalizeArtworkPath(logoUrl);
    }

    public String getThumbnailPath() { return thumbnailPath != null ? thumbnailPath : posterPath; }
    public String getThumbnailUrl() { return getThumbnailUrl("w500"); }
    public String getThumbnailUrl(String size) {
        String target = thumbnailPath != null ? thumbnailPath : posterPath;
        return LucentArtworkCache.resolveArtworkUrl(target, size);
    }
    public void setThumbnailUrl(String thumbnailUrl) {
        this.thumbnailPath = LucentArtworkCache.normalizeArtworkPath(thumbnailUrl);
    }

    // --- Ratings ---

    public float getImdbRating() { return imdbRating; }
    public void setImdbRating(float imdbRating) { this.imdbRating = imdbRating; }

    public float getTmdbRating() { return tmdbRating; }
    public void setTmdbRating(float tmdbRating) { this.tmdbRating = tmdbRating; }

    public int getRtRating() { return rtRating; }
    public void setRtRating(int rtRating) { this.rtRating = rtRating; }

    // --- Cast & Crew ---

    public String getDirector() { return director != null ? director : ""; }
    public void setDirector(String director) { this.director = director; }

    public List<LucentCastMember> getCast() { return cast; }
    public void setCast(List<LucentCastMember> cast) { this.cast = cast != null ? cast : new ArrayList<>(); }

    // --- Collection ---

    public int getCollectionId() { return collectionId; }
    public void setCollectionId(int collectionId) { this.collectionId = collectionId; }

    public String getCollectionName() { return collectionName; }
    public void setCollectionName(String collectionName) { this.collectionName = collectionName; }

    // --- Source File ---

    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }

    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }
}
