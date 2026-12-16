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

def get_collection(token, path):
    url = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents/{path}"
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}"})
    try:
        with urllib.request.urlopen(req) as resp:
            return json.load(resp).get("documents", [])
    except Exception as e:
        print(f"Error fetching {path}: {e}")
        return []

def main():
    api_key = get_api_key()
    token, uid = sign_in(api_key, "service@example.com", "CHANGE_ME")
    print(f"Authenticated as {uid}\n")

    servers = get_collection(token, "servers")
    print(f"=== SERVERS ({len(servers)}) ===")
    for s in servers:
        sid = s["name"].split("/")[-1]
        fields = s.get("fields", {})
        print(f"Server ID: {sid}")
        for k, v in fields.items():
            val = list(v.values())[0] if v else ""
            if "password" in k.lower():
                val = "[ENCRYPTED]"
            print(f"   {k}: {val}")
        print()

    invites = get_collection(token, "invitations")
    print(f"=== INVITATIONS ({len(invites)}) ===")
    for inv in invites:
        iid = inv["name"].split("/")[-1]
        fields = inv.get("fields", {})
        print(f"Invite ID: {iid}")
        for k, v in fields.items():
            val = list(v.values())[0] if v else ""
            if "password" in k.lower():
                val = "[ENCRYPTED]"
            print(f"   {k}: {val}")
        print()

if __name__ == "__main__":
    main()
