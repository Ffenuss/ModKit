"""Drive installed APKs through the launcher and visible controls only."""
import hashlib,re,subprocess,sys,time
from pathlib import Path
from xml.etree import ElementTree as ET

api,mode=sys.argv[1:]
control="dev.modkit.waveskit.control"
game="dev.modkit.waveskit.game"
old="dev.modkit.offline.exercise"
manager="kit/ModKit-Waves-1.0.apk"
waves="kit/Waves-2.0.apk"
def adb(*args):
    return subprocess.check_output(["adb",*map(str,args)],timeout=80).decode().strip()
def sh(*args):return adb("shell",*args)
def snap(label):
    time.sleep(.6)
    png=subprocess.check_output(["adb","exec-out","screencap","-p"])
    assert png.startswith(b"\x89PNG") and len(png)>5000
    Path("screens",api+"-"+mode+"-"+label+".png").write_bytes(png)
def install(file,update=False):
    assert "Success" in adb("install","-r" if update else "-R",file)
def verify(pkg,file):
    path=sh("pm","path",pkg)
    assert path.startswith("package:") and "\n" not in path
    actual=sh("sha256sum",path[8:]).split()[0]
    assert actual==hashlib.sha256(Path(file).read_bytes()).hexdigest()
    print("UNCHANGED",api,pkg,actual,flush=True)
def nodes():
    sh("uiautomator","dump","/data/local/tmp/waves.xml")
    return list(ET.fromstring(sh("cat","/data/local/tmp/waves.xml")).iter("node"))
def bounds(n):
    return list(map(int,re.findall(r"\d+",n.get("bounds"))))
def find(label,scroll=False):
    for i in range(9):
        ui=nodes()
        for n in ui:
            if label.casefold() in [n.get(attr,"").casefold() for attr in ("text","content-desc","class")]:
                x,y,r,b=bounds(n)
                if b-y>=22:return n
        if scroll and i>=1:
            views=[n for n in ui if n.get("class")=="android.widget.ScrollView" and n.get("scrollable")=="true"]
            if views:
                x,y,r,b=bounds(views[-1])
                sh("input","swipe",x+8,y+3*(b-y)//4,x+8,y+(b-y)//4,470)
        time.sleep(.35)
    raise AssertionError((label,[n.get("text") for n in ui]))
def tap(label,scroll=False):
    x,y,r,b=bounds(find(label,scroll))
    sh("input","tap",(x+r)//2,(y+b)//2)
    time.sleep(.45)
def launch():
    sh("am","force-stop",control)
    sh("am","start","-W","-n",control+"/.Control")
    find("Открыть Волны")
def cold():
    sh("am","force-stop",game)
    launch()
    tap("Открыть Волны")
def create(slot,name):
    tap("Создать "+slot,True)
    tap("android.widget.EditText")
    sh("input","text",name)
    if "mInputShown=true" in sh("dumpsys","input_method"):
        sh("input","keyevent","BACK")
    time.sleep(.5)
def wave(w,h):find(f"Волна {w} · здоровье {h}")
def enable(label):
    tap(label,True)
    assert find(label).get("checked")=="true"
def scale(title,maximum):
    n=find("android.widget.SeekBar" if title=="Урон" else title+" · 100%, диапазон 100–200%",True)
    x,y,r,b=bounds(n)
    sh("input","tap",r-4 if maximum else (x+r)//2,(y+b)//2)
    find(title+" · "+("200" if maximum else "150")+"%, диапазон 100–200%")

assert sh("getprop","ro.build.version.sdk")==api
sh("wm","size","1080x2160")
sh("wm","density","360")
time.sleep(2)
if mode=="upgrade":
    install("fixtures/previous.apk")
    install(manager)
    cold()
    create("A","Morning")
    enable("Усиление")
    scale("Урон",False)
    tap("Сохранить")
    tap("Запустить A · Morning",True)
    tap("Удар")
    wave(1,15)
    install(waves,True)
    cold()
    tap("Обновить A",True)
    tap("Отмена")
    cold()
    find("Morning · устарел")
    tap("Обновить A",True)
    tap("Подтвердить обновление")
    assert not sh("pidof",game,"||","true")
    tap("Запустить A · Morning",True)
    wave(1,15)
    tap("Удар")
    wave(2,30)
    verify(game,waves)
    print("KIT_MIGRATION_OK")
    sys.exit()

install("../offline-rules/probe.apk")
sh("am","start","-W","-n",old+"/dev.modkit.offline.Main")
tap("Оригинал")
tap("Удар")
wave(1,20)
install(manager)
cold()
find("Проверить снова")
assert not any(n.get("text","").startswith("Создать") for n in nodes())
print("UNSUPPORTED_OK",flush=True)
install(waves)
verify(game,waves)
verify(control,manager)
launch()
snap("01-home")
tap("Открыть Волны")
tap("Играть без профиля")
tap("Удар")
wave(1,20)
tap("Закрыть оригинал")
create("A","Morning")
enable("Усиление")
scale("Урон",False)
snap("02-profile")
tap("Сохранить")
snap("03-launch")
tap("Запустить A · Morning",True)
tap("Удар")
wave(1,15)
tap("Завершить волну")
snap("04-confirm")
tap("Отмена")
wave(1,15)
tap("Завершить волну")
tap("Перейти")
wave(2,30)
tap("Завершить волну")
find("Перейти")
cold()
tap("Запустить A · Morning",True)
wave(2,30)
tap("К профилям")
create("B","Training")
tap("Парный",True)
enable("Неуязвимость")
scale("Очки",True)
scale("Опыт",True)
for label in ["Магнит","Две карты","Пауза дрона"]:enable(label)
snap("05-match")
tap("Сохранить")
tap("Запустить B · Training",True)
tap("Арена")
tap("Держать позицию")
find("Очки 40 · опыт 20 · дрон 350 м · карты 0")
tap("Ствол +5",True)
tap("Броня · половина урона",True)
cold()
tap("Запустить B · Training",True)
tap("Арена")
tap("Держать позицию")
find("Очки 60 · опыт 30 · дрон 350 м · карты 2")
find("Щит 100 · башня 60 · путь 0 м\nВремя 2000 мс · навык 0 мс")
snap("06-arena")
tap("К профилям",True)
tap("Играть без профиля")
wave(1,20)
snap("07-original")
sh("am","force-stop",old)
sh("am","start","-W","-n",old+"/dev.modkit.offline.Main")
tap("Оригинал")
wave(1,20)
verify(old,"../offline-rules/probe.apk")
verify(game,waves)
verify(control,manager)
print("KIT_OK",api,"original=1/20 legacy=1/20 A=2/30 B=60/30/2",flush=True)
