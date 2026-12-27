package dev.modkit.reader;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import dev.modkit.DisplayReceiver;

public class Reader extends Activity {
    public static final class Configured extends Reader {}
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        boolean night = this instanceof Configured;
        if (night) {
            try {
                if (!DisplayReceiver.accepts(this)) { finish(); return; }
            } catch (Exception invalid) { finish(); return; }
        }
        int count = 0;
        if (night) {
            var state = getSharedPreferences("reader-state", MODE_PRIVATE);
            count = state.getInt("confirmed", 0) + 1;
            if (!state.edit().putInt("confirmed", count).commit()) { finish(); return; }
        }
        boolean sepia = night && "sepia".equals(getIntent().getStringExtra("theme"));
        TextView page = new TextView(this);
        page.setGravity(android.view.Gravity.CENTER);
        int size = night ? getIntent().getIntExtra("textSp", 0) : 24;
        page.setTextSize(size);
        page.setBackgroundColor(sepia ? 0xffefdab1 : night ? 0xff101826 : 0xfffaf8ef);
        page.setTextColor(night && !sepia ? 0xffe0eaff : 0xff202020);
        page.setText((sepia ? "Reader · Sepia" : night ? "Reader · Night" : "Reader · Day") + " · " + size + "sp");
        setContentView(page);
        if (night) android.util.Log.i("OwnedProfile", "Reader theme=" + getIntent().getStringExtra("theme") + " size=" + size + " digest=" +
                getIntent().getStringExtra("profile") + " uid=" + android.os.Process.myUid() + " count=" + count);
    }
}
