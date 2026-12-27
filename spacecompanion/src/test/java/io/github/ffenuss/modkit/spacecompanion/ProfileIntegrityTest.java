package io.github.ffenuss.modkit.spacecompanion;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ProfileIntegrityTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void schemaAndSizesRequireExactIntegers() throws Exception {
        assertEquals(1, ProfileIntegrity.positiveInteger(1));
        assertEquals(3000000000L, ProfileIntegrity.positiveInteger(3000000000L));
        for (Object value : new Object[]{null, "1", 1.5, 4294967297.0, 0, -1L, true})
            assertThrows(IOException.class, () -> ProfileIntegrity.positiveInteger(value));
    }

    @Test public void inventoryPreservesBytesAndDetectsSameLengthReplacement() throws Exception {
        File base = folder.newFile("base.apk");
        File split = folder.newFile("split.apk");
        byte[] original = new byte[131073];
        original[131072] = 42;
        Files.write(base.toPath(), original);
        Files.write(split.toPath(), new byte[]{1});
        List<String> expected = List.of(ProfileIntegrity.sha256(original) + ":131073",
                ProfileIntegrity.sha256(new byte[]{1}) + ":1");
        assertTrue(SourceIdentityPolicy.matches(expected, List.of(
                ProfileIntegrity.fileIdentity(split), ProfileIntegrity.fileIdentity(base))));
        Files.write(split.toPath(), new byte[]{2});
        assertFalse(SourceIdentityPolicy.matches(expected, List.of(
                ProfileIntegrity.fileIdentity(base), ProfileIntegrity.fileIdentity(split))));
        assertArrayEquals(original, Files.readAllBytes(base.toPath()));
    }

    @Test public void conflictingLengthsCannotReuseOneDigest() {
        String hash = "a".repeat(64);
        List<String> invalid = List.of(hash + ":1", hash + ":2");
        assertFalse(SourceIdentityPolicy.matches(invalid, invalid));
    }

    @Test public void emptyAndMissingFilesFailClosed() throws Exception {
        File empty = folder.newFile();
        assertThrows(IOException.class, () -> ProfileIntegrity.fileIdentity(empty));
        Files.delete(empty.toPath());
        assertThrows(IOException.class, () -> ProfileIntegrity.fileIdentity(empty));
    }
}
