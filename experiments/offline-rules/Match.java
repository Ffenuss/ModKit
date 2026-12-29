// SPDX-License-Identifier: MIT
package dev.modkit.offline;

import java.util.Map;
import static dev.modkit.offline.Rules.require;

/** Match-only rules from the canonical signed schema. No external balance. */
final class Match {
    record Policy(boolean paired,boolean training,int scoreRate,int xpRate,
                  boolean magnet,boolean twoCards,boolean freeze) {
        Policy {
            require((scoreRate==100 || scoreRate==200) && (xpRate==100 || xpRate==200),"rates");
        }
    }
    static Policy from(Map<String,String> v){
        return new Policy("Парный".equals(v.get("hit")),Boolean.parseBoolean(v.get("safe")),
            Integer.parseInt(v.get("points")),Integer.parseInt(v.get("xp")),
            Boolean.parseBoolean(v.get("magnet")),Boolean.parseBoolean(v.get("pair")),
            Boolean.parseBoolean(v.get("pause")));
    }
    static final int BARREL=1, ARMOR=2, HEAVY=4;
    final Policy policy;
    int score,xp,shots,drone=700,crystals,cards;
    Match(Policy p,String saved){
        policy=p;
        if(saved==null) return;
        String[] a=saved.split(",",-1);
        require(a.length==7 && "3".equals(a[0]),"match format");
        score=Integer.parseInt(a[1]);
        xp=Integer.parseInt(a[2]);
        shots=Integer.parseInt(a[3]);
        drone=Integer.parseInt(a[4]);
        crystals=Integer.parseInt(a[5]);
        cards=Integer.parseInt(a[6]);
        require(shots>=0 && shots<=10 && drone>=0 && drone<=700 && crystals>=0 && crystals<=7
            && score>=0 && score<=260 && xp>=0 && xp<=130 && cards>=0 && cards<=6
            && (cards&5)!=5 && Integer.bitCount(cards)<=2
            && xp>=10*Integer.bitCount(cards) && save().equals(saved),"invalid match");
    }
    String save(){ return "3,"+score+","+xp+","+shots+","+drone+","+crystals+","+cards; }
    boolean pick(int card){
        if(card!=BARREL && card!=ARMOR && card!=HEAVY) return false;
        int used=Integer.bitCount(cards);
        if(used>=(policy.twoCards?2:1) || xp<10*(used+1) || (cards&card)!=0 || ((cards|card)&5)==5)
            return false;
        cards|=card;
        return true;
    }
    private void gain(){
        score+=10*policy.scoreRate/100;
        xp+=5*policy.xpRate/100;
    }
    static int crystal(int i){ return 240+240*i; }
    void step(int distance){
        if(!policy.freeze) drone=Math.max(0,drone-5);
        for(int i=0;i<3;i++) if((crystals&(1<<i))==0 && Math.abs(crystal(i)-distance)<=(policy.magnet?260:10)){
            crystals|=1<<i;
            gain();
        }
    }
    int hit(int damage){
        shots++;
        gain();
        int bonus=(cards&BARREL)!=0?5:(cards&HEAVY)!=0?10:0;
        return (damage+bonus)*(policy.paired && shots%2==0?2:1);
    }
    int incoming(int normal,int distance){
        if(policy.training) return 0;
        int total=normal+(Math.abs(drone-distance)<=120?10:0);
        return (cards&ARMOR)!=0?total/2:total;
    }
    String summary(){
        return "Очки "+score+" · опыт "+xp+" · дрон "+drone/2+" м · карты "+Integer.bitCount(cards);
    }
}
