"""Read only SDK platform stubs. No Android process, reflection or device setup."""
from pathlib import Path
import hashlib,os,sys,zipfile

def scan(platform):
    api=int(platform.name.split("-")[1])
    jar=platform/"android.jar"
    assert jar.is_file(),jar
    packages=set()
    for path in [jar,*sorted((platform/"optional").glob("*.jar"))]:
        with zipfile.ZipFile(path) as archive:
            names=set(archive.namelist())
            if path==jar:
                assert {"android/app/Activity.class","android/os/Build.class"}<=names
                if api>=34:
                    assert "android/companion/virtual/VirtualDeviceManager.class" in names
            packages.update(n for n in names if n.startswith("android/system/virtualmachine/") and n.endswith(".class"))
    print(f"API {api} android.jar SHA256={hashlib.sha256(jar.read_bytes()).hexdigest()} AVF classes={len(packages)}")
    if packages:
        raise SystemExit("Public surface changed: review permissions and guest support before drawing conclusions.")

root=Path(os.environ["ANDROID_HOME"])/"platforms"
for api in sys.argv[1:]:
    scan(root/("android-"+api))
assert {"29","34","35","36"}<=set(sys.argv[1:])
print("SDK_AUDIT_OK: no AVF classes in inspected platforms. No guest attempted.")
