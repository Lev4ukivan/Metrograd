package ru.metrospb.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.metrospb.model.ConnectionType;

class MetroDataLoaderTest {
    @TempDir
    Path tempDir;

    @Test
    void loadsStationsAndOnlyConnectionsWithKnownWeights() throws IOException {
        Path stations = tempDir.resolve("stations.csv");
        Path moves = tempDir.resolve("moves.csv");
        Path transfers = tempDir.resolve("transfers.csv");

        Files.writeString(stations,
                "station_id;station_name;line_id;line_name;sequence;hub_id;passenger_accessible;train_stop_allowed\n"
                + "A;А;L1;Первая;1;;true;true\n"
                + "B;Б;L1;Первая;2;;true;true\n"
                + "C;В;L2;Вторая;1;H1;true;true\n");
        Files.writeString(moves,
                "arc_id;from_station_id;to_station_id;run_time_seconds;enabled\n"
                + "M1;A;B;120;true\n"
                + "M2;B;A;;true\n");
        Files.writeString(transfers,
                "arc_id;from_station_id;to_station_id;walk_time_seconds;enabled\n"
                + "T1;B;C;90;true\n");

        NetworkLoadReport report = new MetroDataLoader().load(stations, moves, transfers);

        assertEquals(3, report.graph().getStationCount());
        assertEquals(1, report.loadedMovementEdges());
        assertEquals(1, report.skippedMovementEdges());
        assertEquals(1, report.loadedTransferEdges());
        assertEquals(0, report.skippedTransferEdges());
        assertEquals(ConnectionType.TRANSFER, report.graph().getOutgoingEdges("B").get(0).type());
    }

    @Test
    void loadsAverageWaitingTimeByLineAndRoundsToWholeSeconds() throws IOException {
        Path waits = tempDir.resolve("line_average_waits.csv");
        Files.writeString(waits,
                "line_id;expected_wait_seconds\n"
                + "L1;132.76\n"
                + "L2;117.32\n");

        Map<String, Long> result = new MetroDataLoader().loadAverageWaitSeconds(waits);

        assertEquals(133L, result.get("L1").longValue());
        assertEquals(117L, result.get("L2").longValue());
        assertEquals(2, result.size());
    }

    @Test
    void rejectsUnknownBooleanValuesInsteadOfTreatingThemAsFalse() throws IOException {
        Path stations = tempDir.resolve("invalid-stations.csv");
        Path moves = tempDir.resolve("moves.csv");
        Path transfers = tempDir.resolve("transfers.csv");
        Files.writeString(stations,
                "station_id;station_name;line_id;line_name;sequence;hub_id;passenger_accessible;train_stop_allowed\n"
                + "A;А;L1;Первая;1;;yes;true\n");
        Files.writeString(moves, "arc_id;from_station_id;to_station_id;run_time_seconds\n");
        Files.writeString(transfers, "arc_id;from_station_id;to_station_id;walk_time_seconds\n");

        IOException exception = assertThrows(IOException.class,
                () -> new MetroDataLoader().load(stations, moves, transfers));
        assertTrue(exception.getMessage().contains("yes"));
    }

    @Test
    void reportsInvalidDayTypeWithRowContents() throws IOException {
        Path intervals = tempDir.resolve("invalid-intervals.csv");
        Files.writeString(intervals,
                "line_id;day_type;period_start;period_end;min_headway_seconds;max_headway_seconds\n"
                + "L1;HOLIDAY;05:45;08:00;120;240\n");

        IOException exception = assertThrows(IOException.class,
                () -> new MetroDataLoader().loadTrainIntervals(intervals));

        assertTrue(exception.getMessage().contains("HOLIDAY"));
    }

    @Test
    void rejectsCsvWithDuplicateHeaderColumns() throws IOException {
        Path stations = tempDir.resolve("duplicate-headers.csv");
        Path moves = tempDir.resolve("moves.csv");
        Path transfers = tempDir.resolve("transfers.csv");
        Files.writeString(stations,
                "station_id;station_id;line_id;line_name;sequence;hub_id;passenger_accessible;train_stop_allowed\n"
                + "A;A;L1;Первая;1;;true;true\n");
        Files.writeString(moves, "arc_id;from_station_id;to_station_id;run_time_seconds\n");
        Files.writeString(transfers, "arc_id;from_station_id;to_station_id;walk_time_seconds\n");

        assertThrows(IOException.class, () -> new MetroDataLoader().load(stations, moves, transfers));
    }
}
