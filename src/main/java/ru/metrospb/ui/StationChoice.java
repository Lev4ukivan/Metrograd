package ru.metrospb.ui;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import ru.metrospb.model.StationNode;

/** Вариант станции в поле поиска с перечнем доступных платформ. */
record StationChoice(String name, List<StationNode> platforms) {
    /** Создаёт вариант выбора и сохраняет неизменяемый список его платформ. */
    StationChoice {
        platforms = List.copyOf(platforms);
    }

    /** Возвращает номера всех линий, представленных в варианте выбора. */
    String lineLabel() {
        return platforms.stream()
                .map(StationChoice::lineNumber)
                .distinct()
                .collect(Collectors.joining(", "));
    }

    /** Проверяет доступность хотя бы одной платформы пассажирам. */
    boolean isPassengerAccessible() {
        return platforms.stream().anyMatch(StationNode::passengerAccessible);
    }

    /** Формирует строку для поиска по названию станции и номеру линии. */
    String searchText() {
        String officialNames = platforms.stream()
                .map(StationNode::name)
                .collect(Collectors.joining(" "));
        return normalizeForSearch(name + " " + lineLabel() + " " + officialNames);
    }

    /** Возвращает подпись под названием станции в выпадающем списке. */
    String pickerSubtitle() {
        String subtitle = "Линия " + lineLabel();
        return isPassengerAccessible() ? subtitle : subtitle + " · временно закрыта";
    }

    /** Извлекает номер линии из её идентификатора. */
    private static String lineNumber(StationNode station) {
        return station.lineId().startsWith("L")
                ? station.lineId().substring(1)
                : station.lineId();
    }

    static String normalizeForSearch(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT)
                .replace('ё', 'е')
                .replace('-', ' ')
                .replace('·', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }
}
