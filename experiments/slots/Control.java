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
    private boolean library, replacing, more;
    private String expected;
    private Transfer outgoing;
    private String outgoingSlot;
    private int pending;
    private String notice="";
    private boolean resumed;
    private Runnable completion;

    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Pin restored=state==null ? null : Pin.lookup(state.getString("target"));
        select(restored==null ? Catalog.ALL[0] : restored);
        if (state!=null) {
            library=state.getBoolean("library");
            more=state.getBoolean("more");
            String id=state.getString("editing");
            long version=state.getLong("editingVersion");
            if (Arrays.asList(SLOTS).contains(id) && version>0 && version==verified()
                    && state.getString("editKey","").equals(key(version,id))
                    && state.getString("snapshot","").equals(snapshot(id))) {
                try {
                    edit(id,version,state.getString("draftName",""),schema.decode(state.getString("draft")),state.getBoolean("replace"));
                } catch (IllegalArgumentException ignored) { /* Invalid drafts are discarded. */ }
            }
        }
    }

    protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("library",library);
        out.putBoolean("more",more);
        out.putString("target",target);
        if (editor!=null && dialog!=null && dialog.isShowing()) {
            out.putString("editKey",key(editingVersion,editing));
            out.putString("snapshot",expected);
            out.putBoolean("replace",replacing);
            out.putString("editing",editing);
            out.putLong("editingVersion",editingVersion);
            out.putString("draftName",editor.name.getText().toString());
            try { out.putString("draft",editor.wire()); } catch(IllegalArgumentException invalid) { out.remove("editing"); }
        }
        super.onSaveInstanceState(out);
    }

    protected void onResume() {
        super.onResume();
        launching=false;
        resumed=true;
        render();
        if (completion!=null) { Runnable done=completion; completion=null; done.run(); }
    }

    protected void onPause() {
        resumed=false;
        super.onPause();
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
        return target+":"+pin.cert+":"+pin.declaration(v)+":"+CONTRACT+":"+id+":"+v+":"+pin.hash(v);
    }

    private String saved(String id) {
        Object value = records.getAll().get(id);
        return value instanceof String ? (String)value : "";
    }

    private String preview(String id) {
        try {
            String wire=saved(id+".values");
            if(schema.match && key(1,id).equals(saved(id+".key"))) wire=schema.upgrade(wire);
            return schema.summary(schema.decode(wire));
        }
        catch (IllegalArgumentException e) { return null; }
    }

    private void render() {
        column.removeAllViews();
        if (library) { showLibrary(); return; }
        button("Мои профили",()->{library=true;render();});
        label(pin.title,17);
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
        button(more ? "К вариантам A и B" : "К вариантам C и D",()->{more=!more;render();});
        for (String id:SLOTS) {
            if (more!=("C".equals(id)||"D".equals(id))) continue;
            if (archived(id)) {
                button("Архив "+id+" · "+saved(id),()->restore(id));
                continue;
            }
            String name = saved(id);
            String summary=preview(id);
            label(id+" · "+(summary==null ? "Новый вариант" : summary),16);
            if (empty(id)) {
                button("Создать "+id, () -> create(id,v));
            } else if (!validIdentity(identity(id)) || summary==null || !allowedName(name) || !records.contains(id+".key")) {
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
        edit(id,v,"",Collections.emptyMap(),false);
    }

    private void edit(String id,long v,String draftName,Map<String,String> draft,boolean replace) {
        String before=snapshot(id);
        expected=before;
        replacing=replace;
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
            if (duplicate(id,name)) {
                field.setError("Это имя уже занято"); return;
            }
            String wire;
            try { wire=form.wire(); }
            catch(IllegalArgumentException invalid) {
                field.setError("Для урона выше ста процентов включите усиление и выключите автобой");
                return;
            }
            d.dismiss();
            if (verified()!=v || !before.equals(snapshot(id)) || (replace ? !valid(id,v) : !empty(id))) {
                message("Профиль или приложение изменились"); return;
            }
            String token=replace ? identity(id) : UUID.randomUUID().toString().replace("-","");
            if (!records.edit().putString(id+".identity",token).putString(id,name).putString(id+".values",wire).putString(id+".key",key(v,id)).commit()) { finish(); return; }
            more="C".equals(id)||"D".equals(id);
            notice="Сохранено · "+name;
            render();
        });
    }

    protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request==21 || request==22) { transferResult(request,result,data); return; }
        if (request!=10 || result!=RESULT_OK || data==null) return;
        Pin incoming=Pin.lookup(data.getStringExtra("target"));
        if (incoming==null) return;
        select(incoming);
        more=false; // APK report opens the A/B page, including already saved profiles.
        String id=data.getStringExtra("slot");
        long v=data.getLongExtra("version",0);
        if (!("A".equals(id) || "B".equals(id)) || v==0 || verified()!=v
                || !empty(id)) return;
        create(id,v);
    }

    private void renew(String id,String name,long v) {
        String before=snapshot(id);
        boolean upgrade=schema.match;
        dialog = new AlertDialog.Builder(this).setTitle(id+" · "+name)
            .setMessage(upgrade ? "Проверена схема offline/3. Сохранить прежние параметры? Новые правила матча получат исходные значения. Запуск отдельно." : "Версия 2 проверена. Перенести имя и настройки без запуска?")
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Подтвердить обновление", (d,w) -> {
                if (archived(id) || v!=2 || verified()!=v || upgrade!=schema.match || !before.equals(snapshot(id)) || preview(id)==null || !name.equals(saved(id))
                        || !key(1,id).equals(saved(id+".key"))) { render(); return; }
                android.content.SharedPreferences.Editor write=records.edit();
                if(upgrade){
                    String old=saved(id+".values");
                    write.putString(id+".offline2",old).putString(id+".values",schema.upgrade(old));
                }
                if (!write.putString(id+".key",key(v,id)).commit()) { finish(); return; }
                render();
            }).show();
    }

    private boolean launching;
    private void launch(String id,String name,long v,String summary) {
        if (launching || !hasWindowFocus()) return;
        if (verified()!=v || !valid(id,v) || !summary.equals(preview(id)) || !name.equals(saved(id)) || !key(v,id).equals(saved(id+".key"))) {
            render();
            return;
        }
        launching=true;
        try {
            startActivityForResult(new Intent(target+".v3."+id).setComponent(endpoint())
                .putExtra("sha256",pin.hash(v)).putExtra("declaration",pin.declaration(v))
                .putExtra("identity",identity(id)).putExtra("settings",saved(id+".values"))
                .putExtra("version",v).putExtra("name",name),1);
        } catch (RuntimeException e) {
            launching=false;
            label("Запуск отклонён",18);
        }
    }
    private String identity(String id) {
        return records.contains(id+".identity") ? saved(id+".identity") : "legacy";
    }

    private boolean archived(String id) { return records.contains(id+".archive"); }

    private boolean empty(String id) {
        if (archived(id) || records.contains(id+".identity")) return false;
        return !records.contains(id) && !records.contains(id+".key") && !records.contains(id+".values");
    }

    private String snapshot(String id) {
        return identity(id)+"\n"+archived(id)+"\n"+saved(id)+"\n"+saved(id+".key")+"\n"+saved(id+".values");
    }

    private boolean valid(String id,long v) {
        return !archived(id) && validIdentity(identity(id)) && v>0 && key(v,id).equals(saved(id+".key")) && allowedName(saved(id)) && preview(id)!=null;
    }

    private String free() {
        for (String id:SLOTS) if (empty(id)) return id;
        return null;
    }

    private boolean duplicate(String id,String name) {
        for (String other:SLOTS) if (!id.equals(other) && name.equalsIgnoreCase(saved(other))) return true;
        return false;
    }

    private void message(String text) {
        notice=text;
        render();
        if (!library) Toast.makeText(this,text,Toast.LENGTH_LONG).show();
    }

    public void onBackPressed() {
        if (library) { library=false; render(); }
        else super.onBackPressed();
    }

    private void showLibrary() {
        label("Мои профили",22);
        if (pending==-1) { label("Проверка файла…",16); return; }
        button("К приложениям",()->{library=false;render();});
        button("Импорт настроек",()->picker(null,null));
        if (!notice.isEmpty()) label(notice,15);
        Pin previous=pin;
        for (Pin next:Catalog.ALL) if (next!=pin)
            button("Профили "+next.title,()->{select(next);notice="";render();});
        for (Pin app:Catalog.ALL) {
            if (app!=previous) continue;
            select(app);
            long v=verified();
            label(app.title+" · "+(v==0 ? "недоступно" : "версия "+v),18);
            String available=free();
            List<String> open=new ArrayList<>(),active=new ArrayList<>();
            for (String slot:SLOTS) {
                if (empty(slot)) open.add(slot);
                else if (!archived(slot)) active.add(slot);
            }
            label("Активны: "+String.join(", ",active)+" · "+(available==null ? full() : "Свободны: "+String.join(", ",open)),14);
            boolean any=false;
            for (String id:SLOTS) {
                if (empty(id)) continue;
                any=true;
                String name=allowedName(saved(id)) ? saved(id) : "Повреждён";
                if (archived(id)) {
                    button(app.title+" "+id+" · Архив · "+name,()->{ select(app); restore(id); });
                    continue;
                }
                String state=valid(id,v) ? "" : " · проверить";
                String before=snapshot(id);
                button(app.title+" "+id+" · "+name+state,()->{
                    select(app);
                    if (!before.equals(snapshot(id))) { message("Запись изменилась"); return; }
                    actions(id,name);
                });
            }
            if (!any) label("Нет сохранённых профилей",15);
        }
        select(previous);
    }

    private void actions(String id,String name) {
        long v=verified();
        String before=snapshot(id);
        List<String> choices=new ArrayList<>();
        if (valid(id,v)) {
            Collections.addAll(choices,"Изменить имя и настройки","Копировать","Экспорт настроек","К запуску");
        } else if (v==2 && key(1,id).equals(saved(id+".key")) && preview(id)!=null && allowedName(name)) {
            choices.add("Обновить профиль");
        }
        choices.add("В архив");
        dialog=new AlertDialog.Builder(this).setTitle(pin.title+" "+id+" · "+name)
            .setItems(choices.toArray(new String[0]),(d,i)->{
                String action=choices.get(i);
                if (!snapshot(id).equals(before)) { message("Запись изменилась"); return; }
                if (action.equals("В архив")) {
                    remove(id,name,before);
                    return;
                }
                if (action.equals("Обновить профиль")) { renew(id,name,v); return; }
                if (verified()!=v || !valid(id,v)) { message("Повторите проверку приложения"); return; }
                switch (action) {
                    case "К запуску": more="C".equals(id)||"D".equals(id); library=false; render(); break;
                    case "Изменить имя и настройки":
                        edit(id,v,name,schema.decode(saved(id+".values")),true); break;
                    case "Копировать":
                        String dest=free();
                        if (dest==null) { message(full()); return; }
                        edit(dest,v,"",schema.decode(saved(id+".values")),false); break;
                    case "Экспорт настроек":
                        picker(new Transfer(pin,v,name,saved(id+".values")),id); break;
                }
            }).setNegativeButton("Отмена",null).show();
    }

    private String full() {
        for (String id:SLOTS) if (archived(id)) return "Нет свободных мест. Восстановите профиль из архива.";
        return "Все четыре места активны. Архивирование не освобождает место.";
    }

    private void restore(String id) {
        String before=snapshot(id);
        long v=verified();
        if (!archived(id) || !validIdentity(identity(id)) || !allowedName(saved(id)) ||
            v==0 || preview(id)==null || !(key(v,id).equals(saved(id+".key")) ||
            (v==2 && key(1,id).equals(saved(id+".key"))))) {
            message("Нельзя восстановить: проверьте версию и настройки"); return;
        }
        dialog=new AlertDialog.Builder(this).setTitle(pin.title+" "+id+" · "+saved(id))
            .setMessage("Восстановить прежние настройки и доступ к сохранённому прогрессу, если он есть? Без запуска.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Восстановить",(d,w)->{
                if (verified()!=v || !before.equals(snapshot(id)) || duplicate(id,saved(id))) {
                    message("Версия, имя или запись изменились"); return;
                }
                message(records.edit().remove(id+".archive").commit() ? "Профиль восстановлен" : "Ошибка записи");
            }).show();
        dialog.getButton(-1).setFilterTouchesWhenObscured(true);
    }

    private void remove(String id,String name,String before) {
        dialog=new AlertDialog.Builder(this).setTitle("В архив · "+pin.title+" "+id+" · "+name+"?")
            .setMessage("Настройки и прогресс сохранятся. Место останется занятым. Вернуть профиль можно через архив.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Архивировать",(d,w)->{
                if (!before.equals(snapshot(id))) { message("Запись изменилась"); return; }
                boolean ok=records.edit().putBoolean(id+".archive",true).commit();
                message(ok ? "Профиль в архиве" : "Ошибка записи");
            }).show();
        dialog.getButton(-1).setFilterTouchesWhenObscured(true);
    }

    private void picker(Transfer export,String id) {
        if (pending!=0) return;
        outgoing=export;
        outgoingSlot=id;
        pending=export==null ? 21 : 22;
        Intent intent=new Intent(export==null ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_LOCAL_ONLY,true)
            .putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents","primary:Download"));
        if (export!=null) intent.putExtra(Intent.EXTRA_TITLE,"ModKit-"+pin.title+"-"+id+".txt");
        try { startActivityForResult(intent,pending); }
        catch (ActivityNotFoundException e) { pending=0; outgoing=null; message("Нет системного выбора файла"); }
    }

    private void transferResult(int request,int result,Intent data) {
        Transfer export=outgoing;
        String slot=outgoingSlot;
        outgoing=null;
        outgoingSlot=null;
        if (pending!=request) { message("Операция прервана. Повторите выбор файла."); return; }
        pending=0;
        android.net.Uri uri=data==null ? null : data.getData();
        if (result!=RESULT_OK || uri==null || !"content".equals(uri.getScheme())) { message("Отменено"); return; }
        if (request==22 && (export==null || pin!=export.pin || verified()!=export.version ||
                !valid(slot,export.version) || !saved(slot).equals(export.name) || !saved(slot+".values").equals(export.wire))) {
            message("Экспорт устаревшего профиля отменён"); return;
        }
        notice="Проверка файла…";
        pending=-1;
        new Thread(()->{
            try {
                if (request==22) {
                    try (java.io.OutputStream stream=getContentResolver().openOutputStream(uri,"wt")) {
                        stream.write(export.bytes());
                    }
                    complete(()->message("Настройки экспортированы"));
                } else {
                    Transfer t;
                    try (java.io.InputStream stream=getContentResolver().openInputStream(uri)) {
                        t=Transfer.parse(stream);
                    }
                    complete(()->review(t));
                }
            } catch (Transfer.Rejected e) { complete(()->message(e.getMessage())); }
            catch (Exception e) { complete(()->message(request==21 ? "Повреждённый или несовместимый файл" : "Ошибка записи файла")); }
        }).start();
    }

    private void complete(Runnable done) {
        runOnUiThread(()->{
            if (isDestroyed() || isFinishing()) return;
            pending=0;
            if (!library) return;
            if (resumed) done.run(); else completion=done;
        });
    }

    private void review(Transfer t) {
        select(t.pin);
        if (verified()!=t.version) { message("Профиль не соответствует установленной версии"); return; }
        String id=free();
        if (id==null) { message(full()); return; }
        if (!allowedName(t.name)) { message("Недопустимое имя"); return; }
        Map<String,String> values;
        try { values=schema.decode(t.wire); }
        catch (IllegalArgumentException e) { message("Недопустимые настройки"); return; }
        StringBuilder info=new StringBuilder(t.name+" · версия "+t.version+"\n");
        for (Schema.Field field:schema.fields) {
            String v=values.get(field.id);
            info.append(field.title).append(" — ").append(field.type.equals("bool") ?
                ("true".equals(v) ? "да" : "нет") : v).append("\n");
        }
        if (duplicate(id,t.name)) info.append("Имя занято. Выберите другое.\n");
        info.append("Только настройки. Новый вариант "+id+" начнёт с нуля. Запуска не будет.");
        notice="";
        render();
        dialog=new AlertDialog.Builder(this).setTitle("Импорт · "+pin.title+" "+id)
            .setMessage(info).setNegativeButton("Отмена",null)
            .setPositiveButton("К сохранению",(d,w)->{
                if (pin!=t.pin || verified()!=t.version || !empty(id)) { message("Приложение или запись изменились"); return; }
                edit(id,t.version,duplicate(id,t.name) ? "" : t.name,values,false);
            }).show();
        dialog.getButton(-1).setFilterTouchesWhenObscured(true);
    }
}
