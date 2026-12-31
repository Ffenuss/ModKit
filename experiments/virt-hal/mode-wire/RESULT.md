# Режим «Волн» из гостя

[53053259726, job 164280459220](https://github.com/Ffenuss/ModKit/actions/runs/53053259726/job/164280459220), a9ea9b6a9fcbd6503e7d4ec3ae51faf38a9bfd10. Android 15 x86_64 emulator → Android ARM64 TCG. Отдельная исходная сборка с новым тестовым сертификатом и теми же package ID только на новом диске. Предыдущая регрессия 53009521244 остаётся отдельной.

В 164187919472 обе загрузки и выключения успешны, но готовая консоль возвращала unknown. Проверка pidof не доказывала видимость процесса. В 53043200417 ActivityManager уже показывал переход к проверке foreground, но сокет закрывался по истечении 14 с. В 53048294523 первые реальные ответы, далее ANR KeyguardService при повторной загрузке. Тест откладывает запуск instrumentation на 45 с на второй загрузке. Системные тайм-ауты не изменены.

Режим формирует Activity после запуска упражнения. Provider требует DUMP и проверяет UID shell вызывающего, читает состояние в UI-потоке только при фокусе. Игра не получает DUMP. Доверенная граница включает собственный проверенный BSP, Android framework и хост. Фиксированная команда в userdebug-госте проверяет путь, хеш установленной игры и состояние UID. На второй virtconsole допускаются только одноразовые запросы из 32 шестнадцатеричных знаков. Приватный сокет создаётся для конкретного экземпляра. Хост сверяет случайный запрос, пакет, версию, сертификат, хеш, форму ID и дайджеста профиля. Последовательность обеспечивается одним активным запросом, счётчик приложения не используется как постоянное хранилище. Хост не сверяет содержимое профиля с независимой копией. Доверие основано на подтверждённом приложении и закрытом транспорте. Защита от компрометации ОС или хоста не доказана.

Учтено время запуска content до чтения состояния через разность гостевых монотонных часов. При ошибке или истечении срока показывается «Не подтверждено». Тест JVM проверяет ошибочные ответы. UI CI сопоставляет журнал принятых статусов с текстами игры, не делает независимое OCR индикатора. Задержка опроса может приводить к промежуткам без подтверждения. Не считать это готовой поставкой. Нужна проверка вне инструментальной сборки, на физическом ARM64 и дальнейшая диагностика внутренней сессии FUSE (повторное подключение). elapsed и RSS относятся к периоду до первого буфера.

```
KIT_AUDIT Waves-2.0.apk 37422 c39d4ceb87b263cd02916dd053fa504a92d8a4114cc8aa64c5ed923a8ed20e30 dev.modkit.waveskit.game 2 SDK 29..35 target, DEX-only, cert 8e8c35220f4bda633742bca17bca57f96ac5280166d7a9f1dc2c6ea3534d0eca
KIT_AUDIT ModKit-Waves-1.0.apk 41518 f973b042d06b6289c928cfc318fde2c14419e2d620f2b01679baca3c88ea867d dev.modkit.waveskit.control 1 SDK 29..35 target, DEX-only, cert 8e8c35220f4bda633742bca17bca57f96ac5280166d7a9f1dc2c6ea3534d0eca
LEASE_OK replay cross-vm age certificate digest expiry disconnect
elapsed 383.25541855799975 peak KiB 1923016
12-31 23:36:43.201  1965  2686 I VMStatus: reply original ms=27974
12-31 23:36:54.646  1965  2686 I VMStatus: reply original ms=9245
12-31 23:37:05.121  1965  2686 I VMStatus: reply original ms=8275
12-31 23:37:15.423  1965  2686 I VMStatus: reply original ms=8101
12-31 23:37:25.743  1965  2686 I VMStatus: reply original ms=8120
12-31 23:38:55.085  1965  2686 I VMStatus: reply profile ms=21319
12-31 23:39:03.813  1965  2686 I VMStatus: reply profile ms=6527
12-31 23:39:12.477  1965  2686 I VMStatus: reply profile ms=6464
12-31 23:39:20.295  1965  2686 I VMStatus: reply profile ms=5617
12-31 23:39:28.025  1965  2686 I VMStatus: reply profile ms=5530
12-31 23:34:46.214  1487  1513 I WaveProof: verified dev.modkit.waveskit.game c39d4ceb87b263cd02916dd053fa504a92d8a4114cc8aa64c5ed923a8ed20e30
12-31 23:23:30.758   467   699 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 23:23:47.561   467  1267 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
12-31 23:31:48.962  1487  1513 I WaveProof: verified dev.modkit.waveskit.control f973b042d06b6289c928cfc318fde2c14419e2d620f2b01679baca3c88ea867d
12-31 23:35:29.871  1487  1513 I WaveProof: Files source off
12-31 23:36:52.194  1487  1513 I WaveProof: original Волна 1 · здоровье 20
12-31 23:38:55.693  1487  1513 I WaveProof: profile Волна 1 · здоровье 15
security FILES_BOOT 1ff8c11d-f537-4dc5-901a-3558a9071269 Enforcing encrypted file
shutdown [[('7199', '0')]]
power off 0 1388.5568716479997 557289
elapsed 201.6124694969999 peak KiB 1833352
12-31 23:47:36.922  1965  3787 I VMStatus: reply profile ms=9728
12-31 23:47:44.561  1965  3787 I VMStatus: reply profile ms=5439
12-31 23:47:53.221  1965  3787 I VMStatus: reply profile ms=6460
12-31 23:48:01.931  1965  3787 I VMStatus: reply profile ms=6510
12-31 23:48:53.265  1965  3787 I VMStatus: reply original ms=19808
12-31 23:49:04.037  1965  3787 I VMStatus: reply original ms=8572
12-31 23:49:14.066  1965  3787 I VMStatus: reply original ms=7828
12-31 23:49:26.247  1965  3787 I VMStatus: reply original ms=9980
12-31 23:46:18.236  1482  1504 I WaveProof: verified dev.modkit.waveskit.control f973b042d06b6289c928cfc318fde2c14419e2d620f2b01679baca3c88ea867d
12-31 23:46:18.305  1482  1504 I WaveProof: verified dev.modkit.waveskit.game c39d4ceb87b263cd02916dd053fa504a92d8a4114cc8aa64c5ed923a8ed20e30
12-31 23:43:42.796   461   662 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 23:44:21.654   461  1045 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
12-31 23:44:30.278   461   662 I StorageUserConnection: Binding to the ExternalStorageService for user 0
12-31 23:44:32.478   461  1261 I StorageUserConnection: Service: [ComponentInfo{com.android.providers.media.module/com.android.providers.media.fuse.ExternalStorageServiceImpl}] connected. User [0]
12-31 23:44:04.934   461   662 E StorageManagerService: com.android.server.storage.StorageSessionController$ExternalStorageServiceException: Failed to start session: [SessionId: emulated;0. UpperPath: /storage/emulated. LowerPath: /data/media]
12-31 23:47:30.582  1482  1504 I WaveProof: persisted Волна 1 · здоровье 15
12-31 23:48:45.288  1482  1504 I WaveProof: restored Волна 1 · здоровье 20
security FILES_BOOT 539d3f56-d66f-419e-98b1-c8ebf99a0207 Enforcing encrypted file
shutdown [[('7199', '0')], [('7451', '0')]]
power off 1 580.7753231729994 557289
```
