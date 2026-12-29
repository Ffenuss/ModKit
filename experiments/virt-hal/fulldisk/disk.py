import json,subprocess as sp,hashlib
from pathlib import Path
parts=['boot','init_boot','vendor_boot','vbmeta','system','product','system_ext','system_dlkm','vendor','metadata','userdata']
sizes=[96,24,4,2]+[None]*5+[64,1024]
cmd=['/usr/sbin/sgdisk']
disk=Path('assets/good.raw')
sector=2048
for i,(name,mb) in enumerate(zip(parts,sizes),1):
    sz=mb*2048 if mb else Path(name+'.img').stat().st_size//512
    cmd+=['-n',f'{i}:{sector}:+{sz}','-c',f'{i}:{name}']
    sector=((sector+sz+2047)//2048)*2048
with disk.open('xb') as f: f.truncate((sector+2048)*512)
sp.run(cmd+[disk],check=True)
sp.run(['/usr/sbin/sgdisk','-v','-p',disk],check=True)
tab=json.loads(sp.check_output(['/usr/sbin/sfdisk','-J',disk]))['partitiontable']['partitions']
assert [p['name'] for p in tab]==parts and tab[3]['start']==256000
with disk.open('r+b') as out:
    for p in tab[:-1]:
        src=Path(p['name']+'.img')
        assert src.stat().st_size<=p['size']*512
        out.seek(p['start']*512)
        h=hashlib.sha256()
        with src.open('rb') as f:
            while b:=f.read(1048576):
                h.update(b)
                out.write(b)
        out.seek(p['start']*512)
        chk=hashlib.sha256()
        left=src.stat().st_size
        while left:
            b=out.read(min(left,1048576))
            assert b
            chk.update(b)
            left-=len(b)
        assert chk.digest()==h.digest()
        print('GPT_READBACK',src,h.hexdigest())
print('disk logical/allocated',disk.stat().st_size,disk.stat().st_blocks*512)
