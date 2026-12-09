package ru.metrospb.algorithm;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.stream.Collectors;
import ru.metrospb.model.ConnectionType;
import ru.metrospb.model.MetroEdge;
import ru.metrospb.model.MetroGraph;
import ru.metrospb.model.StationNode;

/**
 * Поиск кратчайшего пути алгоритмом Дейкстры по матрице смежности.
 * Дополнительное состояние показывает, находится ли пассажир в поезде.
 */
public final class DijkstraAlgorithm {
    private static final int MAX_ALTERNATIVE_SEARCHES = 36;
    private static final int CANDIDATE_MULTIPLIER = 4;

    /** Находит кратчайший маршрут по времени движения и переходов без учёта ожидания. */
    public RouteResult findShortestRoute(MetroGraph graph, String originId, String destinationId) {
        return findShortestRoute(graph, originId, destinationId, Map.of());
    }

    /**
     * Находит маршрут с минимальным расчётным временем. Ожидание задаётся в секундах
     * отдельно для каждой линии и добавляется только перед посадкой в поезд.
     */
    public RouteResult findShortestRoute(MetroGraph graph, String originId, String destinationId,
                                         Map<String, Long> expectedWaitSecondsByLine) {
        return findShortestRoute(graph, originId, destinationId, expectedWaitSecondsByLine, Set.of());
    }

    /**
     * Возвращает несколько различных маршрутов. Альтернативы строятся повторными
     * запусками Дейкстры с временным исключением отдельных рёбер предыдущих вариантов.
     */
    public List<RouteResult> findAlternativeRoutes(MetroGraph graph, String originId, String destinationId,
                                                    Map<String, Long> expectedWaitSecondsByLine,
                                                    int maximumRoutes) {
        if (maximumRoutes < 1) {
            throw new IllegalArgumentException("Количество вариантов должно быть не меньше одного");
        }

        RouteResult primary = findShortestRoute(graph, originId, destinationId, expectedWaitSecondsByLine);
        if (maximumRoutes == 1 || primary.edges().isEmpty()) {
            return List.of(primary);
        }

        List<RouteResult> discovered = new ArrayList<>();
        Set<String> signatures = new LinkedHashSet<>();
        Deque<RouteResult> frontier = new ArrayDeque<>();
        discovered.add(primary);
        signatures.add(routeSignature(primary));
        frontier.addLast(primary);
        discoverAlternatives(graph, originId, destinationId, expectedWaitSecondsByLine,
                maximumRoutes, discovered, signatures, frontier);
        return discovered.stream()
                .sorted(Comparator.comparingLong(RouteResult::totalTimeSeconds)
                        .thenComparingInt(RouteResult::transferCount))
                .limit(maximumRoutes)
                .toList();
    }

    private void discoverAlternatives(MetroGraph graph, String originId, String destinationId,
                                      Map<String, Long> expectedWaitSecondsByLine, int maximumRoutes,
                                      List<RouteResult> discovered, Set<String> signatures,
                                      Deque<RouteResult> frontier) {
        int searches = 0;
        while (!frontier.isEmpty()
                && discovered.size() < maximumRoutes * CANDIDATE_MULTIPLIER
                && searches < MAX_ALTERNATIVE_SEARCHES) {
            RouteResult seed = frontier.removeFirst();
            List<RouteResult> newCandidates = searchByBanningEachEdge(
                    graph, originId, destinationId, expectedWaitSecondsByLine, seed, signatures, searches);
            searches += Math.min(seed.edges().size(), MAX_ALTERNATIVE_SEARCHES - searches);
            newCandidates.sort(Comparator.comparingLong(RouteResult::totalTimeSeconds)
                    .thenComparingInt(RouteResult::transferCount));
            discovered.addAll(newCandidates);
            frontier.addAll(newCandidates);
        }
    }

