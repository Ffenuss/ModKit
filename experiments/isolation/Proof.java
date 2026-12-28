package dev.modkit.slots.control;

import android.app.Activity;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.util.zip.*;

public final class Proof extends Activity {
    static void check(boolean b){if(!b)throw new AssertionError();}
    protected void onCreate(Bundle b){
        super.onCreate(b);
        new Thread(()->{
            try{exercise();Log.i("SlotProof","PROOF_OK");}
            catch(Throwable t){Log.e("SlotProof","PROOF_FAIL",t);}
            runOnUiThread(this::finish);
        }).start();
    }
    private byte[] sample() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(out)){
            z.putNextEntry(new ZipEntry("AndroidManifest.xml"));
            z.write(new byte[]{3,0,8,0,8,0,0,0});
            z.closeEntry();
            z.putNextEntry(new ZipEntry("lib/arm64-v8a/libunity.so"));
            z.closeEntry();
        }
        return out.toByteArray();
    }
    private void exercise() throws Exception{
        File canary=new File(getFilesDir(),"deny-canary");
        try{
            try(FileOutputStream f=new FileOutputStream(canary)){f.write(42);}
            LogPath.record(canary);
            Scan a=new Scan();
            try(InputStream in=new FileInputStream(getApplicationInfo().sourceDir)){
                a.run(this,in,-1,Probe.class);
            }
            check(a.dex==1 && a.uid!=android.os.Process.myUid());
            try(FileInputStream in=new FileInputStream(canary)){check(in.read()==42);}
            Log.i("SlotProof","host="+android.os.Process.myUid()+" isolated="+a.uid+" host_read=OK dex="+a.dex);
            byte[] sample=sample();
            Scan synthetic=new Scan();
            synthetic.run(this,new ByteArrayInputStream(sample),sample.length,Sandbox.class);
            check(synthetic.engine==1 && synthetic.abis==1 && synthetic.dex==0);
            for(long size:new long[]{Index.MAX+1,-1}){
                try{new Scan().run(this,new ByteArrayInputStream(new byte[54]),size,Sandbox.class);throw new AssertionError();}
                catch(IOException e){check((size<0?Scan.BAD:Scan.LIMIT).equals(e.getMessage()));}
            }
            sample[0]=0;
            try{new Scan().run(this,new ByteArrayInputStream(sample),-1,Sandbox.class);throw new AssertionError();}
            catch(IOException e){check(Scan.BAD.equals(e.getMessage()));}
            Log.i("SlotProof","synthetic, oversize, bad header and malformed directory rejected as expected");
            for(boolean cancel:new boolean[]{true,false}){
                Scan job=new Scan();
                long start=SystemClock.elapsedRealtime();
                if(cancel)new Thread(()->{
                    try{job.connected.await();SystemClock.sleep(400);job.cancel();}
                    catch(InterruptedException e){throw new AssertionError(e);}
                }).start();
                try{job.run(this,new ByteArrayInputStream(sample()),-1,Probe.Slow.class);throw new AssertionError();}
                catch(DeadObjectException | OperationCanceledException expected){
                    long elapsed=SystemClock.elapsedRealtime()-start;
                    Log.i("SlotProof","cancel="+cancel+" ms="+elapsed);
                    check(cancel ? elapsed<9000 : elapsed>=9500 && elapsed<19000);
                }
            }
            Scan retry=new Scan();
            retry.run(this,new ByteArrayInputStream(sample()),-1,Sandbox.class);
            check(retry.engine==1);
            for(String name:getCacheDir().list())check(!name.startsWith("scan-"));
            Log.i("SlotProof","retry and cleanup OK");
        }finally{canary.delete();}
    }
}
