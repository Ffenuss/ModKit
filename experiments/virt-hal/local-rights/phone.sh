set -eu
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
cat >AndroidManifest.xml <<'EOF'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.modkit.rights">
<uses-sdk android:minSdkVersion="35" android:targetSdkVersion="35"/>
<uses-permission android:name="android.permission.INTERNET"/>
<application android:allowBackup="false" android:usesCleartextTraffic="false"><activity android:name=".Phone" android:exported="true"/></application>
</manifest>
EOF
mkdir classes
javac --release 11 -cp "$jar:/usr/share/java/bcprov.jar" -d classes "$1/Phone.java" "$1/RightsClient.java"
d8 --min-api 35 --lib "$jar" --output . classes/dev/modkit/rights/*.class /usr/share/java/bcprov.jar
aapt2 link -I "$jar" --manifest AndroidManifest.xml -A assets -o base.apk
zip -q base.apk classes*.dex
keytool -genkeypair -alias test -keystore test.p12 -keyalg RSA -storepass ephemeral -dname CN=Test
apksigner sign --ks test.p12 --ks-pass pass:ephemeral --out test.apk base.apk
