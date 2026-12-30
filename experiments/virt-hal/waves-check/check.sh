set -euo pipefail
cd "$(dirname "$0")/../fulldisk"
trap 'grep -Ei "virt-crashlog|hvc0|virtio_console|avc: .*shell" android.log | cut -c1-280 | head -20 || true' EXIT
for pass in 1 2; do
if [ "$pass" = 1 ];then job=test.sh;else job=rerun.sh;fi
status=0
bash "$job" || status=$?
adb exec-out run-as dev.modkit.indexprobe cat cache/trace.log > "$RUNNER_TEMP/pass$pass"
trace="$RUNNER_TEMP/pass$pass"
grep -E 'WaveProof:|SAFE_POWER|BOOT_UUID_|COLD_|INSTRUMENTATION_CODE|shutdown.*(denied|error)|SecurityException|Waves.apk|Manager.apk' "$trace" | cut -c1-240 | tail -48 || true
grep -E 'LIBAVB|CHANNEL CLOSED|Power down|Shutdown|shutdown|Reboot ending|sys.powerctl|Unmoun' android.log | tail -24 || true
test "$status" = 0
grep -F 'reboot: Power down' android.log
grep -F 'COLD_encrypted_file_Enforcing' "$trace"
grep -F 'SAFE_POWER_REQUEST' "$trace"
uuid=$(grep -E '^BOOT_UUID_[0-9a-f-]{36}
adb exec-out run-as dev.modkit.indexprobe cat cache/scan-errors || true
adb exec-out run-as dev.modkit.indexprobe cat cache/copies || true
grep -Ei 'drm.*(atomic|commit|fb=|crtc)|virtio.*keyboard|avc:.*(gpu|card0|renderD|dri|input_device)' android.log | tail -20 || true
for n in $scans; do
 adb exec-out run-as dev.modkit.indexprobe cat cache/scan$n.ppm > scan$n.ppm || true
done
python3 - <<'PY'
import pathlib, hashlib
for p in sorted(pathlib.Path('.').glob('scan*.ppm')):
    if 'verified' in p.name:continue
    data=p.read_bytes()
    if not data.startswith(b'P6'):
        print('missing scanout',p)
        continue
    magic,dim,depth,buf=data.split(b'\n',3)
    w,h=map(int,dim.split())
    assert len(buf)==w*h*3 and depth==b'255'
    print('QMP',p,w,h,hashlib.sha256(buf).hexdigest(),'nonblack',sum(bool(x) for x in buf),'sample_colors',len(set(buf[i:i+3] for i in range(0,len(buf),51))))
    from collections import Counter
    print('RGB histogram',Counter(buf[i:i+3].hex() for i in range(0,len(buf),3)).most_common(6))
    p.rename(p.with_suffix('.verified.ppm'))
PY

# Never upload raw logcat. Only display selected graphics and system diagnostics.
adb exec-out run-as dev.modkit.indexprobe cat cache/trace.log > "$RUNNER_TEMP/guest-trace"
trace="$RUNNER_TEMP/guest-trace"
grep -Ei 'metadata DMA|metadata heap|unexpected RGB|invalid reserved|linear RGB import|Failed to create a valid texture' "$trace" | head -8 || true
if [ "$(wc -c <"$trace")" -lt 1024 ];then head -c 512 "$trace"; exit 1; fi
grep -Ei 'GuestFrame|dex2oat32|DisplayDeviceInfo|HWCDisplay|drmhwc|DrmDevice|DrmResources|kms_swrast|EGL-MAIN|EGL_NOT_INITIALIZED|gralloc4|E (mapper|drm|hwc)|atomic.*failed' "$trace" | cut -c1-260 | tail -52 || true
grep -E 'started service .vendor.hwcomposer|virtio.*input|input:|drm.*virtio' android.log | head -18 || true
grep -Ei 'binder.*(failed|error|undelivered|fds)|avc:.*(gpu|gralloc|allocator|dma|graphics|binder|memfd|ashmem|tmpfs)' android.log | cut -c1-420 | head -40 || true
grep -Ei 'Gralloc[45]|minigbm|cros_gralloc|GraphicBufferAllocator|allocat.*binder|binder.*(failed|error|fd)|mapper.*(error|fail)|avc:.*(gpu|allocator|memfd|tmpfs)' "$trace" | cut -c1-320 | head -65 || true
grep -B12 -A2 -m2 'GraphicBufferAllocator: Failed.*-129' "$trace" | cut -c1-260 || true
for service in vendor.hwcomposer-3 vendor.graphics.allocator surfaceflinger; do
 pid=$(grep -F "started service '$service' has pid" android.log | head -1 | awk '{print $NF}' || true)
 echo "Rendering process $service $pid"
 if [[ $pid =~ ^[0-9]+$ ]]; then
  awk -v pid="$pid" '$3==pid && $5 ~ /[FEW]/ {print substr($0,1,230)}' "$trace" | awk '!seen[substr($0,35,48)]++' | head -35 || true
 fi
done
grep -E 'GuestFrame:|eglSwapBuffers|dequeueBuffer failed|[FWE] (gralloc|BufferQueue|Mapper|libEGL|DRM|hwcomposer)|EGL_BAD|FB_ID|atomic.*failed|[Ss]etClientTarget' "$trace" | cut -c1-220 | tail -32 || true
grep -Ei 'drm.*(commit|plane|crtc|fb=|modeset)' android.log | cut -c1-240 | tail -18 || true
grep -F 'GuestFrame:' "$trace" | tail -16 || true
grep -A14 'WATCHDOG KILLING SYSTEM PROCESS' "$trace" | cut -c1-250 | head -16 || true
grep -A4 'FATAL EXCEPTION IN SYSTEM PROCESS' "$trace" | head -8 || true
grep -A1 '^ANIMATION' "$trace" | head -2 || true
grep -E 'GuestFrame:|[Mm]ain annotated stack trace|BlockingGc|WaitForGcToComplete|Forcing collection' "$trace" | tail -10 || true
grep -Ei 'dma.heap|metadata DMA|metadata heap|failed to mmap reserved|invalid.*metadata|[Mm]apper.*import|linear RGB import' "$trace" android.log | cut -c1-235 | head -15 || true
grep -A5 '^FRAME_START' "$trace" || true
grep -E 'GuestFrame:|WATCHDOG KILLING|Watchdog: +at |linear RGB import|memfd|[gG]ralloc.*failed' "$trace" | grep -v 'linear RGB import' | cut -c1-245 | tail -30 || true
grep -Ei 'ANR in |input dispatching timed out|focus.*dev.modkit.frame|dev.modkit.frame.*focus|Displayed dev.modkit.frame|app died.*dev.modkit.frame|Window.*not responding|[FW] InputDispatcher' "$trace" | cut -c1-245 | tail -24 || true
grep -A5 'AndroidRuntime: Process: com.android.systemui' "$trace" | head -8 || true
grep -E 'mCurrentFocus|mFocusedApp|Service appwidget:|GuestFrame:|E ActivityManager: Reason:| FATAL EXCEPTION IN SYSTEM PROCESS' "$trace" | cut -c1-240 | tail -36 || true
grep -E 'mCurrentFocus|FRAME_SDKSETUP_DIALOG_BACK|GuestFrame:' "$trace" | head -26 || true
grep -E 'BOARD_(USER|DEVICE|MULTIPLIER)|Service wifi:' "$trace" || true
grep -E 'SdkSetup:|virt keyboard|sdksetup.*(error|Exception)|mCurrentFocus|GuestFrame:' "$trace" | head -32 || true
grep -Ei 'WaveProof|dev.modkit.waveskit|INSTRUMENTATION_|BOARD_|mCurrentFocus|Application Error|Waves.apk|Manager.apk|Error type|SecurityException' "$trace" | cut -c1-225 | tail -55 || true
grep -F 'WaveProof:' "$trace" | tail -26 || true
grep -Ei 'KeyguardManager|isKeyguardSecure|isDeviceSecure|LockSettingsService|isSimPinSecure|SIM_STATE|isSimLocked|keyguard.*(exception|error)' "$trace" | cut -c1-220 | tail -18 || true
grep -E '^PERF_|^cpu |^MemAvailable:|^SwapFree:|^Dirty:|^pgmajfault |^pswp|^ *[0-9]+ +[0-9]+ +vda |^[0-9]+[.][0-9]+ [0-9]+[.][0-9]+|^ *[0-9]+ +[A-Z].*(system_server|systemui|dex2oat|waveskit)|BOARD_LOW_RAM' "$trace" | head -210 || true
grep -E 'CPU usage from|% TOTAL:|% .*com.android.systemui:|pressure/(cpu|memory|io)|^.*ActivityManager: Load:|Binder.*slow|Slow Binder|Slow operation|Slow dispatch|[Ww]aited .*ms for|WaitForGcToComplete blocked|dex2oat.*SystemUI|ActivityManager: Reason:' "$trace" | cut -c1-250 | tail -55 || true
grep -Ei 'systemui.*(start proc|bindApplication|bind service|KeyguardService|start took|slow)|Start proc .*systemui|SystemUIService|SystemUIApplication|SystemUIFactory|binder.*(starved|slow)|long monitor contention.*(binder|main)' "$trace" | cut -c1-230 | head -35 || true
grep -E 'WaveProof:|^.{0,1}[a-f0-9]{64}  /vendor/app|binder.*(starved|blocking|slow)' "$trace" | tail -44 || true
grep -A2 ART_CONFIG "$trace" || true
grep -Ei 'clocksource|arch_timer|Memory:|out of memory|page allocation failure|[Mm]map|kernel command line' android.log | head -16 || true
for tag in 'drm_atomic.*commit|atomic_commit|update_plane' 'drm.*(connector|crtc|fb=)' 'drm.*(fail|error)' 'boot_completed|sys.boot|bootanim|audioserver.*signal|zygote.*signal'; do
  grep -Eic "$tag" android.log || true
  grep -Ei "$tag" android.log | tail -9 || true
done
for tag in 'SuspendAll|culprit|jit thread|[EF] zygote|Failed to map|mmap.*fail|mprotect' 'AudioFlinger|audio.*(error|fail|not found)|[EF] (Audio|audioserver)|audio.*IConfig' 'Fatal signal|Abort message|F DEBUG.*#0[0-4]' 'SystemServer +:' 'PackageManager +:' 'ActivityManager +:' 'boot_completed|FinishedBooting|Boot is finished|BOOT_COMPLETED|boot_progress|system_server.*died' 'drmhwc|presentDisplay|validateDisplay|hotplug|HWCDisplay|no display|DisplayDevice|bootanimation'; do
 echo "DIAG $tag"
 grep -Ei "$tag" "$trace" | cut -c1-800 | awk 'NR<=12{print}{a[NR%6]=$0}END{for(i=NR-5;i<=NR;i++)if(i>12)print a[i%6]}' || true
done
for tag in 'IHealth/default|vendor.health|healthd|hal_health|power_supply|BatteryService' 'Failed to start service|Caused by:|SystemServer.*(Exception|failed)|[EF] SystemServer' 'PackageManagerService|ActivityManagerService|StartActivityManager|StartPackageManager|SystemServiceManager.*Starting|sys.boot_completed|Boot is finished' 'IModule/default|IFactory/default|AudioFlinger::onFirstRef' 'drm.*(atomic|plane|scanout)|virtio_gpu.*(flush|scanout)' ; do
 echo "HEALTH CHECK $tag"
 grep -Eih "$tag" android.log "$trace" | cut -c1-370 | awk 'NR<=9{print}{a[NR%5]=$0}END{for(i=NR-4;i<=NR;i++)if(i>9)print a[i%5]} ' || true
done
grep -F 'BatteryService: health: Waited' "$trace"
grep -F 'healthd: No battery devices found' android.log
python3 - "$trace" <<'PY'
import sys,re
raw=open(sys.argv[1],errors='replace').read().splitlines()
for pid in sorted({l.split()[2] for l in raw if 'Entered the Android system server!' in l}):
    rows=[l for l in raw if len(l.split())>4 and l.split()[2]==pid]
    for pattern,limit in [(r' [EFW] (Watchdog|ActivityManager|AndroidRuntime|SystemServer|Zygote|SystemServiceManager|PackageManager|libc |WindowManager|BootReceiver|system_server)',28),(r'StartPackageManager|StartActivityManager|PackageManagerService|ActivityManagerService|Starting phase',14),(r'SystemServerTiming|SystemServiceManager: Starting',10),(r' [EF] ',15),(r'.',10)]:
        print('SERVER',pid,pattern)
        for row in [l for l in rows if re.search(pattern,l)][-limit:]: print(row[:360])
PY
grep -Ei 'lowmemorykiller|lmkd.*kill|out of memory|killed process|oom-kill|watchdog|system_server.*(kill|signal|died)|fatal exception in system' android.log "$trace" | cut -c1-350 | tail -22 || true
for pattern in 'vendor.audio-|audioserver.*(exited|signal)|avc:.*(audio|snd)|CANNOT LINK|linker.*audio' 'IModule/default|IFactory/default|IConfig/default|AudioFlinger|media.audio_policy|media.audio_flinger' 'AHAL_|audio_policy_configuration|EffectFactory|[Ee]rror.*(pcm|ALSA)|Downmix|AudioPolicyManager' 'StartPackageManager|StartActivityManager|Starting phase|StartAudioService|boot_completed|BOOT_COMPLETED|Watchdog.*KILLING' 'F libc|Fatal signal|Abort message|F DEBUG.*#00|AndroidRuntime.*FATAL|E Zygote.*Caused by'; do
 echo "AUDIO GATE $pattern"
 grep -Eih "$pattern" android.log "$trace" | cut -c1-340 | awk 'NR<=20{print}{a[NR%6]=$0}END{for(i=NR-5;i<=NR;i++)if(i>20)print a[i%6]}' || true
done
adb shell run-as dev.modkit.indexprobe ls -l cache/pcm.wav || true
for tag in 'AudioPolicyService|media.audio_policy|media.audio_flinger|AudioFlinger.*(start|register|initialized)' 'AHAL_Main|AHAL_.*(fail|error)|AudioPolicyManager|FactoryHal.*Aidl' 'boot_completed|Boot is finished|StartAudioService|StartWindowManager|I Watchdog|KILLING SYSTEM|OnBootPhase_[0-9]' 'E Zygote|F DEBUG.*#0[0-4] pc|E AndroidRuntime|F libc|F AHAL|F Audio|F system_server'; do
 grep -Ei "$tag" "$trace" | cut -c1-340 | awk 'NR<=14{print}{a[NR%8]=$0}END{for(i=NR-7;i<=NR;i++)if(i>14)print a[i%8]}' || true
done
grep -F 'init: processing action (sys.boot_completed=1)' android.log | head -4 || true
grep -E 'Service (media.audio_policy|media.audio_flinger|activity|package):|GUEST_BOOT|service: (not found|Permission denied)' "$trace" | tail -26 || true
for tag in 'eglInitialize|EGL_NOT_INITIALIZED|avc:.*(gpu_device|sysfs_gpu|dri/|renderD|card0)|failed to (open|load).*dri' 'dex2oat32|ART.*exception|Failed to execute.*dex2oat' 'pcm_open|openProxy|PrimaryMixer|Downmix|libdownmixaidl|E AHAL' ; do
 grep -Ei "$tag" "$trace" | cut -c1-310 | sed -n '1,8p' || true
done
grep -A8 FRAME_ABI "$trace" | head -10 || true
for tag in 'FRAME_START|GuestFrame|dev.modkit.frame|Starting: Intent|Error type|Permission Denial' 'EGL_NOT_INITIALIZED|^.*(E|W) (libEGL|MESA|OpenGLRenderer|HWUI)|failed to open.*(drm|render|card)|loader.*(failed|denied)|[Nn]amespace.*(denied|not accessible)' 'drmhwc|no active display|DisplayDevice|hotplug|primary display|framebuffer|presentDisplay|assign.*plane' 'avc:.*(gpu_device|sysfs_gpu|dri|card0|renderD|surfaceflinger|graphics_composer)|[Cc]annot link|CANNOT LINK' 'dex2oat32|dex2oat64|Failed to execute|Failed to create context'; do
 echo "FRAME DIAG $tag"
 grep -Ei "$tag" "$trace" | cut -c1-490 | awk 'NR<=16{print}{a[NR%7]=$0}END{for(i=NR-6;i<=NR;i++)if(i>16)print a[i%7]}' || true
done
python3 - "$trace" <<'PY'
import re,sys
rows=open(sys.argv[1],errors="replace").read().splitlines()
pids={s.split()[2] for s in rows if 'eglInitialize(' in s and len(s.split())>4}
for pid in sorted(pids)[:4]:
 print('EGL client',pid)
 for s in [r for r in rows if len(r.split())>4 and r.split()[2]==pid and re.search('EGL|DRI|MESA|[Dd]river|[Ll]inker|[Gg]raphics|[Pp]ackage|[Rr]ender|denied|[Ff]ailed',r)][:22]:print(s[:340])
PY
wc -c "$trace"
sha256sum "$trace"
grep -Ei 'Abort message:|Fatal signal|F SurfaceFlinger|E libEGL|E EGL|CANNOT LINK|F DEBUG +: +#0[0-7] |F libc |E hwcomposer|E Gralloc|E mapper|E composer|I SystemServer|Start proc.*system_server|I Zygote.*fork' "$trace" | cut -c1-300 | sed -n '1,55p' || true
test -s "$trace"
grep -Ei 'linear RGB|EGL image|isWriteable|eglSwapBuffers|kms:|SystemServer|drm.*(error|fail)' "$trace" | cut -c1-280 | sed -n '1,23p' || true
for tag in 'softpipe|MESA[-:]|kms_swrast|swrast_dri|libEGL_mesa|libglapi|libhardware\.so|DRI2|libGLES.*mesa' 'EGL|GLES|gralloc|binder.*failed|failed to (open|load)|hwcomposer.*fail' 'Abort message|SEGV|system_server|SystemServer|boot_completed' ; do
 grep -Ei "$tag" "$trace" | cut -c1-400 | sed -n '1,18p' || true
done
for tag in 'netlink_kobject|UEventListener|avc:.*denied.*(graphics_composer|surfaceflinger)' 'drm(hw|-)?.*:|[Hh]otplug|DisplayDevice|primary display|physical display|presentDisplay' 'SystemServer|system_server|Zygote.*(start|fork|fail)|bootanim|boot_completed' ' [EF] (AndroidRuntime|libc |zygote|init |art |hwcomposer|HwcComposer|SurfaceFlinger|audioserver)' ; do
    grep -Ei "$tag" "$trace" | cut -c1-400 | sed -n '1,20p' || true
done
for tag in ' I RenderEngine: (renderer|vendor|version|EGL)|EGLConfig|EGL_CONFIG_ID' 'E (DRM|hwc|composer|gralloc|mapper|surfaceflinger|vulkan|GraphicBuffer|skia)' 'I (SystemServer|ActivityManager|WindowManager|bootanimation)' 'E (AndroidRuntime|Zygote|SystemServer)|F (libc|DEBUG.*Abort)' 'avc:.*denied.*(find|execmem|map|read|write)' ; do
  grep -Ei "$tag" "$trace" | cut -c1-390 | sed -n '1,16p' || true
done
for tag in 'PastelProbe' 'ANGLE.*error' 'libEGL|EGLConfig|GLES:|GL_RENDERER' 'mapper.minigbm|vndksupport|vulkan.pastel|gralloc|native.buffer' ' I SystemServer |system_server|Zygote.*fork' 'avc:.*(execmem|gpu_device|vendor_file|same_process_hal|graphics|surfaceflinger)' ' I (RenderEngine|SurfaceFlinger)'; do
  grep -Ei "$tag" "$trace" | cut -c1-450 | sed -n '1,12p' || true
done
grep -F 'PastelProbe' "$trace" | wc -l || true
grep -Ei 'pastel|swiftshader|VkPhysicalDevice|vkEnumerate|EGLConfig|vulkan.*(namespace|load|fail)|GL_RENDERER|GLES:|cannot locate symbol|not accessible for the namespace|linker.*not found|SystemServer.*start' "$trace" | cut -c1-475 | sed -n '1,36p' || true
grep -Ei ' [VIWEDFA] (libEGL|EGL|ANGLE|vulkan|RenderEngine|Gralloc|mapper|hwcomposer|composer|drmhwc|SurfaceFlinger|minigbm|GraphicBufferAllocator|SystemServer|Zygote|linker)' "$trace" | cut -c1-300 | sed -n '1,85p' || true
for event in "started service 'surfaceflinger'" "started service 'zygote'" "started service 'vendor.hwcomposer-3'" "received signal 6" ; do
    echo "BOOT COUNT $event $(grep -Fc "$event" android.log || true)"
done
grep -E "started service '(surfaceflinger|zygote)'|Service '(surfaceflinger|zygote)' .*signal" android.log | head -12 || true
echo "SYSTEMSERVER LINES $(grep -Ec ' I SystemServer *:' "$trace" || true)"
grep -Ei 'keymint|keystore2.*(signal|exited)|mount_all|fs_mgr|bpfload|netbpfload|/data/apex|user0|failed to mount|tethering|CANNOT LINK|keystore2/src|sharedsecret|binder transaction error|apexd.status|secureclock|keystore2: |vendor.keymint|reboot:|ro.crypto|avc: *denied' android.log | cut -c1-250 | head -120 || true
grep -Ei 'metadata_encryption|keymaster|keymint|vold:|keystore2:|/data/.*(failed|failure)|crypto|avc: *denied|/dev/block/vda11|bpfloader' android.log | sed -n '1,85p' | cut -c1-295 || true
grep -iE 'mount_all|by-name/userdata|vda11|encryptFstab|cryptfs|keymint|gatekeeper|keymaster|decompress|com.android.tethering|bpfload|apexd.status|avc: denied|SystemServer|zygote|powerctl|reboot:|metadata encryption|fscrypt|device-mapper: default-key' android.log | cut -c1-290 | tail -150 || true
if grep -q 'netbpfload-missing' android.log; then echo 'Still on system fallback'; exit 1; fi
grep -Ei 'service .bpfloader.*(status 0|success)|netbpfload: .*success|starting service .zygote' android.log

grep -Ei 'drm|virtio_gpu|graphics.allocator|composer3|zygote|SystemServer|system_server|SurfaceFlinger|CANNOT LINK|linker:|avc: *denied|out of memory|killed process|EGL' android.log | cut -c1-285 | sed -n '1,100p'
grep -F 'NetBpfLoad: success.' android.log
grep -E 'cryptfs init_user0.*exited with status 0' android.log
grep -E 'Initialized virtio_gpu|virtio_gpu.*scanouts' android.log
grep -F "started service 'zygote' has pid" android.log
grep -Ei "vendor.graphics.allocator|Service 'surfaceflinger'|SystemServer|system_server|abort message|renderD128|name=.card0|CANNOT LINK" android.log | cut -c1-350 | tail -40 || true
if grep -E "Service 'vendor.graphics.allocator'.*(exited|received signal)|avc:.*hal_graphics_allocator_default.*(gpu_device|:device:)" android.log; then exit 1; fi
grep -F "started service 'vendor.graphics.allocator' has pid" android.log

# Require a sustained interval from service start until the last kernel
# timestamp. This is a necessary lifecycle gate, not proof of a frame.
python3 - <<'PY'
import re
s=open('android.log').read()
end=float(re.findall(r'^\[\s*([\d.]+)\]',s,re.M)[-1])
ok=True
for name in ('zygote','surfaceflinger','vendor.graphics.allocator','vendor.hwcomposer-3','audioserver','vendor.audio-hal-aidl','vendor.audio-effect-hal-aidl'):
    t=re.findall(r"^\[\s*([\d.]+)\].*started service '"+re.escape(name)+r"' has pid",s,re.M)
    exits=re.findall(r"Service '"+re.escape(name)+r"' .*?(?:received signal|exited with)",s)
    print(name,'starts',len(t),'exits',len(exits),'first to last log',end-float(t[0]) if t else None)
    ok &= len(t)==1 and not exits and end-float(t[0])>=60
assert ok,'guest service lifecycle not stable'
PY
grep -qE ' I SystemServer *:' "$trace"

grep -Ei 'RenderEngine: renderer +: .*softpipe' "$trace"

if grep -E 'Failed to start service com.android.server.BatteryService|Could not find android.hardware.health.IHealth/default' "$trace" android.log; then exit 1; fi
grep -Ei 'BatteryService|IHealth/default' "$trace" | head -10 || test "$?" = 141

grep -F '#0: VirtIO SoundCard at pci/0000:00:06.0' android.log
grep -E 'hasAidlHalService android.hardware.audio.core.IModule/default: true|Successfully connected.*IModule|IModule/default.*registered' "$trace"
grep -E 'hasAidlHalService android.hardware.audio.effect.IFactory/default: true|Successfully connected.*IFactory|IFactory/default.*registered' "$trace"
# Require direct Binder registration evidence, not an optional vendor log string.
grep -F 'init: processing action (sys.boot_completed=1)' android.log
for name in media.audio_policy media.audio_flinger package activity; do
 grep -F "Service $name: found" "$trace" | tail -2
done

python3 - "$trace" <<'PY'
import sys
from pathlib import Path
rows=Path(sys.argv[1]).read_bytes().split(b'\n')
for marker in (b'BOARD_USER_1', b'BOARD_DEVICE_1', b'BOARD_MULTIPLIER_5'):
    matching=[r for r in rows if r.rstrip(b'\r')==marker]
    print("hvc0",repr(matching))
    assert matching
PY
if [ "$pass" = 1 ]; then
grep -F 'virt keyboard/display configured, WLAN absent' "$trace"
grep -F 'WaveProof: original Волна 1 · здоровье 20' "$trace"
grep -F 'WaveProof: profile Волна 1 · здоровье 15' "$trace"
grep -F 'WaveProof: both processes stopped' "$trace"
grep -F 'WaveProof: reopened Волна 1 · здоровье 15' "$trace"
grep -F 'WaveProof: return Волна 1 · здоровье 20' "$trace"
else
grep -F 'WaveProof: second boot' "$trace"
grep -F 'WaveProof: persisted Волна 1 · здоровье 15' "$trace"
grep -F 'WaveProof: restored Волна 1 · здоровье 20' "$trace"
if grep -F 'WaveProof: original ready' "$trace";then exit 1;fi
fi
grep -F 'INSTRUMENTATION_CODE: -1' "$trace"
for hash in 062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e;do
 test "$(grep -c "$hash" "$trace")" -ge 2
done
adb exec-out run-as dev.modkit.indexprobe cat cache/copies | grep -E '^PixelCopy [0-3] .* mismatch=0' | grep -c . | grep -x 4
 "$trace")
