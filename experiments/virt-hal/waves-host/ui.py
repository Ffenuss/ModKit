import subprocess as sp, time, re, xml.etree.ElementTree as ET
def adb(*args):
    return sp.check_output(['adb',*args],text=True).strip()
def click(text, fallback=None):
    for i in range(12):
        adb('shell','uiautomator','dump','/sdcard/window.xml')
        rows=list(ET.fromstring(adb('shell','cat','/sdcard/window.xml')).iter('node'))
        def press(r):
            x,y,u,v=map(int,re.findall(r'\d+',r.attrib['bounds']))
            adb('shell','input','tap',str((x+u)//2),str((y+v)//2))
            print('selected',r.get('text'),flush=True)
            time.sleep(2)
        for r in rows:
            if text.casefold() in r.get('text','').casefold() and (fallback or text=='Downloads' or r.get('class')=='android.widget.Button') and r.get('enabled')=='true':
                press(r)
                return
        if fallback and i==1:
            for r in rows:
                if r.get('content-desc') in ('Show roots','Open navigation drawer','Show navigation drawer'):
                    press(r)
                    click('Downloads')
                    break
        time.sleep(1)
    raise AssertionError([r.get('text') for r in rows][:24])
print(adb('install','experiments/virt-hal/fulldisk/Host.apk'))
for name in ['ModKit-Waves-1.0.apk','Waves-2.0.apk']:
    adb('push','accepted/'+name,'/sdcard/Download/'+name)
    adb('shell','am','broadcast','-a','android.intent.action.MEDIA_SCANNER_SCAN_FILE','-d','file:///sdcard/Download/'+name)
adb('shell','am','start','-n','dev.modkit.waveshost/.Intake')
for name in ['ModKit-Waves','Waves-2.0']:
    click('Выбрать APK')
    click(name,True)
click('Подготовить диск')
adb('shell','uiautomator','dump','/sdcard/status.xml')
print(adb('shell','cat','/sdcard/status.xml')[:1400])
assert 'Диск проверен' in adb('shell','cat','/sdcard/status.xml')
click('Запустить Android')
start=time.monotonic()
peak=0
try:
    for i in range(230):
        time.sleep(5)
        trace=adb('logcat','-d','-s','WavesVM:I','AndroidRuntime:E')
        if 'FATAL EXCEPTION' in trace or 'E WavesVM' in trace:raise RuntimeError(trace[-1600:])
        for line in adb('shell','ps','-A','-o','RSS,NAME').splitlines():
            if 'libvirtprobe' in line:peak=max(peak,int(line.split()[0]))
        if 'frame bytes=691215' in trace:break
    else:raise TimeoutError()
finally:
    print('elapsed',time.monotonic()-start,'peak KiB',peak)
    print(adb('logcat','-d','-s','WavesVM:I','AndroidRuntime:E')[-1800:])

time.sleep(18)
import pathlib
def report():
    for name in ['uart','diag','errors']:
        data=sp.check_output(['adb','exec-out','run-as','dev.modkit.waveshost','cat','cache/'+name])
        print(name,len(data))
        for l in [r for r in data.decode(errors='replace').splitlines() if re.search(r'vdb|:08.0/|vfat|FAT-fs|sdcardfs|vold.*(disk|mount|volume|public|fsck)|[Ff]ailed to mount|StorageManagerService.*(volume|disk)|fsck_msdos|voldmanaged|No filesystem|android.intent.action.MAIN.*HOME|No home screen|no launcher|PackageInstaller.*not found|DocumentsUI.*not found',r,re.I)][-42:]:print(l[:230])
report()
adb('shell','input','swipe','535','1550','535','410','460')
time.sleep(22)
print(adb('logcat','-d','-s','WavesVM:I','AndroidRuntime:E')[-1100:])
report()
