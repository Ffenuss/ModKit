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

build = '17174557'
base = f'{root}/submitted/{build}/{target}/latest'
for file in ['BUILD_INFO',f'aosp_cf_arm64_only_phone-img-{build}.zip',f'aosp_cf_arm64_only_phone-{build}.zip','cvd-host_package.tar.gz']:
    for method in ['view','raw']:
        try:
            req = urllib.request.Request(f'{base}/{method}/{file}',headers={'Range':'bytes=0-1048575'})
            with urllib.request.urlopen(req,timeout=35) as r:
                print(method,file,r.status,r.headers.get_content_type(),r.headers.get('Content-Range'))
                data = r.read(1048576)
                if r.headers.get_content_type()=='text/html':
                    for line in data.decode().splitlines():
                        if re.search('artifactName|artifactSize|downloadUrl|signedUrl|downloadURL|artifactUrl|artifactPath|artifactInfo|artifactData|buildId|md5|sha256|artifact_id|artifact_name|artifact_size|buildArtifact|storage.googleapis',line,re.I):
                            print(re.sub(r'https?[^" ]+', '[URL]', line.strip())[:120])
                else:
                    print('zip magic',data.startswith(b'PK'))
        except urllib.error.HTTPError as e:
            print(method,file,e.code)
