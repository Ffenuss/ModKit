import io.github.ffenuss.modkit.space.DisplayContract;
import io.github.ffenuss.modkit.space.DisplayContract.ReaderSettings;

public class ContractChecks {
    static void invalid(Runnable attempt) {
        try { attempt.run(); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid variant accepted");
    }

    static void reject(String name, long version, String text) {
        try { DisplayContract.parse(name, version, text); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError(text);
    }
    public static void main(String[] args) {
        var game = DisplayContract.GAME;
        var reader = DisplayContract.READER;
        String hash = "a".repeat(64);
        reject(game.pkg, 1, null);
        reject(game.pkg, 1, "v2:1:textSp:int:28");
        reject(game.pkg, 1, "v1:1:textSp:int:999");
        reject(game.pkg, 2, game.declaration);
        reject("example.other", 1, game.declaration);
        reject(reader.pkg, 1, game.declaration);
        if (!game.accepts(hash, game.identity(hash), 28, game.declaration) ||
                !reader.accepts(hash, reader.identity(hash), ReaderSettings.of("night", 24), reader.declaration) ||
                game.accepts(hash, reader.identity(hash), 28, game.declaration) ||
                game.accepts(hash, game.identity(hash), "28", game.declaration) ||
                reader.accepts(hash, reader.identity(hash), "other", reader.declaration) ||
                game.accepts(hash, game.identity("b".repeat(64)), 28, game.declaration)) throw new AssertionError();
        if (!Integer.valueOf(24).equals(DisplayContract.parse(game.pkg, 1, "v1:1:textSp:int:24")) ||
                !ReaderSettings.of("sepia", 30).equals(DisplayContract.parse(reader.pkg, 1, "v2:1:theme:enum:sepia:textSp:int:30")))
            throw new AssertionError();
        reject(reader.pkg, 1, "v2:1:theme:enum:night");
        reject(reader.pkg, 1, "v2:1:theme:enum:night:textSp:int:024");
        reject(reader.pkg, 1, "v2:1:theme:enum:night:textSp:string:24");
        reject(reader.pkg, 1, reader.declaration + ":extra");
        reject(reader.pkg, 1, "v2:1:theme:enum:night:theme:enum:night");
        invalid(() -> ReaderSettings.of("night", null));
        invalid(() -> ReaderSettings.of(null, 24));
        invalid(() -> ReaderSettings.of("night", "24"));
        invalid(() -> ReaderSettings.of("night", 24.0));
        invalid(() -> ReaderSettings.of("night", 999));
        invalid(() -> ReaderSettings.of("other", 30));
        var saved = ReaderSettings.of("sepia", 30);
        String raw = saved.encode("Книга", hash);
        if (!saved.equals(ReaderSettings.decode("Книга", hash, raw))) throw new AssertionError();
        invalid(() -> ReaderSettings.decode("Книга", "b".repeat(64), raw));
        invalid(() -> ReaderSettings.decode("Чужой", hash, raw));
        invalid(() -> ReaderSettings.decode("Книга", hash, raw.replace("sepia", "night")));
        invalid(() -> ReaderSettings.decode("Книга", hash, raw.substring(0, raw.length()-1)));
        invalid(() -> ReaderSettings.decode("Книга", hash, raw.replace("v2.", "v1.")));
        invalid(() -> ReaderSettings.decode("Книга", hash, "stale"));
        invalid(() -> saved.encode("bad|name", hash));
        if (reader.accepts(hash, game.identity(hash), saved, reader.declaration)) throw new AssertionError();
        String updated = "v2:2:theme:enum:night:textSp:int:24";
        String hash2 = "b".repeat(64);
        reject(reader.pkg, 2, reader.declaration);
        reject(reader.pkg, 3, "v3:3:unknown:enum:night");
        invalid(() -> ReaderSettings.decode("Книга", hash, raw, 2));
        invalid(() -> ReaderSettings.decode("Книга", hash2, raw, 2));
        if (reader.accepts(hash2, reader.identity(hash), saved, updated, 2) ||
                !reader.accepts(hash2, reader.identity(hash2, 2), saved, updated, 2) ||
                !saved.equals(ReaderSettings.decode("Книга", hash2, saved.encode("Книга", hash2, 2), 2)))
            throw new AssertionError("Updated identity mismatch");
        System.out.println("PASS 41 contract and variant checks");
    }
}
