package dev.modkit.indexprobe;
import android.app.*;
import android.os.*;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.concurrent.TimeUnit;

public final class Probe extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    private String runBoot() throws Exception {
        android.content.Context ctx=getTargetContext();
        Indices ledger=new Indices(ctx);
        ledger.provision();
        ledger.advance(0,3);
        Path dir=ctx.getCacheDir().toPath();
        Path bios=dir.resolve("rom.bin"), raw=dir.resolve("good.raw"), log=dir.resolve("guest.log");
        for (Path path : new Path[]{bios}) {
            try (InputStream in=ctx.getAssets().open(path.getFileName().toString())) {
                Files.copy(in,path);
            }
        }
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(bios));
        if (!android.util.Base64.encodeToString(hash,2).equals(Pin.SHA)) throw new SecurityException("ROM");
        long start=SystemClock.elapsedRealtime();
        java.lang.Process p=new ProcessBuilder(ctx.getApplicationInfo().nativeLibraryDir+"/libvirtprobe.so",
            "-machine","virt,secure=on,virtualization=on,gic-version=2","-cpu","cortex-a57","-m","1024","-smp","1",
            "-nodefaults","-display","none","-monitor","none","-no-reboot",
            "-serial","file:"+log,"-serial","stdio","-bios",bios.toString(),
            "-drive","if=none,file="+raw+",format=raw,readonly=off,id=d","-device","virtio-blk-pci,drive=d","-device","virtio-rng-pci")
            .directory(dir.toFile()).redirectError(dir.resolve("error").toFile()).start();
        Thread timer=new Thread(() -> {
            try { if (!p.waitFor(145,TimeUnit.SECONDS)) p.destroyForcibly(); }
            catch (InterruptedException e) { p.destroyForcibly(); }
        });
        timer.start();
        try (DataInputStream in=new DataInputStream(p.getInputStream());
             DataOutputStream out=new DataOutputStream(p.getOutputStream())) {
            if (in.readUnsignedByte()!='S') throw new IOException("EL3");
            out.writeLong(ledger.read(0));
            out.flush();
            if (in.readUnsignedByte()!='V') throw new IOException("AVB");
            long avb=SystemClock.elapsedRealtime()-start;
            // No write opcode or permit issuance in this probe.
            out.writeByte('C');
            out.flush();
            long init=-1, second=-1;
            while (p.isAlive()) {
                if (Files.size(log)>2097152) throw new IOException("log bound");
                String trace=new String(Files.readAllBytes(log),"UTF-8");
                if (trace.contains("init first stage started") && trace.contains("CHANNEL CLOSED") &&
                        trace.contains("LIBAVB result=0 floor=3") && ledger.read(0)==3) {
                    if (init<0) init=SystemClock.elapsedRealtime()-start;
                    if (second<0 && trace.contains("init second stage started")) second=SystemClock.elapsedRealtime()-start;
                    if (trace.contains("Reboot ending")
                            || SystemClock.elapsedRealtime()-start>95000) break;
                }
                if (trace.contains("Kernel panic")) break;
                Thread.sleep(200);
            }
            if (init<0 || ledger.read(0)!=3) throw new IOException("no first-stage marker");
            return "FIRST_STAGE floor=3 avb_ms="+avb+" init_ms="+init+" second_ms="+second+" observed_ms="+(SystemClock.elapsedRealtime()-start);
        } finally {
            p.destroyForcibly();
            timer.join(2500);
        }
    }
    @Override public void onStart() {
        Bundle b=new Bundle();
        try {
            b.putString("proof",runBoot());
            finish(Activity.RESULT_OK,b);
        } catch (Throwable t) {
            b.putString("error",android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,b);
        }
    }
}
