import sys
import xml.etree.ElementTree as ET

path = sys.argv[1]
tree = ET.parse(path)
for node in tree.iter():
    t = node.attrib.get('text', '')
    cd = node.attrib.get('content-desc', '')
    rid = node.attrib.get('resource-id', '')
    b = node.attrib.get('bounds', '')
    if t or cd or any(k in rid for k in ['infuse', 'star', 'download', 'episode', 'card']):
        print(f"{rid} | text='{t}' | desc='{cd}' | bounds={b}")
