#!/usr/bin/env bash
set -euo pipefail
[[ $(adb shell getprop ro.kernel.qemu) == 1 ]]
base=dev.modkit.fixture
session=$base.session
out=testgame/build/pair
python3 tools/fixture_profile.py
profile=$(cat "$out/profile.txt")
# Refuse any preexisting installation, even on an emulator.
packages=$(adb shell pm list packages -u)
for pkg in "$base" "$session"; do
  if grep -Fxq "package:$pkg" <<< "$packages"; then exit 1; fi
done
adb install "$out/original.apk"
path=$(adb shell pm path "$base")
[[ $path == package:/* && $path != *$'\n'* ]]
check_original() {
  [[ $(adb shell pm path "$base") == "$path" ]]
  [[ $(adb exec-out cat "${path#package:}" | sha256sum | cut -d' ' -f1) == "${profile##*.}" ]]
  [[ $(adb shell run-as "$base" cat files/marker) == original ]]
  adb shell "run-as $base sh -c 'test ! -e shared_prefs/session.xml'"
}
adb shell am start -W -n "$base/.GameActivity"
adb shell "run-as $base sh -c 'mkdir -p files && echo original > files/marker'"
check_original
adb install "$out/session.apk"
original_uid=$(adb shell run-as "$base" id -u)
session_uid=$(adb shell run-as "$session" id -u)
[[ $original_uid =~ ^[0-9]+$ && $session_uid =~ ^[0-9]+$ && $original_uid != "$session_uid" ]]
echo "original_uid=$original_uid session_uid=$session_uid profile=$profile"
adb shell am start -W -n "$session/$base.SessionGame" --es profile "invalid"
adb shell "run-as $session sh -c 'test ! -e shared_prefs/session.xml'"
for count in 1 2; do
  adb shell am force-stop "$session"
  adb shell am start -W -n "$session/$base.SessionGame" --es profile "$profile"
  adb shell "run-as $session sh -c 'test ! -e files/marker'"
  adb shell run-as "$session" cat shared_prefs/session.xml | grep -F "name=\"$profile\" value=\"$count\""
  check_original
  echo "launch=$count original digest and marker preserved, private data separate"
done
