package dev.modkit.slots.control;

import android.app.AlertDialog;
import android.content.*;
import android.os.Bundle;
import dev.modkit.slots.Screen;

public final class Control extends Screen {
    private SharedPreferences records;
    private String identity() {
        try {
            if (trusted() && Pin.HASH.equals(digest())) return CONTRACT + ":" + Pin.HASH;
        } catch (Exception ignored) {}
        return "";
    }

    protected void onCreate(Bundle state) {
        super.onCreate(state);
        records = getSharedPreferences("variants", MODE_PRIVATE);
        render();
    }

    private void render() {
        column.removeAllViews();
        label("Личные варианты", 26);
        label("Одна игра хранит три счётчика. Это не изоляция Android. Обычный значок открывает оригинал.", 17);
        if (identity().isEmpty()) {
            label("Нужна совместимая игра из этого комплекта.",18);
            return;
        }
        for (String id : new String[]{"A","B"}) {
            String title = id + " v1 · " + ("A".equals(id) ? "Крупный" : "Обычный");
            if (!records.contains(id)) {
                button("Создать " + title, () -> {
                    String key = identity();
                    if (key.isEmpty() || !records.edit().putString(id,key+":"+id).commit()) finish();
                    else render();
                });
            } else if (valid(id)) {
                button("Выбрать " + title, () -> new AlertDialog.Builder(this)
                    .setTitle(title).setMessage("Открыть отдельный счётчик в игре? Оригинал останется прежним.")
                    .setNegativeButton("Отмена",null)
                    .setPositiveButton("Запустить", (d,w) -> launch(id)).show());
            } else label(title + " устарел. Запуск заблокирован.",17);
        }
    }

    private boolean valid(String id) {
        String key = identity();
        return !key.isEmpty() && (key+":"+id).equals(records.getAll().get(id));
    }

    private void launch(String id) {
        if (!valid(id)) { render(); return; }
        try {
            startActivityForResult(new Intent(GAME+".v1."+id).setComponent(TARGET)
                .putExtra("sha256",Pin.HASH),1);
        } catch (RuntimeException e) { label("Запуск отклонён",18); }
    }
}
