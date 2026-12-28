"""Configure a fresh official 4.4.1 Android Gradle template before export."""
from pathlib import Path
import shutil
source=Path(__file__).parent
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
text=manifest.read_text()
assert text.count("</application>")==1
manifest.write_text(text.replace("</application>",'''<meta-data android:name="org.godotengine.plugin.v2.OrbitModes" android:value="dev.modkit.orbit.OrbitModes"/>
        <meta-data android:name="dev.modkit.orbit.local" android:value="v1;radius:int:20,27,40:27;original=27;A=40;B=20"/>
    </application>'''))
preset=project/"export_presets.cfg"
preset.write_text(preset.read_text().replace("use_gradle_build=false","use_gradle_build=true").replace("dev.modkit.orbitfixture","dev.modkit.orbitlocal"))
