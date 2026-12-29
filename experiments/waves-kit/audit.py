from pathlib import Path
import hashlib,os,sys,subprocess,json,re,zipfile
from xml.etree import ElementTree as ET

tmp,cert,mode=sys.argv[1:]
tmp=Path(tmp)
bt=Path(os.environ["BT"])
apktool=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
a="{http://schemas.android.com/apk/res/android}"
base="dev.modkit.waveskit."
game=base+"game"
permission=game+".SELECT"
sha=lambda b:hashlib.sha256(b).hexdigest()

def inspect(file,pkg,version,policy=None):
    apk=Path(file)
    sign=subprocess.check_output([bt/"apksigner","verify","--verbose","--print-certs",apk],text=True)
    assert re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-f]{64})",sign)==[cert]
    print(sign)
    assert re.search(r"Verified using v3.*: true",sign)
    # The default minSdk=29 verifier can skip v2 when v3 is valid.
    v2=subprocess.check_output([bt/"apksigner","verify","--min-sdk-version","24","--max-sdk-version","27","--verbose","--print-certs",apk],text=True)
    assert re.search(r"Verified using v2.*: true",v2) and cert in v2, v2
    xml=ET.fromstring(subprocess.check_output([apktool,"manifest","print",apk]))
    assert xml.get("package")==pkg and xml.get(a+"versionCode")==str(version)
    sdk=xml.find("uses-sdk")
    assert sdk.get(a+"minSdkVersion")=="29" and sdk.get(a+"targetSdkVersion")=="35"
    app=xml.find("application")
    assert app.get(a+"debuggable","false")=="false" and app.get(a+"allowBackup")=="false"
    assert not any(app.findall(x) for x in ["service","provider","receiver","activity-alias"])
    assert [x.get(a+"name") for x in xml if x.tag.startswith("uses-permission")]==([] if policy else [permission])
    activities={x.get(a+"name").replace(pkg+".","."):x for x in app.findall("activity")}
    assert set(activities)==({"dev.modkit.offline.Main",".Variant"} if policy else {".Control"}),activities
    with zipfile.ZipFile(apk) as z:
        assert not any(n.startswith(("lib/","assets/")) or n.endswith((".so",".jks",".p12",".apk",".pem")) for n in z.namelist())
        assert [n for n in z.namelist() if n.endswith(".dex")]==["classes.dex"]
        dex=z.read("classes.dex")
        assert not any(marker in dex for marker in (b"androidx/test",b"org/junit",b"Probe;",b"ImportApk;",b"Sandbox;",b"Check;",b"System.loadLibrary"))
    digest=sha(apk.read_bytes())
    print("KIT_AUDIT",apk.name,apk.stat().st_size,digest,pkg,version,"SDK 29..35 target, DEX-only, cert",cert)
    if policy:
        guard,=xml.findall("permission")
        level=guard.get(a+"protectionLevel")
        print("GUARD",guard.get(a+"name"),level)
        assert guard.get(a+"name")==permission and (level=="signature" or int(level,0)==2),guard.attrib
        entry=activities[".Variant"]
        assert entry.get(a+"permission")==permission and entry.get(a+"exported")=="true"
        data,=entry.findall("meta-data")
        raw=data.get(a+"value")
        assert data.get(a+"name")=="dev.modkit.slots.contract"
        assert ('String '+policy+'="'+raw+'";') in (tmp/"Schema.java").read_text()
        return digest,sha(raw.encode())
    assert not xml.findall("permission")
    return digest

old,first=inspect("fixtures/previous.apk",game,1,"ARENA")
new,second=inspect("kit/Waves-2.0.apk",game,2,"MATCH")
if mode=="catalog":
    args=",".join(map(json.dumps,[game,"Волны",cert,first,old,new,second]))
    (tmp/"Catalog.java").write_text("package dev.modkit.waveskit.control; final class Catalog { static final Pin[] ALL={new Pin("+args+")}; }")
else:
    inspect("kit/ModKit-Waves-1.0.apk",base+"control",1)
    print("KIT_CERT_SHA256",cert)
