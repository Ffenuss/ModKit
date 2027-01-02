"""Apply to a disposable BSP checkout after the common cost overlay."""
from pathlib import Path
import sys
root=Path(__file__).resolve().parent.parent
app=root/'waves-product'
p=app/'Machine.java'
s=p.read_text()
def edit(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b)
# Report stage names only. No UART payload or app data leaves the device.
edit('"starting service \'zygote\'"', '''"starting service 'zygote'","starting service 'bootanim'","starting service 'audioserver'","starting service 'media'","starting service 'keystore2'","starting service 'logd'","starting service 'vold'","bootanim' (pid","ANR in com.android.systemui","Input dispatching timed out","Watchdog:","am_anr:","wm_boot_animation_done","KeyguardService","system_server","lowmemorykiller:","Out of memory:"''')
edit('byte[] previousScanout;', '''int unchanged;
    long lastGesture;
    byte[] previousScanout;''')
edit('duplicateFrames++;return;', 'duplicateFrames++;unchanged=Math.min(6,unchanged+1);return;')
edit('previousScanout=data;', 'unchanged=0;previousScanout=data;')
edit('?145:2400','?145:(unchanged>=4?4000:1400)')
edit('if(down)touchAt=SystemClock.elapsedRealtime();','if(down){touchAt=SystemClock.elapsedRealtime();unchanged=0;}')
edit('volatile long touchAt;int unchanged;', 'volatile long touchAt;volatile int unchanged;')
edit('long lastGesture;', '')
# No speculative 15-second boot dumps. First capture follows verified boot_completed.
s=s[:s.index('                    if(!ready&&SystemClock.elapsedRealtime()-bootZero>=nextProbe)')]+s[s.index('                    if(!ready)Thread.sleep(1200);'):]
edit('long nextProbe=60000;','')
edit('while(e!=null){','while(e!=null){\n                        unchanged=0;')
edit('Files.move(ppm.toPath(),dir.resolve("latest.ppm"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);','if(unchanged==0)Files.move(ppm.toPath(),dir.resolve("latest.ppm"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);')
edit('status("Загрузка Android…");','''Path active=dir.resolve("open.session");
            boolean recovery=Files.exists(active);
            try(RandomAccessFile marker=new RandomAccessFile(active.toFile(),"rw")){
                marker.write(1);marker.getFD().sync();
            }
            status(recovery?"Проверяем диск после прерванного запуска…":"Загрузка Android…");''')
edit('runVm(raw,rom,ledger);','''runVm(raw,rom,ledger);
            if(!Files.deleteIfExists(active))throw new IOException("session marker");''')
edit('status(phase+" · "', 'status((rechecking?"Повтор · ":"")+phase+" · "')
edit('boolean recovery=Files.exists(active);', 'boolean recovery=Files.exists(active);rechecking=recovery;')
edit('volatile boolean running=true;', 'volatile boolean running=true;boolean rechecking;')
edit('Сначала выключите Android через меню питания гостя','Потяните шторку дважды вниз → ⏻ → Power off. Дождитесь выключения.')
edit('if(gate.observe(tail)){','''if(tail.contains("ShutdownThread")&&steps.add("stopping"))status("Android завершает работу. Не закрывайте окно.");
                    if(gate.observe(tail)){
                        status("Сохраняем диск…");''')
p.write_text(s)
p=root/'power-check/cycle.py'
s=p.read_text()
# Wait for a settled foreground instead of tapping the launcher behind Keyguard.
edit('    locks=0\n    wake=False','    locks=0\n    settled=0\n    wake=False')
edit('if "Unlock for all features" in txt and locks<2:', '''settled+=1
            if "Unlock for all features" in txt and locks<2 and settled>=2:
                settled=0''')
edit("if 'not active' in txt:", "settled=0\n        if 'not active' in txt:")
edit('elif "Gallery" in t or "Search apps" in t:\n            drawer(cold=True)', '''elif "Gallery" in t or "Search apps" in t:
            time.sleep(7)
            after=observe("launcherStable")
            if lock_screen(after) or not ("Gallery" in after or "Search apps" in after):continue
            drawer(cold=True)''')
edit("            txt=observe('shade'+phase+str(i))","""            txt=observe('shade'+phase+str(i))
            if "isn't responding" in txt or 'Close app' in txt:
                print('ANR DURING SHADE',phase,txt[:100],flush=True)
                raise AssertionError('ANR during shade')""")
edit('    click("Домой")\n    time.sleep(20)', '''    # Stay on the measured Import Activity. KEY_MOVE_HOME cannot navigate Android.
    time.sleep(10)
    t=frame("inbox")
    if not re.search(r'1\\s*из\\s*2|Установить\\s+менеджер',t,re.I):raise AssertionError("Import lost focus")''')
p.write_text(s)

p=app/'Machine.java'
s=p.read_text()
# Collapse intermediate positions on a single contact. Never combine a press or release.
edit('    TextView state;', '''    TextView state;
    long lastMove; int moves,queued; String delayed;
    private void pushMove(){
        if(delayed!=null&&events.remainingCapacity()>2&&events.offer(delayed)){
            delayed=null;queued++;lastMove=SystemClock.elapsedRealtime();
        }
    }''')
edit('if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&events.remainingCapacity()<4)return true;', '')
edit('if(!events.offer("["+contact+"]"))status("Очередь ввода заполнена");','''String rawEvent="["+contact+"]";
            if(down){delayed=null;lastMove=0;moves=queued=0;}
            if(move){
                moves++;
                delayed=rawEvent;
                if(SystemClock.elapsedRealtime()-lastMove>=65)pushMove();
                return true;
            }
            if(!down){
                pushMove();delayed=null;
                if(moves>0)android.util.Log.i("CostUI","motion="+moves+" delivered="+queued);
            }
            if(!events.offer(rawEvent))status("Очередь ввода заполнена");''')
# Avoid rereading and scanning a 128KiB boot log for each frame.
edit('int size=(int)Math.min(131072,length);','''int size=(int)Math.min(131072,lastSize<0||length<lastSize?length:Math.min(length,length-lastSize+4096));''')
# Keep history for multi-line shutdown confirmation; bounded tail.
edit('tail=new String(buf,"UTF-8");','''String chunk=new String(buf,"UTF-8");
                        if(lastSize>0&&length>=lastSize&&length-lastSize<size){
                            int overlap=size-(int)(length-lastSize);
                            tail=tail+new String(buf,overlap,size-overlap,"UTF-8");
                            if(tail.length()>131072)tail=tail.substring(tail.length()-131072);
                        }else tail=chunk;''')
s=s.replace('for(String event:tail.split','for(String event:chunk.split').replace('for(String line:tail.split','for(String line:chunk.split')
p.write_text(s)
p=root/'power-check/cycle.py'
s=p.read_text()
# Require stable icon layout and report a real ANR as a failure even when user Wait works.
edit("    tap_word('Import')","""    test=frame('drawerStable')
    if 'Import' not in test:raise AssertionError('launcher moved before tap')
    tap_word('Import')""")
p.write_text(s)
