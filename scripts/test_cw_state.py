import sqlite3, subprocess, json, urllib.request

cmd = ['adb', 'exec-out', 'run-as', 'com.lucent.player', 'cat', 'databases/media.db']
res = subprocess.run(cmd, stdout=subprocess.PIPE)
with open('device_media_check.db', 'wb') as f:
    f.write(res.stdout)

conn = sqlite3.connect('device_media_check.db')
c = conn.cursor()
c.execute("SELECT _id, _data, bookmark, Archos_traktSeen, archos_hiddenbyuser FROM video WHERE _data LIKE '%Black Swan%'")
row = c.fetchone()
print('SQLITE Black Swan before:', row)

with open('Video/google-services.json') as f:
    key = json.load(f)['client'][0]['api_key'][0]['current_key']
req = urllib.request.Request('https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=' + key,
    data=json.dumps({'email': 'service@example.com', 'password': 'CHANGE_ME', 'returnSecureToken': True}).encode('utf-8'),
    headers={'Content-Type': 'application/json'})
token = json.load(urllib.request.urlopen(req))['idToken']
uid = 'itIgI6hRHIZ8naYh1QKEXVIFTDv2'

url = f'https://firestore.googleapis.com/v1/projects/lucent-e0c06/databases/(default)/documents/users/{uid}/profiles/default/watch_history'
req = urllib.request.Request(url, headers={'Authorization': f'Bearer {token}'})
docs = json.load(urllib.request.urlopen(req)).get('documents', [])
for d in docs:
    fields = {k: list(v.values())[0] for k, v in d.get('fields', {}).items()}
    if 'Black Swan' in str(fields):
        print('FIRESTORE Black Swan before:', d['name'].split('/')[-1], fields)
