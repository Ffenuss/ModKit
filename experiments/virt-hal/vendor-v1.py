import json,hashlib,shutil,re,subprocess
from pathlib import Path
from xml.etree import ElementTree as ET
doc=json.loads(Path('graphics15.json').read_text())
root=Path('target/vendor')
def digest(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def install(src,dst,sha=None):
    src=Path(src)
    if sha and digest(src)!=sha:raise ValueError((src,digest(src),sha))
    dst.parent.mkdir(exist_ok=True,parents=True)
    shutil.copyfile(src,dst)
    dst.chmod(0o755 if 'bin' in dst.parts else 0o644)
queue=[]
for c,src in zip(doc['components'],['composer3','pair/allocator-service','pair/mapper.minigbm.so'],strict=True):
    dst=Path('target',c['path'])
    print("BUILD",src,digest(Path(src)),"historic",c["sha256"])
    pins=json.loads(Path('joint-v1.json').read_text())
    install(src,dst,pins[src])
    queue.append(dst)
print("HAL_HASHES_OK",flush=True)
for path,sha in doc['upstreamDeclarations'].items():
    src=Path(path)
    if path.endswith('.rc'):
        dst=root/'etc/init'/src.name
        service=re.search(r'^service\s+(\S+)\s+(\S+)',src.read_text(),re.M)
        assert service and Path('target'+service[2]) in queue
        print('INIT',service.groups())
    else:
        dst=root/'etc/vintf/manifest'/src.name
        hal=ET.parse(src).find('hal')
        print('DECL',hal.findtext('name'),hal.findtext('version'),hal.findtext('interface/instance'))
    install(src,dst,sha)
(root/'etc/vintf/manifest.xml').write_text('<manifest version="8.0" type="device" target-level="202404"/>\n')
install("device-matrix.xml",root/"etc/vintf/compatibility_matrix.xml")
# Only copy transitive vendor DSOs. Never borrow a device manifest, APEX or policy.
with open('report/needed.txt','w') as log:
    for obj in queue:
        elf=subprocess.check_output(['readelf','-h','-d',obj],text=True)
        assert 'AArch64' in elf
        for name in re.findall(r'NEEDED.*?\[(.*?)\]',elf):
            assert '/' not in name
            src=Path('ref/vendor/lib64',name)
            if src.is_file() and not src.is_symlink():
                dest=root/'lib64'/name
                if not dest.exists():
                    install(src,dest)
                    queue.append(dest)
                provider=str(dest)
            else:
                paths=[Path('ref/system/system/lib64',name),Path('ref/system_ext/lib64',name)]
                provider=next((str(p) for p in paths if p.exists()),'unresolved/APEX')
            print(obj,name,provider,file=log)
with open('report/vendor.sha256.txt','w') as out:
    for path in sorted(root.rglob('*')):
        if path.is_file():print(digest(path),path,file=out)
print('ELF_COUNT',len(queue))
