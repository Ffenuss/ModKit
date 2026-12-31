# Only fixed read operations. No guest shell prompt or execution of received text.
code="""stty -echo; exec 2>/dev/null; echo MODE_READY; game=dev.modkit.waveskit.game; while IFS= read -r challenge; do
case $challenge in *[!0-9a-f]*|'') exit 1;; esac
[ ${#challenge} = 32 ] || exit 1
read stamp unused </proc/uptime
response=absent
src=$(cmd package path --user 0 $game </dev/null)
path=${src#package:}
case $path in /data/app/*/base.apk)
response=identity
before=$(sha256sum $path)
if [ ${before%% *} = GAME_PIN ]; then
response=background
uid=$(cmd package list packages -U --user 0 $game </dev/null | sed -n 's/^package:dev[.]modkit[.]waveskit[.]game uid://p')
state=$(cmd activity get-uid-state $uid </dev/null)
case $state in 2|2[!0-9]*)
response=provider
answer=$(content call --uri content://dev.modkit.waveskit.game.mode --method read1 --arg $challenge --user 0 </dev/null)
after=$(cmd package path --user 0 $game </dev/null)
if [ x$after = x$src ]; then response=$answer; fi;;
esac
fi;;
esac
echo MODE1:$challenge:$stamp:$response
done"""
code=code.replace('do\n','do ').replace('then\n','then ').replace('in\n','in ').replace('apk)\n','apk) ').replace(']*)\n',']*) ').replace(';;\n',';; ').replace('\n','; ').replace('do ;','do ').replace('then ;','then ').replace('$path in /','$path in /')
import subprocess
subprocess.run(['bash','-n','-c',code],check=True)
with rcfile.open('a') as f:
    print('\nservice waves-mode /system/bin/sh -c "' + code.replace('$','$$') + '"',file=f)
    print("""    disabled
    oneshot
    console hvc1
    user shell
    group shell
    seclabel u:r:shell:s0

on property:sys.boot_completed=1
    start waves-mode
""", file=f)
