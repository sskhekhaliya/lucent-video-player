# Real-Time Sync & Metadata Architecture Plan

## 1. Executive Summary & Core Concept

This document defines the complete architectural specification for **real-time synchronization**, **TMDB metadata resolution**, and **cross-platform playback tracking** for the Lucent video platform.

### The Core Problem Solved
Traditional media players (like Infuse, VidHub, and Nova) rely on passive storage protocols (WebDAV, SMB, SFTP, FTP). None of these protocols possess native push capabilities, forcing clients to perform slow, full-directory rescans to detect renames or additions.

By adopting a **Storage-Agnostic 3-Tier Hierarchy** mapped directly to the **Lucent Media Center SQLite Schema (`com.archos.mediacenter.video`)**, Lucent achieves:
1. **Multi-Protocol Storage Support**: Works seamlessly across **WebDAV, WebDAVS, SMB, SMBJ (SMB 2/3), SFTP, SSHJ, FTP, and FTPS**.
2. **Zero Admin Credential Exposure in App**: The app NEVER holds or stores master admin passwords. Users connect using normal Streamer/Viewer credentials, and claim Admin ownership via **Ownership Proof Challenge (`.lucent_claim`)**.
3. **1:1 Alignment with Lucent Native Database**: Maps directly to Lucent's internal SQLite entities (`movie`, `show`, `episode`, `movie_collection`, and `files`) and `video` unified view.
4. **Reactive UI via `ContentResolver`**: Sync writes go through Lucent's `VideoProvider` / `ContentResolver`, triggering `VideoStore.ALL_CONTENT_URI` notifications for instant, flicker-free UI updates.
5. **Progressive Artwork Hydration**: Renders remote TMDB CDN URLs immediately (`Picasso` / `LucentArtworkCache`) while caching locally in background.
6. **In-App Admin Member Management**: Once verified as Admin, you can invite family members directly from the Lucent UI.
7. **One-Click Auto-Configuration**: When a family member accepts an invite, the app automatically configures the storage type, host, port, path, and viewer credentials into secure local storage—**no manual server typing required**.
8. **Instant Real-Time Auto-Sync**: When you upload a file, it appears instantly on every connected family member's screen without anyone ever clicking "Refresh".
9. **Completely Private User Profiles**: Individual watch progress, bookmarks, and favorites remain isolated under each user's private Google account.

---

## 2. Lucent Schema to Firebase 3-Tier Mapping

The client uses the `com.archos.mediacenter.video` relational SQLite schema (with tables `movie`, `show`, `episode`, `movie_collection`, `files`, and junction tables `plays_movie`, `films_movie`, `belongs_movie`, `produces_movie`).

Here is how each field maps cleanly into our 3-Tier Firebase Cloud architecture:

```
┌──────────────────────────────────────────────────────────────────────────────────┐
│ Tier 1: Global Catalog (/catalog/{tmdb_id})                                      │
│ Stores pure TMDB data matching Lucent scraper entities:                          │
│ • Movie: m_name, m_year, m_plot, m_rating, m_imdb_id, m_actors, m_directors, etc.│
│ • Show: s_name, s_premiered, s_plot, s_rating, s_imdb_id, s_genres, etc.         │
│ • Episode: e_name, e_season, e_episode, e_plot, e_rating, e_picture, etc.       │
│ • Collection: m_coll_name, m_coll_description, m_coll_po_large_url, etc.        │
└────────────────────────────────────────┬─────────────────────────────────────────┘
                                         │ Joined by m_online_id / s_online_id
                                         ▼
┌──────────────────────────────────────────────────────────────────────────────────┐
│ Tier 2: Shared Server Library (/servers/{server_id}/files/{file_id})             │
│ Sub-collection architecture scaling to 100,000+ items without 1 MB limits.       │
│ Stores physical file metadata matching Lucent 'files' entity:                   │
│ • relative_path (Combined with local server_base_uri to build files._data)       │
│ • _display_name (filename)                                                       │
│ • _size, width, height                                                           │
│ • Archos_videoDefinition (0=SD, 1=720p, 2=1080p, 3=4K)                          │
│ • Archos_videoFourCCCodec (h264, hevc, av01)                                     │
│ • Archos_audioWaveCodec (aac, eac3, truehd, dts)                                 │
│ • Archos_numberOfChannels (2, 6, 8), Archos_numberOfSubtitleTracks               │
└────────────────────────────────────────┬─────────────────────────────────────────┘
                                         │ Joined by file_id
                                         ▼
┌──────────────────────────────────────────────────────────────────────────────────┐
│ Tier 3: User Personal State (/users/{uid}/watch_history/{file_id})               │
│ Stores user playback state matching Lucent watch attributes:                    │
│ • bookmark (Resume position in ms; -2 = fully watched)                           │
│ • duration (Total runtime in ms)                                                 │
│ • Archos_lastTimePlayed (Timestamp when last played)                             │
│ • Archos_traktSeen, Archos_traktLibrary                                          │
└──────────────────────────────────────────────────────────────────────────────────┘
```

