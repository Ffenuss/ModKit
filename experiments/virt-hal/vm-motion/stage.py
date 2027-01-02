"""Measure the guest Track sprite on posted Android host frames, without game hooks."""
from pathlib import Path
root=Path(__file__).resolve().parents[1]
p=root/'waves-product/Machine.java'
s=p.read_text()
def edit(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b)
# Only switch to a rapid burst on a changing screen, bounded by real input.
edit('now<hotUntil&&unchanged<4?145:', 'now<hotUntil&&unchanged<4?(unchanged==0?48:110):')
edit('runOnUiThread(()->screen.setImageBitmap(picture));',r'''
        // Track's #47dcff disk is 24-26 px across. Ignore the much wider HP
        // bar and status bar, require a contiguous group of sprite-width rows.
        int best=0,total=0,rows=0,xsum=0;
        for(int y=80;y<360;y++){
            int count=0,xs=0;
            for(int x=0;x<360;x++){
                int col=pixels[y*360+x];
                if(Math.abs(Color.red(col)-71)<=6&&Math.abs(Color.green(col)-220)<=6&&Color.blue(col)>=248){count++;xs+=x;}
            }
            if(count>=8&&count<=30){rows++;xsum+=xs;total+=count;}
            else{
                if(rows>=13&&rows<=29&&total>300){best=xsum/total;break;}
                rows=total=xsum=0;
            }
        }
        int pos=best;
        runOnUiThread(()->{
            screen.setImageBitmap(picture);
            if(pos>0&&screen.isHardwareAccelerated()){
                final android.graphics.drawable.Drawable current=screen.getDrawable();
                screen.getViewTreeObserver().registerFrameCommitCallback(()->{
                    if(screen.getDrawable()==current)android.util.Log.i("MotionProof","commit="+SystemClock.elapsedRealtime()+" x="+pos);
                });
            }
        });''')
edit('if(down){touchAt=SystemClock.elapsedRealtime();unchanged=0;}', 'if(down){touchAt=SystemClock.elapsedRealtime();unchanged=0;android.util.Log.i("MotionProof","down="+touchAt);}')
p.write_text(s)
p=root/'power-check/cycle.py'
s=p.read_text()
edit('    assert off("two")==disk',r"""    scene('enterArena',r'здоровье\s+20',r'Арена')
    for turn in range(1,4):
        scene('move'+str(turn),r'Бежать|башня|Импульс',r'Бежать')
        scene('distance'+str(turn),r'(?<!\d)'+str(turn*100)+r'(?!\d)')
        time.sleep(2)
        trace=adb('logcat','-d','-s','MotionProof:I')
        print('MOTION',turn,re.findall(r'(?:down|commit)=\d+(?: x=\d+)?',trace)[-40:],flush=True)
    assert off("two")==disk""")
compile(s,str(p),'exec')
p.write_text(s)
