package io.github.ffenuss.modkit.space;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import io.github.ffenuss.modkit.space.DisplayContract.ReaderSettings;

/** Canonical UTF-8. CRC detects accidental damage only. Authority comes from OwnedSession. */
public final class ReaderFile {
    public final String name;
    public final ReaderSettings settings;

    private ReaderFile(String name, ReaderSettings settings) {
        this.name = name;
        this.settings = settings;
    }

    public static byte[] encode(String cert, String hash, long version, String name, ReaderSettings settings) {
        if (!cert.matches("[a-f0-9]{64}")) throw new IllegalArgumentException();
        String body = "modkit.reader/1|" + cert + "|" + settings.encode(name, hash, version);
        return body.getBytes(StandardCharsets.UTF_8);
    }

    public static ReaderFile read(InputStream in, String cert, String hash, long version) throws IOException {
        byte[] bytes = new byte[513];
        int n = 0;
        while (n < bytes.length) {
            int count = in.read(bytes, n, bytes.length - n);
            if (count < 0) break;
            if (count == 0) throw new IOException();
            n += count;
        }
        if (n > 512) throw new IllegalArgumentException("Размер больше 512 байт");
        String body = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes, 0, n)).toString();
        String[] fields = body.split("[|]", -1);
        if (fields.length != 7 || !"modkit.reader/1".equals(fields[0]))
            throw new IllegalArgumentException("Неизвестная схема файла");
        if (!cert.equals(fields[1])) throw new IllegalArgumentException("Другой сертификат APK");
        if (!DisplayContract.READER.identity(hash, version).equals(fields[2]))
            throw new IllegalArgumentException("Другой пакет, версия или SHA-256 APK");
        String name = fields[3];
        try {
            ReaderSettings settings = ReaderSettings.of(fields[4], Integer.valueOf(fields[5]));
            if (!Arrays.equals(Arrays.copyOf(bytes, n), encode(cert, hash, version, name, settings)))
                throw new IllegalArgumentException();
            return new ReaderFile(name, settings);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Повреждённый файл или недопустимые настройки");
        }
    }
}
