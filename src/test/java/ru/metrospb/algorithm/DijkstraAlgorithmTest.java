package ru.metrospb.algorithm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ru.metrospb.demo.DemoNetwork;
import ru.metrospb.model.ConnectionType;
import ru.metrospb.model.MetroEdge;
import ru.metrospb.model.MetroGraph;
import ru.metrospb.model.StationNode;

class DijkstraAlgorithmTest {
    private final DijkstraAlgorithm algorithm = new DijkstraAlgorithm();

    @Test
    void findsFastestRouteAcrossOneTransfer() {
        RouteResult route = algorithm.findShortestRoute(DemoNetwork.create(), "L1_A", "L2_D");

        assertEquals(750, route.totalTimeSeconds());
        assertEquals(630, route.movementTimeSeconds());
        assertEquals(120, route.transferTimeSeconds());
        assertEquals(1, route.transferCount());
        assertEquals(5, route.stations().size());
        assertEquals(180L, route.movementTimeByLine().get("Линия 1").longValue());
        assertEquals(450L, route.movementTimeByLine().get("Линия 2").longValue());
    }

    @Test
    void returnsZeroTimeWhenOriginEqualsDestination() {
        RouteResult route = algorithm.findShortestRoute(DemoNetwork.create(), "L1_A", "L1_A");

        assertEquals(0, route.totalTimeSeconds());
        assertEquals(0, route.transferCount());
        assertEquals(1, route.stations().size());
    }