disk=$(adb shell run-as dev.modkit.indexprobe stat -c '%d:%i:%s' cache/good.raw)
echo "pass=$pass guest=$uuid disk=$disk"
test -n "$disk"
sha256sum android.log "$trace"
if [ "$pass" = 1 ];then
 old=$uuid; inode=$disk
else
 test "$old" != "$uuid" && test "$inode" = "$disk" || exit 1
fi
cp android.log android-$pass.log
sed -i '/sys.powerctl.*shutdown/,$d' android.log
if [ "$pass" = 1 ];then scans="0 1 2 3";else scans="4 5";fi
adb exec-out run-as dev.modkit.indexprobe cat cache/scan-errors || true
adb exec-out run-as dev.modkit.indexprobe cat cache/copies || true
grep -Ei 'drm.*(atomic|commit|fb=|crtc)|virtio.*keyboard|avc:.*(gpu|card0|renderD|dri|input_device)' android.log | tail -20 || true
for n in 0 1 2 3; do
 adb exec-out run-as dev.modkit.indexprobe cat cache/scan$n.ppm > scan$n.ppm || true
done
python3 - <<'PY'
import pathlib, hashlib
for p in sorted(pathlib.Path('.').glob('scan*.ppm')):
    data=p.read_bytes()
    if not data.startswith(b'P6'):
        print('missing scanout',p)
        continue
    magic,dim,depth,buf=data.split(b'\n',3)
    w,h=map(int,dim.split())
    assert len(buf)==w*h*3 and depth==b'255'
    print('QMP',p,w,h,hashlib.sha256(buf).hexdigest(),'nonblack',sum(bool(x) for x in buf),'sample_colors',len(set(buf[i:i+3] for i in range(0,len(buf),51))))
    from collections import Counter
    print('RGB histogram',Counter(buf[i:i+3].hex() for i in range(0,len(buf),3)).most_common(6))
    p.rename(p.with_suffix('.verified.ppm'))
