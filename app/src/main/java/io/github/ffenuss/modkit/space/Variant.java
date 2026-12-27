package io.github.ffenuss.modkit.space;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import io.github.ffenuss.modkit.space.DisplayContract.ReaderSettings;

/** Two closed contract formats. Preserve Reader's existing local and portable bytes. */
public final class Variant {
    public final String name, hash;
    public final long version;
    public final ReaderSettings reader;
    public final boolean expired;

    private Variant(String name, String hash, long version, ReaderSettings reader, boolean expired) {
        this.name = name;
        this.hash = hash;
        this.version = version;
        this.reader = reader;
        this.expired = expired;
    }

    public static String game(String name, String hash, long version) {
        if (!name.matches("[\\p{L}\\p{N} _-]{1,32}") || name.trim().isEmpty()) throw new IllegalArgumentException();
        String body = DisplayContract.GAME.identity(hash, version) + "|" + name + "|textSp|28";
        CRC32 crc = new CRC32();
        crc.update(body.getBytes(StandardCharsets.UTF_8));
        return body + "|" + Long.toHexString(crc.getValue());
    }

    public String renamed(String label) {
        return (expired ? "stale|" : "") + (reader == null ? game(label, hash, version) : reader.encode(label, hash, version));
    }

    public static Variant parse(DisplayContract app, String name, String record) {
        if (record.length() > 262) throw new IllegalArgumentException();
        boolean stale = record.startsWith("stale|");
        String raw = stale ? record.substring(6) : record;
        String id = raw.split("[|]", 2)[0];
        int last = id.lastIndexOf('.');
        if (last < 2) throw new IllegalArgumentException();
        String hash = id.substring(last + 1);
        long code = Long.parseLong(id.substring(id.lastIndexOf('.', last - 1) + 1, last));
        Variant v = new Variant(name, hash, code, app == DisplayContract.READER ?
                ReaderSettings.decode(name, hash, raw, code) : null, stale);
        if (!record.equals(v.renamed(name))) throw new IllegalArgumentException();
        return v;
    }

    public byte[] export(String cert, String digest, long code) {
        if (expired || !hash.equals(digest) || version != code || !cert.matches("[a-f0-9]{64}"))
            throw new IllegalArgumentException();
        if (reader != null) return ReaderFile.encode(cert, hash, version, name, reader);
        return ("modkit.game/1|" + cert + "|" + renamed(name)).getBytes(StandardCharsets.UTF_8);
    }

    public static Variant read(DisplayContract app, InputStream in, String cert, String hash, long code) throws IOException {
        if (app == DisplayContract.READER) {
            ReaderFile file = ReaderFile.read(in, cert, hash, code);
            return new Variant(file.name, hash, code, file.settings, false);
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (int b; (b = in.read()) != -1;) {
            if (bytes.size() == 512) throw new IllegalArgumentException("Размер больше 512 байт");
            bytes.write(b);
        }
        byte[] data = bytes.toByteArray();
        String[] fields = new String(data, StandardCharsets.UTF_8).split("[|]", -1);
        if (fields.length != 7 || !"modkit.game/1".equals(fields[0])) throw new IllegalArgumentException("Неизвестная схема игры");
        if (!cert.equals(fields[1])) throw new IllegalArgumentException("Другой сертификат APK");
        if (!DisplayContract.GAME.identity(hash, code).equals(fields[2])) throw new IllegalArgumentException("Игра обновлена или APK отличается");
        Variant v = new Variant(fields[3], hash, code, null, false);
        if (!Arrays.equals(data, v.export(cert, hash, code))) throw new IllegalArgumentException("Повреждённый вариант игры");
        return v;
    }
}
