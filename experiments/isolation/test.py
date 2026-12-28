import re,subprocess,time,xml.etree.ElementTree as ET
from pathlib import Path
def adb(*args):
    return subprocess.check_output(["adb",*args],text=True).strip()
def shell(*args):return adb("shell",*args)
def find(label):
    for attempt in range(9):
        shell("uiautomator","dump","/data/local/tmp/iso.xml")
        root=ET.fromstring(shell("cat","/data/local/tmp/iso.xml"))
        for item in root.iter("node"):
            if item.get("text","").casefold()==label.casefold():return item
        if attempt in (2,5) and label.endswith(".apk") and any("documentsui" in n.get("package","").lower() for n in root.iter("node")):
            w,h=map(int,re.findall(r"\d+",root.find("node").get("bounds"))[-2:])
            shell("input","swipe",str(w//2),str(int(h*.8)),str(w//2),str(int(h*.42)),"320")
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
if Path("orbit.apk").exists():
    exec(Path("../godot/verify.py").read_text())
for name in ("game","control"):
    adb("push",name+".apk","/sdcard/Download/"+name+".apk")
Path("broken.apk").write_bytes(b"PK"+bytes(80))
adb("push","broken.apk","/sdcard/Download/broken.apk")
for name,label in [("broken","Повреждённый или неподдерживаемый APK"),
                   ("control","Запуск недоступен. Подпись не проверена."),
                   ("game","Testgame · совместимо")]:
    shell("am","force-stop",pkg)
    shell("am","start","-W","-n",pkg+"/.Control")
    tap("Проверить APK")
    assert "documentsui" in find(name+".apk").get("package","").lower()
    tap(name+".apk")
    find(label)
    if name=="game": find("Разрешено приложением: Размер текста, Подсказки, Тема, Маршрут, Темп, Тренировка")
    if name=="control":
        find("Заявлено в манифесте: "+pkg+" · 1.0 (1)")
    assert not shell("pidof",game,"||","true")
    print("SAF",name,label,flush=True)

# Same package declaration, plausible packaging, no trusted build identity.
import zipfile
with zipfile.ZipFile("game.apk") as g,zipfile.ZipFile("shape.apk","w") as z:
    z.writestr("AndroidManifest.xml",g.read("AndroidManifest.xml"))
    for name in ("index.html","cordova.js","cordova_plugins.js"):
        z.writestr("assets/www/"+name,b"fixture")
for file,label in [("shape","Запуск недоступен. Подпись не проверена."),("reader","Reader · совместимо")]:
    adb("push",file+".apk","/sdcard/Download/"+file+".apk")
    shell("am","force-stop",pkg)
    shell("am","start","-W","-n",pkg+"/.Control")
    tap("Проверить APK")
    tap(file+".apk")
    find(label)
    xml=shell("cat","/data/local/tmp/iso.xml")
    if file=="shape":
        assert "Создать A" not in xml and "Разрешено приложением" not in xml
        assert game in xml
    else:
        find("Разрешено приложением: Бумага, Номера строк, Шаг")
    print("SAF contract boundary",file,label,flush=True)
    assert not shell("pidof",game,"||","true")
Path("delay.apk").write_bytes(bytes(12345))
adb("push","delay.apk","/sdcard/Download/delay.apk")
shell("settings","put","system","accelerometer_rotation","0")
def delayed():
    shell("am","force-stop",pkg)
    shell("am","start","-W","-n",pkg+"/.Control")
    tap("Проверить APK")
    tap("delay.apk")
    find("Отменить анализ")
delayed()
shell("settings","put","system","user_rotation","1")
find("Проверка прервана")
shell("settings","put","system","user_rotation","0")
time.sleep(1)
find("Проверка прервана")
print("rotation interrupted without replay",flush=True)
delayed()
tap("Отменить анализ")
find("Проверить APK")
assert not shell("pidof",game,"||","true")
tap("Проверить APK")
tap("game.apk")
find("Testgame · совместимо")
print("screen close and fresh import OK",flush=True)