    @Test
    void rejectsClosedOriginStation() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "Закрытая", "L1", 1, false, false));
        graph.addStation(station("B", "Открытая", "L1", 2, true, true));
        graph.addBidirectionalEdge("M1", "A", "B", ConnectionType.MOVE, 60);

        assertThrows(IllegalArgumentException.class,
                () -> algorithm.findShortestRoute(graph, "A", "B"));
    }

    @Test
    void ignoresDisabledEdges() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L1", 2, true, true));
        graph.addStation(station("C", "В", "L1", 3, true, true));
        graph.addEdge(new MetroEdge("closed", "A", "B", ConnectionType.MOVE, 30, false));
        graph.addEdge(new MetroEdge("open", "A", "C", ConnectionType.MOVE, 60, true));
        graph.addEdge(new MetroEdge("open2", "C", "B", ConnectionType.MOVE, 60, true));

        RouteResult route = algorithm.findShortestRoute(graph, "A", "B");

        assertEquals(120, route.totalTimeSeconds());
        assertEquals(2, route.edges().size());
    }

    @Test
    void throwsWhenNoRouteExists() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L2", 1, true, true));

        assertThrows(NoRouteException.class,
                () -> algorithm.findShortestRoute(graph, "A", "B"));
    }

    @Test
    void adjacencyMatrixContainsDirectWeights() {
        MetroGraph graph = DemoNetwork.create();
        long[][] matrix = graph.toAdjacencyMatrix();
        int from = graph.getStationOrder().indexOf("L1_A");
        int to = graph.getStationOrder().indexOf("L1_B");
        int distant = graph.getStationOrder().indexOf("L2_D");

        assertEquals(180, matrix[from][to]);
        assertEquals(0, matrix[from][from]);
        assertEquals(MetroGraph.NO_CONNECTION, matrix[from][distant]);
    }

    @Test
    void addsAverageWaitOnlyWhenBoardingAndAfterTransfer() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L1", 2, true, true));
        graph.addStation(station("C", "В", "L1", 3, true, true));
        graph.addStation(new StationNode("D", "Г", "L2", "Линия 2", 1, "H1", true, true));
        graph.addStation(station("E", "Д", "L2", 2, true, true));
        graph.addEdge(new MetroEdge("M1", "A", "B", ConnectionType.MOVE, 120, true));
        graph.addEdge(new MetroEdge("M2", "B", "C", ConnectionType.MOVE, 180, true));
        graph.addEdge(new MetroEdge("T1", "C", "D", ConnectionType.TRANSFER, 60, true));
        graph.addEdge(new MetroEdge("M3", "D", "E", ConnectionType.MOVE, 240, true));

        RouteResult route = algorithm.findShortestRoute(graph, "A", "E", Map.of("L1", 90L, "L2", 120L));

        assertEquals(810, route.totalTimeSeconds());
        assertEquals(540, route.movementTimeSeconds());
        assertEquals(60, route.transferTimeSeconds());
        assertEquals(210, route.expectedWaitingTimeSeconds());
        assertEquals(1, route.transferCount());
        assertEquals(90L, route.waitingTimeByLineId().get("L1").longValue());
        assertEquals(120L, route.waitingTimeByLineId().get("L2").longValue());
    }

    @Test
    void doesNotAddWaitAtIntermediateStationsOnSameLine() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L1", 2, true, true));
        graph.addStation(station("C", "В", "L1", 3, true, true));
        graph.addEdge(new MetroEdge("M1", "A", "B", ConnectionType.MOVE, 120, true));
        graph.addEdge(new MetroEdge("M2", "B", "C", ConnectionType.MOVE, 180, true));

        RouteResult route = algorithm.findShortestRoute(graph, "A", "C", Map.of("L1", 75L));

        assertEquals(375, route.totalTimeSeconds());
        assertEquals(75, route.expectedWaitingTimeSeconds());
        assertEquals(300, route.movementTimeSeconds());
    }

    @Test
    void doesNotAddWaitingWhenOriginEqualsDestination() {
        RouteResult route = algorithm.findShortestRoute(
                DemoNetwork.create(), "L1_A", "L1_A", Map.of("L1", 120L));

        assertEquals(0, route.totalTimeSeconds());
        assertEquals(0, route.expectedWaitingTimeSeconds());
    }

    @Test
    void returnsDifferentRouteAlternativesOrderedByExpectedTime() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L1", 2, true, true));
        graph.addStation(station("C", "В", "L1", 3, true, true));
        graph.addStation(station("D", "Г", "L2", 1, true, true));
        graph.addEdge(new MetroEdge("AB", "A", "B", ConnectionType.MOVE, 60, true));
        graph.addEdge(new MetroEdge("BC", "B", "C", ConnectionType.MOVE, 60, true));
        graph.addEdge(new MetroEdge("AD", "A", "D", ConnectionType.MOVE, 90, true));
        graph.addEdge(new MetroEdge("DC", "D", "C", ConnectionType.MOVE, 90, true));

        List<RouteResult> routes = algorithm.findAlternativeRoutes(graph, "A", "C", Map.of(), 3);

        assertEquals(2, routes.size());
        assertEquals(120, routes.get(0).totalTimeSeconds());
        assertEquals(180, routes.get(1).totalTimeSeconds());
        assertNotEquals(
                routes.get(0).edges().stream().map(MetroEdge::id).toList(),
                routes.get(1).edges().stream().map(MetroEdge::id).toList()
        );
    }


    @Test
    void matrixStoresDirectedConnectionsAndKeepsTheSmallestWeight() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L1", 2, true, true));
        graph.addEdge(new MetroEdge("slow", "A", "B", ConnectionType.MOVE, 120, true));
        graph.addEdge(new MetroEdge("fast", "A", "B", ConnectionType.MOVE, 60, true));

        MetroGraph.MatrixView matrix = graph.toMatrixView(java.util.Set.of());
        int from = matrix.indexOf("A");
        int to = matrix.indexOf("B");

        assertEquals(60, matrix.weightAt(from, to));
        assertEquals("fast", matrix.edgeAt(from, to).id());
        assertEquals(MetroGraph.NO_CONNECTION, matrix.weightAt(to, from));
    }

    @Test
    void matrixViewCanExcludeAnEdgeWithoutChangingTheGraph() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L1", 2, true, true));
        graph.addEdge(new MetroEdge("AB", "A", "B", ConnectionType.MOVE, 60, true));

        MetroGraph.MatrixView excluded = graph.toMatrixView(java.util.Set.of("AB"));
        MetroGraph.MatrixView original = graph.toMatrixView(java.util.Set.of());

        assertEquals(MetroGraph.NO_CONNECTION, excluded.weightAt(excluded.indexOf("A"), excluded.indexOf("B")));
        assertEquals(60, original.weightAt(original.indexOf("A"), original.indexOf("B")));
    }

    @Test
    void returnedAdjacencyMatrixCannotChangeGraphWeights() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L1", 2, true, true));
        graph.addEdge(new MetroEdge("AB", "A", "B", ConnectionType.MOVE, 60, true));

        long[][] externalCopy = graph.toAdjacencyMatrix();
        externalCopy[0][1] = 999;
        MetroGraph.MatrixView view = graph.toMatrixView(java.util.Set.of());
        long[][] viewCopy = view.copyWeights();
        viewCopy[0][1] = 777;

        assertEquals(60, view.weightAt(view.indexOf("A"), view.indexOf("B")));
        assertEquals(60, graph.toAdjacencyMatrix()[0][1]);
    }

    @Test
    void rejectsDuplicateEdgeIdentifiers() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L1", 2, true, true));
        graph.addEdge(new MetroEdge("AB", "A", "B", ConnectionType.MOVE, 60, true));

        assertThrows(IllegalArgumentException.class,
                () -> graph.addEdge(new MetroEdge("AB", "B", "A", ConnectionType.MOVE, 60, true)));
        assertEquals(60, graph.toAdjacencyMatrix()[0][1]);
        assertEquals(MetroGraph.NO_CONNECTION, graph.toAdjacencyMatrix()[1][0]);
    }

    @Test
    void shortestPathIsCalculatedThroughTheMatrixWithDirectedEdges() {
        MetroGraph graph = new MetroGraph();
        graph.addStation(station("A", "А", "L1", 1, true, true));
        graph.addStation(station("B", "Б", "L1", 2, true, true));
        graph.addStation(station("C", "В", "L1", 3, true, true));
        graph.addEdge(new MetroEdge("AB", "A", "B", ConnectionType.MOVE, 40, true));
        graph.addEdge(new MetroEdge("BC", "B", "C", ConnectionType.MOVE, 50, true));

        RouteResult route = algorithm.findShortestRoute(graph, "A", "C");

        assertEquals(90, route.totalTimeSeconds());
        assertEquals(List.of("AB", "BC"), route.edges().stream().map(MetroEdge::id).toList());
        assertThrows(NoRouteException.class, () -> algorithm.findShortestRoute(graph, "C", "A"));
    }

    private static StationNode station(String id, String name, String lineId, int sequence,
                                       boolean passengerAccessible, boolean trainStopAllowed) {
        String lineName = "Линия " + lineId.substring(1);
        return new StationNode(id, name, lineId, lineName, sequence, "",
                passengerAccessible, trainStopAllowed);
    }
}
