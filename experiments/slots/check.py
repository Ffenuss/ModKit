import hashlib
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

game = "dev.modkit.slots.game"
control = "dev.modkit.slots.control"


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True).strip()


def shell(*args):
    return adb("shell", *args)


def find(text):
    last = []
    for _ in range(7):
        shell("uiautomator", "dump", "/data/local/tmp/slots.xml")
        nodes = ET.fromstring(shell("cat", "/data/local/tmp/slots.xml")).iter("node")
        last = []
        for node in nodes:
            value = node.get("text", "")
            last.append(value)
            if value.casefold() == text.casefold():
                return node
        time.sleep(.3)
    raise AssertionError((text, last))


def tap(text):
    x, y, r, b = map(int, re.findall(r"\d+", find(text).get("bounds")))
    shell("input", "tap", str((x+r)//2), str((y+b)//2))
    time.sleep(.35)


def cold(pkg):
    for target in (game, control):
        shell("am", "force-stop", target)
        assert not shell("pidof", target, "||", "true")
    activity = ".Original" if pkg == game else ".Control"
    shell("am", "start", "-W", "-n", pkg+"/"+activity)


def identity():
    path = shell("pm", "path", game).split("package:")[1]
    digest = shell("sha256sum", path).split()[0]
    assert digest == hashlib.sha256(Path("game.apk").read_bytes()).hexdigest()
    return digest, shell("pm", "list", "packages", "-U", game)


def count(name, value, steps=0):
    find(name)
    find("Счётчик "+str(value))
    for _ in range(steps):
        tap("Добавить один")
        value += 1
        find("Счётчик "+str(value))
    print(name, value, shell("pidof", game), flush=True)


def variant(key, value, steps=0):
    cold(control)
    tap("Выбрать "+titles[key])
    tap("Запустить")
    count("Вариант "+key+" v1", value, steps)


for name in ("game", "control"):
    assert "Success" in adb("install", "-R", name+".apk")
assert shell("am", "get-current-user") == "0"
baseline = identity()
print("before", baseline, flush=True)
cold(game)
count("Оригинал", 0, 3)
cold(control)
titles = {"A": "A v1 · Крупный", "B": "B v1 · Обычный"}
for title in titles.values():
    tap("Создать "+title)
tap("Выбрать "+titles["A"])
tap("Отмена")
find("Выбрать "+titles["B"])
assert not shell("pidof", game, "||", "true")
denied = subprocess.run(["adb","shell","am","start","-W","-n",game+"/.Variant",
                         "-a",game+".v1.A","--es","sha256",baseline[0]],
                        text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
assert "Permission Denial" in denied.stdout and game+".SELECT" in denied.stdout, denied.stdout
assert not shell("pidof", game, "||", "true")
print("Cancel and external caller denied", flush=True)
variant("A", 0, 1)
variant("B", 0, 2)
variant("A", 1)
variant("B", 2)
cold(game)
count("Оригинал", 3)
assert identity() == baseline
print("after", baseline)
