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
change(mode/'bind.py','public long[] check(','''private static final String BOOT=RightsClient.nonce();
    private String measured()throws Exception{
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(owner.getApplicationInfo().sourceDir)){
            byte[] b=new byte[65536];int n;
            while((n=in.read(b))!=-1)d.update(b,0,n);
        }
        return String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,d.digest()));
    }
    public long[] check(''')
change(mode/'bind.py','request(name,id','request(BOOT,measured(),name,id')
change(mode/'game.py','/v1/profiles','/v2/profiles')
change(root/'connected/build.inc','"$BT/aapt2" dump permissions', '''digest=$(sha256sum "$tmp/Connected.apk" | cut -d' ' -f1)
echo "SIGNED_MANAGER $digest"
sed -i "s/^MANAGER=\\\"5b15fb9207d9c8475f7d9d63caa37d4657f4995030d2b89b88b13bf9b1dad719\\\"$/MANAGER=\\\"$digest\\\"/" "$PAIR_TMP/service.py"
"$BT/aapt2" dump permissions''')
