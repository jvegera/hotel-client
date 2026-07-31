package com.hotel.auth;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

/**
 * Хранит текущую сессию пользователя.
 * Источник правды для UI (через currentUserProperty) и для AuthInterceptor (токен).
 */
public class SessionContext {

    private final ObjectProperty<CurrentUser> currentUser = new SimpleObjectProperty<>();

    private volatile String accessToken;
    private volatile String refreshToken;
    private volatile Instant expiresAt;
    private volatile List<String> roles = Collections.emptyList();

    /**
     * Установить новую сессию после успешного login/refresh.
     */
    public void setSession(String accessToken,
                           String refreshToken,
                           Instant expiresAt,
                           String username,
                           long userId,
                           List<String> roles) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresAt = expiresAt;
        this.roles = roles != null ? List.copyOf(roles) : Collections.emptyList();
        this.currentUser.set(new CurrentUser(userId, username, this.roles));
    }

    public void clear() {
        this.accessToken = null;
        this.refreshToken = null;
        this.expiresAt = null;
        this.roles = Collections.emptyList();
        this.currentUser.set(null);
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isAuthenticated() {
        return accessToken != null;
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean isAdmin() {
        return hasRole("ADMIN");
    }

    public ObjectProperty<CurrentUser> currentUserProperty() {
        return currentUser;
    }

    public CurrentUser getCurrentUser() {
        return currentUser.get();
    }

    public record CurrentUser(long id, String username, List<String> roles) {
    }
}
