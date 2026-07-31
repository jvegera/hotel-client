package com.hotel;

import javafx.application.Application;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class App extends Application {

    private static final Logger log = LoggerFactory.getLogger(App.class);

    @Override
    public void init() {
        AppContext.init();
    }

    @Override
    public void start(Stage stage) {
        log.info("Starting UI");

        stage.setTitle("Booking Client");
        AppContext.get().initUi(stage);
        AppContext.get().router().showAuth();

        stage.show();
    }

    @Override
    public void stop() {
        log.info("Stopping application");
        AppContext.get().shutdown();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
