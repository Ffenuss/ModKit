// SPDX-License-Identifier: MIT
package dev.modkit.offline;

import java.util.Map;
import static dev.modkit.offline.Rules.require;

/** One player command lasts one second. No clock or pending command is persisted. */
public final class Arena {
    public record Tuning(int incoming,int rate,int move,int cool,int speed) {
        public Tuning {
            for(int x:new int[]{incoming,rate,move,cool,speed})
                require(x>=50 && x<=200 && x%50==0,"invalid percentage");
            require(incoming<=150 && cool<=150,"invalid duration or damage");
        }
        public static Tuning from(Map<String,String> v){
            return new Tuning(Integer.parseInt(v.get("incoming")),Integer.parseInt(v.get("rate")),
                Integer.parseInt(v.get("move")),Integer.parseInt(v.get("cool")),Integer.parseInt(v.get("speed")));
        }
    }
    static final Tuning BASE=new Tuning(100,100,100,100,100);
    final Tuning rules;
    final int damage;
    Match match;
    int hp=100, tower=100, distance, ticks, charge, recovery;
    Arena(Tuning t,int damage,String saved){
        rules=t;
        require(damage>=10 && damage<=20,"shot");
        this.damage=damage;
        if(saved!=null){
            String[] parts=saved.split(",",-1);
            require(parts.length==7 && parts[0].equals("1"),"snapshot");
            hp=Integer.parseInt(parts[1]);
            tower=Integer.parseInt(parts[2]);
            distance=Integer.parseInt(parts[3]);
            ticks=Integer.parseInt(parts[4]);
            charge=Integer.parseInt(parts[5]);
            recovery=Integer.parseInt(parts[6]);
            require(hp>=0 && hp<=100 && tower>=0 && tower<=100 && distance>=0 && distance<=800 &&
                ticks>=0 && ticks<=400 && charge>=0 && charge<2000 && recovery>=0 && recovery<=60
                && saved.equals(save()),"corrupt arena");
        }
    }
    String save(){
        return "1,"+hp+","+tower+","+distance+","+ticks+","+charge+","+recovery;
    }
    boolean done(){ return hp==0 || tower==0; }
    // 20 simulation steps per simulated second, distance in half-metres.
    void turn(boolean advance,boolean pulse){
        require(!done() && (!pulse || recovery==0),"not ready");
        if(pulse){
            tower=Math.max(0,tower-30);
            recovery=40*rules.cool/100;
        }
        for(int i=0;i<rules.speed/5 && !done();i++){
            ticks++;
            if(recovery>0) recovery--;
            if(advance) distance=Math.min(800,distance+rules.move/10);
            if(match!=null) match.step(distance);
            charge+=rules.rate;
            if(charge>=2000){
                charge-=2000;
                tower=Math.max(0,tower-(match==null ? damage : match.hit(damage)));
            }
            if(tower>0 && ticks%20==0){
                int loss=distance<600?20*rules.incoming/100:0;
                hp=Math.max(0,hp-(match==null ? loss : match.incoming(loss,distance)));
            }
        }
    }
    String status(){
        return "Щит "+hp+" · башня "+tower+" · путь "+distance/2+" м\n"
            +"Время "+ticks*50+" мс · навык "+recovery*50+" мс";
    }
}
