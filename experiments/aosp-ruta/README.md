# AOSP 35 ARM64 в QEMU TCG на AVD x86_64

Зелёный статус проверяет две стадии init, SELinux enforcing, успешный cryptfs init_user0, неизменность входных файлов и время наблюдения с первого запуска SurfaceFlinger. Таймер продолжает идти при перезапусках. Он не доказывает работу UI.

* [52308697996](https://github.com/Ffenuss/ModKit/actions/runs/52308697996) — [исходный журнал](baseline-52308697996.txt). Capset 8, GoldfishMapper:102, SIGABRT vendor.hwcomposer-3, onrestart SurfaceFlinger и Zygote. Четыре старта SF за 95,017 с.
* [52326094120](https://github.com/Ffenuss/ModKit/actions/runs/52326094120) — запрос minigbm не изменил выбор mapper. В обследованных каталогах vendor обнаружены ranchu mapper и allocator 3.0. Запрос minigbm исключён из последующих опытов.
* [52329652090](https://github.com/Ffenuss/ModKit/actions/runs/52329652090) — драйвер активировал PCI 0000:00:0b.0, открытия allocator не доказано.
* [52332270540](https://github.com/Ffenuss/ModKit/actions/runs/52332270540) — после добавления composer и согласования PCI revision/IRQ появились capsets 8 и 9, команды выделения BAR и отказ hostMalloc. Вклад отдельных изменений не изолирован.
* [52334579294](https://github.com/Ffenuss/ModKit/actions/runs/52334579294) — [журнал](observed-52334579294.txt). Пять стартов за 95,016 с, первый через 90,523 с от старта наблюдения VM. Максимум выборки RSS процесса QEMU 1982432 КиБ. GPU GET_CAPS EINVAL сохраняется, ID неуспешного запроса неизвестен. Отдельно падает sensors HAL.

## Граница совместимости

gas.c — собственная ограниченная реализация PCI BAR (128 МиБ), только для тестового virt с 2 ГиБ RAM, без миграции, снимков и внешних каналов. Ориентиры — [регистры эмулятора Android](https://github.com/mirror/qemu-android/blob/e111ba9b1d03f295d5a208242cf9698cfaa29c4e/hw/pci/goldfish_address_space.c), [формат ping gfxstream](https://github.com/google/gfxstream/blob/f2a035a1d2cbc05f77c235b4ea6654f0c2610ae5/host/include/render-utils/address_space_operations.h). Команды 3, 5 и 1 приняты. При чтении ping через pci_dma_read устройство имеет mem=1 и master=0. Код 2 означает [MEMTX_DECODE_ERROR](https://github.com/qemu/qemu/blob/v9.2.0/include/exec/memattrs.h). Получение данных ping и выделение буфера 256 байт не завершены. Успешного обмена allocator, гостевого EGLConfig, стабильного SystemServer и кадра нет.

Не выставлять bus master за гостя и не заменять отказ прямым доступом к памяти. Следующий шаг — сверить контракт штатного драйвера Goldfish с моделью общей памяти AEMU и выбрать согласованную пару устройства и драйвера. Если SDK не поддерживает этот путь, отдельно собрать открытый гостевой target с родным VirtIO gralloc и соответствующим vendor. До нового подтверждения не запускать APK.

Повторение — чистый checkout cd42f38, шаги [.github/workflows/aosp-ruta.yml](../../.github/workflows/aosp-ruta.yml) в одноразовой среде GitHub Actions. prepare.py адаптирует только рабочую копию теста. Официальный SDK arm64-v8a-35_r02.zip закреплён SHA-256 в ../qemu/aosp.sh. Ограничения и версии рендерера описаны в ../rutabaga/README.md. Диагностический APK не распространяется, ARM64-хост не испытывался.
