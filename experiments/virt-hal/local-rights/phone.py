from test_local import *
from cryptography.hazmat.primitives.serialization import PublicFormat

def run(*args):
    return subprocess.check_output(args,timeout=45).decode()
def android():
    ids=setup()
    auth,r=start("rights")
    store,s=start("store",r)
    for name in ("base","training"):
        require(call(s,"/v1/profiles",profile(name),"publisher","PUT")[0]==200)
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
    # Ephemeral client-only credentials in a disposable test APK. Never upload.
    run("bash",str(src.with_name("phone.sh")),str(src.parent))
    for port,target in [(19441,r),(19442,s)]:run("adb","reverse","tcp:"+str(port),"tcp:"+str(target))
    run("adb","install","test.apk")
    run("adb","shell","am","start","-W","-n","dev.modkit.rights/.Phone")
    seen=set()
    for _ in range(115):
        log=run("adb","logcat","-d","-s","RightsTest:I","AndroidRuntime:E")
        if "FAILED" in log or "FATAL EXCEPTION" in log:break
        if "REVOKE" in log and "REVOKE" not in seen:
            with sqlite3.connect("rights/data.db") as db:db.execute("UPDATE users SET level=0,epoch=2 WHERE level=1")
            seen.add("REVOKE")
        if "STOP" in log and "STOP" not in seen:
            auth.terminate();auth.wait()
            seen.add("STOP")
        if "PASS complete" in log:break
        time.sleep(1)
    print(log[-2000:])
    require(len(seen)==2 and "PASS complete" in log)
os.umask(0o077)
with tempfile.TemporaryDirectory() as d:
    os.chdir(d)
    try:android()
    finally:
        for p in children:
            if p.poll() is None:p.terminate()
            p.wait()
        for port in (19441,19442):subprocess.run(["adb","reverse","--remove","tcp:"+str(port)])
