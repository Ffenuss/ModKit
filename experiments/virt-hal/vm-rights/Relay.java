package dev.modkit.rights;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.security.MessageDigest;

/** Loopback Android integration host. Deliberately no URL, path or arbitrary profile inputs. */
public final class Relay extends ContentProvider {
    private static final String MANAGER="dev.modkit.waveskit.control";
    private static final String BOOT=RightsClient.nonce();
    public boolean onCreate(){return true;}
    public synchronized Bundle call(String method,String arg,Bundle extras){
        RightsClient.check("lease2".equals(method)&&extras==null);
        int calling=Binder.getCallingUid();
        PackageManager pm=getContext().getPackageManager();
        RightsClient.check(MANAGER.equals(getCallingPackage())&&
            pm.checkSignatures(calling,android.os.Process.myUid())==PackageManager.SIGNATURE_MATCH&&
            java.util.Arrays.equals(pm.getPackagesForUid(calling),new String[]{MANAGER}));
        RightsClient.check(arg!=null&&arg.matches("[012][0-9a-f]{64}"));
        String nonce=arg.substring(1);
        long identity=Binder.clearCallingIdentity();
        try{
            android.content.pm.ApplicationInfo app=pm.getApplicationInfo(MANAGER,0);
            RightsClient.check(app.uid==calling&&app.splitSourceDirs==null);
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=new FileInputStream(app.sourceDir)){
                byte[] buf=new byte[65536];int n;
                while((n=in.read(buf))!=-1)digest.update(buf,0,n);
            }
            String manager=String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,digest.digest()));
            RightsClient.check(manager.equals("MANAGER_PIN"));
            byte[] result=new TestAccess(getContext()).redeem(BOOT,manager,arg.charAt(0),nonce);
            Bundle b=new Bundle();b.putByteArray("lease",result);return b;
        }catch(Exception denied){return Bundle.EMPTY;}
        finally{Binder.restoreCallingIdentity(identity);}
    }
    public String getType(Uri u){return null;}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
}
