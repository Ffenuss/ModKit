set -euo pipefail
mkdir proof
out=$PWD/proof
exec > >(tee "$out/kernel.txt") 2>&1
export LC_ALL=C TZ=UTC KBUILD_BUILD_VERSION=1 SOURCE_DATE_EPOCH=1725148800
set -euo pipefail
cd ../virt-ack
sudo apt-get update -qq
sudo apt-get install -y clang-18 lld-18 llvm-18 flex bison bc libssl-dev libelf-dev dwarves zstd gdisk cpio lz4
curl -fLsS --retry 2 --max-time 210 https://codeload.github.com/aosp-mirror/kernel_common/tar.gz/3883774301afca050e47c8c864fcdc74ee0116ea -o ack.tar.gz

sha256sum /usr/bin/{clang-18,ld.lld-18,pahole}
df -h .
src=kernel_common-3883774301afca050e47c8c864fcdc74ee0116ea
for n in A B;do
 mkdir fresh
 cp board.sh config.py virt.fragment fresh/
 ln "$PWD/ack.tar.gz" fresh/ack.tar.gz
 (
 cd fresh
 sed '/^df -B1/,$d' board.sh | bash
 echo '7e9c26f6b493ce274ccd0444b86eb4efa9d114cd8a0b7bc1166638060f216c3f  virt.config' | sha256sum -c -
 cd "$src"
 export ARCH=arm64 LLVM=-18 KBUILD_BUILD_USER=modkit KBUILD_BUILD_HOST=ci KBUILD_BUILD_TIMESTAMP='2024-09-01 00:00:00 UTC'
 make -j4 certs/ >../cert.log || { tail ../cert.log; exit 1; }
 chmod 600 certs/signing_key.pem
 echo "$n initial DER"
 sha256sum certs/signing_key.x509
 if [[ $n == B ]];then
   install -m600 "../../A/$src/certs/signing_key.pem" certs/signing_key.pem
 fi
 make -j4 Image >../image.log || { tail ../image.log; exit 1; }
 sha256sum certs/signing_key.x509 certs/system_certificates.o arch/arm64/boot/Image
 cat include/generated/compile.h
 scripts/extract-ikconfig arch/arm64/boot/Image >../embedded.config
 cmp .config ../embedded.config
 llvm-readelf-18 -n vmlinux | grep 'Build ID' || true
 llvm-readelf-18 -SW vmlinux >"$out/$n-sections.txt"
 python3 - <<'PY'
from pathlib import Path
data=Path("arch/arm64/boot/Image").read_bytes()
assert Path("certs/signing_key.x509").read_bytes() in data
PY
 )
 mv fresh "$n"
 df -h .
done
cmp A/$src/certs/signing_key.x509 B/$src/certs/signing_key.x509
for n in A B;do
 (cd "$n/$src"; find . -name '*.o' -type f -print0 | LC_ALL=C sort -z | xargs -0 sha256sum) >"$out/$n-objects.txt"
done
diff -u "$out/A-objects.txt" "$out/B-objects.txt" | head -35 || true
python3 - "$src" <<'PY'
import sys,pathlib
a,b=(pathlib.Path(n,sys.argv[1],"arch/arm64/boot/Image").read_bytes() for n in "AB")
delta=[i for i,(x,y) in enumerate(zip(a,b)) if x!=y]
print("different bytes",len(delta),delta[:5],delta[-5:])
PY
cmp A/$src/arch/arm64/boot/Image B/$src/arch/arm64/boot/Image
echo MATCH_KERNEL
