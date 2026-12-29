#!/bin/bash
set -euo pipefail
echo '94a1d7e36851598f730ddba6521d1631928ba3190fa1a089336113ddfbb82ecd  ota.zip' | sha256sum -c -
unzip -oq ota.zip -d ota
export PATH="$PWD/ota/bin:$PATH"
sha256sum ota/bin/{checkvintf,lpunpack}
checkvintf --help 2>&1 | head -60 || true
mkdir partitions ref
dd if=system.img bs=1M skip=2 count=1544 of=super.raw status=none
dd if=vendor.img bs=1M skip=1 count=100 of=partitions/vendor.img status=none
lpunpack super.raw partitions
file partitions/*
sha256sum partitions/*
for img in partitions/*.img; do
  part=$(basename "$img" .img)
  part=${part%_a}
  [[ -s "$img" ]] || continue
  [[ "$part" == *_b ]] && continue
  dst="$PWD/ref/$part"
  mkdir -p "$dst"
  if file "$img" | grep -qi erofs; then
    /usr/bin/fsck.erofs --extract="$dst" "$img"
  else
    /usr/sbin/debugfs -R "rdump / $dst" "$img" 2>"$part.log"
    head -4 "$part.log"
  fi
done
find ref -path '*/etc/vintf/manifest.xml' -o -name '*composer*.so' -o -name '*graphics.allocator*' -o -name 'mapper.*.so'
find ref -name build.prop | head -15
find ref -name '*composer*service*' -type f | while read -r path; do
  if file "$path" | grep -q ELF; then
    echo "$path"
    readelf -h -d "$path" | grep -E 'Machine:|NEEDED'
  fi
done
find ref -name 'compatibility_matrix.202404.xml'
du -sh ref
