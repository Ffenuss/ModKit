import subprocess as sp, time, re, xml.etree.ElementTree as ET
def adb(*args):
    return sp.check_output(['adb',*args],text=True).strip()
def click(text, fallback=None):
    for i in range(12):
        adb('shell','uiautomator','dump','/sdcard/window.xml')
        rows=list(ET.fromstring(adb('shell','cat','/sdcard/window.xml')).iter('node'))
        def press(r):
            x,y,u,v=map(int,re.findall(r'\d+',r.attrib['bounds']))
            adb('shell','input','tap',str((x+u)//2),str((y+v)//2))
            print('selected',r.get('text'),flush=True)
            time.sleep(2)
        for r in rows:
            if text.casefold() in r.get('text','').casefold() and (fallback or text=='Downloads' or r.get('class')=='android.widget.Button') and r.get('enabled')=='true':
                press(r)
                return
        if fallback and i==1:
            for r in rows:
                if r.get('content-desc') in ('Show roots','Open navigation drawer','Show navigation drawer'):
                    press(r)
                    click('Downloads')
                    break
        time.sleep(1)
    raise AssertionError([r.get('text') for r in rows][:24])
print(adb('install','experiments/virt-hal/fulldisk/Host.apk'))
for name in ['ModKit-Waves-1.0.apk','Waves-2.0.apk']:
    adb('push','accepted/'+name,'/sdcard/Download/'+name)
    adb('shell','am','broadcast','-a','android.intent.action.MEDIA_SCANNER_SCAN_FILE','-d','file:///sdcard/Download/'+name)
adb('shell','am','start','-n','dev.modkit.waveshost/.Intake')
for name in ['ModKit-Waves','Waves-2.0']:
    click('Выбрать APK')
    click(name,True)
click('Подготовить диск')
adb('shell','uiautomator','dump','/sdcard/status.xml')
print(adb('shell','cat','/sdcard/status.xml')[:1400])
assert 'Диск проверен' in adb('shell','cat','/sdcard/status.xml')
click('Запустить Android')
start=time.monotonic()
peak=0
print("host ABI",adb("shell","getprop","ro.product.cpu.abi"))
try:
    for i in range(230):
        time.sleep(5)
        if i%12==0: print("host process sample",round(time.monotonic()-start),[row for row in adb("shell","ps","-A","-o","PID,RSS,TIME,NAME").splitlines() if "libvirtprobe" in row],flush=True)
        trace=adb('logcat','-d','-s','WavesVM:I','AndroidRuntime:E')
        if 'FATAL EXCEPTION' in trace or 'E WavesVM' in trace:raise RuntimeError(trace[-1600:])
        for line in adb('shell','ps','-A','-o','RSS,NAME').splitlines():
            if 'libvirtprobe' in line:peak=max(peak,int(line.split()[0]))
        if 'frame bytes=' in trace:
            assert 'frame bytes=691215' in trace,trace[-300:]
            break
    else:raise TimeoutError()
finally:
    print('elapsed',time.monotonic()-start,'peak KiB',peak)
    print(adb('logcat','-d','-s','WavesVM:I','AndroidRuntime:E')[-1800:])


def diag():
    return sp.check_output(['adb','exec-out','run-as','dev.modkit.waveshost','cat','cache/diag']).decode(errors='replace')
print('console length',len(diag()),'prefix',repr(diag()[:65]))
if 'ART_CONFIG' not in diag():
    for row in adb('exec-out','run-as','dev.modkit.waveshost','cat','cache/uart').splitlines():
        if 'crashlog' in row or 'virt-storage' in row:print(row[:220])
    raise AssertionError('diagnostic console unavailable')
wake_seen=set()
for i in range(145):
    time.sleep(10)
    if 'FILES_FINISHED' in diag():break
    uart=adb('exec-out','run-as','dev.modkit.waveshost','tail','-n','20','cache/uart')
    if 'PM: suspend exit' not in uart and 'Suspending console(s)' in uart:
        marker=next(x for x in uart.splitlines() if 'Suspending console(s)' in x)
        if marker not in wake_seen:
            wake_seen.add(marker)
            print("Guest asleep, sending one visible power-key press",marker,flush=True)
            click("Питание")
data=diag()
print(adb('logcat','-d','-s','WavesVM:I')[-2200:])
uart=adb('exec-out','run-as','dev.modkit.waveshost','cat','cache/uart')
for line in uart.splitlines():
    if re.search('pciehp|vdb|08.0:|virtio_blk|avc:.*(vold|storage|fuse)',line):print(line[:230])
print("last UART",uart[-650:],"last console",data[-720:])
for pat in [r'PackageInstaller|waveskit|INSTALL_FAILED|PackageManagerException|Going to sleep|DisplayPowerController|FATAL EXCEPTION',r'ANR in |Reason: ContentProvider|Watchdog.*KILLING|binder.*starved|slow binder|^ +[0-9]+ +[0-9]+ +[0-9]+ +[0-9]+ ',r'MediaProvider:|Start proc .*providers.media|Scheduling reset|[Cc]onnected. User|failed to start session|avc:.*(vold|fuse|mediaprovider)|StorageUserConnection|[Ee]xternalStorageServiceImpl|resetting external|[WFE] vold|4D4B|[Tt]imeoutException',r'ExternalStorageProvider|Failed to (load|query|open|mount)|DocumentsUI|DirectoryLoader|RootCursor|DirectoryResult|android\.documentsui|[Ee]xception.*(WAVES|4D4B)|StorageSessionController|TimeoutException|^ *[0-9]+ +[0-9]+ +[0-9]+ +[0-9]+ +[0-9]+ ',r'FilesProbe|dev.modkit.frame|FATAL EXCEPTION|Fatal signal|ANR in |Start proc.*documentsui|AndroidRuntime|instrumentation|out of memory|Watchdog.*KILLING',r'FILES_|WaveProof:|INSTRUMENTATION_|mCurrentFocus',r'^cpu |MemAvailable|Dirty:|pgmajfault|pswpout| vda |^[0-9.]+ [0-9.]+ ',r'ANR in |Reason: |[WFE] InputDispatcher|KeyguardService.*(time|slow)|Binder.*slow|binder.*starved|input dispatching timed out',r'CPU usage from|% TOTAL:|% .*systemui:|pressure/(cpu|memory|io)|Load:|[Ss]low operation|slow dispatch',r'public:254|/storage/4D4B|VISIBLE_FOR_WRITE|4d4b-0001 and state|ExternalStorageService.*(timeout|fail)']:
    lines=[x[:320] for x in data.splitlines() if re.search(pat,x)]
    print("rows",len(lines),pat)
    for line in lines[:65]+lines[max(65,len(lines)-105):]:print(line)
assert 'WaveProof: DocumentsUI shows both APKs' in data
assert 'WaveProof: visible PackageInstaller confirmation' in data
assert 'INSTRUMENTATION_CODE: -1' in data
assert 'ANR in com.android.systemui' not in data

for package in ('control','game'):assert 'WaveProof: verified dev.modkit.waveskit.'+package in data
