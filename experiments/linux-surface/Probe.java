// SPDX-License-Identifier: MIT
package org.modkit.kmssurface;

import android.app.Activity;
import android.graphics.*;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.JSONObject;

public final class Probe extends Activity {
    static final String TAG="KmsTest";
    static final int W=640,H=480;
    static long now(){return SystemClock.elapsedRealtime();}
    static void check(boolean v,String message) throws IOException {if(!v) throw new IOException(message);}
    final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Guest[] sessions=new Guest[2];
    final SurfaceView[] display=new SurfaceView[2];
    volatile boolean active;
    Button power;
    int epoch;

    public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;});
        for(int i=0;i<2;i++){
            final int idx=i;
            SurfaceView view=display[i]=new SurfaceView(this);
            view.setContentDescription("Linux "+(i==0?"A":"B"));
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            view.getHolder().setFixedSize(W,H);
            view.getHolder().setFormat(PixelFormat.RGBA_8888);
            view.setOnClickListener(v->{
                Guest g=sessions[idx];
                if(!active || g==null || !g.ready.compareAndSet(true,false))return;
                long tap=now();
                Log.i(TAG,"TOUCH "+g.id);
                worker.execute(()->{
                    try { if(active){g.proc.getOutputStream().write('+');g.proc.getOutputStream().flush();g.frame(tap);} }
                    catch(Exception e){fail(e);}
                });
            });
            root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        }
        power=new Button(this);
        power.setText("START");
        power.setOnClickListener(v->{if(active) stop();else start();});
        root.addView(power);
        setContentView(root);
    }
    private void fail(Exception e){
        if(active){Log.e(TAG,"FAIL",e);ui.post(this::stop);}
    }
    private void start(){
        active=true;
        power.setText("STOP");
        int generation=++epoch;
        ui.postDelayed(()->{if(active && generation==epoch){Log.e(TAG,"FAIL timeout");stop();}},100000);
        worker.execute(()->{
            try {
                for(String file:new String[]{"Image","init.cpio"})try(InputStream in=getAssets().open(file)){
                    Files.copy(in,new File(getFilesDir(),file).toPath(),StandardCopyOption.REPLACE_EXISTING);
                }
                for(int i=0;i<2 && active;i++){
                    Guest g=new Guest(i);
                    synchronized(sessions){sessions[i]=g;if(!active)g.kill();}
                    if(active) g.frame(g.began);
                }
            } catch(Exception e){fail(e);}
        });
    }
    private void stop(){
        if(!active)return;
        active=false;
        power.setEnabled(false);
        synchronized(sessions){for(Guest g:sessions)if(g!=null)g.kill();}
        worker.execute(()->{
            for(int i=0;i<2;i++){
                Guest g=sessions[i];
                if(g!=null)g.close();
                sessions[i]=null;
            }
            ui.post(()->{power.setEnabled(true);power.setText("START");Log.i(TAG,"STOPPED");});
        });
    }
    protected void onStop(){stop();super.onStop();}
    protected void onDestroy(){stop();worker.shutdown();super.onDestroy();}

    final class Guest {
        final long began=now();
        final File dir;
        final String id;
        final SurfaceView view;
        final java.lang.Process proc;
        final AtomicBoolean ready=new AtomicBoolean();
        final BufferedReader guest;
        final LocalSocket qmp=new LocalSocket();
        BufferedReader replies;
        int seq;
        Guest(int i) throws Exception {
            view=display[i];
            id=i==0?"A":"B";
            dir=new File(getFilesDir(),id);
            check(dir.isDirectory()||dir.mkdir(),"private dir");
            File disk=new File(dir,"state.raw");
            if(!disk.exists())try(RandomAccessFile r=new RandomAccessFile(disk,"rw")){r.setLength(1024*1024);}
            check(disk.length()==1024*1024,"disk size");
            Files.deleteIfExists(new File(dir,"control").toPath());
            String exe=getApplicationInfo().nativeLibraryDir+"/libvm.so";
            ProcessBuilder pb=new ProcessBuilder(exe,"-M","virt","-cpu","cortex-a53",
                "-m","192M","-accel","tcg,split-wx=on","-nodefaults","-display","none",
                "-serial","stdio","-monitor","none","-nic","none","-no-reboot",
                "-qmp","unix:control,server=on,wait=off","-device","virtio-gpu-pci,xres=640,yres=480,max_outputs=1",
                "-drive","if=none,id=d,format=raw,file=state.raw","-device","virtio-blk-device,drive=d",
                "-kernel","../Image","-initrd","../init.cpio","-append","console=ttyAMA0 loglevel=4 panic=-1 -- "+id);
            proc=pb.directory(dir).redirectErrorStream(true).start();
            Log.i(TAG,"SPAWN "+id);
            guest=new BufferedReader(new InputStreamReader(proc.getInputStream()));
        }
        void kill(){if(proc.isAlive())proc.destroyForcibly();}
        void close(){
            kill();
            try{
                qmp.close();
                check(proc.waitFor(4,TimeUnit.SECONDS),"process alive");
                guest.close();
                proc.getOutputStream().close();
                Files.deleteIfExists(new File(dir,"scan.ppm").toPath());
                Files.deleteIfExists(new File(dir,"control").toPath());
                Log.i(TAG,"REAPED "+id);
            }catch(Exception e){Log.e(TAG,"FAIL cleanup",e);}
        }
        void command(String json)throws Exception{
            qmp.getOutputStream().write((json+"\n").getBytes("US-ASCII"));
            for(int i=0;i<16;i++){
                String line=replies.readLine();
                check(line!=null && line.length()<4096,"qmp reply");
                JSONObject reply=new JSONObject(line);
                if(reply.has("return"))return;
                check(!reply.has("error"),line);
            }
            throw new IOException("QMP event flood");
        }
        void frame(long start)throws Exception{
            String line;
            while((line=guest.readLine())!=null && !line.startsWith("FRAME "))Log.i(TAG,id+" "+line);
            check(line!=null,"serial EOF");
            Log.i(TAG,line);
            String[] parts=line.split(" ");
            check(parts.length==8 && parts[1].equals(id) && Integer.parseInt(parts[2])==seq,"guest sequence");
            long atGuest=now();
            if(seq==0){
                qmp.connect(new LocalSocketAddress(new File(dir,"control").getAbsolutePath(),LocalSocketAddress.Namespace.FILESYSTEM));
                qmp.setSoTimeout(4000);
                replies=new BufferedReader(new InputStreamReader(qmp.getInputStream()));
                check(new JSONObject(replies.readLine()).has("QMP"),"QMP greeting");
                command("{\"execute\":\"qmp_capabilities\"}");
            }
            int expected=(int)Long.parseLong(parts[5],16);
            int[] pixels=new int[W*H];
            int actual=0;
            for(int attempt=0;attempt<8;attempt++){
                command("{\"execute\":\"screendump\",\"arguments\":{\"filename\":\"scan.ppm\"}}");
                File path=new File(dir,"scan.ppm");
                check(path.length()==15+W*H*3,"PPM length "+path.length());
                byte[] bytes=Files.readAllBytes(path.toPath());
                check(new String(bytes,0,15,"US-ASCII").equals("P6\n640 480\n255\n"),"PPM header");
                for(int i=0,j=15;i<pixels.length;i++,j+=3)
                    pixels[i]=0xff000000|((bytes[j]&255)<<16)|((bytes[j+1]&255)<<8)|(bytes[j+2]&255);
                actual=checksum(pixels);
                if(actual==expected)break;
                Thread.sleep(30);
            }
            check(actual==expected,"scanout mismatch "+Integer.toHexString(actual));
            Bitmap image=Bitmap.createBitmap(pixels,W,H,Bitmap.Config.ARGB_8888);
            Canvas canvas=view.getHolder().lockCanvas();
            check(canvas!=null,"surface");
            try{canvas.drawBitmap(image,null,new Rect(0,0,W,H),null);}
            finally{view.getHolder().unlockCanvasAndPost(canvas);}
            long posted=now();
            Bitmap copy=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
            int result=0;
            for(int i=0;i<10;i++){
                CountDownLatch latch=new CountDownLatch(1);
                AtomicInteger status=new AtomicInteger(-1);
                PixelCopy.request(view,copy,rc->{status.set(rc);latch.countDown();},ui);
                check(latch.await(1500,TimeUnit.MILLISECONDS),"PixelCopy timeout");
                if(status.get()==PixelCopy.SUCCESS){
                    copy.getPixels(pixels,0,W,0,0,W,H);
                    result=checksum(pixels);
                    if(result==expected)break;
                }
                Thread.sleep(32);
            }
            image.recycle();copy.recycle();
            check(result==expected,"PixelCopy mismatch "+Integer.toHexString(result));
            seq++;
            ready.set(true);
            Log.i(TAG,"VISIBLE "+line.substring(6)+" scan="+Integer.toHexString(actual)+" surface="+Integer.toHexString(result)
                +" guestMs="+(atGuest-start)+" postMs="+(posted-start)+" copyMs="+(now()-start));
        }
    }
    static int checksum(int[] pixels){
        int h=0x811c9dc5;
        for(int px:pixels)for(int k=16;k>=0;k-=8) h=(h^((px>>>k)&255))*16777619;
        return h;
    }
}
