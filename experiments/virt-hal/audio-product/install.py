
# This file executes inside vendor-v1.py with install, digest, root and queue.
import subprocess
out=Path('audio-out')
for line in Path('audio-product/artifacts.sha256').read_text().splitlines():
    sha,filename=line.split()
    assert digest(Path(filename))==sha,filename
for name,rel in {
    'audio-service':'bin/hw/android.hardware.audio.service-aidl.virt',
    'effect-service':'bin/hw/android.hardware.audio.effect.service-aidl.virt',
    'libtinyalsav2.so':'lib64/libtinyalsav2.so',
    'libdownmixaidl.so':'lib64/soundfx/libdownmixaidl.so',
}.items():
    install(out/name,root/rel)
    queue.append(root/rel)
    print('AUDIO ELF',rel,digest(root/rel))
    if rel.startswith('bin/'):
        with open('bsp/sepolicy/file_contexts','a') as fc:
            print(re.escape('/vendor/'+rel),'u:object_r:hal_audio_default_exec:s0',file=fc)
rc=(out/'android.hardware.audio.service-aidl.example.rc').read_text()
assert rc.count('/apex/com.android.hardware.audio/bin/hw/')==2
rc=rc.replace('/apex/com.android.hardware.audio/bin/hw/','/vendor/bin/hw/').replace('-aidl.example','-aidl.virt')
rc=re.sub(r'^    group audio .*','    group audio media',rc,flags=re.M)
(root/'etc/init/audio-virt.rc').write_text(rc+'\n')
print(rc)
manifest=ET.parse(out/'android.hardware.audio.service-aidl.xml')
wanted={'IConfig/default','IModule/default','IFactory/default'}
seen=set()
for hal in manifest.findall('hal'):
    assert hal.attrib['format']=='aidl' and hal.findtext('version')=='2'
    for fq in hal.findall('fqname'):
        if fq.text not in wanted: hal.remove(fq)
        else: seen.add(fq.text)
    if not hal.findall("fqname"): manifest.getroot().remove(hal)
assert seen==wanted
manifest.write(root/'etc/vintf/manifest/audio-virt.xml')
print(ET.tostring(manifest.getroot(),encoding='unicode'))
for f in ['audio_policy_volumes.xml','default_volume_tables.xml']:
    install(stock/'etc'/f,root/'etc'/f)
install('audio-product/policy.xml',root/'etc/audio_policy_configuration.xml')
# PCM playback only. Device nodes still require SELinux audio_device access.
with (root/'etc/ueventd.rc').open('a') as rules:
    for leaf in ('controlC0','pcmC0D0p'):
        print('/dev/snd/'+leaf,'0660 system audio',file=rules)

fx=ET.parse(out/'audio_effects_config.xml')
base=fx.getroot()
for group in list(base):
    local=group.tag.split('}')[-1]
    if local not in ['libraries','effects']:
        base.remove(group)
        continue
    for node in list(group):
        if node.get('name')!='downmix': group.remove(node)
    assert len(group)==1
assert len(base)==2
fx.write(root/'etc/audio_effects_config.xml')
print(ET.tostring(base,encoding='unicode'))

# Poll only the service names in this disposable guest. No inbound channel.
rcfile=root/'etc/init/virt-storage.rc'
original=rcfile.read_text()
assert original.count('exec /system/bin/logcat ')==1
probe='(while true; do sleep 30; service check media.audio_policy; service check media.audio_flinger; service check package; service check activity; echo GUEST_BOOT; getprop sys.boot_completed; done) </dev/null & '
rcfile.write_text(original.replace('exec /system/bin/logcat ',probe+'exec /system/bin/logcat '))