PY

# Never upload raw logcat. Only display selected graphics and system diagnostics.
adb exec-out run-as dev.modkit.indexprobe cat cache/trace.log > "$RUNNER_TEMP/guest-trace"
trace="$RUNNER_TEMP/guest-trace"
grep -Ei 'metadata DMA|metadata heap|unexpected RGB|invalid reserved|linear RGB import|Failed to create a valid texture' "$trace" | head -8 || true
if [ "$(wc -c <"$trace")" -lt 1024 ];then head -c 512 "$trace"; exit 1; fi
grep -Ei 'GuestFrame|dex2oat32|DisplayDeviceInfo|HWCDisplay|drmhwc|DrmDevice|DrmResources|kms_swrast|EGL-MAIN|EGL_NOT_INITIALIZED|gralloc4|E (mapper|drm|hwc)|atomic.*failed' "$trace" | cut -c1-260 | tail -52 || true
grep -E 'started service .vendor.hwcomposer|virtio.*input|input:|drm.*virtio' android.log | head -18 || true
grep -Ei 'binder.*(failed|error|undelivered|fds)|avc:.*(gpu|gralloc|allocator|dma|graphics|binder|memfd|ashmem|tmpfs)' android.log | cut -c1-420 | head -40 || true
grep -Ei 'Gralloc[45]|minigbm|cros_gralloc|GraphicBufferAllocator|allocat.*binder|binder.*(failed|error|fd)|mapper.*(error|fail)|avc:.*(gpu|allocator|memfd|tmpfs)' "$trace" | cut -c1-320 | head -65 || true
grep -B12 -A2 -m2 'GraphicBufferAllocator: Failed.*-129' "$trace" | cut -c1-260 || true
for service in vendor.hwcomposer-3 vendor.graphics.allocator surfaceflinger; do
 pid=$(grep -F "started service '$service' has pid" android.log | head -1 | awk '{print $NF}' || true)
 echo "Rendering process $service $pid"
 if [[ $pid =~ ^[0-9]+$ ]]; then
  awk -v pid="$pid" '$3==pid && $5 ~ /[FEW]/ {print substr($0,1,230)}' "$trace" | awk '!seen[substr($0,35,48)]++' | head -35 || true
 fi
