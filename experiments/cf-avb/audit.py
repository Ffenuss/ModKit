"""Read-only AOSP image provenance check, no signing, flashing or boot."""
from pathlib import Path
import subprocess as sp
import json
import hashlib
import re
import shutil

base = Path('home/cuttlefish/instances/cvd-1')
avb = Path('tools/bin/avbtool').resolve()
out = Path('audit')
out.mkdir()

def digest(path):
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()

def info(path):
    result = sp.run([avb, 'info_image', '--image', path],capture_output=True,text=True)
    print('INFO',path,digest(path),result.returncode)
    for line in result.stdout.splitlines():
        if re.match(r'\s*(Algorithm:|Public key \(sha1\):|Flags:|Chain Partition descriptor|Partition Name:|Rollback Index Location:|Hash algorithm:|Root Digest:)',line):
            print(line.strip())
    if result.returncode:
        print(result.stderr[-280:])

for path in sorted(Path('original').glob('vbmeta*.img')):
    info(path)
for name in ('boot','init_boot','vendor_boot','pvmfw'):
    shutil.copyfile('original/'+name+'.img',out/(name+'.img'))
for name in ('os_composite.img','persistent_composite.img'):
    disk = base/name
    print('DISK',name,digest(disk))
    parts = json.loads(sp.check_output(['sfdisk','-J',disk]))['partitiontable']
    assert parts['sectorsize']==512
    with disk.open('rb') as f:
        for e in parts['partitions']:
            label = e['name']
            if not re.fullmatch('[a-z0-9_]+',label): raise ValueError(label)
            if not label.startswith(('vbmeta','bootconfig','uboot_env','boot_','init_boot_','vendor_boot_','pvmfw_','super')): continue
            f.seek(e['start']*512)
            size = e['size']*512
            if label=='super':
                raw = out/'super.raw'
                sp.run(['simg2img','original/super.img',raw],check=True)
                with raw.open('rb') as src:
                    assert size>=raw.stat().st_size
                    while data := src.read(2**20):
                        assert data==f.read(len(data))
                print('SUPER exact raw payload',raw.stat().st_size,digest(raw))
                continue
            assert size<=128*2**20
            data=f.read(size)
            assert len(data)==size
            path=out/(label+'.bin')
            path.write_bytes(data)
            print('GPT',label,size,digest(path))
            if label.endswith(('_a','_b')):
                original=Path('original')/(label[:-2]+'.img')
                src=original.read_bytes()
                print('MATCH',label,data.startswith(src),'zero_tail',not any(data[len(src):]))
                if label.endswith('_a') and label.startswith('vbmeta'):
                    (out/original.name).write_bytes(data)
            elif label=='vbmeta':
                info(path)
            elif label=='bootconfig':
                for key in [b'verifiedbootstate',b'vbmeta.device_state',b'veritymode',b'force_normal_boot',b'selinux',b'hardware']:
                    match=re.search(rb'androidboot\.'+re.escape(key)+rb'=([\w-]+)',data)
                    print('BOOTCONFIG',key.decode(),match[1].decode() if match else 'not set here')
print('FIRMWARE',digest(Path('tools/etc/bootloader_aarch64/bootloader.qemu')))
lp = Path('tools/bin/lpunpack')
if lp.exists():
    sp.run([lp,out/'super.raw',out],check=True)
    for path in sorted(out.glob('*_a.img')):
        name=path.name[:-6]
        if name in ('system','system_dlkm','vendor','vendor_dlkm','product','system_ext','odm'):
            info(path)
            (out/(name+'.img')).symlink_to(path.name)
else:
    print('NO bundled lpunpack')
for path in sorted(out.glob('vbmeta*.img')):
    r=sp.run([avb,'verify_image','--image',path,'--follow_chain_partitions'],capture_output=True,text=True)
    print('VERIFY',path,r.returncode)
    print((r.stdout+r.stderr)[-1200:])
