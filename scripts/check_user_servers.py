import json, urllib.request

with open('Video/google-services.json') as f:
    key = json.load(f)['client'][0]['api_key'][0]['current_key']

req = urllib.request.Request('https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=' + key,
    data=json.dumps({'email': 'service@example.com', 'password': 'CHANGE_ME', 'returnSecureToken': True}).encode('utf-8'),
    headers={'Content-Type': 'application/json'})
token = json.load(urllib.request.urlopen(req))['idToken']

for u in ['itIgI6hRHIZ8naYh1QKEXVIFTDv2', 'DPWmrHqK0HMYj5VVfVFcUap107W2']:
    url = f'https://firestore.googleapis.com/v1/projects/lucent-e0c06/databases/(default)/documents/users/{u}/servers'
    req = urllib.request.Request(url, headers={'Authorization': f'Bearer {token}'})
    res = json.load(urllib.request.urlopen(req)).get('documents', [])
    print(f'User {u} servers ({len(res)}):')
    for d in res:
        sid = d['name'].split('/')[-1]
        fields = d.get('fields', {})
        base = fields.get('baseUri', {}).get('stringValue', '')
        name = fields.get('name', {}).get('stringValue', '')
        print(f'   {sid}: baseUri={base} name={name}')
