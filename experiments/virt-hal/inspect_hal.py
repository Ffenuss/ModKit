# SPDX-License-Identifier: MIT
from discover import read
from pathlib import Path
import hashlib,base64,re,xml.etree.ElementTree as ET
tag="refs/tags/android-15.0.0_r1"
drm="6e158615ef02ea7b3da95ef8028ef3369125efca"
def fetch(repo,rev,path,expected=None):
    data=base64.b64decode(read(f"https://android.googlesource.com/{repo}/+/{rev}/{path}?format=TEXT"),validate=True)
    sha=hashlib.sha256(data).hexdigest()
    if expected:assert expected==sha,path
    else:print("MORE",sha,repo,rev,path)
    dst=Path("source",repo,path)
    dst.parent.mkdir(exist_ok=True,parents=True)
    dst.write_bytes(data)
    if path.endswith(".xml") and "compatibility_matrix" not in path:
        print("VINTF",path,ET.tostring(ET.fromstring(data),encoding="unicode").strip().replace("\n"," ")[:480])
    if path.endswith("Android.bp"):
        for block in re.findall(r'(?ms)^cc_(?:binary|library_shared|library|defaults)\s*\{(.*?)^\}',data.decode()):
            name=re.search(r'name:\s*"([^"]+)"',block)
            if name and any(x in name[1] for x in ("hwcomposer.drm_defaults","hwc3","mapper.minigbm","allocator-service","libimapper_providerutils")):
                print("DEPENDENCIES",name[1],re.findall(r'"([^"]+)"',"\n".join(re.findall(r'(?:shared_libs|static_libs|header_libs|defaults):\s*\[(.*?)\]',block,re.S))))
    return data

for row in Path("sources.lock").read_text().splitlines():
    sha,repo,rev,path=row.split()
    import time, urllib.error
    for attempt in range(4):
        try:
            fetch(repo,rev,path,sha)
            break
        except urllib.error.HTTPError as exc:
            if attempt==3 or exc.code not in (429,502,503,504):raise
            time.sleep(2**attempt)

root=Path('source/platform')
matrix=ET.parse(root/'hardware/interfaces/compatibility_matrices/compatibility_matrix.202404.xml').getroot()
assert matrix.get('level')=='202404'
with open("matrix.tsv","w") as out:
    print("format","name","versions","optional","interfaces","instances",sep="\t",file=out)
    for h in matrix.findall('hal'):
        fields=[h.get('format','hidl'),h.findtext('name'),','.join(v.text for v in h.findall('version')),h.get('optional','unspecified'),','.join(i.text for i in h.findall('interface/name')),','.join(i.text for i in h.findall('interface/instance')+h.findall('interface/regex-instance'))]
        print(*fields,sep="\t",file=out)
        if 'graphics.' in fields[1] or fields[3]!='true':print("FCM",*fields)
for path in (root/'external').rglob('*.xml'):
    h=ET.parse(path).find('hal')
    print("CANDIDATE",h.findtext('name'),h.findtext('version'),h.findtext('interface/instance'))
