package dev.modkit.slots;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.widget.*;
import java.io.*;
import java.security.*;

public abstract class Screen extends Activity {
    // Only these four local save areas are exposed by the two bundled clients.
    protected static final String[] SLOTS={"A","B","C","D"};
    protected String target;
    protected String storageSuffix="";
    protected static boolean validIdentity(String token) {
        return token!=null && (token.equals("legacy") || token.matches("[0-9a-f]{32}"));
    }
    protected static final String CONTROL = "dev.modkit.slots.control";
    protected static final String CONTRACT = "v3";
    protected Schema schema;
    protected ComponentName endpoint() { return new ComponentName(target,target+".Variant"); }
    protected LinearLayout column;

    protected void onCreate(Bundle state) {
        super.onCreate(state);
        target=getPackageName();
        ScrollView scroll = new ScrollView(this);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(column);
        scroll.setOnApplyWindowInsetsListener((v,i) -> {
            v.setPadding(36, 36+i.getSystemWindowInsetTop(), 36, 36+i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(scroll);
    }

    protected TextView label(String s, int size) {
        TextView v = new TextView(this);
        v.setTextSize(size);
        v.setText(s);
        column.addView(v);
        return v;
    }

    protected void button(String title, Runnable action) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(title);
        b.setFilterTouchesWhenObscured(true);
        b.setOnClickListener(v -> action.run());
        column.addView(b);
    }

    protected long version() throws PackageManager.NameNotFoundException {
        return getPackageManager().getPackageInfo(target,0).getLongVersionCode();
    }

    protected static boolean allowedName(String name) {
        return name != null && name.matches("[A-Za-zА-Яа-яЁё0-9][A-Za-zА-Яа-яЁё0-9 _-]{0,19}") && name.equals(name.trim());
    }

    protected String signer(String pkg) throws Exception {
        SigningInfo s=getPackageManager().getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES).signingInfo;
        if (s==null || s.getApkContentsSigners().length!=1) throw new SecurityException();
        byte[] raw=s.getApkContentsSigners()[0].toByteArray();
        StringBuilder out=new StringBuilder();
        for(byte b:MessageDigest.getInstance("SHA-256").digest(raw))
            out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return out.toString();
    }

    protected String declarationHash;
    protected boolean trusted() {
        PackageManager pm = getPackageManager();
        String permission=target+".SELECT";
        try {
            PermissionInfo p = pm.getPermissionInfo(permission, 0);
            ActivityInfo a = pm.getActivityInfo(endpoint(), PackageManager.GET_META_DATA);
            if (a.metaData==null) return false;
            String raw=a.metaData.getString("dev.modkit.slots.contract");
            schema=new Schema(raw);
            StringBuilder hex=new StringBuilder();
            for (byte b:MessageDigest.getInstance("SHA-256").digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            declarationHash=hex.toString();
            return target.equals(p.packageName) && p.getProtection() == PermissionInfo.PROTECTION_SIGNATURE
                && signer(CONTROL).equals(signer(target))
                && pm.checkSignatures(CONTROL, target) == PackageManager.SIGNATURE_MATCH
                && pm.checkPermission(permission, CONTROL) == PackageManager.PERMISSION_GRANTED
                && (version() == 1 || version() == 2)
                && pm.getPackageInfo(CONTROL, 0).getLongVersionCode() == 1
                && a.exported && permission.equals(a.permission)
                && a.applicationInfo.splitSourceDirs == null;
        } catch (Exception e) { return false; }
    }

    protected String digest() throws Exception {
        String path = getPackageManager().getApplicationInfo(target,0).sourceDir;
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(path)) {
            byte[] buf = new byte[16384];
            for (int n; (n=in.read(buf)) != -1;) d.update(buf,0,n);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : d.digest()) hex.append(String.format("%02x", b & 255));
        return hex.toString();
    }
}
