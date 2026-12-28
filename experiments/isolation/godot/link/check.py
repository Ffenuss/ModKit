import hashlib,re,subprocess,time,xml.etree.ElementTree as ET
from pathlib import Path
pkg="dev.modkit.orbitlinked"
def adb(*args):
    return subprocess.check_output(["adb",*map(str,args)],text=True).strip()
def sh(*args):return adb("shell",*args)
pid=None
def logs():
    return "\n".join(s for s in adb("logcat","-d","--pid="+pid).splitlines()
                     if any(k in s for k in ["ORBIT_","godot","FATAL EXCEPTION","OrbitModes","SCRIPT ERROR"]))
def event(pattern):
    for _ in range(55):
        s=logs()
        found=re.search(pattern,s)
        if found:return found
        time.sleep(.35)
    raise AssertionError(s[-2400:])
def check_hash():
    path=sh("pm","path",pkg)
    assert path.startswith("package:") and "\n" not in path
    assert sh("sha256sum",path[8:]).split()[0]==digest

host="dev.modkit.scanpreview.control"
def locate(label):
    for attempt in range(9):
        sh("uiautomator","dump","/data/local/tmp/link.xml")
        nodes=list(ET.fromstring(sh("cat","/data/local/tmp/link.xml")).iter("node"))
        for v in nodes:
            if label.casefold()==v.get("text","").casefold() or label==v.get("class"):
                return list(map(int,re.findall(r"\d+",v.get("bounds"))))
        if attempt in (2,5) and label.startswith(("Запустить ","Создать ")):
            sh("input","swipe","160","450","160","190","370")
    raise AssertionError((label,[v.get("text") for v in nodes]))
