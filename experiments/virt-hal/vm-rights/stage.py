"""Disposable CI checkout only, never modifies a signed APK."""
from pathlib import Path
here=Path(__file__).resolve().parent
root=here.parent
rights=root/'local-rights'
mode=root/'mode-binder'
def change(path,a,b):
    s=path.read_text()
    assert s.count(a)==1,a
    path.write_text(s.replace(a,b))
(rights/'RightsClient.java').write_bytes((here/'RightsClient.java').read_bytes())
s=(root/'power-rights/service.py').read_text()
for old,new in zip(('45667d3ca6fbe7602bc6b81554f273042d995583efa04f6a4cbee1d26b839a35','ee51e992eff3cccd2dd9beacd33eab28b7dca757eaae8125117b62ac64e80c23'),('58625dc206ae71440ea4786b68e7fc96f6504894c308e3ee8fd88ac9122dec50','5c37438e3684451a744ab04ca99dd38796a370c8938b3f2893f9d02009f1fcab')):
    assert s.count(old)==1
    s=s.replace(old,new)
(rights/'service.py').write_text(s)
change(mode/'game.py','/v1/profiles','/v2/profiles')
change(mode/'game.py','    ids=setup()', '''    ids=setup()
    from cryptography.hazmat.primitives.asymmetric import ec
    import base64
    receipt=ec.generate_private_key(ec.SECP256R1())
    Path("store/receipt.key").write_bytes(receipt.private_bytes(Encoding.DER,PrivateFormat.PKCS8,NoEncryption()))
    Path("pub").write_bytes(base64.b64encode(receipt.public_key().public_bytes(Encoding.DER,PublicFormat.SubjectPublicKeyInfo)))
    for who in ("free","vip"):Path(who+".session").write_text(ids[who])''')
change(rights/'service.py','    return sign(key,dict(binding=c["binding"],ticket_hash=digest(encode(body["ticket"])),profile=obj))','''    import struct
    from cryptography.hazmat.primitives import serialization,hashes
    from cryptography.hazmat.primitives.asymmetric import ec
    b=c["binding"]
    payload=struct.pack(">IBQQ",0x574c5332,p["damagePercent"],c["iat"],c["exp"])
    payload+=bytes.fromhex(b["request"]+b["manager"]+GAME["apk"]+GAME["cert"]+b["boot"]+peer)
    require(len(payload)==213 and int(time.time())<c["exp"])
    signer=serialization.load_der_private_key(Path("receipt.key").read_bytes(),None)
    receipt=(payload+signer.sign(payload,ec.ECDSA(hashes.SHA256()))).hex()
    return sign(key,dict(binding=b,ticket_hash=digest(encode(body["ticket"])),profile=obj,receipt=receipt))''')
change(mode/'bind.py','''public long[] check(String account,String name,String id,String hash,String cert)throws Exception{
        return client(account,false).request(name,id,2,hash,cert);''','''public byte[] redeem(String boot,String manager,char selector,String challenge)throws Exception{
        check(selector=='0'||selector=='1'||selector=='2');
        check(challenge.matches("[a-f0-9]{64}"));
        return client(selector=='1'?"vip":"free",false).request(challenge,boot,manager,selector=='0'?"base":"training","dev.modkit.waveskit.game",2,"GAME_PIN","CERT_PIN");'''.replace('check(', 'RightsClient.check('))
change(mode/'bind.py','android.permission.INTERNET','dev.modkit.relay.GRANT')
change(mode/'bind.py','/><queries>\'', '/><queries><package android:name="dev.modkit.relay"/>\'')
change(mode/'online.inc','dev.modkit.rights.TestAccess','dev.modkit.rights.Guest')
(root/'connected/build.inc').write_bytes((here/'build.inc').read_bytes())
