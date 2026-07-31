package com.hotel.gui.controller.auth;

import com.hotel.concurrent.TaskRunner;
import com.hotel.service.AuthServiceClient;
import com.hotel.gui.AuthPage;
import com.hotel.gui.Router;
import com.hotel.util.ErrorHandler;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LoginController {

    private static final Logger log = LoggerFactory.getLogger(LoginController.class);

    private final AuthServiceClient authServiceClient;
    private final TaskRunner taskRunner;
    private final Router router;

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label errorLabel;
    @FXML private Button signInButton;
    @FXML private ProgressIndicator progress;

    public LoginController(AuthServiceClient authServiceClient,
                           TaskRunner taskRunner,
                           Router router) {
        this.authServiceClient = authServiceClient;
        this.taskRunner = taskRunner;
        this.router = router;
    }

    @FXML
    private void initialize() {
    }

    @FXML
    private void onSignIn() {
        clearError();

        String username = usernameField.getText();
        String password = passwordField.getText();

        if (username == null || username.isBlank()) {
            showError("Введите имя пользователя.");
            return;
        }
        if (password == null || password.isEmpty()) {
            showError("Введите пароль.");
            return;
        }

        Task<Void> task = taskRunner.run(
                () -> { authServiceClient.login(username, password); return null; },
                this::onLoginSuccess,
                this::onLoginError
        );

        signInButton.disableProperty().bind(task.runningProperty());
        usernameField.disableProperty().bind(task.runningProperty());
        passwordField.disableProperty().bind(task.runningProperty());
        progress.visibleProperty().bind(task.runningProperty());
        progress.managedProperty().bind(task.runningProperty());
    }

    private void onLoginSuccess(Void ignored) {
        log.info("Login successful");
        router.showApp();
    }

    private void onLoginError(Throwable t) {
        if (t instanceof StatusRuntimeException sre) {
            Status.Code code = sre.getStatus().getCode();
            if (code == Status.Code.UNAUTHENTICATED || code == Status.Code.NOT_FOUND
                    || code == Status.Code.INVALID_ARGUMENT) {
                showError("Неверное имя пользователя или пароль.");
                return;
            }
        }
        ErrorHandler.handle(t);
    }

    @FXML
    private void onGoToRegister() {
        router.navigateAuth(AuthPage.REGISTER);
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void clearError() {
        errorLabel.setText("");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }
}
