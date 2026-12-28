"""Read-only Linux ARM64 ABI preflight. No executable from the archive is run."""
import base64
import hashlib
import os
from pathlib import Path
import re
import struct
import subprocess
import tarfile
import urllib.request
import urllib.error

# Existing checks of archive, manifest, build info and secure_env SHA256.
from inventory import host, projects

ndk = Path(os.environ['ANDROID_HOME'])/'ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64'
lib = ndk/'sysroot/usr/lib/aarch64-linux-android/35'
assert (lib/'libc.so').is_file()
pending = ['bin/secure_env']
files = {}
with tarfile.open(host,'r:gz') as tar:
    entries = {m.name.removeprefix('./'):m for m in tar}
    while pending:
        path = pending.pop()
        if path in files:
            continue
        data = tar.extractfile(entries[path]).read()
        assert data[:6] == bytes([127,69,76,70,2,1])
        assert struct.unpack_from('<H',data,18)[0]==183
        entry,off = struct.unpack_from('<QQ',data,24)
        size,num = struct.unpack_from('<HH',data,54)
        assert size==56
        headers = [struct.unpack_from('<IIQQQQQQ',data,off+i*size) for i in range(num)]
        interp = [data[p[2]:p[2]+p[5]].rstrip(bytes(1)).decode() for p in headers if p[0]==3]
        align = min(p[7] for p in headers if p[0]==1)
        temp=Path('inspect.elf')
        temp.write_bytes(data)
        dynamic=subprocess.check_output(['readelf','-Wd',temp],text=True)
        needed=re.findall(r'Shared library: \[([^\]]+)\]',dynamic)
        files[path]=(len(data),align,needed)
        print('OBJECT',path,len(data),align,hashlib.sha256(data).hexdigest())
        print('NEEDS',path,','.join(needed))
        if path in ('bin/secure_env','lib64/libc_musl.so'):
            print('LOADER',path,'PT_INTERP',interp,'entry',hex(entry))
            symbols=subprocess.check_output(['readelf','-Ws',temp],text=True)
            for line in symbols.splitlines():
                fields=line.split()
                if len(fields)>=8 and fields[-1] in ('_start','__dls2','__dls3','_dlstart','__libc_start_main','__linker_init'):
                    print('SYMBOL',path,fields[-1],fields[6])
        pending.extend('lib64/'+n for n in needed)
print('CLOSURE count bytes min_alignment',len(files),sum(t[0] for t in files.values()),min(t[1] for t in files.values()))
names={Path(p).name for p in files if p.startswith('lib64/')}
print('NDK35 same names only',sorted(n for n in names if (lib/n).is_file()))
print('APK name mismatch',sorted(n for n in names if not re.fullmatch(r'lib.+\.so',n)))
print('4K_ONLY',sorted(p for p in files if files[p][1]<16384))

for project,folder in [('device/google/cuttlefish','host/commands/secure_env/'),
                       ('device/google/cuttlefish','host/commands/secure_env/rust/'),
                       ('system/weaver',''),('system/keymint',''),('external/tpm2-tss','')]:
    item=projects[project]
    url='https://android.googlesource.com/'+item.get('name')+'/+/'+item.get('revision')+'/'+folder+'Android.bp?format=TEXT'
    try:
        with urllib.request.urlopen(url,timeout=30) as r:
            data=base64.b64decode(r.read())
    except urllib.error.HTTPError as exc:
        print('BP_HTTP',project,folder,exc.code)
        continue
    print('BP',project,folder,item.get('revision'),hashlib.sha256(data).hexdigest())
    if folder=='host/commands/secure_env/':
        assert hashlib.sha256(data).hexdigest()=='4001e7567e2b7522eb969462cc9d5900c0f5cc9868b57bbce1cceb4149886d3f'
    for block in re.split(r'(?m)^}',data.decode()):
        if re.search(r'name: "(secure_env|libweaver_cf_ffi|libkmr_cf_ffi|libweaver_ta|libkmr_ta|tpm2-tss2-esys)"',block):
            print('MODULE',block[block.rfind('// END')+1 if '// END' in block else 0:][-3600:])
