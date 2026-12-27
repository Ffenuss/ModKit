# Сверка веток ModKit от 27 декабря 2026 года

Контрольная точка — [97f24135](https://github.com/Ffenuss/ModKit/commit/97f241358e6366f24609a10c55b13d1c797d92bc) в PR №61. На этот момент проверены все 44 открытых PR. Таблица фиксирует историю коммитов. Наличие функции устанавливается отдельно по коду и проверкам.

## Выбор основы

- Из 44 PR у 17 (№44–60) вершины уже входят в историю №61. Повторно переносить эти ветки целиком не требуется.
- Остальные 26 веток разошлись с №61. Для 12 из них достаточно начать проверку с общей линии №31. Суммировать числа в таблице нельзя, потому что часть истории общая.
- [Относительно main](https://github.com/Ffenuss/ModKit/compare/22c78ce8db291b39ec0f6937ad6acc0de872059d...97f241358e6366f24609a10c55b13d1c797d92bc) контрольная точка содержит 197 собственных коммитов. Два самостоятельных изменения main касаются README и workflow opencode.yml. При подготовке интеграции следует сохранить их после проверки конфигурации и разрешить расхождения документации.
- [Линия №31](https://github.com/Ffenuss/ModKit/pull/31) содержит версию 0.0.47. От [55cbec48](https://github.com/Ffenuss/ModKit/commit/55cbec48dfd43aa94b89fc506bd3409622c8f7a8) до её вершины ещё 27 коммитов. Номер версии в рабочей линии №61 остался 0.0.30. Для выпуска нужно отдельно проверить идентификаторы приложений, versionCode и преемственность подписи каждого канала.
- В №7 отдельный коммит 51b8a55e объединяет изменения моста Space. В №61 уже есть SpaceLegacyMenuBridge и проверки доступности публичного экрана запуска. Сначала сравнить поведение этих реализаций. Разница в истории сама по себе не доказывает потерю функциональности.

## Проверки перед объединением

1. Сохранить разделение установленного приложения и импортированного файла даже при одинаковом SHA-256. В первом режиме исключить установку. Для второго проверять конфликт подписи и отказ без удаления оригинала.
2. Проверить на API 29 и 35 обычный запуск, изолированный тест импорта, скрытые по умолчанию профили, блокировку поддельного профиля и выбор проверенного профиля.
3. Сопоставить каталог движков, диагностику и интерфейс из №31 с текущей веткой. Для каждого переносимого модуля зафиксировать входные данные, границы поддержки и результаты испытаний. Использовать собственные тестовые приложения.
4. Перед выпуском проверить запуск на физическом ARM64, сохранение настроек после обновления и восстановление после отмены. Тестовые приложения и эмулятор не подтверждают универсальную совместимость.

## Снимок открытых PR

Для каждого PR GitHub Compare получил base = SHA вершины PR и head = контрольная точка. Столбец «Вне №61» соответствует behind_by. Для разошедшихся историй проведено дополнительное сравнение с ad9b237e (№31).

| PR | Коммит | Вне №61 | Положение | Ветка |
|---|---|---:|---|---|
| [#6](https://github.com/Ffenuss/ModKit/pull/6) | [cee7a92d](https://github.com/Ffenuss/ModKit/commit/cee7a92d62921762e731d446066cb8f831bbc17b) | 15 | Отдельная линия | `feature/behavioral-evidence-v3` |
| [#7](https://github.com/Ffenuss/ModKit/pull/7) | [51b8a55e](https://github.com/Ffenuss/ModKit/commit/51b8a55ef2ab915c430ef86acd771c3a2caa2c3e) | 1 | Отдельная линия | `audit/automod-reliability-20260924` |
| [#8](https://github.com/Ffenuss/ModKit/pull/8) | [fa4a510a](https://github.com/Ffenuss/ModKit/commit/fa4a510aac4577d82def52c187b3275ac624eeae) | 7 | В истории №31 | `fix/api29-packageinstaller-confirmation-20260925` |
| [#9](https://github.com/Ffenuss/ModKit/pull/9) | [774e0821](https://github.com/Ffenuss/ModKit/commit/774e0821e32b3f3091ba5f40627191a0c00fa8dc) | 12 | В истории №31 | `fix/il2cpp-extraction-progress-20260925` |
| [#10](https://github.com/Ffenuss/ModKit/pull/10) | [03589a59](https://github.com/Ffenuss/ModKit/commit/03589a5949cdd9e7ed1724ea38cc4d42e30b0ca5) | 31 | В истории №31 | `feature/native-runtime-overlay-20260925` |
| [#11](https://github.com/Ffenuss/ModKit/pull/11) | [7c1f2d62](https://github.com/Ffenuss/ModKit/commit/7c1f2d628e015a84e87cc477ebd045a58ecaf852) | 35 | Отдельная линия | `audit/engine-coverage-installer-20260925` |
| [#12](https://github.com/Ffenuss/ModKit/pull/12) | [56956c5f](https://github.com/Ffenuss/ModKit/commit/56956c5f371de68ac7729aaf69146503b6fffde2) | 34 | Отдельная линия | `fix/kotlinx-gameplay-false-positives-20260925` |
| [#13](https://github.com/Ffenuss/ModKit/pull/13) | [ab9b055e](https://github.com/Ffenuss/ModKit/commit/ab9b055eb68a30f2f526cc11b8fb3b98e3951034) | 35 | В истории №31 | `fix/il2cpp-validated-metadata-routing-20260925` |
| [#14](https://github.com/Ffenuss/ModKit/pull/14) | [75cb9ec5](https://github.com/Ffenuss/ModKit/commit/75cb9ec5539b078fc75314202b4700010bd6c598) | 52 | Отдельная линия | `feat/il2cpp-unbounded-disk-bindings-20260925` |
| [#15](https://github.com/Ffenuss/ModKit/pull/15) | [f8c099c3](https://github.com/Ffenuss/ModKit/commit/f8c099c321acb607f42713b05a1d994425f35850) | 66 | Отдельная линия | `feat/unreal-asset-inventory-20260925` |
| [#16](https://github.com/Ffenuss/ModKit/pull/16) | [c3281c38](https://github.com/Ffenuss/ModKit/commit/c3281c386c7cd7249fd5c3fabe8303b533dfa2d2) | 78 | В истории №31 | `feat/flutter-asset-manifest-20260925` |
| [#17](https://github.com/Ffenuss/ModKit/pull/17) | [5b2abfe4](https://github.com/Ffenuss/ModKit/commit/5b2abfe443217e04110236f4c1b2f2fe835b69e5) | 84 | В истории №31 | `fix/elf-progress-watchdog-20260925` |
| [#18](https://github.com/Ffenuss/ModKit/pull/18) | [f7bb8ebc](https://github.com/Ffenuss/ModKit/commit/f7bb8ebc4833cf98cf0a91e14fe931004004e2fa) | 91 | В истории №31 | `release/0.0.31-integrated-analyzers-20260926` |
| [#19](https://github.com/Ffenuss/ModKit/pull/19) | [b867b6ca](https://github.com/Ffenuss/ModKit/commit/b867b6caa6988686bf2b53cea4e7e34a35791c54) | 95 | В истории №31 | `feature/engine-run-diagnostics-20260926` |
| [#20](https://github.com/Ffenuss/ModKit/pull/20) | [b3dc4c52](https://github.com/Ffenuss/ModKit/commit/b3dc4c52dfbf985807937dadf0fda856b73cff42) | 101 | В истории №31 | `feature/native-overlay-e2e-20260926` |
| [#21](https://github.com/Ffenuss/ModKit/pull/21) | [d3837b84](https://github.com/Ffenuss/ModKit/commit/d3837b8490392ac9156b1b4aa7a516638644cd1d) | 105 | В истории №31 | `feature/dex-runtime-overlay-20260927` |
| [#22](https://github.com/Ffenuss/ModKit/pull/22) | [3933baff](https://github.com/Ffenuss/ModKit/commit/3933baff576a563adf5b2ba7f589326b0a6062ad) | 107 | В истории №31 | `fix/single-overlay-menu-20260927` |
| [#23](https://github.com/Ffenuss/ModKit/pull/23) | [aa956744](https://github.com/Ffenuss/ModKit/commit/aa956744a58fb14921550063768e70dbabd0abd6) | 109 | Отдельная линия | `feature/engine-resource-mods-20260928` |
| [#24](https://github.com/Ffenuss/ModKit/pull/24) | [e6a95da4](https://github.com/Ffenuss/ModKit/commit/e6a95da4a71c512eb163f50582b7287636d1c949) | 116 | Отдельная линия | `fix/flutter-resource-e2e-20260929` |
| [#25](https://github.com/Ffenuss/ModKit/pull/25) | [11871b05](https://github.com/Ffenuss/ModKit/commit/11871b05f261427314dc3c57a5efbcdb63bd5322) | 122 | Отдельная линия | `fix/simple-mode-reversible-only-20260929` |
| [#26](https://github.com/Ffenuss/ModKit/pull/26) | [969a0bbb](https://github.com/Ffenuss/ModKit/commit/969a0bbbb354f8d8828e90f8fb76c8af8c0b874e) | 125 | Отдельная линия | `feat/install-compat-detector-20260929` |
| [#27](https://github.com/Ffenuss/ModKit/pull/27) | [553cbb1d](https://github.com/Ffenuss/ModKit/commit/553cbb1dcbc6625d77e2f0db39f94c00304cd3ed) | 168 | Отдельная линия | `feat/installer-local-adaptation-20260929` |
| [#28](https://github.com/Ffenuss/ModKit/pull/28) | [040db0d7](https://github.com/Ffenuss/ModKit/commit/040db0d77b1877d426fefe74aa5b875929c264f1) | 74 | Отдельная линия | `feature/aniimo-loader-foundation` |
| [#29](https://github.com/Ffenuss/ModKit/pull/29) | [92b8d4e1](https://github.com/Ffenuss/ModKit/commit/92b8d4e189ab367d67f13e3496015c80a9b10ccb) | 153 | В истории №31 | `feature/space-host-first-stage-20261007` |
| [#30](https://github.com/Ffenuss/ModKit/pull/30) | [6d055c13](https://github.com/Ffenuss/ModKit/commit/6d055c133fb0ab78e0ace438fcd5535c71a78c7f) | 137 | Отдельная линия | `feature/space-profile-notifications` |
| [#31](https://github.com/Ffenuss/ModKit/pull/31) | [ad9b237e](https://github.com/Ffenuss/ModKit/commit/ad9b237ed1fff50a0acd1acdb135ab59a84ee7e3) | 218 | Отдельная линия | `feature/space-live-state-20261009` |
| [#44](https://github.com/Ffenuss/ModKit/pull/44) | [0dcea50b](https://github.com/Ffenuss/ModKit/commit/0dcea50ba6f4af0deed7a46a9e2e1cadc3640c3a) | 0 | Уже в истории №61 | `fix/space-selection-provider-sync-20261104` |
| [#45](https://github.com/Ffenuss/ModKit/pull/45) | [27ac0e93](https://github.com/Ffenuss/ModKit/commit/27ac0e9398c6ecfcc71da868f7ba310d3129bb88) | 0 | Уже в истории №61 | `feature/space-companion-handoff-20261104` |
| [#46](https://github.com/Ffenuss/ModKit/pull/46) | [ae34483e](https://github.com/Ffenuss/ModKit/commit/ae34483ef73219ff43435a5fa315e23754121f22) | 0 | Уже в истории №61 | `feature/space-multigame-catalog-20261104` |
| [#47](https://github.com/Ffenuss/ModKit/pull/47) | [df9020ef](https://github.com/Ffenuss/ModKit/commit/df9020ef869aaabb4320c4bcd51391065d3c77f0) | 0 | Уже в истории №61 | `feature/space-overlay-shell-20261104` |
| [#48](https://github.com/Ffenuss/ModKit/pull/48) | [f8894221](https://github.com/Ffenuss/ModKit/commit/f88942217884003332fdc185aa77a7b7859f0ed5) | 0 | Уже в истории №61 | `feature/space-owned-runtime-toggle-20261104` |
| [#49](https://github.com/Ffenuss/ModKit/pull/49) | [ac3b354a](https://github.com/Ffenuss/ModKit/commit/ac3b354a3713f32bbfec50ca30df4e38980c6e7e) | 0 | Уже в истории №61 | `feature/space-live-recipe-contract-v2-20261104` |
| [#50](https://github.com/Ffenuss/ModKit/pull/50) | [17c4bc2a](https://github.com/Ffenuss/ModKit/commit/17c4bc2ae802878caeeb1ae3759b93e1e00ff21c) | 0 | Уже в истории №61 | `feature/space-probe-native-control-v1-20261105` |
| [#51](https://github.com/Ffenuss/ModKit/pull/51) | [9bf0c2df](https://github.com/Ffenuss/ModKit/commit/9bf0c2dfae34207f274644024e0de37bbf2a72f5) | 0 | Уже в истории №61 | `feature/space-native-fixture-e2e-20261105` |
| [#52](https://github.com/Ffenuss/ModKit/pull/52) | [2f852baf](https://github.com/Ffenuss/ModKit/commit/2f852bafaf52292df7f0d844d6f785fe0a44619e) | 0 | Уже в истории №61 | `feature/space-probe-visibility-20261108` |
| [#53](https://github.com/Ffenuss/ModKit/pull/53) | [c921cb06](https://github.com/Ffenuss/ModKit/commit/c921cb0620d5175a4ac4cf308d7cccce2cbb54f9) | 0 | Уже в истории №61 | `feature/space-arm64-native-proof-20261108` |
| [#54](https://github.com/Ffenuss/ModKit/pull/54) | [b65f2de3](https://github.com/Ffenuss/ModKit/commit/b65f2de3ebe59c2c5d1507d13b57051fb523d024) | 0 | Уже в истории №61 | `feature/space-arm64-live-device-gate-20261108` |
| [#55](https://github.com/Ffenuss/ModKit/pull/55) | [8f5bc97c](https://github.com/Ffenuss/ModKit/commit/8f5bc97c4fba0e8e153307375f8d83aa95abc5e0) | 0 | Уже в истории №61 | `feature/space-native-scalar-export-discovery-20261108` |
| [#56](https://github.com/Ffenuss/ModKit/pull/56) | [83577295](https://github.com/Ffenuss/ModKit/commit/83577295057c9179cf136e710de90794423f14da) | 0 | Уже в истории №61 | `feature/space-native-scalar-gameplay-bridge-20261108` |
| [#57](https://github.com/Ffenuss/ModKit/pull/57) | [62ed954e](https://github.com/Ffenuss/ModKit/commit/62ed954ef54234241e5650580431fa937bb4c629) | 0 | Уже в истории №61 | `feature/space-native-observed-effect-proof-20261108` |
| [#58](https://github.com/Ffenuss/ModKit/pull/58) | [a32edd9a](https://github.com/Ffenuss/ModKit/commit/a32edd9a6972441b39eee9f3b9d5486516c9b993) | 0 | Уже в истории №61 | `feature/space-native-replicated-effect-20261108` |
| [#59](https://github.com/Ffenuss/ModKit/pull/59) | [f05981db](https://github.com/Ffenuss/ModKit/commit/f05981db8cc7c9c1dee6e93374477f699c4b5b4e) | 0 | Уже в истории №61 | `feature/space-general-ui-metric-correlation-20261108` |
| [#60](https://github.com/Ffenuss/ModKit/pull/60) | [5e9a2e2a](https://github.com/Ffenuss/ModKit/commit/5e9a2e2a2f94ee2c9df07ff940e1215a1ef621ae) | 0 | Уже в истории №61 | `feature/space-consented-metric-recorder-20261108` |
| [#61](https://github.com/Ffenuss/ModKit/pull/61) | [97f24135](https://github.com/Ffenuss/ModKit/commit/97f241358e6366f24609a10c55b13d1c797d92bc) | 0 | Контрольная точка | `feature/space-preserve-installed-apk-safety-20261108` |
