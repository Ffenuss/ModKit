"""Verify upstream archives before staging any executable."""
from pathlib import Path
import subprocess
import zipfile
import hashlib
import urllib.error
import urllib.parse
import urllib.request

branch = 'aosp-android-latest-release'
target = 'aosp_cf_arm64_only_phone-userdebug'
root = 'https://ci.android.com/builds'
build = '17174557'
base = f'{root}/submitted/{build}/{target}/latest'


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
    if h.hexdigest() != {"aosp_cf_arm64_only_phone-img-17174557.zip":"2e28335423abb020bba47a8c2f3836e59151e7dd0e56a727b58c4680f0e1c538","cvd-host_package.tar.gz":"9ed4d0968e8710300d2aef3c7b3d73228528a517e13956c4082ae77f732b9b1b","BUILD_INFO":"e4efaca401a0b37e6dcf0886ddafa665648865bf4b8fac3e4472b304a09b4fb4"}[file]:
        raise ValueError('archive hash')
    print('SHA256',h.hexdigest(),file)

import re
import tarfile
import xml.etree.ElementTree as ET

with tarfile.open(host,'r:gz') as t:
    data=t.extractfile('./bin/secure_env').read()
    assert hashlib.sha256(data).hexdigest()=='d3dd54436d2b65ab08b28e90b59d8838a24ec23d9926a56df7f9cbda436cbc79'
    Path('secure_env.elf').write_bytes(data)
    for entry in t:
        if re.search(r'(oemlock|weaver|secure_env|libtpm|libcrypto.so|libc\.so)',entry.name,re.I):
            print('HOST',entry.name)
elf=subprocess.check_output(['readelf','-W','-h','-l','-d','-V','secure_env.elf'],text=True)
for line in elf.splitlines():
    if re.search('Machine:|interpreter:|NEEDED|Name: GLIBC_',line): print(line.strip())

info=Path('BUILD_INFO').read_text()
print('BUILD_INFO keys',re.findall(r'"([a-zA-Z_0-9]+)"\s*:',info)[:16])
for match in list(re.finditer(r'device/google/cuttlefish',info))[:2]:
    print('CF nearby revisions', re.findall('[0-9a-f]{40}',info[match.start()-145:match.end()+200]))
for filename in ['manifest_'+build+'.xml','manifest.xml']:
    try:
        with urllib.request.urlopen(base+'/raw/'+filename,timeout=30) as response:
            xml=response.read(5000000)
        print('MANIFEST',filename,hashlib.sha256(xml).hexdigest())
        for entry in ET.fromstring(xml).iter('project'):
            path=entry.get('path','')
            if path in ('device/google/cuttlefish','system/core','external/tpm2','hardware/interfaces','external/boringssl','system/keymaster','system/libbase','external/jsoncpp','external/protobuf'):
                print('PROJECT',path,entry.get('name'),entry.get('revision'))
    except urllib.error.HTTPError as exc:
        print(filename,exc.code)