    private List<RouteResult> searchByBanningEachEdge(MetroGraph graph, String originId, String destinationId,
                                                       Map<String, Long> expectedWaitSecondsByLine,
                                                       RouteResult seed, Set<String> signatures,
                                                       int alreadySearched) {
        List<RouteResult> candidates = new ArrayList<>();
        int processed = 0;
        for (MetroEdge edge : seed.edges()) {
            if (alreadySearched + processed >= MAX_ALTERNATIVE_SEARCHES) {
                break;
            }
            processed++;
            try {
                RouteResult candidate = findShortestRoute(graph, originId, destinationId,
                        expectedWaitSecondsByLine, Set.of(edge.id()));
                if (signatures.add(routeSignature(candidate))) {
                    candidates.add(candidate);
                }
            } catch (NoRouteException exception) {
                // Исключение ребра иногда разрывает путь. Это ожидаемый результат поиска альтернативы.
            }
        }
        return candidates;
    }

    /** Формирует устойчивую сигнатуру маршрута по упорядоченным ID его рёбер. */
    private static String routeSignature(RouteResult route) {
        return route.edges().stream().map(MetroEdge::id).collect(Collectors.joining("|"));
    }

    /** Выполняет внутренний поиск с возможностью временно исключить рёбра. */
    private RouteResult findShortestRoute(MetroGraph graph, String originId, String destinationId,
                                          Map<String, Long> expectedWaitSecondsByLine,
                                          Set<String> bannedEdgeIds) {
        validateSearchArguments(graph, expectedWaitSecondsByLine, bannedEdgeIds);
        StationNode origin = graph.getStation(originId);
        StationNode destination = graph.getStation(destinationId);
        validateEndpoints(origin, destination);
        validateWaits(expectedWaitSecondsByLine);
        if (originId.equals(destinationId)) {
            return new RouteResult(List.of(origin), List.of());
        }

        MetroGraph.MatrixView matrix = graph.toMatrixView(bannedEdgeIds);
        SearchState initialState = new SearchState(originId, false);
        SearchData searchData = runDijkstra(graph, matrix, originId, destinationId,
                expectedWaitSecondsByLine, initialState);
        return restoreRoute(graph, initialState, searchData.destinationState(),
                searchData.previousSteps(), expectedWaitSecondsByLine);
    }

    /** Проверяет обязательные параметры поиска. */
    private void validateSearchArguments(MetroGraph graph, Map<String, Long> waits, Set<String> bannedEdgeIds) {
        Objects.requireNonNull(graph, "graph");
        Objects.requireNonNull(waits, "expectedWaitSecondsByLine");
        Objects.requireNonNull(bannedEdgeIds, "bannedEdgeIds");
    }

    /** Проверяет доступность начальной и конечной платформ. */
    private void validateEndpoints(StationNode origin, StationNode destination) {
        if (!origin.passengerAccessible()) {
            throw new IllegalArgumentException("Станция отправления недоступна пассажирам: " + origin.name());
        }
        if (!destination.passengerAccessible()) {
            throw new IllegalArgumentException("Станция назначения недоступна пассажирам: " + destination.name());
        }
    }

    /** Выполняет поиск кратчайшего пути по матрице смежности. */
    private SearchData runDijkstra(
            MetroGraph graph,
            MetroGraph.MatrixView matrix,
            String originId,
            String destinationId,
            Map<String, Long> expectedWaitSecondsByLine,
            SearchState initialState
    ) {
        Map<SearchState, Long> distance = new HashMap<>();
        Map<SearchState, Integer> transferCounts = new HashMap<>();
        Map<SearchState, PreviousStep> previousSteps = new HashMap<>();
        PriorityQueue<QueueEntry> queue = new PriorityQueue<>(
                Comparator.comparingLong(QueueEntry::timeSeconds)
                        .thenComparingInt(QueueEntry::transferCount));
        queue.add(new QueueEntry(initialState, 0L, 0));
        distance.put(initialState, 0L);
        transferCounts.put(initialState, 0);

        SearchState destinationState = processQueue(graph, matrix, destinationId, expectedWaitSecondsByLine,
                distance, transferCounts, previousSteps, queue);
        if (destinationState == null) {
            throw new NoRouteException("Маршрут между выбранными станциями не найден");
        }
        return new SearchData(destinationState, previousSteps);
    }

