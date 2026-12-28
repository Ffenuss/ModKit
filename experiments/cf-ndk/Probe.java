package org.modkit.rutatest;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import java.io.*;
import java.util.concurrent.TimeUnit;

public final class Probe extends Activity {
    private static final String TAG="CFNative";
    public void onCreate(Bundle state) {
        super.onCreate(state);
        new Thread(() -> {
            try {
                File dir=new File(getApplicationInfo().nativeLibraryDir);
                Log.i(TAG,"uid="+android.os.Process.myUid()+" bundled="+dir.list().length);
                File log=new File(getCacheDir(),"help.txt");
                ProcessBuilder pb=new ProcessBuilder(new File(dir,"libsecureprobe.so").getPath(),"--help");
                pb.directory(getCacheDir()).redirectErrorStream(true).redirectOutput(log);
                pb.environment().clear();
                pb.environment().put("HOME",getCacheDir().getPath());
                Process proc=pb.start();
                if (!proc.waitFor(15,TimeUnit.SECONDS)) {
                    proc.destroyForcibly();
                    throw new IOException("timeout");
                }
                boolean lock=false,weaver=false;
                try (BufferedReader in=new BufferedReader(new FileReader(log))) {
                    String line;
                    int lines=0;
                    while ((line=in.readLine())!=null) {
                        if (++lines<=8) Log.i(TAG,line.substring(0,Math.min(250,line.length())));
                        lock|=line.contains("oemlock_fd_in");
                        weaver|=line.contains("weaver_fd_in");
                    }
                }
                Log.i(TAG,"exit="+proc.exitValue()+" lock="+lock+" weaver="+weaver);
                if (lock && weaver) Log.i(TAG,"HELP_OK");
            } catch (Exception e) { Log.e(TAG,"startup "+e.getClass().getName()+" "+e.getMessage()); }
            finally { Log.i(TAG,"END");runOnUiThread(this::finish); }
        }).start();
    }
}
