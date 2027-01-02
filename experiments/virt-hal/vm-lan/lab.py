"""Isolated two-address lab. No real users. Run via run.sh only."""
import os, sys, tempfile, subprocess, shutil, json, hashlib, sqlite3, secrets
from pathlib import Path
from cryptography.hazmat.primitives import serialization as ser,hashes
from cryptography.hazmat.primitives.asymmetric import ec,ed25519
from cryptography.exceptions import InvalidSignature
os.umask(0o077)
root=Path(__file__).resolve().parents[1]
AUTH,STORE="192.168.87.10","192.168.87.11"
def checknet():
    assert not os.getuid()==0
    assert not subprocess.check_output(["ip","route","show","default"])
    assert {d['ifname'] for d in json.loads(subprocess.check_output(["ip","-j","link"]))}=={"lo","mkprivate"}
def prepare(work):
    # Use the exact signed-receipt service overlay, without touching the checkout.
    for name in ("vm-rights","local-rights","power-rights","connected","mode-binder"):
        shutil.copytree(root/name,work/name)
    subprocess.run([sys.executable,str(work/"vm-rights/stage.py")],check=True)
    template=(work/"local-rights/service.py").read_text()
    for a,b in [('58625dc206ae71440ea4786b68e7fc96f6504894c308e3ee8fd88ac9122dec50','cf4020327d7a153974789421f87d7a1361ac2f3a7e8e1833902a63c5107292a7'),
                ('5c37438e3684451a744ab04ca99dd38796a370c8938b3f2893f9d02009f1fcab','80dbb21ce81d37cc2976074c0adef120ba84e094cc72e08980f4b24ce3343be7'),
                ('5b15fb9207d9c8475f7d9d63caa37d4657f4995030d2b89b88b13bf9b1dad719','d6deef9a27e2f8d28f71b751e513212ac0520ea666ac38358abdaf4061610ffc'),
                ('"127.0.0.1",port','("'+AUTH+'" if path.startswith("/internal/") or path=="/v2/grants" else "'+STORE+'"),port'),
                ('"127.0.0.1",int(sys.argv[3])','{"rights":"'+AUTH+'","store":"'+STORE+'"}[role],int(sys.argv[3])')]:
        assert template.count(a)==1
        template=template.replace(a,b)
    Path("service.py").write_text(template)
    code=(work/"local-rights/test_local.py").read_text()
    assert code.count("IP:127.0.0.1")==1
    Path("test_local.py").write_text(code.replace("IP:127.0.0.1",'IP:"+("'+AUTH+'" if n=="rights" else "'+STORE+'")+"'))
    sys.path.insert(0,str(work))

def backup(key):
    archive={}
    for role in ("rights","store"):
        dest=Path(role+".snapshot")
        with sqlite3.connect(role+"/data.db") as db,sqlite3.connect(dest) as copy:
            db.backup(copy)
        archive[role]=hashlib.sha256(dest.read_bytes()).hexdigest()
    value=json.dumps(archive,sort_keys=True).encode()
    return value,key.sign(value)
def restore(pub,value,sig):
    # Offline only. Never restore old bearer privileges or clear the live DB in place.
    pub.verify(sig,value)
    for role,digest in json.loads(value).items():
        assert role in ("rights","store")
        data=Path(role+".snapshot").read_bytes()
        if hashlib.sha256(data).hexdigest()!=digest:raise ValueError("invalid snapshot")
    for role in ("rights","store"):
        candidate=Path(role+"/next.db")
        with candidate.open("xb") as f:
            f.write(Path(role+".snapshot").read_bytes());f.flush();os.fsync(f.fileno())
        with sqlite3.connect(candidate) as db:
            assert db.execute('PRAGMA integrity_check').fetchone()==('ok',)
            if role=="rights":db.execute("DELETE FROM users")
    for role in ("rights","store"):
        os.replace(role+"/next.db",role+"/data.db")

def exercise(api):
    ids=api.setup()
    signer=ec.generate_private_key(ec.SECP256R1())
    Path("store/receipt.key").write_bytes(signer.private_bytes(ser.Encoding.DER,ser.PrivateFormat.PKCS8,ser.NoEncryption()))
    admin=ed25519.Ed25519PrivateKey.generate()
    def start():
        nonlocal a,b
        a,r=api.start("rights",port=19441)
        b,s=api.start("store",r,19442)
        assert (r,s)==(19441,19442)
    def stop():
        for p in (b,a):
            p.terminate();p.wait(6)
    a=b=None
    start()
    for name in ("base","training"):
        assert api.call(19442,"/v2/profiles",api.profile(name),"publisher","PUT")[0]==200
    def issue(who,name):
        ctx=dict(boot=secrets.token_hex(32),request=secrets.token_hex(32),manager=api.MANAGER)
        code,t=api.call(19441,"/v2/grants",dict(api.profile(name),binding=ctx),who)
        return code,dict(ticket=t,binding=ctx,name=name)
    def take(who,t):
        code,out=api.call(19442,"/v2/download",t,who)
        if code==200:
            obj=api.verify(ed25519.Ed25519PublicKey.from_public_bytes(Path("store.pub").read_bytes()),out)
            wire=bytes.fromhex(obj["receipt"])
            signer.public_key().verify(wire[213:],wire[:213],ec.ECDSA(hashes.SHA256()))
            assert wire[21:53].hex()==t["binding"]["request"] and wire[181:213].hex()==ids[who]
        return code
    assert issue("free","training")[0]==403
    code,t=issue("vip","training")
    assert code==200 and take("vip",t)==200
    print("PASS private mTLS and signed VIP receipt")
    stop();start()
    assert take("vip",t)==403
    print("PASS restart blocks replay")
    value,sig=backup(admin)
    code,t=issue("vip","training")
    assert code==200
    with sqlite3.connect("rights/data.db") as db:
        db.execute("UPDATE users SET level=0,epoch=epoch+1 WHERE session=?",(ids["vip"],))
    assert take("vip",t)==403 and issue("vip","training")[0]==403
    print("PASS live revocation")
    stop()
    try:restore(admin.public_key(),value+b"x",sig)
    except InvalidSignature:print("PASS modified backup rejected")
    else:raise AssertionError()
    restore(admin.public_key(),value,sig)
    start()
    assert take("vip",t)==403 and issue("vip","training")[0]==403 and issue("free","base")[0]==403
    print("PASS restore invalidates all sessions and old VIP")
    with sqlite3.connect("rights/data.db") as db:
        db.execute("INSERT INTO users VALUES(?,?,0,1)",(ids["free"],secrets.token_hex(16)))
    code,t=issue("free","base")
    assert code==200 and take("free",t)==200 and issue("free","training")[0]==403
    print("PASS explicit Free re-enrollment, no privileges restored")
    stop()
if __name__=="__main__":
    checknet()
    with tempfile.TemporaryDirectory() as tmp:
        os.chdir(tmp)
        prepare(Path(tmp))
        import test_local as api
        try:exercise(api)
        finally:
            for p in api.children:
                if p.poll() is None:p.terminate()
                p.wait()
