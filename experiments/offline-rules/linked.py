"""Run the existing real three-client regression, then exercise the same manager with Waves."""
import runpy
from pathlib import Path
import hashlib,re,time,xml.etree.ElementTree as ET

def enable(title):
    # TalkBack text on API 29 includes the localized switch state.
    def switch():
        sh("uiautomator","dump","/data/local/tmp/link.xml")
        tree=ET.fromstring(sh("cat","/data/local/tmp/link.xml"))
        node,=[v for v in tree.iter("node") if v.get("class")=="android.widget.Switch"
               and v.get("content-desc")==title]
        return node
    node=switch()
    assert node.get("checked")=="false"
    x,y,r,b=map(int,re.findall(r"\d+",node.get("bounds")))
    sh("input","tap",(x+r)//2,(y+b)//2)
    time.sleep(.4)
    assert switch().get("checked")=="true"


ctx=runpy.run_path("../godot/link/check.py")
sh,adb,tap,locate,manager=[ctx[k] for k in ("sh","adb","tap","locate","manager")]
game="dev.modkit.offline.exercise"
def verify():
    digest=hashlib.sha256(Path("waves.apk").read_bytes()).hexdigest()
    assert sh("sha256sum",sh("pm","path",game).split("package:")[1]).split()[0]==digest
    print("WAVES_APK",digest,flush=True)

def open_game():
    sh("am","force-stop",game)
    manager()
    tap("Открыть Волны")

def form(slot):
    tap("Создать "+slot)
    tap("android.widget.EditText")
    sh("input","text","Wide" if slot=="A" else "Auto")
    if "mInputShown=true" in sh("dumpsys","input_method"):
        sh("input","keyevent","4")

def state(w,h):
    locate(f"Волна {w} · здоровье {h}")
    print("WAVE",w,h,flush=True)

def original():
    sh("am","force-stop",game)
    sh("am","start","-W","-n",game+"/dev.modkit.offline.Main")
    tap("Оригинал")

sh("wm","size","1080x2200")
sh("wm","density","320")
assert "Success" in adb("install","-R","waves.apk")
verify()
original()
tap("Удар")
tap("Удар")
state(1,10)
open_game()
form("A")
enable("Усиление")
x,y,r,b=locate("android.widget.SeekBar")
sh("input","tap",(x+r)//2,(y+b)//2)
locate("Урон · 150% (100–200%)\nПроцент базового урона")
enable("Автобой")
tap("Сохранить")
locate("Имя варианта A")
tap("Отмена")
open_game()
form("A")
enable("Усиление")
x,y,r,b=locate("android.widget.SeekBar")
sh("input","tap",(x+r)//2,(y+b)//2)
tap("Сохранить")
assert not sh("pidof",game,"||","true")
tap("Запустить A · Wide")
state(1,30)
tap("Удар")
state(1,15)
tap("Удар")
state(2,30)
tap("Завершить волну")
tap("Отмена")
state(2,30)
tap("Завершить волну")
tap("Перейти")
state(3,30)
tap("Завершить волну")
locate("Перейти")
open_game()
tap("Запустить A · Wide")
state(3,30)
open_game()
form("B")
enable("Автобой")
tap("Сохранить")
tap("Запустить B · Auto")
for w,h in [(1,20),(1,10),(2,30)]:
    tap("Пропустить ход")
    state(w,h)
open_game()
for app in ["Reader","Testgame","Orbit Tap","Волны"]:
    tap("Открыть "+app)
    locate("Wide · устарел" if app=="Testgame" else "Запустить A · Wide")
tap("Запустить B · Auto")
state(2,30)
open_game()
tap("Запустить A · Wide")
state(3,30)
original()
state(1,10)
verify()
print("FOUR_OK original=1/10 A=3/30 B=2/30; pending clear discarded",flush=True)
