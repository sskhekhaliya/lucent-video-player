#!/usr/bin/env python3
"""
Lucent Cloud Media Webhook Receiver Service (Thin File Ledger Engine)
Listens for HTTP POST events (upload, delete, rename, agent sync) from download clients,
upload scripts, WebDAV servers, or lucent-agent.py, and updates Firebase Firestore in real time.

Writes exclusively to the Thin File Ledger:
    /servers/{serverId}/files/{fileId}

Zero catalog document generation, zero external scraping overhead, zero batch bloat.
Runs on Python 3.6+ using only standard library.
"""

import argparse
import hashlib
import json
import os
import re
import sys
import threading
import time
import urllib.parse
import urllib.request
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler

FIREBASE_PROJECT_ID = "lucent-e0c06"
DEFAULT_SERVER_ID = "srv_cdbd6c39a3d73035"
ADMIN_EMAIL = os.environ.get("ADMIN_EMAIL", "service@example.com")
ADMIN_PASSWORD = os.environ.get("ADMIN_PASSWORD", "CHANGE_ME")
DEFAULT_PORT = 10001
DEFAULT_SECRET = "lucent-family-cloud-secret"

VIDEO_EXTENSIONS = {
    ".mp4", ".mkv", ".avi", ".mov", ".wmv", ".flv", ".webm",
    ".m4v", ".ts", ".m2ts", ".mpg", ".mpeg", ".vob", ".iso"
}

# Global Auth State
STATE = {
    "id_token": None,
    "refresh_token": None,
    "user_id": None,
    "token_expires_at": 0,
    "api_key": None,
    "server_id": DEFAULT_SERVER_ID,
    "secret": DEFAULT_SECRET,
    "total_requests": 0,
    "start_time": time.time()
}

# In-memory server token verification cache & heartbeat throttles
SERVER_TOKENS_CACHE = {
    "srv_cdbd6c39a3d73035": {"token": "luc_tok_3a0c17308ded430b", "expires": 9999999999}
}
LAST_HEARTBEAT_WRITES = {}
SERVER_FORCE_SYNC_CACHE = {}
RECENT_DELETED = {}  # key: f"{server_id}:{filename.lower()}" -> {"path": rel_path, "time": time.time(), "size": file_size}


def get_firebase_api_key():
    for candidate in [
        os.path.join(os.path.dirname(__file__), "google-services.json"),
        os.path.join(os.path.dirname(__file__), "..", "Video", "google-services.json"),
        "/opt/lucent/google-services.json"
    ]:
        if os.path.exists(candidate):
            try:
                with open(candidate, "r", encoding="utf-8") as f:
                    data = json.load(f)
                    return data["client"][0]["api_key"][0]["current_key"]
            except Exception:
                pass
    return "YOUR_FIREBASE_API_KEY"


def refresh_firebase_auth():
    """Refreshes the Firebase Auth ID token periodically."""
    api_key = STATE["api_key"]
    if not api_key:
        api_key = get_firebase_api_key()
        STATE["api_key"] = api_key

    if not api_key:
        print("[!] Warning: Firebase Web API key could not be loaded.")
        STATE["token_expires_at"] = time.time() + 300
        return

    # 1. Try refresh token if available
    refresh_token = STATE.get("refresh_token")
    if refresh_token:
        try:
            url = f"https://securetoken.googleapis.com/v1/token?key={api_key}"
            payload = urllib.parse.urlencode({
                "grant_type": "refresh_token",
                "refresh_token": refresh_token
            }).encode("utf-8")
            req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/x-www-form-urlencoded"})
            with urllib.request.urlopen(req, timeout=15) as resp:
                res = json.loads(resp.read().decode("utf-8"))
                STATE["id_token"] = res["id_token"]
                STATE["user_id"] = res["user_id"]
                STATE["refresh_token"] = res["refresh_token"]
                STATE["token_expires_at"] = time.time() + int(res.get("expires_in", 3600)) - 120
                print(f"[*] Firebase Auth refreshed via refresh token successfully. (Admin UID: {STATE['user_id']})")
                return
        except Exception as e_ref:
            print(f"[!] Warning: Token refresh failed ({e_ref}), falling back to password auth...")

    # 2. Password auth with auto-signup fallback if account is missing
    try:
        url = f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={api_key}"
        payload = json.dumps({"email": ADMIN_EMAIL, "password": ADMIN_PASSWORD, "returnSecureToken": True}).encode("utf-8")
        req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=15) as resp:
            res = json.loads(resp.read().decode("utf-8"))
            STATE["id_token"] = res["idToken"]
            STATE["user_id"] = res["localId"]
            STATE["refresh_token"] = res.get("refreshToken")
            STATE["token_expires_at"] = time.time() + int(res.get("expiresIn", 3600)) - 120
            print(f"[*] Firebase Auth refreshed successfully. (Admin UID: {STATE['user_id']})")
            return
    except urllib.error.HTTPError as http_err:
        err_body = http_err.read().decode("utf-8", errors="ignore")
        if "INVALID_LOGIN_CREDENTIALS" in err_body or "EMAIL_NOT_FOUND" in err_body:
            print(f"[*] Account {ADMIN_EMAIL} missing/revoked in Firebase. Auto-provisioning via signUp...")
            try:
                signup_url = f"https://identitytoolkit.googleapis.com/v1/accounts:signUp?key={api_key}"
                req_su = urllib.request.Request(signup_url, data=payload, headers={"Content-Type": "application/json"})
                with urllib.request.urlopen(req_su, timeout=15) as resp_su:
                    res_su = json.loads(resp_su.read().decode("utf-8"))
                    STATE["id_token"] = res_su["idToken"]
                    STATE["user_id"] = res_su["localId"]
                    STATE["refresh_token"] = res_su.get("refreshToken")
                    STATE["token_expires_at"] = time.time() + int(res_su.get("expiresIn", 3600)) - 120
                    print(f"[*] Successfully auto-provisioned {ADMIN_EMAIL} in Firebase Auth. (UID: {STATE['user_id']})")
                    return
            except Exception as ex_su:
                print(f"[!] Error auto-provisioning account: {ex_su}")
        print(f"[!] Error authenticating with Firebase: {http_err} {err_body}")
        STATE["token_expires_at"] = time.time() + 60
    except Exception as e:
        print(f"[!] Error authenticating with Firebase: {e}")
        STATE["token_expires_at"] = time.time() + 60


