package dev.modkit.indexprobe;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

// Test only. No socket, Binder, or guest-supplied launch options.
final class Channel {
    private final Indices db;
    private final byte[] permit = new byte[32];
    private boolean closed;
    private Channel(Indices db) {
        this.db = db;
        new SecureRandom().nextBytes(permit);
    }
    private synchronized void consume(byte[] response,int value) throws Exception {
        if (closed) throw new SecurityException("closed");
        closed = true;
        if (!MessageDigest.isEqual(response,permit) || value != 9)
            throw new SecurityException("permit");
        db.advance(0,value);
    }
    private static void denied(Channel c,byte[] token,int value,String reason) throws Exception {
        try { c.consume(token,value); } catch (SecurityException e) {
            if (reason.equals(e.getMessage())) return;
            throw e;
        }
        throw new AssertionError("accepted");
    }
    static String run(Context ctx,Indices db) throws Exception {
        trial(ctx,db,"bad",'3',3);
        trial(ctx,db,"wrong",'5',3);
        trial(ctx,db,"old",'4',3);
        trial(ctx,db,"failed",'F',3);
        trial(ctx,db,"good",'P',3);
        return "BAD3_WRONG5_OLD4_FAIL78_PASS91_COMMIT9";
    }
    static void trial(Context ctx,Indices db,String name,int expected,long floor) throws Exception {
        Channel a = new Channel(db), b = new Channel(db);
        denied(a,b.permit,9,"permit");
        denied(a,a.permit,9,"closed");
        denied(b,b.permit,10,"permit");
        Channel c = new Channel(db);
        byte[] corrupt = c.permit.clone();
        corrupt[0] ^= 1;
        denied(c,corrupt,9,"permit");
        if (db.read(0)!=floor) throw new AssertionError();
        Path dir = Files.createTempDirectory(ctx.getCacheDir().toPath(),"uart");
        Path bios = dir.resolve("rom.bin"), log = dir.resolve("normal");
        try (InputStream in = ctx.getAssets().open("rom.bin")) { Files.copy(in,bios); }
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(bios));
        if (!android.util.Base64.encodeToString(hash,2).equals(Pin.SHA)) throw new SecurityException("ROM");
        Path raw = dir.resolve("disk.raw");
        try (InputStream in = ctx.getAssets().open(name+".raw")) { Files.copy(in,raw); }
        Channel session = new Channel(db);
        Process p = new ProcessBuilder(ctx.getApplicationInfo().nativeLibraryDir+"/libvirtprobe.so",
                "-machine","virt,secure=on","-cpu","cortex-a57","-m","512","-smp","1",
                "-nodefaults","-display","none","-monitor","none","-no-reboot",
                "-serial","file:"+log,"-serial","stdio","-bios",bios.toString(),
                "-drive","if=none,file="+raw+",format=raw,readonly=on,id=d","-device","virtio-blk-pci,drive=d")
                .directory(dir.toFile()).redirectError(dir.resolve("error").toFile()).start();
        Thread watchdog = new Thread(() -> {
            try { if (!p.waitFor(15,TimeUnit.SECONDS)) p.destroyForcibly(); }
            catch (InterruptedException e) { p.destroyForcibly(); }
        });
        watchdog.start();
        try (DataInputStream in = new DataInputStream(p.getInputStream());
             OutputStream out = p.getOutputStream()) {
            if (in.readUnsignedByte()!='S') throw new IOException("EL3");
            new DataOutputStream(out).writeLong(db.read(0));
            out.flush();
            int status = in.readUnsignedByte();
            android.util.Log.i("HostGate",name+" status="+(char)status+" host="+db.read(0));
            if (status!=expected) throw new IOException("status="+status);
            if (status!='P') {
                if (db.read(0)!=floor) throw new IOException("unexpected advance");
                if (status=='F' && !new String(Files.readAllBytes(log)).contains("returned=78")) throw new IOException("payload");
                return;
            }
            out.write(session.permit);
            out.flush();
            byte[] response = new byte[32];
            in.readFully(response);
            session.consume(response,in.readUnsignedByte());
            denied(session,response,9,"closed");
            out.write('C');
            out.flush();
            for (int i=0;i<100&&!new String(Files.readAllBytes(log)).contains("LEDGER acknowledged");i++) Thread.sleep(25);
            String trace = new String(Files.readAllBytes(log),"US-ASCII");
            if (!trace.contains("returned=91") || !trace.contains("LEDGER acknowledged") || db.read(0)!=9)
                throw new IOException("commit");
        } catch (Exception e) {
            throw new IOException(new String(Files.readAllBytes(dir.resolve("error")))+new String(Files.readAllBytes(log)),e);
        } finally {
            p.destroyForcibly();
            watchdog.join(2000);
        }
    }
}
