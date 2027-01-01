from pathlib import Path
import sys,hashlib,os,shutil
here=Path(__file__).resolve().parent
rights=here.parent/'local-rights'
out=Path(sys.argv[1])
tmp=Path(os.environ["PAIR_TMP"])
cert=sys.argv[2]
apk=hashlib.sha256(Path("kit/Waves-2.0.apk").read_bytes()).hexdigest()
def bind(src):
    return src.replace("58625dc206ae71440ea4786b68e7fc96f6504894c308e3ee8fd88ac9122dec50",apk).replace("5c37438e3684451a744ab04ca99dd38796a370c8938b3f2893f9d02009f1fcab",cert)
for name in ["service.py","test_local.py"]:
    (tmp/name).write_text(bind((rights/name).read_text()))
client=bind((rights/'RightsClient.java').read_text()).replace('public int request(', 'public long[] request(').replace('return percent;', 'return new long[]{percent,exp};')
(out/'RightsClient.java').write_text(client)
f=(rights/'Phone.java').read_text().split("    int getProfile")[0]
f=f.replace("Phone extends android.app.Activity {","TestAccess {\n    final android.content.Context owner;\n    public TestAccess(android.content.Context owner){this.owner=owner;}").replace("getAssets()","owner.getAssets()")
(out/'TestAccess.java').write_text(f+"""
    public long[] check(String account,String name,String id,String hash,String cert)throws Exception{
        return client(account,false).request(name,id,2,hash,cert);
    }
}
""")
s=(out/'Control.java').read_text()
s=s.replace('    private Pin pin;', (here/'online.inc').read_text()+'    private Pin pin;')
s=s.replace('        super.onDestroy();','        endRemote(false);super.onDestroy();')
s=s.replace('        super.onActivityResult(request,result,data);','        super.onActivityResult(request,result,data);if(request==92){if(remoteActive)endRemote(result==93);return;}')
s=s.replace('        button("Играть без профиля"', '''        label(onlineState,16);
        button("Free 100",()->online("free","base"));
        button("VIP 150",()->online("vip","training"));
        button("Free запрос VIP",()->online("free","training"));
        button("Играть без профиля"''')
assert 'VIP 150' in s and 'renewRight(' in s
(out/'Control.java').write_text(s)
(out/'connected.xml').write_text(Path('control.xml').read_text().replace('<queries>', '<uses-permission android:name="android.permission.INTERNET"/><queries>').replace('<application ', '<application android:usesCleartextTraffic="false" '))
print("BOUND_GAME",apk,cert)
