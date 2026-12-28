"""Install only pinned first-party fixtures on a clean emulator."""
import hashlib
from pathlib import Path
import re
import subprocess
import sys

kits = {
    "old": ["io.github.ffenuss.modkit.test", "dev.modkit.fixture", "dev.modkit.reader"],
    "guide": ["io.github.ffenuss.modkit.guide", "dev.modkit.guide.game", "dev.modkit.guide.reader"]
}
old = {pkg: Path(root, file+".apk") for root, packages in kits.items()
       for pkg,file in zip(packages,["host","single","reader"])}
pair = {"dev.modkit.slots."+n:Path(n+".apk") for n in ("game","reader","control")}


def adb(*args):
    return subprocess.check_output(["adb",*args],text=True).strip()


def inventory(entries):
    rows=[]
    for pkg,apk in entries.items():
        path=adb("shell","pm","path",pkg)
        assert path.startswith("package:") and "\n" not in path
        sha=adb("shell","sha256sum",path[8:]).split()[0]
        assert sha==hashlib.sha256(apk.read_bytes()).hexdigest()
        uid=re.search("^package:"+re.escape(pkg)+r" uid:(\d+)$",
                      adb("shell","pm","list","packages","-U",pkg),re.M).group(1)
        rows.append(f"{pkg} {uid} {sha}")
    assert len(set(row.split()[1] for row in rows))==len(entries)
    return "\n".join(rows)


def retained():
    assert inventory(old)==Path("baseline").read_text()
    for pkg in old:
        assert adb("shell","run-as",pkg,"ls","slots_marker")=="slots_marker"
    print("All six previous APK hashes, UIDs and private markers intact",flush=True)


def verify_pair():
    retained()
    print(inventory({**old,**pair}),flush=True)
    print("Nine distinct UIDs and nine matching APKs",flush=True)


if __name__=="__main__":
    if sys.argv[1]=="before":
        for pkg,apk in old.items():
            assert "Success" in adb("install","-R",str(apk))
            adb("shell","run-as",pkg,"touch","slots_marker")
        Path("baseline").write_text(inventory(old))
    else:
        retained()
