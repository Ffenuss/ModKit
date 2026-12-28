import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
import zipfile

sdk=Path(os.environ["ANDROID_HOME"])
bt=sdk/"build-tools/36.0.0"
android="{http://schemas.android.com/apk/res/android}"
prefix="dev.modkit.slots."
permission=prefix+"game.SELECT"


def run(*args):
    return subprocess.check_output(args,text=True)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def verify(name, screens, allowed):
    apk=Path(name+".apk")
    pkg=prefix+name
    permission=pkg+".SELECT"
    run(bt/"zipalign","-c","-P","16","4",apk)
    certs=re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-f0-9]{64})$",
                     run(bt/"apksigner","verify","--print-certs",apk),re.M)
    assert len(certs)==1
    root=ET.fromstring(run(sdk/"cmdline-tools/latest/bin/apkanalyzer","manifest","print",apk))
    assert root.get(android+"versionName")=="1.0" and root.get(android+"sharedUserId") is None
    assert root.get("package")==pkg and root.get(android+"versionCode")=="1"
    sdk_node=root.find("uses-sdk")
    assert sdk_node.get(android+"minSdkVersion")=="29" and sdk_node.get(android+"targetSdkVersion")=="35"
    assert all(t.tag in {"uses-sdk","application","permission","uses-permission","queries"} for t in root)
    assert {t.get(android+"name") for t in root.findall("uses-permission")}==({prefix+"game.SELECT",prefix+"reader.SELECT"} if name=="control" else set())
    assert {t.get(android+"name") for t in root.findall("queries/package")}==({prefix+"game",prefix+"reader"} if name=="control" else {prefix+"control"})
    app=root.find("application")
    assert app.get(android+"allowBackup")=="false" and app.get(android+"debuggable","false")=="false"
    assert all(node.tag=="activity" for node in app)
    assert {node.get(android+"name").split(".")[-1]:node.get(android+"exported") for node in app}==screens
    if name!="control":
        assert len(root.findall("permission"))==1
        perm=root.find("permission")
        level=perm.get(android+"protectionLevel","")
        print("Permission",perm.attrib)
        # apkanalyzer may print the compiled ProtectionLevel as decimal or hex.
        assert perm.get(android+"name")==permission
        assert level=="signature" or int(level,0)==2,level
        target=next(node for node in app if node.get(android+"name").endswith(".Variant"))
        assert target.get(android+"permission")==permission
        meta=target.find("meta-data")
        assert meta.get(android+"name")=="dev.modkit.slots.contract"
        spec=meta.get(android+"value")
        assert spec==ET.parse(name+".xml").find(".//meta-data").get(android+"value")
        assert spec.startswith("v3;") and len(spec.split(";"))==(7 if name=="game" else 4)
    else:
        assert not root.findall("permission")
        spec=None
    with zipfile.ZipFile(apk) as z:
        assert len(z.namelist())==len(set(z.namelist()))
        for path in z.namelist():
            assert path in {"AndroidManifest.xml","classes.dex","resources.arsc"} or re.fullmatch(
                r"META-INF/(MANIFEST.MF|[A-Za-z0-9_-]+\.(SF|RSA))",path),path
        dex=z.read("classes.dex")
        assert b"Checks;" not in dex and b"android/app/Instrumentation;" not in dex
    classes=re.findall(r"Class descriptor\s*:\s*'L([^;]+);'",run(bt/"dexdump",apk))
    assert classes
    for cls in classes:
        assert cls.split("$")[0] in allowed,cls
    print(pkg,"version 1.0 (1), SDK 29..35, DEX only",len(classes),"classes",certs[0])
    return certs[0],spec,dex,sha(apk.read_bytes())


base={"dev/modkit/slots/"+n for n in ("Screen","Schema")}
game=verify("game",{"Original":"true","Variant":"true"},
            base|{"dev/modkit/slots/game/"+n for n in ("Original","Variant")})
reader=verify("reader",{"Reader":"true","Variant":"true"},base|{"dev/modkit/slots/reader/"+n for n in ("Reader","Variant")})
control=verify("control",{"Control":"true","ImportApk":"false"},
               base|{"dev/modkit/slots/control/"+n for n in ("Archive","Control","Editor","ImportApk","Pin","Catalog","Transfer")})
assert game[0]==control[0]==reader[0]
assert reader[3].encode() in control[2] and sha(reader[1].encode()).encode() in control[2]
assert game[0].encode() in control[2]
for prior in ("old","guide"):
    assert game[0] not in Path(prior,"versions.txt").read_text()
spec_sha=sha(game[1].encode())
assert game[3].encode() in control[2] and spec_sha.encode() in control[2]
print("Two signed apps and declarations pinned.")
if Path("personal").is_dir():
    for old in Path("personal").glob("*.apk"):
        assert game[0] not in run(bt/"apksigner","verify","--print-certs",old)
    kit=Path("kit")
    kit.mkdir()
    shutil.copyfile("phone-ru.txt",kit/"README-RU.txt")
    rows=["commit "+os.environ["GITHUB_SHA"],"minSdk 29 targetSdk 35 DEX only","certificate SHA256 "+game[0]]
    for src,dest in [("game","Testgame"),("reader","Reader"),("control","ModKit")]:
        file=kit/(dest+".apk")
        shutil.copyfile(src+".apk",file)
        rows.append(f"{file.name} {prefix}{src} 1.0 (1) {file.stat().st_size} bytes {sha(file.read_bytes())}")
    (kit/"versions.txt").write_text("\n".join(rows)+"\n")
    print("\n".join(rows),flush=True)
    sums="".join(f"{sha(p.read_bytes())}  {p.name}\n" for p in sorted(kit.iterdir()))
    (kit/"SHA256SUMS").write_text(sums)
