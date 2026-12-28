# Android 15 — userdata и первые процессы Zygote

[8511ee2](https://github.com/Ffenuss/ModKit/commit/8511ee2b540e4014921c6a1c06afbf5c2eac9fc8) · [CI 52254812181](https://github.com/Ffenuss/ModKit/actions/runs/52254812181). Внешний Android 15 x86_64, QEMU TCG virt, 1 ГиБ RAM гостя AArch64. ARM64 хоста только слинкован. См. workflow qemu-ndk.yml для точных команд, включая 8 ГиБ диска внешнего AVD. Только одноразовый эмулятор и CI, без публикации образов.

## Результаты

[Первый тест](https://github.com/Ffenuss/ModKit/actions/runs/52252983258) обнаружил metadata на vdc вместо userdata, проверка размера упала. После переноса vendor на PCI 00:02.0 три MMIO-диска заняли ожидаемые места. В журнале virtio_blk видны vda 3168256 секторов (system, MMIO 29), vdb 36864 (копия metadata, 30), vdc 2097152 (userdata, 31), vdd 208896 (vendor, PCI). Порядок проверять заново при смене ядра.

[aosp.sh](aosp.sh) создаёт новый пустой ext4 на 1 ГиБ с encrypt, quota, project и verity, проверяет e2fsck. [probe.sh](probe.sh) сверяет хэш чистого диска перед запуском. После теста userdata изменён, исходные пять файлов совпали с SHA-256 до запуска. Временная копия metadata удаляется при завершении. Для холодной проверки расшифровки нужно сохранять пару metadata и userdata вместе в пределах одного одноразового теста. Образы с данными не экспортировать.

| От запуска | Факт |
|---|---|
| 3,809 с | SELinux enforcing=1 |
| 20,257 с | vdc cryptfs encryptFstab /dev/block/vdc /data false ext4 false |
| 25,477 и 26,022 с | fscrypt сообщил о реализации AES-256-CTS-CBC и AES-256-XTS |
| 46,943 с | cryptfs init_user0 завершился со статусом 0 вместо 25 |
| 65,344 с | init сообщил started service 'zygote' has pid 311 |
| 96,866 / 113,847 / 128,189 с | SIGKILL для PID 311, 470, 546 |
| 130,074 с | новый PID 626 |
| 140 с | QEMU жив в конце окна, остановлен тестом |

CI проверяет загрузку обеих стадий init, SELinux, размер vdc и хэши исходников. Шифрование и Zygote оценены по выводу CI. Фактическое исполнение Java в ART, стабильный system_server, boot_completed и запуск APK не подтверждены. Причина SIGKILL неизвестна. Максимум RSS QEMU в коротком начальном окне 414532 КиБ не измеряет пик на старте Zygote.

## Границы доверия

В исходном заголовке AVB0 образа SDK поле algorithm=2 и flags=0. Это разбор заголовка. Предупреждение Failed to read vbmeta partitions осталось. Прямой запуск ядра не подтверждает AVB от корня доверия. Проверки не отключались, сведения о verified boot с хоста не переносились. Стоковый vold сообщил об ошибке генерации rollback-resistant key (-67) и earlyBootEnded (-68). Успех init_user0 не подтверждает аппаратное хранение ключей или расшифровку после холодной загрузки.

Следующий опыт — захватить сообщения ядра OOM, lmkd и init об источнике SIGKILL на всём интервале 60–140 с, сравнить с давлением памяти, затем проверить влияние одного параметра виртуального оборудования. Отдельно требуется штатная цепочка загрузчика и AVB, описанная ниже. Никаких изменений политик безопасности.

# Android 15 AOSP — вторая стадия init

[Код 6978102](https://github.com/Ffenuss/ModKit/commit/6978102348787a66bccbab3cc682ffb5ac1c5333) · [CI 52251103545](https://github.com/Ffenuss/ModKit/actions/runs/52251103545). Матрица проверяет сборку двух ABI и наблюдение первого init на Android Emulator x86_64. Более поздние события проверены по журналу. Успех workflow не требует полной загрузки гостя.

## Почему первый запуск перезагружался

[Контроль с PCI](https://github.com/Ffenuss/ModKit/actions/runs/52249369179) с printk.devkmsg=on для сообщений init показал в 4500 мс: realpath failed: /dev/block/by-name/super: No such file or directory, затем Failed to create devices required for first stage mount и InitFatalReboot. GPT-раздел super физически присутствовал. PCI-корень pci0000:00 не совпадал с путями контроллеров. [DeviceHandler](https://github.com/aosp-mirror/platform_system_core/blob/android-15.0.0_r1/init/devices.cpp) проверяет точное совпадение для глобальной ссылки by-name. [GetBootDevices](https://github.com/aosp-mirror/platform_system_core/blob/android-15.0.0_r1/fs_mgr/libfstab/fstab.cpp) разбирает список из bootconfig по пробелам, из kernel cmdline по запятым. Внешний x86_64 AVD в журнале лаунчера указывает полные PCI-пути с 03.0 и 06.0. Чтение его /proc/bootconfig было запрещено, ограничение сохранено. Это ориентир, не эталон ARM64.

[Инвентаризация](https://github.com/Ffenuss/ModKit/actions/runs/52249394131) и повтор в основном CI: ARM64 first_stage_ramdisk/fstab.ranchu задаёт /dev/block/platform/a003c00.virtio_mmio/by-name/metadata, /dev/block/vdc для /data и логические system, vendor, product, system_dlkm, system_ext. GPT — vbmeta и super в system.img, vendor в vendor.img, metadata в encryptionkey.img. У [virt](https://github.com/qemu/qemu/blob/v9.2.0/hw/arm/virt.c) базовый адрес 0xa000000, шаг 0x200. Подключены virtio-blk-device на шинах 31 (system), 30 (копия metadata), 28 (vendor), имена платформ перечислены в androidboot.boot_devices. Индексы Linux vd* нельзя гарантировать по порядку аргументов. Исходные SDK-файлы проверены до и после по SHA-256.

## Наблюдения, миллисекунды от запуска QEMU

| мс | Событие |
|---:|---|
| 3785 | init first stage started |
| 4338 | vdb1 EXT4 r/w, рабочая копия metadata |
| 4557–4701 | dm-0,4,3,2 EXT4 ro и dm-1 EROFS смонтированы |
| 6708 | SELinux enforcing=1 |
| 7094 | init second stage started |
| 45858 | apexd смонтировал com.android.runtime, это не доказательство исполнения ART |
| 46368 | mkdir /data/cache: Read-only file system |
| 49884–49905 | vold не подготовил /data/misc/vold/user_keys, vdc --wait cryptfs init_user0 вернул 25 |
| 49986–50193 | InitFatalReboot, стек ExecVdcRebootOnFailure и SecondStageMain, reboot bootloader |

Отдельный userdata не подключён. Исправление — выделить каждому тестовому гостю собственный чистый ext4 с поддержкой штатного FBE на ожидаемом /dev/vdc, подтвердить адреса по журналу и сохранить vendor только для чтения. Не форматировать существующие диски. Настройки SELinux, AVB, подписи и шифрования не отключались. В обоих запусках осталось Failed to read vbmeta partitions. Сверка SHA-256 не заменяет AVB. Прямой -kernel не доказывает доверенную загрузку. До утверждений о защищённом Android нужен штатный проверяющий загрузчик с ключом доверия, согласованными vbmeta и bootconfig. Не копировать состояние верификации с другой машины. При отсутствии готовой цепочки собрать собственный AOSP target с согласованным vendor, fstab, DT, ключами тестовой сборки и штатной проверкой libavb на достаточном runner. [AVB](https://android.googlesource.com/platform/external/avb/+/master/README.md).

Zygote, ART, boot_completed и запуск APK не доказаны. ARM64 телефона не проверялся. См. ниже условия воспроизведения. Точный эксперимент — checkout 6978102, workflow qemu-ndk.yml, просмотр строк AospBoot в задании x86_64. В текущем workflow нужен также lz4.

## Предыдущий эксперимент Android 15 AOSP на QEMU virt — граница first-stage init

[Код b9caea9](https://github.com/Ffenuss/ModKit/commit/b9caea9273bd7be68747edecf9b3bd53f464b998) · [CI 52247437991](https://github.com/Ffenuss/ModKit/actions/runs/52247437991). Зелёный тест проверяет старт Android init, неизменность файлов и прежние Linux/PL011 сценарии. Гость самостоятельно запросил перезагрузку до подтверждения монтирования. Полной загрузки нет.

## Выбор

* [Сборка AOSP](https://source.android.com/docs/setup/start/requirements) требует от 400 ГБ свободного места. [Инвентаризация](https://github.com/Ffenuss/ModKit/actions/runs/52243961792) показала 92 213 235 712 свободных байт и 15 982 МиБ RAM на Ubuntu x86_64. Это данные одного runner.
* [GSI](https://source.android.com/docs/core/tests/vts/gsi) заменяет system на совместимой платформе. Нужны соответствующие vendor, ядро, ramdisk, DT, разметка и HAL. [Cuttlefish](https://source.android.com/docs/devices/cuttlefish/get-started) в официальном маршруте требует KVM и хостовые сервисы. Внутри обычного APK используется TCG, без доступа к KVM.
* Взяты официальные входы Android Emulator API 35 default ARM64 без Google Apps. [Каталог](https://dl.google.com/android/repository/sys-img/android/sys-img2-3.xml), [сверка архива](https://github.com/Ffenuss/ModKit/actions/runs/52244021156), [скрипт с закреплённым SHA-256](aosp.sh). В архиве 769099654 байта. Используется именно комплект ranchu kernel + ramdisk + GPT system/vendor + отдельный диск metadata. Это отличается от [разметки boot/init_boot/vendor_boot](https://source.android.com/docs/core/architecture/partitions/generic-boot) реального устройства. Не распространять SDK-образы или их содержимое. Применяются условия Android SDK и лицензии компонентов.

## Воспроизведение

По [workflow](../../.github/workflows/qemu-ndk.yml) запустить в experiments/qemu сборку x86_64 по README, затем bash linux.sh, bash aosp.sh, bash package.sh. На свежем одноразовом внешнем эмуляторе x86_64 API 35 с 4 ГиБ памяти и 6 ГиБ диска из корня выполнить bash experiments/qemu/probe.sh. Только тестовый debuggable APK, run-as для размещения и проверки собственных входов. Не использовать на пользовательском устройстве. Системные образы не встроены в APK. Файлы остаются на одноразовом CI-эмуляторе до его уничтожения.

Android-хост запускает [QEMU](Probe.java) без root, сеть и дисплей гостя выключены. TCG virt GICv3, CPU max, AArch64, 1024 МиБ. Два read-only virtio-blk-pci диска system (1622147072 байта) и vendor (106954752 байта). SHA-256 обоих проверен до и после. Третий диск — временная отдельная копия SDK encryptionkey.img (18874368 байт), только после проверки GPT metadata. Содержимое и ключи не публикуются. Один Android-гость, пара независимых Linux-дисков проверяется отдельно. userdata, два комплекта записываемых слоёв Android и постоянное хранение не проверены.

## Измеренные рубежи

1. [Без metadata](https://github.com/Ffenuss/ModKit/actions/runs/52244197072) init стартовал через 2765 мс. Через 10013 мс ожидания init сообщил partition(s) not found after polling timeout: metadata.
2. [С рабочей копией](https://github.com/Ffenuss/ModKit/actions/runs/52245802594) init стартовал через 3671 мс, обнаружил vdc1 и запросил bootloader через 4381 мс.
3. В итоговом прогоне с расширенной диагностикой init first stage started через 4129 мс, vda1/vda2, vdb1 и vdc1 видны к 4501 мс, reboot: Restarting system with command 'bootloader' на 4972 мс. Время от запуска процесса до чтения строк на хосте. QEMU с -no-reboot завершился. Максимальные отсчёты RSS через ps для дочернего QEMU PID 2317 — 277992 КиБ, приложения PID 2225 — 152120 КиБ за серию. PSS приложения 30345–30801 КиБ. PSS дочернего процесса не получен. RSS складывать нельзя из-за общих страниц. Эти данные не оценивают стоимость полного Android. ARM64 хост только слинкован, физического теста нет.

Ядро сообщило о невозможности проверить подпись virtio_blk и загрузило модуль из штатного ramdisk. Настройки проверки подписей, AVB и SELinux не изменялись. Связь предупреждения с перезагрузкой не установлена. После обнаружения дисков причина перезагрузки в serial не видна. Нет подтверждения mount, второй стадии, Zygote/ART, графики и выполнения APK.

Следующий ограниченный шаг — сравнить штатный запуск этой же чистой AVD на совместимом хосте с virt по bootconfig, fstab, GPT by-name и топологии PCI, получить журнал раннего init через поддерживаемый вывод ядра или pstore. До выяснения причины сохранять проверки целостности. При необходимости выделить для каждого гостя собственные metadata и userdata, затем отдельно проверять mount, Zygote, boot_completed и запуск собственного APK.
