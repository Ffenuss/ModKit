import subprocess,os,time
from pathlib import Path
tmp=Path(os.environ['PAIR_TMP'])
p=subprocess.Popen(['/usr/bin/python3','-u','run.py','serve'],cwd=tmp,stdout=subprocess.PIPE,text=True)
try:
    assert p.stdout.readline().strip()=='READY loopback'
    import threading
    def profile():
        for i in range(120):
            if p.poll() is not None:return
            s=subprocess.run(['adb','shell','ps','-A','-o','PID,TIME,RSS,NAME'],capture_output=True,text=True)
            rows=[v for v in s.stdout.splitlines() if 'virtprobe' in v or 'waveshost' in v]
            if rows:print("COST",int(time.monotonic()),rows,flush=True)
            time.sleep(30)
    threading.Thread(target=profile,daemon=True).start()
    subprocess.run(['python3','experiments/virt-hal/mode-port/outer.py'],check=True)
finally:
    (tmp/'done').touch()
    p.wait(timeout=15)
    subprocess.run(['adb','logcat','-d','-s','VMGrant:I'])
