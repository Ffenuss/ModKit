import subprocess,os,time
from pathlib import Path
tmp=Path(os.environ['PAIR_TMP'])
p=subprocess.Popen(['/usr/bin/python3','-u','run.py','serve'],cwd=tmp,stdout=subprocess.PIPE,text=True)
try:
    assert p.stdout.readline().strip()=='READY loopback'
    subprocess.run(['python3','experiments/virt-hal/mode-port/outer.py'],check=True)
finally:
    (tmp/'done').touch()
    p.wait(timeout=15)
    subprocess.run(['adb','logcat','-d','-s','VMGrant:I'])
