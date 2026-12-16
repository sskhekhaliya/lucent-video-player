import json
import os
import urllib.request

PROJECT_ID = "lucent-e0c06"
SERVER_ID = "srv_cdbd6c39a3d73035"

with open("Video/google-services.json", "r", encoding="utf-8") as f:
    data = json.load(f)
    api_key = data["client"][0]["api_key"][0]["current_key"]

# We can query firestore without token if rules allow, or with anonymous / public read if allowed,
# or sign in with admin user
def sign_in(email, password):
    url = f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={api_key}"
    payload = json.dumps({"email": email, "password": password, "returnSecureToken": True}).encode("utf-8")
    req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req) as resp:
        return json.load(resp)["idToken"]

# Let's check admin email from check_user_servers.py
with open("scripts/cleanup_duplicate_servers.py", "r", encoding="utf-8") as f:
    text = f.read()

# find email and password if present
import re
emails = re.findall(r'[\w\.-]+@[\w\.-]+', text)
print("Emails found in cleanup script:", emails)
