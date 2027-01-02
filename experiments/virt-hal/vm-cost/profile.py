"""Transient comparative builds after vm-grant-port/post.py."""
from pathlib import Path
import sys
base=Path(__file__).resolve().parent.parent
variant=sys.argv[1]
assert variant in ('control','single','io','draw')
p=base/'waves-product/Machine.java'
s=p.read_text()
def edit(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b)
if variant=='single': edit('tcg,thread=multi,tb-size=256','tcg,thread=single,tb-size=256')
if variant=='io':
    edit('"-device","virtio-blk-pci,drive=d"','"-object","iothread,id=storageio","-device","virtio-blk-pci,drive=d,iothread=storageio"')
if variant=='draw':edit('?145:2400','?85:1200')
edit('void send(String op','JSONObject send(String op')
edit('if(!reply.has("return"))throw new IOException(reply.toString());','''if(!reply.has("return"))throw new IOException(reply.toString());
        return reply;''')
edit('boolean firstFrame=false;', '''boolean firstFrame=false;
            long sampleAt=0,nextHint=0;
            String phase="Запуск загрузчика";''')
edit('steps.add(milestone);','''steps.add(milestone);
                                if(milestone.equals("LIBAVB result=0"))phase="Проверка загрузки пройдена";
                                if(milestone.equals("init second stage"))phase="Подключаем системные разделы";
                                if(milestone.equals("init_user0"))phase="Открываем данные Android";
                                if(milestone.contains("zygote"))phase="Запускаем службы Android";
                                if(milestone.contains("surfaceflinger"))phase="Готовим рабочий стол";''')
edit('String e=null;', '''long sampleNow=SystemClock.elapsedRealtime();
                    if(!ready&&sampleNow>=nextHint){
                        status(phase+" · "+((sampleNow-bootZero)/1000)+" с");
                        nextHint=sampleNow+4500;
                    }
                    if(sampleNow>=sampleAt&&(!ready||!firstFrame)){
                        sampleAt=sampleNow+30000;
                        try{
                            JSONArray blocks=send("query-blockstats",null).getJSONArray("return");
                            for(int j=0;j<blocks.length();j++){
                                JSONObject b=blocks.getJSONObject(j);
                                if(!"d".equals(b.optString("device")))continue;
                                JSONObject z=b.getJSONObject("stats");
                                android.util.Log.i("CostIO","ms="+(sampleNow-bootZero)+" read="+z.getLong("rd_bytes")+" write="+z.getLong("wr_bytes")+" rdNs="+z.getLong("rd_total_time_ns")+" wrNs="+z.getLong("wr_total_time_ns")+" fsNs="+z.getLong("flush_total_time_ns"));
                            }
                        }catch(Exception unavailable){android.util.Log.w("CostIO","error="+unavailable.getClass().getSimpleName());sampleAt=Long.MAX_VALUE;}
                    }
                    String e=null;''')

edit('previousScanout=data;', '''previousScanout=data;
        if(touchAt!=0){android.util.Log.i("CostUI","touchToChangeMs="+(SystemClock.elapsedRealtime()-touchAt));touchAt=0;}''')
edit('byte[] previousScanout;', 'volatile long touchAt;byte[] previousScanout;')
edit('boolean move=e.getActionMasked()', 'if(down)touchAt=SystemClock.elapsedRealtime();boolean move=e.getActionMasked()')
edit('«Список» → Import. Выключение: дважды смахните сверху вниз → ⏻ → Power off.', 'Нажмите «Список» → Import. Чтобы выключить Android, дважды потяните шторку вниз → ⏻ → Power off.')
p.write_text(s)
p=base/'power-check/cycle.py'
s=p.read_text()
# Await the actual settled power glyph. Early startup can still be laying out SystemUI.
s=s.replace('def dialog(phase):','''def power_icon(label):
    im=Image.open(label+".png").convert("L")
    def value(x,y):return sum(im.getpixel((x+a,y+b)) for a in (-1,0,1) for b in (-1,0,1))/9
    return min(value(x,y) for x,y in ((620,1224),(678,1224),(650,1198),(650,1253)))>145 and value(701,1224)<90 and min(value(x,1218) for x in range(645,655))<120
def dialog(phase):''')
s=s.replace("if re.search(r'Power\\s*off',txt,re.I):return True","""if re.search(r'Power\\s*off',txt,re.I):return True
        if i in (5,12) and 'Battery Saver' in txt and 'Cast' in txt and power_icon('global'+phase+str(i)):
            print("STILL EXPANDED: verified power glyph",flush=True)
            adb('shell','input','tap',*coord(325,612))""")
