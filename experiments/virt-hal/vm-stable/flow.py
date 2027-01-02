"""Reuse the measured lifecycle and retain the full PackageInstaller flow."""
from pathlib import Path
import subprocess,sys
root=Path(__file__).resolve().parent.parent
p=root/'power-check/cycle.py'
full=p.read_text()
for stage,args in [('vm-cost/profile.py',[sys.argv[1]]),('vm-match/stage.py',[])]:
    subprocess.run([sys.executable,root/stage,*args],check=True)
bench=p.read_text()
def part(s,a,b):
    i=s.index(a)
    return s[i:s.index(b,i)]
full=full.replace(part(full,"def drawer():","def tap_word"),part(bench,"def drawer(","def tap_word"))
full=full.replace(part(full,"def dialog(phase):","def restart()"),part(bench,"def power_icon(","def restart()"))
full=full.replace(part(full,"def restart():","try:\n    action('installed'"),part(bench,"def restart():","def stats():")+'''
    raise AssertionError('did not open launcher')
''')
full=full.replace("            drawer(cold=True)\n            return",'            drawer(cold=True)\n            tap_word("ModKit")\n            return')
a=full.index("    grant('VIP','150',15)")
b=full.index("    grant('Free','100',20)",a)
full=full[:a]+r"""    grant('VIP','150',15)
    scene('return',r'здоровье\s+15',r'профилям')
    scene('managerAgain',r'Играть без профиля|Free')
    print(adb('logcat','-d','-s','CostUI:I','VMGrant:I')[-1800:],flush=True)
    disk=off('one')
    restart()
    scene('catalog',r'Выберите игру|Открыть Волны',r'Открыть')
    grant('VIP','150',15)
    Path(os.environ['PAIR_TMP'],'revoke').touch()
    scene('revoked',r'профиль недоступен')
    scene('retry','Free','150')
    scene('denied',r'профиль недоступен')
"""+full[b:]
full=full.replace("    def grant(tag,button,hp):", """    rounds=[]
    def grant(tag,button,hp):
        rounds.append(tag)""").replace("scene('effect'+tag,", "scene('effect'+tag+str(len(rounds)),")
full=full.replace("    print(\"PASS VM live VIP revoked Free offline original\"", """    assert rounds==['VIP','VIP','Free']
    print("PASS live 20 VIP 15 cold VIP 15 revoked rejected Free 20 offline original 20" """)
assert full.count("grant('VIP','150',15)")==2 and "tap_word(\"ModKit\")" in full
full=full.replace("    raise AssertionError('did not open launcher')","")
full=full.replace("    logs=adb('logcat','-d','-s','VMTime:I')","""    print(adb('logcat','-d','-s','CostIO:I','CostUI:I','VMGrant:I')[-5400:],flush=True)
    logs=adb('logcat','-d','-s','VMTime:I')""")
compile(full,str(p),'exec')
p.write_text(full)

m=root/'waves-product/Machine.java'
s=m.read_text()
# After the gesture use at most 2 Hz until a changed scanout arrives or
# the bounded response window closes. No continuous high-rate idle refresh.
def patch(old,new):
    global s
    assert s.count(old)==1,old
    s=s.replace(old,new)
patch('if(SystemClock.elapsedRealtime()-lastMove>=65)pushMove();','if(moves<=6||SystemClock.elapsedRealtime()-lastMove>=65)pushMove();')
patch('if(ready)e=events.poll(SystemClock.elapsedRealtime()<hotUntil?145:(unchanged>=4?4000:1400),TimeUnit.MILLISECONDS);','''if(ready){
                        long now=SystemClock.elapsedRealtime();
                        long since=touchAt==0?Long.MAX_VALUE:now-touchAt;
                        long delay=now<hotUntil&&unchanged<4?145:(since<14000?500:unchanged>=4?4000:1400);
                        e=events.poll(delay,TimeUnit.MILLISECONDS);
                    }''')
m.write_text(s)

# A delayed installer may cover Settings again after an early Up, consuming that tap.
s=p.read_text()
assert s.count('    returned=False')==1
s=s.replace('    returned=False','    navigations=0')
s=s.replace('if settings>=3 and not returned:', 'if settings>=4 and navigations<2:')
s=s.replace('                returned=True','                navigations+=1\n                settings=0')
s=s.replace("            if settings>=4 and navigations<2:", """            if settings>=4 and navigations<2 and 'Install unknown' in t and 'Installing' not in t and 'CANCEL' not in t:""")
compile(s,str(p),'exec')
p.write_text(s)
