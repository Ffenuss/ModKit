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
    if label in ('inbox','sourceWarning','game','installed','gameApprove') and not getattr(frame,'quiet_'+label,False):
        setattr(frame,'quiet_'+label,True)
        log=adb('logcat','-d','-s','InboxHost:I','InboxBoot:I')
        if log!=getattr(frame,'last',''):
            print('OBSERVE',log[-1300:],flush=True)
            frame.last=log
    return txt
print('SURFACE',r.get('bounds'),scale)
def drawer():
    wake=False
    opened=False
    for k in range(8):
        txt=frame('drawer'+str(k))
        if re.search(r'\bImport\b',txt):break
        if 'not active' in txt:
            if not wake:
                print('Display inactive: one user power press',flush=True)
                click("Питание")
                wake=True
        elif 'CLEAR ALL' in txt.upper():
            print("Overview visible; return to launcher before app list",flush=True)
            click("Назад")
            opened=False
        elif 'Screenshot' in txt and 'Split' in txt:
            click("Домой")
            opened=False
        elif 'Widgets' in txt:click("Назад")
        elif 'Gallery' in txt and not opened:
            click("Список")
            opened=True
        elif not txt.strip() and k>=2 and k%2==0:
            # Use the public Home and All apps controls, never blind coordinate swipes.
            click("Домой")
            time.sleep(12)
            click("Список")
            opened=True
            acklog=adb('logcat','-d','-s','InboxHost:I','WavesVM:I')
            print('Wake controls',acklog[-390:],flush=True)
        time.sleep(19)
    else:raise AssertionError('Import missing')
    
drawer()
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
            if word=='ModKit' and re.fullmatch(r'Modk+it[-.]*',cols[-1],re.I) and 'Import' in txt:pass
            elif cols[-1].lower()!=word.lower():
                if not (word=="MANAGER.APK" and re.fullmatch(r"MANAGER\.A[. …]+",cols[-1],re.I)
                        and "WAVES.APK" in txt.upper() and "FILES IN APKS" in txt.upper()
                        and txt.upper().count("MANAGER")==1):continue
            a,b,w,h=map(int,cols[6:10])
            if word=='INSTALL' and not ('cancel' in txt.lower() and 'install' in txt.lower()):raise AssertionError(txt)
            if word=="WAVES" and b<950:continue
            print("Guest tap",word,a,b,w,h,flush=True)
            adb('shell','input','tap',*coord((a+w/2)/2,(b+h/2)/2-(35 if word in ("Import","ModKit") else 0)))
            return
        time.sleep(7)
    raise AssertionError(word)
def lock_screen(txt):
    if re.search(r'Enter PIN|Enter password|Введите PIN|draw pattern',txt,re.I):raise AssertionError("secure credential prompt")
    return 'Unlock for all features' in txt or bool(re.fullmatch(r'\s*[0-5]?\d\s+[0-5]?\d\s*',txt))
def swipe_test_guest():
    # Bounded samples through the outer touch screen, with a full vertical excursion.
    print('EMPTY CI GUEST: user swipe on visible lock screen',flush=True)
    events=['input motionevent '+kind+' '+' '.join(coord(180,y)) for kind,y in (
        ('DOWN',594),('MOVE',555),('MOVE',480),('MOVE',365),('MOVE',260),('MOVE',160),('MOVE',48),('UP',48))]
    adb('shell','; '.join(events))
    time.sleep(18)
def wait_view(label,pattern,seconds=100):
    start=time.monotonic()
    settings=0
    locks=0
    returned=False
    while time.monotonic()-start<seconds:
        t=frame(label)
        if lock_screen(t) and locks<2:
            locks+=1
            swipe_test_guest()
            continue
        if 'responding' in t:
            print('ANR HOST SNAPSHOT',adb('shell','top','-b','-n','1','-m','6')[:950],flush=True)
            print(adb('logcat','-d','-s','VMTime:I','WavesVM:I')[-920:],flush=True)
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
time.sleep(5)
tap_word("Import")
def show(stage):
    t=frame(stage)
    print(adb("logcat","-d","-s","InboxHost:I","WavesVM:I","VMStatus:I")[-620:],flush=True)
    return t
for k in range(24):
    t=frame("inbox")
    if "установка внутри" in t.lower() or "менеджер" in t.lower():break
    if k in (9,17) and "Search apps" in t and "Import" in t:tap_word("Import")
    time.sleep(6)
