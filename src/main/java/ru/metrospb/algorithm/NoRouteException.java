package ru.metrospb.algorithm;

import java.io.Serial;

/** Исключение, которое возникает, если между станциями нет доступного маршрута. */
public class NoRouteException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    /** Создаёт исключение, означающее отсутствие допустимого пути между выбранными вершинами. */
    public NoRouteException(String message) {
        super(message);
    }
}
