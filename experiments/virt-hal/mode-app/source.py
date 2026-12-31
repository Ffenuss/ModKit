from pathlib import Path
import sys,shutil
out=Path(sys.argv[1])
shutil.copy(Path(__file__).with_name('Mode.java'),out/'Mode.java')
def edit(name,a,b):
    p=out/name
    s=p.read_text()
    assert s.count(a)==1,a
    p.write_text(s.replace(a,b))
edit('match.xml','</application>','''<provider android:name="dev.modkit.offline.Mode" android:authorities="dev.modkit.waveskit.game.mode" android:permission="android.permission.DUMP" android:exported="true"/>
    </application>''')
edit('Main.java','    private Exercise game;', '''    private Exercise game;
    String mode;
    @Override public void onWindowFocusChanged(boolean visible){
        super.onWindowFocusChanged(visible);Mode.focus(this,visible);
    }
    @Override protected void onPause(){Mode.focus(this,false);super.onPause();}
    private void reportMode(Profile p,boolean original){
        mode=(original?"O":"P")+":"+installed.packageId()+":"+installed.versionCode()+":"+installed.signer()+":"+installed.apk()+":"+
            (original?"base":p.id().toString())+":"+hashSpec(p.encode())+":"+hex(p.name().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }''')
edit('Main.java','private void page(String title){','private void page(String title){mode=null;')
edit('Main.java','game.start(p.encode(),installed,true);','game.start(p.encode(),installed,true);reportMode(p,original);')
edit('Main.java','page("Арена · "+p.name());','page("Арена · "+p.name());reportMode(p,original);')
