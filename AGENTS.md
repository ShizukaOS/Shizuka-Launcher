# AGENTS.md

## Build and test
- Debug APK: `./gradlew :app:assembleDebug --offline --console=plain`
- JVM unit tests: `./gradlew :app:testDebugUnitTest --offline --console=plain`
- One test class/method: `./gradlew :app:testDebugUnitTest --offline --tests 'com.shizuka.launcher.GlyphSheetTest'` (append `.<method>` for one case)
- Release APK: `./gradlew :app:assembleRelease --offline --console=plain -x lintVitalAnalyzeRelease -x lintVitalReportRelease -x lintVitalRelease`
- Build with `--offline`: the pinned versions in `gradle/libs.versions.toml` (AGP 9.5.3, Kotlin/Compose plugin 2.2.10, Compose BOM 2026.05.01; Gradle 9.6.0 in the wrapper) are what the local cache has. Don't bump them casually.
- `lintDebug` and plain `assembleRelease` fail offline because `com.android.tools.lint:lint-gradle:32.5.3` is missing from the local Gradle cache. Don't spend time fixing lint without network; use the release command above with the lint tasks excluded.
- `compileSdk`/`targetSdk` are 37, `minSdk` 28. AGP 9 uses built-in Kotlin (only `kotlin-compose` is applied) and its new DSL (`compileSdk { version = release(37) }`, `optimization { ... }`). R8 keep rules go in `app/src/main/keepRules/rules.keep`, not `proguard-rules.pro`.

## Current state
- Debug and release builds compile, and all JVM unit tests pass (`GlyphSheetTest` + `IconReviewSheetTest` + `SettingsModelTest` + `ExampleUnitTest`).
- Debug APK has been installed and launched on the target device without crashes; the NLS service `RetroShadeService` connects after notification-listener access is granted, and `su -c id` / `ksud -V` work through the allowlisted `RootShell`.
- On device, verified: settings tabs, Quick Panel, dock picker, hidden apps, SAF export (import not finished), root buttons, Bluetooth toggle. The redesigned icon generator has JVM review sheets only; its on-device visual check is still pending.

## Architecture and contracts
- Single module `:app`, package `com.shizuka.launcher`. `MainActivity` is the HOME activity (`MAIN` + `HOME` + `DEFAULT` + `LAUNCHER`, `singleTask`) over a transparent wallpaper window. Never paint an opaque root background. Keep the top `statusBars` inset empty for the external SystemUI taskbar; `RetroDock` applies `navigationBars`. `SettingsWindow` and `QuickPanel` apply `statusBars`/`navigationBars` insets before their background and clickable scrim so they never cover the taskbar.
- Overlays live in `MainActivity`: `Overlay.NONE|SETTINGS|SHADE`; `BackHandler` and scrim taps dismiss them. Settings is "SHIZUKA CONTROL PANELS" with tabs ВИД/СТОЛ/ДОК/ПАНЕЛЬ/СИСТЕМА (`ui/SettingsWindow.kt`).
- SystemUI bridge: do not rename `com.retrorice.SWITCH_PAGE` / `com.retrorice.PAGE_CHANGED` or the Int extra `page`. Incoming `SWITCH_PAGE` animates the pager; `PAGE_CHANGED` is sent only when scrolling settles. The receiver is registered in `onStart`/`onStop` with `ContextCompat.RECEIVER_EXPORTED` because SystemUI is another process.
- Apps come from `PackageManager` `ACTION_MAIN` + `CATEGORY_LAUNCHER`; `QUERY_ALL_PACKAGES` is required and the launcher filters out its own package. The desktop has at least 5 pages, with extra pages for overflow. Sorting/hidden apps are applied in `MainActivity`; `AppRepository.loadLaunchableApps(settings, palette)` is reloaded through `produceState` keyed by icon style, palette and retry token.
- `AppRepository` runs on `Dispatchers.IO`, calls `ensureActive()`, and isolates icon failures behind the non-throwing monogram fallback. Preserve `LauncherState` Loading/Empty/Error/Ready and don't swallow `CancellationException`. Icon cache keys use `PackageManager.getPackageInfo(packageName, 0).lastUpdateTime`, not `ApplicationInfo.lastUpdateTime`.
- Dock targets are modeled by `DockSlot` (`Builtin(DockAction)` or `Pinned`) in `data/LauncherSettings.kt`; `RetroDock` renders `settings.dockSlots`, and built-in intent candidates and the missing-app picker fallback (`RetroAppPickerDialog`) live in `MainActivity.kt`/`ui/LauncherScreen.kt`. Dock slots are edited via the picker dialog in `ui/SettingsWindow.kt`.
- System integration lives in `system/`:
  - `RootShell.kt`: enum allowlist of privileged commands only (`su -c <command>`, ~5 s timeout). Never add a public API taking an arbitrary command string.
  - `RootStatusRepository.kt`: passive root-manager detection via `PackageManager`; active `su -c id` and `ksud -V` probes only on user action, cached per process.
  - `ShadeRepository.kt` + `RetroShadeService.kt`: the NLS service is the only writer of the notification list; dismiss requests flow back through a `SharedFlow`.
  - `QuickActionsController.kt`: Wi-Fi/data/airplane/Bluetooth toggles; without enabled root commands they open system settings (data requires root).
