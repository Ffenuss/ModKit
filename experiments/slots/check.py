import hashlib
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

game = "dev.modkit.slots.game"
reader = "dev.modkit.slots.reader"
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
            if value.casefold() == text.casefold() or node.get("class") == text or node.get("content-desc") == text:
                return node
        time.sleep(.3)
    raise AssertionError((text, last))


def tap(text):
    x, y, r, b = map(int, re.findall(r"\d+", find(text).get("bounds")))
    shell("input", "tap", str((x+r)//2), str((y+b)//2))
    time.sleep(.35)


def cold(pkg):
    for target in (game, reader, control):
        shell("am", "force-stop", target)
        assert not shell("pidof", target, "||", "true")
    activity = ".Original" if pkg == game else ".Reader" if pkg == reader else ".Control"
    shell("am", "start", "-W", "-n", pkg+"/"+activity)


def identity(filename="game.apk"):
    path = shell("pm", "path", game).split("package:")[1]
    digest = shell("sha256sum", path).split()[0]
    assert digest == hashlib.sha256(Path(filename).read_bytes()).hexdigest()
    return digest, shell("pm", "list", "packages", "-U", game)


def count(name, value, steps=0, wins=0, misses=0):
    find(name)
    goal = 7 if name=="Вариант A v3" else 5
    find(f"Позиция {value} из {goal}")
    find(f"Побед: {wins} · Переборов: {misses}")
    ui=shell("cat","/data/local/tmp/slots.xml")
    if name=="Вариант A v3":
        assert "30 sp · Сепия · с подсказкой" in ui and "Подсказка:" in ui
    elif name=="Вариант B v3":
        assert "24 sp · Светлая · без подсказки" in ui and "Подсказка:" not in ui
    else:
        assert name=="Оригинал" and " sp · " not in ui and "Подсказка:" not in ui
    for _ in range(steps):
        tap("Шаг +1")
        value+=1
        find(f"Позиция {value} из {goal}")
    print(name, value, goal, wins, misses, shell("pidof",game), flush=True)


def variant(key,value,wins=0,misses=0):
    cold(control)
    tap("Запустить "+titles[key])
    find(names[key])
    count("Вариант "+key+" v3",value,0,wins,misses)


def previous_state(seed):
    if not Path("personal").is_dir(): return
    for pkg,activity in [("PREVIOUS_NAMESPACE.game","Original"),("PREVIOUS_NAMESPACE.control","Control")]:
        shell("am","force-stop",pkg)
        shell("am","start","-W","-n",pkg+"/."+activity)
        if activity=="Original":
            if seed:
                find("Позиция 0 из 5")
                tap("Шаг +1")
            find("Позиция 1 из 5")
        else:
            if seed:
                tap("Создать A")
                tap("android.widget.EditText")
                shell("input","text","Prior")
                if "mInputShown=true" in shell("dumpsys","input_method"):
                    shell("input","keyevent","4")
                    time.sleep(.5)
                tap("Сохранить")
            find("Запустить A · Prior")
        shell("am","force-stop",pkg)
    print("2d9a855 original 1 and profile Prior", "seeded" if seed else "retained",flush=True)


previous_state(True)
for name in ("game", "reader", "control"):
    assert "Success" in adb("install", "-R", name+".apk")
assert shell("am", "get-current-user") == "0"
shell("settings","put","global","animator_duration_scale","1")
baseline = identity()
from coexist import verify_pair
verify_pair()
assert "Success" in adb("install","-R","checks.apk")
checks = shell("am","instrument","-w","dev.modkit.slots.cicheck/dev.modkit.slots.control.Checks")
print(checks,flush=True)
assert "BOUNDED_OK" in checks and "PIN_OK" in checks and "SCHEMA_OK" in checks and "IMPORT_OK" in checks and "INSTRUMENTATION_CODE: -1" in checks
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
        find("При переборе сохранять позицию вместо старта")
        shot("landscape-bottom")


def scroll_rules(down):
    w,h=shot("before-rules" if down else "rules")
    start,end = (.75,.26) if down else (.26,.75)
    for _ in range(2):
        shell("input","swipe",str(w//2),str(int(h*start)),str(w//2),str(int(h*end)),"320")
        time.sleep(.5)


def set_large():
    slider=find("android.widget.SeekBar")
    assert "18–30 sp" in slider.get("content-desc",""),slider.attrib
    x,y,r,b=map(int,re.findall(r"\d+",slider.get("bounds")))
    shell("input","tap",str(r-(r-x)//10),str((y+b)//2))
    assert "30 sp," in find("android.widget.SeekBar").get("content-desc","")
    tap("android.widget.Switch")
    assert find("android.widget.Switch").get("checked")=="true"
    tap("Сепия")
    find("Изменено: 3 из 6")


def create(key, name, race=True):
    if key != "A":
        tap("Создать "+key)
    tap("android.widget.EditText")
    shell("input","text",name)
    find(name)
    if "mInputShown=true" in shell("dumpsys","input_method"):
        shell("input","keyevent","4")
        time.sleep(.5)
    find(name)
    if key=="A" and race:
        find("Оформление")
        find("Помощь")
        find("Изменено: 0 из 6")
        shot("defaults")
        set_large()
        tap("Сбросить")
        find("Значения восстановлены. Изменено: 0 из 6")
        assert "24 sp," in find("android.widget.SeekBar").get("content-desc","")
        assert find("android.widget.Switch").get("checked")=="false"
        assert find("Светлая").get("checked")=="true"
        shot("reset")
        set_large()
        scroll_rules(True)
        tap("Длинный")
        tap("Медленно")
        tap("Тренировка")
        scroll_rules(False)
        find("Изменено: 6 из 6")
        shot("edited")
        rotate(1)
        rotate(0)
        find(name)
        find("Изменено: 6 из 6")
        assert find("Сепия").get("checked")=="true"
        assert find("android.widget.Switch").get("checked")=="true"
        print("Editor bounds, reset, rotation and draft OK",flush=True)
    tap("Сохранить")


create("A",names["A"])
find("Запустить "+titles["A"])
assert not shell("pidof",game,"||","true")
tap("Запустить "+titles["A"])
find(names["A"])
count("Вариант A v3",0)
shot("result")
print("SAF to named variant in one launch tap",flush=True)
cold(control)
create("B",names["A"])
find("Имя варианта B")
tap("Отмена")
tap("Мои профили")
tap("Testgame A · Morning")
tap("Копировать")
tap("Сбросить")
tap("android.widget.EditText")
shell("input","text","Evening")
if "mInputShown=true" in shell("dumpsys","input_method"):
    shell("input","keyevent","4")
    time.sleep(.5)
tap("Сохранить")
cold(control)
find("Запустить "+titles["B"])
shot("profiles")
assert not shell("pidof", game, "||", "true")
denied = subprocess.run(["adb","shell","am","start","-W","-n",game+"/.Variant",
                         "-a",game+".v3.A","--es","sha256",baseline[0]],
                        text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
assert "Permission Denial" in denied.stdout and game+".SELECT" in denied.stdout, denied.stdout
assert not shell("pidof", game, "||", "true")
print("Cancel and external caller denied", flush=True)
for key in ("A","B"):
    variant(key,0)
    for _ in range(3):
        tap("Прыжок +2")
    if key=="A":
        count("Вариант A v3",6)
        find("Подсказка: шаг +1")
        tap("Прыжок +2")
        count("Вариант A v3",6,misses=1)
        shot("practice")
    else:
        count("Вариант B v3",0,misses=1)
        shot("normal")
motion=shell("logcat","-d","-s","SlotsMotion:I")
times={300:[],900:[]}
for target,elapsed in re.findall(r"target=(\d+) elapsed=(\d+)",motion):
    times[int(target)].append(int(elapsed))
print("Animation times",times,flush=True)
import statistics
assert statistics.median(times[900]) > statistics.median(times[300]) + 200
variant("A",6,misses=1)
tap("Шаг +1")
count("Вариант A v3",7,wins=1,misses=1)
shot("finish")
variant("B",0,misses=1)
tap("Прыжок +2")
variant("A",7,wins=1,misses=1)
variant("B",2,misses=1)
cold(game)
count("Оригинал", 3)
assert identity() == baseline
print("after", baseline)
verify_pair()

# The same names and slot IDs must select a different app and storage.
def read_slot(key, page):
    cold(control)
    tap("Открыть Reader")
    tap("Запустить "+titles[key])
    find("Reader "+key+" · "+names[key])
    find(f"Страница {page} из 6")
    assert not shell("pidof",game,"||","true")
    print("Reader",key,page,flush=True)


cold(reader)
find("Reader · Оригинал")
tap("Дальше")
tap("Дальше")
tap("Дальше")
find("Страница 4 из 6")
cold(control)
# Replace only the disposable emulator's imported test files, keeping the picker compact.
adb("push","unsigned.apk","/sdcard/Download/bad.apk")
adb("push","reader.apk","/sdcard/Download/own.apk")
pick("bad.apk")
find("Подпись отсутствует или APK повреждён")
no_launch()
tap("Назад")
print("Unsigned APK denied",flush=True)
pick("own.apk")
find("Reader · совместимо")
tap("Создать A · настройки")
tap("Мята")
tap("android.widget.Switch")
# On compact displays the second navigation choice is below the fold.
w,h=shot("reader-paper")
shell("input","swipe",str(w//2),str(int(h*.69)),str(w//2),str(int(h*.28)),"340")
time.sleep(.5)
tap("Две")
assert find("Две").get("checked")=="true"
shot("reader-navigation")
shell("input","swipe",str(w//2),str(int(h*.28)),str(w//2),str(int(h*.69)),"340")
time.sleep(.5)
find("Изменено: 3 из 3")
shot("reader-form")
create("A",names["A"],False)
create("B",names["B"])
read_slot("A",1)
tap("Дальше")
find("Страница 3 из 6")
assert "1. За мысом" in shell("cat","/data/local/tmp/slots.xml")
shot("reader-result")
read_slot("B",1)
tap("Дальше")
find("Страница 2 из 6")
read_slot("A",3)
read_slot("B",2)
variant("A",7,wins=1,misses=1)
exec(Path("lifecycle.py").read_text())
assert "Success" in adb("install","-r","reader2.apk")
cold(control)
tap("Мои профили")
import_file("ModKit-Reader-A.txt")
find("Профиль не соответствует установленной версии")
quiet()
print("Stale import rejected after update",flush=True)
cold(control)
find("Запустить "+titles["A"])
tap("Открыть Reader")
for key in names:
    find(names[key]+" · устарел")
    tap("Обновить "+key)
    tap("Подтвердить обновление")
    find("Запустить "+titles[key])
    assert not shell("pidof",reader,"||","true")
read_slot("A",3)
read_slot("B",2)
cold(reader)
find("Страница 4 из 6")
play("Reader","C",3,upgrade=True)
play("Reader","D",5,upgrade=True)
print("Reader migration: original=4, A=3, B=2",flush=True)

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
variant("A",7,wins=1,misses=1)
variant("B",2,misses=1)
cold(game)
count("Оригинал",3)
assert identity("game2.apk") == updated
play("Testgame","C",1,upgrade=True)
play("Testgame","D",2,upgrade=True)
print("Updated without deletion",updated,flush=True)
assert "Success" in adb("install","-r","game3.apk")
cold(control)
find("Версия или подпись приложения не поддерживается. Запуск заблокирован. Сохранённые варианты остаются на месте.")
assert not shell("pidof",game,"||","true")
cold(game)
count("Оригинал",3)
assert identity("game3.apk")[1] == baseline[1]
print("Unsupported v3 blocked, original preserved")
read_slot("A",3)

previous_state(False)
