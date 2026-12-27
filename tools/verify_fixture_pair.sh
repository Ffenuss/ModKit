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
modkit=io.github.ffenuss.modkit.test
for pkg in "$base" "$session" "$modkit"; do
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
adb install app/build/outputs/apk/debug/*.apk
for bad in signature version changed; do
  adb install "$out/$bad.apk"
  python3 tools/check_pair_ui.py "$bad"
  adb shell "run-as $session sh -c 'test ! -e shared_prefs/session.xml'"
  check_original
  adb uninstall "$session"
done
adb install "$out/session.apk"
original_uid=$(adb shell run-as "$base" id -u)
session_uid=$(adb shell run-as "$session" id -u)
[[ $original_uid =~ ^[0-9]+$ && $session_uid =~ ^[0-9]+$ && $original_uid != "$session_uid" ]]
echo "original_uid=$original_uid session_uid=$session_uid profile=$profile"
adb shell am start -W -n "$session/$base.SessionGame" --es profile "invalid"
adb shell "run-as $session sh -c 'test ! -e shared_prefs/session.xml'"
trace_pair() {
  adb logcat -d -s PairLifecycle:I SessionGame:W || true
}
trap trace_pair EXIT
previous_pid=
for count in 1 2; do
  if [[ $count == 2 ]]; then
    [[ $(adb shell pidof "$session") == "$previous_pid" ]]
    before=$(adb shell run-as "$session" cat shared_prefs/session.xml)
    grep -Fq "$expected" <<< "$before"
  fi
  adb shell am force-stop "$session"
  for wait_step in {1..30}; do
    stopped=$(adb shell pidof "$session" || true)
    [[ -z $stopped ]] && break
    sleep 0.1
  done
  [[ -z $stopped ]]
  [[ $(adb shell run-as "$session" id -u) == "$session_uid" ]]
  if [[ $count == 2 ]]; then
    after=$(adb shell run-as "$session" cat shared_prefs/session.xml)
    [[ $before == "$after" ]]
    echo "force-stop pid=$previous_pid gone, uid=$session_uid unchanged, preferences intact: $after"
    check_original
  fi
  python3 tools/check_pair_ui.py launch
  adb shell run-as "$modkit" cat "no_backup/analysis-profiles/${profile##*.}.json" | grep -F 'modkit.analysis.v1'
  adb shell "run-as $session sh -c 'test ! -e files/marker'"
  # ActivityManager can report RESUMED before the client commits preferences.
  expected="name=\"$profile\" value=\"$count\""
  for attempt in {1..40}; do
    observed=$(adb shell run-as "$session" cat shared_prefs/session.xml 2>&1 || true)
    if [[ $attempt == 1 ]]; then echo "first read launch=$count: $observed"; fi
    if grep -Fq "$expected" <<< "$observed"; then break; fi
    sleep 0.25
  done
  echo "session preferences after launch $count: $observed"
  check_original
  grep -Fq "$expected" <<< "$observed"
  pid=$(adb shell pidof "$session")
  [[ $pid =~ ^[0-9]+$ && $pid != "$previous_pid" ]]
  [[ $(adb shell run-as "$session" id -u) == "$session_uid" ]]
  [[ $(adb shell run-as "$base" id -u) == "$original_uid" ]]
  previous_pid=$pid
  echo "active pid=$pid uid=$session_uid preferences read attempt=$attempt"
  echo "launch=$count original digest and marker preserved, private data separate"
done
