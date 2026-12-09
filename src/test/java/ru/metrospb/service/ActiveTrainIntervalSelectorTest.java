package ru.metrospb.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import ru.metrospb.model.DayType;
import ru.metrospb.model.TrainInterval;

class ActiveTrainIntervalSelectorTest {
    private final ActiveTrainIntervalSelector selector = new ActiveTrainIntervalSelector();

    @Test
    void selectsTheWeekdayPeriodContainingDeviceTime() {
        TrainInterval morning = interval(DayType.WEEKDAY, "05:45", "08:00", 105, 480);
        TrainInterval daytime = interval(DayType.WEEKDAY, "08:00", "09:00", 105, 210);

        Map<String, TrainInterval> selected = selector.selectActiveIntervals(
                List.of(morning, daytime), LocalDateTime.of(2026, 12, 7, 7, 59));

        assertEquals(morning, selected.get("L1"));
        assertEquals(146L, selector.expectedWaitSecondsByLine(selected).get("L1"));
    }

    @Test
    void switchesToTheNextPeriodAtItsStartBoundary() {
        TrainInterval morning = interval(DayType.WEEKDAY, "05:45", "08:00", 105, 480);
        TrainInterval daytime = interval(DayType.WEEKDAY, "08:00", "09:00", 105, 210);

        Map<String, TrainInterval> selected = selector.selectActiveIntervals(
                List.of(morning, daytime), LocalDateTime.of(2026, 12, 7, 8, 0));

        assertEquals(daytime, selected.get("L1"));
        assertEquals(79L, selector.expectedWaitSecondsByLine(selected).get("L1"));
    }

    @Test
    void selectsSaturdayDataInsteadOfWeekdayData() {
        TrainInterval weekday = interval(DayType.WEEKDAY, "09:00", "17:00", 105, 330);
        TrainInterval saturday = interval(DayType.SATURDAY, "09:00", "17:00", 165, 360);

        Map<String, TrainInterval> selected = selector.selectActiveIntervals(
                List.of(weekday, saturday), LocalDateTime.of(2026, 12, 5, 12, 0));

        assertEquals(saturday, selected.get("L1"));
        assertEquals(131L, selector.expectedWaitSecondsByLine(selected).get("L1"));
    }

    @Test
    void returnsNoIntervalsOutsidePublishedServicePeriods() {
        TrainInterval morning = interval(DayType.WEEKDAY, "05:45", "08:00", 105, 480);

        Map<String, TrainInterval> selected = selector.selectActiveIntervals(
                List.of(morning), LocalDateTime.of(2026, 12, 7, 3, 0));

        assertEquals(Map.of(), selected);
    }

    @Test
    void rejectsOverlappingIntervalsForTheSameLine() {
        TrainInterval first = interval(DayType.WEEKDAY, "05:45", "09:00", 105, 480);
        TrainInterval second = interval(DayType.WEEKDAY, "08:00", "10:00", 105, 210);

        assertThrows(IllegalStateException.class, () -> selector.selectActiveIntervals(
                List.of(first, second), LocalDateTime.of(2026, 12, 7, 8, 30)));
    }

    @Test
    void findsTheSameDaysOpeningAfterTheNightBreak() {
        List<TrainInterval> intervals = List.of(
                interval(DayType.WEEKDAY, "05:45", "08:00", 105, 480),
                interval(DayType.WEEKDAY, "19:00", "00:00", 120, 540)
        );

        Optional<LocalDateTime> next = selector.nextServiceStart(
                intervals, LocalDateTime.of(2026, 12, 7, 2, 30));

        assertTrue(next.isPresent());
        assertEquals(LocalDateTime.of(2026, 12, 7, 5, 45), next.get());
    }

    @Test
    void findsNextCalendarDaysOpeningWhenSearchStartsAfterServiceEnd() {
        List<TrainInterval> intervals = List.of(
                interval(DayType.WEEKDAY, "05:45", "08:00", 105, 480),
                interval(DayType.WEEKDAY, "19:00", "00:00", 120, 540),
                interval(DayType.SATURDAY, "05:45", "08:00", 150, 480)
        );

        Optional<LocalDateTime> next = selector.nextServiceStart(
                intervals, LocalDateTime.of(2026, 12, 7, 23, 59));

        assertTrue(next.isPresent());
        assertEquals(LocalDateTime.of(2026, 12, 8, 5, 45), next.get());
    }

    @Test
    void midnightIsTheExclusiveEndOfTheLastServicePeriod() {
        TrainInterval evening = interval(DayType.WEEKDAY, "19:00", "00:00", 120, 540);

        assertTrue(evening.contains(LocalTime.of(23, 59, 59)));
        assertFalse(evening.contains(LocalTime.MIDNIGHT));
        assertFalse(evening.contains(LocalTime.of(0, 1)));
    }

    private TrainInterval interval(DayType dayType, String start, String end,
                                   long minimumSeconds, long maximumSeconds) {
        return new TrainInterval("L1", dayType, LocalTime.parse(start), LocalTime.parse(end),
                minimumSeconds, maximumSeconds);
    }
}
