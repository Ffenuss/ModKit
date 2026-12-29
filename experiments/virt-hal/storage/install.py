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

# Keep the actual source SDK vendor patch property. No synthetic date,
# hardware attestation claim or change to the independent AVB rollback floor.
import datetime
def patchline(p):
    line,=[s for s in p.read_text().splitlines() if s.startswith('ro.vendor.build.security_patch=')]
    datetime.date.fromisoformat(line.split('=',1)[1])
    return line
patch=patchline(stock/'build.prop')
assert patch==patchline(Path('ref/vendor/build.prop'))
print('SDK vendor input',patch)
with (root/'build.prop').open('a') as out:
    print(patch,file=out)
