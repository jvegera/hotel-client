package com.hotel.gui.controller.admin;

import com.hotel.concurrent.TaskRunner;
import com.hotel.gui.Router;
import com.hotel.room.v1.*;
import com.hotel.service.*;
import com.hotel.util.ErrorHandler;
import com.hotel.util.LocaleHelper;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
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

import java.util.List;
import java.util.Optional;

public class AdminRoomsController {

    private static final Logger log = LoggerFactory.getLogger(AdminRoomsController.class);

    private final RoomServiceClient roomServiceClient;
    private final RoomTypeCache roomTypeCache;
    private final RoomCategoryCache roomCategoryCache;
    private final RoomStatusCache roomStatusCache;
    private final TaskRunner taskRunner;
    private final Router router;

    @FXML private TableView<Room> roomsTable;
    @FXML private TableColumn<Room, String> idColumn;
    @FXML private TableColumn<Room, Integer> numberColumn;
    @FXML private TableColumn<Room, String> categoryColumn;
    @FXML private TableColumn<Room, Integer> sleepingColumn;
    @FXML private TableColumn<Room, String> priceColumn;
    @FXML private TableColumn<Room, String> statusColumn;
    @FXML private TableColumn<Room, Void> actionsColumn;
    @FXML private ProgressIndicator progress;

    private final ObservableList<Room> rows = FXCollections.observableArrayList();

    public AdminRoomsController(RoomServiceClient roomServiceClient,
                                RoomTypeCache roomTypeCache,
                                RoomCategoryCache roomCategoryCache,
                                RoomStatusCache roomStatusCache,
                                TaskRunner taskRunner,
                                Router router) {
        this.roomServiceClient = roomServiceClient;
        this.roomTypeCache = roomTypeCache;
        this.roomCategoryCache = roomCategoryCache;
        this.roomStatusCache = roomStatusCache;
        this.taskRunner = taskRunner;
        this.router = router;
    }

    @FXML
    private void initialize() {
        setupTable();
        loadData();
    }

    private void setupTable() {
        roomsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        idColumn.setCellValueFactory(cell ->
                new ReadOnlyObjectWrapper<>(String.valueOf(cell.getValue().getId())));
        numberColumn.setCellValueFactory(cell ->
                new ReadOnlyObjectWrapper<>(cell.getValue().getNumber()));
        categoryColumn.setCellValueFactory(cell -> {
            long typeId = cell.getValue().getTypeId();
            String display = roomTypeCache.findById(typeId)
                    .map(rt -> LocaleHelper.localizeRoomCategory(
                            roomCategoryCache.nameOf(rt.getCategoryId())))
                    .orElse("(?)");
            return new ReadOnlyObjectWrapper<>(display);
        });
        sleepingColumn.setCellValueFactory(cell -> {
            long typeId = cell.getValue().getTypeId();
            int places = roomTypeCache.findById(typeId)
                    .map(RoomType::getSleepingPlaces)
                    .orElse(0);
            return new ReadOnlyObjectWrapper<>(places);
        });
        priceColumn.setCellValueFactory(cell -> {
            long typeId = cell.getValue().getTypeId();
            String price = roomTypeCache.findById(typeId)
                    .map(rt -> rt.getBasePrice() + " ₽")
                    .orElse("—");
            return new ReadOnlyObjectWrapper<>(price);
        });
        statusColumn.setCellValueFactory(cell -> {
            long statusId = cell.getValue().getStatusId();
            return new ReadOnlyObjectWrapper<>(
                    LocaleHelper.localizeRoomStatus(roomStatusCache.nameOf(statusId)));
        });
        actionsColumn.setCellFactory(col -> new ActionCell());

        roomsTable.setItems(rows);
        roomsTable.setPlaceholder(new Label("Нет номеров."));
    }

