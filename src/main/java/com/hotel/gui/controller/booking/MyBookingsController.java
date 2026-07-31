package com.hotel.gui.controller.booking;

import com.hotel.auth.SessionContext;
import com.hotel.booking.v1.BookingResponse;
import com.hotel.booking.v1.ListBookingsRequest;
import com.hotel.booking.v1.ListBookingsResponse;
import com.hotel.concurrent.TaskRunner;
import com.hotel.gui.Router;
import com.hotel.room.v1.Room;
import com.hotel.service.BookingServiceClient;
import com.hotel.service.RoomServiceClient;
import com.hotel.util.ErrorHandler;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class MyBookingsController {

    private static final Logger log = LoggerFactory.getLogger(MyBookingsController.class);

    private static final int PAGE_SIZE = 10;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final BookingServiceClient bookingServiceClient;
    private final RoomServiceClient roomServiceClient;
    private final SessionContext sessionContext;
    private final TaskRunner taskRunner;
    private final Router router;

    @FXML private TableView<BookingResponse> bookingsTable;
    @FXML private TableColumn<BookingResponse, Long> idColumn;
    @FXML private TableColumn<BookingResponse, String> roomColumn;
    @FXML private TableColumn<BookingResponse, String> checkInColumn;
    @FXML private TableColumn<BookingResponse, String> checkOutColumn;
    @FXML private TableColumn<BookingResponse, String> statusColumn;
    @FXML private TableColumn<BookingResponse, Void> actionsColumn;

    @FXML private Button prevPageButton;
    @FXML private Button nextPageButton;
    @FXML private Button refreshButton;
    @FXML private Label pageLabel;
    @FXML private Label totalLabel;
    @FXML private ProgressIndicator progress;

    private final ObservableList<BookingResponse> rows = FXCollections.observableArrayList();
    private List<BookingResponse> allBookings = List.of();
    private int currentPage = 0;
    private long totalBookings = 0;
    private long currentUserId = -1;
    private Map<Long, Integer> roomNumberMap = Map.of();

    public MyBookingsController(BookingServiceClient bookingServiceClient,
                                RoomServiceClient roomServiceClient,
                                SessionContext sessionContext,
                                TaskRunner taskRunner,
                                Router router) {
        this.bookingServiceClient = bookingServiceClient;
        this.roomServiceClient = roomServiceClient;
        this.sessionContext = sessionContext;
        this.taskRunner = taskRunner;
        this.router = router;
    }

    @FXML
    private void initialize() {
        setupTable();
        setupPaginationButtons();

        SessionContext.CurrentUser user = sessionContext.getCurrentUser();
        if (user == null) {
            log.warn("My Bookings opened without authenticated user");
            return;
        }
        currentUserId = user.id();
        if (currentUserId <= 0) {
            log.error("Invalid user id: {}", user.id());
            bookingsTable.setPlaceholder(new Label("Не удалось определить пользователя."));
            return;
        }

        loadRoomsAndBookings();
    }

    // === Table setup ===

    private void setupTable() {
        bookingsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        idColumn.setCellValueFactory(cell ->
                new ReadOnlyObjectWrapper<>(cell.getValue().getId()));

        roomColumn.setCellValueFactory(cell -> {
            long roomId = cell.getValue().getRoomId();
            Integer number = roomNumberMap.get(roomId);
            return new ReadOnlyStringWrapper(number != null ? "№ " + number : "Комната #" + roomId);
        });

        checkInColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(formatDateStr(cell.getValue().getCheckIn())));
        checkOutColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(formatDateStr(cell.getValue().getCheckOut())));

        statusColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(localizeStatus(cell.getValue().getStatus())));

        actionsColumn.setCellFactory(col -> new CancelButtonCell());

        bookingsTable.setItems(rows);
        bookingsTable.setPlaceholder(new Label("Бронирований пока нет."));
    }

    private final class CancelButtonCell extends TableCell<BookingResponse, Void> {
        private final Button cancelButton = new Button("Отменить");
        private final HBox container = new HBox(cancelButton);

        CancelButtonCell() {
            container.setSpacing(4);
            cancelButton.getStyleClass().addAll("table-action-button", "danger-button");
            cancelButton.setOnAction(e -> {
                int idx = getIndex();
                if (idx < 0 || idx >= getTableView().getItems().size()) return;
                onCancelClicked(getTableView().getItems().get(idx));
            });
        }

        @Override
        protected void updateItem(Void item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || getIndex() >= getTableView().getItems().size()) {
                setGraphic(null);
                return;
            }
            BookingResponse booking = getTableView().getItems().get(getIndex());
            String status = booking.getStatus();
            boolean canCancel = !"CANCELLED".equalsIgnoreCase(status)
                    && !"COMPLETED".equalsIgnoreCase(status);
            setGraphic(canCancel ? container : null);
        }
    }

    // === Pagination ===

    private void setupPaginationButtons() {
        prevPageButton.setOnAction(e -> {
            if (currentPage > 0) { currentPage--; applyPage(); }
        });
        nextPageButton.setOnAction(e -> {
            if ((currentPage + 1) * (long) PAGE_SIZE < totalBookings) {
                currentPage++;
                applyPage();
            }
        });
        refreshButton.setOnAction(e -> reloadBookings());
    }

    private void applyPage() {
        int from = currentPage * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, allBookings.size());
        rows.setAll(from < to ? allBookings.subList(from, to) : List.of());
        updatePaginationLabels();
    }

    private void updatePaginationLabels() {
        long totalPages = totalBookings == 0 ? 1 : (totalBookings + PAGE_SIZE - 1) / PAGE_SIZE;
        pageLabel.setText("Страница " + (currentPage + 1) + " из " + totalPages);
        totalLabel.setText("Всего: " + totalBookings);

        prevPageButton.setDisable(currentPage <= 0);
        nextPageButton.setDisable((currentPage + 1) * (long) PAGE_SIZE >= totalBookings);
    }

    // === Loading ===

    private void loadRoomsAndBookings() {
        setLoading(true);
        taskRunner.run(
                () -> {
                    List<Room> rooms = roomServiceClient.listRooms();
                    Map<Long, Integer> map = new HashMap<>();
                    for (Room r : rooms) map.put(r.getId(), r.getNumber());
                    return map;
                },
                map -> {
                    roomNumberMap = map;
                    reloadBookings();
                },
                err -> {
                    setLoading(false);
                    ErrorHandler.handle(err);
                }
        );
    }

    private void reloadBookings() {
        if (currentUserId < 0) return;
        setLoading(true);

        ListBookingsRequest request = ListBookingsRequest.newBuilder()
                .setUserId(currentUserId)
                .build();

        log.debug("Loading my bookings: userId={}", currentUserId);

        taskRunner.run(
                () -> bookingServiceClient.listBookings(request),
                this::onBookingsLoaded,
                err -> {
                    setLoading(false);
                    ErrorHandler.handle(err);
                }
        );
    }

    private void onBookingsLoaded(ListBookingsResponse resp) {
        allBookings = new ArrayList<>(resp.getBookingsList());
        totalBookings = allBookings.size();
        currentPage = 0;
        applyPage();
        setLoading(false);
    }

    // === Cancel action ===

    private void onCancelClicked(BookingResponse booking) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Отменить бронирование №" + booking.getId() + "?",
                ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText("Подтверждение отмены");
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) return;

        setLoading(true);
        taskRunner.run(
                () -> bookingServiceClient.cancelBooking(booking.getId()),
                updated -> {
                    log.info("Booking {} cancelled", updated.getId());
                    reloadBookings();
                },
                err -> {
                    setLoading(false);
                    ErrorHandler.handle(err);
                }
        );
    }

    // === Helpers ===

    private void setLoading(boolean loading) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> setLoading(loading));
            return;
        }
        progress.setVisible(loading);
        progress.setManaged(loading);
        refreshButton.setDisable(loading);
        if (loading) {
            prevPageButton.setDisable(true);
            nextPageButton.setDisable(true);
        }
    }

    public static String formatDateStr(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) return "";
        try {
            return LocalDate.parse(dateStr).format(DATE_FMT);
        } catch (Exception e) {
            return dateStr;
        }
    }

    public static String localizeStatus(String status) {
        return com.hotel.util.LocaleHelper.localizeBookingStatus(status);
    }
}
