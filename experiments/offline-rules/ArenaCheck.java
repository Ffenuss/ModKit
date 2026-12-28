// SPDX-License-Identifier: MIT
package dev.modkit.offline;

import dev.modkit.slots.Schema;
import java.util.*;
import dev.modkit.offline.Arena.Tuning;

public final class ArenaCheck {
    private static int checks;
    private static void check(boolean value){
        if(!value) throw new AssertionError("arena "+checks);
        checks++;
    }
    private static void reject(Runnable task){
        try { task.run(); } catch(IllegalArgumentException expected){ checks++; return; }
        throw new AssertionError("accepted invalid command");
    }
    private static Arena first(Tuning rules){
        Arena m=new Arena(rules,10,null);
        m.turn(true,true);
        return m;
    }
    public static void main(String[] args){
        Schema v1=new Schema(Schema.WAVES), v2=new Schema(Schema.ARENA);
        String old="offline/1;enabled=true;percent=150;auto=false";
        check(v1.encode(v1.decode(old)).equals(old));
        reject(()->v2.decode(old));
        Map<String,String> fields=new LinkedHashMap<>();
        for(Schema.Field f:v2.fields) fields.put(f.id,f.initial);
        String base=v2.encode(fields);
        check(Tuning.from(v2.decode(base)).equals(Arena.BASE));
        reject(()->v1.decode(base));
        reject(()->v2.decode(base+";waveClear=true"));
        reject(()->v2.decode(base.replace("cool=100","cool=200")));
        reject(()->v2.decode(base.replace("speed=100","speed=125")));
        reject(()->v2.decode(base.replace("rate=100","rate=true")));
        reject(()->new Schema(Schema.ARENA.replace("move:percent","move:int")));
        Arena normal=first(Arena.BASE);
        check(normal.save().equals("1,80,60,200,20,0,20"));
        reject(()->normal.turn(true,true));
        check(first(new Tuning(50,100,100,100,100)).hp==90);
        check(first(new Tuning(100,200,100,100,100)).tower==50);
        check(first(new Tuning(100,100,200,100,100)).distance==400);
        check(first(new Tuning(100,100,100,50,100)).recovery==0);
        check(first(new Tuning(100,100,100,100,200)).ticks==40);
        Tuning fast=new Tuning(50,200,200,50,200);
        Arena boost=first(fast);
        check(boost.save().equals("1,90,30,800,40,0,0"));
        Arena cold=new Arena(fast,10,boost.save());
        cold.turn(true,true);
        check(cold.tower==0 && cold.hp==90 && boost.tower==30 && normal.hp==80);
        reject(()->cold.turn(false,false));
        reject(()->new Arena(fast,10,"1,100,30,999,40,0,0"));
        Arena slow=new Arena(new Tuning(150,50,50,150,50),10,null);
        for(int i=0;i<8;i++) slow.turn(false,false);
        check(slow.hp==0 && slow.tower==80);
        System.out.println("ARENA checks="+checks+" original="+normal.save()+" fast="+boost.save()+" win="+cold.save());
    }
}
