set -euo pipefail
for f in receiver foreign same valid;do adb install "$f.apk";done
badge(){
 adb shell am start -W -n dev.modkit.mode/.Badge
 sleep 1
 adb shell uiautomator dump /sdcard/badge.xml
 adb shell cat /sdcard/badge.xml | grep -o "text=\"$1\""
}
trap 'adb logcat -d -s ModeProof AndroidRuntime' EXIT
badge 'Не подтверждено'
send(){
 adb logcat -c
 adb shell am start -W -n "dev.modkit.$1/dev.modkit.mode.Sender"
 for i in {1..25};do
   if adb logcat -d -s ModeProof |grep -F "$2";then return 0;fi
   sleep 1
 done
 return 1
}
send foreign 'refused bind dev.modkit.foreign'
send same 'refused call dev.modkit.same'
send sender 'sample 8 true'
adb logcat -d -s ModeProof
badge Оригинал
sleep 8
badge 'Профиль · Morning'
sleep 16
badge 'Не подтверждено'
adb install -r future.apk
send sender 'refused call dev.modkit.sender'
badge 'Не подтверждено'