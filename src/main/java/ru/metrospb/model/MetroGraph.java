package ru.metrospb.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Ориентированный взвешенный граф сети метро.
 * Вершины хранятся в фиксированном порядке, а для алгоритма поиска
 * формируется матрица смежности с весами в секундах.
 */
public final class MetroGraph {
    /** Значение ячейки матрицы, для которой прямого ребра нет. */
    public static final long NO_CONNECTION = Long.MAX_VALUE;

    private final Map<String, StationNode> stations = new LinkedHashMap<>();
    private final Map<String, List<MetroEdge>> outgoingEdgeDetails = new LinkedHashMap<>();
    private final Map<String, Integer> matrixIndex = new LinkedHashMap<>();
    private final Set<String> edgeIds = new java.util.HashSet<>();
    private long[][] adjacencyMatrix = new long[0][0];
    private MetroEdge[][] matrixEdges = new MetroEdge[0][0];

    /** Добавляет платформу в граф и закрепляет за ней индекс матрицы. */
    public void addStation(StationNode station) {
        Objects.requireNonNull(station, "station");
        if (stations.containsKey(station.id())) {
            throw new IllegalArgumentException("Повторный идентификатор станции: " + station.id());
        }
        expandMatrixForStation();
        matrixIndex.put(station.id(), matrixIndex.size());
        stations.put(station.id(), station);
        outgoingEdgeDetails.put(station.id(), new ArrayList<>());
    }

    /** Добавляет направленное ребро после проверки его конечных вершин и уникальности ID. */
    public void addEdge(MetroEdge edge) {
        Objects.requireNonNull(edge, "edge");
        if (!stations.containsKey(edge.fromStationId()) || !stations.containsKey(edge.toStationId())) {
            throw new IllegalArgumentException("Ребро ссылается на неизвестную вершину: " + edge.id());
        }
        if (!edgeIds.add(edge.id())) {
            throw new IllegalArgumentException("Повторный идентификатор ребра: " + edge.id());
        }
        outgoingEdgeDetails.get(edge.fromStationId()).add(edge);
        int from = matrixIndex.get(edge.fromStationId());
        int to = matrixIndex.get(edge.toStationId());
        if (edge.enabled() && edge.timeSeconds() < adjacencyMatrix[from][to]) {
            adjacencyMatrix[from][to] = edge.timeSeconds();
            matrixEdges[from][to] = edge;
        }
    }

    /** Добавляет прямое и обратное ребро с одинаковым временем движения или перехода. */
    public void addBidirectionalEdge(String baseId, String firstId, String secondId,
                                     ConnectionType type, long timeSeconds) {
        addEdge(new MetroEdge(baseId + "_F", firstId, secondId, type, timeSeconds, true));
        addEdge(new MetroEdge(baseId + "_R", secondId, firstId, type, timeSeconds, true));
    }

    /** Возвращает платформу по ID или выбрасывает исключение при неизвестном идентификаторе. */
    public StationNode getStation(String stationId) {
        StationNode station = stations.get(stationId);
        if (station == null) {
            throw new IllegalArgumentException("Неизвестная станция: " + stationId);
        }
        return station;
    }

    /** Ищет платформу без исключения, возвращая пустой Optional при отсутствии ID. */
    public Optional<StationNode> findStation(String stationId) {
        return Optional.ofNullable(stations.get(stationId));
    }

    /** Возвращает неизменяемый список исходящих рёбер платформы. */
    public List<MetroEdge> getOutgoingEdges(String stationId) {
        List<MetroEdge> edges = outgoingEdgeDetails.get(stationId);
        if (edges == null) {
            throw new IllegalArgumentException("Неизвестная станция: " + stationId);
        }
        return Collections.unmodifiableList(edges);
    }

    /** Возвращает неизменяемое представление всех платформ графа. */
    public Collection<StationNode> getStations() {
        return Collections.unmodifiableCollection(stations.values());
    }

    /** Возвращает ID платформ в том порядке, в котором они расположены в матрице. */
    public List<String> getStationOrder() {
        return List.copyOf(matrixIndex.keySet());
    }

    /** Возвращает количество вершин графа. */
    public int getStationCount() {
        return stations.size();
    }

    /**
     * Строит матрицу смежности. В ячейке хранится минимальное время среди активных
     * направленных рёбер между соответствующими вершинами. Диагональ равна нулю.
     */
    public long[][] toAdjacencyMatrix() {
        return MatrixView.copy(adjacencyMatrix);
    }

