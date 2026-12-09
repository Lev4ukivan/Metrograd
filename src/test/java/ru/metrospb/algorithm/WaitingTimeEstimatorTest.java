package ru.metrospb.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import ru.metrospb.model.DayType;
import ru.metrospb.model.TrainInterval;
import ru.metrospb.service.WaitingTimeEstimate;
import ru.metrospb.service.WaitingTimeEstimator;

class WaitingTimeEstimatorTest {
    @Test
    void calculatesWaitRangeAsHalfOfHeadwayRange() {
        TrainInterval interval = new TrainInterval(
                "L1", DayType.WEEKDAY,
                LocalTime.of(8, 0), LocalTime.of(9, 0),
                105, 210
        );

        WaitingTimeEstimate result = new WaitingTimeEstimator().estimate(interval);

        assertEquals(53, result.minimumSeconds());
        assertEquals(79, result.nominalSeconds());
        assertEquals(105, result.maximumSeconds());
    }

    @Test
    void includesEveningPeriodUntilMidnight() {
        TrainInterval interval = new TrainInterval(
                "L1", DayType.WEEKDAY,
                LocalTime.of(19, 0), LocalTime.MIDNIGHT,
                120, 300
        );

        assertTrue(interval.contains(LocalTime.of(23, 59)));
        assertFalse(interval.contains(LocalTime.of(18, 59)));
    }
}
