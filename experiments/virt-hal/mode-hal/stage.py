"""Apply only in disposable build tree after mode-port/stage.py."""
from pathlib import Path
base=Path("experiments/virt-hal")
prod=base/"waves-product"
m=prod/"Machine.java"
s=m.read_text()
def cut(text,start,end,replacement=""):
    a=text.index(start)
    return text[:a]+replacement+text[text.index(end,a):]
s=cut(s,',media=dir.resolve("waves.img")','            Indices ledger',';\n')
s=cut(s,'            // vold checks','            runVm(raw,rom,','')
s=s.replace('runVm(raw,rom,transfer,ledger)','runVm(raw,rom,ledger)').replace('Path rom,Path media,Indices','Path rom,Indices')
s=cut(s,'            "-drive","if=none,file="+media','            "-qmp"',"""            "-chardev","socket,id=inbox,path="+inbox+",server=on,wait=off",
            "-device","virtserialport,id=pairrx,nr=2,name=dev.modkit.inbox,chardev=inbox",
""")
s=s.replace('String wire=new File','String inbox=new File(getCacheDir(),"in-"+java.util.UUID.randomUUID().toString().substring(0,12)).getPath();String wire=new File')
s=s.replace("attachMode(wire,p);","attachMode(wire,p);attachInbox(inbox,p);")
s=s.replace("    void attachMode(",(base/"inbox-boot/send.txt").read_text()+"    void attachMode(")
s=cut(s,'На рабочем столе нажмите','");','На рабочем столе нажмите «Список» → Import. Подтвердите установку обоих приложений.')
assert 'attachInbox(inbox,p)' in s and 'id=transfer' not in s
s=s.replace("lastSize=length;", """for(String line:tail.split("\\n")){
                            if((line.contains("avc: denied")&&(line.contains("inbox")||line.contains("vport3p2")))||
                               line.contains("vendor_waves_bridge")||line.contains("vport3p1")||line.contains("dev.modkit.transport")||line.contains("dev.modkit.inbox")||line.contains("vendor_inbox_app")||line.contains("com.android.packageinstaller"))
                                if(evidence.add(line)&&evidence.size()<40)android.util.Log.i("InboxBoot",line);
                        }
                        lastSize=length;""").replace('long hotUntil=0','java.util.Set<String> evidence=new java.util.HashSet<>();long hotUntil=0')
assert s.count('reply=new JSONObject(reader.readLine());')==1
s=s.replace('reply=new JSONObject(reader.readLine());','''reply=new JSONObject(reader.readLine());
            if("VSERPORT_CHANGE".equals(reply.optString("event"))){
                JSONObject d=reply.getJSONObject("data");
                if("pairrx".equals(d.optString("id")) && d.getBoolean("open")){
                    android.util.Log.i("InboxHost","guest opened read-only pair");
                    inboxRequests.offer(Boolean.TRUE);
                }
            }''')
m.write_text(s)
p=prod/"Intake.java"
s=cut(p.read_text(),'        media.setText','        system=new Button')
s=cut(s,'            if(!new File(getNoBackupFilesDir(),"waves.img")','            startActivity','            if(!file(0).isFile()||!file(1).isFile())return;\n')
s=cut(s,'boolean prepared=pair','        boolean ready=', 'boolean prepared=pair;\n')
assert 'waves.img' not in s
p.write_text(s)
p=prod/'ui.py'
p.write_text(cut(p.read_text(),"click('Подготовить диск')","provide('experiments/virt-hal/fulldisk/Waves-System.gz'"))
p=base/'mesa-bsp/vendor.sh'
s=p.read_text().replace('/dev/vport0p1 u:object_r:vendor_waves_port:s0','/dev/vport0p1 u:object_r:vendor_waves_port:s0\n/dev/vport3p2 u:object_r:vendor_inbox_port:s0')
p.write_text(s.replace('/dev/vport0p1','/dev/vport3p1'))
with (base/'storage/virt_composer.te').open('a') as out:
    print("""
allow vendor_waves_bridge activity_service:service_manager find;
type vendor_inbox_port, dev_type;
type vendor_inbox_app, domain;
app_domain(vendor_inbox_app)
# Required by ActivityThread before publishing the provider. No service registration.
allow vendor_inbox_app activity_service:service_manager find;
allow vendor_inbox_app vendor_inbox_port:chr_file { getattr open read };
neverallow vendor_inbox_app vendor_inbox_port:chr_file write;
neverallow { appdomain -vendor_inbox_app } vendor_inbox_port:chr_file { open read write };
""",file=out)
p=base/'waves-media/add.py'
s=p.read_text().replace('/dev/vport0p1','/dev/vport3p1').replace('</signer>', '<package name="dev.modkit.transport"><seinfo value="wavesinbox"/></package></signer>')
assert 'wavesinbox' in s
p.write_text(s+"""
install('inbox/Transport.apk',root/'app/WavesTransport/WavesTransport.apk')
install('inbox/Inbox.apk',root/'app/Inbox/Inbox.apk')
with (root/'etc/ueventd.rc').open('a') as out:
    print('/dev/vport3p2 0444 root root',file=out)
with (policy/'vendor_seapp_contexts').open('a') as out:
    print('user=_app seinfo=wavesinbox name=dev.modkit.transport domain=vendor_inbox_app type=app_data_file levelFrom=all',file=out)
""")

