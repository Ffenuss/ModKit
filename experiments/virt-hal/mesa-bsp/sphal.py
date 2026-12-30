"""Label only the verified minigbm dependency graph."""
from pathlib import Path
import re
import hashlib
label="u:object_r:same_process_hal_file:s0"
patterns=[line.split()[0] for line in Path("ref/vendor/etc/selinux/vendor_file_contexts").read_text().splitlines() if line.strip().endswith(label)]
edges={}
for line in Path("report/needed.txt").read_text().splitlines():
    obj,soname,provider=line.split()
    if provider.startswith("target/vendor/lib64/"):
        edges.setdefault(obj,[]).append(provider)
queue=["target/vendor/lib64/hw/mapper.minigbm.so"]
for obj in list(edges):
    if '/egl/' in obj or '/dri/' in obj:
        for dep in edges[obj]:
            if dep not in queue and not dep.endswith('/libglapi.so'): queue.append(dep)
for obj in queue:
    for provider in edges.get(obj,[]):
        if provider not in queue: queue.append(provider)
assert 'target/vendor/lib64/libdrm.so' in queue
with Path("bsp/sepolicy/file_contexts").open("a") as out:
    for obj in sorted(queue[1:]):
        path=obj.removeprefix("target")
        assert re.fullmatch(r'/vendor/lib64/[\w@.+-]+\.so',path)
        assert Path(obj).read_bytes()==Path('ref'+path).read_bytes()
        matched=any(re.fullmatch(p,path) for p in patterns)
        print("SPHAL",path,hashlib.sha256(Path(obj).read_bytes()).hexdigest(),matched)
        assert matched, path
        print(re.escape(path),label,file=out)
