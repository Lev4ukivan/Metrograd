package ru.metrospb.service;

/** Оценка ожидания по диапазону интервала движения. Значения хранятся в секундах. */
public record WaitingTimeEstimate(long minimumSeconds, long nominalSeconds, long maximumSeconds) {
    public WaitingTimeEstimate {
        if (minimumSeconds < 0 || nominalSeconds < minimumSeconds || maximumSeconds < nominalSeconds) {
            throw new IllegalArgumentException("Некорректный диапазон ожидания");
        }
    }
}
