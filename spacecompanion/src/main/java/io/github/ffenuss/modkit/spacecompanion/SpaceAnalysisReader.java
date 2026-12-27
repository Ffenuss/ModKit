package io.github.ffenuss.modkit.spacecompanion;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.net.Uri;
import android.os.Build;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONObject;

/** The analysis channel does not feed the runtime or the legacy catalog. */
final class SpaceAnalysisReader {
    private static final String[] PUBLISHERS = {
        "io.github.ffenuss.modkit.test", "io.github.ffenuss.modkit"
    };

    static final class Profile {
        final String publisher, pkg, hash, engines;
        final long version;
        final int count, candidates;
        final boolean partial;

        Profile(String publisher, JSONObject json) throws Exception {
            this.publisher = publisher;
            pkg = json.getString("packageName");
            version = json.getLong("versionCode");
            count = json.getInt("apkCount");
            candidates = json.getInt("candidates");
            hash = json.getString("artifactSha256");
            engines = json.getString("engineSummary");
            partial = json.getBoolean("partial");
            if (pkg.length() > 255 || !pkg.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+") ||
                    version < 0 || count < 1 || candidates < 0 || !hash.matches("[0-9a-f]{64}") ||
                    engines.length() > 512) throw new IOException("Malformed analysis profile");
        }

        boolean same(Profile other) {
            return other != null && publisher.equals(other.publisher) && pkg.equals(other.pkg) &&
                version == other.version && count == other.count && hash.equals(other.hash);
        }
    }

    @SuppressWarnings("deprecation")
    static Profile load(Context context) {
        PackageManager pm = context.getPackageManager();
        try {
            Profile selected = null;
            for (String publisher : PUBLISHERS) {
                if (pm.checkSignatures(context.getPackageName(), publisher) != PackageManager.SIGNATURE_MATCH)
                    continue;
                String authority = publisher + ".space-menu";
                ProviderInfo provider = pm.resolveContentProvider(authority, 0);
                if (provider == null || !publisher.equals(provider.packageName)) return null;
                Uri uri = new Uri.Builder().scheme("content").authority(authority).appendPath("analysis").build();
                JSONObject json = new JSONObject(new String(SpaceCatalogReader.readUri(context, uri),
                    StandardCharsets.UTF_8));
                if (!"modkit.space.analysis.v1".equals(json.getString("schema")) ||
                        !"none".equals(json.getString("backend"))) return null;
                if (!json.getBoolean("selected")) continue;
                if (selected != null) return null;
                selected = new Profile(publisher, json);
            }
            return selected;
        } catch (Exception unavailable) {
            return null;
        }
    }

    private static void add(Map<String, String> members, String path) throws Exception {
        File file = new File(path);
        if (members.put(file.getName(), SpaceCatalogReader.fileFingerprint(file)) != null)
            throw new IOException("Duplicate APK member");
    }

    @SuppressWarnings("deprecation")
    static boolean verifies(Context context, Profile expected) {
        try {
            if (!expected.same(load(context))) return false;
            PackageManager pm = context.getPackageManager();
            PackageInfo info = SpaceCatalogReader.packageInfo(pm, expected.pkg);
            long version = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            ApplicationInfo app = info.applicationInfo;
            if (version != expected.version || app == null || app.sourceDir == null ||
                    !expected.pkg.equals(info.packageName) ||
                    expected.count != 1 + (app.splitSourceDirs == null ? 0 : app.splitSourceDirs.length))
                return false;
            Map<String, String> members = new HashMap<>();
            add(members, app.sourceDir);
            if (app.splitSourceDirs != null) {
                for (String path : app.splitSourceDirs) {
                    if (Thread.currentThread().isInterrupted()) return false;
                    add(members, path);
                }
            }
            if (!expected.hash.equals(AnalysisIdentity.combine(members))) return false;
            PackageInfo latest = SpaceCatalogReader.packageInfo(pm, expected.pkg);
            Intent intent = pm.getLaunchIntentForPackage(expected.pkg);
            return latest.lastUpdateTime == info.lastUpdateTime && expected.same(load(context)) &&
                intent != null && intent.getComponent() != null &&
                expected.pkg.equals(intent.getComponent().getPackageName());
        } catch (Exception unavailable) {
            return false;
        }
    }
}
