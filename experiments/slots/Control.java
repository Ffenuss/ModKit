package dev.modkit.slots.control;

import android.app.AlertDialog;
import android.content.*;
import android.os.Bundle;
import android.text.InputFilter;
import android.widget.EditText;
import dev.modkit.slots.Screen;

public final class Control extends Screen {
    private SharedPreferences records;
    private AlertDialog dialog;

    protected void onCreate(Bundle state) {
        super.onCreate(state);
        records = getSharedPreferences("variants", MODE_PRIVATE);
    }

    protected void onResume() {
        super.onResume();
        render();
    }

    protected void onStop() {
        if (dialog != null) dialog.dismiss();
        super.onStop();
    }

    // Only these two small, single-APK fixtures are built and pinned together.
    private long verified() {
        try {
            long v = version();
            if (trusted() && (v == 1 || v == 2)
                    && (v == 1 ? Pin.HASH : Pin.NEXT).equals(digest())) return v;
        } catch (Exception ignored) {}
        return 0;
    }

    private String key(long v, String id) {
        return CONTRACT + ":" + id + ":" + v + ":" + (v == 1 ? Pin.HASH : Pin.NEXT);
    }

    private String saved(String id) {
        Object value = records.getAll().get(id);
        return value instanceof String ? (String)value : "";
    }

    private String style(String id) {
        return "A".equals(id) ? "Крупный текст" : "Обычный текст";
    }

    private void render() {
        column.removeAllViews();
        label("Testgame · Личные варианты",23);
        button("Проверить APK",()->startActivity(new Intent(this,ImportApk.class)));
        label("Значок «Testgame · Оригинал» открывает исходный счётчик. A и B ведут свои счётчики внутри этой же игры. Это не виртуальная машина.",16);
        long v = verified();
        if (v == 0) {
            label("Версия или подпись игры не поддерживается. Запуск заблокирован. Сохранённые варианты остаются на месте.",18);
            button("Проверить снова",this::render);
            return;
        }
        label("Игра версии " + v + " · настройки v1",16);
        for (String id : new String[]{"A","B"}) {
            String name = saved(id);
            label(id+" · "+style(id),19);
            if (!records.contains(id) && !records.contains(id+".key")) {
                button("Создать "+id, () -> create(id,v));
            } else if (!allowedName(name) || !records.contains(id+".key")) {
                label("Повреждённая запись. Запуск заблокирован.",16);
            } else if (key(v,id).equals(saved(id+".key"))) {
                button("Выбрать "+id+" · "+name, () -> confirm(id,name,v,false));
            } else if (v == 2 && key(1,id).equals(saved(id+".key"))) {
                label(name+" · устарел",16);
                button("Обновить "+id, () -> confirm(id,name,v,true));
            } else label("Несовместимая запись",16);
        }
    }

    private void create(String id, long v) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint("Например, Вечер");
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Имя варианта "+id)
            .setView(field).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        dialog = d;
        d.show();
        d.getButton(-1).setOnClickListener(view -> {
            String name = field.getText().toString().trim();
            if (!allowedName(name)) { field.setError("Начните с буквы или цифры. До 20 символов."); return; }
            if (name.equalsIgnoreCase(saved("A")) || name.equalsIgnoreCase(saved("B"))) {
                field.setError("Это имя уже занято"); return;
            }
            d.dismiss();
            if (verified() != v || records.contains(id) || records.contains(id+".key")) { render(); return; }
            if (!records.edit().putString(id,name).putString(id+".key",key(v,id)).commit()) { finish(); return; }
            render();
        });
    }

    private void confirm(String id, String name, long v, boolean update) {
        String message = update ? "Игра обновлена с версии 1 до 2. Сохранить имя и прежний счётчик для новой версии? Игра не запустится."
            : "Откроется отдельный счётчик "+id+". "+style(id)+". Кнопка в игре меняет только этот счётчик.";
        dialog = new AlertDialog.Builder(this).setTitle(id+" · "+name)
            .setMessage(message).setNegativeButton("Отмена",null)
            .setPositiveButton(update ? "Подтвердить обновление" : "Запустить", (d,w) -> {
                if (verified()!=v || !name.equals(saved(id))
                        || !key(update ? 1 : v,id).equals(saved(id+".key"))) { render(); return; }
                if (update) {
                    if (!records.edit().putString(id+".key",key(v,id)).commit()) { finish(); return; }
                    render();
                    return;
                }
                try {
                    startActivityForResult(new Intent(GAME+".v1."+id).setComponent(TARGET)
                        .putExtra("sha256",v == 1 ? Pin.HASH : Pin.NEXT)
                        .putExtra("version",v).putExtra("name",name),1);
                } catch (RuntimeException e) { label("Запуск отклонён",18); }
            }).show();
    }
}