def tap(label):
    x,y,r,b=locate(label)
    sh("input","tap",(x+r)//2,(y+b)//2)
    time.sleep(.5)
def manager():
    sh("am","force-stop",host)
    sh("am","start","-W","-n",host+"/.Control")
def create(key):
    tap("android.widget.EditText")
    sh("input","text",names[key])
    if "mInputShown=true" in sh("dumpsys","input_method"):sh("input","keyevent","4")
    x,y,r,b=locate("android.widget.SeekBar")
    sh("input","tap",r-4 if key=="A" else x+4,(y+b)//2)
    locate("Радиус · "+("36" if key=="A" else "20")+" px (20–36 px)\nРадиус цели в пикселях")
    tap("Сохранить")
    locate("Запустить "+key+" · "+names[key])
    assert not sh("pidof",pkg,"||","true")
def choose(slot,hits):
    global pid
    sh("am","force-stop",pkg)
    time.sleep(.9)
    if slot=="original":
        sh("am","start","-W","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-p",pkg)
    else:
        manager()
        tap("Запустить "+slot+" · "+names[slot])
    for _ in range(30):
        pid=sh("pidof",pkg,"||","true")
        if pid.isdigit():break
        time.sleep(.3)
    if not pid.isdigit():
        print(adb("logcat","-d","-s","AndroidRuntime:E")[-1600:])
        raise AssertionError("Game not running "+slot)
    time.sleep(3)
    sh("uiautomator","dump","/data/local/tmp/link.xml","||","true")
    if "Viewing full screen" in sh("cat","/data/local/tmp/link.xml","||","true"):tap("Got it")
    ready=event(r"ORBIT_READY (\w+) (\d+) (\d+) (\d+) (\d+) (\d+) (\d+)")
    print(ready.group(0),flush=True)
    assert ready[1]==slot and int(ready[2])=={"original":27,"A":36,"B":20}[slot] and int(ready[3])==hits
    check_hash()
    time.sleep(1.2)
    coords=tuple(map(int,ready.groups()[3:]))
    # Verify that the game also drew its light target on the dark playing field.
    import struct
    img=subprocess.check_output(["adb","exec-out","screencap"])
    width,height,fmt=struct.unpack_from("<III",img)
    start=len(img)-width*height*4
    assert start in (12,16) and fmt in (1,2),(width,height,fmt,start)
    x,y=coords[:2]
    center=start+4*(y*width+x)
    rgb=list(img[center:center+3])
    print("target RGB",rgb,flush=True)
    assert min(rgb)>140 and rgb[0]>200,(coords,rgb)
    return coords
def touch(point,slot,expected,seq=1):
    sh("input","tap",*point)
    result=event(r"ORBIT_RESULT (\w+) "+str(seq)+r" (\d+) (\d+) (\d+) (\d+)")
    print(result.group(0),flush=True)
    assert result[1]==slot and int(result[2])==expected,logs()[-1300:]
    assert abs(int(result[5])-(0 if seq==2 else 34))<=3
digest=hashlib.sha256(Path("orbit.apk").read_bytes()).hexdigest()
assert "Success" in adb("install","-R","orbit.apk")
check_hash()

apps={"Testgame":("game","Original"),"Reader":("reader","Reader")}
for base,_ in apps.values():
    assert "Success" in adb("install","-R",base+".apk")
names={"A":"Wide","B":"Small"}
assert "Success" in adb("install","-R","control.apk")
x,y,u,v=choose("original",0)
touch((u,v),"original",0)
touch((x,y),"original",1,2)
sh("am","force-stop",pkg)
adb("push","orbit.apk","/sdcard/Download/orbit.apk")
manager()
tap("Проверить APK")
tap("orbit.apk")
locate("Orbit Tap · совместимо")
locate("Разрешено приложением: Радиус")
xml=sh("cat","/data/local/tmp/link.xml")
if "Godot (" not in xml:
    sh("input","swipe","160","450","160","170","400")
    sh("uiautomator","dump","/data/local/tmp/link.xml")
    assert "Godot (" in sh("cat","/data/local/tmp/link.xml")
    sh("input","swipe","160","160","160","480","400")
tap("Создать A · настройки")
create("A")
tap("Создать B")
create("B")
print("SAF and two profiles OK",flush=True)
for start in [0,1]:
    x,y,u,v=choose("A",start)
    touch((u,v),"A",start+1)
x,y,u,v=choose("B",0)
touch((u,v),"B",0)
def cold_native(title,variant,first):
    base,activity=apps[title]
    native="dev.modkit.scanpreview."+base
    game=base=="game"
    sh("am","force-stop",native)
    if variant:
        manager()
        tap("Открыть "+title)
        if first:
            tap("Создать A")
            tap("android.widget.EditText")
            sh("input","text","Wide")
            if "mInputShown=true" in sh("dumpsys","input_method"):
                sh("input","keyevent","4")
                time.sleep(.5)
            if game:
                locate("android.widget.SeekBar")
            else:
                tap("Мята")
            tap("android.widget.Switch")
            tap("Сохранить")
            assert not sh("pidof",native,"||","true")
        tap("Запустить A · Wide")
    else:
        sh("am","start","-W","-n",native+"/."+activity)
    if first:
        if game:tap("Прыжок +2" if variant else "Шаг +1")
        else:
            tap("Дальше")
            if variant:tap("Дальше")
    value=(2 if variant else 1)+(0 if game else 1)
    locate(("Позиция "+str(value)+" из 5") if game else ("Страница "+str(value)+" из 6"))
    screen=sh("cat","/data/local/tmp/link.xml")
    if variant:
        assert ("24 sp · Светлая · с подсказкой" if game else "1. За мысом") in screen,screen[:1800]
    path=sh("pm","path",native).split("package:")[1]
    assert sh("sha256sum",path).split()[0]==hashlib.sha256(Path(base+".apk").read_bytes()).hexdigest()
    print("NATIVE",title,"variant" if variant else "original",value,"initial" if first else "cold",flush=True)
    sh("am","force-stop",native)
sh("am","force-stop",pkg)
for first in (True,False):
    for variant in (False,True):
        for title in apps:cold_native(title,variant,first)
manager()
tap("Открыть Testgame")
tap("Открыть Reader")
tap("Открыть Orbit Tap")
locate("Запустить A · Wide")
print("SWITCH_OK",flush=True)
assert "Success" in adb("install","-r","game2.apk")
manager()
tap("Открыть Testgame")
locate("Wide · устарел")
assert not sh("pidof","dev.modkit.scanpreview.game","||","true")
assert "Запустить A · Wide" not in sh("cat","/data/local/tmp/link.xml")
print("STALE_OK",flush=True)
for name,value in [("original",1),("A",2),("B",0)]:
    choose(name,value)
check_hash()
print("ORBIT_SLOTS_OK original=1 A=2 B=0",digest,flush=True)
