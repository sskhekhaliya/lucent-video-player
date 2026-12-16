import json
import sqlite3
import urllib.request
import urllib.error
import hashlib
import time

PROJECT_ID = "lucent-e0c06"
SERVER_ID = "srv_cdbd6c39a3d73035"
BASE_URI = "webdav://your-server.example.com:10000/webdav/family_ott"

def get_auth_token():
    with open("Video/google-services.json", "r", encoding="utf-8") as f:
        key = json.load(f)["client"][0]["api_key"][0]["current_key"]
    url = f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={key}"
    payload = json.dumps({"email": "service@example.com", "password": "CHANGE_ME", "returnSecureToken": True}).encode("utf-8")
    req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req) as resp:
        return json.load(resp)["idToken"]

def generate_file_id(relative_path):
    cleaned = ("/" + relative_path.replace("\\", "/").lstrip("/")).strip().lower()
    h = hashlib.md5(cleaned.encode("utf-8")).hexdigest()
    return f"file_{h}"

def backfill():
    token = get_auth_token()
    print("[*] Logged into Firebase successfully.")

    # Read all files from test_media.db
    conn = sqlite3.connect("test_media.db")
    c = conn.cursor()
    c.execute("SELECT _data, date_modified, date_added, _size FROM files WHERE media_type=3 AND date_modified > 0")
    db_rows = c.fetchall()
    print(f"[*] Found {len(db_rows)} media files in test_media.db.")

    writes = []
    updated_count = 0

    for data_uri, date_modified, date_added, size in db_rows:
        if not data_uri.startswith(BASE_URI):
            continue
        rel_path = data_uri[len(BASE_URI):]
        file_id = generate_file_id(rel_path)

        mtime_sec = int(date_modified)
        mtime_ms = mtime_sec * 1000
        sz = int(size) if size else 0

        fields = {
            "dateModified": {"integerValue": str(mtime_sec)},
            "dateAdded": {"integerValue": str(mtime_sec)},
            "serverCreatedAt": {"integerValue": str(mtime_ms)},
            "createdAt": {"integerValue": str(mtime_ms)}
        }
        mask = ["dateModified", "dateAdded", "serverCreatedAt", "createdAt"]
        if sz > 0:
            fields["size"] = {"integerValue": str(sz)}
            mask.append("size")

        doc_name = f"projects/{PROJECT_ID}/databases/(default)/documents/servers/{SERVER_ID}/files/{file_id}"
        write = {
            "update": {
                "name": doc_name,
                "fields": fields
            },
            "updateMask": {
                "fieldPaths": mask
            }
        }
        writes.append(write)

    print(f"[*] Prepared {len(writes)} file updates.")

    # Commit in batches of 200
    batch_size = 200
    for i in range(0, len(writes), batch_size):
        chunk = writes[i:i + batch_size]
        body = json.dumps({"writes": chunk}).encode("utf-8")
        url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents:commit"
        req = urllib.request.Request(url, data=body, headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(req) as resp:
                pass
            updated_count += len(chunk)
            print(f"  -> Committed batch {i // batch_size + 1}: {updated_count}/{len(writes)} files updated.")
        except Exception as e:
            print(f"  [!] Error committing batch {i // batch_size + 1}: {e}")

    print(f"[+] Successfully backfilled {updated_count} files in Firestore with server created timestamps and sizes!")

if __name__ == "__main__":
    backfill()
