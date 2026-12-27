package io.github.ffenuss.modkit.space;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import java.util.List;

/** Shared by the host and both receivers. No hidden APIs or assumptions about numeric user IDs. */
public final class ManagedProfile {
    private ManagedProfile() {}

    public static boolean current(Context context) {
        try {
            UserManager users = context.getSystemService(UserManager.class);
            if (users == null || !users.isUserUnlocked()) return false;
            if (Build.VERSION.SDK_INT >= 30) return users.isManagedProfile();
            if (!context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS)) return false;
            // LauncherApps.getProfiles (API 26): a managed caller sees only itself,
            // otherwise the same list as UserManager. Reject ambiguous or changing groups.
            LauncherApps launcher = context.getSystemService(LauncherApps.class);
            if (launcher == null) return false;
            UserHandle self = Process.myUserHandle();
            List<UserHandle> group = users.getUserProfiles();
            List<UserHandle> visible = launcher.getProfiles();
            return group.size() == 2 && group.contains(self) && visible.size() == 1 &&
                    self.equals(visible.get(0)) && group.equals(users.getUserProfiles()) &&
                    visible.equals(launcher.getProfiles());
        } catch (SecurityException denied) {
            return false;
        }
    }
}
