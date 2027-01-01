set -euo pipefail
bt="$ANDROID_HOME/build-tools/36.0.0"
api="$ANDROID_HOME/platforms/android-35/android.jar"
d=$(mktemp -d)
cd "$d"
mkdir -p gen dev/modkit/mode
cp "$OLDPWD/IMode.aidl" dev/modkit/mode
"$bt/aidl" --lang=java -I. -o gen dev/modkit/mode/IMode.aidl
src=$OLDPWD
export PW=$(openssl rand -hex 20)
for k in a b;do
 keytool -genkeypair -alias "$k" -dname CN=Temporary -keystore "$k.ks" -storepass:env PW -keypass:env PW -keyalg RSA -validity 2
done
build(){
 name=$1 pkg=$2 key=$3 ver=$4 activity=$5
 shift 5
 mkdir -p "$name"/{classes,dex}
 extra='<uses-permission android:name="dev.modkit.mode.SAMPLE"/><queries><package android:name="dev.modkit.mode"/></queries>'
 service=''
 if [ "$name" = receiver ];then
 extra='<permission android:name="dev.modkit.mode.SAMPLE" android:protectionLevel="signature"/><queries><package android:name="dev.modkit.sender"/></queries>'
 service='<service android:name="dev.modkit.mode.Channel" android:permission="dev.modkit.mode.SAMPLE" android:exported="true"/>'
 fi
 echo "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$pkg\" android:versionCode=\"$ver\"><uses-sdk android:minSdkVersion=\"35\" android:targetSdkVersion=\"35\"/>$extra<application android:allowBackup=\"false\">$service<activity android:name=\"dev.modkit.mode.$activity\" android:exported=\"true\"/></application></manifest>" > "$name/AndroidManifest.xml"
 javac -cp "$api" -source 17 -target 17 -d "$name/classes" gen/dev/modkit/mode/*.java "$@"
 "$bt/d8" --lib "$api" --min-api 35 --output "$name/dex" $(find "$name/classes" -name '*.class')
 "$bt/aapt2" link -I "$api" --manifest "$name/AndroidManifest.xml" -o "$name.apk"
 zip -qj "$name.apk" "$name/dex/classes.dex"
 "$bt/apksigner" sign --ks "$key.ks" --ks-pass env:PW "$name.apk"
 "$bt/apksigner" verify "$name.apk"
 cp "$name.apk" "$src/"
}
build valid dev.modkit.sender a 2 Sender "$src/Sender.java"
build same dev.modkit.same a 2 Sender "$src/Sender.java"
build foreign dev.modkit.foreign b 2 Sender "$src/Sender.java"
build future dev.modkit.sender a 3 Sender "$src/Sender.java"
cert=$(keytool -exportcert -keystore a.ks -alias a -storepass:env PW | sha256sum|cut -d' ' -f1)
sha=$(sha256sum valid.apk|cut -d' ' -f1)
echo "$cert $sha"
sed 's/package dev.modkit.waveshost;/package dev.modkit.mode;/' "$src/../mode-wire/Lease.java" > Lease.java
cat > Intake.java <<EOF
package dev.modkit.mode;
final class Intake {
 static final String[] IDS={"","dev.modkit.sender"}, HASH={"","$sha"};
 static final String CERT="$cert";
 static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte v:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return s.toString();}
}
EOF
build receiver dev.modkit.mode a 1 Badge "$src"/{Badge,Endpoint,Channel}.java Intake.java Lease.java

ndk="$ANDROID_NDK_LATEST_HOME/toolchains/llvm/prebuilt/linux-x86_64"
cat "$(dirname "$(dirname "$(dirname "$(dirname "$ndk")")")")/source.properties" || true
find "$ndk/sysroot/usr/include/android" -name '*binder*.h' -printf '%f\n'
"$ndk/bin/llvm-nm" -D "$ndk/sysroot/usr/lib/aarch64-linux-android/35/libbinder_ndk.so" | grep -E 'AServiceManager|AIBinder_(getCallingUid|associateClass)' || true
printf '#include <android/binder_manager.h>\nint main(){return AServiceManager_checkService("dev.modkit.mode")?0:1;}\n' > check.cpp
if "$ndk/bin/aarch64-linux-android35-clang++" check.cpp -lbinder_ndk -o check; then echo PUBLIC_NDK_DISCOVERY_COMPILED; else echo PUBLIC_NDK_DISCOVERY_UNAVAILABLE; fi
