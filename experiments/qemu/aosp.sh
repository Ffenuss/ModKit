#!/usr/bin/env bash
set -euo pipefail
zip=arm64-v8a-35_r02.zip
curl -fsSL --retry 2 "https://dl.google.com/android/repository/sys-img/android/$zip" -o "$zip"
echo "1e6ae4fca6449c07278a333311f0ef29c5101d1e3e18ba48fbe9bd2dc5006926  $zip" | sha256sum -c -
unzip -p "$zip" arm64-v8a/kernel_cmdline.txt
echo
mkdir aosp
unzip -j "$zip" '*/kernel-ranchu' '*/ramdisk.img' '*/system.img' '*/vendor.img' '*/encryptionkey.img' -d aosp
cd aosp
# Disposable SDK emulator disk only. Inspect the partition table, never dump data.
python3 - <<'PY'
import struct
with open("encryptionkey.img","rb") as src:
    src.seek(512)
    header=src.read(512)
    assert header[:8]==b"EFI PART"
    lba,count,size=struct.unpack_from("<QII",header,72)
    assert 1<=count<=256 and size==128
    src.seek(lba*512)
    names=[src.read(size)[56:128].decode("utf-16le").rstrip(chr(0)) for _ in range(count)]
    print("metadata GPT match:", "metadata" in names)
    assert "metadata" in names
PY
gzip -dc kernel-ranchu > kernel
file *
wc -c *
sha256sum * | tee ../inputs.sha256
for disk in system.img vendor.img; do
    fdisk -l "$disk" || true
done

for image in system.img vendor.img encryptionkey.img; do
    sfdisk -d "$image" | grep 'name=' | sed -E 's/.*name=//' || true
done
# SDK ramdisk consists of concatenated legacy LZ4 archives.
python3 - <<'PY'
import subprocess, pathlib, re
data=pathlib.Path('ramdisk.img').read_bytes()
magic=bytes.fromhex('02214c18')
for chunk in data.split(magic)[1:]:
    end=0
    while end+4<=len(chunk):
        size=int.from_bytes(chunk[end:end+4],'little')
        if size==0 or end+4+size>len(chunk): break
        end+=4+size
    raw=subprocess.run(['lz4','-dc'],input=magic+chunk[:end],stdout=subprocess.PIPE,check=True).stdout
    for match in re.finditer(b'07070[12][0-9A-Fa-f]{104}',raw):
        hdr=match.group()
        start=match.end()
        name=raw[start:start+int(hdr[94:102],16)-1]
        if b'fstab' in name:
            off=(start+len(name)+4)&~3
            print(name,raw[off:off+int(hdr[54:62],16)].decode(errors='replace')[:3500])
PY

# Read the signed image header only. This is not verification of a trust chain.
python3 - <<'PY'
import struct
with open('system.img','rb') as disk:
    disk.seek(512)
    h=disk.read(512)
    assert h[:8]==b'EFI PART'
    off,count,size=struct.unpack_from('<QII',h,72)
    assert count<=256 and size==128
    disk.seek(off*512)
    for i in range(count):
        entry=disk.read(size)
        if entry[56:].decode('utf-16le').rstrip(chr(0))=='vbmeta':
            disk.seek(struct.unpack_from('<Q',entry,32)[0]*512)
            header=disk.read(256)
            assert header[:4]==b'AVB0'
            print('SDK vbmeta algorithm',int.from_bytes(header[28:32],'big'),'flags',int.from_bytes(header[120:124],'big'))
            break
    else:
        raise ValueError('missing vbmeta')
PY
# Never format an existing file. This private blank volume is for a single CI test.
tmp=$(mktemp -d)
truncate -s 1G "$tmp/userdata"
mkfs.ext4 -q -b 4096 -I 256 -m 0 -L userdata -O encrypt,quota,project,verity,extra_isize -E lazy_itable_init=0,lazy_journal_init=0 "$tmp/userdata"
e2fsck -fn "$tmp/userdata"
tune2fs -l "$tmp/userdata" | grep 'Filesystem features'
sha256sum "$tmp/userdata" | cut -d' ' -f1 > ../userdata.sha
gzip -1c "$tmp/userdata" > ../blank.gz
