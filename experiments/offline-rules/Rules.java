// SPDX-License-Identifier: MIT
package dev.modkit.offline;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Pure domain model. Installed identity must come from the trusted catalog, never a file. */
public final class Rules {
    private Rules() {}
    public static final String GAME = "dev.modkit.offline.exercise";
    public static final String DECLARATION =
        "offline/1;damage:int:100:200:10:100:percent:enabled;" +
        "autoFight:bool:false;conflict:autoFight+damage.enabled;" +
        "waveClear:confirm:session:once";
    private static final Set<String> KEYS = new java.util.HashSet<>(java.util.Arrays.asList("damage.enabled","damage.percent","autoFight"));

    static void require(boolean condition, String reason) {
        if (!condition) throw new IllegalArgumentException(reason);
    }

    static String hex(byte[] bytes) {
        StringBuilder out=new StringBuilder();
        for (byte b:bytes) out.append(Integer.toHexString(256+(b&255)).substring(1));
        return out.toString();
    }

    public static String contractHash() { return hashSpec(DECLARATION); }
    public static String hashSpec(String spec) {
        try {
            return hex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(spec.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public record Identity(String packageId, long versionCode, String signer, String apk,
                           int contract, String declarationHash) {
        public Identity {
            require(GAME.equals(packageId) && versionCode > 0 && contract == 1,"incompatible game");
            require(contractHash().equals(declarationHash),"unknown declaration");
            for (String h : new String[]{signer,apk,declarationHash})
                require(h != null && h.matches("[0-9a-f]{64}"),"invalid digest");
        }
    }

    public record Profile(UUID id, String name, Identity game, boolean enabled,
                          int percent, boolean autoFight) {
        public Profile {
            require(id != null && game != null && name != null &&
                name.matches("[А-Яа-яЁёA-Za-z0-9 _-]{1,32}") && name.equals(name.trim()) &&
                !name.isEmpty(),"invalid profile");
            require(percent >= 100 && percent <= 200 && percent % 10 == 0,"range or step");
            require(enabled || percent == 100,"disabled multiplier must be neutral");
            require(!(enabled && autoFight),"manual multiplier conflicts with automatic training");
        }
        public int hit() { return enabled ? 10 * percent / 100 : 10; }
        public String encode() {
            return String.join("|","1",id.toString(),name,game.packageId,
                Long.toString(game.versionCode),game.signer,game.apk,Integer.toString(game.contract),
                game.declarationHash,Boolean.toString(enabled),Integer.toString(percent),
                Boolean.toString(autoFight));
        }
    }

    public static Profile create(Identity catalog, String name, Map<String,?> fields) {
        require(fields != null && KEYS.containsAll(fields.keySet()),"unknown field");
        Object enabled=fields.containsKey("damage.enabled") ? fields.get("damage.enabled") : false;
        Object percent=fields.containsKey("damage.percent") ? fields.get("damage.percent") : 100;
        Object auto=fields.containsKey("autoFight") ? fields.get("autoFight") : false;
        require(enabled instanceof Boolean && percent instanceof Integer && auto instanceof Boolean,
            "wrong type");
        return new Profile(UUID.randomUUID(),name,catalog,(Boolean)enabled,(Integer)percent,(Boolean)auto);
    }

    public static Profile read(String wire, Identity trusted, Identity installed) {
        require(wire != null && wire.length() <= 512,"wire size");
        String[] s=wire.split(Pattern.quote("|"),-1);
        require(s.length==12 && s[0].equals("1"),"schema");
        Identity identity=new Identity(s[3],Long.parseLong(s[4]),s[5],s[6],Integer.parseInt(s[7]),s[8]);
        require(identity.equals(trusted) && identity.equals(installed),"stale or foreign");
        Profile profile=new Profile(UUID.fromString(s[1]),s[2],identity,Boolean.parseBoolean(s[9]),
            Integer.parseInt(s[10]),Boolean.parseBoolean(s[11]));
        require(wire.equals(profile.encode()),"noncanonical");
        return profile;
    }

    /** No public constructor or serialization. Only the visible confirmation flow holds this. */
    public static final class Request {
        private Request() {}
    }

    /** One owner per exercise. Starting or closing a session revokes pending requests. */
    public static final class Exercise {
        private final Identity catalog;
        private Profile current;
        private Request pending;
        private int wave=1, hp=30;
        public Exercise(Identity trusted) {
            require(trusted!=null,"catalog");
            catalog=trusted;
        }
        public Exercise(Identity trusted,int wave,int hp) {
            this(trusted);
            require(wave>0 && wave<Integer.MAX_VALUE && hp>0 && hp<=30,"invalid progress");
            this.wave=wave;
            this.hp=hp;
        }
        public void close() { pending=null; current=null; }
        public void start(String wire, Identity installed, boolean consent) {
            close();
            require(consent,"launch cancelled");
            current=read(wire,catalog,installed);
        }
        public int wave() { return wave; }
        public int hp() { return hp; }
        public void tick(boolean tap) {
            require(current!=null,"inactive");
            if (tap || current.autoFight) {
                hp=Math.max(0,hp-current.hit());
                if (hp==0) next();
            }
        }
        private void next() { wave=Math.incrementExact(wave); hp=30; pending=null; }
        public Request previewClear() {
            require(current!=null,"inactive");
            pending=new Request();
            return pending;
        }
        public boolean confirm(Request request, boolean consent, Identity installed) {
            if (pending==null || request!=pending) return false;
            pending=null;
            if (!consent || !catalog.equals(installed)) return false;
            next();
            return true;
        }
    }
}
