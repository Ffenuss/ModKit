install('files-probe/Frame.apk',root/'app/FilesProbe/FilesProbe.apk')
script=rcfile.read_text()
diag='(until getprop sys.boot_completed | grep -qx 1; do sleep 5; done; echo FILES_BOOT; for i in 1 2 3 4; do echo FILES_PERF; cat /proc/loadavg; head -1 /proc/stat; grep -e MemAvailable -e Dirty: /proc/meminfo; grep -e pgmajfault -e pswpout /proc/vmstat; grep -w vda /proc/diskstats; sleep 20; done; am instrument -w dev.modkit.frame/.Frame; echo FILES_FINISHED; dumpsys window | grep mCurrentFocus) </dev/null & '
assert '"' not in diag and '('exec /system/bin/logcat ')==1
rcfile.write_text(script.replace('exec /system/bin/logcat ',diag+'exec /system/bin/logcat '))
 not in diag
import subprocess
subprocess.run(['bash','-n','-c',diag+'exec /system/bin/logcat'],check=True)
assert script.count('exec /system/bin/logcat ')==1
rcfile.write_text(script.replace('exec /system/bin/logcat ',diag+'exec /system/bin/logcat '))
