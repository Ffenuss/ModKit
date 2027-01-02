from pathlib import Path
base=Path(__file__).resolve().parent.parent
here=base/'vm-grant-port'
hal=base/'mode-hal'
prod=base/'waves-product'
def edit(p,a,b):
    s=p.read_text()
    assert s.count(a)==1,a
    p.write_text(s.replace(a,b))
def append(path,s):
    with path.open('a') as f:f.write('\n'+s+'\n')
api='vendor/modkit/mode/IGrant.aidl'
(hal/api).write_text('package vendor.modkit.mode;\n@VintfStability\ninterface IGrant { byte[] redeem(in byte[] request); }\n')
p=hal/'build.sh'
edit(p,'sha256sum "$api" frozen/"$api"', '''sha256sum "$api" frozen/"$api"
grant=vendor/modkit/mode/IGrant.aidl
"$bt/aidl" --dumpapi --structured --stability=vintf -I. -o grantapi "$grant"
ghash=$(cd grantapi && (find ./ -name '*.aidl' -print0|LC_ALL=C sort -z|xargs -0 sha1sum;echo latest)|sha1sum|cut -d' ' -f1)
echo "IGrant V1=$ghash"
"$bt/aidl" --lang=ndk --structured --stability=vintf --version=1 --hash="$ghash" --min_sdk_version=35 -I. --out=gen --header_out=hdr "$grant"
sha256sum "$grant" grantapi/"$grant"''')
p.write_text(p.read_text().replace('gen/vendor/modkit/mode/IStatus.cpp','gen/vendor/modkit/mode/{IStatus,IGrant}.cpp'))
append(hal/'client.cpp',(here/'jni.cpp').read_text())
edit(hal/'service.cpp','int main(){',(here/'grant.cpp').read_text()+'\nint main(){')
edit(hal/'service.cpp','    ABinderProcess_startThreadPool();','''    auto grant=ndk::SharedRefBase::make<Grant>();
    auto gb=grant->asBinder();
    AIBinder_setRequestingSid(gb.get(),true);
    if(AServiceManager_addService(gb.get(),"vendor.modkit.mode.IGrant/default")!=STATUS_OK)return 8;
    ABinderProcess_startThreadPool();''')
edit(hal/'status.xml','</hal>','<fqname>IGrant/default</fqname></hal>')
edit(hal/'matrix.xml','</hal>','<interface><name>IGrant</name><instance>default</instance></interface></hal>')
append(base/'storage/mapper_service_contexts','vendor.modkit.mode.IGrant/default u:object_r:vendor_mode_service:s0')
append(base/'storage/virt_composer.te','''type vendor_grants_port, dev_type;
allow vendor_mode_relay vendor_grants_port:chr_file { getattr open read write };
neverallow appdomain vendor_grants_port:chr_file { open read write };''')
edit(base/'mesa-bsp/vendor.sh','/dev/vport3p2 u:object_r:vendor_inbox_port:s0','/dev/vport3p2 u:object_r:vendor_inbox_port:s0\n/dev/vport3p3 u:object_r:vendor_grants_port:s0')
edit(base/'waves-media/add.py','    interface aidl vendor.modkit.mode.IStatus/default','    interface aidl vendor.modkit.mode.IStatus/default\n    interface aidl vendor.modkit.mode.IGrant/default')
append(base/'waves-media/add.py',"""with (root/'etc/ueventd.rc').open('a') as out:
    print('/dev/vport3p3 0600 nobody nobody',file=out)""")
p=prod/'Machine.java'
edit(p,'String inbox=new File','String grants=new File(getCacheDir(),"gr-"+java.util.UUID.randomUUID().toString().substring(0,12)).getPath();String inbox=new File')
edit(p,'"-chardev","socket,id=inbox','''"-chardev","socket,id=grants,path="+grants+",server=on,wait=off",
            "-device","virtserialport,id=grantsrx,nr=3,name=dev.modkit.grants,chardev=grants",
            "-chardev","socket,id=inbox''')
