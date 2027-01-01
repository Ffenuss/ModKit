import sys
sys.path.insert(0,"experiments/virt-hal/mode-hal")
from damage import damage150
from PIL import Image,ImageOps
import io,hashlib
r=next(r for r in items if r.get("content-desc")=="Экран гостя")
x,y,X,Y=map(int,re.findall(r'\d+',r.get("bounds")))
scale=min((X-x)/360,(Y-y)/640)
cx=(x+X)/2;cy=(y+Y)/2
def coord(u,v):return [str(round(cx+(u-180)*scale)),str(round(cy+(v-320)*scale))]
def frame(label):
    data=subprocess.check_output(['adb','exec-out','screencap','-p'])
    pic=Image.open(io.BytesIO(data)).crop((int(cx-180*scale),int(cy-320*scale),int(cx+180*scale),int(cy+320*scale)))
    pic=pic.resize((720,1280))
    if label in ('inbox','game','installed'):
        pic.convert("RGB").save("action.png")
    pic=pic.convert("L")
    pic.save(label+'.png')
    txt=subprocess.check_output(['tesseract',label+'.png','stdout','-l','rus+eng' if label in ('inbox','game','installed') else 'eng','--psm','11'],stderr=subprocess.DEVNULL).decode()
    if label=='sourceWarning' and 'APK' not in txt:
        print("CODE",subprocess.check_output(["tesseract",label+".png","stdout","--psm","6"],stderr=subprocess.DEVNULL).decode()[:220],flush=True)
    print(label,hashlib.sha256(pic.tobytes()).hexdigest(),pic.getextrema(),repr(txt[:330]),flush=True)
    if label in ('inbox','sourceWarning','game','installed','gameApprove'):
        log=adb('logcat','-d','-s','InboxHost:I','InboxBoot:I')
        if log!=getattr(frame,'last',''):
            print('OBSERVE',log[-1300:],flush=True)
            frame.last=log
    return txt
print('SURFACE',r.get('bounds'),scale)
def tap_word(word):
    for k in range(18):
        txt=frame("inbox" if word in ("менеджер","игру","разрешение") else "current")
        if word=='Wait' and 'responding' not in txt:
            print('ANR window already left; do not tap stale coordinates',flush=True)
            return
        if word=="WAVES" and k in (4,12) and 'Recent files' in txt and 'Downloads' not in txt:
            adb('shell','input','tap',*coord(27,52))
            time.sleep(15)
            continue
        if word=="WAVES" and not all(item in txt for item in ("Images","Videos","Audio","Documents","Downloads","WAVES")):
            time.sleep(6)
            continue
        raw=subprocess.check_output(["tesseract","inbox.png" if word in ("менеджер","игру","разрешение") else "current.png","stdout","-l","rus+eng" if word in ("менеджер","игру","разрешение") else "eng","--psm","11","tsv"],stderr=subprocess.DEVNULL).decode()
        for row in reversed(raw.splitlines()) if word=='INSTALL' else raw.splitlines():
            cols=row.split("\t")
            if len(cols)!=12:continue
            if cols[-1].lower()!=word.lower():
                if not (word=="MANAGER.APK" and re.fullmatch(r"MANAGER\.A[. …]+",cols[-1],re.I)
                        and "WAVES.APK" in txt.upper() and "FILES IN APKS" in txt.upper()
                        and txt.upper().count("MANAGER")==1):continue
            a,b,w,h=map(int,cols[6:10])
            if word=='INSTALL' and not ('cancel' in txt.lower() and 'install' in txt.lower()):raise AssertionError(txt)
            if word=="WAVES" and b<950:continue
            print("Guest tap",word,a,b,w,h,flush=True)
            adb('shell','input','tap',*coord((a+w/2)/2,(b+h/2)/2-(35 if word=="Import" else 0)))
            return
        time.sleep(7)
    raise AssertionError(word)
def wait_view(label,pattern,seconds=100):
    start=time.monotonic()
    settings=0
    returned=False
    while time.monotonic()-start<seconds:
        t=frame(label)
        if 'responding' in t and 'Wait' in t:
            print('ANR observed: user Wait',label,flush=True)
            tap_word('Wait')
            time.sleep(15)
            continue
        if label=='game' and 'Allow from this source' in t and 'Import' in t:
            settings+=1
            if settings>=3 and not returned:
                print('Navigate up after repeated source settings frames',flush=True)
                adb('shell','input','tap',*coord(26,53))
                returned=True
                time.sleep(12)
                continue
        else:settings=0
        if 'повторите попытку' in t.lower():raise AssertionError(t)
        if re.search(pattern,t,re.I):
            print('READY',label,time.monotonic()-start,flush=True)
            return t
        time.sleep(5)
    raise AssertionError(label)
def ack():
    print(adb('logcat','-d','-s','TouchAck:I','WavesVM:E')[-760:],flush=True)

proof=Path('guest-proof')
proof.mkdir(exist_ok=True)
def observe(label):
    txt=frame(label)
    (proof/(label+'.png')).write_bytes(subprocess.check_output(['adb','exec-out','screencap','-p']))
    return txt
def dialog():
    for i in range(10):
        time.sleep(6)
        txt=observe('global'+str(i))
        if re.search(r'Power\s*off',txt,re.I):return True
    return False
def off(phase):
    for i in range(3):
        adb('shell','input','swipe',*coord(177,3),*coord(177,550),'420')
        for attempt in range(7):
            time.sleep(6)
            txt=observe('shade'+phase+str(i))
            if re.search(r'Airplane|Bluetooth|Do Not Dist|Battery Saver|Auto.rotate|Alarm|Internet',txt,re.I):break
        if re.search(r'Auto.rotate|Battery Saver|Wallet|Cast',txt,re.I):
            image=Image.open("shade"+phase+str(i)+".png").convert("L")
            # AOSP 360 x 640: a bright 40dp circle, dark stem and outer field.
            assert image.size==(720,1280)
            def avg(x,y):
                return sum(image.getpixel((x+a,y+b)) for a in (-1,0,1) for b in (-1,0,1))/9
            ring=[avg(x,y) for x,y in [(620,1224),(678,1224),(650,1198),(650,1253)]]
            print('POWER_ICON',ring,avg(650,1218),avg(701,1224),flush=True)
            if min(ring)>145 and avg(701,1224)<90 and min(avg(x,1218) for x in range(645,655))<120:
                adb('shell','input','tap',*coord(325,612))
                break
            raise AssertionError('unexpected power glyph')
    else:raise AssertionError("missing expanded shade")
    assert dialog(),"missing stock power dialog"
    tap_word('Power')
    for _ in range(40):
        time.sleep(5)
        adb('shell','uiautomator','dump','/sdcard/off.xml')
        if 'Гость выключен' in adb('shell','cat','/sdcard/off.xml'):break
    else:raise AssertionError('no orderly shutdown')
    logs=adb('logcat','-d','-s','VMTime:I')
    print("SHUTDOWN",phase,logs[-900:],flush=True)
    codes=re.findall(r'powerctl_shutdown_time_ms:(\d+):(\d+)',logs)
    assert codes and codes[-1][1]=='0', codes
    return re.findall(r'storage (\d+)',logs)[-1]

try:
    txt=observe('initial')
    if 'not active' in txt or not txt.strip():
        click('Питание' if 'not active' in txt else 'Домой')
        time.sleep(25)
    observe('desktop')
    off('desktop')
finally:
    print(adb('logcat','-d','-s','VMTime:I','WavesVM:E','WavesVM:I')[-4500:])
