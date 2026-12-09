package ru.metrospb.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class RouteResultFormattingTest {
    @Test
    void roundsDurationsToNearestWholeMinuteForDisplay() {
        assertEquals("0 мин", RouteResult.formatDuration(0));
        assertEquals("0 мин", RouteResult.formatDuration(29));
        assertEquals("1 мин", RouteResult.formatDuration(30));
        assertEquals("2 мин", RouteResult.formatDuration(149));
        assertEquals("3 мин", RouteResult.formatDuration(150));
        assertEquals("6 мин", RouteResult.formatDuration(348));
        assertEquals("12 мин", RouteResult.formatDuration(725));
    }

    @Test
    void rejectsNegativeDuration() {
        assertThrows(IllegalArgumentException.class, () -> RouteResult.formatDuration(-1));
    }
}