    /**
     * Создаёт матричное представление графа для поиска. Исключённые ID не попадают
     * в матрицу; это используется при построении альтернативных маршрутов.
     * Для каждой пары вершин сохраняется ребро с минимальным временем.
     */
    public MatrixView toMatrixView(Set<String> excludedEdgeIds) {
        Objects.requireNonNull(excludedEdgeIds, "excludedEdgeIds");
        if (excludedEdgeIds.isEmpty()) {
            return new MatrixView(getStationOrder(), adjacencyMatrix, matrixEdges);
        }

        int size = stations.size();
        long[][] weights = createEmptyWeightMatrix(size);
        MetroEdge[][] edges = new MetroEdge[size][size];
        for (List<MetroEdge> outgoingEdges : outgoingEdgeDetails.values()) {
            for (MetroEdge edge : outgoingEdges) {
                if (!edge.enabled() || excludedEdgeIds.contains(edge.id())) {
                    continue;
                }
                int from = matrixIndex.get(edge.fromStationId());
                int to = matrixIndex.get(edge.toStationId());
                if (edge.timeSeconds() < weights[from][to]) {
                    weights[from][to] = edge.timeSeconds();
                    edges[from][to] = edge;
                }
            }
        }
        return new MatrixView(getStationOrder(), weights, edges);
    }

    /** Добавляет строку и столбец для новой платформы, сохраняя прежние веса. */
    private void expandMatrixForStation() {
        int oldSize = adjacencyMatrix.length;
        int newSize = oldSize + 1;
        long[][] expandedWeights = createEmptyWeightMatrix(newSize);
        MetroEdge[][] expandedEdges = new MetroEdge[newSize][newSize];
        for (int row = 0; row < oldSize; row++) {
            System.arraycopy(adjacencyMatrix[row], 0, expandedWeights[row], 0, oldSize);
            System.arraycopy(matrixEdges[row], 0, expandedEdges[row], 0, oldSize);
        }
        adjacencyMatrix = expandedWeights;
        matrixEdges = expandedEdges;
    }

    /** Создаёт квадратную матрицу с нулевой диагональю и пустыми остальными ячейками. */
    private long[][] createEmptyWeightMatrix(int size) {
        long[][] weights = new long[size][size];
        for (int row = 0; row < size; row++) {
            Arrays.fill(weights[row], NO_CONNECTION);
            weights[row][row] = 0;
        }
        return weights;
    }

    /** Неизменяемый интерфейс чтения матрицы весов и соответствующих ей рёбер. */
    public static final class MatrixView {
        private final List<String> stationIds;
        private final Map<String, Integer> indexes;
        private final long[][] weights;
        private final MetroEdge[][] edges;

        /** Создаёт снимок матрицы и копирует входные массивы. */
        private MatrixView(List<String> stationIds, long[][] weights, MetroEdge[][] edges) {
            this.stationIds = List.copyOf(stationIds);
            Map<String, Integer> indexMap = new LinkedHashMap<>();
            for (int index = 0; index < stationIds.size(); index++) {
                indexMap.put(stationIds.get(index), index);
            }
            this.indexes = Collections.unmodifiableMap(indexMap);
            this.weights = copy(weights);
            this.edges = copy(edges);
        }

        /** Возвращает число строк и столбцов матрицы. */
        public int size() {
            return stationIds.size();
        }

        /** Возвращает ID платформы по индексу строки или столбца. */
        public String stationIdAt(int index) {
            return stationIds.get(index);
        }

        /** Возвращает индекс платформы или выбрасывает исключение, если её нет. */
        public int indexOf(String stationId) {
            Integer index = indexes.get(stationId);
            if (index == null) {
                throw new IllegalArgumentException("Неизвестная станция в матрице: " + stationId);
            }
            return index;
        }

        /** Возвращает вес ребра между индексами; NO_CONNECTION означает отсутствие связи. */
        public long weightAt(int fromIndex, int toIndex) {
            return weights[fromIndex][toIndex];
        }

        /** Возвращает ребро, соответствующее ячейке матрицы, либо null при отсутствии связи. */
        public MetroEdge edgeAt(int fromIndex, int toIndex) {
            return edges[fromIndex][toIndex];
        }

        /** Возвращает копию матрицы весов, чтобы внешний код не мог изменить внутреннее представление. */
        public long[][] copyWeights() {
            return copy(weights);
        }

        /** Копирует двумерный массив весов построчно. */
        private static long[][] copy(long[][] source) {
            long[][] result = new long[source.length][];
            for (int row = 0; row < source.length; row++) {
                result[row] = source[row].clone();
            }
            return result;
        }

        /** Копирует матрицу ссылок на рёбра построчно. */
        private static MetroEdge[][] copy(MetroEdge[][] source) {
            MetroEdge[][] result = new MetroEdge[source.length][];
            for (int row = 0; row < source.length; row++) {
                result[row] = source[row].clone();
            }
            return result;
        }
    }
}
