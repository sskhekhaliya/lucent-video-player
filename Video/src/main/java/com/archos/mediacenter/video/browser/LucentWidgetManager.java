package com.archos.mediacenter.video.browser;

import android.content.Context;
import android.content.SharedPreferences;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.adapters.object.Base;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.utils.LucentArtworkCache;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Manages Home Screen Widgets configuration:
 * - Renaming widget display titles
 * - Toggling widget visibility on Home
 * - Adding & managing universal condition-based custom widgets (including Anime)
 */
public class LucentWidgetManager {

    private static final String PREF_NAME = "lucent_widget_preferences";
    private static final String KEY_CUSTOM_WIDGETS = "custom_widgets_json";

    public static final String ID_RESUME = "resume";
    public static final String ID_RECENTLY_ADDED = "recently_added";
    public static final String ID_MOVIES = "movies";
    public static final String ID_TVSHOWS = "tvshows";
    public static final String ID_ANIME = "anime";
    public static final String ID_OTHERS = "others";
    public static final String ID_GENRES = "genres";
    public static final String ID_UNWATCHED = "unwatched";
    public static final String ID_TOP_RATED = "top_rated";
    public static final String ID_ALL_FILES = "all_files";

    public static final String MEDIA_ALL = "all";
    public static final String MEDIA_MOVIE = "movie";
    public static final String MEDIA_TV = "tv";

    public static final String SORT_DEFAULT = "default";
    public static final String SORT_RATING_DESC = "rating_desc";
    public static final String SORT_YEAR_DESC = "year_desc";
    public static final String SORT_TITLE_ASC = "title_asc";

    /**
     * Universal condition specification for any filtered widget (Anime, Country, Genre, Rating, etc.).
     */
    public static class WidgetFilterSpec implements Serializable {
        public String mediaType = MEDIA_ALL;
        public List<String> countries = new ArrayList<>();
        public List<String> genres = new ArrayList<>();
        public boolean matchAllGenres = false;
        public float minRating = 0f;
        public boolean unwatchedOnly = false;
        public String sortOrder = SORT_DEFAULT;

        public WidgetFilterSpec() {
        }

        public static WidgetFilterSpec createAnimeFilterSpec() {
            WidgetFilterSpec spec = new WidgetFilterSpec();
            spec.mediaType = MEDIA_TV;
            spec.countries.add("JP");
            spec.genres.add("Animation");
            spec.matchAllGenres = true;
            return spec;
        }

