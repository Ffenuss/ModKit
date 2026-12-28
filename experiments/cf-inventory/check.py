"""Read-only public metadata probe. No auth, cookies, binary installation or execution."""
import hashlib
import json
import re
import urllib.error
import urllib.parse
import urllib.request

branch = 'aosp-android-latest-release'
target = 'aosp_cf_arm64_only_phone-userdebug'
root = 'https://ci.android.com/builds'
src = 'https://raw.githubusercontent.com/google/android-cuttlefish/2d1688b55669b3d982b9e2f8cdce4276d6c90d73/'
prefix = 'base/cvd/cuttlefish/host/libs/vm_manager/'
for filename in ['qemu_manager.cpp', 'crosvm_manager.cpp']:
    with urllib.request.urlopen(src + prefix + filename, timeout=25) as r:
        data = r.read(500000)
        print(filename, hashlib.sha256(data).hexdigest())
        for line in data.decode().splitlines():
            if re.search('minigbm|rutabaga|x-gfxstream|virtio-gpu-asg|androidboot.hardware.hwcomposer.display_finder_mode|pflash', line):
                print(line.strip()[:150])

def inspect(url):
    try:
        with urllib.request.urlopen(url, timeout=25) as r:
            path = urllib.parse.urlsplit(r.url).path
            print(r.status, r.headers.get_content_type(), path[:145])
            data = r.read(2000000).decode('utf-8','replace')
            ids = set(re.findall(r'/submitted/([0-9]{7,10})/', path + data))
            print('build IDs in submitted paths', sorted(ids)[:4])
            for key in ['buildId','build_id','buildID','artifactName']:
                print(key, re.findall(key+r'[" :\\=]+([0-9]{7,10})', data)[:3])
            if r.headers.get_content_type() == 'application/json':
                print('keys', list(json.loads(data))[:12])
    except urllib.error.HTTPError as exc:
        print('HTTP', exc.code, urllib.parse.urlsplit(url).path[:120])
    except OSError as exc:
        print(type(exc).__name__)

inspect(f'{root}/latest/branches/{branch}/targets/{target}/view/BUILD_INFO')
inspect(f'{root}/latest/branches/{branch}/targets/{target}/')
inspect(f'https://androidbuildinternal.googleapis.com/android/internal/build/v3/builds?branch={branch}&target={target}&buildType=submitted&successful=true&maxResults=1')
