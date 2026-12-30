set -euo pipefail
tag=android-15.0.0_r1
base=https://android.googlesource.com/platform
git -c http.version=HTTP/1.1 clone -q --depth 1 -b "$tag" "$base/system/tools/xsdc" xsdc
test "$(git -C xsdc rev-parse HEAD)" = 2c0760cfb454309419bb71d8452dfa5a644c6e8b
curl -fsSL --retry 2 https://repo.maven.apache.org/maven2/commons-cli/commons-cli/1.2/commons-cli-1.2.jar -o cli.jar
echo 'e7cd8951956d349b568b7ccfd4f5b2529a8c113e67c32b028f52ffda371259d9  cli.jar' | sha256sum -c -
javac --release 11 -cp cli.jar -d xsdc-classes $(find xsdc/src/main/java -name '*.java' | sort)
function generate_schema() { java -cp xsdc-classes:cli.jar com.android.xsdc.Main "$@"; }
generate_schema --help || true
find xsdc -name '*.h'
if ! test -d hal; then
git -c http.version=HTTP/1.1 clone -q --filter=blob:none --sparse --depth 1 -b "$tag" "$base/hardware/interfaces" hal
git -C hal sparse-checkout set audio/aidl/default/config
fi
test "$(git -C hal rev-parse HEAD)" = 488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6
p=hal/audio/aidl/default/config/audioPolicy
cat "$p"/{,engine/}Android.bp
grep -E 'include |import ' "$p"/{,engine/}*.xsd || true

echo "3365dd6065666c83631cc5acaee2d5c09022120bdcb230162ba5c99078b17bbe  $p/audio_policy_configuration.xsd
ce85802919d59e2b78487c5addb6b516d9cee81892b4a77adf7f840e50c7dfff  $p/engine/audio_policy_engine_configuration.xsd" | sha256sum -c -
mkdir -p schemas/include
generate_schema -c -p android.audio.policy.configuration -o schemas "$p/audio_policy_configuration.xsd"
generate_schema -c -p android.audio.policy.engine.configuration -o schemas "$p/engine/audio_policy_engine_configuration.xsd"
find schemas -type f | sort | xargs sha256sum
grep -h '^#include' schemas/*.cpp | sort -u
git -c http.version=HTTP/1.1 clone -q --depth 1 -b "$tag" "$base/external/libxml2" libxml
git -C libxml rev-parse HEAD
find libxml -name xmlversion.h -o -name config.h

for u in system/apex/+/896cdde58b67ddbf37ffdfe06f5b2567ef770f70/libs/libapexsupport/include/android/apexsupport.h hardware/interfaces/+/488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6/audio/aidl/default/EffectConfig.cpp; do
 curl -fsSL --retry 2 "$base/$u?format=TEXT" | base64 -d | sed -n '15,55p'
done
if ! test -d av; then git -c http.version=HTTP/1.1 clone -q --depth 1 --filter=blob:none --sparse -b "$tag" "$base/frameworks/av" av; fi
test "$(git -C av rev-parse HEAD)" = 1863cb0ea5a9e1340f11a435618ff863e017da29
git -C av ls-tree -r --name-only HEAD | grep -E 'media/TypeConverter.h|/TypeConverter.cpp'
