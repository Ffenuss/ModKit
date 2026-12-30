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
    if(n.isVisibleToUser()&&(t.equals(String.valueOf(n.getText()))||t.equals(String.valueOf(n.getClassName()))||t.equals(String.valueOf(n.getContentDescription()))))return n;
    for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo r=visit(n.getChild(i),t,depth+1);if(r!=null)return r;}
    return null;
  }
  AccessibilityNodeInfo find(String t){
    long end=SystemClock.elapsedRealtime()+60000;
    while(SystemClock.elapsedRealtime()<end){
      AccessibilityNodeInfo n=visit(ui.getRootInActiveWindow(),t,0);
      if(n!=null)return n;
      SystemClock.sleep(800);
    }
    throw new AssertionError("missing "+target+" "+t);
  }
  void click(String t){
    AccessibilityNodeInfo n=find(t);
    while(n!=null&&!n.isClickable())n=n.getParent();
    if(n==null||!target.equals(String.valueOf(n.getPackageName()))||!n.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError(t);
    mark("clicked "+t); SystemClock.sleep(1200);
  }
  void state(int h,String stage){
    String t="Волна 1 · здоровье "+h;
    find(t); mark(stage+" "+t);SystemClock.sleep(11000);
  }
  public void onStart(){
    int code=Activity.RESULT_CANCELED;
    try{
      ui=getUiAutomation();
      target=c;
      getContext().startActivity(new Intent().setClassName(c,c+".Control").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      click("Открыть Волны");click("Играть без профиля");target=g;
      click("Удар");state(20,"original");
      click("Закрыть оригинал");target=c;click("Создать A");
      Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"Morning");
      if(!find("android.widget.EditText").performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b))throw new AssertionError("name");
      click("Усиление");
      AccessibilityNodeInfo bar=find("android.widget.SeekBar");
      AccessibilityNodeInfo.RangeInfo range=bar.getRangeInfo();
      Bundle pct=new Bundle();
      pct.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,(range.getMin()+range.getMax())/2f);
      if(!bar.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),pct))throw new AssertionError("progress");
      find("Урон · 150%, диапазон 100–200%");
      click("Сохранить");click("Запустить A · Morning");target=g;
      click("Удар");state(15,"profile");
      click("К профилям");target=c;click("Играть без профиля");target=g;
      state(20,"return");code=Activity.RESULT_OK;
    }catch(Throwable e){Log.e("WaveProof","failed",e);}
    finally{finish(code,new Bundle());}
  }
}