set -euo pipefail
python3 "$CONNECT/bind.py" "$tmp" "$cert"
cp "$CONNECT/run.py" "$PAIR_TMP/"
(cd "$PAIR_TMP" && /usr/bin/python3 run.py prepare)
v="$CONNECT/../vm-rights"
gamehash=$(sha256sum kit/Waves-2.0.apk | cut -d' ' -f1)
sed "s/GAME_PIN/$gamehash/g;s/CERT_PIN/$cert/g;s@STORE_PUB@$(cat "$PAIR_TMP/pub")@;s/FREE_SESSION/$(cat "$PAIR_TMP/free.session")/;s/VIP_SESSION/$(cat "$PAIR_TMP/vip.session")/" "$v/Guest.java" > "$tmp/Guest.java"
dir="$tmp/connected"
mkdir -p "$dir/classes"
bc=/usr/share/java/bcprov.jar
javac -encoding UTF-8 -source 17 -target 17 -cp "$sdk:$bc" -d "$dir/classes" "$tmp"/{Control,Transfer,Editor,Screen,Schema,Pin,Catalog,Guest}.java Archive.java
jar cf "$dir/code.jar" -C "$dir/classes" .
"$BT/d8" --min-api 29 --lib "$sdk" --output "$dir" "$dir/code.jar"
cp "$tmp/connected.xml" "$dir/AndroidManifest.xml"
"$BT/aapt2" link -I "$sdk" --manifest "$dir/AndroidManifest.xml" -o "$dir/base.apk" "$tmp/res.zip"
zip -jq "$dir/base.apk" "$dir"/classes*.dex
"$BT/zipalign" -f 4 "$dir/base.apk" "$dir/aligned.apk"
"$BT/apksigner" sign --ks "$ks" --ks-pass env:TEST_PASS --out "$tmp/Connected.apk" "$dir/aligned.apk"
"$BT/aapt2" dump permissions "$tmp/Connected.apk"
digest=$(sha256sum "$tmp/Connected.apk" | cut -d' ' -f1)
echo "SIGNED_MANAGER $digest"
sed -i "s/^MANAGER=.*/MANAGER=\"$digest\"/" "$PAIR_TMP/service.py"
sed -i "s/GAME_PIN/$gamehash/g;s/CERT_PIN/$cert/g" "$tmp/TestAccess.java"
sed "s/MANAGER_PIN/$digest/" "$v/Relay.java" > "$tmp/Relay.java"
dir="$tmp/relay"
mkdir -p "$dir/classes"
javac -encoding UTF-8 -source 17 -target 17 -cp "$sdk:$bc" -d "$dir/classes" "$tmp"/{Relay,RightsClient,TestAccess}.java
jar cf "$dir/code.jar" -C "$dir/classes" .
"$BT/d8" --min-api 29 --lib "$sdk" --output "$dir" "$dir/code.jar" "$bc"
cp "$v/relay.xml" "$dir/AndroidManifest.xml"
"$BT/aapt2" link -I "$sdk" --manifest "$dir/AndroidManifest.xml" -A "$PAIR_TMP/assets" -o "$dir/base.apk"
zip -jq "$dir/base.apk" "$dir"/classes*.dex
"$BT/zipalign" -f 4 "$dir/base.apk" "$dir/aligned.apk"
"$BT/apksigner" sign --ks "$ks" --ks-pass env:TEST_PASS --out "$PAIR_TMP/Relay.apk" "$dir/aligned.apk"
