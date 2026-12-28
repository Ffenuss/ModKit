# Executed in the UI harness after both apps have two saved records.
def quiet():
    for pkg in (game,reader):
        assert not shell("pidof",pkg,"||","true"),pkg


def library():
    cold(control)
    tap("Мои профили")
    find("Импорт настроек")


def enter(value):
    tap("android.widget.EditText")
    shell("input","keyevent","123")
    shell("input","text",value)
    if "mInputShown=true" in shell("dumpsys","input_method"):
        shell("input","keyevent","4")
        time.sleep(.6)


def import_file(filename):
    tap("Импорт настроек")
    assert "documentsui" in find(filename).get("package","").lower()
    tap(filename)


def remove_record(title):
    tap(title)
    tap("Удалить профиль")
    tap("Удалить")
    find("Профиль удалён")


def exchange(app):
    library()
    source=app+" A · Morning"
    filename="ModKit-"+app+"-A.txt"
    tap(source)
    tap("Экспорт настроек")
    assert "documentsui" in find("Save").get("package","").lower()
    tap("Save")
    find("Настройки экспортированы")
    quiet()
    import_file(filename)
    find("Импорт · "+app+" C")
    tap("Отмена")
    quiet()
    import_file(filename)
    find("Импорт · "+app+" C")
    shot("review-"+app)
    tap("К сохранению")
    enter("Imported")
    tap("Сохранить")
    title=app+" C · Imported"
    find(title)
    quiet()
    # A cold restart must not replay the previous approval.
    library()
    find(title)
    tap(title)
    tap("Удалить профиль")
    tap("Отмена")
    find(title)
    quiet()
    remove_record(title)
    find(source)
    find(app+" B · Evening")
    print("SAF round trip, cancel and deletion",app,flush=True)


library()
shot("library")
tap("Testgame A · Morning")
tap("Копировать")
enter("Evening")
tap("Сохранить")
find("Имя варианта C")
tap("Отмена")
tap("Testgame A · Morning")
tap("Копировать")
enter("Copy")
tap("Сохранить")
tap("Testgame C · Copy")
tap("Изменить имя и настройки")
tap("Светлая")
enter("Two")
find("CopyTwo")
tap("Сохранить")
find("Testgame C · CopyTwo")
quiet()
library()
tap("Testgame C · CopyTwo")
tap("Изменить имя и настройки")
assert find("Светлая").get("checked")=="true"
tap("Отмена")
remove_record("Testgame C · CopyTwo")
find("Testgame A · Morning")
find("Reader A · Morning")
print("Copy, duplicate name, edit, rename and isolated delete passed",flush=True)
exchange("Testgame")
exchange("Reader")
library()
import_file("ModKit-Reader-A.txt")
find("Импорт · Reader C")
library()
quiet()
find("Reader A · Morning")
assert "Reader C" not in shell("cat","/data/local/tmp/slots.xml")
# Mutate a local test export, keeping a valid checksum for the foreign identity.
payload=subprocess.check_output(["adb","exec-out","cat","/sdcard/Download/ModKit-Reader-A.txt"])
fields=payload.decode().splitlines()
assert len(fields)==9 and fields[1]==reader and fields[6]=="Morning"
fields[1]="dev.invalid.unregistered"
body=("\n".join(fields[:8])+"\n").encode()
for raw,reason in [(body+hashlib.sha256(body).hexdigest().encode()+b"\n","Приложения нет в каталоге"),
                   (b"invalid","Повреждённый или несовместимый файл")]:
    Path("bad.txt").write_bytes(raw)
    adb("push","bad.txt","/sdcard/Download/bad.txt")
    import_file("bad.txt")
    find(reason)
    quiet()
print("Foreign file, corrupt file and interrupted preview rejected",flush=True)
read_slot("A",3)
read_slot("B",2)
variant("A",7,wins=1,misses=1)
variant("B",2,misses=1)
cold(game)
count("Оригинал",3)
cold(reader)
find("Страница 4 из 6")
verify_pair()
