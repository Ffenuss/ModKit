package dev.modkit.mode;
import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import java.security.MessageDigest;
import java.io.*;
public final class Sender extends Activity implements ServiceConnection {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return s.toString();}
    public void onCreate(Bundle b){
        super.onCreate(b);
        try{
            if(!bindService(new Intent().setClassName("dev.modkit.mode","dev.modkit.mode.Channel"),this,BIND_AUTO_CREATE))throw new AssertionError();
        }catch(SecurityException denied){Log.i("ModeProof","refused bind "+getPackageName());}
    }
    public void onServiceDisconnected(ComponentName n){}
    public void onServiceConnected(ComponentName n,IBinder peer){
        new Thread(()->{
            try{exercise(IMode.Stub.asInterface(peer));}
            catch(SecurityException denied){Log.i("ModeProof","refused call "+getPackageName());}
            catch(Throwable e){Log.e("ModeProof","failed",e);}
        }).start();
    }
    void exercise(IMode bus)throws Exception{
        String pkg=getPackageName();
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        String cert=hex(d.digest(getPackageManager().getPackageInfo(pkg,134217728).signingInfo.getApkContentsSigners()[0].toByteArray()));
        String apk;
        try(InputStream in=new FileInputStream(getApplicationInfo().sourceDir)){apk=hex(d.digest(in.readAllBytes()));}
        String body="O:"+pkg+":2:"+cert+":"+apk+":base:"+apk+":"+hex("Оригинал".getBytes())+":";
        try{bus.challenge(2);throw new AssertionError();}catch(SecurityException expected){}
        for(int i=1;i<=9;i++){
            String t=bus.challenge(1);
            long seq=i==7?1:i;
            long now=SystemClock.elapsedRealtime();
            String f="V1:"+t+":"+seq+":"+body+now;
            if(i==9)f=f.replace(":O:",":P:").replace(":base:",":12345678-1234-3123-8123-123456789abc:").replace(hex("Оригинал".getBytes()),hex("Morning".getBytes()));
            if(i==1)f=f.replace(cert,"bad");
            if(i==2)f=f.replace(":2:"+cert,":9:"+cert);
            if(i==3)f=f.replace(apk,"0".repeat(64));
            if(i==4)t="wrong";
            if(i==5)Thread.sleep(2600);
            boolean accepted=bus.submit(t,seq,now,f);
            check(accepted==(i==6||i>=8));
            if(i==6)check(!bus.submit(t,seq,now,f));
            Log.i("ModeProof","sample "+i+" "+accepted);
            if(i==8)Thread.sleep(8000);
        }
        Thread.sleep(20000);
        runOnUiThread(()->{unbindService(this);finish();});
    }
}