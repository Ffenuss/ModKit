package dev.modkit.slots.control;

import android.content.Context;
import android.os.Build;
import android.view.View;
import android.widget.*;
import dev.modkit.slots.Schema;
import java.util.*;

final class Editor extends LinearLayout {
    final EditText name;
    private final Schema schema;
    private final Map<String,String> values=new LinkedHashMap<>();
    private final List<Runnable> defaults=new ArrayList<>();
    private final TextView count;
    private final int pad;
    private boolean resetting;

    Editor(Context context,Schema schema,EditText name,Map<String,String> restored) {
        super(context);
        this.schema=schema;
        this.name=name;
        pad=Math.round(8*getResources().getDisplayMetrics().density);
        setOrientation(VERTICAL);
        setPadding(2*pad,0,2*pad,pad);
        addView(name);
        LinearLayout toolbar=new LinearLayout(context);
        toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        toolbar.setOrientation(getResources().getConfiguration().fontScale>1.2f ? VERTICAL : HORIZONTAL);
        addView(toolbar);
        count=new TextView(context);
        count.setTextSize(15);
        if (toolbar.getOrientation()==HORIZONTAL)
            toolbar.addView(count,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1));
        else toolbar.addView(count);
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        count.setTextColor(0xff17594c);
        Map<String,List<Schema.Field>> sections=new LinkedHashMap<>();
        for (Schema.Field field:schema.fields) {
            values.put(field.id,restored.getOrDefault(field.id,field.initial));
            sections.computeIfAbsent(field.category,k->new ArrayList<>()).add(field);
        }
        for (Map.Entry<String,List<Schema.Field>> group:sections.entrySet()) {
            TextView heading=text(group.getKey(),19);
            heading.setAccessibilityHeading(true);
            heading.setPadding(0,pad,0,0);
            heading.setTextColor(0xff17594c);
            for (Schema.Field f:group.getValue()) {
                if (f.type.equals("int") || f.type.equals("percent")) slider(f);
                else if (f.type.equals("bool")) toggle(f);
                else choices(f);
            }
        }
        if(schema.waves) text("Завершить волну можно только в игре после отдельного подтверждения.",15);
        Button reset=new Button(context);
        reset.setAllCaps(false);
        reset.setFilterTouchesWhenObscured(true);
        reset.setText("Сбросить");
        reset.setContentDescription("Вернуть значения по умолчанию");
        reset.setMinimumHeight(6*pad);
        reset.setOnClickListener(v->{
            resetting=true;
            for (Runnable r:defaults) r.run();
            resetting=false;
            update(true);
            ((ScrollView)getParent()).smoothScrollTo(0,0);
        });
        toolbar.addView(reset);
        update(false);
    }

    String wire() { return schema.encode(values); }

    private TextView text(String value,int sp) {
        TextView t=new TextView(getContext());
        t.setTextSize(sp);
        t.setText(value);
        addView(t);
        return t;
    }

    private void update(boolean reset) {
        if (resetting) return;
        int changed=0;
        for (Schema.Field f:schema.fields) if (!f.initial.equals(values.get(f.id))) changed++;
        count.setText((reset ? "Значения восстановлены. " : "")+"Изменено: "+changed+" из "+schema.fields.size());
    }

    private void slider(Schema.Field f) {
        String unit=f.type.equals("percent")?"%":f.id.equals("radius")?" px":" sp";
        int last=f.choices.size()-1;
        String range=f.choices.get(0)+"–"+f.choices.get(last)+unit;
        TextView note=text(f.help+" · "+range,15);
        SeekBar bar=new SeekBar(getContext());
        bar.setMax(last);
        bar.setFilterTouchesWhenObscured(true);
        bar.setMinimumHeight(6*pad);
        bar.setProgress(f.choices.indexOf(values.get(f.id)));
        addView(bar,new LayoutParams(LayoutParams.MATCH_PARENT,6*pad));
        Runnable refresh=()->{
            String current=f.choices.get(bar.getProgress());
            values.put(f.id,current);
            String summary=f.title+" · "+current+unit;
            note.setText(summary+" ("+range+")\n"+f.help);
            bar.setContentDescription(summary+", диапазон "+range);
            if (Build.VERSION.SDK_INT>=30) bar.setStateDescription(current+unit);
            update(false);
        };
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){refresh.run();}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        refresh.run();
        defaults.add(()->bar.setProgress(f.choices.indexOf(f.initial)));
    }

    private void toggle(Schema.Field f) {
        Switch toggle=new Switch(getContext());
        toggle.setText(f.title);
        toggle.setContentDescription(f.title);
        toggle.setMinimumHeight(6*pad);
        toggle.setChecked(Boolean.parseBoolean(values.get(f.id)));
        toggle.setFilterTouchesWhenObscured(true);
        toggle.setOnCheckedChangeListener((v,on)->{values.put(f.id,Boolean.toString(on)); update(false);});
        addView(toggle,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        text(f.help,15);
        defaults.add(()->toggle.setChecked(Boolean.parseBoolean(f.initial)));
    }

    private void choices(Schema.Field f) {
        text(f.title+" · "+f.help,15);
        RadioGroup options=new RadioGroup(getContext());
        options.setOrientation(getResources().getConfiguration().screenWidthDp>=360
            && getResources().getConfiguration().fontScale<=1.1f ? HORIZONTAL : VERTICAL);
        for (String option:f.choices) {
            RadioButton item=new RadioButton(getContext());
            item.setId(View.generateViewId());
            item.setText(option);
            item.setMinimumHeight(6*pad);
            item.setFilterTouchesWhenObscured(true);
            options.addView(item);
            if (option.equals(values.get(f.id))) options.check(item.getId());
            if (option.equals(f.initial)) defaults.add(()->options.check(item.getId()));
        }
        options.setOnCheckedChangeListener((g,id)->{
            RadioButton selected=g.findViewById(id);
            if (selected!=null) {values.put(f.id,selected.getText().toString());update(false);}
        });
        addView(options);
    }
}
