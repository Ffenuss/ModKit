package dev.modkit.fixture;

import android.os.Process;
import android.os.UserManager;
import android.util.Log;

/** Dedicated emulator fixture. Both profiles run exactly this Activity. */
public class ProfileGame extends GameActivity {
    public static final class Configured extends ProfileGame {
        @Override protected float stateTextSize() { return getIntent().getIntExtra("textSp", 19); }
    }

    @Override protected boolean acceptSession() {
        boolean work = getSystemService(UserManager.class).isManagedProfile();
        String identity = "uid=" + Process.myUid() + " pid=" + Process.myPid()
                + " work=" + work + " dir=" + getDataDir();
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
