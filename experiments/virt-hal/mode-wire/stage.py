from pathlib import Path
import subprocess,hashlib,re,shutil
base=Path("experiments/virt-hal")
prod=base/'waves-product'
mode=base/'mode-wire'
kit=Path('accepted')
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
control=sha(kit/'ModKit-Waves-1.0.apk')
game=sha(kit/'Waves-2.0.apk')
cert=Path("cert.sha").read_text().strip()
assert re.fullmatch('[a-f0-9]{64}',cert)
def edit(path,src):
    for old,new in pins.items():src=src.replace(old,new)
    path.write_text(src)
pins={'fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e':control,
'062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab':game,
'1c66da6be4b40cfa94f56134c514a4f97bd8c6be8a6d84b4877e60846448ca45':cert}
for p in [prod/'Intake.java',base/'files-volume/Media.java',base/'files-probe/Frame.java']:edit(p,p.read_text())
tmp=Path('fat')
tmp.mkdir()
(tmp/'Make.java').write_text("""package dev.modkit.waveshost;
import java.io.File;
class Make {public static void main(String[] args)throws Exception{
Media.build(new File("fat/transfer.img"),new File("accepted/ModKit-Waves-1.0.apk"),new File("accepted/Waves-2.0.apk"));}}""")
subprocess.run(['javac','-d','fat',base/'files-volume/Media.java',tmp/'Make.java'],check=True)
subprocess.run(['java','-cp','fat','dev.modkit.waveshost.Make'],check=True)
pins['6e6fa1581fd9c994fd512cb495515ea467c3dd493e0e4c21d5d4c0e101f010fb']=sha(tmp/'transfer.img')
with (base/'files-probe/diag.py').open('a') as out:
    print('\n'+(mode/'relay.py').read_text().replace('GAME_PIN',game),file=out)
shutil.copy(mode/'Lease.java',prod)
m=prod/'Machine.java'
s=m.read_text().replace('    void status(',(mode/'link.txt').read_text()+'    void status(')
s=s.replace('layout.addView(state);','badge=new TextView(this);badge.setText(Lease.UNKNOWN);layout.addView(badge);layout.addView(state);')
s=s.replace('String socket=new File','String wire=new File(getCacheDir(),"mode-"+java.util.UUID.randomUUID().toString().substring(0,12)).getPath();String socket=new File')
s=s.replace('"-audiodev",','"-chardev","socket,id=mode,path="+wire+",server=on,wait=off","-device","virtconsole,chardev=mode", "-audiodev",')
s=s.replace('released=true;', 'released=true;attachMode(wire,p);').replace('finally{running=false;}', 'finally{channelActive=false;lease.clear();running=false;}')
s=s.replace('if(e.getActionMasked()!=MotionEvent.ACTION_DOWN','if(e.getActionMasked()==MotionEvent.ACTION_DOWN)lease.clear();if(e.getActionMasked()!=MotionEvent.ACTION_DOWN')
assert 'attachMode(wire,p)' in s
s=s.replace('ready=true;status(', 'guestReady=true;ready=true;status(')
edit(m,s)
ui=prod/'ui.py'
s=ui.read_text().replace("    data=diag()",'''    statuslog=adb("logcat","-d","-s","VMStatus:I")
    for line in statuslog.splitlines():
        if 'reply unknown' not in line:print(line)
    data=diag()''').replace("if re.search('[Ss]hutdown","if re.search('waves-mode|hvc1|virt-storage.rc|avc:.*shell|[Ss]hutdown")
s=s.replace("    print('power off'", "    print('power off'")
s=s.replace('ids=set()', 'reports=[];ids=set()').replace('    data=diag()', '    reports.append(statuslog)\n    data=diag()')
s+='\nfor report in reports: assert "reply original" in report and "reply profile" in report, report[-600:]\n'
ui.write_text(s)
p=base/'files-probe/Frame.java'
p.write_text(p.read_text().replace('consecutive<16','consecutive<36').replace('SystemClock.sleep(16000);','SystemClock.sleep(34000);'))

# Both ports are dedicated QEMU virtconsoles. Reuse the BSP's console
# device type on this one exact additional device. No allow/domain changes.
p=base/'mesa-bsp/vendor.sh'
s=p.read_text()
needle='/dev/hvc0 u:object_r:console_device:s0'
assert s.count(needle)==1
p.write_text(s.replace(needle,needle+'\n/dev/hvc1 u:object_r:console_device:s0'))

# Avoid launching test instrumentation during second-boot keyguard startup.
p=base/'files-probe/diag.py'
s=p.read_text()
assert s.count('echo FILES_INSTRUMENT;')==1
p.write_text(s.replace('echo FILES_INSTRUMENT;', 'if [ $$(settings get global boot_count) = 2 ]; then sleep 45; fi; echo FILES_INSTRUMENT;'))
subprocess.run(['javac','-d','fat',mode/'Lease.java',mode/'LeaseTest.java'],check=True)
subprocess.run(['java','-ea','-cp','fat','dev.modkit.waveshost.LeaseTest'],check=True)
