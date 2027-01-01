import os, subprocess, tempfile, shutil, concurrent.futures
from cryptography.hazmat.primitives.serialization import Encoding,PrivateFormat,PublicFormat,NoEncryption
from cryptography.exceptions import InvalidSignature
from service import *

src=Path(__file__).resolve().with_name("service.py")
def openssl(*args):
    subprocess.run(["openssl",*args],check=True,stderr=subprocess.DEVNULL)
def setup():
    openssl("req","-x509","-newkey","ec","-pkeyopt","ec_paramgen_curve:P-256","-nodes","-subj","/CN=local-test","-days","1","-keyout","ca.key","-out","ca.pem")
    ids={}
    for n in ["rights","store","publisher","free","vip"]:
        openssl("req","-newkey","ec","-pkeyopt","ec_paramgen_curve:P-256","-nodes","-subj","/CN="+n,"-keyout",n+".key","-out","req")
        Path("ext").write_text("basicConstraints=critical,CA:FALSE\nextendedKeyUsage="+("serverAuth,clientAuth\nsubjectAltName=IP:127.0.0.1" if n in ("rights","store") else "clientAuth")+"\n")
        openssl("x509","-req","-in","req","-CA","ca.pem","-CAkey","ca.key","-CAcreateserial","-days","1","-extfile","ext","-out",n+".pem")
        ids[n]=digest(ssl.PEM_cert_to_DER_cert(Path(n+".pem").read_text()))
    for n in ["rights","store"]:
        d=Path(n)
        d.mkdir()
        for ext in ("key","pem"):
            shutil.move(n+"."+ext,d/("tls."+ext))
        shutil.copy("ca.pem",d)
        (d/"roles.json").write_bytes(encode({x:ids[x] for x in ("publisher","store")}))
        k=Ed25519PrivateKey.generate()
        (d/"sign.key").write_bytes(k.private_bytes(Encoding.Raw,PrivateFormat.Raw,NoEncryption()))
        Path(n+".pub").write_bytes(k.public_key().public_bytes(Encoding.Raw,PublicFormat.Raw))
        shutil.copy("rights.pub",d)
    with sqlite3.connect("rights/data.db") as db:
        db.execute("CREATE TABLE users(session TEXT PRIMARY KEY, subject TEXT, level INT, epoch INT)")
        db.execute("CREATE TABLE consumed(jti TEXT PRIMARY KEY, expires INT)")
        for n in ["free","vip"]:
            db.execute("INSERT INTO users VALUES (?,?,?,1)",(ids[n],secrets.token_hex(16),int(n=="vip")))
    with sqlite3.connect("store/data.db") as db:
        db.execute("CREATE TABLE profiles(name TEXT PRIMARY KEY, content BLOB)")
    return ids

children=[]
def start(role, target=0, port=0):
    p=subprocess.Popen([sys.executable,str(src),role,str(target),str(port)],cwd=role,stdout=subprocess.PIPE)
    children.append(p)
    return p,int(p.stdout.readline())
def check(label,ok):
    require(ok)
    print("PASS",label,flush=True)

