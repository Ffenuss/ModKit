
install('frame-product/Frame.apk',root/'app/Frame/Frame.apk')
with (root/'build.prop').open('a') as out:
    print('dalvik.vm.dex2oat64.enabled=true',file=out)
    # Stop requesting continuous boot animation frames on the single TCG CPU.
    print('debug.sf.nobootanimation=1',file=out)
    print('log.tag.libEGL=VERBOSE',file=out)
s=rcfile.read_text()
assert s.count('echo ART_CONFIG;')==1
# Fixed command in the same read-only console diagnostic. No UI unlock, no guest ADB.
diag='echo ANIMATION; getprop debug.sf.nobootanimation; echo FRAME_ABI; getprop ro.product.cpu.abilist64; getprop dalvik.vm.dex2oat64.enabled; getprop ro.hardware.egl; ls /apex/com.android.art/bin/dex2oat*; (until getprop sys.boot_completed | grep -qx 1; do sleep 5; done; echo FRAME_START; cmd package path dev.modkit.frame; cmd package resolve-activity --brief --user 0 -n dev.modkit.frame/.Frame; am start --user 0 -n dev.modkit.frame/.Frame; sleep 10; dumpsys SurfaceFlinger --list; ps -A -o PID,NAME | grep -e systemui -e launcher -e modkit; dumpsys display | grep -e DisplayDeviceInfo -e mDisplayToken; dumpsys SurfaceFlinger | grep -e HWCDisplay -e activeMode -e connected) </dev/null & '
rcfile.write_text(s.replace('echo ART_CONFIG;',diag+'echo ART_CONFIG;'))
