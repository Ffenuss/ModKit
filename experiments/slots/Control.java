package dev.modkit.slots.control;

import android.app.AlertDialog;
import android.content.*;
import android.os.Bundle;
import android.text.InputFilter;
import android.widget.*;
import android.view.View;
import java.util.*;
import dev.modkit.slots.Schema;
import dev.modkit.slots.Screen;

public final class Control extends Screen {
    private Pin pin;
    private SharedPreferences records;

    private void select(Pin next) {
        pin=next;
        target=next.pkg;
        records=getSharedPreferences("variants."+target,MODE_PRIVATE);
    }
    private AlertDialog dialog;
    private Editor editor;
    private String editing;
    private long editingVersion;

    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Pin restored=state==null ? null : Pin.lookup(state.getString("target"));
        select(restored==null ? Catalog.ALL[0] : restored);
        if (state!=null) {
            String id=state.getString("editing");
            long version=state.getLong("editingVersion");
            if (("A".equals(id)||"B".equals(id)) && version>0 && version==verified()
                    && !records.contains(id) && !records.contains(id+".key") && !records.contains(id+".values")) {
                try {
                    create(id,version,state.getString("draftName",""),schema.decode(state.getString("draft")));
                } catch (IllegalArgumentException ignored) { /* Invalid drafts are discarded. */ }
            }
        }
    }

    protected void onSaveInstanceState(Bundle out) {
        out.putString("target",target);
        if (editor!=null && dialog!=null && dialog.isShowing()) {
            out.putString("editing",editing);
            out.putLong("editingVersion",editingVersion);
            out.putString("draftName",editor.name.getText().toString());
            out.putString("draft",editor.wire());
        }
        super.onSaveInstanceState(out);
    }

    protected void onResume() {
        super.onResume();
        launching=false;
        render();
    }

    protected void onStop() {
        if (editor==null && dialog!=null) dialog.dismiss();
        super.onStop();
    }

    protected void onDestroy() {
        if (dialog!=null) dialog.dismiss();
        super.onDestroy();
    }

    // Only these two small, single-APK fixtures are built and pinned together.
    private long verified() {
        try {
            long v = version();
            if (trusted() && pin.matches(v,signer(target),declarationHash,digest())) return v;
        } catch (Exception ignored) {}
        return 0;
    }

    private String key(long v, String id) {
        return target+":"+pin.cert+":"+pin.spec+":"+CONTRACT+":"+id+":"+v+":"+pin.hash(v);
    }

    private String saved(String id) {
        Object value = records.getAll().get(id);
        return value instanceof String ? (String)value : "";
    }

    private String preview(String id) {
        try { return schema.summary(schema.decode(saved(id+".values"))); }
        catch (IllegalArgumentException e) { return null; }
    }

    private void render() {
        column.removeAllViews();
        label(pin.title+" · Варианты",22);
        for (Pin next:Catalog.ALL) if (next!=pin)
            button("Открыть "+next.title,()->{select(next);render();});
        button("Проверить APK",()->startActivityForResult(new Intent(this,ImportApk.class),10));
        long v = verified();
        if (v == 0) {
            label("Версия или подпись приложения не поддерживается. Запуск заблокирован. Сохранённые варианты остаются на месте.",18);
            button("Проверить снова",this::render);
            return;
        }
        label("Версия " + v + ". «Запустить» разрешает один запуск.",15);
        for (String id : new String[]{"A","B"}) {
            String name = saved(id);
            String summary=preview(id);
            label(id+" · "+(summary==null ? "Новый вариант" : summary),16);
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
        create(id,v,"",Collections.emptyMap());
    }

    private void create(String id,long v,String draftName,Map<String,String> draft) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        field.setHint("Например, Вечер");
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        ScrollView scroll=new ScrollView(this);
        field.setText(draftName);
        field.setSelection(field.length());
        field.setContentDescription("Имя варианта "+id);
        Editor form=new Editor(this,schema,field,draft);
        editing=id;
        editingVersion=v;
        editor=form;
        scroll.addView(form);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Имя варианта "+id)
            .setView(scroll).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        dialog = d;
        d.setOnDismissListener(ignored->{ if (editor==form) editor=null; });
        d.show();
        d.getWindow().setLayout(-1,-2);
        d.getButton(-1).setFilterTouchesWhenObscured(true);
        d.getButton(-1).setOnClickListener(view -> {
            String name = field.getText().toString().trim();
            if (!allowedName(name)) { field.setError("Начните с буквы или цифры. До 20 символов."); return; }
            if (name.equalsIgnoreCase(saved("A")) || name.equalsIgnoreCase(saved("B"))) {
                field.setError("Это имя уже занято"); return;
            }
            String wire=form.wire();
            d.dismiss();
            if (verified() != v || records.contains(id) || records.contains(id+".key")) { render(); return; }
            if (!records.edit().putString(id,name).putString(id+".values",wire).putString(id+".key",key(v,id)).commit()) { finish(); return; }
            render();
        });
    }

    protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=10 || result!=RESULT_OK || data==null) return;
        Pin incoming=Pin.lookup(data.getStringExtra("target"));
        if (incoming==null) return;
        select(incoming);
        String id=data.getStringExtra("slot");
        long v=data.getLongExtra("version",0);
        if (!("A".equals(id) || "B".equals(id)) || v==0 || verified()!=v
                || records.contains(id) || records.contains(id+".key")) return;
        create(id,v);
    }

    private void renew(String id,String name,long v) {
        dialog = new AlertDialog.Builder(this).setTitle(id+" · "+name)
            .setMessage("Версия 2 проверена. Перенести имя и настройки без запуска?")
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
            startActivityForResult(new Intent(target+".v3."+id).setComponent(endpoint())
                .putExtra("sha256",pin.hash(v)).putExtra("declaration",pin.spec)
                .putExtra("settings",saved(id+".values"))
                .putExtra("version",v).putExtra("name",name),1);
        } catch (RuntimeException e) {
            launching=false;
            label("Запуск отклонён",18);
        }
    }
}