s=s.replace("for i in range(3):\n        adb('shell','input','swipe'","for i in range(5):\n        adb('shell','input','swipe'")
s=s.replace("                adb('shell','input','tap',*coord(325,612))\n                break","""                time.sleep(12)
                name='settled'+phase
                observe(name)
                assert power_icon(name)
                adb('shell','input','tap',*coord(325,612))
                break""")
assert 'STILL EXPANDED' in s and 'assert power_icon(name)' in s
s=s[:s.index('time.sleep(5)\ntap_word("Import")')]+s[s.index('from pathlib import Path\nproof='):]
s=s[:s.index('            tap_word("ModKit")')]+'''            return
    raise AssertionError('cold launcher unavailable')

def stats():
    print(adb('logcat','-d','-s','CostUI:I','CostIO:I','VMTime:I','VMCost:I','WavesVM:I')[-30000:],flush=True)
def sample(phase):
    tap_word('Import')
    started=time.monotonic()
    wait_view('inbox',r'1\\s*из\\s*2|Установить\\s+менеджер',160)
    print("IMPORT_VISIBLE",phase,time.monotonic()-started,flush=True)
    observe("import"+phase)
    click("Домой")
    time.sleep(20)
    disk=off(phase)
    stats()
    return disk
try:
    disk=sample("one")
    restart()
    assert sample("two")==disk
    print("PASS TWO BOOTS",flush=True)
finally:stats()
'''
p.write_text(s)

s=p.read_text()
a=s.index('def dialog(phase):')
b=s.index('def off(phase):',a)
s=s[:a]+"""def dialog(phase):
    for i in range(14):
        time.sleep(5)
        name='global'+phase+str(i)
        observe(name)
        im=Image.open(name+'.png').convert('L')
        def read(bounds):
            patch=im.crop(bounds).point(lambda x:0 if x>145 else 255)
            ImageOps.expand(patch.resize((patch.width*2,patch.height*2)),border=15,fill=255).save('dialog.png')
            return subprocess.check_output(['tesseract','dialog.png','stdout','--psm','6'],stderr=subprocess.DEVNULL).decode().strip()
        both=read((120,699,592,791))
        print('STOCK MENU',both[:60],flush=True)
        if both=='Power off Restart' and read((156,712,335,785))=='Power off':
            adb('shell','input','tap',*coord(121,373))
            return True
    return False
"""+s[b:]
s=s.replace("    tap_word('Power')","    # dialog() confirmed both labels before tapping the left button")
s=s.replace("            raise AssertionError('unexpected power glyph')","""            for retry in range(5):
                time.sleep(5)
                label='confirm'+phase+str(retry)
                observe(label)
                if power_icon(label):
                    adb('shell','input','tap',*coord(325,612))
                    break
            else:raise AssertionError('unexpected power glyph')
            break""")
s=s.replace('elif \u0027Screenshot\u0027 in txt and \u0027Split\u0027 in txt:\n            click("Домой")',"""elif 'Screenshot' in txt and 'Split' in txt:
            adb('shell','input','keyevent','KEYCODE_BACK')""")
p.write_text(s)

# The launcher may become visible briefly before Keyguard owns input.
s=p.read_text().replace('def drawer():','def drawer(cold=False):\n    locks=0')
s=s.replace("        if 'not active' in txt:",'''        if cold and lock_screen(txt):
            if "Unlock for all features" in txt and locks<2:
                swipe_test_guest()
                locks+=1
                opened=False
            time.sleep(12)
            continue
        if 'not active' in txt:''')
s=s.replace('            drawer()\n            return','            drawer(cold=True)\n            return')
assert 'drawer(cold=True)' in s and 'tap_word("ModKit")' not in s
p.write_text(s)
p=base/'waves-product/ui.py'
s=p.read_text()
edit("""        adb('shell','uiautomator','dump','/sdcard/window.xml')
        rows=list(ET.fromstring(adb('shell','cat','/sdcard/window.xml')).iter('node'))""","""        path='/sdcard/window-'+str(time.monotonic_ns())+'.xml'
        try:
            adb('shell','uiautomator','dump',path)
            rows=list(ET.fromstring(adb('shell','cat',path)).iter('node'))
        except (sp.CalledProcessError,ET.ParseError):
            time.sleep(1)
            continue""")
p.write_text(s)
