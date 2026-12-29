from pathlib import Path
import subprocess,os,hashlib
base=Path('images')
names='vbmeta boot init_boot vendor_boot system system_ext product vendor system_dlkm metadata userdata'.split()
assert set(n.split('/')[-1] for n in Path('bsp/fstab.virt').read_text().split() if n.startswith('/dev/block/by-name/'))==set(names[4:])
import sys
reserved={'boot':64*1048576,'vbmeta':65536} if sys.argv[1:]==['--reserve-boot'] else {}
if sys.argv[1:]==['--plan']:
    # Measured sector counts, run 52471000270. Empty disks only.
    reserved=dict(zip(names[:9],[512*n for n in (128,131072,131072,131072,1754544,398680,593768,131072,13896)],strict=True))
print('RESERVATIONS_ONLY',reserved)
sizes={p:(64 if p=='metadata' else 2048)*1048576 if p in names[-2:] else reserved[p] if p in reserved else (base/(p+'.img')).stat().st_size for p in names}
for instance in ('a','b'):
    disk=base/(instance+'.raw')
    with disk.open('xb') as out:out.truncate(sum(sizes.values())+32*1048576)
    opts=[]
    for i,p in enumerate(names,1):
        assert sizes[p]%512==0
        opts.extend([f'--new={i}:0:+{sizes[p]//512}',f'--change-name={i}:{p}'])
    subprocess.run(['/usr/sbin/sgdisk',*opts,str(disk)],check=True)
    with (Path("report")/("gpt-"+instance+".txt")).open('w') as out:
        subprocess.run(['/usr/sbin/sgdisk','-v','-p',str(disk)],stdout=out,check=True)
    import json
    table=json.loads(subprocess.check_output(['/usr/sbin/sfdisk','-J',str(disk)]))['partitiontable']
    assert table['label']=='gpt' and table['sectorsize']==512
    assert [(x['name'],512*x['size']) for x in table['partitions']]==list(sizes.items())
    if instance=='a':first=table
    else:
        assert first['id']!=table['id']
        assert not {x['uuid'] for x in first['partitions']}.intersection(x['uuid'] for x in table['partitions'])
    print('EMPTY_LAYOUT',instance,disk.stat().st_size,disk.stat().st_blocks*512)
assert not os.path.samefile(base/'a.raw',base/'b.raw')
