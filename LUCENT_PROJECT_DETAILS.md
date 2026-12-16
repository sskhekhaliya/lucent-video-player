# Lucent — Complete Project & Architecture Blueprint

This document is the complete technical, architectural, Firebase, and UI/UX reference for **Lucent** (`com.lucent.player`), designed as a direct blueprint for building the **Lucent Desktop** and **Lucent Web** applications with 100% parity with the Android app and cloud backend.

> **Assets Folder**: All brand logos, app icons, vector icons, and UI reference screenshots have been collected in [`assets/`](file:///d:/Projects/Lucent/assets/).

---

## 1. What Lucent Is

**Lucent** is a privacy-first, cloud-synchronized, OTT-grade media player and personal streaming platform. Originally built on top of the `com.archos.mediacenter.video` (`FileCoreLibrary` + `MediaLib`) native media engine, it has been re-architected into a modern cross-device ecosystem:

- **Storage-Agnostic Streaming**: Plays media from **WebDAV / WebDAVS, SMB / SMB2 / SMB3 (SMBJ), SFTP (SSHJ), FTP / FTPS, UPnP**, and local/USB storage without requiring a transcoding server like Plex or Jellyfin.
- **Real-Time Cloud Library Sync**: Uses a **3-Tier Firebase Firestore** architecture so newly uploaded files, renames, and deletions appear across all connected family devices in real time without manual rescans.
- **Multi-Profile ("Who is watching?")**: Netflix-style user profiles with DiceBear Big Smile avatars, Kids profile support, and isolated per-profile watch history.
- **OTT-Grade Metadata & Artwork**: Automatic TMDB, IMDb, TVDB, and MDBList (Rotten Tomatoes / IMDb / TMDb) enrichment with textless hero artwork, title logos, and dynamic color palette extraction.
- **True Incognito Mode**: Browser-like zero-footprint private sessions with an AMOLED Pure Black + Violet Aura theme, Ephemeral ("Burn on Exit") sources, and hidden Private Vault sources.
- **Zero-Password Family Sharing**: Server owners claim admin ownership via a `.lucent_claim` file proof challenge and invite family members with one-click auto-configuration and AES-256-GCM encrypted credentials.

---

## 2. How It Works (End-to-End Architecture)

### 2.1 High-Level Data Flow

```text
┌─────────────────────────────────────────────────────────────────────────────┐
│ 1. MEDIA INGESTION (Server / VPS / Local)                                  │
│    • Uploader / qBittorrent / Sonarr / Radarr / Rclone                      │
│    • Calls Webhook Receiver (scripts/webhook_receiver.py on port 10001)     │
│      OR CLI fallback (scripts/ingest_media.py)                              │
└──────────────────────────────────┬──────────────────────────────────────────┘
                                   │ Writes Tier 1 (/catalog) & Tier 2 (/servers)
                                   ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│ 2. FIREBASE BACKEND (Project: lucent-e0c06)                                 │
│    • Firestore: 3-Tier Catalog + Server Files + Encrypted User Servers      │
│    • Cloud Function (asia-south2): onServerFileCreated                      │
│      - Inherits showOnlineId for episodes if missing                        │
│      - Sends silent FCM push to /topics/server_{serverId}                   │
└──────────────────────────────────┬──────────────────────────────────────────┘
                                   │ Real-time Snapshot / FCM Data Push
                                   ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│ 3. CLIENT APPS (Android / Desktop / Web)                                    │
│    • Combines local_server_base_uri + file.relative_path -> Playback URI    │
│    • Decrypts server credentials locally via AES-256-GCM                    │
│    • Renders UI with progressive TMDB CDN artwork + Liquid Glass theme      │
│    • Syncs watch progress to /users/{uid}/profiles/{profileId}/watch_history│
└─────────────────────────────────────────────────────────────────────────────┘
```

### 2.2 Storage-Agnostic URI Resolution

Because different clients access the same server differently (e.g., `smb://192.168.1.100/Media` on LAN vs. `https://server.example.com/webdav/family_ott` over the internet or in a browser), Firestore **never** stores full absolute URLs for media files.

Instead, Tier 2 stores only `relative_path` (e.g. `/Shows/Sunflower (2021)/Season 01/Sunflower (2021) - S01E01.mp4`), and each client builds the playback URL dynamically:

```text
playback_uri = client_server_config.base_uri + file.relative_path
```

---

## 3. Firebase Connection & Cloud Schema

### 3.1 Firebase Project Configuration

From [`Video/google-services.json`](file:///d:/Projects/Lucent/Video/google-services.json):

| Key | Value |
|---|---|
| **Project ID** | `lucent-e0c06` |
| **Project Number** | `589049175585` |
| **Storage Bucket** | `lucent-e0c06.firebasestorage.app` |
| **Android Package** | `com.lucent.player` |
| **Cloud Functions Region** | `asia-south2` |

> **For Web & Desktop**: Create/register a Web App in the Firebase Console under project `lucent-e0c06` to get the `firebaseConfig` (`apiKey`, `authDomain`, `projectId`, `appId`, `messagingSenderId`), and enable Google Sign-In + Email/Password providers in Firebase Auth.

### 3.2 Authentication Flow

1. **Primary User Auth**: Google Sign-In or Email/Password via Firebase Auth.
2. **Service Fallback (`service@example.com`)**: Used on Android (`FirebaseSyncManager.java`) for unauthenticated Tier 1 `/catalog` reads. For Web/Desktop, require user sign-in before accessing user servers, profiles, and watch history.
3. **Auth State Lifecycle**:
   - On **Sign In**: Fetch user's configured servers (`/users/{uid}/servers`), fetch profiles (`/users/{uid}/profiles`), attach real-time listeners to each server's `/files` sub-collection, and start syncing `watch_history` for the active profile.
   - On **Sign Out**: Detach all Firestore listeners, stop sync, and wipe invited/shared server configurations from local storage.

### 3.3 Firestore 3-Tier (+ Invitations) Data Model

#### Tier 1: Global Catalog (`/catalog/{docId}`)
Shared TMDB metadata keyed by type and TMDB ID so metadata is fetched once and reused by all users:
- **Movies**: `/catalog/movie_{m_online_id}`
  - Fields: `m_online_id`, `m_imdb_id`, `m_name`, `m_year`, `m_release_date`, `m_rating`, `m_plot`, `m_content_rating`, `original_language`, `title_language`, `m_coll_id`, `m_actors`, `m_directors`, `m_writers`, `m_genres`, `m_studios`, `po_large_url`, `bd_large_url`, `last_updated`.
- **TV Shows**: `/catalog/tv_{s_online_id}`
  - Fields: `s_online_id`, `s_imdb_id`, `s_name`, `s_premiered`, `s_rating`, `s_plot`, `s_content_rating`, `original_language`, `season_count`, `s_actors`, `s_directors`, `s_genres`, `s_studios`, `po_large_url`, `bd_large_url`, `seasons` (nested map by season number containing `episodes[]` with `e_season`, `e_episode`, `e_name`, `e_aired`, `e_rating`, `e_plot`, `e_online_id`, `e_imdb_id`, `e_picture_url`), `last_updated`.

#### Tier 2: Shared Server Library (`/servers/{serverId}/files/{fileId}`)
Sub-collection architecture scaling past Firestore's 1 MB document limit:
- **Server Root**: `/servers/{serverId}` (stores server metadata, owner/admin UID/email, claim status).
- **Files Sub-collection**: `/servers/{serverId}/files/{fileId}`
  - Fields: `file_id`, `type` (`"movie"`, `"episode"`, or `"show"` for `show_{showOnlineId}` summary stubs), `m_online_id`, `s_online_id` / `showOnlineId`, `e_season` / `episodeSeason`, `e_episode` / `episodeNumber`, `relative_path` / `relativePath`, `_display_name`, `_size`, `duration`, `width`, `height`, `Archos_videoDefinition` (`0`=SD, `1`=720p, `2`=1080p, `3`=4K), `Archos_videoStereo`, `Archos_videoFourCCCodec` (`h264`, `hevc`, `av01`), `Archos_audioWaveCodec` (`aac`, `eac3`, `truehd`, `dts`), `Archos_numberOfChannels`, `Archos_numberOfSubtitleTracks`, `subtitle_count_ext`, `date_added` / `createdAt`, `updated_at`.
- **Composite Indexes** ([`firestore.indexes.json`](file:///d:/Projects/Lucent/firestore.indexes.json)):
  - `files`: `(type ASC, createdAt DESC)`
  - `files`: `(showOnlineId ASC, episodeSeason ASC, episodeNumber ASC)`

#### Tier 3: User Personal State (`/users/{uid}/...`)
- **User Root**: `/users/{uid}`
- **User Configured Servers**: `/users/{uid}/servers/{serverId}`
  - Stores protocol (`webdav`, `webdavs`, `smb`, `sftp`, `ftp`, `ftps`), host, port, base path, username, and **encrypted password/token** (see Section 3.4).
- **User Profiles**: `/users/{uid}/profiles/{profileId}`
  - Fields: `id`, `name`, `avatarSeed`, `avatarUrl` (`https://api.dicebear.com/9.x/big-smile/png?seed={seed}`), `isKids` (boolean), `createdAt` (epoch ms).
- **Profile Watch History**: `/users/{uid}/profiles/{profileId}/watch_history/{fileId}`
  - Fields: `bookmark` (resume position in ms; `-2` = fully watched), `duration` (total runtime in ms), `Archos_lastTimePlayed` (epoch seconds/ms), `Archos_traktSeen`, `Archos_traktLibrary`.
- **User Invitations**: `/users/{uid}/invitations/{inviteId}`

#### Tier 4: Global Invitations (`/invitations/{inviteId}`)
Used for cross-user family sharing invites; accepting an invite copies the server connection config (with encrypted viewer credentials) into `/users/{uid}/servers/{serverId}`.

### 3.4 Cross-Platform Credential Encryption (`CloudCredentialCipher`)

Implemented in [`CloudCredentialCipher.java`](file:///d:/Projects/Lucent/Video/src/main/java/com/archos/mediacenter/video/sync/CloudCredentialCipher.java) and explicitly designed to be 100% compatible with the Web Crypto API (`SubtleCrypto`) and Node/Desktop `crypto`:

- **Payload Format**: `enc:gcm:<iv_base64>:<ciphertext_base64>`
- **Algorithm**: `AES-256-GCM` (`NoPadding`), 12-byte random IV, 128-bit authentication tag.
- **Key Derivation**: `SHA-256("Lucent-Media-Vault-Key-2026-e0c06-CrossPlatform")` (32-byte AES-256 key).

**Web / TypeScript Reference Implementation**:
```ts
const VAULT_SEED = "Lucent-Media-Vault-Key-2026-e0c06-CrossPlatform";

async function getVaultKey(): Promise<CryptoKey> {
  const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(VAULT_SEED));
  return crypto.subtle.importKey("raw", hash, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
}

export async function decryptCredential(payload: string): Promise<string> {
  if (!payload || !payload.startsWith("enc:gcm:")) return payload || "";
  const [, , ivB64, cipherB64] = payload.split(":");
  const iv = Uint8Array.from(atob(ivB64), (c) => c.charCodeAt(0));
  const data = Uint8Array.from(atob(cipherB64), (c) => c.charCodeAt(0));
  const key = await getVaultKey();
  const plain = await crypto.subtle.decrypt({ name: "AES-GCM", iv, tagLength: 128 }, key, data);
  return new TextDecoder().decode(plain);
}
```

### 3.5 Cloud Functions & FCM Push Sync

Defined in [`functions/index.js`](file:///d:/Projects/Lucent/functions/index.js) (Node 22, `firebase-functions` v6, `firebase-admin` v12):
- **`onServerFileCreated`**: Triggers on `servers/{serverId}/files/{fileId}` creation in `asia-south2`.
  - Skips `type === "show"` summary stubs.
  - For episodes missing `showOnlineId`, matches `relativePath` prefix against existing `type === "show"` documents on the same server and updates `showOnlineId`.
  - Sends a silent FCM data message `{ type: "sync_catalog", serverId, fileId }` to `/topics/server_{serverId}`.
- **Web & Desktop Sync**: Instead of relying on Android FCM background services, Web & Desktop should attach Firestore `onSnapshot` listeners directly to `/servers/{serverId}/files` (ordered/filtered by `updated_at` or `createdAt`) for instant (<1–2s) live updates.

### 3.6 Security Rules Summary

From [`firestore.rules`](file:///d:/Projects/Lucent/firestore.rules):
- `/servers/{serverId}` & `/servers/{serverId}/**`: `read, write` if `request.auth != null`.
- `/users/{userId}` & `/users/{userId}/**`: `read` if `request.auth != null`; `write` only if `request.auth.uid == userId` (except `/users/{userId}/invitations/{inviteId}` which allows `read, write` for any authenticated user to deliver invites).
- `/invitations/{inviteId}`: `read, write` if `request.auth != null`.

---

## 4. UI Design System, Themes & Components

### 4.1 Color Tokens & 3-Theme System

Extracted from [`Video/res/values/styles.xml`](file:///d:/Projects/Lucent/Video/res/values/styles.xml) and [`Video/res/values/colors.xml`](file:///d:/Projects/Lucent/Video/res/values/colors.xml):

| Token | Dark Theme (Default) | Light Theme | Incognito Mode (AMOLED) |
|---|---|---|---|
| **Window / App Background** | `#0B0C10` | `#F4F6F9` (Splash `#F4F5F7`) | `#000000` (Pure Pitch Black) |
| **Card / Sheet Surface** | `#16181F` | `#FFFFFF` | `#16181F` |
| **Primary / Brand Accent** | `#7C5CFC` (Luminous Violet) | `#6366F1` (Electric Indigo) | `#A855F7` / `#7C5CFC` |
| **Secondary / Highlight Accent** | `#7C5CFC` | `#6366F1` | `#C084FC` |
| **Text Primary** | `#FFFFFF` | `#111318` | `#FFFFFF` |
| **Text Secondary** | `#8E929B` | `#5A6070` | `#A1A1AA` |
| **Divider / Hairline** | `rgba(255, 255, 255, 0.11)` | `rgba(17, 19, 24, 0.08)` | `rgba(255, 255, 255, 0.11)` |
| **Incognito Capsule Fill** | — | — | `#451C0A38` (translucent deep violet) |
| **Incognito Capsule Border** | — | — | `#B37C5CFC` (1.2px/dp glowing violet) |

### 4.2 Liquid Glass Optical Refraction (`COMPONENT_LIQUID_GLASS`)

From [`COMPONENT_LIQUID_GLASS.md`](file:///d:/Projects/Lucent/documentation/COMPONENT_LIQUID_GLASS.md) and [`glass_floating_dock.xml`](file:///d:/Projects/Lucent/Video/res/layout/glass_floating_dock.xml):

Lucent's signature floating dock, header pills, and HUD capsules use physics-inspired optical glass rather than flat frosted blur:
- **Glass Body Opacity**: `0.12` (12% translucent body with subtle top-down skylight gradient)
- **Directional Specular Rim**: `0.60` opacity pure white highlight angled at ~115° from top-left
- **Inner Refraction Lip**: Dark absorption edge at top rim + secondary internal reflection along bottom lip
- **Blur / Diffusion**: `1.2` diffusion factor (backdrop blur)
- **Prismatic Dispersion Sheen**: Faint `#7C5CFC` violet chromatic dispersion along bottom curvature
- **Pill Corner Radius**: `999px` (full pill), border width `1.2px`

**CSS Equivalent for Web & Desktop**:
```css
.lucent-liquid-glass {
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.16) 0%, rgba(255, 255, 255, 0.08) 100%);
  backdrop-filter: blur(20px) saturate(160%);
  -webkit-backdrop-filter: blur(20px) saturate(160%);
  border: 1.2px solid rgba(255, 255, 255, 0.35);
  border-radius: 999px;
  box-shadow:
    inset 0 1px 0 rgba(255, 255, 255, 0.55),
    inset 0 -1.5px 4px rgba(124, 92, 252, 0.25),
    0 12px 32px rgba(0, 0, 0, 0.35);
}
```

### 4.3 Dynamic Genre & Artwork Palette Extraction

From [`LucentGenreThemeHelper.java`](file:///d:/Projects/Lucent/Video/src/main/java/com/archos/mediacenter/video/browser/LucentGenreThemeHelper.java):
- Extracts `darkVibrant`, `vibrant`, and `lightVibrant` (falling back to `darkMuted` / `dominant`) from movie/show artwork.
- Renders horizontal 3-stop gradients at ~45–50% opacity (`0x80...`, `0x75...`, `0x80...`) over backdrop images so text and cards feel naturally tinted by the media.

### 4.4 Core Screens & Navigation Layout

Reference screenshots are available in [`assets/ui-references/`](file:///d:/Projects/Lucent/assets/ui-references/).

1. **Profile Picker ("Who is watching?")**
   - Displays user profiles with circular **DiceBear Big Smile** avatars (`https://api.dicebear.com/9.x/big-smile/png?seed={seed}`).
   - Curated default seeds: `Felix`, `Luna`, `Jack`, `Aneka`, `Buster`, `Milo`, `Oliver`, `Leo`, `Sasha`, `Jasper`, `Coco`, `Sam`, `Bella`, `Daisy`, `Max`, `Zoe`, `Ruby`, `Shadow`, `Rocky`, `Oscar`.
   - Supports creating/editing profiles and toggling `isKids`.

2. **Home Screen (`LucentHomeFragment`)**
   - **Home Top Header Bar** (`top_floating_bar`): Sticky translucent glass bar over a top-down protective status bar scrim (`#99000000` to `#00000000`).
     - Left: **Files Pill** (`[ Icon | Files ]`) opening the Files & Sources browser.
     - Right: **HUD Capsule** (`[ Search | More ]`) where `More` opens Rescan & Incognito Mode toggle. In Incognito Mode, the 3-dots icon morphs into the Incognito hat & glasses glowing in `#7C5CFC` inside a violet aura capsule.
   - **Hero Carousel**: Full-bleed banner of up to **8** featured Movies & TV Shows selected via a **6-tier Priority Ladder** (`LucentTrendingManager`):
     1. TMDB Trending Today (`/trending/movie/day`, `/trending/tv/day`) matched against user's library
     2. TMDB Trending Weekly (`/trending/movie/week`, `/trending/tv/week`)
     3. Popular on Streaming (`/discover/movie`, `/tv/popular`)
     4. Top Rated in Library
     5. Recently Added
     6. All Media fallback
     - Auto-scrolls every **8 seconds**, infinite loop, dot indicators, textless backdrop + title logo (`LucentArtworkCache`).
   - **Content Rows (`LucentWidgetManager`)**:
     - **Resume / In-Progress**: Movies & next unwatched episodes with progress bar (`bookmark / duration`).
     - **Recently Added**: Smart-filtered to exclude already-started items (`lastTimePlayed > 0`) and deduplicated by series so new seasons don't flood the row.
     - **Custom & Filtered Widgets**: `Movies`, `TV Shows`, `Anime` (preset: `mediaType = "tv"`, `countries = ["JP"]`, `genres = ["Animation"]`, `matchAllGenres = true`), `Genres`, `Top Rated`, `Unwatched`, `All Files`, plus user-created custom filter widgets.
   - **Floating Navigation Dock**: Centered bottom Liquid Glass pill (`56dp` height) with tabs for **Home/Play**, **Search**, **Files**, and **Settings/Profile Hub**.

3. **Movie & Series Detail Pages**
   - Full-bleed backdrop with gradient fade into theme background (`#0B0C10` / `#F4F6F9` / `#000000`).
   - Title logo (or styled title), year, runtime, content rating pill (`PG-13`, `U/A 16+`), resolution/codec badges (`4K`, `HEVC`, `AAC 5.1`), **Play / Resume** primary pill button, Favorite toggle, and Download/Artwork Chooser actions.
   - **Critic Ratings**: IMDb, TMDb, and Rotten Tomatoes % (fetched via MDBList API with daily quota guardrail & caching).
   - **Series View**: Season tabs + horizontal/grid episode cards with episode still (`e_picture_url`), duration badge, watch progress bar, and synopsis.
   - **Cast & Crew**: Horizontal avatar strip (`LucentCastMember`).

4. **Video Player**
   - Full-screen playback with translucent HUD capsules (`LucentPlayerPill`, `LucentPlayerStepButton`), scrub preview card, **Playback Queue Drawer**, **Player Settings Drawer** (aspect ratio, playback speed, audio/subtitle track selection, audio delay), and **Subtitle Styling Panel** (size, color, background opacity, edge style).

5. **Files, Network Sources & Incognito Vault**
   - Lists local/USB storage + configured network servers (`WebDAV`, `WebDAVS`, `SMB`, `SFTP`, `FTP`, `FTPS`).
   - When **Incognito Mode** is active:
     - **Ephemeral ("Burn on Exit")** `[DEFAULT]`: Kept in memory only; completely purged on exit.
     - **Private Vault**: Encrypted/persisted on disk, strictly hidden whenever Incognito Mode is OFF.

---

## 5. TMDB & Artwork Resolution Rules

From [`LucentArtworkCache.java`](file:///d:/Projects/Lucent/Video/src/main/java/com/archos/mediacenter/video/utils/LucentArtworkCache.java) and [`LucentMedia.java`](file:///d:/Projects/Lucent/Video/src/main/java/com/lucent/data/model/LucentMedia.java):
- **Base URL**: `https://image.tmdb.org/t/p/`
- **Compact Storage**: Store relative TMDB paths (e.g. `/oYuLEt3zVCKq57qu2F8dT7NIa6f.jpg`) and resolve dynamically per UI slot:
  - Posters / Thumbnails: `w500` (or `w342` for dense grids)
  - Backdrops / Hero Carousel: `original` or `w1280`
  - Title Logos: `w500`
- **Local / Custom Media**: Keep `file://`, `content://`, or non-TMDB URLs intact.

---

## 6. Recommended Stack for Desktop & Web Apps

### 6.1 Shared Core (TypeScript)
You can share 100% of the business logic between Web and Desktop:
- **Firebase SDK (`firebase/app`, `firebase/auth`, `firebase/firestore`)**: Connects to `lucent-e0c06`, manages Auth, listens to `/servers/{id}/files`, `/catalog/*`, and `/users/{uid}/profiles/{profileId}/watch_history/*`.
- **Credential Vault**: `SubtleCrypto` AES-256-GCM implementation matching `CloudCredentialCipher`.
- **Hero & Widget Engine**: Port `LucentTrendingManager` (6-tier priority ladder) and `LucentWidgetManager` (filter specs + smart Recently Added deduplication).
- **Theme Tokens**: CSS variables for `dark`, `light`, and `incognito` + `.lucent-liquid-glass` utility classes.

### 6.2 Web App (React / Next.js / Vite)
- **Playback**: HTML5 `<video>` + `hls.js` / `mpegts.js` for WebDAV/HTTPS streams (Note: browsers cannot speak raw SMB/SFTP directly; stream via WebDAVS/HTTPS or a lightweight local/VPS HTTP proxy).
- **Navigation**: Responsive layout supporting both desktop widescreen sidebar/top-bar and tablet/mobile floating Liquid Glass dock.

### 6.3 Desktop App (Electron or Tauri)
- **Playback**: Embed **`libmpv`** (via `mpv.js` / Tauri sidecar / IPC) or **`VLC`/`FFmpeg`** so the desktop app has the same universal codec support (`HEVC`, `AV1`, `MKV`, `EAC3`, `TrueHD`, `DTS`, ASS/SSA subtitles) as Android.
- **Direct Protocol Support**: Desktop backend (Node.js in Electron or Rust in Tauri) can connect directly to **SMB2/3, SFTP, FTP, and WebDAV** on the user's LAN and stream to `libmpv` locally with zero transcoding.

---

## 7. Repository & Assets Map

| Path | Purpose |
|---|---|
| [`assets/logos/`](file:///d:/Projects/Lucent/assets/logos/) | App icons, splash logo, isolated Lucent logo, glass play icon |
| [`assets/icons/`](file:///d:/Projects/Lucent/assets/icons/) | Vector icons (`cloud`, `mic`, `sidebar`, `incognito`, `google`, `imdb`, `tvdb`) |
| [`assets/ui-references/`](file:///d:/Projects/Lucent/assets/ui-references/) | Dark/Light Home, Movie, Series, and Player UI screenshots |
| [`documentation/`](file:///d:/Projects/Lucent/documentation/) | Detailed Android architecture notes & JSON schemas |
| [`functions/index.js`](file:///d:/Projects/Lucent/functions/index.js) | Firebase Cloud Functions (`onServerFileCreated`) |
| [`firestore.rules`](file:///d:/Projects/Lucent/firestore.rules) | Firestore security rules |
| [`firestore.indexes.json`](file:///d:/Projects/Lucent/firestore.indexes.json) | Firestore composite indexes |
| [`scripts/webhook_receiver.py`](file:///d:/Projects/Lucent/scripts/webhook_receiver.py) | Server-side media ingestion webhook |
