# Android 15 AOSP на QEMU virt — граница first-stage init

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
