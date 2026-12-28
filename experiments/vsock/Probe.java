package org.modkit.vsock;
import android.app.Activity;
import android.util.Log;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
public final class Probe extends Activity {
    static final String TAG="LocalVsock";
    volatile boolean closed;
    @Override public void onDestroy(){ closed=true; super.onDestroy(); }
    @Override public void onCreate(android.os.Bundle b){
        super.onCreate(b);
        new Thread(()->{
            long start=android.os.SystemClock.elapsedRealtime();
            ExecutorService pool=Executors.newFixedThreadPool(2);
            try {
                Future<Boolean> a=pool.submit(()->test(3));
                Future<Boolean> b4=pool.submit(()->test(4));
                boolean ok=a.get() & b4.get();
                Log.i(TAG,(ok?"PASS":"FAIL")+" elapsedMs="+(android.os.SystemClock.elapsedRealtime()-start));
            } catch(Exception e){Log.e(TAG,"FAIL",e);}
            finally { pool.shutdownNow(); }
        }).start();
    }
    final class Run {
        final File dir;
        final String cid;
        final List<Process> children=new ArrayList<>();
        final List<Thread> readers=new ArrayList<>();
        volatile boolean passed;
        Run(int id)throws IOException{
            cid=String.valueOf(id);
            dir=Files.createTempDirectory(getCacheDir().toPath(),"v"+id).toFile();
        }
        Process start(String name,String... args)throws IOException {
            List<String> cmd=new ArrayList<>();
            cmd.add(getApplicationInfo().nativeLibraryDir+"/lib"+name+".so");
            Collections.addAll(cmd,args);
            Process p=new ProcessBuilder(cmd).directory(dir).redirectErrorStream(true).start();
            children.add(p);
            Thread reader=new Thread(()->{
                try(BufferedReader in=new BufferedReader(new InputStreamReader(p.getInputStream()))){
                    String line;
                    while((line=in.readLine())!=null){
                        if(name.equals("vm") && line.equals("GUEST_PASS "+cid))passed=true;
                        Log.i(TAG,cid+"/"+name+" "+line.substring(0,Math.min(300,line.length())));
                    }
                }catch(IOException ignored){}
            });
            reader.start(); readers.add(reader);
            return p;
        }
        void ready(Process p,String path)throws Exception {
            for(int i=0;i<300 && p.isAlive() && !closed;i++){
                if(new File(dir,path).exists())return;
                Thread.sleep(20);
            }
            throw new IOException("not ready "+path);
        }
        void cleanup() throws Exception {
            for(Process p:children)if(p.isAlive())p.destroyForcibly();
            for(Process p:children)if(!p.waitFor(3,TimeUnit.SECONDS))throw new IOException("child still running");
            for(Thread r:readers)r.join(1000);
            File[] files=dir.listFiles();
            if(files!=null)for(File f:files) Files.delete(f.toPath());
            Files.delete(dir.toPath());
            Log.i(TAG,"CLOSED "+cid);
        }
    }
    boolean test(int id)throws Exception {
        Run r=new Run(id);
        try{
            for(String file:new String[]{"Image","init.cpio"})
                try(InputStream in=getAssets().open(file)){Files.copy(in,new File(r.dir,file).toPath());}
            Process gfx=r.start("bridge",r.cid);
            r.ready(gfx,"host_4050");
            Process daemon=r.start("vsock","--guest-cid",r.cid,"--socket","control","--uds-path","host");
            r.ready(daemon,"control");
            Process vm=r.start("vm","-M","virt,memory-backend=ram","-cpu","cortex-a53",
                "-object","memory-backend-file,id=ram,size=128M,mem-path=memory,share=on",
                "-m","128M","-accel","tcg,split-wx=on","-display","none","-no-reboot","-nodefaults",
                "-monitor","none","-serial","stdio","-nic","none",
                "-global","virtio-mmio.force-legacy=false",
                "-chardev","socket,id=vs,path=control","-device","vhost-user-vsock-device,chardev=vs",
                "-kernel","Image","-initrd","init.cpio","-append","console=ttyAMA0 loglevel=4 panic=-1 -- "+r.cid);
            for(int n=0;n<500 && vm.isAlive() && !closed;n++)Thread.sleep(100);
            if(vm.isAlive() || vm.exitValue()!=0 || !gfx.waitFor(3,TimeUnit.SECONDS)||gfx.exitValue()!=0)return false;
            r.readers.get(2).join(2000);
            return r.passed;
        }finally{r.cleanup();}
    }
}
