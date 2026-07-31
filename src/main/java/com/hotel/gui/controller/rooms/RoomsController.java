package com.hotel.gui.controller.rooms;

import com.hotel.concurrent.TaskRunner;
import com.hotel.gui.BookingCreationParams;
import com.hotel.gui.Page;
import com.hotel.gui.Router;
import com.hotel.room.v1.Room;
import com.hotel.room.v1.RoomCategory;
import com.hotel.room.v1.RoomType;
import com.hotel.service.RoomCategoryCache;
import com.hotel.service.RoomServiceClient;
import com.hotel.service.RoomStatusCache;
import com.hotel.service.RoomTypeCache;
import com.hotel.util.LocaleHelper;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.stream.Collectors;

public class RoomsController {

    private static final Logger log = LoggerFactory.getLogger(RoomsController.class);
    private static final int PAGE_SIZE = 10;

    private static final RoomCategory ALL_CATEGORIES =
            RoomCategory.newBuilder().setId(-1).setName("Все категории").build();

    private final RoomServiceClient roomServiceClient;
    private final RoomTypeCache roomTypeCache;
    private final RoomCategoryCache roomCategoryCache;
    private final RoomStatusCache roomStatusCache;
    private final TaskRunner taskRunner;
    private final Router router;

    @FXML private ComboBox<RoomCategory> categoryFilter;
    @FXML private Spinner<Integer> minSleepingPlacesFilter;
    @FXML private Button applyFilterButton;
    @FXML private Button resetFilterButton;

    @FXML private TableView<Room> roomsTable;
    @FXML private TableColumn<Room, Integer> numberColumn;
    @FXML private TableColumn<Room, String> categoryColumn;
    @FXML private TableColumn<Room, Integer> sleepingPlacesColumn;
    @FXML private TableColumn<Room, String> priceColumn;
    @FXML private TableColumn<Room, String> statusColumn;
    @FXML private TableColumn<Room, Void> actionsColumn;

    @FXML private ProgressIndicator progress;

    @FXML private Button prevPageButton;
    @FXML private Button nextPageButton;
    @FXML private Label pageLabel;
    @FXML private Label totalLabel;

    private final ObservableList<Room> rows = FXCollections.observableArrayList();
    private List<Room> allRooms = List.of();
    private List<Room> filteredRooms = List.of();
    private int currentPage = 0;

    public RoomsController(RoomServiceClient roomServiceClient,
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
        setupFilters();
        setupPagination();
        loadData();
    }

    private void setupTable() {
        roomsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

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

        sleepingPlacesColumn.setCellValueFactory(cell -> {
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

        actionsColumn.setCellFactory(col -> new BookButtonCell());

        roomsTable.setItems(rows);
        roomsTable.setPlaceholder(new Label("Нет номеров, удовлетворяющих фильтру."));
    }

    private void setupFilters() {
        minSleepingPlacesFilter.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 10, 0));
        minSleepingPlacesFilter.setEditable(true);

        categoryFilter.setConverter(new StringConverter<>() {
            @Override
            public String toString(RoomCategory c) {
                if (c == null) return "";
                if (c.getId() < 0) return c.getName();
                return LocaleHelper.localizeRoomCategory(c.getName());
            }
            @Override
            public RoomCategory fromString(String s) { return null; }
        });
        categoryFilter.getItems().add(ALL_CATEGORIES);
        categoryFilter.getSelectionModel().select(ALL_CATEGORIES);
    }

    @FXML
    private void onApplyFilter() {
        applyClientFilter();
    }

    @FXML
    private void onResetFilter() {
        categoryFilter.getSelectionModel().select(ALL_CATEGORIES);
        minSleepingPlacesFilter.getValueFactory().setValue(0);
        applyClientFilter();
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
                    allRooms = rooms;
                    populateCategoryFilter();
                    applyClientFilter();
                    setLoading(false);
                },
                err -> {
                    setLoading(false);
                    com.hotel.util.ErrorHandler.handle(err);
                }
        );
    }

    private void populateCategoryFilter() {
        categoryFilter.getItems().setAll(ALL_CATEGORIES);
        categoryFilter.getItems().addAll(roomCategoryCache.all());
        categoryFilter.getSelectionModel().select(ALL_CATEGORIES);
    }

    private void applyClientFilter() {
        RoomCategory selectedCategory = categoryFilter.getValue();
        Integer minPlaces = minSleepingPlacesFilter.getValue();

        filteredRooms = allRooms.stream()
                .filter(room -> {
                    if (selectedCategory != null && selectedCategory.getId() > 0) {
                        return roomTypeCache.findById(room.getTypeId())
                                .map(rt -> rt.getCategoryId() == selectedCategory.getId())
                                .orElse(false);
                    }
                    return true;
                })
                .filter(room -> {
                    if (minPlaces != null && minPlaces > 0) {
                        return roomTypeCache.findById(room.getTypeId())
                                .map(rt -> rt.getSleepingPlaces() >= minPlaces)
                                .orElse(false);
                    }
                    return true;
                })
                .collect(Collectors.toList());

        currentPage = 0;
        applyPage();
    }

    // === Pagination ===

    private void setupPagination() {
        prevPageButton.setOnAction(e -> {
            if (currentPage > 0) { currentPage--; applyPage(); }
        });
        nextPageButton.setOnAction(e -> {
            if ((currentPage + 1) * PAGE_SIZE < filteredRooms.size()) {
                currentPage++;
                applyPage();
            }
        });
    }

    private void applyPage() {
        int from = currentPage * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, filteredRooms.size());
        rows.setAll(from < to ? filteredRooms.subList(from, to) : List.of());
        updatePaginationLabels();
    }

    private void updatePaginationLabels() {
        int total = filteredRooms.size();
        long totalPages = total == 0 ? 1 : (total + PAGE_SIZE - 1) / PAGE_SIZE;
        pageLabel.setText("Страница " + (currentPage + 1) + " из " + totalPages);
        totalLabel.setText("Всего: " + total);

        prevPageButton.setDisable(currentPage <= 0);
        nextPageButton.setDisable((currentPage + 1) * PAGE_SIZE >= total);
    }

    private void setLoading(boolean loading) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> setLoading(loading));
            return;
        }
        progress.setVisible(loading);
        progress.setManaged(loading);
        applyFilterButton.setDisable(loading);
        resetFilterButton.setDisable(loading);
    }

    private final class BookButtonCell extends TableCell<Room, Void> {
        private final Button bookButton = new Button("Забронировать");
        private final HBox container = new HBox(bookButton);

        BookButtonCell() {
            container.setSpacing(4);
            bookButton.getStyleClass().add("table-action-button");
            bookButton.setOnAction(e -> {
                int idx = getIndex();
                if (idx < 0 || idx >= getTableView().getItems().size()) return;
                Room room = getTableView().getItems().get(idx);
                router.navigate(Page.BOOKING_CREATION, new BookingCreationParams(room));
            });
        }

        @Override
        protected void updateItem(Void item, boolean empty) {
            super.updateItem(item, empty);
            setGraphic(empty || getIndex() >= getTableView().getItems().size() ? null : container);
        }
    }
}