else:raise AssertionError("Inbox not resumed")
def action(label,guard):
    time.sleep(5)
    txt=frame(label)
    assert re.search(guard,txt,re.I),txt
    pic=Image.open('action.png')
    # Require the actual visible blue button, distinct from status text.
    points=[(i,j) for j in range(340,1130,3) for i in range(40,680,3)
            if all(abs(c-v)<10 for c,v in zip(pic.getpixel((i,j)),(16,64,128)))]
    assert len(points)>600
    xx,yy=zip(*points)
    assert max(yy)-min(yy)<240 and max(xx)-min(xx)>140
    at=coord((min(xx)+max(xx))/4,(min(yy)+max(yy))/4)
    print("Visible action",label,at,flush=True)
    adb('shell','input','tap',*at)
action("inbox",r"1\s*из\s*2|Установить\s+менеджер")
t=wait_view('sourceWarning',r'unknown apps|установку из этого источника',180)
assert "Import" in t and "SETTINGS" in t.upper()
show("sourceApprovedForPromptOnly")

tap_word('SETTINGS')
wait_view("allow",r'Allow\s+from\s+this\s+source',160)
tap_word('Allow')
def install(label):
    t=wait_view(label+'Approve',r'Do you want to install|install this app',180)
    assert 'cancel' in t.lower()
    tap_word("INSTALL")
install("manager")
wait_view("game",r'2\s*из\s*2|Установить\s+игру',320)
action("game",r"2\s*из\s*2|Установить\s+игру")
install("game")
wait_view("installed",r'Отключить\s+разрешение',310)
action('installed',r'Отключить\s+разрешение')
wait_view("revoke",r'Allow\s+from\s+this\s+source',150)
tap_word('Allow')
time.sleep(18)
adb('shell','input','tap',*coord(26,53))
wait_view("installed",r'Открыть\s+менеджер',150)
print("BOTH VERIFIED SOURCE OFF",flush=True)