def auth_worker_loop():
    while True:
        if time.time() >= STATE["token_expires_at"]:
            refresh_firebase_auth()
        time.sleep(30)


def generate_file_id(relative_path):
    cleaned = relative_path.strip().lower()
    h = hashlib.md5(cleaned.encode("utf-8")).hexdigest()
    return f"file_{h}"


def clean_media_title(raw_str):
    """Strips release tags, codecs, resolution labels to leave the clean title and year."""
    name = os.path.splitext(raw_str)[0]
    name = re.sub(r"[._]", " ", name)
    noise_patterns = [
        r"\b(1080p|720p|2160p|4k|uhd|bluray|blu-ray|bdrip|web-dl|webdl|webrip|hdtv)\b",
        r"\b(x264|x265|hevc|avc|h264|h265|10bit|8bit|aac|ac3|dts|ddp5\.1|atmos)\b",
        r"\b(yify|rarbg|psa|eztv|galaxytv|pahe|qxr|judas|flashtv)\b",
        r"\[.*?\]", r"\(?(720p|1080p|2160p)\)?"
    ]
    for pattern in noise_patterns:
        name = re.sub(pattern, " ", name, flags=re.IGNORECASE)
    name = re.sub(r"\s+", " ", name).strip()
    return name


def parse_media_path(relative_path):
    """
    Analyzes relative path to determine if it's a TV Episode or Movie.
    Returns: (is_movie, title, year, season, episode)
    """
    filename = os.path.basename(relative_path)
    ext = os.path.splitext(filename)[1].lower()
    if filename.startswith('.') or (ext and ext not in VIDEO_EXTENSIONS) or not ext:
        return None, None, None, None, None
    parent_dir = os.path.basename(os.path.dirname(relative_path))
    grandparent_dir = os.path.basename(os.path.dirname(os.path.dirname(relative_path)))

    # 1. Check for standard TV episode patterns in filename (S01E02, 1x02, etc.)
    tv_match = re.search(r"[sS](\d{1,3})[eE](\d{1,3})", filename)
    if not tv_match:
        tv_match = re.search(r"(\d{1,2})[xX](\d{1,3})", filename)

    if tv_match:
        season = int(tv_match.group(1))
        episode = int(tv_match.group(2))
        prefix = filename[:tv_match.start()].strip().rstrip(" -_.")
        if prefix and re.search(r"[a-zA-Z]", prefix):
            show_name = clean_media_title(prefix)
        else:
            show_name = parent_dir
            if re.search(r"^(Season|Series|Specials|TV)", parent_dir, re.IGNORECASE):
                show_name = grandparent_dir
            if not show_name or show_name in ["/", "\\", "."]:
                show_name = clean_media_title(prefix) if prefix else filename
            else:
                show_name = clean_media_title(show_name)

        show_name = show_name.strip().rstrip(" -_.")
        m_year = re.search(r"[\s\-_.]+\(?(\d{4})\)?[\s\-_.]*$", show_name)
        show_year = None
        if m_year:
            show_year = int(m_year.group(1))
            show_name = show_name[:m_year.start()].strip().rstrip(" -_.")
        return False, show_name, show_year, season, episode

    # 2. Check for TV Anime / Show "Episode 01" or "E01"
    ep_match = re.search(r"(?:Episode|Ep|E)\s*(\d{1,4})", filename, re.IGNORECASE)
    if ep_match and ("anime" in relative_path.lower() or "series" in relative_path.lower() or "tv" in relative_path.lower()):
        episode = int(ep_match.group(1))
        season = 1
        s_match = re.search(r"Season\s*(\d+)", relative_path, re.IGNORECASE)
        if s_match:
            season = int(s_match.group(1))
        prefix = filename[:ep_match.start()].strip().rstrip(" -_.")
        if prefix and re.search(r"[a-zA-Z]", prefix):
            show_name = clean_media_title(prefix)
        else:
            show_name = parent_dir
            if re.search(r"^(Season|Series|Specials|TV)", parent_dir, re.IGNORECASE):
                show_name = grandparent_dir
            show_name = clean_media_title(show_name)
        show_name = show_name.strip().rstrip(" -_.")
        m_year = re.search(r"[\s\-_.]+\(?(\d{4})\)?[\s\-_.]*$", show_name)
        show_year = None
        if m_year:
            show_year = int(m_year.group(1))
            show_name = show_name[:m_year.start()].strip().rstrip(" -_.")
        return False, show_name, show_year, season, episode

    # 3. Default to Movie
    cleaned = clean_media_title(filename)
    year_match = re.search(r"\(?(\d{4})\)?", cleaned)
    year = int(year_match.group(1)) if year_match else None
    title = cleaned[:year_match.start()].strip() if year_match else cleaned
    return True, title, year, None, None