        public JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("mediaType", mediaType != null ? mediaType : MEDIA_ALL);
                JSONArray cArr = new JSONArray();
                if (countries != null) {
                    for (String c : countries) {
                        if (c != null && !c.trim().isEmpty()) {
                            cArr.put(c.trim().toUpperCase(Locale.ROOT));
                        }
                    }
                }
                obj.put("countries", cArr);
                JSONArray gArr = new JSONArray();
                if (genres != null) {
                    for (String g : genres) {
                        if (g != null && !g.trim().isEmpty()) {
                            gArr.put(g.trim());
                        }
                    }
                }
                obj.put("genres", gArr);
                obj.put("matchAllGenres", matchAllGenres);
                obj.put("minRating", (double) minRating);
                obj.put("unwatchedOnly", unwatchedOnly);
                obj.put("sortOrder", sortOrder != null ? sortOrder : SORT_DEFAULT);
            } catch (Throwable ignored) {
            }
            return obj;
        }

        public static WidgetFilterSpec fromJson(JSONObject obj) {
            WidgetFilterSpec spec = new WidgetFilterSpec();
            if (obj == null) return spec;
            spec.mediaType = obj.optString("mediaType", MEDIA_ALL);
            JSONArray cArr = obj.optJSONArray("countries");
            if (cArr != null) {
                for (int i = 0; i < cArr.length(); i++) {
                    String c = cArr.optString(i, "").trim().toUpperCase(Locale.ROOT);
                    if (!c.isEmpty()) spec.countries.add(c);
                }
            }
            JSONArray gArr = obj.optJSONArray("genres");
            if (gArr != null) {
                for (int i = 0; i < gArr.length(); i++) {
                    String g = gArr.optString(i, "").trim();
                    if (!g.isEmpty()) spec.genres.add(g);
                }
            }
            spec.matchAllGenres = obj.optBoolean("matchAllGenres", false);
            spec.minRating = (float) obj.optDouble("minRating", 0.0);
            spec.unwatchedOnly = obj.optBoolean("unwatchedOnly", false);
            spec.sortOrder = obj.optString("sortOrder", SORT_DEFAULT);
            return spec;
        }

        public String describe() {
            List<String> parts = new ArrayList<>();
            if (MEDIA_MOVIE.equals(mediaType)) parts.add("Movies");
            else if (MEDIA_TV.equals(mediaType)) parts.add("TV Shows");
            else parts.add("All");

            if (countries != null && !countries.isEmpty()) {
                parts.add(String.join(", ", countries));
            }
            if (genres != null && !genres.isEmpty()) {
                parts.add(String.join(matchAllGenres ? " & " : " / ", genres));
            }
            if (minRating > 0f) {
                parts.add(String.format(Locale.US, "★ %.1f+", minRating));
            }
            if (unwatchedOnly) {
                parts.add("Unwatched");
            }
            return String.join(" • ", parts);
        }

        public boolean matches(Context ctx, Base item) {
            if (item == null) return false;
            boolean isMovie = (item instanceof Movie) || (item instanceof Video && !(item instanceof Tvshow));
            boolean isTv = (item instanceof Tvshow);

            if (MEDIA_MOVIE.equals(mediaType) && !isMovie) return false;
            if (MEDIA_TV.equals(mediaType) && !isTv) return false;
            if (!isMovie && !isTv) return false;

            if (unwatchedOnly) {
                if (item instanceof Tvshow s && s.isWatched()) return false;
                if (item instanceof Video v && v.isWatched()) return false;
            }

            long onlineId = 0;
            String type = isMovie ? "movie" : "tv";
            float rating = 0f;
            String genresStr = null;

            if (item instanceof Tvshow s) {
                onlineId = s.getOnlineId();
                rating = s.getRating();
                genresStr = s.getGenres();
            } else if (item instanceof Movie m) {
                onlineId = m.getOnlineId();
                rating = m.getRating();
                genresStr = m.getGenres();
            }

            if (rating <= 0f && ctx != null && onlineId > 0) {
                rating = LucentArtworkCache.getTmdbRating(ctx, type, onlineId);
            }
            if (minRating > 0f && rating < minRating) {
                return false;
            }

            if (genres != null && !genres.isEmpty()) {
                if ((genresStr == null || genresStr.trim().isEmpty()) && ctx != null && onlineId > 0) {
                    genresStr = LucentArtworkCache.getGenres(ctx, type, onlineId);
                }
                if (genresStr == null || genresStr.trim().isEmpty()) {
                    return false;
                }
                String lowerGenres = genresStr.toLowerCase(Locale.ROOT);
                if (matchAllGenres) {
                    for (String req : genres) {
                        if (!lowerGenres.contains(req.toLowerCase(Locale.ROOT))) {
                            return false;
                        }
                    }
                } else {
                    boolean anyMatch = false;
                    for (String req : genres) {
                        if (lowerGenres.contains(req.toLowerCase(Locale.ROOT))) {
                            anyMatch = true;
                            break;
                        }
                    }
                    if (!anyMatch) return false;
                }
            }

            if (countries != null && !countries.isEmpty()) {
                String cachedCountries = (ctx != null && onlineId > 0)
                        ? LucentArtworkCache.getOriginCountries(ctx, type, onlineId)
                        : null;
                if (cachedCountries == null || cachedCountries.trim().isEmpty()) {
                    return false;
                }
                String upperCached = cachedCountries.toUpperCase(Locale.ROOT);
                boolean countryMatch = false;
                for (String c : countries) {
                    if (upperCached.contains(c.trim().toUpperCase(Locale.ROOT))) {
                        countryMatch = true;
                        break;
                    }
                }
                if (!countryMatch) return false;
            }

            return true;
        }

        public List<Base> filterAndSort(Context ctx, List<? extends Base> candidates) {
            List<Base> out = new ArrayList<>();
            if (candidates == null) return out;
            for (Base item : candidates) {
                if (matches(ctx, item)) {
                    out.add(item);
                }
            }
            if (SORT_RATING_DESC.equals(sortOrder)) {
                out.sort((a, b) -> Float.compare(extractRating(ctx, b), extractRating(ctx, a)));
            } else if (SORT_YEAR_DESC.equals(sortOrder)) {
                out.sort((a, b) -> Integer.compare(extractYear(b), extractYear(a)));
            } else if (SORT_TITLE_ASC.equals(sortOrder)) {
                out.sort(Comparator.comparing(
                        item -> item.getName() != null ? item.getName().toLowerCase(Locale.ROOT) : ""));
            }
            return out;
        }

        private static float extractRating(Context ctx, Base item) {
            if (item instanceof Tvshow s) {
                float r = s.getRating();
                return (r <= 0f && ctx != null && s.getOnlineId() > 0)
                        ? LucentArtworkCache.getTmdbRating(ctx, "tv", s.getOnlineId()) : r;
            }
            if (item instanceof Movie m) {
                float r = m.getRating();
                return (r <= 0f && ctx != null && m.getOnlineId() > 0)
                        ? LucentArtworkCache.getTmdbRating(ctx, "movie", m.getOnlineId()) : r;
            }
            return 0f;
        }

        private static int extractYear(Base item) {
            if (item instanceof Movie m) return m.getYear();
            return 0;
        }
    }

    public static class WidgetItem implements Serializable {
        public String id;
        public String defaultTitle;
        public String customTitle;
        public int iconRes;
        public boolean isVisible;
        public boolean isCustom;
        public int categoryType;
        public WidgetFilterSpec filterSpec;

        public WidgetItem(String id, String defaultTitle, int iconRes, int categoryType) {
            this.id = id;
            this.defaultTitle = defaultTitle;
            this.customTitle = defaultTitle;
            this.iconRes = iconRes;
            this.isVisible = true;
            this.isCustom = false;
            this.categoryType = categoryType;
        }

        public String getDisplayName() {
            return (customTitle != null && !customTitle.trim().isEmpty()) ? customTitle : defaultTitle;
        }
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static final String KEY_ACTIVE_PROFILE_NAME = "active_profile_name";
    public static final String DEFAULT_PROFILE_NAME = "Primary Profile";

    public static String getActiveProfileName(Context context) {
        if (context == null) return DEFAULT_PROFILE_NAME;
        return getPrefs(context).getString(KEY_ACTIVE_PROFILE_NAME, DEFAULT_PROFILE_NAME);
    }

    public static String getActiveProfileFirstName(Context context) {
        String fullName = getActiveProfileName(context);
        if (fullName == null || fullName.trim().isEmpty()) {
            return "Primary";
        }
        String[] parts = fullName.trim().split("\\s+");
        return parts[0];
    }

    public static void setActiveProfileName(Context context, String name) {
        if (context == null) return;
        getPrefs(context).edit().putString(KEY_ACTIVE_PROFILE_NAME, name).apply();
    }

    public static boolean isWidgetVisible(Context context, String widgetId) {
        if (context == null || widgetId == null) return true;
        boolean defaultVal = true;
        if (ID_OTHERS.equals(widgetId) || ID_ALL_FILES.equals(widgetId)) {
            defaultVal = false;
        }
        return getPrefs(context).getBoolean("visible_" + widgetId, defaultVal);
    }

    public static void setWidgetVisible(Context context, String widgetId, boolean visible) {
        if (context == null || widgetId == null) return;
        getPrefs(context).edit().putBoolean("visible_" + widgetId, visible).apply();
    }

    public static String getWidgetTitle(Context context, String widgetId, String defaultTitle) {
        if (context == null || widgetId == null) return defaultTitle;
        return getPrefs(context).getString("title_" + widgetId, defaultTitle);
    }

    public static void setWidgetTitle(Context context, String widgetId, String title) {
        if (context == null || widgetId == null) return;
        getPrefs(context).edit().putString("title_" + widgetId, title).apply();
    }

    public static List<WidgetItem> getAllWidgets(Context context) {
        List<WidgetItem> list = new ArrayList<>();
        if (context == null) return list;

        list.add(createStandardItem(context, ID_RESUME, "Currently Watching", R.drawable.ic_player_play_crisp, LucentCategoryDetailFragment.CATEGORY_RESUME));
        list.add(createStandardItem(context, ID_RECENTLY_ADDED, "Recently Added", R.drawable.ic_refresh_glass, LucentCategoryDetailFragment.CATEGORY_RECENT));
        list.add(createStandardItem(context, ID_MOVIES, "Movies", R.drawable.ic_sidebar_movies, LucentCategoryDetailFragment.CATEGORY_MOVIES));
        list.add(createStandardItem(context, ID_TVSHOWS, "TV Shows", R.drawable.ic_sidebar_tv, LucentCategoryDetailFragment.CATEGORY_TV_SHOWS));

        WidgetItem animeItem = createStandardItem(context, ID_ANIME, "Anime", R.drawable.ic_sidebar_anime, LucentCategoryDetailFragment.CATEGORY_ANIME);
        animeItem.filterSpec = WidgetFilterSpec.createAnimeFilterSpec();
        list.add(animeItem);

        list.add(createStandardItem(context, ID_OTHERS, "Others (Raw Files)", R.drawable.ic_sidebar_others, LucentCategoryDetailFragment.CATEGORY_OTHERS));
        list.add(createStandardItem(context, ID_GENRES, "By Genre", R.drawable.ic_sidebar_movies, LucentCategoryDetailFragment.CATEGORY_GENRES));
        list.add(createStandardItem(context, ID_UNWATCHED, "Unwatched", R.drawable.ic_unwatched_corner_badge, LucentCategoryDetailFragment.CATEGORY_UNWATCHED));
        list.add(createStandardItem(context, ID_TOP_RATED, "Top Rated", R.drawable.ic_infuse_star, LucentCategoryDetailFragment.CATEGORY_TOP_RATED));
        list.add(createStandardItem(context, ID_ALL_FILES, "All Files", R.drawable.ic_sidebar_files, LucentCategoryDetailFragment.CATEGORY_ALL_FILES));

        list.addAll(getCustomWidgets(context));
        return list;
    }

    private static WidgetItem createStandardItem(Context context, String id, String defaultTitle, int iconRes, int cat) {
        WidgetItem item = new WidgetItem(id, defaultTitle, iconRes, cat);
        item.isVisible = isWidgetVisible(context, id);
        item.customTitle = getWidgetTitle(context, id, defaultTitle);
        item.isCustom = false;
        return item;
    }

    public static List<WidgetItem> getCustomWidgets(Context context) {
        List<WidgetItem> customList = new ArrayList<>();
        if (context == null) return customList;

        String json = getPrefs(context).getString(KEY_CUSTOM_WIDGETS, null);
        if (json != null && !json.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    String id = obj.optString("id");
                    String title = obj.optString("title");
                    int cat = obj.optInt("categoryType", LucentCategoryDetailFragment.CATEGORY_CUSTOM_WIDGET);
                    boolean vis = obj.optBoolean("visible", true);

                    WidgetItem item = new WidgetItem(id, title, R.drawable.ic_sidebar_widgets, cat);
                    item.customTitle = title;
                    item.isVisible = vis;
                    item.isCustom = true;
                    if (obj.has("filterSpec")) {
                        item.filterSpec = WidgetFilterSpec.fromJson(obj.optJSONObject("filterSpec"));
                    }
                    customList.add(item);
                }
            } catch (Throwable ignored) {
            }
        }
        return customList;
    }

    public static WidgetItem getCustomWidgetById(Context context, String widgetId) {
        if (context == null || widgetId == null) return null;
        for (WidgetItem item : getCustomWidgets(context)) {
            if (widgetId.equals(item.id)) return item;
        }
        return null;
    }

    public static void saveCustomWidgets(Context context, List<WidgetItem> customItems) {
        if (context == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (WidgetItem it : customItems) {
                if (it.isCustom) {
                    JSONObject obj = new JSONObject();
                    obj.put("id", it.id);
                    obj.put("title", it.getDisplayName());
                    obj.put("categoryType", it.categoryType);
                    obj.put("visible", it.isVisible);
                    if (it.filterSpec != null) {
                        obj.put("filterSpec", it.filterSpec.toJson());
                    }
                    arr.put(obj);
                }
            }
            getPrefs(context).edit().putString(KEY_CUSTOM_WIDGETS, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    public static void addCustomWidget(Context context, String title, int categoryType) {
        addCustomWidget(context, title, categoryType, null);
    }

    public static void addCustomWidget(Context context, String title, WidgetFilterSpec spec) {
        addCustomWidget(context, title, LucentCategoryDetailFragment.CATEGORY_CUSTOM_WIDGET, spec);
    }

    private static void addCustomWidget(Context context, String title, int categoryType, WidgetFilterSpec spec) {
        if (context == null || title == null || title.trim().isEmpty()) return;
        List<WidgetItem> existing = getCustomWidgets(context);
        String id = "custom_" + System.currentTimeMillis();
        WidgetItem newItem = new WidgetItem(id, title.trim(), R.drawable.ic_sidebar_widgets, categoryType);
        newItem.customTitle = title.trim();
        newItem.isVisible = true;
        newItem.isCustom = true;
        newItem.filterSpec = spec;
        existing.add(newItem);
        saveCustomWidgets(context, existing);
    }

    public static void removeCustomWidget(Context context, String widgetId) {
        if (context == null || widgetId == null) return;
        List<WidgetItem> existing = getCustomWidgets(context);
        existing.removeIf(item -> widgetId.equals(item.id));
        saveCustomWidgets(context, existing);
    }
}
