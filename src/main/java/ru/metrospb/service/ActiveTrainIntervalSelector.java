package ru.metrospb.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import ru.metrospb.model.DayType;
import ru.metrospb.model.TrainInterval;

/** Выбирает действующие интервалы движения по дате и времени Санкт-Петербурга. */
public final class ActiveTrainIntervalSelector {
    private static final int SEARCH_HORIZON_DAYS = 7;

    private final WaitingTimeEstimator waitingTimeEstimator = new WaitingTimeEstimator();

    /**
     * Для каждой линии выбирает единственную запись, подходящую текущему дню недели и времени.
     * Возвращает пустую или частичную карту, если время находится вне опубликованных периодов.
     * Перекрывающиеся записи для одной линии считаются ошибкой данных.
     */
    public Map<String, TrainInterval> selectActiveIntervals(
            List<TrainInterval> intervals, LocalDateTime deviceDateTime) {
        Objects.requireNonNull(intervals, "intervals");
        Objects.requireNonNull(deviceDateTime, "deviceDateTime");

        DayType dayType = toDayType(deviceDateTime.getDayOfWeek());
        Map<String, TrainInterval> activeIntervalsByLine = new LinkedHashMap<>();
        for (TrainInterval interval : intervals) {
            if (interval.dayType() != dayType || !interval.contains(deviceDateTime.toLocalTime())) {
                continue;
            }
            TrainInterval previous = activeIntervalsByLine.putIfAbsent(interval.lineId(), interval);
            if (previous != null) {
                throw new IllegalStateException("Перекрываются интервалы для линии " + interval.lineId()
                        + " на " + dayType + " в " + deviceDateTime.toLocalTime());
            }
        }
        return Collections.unmodifiableMap(activeIntervalsByLine);
    }

    /**
     * Находит ближайшее время начала движения после указанного момента.
     * Использует самое раннее period_start для соответствующего типа дня.
     * Поиск ограничен следующими семью календарными днями.
     */
    public Optional<LocalDateTime> nextServiceStart(List<TrainInterval> intervals, LocalDateTime after) {
        Objects.requireNonNull(intervals, "intervals");
        Objects.requireNonNull(after, "after");

        for (int dayOffset = 0; dayOffset <= SEARCH_HORIZON_DAYS; dayOffset++) {
            LocalDate candidateDate = after.toLocalDate().plusDays(dayOffset);
            DayType dayType = toDayType(candidateDate.getDayOfWeek());
            Optional<LocalTime> earliestStartTime = intervals.stream()
                    .filter(interval -> interval.dayType() == dayType)
                    .map(TrainInterval::periodStart)
                    .min(LocalTime::compareTo);
            if (earliestStartTime.isEmpty()) {
                continue;
            }
            LocalDateTime candidate = candidateDate.atTime(earliestStartTime.get());
            if (candidate.isAfter(after)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /** Ожидаемое ожидание при посадке: четверть суммы минимального и максимального headway. */
    public Map<String, Long> expectedWaitSecondsByLine(Map<String, TrainInterval> activeIntervals) {
        Objects.requireNonNull(activeIntervals, "activeIntervals");
        Map<String, Long> waits = new LinkedHashMap<>();
        activeIntervals.forEach((lineId, interval) -> waits.put(
                lineId, waitingTimeEstimator.estimate(interval).nominalSeconds()));
        return Collections.unmodifiableMap(waits);
    }

    /** Преобразует день недели в один из трёх типов расписания. */
    private static DayType toDayType(DayOfWeek dayOfWeek) {
        return switch (dayOfWeek) {
            case SATURDAY -> DayType.SATURDAY;
            case SUNDAY -> DayType.SUNDAY;
            default -> DayType.WEEKDAY;
        };
    }
}
