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
        Channel a = new Channel(db), b = new Channel(db);
        denied(a,b.permit,9,"permit");
        denied(a,a.permit,9,"closed");
        denied(b,b.permit,10,"permit");
        Channel c = new Channel(db);
        byte[] corrupt = c.permit.clone();
        corrupt[0] ^= 1;
        denied(c,corrupt,9,"permit");
        if (db.read(0)!=3) throw new AssertionError();
        Path dir = Files.createTempDirectory(ctx.getCacheDir().toPath(),"uart");
        Path bios = dir.resolve("rom.bin"), log = dir.resolve("normal");
        try (InputStream in = ctx.getAssets().open("rom.bin")) { Files.copy(in,bios); }
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(bios));
        if (!android.util.Base64.encodeToString(hash,2).equals(Pin.SHA)) throw new SecurityException("ROM");
        Channel session = new Channel(db);
        Process p = new ProcessBuilder(ctx.getApplicationInfo().nativeLibraryDir+"/libvirtprobe.so",
                "-machine","virt,secure=on","-cpu","cortex-a57","-m","128","-smp","1",
                "-nodefaults","-display","none","-monitor","none","-no-reboot",
                "-serial","file:"+log,"-serial","stdio","-bios",bios.toString())
                .directory(dir.toFile()).redirectError(dir.resolve("error").toFile()).start();
        Thread watchdog = new Thread(() -> {
            try { if (!p.waitFor(15,TimeUnit.SECONDS)) p.destroyForcibly(); }
            catch (InterruptedException e) { p.destroyForcibly(); }
        });
        watchdog.start();
        try (DataInputStream in = new DataInputStream(p.getInputStream());
             OutputStream out = p.getOutputStream()) {
            if (in.readUnsignedByte()!='S') throw new IOException("EL3");
            out.write(session.permit);
            out.flush();
            byte[] response = new byte[32];
            in.readFully(response);
            session.consume(response,in.readUnsignedByte());
            denied(session,response,9,"closed");
            out.write('C');
            out.flush();
            for (int i=0; i<100 && Files.size(log)<3; i++) Thread.sleep(30);
            String trace = new String(Files.readAllBytes(log),"US-ASCII");
            if (!trace.matches("ND[01]")) throw new IOException("EL1 trace="+trace);
            Thread.sleep(250);
            if (!p.isAlive() || in.available()!=0 || db.read(0)!=9) throw new IOException("secure UART");
            return "EL3_COMMIT_CLOSED_EL1_"+trace+"_NO_SECURE_BYTE";
        } catch (Exception e) {
            throw new IOException(new String(Files.readAllBytes(dir.resolve("error"))),e);
        } finally {
            p.destroyForcibly();
            watchdog.join(2000);
        }
    }
}
