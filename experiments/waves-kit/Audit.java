package dev.modkit.waveskit.control;
import dev.modkit.waveskit.Schema;
import java.util.*;
final class Audit {
    public static void main(String[] args){
        Pin game=Pin.lookup("dev.modkit.waveskit.game");
        if(Catalog.ALL.length!=1 || Pin.lookup("dev.modkit.offline.exercise")!=null ||
            !game.matches(2,game.cert,game.updated,game.second) ||
            game.matches(2,game.cert,game.spec,game.second) ||
            game.matches(1,game.cert,game.updated,game.second) ||
            game.matches(2,game.cert,game.updated,game.first) ||
            game.matches(2,"bad",game.updated,game.second)) throw new AssertionError();
        Schema s=new Schema(Schema.MATCH);
        if(s.fields.size()!=15) throw new AssertionError();
        Map<String,String> values=new LinkedHashMap<>();
        for(Schema.Field f:s.fields)values.put(f.id,f.initial);
        String base=s.encode(values);
        if(!s.decode(base).equals(values))throw new AssertionError();
        try {s.decode(base+";waveClear=true");throw new AssertionError();}
        catch(IllegalArgumentException expected){}
        System.out.println("KIT_POLICY_OK 15 fields (damage switch + value), 1 separate action");
    }
}