done
grep -E 'GuestFrame:|eglSwapBuffers|dequeueBuffer failed|[FWE] (gralloc|BufferQueue|Mapper|libEGL|DRM|hwcomposer)|EGL_BAD|FB_ID|atomic.*failed|[Ss]etClientTarget' "$trace" | cut -c1-220 | tail -32 || true
grep -Ei 'drm.*(commit|plane|crtc|fb=|modeset)' android.log | cut -c1-240 | tail -18 || true
grep -F 'GuestFrame:' "$trace" | tail -16 || true
grep -A14 'WATCHDOG KILLING SYSTEM PROCESS' "$trace" | cut -c1-250 | head -16 || true
grep -A4 'FATAL EXCEPTION IN SYSTEM PROCESS' "$trace" | head -8 || true
grep -A1 '^ANIMATION' "$trace" | head -2 || true
grep -E 'GuestFrame:|[Mm]ain annotated stack trace|BlockingGc|WaitForGcToComplete|Forcing collection' "$trace" | tail -10 || true
grep -Ei 'dma.heap|metadata DMA|metadata heap|failed to mmap reserved|invalid.*metadata|[Mm]apper.*import|linear RGB import' "$trace" android.log | cut -c1-235 | head -15 || true
grep -A5 '^FRAME_START' "$trace" || true
grep -E 'GuestFrame:|WATCHDOG KILLING|Watchdog: +at |linear RGB import|memfd|[gG]ralloc.*failed' "$trace" | grep -v 'linear RGB import' | cut -c1-245 | tail -30 || true
grep -Ei 'ANR in |input dispatching timed out|focus.*dev.modkit.frame|dev.modkit.frame.*focus|Displayed dev.modkit.frame|app died.*dev.modkit.frame|Window.*not responding|[FW] InputDispatcher' "$trace" | cut -c1-245 | tail -24 || true
grep -A5 'AndroidRuntime: Process: com.android.systemui' "$trace" | head -8 || true
grep -E 'mCurrentFocus|mFocusedApp|Service appwidget:|GuestFrame:|E ActivityManager: Reason:| FATAL EXCEPTION IN SYSTEM PROCESS' "$trace" | cut -c1-240 | tail -36 || true
grep -E 'mCurrentFocus|FRAME_SDKSETUP_DIALOG_BACK|GuestFrame:' "$trace" | head -26 || true
grep -E 'BOARD_(USER|DEVICE|MULTIPLIER)|Service wifi:' "$trace" || true
grep -E 'SdkSetup:|virt keyboard|sdksetup.*(error|Exception)|mCurrentFocus|GuestFrame:' "$trace" | head -32 || true
grep -Ei 'WaveProof|dev.modkit.waveskit|INSTRUMENTATION_|BOARD_|mCurrentFocus|Application Error|Waves.apk|Manager.apk|Error type|SecurityException' "$trace" | cut -c1-225 | tail -55 || true
grep -F 'WaveProof:' "$trace" | tail -26 || true
grep -Ei 'KeyguardManager|isKeyguardSecure|isDeviceSecure|LockSettingsService|isSimPinSecure|SIM_STATE|isSimLocked|keyguard.*(exception|error)' "$trace" | cut -c1-220 | tail -18 || true
grep -E '^PERF_|^cpu |^MemAvailable:|^SwapFree:|^Dirty:|^pgmajfault |^pswp|^ *[0-9]+ +[0-9]+ +vda |^[0-9]+[.][0-9]+ [0-9]+[.][0-9]+|^ *[0-9]+ +[A-Z].*(system_server|systemui|dex2oat|waveskit)|BOARD_LOW_RAM' "$trace" | head -210 || true
grep -E 'CPU usage from|% TOTAL:|% .*com.android.systemui:|pressure/(cpu|memory|io)|^.*ActivityManager: Load:|Binder.*slow|Slow Binder|Slow operation|Slow dispatch|[Ww]aited .*ms for|WaitForGcToComplete blocked|dex2oat.*SystemUI|ActivityManager: Reason:' "$trace" | cut -c1-250 | tail -55 || true
grep -Ei 'systemui.*(start proc|bindApplication|bind service|KeyguardService|start took|slow)|Start proc .*systemui|SystemUIService|SystemUIApplication|SystemUIFactory|binder.*(starved|slow)|long monitor contention.*(binder|main)' "$trace" | cut -c1-230 | head -35 || true
grep -E 'WaveProof:|^.{0,1}[a-f0-9]{64}  /vendor/app|binder.*(starved|blocking|slow)' "$trace" | tail -44 || true
grep -A2 ART_CONFIG "$trace" || true
grep -Ei 'clocksource|arch_timer|Memory:|out of memory|page allocation failure|[Mm]map|kernel command line' android.log | head -16 || true
for tag in 'drm_atomic.*commit|atomic_commit|update_plane' 'drm.*(connector|crtc|fb=)' 'drm.*(fail|error)' 'boot_completed|sys.boot|bootanim|audioserver.*signal|zygote.*signal'; do
  grep -Eic "$tag" android.log || true
  grep -Ei "$tag" android.log | tail -9 || true
