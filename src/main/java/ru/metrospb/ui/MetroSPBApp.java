package ru.metrospb.ui;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.metrospb.AppPaths;
import ru.metrospb.algorithm.DijkstraAlgorithm;
import ru.metrospb.algorithm.NoRouteException;
import ru.metrospb.algorithm.RouteResult;
import ru.metrospb.data.MetroDataLoader;
import ru.metrospb.data.NetworkLoadReport;
import ru.metrospb.model.ConnectionType;
import ru.metrospb.model.MetroEdge;
import ru.metrospb.model.StationNode;
import ru.metrospb.model.TrainInterval;
import ru.metrospb.service.ActiveTrainIntervalSelector;

/** Главный JavaFX-интерфейс приложения «Метроград». */
public class MetroSPBApp extends Application {
    private static final Logger LOGGER = LogManager.getLogger(MetroSPBApp.class);
    private static final ZoneId SAINT_PETERSBURG_TIME_ZONE = ZoneId.of("Europe/Moscow");
    private static final Locale RUSSIAN_LOCALE = Locale.forLanguageTag("ru-RU");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm");
    private static final int MAX_ROUTE_OPTIONS = 3;
    private static final String DEFAULT_LINE_COLOR = "#64748B";
    private static final Map<String, String> LINE_COLORS = Map.of(
            "L1", "#D9272E",
            "L2", "#2878C8",
            "L3", "#229B62",
            "L4", "#E59B21",
            "L5", "#84429A",
            "L6", "#8B634B"
    );

    private NetworkLoadReport networkReport;
    private List<TrainInterval> trainIntervals = List.of();
    private Map<String, TrainInterval> activeIntervalsByLine = Map.of();
    private Map<String, Long> activeExpectedWaitByLine = Map.of();
    private LocalDateTime lastSearchDateTime;
    private LocalDateTime plannedDepartureDateTime;
    private long preOpeningWaitSeconds;
    private boolean routeUsesNextOpening;
    private List<StationChoice> stationChoices = List.of();
    private List<LineInfo> lineInfos = List.of();

    private StationPicker originPicker;
    private StationPicker destinationPicker;
    private Label routeStatusTitle;
    private Label routeStatusText;
    private VBox routeResultPanel;
    private VBox routeOptionsPanel;

    /** Загружает справочные данные и открывает главное окно приложения. */
    @Override
    public void start(Stage stage) {
        try {
            loadReferenceData();
            stage.setTitle("Метроград");
            stage.setMinWidth(980);
            stage.setMinHeight(580);
            stage.setScene(new Scene(buildRoot(), 1280, 720));
            stage.show();
            LOGGER.info("Интерфейс «Метроград» запущен");
        } catch (Exception exception) {
            LOGGER.error("Не удалось запустить интерфейс «Метроград»", exception);
            showStartupError(exception);
        }
    }

    /** Проверяет наличие обязательных CSV и создаёт данные для интерфейса. */
    private void loadReferenceData() throws IOException {
        Path dataDirectory = AppPaths.referenceDataDirectory();
        Path stationsFile = dataDirectory.resolve("stations.csv");
        Path movementFile = dataDirectory.resolve("movement_arcs.csv");
        Path transferFile = dataDirectory.resolve("transfer_arcs.csv");
        Path intervalsFile = dataDirectory.resolve("train_intervals.csv");

        for (Path file : List.of(stationsFile, movementFile, transferFile, intervalsFile)) {
            if (!Files.isRegularFile(file)) {
                throw new IOException("Не найден файл справочных данных: " + file.toAbsolutePath()
                        + ". Проверьте комплектность приложения.");
            }
        }

        MetroDataLoader loader = new MetroDataLoader();
        networkReport = loader.load(stationsFile, movementFile, transferFile);
        trainIntervals = loader.loadTrainIntervals(intervalsFile);
        stationChoices = buildStationChoices(networkReport.graph().getStations());
        lineInfos = buildLineInfos(networkReport.graph().getStations());

        LOGGER.info("Справочные данные загружены: {} вершин, {} временных интервалов, {} линий",
                networkReport.graph().getStationCount(), trainIntervals.size(), lineInfos.size());
    }

