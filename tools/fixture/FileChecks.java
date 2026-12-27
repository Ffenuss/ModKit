import io.github.ffenuss.modkit.space.ReaderFile;
import io.github.ffenuss.modkit.space.DisplayContract.ReaderSettings;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class FileChecks {
    static String cert = "a".repeat(64), hash = "b".repeat(64);
    static ReaderFile read(byte[] data) throws IOException {
        return ReaderFile.read(new ByteArrayInputStream(data), cert, hash, 1);
    }
    static void reject(byte[] data) throws IOException {
        try { read(data); throw new AssertionError(); }
        catch (IllegalArgumentException | java.nio.charset.CharacterCodingException expected) {}
    }
    public static void main(String[] args) throws Exception {
        ReaderSettings value = ReaderSettings.of("sepia", 30);
        byte[] data = ReaderFile.encode(cert, hash, 1, "Вариант 1", value);
        ReaderFile file = read(data);
        if (!file.name.equals("Вариант 1") || !value.equals(file.settings)) throw new AssertionError();
        reject(new byte[513]);
        reject(new byte[]{-1});
        reject(ReaderFile.encode(hash, hash, 1, file.name, value));
        reject(ReaderFile.encode(cert, cert, 1, file.name, value));
        reject(ReaderFile.encode(cert, hash, 2, file.name, value));
        String s = new String(data, StandardCharsets.UTF_8);
        for (String bad : new String[]{s+"|extra", s+"\n", s.replace("/1","/2"),
                s.replace("reader.", "other."), s.replace("30|","99|"), s.replace("sepia","night"),
                s.replace("sepia|",""), s.replace("Вариант","../")})
            reject(bad.getBytes(StandardCharsets.UTF_8));
        System.out.println("ReaderFile round trip and 13 refusals passed");
    }
}
