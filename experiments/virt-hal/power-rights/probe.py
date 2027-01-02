from test_local import *
def probe():
    ids=setup()
    a,r=start("rights")
    b,s=start("store",r)
    grants=Ed25519PublicKey.from_public_bytes(Path("rights.pub").read_bytes())
    profiles=Ed25519PublicKey.from_public_bytes(Path("store.pub").read_bytes())
    boot=secrets.token_hex(32)
    def context():
        return dict(boot=boot,manager=MANAGER,request=secrets.token_hex(32))
    def issue(name,who,ctx):
        return call(r,"/v2/grants",dict(profile(name),binding=ctx),who)
    def take(name,who,ctx,ticket):
        return call(s,"/v2/download",dict(name=name,binding=ctx,ticket=ticket),who)
    def valid(name,who,ctx,ticket,obj):
        c=claims(grants,ticket,ids[who],profile(name),int(time.time()))
        result=verify(profiles,obj)
        require(c["binding"]==result["binding"]==ctx)
        require(result["ticket_hash"]==digest(encode(ticket)))
        require(verify(profiles,result["profile"])==profile(name))
    for name in ["base","training"]:
        require(call(s,"/v2/profiles",profile(name),"publisher","PUT")[0]==200)
    ctx=context()
    check("free cannot select VIP",issue("training","free",ctx)[0]==403)
    check("unlisted manager",issue("base","free",dict(ctx,manager="0"*64))[0]==403)
    for name,who in [("base","free"),("training","vip")]:
        ctx=context()
        status,t=issue(name,who,ctx)
        require(status==200)
        check("cold boot mismatch",take(name,who,dict(ctx,boot=secrets.token_hex(32)),t)[0]==403)
        check("another profile request",take(name,who,context(),t)[0]==403)
        check("another session",take(name,"vip" if who=="free" else "free",ctx,t)[0]==403)
        status,obj=take(name,who,ctx,t)
        require(status==200)
        valid(name,who,ctx,t,obj)
        check("verified "+name+" one-time grant",take(name,who,ctx,t)[0]==403)
        try:valid(name,who,context(),t,obj)
        except ValueError:print("PASS response from previous request refused")
        else:raise AssertionError()
    ctx=context()
    status,t=issue("training","vip",ctx)
    require(status==200)
    with sqlite3.connect("rights/data.db") as db:
        db.execute("UPDATE users SET epoch=epoch+1,level=0 WHERE level=1")
    check("revoked before delivery",take("training","vip",ctx,t)[0]==403)
    ctx=context()
    status,t=issue("base","free",ctx)
    require(status==200)
    a.terminate();a.wait()
    check("authority outage",take("base","free",ctx,t)[0]!=200)

os.umask(0o077)
with tempfile.TemporaryDirectory() as d:
    os.chdir(d)
    try:probe()
    finally:
        for p in children:
            if p.poll() is None:p.terminate()
            p.wait()