done
for tag in 'SuspendAll|culprit|jit thread|[EF] zygote|Failed to map|mmap.*fail|mprotect' 'AudioFlinger|audio.*(error|fail|not found)|[EF] (Audio|audioserver)|audio.*IConfig' 'Fatal signal|Abort message|F DEBUG.*#0[0-4]' 'SystemServer +:' 'PackageManager +:' 'ActivityManager +:' 'boot_completed|FinishedBooting|Boot is finished|BOOT_COMPLETED|boot_progress|system_server.*died' 'drmhwc|presentDisplay|validateDisplay|hotplug|HWCDisplay|no display|DisplayDevice|bootanimation'; do
 echo "DIAG $tag"
 grep -Ei "$tag" "$trace" | cut -c1-800 | awk 'NR<=12{print}{a[NR%6]=$0}END{for(i=NR-5;i<=NR;i++)if(i>12)print a[i%6]}' || true
done
for tag in 'IHealth/default|vendor.health|healthd|hal_health|power_supply|BatteryService' 'Failed to start service|Caused by:|SystemServer.*(Exception|failed)|[EF] SystemServer' 'PackageManagerService|ActivityManagerService|StartActivityManager|StartPackageManager|SystemServiceManager.*Starting|sys.boot_completed|Boot is finished' 'IModule/default|IFactory/default|AudioFlinger::onFirstRef' 'drm.*(atomic|plane|scanout)|virtio_gpu.*(flush|scanout)' ; do
 echo "HEALTH CHECK $tag"
 grep -Eih "$tag" android.log "$trace" | cut -c1-370 | awk 'NR<=9{print}{a[NR%5]=$0}END{for(i=NR-4;i<=NR;i++)if(i>9)print a[i%5]} ' || true
