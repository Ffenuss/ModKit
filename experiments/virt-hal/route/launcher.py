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
    pic=pic.resize((720,1280)).convert("L")
    pic.save(label+'.png')
    txt=subprocess.check_output(['tesseract',label+'.png','stdout','--psm','11'],stderr=subprocess.DEVNULL).decode()
    print(label,hashlib.sha256(pic.tobytes()).hexdigest(),pic.getextrema(),repr(txt[:330]),flush=True)
    return txt
print('SURFACE',r.get('bounds'),scale)
wake=False
opened=False
for k in range(8):
    txt=frame('drawer'+str(k))
    if re.search(r'\bFiles\b',txt):break
    if 'not active' in txt:
        if not wake:
            print('Display inactive: one user power press',flush=True)
            click("Питание")
            wake=True
    elif 'Screenshot' in txt and 'Split' in txt:
        click("Домой")
        opened=False
    elif 'Widgets' in txt:click("Назад")
    elif 'Gallery' in txt and not opened:
        click("Список")
        opened=True
    # Never swipe on an unidentified frame during wake-up.
    time.sleep(19)
else:raise AssertionError('Files missing')
def tap_word(word):
    for k in range(18):
        txt=frame("current")
        if word=="WAVES" and k in (4,12) and 'Recent files' in txt and 'Downloads' not in txt:
            adb('shell','input','tap',*coord(27,52))
            time.sleep(15)
            continue
        if word=="WAVES" and not all(item in txt for item in ("Images","Videos","Audio","Documents","Downloads","WAVES")):
            time.sleep(6)
            continue
        raw=subprocess.check_output(["tesseract","current.png","stdout","--psm","11","tsv"],stderr=subprocess.DEVNULL).decode()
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
            adb('shell','input','tap',*coord((a+w/2)/2,(b+h/2)/2-(35 if word=="Files" else 0)))
            return
        time.sleep(7)
    raise AssertionError(word)
def wait_view(label,pattern,seconds=100):
    start=time.monotonic()
    while time.monotonic()-start<seconds:
        t=frame(label)
        if 'responding' in t and 'Wait' in t:
            print('ANR observed: user Wait',label,flush=True)
            tap_word('Wait')
            time.sleep(15)
            continue
        if re.search(pattern,t,re.I):
            print('READY',label,time.monotonic()-start,flush=True)
            return t
        time.sleep(5)
    raise AssertionError(label)
def ack():
    print(adb('logcat','-d','-s','TouchAck:I','WavesVM:E')[-760:],flush=True)
time.sleep(8)
tap_word("Files")
time.sleep(3)
ack()
t=wait_view('files',r'Recent|Downloads|Documents|Images',155)
for attempt in range(3):
    if 'load content' in t.lower():
        print('DocumentsUI read failure, reopen through Recent',attempt,flush=True)
        adb('shell','input','tap',*coord(27,52))
        wait_view('retrySidebar',r'Downloads')
        tap_word('Recent')
        t=wait_view('backToRecent',r'Recent files|No items',130)
    if not re.search('WAVES',t,re.I):
        adb('shell','input','tap',*coord(27,52))
        t=wait_view('sidebar',r'WAVES')
    time.sleep(8)
    tap_word("WAVES")
    time.sleep(3)
    ack()
    for n in range(10):
        t=frame("volume")
        if re.search(r'\bAPKS\b',t,re.I):break
        if 'load content' in t.lower() and n>=4:break
        time.sleep(5)
    if re.search(r'\bAPKS\b',t,re.I):break
    if 'load content' in t.lower():continue
    if "Files from Documents" in t:continue
    if not ('Recent' in t and 'Downloads' in t):raise AssertionError('unexpected volume view')
else:raise AssertionError("volume navigation")
tap_word("APKS")
wait_view("directory",r'MANAGER|WAVES\.APK')
time.sleep(5)
tap_word("MANAGER.APK")
allow=r'Allow\s+from\s+this\s+source'
def consent():
    prompt=wait_view("installer",r'Settings|unknown apps|Do you want to install|not allowed',150)
    assert re.search(r'\bFiles\b',prompt,re.I) and 'unknown apps' in prompt.lower()
    tap_word('SETTINGS')
    t=wait_view('source',allow,160)
    assert re.search(r'\bFiles\b',t,re.I)
    time.sleep(5)
    tap_word('Allow')
def confirm(label):
    t=wait_view(label,r'Do you want to install|install this app',155)
    assert 'cancel' in t.lower()
    time.sleep(5)
    tap_word('INSTALL')
    t=wait_view(label+'Result',r'App installed|not installed|installation failed',235)
    assert re.search('App installed',t,re.I)
    print('INSTALLED',label,flush=True)
    # Require interactive result after the installer transition; log any visible ANR.
    time.sleep(18)
    stable=frame(label+'Settled')
    if 'responding' in stable:
        print('ANR observed: user Wait',flush=True)
        tap_word('Wait')
        wait_view(label+'Recovered',r'App installed',120)
    tap_word('DONE')
    t=wait_view(label+'Return',allow,140)
    assert re.search(r'\bFiles\b',t,re.I)
    time.sleep(6)
    tap_word('Allow')
    time.sleep(14)
    t=frame(label+'Revoked')
    if re.search(allow,t,re.I):
        # Settings Navigate Up at the leading edge of the guest toolbar.
        adb('shell','input','tap',*coord(26,53))
        time.sleep(24)
        if re.search(allow,frame(label+'Up'),re.I):
            adb('shell','input','tap',*coord(26,62))
    wait_view(label+'Files',r'WAVES\.APK',150)
    time.sleep(7)
consent()
confirm('manager')
tap_word('WAVES.APK')
consent()
print('SECOND AUTHORIZATION REQUIRED',flush=True)
confirm('game')
tap_word('WAVES.APK')
t=wait_view('revocation',r'unknown apps|Do you want to update',150)
assert 'unknown apps' in t.lower() and 'Files' in t and 'CANCEL' in t
tap_word('CANCEL')
print(adb('logcat','-d','-s','WavesVM:I','VMStatus:I')[-850:],flush=True)
print('BOTH INSTALLED; FILES DENIED AGAIN',flush=True)
wait_view('backFiles',r'WAVES\.APK')
click('Домой')
time.sleep(18)
click('Список')
wait_view('updatedApps',r'Search apps')
