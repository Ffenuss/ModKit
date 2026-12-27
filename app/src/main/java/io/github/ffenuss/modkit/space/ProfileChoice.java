package io.github.ffenuss.modkit.space;

/** Never infer a work profile from a count. A single candidate still needs Android authorization. */
public final class ProfileChoice {
    private ProfileChoice() {}
    public static String previewReason(int others) {
        if (others == 1) return null;
        if (others == 0) return "Нет видимого рабочего профиля. Здесь можно проверить приложение и посмотреть пример без изменений. Создавать профиль не нужно.";
        return "Android показывает несколько других профилей. Тип и разрешение не подтверждены. Переход отключён. Доступен только пример.";
    }
}
