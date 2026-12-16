import urllib.request
import json
import os

with open('Video/google-services.json', 'r', encoding='utf-8') as f:
    key = json.load(f)['client'][0]['api_key'][0]['current_key']

# Sign in anonymously
auth_url = f"https://identitytoolkit.googleapis.com/v1/accounts:signUp?key={key}"
auth_payload = json.dumps({"returnSecureToken": True}).encode("utf-8")
req = urllib.request.Request(auth_url, data=auth_payload, headers={"Content-Type": "application/json"})

try:
    with urllib.request.urlopen(req) as resp:
        token = json.load(resp)["idToken"]
        print("Authenticated successfully with Firebase Auth.")

        srv_url = "https://firestore.googleapis.com/v1/projects/lucent-e0c06/databases/(default)/documents/servers"
        srv_req = urllib.request.Request(srv_url, headers={"Authorization": f"Bearer {token}"})
        with urllib.request.urlopen(srv_req) as sresp:
            docs = json.load(sresp).get("documents", [])
            print(f"Total server docs in Firestore: {len(docs)}")
            for d in docs:
                fields = d.get("fields", {})
                sid = fields.get("serverId", {}).get("stringValue", d["name"].split("/")[-1])
                name = fields.get("name", {}).get("stringValue", "")
                uri = fields.get("baseUri", {}).get("stringValue", "")
                admin = fields.get("ownerUid", {}).get("stringValue", fields.get("adminUid", {}).get("stringValue", "None"))
                adminEmails = [v.get("stringValue") for v in fields.get("adminEmails", {}).get("arrayValue", {}).get("values", [])]
                memberUids = [v.get("stringValue") for v in fields.get("memberUids", {}).get("arrayValue", {}).get("values", [])]
                print(f" - ID: {sid}")
                print(f"   Name: {name} | Admin: {admin} | AdminEmails: {adminEmails}")
                print(f"   BaseUri: {uri}")
                print(f"   MemberUids: {memberUids}")
                print()
except Exception as e:
    print("Error:", e)
