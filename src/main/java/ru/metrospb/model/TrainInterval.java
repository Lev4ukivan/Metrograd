package ru.metrospb.model;

import java.time.LocalTime;
import java.util.Objects;

/** Диапазон интервала между поездами для линии, дня недели и периода суток. */
public record TrainInterval(
        String lineId,
        DayType dayType,
        LocalTime periodStart,
        LocalTime periodEnd,
        long minimumHeadwaySeconds,
        long maximumHeadwaySeconds
) {
    public TrainInterval {
        Objects.requireNonNull(lineId, "lineId");
        Objects.requireNonNull(dayType, "dayType");
        Objects.requireNonNull(periodStart, "periodStart");
        Objects.requireNonNull(periodEnd, "periodEnd");
        if (lineId.isBlank() || minimumHeadwaySeconds <= 0
                || maximumHeadwaySeconds < minimumHeadwaySeconds) {
            throw new IllegalArgumentException("Некорректные данные интервала движения");
        }
    }

    /** Проверяет попадание времени в период; правая граница 00:00 не включается. */
    public boolean contains(LocalTime time) {
        Objects.requireNonNull(time, "time");
        if (periodEnd.equals(LocalTime.MIDNIGHT)) {
            // Полночь — исключительная граница периода, а не ещё одна минута работы.
            return !time.isBefore(periodStart) && !time.equals(LocalTime.MIDNIGHT);
        }
        return !time.isBefore(periodStart) && time.isBefore(periodEnd);
    }
}
