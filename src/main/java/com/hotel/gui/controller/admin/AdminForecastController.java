package com.hotel.gui.controller.admin;

import com.hotel.concurrent.TaskRunner;
import com.hotel.forecast.grpc.DailyMultiplier;
import com.hotel.forecast.grpc.ForecastSnapshot;
import com.hotel.forecast.grpc.RoomTypeForecast;
import com.hotel.service.ForecastServiceClient;
import com.hotel.service.RoomCategoryCache;
import com.hotel.service.RoomTypeCache;
import com.hotel.util.ErrorHandler;
import com.hotel.util.LocaleHelper;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

public class AdminForecastController {

    private static final Logger log = LoggerFactory.getLogger(AdminForecastController.class);

    private static final DateTimeFormatter TIMESTAMP_FMT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter CHART_DATE_FMT =
            DateTimeFormatter.ofPattern("dd.MM");

    private final ForecastServiceClient forecastClient;
    private final RoomTypeCache roomTypeCache;
    private final RoomCategoryCache roomCategoryCache;
    private final TaskRunner taskRunner;

    @FXML private Label snapshotInfo;
    @FXML private Button loadButton;
    @FXML private Button createButton;
    @FXML private ProgressIndicator progress;
    @FXML private Label noDataLabel;
    @FXML private VBox roomTypeCheckboxes;
    @FXML private DatePicker dateFromPicker;
    @FXML private DatePicker dateToPicker;
    @FXML private LineChart<String, Number> forecastChart;
    @FXML private CategoryAxis chartXAxis;
    @FXML private NumberAxis chartYAxis;

    private ForecastSnapshot currentSnapshot;
    private final Map<Long, CheckBox> checkBoxMap = new LinkedHashMap<>();

    public AdminForecastController(ForecastServiceClient forecastClient,
                                   RoomTypeCache roomTypeCache,
                                   RoomCategoryCache roomCategoryCache,
                                   TaskRunner taskRunner) {
        this.forecastClient = forecastClient;
        this.roomTypeCache = roomTypeCache;
        this.roomCategoryCache = roomCategoryCache;
        this.taskRunner = taskRunner;
    }

    @FXML
    private void initialize() {
        forecastChart.setLegendVisible(true);

        dateFromPicker.valueProperty().addListener((obs, o, n) -> refreshChart());
        dateToPicker.valueProperty().addListener((obs, o, n) -> refreshChart());

        loadLatestPrediction();
    }

    @FXML
    private void onLoad() {
        loadLatestPrediction();
    }

