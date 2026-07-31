package com.hotel.gui.controller.admin;

import com.hotel.analytics.grpc.AnalyticsSnapshot;
import com.hotel.analytics.grpc.RoomTypeMetrics;
import com.hotel.concurrent.TaskRunner;
import com.hotel.service.AnalyticsServiceClient;
import com.hotel.service.RoomCategoryCache;
import com.hotel.service.RoomTypeCache;
import com.hotel.util.ErrorHandler;
import com.hotel.util.LocaleHelper;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.chart.*;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class AdminAnalyticsController {

    private static final Logger log = LoggerFactory.getLogger(AdminAnalyticsController.class);

    private static final String[] MONTH_NAMES = {
            "Янв", "Фев", "Мар", "Апр", "Май", "Июн",
            "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек"
    };

    private static final String[] DAY_NAMES = {
            "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"
    };

    private static final int[] PACE_HORIZONS = {1, 2, 4, 8, 16, 32, 64, 128, 256};

    private static final DateTimeFormatter TIMESTAMP_FMT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());

    private final AnalyticsServiceClient analyticsClient;
    private final RoomTypeCache roomTypeCache;
    private final RoomCategoryCache roomCategoryCache;
    private final TaskRunner taskRunner;

    @FXML private Label snapshotInfo;
    @FXML private Label occupancyValue;
    @FXML private VBox chartsContainer;
    @FXML private Button loadButton;
    @FXML private Button createButton;
    @FXML private ProgressIndicator progress;
    @FXML private Label noDataLabel;
    @FXML private ComboBox<RoomTypeMetrics> roomTypeSelector;

    private AnalyticsSnapshot currentSnapshot;

    public AdminAnalyticsController(AnalyticsServiceClient analyticsClient,
                                    RoomTypeCache roomTypeCache,
                                    RoomCategoryCache roomCategoryCache,
                                    TaskRunner taskRunner) {
        this.analyticsClient = analyticsClient;
        this.roomTypeCache = roomTypeCache;
        this.roomCategoryCache = roomCategoryCache;
        this.taskRunner = taskRunner;
    }

    @FXML
    private void initialize() {
        roomTypeSelector.setConverter(new StringConverter<>() {
            @Override
            public String toString(RoomTypeMetrics m) {
                if (m == null) return "";
                return roomTypeCache.findById(m.getRoomTypeId())
                        .map(rt -> LocaleHelper.localizeRoomCategory(
                                roomCategoryCache.nameOf(rt.getCategoryId()))
                                + " — " + rt.getSleepingPlaces() + " мест")
                        .orElse("Тип #" + m.getRoomTypeId());
            }

            @Override
            public RoomTypeMetrics fromString(String s) { return null; }
        });

        roomTypeSelector.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) renderMetrics(newV);
        });

        loadLatestSnapshot();
    }

    @FXML
    private void onLoad() {
        loadLatestSnapshot();
    }

    @FXML
    private void onCreate() {
        setLoading(true);
        createButton.setDisable(true);

        taskRunner.run(
                () -> {
                    roomTypeCache.ensureLoaded();
                    roomCategoryCache.ensureLoaded();
                    return analyticsClient.createNewSnapshot();
                },
                snapshot -> {
                    createButton.setDisable(false);
                    applySnapshot(snapshot);
                    setLoading(false);
                },
                err -> {
                    createButton.setDisable(false);
                    setLoading(false);
                    ErrorHandler.handle(err);
                }
        );
    }

    private void loadLatestSnapshot() {
        setLoading(true);

        taskRunner.run(
                () -> {
                    roomTypeCache.ensureLoaded();
                    roomCategoryCache.ensureLoaded();
                    return analyticsClient.getLatestSnapshot();
                },
                snapshot -> {
                    applySnapshot(snapshot);
                    setLoading(false);
                },
                err -> {
                    setLoading(false);
                    showNoData();
                    ErrorHandler.handle(err);
                }
        );
    }

    private void applySnapshot(AnalyticsSnapshot snapshot) {
        if (snapshot == null || snapshot.getId() == 0) {
            showNoData();
            return;
        }

        this.currentSnapshot = snapshot;
        noDataLabel.setVisible(false);
        noDataLabel.setManaged(false);
        chartsContainer.setVisible(true);
        chartsContainer.setManaged(true);

        if (snapshot.hasCreatedAt()) {
            Instant ts = Instant.ofEpochSecond(
                    snapshot.getCreatedAt().getSeconds(),
                    snapshot.getCreatedAt().getNanos());
            snapshotInfo.setText("Снимок #" + snapshot.getId() + " от " + TIMESTAMP_FMT.format(ts));
        } else {
            snapshotInfo.setText("Снимок #" + snapshot.getId());
        }

        List<RoomTypeMetrics> metrics = snapshot.getRoomTypeMetricsList();
        roomTypeSelector.getItems().setAll(metrics);

        if (!metrics.isEmpty()) {
            roomTypeSelector.getSelectionModel().selectFirst();
        } else {
            occupancyValue.setText("—");
            chartsContainer.getChildren().clear();
        }
    }

    private void renderMetrics(RoomTypeMetrics metrics) {
        double occ = metrics.getAverageDailyOccupancy();
        occupancyValue.setText(String.format("%.1f%%", occ * 100));

        chartsContainer.getChildren().clear();
        chartsContainer.getChildren().addAll(
                buildMonthlyChart(metrics.getMonthlyCoefficientsList()),
                buildDayOfWeekChart(metrics.getDayOfWeekCoefficientsList()),
                buildBookingPaceChart(metrics.getBookingPaceFillRatesList())
        );
    }

    @SuppressWarnings("unchecked")
    private BarChart<String, Number> buildMonthlyChart(List<Double> data) {
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Месяц");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Коэффициент");

        BarChart<String, Number> chart = new BarChart<>(xAxis, yAxis);
        chart.setTitle("Месячные коэффициенты спроса");
        chart.setLegendVisible(false);
        chart.setPrefHeight(300);
        chart.setAnimated(false);

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (int i = 0; i < data.size() && i < 12; i++) {
            series.getData().add(new XYChart.Data<>(MONTH_NAMES[i], data.get(i)));
        }

        chart.getData().addAll(series);
        return chart;
    }

    @SuppressWarnings("unchecked")
    private BarChart<String, Number> buildDayOfWeekChart(List<Double> data) {
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("День недели");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Коэффициент");

        BarChart<String, Number> chart = new BarChart<>(xAxis, yAxis);
        chart.setTitle("Коэффициенты спроса по дням недели");
        chart.setLegendVisible(false);
        chart.setPrefHeight(300);
        chart.setAnimated(false);

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (int i = 0; i < data.size() && i < 7; i++) {
            series.getData().add(new XYChart.Data<>(DAY_NAMES[i], data.get(i)));
        }

        chart.getData().addAll(series);
        return chart;
    }

    @SuppressWarnings("unchecked")
    private LineChart<String, Number> buildBookingPaceChart(List<Double> fillRates) {
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Горизонт (дней до заезда)");
        NumberAxis yAxis = new NumberAxis(0, 100, 10);
        yAxis.setLabel("Fill Rate (%)");

        LineChart<String, Number> chart = new LineChart<>(xAxis, yAxis);
        chart.setTitle("Кривая темпа бронирований");
        chart.setLegendVisible(false);
        chart.setCreateSymbols(true);
        chart.setPrefHeight(350);
        chart.setAnimated(false);

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (int i = 0; i < fillRates.size() && i < PACE_HORIZONS.length; i++) {
            series.getData().add(new XYChart.Data<>(
                    String.valueOf(PACE_HORIZONS[i]), fillRates.get(i) * 100));
        }

        chart.getData().addAll(series);
        return chart;
    }

    private void showNoData() {
        chartsContainer.setVisible(false);
        chartsContainer.setManaged(false);
        noDataLabel.setVisible(true);
        noDataLabel.setManaged(true);
        occupancyValue.setText("—");
        snapshotInfo.setText("");
        roomTypeSelector.getItems().clear();
    }

    private void setLoading(boolean loading) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> setLoading(loading));
            return;
        }
        progress.setVisible(loading);
        progress.setManaged(loading);
        loadButton.setDisable(loading);
    }
}
