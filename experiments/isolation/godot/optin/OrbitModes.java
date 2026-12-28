package dev.modkit.orbit;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import org.godotengine.godot.Godot;
import org.godotengine.godot.plugin.GodotPlugin;
import org.godotengine.godot.plugin.UsedByGodot;

// In-process v2 plugin. No intent or external component can select a slot.
public final class OrbitModes extends GodotPlugin {
    private volatile int radius;
    private boolean asked;
    public OrbitModes(Godot godot){super(godot);}
    @Override public String getPluginName(){return "OrbitModes";}
    @UsedByGodot public int selectedRadius(){return radius;}
    @UsedByGodot public void choose(){
        Activity a=getActivity();
        if(a==null)return;
        a.runOnUiThread(()->{
            if(asked || a.isFinishing() || a.isDestroyed())return;
            asked=true;
            try{
                String contract=a.getPackageManager().getApplicationInfo(a.getPackageName(),
                    PackageManager.GET_META_DATA).metaData.getString("dev.modkit.orbit.local");
                if(!"v1;radius:int:20,27,40:27;original=27;A=40;B=20".equals(contract)){
                    a.finish();return;
                }
                new AlertDialog.Builder(a).setTitle("Радиус цели · отдельный счёт")
                    .setItems(new String[]{"Оригинал · 27","A · 40","B · 20"},(d,i)->{
                        radius=new int[]{27,40,20}[i];
                    }).setNegativeButton("Отмена",(d,i)->a.finish())
                    .setOnCancelListener(d->a.finish()).show();
            }catch(Exception invalid){a.finish();}
        });
    }
}
