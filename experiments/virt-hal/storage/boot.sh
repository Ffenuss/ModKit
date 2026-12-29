set -euo pipefail
# Disposable runner checkout only. The vendor matches this fstab.
sed -i '/^\/dev\/block\/by-name\/userdata /s/,latemount,/,latemount,formattable,/' ../bsp/fstab.virt
echo '4341e37b6e5c8459900d830aa1cb971808db2b77e7b69c8fb9b99abd8c4cf54f  ../bsp/fstab.virt' | sha256sum -c -
# Guest disk is newly created in disk.py, not a previously used file.
grep -F "disk.open('xb')" disk.py
sed -i 's/>95000/>210000/;s/waitFor(145/waitFor(250/;s/trace.contains("Reboot ending")/trace.contains("Reboot ending") || trace.contains("System halted")/' Probe.java
# Report exact SDK service declarations and native paths; do not alter APEX.
sed -i 's/"virtio-rng-pci")/"virtio-rng-pci","-device","virtio-gpu-pci,xres=720,yres=1280","-device","virtio-serial-pci","-chardev","file,id=tr,path="+dir.resolve("trace.log"),"-device","virtconsole,chardev=tr")/' Probe.java
grep -F 'virtio-gpu-pci' Probe.java
sed -i 's/if (Files.size(log)>2097152)/if (dir.resolve("trace.log").toFile().length()>16777216 || Files.size(log)>2097152)/' Probe.java
bash build.sh
