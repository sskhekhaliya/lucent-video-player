# Lucent Player Architecture & Enhancement Roadmap

This document outlines the architectural upgrades, schema reorganizations, ratings provider migration, and the Netflix-style multi-profile system for **Lucent Video Player**.

---

## 1. Ratings & Critic Score Engine (MDBList Migration & OMDb Removal)

### 1.1 Goal
Completely replace the legacy OMDb API with **MDBList API** to provide richer critic ratings (IMDb, Rotten Tomatoes Critics + Audience, Metacritic, Letterboxd, MyAnimeList) while maintaining an unmetered, zero-cost caching model.

### 1.2 Configuration & Security
* **MDBList API Key:** `38o068t84nl91sfy7rclr29tu`
* **Protection Strategy:** Stored in a secured class / `BuildConfig` constant; never logged or exposed in logcat or analytics.
* **Legacy Cleanup:** Remove OMDb API key (`85f6e041`), `omdbapi.com` URLs, and OMDb executor threads.

### 1.3 Endpoint & Query Strategy
* Primary query uses the **TMDB ID** directly (which Lucent already scraper-indexes for 100% of titles):
  ```http
  GET https://mdblist.com/api/?apikey={API_KEY}&tmdb={tmdbId}
  ```
* Fallback to IMDb ID if TMDB ID is unavailable:
  ```http
  GET https://mdblist.com/api/?apikey={API_KEY}&imdb={imdbId}
  ```

### 1.4 Extracted Ratings & UI Badges
MDBList returns a structured JSON `ratings` array:
* **IMDb:** `source: "imdb"` ➔ e.g. `IMDb 8.8` (plus vote counts if needed)
* **Rotten Tomatoes Critics:** `source: "tomatoes"` ➔ `🍅 85%` (Tomatometer)
* **Rotten Tomatoes Audience:** `source: "tomatoesaudience"` ➔ `🍿 96%` (Popcorn)
* **Metacritic:** `source: "metacritic"` ➔ `66 / 100`
* **Letterboxd:** `source: "letterboxd"` ➔ `4.3 ★`
* **MyAnimeList:** `source: "myanimelist"` ➔ `8.7 ★` (for Anime shows/movies)

### 1.5 Caching Strategy (Zero-Quota Burning)
* **L1 Memory Cache:** Concurrent map in memory for 0ms transitions.
* **L2 Persistent Disk Cache:** Saved in `SharedPreferences` / SQLite (`luc_ratings_{tmdbId}`).
* **Policy:** Each title is fetched **at most once**. Repeat views load 100% locally from disk with 0 network calls.

---

## 2. Ultra-Lightweight Firebase Architecture (Thin File Ledger & Zero Firestore Catalog)

### 2.1 The Problem
Previously, server indexing or client sync could push full synopsis paragraphs, long cast lists, and artwork arrays into Firestore `/catalog` and `/files` documents, bloating Firestore document size and exhausting the Firebase Spark free quota.

### 2.2 Complete Elimination of `/catalog` in Firestore
* **100% Direct-to-Device TMDb Hydration:** The Firestore `/catalog` collection has been completely removed from client read and write paths.
* **No Firestore Reads/Writes for Metadata:** Whenever a client indexes or discovers a file, it resolves details directly from the free TMDb API (`api.themoviedb.org`) and caches the data in local device SQLite (`ScraperStore.Movie` / `ScraperStore.Episode`) and L1 memory cache.
* **Zero Quota Overhead:** Running on 0 Firebase document reads/writes for media metadata (synopsis, cast, backdrop URLs, ratings).

### 2.3 The Thin Client Model
Firestore `/servers/{serverId}/files/{fileId}` is strictly a **file ledger & technical spec pointer**:

```json
{
  "fileId": "6924ff96f8c5b",
  "relativePath": "Movies/Inception (2010)/Inception.1080p.mkv",
  "displayName": "Inception",
  "title": "Inception",
  "movieOnlineId": 27205,
  "showOnlineId": null,
  "episodeSeason": null,
  "episodeNumber": null,
  "size": 3435973836,
  "durationMs": 8880000,
  "videoDefinition": 1080,
  "videoCodec": "HEVC",
  "audioCodec": "EAC3",
  "audioLanguages": ["en", "ja"],
  "subtitleTracksCount": 4,
  "createdAt": 1700000000,
  "updatedAt": 1700000000
}
```

* **No Redundant Bloat:** 0 synopsis paragraphs, 0 cast arrays, 0 backdrop image lists stored in Firestore.
* **Per-Profile Custom Posters:** User custom poster overrides are stored separately under `/users/{uid}/profiles/{activeProfileId}/custom_posters/{type}_{onlineId}` so individual user choices persist across devices without duplicating movie metadata.

---

## 3. Normalized Server Configuration

### 3.1 Top-Level Server Host & Connectivity
Instead of duplicating the base URL, host, port, protocol, and root path inside every member document, store server network details **once** at the top-level `/servers/{serverId}` document:

```text
/servers/{serverId}
{
  "name": "Family OTT",
  "host": "192.168.1.100" (or domain),
  "port": 5005,
  "protocol": "webdavs" (or webdav, http, https),
  "path": "/webdav/media",
  "ownerUid": "user_abc",
  "adminUids": ["user_abc"],
  "memberUids": ["user_abc", "user_xyz"],
  "createdAt": 1700000000
}
```

