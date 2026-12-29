# Assemble only the upstream source fragments into a staging directory.
# Do not merge them with the emulator vendor.
import xml.etree.ElementTree as ET
from pathlib import Path
from shutil import copyfile
src=Path("source/platform")
matrix=ET.parse(src/"hardware/interfaces/compatibility_matrices/compatibility_matrix.202404.xml")
out=Path("candidate/vendor/etc/vintf/manifest")
out.mkdir(parents=True,exist_ok=True)
seen=set()
for file in (src/"external").rglob("*.xml"):
    h=ET.parse(file).find("hal")
    name=h.findtext("name")
    assert name not in seen
    seen.add(name)
    if h.get("format")=="aidl":
        version=int(h.findtext("version"))
        iface=h.findtext("interface/name")
        instance=h.findtext("interface/instance")
        def matches(entry):
            if entry.get("format")!="aidl" or entry.findtext("name")!=name:return False
            if not any(i.findtext("name")==iface and instance in [s.text for s in i.findall("instance")] for i in entry.findall("interface")):return False
            versions=[v.text for v in entry.findall("version")] or ["1"]
            return any(int(v.split("-")[0])<=version<=int(v.split("-")[-1]) for v in versions)
        assert any(matches(e) for e in matrix.findall("hal")),name
        print("MATCH_FCM",name,version,iface,instance)
    else:
        assert (h.get("format"),name,h.findtext("version"),h.findtext("interface/instance"))==("native","mapper","5.0","minigbm")
        assert any(e.get("format")=="native" and e.findtext("name")=="mapper" and e.findtext("version")=="5.0" and e.findtext("interface/regex-instance")==".*" for e in matrix.findall("hal"))
        print("NATIVE mapper 5.0 minigbm (not an AIDL service)")
    copyfile(file,out/file.name)
assert seen=={"android.hardware.graphics.composer3","android.hardware.graphics.allocator","mapper"}
