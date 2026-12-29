#!/bin/bash
set -euo pipefail
src="$PWD/godot/game"
dest="$PWD/build/orbit.apk"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export XDG_CONFIG_HOME="$tmp/config" XDG_DATA_HOME="$tmp/data" XDG_CACHE_HOME="$tmp/cache"
export HOME="$tmp/home"
mkdir -p "$HOME"
cd "$tmp"
release=4.4.1-stable
base="https://github.com/godotengine/godot/releases/download/$release"
editor="Godot_v${release}_linux.x86_64"
templates="Godot_v${release}_export_templates.tpz"
cat > sums <<'SUMS'
ef4e76880a514257175544952c61191106fdef3095b909bafed9fcbeb230c3e5533920a0f3012882dd4bbde83028a67549825794e2d2c3cf76eba7918b71370e  Godot_v4.4.1-stable_linux.x86_64.zip
8f461c7d6e91a0fbabfc95b1e4ca70ff1732c6f2920956a16b086ec2a85b5f7e238baf4dbce60dcc5630fae3bcb9a1fa2ae2027b92cb495c02d082705715e441  Godot_v4.4.1-stable_export_templates.tpz
SUMS
for file in "$editor.zip" "$templates"; do
    curl -fsSL --retry 2 "$base/$file" -o "$file"
    awk -v f="$file" '$2==f || $2=="*"f {print $1 "  " f}' sums | sha512sum -c -
    sha512sum "$file"
done
unzip -q "$editor.zip" "$editor"
bin="$tmp/$editor"
"$bin" --version | grep '^4\.4\.1\.stable'
tpl="$XDG_DATA_HOME/godot/export_templates/4.4.1.stable"
mkdir -p "$tpl"
unzip -qj "$templates" templates/android_debug.apk templates/android_release.apk -d "$tpl"
# Work on a temporary copy, including Godot's import cache and key settings.
cp -r "$src" project
if [[ "${ORBIT_LOCAL:-0}" == 1 ]]; then
    unzip -qj "$templates" templates/android_source.zip -d "$tpl"
    mkdir -p project/android/build
    unzip -q "$tpl/android_source.zip" -d project/android/build
    python3 "$src/../${ORBIT_SCRIPT:-optin}/install.py"
fi
"$bin" --headless --path project --import
settings="$XDG_CONFIG_HOME/godot/editor_settings-4.4.tres"
test -f "$settings"
export GODOT_ANDROID_KEYSTORE_DEBUG_PATH="$tmp/debug.keystore"
export GODOT_ANDROID_KEYSTORE_DEBUG_USER=androiddebugkey
export GODOT_ANDROID_KEYSTORE_DEBUG_PASSWORD=$(openssl rand -hex 20)
if [[ "${GITHUB_ACTIONS:-}" == true ]]; then echo "::add-mask::$GODOT_ANDROID_KEYSTORE_DEBUG_PASSWORD"; fi
keytool -genkeypair -keystore "$GODOT_ANDROID_KEYSTORE_DEBUG_PATH" -alias androiddebugkey \
    -keyalg RSA -storepass:env GODOT_ANDROID_KEYSTORE_DEBUG_PASSWORD -keypass:env GODOT_ANDROID_KEYSTORE_DEBUG_PASSWORD \
    -validity 10 -dname CN=OrbitFixture
python3 - "$settings" <<'PY'
import os,re,sys,json
from pathlib import Path
p=Path(sys.argv[1])
s=p.read_text()
assert "[resource]" in s
for key,env in [("android_sdk_path","ANDROID_HOME"),("java_sdk_path","JAVA_HOME"),
                ("debug_keystore","GODOT_ANDROID_KEYSTORE_DEBUG_PATH"),("debug_keystore_user","GODOT_ANDROID_KEYSTORE_DEBUG_USER"),
                ("debug_keystore_pass","GODOT_ANDROID_KEYSTORE_DEBUG_PASSWORD")]:
    prop="export/android/"+key
    s=re.sub("^"+prop+r"\s*=.*$","",s,flags=re.M)
    s=s.replace("[resource]","[resource]\n"+prop+" = "+json.dumps(os.environ[env]))
p.write_text(s)
PY
"$bin" --headless --path project --quit-after 3 2>&1 | tee smoke
grep -q ORBIT_SELFTEST_OK smoke
! grep -q 'SCRIPT ERROR' smoke
"$bin" --headless --path project --export-debug Android "$dest"
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --print-certs "$dest"
"$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer" apk summary "$dest"
sha256sum "$dest"
python3 - "$dest" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    for p in ("lib/x86_64/libgodot_android.so","assets/project.binary"):
        print(p,z.getinfo(p).file_size)
        assert z.getinfo(p).file_size>0
PY

if [[ "${ORBIT_SCRIPT:-}" == link ]]; then
    cd "$src/../../demo"
    if [[ "${WAVES:-0}" =~ ^[123]$ ]]; then bash ../../offline-rules/linked.sh; fi
    python3 ../godot/link/catalog.py
    bash manager.sh
    javac --release 8 -d "$tmp/tests" Pin.java Schema.java Catalog.java ../godot/link/Reject.java
    java -cp "$tmp/tests" dev.modkit.scanpreview.control.Reject
    cp game.apk reader.apk game2.apk control.apk ../build/
fi