    /** Обрабатывает очередь состояний в порядке возрастания накопленного времени. */
    private SearchState processQueue(MetroGraph graph, MetroGraph.MatrixView matrix, String destinationId,
                                     Map<String, Long> expectedWaitSecondsByLine,
                                     Map<SearchState, Long> distance,
                                     Map<SearchState, Integer> transferCounts,
                                     Map<SearchState, PreviousStep> previousSteps,
                                     PriorityQueue<QueueEntry> queue) {
        while (!queue.isEmpty()) {
            QueueEntry current = queue.poll();
            if (isOutdated(current, distance, transferCounts)) {
                continue;
            }
            if (current.state().stationId().equals(destinationId)) {
                return current.state();
            }
            int fromIndex = matrix.indexOf(current.state().stationId());
            relaxMatrixRow(graph, matrix, fromIndex, current, expectedWaitSecondsByLine,
                    distance, transferCounts, previousSteps, queue);
        }
        return null;
    }

    /** Проверяет, не устарела ли запись приоритетной очереди. */
    private boolean isOutdated(QueueEntry entry, Map<SearchState, Long> distance,
                               Map<SearchState, Integer> transferCounts) {
        return entry.timeSeconds() != distance.getOrDefault(entry.state(), Long.MAX_VALUE)
                || entry.transferCount() != transferCounts.getOrDefault(entry.state(), Integer.MAX_VALUE);
    }

    /** Просматривает все столбцы текущей строки матрицы и проверяет достижимые вершины. */
    private void relaxMatrixRow(MetroGraph graph, MetroGraph.MatrixView matrix, int fromIndex, QueueEntry current,
                                Map<String, Long> expectedWaitSecondsByLine,
                                Map<SearchState, Long> distance,
                                Map<SearchState, Integer> transferCounts,
                                Map<SearchState, PreviousStep> previousSteps,
                                PriorityQueue<QueueEntry> queue) {
        StationNode fromStation = graph.getStation(matrix.stationIdAt(fromIndex));
        for (int toIndex = 0; toIndex < matrix.size(); toIndex++) {
            long edgeWeight = matrix.weightAt(fromIndex, toIndex);
            if (edgeWeight == MetroGraph.NO_CONNECTION) {
                continue;
            }
            MetroEdge edge = matrix.edgeAt(fromIndex, toIndex);
            if (edge != null) {
                relaxEdge(graph, matrix, fromStation, fromIndex, toIndex, edge, edgeWeight, current,
                        expectedWaitSecondsByLine, distance, transferCounts, previousSteps, queue);
            }
        }
    }

    /** Сравнивает новый путь с текущей оценкой и обновляет состояние при улучшении. */
    private void relaxEdge(MetroGraph graph, MetroGraph.MatrixView matrix, StationNode fromStation,
                           int fromIndex, int toIndex, MetroEdge edge, long edgeWeight,
                           QueueEntry current, Map<String, Long> expectedWaitSecondsByLine,
                           Map<SearchState, Long> distance,
                           Map<SearchState, Integer> transferCounts,
                           Map<SearchState, PreviousStep> previousSteps,
                           PriorityQueue<QueueEntry> queue) {
        boolean boarding = edge.type() == ConnectionType.MOVE && !current.state().onTrain();
        if (boarding && !fromStation.trainStopAllowed()) {
            return;
        }
        if (edge.type() == ConnectionType.TRANSFER
                && (!fromStation.passengerAccessible()
                || !graph.getStation(matrix.stationIdAt(toIndex)).passengerAccessible())) {
            return;
        }

        int nextTransfers = current.transferCount();
        boolean nextOnTrain = edge.type() == ConnectionType.MOVE;
        if (edge.type() == ConnectionType.TRANSFER) {
            nextTransfers++;
        }
        long boardingWait = boarding
                ? expectedWaitSecondsByLine.getOrDefault(fromStation.lineId(), 0L) : 0L;
        long candidateTime = safeAdd(current.timeSeconds(), safeAdd(edgeWeight, boardingWait));
        SearchState nextState = new SearchState(matrix.stationIdAt(toIndex), nextOnTrain);
        int oldTransfers = transferCounts.getOrDefault(nextState, Integer.MAX_VALUE);
        long oldTime = distance.getOrDefault(nextState, Long.MAX_VALUE);
        if (candidateTime < oldTime || (candidateTime == oldTime && nextTransfers < oldTransfers)) {
            distance.put(nextState, candidateTime);
            transferCounts.put(nextState, nextTransfers);
            previousSteps.put(nextState, new PreviousStep(current.state(), edge));
            queue.add(new QueueEntry(nextState, candidateTime, nextTransfers));
        }
    }

