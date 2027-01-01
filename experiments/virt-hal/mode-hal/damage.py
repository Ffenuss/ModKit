import re
def damage150(txt):
    # Tesseract sparse mode can emit the value before the left-aligned title.
    # Split at the help string; never inspect incoming damage or its range.
    section=re.split(r'Процент\s+базового|Автобой|Входящий',txt,maxsplit=1,flags=re.I)[0]
    return all(re.search(pattern,section,re.I) for pattern in (
        r'Изменено\s*[:.]?\s*2\s+из\s+15',r'\bУрон\b',r'(?<![-–\d])150\s*%\s*\(100\s*[-–]\s*200\s*%\)'))
if __name__=="__main__":
    left,right,unchanged=["6:18 B Имя варианта А Имя, например Вечер Изменено: 2 из 15 Сбросить Бой Усиление ® Только для ручного удара 150% (100-200%) Урон Процент базового урона —_ Автобой Удар при пропуске хода Арена Входящий урон 100% (50-150%) Урон от башни ——_——_ OTMEHA СОХРАНИТЬ","Имя варианта А test Изменено: 2 из 15 Сбросить Бой Усиление Только для ручного удара Урон 150% (100-200%) Процент базового урона —_ Автобой 1 2 3 4 5 6 7 8 9 0 qwe Г 1 y u | ор as dfgih J k | + Zx cv bom @ => 2123 @","6:18 B Имя варианта А Имя, например Вечер Изменено: 1 из 15 Сбросить Бой Усиление ® Только для ручного удара 100% (100-200%) Урон Процент базового урона © Автобой Удар при пропуске хода Арена Входящий урон 100% (50-150%) Урон от башни ——_ OTMEHA СОХРАНИТЬ"]
    assert damage150(left) and damage150(right)
    assert not damage150(unchanged)
    assert not damage150(unchanged.replace("1 из","2 из"))
    assert not damage150(left.replace("150% (100","100% (100"))
    print("PASS two real OCR orders, reject default and unrelated range")
