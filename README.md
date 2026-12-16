# Lucent

**Lucent** (`com.lucent.player`) is a modern Android OTT and local media player built on top of Nova Video Player (`com.archos.mediacenter.video`), featuring a glassmorphic UI, storage-agnostic network streaming, Firebase cloud library sync, and rich playback controls.

---

## Features

- **Storage-Agnostic Streaming**: Direct playback from **WebDAV / WebDAVS, SMB / SMB2 / SMB3, SFTP, FTP / FTPS, UPnP**, and local/USB storage without requiring a transcoding server.
- **Glassmorphic OTT UI**: Hero artwork carousel, Continue Watching, Movies, TV Shows, Anime, and merged library Genres with Light, Dark, and AMOLED Incognito themes.
- **Real-Time Cloud Sync & Profiles**: Multi-profile support, watch history sync, and encrypted server sharing backed by Firebase Firestore & Cloud Functions.
- **Metadata & Artwork**: TMDB, IMDb, and TVDB scraping with textless hero backdrops, logos, and automatic artwork caching.
- **OpenSubtitles Downloader & Two-Tap Sync**:
  - In-player glassmorphic **Download Subtitles** modal with automatic TMDB/IMDb + anime episode fallback and manual search.
  - VLC-style non-blocking **Sync Subtitles (Voice / Text)** bar (*Heard Voice* / *Saw Subtitle*) for instant delay calibration.
- **Smooth Seeking & Previews**:
  - Debounced `+10s` / `-10s` seeking and debounced live seek-bar frame previews with disk-cached storyboard thumbnails.

---

## Project Structure

- `Video/` — Main Android application module (`com.lucent.player`)
- `MediaLib/` — Native media playback & metadata scraper library
- `FileCoreLibrary/` — Network filesystem & HTTP streaming layer (WebDAV, SMB, FTP, SFTP)
- `functions/` — Firebase Cloud Functions
- `scripts/` — Media ingestion & webhook utilities

---

## Building

1. Add your own `Video/google-services.json`, `local.properties` (with `sdk.dir`), and API keys (never commit secret files).
2. Build and install the debug APK:

```powershell
Video\gradlew.bat -p Video assembleNoamazonDebug
# or install directly to a connected device:
Video\gradlew.bat -p Video installNoamazonDebug
```

---

## License

Built upon Nova Video Player (Apache License 2.0).
