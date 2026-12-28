# Runs only on the disposable emulator, from test.py after CI harness setup.
import hashlib
fixture="dev.modkit.orbitfixture"
def inventory():
    return shell("pm","list","packages",fixture)
assert not inventory()
digest=hashlib.sha256(Path("orbit.apk").read_bytes()).hexdigest()
adb("push","orbit.apk","/sdcard/Download/orbit.apk")
assert shell("sha256sum","/sdcard/Download/orbit.apk").split()[0]==digest
shell("am","start","-W","-n",pkg+"/.Control")
tap("Проверить APK")
assert "documentsui" in find("orbit.apk").get("package","").lower()
tap("orbit.apk")
find("Запуск недоступен. Подпись не проверена.")
find("Заявлено в манифесте: "+fixture+" · 1.2.3 (7)")
xml=shell("cat","/data/local/tmp/iso.xml")
assert "Создать A" not in xml and "Разрешено приложением" not in xml
assert "Godot (libgodot_android и project.binary)" in xml,xml[:3500]
assert not inventory()
assert shell("sha256sum","/sdcard/Download/orbit.apk").split()[0]==digest
print("GODOT_SAF_OK",digest,"Godot packaging, report only, never installed",flush=True)

# Preserve the scanned bytes outside Downloads, leaving the other picker tests unchanged.
shell("mkdir","-p","/sdcard/OrbitVerified")
shell("mv","/sdcard/Download/orbit.apk","/sdcard/OrbitVerified/orbit.apk")
assert shell("sha256sum","/sdcard/OrbitVerified/orbit.apk").split()[0]==digest
