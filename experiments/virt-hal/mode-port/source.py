from pathlib import Path
import sys,shutil
out=Path(sys.argv[1])
shutil.copy(Path(__file__).with_name('Mode.java'),out/'Mode.java')
def edit(name,a,b):
    p=out/name
    s=p.read_text()
    assert s.count(a)==1,a
    p.write_text(s.replace(a,b))
edit('match.xml','</application>','''<provider android:name="dev.modkit.offline.Mode" android:authorities="dev.modkit.waveskit.game.mode" android:permission="dev.modkit.waveskit.game.SELECT" android:exported="true"/>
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
edit('match.xml','<application','<uses-permission android:name="dev.modkit.bridge.BIND"/><application')
edit('Main.java','    String mode;', '''    String mode;
    boolean bound;
    private final android.content.ServiceConnection channel=new android.content.ServiceConnection(){
        public void onServiceConnected(android.content.ComponentName n,android.os.IBinder b){}
        public void onServiceDisconnected(android.content.ComponentName n){}
    };
    @Override protected void onStart(){
        super.onStart();
        if(!bound)try{
            bound=bindService(new android.content.Intent().setClassName("dev.modkit.bridge","dev.modkit.bridge.Bridge"),channel,BIND_AUTO_CREATE);
        }catch(SecurityException unsupported){bound=false;}
    }
    @Override protected void onStop(){
        if(bound){unbindService(channel);bound=false;}
        super.onStop();
    }'''.replace('@Override protected void onStop(){','private void releaseMode(){').replace('super.onStop();',''))
edit('Main.java','super.onStop();','releaseMode();super.onStop();')
