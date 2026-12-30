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
install(Path('mesa-bsp/art.rc'),root/'etc/init/virt-storage.rc')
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


# Fingerprint and install only the Mesa libraries in this separate image.
for rel,sha in {"egl/libEGL_mesa.so":"d82a6420b72fdf34d58cc607ea853822a7fe0831c0c11bced5ad62d3d26d415a","egl/libGLESv1_CM_mesa.so":"937c618dac485d6bd72c02e10c233009793f08cdf7d7de6ec8a80a4b8a4620b6","egl/libGLESv2_mesa.so":"cecb6c76bc51c62083e83f1bc470cbfb3e67dcfdb04bddfc923a732aa395bcdc","dri/kms_swrast_dri.so":"610f8b813d54082638202948b54667ac4731213aeae8c31ede9d918ea611e15e","libglapi.so":"39fa624385a4325f295acc4b065aad2e2c3c7bfb901092107ca03fb3a7097aba"}.items():
    dst=root/'lib64'/rel
    install(Path('softpipe/package')/rel,dst,sha)
    queue.append(dst)
    with open('bsp/sepolicy/file_contexts','a') as fc:
        print(re.escape('/vendor/lib64/'+rel),'u:object_r:same_process_hal_file:s0',file=fc)
with (root/'build.prop').open('a') as out:
    print('ro.hardware.egl=mesa',file=out)
    print('ro.sf.lcd_density=320',file=out)

    # Dedicated interpreter + existing AOT artifacts, no guest ART JIT.
    print('dalvik.vm.usejit=false',file=out)
    print('dalvik.vm.usejitprofiles=false',file=out)

# Only accept an SDK AIDL service and its own unmodified init and VINTF fragments.
health,=[p for p in (stock/'bin/hw').glob('android.hardware.health-service*') if p.is_file()]
health_rc,=[p for p in (stock/'etc/init').glob('*health*.rc') if '/vendor/bin/hw/'+health.name in p.read_text()]
health_xml,=[p for p in (stock/'etc/vintf/manifest').glob('*health*.xml') if 'IHealth/default' in p.read_text()]
assert ET.parse(health_xml).findtext(".//hal/name")=='android.hardware.health'
for src in [health,health_rc,health_xml]:
    rel=src.relative_to(stock)
    assert digest(src)==digest(Path('ref/vendor')/rel)
    print('Health',rel,digest(src))
    install(src,root/rel)
queue.append(root/health.relative_to(stock))
print(health_rc.read_text(),health_xml.read_text())
