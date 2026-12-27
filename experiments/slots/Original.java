package dev.modkit.slots.game;

import android.os.Bundle;
import android.widget.TextView;
import android.content.SharedPreferences;
import dev.modkit.slots.Screen;

public class Original extends Screen {
    protected String slot() { return "original"; }

    protected final void onCreate(Bundle state) {
        super.onCreate(state);
        String id = slot();
        if (id == null) { finish(); return; }
        SharedPreferences data = getSharedPreferences("counter_"+id, MODE_PRIVATE);
        label("original".equals(id) ? "Оригинал" : "Вариант " + id + " v1", 24);
        if (!"original".equals(id)) label(getIntent().getStringExtra("name"),20);
        else label("Открыто через значок игры. Варианты A и B хранятся отдельно.",16);
        TextView value = label("Счётчик " + data.getInt("count",0), "A".equals(id) ? 36 : 22);
        button("Добавить один", () -> {
            int next = data.getInt("count",0)+1;
            if (data.edit().putInt("count",next).commit()) value.setText("Счётчик "+next);
            else { label("Ошибка записи",18); finish(); }
        });
        button("Закрыть",this::finish);
    }
}
