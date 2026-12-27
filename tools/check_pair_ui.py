"""Exercise the debug profiles screen without supplying any profile or APK paths."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

scenario = sys.argv[1]
restore = scenario in ("restore", "race")
mode = "reader" if restore or scenario in ("upgrade2", "upgrade3", "upgrade4") else scenario
if scenario in ("game_save", "center"):
    mode = "launch"
button = "Применить и открыть игру" if len(sys.argv) == 3 else "Запустить тестовую сессию"
expected = {
    "catalog": "Профиль несовместим",
    "signature": "Подписи тестовых сборок не совпадают",
    "version": "Не поддерживается версия",
    "changed": "отличается от проверенной сборки",
    "launch": button,
    "reader": "Применить вариант",
    "race_result": "Профиль изменился",
    "absent_contract": "Приложение не объявило настройки",
    "invalid_contract": "Описание настроек не поддерживается",
    "absent": "Нет видимого рабочего профиля",
    "missing": "Рабочая копия ModKit недоступна",
    "stopped": "Профиль заблокирован или остановлен",
    "cancel": "Переход отменён",
}[mode]


def shell(*args):
    return subprocess.check_output(["adb", "shell", *args], text=True, timeout=30)


app = "io.github.ffenuss.modkit.guide" if len(sys.argv) == 3 else "io.github.ffenuss.modkit.test"
user = ["--user", sys.argv[2]] if len(sys.argv) == 3 else []
activity = "ProfileGame$Configured" if user else "SessionGame"
if mode == "reader":
    activity = "Reader$Configured"

def tap(label):
    for _ in range(6):
        shell("uiautomator", "dump", "/sdcard/route.xml")
        tree = ET.fromstring(shell("cat", "/sdcard/route.xml"))
        for node in tree.iter("node"):
            if node.get("text") == label or node.get("content-desc") == label:
                x, y, r, b = map(int, re.findall(r"\d+", node.attrib["bounds"]))
                shell("input", "tap", str((x + r) // 2), str((y + b) // 2))
                print("Tapped", label, flush=True)
                return
        if label in ("Другие приложения", "Пример без настроек", "Крупный", "Сохранить пример", "Проверить приложение · Reader · Читалка",
                     "Новый вариант", "Загрузить Вариант 1", "Сравнить Вариант 1",
                     "Экспорт", "Импорт", "Сохранить вариант", "Применить вариант") and any(
                n.get("package") == app for n in tree.iter("node")):
            bounds = [list(map(int, re.findall(r"\d+", n.get("bounds"))))
                      for n in tree.iter("node") if n.get("package") == app]
            x, y, r, b = max(bounds, key=lambda v: (v[2]-v[0])*(v[3]-v[1]))
            middle = str((x+r)//2)
            shell("input", "swipe", middle, str(y+int(.80*(b-y))), middle, str(y+int(.40*(b-y))), "450")
    raise SystemExit("Missing control " + label + repr([n.get("text") for n in tree.iter("node")]))


def picker(file=False):
    selected = False
    drawer = False
    for attempt in range(8):
        shell("uiautomator", "dump", "/sdcard/doc.xml")
        nodes = list(ET.fromstring(shell("cat", "/sdcard/doc.xml")).iter("node"))
        labels = [n.get("text", "") for n in nodes]
        # API 29 sometimes offers the work resolver before DocumentsUI.
        # Never switch profiles or set a default. Only select the sole local Files handler.
        if ("Complete action using" in labels and "Switch to personal profile" in labels
                and labels.count("Files") == 1 and "JUST ONCE" in labels):
            if not selected:
                tap("Files")
                selected = True
            elif any(n.get("text") == "JUST ONCE" and n.get("enabled") == "true" for n in nodes):
                tap("JUST ONCE")
            continue
        for n in nodes:
            if not n.get("package", "").endswith("documentsui"):
                continue
            label = n.get("text", "")
            if (file and label in ("ModKitReader.txt", "ModKitReader")) or (
                    not file and label.lower() == "save" and n.get("enabled") == "true"):
                x,y,r,b = map(int, re.findall(r"\d+", n.get("bounds")))
                shell("input", "tap", str((x+r)//2), str((y+b)//2))
                return
        if file and attempt >= 1 and not drawer and "Downloads" not in labels:
            for n in nodes:
                if n.get("content-desc") in ("Show roots", "Show navigation drawer"):
                    x,y,r,b = map(int, re.findall(r"\d+", n.get("bounds")))
                    shell("input", "tap", str((x+r)//2), str((y+b)//2))
                    drawer = True
                    tap("Downloads")
                    break
    raise SystemExit("Missing SAF action " + repr(labels))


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


def snapshot():
    shell("uiautomator", "dump", "/sdcard/beta.xml")
    return shell("cat", "/sdcard/beta.xml")


def capture(name, owner):
    from pathlib import Path
    if shell("getprop", "ro.kernel.qemu").strip() != "1":
        raise SystemExit("Screenshots require disposable emulator")
    tree = ET.fromstring(snapshot())
    if not any(n.get("package") == owner for n in tree.iter("node")):
        raise SystemExit("Unexpected screenshot owner")
    Path("guide-ui").mkdir(exist_ok=True)
    Path("guide-ui", name + ".png").write_bytes(subprocess.check_output(["adb", "exec-out", "screencap", "-p"]))


def reopen():
    shell("am", "force-stop", *user, app)
    shell("am", "start", "-W", *user, "-n", app + "/io.github.ffenuss.modkit.MainActivity")
    doc = snapshot()
    if "Подтвердить запуск" in doc or "Сохранить копию" in doc:
        raise SystemExit("Previous consent restored")
    tap("Проверить приложение · Reader · Читалка")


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
        if mode != "cancel":
            for _ in range(5):
                if "Рабочий профиль подтверждён" in snapshot():
                    break
            else:
                raise SystemExit("No verified work screen")
        if scenario == "game_save":
            capture("work", app)
            tap("Диагностика")
            report = snapshot()
            for field in ("ModKit 0.0.30", "API ", "ABI ·", "текущий рабочий", "Последняя ошибка · ANALYSIS"):
                if field not in report:
                    raise SystemExit("Diagnostic field missing " + field)
            if any(t in report for t in ("/data/", "/storage/", "content://", "dev.modkit.", "SHA-256")):
                raise SystemExit("Unexpected diagnostic field")
            tap("Закрыть")
            print("Checked local work diagnostics after invalid contract")
        if scenario == "center":
            tap("Мои варианты")
            def center_check(game):
                for _ in range(5):
                    shell("uiautomator", "dump", "/sdcard/center.xml")
                    doc = shell("cat", "/sdcard/center.xml")
                    if "Reader · Вариант 1 · Устарел" in doc and (
                        ("Testgame · " + game + " · Готов") in doc if game else "Testgame · " not in doc):
                        return
                raise SystemExit("Unexpected variant list " + repr(re.findall('text="([^"]+)"', doc)))
            center_check("Игра 1")
            tap("Удалить Игра 1")
            tap("Отмена")
            center_check("Игра 1")
            tap("Переименовать")
            tap("Новое имя")
            shell("input", "text", "GameCopy")
            tap("Подтвердить имя")
            center_check("GameCopy")
            tap("Удалить GameCopy")
            tap("Подтвердить удаление")
            center_check(None)
            print("Confirmed cancellation, rename, isolated removal and preserved Reader variant")
            sys.exit(0)
        if mode == "catalog":
            tap("Другие приложения")
            tap("Пример без настроек")
            tap("Технические сведения")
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
            tap("Проверить приложение · Reader · Читалка" if mode == "reader" else "Проверить приложение · Testgame · Игра")
else:
    shell("am", "start", "-W", "-n", app + "/io.github.ffenuss.modkit.MainActivity",
          "--ez", "open_profiles", "true")
if scenario == "game_save":
    tap("Сохранить пример")
if mode == "reader":
    if scenario == "upgrade3":
        require_status("Описание настроек не поддерживается")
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
            tap("Экспорт")
            picker()
            tap("Закрыть")
            for action in ("Отмена", "interrupt", "Сохранить копию"):
                tap("Импорт")
                picker(True)
                # DocumentsUI can still own the foreground after a successful file selection.
                # Observe the return without tapping the file or granting approval again.
                for _ in range(6):
                    preview = snapshot()
                    if any(n.get("package") == app and n.get("text") == "Сохранить копию"
                           for n in ET.fromstring(preview).iter("node")):
                        break
                    time.sleep(0.5)
                else:
                    raise SystemExit("SAF did not return a ModKit copy preview")
                if not all(t in preview for t in ("Имя занято", "Вариант 4", "Вариант 5", "Сепия", "30 sp")):
                    raise SystemExit("Incorrect duplicate preview " + repr(re.findall('text="([^"]+)"', preview)))
                if action == "interrupt":
                    reopen()
                    doc = snapshot()
                    if "Сохранить копию" in doc or "Применить вариант" in doc:
                        raise SystemExit("Unrequested import after restart")
                    print("Import interrupted before write")
                else:
                    tap(action)
            print("SAF copy after cancellation, original retained")
    elif restore:
        if scenario == "restore":
            tap("Загрузить Вариант 1")
            tap("Применить вариант")
            if "Подтвердить запуск" not in snapshot():
                raise SystemExit("Missing pending consent")
            reopen()
            if "Подтвердить запуск" in snapshot():
                raise SystemExit("Launch approval survived process death")
            print("Pending launch discarded after force-stop")
        tap("Загрузить Вариант 1")
    else:
        # Interrupt the selection/analysis flow immediately. Indexing may already have completed.
        reopen()
        if "Сохранить вариант" not in snapshot():
            raise SystemExit("Missing editor on retry")
        if shell("getprop", "ro.kernel.qemu").strip() != "1":
            raise SystemExit("Rotation test requires emulator")
        shell("settings", "put", "system", "accelerometer_rotation", "0")
        shell("settings", "put", "system", "user_rotation", "1")
        try:
            time.sleep(2)
            landscape = snapshot()
            if "Reader · Читалка" not in landscape or "Версия 1" not in landscape:
                raise SystemExit("Reader route lost on rotation")
            print("Reader route visible, reported rotation", ET.fromstring(landscape).get("rotation"))
        finally:
            shell("settings", "put", "system", "user_rotation", "0")
        time.sleep(2)
        tap("Сохранить вариант")
        tap("Применить вариант")
        tap("Отмена")
        if "Reader$Configured" in shell("dumpsys", "activity", "top"):
            raise SystemExit("Cancelled reader opened")
        print("Cancelled before dispatch")
        tap("Новый вариант")
        tap("Сепия")
        tap("Крупный")
        tap("Сохранить вариант")
for attempt in range(10):
    shell("uiautomator", "dump", "/sdcard/pair.xml")
    nodes = list(ET.fromstring(shell("cat", "/sdcard/pair.xml")).iter("node"))
    labels = [node.get("text", "") for node in nodes]
    match = next((node for node in nodes if expected in node.get("text", "")), None)
    if match is None:
        time.sleep(1)
        continue
    if mode == "launch" and user and "Загрузить Игра 1" not in labels and "Экспорт" not in labels:
        continue
    print(mode, match.get("text"), flush=True)
    if mode not in ("launch", "reader"):
        if mode in ("absent", "missing", "stopped") and "Открыть другой профиль" in labels:
            raise SystemExit("Unavailable switch offered")
        if mode == "absent":
            if not any("С чего начать" in t for t in labels) or any("dev.modkit." in t for t in labels):
                raise SystemExit("Unexpected first launch")
            capture("start", app)
            tap("Проверить приложение · Reader · Читалка")
            tap("Ночь")
            tap("Обычный")
            doc = snapshot()
            if "Только пример в ModKit" not in doc or any(t in doc for t in ("Применить вариант", "Сохранить вариант", "Обычный запуск")):
                raise SystemExit("Personal preview not isolated")
            capture("preview", app)
        if mode == "invalid_contract":
            capture("refusal", app)
        if button in labels:
            raise SystemExit("Incompatible pair has launch action")
        break
    x, y, right, bottom = map(int, re.findall(r"\d+", match.attrib["bounds"]))
    shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
    if mode == "launch" and user:
        tap("Подтвердить запуск")
    if mode == "reader":
        shell("uiautomator", "dump", "/sdcard/confirm.xml")
        wanted = "Вариант 1 · Ночь · 24 sp" if restore else "Вариант 2 · Сепия · 30 sp"
        if scenario == "upgrade2":
            wanted = "Вариант 3 · Ночь · 24 sp"
        if scenario == "upgrade4":
            wanted = "Вариант 5 · Сепия · 30 sp"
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
        effect = "Настройки применены · крупный текст"
        if mode == "reader":
            effect = "Ночь · 24" if restore or scenario == "upgrade2" else "Сепия · 30"
        if effect not in screen:
            raise SystemExit("Missing configured game status")
        if mode == "launch":
            def bounds(prefix):
                return list(map(int, re.findall(r"\d+", next(n.get("bounds") for n in
                    ET.fromstring(screen).iter("node") if n.get("text", "").startswith(prefix)))))
            heading, health = bounds(effect), bounds("Здоровье · 100")
            if not (0 < heading[1] < heading[3] <= health[1] < health[3]):
                raise SystemExit("Overlapping game status")
            capture("game", "dev.modkit.guide.game")
        elif scenario == "reader":
            capture("reader", "dev.modkit.guide.reader")
        print("Verified", effect)
    break
else:
    raise SystemExit("Unexpected profiles UI " + repr(labels))
