import hashlib,re,subprocess,time,xml.etree.ElementTree as ET
from pathlib import Path
pkg="dev.modkit.orbitlocal"
def adb(*args):
    return subprocess.check_output(["adb",*map(str,args)],text=True).strip()
def sh(*args):return adb("shell",*args)
pid=None
def logs():
    return "\n".join(s for s in adb("logcat","-d","--pid="+pid).splitlines()
                     if any(k in s for k in ["ORBIT_","godot","FATAL EXCEPTION","OrbitModes","SCRIPT ERROR"]))
def event(pattern):
    for _ in range(55):
        s=logs()
        found=re.search(pattern,s)
        if found:return found
        time.sleep(.35)
    raise AssertionError(s[-2400:])
def check_hash():
    path=sh("pm","path",pkg)
    assert path.startswith("package:") and "\n" not in path
    assert sh("sha256sum",path[8:]).split()[0]==digest
def choose(slot,hits):
    global pid
    sh("am","force-stop",pkg)
    last=pid
    for _ in range(20):
        if not sh("pidof",pkg,"||","true"):break
        time.sleep(.2)
    time.sleep(.8)
    sh("am","start","-W","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-p",pkg)
    for _ in range(45):
        pid=sh("pidof",pkg,"||","true")
        if pid.isdigit() and pid!=last:break
        time.sleep(.25)
    assert pid.isdigit() and pid!=last,(pid,last)
    print("cold PID",pid,flush=True)
    label={"original":"Оригинал · 27","A":"A · 40","B":"B · 20","cancel":"Отмена"}[slot]
    for _ in range(12):
        sh("uiautomator","dump","/data/local/tmp/choice.xml")
        tree=ET.fromstring(sh("cat","/data/local/tmp/choice.xml"))
        # Android 15's first fullscreen tutorial can cover the game dialog on a fresh AVD.
        system={v.get("text"):v for v in tree.iter("node") if v.get("package")=="android"}
        if "Viewing full screen" in system and "Got it" in system:
            x,y,r,b=map(int,re.findall(r"\d+",system["Got it"].get("bounds")))
            sh("input","tap",(x+r)//2,(y+b)//2)
            print("Fullscreen tutorial acknowledged",flush=True)
            continue
        node=next((v for v in tree.iter("node") if v.get("package")==pkg and v.get("text","").casefold()==label.casefold()),None)
        if node is not None:break
    assert node is not None, ([(e.get("text"),e.get("package")) for e in tree.iter("node")][-15:], logs()[-2000:])
    assert "ORBIT_READY" not in logs()
    x,y,r,b=map(int,re.findall(r"\d+",node.get("bounds")))
    sh("input","tap",(x+r)//2,(y+b)//2)
    if slot=="cancel":
        time.sleep(1)
        assert "ORBIT_READY" not in logs()
        print("Choice cancelled",flush=True)
        return
    ready=event(r"ORBIT_READY (\w+) (\d+) (\d+) (\d+) (\d+) (\d+) (\d+)")
    print(ready.group(0),flush=True)
    assert ready[1]==slot and int(ready[2])=={"original":27,"A":40,"B":20}[slot] and int(ready[3])==hits
    check_hash()
    time.sleep(1.2)
    coords=tuple(map(int,ready.groups()[3:]))
    # Verify that the game also drew its light target on the dark playing field.
    import struct
    img=subprocess.check_output(["adb","exec-out","screencap"])
    width,height,fmt=struct.unpack_from("<III",img)
    start=len(img)-width*height*4
    assert start in (12,16) and fmt in (1,2),(width,height,fmt,start)
    x,y=coords[:2]
    center=start+4*(y*width+x)
    rgb=list(img[center:center+3])
    print("target RGB",rgb,flush=True)
    assert min(rgb)>140 and rgb[0]>200,(coords,rgb)
    return coords
def touch(point,slot,expected,seq=1):
    sh("input","tap",*point)
    result=event(r"ORBIT_RESULT (\w+) "+str(seq)+r" (\d+) (\d+) (\d+) (\d+)")
    print(result.group(0),flush=True)
    assert result[1]==slot and int(result[2])==expected,logs()[-1300:]
    assert abs(int(result[5])-(0 if seq==2 else 34))<=3
digest=hashlib.sha256(Path("orbit.apk").read_bytes()).hexdigest()
assert "Success" in adb("install","-R","orbit.apk")
check_hash()
x,y,u,v=choose("original",0)
touch((u,v),"original",0)
touch((x,y),"original",1,2)
choose("cancel",0)
for start in [0,1]:
    x,y,u,v=choose("A",start)
    touch((u,v),"A",start+1)
x,y,u,v=choose("B",0)
touch((u,v),"B",0)
for name,value in [("original",1),("A",2),("B",0)]:
    choose(name,value)
check_hash()
print("ORBIT_SLOTS_OK original=1 A=2 B=0",digest,flush=True)
