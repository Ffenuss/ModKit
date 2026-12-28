package dev.modkit.slots.control;

import android.content.*;
import android.content.pm.*;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.*;
import dev.modkit.slots.Screen;
import java.io.*;
import java.security.MessageDigest;
import java.util.concurrent.*;

public final class ImportApk extends Screen {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private Future<?> task;
    private Scan scan;
    private int generation;
    private Runnable timeout;
    private void clearTimer(){
        if(timeout!=null)column.removeCallbacks(timeout);
        timeout=null;
    }


    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null) pick();
        else retry("Проверка прервана");
    }

    private void pick() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .putExtra(Intent.EXTRA_LOCAL_ONLY,true)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    android.provider.DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents","primary:Download")),10);
        } catch (ActivityNotFoundException e) { retry("Выбор файлов недоступен"); }
    }

    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=10 || result!=RESULT_OK || data==null) { finish(); return; }
        Uri uri=data.getData();
        if (uri==null || !"content".equals(uri.getScheme())) { retry("Нужен файл APK"); return; }
        column.removeAllViews();
        label("Проверка APK без установки…",20);
        android.widget.ProgressBar progress=new android.widget.ProgressBar(this);
        column.addView(progress);
        button("Отменить анализ",this::finish);
        int token=++generation;
        Scan job=new Scan();
        scan=job;
        timeout=()->{
            if(token==generation && scan==job){
                cancelScan();
                retry("Время проверки истекло");
            }
        };
        column.postDelayed(timeout,60000);
        task=WORKER.submit(()->{
            String error="Не удалось завершить изолированную проверку";
            try(AssetFileDescriptor fd=getContentResolver().openAssetFileDescriptor(uri,"r",job.signal)){
                if(fd==null)throw new IOException();
                try(InputStream in=fd.createInputStream()){
                    job.run(getApplicationContext(),in,fd.getLength(),Sandbox.class);
                }
                runOnUiThread(()->{
                    if(token==generation && !isFinishing() && !isDestroyed()){clearTimer();scan=null;display(job);}
                });
                return;
            }catch(Exception e){
                if(Scan.BAD.equals(e.getMessage()) || Scan.LIMIT.equals(e.getMessage()))error=e.getMessage();
            }
            String reason=error;
            runOnUiThread(()->{
                if(token==generation && !isFinishing() && !isDestroyed()){clearTimer();scan=null;retry(reason);}
            });
        });
    }
    private void cancelScan(){
        clearTimer();
        ++generation;
        Scan old=scan;scan=null;
        if(task!=null)task.cancel(true);
        if(old!=null)new Thread(old::cancel).start();
    }
    protected void onDestroy(){cancelScan();super.onDestroy();}
    private void retry(String reason){
        column.removeAllViews();
        label(reason,18);
        button("Выбрать другой файл",this::pick);
        button("Назад",this::finish);
    }
    // No value supplied by the parser identifies or authorizes an app.
    private long approved(Pin pin,String hash){
        try{
            if(!hash.equals(pin.first) && !hash.equals(pin.second))return 0;
            target=pin.pkg;
            long v=version();
            return trusted() && pin.matches(v,signer(target),declarationHash,hash) && hash.equals(digest()) ? v:0;
        }catch(Exception e){return 0;}
    }
    private static String flags(int mask,String... labels){
        java.util.List<String> values=new java.util.ArrayList<>();
        for(int i=0;i<labels.length;i++) if((mask&(1<<i))!=0)values.add(labels[i]);
        return values.isEmpty() ? "нет признаков" : String.join(", ",values);
    }
    private void display(Scan r){
        column.removeAllViews();
        boolean known=false;
        for(Pin pin:Catalog.ALL){
            long version=approved(pin,r.hash);
            if(version==0) continue;
            known=true;
            label(pin.title+" · совместимо",21);
            SharedPreferences records=getSharedPreferences("variants."+pin.pkg,MODE_PRIVATE);
            for(String id:new String[]{"A","B"}){
                boolean exists=records.contains(id) || records.contains(id+".key");
                button((exists?"К варианту ":"Создать ")+id+" · настройки",()->{
                    if(approved(pin,r.hash)!=version){retry("Версия изменилась");return;}
                    setResult(RESULT_OK,new Intent().putExtra("target",pin.pkg).putExtra("slot",exists?"":id).putExtra("version",version));
                    finish();
                });
            }
            java.util.List<String> settings=new java.util.ArrayList<>();
            for(dev.modkit.slots.Schema.Field field:schema.fields)settings.add(field.title);
            label("Разрешено приложением: "+String.join(", ",settings),15);
            label(pin.pkg+" · версия "+version+"\nПроверенная установленная копия · сертификат SHA-256 "+pin.cert,14);
        }
        if(!known){
            label("Запуск недоступен. Подпись не проверена.",17);
            label("Заявлено в манифесте: "+r.packageName+" · "+r.versionName+" ("+r.versionCode+")",15);
            label("Сертификат не извлекался. Данные файла не подтверждают его происхождение.",14);
        }
        label("Изолированный анализ · "+r.count+" записей · DEX "+r.dex,16);
        label(Packaging.report(r.engine)
            +"\nABI: "+flags(r.abis,"arm64-v8a","armeabi-v7a","x86","x86_64","другой")
            +"\nРесурсы: "+flags(r.resources,"assets","res","resources.arsc")
            +"\n"+r.size+" байт · SHA-256 "+r.hash,14);
        button("Другой APK",this::pick);
        button("Закрыть отчёт",this::finish);
    }
}
