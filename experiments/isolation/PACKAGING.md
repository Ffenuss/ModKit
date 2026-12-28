# Распознавание формата упаковки в изолированном UID

Результат описывает наблюдаемую структуру одного файла. Уверенность относится только к совпадению признаков. Версия движка, язык исходников, жанр, работоспособность и возможности изменения игры из структуры не следуют. Версия в отчёте относится к приложению и читается из AXML.

## Правила

[Packaging.java](Packaging.java) работает только в процессе сканирования при обработке записей. Для вывода менеджер получает код фиксированного размера в существующем поле Binder. Формат ответа остаётся 360 байт. Отображение использует локальные константы. Пакет, имя исходного файла, текстовые названия и значки в правила не входят.

Библиотека должна лежать прямо в lib/ABI/. Допускаются arm64-v8a, armeabi-v7a, x86 и x86_64. Проверяются первые 20 байт ELF, класс, порядок байт, версия идентификатора, ET_DYN и e_machine. Для deflate берётся не более 4096 входных байт, вывод ограничен 20 байтами. Проверяются только 12 точных имён на четыре ABI. Нет чтения секций, символов, кода или извлечения библиотек. Требуемые библиотеки должны сочетаться в пределах одного ABI. Файлы данных сопоставляются по точному пути, заявленным ненулевым длинам и границам ZIP. Их содержимое не интерпретируется. Это эвристика, даже полный набор заголовков можно имитировать.

Файлы данных ниже указаны относительно assets/. Ссылки ведут на публичные описания сборки, исходники и примеры отдельных имён. Точные логические сочетания и уровни уверенности выбраны для этого эксперимента. Это не гарантируемая спецификация всех версий движков.

| Гипотеза | Что должно совпасть | Основание |
|---|---|---|
| Unity IL2CPP | libunity.so и libil2cpp.so, bin/Data/Managed/Metadata/global-metadata.dat | [Unity Gradle](https://docs.unity3d.com/Manual/android-gradle-project-structure.html), [сборка IL2CPP](https://docs.unity3d.com/Manual/IL2CPP.html) |
| Unity Mono | libunity.so, libmono.so либо libmonobdwgc-2.0.so и bin/Data/Managed/Assembly-CSharp.dll | [библиотеки Unity](https://docs.unity3d.com/2019.4/Documentation/Manual/MobileCrashes.html), [сборки скриптов](https://docs.unity3d.com/Manual/ScriptCompilationAssemblyDefinitionFiles.html) |
| Unreal | libUnreal.so либо libUE4.so вместе с main.obb.png | [Epic Android](https://dev.epicgames.com/documentation/unreal-engine/debugging-unreal-engine-projects-for-android-using-android-studio), [пример OBB](https://forums.unrealengine.com/t/crash-on-load-on-android-with-main-obb-png-not-found/71373) |
| Godot | libgodot_android.so и project.binary | [Android](https://docs.godotengine.org/en/4.4/contributing/development/compiling/compiling_for_android.html), [экспорт](https://docs.godotengine.org/en/stable/classes/class_diraccess.html) |
| Cocos Creator | libcocos.so либо libcocos2djs.so, main.js и src/settings.json | [сборка](https://docs.cocos.com/creator/3.2/manual/en/editor/publish/build-guide.html), [изменение формата](https://docs.cocos.com/creator/3.7/manual/en/release-notes/upgrade-guide-v3.0.html), [пример библиотеки](https://github.com/cocos/cocos-engine/issues/18074) |
| Flutter | libflutter.so и libapp.so, flutter_assets/AssetManifest.bin либо flutter_assets/AssetManifest.json | [сборка Android](https://github.com/flutter/flutter/blob/master/packages/flutter_tools/lib/src/build_system/targets/android.dart), [манифест](https://docs.flutter.dev/release/breaking-changes/asset-manifest-dot-json) |
| Гибрид Cordova | www/index.html, www/cordova.js и www/cordova_plugins.js | [проект](https://cordova.apache.org/docs/en/latest/guide/overview/project-structure.html), [Android prepare](https://github.com/apache/cordova-android/blob/master/lib/prepare.js) |
| React Native | libreactnative.so и index.android.bundle | [Gradle plugin](https://reactnative.dev/docs/react-native-gradle-plugin), [объединённая библиотека](https://reactnative.dev/blog/2024/10/23/release-0.76-new-architecture) |
| Обычная упаковка Android | classes.dex от 112 байт и resources.arsc от 12 байт в корне без lib/ и assets/ | [APK Analyzer](https://developer.android.com/studio/debug/apk-analyzer), [NDK ABI](https://developer.android.com/ndk/guides/abis) |

Высокое совпадение структуры — Unity и Flutter с двумя согласованными ELF и маркером данных. Среднее — остальные специальные наборы. Слабое — обычная Android-структура, которая не позволяет доказать наличие или отсутствие какого-либо фреймворка. Несколько полных совпадений, включая оба бэкенда Unity, дают mixed с перечислением оснований. Единственное полное совпадение имеет приоритет перед одиночными маркерами. При отсутствии полного набора и наличии лишь отдельных или некорректных признаков выводится unknown. Разнесение по split APK, отдельный OBB, нестандартные имена, иные варианты экспортёров и отладочные сборки могут исключать распознавание.

## Граница допуска

Движок не участвует в проверке профиля. Применимы только две собственные сборки из встроенного каталога. Для них менеджер сверяет SHA-256 снимка, версию, подпись установленного APK, его хэш, защищённый контракт и права. Названия доступных параметров берутся из проверенной схемы, а выбор остаётся за пользователем. У неизвестного файла нет кнопок создания профиля или запуска. Подпись неизвестного APK не проверяется.

## Испытания

[CI 52216503187](https://github.com/Ffenuss/ModKit/actions/runs/52216503187) для b3af63e прошёл на API 29 и 35. На каждом эмуляторе выполнено 16 сценариев классификации через отдельный UID. Девять положительных форм упаковки, пять неопределённых результатов (несовместимые ABI, неверный e_machine, заполнители, вложенный путь, одиночная библиотека), два смешанных (оба бэкенда Unity и Unity с Godot). Входы синтетические, включая искусственные заголовки ELF. Настоящие сборки движков не тестировались.

Через DocumentsUI проверены настройки подписанных Testgame и Reader и отказ архиву с манифестом Testgame и структурой Cordova без доверенного хэша. Повторены проверки ошибок, приватного файла, дескриптора только для чтения, отмены и очистки. После шести повторных запросов открытых снимков не обнаружено. Сторонние APK в CI не использовались.
