package com.hotel.gui;

import com.hotel.auth.SessionContext;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Callback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URL;

/**
 * Управляет переключением между Auth Scene и App Scene,
 * а также навигацией внутри каждой.
 *
 * Архитектура:
 *  - один Stage
 *  - две Scene: authScene (центрированная карточка), appScene (BorderPane с shell'ом)
 *  - внутри auth — корень StackPane, в который грузится login/register fxml
 *  - внутри app — есть отдельный content-контейнер (внутри dashboard), туда грузятся страницы
 *
 * appContent заполняется DashboardController при инициализации (через setAppContent).
 */
public class Router {

    private static final Logger log = LoggerFactory.getLogger(Router.class);

    private final Stage stage;
    private final SessionContext sessionContext;
    private final Callback<Class<?>, Object> controllerFactory;

    private Scene authScene;
    private StackPane authRoot;

    private Scene appScene;
    private StackPane appContent; // устанавливается DashboardController'ом

    /**
     * Текущая страница app-режима. Меняется только в {@link #navigate(Page, Object)}.
     * Позволяет, например, SideMenu синхронизировать выделение кнопок
     * с программными переходами (Book -> Booking Creation -> My Bookings).
     */
    private final ObjectProperty<Page> currentPage = new SimpleObjectProperty<>();

    public Router(Stage stage,
                  SessionContext sessionContext,
                  Callback<Class<?>, Object> controllerFactory) {
        this.stage = stage;
        this.sessionContext = sessionContext;
        this.controllerFactory = controllerFactory;
    }

    // === Переключение режимов ===

    public void showAuth() {
        if (authScene == null) {
            authRoot = new StackPane();
            authScene = new Scene(authRoot, 400, 500);
            applyStylesheet(authScene);
        }
        stage.setScene(authScene);
        navigateAuth(AuthPage.LOGIN);
    }

    public void showApp() {
        if (appScene == null) {
            // Загружаем dashboard — он сам заполнит appContent через setAppContent
            try {
                FXMLLoader loader = createLoader("/fxml/shell/dashboard.fxml");
                Parent dashboardRoot = loader.load();
                appScene = new Scene(dashboardRoot, 1100, 700);
                applyStylesheet(appScene);
            } catch (IOException e) {
                throw new RuntimeException("Failed to load dashboard", e);
            }
        }
        stage.setScene(appScene);
        navigate(Page.ROOMS);
    }

    /**
     * Вызывается DashboardController'ом, чтобы Router знал,
     * куда грузить страницы (центральная область dashboard'а).
     */
    public void setAppContent(StackPane content) {
        this.appContent = content;
    }

    public ReadOnlyObjectProperty<Page> currentPageProperty() {
        return currentPage;
    }

    // === Навигация внутри auth ===

    public void navigateAuth(AuthPage page) {
        log.debug("Navigate auth: {}", page);
        try {
            FXMLLoader loader = createLoader(page.fxmlPath());
            Parent view = loader.load();
            authRoot.getChildren().setAll(view);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load " + page.fxmlPath(), e);
        }
    }

    // === Навигация внутри app ===

    public void navigate(Page page) {
        navigate(page, null);
    }

    @SuppressWarnings("unchecked")
    public void navigate(Page page, Object param) {
        log.debug("Navigate: {}", page);

        if (page.requiredRole() != null && !sessionContext.hasRole(page.requiredRole())) {
            log.warn("Access denied to {}: required role {}", page, page.requiredRole());
            showAlert(Alert.AlertType.ERROR, "Доступ запрещён",
                    "У вас нет прав для просмотра этой страницы.");
            return;
        }

        if (appContent == null) {
            throw new IllegalStateException(
                    "App content not set. Did you forget to call setAppContent in DashboardController?");
        }

        try {
            FXMLLoader loader = createLoader(page.fxmlPath());
            Parent view = loader.load();

            // Передача параметра, если контроллер реализует Parametrized
            Object controller = loader.getController();
            if (controller instanceof Parametrized && param != null) {
                ((Parametrized<Object>) controller).onNavigatedTo(param);
            }

            appContent.getChildren().setAll(view);
            currentPage.set(page);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load " + page.fxmlPath(), e);
        }
    }

    // === Утилиты ===

    private FXMLLoader createLoader(String fxmlPath) {
        URL url = getClass().getResource(fxmlPath);
        if (url == null) {
            throw new IllegalArgumentException("FXML not found: " + fxmlPath);
        }
        FXMLLoader loader = new FXMLLoader(url);
        loader.setControllerFactory(controllerFactory);
        return loader;
    }

    private void applyStylesheet(Scene scene) {
        URL css = getClass().getResource("/css/app.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
    }

    private void showAlert(Alert.AlertType type, String header, String content) {
        Alert alert = new Alert(type);
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.showAndWait();
    }
}