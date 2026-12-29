# Linux transport check only. No trusted commit acknowledgement.
import subprocess as sp, pathlib, select
for name,expected in [('bad',b'3'),('wrong',b'5'),('old',b'4'),('failed',b'F'),('good',b'P')]:
    log=pathlib.Path(name+'.log')
    with sp.Popen(['qemu-system-aarch64','-machine','virt,secure=on','-cpu','cortex-a57','-m','512','-nodefaults','-display','none','-monitor','none','-no-reboot','-serial','file:'+str(log),'-serial','stdio','-bios','assets/rom.bin','-drive',f'if=none,file=assets/{name}.raw,format=raw,readonly=on,id=d','-device','virtio-blk-pci,drive=d'],stdin=sp.PIPE,stdout=sp.PIPE) as p:
        def read():
            assert select.select([p.stdout],[],[],8)[0]
            return p.stdout.read(1)
        try:
            assert read()==b'S'
            p.stdin.write((3).to_bytes(8,'big'))
            p.stdin.flush()
            result=read()
            print(name,result,flush=True)
            assert result==expected
        finally:
            p.kill()
            p.wait()
            print(log.read_text()[-1200:])
