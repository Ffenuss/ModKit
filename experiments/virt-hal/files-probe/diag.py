install('files-probe/Frame.apk',root/'app/FilesProbe/FilesProbe.apk')
script=rcfile.read_text()
diag='(until getprop sys.boot_completed | grep -qx 1; do sleep 5; done; echo FILES_BOOT $$(cat /proc/sys/kernel/random/boot_id) $$(getenforce) $$(getprop ro.crypto.state) $$(getprop ro.crypto.type) count=$$(settings get global boot_count); for i in 1 2 3 4; do echo FILES_PERF; cat /proc/loadavg; head -1 /proc/stat; grep -e MemAvailable -e Dirty: /proc/meminfo; grep -e pgmajfault -e pswpout /proc/vmstat; cat /sys/class/block/vda/stat; sleep 20; done; echo FILES_WAIT; prev=0; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do set -- $$(head -1 /proc/stat); echo FILES_IDLE_$$5; if [ $$prev -gt 0 ] && [ $$5 -gt $$((prev+20)) ]; then break; fi; prev=$$5; sleep 8; done; echo FILES_INSTRUMENT; am instrument -w dev.modkit.frame/.Frame; dumpsys window | grep mCurrentFocus; echo FILES_SHUTDOWN budget=$$(getprop ro.build.shutdown_timeout); grep -e /data_mirror/data_ce/null/0 -e /storage/4D4B -e /mnt/user/0 /proc/self/mountinfo; ps -A -o PID,NAME | grep -e vold -e apexd -e providers.media; echo FILES_FDS; lsof 2>/dev/null | grep -e /data_mirror/data_ce/null/0 -e /storage/4D4B | cut -c1-95 | head -20; echo FILES_FINISHED; sleep 4; svc power shutdown) </dev/null & '
assert chr(34) not in diag and chr(36) not in diag.replace(chr(36)*2,'')
import subprocess
subprocess.run(['bash','-n','-c',diag.replace(chr(36)*2,chr(36))+'exec /system/bin/logcat'],check=True)
assert script.count('exec /system/bin/logcat ')==1
rcfile.write_text(script.replace('exec /system/bin/logcat ',diag+'exec /system/bin/logcat '))
