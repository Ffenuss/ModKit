"""Build the acceptance namespace from a fixed source list in a fresh directory."""
from pathlib import Path
dest=Path("candidate")
dest.mkdir()
files="""Screen.java Schema.java Original.java Reader.java Variant.java Checks.java
Control.java Transfer.java Editor.java ImportApk.java Archive.java Pin.java
control.xml game.xml reader.xml checks.xml build.sh catalog.py audit.py
check.py lifecycle.py coexist.py phone-ru.txt""".split()
for name in files:
    text=Path(name).read_text()
    if name!="phone-ru.txt":
        text=(text.replace("dev.modkit.slots","dev.modkit.slotdemo")
                  .replace("dev/modkit/slots","dev/modkit/slotdemo")
                  .replace("dev.modkit.slotdemo.contract","dev.modkit.slots.contract")
                  .replace("PREVIOUS_NAMESPACE","dev.modkit.slots"))
    if name in ("control.xml","game.xml","reader.xml"):
        for old,new in [("ModKit · Эксперимент","ModKit Demo"),("Testgame · Оригинал","Testgame Demo"),("Reader · Оригинал","Reader Demo")]:
            text=text.replace(old,new)
    (dest/name).write_text(text)
