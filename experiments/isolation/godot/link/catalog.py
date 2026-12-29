import hashlib,os,subprocess,re,xml.etree.ElementTree as ET
from pathlib import Path
sdk=Path(os.environ["ANDROID_HOME"])
apk=Path("../build/orbit.apk")
a="{http://schemas.android.com/apk/res/android}"
root=ET.fromstring(subprocess.check_output([sdk/"cmdline-tools/latest/bin/apkanalyzer","manifest","print",apk]))
pkg="dev.modkit.orbitlinked"
assert root.get("package")==pkg and root.get(a+"versionCode")=="1"
activity,=[x for x in root.findall("application/activity") if x.get(a+"name")==pkg+".Variant"]
assert activity.get(a+"permission")==pkg+".SELECT"
spec=activity.find("meta-data").get(a+"value")
assert spec=="v3;radius:int:20,36,8:28:Радиус:Радиус цели в пикселях:Правила"
cert,=re.findall(r"Signer #1 certificate SHA-256 digest: ([a-f0-9]{64})",subprocess.check_output([sdk/"build-tools/36.0.0/apksigner","verify","--print-certs",apk],text=True))
sha=lambda x:hashlib.sha256(x).hexdigest()
import json
Path("orbit.json").write_text(json.dumps([pkg,"Orbit Tap",cert,sha(spec.encode()),sha(apk.read_bytes()),None]))
p=Path("control.xml")
p.write_text(p.read_text().replace("<queries>",f'<uses-permission android:name="{pkg}.SELECT"/><queries><package android:name="{pkg}"/>'))
s=Path("build.sh").read_text()
s=s[:s.index("export SLOTS_PASS")]+s[s.index("build() {"):]
s=s.replace('python3 catalog.py "$out/Catalog.java"','python3 ../godot/link/merge.py Catalog.java')
Path("manager.sh").write_text(s.replace("$out/test.jks","$GODOT_ANDROID_KEYSTORE_DEBUG_PATH").replace("env:SLOTS_PASS","env:GODOT_ANDROID_KEYSTORE_DEBUG_PASSWORD").replace("$out/Catalog.java","Catalog.java"))

if os.getenv("WAVES") in ("1","2","3"):
    wave=Path("../build/waves.apk")
    root=ET.fromstring(subprocess.check_output([sdk/"cmdline-tools/latest/bin/apkanalyzer","manifest","print",wave]))
    pkg="dev.modkit.offline.exercise"
    assert root.get("package")==pkg and root.get(a+"versionCode")=="1"
    activity,=[x for x in root.findall("application/activity") if x.get(a+"name") in [pkg+".Variant",".Variant"]]
    assert activity.get(a+"permission")==pkg+".SELECT"
    spec=activity.find("meta-data").get(a+"value")
    assert spec==("offline/2;damage:int:100:200:10:100:percent:enabled;autoFight:bool:false;conflict:autoFight+damage.enabled;waveClear:confirm:session:once;incoming:percent:50,150,50:100:Входящий урон:Урон от башни:Арена;rate:percent:50,200,50:100:Скорость атаки:Частота выстрелов:Арена;move:percent:50,200,50:100:Передвижение:Скорость бега:Арена;cool:percent:50,150,50:100:Восстановление:Время до нового импульса:Арена;speed:percent:50,200,50:100:Темп:Скорость всей симуляции:Арена" if os.getenv("WAVES")!="1" else "offline/1;damage:int:100:200:10:100:percent:enabled;autoFight:bool:false;conflict:autoFight+damage.enabled;waveClear:confirm:session:once")
    signer,=re.findall(r"Signer #\d+ certificate SHA-256 digest: ([a-f0-9]{64})",subprocess.check_output([sdk/"build-tools/36.0.0/apksigner","verify","--print-certs",wave],text=True))
    assert signer==cert
    row=[pkg,"Волны",signer,sha(spec.encode()),sha(wave.read_bytes()),None]
    if os.getenv("WAVES")=="3":
        update=Path("../build/match.apk")
        xml=ET.fromstring(subprocess.check_output([sdk/"cmdline-tools/latest/bin/apkanalyzer","manifest","print",update]))
        assert xml.get("package")==pkg and xml.get(a+"versionCode")=="2"
        endpoint,=[x for x in xml.findall("application/activity") if x.get(a+"name") in [pkg+".Variant",".Variant"]]
        assert endpoint.get(a+"permission")==pkg+".SELECT"
        policy=endpoint.find("meta-data").get(a+"value")
        assert policy=="offline/3;damage:int:100:200:10:100:percent:enabled;autoFight:bool:false;conflict:autoFight+damage.enabled;waveClear:confirm:session:once;incoming:percent:50,150,50:100:Входящий урон:Урон от башни:Арена;rate:percent:50,200,50:100:Скорость атаки:Частота выстрелов:Арена;move:percent:50,200,50:100:Передвижение:Скорость бега:Арена;cool:percent:50,150,50:100:Восстановление:Время до нового импульса:Арена;speed:percent:50,200,50:100:Темп:Скорость всей симуляции:Арена;hit:enum:Обычный,Парный:Обычный:Попадание:Парный удваивает второй удар:Матч;safe:bool:false,true:false:Неуязвимость:Тренировка без потери щита:Матч;points:percent:100,200,100:100:Очки:Только до конца боя:Матч;xp:percent:100,200,100:100:Опыт:Открывает карты в бою:Матч;magnet:bool:false,true:false:Магнит:Собирает кристаллы рядом:Матч;pair:bool:false,true:false:Две карты:Можно совместить ствол и броню:Матч;pause:bool:false,true:false:Пауза дрона:Только остановка движения:Матч"
        key,=re.findall(r"Signer #\d+ certificate SHA-256 digest: ([a-f0-9]{64})",subprocess.check_output([sdk/"build-tools/36.0.0/apksigner","verify","--print-certs",update],text=True))
        assert key==signer
        row[5]=sha(update.read_bytes())
        row.append(sha(policy.encode()))
    Path("waves.json").write_text(json.dumps(row))
    p.write_text(p.read_text().replace("<queries>",f'<uses-permission android:name="{pkg}.SELECT"/><queries><package android:name="{pkg}"/>'))
