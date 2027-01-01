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
