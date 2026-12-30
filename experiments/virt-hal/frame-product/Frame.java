package dev.modkit.frame;
import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.graphics.*;
import android.util.Log;
import android.opengl.EGL14;
public final class Frame extends Activity {
  public void onWindowFocusChanged(boolean focus){
    super.onWindowFocusChanged(focus);
    Log.i("GuestFrame","focus="+focus);
  }
  public boolean dispatchKeyEvent(KeyEvent event){
    Log.i("GuestFrame","key="+event.getKeyCode()+" phase="+event.getAction());
    return super.dispatchKeyEvent(event);
  }
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    Log.i("GuestFrame","create uid="+android.os.Process.myUid());
    try {
      android.opengl.EGLDisplay display=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
      int[] versions=new int[2];
      boolean ok=EGL14.eglInitialize(display,versions,0,versions,1);
      Log.i("GuestFrame","EGL init="+ok+" error="+Integer.toHexString(EGL14.eglGetError()));
      if(ok) EGL14.eglTerminate(display);
    } catch (RuntimeException ex) {Log.e("GuestFrame","egl",ex);}
    setContentView(new View(this) {
      int count;
      Paint paint=new Paint();
      public boolean onKeyDown(int key,KeyEvent e) {
        if(key==KeyEvent.KEYCODE_SPACE && e.getRepeatCount()==0)return performClick();
        return super.onKeyDown(key,e);
      }
      public boolean performClick(){
        super.performClick(); count++; invalidate();
        Log.i("GuestFrame","input="+count);return true;
      }
      {setClickable(true);setFocusableInTouchMode(true);requestFocus();}
      protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();
        c.drawColor(count%2==0?0xff175477:0xffa03457);
        paint.setColor(0xfffbcc42);
        c.drawCircle(w/2f,h/2f,Math.min(w,h)/5f,paint);
        paint.setColor(Color.WHITE);paint.setTextSize(w/14f);paint.setTextAlign(Paint.Align.CENTER);
        c.drawText("ModKit "+count,w/2f,h*.24f,paint);
        Log.i("GuestFrame","draw="+count+" size="+w+"x"+h+" hw="+c.isHardwareAccelerated());
      }
    });
  }
}