done
grep -F 'BatteryService: health: Waited' "$trace"
grep -F 'healthd: No battery devices found' android.log
python3 - "$trace" <<'PY'
import sys,re
raw=open(sys.argv[1],errors='replace').read().splitlines()
for pid in sorted({l.split()[2] for l in raw if 'Entered the Android system server!' in l}):
    rows=[l for l in raw if len(l.split())>4 and l.split()[2]==pid]
    for pattern,limit in [(r' [EFW] (Watchdog|ActivityManager|AndroidRuntime|SystemServer|Zygote|SystemServiceManager|PackageManager|libc |WindowManager|BootReceiver|system_server)',28),(r'StartPackageManager|StartActivityManager|PackageManagerService|ActivityManagerService|Starting phase',14),(r'SystemServerTiming|SystemServiceManager: Starting',10),(r' [EF] ',15),(r'.',10)]:
        print('SERVER',pid,pattern)
        for row in [l for l in rows if re.search(pattern,l)][-limit:]: print(row[:360])
PY
grep -Ei 'lowmemorykiller|lmkd.*kill|out of memory|killed process|oom-kill|watchdog|system_server.*(kill|signal|died)|fatal exception in system' android.log "$trace" | cut -c1-350 | tail -22 || true
for pattern in 'vendor.audio-|audioserver.*(exited|signal)|avc:.*(audio|snd)|CANNOT LINK|linker.*audio' 'IModule/default|IFactory/default|IConfig/default|AudioFlinger|media.audio_policy|media.audio_flinger' 'AHAL_|audio_policy_configuration|EffectFactory|[Ee]rror.*(pcm|ALSA)|Downmix|AudioPolicyManager' 'StartPackageManager|StartActivityManager|Starting phase|StartAudioService|boot_completed|BOOT_COMPLETED|Watchdog.*KILLING' 'F libc|Fatal signal|Abort message|F DEBUG.*#00|AndroidRuntime.*FATAL|E Zygote.*Caused by'; do
 echo "AUDIO GATE $pattern"
 grep -Eih "$pattern" android.log "$trace" | cut -c1-340 | awk 'NR<=20{print}{a[NR%6]=$0}END{for(i=NR-5;i<=NR;i++)if(i>20)print a[i%6]}' || true