---

## 3. Tier 1: Global Catalog Document Specifications

### 3.1. Movie Document (`/catalog/movie_{m_online_id}`)
```json
{
  "m_online_id": 27205,
  "m_imdb_id": "tt1375666",
  "m_name": "Inception",
  "m_year": 2010,
  "m_release_date": 1279152000,
  "m_rating": 8.4,
  "m_plot": "Cobb, a skilled thief...",
  "m_content_rating": "PG-13",
  "original_language": "en",
  "title_language": "en",
  "m_coll_id": null,
  "m_actors": "Leonardo DiCaprio, Joseph Gordon-Levitt, Elliot Page, Tom Hardy",
  "m_directors": "Christopher Nolan",
  "m_writers": "Christopher Nolan",
  "m_genres": "Action, Science Fiction, Adventure",
  "m_studios": "Syncopy, Warner Bros. Pictures",
  "po_large_url": "https://image.tmdb.org/t/p/original/oYuLEt3zVCKq57qu2F8dT7NIa6f.jpg",
  "bd_large_url": "https://image.tmdb.org/t/p/original/8ZTVqvKDQ8emSGUEMjsS4yHAwrp.jpg",
  "last_updated": 1731853800
}
```

### 3.2. TV Show Document (`/catalog/tv_{s_online_id}`)
```json
{
  "s_online_id": 125867,
  "s_imdb_id": "tt14620022",
  "s_name": "Sunflower",
  "s_premiered": 2021,
  "s_rating": 7.4,
  "s_plot": "A quirky murder mystery centered in a residential society...",
  "s_content_rating": "TV-MA",
  "original_language": "hi",
  "season_count": 2,
  "s_actors": "Sunil Grover, Ranvir Shorey, Girish Kulkarni, Ashish Vidyarthi",
  "s_directors": "Vikas Bahl, Rahul Sengupta",
  "s_genres": "Comedy, Crime",
  "s_studios": "ZEE5, Reliance Entertainment",
  "po_large_url": "https://image.tmdb.org/t/p/original/sunflower_poster.jpg",
  "bd_large_url": "https://image.tmdb.org/t/p/original/sunflower_bd.jpg",
  "seasons": {
    "1": {
      "season_number": 1,
      "episodes": [
        {
          "e_season": 1,
          "e_episode": 1,
          "e_name": "The Murder",
          "e_aired": 1623369600,
          "e_rating": 7.8,
          "e_plot": "A murder takes place in Sunflower society...",
          "e_online_id": 2981121,
          "e_imdb_id": "tt14621100",
          "e_picture_url": "https://image.tmdb.org/t/p/original/sunflower_s1e1.jpg"
        }
      ]
    }
  },
  "last_updated": 1731853800
}
```

---

## 4. Tier 2: Sub-Collection Architecture (`/servers/{server_id}/files/{file_id}`)

To bypass the Firestore 1 MB document limit and 20,000 field limit, Tier 2 uses a **Sub-Collection (`files`)**:
$$\texttt{/servers/\{server\_id\}/files/\{file\_id\}}$$

```json
// Document: /servers/srv_family_vault_01/files/file_sunflower_s01e01
{
  "file_id": "file_sunflower_s01e01",
  "m_online_id": null,
  "s_online_id": 125867,
  "e_season": 1,
  "e_episode": 1,
  "relative_path": "/Shows/Sunflower (2021)/Season 01/Sunflower (2021) - S01E01 [1080p WEB-DL x264 HIN ESubs].mp4",
  "_display_name": "Sunflower (2021) - S01E01 [1080p WEB-DL x264 HIN ESubs].mp4",
  "_size": 1845493820,
  "duration": 2520000,
  "width": 1920,
  "height": 1080,
  "Archos_videoDefinition": 2,
  "Archos_videoStereo": 0,
  "Archos_videoFourCCCodec": "h264",
  "Archos_audioWaveCodec": "aac",
  "Archos_numberOfChannels": 6,
  "Archos_numberOfSubtitleTracks": 1,
  "subtitle_count_ext": 0,
  "date_added": 1731862500,
  "updated_at": 1731862500
}
```

### Relative Path $\rightarrow$ Client-Specific `files._data` Construction:
When a client syncs the file into its local SQLite database:
$$\text{files.\_data} = \text{local\_client\_storage\_config.base\_uri} + \text{item.relative\_path}$$
- LAN Client: `smb://192.168.1.100/Media` + `/Shows/Sunflower (2021)/...`
- Remote Client: `http://your-server.example.com:10000/webdav/family_ott` + `/Shows/Sunflower (2021)/...`

