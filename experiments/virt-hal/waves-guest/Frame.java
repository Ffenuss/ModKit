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
    runOnMainSync(()->entry.startActivity(new Intent().setClassName(c,c+".Control")));
  }
  void diagnostic(AccessibilityNodeInfo n,int d){
    if(n==null||d>6)return;
    if(n.getText()!=null)mark("system window "+n.getViewIdResourceName()+" "+n.getText());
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
  void state(int h,String stage){
    String t="Волна 1 · здоровье "+h;
    find(t); SystemClock.sleep(3500);find(t);mark(stage+" "+t);SystemClock.sleep(16000);
  }
  String command(String command) throws java.io.IOException {
    try(java.io.InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command))){
      return new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).trim();
    }
  }
  void cold() throws java.io.IOException {
    for(String own:new String[]{g,c}){
      command("am force-stop --user 0 "+own);
      if(!command("pidof "+own).isEmpty())throw new AssertionError("still running "+own);
    }
    mark("both processes stopped");
    target=c;
    command("am start --user 0 -n "+c+"/.Control");
    click("Открыть Волны");
  }
  public void onStart(){
    int code=Activity.RESULT_CANCELED;
    try{
      ui=getUiAutomation();
      target=c;
      SharedPreferences phase=getContext().getSharedPreferences("vm",0);
      mark("CE saved="+phase.getBoolean("saved",false));
      prepareDisplay();
      if(phase.getBoolean("saved",false)){
        mark("second boot");
        click("Открыть Волны");
        click("Запустить A · Morning");target=g;
        state(15,"persisted");
        click("К профилям");target=c;click("Играть без профиля");target=g;
        state(20,"restored");
        code=Activity.RESULT_OK;
        return;
      }
      click("Открыть Волны");click("Играть без профиля");target=g;
      find("Волна 1 · здоровье 30");mark("original ready");SystemClock.sleep(6500);click("Удар");state(20,"original");
      click("Закрыть оригинал");target=c;SystemClock.sleep(4500);click("Создать A");
      Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"Morning");
      mark("name ack="+find("android.widget.EditText").performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b));find("Morning");
      click("Усиление");
      for(int k=0;k<15&&!find("Усиление").isChecked();k++)SystemClock.sleep(400);
      if(!find("Усиление").isChecked())throw new AssertionError("disabled");
      AccessibilityNodeInfo bar=find("android.widget.SeekBar");
      AccessibilityNodeInfo.RangeInfo range=bar.getRangeInfo();
      Bundle pct=new Bundle();
      pct.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,(range.getMin()+range.getMax())/2f);
      mark("progress ack="+bar.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),pct));
      find("Урон · 150%, диапазон 100–200%");
      SystemClock.sleep(4500);click("Сохранить");click("Запустить A · Morning");target=g;
      find("Волна 1 · здоровье 30");click("Удар");state(15,"profile");
      cold();
      click("Запустить A · Morning"); target=g;
      state(15,"reopened");
      click("К профилям");target=c;click("Играть без профиля");target=g;
      state(20,"return");if(!phase.edit().putBoolean("saved",true).commit())throw new AssertionError("phase");code=Activity.RESULT_OK;
    }catch(Throwable e){Log.e("WaveProof","failed",e);}
    finally{finish(code,new Bundle());}
  }
}