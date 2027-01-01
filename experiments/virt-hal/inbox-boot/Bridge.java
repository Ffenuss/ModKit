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
        try(android.net.LocalSocket socket=new android.net.LocalSocket()){
            socket.connect(new android.net.LocalSocketAddress("virt.mode.v1"));
            if(socket.getPeerCredentials().getUid()!=9999)throw new SecurityException();
            FileDescriptor fd=socket.getFileDescriptor();
            byte[] buffer=new byte[33];int size=0;
            while(!Thread.currentThread().isInterrupted()){
                StructPollfd poll=new StructPollfd();poll.fd=fd;poll.events=(short)OsConstants.POLLIN;
                if(Os.poll(new StructPollfd[]{poll},500)==0)continue;
                int n=Os.read(fd,buffer,size,33-size);
                if(n<=0)return;
                size+=n;if(size<33)continue;
                long now=SystemClock.elapsedRealtime();
                String nonce=new String(buffer,0,32,"US-ASCII");
                if(buffer[32]!=10||!nonce.matches("[0-9a-f]{32}"))return;
                size=0;
                Bundle result=getContentResolver().call(android.net.Uri.parse("content://"+GAME+".mode"),"read1",nonce,null);
                if(result==null||!path.equals(installed()))return;
                String mode=result.getString("mode","");
                if(mode.length()>470||!mode.matches("[a-zA-Z0-9:-]+"))return;
                String clock=String.format(java.util.Locale.ROOT,"%d.%02d",now/1000,(now%1000)/10);
                byte[] b=("MODE1:"+nonce+":"+clock+":Result: Bundle[{mode="+mode+"}]\n").getBytes("US-ASCII");
                if(Thread.currentThread().isInterrupted()||Os.write(fd,b,0,b.length)!=b.length)return;
            }
        }
    }
    public IBinder onBind(Intent intent){
        pump=new Thread(()->{try{serve();}catch(Exception failure){android.util.Log.w("ModePort",failure.getClass().getSimpleName());}});
        pump.start();return token;
    }
    public boolean onUnbind(Intent i){pump.interrupt();return false;}
    public void onDestroy(){if(pump!=null)pump.interrupt();super.onDestroy();}
}
