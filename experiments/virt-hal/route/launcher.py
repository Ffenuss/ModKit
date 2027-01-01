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
    elif 'Widgets' in txt:click("Назад")
    elif 'Gallery' in txt and not opened:
        click("Список")
        opened=True
    elif not opened and k>0:adb('shell','input','swipe',*coord(115,578),*coord(115,40),'135')
    time.sleep(19)
else:raise AssertionError('Files missing')
def tap_word(word):
    for k in range(10):
        txt=frame("current")
        raw=subprocess.check_output(["tesseract","current.png","stdout","--psm","11","tsv"],stderr=subprocess.DEVNULL).decode()
        for row in raw.splitlines():
            cols=row.split("\t")
            if len(cols)!=12 or cols[-1].lower()!=word.lower():continue
            a,b,w,h=map(int,cols[6:10])
            print("Guest tap",word,a,b,w,h,flush=True)
            adb('shell','input','tap',*coord((a+w/2)/2,(b+h/2)/2-(35 if word=="Files" else 0)))
            return
        time.sleep(7)
    raise AssertionError(word)
for attempt in range(3):
    time.sleep(12)
    if 'Search apps' not in frame("settled"):break
    tap_word("Files")
    time.sleep(6)
    print(adb('logcat','-d','-s','TouchAck:I','WavesVM:E')[-1200:],flush=True)
    frame('early')
    time.sleep(24)
    if 'Search apps' not in frame("files"):break
else:raise AssertionError('Launcher did not open Files')
adb('shell','input','tap',*coord(27,52))
time.sleep(16)
frame("sidebar")
tap_word("WAVES")
tap_word("APKS")
assert 'APK' in frame("directory").upper(), "installation directory not proven"
