set -euo pipefail
cd "$(dirname "$0")/../fulldisk"
bash test.sh
grep -Ei -A4 'ALSA device list|virtio.snd|virtio.sound|soundcard|snd_pcm|/dev/snd|audio_policy|IModule/default|IFactory/default|audioserver.*signal|avc:.*audio' android.log | sed -n '1,95p' || true
grep -F 'init second stage started' android.log
grep -Ei 'virtio[_ -]?(sound|snd).*pcm|#[0-9]+: .*virt(io|IO)|virtio[_-]snd.*stream' android.log
