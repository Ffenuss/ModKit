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
  Activity launched;
  void prepareDisplay(){
    KeyguardManager keyguard=getContext().getSystemService(KeyguardManager.class);
    for(int i=0;i<20;i++){
      boolean ds=keyguard.isDeviceSecure(),ks=keyguard.isKeyguardSecure();
      mark("deviceSecure="+ds+" keyguardSecure="+ks+" deviceLocked="+keyguard.isDeviceLocked()+" keyguardLocked="+keyguard.isKeyguardLocked());
      if(!ds&&!ks)break;
      SystemClock.sleep(8000);
    }
    if(keyguard.isDeviceSecure()||keyguard.isKeyguardSecure())throw new AssertionError("secure guest: stop");
    Activity entry=launched=startActivitySync(new Intent(getContext(),Entry.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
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
    if(getContext().getSharedPreferences("vm",0).getBoolean("saved",false))return;
    android.os.storage.StorageManager sm=getContext().getSystemService(android.os.storage.StorageManager.class);
    // Keep Entry visible while vold recovers. A transient public mount can
    // disappear on the internal session's 20 s timeout or during rebind.
    int consecutive=0;
    for(int k=0;k<120&&consecutive<16;k++){
      boolean primary=false,external=false;
      for(android.os.storage.StorageVolume v:sm.getStorageVolumes()){
        if(!Environment.MEDIA_MOUNTED.equals(v.getState()))continue;
        if(v.isPrimary()&&v.isEmulated())primary=true;
        if("4D4B-0001".equalsIgnoreCase(v.getUuid()))external=true;
      }
      if(k%8==0)mark("volumes primary="+primary+" public="+external+" stable samples="+consecutive);
      consecutive=primary&&external?consecutive+1:0;
      if(consecutive<16)SystemClock.sleep(2000);
    }
    if(consecutive<16)throw new AssertionError("public or emulated volume unstable");
    mark("both volumes available");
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

  String hash(byte[] bytes)throws Exception{
    StringBuilder result=new StringBuilder();
    for(byte b:java.security.MessageDigest.getInstance("SHA-256").digest(bytes))result.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
    return result.toString();
  }
  void verify(String id,int version,String pin)throws Exception{
    android.content.pm.PackageInfo p=getContext().getPackageManager().getPackageInfo(id,android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
    android.content.pm.Signature[] signers=p.signingInfo.getApkContentsSigners();
    if(p.getLongVersionCode()!=version||signers.length!=1||!"1c66da6be4b40cfa94f56134c514a4f97bd8c6be8a6d84b4877e60846448ca45".equals(hash(signers[0].toByteArray())))throw new SecurityException(id);
    java.io.File file=new java.io.File(p.applicationInfo.sourceDir);
    if(!file.getPath().startsWith("/data/app/")||file.length()>4194304||!pin.equals(hash(java.nio.file.Files.readAllBytes(file.toPath()))))throw new SecurityException(id);
    mark("verified "+id+" "+pin);
  }
  AccessibilityNodeInfo toggle(AccessibilityNodeInfo n,int depth){
    if(n==null||depth>20||!"com.android.settings".contentEquals(String.valueOf(n.getPackageName())))return null;
    if(n.isCheckable()&&n.isVisibleToUser())return n;
    for(int k=0;k<n.getChildCount();k++){
      AccessibilityNodeInfo t=toggle(n.getChild(k),depth+1);if(t!=null)return t;
    }
    return null;
  }
  boolean enabled(){
    AccessibilityNodeInfo t=toggle(ui.getRootInActiveWindow(),0);
    for(int k=0;k<15&&t==null;k++){
      SystemClock.sleep(1200);
      t=toggle(ui.getRootInActiveWindow(),0);
    }
    if(t==null)throw new AssertionError("no checkable source control");
    mark("source "+t.getClassName()+" checked="+t.isChecked());
    return t.isChecked();
  }
  void installerReady(){
    long end=SystemClock.elapsedRealtime()+150000;
    while(SystemClock.elapsedRealtime()<end){
      AccessibilityNodeInfo r=ui.getRootInActiveWindow();
      if(visit(r,"Settings",0)!=null&&visit(r,"Files",0)!=null)return;
      if(visit(r,"Install",0)!=null||visit(r,"Done",0)!=null)return;
      SystemClock.sleep(1500);
    }
    throw new AssertionError("PackageInstaller did not show an actionable window");
  }
  void result(String id) throws Exception {
    long start=SystemClock.elapsedRealtime();
    String last="";
    while(SystemClock.elapsedRealtime()-start<150000){
      AccessibilityNodeInfo root=ui.getRootInActiveWindow();
      String pkg=root==null?"none":String.valueOf(root.getPackageName());
      boolean installed=false;
      try{
        getContext().getPackageManager().getPackageInfo(id,0);
        installed=true;
      }catch(android.content.pm.PackageManager.NameNotFoundException absent){}
      String status=pkg+" installed="+installed+" interactive="+getContext().getSystemService(android.os.PowerManager.class).isInteractive();
      if(!last.equals(status)){
        mark("result "+id+" "+status+" ms="+(SystemClock.elapsedRealtime()-start));
        last=status;
        if(target.equals(pkg))diagnostic(root,0);
      }
      if(installed && "com.android.documentsui".equals(pkg))return;
      if(visit(root,"Done",0)!=null){
        diagnostic(root,0);
        if(!installed)throw new AssertionError("installer finished without "+id);
        click("Done");return;
      }
      SystemClock.sleep(2000);
    }
    diagnostic(ui.getRootInActiveWindow(),0);
    throw new AssertionError("unresolved install "+id+" "+last);
  }
  void awaitSourceWindow(){
    long start=SystemClock.elapsedRealtime();
    do{
      AccessibilityNodeInfo root=ui.getRootInActiveWindow();
      if(root!=null&&target.contentEquals(String.valueOf(root.getPackageName()))){
        mark("Settings focus ms="+(SystemClock.elapsedRealtime()-start));
        return;
      }
      SystemClock.sleep(1500);
    }while(SystemClock.elapsedRealtime()-start<60000);
    throw new AssertionError("Settings failed to take focus");
  }
  void returnFiles(){
    boolean back=false;
    long start=SystemClock.elapsedRealtime();
    while(SystemClock.elapsedRealtime()-start<60000){
      AccessibilityNodeInfo root=ui.getRootInActiveWindow();
      String pkg=root==null?"":String.valueOf(root.getPackageName());
      if("com.android.documentsui".equals(pkg)){target=pkg;return;}
      if(!back&&"com.android.settings".equals(pkg)){
        target=pkg;
        if(visit(root,"Files",0)!=null&&visit(root,"Allow from this source",0)!=null){
          mark("return from Files source settings");
          back=true;
          ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
        }
      }
      SystemClock.sleep(1500);
    }
    diagnostic(ui.getRootInActiveWindow(),0);
    throw new AssertionError("Files not resumed");
  }
  boolean sourceChanged;
  void sourceDialog(){
    // Disposable CI guest only. Require Files attribution and both Android UI stages.
    find("Files");find("Settings");
    diagnostic(ui.getRootInActiveWindow(),0);
    click("Settings");
    target="com.android.settings";
    awaitSourceWindow();find("Allow from this source");
    find("Files");
    diagnostic(ui.getRootInActiveWindow(),0);
    if(enabled())throw new AssertionError("unexpected initial permission");
    sourceChanged=true;
    click("Allow from this source");
    SystemClock.sleep(3000);
    AccessibilityNodeInfo root=ui.getRootInActiveWindow();
    if(visit(root,"Allow from this source",0)!=null){
      SystemClock.sleep(6000);
      root=ui.getRootInActiveWindow();
      if(visit(root,"Allow from this source",0)!=null){
        if(!enabled())throw new AssertionError("source not enabled");
        click("Navigate up");
      }
    }
    target="com.android.packageinstaller";
  }
  void state(int h,String stage){
    String t="Волна 1 · здоровье "+h;
    find(t); SystemClock.sleep(3500);find(t);mark(stage+" "+t);SystemClock.sleep(16000);
  }


  void exercise() throws Exception{
    SharedPreferences phase=getContext().getSharedPreferences("vm",0);
    target=c;
    Activity entry=launched;
    if(!entry.hasWindowFocus()){
      getContext().startActivity(new Intent(getContext(),Entry.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }
    for(int i=0;i<60&&!entry.hasWindowFocus();i++)SystemClock.sleep(1000);
    if(!entry.hasWindowFocus())throw new AssertionError("no launch focus");
    mark("resumed Entry, opening control");
    runOnMainSync(()->entry.startActivity(new Intent().setClassName(c,c+".Control")));
    if(phase.getBoolean("saved",false)){
      mark("second boot");
      click("Открыть Волны");click("Запустить A · Morning");target=g;
      state(15,"persisted");
      click("К профилям");target=c;click("Играть без профиля");target=g;
      state(20,"restored");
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

    if(!phase.edit().putBoolean("saved",true).commit())throw new AssertionError("CE commit");
  }
  public void onStart(){
    int code=Activity.RESULT_CANCELED;
    try{
      mark("instrumentation entered");
      target="com.android.documentsui";
      prepareDisplay();
      ui=getUiAutomation();mark("automation ready");
      if(getContext().getSharedPreferences("vm",0).getBoolean("saved",false)){
      verify(c,1,"fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e");
      verify(g,2,"062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab");
        code=Activity.RESULT_OK;return;
      }
      for(int k=0;k<45;k++){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();
        if(visit(root,"WAVES",0)!=null)break;
        if(visit(root,"Show roots",0)!=null){click("Show roots");break;}
        if(visit(root,"Show navigation drawer",0)!=null){click("Show navigation drawer");break;}
        SystemClock.sleep(1800);
      }
      click("WAVES");
      click("APKS");find("MANAGER.APK");find("WAVES.APK");
      mark("DocumentsUI shows both APKs");
      click("MANAGER.APK");
      target="com.android.packageinstaller";
      installerReady();
      diagnostic(ui.getRootInActiveWindow(),0);
      sourceDialog();
      find("Install");
      mark("visible PackageInstaller confirmation");
      click("Install");
      result(c);
      verify(c,1,"fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e");
      returnFiles();click("WAVES.APK");
      target="com.android.packageinstaller";installerReady();find("Install");mark("game confirmation");click("Install");result(g);
      verify(g,2,"062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab");
      returnFiles();code=Activity.RESULT_OK;
    }catch(Throwable e){Log.e("WaveProof","failed",e);if(ui!=null)diagnostic(ui.getRootInActiveWindow(),0);}
    finally{
      if(sourceChanged)try{
        target="com.android.settings";
        getContext().startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:com.android.documentsui")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        awaitSourceWindow();find("Files");find("Allow from this source");
        if(getContext().getPackageManager().getPackageInfo("com.android.documentsui",0)==null)throw new AssertionError();
        if(enabled())click("Allow from this source");
        for(int k=0;k<15;k++){
          SystemClock.sleep(1800);
          if(!enabled())break;
        }
        if(enabled())throw new AssertionError("source still on");
        mark("Files source off");
      }catch(Throwable failure){Log.e("WaveProof","check Files source",failure);code=Activity.RESULT_CANCELED;}
      if(code==Activity.RESULT_OK)try{exercise();}catch(Throwable failure){
        Log.e("WaveProof","game failure",failure);code=Activity.RESULT_CANCELED;
      }
      finish(code,new Bundle());
    }
  }
}