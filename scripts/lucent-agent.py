#!/usr/bin/env python3
"""
Lucent Universal Server Agent (lucent-agent.py)
Zero-configuration, single-file media storage watcher for Linux, Docker, Windows & NAS.
Continuously scans local folders or WebDAV endpoints, detects media changes, and syncs
them to the Lucent Cloud Engine in real-time.

Usage:
    # Local Folder Mode
    python3 lucent-agent.py --token "luc_tok_XXXXXXXXXXXXXXXX" --path "/path/to/media"

    # WebDAV Mode
    python3 lucent-agent.py --token "luc_tok_XXXXXXXXXXXXXXXX" --webdav "http://ip:port/webdav" --user "admin" --pass "secret"

    # Docker Mode (All parameters configurable via environment variables)
    docker run -d --name lucent-agent --restart unless-stopped \
      -e TOKEN="luc_tok_XXXXXXXXXXXXXXXX" \
      -e STORAGE_PATH="/media" \
      -v /path/to/media:/media ghcr.io/lucent/agent:latest
"""

import argparse
import base64
import json
import os
import re
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

VERSION = "1.0.0"
VIDEO_EXTENSIONS = {
    ".mp4", ".mkv", ".avi", ".mov", ".wmv", ".flv", ".webm",
    ".m4v", ".ts", ".m2ts", ".mpg", ".mpeg", ".vob", ".iso"
}

def log(msg, level="INFO"):
    t = time.strftime("%Y-%m-%d %H:%M:%S")
    prefix = {
        "INFO": "[*]",
        "SUCCESS": "[✓]",
        "WARN": "[!]",
        "ERROR": "[✗]",
        "HEARTBEAT": "[♥]"
    }.get(level, "[*]")
    print(f"[{t}] {prefix} {msg}", flush=True)

def parse_metadata_from_name(filename):
    """Extracts quality, resolution, HDR, and audio language hints from filename."""
    meta = {
        "quality": None,
        "resolution": None,
        "hdr": None,
        "languages": [],
        "subtitles_count": 0
    }
    lower = filename.lower()

    # Quality / Resolution
    if "2160p" in lower or "4k" in lower or "uhd" in lower:
        meta["quality"] = "4K"
        meta["resolution"] = "3840x2160"
    elif "1080p" in lower or "fhd" in lower:
        meta["quality"] = "1080p"
        meta["resolution"] = "1920x1080"
    elif "720p" in lower or "hd" in lower:
        meta["quality"] = "720p"
        meta["resolution"] = "1280x720"
    elif "480p" in lower or "sd" in lower:
        meta["quality"] = "480p"
        meta["resolution"] = "854x480"

    # HDR / Dolby Vision
    if "dolby vision" in lower or "dovi" in lower or re.search(r"\bdv\b", lower):
        meta["hdr"] = "Dolby Vision"
    elif "hdr10+" in lower:
        meta["hdr"] = "HDR10+"
    elif "hdr10" in lower or "hdr" in lower:
        meta["hdr"] = "HDR10"

    # Language tags
    lang_map = {
        "hin": "hi", "hindi": "hi",
        "tel": "te", "telugu": "te",
        "tam": "ta", "tamil": "ta",
        "mal": "ml", "malayalam": "ml",
        "kan": "kn", "kannada": "kn",
        "eng": "en", "english": "en",
        "spa": "es", "spanish": "es",
        "fre": "fr", "french": "fr",
        "ger": "de", "german": "de",
        "ita": "it", "italian": "it",
        "jpn": "ja", "japanese": "ja",
        "kor": "ko", "korean": "ko",
        "chi": "zh", "chinese": "zh",
        "rus": "ru", "russian": "ru"
    }
    found_langs = set()
    for word in re.split(r"[\s._\-\[\]\(\)]+", lower):
        if word in lang_map:
            found_langs.add(lang_map[word])

    if "dual audio" in lower or "dual-audio" in lower:
        found_langs.add("en")
        found_langs.add("hi")
    elif "multi audio" in lower or "multi-audio" in lower:
        found_langs.add("en")

    if not found_langs:
        found_langs.add("en")

    meta["languages"] = list(found_langs)
    return meta

