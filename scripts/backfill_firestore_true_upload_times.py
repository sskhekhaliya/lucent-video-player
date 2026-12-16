import json
import urllib.request
import urllib.error
import re
from datetime import datetime

PROJECT_ID = "lucent-e0c06"
SERVER_ID = "srv_cdbd6c39a3d73035"

def get_auth_token():
    with open("Video/google-services.json", "r", encoding="utf-8") as f:
        key = json.load(f)["client"][0]["api_key"][0]["current_key"]
    url = f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={key}"
    payload = json.dumps({"email": "service@example.com", "password": "CHANGE_ME", "returnSecureToken": True}).encode("utf-8")
    req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req) as resp:
        return json.load(resp)["idToken"]

def run():
    token = get_auth_token()
    print("[*] Logged into Firebase successfully.")

    # 1. Fetch all documents in servers/{SERVER_ID}/files
    all_docs = []
    page_token = None
    while True:
        p_param = f"&pageToken={page_token}" if page_token else ""
        furl = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/servers/{SERVER_ID}/files?pageSize=300{p_param}"
        req = urllib.request.Request(furl, headers={"Authorization": f"Bearer {token}"})
        res = json.load(urllib.request.urlopen(req))
        all_docs.extend(res.get("documents", []))
        page_token = res.get("nextPageToken")
        if not page_token:
            break

    print(f"[*] Fetched {len(all_docs)} documents from Firestore.")

    writes = []
    show_max_ts = {} # show_online_id -> max_ts_sec

    # Find dummy empty docs to delete
    dummy_doc_ids = {"file_4627daeebb737af21a7e92a282274381", "file_868a0a55ad328c5502d603aa369ade38"}
    for d in all_docs:
        doc_name = d.get("name", "")
        doc_id = doc_name.split("/")[-1]
        if doc_id in dummy_doc_ids:
            writes.append({"delete": doc_name})
            print(f"  [-] Marked empty dummy doc for deletion: {doc_id}")

    # Process all file_* documents
    file_updates = 0
    for d in all_docs:
        doc_name = d.get("name", "")
        doc_id = doc_name.split("/")[-1]
        if not doc_id.startswith("file_") or doc_id in dummy_doc_ids:
            continue

        flds = d.get("fields", {})
        p = flds.get("relativePath", {}).get("stringValue", "")
        if not p:
            # Another empty doc?
            writes.append({"delete": doc_name})
            print(f"  [-] Marked empty doc without relativePath for deletion: {doc_id}")
            continue

        ct_str = d.get("createTime")
        dt_utc = datetime.fromisoformat(ct_str.replace("Z", "+00:00"))
        ts_sec = int(dt_utc.timestamp())

        # Specific adjustments:
        # 1. One Piece S01E03 and S01E08 touched during testing -> restore to Nov 20 17:24 UTC
        if "/Animes/One Piece (1999)/Season 01/" in p and ("S01E03" in p or "S01E08" in p):
            ts_sec = int(datetime.fromisoformat("2026-11-20T17:24:24+00:00").timestamp())
            print(f"  [~] Restored One Piece test file to original upload time: {p}")

        # 2. Black Swan touched during test -> set to user's exact upload time 2026-11-22 22:28 IST (16:58 UTC)
        if "Black Swan" in p or "black swan" in p.lower():
            ts_sec = int(datetime.fromisoformat("2026-11-22T16:58:00+00:00").timestamp())
            print(f"  [~] Set Black Swan to user exact upload time (2026-11-22 22:28 IST): {p}")

        ts_ms = ts_sec * 1000

        # Track show max timestamp if episode
        show_online_id = None
        if "showOnlineId" in flds:
            try:
                show_online_id = int(flds["showOnlineId"].get("integerValue", 0))
            except Exception:
                pass
        if show_online_id and show_online_id > 0:
            if show_online_id not in show_max_ts or ts_sec > show_max_ts[show_online_id]:
                show_max_ts[show_online_id] = ts_sec

        fields = {
            "createdAt": {"integerValue": str(ts_ms)},
            "serverCreatedAt": {"integerValue": str(ts_ms)},
            "dateAdded": {"integerValue": str(ts_sec)},
            "dateModified": {"integerValue": str(ts_sec)}
        }
        write = {
            "update": {
                "name": doc_name,
                "fields": fields
            },
            "updateMask": {
                "fieldPaths": ["createdAt", "serverCreatedAt", "dateAdded", "dateModified"]
            }
        }
        writes.append(write)
        file_updates += 1

    print(f"[*] Prepared {file_updates} media file updates. Found max timestamps for {len(show_max_ts)} shows.")

    # Process all show_* metadata documents
    show_updates = 0
    for d in all_docs:
        doc_name = d.get("name", "")
        doc_id = doc_name.split("/")[-1]
        if not doc_id.startswith("show_"):
            continue

        try:
            show_id = int(doc_id.replace("show_", ""))
        except Exception:
            continue

        max_ts_sec = show_max_ts.get(show_id)
        if not max_ts_sec:
            # Check createTime of the show doc itself
            ct_str = d.get("createTime")
            if ct_str:
                dt_utc = datetime.fromisoformat(ct_str.replace("Z", "+00:00"))
                max_ts_sec = int(dt_utc.timestamp())
            else:
                max_ts_sec = 1795000000

        max_ts_ms = max_ts_sec * 1000
        fields = {
            "createdAt": {"integerValue": str(max_ts_ms)},
            "serverCreatedAt": {"integerValue": str(max_ts_ms)},
            "dateAdded": {"integerValue": str(max_ts_sec)},
            "dateModified": {"integerValue": str(max_ts_sec)}
        }
        write = {
            "update": {
                "name": doc_name,
                "fields": fields
            },
            "updateMask": {
                "fieldPaths": ["createdAt", "serverCreatedAt", "dateAdded", "dateModified"]
            }
        }
        writes.append(write)
        show_updates += 1

    print(f"[*] Prepared {show_updates} show metadata updates. Total writes: {len(writes)}.")

    # Commit in batches of 200
    batch_size = 200
    committed = 0
    for i in range(0, len(writes), batch_size):
        chunk = writes[i:i + batch_size]
        body = json.dumps({"writes": chunk}).encode("utf-8")
        url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents:commit"
        req = urllib.request.Request(url, data=body, headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(req) as resp:
                pass
            committed += len(chunk)
            print(f"  -> Committed batch {i // batch_size + 1}: {committed}/{len(writes)} writes committed.")
        except Exception as e:
            print(f"  [!] Error committing batch {i // batch_size + 1}: {e}")
            raise e

    print(f"[+] Successfully backfilled all Firestore documents with true upload timestamps!")

if __name__ == "__main__":
    run()
