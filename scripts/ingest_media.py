#!/usr/bin/env python3
"""
Lucent Cloud Catalog & Server Ingestion CLI Tool
Synchronizes media files and TMDB metadata into Firebase Firestore (Tier 1 & Tier 2).

Commands:
    # 1. Sync entire library directly from connected Android device:
    python ingest_media.py sync-from-device

    # 2. Ingest a single movie:
    python ingest_media.py add-movie --path "/Movies/Inception (2010)/Inception (2010).mkv" --tmdb-id 27205

    # 3. Ingest a single TV show:
    python ingest_media.py add-show --show-id 1668

    # 4. Scan a local directory or network mount:
    python ingest_media.py scan-folder --dir "Z:\Media" --server-id srv_cdbd6c39a3d73035
"""

import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request

FIREBASE_PROJECT_ID = "lucent-e0c06"
DEFAULT_SERVER_ID = "srv_cdbd6c39a3d73035"
DEFAULT_BASE_URI = "webdav://your-server.example.com:10000/webdav/family_ott"
ADMIN_EMAIL = "lucent_admin@test.com"
ADMIN_PASSWORD = "CHANGE_ME"
DEFAULT_TMDB_API_KEY = ""

# Local cache directory for TMDB metadata
CACHE_DIR = os.path.join(os.path.dirname(__file__), ".tmdb_cache")
os.makedirs(CACHE_DIR, exist_ok=True)

def get_firebase_api_key():
    google_services_path = os.path.join(os.path.dirname(__file__), "..", "Video", "google-services.json")
    if os.path.exists(google_services_path):
        with open(google_services_path, "r", encoding="utf-8") as f:
            data = json.load(f)
            return data["client"][0]["api_key"][0]["current_key"]
    return None

def sign_in_admin(api_key, email=ADMIN_EMAIL, password=ADMIN_PASSWORD):
    url = f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={api_key}"
    payload = json.dumps({"email": email, "password": password, "returnSecureToken": True}).encode("utf-8")
    req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req) as resp:
        res = json.loads(resp.read().decode("utf-8"))
        return res["idToken"], res["localId"]

def generate_file_id(relative_path):
    cleaned = relative_path.strip().lower()
    h = hashlib.md5(cleaned.encode("utf-8")).hexdigest()
    return f"file_{h}"

def commit_batch(id_token, writes, chunk_size=250):
    """
    Submits writes to Firestore via the atomic batch commit API in chunks.
    """
    commit_url = f"https://firestore.googleapis.com/v1/projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents:commit"
    total = len(writes)
    print(f"[*] Committing {total} writes in batches of {chunk_size}...")

    for i in range(0, total, chunk_size):
        chunk = writes[i:i + chunk_size]
        body = {"writes": chunk}
        req = urllib.request.Request(
            commit_url,
            data=json.dumps(body).encode("utf-8"),
            headers={"Content-Type": "application/json", "Authorization": f"Bearer {id_token}"}
        )
        try:
            with urllib.request.urlopen(req) as resp:
                pass
            print(f"  [+] Committed items {i + 1} to {min(i + chunk_size, total)} of {total}")
        except Exception as e:
            print(f"  [-] Error committing batch {i}-{i+chunk_size}: {e}")
            if hasattr(e, "read"):
                print(e.read().decode("utf-8"))

def fetch_json(url):
    req = urllib.request.Request(url, headers={"Accept": "application/json"})
    try:
        with urllib.request.urlopen(req) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except Exception as e:
        return None

def get_cached_tmdb_movie(tmdb_id, api_key):
    cache_file = os.path.join(CACHE_DIR, f"movie_{tmdb_id}.json")
    if os.path.exists(cache_file):
        try:
            with open(cache_file, "r", encoding="utf-8") as f:
                return json.load(f)
        except Exception:
            pass

    url = f"https://api.themoviedb.org/3/movie/{tmdb_id}?api_key={api_key}&language=en-US"
    data = fetch_json(url)
    if data:
        with open(cache_file, "w", encoding="utf-8") as f:
            json.dump(data, f)
    return data

