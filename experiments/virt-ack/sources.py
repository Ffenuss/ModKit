# SPDX-License-Identifier: MIT
import base64,hashlib,json,urllib.request,xml.etree.ElementTree as ET
from pathlib import Path

tag="android-15.0.0_r1"
def get(repo,name):
    listing=name.endswith("/")
    url=f"https://android.googlesource.com/{repo}/+/refs/tags/{tag}/{name}?format="+("JSON" if listing else "TEXT")
    try:
        with urllib.request.urlopen(url,timeout=20) as f: raw=f.read(2**22)
    except OSError as err:
        print("UNAVAILABLE",url,err)
        return
    if listing:
        print("TREE",name,[e["name"] for e in json.loads(raw.split(b"\n",1)[1])["entries"]][:70])
        return
    data=base64.b64decode(raw,validate=True)
    print("INPUT",hashlib.sha256(data).hexdigest(),repo,name)
    Path((repo.split("/")[-1]+"-" if name.endswith("Android.bp") else "")+name.split("/")[-1]).write_bytes(data)
    if name.endswith(".py"):
        print("IMPORTS",[l for l in data.decode().splitlines() if l.startswith(("import ","from "))][:25])
    if name.endswith("Android.bp"):
        print("GRAPHICS",[l.strip() for l in data.decode().splitlines() if any(k in l for k in ["name: ","composer3","binder_ndk","libdrm","vintf_fragments"])][-35:])
    if "compatibility_matrix" in name and name.endswith(".xml"):
        for h in ET.fromstring(data).findall("hal"):
            if h.findtext("name").startswith(("android.hardware.graphics","android.hardware.security","android.hardware.gatekeeper")):
                print("HAL",h.findtext("name"),[v.text for v in h.findall("version")],h.get("optional"))
for project,files in [
    ("platform/external/avb",["avbtool.py"]),
    ("platform/system/tools/mkbootimg",["mkbootimg.py","gki/generate_gki_certificate.py"]),
    ("platform/hardware/interfaces",["compatibility_matrices/","compatibility_matrices/compatibility_matrix.202404.xml"]),
    ("kernel/configs",["v/","v/android-6.6/","v/android-6.6/android-base.config","v/android-6.6/android-base-conditional.xml"]),
    ("platform/external/drm_hwcomposer",["Android.bp"]),
    ("platform/external/minigbm",["Android.bp"]),
    ("platform/hardware/interfaces",["graphics/composer/aidl/default/Android.bp","graphics/composer/aidl/default/"])]:
    for file in files:get(project,file)
