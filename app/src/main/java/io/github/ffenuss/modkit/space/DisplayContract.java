package io.github.ffenuss.modkit.space;

/** Closed protocol shared with the two owned fixtures. No executable metadata. */
public enum DisplayContract {
    GAME("dev.modkit.guide.game", ".ProfileGame$Configured", "textSp", "int", 28),
    READER("dev.modkit.guide.reader", ".Reader$Configured", "theme", "enum", "night");

    public static final String META = "dev.modkit.optin.DISPLAY";
    public static final String PERMISSION = "io.github.ffenuss.modkit.guide.permission.OWNED_DISPLAY";
    public final String pkg, endpoint, key, declaration;
    public final Object value;

    DisplayContract(String pkg, String suffix, String key, String type, Object value) {
        this.pkg = pkg;
        this.endpoint = pkg + suffix;
        this.key = key;
        this.value = value;
        this.declaration = key.equals("theme") ? "v2:1:theme:enum:night:textSp:int:24"
                : "v1:1:" + key + ":" + type + ":" + value;
    }

    /** The APK chooses a default within a finite domain, never an endpoint. */
    public static Object parse(String pkg, long version, String metadata) {
        if (metadata == null || metadata.length() > 64 || version < 1 || version > 4)
            throw new IllegalArgumentException("Unsupported display declaration");
        if (READER.pkg.equals(pkg)) return ReaderSettings.parse(metadata, version);
        if (version != 1) throw new IllegalArgumentException();
        String[] fields = metadata.split(":", -1);
        if (fields.length == 5 && "v1".equals(fields[0]) && "1".equals(fields[1])) {
            String raw = fields[4];
            if (GAME.pkg.equals(pkg) && GAME.key.equals(fields[2]) && "int".equals(fields[3])
                    && ("24".equals(raw) || "28".equals(raw))) return Integer.valueOf(raw);
        }
        throw new IllegalArgumentException("Unsupported display declaration");
    }

    public String identity(String hash) { return identity(hash, 1); }

    public String identity(String hash, long version) {
        if (version != 1 && !(this == READER && (version == 2 || version == 4)))
            throw new IllegalArgumentException("Unsupported package version");
        if (hash == null || !hash.matches("[a-f0-9]{64}")) throw new IllegalArgumentException();
        return (this == READER ? "v2." : "v1.") + pkg + "." + version + "." + hash;
    }

    public boolean accepts(String hash, String profile, Object supplied, String metadata) {
        return accepts(hash, profile, supplied, metadata, 1);
    }

    public boolean accepts(String hash, String profile, Object supplied, String metadata, long version) {
        Object defaults = parse(pkg, version, metadata);
        return identity(hash, version).equals(profile) && (this == READER
                ? supplied instanceof ReaderSettings : defaults.equals(supplied));
    }

    /** Both controls are required. No implicit conversions or unknown fields. */
    public static final class ReaderSettings {
        public enum Field { THEME, TEXT_SP }
        public static final java.util.List<String> THEMES = java.util.Collections.unmodifiableList(
                java.util.Arrays.asList("night", "sepia"));
        public static final java.util.List<Integer> SIZES = java.util.Collections.unmodifiableList(
                java.util.Arrays.asList(24, 30));
        public final String theme;
        public final int textSp;
        private ReaderSettings(String theme, int size) { this.theme = theme; textSp = size; }
        public static ReaderSettings of(Object theme, Object size) {
            if (!(theme instanceof String) || !(size instanceof Integer) || !THEMES.contains(theme) || !SIZES.contains(size))
                throw new IllegalArgumentException("Invalid reader parameters");
            return new ReaderSettings((String) theme, (Integer) size);
        }
        public java.util.List<Field> controls() {
            return java.util.Arrays.asList(Field.THEME, Field.TEXT_SP);
        }
        static ReaderSettings parse(String declaration, long version) {
            String[] fields = declaration.split(":", -1);
            if (fields.length != 8 || !"v2".equals(fields[0]) || version == 3 || !Long.toString(version).equals(fields[1])
                    || !"theme".equals(fields[2]) || !"enum".equals(fields[3])
                    || !"textSp".equals(fields[5]) || !"int".equals(fields[6])
                    || !("24".equals(fields[7]) || "30".equals(fields[7])))
                throw new IllegalArgumentException("Invalid reader declaration");
            return of(fields[4], Integer.valueOf(fields[7]));
        }
        @Override public boolean equals(Object obj) {
            if (!(obj instanceof ReaderSettings)) return false;
            ReaderSettings other = (ReaderSettings) obj;
            return theme.equals(other.theme) && textSp == other.textSp;
        }
        @Override public int hashCode() { return theme.hashCode() * 31 + textSp; }

        // Detect accidental local corruption. APK pins and signature permission
        // are checked separately and remain the authorization boundary.
        public String encode(String name, String hash) { return encode(name, hash, 1); }
        public String encode(String name, String hash, long version) {
            if (!name.matches("[\\p{L}\\p{N} _-]{1,32}") || name.trim().isEmpty())
                throw new IllegalArgumentException("Invalid name");
            String body = READER.identity(hash, version) + "|" + name + "|" + theme + "|" + textSp;
            java.util.zip.CRC32 crc = new java.util.zip.CRC32();
            crc.update(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return body + "|" + Long.toHexString(crc.getValue());
        }
        public static ReaderSettings decode(String name, String hash, String record) {
            return decode(name, hash, record, 1);
        }
        public static ReaderSettings decode(String name, String hash, String record, long version) {
            if (record == null || record.length() > 256) throw new IllegalArgumentException();
            String[] fields = record.split("[|]", -1);
            if (fields.length != 5) throw new IllegalArgumentException();
            ReaderSettings value = of(fields[2], Integer.valueOf(fields[3]));
            if (!value.encode(name, hash, version).equals(record)) throw new IllegalArgumentException();
            return value;
        }
    }
}
