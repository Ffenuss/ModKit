package dev.modkit.indexprobe;
import android.app.Activity;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.nio.file.*;
import java.util.concurrent.*;
import java.io.*;
public final class Viewer extends Activity {
    private SurfaceView view;
    private final CountDownLatch click = new CountDownLatch(1);
    // One-button bridge. No touch injection into other packages.
    static void tap(android.app.Instrumentation test) throws Exception {
        copyFrame(dir,n,false);
        if(n>=2)copyFrame(dir,n,true);
    }
    // This BSP's Android scanout has BGR byte order (see calibration run).
    // Retain a separate unconverted Surface readback before presentation.
    static void copyFrame(java.nio.file.Path dir,int n,boolean bgr) throws Exception {
        Viewer v=current;
        if(v==null) throw new IOException("viewer closed");
        int[] xy=new int[2];
        test.runOnMainSync(()->{
            v.view.getLocationOnScreen(xy);
            xy[0]+=v.view.getWidth()/2;
            xy[1]+=v.view.getHeight()/2;
        });
        long t=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,xy[0],xy[1],0);
            e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            try{test.sendPointerSync(e);}finally{e.recycle();}
            SystemClock.sleep(70);
        }
        if(!v.click.await(3,TimeUnit.SECONDS))throw new IOException("no host tap");
    }
    static volatile Viewer current;
    public void onCreate(Bundle b) {
        super.onCreate(b);
        view=new SurfaceView(this);
        view.getHolder().setFormat(PixelFormat.RGBA_8888);
        view.setOnClickListener(x->click.countDown());
        setContentView(view);
        current=this;
    }
    protected void onDestroy(){if(current==this)current=null;super.onDestroy();}
    static void present(java.nio.file.Path dir,int n) throws Exception {
        Viewer v=current;
        if(v==null) throw new IOException("no viewer");
        byte[] data=Files.readAllBytes(dir.resolve("scan"+n+".ppm"));
        int offset=0;
        for(int i=0;i<3;i++){while(offset<100&&data[offset++]!=10){}}
        String[] fields=new String(data,0,offset,"US-ASCII").trim().split("\\s+");
        if(fields.length!=4||!fields[0].equals("P6")||!fields[3].equals("255"))throw new IOException("ppm");
        int w=Integer.parseInt(fields[1]),h=Integer.parseInt(fields[2]);
        if(w<1||h<1||w>1920||h>1920||data.length!=offset+w*h*3)throw new IOException("size");
        int[] pixels=new int[w*h];
        for(int i=0;i<pixels.length;i++){
            int x=data[offset++]&255,y=data[offset++]&255,z=data[offset++]&255;
            pixels[i]=bgr?Color.rgb(z,y,x):Color.rgb(x,y,z);
        }
        Bitmap src=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        v.runOnUiThread(()->v.view.getHolder().setFixedSize(w,h));
        Surface surface=v.view.getHolder().getSurface();
        for(int t=0;t<20;t++){
            Thread.sleep(80);
            if(!surface.isValid())continue;
            Canvas canvas=surface.lockCanvas(null);
            boolean right=canvas.getWidth()==w&&canvas.getHeight()==h;
            try {if(right)canvas.drawBitmap(src,null,new Rect(0,0,w,h),null);}
            finally{surface.unlockCanvasAndPost(canvas);}
            if(!right)continue;
            Bitmap dst=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            CountDownLatch done=new CountDownLatch(1);
            int[] status={-1};
            PixelCopy.request(surface,dst,r->{status[0]=r;done.countDown();},new Handler(Looper.getMainLooper()));
            if(!done.await(2,TimeUnit.SECONDS)||status[0]!=PixelCopy.SUCCESS)throw new IOException("copy "+status[0]);
            int[] actual=new int[w*h];dst.getPixels(actual,0,w,0,0,w,h);
            String sample="";
            int diff=0;
            for(int i=0;i<pixels.length;i++)if(actual[i]!=pixels[i]){if(diff++==0)sample=" first="+Integer.toHexString(pixels[i])+"/"+Integer.toHexString(actual[i]);}
            try(FileWriter out=new FileWriter(dir.resolve("copies").toFile(),true)){
                out.write((bgr?"SurfaceRGB ":"PixelCopy ")+n+" "+w+"x"+h+" mismatch="+diff+sample+"\n");
            }
            if(bgr){
                byte[] rgb=new byte[3*w*h];int k=0;
                for(int c:actual){rgb[k++]=(byte)Color.red(c);rgb[k++]=(byte)Color.green(c);rgb[k++]=(byte)Color.blue(c);}
                Files.write(dir.resolve("visible"+n+".rgb"),rgb);
            }
            src.recycle();dst.recycle();return;
        }
        throw new IOException("surface not ready");
    }
}