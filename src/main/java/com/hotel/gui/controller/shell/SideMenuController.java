package com.hotel.gui.controller.shell;

import com.hotel.auth.SessionContext;
import com.hotel.gui.Page;
import com.hotel.gui.Router;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.ToggleButton;

public class SideMenuController {

    private final Router router;
    private final SessionContext sessionContext;

    @FXML private ToggleButton roomsButton;
    @FXML private ToggleButton myBookingsButton;

    @FXML private Separator adminSeparator;
    @FXML private Label adminLabel;
    @FXML private ToggleButton adminBookingsButton;
    @FXML private ToggleButton adminRoomsButton;
    @FXML private ToggleButton adminMultipliersButton;
    @FXML private ToggleButton adminUsersButton;
    @FXML private ToggleButton adminAnalyticsButton;
    @FXML private ToggleButton adminForecastButton;

    public SideMenuController(Router router, SessionContext sessionContext) {
        this.router = router;
        this.sessionContext = sessionContext;
    }

    @FXML
    private void initialize() {
        preventDeselect(roomsButton);
        preventDeselect(myBookingsButton);

        if (sessionContext.isAdmin()) {
            showNode(adminSeparator);
            showNode(adminLabel);
            showNode(adminBookingsButton);
            showNode(adminRoomsButton);
            showNode(adminMultipliersButton);
            showNode(adminUsersButton);
            showNode(adminAnalyticsButton);
            showNode(adminForecastButton);

            preventDeselect(adminBookingsButton);
            preventDeselect(adminRoomsButton);
            preventDeselect(adminMultipliersButton);
            preventDeselect(adminUsersButton);
            preventDeselect(adminAnalyticsButton);
            preventDeselect(adminForecastButton);
        }

        router.currentPageProperty().addListener((obs, oldPage, newPage) -> syncSelection(newPage));
        syncSelection(router.currentPageProperty().get());
    }

    private void syncSelection(Page page) {
        roomsButton.setSelected(page == Page.ROOMS);
        myBookingsButton.setSelected(page == Page.MY_BOOKINGS);
        if (sessionContext.isAdmin()) {
            adminBookingsButton.setSelected(page == Page.ADMIN_BOOKINGS);
            adminRoomsButton.setSelected(page == Page.ADMIN_ROOMS);
            adminMultipliersButton.setSelected(page == Page.ADMIN_MULTIPLIERS);
            adminUsersButton.setSelected(page == Page.ADMIN_USERS);
            adminAnalyticsButton.setSelected(page == Page.ADMIN_ANALYTICS);
            adminForecastButton.setSelected(page == Page.ADMIN_FORECAST);
        }
    }

    private void showNode(javafx.scene.Node node) {
        node.setVisible(true);
        node.setManaged(true);
    }

    private void preventDeselect(ToggleButton btn) {
        btn.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            if (btn.isSelected()) e.consume();
        });
    }

    @FXML private void onRooms() { router.navigate(Page.ROOMS); }
    @FXML private void onMyBookings() { router.navigate(Page.MY_BOOKINGS); }
    @FXML private void onAdminBookings() { router.navigate(Page.ADMIN_BOOKINGS); }
    @FXML private void onAdminRooms() { router.navigate(Page.ADMIN_ROOMS); }
    @FXML private void onAdminMultipliers() { router.navigate(Page.ADMIN_MULTIPLIERS); }
    @FXML private void onAdminUsers() { router.navigate(Page.ADMIN_USERS); }
    @FXML private void onAdminAnalytics() { router.navigate(Page.ADMIN_ANALYTICS); }
    @FXML private void onAdminForecast() { router.navigate(Page.ADMIN_FORECAST); }
}
