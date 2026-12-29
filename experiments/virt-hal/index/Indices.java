package dev.modkit.indexprobe;

import android.content.Context;
import android.security.keystore.*;
import android.system.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileLock;
import java.security.*;
import java.util.*;
import javax.crypto.*;

// Only the trusted host may call this class. No guest RPC or Android export.
final class Indices {
    private static final String PREFIX = "virt.bsp1.vm0.indices.v1.";
    private static final int COUNT = 32, BODY = 8 + COUNT * 8;
    private final File dir, record;
    private final KeyStore keys;
    Indices(Context context) throws Exception {
        dir = context.getNoBackupFilesDir();
        record = new File(dir,"indices");
        keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
    }

    private long latest() throws Exception {
        long high = 0;
        for (String name : Collections.list(keys.aliases())) {
            if (name.startsWith(PREFIX)) {
                long epoch = Long.parseLong(name.substring(PREFIX.length()));
                if (epoch <= 0) throw new SecurityException("alias");
                high = Math.max(high,epoch);
            }
        }
        return high;
    }

    private byte[] tag(long epoch,byte[] data) throws Exception {
        Key key = keys.getKey(PREFIX + epoch,null);
        if (key == null || key.getEncoded()!=null) throw new SecurityException("key");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(key);
        mac.update(data,0,BODY);
        return mac.doFinal();
    }

    // Empty key namespace is allowed only during explicit first provisioning.
    void provision() throws Exception { transact(true, -1, 0,true); }
    long read(int slot) throws Exception { return transact(false,slot,0,false); }
    void advance(int slot,long value) throws Exception { transact(false,slot,value,true); }

    private long transact(boolean fresh,int slot,long value,boolean write) throws Exception {
        if (!fresh && (slot<0 || slot>=COUNT)) throw new IllegalArgumentException("slot");
        synchronized (Indices.class) {
            try (RandomAccessFile lock = new RandomAccessFile(new File(dir,"lock"),"rw");
                 FileLock held = lock.getChannel().lock()) {
                long epoch = latest();
                ByteBuffer b = ByteBuffer.allocate(BODY+32);
                if (fresh) {
                    if (epoch!=0 || record.exists()) throw new SecurityException("already provisioned");
                } else {
                    if (epoch==0 || record.length()!=b.capacity()) throw new SecurityException("missing");
                    try (DataInputStream input = new DataInputStream(new FileInputStream(record))) {
                        input.readFully(b.array());
                    }
                    if (b.getLong(0)!=epoch || !MessageDigest.isEqual(tag(epoch,b.array()),
                            Arrays.copyOfRange(b.array(),BODY,BODY+32))) throw new SecurityException("authentication");
                    int offset = 8 + 8*slot;
                    long old = b.getLong(offset);
                    if (!write || old==value) return old;
                    if (Long.compareUnsigned(value,old)<0) throw new SecurityException("rollback");
                    b.putLong(offset,value);
                }
                long next = Math.addExact(epoch,1);
                KeyGenerator gen = KeyGenerator.getInstance("HmacSHA256","AndroidKeyStore");
                gen.init(new KeyGenParameterSpec.Builder(PREFIX+next,KeyProperties.PURPOSE_SIGN)
                        .setDigests(KeyProperties.DIGEST_SHA256).setKeySize(256).build());
                gen.generateKey();
                // Any failure after key creation but before publication blocks reads.
                b.putLong(0,next);
                b.position(BODY);
                b.put(tag(next,b.array()));
                File tmp = new File(dir,"pending");
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(b.array());
                    out.getFD().sync();
                }
                Os.rename(tmp.getPath(),record.getPath());
                FileDescriptor fd = Os.open(dir.getPath(),OsConstants.O_RDONLY|OsConstants.O_DIRECTORY,0);
                try { Os.fsync(fd); } finally { Os.close(fd); }
                if (epoch!=0) keys.deleteEntry(PREFIX+epoch);
                return value;
            }
        }
    }
}
