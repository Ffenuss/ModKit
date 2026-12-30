
install('frame-product/Frame.apk',root/'app/Frame/Frame.apk')
with (root/'build.prop').open('a') as out:
    print('dalvik.vm.dex2oat64.enabled=true',file=out)
    # Stop requesting continuous boot animation frames on the single TCG CPU.
    print('debug.sf.nobootanimation=1',file=out)
    for opt in ['heapstartsize=8m','heapminfree=2m','heapmaxfree=8m','heaptargetutilization=0.75','heapgrowthlimit=128m','heapsize=256m']:
        print('dalvik.vm.'+opt,file=out)
    # Android 15 Build.HW_TIMEOUT_MULTIPLIER for slow emulated hardware.
    print('ro.hw_timeout_multiplier=5',file=out)
    print('log.tag.libEGL=VERBOSE',file=out)
# Enable the actual framework AppWidgetService for SystemUI PeopleSpace.
features=root/'etc/permissions'
features.mkdir(parents=True,exist_ok=True)
(features/'virt-widgets.xml').write_text('<permissions><feature name="android.software.app_widgets"/></permissions>')
s=rcfile.read_text()
assert s.count('echo ART_CONFIG;')==1
# Fixed command in the same read-only console diagnostic. No UI unlock, no guest ADB.
diag='echo ANIMATION; getprop debug.sf.nobootanimation; echo FRAME_ABI; getprop ro.product.cpu.abilist64; getprop dalvik.vm.dex2oat64.enabled; getprop ro.hardware.egl; ls /apex/com.android.art/bin/dex2oat*; (until getprop sys.boot_completed | grep -qx 1; do sleep 5; done; sleep 80; echo FRAME_START; echo BOARD_MULTIPLIER_$$(getprop ro.hw_timeout_multiplier); echo BOARD_USER_$$(settings get secure user_setup_complete); echo BOARD_DEVICE_$$(settings get global device_provisioned); service check wifi; pm list features | grep -e android.hardware.wifi -e android.software.app_widgets; service check appwidget; getprop dalvik.vm.heapminfree; getprop dalvik.vm.heapmaxfree; getprop dalvik.vm.heapgrowthlimit; am start --user 0 -n dev.modkit.frame/.Frame; sleep 65; if ! pidof dev.modkit.frame; then echo FRAME_RETRY; am start --user 0 -n dev.modkit.frame/.Frame; fi; sleep 10; dumpsys window | grep -e mCurrentFocus -e mFocusedApp; dumpsys SurfaceFlinger --list; ps -A -o PID,NAME | grep -e systemui -e launcher -e modkit; dumpsys display | grep -e DisplayDeviceInfo -e mDisplayToken; dumpsys SurfaceFlinger | grep -e HWCDisplay -e activeMode -e connected) </dev/null & '
rcfile.write_text(s.replace('echo ART_CONFIG;',diag+'echo ART_CONFIG;'))
