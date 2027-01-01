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
shutil.copy(mode/'Lease.java',prod)
m=prod/'Machine.java'
link=(base/'mode-port/link.txt').read_text()
s=m.read_text().replace('    void status(',link+'    void status(')
s=s.replace('layout.addView(state);','badge=new TextView(this);badge.setText(Lease.UNKNOWN);layout.addView(badge);layout.addView(state);')
s=s.replace('String socket=new File','String wire=new File(getCacheDir(),"mode-"+java.util.UUID.randomUUID().toString().substring(0,12)).getPath();String socket=new File')
s=s.replace('"-audiodev",','"-chardev","socket,id=mode,path="+wire+",server=on,wait=off","-device","virtserialport,nr=1,name=dev.modkit.mode,chardev=mode", "-audiodev",')
s=s.replace('released=true;', 'released=true;attachMode(wire,p);').replace('finally{running=false;}', 'finally{channelActive=false;lease.clear();running=false;}')
s=s.replace('if(e.getActionMasked()!=MotionEvent.ACTION_DOWN','if(e.getActionMasked()==MotionEvent.ACTION_DOWN)lease.clear();if(e.getActionMasked()!=MotionEvent.ACTION_DOWN')
assert 'attachMode(wire,p)' in s
s=s.replace('ready=true;status(', 'guestReady=true;ready=true;status(')
edit(m,s)

p=base/'mesa-bsp/vendor.sh'
s=p.read_text()
needle='/dev/hvc0 u:object_r:console_device:s0'
assert s.count(needle)==1
p.write_text(s.replace(needle,needle+'\n/dev/vport0p1 u:object_r:vendor_waves_port:s0'))
with (base/'storage/virt_composer.te').open('a') as out:
    print("""
type vendor_waves_port, dev_type;
type vendor_waves_bridge, domain;
app_domain(vendor_waves_bridge)
allow vendor_waves_bridge vendor_waves_port:chr_file { getattr open read write };
neverallow { appdomain -vendor_waves_bridge } vendor_waves_port:chr_file { open read write };
""",file=out)
with (base/'waves-media/add.py').open('a') as out:
    print("""
rcfile.write_text(rcfile.read_text().split('# Disposable userdebug VM only.')[0])
assert 'virt-crashlog' not in rcfile.read_text() and '/system/bin/sh' not in rcfile.read_text()
install('mode-port/Bridge.apk',root/'app/WavesBridge/WavesBridge.apk')
with (root/'etc/ueventd.rc').open('a') as rules:
    print('/dev/vport0p1 0666 root root',file=rules)
policy=root/'etc/selinux'
policy.mkdir(exist_ok=True)
assert not (policy/'vendor_mac_permissions.xml').exists()
public=Path('mode-port/public.hex').read_text().strip()
assert len(public)>500 and all(x in '0123456789abcdef' for x in public)
(policy/'vendor_mac_permissions.xml').write_text('<policy><signer signature="'+public+'"><package name="dev.modkit.bridge"><seinfo value="wavesbridge"/></package></signer></policy>')
with (policy/'vendor_seapp_contexts').open('a') as out:
    print('user=_app seinfo=wavesbridge name=dev.modkit.bridge domain=vendor_waves_bridge type=app_data_file levelFrom=all',file=out)
""",file=out)

s=m.read_text().replace('"Поиск"','"Список"').replace('else if(e.equals("power-menu"))','''else if(e.equals("meta_l"))send("send-key",new JSONObject().put("keys",new JSONArray().put(new JSONObject().put("type","qcode").put("data","ctrl")).put(new JSONObject().put("type","qcode").put("data","a"))).put("hold-time",120));
                        else if(e.equals("power-menu"))''')
s=s.replace('«Файлы» → WAVES','На рабочем столе нажмите «Список» → Files → WAVES')
m.write_text(s)

# QEMU 9.2 hw/input/virtio-input-hid.c, protocol B, single active contact.
s=m.read_text().replace('virtio-tablet-pci','virtio-multitouch-pci')
start=s.index('            String point=')
end=s.index('            return true;',start)
s=s[:start]+"""            boolean move=e.getActionMasked()==MotionEvent.ACTION_MOVE;
            String kind=move?"update":down?"begin":"end";
            String prefix="{type:'mtt',data:{slot:0,'tracking-id':";
            String contact=prefix+(down||move?0:-1)+",type:'"+kind+"',axis:'x',value:0}}";
            String data=prefix+"0,type:'data',axis:'";
            if(down||move)contact+=","+data+"x',value:"+x+"}},"+data+"y',value:"+y+"}}";
            if(!move)contact+=",{type:'btn',data:{button:'touch',down:"+down+"}}";
            if(!events.offer("["+contact+"]"))status("Очередь ввода заполнена");
"""+s[end:]
assert 'virtio-multitouch-pci' in s
m.write_text(s)
