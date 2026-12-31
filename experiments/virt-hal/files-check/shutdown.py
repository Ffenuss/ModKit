"""Change the test product's ramdisk property before mkbootimg and AVB signing."""
from pathlib import Path
p=Path("generic.py")
s=p.read_text()
needle="        out.extend(data[start:pos])"
assert s.count(needle)==1
s=s.replace("omitted=[]","omitted=[]\nconfigured=False").replace(needle,r'''        if name=='system/etc/ramdisk/build.prop':
            assert not configured and data[start:start+6]==b'070701'
            payload=align(start+110+namelen)
            props=data[payload:payload+size]
            assert b'ro.build.shutdown_timeout=' not in props
            # 5.67 s through vdc; 7.32–8.88 s through fallback on TCG.
            # Leave time for normal init retries across a fresh mount table.
            props+=b'\nro.build.shutdown_timeout=15\n'
            out.extend(data[start:start+54]+('%08x'%len(props)).encode()+data[start+62:payload]+props)
            out.extend(bytes((-len(out))%4))
            configured=True
        else:
            out.extend(data[start:pos])''')
p.write_text(s+"\nassert configured, 'missing ramdisk property file'\n")
