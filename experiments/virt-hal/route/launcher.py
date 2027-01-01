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
    import base64
    print('PROJECTION',label,base64.b64encode(Path(label+'.png').read_bytes()).decode()[:120000],flush=True)
    return txt
print('SURFACE',r.get('bounds'),scale)
for k in range(4):
    frame('stage'+str(k))
    adb('shell','input','swipe',*coord(180,550),*coord(180,100),'450')
    time.sleep(42)
text=frame('drawer')
assert 'Files' in text,'Files not visible from guest launcher'
