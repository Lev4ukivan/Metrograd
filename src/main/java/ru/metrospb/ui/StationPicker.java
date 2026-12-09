package ru.metrospb.ui;

import java.util.Comparator;
import java.util.List;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import ru.metrospb.model.StationNode;

/** Поле выбора станции с выпадающим списком поверх основного интерфейса. */
final class StationPicker extends VBox {
    private static final double FIELD_HEIGHT = 44;
    private static final double SUGGESTION_CELL_HEIGHT = 42;
    private static final double MAX_SUGGESTIONS_HEIGHT = 174;
    private static final int MAX_SUGGESTIONS = 5;
    private static final double POPUP_GAP = 5;

    private final List<StationChoice> choices;
    private final TextField searchField = new TextField();
    private final ListView<StationChoice> suggestions = new ListView<>();
    private final Label noMatches = new Label("Станции не найдены");
    private final VBox popupContent = new VBox();
    private final Popup suggestionsPopup = new Popup();

    private StationChoice selected;
    private boolean updatingText;

    /** Создаёт поле поиска и привязывает к нему перечень доступных станций. */
    StationPicker(String labelText, List<StationChoice> choices) {
        super(7);
        this.choices = List.copyOf(choices);

        setAccessibleText(labelText);
        configureSearchField();
        configureSuggestions();
        configurePopup();
        addEventHandlers();

        // В основной разметке остаются только подпись и поле.
        // Список подсказок показывается отдельным Popup и не меняет размеры карточки.
        getChildren().addAll(createLabel(labelText), searchField);
    }

    /** Создаёт подпись поля выбора станции. */
    private Label createLabel(String labelText) {
        Label label = new Label(labelText);
        label.getStyleClass().addAll("field-label", "station-picker-label");
        return label;
    }

    /** Настраивает внешний вид и размеры поля ввода. */
    private void configureSearchField() {
        searchField.setMaxWidth(Double.MAX_VALUE);
        searchField.setPrefHeight(FIELD_HEIGHT);
        searchField.setPromptText("Введите название станции");
        searchField.getStyleClass().add("station-search");
    }

    /** Настраивает список подсказок и оформление каждой строки. */
    private void configureSuggestions() {
        suggestions.setFixedCellSize(SUGGESTION_CELL_HEIGHT);
        suggestions.setFocusTraversable(false);
        suggestions.getStyleClass().add("station-suggestions");
        suggestions.setCellFactory(view -> new ListCell<>() {
    /** Обновляет отображение одной ячейки списка подсказок. */
            @Override
            protected void updateItem(StationChoice choice, boolean empty) {
                super.updateItem(choice, empty);
                if (empty || choice == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }

                Label name = new Label(choice.name());
                name.getStyleClass().add("station-option-name");
                Label subtitle = new Label(choice.pickerSubtitle());
                subtitle.getStyleClass().add("station-option-subtitle");

                VBox content = new VBox(2, name, subtitle);
                content.getStyleClass().add("station-suggestion");
                setText(null);
                setGraphic(content);
            }
        });
    }

    /** Настраивает отдельное всплывающее окно подсказок. */
    private void configurePopup() {
        noMatches.getStyleClass().add("station-no-matches");
        noMatches.setMaxWidth(Double.MAX_VALUE);
        noMatches.setPrefHeight(40);
        noMatches.setPadding(new Insets(8, 10, 8, 10));

        popupContent.getStyleClass().add("station-suggestion-popup");
        popupContent.setPadding(new Insets(3));
        popupContent.setFillWidth(true);

        suggestionsPopup.getContent().add(popupContent);
        suggestionsPopup.setAutoHide(true);
        suggestionsPopup.setAutoFix(true);
        suggestionsPopup.setHideOnEscape(true);
        suggestionsPopup.setConsumeAutoHidingEvents(false);

        searchField.widthProperty().addListener((observable, oldWidth, newWidth) -> {
            if (suggestionsPopup.isShowing()) {
                updatePopupWidth(newWidth.doubleValue());
                positionPopup();
            }
        });
        searchField.localToSceneTransformProperty().addListener(
                (observable, oldTransform, newTransform) -> positionPopup()
        );
    }

