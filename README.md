# Shizuka Launcher

Ретро-лончер для Android в стиле Classic Mac OS: плоские окна с фасками, четыре dithered-палитры, пиксельные иконки 32×32 и док с действиями. Написан на Kotlin + Jetpack Compose, единственный модуль — `:app`.

## Возможности

- **Рабочий стол** — сетка 4×4 или 5×5 на страницу, минимум 5 страниц с автодобавлением при переполнении, свайп между страницами, перетаскивание иконок (порядок сохраняется как «СВОЙ ПОРЯДОК»), сортировка А–Я / Я–А / по частоте запуска, скрытие приложений.
- **Пиксельные иконки** — генератор на лету: рукописные глифы (42 штуки), извлечение глифа из настоящей иконки приложения, силуэт или упорядоченный дизер 4×4; fallback — монограмма в трёх вариантах бейджа. Размер иконки 48–72 dp, подписи включаются/выключаются. Результат кешируется по `lastUpdateTime` пакета.
- **Палитры** — `GRAPHITE`, `PLATINUM`, `AMBER CRT`, `PHOSPHOR`; одна палитра задаёт и цвета интерфейса, и четыре тона иконок.
- **Док** — 5 слотов: встроенные действия (Терминал, Файлы, Браузер, Камера, Настройки) или закреплённые приложения.
- **SHIZUKA CONTROL PANELS** — настройки в пяти вкладках: `ВИД`, `СТОЛ`, `ДОК`, `ПАНЕЛЬ`, `СИСТЕМА`. Экспорт/импорт настроек через SAF в JSON (`schema: 1`), сброс к значениям по умолчанию.
- **Шторка и центр управления** — свайп вниз от верхней зоны экрана; список уведомлений через `NotificationListenerService` с возможностью смахнуть уведомление, плитки WI-FI / ДАННЫЕ / САМОЛЁТ / BLUETOOTH. Без root-команд переключатели открывают системные настройки.
- **Root-интеграция (опционально)** — пассивное определение root-менеджера, проверка `su -c id`, чтение версии `ksud`, перезагрузка / recovery / bootloader. Выполняются только команды из фиксированного allowlist в `RootShell`, произвольные shell-команды недоступны.
- **Прозрачный фон** — окно лончера прозрачное, wallpaper виден; верхняя полоса `statusBars` оставлена внешнему SystemUI, нижние инсеты применяет док.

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

APK появится в `app/build/outputs/apk/debug/app-debug.apk` (или `.../release/`).

### Тесты

```bash
./gradlew :app:testDebugUnitTest --offline --console=plain

# Один класс или метод
./gradlew :app:testDebugUnitTest --offline --tests 'com.shizuka.launcher.GlyphSheetTest'
```

JVM-тесты:

- `GlyphSheetTest` — контактный лист всех глифов, палитры и отступы, матчеры пакетов/названий. Результат: `/tmp/opencode/glyph_sheet.png`.
- `IconReviewSheetTest` — синтетические листы стилей, различимость AUTO/DITHER/SILHOUETTE, порог альфы и монограммы. Результат: `/tmp/opencode/icon_styles_1.png`, `icon_styles_2.png`, `icon_palettes.png`.
- `SettingsModelTest` — разбор вывода `id` (uid=0), значения по умолчанию для настроек и дока.
- `ExampleUnitTest` — шаблонный тест.

`androidTest` пока остался шаблонным; `SettingsJson` использует `org.json`, который в локальных JVM-тестах представлен заглушкой, поэтому экспорт/импорт нужно проверять на устройстве.

## Установка и запуск

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

После установки нажмите кнопку Home и выберите Shizuka Launcher как домашнее приложение (или задайте его в системных настройках «Приложение по умолчанию»). В Android 10+ для определения всех запускаемых приложений требуется разрешение `QUERY_ALL_PACKAGES` — оно уже объявлено в манифесте.

Для шторки уведомлений откройте **SHIZUKA CONTROL PANELS → ПАНЕЛЬ → ДОСТУП К УВЕДОМЛЕНИЯМ** и включите Shizuka Shade. Для root-функций включите **СИСТЕМА → РАЗРЕШИТЬ ROOT-КОМАНДЫ (SU)** и подтвердите запрос в root-менеджере.

## Управление