from pathlib import Path
proof=Path('guest-proof')
proof.mkdir(exist_ok=True)
def scene(label,pattern,tap=None,deadline=200):
    start=time.monotonic()
    prev=''
    ime_done=False
    while time.monotonic()-start<deadline:
        data=subprocess.check_output(['adb','exec-out','screencap','-p'])
        pic=Image.open(io.BytesIO(data)).crop((round(cx-180*scale),round(cy-320*scale),round(cx+180*scale),round(cy+320*scale))).resize((720,1280)).convert("RGB")
        pic.save("scene.png")
        out=subprocess.check_output(['tesseract','scene.png','stdout','-l','rus+eng','--psm','11','tsv'],stderr=subprocess.DEVNULL).decode()
        words=[row.split('\t') for row in out.splitlines() if row.count('\t')==11 and row.startswith('5\t')]
        # Extract high-contrast button rows separately. Tesseract skips white-on-dark labels.
        rows=[]
        for row in range(45,1240,3):
            pixels=[pic.getpixel((i,row)) for i in range(10,710,5)]
            if sum(r<90 and 52<g<135 and 54<b<144 for r,g,b in pixels)<35:continue
            if not rows or row-rows[-1][-1]>6:rows.append([])
            rows[-1].append(row)
        buttons=[]
        for group in rows:
            if not 25<=group[-1]-group[0]<=155:continue
            y0,y1=group[0],group[-1]
            crop=pic.crop((20,y0,700,y1+1)).convert("L").point(lambda v:0 if v>164 else 255)
            ImageOps.expand(crop,border=10,fill=255).save("label.png")
            title=subprocess.check_output(['tesseract','label.png','stdout','-l','rus+eng','--psm','7'],stderr=subprocess.DEVNULL).decode().strip()
            buttons.append((title,(y0+y1)//2))
        txt=' '.join(w[-1] for w in words)+' '+' '.join(t for t,_ in buttons)
        if "responding" in txt and "Wait" in txt:
            print("ANR observed",label,flush=True)
            tap_word("Wait")
            time.sleep(8)
            continue
        if label=='save' and time.monotonic()-start>42 and 'СОХРАНИТЬ' not in txt.upper() and re.search('qwe|asdf|1 2 3 4',txt,re.I) and not ime_done:
            # Android keyboard action key on this 360x640 AOSP layout.
            adb('shell','input','tap',*coord(339,567))
            ime_done=True
            time.sleep(10)
            continue
        if txt!=prev:
            print("SCENE",label,round(time.monotonic()-start,2),txt[:470],flush=True)
            prev=txt
        (proof/(label+'.png')).write_bytes(data)
        if re.search(pattern,txt,re.I) and (label not in ('name','save') or damage150(txt)):
            print('PROOF',label,hashlib.sha256(data).hexdigest(),flush=True)
            if not tap:return words
            for name,row in buttons:
                hit=(label=="before" and len(buttons)>=3 and row==buttons[0][1] and "Пропустить ход" in buttons[1][0] and "Оригинал" in txt)
                if label in ('play','replay') and len(buttons)>=5 and row==buttons[3][1] and ('test' in txt.lower() or '150%' in txt):hit=True
                if label=='profiles' and len(buttons)>=5 and row==buttons[3][1] and 'Новый вариант' in txt: hit=True
                if label=='return' and len(buttons)>=5 and row==buttons[-1][1] and 'Арена' in txt:hit=True
                if label=='boost' and len(buttons)>=3 and row==buttons[0][1] and 'Пропустить' in txt:hit=True
                if hit or re.search(tap,name,re.I) or (label=='catalog' and len(buttons)==1 and 'Выберите игру' in txt):
                    print('GAME BUTTON',label,name,row,flush=True)
                    adb('shell','input','tap',*coord(180,row/2))
                    time.sleep(6)
                    return
            for w in words:
                if not re.fullmatch(tap,w[-1],re.I):continue
                l,b,width,height=map(int,w[6:10])
                # A button must have the app's blue/green background in the same row.
                row=b+height//2
                colors=[pic.getpixel((i,row)) for i in range(20,700,4)]
                if label not in ('name','enable','save') and sum(1 for r,g,b0 in colors if r<94 and 55<g<135 and 55<b0<150)<25:continue
                at=coord((l+width/2)/2,row/2)
                print('GAME TAP',label,at,flush=True)
                adb('shell','input','tap',*at)
                time.sleep(4)
                return
        time.sleep(5)
    raise AssertionError(label)

def mode(want):
    for i in range(10):
        adb('shell','uiautomator','dump','/sdcard/status-live.xml')
        live=[e.get('text','') for e in ET.fromstring(adb('shell','cat','/sdcard/status-live.xml')).iter('node')]
        if want in live:
            print("LIVE MODE",want,flush=True)
            return
        time.sleep(2)
    raise AssertionError((want,live[:10]))
def observe(label):
    txt=frame(label)
    (proof/(label+'.png')).write_bytes(subprocess.check_output(['adb','exec-out','screencap','-p']))
    return txt
def dialog(phase):
    for i in range(20):
        time.sleep(6)
        txt=observe('global'+phase+str(i))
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
    assert dialog(phase),"missing stock power dialog"
    tap_word('Power')
    for _ in range(40):
        time.sleep(5)
        adb('shell','uiautomator','dump','/sdcard/off.xml')
        if 'Гость выключен' in adb('shell','cat','/sdcard/off.xml'):break
    else:raise AssertionError('no orderly shutdown')
    logs=adb('logcat','-d','-s','VMTime:I')
    print("SHUTDOWN",phase,logs[-4000:],flush=True)
    assert 'QEMU exit=0 disk sync=ok' in logs and 'LIBAVB result=0' in logs
    assert re.search(r'cryptfs init_user0.*exited with status 0',logs)
    assert 'permissive=0' in logs
    mode('Не подтверждено')
    codes=re.findall(r'powerctl_shutdown_time_ms:(\d+):(\d+)',logs)
    assert codes and codes[-1][1]=='0', codes
    return re.findall(r'storage (\d+)',logs)[-1]
def restart():
    adb('shell','input','keyevent','BACK')
    time.sleep(4)
    adb('logcat','-c')
    click("Запустить Android")
    begin=time.monotonic()
    for _ in range(150):
        time.sleep(5)
        if 'frame bytes=' in adb('logcat','-d','-s','WavesVM:I'):break
    else:raise AssertionError('cold boot')
    print('COLD',time.monotonic()-begin,flush=True)
    mode("Не подтверждено")
    time.sleep(45)
    drawer()
    tap_word('ModKit')
    # Disambiguate slow Keyguard animation from a settled swipe-only test screen.
    stable=gestures=0
    launch=time.monotonic()
    for i in range(36):
        time.sleep(6)
        t=observe('coldManager')
        if re.search(r'Enter PIN|Enter password|Введите PIN|draw pattern',t,re.I):raise AssertionError("secure credential prompt")
        if re.search(r'Modk+it|Bonn|BonH|Волны',t,re.I) and 'Import' not in t:break
        if lock_screen(t):
            stable+=1
            if stable>=4 and gestures<2:
                print("TEST GUEST swipe",gestures,flush=True)
                swipe_test_guest()
                stable=0
                gestures+=1
                time.sleep(12)
        elif gestures and ('Gallery' in t or 'Search apps' in t) and time.monotonic()-launch>55:
            drawer()
            tap_word('ModKit')
            launch=time.monotonic()
        else:stable=0
    else:raise AssertionError('cold launcher failed')

try:
    action('installed',r'Открыть\s+менеджер')
    scene('catalog',r'Выберите игру|Открыть Волны',r'Открыть')
    scene('original',r'Играть без профиля|Создайте вариант',r'Играть')
    scene('before',r'здоровье\s+30|здоровье\s+ЗО',r'Удар')
    scene('baseline',r'здоровье\s+20')
    time.sleep(8)
    adb('shell','uiautomator','dump','/sdcard/status-live.xml')
    live=[e.get("text","") for e in ET.fromstring(adb("shell","cat","/sdcard/status-live.xml")).iter("node")]
    print('LIVE',live[:10],flush=True)
    assert 'Оригинал' in live
    scene('leave',r'здоровье\s+20',r'Закрыть')
    scene('profiles',r'Новый вариант|Играть без профиля',r'Создать\s+[АA]')
    # Edit rules first, while the keyboard is still hidden.
    scene('enable',r'Имя варианта|Например',r'Усиление')
    words=scene('enabled',r'Изменено\s*[:.]?\s*1\s+из')
    def bounds(term):
        w=next(w for w in words if re.search(term,w[-1],re.I))
        return [int(n) for n in w[6:10]]
    _,y,_,height=bounds('Процент')
    _,lower,_,_=bounds('Автобой')
    assert 65<lower-y-height<210,(y,height,lower)
    bar=(y+height+lower)//2
    print("DAMAGE SLIDER",bar,flush=True)
    adb('shell','input','tap',*coord(180,bar/2))
    scene('name',r'Например',r'Например.*')
    scene('keyboard',r'qwe|[1l]\s+2\s+3\s+4|asdf')
    for letter in 'test':
        adb('shell','input','keyevent','KEYCODE_'+letter.upper())
        time.sleep(1)
    scene('typed',r'\btest\b')
    # Enter via a hardware keyboard may leave the IME covering the positive button.
    # Only dismiss when the keyboard is visible, preserving the dialog.
    click('Назад')
    scene('save',r'СОХРАНИТЬ',r'Сохранить')
    scene('play',r'test|тест|150%',r'Запустить')
    scene('boost',r'здоровье\s+30',r'Удар')
    scene('damage',r'здоровье\s+15')
    mode('Профиль · test')
    print("SESSION ONE",adb('shell','getprop','ro.product.cpu.abi'),adb('shell','getconf','PAGE_SIZE'),flush=True)
    print([l for l in adb('shell','ps','-A','-o','PID,RSS,NAME').splitlines() if 'waveshost' in l or 'virtprobe' in l],flush=True)
    disk=off("one")
    restart()
    scene('catalog',r'Выберите игру|Открыть Волны',r'Открыть')
    scene('replay',r'test|тест|150%',r'Запустить')
    scene('saved',r'здоровье\s+15')
    mode('Профиль · test')
    scene('return',r'здоровье\s+15',r'профилям')
    scene('original',r'Играть без профиля',r'Играть')
    scene('restored',r'здоровье\s+20')
    mode('Оригинал')
    assert off("two")==disk
    print("PASS COLD UI 20 15 15 20",flush=True)
finally:
    log=adb('logcat','-d','-s','InboxBoot:I','VMStatus:I','WavesVM:I')
    print('\n'.join([l for l in log.splitlines() if 'bridge' in l or 'vport3p1' in l][-14:]),flush=True)
    print(adb('logcat','-d','-s','VMTime:I')[-3200:],flush=True)
    print(adb('logcat','-d','-s','ModeProbe:I')[-900:],flush=True)
    print('\n'.join(l for l in log.splitlines() if 'virtmode' in l or 'mode_relay' in l or 'mode.IStatus' in l)[-1800:],flush=True)
    print(log[-1400:],flush=True)
    print('OUTER',adb('shell','getconf','PAGE_SIZE'),adb('shell','getprop','ro.product.cpu.abi'),flush=True)
    print([l for l in adb('shell','ps','-A','-o','PID,RSS,NAME').splitlines() if 'waveshost' in l or 'virtprobe' in l],flush=True)
