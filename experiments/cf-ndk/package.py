"""No modification of host ELFs. Package only the secure_env DT_NEEDED closure."""
import hashlib
import re
from pathlib import Path
import subprocess
import tarfile
import urllib.request
base='https://ci.android.com/builds/submitted/17174557/aosp_cf_x86_64_only_phone-userdebug/latest/raw/'
for file,n,sha in [
    ('manifest_17174557.xml',5000000,'7517f70efaad9ec5c712d70ee8754df3496a9f46fc71843295128c8c2c310c62'),
    ('cvd-host_package.tar.gz',934332700,'d8e5dfa563ff838e4ab42240f79dd20d3bb3a6740be9b3e8dded56f91aca4d51')]:
    h=hashlib.sha256()
    with urllib.request.urlopen(base+file,timeout=100) as r,open(file,'xb') as dest:
        while b:=r.read(2**20):
            assert dest.tell()+len(b)<=n
            dest.write(b)
            h.update(b)
    assert h.hexdigest()==sha
    print('SHA256',file,sha)

dest=Path('lib/x86_64')
dest.mkdir(parents=True)
with tarfile.open('cvd-host_package.tar.gz','r:gz') as t:
    files={m.name.removeprefix('./'):m for m in t}
    pending=['bin/secure_env']
    seen=set()
    while pending:
        name=pending.pop()
        if name in seen: continue
        seen.add(name)
        if name not in files:
            print('ABSENT',name)
            continue
        data=t.extractfile(files[name]).read()
        assert data[:4]==bytes([127,69,76,70]) and data[18:20]==bytes([62,0])
        p=dest/('libsecureprobe.so' if name=='bin/secure_env' else Path(name).name)
        p.write_bytes(data)
        elf=subprocess.check_output(['readelf','-W','-l','-d',p],text=True)
        print('ELF',p.name,len(data),hashlib.sha256(data).hexdigest())
        if name=='bin/secure_env':
            print('INTERP',re.findall(r'Requesting program interpreter: ([^\]]+)',elf))
            print('RUNPATH',re.findall(r'Library runpath: \[([^\]]+)',elf))
        for dep in re.findall(r'Shared library: \[([^\]]+)\]',elf):
            assert re.fullmatch('[a-zA-Z0-9_+.-]+',dep)
            pending.append('lib64/'+dep)
