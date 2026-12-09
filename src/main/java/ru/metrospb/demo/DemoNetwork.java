package ru.metrospb.demo;

import ru.metrospb.model.ConnectionType;
import ru.metrospb.model.MetroGraph;
import ru.metrospb.model.StationNode;

/** Небольшая искусственная сеть для демонстрации ядра; времена не относятся к реальному метро. */
public final class DemoNetwork {
    private DemoNetwork() { }

    /** Создаёт небольшую демонстрационную сеть с одной пересадкой. */
    public static MetroGraph create() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("L1_A", "Учебная", "L1", "Линия 1", 1, "", true, true));
        graph.addStation(station("L1_B", "Пересадочная", "L1", "Линия 1", 2, "H1", true, true));
        graph.addStation(station("L2_B", "Пересадочная", "L2", "Линия 2", 1, "H1", true, true));
        graph.addStation(station("L2_C", "Промежуточная", "L2", "Линия 2", 2, "", true, true));
        graph.addStation(station("L2_D", "Конечная", "L2", "Линия 2", 3, "", true, true));

        graph.addBidirectionalEdge("M1", "L1_A", "L1_B", ConnectionType.MOVE, 180);
        graph.addBidirectionalEdge("T1", "L1_B", "L2_B", ConnectionType.TRANSFER, 120);
        graph.addBidirectionalEdge("M2", "L2_B", "L2_C", ConnectionType.MOVE, 210);
        graph.addBidirectionalEdge("M3", "L2_C", "L2_D", ConnectionType.MOVE, 240);
        return graph;
    }

    /** Формирует платформу для демонстрационного графа. */
    private static StationNode station(String id, String name, String lineId, String lineName,
                                       int sequence, String hubId, boolean accessible, boolean trainStop) {
        return new StationNode(id, name, lineId, lineName, sequence, hubId, accessible, trainStop);
    }
}
