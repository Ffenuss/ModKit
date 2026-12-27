#!/usr/bin/env bash
# Refuse physical devices, existing users and existing fixture installs.
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${GITHUB_REF:-} == refs/heads/audit/fixture-api35-54739a2f ]]
[[ $(adb shell getprop ro.kernel.qemu) == 1 && $(adb shell getprop ro.build.version.sdk) =~ ^(29|35)$ ]]
[[ $(adb shell am get-current-user) == 0 ]]
[[ $(adb shell pm list users | grep -c 'UserInfo{') == 1 ]]
pkg=dev.modkit.fixture
[[ -z $(adb shell pm list packages -u "$pkg") ]]
apk=testgame/build/pair/single.apk
signer=$ANDROID_HOME/build-tools/36.0.0/apksigner
certificate() {
  "$signer" verify --print-certs "$1" | awk '/Signer #1 certificate SHA-256 digest:/ {print $NF}'
}
cert=$(certificate "$apk")
[[ $cert =~ ^[0-9a-f]{64}$ ]]
digest=$(sha256sum "$apk" | cut -d' ' -f1)
profile=v1.$pkg.1.$digest
tmp=$(mktemp -d)
logs() { adb logcat -d -s OwnedProfile:I; }
trap logs EXIT
adb shell pm list features | grep -F android.software.managed_users
host=io.github.ffenuss.modkit.test
[[ -z $(adb shell pm list packages -u "$host") ]]
[[ $(certificate testgame/build/pair/host.apk) == "$cert" ]]
adb install --user 0 testgame/build/pair/host.apk
python3 tools/check_pair_ui.py absent 0
created=$(adb shell pm create-user --profileOf 0 --managed ModKitLab)
echo "$created"
work=${created##* }
[[ $work =~ ^[1-9][0-9]*$ ]]
# Newly created managed users have no unlocked storage until their first start.
python3 tools/check_pair_ui.py stopped "$work"
adb shell am start-user -w "$work"
python3 tools/check_pair_ui.py missing "$work"
adb shell pm install-existing --user "$work" "$host"
python3 tools/check_pair_ui.py cancel "$work"
# Disposable negative builds are removed before establishing the personal baseline.
for bad in signature version changed absent_contract invalid_contract; do
  adb install --user "$work" "testgame/build/pair/$bad.apk"
  python3 tools/check_pair_ui.py "$bad" "$work"
  adb uninstall "$pkg"
done
adb install --user 0 "$apk"
original=$(adb shell pm path --user 0 "$pkg")
[[ $original == package:/* && $original != *$'\n'* ]]
verify_apk() {
  local path
  path=$(adb shell pm path --user "$1" "$pkg")
  [[ $path == "$original" ]]
  adb exec-out cat "${path#package:}" > "$tmp/$1.apk"
  cmp "$apk" "$tmp/$1.apk"
  [[ $(certificate "$tmp/$1.apk") == "$cert" ]]
  echo "user=$1 sha256=$digest signer=$cert path=$path"
}
launch() {
  local user=$1
  shift
  adb shell am force-stop --user "$user" "$pkg"
  adb shell am start -W --user "$user" -n "$pkg/.ProfileGame" "$@"
}
personal() {
  [[ $(adb shell run-as "$pkg" cat files/marker) == personal ]]
  adb shell "run-as $pkg sh -c 'test ! -e shared_prefs/owned.xml'"
  verify_apk 0
}
verify_apk 0
launch 0
adb shell "run-as $pkg sh -c 'mkdir -p files && echo personal > files/marker'"
owner_uid=$(adb shell run-as "$pkg" id -u)
logs | grep -F "uid=$owner_uid " | grep -F 'work=false' | grep -F personal
adb shell pm install-existing --user "$work" "$pkg"
verify_apk "$work"
personal
# A shell without the signature permission must not open the endpoint.
denied=$(adb shell am start -W --user "$work" -n 'dev.modkit.fixture/.ProfileGame\$Configured' 2>&1 || true)
grep -F 'Permission Denial' <<< "$denied"
previous=
for n in 1 2; do
  adb shell am force-stop --user "$work" "$pkg"
  python3 tools/check_pair_ui.py launch "$work"
  line=$(logs | grep -F 'work=true' | grep -F "display=v1.large-text digest=$profile" | grep -F "prior=$((n-1)) committed=$n" | tail -1)
  echo "$line"
  [[ $line =~ uid=([0-9]+)\ pid=([0-9]+) ]]
  uid=${BASH_REMATCH[1]}
  pid=${BASH_REMATCH[2]}
  [[ $uid == "$((work * 100000 + owner_uid))" && $pid != "$previous" ]]
  previous=$pid
  personal
  verify_apk "$work"
done
launch 0
personal
[[ $(logs | grep -Fc "work=false dir=") -ge 2 ]]
echo 'PASS same signed APK, separate managed profile storage, two cold starts'
reader=dev.modkit.reader
[[ -z $(adb shell pm list packages -u "$reader") ]]
book=testgame/build/pair/reader.apk
[[ $(certificate "$book") == "$cert" ]]
book_hash=$(sha256sum "$book" | cut -d' ' -f1)
adb install --user 0 "$book"
adb shell pm install-existing --user "$work" "$reader"
adb shell am start -W --user 0 -n "$reader/.Reader"
adb shell "run-as $reader sh -c 'mkdir -p files && echo day > files/marker'"
book_path=$(adb shell pm path --user 0 "$reader")
denied=$(adb shell am start -W --user "$work" -n 'dev.modkit.reader/.Reader\$Configured' 2>&1 || true)
grep -F 'Permission Denial' <<< "$denied"
python3 tools/check_pair_ui.py reader "$work"
logs | grep -F "Reader theme=sepia size=30 digest=v2.$reader.1.$book_hash"
adb shell am force-stop --user "$work" "$reader"
python3 tools/check_pair_ui.py restore "$work"
logs | grep -F "Reader theme=night size=24 digest=v2.$reader.1.$book_hash"
[[ $(adb shell run-as "$reader" cat files/marker) == day ]]
[[ $(adb shell pm path --user 0 "$reader") == "$book_path" ]]
adb shell "run-as $host sh -c 'test ! -e shared_prefs/owned-reader-v2.xml'"
adb shell am force-stop --user 0 "$reader"
adb shell am start -W --user 0 -n "$reader/.Reader"
adb shell uiautomator dump /sdcard/day.xml
adb shell cat /sdcard/day.xml | grep -Fo "Reader · Day · 24sp"
reader_path=$(adb shell pm path --user "$work" "$reader")
[[ $reader_path == "$book_path" && $reader_path == package:/* && $reader_path != *$'\n'* ]]
adb exec-out cat "${reader_path#package:}" > "$tmp/reader.apk"
cmp "$book" "$tmp/reader.apk"
personal
verify_apk "$work"
echo 'PASS two declared configurations and unchanged signed APKs'
