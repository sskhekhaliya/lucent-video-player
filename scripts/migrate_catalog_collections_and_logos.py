import json
import os
import urllib.request
import urllib.error

PROJECT_ID = "lucent-e0c06"

def get_api_key():
    with open(os.path.join(os.path.dirname(__file__), "..", "Video", "google-services.json"), "r", encoding="utf-8") as f:
        data = json.load(f)
        return data["client"][0]["api_key"][0]["current_key"]

def sign_in(api_key, email, password):
    url = f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={api_key}"
    payload = json.dumps({"email": email, "password": password, "returnSecureToken": True}).encode("utf-8")
    req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req) as resp:
        data = json.load(resp)
        return data["idToken"], data["localId"]

def from_firestore_value(f):
    if not isinstance(f, dict):
        return f
    if "nullValue" in f:
        return None
    elif "booleanValue" in f:
        return bool(f["booleanValue"])
    elif "integerValue" in f:
        return int(f["integerValue"])
    elif "doubleValue" in f:
        return float(f["doubleValue"])
    elif "stringValue" in f:
        return str(f["stringValue"])
    elif "arrayValue" in f:
        vals = f.get("arrayValue", {}).get("values", [])
        return [from_firestore_value(x) for x in vals]
    elif "mapValue" in f:
        fields = f.get("mapValue", {}).get("fields", {})
        return {k: from_firestore_value(v) for k, v in fields.items()}
    return f

def to_firestore_value(v):
    if v is None:
        return {"nullValue": None}
    elif isinstance(v, bool):
        return {"booleanValue": v}
    elif isinstance(v, int):
        return {"integerValue": str(v)}
    elif isinstance(v, float):
        return {"doubleValue": v}
    elif isinstance(v, str):
        return {"stringValue": v}
    elif isinstance(v, list):
        return {"arrayValue": {"values": [to_firestore_value(x) for x in v]}}
    elif isinstance(v, dict):
        return {"mapValue": {"fields": {k: to_firestore_value(val) for k, val in v.items()}}}
    return {"stringValue": str(v)}

def list_all_catalog_docs(token):
    all_docs = []
    base_url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/catalog"
    page_token = None
    while True:
        url = f"{base_url}?pageSize=300"
        if page_token:
            url += f"&pageToken={page_token}"
        req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}"})
        try:
            with urllib.request.urlopen(req) as resp:
                data = json.load(resp)
                docs = data.get("documents", [])
                all_docs.extend(docs)
                page_token = data.get("nextPageToken")
                if not page_token:
                    break
        except Exception as e:
            print(f"[-] Error listing catalog: {e}")
            break
    return all_docs

def commit_writes(token, writes, chunk_size=200):
    commit_url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents:commit"
    total = len(writes)
    committed = 0
    for i in range(0, total, chunk_size):
        chunk = writes[i:i + chunk_size]
        body = json.dumps({"writes": chunk}).encode("utf-8")
        req = urllib.request.Request(commit_url, data=body, headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(req) as resp:
                committed += len(chunk)
                print(f"  [+] Committed {committed}/{total} writes...")
        except Exception as e:
            print(f"  [-] Failed committing batch: {e}")
            if hasattr(e, "read"):
                print(e.read().decode("utf-8"))
            raise
    return committed

def main(dry_run=True):
    print("==================================================")
    print(f"  Lucent Catalog Migration (DryRun = {dry_run})")
    print("==================================================")
    api_key = get_api_key()
    token, uid = sign_in(api_key, "service@example.com", "CHANGE_ME")
    print(f"[+] Authenticated as service admin (UID: {uid})")

    docs = list_all_catalog_docs(token)
    print(f"[+] Fetched {len(docs)} documents from /catalog")

    collections_found = {} # coll_id -> { name, posterPath, backdropPath, parts }
    writes = []
    cleaned_logos_count = 0
    migrated_collections_count = 0

    for doc in docs:
        full_name = doc["name"]
        doc_id = full_name.split("/")[-1]
        fields = doc.get("fields", {})

        # Convert doc fields to python dict
        data = {k: from_firestore_value(v) for k, v in fields.items()}
        needs_update = False

        # 1. Remove 'logos'
        if "logos" in data:
            del data["logos"]
            needs_update = True
            cleaned_logos_count += 1

        # 2. Check movie collections
        if doc_id.startswith("movie_"):
            m_online_id = data.get("id")
            if "belongsToCollection" in data:
                btc = data.pop("belongsToCollection")
                needs_update = True
                if isinstance(btc, dict) and btc.get("id"):
                    cid = int(btc["id"])
                    data["collectionId"] = cid
                    migrated_collections_count += 1
                    if cid not in collections_found:
                        collections_found[cid] = {
                            "id": cid,
                            "type": "collection",
                            "name": btc.get("name") or "",
                            "posterPath": btc.get("posterPath") or None,
                            "backdropPath": btc.get("backdropPath") or None,
                            "parts": []
                        }
                    if m_online_id and m_online_id not in collections_found[cid]["parts"]:
                        collections_found[cid]["parts"].append(m_online_id)
                else:
                    data["collectionId"] = None

        if needs_update:
            # We construct update write replacing document fields
            firestore_fields = {k: to_firestore_value(v) for k, v in data.items()}
            writes.append({
                "update": {
                    "name": full_name,
                    "fields": firestore_fields
                }
            })

    # 3. Add writes for collections
    print(f"\n[+] Extracted {len(collections_found)} distinct collection documents:")
    for cid, cinfo in collections_found.items():
        print(f"  - collection_{cid}: {cinfo['name']} (parts: {cinfo['parts']})")
        coll_doc_name = f"projects/{PROJECT_ID}/databases/(default)/documents/catalog/collection_{cid}"
        coll_fields = {k: to_firestore_value(v) for k, v in cinfo.items()}
        writes.append({
            "update": {
                "name": coll_doc_name,
                "fields": coll_fields
            }
        })

    print(f"\n[+] Summary of planned operations:")
    print(f"  - Docs to strip 'logos' from: {cleaned_logos_count}")
    print(f"  - Movies migrated from belongsToCollection -> collectionId: {migrated_collections_count}")
    print(f"  - New collection documents created in /catalog: {len(collections_found)}")
    print(f"  - Total writes to execute: {len(writes)}")

    if dry_run:
        print("\n[*] DRY RUN complete. No changes were committed to Firestore.")
    else:
        print("\n[*] Committing writes to Firestore...")
        commit_writes(token, writes)
        print("[+] Migration successfully completed!")

if __name__ == "__main__":
    import sys
    dry_run = "--execute" not in sys.argv
    main(dry_run=dry_run)
