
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
