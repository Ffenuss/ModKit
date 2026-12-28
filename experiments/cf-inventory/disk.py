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
    if h.hexdigest() != {"aosp_cf_arm64_only_phone-img-17174557.zip":"2e28335423abb020bba47a8c2f3836e59151e7dd0e56a727b58c4680f0e1c538","cvd-host_package.tar.gz":"9ed4d0968e8710300d2aef3c7b3d73228528a517e13956c4082ae77f732b9b1b","BUILD_INFO":"e4efaca401a0b37e6dcf0886ddafa665648865bf4b8fac3e4472b304a09b4fb4"}[file]:
        raise ValueError('archive hash')
    print('SHA256',h.hexdigest(),file)
import subprocess
import shutil
import struct

assets = Path('assets')
assets.mkdir()
with tarfile.open(host,'r:gz') as t:
    bios = t.extractfile('./etc/bootloader_aarch64/bootloader.qemu').read()
    if hashlib.sha256(bios).hexdigest() != 'd813f62aa0fe5f4ce0c560f56de8c5ed0a271719945efd8bb191820e3ddda0dd':
        raise ValueError('unexpected firmware')
    (assets/'cf.bin').write_bytes(bios)

# Disposable Android OS disk only. No synthesized boot policy or security state.
parts = []
mib = 1 << 20
with zipfile.ZipFile(image) as z:
    for name in ('misc','boot','init_boot','vendor_boot','vbmeta','vbmeta_system',
                 'vbmeta_system_dlkm','vbmeta_vendor_dlkm','pvmfw','super','metadata','userdata'):
        path = Path(name+'.img')
        if name in ('misc','metadata'):
            with path.open('xb') as out:
                out.truncate((4 if name=='misc' else 64)*mib)
        else:
            with z.open(path.name) as src, path.open('xb') as out:
                shutil.copyfileobj(src,out)
            if name in ('super','userdata'):
                raw = path.with_suffix('.raw')
                subprocess.run(['simg2img',path,raw],check=True)
                path = raw
        size = max(mib, ((path.stat().st_size+mib-1)//mib)*mib)
        for suffix in ([''] if name in ('misc','super','userdata','metadata') else ['_a','_b']):
            parts.append((name+suffix,path,size))
disk = Path('cf.raw')
with disk.open('xb') as out:
    out.truncate(sum(x[2] for x in parts)+2*mib)
layout = 'label: gpt\n' + ''.join(f'size={size//512},name={name}\n' for name,_,size in parts)
subprocess.run(['sfdisk',disk],input=layout,text=True,check=True)
entries = json.loads(subprocess.check_output(['sfdisk','-J',disk]))['partitiontable']['partitions']
assert len(entries)==len(parts)
with disk.open('r+b') as out:
    for e,(name,path,size) in zip(entries,parts):
        assert e['name']==name and e['size']*512 >= path.stat().st_size
        out.seek(e['start']*512)
        with path.open('rb') as src:
            while buf := src.read(mib):
                if buf.count(0)==len(buf): out.seek(len(buf),1)
                else: out.write(buf)
print('GPT size', disk.stat().st_size)
subprocess.run(['sha256sum',disk],check=True,stdout=open('disk.sha','w'))
