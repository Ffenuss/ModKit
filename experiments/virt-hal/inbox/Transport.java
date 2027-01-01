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
        Gate.check(Pins.SIZE[slot]<=131072);
        try{
            Bundle b=new Bundle();
            b.putByteArray("apk",receive(slot));
            return b;
        }catch(Exception e){
            android.util.Log.w("Transport","rejected "+e.getClass().getSimpleName());
            throw new SecurityException("no verified frame");
        }
    }
    public String getType(Uri u){return null;}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    byte[] receive(int i)throws Exception{
        long start=SystemClock.elapsedRealtime();
        try(RandomAccessFile port=new RandomAccessFile("/dev/vport0p2","rw")){
            port.write(0x30);port.write(0x41+i);
            InputStream input=new InputStream(){
                public int read()throws IOException{
                    byte[] one=new byte[1];return read(one,0,1)<=0?-1:one[0]&255;
                }
                public int read(byte[] b,int off,int len)throws IOException{
                    try{
                        StructPollfd p=new StructPollfd();p.fd=port.getFD();p.events=(short)OsConstants.POLLIN;
                        int left=(int)(30000-(SystemClock.elapsedRealtime()-start));
                        if(left<=0||Os.poll(new StructPollfd[]{p},left)!=1)throw new IOException();
                        return port.read(b,off,len);
                    }catch(ErrnoException e){throw new IOException(e);}
                }
            };
            byte[] data=Gate.read(i,new DataInputStream(new BufferedInputStream(input)));
            android.util.Log.i("Inbox","bytes="+data.length+" ms="+(SystemClock.elapsedRealtime()-start));
            return data;
        }
    }
}
