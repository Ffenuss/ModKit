set -eu
grep -E '^(# )?CONFIG_(SOUND|SND|SND_VIRTIO|SND_PCM|SND_INTEL8X0|SND_HDA_INTEL)(=| )' virt-v1.config || true
strings ../qemu/libvirtprobe.so | grep -Ei 'virtio-sound|virtio-snd|intel-hda|AC97|audiodev|wav-audio' | cut -c1-125 | head -25 || true
find ref/vendor/{bin,lib64/hw,etc/vintf,etc/init,etc} -maxdepth 2 -type f -iname '*audio*' | sort -u | xargs -r sha256sum
for a in ref/vendor/bin/hw/*audio* ref/vendor/lib64/hw/audio.*so; do
 test -f "$a" || continue
 echo "AUDIO $a"
 readelf -d "$a" | grep NEEDED
 strings "$a" | grep -Ei 'alsa|virtio|goldfish|ranchu|/dev/snd|IModule/|IConfig/|IFactory/' | cut -c1-160 | head -24 || true
done
cat ref/vendor/etc/init/*audio*rc ref/vendor/etc/vintf/manifest/*audio*xml || true
grep -E 'audio\.(core|effect)' ref/system/system/etc/selinux/plat_service_contexts || true

for f in ref/vendor/lib64/hw/*audio@*so ref/vendor/lib64/hw/*audio.legacy*so; do
 echo "$f"; readelf -d "$f" | grep NEEDED; strings "$f" | grep -Ei 'tinyalsa|alsa|pcm_|virtio|ranchu|goldfish|ro.hardware.audio' | cut -c1-165 | head -32 || true
done
cat ref/vendor/etc/{primary_audio_policy_configuration,audio_policy_configuration}.xml
find ref/vendor/lib64 -iname '*effect*' -o -iname '*audio*impl*'
strings ../qemu/libvirtprobe.so | grep -Ei 'virtio-sound|virtio-snd|^wav$|virtio-sound-pci' | head -40 || true
