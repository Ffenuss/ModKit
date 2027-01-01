set -euo pipefail
python3 "$CONNECT/bind.py" "$tmp" "$cert"
cp "$CONNECT/run.py" "$PAIR_TMP/"
(cd "$PAIR_TMP" && /usr/bin/python3 run.py prepare)
dir="$tmp/connected"
mkdir -p "$dir/classes"
bc=/usr/share/java/bcprov.jar
javac -encoding UTF-8 -source 17 -target 17 -cp "$sdk:$bc" -d "$dir/classes" "$tmp"/{Control,Transfer,Editor,Screen,Schema,Pin,Catalog,RightsClient,TestAccess}.java Archive.java
jar cf "$dir/code.jar" -C "$dir/classes" .
"$BT/d8" --min-api 29 --lib "$sdk" --output "$dir" "$dir/code.jar" "$bc"
cp "$tmp/connected.xml" "$dir/AndroidManifest.xml"
"$BT/aapt2" link -I "$sdk" --manifest "$dir/AndroidManifest.xml" -A "$PAIR_TMP/assets" -o "$dir/base.apk" "$tmp/res.zip"
zip -jq "$dir/base.apk" "$dir"/classes*.dex
"$BT/zipalign" -f 4 "$dir/base.apk" "$dir/aligned.apk"
"$BT/apksigner" sign --ks "$ks" --ks-pass env:TEST_PASS --out "$tmp/Connected.apk" "$dir/aligned.apk"
"$BT/aapt2" dump permissions "$tmp/Connected.apk"
