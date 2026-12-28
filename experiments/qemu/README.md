# QEMU system → Android NDK

Цель первого барьера — получить ELF для Android с гостевой машиной AArch64 virt, TCG без KVM, без загрузки гостевых образов из сети. Ubuntu служит только средой кросс-компиляции. Android API 29 — целевой уровень NDK. Скрипт не запускает ELF на хосте.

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

## Результат

[CI 52237153433](https://github.com/Ffenuss/ModKit/actions/runs/52237153433), commit 0259001668cda53a21936fbf714de83208c449cd. Оба задания aarch64 и x86_64 проверили пять SHA-256, собрали GLib, обнаружили fdt и дошли до компиляции QEMU. Оба остановлены на libcommon.a.p/backends_hostmem-shm.c.o.

```
backends/hostmem-shm.c:64:10: error: call to undeclared function 'shm_open'
backends/hostmem-shm.c:76:5: error: call to undeclared function 'shm_unlink'
```

[Meson](https://github.com/qemu/qemu/blob/v9.2.0/backends/meson.build) включает [этот backend](https://github.com/qemu/qemu/blob/v9.2.0/backends/hostmem-shm.c) по общей платформенной ветке. Заголовки NDK для указанных целей не объявляют требуемые функции POSIX. Следующий небольшой порт — проверять обе функции через Meson перед включением только этого backend, сохранить обычную анонимную гостевую RAM. Проверить все ссылки при линковке. Не подставлять фиктивные реализации. Это конкретный барьер upstream, общий запрет эмуляции из него не следует.

ELF не слинкован. Нет APK с QEMU, запуска на эмуляторе Android или физическом ARM64, команд гостя, измерений либо доказанной раздельности двух машин.

## Следующие ворота

1. После линковки проверить ELF, ABI, динамические зависимости и выравнивание. Портировать точку входа в поставляемую с APK JNI-библиотеку с отдельным процессом на экземпляр. Учитывать [ограничение Android 10](https://developer.android.com/about/versions/10/behavior-changes-10#execute-permission) на запуск файлов из записываемого каталога. Проверить совместимость [TCG](https://www.qemu.org/docs/master/devel/tcg.html) с политикой памяти, без отключения защиты.
2. Только собственный фиксированный загрузочный образ для [virt](https://www.qemu.org/docs/master/system/arm/virt.html), PL011, TCG, 128 МиБ как стартовый бюджет, без сети и общих каталогов. Через последовательный порт получить READY, отправить разным экземплярам SET 17 и SET 42, запросить GET в обратном порядке. После перезапуска A ожидать исходную RAM A и 42 у B. Сверить хэш загрузочного образа. Это проверка RAM, диски требуют отдельного теста.
3. Android потребует совместимых ядра, DT, boot/vendor/system, init, SELinux, ART, zygote, SurfaceFlinger, HAL графики, ввода и звука. Гостевой ARM64 требует ARM64-библиотек игры. x86_64 хоста их не заменяет, для игры только x86_64 потребуется другая сборка игры или x86_64-softmmu с подходящим гостем.
4. [virtio-gpu](https://www.qemu.org/docs/master/system/devices/virtio/virtio-gpu.html) требует гостевого драйвера и вывода на Android Surface. Программный рендеринг плюс TCG могут сделать игру непрактичной. Ускорение GLES/Vulkan не доказано. Три RGBA-буфера 1920×1080 требуют около 23.7 МиБ. При условных 2 ГиБ RAM на гостя два экземпляра запрашивают 4 ГиБ до расходов TCG и графики. Диск — общая база только для чтения плюс изменяемые слои. Измерять PSS, время загрузки, рост диска, p95 времени кадра и нагрев на телефоне до вывода об игровой пригодности.

[Карта правил и профиль APK](OFFLINE-PROFILES.md)
