# SPDX-License-Identifier: MIT
import sys,re,subprocess,time,struct,threading
from pathlib import Path
from xml.etree import ElementTree as ET

api=sys.argv[1]
out=Path("report")
out.mkdir(exist_ok=True)
pkg="org.modkit.kmssurface"
def adb(*args):
    return subprocess.check_output(["adb",*map(str,args)],timeout=25).decode().strip()
def sh(*args):return adb("shell",*args)
def logs():return adb("logcat","-d","-s","KmsTest","AndroidRuntime","libc")
def rss():
    rows=sh("ps","-A","-o","RSS,NAME").splitlines()
    return [int(row.split()[0]) for row in rows if row.endswith("libvm.so")]
samples=[]
stop=threading.Event()
def sample():
    while not stop.is_set():
        samples.append((time.monotonic(),rss()))
        stop.wait(.35)
def wait(token,count):
    for _ in range(120):
        lines=logs()
        assert "FAIL" not in lines and "FATAL EXCEPTION" not in lines,lines[-1300:]
        if lines.count(token)>=count:return lines
        time.sleep(.25)
    raise AssertionError((token,count,logs()[-1100:]))
def tap(point):sh("input","tap",*point)
def center(v):
    x,y,r,b=map(int,re.findall(r"\d+",v.get("bounds")))
    return (x+r)//2,(y+b)//2
total=0
frames={}
state={}
def observe(n,expected):
    global total
    total+=n
    entries=[l.split("VISIBLE ")[1] for l in wait("VISIBLE ",total).splitlines() if "VISIBLE " in l]
    assert len(entries)==total,entries
    for line in entries[-n:]:
        print("VISIBLE",api,line,flush=True)
        name,seq,ram,disk,h,color,fb,scan,surface,*latency=line.split()
        assert int(seq)==int(ram) and int(h,16)==int(scan[5:],16)==int(surface[8:],16)
        if int(seq)>0: assert frames[name][1]!=fb and frames[name][0]!=color
        state[name]=(int(ram),int(disk))
        frames[name]=(color,fb)
    assert state==expected,(state,expected)
    time.sleep(.18)
    raw=subprocess.check_output(["adb","exec-out","screencap"])
    w,h,fmt=struct.unpack_from("<III",raw)
    offset=len(raw)-4*w*h
    assert fmt in (1,2) and offset in (12,16)
    for name,(color,_) in frames.items():
        x,y=coords[name]
        pos=offset+4*(y*w+x)
        assert raw[pos:pos+3].hex()==color,(name,raw[pos:pos+3].hex(),color)
    (out/f"{api}-{total}.png").write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"]))

assert sh("getprop","ro.build.version.sdk")==api
assert "Success" in adb("install","-R","probe.apk")
adb("logcat","-c")
sh("am","start","-W","-n",pkg+"/.Probe")
sh("uiautomator","dump","/data/local/tmp/kms.xml")
nodes=list(ET.fromstring(sh("cat","/data/local/tmp/kms.xml")).iter("node"))
coords={v.get("content-desc")[-1]:center(v) for v in nodes if v.get("content-desc","").startswith("Linux ")}
power,=[center(v) for v in nodes if v.get("text")=="START"]
print("UI",coords,power,flush=True)
assert set(coords)=={"A","B"}
thread=threading.Thread(target=sample,daemon=True)
thread.start()
try:
    tap(power)
    observe(2,{"A":(0,0),"B":(0,0)})
    assert len(rss())==2
    tap(coords["A"])
    observe(1,{"A":(1,1),"B":(0,0)})
    tap(coords["B"])
    observe(1,{"A":(1,1),"B":(1,1)})
    tap(coords["A"])
    observe(1,{"A":(2,2),"B":(1,1)})
    tap(power)
    wait("STOPPED",1)
    assert not rss()
    tap(power)
    observe(2,{"A":(0,2),"B":(0,1)})
    tap(coords["B"])
    observe(1,{"A":(0,2),"B":(1,2)})
    tap(power)
    wait("STOPPED",2)
    assert not rss()
    tap(power)
    time.sleep(.2)
    tap(power)
    wait("STOPPED",3)
    assert not rss()
    print("SURFACE_OK",api,flush=True)
finally:
    stop.set()
    thread.join(5)
    data=logs()
    (out/f"{api}.log").write_text(data)
    print(data[-3400:])
    (out/f"{api}-rss.txt").write_text("\n".join(map(str,samples)))
    print("RSS_KiB",api,"one",max((max(r) for _,r in samples if r),default=0),
          "sum",max((sum(r) for _,r in samples),default=0),flush=True)
    sh("am","force-stop",pkg)
