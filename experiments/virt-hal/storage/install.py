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

# The SDK system imports these exact services at init time.
props=(stock/'build.prop').read_text().splitlines()
for s in props:
    if s.startswith(('ro.zygote=', 'ro.product.cpu.', 'ro.vendor.product.cpu.', 'ro.product.vendor.cpu.', 'ro.hardware.egl=')):
        print("SDK",s)
z,=[s for s in props if s.startswith('ro.zygote=')]
assert z=='ro.zygote=zygote64'
assert z in Path('ref/vendor/build.prop').read_text().splitlines()
for name in ('init.zygote64.rc','init.boringssl.zygote64.rc'):
    p=Path('ref/system/system/etc/init/hw')/name
    print(p,digest(p),p.read_text()[:340])
with (root/'build.prop').open('a') as out:
    for s in props:
        if s.startswith(('ro.zygote=', 'ro.vendor.product.cpu.abilist')): print(s,file=out)

# Reuse only these exact SDK DRM node modes. No new domain grants.
modes=[s for s in (stock/'etc/ueventd.rc').read_text().splitlines() if s.split()[:1] in (['/dev/dri/card0'],['/dev/dri/renderD128'])]
assert sorted(' '.join(s.split()) for s in modes)==['/dev/dri/card0 0660 system graphics','/dev/dri/renderD128 0666 system graphics']
(root/'etc/ueventd.rc').write_text('\n'.join(modes)+'\n')

# Select Android's system ANGLE implementation only if the actual
# AOSP EGL/GLES front-end is present. No Vulkan driver or feature claim.
for soname in ('libEGL_angle.so','libGLESv2_angle.so','libGLESv1_CM_angle.so'):
    p=Path('ref/system/system/lib64')/soname
    print('SYSTEM ANGLE',soname,digest(p))
with (root/'build.prop').open('a') as out:
    print('ro.hardware.egl=angle',file=out)

driver=root/'lib64/hw/vulkan.pastel.so'
install('swift/vulkan.pastel.so',driver,'940db638853ba3619ae937c78ba4bbe9f2165e2f861fddd1301f9344a9d84a27')
queue.append(driver)
with (root/'build.prop').open('a') as out:
    print('ro.hardware.vulkan=pastel',file=out)
    print('ro.sf.lcd_density=320',file=out)
