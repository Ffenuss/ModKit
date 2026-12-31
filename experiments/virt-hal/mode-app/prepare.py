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
        assert provider.get(a+"permission")=="android.permission.DUMP"
        assert provider.get(a+"authorities")==game+".mode"
        assert provider.get(a+"exported")=="true"
    else: assert not providers
    activities={''')
change("ui.py",'tap("Закрыть оригинал")','verify_status("O")\ntap("Закрыть оригинал")')
change("ui.py",'tap("Завершить волну")\\n'.replace('\\n','\n')+'snap("04-confirm")','verify_status("P")\ntap("Завершить волну")\nsnap("04-confirm")')
change("ui.py",'create("A","Morning")\nenable','verify_status("unknown")\ncreate("A","Morning")\nenable')
change("ui.py",'def snap(label):','''def verify_status(kind):
    import secrets
    nonce=secrets.token_hex(16)
    answer=sh("content","call","--uri","content://"+game+".mode","--method","read1","--arg",nonce)
    print("ACTUAL_MODE",answer,flush=True)
    assert re.search("V1:"+nonce+":[0-9]+:"+kind,answer)
    if kind!="unknown": assert hashlib.sha256(Path(waves).read_bytes()).hexdigest() in answer
    if kind=="P": assert "4d6f726e696e67" in answer
def snap(label):''')
