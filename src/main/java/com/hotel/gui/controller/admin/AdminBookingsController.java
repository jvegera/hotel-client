package com.hotel.gui.controller.admin;

import com.hotel.booking.v1.BookingResponse;
import com.hotel.booking.v1.ListBookingsRequest;
import com.hotel.booking.v1.ListBookingsResponse;
import com.hotel.concurrent.TaskRunner;
import com.hotel.gui.Router;
import com.hotel.gui.controller.booking.MyBookingsController;
import com.hotel.room.v1.Room;
import com.hotel.service.BookingServiceClient;
import com.hotel.service.BookingStatusCache;
import com.hotel.service.RoomServiceClient;
import com.hotel.service.UserServiceClient;
import com.hotel.user.v1.UserResponse;
import com.hotel.util.ErrorHandler;
import com.hotel.util.LocaleHelper;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

public class AdminBookingsController {

    private static final Logger log = LoggerFactory.getLogger(AdminBookingsController.class);
    private static final int PAGE_SIZE = 15;
    private static final String ALL_STATUSES = "Все статусы";

    private final BookingServiceClient bookingServiceClient;
    private final BookingStatusCache bookingStatusCache;
    private final RoomServiceClient roomServiceClient;
    private final UserServiceClient userServiceClient;
    private final TaskRunner taskRunner;
    private final Router router;

    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<BookingResponse> bookingsTable;
    @FXML private TableColumn<BookingResponse, Long> idColumn;
    @FXML private TableColumn<BookingResponse, String> roomColumn;
    @FXML private TableColumn<BookingResponse, String> userColumn;
    @FXML private TableColumn<BookingResponse, String> checkInColumn;
    @FXML private TableColumn<BookingResponse, String> checkOutColumn;
    @FXML private TableColumn<BookingResponse, String> statusColumn;
    @FXML private TableColumn<BookingResponse, Void> actionsColumn;
    @FXML private Button prevPageButton;
    @FXML private Button nextPageButton;
    @FXML private Label pageLabel;
    @FXML private Label totalLabel;
    @FXML private ProgressIndicator progress;

    private final ObservableList<BookingResponse> rows = FXCollections.observableArrayList();
    private List<BookingResponse> allBookings = List.of();
    private List<BookingResponse> filteredBookings = List.of();
    private int currentPage = 0;
    private long totalBookings = 0;
    private Map<Long, Integer> roomNumberMap = Map.of();
    private Map<Long, String> usernameMap = Map.of();

    public AdminBookingsController(BookingServiceClient bookingServiceClient,
                                   BookingStatusCache bookingStatusCache,
                                   RoomServiceClient roomServiceClient,
                                   UserServiceClient userServiceClient,
                                   TaskRunner taskRunner,
                                   Router router) {
        this.bookingServiceClient = bookingServiceClient;
        this.bookingStatusCache = bookingStatusCache;
        this.roomServiceClient = roomServiceClient;
        this.userServiceClient = userServiceClient;
        this.taskRunner = taskRunner;
        this.router = router;
    }

    @FXML
    private void initialize() {
        setupTable();
        setupFilter();
        setupPagination();
        loadReferenceDataAndBookings();
    }