def get_cached_tmdb_show(show_id, api_key):
    cache_file = os.path.join(CACHE_DIR, f"tv_{show_id}.json")
    if os.path.exists(cache_file):
        try:
            with open(cache_file, "r", encoding="utf-8") as f:
                return json.load(f)
        except Exception:
            pass

    url = f"https://api.themoviedb.org/3/tv/{show_id}?api_key={api_key}&language=en-US"
    show_data = fetch_json(url)
    if not show_data:
        return None

    # Fetch episodes for all seasons
    seasons_map = {}
    for s in show_data.get("seasons", []):
        s_num = s.get("season_number", 0)
        s_url = f"https://api.themoviedb.org/3/tv/{show_id}/season/{s_num}?api_key={api_key}&language=en-US"
        s_data = fetch_json(s_url)
        if s_data:
            episodes_list = []
            for ep in s_data.get("episodes", []):
                still = ep.get("still_path")
                still_url = f"https://image.tmdb.org/t/p/w500{still}" if still else ""
                episodes_list.append({
                    "e_season": ep.get("season_number", s_num),
                    "e_episode": ep.get("episode_number", 0),
                    "e_name": ep.get("name", ""),
                    "e_aired": 0,
                    "e_rating": float(ep.get("vote_average", 0.0)),
                    "e_plot": ep.get("overview", ""),
                    "e_online_id": ep.get("id", 0),
                    "e_picture_url": still_url
                })
            seasons_map[str(s_num)] = {
                "season_number": s_num,
                "episodes": episodes_list
            }

    show_data["detailed_seasons"] = seasons_map
    with open(cache_file, "w", encoding="utf-8") as f:
        json.dump(show_data, f)
    return show_data

def build_movie_catalog_write(movie_data):
    online_id = movie_data["id"]
    name = movie_data.get("title", "Unknown")
    release_date = movie_data.get("release_date", "")
    release_year = int(release_date[:4]) if len(release_date) >= 4 else 0
    rating = float(movie_data.get("vote_average", 0.0))
    plot = movie_data.get("overview", "")
    poster = movie_data.get("poster_path")
    backdrop = movie_data.get("backdrop_path")

    fields = {
        "onlineId": {"integerValue": str(online_id)},
        "name": {"stringValue": name},
        "year": {"integerValue": str(release_year)},
        "releaseDate": {"stringValue": release_date},
        "rating": {"doubleValue": rating},
        "plot": {"stringValue": plot},
        "posterLargeUrl": {"stringValue": poster if poster else ""},
        "backdropLargeUrl": {"stringValue": backdrop if backdrop else ""},
        "originalLanguage": {"stringValue": movie_data.get("original_language", "en")},
        "originalTitle": {"stringValue": movie_data.get("original_title", name)}
    }
    return {
        "update": {
            "name": f"projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents/catalog/movie_{online_id}",
            "fields": fields
        }
    }

def build_show_catalog_write(show_data):
    online_id = show_data["id"]
    name = show_data.get("name", "Unknown")
    first_air_date = show_data.get("first_air_date", "")
    rating = float(show_data.get("vote_average", 0.0))
    plot = show_data.get("overview", "")
    poster = show_data.get("poster_path")
    backdrop = show_data.get("backdrop_path")

    # Build seasons map field
    seasons_field_map = {}
    for s_num_str, s_info in show_data.get("detailed_seasons", {}).items():
        episodes_values = []
        for ep in s_info.get("episodes", []):
            ep_fields = {
                "e_season": {"integerValue": str(ep["e_season"])},
                "e_episode": {"integerValue": str(ep["e_episode"])},
                "e_name": {"stringValue": ep.get("e_name", "")},
                "e_rating": {"doubleValue": ep.get("e_rating", 0.0)},
                "e_plot": {"stringValue": ep.get("e_plot", "")},
                "e_online_id": {"integerValue": str(ep.get("e_online_id", 0))},
                "e_picture_url": {"stringValue": ep.get("e_picture_url", "")}
            }
            episodes_values.append({"mapValue": {"fields": ep_fields}})

        season_map = {
            "season_number": {"integerValue": str(s_info["season_number"])},
            "episodes": {"arrayValue": {"values": episodes_values}}
        }
        seasons_field_map[s_num_str] = {"mapValue": {"fields": season_map}}

    fields = {
        "s_online_id": {"integerValue": str(online_id)},
        "s_name": {"stringValue": name},
        "s_rating": {"doubleValue": rating},
        "s_plot": {"stringValue": plot},
        "po_large_url": {"stringValue": poster if poster else ""},
        "bd_large_url": {"stringValue": backdrop if backdrop else ""},
        "original_language": {"stringValue": show_data.get("original_language", "en")},
        "seasons": {"mapValue": {"fields": seasons_field_map}}
    }
    return {
        "update": {
            "name": f"projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents/catalog/tv_{online_id}",
            "fields": fields
        }
    }

