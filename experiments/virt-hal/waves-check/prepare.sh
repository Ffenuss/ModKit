set -eu
cp ../waves-check/{Viewer,Scanout}.java .
python3 - <<'PY'
from pathlib import Path
p=Path("Probe.java")
s=p.read_text().replace('"-m","1024"','"-m","1536"').replace('"-monitor","none"', '"-monitor","none","-audiodev","wav,id=guest,path="+dir.resolve("pcm.wav"),"-device","virtio-sound-pci,audiodev=guest,streams=1,addr=0x6","-device","virtio-keyboard-pci,addr=0x7","-trace","enable=virtio_gpu_cmd_set_scanout*","-trace","enable=virtio_gpu_cmd_res_flush*","-qmp","unix:"+dir.resolve("gpu.qmp")+",server=on,wait=off"')
s=s.replace('while (p.isAlive()) {','''int shot=again?4:0; long due=220000;
            while (p.isAlive()) {
                if (shot<(again?6:4) && SystemClock.elapsedRealtime()-start >= due) {
                    if(Scanout.take(this,dir,shot))shot++;
                    due=SystemClock.elapsedRealtime()-start+(2500);
                }''')
assert 'gpu.qmp' in s and 'Scanout.take' in s
s=s.replace("b.putString(\"proof\",runBoot());".replace('"', '"'), 'startActivitySync(new android.content.Intent(getTargetContext(),Viewer.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); b.putString("proof",runBoot());')
s=s.replace('@Override public void onCreate(Bundle args) {','private boolean again; @Override public void onCreate(Bundle args) { again="yes".equals(args.getString("again"));')
s=s.replace('ledger.provision();','if(!again){ledger.provision();').replace('ledger.advance(0,3);','ledger.advance(0,3);} if(ledger.read(0)!=3)throw new SecurityException("ledger");')
s=s.replace('for (Path path :','if(!again) for (Path path :')
s=s.replace('if (trace.contains("Reboot ending")','if (trace.contains("reboot: System halted") && trace.contains("sync() after umount took") && trace.contains("Reboot ending, jumping to kernel")) { Scanout.quitHalted(dir); if(!p.waitFor(20,TimeUnit.SECONDS))throw new IOException("QMP quit"); break; } if (trace.contains("Kernel panic")')
s=s.replace('return "FIRST_STAGE','if(p.isAlive() || p.exitValue()!=0 || !new String(Files.readAllBytes(log),"UTF-8").contains("reboot: System halted")) throw new IOException("no clean poweroff"); return "FIRST_STAGE')
s=s.replace('p.destroyForcibly();','if(p.isAlive())p.destroyForcibly();')
# Once AVB and second-stage init are established, poll only the UART tail.
s=s.replace('String trace=new String(Files.readAllBytes(log),"UTF-8");','''String trace;
                try(RandomAccessFile uart=new RandomAccessFile(log.toFile(),"r")){
                    long len=uart.length();
                    byte[] tail=new byte[(int)Math.min(len,second<0?8388608:131072)];
                    uart.seek(len-tail.length);
                    uart.readFully(tail);
                    trace=new String(tail,"UTF-8");
                }''')
s=s.replace('if (trace.contains("init first stage started")','if (second>=0 || (trace.contains("init first stage started")').replace('&& ledger.read(0)==3) {','&& ledger.read(0)==3)) {')
s=s.replace('Thread.sleep(200);','Thread.sleep(second<0?200:1200);')
s=s.replace('throw new IOException("no clean poweroff")','throw new IOException("no clean poweroff ms="+(SystemClock.elapsedRealtime()-start)+" live="+p.isAlive()+" uart="+Files.size(log)+" trace="+Files.size(dir.resolve("trace.log")))')
p.write_text(s)
PY
sed -i 's/xres=720,yres=1280/xres=360,yres=640/;s/210000/1810000/g;s/waitFor(250/waitFor(1850/g;s/|| Files.size(log)>2097152/|| Files.size(log)>8388608/' ../storage/boot.sh
sed -i 's/loglevel=7/loglevel=8 drm.debug=0x04/' handoff.h
grep -F drm.debug handoff.h
sed -i 's@cat cache/error || true@cat cache/error > gpu-errors.txt || true\nhead -25 gpu-errors.txt\ngrep -c virtio_gpu_cmd gpu-errors.txt || true@' test.sh
# Only this new GPT. disk.py obtains its exact partition length from signed vendor.img.
grep -F 'add_hashtree_footer --hash_algorithm sha256 --partition_name vendor --partition_size 67108864' build.sh
sed -i '/add_hashtree_footer .*--partition_name vendor /s/--partition_size 67108864/--partition_size 100663296/' build.sh
grep -F 'partition_name vendor --partition_size 100663296' build.sh
(cd .. && bash sdk-board/build.sh)
sed -i '/^mkdir payload$/i (source ../sdk-board/stage.sh)' build.sh
sed -i 's/^for n in system product system_ext system_dlkm; do ln/ln -s ..\/board\/system_ext.img system_ext.img\nfor n in system product system_dlkm; do ln/' build.sh
grep -F 'ln -s ../board/system_ext.img system_ext.img' build.sh
sed -n '/^adb shell am instrument/,$p' test.sh | sed 's/am instrument -w/am instrument -w -e again yes/' > rerun.sh
sed -i '1i set -eu; pkg=dev.modkit.indexprobe' rerun.sh
bash ../storage/boot.sh
