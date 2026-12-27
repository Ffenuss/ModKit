package io.github.ffenuss.modkit.space;

import java.util.*;
import io.github.ffenuss.modkit.space.DisplayContract.ReaderSettings;
import io.github.ffenuss.modkit.space.DisplayContract.ReaderSettings.Field;

/** Pure review only. No storage, launch intent or implicit conversion. */
public final class ReaderReview {
    public enum Status { KEEP, DOMAIN_CHANGED, RESELECT, REMOVED, ADDED, INVALID }
    public final long sourceVersion;
    public final ReaderSettings settings;
    public final Map<Field, Status> changes;

    private ReaderReview(long version, ReaderSettings old, Map<Field, Status> changes) {
        this.sourceVersion = version;
        this.settings = old;
        this.changes = Collections.unmodifiableMap(changes);
    }

    static Map<Field, Status> compare(Map<Field, Set<?>> before, Map<Field, Set<?>> after,
                                      Map<Field, Object> saved) {
        Map<Field, Status> result = new EnumMap<>(Field.class);
        for (Field field : Field.values()) {
            Set<?> old = before.get(field), next = after.get(field);
            Object value = saved.get(field);
            if (old == null && next == null && !saved.containsKey(field)) continue;
            Status status;
            if (old == null) status = saved.containsKey(field) || next.isEmpty() ? Status.INVALID : Status.ADDED;
            else if (value == null || !old.contains(value)) status = Status.INVALID;
            else if (next == null) status = Status.REMOVED;
            else if (next.isEmpty()) status = Status.INVALID;
            else if (!next.contains(value)) status = Status.RESELECT;
            else status = old.equals(next) ? Status.KEEP : Status.DOMAIN_CHANGED;
            result.put(field, status);
        }
        return result;
    }

    // Only these signed Reader builds have a known v2 declaration. Never infer
    // the old domain from arbitrary stored values or a foreign APK.
    private static Map<Field, Set<?>> domain(long version) {
        if (version != 1 && version != 2 && version != 4)
            throw new IllegalArgumentException("Неизвестная версия контракта");
        Map<Field, Set<?>> fields = new EnumMap<>(Field.class);
        fields.put(Field.THEME, new HashSet<>(ReaderSettings.THEMES));
        fields.put(Field.TEXT_SP, new HashSet<>(ReaderSettings.SIZES));
        return fields;
    }

    public static ReaderReview inspect(String label, String raw, List<String> pins,
                                       long target, String targetHash) {
        Map<Field, Set<?>> current = domain(target);
        if (pins.size() != 5 || !targetHash.equals(pins.get((int) target)))
            throw new IllegalArgumentException("Текущая сборка не подтверждена");
        if (raw.startsWith("stale|")) raw = raw.substring(6);
        for (int version : new int[]{1, 2, 4}) {
            String hash = pins.get(version);
            if (!raw.startsWith(DisplayContract.READER.identity(hash, version) + "|")) continue;
            ReaderSettings old;
            try { old = ReaderSettings.decode(label, hash, raw, version); }
            catch (IllegalArgumentException bad) {
                throw new IllegalArgumentException("Запись повреждена. Создайте новый вариант вручную.");
            }
            Map<Field, Object> values = new EnumMap<>(Field.class);
            values.put(Field.THEME, old.theme);
            values.put(Field.TEXT_SP, old.textSp);
            return new ReaderReview(version, old, compare(domain(version), current, values));
        }
        throw new IllegalArgumentException("Исходная сборка не входит в список проверенных");
    }
}
