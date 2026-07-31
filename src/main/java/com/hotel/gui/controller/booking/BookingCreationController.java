package com.hotel.gui.controller.booking;

import com.hotel.auth.SessionContext;
import com.hotel.booking.v1.BookingResponse;
import com.hotel.booking.v1.CreateBookingRequest;
import com.hotel.concurrent.TaskRunner;
import com.hotel.gui.BookingCreationParams;
import com.hotel.gui.Page;
import com.hotel.gui.Parametrized;
import com.hotel.gui.Router;
import com.hotel.room.v1.Room;
import com.hotel.room.v1.RoomType;
import com.hotel.room.v1.RoomTypePriceMultiplier;
import com.hotel.service.RoomCategoryCache;
import com.hotel.service.BookingServiceClient;
import com.hotel.service.RoomTypePriceMultiplierServiceClient;
import com.hotel.service.RoomTypeCache;
import com.hotel.util.ErrorHandler;
import com.hotel.util.LocaleHelper;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class BookingCreationController implements Parametrized<BookingCreationParams> {

    private static final Logger log = LoggerFactory.getLogger(BookingCreationController.class);

    private static final Duration DEBOUNCE = Duration.millis(400);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final RoomTypePriceMultiplierServiceClient multiplierServiceClient;
    private final BookingServiceClient bookingServiceClient;
    private final RoomTypeCache roomTypeCache;
    private final RoomCategoryCache roomCategoryCache;
    private final SessionContext sessionContext;
    private final TaskRunner taskRunner;
    private final Router router;

    @FXML private Label roomNumberLabel;
    @FXML private Label roomTypeLabel;
    @FXML private Label roomPlacesLabel;
    @FXML private Label roomBasePriceLabel;

    @FXML private DatePicker checkInPicker;
    @FXML private DatePicker checkOutPicker;

    @FXML private Label datesErrorLabel;
    @FXML private Label totalLabel;
    @FXML private Label daysLabel;
    @FXML private ProgressIndicator priceProgress;

    @FXML private Button submitButton;
    @FXML private Button cancelButton;

    private Room room;
    private BigDecimal basePrice;
    private final PauseTransition priceDebounce = new PauseTransition(DEBOUNCE);
    private final AtomicInteger priceRequestSeq = new AtomicInteger();

    public BookingCreationController(RoomTypePriceMultiplierServiceClient multiplierServiceClient,
                                     BookingServiceClient bookingServiceClient,
                                     RoomTypeCache roomTypeCache,
                                     RoomCategoryCache roomCategoryCache,
                                     SessionContext sessionContext,
                                     TaskRunner taskRunner,
                                     Router router) {
        this.multiplierServiceClient = multiplierServiceClient;
        this.bookingServiceClient = bookingServiceClient;
        this.roomTypeCache = roomTypeCache;
        this.roomCategoryCache = roomCategoryCache;
        this.sessionContext = sessionContext;
        this.taskRunner = taskRunner;
        this.router = router;
    }

    @FXML
    private void initialize() {
        LocalDate minDate = LocalDate.now().plusDays(1);
        LocalDate maxDate = LocalDate.now().plusYears(1);

        checkInPicker.setDayCellFactory(dp -> createBoundedDateCell(minDate, maxDate));
        checkOutPicker.setDayCellFactory(dp -> createBoundedDateCell(minDate, maxDate));

        ChangeListener<LocalDate> onDateChange = (obs, oldV, newV) -> onDatesChanged();
        checkInPicker.valueProperty().addListener(onDateChange);
        checkOutPicker.valueProperty().addListener(onDateChange);

        priceDebounce.setOnFinished(e -> requestPrice());

        clearPriceUi();
        clearDatesError();
        submitButton.setDisable(true);
    }

    @Override
    public void onNavigatedTo(BookingCreationParams params) {
        if (params == null || params.room() == null) {
            log.warn("Booking Creation opened without params; returning to Rooms");
            router.navigate(Page.ROOMS);
            return;
        }
        this.room = params.room();
        renderRoomHeader();
    }

    private void renderRoomHeader() {
        roomNumberLabel.setText("№ " + room.getNumber());
        roomTypeCache.findById(room.getTypeId()).ifPresentOrElse(
                rt -> {
                    String catName = roomCategoryCache.nameOf(rt.getCategoryId());
                    roomTypeLabel.setText(LocaleHelper.localizeRoomCategory(catName));
                    roomPlacesLabel.setText("Мест: " + rt.getSleepingPlaces());
                    try {
                        basePrice = new BigDecimal(rt.getBasePrice());
                    } catch (NumberFormatException e) {
                        basePrice = BigDecimal.ZERO;
                    }
                    roomBasePriceLabel.setText("Базовая цена: " + rt.getBasePrice() + " ₽/сут");
                },
                () -> {
                    roomTypeLabel.setText("(?)");
                    roomPlacesLabel.setText("");
                    roomBasePriceLabel.setText("");
                    basePrice = BigDecimal.ZERO;
                }
        );
    }

    private DateCell createBoundedDateCell(LocalDate minDate, LocalDate maxDate) {
        return new DateCell() {
            @Override
            public void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                if (item != null && (item.isBefore(minDate) || item.isAfter(maxDate))) {
                    setDisable(true);
                    setStyle("-fx-background-color: #f4f4f4;");
                }
            }
        };
    }

    private void onDatesChanged() {
        clearDatesError();

        LocalDate from = checkInPicker.getValue();
        LocalDate to = checkOutPicker.getValue();

        if (from == null || to == null) {
            clearPriceUi();
            submitButton.setDisable(true);
            return;
        }

        if (!to.isAfter(from)) {
            showDatesError("Дата выезда должна быть позже даты заезда.");
            clearPriceUi();
            submitButton.setDisable(true);
            return;
        }

        long days = java.time.temporal.ChronoUnit.DAYS.between(from, to);
        daysLabel.setText(days + " " + plural(days, "ночь", "ночи", "ночей"));
        totalLabel.setText("Считаем...");

        submitButton.setDisable(true);
        priceDebounce.playFromStart();
    }

    // === Price calculation: base_price * sum(multipliers) ===

    private void requestPrice() {
        if (room == null || basePrice == null) return;
        LocalDate from = checkInPicker.getValue();
        LocalDate to = checkOutPicker.getValue();
        if (from == null || to == null || !to.isAfter(from)) return;

        int seq = priceRequestSeq.incrementAndGet();
        setPriceLoading(true);
        log.debug("Price request #{}: room={}, {} -> {}", seq, room.getId(), from, to);

        long roomTypeId = room.getTypeId();
        taskRunner.run(
                () -> multiplierServiceClient.listMultipliers(
                        roomTypeId, from.toString(), to.toString()),
                multipliers -> applyPrice(seq, from, to, multipliers),
                err -> applyPriceError(seq, err)
        );
    }

    private void applyPrice(int seq, LocalDate from, LocalDate to,
                            List<RoomTypePriceMultiplier> multipliers) {
        if (seq != priceRequestSeq.get()) return;
        setPriceLoading(false);

        BigDecimal multiplierSum = BigDecimal.ZERO;
        for (RoomTypePriceMultiplier m : multipliers) {
            try {
                multiplierSum = multiplierSum.add(new BigDecimal(m.getMultiplier()));
            } catch (NumberFormatException e) {
                log.warn("Invalid multiplier value: {}", m.getMultiplier());
            }
        }

        long days = java.time.temporal.ChronoUnit.DAYS.between(from, to);
        if (multiplierSum.compareTo(BigDecimal.ZERO) == 0) {
            multiplierSum = BigDecimal.valueOf(days);
        }

        BigDecimal total = basePrice.multiply(multiplierSum).setScale(2, RoundingMode.HALF_UP);

        totalLabel.setText(formatMoney(total));
        daysLabel.setText(days + " " + plural(days, "ночь", "ночи", "ночей"));
        submitButton.setDisable(false);
    }

    private void applyPriceError(int seq, Throwable err) {
        if (seq != priceRequestSeq.get()) return;
        setPriceLoading(false);

        Throwable cause = unwrap(err);
        if (cause instanceof StatusRuntimeException sre) {
            Status.Code code = sre.getStatus().getCode();
            if (code == Status.Code.ALREADY_EXISTS) {
                showDatesError("На выбранные даты уже существует бронирование для данного номера.");
                totalLabel.setText("—");
                daysLabel.setText("");
                submitButton.setDisable(true);
                return;
            }
            if (code == Status.Code.FAILED_PRECONDITION) {
                showDatesError("Номер недоступен на выбранные даты.");
                totalLabel.setText("—");
                daysLabel.setText("");
                submitButton.setDisable(true);
                return;
            }
        }

        totalLabel.setText("—");
        daysLabel.setText("");
        submitButton.setDisable(true);
        ErrorHandler.handle(err);
    }

    // === Submit ===

    @FXML
    private void onSubmit() {
        if (room == null) return;
        LocalDate from = checkInPicker.getValue();
        LocalDate to = checkOutPicker.getValue();
        if (from == null || to == null || !to.isAfter(from)) {
            showDatesError("Выберите корректные даты.");
            return;
        }

        SessionContext.CurrentUser user = sessionContext.getCurrentUser();
        if (user == null) {
            ErrorHandler.showError("Нет пользователя", "Сессия истекла, войдите снова.");
            return;
        }

        if (user.id() <= 0) {
            ErrorHandler.showError("Ошибка", "Некорректный идентификатор пользователя.");
            return;
        }

        CreateBookingRequest request = CreateBookingRequest.newBuilder()
                .setRoomId(room.getId())
                .setUserId(user.id())
                .setCheckIn(from.toString())
                .setCheckOut(to.toString())
                .build();

        setFormLoading(true);
        taskRunner.run(
                () -> bookingServiceClient.createBooking(request),
                this::onBookingCreated,
                err -> {
                    setFormLoading(false);
                    onBookingError(err);
                }
        );
    }

    private void onBookingCreated(BookingResponse booking) {
        log.info("Booking created: id={}, room={}, user={}",
                booking.getId(), booking.getRoomId(), booking.getUserId());
        setFormLoading(false);
        ErrorHandler.showInfo("Бронирование создано",
                "Бронирование №" + booking.getId() + " успешно создано.");
        router.navigate(Page.MY_BOOKINGS);
    }

    private void onBookingError(Throwable err) {
        Throwable cause = unwrap(err);
        if (cause instanceof StatusRuntimeException sre) {
            Status.Code code = sre.getStatus().getCode();
            if (code == Status.Code.ALREADY_EXISTS) {
                showDatesError("На выбранные даты уже существует бронирование для данного номера.");
                return;
            }
            if (code == Status.Code.FAILED_PRECONDITION) {
                showDatesError("Номер недоступен на выбранные даты.");
                return;
            }
            if (code == Status.Code.INVALID_ARGUMENT) {
                showDatesError("Некорректные даты бронирования. Проверьте введённые данные.");
                return;
            }
        }
        ErrorHandler.handle(err);
    }

    @FXML
    private void onCancel() {
        router.navigate(Page.ROOMS);
    }

    // === UI helpers ===

    private void clearPriceUi() {
        totalLabel.setText("—");
        daysLabel.setText("");
        setPriceLoading(false);
    }

    private void setPriceLoading(boolean loading) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> setPriceLoading(loading));
            return;
        }
        priceProgress.setVisible(loading);
        priceProgress.setManaged(loading);
    }

    private void setFormLoading(boolean loading) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> setFormLoading(loading));
            return;
        }
        checkInPicker.setDisable(loading);
        checkOutPicker.setDisable(loading);
        submitButton.setDisable(loading);
        cancelButton.setDisable(loading);
    }

    private void showDatesError(String msg) {
        datesErrorLabel.setText(msg);
        datesErrorLabel.setVisible(true);
        datesErrorLabel.setManaged(true);
    }

    private void clearDatesError() {
        datesErrorLabel.setText("");
        datesErrorLabel.setVisible(false);
        datesErrorLabel.setManaged(false);
    }

    private static String formatMoney(BigDecimal v) {
        return v.toPlainString() + " ₽";
    }

    private static String plural(long n, String one, String few, String many) {
        long mod100 = n % 100;
        long mod10 = n % 10;
        if (mod100 >= 11 && mod100 <= 14) return many;
        if (mod10 == 1) return one;
        if (mod10 >= 2 && mod10 <= 4) return few;
        return many;
    }

    private static Throwable unwrap(Throwable t) {
        Throwable cur = t;
        for (int i = 0; i < 3 && cur != null && cur.getCause() != null; i++) {
            if (cur instanceof StatusRuntimeException) return cur;
            cur = cur.getCause();
        }
        return cur;
    }
}
