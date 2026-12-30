# Shizuka Launcher

Ретро-лончер для Android в стиле Classic Mac OS: плоские окна с фасками, четыре dithered-палитры, пиксельные иконки 32×32 и док с действиями. Написан на Kotlin + Jetpack Compose, единственный модуль — `:app`.

## Возможности

- **Рабочий стол** — сетка 4×4 или 5×5 на страницу, минимум 5 страниц с автодобавлением при переполнении, свайп между страницами, перетаскивание иконок с анимацией перестановки и haptic-откликом (порядок сохраняется как «СВОЙ ПОРЯДОК»), сортировка А–Я / Я–А / по частоте запуска, скрытие приложений. Двойной тап по пустой ячейке или виджету часов выключает экран (через root-команду).
- **Виджет часов и даты** — компактная панель над сеткой; включается/выключается в настройках.
- **Поиск приложений** — свайп вверх по рабочему столу или кнопка `[ ПОИСК ]` в индикаторе страниц; фильтрация по названию и package name (без учёта регистра и `ё`/`е`), запуск первого результата клавишей IME Search.
- **Пиксельные иконки** — генератор на лету: 50 рукописных глифов, извлечение глифа из настоящей иконки приложения, силуэт или упорядоченный дизер 4×4; fallback — монограмма в трёх вариантах бейджа. Размер иконки 48–72 dp, подписи включаются/выключаются. Результат кешируется по `lastUpdateTime` пакета.
- **Палитры** — `GRAPHITE`, `PLATINUM`, `AMBER CRT`, `PHOSPHOR`; одна палитра задаёт и цвета интерфейса, и четыре тона иконок.
- **Док** — 5 слотов: встроенные действия (Терминал, Файлы, Браузер, Камера, Настройки) или закреплённые приложения. Приложение закрепляется перетаскиванием иконки на слот; долгое нажатие на слот переставляет слоты, а закреплённый слот можно вытянуть вверх, чтобы вернуть встроенное действие.
- **SHIZUKA CONTROL PANELS** — настройки в пяти вкладках: `ВИД`, `СТОЛ`, `ДОК`, `ПАНЕЛЬ`, `СИСТЕМА`. Новые параметры: затемнение обоев 0–80 %, виджет часов и даты, двойной тап для выключения экрана. Экспорт/импорт настроек через SAF в JSON (`schema: 1`), сброс к значениям по умолчанию.
- **Шторка и центр управления** — свайп вниз в верхней зоне экрана; уведомления через `NotificationListenerService` группируются по приложению, показывают иконку, действия и открываются по нажатию; группы сворачиваются, есть удаление уведомления/группы и `[ ОЧИСТИТЬ ]`. Плитки WI-FI / ДАННЫЕ / САМОЛЁТ / BLUETOOTH. Без root-команд переключатели открывают системные настройки.
- **Root-интеграция (опционально)** — пассивное определение root-менеджера, проверка `su -c id`, чтение версии `ksud`, перезагрузка / recovery / bootloader, выключение экрана. Выполняются только команды из фиксированного allowlist в `RootShell`, произвольные shell-команды недоступны.
- **Прозрачный фон** — окно лончера прозрачное, wallpaper виден; затемнение обоев — отдельный полупрозрачный слой 0–80 %. Верхняя полоса `statusBars` оставлена внешнему SystemUI, нижние инсеты применяет док.

## Требования

- Android 9+ (`minSdk 28`), `compileSdk`/`targetSdk` 37.
- Для сборки: JDK 25 (toolchain Gradle), Android SDK 37.
- Для root-функций и переключения сети/Bluetooth через `svc`: root-доступ (Magisk / KernelSU и т. п.).
- Для списка уведомлений: разрешение «Доступ к уведомлениям» для Shizuka Shade.
- Для Wi-Fi/Bluetooth без root: стандартные разрешения из манифеста (запрашиваются системой/настройками).

## Сборка

Версии зависимостей зафиксированы в `gradle/libs.versions.toml` (AGP 9.5.3, Kotlin/Compose plugin 2.2.10, Compose BOM 2026.05.01, Gradle 9.6.0) и рассчитаны на локальный кеш, поэтому сборка идёт с `--offline`:

```bash
# Debug APK
./gradlew :app:assembleDebug --offline --console=plain

# Release APK (lint-задачи исключены: lint-gradle отсутствует в локальном кеше)
./gradlew :app:assembleRelease --offline --console=plain \
  -x lintVitalAnalyzeRelease -x lintVitalReportRelease -x lintVitalRelease
```

APK появится в `app/build/outputs/apk/debug/app-debug.apk` (или `.../release/`). Память сборки ограничена в `gradle.properties`: Gradle daemon — 1536 МБ heap / 512 МБ metaspace, Kotlin daemon — 1024 МБ heap / 384 МБ metaspace.

