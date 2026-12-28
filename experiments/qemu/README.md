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

## Linux внутри Android — проверено

[CI 52242302385](https://github.com/Ffenuss/ModKit/actions/runs/52242302385), код 7d5944a1dedf2086dbfe8568f86a01710518a7bd. Ubuntu x86_64 → внешний Android Emulator API 35 x86_64 → приложение UID 10148 → два процесса QEMU 9.2 TCG virt Cortex-A53 → Linux 6.12.19 AArch64. Оба хостовых ABI слинкованы. ARM64 телефона не проверяли. APK с временной подписью только для теста, без разрешений, публикации и загрузки образов извне.

После прежней проверки PL011 приложение запускает одновременно два Linux с отдельными raw-дисками по 1 048 576 байт. [Собственный PID 1](init.c) получает цифру 1–9 через ttyAMA0, хранит её в RAM, пишет квадрат в первый байт /dev/vda и вызывает fsync. Команда ? читает состояние. Нет shell или сетевого интерфейса для команд. Оба процесса останавливаются и создаются заново с теми же файлами. Приложение сверяет содержимое дисков после обеих остановок, затем удаляет только временные копии данного прогона.

| Гость | До READY, мс | Свободно в госте, КиБ | RAM и диск при чтении |
|---|---:|---:|---|
| A | 553 | 117792 | 0,0 → 7,49 |
| B | 573 | 119124 | 0,0 → 4,16 |
| A после рестарта | 620 | 118244 | 0,49 |
| B после рестарта | 620 | 117512 | 0,16 |

128 МиБ на экземпляр, sysinfo totalram 123948 КиБ у каждого. Замер от создания объекта Guest до чтения READY приложением, последовательный опрос может завышать время B. Одна серия. Нет измерений PSS хоста, дисковой ФС, перезагрузки телефона или изоляции от злонамеренного кода. Оба процесса работают под одним UID. Android framework, ART, графика и гостевые APK не запускались.

### Повторение Linux

После bash build.sh x86_64 из каталога эксперимента на Ubuntu установить gcc-aarch64-linux-gnu libc6-dev-arm64-cross flex bison bc libssl-dev libelf-dev. Выполнить bash linux.sh, затем bash package.sh с окружением ниже. Из корня запустить bash experiments/qemu/probe.sh только на одноразовом эмуляторе API 35 x86_64. [linux.sh](linux.sh) проверяет архив kernel.org по [Buildroot 2025.02](https://github.com/buildroot/buildroot/blob/2025.02/linux/linux.hash), генерирует .config из tinyconfig и собирает Image и CPIO собственным списком файлов. Используется gen_init_cpio из того же дерева. В CI gcc-aarch64-linux-gnu 4:15.2.0-5ubuntu1, libc6-dev-arm64-cross 2.43-2ubuntu2cross1. Инструменты хоста и одноразовая подпись меняются.

[Linux COPYING и LICENSES](https://git.kernel.org/pub/scm/linux/kernel/git/stable/linux.git/tree/COPYING?h=v6.12.19) остаются в исходном дереве, ядро GPL-2.0-only с правилами Linux-syscall-note для UAPI. Собственный init.c GPL-2.0-only, статическая glibc [LGPL и дополнительные условия](https://sourceware.org/git/?p=glibc.git;a=blob;f=LICENSES). Перед распространением сохранить точные исходники зависимостей, уведомления и возможность перелинковки. Бинарный комплект не распространяется.

Размеры в байтах и SHA-256 прогона:

```
3504136 assets/Image
 598528 assets/init.cpio
 597920 init
97f106a8c9d784499c12130b579e89849886e8a74d7329d6275fd7c27138c4c8  assets/Image
bc5d2216cea426a02aa748bf1a9fc98f1290fa61dd323bb2c4c7f783cef6e43e  assets/init.cpio
d5ddabaf550bf3d1ebb3aafdebb2156c50d8ee8f31f24d4c2eb63c48c0a36a9e  init
091cab18773e06f3e994cd1ca17b5392eec77e009cc6759670fdb9c1139b697d  linux-6.12.19/.config
fcd4a07ab3efd8d80bffba708f128c6f064331d3a73fe3594f045a18e22db2f5  assets/guest.bin
5b42cfdd5aef984ab2a0f056d5477fc2a635b77bc7dd36d98d8028ec8d4aadc3  lib/x86_64/libqemu.so
7332532 probe.apk
5057de5446541ab52bba9579ca658e31fa57f0e23692017a59db3b37c002aa05  probe.apk
```

Следующий системный критерий — файловая система с неизменяемой основой и отдельными записываемыми слоями, проверка перезапуска хоста и измерение его PSS. Возможность выполнения Android-приложения потребует отдельной проверки.

## Исторический тест 94be976 — исполнение подтверждено на Android 15 x86_64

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

## Исходный план до Linux (пункт 2 частично выполнен выше)

1. Упаковать отдельно ARM64 ELF и повторить протокол на разрешённом физическом устройстве. Измерить память и проверить завершение процессов при остановке хоста.
2. На уже проверенном x86_64 пути собрать закреплённое открытое ядро Linux для virt и собственный initramfs с минимальным init. Проверить загрузку, команды и раздельные дисковые слои до добавления графики.
3. Android потребует совместимых ядра, DT, boot/vendor/system, init, SELinux, ART, zygote, SurfaceFlinger, HAL графики, ввода и звука. Гостевой ARM64 требует ARM64-библиотек игры. x86_64 хоста их не заменяет, для игры только x86_64 потребуется другая сборка игры или x86_64-softmmu с подходящим гостем.
4. [virtio-gpu](https://www.qemu.org/docs/master/system/devices/virtio/virtio-gpu.html) требует гостевого драйвера и вывода на Android Surface. Программный рендеринг плюс TCG могут сделать игру непрактичной. Ускорение GLES/Vulkan не доказано. Три RGBA-буфера 1920×1080 требуют около 23.7 МиБ. При условных 2 ГиБ RAM на гостя два экземпляра запрашивают 4 ГиБ до расходов TCG и графики. Диск — общая база только для чтения плюс изменяемые слои. Измерять PSS, время загрузки, рост диска, p95 времени кадра и нагрев на телефоне до вывода об игровой пригодности.

[Карта правил и профиль APK](OFFLINE-PROFILES.md)
