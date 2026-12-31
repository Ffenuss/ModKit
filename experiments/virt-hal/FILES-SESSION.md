# Android 15 · сеансы хранения и импорт

Тестовый Windows/ADB путь к установке внутри гостя не используется. Внешний эмулятор Android 15 x86_64 запускает хост, AArch64 гость работает на одном TCG CPU. В тестовом образе есть только управляющая тестовая программа FilesProbe из проекта в дополнение к AOSP. Два подписанных приложения передаются через SAF и FAT, без установки в vendor. Команды управления интерфейсом гостя есть только в тестовом варианте. Тестовая сессия уничтожается вместе с эмулятором.

## Причина сброса

52919887132 — после отказа запуска emulated;0 вызов notifyVolumeStateChanged(public:254,16) в 07:14:31.333 завершился TimeoutException в 07:14:51.481. StorageSessionController начал сброс в 07:14:52.443. Повторный анализ источников тега android-15.0.0_r1 встроен в files-check.yml. StorageManagerService.java 2371–2376 планирует H_RESET при ошибке запуска сессии. StorageUserConnection.java 71,359 ограничивает обращение к удалённой службе 20 секундами. Истечение времени уведомления само по себе не доказывает, что именно оно запланировало сброс.

[52926724243](https://github.com/Ffenuss/ModKit/actions/runs/52926724243) — контроль без карты на старте. Первое подключение заняло 25,032 с. После сброса тот же процесс подключился за 171 мс. QMP принял отложенное добавление, гостевой драйвер не обнаружил vdb. Восстановлена загрузочная топология. Не менять время ожидания Android.

```
elapsed 553.458142055 peak KiB 2192016
12-31 08:07:56.437   485   759 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 08:07:57.015   485   549 I ActivityManager: Start proc 1365:com.android.providers.media.module/u0a134 for service {com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}
12-31 08:08:17.516   485   759 E StorageManagerService: Caused by: java.util.concurrent.TimeoutException
12-31 08:08:21.469   485  1363 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
12-31 08:08:29.265   485   759 I StorageSessionController: Finished resetting external storage service
12-31 08:08:29.880   485   759 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 08:08:30.051   485  1488 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
```

[52929559371](https://github.com/Ffenuss/ModKit/actions/runs/52929559371) — подключение за 16,805 с, Files открыл WAVES/APKS. Отказ источнику штатный. В 52932902112 тест нажал системный переключатель для Files, однако не подтвердил его состояние и возврат в установщик. Изменения в одноразовом госте не переносятся на хост. Следующий вариант проверяет состояние.

```
elapsed 511.86141660799996 peak KiB 2194892
12-31 08:28:11.145   472   728 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 08:28:27.950   472  1321 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
12-31 08:32:59.283  2042  2054 I WaveProof: DocumentsUI shows both APKs
12-31 08:33:00.216  2042  2054 I WaveProof: sent MANAGER.APK ack=true
12-31 08:34:22.559  2042  2054 I WaveProof: system window android:id/message For your security, your phone currently isn’t allowed to install unknown apps from this source. You can change this in Settings. desc=null
```

[52936624433](https://github.com/Ffenuss/ModKit/actions/runs/52936624433) — 8e37f9374452f9978f50bf4b1b080e1eaaa0aecc, **failure**. ANR android.process.media при запросе ContentProvider и DeadObjectException в DirectoryLoader. Это отдельный эпизод спустя несколько минут после первого сброса. Нет доказательства что каждый сбой DocumentsUI вызван одним и тем же сбросом или конкретным SELinux отказом. Нет роста idle и pswpout, остаётся доступная память. Насыщение CPU наблюдается, стека блокирующей операции пока нет. Оба файла всё же отображены. Окно Files с SETTINGS зафиксировано через 2,7 с после ошибки ожидания, уже после окончания поиска. Значение elapsed относится к первому буферу, не готовности интерфейса.

```
elapsed 585.725687005 peak KiB 2188880
12-31 09:27:18.274  1625  2112 D DirectoryLoader: android.os.DeadObjectException
12-31 09:27:18.276  1625  2112 W DirectoryLoader: android.os.DeadObjectException
12-31 09:28:20.975  2009  2033 I WaveProof: DocumentsUI shows both APKs
12-31 09:27:13.464   478  2213 E ActivityManager: ANR in android.process.media
12-31 09:29:43.899  2009  2033 E WaveProof: java.lang.AssertionError: missing com.android.packageinstaller Files
12-31 09:29:46.256  2009  2033 I WaveProof: system window android:id/button1 SETTINGS desc=null
cpu  24432 1306 26482 28 170 2101 657 0 0 0
MemAvailable:     795400 kB
pswpout 0
pgmajfault 4463
cpu  25329 1407 27800 28 170 2185 680 0 0 0
MemAvailable:     747244 kB
pgmajfault 4782
cpu  26393 1488 28862 28 170 2280 703 0 0 0
MemAvailable:     680764 kB
pgmajfault 4886
cpu  27276 1592 30033 28 170 2371 728 0 0 0
MemAvailable:     664296 kB
pgmajfault 4928
12-31 09:27:13.464   478  2213 E ActivityManager: Reason: ContentProvider not responding
```

Дальше нужны раздельные события готовности окна, источника и кнопки, измерения старта процесса и Binder до успешной установки и повторной сверки SHA-256 и подписанта. Независимый вариант — собственный непривилегированный DocumentsProvider с двумя read-only документами, без списка прочих файлов. Требует отдельного транспорта до приложения и проверки его идентичности, не устраняет первичный таймаут встроенного накопителя. Не публиковать тестовую сборку. Реальная установка, возврат разрешения, 20/15 после холодного старта, отсутствие :2 и физический ARM64 не подтверждены.
