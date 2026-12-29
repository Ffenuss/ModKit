import pathlib,subprocess as sp,time,select,shutil
P=pathlib.Path
for name,off,expect in [('wrong',256000,b'5'),('kernel',2048,b'3'),('init',198656,b'3'),('vendor',247808,b'3'),('good',0,b'V')]:
    disk=P('assets/good.raw')
    if not off:
        sp.run(['cp','--sparse=always','assets/good.raw','case.raw'],check=True)
        disk=P('case.raw')
    if off:
        disk=P('case.raw')
        sp.run(['cp','--sparse=always','assets/good.raw',disk],check=True)
        with disk.open('r+b') as f:
            f.seek(off*512)
            if name=='wrong':
                f.write(P('other.vbmeta').read_bytes())
            else:
                f.seek(4096,1)
                x=f.read(1)[0]
                f.seek(-1,1)
                f.write(bytes([x^1]))
    start=time.monotonic()
    log=P(name+'.log')
    peak=0
    with sp.Popen(['qemu-system-aarch64','-machine','virt,secure=on,virtualization=on,gic-version=2','-cpu','cortex-a57','-m','1024','-smp','1','-nodefaults','-display','none','-monitor','none','-no-reboot','-serial','file:'+str(log),'-serial','stdio','-bios','assets/rom.bin','-drive',f'if=none,file={disk},format=raw,readonly=off,id=d','-device','virtio-blk-pci,drive=d','-device','virtio-rng-pci'],stdin=sp.PIPE,stdout=sp.PIPE) as p:
        def read():
            assert select.select([p.stdout],[],[],45)[0]
            return p.stdout.read(1)
        try:
            assert read()==b'S'
            p.stdin.write((3).to_bytes(8,'big'))
            p.stdin.flush()
            result=read()
            print(name,result,flush=True)
            assert result==expect
            if not off:
                p.stdin.write(b'C')
                p.stdin.flush()
                seen=False
                while time.monotonic()-start<85 and p.poll() is None:
                    status=P(f'/proc/{p.pid}/status').read_text()
                    for line in status.splitlines():
                        if line.startswith('VmRSS:'): peak=max(peak,int(line.split()[1]))
                    msg=log.read_bytes()
                    if b'init first stage started' in msg:
                        seen=True
                        if b'init second stage started' in msg or b'Reboot ending' in msg: break
                    if b'Kernel panic' in msg: break
                    time.sleep(.2)
                assert b'init first stage started' in log.read_bytes()
                print("SECOND_STAGE",b'init second stage started' in log.read_bytes())
        finally:
            p.kill()
            p.wait()
            print(name,'elapsed_s',time.monotonic()-start,'peak_sample_kib',peak)
            print(log.read_text(errors='replace')[-65000 if not off else -1100:])
