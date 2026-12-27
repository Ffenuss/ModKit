"""Exercise the debug profiles screen without supplying any profile or APK paths."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

mode = sys.argv[1]
button = "Запустить тестовую сессию"
expected = {
    "signature": "Подписи тестовых сборок не совпадают",
    "version": "Не поддерживается версия",
    "changed": "отличается от проверенной сборки",
    "launch": button,
}[mode]


def shell(*args):
    return subprocess.check_output(["adb", "shell", *args], text=True, timeout=30)


app = "io.github.ffenuss.modkit.test"
shell("am", "force-stop", app)
shell("am", "start", "-W", "-n", app + "/io.github.ffenuss.modkit.MainActivity",
      "--ez", "open_profiles", "true")
for attempt in range(10):
    shell("uiautomator", "dump", "/sdcard/pair.xml")
    nodes = list(ET.fromstring(shell("cat", "/sdcard/pair.xml")).iter("node"))
    labels = [node.get("text", "") for node in nodes]
    match = next((node for node in nodes if expected in node.get("text", "")), None)
    if match is None:
        time.sleep(1)
        continue
    print(mode, match.get("text"), flush=True)
    if mode != "launch":
        if button in labels:
            raise SystemExit("Incompatible pair has launch action")
        break
    x, y, right, bottom = map(int, re.findall(r"\d+", match.attrib["bounds"]))
    shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
    for _ in range(30):
        if any("SessionGame" in line and "resumedactivity" in line.lower()
               for line in shell("dumpsys", "activity", "activities").splitlines()):
            break
        time.sleep(0.5)
    else:
        raise SystemExit("Session did not resume")
    break
else:
    raise SystemExit("Unexpected profiles UI " + repr(labels))
