package dev.modkit.offline;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.lang.ref.WeakReference;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public final class Mode extends ContentProvider {
    private static WeakReference<Main> current=new WeakReference<>(null);
    private static final AtomicLong serial=new AtomicLong();
    static void focus(Main owner,boolean visible){
        if(visible)current=new WeakReference<>(owner);
        else if(current.get()==owner)current.clear();
    }
    public boolean onCreate(){return true;}
    @Override public Bundle call(String method,String challenge,Bundle extras){
        if(!java.util.Arrays.equals(getContext().getPackageManager().getPackagesForUid(Binder.getCallingUid()),new String[]{"dev.modkit.bridge"}) || !"read1".equals(method) || (extras!=null&&!extras.isEmpty()) ||
            challenge==null||!challenge.matches("[0-9a-f]{32}"))throw new SecurityException();
        FutureTask<String> read=new FutureTask<>(()->{
            Main a=current.get();
            if(a==null||!a.hasWindowFocus()||a.isFinishing()||a.isDestroyed()||
                !a.getWindow().getDecorView().isShown()||a.mode==null)return "unknown";
            return a.mode+":"+SystemClock.elapsedRealtime();
        });
        new Handler(Looper.getMainLooper()).post(read);
        String state="unknown";
        try{state=read.get(1500,TimeUnit.MILLISECONDS);}catch(Exception e){read.cancel(false);}
        Bundle result=new Bundle();
        result.putString("mode","V1:"+challenge+":"+serial.incrementAndGet()+":"+state);
        return result;
    }
    public String getType(Uri u){return null;}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new SecurityException();}
    public Uri insert(Uri u,ContentValues v){throw new SecurityException();}
    public int update(Uri u,ContentValues v,String w,String[] a){throw new SecurityException();}
    public int delete(Uri u,String w,String[] a){throw new SecurityException();}
}
