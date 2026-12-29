from pathlib import Path
import subprocess,os,hashlib
base=Path('images')
names='vbmeta boot init_boot vendor_boot system system_ext product vendor system_dlkm metadata userdata'.split()
assert set(n.split('/')[-1] for n in Path('bsp/fstab.virt').read_text().split() if n.startswith('/dev/block/by-name/'))==set(names[4:])
import sys
reserved={'boot':64*1048576,'vbmeta':65536} if sys.argv[1:]==['--reserve-boot'] else {}
print('RESERVATIONS_ONLY',reserved)
sizes={p:(64 if p=='metadata' else 2048)*1048576 if p in names[-2:] else reserved[p] if p in reserved else (base/(p+'.img')).stat().st_size for p in names}
for instance in ('a','b'):
    disk=base/(instance+'.raw')
    with disk.open('xb') as out:out.truncate(sum(sizes.values())+32*1048576)
    opts=[]
    for i,p in enumerate(names,1):
        assert sizes[p]%512==0
        opts.extend([f'-n{i}:0:+{sizes[p]//512}',f'-c{i}:{p}'])
    subprocess.run(['sgdisk',*opts,str(disk)],check=True)
    with (Path("report")/("gpt-"+instance+".txt")).open('w') as out:
        subprocess.run(['sgdisk','-v','-p',str(disk)],stdout=out,check=True)
    print('EMPTY_LAYOUT',instance,disk.stat().st_size,disk.stat().st_blocks*512)
assert not os.path.samefile(base/'a.raw',base/'b.raw')
