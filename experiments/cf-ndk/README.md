# Переносимость secure_env Cuttlefish 17174557

**Блокер запуска на Android x86_64 подтверждён.** [CI 52351152590](https://github.com/Ffenuss/ModKit/actions/runs/52351152590/job/161918856105) на 3337723e4ba0a5897b000d7fa74799e1f88a7c8a завершился ошибкой. [Журнал](evidence.txt). Проверка требует HELP_OK с признаками настоящих параметров OEMLock и Weaver. Подмена ответа или признание ENOENT успехом исключены.

## Воспроизведение

В чистом Ubuntu runner с Android SDK и KVM следовать [workflow](../../.github/workflows/cf-ndk.yml). NDK 27.2.12479018, API 35. Источники и готовые программы берутся из [AOSP 17174557](https://ci.android.com/builds/submitted/17174557/aosp_cf_arm64_only_phone-userdebug/latest). Для aosp_cf_x86_64_only_phone-userdebug и ARM64 совпадает SHA-256 manifest_17174557.xml. Ревизия [device/google/cuttlefish](https://android.googlesource.com/device/google/cuttlefish/+/2258630a0f683a875b0d84c387e9c4cddd69c406/host/commands/secure_env/) взята из этого манифеста. Архивы проверяются по закреплённым SHA-256, перечисленным в журнале. Никакие ELF не изменяются. В Git нет копий сервисов, ключей или гостевых образов. Временный тестовый APK с локальным CI-сертификатом не распространяется.

1. inventory.py проверяет ARM64 host package и пассивно читает ELF. compile.py компилирует отдельные исходные файлы и фиксирует ошибки, чтобы затем проверить альтернативный путь готового бинарника. Эти шаги не являются сборкой всего Soong target.
2. package.py выделяет x86_64 ELF и доступные в архиве зависимости. package.sh добавляет собственный минимальный NDK PIE. В одноразовом приложении без разрешений Probe.java проверяет SHA-256 установленного файла и запускает контрольную программу, затем только secure_env --help. Для теста не нужны секреты или пользовательские данные.
3. На AVD файл исполняемый, SHA-256 304daf25148aa6dc2ca3208d5f789b7d77bcb9bfff1773bb96166f5777cd6471 совпал. Контрольный PIE с /system/bin/linker64 завершился успешно. ELF CVD требует /lib64/ld-linux-x86-64.so.2, которого нет. Отсутствуют также поставляемые дистрибутивом Linux libc.so.6 и другие зависимости. ProcessBuilder получил ENOENT до входа в сервис. [Первый запуск](https://github.com/Ffenuss/ModKit/actions/runs/52350374838) дал ту же ошибку. Отдельного запрета системного разрешения тест не выявил.

## ARM64 и исходники

* ARM64 ELF d3dd54436d2b65ab08b28e90b59d8838a24ec23d9926a56df7f9cbda436cbc79 использует libc_musl.so, PT_INTERP отсутствует. У него 29 прямых зависимостей, включая четыре tpm2-tss2-*.so с нестандартными для APK именами. В архиве они есть. Причину отказа x86_64 нельзя переносить на этот ELF. ARM64 Android runtime не проверялся.
* [Android.bp](https://android.googlesource.com/device/google/cuttlefish/+/2258630a0f683a875b0d84c387e9c4cddd69c406/host/commands/secure_env/Android.bp) задаёт cc_binary_host. С одним NDK и локальными файлами OEMLock/Weaver обе ABI остановились на android-base/logging.h, common/libs/utils/result.h и common/libs/transport/channel.h. Это недостающий граф сборки AOSP, а не доказательство невозможности порта. Заголовок weaver_ta.h скомпилирован на обеих ABI. Реализация Rust libweaver_cf_ffi, TPM и KeyMint не собраны под Bionic.
* Обмен с гостем в Android APK не состоялся. [Успех Linux ARM64](../cf-arm/README.md) относится к иной среде. Не изменены AVB, FRP, KeyMint, Weaver, SELinux, FBE или проверка блокировки.

## Решение

Не переносить многогигабайтный диск в APK до подтверждения сервиса. Следующая ограниченная проверка — на доступном штатном Android ARM64 отдельно проверить возможность упаковки полного дерева зависимостей и запуска той же справки. Для поддерживаемого порта нужен отдельный Android target и сборка официальных зависимостей Cuttlefish, TPM2, Rust FFI и транспорта под Bionic. Затем проверять штатные запросы OEMLock и Weaver только на одноразовом состоянии через официальные интерфейсы. Не менять загрузчик ELF и не имитировать разрешающий ответ.

## Лицензии

Собственная контрольная программа MIT. Для [Cuttlefish](https://android.googlesource.com/device/google/cuttlefish/+/2258630a0f683a875b0d84c387e9c4cddd69c406/) действуют уведомления исходников AOSP, в частности Apache-2.0. Составной host package содержит зависимости с отдельными лицензиями, включая musl и TPM2-TSS. Манифест и журнал фиксируют использованные версии. Для распространения требуется отдельная проверка NOTICE и лицензий всех библиотек. Данный тест ничего не публикует.
