package com.hotel.gui.controller.shell;

import com.hotel.auth.SessionContext;
import com.hotel.service.AuthServiceClient;
import com.hotel.gui.Router;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Label;

public class TopBarController {

    private final Router router;
    private final SessionContext sessionContext;
    private final AuthServiceClient authServiceClient;

    @FXML private Label userLabel;

    public TopBarController(Router router,
                            SessionContext sessionContext,
                            AuthServiceClient authServiceClient) {
        this.router = router;
        this.sessionContext = sessionContext;
        this.authServiceClient = authServiceClient;
    }

    @FXML
    private void initialize() {
        userLabel.textProperty().bind(Bindings.createStringBinding(() -> {
            SessionContext.CurrentUser u = sessionContext.getCurrentUser();
            if (u == null) return "";
            return u.username();
        }, sessionContext.currentUserProperty()));
    }

    @FXML
    private void onLogout() {
        authServiceClient.logout();
        router.showAuth();
    }
}
