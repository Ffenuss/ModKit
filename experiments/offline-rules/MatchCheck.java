// SPDX-License-Identifier: MIT
package dev.modkit.offline;
import dev.modkit.slots.Schema;
import java.util.*;

public final class MatchCheck {
    static int count;
    static void test(boolean ok){
        if(!ok) throw new AssertionError("match "+count);
        count++;
    }
    static void reject(Runnable run){
        try {run.run();} catch(IllegalArgumentException bad){count++;return;}
        throw new AssertionError("invalid data accepted");
    }
    public static void main(String[] args){
        Schema old=new Schema(Schema.ARENA), next=new Schema(Schema.MATCH);
        Map<String,String> base=new HashMap<>();
        for(Schema.Field f:old.fields) base.put(f.id,f.initial);
        String wire=old.encode(base);
        String refreshed=next.upgrade(wire);
        test(next.decode(refreshed).entrySet().containsAll(base.entrySet()));
        reject(()->next.decode(wire));
        reject(()->next.upgrade(refreshed));
        reject(()->next.decode(refreshed+";waveClear=true"));
        reject(()->next.decode(refreshed.replace("xp=100","xp=150")));
        reject(()->next.decode(refreshed.replace("hit=Обычный","hit=other")));
        reject(()->next.decode(refreshed.replace("safe=false","safe=1")));
        Match.Policy normal=Match.from(next.decode(refreshed));
        Arena a=new Arena(Arena.BASE,10,null);
        a.match=new Match(normal,null);
        a.turn(false,false);
        test(a.hp==80 && a.tower==90 && a.match.drone==600 && a.match.score==10 && a.match.xp==5);
        test(!a.match.pick(Match.ARMOR));
        a.turn(false,false);
        test(a.match.pick(Match.ARMOR) && !a.match.pick(Match.BARREL));
        a.turn(false,false);
        test(a.hp==50);
        Arena b=new Arena(Arena.BASE,10,null);
        Match.Policy fast=new Match.Policy(true,true,200,200,true,true,true);
        b.match=new Match(fast,null);
        b.turn(false,false);
        test(b.hp==100 && b.tower==90 && b.match.crystals==1 && b.match.score==40 && b.match.xp==20);
        test(b.match.pick(Match.BARREL) && !b.match.pick(Match.HEAVY) && b.match.pick(Match.ARMOR));
        test(!b.match.pick(Match.BARREL) && !b.match.pick(8));
        Arena cold=new Arena(Arena.BASE,10,b.save());
        cold.match=new Match(fast,b.match.save());
        cold.turn(false,false);
        test(cold.hp==100 && cold.tower==60 && cold.match.drone==700 && cold.match.score==60 && cold.match.xp==30);
        test(b.tower==90 && a.tower==70);
        test(new Match(new Match.Policy(false,false,100,100,false,false,true),null).incoming(0,700)==10);
        reject(()->new Match(fast,"3,0,0,0,0,0,5"));
        reject(()->new Match.Policy(false,false,300,100,true,false,true));
        System.out.println("MATCH checks="+count+" restored="+cold.match.save());
    }
}
