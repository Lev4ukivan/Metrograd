package ru.metrospb;

import java.nio.file.Path;

/** Общие пути к данным и локальным файлам приложения. */
public final class AppPaths {
    private static final String DATA_DIRECTORY_PROPERTY = "metrograd.data-dir";

    private AppPaths() {
    }

    /**
     * Возвращает каталог справочных CSV.
     * В упакованном приложении путь задаёт jpackage через APPDIR,
     * а при запуске из IntelliJ используется data/reference проекта.
     */
    public static Path referenceDataDirectory() {
        String configuredDirectory = System.getProperty(DATA_DIRECTORY_PROPERTY);
        if (configuredDirectory != null && !configuredDirectory.isBlank()) {
            return Path.of(configuredDirectory).toAbsolutePath().normalize();
        }
        return Path.of("data", "reference").toAbsolutePath().normalize();
    }

    /**
     * Возвращает каталог журналов. В режиме разработки журналы остаются
     * в папке проекта, а в упакованном приложении сохраняются в профиле пользователя.
     */
    public static Path logDirectory() {
        String configuredDirectory = System.getProperty("metrograd.log-dir");
        if (configuredDirectory != null && !configuredDirectory.isBlank()) {
            return Path.of(configuredDirectory).toAbsolutePath().normalize();
        }

        if (System.getProperty(DATA_DIRECTORY_PROPERTY) == null) {
            return Path.of("logs").toAbsolutePath().normalize();
        }

        Path home = Path.of(System.getProperty("user.home"));
        String operatingSystem = System.getProperty("os.name", "").toLowerCase();
        if (operatingSystem.contains("win")) {
            String localAppData = System.getenv("LOCALAPPDATA");
            Path base = localAppData == null || localAppData.isBlank()
                    ? home.resolve("AppData").resolve("Local")
                    : Path.of(localAppData);
            return base.resolve("Metrograd").resolve("logs");
        }
        if (operatingSystem.contains("mac")) {
            return home.resolve("Library").resolve("Logs").resolve("Metrograd");
        }
        return home.resolve(".metrograd").resolve("logs");
    }
}
