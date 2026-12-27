import io.github.ffenuss.modkit.space.DisplayContract;
public class ContractChecks {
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
                !reader.accepts(hash, reader.identity(hash), "night", reader.declaration) ||
                game.accepts(hash, reader.identity(hash), 28, game.declaration) ||
                game.accepts(hash, game.identity(hash), "28", game.declaration) ||
                reader.accepts(hash, reader.identity(hash), "other", reader.declaration) ||
                game.accepts(hash, game.identity("b".repeat(64)), 28, game.declaration)) throw new AssertionError();
        if (!Integer.valueOf(24).equals(DisplayContract.parse(game.pkg, 1, "v1:1:textSp:int:24")) ||
                !"sepia".equals(DisplayContract.parse(reader.pkg, 1, "v1:1:theme:enum:sepia")))
            throw new AssertionError();
        System.out.println("PASS 14 contract checks");
    }
}
