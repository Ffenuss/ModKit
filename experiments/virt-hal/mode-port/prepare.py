"""Build a separate signed source variant, keeping the historical checkout intact."""
from pathlib import Path
import shutil
here=Path(__file__).resolve().parent
def change(p,a,b):
    path=Path(p)
    s=path.read_text()
    assert s.count(a)==1,a
    path.write_text(s.replace(a,b))
change('build.sh','python3 stage.py "$tmp"','python3 stage.py "$tmp"\npython3 "$MODE_SRC/source.py" "$tmp"')
change('build.sh','Certificate,Rules,Main','Certificate,Rules,Mode,Main')
change('audit.py','"service","provider","receiver"','"service","receiver"')
change('audit.py','    activities={','''    providers=app.findall("provider")
    if policy=="MATCH":
        provider,=providers
        assert provider.get(a+"name")=="dev.modkit.offline.Mode"
        assert provider.get(a+"permission")=="dev.modkit.waveskit.game.SELECT"
        assert provider.get(a+"authorities")==game+".mode"
        assert provider.get(a+"exported")=="true"
    else: assert not providers
    activities={''')
change('audit.py','([] if policy else [permission])','(["dev.modkit.bridge.BIND"] if policy=="MATCH" else [] if policy else [permission])')
change('build.sh','python3 audit.py "$tmp" "$cert" catalog','''python3 audit.py "$tmp" "$cert" catalog
game_pin=$(sha256sum kit/Waves-2.0.apk | cut -d' ' -f1)
sed "s/GAME_PIN/$game_pin/" "$MODE_SRC/Bridge.java" > "$tmp/Bridge.java"
compile bridge "$tmp/Bridge.java"
package_apk bridge "$MODE_SRC/bridge.xml" "$MODE_SRC/Bridge.apk"
keytool -exportcert -keystore "$ks" -storepass:env TEST_PASS -alias trial | xxd -p | tr -d '\\n' > "$MODE_SRC/public.hex"
"$BT/apksigner" verify --print-certs "$MODE_SRC/Bridge.apk"''')
