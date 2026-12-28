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
        final long start = android.os.SystemClock.elapsedRealtime();
        Guest(String label, File image) throws Exception {
            this(label, image, null, null);
        }
        Guest(String label, File image, File init, File disk) throws Exception {
            id = label;
            String exe = getApplicationInfo().nativeLibraryDir + "/libqemu.so";
            ProcessBuilder builder = new ProcessBuilder(exe, "-M", "virt", "-cpu", "cortex-a53",
                "-m", "128M", "-accel", "tcg,split-wx=on", "-nodefaults",
                "-display", "none", "-monitor", "none", "-serial", "stdio",
                "-nic", "none", "-kernel", image.getAbsolutePath())
                .directory(getFilesDir());
            if (disk != null) java.util.Collections.addAll(builder.command(),
                "-initrd", init.getAbsolutePath(), "-append", "console=ttyAMA0 loglevel=4 panic=-1",
                "-drive", "if=none,id=data,format=raw,file=" + disk.getAbsolutePath(),
                "-device", "virtio-blk-device,drive=data");
            p = builder.start();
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
        void linux(String cmd, String expected) throws Exception {
            p.getOutputStream().write(cmd.getBytes("US-ASCII"));
            p.getOutputStream().flush();
            long end = android.os.SystemClock.elapsedRealtime() + 35000;
            StringBuilder line = new StringBuilder();
            InputStream in = p.getInputStream();
            while (!stopped && p.isAlive() && android.os.SystemClock.elapsedRealtime() < end) {
                if (in.available() == 0) { Thread.sleep(10); continue; }
                int c = in.read();
                if (c == 13) continue;
                if (c != 10 && line.length() < 512) { line.append((char)c); continue; }
                String s = line.toString();
                line.setLength(0);
                Log.i(TAG, id+" "+cmd+" -> "+s+" msSinceStart="+(android.os.SystemClock.elapsedRealtime()-start));
                if (s.startsWith("READY ") || s.startsWith("STATE ")) {
                    if (cmd.isEmpty() ? s.startsWith(expected) : s.equals(expected)) return;
                    throw new IOException("unexpected Linux response");
                }
            }
            throw new IOException(id+" Linux stopped or timeout "+line);
        }
        public void close() {
            p.destroyForcibly();
            try { p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }

    File asset(File dir, String name) throws IOException {
        File copy = new File(dir,name);
        try (InputStream in = getAssets().open(name); OutputStream out = new FileOutputStream(copy)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf,0,n);
        }
        return copy;
    }

    void linuxProbe() throws Exception {
        File dir = java.nio.file.Files.createTempDirectory(getCacheDir().toPath(),"boot").toFile();
        try {
            File image = asset(dir,"Image"), init = asset(dir,"init.cpio");
            File da = new File(dir,"A.raw"), db = new File(dir,"B.raw");
            for (File file : new File[]{da,db}) {
                try (RandomAccessFile raw = new RandomAccessFile(file,"rw")) { raw.setLength(1048576); }
                Log.i(TAG, file.getName()+" bytes="+file.length());
            }
            String ready = "READY Linux 6.12.19 aarch64 pid=1 ";
            for (int round=0; round<2; round++) {
                try (Guest a = new Guest("LinuxA"+round,image,init,da);
                     Guest b = new Guest("LinuxB"+round,image,init,db)) {
                    a.linux("",ready);
                    b.linux("",ready);
                    a.linux("?",round==0 ? "STATE 0 0" : "STATE 0 49");
                    b.linux("?",round==0 ? "STATE 0 0" : "STATE 0 16");
                    if (round==0) {
                        a.linux("7","STATE 7 49");
                        b.linux("4","STATE 4 16");
                        a.linux("?","STATE 7 49");
                        b.linux("?","STATE 4 16");
                    }
                }
                try (FileInputStream x = new FileInputStream(da); FileInputStream y = new FileInputStream(db)) {
                    if (x.read()!=49 || y.read()!=16) throw new IOException("raw disk mismatch");
                    Log.i(TAG,"host readback A=49 B=16 round="+round);
                }
            }
        } finally {
            File[] copies = dir.listFiles();
            if (copies != null) for (File file : copies) file.delete();
            dir.delete();
        }
    }

    // Only the disposable CI emulator provides these four verified SDK inputs.
    void androidBoot() throws Exception {
        File dir = new File(getFilesDir(), "aosp");
        if (!dir.isDirectory()) return;
        String exe = getApplicationInfo().nativeLibraryDir + "/libqemu.so";
        File metadata = File.createTempFile("metadata", ".raw",dir);
        try (InputStream src = new FileInputStream(new File(dir,"encryptionkey.img"));
             OutputStream dst = new FileOutputStream(metadata)) {
            byte[] block = new byte[65536];
            int n;
            while ((n=src.read(block))>0) dst.write(block,0,n);
        }
        long start = android.os.SystemClock.elapsedRealtime();
        File errors = File.createTempFile("ranchu-", ".log", dir);
        Process vm = new ProcessBuilder(exe, "-M","virt,gic-version=3","-cpu","max",
            "-m",new File(dir,"large").exists() ? "2048M" : "1024M","-accel","tcg,split-wx=on","-nodefaults","-display","none",
            "-monitor","none","-serial","stdio","-nic","none","-no-reboot",
            "-trace","enable=virtio_gpu_cmd_set_scanout","-trace","enable=virtio_gpu_cmd_res_flush",
            "-device","virtio-serial-pci,id=logs,addr=0x5",
            "-chardev","null,id=unused",
            "-device","virtconsole,bus=logs.0,nr=0,chardev=unused",
            "-chardev","file,id=errors,path="+errors.getName(),
            "-device","virtconsole,bus=logs.0,nr=1,chardev=errors",
            "-device","virtio-gpu-pci,addr=0x4,xres=720,yres=1280,max_outputs=1",
            "-kernel","kernel","-initrd","ramdisk.img",
            "-append","console=ttyAMA0 earlycon=pl011,0x09000000 loglevel=7 ignore_loglevel printk.devkmsg=on androidboot.hardware=ranchu androidboot.qemu=1 androidboot.logcat=*:E androidboot.console=ttyAMA0 androidboot.boot_devices=a003a00.virtio_mmio,a003c00.virtio_mmio,pci0000:00/0000:00:02.0 panic=0",
            "-drive","if=none,file=system.img,format=raw,readonly=on,id=sys",
            "-device","virtio-blk-device,bus=virtio-mmio-bus.29,drive=sys",
            "-drive","if=none,file=vendor.img,format=raw,readonly=on,id=vendor",
            "-device","virtio-blk-pci,addr=0x2,drive=vendor",
            "-drive","if=none,file="+metadata.getName()+",format=raw,id=meta",
            "-device","virtio-blk-device,bus=virtio-mmio-bus.30,drive=meta",
            "-drive","if=none,file=userdata.raw,format=raw,id=data",
            "-device","virtio-blk-device,bus=virtio-mmio-bus.31,drive=data")
            .directory(dir).redirectErrorStream(true).start();
        Log.i(TAG,"AOSP_START");
        try (BufferedReader br = new BufferedReader(new InputStreamReader(vm.getInputStream()))) {
            int lines = 0;
            long firstSf = -1;
            int launches = 0;
            long deadline = start + 300000;
            while (!stopped && android.os.SystemClock.elapsedRealtime() < deadline) {
                if (!br.ready()) {
                    if (!vm.isAlive()) break;
                    Thread.sleep(20);
                    continue;
                }
                String line = br.readLine();
                if (line == null) break;
                if (line.contains("started service 'surfaceflinger' has pid ")) {
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (firstSf < 0) {
                        firstSf = now;
                        deadline = Math.min(deadline, now + 95000);
                    }
                    Log.i(TAG, "SF_START index="+(++launches)+" bootMs="+(now-start));
                }
                if (line.contains("Service 'surfaceflinger' (pid") || line.contains("Service 'zygote' (pid"))
                    Log.i(TAG, "SF_EVENT "+line.substring(0, Math.min(240,line.length())));
                if (++lines <= 1400 || (lines <= 9000 && line.matches("(?i).*(vdc|vold|zygote|artd|dex2oat|keymint|keystore|reboot|fatal|fscrypt|panic|oom|out of memory|kill|lmk|signal|onrestart|netd|surfaceflinger|composer|gralloc|egl|hwc|mapper|allocator|renderengine|gpu|vulkan|drm|gfxstream|goldfish|libgles|display|debug:|composer|system.server|systemserver|boot_completed|watchdog|pressure|memcg|lowmemory|restart|crash|abort|tombstone|exited with status).*"))) Log.i("AospBoot", (android.os.SystemClock.elapsedRealtime()-start)+"ms "+line.substring(0,Math.min(480,line.length())));
            }
            long duration = firstSf < 0 ? 0 : android.os.SystemClock.elapsedRealtime()-firstSf;
            Log.i(TAG,"AOSP_END lines="+lines+" alive="+vm.isAlive()+" sfMs="+duration+" launches="+launches);
            if (duration < 90000 || !vm.isAlive()) throw new IOException("incomplete SurfaceFlinger observation");
        } finally {
            vm.destroyForcibly();
            vm.waitFor(3,java.util.concurrent.TimeUnit.SECONDS);
            metadata.delete();
            Log.i(TAG,"HVC1 bytes="+errors.length());
            try (BufferedReader in = new BufferedReader(new FileReader(errors))) {
                int emitted=0;
                java.util.HashSet<String> seen = new java.util.HashSet<>();
                for (String line; emitted<100 && (line=in.readLine())!=null;) {
                    if (!line.matches("(?i).*(abort message|surfaceflinger|renderengine|hwcomposer|libegl|gralloc|egl_emulation|gfxstream|goldfish_pipe|systemserver|composer3|openglrenderer|eglcontext|eglinit|vulkan).*")) continue;
                    if (line.matches("(?i).*(token|account|password|private key|secret|credential).*")) continue;
                    String msg=line.replaceFirst("^.*? [EF] +","");
                    if (seen.add(msg)) {
                        Log.i("GuestDisplay",msg.substring(0,Math.min(460,msg.length())));
                        emitted++;
                    }
                }
            } finally { errors.delete(); }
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
            linuxProbe();
            androidBoot();
            Log.i(TAG, "PASS");
        } catch (Exception e) { if (stopped) Log.i(TAG, "Activity closed, cancelled"); else Log.e(TAG, "FAIL", e); }
    }
}
