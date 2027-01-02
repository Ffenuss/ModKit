from pathlib import Path
import os
base=Path(__file__).resolve().parent.parent
here=base/'vm-grant-port'
mode=base/'mode-port'
work=base/'connected'
def edit(p,a,b):
    s=p.read_text()
    assert s.count(a)==1,a
    p.write_text(s.replace(a,b))
# Apply the same online lifetime guards. Keep the real BSP status service.
guards=(base/'mode-binder/prepare.py').read_text().split('src.write_text(src.read_text()+"""')[1].split("edit('Main.java','label(title)")[0]
life=(base/'mode-binder/client.inc').read_text().split('    TextView modeBadge')[0].replace('dropSamples();','')
life=life.replace('boolean leaseOk(){return issuer==null||(issuer.isBinderAlive()&&android.os.SystemClock.elapsedRealtime()<deadline);}', '''boolean leaseOk(){
        if(issuer==null)return true;
        if(!issuer.isBinderAlive())return false;
        android.os.Parcel q=android.os.Parcel.obtain(),a=android.os.Parcel.obtain();
        try{
            q.writeInterfaceToken("dev.modkit.waveskit.Lease2");
            if(!issuer.transact(android.os.IBinder.FIRST_CALL_TRANSACTION,q,a,0))return false;
            a.readException();
            long updated=a.readLong(),now=android.os.SystemClock.elapsedRealtime();
            if(updated<deadline||updated<=now||updated-now>25000)return false;
            deadline=updated;
            return true;
        }catch(Exception refused){return false;}
        finally{q.recycle();a.recycle();}
    }
    void checkExpiry(){
        if(isFinishing()||isDestroyed())return;
        if(!leaseOk()){expired();return;}
        new android.os.Handler(getMainLooper()).postDelayed(this::checkExpiry,Math.max(1,deadline-android.os.SystemClock.elapsedRealtime()));
    }''')
guards=guards.replace('postDelayed(this::expired,left)','postDelayed(this::checkExpiry,left)')
with (mode/'source.py').open('a') as f:
    f.write(guards+"\nedit('Main.java','    String mode;',"+repr(life+'    String mode;')+")\n")
# Separate APK variant for CI, pins measured after signing. Only public store key in guest.
edit(base/'vm-rights/Guest.java','"dev.modkit.relay".equals','"dev.modkit.bridge".equals')
edit(work/'bind.py','<package android:name="dev.modkit.relay"/>','<package android:name="dev.modkit.bridge"/>')
s=(base/'vm-rights/Relay.java').read_text().replace('package dev.modkit.rights;', 'package dev.modkit.bridge;')
s=s.replace('private static final String BOOT=RightsClient.nonce();','private static native byte[] redeem(byte[] request);\n    static void check(boolean value){if(!value)throw new SecurityException();}').replace('RightsClient.check','check')
s=s.replace('byte[] result=new TestAccess(getContext()).redeem(BOOT,manager,arg.charAt(0),nonce);','''System.loadLibrary("virtmode_client");
            byte[] input=new byte[33];input[0]=(byte)(arg.charAt(0)-'0');
            for(int i=0;i<32;i++)input[i+1]=(byte)Integer.parseInt(nonce.substring(2*i,2*i+2),16);
            byte[] result=redeem(input);''')
(mode/'Relay.java').write_text(s)
edit(mode/'bridge.xml','</queries>','<package android:name="dev.modkit.waveskit.control"/></queries><permission android:name="dev.modkit.relay.GRANT" android:protectionLevel="signature"/>')
edit(mode/'bridge.xml','</application>', '<provider android:name=".Relay" android:authorities="dev.modkit.relay.grants" android:permission="dev.modkit.relay.GRANT" android:exported="true"/></application>')
# The original bridge is compiled earlier by build.sh. Sign the final BSP provider after manager measurement.
p=work/'build.inc'
p.write_text(p.read_text().split('sed "s/MANAGER_PIN')[0]+'''
cp "$tmp"/{TestAccess,RightsClient}.java "$PAIR_TMP/"
cp "$tmp/Connected.apk" "$PAIR_TMP/Control.apk"
sed "s/MANAGER_PIN/$digest/" "$MODE_SRC/Relay.java" > "$tmp/Relay.java"
compile grantbridge "$tmp/Bridge.java" "$tmp/Relay.java"
package_apk grantbridge "$MODE_SRC/bridge.xml" "$MODE_SRC/Bridge.apk"
"$BT/apksigner" verify --print-certs "$MODE_SRC/Bridge.apk"
''')
# Endpoints only on CI runner loopback. No access to the guest from the test driver.
edit(work/'run.py','    import xml.etree.ElementTree as ET,re','''    print("READY loopback",flush=True)
    while not Path("done").exists():
        if Path("revoke").exists():
            with sqlite3.connect("rights/data.db") as db:db.execute("UPDATE users SET level=0,epoch=epoch+1 WHERE level=1")
        time.sleep(.25)
    sys.exit(0)
    import xml.etree.ElementTree as ET,re''')

# Guest RTC need not be synchronized. The host verifies absolute time. A signed grant
# over an unpredictable challenge cannot have been issued before the challenge.
edit(base/'vm-rights/Guest.java','byte[] nonce=new byte[32];','long began=android.os.SystemClock.elapsedRealtime();byte[] nonce=new byte[32];')
edit(base/'vm-rights/Guest.java','''long now=System.currentTimeMillis()/1000;
        check(issued<=now&&now<exp&&exp-issued==30);
        return new long[]{percent,exp};''','''long now=android.os.SystemClock.elapsedRealtime();
        check(exp-issued==30&&now>=began&&now-began<12000);
        return new long[]{percent,began+25000};''')
edit(work/'online.inc','android.os.SystemClock.elapsedRealtime()+Math.min(25000L,result[1]*1000L-System.currentTimeMillis())','result[1]')
edit(work/'bind.py','button("VIP 150"','button("Профиль VIP 150"')


# The per-launch Binder carries only a deadline. Never bridge a gap in grants.
p=work/'online.inc'
edit(p,'private int generation;', '''private volatile int generation;
    private volatile long continuousUntil;
    private android.os.IBinder ticket(int epoch,int gameUid){
        return new android.os.Binder(){
            @Override protected boolean onTransact(int code,android.os.Parcel q,android.os.Parcel a,int flags){
                if(code!=FIRST_CALL_TRANSACTION||a==null||android.os.Binder.getCallingUid()!=gameUid)return false;
                q.enforceInterface("dev.modkit.waveskit.Lease2");
                if(q.dataAvail()!=0)return false;
                long end=continuousUntil;
                a.writeNoException();
                a.writeLong(generation==epoch&&end>android.os.SystemClock.elapsedRealtime()?end:0);
                return true;
            }
        };
    }''')
edit(p,'        generation++;','        generation++;continuousUntil=0;')
edit(p,'                if(!remoteActive){','''                if(remoteActive&&continuousUntil<=android.os.SystemClock.elapsedRealtime()){
                    endRemote(true);return;
                }
                continuousUntil=until;
                if(!remoteActive){''')
edit(p,'lifetime.putBinder("issuer",new android.os.Binder());','''try{lifetime.putBinder("issuer",ticket(epoch,getPackageManager().getApplicationInfo(pkg,0).uid));}
                    catch(Exception missing){endRemote(true);return;}''')
edit(p,'name),6000);','name),3500);')
edit(work/'run.py','        if Path("revoke").exists():','''        if Path("offline").exists() and auth.poll() is None:
            auth.terminate()
            auth.wait()
            print("AUTH OFFLINE",flush=True)
        if Path("revoke").exists():''')
