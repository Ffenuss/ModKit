"""Compare uncompressed payloads of the two CI-only packaging policies."""
from zipfile import ZipFile, ZIP_DEFLATED
import sys
from pathlib import Path
import hashlib
def payload(z):
    names=[x for x in z.namelist() if not x.startswith('META-INF/')]
    assert len(set(names))==len(names)
    libs=[n for n in names if n.endswith('.so')]
    assert libs==['lib/arm64-v8a/libvirtprobe.so']
    assert z.read(libs[0])[18:20]==bytes([183,0])
    assert all(not x.endswith(('.key','.p12','sign.key')) for x in names)
    assert not any(n.endswith('.raw') or n.endswith('Waves-System.gz') for n in names)
    return {x:hashlib.sha256(z.read(x)).digest() for x in names}
if len(sys.argv)==1:
    assert 'android:extractNativeLibs="true"' in Path('AndroidManifest.xml').read_text()
    with ZipFile('unsigned.apk') as src, ZipFile('compact-base.apk','x') as dst:
        for name in src.namelist():
            dst.writestr(name,src.read(name),compress_type=ZIP_DEFLATED if name.endswith('.so') else src.getinfo(name).compress_type)
else:
    with ZipFile('Host.apk') as large, ZipFile('Compact.apk') as small:
        assert payload(large)==payload(small)
        assert small.getinfo('lib/arm64-v8a/libvirtprobe.so').compress_type==ZIP_DEFLATED
    print('PASS ARM64 payload equality, extraction required for compact variant')
