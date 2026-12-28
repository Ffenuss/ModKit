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
import os
import tarfile
import zipfile
from pathlib import Path

image = f'aosp_cf_arm64_only_phone-img-{build}.zip'
host = 'cvd-host_package.tar.gz'
for file, expected in [(host,785835680),('BUILD_INFO',684784)]:
    h = hashlib.sha256()
    with urllib.request.urlopen(f'{base}/raw/{file}',timeout=90) as r, open(file,'xb') as out:
        while chunk := r.read(2**20):
            if out.tell()+len(chunk)>expected:
                raise ValueError(file)
            h.update(chunk)
            out.write(chunk)
        assert out.tell()==expected
    print('SHA256',h.hexdigest(),file)
with tarfile.open(host,'r|gz') as t:
    for e in t:
        if re.search(r'bootloader|u-boot|qemu.*efi|/boot\.rom|/secure_env$|/assemble_cvd$|/qemu-system-aarch64$|/lib64/.*rutabaga|/qemu/share/.*arm.*fd',e.name,re.I) and e.isfile():
            b=t.extractfile(e).read()
            print('HOST',e.name,len(b),b[:8].hex(),b[18:20].hex(),hashlib.sha256(b).hexdigest())
for file in ['bootloader','u-boot.bin','bootloader.img','bootloader_virtio_arm64','misc_info.txt','android-info.txt']:
    try:
        with urllib.request.urlopen(f'{base}/raw/{file}',timeout=30) as r:
            b=r.read(2**24)
            print('ART',file,r.status,len(b),hashlib.sha256(b).hexdigest())
            if file=='android-info.txt': print(b.decode()[:180])
    except urllib.error.HTTPError as exc:
        print('ART',file,exc.code)
