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
    print("FOCUS",[s for s in sh("dumpsys","window").splitlines() if "mCurrentFocus" in s][:1],flush=True)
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

def scroll(back=False):
    # Drag on the label margin inside the dialog, never on a slider.
    sh("uiautomator","dump","/data/local/tmp/link.xml")
    nodes=ET.fromstring(sh("cat","/data/local/tmp/link.xml")).iter("node")
    views=[v for v in nodes if v.get("class")=="android.widget.ScrollView" and v.get("scrollable")=="true"]
    if not views:return
    x,y,r,b=map(int,re.findall(r"\d+",views[-1].get("bounds")))
    start,end=y+(b-y)*3//4,y+(b-y)//4
    if back:start,end=end,start
    sh("input","swipe",x+8,start,x+8,end,550)
    time.sleep(.6)

def slider(title):
    for _ in range(3):
        sh("uiautomator","dump","/data/local/tmp/link.xml")
        nodes=ET.fromstring(sh("cat","/data/local/tmp/link.xml")).iter("node")
        for v in nodes:
            if v.get("class")=="android.widget.SeekBar" and v.get("content-desc","").startswith(title+" · "):
                x,y,r,b=map(int,re.findall(r"\d+",v.get("bounds")))
                if b-y>=60:return v.get("content-desc").split(",")[0],(x,y,r,b)
        scroll()
    raise AssertionError("Missing slider "+title)

def tune():
    for title,target in zip(["Входящий урон","Скорость атаки","Передвижение","Восстановление","Темп"],[50,200,200,50,200]):
        current,(x,y,r,b)=slider(title)
        assert current==title+" · 100%",current
        sh("input","tap",r-4 if target==200 else x+4,(y+b)//2)
        time.sleep(.3)
        value,_=slider(title)
        assert value==title+" · "+str(target)+"%",value
        print("SLIDER",value,flush=True)
    scroll(True)
    scroll(True)

def read_arena(fast):
    import struct,subprocess
    time.sleep(1.2)
    status=("Щит 90 · башня 30 · путь 400 м\nВремя 2000 мс · навык 0 мс" if fast else
            "Щит 80 · башня 60 · путь 100 м\nВремя 1000 мс · навык 1000 мс")
    locate(status)
    tree=ET.fromstring(sh("cat","/data/local/tmp/link.xml"))
    view,=[v for v in tree.iter("node") if v.get("content-desc")=="Арена"]
    x,y,r,b=map(int,re.findall(r"\d+",view.get("bounds")))
    img=subprocess.check_output(["adb","exec-out","screencap"])
    width,height,fmt=struct.unpack_from("<III",img)
    start=len(img)-width*height*4
    assert start in (12,16) and fmt in (1,2)
    def pixel(frac):
        off=start+4*(int(y+.62*(b-y))*width+int(x+frac*(r-x)))
        return list(img[off:off+3])
    before,after=pixel(.26),pixel(.86)
    assert (after if fast else before)==[71,220,255] and (before if fast else after)!=[71,220,255],(before,after)
    print("ARENA_RGB",before,after,status.replace("\n"," "),flush=True)

def original():
    sh("am","force-stop",game)
    sh("am","start","-W","-n",game+"/dev.modkit.offline.Main")
    tap("Оригинал")

# The last Godot cold start is still foreground. Finish our own fixture
# before changing display metrics so its surface cannot reclaim the task.
sh("am","force-stop",ctx["pkg"])
sh("input","keyevent","HOME")
sh("wm","size","1080x3000")
sh("wm","density","240")
time.sleep(2)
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
tune()
tap("Сбросить")
time.sleep(.6)  # tune checks every reset value before changing it again
tune()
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
tap("Арена")
tap("Импульс и бег")
read_arena(False)
tap("Импульс и бег")
locate("Импульс восстанавливается")
open_game()
tap("Запустить B · Auto")
tap("Арена")
tap("Импульс и бег")
read_arena(True)
open_game()
tap("Запустить B · Auto")
tap("Арена")
read_arena(True)
tap("Импульс и бег")
locate("Победа")
open_game()
tap("Запустить A · Wide")
tap("Арена")
locate("Щит 100 · башня 100 · путь 0 м\nВремя 0 мс · навык 0 мс")
original()
tap("Арена")
read_arena(False)
verify()
print("FOUR_OK original=1/10 A=3/30 B=2/30; pending clear discarded",flush=True)
