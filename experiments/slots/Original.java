package dev.modkit.slots.game;

import android.os.Bundle;
import android.widget.TextView;
import android.content.SharedPreferences;
import dev.modkit.slots.Screen;

public class Original extends Screen {
    protected java.util.Map<String,String> settings;
    protected String slot() { return "original"; }

    protected final void onCreate(Bundle state) {
        super.onCreate(state);
        String id = slot();
        if (id == null) { finish(); return; }
        SharedPreferences data = getSharedPreferences("counter_"+id, MODE_PRIVATE);
        label("original".equals(id) ? "Оригинал" : "Вариант " + id + " v2", 24);
        if (!"original".equals(id)) label(getIntent().getStringExtra("name"),20);
        else label("Открыто через значок игры. Варианты A и B хранятся отдельно.",16);
        int size=22;
        if (settings!=null) {
            size=Integer.parseInt(settings.get("size"));
            if ("Сепия".equals(settings.get("theme"))) column.setBackgroundColor(0xffffebc5);
            label(dev.modkit.slots.Schema.summary(settings),16);
        }
        TextView value = label("Счётчик " + data.getInt("count",0), size);
        if (settings!=null && "true".equals(settings.get("tips")))
            label("Нажмите «Добавить один», чтобы увеличить счётчик.",16);
        button("Добавить один", () -> {
            int next = data.getInt("count",0)+1;
            if (data.edit().putInt("count",next).commit()) value.setText("Счётчик "+next);
            else { label("Ошибка записи",18); finish(); }
        });
        button("Закрыть",this::finish);
    }
}