### Тесты

```bash
# JVM-тесты (27 тестов)
./gradlew :app:testDebugUnitTest --offline --console=plain

# Один класс или метод
./gradlew :app:testDebugUnitTest --offline --tests 'com.shizuka.launcher.GlyphSheetTest'

# Инструментальные тесты на подключённом устройстве (51 тест; экран должен быть разблокирован)
adb shell am instrument -w com.shizuka.launcher.test/androidx.test.runner.AndroidJUnitRunner
```

JVM-тесты:

- `GlyphSheetTest` — контактный лист всех глифов, палитры и отступы, матчеры пакетов/названий. Результат: `/tmp/opencode/glyph_sheet.png`.
- `IconReviewSheetTest` — синтетические листы стилей, различимость AUTO/DITHER/SILHOUETTE, порог альфы и монограммы. Результат: `/tmp/opencode/icon_styles_1.png`, `icon_styles_2.png`, `icon_palettes.png`.
- `SettingsJsonTest` — JSON-кодек (`schema: 1`), дефолты, clamping и отклонение чужих схем.
- `AppOrderingTest` — сортировки, пользовательский порядок, поиск/нормализация.
- `ClockFormatterTest` — форматирование времени/даты виджета часов.
- `DockSlotsTest` — нормализация, замена, перемещение и удаление закреплённых слотов.
- `ShadeGroupingTest` — группировка уведомлений по пакету и сортировка.
- `SettingsModelTest` — разбор вывода `id` (uid=0), значения по умолчанию для настроек и дока.
- `ExampleUnitTest` — шаблонный тест.

Инструментальные тесты (`app/src/androidTest/`):

- `SettingsRepositoryInstrumentedTest` — персистентность реальных SharedPreferences, экспорт/импорт/сброс, clamping, восстановление при битом JSON.
- `AppSearchOverlayTest` — поиск, пустой результат, IME Search, запуск, закрытие.
- `LauncherScreenTest` — часы, поиск, двойной тап, drag-and-drop по сетке и в док, удаление из дока, индикатор.
- `QuickPanelTest` — группировка/сворачивание, открытие уведомлений, действия, удаление, плитки.
- `SettingsWindowTest` — вкладки, контролы, сброс дока/настроек, root-кнопки и подтверждения.
- `ExampleInstrumentedTest` — шаблонный тест.

Compose-тесты используют `createComposeRule()` и требуют разблокированного экрана (каждый тест на секунду открывает пустую `ComponentActivity`). `SettingsPrefsSnapshot` и `SettingsRepositoryInstrumentedTest` сохраняют и восстанавливают реальные настройки устройства. В `app/build.gradle.kts` семейство `kotlinx-coroutines` принудительно выровнено на 1.11.0: в офлайн-кеше только эта версия `coroutines-test` имеет jar, а на устройстве coroutines из тестового и базового APK делят один classloader.

## Установка и запуск

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

После установки нажмите кнопку Home и выберите Shizuka Launcher как домашнее приложение (или задайте его в системных настройках «Приложение по умолчанию»). В Android 10+ для определения всех запускаемых приложений требуется разрешение `QUERY_ALL_PACKAGES` — оно уже объявлено в манифесте.

Для шторки уведомлений откройте **SHIZUKA CONTROL PANELS → ПАНЕЛЬ → ДОСТУП К УВЕДОМЛЕНИЯМ** и включите Shizuka Shade. Для root-функций включите **СИСТЕМА → РАЗРЕШИТЬ ROOT-КОМАНДЫ (SU)** и подтвердите запрос в root-менеджере.

## Управление

| Действие | Как |
|---|---|
| Открыть поиск | Свайп вверх по рабочему столу или `[ ПОИСК ]` в индикаторе страниц |
| Открыть шторку | Свайп вниз в верхней зоне (28 dp) под часами, по виджету часов или по индикатору страниц |
| Закрыть шторку / настройки / поиск | Кнопка `[x]`, клик по затемнению или Back |
| Переместить приложение | Долгое нажатие на иконку и перетаскивание (включает «СВОЙ ПОРЯДОК») |
| Закрепить приложение в доке | Перетащить иконку на слот дока |
| Переставить / убрать из дока | Долгое нажатие на слот и перетаскивание; закреплённый слот — потянуть вверх |
| Выключить экран | Двойной тап по пустой ячейке или виджету часов (нужны root-команды) |
| Сменить страницу | Свайп по рабочему столу, индикатор страниц или `SWITCH_PAGE` от SystemUI |
| Настройки | Плитка «Shizuka» на рабочем столе или кнопка в доке (по умолчанию слот «Настройки») |

## Архитектура

