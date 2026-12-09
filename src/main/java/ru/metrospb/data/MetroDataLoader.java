package ru.metrospb.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.DateTimeException;
import java.util.Locale;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ru.metrospb.model.ConnectionType;
import ru.metrospb.model.DayType;
import ru.metrospb.model.MetroEdge;
import ru.metrospb.model.MetroGraph;
import ru.metrospb.model.StationNode;
import ru.metrospb.model.TrainInterval;

/** Загрузка станций, направленных рёбер и интервалов из CSV-файлов с разделителем ';'. */
public final class MetroDataLoader {

    /** Загружает справочник станций и заполненные временные веса рёбер. */
    public NetworkLoadReport load(Path stationsFile, Path movementFile, Path transferFile) throws IOException {
        MetroGraph graph = new MetroGraph();
        List<Map<String, String>> stationRows = readCsv(stationsFile);
        if (stationRows.isEmpty()) {
            throw new IOException("Справочник станций пуст: " + stationsFile.toAbsolutePath());
        }
        for (Map<String, String> row : stationRows) {
            try {
                graph.addStation(toStation(row));
            } catch (IllegalArgumentException exception) {
                throw new IOException("Некорректная запись в " + stationsFile + ": " + row, exception);
            }
        }

        int loadedMovement = 0;
        int skippedMovement = 0;
        for (Map<String, String> row : readCsv(movementFile)) {
            String rawTime = value(row, "run_time_seconds");
            if (rawTime.isBlank()) {
                skippedMovement++;
                continue;
            }
            long time = parsePositiveSeconds(rawTime, "run_time_seconds", row);
            try {
                graph.addEdge(toEdge(row, ConnectionType.MOVE, time, "arc_id"));
            } catch (IllegalArgumentException exception) {
                throw new IOException("Некорректная запись в " + movementFile + ": " + row, exception);
            }
            loadedMovement++;
        }

        int loadedTransfer = 0;
        int skippedTransfer = 0;
        for (Map<String, String> row : readCsv(transferFile)) {
            String rawTime = value(row, "walk_time_seconds");
            if (rawTime.isBlank()) {
                skippedTransfer++;
                continue;
            }
            long time = parsePositiveSeconds(rawTime, "walk_time_seconds", row);
            try {
                graph.addEdge(toEdge(row, ConnectionType.TRANSFER, time, "arc_id"));
            } catch (IllegalArgumentException exception) {
                throw new IOException("Некорректная запись в " + transferFile + ": " + row, exception);
            }
            loadedTransfer++;
        }

        return new NetworkLoadReport(graph, loadedMovement, skippedMovement, loadedTransfer, skippedTransfer);
    }

