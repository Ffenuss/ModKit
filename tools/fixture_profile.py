"""Export only the single-APK profile understood by the owned session game."""
import hashlib
import os
from pathlib import Path
import subprocess

root = Path("testgame/build/pair")
tools = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0"
apk = root / "original.apk"
subprocess.run([tools / "apksigner", "verify", apk], check=True)
metadata = subprocess.check_output([tools / "aapt2", "dump", "badging", apk], text=True)
pkg = "dev.modkit.fixture"
if not metadata.startswith(f"package: name='{pkg}' versionCode='1' ") or not any(
    line.startswith(f"launchable-activity: name='{pkg}.GameActivity' ")
    for line in metadata.splitlines()
):
    raise SystemExit("Unexpected fixture identity")
digest = hashlib.sha256(apk.read_bytes()).hexdigest()
(root / "profile.txt").write_text(f"v1.{pkg}.1.{digest}\n", encoding="ascii")
