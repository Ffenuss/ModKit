"""Generate the AOSP-only harness in a disposable CI checkout."""
from pathlib import Path
import os

assert os.environ.get("GITHUB_ACTIONS") == "true"
base = Path("experiments/qemu")


def change(source, old, new):
    if source.count(old) != 1:
        raise ValueError(old)
    return source.replace(old, new)


java = base / "Probe.java"
s = java.read_text()
start = s.index("            File image = File.createTempFile", s.index("void runProbe()"))
s = s[:start] + s[s.index("            androidBoot();", start):]
s = change(s, "Process vm = new ProcessBuilder(exe,", "ProcessBuilder host = new ProcessBuilder(exe,")
s = change(s, ".directory(dir).redirectErrorStream(true).start();", '''.directory(dir).redirectErrorStream(true);
        host.environment().put("LD_LIBRARY_PATH", getApplicationInfo().nativeLibraryDir);
        Process vm = host.start();''')
s = change(s, "virtio-gpu-pci,addr=0x4", "virtio-gpu-rutabaga-pci,x-gfxstream-gles=on,wsi=surfaceless,hostmem=64M,addr=0x4")
s = change(s, "androidboot.qemu=1 ", "androidboot.qemu=1 androidboot.hardware.gltransport=virtio-gpu-asg androidboot.qemu.gltransport.name=virtio-gpu-asg androidboot.hardware.gralloc=minigbm androidboot.qemu.lcd_density=320 ")
s = change(s, "renderengine|gpu|", "minigbm|gbm|mapper|renderengine|cap set|capset|rutabaga|gpu|")
s = change(s, "abort message|surfaceflinger", "minigbm|gbm|mapper|allocator|virtgpu|hostconnection|addressspace|abort message|surfaceflinger")
java.write_text(s)

package = base / "package.sh"
s = change(package.read_text(), "zip -q unsigned.apk classes.dex lib/x86_64/libqemu.so",
           """cp ../rutabaga/libs/*.so lib/x86_64/
sha256sum lib/x86_64/*.so
zip -q unsigned.apk classes.dex lib/x86_64/*.so""")
package.write_text(s)
