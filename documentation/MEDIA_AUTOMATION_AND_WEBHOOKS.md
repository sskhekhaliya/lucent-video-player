# Media Automation & Webhook Integration Guide

This document details the **Lucent Cloud Media Webhook Receiver** service, its API specification, deployment instructions, and integration patterns for automated media ingestion, deletion, and renaming.

---

## 1. Overview & Architecture

Virtual WebDAV filesystems (such as `tgfs` or cloud-backed rclone mounts) do not generate standard Linux kernel filesystem events (`inotify` / `watchdog`). 

To achieve **instant, real-time library synchronization across all connected clients**, Lucent provides a high-performance, dependency-free **HTTP Webhook Receiver** that bridges your server-side media tools directly into Firebase Firestore.

```
┌────────────────────────────────────────────────────────────────────────┐
│ Your Media Server / VPS (e.g. Oracle Linux your-server.example.com)            │
│                                                                        │
│  [ Upload Script ]       [ qBittorrent ]       [ Sonarr / Radarr ]     │
│         │                       │                      │               │
│         └───────────────────────┼──────────────────────┘               │
│                                 ▼ HTTP POST                            │
│                 ┌─────────────────────────────────┐                    │
│                 │ Lucent Webhook Receiver Service │                    │
│                 │ (scripts/webhook_receiver.py)   │                    │
│                 └───────────────┬─────────────────┘                    │
└─────────────────────────────────┼──────────────────────────────────────┘
                                  │
                                  │ Atomic Firestore REST Write / Delete
                                  ▼
┌────────────────────────────────────────────────────────────────────────┐
│ Firebase Firestore (Lucent Cloud)                                      │
│                                                                        │
│   ├── /catalog/movie_{id} (Tier 1: TMDB Metadata & Artwork)            │
│   ├── /catalog/tv_{id}    (Tier 1: Seasons & Episode Details)          │
│   └── /servers/{server_id}/files/{file_id} (Tier 2: Relative Paths)    │
└─────────────────────────────────┬──────────────────────────────────────┘
                                  │
                                  │ Live Reactive Snapshot (< 1-2 sec)
                                  ▼
┌────────────────────────────────────────────────────────────────────────┐
│ Connected Clients (Android TV, Mobile, Tablet, Web)                   │
│                                                                        │
│  FirebaseSyncManager.java ──► ContentResolver.notifyChange()           │
│  Instant UI refresh with zero manual rescans or app restarts!          │
└────────────────────────────────────────────────────────────────────────┘
```

---

## 2. Webhook Service Deployment