edit(p,'attachInbox(inbox,p);','attachInbox(inbox,p);attachGrants(grants,p);')
edit(p,'    void attachInbox(',(here/'host.inc').read_text()+'    void attachInbox(')
p=prod/'build.sh'
edit(p,'javac --release 11 -cp "$jar"', '''cp "$PAIR_TMP"/{TestAccess,RightsClient}.java src/
bc=/usr/share/java/bcprov.jar
javac --release 11 -cp "$jar:$bc"''')
edit(p,'classes/dev/modkit/waveshost/*.class','classes/dev/modkit/{waveshost,rights}/*.class "$bc"')
edit(p,'aapt2 link -I "$jar"','''sed -i 's|<application |<uses-permission android:name="android.permission.INTERNET"/><application android:usesCleartextTraffic="false" |' AndroidManifest.xml
aapt2 link -I "$jar" -A "$PAIR_TMP/assets"''')
edit(p,'unsigned.apk classes.dex','unsigned.apk classes*.dex')

p=base/'power-check/cycle.py'
s=p.read_text()
s=s[:s.index("    scene('profiles',")]+"""    import os
    def grant(tag,button,hp):
        scene('request'+tag,button,button)
        scene('boost',r'здоровье\\s+30',r'Удар')
        scene('effect'+tag,r'здоровье\\s+'+str(hp))
        mode('Профиль · '+tag)
    grant('VIP','150',15)
    Path(os.environ['PAIR_TMP'],'revoke').touch()
    scene('revoked',r'профиль недоступен')
    disk=off('one')
    restart()
    scene('catalog',r'Выберите игру|Открыть Волны',r'Открыть')
    scene('retry','150','150')
    scene('denied',r'профиль недоступен')
    grant('Free','100',20)
    Path(os.environ['PAIR_TMP'],'offline').touch()
    scene('expired',r'профиль недоступен')
    scene('original',r'Играть без профиля',r'Играть')
    scene('restored',r'здоровье\\s+20')
    mode('Оригинал')
    assert off("two")==disk
    print("PASS VM live VIP revoked Free offline original",flush=True)
"""+s[s.rindex('finally:'):]
p.write_text(s.replace('time.sleep(6)\\n                    return','time.sleep(1 if label in ("boost","requestVIP","requestFree") else 6)\\n                    return'))

edit(p,"scene('request'+tag,button,button)","scene('request'+tag,'Free' if tag=='VIP' else button,button)")
edit(p,"scene('retry','150','150')","scene('retry','Free','150')")
edit(p,'                if hit or re.search(tap,name,re.I)',"""                if label in ('requestVIP','retry') and len(buttons)>=4 and re.search(r'Free.*100',buttons[0][0],re.I) and 'VIP' in buttons[2][0] and 'Играть' in buttons[3][0]:
                    hit=row==buttons[1][1]
                if hit or re.search(tap,name,re.I)""")

edit(p,"log=adb('logcat','-d','-s','InboxBoot:I'", """print(adb('logcat','-d','-s','VMGrant:I','VMCost:I')[-2200:],flush=True)
    log=adb('logcat','-d','-s','InboxBoot:I'""")
edit(prod/'Machine.java','void attachGrants(String path,java.lang.Process owner){','''void attachGrants(String path,java.lang.Process owner){
        new Thread(()->{
            long start=SystemClock.elapsedRealtime();
            for(int i=0;i<32&&owner.isAlive();i++){
                long cpu=android.os.Process.getElapsedCpuTime();
                android.util.Log.i("VMCost","t="+(SystemClock.elapsedRealtime()-start)+" wrapperCpuMs="+cpu+
                    " wrapperPssKiB="+android.os.Debug.getPss());
                SystemClock.sleep(20000);
            }
        },"host-cost").start();''')

# Cold boot can settle on the swipe-only lock screen before the first drawer.
edit(p,"    time.sleep(45)\n    drawer()\n    tap_word('ModKit')",'''    stable=gestures=0
    for i in range(46):
        time.sleep(6)
        t=observe("resume"+str(i))
        if lock_screen(t):
            stable+=1
            if stable>=3 and gestures<2 and "Unlock for all features" in t:
                swipe_test_guest()
                gestures+=1
                stable=0
                time.sleep(12)
        elif "Gallery" in t or "Search apps" in t:
            drawer()
            tap_word("ModKit")
            break
        else:stable=0
    else:raise AssertionError("Launcher not visible on cold boot")''')
