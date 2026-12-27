package io.github.ffenuss.modkit.space;

/** Closed protocol shared with the two owned fixtures. No executable metadata. */
public enum DisplayContract {
    GAME("dev.modkit.fixture", ".ProfileGame$Configured", "textSp", "int", 28),
    READER("dev.modkit.reader", ".Reader$Configured", "theme", "enum", "night");

    public static final String META = "dev.modkit.optin.DISPLAY";
    public static final String PERMISSION = "io.github.ffenuss.modkit.test.permission.OWNED_DISPLAY";
    public final String pkg, endpoint, key, declaration;
    public final Object value;

    DisplayContract(String pkg, String suffix, String key, String type, Object value) {
        this.pkg = pkg;
        this.endpoint = pkg + suffix;
        this.key = key;
        this.value = value;
        this.declaration = "v1:1:" + key + ":" + type + ":" + value;
    }

    /** The APK chooses a default within a finite domain, never an endpoint. */
    public static Object parse(String pkg, long version, String metadata) {
        if (metadata == null || metadata.length() > 64 || version != 1)
            throw new IllegalArgumentException("Unsupported display declaration");
        String[] fields = metadata.split(":", -1);
        if (fields.length == 5 && "v1".equals(fields[0]) && "1".equals(fields[1])) {
            String raw = fields[4];
            if (GAME.pkg.equals(pkg) && GAME.key.equals(fields[2]) && "int".equals(fields[3])
                    && ("24".equals(raw) || "28".equals(raw))) return Integer.valueOf(raw);
            if (READER.pkg.equals(pkg) && READER.key.equals(fields[2]) && "enum".equals(fields[3])
                    && ("night".equals(raw) || "sepia".equals(raw))) return raw;
        }
        throw new IllegalArgumentException("Unsupported display declaration");
    }

    public String identity(String hash) {
        if (hash == null || !hash.matches("[a-f0-9]{64}")) throw new IllegalArgumentException();
        return "v1." + pkg + ".1." + hash;
    }

    public boolean accepts(String hash, String profile, Object supplied, String metadata) {
        return identity(hash).equals(profile) && parse(pkg, 1, metadata).equals(supplied);
    }
}