done
adb shell run-as dev.modkit.indexprobe ls -l cache/pcm.wav || true
for tag in 'AudioPolicyService|media.audio_policy|media.audio_flinger|AudioFlinger.*(start|register|initialized)' 'AHAL_Main|AHAL_.*(fail|error)|AudioPolicyManager|FactoryHal.*Aidl' 'boot_completed|Boot is finished|StartAudioService|StartWindowManager|I Watchdog|KILLING SYSTEM|OnBootPhase_[0-9]' 'E Zygote|F DEBUG.*#0[0-4] pc|E AndroidRuntime|F libc|F AHAL|F Audio|F system_server'; do
 grep -Ei "$tag" "$trace" | cut -c1-340 | awk 'NR<=14{print}{a[NR%8]=$0}END{for(i=NR-7;i<=NR;i++)if(i>14)print a[i%8]}' || true
done
grep -F 'init: processing action (sys.boot_completed=1)' android.log | head -4 || true
grep -E 'Service (media.audio_policy|media.audio_flinger|activity|package):|GUEST_BOOT|service: (not found|Permission denied)' "$trace" | tail -26 || true
for tag in 'eglInitialize|EGL_NOT_INITIALIZED|avc:.*(gpu_device|sysfs_gpu|dri/|renderD|card0)|failed to (open|load).*dri' 'dex2oat32|ART.*exception|Failed to execute.*dex2oat' 'pcm_open|openProxy|PrimaryMixer|Downmix|libdownmixaidl|E AHAL' ; do
 grep -Ei "$tag" "$trace" | cut -c1-310 | sed -n '1,8p' || true
done
grep -A8 FRAME_ABI "$trace" | head -10 || true
for tag in 'FRAME_START|GuestFrame|dev.modkit.frame|Starting: Intent|Error type|Permission Denial' 'EGL_NOT_INITIALIZED|^.*(E|W) (libEGL|MESA|OpenGLRenderer|HWUI)|failed to open.*(drm|render|card)|loader.*(failed|denied)|[Nn]amespace.*(denied|not accessible)' 'drmhwc|no active display|DisplayDevice|hotplug|primary display|framebuffer|presentDisplay|assign.*plane' 'avc:.*(gpu_device|sysfs_gpu|dri|card0|renderD|surfaceflinger|graphics_composer)|[Cc]annot link|CANNOT LINK' 'dex2oat32|dex2oat64|Failed to execute|Failed to create context'; do
 echo "FRAME DIAG $tag"
 grep -Ei "$tag" "$trace" | cut -c1-490 | awk 'NR<=16{print}{a[NR%7]=$0}END{for(i=NR-6;i<=NR;i++)if(i>16)print a[i%7]}' || true
done
python3 - "$trace" <<'PY'
import re,sys
rows=open(sys.argv[1],errors="replace").read().splitlines()
pids={s.split()[2] for s in rows if 'eglInitialize(' in s and len(s.split())>4}
for pid in sorted(pids)[:4]:
 print('EGL client',pid)
 for s in [r for r in rows if len(r.split())>4 and r.split()[2]==pid and re.search('EGL|DRI|MESA|[Dd]river|[Ll]inker|[Gg]raphics|[Pp]ackage|[Rr]ender|denied|[Ff]ailed',r)][:22]:print(s[:340])
PY
wc -c "$trace"
sha256sum "$trace"
grep -Ei 'Abort message:|Fatal signal|F SurfaceFlinger|E libEGL|E EGL|CANNOT LINK|F DEBUG +: +#0[0-7] |F libc |E hwcomposer|E Gralloc|E mapper|E composer|I SystemServer|Start proc.*system_server|I Zygote.*fork' "$trace" | cut -c1-300 | sed -n '1,55p' || true
test -s "$trace"
grep -Ei 'linear RGB|EGL image|isWriteable|eglSwapBuffers|kms:|SystemServer|drm.*(error|fail)' "$trace" | cut -c1-280 | sed -n '1,23p' || true
for tag in 'softpipe|MESA[-:]|kms_swrast|swrast_dri|libEGL_mesa|libglapi|libhardware\.so|DRI2|libGLES.*mesa' 'EGL|GLES|gralloc|binder.*failed|failed to (open|load)|hwcomposer.*fail' 'Abort message|SEGV|system_server|SystemServer|boot_completed' ; do
 grep -Ei "$tag" "$trace" | cut -c1-400 | sed -n '1,18p' || true
done
for tag in 'netlink_kobject|UEventListener|avc:.*denied.*(graphics_composer|surfaceflinger)' 'drm(hw|-)?.*:|[Hh]otplug|DisplayDevice|primary display|physical display|presentDisplay' 'SystemServer|system_server|Zygote.*(start|fork|fail)|bootanim|boot_completed' ' [EF] (AndroidRuntime|libc |zygote|init |art |hwcomposer|HwcComposer|SurfaceFlinger|audioserver)' ; do
    grep -Ei "$tag" "$trace" | cut -c1-400 | sed -n '1,20p' || true
done
for tag in ' I RenderEngine: (renderer|vendor|version|EGL)|EGLConfig|EGL_CONFIG_ID' 'E (DRM|hwc|composer|gralloc|mapper|surfaceflinger|vulkan|GraphicBuffer|skia)' 'I (SystemServer|ActivityManager|WindowManager|bootanimation)' 'E (AndroidRuntime|Zygote|SystemServer)|F (libc|DEBUG.*Abort)' 'avc:.*denied.*(find|execmem|map|read|write)' ; do
  grep -Ei "$tag" "$trace" | cut -c1-390 | sed -n '1,16p' || true
done
for tag in 'PastelProbe' 'ANGLE.*error' 'libEGL|EGLConfig|GLES:|GL_RENDERER' 'mapper.minigbm|vndksupport|vulkan.pastel|gralloc|native.buffer' ' I SystemServer |system_server|Zygote.*fork' 'avc:.*(execmem|gpu_device|vendor_file|same_process_hal|graphics|surfaceflinger)' ' I (RenderEngine|SurfaceFlinger)'; do
  grep -Ei "$tag" "$trace" | cut -c1-450 | sed -n '1,12p' || true
