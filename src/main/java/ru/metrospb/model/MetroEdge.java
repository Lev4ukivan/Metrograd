package ru.metrospb.model;

import java.util.Objects;

/** Направленное взвешенное ребро графа метрополитена. */
public record MetroEdge(
        String id,
        String fromStationId,
        String toStationId,
        ConnectionType type,
        long timeSeconds,
        boolean enabled
) {
    public MetroEdge {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(fromStationId, "fromStationId");
        Objects.requireNonNull(toStationId, "toStationId");
        Objects.requireNonNull(type, "type");
        if (id.isBlank() || fromStationId.isBlank() || toStationId.isBlank()) {
            throw new IllegalArgumentException("Идентификаторы ребра и вершин не должны быть пустыми");
        }
        if (fromStationId.equals(toStationId)) {
            throw new IllegalArgumentException("Ребро не может соединять вершину саму с собой");
        }
        if (timeSeconds <= 0) {
            throw new IllegalArgumentException("Время ребра должно быть больше нуля");
        }
    }
}
