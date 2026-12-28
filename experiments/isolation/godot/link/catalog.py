import hashlib,os,subprocess,re,xml.etree.ElementTree as ET
from pathlib import Path
sdk=Path(os.environ["ANDROID_HOME"])
apk=Path("../build/orbit.apk")
a="{http://schemas.android.com/apk/res/android}"
root=ET.fromstring(subprocess.check_output([sdk/"cmdline-tools/latest/bin/apkanalyzer","manifest","print",apk]))
pkg="dev.modkit.orbitlinked"
assert root.get("package")==pkg and root.get(a+"versionCode")=="1"
activity,=[x for x in root.findall("application/activity") if x.get(a+"name")==pkg+".Variant"]
assert activity.get(a+"permission")==pkg+".SELECT"
spec=activity.find("meta-data").get(a+"value")
assert spec=="v3;radius:int:20,36,8:28:Радиус:Радиус цели в пикселях:Правила"
cert,=re.findall(r"Signer #1 certificate SHA-256 digest: ([a-f0-9]{64})",subprocess.check_output([sdk/"build-tools/36.0.0/apksigner","verify","--print-certs",apk],text=True))
sha=lambda x:hashlib.sha256(x).hexdigest()
Path("Catalog.java").write_text('package dev.modkit.scanpreview.control; final class Catalog {static final Pin[] ALL={new Pin("'+pkg+'","Orbit Tap","'+cert+'","'+sha(spec.encode())+'","'+sha(apk.read_bytes())+'",null)};}')
p=Path("control.xml")
p.write_text(p.read_text().replace("dev.modkit.scanpreview.game",pkg))
p=Path("Schema.java")
p.write_text(p.read_text().replace('? " sp"', '? " px"'))
s=Path("build.sh").read_text()
s=s[:s.index("export SLOTS_PASS")]+s[s.index("build() {"):s.index("build game Original")]+next(x for x in s.splitlines() if x.startswith("build control"))+"\n"
Path("manager.sh").write_text(s.replace("$out/test.jks","$GODOT_ANDROID_KEYSTORE_DEBUG_PATH").replace("env:SLOTS_PASS","env:GODOT_ANDROID_KEYSTORE_DEBUG_PASSWORD").replace("$out/Catalog.java","Catalog.java"))
p=Path("Editor.java")
p.write_text(p.read_text().replace(' sp"', ' px"'))
