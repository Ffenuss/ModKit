# Хост «Волны» с отдельным образом

[ARM64, статическая сборка 53000245075](https://github.com/Ffenuss/ModKit/actions/runs/53000245075) — 829c698b0fd9eaa180a618459acc36eb1b4df14d.
[Эмулятор 53009521244](https://github.com/Ffenuss/ModKit/actions/runs/53009521244) — 15ea98761642f945e9befe854d398b3bcd893694. Гостевая проба 756f0e326aa080cd665cd007a1e8fb4307bff550, сборка 53009130953.
Публичных APK и артефактов для установки нет. Образы ARM и CI разные. Тестовые ключи создаются в рамках задания, хеши относятся только к указанным запускам.

## Поставка

waves-product/build.sh упаковывает QEMU, ROM и идентичность соответствующего образа в подписанный APK. Внешний Waves-System.gz собран gzip -6nc. Сборка сравнивает распакованный поток с подписанным диском. При импорте проверяются размер и SHA-256 сжатого файла до его принятия, при первом запуске проверяется SHA-256 исходной разметки. Нулевые области записываются разреженно. AVB и журнал индексов остаются в цепочке старта. При повторном запуске изменяемый user.raw не заменяется исходным образом. До запуска проверяются размер, доступное место и состояние оперативной памяти. Это предварительные проверки, без гарантии от системного завершения при дефиците памяти.

ARM64 APK 6 300 249 байт и образ 693 169 323 байта, в сумме 699 469 572 байта. Нужны оба. В CI проверены подпись v3, AArch64 и побайтовое совпадение библиотеки в APK. В ARM workflow используется выделенный storage-vendor, проверен список /app. Инструментальный x86_64 workflow использует другой тестовый vendor, отладочный манифест и закрытый журнал. Результат эмулятора нельзя переносить на ARM64 как доказательство исполнения.

```
b34ace097052edd55e1163cb49f1c9ce719ca19d68e2b25a886af1478a3d5d84  arm.so
f54e88a2f0898279b84fded0584daab459b96e6cf065aee9d6b3a6fab908292f  Waves-System.gz
native-code: 'arm64-v8a'
62ceeec7a260f2447c24b555be372bf6e5729867a5ea6f886b35b89e4b9b5f66  Host.apk
native-code: 'arm64-v8a'
```

## Сценарий будущей приёмки на устройстве

На выделенном Android ARM64 без root, с запасом места для образа, его копии, диска 2,6 ГиБ и данных проверить один запуск без внешних команд. «Добавить приложение» → два оригинальных APK в любом порядке → «Подготовить диск установки» → выбрать соответствующий Waves-System.gz → «Запустить Android». Загрузки внутри системы → «Файлы» → WAVES → APKS → MANAGER.APK и WAVES.APK. Подтвердить обе установки и отозвать разрешение источника «Файлы». Проверить версию, сертификат и байты по FILES-COLD.md. Открыть менеджер, выполнить удар в оригинале, сохранить Morning с усилением 150%, повторить в профиле. Выключить через гостевое меню питания, проверить чистое завершение. После новой загрузки повторно открыть Morning и исходное состояние. Зафиксировать оба времени, RSS, boot ID, кадры, реакцию на ввод и статусы выключения.

Дополнительно до допуска проверить отказ при отмене SAF, неверном сжатом образе, недостатке места и памяти, прерванной распаковке, отсутствии журнала или повреждении диска. Данные пользователя не сбрасывать. Проверить восстановление без замены ключей и без повторной установки. Эти отрицательные случаи на устройстве не тестировались.

## Ограничения

CI подтверждает отказ постороннему файлу, ввод реальной пары и образа через SAF, видимые подтверждения Install, отзыв разрешения и состояния собственной игры через дерево интерфейса гостя. Создание профиля происходит в гостевом менеджере по его контракту. Хост допускает только точную пару SHA-256, подписанта, версии и пакеты. Прямой подписанной обратной связи о текущем режиме из неизменённых приложений у хоста нет. Постоянный индикатор режима не реализован. Для него нужен согласованный издателем канал состояния с привязкой к текущему экземпляру гостя, переходом в «не подтверждено» при потере связи и проверкой реального экрана. Не выводить режим по команде запуска.

На обеих загрузках оставался TimeoutException emulated;0. Проба ждёт стабильного состояния обоих томов. В 53001489590 гость уснул до запуска пробы. В 53009521244 начало пробы перенесено с четырёх на две выборки загрузки. Отдельно проверить реальное пробуждение без тестовой Activity и настройку VirtIO input. Не утверждать ускорение, чистую первую сессию FUSE или физическую приёмку. В CI выключение запрашивает гостевой тест через svc power shutdown. Долгое нажатие «Питание» требует ручной проверки.

## Журнал эмулятора

```
431811134a0c6fb24d264875e4254a0f849c0a27c5652ccf4439b4adea99c4ff  Waves-System.gz
4a244fe1f99f6e1ac7b8b4c3cc19fb0f66b7c955da064250f9da93c3bcb449ae  Host.apk
Unsupported rejected
SAF system verified
host ABI x86_64
elapsed 423.26239760900006 peak KiB 1929764
12-31 18:03:58.795  1469  1483 I WaveProof: verified dev.modkit.waveskit.game 062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab
12-31 17:49:22.609   472   719 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 17:49:43.297   472  1303 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
FILES_BOOT d8e321b8-8dd2-4a6e-a4cf-09a95f6d70fe Enforcing encrypted file count=1
12-31 17:51:03.005  1469  1483 I WaveProof: both volumes available
12-31 17:57:44.920  1469  1483 I WaveProof: sent Install ack=true
12-31 18:00:17.235  1469  1483 I WaveProof: verified dev.modkit.waveskit.control fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e
12-31 18:01:46.963  1469  1483 I WaveProof: sent Install ack=true
12-31 18:04:46.324  1469  1483 I WaveProof: Files source off
12-31 18:06:11.421  1469  1483 I WaveProof: original Волна 1 · здоровье 20
12-31 18:08:01.972  1469  1483 I WaveProof: profile Волна 1 · здоровье 15
shutdown [[('8634', '0')]]
power off 0 1604.622278578 557291
elapsed 221.77859476100002 peak KiB 1832704
12-31 18:15:13.254  1287  1321 I WaveProof: verified dev.modkit.waveskit.control fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e
12-31 18:15:13.367  1287  1321 I WaveProof: verified dev.modkit.waveskit.game 062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab
12-31 18:12:53.709   467   681 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 18:13:33.128   467  1075 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
12-31 18:13:47.367   467   681 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 18:13:48.427   467  1286 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
FILES_BOOT ff36836e-bde3-49b2-98ff-f52ea12c0137 Enforcing encrypted file count=2
12-31 18:16:21.535  1287  1321 I WaveProof: persisted Волна 1 · здоровье 15
12-31 18:17:17.257  1287  1321 I WaveProof: restored Волна 1 · здоровье 20
shutdown [[('8634', '0')], [('8047', '0')]]
power off 1 548.5625260520001 557291
```
