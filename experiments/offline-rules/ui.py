# SPDX-License-Identifier: MIT
from pathlib import Path
from subprocess import check_output
from xml.etree import ElementTree as ET
import hashlib, re, time

pkg = 'dev.modkit.offline.exercise'
apk = Path(__file__).with_name('probe.apk')

def adb(*args):
    return check_output(['adb', *map(str,args)], timeout=45).decode().strip()

def shell(*args):
    return adb('shell',*args)

def start():
    shell('am','start','-W','-n',pkg+'/dev.modkit.offline.Main')
    find('Оригинал')

def find(text):
    for _ in range(5):
        shell('uiautomator','dump','/sdcard/ui.xml')
        nodes = list(ET.fromstring(adb('exec-out','cat','/sdcard/ui.xml')).iter('node'))
        for node in nodes:
            if text in (node.get('text').casefold(),node.get('class')) or node.get('text').casefold()==text.casefold():
                return node
        time.sleep(.3)
    raise AssertionError((text,[n.get('text') for n in nodes]))

def tap(text):
    x,y,r,b = map(int,re.findall(r'\d+',find(text).get('bounds')))
    shell('input','tap',(x+r)//2,(y+b)//2)
    time.sleep(.3)

def state(w,h):
    print(find(f'Волна {w} · здоровье {h}').get('text'),flush=True)

def new(name):
    tap('Создать профиль')
    tap('android.widget.EditText')
    shell('input','text',name)
    if 'mInputShown=true' in shell('dumpsys','input_method'):
        shell('input','keyevent','BACK')

def play(name):
    tap(name)
    tap('Играть')

def verify():
    path=shell('pm','path',pkg).split('package:')[1]
    actual=shell('sha256sum',path).split()[0]
    assert actual==hashlib.sha256(apk.read_bytes()).hexdigest()
    print('APK',actual,flush=True)

adb('install',apk)
verify()
start()
tap('Оригинал')
tap('Удар')
tap('Удар')
state(1,10)
tap('К профилям')
new('A')
tap('Усилить ручной удар')
tap('android.widget.SeekBar')
find('Урон 150%')
tap('Автобой')
tap('Сохранить')
find('Выберите усиление или автобой')
tap('Автобой')
tap('Сохранить')
tap('A')
tap('Отмена')
play('A')
state(1,30)
tap('Удар')
state(1,15)
tap('Удар')
state(2,30)
tap('Завершить волну')
tap('Отмена')
state(2,30)
tap('Завершить волну')
tap('Перейти')
state(3,30)
tap('Завершить волну')
find('Перейти')
shell('am','force-stop',pkg)
start()
play('A')
state(3,30)
tap('К профилям')
new('A')
tap('Сохранить')
find('Название занято')
tap('Назад')
new('B')
tap('Автобой')
tap('Сохранить')
play('B')
for w,h in [(1,20),(1,10),(2,30)]:
    tap('Пропустить ход')
    state(w,h)
shell('am','force-stop',pkg)
start()
for name,w,h in [('B',2,30),('A',3,30),('Оригинал',1,10)]:
    if name=='Оригинал':
        tap(name)
    else:
        play(name)
    state(w,h)
    tap('К профилям')
verify()
print('Cold restart B=2/30 A=3/30 base=1/10; pending action discarded')
