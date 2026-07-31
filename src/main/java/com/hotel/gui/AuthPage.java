package com.hotel.gui;

/**
 * Страницы внутри auth-режима (до логина).
 */
public enum AuthPage {

    LOGIN("/fxml/auth/login.fxml"),
    REGISTER("/fxml/auth/register.fxml");

    private final String fxmlPath;

    AuthPage(String fxmlPath) {
        this.fxmlPath = fxmlPath;
    }

    public String fxmlPath() { return fxmlPath; }
}