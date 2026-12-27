import hashlib
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

game = "dev.modkit.slots.game"
control = "dev.modkit.slots.control"


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True).strip()


def shell(*args):
    return adb("shell", *args)


def find(text):
    last = []
    for _ in range(7):
        shell("uiautomator", "dump", "/data/local/tmp/slots.xml")
        nodes = ET.fromstring(shell("cat", "/data/local/tmp/slots.xml")).iter("node")
        last = []
        for node in nodes:
            value = node.get("text", "")
            last.append(value)
            if value.casefold() == text.casefold() or node.get("class") == text:
                return node
        time.sleep(.3)
    raise AssertionError((text, last))


def tap(text):
    x, y, r, b = map(int, re.findall(r"\d+", find(text).get("bounds")))
    shell("input", "tap", str((x+r)//2), str((y+b)//2))
    time.sleep(.35)


def cold(pkg):
    for target in (game, control):
        shell("am", "force-stop", target)
        assert not shell("pidof", target, "||", "true")
    activity = ".Original" if pkg == game else ".Control"
    shell("am", "start", "-W", "-n", pkg+"/"+activity)


def identity(filename="game.apk"):
    path = shell("pm", "path", game).split("package:")[1]
    digest = shell("sha256sum", path).split()[0]
    assert digest == hashlib.sha256(Path(filename).read_bytes()).hexdigest()
    return digest, shell("pm", "list", "packages", "-U", game)


def count(name, value, steps=0):
    find(name)
    find("Счётчик "+str(value))
    ui = shell("cat","/data/local/tmp/slots.xml")
    if name=="Вариант A v2":
        assert "30 sp · Сепия · с подсказкой" in ui and "чтобы увеличить счётчик" in ui, ui[:500]
    elif name=="Вариант B v2":
        assert "24 sp · Светлая · без подсказки" in ui and "чтобы увеличить счётчик" not in ui
    else:
        assert name=="Оригинал" and " sp · " not in ui and "чтобы увеличить счётчик" not in ui
    for _ in range(steps):
        tap("Добавить один")
        value += 1
        find("Счётчик "+str(value))
    print(name, value, shell("pidof", game), flush=True)


def variant(key, value, steps=0):
    cold(control)
    tap("Запустить "+titles[key])
    find(names[key])
    count("Вариант "+key+" v2", value, steps)


for name in ("game", "control"):
    assert "Success" in adb("install", "-R", name+".apk")
assert shell("am", "get-current-user") == "0"
baseline = identity()
checks = shell("am","instrument","-w",control+"/.Checks")
print(checks,flush=True)
assert "SCHEMA_OK" in checks and "IMPORT_OK" in checks and "INSTRUMENTATION_CODE: -1" in checks
print("before", baseline, flush=True)
cold(game)
count("Оригинал", 0, 3)
cold(control)
Path("broken.apk").write_bytes(b"PK"+bytes(60))
for src, dst in [("other-signer.apk","fake.apk"),("broken.apk","bad.apk"),("control.apk","other.apk"),("game.apk","own.apk")]:
    adb("push", src, "/sdcard/Download/"+dst)


def pick(filename):
    tap("Проверить APK")
    node = find(filename)
    assert "documentsui" in node.get("package","").lower(), node.attrib
    print("System picker", node.get("package"), filename, flush=True)
    tap(filename)


def no_launch():
    assert not shell("pidof",game,"||","true")
    root = ET.fromstring(shell("cat","/data/local/tmp/slots.xml"))
    for node in root.iter("node"):
        assert not node.get("text","").startswith(("Создать ","Запустить ","К варианту "))


tap("Проверить APK")
assert "documentsui" in find("own.apk").get("package","").lower()
# Back from Download first moves to the storage root on AOSP.
for _ in range(4):
    shell("input","keyevent","4")
    time.sleep(.5)
    shell("uiautomator","dump","/data/local/tmp/slots.xml")
    xml = shell("cat","/data/local/tmp/slots.xml")
    if "Проверить APK" in xml:
        break
    assert "documentsui" in xml.lower(), xml[:400]
find("Проверить APK")
print("System picker cancelled without launch",flush=True)
assert not shell("pidof",game,"||","true")
pick("bad.apk")
find("Повреждённый или неподдерживаемый APK")
no_launch()
tap("Назад")
pick("fake.apk")
find("Только отчёт. Нет подтверждённого совпадения с поддерживаемой игрой. Применение недоступно.")
no_launch()
shell("input","keyevent","4")
reject = subprocess.run(["adb","install","-r","other-signer.apk"], text=True,
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
assert reject.returncode and "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in reject.stdout, reject.stdout
assert identity() == baseline
print("Different signer denied by report and Android; APK unchanged", flush=True)
pick("other.apk")
find("Только отчёт. Нет подтверждённого совпадения с поддерживаемой игрой. Применение недоступно.")
no_launch()
report = shell("cat","/data/local/tmp/slots.xml")
assert "Движок: не определён" in report
shell("input","keyevent","4")
pick("own.apk")
find("Testgame · совместимо")
tap("Создать A · настройки")
find("Имя варианта A")
tap("Отмена")
find("Создать A")
assert not shell("pidof",game,"||","true")
pick("own.apk")
tap("Создать A · настройки")
names = {"A":"Morning", "B":"Evening"}
titles = {k:k+" · "+name for k,name in names.items()}


def shot(name):
    Path("screens").mkdir(exist_ok=True)
    data = subprocess.check_output(["adb","exec-out","screencap","-p"])
    assert data.startswith(bytes.fromhex("89504e470d0a1a0a"))
    Path("screens",name+".png").write_bytes(data)
    return int.from_bytes(data[16:20],"big"), int.from_bytes(data[20:24],"big")


def rotate(value):
    shell("settings","put","system","accelerometer_rotation","0")
    shell("settings","put","system","user_rotation",str(value))
    time.sleep(1.8)
    find("Имя варианта A")
    w,h=shot("landscape" if value else "restored")
    assert (w>h)==bool(value), (w,h)
    if value:
        for _ in range(4):
            shell("input","swipe",str(w//2),str(int(h*.70)),str(w//2),str(int(h*.30)),"280")
            time.sleep(.4)
        find("Показать инструкцию под счётчиком")
        shot("landscape-bottom")


def set_large():
    slider=find("android.widget.SeekBar")
    assert "18–30 sp" in slider.get("content-desc",""),slider.attrib
    x,y,r,b=map(int,re.findall(r"\d+",slider.get("bounds")))
    shell("input","tap",str(r-(r-x)//10),str((y+b)//2))
    assert "30 sp," in find("android.widget.SeekBar").get("content-desc","")
    tap("android.widget.Switch")
    assert find("android.widget.Switch").get("checked")=="true"
    tap("Сепия")
    find("Изменено: 3 из 3")


def create(key, name):
    if key != "A":
        tap("Создать "+key)
    tap("android.widget.EditText")
    shell("input","text",name)
    find(name)
    if "mInputShown=true" in shell("dumpsys","input_method"):
        shell("input","keyevent","4")
        time.sleep(.5)
    find(name)
    if key=="A":
        find("Оформление")
        find("Помощь")
        find("Изменено: 0 из 3")
        shot("defaults")
        set_large()
        tap("Сбросить")
        find("Значения восстановлены. Изменено: 0 из 3")
        assert "24 sp," in find("android.widget.SeekBar").get("content-desc","")
        assert find("android.widget.Switch").get("checked")=="false"
        assert find("Светлая").get("checked")=="true"
        shot("reset")
        set_large()
        shot("edited")
        rotate(1)
        rotate(0)
        find(name)
        find("Изменено: 3 из 3")
        assert find("Сепия").get("checked")=="true"
        assert find("android.widget.Switch").get("checked")=="true"
        print("Editor bounds, reset, rotation and draft OK",flush=True)
    tap("Сохранить")


create("A",names["A"])
find("Запустить "+titles["A"])
assert not shell("pidof",game,"||","true")
tap("Запустить "+titles["A"])
find(names["A"])
count("Вариант A v2",0)
shot("result")
print("SAF to named variant in one launch tap",flush=True)
cold(control)
create("B",names["A"])
find("Имя варианта B")
tap("Отмена")
create("B",names["B"])
find("Запустить "+titles["B"])
shot("profiles")
assert not shell("pidof", game, "||", "true")
denied = subprocess.run(["adb","shell","am","start","-W","-n",game+"/.Variant",
                         "-a",game+".v2.A","--es","sha256",baseline[0]],
                        text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
assert "Permission Denial" in denied.stdout and game+".SELECT" in denied.stdout, denied.stdout
assert not shell("pidof", game, "||", "true")
print("Cancel and external caller denied", flush=True)
variant("A", 0, 1)
variant("B", 0, 2)
variant("A", 1)
variant("B", 2)
cold(game)
count("Оригинал", 3)
assert identity() == baseline
print("after", baseline)

# No pending launch survives process death or a change of pinned APK.
cold(control)
find("Запустить "+titles["A"])
cold(control)
find("Запустить "+titles["A"])
assert not shell("pidof",game,"||","true")
assert "Success" in adb("install","-r","game2.apk")
updated = identity("game2.apk")
assert updated[0] != baseline[0] and updated[1] == baseline[1]
# Android may close a dependent activity during replacement.
if control in shell("dumpsys","activity","activities").split("mResumedActivity:")[-1][:200]:
    xml = shell("uiautomator","dump","/data/local/tmp/slots.xml")
    if "Запустить".casefold() in shell("cat","/data/local/tmp/slots.xml").casefold():
        tap("Запустить "+titles["A"])
        find("Morning · устарел")
        assert not shell("pidof",game,"||","true")
        print("Stale confirmation rejected")
cold(control)
find("Morning · устарел")
find("Evening · устарел")
tap("Обновить A")
tap("Отмена")
find("Morning · устарел")
for key in names:
    tap("Обновить "+key)
    tap("Подтвердить обновление")
    find("Запустить "+titles[key])
    assert not shell("pidof",game,"||","true")
variant("A",1)
variant("B",2)
cold(game)
count("Оригинал",3)
assert identity("game2.apk") == updated
print("Updated without deletion",updated,flush=True)
assert "Success" in adb("install","-r","game3.apk")
cold(control)
find("Версия или подпись игры не поддерживается. Запуск заблокирован. Сохранённые варианты остаются на месте.")
assert not shell("pidof",game,"||","true")
cold(game)
count("Оригинал",3)
assert identity("game3.apk")[1] == baseline[1]
print("Unsupported v3 blocked, original preserved")
