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
    private byte[] ownXml() throws Exception {
        // Only the CI app's own signed manifest is used to generate test vectors.
        try(ZipFile z=new ZipFile(getApplicationInfo().sourceDir);
            InputStream in=z.getInputStream(z.getEntry("AndroidManifest.xml"))){
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            byte[] buf=new byte[4096];
            for(int n;(n=in.read(buf))>0;)b.write(buf,0,n);
            return b.toByteArray();
        }
    }
    private byte[] sample() throws Exception {return zip(ownXml());}
    private byte[] zip(byte[] xml) throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(out)){
            z.putNextEntry(new ZipEntry("AndroidManifest.xml"));
            z.write(xml);
            z.closeEntry();
            z.putNextEntry(new ZipEntry("lib/arm64-v8a/libunity.so"));
            z.closeEntry();
        }
        return out.toByteArray();
    }
    private void reject(String kind,byte[] bytes) throws Exception {
        try{
            new Scan().run(this,new ByteArrayInputStream(bytes),-1,Sandbox.class);
            throw new AssertionError("accepted "+kind);
        }catch(IOException bad){check(Scan.BAD.equals(bad.getMessage()));}
        Log.i("SlotProof","reject "+kind);
    }
    private void boundaries() throws Exception{
        byte[] data=sample();
        int end=data.length-22;
        java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int cd=b.getInt(end+16);
        b.putShort(end+8,(short)30001).putShort(end+10,(short)30001);
        reject("entry-count",data);
        b.putShort(end+8,(short)2).putShort(end+10,(short)2);
        int offset=b.getInt(cd+42);
        b.putInt(cd+42,-1);
        reject("unsigned-offset",data);
        b.putInt(cd+42,offset);
        b.putInt(cd+24,-1);
        reject("entry-size",data);
        b.putInt(cd+24,8);
        reject("inflate-past-declared-size",data);
        reject("manifest-over-limit",zip(new byte[2097153]));
        reject("empty-axml",zip(new byte[]{3,0,8,0,8,0,0,0}));
        byte[] xml=ownXml();
        java.nio.ByteBuffer x=java.nio.ByteBuffer.wrap(xml).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        x.putInt(16,Integer.MAX_VALUE);
        reject("pool-count",zip(xml));
        xml=ownXml();
        java.nio.ByteBuffer.wrap(xml).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(12,-1);
        reject("chunk-length",zip(xml));
        for(int size:new int[]{0,24,356,364,65536}){
            Parcel p=Parcel.obtain();
            try{
                p.setDataSize(size);p.setDataPosition(0);
                new Scan().decode(p);
                throw new AssertionError("IPC size "+size);
            }catch(IOException expected){}finally{p.recycle();}
        }
        Log.i("SlotProof","invalid IPC lengths rejected");
        try{
            new Scan().run(this,new ByteArrayInputStream(sample()),-1,Probe.Crash.class);
            throw new AssertionError("expected binder death");
        }catch(DeadObjectException expected){Log.i("SlotProof","Binder death detected");}
    }
    private void scenario(String title,int expected,String... paths)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(out)){
            z.putNextEntry(new ZipEntry("AndroidManifest.xml"));
            z.write(ownXml());z.closeEntry();
            for(String path:paths){
                z.putNextEntry(new ZipEntry(path));
                byte[] header=new byte[112];
                if(path.endsWith(".so") && !title.equals("dummy")){
                    header[0]=127;header[1]='E';header[2]='L';header[3]='F';header[4]=2;
                    header[5]=1;header[6]=1;header[16]=3;
                    header[18]=(byte)(path.startsWith("lib/x86_64/") || title.equals("wrong-abi") ? 62:183);
                }
                z.write(header);z.closeEntry();
            }
        }
        Scan r=new Scan();
        r.run(this,new ByteArrayInputStream(out.toByteArray()),out.size(),Sandbox.class);
        Log.i("SlotProof","packaging "+title+"="+r.engine);
        check(r.engine==expected && Packaging.report(r.engine).length()>10 && r.uid!=android.os.Process.myUid());
    }
    private void packaging()throws Exception{
        String l="lib/arm64-v8a/",u=l+"libunity.so",il=l+"libil2cpp.so",mono=l+"libmonobdwgc-2.0.so";
        String m="assets/bin/Data/Managed/",meta=m+"Metadata/global-metadata.dat",dll=m+"Assembly-CSharp.dll";
        String godot=l+"libgodot_android.so",project="assets/project.binary";
        scenario("il2cpp",Packaging.IL,u,il,meta);
        scenario("mono",Packaging.MONO,u,mono,dll);
        scenario("unreal",Packaging.UNREAL,l+"libUnreal.so","assets/main.obb.png");
        scenario("godot",Packaging.GODOT,godot,project);
        scenario("cocos",Packaging.COCOS,l+"libcocos.so","assets/main.js","assets/src/settings.json");
        scenario("flutter",Packaging.FLUTTER,l+"libflutter.so",l+"libapp.so","assets/flutter_assets/AssetManifest.bin");
        scenario("cordova",Packaging.CORDOVA,"assets/www/index.html","assets/www/cordova.js","assets/www/cordova_plugins.js");
        scenario("react",Packaging.RN,l+"libreactnative.so","assets/index.android.bundle");
        scenario("android-shape",Packaging.ANDROID,"classes.dex","resources.arsc");
        scenario("cross-abi",Packaging.PARTIAL,u,"lib/x86_64/libil2cpp.so",meta);
        scenario("wrong-abi",Packaging.INVALID,u,il,meta);
        scenario("dummy",Packaging.INVALID,u,il,meta);
        scenario("nested",Packaging.UNKNOWN,"assets/icons/libunity.so","lib/arm64-v8a/sub/libil2cpp.so");
        scenario("single",Packaging.PARTIAL,u);
        scenario("dual-backend",Packaging.IL|Packaging.MONO,u,il,mono,meta,dll);
        scenario("mixed",Packaging.GODOT|Packaging.IL,godot,project,u,il,meta);
        check(!Packaging.valid(-1) && !Packaging.valid(259) && !Packaging.valid(65535));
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
            check(a.versionCode==1 && "1.0".equals(a.versionName) && getPackageName().equals(a.packageName));
            Log.i("SlotProof","AXML "+a.packageName+" "+a.versionName+" "+a.versionCode);
            check(a.dex==1 && a.uid!=android.os.Process.myUid());
            try(FileInputStream in=new FileInputStream(canary)){check(in.read()==42);}
            Log.i("SlotProof","host="+android.os.Process.myUid()+" isolated="+a.uid+" host_read=OK dex="+a.dex);
            byte[] sample=sample();
            Scan synthetic=new Scan();
            synthetic.run(this,new ByteArrayInputStream(sample),sample.length,Sandbox.class);
            check(synthetic.engine==Packaging.INVALID && synthetic.abis==0 && synthetic.dex==0);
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
            boundaries();
            packaging();
            for(int i=0;i<6;i++){
            Scan retry=new Scan();
            retry.run(this,new ByteArrayInputStream(sample()),-1,Sandbox.class);
            check(retry.engine==Packaging.INVALID);
            }
            int inspected=0;
            for(String name:new File("/proc/self/fd").list()){
                String link;
                try{link=android.system.Os.readlink("/proc/self/fd/"+name);}
                catch(android.system.ErrnoException gone){if(gone.errno==android.system.OsConstants.ENOENT)continue;throw gone;}
                check(!link.contains("/scan-"));
                inspected++;
            }
            check(inspected>0);
            Log.i("SlotProof","6 retries, open scan snapshots=0, FDs inspected="+inspected);
            for(String name:getCacheDir().list())check(!name.startsWith("scan-"));
            Log.i("SlotProof","retry and cleanup OK");
        }finally{canary.delete();}
    }
}
