"""Outer emulator only. No VM ports: a user tap must fail closed."""
import subprocess as sp, re,time,xml.etree.ElementTree as ET
def adb(*args):
    return sp.check_output(['adb',*args]).decode()
def view(text):
    for k in range(6):
        time.sleep(2)
        adb("shell","uiautomator","dump","/sdcard/inbox.xml")
        for n in ET.fromstring(adb('shell','cat','/sdcard/inbox.xml')).iter("node"):
            if text.lower() in n.get('text','').lower() and n.get('package')=='dev.modkit.inbox':
                print("PASS",text)
                return [int(x) for x in re.findall(r'\d+',n.get("bounds"))]
    print(adb("logcat","-d","-s","AndroidRuntime:E")[-1500:])
    raise AssertionError(text)
adb("shell","monkey","-p","dev.modkit.inbox","-c","android.intent.category.LAUNCHER","1")
x,y,X,Y=view("Установить менеджер")
adb("shell","input","tap",str((x+X)//2),str((y+Y)//2))
view("Передача или проверка не удалась")

# Only the signed transport fixture is installed by the outer harness.
adb("install","experiments/virt-hal/inbox/LocalPair.apk")
adb("shell","monkey","-p","dev.modkit.inbox","-c","android.intent.category.LAUNCHER","1")
def screen():
    adb("shell","uiautomator","dump","/sdcard/inbox.xml")
    return list(ET.fromstring(adb('shell','cat','/sdcard/inbox.xml')).iter("node"))
def hit(node):
    x,y,X,Y=map(int,re.findall(r'\d+',node.get("bounds")))
    print("TAP",node.get("package"),node.get("text"),flush=True)
    adb("shell","input","tap",str((x+X)//2),str((y+Y)//2))
def drive():
    done=set()
    for _ in range(28):
        time.sleep(2)
        nodes=screen()
        print("WINDOW",[(r.get("package"),r.get("text")) for r in nodes if r.get("text")][:10],flush=True)
        for r in nodes:
            p=r.get("package")
            t=r.get("text","").lower()
            if p=="dev.modkit.inbox":
                if t=="открыть менеджер":
                    assert {"first","second","revoked"}<=done
                    print("PASS both installed, verified, permission revoked")
                    return
                pairs={"установить менеджер":"first","установить игру":"second","отключить разрешение":"off"}
                if t in pairs and pairs[t] not in done:
                    done.add(pairs[t]);hit(r);break
            if p=="com.android.packageinstaller" and t in ("settings","install","done"):
                hit(r);break
            if p=="com.android.settings" and r.get("checkable")=="true" and any("import"==q.get("text","").lower() for q in nodes):
                if r.get("checked")=="false" and "on" not in done:
                    done.add("on");hit(r);break
                if "off" in done and r.get("checked")=="true":
                    hit(r);break
                if "off" in done and r.get("checked")=="false":done.add("revoked")
                if "off" not in done and "on" in done:
                    # Avoid backing out of a still active installer when Settings transiently resurfaces.
                    time.sleep(4)
                    if not any(x.get('package')=='com.android.settings' for x in screen()):break
                adb("shell","input","keyevent","4");break
    raise AssertionError(done)
try:drive()
finally:print(adb("logcat","-d","-s","Inbox:I","Transport:I","AndroidRuntime:E")[-1400:])
