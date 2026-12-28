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


def seek(label):
    # Use actual visible bounds, including system bars and rotation. A partially
    # clipped button may have an empty accessibility label on Android 15.
    w,h=shot("slot-viewport")
    for attempt in range(5):
        shell("uiautomator","dump","/data/local/tmp/slots.xml")
        root=ET.fromstring(shell("cat","/data/local/tmp/slots.xml"))
        for n in root.iter("node"):
            if n.get("text","").casefold()!=label.casefold() or n.get("package")!=control:
                continue
            x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
            if b-y>h*.018 and b<h*.98:
                shell("input","tap",str((x+r)//2),str((y+b)//2))
                time.sleep(.45)
                return
        print("Scrolling for",label,w,h,attempt,flush=True)
        shell("input","swipe",str(w//2),str(int(.69*h)),str(w//2),str(int(.28*h)),"340")
        time.sleep(.8)
    shot("failed-scroll")
    tap(label)


def play(app,key,value,steps=0,upgrade=False):
    cold(control)
    if app=="Reader": tap("Открыть Reader")
    tap("К вариантам C и D")
    if upgrade:
        seek("Обновить "+key)
        tap("Подтвердить обновление")
        quiet()
        cold(control)
        if app=="Reader": tap("Открыть Reader")
        tap("К вариантам C и D")
    name="ThirdTwo" if key=="C" else "Fourth"
    seek("Запустить "+key+" · "+name)
    if app=="Reader":
        find("Reader "+key+" · "+name)
        find(f"Страница {value} из 6")
        for _ in range(steps):
            tap("Дальше")
            value+=2
            find(f"Страница {value} из 6")
    else:
        find("Вариант "+key+" v3")
        find(name)
        find(f"Позиция {value} из 7")
        for _ in range(steps):
            tap("Шаг +1")
            value+=1
            find(f"Позиция {value} из 7")
    print("Cold start",app,key,value,"upgrade",upgrade,flush=True)


def exchange(app):
    def reopen():
        library()
        if app=="Reader": tap("Профили Reader")
    reopen()
    source=app+" A · Morning"
    filename="ModKit-"+app+"-A.txt"
    seek(source)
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
    reopen()
    quiet()
    import_file(filename)
    find("Импорт · "+app+" C")
    shot("review-"+app)
    tap("К сохранению")
    enter("Third")
    tap("Сохранить")
    seek(app+" C · Third")
    tap("Изменить имя и настройки")
    if app=="Testgame": tap("Светлая")
    enter("Two")
    find("ThirdTwo")
    tap("Сохранить")
    quiet()
    title=app+" C · ThirdTwo"
    first=1 if app=="Reader" else 0
    play(app,"C",first,1)
    reopen()
    seek(title)
    tap("В архив")
    tap("Отмена")
    reopen()
    seek(title)
    tap("В архив")
    tap("Архивировать")
    quiet()
    reopen()
    archived=app+" C · Архив · ThirdTwo"
    seek(archived)
    tap("Отмена")
    reopen()
    import_file(filename)
    find("Импорт · "+app+" D")
    tap("К сохранению")
    enter("ThirdTwo")
    tap("Сохранить")
    find("Имя варианта D")
    tap("Отмена")
    reopen()
    import_file(filename)
    find("Импорт · "+app+" D")
    tap("К сохранению")
    enter("Fourth")
    tap("Сохранить")
    quiet()
    play(app,"D",first,2)
    reopen()
    import_file(filename)
    find("Нет свободных мест. Восстановите профиль из архива.")
    quiet()
    seek(archived)
    tap("Восстановить")
    quiet()
    reopen()
    import_file(filename)
    find("Все четыре места активны. Архивирование не освобождает место.")
    quiet()
    play(app,"C",3 if first else 1)
    play(app,"D",5 if first else 2)
    print("SAF C/D, archive, conflict, capacity and restore passed",app,flush=True)


library()
shot("library")
tap("Testgame A · Morning")
tap("Копировать")
enter("Evening")
tap("Сохранить")
find("Имя варианта C")
tap("Отмена")
exchange("Testgame")
exchange("Reader")
library()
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
