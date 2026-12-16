import sqlite3, json, urllib.request

conn = sqlite3.connect('device_media_full.db')
c = conn.cursor()
c.execute("SELECT _id, _data, bookmark, Archos_traktSeen, archos_hiddenbyuser FROM video WHERE _data LIKE '%Demon Slayer%' AND _data LIKE '%S01E01%'")
print('SQLITE Demon Slayer S01E01 before:', c.fetchone())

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
    if 'Demon Slayer' in str(fields) or 'Cruelty' in str(fields):
        print('FIRESTORE Demon Slayer before:', d['name'].split('/')[-1], fields)
