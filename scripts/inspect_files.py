import json, os, urllib.request

with open('Video/google-services.json', 'r') as f:
    key = json.load(f)['client'][0]['api_key'][0]['current_key']

req = urllib.request.Request(f'https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={key}',
    data=json.dumps({'email': 'service@example.com', 'password': 'CHANGE_ME', 'returnSecureToken': True}).encode('utf-8'),
    headers={'Content-Type': 'application/json'})
with urllib.request.urlopen(req) as r:
    token = json.load(r)['idToken']

url = 'https://firestore.googleapis.com/v1/projects/lucent-e0c06/databases/(default)/documents/servers'
req = urllib.request.Request(url, headers={'Authorization': f'Bearer {token}'})
with urllib.request.urlopen(req) as r:
    servers = json.load(r).get('documents', [])

for s in servers:
    sid = s['name'].split('/')[-1]
    print('Server:', sid)
    furl = f'https://firestore.googleapis.com/v1/projects/lucent-e0c06/databases/(default)/documents/servers/{sid}/files?pageSize=15'
    freq = urllib.request.Request(furl, headers={'Authorization': f'Bearer {token}'})
    try:
        with urllib.request.urlopen(freq) as fr:
            docs = json.load(fr).get('documents', [])
            print('  Files count returned:', len(docs))
            for d in docs:
                flds = d.get('fields', {})
                doc_id = d['name'].split('/')[-1]
                type_val = flds.get('type', {}).get('stringValue', '')
                title_val = flds.get('title', {}).get('stringValue', '') or flds.get('name', {}).get('stringValue', '')
                show_id_val = flds.get('showOnlineId', {}).get('integerValue', '') or flds.get('show_id', {}).get('integerValue', '')
                rel_path = flds.get('relativePath', {}).get('stringValue', '')
                all_keys = list(flds.keys())
                print(f'    Doc: {doc_id} | type: {type_val} | title: {title_val} | showId: {show_id_val} | path: {rel_path}')
                print(f'      Keys: {all_keys}')
    except Exception as e:
        print('  Error fetching files:', e)