```
app/src/main/java/com/shizuka/launcher/
├── MainActivity.kt              # HOME-активность, оверлеи NONE/SETTINGS/SHADE/SEARCH, мост с SystemUI
├── data/
│   ├── AppOrdering.kt           # сортировка, поиск и нормализация запроса (чистый Kotlin)
│   ├── AppRepository.kt         # загрузка приложений и иконок на Dispatchers.IO
│   ├── ClockFormatter.kt        # время/дата виджета часов
│   ├── Json.kt                  # чистый Kotlin JSON-кодек для JVM-тестов
│   ├── LauncherSettings.kt      # LauncherSettings, DockSlot/DockSlots, SettingsJson (schema 1)
│   ├── SettingsRepository.kt    # SharedPreferences + StateFlow
│   ├── RetroIconGenerator.kt    # Android Bitmap/Drawable → 32×32 иконка
│   ├── RetroGlyphs.kt           # 50 рукописных глифов + монограммы
│   ├── RetroPixelArt.kt / PixelCanvas.kt / PixelFont.kt / IconTones.kt  # чистый Kotlin
├── system/
│   ├── RootShell.kt             # allowlist привилегированных команд (включая SCREEN_OFF)
│   ├── RootStatusRepository.kt  # определение root-менеджера и проверка su
│   ├── QuickActionsController.kt# WI-FI / ДАННЫЕ / САМОЛЁТ / BLUETOOTH
│   ├── ShadeGrouping.kt         # группировка уведомлений по пакету
│   ├── ShadeRepository.kt       # состояние подключения, уведомления, dismiss/open/action-запросы
│   └── RetroShadeService.kt     # NotificationListenerService
└── ui/
    ├── AppSearchOverlay.kt      # поиск/каталог приложений
    ├── LauncherScreen.kt        # пейджер, сетка, часы, drag-and-drop, жесты, анимация перестановки
    ├── RetroDock.kt             # док и DockAction
    ├── QuickPanel.kt            # шторка и центр управления
    ├── SettingsWindow.kt        # SHIZUKA CONTROL PANELS
    ├── RetroWidgets.kt          # общие контролы (RetroButton и др.)
    └── theme/                   # RetroPalettes, LocalRetroPalette
```

Ключевые контракты:

- **Настройки** хранятся целиком как JSON (`schema: 1`) в `SharedPreferences` (`shizuka_settings` / `settings_json_v1`). Новые поля обязаны добавляться в `SettingsJson.encode/decode` с дефолтами и ограничением диапазонов; файлы с другой схемой отклоняются. `wallpaperDim` ограничен 0–80, `showClockWidget` и `doubleTapSleep` по умолчанию включены.
- **SystemUI-мост**: широковещательные `com.retrorice.SWITCH_PAGE` (вход, Int-extra `page`) и `com.retrorice.PAGE_CHANGED` (исход, только после остановки скролла). Имена и extra `page` менять нельзя; ресивер регистрируется в `onStart`/`onStop` с `ContextCompat.RECEIVER_EXPORTED`.
- **Иконки**: конвейер «глиф → извлечение из Drawable → монограмма», общий бейдж `RetroBadge` и только активная четырёхтоновая палитра. При изменении вывода генератора или глифов поднимайте `RetroIconGenerator.VERSION` / `RetroGlyphLibrary.VERSION` — они входят в ключ кеша.
- **RootShell** не имеет API с произвольной строкой команды; добавлять можно только новые константы в `RootCommand`. Таймаут — 5 секунд.
- **Виджеты**: `Modifier.retroBevel` — `@Composable`-модификатор, цвета берёт из `LocalRetroPalette`; общие контролы лежат в `ui/RetroWidgets.kt`.

## Статус

- Debug- и release-сборки компилируются офлайн; проходят все 27 JVM-тестов и 51 инструментальный тест на SM-A530F (Android 9, API 28).
- Визуально проверены контактный лист глифов и листы стилей/палитр иконок (`/tmp/opencode/glyph_sheet.png`, `icon_styles_1.png`, `icon_styles_2.png`, `icon_palettes.png`).
- На устройстве ранее проверены вкладки настроек, Quick Panel, выбор слотов дока, скрытые приложения, SAF-экспорт, root-кнопки, переключатель Bluetooth, перетаскивание иконок внутри страницы и между страницами с сохранением порядка, плитка «Shizuka», подключение NLS-сервиса. Новые функции (поиск, drag в док, перестановка/удаление слотов, жесты, шторка с группировкой/действиями, импорт/экспорт JSON, виджет часов и затемнение) покрыты инструментальными тестами; ручная проверка SAF-пикера импорта и выключения экрана через root на устройстве не выполнялась, чтобы не менять пользовательские настройки и не блокировать экран.
