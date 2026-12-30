set -euo pipefail
tag=android-15.0.0_r1
base=https://android.googlesource.com/platform
git -c http.version=HTTP/1.1 clone -q --depth 1 -b "$tag" "$base/system/tools/xsdc" xsdc
cd xsdc
git rev-parse HEAD
ls
cat Android.bp | head -125
find . -name '*.jar' -o -name '*Main*' -o -name '*.jj' -o -name '*.xsd' | sed -n '1,22p'
grep -rh '^import ' --include='*.java' src | sort -u | grep -vE '^import (java|org.w3c|org.xml)' | head -45 || true
cat README* | sed -n '1,45p'
