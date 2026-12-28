package dev.modkit.slots.control;

import android.content.*;
import android.os.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.concurrent.*;

final class Scan implements ServiceConnection {
    static final String BAD="Повреждённый или неподдерживаемый APK";
    static final String LIMIT="Размер превышает 512 МиБ";
    final CancellationSignal signal=new CancellationSignal();
    final CountDownLatch connected=new CountDownLatch(1);
    volatile IBinder remote;
    volatile InputStream source;
    int uid,count,dex,engine,abis,resources;
    long size,versionCode;
    String packageName,versionName;
    private static String field(Parcel p,int size)throws IOException{
        byte[] data=new byte[size];
        p.readByteArray(data);
        int n=0;
        while(n<size && data[n]!=0)n++;
        for(int j=n;j<size;j++)if(data[j]!=0)throw new IOException(BAD);
        return new String(data,0,n,java.nio.charset.StandardCharsets.US_ASCII);
    }
    void decode(Parcel reply)throws IOException{
        if(reply.dataSize()!=360 || reply.hasFileDescriptors())throw new IOException(BAD);
        uid=reply.readInt();count=reply.readInt();dex=reply.readInt();
        engine=reply.readInt();abis=reply.readInt();resources=reply.readInt();
        if(uid<=0 || uid==android.os.Process.myUid() || count<1 || count>30000 ||
            dex<0 || dex>count || !Packaging.valid(engine) || abis<0 || abis>31 ||
            resources<0 || resources>7)throw new IOException(BAD);
        versionCode=reply.readLong();
        packageName=field(reply,256);
        versionName=field(reply,64);
        if(reply.dataAvail()!=0 || versionCode<0 || packageName.length()>255 ||
           !packageName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*") ||
           !versionName.matches("[A-Za-z0-9._+ ?-]{1,64}"))throw new IOException(BAD);
    }
    String hash;
    public void onServiceConnected(ComponentName n,IBinder b){remote=b;connected.countDown();}
    public void onServiceDisconnected(ComponentName n){connected.countDown();}
    public void onNullBinding(ComponentName n){connected.countDown();}
    public void onBindingDied(ComponentName n){connected.countDown();}
    private void stop(){
        IBinder b=remote;
        if(b==null)return;
        Parcel p=Parcel.obtain();
        try{ b.transact(Sandbox.STOP,p,null,IBinder.FLAG_ONEWAY); }
        catch(RemoteException ignored){} finally{p.recycle();}
    }
    void cancel(){
        connected.countDown();
        stop();
        signal.cancel();
        InputStream in=source;
        if(in!=null)try{in.close();}catch(IOException ignored){}
    }
    // Background thread only. Copy bytes, never parse them in the caller.
    void run(Context c, InputStream in,long length,Class<? extends Sandbox> service) throws Exception {
        if(length>Index.MAX)throw new IOException(LIMIT);
        signal.throwIfCanceled();
        source=in;
        File file=File.createTempFile("scan-",".bin",c.getCacheDir());
        try(FileOutputStream writer=new FileOutputStream(file);
            ParcelFileDescriptor ro=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)){
            if(!file.delete()) throw new IOException();
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            byte[] block=new byte[65536];
            while(true){
                signal.throwIfCanceled();
                int n=in.read(block);
                if(n<0) break;
                if(n==0) throw new IOException(BAD);
                if((size+=n)>Index.MAX)throw new IOException(LIMIT);
                digest.update(block,0,n);
                writer.write(block,0,n);
            }
            writer.close();
            if(length>=0 && size!=length)throw new IOException(BAD);
            hash=Archive.hex(digest.digest());
            signal.throwIfCanceled();
            if(!c.bindIsolatedService(new Intent(c,service),Context.BIND_AUTO_CREATE,
                "scan"+UUID.randomUUID().toString().replace("-",""),c.getMainExecutor(),this))
                throw new IOException();
            Parcel input=Parcel.obtain(),reply=Parcel.obtain();
            try{
                if(!connected.await(8,TimeUnit.SECONDS) || remote==null)throw new IOException();
                signal.throwIfCanceled();
                input.writeFileDescriptor(ro.getFileDescriptor());
                if(!remote.transact(Sandbox.SCAN,input,reply,0))throw new IOException();
                signal.throwIfCanceled();
                decode(reply);
            }finally{
                input.recycle();reply.recycle();stop();c.unbindService(this);
            }
        }finally{source=null;file.delete();}
    }
}