    /** Собирает корневую разметку и рабочую область главного окна. */
    private Parent buildRoot() {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("app-root");
        // Отдельную брендовую плашку убрали: логотип размещён в строке ввода станций.
        VBox page = new VBox(10);
        page.setPadding(new Insets(12, 16, 12, 16));
        page.getChildren().add(buildSearchCard());

        HBox workspace = new HBox(14);
        workspace.setAlignment(Pos.TOP_LEFT);
        VBox optionsCard = buildOptionsCard();
        VBox detailsCard = buildRouteDetailsCard();
        optionsCard.setPrefWidth(285);
        optionsCard.setMinWidth(250);
        optionsCard.setMaxWidth(330);
        HBox.setHgrow(detailsCard, Priority.ALWAYS);
        workspace.getChildren().addAll(optionsCard, detailsCard);
        VBox.setVgrow(workspace, Priority.ALWAYS);
        page.getChildren().add(workspace);

        ScrollPane pageScroll = new ScrollPane(page);
        pageScroll.setFitToWidth(true);
        pageScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        pageScroll.getStyleClass().add("page-scroll");
        root.setCenter(pageScroll);

        URL stylesheet = getClass().getResource("/styles/metrospb.css");
        if (stylesheet != null) {
            root.getStylesheets().add(stylesheet.toExternalForm());
        }
        return root;
    }

    /** Компактная горизонтальная панель ввода станций в верхней части окна. */
    private HBox buildSearchCard() {
        HBox card = new HBox(10);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(10, 12, 10, 12));
        card.getStyleClass().addAll("card", "search-card");

