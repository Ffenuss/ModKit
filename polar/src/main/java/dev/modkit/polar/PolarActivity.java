package dev.modkit.polar;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import dev.modkit.practice.PolarTrack;
import dev.modkit.practice.PracticeSpec;

/** Ordinary launcher. It never reads settings or state from the isolated session. */
public final class PolarActivity extends Activity {
    private Route route = new Route();
    private PolarTrack track;
    private TextView counter;
    private Button drive;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        page.setPadding(pad, pad * 3, pad, pad);
        TextView title = new TextView(this);
        title.setText("Полярный рейс");
        title.setTextSize(28);
        page.addView(title);
        track = new PolarTrack(this);
        page.addView(track, -1, pad * 6);
        counter = new TextView(this);
        counter.setTextSize(20);
        counter.setPadding(0,pad,0,pad);
        page.addView(counter);
        drive = new Button(this);
        drive.setAllCaps(false);
        drive.setText("Проехать 2 км");
        drive.setOnClickListener(v -> { route.drive(false); refresh(); });
        page.addView(drive);
        Button reset = new Button(this);
        reset.setAllCaps(false);
        reset.setText("Новый рейс");
        reset.setOnClickListener(v -> { route = new Route(); refresh(); });
        page.addView(reset);
        scroll.addView(page);
        setContentView(scroll);
        refresh();
    }

    private void refresh() {
        int km = route.distance();
        boolean finished = km == PracticeSpec.FINISH;
        counter.setText((finished ? "Финиш" : "Маршрут") + " · " + km + " из 20 км");
        drive.setEnabled(!finished);
        track.update(km, false);
    }
}
