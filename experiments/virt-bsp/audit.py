# SPDX-License-Identifier: MIT
"""Read text metadata only. No guest image, build scripts, keys or binaries are executed."""
import base64, hashlib, pathlib, re, shutil, urllib.request, xml.etree.ElementTree as ET

manifest="2f91a1ccd8a14ab34358ef141bfb1fc68d200bb4"
build="3d9c9aacdb6ca0b745b3048dad88d0db4680d50e"
tag="android-15.0.0_r1"

def fetch(url,encoded=False):
    with urllib.request.urlopen(url,timeout=12) as f:
        data=f.read(1024*1024)
    assert 0<len(data)<1024*1024
    if encoded: data=base64.b64decode(data,validate=True)
    print("SOURCE",hashlib.sha256(data).hexdigest(),url)
    return data.decode()

def mirror(project,commit,path):
    return fetch(f"https://raw.githubusercontent.com/aosp-mirror/{project}/{commit}/{path}")

def gitiles(project,path):
    url=f"https://android.googlesource.com/{project}/+/refs/tags/{tag}/{path}?format=TEXT"
    try:
        data=fetch(url,True)
    except (OSError,ValueError) as e:
        print("UNRESOLVED",project,path,str(e)[:90])
        return
    matches=[s.strip()[:150] for s in data.splitlines()
             if re.search(r'BoardConfig|TARGET_NO_|device/google/cuttlefish|goldfish|drm_hwcomposer|swiftshader|virtio|libGLES|allocator|llvmpipe|SPDX|[Ll]icense|permission is hereby',s,re.I)]
    print("DETAIL",project,path," | ".join(matches[:6]))

ram=int(pathlib.Path("/proc/meminfo").read_text().splitlines()[0].split()[1])*1024
limit=pathlib.Path("/sys/fs/cgroup/memory.max")
if limit.exists() and limit.read_text().strip().isdigit(): ram=min(ram,int(limit.read_text()))
free=shutil.disk_usage(".").free
print("BUDGET",free,"bytes free",ram,"bytes RAM ceiling","meets published baseline",free>=400*10**9 and ram>=64*10**9)
projects={p.get("path",p.get("name")):p.get("name") for p in ET.fromstring(mirror("platform_manifest",manifest,"default.xml")).findall("project")}
print("GENERIC",sorted(p for p in projects if p.startswith("device/generic/")))
for path in ["external/minigbm","external/drm_hwcomposer","external/angle","external/swiftshader","external/mesa3d","external/avb"]:
    print("COMPONENT",path,projects.get(path,"absent"))
gsi=mirror("platform_build",build,"target/board/BoardConfigGsiCommon.mk")
base=mirror("platform_build",build,"target/board/BoardConfigMainlineCommon.mk")
assert "include build/make/target/board/BoardConfigMainlineCommon.mk" in gsi
assert "TARGET_NO_KERNEL := true" in gsi and "TARGET_NO_BOOTLOADER := true" in base
print("GSI_COMMON no kernel; inherited mainline no bootloader")
for path,file in [
    ("device/generic/arm64","BoardConfig.mk"),("device/generic/common","gsi_arm64.mk"),
    ("device/generic/mini-emulator-arm64","BoardConfig.mk"),
    ("device/google/trout","aosp_trout_arm64.mk"),
    ("external/minigbm","Android.bp"),("external/minigbm","LICENSE"),
    ("external/drm_hwcomposer","Android.bp"),("external/drm_hwcomposer","LICENSE"),
    ("external/angle","LICENSE"),("external/swiftshader","LICENSE.txt"),
    ("external/mesa3d","Android.bp"),("external/avb","LICENSE")]:
    if path in projects: gitiles(projects[path],file)
print("INVENTORY_ONLY no boot, no verified complete BSP or grant to redistribute an image")