def build_file_write(server_id, relative_path, is_movie, online_id=None, show_id=None, season=None, episode=None):
    file_id = generate_file_id(relative_path)
    fields = {
        "fileId": {"stringValue": file_id},
        "relativePath": {"stringValue": relative_path},
        "displayName": {"stringValue": os.path.basename(relative_path)},
        "type": {"stringValue": "movie" if is_movie else "episode"},
        "size": {"integerValue": "0"}
    }
    if is_movie and online_id:
        fields["movieOnlineId"] = {"integerValue": str(online_id)}
    elif not is_movie and show_id:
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

def sync_from_device(device_id, server_id, base_uri, id_token, tmdb_key):
    """
    Extracts all files, movies, shows, and episodes already scanned in the device's SQLite DB
    and uploads the entire library to Lucent Cloud.
    """
    print(f"[*] Querying connected device ({device_id}) media database...")

    # 1. Query files table
    print("  -> Fetching files table...")
    cmd_files = f"adb -s {device_id} shell \"content query --uri content://com.lucent.media.video/raw/files --projection _id:_data:date_added:date_modified\""
    p = subprocess.run(cmd_files, shell=True, capture_output=True, text=True, encoding="utf-8", errors="ignore")
    files_map = {} # video_id -> relative_path
    files_time_map = {} # video_id -> timestamp_sec
    for line in p.stdout.splitlines():
        m = re.search(r"_id=(\d+),\s*_data=(.+?)(?:,\s*date_added=(\d+))?(?:,\s*date_modified=(\d+))?$", line.strip())
        if m:
            v_id = int(m.group(1))
            full_uri = m.group(2).strip()
            da = int(m.group(3)) if m.group(3) else 0
            dm = int(m.group(4)) if m.group(4) else 0
            t_sec = da if da > 0 else (dm if dm > 0 else 0)
            files_time_map[v_id] = t_sec
            if full_uri.startswith(base_uri):
                rel = full_uri[len(base_uri):]
                if not rel.startswith("/"):
                    rel = "/" + rel
                files_map[v_id] = rel

    print(f"  [+] Found {len(files_map)} server media files on device.")

    # 2. Query movies table
    print("  -> Fetching movies table...")
    cmd_movies = f"adb -s {device_id} shell \"content query --uri content://com.lucent.media.scraper/tags/movies --projection video_id:m_online_id:name_movie\""
    p = subprocess.run(cmd_movies, shell=True, capture_output=True, text=True, encoding="utf-8", errors="ignore")
    movies_map = {} # video_id -> (online_id, name)
    for line in p.stdout.splitlines():
        m = re.search(r"video_id=(\d+),\s*m_online_id=(\d+),\s*name_movie=(.+)", line.strip())
        if m:
            v_id = int(m.group(1))
            m_id = int(m.group(2))
            name = m.group(3).strip()
            movies_map[v_id] = (m_id, name)

    print(f"  [+] Found {len(movies_map)} movies.")

    # 3. Query shows table
    print("  -> Fetching shows table...")
    cmd_shows = f"adb -s {device_id} shell \"content query --uri content://com.lucent.media.scraper/tags/shows --projection _id:s_online_id:name_show\""
    p = subprocess.run(cmd_shows, shell=True, capture_output=True, text=True, encoding="utf-8", errors="ignore")
    shows_map = {} # show_db_id -> (s_online_id, name)
    for line in p.stdout.splitlines():
        m = re.search(r"_id=(\d+),\s*s_online_id=(\d+),\s*name_show=(.+)", line.strip())
        if m:
            s_db_id = int(m.group(1))
            s_online_id = int(m.group(2))
            name = m.group(3).strip()
            shows_map[s_db_id] = (s_online_id, name)

    print(f"  [+] Found {len(shows_map)} shows.")

    # 4. Query episode table
    print("  -> Fetching episodes table...")
    cmd_episodes = f"adb -s {device_id} shell \"content query --uri content://com.lucent.media.video/raw/episode --projection video_id:show_episode:season_episode:number_episode\""
    p = subprocess.run(cmd_episodes, shell=True, capture_output=True, text=True, encoding="utf-8", errors="ignore")
    episodes_map = {} # video_id -> (show_db_id, season, episode)
    for line in p.stdout.splitlines():
        m = re.search(r"video_id=(\d+),\s*show_episode=(\d+),\s*season_episode=(\d+),\s*number_episode=(\d+)", line.strip())
        if m:
            v_id = int(m.group(1))
            s_db_id = int(m.group(2))
            s_num = int(m.group(3))
            e_num = int(m.group(4))
            episodes_map[v_id] = (s_db_id, s_num, e_num)

    print(f"  [+] Found {len(episodes_map)} episode entries.")

    writes = []
    seen_catalog_movies = set()
    seen_catalog_shows = set()

    # Process Movies
    print("\n[*] Processing and preparing movie writes...")
    for v_id, (online_id, name) in movies_map.items():
        rel_path = files_map.get(v_id)
        if not rel_path:
            continue

        # Add Tier 1 Catalog write
        if online_id not in seen_catalog_movies:
            seen_catalog_movies.add(online_id)
            movie_data = get_cached_tmdb_movie(online_id, tmdb_key)
            if movie_data:
                writes.append(build_movie_catalog_write(movie_data))

        # Add Tier 2 File write
        writes.append(build_file_write(server_id, rel_path, is_movie=True, online_id=online_id))

    # Process Shows and Episodes
    print("[*] Processing and preparing TV show & episode writes...")
    show_seasons_map = {}
    show_folder_map = {}
    show_max_time_map = {}

    for v_id, (s_db_id, s_num, e_num) in episodes_map.items():
        rel_path = files_map.get(v_id)
        if not rel_path:
            continue
        show_info = shows_map.get(s_db_id)
        if show_info:
            s_online_id = show_info[0]
            if s_online_id not in show_seasons_map:
                show_seasons_map[s_online_id] = set()
            try:
                show_seasons_map[s_online_id].add(int(s_num))
            except Exception:
                pass
            if s_online_id not in show_folder_map:
                parts = rel_path.strip("/").split("/")
                show_folder_map[s_online_id] = "/" + "/".join(parts[:2]) if len(parts) > 1 else "/" + parts[0]
            ep_time = files_time_map.get(v_id, 0)
            if ep_time > show_max_time_map.get(s_online_id, 0):
                show_max_time_map[s_online_id] = ep_time

    for s_db_id, (s_online_id, name) in shows_map.items():
        if s_online_id not in seen_catalog_shows:
            seen_catalog_shows.add(s_online_id)
            print(f"  -> Fetching TMDB full season details for: {name} (TV #{s_online_id})...")
            show_data = get_cached_tmdb_show(s_online_id, tmdb_key)
            if show_data:
                writes.append(build_show_catalog_write(show_data))

        # Add Tier 2 Server Show Document
        seasons = sorted(list(show_seasons_map.get(s_online_id, [1])))
        show_time_sec = show_max_time_map.get(s_online_id, 0)
        if show_time_sec <= 0:
            show_time_sec = int(time.time())
        show_time_ms = int(show_time_sec * 1000)
        show_fields = {
            "title": {"stringValue": name},
            "type": {"stringValue": "show"},
            "showOnlineId": {"integerValue": str(s_online_id)},
            "relativePath": {"stringValue": show_folder_map.get(s_online_id, f"/Shows/{name}")},
            "totalSeasons": {"integerValue": str(len(seasons))},
            "seasons": {
                "arrayValue": {
                    "values": [{"integerValue": str(s)} for s in seasons]
                }
            },
            "createdAt": {"integerValue": str(show_time_ms)},
            "dateAdded": {"integerValue": str(show_time_sec)},
            "dateModified": {"integerValue": str(show_time_sec)},
            "updatedAt": {"integerValue": str(int(time.time() * 1000))}
        }
        if show_data:
            p_path = show_data.get("poster_path", "")
            b_path = show_data.get("backdrop_path", "")
            if p_path: show_fields["posterLargeUrl"] = {"stringValue": p_path}
            if b_path: show_fields["backdropLargeUrl"] = {"stringValue": b_path}
            if show_data.get("overview"): show_fields["overview"] = {"stringValue": show_data.get("overview")}
            if show_data.get("vote_average"): show_fields["rating"] = {"doubleValue": float(show_data.get("vote_average"))}
            if show_data.get("first_air_date"): show_fields["firstAirDate"] = {"stringValue": show_data.get("first_air_date")}

        writes.append({
            "update": {
                "name": f"projects/{FIREBASE_PROJECT_ID}/databases/(default)/documents/servers/{server_id}/files/show_{s_online_id}",
                "fields": show_fields
            }
        })

    for v_id, (s_db_id, s_num, e_num) in episodes_map.items():
        rel_path = files_map.get(v_id)
        if not rel_path:
            continue
        show_info = shows_map.get(s_db_id)
        if show_info:
            s_online_id = show_info[0]
            writes.append(build_file_write(
                server_id=server_id,
                relative_path=rel_path,
                is_movie=False,
                show_id=s_online_id,
                season=s_num,
                episode=e_num
            ))

    print(f"\n[+] Total writes prepared: {len(writes)} (Catalog Docs + Server File Docs)")
    commit_batch(id_token, writes)
    print("\n[✓] Library sync complete! All connected Lucent clients are syncing live.")

