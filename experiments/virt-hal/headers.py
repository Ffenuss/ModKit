# Bounded dependency discovery, never substitute generated definitions.
import subprocess,sys,re,hashlib,urllib.request,urllib.error,base64
from pathlib import Path
import time
def read_url(url,timeout):
    for attempt in range(3):
        try:return urllib.request.urlopen(url,timeout=timeout).read(500000)
        except urllib.error.HTTPError as e:
            if attempt==2 or e.code not in (429,502,503):raise
            time.sleep(60 if e.code==429 else 3)
for row in Path("extra.lock").read_text().splitlines():
    sha,root,name=row.split()
    org,repo,base=root.split("/",2)
    url=f"https://android.googlesource.com/platform/{org}/{repo}/+/refs/tags/android-15.0.0_r1/{base}/{name}?format=TEXT"
    data=base64.b64decode(read_url(url,15),validate=True)
    if hashlib.sha256(data).hexdigest()!=sha:raise ValueError(name)
    dst=Path("platform",name)
    dst.parent.mkdir(parents=True,exist_ok=True)
    dst.write_bytes(data)

