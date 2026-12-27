"""Read DEX class definitions, not text matches in arbitrary APK resources."""
import re
import struct
from collections import Counter

ROOT = "Lio/github/ffenuss/modkit/"
SCREENS = ("BetaDiagnosticsKt BetaError LocalCatalogKt Facts OwnedPanelKt "
           "ReaderEditorKt ReaderTransferKt ReviewDialog Preview Route VariantCenterKt "
           "VariantRow Variants WorkEntryKt").split()
SPACE = "DisplayContract Identity ManagedProfile ProfileChoice OwnedSession ReaderFile ReaderReview Source Variant".split()


def definitions(data):
    if not data.startswith(b"dex\n"):
        raise ValueError("unexpected DEX header")

    def uint(offset):
        return struct.unpack_from("<I", data, offset)[0]

    for i in range(uint(96)):
        class_idx = uint(uint(100) + 32 * i)
        descriptor = uint(uint(68) + 4 * class_idx)
        start = uint(uint(60) + 4 * descriptor)
        while data[start] & 128:
            start += 1
        start += 1
        raw = data[start:data.index(b"\0", start)]
        yield raw.decode("ascii", errors="replace")


def check_classes(classes):
    allowed = {"MainActivity", "BuildConfig", "R", "ui/theme/ThemeKt"}
    allowed.update("space/" + name for name in SPACE)
    allowed.update("ui/screens/" + name for name in SCREENS)
    found = set()
    for desc in classes:
        if desc.startswith(("Lorg/jf/", "Lcom/android/apksig/", "Ldev/modkit/")):
            raise ValueError("excluded dependency " + desc)
        if not desc.startswith(ROOT):
            continue
        name = desc[len(ROOT):-1].split("$", 1)[0].rstrip("-")
        # Compose compiler generates lambda singletons per Kotlin file.
        if name in ("ComposableSingletons", "ui/screens/ComposableSingletons", "ui/theme/ComposableSingletons"):
            continue
        if name not in allowed:
            raise ValueError("unexpected ModKit class " + desc)
        found.add(name)
    if not {"MainActivity", "space/OwnedSession", "space/Variant", "ui/screens/WorkEntryKt"} <= found:
        raise ValueError("missing beta entry or contract")
    return sorted(found)


def signature_only(level):
    # apkanalyzer may emit PermissionInfo.PROTECTION_SIGNATURE as an integer.
    return bool(re.fullmatch(r"signature|2|0[xX]0*2", level or ""))


def verify(z, root):
    android = "{http://schemas.android.com/apk/res/android}"
    permission = "io.github.ffenuss.modkit.guide.permission.OWNED_DISPLAY"
    levels = [p.get(android+"protectionLevel") for p in root.findall("permission")
              if p.get(android+"name") == permission]
    print("OWNED_DISPLAY protectionLevel", levels)
    if len(levels) != 1 or not signature_only(levels[0]):
        raise ValueError("expected exactly one signature-only permission")
    for p in root:
        if p.tag.startswith("uses-permission") and p.get(android+"name") not in {
                permission, "io.github.ffenuss.modkit.guide.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}:
            raise ValueError("unexpected permission " + str(p.get(android+"name")))
    for component in root.find("application"):
        if component.tag in ("activity", "activity-alias", "service", "provider", "receiver"):
            name = component.get(android+"name", "")
            if not (name == "io.github.ffenuss.modkit.MainActivity" or name in {"androidx.startup.InitializationProvider", "androidx.profileinstaller.ProfileInstallReceiver"}):
                raise ValueError("unexpected component " + name)
    dex = []
    for path, count in Counter(z.namelist()).items():
        if count != 1:
            raise ValueError("duplicate archive entry")
        if path.endswith(".dex"):
            if not re.fullmatch(r"classes[0-9]*\.dex", path):
                raise ValueError("embedded DEX " + path)
            dex.append(path)
        if path.endswith(".so") and not re.fullmatch(r"lib/(arm64-v8a|armeabi-v7a|x86|x86_64)/libandroidx\.graphics\.path\.so", path):
            raise ValueError("unexpected native library " + path)
    names = check_classes(c for path in dex for c in definitions(z.read(path)))
    print("Verified beta DEX", len(dex), "files. ModKit classes:", names)
