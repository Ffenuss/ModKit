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
    Button choose,media,boot;
    public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER);
        box.setPadding(40,80,40,80);
        report=new TextView(this);choose=new Button(this);
        choose.setText("Выбрать APK");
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
        box.addView(report);box.addView(choose);box.addView(media);boot=new Button(this);boot.setText("Запустить Android");
        boot.setOnClickListener(v->{
            if(!new File(getNoBackupFilesDir(),"waves.img").isFile()){show("Сначала подготовьте диск установки.");return;}
            startActivity(new Intent(this,Machine.class));
        });
        box.addView(boot);setContentView(box);
        show("Выберите отдельно менеджер и игру. Затем подготовьте диск и запустите Android.");
    }
    File file(int i){return new File(getNoBackupFilesDir(),IDS[i]+".apk");}
    void show(String msg){
        report.setText(msg+"\nМенеджер 1.0 "+(file(0).exists()?"сохранён":"ожидается")+
            "\nВолны 2.0 "+(file(1).exists()?"сохранены":"ожидаются"));
        boolean pair=file(0).isFile()&&file(1).isFile();
        boolean prepared=pair&&new File(getNoBackupFilesDir(),"waves.img").length()==16777216;
        choose.setVisibility(pair?8:0);
        media.setVisibility(pair&&!prepared?0:8);
        boot.setVisibility(prepared?0:8);
        choose.setEnabled(true);
    }
    static String hex(byte[] bytes){
        StringBuilder out=new StringBuilder();
        for(byte value:bytes)out.append(String.format("%02x",value&255));
        return out.toString();
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=1||result!=RESULT_OK||data==null||data.getData()==null||
            !"content".equals(data.getData().getScheme())){show("Выбор отменён");return;}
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
