# Два выключения Android 15 в CI 52994609641

[Гостевой прогон](https://github.com/Ffenuss/ModKit/actions/runs/52994609641) d738f661f15fdcb17a563f93d5f34acfb4a16fa5.
[Тестовый vendor](https://github.com/Ffenuss/ModKit/actions/runs/52994224963) 7d070299367f80b627c0162ecdd5f05bd3f05f91.
SHA-256 vendor.img eeda9969e9ebb17e2cb0dc1143f6ffe1ca314396e789286448617b47a27bae0b.
Оба задания успешны. Предыдущая точка сравнения и сертификат пары в [FILES-COLD.md](FILES-COLD.md).

## Что исправлено

[Android 15 r1 init/reboot.cpp](https://android.googlesource.com/platform/system/core/+/refs/tags/android-15.0.0_r1/init/reboot.cpp) задаёт UMOUNT_STAT_TIMEOUT=2. DoReboot вычитает уже затраченное время из общего бюджета, включая StopServicesAndLogViolations, vdc и UnmountAllApexes. UmountPartitions читает таблицу заново после паузы 100 мс, если есть время. В 52977299852 до APEX уже ушло 5674/5576 мс из 6000. С резервным завершением уходило 7321/7206 мс, ранее до 8877 мс.

В тестовом продукте files-check/shutdown.py прописывает ro.build.shutdown_timeout=15 в существующем ramdisk build.prop до упаковки init_boot и подписи AVB. Обычному init хватает бюджета на повторное чтение списка. Порядок действий, SELinux, FBE, системный лимит FUSE и проверка двух статусов 0 сохранены. Код не вызывает umount. В обоих циклах наблюдались штатные vdc volume abort_fuse, vdc volume shutdown, APEX, снятие /data/user/0, EINVAL на зеркале, успешное снятие /data и sync. Сообщения о последнем принудительном проходе нет.

У обеих точек одинаковы источник 253:38, корень /data и shared:31. [Правила shared subtree](https://docs.kernel.org/filesystems/sharedsubtree.html) и порядок umount согласуются с распространением снятия и устаревшей записью второго пути. Через 0,676 и 0,729 мс после снятия /data/user/0 получен EINVAL, а не EBUSY. lsof в доступном гостевом контексте не установил конкретного держателя. Это не доказывает отсутствия открытых файлов во всех пространствах имён. Не приписывать ошибку MediaProvider по одному пути.

## Границы

Один сквозной прогон, два разных boot_id и один inode зашифрованного диска. Android 15 x86_64 emulator → QEMU TCG ARM64. Замеры elapsed и RSS ограничены ожиданием первого буфера. Сценарий использует файлы из SAF, видимые окна установки и тестовую автоматизацию, включая svc power shutdown. При первом запуске в Intake доступно одно следующее действие. Оболочка не знает достоверно активного режима неизменённой игры. Не показывать последнее нажатие как подтверждённый профиль. Требуется согласованный канал состояния приложения. Физический ARM64, ручной цикл, размер и отзывчивость конечной упаковки остаются открытыми.

CI 52984004107 поймал сон до запуска теста. В 52991677787 один чистый shutdown 6433:0, но публичный том сбросился во время открытия. Теперь вместо ожидания не наблюдавшегося простоя CPU тест приводит Entry на экран после четырёх замеров и требует 16 одновременных положительных проверок обоих томов через 2 с перед открытием Files. Это уменьшает риск гонки интерфейса. Во второй загрузке 52994609641 внутренняя сессия emulated;0 всё ещё превысила лимит, bind 35,856 с и повторный 2,717 с. Следующая проверка — измерить отдельно время создания MediaProvider, подключения Binder и открытия базы на повторной загрузке без одновременного обхода установочного носителя. Не считать внутренний сброс устранённым.

## Выборка из журнала задания

```
host ABI x86_64
elapsed 307.01211528300007 peak KiB 1932132
[ 1143.218565][    T1] init: Shutdown timeout: 15000 ms
[ 1146.797740][    T1] init: Calling /system/bin/vdc volume abort_fuse
[ 1147.111332][    T1] init: Calling /system/bin/vdc volume shutdown
[ 1147.608856][    T1] init: Ready to unmount apexes. So far shutdown sequence took 4390ms
[ 1148.807897][    T1] init: Umounted /dev/block/dm-38:/data/user/0 opts rw,seclabel,nosuid,nodev,noatime,discard
[ 1148.808573][    T1] init: Cannot umount /dev/block/dm-38:/data_mirror/data_ce/null/0 opts rw,seclabel,nosuid,nodev,noatime,discard: Invalid argument
[ 1148.860763][    T1] init: Umounted /dev/block/dm-38:/data opts rw,seclabel,nosuid,nodev,noatime,discard
[ 1148.973438][    T1] init: sync() after umount took0ms
[ 1149.074583][    T1] init: powerctl_shutdown_time_ms:5856:0
12-31 16:16:07.691  1643  1671 I WaveProof: verified dev.modkit.waveskit.game 062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab
12-31 16:05:27.454   458   663 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 16:05:42.735   458  1215 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
FILES_BOOT 0ed1d61d-5199-4c7b-a847-470c984899f8 Enforcing encrypted file count=1
12-31 16:07:49.716  1643  1671 I WaveProof: both volumes available
12-31 16:11:31.796  1643  1671 I WaveProof: sent Install ack=true
12-31 16:13:15.691  1643  1671 I WaveProof: verified dev.modkit.waveskit.control fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e
12-31 16:14:27.213  1643  1671 I WaveProof: sent Install ack=true
12-31 16:16:46.583  1643  1671 I WaveProof: Files source off
12-31 16:17:50.081  1643  1671 I WaveProof: original Волна 1 · здоровье 20
12-31 16:19:14.396  1643  1671 I WaveProof: profile Волна 1 · здоровье 15
FILES_SHUTDOWN budget=15
190 107 253:38 /data /data_mirror/data_ce/null/0 rw,nosuid,nodev,noatime shared:31 - ext4 /dev/block/dm-38 rw,seclabel,discard
189 103 253:38 /data /data/user/0 rw,nosuid,nodev,noatime shared:31 - ext4 /dev/block/dm-38 rw,seclabel,discard
shutdown [[('5856', '0')]]
power off 0 1183.023683635 557294
elapsed 176.16677528800005 peak KiB 1830796
[  486.663864][    T1] init: Shutdown timeout: 15000 ms
[  489.284681][    T1] init: Calling /system/bin/vdc volume abort_fuse
[  489.758689][    T1] init: Calling /system/bin/vdc volume shutdown
[  491.845974][    T1] init: Ready to unmount apexes. So far shutdown sequence took 5187ms
[  493.141858][    T1] init: Umounted /dev/block/dm-38:/data/user/0 opts rw,seclabel,nosuid,nodev,noatime,discard
[  493.142587][    T1] init: Cannot umount /dev/block/dm-38:/data_mirror/data_ce/null/0 opts rw,seclabel,nosuid,nodev,noatime,discard: Invalid argument
[  493.198566][    T1] init: Umounted /dev/block/dm-38:/data opts rw,seclabel,nosuid,nodev,noatime,discard
[  493.310594][    T1] init: sync() after umount took0ms
[  493.412294][    T1] init: powerctl_shutdown_time_ms:6752:0
12-31 16:25:51.277  1474  1490 I WaveProof: verified dev.modkit.waveskit.control fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e
12-31 16:25:51.376  1474  1490 I WaveProof: verified dev.modkit.waveskit.game 062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab
12-31 16:23:08.520   455   654 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 16:23:44.376   455  1025 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
12-31 16:23:56.826   455   654 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 16:23:59.543   455  1235 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
12-31 16:23:31.156   455   654 E StorageManagerService: com.android.server.storage.StorageSessionController$ExternalStorageServiceException: Failed to start session: [SessionId: emulated;0. UpperPath: /storage/emulated. LowerPath: /data/media]
FILES_BOOT 56461c50-045a-4a0f-bd29-95f93048134f Enforcing encrypted file count=2
12-31 16:26:51.578  1474  1490 I WaveProof: persisted Волна 1 · здоровье 15
12-31 16:27:41.880  1474  1490 I WaveProof: restored Волна 1 · здоровье 20
190 139 253:38 /data /data_mirror/data_ce/null/0 rw,nosuid,nodev,noatime shared:31 - ext4 /dev/block/dm-38 rw,seclabel,discard
shutdown [[('5856', '0')], [('6752', '0')]]
power off 1 496.50389715500023 557294
```
