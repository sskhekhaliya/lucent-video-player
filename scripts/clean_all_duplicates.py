import json, urllib.request

PROJECT_ID = "lucent-e0c06"
CANONICAL_SERVER_ID = "srv_cdbd6c39a3d73035"
CANONICAL_BASE_URI = "webdav://your-server.example.com:10000/webdav/family_ott"
ADMIN_UID = "itIgI6hRHIZ8naYh1QKEXVIFTDv2"
MEMBER_UID = "DPWmrHqK0HMYj5VVfVFcUap107W2"

with open("Video/google-services.json") as f:
    key = json.load(f)["client"][0]["api_key"][0]["current_key"]

req = urllib.request.Request("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=" + key,
    data=json.dumps({"email": "service@example.com", "password": "CHANGE_ME", "returnSecureToken": True}).encode("utf-8"),
    headers={"Content-Type": "application/json"})
token = json.load(urllib.request.urlopen(req))["idToken"]

def delete_doc(path):
    url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/{path}"
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}"}, method="DELETE")
    try:
        urllib.request.urlopen(req)
        print(f"[+] Deleted: {path}")
    except Exception as e:
        print(f"[-] Delete error {path}: {e}")

def get_docs(path):
    url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/{path}?pageSize=300"
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}"})
    try:
        return json.load(urllib.request.urlopen(req)).get("documents", [])
    except Exception as e:
        print(f"[-] Get error {path}: {e}")
        return []

# 1. Fix root /servers/srv_cdbd6c39a3d73035 baseUri and path
patch_url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/servers/{CANONICAL_SERVER_ID}?updateMask.fieldPaths=baseUri&updateMask.fieldPaths=path&updateMask.fieldPaths=scheme"
patch_body = {
    "fields": {
        "baseUri": {"stringValue": CANONICAL_BASE_URI},
        "path": {"stringValue": "/webdav/family_ott"},
        "scheme": {"stringValue": "webdav"}
    }
}
req = urllib.request.Request(patch_url, data=json.dumps(patch_body).encode("utf-8"), headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"}, method="PATCH")
urllib.request.urlopen(req)
print(f"[+] Updated root /servers/{CANONICAL_SERVER_ID} with baseUri={CANONICAL_BASE_URI}")

# 2. Clean admin user servers: keep ONLY CANONICAL_SERVER_ID with CANONICAL_BASE_URI
admin_srvs = get_docs(f"users/{ADMIN_UID}/servers")
for s in admin_srvs:
    sid = s["name"].split("/")[-1]
    if sid != CANONICAL_SERVER_ID:
        delete_doc(f"users/{ADMIN_UID}/servers/{sid}")
    else:
        # Patch baseUri
        p_url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/users/{ADMIN_UID}/servers/{CANONICAL_SERVER_ID}?updateMask.fieldPaths=baseUri&updateMask.fieldPaths=path"
        p_body = {"fields": {"baseUri": {"stringValue": CANONICAL_BASE_URI}, "path": {"stringValue": "/webdav/family_ott"}}}
        req = urllib.request.Request(p_url, data=json.dumps(p_body).encode("utf-8"), headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"}, method="PATCH")
        urllib.request.urlopen(req)
        print(f"[+] Updated users/{ADMIN_UID}/servers/{CANONICAL_SERVER_ID} with baseUri={CANONICAL_BASE_URI}")

# 3. Clean member user servers: delete CANONICAL_SERVER_ID from member's user servers (they are members, not owners!)
member_srvs = get_docs(f"users/{MEMBER_UID}/servers")
for s in member_srvs:
    sid = s["name"].split("/")[-1]
    delete_doc(f"users/{MEMBER_UID}/servers/{sid}")

# 4. Clean root servers: ensure ONLY CANONICAL_SERVER_ID exists
all_srvs = get_docs("servers")
for s in all_srvs:
    sid = s["name"].split("/")[-1]
    if sid != CANONICAL_SERVER_ID:
        delete_doc(f"servers/{sid}")

print("\n=== CLOUD CLEANUP COMPLETE ===")
