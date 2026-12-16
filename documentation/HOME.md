# Home Screen (`HOME`)

The Home Screen (`LucentHomeFragment`) is the central browsing dashboard of Lucent. It coordinates media loaders, user preferences, background scrapers, and individual UI widgets into a unified interface.

---

## 🧭 Home Sections Overview

1. **Home Top Header Bar**: Translucent glass floating control bar over the hero banner — see [[WIDGET_HOME_TOP_HEADER_BAR]].
2. **Hero Carousel**: Full-bleed featured movies banner — see [[HERO_CAROUSEL_ARCHITECTURE]].
3. **Resume / In-Progress**: Active playback progress and upcoming unwatched episodes (`LOADER_WATCHING`).
4. **Recently Added**: Newest additions with TV episode deduplication — see [[WIDGET_RECENTLY_ADDED]].
5. **Collection Rows**: Filtered poster grids for Movies, TV Shows, Anime, Genres, and Top Rated content.

---

## ⚙️ Home Settings & Configuration

The Home Screen adapts dynamically to several user preferences stored in `SharedPreferences`:

### 1. Hide Watched Videos (`hide_watched`)
- **Setting Key**: `"hide_watched"` (boolean)
- **Engine Handler**: `LoaderUtils.mustHideWatchedVideo()`
- **Impact on Home**:
  - When enabled, appends `ARCHOS_BOOKMARK != -2` (where `-2` represents fully watched) to the SQL selection filters of media loaders.
  - Hides watched movies and finished TV shows from the **Recently Added**, **Movies**, and **Unwatched** rows.

### 2. Smart Recently Added (Permanently Built-In)
- **Engine Handler**: `LoaderUtils.isSmartRecentlyRows()` (always returns `true`)
- **Impact on Home**:
  - Permanently active without requiring a toggle switch.
  - Automatically filters out any video that has already been started (`ARCHOS_LAST_TIME_PLAYED > 0`), ensuring in-progress media only appears in **Resume / Up Next**.
  - Groups episodes by series IMDb/TMDb ID so that newly imported seasons do not crowd out other content.
  - Full details: [[WIDGET_RECENTLY_ADDED]].

### 3. Incognito Mode (`PrivateMode`)
- **Engine Handler**: `com.archos.mediacenter.video.player.PrivateMode`
- **Architecture & Hybrid Storage**: See [[INCOGNITO_MODE_ARCHITECTURE]].
- **Impact on Home**:
  - Automatically switches theme to **AMOLED Pure Pitch Black (`#000000`)**.
  - Top-right capsule switches to Lucent Violet glowing border with Incognito icon (`#7C5CFC`).
  - Halts recording of playback history, resume points, and Trakt scrobbles.
  - Entering triggers an informational warning dialog; exiting triggers a confirmation dialog that automatically purges ephemeral session sources with zero footprint.
  - Private Vault sources are revealed while active, and locked/hidden when inactive.

### 4. Dynamic Theme Adaptation
- **Setting Key**: `VideoPreferencesCommon.KEY_APP_THEME`
- **Impact on Home**:
  - Listens via `OnSharedPreferenceChangeListener`.
  - Dynamically recalculates glassmorphic tints, text contrast, dot indicators, and button backgrounds (Dark Luminous Violet `#7C5CFC` vs. Light Electric Indigo `#6366F1`).
  - Automatically overridden to Pure Black while Incognito Mode is active.

### 5. Media Store Content Observers
- Registers observers for:
  - `VideoStore.Video.Media.EXTERNAL_CONTENT_URI`
  - `ScraperStore.ALL_CONTENT_URI`
- Uses a 1-second debounce runnable (`mReloadLoadersRunnable`) to batch database updates and prevent stutter when multiple files are scanned concurrently.

---

## 🧩 Home Widgets Directory

Each functional section of the Home Screen is documented in its own dedicated specification:

1. **Home Top Header Bar**: [[WIDGET_HOME_TOP_HEADER_BAR]]
   - **Official Name**: **Home Top Header Bar** (`R.id.top_floating_bar`)
   - Sticky translucent glass bar pinned directly above the scroll view just below the mobile status bar.
   - Houses the Brand/Files pill on the left and a unified HUD capsule on the right containing Search and More Options (Rescan & Incognito Mode).
   - Features dual Incognito Mode indicators (Incognito icon + violet capsule aura) and top status bar protective gradient scrim (`home_status_bar_scrim`).
   - *Note: Help / FAQ is deferred and will be added in a future update.* Preferences is accessed via the bottom dock.

2. **Hero Carousel**: [[HERO_CAROUSEL_ARCHITECTURE]]
   - Top full-bleed featured movies banner, TMDb 6-tier priority ladder, library-only matching, and infinite looping.

3. **Recently Added**: [[WIDGET_RECENTLY_ADDED]]
   - Latest scanned media, smart deduplication of TV show episodes, and date-added ordering.

4. **Resume / In-Progress**: `[[WIDGET_RESUME_UP_NEXT]]` *(Planned)*
   - Tracks in-progress movies and upcoming unwatched episodes with progress bars and Trakt sync.

5. **Movies & TV Shows Rows**: `[[WIDGET_MEDIA_ROWS]]` *(Planned)*
   - Scraped poster grids for library collections, genres, anime, and top-rated media.

---

## 🔗 Related Documentation

- [[COMPONENT_LIQUID_GLASS]]: Physics-inspired Liquid Glass optical refraction component.
- [[INCOGNITO_MODE_ARCHITECTURE]]: Complete ephemeral and private vault storage specification.
- [[METADATA_SCANNING_AND_MATCHING]]: Metadata extraction and scraping algorithms.
- [[README]]: Main vault index.
