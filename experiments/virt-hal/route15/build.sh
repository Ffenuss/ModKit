set -euo pipefail
for f in art/artd/artd.cc art/artd/artd_main.cc art/artd/file_utils.cc art/artd/utils.cc art/runtime/runtime.cc build/target/product/runtime_libart.mk;do
 repo=${f%%/*}
 echo "$f"
 if curl -fsSL --retry 2 "https://android.googlesource.com/platform/$repo/+/refs/tags/android-15.0.0_r1/${f#*/}?format=TEXT" | base64 -d >src;then
 sha256sum src
 grep -C6 -Ei 'dex2oat64|dex2oat32|Dex2OatBinary' src || true
 fi
done
