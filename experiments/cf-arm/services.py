"""Early boot only. All security responses come from the matched CVD binaries."""
from pathlib import Path
import os
import socket
import subprocess
import sys
import time

os.umask(0o077)
tools = Path(os.environ['ANDROID_HOST_OUT'])/'bin'
cfg = Path(os.environ['CUTTLEFISH_CONFIG_FILE'])
import json
assert cfg.is_file()
config = json.loads(cfg.read_text())
assert sorted(config['secure_hals']) == sorted(['guest_gatekeeper_insecure','guest_keymint_insecure','host_oemlock_secure','host_weaver_secure'])
assert config['instances']['1']['guest_enforce_security']
channels = {3:'keymaster',4:'gatekeeper',10:'oemlock',11:'keymint',13:'weaver',17:'jcardsim'}
fds = []
args = [tools/'secure_env','-oemlock_impl=tpm','-weaver_storage_path=weaver_storage.json']
# Match the guest-selected HALs from assemble_cvd. No host KeyMint override.
def attach(key, fd):
    fds.append(fd)
    args.append(f'-{key}={fd}')

def fifo(name):
    os.mkfifo(name,0o600)
    return os.open(name,os.O_RDWR)

ports = []
for i in range(18):
    name = channels.get(i)
    if name:
        attach(name+'_fd_out',fifo(name+'.in'))
        attach(name+'_fd_in',fifo(name+'.out'))
        ch = 'pipe,id=c%d,path=%s' % (i,name)
    elif i == 0:
        kernel = fifo('kernel.fifo')
        ch = 'file,id=c0,path=kernel.fifo'
    else:
        ch = f'file,id=c{i},path=hvc{i}'
    ports.extend(['-device',f'virtio-serial-pci-non-transitional,id=logs{i},max_ports=1',
                  '-chardev',ch,'-device',f'virtconsole,bus=logs{i}.0,nr=0,chardev=c{i}'])

conf = socket.socket(socket.AF_UNIX)
conf.bind('confui.sock')
conf.listen(1)
snap,control = socket.socketpair()
events,writer = os.pipe()
attach('confui_server_fd',conf.fileno())
attach('snapshot_control_fd',snap.fileno())
attach('kernel_events_fd',events)
procs=[]
def launch(cmd, name, descriptors=()):
    with open(name,'wb') as out:
        p=subprocess.Popen(cmd,pass_fds=descriptors,stdout=out,stderr=subprocess.STDOUT)
    procs.append(p)
    return p
try:
    mon=launch([tools/'kernel_log_monitor',f'-log_pipe_fd={kernel}',f'-subscriber_fds={writer}'],'monitor.log',(kernel,writer))
    sec=launch(args,'secure.log',fds)
    time.sleep(1)
    print('preflight monitor/secure_env',mon.poll(),sec.poll(),flush=True)
    if sec.poll() is not None or mon.poll() is not None:
        raise SystemExit('service startup failed')
    vm=launch(sys.argv[1:]+ports,'serial')
    start=time.monotonic()
    rss=[0]*3
    while time.monotonic()-start<100 and vm.poll() is None:
        if sec.poll() is not None or mon.poll() is not None:
            raise SystemExit('service exited during boot')
        for index,p in enumerate(procs):
            try:
                for line in Path(f'/proc/{p.pid}/status').read_text().splitlines():
                    if line.startswith('VmHWM:'):
                        rss[index]=max(rss[index],int(line.split()[1]))
            except (FileNotFoundError, ProcessLookupError):
                pass
        time.sleep(.25)
    print('Sampled VmHWM KiB monitor secure_env QEMU',*rss)
    if any(p.poll() is not None for p in procs):
        raise SystemExit('early exit before observation deadline')
    print('QEMU elapsed %.2f status %s secure_env %s monitor %s' % (time.monotonic()-start,vm.poll(),sec.poll(),mon.poll()))
finally:
    for p in reversed(procs):
        if p.poll() is None:
            p.terminate()
            try: p.wait(5)
            except subprocess.TimeoutExpired:
                p.kill()
                p.wait()
