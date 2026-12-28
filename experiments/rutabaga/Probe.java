package org.modkit.rutatest;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Probe extends Activity {
    private static final String TAG = "RutaDRM";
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
        for (String name : new String[]{"Image","init.cpio"}) {
            try (InputStream in = getAssets().open(name)) {
                Files.copy(in,new File(dir,name).toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
        }
        String lib = getApplicationInfo().nativeLibraryDir;
        ProcessBuilder pb = new ProcessBuilder(lib+"/libvm.so","-M","virt","-cpu","cortex-a53",
            "-m","256M","-accel","tcg,split-wx=on","-nodefaults","-display","none",
            "-serial","stdio","-monitor","none","-nic","none","-no-reboot",
            "-device","virtio-gpu-rutabaga-pci,x-gfxstream-gles=on,wsi=surfaceless,hostmem=64M",
            "-kernel","Image","-initrd","init.cpio","-append","console=ttyAMA0 loglevel=7 panic=-1");
        pb.environment().put("LD_LIBRARY_PATH",lib);
        long start = android.os.SystemClock.elapsedRealtime();
        Process vm = pb.directory(dir).redirectErrorStream(true).start();
        try {
            AtomicBoolean ok = new AtomicBoolean();
            Thread reader = new Thread(() -> {
                try (BufferedReader in = new BufferedReader(new InputStreamReader(vm.getInputStream()))) {
                    String line;
                    while ((line=in.readLine())!=null) {
                        Log.i(TAG,line);
                        if (line.equals("DRM PASS")) ok.set(true);
                    }
                } catch (IOException e) { Log.e(TAG,"reader",e); }
            });
            reader.start();
            if (!vm.waitFor(65,TimeUnit.SECONDS)) throw new IOException("timeout");
            reader.join(3000);
            Log.i(TAG,"exit="+vm.exitValue()+" ms="+(android.os.SystemClock.elapsedRealtime()-start));
            Log.i(TAG,vm.exitValue()==0 && ok.get() ? "PASS" : "FAIL");
        } finally { if (vm.isAlive()) vm.destroyForcibly(); }
    }
}
