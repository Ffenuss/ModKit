set -euo pipefail
echo '3862e62370033f16c2877f6e2105677838900aecff825e095b14be51c4f60c7f  ../virt-ack/Image' | sha256sum -c -
python3 - <<'PY'
import pathlib,zlib
data=pathlib.Path('../virt-ack/Image').read_bytes()
pathlib.Path('virt-v1.config').write_bytes(zlib.decompress(data[data.index(b'IKCFG_ST')+8:],31))
PY
echo '7e9c26f6b493ce274ccd0444b86eb4efa9d114cd8a0b7bc1166638060f216c3f  virt-v1.config' | sha256sum -c -
grep -x CONFIG_VIRTIO_BLK=y virt-v1.config
# Reuse the verified graphics binaries after the clean duplicate build in 52594148394.
echo '4f2a2fc64fae7886ed94be53bff4b7643a708e8c236f8b284b603c5b6271e70a  images/vendor.img' | sha256sum -c -
sudo apt-get update -qq
sudo apt-get install -y erofs-utils gdisk fdisk cpio lz4
mv images/vendor.img input.erofs
/usr/bin/fsck.erofs --extract="$PWD/verified" input.erofs
cp verified/bin/hw/android.hardware.composer.hwc3-service.drm composer3
echo '86a939c809c3bc4e3ee6705d4d89993ce547b8346a81d69b4dc7cd78d5fe19e8  verified/bin/hw/android.hardware.graphics.allocator-service.minigbm' | sha256sum -c -
echo '03619afd8be13db3dabfea3072c65759e276efa7335b7733ea39dcc7004ca918  A/allocator-service' | sha256sum -c -
readelf --dyn-syms -W A/allocator-service | grep AIBinder_markVintfStability
python3 - <<'PY'
import json
from pathlib import Path
pins=json.loads(Path('joint-v1.json').read_text())
pins['pair/allocator-service']='03619afd8be13db3dabfea3072c65759e276efa7335b7733ea39dcc7004ca918'
Path('joint-binder.json').write_text(json.dumps(pins,sort_keys=True))
PY
cp verified/lib64/hw/mapper.minigbm.so A/
python3 - <<'PY'
import pathlib,json,shutil
for p in json.load(open('graphics15.json'))['upstreamDeclarations']:
    dst=pathlib.Path(p)
    dst.parent.mkdir(exist_ok=True,parents=True)
    shutil.copyfile(next(pathlib.Path('verified/etc').rglob(dst.name)),dst)
