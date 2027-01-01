"""Loopback-only experiment. Start from the service's private working directory."""
import hashlib, http.client, http.server, json, secrets, sqlite3, ssl, sys, time
from pathlib import Path
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey, Ed25519PublicKey

GAME = dict(package="dev.modkit.waveskit.game", version=2, schema="offline/3",
            apk="58625dc206ae71440ea4786b68e7fc96f6504894c308e3ee8fd88ac9122dec50",
            cert="5c37438e3684451a744ab04ca99dd38796a370c8938b3f2893f9d02009f1fcab")
def profile(name):
    return dict(game=GAME, name=name, revision=1, damagePercent={"base":100,"training":150}[name])

def encode(x):
    return json.dumps(x,sort_keys=True,separators=(",",":"),allow_nan=False).encode()

def digest(b):
    return hashlib.sha256(b).hexdigest()

def require(ok):
    if not ok:
        raise ValueError("denied")

def sign(key, data):
    return dict(body=data, signature=key.sign(encode(data)).hex())

def verify(pub, obj):
    require(set(obj)=={"body","signature"})
    pub.verify(bytes.fromhex(obj["signature"]),encode(obj["body"]))
    return obj["body"]

def claims(pub, ticket, peer, p, now):
    c=verify(pub,ticket)
    require(c["iss"]=="rights-v1" and c["aud"]=="profiles-v1" and c["session"]==peer)
    require(c["iat"]==c["nbf"]<=now<c["exp"]<=c["iat"]+60)
    require(c["hash"]==digest(encode(p)) and c["name"]==p["name"] and
            c["revision"]==p["revision"] and c["game"]==GAME)
    return c

def call(port, path, payload, identity="tls", method="POST", ca="ca.pem"):
    ctx=ssl.create_default_context(cafile=ca)
    ctx.load_cert_chain(identity+".pem",identity+".key")
    c=http.client.HTTPSConnection("127.0.0.1",port,timeout=4,context=ctx)
    try:
        c.request(method,path,encode(payload))
        r=c.getresponse()
        return r.status,json.loads(r.read(16385))
    finally:
        c.close()

def handle(db, method, path, peer, body):
    now=int(time.time())
    if role=="rights":
        if (method,path)==("POST","/v1/grants"):
            p=profile(body["name"])
            require(encode(body)==encode(p))
            sub,level,epoch=db.execute("SELECT subject,level,epoch FROM users WHERE session=?",(peer,)).fetchone()
            require(level>=int(p["name"]=="training"))
            return sign(key,dict(iss="rights-v1",aud="profiles-v1",session=peer,sub=sub,epoch=epoch,
                                 jti=secrets.token_hex(20),iat=now,nbf=now,exp=now+30,
                                 hash=digest(encode(p)),name=p["name"],revision=p["revision"],game=GAME))
        require((method,path)==("POST","/internal/v1/redeem") and peer==roles["store"])
        db.execute("BEGIN IMMEDIATE")
        p=profile(body["name"])
        c=claims(grant_pub,body["ticket"],body["session"],p,int(time.time()))
        sub,level,epoch=db.execute("SELECT subject,level,epoch FROM users WHERE session=?",(c["session"],)).fetchone()
        require((sub,epoch)==(c["sub"],c["epoch"]) and level>=int(p["name"]=="training"))
        db.execute("INSERT INTO consumed VALUES (?,?)",(c["jti"],c["exp"]))
        return {"ok":True}
    if (method,path)==("PUT","/v1/profiles"):
        require(peer==roles["publisher"] and encode(body)==encode(profile(body["name"])))
        db.execute("INSERT INTO profiles VALUES (?,?)",(body["name"],encode(sign(key,body))))
        return {"ok":True}
    require((method,path)==("POST","/v1/download"))
    p=profile(body["name"])
    row=db.execute("SELECT content FROM profiles WHERE name=?",(p["name"],)).fetchone()
    obj=json.loads(row[0])
    require(encode(verify(key.public_key(),obj))==encode(p))
    claims(grant_pub,body["ticket"],peer,p,now)
    require(call(rights_port,"/internal/v1/redeem",dict(ticket=body["ticket"],session=peer,name=p["name"]))==(200,{"ok":True}))
    return obj

class LocalServer(http.server.ThreadingHTTPServer):
    def get_request(self):
        conn, addr = self.socket.accept()
        conn.settimeout(5)
        return conn, addr

class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self,*args):
        pass
    def do_POST(self):
        try:
            require(len(self.headers.get_all("Content-Length",[]))==1 and "Transfer-Encoding" not in self.headers)
            size=int(self.headers["Content-Length"])
            require(0<size<=16384)
            data=self.rfile.read(size)
            body=json.loads(data)
            require(data==encode(body))
            peer=digest(self.connection.getpeercert(binary_form=True))
            db=sqlite3.connect("data.db",timeout=2)
            try:
                with db:
                    result=handle(db,self.command,self.path,peer,body)
            finally:
                db.close()
            code=200
        except Exception:
            result,code={"error":"denied"},403
        self.send_response(code)
        self.send_header("Content-Type","application/json")
        self.send_header("Cache-Control","no-store")
        self.end_headers()
        self.wfile.write(encode(result))
    do_PUT=do_POST

if __name__=="__main__":
    role=sys.argv[1]
    rights_port=int(sys.argv[2])
    roles=json.loads(Path("roles.json").read_bytes())
    key=Ed25519PrivateKey.from_private_bytes(Path("sign.key").read_bytes())
    grant_pub=Ed25519PublicKey.from_public_bytes(Path("rights.pub").read_bytes())
    ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.minimum_version=ssl.TLSVersion.TLSv1_3
    ctx.load_verify_locations("ca.pem")
    ctx.load_cert_chain("tls.pem","tls.key")
    ctx.verify_mode=ssl.CERT_REQUIRED
    srv=LocalServer(("127.0.0.1",int(sys.argv[3])),Handler)
    srv.socket=ctx.wrap_socket(srv.socket,server_side=True,do_handshake_on_connect=False)
    print(srv.server_port,flush=True)
    srv.serve_forever()
