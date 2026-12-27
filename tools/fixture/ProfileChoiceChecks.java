import io.github.ffenuss.modkit.space.ProfileChoice;

public class ProfileChoiceChecks {
    public static void main(String[] args) {
        if (!ProfileChoice.previewReason(0).contains("Нет видимого") ||
                ProfileChoice.previewReason(1) != null ||
                !ProfileChoice.previewReason(2).contains("Переход отключён") ||
                !ProfileChoice.previewReason(3).contains("только пример")) throw new AssertionError();
        System.out.println("PASS no visible peer and ambiguous profile decisions");
    }
}