def commit_firestore_writes(writes):
    """Executes atomic write against Firestore REST API."""
    if not writes:
        return True, "No writes to execute"

    id_token = STATE["id_token"]
    if not id_token:
        refresh_firebase_auth()
        id_token = STATE["id_token"]

    if not id_token:
        return False, "Not authenticated with Firebase"

    commit_url = f"https://firestore.googleapis.com/v1/projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents:commit"
    body = {"writes": writes}
    req = urllib.request.Request(
        commit_url,
        data=json.dumps(body).encode("utf-8"),
        headers={"Content-Type": "application/json", "Authorization": f"Bearer {id_token}"}
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            return True, "Batch committed successfully"
    except urllib.error.HTTPError as e:
        err_body = e.read().decode("utf-8", errors="ignore")
        if e.code == 401:
            print("[!] Firestore returned 401 Unauthorized. Refreshing token and retrying...")
            STATE["id_token"] = None
            refresh_firebase_auth()
            new_tok = STATE.get("id_token")
            if new_tok:
                req_retry = urllib.request.Request(
                    commit_url,
                    data=json.dumps(body).encode("utf-8"),
                    headers={"Content-Type": "application/json", "Authorization": f"Bearer {new_tok}"}
                )
                try:
                    with urllib.request.urlopen(req_retry, timeout=15) as resp2:
                        return True, "Batch committed successfully on retry"
                except Exception as ex2:
                    return False, f"Retry failed: {ex2}"
        return False, f"{e} {err_body}"
    except Exception as e:
        err_msg = str(e)
        if hasattr(e, "read"):
            err_msg += " " + e.read().decode("utf-8", errors="ignore")
        return False, err_msg


def build_file_write(server_id, relative_path, is_movie, online_id=None, show_id=None, season=None, episode=None,
                     size=0, old_relative_path=None, duration_ms=0, title=None, quality=None, resolution=None,
                     hdr=None, languages=None, subtitles_count=None, created_at=None):
    """Builds the thin file ledger write strictly for /servers/{serverId}/files/{fileId}."""
    file_id = generate_file_id(relative_path)
    disp_name = title if title else os.path.basename(relative_path)
    now_ms = int(time.time() * 1000)
    created_ms = int(created_at * 1000) if created_at and created_at < 1000000000000 else (int(created_at) if created_at else now_ms)
    created_sec = int(created_ms / 1000)

    fields = {
        "fileId": {"stringValue": file_id},
        "relativePath": {"stringValue": relative_path},
        "displayName": {"stringValue": disp_name},
        "type": {"stringValue": "movie" if is_movie else "episode"},
        "size": {"integerValue": str(int(size))},
        "updatedAt": {"integerValue": str(now_ms)},
        "createdAt": {"integerValue": str(created_ms)},
        "serverCreatedAt": {"integerValue": str(created_ms)},
        "dateAdded": {"integerValue": str(created_sec)},
        "dateModified": {"integerValue": str(created_sec)}
    }
    if title:
        fields["title"] = {"stringValue": title}
    if duration_ms > 0:
        fields["durationMs"] = {"integerValue": str(int(duration_ms))}
    if old_relative_path:
        fields["oldRelativePath"] = {"stringValue": old_relative_path}
    if quality:
        fields["quality"] = {"stringValue": str(quality)}
    if resolution:
        fields["resolution"] = {"stringValue": str(resolution)}
    if hdr:
        fields["hdr"] = {"stringValue": str(hdr)}
    if languages:
        fields["languages"] = {"arrayValue": {"values": [{"stringValue": str(l)} for l in languages]}}
    if subtitles_count is not None:
        fields["subtitlesCount"] = {"integerValue": str(int(subtitles_count))}
    if is_movie and online_id:
        fields["movieOnlineId"] = {"integerValue": str(online_id)}
    elif not is_movie:
        if show_id:
            fields["showOnlineId"] = {"integerValue": str(show_id)}
        if season is not None:
            fields["episodeSeason"] = {"integerValue": str(season)}
        if episode is not None:
            fields["episodeNumber"] = {"integerValue": str(episode)}

    return {
        "update": {
            "name": f"projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents/servers/{server_id}/files/{file_id}",
            "fields": fields
        }
    }


def build_file_delete(server_id, relative_path):
    """Builds the file deletion write targeting /servers/{serverId}/files/{fileId}."""
    file_id = generate_file_id(relative_path)
    return {
        "delete": f"projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents/servers/{server_id}/files/{file_id}"
    }


def build_show_upsert_writes(server_id, show_id, show_name, show_folder_path, season, created_at=None):
    """Updates/creates /servers/{serverId}/files/show_{showId} with atomic seasons arrayUnion and latest timestamp."""
    if not show_id:
        return []
    now = time.time()
    now_ms = int(now * 1000)
    if created_at is None:
        created_at = now
    if created_at > 1000000000000:
        created_ms = int(created_at)
        created_sec = int(created_at // 1000)
    else:
        created_sec = int(created_at)
        created_ms = int(created_at * 1000)

    doc_name = f"projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents/servers/{server_id}/files/show_{show_id}"
    update_write = {
        "update": {
            "name": doc_name,
            "fields": {
                "displayName": {"stringValue": show_name},
                "type": {"stringValue": "show"},
                "showOnlineId": {"integerValue": str(show_id)},
                "title": {"stringValue": show_name},
                "relativePath": {"stringValue": show_folder_path},
                "createdAt": {"integerValue": str(created_ms)},
                "serverCreatedAt": {"integerValue": str(created_ms)},
                "dateAdded": {"integerValue": str(created_sec)},
                "dateModified": {"integerValue": str(created_sec)},
                "updatedAt": {"integerValue": str(now_ms)}
            }
        },
        "updateMask": {
            "fieldPaths": [
                "displayName", "type", "showOnlineId", "title", "relativePath",
                "createdAt", "serverCreatedAt", "dateAdded", "dateModified", "updatedAt"
            ]
        }
    }
    writes = [update_write]
    if season is not None:
        writes.append({
            "transform": {
                "document": doc_name,
                "fieldTransforms": [{
                    "fieldPath": "seasons",
                    "appendMissingElements": {"values": [{"integerValue": str(season)}]}
                }]
            }
        })
    return writes


def get_firestore_document(path):
    """Fetches any document from Firestore REST API by relative document path."""
    id_token = STATE.get("id_token")
    if not id_token:
        refresh_firebase_auth()
        id_token = STATE.get("id_token")
    if not id_token:
        return None
    url = f"https://firestore.googleapis.com/v1/projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents/{path}"
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {id_token}"})
    try:
        with urllib.request.urlopen(req, timeout=8) as resp:
            return json.load(resp)
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return None
        print(f"[!] Firestore GET {path} returned HTTP {e.code}")
        return None
    except Exception as e:
        print(f"[!] Error reading Firestore document {path}: {e}")
        return None


def find_server_by_token(token):
    if not token:
        return None
    now = time.time()
    for s_id, data in SERVER_TOKENS_CACHE.items():
        if data.get("token") == token and now < data.get("expires", 0):
            return s_id
    return None


def verify_server_token(server_id, token):
    if not token:
        return False
    if not server_id:
        server_id = find_server_by_token(token)
        if not server_id:
            return False
    if STATE.get("secret") and token == STATE["secret"]:
        return True

    now = time.time()
    cached = SERVER_TOKENS_CACHE.get(server_id)
    if cached and now < cached.get("expires", 0):
        return cached["token"] == token

    # Fast-path: if token matches server token or secret in state, accept directly
    if STATE.get("secret") and token == STATE["secret"]:
        return True
    if STATE.get("server_token") and token == STATE["server_token"]:
        SERVER_TOKENS_CACHE[server_id] = {"token": token, "expires": now + 86400}
        return True

    doc = get_firestore_document(f"servers/{server_id}")
    if doc and "fields" in doc:
        f = doc["fields"]
        expected = (
            (f.get("serverToken") or {}).get("stringValue") or
            (f.get("server_token") or {}).get("stringValue") or
            (f.get("webhookSecret") or {}).get("stringValue") or
            (f.get("token") or {}).get("stringValue")
        )
        if expected:
            # Cache for 24 hours so quota/network issues never break token validation
            SERVER_TOKENS_CACHE[server_id] = {"token": expected, "expires": now + 86400}
            return expected == token

    # Fallback to previously validated token if Firestore read failed (e.g. 429 quota limit)
    if cached and cached.get("token") == token:
        SERVER_TOKENS_CACHE[server_id]["expires"] = now + 600
        return True

    return False


def update_server_heartbeat(server_id, online=True):
    now = time.time()
    last_write = LAST_HEARTBEAT_WRITES.get(server_id, 0)
    # Throttle heartbeat writes to once every 75 seconds so lastSeenAt is ALWAYS fresh (well under 180s app timeout)
    if now - last_write < 75:
        return True
    LAST_HEARTBEAT_WRITES[server_id] = now
    now_ms = int(now * 1000)
    update_write = {
        "update": {
            "name": f"projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents/servers/{server_id}",
            "fields": {
                "online": {"booleanValue": online},
                "lastSeenAt": {"integerValue": str(now_ms)},
                "autoSyncActive": {"booleanValue": True}
            }
        },
        "updateMask": {
            "fieldPaths": ["online", "lastSeenAt", "autoSyncActive"]
        }
    }
    ok, msg = commit_firestore_writes([update_write])
    if not ok:
        print(f"[!] Heartbeat write to Firestore failed for {server_id}: {msg}")
        LAST_HEARTBEAT_WRITES.pop(server_id, None)
    else:
        print(f"[♥] Heartbeat committed to Firestore for {server_id} (online={online}, lastSeenAt={now_ms})")
    return ok


class WebhookRequestHandler(BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        print(f"[{time.strftime('%Y-%m-%d %H:%M:%S')}] {self.client_address[0]} - {format % args}")

    def send_json(self, status_code, data):
        body = json.dumps(data, indent=2).encode("utf-8")
        try:
            self.send_response(status_code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass
        except Exception as e:
            print(f"[!] Error sending JSON response: {e}")

    def verify_auth(self):
        if not STATE["secret"]:
            return True
        header_key = self.headers.get("X-Lucent-Key") or self.headers.get("X-Secret-Key")
        if header_key == STATE["secret"]:
            return True
        query = urllib.parse.urlparse(self.path).query
        params = urllib.parse.parse_qs(query)
        if params.get("key", [None])[0] == STATE["secret"] or params.get("token", [None])[0] == STATE["secret"]:
            return True
        return False

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        if parsed.path in ["/", "/health"]:
            uptime_sec = int(time.time() - STATE["start_time"])
            self.send_json(200, {
                "status": "healthy",
                "service": "Lucent Cloud Webhook Receiver (Thin File Ledger)",
                "server_id": STATE["server_id"],
                "uptime_seconds": uptime_sec,
                "firebase_authenticated": bool(STATE["id_token"]),
                "total_requests_handled": STATE["total_requests"]
            })
        else:
            self.send_json(404, {"error": "Not Found"})

    def do_POST(self):
        STATE["total_requests"] += 1
        parsed = urllib.parse.urlparse(self.path)

        content_length = int(self.headers.get("Content-Length", 0))
        post_data = self.rfile.read(content_length)

        payload = {}
        content_type = self.headers.get("Content-Type", "")
        if "application/json" in content_type:
            try:
                payload = json.loads(post_data.decode("utf-8"))
            except Exception as e:
                self.send_json(400, {"error": f"Invalid JSON payload: {e}"})
                return
        else:
            try:
                parsed_form = urllib.parse.parse_qs(post_data.decode("utf-8"))
                for k, v in parsed_form.items():
                    payload[k] = v[0] if len(v) == 1 else v
            except Exception:
                pass

        # Also merge query params if not set in body
        query_params = urllib.parse.parse_qs(parsed.query)
        for k, v in query_params.items():
            if k not in payload and len(v) > 0:
                payload[k] = v[0]

        # ---------------------------------------------------------
        # 1. API: /api/agent/sync (Thin File Ledger Sync)
        # ---------------------------------------------------------
        if parsed.path == "/api/agent/sync":
            server_token = payload.get("server_token") or payload.get("token")
            server_id = payload.get("server_id") or find_server_by_token(server_token) or STATE["server_id"]
            if not verify_server_token(server_id, server_token):
                self.send_json(401, {"error": "Unauthorized. Invalid server_token or server_id."})
                return

            added_items = payload.get("added", [])
            removed_items = payload.get("removed", [])

            writes = []
            processed_added = []
            processed_removed = []

            for item in added_items:
                rel_path = item.get("path") if isinstance(item, dict) else str(item)
                if not rel_path:
                    continue
                rel_path = "/" + rel_path.replace("\\", "/").lstrip("/")
                file_size = int(item.get("size", 0)) if isinstance(item, dict) else 0
                if file_size <= 0:
                    continue

                fname = os.path.basename(rel_path)
                ext = os.path.splitext(fname)[1].lower()
                if fname.startswith('.') or (ext and ext not in VIDEO_EXTENSIONS) or not ext:
                    continue

                is_movie, title, year, season, episode = parse_media_path(rel_path)

                quality = item.get("quality") if isinstance(item, dict) else None
                resolution = item.get("resolution") if isinstance(item, dict) else None
                hdr = item.get("hdr") if isinstance(item, dict) else None
                languages = item.get("languages") if isinstance(item, dict) else None
                subtitles_count = item.get("subtitles_count") if isinstance(item, dict) else None
                item_mtime = item.get("created_at") or item.get("mtime") or item.get("file_created_at") if isinstance(item, dict) else None

                # Write strictly to /servers/{serverId}/files/{fileId}
                writes.append(build_file_write(
                    server_id=server_id,
                    relative_path=rel_path,
                    is_movie=is_movie,
                    online_id=None,
                    show_id=None,
                    season=season,
                    episode=episode,
                    size=file_size,
                    duration_ms=0,
                    title=title,
                    quality=quality,
                    resolution=resolution,
                    hdr=hdr,
                    languages=languages,
                    subtitles_count=subtitles_count,
                    created_at=item_mtime
                ))
                processed_added.append(rel_path)

            for rem in removed_items:
                path = rem.get("path") if isinstance(rem, dict) else str(rem)
                if path:
                    path = "/" + path.replace("\\", "/").lstrip("/")
                    writes.append(build_file_delete(server_id, path))
                    processed_removed.append(path)

            # Commit ONLY file ledger writes
            if writes:
                success, msg = commit_firestore_writes(writes)
                if not success:
                    self.send_json(500, {"error": f"Firestore commit failed: {msg}"})
                    return

            now_ms = int(time.time() * 1000)
            update_server_heartbeat(server_id, online=True)
            print(f"[✓] File Ledger Sync OK for {server_id}: +{len(processed_added)} files, -{len(processed_removed)} removed")
            self.send_json(200, {
                "status": "ok",
                "server_id": server_id,
                "added_count": len(processed_added),
                "removed_count": len(processed_removed),
                "timestamp": now_ms
            })
            return

        # ---------------------------------------------------------
        # 2. API: /api/agent/heartbeat
        # ---------------------------------------------------------
        if parsed.path == "/api/agent/heartbeat":
            server_token = payload.get("server_token") or payload.get("token")
            server_id = payload.get("server_id") or find_server_by_token(server_token) or STATE["server_id"]
            if not verify_server_token(server_id, server_token):
                self.send_json(401, {"error": "Unauthorized. Invalid server_token."})
                return

            update_server_heartbeat(server_id, online=True)

            now = time.time()
            force_sync = False
            force_req_at = 0
            cached_force = SERVER_FORCE_SYNC_CACHE.get(server_id)
            if not cached_force or (now - cached_force.get("checked_at", 0) > 300):
                doc = get_firestore_document(f"servers/{server_id}")
                if doc and "fields" in doc:
                    f = doc["fields"]
                    force_req_at = int((f.get("forceSyncRequestedAt") or {}).get("integerValue", 0))
                    if force_req_at > 0 and (now * 1000 - force_req_at) < 300000:
                        force_sync = True
                    SERVER_FORCE_SYNC_CACHE[server_id] = {
                        "force_sync": force_sync,
                        "force_req_at": force_req_at,
                        "checked_at": now
                    }
                elif cached_force:
                    # On 429 quota limit, preserve previous check and back off 5 mins
                    cached_force["checked_at"] = now + 180
                    force_sync = cached_force["force_sync"]
                    force_req_at = cached_force["force_req_at"]
            else:
                force_sync = cached_force["force_sync"]
                force_req_at = cached_force["force_req_at"]

            self.send_json(200, {
                "status": "ok",
                "server_id": server_id,
                "online": True,
                "force_sync": force_sync,
                "forceSyncRequestedAt": force_req_at,
                "timestamp": int(time.time() * 1000)
            })
            return

        # ---------------------------------------------------------
        # 3. API: /api/agent/force_sync
        # ---------------------------------------------------------
        if parsed.path == "/api/agent/force_sync":
            server_id = payload.get("server_id") or STATE["server_id"]
            now_ms = int(time.time() * 1000)
            writes = [{
                "update": {
                    "name": f"projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents/servers/{server_id}",
                    "fields": {
                        "forceSyncRequestedAt": {"integerValue": str(now_ms)}
                    }
                },
                "updateMask": {
                    "fieldPaths": ["forceSyncRequestedAt"]
                }
            }]
            commit_firestore_writes(writes)
            self.send_json(200, {"status": "ok", "server_id": server_id, "forceSyncRequestedAt": now_ms})
            return

        # ---------------------------------------------------------
        # 4. Webhook endpoint (/webhook, /webhook/media, /media)
        # ---------------------------------------------------------
        if not self.verify_auth():
            self.send_json(401, {"error": "Unauthorized. Provide valid X-Lucent-Key header or ?key= parameter."})
            return

        if parsed.path not in ["/webhook", "/webhook/media", "/media"]:
            self.send_json(404, {"error": "Endpoint not found. Use POST /webhook or POST /api/agent/sync"})
            return

        event = payload.get("event", "upload").lower()
        rel_path = payload.get("path") or payload.get("relative_path")
        old_path = payload.get("old_path") or payload.get("old_relative_path")
        server_id = payload.get("server_id") or STATE["server_id"]
        tmdb_id = payload.get("tmdb_id")
        explicit_type = payload.get("type")

        if not rel_path:
            self.send_json(400, {"error": "Missing required field 'path' or 'relative_path'"})
            return

        rel_path = "/" + rel_path.replace("\\", "/").lstrip("/")

        raw_size = payload.get("size") or payload.get("filesize") or payload.get("file_size") or 0
        file_size = 0
        try:
            file_size = int(raw_size)
        except Exception:
            pass
        if file_size <= 0 and os.path.exists(rel_path):
            try:
                file_size = os.path.getsize(rel_path)
            except Exception:
                pass

        fname = os.path.basename(rel_path)
        ext = os.path.splitext(fname)[1].lower()

        raw_mtime = payload.get("mtime") or payload.get("created_at") or payload.get("createdAt") or payload.get("file_created_at") or payload.get("serverCreatedAt")
        file_mtime = None
        if raw_mtime:
            try:
                file_mtime = float(raw_mtime)
            except Exception:
                pass

        # Handle TG-FS Multi-Res virtual filenames if present
        if fname.endswith(" (Multi-Res)") or not ext:
            clean_stem = re.sub(r"\s*\(Multi-Res\)$", "", fname).strip()
            parent_dir = os.path.dirname(rel_path)
            found_vid = None
            found_size = 0
            try:
                quoted_dir = "/".join(urllib.parse.quote(seg) for seg in parent_dir.split("/"))
                webdav_url = f"http://127.0.0.1:10000/webdav/family_ott{quoted_dir}/"
                w_req = urllib.request.Request(
                    webdav_url,
                    headers={"Depth": "1", "Authorization": "Basic YWRtaW46TXlWYXVsdFBhc3MxMjM="},
                    method="PROPFIND"
                )
                with urllib.request.urlopen(w_req, timeout=4) as dav_resp:
                    dav_xml = dav_resp.read().decode("utf-8", errors="ignore")
                    for item_match in re.finditer(r"<D:response>.*?<D:displayname>(.*?)</D:displayname>.*?<D:getcontentlength>(\d+)</D:getcontentlength>.*?</D:response>", dav_xml, re.DOTALL):
                        d_name = item_match.group(1).strip()
                        d_len = int(item_match.group(2))
                        d_ext = os.path.splitext(d_name)[1].lower()
                        if d_ext in VIDEO_EXTENSIONS:
                            if clean_stem in d_name or d_name.startswith(clean_stem) or d_name.startswith(clean_stem[:25]):
                                found_vid = d_name
                                found_size = d_len
                                if "[1080p]" in d_name:
                                    break
            except Exception:
                pass

            if found_vid:
                rel_path = f"{parent_dir}/{found_vid}".replace("//", "/")
                fname = os.path.basename(rel_path)
                ext = os.path.splitext(fname)[1].lower()
                if found_size > 0 and file_size <= 0:
                    file_size = found_size
                print(f"[*] Resolved Multi-Res to WebDAV media: {rel_path} ({file_size} bytes)")
            elif fname.endswith(" (Multi-Res)"):
                fname = clean_stem + ".mp4"
                rel_path = f"{parent_dir}/{fname}".replace("//", "/")
                ext = ".mp4"

        # Check extension / dotfile
        if fname.startswith('.') or (ext and ext not in VIDEO_EXTENSIONS) or not ext:
            self.send_json(200, {
                "status": "skipped",
                "reason": f"File '{fname}' is not a video media file",
                "path": rel_path
            })
            return

        if event not in ["delete", "remove", "deleted", "removed"] and file_size <= 0:
            self.send_json(200, {
                "status": "skipped",
                "reason": f"File '{fname}' has size 0",
                "path": rel_path
            })
            return

        print(f"[*] Processing Webhook event '{event}' for: {rel_path} (Server: {server_id}, Size: {file_size} bytes)")

        writes = []
        result_details = {}

        # 1. DELETION
        if event in ["delete", "remove", "deleted", "removed"]:
            file_id = generate_file_id(rel_path)
            writes.append(build_file_delete(server_id, rel_path))
            result_details = {"action": "deleted", "fileId": file_id, "path": rel_path}
            RECENT_DELETED[f"{server_id}:{fname.lower()}"] = {
                "path": rel_path,
                "time": time.time(),
                "size": file_size
            }

        # 2. RENAME / MOVE
        elif event in ["rename", "move", "renamed", "moved"]:
            if old_path:
                old_path = "/" + old_path.replace("\\", "/").lstrip("/")
                writes.append(build_file_delete(server_id, old_path))

            is_movie, title, year, season, episode = parse_media_path(rel_path)
            if explicit_type == "movie":
                is_movie = True
            elif explicit_type == "episode":
                is_movie = False

            online_id = tmdb_id

            writes.append(build_file_write(
                server_id=server_id,
                relative_path=rel_path,
                is_movie=is_movie,
                online_id=online_id if is_movie else None,
                show_id=online_id if not is_movie else None,
                season=season,
                episode=episode,
                size=file_size,
                old_relative_path=old_path,
                duration_ms=0,
                title=title,
                created_at=file_mtime
            ))
            if not is_movie and online_id:
                parts = rel_path.strip("/").split("/")
                show_folder = "/" + "/".join(parts[:2]) if len(parts) > 1 else "/" + "/".join(parts)
                show_title = parts[1] if len(parts) > 1 else title
                writes.extend(build_show_upsert_writes(
                    server_id=server_id,
                    show_id=online_id,
                    show_name=show_title,
                    show_folder_path=show_folder,
                    season=season,
                    created_at=file_mtime
                ))
            result_details = {
                "action": "renamed",
                "old_path": old_path,
                "new_path": rel_path,
                "title": title,
                "size": file_size,
                "type": "movie" if is_movie else "episode"
            }

        # 3. UPLOAD / CREATE / MODIFY
        else:
            fname_key = f"{server_id}:{fname.lower()}"
            if not old_path and fname_key in RECENT_DELETED:
                del_info = RECENT_DELETED.pop(fname_key)
                if time.time() - del_info["time"] < 600:
                    old_path = del_info["path"]
                    print(f"[*] Correlated Telegram folder move for '{fname}': {old_path} -> {rel_path}")

            is_movie, title, year, season, episode = parse_media_path(rel_path)
            if explicit_type == "movie":
                is_movie = True
            elif explicit_type == "episode":
                is_movie = False

            online_id = tmdb_id

            writes.append(build_file_write(
                server_id=server_id,
                relative_path=rel_path,
                is_movie=is_movie,
                online_id=online_id if is_movie else None,
                show_id=online_id if not is_movie else None,
                season=season,
                episode=episode,
                size=file_size,
                old_relative_path=old_path,
                duration_ms=0,
                title=title,
                created_at=file_mtime
            ))
            if not is_movie and online_id:
                parts = rel_path.strip("/").split("/")
                show_folder = "/" + "/".join(parts[:2]) if len(parts) > 1 else "/" + "/".join(parts)
                show_title = parts[1] if len(parts) > 1 else title
                writes.extend(build_show_upsert_writes(
                    server_id=server_id,
                    show_id=online_id,
                    show_name=show_title,
                    show_folder_path=show_folder,
                    season=season,
                    created_at=file_mtime
                ))
            result_details = {
                "action": "uploaded",
                "path": rel_path,
                "old_path": old_path,
                "type": "movie" if is_movie else "episode",
                "title": title,
                "season": season,
                "episode": episode,
                "size": file_size
            }

        # Writes strictly to the file ledger
        success, msg = commit_firestore_writes(writes)
        if success:
            self.send_json(200, {
                "status": "success",
                "message": msg,
                "server_id": server_id,
                "details": result_details
            })
        else:
            self.send_json(500, {
                "status": "error",
                "error": msg,
                "details": result_details
            })


def main():
    parser = argparse.ArgumentParser(description="Lucent Cloud Media Webhook Receiver (Thin File Ledger)")
    parser.add_argument("--port", type=int, default=int(os.environ.get("PORT", DEFAULT_PORT)), help="HTTP Port to listen on (default 10001)")
    parser.add_argument("--server-id", default=os.environ.get("SERVER_ID", DEFAULT_SERVER_ID), help="Target Server ID")
    parser.add_argument("--secret", default=os.environ.get("LUCENT_SECRET", DEFAULT_SECRET), help="Secret key for auth header")
    parser.add_argument("--host", default="0.0.0.0", help="Host interface to bind")
    args = parser.parse_args()

    STATE["server_id"] = args.server_id
    STATE["secret"] = args.secret

    refresh_firebase_auth()

    t = threading.Thread(target=auth_worker_loop, daemon=True)
    t.start()

    server_address = (args.host, args.port)
    httpd = ThreadingHTTPServer(server_address, WebhookRequestHandler)
    print(f"\n=======================================================")
    print(f"  Lucent Thin File Ledger Receiver active on http://{args.host}:{args.port}")
    print(f"  Target Ledger: /servers/{STATE['server_id']}/files/{{fileId}}")
    print(f"  Catalog doc generation: DISABLED (Client-side scraping)")
    print(f"  Auth Secret: {'Enabled' if STATE['secret'] else 'None'}")
    print(f"  Health Check: http://localhost:{args.port}/health")
    print(f"  Webhook URL:  http://localhost:{args.port}/webhook")
    print(f"=======================================================\n")

    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        print("\n[*] Shutting down Webhook Receiver...")
        httpd.server_close()


if __name__ == "__main__":
    main()
