package dev.modkit.fixture;

import android.os.Process;
import android.os.UserManager;
import android.util.Log;
import java.io.FileInputStream;
import java.security.MessageDigest;
import java.util.Locale;

/** Dedicated emulator fixture. Both profiles run exactly this Activity. */
public class ProfileGame extends GameActivity {
    public static final class Configured extends ProfileGame {
        @Override protected float stateTextSize() { return 28f; }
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
        if (!"v1.large-text".equals(getIntent().getStringExtra("display"))) return false;
        try {
            String host = "io.github.ffenuss.modkit.test";
            if (getPackageManager().checkSignatures(host, getPackageName()) !=
                    android.content.pm.PackageManager.SIGNATURE_MATCH) return false;
            if (!host.equals(getPackageManager().getPermissionInfo(
                    host + ".permission.OWNED_DISPLAY", 0).packageName)) return false;
            if (getPackageManager().getPackageInfo(getPackageName(), 0).versionCode != 1) return false;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (FileInputStream input = new FileInputStream(getApplicationInfo().sourceDir)) {
                byte[] bytes = new byte[16384];
                int n;
                while ((n = input.read(bytes)) != -1) digest.update(bytes, 0, n);
            }
            StringBuilder key = new StringBuilder("v1.dev.modkit.fixture.1.");
            for (byte b : digest.digest()) key.append(String.format(Locale.ROOT, "%02x", b & 255));
            if (!key.toString().equals(profile)) {
                Log.i("OwnedProfile", identity + " rejected");
                return false;
            }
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
