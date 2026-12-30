# Product specialization for the pinned playback-only VirtIO board.
from pathlib import Path
import re
d=Path('hal/audio/aidl/default')
def edit(name,fn):
    p=d/name
    s=p.read_text()
    t=fn(s)
    assert t!=s,name
    p.write_text(t)
def module(s):
    for name in ('ModuleRemoteSubmix','ModuleStub','ModuleUsb','ModuleBluetooth'):
        old='return ndk::SharedRefBase::make<'+name+'>(std::move(config));'
        assert s.count(old)==1
        s=s.replace(old,'return nullptr;')
    return s
edit('Module.cpp',module)
def primary(s):
    i=s.index('return createStreamInstance<StreamInPrimary>')
    return s[:i]+'return ndk::ScopedAStatus::fromExceptionCode(EX_UNSUPPORTED_OPERATION);'+s[s.index(';',i)+1:]
edit('ModulePrimary.cpp',primary)
def header(s):
    i=s.index('class StreamInPrimary final')
    j=s.index('class StreamOutPrimary final')
    k=s.index('  private:',j)
    return s[:i]+s[j:k].replace('public StreamSwitcher,','public StreamPrimary,')+'''  private:
    void onClose(StreamDescriptor::State) override { defaultOnClose(); }
};
'''+s[s.index('}  // namespace',k):]
edit('include/core-impl/StreamPrimary.h',header)
def impl(s):
    i=s.index('// This is a workaround',s.index('StreamPrimary::transfer'))
    j=s.index('::android::status_t StreamPrimary::refinePosition',i)
    s=s[:i]+'''return StreamAlsa::transfer(buffer, frameCount, actualFrameCount, latencyMs);
}

'''+s[j:]
    a=s.index('StreamInPrimary::StreamInPrimary')
    b=s.index('StreamOutPrimary::StreamOutPrimary')
    c=s.index('bool StreamOutPrimary::useStubStream')
    return s[:a]+s[b:c].replace('StreamSwitcher(&mContextInstance','StreamPrimary(&mContextInstance')+'}  // namespace aidl::android::hardware::audio::core\n'
edit('primary/StreamPrimary.cpp',impl)
def effects(s):
    # Non-APEX vendor build: retain upstream vendor effect lookup only.
    i=s.index('    if constexpr (__ANDROID_VENDOR_API__ >= 202404)')
    return s[:i]+s[s.index('    // If audio effects libs are not in vendor apex',i):]
edit('EffectConfig.cpp',effects)

def effectmain(s):
    i=s.index('    if constexpr (__ANDROID_VENDOR_API__ >= 202404)')
    j=s.index('    return android::audio_find_readable_configuration_file',i)
    return s[:i]+s[j:]
edit('EffectMain.cpp',effectmain)