p=base/'storage/virt_composer.te'
orig='allow vendor_waves_bridge vendor_waves_port:chr_file { getattr open read write };'
assert orig in p.read_text()
s=p.read_text().replace(orig,(base/'mode-hal/status.te').read_text()).replace('{ appdomain -vendor_waves_bridge } vendor_waves_port','appdomain vendor_waves_port')
p.write_text(s)
p=base/'mesa-bsp/vendor.sh'
p.write_text(p.read_text().replace('/dev/vport3p1 u:object_r:vendor_waves_port:s0','/dev/vport3p1 u:object_r:vendor_waves_port:s0\n/vendor/bin/hw/virtmode u:object_r:vendor_mode_relay_exec:s0').replace('bash reference.sh','bash reference.sh\nbash mode-hal/build.sh'))
with (base/'storage/mapper_service_contexts').open('a') as f:
    print('\nvendor.modkit.mode.IStatus/default u:object_r:vendor_mode_service:s0',file=f)
p=base/'waves-media/add.py'
s=p.read_text().replace('/dev/vport3p1 0666 root root','/dev/vport3p1 0600 nobody nobody')
p.write_text(s+"""
install('mode-hal/libvirtmode_client.so',root/'app/WavesBridge/lib/arm64/libvirtmode_client.so')
install('mode-hal/status',root/'bin/hw/virtmode')
(root/'bin/hw/virtmode').chmod(0o755)
install('mode-hal/status.xml',root/'etc/vintf/manifest/virtmode.xml')
(root/'etc/init/virtmode.rc').write_text('''service vendor.virtmode /vendor/bin/hw/virtmode
    class main
    user nobody
    group nobody
    interface aidl vendor.modkit.mode.IStatus/default
''')
""")

p=base/'sdk-board/stage.sh'
s=p.read_text()
assert s.count('/usr/sbin/e2fsck -fn')==1
p.write_text(s.replace('/usr/sbin/e2fsck -fn','''matrix=/etc/vintf/compatibility_matrix.xml
cmp ../mode-hal/matrix.xml ../ref/system_ext/etc/vintf/compatibility_matrix.xml
$debug -R "ea_get -f matrix.ctx /etc/vintf/manifest.xml security.selinux" "$img"
test -s matrix.ctx
$debug -w -R "write ../mode-hal/matrix.xml $matrix" "$img"
$debug -w -R "set_inode_field $matrix mode 0100644" "$img"
$debug -w -R "set_inode_field $matrix uid 0" "$img"
$debug -w -R "set_inode_field $matrix gid 0" "$img"
$debug -w -R "ea_set -f matrix.ctx $matrix security.selinux" "$img"
$debug -R "ea_get -f staged.ctx $matrix security.selinux" "$img"
cmp matrix.ctx staged.ctx
$debug -R "dump $matrix staged.xml" "$img"
cmp ../mode-hal/matrix.xml staged.xml
/usr/sbin/e2fsck -fn'''))