        originPicker = new StationPicker("ОТКУДА", stationChoices);
        destinationPicker = new StationPicker("КУДА", stationChoices);
        configurePickerWidth(originPicker);
        configurePickerWidth(destinationPicker);
        HBox.setHgrow(originPicker, Priority.ALWAYS);
        HBox.setHgrow(destinationPicker, Priority.ALWAYS);
        card.getChildren().addAll(createLogo(), originPicker, createSwapSlot(),
                destinationPicker, createSearchSlot());
        return card;
    }

    /** Настраивает минимальную и максимальную ширину одного поля выбора станции. */
    private void configurePickerWidth(StationPicker picker) {
        picker.setMaxWidth(Double.MAX_VALUE);
        picker.setMinWidth(180);
    }

    /** Создаёт компактный знак приложения для верхней панели. */
    private StackPane createLogo() {
        StackPane logo = new StackPane();
        logo.getStyleClass().add("logo-mark");
        URL logoResource = getClass().getResource("/images/metrograd-logo.png");
        if (logoResource == null) {
            Label fallback = new Label("М");
            fallback.getStyleClass().add("logo-fallback-letter");
            logo.getChildren().add(fallback);
        } else {
            ImageView image = new ImageView(logoResource.toExternalForm());
            image.setFitWidth(42);
            image.setFitHeight(42);
            image.setPreserveRatio(true);
            image.setSmooth(true);
            logo.getChildren().add(image);
        }
        logo.setMinSize(42, 42);
        logo.setPrefSize(42, 42);
        logo.setMaxSize(42, 42);
        return logo;
    }

    /** Создаёт слот с кнопкой обмена начальной и конечной станций. */
    private VBox createSwapSlot() {
        Button swap = new Button("⇄");
        swap.getStyleClass().add("icon-button");
        swap.setTooltip(new Tooltip("Поменять станции местами"));
        swap.setAccessibleText("Поменять станции местами");
        swap.setMinSize(42, 42);
        swap.setPrefSize(42, 42);
        swap.setMaxSize(42, 42);
        swap.setOnAction(event -> swapStations());
        VBox slot = new VBox(swap);
        slot.setAlignment(Pos.TOP_CENTER);
        VBox.setMargin(swap, new Insets(19, 0, 0, 0));
        return slot;
    }

    /** Меняет местами выбранные станции, не перенося текст без подтверждённого выбора. */
    private void swapStations() {
        StationChoice origin = originPicker.getSelection();
        StationChoice destination = destinationPicker.getSelection();
        originPicker.select(destination);
        destinationPicker.select(origin);
    }

    /** Создаёт слот с кнопкой запуска построения маршрута. */
    private VBox createSearchSlot() {
        Button find = new Button("✓");
        find.getStyleClass().add("search-submit-button");
        find.setMinSize(46, 46);
        find.setPrefSize(46, 46);
        find.setMaxSize(46, 46);
        find.setTooltip(new Tooltip("Построить маршрут"));
        find.setAccessibleText("Построить маршрут");
        find.setOnAction(event -> handleFindRoute());
        VBox slot = new VBox(find);
        slot.setAlignment(Pos.TOP_CENTER);
        VBox.setMargin(find, new Insets(17, 0, 0, 0));
        return slot;
    }

    /** Левая колонка для выбора одного из рассчитанных вариантов. */
    private VBox buildOptionsCard() {
        VBox card = new VBox(10);
        card.setPadding(new Insets(15));
        card.getStyleClass().add("card");
        Label title = new Label("Варианты маршрута");
        title.getStyleClass().add("card-title");
        routeOptionsPanel = new VBox(8);
        Label empty = new Label("После поиска здесь появятся доступные варианты поездки.");
        empty.getStyleClass().add("placeholder-text");
        empty.setWrapText(true);
        routeOptionsPanel.getChildren().add(empty);
        card.getChildren().addAll(title, routeOptionsPanel);
        return card;
    }

    /** Правая колонка с подробностями выбранного маршрута. */
    private VBox buildRouteDetailsCard() {
        VBox card = new VBox(10);
        card.setPadding(new Insets(15));
        card.getStyleClass().add("card");
        Label title = new Label("Выбранный маршрут");
        title.getStyleClass().add("card-title");

        routeResultPanel = new VBox(10);
        routeResultPanel.setPadding(new Insets(15));
        routeResultPanel.getStyleClass().add("result-placeholder");
        Label icon = new Label("🚇");
        icon.setStyle("-fx-font-size: 25px;");
        routeStatusTitle = new Label("Маршрут пока не рассчитан");
        routeStatusTitle.getStyleClass().add("placeholder-title");
        routeStatusText = new Label(
                "Введите станции отправления и назначения сверху, затем нажмите кнопку с галочкой.");
        routeStatusText.getStyleClass().add("placeholder-text");
        routeStatusText.setWrapText(true);
        routeResultPanel.getChildren().addAll(icon, routeStatusTitle, routeStatusText);

        ScrollPane detailsScroll = new ScrollPane(routeResultPanel);
        detailsScroll.setFitToWidth(true);
        detailsScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        detailsScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        detailsScroll.setPrefViewportHeight(520);
        detailsScroll.getStyleClass().add("details-scroll");
        VBox.setVgrow(detailsScroll, Priority.ALWAYS);
        card.getChildren().addAll(title, detailsScroll);
        return card;
    }

    /** Интервалы показываем в минутах; для расчётов сохраняются исходные секунды. */
    private static String formatHeadway(long seconds) {
        return Math.round(seconds / 60.0) + " мин";
    }

    /** Обрабатывает запрос пользователя и запускает поиск маршрутов. */
    private void handleFindRoute() {
        StationChoice origin = originPicker.getSelection();
        StationChoice destination = destinationPicker.getSelection();
        if (!validateRouteSelection(origin, destination) || !hasCompleteMovementData()) {
            return;
        }

        try {
            SearchContext searchContext = prepareSearchContext();
            if (searchContext == null) {
                return;
            }
            List<RouteResult> routes = findRouteOptions(origin, destination, searchContext.expectedWaitByLine());
            if (routes.isEmpty()) {
                showRouteMessage("Маршрут не найден",
                        "Между выбранными станциями нет доступного пути с учётом закрытых станций и переходов.");
                LOGGER.info("Маршрут не найден: {} -> {}", origin.name(), destination.name());
                return;
            }
            applySearchContext(searchContext);
            renderRouteResult(routes, 0);
            logRouteSearch(origin, destination, searchContext, routes.get(0), routes.size());
        } catch (RuntimeException exception) {
            LOGGER.error("Ошибка при построении маршрута {} -> {}", origin.name(), destination.name(), exception);
            showRouteMessage("Не удалось построить маршрут",
                    "Во время расчёта возникла ошибка. Проверьте справочные данные и повторите поиск.");
        }
    }

    /** Проверяет, что обе станции выбраны, доступны пассажирам и различаются. */
    private boolean validateRouteSelection(StationChoice origin, StationChoice destination) {
        if (origin == null || destination == null) {
            showRouteMessage("Выберите две станции", "Укажите станцию отправления и станцию назначения.");
            return false;
        }
        if (!origin.isPassengerAccessible()) {
            showRouteMessage("Станция отправления закрыта",
                    "Выбранная станция сейчас недоступна для посадки пассажиров.");
            return false;
        }
        if (!destination.isPassengerAccessible()) {
            showRouteMessage("Станция назначения закрыта",
                    "Выбранная станция сейчас недоступна для высадки пассажиров.");
            return false;
        }
        if (origin.name().equals(destination.name())) {
            showRouteMessage("Вы уже на нужной станции",
                    "Начальная и конечная станции совпадают. Время поездки равно нулю.");
            return false;
        }
        return true;
    }

    /** Не позволяет строить маршрут по базе с пропущенными весами рёбер. */
    private boolean hasCompleteMovementData() {
        if (networkReport.skippedMovementEdges() == 0 && networkReport.skippedTransferEdges() == 0) {
            return true;
        }
        showRouteMessage(
                "База маршрутов заполнена не полностью",
                "Для части соединений отсутствует время. Расчёт маршрута остановлен, "
                        + "чтобы не подставлять вымышленные значения."
        );
        return false;
    }

    /** Определяет временной период для текущего поиска или ближайшего открытия метро. */
    private SearchContext prepareSearchContext() {
        LocalDateTime searchDateTime = LocalDateTime.now(SAINT_PETERSBURG_TIME_ZONE);
        LocalDateTime intervalSelectionDateTime = searchDateTime;
        long waitUntilOpeningSeconds = 0;
        boolean closedAtSearch = false;
        ActiveTrainIntervalSelector selector = new ActiveTrainIntervalSelector();
        Map<String, TrainInterval> selectedIntervals;

        try {
            selectedIntervals = selector.selectActiveIntervals(trainIntervals, searchDateTime);
            if (selectedIntervals.isEmpty()) {
                intervalSelectionDateTime = selector.nextServiceStart(trainIntervals, searchDateTime)
                        .orElseThrow(() -> new IllegalStateException("Не найдено ближайшее время начала движения"));
                selectedIntervals = selector.selectActiveIntervals(trainIntervals, intervalSelectionDateTime);
                if (selectedIntervals.isEmpty()) {
                    throw new IllegalStateException("Для ближайшего открытия нет активных интервалов движения");
                }
                waitUntilOpeningSeconds = Duration.between(searchDateTime, intervalSelectionDateTime).getSeconds();
                closedAtSearch = true;
            }
        } catch (IllegalStateException exception) {
            LOGGER.error("Не удалось определить активные интервалы движения", exception);
            showRouteMessage(
                    "Не удалось определить время работы метро",
                    "Проверьте train_intervals.csv: периоды должны быть заполнены "
                            + "без пересечений и содержать ближайшее открытие."
            );
            return null;
        }

        if (!hasIntervalsForEveryLine(selectedIntervals, intervalSelectionDateTime)) {
            return null;
        }
        Map<String, Long> waits = selector.expectedWaitSecondsByLine(selectedIntervals);
        return new SearchContext(searchDateTime, intervalSelectionDateTime, waitUntilOpeningSeconds,
                closedAtSearch, selectedIntervals, waits);
    }

    /** Проверяет, что временная таблица содержит запись для каждой линии метро. */
    private boolean hasIntervalsForEveryLine(Map<String, TrainInterval> selectedIntervals,
                                              LocalDateTime selectedDateTime) {
        List<String> missingLines = lineInfos.stream()
                .filter(line -> !selectedIntervals.containsKey(line.lineId()))
                .map(LineInfo::name)
                .toList();
        if (missingLines.isEmpty()) {
            return true;
        }
        String message = "Для времени " + selectedDateTime.format(TIME_FORMATTER)
                + " не найдены интервалы для линий: " + String.join(", ", missingLines)
                + ". Проверьте полноту train_intervals.csv.";
        showRouteMessage("Не хватает данных об интервалах движения", message);
        return false;
    }

    /** Сохраняет временные данные, выбранные для последнего поиска. */
    private void applySearchContext(SearchContext context) {
        activeIntervalsByLine = context.intervalsByLine();
        activeExpectedWaitByLine = context.expectedWaitByLine();
        lastSearchDateTime = context.searchDateTime();
        plannedDepartureDateTime = context.intervalSelectionDateTime();
        preOpeningWaitSeconds = context.waitUntilOpeningSeconds();
        routeUsesNextOpening = context.closedAtSearch();
    }

    /** Ищет варианты для всех доступных платформ выбранных станций и удаляет повторы. */
    private List<RouteResult> findRouteOptions(StationChoice origin, StationChoice destination,
                                               Map<String, Long> expectedWaitByLine) {
        DijkstraAlgorithm algorithm = new DijkstraAlgorithm();
        List<RouteResult> candidates = new ArrayList<>();
        Set<String> seenRoutes = new HashSet<>();
        for (StationNode from : origin.platforms()) {
            if (!from.passengerAccessible()) {
                continue;
            }
            for (StationNode to : destination.platforms()) {
                if (!to.passengerAccessible()) {
                    continue;
                }
                try {
                    List<RouteResult> platformRoutes = algorithm.findAlternativeRoutes(
                            networkReport.graph(), from.id(), to.id(), expectedWaitByLine, MAX_ROUTE_OPTIONS);
                    addUniqueRoutes(platformRoutes, candidates, seenRoutes);
                } catch (NoRouteException exception) {
                    LOGGER.debug("Для платформ {} -> {} маршрут не найден", from.id(), to.id());
                }
            }
        }
        return candidates.stream()
                .sorted(Comparator.comparingLong(RouteResult::totalTimeSeconds)
                        .thenComparingInt(RouteResult::transferCount))
                .limit(MAX_ROUTE_OPTIONS)
                .toList();
    }

    /** Добавляет найденные маршруты, если их последовательности рёбер ещё не встречались. */
    private void addUniqueRoutes(List<RouteResult> candidates, List<RouteResult> result, Set<String> seenRoutes) {
        for (RouteResult candidate : candidates) {
            if (seenRoutes.add(routeSignature(candidate))) {
                result.add(candidate);
            }
        }
    }

    /** Записывает в журнал выбранные станции, число вариантов и параметры лучшего пути. */
    private void logRouteSearch(StationChoice origin, StationChoice destination, SearchContext context,
                                RouteResult bestRoute, int routeCount) {
        LOGGER.info("Построено {} вариантов {} -> {} по интервалам на {}. Лучший маршрут: {} секунд, {} пересадок",
                routeCount, origin.name(), destination.name(), context.intervalSelectionDateTime(),
                bestRoute.totalTimeSeconds(), bestRoute.transferCount());
    }

    /** Формирует сигнатуру маршрута по упорядоченным идентификаторам рёбер. */
    private String routeSignature(RouteResult route) {
        return route.edges().stream().map(MetroEdge::id)
                .collect(Collectors.joining("|"));
    }

    /** Показывает список вариантов и подробности выбранного маршрута. */
    private void renderRouteResult(List<RouteResult> routes, int selectedIndex) {
        renderRouteOptions(routes, selectedIndex);
        renderRouteDetails(routes.get(selectedIndex));
    }

    /** Перестраивает левую панель со списком доступных маршрутов. */
    private void renderRouteOptions(List<RouteResult> routes, int selectedIndex) {
        routeOptionsPanel.getChildren().clear();
        for (int index = 0; index < routes.size(); index++) {
            routeOptionsPanel.getChildren().add(createRouteOptionButton(routes, index, selectedIndex));
        }
        if (routes.size() == 1) {
            Label onlyOne = new Label("Для этой пары станций найден один доступный вариант.");
            onlyOne.getStyleClass().add("route-note");
            onlyOne.setWrapText(true);
            routeOptionsPanel.getChildren().add(onlyOne);
        }
    }

    /** Создаёт кнопку выбора одного варианта маршрута. */
    private Button createRouteOptionButton(List<RouteResult> routes, int index, int selectedIndex) {
        RouteResult route = routes.get(index);
        VBox text = new VBox(4);
        Label name = new Label(index == 0 ? "Самый быстрый" : "Вариант " + (index + 1));
        name.getStyleClass().add("route-option-name");
        Label duration = new Label(RouteResult.formatDuration(route.totalTimeSeconds()));
        duration.getStyleClass().add("route-option-time");
        Label details = new Label(transferLabel(route.transferCount()));
        details.getStyleClass().add("route-option-details");
        text.getChildren().addAll(name, duration, details);

        Button button = new Button();
        button.setGraphic(text);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.getStyleClass().add("route-option-button");
        if (index == selectedIndex) {
            button.getStyleClass().add("route-option-selected");
        }
        button.setOnAction(event -> renderRouteResult(routes, index));
        return button;
    }

    /** Заполняет правую панель сводкой и последовательностью участков поездки. */
    private void renderRouteDetails(RouteResult route) {
        routeResultPanel.getChildren().clear();
        routeResultPanel.getStyleClass().remove("result-placeholder");
        if (!routeResultPanel.getStyleClass().contains("route-result-panel")) {
            routeResultPanel.getStyleClass().add("route-result-panel");
        }
        routeResultPanel.getChildren().addAll(
                createRouteEndpoints(route), createRouteMetrics(route), createSearchNote(), new Separator());
        appendClosedWarning();
        appendRouteSegments(route);
    }

    /** Формирует подпись начальной и конечной платформ выбранного маршрута. */
    private Label createRouteEndpoints(RouteResult route) {
        List<StationNode> stations = route.stations();
        String from = baseStationName(stations.get(0).name());
        String to = baseStationName(stations.get(stations.size() - 1).name());
        Label endpoints = new Label(from + "  →  " + to);
        endpoints.getStyleClass().add("route-endpoints");
        endpoints.setWrapText(true);
        return endpoints;
    }

    /** Формирует сводные показатели длительности поездки и количества пересадок. */
    private HBox createRouteMetrics(RouteResult route) {
        HBox metrics = new HBox(18);
        metrics.setAlignment(Pos.CENTER_LEFT);
        metrics.getChildren().addAll(
                createMetric("ВРЕМЯ В ПУТИ", RouteResult.formatDuration(route.totalTimeSeconds()), "route-total-time"),
                createMetric("ПЕРЕСАДКИ", transferLabel(route.transferCount()), "route-summary-text"));
        return metrics;
    }

    /** Создаёт одну ячейку с подписью и значением показателя. */
    private VBox createMetric(String captionText, String valueText, String valueStyle) {
        VBox metric = new VBox(2);
        Label caption = new Label(captionText);
        caption.getStyleClass().add("route-total-caption");
        Label value = new Label(valueText);
        value.getStyleClass().add(valueStyle);
        metric.getChildren().addAll(caption, value);
        return metric;
    }

    /** Объясняет, по какому времени и временным интервалам рассчитан маршрут. */
    private Label createSearchNote() {
        String searchTime = lastSearchDateTime.getDayOfWeek().getDisplayName(TextStyle.FULL, RUSSIAN_LOCALE)
                + ", " + lastSearchDateTime.format(TIME_FORMATTER);
        String intervalTime = plannedDepartureDateTime.format(TIME_FORMATTER);
        Label note = new Label("Поиск выполнен по времени Санкт-Петербурга: " + searchTime
                + ". Интервалы движения выбраны для " + intervalTime
                + ". Оценка ожидания учитывается при первой посадке и после пересадок. "
                + "Расчёты выполняются в секундах, отображение округляется до минут.");
        note.getStyleClass().add("route-note");
        note.setWrapText(true);
        return note;
    }

    /** Показывает ночное предупреждение, не прибавляя время до открытия к поездке. */
    private void appendClosedWarning() {
        if (!routeUsesNextOpening || plannedDepartureDateTime == null) {
            return;
        }
        String openingTime = plannedDepartureDateTime.toLocalDate().equals(lastSearchDateTime.toLocalDate())
                ? plannedDepartureDateTime.format(TIME_FORMATTER)
                : plannedDepartureDateTime.format(DATE_TIME_FORMATTER);
        Label warning = new Label("Метро сейчас закрыто. Ближайшее начало движения по данным справочника — "
                + openingTime + " (примерно через " + RouteResult.formatDuration(preOpeningWaitSeconds) + "). "
                + "Время до начала движения не включено в длительность маршрута. "
                + "Маршрут рассчитан для поездки после открытия; точное время первого поезда "
                + "от конкретной станции в базе не задано.");
        warning.getStyleClass().add("service-closed-warning");
        warning.setWrapText(true);
        routeResultPanel.getChildren().add(0, warning);
    }

    /** Добавляет на экран последовательность перегонов и переходов выбранного пути. */
    private void appendRouteSegments(RouteResult route) {
        List<MetroEdge> edges = route.edges();
        List<StationNode> stations = route.stations();
        int index = 0;
        while (index < edges.size()) {
            if (edges.get(index).type() == ConnectionType.MOVE) {
                index = appendMovementSegment(stations, edges, index);
            } else {
                appendTransferSegment(stations, edges, index);
                index++;
            }
        }
    }

    /** Объединяет последовательные перегоны одной линии в один блок интерфейса. */
    private int appendMovementSegment(List<StationNode> stations, List<MetroEdge> edges, int startIndex) {
        String lineId = stations.get(startIndex).lineId();
        long movementSeconds = 0;
        int endIndex = startIndex;
        while (endIndex < edges.size()
                && edges.get(endIndex).type() == ConnectionType.MOVE
                && stations.get(endIndex).lineId().equals(lineId)) {
            movementSeconds += edges.get(endIndex).timeSeconds();
            endIndex++;
        }
        routeResultPanel.getChildren().add(createRouteLineBlock(
                stations.get(startIndex), stations.get(endIndex), movementSeconds));
        return endIndex;
    }

    /** Добавляет в подробности один пеший переход между платформами пересадочного узла. */
    private void appendTransferSegment(List<StationNode> stations, List<MetroEdge> edges, int index) {
        routeResultPanel.getChildren().add(createRouteTransferBlock(
                stations.get(index), stations.get(index + 1), edges.get(index).timeSeconds()));
    }

    /** Возвращает правильную форму слова «пересадка» для заданного количества. */
    private String transferLabel(int count) {
        int lastTwo = count % 100;
        if (lastTwo >= 11 && lastTwo <= 14) {
            return count + " пересадок";
        }
        return switch (count % 10) {
            case 1 -> count + " пересадка";
            case 2, 3, 4 -> count + " пересадки";
            default -> count + " пересадок";
        };
    }

    /** Создаёт блок с начальной и конечной станциями участка одной линии. */
    private VBox createRouteLineBlock(StationNode fromStation, StationNode toStation, long movementSeconds) {
        LineInfo line = lineInfos.stream()
                .filter(item -> item.lineId().equals(fromStation.lineId()))
                .findFirst()
                .orElse(new LineInfo(
                        fromStation.lineId(),
                        "Линия " + fromStation.lineId(),
                        DEFAULT_LINE_COLOR
                ));

        HBox heading = new HBox(9);
        heading.setAlignment(Pos.CENTER_LEFT);
        Circle marker = new Circle(6, Color.web(line.colorHex()));
        Label name = new Label(baseStationName(fromStation.name()) + " → " + baseStationName(toStation.name()));
        name.getStyleClass().add("route-line-name");
        name.setWrapText(true);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label duration = new Label(RouteResult.formatDuration(movementSeconds));
        duration.getStyleClass().add("route-line-duration");
        heading.getChildren().addAll(marker, name, spacer, duration);

        Label interval = new Label("Интервал движения поездов (опубликованный диапазон): "
                + intervalRangeForLine(fromStation.lineId())
                + " · " + expectedWaitForLine(fromStation.lineId()));
        interval.getStyleClass().add("route-line-interval");
        VBox block = new VBox(4, heading, interval);
        block.getStyleClass().add("route-line-block");
        return block;
    }

    /** Создаёт блок с названием и временем пешего перехода. */
    private VBox createRouteTransferBlock(StationNode from, StationNode to, long transferSeconds) {
        Label title = new Label("ПЕРЕСАДКА");
        title.getStyleClass().add("route-transfer-caption");
        Label names = new Label(from.name() + " → " + to.name());
        names.getStyleClass().add("route-transfer-name");
        Label detail = new Label("Пеший переход · " + RouteResult.formatDuration(transferSeconds));
        detail.getStyleClass().add("route-transfer-detail");
        VBox block = new VBox(4, title, names, detail);
        block.getStyleClass().add("route-transfer-block");
        return block;
    }

    /** Возвращает именно тот диапазон, который был выбран для времени последнего поиска. */
    private String intervalRangeForLine(String lineId) {
        TrainInterval interval = activeIntervalsByLine.get(lineId);
        if (interval == null) {
            return "нет данных";
        }
        return formatHeadway(interval.minimumHeadwaySeconds())
                + "–" + formatHeadway(interval.maximumHeadwaySeconds());
    }

    /** Возвращает расчётную оценку ожидания для выбранной линии. */
    private String expectedWaitForLine(String lineId) {
        Long seconds = activeExpectedWaitByLine.get(lineId);
        return seconds == null ? "оценка ожидания не учтена"
                : "расчётное ожидание на платформе ≈ " + formatHeadway(seconds);
    }

    /** Убирает служебный суффикс платформы из названия для отображения. */
    private String baseStationName(String name) {
        return name.replaceFirst("-[12]$", "");
    }

    /** Очищает предыдущий результат и показывает сообщение пользователю. */
    private void showRouteMessage(String title, String message) {
        preOpeningWaitSeconds = 0;
        routeUsesNextOpening = false;
        plannedDepartureDateTime = null;
        routeOptionsPanel.getChildren().clear();
        Label empty = new Label("Варианты появятся после успешного поиска.");
        empty.getStyleClass().add("placeholder-text");
        empty.setWrapText(true);
        routeOptionsPanel.getChildren().add(empty);

        routeResultPanel.getStyleClass().remove("route-result-panel");
        if (!routeResultPanel.getStyleClass().contains("result-placeholder")) {
            routeResultPanel.getStyleClass().add("result-placeholder");
        }
        routeResultPanel.getChildren().clear();
        Label icon = new Label("🚇");
        icon.setStyle("-fx-font-size: 25px;");
        routeStatusTitle = new Label(title);
        routeStatusTitle.getStyleClass().add("placeholder-title");
        routeStatusText = new Label(message);
        routeStatusText.getStyleClass().add("placeholder-text");
        routeStatusText.setWrapText(true);
        routeResultPanel.getChildren().addAll(icon, routeStatusTitle, routeStatusText);
    }

    /** Создаёт и сортирует варианты станций для полей ввода. */
    private List<StationChoice> buildStationChoices(Collection<StationNode> stations) {
        // В расчёте от платформы Технологический институт-1/2 и
        // Площадь Александра Невского-1/2 должны оставаться разными вариантами.
        return stations.stream()
                .map(station -> new StationChoice(userFacingStationName(station), List.of(station)))
                .sorted(Comparator.comparing(StationChoice::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Формирует название для станций с несколькими платформами. */
    private String userFacingStationName(StationNode station) {
        String name = station.name();
        if (name.matches("Технологический институт-[12]")) {
            return "Технологический институт · линия " + station.lineId().replace("L", "");
        }
        if (name.matches("Площадь Александра Невского-[12]")) {
            return "Площадь Александра Невского · линия " + station.lineId().replace("L", "");
        }
        return name;
    }

    /** Собирает сведения о линиях и назначает им цвета интерфейса. */
    private List<LineInfo> buildLineInfos(Collection<StationNode> stations) {
        Map<String, List<StationNode>> stationsByLine = stations.stream()
                .collect(Collectors.groupingBy(StationNode::lineId, TreeMap::new, Collectors.toList()));
        List<LineInfo> result = new ArrayList<>();

        for (Map.Entry<String, List<StationNode>> entry : stationsByLine.entrySet()) {
            StationNode firstStation = entry.getValue().get(0);
            String lineId = entry.getKey();
            result.add(new LineInfo(
                    lineId,
                    firstStation.lineName(),
                    LINE_COLORS.getOrDefault(lineId, DEFAULT_LINE_COLOR)
            ));
        }
        return List.copyOf(result);
    }

    /** Показывает окно с сообщением об ошибке запуска. */
    private void showStartupError(Exception exception) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Метроград: ошибка запуска");
        alert.setHeaderText("Не удалось загрузить справочные данные");
        String message = exception.getMessage();
        alert.setContentText(message == null || message.isBlank()
                ? exception.getClass().getSimpleName() : message);
        alert.showAndWait();
        Platform.exit();
    }

    private record SearchContext(LocalDateTime searchDateTime,
                                 LocalDateTime intervalSelectionDateTime,
                                 long waitUntilOpeningSeconds,
                                 boolean closedAtSearch,
                                 Map<String, TrainInterval> intervalsByLine,
                                 Map<String, Long> expectedWaitByLine) { }

    private record LineInfo(String lineId, String name, String colorHex) { }

}
