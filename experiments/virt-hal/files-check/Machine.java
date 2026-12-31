package dev.modkit.waveshost;
import android.app.*;
import android.os.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.*;
import java.nio.file.*;
import java.nio.file.Path;
import java.security.*;
import java.util.concurrent.*;
import java.util.zip.GZIPInputStream;
import org.json.*;

public final class Machine extends Activity {
    final ArrayBlockingQueue<String> events=new ArrayBlockingQueue<>(32);
    TextView state;
    ImageView screen;
    volatile boolean running=true;
    Path dir;
    BufferedReader reader;
    OutputStream writer;
    void status(String s){runOnUiThread(()->state.setText(s));}
    public void onCreate(Bundle b){
        super.onCreate(b);
        dir=getNoBackupFilesDir().toPath();
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(1);layout.setPadding(16,96,16,96);
        state=new TextView(this);screen=new ImageView(this);
        screen.setContentDescription("Экран гостя");screen.setScaleType(ImageView.ScaleType.FIT_CENTER);
        screen.setOnTouchListener((v,e)->{
            if(e.getActionMasked()!=MotionEvent.ACTION_DOWN && e.getActionMasked()!=MotionEvent.ACTION_UP &&
              e.getActionMasked()!=MotionEvent.ACTION_MOVE && e.getActionMasked()!=MotionEvent.ACTION_CANCEL)return true;
            Matrix inv=new Matrix();if(!screen.getImageMatrix().invert(inv))return true;
            float[] p={e.getX(),e.getY()};inv.mapPoints(p);
            int x=Math.min(32767,Math.max(0,(int)(p[0]*32768/360))),y=Math.min(32767,Math.max(0,(int)(p[1]*32768/640)));
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&events.remainingCapacity()<4)return true;
            boolean down=e.getActionMasked()==MotionEvent.ACTION_DOWN;
            String point="{type:'abs',data:{axis:'x',value:"+x+"}},{type:'abs',data:{axis:'y',value:"+y+"}}";
            String key=e.getActionMasked()==MotionEvent.ACTION_MOVE?"":",{type:'btn',data:{button:'left',down:"+down+"}}";
            if(!events.offer("["+point+key+"]"))status("Очередь ввода заполнена");
            return true;
        });
        layout.addView(state);layout.addView(screen,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=new LinearLayout(this);
        for(String label:new String[]{"Питание","Назад","Домой","Поиск"}){
            Button key=new Button(this);key.setText(label);key.setTextSize(10);key.setPadding(0,0,0,0);
            key.setOnClickListener(v->events.offer(label.equals("Питание")?"power":label.equals("Назад")?"esc":label.equals("Поиск")?"meta_l":"home"));
            controls.addView(key,new LinearLayout.LayoutParams(0,-2,1));
        }
        layout.addView(controls);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(layout);
        new Thread(()->{try{boot();status("Гость выключен");}catch(Exception e){
            android.util.Log.e("WavesVM","boot",e);status("Остановка: "+e.getClass().getSimpleName()+" · диск сохранён");
        }finally{running=false;}}).start();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int code=e.getKeyCode();
        String key=code>=KeyEvent.KEYCODE_A && code<=KeyEvent.KEYCODE_Z?String.valueOf((char)('a'+code-KeyEvent.KEYCODE_A)):
            code==KeyEvent.KEYCODE_ENTER?"ret":code==KeyEvent.KEYCODE_DPAD_DOWN?"down":
            code==KeyEvent.KEYCODE_DPAD_UP?"up":code==KeyEvent.KEYCODE_TAB?"tab":null;
        if(key==null||!running)return super.dispatchKeyEvent(e);
        if(e.getAction()==KeyEvent.ACTION_DOWN)events.offer(key);
        return true;
    }
    @Override public void onBackPressed(){if(!running)super.onBackPressed();else status("Сначала выключите Android через меню питания гостя");}
    void send(String op,JSONObject args)throws Exception{
        JSONObject req=new JSONObject().put("execute",op);
        if(args!=null)req.put("arguments",args);
        writer.write((req.toString()+"\n").getBytes("UTF-8"));writer.flush();
        JSONObject reply;
        do{reply=new JSONObject(reader.readLine());}while(reply.has("event"));
        if(!reply.has("return"))throw new IOException(reply.toString());
    }
    void display(File ppm)throws Exception{
        if(ppm.length()>4000000)throw new IOException("frame size");
        byte[] data=Files.readAllBytes(ppm.toPath());int i=0;
        for(int line=0;line<3;line++){while(i<data.length&&i<80&&data[i++]!=10){}}
        if(!new String(data,0,i,"US-ASCII").trim().equals("P6\n360 640\n255")||data.length-i!=360*640*3)return;
        int[] pixels=new int[360*640];
        for(int n=0;n<pixels.length;n++,i+=3)pixels[n]=Color.rgb(data[i+2]&255,data[i+1]&255,data[i]&255);
        Bitmap picture=Bitmap.createBitmap(pixels,360,640,Bitmap.Config.ARGB_8888);
        runOnUiThread(()->screen.setImageBitmap(picture));
    }
    void extract(String name,Path dst,String digest,long max)throws Exception{
        if(Files.exists(dst))throw new IOException("exists");
        File tmp=File.createTempFile("disk",".part",getNoBackupFilesDir());
        try(InputStream in=new GZIPInputStream(getAssets().open(name));FileOutputStream out=new FileOutputStream(tmp)){
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            byte[] b=new byte[262144];int n;
            while((n=in.read(b))!=-1){if((max-=n)<0)throw new IOException("oversize");md.update(b,0,n);out.write(b,0,n);}
            if(!Intake.hex(md.digest()).equals(digest))throw new SecurityException("asset");
            out.getFD().sync();
            Files.move(tmp.toPath(),dst);
        }finally{tmp.delete();}
    }
    void boot()throws Exception{
        try(RandomAccessFile lock=new RandomAccessFile(dir.resolve("machine.lock").toFile(),"rw");
            java.nio.channels.FileLock held=lock.getChannel().tryLock()){
            if(held==null)throw new IOException("in use");
            Path raw=dir.resolve("user.raw"),rom=dir.resolve("firmware"),media=dir.resolve("waves.img");
            if(Files.size(media)!=16777216||!Intake.hex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(media))).equals("20c4e67e5dd9c93fe50e095f8a3038ac4a9c2509be176893a31ad7b29e4e91c9"))throw new SecurityException("media");
            Indices ledger=new Indices(this);
            if(!Files.exists(raw)){
                if(Files.exists(dir.resolve("indices")))throw new SecurityException("missing disk");
                status("Распаковка и проверка диска…");
                if(!Files.exists(rom))extract("rom.gz",rom,Pin.ROM,33554432);
                extract("disk.gz",raw,Pin.DISK,3300000000L);
                ledger.provision();ledger.advance(0,3);
            }
            if(ledger.read(0)!=3||!Intake.hex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(rom))).equals(Pin.ROM))throw new SecurityException("firmware");
            status("Загрузка Android…");
            // vold checks FAT and mounts it read-write. Never expose the intake master.
            Path transfer=dir.resolve("public-fat.img");
            if(!Files.exists(transfer)){
                File tmp=File.createTempFile("public",".part",getNoBackupFilesDir());
                try{
                    Files.copy(media,tmp.toPath(),StandardCopyOption.REPLACE_EXISTING);
                    try(RandomAccessFile f=new RandomAccessFile(tmp,"rw")){f.getFD().sync();}
                    Files.move(tmp.toPath(),transfer);
                }finally{tmp.delete();}
            if(!Intake.hex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(transfer))).equals("20c4e67e5dd9c93fe50e095f8a3038ac4a9c2509be176893a31ad7b29e4e91c9"))throw new SecurityException("transfer");
            }
            if(Files.size(transfer)!=16777216)throw new IOException("media size");
            runVm(raw,rom,transfer,ledger);
        }
    }
    void runVm(Path raw,Path rom,Path media,Indices ledger)throws Exception{
        File log=new File(getCacheDir(),"uart"),ppm=new File(getCacheDir(),"frame.ppm");
        String socket=new File(getCacheDir(),"qmp").getPath();
        java.lang.Process p=new ProcessBuilder(getApplicationInfo().nativeLibraryDir+"/libvirtprobe.so",
            "-machine","virt,secure=on,virtualization=on,gic-version=2","-cpu","cortex-a57","-m","1536","-smp","1",
            "-nodefaults","-display","none","-monitor","none","-no-reboot",
            "-serial","file:"+log,"-serial","stdio","-bios",rom.toString(),
            "-drive","if=none,file="+raw+",format=raw,id=d","-device","virtio-blk-pci,drive=d",
            "-device","virtio-rng-pci","-device","virtio-gpu-pci,xres=360,yres=640",
            "-device","virtio-serial-pci","-chardev","null,id=tr","-device","virtconsole,chardev=tr",
            "-audiodev","none,id=guest","-device","virtio-sound-pci,audiodev=guest,streams=1,addr=0x6",
            "-device","virtio-keyboard-pci,addr=0x7","-device","virtio-tablet-pci,addr=0x9",
            "-blockdev","driver=raw,node-name=transfer,file.driver=file,file.filename="+media,
            "-device","pcie-root-port,id=cardbay,chassis=8,slot=8,addr=0x8",
            "-qmp","unix:"+socket+",server=on,wait=off")
            .directory(dir.toFile()).redirectError(new File(getCacheDir(),"errors")).start();
        boolean released=false;
        try(DataInputStream in=new DataInputStream(p.getInputStream());DataOutputStream out=new DataOutputStream(p.getOutputStream());
            LocalSocket q=new LocalSocket()){
            if(in.readUnsignedByte()!='S')throw new IOException("EL3");
            out.writeLong(ledger.read(0));out.flush();
            if(in.readUnsignedByte()!='V')throw new IOException("AVB");
            q.connect(new LocalSocketAddress(socket,LocalSocketAddress.Namespace.FILESYSTEM));q.setSoTimeout(5000);
            reader=new BufferedReader(new InputStreamReader(q.getInputStream(),"UTF-8"));writer=q.getOutputStream();
            if(!new JSONObject(reader.readLine()).has("QMP"))throw new IOException("QMP");
            send("qmp_capabilities",null);
            out.writeByte('C');out.flush();released=true;
            boolean diskSeen=false;
            long attachAt=Long.MAX_VALUE,hotUntil=0,lastSize=-1,frames=0,spent=0,interval=SystemClock.elapsedRealtime();
            String tail="";
            boolean ready=false;boolean firstFrame=false;
            try(RandomAccessFile uart=new RandomAccessFile(log,"r")){
                while(p.isAlive()){
                    long length=uart.length();
                    if(length!=lastSize){
                        int size=(int)Math.min(131072,length);
                        uart.seek(length-size);byte[] buf=new byte[size];uart.readFully(buf);
                        tail=new String(buf,"UTF-8");
                        lastSize=length;
                    }
                    if(tail.contains("reboot: System halted")&&tail.contains("sync() after umount took")&&tail.contains("Reboot ending, jumping to kernel")){
                        send("quit",null);if(!p.waitFor(20,TimeUnit.SECONDS)||p.exitValue()!=0)throw new IOException("quit");
                        return;
                    }
                    if(!diskSeen && tail.contains("[vdb]")){
                        android.util.Log.i("WavesVM","guest discovered vdb");
                        diskSeen=true;
                    }
                    if(!ready&&tail.contains("processing action (sys.boot_completed=1)")){
                        android.util.Log.i("WavesVM","guest boot completed");ready=true;attachAt=SystemClock.elapsedRealtime()+95000;status("Откройте «Файлы» → WAVES. Установите менеджер и игру по очереди.");
                    }
                    if(SystemClock.elapsedRealtime()>=attachAt){
                        send("device_add",new JSONObject().put("driver","virtio-blk-pci").put("bus","cardbay").put("id","waves").put("drive","transfer").put("disable-legacy",true));
                        attachAt=Long.MAX_VALUE;
                        android.util.Log.i("WavesVM","card attached after initial user unlock window");
                    }
                    String e=null;
                    if(ready)e=events.poll(SystemClock.elapsedRealtime()<hotUntil?145:2400,TimeUnit.MILLISECONDS);
                    while(e!=null){
                        hotUntil=SystemClock.elapsedRealtime()+4000;
                        if(e.startsWith("["))send("input-send-event",new JSONObject().put("events",new JSONArray(e)));
                        else send("send-key",new JSONObject().put("keys",new JSONArray().put(new JSONObject().put("type","qcode").put("data",e))).put("hold-time",90));
                        e=events.poll();
                    }
                    if(ready){
                        long before=SystemClock.elapsedRealtime();
                        send("screendump",new JSONObject().put("filename",ppm.getPath()));
                        display(ppm);
                        Files.move(ppm.toPath(),dir.resolve("latest.ppm"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                        frames++;spent+=SystemClock.elapsedRealtime()-before;
                        if(before-interval>=30000){
                            android.util.Log.i("WavesVM","interval_ms="+(before-interval)+" frames="+frames+" capture_ms="+spent);
                            interval=before;frames=spent=0;
                        }
                        if(!firstFrame){android.util.Log.i("WavesVM","frame bytes="+Files.size(dir.resolve("latest.ppm")));firstFrame=true;}
                    }
                    if(!ready)Thread.sleep(1200);
                }
                throw new IOException("unexpected VM exit");
            }
        }finally{
            if(!released&&p.isAlive())p.destroy();
            if(!released)try(BufferedReader errors=new BufferedReader(new FileReader(new File(getCacheDir(),"errors")))){
                for(int n=0;n<4;n++){String error=errors.readLine();if(error==null)break;android.util.Log.e("WavesVM",error);}
            }
        }
    }
}
