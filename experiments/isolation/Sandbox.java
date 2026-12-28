package dev.modkit.slots.control;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class Sandbox extends Service {
    static final int SCAN=IBinder.FIRST_CALL_TRANSACTION, STOP=SCAN+1;
    private final AtomicBoolean used=new AtomicBoolean();
    private void exit(){
        if(android.os.Process.myUid()!=getApplicationInfo().uid)
            android.os.Process.killProcess(android.os.Process.myPid());
    }
    void before(FileDescriptor fd) throws Exception {}
    private static void field(Parcel out,String value,int limit){
        byte[] ascii=value.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        if(ascii.length>limit)throw new IllegalArgumentException();
        out.writeByteArray(java.util.Arrays.copyOf(ascii,limit));
    }
    public IBinder onBind(Intent intent){
        return new Binder(){
            protected boolean onTransact(int code,Parcel input,Parcel out,int flags) throws RemoteException {
                if(code==STOP){exit();return true;}
                if(code!=SCAN) return super.onTransact(code,input,out,flags);
                int uid=android.os.Process.myUid();
                if(uid==getApplicationInfo().uid || !used.compareAndSet(false,true)) return false;
                new Thread(()->{SystemClock.sleep(10000);exit();},"scan-deadline").start();
                long token=Binder.clearCallingIdentity();
                try(ParcelFileDescriptor fd=input.readFileDescriptor()){
                    before(fd.getFileDescriptor());
                    Index index=new Index(fd.getFileDescriptor());
                    index.scan();
                    out.writeInt(uid);
                    out.writeInt(index.count);
                    out.writeInt(index.dex);
                    out.writeInt(index.engine);
                    out.writeInt(index.abis);
                    out.writeInt(index.resources);
                    out.writeLong(index.info.code);
                    field(out,index.info.pkg,256);
                    field(out,index.info.version,64);
                } catch(Exception bad){
                    out.setDataSize(0);out.setDataPosition(0);
                    out.writeInt(-1);
                }
                finally {Binder.restoreCallingIdentity(token);}
                return true;
            }
        };
    }
}
