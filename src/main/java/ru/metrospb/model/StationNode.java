package ru.metrospb.model;

import java.util.Objects;

/**
 * Вершина графа, представляющая платформу конкретной линии.
 * Одна физическая станция с пересадкой может соответствовать нескольким вершинам.
 */
public record StationNode(
        String id,
        String name,
        String lineId,
        String lineName,
        int sequence,
        String transferHubId,
        boolean passengerAccessible,
        boolean trainStopAllowed
) {
    public StationNode {
        id = requireText(id, "id");
        name = requireText(name, "name");
        lineId = requireText(lineId, "lineId");
        lineName = lineName == null ? "" : lineName.trim();
        transferHubId = transferHubId == null ? "" : transferHubId.trim();
        if (sequence < 1) {
            throw new IllegalArgumentException("Порядок станции должен быть положительным");
        }
    }

    /** Проверяет обязательную текстовую характеристику платформы и удаляет пробелы по краям. */
    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field + " не должен быть null");
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(field + " не должен быть пустым");
        }
        return trimmed;
    }

    /** Возвращает название платформы с указанием линии. */
    public String displayName() {
        return lineName.isBlank() ? name + " (линия " + lineId + ")" : name + " · " + lineName;
    }
}
