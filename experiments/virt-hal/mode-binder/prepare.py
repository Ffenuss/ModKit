from pathlib import Path
import os
root=Path(__file__).resolve().parent
mode=Path(os.environ["MODE_SRC"])
src=mode/"source.py"
src.write_text(src.read_text()+"""
edit('Main.java','        super.onCreate(state);','''        super.onCreate(state);
        if(getIntent().hasExtra("online")){
            try{
                Bundle info=getIntent().getBundleExtra("online");
                if(!"dev.modkit.waveskit.control".equals(getCallingPackage()))throw new SecurityException();
                deadline=info.getLong("deadline");
                long left=deadline-android.os.SystemClock.elapsedRealtime();
                if(left<=0||left>25000)throw new SecurityException();
                issuer=info.getBinder("issuer");
                issuer.linkToDeath(()->runOnUiThread(this::expired),0);
                new android.os.Handler(getMainLooper()).postDelayed(this::expired,left);
            }catch(Exception e){expired();return;}
        }''')
edit('Main.java','b.setOnClickListener(v->run.run());','b.setOnClickListener(v->{if(leaseOk())run.run();else expired();});')
edit('Main.java','if(db.edit().putInt(key+', 'if(issuer!=null||db.edit().putInt(key+')
edit('Main.java','if(!write.commit()){','if(issuer==null&&!write.commit()){')
edit('Main.java','if(db.edit().remove(slot)', 'if(issuer!=null||db.edit().remove(slot)')
edit('Main.java','label(title).setTextSize(24);','label(title).setTextSize(24);modeBadge=label("Статус · Не подтверждено");')
edit('Main.java','    String mode;', (Path(__file__).parent/'client.inc').read_text()+'    String mode;')
edit('Main.java','IBinder b){}','IBinder b){beginSamples(b);}')
edit('Main.java','onServiceDisconnected(android.content.ComponentName n){}','onServiceDisconnected(android.content.ComponentName n){dropSamples();}')
edit('Main.java','private void releaseMode(){','private void releaseMode(){dropSamples();')
""")
(mode/'client.inc').write_text((root/'client.inc').read_text())
s=(root/'Channel.java').read_text().replace('class Channel','class Bridge').replace('package dev.modkit.mode;', 'package dev.modkit.bridge;')
(mode/'Bridge.java').write_text(s)
for name in ['Endpoint.java','Lease.java']:
    path=root/name if name=='Endpoint.java' else root.parent/'mode-wire'/name
    (mode/name).write_text('package dev.modkit.bridge;\n'+path.read_text().split(';',1)[1])
(mode/'Intake.java').write_text('''package dev.modkit.bridge;
final class Intake {
 static final String[] IDS={"","dev.modkit.waveskit.game"}, HASH={"","GAME_PIN"};
 static final String CERT="CERT_PIN";
 static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte v:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return s.toString();}
}
''')
f=Path('build.sh')
s=f.read_text().replace('python3 "$MODE_SRC/source.py" "$tmp"','''python3 "$MODE_SRC/source.py" "$tmp"
mkdir -p "$tmp/aidl/dev/modkit/bridge"
sed 's/package dev.modkit.mode;/package dev.modkit.bridge;/' "$CONNECT/../mode-binder/IMode.aidl" > "$tmp/aidl/dev/modkit/bridge/IMode.aidl"
"$BT/aidl" --lang=java -I"$tmp/aidl" -o "$tmp/generated" "$tmp/aidl/dev/modkit/bridge/IMode.aidl"
iface="$tmp/generated/dev/modkit/bridge/IMode.java"''')
s=s.replace('Certificate,Rules,Mode,Main,Variant,Arena,Track,Match,Schema}.java','Certificate,Rules,Mode,Main,Variant,Arena,Track,Match,Schema}.java "$iface"')
assert 'Match,Schema}.java "$iface"' in s
s=s.replace('compile bridge "$tmp/Bridge.java"','''sed "s/GAME_PIN/$game_pin/;s/CERT_PIN/$cert/" "$MODE_SRC/Intake.java" > "$tmp/Intake.java"
compile bridge "$tmp/Bridge.java" "$tmp/Intake.java" "$MODE_SRC/Endpoint.java" "$MODE_SRC/Lease.java" "$iface"''')
f.write_text(s)
