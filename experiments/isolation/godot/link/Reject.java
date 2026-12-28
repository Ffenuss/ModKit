package dev.modkit.scanpreview.control;
import dev.modkit.scanpreview.Schema;
public final class Reject {
    public static void main(String[] args){
        Pin p=Catalog.ALL[0];
        if(!p.matches(1,p.cert,p.spec,p.first) || p.matches(2,p.cert,p.spec,p.first)
            || p.matches(1,"wrong",p.spec,p.first) || p.matches(1,p.cert,"wrong",p.first)
            || p.matches(1,p.cert,p.spec,"wrong"))throw new AssertionError();
        Schema schema=new Schema("v3;radius:int:20,36,8:28:Радиус:Радиус цели в пикселях:Правила");
        schema.decode("v3;radius=36");
        for(String s:new String[]{"v2;radius=36","v3;radius=40","v3;radius=21","v3;other=20"}){
            try{schema.decode(s);throw new AssertionError(s);}catch(IllegalArgumentException expected){}
        }
        System.out.println("REJECT_OK certificate, version, declaration, hash, wire schema and radius");
    }
}