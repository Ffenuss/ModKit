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
