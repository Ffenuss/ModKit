package dev.modkit.scanpreview.control;
import dev.modkit.scanpreview.Schema;
public final class Reject {
    public static void main(String[] args){
        Pin p=Catalog.ALL[0];
        boolean waves=java.util.Arrays.asList("1","2","3").contains(System.getenv("WAVES"));
        if(waves){
            Pin game=Pin.lookup("dev.modkit.offline.exercise");
            if(game==null || (game.hash(2)!=null)!="3".equals(System.getenv("WAVES")))throw new AssertionError();
            if(game.hash(2)!=null && (!game.matches(2,game.cert,game.updated,game.second)
                || game.matches(2,game.cert,game.spec,game.second)
                || game.matches(2,"wrong",game.updated,game.second)))throw new AssertionError();
            Schema rules=new Schema(Schema.WAVES);
            String ok="offline/1;enabled=true;percent=150;auto=false";
            rules.decode(ok);
            for(String bad:new String[]{ok+";waveClear=true",ok.replace("150","155"),ok.replace("150","210"),
                ok.replace("auto=false","auto=true"),ok.replace("enabled=true","enabled=false"),ok.replace("/1","/2")}){
                try{rules.decode(bad);throw new AssertionError(bad);}catch(IllegalArgumentException expected){}
            }
            System.out.println("WAVES_OK no persistent action, incompatible boost, invalid range or version");
        }
        if(Catalog.ALL.length!=(waves?4:3))throw new AssertionError();
        try{Catalog.checked(p,p);throw new AssertionError();}catch(IllegalArgumentException expected){}
        for(Pin x:Catalog.ALL){
            if(Pin.lookup(x.pkg)!=x || !x.matches(1,x.cert,x.spec,x.first)
                || x.matches(2,x.cert,x.spec,x.first) || x.matches(1,"other",x.spec,x.first)
                || x.matches(1,x.cert,"wrong",x.first))throw new AssertionError();
            for(Pin y:Catalog.ALL)if(x!=y && x.matches(1,x.cert,y.spec,x.first))throw new AssertionError();
        }
        System.out.println("CATALOG_OK "+Catalog.ALL.length+" identities, duplicate, stale APK, cross-contract, signer rejected");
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