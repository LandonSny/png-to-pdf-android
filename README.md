# PNG в PDF (Android · Rust + Jetpack Compose)

Локальное Android-приложение для конвертации **PNG, JPG и WebP** изображений в **PDF** прямо на смартфоне — быстро, без рекламы, без облака и с открытым исходным кодом.

## Основные возможности

- **100% локальная обработка на Rust**: ядро `pdf_engine` декодирует изображения, композитит прозрачные PNG на белый фон, сжимает поток (`FlateDecode` без потерь или компактный `DCTDecode` JPEG) и стримит валидный PDF 1.4 построчно на диск с минимальным потреблением RAM.
- **Два режима**: склейка нескольких картинок в **один PDF** или пакетная конвертация **«по одному»** (каждый файл в отдельный PDF).
- **Удобный импорт**: системная галерея (Photo Picker), файловый менеджер (SAF) и приём из меню **«Поделиться»** (`Share`).
- **Редактирование страниц**: сетка миниатюр, перестановка перетаскиванием (drag-and-drop), естественная сортировка по имени, поворот на 90°, удаление с отменой (Undo).
- **Гибкие настройки**: лист `Под размер` / `A4` / `Letter`, ориентация `Авто` / `Книжная` / `Альбомная`, поля, качество, тема (`Авто` / `Светлая` / `Тёмная` + Material You).
- **Вкладка «История»**: быстрый доступ, открытие и отправка созданных PDF из `Downloads/PNG2PDF`.
- **Вкладка «Логи»**: встроенный сборщик логов и крашей с фильтрами, диагностикой устройства, экспортом `.txt` и быстрым переходом к созданию Issue на GitHub.

## Архитектура

- `rust/pdf_engine/` — нативная библиотека на Rust (`cdylib` + `rlib`, JNI через `cargo-ndk`).
- `app/` — нативный Android UI на Kotlin + Jetpack Compose + Material 3 (`minSdk 26`, `targetSdk 35`).

## Сборка локально

1. Установите Rust, Android targets и `cargo-ndk`:
   ```powershell
   rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
   cargo install cargo-ndk --locked
   ```
2. Запустите тесты Rust-ядра:
   ```powershell
   cd rust/pdf_engine
   cargo test
   ```
3. Соберите `.so` библиотеки и Android APK:
   ```powershell
   .\build-rust.ps1
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```
