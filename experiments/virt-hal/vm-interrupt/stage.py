"""Disposable runner-owned external AVD only. Never invoke against attached hardware."""
from pathlib import Path
root=Path(__file__).resolve().parents[1]
p=root/'power-check/cycle.py'
s=p.read_text()
def edit(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b)
edit("def restart():\n    adb('shell','input','keyevent','BACK')", """def restart(dirty=False):
    if dirty:
        adb('shell','am','start','-n','dev.modkit.waveshost/.Intake')
    else:
        adb('shell','input','keyevent','BACK')""")
edit("    print('COLD',", """    if dirty:
        prooflog=adb('logcat','-d','-s','VMTime:I')
        assert 'recovery marker detected' in prooflog
        assert 'LIBAVB result=0' in prooflog and 'permissive=0' in prooflog
        assert re.search(r'cryptfs init_user0.*exited with status 0',prooflog)
        assert re.findall(r'storage (\\d+)',prooflog)[-1]==disk
        print('RECOVERED same disk',disk,'AVB FBE enforcing',flush=True)
    print('COLD',""")
edit("""    Path(os.environ['PAIR_TMP'],'revoke').touch()
    scene('revoked',r'профиль недоступен')""",r"""    import hashlib
    assert os.getenv('GITHUB_ACTIONS')=='true' and os.getenv('RUNNER_ENVIRONMENT')=='github-hosted'
    assert adb('shell','getprop','ro.kernel.qemu')=='1'
    assert adb('shell','getprop','ro.product.cpu.abi')=='x86_64'
    assert re.fullmatch(r'emulator-\d+',adb('get-serialno'))
    before=adb('logcat','-d','-s','VMTime:I')
    assert re.findall(r'storage (\d+)',before)[-1]==disk
    assert 'QEMU exit=' not in before
    def processes():
        return [r for r in adb('shell','ps','-A','-o','PID,NAME').splitlines() if 'libvirtprobe' in r or 'dev.modkit.waveshost' in r]
    assert any('libvirtprobe' in r for r in processes())
    print('ABRUPT disposable emulator',processes(),disk,flush=True)
    adb('shell','am','force-stop','dev.modkit.waveshost')
    for _ in range(20):
        if not processes():break
        time.sleep(.5)
    assert not processes(),processes()
    Path(os.environ['PAIR_TMP'],'revoke').touch()
    packed=Path(os.environ['GITHUB_WORKSPACE'])/'experiments/virt-hal/fulldisk/Waves-System.gz'
    with packed.open('rb') as f:
        digest=hashlib.file_digest(f,'sha256').hexdigest()
    assert adb('shell','sha256sum','/sdcard/Download/Waves-System.gz').split()[0]==digest
    print('INTACT source',digest,flush=True)
    restart(True)
    scene('recoverCatalog',r'Выберите игру|Открыть Волны',r'Открыть')""")
edit("PASS live 20 VIP 15 cold VIP 15 revoked rejected","PASS live 20 VIP 15 cold VIP 15 interrupted revoked rejected")
compile(s,str(p),'exec')
p.write_text(s)
p=root/'waves-product/Machine.java'
s=p.read_text()
edit('rechecking=recovery;', 'rechecking=recovery;if(recovery)android.util.Log.i("VMTime","recovery marker detected");')
p.write_text(s)
