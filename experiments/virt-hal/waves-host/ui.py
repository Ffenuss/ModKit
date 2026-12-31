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
        if 'frame bytes=' in trace:
            assert 'frame bytes=691215' in trace,trace[-300:]
            break
    else:raise TimeoutError()
finally:
    print('elapsed',time.monotonic()-start,'peak KiB',peak)
    print(adb('logcat','-d','-s','WavesVM:I','AndroidRuntime:E')[-1800:])

time.sleep(85)
import pathlib
def report():
    for name in ['uart','diag','errors']:
        data=sp.check_output(['adb','exec-out','run-as','dev.modkit.waveshost','cat','cache/'+name])
        print(name,len(data))
        if name=="errors":print(data[:280])
        for l in [r for r in data.decode(errors='replace').splitlines() if re.search(r'InputReader|InputDispatcher|[Tt]ablet|[Vv]irtio.*[Kk]eyboard|ActivityTaskManager: START|avc:.*(vold|vfat|mnt_media)|vdb|Keyguard.*(unlock|dismiss|showing)|ExternalStorageService|StorageSession|MediaProvider.*(timed|exception|fail|start)|FUSE.*(error|fail)|vold.*(error|fail)|:08.0/|vfat|FAT-fs|sdcardfs|vold.*(disk|mount|volume|public|fsck)|[Ff]ailed to mount|StorageManagerService.*(volume|disk)|fsck_msdos|voldmanaged|No filesystem|android.intent.action.MAIN.*HOME|No home screen|no launcher|PackageInstaller.*not found|DocumentsUI.*not found',r,re.I)][-36:]:print(l[:230])
report()
width,height=map(int,adb('shell','wm','size').split()[-1].split('x'))
from PIL import Image
import io
def ocr(tag):
    raw=sp.check_output(['adb','exec-out','run-as','dev.modkit.waveshost','cat','no_backup/latest.ppm'])
    assert len(raw)==691215
    img=Image.open(io.BytesIO(raw))
    img.resize((1080,1920)).save('guest.png')
    result=sp.check_output(['tesseract','guest.png','stdout','--psm','11','tsv'],text=True)
    words=[]
    for line in result.splitlines()[1:]:
        fields=line.split('\t')
        if len(fields)==12 and fields[11].strip():
            x,y,w,h=map(int,fields[6:10])
            words.append((fields[-1],round((x+w/2)/3),round((y+h/2)/3)))
    import hashlib
    print(tag,words[:40],hashlib.sha256(raw).hexdigest(),round(time.monotonic()-start,2),flush=True)
    return words
def touch(x,y):
    adb('shell','uiautomator','dump','/sdcard/s.xml')
    root=ET.fromstring(adb('shell','cat','/sdcard/s.xml'))
    view=next(r for r in root.iter('node') if r.get('class')=='android.widget.ImageView')
    l,t,r,b=map(int,re.findall(r'\d+',view.get('bounds')))
    scale=min((r-l)/360,(b-t)/640)
    adb('shell','input','tap',str(round((l+r)/2+(x-180)*scale)),str(round((b+t)/2+(y-320)*scale)))
    time.sleep(32)
def wake():
    words=ocr('status')
    if any(w[0]=='inactive' or w[0]=='active.' for w in words):
        click("Питание")
        time.sleep(26)
        ocr('wake')
wake()
for k in range(1):
    print('outer screen',width,height)
    adb('shell','input','swipe',str(width//2),str(int(height*.63)),str(width//2),str(int(height*.2)),'640')
    time.sleep(45)
    ocr("swipe")
    report()
time.sleep(50)
print(adb('logcat','-d','-s','WavesVM:I','AndroidRuntime:E')[-1100:])
report()

assert 'WavesVM : frame bytes=' in adb('logcat','-d','-s','WavesVM:I')
data=sp.check_output(['adb','exec-out','run-as','dev.modkit.waveshost','cat','cache/diag']).decode(errors='replace')
for l in [l for l in data.splitlines() if re.search(r'(public:|WAVES|4D4B-0001|Metadata:|StorageSessionController|StorageUserConnection|FUSE.*failed|Unable to start service.*MediaProvider|KeyguardService.*timeout)',l,re.I)][-22:]:print(l[:260])
assert re.search(r'4d4b-0001 and state mounted\b',data,re.I),'MediaStore did not confirm mounted'

assert re.search(r'type=PUBLIC .*mountFlags=.*VISIBLE_FOR_WRITE',data)
assert '/storage/4D4B-0001' in data
wake()
print('visible disk',re.findall('type=PUBLIC .*mountFlags=.*VISIBLE_FOR_WRITE.*',data)[-1])
for attempt in range(3):
    wake()
    rows=ocr("home")
    files=next((r for r in rows if r[0].lower()=='files'),None)
    if files:break
    if attempt==0:
        click('Поиск')
    elif attempt==1:
        for letter in 'FILES':
            adb('shell','input','keyevent','KEYCODE_'+letter)
            time.sleep(1)
    else:
        report()
    time.sleep(32)
rows=ocr('home end')
assert files, "Files launcher not visible"
touch(*files[1:])
ocr('files')
touch(28,52)
rows=ocr('drawer')
card=next((r for r in rows if r[0].upper()=='WAVES'),None)
assert card, "no WAVES root"
touch(*card[1:])
rows=ocr('contents')
assert all(any(n in r[0].upper() for r in rows) for n in ['MANAGER','WAVES.APK']),"both APKs not visible"
