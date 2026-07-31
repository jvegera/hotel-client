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

public class RegisterController {

    private static final Logger log = LoggerFactory.getLogger(RegisterController.class);

    private static final int MIN_PASSWORD_LEN = 6;

    private final AuthServiceClient authServiceClient;
    private final TaskRunner taskRunner;
    private final Router router;

    @FXML private TextField usernameField;
    @FXML private TextField firstNameField;
    @FXML private TextField lastNameField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmPasswordField;
    @FXML private Label usernameError;
    @FXML private Label passwordError;
    @FXML private Label errorLabel;
    @FXML private Button registerButton;
    @FXML private ProgressIndicator progress;

    public RegisterController(AuthServiceClient authServiceClient,
                              TaskRunner taskRunner,
                              Router router) {
        this.authServiceClient = authServiceClient;
        this.taskRunner = taskRunner;
        this.router = router;
    }

    @FXML
    private void onRegister() {
        clearAllErrors();

        String username = trim(usernameField.getText());
        String firstName = trim(firstNameField.getText());
        String lastName = trim(lastNameField.getText());
        String password = passwordField.getText();
        String confirmPassword = confirmPasswordField.getText();

        boolean ok = true;
        if (username.isBlank()) {
            setFieldError(usernameError, "Введите имя пользователя.");
            ok = false;
        }
        if (firstName.isBlank() || lastName.isBlank()) {
            showGeneralError("Заполните имя и фамилию.");
            ok = false;
        }
        if (password.length() < MIN_PASSWORD_LEN) {
            setFieldError(passwordError, "Пароль должен быть не короче " + MIN_PASSWORD_LEN + " символов.");
            ok = false;
        } else if (!password.equals(confirmPassword)) {
            setFieldError(passwordError, "Пароли не совпадают.");
            ok = false;
        }
        if (!ok) return;

        Task<Void> task = taskRunner.run(
                () -> {
                    authServiceClient.register(username, password, firstName, lastName);
                    authServiceClient.login(username, password);
                    return null;
                },
                this::onRegisterSuccess,
                this::onRegisterError
        );

        registerButton.disableProperty().bind(task.runningProperty());
        usernameField.disableProperty().bind(task.runningProperty());
        firstNameField.disableProperty().bind(task.runningProperty());
        lastNameField.disableProperty().bind(task.runningProperty());
        passwordField.disableProperty().bind(task.runningProperty());
        confirmPasswordField.disableProperty().bind(task.runningProperty());
        progress.visibleProperty().bind(task.runningProperty());
        progress.managedProperty().bind(task.runningProperty());
    }

    private void onRegisterSuccess(Void ignored) {
        log.info("Registration and login successful");
        router.showApp();
    }

    private void onRegisterError(Throwable t) {
        if (t instanceof StatusRuntimeException sre) {
            Status.Code code = sre.getStatus().getCode();
            String desc = sre.getStatus().getDescription();
            if (code == Status.Code.ALREADY_EXISTS) {
                setFieldError(usernameError, "Это имя уже занято.");
                return;
            }
            if (code == Status.Code.INVALID_ARGUMENT) {
                showGeneralError(desc != null ? desc : "Некорректные данные.");
                return;
            }
        }
        ErrorHandler.handle(t);
    }

    @FXML
    private void onBackToLogin() {
        router.navigateAuth(AuthPage.LOGIN);
    }

    private void setFieldError(Label label, String text) {
        label.setText(text);
        label.setVisible(true);
        label.setManaged(true);
    }

    private void showGeneralError(String text) {
        errorLabel.setText(text);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void clearAllErrors() {
        for (Label l : new Label[]{usernameError, passwordError, errorLabel}) {
            l.setText("");
            l.setVisible(false);
            l.setManaged(false);
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
