package dev.modkit.bridge;
import android.app.Service;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.system.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;
public final class Bridge extends Service {
    final Binder token=new Binder();
    Thread pump;
    static final String GAME="dev.modkit.waveskit.game";
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return s.toString();}
    String installed() throws Exception {
        PackageManager pm=getPackageManager();
        PackageInfo p=pm.getPackageInfo(GAME,PackageManager.GET_SIGNING_CERTIFICATES);
        ProviderInfo provider=pm.resolveContentProvider(GAME+".mode",0);
        if(provider==null||!GAME.equals(provider.packageName)||p.applicationInfo.uid!=provider.applicationInfo.uid||
           !GAME.concat(".SELECT").equals(provider.readPermission)||p.getLongVersionCode()!=2||
           p.applicationInfo.splitSourceDirs!=null||pm.checkSignatures(GAME,getPackageName())!=PackageManager.SIGNATURE_MATCH)
            throw new SecurityException();
        return p.applicationInfo.sourceDir;
    }
    void serve() throws Exception{
        String path=installed();
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(path)){
            byte[] buf=new byte[32768];int n,total=0;
            while((n=in.read(buf))>0){if((total+=n)>4194304)throw new SecurityException();d.update(buf,0,n);}
        }
        if(!"GAME_PIN".equals(hex(d.digest())))throw new SecurityException();
        // This adapter is packaged only on the signed BSP partition.
        System.loadLibrary("virtmode_client");
        while(!Thread.currentThread().isInterrupted()){
            String nonce=challenge();
            if(nonce==null)return;
            if(nonce.isEmpty()){Thread.sleep(240);continue;}
            if(!nonce.matches("[0-9a-f]{32}"))return;
            Bundle result=getContentResolver().call(android.net.Uri.parse("content://"+GAME+".mode"),"read1",nonce,null);
            if(result==null||!path.equals(installed()))return;
            String mode=result.getString("mode","");
            if(!valid(mode,nonce))continue;
            if(Thread.currentThread().isInterrupted())return;
            submit(mode.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        }
    }
    static boolean valid(String value,String q){
        if(value==null||value.length()>500||!q.matches("[0-9a-f]{32}"))return false;
        String[] fields=value.split(":",-1);
        return fields.length==12&&fields[0].equals("V1")&&fields[1].equals(q)&&
            fields[2].matches("[1-9][0-9]{0,17}")&&fields[3].matches("[OP]")&&
            fields[4].equals(GAME)&&fields[5].equals("2")&&fields[6].matches("[0-9a-f]{64}")&&
            fields[7].equals("GAME_PIN")&&fields[8].matches("base|[0-9a-f-]{36}")&&
            fields[9].matches("[0-9a-f]{64}")&&fields[10].matches("(?:[0-9a-f]{2}){1,80}")&&
            fields[11].matches("[0-9]{1,12}");
    }
    private static native String challenge();
    private static native boolean submit(byte[] sample);
    public IBinder onBind(Intent intent){
        pump=new Thread(()->{try{serve();}catch(Exception|LinkageError failure){android.util.Log.w("ModePort",failure.getClass().getSimpleName());}});
        pump.start();return token;
    }
    public boolean onUnbind(Intent i){pump.interrupt();return false;}
    public void onDestroy(){if(pump!=null)pump.interrupt();super.onDestroy();}
}
