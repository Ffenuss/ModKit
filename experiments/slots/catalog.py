"""Compile only reviewed target IDs from this build. Never index imported files."""
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

android="{http://schemas.android.com/apk/res/android}"
bt=Path(os.environ["ANDROID_HOME"])/"build-tools/36.0.0"
# Each row explicitly authorizes builds 1 and 2 with an identical declaration.
targets=[("game","Testgame"),("reader","Reader")]
rows=[]
certificates=set()
for base,label in targets:
    package="dev.modkit.slots."+base
    source=ET.parse(base+".xml")
    spec=source.find(".//meta-data").get(android+"value")
    hashes=[]
    for version,suffix in ((1,""),(2,"2")):
        apk=base+suffix+".apk"
        xml=ET.fromstring(subprocess.check_output([Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer","manifest","print",apk]))
        assert xml.get("package")==package and xml.get(android+"versionCode")==str(version)
        assert xml.find(".//meta-data").get(android+"value")==spec
        sign=subprocess.check_output([bt/"apksigner","verify","--print-certs",apk],text=True)
        cert,=re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-f0-9]{64})$",sign,re.M)
        certificates.add(cert)
        hashes.append(hashlib.sha256(Path(apk).read_bytes()).hexdigest())
    values=[package,label,cert,hashlib.sha256(spec.encode()).hexdigest(),*hashes]
    rows.append("new Pin("+",".join('"'+s+'"' for s in values)+")")
assert len(certificates)==1
Path(sys.argv[1]).write_text("package dev.modkit.slots.control; final class Catalog { static final Pin[] ALL={"+",".join(rows)+"}; }")
