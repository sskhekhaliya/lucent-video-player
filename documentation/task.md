
# Task: Implement Universal 1-Command Server Claiming & Real-Time Auto-Sync in Lucent

### Objective
Deprecate the legacy `.lucent_claim` file upload and manual "Rescan Library" requirements. Replace them with a modern, zero-configuration Server Agent architecture:
1. The user claims their server using a secure Server Token generated in the Lucent App.
2. The user runs a single 1-line command on their server (Linux, Docker, Windows, or NAS).
3. The server agent continuously detects storage changes every 30–60 seconds and syncs them to the cloud.
4. The cloud engine automatically fetches TMDB metadata and updates Firebase Firestore, reactively rendering new movies/episodes across all server members' devices in real time.

---

### Component 1: Lucent App (Client UI / Frontend)

1. **Remove / Deprecate `.lucent_claim` Flow:**
   - Remove any prompts or instructions requiring users to create or upload a `.lucent_claim` file to their WebDAV or storage root.

2. **New "Add / Claim Server" Screen (Under Settings -> My Servers):**
   - Provide a button: **"Connect New Server"**.
   - When clicked, generate a unique `server_id` and cryptographically random `server_token` (e.g. `luc_tok_XXXXXXXXXXXXXXXX`).
   - Display a clean setup modal showing:
     - A copyable **1-Line Linux / VPS Command**:
       ```bash
       curl -fsSL https://get.lucent.tv | bash -s -- --token "luc_tok_XXXXXXXXXXXXXXXX" --path "/path/to/media"
       ```
     - A copyable **Docker Run Snippet**:
       ```bash
       docker run -d --name lucent-agent --restart unless-stopped \
         -e TOKEN="luc_tok_XXXXXXXXXXXXXXXX" \
         -e STORAGE_PATH="/media" \
         -v /path/to/media:/media ghcr.io/lucent/agent:latest
       ```
     - A toggle or tab for **WebDAV Mode**:
       ```bash
       docker run -d --name lucent-agent --restart unless-stopped \
         -e TOKEN="luc_tok_XXXXXXXXXXXXXXXX" \
         -e STORAGE_TYPE="webdav" \
         -e WEBDAV_URL="http://ip:port/webdav" \
         -e WEBDAV_USER="admin" -e WEBDAV_PASS="secret" \
         ghcr.io/lucent/agent:latest
       ```
   - Listen to Firestore `servers/{server_id}` for an `online: true` field. As soon as the server agent runs its first ping, show a green checkmark: *"Server Successfully Claimed & Connected!"*.

3. **Server Status & Rescan Button Update:**
   - Display a status badge next to claimed servers: `🟢 Auto-Sync Active (Every 30s)` or `⚪ Offline (Last seen X min ago)`.
   - Update the existing "Rescan" button to an optional **"Force Sync Now"** button that sends a lightweight refresh ping to the server instead of performing a heavy client-side scan.

---

### Component 2: Cloud Sync Engine (`webhook_receiver.py`)

1. **New API Endpoint: `POST /api/agent/sync`**
   - **Authentication:** Validate the incoming `server_token` against the server's registered record or secret key.
   - **Request Payload:**
     ```json
     {
  "server_token": "luc_tok_XXXXXXXXXXXXXXXX",
  "server_id": "srv_XXXXXXXX",
  "added": [
    {
      "path": "/Movies/Kalki 2898 AD (2024)/Kalki.2898.AD.mkv",
      "size": 8421000000,
      "quality": "1080p",
      "resolution": "1920x1080",
      "hdr": "HDR10",
      "languages": ["hi", "te", "ta", "en"],
      "subtitles_count": 5,
    }
  ],
  "removed": []
}
     ```
   - **Execution Pipeline:**
     - For `added` items:
       1. Sanitize file path and parse title & year using `parse_media_path()`.
       2. Query TMDB API for full metadata (poster, backdrop, overview, cast, genres, certifications).
       3. Extract audio languages (from embedded container headers or release title tags).
       4. Build Firestore document writes:
          - `catalog/movie_{online_id}` or `catalog/tv_{online_id}`
          - `servers/{server_id}/files/{file_id}`
     - For `removed` items:
       - Build `delete` write for `servers/{server_id}/files/{file_id}`.
     - Commit writes in a single batch to Firebase Firestore (`commit_firestore_writes()`).
     - Update server heartbeat: write `lastSeenAt: Date.now()` and `online: true` under `servers/{server_id}`.

---

### Component 3: Standalone Universal Agent (`lucent-agent.py`)

Create a single-file, zero-external-dependency Python script that can run anywhere:

1. **Modes of Operation:**
   - **Local Directory Mode (`--path <folder>`):** Uses `os.walk` to scan local files or mounts (NFS, SMB, rclone).
   - **WebDAV Mode (`--webdav <url> --user <user> --pass <pass>`):** Sends standard `PROPFIND` Depth 1/infinity queries to discover media files.
2. **Change Detection (Diff Engine):**
   - Store known media items in a local JSON cache (`.lucent_cache.json`).
   - Every 30–60 seconds:
     - Scan media extensions (`.mp4`, `.mkv`, `.avi`, `.mov`, `.ts`).
     - Compute the difference: identify files newly added and files removed.
     - If changes exist, send `POST /api/agent/sync` to the Cloud Engine.
3. **Heartbeat:**
   - Every 60 seconds, send a lightweight heartbeat ping so the Lucent App displays the server as `🟢 Online`.

4. **Client-Side Active Media Server Section Visibility:**
   - The `ACTIVE MEDIA SERVER` section in Profile Hub is automatically hidden (`View.GONE`) if the user has not added any online source (e.g. they only have local phone storage or only stream via invitation).
   - Only displays when the user adds an online network source (WebDAV, SMB, FTP) or is verified as the server admin/owner.
