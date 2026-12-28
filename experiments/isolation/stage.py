from pathlib import Path
import sys,re
ci=sys.argv[1:]==["--ci"]
assert ci or not sys.argv[1:]
base=Path("../slots")
out=Path("build" if ci else "demo")
out.mkdir()
for file in """Screen.java Schema.java Original.java Reader.java Variant.java
Control.java Transfer.java Editor.java Pin.java control.xml game.xml reader.xml build.sh catalog.py""".split():
    src=(base/file).read_text()
    if file=="control.xml":
        extra='<service android:name=".Sandbox" android:exported="false" android:isolatedProcess="true"/>'
        if ci:
            for n in ("Probe","Probe$Slow","Probe$Crash"):
                extra+=f'<service android:name=".{n}" android:exported="false" android:isolatedProcess="true"/>'
            extra+='<activity android:name=".Proof" android:exported="true"/>'
        src=src.replace("</application>",extra+"</application>")
    if file=="build.sh":
        src=re.sub(r'if \[\[ "\$\{SLOT_CHECKS.*?\nfi\n','',src,flags=re.S)
        src=src.replace("build control Control.java","build control Sandbox.java Index.java Packaging.java ManifestInfo.java Scan.java "+("Probe.java Proof.java " if ci else "")+"Control.java")
    (out/file).write_text(src)
for file in ["Sandbox.java","Index.java","Packaging.java","ManifestInfo.java","Scan.java","ImportApk.java"]+(["Probe.java","Proof.java"] if ci else []):
    src=Path(file).read_text()
    if ci and file=="ImportApk.java":
        src=src.replace("fd.getLength(),Sandbox.class","fd.getLength(),fd.getLength()==12345 ? Probe.Slow.class : Sandbox.class")
    (out/file).write_text(src)
(out/"Archive.java").write_text("""package dev.modkit.slots.control;
final class Archive {
    static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return s.toString();
    }
}""")
for path in out.iterdir():
    path.write_text(path.read_text().replace("dev.modkit.slots",("dev.modkit.scanlab" if ci else "dev.modkit.scanpreview")).replace("dev.modkit.scanlab.contract","dev.modkit.slots.contract").replace("dev.modkit.scanpreview.contract","dev.modkit.slots.contract"))
