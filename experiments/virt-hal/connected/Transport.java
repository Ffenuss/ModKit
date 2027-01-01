package dev.modkit.inbox;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.system.*;
import java.io.*;
public final class Transport extends ContentProvider {
    public boolean onCreate(){return true;}
    public synchronized Bundle call(String method,String arg,Bundle extras){
        PackageManager pm=getContext().getPackageManager();
        String caller=getCallingPackage();
        Gate.check("dev.modkit.inbox".equals(caller)&&pm.checkSignatures(Binder.getCallingUid(),android.os.Process.myUid())==PackageManager.SIGNATURE_MATCH);
        Gate.check("fetch".equals(method)&&("0".equals(arg)||"1".equals(arg))&&extras==null);
        int slot=Integer.parseInt(arg);
        Gate.check(Pins.SIZE[slot]>0 && Pins.SIZE[slot]<=Gate.MAX);
        try{
            Bundle b=new Bundle();
            byte[] frame=receive(slot);
            ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createReliablePipe();
            new Thread(()->{
                try(OutputStream sink=new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])){
                    sink.write(frame);
                }catch(IOException aborted){android.util.Log.w("Transport","consumer closed");}
                finally{java.util.Arrays.fill(frame,(byte)0);}
            },"verified-pair").start();
            b.putParcelable("pipe",pipe[0]);
            return b;
        }catch(Exception e){
            android.util.Log.w("Transport","rejected "+e.getClass().getSimpleName());
            Bundle failure=new Bundle();
            Throwable cause=e instanceof ErrnoException?e:e.getCause();
            int code=cause instanceof ErrnoException?((ErrnoException)cause).errno:e instanceof SecurityException?101:e instanceof EOFException?102:103;
            failure.putInt("error",code);
            return failure;
        }
    }
    public String getType(Uri u){return null;}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    byte[] receive(int i)throws Exception{
        long start=SystemClock.elapsedRealtime();
        FileDescriptor descriptor=Os.open("/dev/vport3p2",OsConstants.O_RDONLY|OsConstants.O_CLOEXEC|OsConstants.O_NOFOLLOW,0);
        try(FileInputStream inputPort=new FileInputStream(descriptor)){
            InputStream input=new InputStream(){
                public int read()throws IOException{
                    byte[] one=new byte[1];return read(one,0,1)<=0?-1:one[0]&255;
                }
                public int read(byte[] b,int off,int len)throws IOException{
                    try{
                        StructPollfd p=new StructPollfd();p.fd=descriptor;p.events=(short)OsConstants.POLLIN;
                        int left=(int)(30000-(SystemClock.elapsedRealtime()-start));
                        if(left<=0||Os.poll(new StructPollfd[]{p},left)!=1)throw new IOException();
                        return inputPort.read(b,off,len);
                    }catch(ErrnoException e){throw new IOException(e);}
                }
            };
            DataInputStream stream=new DataInputStream(new BufferedInputStream(input));
            byte[] manager=Gate.read(0,stream);
            byte[] game=Gate.read(1,stream);
            byte[] data=i==0?manager:game;
            android.util.Log.i("Inbox","bytes="+data.length+" ms="+(SystemClock.elapsedRealtime()-start));
            return data;
        }finally{Os.close(descriptor);}
    }
}
