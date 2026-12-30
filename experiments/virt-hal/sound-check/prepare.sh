set -eu
python3 - <<'PY'
from pathlib import Path
p=Path("Probe.java")
s=p.read_text().replace('"-monitor","none"', '"-monitor","none","-audiodev","wav,id=guest,path="+dir.resolve("pcm.wav"),"-device","virtio-sound-pci,audiodev=guest,streams=1,addr=0x6"')
assert 'pcm.wav' in s
p.write_text(s)
PY
# One output only, no microphone or network, no audio data exported.
sed -i 's/210000/165000/g;s/waitFor(250/waitFor(205/g' ../storage/boot.sh
bash ../storage/boot.sh