package com.hotel.gui.controller.admin;

import com.hotel.concurrent.TaskRunner;
import com.hotel.gui.Router;
import com.hotel.room.v1.RoomType;
import com.hotel.room.v1.RoomTypePriceMultiplier;
import com.hotel.service.RoomCategoryCache;
import com.hotel.service.RoomTypeCache;
import com.hotel.service.RoomTypePriceMultiplierServiceClient;
import com.hotel.util.ErrorHandler;
import com.hotel.util.LocaleHelper;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class AdminMultipliersController {

    private static final Logger log = LoggerFactory.getLogger(AdminMultipliersController.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final RoomTypePriceMultiplierServiceClient multiplierServiceClient;
    private final RoomTypeCache roomTypeCache;
    private final RoomCategoryCache roomCategoryCache;
    private final TaskRunner taskRunner;
    private final Router router;

    @FXML private ComboBox<RoomType> roomTypeFilter;
    @FXML private DatePicker dateFromPicker;
    @FXML private DatePicker dateToPicker;

    @FXML private TableView<RoomTypePriceMultiplier> multipliersTable;
    @FXML private TableColumn<RoomTypePriceMultiplier, String> dateColumn;
    @FXML private TableColumn<RoomTypePriceMultiplier, String> multiplierColumn;
    @FXML private TableColumn<RoomTypePriceMultiplier, Void> actionsColumn;
    @FXML private ProgressIndicator progress;

    private final ObservableList<RoomTypePriceMultiplier> rows = FXCollections.observableArrayList();

    public AdminMultipliersController(RoomTypePriceMultiplierServiceClient multiplierServiceClient,
                                      RoomTypeCache roomTypeCache,
                                      RoomCategoryCache roomCategoryCache,
                                      TaskRunner taskRunner,
                                      Router router) {
        this.multiplierServiceClient = multiplierServiceClient;
        this.roomTypeCache = roomTypeCache;
        this.roomCategoryCache = roomCategoryCache;
        this.taskRunner = taskRunner;
        this.router = router;
    }

    @FXML
    private void initialize() {
        setupTable();
        setupFilters();
        loadRoomTypes();
    }

    private void setupTable() {
        multipliersTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        dateColumn.setCellValueFactory(cell -> {
            String dateStr = cell.getValue().getDate();
            try {
                return new ReadOnlyStringWrapper(LocalDate.parse(dateStr).format(DATE_FMT));
            } catch (Exception e) {
                return new ReadOnlyStringWrapper(dateStr);
            }
        });

        multiplierColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper("×" + cell.getValue().getMultiplier()));

        actionsColumn.setCellFactory(col -> new ActionCell());

        multipliersTable.setItems(rows);
        multipliersTable.setPlaceholder(new Label("Выберите тип номера и период, затем нажмите «Загрузить»."));
    }

    private void setupFilters() {
        dateFromPicker.setValue(LocalDate.now());
        dateToPicker.setValue(LocalDate.now().plusMonths(1));
    }

    private void loadRoomTypes() {
        setLoading(true);
        taskRunner.run(
                () -> {
                    roomTypeCache.ensureLoaded();
                    roomCategoryCache.ensureLoaded();
                    return roomTypeCache.all();
                },
                types -> {
                    roomTypeFilter.getItems().setAll(types);
                    roomTypeFilter.setConverter(new StringConverter<>() {
                        @Override
                        public String toString(RoomType t) {
                            if (t == null) return "";
                            String catName = LocaleHelper.localizeRoomCategory(
                                    roomCategoryCache.nameOf(t.getCategoryId()));
                            return catName + " (" + t.getSleepingPlaces() + " мест, "
                                    + t.getBasePrice() + " ₽)";
                        }
                        @Override
                        public RoomType fromString(String s) { return null; }
                    });
                    if (!types.isEmpty()) {
                        roomTypeFilter.getSelectionModel().selectFirst();
                    }
                    setLoading(false);
                },
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    @FXML
    private void onLoad() {
        RoomType selected = roomTypeFilter.getValue();
        if (selected == null) {
            ErrorHandler.showWarning("Ошибка", "Выберите тип номера.");
            return;
        }
        LocalDate from = dateFromPicker.getValue();
        LocalDate to = dateToPicker.getValue();
        if (from == null || to == null) {
            ErrorHandler.showWarning("Ошибка", "Выберите даты.");
            return;
        }
        if (!to.isAfter(from)) {
            ErrorHandler.showWarning("Ошибка", "Дата «до» должна быть позже даты «от».");
            return;
        }

        setLoading(true);
        taskRunner.run(
                () -> multiplierServiceClient.listMultipliers(
                        selected.getId(), from.toString(), to.toString()),
                list -> {
                    rows.setAll(list);
                    setLoading(false);
                },
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    @FXML
    private void onSetMultiplier() {
        RoomType selected = roomTypeFilter.getValue();
        if (selected == null) {
            ErrorHandler.showWarning("Ошибка", "Сначала выберите тип номера.");
            return;
        }

        Dialog<SetMultiplierData> dialog = new Dialog<>();
        dialog.setTitle("Установить коэффициент");
        dialog.setHeaderText("Тип: " + roomTypeFilter.getConverter().toString(selected));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 20, 10, 10));

        DatePicker datePicker = new DatePicker(LocalDate.now());
        TextField multiplierField = new TextField("1.0");
        multiplierField.setPromptText("Коэффициент (напр. 1.5)");

        grid.add(new Label("Дата:"), 0, 0);
        grid.add(datePicker, 1, 0);
        grid.add(new Label("Коэффициент:"), 0, 1);
        grid.add(multiplierField, 1, 1);

        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(btn -> {
            if (btn != ButtonType.OK) return null;
            LocalDate date = datePicker.getValue();
            String mult = multiplierField.getText().trim();
            if (date == null) {
                ErrorHandler.showWarning("Ошибка", "Выберите дату.");
                return null;
            }
            try {
                Double.parseDouble(mult);
            } catch (NumberFormatException e) {
                ErrorHandler.showWarning("Ошибка", "Коэффициент должен быть числом.");
                return null;
            }
            return new SetMultiplierData(date, mult);
        });

        Optional<SetMultiplierData> result = dialog.showAndWait();
        if (result.isEmpty() || result.get() == null) return;

        SetMultiplierData data = result.get();
        setLoading(true);
        taskRunner.run(
                () -> multiplierServiceClient.setMultiplier(
                        selected.getId(), data.date.toString(), data.multiplier),
                created -> {
                    log.info("Multiplier set: roomType={}, date={}, mult={}",
                            selected.getId(), data.date, data.multiplier);
                    onLoad();
                },
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    @FXML
    private void onBulkSetMultiplier() {
        RoomType selected = roomTypeFilter.getValue();
        if (selected == null) {
            ErrorHandler.showWarning("Ошибка", "Сначала выберите тип номера.");
            return;
        }

        Dialog<BulkSetData> dialog = new Dialog<>();
        dialog.setTitle("Массовая установка коэффициентов");
        dialog.setHeaderText("Тип: " + roomTypeFilter.getConverter().toString(selected));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 20, 10, 10));

        DatePicker fromPicker = new DatePicker(LocalDate.now());
        DatePicker toPicker = new DatePicker(LocalDate.now().plusDays(7));
        TextField multiplierField = new TextField("1.0");
        multiplierField.setPromptText("Коэффициент (напр. 1.5)");

        grid.add(new Label("С:"), 0, 0);
        grid.add(fromPicker, 1, 0);
        grid.add(new Label("По (не включая):"), 0, 1);
        grid.add(toPicker, 1, 1);
        grid.add(new Label("Коэффициент:"), 0, 2);
        grid.add(multiplierField, 1, 2);

        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(btn -> {
            if (btn != ButtonType.OK) return null;
            LocalDate from = fromPicker.getValue();
            LocalDate to = toPicker.getValue();
            String mult = multiplierField.getText().trim();
            if (from == null || to == null || !to.isAfter(from)) {
                ErrorHandler.showWarning("Ошибка", "Некорректные даты.");
                return null;
            }
            try {
                Double.parseDouble(mult);
            } catch (NumberFormatException e) {
                ErrorHandler.showWarning("Ошибка", "Коэффициент должен быть числом.");
                return null;
            }
            return new BulkSetData(from, to, mult);
        });

        Optional<BulkSetData> result = dialog.showAndWait();
        if (result.isEmpty() || result.get() == null) return;

        BulkSetData data = result.get();
        setLoading(true);
        taskRunner.run(
                () -> {
                    List<RoomTypePriceMultiplier> created = new ArrayList<>();
                    LocalDate current = data.from;
                    while (current.isBefore(data.to)) {
                        created.add(multiplierServiceClient.setMultiplier(
                                selected.getId(), current.toString(), data.multiplier));
                        current = current.plusDays(1);
                    }
                    return created;
                },
                created -> {
                    log.info("Bulk set {} multipliers for roomType={}",
                            created.size(), selected.getId());
                    onLoad();
                },
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private void onDelete(RoomTypePriceMultiplier multiplier) {
        RoomType selected = roomTypeFilter.getValue();
        if (selected == null) return;

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Удалить коэффициент за " + multiplier.getDate() + "?",
                ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText("Подтверждение удаления");
        Optional<ButtonType> res = confirm.showAndWait();
        if (res.isEmpty() || res.get() != ButtonType.OK) return;

        setLoading(true);
        taskRunner.run(
                () -> {
                    multiplierServiceClient.deleteMultiplier(selected.getId(), multiplier.getDate());
                    return null;
                },
                v -> onLoad(),
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private void setLoading(boolean loading) {
        if (!Platform.isFxApplicationThread()) { Platform.runLater(() -> setLoading(loading)); return; }
        progress.setVisible(loading);
        progress.setManaged(loading);
    }

    private record SetMultiplierData(LocalDate date, String multiplier) {}
    private record BulkSetData(LocalDate from, LocalDate to, String multiplier) {}

    private final class ActionCell extends TableCell<RoomTypePriceMultiplier, Void> {
        private final Button deleteBtn = new Button("Удалить");
        private final HBox box = new HBox(4, deleteBtn);

        ActionCell() {
            deleteBtn.getStyleClass().addAll("table-action-button", "danger-button");
            deleteBtn.setOnAction(e -> {
                int idx = getIndex();
                if (idx >= 0 && idx < getTableView().getItems().size())
                    onDelete(getTableView().getItems().get(idx));
            });
        }

        @Override
        protected void updateItem(Void item, boolean empty) {
            super.updateItem(item, empty);
            setGraphic(empty || getIndex() >= getTableView().getItems().size() ? null : box);
        }
    }
}
