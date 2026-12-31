package dev.modkit.waveshost;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.*;
import android.os.Bundle;
import android.widget.*;
import java.io.*;
import java.security.*;
import java.nio.file.*;
import java.util.concurrent.*;

public final class Intake extends Activity {
    static final String[] IDS={"dev.modkit.waveskit.control","dev.modkit.waveskit.game"};
    static final String[] HASH=Media.SHA;
    static final String CERT="1c66da6be4b40cfa94f56134c514a4f97bd8c6be8a6d84b4877e60846448ca45";
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    TextView report;
    Button choose,media,boot,system;
    public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER);
        box.setPadding(40,80,40,80);
        report=new TextView(this);choose=new Button(this);
        choose.setText("Добавить приложение");
        choose.setOnClickListener(v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1));
        media=new Button(this);
        media.setText("Подготовить диск установки");
        media.setOnClickListener(v->{
            media.setEnabled(false);
            worker.execute(()->{
                String result;
                try{
                    Media.build(new File(getNoBackupFilesDir(),"waves.img"),file(0),file(1));
                    result="Диск проверен. В гостевой системе нужно подтвердить установку каждого APK.";
                }catch(Exception e){result="Проверьте, что выбраны оба исходных APK.";}
                String message=result;
                runOnUiThread(()->{media.setEnabled(true);show(message);});
            });
        });
        system=new Button(this);system.setText("Выбрать образ Android");
        system.setOnClickListener(v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),2));
        box.addView(report);box.addView(system);box.addView(choose);box.addView(media);boot=new Button(this);boot.setText("Запустить Android");
        boot.setOnClickListener(v->{
            if(!new File(getNoBackupFilesDir(),"waves.img").isFile()){show("Сначала подготовьте диск установки.");return;}
            startActivity(new Intent(this,Machine.class));
        });
        box.addView(boot);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(box);setContentView(scroll);
        show("");
    }
    File file(int i){return new File(getNoBackupFilesDir(),IDS[i]+".apk");}
    void show(String msg){
        boolean pair=file(0).isFile()&&file(1).isFile();
        boolean prepared=pair&&new File(getNoBackupFilesDir(),"waves.img").length()==16777216;
        boolean ready=new File(getNoBackupFilesDir(),"user.raw").exists()||image().length()==Pin.PACKED_BYTES;
        String next=!pair?(!file(0).exists()&&!file(1).exists()?"Добавьте игру «Волны» или её менеджер из комплекта.":file(0).exists()?"Теперь выберите Waves-2.0.apk":"Теперь выберите ModKit-Waves-1.0.apk"):
            !prepared?"Подготовьте оба приложения для установки внутри Android.":
            !ready?"Выберите Waves-System.gz из того же комплекта.":"Запустите гостевой Android. Первый запуск займёт несколько минут.";
        report.setText(next+"\n"+msg+"\nМенеджер 1.0 "+(file(0).exists()?"сохранён":"ожидается")+
            "\nВолны 2.0 "+(file(1).exists()?"сохранены":"ожидаются"));
        system.setVisibility(prepared&&!ready?0:8);
        choose.setVisibility(pair?8:0);
        media.setVisibility(pair&&!prepared?0:8);
        boot.setVisibility(prepared&&ready?0:8);
        choose.setEnabled(true);
    }
    static String hex(byte[] bytes){
        StringBuilder out=new StringBuilder();
        for(byte value:bytes)out.append(String.format("%02x",value&255));
        return out.toString();
    }
    File image(){return new File(getNoBackupFilesDir(),"Waves-System.gz");}
    void importImage(android.net.Uri uri){
        system.setEnabled(false);report.setText("Проверяем образ Android…");
        worker.execute(()->{
            String result="Образ не принят. Выберите Waves-System.gz из этого комплекта.";
            File tmp=null;
            try{
                if(getNoBackupFilesDir().getUsableSpace()<Pin.PACKED_BYTES+Pin.RAW_BYTES+268435456L)
                    throw new IllegalStateException();
                tmp=File.createTempFile("system",".part",getNoBackupFilesDir());
                try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(tmp)){
                    MessageDigest md=MessageDigest.getInstance("SHA-256");
                    byte[] buf=new byte[262144];long left=Pin.PACKED_BYTES;int n;
                    while((n=in.read(buf))!=-1){
                        if(n==0||(left-=n)<0||Thread.currentThread().isInterrupted())throw new IOException();
                        md.update(buf,0,n);out.write(buf,0,n);
                    }
                    if(left!=0||!Pin.PACKED.equals(hex(md.digest())))throw new IOException();
                    out.getFD().sync();
                }
                Files.move(tmp.toPath(),image().toPath(),StandardCopyOption.ATOMIC_MOVE);
                result="Образ проверен.";
            }catch(IllegalStateException low){result="Недостаточно места. Освободите 4 ГБ и повторите.";}
            catch(Exception invalid){}finally{if(tmp!=null)tmp.delete();}
            String message=result;
            runOnUiThread(()->{system.setEnabled(true);show(message);});
        });
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if((request!=1&&request!=2)||result!=RESULT_OK||data==null||data.getData()==null||
            !"content".equals(data.getData().getScheme())){show("Выбор отменён");return;}
        if(request==2){importImage(data.getData());return;}
        choose.setEnabled(false);report.setText("Проверка…");
        worker.execute(()->{
            try{
                File tmp=File.createTempFile("incoming",".apk",getNoBackupFilesDir());
                try(InputStream in=getContentResolver().openInputStream(data.getData())){
                    MessageDigest md=MessageDigest.getInstance("SHA-256");
                    try(FileOutputStream out=new FileOutputStream(tmp)){
                        byte[] buf=new byte[65536];int size=0,n;
                        while((n=in.read(buf))!=-1){
                            if(n==0||(size+=n)>4*1024*1024||Thread.currentThread().isInterrupted())throw new IOException();
                            md.update(buf,0,n);out.write(buf,0,n);
                        }
                        out.getFD().sync();
                    }
                    int i=java.util.Arrays.asList(HASH).indexOf(hex(md.digest()));
                    if(i<0)throw new SecurityException();
                    PackageInfo p=getPackageManager().getPackageArchiveInfo(tmp.getPath(),PackageManager.GET_SIGNING_CERTIFICATES);
                    if(p==null||!IDS[i].equals(p.packageName)||p.getLongVersionCode()!=i+1)throw new SecurityException();
                    android.content.pm.Signature[] sig=p.signingInfo.getApkContentsSigners();
                    if(sig.length!=1||!CERT.equals(hex(md.digest(sig[0].toByteArray()))))throw new SecurityException();
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    Files.move(tmp.toPath(),file(i).toPath());
                    runOnUiThread(()->show("Хэш, версия и подпись подтверждены"));
                }finally{tmp.delete();}
            }catch(FileAlreadyExistsException e){runOnUiThread(()->show("Уже сохранено"));}
             catch(Exception e){runOnUiThread(()->show("Файл не принят. Нужен исходный APK комплекта Волны."));}
        });
    }
    protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
