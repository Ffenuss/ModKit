// SPDX-License-Identifier: MIT
package dev.modkit.offline;

import android.app.*;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.content.pm.*;
import android.widget.*;
import java.security.MessageDigest;
import java.io.FileInputStream;
import java.util.*;
import static dev.modkit.offline.Rules.*;

public class Main extends Activity {
    private SharedPreferences db;
    private LinearLayout panel;
    private Identity installed;
    protected Arena.Tuning tuning=Arena.BASE;
    private Match.Policy policy;
    protected final void configure(Map<String,String> decoded){ policy=Match.from(decoded); }
    private Exercise game;
    private AlertDialog dialog;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db=getSharedPreferences("waves",MODE_PRIVATE);
        try {
            PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
            MessageDigest hash=MessageDigest.getInstance("SHA-256");
            Signature[] certs=info.signingInfo.getApkContentsSigners();
            require(certs.length==1 && Pin.CERT.equals(hex(hash.digest(certs[0].toByteArray())))
                && (info.getLongVersionCode()==1 || info.getLongVersionCode()==2) && info.applicationInfo.splitSourceDirs==null,"identity");
            try(FileInputStream in=new FileInputStream(info.applicationInfo.sourceDir)){
                byte[] buf=new byte[32768];
                for(int n;(n=in.read(buf))!=-1;) hash.update(buf,0,n);
            }
            installed=new Identity(info.packageName,info.getLongVersionCode(),Pin.CERT,hex(hash.digest()),1,contractHash());
            enter(installed);
        } catch(Exception invalid) {
            page("Ошибка проверки игры или данных");
        }
    }

    protected void enter(Identity identity) { menu(); }

    @Override protected void onStop(){
        if(dialog!=null) dialog.dismiss();
        super.onStop();
    }
    private void page(String title){
        if(game!=null) game.close();
        ScrollView scroll=new ScrollView(this);
        panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(20*getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                         i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        scroll.addView(panel);
        setContentView(scroll);
        label(title).setTextSize(24);
    }
    private TextView label(String s){
        TextView t=new TextView(this);
        t.setText(s);
        t.setTextSize(17);
        panel.addView(t);
        return t;
    }
    private void button(String s,Runnable run){
        Button b=new Button(this);
        b.setFilterTouchesWhenObscured(true);
        b.setAllCaps(false);
        b.setText(s);
        b.setOnClickListener(v->run.run());
        panel.addView(b);
    }
    protected void leave(){ menu(); }
    private void menu(){
        page("Волны · офлайн");
        label("У каждой цели 30 здоровья. У каждого профиля свой прогресс.");
        button("Оригинал",()->play(create(installed,"Оригинал",Collections.emptyMap()),true));
        button("Создать профиль",this::form);
        for(String key:new TreeSet<>(db.getAll().keySet())){
            if(!key.startsWith("p:")) continue;
            try{
                Profile p=read(db.getString(key,""),installed,installed);
                require(key.equals("p:"+p.id()),"key");
                button(p.name(),()->{
                    dialog=new AlertDialog.Builder(this).setTitle(p.name())
                        .setMessage("Урон за ход: "+p.hit()+" · "+(p.autoFight()?"автобой":"вручную"))
                        .setNegativeButton("Отмена",null)
                        .setPositiveButton("Играть",(d,w)->play(p,false)).show();
                });
            }catch(IllegalArgumentException e){ label("Устаревший или повреждённый профиль"); }
        }
    }
    private void form(){
        page("Новый профиль");
        EditText name=new EditText(this);
        name.setSingleLine();
        name.setHint("Название");
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        panel.addView(name);
        Map<String,Object> values=new HashMap<>();
        for(String spec:DECLARATION.split(";")){
            String[] a=spec.split(":");
            String id=a[0];
            if(id.equals("offline/1") || id.equals("conflict")) continue;
            if(a[1].equals("confirm")){
                label("Переход волны подтверждается отдельно в игре.");
                continue;
            }
            CheckBox toggle=new CheckBox(this);
            panel.addView(toggle);
            if(a[1].equals("bool")){
                toggle.setText("Автобой");
                toggle.setChecked(Boolean.parseBoolean(a[2]));
                values.put(id,toggle.isChecked());
                toggle.setOnCheckedChangeListener((b,on)->values.put(id,on));
                label("Атаковать даже при пропуске хода.");
            }else if(a[1].equals("int")){
                int min=Integer.parseInt(a[2]),max=Integer.parseInt(a[3]);
                int step=Integer.parseInt(a[4]),base=Integer.parseInt(a[5]);
                String key=id+"."+a[6];
                toggle.setText("Усилить ручной удар");
                TextView text=label("Урон "+base+"%");
                SeekBar slider=new SeekBar(this);
                slider.setContentDescription("Урон от "+min+" до "+max+" процентов");
                slider.setMax((max-min)/step);
                slider.setProgress((base-min)/step);
                slider.setEnabled(false);
                panel.addView(slider);
                values.put(key,base);
                slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                    public void onProgressChanged(SeekBar s,int n,boolean user){
                        values.put(key,min+n*step);
                        text.setText("Урон "+values.get(key)+"%");
                    }
                    public void onStartTrackingTouch(SeekBar s){}
                    public void onStopTrackingTouch(SeekBar s){}
                });
                toggle.setOnCheckedChangeListener((b,on)->{
                    values.put(id+"."+a[7],on);
                    slider.setEnabled(on);
                    if(!on) slider.setProgress((base-min)/step);
                });
            }else throw new IllegalArgumentException("type");
        }
        TextView status=label("");
        button("Сохранить",()->{
            String title=name.getText().toString().trim();
            if(Boolean.TRUE.equals(values.get("damage.enabled")) && Boolean.TRUE.equals(values.get("autoFight"))){
                status.setText("Выберите усиление или автобой");
                return;
            }
            try{
                Profile p=create(installed,title,values);
                if(title.equalsIgnoreCase("Оригинал") || db.contains("n:"+title.toLowerCase(Locale.ROOT))){
                    status.setText("Название занято");
                    return;
                }
                if(db.edit().putString("p:"+p.id(),p.encode()).putString("n:"+title.toLowerCase(Locale.ROOT),p.id().toString()).commit()) menu();
                else status.setText("Ошибка записи");
            }catch(IllegalArgumentException e){status.setText("Название от 1 до 32 букв или цифр");}
        });
        button("Назад",this::menu);
    }
    protected final void play(Profile p,boolean original){
        page(p.name());
        String key=original?"base":p.id().toString();
        int wave=db.getInt(key+":wave",1), hp=db.getInt(key+":hp",30);
        game=new Exercise(installed,wave,hp);
        game.start(p.encode(),installed,true);
        TextView result=label("");
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(30);
        panel.addView(bar);
        Runnable display=()->{
            bar.setProgress(game.hp());
            result.setText("Волна "+game.wave()+" · здоровье "+game.hp());
        };
        display.run();
        Runnable save=()->{
            if(db.edit().putInt(key+":wave",game.wave()).putInt(key+":hp",game.hp()).commit()) display.run();
            else page("Не удалось сохранить ход");
        };
        button("Удар",()->{game.tick(true); save.run();});
        button("Пропустить ход",()->{game.tick(false); save.run();});
        if(!original) button("Завершить волну",()->{
            Exercise session=game;
            Request token=session.previewClear();
            dialog=new AlertDialog.Builder(this).setTitle("Перейти на следующую волну?")
                .setMessage("Один раз, без награды.")
                .setNegativeButton("Отмена",null)
                .setPositiveButton("Перейти",(d,w)->{
                    if(session.confirm(token,true,installed)) save.run();
                }).create();
            dialog.setOnDismissListener(d->session.confirm(token,false,installed));
            dialog.show();
            dialog.getButton(-1).setFilterTouchesWhenObscured(true);
        });
        button("Арена",()->arena(p,original,key));
        button("К профилям",this::leave);
    }

    private void arena(Profile p,boolean original,String key){
        page("Арена · "+p.name());
        String slot="arena:"+key;
        Arena model;
        try { model=new Arena(tuning,p.hit(),db.getString(slot,null));
            if(policy!=null) model.match=new Match(policy,db.getString(slot+":match",null));
        }
        catch(IllegalArgumentException e){ page("Повреждено сохранение арены"); return; }
        Track track=new Track(this,model);
        panel.addView(track,-1,(int)(120*getResources().getDisplayMetrics().density));
        TextView result=label(model.status());
        TextView stats=policy==null?null:label("");
        TextView note=label("");
        Runnable refresh=()->{
            result.setText(model.status());
            if(stats!=null) stats.setText(model.match.summary());
            note.setText(model.done() ? (model.hp==0?"Щит разбит":"Победа") :
                "Стрельба автоматическая. На отметке 300 м начинается укрытие. Импульс снимает 30 здоровья башни.");
        };
        refresh.run();
        class Move {
            long next;
            void run(boolean forward,boolean pulse){
                long now=android.os.SystemClock.uptimeMillis();
                if(model.done() || now<next) return;
                if(pulse && model.recovery>0){ note.setText("Импульс восстанавливается"); return; }
                int old=model.distance;
                next=now+1000;
                model.turn(forward,pulse);
                SharedPreferences.Editor write=db.edit().putString(slot,model.save());
                if(policy!=null) write.putString(slot+":match",model.match.save());
                if(!write.commit()){ page("Ошибка записи"); return; }
                track.animateFrom(old);
                refresh.run();
            }
        }
        Move move=new Move();
        button("Импульс и бег",()->move.run(true,true));
        button("Бежать",()->move.run(true,false));
        button("Держать позицию",()->move.run(false,false));
        if(policy!=null){
            label("Золото — кристаллы, розовый — дрон. За 60 очков даётся знак матча. Каждые 10 опыта открывают выбор карты в пределах правил боя.");
            if(policy.training()) label("Тренировка · щит защищён");
            String[] titles={"Ствол +5","Броня · половина урона","Тяжёлый ствол +10"};
            for(int i=0;i<titles.length;i++){
                final int card=1<<i;
                button(titles[i],()->{
                    if(model.done() || !model.match.pick(card)){
                        note.setText("Нужен опыт и свободное место. Два ствола несовместимы.");
                        return;
                    }
                    if(!db.edit().putString(slot+":match",model.match.save()).commit()){page("Ошибка записи");return;}
                    track.invalidate();
                    refresh.run();
                });
            }
        }
        if(model.done()) label("Бой окончен");
        button("Новый бой",()->{
            dialog=new AlertDialog.Builder(this).setMessage("Начать арену заново только для этого варианта?")
                .setNegativeButton("Отмена",null).setPositiveButton("Начать",(d,w)->{
                    if(db.edit().remove(slot).remove(slot+":match").commit()) arena(p,original,key);
                    else page("Ошибка записи");
                }).show();
            dialog.getButton(-1).setFilterTouchesWhenObscured(true);
        });
        button("К волнам",()->play(p,original));
        button("К профилям",this::leave);
    }
}
