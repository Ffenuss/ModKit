from test_local import *
from cryptography.hazmat.primitives.serialization import PublicFormat

def run(*args):
    return subprocess.check_output(args,timeout=45).decode()
if sys.argv[1]=="prepare":
    os.umask(0o077)
    ids=setup()
    a=Path("assets");a.mkdir()
    shutil.copy("ca.pem",a)
    for n in ("rights","store"):
        pub=Ed25519PublicKey.from_public_bytes(Path(n+".pub").read_bytes())
        (a/(n+".der")).write_bytes(pub.public_bytes(Encoding.DER,PublicFormat.SubjectPublicKeyInfo))
    for n in ("free","vip"):
        shutil.copy(n+".pem",a)
        openssl("pkcs8","-topk8","-nocrypt","-in",n+".key","-outform","DER","-out",str(a/(n+".der")))
        with sqlite3.connect("rights/data.db") as db:
            sub,=db.execute("SELECT subject FROM users WHERE session=?",(ids[n],)).fetchone()
        (a/(n+".txt")).write_text(ids[n]+" "+sub)
    sys.exit(0)
auth,r=start("rights")
store,s=start("store",r)
try:
    for name in ("base","training"):
        require(call(s,"/v1/profiles",profile(name),"publisher","PUT")[0]==200)
    for port,target in [(19441,r),(19442,s)]:run("adb","reverse","tcp:"+str(port),"tcp:"+str(target))
    import xml.etree.ElementTree as ET,re
    def see(label,click=False):
        for _ in range(16):
            time.sleep(.7)
            run("adb","shell","uiautomator","dump","/sdcard/flow.xml")
            nodes=list(ET.fromstring(run("adb","shell","cat","/sdcard/flow.xml")).iter("node"))
            for node in nodes:
                if (not click or node.get("clickable")=="true") and node.get("text","").lower().startswith(label.lower()) and node.get("package","").startswith("dev.modkit.waveskit."):
                    print("VISIBLE",label,node.get("package"),flush=True)
                    if click:
                        x,y,X,Y=map(int,re.findall(r'\d+',node.get('bounds')))
                        run("adb","shell","input","tap",str((x+X)//2),str((y+Y)//2))
                    return
        print("LAST", [x.get("text","") for x in nodes if x.get("text")][:12])
        print(run("adb","logcat","-d","-s","AndroidRuntime:E")[-1150:])
        raise AssertionError(label)
    run("adb","shell","monkey","-p","dev.modkit.waveskit.control","-c","android.intent.category.LAUNCHER","1")
    see("Открыть Волны",True)
    see("Free запрос VIP",True)
    see("Оригинал · профиль недоступен")
    for name,hp in [("Free 100",20),("VIP 150",15)]:
        see(name,True)
        see("Волна 1 · здоровье 30")
        see("Статус · Профиль · "+name.split()[0])
        see("Удар",True)
        see("Волна 1 · здоровье "+str(hp))
        if hp==20:see("Оригинал · профиль недоступен")
    with sqlite3.connect("rights/data.db") as db:db.execute("UPDATE users SET level=0,epoch=epoch+1 WHERE level=1")
    see("Оригинал · профиль недоступен")
    auth.terminate();auth.wait()
    see("Free 100",True)
    time.sleep(3)
    see("Оригинал · профиль недоступен")
    see("Играть без профиля",True)
    see("Волна 1 · здоровье 30")
    see("Статус · Оригинал")
    see("Удар",True)
    see("Волна 1 · здоровье 20")
    print("PASS authorized manager free 20 VIP 15 revoked offline original 20")
finally:
    for p in children:
        if p.poll() is None:p.terminate()
        p.wait()
    for port in (19441,19442):subprocess.run(["adb","reverse","--remove","tcp:"+str(port)])
