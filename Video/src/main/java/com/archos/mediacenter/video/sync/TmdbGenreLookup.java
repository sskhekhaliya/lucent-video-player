package com.archos.mediacenter.video.sync;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Static lookup dictionary mapping TMDb Genre IDs to human-readable names.
 * Covers all movie and TV show genres officially defined by TMDb.
 */
public class TmdbGenreLookup {

    private static final Map<Integer, String> GENRE_MAP = new HashMap<>();

    static {
        // Movie & Shared Genres
        GENRE_MAP.put(28, "Action");
        GENRE_MAP.put(12, "Adventure");
        GENRE_MAP.put(16, "Animation");
        GENRE_MAP.put(35, "Comedy");
        GENRE_MAP.put(80, "Crime");
        GENRE_MAP.put(99, "Documentary");
        GENRE_MAP.put(18, "Drama");
        GENRE_MAP.put(10751, "Family");
        GENRE_MAP.put(14, "Fantasy");
        GENRE_MAP.put(36, "History");
        GENRE_MAP.put(27, "Horror");
        GENRE_MAP.put(10402, "Music");
        GENRE_MAP.put(9648, "Mystery");
        GENRE_MAP.put(10749, "Romance");
        GENRE_MAP.put(878, "Science Fiction");
        GENRE_MAP.put(10770, "TV Movie");
        GENRE_MAP.put(53, "Thriller");
        GENRE_MAP.put(10752, "War");
        GENRE_MAP.put(37, "Western");

        // TV Specific Genres
        GENRE_MAP.put(10759, "Action & Adventure");
        GENRE_MAP.put(10762, "Kids");
        GENRE_MAP.put(10763, "News");
        GENRE_MAP.put(10764, "Reality");
        GENRE_MAP.put(10765, "Sci-Fi & Fantasy");
        GENRE_MAP.put(10766, "Soap");
        GENRE_MAP.put(10767, "Talk");
        GENRE_MAP.put(10768, "War & Politics");
    }

    /**
     * Resolves a single TMDb genre ID to its name.
     */
    @NonNull
    public static String getGenreName(int id) {
        String name = GENRE_MAP.get(id);
        return name != null ? name : "";
    }

    /**
     * Formats a list of genre IDs or genre objects into a comma-separated string (e.g. "Action, Thriller, Science Fiction").
     */
    @NonNull
    public static String formatGenreIds(@Nullable List<?> genreIds) {
        if (genreIds == null || genreIds.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (Object item : genreIds) {
            if (item == null) continue;
            if (item instanceof Map) {
                Map<?, ?> m = (Map<?, ?>) item;
                if (m.containsKey("name") && m.get("name") != null) {
                    String n = String.valueOf(m.get("name")).trim();
                    if (!n.isEmpty()) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(n);
                        continue;
                    }
                }
                if (m.containsKey("id") && m.get("id") instanceof Number) {
                    int id = ((Number) m.get("id")).intValue();
                    String name = GENRE_MAP.get(id);
                    if (name != null && !name.isEmpty()) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(name);
                    }
                    continue;
                }
            }
            int id = -1;
            if (item instanceof Number) {
                id = ((Number) item).intValue();
            } else if (item instanceof String) {
                try {
                    id = Integer.parseInt((String) item);
                } catch (Exception ignored) {
                    String str = ((String) item).trim();
                    if (!str.isEmpty() && !str.matches("\\d+")) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(str);
                        continue;
                    }
                }
            }
            if (id != -1) {
                String name = GENRE_MAP.get(id);
                if (name != null && !name.isEmpty()) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(name);
                }
            }
        }
        return sb.toString();
    }

    /**
     * Returns a list of human-readable genre names for a given list of genre IDs.
     */
    @NonNull
    public static List<String> getGenreNames(@Nullable List<?> genreIds) {
        List<String> list = new ArrayList<>();
        if (genreIds == null || genreIds.isEmpty()) return list;
        for (Object item : genreIds) {
            if (item == null) continue;
            if (item instanceof Map) {
                Map<?, ?> m = (Map<?, ?>) item;
                if (m.containsKey("name") && m.get("name") != null) {
                    String n = String.valueOf(m.get("name")).trim();
                    if (!n.isEmpty()) {
                        list.add(n);
                        continue;
                    }
                }
                if (m.containsKey("id") && m.get("id") instanceof Number) {
                    int id = ((Number) m.get("id")).intValue();
                    String name = GENRE_MAP.get(id);
                    if (name != null && !name.isEmpty()) {
                        list.add(name);
                    }
                    continue;
                }
            }
            int id = -1;
            if (item instanceof Number) {
                id = ((Number) item).intValue();
            } else if (item instanceof String) {
                try {
                    id = Integer.parseInt((String) item);
                } catch (Exception ignored) {
                    String str = ((String) item).trim();
                    if (!str.isEmpty() && !str.matches("\\d+")) {
                        list.add(str);
                        continue;
                    }
                }
            }
            if (id != -1) {
                String name = GENRE_MAP.get(id);
                if (name != null && !name.isEmpty()) {
                    list.add(name);
                }
            }
        }
        return list;
    }
}
