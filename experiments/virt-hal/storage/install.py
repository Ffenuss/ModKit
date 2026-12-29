# Execute before the existing vendor-v1 dependency walk. Only the
# SDK's actual software security HALs. No reuse of Ranchu board policy.
stock=Path('stock')
for service,sha in {
    'android.hardware.security.keymint-service':'d8a4f10b3965b0e9db862c5b6d475831a5ca05bbfc1fc53d2681dd511b955562',
    'android.hardware.gatekeeper@1.0-service.software':'28e701f883909ac6ff87a5592e56edfc979ce4bab7fa3b9b4686dd998a7b72df',
}.items():
    binary=Path('bin/hw')/service
    rc=Path('etc/init')/(service+'.rc')
    assert '/vendor/'+str(binary) in (stock/rc).read_text()
    print((stock/rc).read_text())
    for rel in [binary,rc]: assert digest(stock/rel)==digest(Path("ref/vendor")/rel)
    install(stock/binary,root/binary,sha)
    install(stock/rc,root/rc)
    queue.append(root/binary)
for name in ('android.hardware.security.keymint-service','android.hardware.security.secureclock-service',
             'android.hardware.security.sharedsecret-service','android.hardware.gatekeeper@1.0-service.software'):
    rel=Path('etc/vintf/manifest')/(name+'.xml')
    assert digest(stock/rel)==digest(Path('ref/vendor')/rel)
    ET.parse(stock/rel)
    install(stock/rel,root/rel)
    print((stock/rel).read_text())
install(Path('storage/virt-storage.rc'),root/'etc/init/virt-storage.rc')