class LucentAgent:
    def __init__(self, token, server_id, endpoint, local_path=None, webdav_url=None, webdav_user=None, webdav_pass=None, interval=30, cache_path=None):
        self.token = token.strip()
        self.server_id = server_id.strip() if server_id else ""
        self.endpoint = endpoint.rstrip("/")
        self.local_path = os.path.abspath(local_path) if local_path else None
        self.webdav_url = webdav_url.rstrip("/") if webdav_url else None
        if self.webdav_url:
            if self.webdav_url.startswith("webdav://"):
                self.webdav_url = "http://" + self.webdav_url[len("webdav://"):]
            elif self.webdav_url.startswith("webdavs://"):
                self.webdav_url = "https://" + self.webdav_url[len("webdavs://"):]
        self.webdav_user = webdav_user or ""
        self.webdav_pass = webdav_pass or ""
        self.interval = max(10, int(interval))
        self.cache_file = cache_path or os.path.join(os.getcwd(), ".lucent_cache.json")
        self.known_files = self.load_cache()
        self.last_heartbeat = 0
        self.last_force_sync = 0
        self.sync_backoff_until = 0

    def load_cache(self):
        if os.path.exists(self.cache_file):
            try:
                with open(self.cache_file, "r", encoding="utf-8") as f:
                    data = json.load(f)
                    log(f"Loaded {len(data)} known media items from local cache: {self.cache_file}")
                    return data
            except Exception as e:
                log(f"Could not read existing cache file ({e}). Starting fresh.", "WARN")
        return {}

    def save_cache(self):
        try:
            with open(self.cache_file, "w", encoding="utf-8") as f:
                json.dump(self.known_files, f, indent=2)
        except Exception as e:
            log(f"Error saving cache file: {e}", "WARN")

    # -------------------------------------------------------------
    # Scanning Engines: Local vs WebDAV
    # -------------------------------------------------------------
    def scan_local_storage(self):
        current = {}
        if not self.local_path or not os.path.exists(self.local_path):
            log(f"Local storage path does not exist: {self.local_path}", "ERROR")
            return current

        for root, dirs, files in os.walk(self.local_path):
            # Skip hidden directories (.git, .trash, etc.)
            dirs[:] = [d for d in dirs if not d.startswith(".")]
            for file in files:
                if file.startswith("."):
                    continue
                ext = os.path.splitext(file)[1].lower()
                if ext in VIDEO_EXTENSIONS:
                    full_p = os.path.join(root, file)
                    rel_p = os.path.relpath(full_p, self.local_path).replace("\\", "/")
                    rel_p = "/" + rel_p.lstrip("/")
                    try:
                        sz = os.path.getsize(full_p)
                        mtime = os.path.getmtime(full_p)
                        if sz > 0:
                            current[rel_p] = {"size": sz, "mtime": mtime}
                    except Exception:
                        pass
        return current

    def scan_webdav_storage(self):
        current = {}
        if not self.webdav_url:
            return current

        auth_header = None
        if self.webdav_user or self.webdav_pass:
            token_str = f"{self.webdav_user}:{self.webdav_pass}"
            encoded = base64.b64encode(token_str.encode("utf-8")).decode("utf-8")
            auth_header = f"Basic {encoded}"

        def propfind(url, depth=1):
            req = urllib.request.Request(url, method="PROPFIND")
            req.add_header("Depth", str(depth))
            if auth_header:
                req.add_header("Authorization", auth_header)
            req.add_header("Content-Type", "application/xml; charset=utf-8")
            try:
                with urllib.request.urlopen(req, timeout=15) as resp:
                    return resp.read()
            except Exception as e:
                log(f"WebDAV PROPFIND failed for {url}: {e}", "WARN")
                return None

        # Queue-based recursive traversal
        had_errors = False
        queue = [""]
        visited = set()
        base_prefix = urllib.parse.urlparse(self.webdav_url).path.rstrip("/")

        while queue:
            sub = queue.pop(0)
            if sub in visited:
                continue
            visited.add(sub)

            sub_quoted = urllib.parse.quote(sub.strip("/"), safe="/")
            if sub_quoted:
                url = f"{self.webdav_url}/{sub_quoted}/"
            else:
                url = f"{self.webdav_url}/"
            xml_data = propfind(url, depth=1)
            if not xml_data:
                had_errors = True
                continue

            try:
                root = ET.fromstring(xml_data)
            except Exception:
                continue

            # Handle namespaces dynamically
            for resp_el in root.iter():
                if resp_el.tag.endswith("response"):
                    href_el = next((c for c in resp_el if c.tag.endswith("href")), None)
                    if href_el is None or not href_el.text:
                        continue

                    raw_href = urllib.parse.unquote(href_el.text.strip())
                    clean_path = raw_href
                    if base_prefix and clean_path.startswith(base_prefix):
                        clean_path = clean_path[len(base_prefix):]
                    clean_path = "/" + clean_path.strip("/")

                    # Check if collection (directory)
                    is_col = False
                    content_len = 0
                    file_mtime = None
                    for propstat in resp_el.iter():
                        if propstat.tag.endswith("resourcetype"):
                            if any(c.tag.endswith("collection") for c in propstat):
                                is_col = True
                        if propstat.tag.endswith("getcontentlength") and propstat.text:
                            try:
                                content_len = int(propstat.text)
                            except Exception:
                                pass
                        if propstat.tag.endswith("getlastmodified") and propstat.text:
                            try:
                                import email.utils
                                dt = email.utils.parsedate_to_datetime(propstat.text.strip())
                                if dt is not None:
                                    ts = dt.timestamp()
                                    if ts > 86400:
                                        file_mtime = ts
                            except Exception:
                                pass

                    if is_col:
                        dir_rel = clean_path.lstrip("/")
                        if dir_rel and dir_rel != sub.lstrip("/") and dir_rel not in visited:
                            queue.append(dir_rel)
                    else:
                        fname = os.path.basename(clean_path)
                        ext = os.path.splitext(fname)[1].lower()
                        if not fname.startswith(".") and ext in VIDEO_EXTENSIONS:
                            if content_len > 0:
                                current[clean_path] = {"size": content_len, "mtime": file_mtime if file_mtime is not None else time.time()}

        if had_errors:
            log("WebDAV scan encountered errors or network resets. Aborting sync cycle to prevent accidental deletions.", "WARN")
            return None

        return current

    # -------------------------------------------------------------
    # Diff & Cloud Synchronization
    # -------------------------------------------------------------
    def post_json(self, path, payload):
        url = f"{self.endpoint}{path}"
        data = json.dumps(payload).encode("utf-8")
        req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(req, timeout=120) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            err_body = e.read().decode("utf-8", errors="ignore")
            log(f"HTTP {e.code} from {path}: {err_body}", "ERROR")
            return None
        except Exception as e:
            log(f"Connection error to {url}: {e}", "ERROR")
            return None

    def send_heartbeat(self):
        res = self.post_json("/api/agent/heartbeat", {
            "server_token": self.token,
            "server_id": self.server_id,
            "version": VERSION
        })
        if res and res.get("status") == "ok":
            self.last_heartbeat = time.time()
            if not self.server_id and res.get("server_id"):
                self.server_id = res["server_id"]
            if res.get("force_sync"):
                req_at = res.get("forceSyncRequestedAt", 0)
                if req_at > self.last_force_sync:
                    log("⚡ Force Sync requested by Lucent App! Triggering immediate re-scan...", "WARN")
                    self.last_force_sync = req_at
                    self.known_files.clear()
            log(f"Heartbeat acknowledged. Server '{self.server_id or 'Auto'}' is 🟢 Online.", "HEARTBEAT")
            return True
        return False

    def sync_cycle(self):
        # 1. Discover current storage items
        if self.local_path:
            current_files = self.scan_local_storage()
        elif self.webdav_url:
            current_files = self.scan_webdav_storage()
        else:
            log("No storage path or WebDAV URL configured to scan.", "ERROR")
            return

        if current_files is None:
            return

        if time.time() < self.sync_backoff_until:
            return

        added = []
        removed = []

        # Find added or modified files (ensure size > 0)
        for path, info in current_files.items():
            f_size = info.get("size", 0)
            if f_size <= 0:
                continue
            prev = self.known_files.get(path)
            if not prev or prev.get("size") != f_size:
                fname = os.path.basename(path)
                meta = parse_metadata_from_name(fname)
                added.append({
                    "path": path,
                    "size": info.get("size", 0),
                    "mtime": info.get("mtime"),
                    "quality": meta["quality"],
                    "resolution": meta["resolution"],
                    "hdr": meta["hdr"],
                    "languages": meta["languages"],
                    "subtitles_count": meta["subtitles_count"]
                })

        # Find deleted files
        for path in list(self.known_files.keys()):
            if path not in current_files:
                removed.append({"path": path})

        if not added and not removed:
            return

        log(f"Changes detected: +{len(added)} new/updated, -{len(removed)} removed. Syncing to Lucent Cloud...", "INFO")

        # 2. Push diff to Cloud Engine in chunks of 50
        CHUNK_SIZE = 50
        total_added = len(added)
        any_success = False

        if not added and removed:
            res = self.post_json("/api/agent/sync", {
                "server_token": self.token,
                "server_id": self.server_id,
                "added": [],
                "removed": removed
            })
            if res and res.get("status") == "ok":
                any_success = True

        for i in range(0, max(1, total_added), CHUNK_SIZE):
            chunk_added = added[i:i + CHUNK_SIZE]
            if not chunk_added and i > 0:
                break
            sync_payload = {
                "server_token": self.token,
                "server_id": self.server_id,
                "added": chunk_added,
                "removed": removed if i == 0 else []
            }
            if total_added > 0:
                log(f"Syncing batch {i + 1} to {min(i + CHUNK_SIZE, total_added)} of {total_added} items...", "INFO")
            res = self.post_json("/api/agent/sync", sync_payload)
            if res and res.get("status") == "ok":
                any_success = True
                self.last_heartbeat = time.time()
                if not self.server_id and res.get("server_id"):
                    self.server_id = res["server_id"]
                log(f"  [✓] Synced batch ({res.get('added_count', 0)} added)", "SUCCESS")
            else:
                log(f"  [✗] Batch failed. Will retry.", "WARN")

        if any_success:
            self.known_files = current_files
            self.save_cache()
            self.sync_backoff_until = 0
            log(f"All changes successfully committed to Lucent Cloud!", "SUCCESS")
        else:
            self.sync_backoff_until = time.time() + 300
            log("Sync failed. Backing off for 5 minutes before retrying to conserve cloud quota.", "WARN")

    def run(self):
        log("==================================================================")
        log(f"🚀 Lucent Universal Server Agent v{VERSION} Started")
        log(f"   Cloud Endpoint : {self.endpoint}")
        log(f"   Server Token   : {self.token[:8]}...{self.token[-4:] if len(self.token) > 12 else ''}")
        if self.local_path:
            log(f"   Storage Mode   : Local Directory ({self.local_path})")
        elif self.webdav_url:
            log(f"   Storage Mode   : WebDAV ({self.webdav_url})")
        log(f"   Sync Interval  : Every {self.interval} seconds")
        log("==================================================================")

        # Initial heartbeat ping
        self.send_heartbeat()

        # Dedicated heartbeat thread (runs every 60s independently of WebDAV scan times)
        def _heartbeat_loop():
            while True:
                time.sleep(60)
                try:
                    self.send_heartbeat()
                except Exception as ex:
                    log(f"Heartbeat thread notice: {ex}", "WARN")

        hb_thread = threading.Thread(target=_heartbeat_loop, daemon=True, name="HeartbeatWorker")
        hb_thread.start()

        while True:
            try:
                self.sync_cycle()
            except KeyboardInterrupt:
                log("Agent stopped by user.")
                break
            except Exception as e:
                log(f"Unexpected error during sync cycle: {e}", "ERROR")

            time.sleep(self.interval)

