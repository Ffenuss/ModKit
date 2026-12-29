"""Assemble a generic newc ramdisk. All ACK storage drivers are built in."""
from pathlib import Path
data=Path('ramdisk.cpio').read_bytes()
pos=0
out=bytearray()
omitted=[]
def align(n): return (n+3)&~3
while pos<len(data):
    if not data[pos]:
        pos+=1
        continue
    start=pos
    assert data[pos:pos+6] in (b'070701',b'070702')
    fields=[int(data[i:i+8],16) for i in range(pos+6,pos+110,8)]
    size,namelen=fields[6],fields[11]
    pos+=110
    assert namelen>0 and data[pos+namelen-1]==0
    name=data[pos:pos+namelen-1].decode().removeprefix('./')
    pos=align(align(pos+namelen)+size)
    assert pos<=len(data)
    if name.startswith('lib/modules/') or name=='lib/modules':
        omitted.append(name)
    else:
        out.extend(data[start:pos])
    if name=='TRAILER!!!':
        print('archive ends',pos)
        out.extend(bytes((-len(out))%512))
assert name=='TRAILER!!!' and not any(data[pos:])
assert any(x.endswith('/virtio_blk.ko') for x in omitted)
print('Excluded SDK module tree from derived generic ramdisk',omitted[:32])
Path('generic.cpio').write_bytes(out)