    /**
     * Загружает оценку ожидания для каждой линии из line_average_waits.csv.
     * Дробная часть секунды округляется перед использованием в расчётах.
     */
    public Map<String, Long> loadAverageWaitSeconds(Path averageWaitsFile) throws IOException {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Map<String, String> row : readCsv(averageWaitsFile)) {
            String lineId = value(row, "line_id");
            String rawSeconds = value(row, "expected_wait_seconds");
            if (lineId.isBlank() || rawSeconds.isBlank()) {
                throw new IllegalArgumentException("Пустой идентификатор линии или время ожидания: " + row);
            }
            double seconds;
            try {
                seconds = Double.parseDouble(rawSeconds);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Некорректное expected_wait_seconds: " + row, exception);
            }
            if (!Double.isFinite(seconds) || seconds < 0) {
                throw new IllegalArgumentException("Ожидание должно быть конечным неотрицательным числом: " + row);
            }
            long roundedSeconds = Math.round(seconds);
            if (result.putIfAbsent(lineId, roundedSeconds) != null) {
                throw new IllegalArgumentException("Повторная оценка ожидания для линии: " + lineId);
            }
        }
        return Map.copyOf(result);
    }

    /** Загружает опубликованные диапазоны интервалов движения поездов. */
    public List<TrainInterval> loadTrainIntervals(Path intervalsFile) throws IOException {
        List<TrainInterval> intervals = new ArrayList<>();
        for (Map<String, String> row : readCsv(intervalsFile)) {
            try {
                intervals.add(toTrainInterval(row));
            } catch (IllegalArgumentException exception) {
                throw new IOException("Некорректная запись в " + intervalsFile + ": " + row, exception);
            }
        }
        return List.copyOf(intervals);
    }

    /** Преобразует строку CSV в запись интервала движения. */
    private TrainInterval toTrainInterval(Map<String, String> row) {
        return new TrainInterval(
                value(row, "line_id"),
                parseDayType(value(row, "day_type"), row),
                parseTime(value(row, "period_start"), "period_start", row),
                parseTime(value(row, "period_end"), "period_end", row),
                parsePositiveSeconds(value(row, "min_headway_seconds"), "min_headway_seconds", row),
                parsePositiveSeconds(value(row, "max_headway_seconds"), "max_headway_seconds", row)
        );
    }


    /** Разбирает тип дня независимо от региональных настроек компьютера. */
    private DayType parseDayType(String raw, Map<String, String> row) {
        try {
            return DayType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Неизвестный тип дня в записи " + row, exception);
        }
    }

    /** Разбирает время начала или окончания периода и указывает строку при ошибке. */
    private LocalTime parseTime(String raw, String field, Map<String, String> row) {
        try {
            return LocalTime.parse(raw.trim());
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Некорректное поле " + field + " в записи " + row, exception);
        }
    }

    /** Создаёт объект платформы из одной записи CSV. */
    private StationNode toStation(Map<String, String> row) {
        return new StationNode(
                value(row, "station_id"),
                value(row, "station_name"),
                value(row, "line_id"),
                value(row, "line_name"),
                parsePositiveInteger(value(row, "sequence"), "sequence", row),
                value(row, "hub_id"),
                parseBoolean(value(row, "passenger_accessible"), "passenger_accessible", row),
                parseBoolean(value(row, "train_stop_allowed"), "train_stop_allowed", row)
        );
    }

    /** Создаёт направленное ребро из строки таблицы движения или переходов. */
    private MetroEdge toEdge(Map<String, String> row, ConnectionType type, long time, String idColumn) {
        return new MetroEdge(
                value(row, idColumn),
                value(row, "from_station_id"),
                value(row, "to_station_id"),
                type,
                time,
                parseOptionalBoolean(row, "enabled", true)
        );
    }


    /** Разбирает положительный номер платформы и добавляет исходную строку в сообщение об ошибке. */
    private int parsePositiveInteger(String raw, String field, Map<String, String> row) {
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1) {
                throw new NumberFormatException("значение должно быть положительным");
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Некорректное поле " + field + " в записи " + row, exception);
        }
    }

    /** Разбирает обязательное логическое поле, не превращая произвольный текст в false. */
    private boolean parseBoolean(String raw, String field, Map<String, String> row) {
        String normalized = raw.trim().toLowerCase(java.util.Locale.ROOT);
        if ("true".equals(normalized)) {
            return true;
        }
        if ("false".equals(normalized)) {
            return false;
        }
        throw new IllegalArgumentException("Некорректное логическое поле " + field + " в записи " + row);
    }

    /** Разбирает необязательное логическое поле; пустое значение заменяет заданным по умолчанию. */
    private boolean parseOptionalBoolean(Map<String, String> row, String field, boolean defaultValue) {
        if (!row.containsKey(field) || value(row, field).isBlank()) {
            return defaultValue;
        }
        return parseBoolean(value(row, field), field, row);
    }

    /** Проверяет, что временной вес задан положительным целым числом секунд. */
    private long parsePositiveSeconds(String raw, String field, Map<String, String> row) {
        try {
            long seconds = Long.parseLong(raw.trim());
            if (seconds <= 0) {
                throw new NumberFormatException("значение должно быть положительным");
            }
            return seconds;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Некорректное поле " + field + " в записи " + row, exception);
        }
    }

    /** Возвращает очищенное значение столбца или сообщает об отсутствующем столбце. */
    private String value(Map<String, String> row, String key) {
        if (!row.containsKey(key)) {
            throw new IllegalArgumentException("В CSV отсутствует обязательный столбец: " + key);
        }
        return row.get(key) == null ? "" : row.get(key).trim();
    }

    /** Читает CSV в UTF-8 и проверяет заголовок и количество столбцов каждой записи. */
    private List<Map<String, String>> readCsv(Path file) throws IOException {
        List<Map<String, String>> rows = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) {
                throw new IOException("CSV-файл не содержит заголовок: " + file.toAbsolutePath());
            }
            List<String> headers;
            try {
                headers = parseLine(removeBom(headerLine)).stream().map(String::trim).toList();
            } catch (IllegalArgumentException exception) {
                throw new IOException("Некорректный заголовок CSV: " + file.toAbsolutePath(), exception);
            }
            validateHeaders(headers, file);
            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                List<String> values;
                try {
                    values = parseLine(line);
                } catch (IllegalArgumentException exception) {
                    throw new IOException("Некорректная CSV-строка: " + file + ", строка " + lineNumber,
                            exception);
                }
                if (values.size() != headers.size()) {
                    throw new IOException("Число столбцов не совпадает с заголовком: "
                            + file + ", строка " + lineNumber);
                }
                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 0; i < headers.size(); i++) {
                    row.put(headers.get(i).trim(), values.get(i));
                }
                rows.add(row);
            }
        }
        return rows;
    }


    /** Проверяет, что имена столбцов заполнены и не повторяются. */
    private void validateHeaders(List<String> headers, Path file) throws IOException {
        if (headers.isEmpty() || headers.stream().anyMatch(String::isBlank)) {
            throw new IOException("В CSV найдены пустые имена столбцов: " + file.toAbsolutePath());
        }
        if (headers.stream().distinct().count() != headers.size()) {
            throw new IOException("В CSV есть повторяющиеся имена столбцов: " + file.toAbsolutePath());
        }
    }

    /** Удаляет маркер BOM в начале UTF-8-файла, если он присутствует. */
    private String removeBom(String value) {
        return value.startsWith("\uFEFF") ? value.substring(1) : value;
    }

    /** Минимальный CSV-парсер с поддержкой кавычек и экранированных кавычек. */
    private List<String> parseLine(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == ';' && !quoted) {
                values.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("Незакрытая кавычка в CSV-строке: " + line);
        }
        values.add(current.toString());
        return values;
    }
}
