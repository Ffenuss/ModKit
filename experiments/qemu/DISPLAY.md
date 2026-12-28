# Установлена причина SIGABRT SurfaceFlinger

[Код 0ca5c64](https://github.com/Ffenuss/ModKit/commit/0ca5c64efb9a29242a6cb97adf1901d16f501879) · [CI 52277889581](https://github.com/Ffenuss/ModKit/actions/runs/52277889581/job/161670581363) · [выдержки из журналов](display-52277889581.txt)

[Исходная ошибка 52262188551](RUN-52262188551.md) произошла при подготовке теста. [Исправленный одиночный запуск](https://github.com/Ffenuss/ModKit/actions/runs/52275002834) — три запуска за 95,002 с, [повтор](https://github.com/Ffenuss/ModKit/actions/runs/52277574053) — три за 95,019 с. Это успешное наблюдение сбоя.

[Инвентаризация SDK](https://github.com/Ffenuss/ModKit/actions/runs/52277574100) показала штатную службу goldfish-logcat с выводом на /dev/hvc1, ro.hardware.egl по умолчанию emulation, gralloc ranchu и libEGL_emulation.so. Предупреждения debugfs при копировании владельцев на CI не препятствовали чтению конфигурации. [Probe.java](Probe.java) теперь подаёт два порта virtio-serial, hvc0 без ввода, hvc1 для ошибок гостя. Файл не экспортируется. В CI отправлены отобранные диагностические строки. Время записей GuestDisplay относится к чтению после остановки, для хронологии использовать SF_EVENT.

На внешнем x86_64 API 35 с AArch64-гостем, 2048 МиБ, 1 vCPU, virtio-gpu 2D и прежними SDK-образами получены 188933 байта hvc1. cryptfs init_user0 завершился со статусом 0 через 48,743 с. Первый SurfaceFlinger PID 389 через 85,900 с. В следующие 95,009 с — семь запусков и шесть пар SIGABRT SurfaceFlinger / SIGKILL Zygote. QEMU оставался жив. Наибольшие наблюдаемые RSS QEMU 1748744 КиБ, Activity 150944 КиБ. Измерения ps не означают PSS. ARM64 хоста только слинкован.

1. У allocator и SurfaceFlinger недоступны оба транспорта vsock и goldfish_pipe. EGL_emulation не устанавливает соединение с хостом.
2. У tid 436 eglGetConfigs и eglChooseConfig возвращают 0x3001 EGL_NOT_INITIALIZED. Текст abort — no suitable EGLConfig found. Стек ведёт в SkiaGLRenderEngine::chooseEglConfig PID 389. Ошибка ro.sf.lcd_density и отдельная авария HAL датчиков не объясняют этот стек.
3. Штатное правило onrestart перезапускает Zygote. Стабильность процессов, SystemServer и кадр не доказаны. Команда scanout или flush сама по себе не будет достаточным свидетельством содержимого кадра.

**Граница текущего хоста.** Устройство virtio-gpu 2D не реализует протокол OpenGL ES Android Emulator. Встроенного сервера GLES на хосте здесь нет. Изменением плотности, RAM, переменной EGL или добавлением пустого порта такой сервер не создать. Не менять AVB, SELinux, FBE, Keystore или onrestart. Проверка заголовка vbmeta по-прежнему не подтверждает доверенную загрузку.

**Следующее испытание.** До очередной полной загрузки проверить сборку [официального gfxstream](https://android.googlesource.com/platform/hardware/google/gfxstream/) для NDK и поддержку конкретного транспорта клиентом SDK. Минимальный критерий — реальное соединение собственного клиента с программным хостовым рендерером и получение EGLConfig для RGBA8888. Если backend требует неподдерживаемой среды, собрать согласованный AOSP target с гостевым программным EGL, совместимыми allocator, mapper и DRM Composer. Проверять на собственном тесте считывание непустого кадра, затем две выборки живых служб с интервалом не менее 90 с. Никаких изменений системных образов в этом checkpoint.

# Графика ranchu — первый тест virtio-gpu

[4860c65](https://github.com/Ffenuss/ModKit/commit/4860c6545c8f60113f2e74d00120c1320bab8d45) · [CI 52259566037](https://github.com/Ffenuss/ModKit/actions/runs/52259566037) · [выдержки](display-ci.log.txt) · [контроль до GPU](ZYGOTE.md)

Повторить workflow qemu-ndk.yml на одноразовом AVD. [build.sh](build.sh) добавляет статическую Pixman 0.44.2 с проверкой SHA-512 архива и SHA-256 COPYING по [Buildroot](https://github.com/buildroot/buildroot/blob/2025.02/package/pixman/pixman.hash). Оригинальные исходники и уведомления COPYRIGHT/COPYING остаются в распакованном дереве. При распространении сохранить COPYING и выполнить лицензионные требования QEMU и зависимостей. Сборки не распространялись.

Оба ABI слинкованы. Исполнение только на внешнем Android 15 x86_64. Его dumpsys SurfaceFlinger показал Android Emulator OpenGL ES Translator с Google SwiftShader, GLES 3.0. Свойства EGL emulation, Vulkan и gralloc ranchu, gltransport pipe. Это сведения о внешнем AVD.

Внутри APK QEMU 9.2 TCG, ARM64, virtio-gpu-pci по адресу 04.0, запрошен выход 720×1280. [Стандартный 2D backend](https://www.qemu.org/docs/master/system/devices/virtio/virtio-gpu.html), -display none оставляет вывод хосту отключённым. Pixman не предоставляет EGL, Vulkan или транспорт Android Emulator. В обоих гостях DRM подтвердил +edid, один scanout, ноль cap sets, нет virgl, resource_blob, host_visible, context_init. Ядро не подтверждает выдачу кадров. В init.ranchu.rc не разрешились ro.boot.hardware.vulkan и ro.boot.qemu.cpuvulkan.version. Наличие этих отличий не устанавливает причину SIGABRT. Свойства отсутствующих возможностей не подставлялись.

| RAM | DRM готов | Zygote PID 316 | gralloc PID 331 | Composer PID 360 найден в VINTF | SurfaceFlinger | Max RSS QEMU КиБ |
|---|---:|---:|---:|---:|---:|---:|
| 1 ГиБ | 19,609 с | 103,077 с | 107,706 с | 124,899 с | 130,293 с PID 391 | 1514008 |
| 2 ГиБ | 19,448 с | 103,138 с | 107,818 с | 126,769 с | 132,889 с PID 392 | 1490076 |

Статус CI проверяет ранние критерии, не стабильность графики. В 140-секундном окне SIGABRT зафиксирован у vendor.sensors-hal-multihal. Для SurfaceFlinger после старта осталось всего 9,707 и 7,111 с. Его прежний abort не объяснён, сообщения об успешной EGL-инициализации и доказательства работы SystemServer отсутствуют. androidboot.logcat=*:E не дал текста исходного abort. AVB по-прежнему не подтверждён. Конфигурация SELinux, FBE, обработчики onrestart сохранены.

Продолжение: один 2 ГиБ прогон минимум 90 с после старта SurfaceFlinger, с согласованным увеличением времени сбора RSS и serial. Проверить штатный вывод crash log через поддерживаемый AVD logcat, команды инициализации vendor, наличие совместимых EGL/DRM HAL. Для устойчивости нужны подтверждённые PID на всём интервале, SystemServer и реальная выдача кадра. Для транспорта pipe требуется совместимый хостовый рендерер или собранный из исходников AOSP target со штатным гостевым программным стеком. Одно указание свойств AVD этого не обеспечивает.
