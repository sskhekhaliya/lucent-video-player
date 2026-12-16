# Lucent OTT Platform - Architecture & Fast Reference Guide

## 1. Quick Device & Launch Info
- **Target Device**: Connected via ADB (`A142`, `0004534AM000391`, Nothing Phone)
- **Application Package**: `com.lucent.player`
- **Main Launch Activity**: `com.lucent.player/.browser.BrowserActivityVideo`
- **Detail Screen Activity**: `com.lucent.player/.info.VideoInfoActivity`
- **Live Sync Daemon**: `D:\Projects\Lucent\live_sync.ps1`
  - Runs in background, monitors `Video/res`, `Video/src`, `MediaLib/`
  - Incremental build & hot-push: `cd Video; .\gradlew.bat installNoamazonDebug --offline`

---

## 2. UI Sample References (`D:\Projects\Lucent\UI\`)
- `sample_phone_movie_top.jpg`: Phone movie details top (Backdrop, ClearLogo, Meta, Play pill, Borderless Actions, Ratings)
- `sample_phone_movie_scrolled.jpg`: Phone movie details scrolled (Cast & Crew, Genres pills, Movies collection row, File pill)
- `sample_tablet_movie_dark.jpg`: Tablet/Landscape dark movie details
- `sample_tablet_movie_light.jpg`: Tablet/Landscape light movie details
- `sample_tablet_series_dark.jpg`: TV Series dark details with episode cards
- `sample_tablet_series_light.jpg`: TV Series light details
- `sample_tablet_home_dark.jpg`: Tablet home dashboard dark theme with floating pill dock
- `sample_tablet_home_light.jpg`: Tablet home dashboard light theme
- `sample_player.jpg`: In-video player HUD controls

---

## 3. Key Layouts & Code Locations
- **Hero Header**: `Video/res/layout/infuse_hero_detail_header.xml`
  - `@+id/infuse_hero_logo`: ImageView for ClearArt movie/show logo (72dp height, centered)
  - `@+id/infuse_hero_title`: Fallback text title when logo is unavailable
  - `@+id/infuse_play_pill_button`: Primary Play/Resume button
  - Action buttons: Watched, Download, Bookmark, Star, Trash
- **Content Scroll Layout**: `Video/res/layout/video_info2_common_content.xml`
  - Encloses hero header, `scraper_container` (Cast & Crew, Trailers), `subtitles_container`, and `info_file_container`
- **Detail Screen Controller**: `Video/src/main/java/com/archos/mediacenter/video/info/VideoInfoActivityFragment.java`
  - `loadMovieLogo(onlineId, isMovie, fallbackTitle)`: Async TMDB logo fetcher
  - Textless backdrop resolver: selects clean artwork where `iso_639_1 == null` or `"xx"`
  - Background styling: solid `#0B0C10` canvas with dark frosted glass cards (`#801C1E26`)

---

## 4. Unified Firebase & Cloud Architecture

### Shared Crowdsourced Media: `/media/{type}_{id}`
Stores complete, ready-to-render metadata so other users load in <50ms without hitting TMDB:
- `id`: e.g. `movie_674`
- `tmdb_id`, `imdb_id`, `type`: `movie` | `show`
- `title`, `year`, `runtime_minutes`, `content_rating`
- `synopsis`, `genres` (array of strings)
- `artwork`:
  - `backdrop_url`: High-res textless backdrop
  - `poster_url`: High-res textless vertical poster
  - `logo_url`: Transparent PNG clearart logo
- `ratings`: `tmdb`, `imdb`, `rotten_tomatoes`
- `cast`: Array of `{ name, role, avatar_url }`
- `crew`: `{ director, writers }`
- `collection`: `{ id, name }`

### User Account Data: `/users/{uid}`
- `continue_watching`: Map of media progress (`position_ms`, `duration_ms`, `percentage`, `last_watched`)
- `favorites`: Array of media IDs
- `bookmarks`: Array of media IDs
- `sources`: Array of WebDAV/Alist/SMB connection credentials
