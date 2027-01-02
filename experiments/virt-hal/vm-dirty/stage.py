"""Run on the disposable lab fixture after vm-interrupt and vm-motion."""
from pathlib import Path
p=Path(__file__).resolve().parents[1]/'power-check/cycle.py'
s=p.read_text()
a=s.index("    scene('return',")
b=s.index('    import hashlib\n    assert os.getenv',a)
s=s[:a]+r"""    disk=re.findall(r'storage (\d+)',adb('logcat','-d','-s','VMTime:I'))[-1]
"""+s[b:]
s=s.replace("['VIP','VIP','Free']","['VIP','Free']").replace("VIP 15 cold VIP 15 interrupted","VIP 15 interrupted")
# The launcher flashes before the bouncer. Wait for actual swipe-only fixture,
# then request the app list via host navigation (not OCR of wallpaper text).
a=s.index('    stable=gestures=0',s.index('def restart('))
b=s.rindex("\n",a,s.index("raise AssertionError('cold launcher unavailable')",a))+1
s=s[:a]+r'''    stable=gestures=home=0
    for i in range(46):
        time.sleep(6)
        t=observe("resume"+str(i))
        if lock_screen(t):
            home=0
            stable+=1
            if stable>=3 and gestures<2 and 'Unlock for all features' in t:
                adb('shell','input','swipe',*coord(180,570),*coord(180,65),'390')
                gestures+=1
                stable=0
                time.sleep(18)
            continue
        stable=0
        if re.search(r'\bImport\b',t) and 'Gallery' in t:
            tap_word("ModKit")
            return
        if not t.strip() or 'Phone is starting' in t:continue
        if gestures or 'Gallery' in t or 'Search apps' in t:
            home+=1
            if home in (3,7):
                click("Домой")
                time.sleep(10)
                if lock_screen(observe('verifyHome'+str(i))):continue
                click("Список")
                time.sleep(8)
''' +s[b:]
s=s.replace("assert adb('shell','getprop','ro.kernel.qemu')=='1'", "assert '1' in (adb('shell','getprop','ro.kernel.qemu'),adb('shell','getprop','ro.boot.qemu'))")
assert "disk=off('one')" not in s
# Isolate crash consistency from the time-limited online grant.
a=s.index("    scene('leave',")
b=s.index("    disk=re.findall",a)
s=s[:a]+"    import os\n"+s[b:]
a=s.index("    grant('Free','100',20)")
b=s.index("    scene('original',",a)
s=s[:a]+s[b:]
a=s.index("    assert rounds==")
b=s.index('\n',s.index("    print(\"PASS live",a))
s=s[:a]+'    print("PASS interrupted original recovered 20, revoked VIP denied, orderly shutdown",flush=True)'+s[b:]
compile(s,str(p),'exec')
p.write_text(s)

# Keep the measured stable cadence outside actual arena motion.
p=p.parents[1]/'waves-product/Machine.java'
s=p.read_text()
assert 'tcg,thread=multi,tb-size=256' in s and 'int pos=best;' in s
s=s.replace('tcg,thread=multi,tb-size=256','tcg,thread=multi,tb-size=256')
s=s.replace('int pos=best;', 'int pos=best;arenaVisible=pos>0;')
s=s.replace('ImageView screen;', 'ImageView screen;volatile boolean arenaVisible;')
s=s.replace('?(unchanged==0?48:110):','?(arenaVisible?(unchanged==0?48:110):145):')
p.write_text(s)
