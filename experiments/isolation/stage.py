from pathlib import Path
base=Path("../slots")
out=Path("build")
out.mkdir()
for file in """Screen.java Schema.java Original.java Reader.java Variant.java
Control.java Transfer.java Editor.java Pin.java control.xml game.xml reader.xml build.sh catalog.py""".split():
    src=(base/file).read_text()
    if file=="control.xml":
        src=src.replace("</application>",'''<service android:name=".Sandbox" android:exported="false" android:isolatedProcess="true"/>
    <service android:name=".Probe" android:exported="false" android:isolatedProcess="true"/>
    <service android:name=".Probe$Slow" android:exported="false" android:isolatedProcess="true"/>
    <activity android:name=".Proof" android:exported="true"/>
  </application>''')
    if file=="build.sh":
        src=src.replace("build control Control.java","build control Sandbox.java Index.java Scan.java Probe.java Proof.java Control.java")
    (out/file).write_text(src)
for file in ("Sandbox.java","Index.java","Scan.java","Probe.java","Proof.java","ImportApk.java"):
    (out/file).write_text(Path(file).read_text())
(out/"Archive.java").write_text("""package dev.modkit.slots.control;
final class Archive {
    static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return s.toString();
    }
}""")
for path in out.iterdir():
    path.write_text(path.read_text().replace("dev.modkit.slots","dev.modkit.scanlab").replace("dev.modkit.scanlab.contract","dev.modkit.slots.contract"))
