package dev.modkit.slots.game;

import android.animation.*;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.ProgressBar;
import android.widget.TextView;
import dev.modkit.slots.Screen;

public class Original extends Screen {
    protected java.util.Map<String,String> settings;
    protected String slot() { return "original"; }
    private SharedPreferences data;
    private TextView score, hint, result;
    private ProgressBar track;
    private int goal, duration;
    private boolean practice;
    private ValueAnimator motion;

    private boolean selected(String key,String choice) {
        return settings!=null && choice.equals(settings.get(key));
    }

    protected final void onCreate(Bundle state) {
        super.onCreate(state);
        String id=slot();
        if (id==null) { finish(); return; }
        data=getSharedPreferences("race_"+id+storageSuffix,MODE_PRIVATE);
        goal=selected("route","Длинный") ? 7 : 5;
        practice=selected("practice","true");
        duration=selected("pace","Медленно") ? 900 : 300;
        label("original".equals(id) ? "Оригинал" : "Вариант "+id+" v3",22);
        if (settings!=null) {
            label(getIntent().getStringExtra("name"),18);
            if (selected("theme","Сепия")) column.setBackgroundColor(0xffffebc5);
            label(settings.get("size")+" sp · "+settings.get("theme")+" · "+(selected("tips","true") ? "с подсказкой" : "без подсказки")
                +"\n"+settings.get("route")+" · "+settings.get("pace")+(practice ? " · тренировка" : " · зачёт"),15);
        }
        label("Попадите точно на финиш. "+(practice ?
            "Перебор оставляет вас на месте." : "При переборе вернётесь на старт."),16);
        score=label("",settings==null ? 22 : Integer.parseInt(settings.get("size")));
        track=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        track.setMax(goal*100);
        track.setMinimumHeight((int)(32*getResources().getDisplayMetrics().density));
        column.addView(track);
        result=label("",17);
        if (selected("tips","true")) hint=label("",16);
        int pos=data.getInt("pos",0);
        track.setProgress(pos*100);
        drawScore(pos,data.getInt("wins",0),data.getInt("misses",0));
        button("Шаг +1",()->move(1));
        button("Прыжок +2",()->move(2));
        button("Закрыть",this::finish);
    }

    private void drawScore(int pos,int wins,int misses) {
        score.setText("Позиция "+pos+" из "+goal);
        result.setText("Побед: "+wins+" · Переборов: "+misses);
        if (hint!=null) hint.setText("Подсказка: "+(pos==goal ? "начните новый круг" :
            goal-pos==1 ? "шаг +1" : "прыжок +2"));
    }

    private void move(int step) {
        if (motion!=null && motion.isRunning()) return;
        int from=data.getInt("pos",0);
        if (from==goal) from=0;
        int next=from+step, wins=data.getInt("wins",0), misses=data.getInt("misses",0);
        if (next>goal) {
            misses++;
            next=practice ? from : 0;
        } else if (next==goal) wins++;
        if (!data.edit().putInt("pos",next).putInt("wins",wins).putInt("misses",misses).commit()) {
            finish();
            return;
        }
        drawScore(next,wins,misses);
        motion=ValueAnimator.ofInt(from*100,next*100);
        motion.setDuration(duration);
        motion.addUpdateListener(a->track.setProgress((Integer)a.getAnimatedValue()));
        motion.addListener(new AnimatorListenerAdapter() {
            long started;
            boolean cancelled;
            public void onAnimationStart(Animator a) { started=SystemClock.elapsedRealtime(); }
            public void onAnimationCancel(Animator a) { cancelled=true; }
            public void onAnimationEnd(Animator a) {
                if (!cancelled) android.util.Log.i("SlotsMotion","target="+duration+" elapsed="+(SystemClock.elapsedRealtime()-started));
            }
        });
        motion.start();
    }

    protected void onStop() {
        if (motion!=null) {
            motion.cancel();
            track.setProgress(data.getInt("pos",0)*100);
        }
        super.onStop();
    }
}
