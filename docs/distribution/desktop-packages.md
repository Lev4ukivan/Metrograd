# Настольные сборки «Метрограда»

## Поддерживаемые платформы

| Пакет | Целевая система | Запуск |
|---|---|---|
| `Metrograd-Windows-x64.zip` | Windows x64 | `Metrograd.exe` |
| `Metrograd-macOS-AppleSilicon.zip` | macOS arm64, Apple Silicon | `Metrograd.app` |

## Состав пакета

Каждый пакет создаётся на соответствующем runner GitHub Actions с помощью `jpackage`. Внутри находятся приложение, Java Runtime, JavaFX и остальные runtime-зависимости, а также каталог `data/reference`. Пользователю не требуются установленная Java, Gradle или интернет для обычного запуска.

Исходный код компилируется с целевой версией Java 16 (`options.release = 16`). Для `jpackage` используется JDK 17, поскольку он содержит упаковщик и формирует встроенную среду выполнения Java 17. Это не меняет целевую версию байткода приложения.

## Как запускается приложение в пакете

`jpackage` подставляет `$APPDIR` в JVM-параметр `metrograd.data-dir`. Приложение обращается к CSV через `AppPaths.referenceDataDirectory()`, поэтому расположение текущей папки запуска не имеет значения. В режиме разработки, когда параметр не задан, используется `data/reference` относительно корня проекта.

Журналы записываются отдельно от каталога приложения:

- Windows: `%LOCALAPPDATA%\Metrograd\logs`;
- macOS: `~/Library/Logs/Metrograd`;
- IntelliJ IDEA: `logs` в корне проекта.

## Подпись и Gatekeeper

Пакеты не подписываются и не проходят notarization. После первой попытки запуска macOS может заблокировать приложение. Чтобы разрешить его, откройте **System Settings → Privacy & Security**, прокрутите до раздела **Security** и нажмите **Open Anyway** для «Метрограда». Подтвердите запуск в следующем окне. Выполняйте это только для ZIP, скачанного из официального GitHub Release проекта. Подробности приведены в [инструкции Apple](https://support.apple.com/en-us/102445).

## GitHub Actions

Workflow: `.github/workflows/build-desktop.yml`. Он запускается вручную из вкладки Actions или при push тега `v*`. Используются `windows-2025` (x64) и `macos-26` (arm64). При запуске по тегу после успешной сборки обоих пакетов создаётся GitHub Release с двумя ZIP-файлами.
