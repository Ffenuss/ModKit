package dev.modkit.indexprobe;

import android.app.*;
import android.os.*;
import java.io.*;
import java.nio.file.*;

public final class Probe extends Instrumentation {
    private String phase;
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        phase = args.getString("phase");
        start();
    }
    interface Action { void run() throws Exception; }
    private static void reject(String why, Action op) throws Exception {
        try { op.run(); } catch (SecurityException e) {
            if (why.equals(e.getMessage())) return;
            throw e;
        }
        throw new AssertionError(why);
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Indices db = new Indices(getTargetContext());
            Path base = getTargetContext().getNoBackupFilesDir().toPath();
            Path data = base.resolve("indices"), old = base.resolve("previous");
            Path disk = getTargetContext().getFilesDir().toPath().resolve("guest.raw");
            if ("seed".equals(phase)) {
                reject("missing", () -> db.read(0));
                db.provision();
                db.advance(0,3);
                Files.copy(data,old);
                try (RandomAccessFile raw = new RandomAccessFile(disk.toFile(),"rw")) {
                    raw.setLength(1048576);
                    raw.writeLong(3);
                    raw.getFD().sync();
                }
                result.putString("proof","SEEDED_3");
            } else if ("advance".equals(phase)) {
                check(db.read(0)==3);
                result.putString("gate",Channel.run(getTargetContext(),db));
                db.advance(1,Long.MIN_VALUE);
                reject("rollback", () -> db.advance(1,Long.MAX_VALUE));
                try (RandomAccessFile raw = new RandomAccessFile(disk.toFile(),"rw")) {
                    raw.writeLong(9);
                    raw.getFD().sync();
                }
                result.putString("proof","COMMITTED_9");
            } else if ("restore".equals(phase)) {
                try (RandomAccessFile raw = new RandomAccessFile(disk.toFile(),"r")) {
                    long guest = raw.readLong();
                    check(guest==3 && db.read(0)==9 && db.read(1)==Long.MIN_VALUE && db.read(31)==0);
                    reject("rollback", () -> db.advance(0,guest));
                }
                Channel.trial(getTargetContext(),db,"prior",'4',9);
                result.putString("cold","PRIOR_8_REJECTED_AT_9");
                reject("already provisioned", db::provision);
                byte[] current = Files.readAllBytes(data);
                Files.copy(old,data,StandardCopyOption.REPLACE_EXISTING);
                reject("authentication", () -> db.read(0));
                byte[] bad = current.clone();
                bad[15] ^= 1;
                Files.write(data,bad);
                reject("authentication", () -> db.advance(0,10));
                Files.write(data,new byte[0]);
                reject("missing", () -> db.read(0));
                Files.write(data,current);
                check(db.read(0)==9);
                result.putString("proof","DISK_3_HOST_9_REJECT_DECREASE_REPLAY_TAMPER_TRUNCATE");
            } else throw new IllegalArgumentException();
            result.putInt("pid",android.os.Process.myPid());
            finish(Activity.RESULT_OK,result);
        } catch (Throwable e) {
            result.putString("failure",android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
