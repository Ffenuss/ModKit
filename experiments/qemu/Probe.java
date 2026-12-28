package org.modkit.qemuprobe;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import java.io.*;

public final class Probe extends Activity {
    static final String TAG = "ModKitQemu";
    volatile boolean stopped;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        new Thread(this::runProbe).start();
    }

    @Override public void onDestroy() {
        stopped = true;
        super.onDestroy();
    }

    final class Guest implements AutoCloseable {
        final Process p;
        final String id;
        Guest(String label, File image) throws Exception {
            id = label;
            String exe = getApplicationInfo().nativeLibraryDir + "/libqemu.so";
            p = new ProcessBuilder(exe, "-M", "virt", "-cpu", "cortex-a53",
                "-m", "128M", "-accel", "tcg,split-wx=on", "-nodefaults",
                "-display", "none", "-monitor", "none", "-serial", "stdio",
                "-nic", "none", "-kernel", image.getAbsolutePath())
                .directory(getFilesDir()).start();
            new Thread(() -> {
                try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getErrorStream()))) {
                    String line;
                    while ((line = in.readLine()) != null) Log.w(TAG, id + " " + line);
                } catch (IOException ignored) {}
            }).start();
        }
        void check(String cmd, char expected) throws Exception {
            p.getOutputStream().write(cmd.getBytes("US-ASCII"));
            p.getOutputStream().flush();
            long end = android.os.SystemClock.elapsedRealtime() + 15000;
            while (p.getInputStream().available() == 0) {
                if (stopped || !p.isAlive() || android.os.SystemClock.elapsedRealtime() > end)
                    throw new IOException(id + " stopped, exited or timeout " + cmd);
                Thread.sleep(10);
            }
            int got = p.getInputStream().read();
            Log.i(TAG, id + " " + (cmd.isEmpty() ? "boot" : cmd) + " -> " + (char)got);
            if (got != expected) throw new IOException("unexpected byte " + got);
        }
        public void close() {
            p.destroyForcibly();
            try { p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }

    void runProbe() {
        try {
            Log.i(TAG, "app uid=" + android.os.Process.myUid());
            File image = File.createTempFile("guest", ".bin", getCacheDir());
            try {
                try (InputStream in = getAssets().open("guest.bin");
                     OutputStream out = new FileOutputStream(image)) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf,0,n);
                }
                try (Guest b = new Guest("B", image)) {
                    b.check("", 'R');
                    try (Guest a = new Guest("A", image)) {
                        a.check("", 'R');
                        a.check("S7", 'K');
                        b.check("S4", 'K');
                        b.check("G", '4');
                        a.check("G", '7');
                    }
                    try (Guest fresh = new Guest("A2", image)) {
                        fresh.check("", 'R');
                        fresh.check("G", '0');
                        b.check("G", '4');
                    }
                }
            } finally { image.delete(); }
            Log.i(TAG, "PASS");
        } catch (Exception e) { Log.e(TAG, "FAIL", e); }
    }
}
