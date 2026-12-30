set -eu
cp ../mesa-check/Scanout.java .
python3 - <<'PY'
from pathlib import Path
p=Path("Probe.java")
s=p.read_text().replace('"-monitor","none"', '"-monitor","none","-qmp","unix:"+dir.resolve("gpu.qmp")+",server=on,wait=off"')
s=s.replace('while (p.isAlive()) {','''int shot=0;
            while (p.isAlive()) {
                if (shot<4 && SystemClock.elapsedRealtime()-start >= 120000+shot*27000) {
                    Scanout.take(dir,shot++);
                }''')
assert 'gpu.qmp' in s and 'Scanout.take' in s
p.write_text(s)
PY
bash ../storage/boot.sh
