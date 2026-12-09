package ru.metrospb.service;

import java.util.Objects;
import ru.metrospb.model.TrainInterval;

/**
 * Оценивает ожидание пассажира при случайном моменте прибытия на платформу.
 * Предполагается условно постоянный интервал между поездами: E[W] = H / 2.
 */
public final class WaitingTimeEstimator {
    /** Рассчитывает нижнюю, номинальную и верхнюю оценку ожидания по диапазону интервала. */
    public WaitingTimeEstimate estimate(TrainInterval interval) {
        Objects.requireNonNull(interval, "interval");
        long minWait = (long) Math.ceil(interval.minimumHeadwaySeconds() / 2.0);
        long nominalWait = Math.round((interval.minimumHeadwaySeconds()
                + interval.maximumHeadwaySeconds()) / 4.0);
        long maxWait = (long) Math.ceil(interval.maximumHeadwaySeconds() / 2.0);
        return new WaitingTimeEstimate(minWait, nominalWait, maxWait);
    }
}