    private void setupTable() {
        bookingsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        idColumn.setCellValueFactory(cell ->
                new ReadOnlyObjectWrapper<>(cell.getValue().getId()));

        roomColumn.setCellValueFactory(cell -> {
            long roomId = cell.getValue().getRoomId();
            Integer number = roomNumberMap.get(roomId);
            return new ReadOnlyStringWrapper(number != null ? "№ " + number : "#" + roomId);
        });

        userColumn.setCellValueFactory(cell -> {
            long userId = cell.getValue().getUserId();
            String username = usernameMap.get(userId);
            return new ReadOnlyStringWrapper(username != null ? username : "#" + userId);
        });

        checkInColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(MyBookingsController.formatDateStr(cell.getValue().getCheckIn())));
        checkOutColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(MyBookingsController.formatDateStr(cell.getValue().getCheckOut())));

        statusColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(MyBookingsController.localizeStatus(cell.getValue().getStatus())));

        actionsColumn.setCellFactory(col -> new ActionCell());

        bookingsTable.setItems(rows);
        bookingsTable.setPlaceholder(new Label("Нет бронирований."));
    }

    private void setupFilter() {
        statusFilter.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(String s) {
                if (s == null) return "";
                if (ALL_STATUSES.equals(s)) return s;
                return LocaleHelper.localizeBookingStatus(s);
            }
            @Override
            public String fromString(String s) { return s; }
        });
        statusFilter.getItems().add(ALL_STATUSES);
        statusFilter.getSelectionModel().select(ALL_STATUSES);
    }

    @FXML
    private void onApplyFilter() {
        currentPage = 0;
        applyFilterAndPage();
    }

    @FXML
    private void onResetFilter() {
        statusFilter.getSelectionModel().select(ALL_STATUSES);
        currentPage = 0;
        applyFilterAndPage();
    }

    private void setupPagination() {
        prevPageButton.setOnAction(e -> {
            if (currentPage > 0) { currentPage--; applyPage(); }
        });
        nextPageButton.setOnAction(e -> {
            if ((currentPage + 1) * (long) PAGE_SIZE < totalBookings) { currentPage++; applyPage(); }
        });
    }

    private void updatePaginationLabels() {
        long totalPages = totalBookings == 0 ? 1 : (totalBookings + PAGE_SIZE - 1) / PAGE_SIZE;
        pageLabel.setText("Страница " + (currentPage + 1) + " из " + totalPages);
        totalLabel.setText("Всего: " + totalBookings);
        prevPageButton.setDisable(currentPage <= 0);
        nextPageButton.setDisable((currentPage + 1) * (long) PAGE_SIZE >= totalBookings);
    }

    // === Loading ===

    private void loadReferenceDataAndBookings() {
        setLoading(true);
        taskRunner.run(
                () -> {
                    bookingStatusCache.ensureLoaded();

                    List<Room> rooms = roomServiceClient.listRooms();
                    Map<Long, Integer> rMap = new HashMap<>();
                    for (Room r : rooms) rMap.put(r.getId(), r.getNumber());

                    List<UserResponse> users = userServiceClient.listUsers();
                    Map<Long, String> uMap = new HashMap<>();
                    for (UserResponse u : users) uMap.put(u.getId(), u.getUsername());

                    return new RefData(rMap, uMap, bookingStatusCache.allNames());
                },
                data -> {
                    roomNumberMap = data.rooms;
                    usernameMap = data.users;

                    statusFilter.getItems().setAll(ALL_STATUSES);
                    statusFilter.getItems().addAll(data.statusNames);
                    statusFilter.getSelectionModel().select(ALL_STATUSES);

                    reloadBookings();
                },
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private record RefData(Map<Long, Integer> rooms, Map<Long, String> users, List<String> statusNames) {}

    private void reloadBookings() {
        setLoading(true);
        taskRunner.run(
                () -> bookingServiceClient.listBookings(ListBookingsRequest.getDefaultInstance()),
                resp -> {
                    allBookings = new ArrayList<>(resp.getBookingsList());
                    applyFilterAndPage();
                    setLoading(false);
                },
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private void applyFilterAndPage() {
        String selected = statusFilter.getValue();
        if (selected == null || ALL_STATUSES.equals(selected)) {
            filteredBookings = allBookings;
        } else {
            filteredBookings = allBookings.stream()
                    .filter(b -> selected.equalsIgnoreCase(b.getStatus()))
                    .toList();
        }
        totalBookings = filteredBookings.size();
        if (currentPage > 0 && currentPage * PAGE_SIZE >= totalBookings) {
            currentPage = 0;
        }
        applyPage();
    }

    private void applyPage() {
        int from = currentPage * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, filteredBookings.size());
        rows.setAll(from < to ? filteredBookings.subList(from, to) : List.of());
        updatePaginationLabels();
    }

    // === Actions ===

    private void onConfirm(BookingResponse booking) {
        setLoading(true);
        taskRunner.run(
                () -> bookingServiceClient.confirmBooking(booking.getId()),
                updated -> reloadBookings(),
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private void onCancel(BookingResponse booking) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Отменить бронирование №" + booking.getId() + "?",
                ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText("Подтверждение отмены");
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) return;

        setLoading(true);
        taskRunner.run(
                () -> bookingServiceClient.cancelBooking(booking.getId()),
                updated -> reloadBookings(),
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private void onComplete(BookingResponse booking) {
        setLoading(true);
        taskRunner.run(
                () -> bookingServiceClient.completeBooking(booking.getId()),
                updated -> reloadBookings(),
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private void onDelete(BookingResponse booking) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Удалить бронирование №" + booking.getId() + "?",
                ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText("Подтверждение удаления");
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) return;

        setLoading(true);
        taskRunner.run(
                () -> { bookingServiceClient.deleteBooking(booking.getId()); return null; },
                v -> reloadBookings(),
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    // === Helpers ===

    private void setLoading(boolean loading) {
        if (!Platform.isFxApplicationThread()) { Platform.runLater(() -> setLoading(loading)); return; }
        progress.setVisible(loading);
        progress.setManaged(loading);
    }

    private final class ActionCell extends TableCell<BookingResponse, Void> {
        private final Button confirmBtn = new Button("Подтвердить");
        private final Button cancelBtn = new Button("Отменить");
        private final Button completeBtn = new Button("Завершить");
        private final Button deleteBtn = new Button("Удалить");

        ActionCell() {
            confirmBtn.getStyleClass().addAll("table-action-button", "primary-button");
            cancelBtn.getStyleClass().addAll("table-action-button", "danger-button");
            completeBtn.getStyleClass().addAll("table-action-button", "primary-button");
            deleteBtn.getStyleClass().addAll("table-action-button", "danger-button");

            confirmBtn.setOnAction(e -> withBooking(AdminBookingsController.this::onConfirm));
            cancelBtn.setOnAction(e -> withBooking(AdminBookingsController.this::onCancel));
            completeBtn.setOnAction(e -> withBooking(AdminBookingsController.this::onComplete));
            deleteBtn.setOnAction(e -> withBooking(AdminBookingsController.this::onDelete));
        }

        private void withBooking(Consumer<BookingResponse> action) {
            int idx = getIndex();
            if (idx >= 0 && idx < getTableView().getItems().size()) {
                action.accept(getTableView().getItems().get(idx));
            }
        }

        @Override
        protected void updateItem(Void item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || getIndex() >= getTableView().getItems().size()) {
                setGraphic(null);
                return;
            }
            BookingResponse booking = getTableView().getItems().get(getIndex());
            String status = booking.getStatus() != null ? booking.getStatus().toUpperCase() : "";

            HBox box = new HBox(4);
            switch (status) {
                case "PENDING" -> box.getChildren().addAll(confirmBtn, cancelBtn, deleteBtn);
                case "CONFIRMED" -> box.getChildren().addAll(completeBtn, cancelBtn, deleteBtn);
                default -> box.getChildren().add(deleteBtn);
            }
            setGraphic(box);
        }
    }
}
