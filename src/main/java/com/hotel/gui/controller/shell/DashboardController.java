package com.hotel.gui.controller.shell;

import com.hotel.gui.Router;
import javafx.fxml.FXML;
import javafx.scene.layout.StackPane;

public class DashboardController {

    private final Router router;

    @FXML private StackPane contentArea;

    public DashboardController(Router router) {
        this.router = router;
    }

    @FXML
    private void initialize() {
        router.setAppContent(contentArea);
    }
}