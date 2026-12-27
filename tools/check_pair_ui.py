"""Exercise the debug profiles screen without supplying any profile or APK paths."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

scenario = sys.argv[1]
restore = scenario in ("restore", "race")
mode = "reader" if restore or scenario in ("upgrade2", "upgrade3", "upgrade4") else scenario
button = "Запустить тестовую сессию"
expected = {
    "catalog": "Профиль несовместим",
    "signature": "Подписи тестовых сборок не совпадают",
    "version": "Не поддерживается версия",
    "changed": "отличается от проверенной сборки",
    "launch": button,
    "reader": "Применить вариант",
    "race_result": "Профиль изменился",
    "absent_contract": "Нет контракта настройки",
    "invalid_contract": "Недопустимый контракт настройки",
    "absent": "Нет видимого рабочего профиля",
    "missing": "Рабочая копия ModKit недоступна",
    "stopped": "Профиль заблокирован или остановлен",
    "cancel": "Переход отменён",
}[mode]


def shell(*args):
    return subprocess.check_output(["adb", "shell", *args], text=True, timeout=30)


app = "io.github.ffenuss.modkit.test"
user = ["--user", sys.argv[2]] if len(sys.argv) == 3 else []
activity = "ProfileGame$Configured" if user else "SessionGame"
if mode == "reader":
    activity = "Reader$Configured"

def tap(label):
    for _ in range(6):
        shell("uiautomator", "dump", "/sdcard/route.xml")
        tree = ET.fromstring(shell("cat", "/sdcard/route.xml"))
        for node in tree.iter("node"):
            if node.get("text") == label:
                x, y, r, b = map(int, re.findall(r"\d+", node.attrib["bounds"]))
                shell("input", "tap", str((x + r) // 2), str((y + b) // 2))
                print("Tapped", label, flush=True)
                return
    raise SystemExit("Missing control " + label + repr([n.get("text") for n in tree.iter("node")]))


def require_status(fragment):
    for _ in range(6):
        shell("uiautomator", "dump", "/sdcard/status.xml")
        labels = [n.get("text", "") for n in
                  ET.fromstring(shell("cat", "/sdcard/status.xml")).iter("node")]
        if any(fragment in label for label in labels):
            if "Применить вариант" in labels or any(t.startswith("Загрузить Вариант") for t in labels):
                raise SystemExit("Stale variant offered")
            print("Verified", fragment)
            return
    raise SystemExit("Missing status " + fragment + repr(labels))


if scenario == "race_result":
    tap("Подтвердить запуск")
    require_status(expected)
    sys.exit(0)


shell("am", "force-stop", *user, app)
if user:
    shell("am", "force-stop", "--user", "0", app)
    shell("am", "start", "-W", "--user", "0", "-n", app + "/io.github.ffenuss.modkit.MainActivity")
    if mode in ("catalog", "cancel", "launch", "signature", "version", "changed", "reader", "absent_contract", "invalid_contract"):
        tap("Открыть другой профиль")
        tap("Отмена" if mode == "cancel" else "Продолжить")
        if mode == "catalog":
            tap("dev.modkit.catalogsample")
            require_status(expected)
            xml = shell("cat", "/sdcard/status.xml")
            for marker in ("Версия 1", "Подпись SHA-256", "движок не определён", "Обычный запуск"):
                if marker not in xml:
                    raise SystemExit("Missing catalog field " + marker)
            if button in xml or "Сохранить вариант" in xml:
                raise SystemExit("Configuration offered for unsupported package")
            tap("Обычный запуск")
            for _ in range(20):
                if any("dev.modkit.catalogsample/" in line and "resumedactivity" in line.lower()
                       for line in shell("dumpsys", "activity", "activities").splitlines()):
                    print("Verified ordinary launcher only")
                    sys.exit(0)
                time.sleep(0.5)
            raise SystemExit("Ordinary launch failed")
        if mode != "cancel":
            tap("Проверить читалку" if mode == "reader" else "Проверить тестовую игру")
else:
    shell("am", "start", "-W", "-n", app + "/io.github.ffenuss.modkit.MainActivity",
          "--ez", "open_profiles", "true")
if mode == "reader":
    if scenario == "upgrade3":
        require_status("Недопустимый контракт настройки")
        sys.exit(0)
    if scenario in ("upgrade2", "upgrade4"):
        require_status("Устаревшие варианты: " + ("2" if scenario == "upgrade2" else "3"))
        if scenario == "upgrade2":
            tap("Сравнить Вариант 1")
            tap("Отмена")
            require_status("Устаревшие варианты: 2")
            tap("Сравнить Вариант 1")
            shell("uiautomator", "dump", "/sdcard/review.xml")
            review = shell("cat", "/sdcard/review.xml")
            if "Вариант 3" not in review or "Вариант 1" not in review or "можно сохранить" not in review:
                raise SystemExit("Missing compatibility summary")
            tap("Создать копию")
            print("Confirmed separate copy after cancellation")
        else:
            tap("Сохранить вариант")
    elif restore:
        tap("Загрузить Вариант 1")
    else:
        tap("Сохранить вариант")
        tap("Применить вариант")
        tap("Отмена")
        if "Reader$Configured" in shell("dumpsys", "activity", "top"):
            raise SystemExit("Cancelled reader opened")
        print("Cancelled before dispatch")
        tap("Новый вариант")
        tap("Сепия")
        tap("30 sp")
        tap("Сохранить вариант")
for attempt in range(10):
    shell("uiautomator", "dump", "/sdcard/pair.xml")
    nodes = list(ET.fromstring(shell("cat", "/sdcard/pair.xml")).iter("node"))
    labels = [node.get("text", "") for node in nodes]
    match = next((node for node in nodes if expected in node.get("text", "")), None)
    if match is None:
        time.sleep(1)
        continue
    print(mode, match.get("text"), flush=True)
    if mode not in ("launch", "reader"):
        if mode in ("absent", "missing", "stopped") and "Открыть другой профиль" in labels:
            raise SystemExit("Unavailable switch offered")
        if button in labels:
            raise SystemExit("Incompatible pair has launch action")
        break
    x, y, right, bottom = map(int, re.findall(r"\d+", match.attrib["bounds"]))
    shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
    if mode == "reader":
        shell("uiautomator", "dump", "/sdcard/confirm.xml")
        wanted = "Вариант 1 · Ночь · 24 sp" if restore else "Вариант 2 · Сепия · 30 sp"
        if scenario == "upgrade2":
            wanted = "Вариант 3 · Ночь · 24 sp"
        if scenario == "upgrade4":
            wanted = "Вариант 4 · Сепия · 30 sp"
        if wanted not in shell("cat", "/sdcard/confirm.xml"):
            raise SystemExit("Unexpected confirmation " + wanted)
        if scenario == "race":
            print("Pending approval before APK replacement", wanted)
            sys.exit(0)
        print("Confirmed", wanted)
        tap("Подтвердить запуск")
    for _ in range(30):
        if any(activity in line and "resumedactivity" in line.lower()
               for line in shell("dumpsys", "activity", "activities").splitlines()):
            break
        time.sleep(0.5)
    else:
        raise SystemExit("Session did not resume")
    if user:
        shell("uiautomator", "dump", "/sdcard/display.xml")
        screen = shell("cat", "/sdcard/display.xml")
        effect = "Large game status 28sp"
        if mode == "reader":
            effect = "Reader · Night · 24sp" if restore or scenario == "upgrade2" else "Reader · Sepia · 30sp"
        if effect not in screen:
            raise SystemExit("Missing configured game status")
        print("Verified", effect)
    break
else:
    raise SystemExit("Unexpected profiles UI " + repr(labels))
