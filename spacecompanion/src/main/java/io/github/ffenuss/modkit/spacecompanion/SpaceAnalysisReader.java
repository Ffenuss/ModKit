package io.github.ffenuss.modkit.spacecompanion;

import android.content.Context;
import dev.modkit.practice.PracticeSpec;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.net.Uri;
import android.os.Build;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import org.json.JSONArray;
import org.json.JSONObject;

/** Only a closed, opt-in practice preset is recognized. No arbitrary commands or code. */
final class SpaceAnalysisReader {
    private static final String[] PUBLISHERS = {
        "io.github.ffenuss.modkit.test", "io.github.ffenuss.modkit"
    };

    static final class Profile {
        final String publisher, pkg, hash, engines;
        final long version;
        final int count, candidates;
        final boolean partial, practice;
        final String preset;
        final PracticeSpec spec;
        final int initial;

        Profile(String publisher, JSONObject json) throws Exception {
            this.publisher = publisher;
            pkg = json.getString("packageName");
            version = json.getLong("versionCode");
            count = json.getInt("apkCount");
            candidates = json.getInt("candidates");
            hash = json.getString("artifactSha256");
            engines = json.getString("engineSummary");
            partial = json.getBoolean("partial");
            preset = json.optString("practicePreset", "");
            spec = PracticeSpec.match(pkg, version, preset);
            initial = PracticeSession.initial(pkg, version, preset, json.opt("practiceStart"));
            practice = initial >= 0;
            if (pkg.length() > 255 || !pkg.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+") ||
                    version < 0 || count < 1 || candidates < 0 || !hash.matches("[0-9a-f]{64}") ||
                    engines.length() > 512) throw new IOException("Malformed analysis profile");
        }

        boolean same(Profile other) {
            return other != null && publisher.equals(other.publisher) && pkg.equals(other.pkg) &&
                version == other.version && count == other.count && hash.equals(other.hash) &&
                initial == other.initial && preset.equals(other.preset);
        }
    }

    static final class Catalog {
        final List<Profile> profiles;
        final String error;
        final String focusId;

        Catalog(List<Profile> profiles, String error) {
            this(profiles, error, "");
        }

        Catalog(List<Profile> profiles, String error, String focusId) {
            this.focusId = focusId;
            this.profiles = Collections.unmodifiableList(new ArrayList<>(profiles));
            this.error = error;
        }

        boolean contains(Profile expected) {
            for (Profile record : profiles) if (expected.same(record)) return true;
            return false;
        }
    }

    private static JSONObject read(Context context, String authority, String path) throws Exception {
        Uri uri = new Uri.Builder().scheme("content").authority(authority).appendPath(path).build();
        return new JSONObject(new String(SpaceCatalogReader.readUri(context, uri), StandardCharsets.UTF_8));
    }

    private static Catalog fromPublisher(Context context, String publisher, String authority) throws Exception {
        JSONObject data;
        try {
            data = read(context, authority, "analysis-catalog");
        } catch (FileNotFoundException oldPublisher) {
            // Only a missing endpoint can indicate a v1 publisher. Never downgrade invalid JSON.
            JSONObject old = read(context, authority, "analysis");
            if (!"modkit.space.analysis.v1".equals(old.getString("schema")) ||
                    !"none".equals(old.getString("backend"))) throw new IOException("Unexpected legacy profile");
            return new Catalog(old.getBoolean("selected") ? Collections.singletonList(new Profile(publisher, old)) :
                    Collections.emptyList(), null);
        }
        if (!"modkit.space.catalog.v2".equals(data.getString("schema")) ||
                !"none".equals(data.getString("backend"))) throw new IOException("Unexpected catalog");
        JSONArray array = data.getJSONArray("profiles");
        if (array.length() > 32) throw new IOException("Too many profiles");
        HashSet<String> packages = new HashSet<>();
        HashSet<String> hashes = new HashSet<>();
        List<Profile> records = new ArrayList<>();
        for (int i = 0; i < array.length(); ++i) {
            Profile profile = new Profile(publisher, array.getJSONObject(i));
            if (!packages.add(profile.pkg) || !hashes.add(profile.hash))
                throw new IOException("Duplicate profile");
            records.add(profile);
        }
        String focus = data.optString("focusId", "");
        if (!focus.isEmpty() && !focus.matches("[0-9a-f-]{36}")) throw new IOException("Malformed focus ID");
        return new Catalog(records, null, focus);
    }

    @SuppressWarnings("deprecation")
    static Catalog catalog(Context context) {
        PackageManager pm = context.getPackageManager();
        try {
            Catalog records = new Catalog(Collections.emptyList(), null);
            for (String publisher : PUBLISHERS) {
                if (pm.checkSignatures(context.getPackageName(), publisher) != PackageManager.SIGNATURE_MATCH)
                    continue;
                String authority = publisher + ".space-menu";
                ProviderInfo provider = pm.resolveContentProvider(authority, 0);
                if (provider == null || !publisher.equals(provider.packageName))
                    throw new IOException("Unexpected analysis provider");
                Catalog incoming = fromPublisher(context, publisher, authority);
                if (incoming.profiles.isEmpty()) continue;
                if (!records.profiles.isEmpty()) return new Catalog(Collections.emptyList(),
                    "Две версии ModKit передают профили. Отзовите доступ в одной из них.");
                records = incoming;
            }
            return records;
        } catch (Exception unavailable) {
            return new Catalog(Collections.emptyList(), "Не удалось прочитать каталог. Обновите профили в ModKit.");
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
            if (!catalog(context).contains(expected)) return false;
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
            return latest.lastUpdateTime == info.lastUpdateTime && catalog(context).contains(expected) &&
                intent != null && intent.getComponent() != null &&
                expected.pkg.equals(intent.getComponent().getPackageName());
        } catch (Exception unavailable) {
            return false;
        }
    }
}