### 3.2 Dedicated Per-User Server Credentials
User credentials (username & password) are stored specifically for that authorized person, rather than replicating the server's network configuration for each user:
* Location: `/servers/{serverId}/credentials/{uid}` or encrypted under `/users/{uid}/server_credentials/{serverId}`.
* Benefits:
  * Updating a server's port or IP automatically updates for all members.
  * Individual members have their own distinct access credentials or tokens.

---

## 4. Netflix-Style Multi-Profile System ("Who is Watching?")

### 4.1 Post-Login Profile Selection Screen
Whenever a user logs into an account (or launches the app with a logged-in account and no active profile):
* Present a full-screen **"Who is watching?"** profile selector.
* Shows existing profiles with avatars, plus an **"Add Profile"** card.
* User can tap a profile to immediately enter the app as that person.

```text
       ┌────────────────────────────────────────────────────────┐
       │                   Who is watching?                     │
       │                                                        │
       │     ┌─────────┐      ┌─────────┐      ┌─────────┐      │
       │     │ (Avatar)│      │ (Avatar)│      │    +    │      │
       │     └─────────┘      └─────────┘      └─────────┘      │
       │        Dad              Sara          Add Profile      │
       └────────────────────────────────────────────────────────┘
```

### 4.2 Profile Creation
* **Name:** User enters profile name (e.g. "Dad", "Kids", "Guest").
* **Avatar Generation via DiceBear Big Smile:**
  * Uses the **DiceBear Big Smile** avatar library:
    `https://api.dicebear.com/9.x/big-smile/png?seed={name}&backgroundColor=b6e3f4,c0aede,d1d4f9,ffd5dc,ffdfbf`
  * Offers an instant preview with playful, clean, expressive avatars.
  * Allows re-rolling seeds or choosing from preset avatar seeds.

### 4.3 Profile Storage Schema in Firestore
```text
/users/{uid}/profiles/{profileId}
{
  "name": "Alex",
  "avatarSeed": "AlexBigSmile",
  "avatarUrl": "https://api.dicebear.com/9.x/big-smile/png?seed=AlexBigSmile",
  "isKids": false,
  "createdAt": 1700000000,
  "lastUsedAt": 1700000000
}
```

---

## 5. Per-Profile Watch State & Customizations

### 5.1 Watch History & Resume Points Per Profile
Watch history and bookmarks must **never bleed between profiles**.
* **Firestore Path:**
  ```text
  /users/{uid}/profiles/{profileId}/watch_history/{mediaKey}
  {
    "movieOnlineId": 550,
    "showOnlineId": 0,
    "season": 0,
    "episode": 0,
    "bookmark": 3482000,
    "duration": 8340000,
    "lastPlayed": 1700560000,
    "isWatched": false
  }
  ```
* When switching profiles in the app:
  * Local SQLite watch bookmarks switch to the active profile's data.
  * Home Screen "Currently Watching" rail updates specifically for that profile.

### 5.2 Cross-Device Custom Posters Sync Per User & Profile
When a user customizes a movie or TV show poster (via the poster chooser or artwork editor):
* **Save Location:**
  ```text
  /users/{uid}/profiles/{profileId}/custom_posters/{type}_{onlineId}
  {
    "type": "movie",
    "onlineId": 27205,
    "posterUrl": "/w780/inception_custom.jpg",
    "updatedAt": 1700560000
  }
  ```
* **Cross-Device Sync:**
  * When logging in on another phone, tablet, or Android TV, Lucent syncs `/users/{uid}/profiles/{profileId}/custom_posters`.
  * The custom poster is downloaded and applied into `LucentArtworkCache.setUserCustomPoster(...)`.
  * The user's personalized poster is visible across all their devices seamlessly!

---

## 6. Implementation Stages & Verification Checklist

1. [ ] **MDBList Integration:**
   - Integrate MDBList API in `LucentArtworkCache.java` with key `38o068t84nl91sfy7rclr29tu`.
   - Implement TMDB ID lookup, Rotten Tomatoes (🍅/🍿), Metacritic, Letterboxd, MyAnimeList parsing.
   - Delete all OMDb constants, URLs, and references.
2. [ ] **Thin Client Firebase Schema:**
   - Ensure `/servers/{serverId}/files` omits large text plots/descriptions and only stores ledger specs and media IDs.
3. [ ] **Normalized Server Network Schema:**
   - Update `FirebaseSyncManager.java` and server claims to store `host`, `port`, `protocol`, and `path` once at `/servers/{serverId}`.
   - Store user credentials under dedicated member entries.
4. [ ] **Multi-Profile System UI & DiceBear:**
   - Create Profile Selector Activity / Dialog (`LucentProfilePickerActivity`).
   - Implement DiceBear Big Smile avatar preview and generator.
   - Store profiles under `/users/{uid}/profiles/{profileId}`.
5. [ ] **Per-Profile Watch History & Custom Posters:**
   - Route `applyWatchStateToLocalDb` and `pushWatchStateToCloud` through active `profileId`.
   - Route `custom_posters` through active `profileId` and sync across devices.
6. [ ] **Device Verification:**
   - Build `arm64-v8a` debug APK.
   - Install on Nothing Phone (`0004534AM000391`).
   - Verify profile creation, avatar display, MDBList critic badges, and seamless custom poster sync.
