package dev.modkit.slots.reader;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.TextView;
import dev.modkit.slots.Screen;

public class Reader extends Screen {
    protected java.util.Map<String,String> settings;
    protected String slot() { return "original"; }
    private static final String[] PAGES={
        "На рассвете|Лодка вышла в море.",
        "У причала|Замолчал колокол.",
        "За мысом|Показался белый парус.",
        "К полудню|Ветер сменился.",
        "Вечером|На берегу зажгли маяк.",
        "Под звёздами|Лодка вернулась домой."
    };
    private TextView page,body;
    private SharedPreferences bookmark;
    private boolean numbered;
    private int step;

    protected final void onCreate(Bundle state) {
        super.onCreate(state);
        String id=slot();
        if (id==null) { finish(); return; }
        bookmark=getSharedPreferences("book_"+id+storageSuffix,MODE_PRIVATE);
        step=1;
        if (settings!=null) {
            label("Reader "+id+" · "+getIntent().getStringExtra("name"),22);
            if ("Мята".equals(settings.get("paper"))) column.setBackgroundColor(0xffd2f6e5);
            numbered="true".equals(settings.get("numbers"));
            step="Две".equals(settings.get("stride")) ? 2 : 1;
        } else label("Reader · Оригинал",22);
        page=label("",18);
        body=label("",24);
        showPage(bookmark.getInt("page",0));
        button("Дальше",()->move(step));
        button("Назад по книге",()->move(-step));
        button("Закрыть",this::finish);
    }

    private void move(int delta) {
        int n=Math.max(0,Math.min(PAGES.length-1,bookmark.getInt("page",0)+delta));
        if (!bookmark.edit().putInt("page",n).commit()) { finish(); return; }
        showPage(n);
    }

    private void showPage(int n) {
        page.setText("Страница "+(n+1)+" из "+PAGES.length);
        body.setText((numbered ? "1. " : "")+PAGES[n].replace("|",numbered ? "\n2. " : "\n"));
    }
}
