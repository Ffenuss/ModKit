import re,subprocess,time,xml.etree.ElementTree as ET
from pathlib import Path
def adb(*args):
    return subprocess.check_output(["adb",*args],text=True).strip()
def shell(*args):return adb("shell",*args)
def find(label):
    for _ in range(9):
        shell("uiautomator","dump","/data/local/tmp/iso.xml")
        root=ET.fromstring(shell("cat","/data/local/tmp/iso.xml"))
        for item in root.iter("node"):
            if item.get("text","").casefold()==label.casefold():return item
        time.sleep(.4)
    raise AssertionError((label,[n.get("text") for n in root.iter("node")]))
def tap(label):
    x,y,r,b=map(int,re.findall(r"\d+",find(label).get("bounds")))
    shell("input","tap",str((x+r)//2),str((y+b)//2))
    time.sleep(.5)
pkg="dev.modkit.scanlab.control"
game="dev.modkit.scanlab.game"
for name in ("game","reader","control"):
    assert "Success" in adb("install","-R",name+".apk")
adb("logcat","-c")
shell("am","start","-W","-n",pkg+"/.Proof")
for _ in range(60):
    log=adb("logcat","-d","-s","SlotProof:I","AndroidRuntime:E")
    if "PROOF_" in log or "FATAL EXCEPTION" in log:break
    time.sleep(1)
print(log,flush=True)
paths=re.findall(r"canary-path-digest=([0-9a-f]{64})",log)
assert len(paths)==2 and paths[0]==paths[1]
assert "PROOF_OK" in log and re.search(r"private=(EACCES|ENOENT) fd=EBADF",log) and "host_read=OK" in log
for name in ("game","control"):
    adb("push",name+".apk","/sdcard/Download/"+name+".apk")
Path("broken.apk").write_bytes(b"PK"+bytes(80))
adb("push","broken.apk","/sdcard/Download/broken.apk")
for name,label in [("broken","Повреждённый или неподдерживаемый APK"),
                   ("control","Только структура. Подпись и версия неизвестного APK не проверены. Запуск недоступен."),
                   ("game","Testgame · совместимо")]:
    shell("am","force-stop",pkg)
    shell("am","start","-W","-n",pkg+"/.Control")
    tap("Проверить APK")
    assert "documentsui" in find(name+".apk").get("package","").lower()
    tap(name+".apk")
    find(label)
    assert not shell("pidof",game,"||","true")
    print("SAF",name,label,flush=True)
