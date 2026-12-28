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
    run(bt/"zipalign","-c","-P","16","4",apk)
    certs=re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-f0-9]{64})$",
                     run(bt/"apksigner","verify","--print-certs",apk),re.M)
    assert len(certs)==1
    root=ET.fromstring(run(sdk/"cmdline-tools/latest/bin/apkanalyzer","manifest","print",apk))
    assert root.get("package")==pkg and root.get(android+"versionCode")=="1"
    sdk_node=root.find("uses-sdk")
    assert sdk_node.get(android+"minSdkVersion")=="29" and sdk_node.get(android+"targetSdkVersion")=="35"
    assert all(t.tag in {"uses-sdk","application","permission","uses-permission","queries"} for t in root)
    assert {t.get(android+"name") for t in root.findall("uses-permission")}==({permission} if name=="control" else set())
    assert {t.get(android+"name") for t in root.findall("queries/package")}=={prefix+("game" if name=="control" else "control")}
    app=root.find("application")
    assert app.get(android+"allowBackup")=="false" and app.get(android+"debuggable","false")=="false"
    assert all(node.tag=="activity" for node in app)
    assert {node.get(android+"name").split(".")[-1]:node.get(android+"exported") for node in app}==screens
    if name=="game":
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
        assert spec==ET.parse("game.xml").find(".//meta-data").get(android+"value")
        assert spec.startswith("v3;") and len(spec.split(";"))==7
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
control=verify("control",{"Control":"true","ImportApk":"false"},
               base|{"dev/modkit/slots/control/"+n for n in ("Archive","Control","Editor","ImportApk","Pin")})
assert game[0]==control[0]
for prior in ("old","guide"):
    assert game[0] not in Path(prior,"versions.txt").read_text()
spec_sha=sha(game[1].encode())
assert game[3].encode() in control[2] and spec_sha.encode() in control[2]
out=Path("kit")
out.mkdir()
lines=[]
for name,record in (("game",game),("control",control)):
    dest=out/("Testgame.apk" if name=="game" else "ModKit.apk")
    shutil.copyfile(name+".apk",dest)
    assert sha(dest.read_bytes())==record[3]
    lines.append(f"{record[3]}  {dest.name}\n")
    print(dest.name,dest.stat().st_size,"bytes")
(out/"SHA256SUMS").write_text("".join(lines))
(out/"versions.txt").write_text(f"""commit {os.environ['GITHUB_SHA']} run {os.environ['GITHUB_RUN_ID']}
certificate SHA256 {game[0]}
contract v3 SHA256 {spec_sha}
ModKit.apk dev.modkit.slots.control 1.0 (1)
Testgame.apk dev.modkit.slots.game 1.0 (1)
minSdk 29 targetSdk 35 no native libraries
""")
shutil.copyfile("phone-ru.txt",out/"README-RU.txt")
print((out/"versions.txt").read_text(),"".join(lines))
