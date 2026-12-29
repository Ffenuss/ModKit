import json,runpy
from pathlib import Path
native=runpy.run_path("catalog.py")
orbit=json.loads(Path("orbit.json").read_text())
assert native["certificates"]=={orbit[2]}
rows=["new Pin("+",".join(map(json.dumps,orbit))+")"]+native["rows"]
if __import__("os").getenv("WAVES") in ("1","2","3"):
    wave=json.loads(Path("waves.json").read_text())
    assert wave[2]==orbit[2]
    rows.append("new Pin("+",".join(map(json.dumps,wave))+")")
Path("Catalog.java").write_text("""package dev.modkit.scanpreview.control;
final class Catalog {
    static Pin[] checked(Pin... entries){
        java.util.Set<String> ids=new java.util.HashSet<>();
        for(Pin p:entries)if(!ids.add(p.pkg))throw new IllegalArgumentException("Duplicate package");
        return entries;
    }
    static final Pin[] ALL=checked("""+",".join(rows)+");}")