    private void loadData() {
        setLoading(true);
        taskRunner.run(
                () -> {
                    roomTypeCache.ensureLoaded();
                    roomCategoryCache.ensureLoaded();
                    roomStatusCache.ensureLoaded();
                    return roomServiceClient.listRooms();
                },
                rooms -> {
                    rows.setAll(rooms);
                    setLoading(false);
                },
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    @FXML
    private void onCreateRoom() {
        Optional<CreateRoomRequest> result = showRoomDialog(null);
        if (result.isEmpty()) return;

        setLoading(true);
        taskRunner.run(
                () -> roomServiceClient.createRoom(result.get()),
                created -> {
                    log.info("Room created: id={}", created.getId());
                    loadData();
                },
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private void onEditRoom(Room room) {
        Optional<CreateRoomRequest> result = showRoomDialog(room);
        if (result.isEmpty()) return;

        CreateRoomRequest data = result.get();
        UpdateRoomRequest updateReq = UpdateRoomRequest.newBuilder()
                .setId(room.getId())
                .setNumber(data.getNumber())
                .setTypeId(data.getTypeId())
                .setStatusId(data.getStatusId())
                .build();

        setLoading(true);
        taskRunner.run(
                () -> roomServiceClient.updateRoom(updateReq),
                updated -> loadData(),
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private void onDeleteRoom(Room room) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Удалить комнату №" + room.getNumber() + "?",
                ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText("Подтверждение удаления");
        Optional<ButtonType> res = confirm.showAndWait();
        if (res.isEmpty() || res.get() != ButtonType.OK) return;

        setLoading(true);
        taskRunner.run(
                () -> { roomServiceClient.deleteRoom(room.getId()); return null; },
                v -> loadData(),
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private Optional<CreateRoomRequest> showRoomDialog(Room existing) {
        Dialog<CreateRoomRequest> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "Новая комната" : "Редактирование комнаты");
        dialog.setHeaderText(existing == null ? "Заполните данные" : "Комната №" + existing.getNumber());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 20, 10, 10));

        TextField numberField = new TextField();
        numberField.setPromptText("Номер комнаты");

        ComboBox<RoomType> typeBox = new ComboBox<>();
        typeBox.getItems().addAll(roomTypeCache.all());
        typeBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(RoomType t) {
                if (t == null) return "";
                String catName = LocaleHelper.localizeRoomCategory(
                        roomCategoryCache.nameOf(t.getCategoryId()));
                return catName + " (" + t.getSleepingPlaces() + " мест, " + t.getBasePrice() + " ₽)";
            }
            @Override
            public RoomType fromString(String s) { return null; }
        });

        ComboBox<RoomStatus> statusBox = new ComboBox<>();
        statusBox.getItems().addAll(roomStatusCache.all());
        statusBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(RoomStatus s) {
                return s == null ? "" : LocaleHelper.localizeRoomStatus(s.getName());
            }
            @Override
            public RoomStatus fromString(String s) { return null; }
        });

        if (existing != null) {
            numberField.setText(String.valueOf(existing.getNumber()));
            roomTypeCache.findById(existing.getTypeId()).ifPresent(typeBox::setValue);
            roomStatusCache.findById(existing.getStatusId()).ifPresent(statusBox::setValue);
        }

        grid.add(new Label("Номер:"), 0, 0);
        grid.add(numberField, 1, 0);
        grid.add(new Label("Тип:"), 0, 1);
        grid.add(typeBox, 1, 1);
        grid.add(new Label("Статус:"), 0, 2);
        grid.add(statusBox, 1, 2);

        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(btn -> {
            if (btn != ButtonType.OK) return null;
            try {
                int num = Integer.parseInt(numberField.getText().trim());
                RoomType type = typeBox.getValue();
                RoomStatus status = statusBox.getValue();
                if (type == null) {
                    ErrorHandler.showWarning("Ошибка", "Выберите тип комнаты.");
                    return null;
                }
                if (status == null) {
                    ErrorHandler.showWarning("Ошибка", "Выберите статус комнаты.");
                    return null;
                }
                return CreateRoomRequest.newBuilder()
                        .setNumber(num)
                        .setTypeId(type.getId())
                        .setStatusId(status.getId())
                        .build();
            } catch (NumberFormatException e) {
                ErrorHandler.showWarning("Ошибка", "Номер должен быть целым числом.");
                return null;
            }
        });

        return dialog.showAndWait();
    }

    private void setLoading(boolean loading) {
        if (!Platform.isFxApplicationThread()) { Platform.runLater(() -> setLoading(loading)); return; }
        progress.setVisible(loading);
        progress.setManaged(loading);
    }

    private final class ActionCell extends TableCell<Room, Void> {
        private final Button editBtn = new Button("Изменить");
        private final Button deleteBtn = new Button("Удалить");
        private final HBox box = new HBox(4, editBtn, deleteBtn);

        ActionCell() {
            editBtn.getStyleClass().addAll("table-action-button", "primary-button");
            deleteBtn.getStyleClass().addAll("table-action-button", "danger-button");
            editBtn.setOnAction(e -> {
                int idx = getIndex();
                if (idx >= 0 && idx < getTableView().getItems().size())
                    onEditRoom(getTableView().getItems().get(idx));
            });
            deleteBtn.setOnAction(e -> {
                int idx = getIndex();
                if (idx >= 0 && idx < getTableView().getItems().size())
                    onDeleteRoom(getTableView().getItems().get(idx));
            });
        }

        @Override
        protected void updateItem(Void item, boolean empty) {
            super.updateItem(item, empty);
            setGraphic(empty || getIndex() >= getTableView().getItems().size() ? null : box);
        }
    }
}