---

## 5. Tier 3: User Personal State (`/users/{uid}/watch_history/{file_id}`)

```json
{
  "bookmark": 1425000,
  "duration": 2520000,
  "Archos_lastTimePlayed": 1731862500,
  "Archos_traktSeen": 0,
  "Archos_traktLibrary": 1
}
```

---

## 6. Zero-Password Admin Verification (Streamer Read + File Proof Challenge)

1. **Step 1:** User connects server in Lucent using streamer/viewer credentials (e.g. `family:FamilyPass123`).
2. **Step 2:** User taps **"Claim Server as Admin"**. App displays challenge token `LC-8921`.
3. **Step 3:** Owner creates file `.lucent_claim` on server root containing `LC-8921`.
4. **Step 4:** App reads `.lucent_claim` via streamer credentials:
   - Matches `LC-8921` $\rightarrow$ Promotes user's Google email to **Admin** in Firebase!
   - Zero master password exposure.

---

## 7. Client Reactive Integration via `ContentResolver` & Progressive Artwork

### 7.1. Database Insertion Path (`ContentResolver` & Reactive UI)
Instead of executing raw SQLite queries directly, the sync worker executes batch operations through Lucent's `VideoProvider` / `ContentResolver`:
```java
// Batch insert into ContentProvider
ArrayList<ContentProviderOperation> ops = new ArrayList<>();
// ... populate ops for files, movie, show, episode ...
context.getContentResolver().applyBatch(VideoStore.AUTHORITY, ops);

// Notify observers to trigger instant UI refresh across LucentHomeFragment
context.getContentResolver().notifyChange(VideoStore.ALL_CONTENT_URI, null);
```

### 7.2. Progressive Artwork Hydration
1. **Immediate Rendering:** Store remote TMDB URLs (`po_large_url`, `bd_large_url`) in the database.
2. `Picasso` / `LucentArtworkCache` immediately streams and displays images from TMDB's CDN.
3. A background worker caches images locally into disk storage and updates `po_large_file` / `bd_large_file` in SQLite without blocking the UI.

### 7.3. Hybrid Storage Mode (Cloud + Local Offline)
- **Local Storage (USB / Downloads):** Uses Lucent's native `AutoScrapeService`.
- **Cloud/Shared Servers:** Uses the real-time Firebase Snapshot Listener. Both seamlessly merge into the unified `video` SQL View!

---

## 8. Ingestion Engine (Hybrid Approach)

1. **Primary Ingestion (Webhook / Server-Side):**
   Full guide and systemd setup detailed in [[MEDIA_AUTOMATION_AND_WEBHOOKS]].
   When the uploader script (e.g. Telegram Service / Rclone / qBittorrent / Sonarr) finishes an upload, deletion, or rename, it hits the webhook:
   ```bash
   curl -X POST "http://localhost:10001/webhook" \
        -H "Content-Type: application/json" \
        -H "X-Lucent-Key: lucent-family-cloud-secret" \
        -d '{
          "event": "upload",
          "path": "/Shows/Sunflower (2021)/Season 01/Sunflower (2021) - S01E02.mp4"
        }'
   ```
2. **Fallback Ingestion (Admin CLI / Client On-Demand):**
   If an upload happens without a webhook, `scripts/ingest_media.py sync-from-device` or `scripts/ingest_media.py add-movie` scans the library, hits TMDB, and populates `/catalog` and `/servers/{server_id}/files/` automatically.

---

## 9. Implementation Checklist

- [x] **Firestore Sub-Collection Structure:**
  - [x] Implement Tier 1 as `/catalog/{type}_{id}`.
  - [x] Implement Tier 2 as `/servers/{server_id}/files/{file_id}`.
  - [x] Implement Tier 3 as `/users/{uid}/watch_history/{file_id}`.
- [x] **ContentResolver & Reactive UI:**
  - [x] Write `FirebaseSyncManager` to batch-insert via ContentResolver.
  - [x] Call `notifyChange(VideoStore.ALL_CONTENT_URI, null)` to trigger live UI recomposition.
  - [x] Handle real-time `REMOVED` events to purge records and refresh UI immediately.
- [x] **Automated Webhooks & Ingestion Service:**
  - [x] Standalone `scripts/webhook_receiver.py` (zero external dependencies).
  - [x] Systemd service `scripts/lucent-webhook.service` for Linux VPS/servers.
  - [x] Comprehensive documentation in [[MEDIA_AUTOMATION_AND_WEBHOOKS]].
- [ ] **Admin Claim & In-App Member Management:**
  - [ ] Implement `.lucent_claim` challenge flow.
  - [ ] Build in-app "Invite Family" UI.
