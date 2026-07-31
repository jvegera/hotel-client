package com.hotel.gui.controller.shell;

import com.hotel.AppContext;
import io.grpc.ConnectivityState;
import io.grpc.ManagedChannel;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public class StatusBarController {

    private static final Logger log = LoggerFactory.getLogger(StatusBarController.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ManagedChannel grpcChannel;

    @FXML private Label connectionLabel;
    @FXML private Label timeLabel;

    private Timeline timeUpdater;

    public StatusBarController(AppContext appContext) {
        this.grpcChannel = appContext.grpcChannel();
    }

    @FXML
    private void initialize() {
        // Часы — обновление раз в секунду
        timeUpdater = new Timeline(new KeyFrame(Duration.seconds(1), e -> updateTime()));
        timeUpdater.setCycleCount(Animation.INDEFINITE);
        timeUpdater.play();
        updateTime();

        // Подписываемся на изменения состояния канала
        observeChannelState();
    }

    private void updateTime() {
        timeLabel.setText(LocalTime.now().format(TIME_FMT));
    }

    /**
     * gRPC даёт колбэк при смене состояния канала.
     * Колбэк вызывается в gRPC-потоке, поэтому UI-обновление через runLater.
     */
    private void observeChannelState() {
        ConnectivityState initial = grpcChannel.getState(false);
        applyState(initial);
        scheduleStateNotification(initial);
    }

    private void scheduleStateNotification(ConnectivityState fromState) {
        grpcChannel.notifyWhenStateChanged(fromState, () -> {
            ConnectivityState newState = grpcChannel.getState(false);
            log.debug("gRPC channel state: {}", newState);
            Platform.runLater(() -> applyState(newState));
            // Повторно подписываемся, чтобы реагировать на следующее изменение
            scheduleStateNotification(newState);
        });
    }

    private void applyState(ConnectivityState state) {
        switch (state) {
            case READY -> {
                connectionLabel.setText("Connected");
                connectionLabel.getStyleClass().setAll("status-connected");
            }
            case CONNECTING -> {
                connectionLabel.setText("Connecting...");
                connectionLabel.getStyleClass().setAll("status-connecting");
            }
            case TRANSIENT_FAILURE -> {
                connectionLabel.setText("Connection error");
                connectionLabel.getStyleClass().setAll("status-error");
            }
            case IDLE -> {
                connectionLabel.setText("Idle");
                connectionLabel.getStyleClass().setAll("status-idle");
            }
            case SHUTDOWN -> {
                connectionLabel.setText("Disconnected");
                connectionLabel.getStyleClass().setAll("status-error");
            }
        }
    }
}