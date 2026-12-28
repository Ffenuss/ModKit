# Можно ли открыть Orbit Tap в гостевой Android из обычного ModKit?

**В рамках проверенных публичных Android SDK и AVF поддерживаемого пути нет.** Гостевой код не выполнялся. Системное приложение, прошивка производителя и собственный эмулятор процессора выходят за рамки этой проверки.

## Воспроизводимое наблюдение

[CI 52234976408](https://github.com/Ffenuss/ModKit/actions/runs/52234976408) для 05f9d53 проверил платформы API 29, 34, 35 и 36. На каждой найдено 0 классов android.system.virtualmachine в android.jar и optional/*.jar. Контрольные классы Activity и Build присутствуют, с API 34 также найден VirtualDeviceManager. Хэши android.jar записаны в журнале. API 37 в этот прогон не вошёл. Проверка не устанавливает наличие AVF в конкретной прошивке.

При установленных SDK и заданном ANDROID_HOME выполните `python3 experiments/avf-boundary/probe.py 29 34 35 36`. Можно дописать номер следующего установленного SDK. При появлении классов тест остановится для повторной проверки прав и возможностей гостя.

## Два независимых ограничения

1. [Описание API AOSP](https://android.googlesource.com/platform/packages/modules/Virtualization/+/refs/heads/main/libs/framework-virtualization/README.md) относит управление VM с Android 14 к SystemApi. [Манифест AOSP](https://android.googlesource.com/platform/packages/modules/Virtualization/+/refs/heads/main/android/android.system.virtualmachine.res/AndroidManifest.xml) определяет MANAGE_VIRTUAL_MACHINE как signature|preinstalled|development, а USE_CUSTOM_VIRTUAL_MACHINE как signature|development. У обычного установленного APK нет пользовательского диалога для получения этих полномочий. Подпись собственных приложений одним ключом не даёт платформенной подписи.
2. [Microdroid](https://source.android.com/docs/core/virtualization/microdroid) допускает нативную полезную нагрузку из APK. Там нет Android Java Framework, SystemServer, Zygote и Graphics/UI. Даже разрешённый запуск нативной функции не подтверждает запуск Activity, рендеринг Godot или ввод. Для полноценного гостя потребовались бы разрешённый образ Android, загрузка, графика, ввод и отдельный проверяемый диск.

[Архитектура AVF](https://source.android.com/docs/core/virtualization/architecture) требует для защищённого варианта поддерживаемой ARM64-платформы с гипервизором на EL2, загрузчиком, ядром и интеграцией производителя. Одного ABI недостаточно. На x86_64 AOSP описывает тестирование незащищённых VM. Выполнение приложения на AVD не доказывает доступность вложенной виртуализации или pKVM телефона.

[VirtualDeviceManager](https://developer.android.com/reference/android/companion/virtual/VirtualDeviceManager) управляет виртуальными устройствами и дисплеями, не загружает отдельную ОС. Изолированный анализатор, локальные сохранения и рабочие профили не являются гостевой VM.

Возвращаться к прототипу имеет смысл при появлении доступного обычному приложению официального интерфейса и документированного графического гостя. Критерии испытания — подтверждение отдельной загрузки ОС, запуск собственного APK без изменения SHA-256, кадр и ответ на ввод, независимые сохранения после перезапуска и отказ чтения приватных данных хоста.