PY
bash archives.sh
bash reference.sh
find ref/vendor -iname '*health*' -type f -exec sha256sum {} +
grep -i health ref/vendor/etc/init/*health*rc ref/vendor/etc/vintf/manifest/*health*xml ref/system/system/etc/selinux/plat_service_contexts || true
for h in ref/vendor/bin/hw/*health*; do
 readelf -d "$h" | grep NEEDED || true
 strings "$h" | grep -Ei 'battery|power_supply|goldfish|ranchu' | head -28 || true
done
grep CONFIG_POWER_SUPPLY virt-v1.config || true
mkdir -p images report/public
# Exact GPT numbers from fulldisk/disk.py. No new allow rules.
cat >> bsp/sepolicy/file_contexts <<'CTX'

/vendor/lib64/hw/mapper\.minigbm\.so u:object_r:same_process_hal_file:s0
/dev/hvc0 u:object_r:console_device:s0
/dev/dri u:object_r:gpu_device:s0
/dev/dri/card0 u:object_r:gpu_device:s0
/dev/dri/renderD128 u:object_r:gpu_device:s0
/dev/block/vda10 u:object_r:metadata_block_device:s0
/dev/block/vda11 u:object_r:userdata_block_device:s0
CTX
if grep -r -n 'service wait_for_keymaster' ref/system/system/etc/init ; then echo "Recheck SDK init ordering"; exit 1; fi
find ref/system/system -name '*keymaster*' | head -20
cat ref/system/system/etc/init/keystore2.rc || true
grep -E 'ro.hardware|ro.vendor.build.version.sdk|ro.vndk|ro.crypto|ro.board.api' ref/vendor/build.prop || true
grep -nE 'ro.crypto|first_api_level' ref/vendor/build.prop || true
grep -nE 'class_start early_hal|on late-fs|on early-fs' ref/system/system/etc/init/hw/init.rc
ls ref/system/system/bin | grep -Ei 'keymaster|keymint|mke2fs'
grep -E 'CONFIG_(DM_DEFAULT_KEY|FS_ENCRYPTION|FS_VERITY|BLK_INLINE_ENCRYPTION|DM_CRYPT)=' virt-v1.config
cat ref/vendor/etc/init/hw/init.ranchu.rc | sed -n '1,10p'
/usr/bin/dd if=vendor.img bs=1M skip=1 count=100 of=stock.ext4 status=none
echo '18db155908e85dd933cf2097bf9fa06469a30741f7fc38cb9e9bbbc467cf11d2  stock.ext4' | sha256sum -c -
sha256sum stock.ext4 partitions/vendor.img
stat -c '%s %n' stock.ext4 partitions/vendor.img
cmp stock.ext4 partitions/vendor.img || echo 'comparing installed service inputs individually to raw SDK partition'
mkdir stock
/usr/sbin/debugfs -R 'rdump / stock' stock.ext4 2>stock-extract.log
diff -qr stock ref/vendor | head -15 || true
sed '/^# Only copy transitive/i exec(compile(Path("mesa-bsp/install.py").read_text(), "mesa-bsp/install.py", "exec"))' vendor-v1.py > with-storage.py
sed -i 's/joint-v1.json/joint-binder.json/' with-storage.py
sed -i '/^\/dev\/block\/by-name\/userdata /s/,latemount,/,latemount,formattable,/' bsp/fstab.virt
grep -F 'latemount,formattable,quota,fileencryption=' bsp/fstab.virt
sed -n '/^git rev-parse HEAD$/,/^test "$full" = 0$/p; /^cat ref\/system\/system\/etc\/selinux\/plat_file_contexts/,/^\/usr\/bin\/fsck.erofs/p' trust-v1.sh > vendor-only.sh
sed -i 's/python3 vendor-v1.py/python3 with-storage.py\npython3 mesa-bsp\/sphal.py/' vendor-only.sh
sed -i '/^git -C hal-src rev-parse HEAD/,/^git -C sepolicy show HEAD:vendor/d' vendor-only.sh
grep -E 'vulkan|mapper|same_process_hal_file' ref/vendor/etc/selinux/vendor_file_contexts | head -25 || true
grep -E '/dev/dri|gpu_device' ref/vendor/etc/selinux/vendor_file_contexts | head -10 || true
grep -EH '^(ro.zygote|ro.*cpu.abilist|ro.hardware.egl)=' ref/{system/system,vendor}/build.prop || true
grep -E 'CONFIG_DRM(=|_VIRTIO_GPU)' virt-v1.config || true
grep -E 'dri/|gpu' ref/system/system/etc/ueventd.rc ref/vendor/etc/ueventd.rc || true
readelf -d A/allocator-service | grep NEEDED
strings A/allocator-service | grep -E '(/dev/dri|failed to|Failed to)' | head -25 || true
grep -E 'CONFIG_VIRTIO_CONSOLE|CONFIG_HVC' virt-v1.config || true
grep -E 'console_device|ttyAMA|hvc[0-9]|/dev/console|/system/bin/logcat' ref/{system/system,vendor}/etc/selinux/*file_contexts || true
grep -E 'ro.debuggable|ro.build.type' ref/system/system/build.prop
find ref -iname '*vulkan*so' -o -iname '*swiftshader*'
readelf -d ref/system/system/lib64/libEGL_angle.so | grep NEEDED
find ref -iname 'lib*egl*.so' -o -name '*GLES*.so' -o -name '*swiftshader*' -o -name '*angle*.so'
grep -A16 '^service console ' ref/system/system/etc/init/hw/init.rc || true
find ref -iname '*vkjson*' -o -iname '*vulkan*' | head -35

# In the disposable checkout include this BSP source in both policy builds.
sed -i '/^bash compile.sh/i cat se/vendor/hal_graphics_allocator_default.te\ncat se/vendor/hal_graphics_composer_default.te\ncat se/private/hal_graphics_allocator.te || true\ninstall -m644 storage/virt_composer.te se/vendor/virt_composer.te' policy.sh
# Exact native mapper instance in the vendor service manager context map.
grep -hE '^mapper/' ref/{vendor,system/system}/etc/selinux/*service_contexts || true
sed -i '/^\.\/checkfc linked.bin/a install -m644 storage/mapper_service_contexts "$dst/vendor_service_contexts"\n./checkfc -s linked.bin "$dst/vendor_service_contexts"' policy.sh
git init -q drm-events
git -C drm-events fetch -q --depth 1 https://android.googlesource.com/platform/external/drm_hwcomposer 6e158615ef02ea7b3da95ef8028ef3369125efca
git -C drm-events checkout -q FETCH_HEAD
git -C drm-events grep -nE 'RegisterHotplugHandler|UEventListener::Create|NETLINK_KOBJECT_UEVENT|setsockopt\(|recvmsg\(' -- '*.cpp'
# The guest uses a fixed GPU BDF. Match only read-only PCI discovery
# attributes for that device to the public Android GPU sysfs type.
sed -i '/^bash compile.sh/i cat mesa-bsp/gpu.genfs >> se/vendor/genfs_contexts' policy.sh
bash -eu -o pipefail vendor-only.sh
grep -Fx 'mapper/minigbm u:object_r:hal_graphics_mapper_service:s0' target/vendor/etc/selinux/vendor_service_contexts
grep -E 'libEGL_mesa|kms_swrast' report/needed.txt
strings softpipe/package/egl/libEGL_mesa.so | grep -E 'dri$|/dri/|swrast|gralloc|egl\.' | head -30 || true
du -h images/vendor.img
grep -Ei 'keymint|gatekeeper|keymaster' target/vendor/etc/selinux/vendor_file_contexts
sha256sum target/vendor/etc/fstab.virt
sha256sum images/vendor.img

bin=target/vendor/bin/hw/android.hardware.security.keymint-service
readelf -hld "$bin" | grep -E 'Machine:|Class:|interpreter|NEEDED'
grep -E 'IKeyMintDevice|IRemotelyProvisionedComponent|ISharedSecret|ISecureClock' ref/system/system/etc/selinux/plat_service_contexts
grep -i 'keymint-service' report/needed.txt || true
for file in globals service; do
  if curl -fsSL --max-time 15 "https://android.googlesource.com/platform/system/security/+/refs/tags/android-15.0.0_r1/keystore2/src/$file.rs?format=TEXT" | base64 -d > "$file.rs"; then
    sha256sum "$file.rs"
    if test "$file" = globals; then nl -ba globals.rs | sed -n '184,234p'; fi
  fi
done
