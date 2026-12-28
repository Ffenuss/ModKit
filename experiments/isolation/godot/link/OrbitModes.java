package dev.modkit.orbit;
import org.godotengine.godot.Godot;
import org.godotengine.godot.plugin.*;
import dev.modkit.orbitlinked.Play;
public final class OrbitModes extends GodotPlugin {
    public OrbitModes(Godot g){super(g);}
    public String getPluginName(){return "OrbitModes";}
    @UsedByGodot public String selectedSlot(){
        android.app.Activity a=getActivity();
        return a instanceof Play ? a.getIntent().getStringExtra("store") : "original";
    }
    @UsedByGodot public int selectedRadius(){
        android.app.Activity a=getActivity();
        if(a==null)return 0;
        return a instanceof Play ? a.getIntent().getIntExtra("radius",0) : 27;
    }
}