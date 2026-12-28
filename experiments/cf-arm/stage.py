"""Verify upstream archives before staging any executable."""
from pathlib import Path
import subprocess
import zipfile
import hashlib
import os

import hashlib
import json
import re
import urllib.error
import urllib.parse
import urllib.request

branch = 'aosp-android-latest-release'
target = 'aosp_cf_arm64_only_phone-userdebug'
root = 'https://ci.android.com/builds'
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

for d in ('original','work','tools','home'):
    Path(d).mkdir()
with zipfile.ZipFile(image) as z:
    for info in z.infolist():
        assert Path(info.filename).name == info.filename
        z.extract(info,'original')
subprocess.run(['tar','--no-same-owner','-xzf',host,'-C','tools'],check=True)
subprocess.run(['cp','-a','--reflink=auto','original/.','work/'],check=True)
with open('original.sha','w') as out:
    subprocess.run(['sha256sum',*sorted(Path('original').iterdir())],stdout=out,check=True)
for n in ('assemble_cvd','secure_env','launch_cvd'):
    subprocess.run(['file','-L','tools/bin/'+n],check=True)
