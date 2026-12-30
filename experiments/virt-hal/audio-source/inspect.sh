set -euo pipefail
base=https://android.googlesource.com/platform/hardware/interfaces/+/refs/tags/android-15.0.0_r1/audio/aidl/default
for f in Android.bp main.cpp Module.cpp ModulePrimary.cpp Stream.cpp primary/StreamPrimary.cpp primary/PrimaryMixer.cpp alsa/ModuleAlsa.cpp alsa/StreamAlsa.cpp usb/ModuleUsb.cpp Config.cpp; do
 echo "SOURCE $f"
 if curl -fsSL --retry 2 "$base/$f?format=TEXT" | base64 -d > src; then
 sha256sum src
 grep -En 'alsa|stub|primary|Module::Type|ModulePrimary|tinyalsa|StreamStub|ModuleUsb|lib.*audio|android.hardware.audio.*V[12]|license|pcm_open|Card|Device|Mixer|StreamPrimary|StreamAlsa|StreamStub|profile' src | head -35 || true
 fi
done
curl -fsSL --retry 2 https://raw.githubusercontent.com/qemu/qemu/v9.2.0/hw/audio/virtio-snd.c > snd
sha256sum snd
grep -nE 'VIRTIO_SND_D_OUTPUT|VIRTIO_SND_D_INPUT|streams"|stream_id %' snd | tail -19
