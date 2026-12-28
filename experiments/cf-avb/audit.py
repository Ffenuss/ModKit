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
                assert data.startswith(src) and not any(data[len(src):])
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
# AOSP liblp metadata_format.h, primary geometry and metadata slot 0.
# Only linear extents of a single device, exactly as in the pinned archive.
import struct
with raw.open('rb') as src:
    def read_at(pos,n):
        assert pos>=0 and n>=0 and pos+n<=raw.stat().st_size
        src.seek(pos)
        data=src.read(n)
        assert len(data)==n
        return data
    def checked(data,offset):
        assert hashlib.sha256(data[:offset]+bytes(32)+data[offset+32:]).digest()==data[offset:offset+32]
    geom=read_at(4096,52)
    assert struct.unpack_from('<II',geom)==(0x616c4467,52)
    checked(geom,8)
    limit=struct.unpack_from('<I',geom,40)[0]
    magic,major,minor,hs=struct.unpack('<IHHI',read_at(12288,12))
    assert magic==0x414c5030 and major==10 and hs in (128,256)
    header=read_at(12288,hs)
    checked(header,12)
    n=struct.unpack_from('<I',header,44)[0]
    assert hs+n<=limit<=2**24
    tables=read_at(12288+hs,n)
    assert hashlib.sha256(tables).digest()==header[48:80]
    po,pc,ps,eo,ec,es=struct.unpack_from('<IIIIII',header,80)
    assert ps==52 and es==24 and po+pc*ps<=n and eo+ec*es<=n
    for i in range(pc):
        label,flags,first,count,group=struct.unpack_from('<36sIIII',tables,po+i*ps)
        name=label.split(bytes(1),1)[0].decode()
        print('LP',name,first,count)
        if not name.endswith('_a'): continue
        assert re.fullmatch('[a-z0-9_]+',name) and first+count<=ec
        path=out/(name[:-2]+'.img')
        with path.open('xb') as dst:
            for index in range(first,first+count):
                sectors,kind,start,device=struct.unpack_from('<QIQI',tables,eo+es*index)
                assert kind==0 and device==0
                for j in range(0,sectors,2048):
                    dst.write(read_at(512*(start+j),512*min(2048,sectors-j)))
        info(path)

for required in ('system','system_dlkm','vendor_dlkm','product'):
    assert (out/(required+'.img')).stat().st_size > 0

persist=out/'persistent'
persist.mkdir()
for name in ('vbmeta','uboot_env','bootconfig'):
    (persist/(name+'.img')).symlink_to('../'+name+'.bin')
failed=[]
for path in [*sorted(out.glob('vbmeta*.img')),persist/'vbmeta.img']:
    r=sp.run([avb,'verify_image','--image',path,'--follow_chain_partitions'],capture_output=True,text=True)
    print('VERIFY',path,r.returncode)
    print((r.stdout+r.stderr)[-2200:])
    if r.returncode: failed.append(str(path))
if failed: raise SystemExit('verification failed: '+str(failed))
