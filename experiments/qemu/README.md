# QEMU system → Android NDK

Цель первого барьера — получить ELF для Android с гостевой машиной AArch64 virt, TCG без KVM, без загрузки гостевых образов из сети. Ubuntu служит только средой кросс-компиляции. Android API 29 — целевой уровень NDK. Скрипт сборки не запускает ELF на Ubuntu. Отдельный шаг проверяет исполнение внутри Android.

## Повторение

Чистая копия на Linux x86_64 с Android SDK, gcc, make, git, curl, tar, pkg-config и Python 3. Путь ANDROID_HOME абсолютный. Для каждого повторения нужен новый каталог сборки.

```sh
cd experiments/qemu
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "ndk;27.2.12479018"
python3 -m venv .tools
. .tools/bin/activate
pip install meson==1.5.2 ninja==1.11.1.1 packaging==24.2
bash build.sh aarch64
bash build.sh x86_64
```

Запускать последние две команды независимо. См. [workflow](../../.github/workflows/qemu-ndk.yml), [SHA-256 архивов](sources), [сборку](build.sh). GLib использует proxy-libintl по закреплённому коммиту. libfdt собирается отдельно из dtc. Образ ubuntu-latest и системные инструменты плавающие, побитовая воспроизводимость не заявлена.

[QEMU 9.2.0](https://github.com/qemu/qemu/blob/v9.2.0/LICENSE) распространяется под GPLv2 с условиями отдельных файлов. До распространения связанного APK нужны проверка совместимости лицензий всего модуля, уведомления, соответствующие исходники и инструкции пересборки, включая условия статической линковки GLib (LGPL). Проверить также proxy-libintl, libffi, PCRE2 и libfdt. Этот срез не распространяет бинарники. Перед работой с гостями нужна актуальная поддерживаемая версия с исправлениями безопасности.

## Исполнение подтверждено на Android 15 x86_64

[CI 52237884291](https://github.com/Ffenuss/ModKit/actions/runs/52237884291), 914dbbc. Meson проверил shm_open и shm_unlink с sys/mman.h и доступной librt. Обе функции отсутствуют на обоих ABI. Исключён только hostmem-shm.c. Обе линковки успешны, интерпретатор /system/bin/linker64, NEEDED libz.so, libm.so и libc.so.

[CI 52238734842](https://github.com/Ffenuss/ModKit/actions/runs/52238734842), 94be976. Повторная сборка обоих ABI успешна. Только для x86_64 — временно подписанный APK без запрошенных разрешений, установленный в одноразовый Android Emulator API 35. KVM доступен внешнему эмулятору на Ubuntu. Внутри Android обычное приложение запускает два процесса QEMU из установленного nativeLibraryDir под одним UID приложения, без root. libqemu.so — упакованный исполняемый ELF. Никакого запуска ELF из записываемой директории. Файл guest.bin читается как данные для QEMU. Машина virt, cortex-a53, 128 МиБ на экземпляр, tcg,split-wx=on, нет сети, дисков или дисплея.

Для повторения после сборки x86_64 нужны platform android-35, build-tools 35.0.0, JDK, zip и пустой RUNNER_TEMP для временного ключа. Из experiments/qemu выполнить bash package.sh. Затем из корня репозитория на чистом одноразовом эмуляторе API 35 x86_64 выполнить bash experiments/qemu/probe.sh. Тест предназначен только для CI.

Собственный [guest.S](guest.S) работает без ОС, принимает команды через PL011. S записывает следующий байт в RAM, G читает его. Фрагмент журнала:

```
app uid=10148
B boot -> R
A boot -> R
A S7 -> K
B S4 -> K
B G -> 4
A G -> 7
A2 boot -> R
A2 G -> 0
B G -> 4
PASS
```

SHA-256 гостя fcd4a07ab3efd8d80bffba708f128c6f064331d3a73fe3594f045a18e22db2f5. SHA-256 упакованного x86_64 ELF 44e4057c5ef7d02ca1bfd2784d89228cd909b520649714106db285baa03a75d8.

Подтверждены команды и раздельная RAM при пересоздании A с работающим B. Это не проверка защищённости от вредоносного гостя, отдельных Android UID или постоянных сохранений. Физический ARM64, API 29 во время исполнения, Linux, Android внутри QEMU, графика и игры не проверены. Сборка с временным ключом не распространяется.

## История первого барьера

[CI 52237153433](https://github.com/Ffenuss/ModKit/actions/runs/52237153433), commit 0259001668cda53a21936fbf714de83208c449cd. Оба задания aarch64 и x86_64 проверили пять SHA-256, собрали GLib, обнаружили fdt и дошли до компиляции QEMU. Оба остановлены на libcommon.a.p/backends_hostmem-shm.c.o.

```
backends/hostmem-shm.c:64:10: error: call to undeclared function 'shm_open'
backends/hostmem-shm.c:76:5: error: call to undeclared function 'shm_unlink'
```

[Meson](https://github.com/qemu/qemu/blob/v9.2.0/backends/meson.build) включает [этот backend](https://github.com/qemu/qemu/blob/v9.2.0/backends/hostmem-shm.c) по общей платформенной ветке. Заголовки NDK для указанных целей не объявляют требуемые функции POSIX. Проверка функций устранила этот барьер в 914dbbc.

## Следующие ворота

1. Упаковать отдельно ARM64 ELF и повторить протокол на разрешённом физическом устройстве. Измерить память и проверить завершение процессов при остановке хоста.
2. На уже проверенном x86_64 пути собрать закреплённое открытое ядро Linux для virt и собственный initramfs с минимальным init. Проверить загрузку, команды и раздельные дисковые слои до добавления графики.
3. Android потребует совместимых ядра, DT, boot/vendor/system, init, SELinux, ART, zygote, SurfaceFlinger, HAL графики, ввода и звука. Гостевой ARM64 требует ARM64-библиотек игры. x86_64 хоста их не заменяет, для игры только x86_64 потребуется другая сборка игры или x86_64-softmmu с подходящим гостем.
4. [virtio-gpu](https://www.qemu.org/docs/master/system/devices/virtio/virtio-gpu.html) требует гостевого драйвера и вывода на Android Surface. Программный рендеринг плюс TCG могут сделать игру непрактичной. Ускорение GLES/Vulkan не доказано. Три RGBA-буфера 1920×1080 требуют около 23.7 МиБ. При условных 2 ГиБ RAM на гостя два экземпляра запрашивают 4 ГиБ до расходов TCG и графики. Диск — общая база только для чтения плюс изменяемые слои. Измерять PSS, время загрузки, рост диска, p95 времени кадра и нагрев на телефоне до вывода об игровой пригодности.

[Карта правил и профиль APK](OFFLINE-PROFILES.md)
