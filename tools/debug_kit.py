"""Stage only the three verified APKs from one emulator job."""
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import zipfile
import xml.etree.ElementTree as ET

bt = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0"
source = Path("testgame/build/pair")
kit = Path("debug-kit")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def inspect(apk, package, version):
    def run(*args):
        return subprocess.check_output([bt / args[0], *args[1:], apk], text=True)

    badging = run("aapt2", "dump", "badging")
    info = badging.splitlines()[0]
    require(info.startswith(f"package: name='{package}' versionCode='{version}'"), info)
    certs = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([\da-fA-F]{64})$",
                       run("apksigner", "verify", "--print-certs"), re.M)
    require(len(certs) == 1, "expected one signer")
    analyzer = Path(os.environ["ANDROID_HOME"]) / "cmdline-tools/latest/bin/apkanalyzer"
    manifest = subprocess.check_output([analyzer, "manifest", "print", apk], text=True)
    root = ET.fromstring(manifest)
    android = "{http://schemas.android.com/apk/res/android}"
    sdk = root.find("uses-sdk")
    require(sdk is not None and sdk.get(android + "minSdkVersion") == "26" and
            sdk.get(android + "targetSdkVersion") == "36", "unexpected SDK range " + package)
    require(root.find("application").get(android + "debuggable") == "true", "expected debug build")
    run("zipalign", "-c", "-P", "16", "4")
    for forbidden in ("QUERY_ALL_PACKAGES", "REQUEST_INSTALL_PACKAGES", "REQUEST_DELETE_PACKAGES",
                      "NativeMetricAccessibilityService", "SpaceReadOnlyMenuProvider", "RepackedInstallStatusReceiver"):
        require(forbidden not in manifest, "forbidden beta manifest entry " + forbidden)
    with zipfile.ZipFile(apk) as z:
        if package == "io.github.ffenuss.modkit.guide":
            from beta_boundary import verify
            verify(z, root)
        for path in z.namelist():
            require("modkit-runtime-probe" not in path and
                    not path.lower().endswith((".jks", ".keystore", ".p12", ".pem", ".key", ".apk", ".env")),
                    "unexpected beta payload")
        print(package, "min=26 target=36 debug cert", certs[0])
        libs = [p for p in z.namelist() if p.startswith("lib/") and p.endswith(".so")]
        require(all("lib/arm64-v8a/" + p.split("/")[-1] in libs for p in libs),
                "missing ARM64 library")
        for path in libs:
            abi = path.split("/")[1]
            expected = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40), "x86": (1, 3), "x86_64": (2, 62)}
            with z.open(path) as stream:
                h = stream.read(20)
            require(h[:4] == b"\x7fELF" and h[5] == 1 and (h[4], int.from_bytes(h[18:20], "little")) == expected[abi],
                    "ELF ABI mismatch")
        print(package, "native libraries", sorted(libs))
    return certs[0], hashlib.sha256(apk.read_bytes()).hexdigest()


def main():
    kit.mkdir()
    rows = []
    packages = [("host", "io.github.ffenuss.modkit.guide", 30),
                ("single", "dev.modkit.guide.game", 1), ("reader", "dev.modkit.guide.reader", 1)]
    for name, package, version in packages:
        apk = kit / (name + ".apk")
        shutil.copyfile(source / apk.name, apk)
        cert, digest = inspect(apk, package, version)
        rows.append((cert, digest, apk.name, package, version))
    require(len({r[0] for r in rows}) == 1, "mixed signatures")
    with zipfile.ZipFile(kit / "host.apk") as z:
        pins = z.read("assets/owned-work.sha256").decode().splitlines()
    require(pins[:2] == [r[1] for r in rows[1:]], "fixture identity mismatch")
    shutil.copyfile("docs/product-checkpoint.md", kit / "README.md")
    manifest = f"commit {os.environ['GITHUB_SHA']} run {os.environ['GITHUB_RUN_ID']}\n"
    manifest += f"certificate SHA256 {cert}\n"
    manifest += "".join(f"{file} {pkg} versionCode {v}\n" for _, _, file, pkg, v in rows)
    (kit / "versions.txt").write_text(manifest)
    sums = "".join(f"{h}  {file}\n" for _, h, file, _, _ in rows)
    (kit / "SHA256SUMS").write_text(sums)
    subprocess.run(["sha256sum", "-c", "SHA256SUMS"], cwd=kit, check=True)
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as out:
        out.write("### Debug kit for ARM64 evaluation\n\n~~~\n" + manifest + sums + "~~~\n")


if __name__ == "__main__":
    main()