    /** Назначает обработчики ввода текста, клавиатуры и выбора мышью. */
    private void addEventHandlers() {
        searchField.textProperty().addListener((observable, oldText, newText) -> {
            if (updatingText) {
                return;
            }
            selected = null;
            updateSuggestions(newText == null ? "" : newText.trim());
        });

        searchField.setOnAction(event -> {
            StationChoice highlighted = suggestions.getSelectionModel().getSelectedItem();
            if (suggestionsPopup.isShowing() && highlighted != null) {
                select(highlighted);
            } else {
                commitExactMatch();
            }
        });
        searchField.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                hideSuggestions();
                event.consume();
            } else if ((event.getCode() == KeyCode.DOWN || event.getCode() == KeyCode.UP)
                    && suggestionsPopup.isShowing() && !suggestions.getItems().isEmpty()) {
                moveSuggestionSelection(event.getCode() == KeyCode.DOWN ? 1 : -1);
                event.consume();
            }
        });

        suggestions.setOnMouseClicked(event -> selectHighlightedSuggestion());
    }

    /** Находит подходящие станции и обновляет содержимое всплывающего списка. */
    private void updateSuggestions(String query) {
        if (query.isBlank()) {
            suggestions.getItems().clear();
            hideSuggestions();
            return;
        }

        String normalizedQuery = StationChoice.normalizeForSearch(query);
        List<StationChoice> matches = choices.stream()
                .filter(choice -> choice.searchText().contains(normalizedQuery))
                .sorted(Comparator
                        .comparing((StationChoice choice) -> !StationChoice
                                .normalizeForSearch(choice.name()).startsWith(normalizedQuery))
                        .thenComparing(StationChoice::name, String.CASE_INSENSITIVE_ORDER))
                .limit(MAX_SUGGESTIONS)
                .toList();

        suggestions.getItems().setAll(matches);
        if (matches.isEmpty()) {
            popupContent.getChildren().setAll(noMatches);
        } else {
            popupContent.getChildren().setAll(suggestions);
        }
        showSuggestions(matches.size());
    }

    /** Показывает список совпадений под активным полем ввода. */
    private void showSuggestions(int matchCount) {
        double fieldWidth = searchField.getWidth();
        if (fieldWidth <= 0) {
            Platform.runLater(() -> showSuggestions(matchCount));
            return;
        }

        updatePopupWidth(fieldWidth);
        if (matchCount > 0) {
            double listHeight = Math.min(
                    MAX_SUGGESTIONS_HEIGHT,
                    matchCount * SUGGESTION_CELL_HEIGHT + 8
            );
            suggestions.setMinHeight(listHeight);
            suggestions.setPrefHeight(listHeight);
            suggestions.setMaxHeight(listHeight);
        }

        Bounds screenBounds = searchField.localToScreen(searchField.getBoundsInLocal());
        if (screenBounds == null) {
            Platform.runLater(() -> showSuggestions(matchCount));
            return;
        }

        if (!suggestionsPopup.isShowing()) {
            suggestionsPopup.show(
                    searchField,
                    screenBounds.getMinX(),
                    screenBounds.getMaxY() + POPUP_GAP
            );
            applyPopupStylesheet();
        } else {
            positionPopup();
        }
        suggestionsPopup.sizeToScene();
    }

    /** Устанавливает ширину окна подсказок по ширине поля ввода. */
    private void updatePopupWidth(double fieldWidth) {
        double width = Math.max(180, fieldWidth);
        popupContent.setMinWidth(width);
        popupContent.setPrefWidth(width);
        popupContent.setMaxWidth(width);
        suggestions.setMinWidth(width - 6);
        suggestions.setPrefWidth(width - 6);
        suggestions.setMaxWidth(width - 6);
    }

    /** Перемещает открытое окно подсказок вслед за полем ввода. */
    private void positionPopup() {
        if (!suggestionsPopup.isShowing()) {
            return;
        }
        Bounds screenBounds = searchField.localToScreen(searchField.getBoundsInLocal());
        if (screenBounds == null) {
            hideSuggestions();
            return;
        }
        suggestionsPopup.setX(screenBounds.getMinX());
        suggestionsPopup.setY(screenBounds.getMaxY() + POPUP_GAP);
    }

    /** Подключает к всплывающему окну общую таблицу стилей приложения. */
    private void applyPopupStylesheet() {
        if (suggestionsPopup.getScene() == null) {
            return;
        }
        var stylesheet = getClass().getResource("/styles/metrospb.css");
        if (stylesheet != null) {
            String stylesheetUrl = stylesheet.toExternalForm();
            if (!suggestionsPopup.getScene().getStylesheets().contains(stylesheetUrl)) {
                suggestionsPopup.getScene().getStylesheets().add(stylesheetUrl);
            }
        }
    }

    /** Перемещает выделение по списку с помощью клавиш вверх и вниз. */
    private void moveSuggestionSelection(int direction) {
        int itemCount = suggestions.getItems().size();
        int selectedIndex = suggestions.getSelectionModel().getSelectedIndex();
        int nextIndex = selectedIndex < 0
                ? (direction > 0 ? 0 : itemCount - 1)
                : Math.max(0, Math.min(itemCount - 1, selectedIndex + direction));
        suggestions.getSelectionModel().select(nextIndex);
        suggestions.scrollTo(nextIndex);
    }

    /** Подтверждает выбор текущей выделенной подсказки. */
    private void selectHighlightedSuggestion() {
        StationChoice choice = suggestions.getSelectionModel().getSelectedItem();
        if (choice != null) {
            select(choice);
        }
    }

    /** Закрывает всплывающее окно подсказок. */
    private void hideSuggestions() {
        if (suggestionsPopup.isShowing()) {
            suggestionsPopup.hide();
        }
    }

    /** Подтверждает точное совпадение введённого названия или выбирает первую подсказку. */
    private void commitExactMatch() {
        String text = searchField.getText() == null ? "" : searchField.getText().trim();
        if (text.isBlank()) {
            return;
        }

        String normalizedText = StationChoice.normalizeForSearch(text);
        choices.stream()
                .filter(choice -> matchesStation(choice, normalizedText))
                .findFirst()
                .ifPresentOrElse(this::select, () -> selectFirstSuggestionOrRefresh(text));
    }

    /** Проверяет совпадение строки с названием варианта или одной из его платформ. */
    private boolean matchesStation(StationChoice choice, String normalizedText) {
        if (StationChoice.normalizeForSearch(choice.name()).equals(normalizedText)) {
            return true;
        }
        return choice.platforms().stream()
                .map(StationNode::name)
                .map(StationChoice::normalizeForSearch)
                .anyMatch(normalizedText::equals);
    }

    /** Выбирает первое совпадение либо повторно обновляет список подсказок. */
    private void selectFirstSuggestionOrRefresh(String text) {
        if (!suggestions.getItems().isEmpty()) {
            select(suggestions.getItems().get(0));
            return;
        }
        updateSuggestions(text);
    }

    /** Устанавливает подтверждённый выбор станции в поле ввода. */
    void select(StationChoice choice) {
        selected = choice;
        updatingText = true;
        searchField.setText(choice == null ? "" : choice.name());
        updatingText = false;

        suggestions.getItems().clear();
        hideSuggestions();
    }

    /** Возвращает подтверждённую станцию или null, если текст был изменён. */
    StationChoice getSelection() {
        if (selected == null || !selected.name().equals(searchField.getText())) {
            return null;
        }
        return selected;
    }
}
