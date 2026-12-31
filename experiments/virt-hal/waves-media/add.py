with (root/'build.prop').open('a') as out:
    print('dalvik.vm.dex2oat64.enabled=true',file=out)
    # Stop requesting continuous boot animation frames on the single TCG CPU.
    print('debug.sf.nobootanimation=1',file=out)
    for opt in ['heapstartsize=8m','heapminfree=2m','heapmaxfree=8m','heaptargetutilization=0.75','heapgrowthlimit=128m','heapsize=256m']:
        print('dalvik.vm.'+opt,file=out)
    # Android 15 Build.HW_TIMEOUT_MULTIPLIER for slow emulated hardware.
    print('ro.hw_timeout_multiplier=5',file=out)
    # Android low-memory product configuration on a 1536 MiB, single-CPU virt board.
    print('ro.config.low_ram=true',file=out)
# Enable the actual framework AppWidgetService for SystemUI PeopleSpace.
features=root/'etc/permissions'
features.mkdir(parents=True,exist_ok=True)
(features/'virt-widgets.xml').write_text('<permissions><feature name="android.software.app_widgets"/></permissions>')

# Only the persistent transport disk (remains public unless reformatted by the user) on PCI slot 8.
fstab=Path('bsp/fstab.virt')
assert fstab.is_file(),list(root.glob('**/fstab*'))
with fstab.open('a') as f:
    print('\n/devices/platform/4010000000.pcie/pci0000:00/0000:00:08.0/* auto auto defaults voldmanaged=waves:auto,encryptable=userdata',file=f)
for apk in ['Frame','Manager','Waves']:
    assert not (root/'app'/apk).exists()