| Действие | Как |
|---|---|
| Открыть шторку | Свайп вниз в верхней зоне экрана или по индикатору страниц |
| Закрыть шторку / настройки | Кнопка `[x]`, клик по затемнению или Back |
| Переместить приложение | Долгое нажатие на иконку и перетаскивание (включает «СВОЙ ПОРЯДОК») |
| Сменить страницу | Свайп по рабочему столу, индикатор страниц или `SWITCH_PAGE` от SystemUI |
| Настройки | Плитка «Shizuka» на рабочем столе или кнопка в доке (по умолчанию слот «Настройки») |

## Архитектура

```
app/src/main/java/com/shizuka/launcher/
├── MainActivity.kt              # HOME-активность, оверлеи SETTINGS/SHADE, мост с SystemUI
├── data/
│   ├── AppRepository.kt         # загрузка приложений и иконок на Dispatchers.IO
│   ├── LauncherSettings.kt      # LauncherSettings, DockSlot, SettingsJson (schema 1)
│   ├── SettingsRepository.kt    # SharedPreferences + StateFlow
│   ├── RetroIconGenerator.kt    # Android Bitmap/Drawable → 32×32 иконка
│   ├── RetroGlyphLibrary         # 42 рукописных глифа + монограммы
│   ├── RetroPixelArt.kt / PixelCanvas.kt / PixelFont.kt / IconTones.kt  # чистый Kotlin
├── system/
│   ├── RootShell.kt             # allowlist привилегированных команд
│   ├── RootStatusRepository.kt  # определение root-менеджера и проверка su
│   ├── QuickActionsController.kt# WI-FI / ДАННЫЕ / САМОЛЁТ / BLUETOOTH
│   ├── ShadeRepository.kt       # состояние подключения, уведомления, dismiss-запросы
│   └── RetroShadeService.kt     # NotificationListenerService
└── ui/
    ├── LauncherScreen.kt        # пейджер рабочего стола, сетка, drag-and-drop
    ├── RetroDock.kt             # док и DockAction
    ├── QuickPanel.kt            # шторка и центр управления
    ├── SettingsWindow.kt        # SHIZUKA CONTROL PANELS
    ├── RetroWidgets.kt          # общие контролы (RetroButton и др.)
    └── theme/                   # RetroPalettes, LocalRetroPalette
```

Ключевые контракты:

- **Настройки** хранятся целиком как JSON (`schema: 1`) в `SharedPreferences` (`shizuka_settings` / `settings_json_v1`). Новые поля обязаны добавляться в `SettingsJson.encode/decode` с дефолтами и ограничением диапазонов; файлы с другой схемой отклоняются.
- **SystemUI-мост**: широковещательные `com.retrorice.SWITCH_PAGE` (вход, Int-extra `page`) и `com.retrorice.PAGE_CHANGED` (исход, только после остановки скролла). Имена и extra `page` менять нельзя; ресивер регистрируется в `onStart`/`onStop` с `ContextCompat.RECEIVER_EXPORTED`.
- **Иконки**: конвейер «глиф → извлечение из Drawable → монограмма», общий бейдж `RetroBadge` и только активная четырёхтоновая палитра. При изменении вывода генератора или глифов поднимайте `RetroIconGenerator.VERSION` / `RetroGlyphLibrary.VERSION` — они входят в ключ кеша.
- **RootShell** не имеет API с произвольной строкой команды; добавлять можно только новые константы в `RootCommand`. Таймаут — 5 секунд.
- **Виджеты**: `Modifier.retroBevel` — `@Composable`-модификатор, цвета берёт из `LocalRetroPalette`; общие контролы лежат в `ui/RetroWidgets.kt`.

## Статус

- Debug- и release-сборки компилируются, все JVM-тесты проходят.
- На устройстве проверены: вкладки настроек, Quick Panel, выбор слотов дока, скрытые приложения, экспорт SAF, root-кнопки, переключатель Bluetooth, перетаскивание иконок внутри страницы и между страницами с сохранением порядка, плитка «Shizuka»; NLS-сервис `RetroShadeService` подключается после выдачи доступа.
- Не завершено: импорт настроек из SAF (экспорт готов), полная визуальная проверка переработанного генератора иконок на устройстве (пока JVM-листы и рендер в активной палитре), инструментальные тесты UI/иконок.
