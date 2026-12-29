"""Create dedicated build sources. Never edit or repackage an installed application."""
from pathlib import Path
import sys

out=Path(sys.argv[1])
slots=Path("../slots")
waves=Path("../offline-rules")
def rename(src):
    return (src.replace("dev.modkit.offline.exercise","dev.modkit.waveskit.game")
        .replace("dev.modkit.scanpreview","dev.modkit.waveskit")
        .replace("dev.modkit.slots","dev.modkit.waveskit")
        .replace("dev.modkit.waveskit.contract","dev.modkit.slots.contract"))

def edit(src,before,after):
    assert src.count(before)==1,before
    return src.replace(before,after)

def section(src,start,end,replacement):
    i=src.index(start)
    return src[:i]+replacement+src[src.index(end,i):]

for name in "Screen Editor Transfer Pin Control Schema".split():
    src=rename((slots/(name+".java")).read_text())
    if name=="Control":
        src=edit(src,"private Pin pin;",'private Pin pin; private boolean chosen;')
        src=edit(src,'library=state.getBoolean("library");','chosen=state.getBoolean("chosen"); library=state.getBoolean("library");')
        src=edit(src,'out.putBoolean("library",library);','out.putBoolean("chosen",chosen); out.putBoolean("library",library);')
        src=section(src,'        button("Мои профили"', '        long v = verified();','''        if(!chosen){
            label("ModKit · Волны",28);
            label("Локальная игра   /   01",15);
            label("Выберите игру",22);
            label("Волны — тренировка с башней, дроном и картами. Настройки сохраняются отдельно от оригинала.",17);
            button("Открыть Волны",()->{chosen=true;render();});
            label("Поддерживается только игра из этого комплекта. Другие приложения недоступны. Всё работает на телефоне без сети.",15);
            return;
        }
        label("Волны",26);
''')
        src=edit(src,"Версия или подпись приложения не поддерживается. Запуск заблокирован. Сохранённые варианты остаются на месте.","Игра не найдена или не прошла проверку. Установите Волны из того же архива. Сохранённые варианты остаются на месте.")
        src=edit(src,'label("Версия " + v + ". «Запустить» разрешает один запуск.",15);','''label("Создайте вариант, дайте ему имя и сохраните. «Запустить» разрешает один запуск.",16);
        button("Играть без профиля",()->{
            if(verified()!=v){render();return;}
            try { startActivity(new Intent().setClassName(target,"dev.modkit.offline.Main")); }
            catch(ActivityNotFoundException e){render();}
        });
        button("Мои профили",()->{library=true;render();});''')
        src=edit(src,'else super.onBackPressed();','else if(chosen){chosen=false;render();} else super.onBackPressed();')
        src=section(src,'        if (request!=10','    private void renew(', '    }\n\n')
        src=src.replace('Например, Вечер','Имя, например Вечер')
    if name=="Screen":
        src=edit(src,'setContentView(scroll);','''scroll.setBackgroundColor(0xffedf5f2);
        setContentView(scroll);''')
        src=edit(src,'v.setTextSize(size);','''v.setTextSize(size);
        v.setTextColor(0xff173c3b);
        v.setPadding(8,15,8,15);
        if(size>=22) v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);''')
        src=edit(src,'b.setText(title);','''b.setText(title);
        b.setTextColor(0xffffffff);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
            title.startsWith("Запустить")||title.startsWith("Создать")||title.startsWith("Открыть")?0xff096554:0xff334e62));''')
    (out/(name+".java")).write_text(src)

for name in "Rules Match Arena Track Main Variant".split():
    src=rename((waves/(name+".java")).read_text())
    if name=="Main":
        src=section(src,"    private void menu()", "    protected final void play(",'''    private void menu(){
        play(create(installed,"Оригинал",Collections.emptyMap()),true);
    }
''')
        src=src.replace('button("К профилям",this::leave);','button(original?"Закрыть оригинал":"К профилям",this::finish);')
        src=edit(src,'TextView result=label("");','''label(original?"Исходные правила. Профили создаются в ModKit · Волны.":"Удар и автобой действуют здесь. Дрон, карты и навык доступны на арене.");
        TextView result=label("");''')
        src=edit(src,'b.setText(s);','''b.setText(s);
        b.setTextColor(0xffffffff);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(s.equals("Арена")?0xff096554:0xff334e62));''')
        src=edit(src,'scroll.addView(panel);','scroll.setBackgroundColor(0xffedf5f2); scroll.addView(panel);')
        src=edit(src,'t.setTextSize(17);','t.setTextColor(0xff173c3b); t.setTextSize(17); t.setPadding(0,8,0,8);')
    (out/(name+".java")).write_text(src)
for name in ["match","arena"]:
    src=rename((waves/(name+".xml")).read_text())
    src=edit(src,'android:label="Волны"','android:icon="@drawable/game" android:label="Волны · Игра"')
    (out/(name+".xml")).write_text(src)
