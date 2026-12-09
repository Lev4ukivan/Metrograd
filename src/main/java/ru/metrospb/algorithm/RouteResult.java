package ru.metrospb.algorithm;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ru.metrospb.model.ConnectionType;
import ru.metrospb.model.MetroEdge;
import ru.metrospb.model.StationNode;

/** Результат поиска маршрута, включая расчётное ожидание при посадках на поезд. */
public record RouteResult(
        List<StationNode> stations,
        List<MetroEdge> edges,
        Map<String, Long> waitingTimeByLineId
) {
    /** Совместимый конструктор для маршрутов без учёта ожидания. */
    public RouteResult(List<StationNode> stations, List<MetroEdge> edges) {
        this(stations, edges, Map.of());
    }

    public RouteResult {
        stations = List.copyOf(stations);
        edges = List.copyOf(edges);
        waitingTimeByLineId = Collections.unmodifiableMap(new LinkedHashMap<>(waitingTimeByLineId));
        if (stations.isEmpty() || stations.size() != edges.size() + 1) {
            throw new IllegalArgumentException("Некорректная последовательность станций и рёбер");
        }
        if (waitingTimeByLineId.values().stream().anyMatch(value -> value == null || value < 0)) {
            throw new IllegalArgumentException("Время ожидания не может быть отрицательным");
        }
    }

    /** Возвращает суммарное время движения поездов в секундах. */
    public long movementTimeSeconds() {
        return edges.stream()
                .filter(edge -> edge.type() == ConnectionType.MOVE)
                .mapToLong(MetroEdge::timeSeconds)
                .sum();
    }

    /** Возвращает суммарное время пеших переходов в секундах. */
    public long transferTimeSeconds() {
        return edges.stream()
                .filter(edge -> edge.type() == ConnectionType.TRANSFER)
                .mapToLong(MetroEdge::timeSeconds)
                .sum();
    }

    /** Суммарное время движения отдельно по каждой линии маршрута. */
    public Map<String, Long> movementTimeByLine() {
        Map<String, Long> result = new LinkedHashMap<>();
        for (int i = 0; i < edges.size(); i++) {
            MetroEdge edge = edges.get(i);
            if (edge.type() != ConnectionType.MOVE) {
                continue;
            }
            StationNode fromStation = stations.get(i);
            String lineLabel = fromStation.lineName().isBlank()
                    ? fromStation.lineId() : fromStation.lineName();
            result.merge(lineLabel, edge.timeSeconds(), Long::sum);
        }
        return Collections.unmodifiableMap(result);
    }

    /** Время движения и пеших переходов без ожидания поездов. */
    public long metroTravelTimeSeconds() {
        return movementTimeSeconds() + transferTimeSeconds();
    }

    /** Суммарная внутренняя оценка ожидания на всех посадках. */
    public long expectedWaitingTimeSeconds() {
        return waitingTimeByLineId.values().stream().mapToLong(Long::longValue).sum();
    }

    /** Общее ожидаемое время: движение + переходы + ожидание при посадках. */
    public long totalTimeSeconds() {
        return metroTravelTimeSeconds() + expectedWaitingTimeSeconds();
    }

    /** Возвращает число переходов между платформами. */
    public int transferCount() {
        return (int) edges.stream().filter(edge -> edge.type() == ConnectionType.TRANSFER).count();
    }

    /** Форматирует полную длительность маршрута для интерфейса. */
    public String formatTotalTime() {
        return formatDuration(totalTimeSeconds());
    }

    /** Отображение длительности в целых минутах; исходные секунды не изменяются. */
    public static String formatDuration(long seconds) {
        if (seconds < 0) {
            throw new IllegalArgumentException("Время не может быть отрицательным");
        }
        long minutes = Math.round(seconds / 60.0);
        return minutes + " мин";
    }
}
