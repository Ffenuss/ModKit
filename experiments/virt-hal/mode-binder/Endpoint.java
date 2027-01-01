package dev.modkit.mode;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import java.io.*;
import java.security.*;
import java.util.Arrays;

// Scope is one signed application, one pending sample, one current host challenge.
final class Endpoint extends IMode.Stub {
    private final Context ctx;
    private final Lease lease;
    private String token;
    private long last,issued;
    private int uid=-1;
    Endpoint(Context ctx,Lease lease){this.ctx=ctx;this.lease=lease;}
    private int authenticate(){
        int id=Binder.getCallingUid();
        PackageManager pm=ctx.getPackageManager();
        String pkg=Intake.IDS[1];
        try{
            if(!Arrays.equals(pm.getPackagesForUid(id),new String[]{pkg})||
               pm.checkSignatures(id,android.os.Process.myUid())!=PackageManager.SIGNATURE_MATCH)
                throw new SecurityException();
            PackageInfo p=pm.getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES);
            if(p.applicationInfo.uid!=id||p.getLongVersionCode()!=2||p.applicationInfo.splitSourceDirs!=null||
               p.signingInfo.hasMultipleSigners())throw new SecurityException();
            MessageDigest d=MessageDigest.getInstance("SHA-256");
            if(!Intake.CERT.equals(Intake.hex(d.digest(p.signingInfo.getApkContentsSigners()[0].toByteArray()))))
                throw new SecurityException();
            try(InputStream in=new FileInputStream(p.applicationInfo.sourceDir)){
                byte[] b=new byte[16384];int count=0,n;
                while((n=in.read(b))>0){
                    if((count+=n)>4194304)throw new SecurityException();
                    d.update(b,0,n);
                }
            }
            if(!Intake.HASH[1].equals(Intake.hex(d.digest())))throw new SecurityException();
            return id;
        }catch(Exception e){throw new SecurityException("identity");}
    }
    public synchronized String confirmed(){
        if(authenticate()!=uid)throw new SecurityException();
        return lease.state(SystemClock.elapsedRealtime());
    }
    synchronized void reset(){token=null;uid=-1;last=0;lease.clear();}
    public synchronized String challenge(int protocol){
        int who=authenticate();
        if(protocol!=1){reset();throw new SecurityException("version");}
        uid=who;issued=SystemClock.elapsedRealtime();
        return token=lease.query(issued);
    }
    public synchronized boolean submit(String session,long sequence,long stamp,String frame){
        int who=authenticate();
        long now=SystemClock.elapsedRealtime();
        String nonce=token;token=null;
        if(uid!=who||nonce==null||!nonce.equals(session)||sequence<=last||sequence<1||
            stamp<issued||stamp>now||now-issued>2500||frame==null||frame.length()>610||
            !frame.startsWith("V1:"+nonce+":"+sequence+":")||!frame.endsWith(":"+stamp)){
            lease.clear();return false;
        }
        last=sequence;
        String clock=String.format(java.util.Locale.ROOT,"%d.%02d",issued/1000,(issued%1000)/10);
        return !Lease.UNKNOWN.equals(lease.answer("MODE1:"+nonce+":"+clock+":Result: Bundle[{mode="+frame+"}]",now));
    }
}