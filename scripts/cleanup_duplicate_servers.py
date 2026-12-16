import json
import os
import urllib.request
import urllib.error

PROJECT_ID = "lucent-e0c06"
CANONICAL_SERVER_ID = "srv_cdbd6c39a3d73035"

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

def delete_document(token, doc_path):
    url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/{doc_path}"
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}"}, method="DELETE")
    try:
        with urllib.request.urlopen(req) as resp:
            print(f"[+] Deleted: {doc_path}")
    except Exception as e:
        print(f"[-] Error deleting {doc_path}: {e}")

def update_canonical_server(token, server_id):
    url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/servers/{server_id}?updateMask.fieldPaths=memberEmails&updateMask.fieldPaths=memberUids&updateMask.fieldPaths=streamerUsername&updateMask.fieldPaths=username"
    body = {
        "fields": {
            "memberEmails": {
                "arrayValue": {
                    "values": [{"stringValue": "laxmikhekhaliya@gmail.com"}]
                }
            },
            "memberUids": {
                "arrayValue": {
                    "values": [{"stringValue": "DPWmrHqK0HMYj5VVfVFcUap107W2"}]
                }
            },
            "streamerUsername": {
                "stringValue": "ssk"
            },
            "username": {
                "stringValue": "ssk"
            }
        }
    }
    req = urllib.request.Request(url, data=json.dumps(body).encode("utf-8"), headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"}, method="PATCH")
    try:
        with urllib.request.urlopen(req) as resp:
            print(f"[+] Canonical server {server_id} updated with memberEmails and streamerUsername.")
    except Exception as e:
        print(f"[-] Error updating {server_id}: {e}")

def list_servers(token):
    url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/servers"
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}"})
    try:
        with urllib.request.urlopen(req) as resp:
            return json.load(resp).get("documents", [])
    except Exception as e:
        print(f"[-] Error listing servers: {e}")
        return []

def main():
    api_key = get_api_key()
    token, uid = sign_in(api_key, "service@example.com", "CHANGE_ME")
    print(f"Authenticated as {uid}")

    # 1. Update canonical server
    update_canonical_server(token, CANONICAL_SERVER_ID)

    # 2. List all servers and delete duplicate orphaned servers
    servers = list_servers(token)
    print(f"Found {len(servers)} servers in Firestore.")
    for srv in servers:
        sid = srv["name"].split("/")[-1]
        if sid != CANONICAL_SERVER_ID:
            print(f"Removing duplicate server: {sid}")
            delete_document(token, f"servers/{sid}")

    # Also clean user servers collections for itIgI6hRHIZ8naYh1QKEXVIFTDv2 and DPWmrHqK0HMYj5VVfVFcUap107W2
    for user_uid in ["itIgI6hRHIZ8naYh1QKEXVIFTDv2", "DPWmrHqK0HMYj5VVfVFcUap107W2"]:
        url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/users/{user_uid}/servers"
        req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}"})
        try:
            with urllib.request.urlopen(req) as resp:
                docs = json.load(resp).get("documents", [])
                for d in docs:
                    s_id = d["name"].split("/")[-1]
                    if s_id != CANONICAL_SERVER_ID:
                        print(f"Removing duplicate user server: users/{user_uid}/servers/{s_id}")
                        delete_document(token, f"users/{user_uid}/servers/{s_id}")
        except Exception as e:
            print(f"Error listing user servers for {user_uid}: {e}")

    print("\nCloud cleanup and canonical server update done!")

if __name__ == "__main__":
    main()
