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

for repo in ['system/core','build/soong','frameworks/native','system/libbase','development','system/libvintf','bionic','build','system/libhidl','system/tools/aidl','hardware/interfaces','frameworks/native','system/libsysprop','system/libfmq','system/libutils','system/libbinder','system/libvendorsupport']:
    for root in (['libs/'] if repo=='frameworks/native' else ['cc/'] if repo=='build/soong' else ['vndk/'] if repo=='development' else ['']):
        for sub in (['libvendorsupport/'] if repo!='system/libvendorsupport' else ['']):
            path=root+sub+'Android.bp'
            try:
                bp=base64.b64decode(urllib.request.urlopen(f'https://android.googlesource.com/platform/{repo}/+/refs/tags/android-15.0.0_r1/{path}?format=TEXT',timeout=6).read())
            except OSError: continue
            print("FOUND",repo,path,bp.decode()[:2300])
            for inc in ['include','include_llndk','llndk/include']:
                try:
                    data=base64.b64decode(urllib.request.urlopen(f'https://android.googlesource.com/platform/{repo}/+/refs/tags/android-15.0.0_r1/{root}{sub}{inc}/android/llndk-versioning.h?format=TEXT',timeout=6).read())
                except OSError: continue
                print('FOUND_HEADER',inc,hashlib.sha256(data).hexdigest())
                exit()