    /** Восстанавливает рёбра, платформы и оценку ожидания найденного пути. */
    private RouteResult restoreRoute(MetroGraph graph, SearchState initialState, SearchState destinationState,
                                     Map<SearchState, PreviousStep> previousSteps,
                                     Map<String, Long> expectedWaitSecondsByLine) {
        List<MetroEdge> edges = restoreEdges(initialState, destinationState, previousSteps);
        List<StationNode> stations = buildRouteStations(graph, initialState, edges);
        Map<String, Long> waitingByLine = calculateWaitingByLine(stations, edges, expectedWaitSecondsByLine);
        return new RouteResult(stations, edges, waitingByLine);
    }

    /** Восстанавливает упорядоченный список рёбер по ссылкам на предыдущие состояния. */
    private List<MetroEdge> restoreEdges(SearchState initialState, SearchState destinationState,
                                         Map<SearchState, PreviousStep> previousSteps) {
        Deque<MetroEdge> reversedEdges = new ArrayDeque<>();
        SearchState current = destinationState;
        while (!current.equals(initialState)) {
            PreviousStep step = previousSteps.get(current);
            if (step == null) {
                throw new IllegalStateException("Не удалось восстановить найденный маршрут");
            }
            reversedEdges.addFirst(step.edge());
            current = step.previousState();
        }
        return List.copyOf(reversedEdges);
    }

    /** Восстанавливает последовательность платформ по рёбрам маршрута. */
    private List<StationNode> buildRouteStations(MetroGraph graph, SearchState initialState,
                                                 List<MetroEdge> edges) {
        List<StationNode> stations = new ArrayList<>();
        stations.add(graph.getStation(initialState.stationId()));
        for (MetroEdge edge : edges) {
            stations.add(graph.getStation(edge.toStationId()));
        }
        return List.copyOf(stations);
    }

    /** Подсчитывает ожидание при первой посадке и после пересадки. */
    private Map<String, Long> calculateWaitingByLine(List<StationNode> stations, List<MetroEdge> edges,
                                                     Map<String, Long> expectedWaitSecondsByLine) {
        Map<String, Long> result = new HashMap<>();
        boolean onTrain = false;
        for (int index = 0; index < edges.size(); index++) {
            MetroEdge edge = edges.get(index);
            if (edge.type() == ConnectionType.MOVE) {
                if (!onTrain) {
                    long wait = expectedWaitSecondsByLine.getOrDefault(stations.get(index).lineId(), 0L);
                    if (wait > 0) {
                        result.merge(stations.get(index).lineId(), wait, Long::sum);
                    }
                }
                onTrain = true;
            } else {
                onTrain = false;
            }
        }
        return Map.copyOf(result);
    }

    /** Проверяет, что все оценки ожидания заданы неотрицательными секундами. */
    private static void validateWaits(Map<String, Long> expectedWaitSecondsByLine) {
        expectedWaitSecondsByLine.forEach((lineId, seconds) -> {
            if (lineId == null || lineId.isBlank() || seconds == null || seconds < 0) {
                throw new IllegalArgumentException("Некорректная оценка среднего ожидания по линии");
            }
        });
    }

    /** Складывает длительности без переполнения типа long. */
    private static long safeAdd(long first, long second) {
        if (first > Long.MAX_VALUE - second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }

    private record SearchState(String stationId, boolean onTrain) { }
    private record PreviousStep(SearchState previousState, MetroEdge edge) { }
    private record QueueEntry(SearchState state, long timeSeconds, int transferCount) { }
    private record SearchData(SearchState destinationState, Map<SearchState, PreviousStep> previousSteps) { }
}
