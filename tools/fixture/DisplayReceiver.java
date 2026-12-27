package dev.modkit;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.UserManager;
import io.github.ffenuss.modkit.space.DisplayContract;
import java.io.FileInputStream;
import java.security.MessageDigest;
import java.util.Locale;

public final class DisplayReceiver {
    private DisplayReceiver() {}

    public static boolean accepts(Activity activity) throws Exception {
        if (!activity.getSystemService(UserManager.class).isManagedProfile()) return false;
        String host = "io.github.ffenuss.modkit.test";
        String pkg = activity.getPackageName();
        PackageManager pm = activity.getPackageManager();
        if (pm.checkSignatures(host, pkg) != PackageManager.SIGNATURE_MATCH ||
                !host.equals(pm.getPermissionInfo(DisplayContract.PERMISSION, 0).packageName)) return false;
        var endpoint = pm.getActivityInfo(activity.getComponentName(), PackageManager.GET_META_DATA);
        var info = pm.getPackageInfo(pkg, 0);
        var metadata = endpoint.metaData.getString(DisplayContract.META);
        if (info.getLongVersionCode() != 1) return false;
        var contract = pkg.equals(DisplayContract.GAME.pkg) ? DisplayContract.GAME : DisplayContract.READER;
        if (!contract.endpoint.equals(endpoint.name) || !DisplayContract.PERMISSION.equals(endpoint.permission)
                || info.applicationInfo.splitSourceDirs != null && info.applicationInfo.splitSourceDirs.length > 0)
            return false;
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (FileInputStream input = new FileInputStream(activity.getApplicationInfo().sourceDir)) {
            byte[] buffer = new byte[16384];
            int n;
            while ((n = input.read(buffer)) != -1) digest.update(buffer, 0, n);
        }
        StringBuilder hash = new StringBuilder();
        for (byte b : digest.digest()) hash.append(String.format(Locale.ROOT, "%02x", b & 255));
        var extras = activity.getIntent().getExtras();
        if (extras == null) return false;
        Object supplied = contract == DisplayContract.READER
                ? DisplayContract.ReaderSettings.of(extras.get("theme"), extras.get("textSp"))
                : extras.get(contract.key);
        return contract.accepts(hash.toString(), extras.getString("profile"), supplied, metadata);
    }
}
