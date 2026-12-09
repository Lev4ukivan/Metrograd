package ru.metrospb;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import javafx.application.Application;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.metrospb.algorithm.DijkstraAlgorithm;
import ru.metrospb.algorithm.RouteResult;
import ru.metrospb.data.MetroDataLoader;
import ru.metrospb.data.NetworkLoadReport;
import ru.metrospb.demo.DemoNetwork;
import ru.metrospb.model.MetroGraph;
import ru.metrospb.model.StationNode;
import ru.metrospb.ui.MetroSPBApp;

/** Точка входа в приложение «Метроград». */
public final class Main {
    static {
        System.setProperty("metrograd.log-dir", AppPaths.logDirectory().toString());
    }

    private static final Logger LOGGER = LogManager.getLogger(Main.class);

    /** Запускает проверку данных, демонстрационный режим или графическое окно приложения. */
    public static void main(String[] args) {
        configureUtf8Console();
        try {
            if (args.length > 0 && "--check-reference".equals(args[0])) {
                checkReferenceData();
                return;
            }
            if (args.length > 0 && "--demo".equals(args[0])) {
                runDemo();
                return;
            }
            Application.launch(MetroSPBApp.class, args);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Не удалось запустить «Метроград»", exception);
            System.err.println("Метроград не запущен: " + safeMessage(exception));
            System.err.println("Проверьте справочные файлы приложения и каталог журналов.");
            System.exit(1);
        }
    }

    /** Возвращает сообщение исключения, если оно задано, или его краткое имя. */
    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank()
                ? exception.getClass().getSimpleName() : message;
    }

    /** Настраивает UTF-8 для стандартного вывода и сообщений об ошибках. */
    private static void configureUtf8Console() {
        System.setOut(new PrintStream(
                new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(
                new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8));
    }

    /** Показывает работу поиска на небольшой искусственной сети. */
    private static void runDemo() {
        LOGGER.info("Запуск демонстрации ядра «Метроград»");
        MetroGraph graph = DemoNetwork.create();
        RouteResult route = new DijkstraAlgorithm().findShortestRoute(graph, "L1_A", "L2_D");

        System.out.println("Демонстрационная сеть (времена условные, не данные метро Санкт-Петербурга)");
        System.out.println("Маршрут:");
        for (int i = 0; i < route.stations().size(); i++) {
            StationNode station = route.stations().get(i);
            System.out.printf("%d. %s%n", i + 1, station.displayName());
        }
        System.out.println("Время движения по линиям:");
        route.movementTimeByLine().forEach((line, seconds) ->
                System.out.println("  " + line + ": " + format(seconds)));
        System.out.println("Время переходов: " + format(route.transferTimeSeconds()));
        System.out.println("Пересадок: " + route.transferCount());
        System.out.println("Итого без ожидания: " + route.formatTotalTime());
        LOGGER.info("Демонстрационный маршрут рассчитан: {} секунд", route.totalTimeSeconds());
    }

    /** Загружает справочные CSV и выводит сводку по числу записей. */
    private static void checkReferenceData() throws IOException {
        Path data = AppPaths.referenceDataDirectory();
        MetroDataLoader loader = new MetroDataLoader();
        NetworkLoadReport report = loader.load(
                data.resolve("stations.csv"),
                data.resolve("movement_arcs.csv"),
                data.resolve("transfer_arcs.csv")
        );
        int intervalCount = loader.loadTrainIntervals(data.resolve("train_intervals.csv")).size();
        long averageWaitCount = loader.loadAverageWaitSeconds(
                data.resolve("line_average_waits.csv")).size();

        System.out.println("Проверка справочных данных «Метроград»");
        System.out.println("Узлов станций на линиях загружено: " + report.graph().getStationCount());
        System.out.println("Связей движения с заполненным временем: " + report.loadedMovementEdges());
        System.out.println("Связей движения без времени: " + report.skippedMovementEdges());
        System.out.println("Переходов с заполненным временем: " + report.loadedTransferEdges());
        System.out.println("Переходов без времени: " + report.skippedTransferEdges());
        System.out.println("Записей интервалов движения: " + intervalCount);
        System.out.println("Среднее ожидание загружено для линий: " + averageWaitCount);
        System.out.println("Ожидание будет учитываться при первой посадке и после каждой пересадки.");
        LOGGER.info("Проверка справочных данных завершена");
    }

    /** Преобразует длительность из секунд в строку для консольного вывода. */
    private static String format(long seconds) {
        return RouteResult.formatDuration(seconds);
    }
}