The service is self-contained in [scripts/webhook_receiver.py](file:///D:/Projects/Lucent/scripts/webhook_receiver.py) and requires **Python 3.6+** with **zero external pip dependencies** (built strictly using Python's standard library).

### 2.1. File Locations
* **Python Service**: `/opt/lucent/webhook_receiver.py`
* **Systemd Service**: `/etc/systemd/system/lucent-webhook.service`
* **Metadata Cache**: `/opt/lucent/.tmdb_cache/`

### 2.2. Installation Steps (Oracle Linux / RHEL / Ubuntu)

```bash
# 1. Create directory on VPS
sudo mkdir -p /opt/lucent

# 2. Copy the script to VPS
# (e.g. via scp, rsync, or git)
sudo cp webhook_receiver.py /opt/lucent/webhook_receiver.py
sudo chmod +x /opt/lucent/webhook_receiver.py

# 3. Install systemd service unit
sudo cp scripts/lucent-webhook.service /etc/systemd/system/lucent-webhook.service

# 4. Open firewall port (default 10001)
# For Oracle Linux (firewalld):
sudo firewall-cmd --zone=public --add-port=10001/tcp --permanent
sudo firewall-cmd --reload

# 5. Enable and start the service
sudo systemctl daemon-reload
sudo systemctl enable --now lucent-webhook

# 6. Verify status and logs
sudo systemctl status lucent-webhook
sudo journalctl -u lucent-webhook -f
```

---

## 3. API Reference

### 3.1. Health Check
* **Method**: `GET`
* **Path**: `/health` or `/`
* **Headers**: None required

#### Response (`200 OK`):
```json
{
  "status": "healthy",
  "service": "Lucent Cloud Webhook Receiver",
  "server_id": "srv_cdbd6c39a3d73035",
  "uptime_seconds": 3600,
  "firebase_authenticated": true,
  "total_requests_handled": 42
}
```

---

### 3.2. Media Webhook Endpoint
* **Method**: `POST`
* **Path**: `/webhook` (or `/webhook/media`)
* **Headers**:
  * `Content-Type: application/json`
  * `X-Lucent-Key: <SECRET>` (or query parameter `?key=<SECRET>`)

#### Common Fields:
| Field | Type | Required | Description |
|---|---|---|---|
| `event` | string | **Yes** | Action type: `upload`, `create`, `add`, `delete`, `remove`, `rename`, `move` |
| `path` | string | **Yes** | Relative path from server root (e.g. `/Movies/Avatar (2009)/Avatar (2009).mkv`) |
| `old_path` | string | For rename | Previous relative path prior to move or rename |
| `server_id`| string | Optional | Target server ID (defaults to configured `srv_cdbd6c39a3d73035`) |
| `type` | string | Optional | `movie` or `episode` (auto-detected if omitted) |
| `tmdb_id` | integer | Optional | TMDB ID (auto-queried via TMDB API if omitted) |

---

## 4. Webhook Payload Examples

### Event A: Upload / New File Created
Fires when a new video has finished uploading or syncing.

```bash
curl -X POST "http://localhost:10001/webhook" \
  -H "Content-Type: application/json" \
  -H "X-Lucent-Key: lucent-family-cloud-secret" \
  -d '{
    "event": "upload",
    "path": "/Movies/Gladiator II (2024)/Gladiator II (2024).mkv"
  }'
```

#### Response (`200 OK`):
```json
{
  "status": "success",
  "message": "Batch committed successfully",
  "server_id": "srv_cdbd6c39a3d73035",
  "details": {
    "action": "uploaded",
    "path": "/Movies/Gladiator II (2024)/Gladiator II (2024).mkv",
    "type": "movie",
    "online_id": 558449,
    "title": "Gladiator II",
    "season": null,
    "episode": null
  }
}
```

---

### Event B: File Deleted / Removed
Fires when a video is deleted from storage.

```bash
curl -X POST "http://localhost:10001/webhook" \
  -H "Content-Type: application/json" \
  -H "X-Lucent-Key: lucent-family-cloud-secret" \
  -d '{
    "event": "delete",
    "path": "/Movies/Gladiator II (2024)/Gladiator II (2024).mkv"
  }'
```

#### Response (`200 OK`):
```json
{
  "status": "success",
  "message": "Batch committed successfully",
  "server_id": "srv_cdbd6c39a3d73035",
  "details": {
    "action": "deleted",
    "fileId": "file_17573c67a12f4710c8fd0b6754ae",
    "path": "/Movies/Gladiator II (2024)/Gladiator II (2024).mkv"
  }
}
```

---

### Event C: File Renamed / Moved
Fires when a file or folder is renamed or reorganized. Deletes the old file record and registers the new one atomically.

```bash
curl -X POST "http://localhost:10001/webhook" \
  -H "Content-Type: application/json" \
  -H "X-Lucent-Key: lucent-family-cloud-secret" \
  -d '{
    "event": "rename",
    "old_path": "/Movies/Gladiator II (2024)/Gladiator.II.old.mkv",
    "path": "/Movies/Gladiator II (2024)/Gladiator II (2024).mkv"
  }'
```

---

## 5. Integration Guides

### 5.1. Bash Upload & Sync Scripts
Paste this reusable helper function at the top of your upload or backup scripts:

```bash
#!/usr/bin/env bash

LUCENT_WEBHOOK_URL="http://localhost:10001/webhook"
LUCENT_SECRET="lucent-family-cloud-secret"

notify_lucent() {
  local EVENT="$1"     # "upload" or "delete" or "rename"
  local REL_PATH="$2"  # e.g. "/Movies/Movie Name (Year)/Movie.mkv"
  local OLD_PATH="$3"  # optional for rename

  if [ -z "${OLD_PATH}" ]; then
    curl -s -X POST "${LUCENT_WEBHOOK_URL}" \
      -H "Content-Type: application/json" \
      -H "X-Lucent-Key: ${LUCENT_SECRET}" \
      -d "{\"event\": \"${EVENT}\", \"path\": \"${REL_PATH}\"}" > /dev/null
  else
    curl -s -X POST "${LUCENT_WEBHOOK_URL}" \
      -H "Content-Type: application/json" \
      -H "X-Lucent-Key: ${LUCENT_SECRET}" \
      -d "{\"event\": \"${EVENT}\", \"old_path\": \"${OLD_PATH}\", \"path\": \"${REL_PATH}\"}" > /dev/null
  fi
}

# Example Usage in an upload loop:
# rclone copy "/local/file.mkv" "remote:/webdav/family_ott/Movies/New/"
# notify_lucent "upload" "/Movies/New/file.mkv"
```

---

### 5.2. qBittorrent Post-Download Automation
1. In qBittorrent, open **Options** &rarr; **Downloads**.
2. Scroll down to **Run external program on torrent completion**.
3. Enter the following one-line command:
```bash
/usr/bin/python3 -c "import urllib.request, json, sys, os; rel = sys.argv[1].replace('/webdav/family_ott', ''); p = json.dumps({'event':'upload','path':rel}).encode(); req = urllib.request.Request('http://localhost:10001/webhook', data=p, headers={'Content-Type':'application/json','X-Lucent-Key':'lucent-family-cloud-secret'}); urllib.request.urlopen(req)" "%F"
```

---

### 5.3. Sonarr & Radarr Webhooks
1. In Sonarr / Radarr, navigate to **Settings** &rarr; **Connect** &rarr; **Add (+) Notification** &rarr; **Webhook**.
2. **URL**: `http://your-server.example.com:10001/webhook`
3. **Method**: `POST`
4. **Headers**: `X-Lucent-Key: lucent-family-cloud-secret`
5. Enable **On Download**, **On Upgrade**, and **On Delete**.

---

## 6. How Clients React in Real Time

When a webhook call succeeds:
1. Firestore modifies `/servers/{server_id}/files/{file_id}`.
2. The active Android `FirebaseSyncManager.java` listener receives a snapshot delta event (`ADDED`, `MODIFIED`, or `REMOVED`).
3. For additions:
   - Queries `raw/files` to link the video URI.
   - Saves movie/show tags in `raw/movie` or `raw/episode`.
4. For deletions:
   - Executes `cr.delete(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, ...)` and purges `raw/files`.
5. Emits `cr.notifyChange(VideoStore.ALL_CONTENT_URI, null)`, which refreshes the UI smoothly without interrupting playback.
