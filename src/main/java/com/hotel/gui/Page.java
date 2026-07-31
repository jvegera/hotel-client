package com.hotel.gui;

public enum Page {

    ROOMS("/fxml/rooms/rooms.fxml", null),
    BOOKING_CREATION("/fxml/booking/booking-creation.fxml", null),
    MY_BOOKINGS("/fxml/booking/my-bookings.fxml", null),

    ADMIN_BOOKINGS("/fxml/admin/admin-bookings.fxml", "ADMIN"),
    ADMIN_ROOMS("/fxml/admin/admin-rooms.fxml", "ADMIN"),
    ADMIN_MULTIPLIERS("/fxml/admin/admin-multipliers.fxml", "ADMIN"),
    ADMIN_USERS("/fxml/admin/admin-users.fxml", "ADMIN"),
    ADMIN_ANALYTICS("/fxml/admin/admin-analytics.fxml", "ADMIN"),
    ADMIN_FORECAST("/fxml/admin/admin-forecast.fxml", "ADMIN");

    private final String fxmlPath;
    private final String requiredRole;

    Page(String fxmlPath, String requiredRole) {
        this.fxmlPath = fxmlPath;
        this.requiredRole = requiredRole;
    }

    public String fxmlPath() { return fxmlPath; }
    public String requiredRole() { return requiredRole; }
}