p=prod/'Machine.java'
s=p.read_text().replace('line.contains("vendor_waves_bridge")','line.contains("vendor_waves_bridge")||line.contains("vendor_mode_relay")||line.contains("virtmode")||line.contains("vendor.modkit.mode")').replace('evidence.size()<40','evidence.size()<90')
s=s.replace('java.lang.Process p=new ProcessBuilder','long bootZero=SystemClock.elapsedRealtime();java.util.HashSet<String> steps=new java.util.HashSet<>();android.util.Log.i("VMTime","spawn "+bootZero);java.lang.Process p=new ProcessBuilder')
s=s.replace('tail=new String(buf,"UTF-8");','''tail=new String(buf,"UTF-8");
                        for(String milestone:new String[]{"LIBAVB result=0","Linux version","init first stage","init second stage","starting service 'vendor.virtmode'","starting service 'surfaceflinger'","starting service 'zygote'","sys.boot_completed=1","fscrypt","init_user0","Enforcing"}){
                            if(!steps.contains(milestone)&&tail.contains(milestone)){
                                steps.add(milestone);
                                android.util.Log.i("VMTime",milestone+" ms="+(SystemClock.elapsedRealtime()-bootZero));
                            }
                        }''')
s=s.replace('if(!firstFrame){','if(!firstFrame){android.util.Log.i("VMTime","scanout ms="+(SystemClock.elapsedRealtime()-bootZero));')
assert 'long bootZero=' in s and 'steps.add(' in s
p.write_text(s)

s=p.read_text().replace('boolean ready=false;boolean firstFrame=false;', 'boolean ready=false;boolean firstFrame=false;long nextProbe=60000;')
needle='                    if(!ready)Thread.sleep(1200);'
assert needle in s
s=s.replace(needle,'''                    if(!ready&&SystemClock.elapsedRealtime()-bootZero>=nextProbe){
                        nextProbe+=15000;
                        try{
                            send("screendump",new JSONObject().put("filename",ppm.getPath()));
                            if(ppm.length()==691215){
                                byte[] data=Files.readAllBytes(ppm.toPath());
                                int diff=0;
                                for(int n=18;n<data.length;n+=3)if(data[n]!=data[15]||data[n+1]!=data[16]||data[n+2]!=data[17])diff++;
                                if(diff>256){
                                    display(ppm);
                                    android.util.Log.i("VMTime","nonuniform pixels="+diff+" ms="+(SystemClock.elapsedRealtime()-bootZero));
                                }
                            }
                        }catch(IOException unavailable){android.util.Log.w("VMTime","no early scanout "+unavailable.getClass().getSimpleName());}
                    }
'''+needle)
assert 'long nextProbe=' in s
p.write_text(s)

s=p.read_text()
a='if(row.toString().equals(query)||row.length()==0)'
assert a in s
s=s.replace(a,'''if(row.toString().matches("UNCONFIRMED:(idle|client|pending|invalid)")){
                                android.util.Log.i("ModeProbe",row.toString());
                                row.setLength(0);continue;
                            }
                            '''+a)
p.write_text(s)

s=p.read_text()
a="runVm(raw,rom,ledger);"
assert a in s
s=s.replace(a,'android.util.Log.i("VMTime","storage "+android.system.Os.stat(raw.toString()).st_ino);'+a)
a='for(String line:tail.split'
i=s.index(a)
s=s[:i]+'''for(String event:tail.split("\\n")){
                            if((event.contains("powerctl_shutdown_time_ms:")||event.contains("fscrypt_initialize_systemwide_keys")||event.contains("cryptfs init_user0")||event.contains("SELinux: Enforcing")||event.contains("sync() after umount took"))&&steps.add(event))android.util.Log.i("VMTime",event);
                        }
                        '''+s[i:]
p.write_text(s)

s=p.read_text()
a='else if(e.equals("power-menu"))send('
assert a in s
s=s.replace('if(label.equals("Питание"))key.setOnLongClickListener(v->{events.offer("power-menu");return true;});','''if(label.equals("Питание")){
                long[] last={-100000L};
                key.setOnLongClickListener(v->{
                    long now=android.os.SystemClock.elapsedRealtime();
                    String request=now-last[0]<90000?"power-long":"power-menu";
                    last[0]=now;
                    android.util.Log.i("VMTime","menu long click "+request);
                    events.offer(request);
                    return true;
                });
            }''')
s=s.replace(a,'''else if(e.equals("power-menu")){
                            send("send-key",new JSONObject().put("keys",new JSONArray()
                                .put(new JSONObject().put("type","qcode").put("data","power"))
                                .put(new JSONObject().put("type","qcode").put("data","volumeup"))).put("hold-time",350));
                            android.util.Log.i("VMTime","QMP power + volume up accepted");
                        }
                        else if(e.equals("power-long"))send(''')
p.write_text(s)
