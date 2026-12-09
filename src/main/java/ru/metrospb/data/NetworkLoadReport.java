package ru.metrospb.data;

import ru.metrospb.model.MetroGraph;

/** Итог загрузки справочных CSV-файлов сети. */
public record NetworkLoadReport(
        MetroGraph graph,
        int loadedMovementEdges,
        int skippedMovementEdges,
        int loadedTransferEdges,
        int skippedTransferEdges
) {
    /** Возвращает суммарное число загруженных рёбер движения и переходов. */
    public int totalLoadedEdges() {
        return loadedMovementEdges + loadedTransferEdges;
    }

    /** Возвращает суммарное число связей, у которых отсутствовало время. */
    public int totalSkippedEdges() {
        return skippedMovementEdges + skippedTransferEdges;
    }
}