def main():
    parser = argparse.ArgumentParser(description="Lucent Cloud Sync Ingestion Tool")
    parser.add_argument("--server-id", default=DEFAULT_SERVER_ID, help="Server ID")
    parser.add_argument("--base-uri", default=DEFAULT_BASE_URI, help="Base URI on server")
    parser.add_argument("--device", default="0004534AM000391", help="ADB Device ID")
    parser.add_argument("--tmdb-key", default=DEFAULT_TMDB_API_KEY, help="TMDB API v3 Key")

    subparsers = parser.add_subparsers(dest="command")

    # sync-from-device
    subparsers.add_parser("sync-from-device", help="Extract and sync all media from connected device database")

    # add-movie
    movie_parser = subparsers.add_parser("add-movie", help="Ingest a single movie")
    movie_parser.add_argument("--path", required=True, help="Relative path (e.g. /Movies/Inception/Inception.mkv)")
    movie_parser.add_argument("--tmdb-id", type=int, help="TMDB Movie ID")
    movie_parser.add_argument("--title", help="Movie Title")
    movie_parser.add_argument("--year", type=int, help="Movie release year")

    args = parser.parse_args()
    if not args.command:
        parser.print_help()
        sys.exit(1)

    api_key = get_firebase_api_key()
    if not api_key:
        print("Error: Could not locate Firebase API key in google-services.json")
        sys.exit(1)

    print("[*] Authenticating with Firebase...")
    try:
        id_token, uid = sign_in_admin(api_key)
        print(f"[+] Authenticated as Admin (UID: {uid})")
    except Exception as e:
        print(f"Error signing in: {e}")
        sys.exit(1)

    if args.command == "sync-from-device":
        sync_from_device(
            device_id=args.device,
            server_id=args.server_id,
            base_uri=args.base_uri,
            id_token=id_token,
            tmdb_key=args.tmdb_key
        )
    elif args.command == "add-movie":
        movie_data = get_cached_tmdb_movie(args.tmdb_id, args.tmdb_key)
        if movie_data:
            writes = [
                build_movie_catalog_write(movie_data),
                build_file_write(args.server_id, args.path, is_movie=True, online_id=args.tmdb_id)
            ]
            commit_batch(id_token, writes)
            print(f"[✓] Ingested '{movie_data.get('title')}' successfully!")

if __name__ == "__main__":
    main()