def main():
    parser = argparse.ArgumentParser(description="Lucent Universal Server Agent")
    parser.add_argument("--token", default=os.environ.get("TOKEN"), help="Secure Server Token from Lucent App")
    parser.add_argument("--server-id", default=os.environ.get("SERVER_ID"), help="Optional server identifier")
    parser.add_argument("--endpoint", default=os.environ.get("LUCENT_ENDPOINT", "http://127.0.0.1:10001"), help="Lucent Cloud Engine HTTP Endpoint")
    parser.add_argument("--path", default=os.environ.get("STORAGE_PATH"), help="Path to local directory or mount point to scan")
    parser.add_argument("--webdav", default=os.environ.get("WEBDAV_URL"), help="WebDAV base URL (e.g. http://ip:port/webdav)")
    parser.add_argument("--user", default=os.environ.get("WEBDAV_USER"), help="WebDAV username")
    parser.add_argument("--pass", dest="passwd", default=os.environ.get("WEBDAV_PASS"), help="WebDAV password")
    parser.add_argument("--interval", type=int, default=int(os.environ.get("SYNC_INTERVAL", 30)), help="Scan interval in seconds (default: 30)")
    parser.add_argument("--cache", default=os.environ.get("CACHE_PATH"), help="Custom path for .lucent_cache.json")

    args = parser.parse_args()

    if not args.token:
        print("[!] Error: Server token is required. Pass --token 'luc_tok_...' or set TOKEN environment variable.", file=sys.stderr)
        sys.exit(1)

    if not args.path and not args.webdav:
        print("[!] Error: Either --path <dir> or --webdav <url> must be specified.", file=sys.stderr)
        sys.exit(1)

    agent = LucentAgent(
        token=args.token,
        server_id=args.server_id,
        endpoint=args.endpoint,
        local_path=args.path,
        webdav_url=args.webdav,
        webdav_user=args.user,
        webdav_pass=args.passwd,
        interval=args.interval,
        cache_path=args.cache
    )
    agent.run()

if __name__ == "__main__":
    main()
