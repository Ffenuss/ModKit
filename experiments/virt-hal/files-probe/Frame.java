package dev.modkit.frame;
import android.app.*;
import android.os.*;
import android.util.Log;
import android.content.*;
import android.view.accessibility.*;
import android.graphics.Rect;
public final class Frame extends Instrumentation {
  final String c="dev.modkit.waveskit.control",g="dev.modkit.waveskit.game";
  UiAutomation ui;
  String target;
  void mark(String s){Log.i("WaveProof",s);}
  public void onCreate(Bundle b){super.onCreate(b);start();}
  AccessibilityNodeInfo visit(AccessibilityNodeInfo n,String t,int depth){
    if(n==null||depth>22||!target.contentEquals(String.valueOf(n.getPackageName())))return null;
    if(n.isVisibleToUser()&&(t.equalsIgnoreCase(String.valueOf(n.getText()))||t.equalsIgnoreCase(String.valueOf(n.getClassName()))||t.equalsIgnoreCase(String.valueOf(n.getContentDescription()))))return n;
    for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo r=visit(n.getChild(i),t,depth+1);if(r!=null)return r;}
    return null;
  }
  public static final class Entry extends Activity {
    protected void onCreate(Bundle b){
      super.onCreate(b);setTurnScreenOn(true);setShowWhenLocked(true);
      getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
      setContentView(new android.widget.TextView(this));
    }
  }
  void prepareDisplay(){
    KeyguardManager keyguard=getContext().getSystemService(KeyguardManager.class);
    for(int i=0;i<20;i++){
      boolean ds=keyguard.isDeviceSecure(),ks=keyguard.isKeyguardSecure();
      mark("deviceSecure="+ds+" keyguardSecure="+ks+" deviceLocked="+keyguard.isDeviceLocked()+" keyguardLocked="+keyguard.isKeyguardLocked());
      if(!ds&&!ks)break;
      SystemClock.sleep(8000);
    }
    if(keyguard.isDeviceSecure()||keyguard.isKeyguardSecure())throw new AssertionError("secure guest: stop");
    Activity entry=startActivitySync(new Intent(getContext(),Entry.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    for(int i=0;i<90&&!entry.hasWindowFocus();i++)SystemClock.sleep(1000);
    mark("entry focus="+entry.hasWindowFocus());
    if(!entry.hasWindowFocus()||keyguard.isDeviceSecure()||keyguard.isKeyguardSecure())throw new AssertionError("entry not ready or secure");
    mark("keyguard="+keyguard.isKeyguardLocked());
    if(keyguard.isKeyguardLocked()){
      runOnMainSync(()->keyguard.requestDismissKeyguard(entry,new KeyguardManager.KeyguardDismissCallback(){
        public void onDismissSucceeded(){mark("guest nonsecure dismissal confirmed");}
        public void onDismissError(){mark("dismiss error");}
        public void onDismissCancelled(){mark("dismiss cancelled");}
      }));
      for(int i=0;i<150&&keyguard.isKeyguardLocked();i++){
        if(i%20==0)mark("pending framework dismissal focus="+entry.hasWindowFocus()+" secure="+keyguard.isKeyguardSecure());
        SystemClock.sleep(1000);
      }
    }
    if(keyguard.isKeyguardLocked())throw new AssertionError("guest still locked");
    android.os.storage.StorageManager sm=getContext().getSystemService(android.os.storage.StorageManager.class);
    boolean mounted=false;
    for(int k=0;k<60&&!mounted;k++){
      for(android.os.storage.StorageVolume v:sm.getStorageVolumes())
        if("4D4B-0001".equalsIgnoreCase(v.getUuid())&&Environment.MEDIA_MOUNTED.equals(v.getState()))mounted=true;
      if(!mounted)SystemClock.sleep(1500);
    }
    if(!mounted)throw new AssertionError("public volume not ready");
    mark("public volume available");
    Intent files=getContext().getPackageManager().getLaunchIntentForPackage(target);
    if(files==null)throw new AssertionError("Files not launchable");
    mark("Files "+files.getComponent());
    runOnMainSync(()->entry.startActivity(files));
  }
  void diagnostic(AccessibilityNodeInfo n,int d){
    if(n==null||d>17)return;
    if(n.getText()!=null||n.getContentDescription()!=null)mark("system window "+n.getViewIdResourceName()+" "+n.getText()+" desc="+n.getContentDescription());
    for(int i=0;i<Math.min(n.getChildCount(),8);i++)diagnostic(n.getChild(i),d+1);
  }
  AccessibilityNodeInfo find(String t){
    int tries=0;
    long end=SystemClock.elapsedRealtime()+60000;
    while(SystemClock.elapsedRealtime()<end){
      AccessibilityNodeInfo n=visit(ui.getRootInActiveWindow(),t,0);
      if(n!=null && n.refresh() && n.isVisibleToUser() && n.isEnabled()){
        Rect rect=new Rect();n.getBoundsInScreen(rect);
        if(rect.height()>=18&&rect.width()>0)return n;
      }
      if(++tries%6==0){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();
        mark("await "+t+" root="+(root==null?"none":root.getPackageName()));
        if(root!=null && "android".contentEquals(String.valueOf(root.getPackageName()))) diagnostic(root,0);
        if(t.startsWith("Создать")||t.equals("Сохранить")||t.equals("К профилям")||t.equals("Усиление")||t.startsWith("Запустить")){
          AccessibilityNodeInfo scroll=visit(root,"android.widget.ScrollView",0);
          if(scroll!=null&&scroll.isScrollable())scroll.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        }
      }
      SystemClock.sleep(800);
    }
    throw new AssertionError("missing "+target+" "+t);
  }
  void click(String t){
    AccessibilityNodeInfo n=find(t);
    while(n!=null&&!n.isClickable())n=n.getParent();
    if(n==null||!target.equals(String.valueOf(n.getPackageName()))||!n.isEnabled()||!n.isVisibleToUser())throw new AssertionError("not actionable "+t);
    // Android may return false after the accessibility IPC timeout even when
    // the app receives the event. Never replay. Assert the resulting UI.
    boolean ack=n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    mark("sent "+t+" ack="+ack);
    SystemClock.sleep(1200);
  }

  boolean advance(AccessibilityNodeInfo node,int depth){
    if(node==null||depth>17||!target.contentEquals(String.valueOf(node.getPackageName())))return false;
    if(node.isVisibleToUser()&&node.isScrollable()&&String.valueOf(node.getClassName()).contains("RecyclerView")
        &&node.getViewIdResourceName()!=null&&node.getViewIdResourceName().endsWith("/dir_list")
        &&node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))return true;
    for(int i=0;i<node.getChildCount();i++)if(advance(node.getChild(i),depth+1))return true;
    return false;
  }
  void reveal(){
    for(int k=0;k<14;k++){
      AccessibilityNodeInfo root=ui.getRootInActiveWindow();
      if(visit(root,"WAVES.APK",0)!=null&&visit(root,"MANAGER.APK",0)!=null)return;
      if(visit(root,"Files on WAVES",0)!=null||visit(root,"WAVES",0)!=null){
        if(!advance(root,0)){
          android.util.DisplayMetrics dm=getContext().getResources().getDisplayMetrics();
          int x=dm.widthPixels/2,h=dm.heightPixels;
          long t=SystemClock.uptimeMillis();
          for(int i=0;i<=10;i++){
            android.view.MotionEvent e=android.view.MotionEvent.obtain(t,SystemClock.uptimeMillis(),i==0?0:i==10?1:2,x,h*(0.8f-0.05f*i),0);
            e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            ui.injectInputEvent(e,true);e.recycle();SystemClock.sleep(45);
          }
        }
      }
      SystemClock.sleep(2500);
    }
  }
  public void onStart(){
    int code=Activity.RESULT_CANCELED;
    try{
      mark("instrumentation entered");
      target="com.android.documentsui";
      prepareDisplay();
      ui=getUiAutomation();mark("automation ready");
      for(int k=0;k<45;k++){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();
        if(visit(root,"WAVES",0)!=null)break;
        if(visit(root,"Show roots",0)!=null){click("Show roots");break;}
        if(visit(root,"Show navigation drawer",0)!=null){click("Show navigation drawer");break;}
        SystemClock.sleep(1800);
      }
      click("WAVES");
      reveal();find("MANAGER.APK");find("WAVES.APK");
      mark("DocumentsUI shows both APKs");
      click("MANAGER.APK");
      target="com.android.packageinstaller";
      SystemClock.sleep(15000);
      diagnostic(ui.getRootInActiveWindow(),0);
      find("Install");
      mark("visible PackageInstaller confirmation");
      code=Activity.RESULT_OK;
    }catch(Throwable e){Log.e("WaveProof","failed",e);if(ui!=null)diagnostic(ui.getRootInActiveWindow(),0);}
    finally{finish(code,new Bundle());}
  }
}