package org.modkit.graphics;
import android.app.Activity;
import android.util.Log;
import java.io.*;
import java.security.MessageDigest;
import java.util.concurrent.TimeUnit;
public final class Probe extends Activity {
    public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        new Thread(this::run).start();
    }
    void run() {
        long start=android.os.SystemClock.elapsedRealtime();
        try {
            Process p=new ProcessBuilder(getApplicationInfo().nativeLibraryDir+"/librender.so").start();
            new Thread(()->{
                try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getErrorStream()))){
                    String line;
                    while((line=r.readLine())!=null) Log.i("HostEGL",line);
                } catch(IOException ignored){}
            }).start();
            new Thread(()->{
                try { if(!p.waitFor(25,TimeUnit.SECONDS))p.destroyForcibly(); }
                catch(InterruptedException e){p.destroyForcibly();}
            }).start();
            try(DataInputStream in=new DataInputStream(p.getInputStream())){
                for(int i=0;i<2;i++){
                    p.getOutputStream().write(i);
                    p.getOutputStream().flush();
                    byte[] data=new byte[16384];
                    in.readFully(data);
                    for(int j=0;j<4096;j++){
                        int off=j*4;
                        if((data[off]&255)!=(j%64<32?0:255) || (data[off+1]&255)!=(j<2048?0:255)
                           || (data[off+2]&255)!=255*i || data[off+3]!=-1)throw new IOException("pixel "+j);
                    }
                    StringBuilder hash=new StringBuilder();
                    for(byte b:MessageDigest.getInstance("SHA-256").digest(data))hash.append(String.format("%02x",b&255));
                    Log.i("HostEGL","frame="+i+" sha256="+hash+" elapsedMs="+(android.os.SystemClock.elapsedRealtime()-start));
                }
                if(p.waitFor()!=0)throw new IOException("exit");
                Log.i("HostEGL","PASS");
            } finally { if(p.isAlive())p.destroyForcibly(); }
        } catch(Exception e){Log.e("HostEGL","FAIL",e);}
    }
}
