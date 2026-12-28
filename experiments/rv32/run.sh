set -euo pipefail
adb install -R proof.apk
adb logcat -c
adb shell am start -W -n dev.modkit.rvproof/.Main
sleep 3
adb logcat -d -s RvProof:I AndroidRuntime:E | tee report
grep -q 'RV32_PASS.*abi=x86_64' report
