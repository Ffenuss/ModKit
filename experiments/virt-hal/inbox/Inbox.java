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
    static final String INSTALLER="com.android.packageinstaller";
    public void onCreate(Bundle saved){
        super.onCreate(saved);
        new Thread(()->{
            try(RandomAccessFile port=new RandomAccessFile("/dev/vport0p2","rw")){
                port.write(0x30);
                java.util.List<android.app.ApplicationExitInfo> past=getSystemService(android.app.ActivityManager.class).getHistoricalProcessExitReasons(getPackageName(),0,1);
                if(!past.isEmpty())port.write(0x80+Math.min(31,past.get(0).getReason()));
            }catch(Exception unavailable){android.util.Log.w("Inbox","lifecycle marker unavailable");}
        }).start();
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(17);
        box.setPadding(24,48,24,48);
        info=new TextView(this);
        next=new Button(this);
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
        if(busy)return;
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
            }catch(Exception e){runOnUiThread(this::fail);}
        }).start();
    }
    void cleanup(){
        Share.current=null;
        new File(getCacheDir(),"pending.apk").delete();
        busy=false;
    }
    void fail(){cleanup();info.setText("Передача или проверка не удалась. Повторите попытку.");next.setEnabled(true);}
    protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==1)cleanup();
    }
    byte[] receive(int i)throws Exception{
        long start=SystemClock.elapsedRealtime();
        try(RandomAccessFile port=new RandomAccessFile("/dev/vport0p2","rw")){
            port.write(0x41+i);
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
