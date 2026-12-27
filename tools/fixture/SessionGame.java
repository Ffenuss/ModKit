package dev.modkit.fixture;

import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import java.io.FileInputStream;
import java.security.MessageDigest;
import java.util.Locale;

/** Disposable SDK test build only. No external code is loaded. */
public final class SessionGame extends GameActivity {
    private void trace(String event) {
        android.util.Log.i("PairLifecycle", "pid=" + android.os.Process.myPid()
                + " uid=" + android.os.Process.myUid() + " " + event);
    }

    @Override public void onCreate(android.os.Bundle saved) {
        trace("create restored=" + (saved != null));
        super.onCreate(saved);
    }

    @Override protected void onResume() {
        super.onResume();
        trace("resumed");
    }

    @Override protected boolean acceptSession() {
        String original = "dev.modkit.fixture";
        try {
            PackageManager pm = getPackageManager();
            PackageInfo source = pm.getPackageInfo(original, 0);
            if (source.applicationInfo.uid == getApplicationInfo().uid ||
                    pm.checkSignatures(original, getPackageName()) != PackageManager.SIGNATURE_MATCH ||
                    (source.applicationInfo.splitSourceDirs != null && source.applicationInfo.splitSourceDirs.length != 0) || source.versionCode != 1)
                throw new SecurityException("Incompatible fixture");
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (FileInputStream in = new FileInputStream(source.applicationInfo.sourceDir)) {
                byte[] bytes = new byte[16384];
                int n;
                while ((n = in.read(bytes)) != -1) digest.update(bytes, 0, n);
            }
            StringBuilder id = new StringBuilder("v1." + original + ".1.");
            for (byte b : digest.digest()) id.append(String.format(Locale.ROOT, "%02x", b & 255));
            if (!id.toString().equals(getIntent().getStringExtra("profile")))
                throw new SecurityException("Wrong profile");
            android.content.SharedPreferences prefs = getSharedPreferences("session", MODE_PRIVATE);
            String key = id.toString();
            int launches = prefs.getInt(key, 0) + 1;
            trace("prior=" + (launches - 1));
            if (!prefs.edit().putInt(key, launches).commit()) throw new IllegalStateException();
            trace("committed=" + launches);
            setTitle("Session " + launches);
            return true;
        } catch (Exception failure) {
            android.util.Log.w("SessionGame", "Session refused", failure);
            return false;
        }
    }
}
