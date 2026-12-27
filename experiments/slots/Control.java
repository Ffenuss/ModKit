package dev.modkit.slots.control;

import android.app.AlertDialog;
import android.content.*;
import android.os.Bundle;
import android.text.InputFilter;
import android.widget.*;
import android.view.View;
import java.util.*;
import java.util.function.Supplier;
import dev.modkit.slots.Schema;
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
        launching=false;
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

    private String preview(String id) {
        try { return Schema.summary(schema.decode(saved(id+".values"))); }
        catch (IllegalArgumentException e) { return null; }
    }

    private void render() {
        column.removeAllViews();
        label("Testgame · Личные варианты",23);
        button("Проверить APK",()->startActivityForResult(new Intent(this,ImportApk.class),10));
        label("Значок «Testgame · Оригинал» открывает исходный счётчик. A и B ведут свои счётчики внутри этой же игры. Это не виртуальная машина.",16);
        long v = verified();
        if (v == 0) {
            label("Версия или подпись игры не поддерживается. Запуск заблокирован. Сохранённые варианты остаются на месте.",18);
            button("Проверить снова",this::render);
            return;
        }
        label("Игра версии " + v + " · настройки v2. Нажатие «Запустить» разрешает один запуск выбранного счётчика.",15);
        for (String id : new String[]{"A","B"}) {
            String name = saved(id);
            String summary=preview(id);
            label(id+" · "+(summary==null ? "Настройки игры" : summary),16);
            if (!records.contains(id) && !records.contains(id+".key") && !records.contains(id+".values")) {
                button("Создать "+id, () -> create(id,v));
            } else if (summary==null || !allowedName(name) || !records.contains(id+".key")) {
                label("Повреждённая запись. Запуск заблокирован.",16);
            } else if (key(v,id).equals(saved(id+".key"))) {
                button("Запустить "+id+" · "+name, () -> launch(id,name,v,summary));
            } else if (v == 2 && key(1,id).equals(saved(id+".key"))) {
                label(name+" · устарел",16);
                button("Обновить "+id, () -> renew(id,name,v));
            } else label("Несовместимая запись",16);
        }
    }

    private void create(String id, long v) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        field.setHint("Например, Вечер");
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        ScrollView scroll=new ScrollView(this);
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(32,8,32,8);
        scroll.addView(form);
        form.addView(field);
        Schema contract=schema;
        Map<String,Supplier<String>> inputs=new LinkedHashMap<>();
        for (Schema.Field spec:contract.fields) {
            TextView note=new TextView(this);
            note.setText(spec.title+" · "+spec.help);
            note.setTextSize(15);
            form.addView(note);
            if (spec.type.equals("bool")) {
                Switch toggle=new Switch(this);
                toggle.setText(spec.title);
                toggle.setChecked(Boolean.parseBoolean(spec.initial));
                toggle.setFilterTouchesWhenObscured(true);
                form.addView(toggle);
                inputs.put(spec.id,()->Boolean.toString(toggle.isChecked()));
            } else {
                RadioGroup options=new RadioGroup(this);
                options.setOrientation(RadioGroup.HORIZONTAL);
                for (String option:spec.choices) {
                    RadioButton choice=new RadioButton(this);
                    choice.setId(View.generateViewId());
                    choice.setText(option);
                    choice.setFilterTouchesWhenObscured(true);
                    options.addView(choice);
                    if (option.equals(spec.initial)) options.check(choice.getId());
                }
                form.addView(options);
                inputs.put(spec.id,()->((RadioButton)options.findViewById(options.getCheckedRadioButtonId())).getText().toString());
            }
        }
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Имя варианта "+id)
            .setView(scroll).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        dialog = d;
        d.show();
        d.getButton(-1).setOnClickListener(view -> {
            String name = field.getText().toString().trim();
            if (!allowedName(name)) { field.setError("Начните с буквы или цифры. До 20 символов."); return; }
            if (name.equalsIgnoreCase(saved("A")) || name.equalsIgnoreCase(saved("B"))) {
                field.setError("Это имя уже занято"); return;
            }
            Map<String,String> values=new LinkedHashMap<>();
            for (String key:inputs.keySet()) values.put(key,inputs.get(key).get());
            String wire=contract.encode(values);
            d.dismiss();
            if (verified() != v || records.contains(id) || records.contains(id+".key")) { render(); return; }
            if (!records.edit().putString(id,name).putString(id+".values",wire).putString(id+".key",key(v,id)).commit()) { finish(); return; }
            render();
        });
    }

    protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=10 || result!=RESULT_OK || data==null) return;
        String id=data.getStringExtra("slot");
        long v=data.getLongExtra("version",0);
        if (!("A".equals(id) || "B".equals(id)) || v==0 || verified()!=v
                || records.contains(id) || records.contains(id+".key")) return;
        create(id,v);
    }

    private void renew(String id,String name,long v) {
        dialog = new AlertDialog.Builder(this).setTitle(id+" · "+name)
            .setMessage("Игра обновлена с версии 1 до 2. Сохранить имя и прежний счётчик для новой версии? Игра не запустится.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Подтвердить обновление", (d,w) -> {
                if (v!=2 || verified()!=v || preview(id)==null || !name.equals(saved(id))
                        || !key(1,id).equals(saved(id+".key"))) { render(); return; }
                if (!records.edit().putString(id+".key",key(v,id)).commit()) { finish(); return; }
                render();
            }).show();
    }

    private boolean launching;
    private void launch(String id,String name,long v,String summary) {
        if (launching || !hasWindowFocus()) return;
        if (verified()!=v || !summary.equals(preview(id)) || !name.equals(saved(id)) || !key(v,id).equals(saved(id+".key"))) {
            render();
            return;
        }
        launching=true;
        try {
            startActivityForResult(new Intent(GAME+".v2."+id).setComponent(TARGET)
                .putExtra("sha256",v == 1 ? Pin.HASH : Pin.NEXT)
                .putExtra("settings",saved(id+".values"))
                .putExtra("version",v).putExtra("name",name),1);
        } catch (RuntimeException e) {
            launching=false;
            label("Запуск отклонён",18);
        }
    }
}