    @FXML
    private void onCreate() {
        setLoading(true);
        createButton.setDisable(true);

        taskRunner.run(
                () -> {
                    roomTypeCache.ensureLoaded();
                    roomCategoryCache.ensureLoaded();
                    return forecastClient.createNewPrediction();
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

    private void loadLatestPrediction() {
        setLoading(true);

        taskRunner.run(
                () -> {
                    roomTypeCache.ensureLoaded();
                    roomCategoryCache.ensureLoaded();
                    return forecastClient.getLatestPrediction();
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

    private void applySnapshot(ForecastSnapshot snapshot) {
        if (snapshot == null || snapshot.getId() == 0) {
            showNoData();
            return;
        }

        this.currentSnapshot = snapshot;
        noDataLabel.setVisible(false);
        noDataLabel.setManaged(false);
        forecastChart.setVisible(true);
        forecastChart.setManaged(true);

        if (snapshot.hasCreatedAt()) {
            Instant ts = Instant.ofEpochSecond(
                    snapshot.getCreatedAt().getSeconds(),
                    snapshot.getCreatedAt().getNanos());
            snapshotInfo.setText("Прогноз #" + snapshot.getId() + " от " + TIMESTAMP_FMT.format(ts));
        } else {
            snapshotInfo.setText("Прогноз #" + snapshot.getId());
        }

        buildCheckboxes(snapshot.getRoomTypeForecastsList());
        applyDefaultDateRange();
        refreshChart();
    }

    private void buildCheckboxes(List<RoomTypeForecast> forecasts) {
        roomTypeCheckboxes.getChildren().clear();
        checkBoxMap.clear();

        for (RoomTypeForecast forecast : forecasts) {
            long typeId = forecast.getRoomTypeId();
            String label = roomTypeCache.findById(typeId)
                    .map(rt -> LocaleHelper.localizeRoomCategory(
                            roomCategoryCache.nameOf(rt.getCategoryId()))
                            + " — " + rt.getSleepingPlaces() + " мест")
                    .orElse("Тип #" + typeId);

            CheckBox cb = new CheckBox(label);
            cb.setSelected(true);
            cb.selectedProperty().addListener((obs, o, n) -> refreshChart());
            checkBoxMap.put(typeId, cb);
            roomTypeCheckboxes.getChildren().add(cb);
        }
    }

    private void applyDefaultDateRange() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        dateFromPicker.setValue(tomorrow);
        dateToPicker.setValue(tomorrow.plusMonths(3));
    }

    // === Presets ===

    @FXML
    private void onPreset1m() {
        LocalDate from = LocalDate.now().plusDays(1);
        dateFromPicker.setValue(from);
        dateToPicker.setValue(from.plusMonths(1));
    }

    @FXML
    private void onPreset3m() {
        LocalDate from = LocalDate.now().plusDays(1);
        dateFromPicker.setValue(from);
        dateToPicker.setValue(from.plusMonths(3));
    }

    @FXML
    private void onPreset6m() {
        LocalDate from = LocalDate.now().plusDays(1);
        dateFromPicker.setValue(from);
        dateToPicker.setValue(from.plusMonths(6));
    }

    @FXML
    private void onPresetAll() {
        if (currentSnapshot == null) return;
        LocalDate min = null;
        LocalDate max = null;
        for (RoomTypeForecast f : currentSnapshot.getRoomTypeForecastsList()) {
            for (DailyMultiplier dm : f.getDailyMultipliersList()) {
                LocalDate d = parseDate(dm.getDate());
                if (d == null) continue;
                if (min == null || d.isBefore(min)) min = d;
                if (max == null || d.isAfter(max)) max = d;
            }
        }
        if (min != null && max != null) {
            dateFromPicker.setValue(min);
            dateToPicker.setValue(max);
        }
    }

    // === Chart rendering ===

    @SuppressWarnings("unchecked")
    private void refreshChart() {
        forecastChart.getData().clear();

        if (currentSnapshot == null) return;

        LocalDate from = dateFromPicker.getValue();
        LocalDate to = dateToPicker.getValue();
        if (from == null || to == null || !to.isAfter(from)) return;

        Set<Long> selectedTypes = checkBoxMap.entrySet().stream()
                .filter(e -> e.getValue().isSelected())
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());

        if (selectedTypes.isEmpty()) return;

        for (RoomTypeForecast forecast : currentSnapshot.getRoomTypeForecastsList()) {
            if (!selectedTypes.contains(forecast.getRoomTypeId())) continue;

            String seriesName = roomTypeCache.findById(forecast.getRoomTypeId())
                    .map(rt -> LocaleHelper.localizeRoomCategory(
                            roomCategoryCache.nameOf(rt.getCategoryId())))
                    .orElse("Тип #" + forecast.getRoomTypeId());

            XYChart.Series<String, Number> series = new XYChart.Series<>();
            series.setName(seriesName);

            for (DailyMultiplier dm : forecast.getDailyMultipliersList()) {
                LocalDate date = parseDate(dm.getDate());
                if (date == null) continue;
                if (date.isBefore(from) || date.isAfter(to)) continue;

                String label = date.format(CHART_DATE_FMT);
                series.getData().add(new XYChart.Data<>(label, dm.getMultiplier()));
            }

            if (!series.getData().isEmpty()) {
                forecastChart.getData().add(series);
            }
        }

        installTooltips();
    }

    private void installTooltips() {
        for (XYChart.Series<String, Number> series : forecastChart.getData()) {
            for (XYChart.Data<String, Number> data : series.getData()) {
                if (data.getNode() != null) {
                    Tooltip tooltip = new Tooltip(
                            series.getName() + "\n" + data.getXValue()
                                    + ": " + String.format("%.4f", data.getYValue().doubleValue()));
                    Tooltip.install(data.getNode(), tooltip);
                }
            }
        }
    }

    private void showNoData() {
        forecastChart.setVisible(false);
        forecastChart.setManaged(false);
        forecastChart.getData().clear();
        noDataLabel.setVisible(true);
        noDataLabel.setManaged(true);
        snapshotInfo.setText("");
        roomTypeCheckboxes.getChildren().clear();
        checkBoxMap.clear();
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

    private static LocalDate parseDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) return null;
        try {
            return LocalDate.parse(dateStr);
        } catch (Exception e) {
            return null;
        }
    }
}
