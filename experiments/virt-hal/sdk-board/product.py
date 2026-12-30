"""Board variant of Apache-2.0 AOSP EmulatorProvisonLib, Android 15.
Keep the original provisioning gate and pre/post hooks. No direct settings
writes from the test runner. The SDK's optional workstation debugging,
unlocked screen, location and mock modem defaults don't belong on virt.
"""
from pathlib import Path
import re
p=Path("ProvisionActivity.java")
s=p.read_text()
prefix=s[:s.index('    protected void doProvision()')]
suffix=s[s.index('    protected boolean provisionRequired()'):]
s=prefix+'''    protected void doProvision() {
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI)
                || getSystemService(WifiManager.class) != null) {
            throw new IllegalStateException("Unexpected WLAN product");
        }
        // Configure the real single display and keyboard, retaining the
        // platform lock screen, package verification and debugging defaults.
        if (!Settings.Secure.putInt(getContentResolver(),
                Settings.Secure.SHOW_IME_WITH_HARD_KEYBOARD, 1)
                || !Settings.Global.putInt(getContentResolver(),
                Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 1)) {
            throw new IllegalStateException("Board settings rejected");
        }
        Log.i(TAG(), "virt keyboard/display configured, WLAN absent");
    }

'''+suffix
s=re.sub(r'^import .*\.(InputManagerGlobal|KeyboardLayout|LockPatternUtils|ServiceManager|WifiConfiguration);\n','',s,flags=re.M)
p.write_text(s)
m=Path('AndroidManifest.xml')
m.write_text(re.sub(r'    <uses-permission android:name="android.permission.(?!STATUS_BAR|WRITE_SECURE_SETTINGS|WRITE_SETTINGS).*\n','',m.read_text()))
