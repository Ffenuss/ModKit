package dev.modkit.slots;

import java.util.*;

public final class Schema {
    public static final class Field {
        public final String id, type, initial, title, help, category;
        public final List<String> choices;

        Field(String spec) {
            String[] p = spec.split(":",-1);
            require(p.length==7);
            id=p[0]; type=p[1]; initial=p[3]; title=p[4]; help=p[5]; category=p[6];
            require(category.matches("[А-ЯЁ][а-яё ]{1,23}"));
            require(title.matches("[А-Яа-яЁё ]{1,32}") && help.matches("[А-Яа-яЁёa-z ]{1,60}"));
            List<String> options = new ArrayList<>();
            String[] args=p[2].split(",",-1);
            require(id.matches("[a-z][a-z0-9_]{0,15}"));
            if (type.equals("percent")) {
                require(initial.equals("100") && Arrays.asList("100,200,10","100,200,100","50,150,50","50,200,50").contains(p[2]));
                int end=Integer.parseInt(args[1]), step=Integer.parseInt(args[2]);
                for(int i=Integer.parseInt(args[0]);i<=end;i+=step) options.add(Integer.toString(i));
            } else if (type.equals("int")) {
                require(args.length==3 && initial.matches("[0-9]{2}"));
                for (String arg:args) require(arg.matches("[1-9][0-9]?"));
                int min=Integer.parseInt(args[0]), max=Integer.parseInt(args[1]), step=Integer.parseInt(args[2]);
                require(min>=16 && max<=36 && min<max && (max-min)%step==0 && (max-min)/step<=3);
                for (int i=min;i<=max;i+=step) options.add(Integer.toString(i));
            } else if (type.equals("bool") && p[2].equals("false,true")) {
                Collections.addAll(options,args);
            } else if (type.equals("enum") && args.length>=2 && args.length<=4) {
                for (String item:args) {
                    require(item.matches("[А-Яа-яЁёA-Za-z0-9]{1,14}") && !options.contains(item));
                    options.add(item);
                }
            } else throw new IllegalArgumentException();
            require(options.contains(initial));
            choices=Collections.unmodifiableList(options);
        }
    }

    private static void require(boolean ok) {
        if (!ok) throw new IllegalArgumentException("Несовместимые настройки");
    }

    public static final String WAVES="offline/1;damage:int:100:200:10:100:percent:enabled;autoFight:bool:false;conflict:autoFight+damage.enabled;waveClear:confirm:session:once";
    public static final String ARENA="offline/2;damage:int:100:200:10:100:percent:enabled;autoFight:bool:false;conflict:autoFight+damage.enabled;waveClear:confirm:session:once;incoming:percent:50,150,50:100:Входящий урон:Урон от башни:Арена;rate:percent:50,200,50:100:Скорость атаки:Частота выстрелов:Арена;move:percent:50,200,50:100:Передвижение:Скорость бега:Арена;cool:percent:50,150,50:100:Восстановление:Время до нового импульса:Арена;speed:percent:50,200,50:100:Темп:Скорость всей симуляции:Арена";
    public static final String MATCH="offline/3;damage:int:100:200:10:100:percent:enabled;autoFight:bool:false;conflict:autoFight+damage.enabled;waveClear:confirm:session:once;incoming:percent:50,150,50:100:Входящий урон:Урон от башни:Арена;rate:percent:50,200,50:100:Скорость атаки:Частота выстрелов:Арена;move:percent:50,200,50:100:Передвижение:Скорость бега:Арена;cool:percent:50,150,50:100:Восстановление:Время до нового импульса:Арена;speed:percent:50,200,50:100:Темп:Скорость всей симуляции:Арена;hit:enum:Обычный,Парный:Обычный:Попадание:Парный удваивает второй удар:Матч;safe:bool:false,true:false:Неуязвимость:Тренировка без потери щита:Матч;points:percent:100,200,100:100:Очки:Только до конца боя:Матч;xp:percent:100,200,100:100:Опыт:Открывает карты в бою:Матч;magnet:bool:false,true:false:Магнит:Собирает кристаллы рядом:Матч;pair:bool:false,true:false:Две карты:Можно совместить ствол и броню:Матч;pause:bool:false,true:false:Пауза дрона:Только остановка движения:Матч";
    public final boolean waves,arena,match;
    public final List<Field> fields;
    public Schema(String spec) {
        require(spec!=null && (spec.length()<=768 || MATCH.equals(spec)));
        match=MATCH.equals(spec);
        arena=match || ARENA.equals(spec);
        waves=arena || WAVES.equals(spec);
        if (waves) {
            // Only the pinned base policy is adapted. Actions never become fields.
            String extra=arena ? spec.substring(WAVES.length()) : "";
            String[] damage=spec.split(";")[1].split(":");
            spec="v3;enabled:bool:false,true:false:Усиление:Только для ручного удара:Бой;"
                +"percent:percent:"+damage[2]+","+damage[3]+","+damage[4]+":"+damage[5]+":Урон:Процент базового урона:Бой;"
                +"auto:bool:false,true:false:Автобой:Удар при пропуске хода:Бой"+extra;
        }
        String[] parts=spec.split(";",-1);
        require(parts.length>=2 && parts.length<=(match?16:arena?9:7) && parts[0].equals("v3"));
        Set<String> unique=new HashSet<>();
        List<Field> parsed=new ArrayList<>();
        for (int i=1;i<parts.length;i++) {
            Field f=new Field(parts[i]);
            require((waves || !f.type.equals("percent")) && unique.add(f.id));
            parsed.add(f);
        }
        fields=Collections.unmodifiableList(parsed);
    }

    public String encode(Map<String,String> values) {
        require(values.size()==fields.size());
        if(waves) {
            boolean boost="true".equals(values.get("enabled"));
            require(boost ? "false".equals(values.get("auto")) : "100".equals(values.get("percent")));
        }
        StringBuilder out=new StringBuilder(match?"offline/3":arena?"offline/2":waves?"offline/1":"v3");
        for (Field f:fields) {
            String v=values.get(f.id);
            require(f.choices.contains(v));
            out.append(';').append(f.id).append('=').append(v);
        }
        return out.toString();
    }

    public Map<String,String> decode(String wire) {
        require(wire!=null && wire.length()<=256);
        String[] parts=wire.split(";",-1);
        require(parts.length==fields.size()+1);
        Map<String,String> result=new LinkedHashMap<>();
        for (int i=1;i<parts.length;i++) {
            String[] pair=parts[i].split("=",-1);
            require(pair.length==2);
            result.put(pair[0],pair[1]);
        }
        require(encode(result).equals(wire));
        return result;
    }

    public String upgrade(String old){
        require(match);
        Map<String,String> values=new Schema(ARENA).decode(old);
        for(Field f:fields) if(!values.containsKey(f.id)) values.put(f.id,f.initial);
        return encode(values);
    }

    public String summary(Map<String,String> values) {
        List<String> labels=new ArrayList<>();
        for (Field f:fields) {
            String value=values.get(f.id);
            if(match && f.initial.equals(value)) continue;
            if (f.type.equals("bool")) {
                if ("true".equals(value)) labels.add(f.title);
            } else labels.add((arena ? f.title+" " : "")+value+(f.type.equals("percent")?"%":f.type.equals("int") ? (f.id.equals("radius")?" px":" sp") : ""));
        }
        return labels.isEmpty() ? (match?"Исходные правила":"Все переключатели выключены") : String.join(" · ",labels);
    }
}
