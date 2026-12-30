set -euo pipefail
cd "$(dirname "$0")/../fulldisk"
bash test.sh
grep -Ei -A4 'ALSA device list|virtio.snd|virtio.sound|soundcard|snd_pcm|/dev/snd|audio_policy|IModule/default|IFactory/default|audioserver.*signal|avc:.*audio' android.log | sed -n '1,95p' || true
grep -F 'init second stage started' android.log
grep -Ei 'virtio[_ -]?(sound|snd).*pcm|#[0-9]+: .*virt(io|IO)|virtio[_-]snd.*stream' android.log

grep -F '#0: VirtIO SoundCard at pci/0000:00:06.0' android.log
grep -E 'virtio_gpu|virtio_blk|0000:00:03.0|SurfaceFlinger|surfaceflinger|audioserver' android.log | tail -24
adb exec-out run-as dev.modkit.indexprobe cat cache/trace.log > "$RUNNER_TEMP/audio-trace"
grep -Ei 'AudioFlinger::onFirstRef|IModule/default|IFactory/default|[EF] (audio|zygote)|fatal signal|softpipe' "$RUNNER_TEMP/audio-trace" | cut -c1-240 | sed -n '1,20p' || true
grep -Ei 'RenderEngine: renderer +: .*softpipe' "$RUNNER_TEMP/audio-trace"
if grep -E "Service 'surfaceflinger'.*(received signal|exited)" android.log; then exit 1; fi
