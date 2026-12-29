# SPDX-License-Identifier: MIT
from pathlib import Path
import re
def config(p):
    values={}
    for s in Path(p).read_text().splitlines():
        if s.startswith("CONFIG_"):
            k,v=s.split("=",1)
            values[k]=v
        elif s.startswith("# CONFIG_") and s.endswith(" is not set"):
            values[s.split()[1]]="n"
    return values
actual=config(".config")
for p in ("../virt.fragment","../android-base.config"):
    if not Path(p).exists():
        print("UNRESOLVED",p)
        continue
    needed=config(p)
    diff=[(k,v,actual.get(k,"n")) for k,v in needed.items() if actual.get(k,"n")!=v]
    print("CONFIG",p,"count",len(needed),"different",len(diff),diff[:35])
    if p.endswith("fragment"):
        assert needed and not diff
print("GPU KMS",actual.get("CONFIG_DRM_VIRTIO_GPU_KMS","check driver source if no separate option"))
print("Not a VINTF, conditional config, KMI or GKI certification result")
