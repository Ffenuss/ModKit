package io.github.ffenuss.modkit.spacecompanion;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;

final class ProfileIntegrity {
    private ProfileIntegrity() {}

    // JSONObject.getInt/getLong can truncate fractions or parse numeric strings.
    static long positiveInteger(Object value) throws IOException {
        if (value instanceof Integer || value instanceof Long) {
            long number = ((Number) value).longValue();
            if (number > 0) return number;
        }
        throw new IOException("Expected a positive integer");
    }

    static String fileIdentity(File file) throws Exception {
        if (!file.isFile() || file.length() <= 0) throw new IOException("Missing APK file");
        long size = file.length();
        long read = 0;
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[128 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                read += count;
                digest.update(buffer, 0, count);
            }
        }
        // Reject changes that happen during the streamed inventory.
        if (read != size || size != file.length()) throw new IOException("APK file changed during read");
        return hex(digest.digest()) + ":" + size;
    }

    static String sha256(byte[] bytes) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    static String hex(byte[] digest) {
        StringBuilder result = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            result.append(Character.forDigit((b >>> 4) & 15, 16));
            result.append(Character.forDigit(b & 15, 16));
        }
        return result.toString();
    }
}
