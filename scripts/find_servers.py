import glob

for f in glob.glob('Video/src/main/java/**/*.java', recursive=True):
    with open(f, 'r', encoding='utf-8', errors='ignore') as fp:
        for i, line in enumerate(fp, 1):
            if 'collection("servers")' in line:
                print(f'{f}:{i}: {line.strip()}')
