# ModKit VM Test 1.0

[CI 52355601488](https://github.com/Ffenuss/ModKit/actions/runs/52355601488) на 92e487e6acbe2c1c23282bc8c4851f4823316eff. [Инструкция](GUIDE.txt). Сборка по [.github/workflows/vm-test.yml](../../.github/workflows/vm-test.yml). Тестовая подпись создаётся только на runner и не сохраняется. Установка поверх этого экземпляра с другим сертификатом не поддерживается.

* [VM-Test-Screens](https://github.com/Ffenuss/ModKit/actions/runs/52355601488/artifacts/18076756031) — 155724 байт, sha256:82f79089361166b3447c34c6a9ccc7182413be6b03594e0c45c97f7a942d5e6f
* [ModKit-VM-Test-Sources](https://github.com/Ffenuss/ModKit/actions/runs/52355601488/artifacts/18075742476) — 292997682 байт, sha256:b268ba4fbe5b952d7babc8a88d1f3624bf966abcf5dbfe8ea10c642e26e4c72d
* [ModKit-VM-Test-1.0](https://github.com/Ffenuss/ModKit/actions/runs/52355601488/artifacts/18074274668) — 13221552 байт, sha256:5e5a62d62dded95ee9b6c5910fa53b0993545338eeaf5b8fe3554197cc900e1c

Контрольные суммы ZIP сверены по метаданным Actions и журналу загрузки. Временный архив исходников хранить вместе с комплектом. В него входят исходники и сценарии сборки QEMU, ядра, приложения, init и библиотек. См. также лицензии в исходных архивах, GPL для QEMU и Linux, LGPL для GLib и glibc. Публичный релиз не подготовлен.

## Границы

Физический ARM64 не запускался. Оба AVD использовали x86_64. Протокол собственной программы init под Linux AArch64 проверяет два одновременно работающих процесса с разными дисками. Завершение и новый запуск обоих происходят в рамках одной проверки. Между независимыми проверками данные не переносятся. При принудительном прекращении приложения могут остаться временные файлы в его кэше. Оба процесса работают под UID приложения. Нет гостевого Android, графики или исполнения произвольного APK.

90 с — общий дедлайн опроса, завершение процессов и очистка могут занять дополнительное время. Наблюдение за RSS выборочное, возможен двойной учёт общих страниц. Время старта измерено до получения READY управляющим приложением. В CI проверены остановка с экрана, force-stop во время двух процессов и отсутствие оставшихся libmklinux, повторный вход, точные значения, нажатие копирования. Содержимое системного буфера отдельно не считывалось.

## Выдержки из CI

```text
Verified using v3 scheme (APK Signature Scheme v3): true
Signer #1 certificate SHA-256 digest: 361844c53abbbf2d01eda7a8f4f1d55caa6d6b9e21923b69b69da5522a89f2b2
package: name='org.modkit.vmtest.linux01' versionCode='1' versionName='1.0' platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion='35' compileSdkVersionCodename='15'
native-code: 'arm64-v8a' 'x86_64'
Verified assets/Image 3504136 97f106a8c9d784499c12130b579e89849886e8a74d7329d6275fd7c27138c4c8
Verified assets/init.cpio 598528 bc5d2216cea426a02aa748bf1a9fc98f1290fa61dd323bb2c4c7f783cef6e43e
Verified lib/arm64-v8a/libmklinux.so 31998880 d50b4291f5e5b6ef76c38b834dea3d0de41b68743f21de47f4853b237bd02e26
Verified lib/x86_64/libmklinux.so 32062024 1d071c99609e5ad94e0e113360fe90fb8f96ae3b9d1d4bbf68007005b35dd07b
a70dadc7cca710d308ef75703dc88339c06ad6b291bc804de9cb6aa357aef9be  ModKit-VM-Test-1.0.apk
13415195 ModKit-VM-Test-1.0.apk
ModKit-VM-Test-1.0.apk: OK
Cancel passed
Force stop passed
Проверка пройдена
ModKit VM Test 1.0 • API 35 • x86_64
Старт A / B, мс — 431 / 424
До остановки • память 7 / 4, диски 49 / 16
Перезапуск A / B, мс — 297 / 296
После • память 0 / 0, диски 49 / 16
Всего, мс — 1263
Макс. сумма RSS в точках замера — 187872 КиБ
ModKit-VM-Test-1.0.apk: OK
ModKit-VM-Test-1.0.apk: OK
Cancel passed
Force stop passed
Проверка пройдена
ModKit VM Test 1.0 • API 29 • x86_64
Старт A / B, мс — 390 / 391
До остановки • память 7 / 4, диски 49 / 16
Перезапуск A / B, мс — 367 / 368
После • память 0 / 0, диски 49 / 16
Всего, мс — 1307
Макс. сумма RSS в точках замера — 209936 КиБ
ModKit-VM-Test-1.0.apk: OK
```
