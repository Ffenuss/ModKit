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
for file, expected in [(image,1314229765),(host,785835680),('BUILD_INFO',684784)]:
    h = hashlib.sha256()
    with urllib.request.urlopen(f'{base}/raw/{file}',timeout=90) as r, open(file,'xb') as out:
        while chunk := r.read(2**20):
            if out.tell()+len(chunk)>expected:
                raise ValueError(file)
            h.update(chunk)
            out.write(chunk)
        assert out.tell()==expected
    print('SHA256',h.hexdigest(),file)
with zipfile.ZipFile(image) as z:
    print('expanded',sum(e.file_size for e in z.infolist()))
    for e in z.infolist():
        if not re.fullmatch(r'[a-zA-Z0-9._/-]+',e.filename):
            raise ValueError('unexpected filename')
        if e.file_size>12*1024**3: raise ValueError('size')
        h=hashlib.sha256()
        with z.open(e) as src:
            magic=src.read(8)
            h.update(magic)
            while chunk := src.read(2**20):
                h.update(chunk)
        print('IMAGE',e.filename,e.file_size,magic.hex(),h.hexdigest())
with tarfile.open(host,'r|gz') as t:
    for e in t:
        if re.search(r'/(secure_env|assemble_cvd|launch_cvd|qemu-system-aarch64|avbtool|cvd|bootloader|.*[Ll][Ii][Cc][Ee][Nn][Ss][Ee].*|NOTICE.*)$',e.name):
            print('HOST',e.name,e.size)
