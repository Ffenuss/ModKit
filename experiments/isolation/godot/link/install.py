"""Configure a fresh official 4.4.1 Android Gradle template before export."""
from pathlib import Path
import shutil
source=Path(__file__).resolve().parent
project=Path("project")
build=project/"android/build"
assert (build/"build.gradle").is_file()
(project/"android/.build_version").write_text("4.4.1.stable\n")
(build/".gdignore").touch()
(build/"gradlew").chmod(0o755)
shutil.copyfile(source/"orbit.gd",project/"orbit.gd")
plugin=build/"src/dev/modkit/orbit/OrbitModes.java"
plugin.parent.mkdir(parents=True,exist_ok=True)
shutil.copyfile(source/plugin.name,plugin)
manifest=build/"AndroidManifest.xml"
text=manifest.read_text().replace("<application",'''<permission android:name="dev.modkit.orbitlinked.SELECT" android:protectionLevel="signature"/>
    <queries><package android:name="dev.modkit.scanpreview.control"/></queries>
    <application''',1)
for name in ["Play.java","Variant.java"]:
    shutil.copyfile(source/name,plugin.parent/name)
for name in ["Screen.java","Schema.java"]:
    shutil.copyfile(source.parents[1]/"demo"/name,plugin.parent/name)
assert text.count("</application>")==1
manifest.write_text(text.replace("</application>",'''<meta-data android:name="org.godotengine.plugin.v2.OrbitModes" android:value="dev.modkit.orbit.OrbitModes"/>
        <activity android:name="dev.modkit.orbitlinked.Play" android:exported="false" android:screenOrientation="portrait" android:configChanges="orientation|screenSize|keyboardHidden|smallestScreenSize|density|uiMode"/>
        <activity android:name="dev.modkit.orbitlinked.Variant" android:exported="true" android:permission="dev.modkit.orbitlinked.SELECT">
          <meta-data android:name="dev.modkit.slots.contract" android:value="v3;radius:int:20,36,8:28:Радиус:Радиус цели в пикселях:Правила"/>
        </activity>
    </application>'''))
preset=project/"export_presets.cfg"
preset.write_text(preset.read_text().replace("use_gradle_build=false","use_gradle_build=true").replace("dev.modkit.orbitfixture","dev.modkit.orbitlinked").replace("version/code=7","version/code=1"))
