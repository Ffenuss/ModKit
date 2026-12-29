import urllib.request,base64,hashlib,re
for path in ['frameworks/native/libs/binder/ndk/Android.bp','bionic/libc/Android.bp','build/soong/cc/library.go','build/soong/cc/llndk.go','build/soong/cc/cc.go','bionic/Android.bp','system/core/Android.bp','frameworks/native/Android.bp']:
    repo,file=path.split('/',1) if path.startswith('bionic') else ('/'.join(path.split('/')[:2]),path.split('/',2)[2])
    try:
        data=base64.b64decode(urllib.request.urlopen(f'https://android.googlesource.com/platform/{repo}/+/refs/tags/android-15.0.0_r1/{file}?format=TEXT',timeout=12).read())
    except OSError as e:
        print(path,e)
        continue
    print(path,hashlib.sha256(data).hexdigest())
    lines=data.decode().splitlines()
    for i,line in enumerate(lines):
        if re.search('llndk.version|versioning|llndk.header|include_platform|llndk/include',line,re.I):
            print(i+1,' '.join(lines[max(i-2,0):i+4])[:440])
