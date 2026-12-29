# Apply the first-stage variant only to a local copy of the verified v4 adapter.
from pathlib import Path
s=Path('../avbgate/gate.c').read_text()
def change(old,new):
    global s
    assert s.count(old)==1,old
    s=s.replace(old,new)
change('p.size>8192','p.size>196608')
change('u8 block[512]', 'static u8 block[65536]')
change('size_t skip=off%512, bytes=min(count-*got,512-skip);',
'''size_t skip=off%512, bytes=min(count-*got,sizeof(block)-skip);
        size_t sectors=(bytes+skip+511)/512;''')
change('off/512,1,block)!=1','off/512,sectors,block)!=sectors')
change('static void gate(void)', '#include "handoff.h"\nstatic void gate(void)')
change("if (seen==7) tx('V'); // verify only, never authorize an update","if (seen==7) handoff(d);")
Path('gate.c').write_text(s)