- `minSdk` 28: guard newer APIs (`TIRAMISU` for monochrome adaptive layers and newer `PackageManager` flag overloads).

## Icon generator
- Pipeline: hand-drawn 32×32 glyph (`RetroGlyphLibrary`) → procedural extraction from the real Drawable (`RetroIconGenerator`) → pixel-font monogram. Styles: `AUTO` (clean 4-tone posterisation), `GLYPH` (hand-drawn only), `SILHOUETTE` (plate flood-fill mask on a paper badge), `DITHER` (ordered 4×4 Bayer with flat-region snapping). `Bitmap.toRetroPixelArt(targetSize: Int = 32)` keeps its default contract: 32×32 full-frame ordered dithering, fixed palette, alpha < 128 transparent.
- All icons share `RetroBadge` (27×27 rounded tile, INK outline, DARK or paper fill, hard diagonal drop shadow) and use only the active four-tone palette plus transparency.
- `PixelCanvas`, `PixelFont`, `RetroGlyphs`, `RetroPixelArt`, `IconTones` are pure Kotlin with no Android imports so JVM tests can render them. Keep Android `Bitmap`/`Drawable` code in `RetroIconGenerator`/`AppRepository`.
- Adding a glyph means: enum entry + `draw` branch + drawing + package/label matcher in `RetroGlyphs.kt`, then extend the matcher map and checks in `GlyphSheetTest`. Run that test and inspect `/tmp/opencode/glyph_sheet.png`. `IconReviewSheetTest` renders synthetic source/AUTO/DITHER/SILHOUETTE and palette sheets (`/tmp/opencode/icon_styles_1.png`, `icon_styles_2.png`, `icon_palettes.png`) and checks style distinctness, silhouette counters, alpha threshold and monograms.
- `AppRepository` cache keys include `RetroIconGenerator.VERSION`, `RetroGlyphLibrary.VERSION`, style, palette tones, glyph, component, `lastUpdateTime` and label hash. Bump the matching `VERSION` when glyph or generator output changes.
- Render icons at 32×32 with `FilterQuality.None`; icon size is a setting (48–72 dp, default 56).

## Settings and theme
- `SettingsRepository` stores the whole `LauncherSettings` as JSON (`schema: 1`) in SharedPreferences (`shizuka_settings` / `settings_json_v1`) and exposes a `StateFlow`. New settings must also update `SettingsJson.encode/decode` (defaults + range clamping); `decode` rejects any schema other than 1. SAF export/import/reset live in the СИСТЕМА tab.
- `PaletteId` lives in `data/LauncherSettings.kt`; `RetroPalettes` / `LocalRetroPalette` live in `ui/theme/Palettes.kt`. All current UI reads `LocalRetroPalette.current`; `RetroColors` in `ui/theme/Theme.kt` is a legacy Graphite-only constant object kept for reference and is not read by screens.
- `Modifier.retroBevel` is `@Composable` and resolves `Color.Unspecified` from `LocalRetroPalette`, so it cannot be called outside composition. Shared controls are in `ui/RetroWidgets.kt`; don't duplicate a private `RetroButton` in screens.
- User-facing copy and enum titles are Russian; code identifiers and comments are English.
- Tests: `GlyphSheetTest` (3 JVM tests: contact sheet, palette/margins, package matcher), `IconReviewSheetTest` (4 JVM tests: style sheets, synthetic style distinctness, alpha threshold/full-frame contract, monograms), and `SettingsModelTest` (root `uid=0` parsing, settings/dock defaults). `SettingsJson` depends on `org.json`, which is only a stub in local JVM tests, so verify export/import on device. `androidTest` is still the template; the Android icon generator and UI have no instrumentation tests.
