package dev.modkit.inbox;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.system.*;
import android.widget.*;
import java.io.*;

public final class Inbox extends Activity {
    TextView info;
    Button next;
    int slot;
    boolean busy;
    volatile String phase="start";
    void phase(String value){
        phase=value;
        runOnUiThread(()->{if(busy)info.setText("Проверка · "+value);});
    }
    static final String INSTALLER="com.android.packageinstaller";
    public void onCreate(Bundle saved){
        super.onCreate(saved);
        android.util.Log.i("Inbox","onCreate");
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(17);
        box.setPadding(24,48,24,48);
        info=new TextView(this);
        next=new Button(this);
        info.setGravity(17);
        info.setTextSize(18);
        next.setAllCaps(false);
        next.setTextSize(18);
        next.setTextColor(0xffffffff);
        next.setBackgroundColor(0xff104080);
        next.setPadding(22,22,22,22);
        box.addView(info);box.addView(next);
        next.setOnClickListener(v->advance());
        setContentView(box);
    }
    void verify(PackageInfo p,int i)throws Exception{
        Gate.check(p!=null&&p.signingInfo!=null);
        Signature[] sig=p.signingInfo.getApkContentsSigners();
        Gate.check(sig!=null&&sig.length==1);
        Gate.identity(i,p.packageName,p.getLongVersionCode(),Gate.sha(sig[0].toByteArray()),sig.length);
    }
    boolean installed(int i)throws Exception{
        try{
            PackageInfo p=getPackageManager().getPackageInfo(Gate.IDS[i],PackageManager.GET_SIGNING_CERTIFICATES);
            verify(p,i);
            File apk=new File(p.applicationInfo.sourceDir);
            Gate.check(apk.length()==Pins.SIZE[i]);
            Gate.check(Gate.sha(java.nio.file.Files.readAllBytes(apk.toPath())).equals(Pins.SHA[i]));
            return true;
        }catch(PackageManager.NameNotFoundException absent){return false;}
    }
    protected void onResume(){
        super.onResume();
        refresh();
    }
    void refresh(){
        if(busy||isFinishing()||isDestroyed())return;
        try{
            slot=!installed(0)?0:!installed(1)?1:2;
            boolean allowed=getPackageManager().canRequestPackageInstalls();
            info.setText(slot<2?"Установка внутри Android · "+(slot+1)+" из 2\nТолько проверенные файлы «Волны». Подтвердите установку в Android.":
                allowed?"Оба приложения проверены. Отключите разрешение установки из этого источника.":"Оба приложения проверены. Разрешение установки отключено.");
            next.setText(slot<2?(slot==0?"Установить менеджер":"Установить игру"):allowed?"Отключить разрешение":"Открыть менеджер");
            next.setEnabled(true);
        }catch(Exception e){info.setText("Версия, подпись или файл не совпадает с комплектом.");next.setEnabled(false);}
    }
    void advance(){
        if(busy)return;
        if(slot==2){
            if(getPackageManager().canRequestPackageInstalls())
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));
            else startActivity(getPackageManager().getLaunchIntentForPackage(Gate.IDS[0]));
            return;
        }
        busy=true;next.setEnabled(false);info.setText("Получение и проверка APK…");
        int i=slot;
        new Thread(()->{
            File f=new File(getCacheDir(),"pending.apk");
            try{
                byte[] bytes=receive(i);
                try(FileOutputStream out=new FileOutputStream(f)){out.write(bytes);out.getFD().sync();}
                verify(getPackageManager().getPackageArchiveInfo(f.getPath(),PackageManager.GET_SIGNING_CERTIFICATES),i);
                String id=java.util.UUID.randomUUID().toString();
                Uri uri=Uri.parse("content://dev.modkit.inbox.one/"+id);
                Share.current=id;
                Intent view=new Intent(Intent.ACTION_VIEW).setPackage(INSTALLER)
                    .setDataAndType(uri,"application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra(Intent.EXTRA_RETURN_RESULT,true);
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed()){cleanup();return;}
                    try{startActivityForResult(view,1);}catch(Exception e){fail();}
                });
            }catch(Exception e){phase+="\n"+e.getClass().getSimpleName();runOnUiThread(this::fail);}
        }).start();
    }
    void cleanup(){
        Share.current=null;
        new File(getCacheDir(),"pending.apk").delete();
        busy=false;
    }
    void fail(){cleanup();info.setText("Передача или проверка не удалась. Повторите попытку.\n"+phase);next.setEnabled(true);}
    protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==1){
            cleanup();
            // Settings may briefly resume between the installer and package publication.
            int before=slot;
            android.util.Log.i("Inbox","installer result="+result);
            for(int delay:new int[]{2000,6000,15000})
                info.postDelayed(()->{if(hasWindowFocus()&&!busy&&slot==before)refresh();},delay);
        }
    }
    byte[] receive(int i)throws Exception{
        long start=SystemClock.elapsedRealtime();
        Uri uri=Uri.parse("content://dev.modkit.transport.pair");
        PackageManager pm=getPackageManager();
        ProviderInfo p=pm.resolveContentProvider(uri.getAuthority(),0);
        Gate.check(p!=null&&"dev.modkit.transport".equals(p.packageName));
        Gate.check(pm.checkSignatures(getPackageName(),p.packageName)==PackageManager.SIGNATURE_MATCH);
        phase("CONNECT");
        Bundle result;
        try(ContentProviderClient provider=getContentResolver().acquireUnstableContentProviderClient(uri)){
            Gate.check(provider!=null);
            phase("REQUEST");
            result=provider.call("fetch",String.valueOf(i),null);
        }
        Gate.check(result!=null);
        if(result.containsKey("error")){
            phase="PORT "+result.getInt("error");
            throw new IOException();
        }
        phase("VERIFY");
        ParcelFileDescriptor pipe=result.getParcelable("pipe",ParcelFileDescriptor.class);
        Gate.check(pipe!=null&&Pins.SIZE[i]>0&&Pins.SIZE[i]<=Gate.MAX);
        byte[] data;
        try(InputStream source=new ParcelFileDescriptor.AutoCloseInputStream(pipe)){
            data=source.readNBytes(Pins.SIZE[i]+1);
        }
        Gate.check(data!=null&&data.length==Pins.SIZE[i]&&Pins.SHA[i].equals(Gate.sha(data)));
        android.util.Log.i("Inbox","verified bytes="+data.length+" ms="+(SystemClock.elapsedRealtime()-start));
        return data;
    }
}
