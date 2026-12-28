# Cuttlefish 17174557 — ARM64 Linux → ARM64 Android

[Контрольный CI 52345530273](https://github.com/Ffenuss/ModKit/actions/runs/52345530273), 6a1045803a69b43164cf85d685868bd5acbbd583, [строки журнала](evidence.txt). Предыдущий [52344400835](https://github.com/Ffenuss/ModKit/actions/runs/52344400835) достиг второй стадии на 4,564 с. Это отдельный Linux ARM64 runner с QEMU TCG без /dev/kvm. Запуска внутри Android APK, физического телефона и вывода кадра здесь нет.

**Граница доверия.** U-Boot сообщает AVB 2.0, но libfs_avb вернул OK_NOT_SIGNED и VerificationError для /system и /system_dlkm. Нельзя считать цепочку доверия подтверждённой. Штатный userdebug гостевой образ продолжил запуск. Политика AVB, FRP, FBE и SELinux в тесте не переопределяется. SELinux enforcing=1 и cryptfs init_user0 завершился кодом 0. Видны onrestart Zygote. Нет доказательства стабильного framework. Тест требует Linux version, init second stage, живые процессы во время 100 с наблюдения и неизменные контрольные суммы. Ошибки AVB не входят в критерий достижения init.

## Повторение и топология

В чистом публичном одноразовом ubuntu-24.04-arm выполнить шаги [workflow](../../.github/workflows/cf-arm.yml). [Закреплённые архивы](../cf-inventory/inventory.txt) проверяются до распаковки. База Google cuttlefish-base 1.60.2 arm64 из подписанного APT, SHA-256 1f3ad04e18f95370ba70afec32896d929c1a7b046e997f2eb41d73587a9116c5. Для сборки размещается каталог runtime, отдельная временная группа cvdnetwork. Оригиналы отделены от work. assemble_cvd qemu_cli создаёт диски из work. Образы сгенерированной конфигурации могут менять хэши между прогонами. Гостевые записи QEMU уходят во временные snapshot-слои. Образы, ключи и файлы служб не экспортируются.

* [52342098797](https://github.com/Ffenuss/ModKit/actions/runs/52342098797) — штатная сборка OS и persistent (uboot_env, vbmeta, FRP, bootconfig). Для этой конфигурации android_efi_loader пуст, ARM использует официальный -bios bootloader.qemu. Отдельный EFI loader не потребовался и не проверялся.
* [52342727678](https://github.com/Ffenuss/ModKit/actions/runs/52342727678) и [52343604770](https://github.com/Ffenuss/ModKit/actions/runs/52343604770) — Failed to initialize oemlock console: -19, -19 и Failed to verify environment at 1#uboot_env. Наличие процесса secure_env с одним многопортовым контроллером оказалось недостаточно.
* В рабочей схеме 18 однопортовых VirtIO-контроллеров с OEMLock на консоли 10, VirtIO RNG из /dev/urandom, три диска, 4 vCPU, 4096 МиБ, 2D VirtIO GPU только для ранней загрузки. [Каналы secure_env](https://github.com/google/android-cuttlefish/blob/2d1688b55669b3d982b9e2f8cdce4276d6c90d73/base/cvd/cuttlefish/host/commands/run_cvd/launch/secure_env.cpp) и kernel_log_monitor обслуживаются официальными бинарниками. Сохранены выбранные сборкой guest_keymint_insecure, guest_gatekeeper_insecure, host_oemlock_secure, host_weaver_secure. Аппаратная аттестация не проверялась. Контрольные сокеты не имитируют ответы, запросы подтверждения UI и снимков не тестировались.

## Измерения

Первая стадия на 2,293 с и вторая на 4,862 с по часам ядра. Время сборки 63,37 с. Измеренные VmHWM QEMU 2186764 КиБ, secure_env 12344 КиБ, monitor 5044 КиБ. Это отдельные максимумы. На runner занято дополнительно около 25,65 ГБ между первым и последним df, включая установку зависимостей. OS-диск 17535926272 логических байта и 17535930368 байт по st_blocks. Persistent 1310720 байт. Каталог work 17324835151 логических байт и 2154708992 байта по du. Реальный расход зависит от файловой системы.

Дальше сопоставить дескрипторы и подписи vbmeta оригинала с фактическими разделами после assemble_cvd, локализовать OK_NOT_SIGNED без изменения политик. Отдельно диагностировать перезапуски Zygote, прежде чем переносить топологию на NDK.
