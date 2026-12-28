#!/usr/bin/env bash
set -euo pipefail
cd experiments/vm-test
pkg=org.modkit.vmtest.linux01
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
(cd kit && sha256sum -c SHA256SUMS)
diagnose() {
    echo "Failure at $1"
    adb exec-out screencap -p > "error-$api.png" || true
    adb logcat -d -s AndroidRuntime libc | tail -20 || true
    python3 -c "import xml.etree.ElementTree as E;print([(n.get('text'),n.get('bounds')) for n in E.parse('view.xml').iter('node') if n.get('package')=='$pkg'])" || true
}
trap 'diagnose "$LINENO"' ERR
adb install kit/ModKit-VM-Test-1.0.apk
adb shell am start -W -n "$pkg/.Main"
sleep 2
ui() {
    adb shell uiautomator dump /sdcard/vm-ui.xml
    adb exec-out cat /sdcard/vm-ui.xml > view.xml
}
point() {
    python3 - "$1" <<'PY'
import sys,xml.etree.ElementTree as ET,re
for node in ET.parse('view.xml').iter('node'):
    if node.get('text')==sys.argv[1] and node.get('enabled')=='true':
        a,b,c,d=map(int,re.findall('[0-9]+',node.get('bounds')))
        print((a+c)//2,(b+d)//2)
        break
else:
    raise SystemExit('button not found: '+sys.argv[1])
PY
}
idle() {
    for i in {1..12}; do
        if ! adb shell ps -A -o NAME | grep -q libmklinux; then return; fi
        sleep 0.3
    done
    echo "guest process still active"; exit 1
}
ui
adb exec-out screencap -p > "start-$api.png"
xy=$(point 'Проверить VM')
echo "cancel tap $xy"
adb shell "input tap $xy; sleep 0.10; input tap $xy"
sleep 1
ui
grep -q 'Проверка остановлена' view.xml
idle
echo 'Cancel passed'
xy=$(point 'Проверить VM')
adb shell input tap $xy
for i in {1..30}; do
    count=$(adb shell ps -A -o NAME | grep -c libmklinux || true)
    if (( count>=2 )); then break; fi
    sleep 0.08
done
test "$count" -ge 2
adb shell am force-stop "$pkg"
idle
echo 'Force stop passed'
adb shell am start -W -n "$pkg/.Main"
sleep 1
ui
xy=$(point 'Проверить VM')
adb shell input tap $xy
for i in {1..40}; do
    sleep 1
    ui
    if grep -q 'Скопировать отчёт' view.xml; then break; fi
    if grep -q 'Проверка пройдена' view.xml; then adb shell input swipe 350 950 350 380 250; fi
done
adb exec-out screencap -p > "result-$api.png"
python3 - <<'PY'
import xml.etree.ElementTree as ET
s='\n'.join(n.get('text','') for n in ET.parse('view.xml').iter('node') if n.get('package')=='org.modkit.vmtest.linux01')
print(s)
for expected in ['Проверка пройдена','память 7 / 4, диски 49 / 16','память 0 / 0, диски 49 / 16','Скопировать отчёт']:
    assert expected in s,expected
PY
idle
xy=$(point 'Скопировать отчёт')
adb shell input tap $xy
adb shell pidof "$pkg"
(cd kit && sha256sum -c SHA256SUMS)
