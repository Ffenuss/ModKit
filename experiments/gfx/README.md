# Android NDK — хост gfxstream

[Код be73f1f](https://github.com/Ffenuss/ModKit/commit/be73f1f7a088815ece14789450c068a55e93c49f) · [CI 52288275239](https://github.com/Ffenuss/ModKit/actions/runs/52288275239) · [хэши и лог](evidence.txt)

## Воспроизведение

В чистой копии experiments/gfx, Linux x86_64, ANDROID_HOME, NDK 27.2.12479018, JDK, CMake, Ninja, Android platform 35, build-tools 35.0.0, пустой RUNNER_TEMP:

1. bash backend.sh x86_64 (или arm64-v8a в другой чистой копии). Для исходного опыта GLX — UPSTREAM_ONLY=1. Скрипт проверяет commit официального [google/gfxstream](https://github.com/google/gfxstream/tree/f2a035a1d2cbc05f77c235b4ea6654f0c2610ae5), применяет [адаптацию](android-egl.py) к публичным Android EGL, Vulkan WSI, libandroid и liblog. В Android функции POSIX timers и pthread предоставляет libc. android-window.cpp принимает только выделенный полноразмерный ANativeWindow. Тест без окна этот интерфейс не проверяет.
2. После x86_64 — bash package.sh. В отдельном чистом дереве без build/ та же команда собирает контроль без backend. Из корня репозитория bash experiments/gfx/test.sh только на одноразовом эмуляторе Android 15 x86_64, образ default. [Workflow](../../.github/workflows/gfx-ndk.yml). Тестовая подпись временная, хэш APK меняется.
3. [Apache 2.0](https://github.com/google/gfxstream/blob/f2a035a1d2cbc05f77c235b4ea6654f0c2610ae5/LICENSE) и отдельные лицензии third_party сохраняются в checkout. [native_handle.h](https://github.com/aosp-mirror/platform_system_core/blob/android-15.0.0_r1/libcutils/include/cutils/native_handle.h) Apache 2.0 фиксируется по Git blob, только декларации типов, без линковки приватной libcutils. Хэши в evidence. Перед распространением обязателен отдельный аудит NOTICE и зависимостей. Пользовательский комплект не публикуется.

## Что исполнено

На внешнем AVD API 35 Java-клиент запускает отдельный собственный ELF и посылает два номера кадра через pipes. На EGL 1.4 config 2 / GLES 3.0 SwiftShader рендерятся две разные тестовые сетки 64×64. Клиент сравнивает все 8192 пикселя. Vulkan loader вернул ноль физических устройств. Для GLES используется штатный surfaceless backend. После закрытия первого контекста stream_renderer_init возвращает 0, второй RGBA кадр записывается в ресурс gfxstream и читается в другой буфер. Проверены все 16384 байта. Это передача пикселей через API ресурса, не передача гостевых GLES-команд. Оба кадра получены к 302 мс с запуска клиента, пик RSS процесса 107296 КиБ. Нет замеров FPS. На ARM64 проверена только сборка.

## Транспорт и граница

[Ранее](../qemu/DISPLAY.md) guest ranchu не нашёл ни vsock, ни goldfish_pipe. [Инвентаризация](https://github.com/Ffenuss/ModKit/actions/runs/52289566108) подтверждает goldfish_pipe.ko, [консоль](https://github.com/Ffenuss/ModKit/actions/runs/52277889581) подтверждает загрузку vmw_vsock_virtio_transport.ko. Хостовый gfxstream сам не создаёт эти каналы.

[Отдельный CI 52294170253](https://github.com/Ffenuss/ModKit/actions/runs/52294170253) на e5a621a проверяет линковку QEMU 9.2.0 для обеих архитектур с CONFIG_VHOST_USER_VSOCK=y. [Рецепт](../../.github/workflows/gfx-vsock.yml) использует согласованные linux-headers только в libvhost-user и API 30 ради публичного memfd_create. Параметры обычной сборки QEMU не менялись. GPL и условия [QEMU](../qemu/README.md) применимы отдельно. Хэши привязаны к прогону.

Остаётся реализовать и проверить пользовательский vsock backend между QEMU и gfxstream. [vhost-user-vsock](https://github.com/qemu/qemu/blob/v9.2.0/hw/virtio/vhost-user-vsock.c) — только frontend. Без обслуживающего процесса и согласования портов/протокола ranchu запуск прежнего Android-гостя не проверяет эту связь. Следующий тест — закрытый локальный канал с собственным Linux init и одноразовым запросом-ответом, без сети или доступа к системному vhost. Затем штатный клиент AOSP, EGLConfig внутри гостя, два разных подтверждённых кадра scanout и неизменные PID SurfaceFlinger, Zygote и SystemServer минимум 90 с, boot_completed. Каждый пункт требует самостоятельного подтверждения. AVB, SELinux и FBE не изменялись.
