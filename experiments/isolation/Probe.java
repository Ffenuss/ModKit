package dev.modkit.slots.control;

import android.os.*;
import android.system.*;
import java.io.*;

// CI only. This probe never receives a filename or contents from the host.
public class Probe extends Sandbox {
    @Override void before(FileDescriptor fd) throws Exception {
        File path=new File(getApplicationInfo().dataDir,"files/deny-canary");
        String denial;
        LogPath.record(path);
        try{
            FileDescriptor unexpected=Os.open(path.toString(),OsConstants.O_RDONLY,0);
            Os.close(unexpected);
            throw new SecurityException("canary readable");
        }catch(ErrnoException e){
            if(e.errno==OsConstants.EACCES)denial="EACCES";
            else if(e.errno==OsConstants.ENOENT)denial="ENOENT";
            else throw e;
        }
        try{
            Os.write(fd,new byte[]{1},0,1);
            throw new SecurityException("writable descriptor");
        }catch(ErrnoException e){
            if(e.errno!=OsConstants.EBADF)throw e;
        }
        android.util.Log.i("SlotProof","UID="+android.os.Process.myUid()+" private="+denial+" fd=EBADF");
    }
    public static final class Crash extends Sandbox {
        @Override void before(FileDescriptor fd){android.os.Process.killProcess(android.os.Process.myPid());}
    }
    public static final class Slow extends Sandbox {
        @Override void before(FileDescriptor fd){ SystemClock.sleep(20000); }
    }
}

final class LogPath {
    static void record(File path) throws Exception {
        android.util.Log.i("SlotProof","canary-path-digest="+Archive.hex(
            java.security.MessageDigest.getInstance("SHA-256").digest(path.getAbsolutePath().getBytes("UTF-8"))));
    }
}
