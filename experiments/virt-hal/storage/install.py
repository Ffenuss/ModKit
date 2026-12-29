# Execute before the existing vendor-v1 dependency walk. Only the
# SDK's actual software security HALs. No reuse of Ranchu board policy.
stock=Path('stock')
for service,sha in {
    'android.hardware.security.keymint-service':'d8a4f10b3965b0e9db862c5b6d475831a5ca05bbfc1fc53d2681dd511b955562',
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
             'android.hardware.security.sharedsecret-service'):
    rel=Path('etc/vintf/manifest')/(name+'.xml')
    assert digest(stock/rel)==digest(Path('ref/vendor')/rel)
    ET.parse(stock/rel)
    install(stock/rel,root/rel)
    print((stock/rel).read_text())
install(Path('storage/virt-storage.rc'),root/'etc/init/virt-storage.rc')
(root/'build.prop').write_text('ro.crypto.dm_default_key.options_format.version=2\nro.product.first_api_level=35\nro.vendor.build.version.sdk=35\nro.board.api_level=202404\n')

# Standard userdebug init diagnostic for service/linker stderr.
rc=root/'etc/init/android.hardware.security.keymint-service.rc'
rc.write_text(rc.read_text().rstrip()+'\n    stdio_to_kmsg\n')
print(rc.read_text())
