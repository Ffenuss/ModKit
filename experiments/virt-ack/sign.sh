#!/bin/bash
# SPDX-License-Identifier: MIT
set -euo pipefail
sha256sum -c inputs.sha256
mkdir -p gki
cp generate_gki_certificate.py gki/
python3 mkbootimg.py --header_version 4 --kernel Image --output boot.img
umask 077
keydir=$(mktemp -d)
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:4096 -out "$keydir/test.pem" 2>/dev/null
openssl pkey -in "$keydir/test.pem" -pubout -out "$keydir/pub.pem"
python3 avbtool.py version
python3 avbtool.py add_hash_footer --partition_name boot --partition_size 134217728 --image boot.img --algorithm SHA256_RSA4096 --key "$keydir/test.pem"
python3 avbtool.py make_vbmeta_image --algorithm SHA256_RSA4096 --key "$keydir/test.pem" --include_descriptors_from_image boot.img --output vbmeta.img
for image in boot.img vbmeta.img; do
    python3 avbtool.py info_image --image "$image"
    python3 avbtool.py verify_image --image "$image" --key "$keydir/pub.pem"
done
sha256sum boot.img vbmeta.img "$keydir/pub.pem"
echo "OFFLINE_BOOT_ONLY no firmware, init_boot, vendor_boot or vendor trusted at runtime"
