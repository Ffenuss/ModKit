set -euo pipefail
tag=android-15.0.0_r1
base=https://android.googlesource.com/platform
git -c http.version=HTTP/1.1 clone -q --depth 1 -b "$tag" "$base/system/tools/xsdc" xsdc
test "$(git -C xsdc rev-parse HEAD)" = 2c0760cfb454309419bb71d8452dfa5a644c6e8b
curl -fsSL --retry 2 https://repo.maven.apache.org/maven2/commons-cli/commons-cli/1.2/commons-cli-1.2.jar -o cli.jar
sha256sum cli.jar
javac --release 11 -cp cli.jar -d xsdc-classes $(find xsdc/src/main/java -name '*.java' | sort)
function generate_schema() { java -cp xsdc-classes:cli.jar com.android.xsdc.Main "$@"; }
generate_schema --help || true
find xsdc -name '*.h'
git -c http.version=HTTP/1.1 clone -q --filter=blob:none --sparse --depth 1 -b "$tag" "$base/hardware/interfaces" hal
git -C hal sparse-checkout set audio/aidl/default/config
test "$(git -C hal rev-parse HEAD)" = 488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6
p=hal/audio/aidl/default/config/audioPolicy
cat "$p"/{,engine/}Android.bp
grep -E 'include |import ' "$p"/{,engine/}*.xsd || true
