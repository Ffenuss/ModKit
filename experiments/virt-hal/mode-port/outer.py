from pathlib import Path
import subprocess
base=Path("experiments/virt-hal")
exec((base/"waves-product/ui.py").read_text().split("ids=set()")[0])
click("Запустить Android")
start=time.monotonic()
for i in range(150):
    time.sleep(5)
    log=adb('logcat','-d','-s','WavesVM:I','AndroidRuntime:E','VMStatus:I')
    if 'E WavesVM' in log or 'FATAL EXCEPTION' in log:raise RuntimeError(log[-1400:])
    if 'frame bytes=' in log:break
else:raise TimeoutError(log[-800:])
print("RELEASE_BOOT",time.monotonic()-start,log[-640:],flush=True)
def shot(name):
    image=subprocess.check_output(['adb','exec-out','screencap','-p'])
    Path(name+".png").write_bytes(image)
    print(name,subprocess.check_output(['tesseract',name+".png","stdout","--psm","11"]).decode()[:400],flush=True)
shot('boot')
time.sleep(45)
shot('home')
adb('shell','uiautomator','dump','/sdcard/outer.xml')
items=list(ET.fromstring(adb("shell","cat","/sdcard/outer.xml")).iter('node'))
assert any(r.get('text')=='Не подтверждено' for r in items)
assert not any("Профиль ·" in r.get('text','') for r in items)
print("UNCONFIRMED BEFORE GAME")
