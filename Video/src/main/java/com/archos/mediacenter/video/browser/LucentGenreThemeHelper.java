package com.archos.mediacenter.video.browser;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.LruCache;
import androidx.palette.graphics.Palette;

import com.archos.mediacenter.video.browser.adapters.object.Collection;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Genre;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.utils.LucentArtworkCache;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class LucentGenreThemeHelper {

    private static final LruCache<String, GradientDrawable> sPaletteCache = new LruCache<>(60);

    public interface OnGradientReadyListener {
        void onGradientReady(GradientDrawable gradient);
    }

    public static GradientDrawable getCachedGradient(String key) {
        if (key == null) return null;
        return sPaletteCache.get(key);
    }

    public static void putCachedGradient(String key, GradientDrawable drawable) {
        if (key != null && drawable != null) {
            sPaletteCache.put(key, drawable);
        }
    }

    public static void extractGradientFromBitmap(Bitmap bitmap, String cacheKey, String fallbackGenre, OnGradientReadyListener listener) {
        if (cacheKey != null) {
            GradientDrawable cached = sPaletteCache.get(cacheKey);
            if (cached != null) {
                if (listener != null) listener.onGradientReady(cached);
                return;
            }
        }
        if (bitmap == null || bitmap.isRecycled()) {
            if (listener != null) listener.onGradientReady(getGenreGradient(fallbackGenre));
            return;
        }

        try {
            Palette.from(bitmap).maximumColorCount(16).generate(palette -> {
                if (palette == null) {
                    if (listener != null) listener.onGradientReady(getGenreGradient(fallbackGenre));
                    return;
                }
                int vibrant = palette.getVibrantColor(0);
                int darkVibrant = palette.getDarkVibrantColor(0);
                int lightVibrant = palette.getLightVibrantColor(0);
                int dominant = palette.getDominantColor(0);
                int muted = palette.getMutedColor(0);
                int darkMuted = palette.getDarkMutedColor(0);

                int c1 = darkVibrant != 0 ? darkVibrant : (darkMuted != 0 ? darkMuted : dominant);
                int c2 = vibrant != 0 ? vibrant : (dominant != 0 ? dominant : c1);
                int c3 = lightVibrant != 0 ? lightVibrant : (muted != 0 ? muted : dominant);

                if (c1 == 0 && c2 == 0) {
                    if (listener != null) listener.onGradientReady(getGenreGradient(fallbackGenre));
                    return;
                }
                if (c1 == 0) c1 = c2;
                if (c3 == 0) c3 = c2;

                // Translucent alpha (~50% opacity) so the backdrop image beneath is clearly visible
                int a1 = (c1 & 0x00FFFFFF) | 0x80000000;
                int a2 = (c2 & 0x00FFFFFF) | 0x75000000;
                int a3 = (c3 & 0x00FFFFFF) | 0x80000000;

                GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] { a1, a2, a3 });
                if (cacheKey != null) {
                    sPaletteCache.put(cacheKey, gd);
                }
                if (listener != null) {
                    listener.onGradientReady(gd);
                }
            });
        } catch (Throwable t) {
            if (listener != null) listener.onGradientReady(getGenreGradient(fallbackGenre));
        }
    }

    public static Uri resolveMediaUri(String path) {
        if (path == null || path.trim().isEmpty()) {
            return null;
        }
        String trimmed = path.trim();
        if (trimmed.startsWith("content://") || trimmed.startsWith("file://")
                || trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return Uri.parse(trimmed);
        }
        try {
            File f = new File(trimmed);
            return Uri.fromFile(f);
        } catch (Throwable t) {
            return Uri.parse(trimmed);
        }
    }

    public static GradientDrawable getGenreGradient(String name) {
        int[] colors = getGenreGradientColors(name);
        return new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors);
    }

    public static int[] getGenreGradientColors(String name) {
        if (name == null) {
            return new int[] { 0x802C3E50, 0x8034495E, 0x804A6572 };
        }
        String lower = name.toLowerCase(Locale.ROOT);

        // Action: Indigo/Royal Blue -> Magenta/Pink -> Fiery Orange/Red (matching screenshot)
        if (lower.contains("action")) {
            return new int[] { 0x80283593, 0x80C2185B, 0x80F4511E };
        }
        // Adventure: Deep Atmospheric Navy -> Oceanic Slate -> Steel Blue (matching screenshot)
        if (lower.contains("adventure")) {
            return new int[] { 0x850D253A, 0x851E4968, 0x852E6B9E };
        }
        // Comedy: Sunset Golden Orange -> Hot Pink/Fuchsia -> Royal Purple (matching screenshot)
        if (lower.contains("comedy")) {
            return new int[] { 0x80FF8F00, 0x80E91E63, 0x807B1FA2 };
        }
        // Drama: Burgundy -> Crimson -> Warm Amber
        if (lower.contains("drama")) {
            return new int[] { 0x80880E4F, 0x80C2185B, 0x80E65100 };
        }
        // Animation / Family: Emerald -> Vivid Mint -> Lime Green
        if (lower.contains("animation") || lower.contains("anime") || lower.contains("family")) {
            return new int[] { 0x8000796B, 0x8000BFA5, 0x8064DD17 };
        }
        // Sci-Fi / Science Fiction / Fantasy: Electric Cyan -> Cosmic Violet -> Deep Indigo
        if (lower.contains("sci") || lower.contains("fantasy")) {
            return new int[] { 0x800091EA, 0x806200EA, 0x807C4DFF };
        }
        // Horror: Night Ink -> Dark Wine -> Blood Crimson
        if (lower.contains("horror")) {
            return new int[] { 0x85120A1E, 0x804A148C, 0x80B71C1C };
        }
        // Thriller / Mystery: Midnight Navy -> Charcoal -> Spruce
        if (lower.contains("thrill") || lower.contains("mystery")) {
            return new int[] { 0x801A237E, 0x80004D40, 0x80263238 };
        }
        // Crime: Noir Black -> Graphite -> Steel
        if (lower.contains("crime")) {
            return new int[] { 0x85212121, 0x8037474F, 0x80455A64 };
        }
        // Romance: Blossom Pink -> Hot Magenta -> Deep Plum
        if (lower.contains("romance")) {
            return new int[] { 0x80FF4081, 0x80E91E63, 0x80880E4F };
        }
        // Documentary / History / War: Dark Bronze -> Warm Walnut -> Golden Sepia
        if (lower.contains("documentary") || lower.contains("history") || lower.contains("war")) {
            return new int[] { 0x803E2723, 0x805D4037, 0x808D6E63 };
        }
        // Music: Electric Blue -> Violet -> Neon Magenta
        if (lower.contains("music")) {
            return new int[] { 0x800052D4, 0x804364F7, 0x806FB1FC };
        }
        // Default modern slate gradient
        return new int[] { 0x802C3E50, 0x8034495E, 0x804A6572 };
    }

    public static int getGenrePrimaryColor(String name) {
        int[] colors = getGenreGradientColors(name);
        return colors[1];
    }

    /**
     * Resolves textless vertical poster (posterNoLang) for any video item (Video, Tvshow, Collection, Genre).
     * Strictly avoids localized thumbnail text.
     */
    public static Uri resolvePosterNoLang(Context context, Object item) {
        if (item == null) return null;
        if (context != null) {
            long onlineId = -1;
            String type = "movie";
            if (item instanceof Video v) {
                onlineId = v.getOnlineId();
                type = v.isMovie() ? "movie" : "show";
            } else if (item instanceof Tvshow s) {
                onlineId = s.getOnlineId();
                type = "show";
            }
            if (onlineId > 0) {
                String hero = LucentArtworkCache.getHeroUrl(context, type, onlineId, true);
                if (hero != null && !hero.isEmpty()) {
                    return resolveMediaUri(hero);
                }
            }
        }
        if (item instanceof Video v) {
            Uri u = v.getPosterUri();
            if (u != null) return u;
            if (v instanceof Episode ep) return ep.getPictureUri();
        } else if (item instanceof Tvshow s) {
            return s.getPosterUri();
        } else if (item instanceof Collection c) {
            return c.getPosterUri();
        } else if (item instanceof Genre g) {
            return g.getPosterUri();
        }
        return null;
    }

    /**
     * Resolves textless landscape backdrop (backdropNoLang) for any video item.
     */
    public static Uri resolveBackdropNoLang(Context context, Object item) {
        if (item == null) return null;
        if (context != null) {
            long onlineId = -1;
            String type = "movie";
            if (item instanceof Video v) {
                onlineId = v.getOnlineId();
                type = v.isMovie() ? "movie" : "show";
            } else if (item instanceof Tvshow s) {
                onlineId = s.getOnlineId();
                type = "show";
            }
            if (onlineId > 0) {
                String hero = LucentArtworkCache.getHeroUrl(context, type, onlineId, false);
                if (hero != null && !hero.isEmpty()) {
                    return resolveMediaUri(hero);
                }
            }
        }
        if (item instanceof Video v) {
            Uri u = v.getBackdropUri();
            if (u != null) return u;
            return v.getPosterUri();
        } else if (item instanceof Tvshow s) {
            return s.getPosterUri();
        } else if (item instanceof Collection c) {
            return c.getBackdropUri();
        } else if (item instanceof Genre g) {
            return g.getBackdropUri();
        }
        return null;
    }

    /**
     * Assigns distinct, unique artwork (backdrop or poster) to each genre in genreNames
     * from available movies and TV shows in the user's library.
     * Guarantees each genre gets a different title's artwork if available.
     */
    public static Map<String, Uri> allocateDistinctGenreArtwork(
            Context context,
            List<String> genreNames,
            List<Video> movies,
            java.util.Collection<Tvshow> tvshows,
            boolean isBackdrop) {

        Map<String, Uri> result = new LinkedHashMap<>();
        if (genreNames == null || genreNames.isEmpty()) {
            return result;
        }

        Set<String> usedMediaKeys = new HashSet<>();

        for (String genreName : genreNames) {
            if (genreName == null || genreName.trim().isEmpty()) continue;
            String lower = genreName.toLowerCase(Locale.ROOT).trim();
            String searchTag = lower.contains("sci") ? "sci" : lower;

            List<Object> candidates = new ArrayList<>();

            // 1. Gather all matching movies in library
            if (movies != null) {
                for (Video m : movies) {
                    if (m == null) continue;
                    String g = m.getGenres();
                    if (g != null && g.toLowerCase(Locale.ROOT).contains(searchTag)) {
                        candidates.add(m);
                    }
                }
            }

            // 2. Gather all matching TV shows in library
            if (tvshows != null) {
                for (Tvshow s : tvshows) {
                    if (s == null) continue;
                    String g = s.getGenres();
                    if (g != null && g.toLowerCase(Locale.ROOT).contains(searchTag)) {
                        candidates.add(s);
                    }
                }
            }

            // 3. Greedily pick the first candidate that hasn't been used yet
            Object chosen = null;
            for (Object cand : candidates) {
                String key = (cand instanceof Video v)
                        ? ("m_" + (v.getOnlineId() > 0 ? v.getOnlineId() : v.getId()))
                        : ("s_" + (((Tvshow) cand).getOnlineId() > 0 ? ((Tvshow) cand).getOnlineId() : ((Tvshow) cand).getId()));
                if (!usedMediaKeys.contains(key)) {
                    chosen = cand;
                    usedMediaKeys.add(key);
                    break;
                }
            }

            // 4. Fallback if all candidates have already been used by other genres: reuse first candidate
            if (chosen == null && !candidates.isEmpty()) {
                chosen = candidates.get(0);
            }

            if (chosen != null) {
                Uri artwork = isBackdrop ? resolveBackdropNoLang(context, chosen) : resolvePosterNoLang(context, chosen);
                if (artwork != null) {
                    result.put(genreName, artwork);
                }
            }
        }

        return result;
    }
}
