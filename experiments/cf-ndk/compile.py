"""Compile original translation units using only public Android NDK headers."""
import base64,hashlib,json,subprocess,os,urllib.request,urllib.error
from pathlib import Path
from inventory import url,base,target,build,rev
def fetch(path):
    with urllib.request.urlopen(url+path+'?format=TEXT',timeout=30) as r:
        data=base64.b64decode(r.read())
    p=Path('src/host/commands/secure_env')/path
    p.parent.mkdir(exist_ok=True,parents=True)
    p.write_bytes(data)
    print('UNIT',path,hashlib.sha256(data).hexdigest())
    return p
units=[fetch('secure_env_not_windows_main.cpp')]
for d in ('oemlock','weaver'):
    with urllib.request.urlopen(url+d+'/?format=JSON',timeout=30) as r:
        entries=json.loads(r.read()[4:])['entries']
    for e in entries:
        if e['name'].endswith(('.h','.cpp')) and 'test' not in e['name']:
            p=fetch(d+'/'+e['name'])
            if p.suffix=='.cpp': units.append(p)
ndk=Path(os.environ['ANDROID_HOME'])/'ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64'
for arch in ('aarch64','x86_64'):
    cc=ndk/'bin'/(arch+'-linux-android35-clang++')
    for p in units:
        r=subprocess.run([cc,'-std=c++20','-fPIC','-Isrc','-c',p,'-o',arch+p.stem+'.o'],capture_output=True,text=True)
        print('COMPILE',arch,p.name,r.returncode,r.stderr[:370])
for other in ('aosp_cf_x86_64_phone-userdebug','aosp_cf_x86_64_only_phone-userdebug'):
    otherbase=base.replace(target,other)
    try:
        with urllib.request.urlopen(otherbase+'/raw/manifest_'+build+'.xml',timeout=25) as r:
            manifest=r.read()
        print('X86 manifest',other,hashlib.sha256(manifest).hexdigest(),'CF same',rev.encode() in manifest)
        if rev.encode() not in manifest: continue
        h=hashlib.sha256()
        size=0
        with urllib.request.urlopen(otherbase+'/raw/cvd-host_package.tar.gz',timeout=90) as r:
            while buf:=r.read(2**20):
                size+=len(buf)
                assert size<2**31
                h.update(buf)
        print('X86 archive',size,h.hexdigest())
        break
    except urllib.error.HTTPError as e:
        print('X86 unavailable',other,e.code)
