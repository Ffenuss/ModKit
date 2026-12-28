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
bp=fetch('Android.bp').read_text()
print("Soong host executable", 'cc_binary_host {' in bp)
for d in ('oemlock','weaver'):
    with urllib.request.urlopen(url+d+'/?format=JSON',timeout=30) as r:
        entries=json.loads(r.read()[4:])['entries']
    for e in entries:
        if e['name'].endswith(('.h','.cpp')) and 'test' not in e['name']:
            p=fetch(d+'/'+e['name'])
            if p.suffix=='.cpp': units.append(p)
units.append(Path('src/host/commands/secure_env/weaver/weaver_ta.h'))
ndk=Path(os.environ['ANDROID_HOME'])/'ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64'
for arch in ('aarch64','x86_64'):
    cc=ndk/'bin'/(arch+'-linux-android35-clang++')
    for p in units:
        r=subprocess.run([cc,'-std=c++20','-fPIC','-Isrc','-x','c++','-c',p,'-o',arch+p.stem+'.o'],capture_output=True,text=True)
        print('COMPILE',arch,p.name,r.returncode,r.stderr[:370])
