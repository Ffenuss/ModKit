package org.modkit.rutatest;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Probe extends Activity {
    private static final String TAG = "CFBoot";
    public void onCreate(Bundle state) {
        super.onCreate(state);
        new Thread(() -> {
            try { runProbe(); }
            catch (Exception e) { Log.e(TAG,"FAIL",e); }
            finally { runOnUiThread(this::finish); }
        }).start();
    }

    private void runProbe() throws Exception {
        File dir = getCacheDir();
        for (String name : new String[]{"cf.bin"}) {
            try (InputStream in = getAssets().open(name)) {
                Files.copy(in,new File(dir,name).toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
        }
        String lib = getApplicationInfo().nativeLibraryDir;
        ProcessBuilder pb = new ProcessBuilder(lib+"/libvm.so","-M","virt,gic-version=3","-cpu","max",
            "-m","2048M","-accel","tcg,split-wx=on","-nodefaults","-display","none",
            "-serial","stdio","-monitor","none","-nic","none","-no-reboot",
            "-device","virtio-gpu-rutabaga-pci,x-gfxstream-gles=on,x-gfxstream-composer=on,wsi=surfaceless,hostmem=256M",
            "-device","virtio-serial-pci-non-transitional,id=logs",
            "-chardev","file,id=klog,path=hvc.log","-device","virtconsole,bus=logs.0,nr=0,chardev=klog",
            "-drive","if=none,id=os,format=raw,file=cf.raw",
            "-device","virtio-blk-pci-non-transitional,drive=os,bootindex=1",
            "-bios","cf.bin");
        pb.environment().put("LD_LIBRARY_PATH",lib);
        long start = android.os.SystemClock.elapsedRealtime();
        Process vm = pb.directory(dir).redirectErrorStream(true).start();
        try {
            Thread reader = new Thread(() -> {
                try (BufferedReader in = new BufferedReader(new InputStreamReader(vm.getInputStream()))) {
                    String line;
                    int count=0;
                    while ((line=in.readLine())!=null) {
                        if (++count<=450) Log.i(TAG,(android.os.SystemClock.elapsedRealtime()-start)+"ms "+line.substring(0,Math.min(360,line.length())));
                    }
                } catch (IOException e) { Log.w(TAG,"serial closed"); }
            });
            reader.start();
            boolean exited=vm.waitFor(90,TimeUnit.SECONDS);
            if (!exited) vm.destroyForcibly();
            reader.join(2000);
            Log.i(TAG,"END exited="+exited+" ms="+(android.os.SystemClock.elapsedRealtime()-start));
        } finally { if (vm.isAlive()) vm.destroyForcibly(); }
    }
}
