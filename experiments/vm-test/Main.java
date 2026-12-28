// SPDX-License-Identifier: GPL-2.0-or-later
package org.modkit.vmtest.linux01;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.os.Build;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

public final class Main extends Activity {
    private Button action, copy;
    private TextView title, detail;
    private ProgressBar bar;
    private volatile boolean cancelled, running;
    private volatile long deadline;
    private int peak;
    private String report;
    private static long now() { return SystemClock.elapsedRealtime(); }
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private TextView label(LinearLayout root,String text,int size,int color) {
        TextView v=new TextView(this);
        v.setText(text); v.setTextSize(size); v.setTextColor(color);
        v.setPadding(0,dp(9),0,dp(9)); v.setLineSpacing(0,1.12f);
        root.addView(v);
        return v;
    }
    private Button button(LinearLayout root,String text) {
        Button b=new Button(this);
        b.setAllCaps(false); b.setText(text); b.setTextSize(17);
        b.setMinHeight(dp(56)); b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff125e62));
        root.addView(b, -1,-2);
        return b;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView page=new ScrollView(this);
        page.setBackgroundColor(0xfff5f8f7);
        page.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()); return i;
        });
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22),dp(20),dp(22),dp(22)); page.addView(root);
        label(root,"ModKit VM Test  /  1.0",15,0xff125e62);
        title=label(root,"Проверка Linux",26,0xff122d37);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        label(root,"Два маленьких экземпляра Linux проверят память и сохранение данных. Android и игры внутри них не запускаются.",16,0xff36515b);
        action=button(root,"Проверить VM");
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(4); root.addView(bar,-1,dp(14));
        detail=label(root,"Оставьте экран открытым до 90 секунд. На каждый экземпляр выделяется 128 МиБ памяти и 1 МиБ на диске. Интернет не нужен.",16,0xff153a43);
        copy=button(root,"Скопировать отчёт");
        copy.setVisibility(View.GONE);
        copy.setOnClickListener(v->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("ModKit VM Test",report));
            Toast.makeText(this,"Отчёт скопирован",Toast.LENGTH_SHORT).show();
        });
        action.setOnClickListener(v->{
            if (running) { cancel(); return; }
            // Keep the stop target stationary even when the previous report wrapped.
            title.setMinHeight(title.getHeight());
            running=true; cancelled=false; peak=0; deadline=now()+90000;
            bar.setProgress(0); copy.setVisibility(View.GONE);
            action.setText("Остановить");
            new Thread(this::runTest,"LinuxProbe").start();
        });
        setContentView(page);
    }
    private void cancel() {
        cancelled=true;
        action.setEnabled(false); title.setText("Останавливаем проверку…");
    }
    @Override protected void onStop() {
        if (running) cancel();
        super.onStop();
    }
    @Override public void onTrimMemory(int level) {
        if (running && level>=ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) cancelled=true;
        super.onTrimMemory(level);
    }
    private void step(int i,String msg) {
        runOnUiThread(()->{
            if (!cancelled) {
                title.setText("Шаг "+i+" из 4"); bar.setProgress(i-1); detail.setText(msg);
            }
        });
    }
    private void check() throws IOException {
        if (cancelled) throw new IOException("Прервано");
        if (now()>=deadline) throw new IOException("Истекло время проверки");
    }
    private void memory() throws IOException {
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(info);
        if (info.lowMemory || info.availMem-info.threshold<384L*1024*1024)
            throw new IOException("Мало свободной памяти. Закройте другие программы и повторите.");
    }
    private final class VM implements AutoCloseable {
        final Process p;
        final long start;
        int pid;
        long boot;
        VM(File dir,String id) throws Exception {
            check();
            String exe=getApplicationInfo().nativeLibraryDir+"/libmklinux.so";
            ProcessBuilder b=new ProcessBuilder(exe,"-M","virt","-cpu","cortex-a53",
                "-m","128M","-accel","tcg,split-wx=on","-nodefaults","-display","none",
                "-monitor","none","-serial","stdio","-nic","none","-no-reboot",
                "-kernel","Image","-initrd","init.cpio","-append","console=ttyAMA0 loglevel=4 panic=-1",
                "-drive","if=none,id=data,format=raw,file="+id+".raw","-device","virtio-blk-device,drive=data");
            b.environment().put("MODKIT_OWNER",Integer.toString(android.os.Process.myPid()));
            start=now();
            p=b.directory(dir).redirectErrorStream(true).start();
        }
        String reply(String expected) throws Exception {
            InputStream in=p.getInputStream();
            StringBuilder line=new StringBuilder();
            while (true) {
                check();
                if (!p.isAlive()) throw new IOException("Гостевой процесс остановлен системой");
                if (in.available()==0) { Thread.sleep(12); continue; }
                int c=in.read();
                if (c<0) throw new IOException("Потеряна связь с Linux");
                if (c==13) continue;
                if (c!=10) {
                    if (line.length()<512) line.append((char)c);
                    continue;
                }
                String s=line.toString(); line.setLength(0);
                if (s.startsWith("CHILD ")) pid=Integer.parseInt(s.substring(6));
                if (s.startsWith(expected)) return s;
            }
        }
        void ready() throws Exception {
            String s=reply("READY ");
            boot=now()-start;
            if (pid<=1 || !s.startsWith("READY Linux 6.12.19 aarch64 pid=1 "))
                throw new IOException("Не подтверждена загрузка Linux");
        }
        void expect(char cmd,int ram,int disk) throws Exception {
            check();
            p.getOutputStream().write(cmd); p.getOutputStream().flush();
            if (!reply("STATE ").equals("STATE "+ram+" "+disk))
                throw new IOException("Данные памяти или диска не совпали");
        }
        int rss() {
            try (BufferedReader r=new BufferedReader(new FileReader("/proc/"+pid+"/status"))) {
                String s;
                while ((s=r.readLine())!=null) if (s.startsWith("VmRSS:"))
                    return Integer.parseInt(s.substring(6).trim().split("\\s+")[0]);
            } catch (Exception ignored) {}
            return 0;
        }
        public void close() throws Exception {
            p.destroyForcibly();
            if (!p.waitFor(2,TimeUnit.SECONDS)) throw new IOException("Не удалось подтвердить остановку");
        }
    }
    private void sample(VM a,VM b) throws IOException {
        int x=a.rss(),y=b.rss();
        if (x>0 && y>0) peak=Math.max(peak,x+y);
        if (peak>512*1024) throw new IOException("Превышен лимит памяти");
    }
    private void runTest() {
        long start=now();
        StringBuilder result=new StringBuilder("ModKit VM Test 1.0 • API "+Build.VERSION.SDK_INT+" • "+Build.SUPPORTED_ABIS[0]+"\nLinux 6.12.19 ARM64 • 2 × 128 МиБ\n");
        String outcome="Проверка не завершена";
        File dir=null;
        try {
            step(1,"Подготовка образа и двух пустых дисков…");
            memory();
            dir=Files.createTempDirectory(getCacheDir().toPath(),"mkvm-").toFile();
            for (String asset:new String[]{"Image","init.cpio"}) {
                check();
                try(InputStream in=getAssets().open(asset)) { Files.copy(in,new File(dir,asset).toPath()); }
            }
            for (String name:new String[]{"A.raw","B.raw"}) {
                try(RandomAccessFile disk=new RandomAccessFile(new File(dir,name),"rw")) { disk.setLength(1048576); }
            }
            for (int round=0;round<2;round++) {
                boolean first=round==0;
                step(first?2:4,first?"Запускаем Linux A и B…":"Заново запускаем A и B с прежними дисками…");
                memory();
                try (VM a=new VM(dir,"A"); VM b=new VM(dir,"B")) {
                    a.ready(); b.ready(); sample(a,b);
                    result.append(first?"Старт":"Перезапуск").append(" A / B, мс — ").append(a.boot).append(" / ").append(b.boot).append("\n");
                    a.expect('?',0,first?0:49); b.expect('?',0,first?0:16);
                    if (first) {
                        step(3,"Проверяем раздельные записи и останавливаем оба процесса…");
                        a.expect('7',7,49); b.expect('?',0,0);
                        b.expect('4',4,16); a.expect('?',7,49); b.expect('?',4,16);
                        result.append("До остановки • память 7 / 4, диски 49 / 16\n");
                    } else {
                        result.append("После • память 0 / 0, диски 49 / 16\n");
                    }
                    sample(a,b);
                }
            }
            check();
            outcome="Проверка пройдена";
        } catch (Exception e) {
            result.append(e.getClass()==IOException.class && e.getCause()==null &&
                e.getMessage()!=null && e.getMessage().matches("[А-Яа-яЁё .]+") ? e.getMessage() :
                "Ошибка запуска или обмена ("+e.getClass().getSimpleName()+")").append("\n");
        } finally {
            if (dir!=null) {
                for(String n:new String[]{"Image","init.cpio","A.raw","B.raw"}) new File(dir,n).delete();
                dir.delete();
            }
        }
        result.append("Всего, мс — ").append(now()-start).append("\nМакс. сумма RSS в точках замера — ")
            .append(peak>0?peak+" КиБ":"недоступна");
        final String status=outcome;
        runOnUiThread(()->{
            if (isDestroyed()) return;
            running=false;
            String message=cancelled?"Проверка остановлена":status;
            report=message+"\n"+result;
            title.setMinHeight(0); title.setText(message); detail.setText(result);
            action.setEnabled(true); action.setText("Проверить VM");
            bar.setProgress(message.equals("Проверка пройдена")?4:0);
            copy.setVisibility(View.VISIBLE);
        });
    }
}
