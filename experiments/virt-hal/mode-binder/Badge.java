package dev.modkit.mode;
import android.app.Activity;
import android.os.*;
import android.widget.TextView;
public final class Badge extends Activity {
    public void onCreate(Bundle b){
        super.onCreate(b);
        TextView label=new TextView(this);
        label.setTextSize(26);setContentView(label);
        label.post(new Runnable(){public void run(){
            if(isDestroyed())return;
            label.setText(Channel.DISPLAY.state(SystemClock.elapsedRealtime()));
            label.postDelayed(this,150);
        }});
    }
}