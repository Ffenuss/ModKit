// SPDX-License-Identifier: MIT
package dev.modkit.offline;

import java.util.Map;
import java.nio.file.*;
import static dev.modkit.offline.Rules.*;

public final class Check {
    private static final Identity TRUSTED=new Identity(GAME,1,"a".repeat(64),"b".repeat(64),1,contractHash());
    private static final Identity UPDATE=new Identity(GAME,2,TRUSTED.signer(),"c".repeat(64),1,contractHash());
    private static int checks;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("check "+(checks+1));
        checks++;
    }
    private static void reject(Runnable task) {
        try { task.run(); } catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError("accepted invalid input");
    }
    static Profile manual(int percent) {
        return create(TRUSTED,"Ручная атака",Map.of("damage.enabled",true,"damage.percent",percent));
    }
    public static void main(String[] args) throws Exception {
        Path file=Path.of(args[0]);
        Exercise game=new Exercise(TRUSTED);
        if (args[1].equals("restart")) {
            String saved=Files.readString(file);
            game.start(saved,TRUSTED,true);
            check(game.wave()==1 && game.hp()==30 && !game.confirm(null,true,TRUSTED));
            game.tick(true);
            check(game.wave()==1 && game.hp()==15);
            System.out.println("Fresh JVM: no automatic clear, manual hit 15; checks="+checks);
            return;
        }
        Profile base=create(TRUSTED,"Оригинал",Map.of());
        Profile boosted=manual(150);
        Profile auto=create(TRUSTED,"Тренировка",Map.of("autoFight",true));
        String wire=boosted.encode();
        check(read(wire,TRUSTED,TRUSTED).equals(boosted));
        check(manual(100).hit()==10 && manual(200).hit()==20);
        for (int n:new int[]{-1,90,105,201,Integer.MAX_VALUE}) reject(()->manual(n));
        reject(()->create(TRUSTED,"A",Map.of("damage.percent",150)));
        reject(()->create(TRUSTED,"A",Map.of("damage.enabled",true,"autoFight",true)));
        reject(()->create(TRUSTED,"A",Map.of("autoFight","true")));
        reject(()->create(TRUSTED,"A",Map.of("damage.percent",150.0)));
        reject(()->create(TRUSTED,"A",Map.of("waveClear",true)));
        reject(()->create(TRUSTED,"A|B",Map.of()));
        for (String bad:new String[]{wire+"|waveClear",wire.substring(2),"2"+wire.substring(1),
             wire.replace("|150|","|151|"),wire.replace("|true|","|yes|"),
             wire.replace(GAME,"foreign"),wire.replace(TRUSTED.signer(),"e".repeat(64)),
             wire.replace(TRUSTED.apk(),"f".repeat(64)),wire.replace(contractHash(),"0".repeat(64)),
             wire.replace("|1|"+contractHash(),"|2|"+contractHash()),"x".repeat(513)})
            reject(()->read(bad,TRUSTED,TRUSTED));
        reject(()->game.start(wire,UPDATE,true));
        reject(()->game.start(wire,TRUSTED,false));
        reject(()->game.tick(true));
        Exercise original=new Exercise(TRUSTED), training=new Exercise(TRUSTED);
        original.start(base.encode(),TRUSTED,true);
        training.start(auto.encode(),TRUSTED,true);
        game.start(wire,TRUSTED,true);
        for(int i=0;i<2;i++) { original.tick(true); game.tick(true); training.tick(false); }
        check(original.wave()==1 && original.hp()==10);
        check(game.wave()==2 && game.hp()==30);
        check(training.wave()==1 && training.hp()==10);
        training.tick(false);
        check(training.wave()==2);
        System.out.println("Two taps: base HP 10, 150% wave 2. Three idle ticks: auto wave 2");
        Request cancelled=game.previewClear();
        check(!game.confirm(cancelled,false,TRUSTED) && !game.confirm(cancelled,true,TRUSTED));
        Request stale=game.previewClear();
        check(!game.confirm(stale,true,UPDATE) && !game.confirm(stale,true,TRUSTED));
        Request replaced=game.previewClear(), live=game.previewClear();
        check(!game.confirm(replaced,true,TRUSTED) && game.wave()==2);
        check(game.confirm(live,true,TRUSTED) && game.wave()==3);
        check(!game.confirm(live,true,TRUSTED) && game.wave()==3);
        Request pending=game.previewClear();
        game.close();
        game.start(wire,TRUSTED,true);
        check(!game.confirm(pending,true,TRUSTED) && game.wave()==3);
        Request previousWave=game.previewClear();
        game.tick(true); game.tick(true);
        check(!game.confirm(previousWave,true,TRUSTED) && game.wave()==4);
        check(original.hp()==10 && training.wave()==2);
        check(!wire.contains("waveClear") && wire.equals(boosted.encode()));
        Files.writeString(file,wire,StandardOpenOption.CREATE_NEW);
        System.out.println("Consent, replay, range, schema, identity, isolation: checks="+checks);
    }
}
