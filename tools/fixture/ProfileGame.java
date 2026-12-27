package dev.modkit.guide.game;

import android.os.Process;
import io.github.ffenuss.modkit.space.ManagedProfile;
import android.util.Log;

/** Dedicated emulator fixture. Both profiles run exactly this Activity. */
public class ProfileGame extends android.app.Activity {
    public static final class Configured extends ProfileGame {}
    private int health = 100;

    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        if (!acceptSession()) { finish(); return; }
        if (state != null) health = state.getInt("health", 100);
        boolean configured = this instanceof Configured;
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        android.widget.ScrollView screen = new android.widget.ScrollView(this);
        screen.setFillViewport(true);
        screen.setBackgroundColor(0xfff4f8f3);
        screen.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                var bars = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                        | android.view.WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        android.widget.LinearLayout body = new android.widget.LinearLayout(this);
        body.setOrientation(android.widget.LinearLayout.VERTICAL);
        body.setPadding(pad, pad, pad, pad);
        screen.addView(body);
        android.widget.TextView heading = new android.widget.TextView(this);
        heading.setText(configured ? "Настройки применены · крупный текст" : "Testgame · обычный запуск");
        heading.setTextSize(17);
        heading.setTextColor(0xff235646);
        body.addView(heading);
        android.widget.TextView status = new android.widget.TextView(this);
        status.setTextSize(configured ? getIntent().getIntExtra("textSp", 19) : 19);
        status.setPadding(0, pad, 0, pad);
        status.setTextColor(0xff142d24);
        Runnable render = () -> status.setText("Здоровье · " + health);
        render.run();
        body.addView(status);
        android.widget.Button hit = new android.widget.Button(this);
        hit.setText("Получить урон");
        hit.setOnClickListener(v -> { health = Math.max(0, health - 10); render.run(); });
        body.addView(hit);
        android.widget.Button reset = new android.widget.Button(this);
        reset.setText("Восстановить здоровье");
        reset.setOnClickListener(v -> { health = 100; render.run(); });
        body.addView(reset);
        android.widget.TextView hint = new android.widget.TextView(this);
        hint.setText(configured ? "Вернитесь в ModKit Старт, чтобы выбрать другой вариант."
                : "Откройте ModKit Старт, чтобы посмотреть пример с крупным текстом.");
        hint.setTextColor(0xff235646);
        hint.setTextSize(16);
        body.addView(hint);
        setContentView(screen);
        screen.requestApplyInsets();
    }

    @Override protected void onSaveInstanceState(android.os.Bundle state) {
        state.putInt("health", health);
        super.onSaveInstanceState(state);
    }

    private boolean acceptSession() {
        boolean work = ManagedProfile.current(this);
        String identity = "uid=" + Process.myUid() + " pid=" + Process.myPid()
                + " work=" + work;
        String profile = getIntent().getStringExtra("profile");
        if (!work) {
            Log.i("OwnedProfile", identity + " personal");
            return !(this instanceof Configured) && profile == null;
        }
        if (!(this instanceof Configured)) return profile == null;
        try {
            if (!dev.modkit.DisplayReceiver.accepts(this)) return false;
            android.content.SharedPreferences prefs = getSharedPreferences("owned", MODE_PRIVATE);
            int prior = prefs.getInt(profile, 0);
            if (!prefs.edit().putInt(profile, prior + 1).commit()) return false;
            Log.i("OwnedProfile", identity + " display=v1.large-text digest=" + profile + " prior=" + prior + " committed=" + (prior + 1));
            return true;
        } catch (Exception error) {
            Log.e("OwnedProfile", identity, error);
            return false;
        }
    }
}
