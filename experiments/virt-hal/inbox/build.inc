
# Run in the transient Waves build tree after both signed APKs are audited.
a=kit/ModKit-Waves-1.0.apk
b=kit/Waves-2.0.apk
for apk in "$a" "$b"; do
  "$BT/apksigner" verify --print-certs "$apk" | grep -F "certificate SHA-256 digest: $cert"
done
cat > "$tmp/Pins.java" <<EOF
package dev.modkit.inbox;
final class Pins {
 static final String CERT="$cert";
 static final int[] SIZE={$(stat -c%s "$a"),$(stat -c%s "$b")};
 static final String[] SHA={"$(sha256sum "$a"|cut -d' ' -f1)","$(sha256sum "$b"|cut -d' ' -f1)"};
}
EOF
javac -d "$tmp/checks" "$tmp/Pins.java" "$BOX"/{Gate,Check}.java
java -cp "$tmp/checks" dev.modkit.inbox.Check "$a" "$b"
compile inbox "$tmp/Pins.java" "$BOX"/{Gate,Inbox,Share}.java
package_apk inbox "$BOX/manifest.xml" "$BOX/Inbox.apk"
"$BT/apksigner" verify --print-certs "$BOX/Inbox.apk"
"$BT/aapt2" dump permissions "$BOX/Inbox.apk"
sha256sum "$BOX/Inbox.apk"

compile transport "$tmp/Pins.java" "$BOX"/{Gate,Transport}.java
package_apk transport "$BOX/transport.xml" "$BOX/Transport.apk"
"$BT/apksigner" verify --print-certs "$BOX/Transport.apk"
if [ "${LOCAL_PAIR_TEST:-no}" = yes ]; then
  python3 "$BOX/test_sender.py" "$tmp" "$a" "$b"
  compile localpair "$tmp/Pins.java" "$BOX/Gate.java" "$tmp/Transport.java"
  package_apk localpair "$BOX/transport.xml" "$BOX/LocalPair.apk"
  (cd "$tmp" && zip -q localpair/base.apk assets/*.pkt)
  "$BT/zipalign" -f 4 "$tmp/localpair/base.apk" "$tmp/test-aligned.apk"
  "$BT/apksigner" sign --ks "$ks" --ks-pass env:TEST_PASS --out "$BOX/LocalPair.apk" "$tmp/test-aligned.apk"
fi