done
grep -F 'PastelProbe' "$trace" | wc -l || true
grep -Ei 'pastel|swiftshader|VkPhysicalDevice|vkEnumerate|EGLConfig|vulkan.*(namespace|load|fail)|GL_RENDERER|GLES:|cannot locate symbol|not accessible for the namespace|linker.*not found|SystemServer.*start' "$trace" | cut -c1-475 | sed -n '1,36p' || true
grep -Ei ' [VIWEDFA] (libEGL|EGL|ANGLE|vulkan|RenderEngine|Gralloc|mapper|hwcomposer|composer|drmhwc|SurfaceFlinger|minigbm|GraphicBufferAllocator|SystemServer|Zygote|linker)' "$trace" | cut -c1-300 | sed -n '1,85p' || true
for event in "started service 'surfaceflinger'" "started service 'zygote'" "started service 'vendor.hwcomposer-3'" "received signal 6" ; do
    echo "BOOT COUNT $event $(grep -Fc "$event" android.log || true)"
done
grep -E "started service '(surfaceflinger|zygote)'|Service '(surfaceflinger|zygote)' .*signal" android.log | head -12 || true
echo "SYSTEMSERVER LINES $(grep -Ec ' I SystemServer *:' "$trace" || true)"
grep -Ei 'keymint|keystore2.*(signal|exited)|mount_all|fs_mgr|bpfload|netbpfload|/data/apex|user0|failed to mount|tethering|CANNOT LINK|keystore2/src|sharedsecret|binder transaction error|apexd.status|secureclock|keystore2: |vendor.keymint|reboot:|ro.crypto|avc: *denied' android.log | cut -c1-250 | head -120 || true
grep -Ei 'metadata_encryption|keymaster|keymint|vold:|keystore2:|/data/.*(failed|failure)|crypto|avc: *denied|/dev/block/vda11|bpfloader' android.log | sed -n '1,85p' | cut -c1-295 || true
grep -iE 'mount_all|by-name/userdata|vda11|encryptFstab|cryptfs|keymint|gatekeeper|keymaster|decompress|com.android.tethering|bpfload|apexd.status|avc: denied|SystemServer|zygote|powerctl|reboot:|metadata encryption|fscrypt|device-mapper: default-key' android.log | cut -c1-290 | tail -150 || true
if grep -q 'netbpfload-missing' android.log; then echo 'Still on system fallback'; exit 1; fi
grep -Ei 'service .bpfloader.*(status 0|success)|netbpfload: .*success|starting service .zygote' android.log

grep -Ei 'drm|virtio_gpu|graphics.allocator|composer3|zygote|SystemServer|system_server|SurfaceFlinger|CANNOT LINK|linker:|avc: *denied|out of memory|killed process|EGL' android.log | cut -c1-285 | sed -n '1,100p'
grep -F 'NetBpfLoad: success.' android.log
grep -E 'cryptfs init_user0.*exited with status 0' android.log
grep -E 'Initialized virtio_gpu|virtio_gpu.*scanouts' android.log
grep -F "started service 'zygote' has pid" android.log
grep -Ei "vendor.graphics.allocator|Service 'surfaceflinger'|SystemServer|system_server|abort message|renderD128|name=.card0|CANNOT LINK" android.log | cut -c1-350 | tail -40 || true
if grep -E "Service 'vendor.graphics.allocator'.*(exited|received signal)|avc:.*hal_graphics_allocator_default.*(gpu_device|:device:)" android.log; then exit 1; fi
grep -F "started service 'vendor.graphics.allocator' has pid" android.log

# Require a sustained interval from service start until the last kernel
# timestamp. This is a necessary lifecycle gate, not proof of a frame.
python3 - <<'PY'
import re
s=open('android.log').read()
end=float(re.findall(r'^\[\s*([\d.]+)\]',s,re.M)[-1])
ok=True
for name in ('zygote','surfaceflinger','vendor.graphics.allocator','vendor.hwcomposer-3','audioserver','vendor.audio-hal-aidl','vendor.audio-effect-hal-aidl'):
    t=re.findall(r"^\[\s*([\d.]+)\].*started service '"+re.escape(name)+r"' has pid",s,re.M)
    exits=re.findall(r"Service '"+re.escape(name)+r"' .*?(?:received signal|exited with)",s)
    print(name,'starts',len(t),'exits',len(exits),'first to last log',end-float(t[0]) if t else None)
    ok &= len(t)==1 and not exits and end-float(t[0])>=60
assert ok,'guest service lifecycle not stable'
PY
grep -qE ' I SystemServer *:' "$trace"

grep -Ei 'RenderEngine: renderer +: .*softpipe' "$trace"

if grep -E 'Failed to start service com.android.server.BatteryService|Could not find android.hardware.health.IHealth/default' "$trace" android.log; then exit 1; fi
grep -Ei 'BatteryService|IHealth/default' "$trace" | head -10 || test "$?" = 141

grep -F '#0: VirtIO SoundCard at pci/0000:00:06.0' android.log
grep -E 'hasAidlHalService android.hardware.audio.core.IModule/default: true|Successfully connected.*IModule|IModule/default.*registered' "$trace"
grep -E 'hasAidlHalService android.hardware.audio.effect.IFactory/default: true|Successfully connected.*IFactory|IFactory/default.*registered' "$trace"
# Require direct Binder registration evidence, not an optional vendor log string.
grep -F 'init: processing action (sys.boot_completed=1)' android.log
for name in media.audio_policy media.audio_flinger package activity; do
 grep -F "Service $name: found" "$trace" | tail -2
done

python3 - "$trace" <<'PY'
import sys
from pathlib import Path
rows=Path(sys.argv[1]).read_bytes().split(b'\n')
for marker in (b'BOARD_USER_1', b'BOARD_DEVICE_1', b'BOARD_MULTIPLIER_5'):
    matching=[r for r in rows if r.rstrip(b'\r')==marker]
    print("hvc0",repr(matching))
    assert matching
PY
grep -F 'virt keyboard/display configured, WLAN absent' "$trace"
grep -F 'WaveProof: original Волна 1 · здоровье 20' "$trace"
grep -F 'WaveProof: profile Волна 1 · здоровье 15' "$trace"
grep -F 'WaveProof: both processes stopped' "$trace"
grep -F 'WaveProof: reopened Волна 1 · здоровье 15' "$trace"
grep -F 'WaveProof: return Волна 1 · здоровье 20' "$trace"
grep -F 'INSTRUMENTATION_CODE: -1' "$trace"
for hash in 062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e;do
 test "$(grep -c "$hash" "$trace")" -ge 2
done
adb exec-out run-as dev.modkit.indexprobe cat cache/copies | grep -E '^PixelCopy [0-3] .* mismatch=0' | grep -c . | grep -x 4

done
adb exec-out run-as dev.modkit.indexprobe cat cache/copies | grep -E '^PixelCopy [45] .* mismatch=0' | grep -c . | grep -x 2
