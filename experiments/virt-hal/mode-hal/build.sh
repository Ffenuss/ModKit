set -euo pipefail
cd mode-hal
c++ -std=c++17 -O2 -Wall -Werror check.cpp -o test
./test
bt="$ANDROID_HOME/build-tools/35.0.0"
tc="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64"
echo "9f66f710d044e7b8539441d75a34a873445f6e803c6377f15dda1377495172e6  $bt/aidl" | sha256sum -c -
mkdir -p platform/android gen hdr
while read -r tag digest repo path;do
  case "$path" in */binder_manager.h|*/llndk-versioning.h|*/binder_ibinder_platform.h)
    dst=platform/android/${path##*/}
    curl -fsSL --retry 3 "https://android.googlesource.com/platform/$repo/+/refs/tags/android-15.0.0_r1/$path?format=TEXT"|base64 -d > "$dst"
    echo "$digest  $dst"|sha256sum -c -;;
  esac
done < ../aidl15.lock
for path in include_platform/android/binder_process.h;do
  if curl -fsSL --retry 2 "https://android.googlesource.com/platform/frameworks/native/+/refs/tags/android-15.0.0_r1/libs/binder/ndk/$path?format=TEXT"|base64 -d > platform/android/binder_process.h;then break;fi
done
test -s platform/android/binder_process.h
echo '6e05d78c2f6d8677bb96ca7d6656c6a1c9683d0a8b9eeb959e5bb090a0f119dc  platform/android/binder_process.h'|sha256sum -c -
curl -fsSL --retry 3 "https://android.googlesource.com/platform/frameworks/native/+/refs/tags/android-15.0.0_r1/libs/binder/ndk/include_platform/android/binder_stability.h?format=TEXT"|base64 -d > platform/android/binder_stability.h
echo '087c181919621db0574140d95cdf5e2b04f6c1495a0c91698196db4e0bb87912  platform/android/binder_stability.h' |sha256sum -c -
sha256sum platform/android/*.h
api=vendor/modkit/mode/IStatus.aidl
"$bt/aidl" --dumpapi --structured --stability=vintf -I. -o frozen "$api"
hash=$(cd frozen && (find ./ -name '*.aidl' -print0|LC_ALL=C sort -z|xargs -0 sha1sum;echo latest)|sha1sum |cut -d' ' -f1)
test "$hash" = b1c6d42bcd5dac9241ebb724cebbb438bb6182e4
echo "V1=$hash"
"$bt/aidl" --lang=ndk --structured --stability=vintf --version=1 --hash="$hash" --min_sdk_version=35 -I. --out=gen --header_out=hdr "$api"
sha256sum "$api" frozen/"$api"
apk=$(sha256sum "$GITHUB_WORKSPACE/accepted/Waves-2.0.apk"|cut -d' ' -f1)
cert=$(cat "$GITHUB_WORKSPACE/cert.sha")
[[ "$apk" =~ ^[0-9a-f]{64}$ && "$cert" =~ ^[0-9a-f]{64}$ ]]
printf '#define CERT "%s"\n#define GAME "%s"\n' "$cert" "$apk" > pins.h
cat pins.h
lib=../ref/system/system/lib64/libbinder_ndk.so
echo "2d856e4588b3244818ff25e912cb6508dfaf0c5821c7ce63ebaf736b8d13a472  $lib" | sha256sum -c -
"$tc/bin/aarch64-linux-android35-clang++" -std=c++17 -DBINDER_STABILITY_SUPPORT -D__ANDROID_VENDOR__ -Iplatform -Ihdr -fPIE -pie -Wall -O2 -static-libstdc++ -Wl,-z,defs,-z,relro,-z,now service.cpp gen/vendor/modkit/mode/IStatus.cpp "$lib" -o status
readelf -h -d status |grep -E 'Machine:|NEEDED'
readelf -Ws status|grep -E 'AIBinder_getCallingSid|AServiceManager_addService|AIBinder_markVintfStability'
sha256sum status
readelf -Ws status | grep AIBinder_markVintfStability
test ! -e ../ref/system_ext/etc/vintf/compatibility_matrix.xml
install -m644 matrix.xml ../ref/system_ext/etc/vintf/compatibility_matrix.xml
sha256sum ../ref/system_ext/etc/vintf/compatibility_matrix.xml
"$tc/bin/aarch64-linux-android35-clang++" -std=c++17 -DBINDER_STABILITY_SUPPORT -D__ANDROID_VENDOR__ -Iplatform -Ihdr -fPIC -shared -Wl,-soname,libvirtmode_client.so -Wall -O2 -static-libstdc++ -Wl,-z,defs,-z,relro,-z,now client.cpp gen/vendor/modkit/mode/IStatus.cpp "$lib" -o libvirtmode_client.so
readelf -h -d libvirtmode_client.so|grep -E 'Machine:|NEEDED'
readelf -Ws libvirtmode_client.so |grep Java_dev_modkit_bridge
sha256sum libvirtmode_client.so
