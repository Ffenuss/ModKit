
# Android SDK 35's real audio provider is HIDL. Check on a disposable
# vendor tree against 202404 before attempting any packaging or runtime.
audio_xml='etc/vintf/manifest/android.hardware.audio@7.1-impl.ranchu.xml'
assert digest(stock/audio_xml)=='8f73b631a14384f44a3fccd417c9dc1addb456d390753d1ec4d4c458334d6746'
install(stock/audio_xml,root/audio_xml)
fragments=[]
for src in (stock/'etc/vintf').rglob('*.xml'):
    for hal in ET.parse(src).findall('hal'):
        if hal.findtext('name')=='android.hardware.audio.effect':
            print('EFFECT',src,ET.tostring(hal,encoding='unicode'))
            fragments.append(hal)
if fragments:
    tree=ET.parse(root/'etc/vintf/manifest.xml')
    for hal in fragments: tree.getroot().append(hal)
    tree.write(root/'etc/vintf/manifest.xml')
for xml in Path('ref/system/system/etc/vintf').glob('*matrix*202404*.xml'):
    for h in ET.parse(xml).findall('hal'):
        if h.findtext('name') in ('android.hardware.audio','android.hardware.audio.effect','android.hardware.audio.core'):
            print('FCM AUDIO',h.attrib,h.findtext('name'),[v.text for v in h.findall('version')])
