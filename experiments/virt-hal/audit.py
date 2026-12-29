import subprocess,struct,re
from pathlib import Path
p="mapper.minigbm.so"
data=Path(p).read_bytes()
assert data[:6]==b'\x7fELF\x02\x01' and struct.unpack_from('<HH',data,16)==(3,183)
exports={}
imports=[]
for row in subprocess.check_output(['readelf','-W','--dyn-syms',p],text=True).splitlines():
    a=row.split()
    if len(a)<8 or a[4] not in ('GLOBAL','WEAK'):continue
    if a[6]=='UND':
        imports.append(a[7])
        continue
    exports[a[7]]=a
assert set(exports)=={'AIMapper_loadIMapper','ANDROID_HAL_MAPPER_VERSION'},exports
assert exports['AIMapper_loadIMapper'][3:6]==['FUNC','GLOBAL','DEFAULT']
v=exports['ANDROID_HAL_MAPPER_VERSION']
assert v[2:6]==['4','OBJECT','GLOBAL','DEFAULT']
off=struct.unpack_from('<Q',data,40)[0]+64*int(v[6])
addr,fileoff=struct.unpack_from('<QQ',data,off+16)
assert struct.unpack_from('<I',data,fileoff+int(v[1],16)-addr)[0]==5
assert imports and not any('backend_mock' in x or '__ndk1' in x for x in imports)
print("Mapper ARM64 version 5 exports OK, dynamic imports",len(imports))
