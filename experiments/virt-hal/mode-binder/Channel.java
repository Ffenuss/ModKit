package dev.modkit.mode;
import android.app.*;
import android.content.*;
import android.os.*;
public final class Channel extends Service {
    static final Lease DISPLAY=new Lease();
    private final Endpoint endpoint=new Endpoint(this,DISPLAY);
    public IBinder onBind(Intent intent){return endpoint;}
    public boolean onUnbind(Intent intent){endpoint.reset();return false;}
    public void onDestroy(){endpoint.reset();super.onDestroy();}
}