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
    private CancellationSignal signal;
    private int generation;
    private volatile InputStream stream;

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
        CancellationSignal cancel=new CancellationSignal();
        signal=cancel;
        task=WORKER.submit(() -> {
            try (AssetFileDescriptor fd=getContentResolver().openAssetFileDescriptor(uri,"r",cancel)) {
                if (fd==null) throw new IOException();
                try (InputStream in=fd.createInputStream()) {
                    stream=in;
                    Archive.active();
                    Report report=inspect(this,in,fd.getLength());
                    show(token,()->display(report));
                }
            } catch (Archive.Invalid e) {
                show(token,()->retry(e.getMessage()));
            } catch (java.util.zip.ZipException | EOFException e) {
                show(token,()->retry(Archive.BAD));
            } catch (Exception e) {
                show(token,()->retry("Не удалось прочитать APK. Проверьте файл, доступ и свободное место."));
            } finally { stream=null; }
        });
    }

    private void show(int token, Runnable action) {
        runOnUiThread(()->{ if (generation==token && !isFinishing() && !isDestroyed()) action.run(); });
    }

    protected void onDestroy() {
        ++generation;
        if (task!=null && !task.isDone()) {
            task.cancel(true);
            InputStream in=stream;
            CancellationSignal cancel=signal;
            new Thread(()->{
                cancel.cancel();
                if (in!=null) try { in.close(); } catch (IOException ignored) {}
            }).start();
        }
        super.onDestroy();
    }

    private void retry(String reason) {
        column.removeAllViews();
        label(reason,18);
        button("Выбрать другой файл",this::pick);
        button("Назад",this::finish);
    }

    static final class Report {
        final String text, hash;
        final long version;
        final Pin pin;
        final String signer;
        Report(String text,String hash,long version,Pin pin,String signer) {
            this.text=text; this.hash=hash; this.version=version; this.pin=pin; this.signer=signer;
        }
        boolean pinned() {
            return pin!=null && pin.cert.equals(signer) && hash.equals(pin.hash(version));
        }
    }

    static Report inspect(Context context, InputStream in, long length) throws Exception {
        File tmp=new File(context.getCacheDir(),"static-import.apk");
        try {
            Archive a=Archive.read(in,length,tmp);
            Archive.active();
            // Android 10's archive parser needs the legacy collection flag too.
            // Only the modern SigningInfo is consumed. No unsigned fallback.
            PackageInfo p=context.getPackageManager().getPackageArchiveInfo(tmp.getPath(),
                PackageManager.GET_SIGNING_CERTIFICATES | (Build.VERSION.SDK_INT==29 ? PackageManager.GET_SIGNATURES : 0));
            Archive.active();
            if (p==null || p.packageName==null || p.signingInfo==null) throw new Archive.Invalid("Подпись отсутствует или APK повреждён");
            Signature[] signers=p.signingInfo.getApkContentsSigners();
            Archive.check(signers!=null && signers.length>0);
            String cert=Archive.hex(MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray()));
            String version=p.versionName==null ? "—" : p.versionName.substring(0,Math.min(64,p.versionName.length()))
                .replaceAll("[^a-zA-Z0-9._+ -]","?");
            String report=p.packageName+"\nВерсия "+version+" ("+p.getLongVersionCode()+") · "+a.size+" байт"
                +"\nABI по библиотекам: "+(a.abi.isEmpty() ? "не найдены" : String.join(", ",a.abi))
                +"\nРесурсы: "+(a.resources.isEmpty() ? "не обнаружены" : String.join(", ",a.resources))
                +"\nДвижок: "+a.engine+"\nSHA-256 APK: "+a.sha
                +"\nSHA-256 первого сертификата: "+cert;
            return new Report(report,a.sha,p.getLongVersionCode(),signers.length==1 ? Pin.lookup(p.packageName) : null,cert);
        } finally { tmp.delete(); }
    }

    private boolean eligible(Report report) {
        try {
            if (!report.pinned()) return false;
            target=report.pin.pkg;
            return trusted() && version()==report.version &&
                report.pin.matches(report.version,signer(target),declarationHash,digest());
        } catch (Exception e) { return false; }
    }

    private void display(Report r) {
        column.removeAllViews();
        if (eligible(r)) {
            label(r.pin.title+" · совместимо",21);
            label("Выберите вариант. Оригинал останется прежним. Сохранение не запускает игру.",16);
            SharedPreferences records=getSharedPreferences("variants."+target,MODE_PRIVATE);
            for (String id:new String[]{"A","B"}) {
                boolean exists=records.contains(id) || records.contains(id+".key");
                String title=id+" · настройки";
                button((exists ? "К варианту " : "Создать ")+title,()->{
                    if (!eligible(r)) { retry("Приложение изменилось. Повторите анализ."); return; }
                    setResult(RESULT_OK,new Intent().putExtra("target",r.pin.pkg).putExtra("slot",exists ? "" : id).putExtra("version",r.version));
                    finish();
                });
            }
        } else label("Только отчёт. Нет подтверждённого совпадения с поддерживаемой игрой. Применение недоступно.",18);
        label("Движок определяем по именам библиотек и папок. Это предположение, оно не даёт доступа к настройкам.",15);
        label(r.text,15);
        button("Другой APK",this::pick);
        button("Закрыть отчёт",this::finish);
    }
}
