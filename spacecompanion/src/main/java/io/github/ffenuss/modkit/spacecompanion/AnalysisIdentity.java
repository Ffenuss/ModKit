package io.github.ffenuss.modkit.spacecompanion;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;

/** Interoperable with ModKit ArtifactIdentity for uniquely named APK members. */
final class AnalysisIdentity {
    private AnalysisIdentity() {}

    static String combine(Map<String, String> files) throws Exception {
        if (files.isEmpty()) throw new IllegalArgumentException("Empty APK set");
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (Map.Entry<String, String> item : new TreeMap<>(files).entrySet()) {
            String name = item.getKey();
            String fingerprint = item.getValue();
            if (name.isEmpty() || name.contains("/") || name.indexOf(0) >= 0 ||
                    !fingerprint.matches("[0-9a-f]{64}:[1-9][0-9]{0,18}"))
                throw new IllegalArgumentException("Invalid APK member");
            String sha = fingerprint.substring(0, 64);
            if (files.size() == 1) return sha;
            digest.update(name.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(sha.getBytes(StandardCharsets.US_ASCII));
            digest.update((byte) 0);
            digest.update(fingerprint.substring(65).getBytes(StandardCharsets.US_ASCII));
            digest.update((byte) 0);
        }
        byte[] bytes = digest.digest();
        StringBuilder out = new StringBuilder(64);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >>> 4) & 15, 16));
            out.append(Character.forDigit(b & 15, 16));
        }
        return out.toString();
    }
}
