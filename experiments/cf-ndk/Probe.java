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
                File exe=new File(dir,"libsecureprobe.so");
                java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
                try (InputStream in=new FileInputStream(exe)) {
                    byte[] buf=new byte[32768];
                    int len;
                    while ((len=in.read(buf))>0) md.update(buf,0,len);
                }
                String hash=String.format("%064x",new java.math.BigInteger(1,md.digest()));
                Log.i(TAG,"host hash="+hash+" executable="+exe.canExecute()+" linuxInterpreter="+new File("/lib64/ld-linux-x86-64.so.2").exists());
                if (!exe.canExecute() || !hash.equals("304daf25148aa6dc2ca3208d5f789b7d77bcb9bfff1773bb96166f5777cd6471")) throw new IOException("integrity");
                Process control=new ProcessBuilder(new File(dir,"libndkcontrol.so").getPath()).directory(getCacheDir()).start();
                if (!control.waitFor(5,TimeUnit.SECONDS) || control.exitValue()!=0) throw new IOException("control");
                Log.i(TAG,"NDK_CONTROL_OK");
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
            } catch (Exception e) { Log.e(TAG,"startup "+e.getClass().getName()+" "+e.getMessage().replaceAll("/data/[^\\s\\\"]+", "[app]")); }
            finally { Log.i(TAG,"END");runOnUiThread(this::finish); }
        }).start();
    }
}
