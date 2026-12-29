from pathlib import Path
import base64,hashlib,urllib.request,urllib.error,time
def fetch(url,timeout):
    for attempt in range(4):
        try:
            return urllib.request.urlopen(url,timeout=timeout)
        except urllib.error.HTTPError as exc:
            if exc.code not in (429,500,502,503,504) or attempt==3: raise
            time.sleep(2**attempt)
url="https://android.googlesource.com/platform/system/core/+/refs/tags/android-15.0.0_r1/libsync/include/"
for name in ("sync/sync.h","android/sync.h","ndk/sync.h"):
    data=base64.b64decode(fetch(url+name+"?format=TEXT",timeout=20).read(),validate=True)
    print("SYNC",name,hashlib.sha256(data).hexdigest())
    dst=Path("platform",name)
    dst.parent.mkdir(exist_ok=True,parents=True)
    if name=="sync/sync.h":
        assert data==b"../android/sync.h"
        dst.symlink_to(data.decode())
    else:dst.write_bytes(data)

url="https://android.googlesource.com/platform/system/core/+/refs/tags/android-15.0.0_r1/libcutils/include/cutils/log.h?format=TEXT"
data=base64.b64decode(fetch(url,timeout=20).read(),validate=True)
print("LOGHEADER",hashlib.sha256(data).hexdigest(),data[:40])
Path("platform/cutils/log.h").write_bytes(data)

for line in Path("driver.lock").read_text().splitlines():
    sha,name=line.split()
    if hashlib.sha256(str(Path(name).readlink()).encode() if Path(name).is_symlink() else Path(name).read_bytes()).hexdigest()!=sha:raise ValueError(name)