def test():
    ids=setup()
    a,r=start("rights")
    b,s=start("store",r)
    def publish(obj,who="publisher"):
        return call(s,"/v1/profiles",obj,who,"PUT")[0]
    def issue(n="training",who="vip"):
        status,t=call(r,"/v1/grants",profile(n),who)
        require(status==200)
        return t
    def download(t,n="training",who="vip"):
        return call(s,"/v1/download",dict(ticket=t,name=n),who)
    pub=Ed25519PublicKey.from_public_bytes(Path("store.pub").read_bytes())
    grant=Ed25519PublicKey.from_public_bytes(Path("rights.pub").read_bytes())
    p=profile("training")
    check("publisher isolation and range",publish(p,"vip")==403 and publish(dict(p,damagePercent=999))==403)
    check("immutable revisions",publish(p)==200 and publish(p)==403 and publish(profile("base"))==200)
    check("deny free VIP and wrong game version",all(call(r,"/v1/grants",o,n)[0]==403 for o,n in [(p,"free"),(dict(p,game=dict(GAME,version=1)),"vip")]))
    java_probe(r,s,ids)
    for n,who in [("base","free"),("training","vip")]:
        t=issue(n,who)
        status,obj=download(t,n,who)
        check(who+" signed delivery",status==200 and verify(pub,obj)==profile(n) and digest(encode(obj["body"]))==claims(grant,t,ids[who],profile(n),int(time.time()))["hash"])
    check("replay",download(t)[0]==403)
    a.terminate();a.wait()
    a,r=start("rights",0,r)
    check("durable replay denial",download(t)[0]==403)
    t=issue()
    check("session and profile binding",download(t,who="free")[0]==download(t,"base")[0]==403)
    check("oversized request",call(r,"/v1/grants",dict(extra="x"*16500),"vip")[0]==403)
    check("undeclared action",publish(dict(p,action="once"))==403)
    check("wrong apk and contract",all(call(r,"/v1/grants",dict(p,game=dict(GAME,**delta)),"vip")[0]==403
          for delta in [dict(cert="0"*64),dict(apk="0"*64),dict(schema="offline/1")]))
    check("wrong signer",download(sign(Ed25519PrivateKey.generate(),t["body"]))[0]==403)
    check("internal endpoint ACL",call(r,"/internal/v1/redeem",dict(ticket=t,session=ids["vip"],name="training"),"vip")[0]==403)
    for n in ["exp","nbf"]:
        try:
            claims(grant,t,ids["vip"],p,t["body"][n]-(n=="nbf"))
        except ValueError:
            check(n+" rejected",True)
        else:raise AssertionError(n)
    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        check("concurrent single redemption",sorted(pool.map(lambda _:download(t)[0],range(2)))==[200,403])
    t=issue()
    with sqlite3.connect("rights/data.db") as db:
        db.execute("UPDATE users SET level=0,epoch=epoch+1 WHERE level=1")
    check("revocation before download",download(t)[0]==403)
    with sqlite3.connect("rights/data.db") as db:
        db.execute("UPDATE users SET level=1 WHERE epoch=2")
    check("old epoch after regrant",download(t)[0]==403)
    t=issue()
    obj["body"]["damagePercent"]=100
    try:verify(pub,obj)
    except InvalidSignature:check("client rejects modified payload",True)
    else:raise AssertionError()
    with sqlite3.connect("store/data.db") as db:
        db.execute("UPDATE profiles SET content=? WHERE name='training'",(encode(obj),))
    check("storage corruption",download(t)[0]==403)
    try:call(r,"/v1/grants",p,"vip",ca="free.pem")
    except ssl.SSLCertVerificationError:check("untrusted TLS",True)
    else:raise AssertionError()
    t=issue("base","free")
    a.terminate();a.wait()
    check("rights outage",download(t,"base","free")[0]==403)

def java_probe(r,s,ids):
    from cryptography.hazmat.primitives.serialization import PublicFormat
    for n in ("rights","store"):
        pub=Ed25519PublicKey.from_public_bytes(Path(n+".pub").read_bytes())
        Path(n+".der").write_bytes(pub.public_bytes(Encoding.DER,PublicFormat.SubjectPublicKeyInfo))
    subprocess.run(["javac","-d",".",str(src.with_name("RightsClient.java")),str(src.with_name("ClientProbe.java"))],check=True)
    with sqlite3.connect("rights/data.db") as db:
        for who,name,outcome in [("free","base",100),("vip","training",150),("free","training",-1)]:
            subject,=db.execute("SELECT subject FROM users WHERE session=?",(ids[who],)).fetchone()
            os.environ["PROBE_PASS"]=secrets.token_hex(16)
            openssl("pkcs12","-export","-in",who+".pem","-inkey",who+".key","-out","probe.p12","-passout","env:PROBE_PASS")
            subprocess.run(["java","dev.modkit.rights.ClientProbe",str(r),str(s),ids[who],subject,name,str(outcome)],check=True)
            os.environ.pop("PROBE_PASS")

if __name__=="__main__":
    os.umask(0o077)
    with tempfile.TemporaryDirectory() as d:
        os.chdir(d)
        try:test()
        finally:
            for p in children:
                if p.poll() is None:p.terminate()
                p.wait()
