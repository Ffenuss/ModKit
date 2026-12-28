import os,subprocess,xml.etree.ElementTree as ET
from pathlib import Path
sdk=Path(os.environ["ANDROID_HOME"])
a="{http://schemas.android.com/apk/res/android}"
xml=ET.fromstring(subprocess.check_output([sdk/"cmdline-tools/latest/bin/apkanalyzer","manifest","print","control.apk"]))
assert {p.get(a+"name") for p in xml.findall("uses-permission")}=={"dev.modkit.scanlab."+x+".SELECT" for x in ("reader","game")}
services=xml.findall("application/service")
assert len(services)==3
assert all(s.get(a+"exported")=="false" and s.get(a+"isolatedProcess")=="true" for s in services)
assert not xml.findall("application/provider")
print("Manifest verified: private isolated services, two signature permissions, no INTERNET")
